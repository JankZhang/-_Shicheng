package com.example.ui.stats

import androidx.compose.runtime.Immutable
import com.example.core.DateTimeUtil
import com.example.core.DateYmd
import com.example.core.FocusGoalFilter
import com.example.data.local.FocusSessionEntity
import com.example.data.local.SubtaskEntity
import com.example.data.local.TaskEntity

enum class FocusHistorySortOption(val label: String) {
    TIME_DESC("时间最新"),
    DURATION_DESC("时长最长"),
    DURATION_ASC("时长最短")
}

enum class FocusDurationFilter(val label: String) {
    ALL("全部时长"),
    UNDER_15("< 15分"),
    MIN_15_TO_30("15–30分"),
    MIN_30_TO_60("30–60分"),
    OVER_60("≥ 60分")
}

@Immutable
data class FocusHeatmapCell(
    val date: DateYmd,
    val inMonth: Boolean,
    val minutes: Int,
    val totalSeconds: Int,
    val sessionCount: Int,
    val pomodoroCount: Int,
    val level: Int, // 0..4 GitHub-style intensity (calibrated on goal-counted focus)
    val isToday: Boolean,
    val isFuture: Boolean,
    val goalMinutes: Int = minutes,
    val goalSeconds: Int = totalSeconds
)

@Immutable
data class MonthlyFocusHeatmap(
    val year: Int,
    val month: Int,
    val weekdayOrder: List<Int>,
    val cells: List<FocusHeatmapCell>,
    val totalMinutes: Int,
    val activeDays: Int,
    val totalSessions: Int,
    val longestStreakInMonth: Int,
    val peakDay: FocusHeatmapCell?
)

@Immutable
data class FocusTimelineDayGroup(
    val date: DateYmd,
    val totalSeconds: Int,
    val totalMinutes: Int,
    val sessions: List<FocusSessionEntity>
)

/**
 * Pure computation engine for the GitHub-style monthly focus heatmap and
 * chronological/reverse-chronological focus history timeline.
 */
object FocusHistoryEngine {

    /**
     * Maps daily focus duration (seconds + session count) into 5 GitHub-style levels (0..4)
     * calibrated against the user's daily focus goal.
     */
    fun computeIntensityLevel(
        totalSeconds: Int,
        sessionCount: Int,
        dailyGoalMinutes: Int
    ): Int {
        if (sessionCount <= 0 || totalSeconds <= 0) return 0
        val minutes = totalSeconds / 60
        val goal = dailyGoalMinutes.coerceAtLeast(30)
        val t1 = (goal * 0.25f).toInt().coerceAtLeast(15)
        val t2 = (goal * 0.55f).toInt().coerceAtLeast(t1 + 10)
        val t3 = goal
        return when {
            minutes < t1 -> 1
            minutes < t2 -> 2
            minutes < t3 -> 3
            else -> 4
        }
    }

