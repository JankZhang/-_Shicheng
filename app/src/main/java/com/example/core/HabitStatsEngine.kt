package com.example.core

import com.example.data.local.HabitEntity
import com.example.data.local.HabitFreezeEntity
import com.example.data.local.HabitLogEntity

data class HabitComputedStats(
    val currentStreak: Int,
    val longestStreak: Int,
    val totalCheckIns: Int,
    val todayValue: Int,
    val isTodayChecked: Boolean,
    val isTodaySkipped: Boolean,
    val isTodayFrozen: Boolean,
    val activeFreezeEndIso: String?, // null if indefinite or not frozen
    val cycleDaysDone: Int,
    val isCycleCompleted: Boolean
)

enum class HabitDayState {
    CHECKED,
    FROZEN,
    SKIPPED,
    UNSCHEDULED,
    MISSED_OR_PENDING,
    FUTURE
}

object HabitStatsEngine {
    fun scheduledWeekdays(habit: HabitEntity): Set<Int> {
        if (habit.repeatDaysCsv.isBlank()) return setOf(1, 2, 3, 4, 5, 6, 7)
        val parsed = habit.repeatDaysCsv.split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..7 }.toSet()
        return parsed.ifEmpty { setOf(1, 2, 3, 4, 5, 6, 7) }
    }

    fun isScheduledDay(habit: HabitEntity, date: DateYmd): Boolean {
        return date.dayOfWeekIso() in scheduledWeekdays(habit)
    }

    fun isFrozenOn(freezes: List<HabitFreezeEntity>, date: DateYmd): HabitFreezeEntity? {
        return freezes.firstOrNull { f ->
            val start = DateYmd.parse(f.startDateIso) ?: return@firstOrNull false
            val end = f.endDateIso?.let { DateYmd.parse(it) }
            date >= start && (end == null || date <= end)
        }
    }

    fun isLogCompleted(habit: HabitEntity, log: HabitLogEntity?): Boolean {
        if (log == null || log.isSkipped) return false
        val required = if (habit.isNumeric) habit.targetValue.coerceAtLeast(1) else 1
        return log.value >= required
    }

    fun completedLogs(
        habitLogs: List<HabitLogEntity>,
        habits: List<HabitEntity>?,
        includeTrashed: Boolean = false
    ): List<HabitLogEntity> {
        if (habits == null) return habitLogs.filter { !it.isSkipped && it.value > 0 }
        val byId = habits.associateBy { it.id }
        return habitLogs.filter { log ->
            val habit = byId[log.habitId] ?: return@filter false
            if (!includeTrashed && habit.isTrashed) return@filter false
            isLogCompleted(habit, log)
        }
    }

    fun computeStats(
        habit: HabitEntity,
        logs: List<HabitLogEntity>,
        freezes: List<HabitFreezeEntity>,
        today: DateYmd = DateTimeUtil.today()
    ): HabitComputedStats {
        val logMap = logs.associateBy { it.dateIso }
        val todayIso = today.toIsoString()
        val todayLog = logMap[todayIso]
        val parsedFreezes = freezes.mapNotNull { f ->
            val fStart = DateYmd.parse(f.startDateIso) ?: return@mapNotNull null
            val fEnd = f.endDateIso?.let { DateYmd.parse(it) }
            f to (fStart to fEnd)
        }
        val todayFreeze = parsedFreezes.firstOrNull { (_, range) ->
            val (fStart, fEnd) = range
            today >= fStart && (fEnd == null || today <= fEnd)
        }?.first
        val scheduledDays = scheduledWeekdays(habit)

        val checkInLogs = logs.filter { isLogCompleted(habit, it) }
        val totalCheckIns = checkInLogs.size

        val start = DateYmd.parse(habit.createdDateIso) ?: today
        val effectiveStart = minOf(start, checkInLogs.mapNotNull { DateYmd.parse(it.dateIso) }.minOrNull() ?: start)

        // Forward scan for longest streak and current streak
        var longest = 0
        var running = 0
        var cursor = effectiveStart
        var safety = 0
        while (cursor <= today && safety++ < 4000) {
            val iso = cursor.toIsoString()
            val log = logMap[iso]
            val frozen = parsedFreezes.any { (_, range) ->
                val (fStart, fEnd) = range
                cursor >= fStart && (fEnd == null || cursor <= fEnd)
            }
            val scheduled = cursor.dayOfWeekIso() in scheduledDays

            when {
                isLogCompleted(habit, log) -> {
                    running += 1
                    if (running > longest) longest = running
                }
                frozen -> {
                    // neutral
                }
                log != null && log.isSkipped -> {
                    // neutral
                }
                !scheduled -> {
                    // neutral
                }
                cursor == today -> {
                    // today not yet checked does NOT break streak
                }
                else -> {
                    running = 0
                }
            }
            cursor = cursor.plusDays(1)
        }

        val currentStreak = running

        // Cycle progress
        var cycleDone = 0
        var cycleCompleted = false
        val goalDays = habit.goalDays
        if (goalDays != null && goalDays > 0) {
            val cycleStart = habit.cycleStartDateIso?.let { DateYmd.parse(it) } ?: start
            cycleDone = checkInLogs.count {
                val d = DateYmd.parse(it.dateIso)
                d != null && d >= cycleStart && d <= today
            }
            cycleCompleted = cycleDone >= goalDays
        }

        val todayVal = if (todayLog != null && !todayLog.isSkipped) todayLog.value else 0
        val isTodayChecked = if (habit.isNumeric) todayVal >= habit.targetValue.coerceAtLeast(1) else todayVal > 0

        return HabitComputedStats(
            currentStreak = currentStreak,
            longestStreak = longest,
            totalCheckIns = totalCheckIns,
            todayValue = todayVal,
            isTodayChecked = isTodayChecked,
            isTodaySkipped = todayLog?.isSkipped == true,
            isTodayFrozen = todayFreeze != null,
            activeFreezeEndIso = todayFreeze?.endDateIso,
            cycleDaysDone = cycleDone,
            isCycleCompleted = cycleCompleted
        )
    }

    fun dayState(
        habit: HabitEntity,
        date: DateYmd,
        logMap: Map<String, HabitLogEntity>,
        freezes: List<HabitFreezeEntity>,
        today: DateYmd = DateTimeUtil.today()
    ): HabitDayState {
        if (date > today) return HabitDayState.FUTURE
        val log = logMap[date.toIsoString()]
        if (isLogCompleted(habit, log)) return HabitDayState.CHECKED
        if (isFrozenOn(freezes, date) != null) return HabitDayState.FROZEN
        if (log != null && log.isSkipped) return HabitDayState.SKIPPED
        if (!isScheduledDay(habit, date)) return HabitDayState.UNSCHEDULED
        return HabitDayState.MISSED_OR_PENDING
    }
}
