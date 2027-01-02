package com.example.core

import androidx.compose.runtime.Immutable
import com.example.data.local.CompletedTaskRecordEntity
import com.example.data.local.FocusSessionEntity
import com.example.data.local.HabitEntity
import com.example.data.local.HabitLogEntity
import com.example.data.local.TaskEntity
import com.example.data.local.TaskPriority
import org.json.JSONArray
import org.json.JSONObject

@Immutable
data class BatchTaskDraft(
    val rawLine: String,
    val title: String,
    val dueAt: Long?,
    val isAllDay: Boolean,
    val priority: Int,
    val tagsCsv: String,
    val estimatedPomodoros: Int,
    val previewChips: List<String>
)

@Immutable
data class NotToDoRule(
    val id: String,
    val dateIso: String,
    val title: String,
    val kept: Boolean,
    val createdAt: Long
)

@Immutable
data class NextMorningDomino(
    val dateIso: String,
    val taskId: Long,
    val title: String,
    val firstStep: String
)

enum class ProcrastinationEmotion(
    val code: String,
    val emoji: String,
    val title: String,
    val subtitle: String,
    val actionLabel: String
) {
    TOO_HARD(
        code = "TOO_HARD",
        emoji = "🧱",
        title = "太难，无从下手",
        subtitle = "把大石头敲碎：只定 1 个 2 分钟起手动作，先迈出第一步",
        actionLabel = "拆出最小第一步并 2 分钟秒杀"
    ),
    PERFECTIONISM(
        code = "PERFECTIONISM",
        emoji = "🎯",
        title = "怕做不好，追求完美",
        subtitle = "允许先做出一版「60 分垃圾草稿」，完成比完美重要十倍",
        actionLabel = "开启 5 分钟「60 分草稿」专注"
    ),
    BORED(
        code = "BORED",
        emoji = "🫧",
        title = "太无聊，提不起劲",
        subtitle = "叠加舒缓白噪音 + 10 分钟轻番茄，把阻力降到最低",
        actionLabel = "白噪音 + 10 分钟轻番茄启动"
    ),
    TIRED(
        code = "TIRED",
        emoji = "🪫",
        title = "身体太累，精力见底",
        subtitle = "这不是懒惰而是低电量信号，安心顺延到明天精力时段",
        actionLabel = "温柔顺延至明天，今晚先休息"
    )
}

@Immutable
data class FocusComboStatus(
    val qualifyingRoundsToday: Int,
    val currentMultiplierLabel: String,
    val nextMultiplierLabel: String,
    val nextRoundBonusBeans: Int,
    val todayBonusBeansEarned: Int,
    val dailyCapBeans: Int = DisciplinePlusEngine.FOCUS_COMBO_DAILY_CAP
)

@Immutable
data class WelcomeBackStatus(
    val inactiveDays: Int,
    val overdueTaskCount: Int
)

enum class SealShapeStyle {
    SQUARE,
    ROUNDED,
    OVAL
}

@Immutable
data class CommemorativeSeal(
    val id: String,
    val inscription: String,
    val meaning: String,
    val costBeans: Int,
    val colorArgb: Long,
    val shape: SealShapeStyle
)

@Immutable
data class ReflectionWallEntry(
    val dateIso: String,
    val rating: Int,
    val note: String,
    val wins: List<String>,
    val keptNotToDo: List<String>,
    val tasksDoneCount: Int,
    val focusMinutes: Int,
    val habitsDoneCount: Int
)

/**
 * Pure domain calculators for v2.0.9 discipline & behavioral psychology upgrades:
 * - Multi-line batch task capture & natural language parser
 * - Daily Not-To-Do restraint contract rules
 * - Focus Combo chain multiplier & bonus beans (daily cap)
 * - Task WOOP obstacle plans map
 * - Gentle Welcome-Back detection (3+ inactive days)
 * - Collectible Eastern commemorative seals catalog
 * - Reflection Journal Wall chronological timeline
 */
object DisciplinePlusEngine {

    const val NOT_TO_DO_BONUS_BEANS = 8
    const val FOCUS_COMBO_MIN_SECONDS = 5 * 60
    const val FOCUS_COMBO_DAILY_CAP = 30

    val NOT_TO_DO_PRESETS: List<String> = listOf(
        "22点前不刷短视频",
        "专注时手机放一臂之外",
        "睡前30分钟不看手机",
        "早上醒来先不躺床刷动态",
        "今天不因完美主义无限拖延",
        "不边吃午饭边焦虑看消息"
    )

