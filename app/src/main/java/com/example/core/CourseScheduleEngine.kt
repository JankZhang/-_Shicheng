package com.example.core

import com.example.data.local.CourseEntity
import com.example.data.local.PeriodTimeEntity

data class PeriodSlot(
    val period: Int,
    val startHm: String,
    val endHm: String
)

data class SemesterWeekInfo(
    val isConfigured: Boolean,
    val semesterMonday: DateYmd?,
    val currentWeek: Int,       // >= 1 for display
    val isBeforeSemester: Boolean,
    val daysUntilSemester: Int
)

/**
 * Logical parent course grouping all linked schedule slots (sub-sessions),
 * whether linked by an explicit shared [groupKey] (allowing different titles)
 * or legacy same-name matching.
 */
data class CourseGroup(
    val groupKey: String,
    val name: String,
    val colorArgb: Long,
    val primaryTeacher: String,
    val reminderMinutes: Int,
    val sessions: List<CourseEntity>,
    val allActiveWeeks: List<Int>
) {
    val sessionCount: Int get() = sessions.size
    val distinctNames: List<String>
        get() = sessions.map { it.name.trim() }.filter { it.isNotBlank() }.distinct()
    val displayTitle: String
        get() {
            val names = distinctNames
            return when {
                names.isEmpty() -> name
                names.size == 1 -> names.first()
                names.size == 2 -> "${names[0]} / ${names[1]}"
                else -> "${names[0]} / ${names[1]} 等${names.size}门"
            }
        }
    val distinctLocations: List<String>
        get() = sessions.map { it.location.trim() }.filter { it.isNotBlank() }.distinct()
    val distinctTeachers: List<String>
        get() = sessions.map { it.teacher.trim() }.filter { it.isNotBlank() }.distinct()
}

object CourseScheduleEngine {
    const val MAX_WEEKS = 30

    val DEFAULT_PERIODS: List<PeriodSlot> = listOf(
        PeriodSlot(1, "08:00", "08:45"),
        PeriodSlot(2, "08:55", "09:40"),
        PeriodSlot(3, "10:00", "10:45"),
        PeriodSlot(4, "10:55", "11:40"),
        PeriodSlot(5, "14:00", "14:45"),
        PeriodSlot(6, "14:55", "15:40"),
        PeriodSlot(7, "16:00", "16:45"),
        PeriodSlot(8, "16:55", "17:40"),
        PeriodSlot(9, "19:00", "19:45"),
        PeriodSlot(10, "19:55", "20:40"),
        PeriodSlot(11, "20:50", "21:35"),
        PeriodSlot(12, "21:40", "22:25")
    )

    fun resolvePeriodMap(custom: List<PeriodTimeEntity>): Map<Int, PeriodSlot> {
        val map = DEFAULT_PERIODS.associateBy { it.period }.toMutableMap()
        custom.forEach { pt ->
            if (pt.period in 1..12 && TimeHm.parse(pt.startHm) != null && TimeHm.parse(pt.endHm) != null) {
                map[pt.period] = PeriodSlot(pt.period, pt.startHm, pt.endHm)
            }
        }
        return map
    }

    private fun toMinutes(hm: String): Int? = TimeHm.parse(hm)?.let { it.hour * 60 + it.minute }

    private fun fromMinutes(totalMinutes: Int): String {
        val clamped = totalMinutes.coerceIn(0, 23 * 60 + 59)
        return TimeHm(clamped / 60, clamped % 60).toHmString()
    }

