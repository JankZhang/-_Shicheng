package com.example.core

import androidx.compose.runtime.Immutable
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

/**
 * Offline Chinese Lunar Calendar (1900–2100) + Astronomical 24 Solar Terms (UTC+8)
 * + Traditional Festivals + Statutory Chinese Holidays (休/班).
 */
@Immutable
data class LunarDate(
    val year: Int,
    val month: Int, // 1..12
    val day: Int,   // 1..30
    val isLeap: Boolean
) {
    fun monthNameCn(): String {
        val base = LunarCalendar.monthNameCn(month)
        return if (isLeap) "闰$base" else base
    }

    fun dayNameCn(): String = LunarCalendar.dayNameCn(day)

    fun shortLabel(): String = if (day == 1) monthNameCn() else dayNameCn()

    fun fullLabel(): String = "农历${monthNameCn()}${dayNameCn()}"
}

enum class HolidayBadge { NONE, REST, WORK }

enum class CalendarSubLabelKind {
    NONE,
    STATUTORY_FESTIVAL,
    SOLAR_TERM,
    TRADITIONAL_FESTIVAL,
    LUNAR_MONTH_FIRST,
    LUNAR_DAY
}

@Immutable
data class CalendarSubLabel(
    val text: String,
    val kind: CalendarSubLabelKind
) {
    val isHighlighted: Boolean
        get() = kind == CalendarSubLabelKind.STATUTORY_FESTIVAL ||
            kind == CalendarSubLabelKind.SOLAR_TERM ||
            kind == CalendarSubLabelKind.TRADITIONAL_FESTIVAL
}

@Immutable
data class DayCalendarDecoration(
    val lunar: LunarDate?,
    val solarTerm: String? = null,
    val statutoryFestival: String? = null,
    val traditionalFestival: String? = null,
    val badge: HolidayBadge = HolidayBadge.NONE
) {
    val isStatutoryHoliday: Boolean get() = badge == HolidayBadge.REST
    val isMakeupWorkday: Boolean get() = badge == HolidayBadge.WORK

    /**
     * All special tags on this date (deduplicated, e.g. 清明 appears once even though it is both
     * a solar term and a statutory holiday; if 除夕 coincides with 立春 both appear).
     */
    fun highlightTags(showHolidays: Boolean = true): List<String> = buildList {
        if (showHolidays && statutoryFestival != null) add(statutoryFestival)
        if (solarTerm != null && solarTerm !in this) add(solarTerm)
        if (showHolidays && traditionalFestival != null && traditionalFestival !in this) add(traditionalFestival)
    }

    /**
     * Resolves the single compact sub-label rendered underneath each date number in calendar cells.
     * Priority: Statutory Festival / 除夕 -> 24 Solar Terms -> Traditional Festival -> Lunar Date.
     */
    fun resolvedSubLabel(showLunar: Boolean, showHolidays: Boolean): CalendarSubLabel {
        if (showHolidays && statutoryFestival != null) {
            // 清明 is both a statutory holiday and a solar term; keep holiday accent when holidays are on
            return CalendarSubLabel(statutoryFestival, CalendarSubLabelKind.STATUTORY_FESTIVAL)
        }
        if (showHolidays && traditionalFestival == "除夕") {
            return CalendarSubLabel("除夕", CalendarSubLabelKind.STATUTORY_FESTIVAL)
        }
        if ((showLunar || showHolidays) && solarTerm != null) {
            return CalendarSubLabel(solarTerm, CalendarSubLabelKind.SOLAR_TERM)
        }
        if (showHolidays && traditionalFestival != null) {
            return CalendarSubLabel(traditionalFestival, CalendarSubLabelKind.TRADITIONAL_FESTIVAL)
        }
        if (showLunar && lunar != null) {
            return if (lunar.day == 1) {
                CalendarSubLabel(lunar.monthNameCn(), CalendarSubLabelKind.LUNAR_MONTH_FIRST)
            } else {
                CalendarSubLabel(lunar.dayNameCn(), CalendarSubLabelKind.LUNAR_DAY)
            }
        }
        return CalendarSubLabel("", CalendarSubLabelKind.NONE)
    }

    fun primarySubLabel(showLunar: Boolean, showHolidays: Boolean): Pair<String, Boolean> {
        val resolved = resolvedSubLabel(showLunar, showHolidays)
        return resolved.text to resolved.isHighlighted
    }
}

