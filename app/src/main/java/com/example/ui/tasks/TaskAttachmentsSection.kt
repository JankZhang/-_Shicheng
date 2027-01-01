package com.example.ui.tasks

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.data.local.AttachmentType
import com.example.data.local.TaskAttachmentEntity
import com.example.ui.ShichengViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Play-Policy compliant Attachment Manager (F-12):
 * - Images via Android Photo Picker (zero storage permission), max 10MB, compressed to max 1600px/85%
 * - Files via SAF OpenDocument, max 20MB, opened via FileProvider
 * - Audio via MediaRecorder (runtime RECORD_AUDIO permission), played with MediaPlayer
 */
@Composable
fun TaskAttachmentsSection(
    vm: ShichengViewModel,
    taskId: Long,
    attachments: List<TaskAttachmentEntity>,
    onOpenImageCrop: (Long) -> Unit,
    readOnly: Boolean = false
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var previewImageAttachment by remember { mutableStateOf<TaskAttachmentEntity?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var isAudioBusy by remember { mutableStateOf(false) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordingFile by remember { mutableStateOf<File?>(null) }
    var playingAttachmentId by remember { mutableStateOf<Long?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    val disposedFlag = remember { AtomicBoolean(false) }

    DisposableEffect(Unit) {
        onDispose {
            disposedFlag.set(true)
            val mr = recorder
            val orphan = recordingFile
            val mp = player
            recorder = null
            recordingFile = null
            isRecording = false
            player = null
            playingAttachmentId = null
            if (mr != null || orphan != null || mp != null) {
                CoroutineScope(Dispatchers.IO).launch {
                    runCatching { mr?.stop() }
                    runCatching { mr?.release() }
                    if (orphan != null) {
                        runCatching { orphan.delete() }
                    }
                    runCatching { mp?.stop() }
                    runCatching { mp?.release() }
                }
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) { savePickedImage(context, uri) }
            result.onSuccess { (file, name) ->
                val insertedId = vm.repo.addAttachment(
                    TaskAttachmentEntity(
                        taskId = taskId,
                        type = AttachmentType.IMAGE,
                        displayName = name,
                        filePath = file.absolutePath,
                        sizeBytes = file.length()
                    )
                )
                if (insertedId > 0L) {
                    vm.showMessage("已添加图片附件")
                } else {
                    withContext(Dispatchers.IO) { runCatching { file.delete() } }
                    vm.showMessage("当前任务不可编辑，无法添加附件")
                }
            }.onFailure { vm.showMessage(it.message ?: "图片导入失败") }
        }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) { savePickedFile(context, uri) }
            result.onSuccess { (file, name) ->
                val insertedId = vm.repo.addAttachment(
                    TaskAttachmentEntity(
                        taskId = taskId,
                        type = AttachmentType.FILE,
                        displayName = name,
                        filePath = file.absolutePath,
                        sizeBytes = file.length()
                    )
                )
                if (insertedId > 0L) {
                    vm.showMessage("已添加文件附件")
                } else {
                    withContext(Dispatchers.IO) { runCatching { file.delete() } }
                    vm.showMessage("当前任务不可编辑，无法添加附件")
                }
            }.onFailure { vm.showMessage(it.message ?: "文件导入失败") }
        }
    }

    fun stopAudioPlayback() {
        val current = player
        player = null
        playingAttachmentId = null
        if (current != null) {
            CoroutineScope(Dispatchers.IO).launch {
                runCatching { current.stop() }
                runCatching { current.release() }
            }
        }
    }

    fun startRecording() {
        if (isAudioBusy || isRecording) return
        isAudioBusy = true
        stopAudioPlayback()
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                val dir = File(context.filesDir, "attachments").apply { mkdirs() }
                val outFile = File(dir, "audio_${System.currentTimeMillis()}.m4a")
                var mr: MediaRecorder? = null
                try {
                    mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
                    mr.setAudioSource(MediaRecorder.AudioSource.MIC)
                    mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    mr.setOutputFile(outFile.absolutePath)
                    mr.prepare()
                    mr.start()
                    Result.success(mr to outFile)
                } catch (t: Throwable) {
                    runCatching { mr?.release() }
                    runCatching { outFile.delete() }
                    Result.failure(t)
                }
            }
            result.onSuccess { (mr, outFile) ->
                if (disposedFlag.get()) {
                    CoroutineScope(Dispatchers.IO).launch {
                        runCatching { mr.stop() }
                        runCatching { mr.release() }
                        runCatching { outFile.delete() }
                    }
                } else {
                    recorder = mr
                    recordingFile = outFile
                    isRecording = true
                }
            }.onFailure { t ->
                recorder = null
                recordingFile = null
                isRecording = false
                vm.showMessage("录音启动失败：${t.message}")
            }
            isAudioBusy = false
        }
    }

    fun stopRecordingAndSave() {
        if (isAudioBusy) return
        val mr = recorder
        val file = recordingFile
        recorder = null
        recordingFile = null
        isRecording = false
        if (mr == null && file == null) return
        isAudioBusy = true
        scope.launch {
            try {
                val savedBytes = withContext(Dispatchers.IO) {
                    var stoppedCleanly = false
                    try {
                        mr?.stop()
                        stoppedCleanly = true
                    } catch (_: Throwable) {
                        runCatching { file?.delete() }
                    } finally {
                        runCatching { mr?.release() }
                    }
                    if (stoppedCleanly && file != null && file.exists() && file.length() > 0L) {
                        file.length()
                    } else {
                        if (stoppedCleanly) runCatching { file?.delete() }
                        if (!stoppedCleanly) -1L else 0L
                    }
                }
                if (savedBytes > 0L && file != null) {
                    val insertedId = vm.repo.addAttachment(
                        TaskAttachmentEntity(
                            taskId = taskId,
                            type = AttachmentType.AUDIO,
                            displayName = "语音_${file.nameWithoutExtension.takeLast(6)}.m4a",
                            filePath = file.absolutePath,
                            sizeBytes = savedBytes
                        )
                    )
                    if (insertedId > 0L) {
                        vm.showMessage("已保存语音附件")
                    } else {
                        withContext(Dispatchers.IO) { runCatching { file.delete() } }
                        vm.showMessage("当前任务不可编辑，无法添加附件")
                    }
                } else if (savedBytes < 0L) {
                    vm.showMessage("录音过短或保存失败")
                }
            } finally {
                isAudioBusy = false
            }
        }
    }

    val audioPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording() else vm.showMessage("需要麦克风权限才能录制语音附件")
    }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("附件（${attachments.size}）", style = MaterialTheme.typography.labelLarge)
            if (!readOnly) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AttachmentActionTile(
                        icon = Icons.Default.Image,
                        label = "图片",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("attachment_add_image"),
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    )
                    AttachmentActionTile(
                        icon = Icons.Default.AttachFile,
                        label = "文件",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("attachment_add_file"),
                        onClick = { filePicker.launch(arrayOf("*/*")) }
                    )
                    AttachmentActionTile(
                        icon = if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
                        label = if (isRecording) "停止录音" else "语音",
                        containerColor = if (isRecording) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = if (isRecording) MaterialTheme.colorScheme.onErrorContainer
                        else MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("attachment_record_audio"),
                        onClick = {
                            if (isRecording) {
                                stopRecordingAndSave()
                            } else {
                                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                if (granted) startRecording() else audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    )
                }
            }

            attachments.forEach { att ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                when (att.type) {
                                    AttachmentType.IMAGE -> previewImageAttachment = att
                                    AttachmentType.FILE -> openFileAttachment(context, att) { vm.showMessage(it) }
                                    AttachmentType.AUDIO -> {
                                        if (playingAttachmentId == att.id) {
                                            stopAudioPlayback()
                                        } else if (!isAudioBusy && !isRecording) {
                                            isAudioBusy = true
                                            stopAudioPlayback()
                                            scope.launch {
                                                try {
                                                    val preparedResult = withContext(Dispatchers.IO) {
                                                        val audioFile = File(att.filePath)
                                                        if (!audioFile.exists() || audioFile.length() <= 0L) {
                                                            Result.failure<MediaPlayer>(IllegalStateException("语音文件不存在或已损坏"))
                                                        } else {
                                                            var mp: MediaPlayer? = null
                                                            try {
                                                                mp = MediaPlayer().apply {
                                                                    setDataSource(audioFile.absolutePath)
                                                                    prepare()
                                                                }
                                                                Result.success(mp)
                                                            } catch (t: Throwable) {
                                                                runCatching { mp?.release() }
                                                                Result.failure(t)
                                                            }
                                                        }
                                                    }
                                                    preparedResult.onSuccess { mp ->
                                                        if (disposedFlag.get()) {
                                                            CoroutineScope(Dispatchers.IO).launch { runCatching { mp.release() } }
                                                        } else {
                                                            mp.setOnCompletionListener { completed ->
                                                                if (player === completed) {
                                                                    player = null
                                                                    playingAttachmentId = null
                                                                }
                                                                CoroutineScope(Dispatchers.IO).launch { runCatching { completed.release() } }
                                                            }
                                                            mp.setOnErrorListener { failed, _, _ ->
                                                                if (player === failed) {
                                                                    player = null
                                                                    playingAttachmentId = null
                                                                }
                                                                CoroutineScope(Dispatchers.IO).launch { runCatching { failed.release() } }
                                                                vm.showMessage("语音播放失败")
                                                                true
                                                            }
                                                            try {
                                                                mp.start()
                                                                player = mp
                                                                playingAttachmentId = att.id
                                                            } catch (_: Throwable) {
                                                                CoroutineScope(Dispatchers.IO).launch { runCatching { mp.release() } }
                                                                player = null
                                                                playingAttachmentId = null
                                                                vm.showMessage("无法播放该语音附件")
                                                            }
                                                        }
                                                    }.onFailure { err ->
                                                        player = null
                                                        playingAttachmentId = null
                                                        val msg = if (err is IllegalStateException && err.message != null) {
                                                            err.message!!
                                                        } else {
                                                            "无法播放该语音附件"
                                                        }
                                                        vm.showMessage(msg)
                                                    }
                                                } finally {
                                                    isAudioBusy = false
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when (att.type) {
                            AttachmentType.IMAGE -> {
                                AsyncImage(
                                    model = File(att.filePath),
                                    contentDescription = att.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp))
                                )
                            }
                            AttachmentType.FILE -> Icon(Icons.Default.InsertDriveFile, contentDescription = null, modifier = Modifier.size(32.dp))
                            AttachmentType.AUDIO -> Icon(
                                if (playingAttachmentId == att.id) Icons.Default.PauseCircle else Icons.Default.PlayCircle,
                                contentDescription = "播放语音",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(att.displayName, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                            Text("${(att.sizeBytes / 1024).coerceAtLeast(1)} KB", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (!readOnly) {
                            if (att.type == AttachmentType.IMAGE) {
                                IconButton(onClick = { onOpenImageCrop(att.id) }) {
                                    Icon(Icons.Default.Crop, contentDescription = "裁剪图片", modifier = Modifier.size(20.dp))
                                }
                            }
                            IconButton(onClick = {
                                if (playingAttachmentId == att.id) {
                                    stopAudioPlayback()
                                }
                                scope.launch { vm.repo.deleteAttachment(att) }
                            }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "删除附件", modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    previewImageAttachment?.let { att ->
        Dialog(
            onDismissRequest = { previewImageAttachment = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.scrim) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AsyncImage(
                        model = File(att.filePath),
                        contentDescription = att.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(16.dp)
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!readOnly) {
                            FilledTonalButton(onClick = {
                                val id = att.id
                                previewImageAttachment = null
                                onOpenImageCrop(id)
                            }) { Text("裁剪") }
                        }
                        FilledTonalIconButton(onClick = { previewImageAttachment = null }) {
                            Icon(Icons.Default.Close, contentDescription = "关闭预览")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachmentActionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier.heightIn(min = 58.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private const val MAX_IMAGE_ATTACHMENT_BYTES = 10L * 1024 * 1024
private const val MAX_FILE_ATTACHMENT_BYTES = 20L * 1024 * 1024

private fun copyStreamWithLimit(
    input: java.io.InputStream,
    targetFile: File,
    maxBytes: Long
): Long? {
    val buffer = ByteArray(16 * 1024)
    var total = 0L
    FileOutputStream(targetFile).use { output ->
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                return null
            }
            output.write(buffer, 0, read)
        }
    }
    return total
}

private fun savePickedImage(context: android.content.Context, uri: Uri): Result<Pair<File, String>> {
    val reportedSize = queryFileSize(context, uri)
    if (reportedSize > MAX_IMAGE_ATTACHMENT_BYTES) {
        return Result.failure(IllegalArgumentException("图片超过 10 MB 限制"))
    }
    val name = queryFileName(context, uri) ?: "image_${System.currentTimeMillis()}.jpg"
    val tempFile = File.createTempFile("pick_img_", ".tmp", context.cacheDir)
    var bmp: Bitmap? = null
    var oriented: Bitmap? = null
    var scaled: Bitmap? = null
    return try {
        val stream = context.contentResolver.openInputStream(uri)
            ?: return Result.failure(IllegalStateException("无法读取所选图片"))
        val copied = stream.use { input ->
            copyStreamWithLimit(input, tempFile, MAX_IMAGE_ATTACHMENT_BYTES)
        } ?: return Result.failure(IllegalArgumentException("图片超过 10 MB 限制"))
        if (copied <= 0L) {
            return Result.failure(IllegalStateException("所选图片为空"))
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(tempFile.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return Result.failure(IllegalStateException("无法解码所选图片"))
        }

        var sampleSize = 1
        var halfW = bounds.outWidth / 2
        var halfH = bounds.outHeight / 2
        while (maxOf(halfW / sampleSize, halfH / sampleSize) >= 1600) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        bmp = BitmapFactory.decodeFile(tempFile.absolutePath, decodeOpts)
            ?: return Result.failure(IllegalStateException("无法解码所选图片"))

        val exifOrientation = runCatching {
            ExifInterface(tempFile.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val matrix = Matrix().apply {
            when (exifOrientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    postRotate(90f)
                    postScale(-1f, 1f)
                }
                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    postRotate(270f)
                    postScale(-1f, 1f)
                }
            }
        }
        oriented = if (!matrix.isIdentity) {
            Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
        } else {
            bmp
        }

        val maxDim = maxOf(oriented.width, oriented.height)
        scaled = if (maxDim > 1600) {
            val ratio = 1600f / maxDim.toFloat()
            Bitmap.createScaledBitmap(
                oriented,
                (oriented.width * ratio).toInt().coerceAtLeast(1),
                (oriented.height * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else oriented

        val dir = File(context.filesDir, "attachments").apply { mkdirs() }
        val preservePng = scaled.hasAlpha() && name.lowercase().endsWith(".png")
        val ext = if (preservePng) "png" else "jpg"
        val outFile = File(dir, "img_${System.currentTimeMillis()}.$ext")
        FileOutputStream(outFile).use { fos ->
            if (preservePng) scaled.compress(Bitmap.CompressFormat.PNG, 100, fos)
            else scaled.compress(Bitmap.CompressFormat.JPEG, 85, fos)
        }
        Result.success(outFile to name)
    } catch (t: Throwable) {
        Result.failure(IllegalStateException("图片导入失败：${t.message ?: "未知错误"}"))
    } finally {
        if (scaled != null && scaled !== oriented && scaled !== bmp && !scaled.isRecycled) scaled.recycle()
        if (oriented != null && oriented !== bmp && !oriented.isRecycled) oriented.recycle()
        if (bmp != null && !bmp.isRecycled) bmp.recycle()
        runCatching { tempFile.delete() }
    }
}

private val SAFE_EXT_REGEX = Regex("[^A-Za-z0-9]")

private fun savePickedFile(context: android.content.Context, uri: Uri): Result<Pair<File, String>> {
    val reportedSize = queryFileSize(context, uri)
    if (reportedSize > MAX_FILE_ATTACHMENT_BYTES) {
        return Result.failure(IllegalArgumentException("文件超过 20 MB 限制"))
    }
    val name = queryFileName(context, uri) ?: "file_${System.currentTimeMillis()}"
    val safeExt = name.substringAfterLast('.', "").take(8).replace(SAFE_EXT_REGEX, "")
    val dir = File(context.filesDir, "attachments").apply { mkdirs() }
    val outFile = File(dir, "file_${System.currentTimeMillis()}" + if (safeExt.isNotEmpty()) ".$safeExt" else "")
    return try {
        val stream = context.contentResolver.openInputStream(uri)
            ?: return Result.failure(IllegalStateException("无法读取所选文件"))
        val copied = stream.use { input ->
            copyStreamWithLimit(input, outFile, MAX_FILE_ATTACHMENT_BYTES)
        }
        if (copied == null) {
            runCatching { outFile.delete() }
            Result.failure(IllegalArgumentException("文件超过 20 MB 限制"))
        } else {
            Result.success(outFile to name)
        }
    } catch (t: Throwable) {
        runCatching { outFile.delete() }
        Result.failure(IllegalStateException("文件导入失败：${t.message ?: "未知错误"}"))
    }
}

private fun openFileAttachment(context: android.content.Context, att: TaskAttachmentEntity, onError: (String) -> Unit) {
    val file = File(att.filePath)
    if (!file.exists()) {
        onError("附件文件不存在")
        return
    }
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val mime = context.contentResolver.getType(uri) ?: "*/*"
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "打开附件"))
    } catch (_: Throwable) {
        onError("未找到可打开此文件的应用")
    }
}

private fun queryFileName(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getString(0) else null
        }
    }.getOrNull()
}

private fun queryFileSize(context: android.content.Context, uri: Uri): Long {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else -1L
        } ?: -1L
    }.getOrDefault(-1L)
}
