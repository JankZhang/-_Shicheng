package com.example.system

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.R
import com.example.ShichengApp
import com.example.core.DateTimeUtil
import com.example.core.HabitStatsEngine
import com.example.core.DeepLinkRouter
import com.example.core.TimeHm
import com.example.data.local.HabitEntity
import com.example.data.local.HabitFreezeEntity
import com.example.data.local.ShichengDatabase
import com.example.ui.habits.HabitHaptics
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * WorkManager-backed daily habit reminder scheduler.
 * Uses chained exact-delay OneTimeWorkRequests keyed per habit so every habit has an independent,
 * persistent schedule that supports multiple daily reminder times, respects repeat weekdays,
 * vacation freezes, and instant user time edits.
 */
object HabitReminderWorkManager {
    const val TAG_HABIT_REMINDERS = "shicheng_habit_reminders"
    const val TAG_HABIT_SNOOZES = "shicheng_habit_reminder_snoozes"
    const val KEY_HABIT_ID = "habit_id"
    const val KEY_IS_SNOOZE = "is_snooze"
    const val KEY_SCHEDULED_TRIGGER_MS = "scheduled_trigger_ms"
    const val DEFAULT_REMINDER_HM = "20:00"
    const val MAX_DAILY_REMINDERS = 12

    private data class HabitScheduleSig(
        val nextTriggerMillis: Long,
        val reminderCsv: String?,
        val repeatDaysCsv: String
    )

    private val scheduledSignatures = ConcurrentHashMap<Long, HabitScheduleSig>()
    private val hasCompletedInitialSync = AtomicBoolean(false)

    fun uniqueWorkName(habitId: Long): String = "shicheng_habit_reminder_$habitId"

    fun snoozeWorkName(habitId: Long): String = "shicheng_habit_reminder_snooze_$habitId"

