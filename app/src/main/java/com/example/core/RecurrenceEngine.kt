package com.example.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Unified Recurrence Engine supporting Solar, Weekday, MonthlyLastDay, YearlyNthWeekday,
 * LunarYearly(custom month/day), LunarMonthly15, and custom RRULE syntax.
 *
 * Confirmed rules:
 * - Exception dates do NOT consume COUNT.
 * - Exception warning at 190, visible block at 200 (no silent truncation).
 * - Max 5000 expanded instances, 5-year lookahead for next occurrence.
 */
object RecurrenceEngine {
    const val EXCEPTION_WARN_THRESHOLD = 190
    const val EXCEPTION_MAX_LIMIT = 200
    const val MAX_EXPAND_INSTANCES = 5000
    const val MAX_LOOKAHEAD_YEARS = 5
    private val BYDAY_TOKEN_REGEX = Regex("^(-?[1-5])?(MO|TU|WE|TH|FR|SA|SU)$")

    enum class PresetType(val label: String) {
        NONE("不重复"),
        DAILY("每天"),
        WEEKDAYS("工作日（周一至周五）"),
        WEEKLY("每周"),
        MONTHLY("每月"),
        YEARLY("每年"),
        YEARLY_NTH_WEEKDAY("每年第N个星期X"),
        LUNAR_YEARLY("农历每年（自定义月日）"),
        LUNAR_MONTHLY("农历每月（自定义日期）"),
        CUSTOM("自定义间隔")
    }

    sealed class ParsedRule {
        data object None : ParsedRule()
        data class Solar(
            val freq: String, // DAILY, WEEKLY, MONTHLY, YEARLY
            val interval: Int = 1,
            val byDays: List<Int> = emptyList(), // 1..7 ISO
            val byMonth: Int? = null,
            val byMonthDay: Int? = null, // -1 means last day of month
            val bySetPos: Int? = null,   // 1..5 or -1 (last)
            val count: Int? = null,
            val until: DateYmd? = null
        ) : ParsedRule()

        data class LunarYearly(
            val month: Int,
            val day: Int,
            val count: Int? = null,
            val until: DateYmd? = null
        ) : ParsedRule()

        data class LunarMonthly(
            val day: Int,
            val count: Int? = null,
            val until: DateYmd? = null
        ) : ParsedRule()
    }

    fun validateRule(rawRule: String?): String? {
        if (rawRule.isNullOrBlank()) return null
        return if (parse(rawRule) == null) {
            "无法识别该重复规则，请重新选择重复条件"
        } else null
    }

