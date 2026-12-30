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

enum class AchievementCategory(val label: String, val shortLabel: String) {
    LONG_TERM("长期积累", "长期"),
    DAILY("每日成就", "每日"),
    WEEKLY("每周成就", "每周"),
    MONTHLY("每月成就", "每月"),
    YEARLY("年度成就", "年度"),
    STREAK("连续完成", "连续")
}

enum class BlessingKind {
    LONG_TERM_STAGE,
    ALL_ACHIEVEMENTS
}

enum class CelebrationTier {
    STANDARD,
    STAGE_BLESSING,
    GRAND_BLESSING
}

@Immutable
data class AchievementMilestoneBlessing(
    val key: String,
    val kind: BlessingKind,
    val stageLabel: String,
    val title: String,
    val message: String,
    val requiredUnlockedCount: Int,
    val totalCount: Int,
    val currentUnlockedCount: Int,
    val isUnlocked: Boolean,
    val unlockedAt: Long?
) {
    val progressFraction: Float
        get() = if (requiredUnlockedCount <= 0) 1f
        else (currentUnlockedCount.toFloat() / requiredUnlockedCount).coerceIn(0f, 1f)
}

@Immutable
data class AchievementCelebrationEvent(
    val eventId: Long = System.nanoTime(),
    val key: String,
    val tier: CelebrationTier,
    val badgeLabel: String,
    val title: String,
    val message: String,
    val rewardText: String? = null,
    val extraUnlockedCount: Int = 0
)

@Immutable
data class PeriodAchievementItem(
    val key: String,
    val title: String,
    val subtitle: String,
    val category: AchievementCategory,
    val currentValue: Int,
    val targetValue: Int,
    val unitLabel: String,
    val isCompleted: Boolean
) {
    val progressFraction: Float
        get() = if (targetValue <= 0) 1f else (currentValue.toFloat() / targetValue).coerceIn(0f, 1f)
}

@Immutable
data class NestedAchievementRow(
    val key: String,
    val title: String,
    val subtitle: String,
    val sourceCategory: AchievementCategory,
    val completedUnits: Int,
    val totalUnits: Int,
    val unitName: String,
    val slotHits: List<Boolean> = emptyList(),
    val slotLabels: List<String> = emptyList()
) {
    val progressFraction: Float
        get() = if (totalUnits <= 0) 0f else (completedUnits.toFloat() / totalUnits).coerceIn(0f, 1f)
}

@Immutable
data class NestedAchievementGroup(
    val groupTitle: String,
    val sourceCategory: AchievementCategory,
    val unitName: String,
    val totalCompletions: Int,
    val maxPossibleCompletions: Int,
    val rows: List<NestedAchievementRow>
)

@Immutable
data class PeriodAchievementReport(
    val range: StatsDateRange,
    val primaryCategory: AchievementCategory,
    val primaryItems: List<PeriodAchievementItem>,
    val nestedGroups: List<NestedAchievementGroup>
) {
    val primaryCompletedCount: Int get() = primaryItems.count { it.isCompleted }
    val primaryTotalCount: Int get() = primaryItems.size
}

/**
 * Result of running achievement unlock evaluation on a user action.
 */
data class AchievementEvaluationResult(
    val newLockKeys: List<String>,
    val celebrations: List<AchievementCelebrationEvent>
)

object AchievementEngine {
    // Prefix conventions stored in AchievementLockEntity (zero DB migration required)
    const val PERIOD_LOCK_PREFIX = "period:"
    const val BLESSING_LOCK_PREFIX = "blessing:"

    // Daily keys
    const val BADGE_DAILY_FIRST_TASK = "daily_first_task"
    const val BADGE_DAILY_3_TASKS = "daily_3_tasks"
    const val BADGE_DAILY_5_TASKS = "daily_5_tasks"
    const val BADGE_DAILY_FOCUS_GOAL = "daily_focus_goal"
    const val BADGE_DAILY_2_POMOS = "daily_2_pomos"
    const val BADGE_DAILY_HABIT_ALL = "daily_habit_all"

    // Weekly keys (preserving legacy 3 keys)
    const val BADGE_WEEK_10_TASKS = StatsAndAchievementEngine.BADGE_WEEK_10_TASKS
    const val BADGE_FIRST_POMO = StatsAndAchievementEngine.BADGE_FIRST_POMO
    const val BADGE_WEEK_25_POMOS = StatsAndAchievementEngine.BADGE_WEEK_25_POMOS
    const val BADGE_WEEK_FOCUS_300M = "week_focus_300m"
    const val BADGE_WEEK_5_ACTIVE_DAYS = "week_5_active_days"
    const val BADGE_WEEK_14_HABITS = "week_14_habits"

    // Monthly keys
    const val BADGE_MONTH_30_TASKS = "month_30_tasks"
    const val BADGE_MONTH_60_TASKS = "month_60_tasks"
    const val BADGE_MONTH_FOCUS_20H = "month_focus_20h"
    const val BADGE_MONTH_20_ACTIVE_DAYS = "month_20_active_days"
    const val BADGE_MONTH_50_HABITS = "month_50_habits"

    // Yearly keys
    const val BADGE_YEAR_100_TASKS = "year_100_tasks"
    const val BADGE_YEAR_365_TASKS = "year_365_tasks"
    const val BADGE_YEAR_FOCUS_100H = "year_focus_100h"
    const val BADGE_YEAR_150_ACTIVE_DAYS = "year_150_active_days"
    const val BADGE_YEAR_300_HABITS = "year_300_habits"

    // Streak keys (preserving legacy BADGE_SEVEN_DAY_FOCUS)
    const val BADGE_SEVEN_DAY_FOCUS = StatsAndAchievementEngine.BADGE_SEVEN_DAY_FOCUS
    const val BADGE_STREAK_TASK_7D = "streak_task_7d"
    const val BADGE_STREAK_TASK_30D = "streak_task_30d"
    const val BADGE_STREAK_FOCUS_14D = "streak_focus_14d"
    const val BADGE_STREAK_FOCUS_30D = "streak_focus_30d"
    const val BADGE_STREAK_HABIT_7D = "streak_habit_7d"
    const val BADGE_STREAK_HABIT_21D = "streak_habit_21d"
    const val BADGE_STREAK_HABIT_100D = "streak_habit_100d"

    // Long-term accumulation keys (preserving legacy BADGE_FIRST_TASK, BADGE_100_TASKS, BADGE_100_HABITS)
    const val BADGE_FIRST_TASK = StatsAndAchievementEngine.BADGE_FIRST_TASK
    const val BADGE_TASKS_10 = "tasks_10"
    const val BADGE_TASKS_50 = "tasks_50"
    const val BADGE_100_TASKS = StatsAndAchievementEngine.BADGE_100_TASKS
    const val BADGE_TASKS_500 = "tasks_500"
    const val BADGE_TASKS_1000 = "tasks_1000"
    const val BADGE_FOCUS_10H = "focus_10h"
    const val BADGE_FOCUS_50H = "focus_50h"
    const val BADGE_FOCUS_100H = "focus_100h"
    const val BADGE_FOCUS_500H = "focus_500h"
    const val BADGE_POMOS_100 = "pomos_100"
    const val BADGE_100_HABITS = StatsAndAchievementEngine.BADGE_100_HABITS
    const val BADGE_HABITS_500 = "habits_500"
    const val BADGE_HABITS_1000 = "habits_1000"

