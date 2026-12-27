package com.example.core

import androidx.compose.runtime.Immutable
import java.util.Calendar
import java.util.TimeZone

/**
 * Lightweight, API-24-compatible local calendar date (year, month 1..12, day 1..31).
 * Uses zero-allocation O(1) Gregorian civil arithmetic (Howard Hinnant algorithm)
 * so calendar grids, lunar conversions, and period stepping never allocate Calendar instances.
 */
@Immutable
data class DateYmd(
    val year: Int,
    val month: Int,
    val day: Int
) : Comparable<DateYmd> {
    override fun compareTo(other: DateYmd): Int {
        if (year != other.year) return year - other.year
        if (month != other.month) return month - other.month
        return day - other.day
    }

    /** Days since 1970-01-01 (proleptic Gregorian, O(1), zero allocation). */
    fun toEpochDay(): Long = DateTimeUtil.toEpochDay(year, month, day)

    fun toIsoString(): String = buildString(10) {
        appendFourDigits(year)
        append('-')
        appendTwoDigits(month)
        append('-')
        appendTwoDigits(day)
    }

    fun toMmDd(): String = buildString(5) {
        appendTwoDigits(month)
        append('-')
        appendTwoDigits(day)
    }

    fun toStartOfDayMillis(): Long = DateTimeUtil.toMillis(year, month, day, 0, 0)

    fun toEndOfDayMillis(): Long = DateTimeUtil.toMillis(year, month, day, 23, 59, 59, 999)

    fun toMillisAt(hour: Int, minute: Int): Long = DateTimeUtil.toMillis(year, month, day, hour, minute)

    fun plusDays(days: Int): DateYmd = DateTimeUtil.addDays(this, days)

    fun plusMonths(months: Int): DateYmd = DateTimeUtil.addMonths(this, months)

    fun plusYears(years: Int): DateYmd = DateTimeUtil.addYears(this, years)

    /** 1 = Monday .. 7 = Sunday (ISO day of week, O(1), zero allocation) */
    fun dayOfWeekIso(): Int {
        // 1970-01-01 was Thursday (ISO 4) => (0 + 3) % 7 + 1 = 4
        val mod = ((toEpochDay() + 3L) % 7L + 7L) % 7L
        return mod.toInt() + 1
    }

    fun dayOfWeekShortCn(): String = DateTimeUtil.weekdayShortCn(dayOfWeekIso())

    companion object {
        fun parse(iso: String): DateYmd? {
            val trimmed = iso.trim()
            val parts = trimmed.split("-")
            if (parts.size != 3) return null
            val y = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            val d = parts[2].toIntOrNull() ?: return null
            if (y !in 1900..2100 || m !in 1..12) return null
            val maxD = DateTimeUtil.daysInMonth(y, m)
            if (d !in 1..maxD) return null
            return DateYmd(y, m, d)
        }
    }
}

@Immutable
data class TimeHm(val hour: Int, val minute: Int) : Comparable<TimeHm> {
    override fun compareTo(other: TimeHm): Int = (hour * 60 + minute) - (other.hour * 60 + other.minute)

    fun toHmString(): String = buildString(5) {
        appendTwoDigits(hour)
        append(':')
        appendTwoDigits(minute)
    }

    fun totalMinutes(): Int = hour * 60 + minute

    companion object {
        private val HM_REGEX = Regex("^(\\d{1,2}):(\\d{2})$")

        fun parse(text: String): TimeHm? {
            val trimmed = text.trim()
            val match = HM_REGEX.matchEntire(trimmed) ?: return null
            val h = match.groupValues[1].toIntOrNull() ?: return null
            val m = match.groupValues[2].toIntOrNull() ?: return null
            if (h !in 0..23 || m !in 0..59) return null
            return TimeHm(h, m)
        }
    }
}

private fun StringBuilder.appendTwoDigits(v: Int) {
    if (v in 0..9) append('0')
    append(v)
}

private fun StringBuilder.appendFourDigits(v: Int) {
    when {
        v < 10 -> append("000")
        v < 100 -> append("00")
        v < 1000 -> append('0')
    }
    append(v)
}

