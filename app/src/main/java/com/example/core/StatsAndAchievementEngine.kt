package com.example.core

import androidx.compose.runtime.Immutable
import com.example.data.local.AchievementLockEntity
import com.example.data.local.CompletedTaskRecordEntity
import com.example.data.local.FocusSessionEntity
import com.example.data.local.HabitEntity
import com.example.data.local.HabitFreezeEntity
import com.example.data.local.HabitLogEntity
import com.example.data.local.SubtaskEntity
import com.example.data.local.TaskEntity
import com.example.data.local.TaskStatus

enum class StatsPeriodGranularity(val label: String) {
    DAY("日"),
    WEEK("周"),
    MONTH("月"),
    YEAR("年")
}

@Immutable
data class StatsDateRange(
    val granularity: StatsPeriodGranularity,
    val startDate: DateYmd,
    val endDate: DateYmd,
    val label: String,
    val rangeSubLabel: String,
    val isCurrentPeriod: Boolean
)

@Immutable
data class StatsPeriodSnapshot(
    val range: StatsDateRange,
    val createdTasks: Int,
    val completedTasks: Int,
    val completionRatePercent: Int?,
    val focusTotalMinutes: Int,
    val focusGoalMinutes: Int,
    val focusExcludedMinutes: Int,
    val focusPomodoros: Int,
    val focusSessionsCount: Int,
    val focusActiveDays: Int,
    val habitCheckIns: Int,
    val habitActiveDays: Int
)

@Immutable
data class BadgeItem(
    val key: String,
    val title: String,
    val subtitle: String,
    val isUnlocked: Boolean,
    val unlockedAt: Long?,
    val category: AchievementCategory = AchievementCategory.LONG_TERM,
    val currentProgress: Int = if (isUnlocked) 1 else 0,
    val targetProgress: Int = 1,
    val unitLabel: String = "",
    val blessingMessage: String = ""
) {
    val progressFraction: Float
        get() = if (targetProgress <= 0) 1f else (currentProgress.toFloat() / targetProgress).coerceIn(0f, 1f)
}

data class AnnualReportStats(
    val year: Int,
    val createdTasks: Int,
    val completedTasks: Int,
    val completionRatePercent: Int?, // null if created == 0
    val busiestMonth: Int?,          // 1..12
    val busiestMonthCount: Int,
    val focusDays: Int,
    val focusPomodoros: Int,
    val focusMinutes: Int
)

data class WeeklyFocusDayPoint(
    val date: DateYmd,
    val dayOfWeekLabel: String,
    val minutes: Int,
    val pomodoros: Int,
    val isToday: Boolean,
    val isFuture: Boolean,
    val goalMinutes: Int = minutes
)

data class WeeklyFocusTrend(
    val weekStart: DateYmd,
    val weekEnd: DateYmd,
    val days: List<WeeklyFocusDayPoint>,
    val totalMinutes: Int,
    val averageMinutes: Int,
    val peakDay: WeeklyFocusDayPoint?,
    val activeDays: Int
)

data class OverallStatsSnapshot(
    val totalTasks: Int,
    val completedTasks: Int,
    val completionRatePercent: Int?,
    val weekCreatedTasks: Int,
    val weekCompletedTasks: Int,
    val monthCreatedTasks: Int,
    val monthCompletedTasks: Int,
    val focus7DaysPomodoros: Int,
    val focus7DaysMinutes: Int,
    val focus7DaysCoverage: Int,
    val focusWeekPomodoros: Int,
    val todayFocusMinutes: Int,
    val todayTotalFocusMinutes: Int = todayFocusMinutes,
    val todayFocusPomodoros: Int,
    val activeHabitsCount: Int,
    val todayCheckedHabitsCount: Int,
    val longestHabitStreak: Int,
    val cumulativeHabitCheckIns: Int, // Includes archived habits per confirmed rule
    val badges: List<BadgeItem>,
    val milestoneBlessings: List<AchievementMilestoneBlessing> = emptyList()
)