    // Blessing keys
    const val BLESSING_LT_25 = "lt_stage_25"
    const val BLESSING_LT_50 = "lt_stage_50"
    const val BLESSING_LT_75 = "lt_stage_75"
    const val BLESSING_LT_100 = "lt_stage_100"
    const val BLESSING_ALL_COMPLETE = "all_achievements_grand_slam"

    data class PreparsedActiveHabit(
        val id: Long,
        val createdEpochDay: Long?,
        val scheduledWeekdayMask: Int,
        val freezeStarts: LongArray,
        val freezeEnds: LongArray
    ) {
        fun isScheduledAndActiveOn(epochDay: Long, dow: Int): Boolean {
            if (createdEpochDay != null && epochDay < createdEpochDay) return false
            if ((scheduledWeekdayMask and (1 shl dow)) == 0) return false
            for (i in freezeStarts.indices) {
                if (epochDay >= freezeStarts[i] && epochDay <= freezeEnds[i]) return false
            }
            return true
        }
    }

    data class DailyActivityIndex(
        val tasksDoneByDate: Map<DateYmd, Int>,
        val focusTotalMinsByDate: Map<DateYmd, Int>,
        val focusGoalMinsByDate: Map<DateYmd, Int>,
        val focusPomosByDate: Map<DateYmd, Int>,
        val habitCheckInsByDate: Map<DateYmd, Int>,
        val checkedHabitIdsByDate: Map<DateYmd, Set<Long>>,
        val skippedHabitIdsByDate: Map<DateYmd, Set<Long>>,
        val freezesByHabitId: Map<Long, List<HabitFreezeEntity>>,
        val activeHabits: List<HabitEntity>,
        val focusActiveDates: Set<DateYmd>,
        val taskActiveDates: Set<DateYmd>,
        val allActiveDates: Set<DateYmd>,
        val preparsedActiveHabits: List<PreparsedActiveHabit> = emptyList()
    )

    fun buildActivityIndex(
        tasks: List<TaskEntity>,
        focusSessions: List<FocusSessionEntity>,
        habits: List<HabitEntity>,
        habitLogs: List<HabitLogEntity>,
        habitFreezes: List<HabitFreezeEntity> = emptyList(),
        excludedGoalTaskIds: Set<Long>,
        excludedGoalKeywords: Set<String>,
        completedRecords: List<CompletedTaskRecordEntity> = emptyList(),
        subtasksById: Map<Long, SubtaskEntity> = emptyMap()
    ): DailyActivityIndex {
        val nonNoteDoneTasks = CompletedTaskLedger.mergeCompletedTasks(tasks, completedRecords)
        val tasksDoneByDate = HashMap<DateYmd, Int>()
        nonNoteDoneTasks.forEach { t ->
            val completedAt = t.completedAt ?: return@forEach
            val d = DateTimeUtil.fromMillis(completedAt)
            tasksDoneByDate[d] = (tasksDoneByDate[d] ?: 0) + 1
        }

        val tasksById = if (excludedGoalKeywords.isNotEmpty()) tasks.associateBy { it.id } else emptyMap()
        val completedRecordsById = if (excludedGoalKeywords.isNotEmpty()) completedRecords.associateBy { it.taskId } else emptyMap()
        val focusTotalSecsByDate = HashMap<DateYmd, Int>()
        val focusGoalSecsByDate = HashMap<DateYmd, Int>()
        val focusPomosByDate = HashMap<DateYmd, Int>()
        focusSessions.forEach { s ->
            if (!s.completed || s.effectiveSeconds < FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS) return@forEach
            val d = DateTimeUtil.fromMillis(s.finishedAt)
            val secs = s.effectiveSeconds.coerceAtLeast(0)
            focusTotalSecsByDate[d] = (focusTotalSecsByDate[d] ?: 0) + secs
            if (!FocusGoalFilter.isExcludedFromDailyGoal(s, excludedGoalTaskIds, excludedGoalKeywords, tasksById, subtasksById, completedRecordsById)) {
                focusGoalSecsByDate[d] = (focusGoalSecsByDate[d] ?: 0) + secs
            }
            if (s.mode == 0) {
                focusPomosByDate[d] = (focusPomosByDate[d] ?: 0) + 1
            }
        }
        val focusTotalMinsByDate = focusTotalSecsByDate.mapValues { it.value / 60 }
        val focusGoalMinsByDate = focusGoalSecsByDate.mapValues { it.value / 60 }

        val nonTrashedHabits = habits.filter { !it.isTrashed }
        val nonTrashedById = nonTrashedHabits.associateBy { it.id }
        val activeHabits = nonTrashedHabits.filter { !it.isArchived }
        val freezesByHabitId = habitFreezes.groupBy { it.habitId }
        val preparsedActiveHabits = activeHabits.map { habit ->
            var mask = 0
            HabitStatsEngine.scheduledWeekdays(habit).forEach { dow ->
                if (dow in 1..7) mask = mask or (1 shl dow)
            }
            val freezes = freezesByHabitId[habit.id].orEmpty()
            val starts = ArrayList<Long>(freezes.size)
            val ends = ArrayList<Long>(freezes.size)
            freezes.forEach { f ->
                val fStart = DateYmd.parse(f.startDateIso) ?: return@forEach
                val fEnd = f.endDateIso?.let { DateYmd.parse(it) }
                starts.add(fStart.toEpochDay())
                ends.add(fEnd?.toEpochDay() ?: Long.MAX_VALUE)
            }
            PreparsedActiveHabit(
                id = habit.id,
                createdEpochDay = DateYmd.parse(habit.createdDateIso)?.toEpochDay(),
                scheduledWeekdayMask = mask,
                freezeStarts = starts.toLongArray(),
                freezeEnds = ends.toLongArray()
            )
        }
        val habitCheckInsByDate = HashMap<DateYmd, Int>()
        val checkedHabitIdsByDate = HashMap<DateYmd, MutableSet<Long>>()
        val skippedHabitIdsByDate = HashMap<DateYmd, MutableSet<Long>>()
        habitLogs.forEach { log ->
            val habit = nonTrashedById[log.habitId] ?: return@forEach
            val d = DateYmd.parse(log.dateIso) ?: return@forEach
            if (log.isSkipped) {
                skippedHabitIdsByDate.getOrPut(d) { HashSet() }.add(log.habitId)
                return@forEach
            }
            if (!HabitStatsEngine.isLogCompleted(habit, log)) return@forEach
            habitCheckInsByDate[d] = (habitCheckInsByDate[d] ?: 0) + 1
            checkedHabitIdsByDate.getOrPut(d) { HashSet() }.add(log.habitId)
        }

        val focusActiveDates = focusTotalSecsByDate.keys
        val taskActiveDates = tasksDoneByDate.keys
        val allActiveDates = HashSet<DateYmd>().apply {
            addAll(focusActiveDates)
            addAll(taskActiveDates)
            addAll(habitCheckInsByDate.keys)
        }

        return DailyActivityIndex(
            tasksDoneByDate = tasksDoneByDate,
            focusTotalMinsByDate = focusTotalMinsByDate,
            focusGoalMinsByDate = focusGoalMinsByDate,
            focusPomosByDate = focusPomosByDate,
            habitCheckInsByDate = habitCheckInsByDate,
            checkedHabitIdsByDate = checkedHabitIdsByDate,
            skippedHabitIdsByDate = skippedHabitIdsByDate,
            freezesByHabitId = freezesByHabitId,
            activeHabits = activeHabits,
            focusActiveDates = focusActiveDates,
            taskActiveDates = taskActiveDates,
            allActiveDates = allActiveDates,
            preparsedActiveHabits = preparsedActiveHabits
        )
    }

