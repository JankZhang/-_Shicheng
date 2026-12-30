package com.example.core

import androidx.compose.runtime.Immutable
import com.example.data.local.*
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

enum class MorningEnergyLevel(
    val code: Int,
    val emoji: String,
    val label: String,
    val subtitle: String,
    val suggestedMaxMit: Int,
    val suggestedPomodoroMin: Int
) {
    LOW(
        code = 0,
        emoji = "🪫",
        label = "低电节能",
        subtitle = "只保 1 件核心，建议 15 分钟轻番茄",
        suggestedMaxMit = 1,
        suggestedPomodoroMin = 15
    ),
    STEADY(
        code = 1,
        emoji = "🔋",
        label = "稳步推进",
        subtitle = "聚焦 2~3 件核心，保持 25 分钟标准节奏",
        suggestedMaxMit = 3,
        suggestedPomodoroMin = 25
    ),
    HIGH(
        code = 2,
        emoji = "⚡",
        label = "精力充沛",
        subtitle = "先攻最难的 3 件事，冲击深度专注",
        suggestedMaxMit = 3,
        suggestedPomodoroMin = 35
    );

    companion object {
        fun fromCode(code: Int): MorningEnergyLevel = entries.firstOrNull { it.code == code } ?: STEADY
    }
}

@Immutable
data class DayLoadEstimate(
    val busyMinutes: Int,
    val freeMinutes: Int,
    val eventCount: Int,
    val courseCount: Int,
    val loadLabel: String
)

@Immutable
data class TimeboxSlot(
    val startMinute: Int,
    val endMinute: Int
) {
    fun formatRange(): String =
        "${String.format("%02d:%02d", startMinute / 60, startMinute % 60)}–${String.format("%02d:%02d", endMinute / 60, endMinute % 60)}"
}

@Immutable
data class HabitCueAndFallback(
    val cue: String = "",
    val fallback: String = ""
)

@Immutable
data class RewardShopItem(
    val id: String,
    val emoji: String,
    val title: String,
    val cost: Int,
    val isCustom: Boolean = false
)

@Immutable
data class RewardRedemptionRecord(
    val id: String,
    val itemId: String,
    val title: String,
    val emoji: String,
    val cost: Int,
    val redeemedAt: Long
)

@Immutable
data class RewardWalletSummary(
    val totalEarned: Int,
    val totalSpent: Int,
    val availablePoints: Int,
    val earnedFromTasks: Int,
    val earnedFromFocus: Int,
    val earnedFromHabits: Int,
    val earnedFromReflections: Int,
    val redemptions: List<RewardRedemptionRecord>
)

@Immutable
data class GoalTractionInfo(
    val countdownId: Long,
    val title: String,
    val icon: String,
    val daysRemaining: Int, // >0 future, 0 today, <0 passed
    val linkTag: String,
    val weekFocusMinutes: Int,
    val weekCompletedRelatedTasks: Int,
    val colorArgb: Long
)

@Immutable
data class GoldenHourBucket(
    val index: Int,
    val label: String,
    val rangeLabel: String,
    val completedMinutes: Int,
    val totalSessions: Int,
    val completedSessions: Int,
    val completionRatePercent: Int
)

@Immutable
data class GoldenHoursProfile(
    val buckets: List<GoldenHourBucket>,
    val bestBucket: GoldenHourBucket?,
    val totalSessions: Int,
    val summaryText: String
)

@Immutable
data class WeeklyReviewLetter(
    val weekRangeLabel: String,
    val thisWeekTasksDone: Int,
    val lastWeekTasksDone: Int,
    val thisWeekFocusMinutes: Int,
    val lastWeekFocusMinutes: Int,
    val focusDeltaPercent: Int?, // null if last week was 0
    val thisWeekHabitsChecked: Int,
    val activeDisciplineDays: Int,
    val topTag: String?,
    val topAbortReason: String?,
    val goldenWindowLabel: String?,
    val headline: String,
    val bodyParagraph: String,
    val nextWeekTip: String
)

/**
 * Pure behavioral-psychology calculators for v2.0.2 upgrades:
 * - Morning Start energy & daytime load estimation
 * - Calendar Day Timeboxing free-slot detection
 * - Task Pomodoro estimates & Habit cue/fallback/never-miss-twice helpers
 * - Light Beans (拾光豆) deterministic wallet & Reward Shop serialization
 * - Pinned Countdown Goal Traction metrics
 * - Golden Hours focus profile & Weekly Review Letter
 */
object MotivationAdvancedEngine {