    fun parse(rawRule: String?): ParsedRule? {
        val text = rawRule?.trim().orEmpty()
        if (text.isEmpty()) return ParsedRule.None

        // Lunar formats: LUNAR:YEARLY:08-15[;UNTIL=2028-01-01][;COUNT=5] or LUNAR:MONTHLY:15
        if (text.uppercase().startsWith("LUNAR:")) {
            val segments = text.split(";").map { it.trim() }.filter { it.isNotEmpty() }
            val head = segments.first().uppercase()
            var count: Int? = null
            var until: DateYmd? = null
            for (seg in segments.drop(1)) {
                val kv = seg.split("=", limit = 2)
                if (kv.size != 2) return null
                when (kv[0].uppercase()) {
                    "COUNT" -> count = kv[1].toIntOrNull()?.takeIf { it > 0 } ?: return null
                    "UNTIL" -> until = DateYmd.parse(kv[1]) ?: return null
                }
            }
            val headParts = head.split(":")
            return when {
                headParts.size == 3 && headParts[1] == "YEARLY" -> {
                    val md = headParts[2].split("-")
                    val m = md.getOrNull(0)?.toIntOrNull() ?: return null
                    val d = md.getOrNull(1)?.toIntOrNull() ?: return null
                    if (m !in 1..12 || d !in 1..30) return null
                    ParsedRule.LunarYearly(m, d, count, until)
                }
                headParts.size == 3 && headParts[1] == "MONTHLY" -> {
                    val d = headParts[2].toIntOrNull() ?: return null
                    if (d !in 1..30) return null
                    ParsedRule.LunarMonthly(d, count, until)
                }
                else -> null
            }
        }

        // Standard RRULE subset: FREQ=...;INTERVAL=...;BYDAY=...;BYMONTH=...;BYMONTHDAY=...;BYSETPOS=...;COUNT=...;UNTIL=...
        val normalized = if (text.startsWith("RRULE:", ignoreCase = true)) {
            text.substring(6).trim()
        } else {
            text
        }
        val parts = normalized.split(";").map { it.trim() }.filter { it.isNotEmpty() }
        var freq: String? = null
        var interval = 1
        var byDays = emptyList<Int>()
        var byMonth: Int? = null
        var byMonthDay: Int? = null
        var bySetPos: Int? = null
        var count: Int? = null
        var until: DateYmd? = null

        for (p in parts) {
            val kv = p.split("=", limit = 2)
            if (kv.size != 2) return null
            val k = kv[0].uppercase()
            val v = kv[1].uppercase()
            when (k) {
                "FREQ" -> {
                    if (v !in setOf("DAILY", "WEEKLY", "MONTHLY", "YEARLY")) return null
                    freq = v
                }
                "INTERVAL" -> interval = v.toIntOrNull()?.takeIf { it in 1..366 } ?: return null
                "BYDAY" -> {
                    val parsedDays = mutableListOf<Int>()
                    val seenOrdinals = mutableSetOf<Int>()
                    for (token in v.split(",")) {
                        val trimmed = token.trim()
                        val m = BYDAY_TOKEN_REGEX.matchEntire(trimmed) ?: return null
                        if (m.groupValues[1].isNotEmpty()) {
                            val ord = m.groupValues[1].toIntOrNull()?.takeIf { it in -5..5 && it != 0 } ?: return null
                            seenOrdinals.add(ord)
                            if (seenOrdinals.size > 1) return null
                            bySetPos = ord
                        }
                        val dow = tokenToDow(m.groupValues[2]) ?: return null
                        parsedDays.add(dow)
                    }
                    byDays = parsedDays.distinct().sorted()
                }
                "BYMONTH" -> byMonth = v.toIntOrNull()?.takeIf { it in 1..12 } ?: return null
                "BYMONTHDAY" -> byMonthDay = v.toIntOrNull()?.takeIf { it == -1 || it in 1..31 } ?: return null
                "BYSETPOS" -> bySetPos = v.toIntOrNull()?.takeIf { it in -31..31 && it != 0 } ?: return null
                "COUNT" -> count = v.toIntOrNull()?.takeIf { it > 0 } ?: return null
                "UNTIL" -> {
                    until = DateYmd.parse(v) ?: parseCompactDate(v) ?: return null
                }
            }
        }
        val validFreq = freq ?: return null
        return ParsedRule.Solar(
            freq = validFreq,
            interval = interval,
            byDays = byDays,
            byMonth = byMonth,
            byMonthDay = byMonthDay,
            bySetPos = bySetPos,
            count = count,
            until = until
        )
    }

    private fun parseCompactDate(v: String): DateYmd? {
        if (v.length < 8) return null
        for (i in 0 until 8) {
            if (v[i] !in '0'..'9') return null
        }
        val y = (v[0] - '0') * 1000 + (v[1] - '0') * 100 + (v[2] - '0') * 10 + (v[3] - '0')
        val m = (v[4] - '0') * 10 + (v[5] - '0')
        val d = (v[6] - '0') * 10 + (v[7] - '0')
        if (y !in 1900..2100 || m !in 1..12) return null
        if (d !in 1..DateTimeUtil.daysInMonth(y, m)) return null
        return DateYmd(y, m, d)
    }

    private fun tokenToDow(tok: String): Int? = when (tok) {
        "MO" -> 1; "TU" -> 2; "WE" -> 3; "TH" -> 4; "FR" -> 5; "SA" -> 6; "SU" -> 7
        else -> null
    }

    fun dowToToken(iso: Int): String = when (iso) {
        1 -> "MO"; 2 -> "TU"; 3 -> "WE"; 4 -> "TH"; 5 -> "FR"; 6 -> "SA"; 7 -> "SU"
        else -> "MO"
    }

    fun maxSolarDayForMonth(month: Int): Int = when (month.coerceIn(1, 12)) {
        2 -> 29
        4, 6, 9, 11 -> 30
        else -> 31
    }

