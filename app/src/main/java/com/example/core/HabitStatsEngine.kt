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
        val todayEpoch = today.toEpochDay()
        val start = DateYmd.parse(habit.createdDateIso) ?: today
        val startEpoch = start.toEpochDay()
        val goalDays = habit.goalDays
        val cycleStartEpoch = if (goalDays != null && goalDays > 0) {
            (habit.cycleStartDateIso?.let { DateYmd.parse(it) } ?: start).toEpochDay()
        } else {
            Long.MAX_VALUE
        }

        val logByEpoch = HashMap<Long, HabitLogEntity>(logs.size * 2)
        var totalCheckIns = 0
        var earliestCheckInEpoch = startEpoch
        var cycleDone = 0
        logs.forEach { log ->
            val d = DateYmd.parse(log.dateIso) ?: return@forEach
            val ep = d.toEpochDay()
            logByEpoch[ep] = log
            if (isLogCompleted(habit, log)) {
                totalCheckIns++
                if (ep < earliestCheckInEpoch) earliestCheckInEpoch = ep
                if (goalDays != null && goalDays > 0 && ep >= cycleStartEpoch && ep <= todayEpoch) {
                    cycleDone++
                }
            }
        }

        val todayLog = logByEpoch[todayEpoch]
        val freezeStarts = LongArray(freezes.size)
        val freezeEnds = LongArray(freezes.size)
        var freezeCount = 0
        var todayFreeze: HabitFreezeEntity? = null
        freezes.forEach { f ->
            val fStart = DateYmd.parse(f.startDateIso) ?: return@forEach
            val fEnd = f.endDateIso?.let { DateYmd.parse(it) }
            val sEp = fStart.toEpochDay()
            val eEp = fEnd?.toEpochDay() ?: Long.MAX_VALUE
            freezeStarts[freezeCount] = sEp
            freezeEnds[freezeCount] = eEp
            freezeCount++
            if (todayFreeze == null && todayEpoch >= sEp && todayEpoch <= eEp) {
                todayFreeze = f
            }
        }

        var scheduledMask = 0
        scheduledWeekdays(habit).forEach { dow ->
            if (dow in 1..7) scheduledMask = scheduledMask or (1 shl dow)
        }

        // Forward scan for longest streak and current streak (pure epochDay arithmetic, zero string allocations)
        var longest = 0
        var running = 0
        var curEpoch = earliestCheckInEpoch
        var safety = 0
        while (curEpoch <= todayEpoch && safety++ < 4000) {
            val log = logByEpoch[curEpoch]
            var frozen = false
            for (i in 0 until freezeCount) {
                if (curEpoch >= freezeStarts[i] && curEpoch <= freezeEnds[i]) {
                    frozen = true
                    break
                }
            }
            val dow = (((curEpoch + 3L) % 7L + 7L) % 7L).toInt() + 1
            val scheduled = (scheduledMask and (1 shl dow)) != 0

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
                curEpoch == todayEpoch -> {
                    // today not yet checked does NOT break streak
                }
                else -> {
                    running = 0
                }
            }
            curEpoch++
        }

        val currentStreak = running
        val cycleCompleted = goalDays != null && goalDays > 0 && cycleDone >= goalDays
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