    /**
     * Updates [editedPeriod] to [newStartHm]..[newEndHm] and automatically shifts any later
     * period forward whenever its start time conflicts with the previous period's end time.
     * Also shifts [editedPeriod] itself if it overlaps with [editedPeriod - 1]'s end time.
     * Returns only the periods that were edited or auto-shifted (always starting with [editedPeriod]).
     */
    fun cascadePeriodTimes(
        currentMap: Map<Int, PeriodSlot>,
        editedPeriod: Int,
        newStartHm: String,
        newEndHm: String,
        defaultBreakMinutes: Int = 10
    ): List<PeriodSlot> {
        if (editedPeriod !in 1..12) return emptyList()
        val parsedStart = toMinutes(newStartHm) ?: return emptyList()
        val parsedEnd = toMinutes(newEndHm) ?: return emptyList()

        val working = DEFAULT_PERIODS.associateBy { it.period }.toMutableMap()
        currentMap.forEach { (k, v) -> if (k in 1..12) working[k] = v }

        val origEdited = working[editedPeriod] ?: DEFAULT_PERIODS[editedPeriod - 1]
        val origEditedDur = ((toMinutes(origEdited.endHm) ?: 525) - (toMinutes(origEdited.startHm) ?: 480))
            .coerceIn(15, 240)

        var startMin = parsedStart.coerceIn(0, 23 * 60 + 58)
        var endMin = if (parsedEnd > startMin) {
            parsedEnd.coerceAtMost(23 * 60 + 59)
        } else {
            (startMin + origEditedDur).coerceAtMost(23 * 60 + 59)
        }
        val editedDur = (endMin - startMin).coerceIn(1, 240)

        // If editedPeriod conflicts with the preceding period's end time, shift editedPeriod forward
        if (editedPeriod > 1) {
            val prevSlot = working[editedPeriod - 1]
            val prevEnd = prevSlot?.let { toMinutes(it.endHm) }
            if (prevEnd != null && startMin < prevEnd) {
                startMin = if (prevEnd + defaultBreakMinutes + editedDur <= 23 * 60 + 59) {
                    prevEnd + defaultBreakMinutes
                } else {
                    prevEnd.coerceAtMost(23 * 60 + 58)
                }
                endMin = (startMin + editedDur).coerceAtMost(23 * 60 + 59)
            }
        }

        val updatedSlots = mutableListOf<PeriodSlot>()
        val editedSlot = PeriodSlot(editedPeriod, fromMinutes(startMin), fromMinutes(endMin))
        working[editedPeriod] = editedSlot
        updatedSlots += editedSlot

        var prevEnd = endMin
        for (p in (editedPeriod + 1)..12) {
            val slot = working[p] ?: DEFAULT_PERIODS[p - 1]
            val sMin = toMinutes(slot.startHm) ?: continue
            val eMin = toMinutes(slot.endHm) ?: continue
            val dur = (eMin - sMin).coerceIn(15, 240)
            if (sMin < prevEnd) {
                val shiftedStart = if (prevEnd + defaultBreakMinutes + dur <= 23 * 60 + 59) {
                    prevEnd + defaultBreakMinutes
                } else {
                    prevEnd.coerceAtMost(23 * 60 + 58)
                }
                val shiftedEnd = (shiftedStart + dur).coerceAtMost(23 * 60 + 59)
                val nextSlot = PeriodSlot(p, fromMinutes(shiftedStart), fromMinutes(shiftedEnd))
                working[p] = nextSlot
                updatedSlots += nextSlot
                prevEnd = shiftedEnd
            } else {
                prevEnd = eMin
            }
        }
        return updatedSlots
    }

    /**
     * Picks a default color for a newly created course (including linked sessions) that differs
     * from all colors currently used by active courses and any [extraExcludedColors].
     * If every color in [palette] is already used, selects the least-used color (avoiding
     * [extraExcludedColors] whenever possible).
     */
    fun pickDistinctCourseColor(
        existingCourses: List<CourseEntity>,
        palette: List<Long>,
        extraExcludedColors: Set<Long> = emptySet()
    ): Long {
        if (palette.isEmpty()) return 0xFF1E4ED8L
        val counts = mutableMapOf<Long, Int>()
        existingCourses.asSequence()
            .filter { !it.isTrashed }
            .forEach { c -> counts[c.colorArgb] = (counts[c.colorArgb] ?: 0) + 1 }

        val completelyUnused = palette.firstOrNull { color ->
            (counts[color] ?: 0) == 0 && color !in extraExcludedColors
        }
        if (completelyUnused != null) return completelyUnused

        return palette.minWith(
            compareBy<Long> { counts[it] ?: 0 }
                .thenBy { if (it in extraExcludedColors) 1 else 0 }
                .thenBy { palette.indexOf(it) }
        )
    }

    fun computeSemesterInfo(semesterStartIso: String, today: DateYmd = DateTimeUtil.today()): SemesterWeekInfo {
        val parsed = DateYmd.parse(semesterStartIso)
        if (parsed == null) {
            return SemesterWeekInfo(
                isConfigured = false,
                semesterMonday = null,
                currentWeek = 1,
                isBeforeSemester = false,
                daysUntilSemester = 0
            )
        }
        val monday = DateTimeUtil.startOfWeek(parsed, 1)
        val todayMonday = DateTimeUtil.startOfWeek(today, 1)
        val diffDays = DateTimeUtil.daysBetween(monday, today)
        return if (diffDays < 0) {
            SemesterWeekInfo(
                isConfigured = true,
                semesterMonday = monday,
                currentWeek = 1,
                isBeforeSemester = true,
                daysUntilSemester = -diffDays
            )
        } else {
            val weeks = (DateTimeUtil.daysBetween(monday, todayMonday) / 7) + 1
            SemesterWeekInfo(
                isConfigured = true,
                semesterMonday = monday,
                currentWeek = weeks.coerceAtLeast(1),
                isBeforeSemester = false,
                daysUntilSemester = 0
            )
        }
    }