    /**
     * Builds the GitHub-style monthly grid aligned to [weekStartDay] (1=Mon, 6=Sat, 7=Sun).
     */
    fun buildMonthlyHeatmap(
        focusSessions: List<FocusSessionEntity>,
        year: Int,
        month: Int,
        weekStartDay: Int,
        dailyGoalMinutes: Int,
        today: DateYmd = DateTimeUtil.today(),
        excludedTaskIds: Set<Long> = emptySet(),
        excludedKeywords: Set<String> = emptySet(),
        tasksById: Map<Long, TaskEntity> = emptyMap(),
        subtasksById: Map<Long, SubtaskEntity> = emptyMap(),
        completedRecordsById: Map<Long, com.example.data.local.CompletedTaskRecordEntity> = emptyMap()
    ): MonthlyFocusHeatmap {
        val firstOfMonth = DateYmd(year, month, 1)
        val daysInMonth = DateTimeUtil.daysInMonth(year, month)
        val lastOfMonth = DateYmd(year, month, daysInMonth)

        val monthStartMs = firstOfMonth.toStartOfDayMillis()
        val monthEndMs = lastOfMonth.toEndOfDayMillis()

        val monthSessions = focusSessions.filter {
            it.completed &&
                it.effectiveSeconds >= FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS &&
                it.finishedAt in monthStartMs..monthEndMs
        }
        val byDate = monthSessions.groupBy { DateTimeUtil.fromMillis(it.finishedAt) }

        val gridStart = DateTimeUtil.startOfWeek(firstOfMonth, weekStartDay)
        val leadingDays = DateTimeUtil.daysBetween(gridStart, firstOfMonth).coerceIn(0, 6)
        val totalSlots = ((leadingDays + daysInMonth + 6) / 7) * 7
        val hasExclusions = excludedTaskIds.isNotEmpty() ||
            excludedKeywords.isNotEmpty() ||
            subtasksById.values.any { it.excludeFromFocusGoal }

        val cells = List(totalSlots) { idx ->
            val d = gridStart.plusDays(idx)
            val inMonth = d.year == year && d.month == month
            val list = if (inMonth) byDate[d].orEmpty() else emptyList()
            val secs = list.sumOf { it.effectiveSeconds.coerceAtLeast(0) }
            val mins = secs / 60
            val goalList = if (!inMonth || !hasExclusions) {
                list
            } else {
                list.filterNot {
                    FocusGoalFilter.isExcludedFromDailyGoal(
                        session = it,
                        excludedTaskIds = excludedTaskIds,
                        excludedKeywords = excludedKeywords,
                        tasksById = tasksById,
                        subtasksById = subtasksById,
                        completedRecordsById = completedRecordsById
                    )
                }
            }
            val goalSecs = if (!hasExclusions) secs else goalList.sumOf { it.effectiveSeconds.coerceAtLeast(0) }
            val goalMins = goalSecs / 60
            val pomos = list.count { it.mode == 0 }
            val level = if (inMonth) {
                computeIntensityLevel(goalSecs, goalList.size, dailyGoalMinutes)
            } else {
                0
            }
            FocusHeatmapCell(
                date = d,
                inMonth = inMonth,
                minutes = mins,
                totalSeconds = secs,
                sessionCount = list.size,
                pomodoroCount = pomos,
                level = level,
                isToday = d == today,
                isFuture = d > today,
                goalMinutes = goalMins,
                goalSeconds = goalSecs
            )
        }

        val inMonthCells = cells.filter { it.inMonth }
        var longestStreak = 0
        var curStreak = 0
        inMonthCells.forEach { cell ->
            if (cell.sessionCount > 0) {
                curStreak++
                if (curStreak > longestStreak) longestStreak = curStreak
            } else {
                curStreak = 0
            }
        }

        val totalSecs = monthSessions.sumOf { it.effectiveSeconds.coerceAtLeast(0) }
        val activeDays = inMonthCells.count { it.sessionCount > 0 }
        val peakDay = inMonthCells.filter { it.totalSeconds > 0 }.maxByOrNull { it.totalSeconds }

        return MonthlyFocusHeatmap(
            year = year,
            month = month,
            weekdayOrder = DateTimeUtil.weekDayOrder(weekStartDay),
            cells = cells,
            totalMinutes = totalSecs / 60,
            activeDays = activeDays,
            totalSessions = monthSessions.size,
            longestStreakInMonth = longestStreak,
            peakDay = peakDay
        )
    }

    const val TAG_FILTER_UNTAGGED = "__UNTAGGED__"

    fun extractSessionTags(
        session: FocusSessionEntity,
        tasksById: Map<Long, TaskEntity>,
        subtasksById: Map<Long, SubtaskEntity> = emptyMap(),
        completedRecordsById: Map<Long, com.example.data.local.CompletedTaskRecordEntity> = emptyMap()
    ): List<String> {
        val rawCsvs = mutableListOf<String>()
        val subId = FocusGoalFilter.decodeSubtaskId(session.taskId)
        if (subId != null) {
            val sub = subtasksById[subId]
            if (sub != null) {
                if (sub.tagsCsv.isNotBlank()) rawCsvs.add(sub.tagsCsv)
                (tasksById[sub.taskId]?.tagsCsv ?: completedRecordsById[sub.taskId]?.tagsCsv)
                    ?.takeIf { it.isNotBlank() }
                    ?.let { rawCsvs.add(it) }
            }
        } else {
            session.taskId
                ?.let { tid -> tasksById[tid]?.tagsCsv ?: completedRecordsById[tid]?.tagsCsv }
                ?.takeIf { it.isNotBlank() }
                ?.let { rawCsvs.add(it) }
        }
        if (rawCsvs.isEmpty()) return emptyList()
        return rawCsvs.asSequence()
            .flatMap { it.split(',', '，').asSequence() }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .toList()
    }

