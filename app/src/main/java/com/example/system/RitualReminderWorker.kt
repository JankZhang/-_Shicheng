package com.example.system

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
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
import com.example.core.DeepLinkRouter
import com.example.core.MotivationAdvancedEngine
import com.example.core.MotivationEngine
import com.example.core.TimeHm
import com.example.data.local.AppPreferences
import com.example.data.local.ShichengDatabase
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Schedules daily Morning Start, Evening Wind-Down / Streak-Rescue,
 * and Sunday Weekly Review Letter notifications via WorkManager.
 * Tapping each notification deep-links directly into the matching ritual sheet/screen.
 */
object RitualReminderScheduler {
    const val KEY_KIND = "ritual_kind"
    const val KIND_MORNING = "morning"
    const val KIND_EVENING = "evening"
    const val KIND_WEEKLY = "weekly"

    private const val WORK_MORNING = "shicheng_ritual_morning"
    private const val WORK_EVENING = "shicheng_ritual_evening"
    private const val WORK_WEEKLY = "shicheng_ritual_weekly"

    private const val NOTIF_ID_MORNING = 92_101
    private const val NOTIF_ID_EVENING = 92_102
    private const val NOTIF_ID_WEEKLY = 92_103
    internal const val NOTIF_ID_CAPSULE = 92_104

    private data class RitualScheduleSig(
        val enabled: Boolean,
        val timeHm: String
    )

    private val scheduledSignatures = ConcurrentHashMap<String, RitualScheduleSig>()
    private val syncedKinds = ConcurrentHashMap.newKeySet<String>()

    fun syncAll(context: Context, prefs: AppPreferences) {
        syncKind(context, prefs, KIND_MORNING, forceNextCycle = false)
        syncKind(context, prefs, KIND_EVENING, forceNextCycle = false)
        syncKind(context, prefs, KIND_WEEKLY, forceNextCycle = false)
    }

    fun syncKind(
        context: Context,
        prefs: AppPreferences,
        kind: String,
        forceNextCycle: Boolean = false
    ) {
        val wm = WorkManager.getInstance(context.applicationContext)
        val now = System.currentTimeMillis()
        val isInitialForKind = !syncedKinds.contains(kind)
        when (kind) {
            KIND_MORNING -> {
                val timeHm = prefs.morningReminderTimeHm
                val sig = RitualScheduleSig(prefs.morningReminderEnabled, timeHm)
                if (!forceNextCycle && !isInitialForKind && scheduledSignatures[kind] == sig) return
                if (prefs.morningReminderEnabled) {
                    val hm = TimeHm.parse(timeHm) ?: TimeHm(8, 30)
                    val delayMs = computeNextDailyDelayMs(hm, now, forceNextCycle)
                    enqueue(wm, WORK_MORNING, KIND_MORNING, delayMs)
                } else {
                    wm.cancelUniqueWork(WORK_MORNING)
                }
                scheduledSignatures[kind] = sig
                syncedKinds.add(kind)
            }
            KIND_EVENING -> {
                val enabled = prefs.eveningReminderEnabled || prefs.streakRescueReminderEnabled
                val timeHm = prefs.eveningWindDownTimeHm
                val sig = RitualScheduleSig(enabled, timeHm)
                if (!forceNextCycle && !isInitialForKind && scheduledSignatures[kind] == sig) return
                if (enabled) {
                    val hm = TimeHm.parse(timeHm) ?: TimeHm(21, 30)
                    val delayMs = computeNextDailyDelayMs(hm, now, forceNextCycle)
                    enqueue(wm, WORK_EVENING, KIND_EVENING, delayMs)
                } else {
                    wm.cancelUniqueWork(WORK_EVENING)
                }
                scheduledSignatures[kind] = sig
                syncedKinds.add(kind)
            }
            KIND_WEEKLY -> {
                val timeHm = prefs.weeklyReviewReminderTimeHm
                val sig = RitualScheduleSig(prefs.weeklyReviewReminderEnabled, timeHm)
                if (!forceNextCycle && !isInitialForKind && scheduledSignatures[kind] == sig) return
                if (prefs.weeklyReviewReminderEnabled) {
                    val hm = TimeHm.parse(timeHm) ?: TimeHm(20, 30)
                    val delayMs = computeNextSundayDelayMs(hm, now, forceNextCycle)
                    enqueue(wm, WORK_WEEKLY, KIND_WEEKLY, delayMs)
                } else {
                    wm.cancelUniqueWork(WORK_WEEKLY)
                }
                scheduledSignatures[kind] = sig
                syncedKinds.add(kind)
            }
        }
    }

