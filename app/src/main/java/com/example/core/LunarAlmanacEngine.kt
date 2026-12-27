package com.example.core

import androidx.compose.runtime.Immutable
import java.util.concurrent.ConcurrentHashMap

/**
 * Offline Traditional Chinese Almanac (黄历 / 干支历 / 十二建除 / 每日宜忌) engine.
 * Computes exact Sexagenary Cycle (年柱/月柱/日柱), 12 Day Officers (建除十二神),
 * Clash & Sha direction (冲煞), 28 Lunar Mansions (二十八宿), and disjoint 宜/忌 guidance.
 */
@Immutable
data class LunarAlmanac(
    val yearGanZhi: String,
    val zodiac: String,
    val monthGanZhi: String,
    val dayGanZhi: String,
    val dayOfficer: String,
    val dayOfficerLabel: String,
    val isAuspicious: Boolean,
    val mansion: String,
    val clashLabel: String,
    val suitable: List<String>,
    val avoid: List<String>,
    val dailyAdvice: String
) {
    val yearLabel: String get() = "${yearGanZhi}${zodiac}年"
    val pillarSummary: String get() = "${yearGanZhi}年 · ${monthGanZhi}月 · ${dayGanZhi}日"
}

object LunarAlmanacEngine {
    private val STEMS = arrayOf("甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸")
    private val BRANCHES = arrayOf("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥")
    private val ZODIACS = arrayOf("鼠", "牛", "虎", "兔", "龙", "蛇", "马", "羊", "猴", "鸡", "狗", "猪")

    // 建除十二神 (exact order from Month Branch)
    private val OFFICERS = arrayOf("建", "除", "满", "平", "定", "执", "破", "危", "成", "收", "开", "闭")

    // 十二建除吉凶分类 (黄道六神: 除/定/执/危/成/开)
    private val AUSPICIOUS_OFFICER_INDICES = setOf(1, 4, 5, 7, 8, 10)

    // 二十八宿 (0..27; anchor 2000-01-01 Saturday = index 16 胃土雉)
    private val MANSIONS = arrayOf(
        "角木蛟", "亢金龙", "氐土貉", "房日兔", "心月狐", "尾火虎", "箕水豹",
        "斗木獬", "牛金牛", "女土蝠", "虚日鼠", "危月燕", "室火猪", "壁水貐",
        "奎木狼", "娄金狗", "胃土雉", "昴日鸡", "毕月乌", "觜火猴", "参水猿",
        "井木犴", "鬼金羊", "柳土獐", "星日马", "张月鹿", "翼火蛇", "轸水蚓"
    )

    // 十二节 (Jie terms) that define traditional solar-term months (月建)
    private val JIE_TO_BRANCH = mapOf(
        "小寒" to 1, // 丑
        "立春" to 2, // 寅
        "惊蛰" to 3, // 卯
        "清明" to 4, // 辰
        "立夏" to 5, // 巳
        "芒种" to 6, // 午
        "小暑" to 7, // 未
        "立秋" to 8, // 申
        "白露" to 9, // 酉
        "寒露" to 10, // 戌
        "立冬" to 11, // 亥
        "大雪" to 0  // 子
    )

    // Verified anchor: 2000-01-01 = 戊午日 (cycle index 54: 戊=4, 午=6)
    private val ANCHOR_DATE = DateYmd(2000, 1, 1)
    private const val ANCHOR_DAY_CYCLE = 54
    private const val ANCHOR_MANSION = 16

    // Authentic 宜/忌 pools indexed by 十二建除 (0=建 .. 11=闭)
    private val OFFICER_SUITABLE: Array<List<String>> = arrayOf(
        listOf("出行", "立券", "会友", "赴任", "祈福", "启程", "谋划", "求学"),      // 0 建
        listOf("扫舍", "理发", "求医", "治病", "整理", "断舍离", "祈福", "解除"),    // 1 除
        listOf("嫁娶", "祈福", "纳财", "开市", "会友", "立券", "交易", "安床"),      // 2 满
        listOf("修造", "涂泥", "整理", "复盘", "修饰垣墙", "静读", "安抚", "养护"),  // 3 平
        listOf("签约", "立券", "会友", "嫁娶", "冠笄", "纳采", "谋事", "定盟"),      // 4 定
        listOf("捕捉", "立约", "修造", "祭祀", "求学", "入宅", "签约", "整顿"),      // 5 执
        listOf("求医", "治病", "破屋", "坏垣", "清理", "除旧", "反省", "辞旧"),      // 6 破
        listOf("安床", "祈福", "祭祀", "静修", "纳财", "整理", "进学", "出行"),      // 7 危
        listOf("开业", "签约", "交易", "纳财", "嫁娶", "入宅", "出行", "会友"),      // 8 成
        listOf("纳财", "收账", "归档", "祭祀", "进人口", "复盘", "纳畜", "储蓄"),    // 9 收
        listOf("开市", "出行", "签约", "入宅", "求职", "会友", "动土", "启新"),      // 10 开
        listOf("修筑", "补垣", "储藏", "静养", "归档", "安床", "塞穴", "内省")       // 11 闭
    )