    private fun computeLongestConsecutiveDays(dates: Set<DateYmd>): Int {
        if (dates.isEmpty()) return 0
        val epochs = LongArray(dates.size)
        var i = 0
        for (d in dates) epochs[i++] = d.toEpochDay()
        epochs.sort()
        var longest = 1
        var current = 1
        for (j in 1 until epochs.size) {
            val diff = epochs[j] - epochs[j - 1]
            if (diff == 1L) {
                current++
                if (current > longest) longest = current
            } else if (diff > 1L) {
                current = 1
            }
        }
        return longest
    }

    private fun evaluateDailyItems(
        date: DateYmd,
        index: DailyActivityIndex,
        dailyFocusGoalMinutes: Int
    ): List<PeriodAchievementItem> {
        val tasksDone = index.tasksDoneByDate[date] ?: 0
        val goalMins = index.focusGoalMinsByDate[date] ?: 0
        val pomos = index.focusPomosByDate[date] ?: 0
        val safeGoal = dailyFocusGoalMinutes.coerceAtLeast(10)

        val skippedOnDay = index.skippedHabitIdsByDate[date].orEmpty()
        val checkedOnDay = index.checkedHabitIdsByDate[date].orEmpty()
        var habitDueCount = 0
        var habitCheckedScheduled = 0
        if (index.preparsedActiveHabits.isNotEmpty() || index.activeHabits.isEmpty()) {
            val epochDay = date.toEpochDay()
            val dow = date.dayOfWeekIso()
            for (h in index.preparsedActiveHabits) {
                if (h.id in skippedOnDay) continue
                if (!h.isScheduledAndActiveOn(epochDay, dow)) continue
                habitDueCount++
                if (h.id in checkedOnDay) habitCheckedScheduled++
            }
        } else {
            for (habit in index.activeHabits) {
                val created = DateYmd.parse(habit.createdDateIso)
                if (created != null && date < created) continue
                if (!HabitStatsEngine.isScheduledDay(habit, date)) continue
                if (habit.id in skippedOnDay) continue
                if (HabitStatsEngine.isFrozenOn(index.freezesByHabitId[habit.id].orEmpty(), date) != null) continue
                habitDueCount++
                if (habit.id in checkedOnDay) habitCheckedScheduled++
            }
        }
        if (habitDueCount == 0) {
            habitCheckedScheduled = checkedOnDay.size
        }
        val habitTarget = if (habitDueCount > 0) habitDueCount else 1
        val habitAllDone = if (habitDueCount > 0) habitCheckedScheduled >= habitDueCount else checkedOnDay.isNotEmpty()

        return listOf(
            PeriodAchievementItem(
                key = BADGE_DAILY_FIRST_TASK,
                title = "每日起步",
                subtitle = "当天完成 ≥1 项任务",
                category = AchievementCategory.DAILY,
                currentValue = tasksDone,
                targetValue = 1,
                unitLabel = "项",
                isCompleted = tasksDone >= 1
            ),
            PeriodAchievementItem(
                key = BADGE_DAILY_3_TASKS,
                title = "高效一天",
                subtitle = "当天完成 ≥3 项任务",
                category = AchievementCategory.DAILY,
                currentValue = tasksDone,
                targetValue = 3,
                unitLabel = "项",
                isCompleted = tasksDone >= 3
            ),
            PeriodAchievementItem(
                key = BADGE_DAILY_5_TASKS,
                title = "任务清道夫",
                subtitle = "当天完成 ≥5 项任务",
                category = AchievementCategory.DAILY,
                currentValue = tasksDone,
                targetValue = 5,
                unitLabel = "项",
                isCompleted = tasksDone >= 5
            ),
            PeriodAchievementItem(
                key = BADGE_DAILY_FOCUS_GOAL,
                title = "专注达标",
                subtitle = "当天专注达到每日目标（${safeGoal}分钟）",
                category = AchievementCategory.DAILY,
                currentValue = goalMins,
                targetValue = safeGoal,
                unitLabel = "分钟",
                isCompleted = goalMins >= safeGoal
            ),
            PeriodAchievementItem(
                key = BADGE_DAILY_2_POMOS,
                title = "双番茄专注",
                subtitle = "当天完成 ≥2 个番茄钟",
                category = AchievementCategory.DAILY,
                currentValue = pomos,
                targetValue = 2,
                unitLabel = "番茄",
                isCompleted = pomos >= 2
            ),
            PeriodAchievementItem(
                key = BADGE_DAILY_HABIT_ALL,
                title = "习惯全勤",
                subtitle = "当天应打卡习惯全部完成",
                category = AchievementCategory.DAILY,
                currentValue = habitCheckedScheduled,
                targetValue = habitTarget,
                unitLabel = "个",
                isCompleted = habitAllDone
            )
        )
    }

    private fun evaluateWeeklyItems(
        weekStart: DateYmd,
        index: DailyActivityIndex
    ): List<PeriodAchievementItem> {
        var tasksDone = 0
        var pomos = 0
        var focusMins = 0
        var activeDays = 0
        var habitCheckIns = 0
        for (offset in 0..6) {
            val d = weekStart.plusDays(offset)
            val t = index.tasksDoneByDate[d] ?: 0
            val p = index.focusPomosByDate[d] ?: 0
            val m = index.focusTotalMinsByDate[d] ?: 0
            val h = index.habitCheckInsByDate[d] ?: 0
            tasksDone += t
            pomos += p
            focusMins += m
            habitCheckIns += h
            if (t > 0 || m > 0 || p > 0) activeDays++
        }
        return listOf(
            PeriodAchievementItem(
                key = BADGE_WEEK_10_TASKS,
                title = "本周达人",
                subtitle = "单周完成 ≥10 项任务",
                category = AchievementCategory.WEEKLY,
                currentValue = tasksDone,
                targetValue = 10,
                unitLabel = "项",
                isCompleted = tasksDone >= 10
            ),
            PeriodAchievementItem(
                key = BADGE_FIRST_POMO,
                title = "番茄新手",
                subtitle = "单周完成 ≥1 个番茄钟",
                category = AchievementCategory.WEEKLY,
                currentValue = pomos,
                targetValue = 1,
                unitLabel = "番茄",
                isCompleted = pomos >= 1
            ),
            PeriodAchievementItem(
                key = BADGE_WEEK_25_POMOS,
                title = "专注之士",
                subtitle = "单周完成 ≥25 个番茄钟",
                category = AchievementCategory.WEEKLY,
                currentValue = pomos,
                targetValue = 25,
                unitLabel = "番茄",
                isCompleted = pomos >= 25
            ),
            PeriodAchievementItem(
                key = BADGE_WEEK_FOCUS_300M,
                title = "深度一周",
                subtitle = "单周累计专注 ≥300 分钟（5小时）",
                category = AchievementCategory.WEEKLY,
                currentValue = focusMins,
                targetValue = 300,
                unitLabel = "分钟",
                isCompleted = focusMins >= 300
            ),
            PeriodAchievementItem(
                key = BADGE_WEEK_5_ACTIVE_DAYS,
                title = "五日在线",
                subtitle = "单周至少 5 天有任务或专注记录",
                category = AchievementCategory.WEEKLY,
                currentValue = activeDays,
                targetValue = 5,
                unitLabel = "天",
                isCompleted = activeDays >= 5
            ),
            PeriodAchievementItem(
                key = BADGE_WEEK_14_HABITS,
                title = "律动一周",
                subtitle = "单周习惯累计打卡 ≥14 次",
                category = AchievementCategory.WEEKLY,
                currentValue = habitCheckIns,
                targetValue = 14,
                unitLabel = "次",
                isCompleted = habitCheckIns >= 14
            )
        )
    }

