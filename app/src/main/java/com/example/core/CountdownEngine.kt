package com.example.core

import com.example.data.local.CountdownEntity
import com.example.data.local.CountdownMilestoneMode

data class CountdownDisplayInfo(
    val nextSolarDate: DateYmd,
    /** Lunar year for lunar countdowns, solar year for solar countdowns */
    val occurrenceYear: Int,
    val daysRemaining: Int, // 0 = today, >0 = future, <0 = passed
    val lunarLabel: String?,
    val milestoneMode: Int,
    val milestoneCount: Int?,
    val milestoneLabel: String?,
    /** Alias for milestoneCount kept for compatibility */
    val ageYears: Int?,
    val annualProgress: Float // 0f..1f
)

object CountdownEngine {
    val CARD_STYLES = listOf(
        "色卡", "日历", "渐变", "极简", "进度环", "进度条", "深色", "柔和", "复古"
    )

    val PRESET_ICONS = listOf(
        "📅", "🎂", "🎓", "💍", "✈️", "🏆", "🎉", "❤️", "🏠", "💼", "🎁", "⏳"
    )

    val REMINDER_DAY_OPTIONS: List<Pair<Int, String>> = listOf(
        0 to "当天",
        1 to "提前1天",
        3 to "提前3天",
        7 to "提前7天"
    )

    fun parseReminderDays(item: CountdownEntity): Set<Int> {
        val parsed = item.reminderDaysBeforeCsv
            .split(",")
            .mapNotNull { it.trim().toIntOrNull()?.takeIf { d -> d in 0..365 } }
            .toSet()
        return when {
            parsed.isNotEmpty() -> parsed
            item.remindAt9Am -> setOf(0)
            else -> emptySet()
        }
    }

    fun encodeReminderDays(days: Set<Int>): String =
        days.filter { it in 0..365 }.sorted().joinToString(",")

    fun resolvedMilestoneMode(item: CountdownEntity): Int = when (item.milestoneMode) {
        CountdownMilestoneMode.ANNIVERSARY -> CountdownMilestoneMode.ANNIVERSARY
        CountdownMilestoneMode.AGE -> CountdownMilestoneMode.AGE
        else -> if (item.showAge) CountdownMilestoneMode.ANNIVERSARY else CountdownMilestoneMode.NONE
    }

    fun formatMilestoneLabel(mode: Int, count: Int?): String? {
        if (count == null || count < 0) return null
        return when (mode) {
            CountdownMilestoneMode.ANNIVERSARY -> if (count > 0) "第 ${count} 周年" else null
            CountdownMilestoneMode.AGE -> "${count} 岁"
            else -> null
        }
    }

    fun computeAutoMilestoneCount(
        item: CountdownEntity,
        nextSolarDate: DateYmd,
        occurrenceYear: Int
    ): Int? {
        val anchor = DateYmd.parse(item.targetDateIso) ?: return null
        val diff = if (item.isLunar) {
            val anchorLunarYear = LunarCalendar.solarToLunar(anchor)?.year ?: anchor.year
            occurrenceYear - anchorLunarYear
        } else {
            nextSolarDate.year - anchor.year
        }
        return diff.takeIf { it >= 0 }
    }