    val DEFAULT_REWARD_SHOP_ITEMS: List<RewardShopItem> = listOf(
        RewardShopItem("preset_episode", "🎬", "安心看一集喜欢的剧", 40, false),
        RewardShopItem("preset_drink", "🧋", "奖励一杯喜欢的饮品", 60, false),
        RewardShopItem("preset_sleep", "🛏️", "周末无闹钟睡懒觉", 80, false),
        RewardShopItem("preset_game", "🎮", "无负罪感玩游戏 1 小时", 100, false),
        RewardShopItem("preset_gift", "🎁", "给自己买件心仪小礼物", 180, false)
    )

    fun estimateDayLoad(
        events: List<CalendarEventEntity>,
        coursesToday: List<CourseEntity>,
        periodTimes: List<PeriodTimeEntity>,
        busyBlocks: List<BusyBlockEntity>,
        targetDate: DateYmd = DateTimeUtil.today(),
        dailyRoutineJson: String = ""
    ): DayLoadEstimate {
        val (intervals, activeEventCount) = collectBusyIntervalsWithEventCount(
            events = events,
            coursesToday = coursesToday,
            periodTimes = periodTimes,
            busyBlocks = busyBlocks,
            targetDate = targetDate,
            dailyRoutineJson = dailyRoutineJson
        )
        val merged = mergeIntervals(intervals, windowStart = 8 * 60, windowEnd = 22 * 60)
        val busy = merged.sumOf { (s, e) -> (e - s).coerceAtLeast(0) }
        val totalWindow = (22 - 8) * 60 // 840 mins daytime window
        val free = (totalWindow - busy).coerceAtLeast(0)
        val label = when {
            free >= 480 -> "今日档期宽松，适合攻克深度任务"
            free >= 240 -> "档期适中，建议为重点任务留出整块时间"
            else -> "今日日程较满，专注守住 1~2 件最核心事项即可"
        }
        return DayLoadEstimate(
            busyMinutes = busy,
            freeMinutes = free,
            eventCount = activeEventCount,
            courseCount = coursesToday.size,
            loadLabel = label
        )
    }

    fun collectBusyIntervals(
        events: List<CalendarEventEntity>,
        coursesToday: List<CourseEntity>,
        periodTimes: List<PeriodTimeEntity>,
        busyBlocks: List<BusyBlockEntity>,
        targetDate: DateYmd = DateTimeUtil.today(),
        dailyRoutineJson: String = ""
    ): List<Pair<Int, Int>> = collectBusyIntervalsWithEventCount(
        events = events,
        coursesToday = coursesToday,
        periodTimes = periodTimes,
        busyBlocks = busyBlocks,
        targetDate = targetDate,
        dailyRoutineJson = dailyRoutineJson
    ).first