    private fun evaluateMonthlyItems(
        year: Int,
        month: Int,
        index: DailyActivityIndex
    ): List<PeriodAchievementItem> {
        val daysInM = DateTimeUtil.daysInMonth(year, month)
        var tasksDone = 0
        var focusMins = 0
        var activeDays = 0
        var habitCheckIns = 0
        for (day in 1..daysInM) {
            val d = DateYmd(year, month, day)
            tasksDone += index.tasksDoneByDate[d] ?: 0
            focusMins += index.focusTotalMinsByDate[d] ?: 0
            val h = index.habitCheckInsByDate[d] ?: 0
            habitCheckIns += h
            if ((index.focusTotalMinsByDate[d] ?: 0) > 0 || h > 0 || (index.tasksDoneByDate[d] ?: 0) > 0) {
                activeDays++
            }
        }
        return listOf(
            PeriodAchievementItem(
                key = BADGE_MONTH_30_TASKS,
                title = "月度收官",
                subtitle = "单月完成 ≥30 项任务",
                category = AchievementCategory.MONTHLY,
                currentValue = tasksDone,
                targetValue = 30,
                unitLabel = "项",
                isCompleted = tasksDone >= 30
            ),
            PeriodAchievementItem(
                key = BADGE_MONTH_60_TASKS,
                title = "月度高产",
                subtitle = "单月完成 ≥60 项任务",
                category = AchievementCategory.MONTHLY,
                currentValue = tasksDone,
                targetValue = 60,
                unitLabel = "项",
                isCompleted = tasksDone >= 60
            ),
            PeriodAchievementItem(
                key = BADGE_MONTH_FOCUS_20H,
                title = "月度深潜",
                subtitle = "单月累计专注 ≥1200 分钟（20小时）",
                category = AchievementCategory.MONTHLY,
                currentValue = focusMins,
                targetValue = 1200,
                unitLabel = "分钟",
                isCompleted = focusMins >= 1200
            ),
            PeriodAchievementItem(
                key = BADGE_MONTH_20_ACTIVE_DAYS,
                title = "廿日坚守",
                subtitle = "单月至少 20 天保持活跃",
                category = AchievementCategory.MONTHLY,
                currentValue = activeDays,
                targetValue = 20,
                unitLabel = "天",
                isCompleted = activeDays >= 20
            ),
            PeriodAchievementItem(
                key = BADGE_MONTH_50_HABITS,
                title = "月度自律",
                subtitle = "单月习惯累计打卡 ≥50 次",
                category = AchievementCategory.MONTHLY,
                currentValue = habitCheckIns,
                targetValue = 50,
                unitLabel = "次",
                isCompleted = habitCheckIns >= 50
            )
        )
    }

    private fun evaluateYearlyItems(
        year: Int,
        index: DailyActivityIndex
    ): List<PeriodAchievementItem> {
        var tasksDone = 0
        var focusMins = 0
        var activeDays = 0
        var habitCheckIns = 0
        for (m in 1..12) {
            val daysInM = DateTimeUtil.daysInMonth(year, m)
            for (day in 1..daysInM) {
                val d = DateYmd(year, m, day)
                val t = index.tasksDoneByDate[d] ?: 0
                val fm = index.focusTotalMinsByDate[d] ?: 0
                val h = index.habitCheckInsByDate[d] ?: 0
                tasksDone += t
                focusMins += fm
                habitCheckIns += h
                if (t > 0 || fm > 0 || h > 0) activeDays++
            }
        }
        return listOf(
            PeriodAchievementItem(
                key = BADGE_YEAR_100_TASKS,
                title = "年度百炼",
                subtitle = "单年完成 ≥100 项任务",
                category = AchievementCategory.YEARLY,
                currentValue = tasksDone,
                targetValue = 100,
                unitLabel = "项",
                isCompleted = tasksDone >= 100
            ),
            PeriodAchievementItem(
                key = BADGE_YEAR_365_TASKS,
                title = "日行一善",
                subtitle = "单年完成 ≥365 项任务",
                category = AchievementCategory.YEARLY,
                currentValue = tasksDone,
                targetValue = 365,
                unitLabel = "项",
                isCompleted = tasksDone >= 365
            ),
            PeriodAchievementItem(
                key = BADGE_YEAR_FOCUS_100H,
                title = "百时深耕",
                subtitle = "单年累计专注 ≥6000 分钟（100小时）",
                category = AchievementCategory.YEARLY,
                currentValue = focusMins,
                targetValue = 6000,
                unitLabel = "分钟",
                isCompleted = focusMins >= 6000
            ),
            PeriodAchievementItem(
                key = BADGE_YEAR_150_ACTIVE_DAYS,
                title = "年度常青",
                subtitle = "单年至少 150 天保持记录与推进",
                category = AchievementCategory.YEARLY,
                currentValue = activeDays,
                targetValue = 150,
                unitLabel = "天",
                isCompleted = activeDays >= 150
            ),
            PeriodAchievementItem(
                key = BADGE_YEAR_300_HABITS,
                title = "年度好习惯",
                subtitle = "单年习惯累计打卡 ≥300 次",
                category = AchievementCategory.YEARLY,
                currentValue = habitCheckIns,
                targetValue = 300,
                unitLabel = "次",
                isCompleted = habitCheckIns >= 300
            )
        )
    }