object StatsAndAchievementEngine {
    const val BADGE_FIRST_TASK = "first_task"
    const val BADGE_100_TASKS = "hundred_tasks"
    const val BADGE_WEEK_10_TASKS = "week_ten_tasks"
    const val BADGE_FIRST_POMO = "week_first_pomo"
    const val BADGE_WEEK_25_POMOS = "week_25_pomos"
    const val BADGE_SEVEN_DAY_FOCUS = "seven_day_focus"
    const val BADGE_100_HABITS = "hundred_habits"

    fun computeOverall(
        tasks: List<TaskEntity>,
        focusSessions: List<FocusSessionEntity>,
        habits: List<HabitEntity>,
        habitLogs: List<HabitLogEntity>,
        habitFreezes: List<HabitFreezeEntity>,
        locks: List<AchievementLockEntity>,
        weekStartDay: Int,
        today: DateYmd = DateTimeUtil.today(),
        excludedGoalTaskIds: Set<Long> = emptySet(),
        excludedGoalKeywords: Set<String> = emptySet(),
        dailyFocusGoalMinutes: Int = 60,
        completedRecords: List<CompletedTaskRecordEntity> = emptyList(),
        subtasksById: Map<Long, SubtaskEntity> = emptyMap(),
        prebuiltIndex: AchievementEngine.DailyActivityIndex? = null
    ): OverallStatsSnapshot {
        // Confirmed rule: Notes do NOT count in task statistics; completed tasks stay counted even after trashing/deletion
        val nonNoteActive = tasks.filter {
            !it.isNote && it.status != TaskStatus.TRASHED && it.status != TaskStatus.PURGED_HIDDEN
        }
        val mergedDone = CompletedTaskLedger.mergeCompletedTasks(tasks, completedRecords)
        val mergedDoneIds = mergedDone.map { it.id }.toSet()
        val allCountedTasks = buildList(nonNoteActive.size + mergedDone.size) {
            addAll(mergedDone)
            nonNoteActive.forEach { if (it.id !in mergedDoneIds) add(it) }
        }
        val totalTasks = allCountedTasks.size
        val completedTasks = mergedDone.size
        val completionRate = if (totalTasks == 0) null else ((completedTasks * 100) / totalTasks).coerceIn(0, 100)

        val weekStart = DateTimeUtil.startOfWeek(today, weekStartDay)
        val weekStartMs = weekStart.toStartOfDayMillis()
        val weekEndMs = weekStart.plusDays(6).toEndOfDayMillis()
        val monthStartMs = DateYmd(today.year, today.month, 1).toStartOfDayMillis()
        val monthEndMs = DateYmd(today.year, today.month, DateTimeUtil.daysInMonth(today.year, today.month)).toEndOfDayMillis()

        val weekCreated = allCountedTasks.count {
            !CompletedTaskLedger.isRecurringOccurrenceRecordId(it.id) && it.createdAt in weekStartMs..weekEndMs
        }
        val weekCompleted = mergedDone.count { it.completedAt != null && it.completedAt in weekStartMs..weekEndMs }
        val monthCreated = allCountedTasks.count {
            !CompletedTaskLedger.isRecurringOccurrenceRecordId(it.id) && it.createdAt in monthStartMs..monthEndMs
        }
        val monthCompleted = mergedDone.count { it.completedAt != null && it.completedAt in monthStartMs..monthEndMs }

        // Focus stats (valid completed sessions >= 60s only, aligned with wallet & journal)
        val completedFocus = focusSessions.filter {
            it.completed && it.effectiveSeconds >= FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS
        }
        val sevenDaysStartMs = today.plusDays(-6).toStartOfDayMillis()
        val todayEndMs = today.toEndOfDayMillis()
        val todayStartMs = today.toStartOfDayMillis()

        val last7Sessions = completedFocus.filter { it.finishedAt in sevenDaysStartMs..todayEndMs }
        val focus7Pomos = last7Sessions.count { it.mode == 0 }
        val focus7Minutes = last7Sessions.sumOf { it.effectiveSeconds } / 60
        val focus7DaysSet = last7Sessions.map { DateTimeUtil.fromMillis(it.finishedAt) }.toSet()

        val weekSessions = completedFocus.filter { it.finishedAt in weekStartMs..weekEndMs }
        val focusWeekPomos = weekSessions.count { it.mode == 0 }

        val todaySessions = completedFocus.filter { it.finishedAt in todayStartMs..todayEndMs }
        val tasksById = if (excludedGoalKeywords.isNotEmpty()) tasks.associateBy { it.id } else emptyMap()
        val completedRecordsById = if (excludedGoalKeywords.isNotEmpty()) completedRecords.associateBy { it.taskId } else emptyMap()
        val todayGoalBreakdown = FocusGoalFilter.computeDayGoalBreakdown(
            sessions = todaySessions,
            date = today,
            excludedTaskIds = excludedGoalTaskIds,
            excludedKeywords = excludedGoalKeywords,
            tasksById = tasksById,
            subtasksById = subtasksById,
            completedRecordsById = completedRecordsById
        )
        val todayFocusMinutes = todayGoalBreakdown.goalMinutes
        val todayTotalFocusMinutes = todayGoalBreakdown.totalMinutes
        val todayFocusPomos = todaySessions.count { it.mode == 0 }

        // Habit stats: exclude trashed habits; active count excludes archived; cumulative check-ins INCLUDE archived habits (confirmed rule)
        val nonTrashedHabits = habits.filter { !it.isTrashed }
        val activeHabits = nonTrashedHabits.filter { !it.isArchived }
        val logsByHabit = habitLogs.groupBy { it.habitId }
        val freezesByHabit = habitFreezes.groupBy { it.habitId }
        var todayChecked = 0
        var maxLongestStreak = 0
        var cumulativeHabitCheckIns = 0
        nonTrashedHabits.forEach { h ->
            val st = HabitStatsEngine.computeStats(
                habit = h,
                logs = logsByHabit[h.id].orEmpty(),
                freezes = freezesByHabit[h.id].orEmpty(),
                today = today
            )
            if (!h.isArchived && st.isTodayChecked) todayChecked++
            if (st.longestStreak > maxLongestStreak) maxLongestStreak = st.longestStreak
            cumulativeHabitCheckIns += st.totalCheckIns
        }

        val badges = AchievementEngine.computeAllBadges(
            tasks = tasks,
            focusSessions = focusSessions,
            habits = habits,
            habitLogs = habitLogs,
            locks = locks,
            weekStartDay = weekStartDay,
            today = today,
            dailyFocusGoalMinutes = dailyFocusGoalMinutes,
            excludedGoalTaskIds = excludedGoalTaskIds,
            excludedGoalKeywords = excludedGoalKeywords,
            completedTasksLifetime = completedTasks,
            focus7DaysCoverage = focus7DaysSet.size,
            longestHabitStreak = maxLongestStreak,
            cumulativeHabitCheckIns = cumulativeHabitCheckIns,
            completedRecords = completedRecords,
            subtasksById = subtasksById,
            habitFreezes = habitFreezes,
            prebuiltIndex = prebuiltIndex
        )
        val milestoneBlessings = AchievementEngine.computeMilestoneBlessings(
            badges = badges,
            locks = locks
        )

        return OverallStatsSnapshot(
            totalTasks = totalTasks,
            completedTasks = completedTasks,
            completionRatePercent = completionRate,
            weekCreatedTasks = weekCreated,
            weekCompletedTasks = weekCompleted,
            monthCreatedTasks = monthCreated,
            monthCompletedTasks = monthCompleted,
            focus7DaysPomodoros = focus7Pomos,
            focus7DaysMinutes = focus7Minutes,
            focus7DaysCoverage = focus7DaysSet.size,
            focusWeekPomodoros = focusWeekPomos,
            todayFocusMinutes = todayFocusMinutes,
            todayTotalFocusMinutes = todayTotalFocusMinutes,
            todayFocusPomodoros = todayFocusPomos,
            activeHabitsCount = activeHabits.size,
            todayCheckedHabitsCount = todayChecked,
            longestHabitStreak = maxLongestStreak,
            cumulativeHabitCheckIns = cumulativeHabitCheckIns,
            badges = badges,
            milestoneBlessings = milestoneBlessings
        )
    }

