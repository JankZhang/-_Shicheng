package com.example.core

import androidx.compose.runtime.Immutable
import com.example.data.local.*
import org.json.JSONArray
import org.json.JSONObject

@Immutable
data class WeeklyBig3Item(
    val id: String,
    val title: String,
    val linkedTaskId: Long? = null,
    val isDone: Boolean = false
)

enum class HabitRoutineSlot(
    val code: String,
    val emoji: String,
    val label: String,
    val flowTitle: String
) {
    MORNING("MORNING", "🌅", "晨间", "晨间习惯流程"),
    NOON("NOON", "☀️", "午间", "午间习惯流程"),
    EVENING("EVENING", "🌙", "晚间", "晚间习惯流程"),
    ANY("ANY", "✨", "随时", "日常习惯流程");

    companion object {
        fun fromCode(code: String?): HabitRoutineSlot =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: ANY
    }
}

@Immutable
data class UnplannedWinRecord(
    val id: String,
    val dateIso: String,
    val text: String,
    val createdAt: Long
)

enum class DoneListKind(val emoji: String, val label: String) {
    TASK("✅", "完成任务"),
    FOCUS("🍅", "有效专注"),
    HABIT("🌿", "习惯打卡"),
    WIN("✨", "计划外小胜利"),
    RESTRAINT("🛡️", "今日克制守戒")
}

@Immutable
data class DoneListEntry(
    val id: String,
    val kind: DoneListKind,
    val title: String,
    val subtitle: String,
    val timestampMillis: Long,
    val beansEarned: Int,
    val winId: String? = null
)

@Immutable
data class GrowthTier(
    val level: Int,
    val title: String,
    val emoji: String,
    val minXp: Int
)

@Immutable
data class SelfMilestoneItem(
    val key: String,
    val emoji: String,
    val title: String,
    val detail: String,
    val achievedDateIso: String?,
    val isUnlocked: Boolean
)

@Immutable
data class GrowthRankProfile(
    val totalXp: Int,
    val currentTier: GrowthTier,
    val nextTier: GrowthTier?,
    val progressToNext: Float,
    val xpRemainingForNext: Int,
    val totalFocusHours: Float,
    val totalCompletedTasks: Int,
    val totalHabitCheckIns: Int,
    val totalDisciplineDays: Int,
    val milestones: List<SelfMilestoneItem>
)

/**
 * Pure domain calculators for v2.0.3 behavioral retention & anti-procrastination upgrades:
 * - Weekly Big 3 planning persistence
 * - Procrastination Radar postpone counts
 * - Habit Stacking routine groups
 * - Today Done List timeline + Unplanned Wins
 * - Permanent Growth Rank (XP never decreases) & Personal Milestones timeline
 */
object RetentionAndRitualEngine {

    const val PROCRASTINATION_ALERT_THRESHOLD = 3

    val GROWTH_TIERS: List<GrowthTier> = listOf(
        GrowthTier(1, "拾光初行", "🌱", 0),
        GrowthTier(2, "微光启程", "✨", 120),
        GrowthTier(3, "破冰行者", "🧊", 320),
        GrowthTier(4, "节奏匠人", "🧭", 650),
        GrowthTier(5, "秩序筑造者", "🏛️", 1_150),
        GrowthTier(6, "专注守望者", "🔭", 1_850),
        GrowthTier(7, "长期主义者", "⛰️", 2_800),
        GrowthTier(8, "心流大师", "🌊", 4_100),
        GrowthTier(9, "晨昏行道者", "🌅", 5_800),
        GrowthTier(10, "时光掌控者", "👑", 8_000)
    )

    fun currentWeekIso(today: DateYmd, weekStartDay: Int): String =
        DateTimeUtil.startOfWeek(today, weekStartDay).toIsoString()