    /**
     * Builds the full catalog of all 44 achievements across all 6 categories
     * (Long-Term, Daily, Weekly, Monthly, Yearly, Streak).
     */
    fun computeAllBadges(
        tasks: List<TaskEntity>,
        focusSessions: List<FocusSessionEntity>,
        habits: List<HabitEntity>,
        habitLogs: List<HabitLogEntity>,
        locks: List<AchievementLockEntity>,
        weekStartDay: Int,
        today: DateYmd,
        dailyFocusGoalMinutes: Int,
        excludedGoalTaskIds: Set<Long>,
        excludedGoalKeywords: Set<String>,
        completedTasksLifetime: Int,
        @Suppress("UNUSED_PARAMETER") focus7DaysCoverage: Int,
        longestHabitStreak: Int,
        cumulativeHabitCheckIns: Int,
        completedRecords: List<CompletedTaskRecordEntity> = emptyList(),
        subtasksById: Map<Long, SubtaskEntity> = emptyMap(),
        habitFreezes: List<HabitFreezeEntity> = emptyList(),
        prebuiltIndex: DailyActivityIndex? = null
    ): List<BadgeItem> {
        val index = prebuiltIndex ?: buildActivityIndex(
            tasks = tasks,
            focusSessions = focusSessions,
            habits = habits,
            habitLogs = habitLogs,
            habitFreezes = habitFreezes,
            excludedGoalTaskIds = excludedGoalTaskIds,
            excludedGoalKeywords = excludedGoalKeywords,
            completedRecords = completedRecords,
            subtasksById = subtasksById
        )
        val lockMap = locks
            .filter { !it.badgeKey.startsWith(PERIOD_LOCK_PREFIX) && !it.badgeKey.startsWith(BLESSING_LOCK_PREFIX) }
            .associateBy { it.badgeKey }

        val completedFocus = focusSessions.filter {
            it.completed && it.effectiveSeconds >= FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS
        }
        val totalFocusMinutes = completedFocus.sumOf { it.effectiveSeconds.coerceAtLeast(0) } / 60
        val totalPomodoros = completedFocus.count { it.mode == 0 }
        val longestTaskStreak = computeLongestConsecutiveDays(index.taskActiveDates)
        val longestFocusStreak = computeLongestConsecutiveDays(index.focusActiveDates)

        val todayWeekStart = DateTimeUtil.startOfWeek(today, weekStartDay)
        val dailyNow = evaluateDailyItems(today, index, dailyFocusGoalMinutes)
        val weeklyNow = evaluateWeeklyItems(todayWeekStart, index)
        val monthlyNow = evaluateMonthlyItems(today.year, today.month, index)
        val yearlyNow = evaluateYearlyItems(today.year, index)

        fun makeBadge(
            key: String,
            title: String,
            subtitle: String,
            category: AchievementCategory,
            current: Int,
            target: Int,
            unit: String,
            metNow: Boolean,
            blessing: String
        ): BadgeItem {
            val locked = lockMap[key]
            val unlocked = locked != null || metNow
            return BadgeItem(
                key = key,
                title = title,
                subtitle = subtitle,
                isUnlocked = unlocked,
                unlockedAt = locked?.unlockedAt,
                category = category,
                currentProgress = if (unlocked) maxOf(current, target) else current.coerceAtMost(target),
                targetProgress = target.coerceAtLeast(1),
                unitLabel = unit,
                blessingMessage = blessing
            )
        }

        val badges = mutableListOf<BadgeItem>()

        // 1. Long-Term Accumulation (14 badges)
        badges += listOf(
            makeBadge(BADGE_FIRST_TASK, "初出茅庐", "累计完成 1 项任务", AchievementCategory.LONG_TERM, completedTasksLifetime, 1, "项", completedTasksLifetime >= 1, "千里之行始于足下，你的第一份完成已点亮！"),
            makeBadge(BADGE_TASKS_10, "十全起步", "累计完成 10 项任务", AchievementCategory.LONG_TERM, completedTasksLifetime, 10, "项", completedTasksLifetime >= 10, "十项任务顺利落袋，执行节奏正在成型！"),
            makeBadge(BADGE_TASKS_50, "五十里程", "累计完成 50 项任务", AchievementCategory.LONG_TERM, completedTasksLifetime, 50, "项", completedTasksLifetime >= 50, "五十次兑现承诺，每一步都算数！"),
            makeBadge(BADGE_100_TASKS, "百件俱乐部", "累计完成 100 项任务", AchievementCategory.LONG_TERM, completedTasksLifetime, 100, "项", completedTasksLifetime >= 100, "正式跻身百件俱乐部，长期主义正在开花结果！"),
            makeBadge(BADGE_TASKS_500, "五百菁英", "累计完成 500 项任务", AchievementCategory.LONG_TERM, completedTasksLifetime, 500, "项", completedTasksLifetime >= 500, "五百次从计划到完成，你是真正的时间掌控者！"),
            makeBadge(BADGE_TASKS_1000, "千帆竞渡", "累计完成 1000 项任务", AchievementCategory.LONG_TERM, completedTasksLifetime, 1000, "项", completedTasksLifetime >= 1000, "千项任务达成！这份持久的行动力令人由衷敬佩！"),
            makeBadge(BADGE_FOCUS_10H, "十时静心", "累计专注 ≥10 小时（600分钟）", AchievementCategory.LONG_TERM, totalFocusMinutes, 600, "分钟", totalFocusMinutes >= 600, "十小时的深度沉浸，让思绪更清澈！"),
            makeBadge(BADGE_FOCUS_50H, "五十时匠心", "累计专注 ≥50 小时（3000分钟）", AchievementCategory.LONG_TERM, totalFocusMinutes, 3000, "分钟", totalFocusMinutes >= 3000, "五十小时心流积累，专注已成为你的超能力！"),
            makeBadge(BADGE_FOCUS_100H, "百时大师", "累计专注 ≥100 小时（6000分钟）", AchievementCategory.LONG_TERM, totalFocusMinutes, 6000, "分钟", totalFocusMinutes >= 6000, "百小时深度投入，足以在任何领域脱颖而出！"),
            makeBadge(BADGE_FOCUS_500H, "五百时宗师", "累计专注 ≥500 小时（30000分钟）", AchievementCategory.LONG_TERM, totalFocusMinutes, 30000, "分钟", totalFocusMinutes >= 30000, "五百小时沉潜积淀，致敬极致的长期专注力！"),
            makeBadge(BADGE_POMOS_100, "百枚番茄", "累计完成 100 个番茄钟", AchievementCategory.LONG_TERM, totalPomodoros, 100, "番茄", totalPomodoros >= 100, "一百个番茄钟的滴答回响，见证你的稳健节律！"),
            makeBadge(BADGE_100_HABITS, "持之以恒", "习惯累计打卡 ≥100 次", AchievementCategory.LONG_TERM, cumulativeHabitCheckIns, 100, "次", cumulativeHabitCheckIns >= 100, "百次打卡沉淀出好习惯的复利曲线！"),
            makeBadge(BADGE_HABITS_500, "五百印记", "习惯累计打卡 ≥500 次", AchievementCategory.LONG_TERM, cumulativeHabitCheckIns, 500, "次", cumulativeHabitCheckIns >= 500, "五百次自律微光，汇聚成闪耀的日常底色！"),
            makeBadge(BADGE_HABITS_1000, "千次蜕变", "习惯累计打卡 ≥1000 次", AchievementCategory.LONG_TERM, cumulativeHabitCheckIns, 1000, "次", cumulativeHabitCheckIns >= 1000, "千次打卡铸就非凡自律，你已悄然完成蜕变！")
        )

        // 2. Daily (6 badges)
        dailyNow.forEach { item ->
            badges += makeBadge(
                key = item.key,
                title = item.title,
                subtitle = item.subtitle,
                category = AchievementCategory.DAILY,
                current = item.currentValue,
                target = item.targetValue,
                unit = item.unitLabel,
                metNow = item.isCompleted,
                blessing = "今日「${item.title}」已达成，为今天的高效自己鼓掌！"
            )
        }

        // 3. Weekly (6 badges)
        weeklyNow.forEach { item ->
            badges += makeBadge(
                key = item.key,
                title = item.title,
                subtitle = item.subtitle,
                category = AchievementCategory.WEEKLY,
                current = item.currentValue,
                target = item.targetValue,
                unit = item.unitLabel,
                metNow = item.isCompleted,
                blessing = "本周「${item.title}」顺利达成，稳稳掌控一周节奏！"
            )
        }

        // 4. Monthly (5 badges)
        monthlyNow.forEach { item ->
            badges += makeBadge(
                key = item.key,
                title = item.title,
                subtitle = item.subtitle,
                category = AchievementCategory.MONTHLY,
                current = item.currentValue,
                target = item.targetValue,
                unit = item.unitLabel,
                metNow = item.isCompleted,
                blessing = "本月「${item.title}」圆满达成，一个月的耕耘闪闪发光！"
            )
        }

        // 5. Yearly (5 badges)
        yearlyNow.forEach { item ->
            badges += makeBadge(
                key = item.key,
                title = item.title,
                subtitle = item.subtitle,
                category = AchievementCategory.YEARLY,
                current = item.currentValue,
                target = item.targetValue,
                unit = item.unitLabel,
                metNow = item.isCompleted,
                blessing = "年度成就「${item.title}」已解锁，这一年的坚持值得铭记！"
            )
        }

        // 6. Streak (8 badges)
        badges += listOf(
            makeBadge(BADGE_SEVEN_DAY_FOCUS, "七日不辍", "连续 7 天每天有专注记录", AchievementCategory.STREAK, longestFocusStreak, 7, "天", longestFocusStreak >= 7, "连续七天保持专注，心流节律已经激活！"),
            makeBadge(BADGE_STREAK_TASK_7D, "七日连清", "连续 7 天每天至少完成 1 项任务", AchievementCategory.STREAK, longestTaskStreak, 7, "天", longestTaskStreak >= 7, "七天日日有推进，行动力稳如磐石！"),
            makeBadge(BADGE_STREAK_TASK_30D, "月度连胜", "连续 30 天每天至少完成 1 项任务", AchievementCategory.STREAK, longestTaskStreak, 30, "天", longestTaskStreak >= 30, "整整 30 天不断档，你是真正的坚持达人！"),
            makeBadge(BADGE_STREAK_FOCUS_14D, "半月心流", "连续 14 天每天有专注记录", AchievementCategory.STREAK, longestFocusStreak, 14, "天", longestFocusStreak >= 14, "连续半个月专注打卡，深度工作已成日常！"),
            makeBadge(BADGE_STREAK_FOCUS_30D, "专注长跑", "连续 30 天每天有专注记录", AchievementCategory.STREAK, longestFocusStreak, 30, "天", longestFocusStreak >= 30, "连续 30 天与时间同行，这份定力格外珍贵！"),
            makeBadge(BADGE_STREAK_HABIT_7D, "七日成习", "任意习惯连续打卡 ≥7 天", AchievementCategory.STREAK, longestHabitStreak, 7, "天", longestHabitStreak >= 7, "连续 7 天习惯打卡，好习惯已经扎根！"),
            makeBadge(BADGE_STREAK_HABIT_21D, "廿一塑形", "任意习惯连续打卡 ≥21 天", AchievementCategory.STREAK, longestHabitStreak, 21, "天", longestHabitStreak >= 21, "21 天习惯塑形成功，自律正在变得轻松自然！"),
            makeBadge(BADGE_STREAK_HABIT_100D, "百日筑基", "任意习惯连续打卡 ≥100 天", AchievementCategory.STREAK, longestHabitStreak, 100, "天", longestHabitStreak >= 100, "连续 100 天不曾放弃，这是时间献给你的勋章！")
        )

        return badges
    }