    private val OFFICER_AVOID: Array<List<String>> = arrayOf(
        listOf("动土", "开仓", "破土", "掘井", "远迁", "争讼"),          // 0 建
        listOf("远行", "赴任", "嫁娶", "开市", "移徙", "借贷"),          // 1 除
        listOf("求医", "服药", "动土", "栽种", "安葬", "词讼"),          // 2 满
        listOf("远行", "开市", "嫁娶", "破土", "词讼", "冒进"),          // 3 平
        listOf("词讼", "远行", "求医", "争执", "破土", "仓促决策"),      // 4 定
        listOf("移徙", "开市", "远行", "借贷", "新船下水", "出货"),      // 5 执
        listOf("嫁娶", "签约", "开业", "远行", "移徙", "纳采"),          // 6 破
        listOf("登高", "行船", "动土", "冒险", "远行", "掘井"),          // 7 危
        listOf("词讼", "争执", "安葬", "借贷", "冒失", "伐木"),          // 8 成
        listOf("开市", "远行", "嫁娶", "借贷", "动土", "破土"),          // 9 收
        listOf("安葬", "破土", "词讼", "伐木", "掘井", "口舌"),          // 10 开
        listOf("开市", "出行", "签约", "求医", "嫁娶", "动土")           // 11 闭
    )

    private val OFFICER_ADVICE: Array<String> = arrayOf(
        "建日万物始生，适合立定目标、开启新程，忌盲目破土与仓促变动。",
        "除日去旧迎新，最宜断舍离、整理清扫与调理身心，轻装前行。",
        "满日丰盈圆满，宜会友交流、纳财立券与推进合作，忌过度透支。",
        "平日平和稳重，宜循序渐进、复盘修整与专注手头要务，忌急躁冒进。",
        "定日稳妥安宁，适合敲定方案、签约立约与重要沟通，忌意气争执。",
        "执日守成笃行，宜按计划推进执行、夯实细节，忌轻易改弦更张。",
        "破日除旧布新，适合清理积弊、排查问题与调整状态，大事宜缓行。",
        "危日居安思危，宜静心专注、细致核验与稳健安排，忌登高涉险。",
        "成日诸事顺遂，黄道佳期，宜开业签约、冲刺收官与重要决策。",
        "收日颗粒归仓，最宜复盘总结、归档整理与梳理财务，忌铺张外借。",
        "开日通达舒展，宜启新布局、拜访洽谈与拓展视野，把握良机。",
        "闭日蓄力藏锋，宜休养生息、沉淀思考与查漏补缺，不宜大兴土木。"
    )

    // Stem-specific accent additions to make consecutive days naturally distinct
    private val STEM_BONUS_SUITABLE = arrayOf(
        "读书", "栽种", "会友", "沐浴", "理财", "扫舍", "修整", "纳财", "静思", "养身"
    )
    private val STEM_BONUS_AVOID = arrayOf(
        "熬夜", "口舌", "急躁", "借贷", "探病", "词讼", "争执", "远行", "破财", "虚耗"
    )

