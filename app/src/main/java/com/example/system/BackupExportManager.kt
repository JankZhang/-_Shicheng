package com.example.system

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.util.JsonReader
import android.util.JsonToken
import androidx.room.withTransaction
import com.example.BuildConfig
import com.example.core.DateTimeUtil
import com.example.data.local.*
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

data class LocalBackupFileInfo(
    val file: File,
    val kind: String, // "自动备份" / "导入前快照" / "升级前快照"
    val timestamp: Long,
    val itemCount: Int,
    val schemaVersion: Int
)

data class IcsImportSummary(
    val importedCount: Int,
    val skippedDuplicateCount: Int,
    val failedReasons: List<String>,
    val skippedCancelledCount: Int = 0
)

data class DeletedTaskRecoveryResult(
    val recoveredCompletedLedgerCount: Int,
    val recoveredMitSnapshotsCount: Int,
    val scannedBackupCount: Int
)

class BackupExportManager(
    private val context: Context,
    private val db: ShichengDatabase,
    private val prefs: PreferencesRepository,
    private val onBeforeRestore: suspend () -> Unit = {},
    private val onRestored: suspend () -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val backupOpMutex = Mutex()
    private val debounceLock = Any()
    private var debounceJob: Job? = null
    private var firstMutationInWindowAt: Long = 0L

    private fun autoDir(): File = File(context.filesDir, "backups/auto").apply { mkdirs() }
    private fun preImportDir(): File = File(context.filesDir, "backups/pre_import").apply { mkdirs() }
    private fun preUpgradeDir(): File = File(context.filesDir, "backups/pre_upgrade").apply { mkdirs() }
    private fun attachmentsDir(): File = File(context.filesDir, "attachments").apply { mkdirs() }

    /**
     * F-26.2: 30-second debounce, max 10-minute wait, rolling 7 backups.
     */
    fun notifyDataMutated() {
        val now = System.currentTimeMillis()
        var triggerImmediate = false
        synchronized(debounceLock) {
            if (firstMutationInWindowAt == 0L) {
                firstMutationInWindowAt = now
            }
            val elapsed = now - firstMutationInWindowAt
            if (elapsed >= 10 * 60_000L) {
                debounceJob?.cancel()
                debounceJob = null
                firstMutationInWindowAt = 0L
                triggerImmediate = true
            } else {
                debounceJob?.cancel()
                debounceJob = scope.launch {
                    delay(30_000L)
                    synchronized(debounceLock) {
                        firstMutationInWindowAt = 0L
                    }
                    performAutoBackup()
                }
            }
        }
        if (triggerImmediate) {
            scope.launch { performAutoBackup() }
        }
    }

    private data class CachedBackupMeta(
        val lastModified: Long,
        val length: Long,
        val schemaVersion: Int,
        val itemCount: Int
    )

    private val backupMetaCache = ConcurrentHashMap<String, CachedBackupMeta>()

    private suspend fun writeBackupAtomically(target: File): Int {
        val parent = target.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        val tmp = File(parent, "${target.name}.tmp")
        try {
            val activeCount = BufferedWriter(
                OutputStreamWriter(FileOutputStream(tmp), Charsets.UTF_8),
                32 * 1024
            ).use { writer ->
                writeBackupSnapshot(writer)
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            return activeCount
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            throw t
        }
    }

    suspend fun performAutoBackup(): Result<Int> = withContext(Dispatchers.IO) {
        backupOpMutex.withLock {
            try {
                val file = File(autoDir(), "auto-${DateTimeUtil.formatBackupStamp()}.json")
                val activeCount = writeBackupAtomically(file)
                trimDir(autoDir(), 7)
                val totalFiles = autoDir().listFiles()?.size ?: 1
                prefs.recordBackupResult(System.currentTimeMillis(), totalFiles, "")
                Result.success(activeCount)
            } catch (t: Throwable) {
                val msg = t.message ?: "写入失败"
                prefs.recordBackupResult(0L, 0, msg)
                db.utilityDao().insertNotification(
                    NotificationRecordEntity(
                        category = NotificationCategory.SYSTEM,
                        title = "自动备份失败",
                        body = "自动备份写入异常：$msg"
                    )
                )
                Result.failure(t)
            }
        }
    }

    suspend fun checkAndCreatePreUpgradeSnapshot() = withContext(Dispatchers.IO) {
        backupOpMutex.withLock {
            val pref = prefs.getSnapshot()
            val currentVersion = BuildConfig.VERSION_CODE
            if (pref.lastVersionCode in 1 until currentVersion) {
                runCatching {
                    val file = File(preUpgradeDir(), "upgrade-v${pref.lastVersionCode}-${DateTimeUtil.formatBackupStamp()}.json")
                    writeBackupAtomically(file)
                    trimDir(preUpgradeDir(), 3)
                }
            }
            if (pref.lastVersionCode != currentVersion) {
                prefs.setLastVersionCode(currentVersion)
            }
        }
    }

    private suspend fun createPreImportSnapshot(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(preImportDir(), "pre-import-${DateTimeUtil.formatBackupStamp()}.json")
            writeBackupAtomically(file)
            trimDir(preImportDir(), 3)
            true
        }.getOrDefault(false)
    }

    private fun readBackupMetaStreaming(file: File): Pair<Int, Int> {
        var schemaVersion = 1
        var foundSchema = false
        var activeCount: Int? = null
        var tasksFallbackCount = 0
        JsonReader(file.bufferedReader(Charsets.UTF_8)).use { reader ->
            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "schemaVersion" -> {
                        schemaVersion = reader.nextInt()
                        foundSchema = true
                    }
                    "activeCount" -> {
                        activeCount = reader.nextInt()
                    }
                    "tasks" -> {
                        if (activeCount == null) {
                            reader.beginArray()
                            while (reader.hasNext()) {
                                reader.skipValue()
                                tasksFallbackCount++
                            }
                            reader.endArray()
                        } else {
                            reader.skipValue()
                        }
                    }
                    else -> reader.skipValue()
                }
                if (foundSchema && activeCount != null) {
                    return schemaVersion to activeCount!!
                }
            }
            reader.endObject()
        }
        return schemaVersion to (activeCount ?: tasksFallbackCount)
    }

    fun listRestorableBackups(): List<LocalBackupFileInfo> {
        val items = mutableListOf<LocalBackupFileInfo>()
        val seenPaths = mutableSetOf<String>()
        fun scan(dir: File, kind: String) {
            dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }?.forEach { file ->
                val path = file.absolutePath
                seenPaths.add(path)
                val lastMod = file.lastModified()
                val fileLen = file.length()
                val cached = backupMetaCache[path]
                val meta = if (cached != null && cached.lastModified == lastMod && cached.length == fileLen) {
                    cached.schemaVersion to cached.itemCount
                } else {
                    val parsed = runCatching {
                        readBackupMetaStreaming(file)
                    }.getOrDefault(1 to 0)
                    backupMetaCache[path] = CachedBackupMeta(lastMod, fileLen, parsed.first, parsed.second)
                    parsed
                }
                items.add(
                    LocalBackupFileInfo(
                        file = file,
                        kind = kind,
                        timestamp = lastMod,
                        itemCount = meta.second,
                        schemaVersion = meta.first
                    )
                )
            }
        }
        scan(autoDir(), "自动备份")
        scan(preImportDir(), "导入前快照")
        scan(preUpgradeDir(), "升级前快照")
        backupMetaCache.keys.retainAll(seenPaths)
        return items.sortedByDescending { it.timestamp }
    }

    suspend fun restoreFromLocalBackup(file: File): Result<Int> = withContext(Dispatchers.IO) {
        backupOpMutex.withLock {
            val raw = runCatching { file.readText() }.getOrElse {
                return@withLock Result.failure(IllegalStateException("无法读取备份文件：${it.message}"))
            }
            importJsonString(raw)
        }
    }

    private data class BackupRecoveryData(
        val completedRecords: List<CompletedTaskRecordEntity>,
        val completedTasks: List<CompletedTaskRecordEntity>
    )

    private fun readRecoveryDataStreaming(file: File): BackupRecoveryData {
        val records = mutableListOf<CompletedTaskRecordEntity>()
        val tasks = mutableListOf<CompletedTaskRecordEntity>()
        JsonReader(file.bufferedReader(Charsets.UTF_8)).use { reader ->
            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "completedTaskRecords" -> {
                        if (reader.peek() == JsonToken.BEGIN_ARRAY) {
                            reader.beginArray()
                            while (reader.hasNext()) {
                                var tid = 0L
                                var title = ""
                                var tagsCsv = ""
                                var createdAt = 0L
                                var completedAt = 0L
                                reader.beginObject()
                                while (reader.hasNext()) {
                                    when (reader.nextName()) {
                                        "taskId" -> tid = if (reader.peek() == JsonToken.NULL) { reader.nextNull(); 0L } else reader.nextLong()
                                        "title" -> title = if (reader.peek() == JsonToken.NULL) { reader.nextNull(); "" } else reader.nextString()
                                        "tagsCsv" -> tagsCsv = if (reader.peek() == JsonToken.NULL) { reader.nextNull(); "" } else reader.nextString()
                                        "createdAt" -> createdAt = if (reader.peek() == JsonToken.NULL) { reader.nextNull(); 0L } else reader.nextLong()
                                        "completedAt" -> completedAt = if (reader.peek() == JsonToken.NULL) { reader.nextNull(); 0L } else reader.nextLong()
                                        else -> reader.skipValue()
                                    }
                                }
                                reader.endObject()
                                if (completedAt > 0L) {
                                    records.add(
                                        CompletedTaskRecordEntity(
                                            taskId = tid,
                                            title = title,
                                            tagsCsv = tagsCsv,
                                            createdAt = if (createdAt > 0L) createdAt else completedAt,
                                            completedAt = completedAt
                                        )
                                    )
                                }
                            }
                            reader.endArray()
                        } else {
                            reader.skipValue()
                        }
                    }
                    "tasks" -> {
                        if (reader.peek() == JsonToken.BEGIN_ARRAY) {
                            reader.beginArray()
                            while (reader.hasNext()) {
                                var tid = -1L
                                var isNote = false
                                var status = TaskStatus.TODO
                                var title = ""
                                var tagsCsv = ""
                                var createdAt = 0L
                                var updatedAt = 0L
                                var completedAt: Long? = null
                                reader.beginObject()
                                while (reader.hasNext()) {
                                    when (reader.nextName()) {
                                        "id" -> tid = if (reader.peek() == JsonToken.NULL) { reader.nextNull(); -1L } else reader.nextLong()
                                        "isNote" -> isNote = if (reader.peek() == JsonToken.NULL) { reader.nextNull(); false } else reader.nextBoolean()
                                        "status" -> status = if (reader.peek() == JsonToken.NULL) { reader.nextNull(); TaskStatus.TODO } else reader.nextInt()
                                        "title" -> title = if (reader.peek() == JsonToken.NULL) { reader.nextNull(); "" } else reader.nextString()
                                        "tagsCsv" -> tagsCsv = if (reader.peek() == JsonToken.NULL) { reader.nextNull(); "" } else reader.nextString()
                                        "createdAt" -> createdAt = if (reader.peek() == JsonToken.NULL) { reader.nextNull(); 0L } else reader.nextLong()
                                        "updatedAt" -> updatedAt = if (reader.peek() == JsonToken.NULL) { reader.nextNull(); 0L } else reader.nextLong()
                                        "completedAt" -> completedAt = if (reader.peek() == JsonToken.NULL) { reader.nextNull(); null } else reader.nextLong()
                                        else -> reader.skipValue()
                                    }
                                }
                                reader.endObject()
                                val wasCompleted = status == TaskStatus.DONE || (completedAt != null && completedAt > 0L)
                                if (tid > 0L && !isNote && wasCompleted) {
                                    val doneTs = completedAt
                                        ?: updatedAt.takeIf { it > 0L }
                                        ?: createdAt.takeIf { it > 0L }
                                        ?: System.currentTimeMillis()
                                    tasks.add(
                                        CompletedTaskRecordEntity(
                                            taskId = tid,
                                            title = title,
                                            tagsCsv = tagsCsv,
                                            createdAt = createdAt.takeIf { it > 0L } ?: doneTs,
                                            completedAt = doneTs
                                        )
                                    )
                                }
                            }
                            reader.endArray()
                        } else {
                            reader.skipValue()
                        }
                    }
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
        }
        return BackupRecoveryData(records, tasks)
    }

    /**
     * Non-destructively scans existing local auto-backups & upgrade/import snapshots to backfill
     * permanent completed_task_records (and today's completed MIT snapshots if matching dailyMitTaskIds)
     * for completed tasks that were permanently deleted in v2.0.6 or earlier.
     */
    suspend fun recoverDeletedCompletedRecordsFromLocalBackups(): Result<DeletedTaskRecoveryResult> = withContext(Dispatchers.IO) {
        backupOpMutex.withLock {
            runCatching {
                val backups = listRestorableBackups()
                if (backups.isEmpty()) {
                    return@runCatching DeletedTaskRecoveryResult(0, 0, 0)
                }
                val liveTasksById = db.taskDao().getAllTasksOnce().associateBy { it.id }
                val liveSubtasksById = db.taskDao().getAllSubtasksOnce().associateBy { it.id }
                val existingRecordIds = db.taskDao().getAllCompletedTaskRecordsOnce().map { it.taskId }.toMutableSet()
                val pref = prefs.getSnapshot()
                val today = DateTimeUtil.today()
                val todayIso = today.toIsoString()
                val todayStartMs = today.toStartOfDayMillis()
                val todayEndMs = today.toEndOfDayMillis()
                val todayMitIds = if (pref.dailyMitDateIso == todayIso) pref.dailyMitTaskIds.toSet() else emptySet()
                val existingMitSnapIds = com.example.core.CompletedTaskLedger.parseMitDoneSnapshots(
                    pref.dailyMitDoneSnapshotsJson,
                    todayIso
                ).map { it.taskId }.toMutableSet()

                val recordsToUpsert = mutableListOf<CompletedTaskRecordEntity>()
                val recoveredMitDonePairs = LinkedHashMap<Long, String>()

                backups.forEach { info ->
                    val parsed = runCatching { readRecoveryDataStreaming(info.file) }.getOrNull() ?: return@forEach
                    parsed.completedRecords.forEach { rec ->
                        val tid = rec.taskId
                        val isRecurringRecord = com.example.core.CompletedTaskLedger.isRecurringOccurrenceRecordId(tid) ||
                            com.example.core.CompletedTaskLedger.isRecurringSubtaskOccurrenceRecordId(tid)
                        if (tid <= 0L && !isRecurringRecord) return@forEach
                        val live = if (!isRecurringRecord) liveTasksById[tid] else null
                        if (live != null && live.status == TaskStatus.TODO) return@forEach
                        if (tid !in existingRecordIds) {
                            recordsToUpsert.add(rec)
                            existingRecordIds.add(tid)
                        }
                        if (tid in todayMitIds && tid !in existingMitSnapIds && rec.completedAt in todayStartMs..todayEndMs) {
                            recoveredMitDonePairs[tid] = rec.title.ifBlank { "(无标题)" }
                        }
                    }
                    parsed.completedTasks.forEach { rec ->
                        val tid = rec.taskId
                        val live = liveTasksById[tid]
                        if (live != null && live.status == TaskStatus.TODO) return@forEach
                        if (tid !in existingRecordIds) {
                            recordsToUpsert.add(rec)
                            existingRecordIds.add(tid)
                        }
                        if (tid in todayMitIds && tid !in existingMitSnapIds && rec.completedAt in todayStartMs..todayEndMs) {
                            recoveredMitDonePairs[tid] = rec.title.ifBlank { "(无标题)" }
                        }
                    }
                }

                val recoveredLedger = recordsToUpsert.size
                if (recordsToUpsert.isNotEmpty()) {
                    val taskDao = db.taskDao()
                    db.withTransaction {
                        recordsToUpsert.forEach { taskDao.upsertCompletedTaskRecord(it) }
                    }
                }

                if (recoveredMitDonePairs.isNotEmpty() && pref.dailyMitDateIso == todayIso) {
                    val liveDoneMitIds = todayMitIds.filter { id ->
                        val subId = com.example.core.MitTargetId.subtaskIdOrNull(id)
                        if (subId != null) {
                            val sub = liveSubtasksById[subId]
                            val parent = sub?.let { liveTasksById[it.taskId] }
                            sub != null && sub.isDone && parent != null && !parent.isNote &&
                                (parent.status == TaskStatus.TODO || parent.status == TaskStatus.DONE)
                        } else {
                            val t = liveTasksById[id]
                            t != null && !t.isNote && t.status == TaskStatus.DONE
                        }
                    }
                    val allDoneIds = existingMitSnapIds + recoveredMitDonePairs.keys + liveDoneMitIds
                    val hasUndoneLiveMit = todayMitIds.any { id ->
                        val subId = com.example.core.MitTargetId.subtaskIdOrNull(id)
                        if (subId != null) {
                            val sub = liveSubtasksById[subId]
                            val parent = sub?.let { liveTasksById[it.taskId] }
                            sub != null && !sub.isDone && parent != null && !parent.isNote &&
                                (parent.status == TaskStatus.TODO || parent.status == TaskStatus.DONE)
                        } else {
                            val t = liveTasksById[id]
                            t != null && !t.isNote && t.status == TaskStatus.TODO
                        }
                    }
                    val markAllCleared = !hasUndoneLiveMit && allDoneIds.isNotEmpty()
                    prefs.recordDailyMitDoneSnapshots(
                        dateIso = todayIso,
                        doneItems = recoveredMitDonePairs.entries.map { it.key to it.value },
                        markAllCleared = markAllCleared
                    )
                }

                DeletedTaskRecoveryResult(
                    recoveredCompletedLedgerCount = recoveredLedger,
                    recoveredMitSnapshotsCount = recoveredMitDonePairs.size,
                    scannedBackupCount = backups.size
                )
            }
        }
    }

    suspend fun exportJsonToUri(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        backupOpMutex.withLock {
            try {
                val outStream = context.contentResolver.openOutputStream(uri)
                    ?: return@withLock Result.failure(IllegalStateException("无法打开目标文件"))
                val activeCount = BufferedWriter(OutputStreamWriter(outStream, Charsets.UTF_8), 32 * 1024).use { writer ->
                    writeBackupSnapshot(writer)
                }
                Result.success(activeCount)
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }
    }

    suspend fun importJsonFromUri(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        backupOpMutex.withLock {
            val raw = try {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: return@withLock Result.failure(IllegalStateException("无法读取所选文件"))
            } catch (t: Throwable) {
                return@withLock Result.failure(t)
            }
            importJsonString(raw)
        }
    }

    private suspend fun importJsonString(raw: String): Result<Int> {
        val root = try {
            JSONObject(raw)
        } catch (_: Throwable) {
            return Result.failure(IllegalArgumentException("备份文件损坏或不是有效的拾程 JSON 备份"))
        }
        if (root.optString("app") != "shicheng") {
            return Result.failure(IllegalArgumentException("备份文件损坏或不是有效的拾程 JSON 备份"))
        }
        val schemaVersion = root.optInt("schemaVersion", 0)
        if (schemaVersion > CURRENT_SCHEMA_VERSION) {
            return Result.failure(IllegalArgumentException("该备份来自更新版本（v$schemaVersion），请升级拾程后再导入"))
        }
        val tasksArr = root.optJSONArray("tasks")
        val eventsArr = root.optJSONArray("events")
        val habitsArr = root.optJSONArray("habits")
        val coursesArr = root.optJSONArray("courses")
        val countdownsArr = root.optJSONArray("countdowns")
        if (tasksArr == null && eventsArr == null && habitsArr == null && coursesArr == null && countdownsArr == null) {
            return Result.failure(IllegalArgumentException("备份文件中没有任何可识别数据"))
        }

        // Mandatory pre-import protective snapshot
        if (!createPreImportSnapshot()) {
            return Result.failure(IllegalStateException("无法创建导入前数据快照，已中止导入以保护当前数据"))
        }

        var shouldRecoverOnFailure = false
        var dbCommitted = false
        val newlyWrittenAttachmentFiles = mutableListOf<File>()
        val oldAttachmentPaths = runCatching {
            db.taskDao().getAllAttachmentsOnce().map { it.filePath }.toSet()
        }.getOrDefault(emptySet())
        return try {
            // Prepare restored attachment files BEFORE acquiring the SQLite write lock in withTransaction
            val attachmentsArr = root.optJSONArray("attachments")
            val preparedAttachments = ArrayList<TaskAttachmentEntity>(attachmentsArr?.length() ?: 0)
            if (attachmentsArr != null && attachmentsArr.length() > 0) {
                val attDir = attachmentsDir()
                val attDirCanonicalPrefix = attDir.canonicalPath + File.separator
                val batchTs = System.currentTimeMillis()
                var restoredAttachmentIndex = 0
                attachmentsArr.forEachObj { o ->
                    restoredAttachmentIndex++
                    val attId = o.getLong("id")
                    val name = o.optString("displayName", "attachment")
                    val safeName = name
                        .substringAfterLast('/')
                        .substringAfterLast('\\')
                        .replace("..", "_")
                        .replace(UNSAFE_ATTACHMENT_NAME_REGEX, "_")
                        .trim('.', '_')
                        .take(40)
                        .ifBlank { "file" }
                    val b64 = o.optString("base64")
                    if (b64.isBlank()) return@forEachObj
                    val candidateFile = File(attDir, "restored-$batchTs-$attId-$restoredAttachmentIndex-$safeName")
                    val targetFile = if (candidateFile.canonicalPath.startsWith(attDirCanonicalPrefix)) {
                        candidateFile
                    } else {
                        File(attDir, "restored-$batchTs-$attId-$restoredAttachmentIndex.bin")
                    }
                    val written = runCatching {
                        val decoded = Base64.decode(b64, Base64.NO_WRAP)
                        targetFile.writeBytes(decoded)
                        newlyWrittenAttachmentFiles.add(targetFile)
                        true
                    }.getOrElse {
                        runCatching { targetFile.delete() }
                        false
                    }
                    if (written) {
                        preparedAttachments.add(
                            TaskAttachmentEntity(
                                id = attId, taskId = o.getLong("taskId"), type = o.optInt("type"),
                                displayName = name, filePath = targetFile.absolutePath,
                                sizeBytes = o.optLong("sizeBytes", targetFile.length()), createdAt = o.optLong("createdAt")
                            )
                        )
                    }
                }
            }

            // Cancel existing OS alarms and WorkManager jobs while old ScheduledAlarmEntity rows still exist
            shouldRecoverOnFailure = true
            onBeforeRestore()
            var importedVisibleCount = 0
            db.withTransaction {
                db.clearAllTables()

                root.optJSONArray("listGroups")?.forEachObj { o ->
                    db.organizationDao().insertListGroup(TaskListGroupEntity(o.getLong("id"), o.getString("name"), o.optInt("sortOrder")))
                }
                root.optJSONArray("lists")?.forEachObj { o ->
                    db.organizationDao().insertList(
                        TaskListEntity(
                            id = o.getLong("id"),
                            name = o.getString("name"),
                            groupId = o.optNullableLong("groupId"),
                            sortOrder = o.optInt("sortOrder"),
                            isDefault = o.optBoolean("isDefault")
                        )
                    )
                }
                root.optJSONArray("sections")?.forEachObj { o ->
                    db.organizationDao().insertSection(
                        TaskSectionEntity(o.getLong("id"), o.getLong("listId"), o.getString("name"), o.optInt("sortOrder"))
                    )
                }
                root.optJSONArray("tags")?.forEachObj { o ->
                    db.organizationDao().insertTagReplace(TagEntity(o.getLong("id"), o.getString("name"), o.getLong("colorArgb")))
                }
                root.optJSONArray("smartLists")?.forEachObj { o ->
                    db.organizationDao().insertSmartList(
                        SmartListEntity(
                            o.getLong("id"), o.getString("name"), o.optInt("statusFilter", 1),
                            o.optInt("minPriority", 0), o.optInt("dueFilter", 0), o.optString("tagContains"), o.optLong("createdAt")
                        )
                    )
                }
                root.optJSONArray("kanbanColumns")?.forEachObj { o ->
                    db.organizationDao().insertKanbanColumn(KanbanColumnEntity(o.getLong("id"), o.getString("name"), o.optInt("sortOrder")))
                }
                root.optJSONArray("templates")?.forEachObj { o ->
                    db.organizationDao().insertTemplate(
                        TaskTemplateEntity(
                            id = o.getLong("id"), name = o.getString("name"), title = o.getString("title"),
                            content = o.optString("content"), listId = o.optNullableLong("listId"),
                            priority = o.optInt("priority"), tagsCsv = o.optString("tagsCsv"),
                            quadrant = o.optInt("quadrant"), isAllDay = o.optBoolean("isAllDay"),
                            hasDueTime = o.optBoolean("hasDueTime", true), defaultTimeHm = o.optNullableString("defaultTimeHm"),
                            recurrenceRule = o.optNullableString("recurrenceRule"),
                            subtasksJson = o.optString("subtasksJson", "[]"), remindersJson = o.optString("remindersJson", "[]"),
                            createdAt = o.optLong("createdAt")
                        )
                    )
                }
                val completedRecordsArr = root.optJSONArray("completedTaskRecords")
                val importedCompletedRecordIds = HashSet<Long>(completedRecordsArr?.length() ?: 0)
                completedRecordsArr?.forEachObj { o ->
                    val recTaskId = o.getLong("taskId")
                    importedCompletedRecordIds.add(recTaskId)
                    db.taskDao().upsertCompletedTaskRecord(
                        CompletedTaskRecordEntity(
                            taskId = recTaskId,
                            title = o.optString("title"),
                            tagsCsv = o.optString("tagsCsv"),
                            createdAt = o.optLong("createdAt"),
                            completedAt = o.optLong("completedAt")
                        )
                    )
                }
                tasksArr?.forEachObj { o ->
                    db.taskDao().insertTask(
                        TaskEntity(
                            id = o.getLong("id"), title = o.getString("title"), content = o.optString("content"),
                            isNote = o.optBoolean("isNote"), status = o.optInt("status"),
                            listId = o.optNullableLong("listId"), sectionId = o.optNullableLong("sectionId"),
                            dueAt = o.optNullableLong("dueAt"), isAllDay = o.optBoolean("isAllDay"),
                            priority = o.optInt("priority"), progress = o.optInt("progress"),
                            quadrant = o.optInt("quadrant"), isPinned = o.optBoolean("isPinned"),
                            pinnedAt = o.optLong("pinnedAt"), kanbanColumnId = o.optNullableLong("kanbanColumnId"),
                            manualOrder = o.optDouble("manualOrder"), recurrenceRule = o.optNullableString("recurrenceRule"),
                            recurrenceAnchorDate = o.optNullableString("recurrenceAnchorDate"),
                            exceptionDatesCsv = o.optString("exceptionDatesCsv"), tagsCsv = o.optString("tagsCsv"),
                            createdAt = o.optLong("createdAt"), updatedAt = o.optLong("updatedAt"),
                            completedAt = o.optNullableLong("completedAt"),
                            purgedAt = o.optNullableLong("purgedAt")
                        )
                    )
                    if (o.optInt("status") != TaskStatus.TRASHED &&
                        o.optInt("status") != TaskStatus.PURGED_HIDDEN &&
                        o.optNullableLong("purgedAt") == null
                    ) {
                        importedVisibleCount++
                    }
                    val taskIdVal = o.getLong("id")
                    if (!o.optBoolean("isNote") && o.optNullableLong("completedAt") != null && taskIdVal !in importedCompletedRecordIds) {
                        db.taskDao().upsertCompletedTaskRecord(
                            CompletedTaskRecordEntity(
                                taskId = taskIdVal,
                                title = o.getString("title"),
                                tagsCsv = o.optString("tagsCsv"),
                                createdAt = o.optLong("createdAt"),
                                completedAt = o.getLong("completedAt")
                            )
                        )
                    }
                }
                root.optJSONArray("subtasks")?.forEachObj { o ->
                    db.taskDao().insertSubtask(
                        SubtaskEntity(
                            id = o.getLong("id"),
                            taskId = o.getLong("taskId"),
                            title = o.getString("title"),
                            content = o.optString("content", ""),
                            isDone = o.optBoolean("isDone"),
                            dueAt = o.optNullableLong("dueAt"),
                            isAllDay = o.optBoolean("isAllDay", true),
                            priority = o.optInt("priority", TaskPriority.NONE),
                            progress = o.optInt("progress", 0),
                            quadrant = o.optInt("quadrant", TaskQuadrant.UNASSIGNED),
                            recurrenceRule = o.optNullableString("recurrenceRule"),
                            recurrenceAnchorDate = o.optNullableString("recurrenceAnchorDate"),
                            reminderTimeHm = o.optNullableString("reminderTimeHm"),
                            remindersCsv = o.optString("remindersCsv", ""),
                            tagsCsv = o.optString("tagsCsv", ""),
                            excludeFromFocusGoal = o.optBoolean("excludeFromFocusGoal", false),
                            sortOrder = o.optInt("sortOrder"),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                        )
                    )
                }
                root.optJSONArray("taskReminders")?.forEachObj { o ->
                    db.taskDao().insertReminder(
                        TaskReminderEntity(o.getLong("id"), o.getLong("taskId"), o.optInt("offsetMinutes"), o.optNullableString("absoluteTimeHm"))
                    )
                }
                preparedAttachments.forEach { att ->
                    db.taskDao().insertAttachment(att)
                }
                eventsArr?.forEachObj { o ->
                    db.calendarDao().insertEvent(
                        CalendarEventEntity(
                            id = o.getLong("id"), title = o.getString("title"), startTime = o.getLong("startTime"),
                            endTime = o.getLong("endTime"), isAllDay = o.optBoolean("isAllDay"),
                            location = o.optString("location"), notes = o.optString("notes"),
                            recurrenceRule = o.optNullableString("recurrenceRule"), exceptionDatesCsv = o.optString("exceptionDatesCsv"),
                            reminderOffsetsCsv = o.optString("reminderOffsetsCsv"),
                            customRemindersCsv = o.optString("customRemindersCsv"),
                            colorArgb = o.optNullableLong("colorArgb"),
                            listId = o.optNullableLong("listId"), icsUid = o.optNullableString("icsUid"),
                            isTrashed = o.optBoolean("isTrashed", false),
                            trashedAt = o.optNullableLong("trashedAt"),
                            purgedAt = o.optNullableLong("purgedAt"),
                            createdAt = o.optLong("createdAt"), updatedAt = o.optLong("updatedAt")
                        )
                    )
                    if (!o.optBoolean("isTrashed", false) && o.optNullableLong("purgedAt") == null) {
                        importedVisibleCount++
                    }
                }
                root.optJSONArray("busyBlocks")?.forEachObj { o ->
                    db.calendarDao().insertBusyBlock(
                        BusyBlockEntity(o.getLong("id"), o.getString("dateIso"), o.getLong("startTime"), o.getLong("endTime"), o.optString("note"))
                    )
                }
                root.optJSONArray("habitGroups")?.forEachObj { o ->
                    db.habitDao().insertHabitGroup(HabitGroupEntity(o.getLong("id"), o.getString("name"), o.optInt("sortOrder")))
                }
                habitsArr?.forEachObj { o ->
                    db.habitDao().insertHabit(
                        HabitEntity(
                            id = o.getLong("id"), name = o.getString("name"), icon = o.optString("icon", "✅"),
                            colorArgb = o.optLong("colorArgb", 0xFF1B6EF3L), isNumeric = o.optBoolean("isNumeric"),
                            targetValue = o.optInt("targetValue", 1), stepValue = o.optInt("stepValue", 1),
                            unit = o.optString("unit"), repeatDaysCsv = o.optString("repeatDaysCsv"),
                            groupId = o.optNullableLong("groupId"), reminderTimeHm = o.optNullableString("reminderTimeHm"),
                            goalDays = o.optNullableInt("goalDays"), cycleStartDateIso = o.optNullableString("cycleStartDateIso"),
                            completedCycles = o.optInt("completedCycles"), isArchived = o.optBoolean("isArchived"),
                            archivedAt = o.optNullableLong("archivedAt"),
                            isTrashed = o.optBoolean("isTrashed", false),
                            trashedAt = o.optNullableLong("trashedAt"),
                            purgedAt = o.optNullableLong("purgedAt"),
                            isPinned = o.optBoolean("isPinned", false),
                            sortOrder = o.optInt("sortOrder"),
                            createdDateIso = o.optString("createdDateIso", DateTimeUtil.today().toIsoString()),
                            createdAt = o.optLong("createdAt")
                        )
                    )
                    if (!o.optBoolean("isTrashed", false) && o.optNullableLong("purgedAt") == null) {
                        importedVisibleCount++
                    }
                }
                root.optJSONArray("habitLogs")?.forEachObj { o ->
                    db.habitDao().insertLog(
                        HabitLogEntity(o.getLong("id"), o.getLong("habitId"), o.getString("dateIso"), o.optInt("value", 1), o.optBoolean("isSkipped"), o.optLong("updatedAt"))
                    )
                }
                root.optJSONArray("habitFreezes")?.forEachObj { o ->
                    db.habitDao().insertFreeze(
                        HabitFreezeEntity(o.getLong("id"), o.getLong("habitId"), o.getString("startDateIso"), o.optNullableString("endDateIso"))
                    )
                }
                countdownsArr?.forEachObj { o ->
                    val legacyShowAge = o.optBoolean("showAge")
                    val resolvedMode = if (o.has("milestoneMode")) {
                        o.optInt("milestoneMode", CountdownMilestoneMode.NONE)
                    } else if (legacyShowAge) {
                        CountdownMilestoneMode.ANNIVERSARY
                    } else {
                        CountdownMilestoneMode.NONE
                    }
                    val remindAt9 = o.optBoolean("remindAt9Am")
                    val reminderDaysCsv = if (o.has("reminderDaysBeforeCsv")) {
                        o.optString("reminderDaysBeforeCsv", "")
                    } else if (remindAt9) {
                        "0"
                    } else {
                        ""
                    }
                    db.utilityDao().insertCountdown(
                        CountdownEntity(
                            id = o.getLong("id"), name = o.getString("name"), icon = o.optString("icon", "📅"),
                            targetDateIso = o.getString("targetDateIso"), isLunar = o.optBoolean("isLunar"),
                            lunarMonth = o.optInt("lunarMonth", 1), lunarDay = o.optInt("lunarDay", 1),
                            repeatYearly = o.optBoolean("repeatYearly", true),
                            remindAt9Am = remindAt9 || reminderDaysCsv.isNotBlank(),
                            reminderDaysBeforeCsv = reminderDaysCsv,
                            showAge = resolvedMode != CountdownMilestoneMode.NONE,
                            milestoneMode = resolvedMode,
                            customMilestoneCount = o.optNullableInt("customMilestoneCount"),
                            customMilestoneAnchorYear = o.optNullableInt("customMilestoneAnchorYear"),
                            note = o.optString("note"),
                            cardStyle = o.optInt("cardStyle"), colorArgb = o.optLong("colorArgb", 0xFF1B6EF3L),
                            isPinned = o.optBoolean("isPinned"),
                            isTrashed = o.optBoolean("isTrashed", false),
                            trashedAt = o.optNullableLong("trashedAt"),
                            purgedAt = o.optNullableLong("purgedAt"),
                            createdAt = o.optLong("createdAt")
                        )
                    )
                    if (!o.optBoolean("isTrashed", false) && o.optNullableLong("purgedAt") == null) {
                        importedVisibleCount++
                    }
                }
                coursesArr?.forEachObj { o ->
                    db.utilityDao().insertCourse(
                        CourseEntity(
                            id = o.getLong("id"), name = o.getString("name"), teacher = o.optString("teacher"),
                            location = o.optString("location"), dayOfWeek = o.optInt("dayOfWeek", 1),
                            startPeriod = o.optInt("startPeriod", 1), endPeriod = o.optInt("endPeriod", 1),
                            startWeek = o.optInt("startWeek", 1), endWeek = o.optInt("endWeek", 16),
                            weekType = o.optInt("weekType"),
                            customWeeksCsv = o.optString("customWeeksCsv", ""),
                            groupKey = o.optString("groupKey", ""),
                            colorArgb = o.optLong("colorArgb", 0xFF1B6EF3L),
                            reminderMinutes = o.optInt("reminderMinutes", -1),
                            isTrashed = o.optBoolean("isTrashed", false),
                            trashedAt = o.optNullableLong("trashedAt"),
                            purgedAt = o.optNullableLong("purgedAt")
                        )
                    )
                    if (!o.optBoolean("isTrashed", false) && o.optNullableLong("purgedAt") == null) {
                        importedVisibleCount++
                    }
                }
                root.optJSONArray("periodTimes")?.forEachObj { o ->
                    db.utilityDao().insertPeriodTime(PeriodTimeEntity(o.getInt("period"), o.getString("startHm"), o.getString("endHm")))
                }
                root.optJSONArray("focusSessions")?.forEachObj { o ->
                    db.utilityDao().insertFocusSession(
                        FocusSessionEntity(
                            o.getLong("id"), o.optInt("mode"), o.optNullableLong("taskId"),
                            o.optNullableString("taskTitleSnapshot"), o.getLong("startedAt"),
                            o.getLong("finishedAt"), o.optInt("effectiveSeconds"), o.optBoolean("completed", true)
                        )
                    )
                }
                root.optJSONArray("namedTimers")?.forEachObj { o ->
                    db.utilityDao().insertNamedTimer(NamedTimerEntity(o.getLong("id"), o.getString("name"), o.getInt("durationMinutes"), o.optInt("sortOrder")))
                }
                root.optJSONArray("achievementLocks")?.forEachObj { o ->
                    db.utilityDao().insertAchievementLock(AchievementLockEntity(o.getString("badgeKey"), o.getLong("unlockedAt")))
                }
            }
            dbCommitted = true
            val newlyWrittenPaths = newlyWrittenAttachmentFiles.mapTo(HashSet()) { it.absolutePath }
            oldAttachmentPaths.forEach { oldPath ->
                if (oldPath !in newlyWrittenPaths) {
                    runCatching { File(oldPath).delete() }
                }
            }
            RitualReminderWorker.clearNotifiedCapsuleIds(context)
            root.optJSONObject("preferences")?.let { pObj ->
                val current = prefs.getSnapshot()
                val defaults = AppPreferences()
                val restored = current.copy(
                    themeMode = runCatching { AppThemeMode.valueOf(pObj.optString("themeMode", current.themeMode.name)) }.getOrDefault(current.themeMode),
                    themeStyle = runCatching { com.example.ui.theme.AppThemeStyle.valueOf(pObj.optString("themeStyle", current.themeStyle.name)) }.getOrDefault(current.themeStyle),
                    dynamicColor = pObj.optBoolean("dynamicColor", current.dynamicColor),
                    weekStartDay = pObj.optInt("weekStartDay", current.weekStartDay).coerceIn(1, 7),
                    showLunar = pObj.optBoolean("showLunar", current.showLunar),
                    showHolidays = pObj.optBoolean("showHolidays", current.showHolidays),
                    calendarShowCourses = pObj.optBoolean("calendarShowCourses", current.calendarShowCourses),
                    agendaRangeDays = pObj.optInt("agendaRangeDays", current.agendaRangeDays).coerceIn(7, 90),
                    appLockTimeoutMinutes = pObj.optInt("appLockTimeoutMinutes", current.appLockTimeoutMinutes),
                    appBlockerEnabled = pObj.optBoolean("appBlockerEnabled", current.appBlockerEnabled),
                    blockerWhitelist = pObj.optJSONArray("blockerWhitelist")?.toStringSet() ?: current.blockerWhitelist,
                    defaultReminderOffsetMinutes = pObj.optInt("defaultReminderOffsetMinutes", current.defaultReminderOffsetMinutes),
                    defaultListId = pObj.optLong("defaultListId", defaults.defaultListId),
                    defaultPriority = pObj.optInt("defaultPriority", current.defaultPriority),
                    defaultDueRule = runCatching { DefaultDueRule.valueOf(pObj.optString("defaultDueRule", current.defaultDueRule.name)) }.getOrDefault(current.defaultDueRule),
                    autoNlpOnSave = pObj.optBoolean("autoNlpOnSave", current.autoNlpOnSave),
                    taskSortOrder = runCatching { TaskSortOrder.valueOf(pObj.optString("taskSortOrder", current.taskSortOrder.name)) }.getOrDefault(current.taskSortOrder),
                    taskSortAscending = pObj.optBoolean("taskSortAscending", current.taskSortAscending),
                    swipeRightAction = runCatching { SwipeAction.valueOf(pObj.optString("swipeRightAction", current.swipeRightAction.name)) }.getOrDefault(current.swipeRightAction),
                    swipeLeftAction = runCatching { SwipeAction.valueOf(pObj.optString("swipeLeftAction", current.swipeLeftAction.name)) }.getOrDefault(current.swipeLeftAction),
                    showNavCalendar = pObj.optBoolean("showNavCalendar", current.showNavCalendar),
                    showNavHabits = pObj.optBoolean("showNavHabits", current.showNavHabits),
                    showNavFocus = pObj.optBoolean("showNavFocus", current.showNavFocus),
                    showNavCountdown = pObj.optBoolean("showNavCountdown", current.showNavCountdown),
                    lockScreenHideContent = pObj.optBoolean("lockScreenHideContent", current.lockScreenHideContent),
                    dailyDigestEnabled = pObj.optBoolean("dailyDigestEnabled", current.dailyDigestEnabled),
                    dailyDigestTimeHm = pObj.optString("dailyDigestTimeHm", current.dailyDigestTimeHm),
                    habitHapticsEnabled = pObj.optBoolean("habitHapticsEnabled", current.habitHapticsEnabled),
                    silentModeForceVibrate = pObj.optBoolean("silentModeForceVibrate", current.silentModeForceVibrate),
                    reminderPersistentRetryEnabled = pObj.optBoolean("reminderPersistentRetryEnabled", current.reminderPersistentRetryEnabled),
                    focusPomodoroMinutes = pObj.optInt("focusPomodoroMinutes", current.focusPomodoroMinutes),
                    focusShortBreakMinutes = pObj.optInt("focusShortBreakMinutes", current.focusShortBreakMinutes),
                    focusLongBreakMinutes = pObj.optInt("focusLongBreakMinutes", current.focusLongBreakMinutes),
                    focusLongBreakInterval = pObj.optInt("focusLongBreakInterval", current.focusLongBreakInterval),
                    focusAutoStartBreak = pObj.optBoolean("focusAutoStartBreak", current.focusAutoStartBreak),
                    focusAutoStartPomodoro = pObj.optBoolean("focusAutoStartPomodoro", current.focusAutoStartPomodoro),
                    focusDailyGoalMinutes = pObj.optInt("focusDailyGoalMinutes", current.focusDailyGoalMinutes),
                    focusWhiteNoiseEnabled = pObj.optBoolean("focusWhiteNoiseEnabled", current.focusWhiteNoiseEnabled),
                    focusMinimalNightTheme = pObj.optBoolean("focusMinimalNightTheme", current.focusMinimalNightTheme),
                    focusVibrateOnComplete = pObj.optBoolean("focusVibrateOnComplete", current.focusVibrateOnComplete),
                    focusGoalExcludedTaskIds = pObj.optJSONArray("focusGoalExcludedTaskIds")?.toLongSet() ?: defaults.focusGoalExcludedTaskIds,
                    focusGoalExcludedKeywords = pObj.optJSONArray("focusGoalExcludedKeywords")?.toStringSet() ?: defaults.focusGoalExcludedKeywords,
                    semesterStartDateIso = pObj.optString("semesterStartDateIso", defaults.semesterStartDateIso),
                    systemCalendarTwoWaySync = pObj.optBoolean("systemCalendarTwoWaySync", current.systemCalendarTwoWaySync),
                    widgetDisplayCount = pObj.optInt("widgetDisplayCount", current.widgetDisplayCount),
                    widgetThemeMode = runCatching { WidgetThemeMode.valueOf(pObj.optString("widgetThemeMode", current.widgetThemeMode.name)) }.getOrDefault(current.widgetThemeMode),
                    widgetBgOpacity = runCatching { WidgetBgOpacity.valueOf(pObj.optString("widgetBgOpacity", current.widgetBgOpacity.name)) }.getOrDefault(current.widgetBgOpacity),
                    widgetTaskScope = runCatching { WidgetTaskScope.valueOf(pObj.optString("widgetTaskScope", current.widgetTaskScope.name)) }.getOrDefault(current.widgetTaskScope),
                    settingsSectionOrder = SettingsSectionId.normalizeOrder(pObj.optString("settingsSectionOrder", "")),
                    settingsExpandedSections = SettingsSectionId.parseExpandedSet(pObj.optJSONArray("settingsExpandedSections")?.toStringSet()),
                    achievementRewards = pObj.optJSONObject("achievementRewards")?.let { rObj ->
                        buildMap {
                            val keys = rObj.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                val v = rObj.optString(k, "").trim()
                                if (k.isNotBlank() && v.isNotBlank()) put(k, v)
                            }
                        }
                    } ?: defaults.achievementRewards,
                    claimedAchievementRewards = pObj.optJSONArray("claimedAchievementRewards")?.toStringSet()
                        ?: defaults.claimedAchievementRewards,
                    focusCalmAbortEnabled = pObj.optBoolean("focusCalmAbortEnabled", current.focusCalmAbortEnabled),
                    focusAbortReasonsJson = pObj.optString("focusAbortReasonsJson", defaults.focusAbortReasonsJson),
                    streakShieldDatesCsv = pObj.optString("streakShieldDatesCsv", defaults.streakShieldDatesCsv),
                    eveningWindDownTimeHm = pObj.optString("eveningWindDownTimeHm", current.eveningWindDownTimeHm),
                    eveningReflectionsJson = pObj.optString("eveningReflectionsJson", defaults.eveningReflectionsJson),
                    morningEnergyDateIso = pObj.optString("morningEnergyDateIso", defaults.morningEnergyDateIso),
                    morningEnergyLevel = pObj.optInt("morningEnergyLevel", defaults.morningEnergyLevel),
                    morningStartDismissedDateIso = pObj.optString("morningStartDismissedDateIso", defaults.morningStartDismissedDateIso),
                    taskEstimatedPomodorosJson = pObj.optString("taskEstimatedPomodorosJson", defaults.taskEstimatedPomodorosJson),
                    habitCueAndFallbackJson = pObj.optString("habitCueAndFallbackJson", defaults.habitCueAndFallbackJson),
                    rewardShopItemsJson = pObj.optString("rewardShopItemsJson", defaults.rewardShopItemsJson),
                    rewardRedemptionsJson = pObj.optString("rewardRedemptionsJson", defaults.rewardRedemptionsJson),
                    rewardArchivedSpentBeans = pObj.optInt("rewardArchivedSpentBeans", defaults.rewardArchivedSpentBeans).coerceAtLeast(0),
                    archivedEveningReflectionCount = pObj.optInt("archivedEveningReflectionCount", defaults.archivedEveningReflectionCount).coerceAtLeast(0),
                    archivedUnplannedWinsCount = pObj.optInt("archivedUnplannedWinsCount", defaults.archivedUnplannedWinsCount).coerceAtLeast(0),
                    archivedNotToDoKeptCount = pObj.optInt("archivedNotToDoKeptCount", defaults.archivedNotToDoKeptCount).coerceAtLeast(0),
                    pinnedGoalCountdownId = pObj.optLong("pinnedGoalCountdownId", defaults.pinnedGoalCountdownId),
                    pinnedGoalLinkTag = pObj.optString("pinnedGoalLinkTag", defaults.pinnedGoalLinkTag),
                    weeklyPlanWeekIso = pObj.optString("weeklyPlanWeekIso", defaults.weeklyPlanWeekIso),
                    weeklyBig3Json = pObj.optString("weeklyBig3Json", defaults.weeklyBig3Json),
                    taskPostponeCountsJson = pObj.optString("taskPostponeCountsJson", defaults.taskPostponeCountsJson),
                    focusAutoDndEnabled = pObj.optBoolean("focusAutoDndEnabled", current.focusAutoDndEnabled),
                    habitRoutineGroupsJson = pObj.optString("habitRoutineGroupsJson", defaults.habitRoutineGroupsJson),
                    unplannedWinsJson = pObj.optString("unplannedWinsJson", defaults.unplannedWinsJson),
                    morningReminderEnabled = pObj.optBoolean("morningReminderEnabled", current.morningReminderEnabled),
                    morningReminderTimeHm = pObj.optString("morningReminderTimeHm", current.morningReminderTimeHm),
                    eveningReminderEnabled = pObj.optBoolean("eveningReminderEnabled", current.eveningReminderEnabled),
                    weeklyReviewReminderEnabled = pObj.optBoolean("weeklyReviewReminderEnabled", current.weeklyReviewReminderEnabled),
                    weeklyReviewReminderTimeHm = pObj.optString("weeklyReviewReminderTimeHm", current.weeklyReviewReminderTimeHm),
                    streakRescueReminderEnabled = pObj.optBoolean("streakRescueReminderEnabled", current.streakRescueReminderEnabled),
                    flipToFocusEnabled = pObj.optBoolean("flipToFocusEnabled", current.flipToFocusEnabled),
                    breakKeepBlockingEnabled = pObj.optBoolean("breakKeepBlockingEnabled", current.breakKeepBlockingEnabled),
                    focusNoteToSelf = pObj.optString("focusNoteToSelf", defaults.focusNoteToSelf),
                    focusCompanionEnabled = pObj.optBoolean("focusCompanionEnabled", current.focusCompanionEnabled),
                    focusSecondarySoundTrack = pObj.optString("focusSecondarySoundTrack", current.focusSecondarySoundTrack),
                    focusSecondarySoundVolume = pObj.optDouble("focusSecondarySoundVolume", current.focusSecondarySoundVolume.toDouble()).toFloat().coerceIn(0f, 1f),
                    minimalHomeWorkspace = pObj.optBoolean("minimalHomeWorkspace", current.minimalHomeWorkspace),
                    stakeRecoveryPoolBeans = pObj.optInt("stakeRecoveryPoolBeans", defaults.stakeRecoveryPoolBeans).coerceAtLeast(0),
                    stakeBonusBeansEarned = pObj.optInt("stakeBonusBeansEarned", defaults.stakeBonusBeansEarned).coerceAtLeast(0),
                    weeklyChallengeWeekIso = pObj.optString("weeklyChallengeWeekIso", defaults.weeklyChallengeWeekIso),
                    weeklyChallengeClaimedIdsCsv = pObj.optString("weeklyChallengeClaimedIdsCsv", defaults.weeklyChallengeClaimedIdsCsv),
                    activeDisciplineContractJson = pObj.optString("activeDisciplineContractJson", defaults.activeDisciplineContractJson),
                    completedContractsJson = pObj.optString("completedContractsJson", defaults.completedContractsJson),
                    timeCapsulesJson = pObj.optString("timeCapsulesJson", defaults.timeCapsulesJson),
                    dailyMitClearedDateIso = pObj.optString("dailyMitClearedDateIso", defaults.dailyMitClearedDateIso),
                    dailyMitDoneSnapshotsJson = pObj.optString("dailyMitDoneSnapshotsJson", defaults.dailyMitDoneSnapshotsJson),
                    trashPurgeDelayDays = pObj.optInt("trashPurgeDelayDays", current.trashPurgeDelayDays).coerceIn(0, 90),
                    notToDoJson = pObj.optString("notToDoJson", defaults.notToDoJson),
                    nextMorningDominoDateIso = pObj.optString("nextMorningDominoDateIso", defaults.nextMorningDominoDateIso),
                    nextMorningDominoTaskId = pObj.optLong("nextMorningDominoTaskId", defaults.nextMorningDominoTaskId),
                    nextMorningDominoTitle = pObj.optString("nextMorningDominoTitle", defaults.nextMorningDominoTitle),
                    nextMorningDominoFirstStep = pObj.optString("nextMorningDominoFirstStep", defaults.nextMorningDominoFirstStep),
                    taskWoopPlansJson = pObj.optString("taskWoopPlansJson", defaults.taskWoopPlansJson),
                    taskPrerequisitesJson = pObj.optString("taskPrerequisitesJson", defaults.taskPrerequisitesJson),
                    focusBreathPreludeEnabled = pObj.optBoolean("focusBreathPreludeEnabled", current.focusBreathPreludeEnabled),
                    focusFlowtimeAutoOvertime = pObj.optBoolean("focusFlowtimeAutoOvertime", current.focusFlowtimeAutoOvertime),
                    lastActiveDateIso = pObj.optString("lastActiveDateIso", defaults.lastActiveDateIso),
                    welcomeBackDismissedDateIso = pObj.optString("welcomeBackDismissedDateIso", defaults.welcomeBackDismissedDateIso),
                    unlockedSealIdsCsv = pObj.optString("unlockedSealIdsCsv", defaults.unlockedSealIdsCsv),
                    equippedSealId = pObj.optString("equippedSealId", defaults.equippedSealId),
                    dailyRoutineJson = pObj.optString("dailyRoutineJson", defaults.dailyRoutineJson),
                    dailyMitDateIso = pObj.optString("dailyMitDateIso", defaults.dailyMitDateIso),
                    dailyMitTaskIds = pObj.optJSONArray("dailyMitTaskIds")?.toLongSet()?.toList()?.take(3)
                        ?: defaults.dailyMitTaskIds,
                    homeShowHeroCard = pObj.optBoolean("homeShowHeroCard", current.homeShowHeroCard),
                    homeShowQuickTools = pObj.optBoolean("homeShowQuickTools", current.homeShowQuickTools),
                    homeShowGoalBanner = pObj.optBoolean("homeShowGoalBanner", current.homeShowGoalBanner),
                    homeShowRitualBanners = pObj.optBoolean("homeShowRitualBanners", current.homeShowRitualBanners),
                    homeShowWeeklyBig3 = pObj.optBoolean("homeShowWeeklyBig3", current.homeShowWeeklyBig3),
                    calendarDayHourHeightDp = pObj.optDouble("calendarDayHourHeightDp", current.calendarDayHourHeightDp.toDouble()).toFloat().coerceIn(36f, 110f),
                    expandedSubtaskTaskIds = pObj.optJSONArray("expandedSubtaskTaskIds")?.toLongSet()
                        ?: defaults.expandedSubtaskTaskIds,
                    expandedHabitGroupIds = pObj.optJSONArray("expandedHabitGroupIds")?.toLongSet()
                        ?: defaults.expandedHabitGroupIds,
                    focusCountdownMinutes = pObj.optInt("focusCountdownMinutes", current.focusCountdownMinutes).coerceIn(1, 360),
                    coursesHideWeekend = pObj.optBoolean("coursesHideWeekend", current.coursesHideWeekend),
                    calendarViewMode = pObj.optString("calendarViewMode", current.calendarViewMode),
                    focusSelectedTab = pObj.optInt("focusSelectedTab", current.focusSelectedTab).coerceIn(0, 2),
                    habitsOnlyToday = pObj.optBoolean("habitsOnlyToday", current.habitsOnlyToday),
                    habitsWeeklyMatrix = pObj.optBoolean("habitsWeeklyMatrix", current.habitsWeeklyMatrix),
                    countdownFilterMode = pObj.optString("countdownFilterMode", current.countdownFilterMode),
                    countdownSortMode = pObj.optString("countdownSortMode", current.countdownSortMode),
                    countdownExpandPast = pObj.optBoolean("countdownExpandPast", current.countdownExpandPast),
                    statsSubTab = pObj.optString("statsSubTab", current.statsSubTab),
                    statsGranularity = pObj.optString("statsGranularity", current.statsGranularity)
                )
                prefs.restorePortablePreferences(
                    pref = restored,
                    hasExplicitWhitelist = pObj.has("blockerWhitelist")
                )
                if (pObj.has("focusSoundTrackId") || pObj.has("focusSoundVolume") || pObj.has("focusSoundContinueOutside")) {
                    val soundPrefs = context.getSharedPreferences(FocusEngine.SOUND_PREFS_NAME, Context.MODE_PRIVATE)
                    soundPrefs.edit().apply {
                        if (pObj.has("focusSoundTrackId")) {
                            putString(
                                FocusEngine.KEY_SOUND_TRACK_ID,
                                FocusSoundTrack.fromId(pObj.optString("focusSoundTrackId")).id
                            )
                        }
                        if (pObj.has("focusSoundVolume")) {
                            putFloat(
                                FocusEngine.KEY_SOUND_VOLUME,
                                pObj.optDouble("focusSoundVolume", FocusEngine.DEFAULT_SOUND_VOLUME.toDouble()).toFloat().coerceIn(0f, 1f)
                            )
                        }
                        if (pObj.has("focusSoundContinueOutside")) {
                            putBoolean(
                                FocusEngine.KEY_SOUND_CONTINUE_OUTSIDE,
                                pObj.optBoolean("focusSoundContinueOutside", false)
                            )
                        }
                    }.apply()
                }
            }
            shouldRecoverOnFailure = false
            onRestored()
            Result.success(importedVisibleCount)
        } catch (t: Throwable) {
            if (!dbCommitted) {
                newlyWrittenAttachmentFiles.forEach { f -> runCatching { f.delete() } }
            }
            if (shouldRecoverOnFailure) {
                runCatching { onRestored() }
            }
            Result.failure(IllegalStateException("导入失败：${t.message}"))
        }
    }

    private data class BackupDbSnapshot(
        val tasks: List<TaskEntity>,
        val subtasks: List<SubtaskEntity>,
        val reminders: List<TaskReminderEntity>,
        val attachments: List<TaskAttachmentEntity>,
        val lists: List<TaskListEntity>,
        val listGroups: List<TaskListGroupEntity>,
        val sections: List<TaskSectionEntity>,
        val tags: List<TagEntity>,
        val smartLists: List<SmartListEntity>,
        val kanbanCols: List<KanbanColumnEntity>,
        val templates: List<TaskTemplateEntity>,
        val events: List<CalendarEventEntity>,
        val busyBlocks: List<BusyBlockEntity>,
        val habitGroups: List<HabitGroupEntity>,
        val habits: List<HabitEntity>,
        val habitLogs: List<HabitLogEntity>,
        val habitFreezes: List<HabitFreezeEntity>,
        val countdowns: List<CountdownEntity>,
        val courses: List<CourseEntity>,
        val periodTimes: List<PeriodTimeEntity>,
        val focusSessions: List<FocusSessionEntity>,
        val namedTimers: List<NamedTimerEntity>,
        val achievementLocks: List<AchievementLockEntity>,
        val completedTaskRecords: List<CompletedTaskRecordEntity>
    )

    private inline fun <T> writeJsonArrayField(
        writer: BufferedWriter,
        key: String,
        items: List<T>,
        toJson: (T) -> JSONObject
    ) {
        writer.write(",\"")
        writer.write(key)
        writer.write("\":[")
        items.forEachIndexed { idx, item ->
            if (idx > 0) writer.write(",")
            writer.write(toJson(item).toString())
        }
        writer.write("]")
    }

    private fun writeFileBase64Chunks(writer: BufferedWriter, file: File) {
        // 12288 is a multiple of 3, so every full chunk encodes seamlessly without '=' padding.
        val buffer = ByteArray(12 * 1024)
        BufferedInputStream(file.inputStream(), 16 * 1024).use { input ->
            while (true) {
                var filled = 0
                while (filled < buffer.size) {
                    val read = input.read(buffer, filled, buffer.size - filled)
                    if (read <= 0) break
                    filled += read
                }
                if (filled <= 0) break
                writer.write(Base64.encodeToString(buffer, 0, filled, Base64.NO_WRAP))
                if (filled < buffer.size) break
            }
        }
    }

    /**
     * Captures a consistent transactional DB snapshot and streams JSON directly to [writer],
     * avoiding full-backup String/ByteArray copies in memory (especially for Base64 attachments).
     * Fixes B-14: activeCount only counts actual active/present tasks & events (no deleted ghost rows).
     */
    private suspend fun writeBackupSnapshot(writer: BufferedWriter): Int {
        val snap = db.withTransaction {
            BackupDbSnapshot(
                tasks = db.taskDao().getAllTasksOnce() + db.taskDao().getHiddenPurgedTasksOnce(),
                subtasks = db.taskDao().getAllSubtasksOnce(),
                reminders = db.taskDao().getAllRemindersOnce(),
                attachments = db.taskDao().getAllAttachmentsOnce(),
                lists = db.organizationDao().getListsOnce(),
                listGroups = db.organizationDao().getListGroupsOnce(),
                sections = db.organizationDao().getAllSectionsOnce(),
                tags = db.organizationDao().getTagsOnce(),
                smartLists = db.organizationDao().getSmartListsOnce(),
                kanbanCols = db.organizationDao().getKanbanColumnsOnce(),
                templates = db.organizationDao().getTemplatesOnce(),
                events = db.calendarDao().getAllEventsOnce() + db.calendarDao().getHiddenPurgedEventsOnce(),
                busyBlocks = db.calendarDao().getAllBusyBlocksOnce(),
                habitGroups = db.habitDao().getHabitGroupsOnce(),
                habits = db.habitDao().getAllHabitsOnce() + db.habitDao().getHiddenPurgedHabitsOnce(),
                habitLogs = db.habitDao().getAllLogsOnce(),
                habitFreezes = db.habitDao().getAllFreezesOnce(),
                countdowns = db.utilityDao().getAllCountdownsOnce() + db.utilityDao().getHiddenPurgedCountdownsOnce(),
                courses = db.utilityDao().getAllCoursesOnce() + db.utilityDao().getHiddenPurgedCoursesOnce(),
                periodTimes = db.utilityDao().getPeriodTimesOnce(),
                focusSessions = db.utilityDao().getFocusSessionsOnce(),
                namedTimers = db.utilityDao().getNamedTimersOnce(),
                achievementLocks = db.utilityDao().getAchievementLocksOnce(),
                completedTaskRecords = db.taskDao().getAllCompletedTaskRecordsOnce()
            )
        }
        val prefSnapshot = prefs.getSnapshot()
        val activeCount = snap.tasks.count {
            it.status != TaskStatus.TRASHED && it.status != TaskStatus.PURGED_HIDDEN && it.purgedAt == null
        } + snap.events.count { !it.isTrashed && it.purgedAt == null } +
            snap.habits.count { !it.isTrashed && it.purgedAt == null } +
            snap.countdowns.count { !it.isTrashed && it.purgedAt == null } +
            snap.courses.count { !it.isTrashed && it.purgedAt == null }

        writer.write("{\"app\":\"shicheng\",\"schemaVersion\":")
        writer.write(CURRENT_SCHEMA_VERSION.toString())
        writer.write(",\"exportedAt\":")
        writer.write(System.currentTimeMillis().toString())
        writer.write(",\"activeCount\":")
        writer.write(activeCount.toString())

        writeJsonArrayField(writer, "listGroups", snap.listGroups) {
            JSONObject().put("id", it.id).put("name", it.name).put("sortOrder", it.sortOrder)
        }
        writeJsonArrayField(writer, "lists", snap.lists) {
            JSONObject().put("id", it.id).put("name", it.name).put("groupId", it.groupId)
                .put("sortOrder", it.sortOrder).put("isDefault", it.isDefault)
        }
        writeJsonArrayField(writer, "sections", snap.sections) {
            JSONObject().put("id", it.id).put("listId", it.listId).put("name", it.name).put("sortOrder", it.sortOrder)
        }
        writeJsonArrayField(writer, "tags", snap.tags) {
            JSONObject().put("id", it.id).put("name", it.name).put("colorArgb", it.colorArgb)
        }
        writeJsonArrayField(writer, "smartLists", snap.smartLists) {
            JSONObject().put("id", it.id).put("name", it.name).put("statusFilter", it.statusFilter)
                .put("minPriority", it.minPriority).put("dueFilter", it.dueFilter)
                .put("tagContains", it.tagContains).put("createdAt", it.createdAt)
        }
        writeJsonArrayField(writer, "kanbanColumns", snap.kanbanCols) {
            JSONObject().put("id", it.id).put("name", it.name).put("sortOrder", it.sortOrder)
        }
        writeJsonArrayField(writer, "templates", snap.templates) {
            JSONObject().put("id", it.id).put("name", it.name).put("title", it.title).put("content", it.content)
                .put("listId", it.listId).put("priority", it.priority).put("tagsCsv", it.tagsCsv).put("quadrant", it.quadrant)
                .put("isAllDay", it.isAllDay).put("hasDueTime", it.hasDueTime).put("defaultTimeHm", it.defaultTimeHm)
                .put("recurrenceRule", it.recurrenceRule).put("subtasksJson", it.subtasksJson)
                .put("remindersJson", it.remindersJson).put("createdAt", it.createdAt)
        }
        writeJsonArrayField(writer, "tasks", snap.tasks) {
            JSONObject().put("id", it.id).put("title", it.title).put("content", it.content).put("isNote", it.isNote)
                .put("status", it.status).put("listId", it.listId).put("sectionId", it.sectionId).put("dueAt", it.dueAt)
                .put("isAllDay", it.isAllDay).put("priority", it.priority).put("progress", it.progress).put("quadrant", it.quadrant)
                .put("isPinned", it.isPinned).put("pinnedAt", it.pinnedAt).put("kanbanColumnId", it.kanbanColumnId)
                .put("manualOrder", it.manualOrder).put("recurrenceRule", it.recurrenceRule)
                .put("recurrenceAnchorDate", it.recurrenceAnchorDate).put("exceptionDatesCsv", it.exceptionDatesCsv)
                .put("tagsCsv", it.tagsCsv).put("createdAt", it.createdAt).put("updatedAt", it.updatedAt)
                .put("completedAt", it.completedAt).put("purgedAt", it.purgedAt)
        }
        writeJsonArrayField(writer, "subtasks", snap.subtasks) {
            JSONObject().put("id", it.id).put("taskId", it.taskId).put("title", it.title)
                .put("content", it.content).put("isDone", it.isDone)
                .put("dueAt", it.dueAt).put("isAllDay", it.isAllDay)
                .put("priority", it.priority).put("progress", it.progress).put("quadrant", it.quadrant)
                .put("recurrenceRule", it.recurrenceRule).put("recurrenceAnchorDate", it.recurrenceAnchorDate)
                .put("reminderTimeHm", it.reminderTimeHm).put("remindersCsv", it.remindersCsv)
                .put("tagsCsv", it.tagsCsv).put("excludeFromFocusGoal", it.excludeFromFocusGoal)
                .put("sortOrder", it.sortOrder).put("createdAt", it.createdAt).put("updatedAt", it.updatedAt)
        }
        writeJsonArrayField(writer, "taskReminders", snap.reminders) {
            JSONObject().put("id", it.id).put("taskId", it.taskId)
                .put("offsetMinutes", it.offsetMinutes).put("absoluteTimeHm", it.absoluteTimeHm)
        }

        // Stream attachments directly so large Base64 payloads are never held in memory
        writer.write(",\"attachments\":[")
        snap.attachments.forEachIndexed { idx, att ->
            if (idx > 0) writer.write(",")
            writer.write("{\"id\":")
            writer.write(att.id.toString())
            writer.write(",\"taskId\":")
            writer.write(att.taskId.toString())
            writer.write(",\"type\":")
            writer.write(att.type.toString())
            writer.write(",\"displayName\":")
            writer.write(JSONObject.quote(att.displayName))
            writer.write(",\"sizeBytes\":")
            writer.write(att.sizeBytes.toString())
            writer.write(",\"createdAt\":")
            writer.write(att.createdAt.toString())
            writer.write(",\"base64\":\"")
            val f = File(att.filePath)
            if (f.exists() && f.length() <= 10 * 1024 * 1024) {
                runCatching { writeFileBase64Chunks(writer, f) }
            }
            writer.write("\"}")
        }
        writer.write("]")

        writeJsonArrayField(writer, "events", snap.events) {
            JSONObject().put("id", it.id).put("title", it.title).put("startTime", it.startTime).put("endTime", it.endTime)
                .put("isAllDay", it.isAllDay).put("location", it.location).put("notes", it.notes)
                .put("recurrenceRule", it.recurrenceRule).put("exceptionDatesCsv", it.exceptionDatesCsv)
                .put("reminderOffsetsCsv", it.reminderOffsetsCsv)
                .put("customRemindersCsv", it.customRemindersCsv)
                .put("colorArgb", it.colorArgb)
                .put("listId", it.listId).put("icsUid", it.icsUid)
                .put("isTrashed", it.isTrashed).put("trashedAt", it.trashedAt).put("purgedAt", it.purgedAt)
                .put("createdAt", it.createdAt).put("updatedAt", it.updatedAt)
        }
        writeJsonArrayField(writer, "busyBlocks", snap.busyBlocks) {
            JSONObject().put("id", it.id).put("dateIso", it.dateIso).put("startTime", it.startTime)
                .put("endTime", it.endTime).put("note", it.note)
        }
        writeJsonArrayField(writer, "habitGroups", snap.habitGroups) {
            JSONObject().put("id", it.id).put("name", it.name).put("sortOrder", it.sortOrder)
        }
        writeJsonArrayField(writer, "habits", snap.habits) {
            JSONObject().put("id", it.id).put("name", it.name).put("icon", it.icon).put("colorArgb", it.colorArgb)
                .put("isNumeric", it.isNumeric).put("targetValue", it.targetValue).put("stepValue", it.stepValue)
                .put("unit", it.unit).put("repeatDaysCsv", it.repeatDaysCsv).put("groupId", it.groupId)
                .put("reminderTimeHm", it.reminderTimeHm).put("goalDays", it.goalDays)
                .put("cycleStartDateIso", it.cycleStartDateIso).put("completedCycles", it.completedCycles)
                .put("isArchived", it.isArchived).put("archivedAt", it.archivedAt)
                .put("isTrashed", it.isTrashed).put("trashedAt", it.trashedAt).put("purgedAt", it.purgedAt)
                .put("isPinned", it.isPinned).put("sortOrder", it.sortOrder)
                .put("createdDateIso", it.createdDateIso).put("createdAt", it.createdAt)
        }
        writeJsonArrayField(writer, "habitLogs", snap.habitLogs) {
            JSONObject().put("id", it.id).put("habitId", it.habitId).put("dateIso", it.dateIso)
                .put("value", it.value).put("isSkipped", it.isSkipped).put("updatedAt", it.updatedAt)
        }
        writeJsonArrayField(writer, "habitFreezes", snap.habitFreezes) {
            JSONObject().put("id", it.id).put("habitId", it.habitId)
                .put("startDateIso", it.startDateIso).put("endDateIso", it.endDateIso)
        }
        writeJsonArrayField(writer, "countdowns", snap.countdowns) {
            JSONObject().put("id", it.id).put("name", it.name).put("icon", it.icon).put("targetDateIso", it.targetDateIso)
                .put("isLunar", it.isLunar).put("lunarMonth", it.lunarMonth).put("lunarDay", it.lunarDay)
                .put("repeatYearly", it.repeatYearly).put("remindAt9Am", it.remindAt9Am)
                .put("reminderDaysBeforeCsv", it.reminderDaysBeforeCsv).put("showAge", it.showAge)
                .put("milestoneMode", it.milestoneMode)
                .put("customMilestoneCount", it.customMilestoneCount)
                .put("customMilestoneAnchorYear", it.customMilestoneAnchorYear)
                .put("note", it.note).put("cardStyle", it.cardStyle).put("colorArgb", it.colorArgb)
                .put("isPinned", it.isPinned).put("isTrashed", it.isTrashed)
                .put("trashedAt", it.trashedAt).put("purgedAt", it.purgedAt).put("createdAt", it.createdAt)
        }
        writeJsonArrayField(writer, "courses", snap.courses) {
            JSONObject().put("id", it.id).put("name", it.name).put("teacher", it.teacher).put("location", it.location)
                .put("dayOfWeek", it.dayOfWeek).put("startPeriod", it.startPeriod).put("endPeriod", it.endPeriod)
                .put("startWeek", it.startWeek).put("endWeek", it.endWeek).put("weekType", it.weekType)
                .put("customWeeksCsv", it.customWeeksCsv).put("groupKey", it.groupKey)
                .put("colorArgb", it.colorArgb).put("reminderMinutes", it.reminderMinutes)
                .put("isTrashed", it.isTrashed).put("trashedAt", it.trashedAt).put("purgedAt", it.purgedAt)
        }
        writeJsonArrayField(writer, "periodTimes", snap.periodTimes) {
            JSONObject().put("period", it.period).put("startHm", it.startHm).put("endHm", it.endHm)
        }
        writeJsonArrayField(writer, "focusSessions", snap.focusSessions) {
            JSONObject().put("id", it.id).put("mode", it.mode).put("taskId", it.taskId)
                .put("taskTitleSnapshot", it.taskTitleSnapshot).put("startedAt", it.startedAt)
                .put("finishedAt", it.finishedAt).put("effectiveSeconds", it.effectiveSeconds).put("completed", it.completed)
        }
        writeJsonArrayField(writer, "namedTimers", snap.namedTimers) {
            JSONObject().put("id", it.id).put("name", it.name)
                .put("durationMinutes", it.durationMinutes).put("sortOrder", it.sortOrder)
        }
        writeJsonArrayField(writer, "achievementLocks", snap.achievementLocks) {
            JSONObject().put("badgeKey", it.badgeKey).put("unlockedAt", it.unlockedAt)
        }
        writeJsonArrayField(writer, "completedTaskRecords", snap.completedTaskRecords) {
            JSONObject().put("taskId", it.taskId).put("title", it.title)
                .put("tagsCsv", it.tagsCsv).put("createdAt", it.createdAt).put("completedAt", it.completedAt)
        }

        val prefsObj = JSONObject().apply {
            put("themeMode", prefSnapshot.themeMode.name)
            put("themeStyle", prefSnapshot.themeStyle.name)
            put("dynamicColor", prefSnapshot.dynamicColor)
            put("weekStartDay", prefSnapshot.weekStartDay)
            put("showLunar", prefSnapshot.showLunar)
            put("showHolidays", prefSnapshot.showHolidays)
            put("calendarShowCourses", prefSnapshot.calendarShowCourses)
            put("agendaRangeDays", prefSnapshot.agendaRangeDays)
            put("appLockTimeoutMinutes", prefSnapshot.appLockTimeoutMinutes)
            put("appBlockerEnabled", prefSnapshot.appBlockerEnabled)
            put("blockerWhitelist", JSONArray(prefSnapshot.blockerWhitelist.toList()))
            put("defaultReminderOffsetMinutes", prefSnapshot.defaultReminderOffsetMinutes)
            put("defaultListId", prefSnapshot.defaultListId)
            put("defaultPriority", prefSnapshot.defaultPriority)
            put("defaultDueRule", prefSnapshot.defaultDueRule.name)
            put("autoNlpOnSave", prefSnapshot.autoNlpOnSave)
            put("taskSortOrder", prefSnapshot.taskSortOrder.name)
            put("taskSortAscending", prefSnapshot.taskSortAscending)
            put("swipeRightAction", prefSnapshot.swipeRightAction.name)
            put("swipeLeftAction", prefSnapshot.swipeLeftAction.name)
            put("showNavCalendar", prefSnapshot.showNavCalendar)
            put("showNavHabits", prefSnapshot.showNavHabits)
            put("showNavFocus", prefSnapshot.showNavFocus)
            put("showNavCountdown", prefSnapshot.showNavCountdown)
            put("lockScreenHideContent", prefSnapshot.lockScreenHideContent)
            put("dailyDigestEnabled", prefSnapshot.dailyDigestEnabled)
            put("dailyDigestTimeHm", prefSnapshot.dailyDigestTimeHm)
            put("habitHapticsEnabled", prefSnapshot.habitHapticsEnabled)
            put("silentModeForceVibrate", prefSnapshot.silentModeForceVibrate)
            put("reminderPersistentRetryEnabled", prefSnapshot.reminderPersistentRetryEnabled)
            put("focusPomodoroMinutes", prefSnapshot.focusPomodoroMinutes)
            put("focusShortBreakMinutes", prefSnapshot.focusShortBreakMinutes)
            put("focusLongBreakMinutes", prefSnapshot.focusLongBreakMinutes)
            put("focusLongBreakInterval", prefSnapshot.focusLongBreakInterval)
            put("focusAutoStartBreak", prefSnapshot.focusAutoStartBreak)
            put("focusAutoStartPomodoro", prefSnapshot.focusAutoStartPomodoro)
            put("focusDailyGoalMinutes", prefSnapshot.focusDailyGoalMinutes)
            put("focusWhiteNoiseEnabled", prefSnapshot.focusWhiteNoiseEnabled)
            put("focusMinimalNightTheme", prefSnapshot.focusMinimalNightTheme)
            put("focusVibrateOnComplete", prefSnapshot.focusVibrateOnComplete)
            put("focusGoalExcludedTaskIds", JSONArray(prefSnapshot.focusGoalExcludedTaskIds.map { it.toString() }))
            put("focusGoalExcludedKeywords", JSONArray(prefSnapshot.focusGoalExcludedKeywords.toList()))
            val soundPrefs = context.getSharedPreferences(FocusEngine.SOUND_PREFS_NAME, Context.MODE_PRIVATE)
            put(
                "focusSoundTrackId",
                FocusSoundTrack.fromId(soundPrefs.getString(FocusEngine.KEY_SOUND_TRACK_ID, null)).id
            )
            put(
                "focusSoundVolume",
                soundPrefs.getFloat(FocusEngine.KEY_SOUND_VOLUME, FocusEngine.DEFAULT_SOUND_VOLUME).toDouble()
            )
            put(
                "focusSoundContinueOutside",
                soundPrefs.getBoolean(FocusEngine.KEY_SOUND_CONTINUE_OUTSIDE, false)
            )
            put("achievementRewards", JSONObject().apply {
                prefSnapshot.achievementRewards.forEach { (k, v) -> put(k, v) }
            })
            put("claimedAchievementRewards", JSONArray(prefSnapshot.claimedAchievementRewards.toList()))
            put("focusCalmAbortEnabled", prefSnapshot.focusCalmAbortEnabled)
            put("focusAbortReasonsJson", prefSnapshot.focusAbortReasonsJson)
            put("streakShieldDatesCsv", prefSnapshot.streakShieldDatesCsv)
            put("eveningWindDownTimeHm", prefSnapshot.eveningWindDownTimeHm)
            put("eveningReflectionsJson", prefSnapshot.eveningReflectionsJson)
            put("morningEnergyDateIso", prefSnapshot.morningEnergyDateIso)
            put("morningEnergyLevel", prefSnapshot.morningEnergyLevel)
            put("morningStartDismissedDateIso", prefSnapshot.morningStartDismissedDateIso)
            put("taskEstimatedPomodorosJson", prefSnapshot.taskEstimatedPomodorosJson)
            put("habitCueAndFallbackJson", prefSnapshot.habitCueAndFallbackJson)
            put("rewardShopItemsJson", prefSnapshot.rewardShopItemsJson)
            put("rewardRedemptionsJson", prefSnapshot.rewardRedemptionsJson)
            put("rewardArchivedSpentBeans", prefSnapshot.rewardArchivedSpentBeans)
            put("archivedEveningReflectionCount", prefSnapshot.archivedEveningReflectionCount)
            put("archivedUnplannedWinsCount", prefSnapshot.archivedUnplannedWinsCount)
            put("archivedNotToDoKeptCount", prefSnapshot.archivedNotToDoKeptCount)
            put("pinnedGoalCountdownId", prefSnapshot.pinnedGoalCountdownId)
            put("pinnedGoalLinkTag", prefSnapshot.pinnedGoalLinkTag)
            put("weeklyPlanWeekIso", prefSnapshot.weeklyPlanWeekIso)
            put("weeklyBig3Json", prefSnapshot.weeklyBig3Json)
            put("taskPostponeCountsJson", prefSnapshot.taskPostponeCountsJson)
            put("focusAutoDndEnabled", prefSnapshot.focusAutoDndEnabled)
            put("habitRoutineGroupsJson", prefSnapshot.habitRoutineGroupsJson)
            put("unplannedWinsJson", prefSnapshot.unplannedWinsJson)
            put("morningReminderEnabled", prefSnapshot.morningReminderEnabled)
            put("morningReminderTimeHm", prefSnapshot.morningReminderTimeHm)
            put("eveningReminderEnabled", prefSnapshot.eveningReminderEnabled)
            put("weeklyReviewReminderEnabled", prefSnapshot.weeklyReviewReminderEnabled)
            put("weeklyReviewReminderTimeHm", prefSnapshot.weeklyReviewReminderTimeHm)
            put("streakRescueReminderEnabled", prefSnapshot.streakRescueReminderEnabled)
            put("flipToFocusEnabled", prefSnapshot.flipToFocusEnabled)
            put("breakKeepBlockingEnabled", prefSnapshot.breakKeepBlockingEnabled)
            put("focusNoteToSelf", prefSnapshot.focusNoteToSelf)
            put("focusCompanionEnabled", prefSnapshot.focusCompanionEnabled)
            put("focusSecondarySoundTrack", prefSnapshot.focusSecondarySoundTrack)
            put("focusSecondarySoundVolume", prefSnapshot.focusSecondarySoundVolume.toDouble())
            put("minimalHomeWorkspace", prefSnapshot.minimalHomeWorkspace)
            put("stakeRecoveryPoolBeans", prefSnapshot.stakeRecoveryPoolBeans)
            put("stakeBonusBeansEarned", prefSnapshot.stakeBonusBeansEarned)
            put("weeklyChallengeWeekIso", prefSnapshot.weeklyChallengeWeekIso)
            put("weeklyChallengeClaimedIdsCsv", prefSnapshot.weeklyChallengeClaimedIdsCsv)
            put("activeDisciplineContractJson", prefSnapshot.activeDisciplineContractJson)
            put("completedContractsJson", prefSnapshot.completedContractsJson)
            put("timeCapsulesJson", prefSnapshot.timeCapsulesJson)
            put("dailyMitClearedDateIso", prefSnapshot.dailyMitClearedDateIso)
            put("dailyMitDoneSnapshotsJson", prefSnapshot.dailyMitDoneSnapshotsJson)
            put("trashPurgeDelayDays", prefSnapshot.trashPurgeDelayDays)
            put("notToDoJson", prefSnapshot.notToDoJson)
            put("nextMorningDominoDateIso", prefSnapshot.nextMorningDominoDateIso)
            put("nextMorningDominoTaskId", prefSnapshot.nextMorningDominoTaskId)
            put("nextMorningDominoTitle", prefSnapshot.nextMorningDominoTitle)
            put("nextMorningDominoFirstStep", prefSnapshot.nextMorningDominoFirstStep)
            put("taskWoopPlansJson", prefSnapshot.taskWoopPlansJson)
            put("taskPrerequisitesJson", prefSnapshot.taskPrerequisitesJson)
            put("focusBreathPreludeEnabled", prefSnapshot.focusBreathPreludeEnabled)
            put("focusFlowtimeAutoOvertime", prefSnapshot.focusFlowtimeAutoOvertime)
            put("lastActiveDateIso", prefSnapshot.lastActiveDateIso)
            put("welcomeBackDismissedDateIso", prefSnapshot.welcomeBackDismissedDateIso)
            put("unlockedSealIdsCsv", prefSnapshot.unlockedSealIdsCsv)
            put("equippedSealId", prefSnapshot.equippedSealId)
            put("dailyRoutineJson", prefSnapshot.dailyRoutineJson)
            put("semesterStartDateIso", prefSnapshot.semesterStartDateIso)
            put("systemCalendarTwoWaySync", prefSnapshot.systemCalendarTwoWaySync)
            put("widgetDisplayCount", prefSnapshot.widgetDisplayCount)
            put("widgetThemeMode", prefSnapshot.widgetThemeMode.name)
            put("widgetBgOpacity", prefSnapshot.widgetBgOpacity.name)
            put("widgetTaskScope", prefSnapshot.widgetTaskScope.name)
            put("settingsSectionOrder", prefSnapshot.settingsSectionOrder.joinToString(",") { it.name })
            put("settingsExpandedSections", JSONArray(prefSnapshot.settingsExpandedSections.map { it.name }))
            put("dailyMitDateIso", prefSnapshot.dailyMitDateIso)
            put("dailyMitTaskIds", JSONArray(prefSnapshot.dailyMitTaskIds.map { it.toString() }))
            put("homeShowHeroCard", prefSnapshot.homeShowHeroCard)
            put("homeShowQuickTools", prefSnapshot.homeShowQuickTools)
            put("homeShowGoalBanner", prefSnapshot.homeShowGoalBanner)
            put("homeShowRitualBanners", prefSnapshot.homeShowRitualBanners)
            put("homeShowWeeklyBig3", prefSnapshot.homeShowWeeklyBig3)
            put("calendarDayHourHeightDp", prefSnapshot.calendarDayHourHeightDp.toDouble())
            put("expandedSubtaskTaskIds", JSONArray(prefSnapshot.expandedSubtaskTaskIds.map { it.toString() }))
            put("expandedHabitGroupIds", JSONArray(prefSnapshot.expandedHabitGroupIds.map { it.toString() }))
            put("focusCountdownMinutes", prefSnapshot.focusCountdownMinutes)
            put("coursesHideWeekend", prefSnapshot.coursesHideWeekend)
            put("calendarViewMode", prefSnapshot.calendarViewMode)
            put("focusSelectedTab", prefSnapshot.focusSelectedTab)
            put("habitsOnlyToday", prefSnapshot.habitsOnlyToday)
            put("habitsWeeklyMatrix", prefSnapshot.habitsWeeklyMatrix)
            put("countdownFilterMode", prefSnapshot.countdownFilterMode)
            put("countdownSortMode", prefSnapshot.countdownSortMode)
            put("countdownExpandPast", prefSnapshot.countdownExpandPast)
            put("statsSubTab", prefSnapshot.statsSubTab)
            put("statsGranularity", prefSnapshot.statsGranularity)
        }
        writer.write(",\"preferences\":")
        writer.write(prefsObj.toString())
        writer.write("}")
        writer.flush()
        return activeCount
    }

    private fun formatIcsExDateLine(
        exceptionDatesCsv: String,
        isAllDay: Boolean,
        startMillis: Long,
        utcFmt: SimpleDateFormat
    ): String? {
        if (exceptionDatesCsv.isBlank()) return null
        val dates = com.example.core.RecurrenceEngine.parseExceptions(exceptionDatesCsv)
            .distinct()
            .sorted()
        if (dates.isEmpty()) return null
        return if (isAllDay) {
            val formatted = dates.joinToString(",") { d ->
                "%04d%02d%02d".format(Locale.US, d.year, d.month, d.day)
            }
            "EXDATE;VALUE=DATE:$formatted"
        } else {
            val startHm = DateTimeUtil.timeFromMillis(startMillis)
            val secOffsetMs = ((startMillis % 60_000L) + 60_000L) % 60_000L / 1000L * 1000L
            val formatted = dates.joinToString(",") { d ->
                val occMs = d.toMillisAt(startHm.hour, startHm.minute) + secOffsetMs
                utcFmt.format(Date(occMs))
            }
            "EXDATE:$formatted"
        }
    }

    private fun normalizeRruleBody(raw: String, isAllDay: Boolean): String {
        return com.example.core.RecurrenceEngine.formatRruleForRfc5545(raw, isAllDay).orEmpty()
    }

    // --- ICS Export & Import (Fixes B-15 with per-item error report) ---
    suspend fun exportIcsToUri(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        backupOpMutex.withLock {
            try {
                val utcFmt = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
                val (tasks, events) = db.withTransaction {
                    val t = db.taskDao().getAllTasksOnce().filter {
                        it.dueAt != null && !it.isNote &&
                            it.status != TaskStatus.ARCHIVED &&
                            it.status != TaskStatus.TRASHED &&
                            it.status != TaskStatus.PURGED_HIDDEN
                    }
                    val e = db.calendarDao().getAllEventsOnce().filter {
                        !it.isTrashed && !com.example.core.TimeboxEventUtil.isTaskTimeboxEvent(it)
                    }
                    t to e
                }
                val sb = StringBuilder()
                sb.appendLine("BEGIN:VCALENDAR")
                sb.appendLine("VERSION:2.0")
                sb.appendLine("PRODID:-//Shicheng//Planner 1.0//ZH")
                sb.appendLine("CALSCALE:GREGORIAN")

                var count = 0
                events.forEach { ev ->
                    sb.appendLine("BEGIN:VEVENT")
                    sb.appendLine("UID:${ev.icsUid ?: "shicheng-event-${ev.id}@local"}")
                    sb.appendLine("SUMMARY:${escapeIcs(ev.title)}")
                    if (ev.isAllDay) {
                        val sDay = DateTimeUtil.fromMillis(ev.startTime)
                        val eDay = DateTimeUtil.fromMillis(ev.endTime).let { if (it < sDay) sDay else it }
                        sb.appendLine("DTSTART;VALUE=DATE:${sDay.toIsoString().replace("-", "")}")
                        sb.appendLine("DTEND;VALUE=DATE:${eDay.plusDays(1).toIsoString().replace("-", "")}")
                    } else {
                        sb.appendLine("DTSTART:${utcFmt.format(Date(ev.startTime))}")
                        sb.appendLine("DTEND:${utcFmt.format(Date(ev.endTime))}")
                    }
                    if (ev.location.isNotBlank()) sb.appendLine("LOCATION:${escapeIcs(ev.location)}")
                    if (ev.notes.isNotBlank()) sb.appendLine("DESCRIPTION:${escapeIcs(ev.notes)}")
                    if (!ev.recurrenceRule.isNullOrBlank() && !ev.recurrenceRule.trim().startsWith("LUNAR:", ignoreCase = true)) {
                        val ruleBody = normalizeRruleBody(ev.recurrenceRule, isAllDay = ev.isAllDay)
                        if (ruleBody.isNotEmpty()) sb.appendLine("RRULE:$ruleBody")
                    }
                    formatIcsExDateLine(ev.exceptionDatesCsv, ev.isAllDay, ev.startTime, utcFmt)?.let { exLine ->
                        sb.appendLine(exLine)
                    }
                    sb.appendLine("END:VEVENT")
                    count++
                }
                tasks.forEach { t ->
                    val due = t.dueAt ?: return@forEach
                    val isSolarRecurring = !t.recurrenceRule.isNullOrBlank() &&
                        !t.recurrenceRule.trim().startsWith("LUNAR:", ignoreCase = true)
                    val anchorDate = if (isSolarRecurring) t.recurrenceAnchorDate?.let { com.example.core.DateYmd.parse(it) } else null
                    val dtStartDate = anchorDate ?: DateTimeUtil.fromMillis(due)
                    val dtStartMillis = if (anchorDate != null && !t.isAllDay) {
                        val hm = DateTimeUtil.timeFromMillis(due)
                        anchorDate.toMillisAt(hm.hour, hm.minute)
                    } else {
                        due
                    }
                    sb.appendLine("BEGIN:VEVENT")
                    sb.appendLine("UID:shicheng-task-${t.id}@local")
                    sb.appendLine("SUMMARY:${escapeIcs(t.title)}")
                    if (t.isAllDay) {
                        sb.appendLine("DTSTART;VALUE=DATE:${dtStartDate.toIsoString().replace("-", "")}")
                        sb.appendLine("DTEND;VALUE=DATE:${dtStartDate.plusDays(1).toIsoString().replace("-", "")}")
                    } else {
                        sb.appendLine("DTSTART:${utcFmt.format(Date(dtStartMillis))}")
                        sb.appendLine("DTEND:${utcFmt.format(Date(dtStartMillis + 3_600_000L))}")
                    }
                    if (t.content.isNotBlank()) sb.appendLine("DESCRIPTION:${escapeIcs(t.content)}")
                    if (isSolarRecurring) {
                        val ruleBody = normalizeRruleBody(t.recurrenceRule!!, isAllDay = t.isAllDay)
                        if (ruleBody.isNotEmpty()) sb.appendLine("RRULE:$ruleBody")
                    }
                    formatIcsExDateLine(t.exceptionDatesCsv, t.isAllDay, dtStartMillis, utcFmt)?.let { exLine ->
                        sb.appendLine(exLine)
                    }
                    sb.appendLine("END:VEVENT")
                    count++
                }
                sb.appendLine("END:VCALENDAR")

                context.contentResolver.openOutputStream(uri)?.use { it.write(sb.toString().toByteArray(Charsets.UTF_8)) }
                    ?: return@withLock Result.failure(IllegalStateException("无法写入目标文件"))
                Result.success(count)
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }
    }

    suspend fun importIcsFromUri(uri: Uri): Result<IcsImportSummary> = withContext(Dispatchers.IO) {
        backupOpMutex.withLock {
            try {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: return@withLock Result.failure(IllegalStateException("无法读取 ICS 文件"))
                val unfolded = raw
                    .replace("\r\n ", "")
                    .replace("\r\n\t", "")
                    .replace("\n ", "")
                    .replace("\n\t", "")
                    .replace("\r\n", "\n")
                    .replace("\r", "\n")
                val lines = unfolded.lines()

                val existingActiveEvents = db.calendarDao().getAllEventsOnce()
                    .filter { !it.isTrashed && it.purgedAt == null }
                val existingByUid = existingActiveEvents
                    .filter { !it.icsUid.isNullOrBlank() }
                    .associateBy { it.icsUid!! }
                val knownUids = existingByUid.keys.toMutableSet()
                val toInsert = mutableListOf<CalendarEventEntity>()
                val overrideDatesByMasterUid = mutableMapOf<String, MutableSet<String>>()

                var inEvent = false
                var subComponentDepth = 0
                var uid = ""
                var summary = ""
                var dtStartRaw = ""
                var dtEndRaw = ""
                var durationRaw = ""
                var recurrenceIdRaw = ""
                var location = ""
                var desc = ""
                var statusRaw = ""
                var rrule: String? = null
                val exDates = linkedSetOf<String>()

                var duplicates = 0
                var cancelled = 0
                val failures = mutableListOf<String>()
                var blockIndex = 0

                fun flushBlock() {
                    blockIndex++
                    val recIdParsed = if (recurrenceIdRaw.isNotBlank()) parseIcsDateTime(recurrenceIdRaw) else null
                    val overrideDateIso = recIdParsed?.let { DateTimeUtil.fromMillis(it.first).toIsoString() }
                    if (statusRaw == "CANCELLED") {
                        if (overrideDateIso != null && uid.isNotBlank()) {
                            overrideDatesByMasterUid.getOrPut(uid) { linkedSetOf() }.add(overrideDateIso)
                        }
                        cancelled++
                        return
                    }
                    val startParsed = parseIcsDateTime(dtStartRaw)
                    if (startParsed == null) {
                        failures.add("第 $blockIndex 条（${summary.ifBlank { "无标题" }}）：缺少或无法解析开始时间")
                        return
                    }
                    val baseUid = uid.ifBlank { "ics-${summary.hashCode()}-${startParsed.first}" }
                    val finalUid = if (overrideDateIso != null) "$baseUid#recid-$overrideDateIso" else baseUid
                    if (finalUid in knownUids) {
                        duplicates++
                        return
                    }
                    val endParsed = parseIcsDateTime(dtEndRaw)
                    val parsedDurationMs = if (endParsed == null) {
                        SystemCalendarSyncManager.parseIsoDurationMillis(durationRaw)
                    } else {
                        null
                    }
                    val endMs = if (startParsed.second) {
                        // RFC 5545 all-day DTEND is exclusive; DURATION specifies inclusive span length
                        val startDay = DateTimeUtil.fromMillis(startParsed.first)
                        val inclusiveEndDay = when {
                            endParsed != null && endParsed.first > startParsed.first -> {
                                DateTimeUtil.fromMillis(endParsed.first).plusDays(-1).let { if (it < startDay) startDay else it }
                            }
                            parsedDurationMs != null -> {
                                val spanDays = ((parsedDurationMs + 86_399_999L) / 86_400_000L).toInt().coerceAtLeast(1)
                                startDay.plusDays(spanDays - 1)
                            }
                            else -> startDay
                        }
                        inclusiveEndDay.toEndOfDayMillis()
                    } else {
                        endParsed?.first?.coerceAtLeast(startParsed.first)
                            ?: parsedDurationMs?.let { startParsed.first + it }
                            ?: (startParsed.first + 3_600_000L)
                    }
                    if (overrideDateIso != null && uid.isNotBlank()) {
                        overrideDatesByMasterUid.getOrPut(uid) { linkedSetOf() }.add(overrideDateIso)
                    }
                    knownUids.add(finalUid)
                    toInsert.add(
                        CalendarEventEntity(
                            title = summary.ifBlank { "(无标题)" },
                            startTime = startParsed.first,
                            endTime = endMs,
                            isAllDay = startParsed.second,
                            location = location,
                            notes = desc,
                            recurrenceRule = if (overrideDateIso != null) null else rrule,
                            exceptionDatesCsv = if (overrideDateIso != null) "" else exDates.sorted().joinToString(","),
                            icsUid = finalUid
                        )
                    )
                }

                for (line in lines) {
                    val trimmedUpper = line.trim().uppercase(Locale.US)
                    when {
                        trimmedUpper == "BEGIN:VEVENT" -> {
                            inEvent = true
                            subComponentDepth = 0
                            uid = ""; summary = ""; dtStartRaw = ""; dtEndRaw = ""; durationRaw = ""; recurrenceIdRaw = ""; location = ""; desc = ""; statusRaw = ""; rrule = null
                            exDates.clear()
                        }
                        trimmedUpper == "END:VEVENT" && inEvent -> {
                            inEvent = false
                            subComponentDepth = 0
                            flushBlock()
                        }
                        inEvent && trimmedUpper.startsWith("BEGIN:") -> {
                            // Ignore nested subcomponents such as BEGIN:VALARM ... END:VALARM
                            subComponentDepth++
                        }
                        inEvent && trimmedUpper.startsWith("END:") -> {
                            if (subComponentDepth > 0) subComponentDepth--
                        }
                        inEvent && subComponentDepth == 0 -> {
                            val colon = line.indexOf(':')
                            if (colon > 0) {
                                val rawKey = line.substring(0, colon)
                                val propName = rawKey.substringBefore(';').trim().uppercase(Locale.US)
                                val rawValue = line.substring(colon + 1)
                                when (propName) {
                                    "UID" -> uid = unescapeIcs(rawValue)
                                    "SUMMARY" -> summary = unescapeIcs(rawValue)
                                    "DTSTART" -> dtStartRaw = "$rawKey:$rawValue"
                                    "DTEND" -> dtEndRaw = "$rawKey:$rawValue"
                                    "DURATION" -> durationRaw = rawValue.trim()
                                    "RECURRENCE-ID" -> recurrenceIdRaw = "$rawKey:$rawValue"
                                    "LOCATION" -> location = unescapeIcs(rawValue)
                                    "DESCRIPTION" -> desc = unescapeIcs(rawValue)
                                    "STATUS" -> statusRaw = rawValue.trim().uppercase(Locale.US)
                                    "RRULE" -> rrule = rawValue.trim().takeIf { it.isNotEmpty() }
                                    "EXDATE" -> {
                                        rawValue.split(',').forEach { token ->
                                            val parsed = parseIcsDateTime("$rawKey:${token.trim()}")
                                            if (parsed != null) {
                                                exDates.add(DateTimeUtil.fromMillis(parsed.first).toIsoString())
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                // Merge RECURRENCE-ID override dates into corresponding master recurring events (order-independent)
                val existingMastersToUpdate = mutableListOf<CalendarEventEntity>()
                if (overrideDatesByMasterUid.isNotEmpty()) {
                    val nowTs = System.currentTimeMillis()
                    for (i in toInsert.indices) {
                        val ev = toInsert[i]
                        val extraDates = ev.icsUid?.let { overrideDatesByMasterUid[it] } ?: continue
                        if (!ev.recurrenceRule.isNullOrBlank()) {
                            val merged = (
                                ev.exceptionDatesCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() } +
                                    extraDates
                                ).distinct().sorted().joinToString(",")
                            if (merged != ev.exceptionDatesCsv) {
                                toInsert[i] = ev.copy(exceptionDatesCsv = merged)
                            }
                        }
                    }
                    overrideDatesByMasterUid.forEach { (masterUid, extraDates) ->
                        val existingMaster = existingByUid[masterUid] ?: return@forEach
                        if (!existingMaster.recurrenceRule.isNullOrBlank()) {
                            val merged = (
                                existingMaster.exceptionDatesCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() } +
                                    extraDates
                                ).distinct().sorted().joinToString(",")
                            if (merged != existingMaster.exceptionDatesCsv) {
                                existingMastersToUpdate.add(
                                    existingMaster.copy(exceptionDatesCsv = merged, updatedAt = nowTs)
                                )
                            }
                        }
                    }
                }
                if (toInsert.isNotEmpty() || existingMastersToUpdate.isNotEmpty()) {
                    val calDao = db.calendarDao()
                    db.withTransaction {
                        toInsert.forEach { calDao.insertEvent(it) }
                        existingMastersToUpdate.forEach { calDao.updateEvent(it) }
                    }
                    onRestored()
                }
                Result.success(IcsImportSummary(toInsert.size, duplicates, failures, skippedCancelledCount = cancelled))
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }
    }

    // --- CSV Export ---
    suspend fun exportCsvToUri(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        backupOpMutex.withLock {
            try {
                val (tasks, listNames) = db.withTransaction {
                    val t = db.taskDao().getAllTasksOnce().filter {
                        it.status != TaskStatus.TRASHED && it.status != TaskStatus.PURGED_HIDDEN
                    }
                    val names = db.organizationDao().getListsOnce().associate { it.id to it.name }
                    t to names
                }
                val sb = StringBuilder()
                sb.append('\uFEFF') // UTF-8 BOM for Excel Chinese compatibility
                sb.appendLine("类型,标题,状态,所属清单,截止时间,优先级,标签,创建时间,最新编辑时间,备注")
                tasks.forEach { t ->
                    val kindLabel = if (t.isNote) "笔记" else "任务"
                    val statusLabel = when (t.status) {
                        TaskStatus.DONE -> "已完成"
                        TaskStatus.ARCHIVED -> "已归档"
                        TaskStatus.TRASHED -> "回收站"
                        else -> "未完成"
                    }
                    val listLabel = t.listId?.let { listNames[it] } ?: "收集箱"
                    val dueStr = t.dueAt?.let { DateTimeUtil.formatFullDateTime(it) }.orEmpty()
                    val prioStr = TaskPriority.label(t.effectivePriority())
                    val createdStr = DateTimeUtil.formatFullDateTime(t.createdAt)
                    val updatedStr = DateTimeUtil.formatFullDateTime(t.updatedAt)
                    sb.appendLine(
                        listOf(kindLabel, t.title, statusLabel, listLabel, dueStr, prioStr, t.tagsCsv, createdStr, updatedStr, t.content)
                            .joinToString(",") { csvCell(it) }
                    )
                }
                context.contentResolver.openOutputStream(uri)?.use { it.write(sb.toString().toByteArray(Charsets.UTF_8)) }
                    ?: return@withLock Result.failure(IllegalStateException("无法写入目标文件"))
                Result.success(tasks.size)
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }
    }

    private fun csvCell(s: String): String {
        val escaped = s.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    private fun escapeIcs(s: String): String =
        s.replace("\\", "\\\\").replace("\n", "\\n").replace(",", "\\,").replace(";", "\\;")

    private fun unescapeIcs(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (val next = s[i + 1]) {
                    'n', 'N' -> sb.append('\n')
                    ',' -> sb.append(',')
                    ';' -> sb.append(';')
                    '\\' -> sb.append('\\')
                    else -> {
                        sb.append('\\')
                        sb.append(next)
                    }
                }
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }

    private fun resolveIcsTimeZone(rawKey: String): TimeZone {
        val tzParam = rawKey.split(';')
            .drop(1)
            .firstOrNull { it.trim().uppercase(Locale.US).startsWith("TZID=") }
            ?.substringAfter('=')
            ?.trim()
            ?.trim('"')
            ?.takeIf { it.isNotEmpty() }
            ?: return TimeZone.getDefault()

        val available = TimeZone.getAvailableIDs()
        val exact = available.firstOrNull { it == tzParam }
            ?: available.firstOrNull { it.equals(tzParam, ignoreCase = true) }
        if (exact != null) return TimeZone.getTimeZone(exact)

        // Common Windows / Outlook TZID aliases fallback
        val alias = when (tzParam.lowercase(Locale.US)) {
            "china standard time" -> "Asia/Shanghai"
            "tokyo standard time" -> "Asia/Tokyo"
            "korea standard time" -> "Asia/Seoul"
            "singapore standard time" -> "Asia/Singapore"
            "taipei standard time" -> "Asia/Taipei"
            "eastern standard time" -> "America/New_York"
            "central standard time" -> "America/Chicago"
            "mountain standard time" -> "America/Denver"
            "pacific standard time" -> "America/Los_Angeles"
            "gmt standard time", "utc" -> "UTC"
            "w. europe standard time", "central europe standard time" -> "Europe/Berlin"
            else -> null
        }
        return if (alias != null) TimeZone.getTimeZone(alias) else TimeZone.getDefault()
    }

    private fun parseIcsDateTime(raw: String): Pair<Long, Boolean>? =
        Companion.parseIcsDateTime(raw, ::resolveIcsTimeZone)

    private fun trimDir(dir: File, keep: Int) {
        val files = dir.listFiles { f -> f.isFile }?.sortedByDescending { it.lastModified() } ?: return
        if (files.size > keep) {
            files.drop(keep).forEach { runCatching { it.delete() } }
        }
    }

    companion object {
        const val CURRENT_SCHEMA_VERSION = 3

        private val icsTzCalendar: ThreadLocal<Calendar> = object : ThreadLocal<Calendar>() {
            override fun initialValue(): Calendar = Calendar.getInstance()
        }

        private fun parseDigits(s: String, start: Int, len: Int): Int? {
            if (start < 0 || start + len > s.length) return null
            var acc = 0
            for (i in start until start + len) {
                val d = s[i] - '0'
                if (d !in 0..9) return null
                acc = acc * 10 + d
            }
            return acc
        }

        internal fun parseIcsDateTime(
            raw: String,
            tzResolver: (String) -> TimeZone = { TimeZone.getDefault() }
        ): Pair<Long, Boolean>? {
            if (raw.isBlank()) return null
            val colon = raw.indexOf(':')
            if (colon < 0) return null
            val key = raw.substring(0, colon)
            val keyUpper = key.uppercase(Locale.US)
            val value = raw.substring(colon + 1).trim()
            if (value.length < 8) return null
            val hasExplicitValueDate = keyUpper.contains(";VALUE=DATE") &&
                keyUpper.split(';').drop(1).any { it.trim() == "VALUE=DATE" }
            val isDateOnlyValue = value.length == 8 && value.all { it.isDigit() }
            return try {
                val y = parseDigits(value, 0, 4) ?: return null
                val m = parseDigits(value, 4, 2) ?: return null
                val d = parseDigits(value, 6, 2) ?: return null
                if (m !in 1..12 || d !in 1..DateTimeUtil.daysInMonth(y, m)) return null
                when {
                    hasExplicitValueDate || isDateOnlyValue -> {
                        DateTimeUtil.toMillis(y, m, d, 0, 0, 0, 0) to true
                    }
                    value.length >= 15 && (value[8] == 'T' || value[8] == 't') -> {
                        val h = parseDigits(value, 9, 2) ?: return null
                        val min = parseDigits(value, 11, 2) ?: return null
                        val sec = parseDigits(value, 13, 2) ?: return null
                        if (h !in 0..23 || min !in 0..59 || sec !in 0..59) return null
                        if (value.endsWith("Z", ignoreCase = true)) {
                            val utcMs = DateTimeUtil.toEpochDay(y, m, d) * 86_400_000L +
                                (h * 3600L + min * 60L + sec) * 1000L
                            utcMs to false
                        } else {
                            val tz = tzResolver(key)
                            if (tz.id == TimeZone.getDefault().id) {
                                DateTimeUtil.toMillis(y, m, d, h, min, sec, 0) to false
                            } else {
                                val cal = icsTzCalendar.get() ?: Calendar.getInstance(tz)
                                cal.timeZone = tz
                                cal.clear()
                                cal.set(y, m - 1, d, h, min, sec)
                                cal.set(Calendar.MILLISECOND, 0)
                                cal.timeInMillis to false
                            }
                        }
                    }
                    else -> null
                }
            } catch (_: Throwable) {
                null
            }
        }
    }
}

private val UNSAFE_ATTACHMENT_NAME_REGEX = Regex("""[^\w.\-\u4e00-\u9fa5]""")

private inline fun JSONArray.forEachObj(action: (JSONObject) -> Unit) {
    for (i in 0 until length()) {
        val o = optJSONObject(i) ?: continue
        action(o)
    }
}

private fun JSONArray.toStringSet(): Set<String> {
    val out = linkedSetOf<String>()
    for (i in 0 until length()) {
        val s = optString(i, "").trim()
        if (s.isNotEmpty()) out.add(s)
    }
    return out
}

private fun JSONArray.toLongSet(): Set<Long> {
    val out = linkedSetOf<Long>()
    for (i in 0 until length()) {
        val v = optString(i, "").toLongOrNull()
        if (v != null) out.add(v)
    }
    return out
}

private fun JSONObject.optNullableLong(key: String): Long? =
    if (isNull(key) || !has(key)) null else optLong(key)

private fun JSONObject.optNullableInt(key: String): Int? =
    if (isNull(key) || !has(key)) null else optInt(key)

private fun JSONObject.optNullableString(key: String): String? =
    if (isNull(key) || !has(key)) null else optString(key).takeIf { it.isNotEmpty() }