    val COMMEMORATIVE_SEALS: List<CommemorativeSeal> = listOf(
        CommemorativeSeal("seal_wenji", "闻鸡起舞", "晨起笃行 · 破晓启程", 30, 0xFFB92B27L, SealShapeStyle.SQUARE),
        CommemorativeSeal("seal_zhishui", "心如止水", "沉潜入静 · 一念专注", 45, 0xFFA93226L, SealShapeStyle.SQUARE),
        CommemorativeSeal("seal_jikui", "积跬致远", "不积跬步 · 无以千里", 60, 0xFF9E2A2BL, SealShapeStyle.ROUNDED),
        CommemorativeSeal("seal_bairi", "百日筑基", "日拱一卒 · 功不唐捐", 80, 0xFF8B1E24L, SealShapeStyle.SQUARE),
        CommemorativeSeal("seal_pojian", "破茧成蝶", "克己破局 · 终见芳华", 100, 0xFFC0392BL, SealShapeStyle.OVAL),
        CommemorativeSeal("seal_duxing", "笃行致远", "知行并进 · 步履不停", 120, 0xFF942911L, SealShapeStyle.SQUARE),
        CommemorativeSeal("seal_qingfeng", "清风朗月", "松弛有序 · 心境澄明", 140, 0xFF2E5A4CL, SealShapeStyle.OVAL),
        CommemorativeSeal("seal_zhixing", "知行合一", "想清即行 · 绝不拖延", 160, 0xFFB02E26L, SealShapeStyle.SQUARE),
        CommemorativeSeal("seal_jingshui", "静水流深", "深耕不辍 · 厚积薄发", 200, 0xFF2B4162L, SealShapeStyle.ROUNDED),
        CommemorativeSeal("seal_shiguang", "拾光行者", "拾程宗师 · 岁月成诗", 280, 0xFFA62626L, SealShapeStyle.SQUARE)
    )

    fun findSealById(id: String?): CommemorativeSeal? {
        if (id.isNullOrBlank()) return null
        return COMMEMORATIVE_SEALS.firstOrNull { it.id == id.trim() }
    }

    fun parseUnlockedSealIds(csv: String): Set<String> {
        if (csv.isBlank()) return emptySet()
        return csv.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
    }

    fun totalSealBeansSpent(unlockedSealIdsCsv: String): Int {
        val unlocked = parseUnlockedSealIds(unlockedSealIdsCsv)
        return COMMEMORATIVE_SEALS.filter { it.id in unlocked }.sumOf { it.costBeans }
    }

    // ---- 1. Batch Multi-line Task Parser ----

    private val LEADING_BULLET_REGEX = Regex("^\\s*(?:[-*•·]|\\d+[.、)）]|\\[\\s*\\])\\s*")
    private val TAG_REGEX = Regex("#([\\p{L}\\p{N}_\\-]{1,16})")
    private val POMO_REGEX = Regex("(?:(\\d{1,2})\\s*(?:个?番茄|🍅)|🍅\\s*(\\d{1,2}))")
    private val TIME_COLON_REGEX = Regex("(?:(上午|早上|清晨|中午|下午|傍晚|晚上|今晚)\\s*)?(\\d{1,2})[:：](\\d{2})")
    private val TIME_CN_REGEX = Regex("(上午|早上|清晨|中午|下午|傍晚|晚上|今晚)?\\s*(\\d{1,2})\\s*点(?:(半)|(\\d{1,2})分?)?")
    private val YEAR_MONTH_DAY_REGEX = Regex("(20\\d{2})\\s*[年/\\-\\.]\\s*(\\d{1,2})\\s*[月/\\-\\.]\\s*(\\d{1,2})\\s*[日号]?")
    private val YEAR_MONTH_REGEX = Regex("(20\\d{2})\\s*[年/\\-]\\s*(\\d{1,2})\\s*月?(?!\\s*[\\d/\\-\\.])")
    private val YEAR_ONLY_REGEX = Regex("(20\\d{2})\\s*年(?!\\s*\\d)")
    private val NEXT_YEAR_MD_REGEX = Regex("(明年|后年)\\s*(\\d{1,2})\\s*月\\s*(\\d{1,2})\\s*[日号]?")
    private val NEXT_YEAR_M_REGEX = Regex("(明年|后年)\\s*(\\d{1,2})\\s*月(?!\\s*\\d)")
    private val NEXT_MONTH_DAY_REGEX = Regex("下个?月\\s*(\\d{1,2})\\s*[日号]")
    private val NEXT_MONTH_ONLY_REGEX = Regex("下个?月")
    private val THIS_MONTH_DAY_REGEX = Regex("(?:本|这个?)月\\s*(\\d{1,2})\\s*[日号]")
    private val MONTH_END_REGEX = Regex("(?:本|这个?)?月底")
    private val YEAR_END_REGEX = Regex("(?:本|今)?年底")
    private val MONTH_DAY_CN_REGEX = Regex("(?<![0-9A-Za-z个])(\\d{1,2})\\s*月\\s*(\\d{1,2})\\s*[日号]?(?![0-9])")
    private val MONTH_DAY_SLASH_REGEX = Regex("(?<![0-9A-Za-z/\\.第])(\\d{1,2})\\s*/\\s*(\\d{1,2})(?:\\s*[日号])?(?![0-9A-Za-z/\\.%])")
    private val MONTH_DAY_DOT_CN_REGEX = Regex("(?<![0-9A-Za-z\\.第])(\\d{1,2})\\.(\\d{1,2})\\s*[日号](?![0-9])")
    private val MONTH_ONLY_REGEX = Regex("(?<![0-9A-Za-z个])(\\d{1,2})\\s*月(?!\\s*\\d)")
    private val WEEKDAY_REGEX = Regex("(下星期|本星期|这星期|下周|本周|这周|周|星期)([一二三四五六日天])")
    private val PRIO_HIGH_TOKEN_REGEX = Regex("(?:!!!|！！！|(?:^|\\s)(?:重要紧急|高优先|紧急)(?=\\s|$|[，,。；;]))")
    private val PRIO_MED_TOKEN_REGEX = Regex("(?:!!|！！|(?:^|\\s)(?:重要|中优先)(?=\\s|$|[，,。；;]))")
    private val PRIO_LOW_TOKEN_REGEX = Regex("(?:^|\\s)低优先(?=\\s|$|[，,。；;])")
    private val MULTI_SPACE_REGEX = Regex("\\s{2,}")