    /**
     * Computes Long-Term stage blessings (25% / 50% / 75% / 100%) and All-Achievements Grand Slam blessing.
     */
    fun computeMilestoneBlessings(
        badges: List<BadgeItem>,
        locks: List<AchievementLockEntity>
    ): List<AchievementMilestoneBlessing> {
        val lockMap = locks.associateBy { it.badgeKey }
        val longTermBadges = badges.filter { it.category == AchievementCategory.LONG_TERM }
        val ltTotal = longTermBadges.size.coerceAtLeast(1)
        val ltUnlocked = longTermBadges.count { it.isUnlocked }

        val allTotal = badges.size.coerceAtLeast(1)
        val allUnlocked = badges.count { it.isUnlocked }

        val q1 = kotlin.math.ceil(ltTotal * 0.25).toInt().coerceAtLeast(1)
        val q2 = kotlin.math.ceil(ltTotal * 0.50).toInt().coerceAtLeast(q1 + 1)
        val q3 = kotlin.math.ceil(ltTotal * 0.75).toInt().coerceAtLeast(q2 + 1)

        fun buildBlessing(
            key: String,
            kind: BlessingKind,
            stageLabel: String,
            title: String,
            message: String,
            required: Int,
            total: Int,
            current: Int
        ): AchievementMilestoneBlessing {
            val locked = lockMap["$BLESSING_LOCK_PREFIX$key"]
            val unlocked = locked != null || current >= required
            return AchievementMilestoneBlessing(
                key = key,
                kind = kind,
                stageLabel = stageLabel,
                title = title,
                message = message,
                requiredUnlockedCount = required,
                totalCount = total,
                currentUnlockedCount = current,
                isUnlocked = unlocked,
                unlockedAt = locked?.unlockedAt
            )
        }

        return listOf(
            buildBlessing(
                key = BLESSING_LT_25,
                kind = BlessingKind.LONG_TERM_STAGE,
                stageLabel = "长期 25% 阶段祝福",
                title = "初见锋芒 · 四分之一里程",
                message = "你已跨过长期积累的第一个里程碑！每一次默默完成与专注，都在为你积蓄破土而出的力量，愿你保持热爱、步履不停。",
                required = q1,
                total = ltTotal,
                current = ltUnlocked
            ),
            buildBlessing(
                key = BLESSING_LT_50,
                kind = BlessingKind.LONG_TERM_STAGE,
                stageLabel = "长期 50% 阶段祝福",
                title = "半程辉煌 · 笃行致远",
                message = "长期积累已过半程！把微小的坚持日复一日变成习惯，本身就是最了不起的天赋。继续向前，更辽阔的风景正在迎面走来！",
                required = q2,
                total = ltTotal,
                current = ltUnlocked
            ),
            buildBlessing(
                key = BLESSING_LT_75,
                kind = BlessingKind.LONG_TERM_STAGE,
                stageLabel = "长期 75% 阶段祝福",
                title = "登峰造极 · 硕果盈枝",
                message = "四分之三的长期积累成就已被你点亮！时间忠实铭记着你的每一份自律与专注，距离长期主义大满贯仅一步之遥！",
                required = q3,
                total = ltTotal,
                current = ltUnlocked
            ),
            buildBlessing(
                key = BLESSING_LT_100,
                kind = BlessingKind.LONG_TERM_STAGE,
                stageLabel = "长期 100% 满贯祝福",
                title = "长期主义 · 圆满大成",
                message = "全部长期积累成就尽数收入囊中！千帆过尽、百时深耕，你用行动证明了坚持的重量。愿这份笃定伴你奔赴下一段星辰大海！",
                required = ltTotal,
                total = ltTotal,
                current = ltUnlocked
            ),
            buildBlessing(
                key = BLESSING_ALL_COMPLETE,
                kind = BlessingKind.ALL_ACHIEVEMENTS,
                stageLabel = "全成就大满贯祝福",
                title = "拾程传奇 · 全成就大满贯",
                message = "你已点亮拾程的全部成就徽章！从每一天的专注自律到跨越四季的长期沉淀，每个脚印都熠熠生辉。致敬如此闪耀的你！",
                required = allTotal,
                total = allTotal,
                current = allUnlocked
            )
        )
    }

