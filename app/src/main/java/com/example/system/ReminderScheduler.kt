package com.example.system

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.room.withTransaction
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.R
import com.example.ShichengApp
import com.example.core.*
import com.example.data.local.*
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Rolling 30-day / nearest-5 AlarmManager scheduler + exact cancellation registry (Fixes B-01)
 * + 2-hour WorkManager self-check + Boot/Time rebuild.
 */
class ReminderScheduler(
    private val context: Context,
    private val db: ShichengDatabase,
    private val prefs: PreferencesRepository
) {
    private data class AlarmSignature(
        val sourceType: String,
        val sourceId: Long,
        val triggerAtMillis: Long,
        val channelId: String,
        val title: String,
        val body: String,
        val route: String,
        val exactMode: Boolean
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val rebuildMutex = Mutex()
    private val scheduledSignatures = ConcurrentHashMap<Int, AlarmSignature>()
    private val rescheduleLock = Any()
    private var rescheduleJob: kotlinx.coroutines.Job? = null

    fun scheduleDebouncedRebuild() {
        synchronized(rescheduleLock) {
            rescheduleJob?.cancel()
            rescheduleJob = scope.launch {
                delay(400)
                rebuildAllAlarms(logIfRebuilt = false)
            }
        }
    }

    fun canScheduleExactAlarms(): Boolean {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) am.canScheduleExactAlarms() else true
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true
    }

    /**
     * Fixes B-01: Revokes EVERY scheduled alarm, snooze alarm, AND active status-bar notification
     * associated with a deleted/completed/archived entity.
     */
    fun cancelForSourceAsync(sourceType: String, sourceId: Long) {
        scope.launch {
            cancelForSource(sourceType, sourceId)
        }
    }

    suspend fun cancelForSource(sourceType: String, sourceId: Long) {
        val utilDao = db.utilityDao()
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val records = utilDao.getAlarmsForSource(sourceType, sourceId)
        records.forEach { rec ->
            val pi = buildAlarmPendingIntent(
                requestCode = rec.requestCode,
                sourceType = rec.sourceType,
                sourceId = rec.sourceId,
                channelId = NotificationChannels.TASK,
                title = "",
                body = "",
                route = DeepLinkRouter.ROUTE_TASKS,
                retryCount = rec.retryCount,
                createIfMissing = false
            )
            if (pi != null) {
                am?.cancel(pi)
                pi.cancel()
            }
            nm?.cancel(rec.notificationId)
            scheduledSignatures.remove(rec.requestCode)
        }
        scheduledSignatures.entries.removeIf {
            it.value.sourceType == sourceType && it.value.sourceId == sourceId
        }
        // Also cancel deterministic notification id just in case
        nm?.cancel(stableNotificationId(sourceType, sourceId))
        utilDao.deleteAlarmsForSource(sourceType, sourceId)
        if (sourceType == "habit") {
            HabitReminderWorkManager.cancelForHabit(context, sourceId)
        }
    }

    /**
     * Cancels ONLY pending 10-minute follow-up retry alarms (retryCount > 0) for a source,
     * preserving any future scheduled primary reminders (retryCount == 0) on the same item.
     */
    fun cancelRetryAlarmsForSourceAsync(
        sourceType: String,
        sourceId: Long,
        cancelNotification: Boolean = false
    ) {
        scope.launch {
            cancelRetryAlarmsForSource(sourceType, sourceId, cancelNotification)
        }
    }

    suspend fun cancelRetryAlarmsForSource(
        sourceType: String,
        sourceId: Long,
        cancelNotification: Boolean = false
    ) {
        val utilDao = db.utilityDao()
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val records = if (sourceId > 0L) {
            utilDao.getAlarmsForSource(sourceType, sourceId).filter { it.retryCount > 0 }
        } else {
            utilDao.getAllScheduledAlarms().filter { it.sourceType == sourceType && it.retryCount > 0 }
        }
        records.forEach { rec ->
            val pi = buildAlarmPendingIntent(
                requestCode = rec.requestCode,
                sourceType = rec.sourceType,
                sourceId = rec.sourceId,
                channelId = NotificationChannels.TASK,
                title = "",
                body = "",
                route = DeepLinkRouter.ROUTE_TASKS,
                retryCount = rec.retryCount,
                createIfMissing = false
            )
            if (pi != null) {
                am?.cancel(pi)
                pi.cancel()
            }
            if (cancelNotification) {
                nm?.cancel(rec.notificationId)
            }
            scheduledSignatures.remove(rec.requestCode)
            utilDao.deleteScheduledAlarm(rec.requestCode)
        }
        if (cancelNotification && sourceId > 0L) {
            nm?.cancel(stableNotificationId(sourceType, sourceId))
        }
        if (sourceType == "habit" && sourceId > 0L) {
            HabitReminderWorkManager.cancelSnoozeAndNotification(
                context = context,
                habitId = sourceId,
                cancelNotification = cancelNotification
            )
        }
    }

    fun cancelAllRetryAlarmsAsync() {
        scope.launch {
            cancelAllRetryAlarms()
        }
    }

    suspend fun cancelAllRetryAlarms() {
        val utilDao = db.utilityDao()
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val records = utilDao.getAllScheduledAlarms().filter { it.retryCount > 0 }
        records.forEach { rec ->
            val pi = buildAlarmPendingIntent(
                requestCode = rec.requestCode,
                sourceType = rec.sourceType,
                sourceId = rec.sourceId,
                channelId = NotificationChannels.TASK,
                title = "",
                body = "",
                route = DeepLinkRouter.ROUTE_TASKS,
                retryCount = rec.retryCount,
                createIfMissing = false
            )
            if (pi != null) {
                am?.cancel(pi)
                pi.cancel()
            }
            scheduledSignatures.remove(rec.requestCode)
            utilDao.deleteScheduledAlarm(rec.requestCode)
        }
        val habitIds = db.habitDao().getAllHabitsOnce().map { it.id }
        HabitReminderWorkManager.cancelAllSnoozes(context, habitIds)
    }

    suspend fun syncHabitReminder(habitId: Long): Long? {
        NotificationChannels.ensureAll(context)
        return HabitReminderWorkManager.syncHabit(context, db, habitId)
    }

    suspend fun cancelAllScheduledAlarmsAndWork() = rebuildMutex.withLock {
        val utilDao = db.utilityDao()
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val records = utilDao.getAllScheduledAlarms()
        records.forEach { rec ->
            val pi = buildAlarmPendingIntent(
                requestCode = rec.requestCode,
                sourceType = rec.sourceType,
                sourceId = rec.sourceId,
                channelId = NotificationChannels.TASK,
                title = "",
                body = "",
                route = DeepLinkRouter.ROUTE_TASKS,
                retryCount = rec.retryCount,
                createIfMissing = false
            )
            if (pi != null) {
                am?.cancel(pi)
                pi.cancel()
            }
            nm?.cancel(rec.notificationId)
            utilDao.deleteScheduledAlarm(rec.requestCode)
        }
        scheduledSignatures.clear()
        HabitReminderWorkManager.cancelAll(context)
        RitualReminderScheduler.cancelAll(context)
    }

    suspend fun rebuildAllAlarms(
        logIfRebuilt: Boolean = false,
        justFiredSourceType: String? = null,
        justFiredSourceId: Long = -1L,
        justFiredTriggerAt: Long = 0L,
        forceReRegister: Boolean = false
    ): Int = rebuildMutex.withLock {
        NotificationChannels.ensureAll(context)
        if (forceReRegister) {
            scheduledSignatures.clear()
        }
        val exactMode = canScheduleExactAlarms()
        val now = System.currentTimeMillis()
        val minTrigger = now + 1_000L
        val windowEnd = now + 30L * 86_400_000L
        val pref = prefs.getSnapshot()
        val utilDao = db.utilityDao()
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return@withLock 0

        val allOldAlarms = utilDao.getAllScheduledAlarms()
        val oldPrimaryByReqCode = allOldAlarms
            .filter { it.retryCount == 0 }
            .associateBy { it.requestCode }
        val oldRetryAlarms = allOldAlarms.filter { it.retryCount > 0 }

        data class Candidate(
            val sourceType: String,
            val sourceId: Long,
            val triggerAt: Long,
            val channelId: String,
            val title: String,
            val body: String,
            val route: String
        )

        val candidates = mutableListOf<Candidate>()

        // 1. Tasks & Subtasks
        val allNonNoteTasks = db.taskDao().getAllTasksOnce().filter { !it.isNote }
        val tasks = allNonNoteTasks.filter { it.status == TaskStatus.TODO }
        val subtaskActiveParents = allNonNoteTasks.filter {
            it.status == TaskStatus.TODO || it.status == TaskStatus.DONE
        }
        val remindersByTask = db.taskDao().getAllRemindersOnce().groupBy { it.taskId }
        val subtasksByTask = db.taskDao().getAllSubtasksOnce().groupBy { it.taskId }

        tasks.forEach { task ->
            val rems = remindersByTask[task.id].orEmpty()
            rems.forEach { r ->
                val triggers = TaskReminderEngine.computeTriggerTimes(task, r, now, windowEnd)
                triggers.forEach { trig ->
                    candidates.add(
                        Candidate(
                            sourceType = "task",
                            sourceId = task.id,
                            triggerAt = trig,
                            channelId = NotificationChannels.TASK,
                            title = if (TaskReminderEngine.isDailyBeforeDue(r)) "每日截止提醒" else "任务提醒",
                            body = task.title.ifBlank { "(无标题)" },
                            route = DeepLinkRouter.ROUTE_TASK_EDITOR
                        )
                    )
                }
            }
        }
        subtaskActiveParents.forEach { task ->
            subtasksByTask[task.id].orEmpty().filter { !it.isDone }.forEach { sub ->
                val subRems = TaskReminderEngine.decodeRemindersCsv(
                    csv = sub.remindersCsv,
                    legacyReminderHm = sub.reminderTimeHm,
                    taskId = task.id
                )
                subRems.forEach { sr ->
                    val triggers = TaskReminderEngine.computeSubtaskTriggerTimes(
                        subtask = sub,
                        parentDueAt = task.dueAt,
                        reminder = sr,
                        nowMillis = now,
                        windowEndMillis = windowEnd,
                        parentIsAllDay = task.isAllDay
                    )
                    triggers.forEach { trig ->
                        candidates.add(
                            Candidate(
                                sourceType = "subtask",
                                sourceId = sub.id,
                                triggerAt = trig,
                                channelId = NotificationChannels.SUBTASK,
                                title = if (TaskReminderEngine.isDailyBeforeDue(sr)) "子任务每日提醒" else "子任务提醒",
                                body = sub.title.ifBlank { "(未命名)" },
                                route = DeepLinkRouter.ROUTE_SUBTASK_EDITOR
                            )
                        )
                    }
                }
            }
        }

        // 2. Calendar Events
        val events = db.calendarDao().getAllEventsOnce().filter { !it.isTrashed }
        val today = DateTimeUtil.today()
        val endDate = today.plusDays(30)
        events.forEach { ev ->
            val offsets = ev.reminderOffsetsCsv.split(",").mapNotNull { it.trim().toIntOrNull() }
            if (offsets.isNotEmpty()) {
                val anchorDate = DateTimeUtil.fromMillis(ev.startTime)
                val startHm = DateTimeUtil.timeFromMillis(ev.startTime)
                val maxOffsetDays = ((offsets.maxOrNull()?.coerceAtLeast(0) ?: 0) / 1440 + 1).coerceAtMost(30)
                val occDates = if (ev.recurrenceRule.isNullOrBlank()) {
                    listOf(anchorDate)
                } else {
                    RecurrenceEngine.expand(
                        anchorDate = anchorDate,
                        rawRule = ev.recurrenceRule,
                        exceptionDates = RecurrenceEngine.parseExceptions(ev.exceptionDatesCsv).toSet(),
                        windowStart = today,
                        windowEnd = endDate.plusDays(maxOffsetDays)
                    )
                }
                var scheduledOccs = 0
                for (d in occDates) {
                    val baseMs = if (ev.isAllDay) d.toMillisAt(9, 0) else d.toMillisAt(startHm.hour, startHm.minute)
                    var addedForOcc = false
                    offsets.forEach { off ->
                        val trig = baseMs - off * 60_000L
                        if (trig in minTrigger..windowEnd) {
                            candidates.add(
                                Candidate(
                                    sourceType = "event",
                                    sourceId = ev.id,
                                    triggerAt = trig,
                                    channelId = NotificationChannels.EVENT,
                                    title = "日程提醒",
                                    body = ev.title.ifBlank { "(无标题)" },
                                    route = DeepLinkRouter.ROUTE_EVENT_EDITOR
                                )
                            )
                            addedForOcc = true
                        }
                    }
                    if (addedForOcc) {
                        scheduledOccs++
                        if (scheduledOccs >= 5) break
                    }
                }
            }
            // Custom absolute date-time reminders on event ("yyyy-MM-dd HH:mm")
            parseCustomDateTimeReminders(ev.customRemindersCsv).forEach { trig ->
                if (trig in minTrigger..windowEnd) {
                    candidates.add(
                        Candidate(
                            sourceType = "event",
                            sourceId = ev.id,
                            triggerAt = trig,
                            channelId = NotificationChannels.EVENT,
                            title = "日程提醒",
                            body = ev.title.ifBlank { "(无标题)" },
                            route = DeepLinkRouter.ROUTE_EVENT_EDITOR
                        )
                    )
                }
            }
        }

        // 3. Habits (scheduled independently via WorkManager for exact per-habit persistence)
        val habitWorkCount = HabitReminderWorkManager.syncAll(context, db, force = forceReRegister)

        // 4. Countdowns (09:00 on selected days-before offsets: 0, 1, 3, 7)
        val activeCountdowns = db.utilityDao().getAllCountdownsOnce().filter { !it.isTrashed }
        activeCountdowns.forEach { cd ->
            val daysOffsets = CountdownEngine.parseReminderDays(cd)
            if (daysOffsets.isEmpty()) return@forEach
            val info = CountdownEngine.evaluate(cd, today)
            daysOffsets.forEach { daysBefore ->
                val remindDate = info.nextSolarDate.plusDays(-daysBefore)
                val trig = remindDate.toMillisAt(9, 0)
                if (trig in minTrigger..windowEnd) {
                    val bodyText = if (daysBefore == 0) {
                        "就是今天：${cd.name}"
                    } else {
                        "还有 $daysBefore 天：${cd.name}"
                    }
                    candidates.add(
                        Candidate(
                            sourceType = "countdown",
                            sourceId = cd.id,
                            triggerAt = trig,
                            channelId = NotificationChannels.COUNTDOWN,
                            title = "倒计时提醒",
                            body = bodyText,
                            route = DeepLinkRouter.ROUTE_COUNTDOWN
                        )
                    )
                }
            }
        }

        // 5. Courses (only when semester has started)
        val courses = db.utilityDao().getAllCoursesOnce().filter { !it.isTrashed && it.reminderMinutes >= 0 }
        if (courses.isNotEmpty()) {
            val periodMap = CourseScheduleEngine.resolvePeriodMap(db.utilityDao().getPeriodTimesOnce())
            val periodStartHmByPeriod = HashMap<Int, TimeHm>(periodMap.size * 2)
            periodMap.forEach { (p, slot) ->
                TimeHm.parse(slot.startHm)?.let { periodStartHmByPeriod[p] = it }
            }
            val semesterMondayEpoch = DateYmd.parse(pref.semesterStartDateIso)
                ?.let { DateTimeUtil.startOfWeek(it, 1).toEpochDay() }

            data class PreparedCourseAlarm(
                val course: CourseEntity,
                val weekMask: Int,
                val startHm: TimeHm,
                val startSlot: PeriodSlot,
                val endSlot: PeriodSlot,
                val title: String,
                val body: String
            )

            val preparedByDow = HashMap<Int, MutableList<PreparedCourseAlarm>>(8)
            courses.forEach { c ->
                val startSlot = periodMap[c.startPeriod] ?: return@forEach
                val startHm = periodStartHmByPeriod[c.startPeriod] ?: return@forEach
                val endSlot = periodMap[c.endPeriod] ?: startSlot
                val customWeeks = CourseScheduleEngine.parseCustomWeeks(c.customWeeksCsv)
                var weekMask = 0
                if (customWeeks.isNotEmpty()) {
                    customWeeks.forEach { w ->
                        if (w in 1..CourseScheduleEngine.MAX_WEEKS) {
                            weekMask = weekMask or (1 shl w)
                        }
                    }
                } else {
                    val s = c.startWeek.coerceIn(1, CourseScheduleEngine.MAX_WEEKS)
                    val e = c.endWeek.coerceIn(s, CourseScheduleEngine.MAX_WEEKS)
                    for (w in s..e) {
                        val active = when (c.weekType) {
                            1 -> w % 2 == 1
                            2 -> w % 2 == 0
                            else -> true
                        }
                        if (active) weekMask = weekMask or (1 shl w)
                    }
                }
                if (weekMask == 0) return@forEach
                val loc = if (c.location.isNotBlank()) " · ${c.location}" else ""
                val periodLabel = if (c.startPeriod == c.endPeriod) {
                    "第${c.startPeriod}节"
                } else {
                    "第${c.startPeriod}-${c.endPeriod}节"
                }
                preparedByDow.getOrPut(c.dayOfWeek) { mutableListOf() }.add(
                    PreparedCourseAlarm(
                        course = c,
                        weekMask = weekMask,
                        startHm = startHm,
                        startSlot = startSlot,
                        endSlot = endSlot,
                        title = c.name.ifBlank { "课程提醒" },
                        body = "$periodLabel ${startSlot.startHm}-${endSlot.endHm}$loc"
                    )
                )
            }
            preparedByDow.values.forEach { list -> list.sortBy { it.course.startPeriod } }

            if (preparedByDow.isNotEmpty()) {
                val todayEpoch = today.toEpochDay()
                for (dOff in 0..14) {
                    val curEpoch = todayEpoch + dOff
                    val currentWeek = if (semesterMondayEpoch == null) {
                        1
                    } else {
                        val diffDays = curEpoch - semesterMondayEpoch
                        if (diffDays < 0L) continue
                        ((diffDays / 7L).toInt() + 1).coerceAtLeast(1)
                    }
                    if (currentWeek !in 1..CourseScheduleEngine.MAX_WEEKS) continue
                    val dow = (((curEpoch + 3L) % 7L + 7L) % 7L).toInt() + 1
                    val dayPrepared = preparedByDow[dow] ?: continue
                    val d = today.plusDays(dOff)
                    val weekBit = 1 shl currentWeek
                    dayPrepared.forEach { p ->
                        if ((p.weekMask and weekBit) == 0) return@forEach
                        val trig = d.toMillisAt(p.startHm.hour, p.startHm.minute) - p.course.reminderMinutes * 60_000L
                        if (trig in minTrigger..windowEnd) {
                            candidates.add(
                                Candidate(
                                    sourceType = "course",
                                    sourceId = p.course.id,
                                    triggerAt = trig,
                                    channelId = NotificationChannels.COURSE,
                                    title = p.title,
                                    body = p.body,
                                    route = DeepLinkRouter.ROUTE_COURSES
                                )
                            )
                        }
                    }
                }
            }
        }

        // 6. Daily Digest
        if (pref.dailyDigestEnabled) {
            val hm = TimeHm.parse(pref.dailyDigestTimeHm)
            if (hm != null) {
                val digestMinTrigger = if (
                    justFiredSourceType == "digest" &&
                    justFiredSourceId == 1L &&
                    justFiredTriggerAt > 0L
                ) {
                    maxOf(minTrigger, justFiredTriggerAt + 2_001L)
                } else {
                    minTrigger
                }
                var dayOffset = 0
                var trig = today.toMillisAt(hm.hour, hm.minute)
                while (trig < digestMinTrigger && dayOffset < 3) {
                    dayOffset++
                    trig = today.plusDays(dayOffset).toMillisAt(hm.hour, hm.minute)
                }
                candidates.add(
                    Candidate(
                        sourceType = "digest",
                        sourceId = 1L,
                        triggerAt = trig,
                        channelId = NotificationChannels.DAILY_DIGEST,
                        title = "拾程 · 每日日报",
                        body = "",
                        route = DeepLinkRouter.ROUTE_TASKS
                    )
                )
            }
        }

        // Guard against early-wake OS delivery re-scheduling the exact same trigger that just fired
        val filteredCandidates = if (justFiredSourceType != null && justFiredTriggerAt > 0L) {
            candidates.filterNot { cand ->
                cand.sourceType == justFiredSourceType &&
                    cand.sourceId == justFiredSourceId &&
                    cand.triggerAt <= justFiredTriggerAt + 2_000L
            }
        } else {
            candidates
        }

        // Rolling schedule: nearest 20 non-digest + digest (always kept) for high reliability under Doze
        val digestList = filteredCandidates.filter { it.sourceType == "digest" }
        val topUpcoming = filteredCandidates.filter { it.sourceType != "digest" }.sortedBy { it.triggerAt }.take(20)
        val toSchedule = topUpcoming + digestList

        val targetMap = LinkedHashMap<Int, Pair<Candidate, AlarmSignature>>(toSchedule.size * 2)
        val usedPrimaryReqCodes = HashSet<Int>(toSchedule.size * 2)
        toSchedule.forEach { cand ->
            var reqCode = stablePrimaryRequestCode(cand.sourceType, cand.sourceId, cand.triggerAt)
            while (!usedPrimaryReqCodes.add(reqCode)) {
                reqCode = if (reqCode >= 10_019_999) 20_000 else reqCode + 1
            }
            val sig = AlarmSignature(
                sourceType = cand.sourceType,
                sourceId = cand.sourceId,
                triggerAtMillis = cand.triggerAt,
                channelId = cand.channelId,
                title = cand.title,
                body = cand.body,
                route = cand.route,
                exactMode = exactMode
            )
            targetMap[reqCode] = cand to sig
        }

        // Cancel only obsolete or changed primary alarms
        val reqCodesToDelete = mutableListOf<Int>()
        oldPrimaryByReqCode.forEach { (reqCode, rec) ->
            val next = targetMap[reqCode]
            val unchanged = next != null &&
                rec.triggerAtMillis == next.second.triggerAtMillis &&
                scheduledSignatures[reqCode] == next.second
            if (!unchanged) {
                val pi = buildAlarmPendingIntent(
                    requestCode = rec.requestCode,
                    sourceType = rec.sourceType,
                    sourceId = rec.sourceId,
                    channelId = NotificationChannels.TASK,
                    title = "",
                    body = "",
                    route = DeepLinkRouter.ROUTE_TASKS,
                    retryCount = 0,
                    createIfMissing = false
                )
                if (pi != null) {
                    am.cancel(pi)
                    pi.cancel()
                }
                if (next == null) {
                    reqCodesToDelete.add(rec.requestCode)
                    scheduledSignatures.remove(reqCode)
                }
            }
        }

        // Register only new or changed primary alarms
        var scheduledCount = 0
        val alarmsToInsert = mutableListOf<ScheduledAlarmEntity>()
        targetMap.forEach { (reqCode, pair) ->
            val (cand, sig) = pair
            val existing = oldPrimaryByReqCode[reqCode]
            val unchanged = existing != null &&
                existing.triggerAtMillis == sig.triggerAtMillis &&
                scheduledSignatures[reqCode] == sig
            if (unchanged) {
                scheduledCount++
                return@forEach
            }
            val notifId = stableNotificationId(cand.sourceType, cand.sourceId)
            val pi = buildAlarmPendingIntent(
                requestCode = reqCode,
                sourceType = cand.sourceType,
                sourceId = cand.sourceId,
                channelId = cand.channelId,
                title = cand.title,
                body = cand.body,
                route = cand.route,
                retryCount = 0,
                createIfMissing = true,
                triggerAtMillis = cand.triggerAt
            ) ?: return@forEach
            setAlarmCompat(am, cand.triggerAt, pi)
            alarmsToInsert.add(
                ScheduledAlarmEntity(
                    requestCode = reqCode,
                    sourceType = cand.sourceType,
                    sourceId = cand.sourceId,
                    triggerAtMillis = cand.triggerAt,
                    notificationId = notifId,
                    retryCount = 0
                )
            )
            scheduledSignatures[reqCode] = sig
            scheduledCount++
        }

        // Reconcile pending snooze & persistent retry alarms (retryCount > 0):
        // - Prune expired rows (missed while powered off) and rows whose source entity is no longer active
        // - Re-register still-future active snooze/retry alarms in AlarmManager on reboot / time-change / self-check
        if (oldRetryAlarms.isNotEmpty()) {
            val activeTasksById = tasks.associateBy { it.id }
            val activeSubtasksById = subtaskActiveParents.flatMap { t ->
                subtasksByTask[t.id].orEmpty().filter { !it.isDone }
            }.associateBy { it.id }
            val activeEventsById = events.associateBy { it.id }
            val activeCountdownsById = activeCountdowns.associateBy { it.id }
            val activeCoursesById = courses.associateBy { it.id }

            oldRetryAlarms.forEach { rec ->
                val isExpired = rec.triggerAtMillis <= minTrigger
                val isSourceValid = when (rec.sourceType) {
                    "task" -> rec.sourceId in activeTasksById
                    "subtask" -> rec.sourceId in activeSubtasksById
                    "event" -> rec.sourceId in activeEventsById
                    "countdown" -> rec.sourceId in activeCountdownsById
                    "course" -> rec.sourceId in activeCoursesById
                    "digest" -> pref.dailyDigestEnabled
                    else -> false
                }
                if (isExpired || !isSourceValid) {
                    val pi = buildAlarmPendingIntent(
                        requestCode = rec.requestCode,
                        sourceType = rec.sourceType,
                        sourceId = rec.sourceId,
                        channelId = rec.channelId.ifBlank { NotificationChannels.TASK },
                        title = rec.title,
                        body = rec.body,
                        route = rec.route.ifBlank { DeepLinkRouter.ROUTE_TASKS },
                        retryCount = rec.retryCount,
                        createIfMissing = false
                    )
                    if (pi != null) {
                        am.cancel(pi)
                        pi.cancel()
                    }
                    reqCodesToDelete.add(rec.requestCode)
                    scheduledSignatures.remove(rec.requestCode)
                } else {
                    val fallbackChannel = when (rec.sourceType) {
                        "task" -> NotificationChannels.TASK
                        "subtask" -> NotificationChannels.SUBTASK
                        "event" -> NotificationChannels.EVENT
                        "countdown" -> NotificationChannels.COUNTDOWN
                        "course" -> NotificationChannels.COURSE
                        "digest" -> NotificationChannels.DAILY_DIGEST
                        else -> NotificationChannels.TASK
                    }
                    val fallbackTitle = when (rec.sourceType) {
                        "task" -> "任务提醒"
                        "subtask" -> "子任务提醒"
                        "event" -> "日程提醒"
                        "countdown" -> "倒计时提醒"
                        "course" -> activeCoursesById[rec.sourceId]?.name?.ifBlank { "课程提醒" } ?: "课程提醒"
                        "digest" -> "拾程 · 每日日报"
                        else -> "拾程提醒"
                    }
                    val fallbackBody = when (rec.sourceType) {
                        "task" -> activeTasksById[rec.sourceId]?.title?.ifBlank { "(无标题)" }.orEmpty()
                        "subtask" -> activeSubtasksById[rec.sourceId]?.title?.ifBlank { "(未命名)" }.orEmpty()
                        "event" -> activeEventsById[rec.sourceId]?.title?.ifBlank { "(无标题)" }.orEmpty()
                        "countdown" -> activeCountdownsById[rec.sourceId]?.name.orEmpty()
                        "course" -> activeCoursesById[rec.sourceId]?.location.orEmpty()
                        else -> ""
                    }
                    val fallbackRoute = when (rec.sourceType) {
                        "task" -> DeepLinkRouter.ROUTE_TASK_EDITOR
                        "subtask" -> DeepLinkRouter.ROUTE_SUBTASK_EDITOR
                        "event" -> DeepLinkRouter.ROUTE_EVENT_EDITOR
                        "countdown" -> DeepLinkRouter.ROUTE_COUNTDOWN
                        "course" -> DeepLinkRouter.ROUTE_COURSES
                        else -> DeepLinkRouter.ROUTE_TASKS
                    }
                    val resolvedChannel = rec.channelId.ifBlank { fallbackChannel }
                    val resolvedTitle = rec.title.ifBlank { fallbackTitle }
                    val resolvedBody = rec.body.ifBlank { fallbackBody }
                    val resolvedRoute = rec.route.ifBlank { fallbackRoute }
                    val retrySig = AlarmSignature(
                        sourceType = rec.sourceType,
                        sourceId = rec.sourceId,
                        triggerAtMillis = rec.triggerAtMillis,
                        channelId = resolvedChannel,
                        title = resolvedTitle,
                        body = resolvedBody,
                        route = resolvedRoute,
                        exactMode = exactMode
                    )
                    if (forceReRegister || scheduledSignatures[rec.requestCode] != retrySig) {
                        val pi = buildAlarmPendingIntent(
                            requestCode = rec.requestCode,
                            sourceType = rec.sourceType,
                            sourceId = rec.sourceId,
                            channelId = resolvedChannel,
                            title = resolvedTitle,
                            body = resolvedBody,
                            route = resolvedRoute,
                            retryCount = rec.retryCount,
                            createIfMissing = true,
                            triggerAtMillis = rec.triggerAtMillis
                        )
                        if (pi != null) {
                            setAlarmCompat(am, rec.triggerAtMillis, pi)
                            scheduledSignatures[rec.requestCode] = retrySig
                        }
                    }
                    scheduledCount++
                }
            }
        }

        if (reqCodesToDelete.isNotEmpty() || alarmsToInsert.isNotEmpty()) {
            db.withTransaction {
                reqCodesToDelete.chunked(500).forEach { utilDao.deleteScheduledAlarmsByRequestCodes(it) }
                if (alarmsToInsert.isNotEmpty()) {
                    utilDao.insertScheduledAlarms(alarmsToInsert)
                }
            }
        }

        val totalScheduled = scheduledCount + habitWorkCount
        if (logIfRebuilt && totalScheduled > 0) {
            db.utilityDao().insertNotification(
                NotificationRecordEntity(
                    category = NotificationCategory.SYSTEM,
                    title = "提醒计划已重建",
                    body = "定期自检发现提醒需要同步，已重建 $totalScheduled 条提醒。"
                )
            )
        }
        return@withLock totalScheduled
    }

    fun scheduleSnoozeOrRetry(
        sourceType: String,
        sourceId: Long,
        channelId: String,
        title: String,
        body: String,
        route: String,
        retryCount: Int
    ) {
        scope.launch {
            scheduleSnoozeOrRetrySuspend(
                sourceType = sourceType,
                sourceId = sourceId,
                channelId = channelId,
                title = title,
                body = body,
                route = route,
                retryCount = retryCount
            )
        }
    }

    suspend fun scheduleSnoozeOrRetrySuspend(
        sourceType: String,
        sourceId: Long,
        channelId: String,
        title: String,
        body: String,
        route: String,
        retryCount: Int
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAt = System.currentTimeMillis() + 10 * 60_000L
        val reqCode = stableRequestCode(sourceType, sourceId, 100 + retryCount)
        val notifId = stableNotificationId(sourceType, sourceId)
        val pi = buildAlarmPendingIntent(
            requestCode = reqCode,
            sourceType = sourceType,
            sourceId = sourceId,
            channelId = channelId,
            title = title,
            body = body,
            route = route,
            retryCount = retryCount,
            createIfMissing = true,
            triggerAtMillis = triggerAt
        ) ?: return
        setAlarmCompat(am, triggerAt, pi)
        scheduledSignatures[reqCode] = AlarmSignature(
            sourceType = sourceType,
            sourceId = sourceId,
            triggerAtMillis = triggerAt,
            channelId = channelId,
            title = title,
            body = body,
            route = route,
            exactMode = canScheduleExactAlarms()
        )
        db.utilityDao().insertScheduledAlarm(
            ScheduledAlarmEntity(
                requestCode = reqCode,
                sourceType = sourceType,
                sourceId = sourceId,
                triggerAtMillis = triggerAt,
                notificationId = notifId,
                retryCount = retryCount,
                channelId = channelId,
                title = title,
                body = body,
                route = route
            )
        )
    }

    private fun setAlarmCompat(am: AlarmManager, triggerAt: Long, pi: PendingIntent) {
        try {
            if (canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }

    fun buildAlarmPendingIntent(
        requestCode: Int,
        sourceType: String,
        sourceId: Long,
        channelId: String,
        title: String,
        body: String,
        route: String,
        retryCount: Int,
        createIfMissing: Boolean,
        triggerAtMillis: Long = 0L
    ): PendingIntent? {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = ReminderAlarmReceiver.ACTION_FIRE
            putExtra(ReminderAlarmReceiver.EXTRA_SOURCE_TYPE, sourceType)
            putExtra(ReminderAlarmReceiver.EXTRA_SOURCE_ID, sourceId)
            putExtra(ReminderAlarmReceiver.EXTRA_CHANNEL_ID, channelId)
            putExtra(ReminderAlarmReceiver.EXTRA_TITLE, title)
            putExtra(ReminderAlarmReceiver.EXTRA_BODY, body)
            putExtra(ReminderAlarmReceiver.EXTRA_ROUTE, route)
            putExtra(ReminderAlarmReceiver.EXTRA_RETRY_COUNT, retryCount)
            putExtra(ReminderAlarmReceiver.EXTRA_REQ_CODE, requestCode)
            if (triggerAtMillis > 0L) {
                putExtra(ReminderAlarmReceiver.EXTRA_TRIGGER_AT, triggerAtMillis)
            }
        }
        val flags = if (createIfMissing) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        }
        return PendingIntent.getBroadcast(context, requestCode, intent, flags)
    }

    fun ensureSelfCheckWorker() {
        val req = PeriodicWorkRequestBuilder<ReminderSelfCheckWorker>(2, TimeUnit.HOURS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "shicheng_reminder_self_check",
            ExistingPeriodicWorkPolicy.KEEP,
            req
        )
    }

    companion object {
        private fun mixHash(sourceType: String, sourceId: Long, salt: Int): Int {
            var h = sourceType.hashCode()
            h = h * 31 + (sourceId xor (sourceId ushr 32)).toInt()
            h = h * 31 + salt
            h = h xor (h ushr 16)
            h *= 0x45d9f3b
            h = h xor (h ushr 16)
            return h and 0x7fffffff
        }

        fun stableNotificationId(sourceType: String, sourceId: Long): Int =
            abs((sourceType.hashCode() * 31 + sourceId.hashCode())) % 800000 + 10000

        /**
         * Partitioned requestCode bands to prevent collisions:
         * - Primary reminders (salt < 100): [20_000 .. 10_019_999]
         * - Snooze / 10-min retry reminders (salt >= 100): [21_000_000 .. 29_899_999], split by retryCount
         */
        fun stablePrimaryRequestCode(sourceType: String, sourceId: Long, triggerAtMillis: Long): Int {
            val triggerMinuteBucket = triggerAtMillis / 60_000L
            val triggerSalt = (triggerMinuteBucket xor (triggerMinuteBucket ushr 24)).toInt()
            return 20_000 + (mixHash(sourceType, sourceId, triggerSalt) % 10_000_000)
        }

        fun stableRequestCode(sourceType: String, sourceId: Long, salt: Int): Int {
            return if (salt >= 100) {
                val retrySlot = (salt - 100).coerceIn(1, 9)
                20_000_000 + retrySlot * 1_000_000 + (mixHash(sourceType, sourceId, salt) % 900_000)
            } else {
                20_000 + (mixHash(sourceType, sourceId, salt) % 10_000_000)
            }
        }

        /**
         * Partitioned requestCode for notification actions (complete/snooze/dismiss/delete),
         * strictly disjoint from alarm and notification IDs.
         */
        fun stableActionRequestCode(sourceType: String, sourceId: Long, actionSlot: Int): Int {
            val slot = actionSlot.coerceIn(1, 9)
            return 30_000_000 + slot * 1_000_000 + (mixHash(sourceType, sourceId, slot * 97) % 900_000)
        }

        private val WHITESPACE_REGEX = Regex("""\s+""")

        /**
         * Parses comma-separated custom event date-time reminder tokens ("yyyy-MM-dd HH:mm").
         */
        fun parseCustomDateTimeTokens(csv: String): List<String> =
            csv.split(",")
                .map { it.trim() }
                .filter { token -> parseSingleDateTimeMillis(token) != null }
                .distinct()
                .sorted()

        fun parseCustomDateTimeReminders(csv: String): List<Long> =
            csv.split(",")
                .asSequence()
                .mapNotNull { parseSingleDateTimeMillis(it) }
                .distinct()
                .sorted()
                .toList()

        fun parseSingleDateTimeMillis(token: String): Long? {
            val parts = token.trim().split(WHITESPACE_REGEX)
            if (parts.size != 2) return null
            val d = DateYmd.parse(parts[0]) ?: return null
            val hm = TimeHm.parse(parts[1]) ?: return null
            return d.toMillisAt(hm.hour, hm.minute)
        }

        fun formatCustomDateTimeToken(date: DateYmd, hm: TimeHm): String =
            "${date.toIsoString()} ${hm.toHmString()}"
    }
}