    private fun collectBusyIntervalsWithEventCount(
        events: List<CalendarEventEntity>,
        coursesToday: List<CourseEntity>,
        periodTimes: List<PeriodTimeEntity>,
        busyBlocks: List<BusyBlockEntity>,
        targetDate: DateYmd = DateTimeUtil.today(),
        dailyRoutineJson: String = ""
    ): Pair<List<Pair<Int, Int>>, Int> {
        val dayStart = targetDate.toStartOfDayMillis()
        val dayEnd = targetDate.plusDays(1).toStartOfDayMillis()
        val result = mutableListOf<Pair<Int, Int>>()
        var activeEventCount = 0
        events.forEach { ev ->
            if (ev.isTrashed) return@forEach
            val occ = RecurrenceEngine.resolveEventOccurrenceOnDate(
                startTime = ev.startTime,
                endTime = ev.endTime,
                isAllDay = ev.isAllDay,
                recurrenceRule = ev.recurrenceRule,
                exceptionDatesCsv = ev.exceptionDatesCsv,
                targetDate = targetDate
            ) ?: return@forEach
            activeEventCount++
            if (ev.isAllDay) return@forEach
            val clampedStart = occ.first.coerceAtLeast(dayStart)
            val clampedEnd = occ.second.coerceAtMost(dayEnd)
            if (clampedEnd > clampedStart) {
                val s = ((clampedStart - dayStart) / 60_000L).toInt().coerceIn(0, 24 * 60)
                val e = (((clampedEnd - dayStart) + 59_999L) / 60_000L).toInt().coerceIn(s + 1, 24 * 60)
                result.add(s to e)
            } else if (occ.first == occ.second && occ.first in dayStart until dayEnd) {
                val s = ((occ.first - dayStart) / 60_000L).toInt().coerceIn(0, 24 * 60 - 1)
                result.add(s to (s + 15).coerceAtMost(24 * 60))
            }
        }
        val periodMap = CourseScheduleEngine.resolvePeriodMap(periodTimes)
        coursesToday.forEach { c ->
            val sp = periodMap[c.startPeriod]?.startHm?.let { TimeHm.parse(it)?.totalMinutes() }
                ?: (8 * 60 + (c.startPeriod - 1).coerceAtLeast(0) * 50)
            val ep = periodMap[c.endPeriod]?.endHm?.let { TimeHm.parse(it)?.totalMinutes() }
                ?: (sp + ((c.endPeriod - c.startPeriod + 1).coerceAtLeast(1) * 50))
            result.add(sp.coerceIn(0, 24 * 60) to ep.coerceIn(sp + 20, 24 * 60))
        }
        busyBlocks.forEach { b ->
            val clampedStart = b.startTime.coerceAtLeast(dayStart)
            val clampedEnd = b.endTime.coerceAtMost(dayEnd)
            if (clampedEnd > clampedStart) {
                val s = ((clampedStart - dayStart) / 60_000L).toInt().coerceIn(0, 24 * 60)
                val e = (((clampedEnd - dayStart) + 59_999L) / 60_000L).toInt().coerceIn(s + 1, 24 * 60)
                result.add(s to e)
            }
        }
        if (dailyRoutineJson.isNotBlank()) {
            val routineConfig = DailyRoutineConfig.parse(dailyRoutineJson)
            DailyRoutineConfig.expandSegmentsForDay(routineConfig).forEach { seg ->
                if (seg.endMinute > seg.startMinute) {
                    result.add(seg.startMinute.coerceIn(0, 24 * 60) to seg.endMinute.coerceIn(1, 24 * 60))
                }
            }
        }
        return result to activeEventCount
    }

    private fun mergeIntervals(
        intervals: List<Pair<Int, Int>>,
        windowStart: Int,
        windowEnd: Int
    ): List<Pair<Int, Int>> {
        val clipped = intervals
            .mapNotNull { (s, e) ->
                val cs = s.coerceAtLeast(windowStart)
                val ce = e.coerceAtMost(windowEnd)
                if (ce > cs) cs to ce else null
            }
            .sortedBy { it.first }
        if (clipped.isEmpty()) return emptyList()
        val out = mutableListOf<Pair<Int, Int>>()
        var curS = clipped[0].first
        var curE = clipped[0].second
        for (i in 1 until clipped.size) {
            val (ns, ne) = clipped[i]
            if (ns <= curE) {
                curE = maxOf(curE, ne)
            } else {
                out.add(curS to curE)
                curS = ns
                curE = ne
            }
        }
        out.add(curS to curE)
        return out
    }