    /**
     * Parses single or comma-separated daily reminder times (e.g. "08:00,14:00,21:00")
     * into a sorted, deduplicated list of [TimeHm].
     */
    fun parseReminderTimes(raw: String?): List<TimeHm> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(',', '，', ';', '；', ' ')
            .mapNotNull { token -> TimeHm.parse(token.trim()) }
            .distinctBy { it.totalMinutes() }
            .sortedBy { it.totalMinutes() }
            .take(MAX_DAILY_REMINDERS)
    }

    /**
     * Encodes a list of daily reminder times into canonical sorted CSV ("08:00,14:00,21:00"),
     * or null when empty.
     */
    fun formatReminderTimesCsv(times: List<TimeHm>): String? {
        val cleaned = times
            .distinctBy { it.totalMinutes() }
            .sortedBy { it.totalMinutes() }
            .take(MAX_DAILY_REMINDERS)
        if (cleaned.isEmpty()) return null
        return cleaned.joinToString(",") { it.toHmString() }
    }

    fun normalizeReminderCsv(raw: String?): String? =
        formatReminderTimesCsv(parseReminderTimes(raw))

    /**
     * Human-readable summary of all daily reminder times (e.g. "08:00 · 14:00 · 21:00").
     */
    fun formatReminderDisplay(raw: String?): String {
        val times = parseReminderTimes(raw)
        return times.joinToString(" · ") { it.toHmString() }
    }

    /**
     * Computes the earliest future reminder epoch millis across all configured daily times
     * for [habit] starting from [nowMillis]. Respects scheduled repeat weekdays and active freezes.
     */
    fun computeNextTriggerMillis(
        habit: HabitEntity,
        freezes: List<HabitFreezeEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        skipToday: Boolean = false
    ): Long? {
        if (habit.isArchived || habit.isTrashed) return null
        val times = parseReminderTimes(habit.reminderTimeHm)
        if (times.isEmpty()) return null
        val today = DateTimeUtil.fromMillis(nowMillis)
        val todayEpoch = today.toEpochDay()
        var scheduledMask = 0
        HabitStatsEngine.scheduledWeekdays(habit).forEach { dow ->
            if (dow in 1..7) scheduledMask = scheduledMask or (1 shl dow)
        }
        if (scheduledMask == 0) return null

        val freezeStarts = LongArray(freezes.size)
        val freezeEnds = LongArray(freezes.size)
        var freezeCount = 0
        freezes.forEach { f ->
            val fStart = com.example.core.DateYmd.parse(f.startDateIso) ?: return@forEach
            val fEnd = f.endDateIso?.let { com.example.core.DateYmd.parse(it) }
            freezeStarts[freezeCount] = fStart.toEpochDay()
            freezeEnds[freezeCount] = fEnd?.toEpochDay() ?: Long.MAX_VALUE
            freezeCount++
        }

        val startOffset = if (skipToday) 1 else 0
        var curEpoch = todayEpoch + startOffset
        var maxFiniteFreezeEnd = todayEpoch
        for (i in 0 until freezeCount) {
            if (freezeStarts[i] <= curEpoch && freezeEnds[i] == Long.MAX_VALUE) {
                return null
            }
            if (freezeEnds[i] != Long.MAX_VALUE && freezeEnds[i] > maxFiniteFreezeEnd) {
                maxFiniteFreezeEnd = freezeEnds[i]
            }
        }
        val maxSearchEpoch = maxOf(todayEpoch + 30L, maxFiniteFreezeEnd + 14L)
        var iterations = 0
        while (curEpoch <= maxSearchEpoch && iterations < 400) {
            iterations++
            var jumpedFreeze = false
            for (i in 0 until freezeCount) {
                if (curEpoch >= freezeStarts[i] && curEpoch <= freezeEnds[i]) {
                    if (freezeEnds[i] == Long.MAX_VALUE) return null
                    curEpoch = freezeEnds[i] + 1L
                    jumpedFreeze = true
                    break
                }
            }
            if (jumpedFreeze) continue
            val dow = (((curEpoch + 3L) % 7L + 7L) % 7L).toInt() + 1
            if ((scheduledMask and (1 shl dow)) != 0) {
                val dOff = (curEpoch - todayEpoch).toInt()
                val d = today.plusDays(dOff)
                for (hm in times) {
                    val triggerMillis = d.toMillisAt(hm.hour, hm.minute)
                    if (triggerMillis > nowMillis) {
                        return triggerMillis
                    }
                }
            }
            curEpoch++
        }
        return null
    }

    /**
     * Human-readable summary describing when the next habit reminder will fire.
     */
    fun formatNextTriggerSummary(
        triggerMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val diffMs = (triggerMillis - nowMillis).coerceAtLeast(0L)
        val totalMinutes = (diffMs / 60_000L).toInt()
        val today = DateTimeUtil.fromMillis(nowMillis)
        val targetDate = DateTimeUtil.fromMillis(triggerMillis)
        val targetHm = DateTimeUtil.timeFromMillis(triggerMillis).toHmString()
        val dayDiff = DateTimeUtil.daysBetween(today, targetDate)

        return when {
            totalMinutes < 1 -> "即将于 1 分钟内提醒"
            totalMinutes < 60 -> "约 $totalMinutes 分钟后提醒（$targetHm）"
            dayDiff == 0 -> {
                val h = totalMinutes / 60
                val m = totalMinutes % 60
                if (m == 0) "约 $h 小时后提醒（$targetHm）" else "约 $h 小时 $m 分钟后提醒（$targetHm）"
            }
            dayDiff == 1 -> "明日 $targetHm 提醒"
            else -> "${dayDiff} 天后 $targetHm 提醒"
        }
    }

    /**
     * Computes the lower-bound timestamp to search after when chaining the next habit reminder slot.
     * Uses the greater of actual wall time and the trigger time that just fired so an early wake-up
     * never re-selects the same slot, while preserving consecutive 1-minute-apart reminder times
     * and keeping real delay calculation accurate to the exact scheduled minute.
     */
    internal fun computeChainedSearchAfterMillis(
        nowMillis: Long,
        firedTriggerMillis: Long
    ): Long = if (firedTriggerMillis > 0L) {
        maxOf(nowMillis, firedTriggerMillis)
    } else {
        nowMillis + 30_000L
    }

    /**
     * Enqueues or cancels the unique WorkManager request for a single habit.
     */
    fun scheduleForHabit(
        context: Context,
        habit: HabitEntity,
        freezes: List<HabitFreezeEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        skipToday: Boolean = false,
        searchAfterMillis: Long = nowMillis,
        skipIfUnchanged: Boolean = false
    ): Long? {
        val wm = WorkManager.getInstance(context)
        val nextTrigger = computeNextTriggerMillis(habit, freezes, searchAfterMillis, skipToday)
        if (nextTrigger == null) {
            if (!skipIfUnchanged || scheduledSignatures.remove(habit.id) != null || !hasCompletedInitialSync.get()) {
                wm.cancelUniqueWork(uniqueWorkName(habit.id))
            }
            return null
        }

        val sig = HabitScheduleSig(
            nextTriggerMillis = nextTrigger,
            reminderCsv = habit.reminderTimeHm,
            repeatDaysCsv = habit.repeatDaysCsv
        )
        if (skipIfUnchanged && scheduledSignatures[habit.id] == sig) {
            return nextTrigger
        }

        val delayMs = (nextTrigger - nowMillis).coerceAtLeast(1_000L)
        val request = OneTimeWorkRequestBuilder<HabitReminderWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(
                workDataOf(
                    KEY_HABIT_ID to habit.id,
                    KEY_IS_SNOOZE to false,
                    KEY_SCHEDULED_TRIGGER_MS to nextTrigger
                )
            )
            .addTag(TAG_HABIT_REMINDERS)
            .addTag("habit_${habit.id}")
            .build()

        wm.enqueueUniqueWork(
            uniqueWorkName(habit.id),
            ExistingWorkPolicy.REPLACE,
            request
        )
        scheduledSignatures[habit.id] = sig
        return nextTrigger
    }

    /**
     * Schedules a one-shot WorkManager snooze notification for [habitId] after [delayMinutes].
     */
    fun scheduleSnooze(
        context: Context,
        habitId: Long,
        delayMinutes: Int = 10
    ) {
        val request = OneTimeWorkRequestBuilder<HabitReminderWorker>()
            .setInitialDelay(delayMinutes.coerceAtLeast(1).toLong(), TimeUnit.MINUTES)
            .setInputData(
                workDataOf(
                    KEY_HABIT_ID to habitId,
                    KEY_IS_SNOOZE to true
                )
            )
            .addTag(TAG_HABIT_REMINDERS)
            .addTag(TAG_HABIT_SNOOZES)
            .addTag("habit_$habitId")
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            snoozeWorkName(habitId),
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    /**
     * Cancels all pending WorkManager snooze jobs across habits (both tagged jobs and any legacy unique names).
     */
    fun cancelAllSnoozes(context: Context, habitIds: Collection<Long> = emptyList()) {
        val wm = WorkManager.getInstance(context)
        wm.cancelAllWorkByTag(TAG_HABIT_SNOOZES)
        habitIds.forEach { id ->
            if (id > 0L) {
                wm.cancelUniqueWork(snoozeWorkName(id))
            }
        }
    }

    /**
     * Cancels only pending snooze work and optionally dismisses the active status-bar notification
     * for [habitId], preserving the scheduled daily reminder work for future days.
     */
    fun cancelSnoozeAndNotification(
        context: Context,
        habitId: Long,
        cancelNotification: Boolean = true
    ) {
        WorkManager.getInstance(context).cancelUniqueWork(snoozeWorkName(habitId))
        if (cancelNotification) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(ReminderScheduler.stableNotificationId("habit", habitId))
        }
    }

    /**
     * Cancels both daily and snoozed WorkManager tasks and dismisses any active notification for [habitId].
     */
    fun cancelForHabit(context: Context, habitId: Long) {
        scheduledSignatures.remove(habitId)
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork(uniqueWorkName(habitId))
        wm.cancelUniqueWork(snoozeWorkName(habitId))
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancel(ReminderScheduler.stableNotificationId("habit", habitId))
    }

    fun cancelAll(context: Context) {
        scheduledSignatures.clear()
        WorkManager.getInstance(context).cancelAllWorkByTag(TAG_HABIT_REMINDERS)
    }

    /**
     * Immediately synchronizes WorkManager scheduling for one habit from Room.
     */
    suspend fun syncHabit(context: Context, db: ShichengDatabase, habitId: Long): Long? {
        val habit = db.habitDao().getHabitById(habitId)
        if (habit == null || habit.isArchived || habit.isTrashed || parseReminderTimes(habit.reminderTimeHm).isEmpty()) {
            cancelForHabit(context, habitId)
            return null
        }
        val todayIso = DateTimeUtil.today().toIsoString()
        val todayLog = db.habitDao().getLogForDate(habitId, todayIso)
        val skipToday = HabitStatsEngine.isLogCompleted(habit, todayLog) || todayLog?.isSkipped == true
        val freezes = db.habitDao().getFreezesForHabitOnce(habitId)
        return scheduleForHabit(context, habit, freezes, skipToday = skipToday)
    }

    /**
     * Synchronizes WorkManager schedules for all habits in Room (used on app start, boot, restore, self-check).
     * Diffs against in-memory signatures after the first sync to avoid redundant WorkManager IPC calls.
     */
    suspend fun syncAll(context: Context, db: ShichengDatabase, force: Boolean = false): Int {
        if (force) {
            scheduledSignatures.clear()
        }
        val forceReschedule = force || !hasCompletedInitialSync.get()
        val todayIso = DateTimeUtil.today().toIsoString()
        val habits = db.habitDao().getAllHabitsOnce()
        val todayLogsByHabit = db.habitDao().getLogsForDateOnce(todayIso).associateBy { it.habitId }
        val freezesByHabit = db.habitDao().getAllFreezesOnce().groupBy { it.habitId }
        val presentIds = HashSet<Long>(habits.size)
        var scheduledCount = 0
        habits.forEach { h ->
            presentIds.add(h.id)
            if (!h.isArchived && !h.isTrashed && parseReminderTimes(h.reminderTimeHm).isNotEmpty()) {
                val todayLog = todayLogsByHabit[h.id]
                val skipToday = HabitStatsEngine.isLogCompleted(h, todayLog) || todayLog?.isSkipped == true
                val next = scheduleForHabit(
                    context = context,
                    habit = h,
                    freezes = freezesByHabit[h.id].orEmpty(),
                    skipToday = skipToday,
                    skipIfUnchanged = !forceReschedule
                )
                if (next != null) scheduledCount++
            } else if (forceReschedule || scheduledSignatures.containsKey(h.id)) {
                cancelForHabit(context, h.id)
            }
        }
        val orphanIds = scheduledSignatures.keys.filter { it !in presentIds }
        orphanIds.forEach { cancelForHabit(context, it) }
        hasCompletedInitialSync.set(true)
        return scheduledCount
    }
}