class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? ShichengApp ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                kotlinx.coroutines.withTimeoutOrNull(8_500L) {
                    when (intent.action) {
                        ACTION_SNOOZE -> {
                            val sourceType = intent.getStringExtra(EXTRA_SOURCE_TYPE) ?: return@withTimeoutOrNull
                            val sourceId = intent.getLongExtra(EXTRA_SOURCE_ID, -1L)
                            val channelId = intent.getStringExtra(EXTRA_CHANNEL_ID) ?: NotificationChannels.TASK
                            val title = intent.getStringExtra(EXTRA_TITLE) ?: "提醒"
                            val body = intent.getStringExtra(EXTRA_BODY) ?: ""
                            val route = intent.getStringExtra(EXTRA_ROUTE) ?: DeepLinkRouter.ROUTE_TASKS
                            // Cancel any pending persistent retry alarm first so snooze never causes duplicate rings
                            app.container.reminderScheduler.cancelRetryAlarmsForSource(
                                sourceType = sourceType,
                                sourceId = sourceId,
                                cancelNotification = true
                            )
                            app.container.reminderScheduler.scheduleSnoozeOrRetrySuspend(
                                sourceType, sourceId, channelId, title, body, route, retryCount = 1
                            )
                        }
                        ACTION_DISMISS -> {
                            val sourceType = intent.getStringExtra(EXTRA_SOURCE_TYPE) ?: return@withTimeoutOrNull
                            val sourceId = intent.getLongExtra(EXTRA_SOURCE_ID, -1L)
                            app.container.reminderScheduler.cancelRetryAlarmsForSource(
                                sourceType = sourceType,
                                sourceId = sourceId,
                                cancelNotification = true
                            )
                        }
                    ACTION_TASK_COMPLETE -> {
                        val taskId = intent.getLongExtra(EXTRA_SOURCE_ID, -1L)
                        if (taskId > 0L) {
                            val task = app.container.db.taskDao().getTaskById(taskId)
                            if (task != null && !task.isNote && task.status == TaskStatus.TODO) {
                                val lockMsg = app.container.repository.getBlockingPrerequisitesMessage(
                                    taskId,
                                    includeUndoneSubtaskPrerequisites = true
                                )
                                if (lockMsg != null) {
                                    Handler(Looper.getMainLooper()).post {
                                        Toast.makeText(context.applicationContext, lockMsg, Toast.LENGTH_SHORT).show()
                                    }
                                } else {
                                    // Cancel current notification & old alarms BEFORE completion so recurring tasks keep their newly scheduled next-cycle alarm
                                    app.container.reminderScheduler.cancelForSource("task", taskId)
                                    val resultMsg = app.container.repository.toggleTaskCompletion(taskId)
                                    if (resultMsg != null) {
                                        if (resultMsg.startsWith("🔒")) {
                                            app.container.reminderScheduler.scheduleDebouncedRebuild()
                                        }
                                        Handler(Looper.getMainLooper()).post {
                                            Toast.makeText(context.applicationContext, resultMsg, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                    app.container.widgetUpdateBus.refreshTasksWidgetNow()
                                    app.container.widgetUpdateBus.refreshAgendaWidgetNow()
                                    app.container.widgetUpdateBus.refreshQuadHubNow()
                                }
                            } else {
                                app.container.reminderScheduler.cancelForSource("task", taskId)
                            }
                        }
                    }
                    ACTION_SUBTASK_COMPLETE -> {
                        val subtaskId = intent.getLongExtra(EXTRA_SOURCE_ID, -1L)
                        if (subtaskId > 0L) {
                            val sub = app.container.repository.getSubtaskById(subtaskId)
                            val parent = sub?.let { app.container.db.taskDao().getTaskById(it.taskId) }
                            val parentActive = parent != null && !parent.isNote &&
                                (parent.status == TaskStatus.TODO || parent.status == TaskStatus.DONE)
                            if (sub != null && !sub.isDone && parentActive) {
                                val lockMsg = app.container.repository.getBlockingPrerequisitesMessage(
                                    FocusGoalFilter.encodeSubtaskFocusId(subtaskId)
                                )
                                if (lockMsg != null) {
                                    Handler(Looper.getMainLooper()).post {
                                        Toast.makeText(context.applicationContext, lockMsg, Toast.LENGTH_SHORT).show()
                                    }
                                } else {
                                    // Cancel current notification & old alarms BEFORE completion so recurring subtasks keep their newly scheduled next-cycle alarm
                                    app.container.reminderScheduler.cancelForSource("subtask", subtaskId)
                                    val resultMsg = app.container.repository.updateSubtask(sub.copy(isDone = true))
                                    if (resultMsg != null) {
                                        if (resultMsg.startsWith("🔒")) {
                                            app.container.reminderScheduler.scheduleDebouncedRebuild()
                                        }
                                        Handler(Looper.getMainLooper()).post {
                                            Toast.makeText(context.applicationContext, resultMsg, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                    app.container.widgetUpdateBus.refreshTasksWidgetNow()
                                    app.container.widgetUpdateBus.refreshAgendaWidgetNow()
                                    app.container.widgetUpdateBus.refreshQuadHubNow()
                                }
                            } else {
                                app.container.reminderScheduler.cancelForSource("subtask", subtaskId)
                            }
                        }
                    }
                    ACTION_HABIT_CHECKIN -> {
                        val habitId = intent.getLongExtra(EXTRA_SOURCE_ID, -1L)
                        if (habitId > 0L) {
                            val pref = app.container.prefs.getSnapshot()
                            val checkInResult = app.container.repository.checkInHabit(
                                habitId = habitId,
                                date = DateTimeUtil.today(),
                                forceFull = true,
                                allowResetWhenDone = false
                            )
                            val notifId = ReminderScheduler.stableNotificationId("habit", habitId)
                            (context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)?.cancel(notifId)
                            when (checkInResult) {
                                com.example.data.repository.ShichengRepository.HabitCheckInResult.CHECKED_IN -> {
                                    if (pref.habitHapticsEnabled) {
                                        com.example.ui.habits.HabitHaptics.triggerHabitComplete(
                                            context = context.applicationContext,
                                            view = null,
                                            isMilestone = false,
                                            enabled = true
                                        )
                                    }
                                    app.container.widgetUpdateBus.refreshHabitsWidgetNow()
                                    app.container.widgetUpdateBus.refreshQuadHubNow()
                                    app.container.widgetUpdateBus.refreshTasksWidgetNow()
                                    if (pref.habitHapticsEnabled) {
                                        kotlinx.coroutines.delay(420L)
                                    }
                                }
                                com.example.data.repository.ShichengRepository.HabitCheckInResult.BLOCKED_FROZEN -> {
                                    Handler(Looper.getMainLooper()).post {
                                        Toast.makeText(
                                            context.applicationContext,
                                            "该习惯当前处于假期冻结中，无需打卡",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    app.container.widgetUpdateBus.refreshHabitsWidgetNow()
                                    app.container.widgetUpdateBus.refreshQuadHubNow()
                                }
                                else -> {
                                    app.container.widgetUpdateBus.refreshHabitsWidgetNow()
                                    app.container.widgetUpdateBus.refreshQuadHubNow()
                                }
                            }
                        }
                    }
                    ACTION_HABIT_SNOOZE -> {
                        val habitId = intent.getLongExtra(EXTRA_SOURCE_ID, -1L)
                        if (habitId > 0L) {
                            val notifId = ReminderScheduler.stableNotificationId("habit", habitId)
                            (context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)?.cancel(notifId)
                            HabitReminderWorkManager.scheduleSnooze(context, habitId, delayMinutes = 10)
                        }
                    }
                    ACTION_FIRE -> handleFire(context, app, intent)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handleFire(context: Context, app: ShichengApp, intent: Intent) {
        val sourceType = intent.getStringExtra(EXTRA_SOURCE_TYPE) ?: return
        val sourceId = intent.getLongExtra(EXTRA_SOURCE_ID, -1L)
        val channelId = intent.getStringExtra(EXTRA_CHANNEL_ID) ?: NotificationChannels.TASK
        var title = intent.getStringExtra(EXTRA_TITLE) ?: "提醒"
        var body = intent.getStringExtra(EXTRA_BODY) ?: ""
        val route = intent.getStringExtra(EXTRA_ROUTE) ?: DeepLinkRouter.ROUTE_TASKS
        val retryCount = intent.getIntExtra(EXTRA_RETRY_COUNT, 0)
        val reqCode = intent.getIntExtra(EXTRA_REQ_CODE, 0)
        val firedTriggerAt = intent.getLongExtra(EXTRA_TRIGGER_AT, 0L)

        val db = app.container.db
        db.utilityDao().deleteScheduledAlarm(reqCode)

        // Deduplicate exact same primary alarm firing within 90 seconds (guards duplicate OS deliveries)
        if (retryCount == 0 && firedTriggerAt > 0L) {
            val nowMs = System.currentTimeMillis()
            val dedupKey = "$sourceType:$sourceId:$firedTriggerAt"
            val prevFired = recentPrimaryFires.put(dedupKey, nowMs)
            recentPrimaryFires.entries.removeIf { nowMs - it.value > 120_000L }
            if (prevFired != null && nowMs - prevFired < 90_000L) {
                return
            }
        }

        // Validate source is still active and resolve the exact launch target entity ID!
        var launchEntityId: Long? = sourceId.takeIf { it > 0 }
        if (sourceType == "digest") {
            val pref = app.container.prefs.getSnapshot()
            if (!pref.dailyDigestEnabled) return
            val today = DateTimeUtil.today()
            val todayStart = today.toStartOfDayMillis()
            val todayEnd = today.toEndOfDayMillis()
            val allTasksRaw = db.taskDao().getAllTasksOnce()
            val completedRecords = db.taskDao().getAllCompletedTaskRecordsOnce()
            val nonNotes = allTasksRaw.filter { !it.isNote && it.status != TaskStatus.TRASHED }
            val nowMs = System.currentTimeMillis()
            val dueToday = nonNotes.count {
                it.status == TaskStatus.TODO &&
                    it.dueAt != null &&
                    it.dueAt in todayStart..todayEnd &&
                    !TaskScheduleEngine.isTaskOverdue(it, today, nowMs)
            }
            val overdue = nonNotes.count { it.status == TaskStatus.TODO && TaskScheduleEngine.isTaskOverdue(it, today, nowMs) }
            val doneToday = com.example.core.CompletedTaskLedger.mergeCompletedTasks(allTasksRaw, completedRecords)
                .count { it.completedAt != null && it.completedAt in todayStart..todayEnd }

            val todayEvents = db.calendarDao().getAllEventsOnce()
                .filter { !it.isTrashed && !com.example.core.TimeboxEventUtil.isTaskTimeboxEvent(it) }
                .count { ev ->
                    RecurrenceEngine.resolveEventOccurrenceOnDate(
                        startTime = ev.startTime,
                        endTime = ev.endTime,
                        isAllDay = ev.isAllDay,
                        recurrenceRule = ev.recurrenceRule,
                        exceptionDatesCsv = ev.exceptionDatesCsv,
                        targetDate = today
                    ) != null
                }

            val allHabits = db.habitDao().getAllHabitsOnce().filter { !it.isArchived && !it.isTrashed }
            val todayIso = today.toIsoString()
            val todayLogByHabit = db.habitDao().getAllLogsOnce()
                .asSequence()
                .filter { it.dateIso == todayIso }
                .associateBy { it.habitId }
            val freezesByHabit = db.habitDao().getAllFreezesOnce().groupBy { it.habitId }
            val pendingHabitsToday = allHabits.count { h ->
                if (!HabitStatsEngine.isScheduledDay(h, today)) {
                    false
                } else {
                    val todayLog = todayLogByHabit[h.id]
                    val isChecked = HabitStatsEngine.isLogCompleted(h, todayLog)
                    val isSkipped = todayLog?.isSkipped == true
                    val isFrozen = HabitStatsEngine.isFrozenOn(freezesByHabit[h.id].orEmpty(), today) != null
                    !isChecked && !isSkipped && !isFrozen
                }
            }

            val allCourses = db.utilityDao().getAllCoursesOnce().filter { !it.isTrashed }
            val todayCourses = CourseScheduleEngine.coursesForDate(allCourses, pref.semesterStartDateIso, today).second.size

            val parts = listOfNotNull(
                if (dueToday > 0) "今日到期 $dueToday 件" else null,
                if (overdue > 0) "已逾期 $overdue 件" else null,
                if (todayEvents > 0) "日程 $todayEvents 项" else null,
                if (pendingHabitsToday > 0) "待打卡习惯 $pendingHabitsToday 项" else null,
                if (todayCourses > 0) "课程 $todayCourses 节" else null,
                if (doneToday > 0) "已完成 $doneToday 件" else null
            )
            body = if (parts.isEmpty()) {
                "今天暂无待办与日程安排，保持好节奏"
            } else {
                parts.joinToString(" · ")
            }
            title = "拾程 · 每日日报"
        } else {
            val stillValid = when (sourceType) {
                "task" -> db.taskDao().getTaskById(sourceId)?.let { !it.isNote && it.status == TaskStatus.TODO } == true
                "subtask" -> {
                    val sub = db.taskDao().getSubtaskById(sourceId)
                    if (sub != null) {
                        launchEntityId = sub.id
                    }
                    sub != null && !sub.isDone && db.taskDao().getTaskById(sub.taskId)?.let {
                        !it.isNote && (it.status == TaskStatus.TODO || it.status == TaskStatus.DONE)
                    } == true
                }
                "event" -> db.calendarDao().getEventById(sourceId)?.let { !it.isTrashed } == true
                "habit" -> db.habitDao().getHabitById(sourceId)?.let { !it.isArchived && !it.isTrashed } == true
                "countdown" -> db.utilityDao().getCountdownById(sourceId)?.let {
                    !it.isTrashed && CountdownEngine.parseReminderDays(it).isNotEmpty()
                } == true
                "course" -> db.utilityDao().getCourseById(sourceId)?.let { !it.isTrashed && it.reminderMinutes >= 0 } == true
                else -> true
            }
            if (!stillValid) return
        }

        val displayBody = if (retryCount > 0) "（第 ${retryCount + 1} 次提醒）$body" else body

        // Log into Notification Center on first fire (including Daily Digest per confirmed rule!)
        if (retryCount == 0) {
            app.container.repository.logNotification(
                category = NotificationCategory.REMINDER,
                title = title,
                body = displayBody,
                route = route,
                entityId = launchEntityId
            )
        }

        val pref = app.container.prefs.getSnapshot()

        // Send Android notification if permission granted
        if (app.container.reminderScheduler.hasNotificationPermission()) {
            val notifId = ReminderScheduler.stableNotificationId(sourceType, sourceId)
            val contentIntent = PendingIntent.getActivity(
                context,
                notifId,
                DeepLinkRouter.createLaunchIntent(context, route, launchEntityId),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val smallIconRes = if (sourceType == "digest") R.drawable.ic_notif_digest else R.drawable.ic_notif_reminder
            val publicVersion = if (pref.lockScreenHideContent) {
                NotificationCompat.Builder(context, channelId)
                    .setSmallIcon(smallIconRes)
                    .setContentTitle("拾程")
                    .setContentText("你有一条新提醒，解锁后查看详情")
                    .build()
            } else null

            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(smallIconRes)
                .setContentTitle(title)
                .setContentText(displayBody)
                .setAutoCancel(true)
                .setContentIntent(contentIntent)
                .setPriority(if (sourceType == "digest") NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
                .setCategory(if (sourceType == "digest") NotificationCompat.CATEGORY_STATUS else NotificationCompat.CATEGORY_ALARM)
                .setVisibility(
                    if (pref.lockScreenHideContent) NotificationCompat.VISIBILITY_PRIVATE
                    else NotificationCompat.VISIBILITY_PUBLIC
                )
            if (publicVersion != null) {
                builder.setPublicVersion(publicVersion)
            }

            if (sourceType != "digest") {
                if (sourceType == "task" || sourceType == "subtask") {
                    val completeIntent = Intent(context, ReminderAlarmReceiver::class.java).apply {
                        action = if (sourceType == "task") ACTION_TASK_COMPLETE else ACTION_SUBTASK_COMPLETE
                        data = Uri.parse("shicheng://reminder-action/$sourceType/$sourceId/complete")
                        putExtra(EXTRA_SOURCE_TYPE, sourceType)
                        putExtra(EXTRA_SOURCE_ID, sourceId)
                    }
                    val completePi = PendingIntent.getBroadcast(
                        context,
                        ReminderScheduler.stableActionRequestCode(sourceType, sourceId, 3),
                        completeIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    builder.addAction(0, "标记完成", completePi)
                }
                val snoozeIntent = Intent(context, ReminderAlarmReceiver::class.java).apply {
                    action = ACTION_SNOOZE
                    data = Uri.parse("shicheng://reminder-action/$sourceType/$sourceId/snooze")
                    putExtra(EXTRA_SOURCE_TYPE, sourceType)
                    putExtra(EXTRA_SOURCE_ID, sourceId)
                    putExtra(EXTRA_CHANNEL_ID, channelId)
                    putExtra(EXTRA_TITLE, title)
                    putExtra(EXTRA_BODY, body)
                    putExtra(EXTRA_ROUTE, route)
                }
                val snoozePi = PendingIntent.getBroadcast(
                    context,
                    ReminderScheduler.stableActionRequestCode(sourceType, sourceId, 1),
                    snoozeIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val dismissIntent = Intent(context, ReminderAlarmReceiver::class.java).apply {
                    action = ACTION_DISMISS
                    data = Uri.parse("shicheng://reminder-action/$sourceType/$sourceId/dismiss")
                    putExtra(EXTRA_SOURCE_TYPE, sourceType)
                    putExtra(EXTRA_SOURCE_ID, sourceId)
                }
                val dismissPi = PendingIntent.getBroadcast(
                    context,
                    ReminderScheduler.stableActionRequestCode(sourceType, sourceId, 2),
                    dismissIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val deleteIntent = Intent(context, ReminderAlarmReceiver::class.java).apply {
                    action = ACTION_DISMISS
                    data = Uri.parse("shicheng://reminder-action/$sourceType/$sourceId/delete")
                    putExtra(EXTRA_SOURCE_TYPE, sourceType)
                    putExtra(EXTRA_SOURCE_ID, sourceId)
                }
                val deletePi = PendingIntent.getBroadcast(
                    context,
                    ReminderScheduler.stableActionRequestCode(sourceType, sourceId, 4),
                    deleteIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.setDeleteIntent(deletePi)
                builder.addAction(0, "稍后提醒", snoozePi)
                builder.addAction(0, "忽略", dismissPi)
            }

            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.notify(notifId, builder.build())
            if (sourceType != "digest" && pref.silentModeForceVibrate) {
                com.example.ui.habits.HabitHaptics.triggerHabitReminder(context.applicationContext)
            }
        }

        // Optional persistent follow-up reminder up to 3 total fires (10-minute interval) when enabled
        if (sourceType != "digest" && pref.reminderPersistentRetryEnabled && retryCount < 2) {
            app.container.reminderScheduler.scheduleSnoozeOrRetrySuspend(
                sourceType, sourceId, channelId, title, body, route, retryCount = retryCount + 1
            )
        }

        // Roll forward next reminders (excluding the exact trigger that just fired) BEFORE any non-critical haptic tail wait
        app.container.reminderScheduler.rebuildAllAlarms(
            logIfRebuilt = false,
            justFiredSourceType = if (retryCount == 0) sourceType else null,
            justFiredSourceId = sourceId,
            justFiredTriggerAt = if (firedTriggerAt > 0L) firedTriggerAt else System.currentTimeMillis()
        )
    }

    companion object {
        private val recentPrimaryFires = ConcurrentHashMap<String, Long>()
        const val ACTION_FIRE = "com.example.shicheng.ACTION_REMINDER_FIRE"
        const val ACTION_SNOOZE = "com.example.shicheng.ACTION_REMINDER_SNOOZE"
        const val ACTION_DISMISS = "com.example.shicheng.ACTION_REMINDER_DISMISS"
        const val ACTION_TASK_COMPLETE = "com.example.shicheng.ACTION_REMINDER_TASK_COMPLETE"
        const val ACTION_SUBTASK_COMPLETE = "com.example.shicheng.ACTION_REMINDER_SUBTASK_COMPLETE"
        const val ACTION_HABIT_CHECKIN = "com.example.shicheng.ACTION_HABIT_CHECKIN"
        const val ACTION_HABIT_SNOOZE = "com.example.shicheng.ACTION_HABIT_SNOOZE"
        const val EXTRA_SOURCE_TYPE = "source_type"
        const val EXTRA_SOURCE_ID = "source_id"
        const val EXTRA_CHANNEL_ID = "channel_id"
        const val EXTRA_TITLE = "title"
        const val EXTRA_BODY = "body"
        const val EXTRA_ROUTE = "route"
        const val EXTRA_RETRY_COUNT = "retry_count"
        const val EXTRA_REQ_CODE = "req_code"
        const val EXTRA_TRIGGER_AT = "trigger_at"
    }
}

class BootAndTimeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? ShichengApp ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                kotlinx.coroutines.withTimeoutOrNull(8_500L) {
                    app.container.reminderScheduler.rebuildAllAlarms(logIfRebuilt = false, forceReRegister = true)
                    RitualReminderScheduler.syncAll(app, app.container.prefs.getSnapshot(), force = true)
                    com.example.widgets.WidgetMidnightScheduler.scheduleNextMidnightRefresh(app)
                    com.example.widgets.WidgetMidnightScheduler.scheduleNextCourseBoundaryRefresh(app)
                    app.container.widgetUpdateBus.requestRefresh(immediate = true)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class ReminderSelfCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? ShichengApp ?: return Result.success()
        app.container.repository.purgeExpiredHiddenItems()
        app.container.reminderScheduler.rebuildAllAlarms(logIfRebuilt = false, forceReRegister = true)
        RitualReminderScheduler.syncAll(app, app.container.prefs.getSnapshot(), force = true)
        com.example.widgets.WidgetMidnightScheduler.scheduleNextMidnightRefresh(app)
        com.example.widgets.WidgetMidnightScheduler.scheduleNextCourseBoundaryRefresh(app)
        app.container.widgetUpdateBus.refreshAllNow()
        return Result.success()
    }
}