object LunarCalendar {
    // 1900..2100 compressed lunar info table (standard astronomical table)
    // Bit 0..3: leap month (0 if none)
    // Bit 4..15: 12 months size (1 = 30 days, 0 = 29 days), bit 15 = month 1
    // Bit 16: leap month size (1 = 30 days, 0 = 29 days)
    private val LUNAR_INFO = intArrayOf(
        0x04bd8, 0x04ae0, 0x0a570, 0x054d5, 0x0d260, 0x0d950, 0x16554, 0x056a0, 0x09ad0, 0x055d2,
        0x04ae0, 0x0a5b6, 0x0a4d0, 0x0d250, 0x1d255, 0x0b540, 0x0d6a0, 0x0ada2, 0x095b0, 0x14977,
        0x04970, 0x0a4b0, 0x0b4b5, 0x06a50, 0x06d40, 0x1ab54, 0x02b60, 0x09570, 0x052f2, 0x04970,
        0x06566, 0x0d4a0, 0x0ea50, 0x06e95, 0x05ad0, 0x02b60, 0x186e3, 0x092e0, 0x1c8d7, 0x0c950,
        0x0d4a0, 0x1d8a6, 0x0b550, 0x056a0, 0x1a5b4, 0x025d0, 0x092d0, 0x0d2b2, 0x0a950, 0x0b557,
        0x06ca0, 0x0b550, 0x15355, 0x04da0, 0x0a5b0, 0x14573, 0x052b0, 0x0a9a8, 0x0e950, 0x06aa0,
        0x0aea6, 0x0ab50, 0x04b60, 0x0aae4, 0x0a570, 0x05260, 0x0f263, 0x0d950, 0x05b57, 0x056a0,
        0x096d0, 0x04dd5, 0x04ad0, 0x0a4d0, 0x0d4d4, 0x0d250, 0x0d558, 0x0b540, 0x0b6a0, 0x195a6,
        0x095b0, 0x049b0, 0x0a974, 0x0a4b0, 0x0b27a, 0x06a50, 0x06d40, 0x0af46, 0x0ab60, 0x09570,
        0x04af5, 0x04970, 0x064b0, 0x074a3, 0x0ea50, 0x06b58, 0x055c0, 0x0ab60, 0x096d5, 0x092e0,
        0x0c960, 0x0d954, 0x0d4a0, 0x0da50, 0x07552, 0x056a0, 0x0abb7, 0x025d0, 0x092d0, 0x0cab5,
        0x0a950, 0x0b4a0, 0x0baa4, 0x0ad50, 0x055d9, 0x04ba0, 0x0a5b0, 0x15176, 0x052b0, 0x0a930,
        0x07954, 0x06aa0, 0x0ad50, 0x05b52, 0x04b60, 0x0a6e6, 0x0a4e0, 0x0d260, 0x0ea65, 0x0d530,
        0x05aa0, 0x076a3, 0x096d0, 0x04afb, 0x04ad0, 0x0a4d0, 0x1d0b6, 0x0d250, 0x0d520, 0x0dd45,
        0x0b5a0, 0x056d0, 0x055b2, 0x049b0, 0x0a577, 0x0a4b0, 0x0aa50, 0x1b255, 0x06d20, 0x0ada0,
        0x14b63, 0x09370, 0x049f8, 0x04970, 0x064b0, 0x168a6, 0x0ea50, 0x06b20, 0x1a6c4, 0x0aae0,
        0x0a2e0, 0x0d2e3, 0x0c960, 0x0d557, 0x0d4a0, 0x0da50, 0x05d55, 0x056a0, 0x0a6d0, 0x055d4,
        0x052d0, 0x0a9b8, 0x0a950, 0x0b4a0, 0x0b6a6, 0x0ad50, 0x055a0, 0x0aba4, 0x0a5b0, 0x052b0,
        0x0b273, 0x06930, 0x07337, 0x06aa0, 0x0ad50, 0x14b55, 0x04b60, 0x0a570, 0x054e4, 0x0d160,
        0x0e968, 0x0d520, 0x0daa0, 0x16aa6, 0x056d0, 0x04ae0, 0x0a9d4, 0x0a2d0, 0x0d150, 0x0f252,
        0x0d520
    )