    /**
     * Finds the earliest conflict-free slot of [durationMinutes] on [date], starting from
     * [minStartMinute] (rounded up to next 15-min boundary) up to 22:30.
     * Falls back to 09:00.. or next slot after now if day is completely packed.
     */
    fun findNextFreeTimeboxSlot(
        date: DateYmd,
        durationMinutes: Int,
        busyIntervals: List<Pair<Int, Int>>,
        today: DateYmd = DateTimeUtil.today(),
        nowMinute: Int = DateTimeUtil.timeFromMillis(System.currentTimeMillis()).totalMinutes()
    ): TimeboxSlot {
        val dur = durationMinutes.coerceIn(15, 180)
        val maxDayEnd = 23 * 60 + 55
        val rawStart = if (date == today) {
            maxOf(8 * 60, ((nowMinute + 14) / 15) * 15)
        } else {
            9 * 60
        }
        val windowStart = if (date == today) {
            rawStart.coerceAtMost(23 * 60 + 40)
        } else {
            rawStart.coerceAtMost(22 * 60)
        }
        val windowEnd = if (date == today && rawStart >= 22 * 60) maxDayEnd else 23 * 60
        val merged = mergeIntervals(busyIntervals, windowStart, windowEnd)

        var cursor = windowStart
        for ((bs, be) in merged) {
            if (bs - cursor >= dur) {
                return TimeboxSlot(cursor, cursor + dur)
            }
            if (be > cursor) {
                cursor = ((be + 14) / 15) * 15
            }
        }
        if (windowEnd - cursor >= dur) {
            return TimeboxSlot(cursor, cursor + dur)
        }
        // If today's 23:00 window is full, scan late evening (23:00..23:55) before overlapping fallback
        if (date == today && windowEnd < maxDayEnd) {
            val lateStart = maxOf(windowStart, windowEnd)
            val lateMerged = mergeIntervals(busyIntervals, lateStart, maxDayEnd)
            var lateCursor = lateStart
            for ((bs, be) in lateMerged) {
                if (bs - lateCursor >= dur) {
                    return TimeboxSlot(lateCursor, lateCursor + dur)
                }
                if (be > lateCursor) {
                    lateCursor = ((be + 14) / 15) * 15
                }
            }
            if (maxDayEnd - lateCursor >= dur) {
                return TimeboxSlot(lateCursor, lateCursor + dur)
            }
        }
        // Fallback: actually scan earlier in the day (07:30..windowStart) if evening is full
        val earliestFallback = if (date == today) {
            maxOf(7 * 60 + 30, ((nowMinute + 14) / 15) * 15)
        } else {
            7 * 60 + 30
        }
        if (earliestFallback + dur <= windowStart) {
            val earlyMerged = mergeIntervals(busyIntervals, earliestFallback, windowStart)
            var earlyCursor = earliestFallback
            for ((bs, be) in earlyMerged) {
                if (bs - earlyCursor >= dur) {
                    return TimeboxSlot(earlyCursor, earlyCursor + dur)
                }
                if (be > earlyCursor) {
                    earlyCursor = ((be + 14) / 15) * 15
                }
            }
            if (windowStart - earlyCursor >= dur) {
                return TimeboxSlot(earlyCursor, earlyCursor + dur)
            }
        }
        if (date != today) {
            val fallbackStart = windowStart.coerceAtMost((23 * 60 - dur).coerceAtLeast(9 * 60))
            return TimeboxSlot(fallbackStart, (fallbackStart + dur).coerceAtMost(maxDayEnd))
        }
        val fallbackStart = windowStart.coerceAtMost(23 * 60 + 40)
        val fallbackEnd = (fallbackStart + dur).coerceAtMost(maxDayEnd).coerceAtLeast(fallbackStart + 15)
        return TimeboxSlot(fallbackStart, fallbackEnd)
    }

    fun parseTaskEstimatedPomodoros(json: String): Map<Long, Int> {
        if (json.isBlank() || json == "{}") return emptyMap()
        return runCatching {
            val obj = JSONObject(json)
            val result = HashMap<Long, Int>()
            val it = obj.keys()
            while (it.hasNext()) {
                val k = it.next()
                val id = k.toLongOrNull() ?: continue
                val v = obj.optInt(k, 0)
                if (v > 0) result[id] = v
            }
            result
        }.getOrDefault(emptyMap())
    }

    fun parseHabitCueAndFallbackMap(json: String): Map<Long, HabitCueAndFallback> {
        if (json.isBlank() || json == "{}") return emptyMap()
        return runCatching {
            val obj = JSONObject(json)
            val result = HashMap<Long, HabitCueAndFallback>()
            val it = obj.keys()
            while (it.hasNext()) {
                val k = it.next()
                val id = k.toLongOrNull() ?: continue
                val sub = obj.optJSONObject(k) ?: continue
                val cue = sub.optString("cue", "").trim()
                val fb = sub.optString("fallback", "").trim()
                if (cue.isNotEmpty() || fb.isNotEmpty()) {
                    result[id] = HabitCueAndFallback(cue = cue, fallback = fb)
                }
            }
            result
        }.getOrDefault(emptyMap())
    }

    /**
     * Never Miss Twice detector: returns true when the habit existed & was scheduled yesterday,
     * was neither checked in nor skipped nor frozen yesterday, and has NOT yet been checked in today.
     */
    fun isHabitMissedYesterday(
        habit: HabitEntity,
        logs: List<HabitLogEntity>,
        freezes: List<HabitFreezeEntity>,
        today: DateYmd = DateTimeUtil.today()
    ): Boolean {
        if (!HabitStatsEngine.isScheduledDay(habit, today)) return false
        val yesterday = today.plusDays(-1)
        val created = DateYmd.parse(habit.createdDateIso) ?: today
        if (created > yesterday) return false
        if (!HabitStatsEngine.isScheduledDay(habit, yesterday)) return false
        if (HabitStatsEngine.isFrozenOn(freezes, yesterday) != null) return false
        if (HabitStatsEngine.isFrozenOn(freezes, today) != null) return false

        val yIso = yesterday.toIsoString()
        val tIso = today.toIsoString()
        val logMap = logs.associateBy { it.dateIso }
        val tLog = logMap[tIso]
        if (tLog?.isSkipped == true) return false
        val todayDone = tLog != null && !tLog.isSkipped &&
            (if (habit.isNumeric) tLog.value >= habit.targetValue.coerceAtLeast(1) else tLog.value > 0)
        if (todayDone) return false

        val yLog = logMap[yIso]
        val yesterdayCovered = yLog != null && (yLog.isSkipped || HabitStatsEngine.isLogCompleted(habit, yLog))
        return !yesterdayCovered
    }

