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
    const val KEY_SCHEDULED_TRIGGER_MS = "ritual_scheduled_trigger_ms"
    const val KIND_MORNING = "morning"
    const val KIND_EVENING = "evening"
    const val KIND_WEEKLY = "weekly"
    const val KIND_CAPSULE = "capsule"

    private const val WORK_MORNING = "shicheng_ritual_morning"
    private const val WORK_EVENING = "shicheng_ritual_evening"
    private const val WORK_WEEKLY = "shicheng_ritual_weekly"
    private const val WORK_CAPSULE = "shicheng_ritual_capsule"

    private const val NOTIF_ID_MORNING = 92_101
    private const val NOTIF_ID_EVENING = 92_102
    private const val NOTIF_ID_WEEKLY = 92_103
    internal const val NOTIF_ID_CAPSULE = 92_104

    private data class RitualScheduleSig(
        val enabled: Boolean,
        val timeHm: String,
        val targetTriggerMillis: Long
    )

    private val scheduledSignatures = ConcurrentHashMap<String, RitualScheduleSig>()
    private val syncedKinds = ConcurrentHashMap.newKeySet<String>()

    fun cancelAll(context: Context) {
        scheduledSignatures.clear()
        syncedKinds.clear()
        val wm = WorkManager.getInstance(context.applicationContext)
        wm.cancelUniqueWork(WORK_MORNING)
        wm.cancelUniqueWork(WORK_EVENING)
        wm.cancelUniqueWork(WORK_WEEKLY)
        wm.cancelUniqueWork(WORK_CAPSULE)
    }

    fun syncAll(context: Context, prefs: AppPreferences, force: Boolean = false) {
        syncKind(context, prefs, KIND_MORNING, forceNextCycle = false, force = force)
        syncKind(context, prefs, KIND_EVENING, forceNextCycle = false, force = force)
        syncKind(context, prefs, KIND_WEEKLY, forceNextCycle = false, force = force)
        syncKind(context, prefs, KIND_CAPSULE, forceNextCycle = false, force = force)
    }

    fun syncKind(
        context: Context,
        prefs: AppPreferences,
        kind: String,
        forceNextCycle: Boolean = false,
        force: Boolean = false,
        firedTriggerMillis: Long = 0L
    ) {
        val wm = WorkManager.getInstance(context.applicationContext)
        val now = System.currentTimeMillis()
        val isInitialForKind = force || !syncedKinds.contains(kind)
        when (kind) {
            KIND_MORNING -> {
                val timeHm = prefs.morningReminderTimeHm
                val hm = TimeHm.parse(timeHm) ?: TimeHm(8, 30)
                val targetTrigger = if (prefs.morningReminderEnabled) {
                    computeNextDailyTargetMillis(hm, now, forceNextCycle, firedTriggerMillis)
                } else 0L
                val sig = RitualScheduleSig(prefs.morningReminderEnabled, timeHm, targetTrigger)
                val prev = scheduledSignatures[kind]
                if (!forceNextCycle && !isInitialForKind && prev == sig && (targetTrigger == 0L || targetTrigger > now + 5_000L)) return
                if (prefs.morningReminderEnabled) {
                    val delayMs = (targetTrigger - now).coerceAtLeast(30_000L)
                    enqueue(wm, WORK_MORNING, KIND_MORNING, delayMs, targetTrigger)
                } else {
                    wm.cancelUniqueWork(WORK_MORNING)
                }
                scheduledSignatures[kind] = sig
                syncedKinds.add(kind)
            }
            KIND_EVENING -> {
                val enabled = prefs.eveningReminderEnabled || prefs.streakRescueReminderEnabled
                val timeHm = prefs.eveningWindDownTimeHm
                val hm = TimeHm.parse(timeHm) ?: TimeHm(21, 30)
                val targetTrigger = if (enabled) {
                    computeNextDailyTargetMillis(hm, now, forceNextCycle, firedTriggerMillis)
                } else 0L
                val sig = RitualScheduleSig(enabled, timeHm, targetTrigger)
                val prev = scheduledSignatures[kind]
                if (!forceNextCycle && !isInitialForKind && prev == sig && (targetTrigger == 0L || targetTrigger > now + 5_000L)) return
                if (enabled) {
                    val delayMs = (targetTrigger - now).coerceAtLeast(30_000L)
                    enqueue(wm, WORK_EVENING, KIND_EVENING, delayMs, targetTrigger)
                } else {
                    wm.cancelUniqueWork(WORK_EVENING)
                }
                scheduledSignatures[kind] = sig
                syncedKinds.add(kind)
            }
            KIND_WEEKLY -> {
                val timeHm = prefs.weeklyReviewReminderTimeHm
                val hm = TimeHm.parse(timeHm) ?: TimeHm(20, 30)
                val targetTrigger = if (prefs.weeklyReviewReminderEnabled) {
                    computeNextSundayTargetMillis(hm, now, forceNextCycle, firedTriggerMillis)
                } else 0L
                val sig = RitualScheduleSig(prefs.weeklyReviewReminderEnabled, timeHm, targetTrigger)
                val prev = scheduledSignatures[kind]
                if (!forceNextCycle && !isInitialForKind && prev == sig && (targetTrigger == 0L || targetTrigger > now + 5_000L)) return
                if (prefs.weeklyReviewReminderEnabled) {
                    val delayMs = (targetTrigger - now).coerceAtLeast(30_000L)
                    enqueue(wm, WORK_WEEKLY, KIND_WEEKLY, delayMs, targetTrigger)
                } else {
                    wm.cancelUniqueWork(WORK_WEEKLY)
                }
                scheduledSignatures[kind] = sig
                syncedKinds.add(kind)
            }
            KIND_CAPSULE -> {
                val appCtx = context.applicationContext
                val capsules = com.example.core.MomentumProEngine.parseTimeCapsules(prefs.timeCapsulesJson)
                val ritualSp = appCtx.getSharedPreferences(RitualReminderWorker.PREFS_RITUAL_STATE, Context.MODE_PRIVATE)
                val notifiedIds = ritualSp.getStringSet(RitualReminderWorker.KEY_NOTIFIED_CAPSULE_IDS, emptySet()).orEmpty()
                val nextCapsuleDate = capsules
                    .asSequence()
                    .filter { it.openedAt == null && it.id !in notifiedIds }
                    .mapNotNull { com.example.core.DateYmd.parse(it.unlockDateIso) }
                    .minOrNull()
                val searchAfter = if (firedTriggerMillis > 0L) maxOf(now, firedTriggerMillis) else now
                val anchorDay = DateTimeUtil.fromMillis(searchAfter)
                val targetTrigger = if (nextCapsuleDate != null) {
                    val nineAmTarget = nextCapsuleDate.toMillisAt(9, 0)
                    when {
                        nineAmTarget > searchAfter + 30_000L -> nineAmTarget
                        firedTriggerMillis > 0L || forceNextCycle -> anchorDay.plusDays(1).toMillisAt(9, 0)
                        else -> now + 30_000L
                    }
                } else {
                    0L
                }
                val enabled = nextCapsuleDate != null
                val sigKey = nextCapsuleDate?.toIsoString().orEmpty()
                val sig = RitualScheduleSig(enabled, sigKey, targetTrigger)
                val prev = scheduledSignatures[kind]
                if (!forceNextCycle && !isInitialForKind && prev == sig && (targetTrigger == 0L || targetTrigger > now + 5_000L)) return
                if (enabled) {
                    val delayMs = (targetTrigger - now).coerceAtLeast(15_000L)
                    enqueue(wm, WORK_CAPSULE, KIND_CAPSULE, delayMs, targetTrigger)
                } else {
                    wm.cancelUniqueWork(WORK_CAPSULE)
                }
                scheduledSignatures[kind] = sig
                syncedKinds.add(kind)
            }
        }
    }

    private fun enqueue(wm: WorkManager, uniqueName: String, kind: String, delayMs: Long, targetTriggerMillis: Long) {
        val req = OneTimeWorkRequestBuilder<RitualReminderWorker>()
            .setInitialDelay(delayMs.coerceAtLeast(15_000L), TimeUnit.MILLISECONDS)
            .setInputData(
                workDataOf(
                    KEY_KIND to kind,
                    KEY_SCHEDULED_TRIGGER_MS to targetTriggerMillis
                )
            )
            .build()
        wm.enqueueUniqueWork(uniqueName, ExistingWorkPolicy.REPLACE, req)
    }

    private fun computeNextDailyTargetMillis(
        hm: TimeHm,
        nowMillis: Long,
        forceNextCycle: Boolean = false,
        firedTriggerMillis: Long = 0L
    ): Long {
        val searchAfter = if (firedTriggerMillis > 0L) maxOf(nowMillis, firedTriggerMillis) else nowMillis
        val anchorDay = DateTimeUtil.fromMillis(searchAfter)
        val anchorTarget = anchorDay.toMillisAt(hm.hour, hm.minute)
        if (firedTriggerMillis > 0L) {
            for (offset in 0..2) {
                val ms = anchorDay.plusDays(offset).toMillisAt(hm.hour, hm.minute)
                if (ms > searchAfter + 30_000L) {
                    return ms
                }
            }
            return anchorDay.plusDays(1).toMillisAt(hm.hour, hm.minute)
        }
        return if (!forceNextCycle && anchorTarget > nowMillis + 30_000L) {
            anchorTarget
        } else {
            anchorDay.plusDays(1).toMillisAt(hm.hour, hm.minute)
        }
    }

    private fun computeNextSundayTargetMillis(
        hm: TimeHm,
        nowMillis: Long,
        forceNextCycle: Boolean = false,
        firedTriggerMillis: Long = 0L
    ): Long {
        val searchAfter = if (firedTriggerMillis > 0L) maxOf(nowMillis, firedTriggerMillis) else nowMillis
        val anchorDay = DateTimeUtil.fromMillis(searchAfter)
        if (firedTriggerMillis > 0L) {
            for (offset in 0..14) {
                val candidate = anchorDay.plusDays(offset)
                if (candidate.dayOfWeekIso() == 7) {
                    val ms = candidate.toMillisAt(hm.hour, hm.minute)
                    if (ms > searchAfter + 30_000L) {
                        return ms
                    }
                }
            }
            return anchorDay.plusDays(7).toMillisAt(hm.hour, hm.minute)
        }
        val startOffset = if (forceNextCycle && anchorDay.dayOfWeekIso() == 7) 1 else 0
        for (offset in startOffset..14) {
            val candidate = anchorDay.plusDays(offset)
            if (candidate.dayOfWeekIso() == 7) {
                val ms = candidate.toMillisAt(hm.hour, hm.minute)
                if (ms > nowMillis + 30_000L) {
                    return ms
                }
            }
        }
        return anchorDay.plusDays(7).toMillisAt(hm.hour, hm.minute)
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

        val nowMs = System.currentTimeMillis()
        val firedTriggerMs = inputData.getLong(RitualReminderScheduler.KEY_SCHEDULED_TRIGGER_MS, 0L)
        val effectiveNowMs = if (firedTriggerMs > nowMs && firedTriggerMs - nowMs <= 15L * 60_000L) {
            firedTriggerMs
        } else {
            nowMs
        }
        val today = DateTimeUtil.fromMillis(effectiveNowMs)
        val todayIso = today.toIsoString()

        when (kind) {
            RitualReminderScheduler.KIND_MORNING -> {
                if (
                    prefs.morningReminderEnabled &&
                    prefs.morningEnergyDateIso != todayIso &&
                    prefs.morningStartDismissedDateIso != todayIso
                ) {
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
                val alreadyReflectedToday = MotivationEngine.parseEveningReflection(
                    prefs.eveningReflectionsJson,
                    todayIso
                ) != null
                if (!rescuePosted && prefs.eveningReminderEnabled && !alreadyReflectedToday) {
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

            RitualReminderScheduler.KIND_CAPSULE -> {
                // Handled below via unified unlocked capsule check
            }
        }

        // Check if any sealed Time Capsule letter has unlocked and awaits opening (notify once per capsule, independent of morning/evening toggles)
        val shouldCheckCapsules = kind == RitualReminderScheduler.KIND_CAPSULE ||
            kind == RitualReminderScheduler.KIND_MORNING ||
            kind == RitualReminderScheduler.KIND_EVENING
        if (shouldCheckCapsules) {
            val capsules = com.example.core.MomentumProEngine.parseTimeCapsules(prefs.timeCapsulesJson)
            val ritualSp = applicationContext.getSharedPreferences(PREFS_RITUAL_STATE, Context.MODE_PRIVATE)
            val storedNotified = ritualSp.getStringSet(KEY_NOTIFIED_CAPSULE_IDS, emptySet()).orEmpty()
            val validIds = capsules.mapTo(HashSet(capsules.size)) { it.id }
            val notifiedIds = storedNotified.filterTo(HashSet()) { it in validIds }
            var dirty = notifiedIds.size != storedNotified.size
            val readyList = capsules.filter {
                it.unlockDateIso <= todayIso && it.openedAt == null && it.id !in notifiedIds
            }
            if (readyList.isNotEmpty()) {
                val (capsuleTitle, capsuleBody) = if (readyList.size == 1) {
                    val ready = readyList.first()
                    "✉️ 你有一封来自过去的时光胶囊已可拆封" to
                        "「${ready.title}」（写于 ${ready.createdDateIso}）已到拆封日期，来看看这段时间的蜕变吧。"
                } else {
                    "✉️ 你有 ${readyList.size} 封时光胶囊已可拆封" to
                        "包含「${readyList.first().title}」等 ${readyList.size} 封来自过去的信已到拆封日期，点击查收并开启吧。"
                }
                val posted = postNotification(
                    notifId = RitualReminderScheduler.NOTIF_ID_CAPSULE,
                    title = capsuleTitle,
                    body = capsuleBody,
                    route = DeepLinkRouter.ROUTE_TIME_CAPSULES,
                    hideContent = prefs.lockScreenHideContent
                )
                if (posted) {
                    readyList.forEach { notifiedIds.add(it.id) }
                    dirty = true
                }
            }
            if (dirty) {
                ritualSp.edit().putStringSet(KEY_NOTIFIED_CAPSULE_IDS, HashSet(notifiedIds)).apply()
                if (kind != RitualReminderScheduler.KIND_CAPSULE) {
                    RitualReminderScheduler.syncKind(
                        context = applicationContext,
                        prefs = prefs,
                        kind = RitualReminderScheduler.KIND_CAPSULE,
                        force = true
                    )
                }
            }
        }

        // Re-schedule ONLY this ritual kind's next occurrence so simultaneous rituals never cancel each other
        RitualReminderScheduler.syncKind(
            context = applicationContext,
            prefs = prefs,
            kind = kind,
            forceNextCycle = firedTriggerMs <= 0L,
            force = true,
            firedTriggerMillis = firedTriggerMs
        )
        return Result.success()
    }

    private fun postNotification(
        notifId: Int,
        title: String,
        body: String,
        route: String,
        hideContent: Boolean
    ): Boolean {
        NotificationChannels.ensureAll(applicationContext)
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !nm.areNotificationsEnabled()) return false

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

        return runCatching { nm.notify(notifId, builder.build()) }.isSuccess
    }

    companion object {
        internal const val PREFS_RITUAL_STATE = "shicheng_ritual_state"
        internal const val KEY_NOTIFIED_CAPSULE_IDS = "notified_capsule_ids"

        fun clearNotifiedCapsuleIds(context: Context) {
            context.applicationContext
                .getSharedPreferences(PREFS_RITUAL_STATE, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_NOTIFIED_CAPSULE_IDS)
                .apply()
        }
    }
}
