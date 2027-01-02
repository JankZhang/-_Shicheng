package com.example.core

import androidx.compose.runtime.Immutable
import com.example.data.local.*
import org.json.JSONObject

@Immutable
data class DisciplineStreakInfo(
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val todayLit: Boolean = false,
    val todayTaskLit: Boolean = false,
    val todayFocusLit: Boolean = false,
    val todayHabitLit: Boolean = false,
    val todayFocusMinutes: Int = 0,
    val todayShielded: Boolean = false,
    val yesterdayMissedAndShieldable: Boolean = false,
    val yesterdayDateIso: String = "",
    val remainingShieldsThisMonth: Int = 2,
    val totalShieldsThisMonth: Int = 2,
    val usedShieldsThisMonth: Int = 0,
    val bonusShieldsThisMonth: Int = 0
)

@Immutable
data class AbortReasonItem(
    val reason: String,
    val count: Int,
    val fraction: Float
)

@Immutable
data class AbortReasonSummary(
    val totalAborts: Int = 0,
    val items: List<AbortReasonItem> = emptyList(),
    val advice: String = ""
)

@Immutable
data class EveningReflectionEntry(
    val dateIso: String,
    val rating: Int,
    val note: String,
    val savedAt: Long
)

@Immutable
data class DailyWindDownSummary(
    val today: DateYmd,
    val completedTasksToday: Int,
    val unfinishedTodayTasks: List<TaskEntity>,
    val focusMinutesToday: Int,
    val focusCompletedRoundsToday: Int,
    val habitsCheckedToday: Int,
    val habitsScheduledToday: Int,
    val mitCompletedCount: Int,
    val mitTotalCount: Int,
    val savedReflection: EveningReflectionEntry?
)

enum class LightScrollPaletteSlot {
    DAWN_GOLD,
    DAY_TEAL,
    DUSK_CORAL,
    NIGHT_INDIGO
}

@Immutable
data class LightScrollNode(
    val sessionId: Long,
    val date: DateYmd,
    val dayIndexInRange: Int,
    val durationMinutes: Int,
    val completed: Boolean,
    val paletteSlot: LightScrollPaletteSlot,
    val title: String
)

@Immutable
data class FirstStepTemplate(
    val label: String,
    val emoji: String,
    val steps: List<String>
)

/**
 * Pure behavioral-psychology & motivation calculation engine for Shicheng:
 * - App-wide low-friction Discipline Streak + Monthly Streak Shield allowance
 * - Focus interruption reason analytics + tailored coaching tip
 * - 30-second Evening Wind-Down daily summary & reflections
 * - Light Scroll (拾光画卷) focus progression nodes
 * - Anti-procrastination "Minimal First Step" breakdown presets
 */
object MotivationEngine {

    val DEFAULT_ABORT_REASONS: List<String> = listOf(
        "临时有事打断",
        "走神 / 刷手机",
        "任务太难卡住了",
        "精力不足 / 太累",
        "提前做完了"
    )

    val FIRST_STEP_TEMPLATES: List<FirstStepTemplate> = listOf(
        FirstStepTemplate(
            label = "写作 / 总结",
            emoji = "📝",
            steps = listOf(
                "打开空白文档并写好标题",
                "列出 3 个核心要点提纲",
                "不求完美快速写完初稿",
                "通读微调并最终提交"
            )
        ),
        FirstStepTemplate(
            label = "学习 / 复习",
            emoji = "📚",
            steps = listOf(
                "拿出资料翻到本章目录",
                "精读核心概念 15 分钟",
                "做 2~3 道代表例题检验",
                "合上书口述或记录要点"
            )
        ),
        FirstStepTemplate(
            label = "办事 / 项目",
            emoji = "🛠️",
            steps = listOf(
                "写清完成标准与最晚节点",
                "备齐所需资料或发一条确认消息",
                "推进最关键的核心动作",
                "核对收尾并归档成果"
            )
        )
    )

    fun parseShieldDates(csv: String): Set<String> =
        csv.split(",")
            .map { it.trim() }
            .filter { DateYmd.parse(it) != null }
            .toSet()