    /**
     * Returns the exact 7 dates (Mon..Sun) for any viewed week number.
     */
    fun datesForWeek(semesterInfo: SemesterWeekInfo, viewedWeek: Int, today: DateYmd = DateTimeUtil.today()): List<DateYmd> {
        val baseMonday = semesterInfo.semesterMonday ?: DateTimeUtil.startOfWeek(today, 1)
        val targetMonday = baseMonday.plusDays((viewedWeek - 1) * 7)
        return (0 until 7).map { targetMonday.plusDays(it) }
    }

    fun parseCustomWeeks(csv: String): List<Int> {
        if (csv.isBlank()) return emptyList()
        return csv.split(',')
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 1..MAX_WEEKS }
            .distinct()
            .sorted()
    }

    fun encodeCustomWeeks(weeks: Collection<Int>): String =
        weeks.filter { it in 1..MAX_WEEKS }.distinct().sorted().joinToString(",")

    fun resolvedWeeks(course: CourseEntity): List<Int> {
        val custom = parseCustomWeeks(course.customWeeksCsv)
        if (custom.isNotEmpty()) return custom
        val s = course.startWeek.coerceIn(1, MAX_WEEKS)
        val e = course.endWeek.coerceIn(s, MAX_WEEKS)
        return (s..e).filter { week ->
            when (course.weekType) {
                1 -> week % 2 == 1
                2 -> week % 2 == 0
                else -> true
            }
        }
    }

    /**
     * Derives legacy-compatible (startWeek, endWeek, weekType) from an arbitrary week selection.
     */
    fun inferWeekSummaryFields(weeks: Collection<Int>): Triple<Int, Int, Int> {
        val sorted = weeks.filter { it in 1..MAX_WEEKS }.distinct().sorted()
        if (sorted.isEmpty()) return Triple(1, 16, 0)
        val minW = sorted.first()
        val maxW = sorted.last()
        val allRange = (minW..maxW).toList()
        val oddRange = allRange.filter { it % 2 == 1 }
        val evenRange = allRange.filter { it % 2 == 0 }
        val type = when {
            sorted == allRange -> 0
            sorted == oddRange -> 1
            sorted == evenRange -> 2
            else -> 3
        }
        return Triple(minW, maxW, type)
    }

    fun formatWeeksSummary(course: CourseEntity): String = formatWeeksSummary(resolvedWeeks(course))

    fun formatWeeksSummary(weeks: Collection<Int>): String {
        val sorted = weeks.filter { it in 1..MAX_WEEKS }.distinct().sorted()
        if (sorted.isEmpty()) return "未选周次"
        if (sorted.size == 1) return "第${sorted.first()}周"
        val (minW, maxW, type) = inferWeekSummaryFields(sorted)
        return when (type) {
            0 -> "第${minW}-${maxW}周（每周）"
            1 -> "第${minW}-${maxW}周（单周）"
            2 -> "第${minW}-${maxW}周（双周）"
            else -> {
                val runs = mutableListOf<String>()
                var runStart = sorted.first()
                var prev = sorted.first()
                for (i in 1 until sorted.size) {
                    val cur = sorted[i]
                    if (cur == prev + 1) {
                        prev = cur
                    } else {
                        runs += if (runStart == prev) "$runStart" else "$runStart-$prev"
                        runStart = cur
                        prev = cur
                    }
                }
                runs += if (runStart == prev) "$runStart" else "$runStart-$prev"
                "第${runs.joinToString(", ")}周"
            }
        }
    }

    fun isCourseActiveInWeek(course: CourseEntity, week: Int): Boolean {
        if (week !in 1..MAX_WEEKS) return false
        val custom = parseCustomWeeks(course.customWeeksCsv)
        if (custom.isNotEmpty()) return week in custom
        if (week < course.startWeek || week > course.endWeek) return false
        return when (course.weekType) {
            1 -> week % 2 == 1
            2 -> week % 2 == 0
            else -> true
        }
    }

    fun findConflicts(candidate: CourseEntity, allCourses: List<CourseEntity>): List<CourseEntity> {
        val candWeeks = resolvedWeeks(candidate).toSet()
        if (candWeeks.isEmpty()) return emptyList()
        return allCourses.filter { other ->
            if (other.isTrashed) return@filter false
            if (other.id != 0L && other.id == candidate.id) return@filter false
            if (other.dayOfWeek != candidate.dayOfWeek) return@filter false
            val periodOverlap = candidate.startPeriod <= other.endPeriod && other.startPeriod <= candidate.endPeriod
            if (!periodOverlap) return@filter false
            val otherWeeks = resolvedWeeks(other)
            otherWeeks.any { it in candWeeks }
        }
    }

    fun weekTypeLabel(weekType: Int): String = when (weekType) {
        1 -> "单周"
        2 -> "双周"
        3 -> "自定义周"
        else -> "每周"
    }

    fun normalizeCourseName(name: String): String = name.trim()

    fun effectiveGroupKey(course: CourseEntity): String {
        val explicit = course.groupKey.trim()
        if (explicit.isNotEmpty()) return explicit
        return "name:${normalizeCourseName(course.name).ifEmpty { "(未命名课程)" }}"
    }

    fun generateGroupKey(): String = "grp_${java.util.UUID.randomUUID()}"

    fun findCoursesByName(name: String, allCourses: List<CourseEntity>): List<CourseEntity> {
        val key = normalizeCourseName(name)
        if (key.isEmpty()) return emptyList()
        return allCourses
            .filter { !it.isTrashed && normalizeCourseName(it.name) == key }
            .sortedWith(compareBy<CourseEntity> { it.dayOfWeek }.thenBy { it.startPeriod }.thenBy { it.id })
    }

    fun findCoursesInGroup(groupKey: String, allCourses: List<CourseEntity>): List<CourseEntity> {
        val key = groupKey.trim()
        if (key.isEmpty()) return emptyList()
        return allCourses
            .filter { !it.isTrashed && effectiveGroupKey(it) == key }
            .sortedWith(compareBy<CourseEntity> { it.dayOfWeek }.thenBy { it.startPeriod }.thenBy { it.id })
    }

    fun siblingCoursesOf(course: CourseEntity, allCourses: List<CourseEntity>): List<CourseEntity> =
        findCoursesInGroup(effectiveGroupKey(course), allCourses).filter { it.id != course.id }

    fun groupCoursesByName(courses: List<CourseEntity>): List<CourseGroup> {
        val active = courses.filter { !it.isTrashed }
        val grouped = linkedMapOf<String, MutableList<CourseEntity>>()
        active.sortedWith(compareBy<CourseEntity> { it.dayOfWeek }.thenBy { it.startPeriod }.thenBy { it.id })
            .forEach { c ->
                val key = effectiveGroupKey(c)
                grouped.getOrPut(key) { mutableListOf() }.add(c)
            }
        return grouped.map { (groupKey, sessions) ->
            val first = sessions.first()
            val displayName = sessions.firstOrNull { it.name.isNotBlank() }?.name?.trim() ?: "(未命名课程)"
            val teacher = sessions.firstOrNull { it.teacher.isNotBlank() }?.teacher ?: ""
            val reminder = sessions.firstOrNull { it.reminderMinutes >= 0 }?.reminderMinutes ?: first.reminderMinutes
            val mergedWeeks = sessions.flatMap { resolvedWeeks(it) }.distinct().sorted()
            CourseGroup(
                groupKey = groupKey,
                name = displayName,
                colorArgb = first.colorArgb,
                primaryTeacher = teacher,
                reminderMinutes = reminder,
                sessions = sessions,
                allActiveWeeks = mergedWeeks
            )
        }
    }

    fun coursesForDate(
        courses: List<CourseEntity>,
        semesterStartIso: String,
        date: DateYmd = DateTimeUtil.today()
    ): Pair<Int, List<CourseEntity>> {
        val info = computeSemesterInfo(semesterStartIso, date)
        if (info.isBeforeSemester) return info.currentWeek to emptyList()
        val dow = date.dayOfWeekIso()
        val matching = courses
            .filter { !it.isTrashed && it.dayOfWeek == dow && isCourseActiveInWeek(it, info.currentWeek) }
            .sortedBy { it.startPeriod }
        return info.currentWeek to matching
    }
}