    /**
     * Computes period-scoped achievement progress AND cross-granularity nested completion stats:
     * - DAY   -> Daily achievements for that day
     * - WEEK  -> Weekly achievements + Daily achievements' completion across the 7 days of that week
     * - MONTH -> Monthly achievements + Weekly achievements across weeks in that month + Daily achievements across days in that month
     * - YEAR  -> Yearly achievements + Monthly achievements across 12 months + Weekly achievements across weeks of that year + Daily achievements across days of that year
     */
    fun computePeriodAchievementReport(
        range: StatsDateRange,
        tasks: List<TaskEntity>,
        focusSessions: List<FocusSessionEntity>,
        habits: List<HabitEntity>,
        habitLogs: List<HabitLogEntity>,
        weekStartDay: Int,
        dailyFocusGoalMinutes: Int,
        excludedGoalTaskIds: Set<Long> = emptySet(),
        excludedGoalKeywords: Set<String> = emptySet(),
        completedRecords: List<CompletedTaskRecordEntity> = emptyList(),
        subtasksById: Map<Long, SubtaskEntity> = emptyMap(),
        habitFreezes: List<HabitFreezeEntity> = emptyList(),
        prebuiltIndex: DailyActivityIndex? = null
    ): PeriodAchievementReport {
        val index = prebuiltIndex ?: buildActivityIndex(
            tasks = tasks,
            focusSessions = focusSessions,
            habits = habits,
            habitLogs = habitLogs,
            habitFreezes = habitFreezes,
            excludedGoalTaskIds = excludedGoalTaskIds,
            excludedGoalKeywords = excludedGoalKeywords,
            completedRecords = completedRecords,
            subtasksById = subtasksById
        )

        return when (range.granularity) {
            StatsPeriodGranularity.DAY -> {
                PeriodAchievementReport(
                    range = range,
                    primaryCategory = AchievementCategory.DAILY,
                    primaryItems = evaluateDailyItems(range.startDate, index, dailyFocusGoalMinutes),
                    nestedGroups = emptyList()
                )
            }

            StatsPeriodGranularity.WEEK -> {
                val primary = evaluateWeeklyItems(range.startDate, index)
                val days = (0..6).map { range.startDate.plusDays(it) }
                val dayLabels = days.map { it.dayOfWeekShortCn() }
                val dailyGroup = aggregateDailyAcrossDates(
                    groupTitle = "每日成就 · ${range.label}完成情况",
                    dates = days,
                    slotLabels = dayLabels,
                    includeSlotDots = true,
                    index = index,
                    dailyFocusGoalMinutes = dailyFocusGoalMinutes
                )
                PeriodAchievementReport(
                    range = range,
                    primaryCategory = AchievementCategory.WEEKLY,
                    primaryItems = primary,
                    nestedGroups = listOf(dailyGroup)
                )
            }

            StatsPeriodGranularity.MONTH -> {
                val year = range.startDate.year
                val month = range.startDate.month
                val primary = evaluateMonthlyItems(year, month, index)
                val daysInM = DateTimeUtil.daysInMonth(year, month)
                val monthDates = (1..daysInM).map { DateYmd(year, month, it) }

                val weekStarts = resolveWeekStartsCovering(range.startDate, range.endDate, weekStartDay)
                val weekLabels = weekStarts.indices.map { "W${it + 1}" }
                val weeklyGroup = aggregateWeeklyAcrossWeeks(
                    groupTitle = "每周成就 · ${range.label}完成情况",
                    weekStarts = weekStarts,
                    slotLabels = weekLabels,
                    includeSlotDots = true,
                    index = index
                )
                val dailyGroup = aggregateDailyAcrossDates(
                    groupTitle = "每日成就 · ${range.label}完成情况",
                    dates = monthDates,
                    slotLabels = emptyList(),
                    includeSlotDots = false,
                    index = index,
                    dailyFocusGoalMinutes = dailyFocusGoalMinutes
                )
                PeriodAchievementReport(
                    range = range,
                    primaryCategory = AchievementCategory.MONTHLY,
                    primaryItems = primary,
                    nestedGroups = listOf(weeklyGroup, dailyGroup)
                )
            }

            StatsPeriodGranularity.YEAR -> {
                val year = range.startDate.year
                val primary = evaluateYearlyItems(year, index)
                val monthlyGroup = aggregateMonthlyAcrossYear(
                    groupTitle = "每月成就 · ${range.label}完成情况",
                    year = year,
                    index = index
                )
                val weekStarts = resolveWeekStartsCovering(range.startDate, range.endDate, weekStartDay)
                val weeklyGroup = aggregateWeeklyAcrossWeeks(
                    groupTitle = "每周成就 · ${range.label}完成情况",
                    weekStarts = weekStarts,
                    slotLabels = emptyList(),
                    includeSlotDots = false,
                    index = index
                )
                val yearDates = buildList {
                    for (m in 1..12) {
                        val daysInM = DateTimeUtil.daysInMonth(year, m)
                        for (d in 1..daysInM) add(DateYmd(year, m, d))
                    }
                }
                val dailyGroup = aggregateDailyAcrossDates(
                    groupTitle = "每日成就 · ${range.label}完成情况",
                    dates = yearDates,
                    slotLabels = emptyList(),
                    includeSlotDots = false,
                    index = index,
                    dailyFocusGoalMinutes = dailyFocusGoalMinutes
                )
                PeriodAchievementReport(
                    range = range,
                    primaryCategory = AchievementCategory.YEARLY,
                    primaryItems = primary,
                    nestedGroups = listOf(monthlyGroup, weeklyGroup, dailyGroup)
                )
            }
        }
    }

    private fun resolveWeekStartsCovering(
        startDate: DateYmd,
        endDate: DateYmd,
        weekStartDay: Int
    ): List<DateYmd> {
        val result = mutableListOf<DateYmd>()
        var cursor = DateTimeUtil.startOfWeek(startDate, weekStartDay)
        while (cursor <= endDate) {
            result.add(cursor)
            cursor = cursor.plusDays(7)
        }
        return result
    }

    private fun aggregateDailyAcrossDates(
        groupTitle: String,
        dates: List<DateYmd>,
        slotLabels: List<String>,
        includeSlotDots: Boolean,
        index: DailyActivityIndex,
        dailyFocusGoalMinutes: Int
    ): NestedAchievementGroup {
        val perDayLists = dates.map { evaluateDailyItems(it, index, dailyFocusGoalMinutes) }
        val template = perDayLists.firstOrNull() ?: evaluateDailyItems(DateTimeUtil.today(), index, dailyFocusGoalMinutes)
        var totalHits = 0
        val rows = template.mapIndexed { idx, proto ->
            val hits = perDayLists.map { it[idx].isCompleted }
            val count = hits.count { it }
            totalHits += count
            NestedAchievementRow(
                key = proto.key,
                title = proto.title,
                subtitle = proto.subtitle,
                sourceCategory = AchievementCategory.DAILY,
                completedUnits = count,
                totalUnits = dates.size,
                unitName = "天",
                slotHits = if (includeSlotDots) hits else emptyList(),
                slotLabels = if (includeSlotDots) slotLabels else emptyList()
            )
        }
        return NestedAchievementGroup(
            groupTitle = groupTitle,
            sourceCategory = AchievementCategory.DAILY,
            unitName = "天",
            totalCompletions = totalHits,
            maxPossibleCompletions = template.size * dates.size,
            rows = rows
        )
    }

    private fun aggregateWeeklyAcrossWeeks(
        groupTitle: String,
        weekStarts: List<DateYmd>,
        slotLabels: List<String>,
        includeSlotDots: Boolean,
        index: DailyActivityIndex
    ): NestedAchievementGroup {
        val perWeekLists = weekStarts.map { evaluateWeeklyItems(it, index) }
        val template = perWeekLists.firstOrNull() ?: evaluateWeeklyItems(DateTimeUtil.today(), index)
        var totalHits = 0
        val rows = template.mapIndexed { idx, proto ->
            val hits = perWeekLists.map { it[idx].isCompleted }
            val count = hits.count { it }
            totalHits += count
            NestedAchievementRow(
                key = proto.key,
                title = proto.title,
                subtitle = proto.subtitle,
                sourceCategory = AchievementCategory.WEEKLY,
                completedUnits = count,
                totalUnits = weekStarts.size,
                unitName = "周",
                slotHits = if (includeSlotDots) hits else emptyList(),
                slotLabels = if (includeSlotDots) slotLabels else emptyList()
            )
        }
        return NestedAchievementGroup(
            groupTitle = groupTitle,
            sourceCategory = AchievementCategory.WEEKLY,
            unitName = "周",
            totalCompletions = totalHits,
            maxPossibleCompletions = template.size * weekStarts.size,
            rows = rows
        )
    }