    private fun enqueue(wm: WorkManager, uniqueName: String, kind: String, delayMs: Long) {
        val req = OneTimeWorkRequestBuilder<RitualReminderWorker>()
            .setInitialDelay(delayMs.coerceAtLeast(15_000L), TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(KEY_KIND to kind))
            .build()
        wm.enqueueUniqueWork(uniqueName, ExistingWorkPolicy.REPLACE, req)
    }

    private fun computeNextDailyDelayMs(
        hm: TimeHm,
        nowMillis: Long,
        forceNextCycle: Boolean = false
    ): Long {
        val today = DateTimeUtil.fromMillis(nowMillis)
        val todayTarget = today.toMillisAt(hm.hour, hm.minute)
        val target = if (!forceNextCycle && todayTarget > nowMillis + 30_000L) {
            todayTarget
        } else {
            today.plusDays(1).toMillisAt(hm.hour, hm.minute)
        }
        return (target - nowMillis).coerceAtLeast(30_000L)
    }

    private fun computeNextSundayDelayMs(
        hm: TimeHm,
        nowMillis: Long,
        forceNextCycle: Boolean = false
    ): Long {
        val today = DateTimeUtil.fromMillis(nowMillis)
        val startOffset = if (forceNextCycle && today.dayOfWeekIso() == 7) 1 else 0
        for (offset in startOffset..7) {
            val candidate = today.plusDays(offset)
            if (candidate.dayOfWeekIso() == 7) {
                val ms = candidate.toMillisAt(hm.hour, hm.minute)
                if (ms > nowMillis + 30_000L) {
                    return (ms - nowMillis).coerceAtLeast(30_000L)
                }
            }
        }
        return TimeUnit.DAYS.toMillis(7)
    }

    internal fun notificationIdFor(kind: String): Int = when (kind) {
        KIND_MORNING -> NOTIF_ID_MORNING
        KIND_EVENING -> NOTIF_ID_EVENING
        else -> NOTIF_ID_WEEKLY
    }
}

class RitualReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val kind = inputData.getString(RitualReminderScheduler.KEY_KIND) ?: return Result.success()
        val app = applicationContext as? ShichengApp
        val prefsRepo = app?.container?.prefs ?: com.example.data.local.PreferencesRepository(applicationContext)
        val db = app?.container?.db ?: ShichengDatabase.getInstance(applicationContext)
        val prefs = prefsRepo.getSnapshot()

        val today = DateTimeUtil.today()
        val todayIso = today.toIsoString()

        when (kind) {
            RitualReminderScheduler.KIND_MORNING -> {
                if (prefs.morningReminderEnabled && prefs.morningEnergyDateIso != todayIso) {
                    postNotification(
                        notifId = RitualReminderScheduler.notificationIdFor(kind),
                        title = "🌅 早上好，30 秒定调今天",
                        body = "看看今日日程负载，选出最关键的 1~3 件主线任务，轻装出发！",
                        route = DeepLinkRouter.ROUTE_MORNING_START,
                        hideContent = prefs.lockScreenHideContent
                    )
                }
            }

            RitualReminderScheduler.KIND_EVENING -> {
                var rescuePosted = false
                if (prefs.streakRescueReminderEnabled) {
                    val tasks = db.taskDao().getAllTasksOnce()
                    val completedRecords = db.taskDao().getAllCompletedTaskRecordsOnce()
                    val sessions = db.utilityDao().getFocusSessionsOnce()
                    val habits = db.habitDao().getAllHabitsOnce()
                    val habitLogs = db.habitDao().getAllLogsOnce()
                    val streak = MotivationEngine.computeDisciplineStreak(
                        tasks = tasks,
                        focusSessions = sessions,
                        habitLogs = habitLogs,
                        shieldDatesCsv = prefs.streakShieldDatesCsv,
                        today = today,
                        habits = habits,
                        completedRecords = completedRecords
                    )
                    if (!streak.todayLit && streak.currentStreakDays > 0) {
                        postNotification(
                            notifId = RitualReminderScheduler.notificationIdFor(kind),
                            title = "🔥 连胜急救：${streak.currentStreakDays} 天自律火苗待点亮！",
                            body = "今天再完成 1 件小事、15 分钟专注或 1 次习惯打卡，就能稳稳守住连胜！",
                            route = DeepLinkRouter.ROUTE_EVENING_WINDDOWN,
                            hideContent = prefs.lockScreenHideContent
                        )
                        rescuePosted = true
                    }
                }
                if (!rescuePosted && prefs.eveningReminderEnabled) {
                    postNotification(
                        notifId = RitualReminderScheduler.notificationIdFor(kind),
                        title = "🌙 今日 30 秒收尾仪式",
                        body = "回顾今天点亮的战果，一键把剩余任务顺延到明天，安心休息吧。",
                        route = DeepLinkRouter.ROUTE_EVENING_WINDDOWN,
                        hideContent = prefs.lockScreenHideContent
                    )
                }
            }

            RitualReminderScheduler.KIND_WEEKLY -> {
                if (prefs.weeklyReviewReminderEnabled) {
                    val tasks = db.taskDao().getAllTasksOnce()
                    val completedRecords = db.taskDao().getAllCompletedTaskRecordsOnce()
                    val sessions = db.utilityDao().getFocusSessionsOnce()
                    val habits = db.habitDao().getAllHabitsOnce()
                    val habitLogs = db.habitDao().getAllLogsOnce()
                    val letter = MotivationAdvancedEngine.computeWeeklyReviewLetter(
                        tasks = tasks,
                        focusSessions = sessions,
                        habitLogs = habitLogs,
                        shieldDatesCsv = prefs.streakShieldDatesCsv,
                        abortReasonsJson = prefs.focusAbortReasonsJson,
                        weekStartDay = prefs.weekStartDay,
                        today = today,
                        habits = habits,
                        completedRecords = completedRecords
                    )
                    postNotification(
                        notifId = RitualReminderScheduler.notificationIdFor(kind),
                        title = "✉️ 你的本周复盘信已送达",
                        body = "本周点亮 ${letter.activeDisciplineDays}/7 自律日 · 完成 ${letter.thisWeekTasksDone} 项任务 · 专注 ${letter.thisWeekFocusMinutes} 分钟，点击查收。",
                        route = DeepLinkRouter.ROUTE_WEEKLY_REVIEW,
                        hideContent = prefs.lockScreenHideContent
                    )
                }
            }
        }

        // Check if any sealed Time Capsule letter has unlocked and awaits opening
        if (kind == RitualReminderScheduler.KIND_MORNING || kind == RitualReminderScheduler.KIND_EVENING) {
            val capsules = com.example.core.MomentumProEngine.parseTimeCapsules(prefs.timeCapsulesJson)
            val ready = capsules.firstOrNull { it.unlockDateIso <= todayIso && it.openedAt == null }
            if (ready != null) {
                postNotification(
                    notifId = RitualReminderScheduler.NOTIF_ID_CAPSULE,
                    title = "✉️ 你有一封来自过去的时光胶囊已可拆封",
                    body = "「${ready.title}」（写于 ${ready.createdDateIso}）已到拆封日期，来看看这段时间的蜕变吧。",
                    route = DeepLinkRouter.ROUTE_STATS,
                    hideContent = prefs.lockScreenHideContent
                )
            }
        }

        // Re-schedule ONLY this ritual kind's next occurrence so simultaneous rituals never cancel each other
        RitualReminderScheduler.syncKind(applicationContext, prefs, kind, forceNextCycle = true)
        return Result.success()
    }

    private fun postNotification(
        notifId: Int,
        title: String,
        body: String,
        route: String,
        hideContent: Boolean
    ) {
        NotificationChannels.ensureAll(applicationContext)
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !nm.areNotificationsEnabled()) return

        val launchIntent = DeepLinkRouter.createLaunchIntent(applicationContext, route)
        val pi = PendingIntent.getActivity(
            applicationContext,
            notifId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(applicationContext, NotificationChannels.DAILY_DIGEST)
            .setSmallIcon(R.drawable.ic_notif_digest)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(
                if (hideContent) NotificationCompat.VISIBILITY_PRIVATE
                else NotificationCompat.VISIBILITY_PUBLIC
            )
        if (hideContent) {
            builder.setPublicVersion(
                NotificationCompat.Builder(applicationContext, NotificationChannels.DAILY_DIGEST)
                    .setSmallIcon(R.drawable.ic_notif_digest)
                    .setContentTitle("拾程")
                    .setContentText("你有一条新提醒，解锁后查看详情")
                    .build()
            )
        }

        runCatching { nm.notify(notifId, builder.build()) }
    }
}
