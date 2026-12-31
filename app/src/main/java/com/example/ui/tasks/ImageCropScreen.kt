package com.example.ui.tasks

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.data.local.TaskAttachmentEntity
import com.example.ui.ShichengViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private enum class CropDragHandle {
    NONE, MOVE, LEFT, RIGHT, TOP, BOTTOM, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT
}

/**
 * Interactive image crop screen (F-12.5):
 * Draggable normalized crop frame; preserves PNG format for .png files, else JPEG 85%.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageCropScreen(
    vm: ShichengViewModel,
    attachmentId: Long,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val bitmapLock = remember { Any() }
    var attachment by remember { mutableStateOf<TaskAttachmentEntity?>(null) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(attachmentId) { mutableStateOf(true) }
    var leftFrac by remember { mutableFloatStateOf(0.1f) }
    var topFrac by remember { mutableFloatStateOf(0.1f) }
    var rightFrac by remember { mutableFloatStateOf(0.9f) }
    var bottomFrac by remember { mutableFloatStateOf(0.9f) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(attachmentId) {
        isLoading = true
        val att = vm.repo.getAttachmentById(attachmentId)
        if (att != null && !vm.repo.isAttachmentParentEditable(att.taskId)) {
            attachment = null
            bitmap = null
            isLoading = false
            vm.showMessage("所属任务位于回收站或已删除，无法裁剪图片")
            onBack()
            return@LaunchedEffect
        }
        attachment = att
        bitmap = if (att != null) {
            withContext(Dispatchers.IO) { decodeSampledBitmap(att.filePath, maxDimensionPx = 2048) }
        } else {
            null
        }
        isLoading = false
    }

    DisposableEffect(bitmap) {
        val currentBmp = bitmap
        onDispose {
            if (currentBmp != null) {
                synchronized(bitmapLock) {
                    if (!currentBmp.isRecycled) {
                        currentBmp.recycle()
                    }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("裁剪图片") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    Button(
                        enabled = bitmap != null && !saving,
                        onClick = {
                            val bmp = bitmap ?: return@Button
                            val att = attachment ?: return@Button
                            saving = true
                            scope.launch {
                                val errorMsg: String? = withContext(Dispatchers.IO) {
                                    runCatching {
                                        if (!vm.repo.isAttachmentParentEditable(att.taskId)) {
                                            return@runCatching "所属任务已移入回收站或已删除，未保存裁剪"
                                        }
                                        val cropped = synchronized(bitmapLock) {
                                            if (bmp.isRecycled) return@runCatching "图片资源已释放，请重试"
                                            val x = (bmp.width * leftFrac).toInt().coerceIn(0, bmp.width - 1)
                                            val y = (bmp.height * topFrac).toInt().coerceIn(0, bmp.height - 1)
                                            val w = (bmp.width * (rightFrac - leftFrac)).toInt().coerceIn(1, bmp.width - x)
                                            val h = (bmp.height * (bottomFrac - topFrac)).toInt().coerceIn(1, bmp.height - y)
                                            Bitmap.createBitmap(bmp, x, y, w, h)
                                        }
                                        val oldFile = File(att.filePath)
                                        val isPng = oldFile.extension.equals("png", ignoreCase = true)
                                        val ext = if (isPng) "png" else "jpg"
                                        val targetDir = oldFile.parentFile ?: oldFile.absoluteFile.parentFile
                                        val croppedFile = File(
                                            targetDir,
                                            "crop-${System.currentTimeMillis()}-${att.id}.$ext"
                                        )
                                        val compressedOk = try {
                                            if (cropped === bmp) {
                                                synchronized(bitmapLock) {
                                                    if (bmp.isRecycled) return@runCatching "图片资源已释放，请重试"
                                                    FileOutputStream(croppedFile).use { fos ->
                                                        if (isPng) bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
                                                        else bmp.compress(Bitmap.CompressFormat.JPEG, 85, fos)
                                                    }
                                                }
                                            } else {
                                                FileOutputStream(croppedFile).use { fos ->
                                                    if (isPng) cropped.compress(Bitmap.CompressFormat.PNG, 100, fos)
                                                    else cropped.compress(Bitmap.CompressFormat.JPEG, 85, fos)
                                                }
                                            }
                                        } finally {
                                            if (cropped !== bmp && !cropped.isRecycled) {
                                                cropped.recycle()
                                            }
                                        }
                                        if (!compressedOk || !croppedFile.exists() || croppedFile.length() <= 0L) {
                                            runCatching { croppedFile.delete() }
                                            return@runCatching "裁剪保存失败"
                                        }
                                        val updated = try {
                                            vm.repo.updateAttachment(
                                                att.copy(
                                                    filePath = croppedFile.absolutePath,
                                                    sizeBytes = croppedFile.length()
                                                )
                                            )
                                        } catch (t: Throwable) {
                                            runCatching { croppedFile.delete() }
                                            throw t
                                        }
                                        if (!updated) {
                                            runCatching { croppedFile.delete() }
                                            return@runCatching "所属任务已移入回收站或附件已失效，未保存裁剪"
                                        }
                                        if (oldFile.absolutePath != croppedFile.absolutePath) {
                                            runCatching { oldFile.delete() }
                                        }
                                        null
                                    }.getOrElse { "裁剪保存失败" }
                                }
                                saving = false
                                if (errorMsg == null) {
                                    vm.showMessage("图片裁剪已保存")
                                    onBack()
                                } else {
                                    vm.showMessage(errorMsg)
                                }
                            }
                        },
                        modifier = Modifier.testTag("crop_save_button")
                    ) { Text(if (saving) "保存中…" else "完成裁剪") }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(Color.Black),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            val bmp = bitmap
            if (isLoading) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White)
                }
            } else if (bmp == null) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("无法加载图片", color = Color.White)
                }
            } else {
                val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .aspectRatio(bmp.width.toFloat() / bmp.height.toFloat())
                            .fillMaxSize()
                            .onSizeChanged { boxSize = it }
                            .pointerInput(Unit) {
                                var activeHandle = CropDragHandle.NONE
                                val minSize = 0.15f
                                detectDragGestures(
                                    onDragStart = { startOffset ->
                                        if (boxSize.width <= 0 || boxSize.height <= 0) {
                                            activeHandle = CropDragHandle.NONE
                                            return@detectDragGestures
                                        }
                                        val posX = startOffset.x / boxSize.width.toFloat()
                                        val posY = startOffset.y / boxSize.height.toFloat()
                                        val touchPx = 30.dp.toPx()
                                        val tolX = (touchPx / boxSize.width.toFloat())
                                            .coerceIn(0.04f, ((rightFrac - leftFrac) * 0.35f).coerceAtLeast(0.04f))
                                        val tolY = (touchPx / boxSize.height.toFloat())
                                            .coerceIn(0.04f, ((bottomFrac - topFrac) * 0.35f).coerceAtLeast(0.04f))

                                        val distL = kotlin.math.abs(posX - leftFrac)
                                        val distR = kotlin.math.abs(posX - rightFrac)
                                        val distT = kotlin.math.abs(posY - topFrac)
                                        val distB = kotlin.math.abs(posY - bottomFrac)

                                        val withinYBand = posY >= topFrac - tolY && posY <= bottomFrac + tolY
                                        val withinXBand = posX >= leftFrac - tolX && posX <= rightFrac + tolX

                                        val hitLeft = withinYBand && distL <= tolX && distL <= distR
                                        val hitRight = withinYBand && distR <= tolX && distR < distL
                                        val hitTop = withinXBand && distT <= tolY && distT <= distB
                                        val hitBottom = withinXBand && distB <= tolY && distB < distT

                                        activeHandle = when {
                                            hitLeft && hitTop -> CropDragHandle.TOP_LEFT
                                            hitRight && hitTop -> CropDragHandle.TOP_RIGHT
                                            hitLeft && hitBottom -> CropDragHandle.BOTTOM_LEFT
                                            hitRight && hitBottom -> CropDragHandle.BOTTOM_RIGHT
                                            hitLeft -> CropDragHandle.LEFT
                                            hitRight -> CropDragHandle.RIGHT
                                            hitTop -> CropDragHandle.TOP
                                            hitBottom -> CropDragHandle.BOTTOM
                                            posX in leftFrac..rightFrac && posY in topFrac..bottomFrac -> CropDragHandle.MOVE
                                            else -> CropDragHandle.NONE
                                        }
                                    },
                                    onDragEnd = { activeHandle = CropDragHandle.NONE },
                                    onDragCancel = { activeHandle = CropDragHandle.NONE },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        if (boxSize.width <= 0 || boxSize.height <= 0 || activeHandle == CropDragHandle.NONE) {
                                            return@detectDragGestures
                                        }
                                        val dx = dragAmount.x / boxSize.width.toFloat()
                                        val dy = dragAmount.y / boxSize.height.toFloat()
                                        when (activeHandle) {
                                            CropDragHandle.LEFT -> {
                                                leftFrac = (leftFrac + dx).coerceIn(0f, rightFrac - minSize)
                                            }
                                            CropDragHandle.RIGHT -> {
                                                rightFrac = (rightFrac + dx).coerceIn(leftFrac + minSize, 1f)
                                            }
                                            CropDragHandle.TOP -> {
                                                topFrac = (topFrac + dy).coerceIn(0f, bottomFrac - minSize)
                                            }
                                            CropDragHandle.BOTTOM -> {
                                                bottomFrac = (bottomFrac + dy).coerceIn(topFrac + minSize, 1f)
                                            }
                                            CropDragHandle.TOP_LEFT -> {
                                                leftFrac = (leftFrac + dx).coerceIn(0f, rightFrac - minSize)
                                                topFrac = (topFrac + dy).coerceIn(0f, bottomFrac - minSize)
                                            }
                                            CropDragHandle.TOP_RIGHT -> {
                                                rightFrac = (rightFrac + dx).coerceIn(leftFrac + minSize, 1f)
                                                topFrac = (topFrac + dy).coerceIn(0f, bottomFrac - minSize)
                                            }
                                            CropDragHandle.BOTTOM_LEFT -> {
                                                leftFrac = (leftFrac + dx).coerceIn(0f, rightFrac - minSize)
                                                bottomFrac = (bottomFrac + dy).coerceIn(topFrac + minSize, 1f)
                                            }
                                            CropDragHandle.BOTTOM_RIGHT -> {
                                                rightFrac = (rightFrac + dx).coerceIn(leftFrac + minSize, 1f)
                                                bottomFrac = (bottomFrac + dy).coerceIn(topFrac + minSize, 1f)
                                            }
                                            CropDragHandle.MOVE -> {
                                                val w = rightFrac - leftFrac
                                                val h = bottomFrac - topFrac
                                                val nl = (leftFrac + dx).coerceIn(0f, 1f - w)
                                                val nt = (topFrac + dy).coerceIn(0f, 1f - h)
                                                leftFrac = nl
                                                rightFrac = nl + w
                                                topFrac = nt
                                                bottomFrac = nt + h
                                            }
                                            CropDragHandle.NONE -> Unit
                                        }
                                    }
                                )
                            }
                    ) {
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = "待裁剪图片",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val l = size.width * leftFrac
                            val t = size.height * topFrac
                            val r = size.width * rightFrac
                            val b = size.height * bottomFrac
                            // Dim outside regions
                            val dim = Color.Black.copy(alpha = 0.55f)
                            drawRect(dim, Offset.Zero, Size(size.width, t))
                            drawRect(dim, Offset(0f, b), Size(size.width, size.height - b))
                            drawRect(dim, Offset(0f, t), Size(l, b - t))
                            drawRect(dim, Offset(r, t), Size(size.width - r, b - t))
                            // Frame border + rule-of-thirds grid
                            drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(width = 4f))
                            val gw = (r - l) / 3f
                            val gh = (b - t) / 3f
                            for (i in 1..2) {
                                drawLine(Color.White.copy(alpha = 0.45f), Offset(l + gw * i, t), Offset(l + gw * i, b), 1.5f)
                                drawLine(Color.White.copy(alpha = 0.45f), Offset(l, t + gh * i), Offset(r, t + gh * i), 1.5f)
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                TextButton(onClick = { leftFrac = 0f; topFrac = 0f; rightFrac = 1f; bottomFrac = 1f }) {
                    Text("全图", color = Color.White)
                }
                TextButton(onClick = { leftFrac = 0.12f; topFrac = 0.12f; rightFrac = 0.88f; bottomFrac = 0.88f }) {
                    Text("居中裁切", color = Color.White)
                }
            }
        }
    }
}

private fun decodeSampledBitmap(filePath: String, maxDimensionPx: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(filePath, bounds)
    val srcW = bounds.outWidth
    val srcH = bounds.outHeight
    if (srcW <= 0 || srcH <= 0) return null
    var sampleSize = 1
    while ((srcW / sampleSize) > maxDimensionPx || (srcH / sampleSize) > maxDimensionPx) {
        sampleSize *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
    }
    return runCatching { BitmapFactory.decodeFile(filePath, decodeOpts) }.getOrNull()
}