/**
 * WorkManager CoroutineWorker that fires a local habit check-in notification at each configured time
 * (vibrating reliably even in Silent mode, without duplicating into the in-app Notification Center)
 * and automatically chains the next upcoming reminder slot (later today or next scheduled day).
 */
class HabitReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val habitId = inputData.getLong(HabitReminderWorkManager.KEY_HABIT_ID, -1L)
        if (habitId <= 0L) return Result.success()
        val isSnooze = inputData.getBoolean(HabitReminderWorkManager.KEY_IS_SNOOZE, false)

        val app = applicationContext as? ShichengApp ?: return Result.success()
        val db = app.container.db
        val habit = db.habitDao().getHabitById(habitId)
        val reminderTimes = HabitReminderWorkManager.parseReminderTimes(habit?.reminderTimeHm)
        if (habit == null || habit.isArchived || habit.isTrashed || reminderTimes.isEmpty()) {
            HabitReminderWorkManager.cancelForHabit(applicationContext, habitId)
            return Result.success()
        }

        val firedTriggerMs = inputData.getLong(HabitReminderWorkManager.KEY_SCHEDULED_TRIGGER_MS, 0L)
        val nowBeforeCheckMs = System.currentTimeMillis()
        val effectiveMomentMs = if (!isSnooze && firedTriggerMs > 0L) {
            maxOf(nowBeforeCheckMs, firedTriggerMs)
        } else {
            nowBeforeCheckMs
        }
        val effectiveToday = DateTimeUtil.fromMillis(effectiveMomentMs)
        val logs = db.habitDao().getLogsForHabitOnce(habitId)
        val freezes = db.habitDao().getFreezesForHabitOnce(habitId)
        val stats = HabitStatsEngine.computeStats(habit, logs, freezes, effectiveToday)

        val shouldNotifyToday = HabitStatsEngine.isScheduledDay(habit, effectiveToday) &&
            !stats.isTodayFrozen &&
            !stats.isTodaySkipped &&
            !stats.isTodayChecked

        if (shouldNotifyToday) {
            NotificationChannels.ensureAll(applicationContext)
            val nowHm = DateTimeUtil.timeFromMillis(effectiveMomentMs).toHmString()
            val title = "${habit.icon} ${habit.name} · 习惯打卡提醒"
            val body = when {
                habit.isNumeric -> "今日进度 ${stats.todayValue}/${habit.targetValue}${habit.unit}，点击继续完成打卡"
                stats.currentStreak > 0 -> "已连续坚持 ${stats.currentStreak} 天，别忘了今天的打卡"
                else -> "到了设定的打卡时刻（$nowHm），点击前往完成今日打卡"
            }

            if (app.container.reminderScheduler.hasNotificationPermission()) {
                val pref = app.container.prefs.getSnapshot()
                postHabitNotification(
                    context = applicationContext,
                    habit = habit,
                    title = title,
                    body = body,
                    hideOnLockScreen = pref.lockScreenHideContent
                )
                if (pref.silentModeForceVibrate && pref.habitHapticsEnabled) {
                    HabitHaptics.triggerHabitReminder(applicationContext)
                }
            }
        }

        // Chain the next upcoming reminder slot (supports multiple daily times today,
        // or jumps to tomorrow if already checked in today or no more slots remain today)
        if (!isSnooze) {
            val nowMs = System.currentTimeMillis()
            val searchAfterMs = HabitReminderWorkManager.computeChainedSearchAfterMillis(
                nowMillis = nowMs,
                firedTriggerMillis = firedTriggerMs
            )
            val searchDay = DateTimeUtil.fromMillis(searchAfterMs)
            val shouldSkipSearchDay = searchDay == effectiveToday && (stats.isTodayChecked || stats.isTodaySkipped)
            HabitReminderWorkManager.scheduleForHabit(
                context = applicationContext,
                habit = habit,
                freezes = freezes,
                nowMillis = nowMs,
                skipToday = shouldSkipSearchDay,
                searchAfterMillis = searchAfterMs
            )
        }

        return Result.success()
    }

    private fun postHabitNotification(
        context: Context,
        habit: HabitEntity,
        title: String,
        body: String,
        hideOnLockScreen: Boolean
    ) {
        val notifId = ReminderScheduler.stableNotificationId("habit", habit.id)
        val contentIntent = PendingIntent.getActivity(
            context,
            notifId,
            DeepLinkRouter.createLaunchIntent(context, DeepLinkRouter.ROUTE_HABIT_DETAIL, habit.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val checkInIntent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = ReminderAlarmReceiver.ACTION_HABIT_CHECKIN
            putExtra(ReminderAlarmReceiver.EXTRA_SOURCE_TYPE, "habit")
            putExtra(ReminderAlarmReceiver.EXTRA_SOURCE_ID, habit.id)
        }
        val checkInPi = PendingIntent.getBroadcast(
            context,
            ReminderScheduler.stableActionRequestCode("habit", habit.id, 1),
            checkInIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = ReminderAlarmReceiver.ACTION_HABIT_SNOOZE
            putExtra(ReminderAlarmReceiver.EXTRA_SOURCE_TYPE, "habit")
            putExtra(ReminderAlarmReceiver.EXTRA_SOURCE_ID, habit.id)
        }
        val snoozePi = PendingIntent.getBroadcast(
            context,
            ReminderScheduler.stableActionRequestCode("habit", habit.id, 2),
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, NotificationChannels.HABIT)
            .setSmallIcon(R.drawable.ic_notif_habit)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(
                if (hideOnLockScreen) NotificationCompat.VISIBILITY_PRIVATE
                else NotificationCompat.VISIBILITY_PUBLIC
            )
            .addAction(0, "立即打卡", checkInPi)
            .addAction(0, "10 分钟后再提醒", snoozePi)

        if (hideOnLockScreen) {
            builder.setPublicVersion(
                NotificationCompat.Builder(context, NotificationChannels.HABIT)
                    .setSmallIcon(R.drawable.ic_notif_habit)
                    .setContentTitle("拾程")
                    .setContentText("你有一条习惯打卡提醒，解锁后查看详情")
                    .build()
            )
        }

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.notify(notifId, builder.build())
    }
}