    fun buildRuleForPreset(
        preset: PresetType,
        anchorDate: DateYmd,
        lunarMonth: Int = 1,
        lunarDay: Int = 1,
        yearlyMonth: Int = anchorDate.month,
        yearlyNth: Int = 1,
        yearlyWeekday: Int = anchorDate.dayOfWeekIso(),
        weeklyDays: Collection<Int> = listOf(anchorDate.dayOfWeekIso()),
        monthlyDay: Int = anchorDate.day,
        yearlyFixedMonth: Int = anchorDate.month,
        yearlyFixedDay: Int = anchorDate.day,
        count: Int? = null,
        until: DateYmd? = null
    ): String? = when (preset) {
        PresetType.NONE -> null
        PresetType.DAILY -> "FREQ=DAILY"
        PresetType.WEEKLY -> {
            val sortedDays = weeklyDays.map { it.coerceIn(1, 7) }.distinct().sorted()
                .ifEmpty { listOf(anchorDate.dayOfWeekIso()) }
            "FREQ=WEEKLY;BYDAY=${sortedDays.joinToString(",") { dowToToken(it) }}"
        }
        PresetType.MONTHLY -> "FREQ=MONTHLY;BYMONTHDAY=${monthlyDay.coerceIn(1, 31)}"
        PresetType.YEARLY -> {
            val m = yearlyFixedMonth.coerceIn(1, 12)
            val d = yearlyFixedDay.coerceIn(1, maxSolarDayForMonth(m))
            "FREQ=YEARLY;BYMONTH=$m;BYMONTHDAY=$d"
        }
        PresetType.YEARLY_NTH_WEEKDAY -> "FREQ=YEARLY;BYMONTH=$yearlyMonth;BYDAY=${yearlyNth}${dowToToken(yearlyWeekday)}"
        PresetType.WEEKDAYS -> "FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR"
        PresetType.LUNAR_YEARLY -> buildLunarYearlyRule(lunarMonth, lunarDay, count, until)
        PresetType.LUNAR_MONTHLY -> buildLunarMonthlyRule(lunarDay, count, until)
        PresetType.CUSTOM -> null
    }

    fun buildLunarYearlyRule(
        month: Int,
        day: Int,
        count: Int? = null,
        until: DateYmd? = null
    ): String {
        val base = String.format(Locale.US, "LUNAR:YEARLY:%02d-%02d", month.coerceIn(1, 12), day.coerceIn(1, 30))
        return appendRuleBounds(base, count, until)
    }

    fun buildLunarMonthlyRule(
        day: Int,
        count: Int? = null,
        until: DateYmd? = null
    ): String {
        val base = String.format(Locale.US, "LUNAR:MONTHLY:%02d", day.coerceIn(1, 30))
        return appendRuleBounds(base, count, until)
    }

    private fun appendRuleBounds(base: String, count: Int?, until: DateYmd?): String = when {
        count != null -> "$base;COUNT=${count.coerceIn(1, 999)}"
        until != null -> "$base;UNTIL=${until.toIsoString()}"
        else -> base
    }

    private val COMPACT_DATE_REGEX = Regex("^\\d{8}$")
    private val COMPACT_UTC_DATETIME_REGEX = Regex("^\\d{8}T\\d{6}Z$", RegexOption.IGNORE_CASE)