    /**
     * Computes app-wide Discipline Streak.
     * Any single day qualifies when ANY ONE of the following holds:
     * 1) Completed >= 1 task on that date, OR
     * 2) Completed >= 15 minutes of focus on that date, OR
     * 3) Checked in >= 1 habit on that date, OR
     * 4) Protected by a Streak Shield on that date.
     */
    fun computeDisciplineStreak(
        tasks: List<TaskEntity>,
        focusSessions: List<FocusSessionEntity>,
        habitLogs: List<HabitLogEntity>,
        shieldDatesCsv: String,
        today: DateYmd = DateTimeUtil.today(),
        habits: List<HabitEntity>? = null,
        completedRecords: List<CompletedTaskRecordEntity> = emptyList()
    ): DisciplineStreakInfo {
        val shieldDays = HashSet<Long>()
        parseShieldDates(shieldDatesCsv).forEach { iso ->
            DateYmd.parse(iso)?.let { shieldDays.add(it.toEpochDay()) }
        }

        val taskCompletedDays = HashSet<Long>()
        CompletedTaskLedger.mergeCompletedTasks(tasks, completedRecords).forEach { t ->
            t.completedAt?.let { ms ->
                taskCompletedDays.add(DateTimeUtil.fromMillis(ms).toEpochDay())
            }
        }

        val focusSecondsByDay = HashMap<Long, Int>()
        focusSessions.forEach { s ->
            if (s.completed && s.effectiveSeconds >= FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS) {
                val ep = DateTimeUtil.fromMillis(s.finishedAt).toEpochDay()
                focusSecondsByDay[ep] = (focusSecondsByDay[ep] ?: 0) + s.effectiveSeconds
            }
        }

        val habitQualifiedDays = HashSet<Long>()
        HabitStatsEngine.completedLogs(habitLogs, habits).forEach { log ->
            DateYmd.parse(log.dateIso)?.let { habitQualifiedDays.add(it.toEpochDay()) }
        }

        val naturalActiveDays = HashSet<Long>(taskCompletedDays.size + habitQualifiedDays.size + focusSecondsByDay.size).apply {
            addAll(taskCompletedDays)
            focusSecondsByDay.forEach { (ep, secs) ->
                if (secs >= 15 * 60) add(ep)
            }
            addAll(habitQualifiedDays)
        }
        val allQualifiedDays = HashSet<Long>(naturalActiveDays.size + shieldDays.size).apply {
            addAll(naturalActiveDays)
            addAll(shieldDays)
        }

        val todayEpoch = today.toEpochDay()
        val yesterdayEpoch = todayEpoch - 1L
        val dayBeforeYesterdayEpoch = todayEpoch - 2L

        val todayTaskLit = todayEpoch in taskCompletedDays
        val todayFocusMinutes = (focusSecondsByDay[todayEpoch] ?: 0) / 60
        val todayFocusLit = todayFocusMinutes >= 15
        val todayHabitLit = todayEpoch in habitQualifiedDays
        val todayShielded = todayEpoch in shieldDays
        val todayLit = todayEpoch in allQualifiedDays

        // Current streak: start from today if lit, else from yesterday if lit (grace period during the day)
        var currentStreak = 0
        var cursorEpoch = if (todayLit) todayEpoch else yesterdayEpoch
        while (cursorEpoch in allQualifiedDays && currentStreak < 3650) {
            currentStreak++
            cursorEpoch--
        }

        // Longest streak across all qualified days via primitive LongArray sort (zero string/DateYmd parsing)
        val sortedEpochs = LongArray(allQualifiedDays.size)
        var idx = 0
        allQualifiedDays.forEach { sortedEpochs[idx++] = it }
        sortedEpochs.sort()
        var longest = 0
        var run = 0
        for (i in sortedEpochs.indices) {
            if (i > 0 && sortedEpochs[i] == sortedEpochs[i - 1] + 1L) {
                run++
            } else {
                run = 1
            }
            if (run > longest) longest = run
        }
        if (currentStreak > longest) longest = currentStreak

        // Monthly shield quota: 2 base shields/month + 1 bonus shield for each 7 natural active days this month (up to +2)
        val monthStartEpoch = DateYmd(today.year, today.month, 1).toEpochDay()
        val monthEndEpoch = DateYmd(today.year, today.month, DateTimeUtil.daysInMonth(today.year, today.month)).toEpochDay()
        var usedThisMonth = 0
        shieldDays.forEach { ep -> if (ep in monthStartEpoch..monthEndEpoch) usedThisMonth++ }
        var naturalDaysThisMonth = 0
        naturalActiveDays.forEach { ep -> if (ep in monthStartEpoch..monthEndEpoch) naturalDaysThisMonth++ }
        val bonusThisMonth = (naturalDaysThisMonth / 7).coerceAtMost(2)
        val totalThisMonth = 2 + bonusThisMonth
        val remainingThisMonth = (totalThisMonth - usedThisMonth).coerceAtLeast(0)

        val yesterdayDate = DateTimeUtil.fromEpochDay(yesterdayEpoch)
        val remainingForYesterdayMonth = if (yesterdayDate.year == today.year && yesterdayDate.month == today.month) {
            remainingThisMonth
        } else {
            val yMonthStart = DateYmd(yesterdayDate.year, yesterdayDate.month, 1).toEpochDay()
            val yMonthEnd = DateYmd(
                yesterdayDate.year,
                yesterdayDate.month,
                DateTimeUtil.daysInMonth(yesterdayDate.year, yesterdayDate.month)
            ).toEpochDay()
            var yUsed = 0
            shieldDays.forEach { ep -> if (ep in yMonthStart..yMonthEnd) yUsed++ }
            var yNatural = 0
            naturalActiveDays.forEach { ep -> if (ep in yMonthStart..yMonthEnd) yNatural++ }
            val yTotal = 2 + (yNatural / 7).coerceAtMost(2)
            (yTotal - yUsed).coerceAtLeast(0)
        }

        val yesterdayMissedAndShieldable =
            yesterdayEpoch !in allQualifiedDays &&
                dayBeforeYesterdayEpoch in allQualifiedDays &&
                remainingForYesterdayMonth > 0

        return DisciplineStreakInfo(
            currentStreakDays = currentStreak,
            longestStreakDays = longest,
            todayLit = todayLit,
            todayTaskLit = todayTaskLit,
            todayFocusLit = todayFocusLit,
            todayHabitLit = todayHabitLit,
            todayFocusMinutes = todayFocusMinutes,
            todayShielded = todayShielded,
            yesterdayMissedAndShieldable = yesterdayMissedAndShieldable,
            yesterdayDateIso = yesterdayDate.toIsoString(),
            remainingShieldsThisMonth = remainingThisMonth,
            totalShieldsThisMonth = totalThisMonth,
            usedShieldsThisMonth = usedThisMonth,
            bonusShieldsThisMonth = bonusThisMonth
        )
    }