    private fun aggregateMonthlyAcrossYear(
        groupTitle: String,
        year: Int,
        index: DailyActivityIndex
    ): NestedAchievementGroup {
        val perMonthLists = (1..12).map { m -> evaluateMonthlyItems(year, m, index) }
        val template = perMonthLists.first()
        val monthLabels = (1..12).map { "${it}月" }
        var totalHits = 0
        val rows = template.mapIndexed { idx, proto ->
            val hits = perMonthLists.map { it[idx].isCompleted }
            val count = hits.count { it }
            totalHits += count
            NestedAchievementRow(
                key = proto.key,
                title = proto.title,
                subtitle = proto.subtitle,
                sourceCategory = AchievementCategory.MONTHLY,
                completedUnits = count,
                totalUnits = 12,
                unitName = "月",
                slotHits = hits,
                slotLabels = monthLabels
            )
        }
        return NestedAchievementGroup(
            groupTitle = groupTitle,
            sourceCategory = AchievementCategory.MONTHLY,
            unitName = "月",
            totalCompletions = totalHits,
            maxPossibleCompletions = template.size * 12,
            rows = rows
        )
    }

    /**
     * Evaluates newly unlocked permanent badges, newly completed period achievements (for today / this week / this month / this year),
     * and newly crossed Long-Term Stage Blessings or All-Achievements Grand Slam Blessing.
     */
    fun evaluateNewUnlocks(
        overall: OverallStatsSnapshot,
        tasks: List<TaskEntity>,
        focusSessions: List<FocusSessionEntity>,
        habits: List<HabitEntity>,
        habitLogs: List<HabitLogEntity>,
        existingLocks: List<AchievementLockEntity>,
        rewards: Map<String, String>,
        weekStartDay: Int,
        dailyFocusGoalMinutes: Int,
        excludedGoalTaskIds: Set<Long>,
        excludedGoalKeywords: Set<String>,
        today: DateYmd = DateTimeUtil.today(),
        completedRecords: List<CompletedTaskRecordEntity> = emptyList(),
        subtasksById: Map<Long, SubtaskEntity> = emptyMap(),
        habitFreezes: List<HabitFreezeEntity> = emptyList(),
        prebuiltIndex: DailyActivityIndex? = null
    ): AchievementEvaluationResult {
        val lockedKeys = existingLocks.map { it.badgeKey }.toSet()
        val newLockKeys = mutableListOf<String>()
        val standardEvents = mutableListOf<AchievementCelebrationEvent>()
        val blessingEvents = mutableListOf<AchievementCelebrationEvent>()

        // 1. Permanent unlocks (first time ever achieving any badge)
        val newlyPermanent = overall.badges.filter { it.isUnlocked && it.key !in lockedKeys }
        newlyPermanent.forEach { badge ->
            newLockKeys.add(badge.key)
            // Only emit standard event here for non-period badges; period badges also get period-keyed tracking below
            if (badge.category == AchievementCategory.LONG_TERM || badge.category == AchievementCategory.STREAK) {
                standardEvents.add(
                    AchievementCelebrationEvent(
                        key = badge.key,
                        tier = CelebrationTier.STANDARD,
                        badgeLabel = "${badge.category.label}解锁",
                        title = badge.title,
                        message = badge.blessingMessage.ifBlank { badge.subtitle },
                        rewardText = rewards[badge.key]?.takeIf { it.isNotBlank() }
                    )
                )
            }
        }

        // 2. Period-scoped achievements for current day / week / month / year (celebrates once per new period!)
        val index = prebuiltIndex ?: buildActivityIndex(
            tasks = tasks,
            focusSessions = focusSessions,
            habits = habits,
            habitLogs = habitLogs,
            habitFreezes = habitFreezes,
            excludedGoalTaskIds = excludedGoalTaskIds,
            excludedGoalKeywords = excludedGoalKeywords,
            completedRecords = completedRecords,
            subtasksById = subtasksById
        )
        val weekStart = DateTimeUtil.startOfWeek(today, weekStartDay)
        val periodTokens = listOf(
            today.toIsoString() to evaluateDailyItems(today, index, dailyFocusGoalMinutes),
            "W:${weekStart.toIsoString()}" to evaluateWeeklyItems(weekStart, index),
            String.format("M:%04d-%02d", today.year, today.month) to evaluateMonthlyItems(today.year, today.month, index),
            "Y:${today.year}" to evaluateYearlyItems(today.year, index)
        )
        periodTokens.forEach { (token, items) ->
            items.filter { it.isCompleted }.forEach { item ->
                val periodLockKey = "$PERIOD_LOCK_PREFIX${item.key}:$token"
                if (periodLockKey !in lockedKeys) {
                    newLockKeys.add(periodLockKey)
                    val prefixLabel = when (item.category) {
                        AchievementCategory.DAILY -> "今日成就达成"
                        AchievementCategory.WEEKLY -> "本周成就达成"
                        AchievementCategory.MONTHLY -> "本月成就达成"
                        AchievementCategory.YEARLY -> "年度成就达成"
                        else -> "${item.category.label}达成"
                    }
                    standardEvents.add(
                        AchievementCelebrationEvent(
                            key = item.key,
                            tier = CelebrationTier.STANDARD,
                            badgeLabel = prefixLabel,
                            title = item.title,
                            message = item.subtitle,
                            rewardText = rewards[item.key]?.takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        }

        // 3. Long-Term Stage Blessings & All-Achievements Grand Slam Blessing
        val blessings = computeMilestoneBlessings(overall.badges, existingLocks)
        blessings.filter { it.isUnlocked }.forEach { b ->
            val blessingLockKey = "$BLESSING_LOCK_PREFIX${b.key}"
            if (blessingLockKey !in lockedKeys) {
                newLockKeys.add(blessingLockKey)
                blessingEvents.add(
                    AchievementCelebrationEvent(
                        key = b.key,
                        tier = if (b.kind == BlessingKind.ALL_ACHIEVEMENTS) CelebrationTier.GRAND_BLESSING else CelebrationTier.STAGE_BLESSING,
                        badgeLabel = b.stageLabel,
                        title = b.title,
                        message = b.message,
                        rewardText = rewards[b.key]?.takeIf { it.isNotBlank() }
                    )
                )
            }
        }

        // Coalesce if a user upgrades with lots of historical unlocks at once (> 3 standard unlocks -> 1 crisp summary + highest blessing)
        val finalCelebrations = buildList {
            if (standardEvents.size > 3) {
                val primary = standardEvents.first()
                val firstReward = standardEvents.firstNotNullOfOrNull { it.rewardText }
                add(
                    primary.copy(
                        extraUnlockedCount = standardEvents.size - 1,
                        rewardText = firstReward
                    )
                )
            } else {
                addAll(standardEvents)
            }
            // Keep highest-tier blessing if multiple crossed at once (e.g., 25% + 50% on upgrade)
            val highestGrand = blessingEvents.lastOrNull { it.tier == CelebrationTier.GRAND_BLESSING }
            val highestStage = blessingEvents.lastOrNull { it.tier == CelebrationTier.STAGE_BLESSING }
            if (highestGrand != null) {
                add(highestGrand)
            } else if (highestStage != null) {
                add(highestStage)
            }
        }

        return AchievementEvaluationResult(
            newLockKeys = newLockKeys.distinct(),
            celebrations = finalCelebrations
        )
    }
}