    /**
     * Normalizes an internal solar RRULE string for RFC 5545 consumers (ICS export & Android CalendarProvider).
     * Specifically converts ISO-formatted UNTIL=YYYY-MM-DD into YYYYMMDD (all-day) or UTC YYYYMMDDTHHMMSSZ (timed).
     * Returns null for blank or LUNAR:* rules.
     */
    fun formatRruleForRfc5545(rawRule: String?, isAllDay: Boolean): String? {
        val trimmed = rawRule?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.startsWith("LUNAR:", ignoreCase = true)) return null
        val body = if (trimmed.startsWith("RRULE:", ignoreCase = true)) {
            trimmed.substring(6).trim()
        } else {
            trimmed
        }
        if (body.isEmpty()) return null
        val utcFmt = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val formattedParts = body.split(";")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { segment ->
                val kv = segment.split("=", limit = 2)
                if (kv.size == 2 && kv[0].equals("UNTIL", ignoreCase = true)) {
                    val rawVal = kv[1].trim()
                    val isoDate = DateYmd.parse(rawVal)
                    when {
                        isoDate != null -> {
                            if (isAllDay) {
                                String.format(Locale.US, "UNTIL=%04d%02d%02d", isoDate.year, isoDate.month, isoDate.day)
                            } else {
                                "UNTIL=${utcFmt.format(Date(isoDate.toEndOfDayMillis()))}"
                            }
                        }
                        COMPACT_DATE_REGEX.matches(rawVal) -> {
                            if (isAllDay) {
                                "UNTIL=$rawVal"
                            } else {
                                val d = parseCompactDate(rawVal)
                                if (d != null) "UNTIL=${utcFmt.format(Date(d.toEndOfDayMillis()))}" else "UNTIL=$rawVal"
                            }
                        }
                        COMPACT_UTC_DATETIME_REGEX.matches(rawVal) -> {
                            if (isAllDay) {
                                "UNTIL=${rawVal.substring(0, 8)}"
                            } else {
                                "UNTIL=${rawVal.uppercase(Locale.US)}"
                            }
                        }
                        else -> segment
                    }
                } else {
                    segment
                }
            }
        return formattedParts.joinToString(";").takeIf { it.isNotEmpty() }
    }

    fun buildCustomRule(
        freq: String,
        interval: Int,
        weeklyDays: Collection<Int>,
        monthlyDay: Int,
        yearlyMonth: Int,
        yearlyDay: Int,
        count: Int? = null,
        until: DateYmd? = null
    ): String {
        val safeFreq = freq.uppercase().takeIf { it in setOf("DAILY", "WEEKLY", "MONTHLY", "YEARLY") } ?: "DAILY"
        val safeInterval = interval.coerceIn(1, 99)
        val parts = mutableListOf("FREQ=$safeFreq")
        if (safeInterval > 1) {
            parts.add("INTERVAL=$safeInterval")
        }
        when (safeFreq) {
            "WEEKLY" -> {
                val sorted = weeklyDays.map { it.coerceIn(1, 7) }.distinct().sorted()
                if (sorted.isNotEmpty()) {
                    parts.add("BYDAY=${sorted.joinToString(",") { dowToToken(it) }}")
                }
            }
            "MONTHLY" -> {
                val md = if (monthlyDay == -1) -1 else monthlyDay.coerceIn(1, 31)
                parts.add("BYMONTHDAY=$md")
            }
            "YEARLY" -> {
                val m = yearlyMonth.coerceIn(1, 12)
                val d = yearlyDay.coerceIn(1, maxSolarDayForMonth(m))
                parts.add("BYMONTH=$m")
                parts.add("BYMONTHDAY=$d")
            }
        }
        when {
            count != null -> parts.add("COUNT=${count.coerceIn(1, 999)}")
            until != null -> parts.add("UNTIL=${until.toIsoString()}")
        }
        return parts.joinToString(";")
    }

    fun detectPreset(rawRule: String?): PresetType {
        if (rawRule.isNullOrBlank()) return PresetType.NONE
        val parsed = parse(rawRule) ?: return PresetType.CUSTOM
        return when (parsed) {
            ParsedRule.None -> PresetType.NONE
            is ParsedRule.LunarYearly -> PresetType.LUNAR_YEARLY
            is ParsedRule.LunarMonthly -> PresetType.LUNAR_MONTHLY
            is ParsedRule.Solar -> when {
                parsed.count != null || parsed.until != null || parsed.interval != 1 -> PresetType.CUSTOM
                parsed.freq == "DAILY" && parsed.byDays.isEmpty() -> PresetType.DAILY
                parsed.freq == "WEEKLY" && parsed.byDays == listOf(1, 2, 3, 4, 5) -> PresetType.WEEKDAYS
                parsed.freq == "WEEKLY" -> PresetType.WEEKLY
                parsed.freq == "MONTHLY" && parsed.byDays.isEmpty() && parsed.byMonthDay != -1 -> PresetType.MONTHLY
                parsed.freq == "YEARLY" && parsed.bySetPos != null && parsed.byDays.size == 1 -> PresetType.YEARLY_NTH_WEEKDAY
                parsed.freq == "YEARLY" && parsed.byDays.isEmpty() -> PresetType.YEARLY
                else -> PresetType.CUSTOM
            }
        }
    }

    fun humanSummary(rawRule: String?): String {
        if (rawRule.isNullOrBlank()) return "不重复"
        val parsed = parse(rawRule) ?: return "自定义重复"
        fun appendBounds(base: String, until: DateYmd?, count: Int?): String {
            val suffix = buildString {
                until?.let { append("，至${it.toIsoString()}") }
                count?.let { append("，共${it}次") }
            }
            return base + suffix
        }
        return when (parsed) {
            ParsedRule.None -> "不重复"
            is ParsedRule.LunarYearly -> appendBounds(
                "农历每年${LunarCalendar.monthNameCn(parsed.month)}${LunarCalendar.dayNameCn(parsed.day)}",
                parsed.until,
                parsed.count
            )
            is ParsedRule.LunarMonthly -> appendBounds(
                "农历每月${LunarCalendar.dayNameCn(parsed.day)}",
                parsed.until,
                parsed.count
            )
            is ParsedRule.Solar -> {
                val base = when {
                    parsed.freq == "DAILY" && parsed.interval == 1 -> "每天"
                    parsed.freq == "DAILY" -> "每${parsed.interval}天"
                    parsed.freq == "WEEKLY" && parsed.interval == 1 && parsed.byDays == listOf(1, 2, 3, 4, 5) -> "工作日"
                    parsed.freq == "WEEKLY" && parsed.interval == 1 && parsed.byDays.isNotEmpty() -> {
                        "每周" + parsed.byDays.joinToString("、") { DateTimeUtil.weekdayShortCn(it) }
                    }
                    parsed.freq == "WEEKLY" && parsed.byDays.isNotEmpty() -> {
                        "每${parsed.interval}周（" + parsed.byDays.joinToString("、") { DateTimeUtil.weekdayShortCn(it) } + "）"
                    }
                    parsed.freq == "WEEKLY" -> "每${parsed.interval}周"
                    parsed.freq == "MONTHLY" && parsed.bySetPos != null && parsed.byDays.isNotEmpty() -> {
                        val prefix = if (parsed.interval == 1) "每月" else "每${parsed.interval}个月"
                        val daysLabel = parsed.byDays.joinToString("、") { DateTimeUtil.weekdayFullCn(it) }
                        "${prefix}${formatOrdinalCn(parsed.bySetPos)}${daysLabel}"
                    }
                    parsed.freq == "MONTHLY" && parsed.byMonthDay == -1 && parsed.interval == 1 -> "每月最后一天"
                    parsed.freq == "MONTHLY" && parsed.byMonthDay == -1 -> "每${parsed.interval}个月最后一天"
                    parsed.freq == "MONTHLY" && parsed.interval == 1 -> {
                        if (parsed.byMonthDay != null) "每月${parsed.byMonthDay}日" else "每月"
                    }
                    parsed.freq == "MONTHLY" -> {
                        if (parsed.byMonthDay != null) "每${parsed.interval}个月${parsed.byMonthDay}日" else "每${parsed.interval}个月"
                    }
                    parsed.freq == "YEARLY" && parsed.bySetPos != null && parsed.byDays.size == 1 && parsed.byMonth != null -> {
                        val nthLabel = formatOrdinalCn(parsed.bySetPos)
                        val prefix = if (parsed.interval == 1) "每年" else "每${parsed.interval}年"
                        "${prefix}${parsed.byMonth}月${nthLabel}${DateTimeUtil.weekdayFullCn(parsed.byDays.first())}"
                    }
                    parsed.freq == "YEARLY" && parsed.interval == 1 -> {
                        if (parsed.byMonth != null && parsed.byMonthDay != null) {
                            "每年${parsed.byMonth}月${parsed.byMonthDay}日"
                        } else {
                            "每年"
                        }
                    }
                    else -> {
                        if (parsed.byMonth != null && parsed.byMonthDay != null) {
                            "每${parsed.interval}年${parsed.byMonth}月${parsed.byMonthDay}日"
                        } else {
                            "每${parsed.interval}年"
                        }
                    }
                }
                appendBounds(base, parsed.until, parsed.count)
            }
        }
    }

    private fun formatOrdinalCn(pos: Int): String = when {
        pos == -1 -> "最后一个"
        pos < -1 -> "倒数第${-pos}个"
        else -> "第${pos}个"
    }

    fun truncateUntil(rawRule: String, exclusiveDate: DateYmd): String {
        val untilDate = exclusiveDate.plusDays(-1)
        val cleaned = rawRule.split(";")
            .map { it.trim() }
            .filter {
                it.isNotEmpty() &&
                    !it.uppercase().startsWith("UNTIL=") &&
                    !it.uppercase().startsWith("COUNT=")
            }
            .joinToString(";")
        if (cleaned.isEmpty()) return ""
        return "$cleaned;UNTIL=${untilDate.toIsoString()}"
    }

    fun parseExceptions(csv: String?): List<DateYmd> {
        if (csv.isNullOrBlank()) return emptyList()
        return csv.split(",").mapNotNull { DateYmd.parse(it) }.distinct().sorted()
    }

    fun serializeExceptions(dates: Collection<DateYmd>): String =
        dates.distinct().sorted().joinToString(",") { it.toIsoString() }

    /**
     * Expand occurrences in [windowStart, windowEnd], excluding exceptionDates.
     * Confirmed rule: exceptionDates do NOT consume COUNT.
     */
    fun expand(
        anchorDate: DateYmd,
        rawRule: String?,
        exceptionDates: Set<DateYmd> = emptySet(),
        windowStart: DateYmd,
        windowEnd: DateYmd,
        maxResults: Int = MAX_EXPAND_INSTANCES
    ): List<DateYmd> {
        val effectiveMax = maxResults.coerceIn(1, MAX_EXPAND_INSTANCES)
        val parsed = parse(rawRule) ?: return if (anchorDate in windowStart..windowEnd && anchorDate !in exceptionDates) listOf(anchorDate) else emptyList()
        if (parsed is ParsedRule.None) {
            return if (anchorDate in windowStart..windowEnd && anchorDate !in exceptionDates) listOf(anchorDate) else emptyList()
        }

        if (windowEnd < windowStart) return emptyList()
        val result = mutableListOf<DateYmd>()
        val maxEnd = windowEnd
        var emittedValidCount = 0
        var iterations = 0
        val maxIterations = 20000

        fun emitCandidate(d: DateYmd, countLimit: Int?, untilLimit: DateYmd?): Boolean {
            if (untilLimit != null && d > untilLimit) return false
            if (d > maxEnd) return false
            if (d < anchorDate) return true
            if (d in exceptionDates) {
                // Exception does NOT consume COUNT!
                return true
            }
            emittedValidCount++
            if (countLimit != null && emittedValidCount > countLimit) return false
            if (d >= windowStart && d <= windowEnd) {
                result.add(d)
                if (result.size >= effectiveMax) return false
            }
            return true
        }

        when (parsed) {
            is ParsedRule.Solar -> {
                val effectiveEnd = parsed.until?.let { minOf(it, maxEnd) } ?: maxEnd
                if (effectiveEnd < anchorDate) return emptyList()
                when (parsed.freq) {
                    "DAILY" -> {
                        var cur = if (parsed.count == null && anchorDate < windowStart) {
                            val diffDays = DateTimeUtil.daysBetween(anchorDate, windowStart)
                            val steps = diffDays / parsed.interval
                            anchorDate.plusDays(steps * parsed.interval)
                        } else {
                            anchorDate
                        }
                        while (cur <= effectiveEnd && iterations++ < maxIterations) {
                            if (!emitCandidate(cur, parsed.count, parsed.until)) break
                            cur = cur.plusDays(parsed.interval)
                        }
                    }
                    "WEEKLY" -> {
                        val days = parsed.byDays.ifEmpty { listOf(anchorDate.dayOfWeekIso()) }
                        val anchorWeekMonday = DateTimeUtil.startOfWeek(anchorDate, 1)
                        val windowWeekMonday = DateTimeUtil.startOfWeek(windowStart, 1)
                        var weekMonday = if (parsed.count == null && anchorWeekMonday < windowWeekMonday) {
                            val diffWeeks = DateTimeUtil.daysBetween(anchorWeekMonday, windowWeekMonday) / 7
                            val steps = diffWeeks / parsed.interval
                            anchorWeekMonday.plusDays(steps * 7 * parsed.interval)
                        } else {
                            anchorWeekMonday
                        }
                        while (weekMonday <= effectiveEnd && iterations++ < maxIterations) {
                            var keepGoing = true
                            for (dow in days) {
                                val cand = weekMonday.plusDays(dow - 1)
                                if (cand < anchorDate) continue
                                if (!emitCandidate(cand, parsed.count, parsed.until)) {
                                    keepGoing = false
                                    break
                                }
                            }
                            if (!keepGoing) break
                            weekMonday = weekMonday.plusDays(7 * parsed.interval)
                        }
                    }
                    "MONTHLY" -> {
                        val anchorMonthStart = DateYmd(anchorDate.year, anchorDate.month, 1)
                        val windowMonthStart = DateYmd(windowStart.year, windowStart.month, 1)
                        var monthCursor = if (parsed.count == null && anchorMonthStart < windowMonthStart) {
                            val diffMonths = (windowStart.year - anchorDate.year) * 12 + (windowStart.month - anchorDate.month)
                            val steps = diffMonths / parsed.interval
                            DateTimeUtil.addMonths(anchorMonthStart, steps * parsed.interval)
                        } else {
                            anchorMonthStart
                        }
                        val targetDay = parsed.byMonthDay ?: anchorDate.day
                        while (monthCursor <= effectiveEnd && iterations++ < maxIterations) {
                            val cands = if (parsed.byDays.isNotEmpty()) {
                                resolveByDaysInMonth(monthCursor.year, monthCursor.month, parsed.byDays, parsed.bySetPos)
                            } else if (targetDay == -1) {
                                listOf(DateYmd(monthCursor.year, monthCursor.month, DateTimeUtil.daysInMonth(monthCursor.year, monthCursor.month)))
                            } else {
                                val maxD = DateTimeUtil.daysInMonth(monthCursor.year, monthCursor.month)
                                if (targetDay <= maxD) listOf(DateYmd(monthCursor.year, monthCursor.month, targetDay)) else emptyList()
                            }
                            var keepGoing = true
                            for (cand in cands) {
                                if (cand < anchorDate) continue
                                if (!emitCandidate(cand, parsed.count, parsed.until)) {
                                    keepGoing = false
                                    break
                                }
                            }
                            if (!keepGoing) break
                            monthCursor = DateTimeUtil.addMonths(monthCursor, parsed.interval)
                        }
                    }
                    "YEARLY" -> {
                        var year = if (parsed.count == null && anchorDate.year < windowStart.year) {
                            val diffYears = windowStart.year - anchorDate.year
                            val steps = diffYears / parsed.interval
                            anchorDate.year + steps * parsed.interval
                        } else {
                            anchorDate.year
                        }
                        val targetMonth = parsed.byMonth ?: anchorDate.month
                        val targetDay = parsed.byMonthDay ?: anchorDate.day
                        while (year <= effectiveEnd.year && iterations++ < maxIterations) {
                            val cands = if (parsed.byDays.isNotEmpty()) {
                                resolveByDaysInMonth(year, targetMonth, parsed.byDays, parsed.bySetPos)
                            } else if (targetDay == -1) {
                                listOf(DateYmd(year, targetMonth, DateTimeUtil.daysInMonth(year, targetMonth)))
                            } else {
                                val maxD = DateTimeUtil.daysInMonth(year, targetMonth)
                                if (targetDay <= maxD) listOf(DateYmd(year, targetMonth, targetDay)) else emptyList()
                            }
                            var keepGoing = true
                            for (cand in cands) {
                                if (cand < anchorDate) continue
                                if (!emitCandidate(cand, parsed.count, parsed.until)) {
                                    keepGoing = false
                                    break
                                }
                            }
                            if (!keepGoing) break
                            year += parsed.interval
                        }
                    }
                }
            }
            is ParsedRule.LunarYearly -> {
                val anchorLunar = LunarCalendar.solarToLunar(anchorDate) ?: return emptyList()
                var ly = if (parsed.count == null && anchorLunar.year < windowStart.year - 1) {
                    (windowStart.year - 1).coerceAtLeast(anchorLunar.year)
                } else {
                    anchorLunar.year
                }
                val endYear = (maxEnd.year + 1).coerceAtMost(2100)
                while (ly <= endYear && iterations++ < 250) {
                    val solar = LunarCalendar.lunarToSolar(ly, parsed.month, parsed.day, isLeap = false)
                        ?: if (parsed.day == 30) LunarCalendar.lunarToSolar(ly, parsed.month, 29, isLeap = false) else null
                    if (solar != null && solar >= anchorDate) {
                        if (!emitCandidate(solar, parsed.count, parsed.until)) break
                    }
                    ly++
                }
            }
            is ParsedRule.LunarMonthly -> {
                val anchorLunar = LunarCalendar.solarToLunar(anchorDate) ?: return emptyList()
                val fastForwardLunar = parsed.count == null && anchorLunar.year < windowStart.year - 1
                var ly = if (fastForwardLunar) (windowStart.year - 1).coerceAtLeast(anchorLunar.year) else anchorLunar.year
                var lm = if (fastForwardLunar) 1 else anchorLunar.month
                val endYear = (maxEnd.year + 1).coerceAtMost(2100)
                while (ly <= endYear && iterations++ < 2500) {
                    val solar = LunarCalendar.lunarToSolar(ly, lm, parsed.day, isLeap = false)
                        ?: if (parsed.day == 30) LunarCalendar.lunarToSolar(ly, lm, 29, isLeap = false) else null
                    if (solar != null && solar >= anchorDate) {
                        if (!emitCandidate(solar, parsed.count, parsed.until)) break
                    }
                    lm++
                    if (lm > 12) {
                        lm = 1
                        ly++
                    }
                }
            }
            ParsedRule.None -> Unit
        }

        return result
    }

    /**
     * Resolves whether an event (single, multi-day, or recurring with cross-midnight/multi-day duration)
     * covers [targetDate], returning the matching occurrence's `(startMillis, endMillis)` or null.
     */
    fun resolveEventOccurrenceOnDate(
        startTime: Long,
        endTime: Long,
        isAllDay: Boolean,
        recurrenceRule: String?,
        exceptionDatesCsv: String?,
        targetDate: DateYmd
    ): Pair<Long, Long>? {
        val anchor = DateTimeUtil.fromMillis(startTime)
        val effectiveEndMs = if (!isAllDay && endTime > startTime) endTime - 1L else endTime
        val rawEndDate = DateTimeUtil.fromMillis(effectiveEndMs).let { if (it < anchor) anchor else it }
        if (recurrenceRule.isNullOrBlank()) {
            return if (targetDate in anchor..rawEndDate) {
                val sMs = if (isAllDay) anchor.toStartOfDayMillis() else startTime
                val eMs = if (isAllDay) rawEndDate.toEndOfDayMillis() else endTime.coerceAtLeast(startTime)
                sMs to eMs
            } else null
        }
        val duration = (endTime - startTime).coerceAtLeast(0L)
        val allDaySpanDays = DateTimeUtil.daysBetween(anchor, rawEndDate).coerceAtLeast(0)
        val spanDays = if (isAllDay) {
            allDaySpanDays.coerceAtMost(14)
        } else {
            ((duration / 86_400_000L).toInt() + 1).coerceIn(1, 14)
        }
        val exceptions = parseExceptions(exceptionDatesCsv).toSet()
        val occStarts = expand(
            anchorDate = anchor,
            rawRule = recurrenceRule,
            exceptionDates = exceptions,
            windowStart = targetDate.plusDays(-spanDays),
            windowEnd = targetDate
        )
        val startHm = if (isAllDay) null else DateTimeUtil.timeFromMillis(startTime)
        for (occStart in occStarts.asReversed()) {
            val sMs = if (isAllDay) occStart.toStartOfDayMillis() else occStart.toMillisAt(startHm!!.hour, startHm.minute)
            val eMs = if (isAllDay) occStart.plusDays(allDaySpanDays).toEndOfDayMillis() else sMs + duration
            val occEndDate = if (isAllDay) {
                occStart.plusDays(allDaySpanDays)
            } else {
                val occEffectiveEndMs = if (eMs > sMs) eMs - 1L else eMs
                DateTimeUtil.fromMillis(occEffectiveEndMs).let { if (it < occStart) occStart else it }
            }
            if (targetDate in occStart..occEndDate) {
                return sMs to eMs
            }
        }
        return null
    }

    fun nextOccurrenceAfter(
        anchorDate: DateYmd,
        afterDate: DateYmd,
        rawRule: String?,
        exceptionDates: Set<DateYmd> = emptySet()
    ): DateYmd? {
        val searchStart = afterDate.plusDays(1)
        val searchEnd = searchStart.plusYears(MAX_LOOKAHEAD_YEARS)
        return expand(anchorDate, rawRule, exceptionDates, searchStart, searchEnd, maxResults = 1).firstOrNull()
    }

    fun previewNextOccurrences(
        anchorDate: DateYmd,
        rawRule: String?,
        exceptionDates: Set<DateYmd> = emptySet(),
        limit: Int = 3
    ): List<DateYmd> {
        if (rawRule.isNullOrBlank() || limit <= 0) return emptyList()
        val end = anchorDate.plusYears(MAX_LOOKAHEAD_YEARS)
        return expand(anchorDate, rawRule, exceptionDates, anchorDate, end, maxResults = limit)
    }

    private fun resolveByDaysInMonth(
        year: Int,
        month: Int,
        byDays: List<Int>,
        bySetPos: Int?
    ): List<DateYmd> {
        if (byDays.isEmpty()) return emptyList()
        if (bySetPos != null && byDays.size == 1) {
            return listOfNotNull(nthWeekdayOfMonth(year, month, bySetPos, byDays.first()))
        }
        val daysInM = DateTimeUtil.daysInMonth(year, month)
        val firstDow = DateYmd(year, month, 1).dayOfWeekIso()
        val dowSet = byDays.toSet()
        val matches = ArrayList<DateYmd>(daysInM)
        for (d in 1..daysInM) {
            val dow = ((firstDow - 1 + (d - 1)) % 7) + 1
            if (dow in dowSet) {
                matches.add(DateYmd(year, month, d))
            }
        }
        if (matches.isEmpty()) return emptyList()
        if (bySetPos == null) return matches
        if (bySetPos == 0) return emptyList()
        val idx = if (bySetPos > 0) bySetPos - 1 else matches.size + bySetPos
        return if (idx in matches.indices) listOf(matches[idx]) else emptyList()
    }

    private fun nthWeekdayOfMonth(year: Int, month: Int, nth: Int, isoDow: Int): DateYmd? {
        if (nth == 0) return null
        val daysInM = DateTimeUtil.daysInMonth(year, month)
        val day = if (nth > 0) {
            val firstDow = DateYmd(year, month, 1).dayOfWeekIso()
            val offset = (isoDow - firstDow + 7) % 7
            1 + offset + (nth - 1) * 7
        } else {
            val lastDow = DateYmd(year, month, daysInM).dayOfWeekIso()
            val offset = (lastDow - isoDow + 7) % 7
            daysInM - offset + (nth + 1) * 7
        }
        return if (day in 1..daysInM) DateYmd(year, month, day) else null
    }
}