    private data class ResolvedPeriodTime(val hour: Int, val minute: Int, val dayOffset: Int = 0)

    private fun resolveTimeForPeriod(period: String, rawHour: Int, rawMinute: Int): ResolvedPeriodTime = when (period) {
        "下午", "傍晚" -> ResolvedPeriodTime(if (rawHour in 1..11) rawHour + 12 else rawHour, rawMinute)
        "中午" -> ResolvedPeriodTime(if (rawHour in 1..5) rawHour + 12 else rawHour, rawMinute)
        "晚上", "今晚" -> when {
            rawHour in 1..11 -> ResolvedPeriodTime(rawHour + 12, rawMinute)
            rawHour == 12 && rawMinute == 0 -> ResolvedPeriodTime(23, 59, 0)
            rawHour == 12 && rawMinute > 0 -> ResolvedPeriodTime(0, rawMinute, 1)
            else -> ResolvedPeriodTime(rawHour, rawMinute)
        }
        else -> ResolvedPeriodTime(rawHour, rawMinute)
    }

    fun parseBatchTaskLines(
        rawText: String,
        today: DateYmd = DateTimeUtil.today()
    ): List<BatchTaskDraft> {
        if (rawText.isBlank()) return emptyList()
        return rawText
            .replace("\r\n", "\n")
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(30)
            .mapNotNull { line -> parseSingleBatchLine(line, today) }
    }