    fun computeAnnualReport(
        year: Int,
        tasks: List<TaskEntity>,
        focusSessions: List<FocusSessionEntity>,
        completedRecords: List<CompletedTaskRecordEntity> = emptyList()
    ): AnnualReportStats {
        val yearStart = DateYmd(year, 1, 1).toStartOfDayMillis()
        val yearEnd = DateYmd(year, 12, 31).toEndOfDayMillis()
        val nonNote = tasks.filter {
            !it.isNote && it.status != TaskStatus.TRASHED && it.status != TaskStatus.PURGED_HIDDEN
        }
        val mergedDone = CompletedTaskLedger.mergeCompletedTasks(tasks, completedRecords)
        val mergedDoneIds = mergedDone.map { it.id }.toSet()
        val allCounted = buildList(nonNote.size + mergedDone.size) {
            addAll(mergedDone)
            nonNote.forEach { if (it.id !in mergedDoneIds) add(it) }
        }

        val created = allCounted.count {
            !CompletedTaskLedger.isRecurringOccurrenceRecordId(it.id) && it.createdAt in yearStart..yearEnd
        }
        val completedList = mergedDone.filter { it.completedAt != null && it.completedAt in yearStart..yearEnd }
        val completedCount = completedList.size
        val rate = if (created == 0) {
            if (completedCount > 0) 100 else null
        } else {
            ((completedCount * 100) / created).coerceIn(0, 100)
        }

        val byMonth = completedList.groupingBy { DateTimeUtil.fromMillis(it.completedAt!!).month }.eachCount()
        val busiest = byMonth.entries.sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key }).firstOrNull()

        val yearFocus = focusSessions.filter {
            it.completed && it.effectiveSeconds >= FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS && it.finishedAt in yearStart..yearEnd
        }
        val focusDays = yearFocus.map { DateTimeUtil.fromMillis(it.finishedAt) }.toSet().size
        val focusPomos = yearFocus.count { it.mode == 0 }
        val focusMinutes = yearFocus.sumOf { it.effectiveSeconds } / 60

        return AnnualReportStats(
            year = year,
            createdTasks = created,
            completedTasks = completedCount,
            completionRatePercent = rate,
            busiestMonth = busiest?.key,
            busiestMonthCount = busiest?.value ?: 0,
            focusDays = focusDays,
            focusPomodoros = focusPomos,
            focusMinutes = focusMinutes
        )
    }

    fun computeWeeklyFocusTrend(
        focusSessions: List<FocusSessionEntity>,
        weekStartDay: Int,
        weekOffset: Int = 0,
        today: DateYmd = DateTimeUtil.today(),
        excludedTaskIds: Set<Long> = emptySet(),
        excludedKeywords: Set<String> = emptySet(),
        tasksById: Map<Long, TaskEntity> = emptyMap(),
        subtasksById: Map<Long, SubtaskEntity> = emptyMap(),
        completedRecordsById: Map<Long, CompletedTaskRecordEntity> = emptyMap()
    ): WeeklyFocusTrend {
        val currentWeekStart = DateTimeUtil.startOfWeek(today, weekStartDay)
        val weekStart = currentWeekStart.plusDays(weekOffset * 7)
        val weekEnd = weekStart.plusDays(6)
        val weekStartMs = weekStart.toStartOfDayMillis()
        val weekEndMs = weekEnd.toEndOfDayMillis()

        val completedInWeek = focusSessions.filter {
            it.completed && it.effectiveSeconds >= FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS && it.finishedAt in weekStartMs..weekEndMs
        }
        val byDate = completedInWeek.groupBy { DateTimeUtil.fromMillis(it.finishedAt) }

        val days = (0 until 7).map { idx ->
            val d = weekStart.plusDays(idx)
            val daySessions = byDate[d].orEmpty()
            val mins = daySessions.sumOf { it.effectiveSeconds } / 60
            val goalMins = daySessions
                .filterNot {
                    FocusGoalFilter.isExcludedFromDailyGoal(
                        session = it,
                        excludedTaskIds = excludedTaskIds,
                        excludedKeywords = excludedKeywords,
                        tasksById = tasksById,
                        subtasksById = subtasksById,
                        completedRecordsById = completedRecordsById
                    )
                }
                .sumOf { it.effectiveSeconds } / 60
            val pomos = daySessions.count { it.mode == 0 }
            WeeklyFocusDayPoint(
                date = d,
                dayOfWeekLabel = "周${d.dayOfWeekShortCn()}",
                minutes = mins,
                pomodoros = pomos,
                isToday = d == today,
                isFuture = d > today,
                goalMinutes = goalMins
            )
        }

        val totalMinutes = days.sumOf { it.minutes }
        val elapsedDaysCount = days.count { !it.isFuture }.coerceAtLeast(1)
        val averageMinutes = totalMinutes / elapsedDaysCount
        val peakDay = days.filter { it.minutes > 0 }.maxByOrNull { it.minutes }
        val activeDays = days.count { it.minutes > 0 }

        return WeeklyFocusTrend(
            weekStart = weekStart,
            weekEnd = weekEnd,
            days = days,
            totalMinutes = totalMinutes,
            averageMinutes = averageMinutes,
            peakDay = peakDay,
            activeDays = activeDays
        )
    }

    /**
     * Resolves a concrete [StatsDateRange] for Day / Week / Month / Year granularity with a relative
     * [offset] (0 = current period, -1 = previous period, etc.).
     */
    fun resolveDateRange(
        granularity: StatsPeriodGranularity,
        offset: Int,
        weekStartDay: Int,
        today: DateYmd = DateTimeUtil.today()
    ): StatsDateRange {
        val safeOffset = offset.coerceAtMost(0)
        return when (granularity) {
            StatsPeriodGranularity.DAY -> {
                val d = today.plusDays(safeOffset)
                val label = when (safeOffset) {
                    0 -> "今天"
                    -1 -> "昨天"
                    -2 -> "前天"
                    else -> if (d.year == today.year) "${d.month}月${d.day}日" else "${d.year}/${d.month}/${d.day}"
                }
                StatsDateRange(
                    granularity = granularity,
                    startDate = d,
                    endDate = d,
                    label = label,
                    rangeSubLabel = "${d.year}年${d.month}月${d.day}日 ${DateTimeUtil.weekdayFullCn(d.dayOfWeekIso())}",
                    isCurrentPeriod = safeOffset == 0
                )
            }
            StatsPeriodGranularity.WEEK -> {
                val ws = DateTimeUtil.startOfWeek(today, weekStartDay).plusDays(safeOffset * 7)
                val we = ws.plusDays(6)
                val label = when (safeOffset) {
                    0 -> "本周"
                    -1 -> "上周"
                    else -> "${ws.toMmDd()} ~ ${we.toMmDd()}"
                }
                StatsDateRange(
                    granularity = granularity,
                    startDate = ws,
                    endDate = we,
                    label = label,
                    rangeSubLabel = "${ws.year}年 ${ws.toMmDd()} 至 ${we.toMmDd()}",
                    isCurrentPeriod = safeOffset == 0
                )
            }
            StatsPeriodGranularity.MONTH -> {
                val anchor = DateYmd(today.year, today.month, 1).plusMonths(safeOffset)
                val lastDay = DateTimeUtil.daysInMonth(anchor.year, anchor.month)
                val end = DateYmd(anchor.year, anchor.month, lastDay)
                val label = when (safeOffset) {
                    0 -> "本月"
                    -1 -> "上月"
                    else -> "${anchor.year}年${anchor.month}月"
                }
                StatsDateRange(
                    granularity = granularity,
                    startDate = anchor,
                    endDate = end,
                    label = label,
                    rangeSubLabel = "${anchor.year}年${anchor.month}月（1日 – ${lastDay}日）",
                    isCurrentPeriod = safeOffset == 0
                )
            }
            StatsPeriodGranularity.YEAR -> {
                val year = (today.year + safeOffset).coerceAtLeast(2000)
                val start = DateYmd(year, 1, 1)
                val end = DateYmd(year, 12, 31)
                val label = when (safeOffset) {
                    0 -> "今年"
                    -1 -> "去年"
                    else -> "${year}年"
                }
                StatsDateRange(
                    granularity = granularity,
                    startDate = start,
                    endDate = end,
                    label = label,
                    rangeSubLabel = "${year}年全年（1月1日 – 12月31日）",
                    isCurrentPeriod = safeOffset == 0
                )
            }
        }
    }

    /**
     * Computes exact task, focus (including goal vs excluded breakdown), and habit metrics
     * strictly within the selected [range].
     */
    fun computePeriodSnapshot(
        range: StatsDateRange,
        tasks: List<TaskEntity>,
        focusSessions: List<FocusSessionEntity>,
        habitLogs: List<HabitLogEntity>,
        excludedGoalTaskIds: Set<Long> = emptySet(),
        excludedGoalKeywords: Set<String> = emptySet(),
        habits: List<HabitEntity>? = null,
        completedRecords: List<CompletedTaskRecordEntity> = emptyList(),
        subtasksById: Map<Long, SubtaskEntity> = emptyMap()
    ): StatsPeriodSnapshot {
        val startMs = range.startDate.toStartOfDayMillis()
        val endMs = range.endDate.toEndOfDayMillis()

        val nonNoteTasks = tasks.filter {
            !it.isNote && it.status != TaskStatus.TRASHED && it.status != TaskStatus.PURGED_HIDDEN
        }
        val mergedDone = CompletedTaskLedger.mergeCompletedTasks(tasks, completedRecords)
        val mergedDoneIds = mergedDone.map { it.id }.toSet()
        val allCounted = buildList(nonNoteTasks.size + mergedDone.size) {
            addAll(mergedDone)
            nonNoteTasks.forEach { if (it.id !in mergedDoneIds) add(it) }
        }
        val createdTasks = allCounted.count {
            !CompletedTaskLedger.isRecurringOccurrenceRecordId(it.id) && it.createdAt in startMs..endMs
        }
        val completedTasks = mergedDone.count { it.completedAt != null && it.completedAt in startMs..endMs }
        val rate = if (createdTasks == 0) {
            if (completedTasks > 0) 100 else null
        } else {
            ((completedTasks * 100) / createdTasks).coerceIn(0, 100)
        }

        val tasksById = if (excludedGoalKeywords.isNotEmpty()) tasks.associateBy { it.id } else emptyMap()
        val completedRecordsById = if (excludedGoalKeywords.isNotEmpty()) completedRecords.associateBy { it.taskId } else emptyMap()
        val periodFocus = focusSessions.filter {
            it.completed && it.effectiveSeconds >= FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS && it.finishedAt in startMs..endMs
        }
        var goalSecs = 0
        var excludedSecs = 0
        periodFocus.forEach { s ->
            val secs = s.effectiveSeconds.coerceAtLeast(0)
            if (FocusGoalFilter.isExcludedFromDailyGoal(s, excludedGoalTaskIds, excludedGoalKeywords, tasksById, subtasksById, completedRecordsById)) {
                excludedSecs += secs
            } else {
                goalSecs += secs
            }
        }
        val totalSecs = goalSecs + excludedSecs
        val focusPomos = periodFocus.count { it.mode == 0 }
        val focusActiveDays = periodFocus.map { DateTimeUtil.fromMillis(it.finishedAt) }.toSet().size

        val startIso = range.startDate.toIsoString()
        val endIso = range.endDate.toIsoString()
        val periodLogs = HabitStatsEngine.completedLogs(habitLogs, habits)
            .filter { it.dateIso in startIso..endIso }
        val habitActiveDays = periodLogs.map { it.dateIso }.toSet().size

        return StatsPeriodSnapshot(
            range = range,
            createdTasks = createdTasks,
            completedTasks = completedTasks,
            completionRatePercent = rate,
            focusTotalMinutes = totalSecs / 60,
            focusGoalMinutes = goalSecs / 60,
            focusExcludedMinutes = excludedSecs / 60,
            focusPomodoros = focusPomos,
            focusSessionsCount = periodFocus.size,
            focusActiveDays = focusActiveDays,
            habitCheckIns = periodLogs.size,
            habitActiveDays = habitActiveDays
        )
    }
}