    fun parseRewardShopItems(json: String): List<RewardShopItem> {
        if (json.isBlank()) return DEFAULT_REWARD_SHOP_ITEMS
        return runCatching {
            val arr = JSONArray(json)
            val list = mutableListOf<RewardShopItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "").trim()
                val title = obj.optString("title", "").trim()
                val emoji = obj.optString("emoji", "🎁").ifBlank { "🎁" }
                val cost = obj.optInt("cost", 50).coerceIn(5, 9999)
                val isCustom = obj.optBoolean("isCustom", false)
                if (id.isNotEmpty() && title.isNotEmpty()) {
                    list.add(RewardShopItem(id = id, emoji = emoji, title = title, cost = cost, isCustom = isCustom))
                }
            }
            if (list.isEmpty()) DEFAULT_REWARD_SHOP_ITEMS else list
        }.getOrDefault(DEFAULT_REWARD_SHOP_ITEMS)
    }

    fun serializeRewardShopItems(items: List<RewardShopItem>): String {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("emoji", item.emoji)
                    put("title", item.title)
                    put("cost", item.cost)
                    put("isCustom", item.isCustom)
                }
            )
        }
        return arr.toString()
    }

    fun parseRewardRedemptions(json: String): List<RewardRedemptionRecord> {
        if (json.isBlank() || json == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "")
                    val title = obj.optString("title", "")
                    if (title.isBlank()) continue
                    add(
                        RewardRedemptionRecord(
                            id = id.ifBlank { "r_$i" },
                            itemId = obj.optString("itemId", ""),
                            title = title,
                            emoji = obj.optString("emoji", "🎁").ifBlank { "🎁" },
                            cost = obj.optInt("cost", 0).coerceAtLeast(0),
                            redeemedAt = obj.optLong("redeemedAt", 0L)
                        )
                    )
                }
            }.sortedByDescending { it.redeemedAt }
        }.getOrDefault(emptyList())
    }

    /**
     * Deterministic Light Beans (拾光豆) calculation from real user actions:
     * - Completed task: +10 豆
     * - Completed focus: +1 豆 per 5 effective minutes + 5 豆 per completed round
     * - Habit check-in: +8 豆
     * - Evening reflection saved: +10 豆
     */
    fun computeRewardWallet(
        tasks: List<TaskEntity>,
        focusSessions: List<FocusSessionEntity>,
        habitLogs: List<HabitLogEntity>,
        reflectionsJson: String,
        redemptionsJson: String,
        unplannedWinsJson: String = "[]",
        extraBonusBeans: Int = 0,
        heldStakeBeans: Int = 0,
        habits: List<HabitEntity>? = null,
        completedRecords: List<CompletedTaskRecordEntity> = emptyList(),
        notToDoJson: String = "[]",
        unlockedSealIdsCsv: String = "",
        archivedSpentBeans: Int = 0,
        archivedReflectionCount: Int = 0,
        archivedUnplannedWinsCount: Int = 0,
        archivedNotToDoKeptCount: Int = 0
    ): RewardWalletSummary {
        val doneTasks = CompletedTaskLedger.mergeCompletedTasks(tasks, completedRecords).size
        val earnedTasks = doneTasks * 10

        val completedFocus = focusSessions.filter { it.completed && it.effectiveSeconds >= FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS }
        val focusMins = completedFocus.sumOf { it.effectiveSeconds } / 60
        val comboBonus = DisciplinePlusEngine.computeAllTimeFocusComboBonusBeans(focusSessions)
        val earnedFocus = (focusMins / 5) + (completedFocus.size * 5) + comboBonus

        val checkIns = HabitStatsEngine.completedLogs(habitLogs, habits).size
        val earnedHabits = checkIns * 8

        val reflectionCount = runCatching {
            JSONObject(reflectionsJson.ifBlank { "{}" }).length()
        }.getOrDefault(0) + archivedReflectionCount.coerceAtLeast(0)
        val winsCount = RetentionAndRitualEngine.parseUnplannedWins(unplannedWinsJson).size +
            archivedUnplannedWinsCount.coerceAtLeast(0)
        val notToDoBonus = DisciplinePlusEngine.notToDoBonusBeansTotal(notToDoJson) +
            archivedNotToDoKeptCount.coerceAtLeast(0) * DisciplinePlusEngine.NOT_TO_DO_BONUS_BEANS
        val earnedReflections = reflectionCount * 10 + winsCount * 5 + notToDoBonus + extraBonusBeans.coerceAtLeast(0)

        val totalEarned = earnedTasks + earnedFocus + earnedHabits + earnedReflections
        val redemptions = parseRewardRedemptions(redemptionsJson)
        val sealSpend = DisciplinePlusEngine.totalSealBeansSpent(unlockedSealIdsCsv)
        val totalSpent = redemptions.sumOf { it.cost } + archivedSpentBeans.coerceAtLeast(0) + sealSpend
        val available = (totalEarned - totalSpent - heldStakeBeans.coerceAtLeast(0)).coerceAtLeast(0)

        return RewardWalletSummary(
            totalEarned = totalEarned,
            totalSpent = totalSpent,
            availablePoints = available,
            earnedFromTasks = earnedTasks,
            earnedFromFocus = earnedFocus,
            earnedFromHabits = earnedHabits,
            earnedFromReflections = earnedReflections,
            redemptions = redemptions
        )
    }

    fun computeGoalTraction(
        countdown: CountdownEntity?,
        linkTag: String,
        tasks: List<TaskEntity>,
        focusSessions: List<FocusSessionEntity>,
        weekStartDay: Int,
        today: DateYmd = DateTimeUtil.today(),
        completedRecords: List<CompletedTaskRecordEntity> = emptyList(),
        subtasksById: Map<Long, SubtaskEntity> = emptyMap()
    ): GoalTractionInfo? {
        if (countdown == null || countdown.isTrashed) return null
        val targetDate = resolveNextCountdownDate(countdown, today) ?: return null
        val daysRemaining = DateTimeUtil.daysBetween(today, targetDate)

        val weekStart = DateTimeUtil.startOfWeek(today, weekStartDay)
        val weekStartMs = weekStart.toStartOfDayMillis()
        val weekEndMs = today.toEndOfDayMillis()
        val cleanTag = linkTag.trim().trimStart('#').trim()

        val mergedDone = CompletedTaskLedger.mergeCompletedTasks(tasks, completedRecords)
        val tasksById = LinkedHashMap<Long, TaskEntity>(mergedDone.size + tasks.size).apply {
            mergedDone.forEach { put(it.id, it) }
            tasks.forEach { put(it.id, it) }
        }

        fun tagsCsvContainsExact(csv: String, target: String): Boolean {
            if (csv.isBlank() || target.isEmpty()) return false
            return csv.split(',').any { it.trim().equals(target, ignoreCase = true) }
        }

        val weekFocusMins = focusSessions
            .filter { s ->
                if (!s.completed || s.effectiveSeconds < FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS || s.finishedAt !in weekStartMs..weekEndMs) {
                    return@filter false
                }
                if (cleanTag.isEmpty()) return@filter true
                if (s.taskTitleSnapshot?.contains(cleanTag, ignoreCase = true) == true) return@filter true
                val subId = FocusGoalFilter.decodeSubtaskId(s.taskId)
                val sub = subId?.let { subtasksById[it] }
                val parentTask = when {
                    sub != null -> tasksById[sub.taskId]
                    s.taskId != null && s.taskId > 0L -> tasksById[s.taskId]
                    else -> null
                }
                (sub != null && (
                    tagsCsvContainsExact(sub.tagsCsv, cleanTag) ||
                        sub.title.contains(cleanTag, ignoreCase = true)
                    )) ||
                    (parentTask != null && (
                        tagsCsvContainsExact(parentTask.tagsCsv, cleanTag) ||
                            parentTask.title.contains(cleanTag, ignoreCase = true)
                        ))
            }
            .sumOf { it.effectiveSeconds } / 60

        val weekTasksDone = mergedDone.count { t ->
            t.completedAt != null &&
                t.completedAt in weekStartMs..weekEndMs && (
                cleanTag.isEmpty() ||
                    tagsCsvContainsExact(t.tagsCsv, cleanTag) ||
                    t.title.contains(cleanTag, ignoreCase = true)
                )
        }

        return GoalTractionInfo(
            countdownId = countdown.id,
            title = countdown.name,
            icon = countdown.icon.ifBlank { "🎯" },
            daysRemaining = daysRemaining,
            linkTag = cleanTag,
            weekFocusMinutes = weekFocusMins,
            weekCompletedRelatedTasks = weekTasksDone,
            colorArgb = countdown.colorArgb
        )
    }

    fun resolveNextCountdownDate(c: CountdownEntity, today: DateYmd): DateYmd? {
        if (!c.isLunar && DateYmd.parse(c.targetDateIso) == null) return null
        return CountdownEngine.evaluate(c, today).nextSolarDate
    }

    private val GOLDEN_BUCKETS_META = listOf(
        Triple(0, "清晨", "05–08点"),
        Triple(1, "上午", "08–12点"),
        Triple(2, "午后", "12–15点"),
        Triple(3, "下午", "15–18点"),
        Triple(4, "傍晚", "18–21点"),
        Triple(5, "深夜", "21–05点")
    )

    private fun hourToBucketIndex(hour: Int): Int = when (hour) {
        in 5..7 -> 0
        in 8..11 -> 1
        in 12..14 -> 2
        in 15..17 -> 3
        in 18..20 -> 4
        else -> 5
    }

    fun computeGoldenHoursProfile(focusSessions: List<FocusSessionEntity>): GoldenHoursProfile {
        val valid = focusSessions.filter { it.effectiveSeconds >= FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS }
        val mins = IntArray(6)
        val total = IntArray(6)
        val completed = IntArray(6)

        valid.forEach { s ->
            val hour = DateTimeUtil.timeFromMillis(s.startedAt).hour
            val idx = hourToBucketIndex(hour)
            total[idx]++
            if (s.completed) {
                completed[idx]++
                mins[idx] += (s.effectiveSeconds / 60).coerceAtLeast(1)
            }
        }

        val buckets = GOLDEN_BUCKETS_META.map { (idx, label, range) ->
            val rate = if (total[idx] > 0) ((completed[idx] * 100f) / total[idx]).roundToInt() else 0
            GoldenHourBucket(
                index = idx,
                label = label,
                rangeLabel = range,
                completedMinutes = mins[idx],
                totalSessions = total[idx],
                completedSessions = completed[idx],
                completionRatePercent = rate
            )
        }

        val best = buckets
            .filter { it.completedMinutes > 0 }
            .maxByOrNull { it.completedMinutes * (0.6f + 0.4f * (it.completionRatePercent / 100f)) }

        val summary = if (best == null) {
            "完成至少 1 轮有效专注后，系统将自动描绘你的专属高效黄金时段。"
        } else {
            "你的专注黄金时段是「${best.label} ${best.rangeLabel}」，累计有效 ${best.completedMinutes} 分钟（完播率 ${best.completionRatePercent}%）。建议把最难的今日主线安排在这个窗口！"
        }

        return GoldenHoursProfile(
            buckets = buckets,
            bestBucket = best,
            totalSessions = valid.size,
            summaryText = summary
        )
    }

    fun computeWeeklyReviewLetter(
        tasks: List<TaskEntity>,
        focusSessions: List<FocusSessionEntity>,
        habitLogs: List<HabitLogEntity>,
        shieldDatesCsv: String,
        abortReasonsJson: String,
        weekStartDay: Int,
        today: DateYmd = DateTimeUtil.today(),
        habits: List<HabitEntity>? = null,
        completedRecords: List<CompletedTaskRecordEntity> = emptyList()
    ): WeeklyReviewLetter {
        val thisWeekStart = DateTimeUtil.startOfWeek(today, weekStartDay)
        val thisWeekEnd = thisWeekStart.plusDays(6)
        val lastWeekStart = thisWeekStart.plusDays(-7)
        val lastWeekEnd = thisWeekStart.plusDays(-1)

        val thisStartMs = thisWeekStart.toStartOfDayMillis()
        val thisEndMs = thisWeekEnd.toEndOfDayMillis()
        val lastStartMs = lastWeekStart.toStartOfDayMillis()
        val lastEndMs = lastWeekEnd.toEndOfDayMillis()

        val mergedDone = CompletedTaskLedger.mergeCompletedTasks(tasks, completedRecords)
        val thisTasks = mergedDone.filter { it.completedAt != null && it.completedAt in thisStartMs..thisEndMs }
        val lastTasksCount = mergedDone.count { it.completedAt != null && it.completedAt in lastStartMs..lastEndMs }

        val thisWeekFocus = focusSessions.filter {
            it.completed && it.effectiveSeconds >= FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS && it.finishedAt in thisStartMs..thisEndMs
        }
        val thisFocusMins = thisWeekFocus.sumOf { it.effectiveSeconds } / 60
        val lastFocusMins = focusSessions.filter {
            it.completed && it.effectiveSeconds >= FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS && it.finishedAt in lastStartMs..lastEndMs
        }.sumOf { it.effectiveSeconds } / 60

        val focusDelta = if (lastFocusMins > 0) {
            (((thisFocusMins - lastFocusMins) * 100f) / lastFocusMins).roundToInt()
        } else null

        val thisWeekIsos = (0..6).map { thisWeekStart.plusDays(it).toIsoString() }.toSet()
        val completedHabitLogs = HabitStatsEngine.completedLogs(habitLogs, habits)
        val thisHabits = completedHabitLogs.count { it.dateIso in thisWeekIsos }

        // Active discipline days this week
        val shieldDates = MotivationEngine.parseShieldDates(shieldDatesCsv)
        val activeDays = HashSet<String>()
        thisTasks.forEach { it.completedAt?.let { ms -> activeDays.add(DateTimeUtil.fromMillis(ms).toIsoString()) } }
        thisWeekFocus
            .groupBy { DateTimeUtil.fromMillis(it.finishedAt).toIsoString() }
            .filterValues { list -> list.sumOf { it.effectiveSeconds } >= 15 * 60 }
            .keys.forEach { activeDays.add(it) }
        completedHabitLogs.filter { it.dateIso in thisWeekIsos }
            .forEach { activeDays.add(it.dateIso) }
        shieldDates.filter { it in thisWeekIsos }.forEach { activeDays.add(it) }

        val topTag = thisTasks
            .flatMap { it.tagsCsv.split(",") }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key

        val abortSummary = MotivationEngine.analyzeAbortReasons(abortReasonsJson)
        val topAbort = abortSummary.items.firstOrNull()?.reason
        val golden = computeGoldenHoursProfile(focusSessions).bestBucket
        val goldenLabel = golden?.let { "${it.label}（${it.rangeLabel}）" }

        val headline = when {
            activeDays.size >= 6 -> "稳健领跑的一周！自律节奏已成型"
            activeDays.size >= 4 -> "扎实推进的一周，保持这份惯性"
            thisTasks.isNotEmpty() || thisFocusMins > 0 -> "每一步推进都算数，下周继续轻装上阵"
            else -> "全新的一周正在开启，先挑 1 件小事点亮今天"
        }

        val deltaText = when {
            focusDelta != null && focusDelta > 0 -> "，较上周提升 $focusDelta%"
            focusDelta != null && focusDelta < 0 -> "，较上周回落 ${-focusDelta}%"
            lastFocusMins == 0 && thisFocusMins > 0 -> "，开启了新的专注势能"
            else -> ""
        }
        val tagSentence = if (topTag != null) "「#$topTag」是你本周投入最多的核心主题。" else ""
        val body = "本周共点亮 ${activeDays.size}/7 个自律日，完成 ${thisTasks.size} 项任务、累计专注 ${thisFocusMins} 分钟$deltaText，习惯打卡 $thisHabits 次。$tagSentence"

        val tip = when {
            topAbort != null && (topAbort.contains("手机") || topAbort.contains("走神")) ->
                "下周建议：开启「专注应用屏蔽」，把手机干扰挡在黄金时段之外。"
            topAbort != null && (topAbort.contains("太难") || topAbort.contains("卡住")) ->
                "下周建议：遇到大任务先用「最小第一步」拆出 2 分钟起手动作，再用 5 分钟启动器破冰。"
            goldenLabel != null ->
                "下周建议：每天在 $goldenLabel 优先攻克「今日 3 件最关键」，效率最高。"
            else ->
                "下周建议：每天早上花 30 秒选定今日主线，并把第一件事直接排入日历空闲时段。"
        }

        return WeeklyReviewLetter(
            weekRangeLabel = "${thisWeekStart.month}/${thisWeekStart.day} – ${thisWeekEnd.month}/${thisWeekEnd.day}",
            thisWeekTasksDone = thisTasks.size,
            lastWeekTasksDone = lastTasksCount,
            thisWeekFocusMinutes = thisFocusMins,
            lastWeekFocusMinutes = lastFocusMins,
            focusDeltaPercent = focusDelta,
            thisWeekHabitsChecked = thisHabits,
            activeDisciplineDays = activeDays.size,
            topTag = topTag,
            topAbortReason = topAbort,
            goldenWindowLabel = goldenLabel,
            headline = headline,
            bodyParagraph = body,
            nextWeekTip = tip
        )
    }
}
