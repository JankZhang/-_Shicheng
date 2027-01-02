package com.example.system

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import androidx.room.withTransaction
import com.example.core.DateTimeUtil
import com.example.core.DateYmd
import com.example.core.RecurrenceEngine
import com.example.data.local.CalendarEventEntity
import com.example.data.local.NotificationCategory
import com.example.data.local.NotificationRecordEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.ShichengDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class SystemCalendarSyncResult(
    val importedOrUpdated: Int,
    val writtenBack: Int,
    val writeBackError: String? = null,
    val removedFromRemote: Int = 0
)

/**
 * F-17 System Calendar Import & Optional Two-Way Write-back (Local-First conflict resolution).
 */
class SystemCalendarSyncManager(
    private val context: Context,
    private val db: ShichengDatabase,
    private val prefs: PreferencesRepository,
    private val onDataMutated: () -> Unit = {}
) {
    private val syncMutex = Mutex()

    fun hasReadPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun hasWritePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    suspend fun syncNow(): Result<SystemCalendarSyncResult> = withContext(Dispatchers.IO) {
        if (!hasReadPermission()) {
            return@withContext Result.failure(
                SecurityException("未授予日历权限：请先授权（OriginOS 等机型可能需在系统设置中手动开启）")
            )
        }
        if (!syncMutex.tryLock()) {
            return@withContext Result.failure(
                IllegalStateException("系统日历同步正在进行中，请稍候")
            )
        }
        val calDao = db.calendarDao()
        var importedOrUpdated = 0
        try {
            val projection = arrayOf(
                CalendarContract.Events._ID,
                CalendarContract.Events.CALENDAR_ID,
                CalendarContract.Events.TITLE,
                CalendarContract.Events.DESCRIPTION,
                CalendarContract.Events.EVENT_LOCATION,
                CalendarContract.Events.DTSTART,
                CalendarContract.Events.DTEND,
                CalendarContract.Events.DURATION,
                CalendarContract.Events.ALL_DAY,
                CalendarContract.Events.RRULE,
                CalendarContract.Events.EXDATE,
                CalendarContract.Events.DELETED,
                CalendarContract.Events.STATUS,
                CalendarContract.Events.ORIGINAL_ID,
                CalendarContract.Events.ORIGINAL_INSTANCE_TIME,
                CalendarContract.Events.ORIGINAL_ALL_DAY
            )
            context.contentResolver.query(
                CalendarContract.Events.CONTENT_URI,
                projection,
                "${CalendarContract.Events.DELETED} != 1 AND (" +
                    "${CalendarContract.Events.STATUS} IS NULL OR " +
                    "${CalendarContract.Events.STATUS} != ${CalendarContract.Events.STATUS_CANCELED} OR " +
                    "(${CalendarContract.Events.ORIGINAL_ID} IS NOT NULL AND ${CalendarContract.Events.ORIGINAL_ID} != '')" +
                    ")",
                null,
                "${CalendarContract.Events.DTSTART} ASC"
            )?.use { cursor ->
                val idxId = cursor.getColumnIndex(CalendarContract.Events._ID)
                val idxCalId = cursor.getColumnIndex(CalendarContract.Events.CALENDAR_ID)
                val idxTitle = cursor.getColumnIndex(CalendarContract.Events.TITLE)
                val idxDesc = cursor.getColumnIndex(CalendarContract.Events.DESCRIPTION)
                val idxLoc = cursor.getColumnIndex(CalendarContract.Events.EVENT_LOCATION)
                val idxStart = cursor.getColumnIndex(CalendarContract.Events.DTSTART)
                val idxEnd = cursor.getColumnIndex(CalendarContract.Events.DTEND)
                val idxDuration = cursor.getColumnIndex(CalendarContract.Events.DURATION)
                val idxAllDay = cursor.getColumnIndex(CalendarContract.Events.ALL_DAY)
                val idxRrule = cursor.getColumnIndex(CalendarContract.Events.RRULE)
                val idxExdate = cursor.getColumnIndex(CalendarContract.Events.EXDATE)
                val idxStatus = cursor.getColumnIndex(CalendarContract.Events.STATUS)
                val idxOrigId = cursor.getColumnIndex(CalendarContract.Events.ORIGINAL_ID)
                val idxOrigTime = cursor.getColumnIndex(CalendarContract.Events.ORIGINAL_INSTANCE_TIME)
                val idxOrigAllDay = cursor.getColumnIndex(CalendarContract.Events.ORIGINAL_ALL_DAY)

                val scannedRows = mutableListOf<RawSystemEventRow>()
                while (cursor.moveToNext()) {
                    val sysId = cursor.getLong(idxId)
                    val sysCalId = cursor.getLong(idxCalId)
                    val isCanceled = idxStatus >= 0 && !cursor.isNull(idxStatus) &&
                        cursor.getInt(idxStatus) == CalendarContract.Events.STATUS_CANCELED
                    val originalId = if (idxOrigId >= 0 && !cursor.isNull(idxOrigId)) {
                        cursor.getString(idxOrigId)?.trim()?.toLongOrNull()?.takeIf { it > 0L }
                    } else null
                    val originalInstanceTimeMs = if (idxOrigTime >= 0 && !cursor.isNull(idxOrigTime)) {
                        cursor.getLong(idxOrigTime).takeIf { it > 0L }
                    } else null
                    val originalAllDay = if (idxOrigAllDay >= 0 && !cursor.isNull(idxOrigAllDay)) {
                        cursor.getInt(idxOrigAllDay) == 1
                    } else null
                    val title = cursor.getString(idxTitle)?.takeIf { it.isNotBlank() } ?: "(无标题)"
                    val desc = cursor.getString(idxDesc).orEmpty()
                    val loc = cursor.getString(idxLoc).orEmpty()
                    val rawStartMs = if (idxStart >= 0 && !cursor.isNull(idxStart)) cursor.getLong(idxStart) else 0L
                    val rawEndMs = if (idxEnd >= 0 && !cursor.isNull(idxEnd)) cursor.getLong(idxEnd) else 0L
                    val durationStr = if (idxDuration >= 0 && !cursor.isNull(idxDuration)) cursor.getString(idxDuration) else null
                    val allDay = idxAllDay >= 0 && !cursor.isNull(idxAllDay) && cursor.getInt(idxAllDay) == 1
                    val rrule = if (idxRrule >= 0 && !cursor.isNull(idxRrule)) {
                        cursor.getString(idxRrule)?.takeIf { it.isNotBlank() }
                    } else null
                    val rawExdate = if (idxExdate >= 0 && !cursor.isNull(idxExdate)) cursor.getString(idxExdate) else null

                    scannedRows.add(
                        RawSystemEventRow(
                            sysId = sysId,
                            sysCalId = sysCalId,
                            title = title,
                            desc = desc,
                            loc = loc,
                            rawStartMs = rawStartMs,
                            rawEndMs = rawEndMs,
                            durationStr = durationStr,
                            allDay = allDay,
                            rrule = rrule,
                            rawExdate = rawExdate,
                            isCanceled = isCanceled,
                            originalId = originalId,
                            originalInstanceTimeMs = originalInstanceTimeMs,
                            originalAllDay = originalAllDay
                        )
                    )
                }

                val extraExceptionDatesByMaster = buildMergedExceptionDatesByMaster(scannedRows)

                val now = System.currentTimeMillis()
                val allLocalEvents = calDao.getHiddenPurgedEventsOnce() + calDao.getAllEventsOnce()
                val existingBySysId = allLocalEvents
                    .filter { it.systemEventId != null }
                    .associateBy { it.systemEventId!! }
                    .toMutableMap()
                val toInsert = mutableListOf<CalendarEventEntity>()
                val toUpdate = mutableListOf<Pair<Long, CalendarEventEntity>>()
                val overwrittenLocalIds = mutableSetOf<Long>()
                val activeSystemEventIds = HashSet<Long>(scannedRows.size)

                scannedRows.forEach { row ->
                    if (row.isCanceled || row.rawStartMs <= 0L) return@forEach
                    activeSystemEventIds.add(row.sysId)
                    val isExceptionOverride = row.originalId != null
                    val effectiveRrule = if (isExceptionOverride) null else row.rrule
                    val exDatesCsv = if (isExceptionOverride) {
                        ""
                    } else {
                        mergeExDatesCsv(
                            baseExDatesCsv = parseCalendarContractExDates(row.rawExdate, row.allDay),
                            extraDates = extraExceptionDatesByMaster[row.sysId].orEmpty()
                        )
                    }

                    val (startMs, endMs) = resolveImportedBounds(
                        rawStartMs = row.rawStartMs,
                        rawEndMs = row.rawEndMs,
                        durationStr = row.durationStr,
                        isAllDay = row.allDay
                    )

                    val existing = existingBySysId[row.sysId]
                    if (existing == null) {
                        val newEvent = CalendarEventEntity(
                            title = row.title,
                            startTime = startMs,
                            endTime = endMs,
                            isAllDay = row.allDay,
                            location = row.loc,
                            notes = row.desc,
                            recurrenceRule = effectiveRrule,
                            exceptionDatesCsv = exDatesCsv,
                            systemEventId = row.sysId,
                            systemCalendarId = row.sysCalId,
                            lastSyncedAt = now,
                            createdAt = now,
                            updatedAt = now
                        )
                        toInsert.add(newEvent)
                        // Deduplicate repeated systemEventId rows within the same cursor scan
                        existingBySysId[row.sysId] = newEvent
                        importedOrUpdated++
                    } else if (!existing.isTrashed && existing.purgedAt == null && existing.id > 0L && existing.updatedAt <= existing.lastSyncedAt) {
                        // Local-first: only overwrite if active, unmodified locally, and any synced field actually changed.
                        // Preserve local LUNAR: recurrence rules & timing because Android Calendar Provider doesn't support LUNAR RRULEs.
                        val localIsLunarRule = existing.recurrenceRule?.trim()?.startsWith("LUNAR:", ignoreCase = true) == true
                        val nextStartMs = if (localIsLunarRule) existing.startTime else startMs
                        val nextEndMs = if (localIsLunarRule) existing.endTime else endMs
                        val nextAllDay = if (localIsLunarRule) existing.isAllDay else row.allDay
                        val nextRrule = if (localIsLunarRule) existing.recurrenceRule else effectiveRrule
                        val nextExDatesCsv = if (localIsLunarRule) existing.exceptionDatesCsv else exDatesCsv
                        val changed = existing.title != row.title ||
                            existing.startTime != nextStartMs ||
                            existing.endTime != nextEndMs ||
                            existing.isAllDay != nextAllDay ||
                            existing.location != row.loc ||
                            existing.notes != row.desc ||
                            existing.recurrenceRule != nextRrule ||
                            existing.exceptionDatesCsv != nextExDatesCsv
                        if (changed) {
                            val updated = existing.copy(
                                title = row.title,
                                startTime = nextStartMs,
                                endTime = nextEndMs,
                                isAllDay = nextAllDay,
                                location = row.loc,
                                notes = row.desc,
                                recurrenceRule = nextRrule,
                                exceptionDatesCsv = nextExDatesCsv,
                                lastSyncedAt = now,
                                updatedAt = now
                            )
                            toUpdate.add(existing.updatedAt to updated)
                            existingBySysId[row.sysId] = updated
                            overwrittenLocalIds.add(existing.id)
                        }
                    }
                }

                val candidateMissingLocal = allLocalEvents.filter { ev ->
                    val sysId = ev.systemEventId
                    !ev.isTrashed &&
                        ev.purgedAt == null &&
                        ev.id > 0L &&
                        sysId != null &&
                        sysId !in activeSystemEventIds &&
                        !com.example.core.TimeboxEventUtil.isTaskTimeboxEvent(ev) &&
                        ev.updatedAt <= ev.lastSyncedAt
                }
                val confirmedRemovedSysIds = if (candidateMissingLocal.isNotEmpty()) {
                    findRemotelyRemovedSystemEventIds(
                        candidateMissingLocal.mapNotNull { it.systemEventId }.distinct()
                    )
                } else {
                    emptySet()
                }
                val toTrash = if (confirmedRemovedSysIds.isNotEmpty()) {
                    candidateMissingLocal.filter { it.systemEventId in confirmedRemovedSysIds }
                } else {
                    emptyList()
                }
                var removedFromRemote = 0

                if (toInsert.isNotEmpty() || toUpdate.isNotEmpty() || toTrash.isNotEmpty()) {
                    db.withTransaction {
                        toInsert.forEach { calDao.insertEvent(it) }
                        toUpdate.forEach { (expectedUpdatedAt, updated) ->
                            val latest = calDao.getEventById(updated.id)
                            if (latest != null && !latest.isTrashed && latest.purgedAt == null && latest.updatedAt == expectedUpdatedAt) {
                                calDao.updateEvent(updated)
                                importedOrUpdated++
                            } else {
                                overwrittenLocalIds.remove(updated.id)
                            }
                        }
                        toTrash.forEach { candidate ->
                            val latest = calDao.getEventById(candidate.id)
                            if (
                                latest != null &&
                                !latest.isTrashed &&
                                latest.purgedAt == null &&
                                latest.systemEventId == candidate.systemEventId &&
                                latest.updatedAt == candidate.updatedAt
                            ) {
                                calDao.updateEvent(
                                    latest.copy(
                                        isTrashed = true,
                                        trashedAt = now,
                                        updatedAt = now,
                                        lastSyncedAt = now
                                    )
                                )
                                overwrittenLocalIds.add(latest.id)
                                removedFromRemote++
                            }
                        }
                    }
                }

                // Optional two-way write-back for linked locally-modified events
                val pref = prefs.getSnapshot()
                val latestCandidates = if (pref.systemCalendarTwoWaySync) {
                    calDao.getAllEventsOnce().filter { it.id !in overwrittenLocalIds }
                } else {
                    emptyList()
                }
                val (writtenBack, writeErr) = writeBackModifiedLocalEvents(
                    calDao = calDao,
                    candidates = latestCandidates,
                    twoWayEnabled = pref.systemCalendarTwoWaySync
                )
                if (importedOrUpdated > 0 || removedFromRemote > 0) {
                    onDataMutated()
                }
                return@withContext Result.success(
                    SystemCalendarSyncResult(
                        importedOrUpdated = importedOrUpdated,
                        writtenBack = writtenBack,
                        writeBackError = writeErr,
                        removedFromRemote = removedFromRemote
                    )
                )
            }

            // Cursor was null: still run two-way write-back if enabled
            val pref = prefs.getSnapshot()
            val (writtenBack, writeErr) = writeBackModifiedLocalEvents(
                calDao = calDao,
                candidates = if (pref.systemCalendarTwoWaySync) calDao.getAllEventsOnce() else emptyList(),
                twoWayEnabled = pref.systemCalendarTwoWaySync
            )
            if (importedOrUpdated > 0) {
                onDataMutated()
            }
            Result.success(SystemCalendarSyncResult(importedOrUpdated, writtenBack, writeErr))
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            syncMutex.unlock()
        }
    }

    /**
     * Directly verifies candidate systemEventIds against CalendarContract.Events to confirm whether
     * each event was physically removed, soft-deleted (DELETED=1), or canceled (STATUS_CANCELED).
     * If a provider query fails or returns null, candidates in that chunk are conservatively kept.
     */
    private fun findRemotelyRemovedSystemEventIds(candidateSysIds: List<Long>): Set<Long> {
        if (candidateSysIds.isEmpty()) return emptySet()
        val confirmedRemoved = HashSet<Long>()
        val projection = arrayOf(
            CalendarContract.Events._ID,
            CalendarContract.Events.DELETED,
            CalendarContract.Events.STATUS
        )
        candidateSysIds.chunked(200).forEach { chunk ->
            val placeholders = chunk.joinToString(",") { "?" }
            val args = chunk.map { it.toString() }.toTypedArray()
            val cursor = runCatching {
                context.contentResolver.query(
                    CalendarContract.Events.CONTENT_URI,
                    projection,
                    "${CalendarContract.Events._ID} IN ($placeholders)",
                    args,
                    null
                )
            }.getOrNull() ?: return@forEach
            cursor.use { c ->
                val idxId = c.getColumnIndex(CalendarContract.Events._ID)
                val idxDeleted = c.getColumnIndex(CalendarContract.Events.DELETED)
                val idxStatus = c.getColumnIndex(CalendarContract.Events.STATUS)
                val stillActiveInChunk = HashSet<Long>()
                while (c.moveToNext()) {
                    if (idxId < 0 || c.isNull(idxId)) continue
                    val id = c.getLong(idxId)
                    val deleted = idxDeleted >= 0 && !c.isNull(idxDeleted) && c.getInt(idxDeleted) == 1
                    val canceled = idxStatus >= 0 && !c.isNull(idxStatus) &&
                        c.getInt(idxStatus) == CalendarContract.Events.STATUS_CANCELED
                    if (!deleted && !canceled) {
                        stillActiveInChunk.add(id)
                    }
                }
                chunk.forEach { sysId ->
                    if (sysId !in stillActiveInChunk) {
                        confirmedRemoved.add(sysId)
                    }
                }
            }
        }
        return confirmedRemoved
    }

    private suspend fun writeBackModifiedLocalEvents(
        calDao: com.example.data.local.CalendarDao,
        candidates: List<CalendarEventEntity>,
        twoWayEnabled: Boolean
    ): Pair<Int, String?> {
        if (!twoWayEnabled) return 0 to null
        if (!hasWritePermission()) return 0 to "未授予日历写入权限"
        val linkedModified = candidates.filter {
            !it.isTrashed &&
                !com.example.core.TimeboxEventUtil.isTaskTimeboxEvent(it) &&
                it.systemEventId != null &&
                it.updatedAt > it.lastSyncedAt
        }
        var writtenBack = 0
        var unlinkedCount = 0
        var failedCount = 0
        val syncTimestampUpdates = mutableListOf<Triple<Long, Long, Long>>()
        val unlinkUpdates = mutableListOf<Triple<Long, Long, Long>>()
        linkedModified.forEach { candidate ->
            // Re-read latest row right before IPC so concurrent edits or trash actions are respected
            val ev = calDao.getEventById(candidate.id) ?: return@forEach
            val sysId = ev.systemEventId ?: return@forEach
            if (ev.isTrashed || ev.purgedAt != null || ev.updatedAt <= ev.lastSyncedAt) return@forEach
            when (writeBackSingleEvent(ev)) {
                WriteBackOutcome.UPDATED -> {
                    val syncedAt = maxOf(System.currentTimeMillis(), ev.updatedAt)
                    syncTimestampUpdates.add(Triple(ev.id, syncedAt, ev.updatedAt))
                    writtenBack++
                }
                WriteBackOutcome.REMOTE_DELETED -> {
                    val syncedAt = maxOf(System.currentTimeMillis(), ev.updatedAt)
                    unlinkUpdates.add(Triple(ev.id, sysId, syncedAt))
                    unlinkedCount++
                }
                WriteBackOutcome.FAILED -> {
                    failedCount++
                }
            }
        }
        if (syncTimestampUpdates.isNotEmpty() || unlinkUpdates.isNotEmpty()) {
            db.withTransaction {
                syncTimestampUpdates.forEach { (id, syncedAt, expectedUpdatedAt) ->
                    calDao.updateEventSyncTimestampIfUnchanged(id, syncedAt, expectedUpdatedAt)
                }
                unlinkUpdates.forEach { (id, sysId, syncedAt) ->
                    calDao.unlinkSystemEventIfMatching(id, sysId, syncedAt)
                }
            }
        }
        if (unlinkedCount > 0) {
            db.utilityDao().insertNotification(
                NotificationRecordEntity(
                    category = NotificationCategory.SYSTEM,
                    title = "系统日历关联已自动清理",
                    body = "$unlinkedCount 条日程已在系统日历中被删除，已自动解除同步关联并保留本地日程。"
                )
            )
        }
        val writeErr = if (failedCount > 0) {
            val msg = "$failedCount 条日程未能回写到系统日历，请检查日历权限或远端日程状态"
            db.utilityDao().insertNotification(
                NotificationRecordEntity(
                    category = NotificationCategory.SYSTEM,
                    title = "系统日历回写部分失败",
                    body = msg
                )
            )
            msg
        } else {
            null
        }
        return writtenBack to writeErr
    }

    suspend fun writeBackIfEnabled(event: CalendarEventEntity) = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val pref = prefs.getSnapshot()
            if (!pref.systemCalendarTwoWaySync || !hasWritePermission()) return@withLock
            val latest = if (event.id > 0L) db.calendarDao().getEventById(event.id) ?: event else event
            val sysId = latest.systemEventId ?: return@withLock
            if (latest.isTrashed || latest.purgedAt != null || com.example.core.TimeboxEventUtil.isTaskTimeboxEvent(latest)) {
                return@withLock
            }
            when (writeBackSingleEvent(latest)) {
                WriteBackOutcome.UPDATED -> {
                    val syncedAt = maxOf(System.currentTimeMillis(), latest.updatedAt)
                    db.calendarDao().updateEventSyncTimestampIfUnchanged(latest.id, syncedAt, latest.updatedAt)
                }
                WriteBackOutcome.REMOTE_DELETED -> {
                    val syncedAt = maxOf(System.currentTimeMillis(), latest.updatedAt)
                    db.calendarDao().unlinkSystemEventIfMatching(latest.id, sysId, syncedAt)
                    db.utilityDao().insertNotification(
                        NotificationRecordEntity(
                            category = NotificationCategory.SYSTEM,
                            title = "系统日历关联已自动清理",
                            body = "日程「${latest.title}」在系统日历中已不存在，已自动解除同步关联并保留本地副本。"
                        )
                    )
                }
                WriteBackOutcome.FAILED -> {
                    db.utilityDao().insertNotification(
                        NotificationRecordEntity(
                            category = NotificationCategory.SYSTEM,
                            title = "系统日历回写失败",
                            body = "日程「${latest.title}」未能回写到系统日历，请检查日历权限。"
                        )
                    )
                }
            }
        }
    }

    /**
     * Propagates permanent local event deletions to Android's CalendarProvider when two-way sync
     * is enabled and write permission is granted. Returns the subset of systemEventIds that were
     * deleted (or were already deleted/cancelled remotely).
     */
    suspend fun deleteRemoteEventsIfEnabled(systemEventIds: Collection<Long>): Set<Long> = withContext(Dispatchers.IO) {
        val uniqueIds = systemEventIds.filter { it > 0L }.toSet()
        if (uniqueIds.isEmpty()) return@withContext emptySet()
        syncMutex.withLock {
            val pref = prefs.getSnapshot()
            if (!pref.systemCalendarTwoWaySync || !hasWritePermission()) return@withLock emptySet()
            val removed = HashSet<Long>(uniqueIds.size)
            uniqueIds.forEach { sysId ->
                val outcome = runCatching {
                    val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, sysId)
                    val deletedRows = context.contentResolver.delete(uri, null, null)
                    deletedRows > 0 || isRemoteEventDeletedOrMissing(sysId)
                }.getOrDefault(false)
                if (outcome) {
                    removed.add(sysId)
                }
            }
            removed
        }
    }

    private enum class WriteBackOutcome {
        UPDATED,
        REMOTE_DELETED,
        FAILED
    }

    private fun isRemoteEventDeletedOrMissing(sysId: Long): Boolean {
        if (!hasReadPermission()) return false
        return try {
            val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, sysId)
            val projection = arrayOf(
                CalendarContract.Events._ID,
                CalendarContract.Events.DELETED,
                CalendarContract.Events.STATUS
            )
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return true
                val delIdx = cursor.getColumnIndex(CalendarContract.Events.DELETED)
                val statusIdx = cursor.getColumnIndex(CalendarContract.Events.STATUS)
                val isDeleted = delIdx >= 0 && cursor.getInt(delIdx) == 1
                val isCanceled = statusIdx >= 0 && !cursor.isNull(statusIdx) &&
                    cursor.getInt(statusIdx) == CalendarContract.Events.STATUS_CANCELED
                isDeleted || isCanceled
            } ?: false
        } catch (_: Throwable) {
            false
        }
    }

    private fun writeBackSingleEvent(ev: CalendarEventEntity): WriteBackOutcome {
        val sysId = ev.systemEventId ?: return WriteBackOutcome.FAILED
        return try {
            val isLunarRule = ev.recurrenceRule?.trim()?.startsWith("LUNAR:", ignoreCase = true) == true
            val solarRule = RecurrenceEngine.formatRruleForRfc5545(ev.recurrenceRule, isAllDay = ev.isAllDay)
            val values = ContentValues().apply {
                put(CalendarContract.Events.TITLE, ev.title)
                put(CalendarContract.Events.DESCRIPTION, ev.notes)
                put(CalendarContract.Events.EVENT_LOCATION, ev.location)
                if (!isLunarRule) {
                    if (ev.isAllDay) {
                        val startDate = DateTimeUtil.fromMillis(ev.startTime)
                        val endDate = DateTimeUtil.fromMillis(ev.endTime).let { if (it < startDate) startDate else it }
                        val spanDays = (DateTimeUtil.daysBetween(startDate, endDate) + 1).coerceAtLeast(1)
                        put(CalendarContract.Events.DTSTART, dateYmdToUtcMidnightMillis(startDate))
                        put(CalendarContract.Events.ALL_DAY, 1)
                        put(CalendarContract.Events.EVENT_TIMEZONE, "UTC")
                        if (solarRule != null) {
                            put(CalendarContract.Events.RRULE, solarRule)
                            put(CalendarContract.Events.DURATION, "P${spanDays}D")
                            putNull(CalendarContract.Events.DTEND)
                            val exDateStr = formatCalendarContractExDates(ev)
                            if (exDateStr != null) put(CalendarContract.Events.EXDATE, exDateStr) else putNull(CalendarContract.Events.EXDATE)
                        } else {
                            putNull(CalendarContract.Events.RRULE)
                            putNull(CalendarContract.Events.DURATION)
                            putNull(CalendarContract.Events.EXDATE)
                            put(CalendarContract.Events.DTEND, dateYmdToUtcMidnightMillis(endDate.plusDays(1)))
                        }
                    } else {
                        val safeEnd = ev.endTime.coerceAtLeast(ev.startTime)
                        put(CalendarContract.Events.DTSTART, ev.startTime)
                        put(CalendarContract.Events.ALL_DAY, 0)
                        put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
                        if (solarRule != null) {
                            val durSecs = ((safeEnd - ev.startTime) / 1000L).coerceAtLeast(60L)
                            put(CalendarContract.Events.RRULE, solarRule)
                            put(CalendarContract.Events.DURATION, "PT${durSecs}S")
                            putNull(CalendarContract.Events.DTEND)
                            val exDateStr = formatCalendarContractExDates(ev)
                            if (exDateStr != null) put(CalendarContract.Events.EXDATE, exDateStr) else putNull(CalendarContract.Events.EXDATE)
                        } else {
                            putNull(CalendarContract.Events.RRULE)
                            putNull(CalendarContract.Events.DURATION)
                            putNull(CalendarContract.Events.EXDATE)
                            put(CalendarContract.Events.DTEND, safeEnd)
                        }
                    }
                }
            }
            val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, sysId)
            val rows = context.contentResolver.update(uri, values, null, null)
            when {
                rows > 0 -> WriteBackOutcome.UPDATED
                isRemoteEventDeletedOrMissing(sysId) -> WriteBackOutcome.REMOTE_DELETED
                else -> WriteBackOutcome.FAILED
            }
        } catch (_: Throwable) {
            if (isRemoteEventDeletedOrMissing(sysId)) WriteBackOutcome.REMOTE_DELETED else WriteBackOutcome.FAILED
        }
    }

    internal data class RawSystemEventRow(
        val sysId: Long,
        val sysCalId: Long,
        val title: String,
        val desc: String,
        val loc: String,
        val rawStartMs: Long,
        val rawEndMs: Long,
        val durationStr: String?,
        val allDay: Boolean,
        val rrule: String?,
        val rawExdate: String?,
        val isCanceled: Boolean,
        val originalId: Long?,
        val originalInstanceTimeMs: Long?,
        val originalAllDay: Boolean?
    )

    companion object {
        private val ISO_DURATION_REGEX = Regex(
            """^[+-]?P(?:(\d+)W)?(?:(\d+)D)?(?:T?(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?)?$""",
            RegexOption.IGNORE_CASE
        )

        /**
         * Collects single-occurrence override and cancellation dates (ORIGINAL_ID + ORIGINAL_INSTANCE_TIME)
         * from CalendarContract exception rows so they can be folded into each master recurring event's
         * exceptionDatesCsv.
         */
        internal fun buildMergedExceptionDatesByMaster(
            rows: List<RawSystemEventRow>
        ): Map<Long, Set<DateYmd>> {
            val masterAllDayBySysId = HashMap<Long, Boolean>(rows.size)
            rows.forEach { row ->
                if (row.originalId == null) {
                    masterAllDayBySysId[row.sysId] = row.allDay
                }
            }
            val result = HashMap<Long, MutableSet<DateYmd>>()
            rows.forEach { row ->
                val masterId = row.originalId ?: return@forEach
                val origTimeMs = row.originalInstanceTimeMs ?: return@forEach
                if (origTimeMs <= 0L) return@forEach
                val origIsAllDay = row.originalAllDay ?: masterAllDayBySysId[masterId] ?: row.allDay
                val exDate = if (origIsAllDay) {
                    utcMillisToDateYmd(origTimeMs)
                } else {
                    DateTimeUtil.fromMillis(origTimeMs)
                }
                result.getOrPut(masterId) { linkedSetOf() }.add(exDate)
            }
            return result
        }

        internal fun mergeExDatesCsv(baseExDatesCsv: String, extraDates: Set<DateYmd>): String {
            if (extraDates.isEmpty()) return baseExDatesCsv
            val merged = linkedSetOf<DateYmd>()
            merged.addAll(RecurrenceEngine.parseExceptions(baseExDatesCsv))
            merged.addAll(extraDates)
            return RecurrenceEngine.serializeExceptions(merged)
        }

        /**
         * Parses RFC 2445 / ISO-8601 duration strings used by Android CalendarProvider
         * (e.g. "P3600S", "PT1H30M", "P1D", "P1W") into milliseconds.
         */
        internal fun parseIsoDurationMillis(raw: String?): Long? {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty() || trimmed.equals("P", ignoreCase = true) || trimmed.equals("PT", ignoreCase = true)) {
                return null
            }
            val match = ISO_DURATION_REGEX.matchEntire(trimmed) ?: return null
            val weeks = match.groupValues[1].toLongOrNull() ?: 0L
            val days = match.groupValues[2].toLongOrNull() ?: 0L
            val hours = match.groupValues[3].toLongOrNull() ?: 0L
            val mins = match.groupValues[4].toLongOrNull() ?: 0L
            val secs = match.groupValues[5].toLongOrNull() ?: 0L
            val totalMs = (weeks * 7L + days) * 86_400_000L +
                hours * 3_600_000L +
                mins * 60_000L +
                secs * 1_000L
            return totalMs.takeIf { it > 0L }
        }

        internal fun utcMillisToDateYmd(utcMillis: Long): DateYmd {
            val epochDay = if (utcMillis >= 0L) {
                utcMillis / 86_400_000L
            } else {
                (utcMillis - 86_399_999L) / 86_400_000L
            }
            return DateTimeUtil.fromEpochDay(epochDay)
        }

        internal fun dateYmdToUtcMidnightMillis(date: DateYmd): Long =
            date.toEpochDay() * 86_400_000L

        /**
         * Resolves CalendarContract raw DTSTART/DTEND/DURATION into local CalendarEventEntity bounds:
         * - All-day events are converted from UTC midnight (with exclusive DTEND) to local inclusive start/end of day.
         * - Timed events fall back to RFC 2445 DURATION when DTEND is omitted (standard for recurring system events).
         */
        internal fun resolveImportedBounds(
            rawStartMs: Long,
            rawEndMs: Long,
            durationStr: String?,
            isAllDay: Boolean
        ): Pair<Long, Long> {
            val parsedDurationMs = parseIsoDurationMillis(durationStr)
            if (isAllDay) {
                val startDate = utcMillisToDateYmd(rawStartMs)
                val exclusiveEndUtcMs = when {
                    rawEndMs > rawStartMs -> rawEndMs
                    parsedDurationMs != null -> rawStartMs + parsedDurationMs
                    else -> rawStartMs + 86_400_000L
                }
                val endDateInclusive = utcMillisToDateYmd(exclusiveEndUtcMs - 1L).let {
                    if (it < startDate) startDate else it
                }
                return startDate.toStartOfDayMillis() to endDateInclusive.toEndOfDayMillis()
            }
            val endMs = when {
                rawEndMs >= rawStartMs && rawEndMs > 0L -> rawEndMs
                parsedDurationMs != null -> rawStartMs + parsedDurationMs
                else -> rawStartMs
            }
            return rawStartMs to endMs
        }

        internal fun parseCalendarContractExDates(rawExdate: String?, isAllDay: Boolean): String {
            if (rawExdate.isNullOrBlank()) return ""
            val dates = linkedSetOf<DateYmd>()
            val segments = rawExdate.split('\n', '\r').map { it.trim() }.filter { it.isNotEmpty() }
            segments.forEach { seg ->
                val semiIdx = seg.indexOf(';')
                val tzId: String?
                val body: String
                if (semiIdx > 0) {
                    val prefix = seg.substring(0, semiIdx).trim()
                    if (prefix.length >= 8 && prefix.take(8).all(Char::isDigit)) {
                        tzId = null
                        body = seg
                    } else {
                        tzId = prefix.substringAfter("TZID=", prefix).trim('"').takeIf { it.isNotEmpty() }
                        body = seg.substring(semiIdx + 1)
                    }
                } else {
                    tzId = null
                    body = seg
                }
                body.split(',', ';').forEach { rawToken ->
                    val token = rawToken.trim()
                    if (token.length < 8) return@forEach
                    val y = token.substring(0, 4).toIntOrNull() ?: return@forEach
                    val m = token.substring(4, 6).toIntOrNull() ?: return@forEach
                    val d = token.substring(6, 8).toIntOrNull() ?: return@forEach
                    if (m !in 1..12 || d !in 1..DateTimeUtil.daysInMonth(y, m)) return@forEach
                    if (isAllDay || token.length < 15 || (token[8] != 'T' && token[8] != 't')) {
                        dates.add(DateYmd(y, m, d))
                        return@forEach
                    }
                    val h = token.substring(9, 11).toIntOrNull()
                    val min = token.substring(11, 13).toIntOrNull()
                    val sec = token.substring(13, 15).toIntOrNull()
                    if (h == null || min == null || sec == null || h !in 0..23 || min !in 0..59 || sec !in 0..59) {
                        dates.add(DateYmd(y, m, d))
                        return@forEach
                    }
                    when {
                        token.endsWith("Z", ignoreCase = true) -> {
                            val utcMs = DateTimeUtil.toEpochDay(y, m, d) * 86_400_000L +
                                (h * 3600L + min * 60L + sec) * 1000L
                            dates.add(DateTimeUtil.fromMillis(utcMs))
                        }
                        !tzId.isNullOrBlank() -> {
                            val tz = TimeZone.getTimeZone(tzId)
                            val cal = Calendar.getInstance(tz).apply {
                                clear()
                                set(y, m - 1, d, h, min, sec)
                                set(Calendar.MILLISECOND, 0)
                            }
                            dates.add(DateTimeUtil.fromMillis(cal.timeInMillis))
                        }
                        else -> dates.add(DateYmd(y, m, d))
                    }
                }
            }
            return RecurrenceEngine.serializeExceptions(dates)
        }

        internal fun formatCalendarContractExDates(ev: CalendarEventEntity): String? {
            val exceptions = RecurrenceEngine.parseExceptions(ev.exceptionDatesCsv)
                .distinct()
                .sorted()
            if (exceptions.isEmpty()) return null
            return if (ev.isAllDay) {
                exceptions.joinToString(",") { d ->
                    "%04d%02d%02dT000000Z".format(Locale.US, d.year, d.month, d.day)
                }
            } else {
                val utcFmt = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val startHm = DateTimeUtil.timeFromMillis(ev.startTime)
                val secOffsetMs = ((ev.startTime % 60_000L) + 60_000L) % 60_000L / 1000L * 1000L
                exceptions.joinToString(",") { d ->
                    val occMs = d.toMillisAt(startHm.hour, startHm.minute) + secOffsetMs
                    utcFmt.format(Date(occMs))
                }
            }
        }
    }
}