    private val BASE_SOLAR = DateYmd(1900, 1, 31) // Lunar 1900-01-01
    private val BASE_SOLAR_EPOCH_DAY = BASE_SOLAR.toEpochDay()

    private val MONTH_NAMES = arrayOf("", "正月", "二月", "三月", "四月", "五月", "六月", "七月", "八月", "九月", "十月", "冬月", "腊月")
    private val DAY_TEN = arrayOf("初", "十", "廿", "三")
    private val DAY_NUM = arrayOf("日", "一", "二", "三", "四", "五", "六", "七", "八", "九", "十")

    // 24 Solar Terms in Gregorian year order (index 0 = Jan 小寒 .. index 23 = Dec 冬至)
    private val SOLAR_TERM_NAMES = arrayOf(
        "小寒", "大寒", "立春", "雨水", "惊蛰", "春分",
        "清明", "谷雨", "立夏", "小满", "芒种", "夏至",
        "小暑", "大暑", "立秋", "处暑", "白露", "秋分",
        "寒露", "霜降", "立冬", "小雪", "大雪", "冬至"
    )

    // Precomputed cumulative lunar days from 1900 for O(log N) solarToLunar lookup
    private val YEAR_DAYS_CACHE = IntArray(LUNAR_INFO.size) { idx -> computeYearDaysRaw(idx) }
    private val YEAR_DAYS_PREFIX = IntArray(LUNAR_INFO.size + 1).also { prefix ->
        var acc = 0
        for (i in LUNAR_INFO.indices) {
            prefix[i] = acc
            acc += YEAR_DAYS_CACHE[i]
        }
        prefix[LUNAR_INFO.size] = acc
    }