    fun evaluate(item: CountdownEntity, today: DateYmd = DateTimeUtil.today()): CountdownDisplayInfo {
        val anchor = DateYmd.parse(item.targetDateIso) ?: today
        val nextSolar: DateYmd
        val occurrenceYear: Int
        val lunarText: String?

        if (item.isLunar) {
            val lMonth = item.lunarMonth.coerceIn(1, 12)
            val lDay = item.lunarDay.coerceIn(1, 30)
            val parsedAnchor = DateYmd.parse(item.targetDateIso)
            val anchorLunar = if (!item.repeatYearly && parsedAnchor != null) LunarCalendar.solarToLunar(parsedAnchor) else null
            val anchorMatchesLunar = anchorLunar != null && anchorLunar.month == lMonth && (
                anchorLunar.day == lDay || (
                    lDay == 30 && anchorLunar.day == 29 &&
                        LunarCalendar.lunarToSolar(anchorLunar.year, lMonth, 30, isLeap = anchorLunar.isLeap) == null
                    )
                )
            lunarText = if (!item.repeatYearly && anchorMatchesLunar && anchorLunar != null) {
                val leapPrefix = if (anchorLunar.isLeap) "闰" else ""
                "农历${leapPrefix}${LunarCalendar.monthNameCn(anchorLunar.month)}${LunarCalendar.dayNameCn(anchorLunar.day)}"
            } else {
                "农历${LunarCalendar.monthNameCn(lMonth)}${LunarCalendar.dayNameCn(lDay)}"
            }

            if (!item.repeatYearly && parsedAnchor != null && anchorMatchesLunar) {
                nextSolar = parsedAnchor
                occurrenceYear = anchorLunar.year
            } else {
                val todayLunar = LunarCalendar.solarToLunar(today)
                val startLunarYear = (todayLunar?.year ?: today.year) - 1
                var foundSolar: DateYmd? = null
                var foundLunarYear: Int? = null
                for (ly in startLunarYear..(startLunarYear + 4)) {
                    val solar = LunarCalendar.lunarToSolar(ly, lMonth, lDay, isLeap = false)
                        ?: LunarCalendar.lunarToSolar(ly, lMonth, (lDay - 1).coerceAtLeast(1), isLeap = false)
                    if (solar != null && solar >= today) {
                        foundSolar = solar
                        foundLunarYear = ly
                        break
                    }
                }
                nextSolar = foundSolar ?: anchor
                occurrenceYear = foundLunarYear ?: (LunarCalendar.solarToLunar(nextSolar)?.year ?: nextSolar.year)
            }
        } else {
            lunarText = null
            nextSolar = if (item.repeatYearly) {
                var y = today.year
                val maxD = DateTimeUtil.daysInMonth(y, anchor.month)
                var cand = DateYmd(y, anchor.month, anchor.day.coerceAtMost(maxD))
                if (cand < today) {
                    y += 1
                    cand = DateYmd(y, anchor.month, anchor.day.coerceAtMost(DateTimeUtil.daysInMonth(y, anchor.month)))
                }
                cand
            } else {
                anchor
            }
            occurrenceYear = nextSolar.year
        }

        val daysRemaining = DateTimeUtil.daysBetween(today, nextSolar)
        val mode = resolvedMilestoneMode(item)

        val milestoneCount: Int? = when (mode) {
            CountdownMilestoneMode.NONE -> null
            else -> {
                val custom = item.customMilestoneCount
                if (custom != null) {
                    val anchorYear = item.customMilestoneAnchorYear ?: occurrenceYear
                    val yearDelta = if (item.repeatYearly) (occurrenceYear - anchorYear) else 0
                    (custom + yearDelta).coerceAtLeast(0)
                } else if (item.repeatYearly) {
                    computeAutoMilestoneCount(item, nextSolar, occurrenceYear)
                } else {
                    null
                }
            }
        }

        val milestoneLabel = formatMilestoneLabel(mode, milestoneCount)

        val cycleDays = if (item.repeatYearly) {
            if (item.isLunar) {
                val lMonth = item.lunarMonth.coerceIn(1, 12)
                val lDay = item.lunarDay.coerceIn(1, 30)
                val prevLunarSolar = LunarCalendar.lunarToSolar(occurrenceYear - 1, lMonth, lDay, isLeap = false)
                    ?: LunarCalendar.lunarToSolar(occurrenceYear - 1, lMonth, (lDay - 1).coerceAtLeast(1), isLeap = false)
                if (prevLunarSolar != null) {
                    DateTimeUtil.daysBetween(prevLunarSolar, nextSolar).coerceIn(350, 390)
                } else {
                    DateTimeUtil.daysBetween(nextSolar.plusYears(-1), nextSolar).coerceIn(365, 366)
                }
            } else {
                DateTimeUtil.daysBetween(nextSolar.plusYears(-1), nextSolar).coerceIn(365, 366)
            }
        } else {
            if (DateTimeUtil.isLeapYear(nextSolar.year)) 366 else 365
        }
        val annualProgress = when {
            daysRemaining <= 0 -> 1f
            daysRemaining >= cycleDays -> 0f
            else -> ((cycleDays - daysRemaining).toFloat() / cycleDays.toFloat()).coerceIn(0f, 1f)
        }

        return CountdownDisplayInfo(
            nextSolarDate = nextSolar,
            occurrenceYear = occurrenceYear,
            daysRemaining = daysRemaining,
            lunarLabel = lunarText,
            milestoneMode = mode,
            milestoneCount = milestoneCount,
            milestoneLabel = milestoneLabel,
            ageYears = milestoneCount,
            annualProgress = annualProgress
        )
    }

    fun sortCountdowns(
        items: List<CountdownEntity>,
        today: DateYmd = DateTimeUtil.today(),
        includeTrashed: Boolean = false
    ): List<Pair<CountdownEntity, CountdownDisplayInfo>> {
        val filtered = if (includeTrashed) items else items.filter { !it.isTrashed }
        return filtered.map { it to evaluate(it, today) }
            .sortedWith(
                compareBy<Pair<CountdownEntity, CountdownDisplayInfo>>(
                    { it.second.daysRemaining < 0 },
                    { !it.first.isPinned },
                    { if (it.second.daysRemaining < 0) -it.second.daysRemaining else it.second.daysRemaining },
                    { it.second.nextSolarDate }
                )
            )
    }
}