object DateTimeUtil {
    // ThreadLocal Calendar avoids repeated GregorianCalendar + TimeZone cloning on the UI thread.
    private val localCal: ThreadLocal<Calendar> = object : ThreadLocal<Calendar>() {
        override fun initialValue(): Calendar = Calendar.getInstance()
    }

    private fun threadCal(): Calendar {
        val cal = localCal.get() ?: Calendar.getInstance()
        val defaultTz = TimeZone.getDefault()
        if (cal.timeZone.id != defaultTz.id) {
            cal.timeZone = defaultTz
        }
        return cal
    }

    fun isLeapYear(year: Int): Boolean =
        (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)

    /** Howard Hinnant's civil-from-days / days-from-civil algorithm (exact for all proleptic Gregorian dates). */
    fun toEpochDay(year: Int, month: Int, day: Int): Long {
        val y = (if (month <= 2) year - 1 else year).toLong()
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400 // [0, 399]
        val m = month.toLong()
        val doy = (153 * (m + (if (m > 2) -3 else 9)) + 2) / 5 + day - 1 // [0, 365]
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy // [0, 146096]
        return era * 146097L + doe - 719468L
    }

    fun fromEpochDay(epochDay: Long): DateYmd {
        val z = epochDay + 719468L
        val era = (if (z >= 0) z else z - 146096L) / 146097L
        val doe = z - era * 146097L // [0, 146096]
        val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146096L) / 365L // [0, 399]
        val y = yoe + era * 400L
        val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L) // [0, 365]
        val mp = (5L * doy + 2L) / 153L // [0, 11]
        val d = (doy - (153L * mp + 2L) / 5L + 1L).toInt() // [1, 31]
        val m = (mp + (if (mp < 10L) 3L else -9L)).toInt() // [1, 12]
        val finalYear = (y + if (m <= 2) 1L else 0L).toInt()
        return DateYmd(finalYear, m, d)
    }

    fun today(): DateYmd = fromMillis(System.currentTimeMillis())

    fun nowTruncatedToMinute(): Long {
        val cal = threadCal()
        cal.timeInMillis = System.currentTimeMillis()
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun fromMillis(millis: Long): DateYmd {
        val cal = threadCal()
        cal.timeInMillis = millis
        return DateYmd(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun timeFromMillis(millis: Long): TimeHm {
        val cal = threadCal()
        cal.timeInMillis = millis
        return TimeHm(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
    }

    fun toMillis(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 0,
        minute: Int = 0,
        second: Int = 0,
        millis: Int = 0
    ): Long {
        val cal = threadCal()
        cal.clear()
        cal.set(Calendar.YEAR, year)
        cal.set(Calendar.MONTH, month - 1)
        cal.set(Calendar.DAY_OF_MONTH, day)
        cal.set(Calendar.HOUR_OF_DAY, hour)
        cal.set(Calendar.MINUTE, minute)
        cal.set(Calendar.SECOND, second)
        cal.set(Calendar.MILLISECOND, millis)
        return cal.timeInMillis
    }

    fun daysInMonth(year: Int, month: Int): Int = when (month) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        2 -> if (isLeapYear(year)) 29 else 28
        else -> 30
    }

    fun addDays(date: DateYmd, days: Int): DateYmd {
        if (days == 0) return date
        return fromEpochDay(toEpochDay(date.year, date.month, date.day) + days.toLong())
    }

    fun addMonths(date: DateYmd, months: Int): DateYmd {
        if (months == 0) return date
        val totalMonths = date.year * 12 + (date.month - 1) + months
        val y = Math.floorDiv(totalMonths, 12)
        val m = Math.floorMod(totalMonths, 12) + 1
        val d = date.day.coerceAtMost(daysInMonth(y, m))
        return DateYmd(y, m, d)
    }

    fun addYears(date: DateYmd, years: Int): DateYmd {
        val targetYear = date.year + years
        val d = date.day.coerceAtMost(daysInMonth(targetYear, date.month))
        return DateYmd(targetYear, date.month, d)
    }

    fun daysBetween(start: DateYmd, end: DateYmd): Int {
        return (end.toEpochDay() - start.toEpochDay()).toInt()
    }

    /**
     * Week start day: 1 = Monday, 7 = Sunday, 6 = Saturday
     */
    fun startOfWeek(date: DateYmd, weekStartIso: Int): DateYmd {
        val dow = date.dayOfWeekIso()
        val diff = (dow - weekStartIso + 7) % 7
        return date.plusDays(-diff)
    }

    fun weekDayOrder(weekStartIso: Int): List<Int> =
        (0 until 7).map { ((weekStartIso - 1 + it) % 7) + 1 }

    fun weekdayShortCn(isoDow: Int): String = when (isoDow) {
        1 -> "一"
        2 -> "二"
        3 -> "三"
        4 -> "四"
        5 -> "五"
        6 -> "六"
        7 -> "日"
        else -> "一"
    }

    fun weekdayFullCn(isoDow: Int): String = "周${weekdayShortCn(isoDow)}"

    fun formatTaskDue(dueAt: Long, isAllDay: Boolean): String {
        val d = fromMillis(dueAt)
        return if (isAllDay) {
            d.toMmDd()
        } else {
            val t = timeFromMillis(dueAt)
            "${d.toMmDd()} ${t.toHmString()}"
        }
    }

    fun formatNotificationTime(timestamp: Long, now: Long = System.currentTimeMillis()): String {
        val target = fromMillis(timestamp)
        val today = fromMillis(now)
        val yesterday = today.plusDays(-1)
        val hm = timeFromMillis(timestamp).toHmString()
        return when {
            target == today -> hm
            target == yesterday -> "昨天 $hm"
            target.year == today.year -> "${target.toMmDd()} $hm"
            else -> target.toIsoString()
        }
    }

    fun formatFullDateTime(millis: Long): String {
        val cal = threadCal()
        cal.timeInMillis = millis
        return buildString(16) {
            appendFourDigits(cal.get(Calendar.YEAR))
            append('-')
            appendTwoDigits(cal.get(Calendar.MONTH) + 1)
            append('-')
            appendTwoDigits(cal.get(Calendar.DAY_OF_MONTH))
            append(' ')
            appendTwoDigits(cal.get(Calendar.HOUR_OF_DAY))
            append(':')
            appendTwoDigits(cal.get(Calendar.MINUTE))
        }
    }

    fun formatCompactDateTime(millis: Long, today: DateYmd = today()): String {
        val target = fromMillis(millis)
        val hm = timeFromMillis(millis).toHmString()
        return when {
            target == today -> "今天 $hm"
            target == today.plusDays(-1) -> "昨天 $hm"
            target.year == today.year -> "${target.toMmDd()} $hm"
            else -> "${target.toIsoString()} $hm"
        }
    }

    fun formatDateFileStamp(millis: Long = System.currentTimeMillis()): String =
        fromMillis(millis).toIsoString()

    fun formatBackupStamp(millis: Long = System.currentTimeMillis()): String {
        val cal = threadCal()
        cal.timeInMillis = millis
        return buildString(15) {
            appendFourDigits(cal.get(Calendar.YEAR))
            appendTwoDigits(cal.get(Calendar.MONTH) + 1)
            appendTwoDigits(cal.get(Calendar.DAY_OF_MONTH))
            append('-')
            appendTwoDigits(cal.get(Calendar.HOUR_OF_DAY))
            appendTwoDigits(cal.get(Calendar.MINUTE))
            appendTwoDigits(cal.get(Calendar.SECOND))
        }
    }

    fun defaultNonAllDayStartFor(date: DateYmd): Pair<Long, Long> {
        val now = System.currentTimeMillis()
        val today = today()
        val startHour = if (date == today) {
            val nowTime = timeFromMillis(now)
            if (nowTime.hour >= 9) (nowTime.hour + 1).coerceAtMost(22) else 9
        } else {
            9
        }
        val start = date.toMillisAt(startHour, 0)
        val end = date.toMillisAt((startHour + 1).coerceAtMost(23), if (startHour >= 23) 59 else 0)
        return start to end
    }
}