    fun analyzeAbortReasons(json: String): AbortReasonSummary {
        val counts = LinkedHashMap<String, Int>()
        runCatching {
            val obj = JSONObject(json.ifBlank { "{}" })
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next().trim()
                val v = obj.optInt(k, 0)
                if (k.isNotEmpty() && v > 0) {
                    counts[k] = v
                }
            }
        }
        val total = counts.values.sum()
        if (total <= 0) return AbortReasonSummary()
        val sorted = counts.entries
            .sortedByDescending { it.value }
            .map { (k, v) ->
                AbortReasonItem(
                    reason = k,
                    count = v,
                    fraction = (v.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                )
            }
        val top = sorted.first().reason
        val advice = when {
            top.contains("刷手机") || top.contains("走神") ->
                "高频分心来自手机干扰：建议开启「专注应用屏蔽」，并把杂念随手记进「杂念便签」。"
            top.contains("太难") || top.contains("卡住") ->
                "遇到难题容易中断：下次先用「最小第一步」拆出一个 2 分钟小动作，再点「先做 5 分钟」热身。"
            top.contains("太累") || top.contains("精力") ->
                "精力不足时强撑反而消耗信心：可以把番茄时长暂时调短到 15~20 分钟，累了就用护盾安心休整。"
            top.contains("提前做完") ->
                "经常提前完成说明效率很高！下次可直接选 15 分钟倒计时，或顺手推进下一条子任务。"
            else ->
                "临时打断较多时，可尝试在安静整块时段开启专注，并随时使用「暂停」保留进度。"
        }
        return AbortReasonSummary(totalAborts = total, items = sorted, advice = advice)
    }

    fun parseEveningReflection(json: String, dateIso: String): EveningReflectionEntry? {
        return runCatching {
            val root = JSONObject(json.ifBlank { "{}" })
            val obj = root.optJSONObject(dateIso) ?: return null
            EveningReflectionEntry(
                dateIso = dateIso,
                rating = obj.optInt("rating", 4).coerceIn(1, 5),
                note = obj.optString("note", ""),
                savedAt = obj.optLong("savedAt", 0L)
            )
        }.getOrNull()
    }