    private const val MAX_ALMANAC_CACHE_SIZE = 256
    private val cacheLock = Any()
    private val cache = object : LinkedHashMap<DateYmd, LunarAlmanac>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<DateYmd, LunarAlmanac>?): Boolean =
            size > MAX_ALMANAC_CACHE_SIZE
    }
    private val jieTermsYearCache = ConcurrentHashMap<Int, List<Pair<DateYmd, Int>>>()

    fun of(date: DateYmd, decoration: DayCalendarDecoration? = null): LunarAlmanac {
        synchronized(cacheLock) {
            cache[date]?.let { return it }
        }
        val computed = compute(date, decoration ?: LunarCalendar.decorate(date))
        synchronized(cacheLock) {
            cache.putIfAbsent(date, computed)?.let { return it }
        }
        return computed
    }

    private fun compute(date: DateYmd, deco: DayCalendarDecoration): LunarAlmanac {
        val daysDiff = DateTimeUtil.daysBetween(ANCHOR_DATE, date)
        val dayCycle = floorMod(ANCHOR_DAY_CYCLE + daysDiff, 60)
        val dayStemIdx = dayCycle % 10
        val dayBranchIdx = dayCycle % 12
        val dayGanZhi = "${STEMS[dayStemIdx]}${BRANCHES[dayBranchIdx]}"

        val mansionIdx = floorMod(ANCHOR_MANSION + daysDiff, 28)
        val mansion = MANSIONS[mansionIdx]

        // Lunar year for display (e.g. 丙午马年)
        val displayYear = deco.lunar?.year ?: date.year
        val yearStemIdx = floorMod(displayYear - 4, 10)
        val yearBranchIdx = floorMod(displayYear - 4, 12)
        val yearGanZhi = "${STEMS[yearStemIdx]}${BRANCHES[yearBranchIdx]}"
        val zodiac = ZODIACS[yearBranchIdx]

        // Exact Solar-Term Month (节气月建) for Month GanZhi and 建除十二神
        val (solarTermYear, monthBranchIdx) = resolveSolarTermMonth(date)
        val stYearStemIdx = floorMod(solarTermYear - 4, 10)
        val yinMonthStemIdx = (stYearStemIdx % 5) * 2 + 2
        val offsetFromYin = floorMod(monthBranchIdx - 2, 12)
        val monthStemIdx = (yinMonthStemIdx + offsetFromYin) % 10
        val monthGanZhi = "${STEMS[monthStemIdx]}${BRANCHES[monthBranchIdx]}"

        // 十二建除神: officerIdx = (dayBranch - monthBranch) mod 12
        val officerIdx = floorMod(dayBranchIdx - monthBranchIdx, 12)
        val officer = OFFICERS[officerIdx]
        val isAuspicious = officerIdx in AUSPICIOUS_OFFICER_INDICES
        val officerLabel = when {
            isAuspicious -> "${officer}日 · 黄道吉日"
            officerIdx == 6 || officerIdx == 11 -> "${officer}日 · 慎行"
            else -> "${officer}日 · 平日"
        }

        // 冲煞: 申子辰煞南，寅午戌煞北，巳酉丑煞东，亥卯未煞西
        val clashBranchIdx = (dayBranchIdx + 6) % 12
        val clashZodiac = ZODIACS[clashBranchIdx]
        val shaDirection = when (dayBranchIdx % 4) {
            0 -> "南"
            1 -> "东"
            2 -> "北"
            else -> "西"
        }
        val clashLabel = "冲${clashZodiac}煞${shaDirection}"

        // Build disjoint 宜 and 忌 lists (deterministic per date, richly varied via officer + stem + mansion)
        val baseSuitable = OFFICER_SUITABLE[officerIdx]
        val baseAvoid = OFFICER_AVOID[officerIdx]

        val startShiftSuit = (dayStemIdx + mansionIdx) % baseSuitable.size
        val startShiftAvoid = (dayBranchIdx + mansionIdx) % baseAvoid.size

        val suitable = LinkedHashSet<String>()
        // Prioritize festival-appropriate activities when applicable
        when (deco.statutoryFestival ?: deco.traditionalFestival) {
            "春节" -> { suitable.add("拜年"); suitable.add("祈福"); suitable.add("团圆") }
            "除夕" -> { suitable.add("守岁"); suitable.add("祭祖"); suitable.add("团圆") }
            "元宵" -> { suitable.add("赏灯"); suitable.add("会友"); suitable.add("祈福") }
            "清明" -> { suitable.add("祭扫"); suitable.add("踏青"); suitable.add("追思") }
            "端午" -> { suitable.add("祈福"); suitable.add("驱邪"); suitable.add("会友") }
            "七夕" -> { suitable.add("祈福"); suitable.add("表白"); suitable.add("会友") }
            "中秋" -> { suitable.add("赏月"); suitable.add("团圆"); suitable.add("会友") }
            "重阳" -> { suitable.add("登高"); suitable.add("敬老"); suitable.add("祈福") }
            "元旦", "国庆节", "劳动节" -> { suitable.add("出行"); suitable.add("会友") }
        }
        for (i in baseSuitable.indices) {
            if (suitable.size >= 5) break
            suitable.add(baseSuitable[(startShiftSuit + i) % baseSuitable.size])
        }
        val bonusSuit = STEM_BONUS_SUITABLE[dayStemIdx]
        if (suitable.size < 6 && bonusSuit !in baseAvoid) {
            suitable.add(bonusSuit)
        }

        val avoid = LinkedHashSet<String>()
        for (i in baseAvoid.indices) {
            if (avoid.size >= 4) break
            val candidate = baseAvoid[(startShiftAvoid + i) % baseAvoid.size]
            if (candidate !in suitable) {
                avoid.add(candidate)
            }
        }
        val bonusAvoid = STEM_BONUS_AVOID[(dayStemIdx + officerIdx) % STEM_BONUS_AVOID.size]
        if (avoid.size < 5 && bonusAvoid !in suitable) {
            avoid.add(bonusAvoid)
        }
        // Guarantee non-empty avoid list even on special festivals
        if (avoid.isEmpty()) {
            avoid.add("急躁")
            avoid.add("争执")
        }

        val advice = buildDailyAdvice(deco, officerIdx)

        return LunarAlmanac(
            yearGanZhi = yearGanZhi,
            zodiac = zodiac,
            monthGanZhi = monthGanZhi,
            dayGanZhi = dayGanZhi,
            dayOfficer = officer,
            dayOfficerLabel = officerLabel,
            isAuspicious = isAuspicious,
            mansion = mansion,
            clashLabel = clashLabel,
            suitable = suitable.toList(),
            avoid = avoid.toList(),
            dailyAdvice = advice
        )
    }

    private fun resolveSolarTermMonth(date: DateYmd): Pair<Int, Int> {
        val jieList = jieTermsYearCache.getOrPut(date.year) {
            LunarCalendar.solarTermsForYear(date.year).entries
                .mapNotNull { (d, name) -> JIE_TO_BRANCH[name]?.let { branch -> d to branch } }
                .sortedBy { it.first }
        }

        // Find the latest Jie term <= date
        val activeJie = jieList.lastOrNull { it.first <= date }
        if (activeJie == null) {
            // Before 小寒 in early January -> still 大雪 (子=0) month of previous solar-term year
            return (date.year - 1) to 0
        }
        val branch = activeJie.second
        // 小寒 (丑=1) still belongs to previous solar-term year (before 立春)
        val solarTermYear = if (branch == 1 && date.month <= 2) date.year - 1 else date.year
        return solarTermYear to branch
    }

    private fun buildDailyAdvice(deco: DayCalendarDecoration, officerIdx: Int): String {
        val festivalNote = when (deco.statutoryFestival ?: deco.traditionalFestival) {
            "春节" -> "新春伊始，万象更新，宜团圆纳福、松弛蓄力。"
            "除夕" -> "岁末辞旧，宜整理年终心绪、阖家团聚。"
            "元宵" -> "上元佳节，宜灯火可亲、与亲友共叙佳话。"
            "清明" -> "清明时节气清景明，宜缅怀踏青、舒展身心。"
            "端午" -> "仲夏安康，宜驱暑养神、兼顾工作与休整。"
            "中秋" -> "月圆人安，宜放下忙碌、静享团圆与慢时光。"
            "重阳" -> "秋高气爽，宜登高远眺、问候长辈与亲友。"
            "国庆节" -> "佳节同庆，宜放松出游或梳理阶段性目标。"
            "劳动节" -> "五一舒缓期，宜劳逸结合、调节生活节奏。"
            "元旦" -> "新年首日，宜立定年度规划、清爽启程。"
            else -> null
        }
        if (festivalNote != null) return festivalNote

        val termNote = deco.solarTerm?.let { term ->
            when (term) {
                "立春", "雨水", "惊蛰", "春分", "谷雨" -> "${term}节气，阳气生发，宜舒展筋骨、顺势开启新计划。"
                "立夏", "小满", "芒种", "夏至", "小暑", "大暑" -> "${term}节气，昼长暑盛，宜清淡饮食、注重午间小憩。"
                "立秋", "处暑", "白露", "秋分", "寒露", "霜降" -> "${term}节气，秋意渐浓，宜润燥收敛、沉淀复盘。"
                else -> "${term}节气，天寒宜藏，宜早睡温补、专注深度事务。"
            }
        }
        if (termNote != null) return termNote

        return OFFICER_ADVICE[officerIdx]
    }

    private fun floorMod(a: Int, b: Int): Int {
        val r = a % b
        return if (r < 0) r + b else r
    }
}