    private fun parseSingleBatchLine(rawLine: String, today: DateYmd): BatchTaskDraft? {
        var text = LEADING_BULLET_REGEX.replaceFirst(rawLine, "").trim()
        if (text.isEmpty()) return null

        val chips = mutableListOf<String>()

        // Tags
        val tags = LinkedHashSet<String>()
        TAG_REGEX.findAll(text).forEach { m ->
            val tag = m.groupValues[1].trim()
            if (tag.isNotEmpty()) tags.add(tag)
        }
        text = TAG_REGEX.replace(text, " ").trim()
        tags.forEach { chips.add("#$it") }

        // Priority / Quadrant (match markers or standalone tokens so words inside titles stay intact)
        var priority = TaskPriority.NONE
        val highMatch = PRIO_HIGH_TOKEN_REGEX.find(text)
        val medMatch = if (highMatch == null) PRIO_MED_TOKEN_REGEX.find(text) else null
        val lowMatch = if (highMatch == null && medMatch == null) PRIO_LOW_TOKEN_REGEX.find(text) else null
        when {
            highMatch != null -> {
                priority = TaskPriority.HIGH
                text = text.removeRange(highMatch.range).trim()
                chips.add("重要紧急")
            }
            medMatch != null -> {
                priority = TaskPriority.MEDIUM
                text = text.removeRange(medMatch.range).trim()
                chips.add("重要不紧急")
            }
            lowMatch != null -> {
                priority = TaskPriority.LOW
                text = text.removeRange(lowMatch.range).trim()
                chips.add("紧急不重要")
            }
        }

        // Estimated pomodoros
        var pomos = 0
        val pomoMatch = POMO_REGEX.find(text)
        if (pomoMatch != null) {
            val n = (pomoMatch.groupValues[1].ifBlank { pomoMatch.groupValues[2] }).toIntOrNull() ?: 0
            if (n in 1..20) {
                pomos = n
                chips.add("🍅×$n")
                text = text.removeRange(pomoMatch.range).trim()
            }
        }

        // Date (supports Year / Month / Day, relative year/month/day, and weekdays)
        var parsedDate: DateYmd? = null
        var dateLabel: String? = null
        var impliedPeriod: String? = null
        val ymdMatch = YEAR_MONTH_DAY_REGEX.find(text)
        val nextYearMdMatch = if (ymdMatch == null) NEXT_YEAR_MD_REGEX.find(text) else null
        val nextYearMMatch = if (ymdMatch == null && nextYearMdMatch == null) NEXT_YEAR_M_REGEX.find(text) else null
        val ymMatch = if (ymdMatch == null && nextYearMdMatch == null && nextYearMMatch == null) YEAR_MONTH_REGEX.find(text) else null
        val yearOnlyMatch = if (ymdMatch == null && nextYearMdMatch == null && nextYearMMatch == null && ymMatch == null) YEAR_ONLY_REGEX.find(text) else null
        val nextMonthDayMatch = if (ymdMatch == null && nextYearMdMatch == null && nextYearMMatch == null && ymMatch == null && yearOnlyMatch == null) NEXT_MONTH_DAY_REGEX.find(text) else null
        val thisMonthDayMatch = if (ymdMatch == null && nextYearMdMatch == null && nextYearMMatch == null && ymMatch == null && yearOnlyMatch == null && nextMonthDayMatch == null) THIS_MONTH_DAY_REGEX.find(text) else null
        val monthEndMatch = if (ymdMatch == null && nextYearMdMatch == null && nextYearMMatch == null && ymMatch == null && yearOnlyMatch == null && nextMonthDayMatch == null && thisMonthDayMatch == null) MONTH_END_REGEX.find(text) else null
        val yearEndMatch = if (ymdMatch == null && nextYearMdMatch == null && nextYearMMatch == null && ymMatch == null && yearOnlyMatch == null && nextMonthDayMatch == null && thisMonthDayMatch == null && monthEndMatch == null) YEAR_END_REGEX.find(text) else null
        val nextMonthOnlyMatch = if (ymdMatch == null && nextYearMdMatch == null && nextYearMMatch == null && ymMatch == null && yearOnlyMatch == null && nextMonthDayMatch == null && thisMonthDayMatch == null && monthEndMatch == null && yearEndMatch == null) NEXT_MONTH_ONLY_REGEX.find(text) else null

        when {
            ymdMatch != null -> {
                val y = ymdMatch.groupValues[1].toIntOrNull()
                val m = ymdMatch.groupValues[2].toIntOrNull()
                val d = ymdMatch.groupValues[3].toIntOrNull()
                if (y != null && m != null && d != null && m in 1..12 && d in 1..31) {
                    val safeDay = d.coerceAtMost(DateTimeUtil.daysInMonth(y, m))
                    val cand = DateYmd(y, m, safeDay)
                    parsedDate = cand
                    dateLabel = if (y != today.year) cand.toIsoString() else cand.toMmDd()
                    text = text.removeRange(ymdMatch.range).trim()
                }
            }
            nextYearMdMatch != null -> {
                val offset = if (nextYearMdMatch.groupValues[1] == "后年") 2 else 1
                val m = nextYearMdMatch.groupValues[2].toIntOrNull()
                val d = nextYearMdMatch.groupValues[3].toIntOrNull()
                if (m != null && d != null && m in 1..12 && d in 1..31) {
                    val y = today.year + offset
                    val cand = DateYmd(y, m, d.coerceAtMost(DateTimeUtil.daysInMonth(y, m)))
                    parsedDate = cand
                    dateLabel = cand.toIsoString()
                    text = text.removeRange(nextYearMdMatch.range).trim()
                }
            }
            nextYearMMatch != null -> {
                val offset = if (nextYearMMatch.groupValues[1] == "后年") 2 else 1
                val m = nextYearMMatch.groupValues[2].toIntOrNull()
                if (m != null && m in 1..12) {
                    val y = today.year + offset
                    parsedDate = DateYmd(y, m, 1)
                    dateLabel = "${y}年${m}月"
                    text = text.removeRange(nextYearMMatch.range).trim()
                }
            }
            ymMatch != null -> {
                val y = ymMatch.groupValues[1].toIntOrNull()
                val m = ymMatch.groupValues[2].toIntOrNull()
                if (y != null && m != null && m in 1..12) {
                    parsedDate = DateYmd(y, m, 1)
                    dateLabel = "${y}年${m}月"
                    text = text.removeRange(ymMatch.range).trim()
                }
            }
            yearOnlyMatch != null -> {
                val y = yearOnlyMatch.groupValues[1].toIntOrNull()
                if (y != null) {
                    parsedDate = DateYmd(y, 1, 1)
                    dateLabel = "${y}年"
                    text = text.removeRange(yearOnlyMatch.range).trim()
                }
            }
            nextMonthDayMatch != null -> {
                val d = nextMonthDayMatch.groupValues[1].toIntOrNull()
                if (d != null && d in 1..31) {
                    val nextM = if (today.month == 12) 1 else today.month + 1
                    val nextY = if (today.month == 12) today.year + 1 else today.year
                    val cand = DateYmd(nextY, nextM, d.coerceAtMost(DateTimeUtil.daysInMonth(nextY, nextM)))
                    parsedDate = cand
                    dateLabel = if (nextY != today.year) cand.toIsoString() else cand.toMmDd()
                    text = text.removeRange(nextMonthDayMatch.range).trim()
                }
            }
            thisMonthDayMatch != null -> {
                val d = thisMonthDayMatch.groupValues[1].toIntOrNull()
                if (d != null && d in 1..31) {
                    val cand = DateYmd(today.year, today.month, d.coerceAtMost(DateTimeUtil.daysInMonth(today.year, today.month)))
                    parsedDate = cand
                    dateLabel = cand.toMmDd()
                    text = text.removeRange(thisMonthDayMatch.range).trim()
                }
            }
            monthEndMatch != null -> {
                val lastDay = DateTimeUtil.daysInMonth(today.year, today.month)
                parsedDate = DateYmd(today.year, today.month, lastDay)
                dateLabel = "月底(${today.month}/${lastDay})"
                text = text.removeRange(monthEndMatch.range).trim()
            }
            yearEndMatch != null -> {
                parsedDate = DateYmd(today.year, 12, 31)
                dateLabel = "${today.year}年底"
                text = text.removeRange(yearEndMatch.range).trim()
            }
            nextMonthOnlyMatch != null -> {
                val nextM = if (today.month == 12) 1 else today.month + 1
                val nextY = if (today.month == 12) today.year + 1 else today.year
                parsedDate = DateYmd(nextY, nextM, 1)
                dateLabel = if (nextY != today.year) "${nextY}年${nextM}月" else "下个月(${nextM}月1日)"
                text = text.removeRange(nextMonthOnlyMatch.range).trim()
            }
            text.contains("大后天") -> {
                parsedDate = today.plusDays(3); dateLabel = "大后天"
                text = text.replace("大后天", " ")
            }
            text.contains("后天") -> {
                parsedDate = today.plusDays(2); dateLabel = "后天"
                text = text.replace("后天", " ")
            }
            text.contains("明天") || text.contains("明早") || text.contains("明晚") -> {
                parsedDate = today.plusDays(1); dateLabel = "明天"
                if (text.contains("明晚")) impliedPeriod = "晚上"
                else if (text.contains("明早")) impliedPeriod = "上午"
                text = text.replace("明天", " ").replace("明早", " ").replace("明晚", " ")
            }
            text.contains("今天") || text.contains("今日") || text.contains("今晚") -> {
                parsedDate = today; dateLabel = "今天"
                if (text.contains("今晚")) impliedPeriod = "晚上"
                text = text.replace("今天", " ").replace("今日", " ").replace("今晚", " ")
            }
            text.contains("后年") -> {
                val y = today.year + 2
                parsedDate = DateYmd(y, 1, 1); dateLabel = "${y}年"
                text = text.replace("后年", " ")
            }
            text.contains("明年") -> {
                val y = today.year + 1
                parsedDate = DateYmd(y, 1, 1); dateLabel = "${y}年"
                text = text.replace("明年", " ")
            }
            else -> {
                val wdMatch = WEEKDAY_REGEX.find(text)
                if (wdMatch != null) {
                    val prefix = wdMatch.groupValues[1]
                    val targetDow = when (wdMatch.groupValues[2]) {
                        "一" -> 1; "二" -> 2; "三" -> 3; "四" -> 4; "五" -> 5; "六" -> 6; else -> 7
                    }
                    val curDow = today.dayOfWeekIso()
                    val delta = if (prefix == "下周" || prefix == "下星期") {
                        (7 - curDow) + targetDow
                    } else {
                        val rawDiff = targetDow - curDow
                        if (rawDiff >= 0) rawDiff else rawDiff + 7
                    }
                    parsedDate = today.plusDays(delta)
                    dateLabel = parsedDate.toMmDd()
                    text = text.removeRange(wdMatch.range).trim()
                } else {
                    val mdMatch = MONTH_DAY_CN_REGEX.find(text)
                        ?: MONTH_DAY_SLASH_REGEX.find(text)
                        ?: MONTH_DAY_DOT_CN_REGEX.find(text)
                    if (mdMatch != null) {
                        val m = mdMatch.groupValues[1].toIntOrNull()
                        val d = mdMatch.groupValues[2].toIntOrNull()
                        if (m != null && d != null && m in 1..12 && d in 1..31) {
                            var y = today.year
                            val safeDay = d.coerceAtMost(DateTimeUtil.daysInMonth(y, m))
                            var cand = DateYmd(y, m, safeDay)
                            if (cand < today) {
                                y += 1
                                cand = DateYmd(y, m, d.coerceAtMost(DateTimeUtil.daysInMonth(y, m)))
                            }
                            parsedDate = cand
                            dateLabel = if (y != today.year) cand.toIsoString() else cand.toMmDd()
                            text = text.removeRange(mdMatch.range).trim()
                        }
                    } else {
                        val moMatch = MONTH_ONLY_REGEX.find(text)
                        if (moMatch != null) {
                            val m = moMatch.groupValues[1].toIntOrNull()
                            if (m != null && m in 1..12) {
                                val y = if (m < today.month) today.year + 1 else today.year
                                val cand = if (y == today.year && m == today.month) today else DateYmd(y, m, 1)
                                parsedDate = cand
                                dateLabel = if (y != today.year) "${y}年${m}月" else "${m}月"
                                text = text.removeRange(moMatch.range).trim()
                            }
                        }
                    }
                }
            }
        }

        // Time
        var parsedTime: TimeHm? = null
        var timeDayOffset = 0
        val colonMatch = TIME_COLON_REGEX.find(text)
        if (colonMatch != null) {
            val period = colonMatch.groupValues[1].ifEmpty { impliedPeriod.orEmpty() }
            val rawH = colonMatch.groupValues[2].toIntOrNull() ?: -1
            val rawMin = colonMatch.groupValues[3].toIntOrNull() ?: -1
            if (rawH in 0..23 && rawMin in 0..59) {
                val resolved = resolveTimeForPeriod(period, rawH, rawMin)
                parsedTime = TimeHm(resolved.hour, resolved.minute)
                timeDayOffset = resolved.dayOffset
                text = text.removeRange(colonMatch.range).trim()
            }
        } else {
            val cnMatch = TIME_CN_REGEX.find(text)
            if (cnMatch != null) {
                val period = cnMatch.groupValues[1].ifEmpty { impliedPeriod.orEmpty() }
                val rawH = cnMatch.groupValues[2].toIntOrNull() ?: -1
                val isHalf = cnMatch.groupValues[3] == "半"
                val rawMin = if (isHalf) 30 else (cnMatch.groupValues[4].toIntOrNull() ?: 0)
                if (rawH in 0..23 && rawMin in 0..59) {
                    val resolved = resolveTimeForPeriod(period, rawH, rawMin)
                    parsedTime = TimeHm(resolved.hour, resolved.minute)
                    timeDayOffset = resolved.dayOffset
                    text = text.removeRange(cnMatch.range).trim()
                }
            }
        }

        val baseDate = parsedDate ?: if (parsedTime != null) today else null
        val finalDate = if (baseDate != null && timeDayOffset != 0) baseDate.plusDays(timeDayOffset) else baseDate
        val effectiveDateLabel = if (finalDate != null && timeDayOffset != 0) {
            when (finalDate) {
                today -> "今天"
                today.plusDays(1) -> "明天"
                today.plusDays(2) -> "后天"
                today.plusDays(3) -> "大后天"
                else -> if (finalDate.year != today.year) finalDate.toIsoString() else finalDate.toMmDd()
            }
        } else {
            dateLabel
        }
        val dueAt = when {
            finalDate != null && parsedTime != null -> finalDate.toMillisAt(parsedTime.hour, parsedTime.minute)
            finalDate != null -> finalDate.toStartOfDayMillis()
            else -> null
        }
        val isAllDay = finalDate != null && parsedTime == null
        if (finalDate != null) {
            val dChip = effectiveDateLabel ?: if (finalDate.year != today.year) finalDate.toIsoString() else finalDate.toMmDd()
            val tChip = parsedTime?.let { " ${it.toHmString()}" } ?: ""
            chips.add(0, "$dChip$tChip")
        }

        val cleanTitle = text.replace(MULTI_SPACE_REGEX, " ").trim().ifEmpty {
            LEADING_BULLET_REGEX.replaceFirst(rawLine, "").trim()
        }
        if (cleanTitle.isEmpty()) return null

        return BatchTaskDraft(
            rawLine = rawLine,
            title = cleanTitle.take(100),
            dueAt = dueAt,
            isAllDay = isAllDay,
            priority = priority,
            tagsCsv = tags.joinToString(","),
            estimatedPomodoros = pomos,
            previewChips = chips
        )
    }