    fun computeDailyWindDownSummary(
        tasks: List<TaskEntity>,
        focusSessions: List<FocusSessionEntity>,
        habits: List<HabitEntity>,
        habitLogs: List<HabitLogEntity>,
        habitFreezes: List<HabitFreezeEntity>,
        mitDateIso: String,
        mitTaskIds: List<Long>,
        reflectionsJson: String,
        today: DateYmd = DateTimeUtil.today(),
        completedRecords: List<CompletedTaskRecordEntity> = emptyList(),
        mitDoneSnapshotsJson: String = "[]",
        subtasks: List<SubtaskEntity> = emptyList()
    ): DailyWindDownSummary {
        val todayIso = today.toIsoString()
        val startMs = today.toStartOfDayMillis()
        val endMs = today.toEndOfDayMillis()

        val completedToday = CompletedTaskLedger.mergeCompletedTasks(tasks, completedRecords).count {
            it.completedAt != null && it.completedAt in startMs..endMs
        }
        val unfinishedToday = tasks.filter { t ->
            !t.isNote && t.status == TaskStatus.TODO && t.dueAt != null && t.dueAt <= endMs
        }.sortedBy { it.dueAt }

        val todayFocus = focusSessions.filter {
            it.completed &&
                it.effectiveSeconds >= FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS &&
                it.finishedAt in startMs..endMs
        }
        val focusMins = todayFocus.sumOf { it.effectiveSeconds } / 60

        val activeHabits = habits.filter { !it.isArchived && !it.isTrashed }
        val logsByHabit = habitLogs.groupBy { it.habitId }
        val freezesByHabit = habitFreezes.groupBy { it.habitId }
        var scheduled = 0
        var checked = 0
        activeHabits.forEach { h ->
            if (HabitStatsEngine.isScheduledDay(h, today)) {
                val st = HabitStatsEngine.computeStats(h, logsByHabit[h.id].orEmpty(), freezesByHabit[h.id].orEmpty(), today)
                if (st.isTodayChecked) {
                    scheduled++
                    checked++
                } else if (!st.isTodayFrozen && !st.isTodaySkipped) {
                    scheduled++
                }
            }
        }

        val effectiveMitIds = if (mitDateIso == todayIso) mitTaskIds else emptyList()
        val tasksById = tasks.associateBy { it.id }
        val subtasksById = subtasks.associateBy { it.id }
        val mitDoneSnaps = CompletedTaskLedger.parseMitDoneSnapshots(mitDoneSnapshotsJson, todayIso)
        val activeMitItems = CompletedTaskLedger.resolveMitItems(
            mitIds = effectiveMitIds,
            tasksById = tasksById,
            subtasksById = subtasksById,
            doneSnapshotIds = mitDoneSnaps.map { it.taskId }.toSet()
        )
        val deletedDoneMitSnaps = mitDoneSnaps
            .filter { snap -> activeMitItems.none { it.mitId == snap.taskId } }
        val mitCompleted = activeMitItems.count { it.isDone } + deletedDoneMitSnaps.size
        val mitTotal = activeMitItems.size + deletedDoneMitSnaps.size

        return DailyWindDownSummary(
            today = today,
            completedTasksToday = completedToday,
            unfinishedTodayTasks = unfinishedToday,
            focusMinutesToday = focusMins,
            focusCompletedRoundsToday = todayFocus.size,
            habitsCheckedToday = checked,
            habitsScheduledToday = scheduled,
            mitCompletedCount = mitCompleted,
            mitTotalCount = mitTotal,
            savedReflection = parseEveningReflection(reflectionsJson, todayIso)
        )
    }

    fun buildLightScrollNodes(
        sessions: List<FocusSessionEntity>,
        isMonthScope: Boolean,
        today: DateYmd = DateTimeUtil.today(),
        rangeStartOverride: DateYmd? = null,
        rangeEndOverride: DateYmd? = null
    ): List<LightScrollNode> {
        val rangeStart = rangeStartOverride ?: if (isMonthScope) DateYmd(today.year, today.month, 1) else today.plusDays(-6)
        val rangeEnd = rangeEndOverride ?: if (isMonthScope) {
            val daysInMonth = DateTimeUtil.daysInMonth(today.year, today.month)
            DateYmd(today.year, today.month, daysInMonth)
        } else {
            today
        }
        val startMs = rangeStart.toStartOfDayMillis()
        val endMs = rangeEnd.toEndOfDayMillis()

        return sessions
            .filter { it.finishedAt in startMs..endMs && it.effectiveSeconds >= 30 }
            .sortedBy { it.finishedAt }
            .map { s ->
                val d = DateTimeUtil.fromMillis(s.finishedAt)
                val hm = DateTimeUtil.timeFromMillis(s.finishedAt)
                val slot = when (hm.hour) {
                    in 5..10 -> LightScrollPaletteSlot.DAWN_GOLD
                    in 11..16 -> LightScrollPaletteSlot.DAY_TEAL
                    in 17..20 -> LightScrollPaletteSlot.DUSK_CORAL
                    else -> LightScrollPaletteSlot.NIGHT_INDIGO
                }
                val dayIdx = DateTimeUtil.daysBetween(rangeStart, d).coerceAtLeast(0)
                LightScrollNode(
                    sessionId = s.id,
                    date = d,
                    dayIndexInRange = dayIdx,
                    durationMinutes = (s.effectiveSeconds / 60).coerceAtLeast(1),
                    completed = s.completed,
                    paletteSlot = slot,
                    title = s.taskTitleSnapshot?.takeIf { it.isNotBlank() } ?: "自由专注"
                )
            }
    }
}