    fun parseWeeklyBig3(
        storedWeekIso: String,
        json: String,
        currentWeekIso: String
    ): List<WeeklyBig3Item> {
        if (storedWeekIso != currentWeekIso || json.isBlank() || json == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title", "").trim()
                    if (title.isEmpty()) continue
                    val linked = if (obj.has("linkedTaskId") && !obj.isNull("linkedTaskId")) {
                        obj.optLong("linkedTaskId", -1L).takeIf { it > 0L }
                    } else null
                    add(
                        WeeklyBig3Item(
                            id = obj.optString("id", "wb_$i").ifBlank { "wb_$i" },
                            title = title,
                            linkedTaskId = linked,
                            isDone = obj.optBoolean("isDone", false)
                        )
                    )
                }
            }.take(3)
        }.getOrDefault(emptyList())
    }

    fun serializeWeeklyBig3(items: List<WeeklyBig3Item>): String {
        val arr = JSONArray()
        items.take(3).forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title.trim().take(60))
                    if (item.linkedTaskId != null) put("linkedTaskId", item.linkedTaskId)
                    put("isDone", item.isDone)
                }
            )
        }
        return arr.toString()
    }

    fun parseTaskPostponeCounts(json: String): Map<Long, Int> {
        if (json.isBlank() || json == "{}") return emptyMap()
        return runCatching {
            val obj = JSONObject(json)
            val map = HashMap<Long, Int>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val id = k.toLongOrNull() ?: continue
                val count = obj.optInt(k, 0)
                if (count > 0) map[id] = count
            }
            map
        }.getOrDefault(emptyMap())
    }

    fun parseHabitRoutineGroups(json: String): Map<Long, HabitRoutineSlot> {
        if (json.isBlank() || json == "{}") return emptyMap()
        return runCatching {
            val obj = JSONObject(json)
            val map = HashMap<Long, HabitRoutineSlot>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val id = k.toLongOrNull() ?: continue
                val slot = HabitRoutineSlot.fromCode(obj.optString(k, ""))
                if (slot != HabitRoutineSlot.ANY) {
                    map[id] = slot
                }
            }
            map
        }.getOrDefault(emptyMap())
    }

    fun parseUnplannedWins(json: String): List<UnplannedWinRecord> {
        if (json.isBlank() || json == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val text = obj.optString("text", "").trim()
                    val dateIso = obj.optString("dateIso", "").trim()
                    if (text.isEmpty() || dateIso.isEmpty()) continue
                    add(
                        UnplannedWinRecord(
                            id = obj.optString("id", "win_$i").ifBlank { "win_$i" },
                            dateIso = dateIso,
                            text = text,
                            createdAt = obj.optLong("createdAt", 0L)
                        )
                    )
                }
            }.sortedByDescending { it.createdAt }
        }.getOrDefault(emptyList())
    }

    fun buildTodayDoneTimeline(
        today: DateYmd,
        tasks: List<TaskEntity>,
        focusSessions: List<FocusSessionEntity>,
        habits: List<HabitEntity>,
        habitLogs: List<HabitLogEntity>,
        unplannedWinsJson: String,
        completedRecords: List<CompletedTaskRecordEntity> = emptyList(),
        notToDoJson: String = "[]"
    ): List<DoneListEntry> {
        val todayIso = today.toIsoString()
        val startMs = today.toStartOfDayMillis()
        val endMs = today.toEndOfDayMillis()
        val habitsById = habits.filter { !it.isTrashed }.associateBy { it.id }

        val entries = mutableListOf<DoneListEntry>()

        // Completed tasks today (persisted even if trashed or deleted)
        CompletedTaskLedger.mergeCompletedTasks(tasks, completedRecords).filter {
            it.completedAt != null && it.completedAt in startMs..endMs
        }.forEach { t ->
            entries.add(
                DoneListEntry(
                    id = "task_${t.id}",
                    kind = DoneListKind.TASK,
                    title = t.title,
                    subtitle = "任务达成",
                    timestampMillis = t.completedAt ?: startMs,
                    beansEarned = 10
                )
            )
        }

        // Completed focus sessions today
        focusSessions.filter {
            it.completed && it.effectiveSeconds >= FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS && it.finishedAt in startMs..endMs
        }.forEach { s ->
            val mins = (s.effectiveSeconds / 60).coerceAtLeast(1)
            val label = s.taskTitleSnapshot?.takeIf { it.isNotBlank() } ?: "自由专注"
            entries.add(
                DoneListEntry(
                    id = "focus_${s.id}",
                    kind = DoneListKind.FOCUS,
                    title = label,
                    subtitle = "专注 ${mins} 分钟",
                    timestampMillis = s.finishedAt,
                    beansEarned = 5 + (mins / 5)
                )
            )
        }

        // Checked-in habits today (only fully completed numeric targets count)
        habitLogs.filter { it.dateIso == todayIso }.forEach { log ->
            val habit = habitsById[log.habitId] ?: return@forEach
            if (!HabitStatsEngine.isLogCompleted(habit, log)) return@forEach
            val name = habit.name
            val sub = if (habit.isNumeric) {
                "达成 ${log.value}/${habit.targetValue} ${habit.unit}"
            } else "今日已打卡"
            entries.add(
                DoneListEntry(
                    id = "habit_${log.id}",
                    kind = DoneListKind.HABIT,
                    title = name,
                    subtitle = sub,
                    timestampMillis = log.updatedAt,
                    beansEarned = 8
                )
            )
        }

        // Unplanned wins today
        parseUnplannedWins(unplannedWinsJson)
            .filter { it.dateIso == todayIso }
            .forEach { w ->
                entries.add(
                    DoneListEntry(
                        id = w.id,
                        kind = DoneListKind.WIN,
                        title = w.text,
                        subtitle = "计划外小胜利",
                        timestampMillis = w.createdAt,
                        beansEarned = 5,
                        winId = w.id
                    )
                )
            }

        // Kept Not-To-Do restraint rules today
        DisciplinePlusEngine.parseNotToDoRules(notToDoJson)
            .filter { it.dateIso == todayIso && it.kept }
            .forEach { rule ->
                entries.add(
                    DoneListEntry(
                        id = "ntd_${rule.id}",
                        kind = DoneListKind.RESTRAINT,
                        title = rule.title,
                        subtitle = "克制契约已守住",
                        timestampMillis = rule.createdAt.takeIf { it > 0L } ?: startMs,
                        beansEarned = DisciplinePlusEngine.NOT_TO_DO_BONUS_BEANS
                    )
                )
            }

        return entries.sortedByDescending { it.timestampMillis }
    }

    /**
     * Permanent Growth Rank (XP) & Personal Milestones timeline.
     * Spending Light Beans in the Reward Shop NEVER reduces Growth XP or Rank.
     */
    fun computeGrowthRankProfile(
        tasks: List<TaskEntity>,
        focusSessions: List<FocusSessionEntity>,
        habitLogs: List<HabitLogEntity>,
        reflectionsJson: String,
        unplannedWinsJson: String,
        shieldDatesCsv: String,
        habits: List<HabitEntity>? = null,
        completedRecords: List<CompletedTaskRecordEntity> = emptyList(),
        archivedReflectionCount: Int = 0,
        archivedUnplannedWinsCount: Int = 0
    ): GrowthRankProfile {
        val doneTasks = CompletedTaskLedger.mergeCompletedTasks(tasks, completedRecords)
            .sortedBy { it.completedAt ?: it.updatedAt }
        val completedFocus = focusSessions.filter { it.completed && it.effectiveSeconds >= FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS }
            .sortedBy { it.finishedAt }
        val checkIns = HabitStatsEngine.completedLogs(habitLogs, habits)
            .sortedBy { it.dateIso }
        val wins = parseUnplannedWins(unplannedWinsJson)

        val focusMinutes = completedFocus.sumOf { it.effectiveSeconds } / 60
        val reflectionCount = runCatching {
            JSONObject(reflectionsJson.ifBlank { "{}" }).length()
        }.getOrDefault(0)

        // Collect all active discipline dates using primitive epochDays
        val activeEpochSet = HashSet<Long>()
        doneTasks.forEach { t ->
            val ms = t.completedAt ?: t.updatedAt
            if (ms > 0L) activeEpochSet.add(DateTimeUtil.fromMillis(ms).toEpochDay())
        }
        val focusSecsByEpoch = HashMap<Long, Int>()
        completedFocus.forEach { s ->
            val ep = DateTimeUtil.fromMillis(s.finishedAt).toEpochDay()
            focusSecsByEpoch[ep] = (focusSecsByEpoch[ep] ?: 0) + s.effectiveSeconds
        }
        focusSecsByEpoch.forEach { (ep, secs) ->
            if (secs >= 15 * 60) activeEpochSet.add(ep)
        }
        checkIns.forEach { log ->
            DateYmd.parse(log.dateIso)?.let { activeEpochSet.add(it.toEpochDay()) }
        }
        MotivationEngine.parseShieldDates(shieldDatesCsv).forEach { iso ->
            DateYmd.parse(iso)?.let { activeEpochSet.add(it.toEpochDay()) }
        }
        val sortedActiveEpochs = LongArray(activeEpochSet.size)
        var epIdx = 0
        for (ep in activeEpochSet) sortedActiveEpochs[epIdx++] = ep
        sortedActiveEpochs.sort()

        val totalReflections = reflectionCount + archivedReflectionCount.coerceAtLeast(0)
        val totalWins = wins.size + archivedUnplannedWinsCount.coerceAtLeast(0)
        val xp = doneTasks.size * 15 +
            (focusMinutes / 5) * 3 +
            completedFocus.size * 8 +
            checkIns.size * 10 +
            totalReflections * 15 +
            totalWins * 8 +
            sortedActiveEpochs.size * 12

        val currentTier = GROWTH_TIERS.lastOrNull { xp >= it.minXp } ?: GROWTH_TIERS.first()
        val nextTier = GROWTH_TIERS.firstOrNull { it.level == currentTier.level + 1 }
        val progress = if (nextTier == null) {
            1f
        } else {
            val span = (nextTier.minXp - currentTier.minXp).coerceAtLeast(1)
            ((xp - currentTier.minXp).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        }
        val remaining = if (nextTier == null) 0 else (nextTier.minXp - xp).coerceAtLeast(0)

        // Compute best consecutive run + date when streak hit 7 / 21 days
        var streak7Epoch: Long? = null
        var streak21Epoch: Long? = null
        var runLen = 0
        var prevEpoch = Long.MIN_VALUE
        for (ep in sortedActiveEpochs) {
            runLen = if (prevEpoch != Long.MIN_VALUE && ep - prevEpoch == 1L) runLen + 1 else 1
            if (runLen >= 7 && streak7Epoch == null) streak7Epoch = ep
            if (runLen >= 21 && streak21Epoch == null) {
                streak21Epoch = ep
                break
            }
            prevEpoch = ep
        }
        val streak7Date = streak7Epoch?.let { DateTimeUtil.fromEpochDay(it).toIsoString() }
        val streak21Date = streak21Epoch?.let { DateTimeUtil.fromEpochDay(it).toIsoString() }

        // Date when cumulative focus reached 10h (600m) and 100h (6000m) — format only on crossing
        var accSec = 0L
        var focus10hDate: String? = null
        var focus100hDate: String? = null
        for (s in completedFocus) {
            accSec += s.effectiveSeconds
            if (focus10hDate == null && accSec >= 600L * 60L) {
                focus10hDate = DateTimeUtil.fromMillis(s.finishedAt).toIsoString()
            }
            if (focus100hDate == null && accSec >= 6000L * 60L) {
                focus100hDate = DateTimeUtil.fromMillis(s.finishedAt).toIsoString()
                break
            }
        }

        val firstTaskDate = doneTasks.firstOrNull()?.let { DateTimeUtil.fromMillis(it.completedAt ?: it.updatedAt).toIsoString() }
        val task50Date = doneTasks.getOrNull(49)?.let { DateTimeUtil.fromMillis(it.completedAt ?: it.updatedAt).toIsoString() }
        val task200Date = doneTasks.getOrNull(199)?.let { DateTimeUtil.fromMillis(it.completedAt ?: it.updatedAt).toIsoString() }
        val firstFocusDate = completedFocus.firstOrNull()?.let { DateTimeUtil.fromMillis(it.finishedAt).toIsoString() }
        val habit30Date = checkIns.getOrNull(29)?.dateIso

        val milestones = listOf(
            SelfMilestoneItem("ms_first_task", "🚀", "迈出第一步", "完成人生第 1 项拾程任务", firstTaskDate, firstTaskDate != null),
            SelfMilestoneItem("ms_first_focus", "🍅", "点亮第一缕微光", "完成第 1 轮有效专注", firstFocusDate, firstFocusDate != null),
            SelfMilestoneItem("ms_streak_7", "🔥", "一周自律成型", "首次达成连续 7 天点亮自律日", streak7Date, streak7Date != null),
            SelfMilestoneItem("ms_focus_10h", "⏱️", "深度专注 10 小时", "累计有效专注时长突破 10 小时", focus10hDate, focus10hDate != null),
            SelfMilestoneItem("ms_habit_30", "🌿", "习惯生根 30 次", "累计完成 30 次习惯打卡", habit30Date, habit30Date != null),
            SelfMilestoneItem("ms_task_50", "📋", "行动力 50 斩", "累计完成 50 项任务", task50Date, task50Date != null),
            SelfMilestoneItem("ms_streak_21", "💎", "21 天习惯蜕变", "首次达成连续 21 天点亮自律日", streak21Date, streak21Date != null),
            SelfMilestoneItem("ms_task_200", "🏆", "计划掌控 200 斩", "累计完成 200 项任务", task200Date, task200Date != null),
            SelfMilestoneItem("ms_focus_100h", "👑", "百小时心流殿堂", "累计有效专注时长突破 100 小时", focus100hDate, focus100hDate != null)
        )

        return GrowthRankProfile(
            totalXp = xp,
            currentTier = currentTier,
            nextTier = nextTier,
            progressToNext = progress,
            xpRemainingForNext = remaining,
            totalFocusHours = focusMinutes / 60f,
            totalCompletedTasks = doneTasks.size,
            totalHabitCheckIns = checkIns.size,
            totalDisciplineDays = sortedActiveEpochs.size,
            milestones = milestones
        )
    }
}