    /**
     * Collects all distinct task tags present across completed [focusSessions], sorted by frequency desc.
     */
    fun collectAvailableTags(
        focusSessions: List<FocusSessionEntity>,
        tasksById: Map<Long, TaskEntity>,
        subtasksById: Map<Long, SubtaskEntity> = emptyMap(),
        completedRecordsById: Map<Long, com.example.data.local.CompletedTaskRecordEntity> = emptyMap()
    ): List<Pair<String, Int>> {
        val counts = LinkedHashMap<String, Int>()
        val tagCache = HashMap<Long, List<String>>()
        focusSessions.forEach { session ->
            if (!session.completed || session.effectiveSeconds < FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS) return@forEach
            val tid = session.taskId ?: return@forEach
            val tags = tagCache.getOrPut(tid) {
                extractSessionTags(session, tasksById, subtasksById, completedRecordsById)
            }
            tags.forEach { tag ->
                counts[tag] = (counts[tag] ?: 0) + 1
            }
        }
        return counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key to it.value }
    }

    fun matchesDurationFilter(effectiveSeconds: Int, filter: FocusDurationFilter): Boolean {
        val secs = effectiveSeconds.coerceAtLeast(0)
        return when (filter) {
            FocusDurationFilter.ALL -> true
            FocusDurationFilter.UNDER_15 -> secs < 15 * 60
            FocusDurationFilter.MIN_15_TO_30 -> secs in (15 * 60) until (30 * 60)
            FocusDurationFilter.MIN_30_TO_60 -> secs in (30 * 60) until (60 * 60)
            FocusDurationFilter.OVER_60 -> secs >= 60 * 60
        }
    }

    /**
     * Filters completed focus sessions by date range, mode, duration bucket, and task tag,
     * then sorts by time (newest first) or effective duration (longest / shortest first).
     */
    fun filterAndSortSessions(
        focusSessions: List<FocusSessionEntity>,
        tasksById: Map<Long, TaskEntity> = emptyMap(),
        subtasksById: Map<Long, SubtaskEntity> = emptyMap(),
        completedRecordsById: Map<Long, com.example.data.local.CompletedTaskRecordEntity> = emptyMap(),
        dateRange: Pair<DateYmd, DateYmd>? = null,
        modeFilter: Int? = null,
        durationFilter: FocusDurationFilter = FocusDurationFilter.ALL,
        selectedTag: String? = null,
        sortOption: FocusHistorySortOption = FocusHistorySortOption.TIME_DESC
    ): List<FocusSessionEntity> {
        val startMs = dateRange?.first?.toStartOfDayMillis()
        val endMs = dateRange?.second?.toEndOfDayMillis()
        val tagCache = if (selectedTag != null) HashMap<Long, List<String>>() else null
        val filtered = focusSessions.filter { s ->
            if (!s.completed || s.effectiveSeconds < FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS) return@filter false
            if (startMs != null && endMs != null && s.finishedAt !in startMs..endMs) return@filter false
            if (modeFilter != null && s.mode != modeFilter) return@filter false
            if (!matchesDurationFilter(s.effectiveSeconds, durationFilter)) return@filter false
            if (selectedTag != null) {
                val tid = s.taskId
                val tags = if (tid == null) {
                    emptyList()
                } else {
                    tagCache!!.getOrPut(tid) {
                        extractSessionTags(s, tasksById, subtasksById, completedRecordsById)
                    }
                }
                if (selectedTag == TAG_FILTER_UNTAGGED) tags.isEmpty() else selectedTag in tags
            } else {
                true
            }
        }

        return when (sortOption) {
            FocusHistorySortOption.TIME_DESC ->
                filtered.sortedWith(compareByDescending<FocusSessionEntity> { it.finishedAt }.thenByDescending { it.startedAt })
            FocusHistorySortOption.DURATION_DESC ->
                filtered.sortedWith(compareByDescending<FocusSessionEntity> { it.effectiveSeconds }.thenByDescending { it.finishedAt })
            FocusHistorySortOption.DURATION_ASC ->
                filtered.sortedWith(compareBy<FocusSessionEntity> { it.effectiveSeconds }.thenByDescending { it.finishedAt })
        }
    }

    /**
     * Groups focus sessions by finished date for the vertical timeline display.
     * [modeFilter]: null = all modes, 0 = pomodoro, 1 = stopwatch, 2 = countdown.
     */
    fun buildTimelineGroups(
        focusSessions: List<FocusSessionEntity>,
        modeFilter: Int? = null,
        tasksById: Map<Long, TaskEntity> = emptyMap(),
        subtasksById: Map<Long, SubtaskEntity> = emptyMap(),
        completedRecordsById: Map<Long, com.example.data.local.CompletedTaskRecordEntity> = emptyMap(),
        dateRange: Pair<DateYmd, DateYmd>? = null,
        durationFilter: FocusDurationFilter = FocusDurationFilter.ALL,
        selectedTag: String? = null
    ): List<FocusTimelineDayGroup> {
        val filtered = filterAndSortSessions(
            focusSessions = focusSessions,
            tasksById = tasksById,
            subtasksById = subtasksById,
            completedRecordsById = completedRecordsById,
            dateRange = dateRange,
            modeFilter = modeFilter,
            durationFilter = durationFilter,
            selectedTag = selectedTag,
            sortOption = FocusHistorySortOption.TIME_DESC
        )

        if (filtered.isEmpty()) return emptyList()

        val grouped = filtered.groupBy { DateTimeUtil.fromMillis(it.finishedAt) }
        return grouped.entries
            .sortedByDescending { it.key }
            .map { (date, list) ->
                val secs = list.sumOf { it.effectiveSeconds.coerceAtLeast(0) }
                FocusTimelineDayGroup(
                    date = date,
                    totalSeconds = secs,
                    totalMinutes = secs / 60,
                    sessions = list.sortedByDescending { it.startedAt }
                )
            }
    }

    /**
     * Returns all sessions belonging to a specific [date], ordered chronologically (morning -> night)
     * for inspecting a single day's timeline from the heatmap.
     */
    fun sessionsForDate(
        focusSessions: List<FocusSessionEntity>,
        date: DateYmd
    ): List<FocusSessionEntity> {
        val startMs = date.toStartOfDayMillis()
        val endMs = date.toEndOfDayMillis()
        return focusSessions
            .filter {
                it.completed &&
                    it.effectiveSeconds >= com.example.core.FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS &&
                    it.finishedAt in startMs..endMs
            }
            .sortedBy { it.startedAt }
    }

    fun modeLabel(mode: Int): String = when (mode) {
        0 -> "番茄专注"
        1 -> "正计时"
        2 -> "倒计时"
        else -> "专注"
    }

    fun formatStartHm(session: FocusSessionEntity): String =
        DateTimeUtil.timeFromMillis(session.startedAt).toHmString()

    fun formatEndHm(session: FocusSessionEntity): String =
        DateTimeUtil.timeFromMillis(session.finishedAt).toHmString()

    fun formatTimeRange(session: FocusSessionEntity): String {
        val startDate = DateTimeUtil.fromMillis(session.startedAt)
        val endDate = DateTimeUtil.fromMillis(session.finishedAt)
        val startHm = DateTimeUtil.timeFromMillis(session.startedAt).toHmString()
        val endHm = DateTimeUtil.timeFromMillis(session.finishedAt).toHmString()

        return if (startDate != endDate) {
            "$startHm – 次日 $endHm"
        } else {
            "$startHm – $endHm"
        }
    }

    fun formatDurationCn(effectiveSeconds: Int): String {
        val secs = effectiveSeconds.coerceAtLeast(0)
        if (secs < 60) return "${secs}秒"
        val hours = secs / 3600
        val mins = (secs % 3600) / 60
        val remSecs = secs % 60
        return when {
            hours > 0 && mins > 0 -> "${hours}小时${mins}分"
            hours > 0 -> "${hours}小时"
            mins < 5 && remSecs > 0 -> "${mins}分${remSecs}秒"
            else -> "${mins}分钟"
        }
    }

    fun formatDayHeader(date: DateYmd, today: DateYmd): String {
        val diffDays = DateTimeUtil.daysBetween(today, date)
        val rel = when (diffDays) {
            0 -> "今天"
            -1 -> "昨天"
            -2 -> "前天"
            else -> null
        }
        val base = if (date.year == today.year) {
            "${date.month}月${date.day}日 ${DateTimeUtil.weekdayFullCn(date.dayOfWeekIso())}"
        } else {
            "${date.year}年${date.month}月${date.day}日 ${DateTimeUtil.weekdayFullCn(date.dayOfWeekIso())}"
        }
        return if (rel != null) "$rel · $base" else base
    }
}