    // ---- 2. Not-To-Do Restraint Rules ----

    fun parseNotToDoRules(json: String): List<NotToDoRule> {
        if (json.isBlank() || json == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val title = o.optString("title", "").trim()
                    val dateIso = o.optString("dateIso", "").trim()
                    if (title.isEmpty() || dateIso.isEmpty()) continue
                    add(
                        NotToDoRule(
                            id = o.optString("id", "ntd_$i").ifBlank { "ntd_$i" },
                            dateIso = dateIso,
                            title = title,
                            kept = o.optBoolean("kept", false),
                            createdAt = o.optLong("createdAt", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun serializeNotToDoRules(rules: List<NotToDoRule>): String {
        val arr = JSONArray()
        rules.takeLast(180).forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("dateIso", r.dateIso)
                    put("title", r.title.trim().take(60))
                    put("kept", r.kept)
                    put("createdAt", r.createdAt)
                }
            )
        }
        return arr.toString()
    }

    fun notToDoBonusBeansTotal(notToDoJson: String): Int {
        return parseNotToDoRules(notToDoJson).count { it.kept } * NOT_TO_DO_BONUS_BEANS
    }

    // ---- 3. Task WOOP Obstacle Plans ----

    fun parseTaskWoopPlans(json: String): Map<Long, String> {
        if (json.isBlank() || json == "{}") return emptyMap()
        return runCatching {
            val obj = JSONObject(json)
            val result = HashMap<Long, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val id = k.toLongOrNull() ?: continue
                val v = obj.optString(k, "").trim()
                if (v.isNotEmpty()) result[id] = v
            }
            result
        }.getOrDefault(emptyMap())
    }

    // ---- 4. Focus Combo Chain ----

    private fun comboBonusForRoundIndex(oneBasedRound: Int): Int = when {
        oneBasedRound <= 1 -> 0
        oneBasedRound == 2 -> 3
        oneBasedRound == 3 -> 5
        else -> 8
    }

    private fun comboMultiplierLabelForRound(oneBasedRound: Int): String = when {
        oneBasedRound <= 1 -> "×1.0"
        oneBasedRound == 2 -> "×1.2"
        oneBasedRound == 3 -> "×1.35"
        else -> "×1.5"
    }

    fun computeTodayFocusCombo(
        sessions: List<FocusSessionEntity>,
        today: DateYmd = DateTimeUtil.today()
    ): FocusComboStatus {
        val startMs = today.toStartOfDayMillis()
        val endMs = today.toEndOfDayMillis()
        val qualifyingToday = sessions.count {
            it.completed && it.effectiveSeconds >= FOCUS_COMBO_MIN_SECONDS && it.finishedAt in startMs..endMs
        }
        var earned = 0
        for (round in 1..qualifyingToday) {
            earned = (earned + comboBonusForRoundIndex(round)).coerceAtMost(FOCUS_COMBO_DAILY_CAP)
        }
        val nextRound = qualifyingToday + 1
        val nextBonus = (comboBonusForRoundIndex(nextRound)).coerceAtMost((FOCUS_COMBO_DAILY_CAP - earned).coerceAtLeast(0))
        return FocusComboStatus(
            qualifyingRoundsToday = qualifyingToday,
            currentMultiplierLabel = comboMultiplierLabelForRound(qualifyingToday.coerceAtLeast(1)),
            nextMultiplierLabel = comboMultiplierLabelForRound(nextRound),
            nextRoundBonusBeans = nextBonus,
            todayBonusBeansEarned = earned
        )
    }

    fun computeAllTimeFocusComboBonusBeans(sessions: List<FocusSessionEntity>): Int {
        val countByEpoch = HashMap<Long, Int>()
        sessions.forEach { s ->
            if (s.completed && s.effectiveSeconds >= FOCUS_COMBO_MIN_SECONDS) {
                val ep = DateTimeUtil.fromMillis(s.finishedAt).toEpochDay()
                countByEpoch[ep] = (countByEpoch[ep] ?: 0) + 1
            }
        }
        var total = 0
        countByEpoch.values.forEach { count ->
            var dayEarned = 0
            for (round in 1..count) {
                dayEarned = (dayEarned + comboBonusForRoundIndex(round)).coerceAtMost(FOCUS_COMBO_DAILY_CAP)
            }
            total += dayEarned
        }
        return total
    }

    // ---- 5. Gentle Welcome-Back Evaluator ----

    fun evaluateWelcomeBack(
        lastActiveDateIso: String,
        welcomeBackDismissedDateIso: String,
        tasks: List<TaskEntity>,
        today: DateYmd = DateTimeUtil.today()
    ): WelcomeBackStatus? {
        val todayIso = today.toIsoString()
        if (welcomeBackDismissedDateIso == todayIso) return null
        val lastActive = DateYmd.parse(lastActiveDateIso) ?: return null
        val gap = DateTimeUtil.daysBetween(lastActive, today)
        if (gap < 3) return null
        val nowMs = System.currentTimeMillis()
        val overdueCount = tasks.count {
            !it.isNote && it.status == com.example.data.local.TaskStatus.TODO &&
                TaskScheduleEngine.isTaskOverdue(it, today, nowMs)
        }
        return WelcomeBackStatus(inactiveDays = gap, overdueTaskCount = overdueCount)
    }

    // ---- 6. Reflection Journal Wall ----

    fun buildReflectionJournalWall(
        tasks: List<TaskEntity>,
        completedRecords: List<CompletedTaskRecordEntity>,
        focusSessions: List<FocusSessionEntity>,
        habits: List<HabitEntity>,
        habitLogs: List<HabitLogEntity>,
        reflectionsJson: String,
        unplannedWinsJson: String,
        notToDoJson: String,
        year: Int,
        month: Int? = null,
        query: String = ""
    ): List<ReflectionWallEntry> {
        val prefix = if (month != null) {
            "%04d-%02d".format(year, month)
        } else {
            "%04d-".format(year)
        }

        // Parse reflections map
        val reflectionsMap = HashMap<String, Pair<Int, String>>()
        runCatching {
            val obj = JSONObject(reflectionsJson.ifBlank { "{}" })
            val keys = obj.keys()
            while (keys.hasNext()) {
                val iso = keys.next()
                if (!iso.startsWith(prefix)) continue
                val sub = obj.optJSONObject(iso) ?: continue
                val rating = sub.optInt("rating", 0).coerceIn(0, 5)
                val note = sub.optString("note", "").trim()
                if (rating > 0 || note.isNotEmpty()) {
                    reflectionsMap[iso] = rating to note
                }
            }
        }

        val winsByDate = RetentionAndRitualEngine.parseUnplannedWins(unplannedWinsJson)
            .filter { it.dateIso.startsWith(prefix) }
            .groupBy { it.dateIso }
            .mapValues { (_, list) -> list.map { it.text } }

        val notToDoByDate = parseNotToDoRules(notToDoJson)
            .filter { it.kept && it.dateIso.startsWith(prefix) }
            .groupBy { it.dateIso }
            .mapValues { (_, list) -> list.map { it.title } }

        val candidateDates = LinkedHashSet<String>().apply {
            addAll(reflectionsMap.keys)
            addAll(winsByDate.keys)
            addAll(notToDoByDate.keys)
        }
        if (candidateDates.isEmpty()) return emptyList()

        val windowStartDate = if (month != null) DateYmd(year, month, 1) else DateYmd(year, 1, 1)
        val windowEndDate = if (month != null) {
            DateYmd(year, month, DateTimeUtil.daysInMonth(year, month))
        } else {
            DateYmd(year, 12, 31)
        }
        val windowStartMs = windowStartDate.toStartOfDayMillis()
        val windowEndMs = windowEndDate.toEndOfDayMillis()

        val doneTasksByDate = HashMap<String, Int>()
        CompletedTaskLedger.mergeCompletedTasks(tasks, completedRecords).forEach { t ->
            val ms = t.completedAt ?: return@forEach
            if (ms !in windowStartMs..windowEndMs) return@forEach
            val iso = DateTimeUtil.fromMillis(ms).toIsoString()
            if (iso in candidateDates) {
                doneTasksByDate[iso] = (doneTasksByDate[iso] ?: 0) + 1
            }
        }

        val focusSecsByDate = HashMap<String, Int>()
        focusSessions.forEach { s ->
            if (!s.completed || s.effectiveSeconds < FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS || s.finishedAt !in windowStartMs..windowEndMs) return@forEach
            val iso = DateTimeUtil.fromMillis(s.finishedAt).toIsoString()
            if (iso in candidateDates) {
                focusSecsByDate[iso] = (focusSecsByDate[iso] ?: 0) + s.effectiveSeconds
            }
        }
        val focusMinsByDate = focusSecsByDate.mapValues { it.value / 60 }

        val habitsByDate = HashMap<String, Int>()
        HabitStatsEngine.completedLogs(habitLogs, habits).forEach { log ->
            if (log.dateIso in candidateDates) {
                habitsByDate[log.dateIso] = (habitsByDate[log.dateIso] ?: 0) + 1
            }
        }

        val cleanQuery = query.trim()
        return candidateDates
            .sortedDescending()
            .map { iso ->
                val ref = reflectionsMap[iso]
                ReflectionWallEntry(
                    dateIso = iso,
                    rating = ref?.first ?: 0,
                    note = ref?.second.orEmpty(),
                    wins = winsByDate[iso].orEmpty(),
                    keptNotToDo = notToDoByDate[iso].orEmpty(),
                    tasksDoneCount = doneTasksByDate[iso] ?: 0,
                    focusMinutes = focusMinsByDate[iso] ?: 0,
                    habitsDoneCount = habitsByDate[iso] ?: 0
                )
            }
            .filter { entry ->
                cleanQuery.isEmpty() ||
                    entry.dateIso.contains(cleanQuery, ignoreCase = true) ||
                    entry.note.contains(cleanQuery, ignoreCase = true) ||
                    entry.wins.any { it.contains(cleanQuery, ignoreCase = true) } ||
                    entry.keptNotToDo.any { it.contains(cleanQuery, ignoreCase = true) }
            }
    }
}