    private const val MAX_DECORATION_CACHE_SIZE = 512
    private val solarTermsYearCache = ConcurrentHashMap<Int, Map<DateYmd, String>>()
    private val decorationCacheLock = Any()
    private val decorationCache = object : LinkedHashMap<DateYmd, DayCalendarDecoration>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<DateYmd, DayCalendarDecoration>?): Boolean =
            size > MAX_DECORATION_CACHE_SIZE
    }

    private fun computeYearDaysRaw(idx: Int): Int {
        var sum = 348
        val info = LUNAR_INFO[idx]
        var mask = 0x8000
        while (mask > 0x8) {
            if ((info and mask) != 0) sum += 1
            mask = mask shr 1
        }
        val leapM = info and 0xf
        val leapD = if (leapM == 0) 0 else if ((info and 0x10000) != 0) 30 else 29
        return sum + leapD
    }

    fun dayNameCn(day: Int): String = when (day) {
        10 -> "初十"
        20 -> "二十"
        30 -> "三十"
        else -> {
            val ten = DAY_TEN.getOrElse(day / 10) { "" }
            val unit = DAY_NUM.getOrElse(day % 10) { "" }
            "$ten$unit"
        }
    }

    fun monthNameCn(month: Int): String {
        return MONTH_NAMES.getOrElse(month) { "${month}月" }
    }

    fun leapMonth(year: Int): Int {
        if (year !in 1900..2100) return 0
        return LUNAR_INFO[year - 1900] and 0xf
    }

    fun leapDays(year: Int): Int {
        if (leapMonth(year) == 0) return 0
        return if ((LUNAR_INFO[year - 1900] and 0x10000) != 0) 30 else 29
    }

    fun monthDays(year: Int, month: Int): Int {
        if (year !in 1900..2100 || month !in 1..12) return 29
        return if ((LUNAR_INFO[year - 1900] and (0x10000 shr month)) != 0) 30 else 29
    }

    fun yearDays(year: Int): Int {
        if (year !in 1900..2100) return 354
        return YEAR_DAYS_CACHE[year - 1900]
    }

    fun solarToLunar(solar: DateYmd): LunarDate? {
        if (solar.year !in 1900..2100) return null
        val totalOffset = (solar.toEpochDay() - BASE_SOLAR_EPOCH_DAY).toInt()
        if (totalOffset < 0 || totalOffset >= YEAR_DAYS_PREFIX[LUNAR_INFO.size]) return null

        // Binary search year in O(log 201) <= 8 steps
        var lo = 0
        var hi = LUNAR_INFO.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            if (YEAR_DAYS_PREFIX[mid] <= totalOffset) lo = mid else hi = mid - 1
        }
        val year = 1900 + lo
        var offset = totalOffset - YEAR_DAYS_PREFIX[lo]

        val leap = leapMonth(year)
        var isLeap = false
        var month = 1
        while (month <= 12) {
            val daysInMonth = if (isLeap) leapDays(year) else monthDays(year, month)
            if (offset < daysInMonth) break
            offset -= daysInMonth
            if (leap > 0 && month == leap && !isLeap) {
                isLeap = true
            } else {
                if (isLeap) isLeap = false
                month++
            }
        }
        return LunarDate(year = year, month = month, day = offset + 1, isLeap = isLeap)
    }

    fun lunarToSolar(lunarYear: Int, lunarMonth: Int, lunarDay: Int, isLeap: Boolean = false): DateYmd? {
        if (lunarYear !in 1900..2100 || lunarMonth !in 1..12 || lunarDay !in 1..30) return null
        val maxDay = if (isLeap) {
            if (leapMonth(lunarYear) != lunarMonth) return null
            leapDays(lunarYear)
        } else {
            monthDays(lunarYear, lunarMonth)
        }
        if (lunarDay > maxDay) return null

        var offset = YEAR_DAYS_PREFIX[lunarYear - 1900]
        val leap = leapMonth(lunarYear)
        for (m in 1 until lunarMonth) {
            offset += monthDays(lunarYear, m)
            if (leap > 0 && m == leap) {
                offset += leapDays(lunarYear)
            }
        }
        if (isLeap) {
            offset += monthDays(lunarYear, lunarMonth)
        }
        offset += (lunarDay - 1)
        return BASE_SOLAR.plusDays(offset)
    }

    /**
     * Returns the Chinese 24 Solar Term name (e.g. "立春", "清明", "夏至", "小雪", "冬至") if [date]
     * falls on a solar term in China Standard Time (UTC+8), or null otherwise.
     */
    fun solarTermOf(date: DateYmd): String? {
        if (date.year !in 1900..2100) return null
        return solarTermsForYear(date.year)[date]
    }

    /**
     * Computes and caches all 24 solar term dates (UTC+8) for the given Gregorian [year]
     * using Jean Meeus apparent geocentric solar ecliptic longitude bisection/iteration.
     */
    fun solarTermsForYear(year: Int): Map<DateYmd, String> {
        return solarTermsYearCache.getOrPut(year) {
            val map = LinkedHashMap<DateYmd, String>(24)
            val deltaTDays = estimateDeltaTSeconds(year) / 86400.0
            for (k in 0 until 24) {
                // k = 0 (小寒) corresponds to apparent solar longitude 285°
                val targetLon = (285 + k * 15) % 360
                val approxMonth = (k / 2) + 1
                val approxDay = if (k % 2 == 0) 6 else 21
                var jde = gregorianToJd(year, approxMonth, approxDay, 12.0)
                // Newton-like fixed-rate iteration converges to < 0.01s in ~4 steps
                for (iter in 0 until 8) {
                    val lon = apparentSolarLongitudeDeg(jde)
                    val diff = wrapSignedAngle180(targetLon - lon)
                    jde += diff * (365.24219 / 360.0)
                    if (abs(diff) < 1e-6) break
                }
                // Convert JDE (Terrestrial Time) -> UT -> China Standard Time (UTC+8)
                val jdCst = jde - deltaTDays + (8.0 / 24.0)
                val termDate = jdToGregorianDate(jdCst)
                map[termDate] = SOLAR_TERM_NAMES[k]
            }
            map
        }
    }

    private fun apparentSolarLongitudeDeg(jde: Double): Double {
        val t = (jde - 2451545.0) / 36525.0
        val l0 = 280.46646 + t * (36000.76983 + 0.0003032 * t)
        val mDeg = 357.52911 + t * (35999.05029 - 0.0001537 * t)
        val mRad = mDeg * PI / 180.0
        val c = (1.914602 - t * (0.004817 + 0.000014 * t)) * sin(mRad) +
            (0.019993 - 0.000101 * t) * sin(2.0 * mRad) +
            0.000289 * sin(3.0 * mRad)
        val trueLon = l0 + c
        val omegaRad = (125.04 - 1934.136 * t) * PI / 180.0
        val apparent = trueLon - 0.00569 - 0.00478 * sin(omegaRad)
        return ((apparent % 360.0) + 360.0) % 360.0
    }

    private fun wrapSignedAngle180(deg: Double): Double {
        var d = ((deg % 360.0) + 360.0) % 360.0
        if (d > 180.0) d -= 360.0
        return d
    }

    private fun gregorianToJd(year: Int, month: Int, day: Int, hourUtc: Double): Double {
        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = y / 100
        val b = 2 - a + (a / 4)
        return floor(365.25 * (y + 4716)) +
            floor(30.6001 * (m + 1)) +
            day + hourUtc / 24.0 + b - 1524.5
    }

    private fun jdToGregorianDate(jd: Double): DateYmd {
        val z = floor(jd + 0.5).toInt()
        val alpha = floor((z - 1867216.25) / 36524.25).toInt()
        val a = z + 1 + alpha - (alpha / 4)
        val b = a + 1524
        val c = floor((b - 122.1) / 365.25).toInt()
        val d = floor(365.25 * c).toInt()
        val e = floor((b - d) / 30.6001).toInt()
        val day = b - d - floor(30.6001 * e).toInt()
        val month = if (e < 14) e - 1 else e - 13
        val year = if (month > 2) c - 4716 else c - 4715
        return DateYmd(year, month, day)
    }

    /** Espenak & Meeus polynomial approximation of Delta-T (TT - UT) in seconds for 1900..2100. */
    private fun estimateDeltaTSeconds(year: Int): Double {
        val y = year + 0.5
        return when {
            y < 1920.0 -> {
                val t = y - 1900.0
                -2.79 + 1.494119 * t - 0.0598939 * t * t + 0.0061966 * t * t * t - 0.000197 * t * t * t * t
            }
            y < 1941.0 -> {
                val t = y - 1920.0
                21.20 + 0.84493 * t - 0.076100 * t * t + 0.0020936 * t * t * t
            }
            y < 1961.0 -> {
                val t = y - 1950.0
                29.07 + 0.407 * t - t * t / 233.0 + t * t * t / 2547.0
            }
            y < 1986.0 -> {
                val t = y - 1975.0
                45.45 + 1.067 * t - t * t / 260.0 - t * t * t / 718.0
            }
            y < 2005.0 -> {
                val t = y - 2000.0
                63.86 + 0.3345 * t - 0.060374 * t * t + 0.0017275 * t * t * t + 0.000651814 * t * t * t * t
            }
            y < 2050.0 -> {
                val t = y - 2000.0
                62.92 + 0.32217 * t + 0.005589 * t * t
            }
            else -> {
                val u = (y - 1820.0) / 100.0
                -20.0 + 32.0 * u * u - 0.5628 * (2150.0 - y)
            }
        }
    }

    // Statutory holidays & makeup workdays for 2025–2027 (China Mainland), pre-parsed to DateYmd for zero-alloc lookup
    private val REST_DAYS: Set<DateYmd> = listOf(
        // 2025
        "2025-01-01",
        "2025-01-28", "2025-01-29", "2025-01-30", "2025-01-31", "2025-02-01", "2025-02-02", "2025-02-03", "2025-02-04",
        "2025-04-04", "2025-04-05", "2025-04-06",
        "2025-05-01", "2025-05-02", "2025-05-03", "2025-05-04", "2025-05-05",
        "2025-05-31", "2025-06-01", "2025-06-02",
        "2025-10-01", "2025-10-02", "2025-10-03", "2025-10-04", "2025-10-05", "2025-10-06", "2025-10-07", "2025-10-08",
        // 2026
        "2026-01-01", "2026-01-02", "2026-01-03",
        "2026-02-15", "2026-02-16", "2026-02-17", "2026-02-18", "2026-02-19", "2026-02-20", "2026-02-21", "2026-02-22", "2026-02-23",
        "2026-04-04", "2026-04-05", "2026-04-06",
        "2026-05-01", "2026-05-02", "2026-05-03", "2026-05-04", "2026-05-05",
        "2026-06-19", "2026-06-20", "2026-06-21",
        "2026-09-25", "2026-09-26", "2026-09-27",
        "2026-10-01", "2026-10-02", "2026-10-03", "2026-10-04", "2026-10-05", "2026-10-06", "2026-10-07",
        // 2027
        "2027-01-01", "2027-01-02", "2027-01-03",
        "2027-02-05", "2027-02-06", "2027-02-07", "2027-02-08", "2027-02-09", "2027-02-10", "2027-02-11",
        "2027-04-03", "2027-04-04", "2027-04-05",
        "2027-05-01", "2027-05-02", "2027-05-03",
        "2027-06-09", "2027-06-10", "2027-06-11",
        "2027-09-15", "2027-09-16", "2027-09-17",
        "2027-10-01", "2027-10-02", "2027-10-03", "2027-10-04", "2027-10-05", "2027-10-06", "2027-10-07"
    ).mapNotNullTo(HashSet()) { DateYmd.parse(it) }

    private val WORK_DAYS: Set<DateYmd> = listOf(
        "2025-01-26", "2025-02-08", "2025-04-27", "2025-09-28", "2025-10-11",
        "2026-01-04", "2026-02-14", "2026-02-28", "2026-05-09", "2026-09-20", "2026-10-10",
        "2027-02-14", "2027-09-26", "2027-10-09"
    ).mapNotNullTo(HashSet()) { DateYmd.parse(it) }

    fun decorate(date: DateYmd): DayCalendarDecoration {
        synchronized(decorationCacheLock) {
            decorationCache[date]?.let { return it }
        }
        val computed = computeDecoration(date)
        synchronized(decorationCacheLock) {
            decorationCache.putIfAbsent(date, computed)?.let { return it }
        }
        return computed
    }

    private fun computeDecoration(date: DateYmd): DayCalendarDecoration {
        val lunar = solarToLunar(date)
        val solarTerm = solarTermOf(date)

        val statutory = when {
            date.month == 1 && date.day == 1 -> "元旦"
            date.month == 5 && date.day == 1 -> "劳动节"
            date.month == 10 && date.day == 1 -> "国庆节"
            solarTerm == "清明" -> "清明"
            lunar != null && !lunar.isLeap && lunar.month == 1 && lunar.day == 1 -> "春节"
            lunar != null && !lunar.isLeap && lunar.month == 5 && lunar.day == 5 -> "端午"
            lunar != null && !lunar.isLeap && lunar.month == 8 && lunar.day == 15 -> "中秋"
            else -> null
        }

        val solarObservance = when {
            date.month == 2 && date.day == 14 -> "情人节"
            date.month == 3 && date.day == 8 -> "妇女节"
            date.month == 3 && date.day == 12 -> "植树节"
            date.month == 5 && date.day == 4 -> "青年节"
            date.month == 6 && date.day == 1 -> "儿童节"
            date.month == 7 && date.day == 1 -> "建党节"
            date.month == 8 && date.day == 1 -> "建军节"
            date.month == 9 && date.day == 10 -> "教师节"
            date.month == 12 && date.day == 24 -> "平安夜"
            date.month == 12 && date.day == 25 -> "圣诞节"
            else -> null
        }

        val traditional = if (lunar != null && !lunar.isLeap) {
            // Only query tomorrow's lunar date on the last 2 days of the 12th lunar month to check for 除夕
            val isEve = lunar.month == 12 && lunar.day >= 29 && run {
                val tomorrowLunar = solarToLunar(date.plusDays(1))
                tomorrowLunar != null && !tomorrowLunar.isLeap && tomorrowLunar.month == 1 && tomorrowLunar.day == 1
            }
            when {
                isEve -> "除夕"
                lunar.month == 1 && lunar.day == 15 -> "元宵"
                lunar.month == 2 && lunar.day == 2 -> "龙抬头"
                lunar.month == 7 && lunar.day == 7 -> "七夕"
                lunar.month == 7 && lunar.day == 15 -> "中元"
                lunar.month == 9 && lunar.day == 9 -> "重阳"
                lunar.month == 12 && lunar.day == 8 -> "腊八"
                lunar.month == 12 && lunar.day == 23 -> "小年"
                else -> solarObservance
            }
        } else solarObservance

        val badge = when {
            date in REST_DAYS -> HolidayBadge.REST
            date in WORK_DAYS -> HolidayBadge.WORK
            else -> HolidayBadge.NONE
        }

        return DayCalendarDecoration(
            lunar = lunar,
            solarTerm = solarTerm,
            statutoryFestival = statutory,
            traditionalFestival = traditional,
            badge = badge
        )
    }
}
