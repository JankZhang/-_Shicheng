package com.example.core

import androidx.compose.runtime.Immutable
import com.example.data.local.*
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.roundToInt

enum class NowEnergyOption(val code: Int, val emoji: String, val label: String, val hint: String) {
    HIGH(2, "⚡", "头脑清醒", "优先攻克高价值核心任务"),
    NORMAL(1, "🌤️", "状态一般", "稳步推进适中难度的待办"),
    TIRED(0, "🪫", "有点疲惫", "挑选轻松收尾或 5 分钟破冰")
}

@Immutable
data class NowPickerRecommendation(
    val task: TaskEntity,
    val suggestedMinutes: Int,
    val reasonTag: String,
    val explanation: String,
    val nextSubtaskTitle: String? = null
)

enum class GoalBlueprintTemplate(
    val id: String,
    val emoji: String,
    val title: String,
    val subtitle: String
) {
    EXAM("exam", "📚", "备考冲刺", "教材梳理 → 真题演练 → 错题复盘与模考"),
    PROJECT("project", "🚀", "论文/项目交付", "大纲立项 → 主体推进 → 润色验收"),
    SKILL("skill", "🎸", "技能精进", "基础入门 → 刻意练习 → 实战输出"),
    FITNESS("fitness", "🏃", "体能/作品冲刺", "适应启动 → 强度爬坡 → 赛前调整与冲线")
}

@Immutable
data class GoalBlueprintStep(
    val id: String,
    val phaseLabel: String,
    val title: String,
    val dueDate: DateYmd,
    val priority: Int,
    val estimatedPomodoros: Int,
    val selected: Boolean = true
)

@Immutable
data class DayPlanRealismInfo(
    val isOverloaded: Boolean,
    val estimatedTaskMinutes: Int,
    val availableFreeMinutes: Int,
    val todayTodoCount: Int,
    val movableLowPriorityTaskIds: List<Long>,
    val summaryMessage: String
)

@Immutable
data class TimeCalibrationStats(
    val sampleCount: Int,
    val totalEstimatedPomos: Int,
    val totalActualPomos: Int,
    val biasPercent: Int,
    val accuracyLabel: String,
    val advice: String
)

@Immutable
data class WeeklyChallengeItem(
    val id: String,
    val emoji: String,
    val title: String,
    val subtitle: String,
    val currentValue: Int,
    val targetValue: Int,
    val unit: String,
    val rewardBeans: Int,
    val isCompleted: Boolean,
    val isClaimed: Boolean
) {
    val progress: Float
        get() = if (targetValue <= 0) 0f else (currentValue.toFloat() / targetValue).coerceIn(0f, 1f)
}

@Immutable
data class DisciplineContract(
    val id: String,
    val title: String,
    val pledge: String,
    val rewardText: String,
    val durationDays: Int,
    val startDateIso: String,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val completedLitDays: Int? = null
)

@Immutable
data class DisciplineContractProgress(
    val contract: DisciplineContract,
    val elapsedDays: Int,
    val litDaysCount: Int,
    val dayStatuses: List<Pair<DateYmd, Boolean>>,
    val isPeriodFinished: Boolean,
    val isSuccess: Boolean,
    val requiredLitDays: Int
)

@Immutable
data class MonthlyJournalSummary(
    val year: Int,
    val month: Int,
    val totalFocusMinutes: Int,
    val totalCompletedTasks: Int,
    val totalHabitCheckIns: Int,
    val activeDaysCount: Int,
    val totalDaysInMonth: Int,
    val equivalentMilestoneText: String,
    val topTagOrTheme: String,
    val earliestStartHm: String?,
    val latestFinishHm: String?,
    val bestDayIso: String?,
    val bestDayFocusMins: Int,
    val reflectionHighlight: String?
)

@Immutable
data class TimeCapsuleLetter(
    val id: String,
    val title: String,
    val body: String,
    val createdDateIso: String,
    val unlockDateIso: String,
    val createdFocusMinutesSnapshot: Int,
    val createdTasksDoneSnapshot: Int,
    val createdStreakSnapshot: Int,
    val openedAt: Long? = null
)

object MomentumProEngine {

    fun pickBestTaskForNow(
        tasks: List<TaskEntity>,
        subtasksByTask: Map<Long, List<SubtaskEntity>>,
        mitIdsToday: List<Long>,
        estimatedPomos: Map<Long, Int>,
        postponeCounts: Map<Long, Int>,
        availableMinutes: Int,
        energy: NowEnergyOption,
        pomodoroMinutes: Int,
        excludedIds: Set<Long>,
        today: DateYmd = DateTimeUtil.today(),
        nowMillis: Long = System.currentTimeMillis(),
        lockedNodeIds: Set<Long> = emptySet(),
        mitSubtaskIdsToday: Set<Long> = emptySet()
    ): NowPickerRecommendation? {
        val todayEndMs = today.toEndOfDayMillis()
        val todayStartMs = today.toStartOfDayMillis()
        val candidates = tasks.filter {
            !it.isNote && it.status == TaskStatus.TODO && it.id !in excludedIds && it.id !in lockedNodeIds
        }
        if (candidates.isEmpty()) return null

        val pomoMin = pomodoroMinutes.coerceIn(10, 60)
        val mitSet = mitIdsToday.toHashSet()

        fun isSubtaskActionable(sub: SubtaskEntity): Boolean =
            !sub.isDone && FocusGoalFilter.encodeSubtaskFocusId(sub.id) !in lockedNodeIds

        fun score(t: TaskEntity): Pair<Int, String> {
            var pts = 0
            var reason = "贴合当前时段"
            val estPomos = estimatedPomos[t.id] ?: 1
            val estMins = estPomos * pomoMin
            val isMit = t.id in mitSet
            val isOverdue = TaskScheduleEngine.isTaskOverdue(t, today, nowMillis)
            val isDueToday = t.dueAt != null && t.dueAt in todayStartMs..todayEndMs
            val postpones = postponeCounts[t.id] ?: 0
            val hasPendingSub = subtasksByTask[t.id]?.any(::isSubtaskActionable) == true

            if (isMit) {
                pts += 42
                reason = "今日核心主线 ⭐"
            }
            if (isOverdue) {
                pts += 26
                if (!isMit) reason = "已逾期，优先清障"
            } else if (isDueToday) {
                pts += 22
                if (!isMit) reason = "今日到期"
            }

            val effPrio = t.effectivePriority()
            pts += when (effPrio) {
                TaskPriority.HIGH -> 18
                TaskPriority.MEDIUM -> 10
                TaskPriority.LOW -> 4
                else -> 0
            }
            if (t.effectiveQuadrant() == TaskQuadrant.URGENT_IMPORTANT) pts += 12

            if (availableMinutes <= 15) {
                if (estPomos <= 1 || hasPendingSub) {
                    pts += 24
                    if (reason == "贴合当前时段") reason = "短空档正好拿下"
                } else {
                    pts -= 12
                }
            } else if (availableMinutes >= 40) {
                if (estPomos >= 2 || isMit || effPrio == TaskPriority.HIGH) {
                    pts += 20
                    if (reason == "贴合当前时段") reason = "整块时间适合深潜"
                }
            } else {
                if (estMins in 15..35) pts += 16
            }

            when (energy) {
                NowEnergyOption.HIGH -> {
                    if (effPrio == TaskPriority.HIGH || isMit || estPomos >= 2) pts += 20
                }
                NowEnergyOption.NORMAL -> {
                    if (estPomos in 1..2) pts += 12
                }
                NowEnergyOption.TIRED -> {
                    if (estPomos <= 1 && effPrio != TaskPriority.HIGH) {
                        pts += 26
                        reason = "低耗能轻松推进 🪫"
                    } else if (hasPendingSub) {
                        pts += 14
                        reason = "只做 1 条子步骤"
                    } else if (postpones >= 3) {
                        pts += 10
                        reason = "顺延多次 · 5 分钟破冰"
                    } else {
                        pts -= 8
                    }
                }
            }

            if (postpones >= 3 && energy != NowEnergyOption.TIRED) {
                pts += 12
                if (!isMit) reason = "已顺延 ${postpones} 次 · 趁现在破冰"
            }

            return pts to reason
        }

        var best: TaskEntity? = null
        var bestScore = Int.MIN_VALUE
        var reasonTag = "贴合当前时段"
        for (c in candidates) {
            val (s, r) = score(c)
            if (best == null || s > bestScore) {
                best = c
                bestScore = s
                reasonTag = r
            }
        }
        val winner = best ?: return null
        val actionableSubs = subtasksByTask[winner.id].orEmpty().filter(::isSubtaskActionable)
        val firstSub = (actionableSubs.firstOrNull { it.id in mitSubtaskIdsToday } ?: actionableSubs.firstOrNull())?.title
        val suggestedMins = when {
            energy == NowEnergyOption.TIRED -> 5
            availableMinutes <= 15 -> availableMinutes.coerceIn(5, 15)
            availableMinutes >= 45 -> pomoMin.coerceAtMost(45)
            else -> pomoMin.coerceAtMost(availableMinutes)
        }
        val explanation = when {
            energy == NowEnergyOption.TIRED -> "状态偏累不硬扛，只启动 5 分钟破冰，把惯性带起来就赢了。"
            firstSub != null -> "已有明确子步骤，直接从「$firstSub」开干，零思考成本。"
            availableMinutes <= 15 -> "利用这 ${availableMinutes} 分钟碎片时间推进一小段，立刻收获完成感。"
            else -> "当前精力与时长都很匹配，专心打完这一轮就能稳稳拉开进度。"
        }
        return NowPickerRecommendation(
            task = winner,
            suggestedMinutes = suggestedMins,
            reasonTag = reasonTag,
            explanation = explanation,
            nextSubtaskTitle = firstSub
        )
    }

    fun buildGoalBlueprintSteps(
        countdown: CountdownEntity,
        template: GoalBlueprintTemplate,
        today: DateYmd = DateTimeUtil.today()
    ): List<GoalBlueprintStep> {
        val targetDate = MotivationAdvancedEngine.resolveNextCountdownDate(countdown, today)
            ?: today.plusDays(30)
        val actualDays = DateTimeUtil.daysBetween(today, targetDate)
        if (actualDays < 0) return emptyList()
        val spanDays = actualDays.coerceAtMost(180)
        val cleanTitle = countdown.name.trim().take(18).ifBlank { "目标" }

        data class RawStep(val phase: String, val frac: Double, val title: String, val priority: Int, val pomos: Int)
        val rawSteps = when (template) {
            GoalBlueprintTemplate.EXAM -> listOf(
                RawStep("筑基期", 0.08, "「$cleanTitle」梳理考试大纲与薄弱模块清单", TaskPriority.HIGH, 2),
                RawStep("筑基期", 0.25, "「$cleanTitle」完成第一轮核心知识框架通读", TaskPriority.MEDIUM, 4),
                RawStep("推进期", 0.45, "「$cleanTitle」高频题型专项刷题与笔记归档", TaskPriority.HIGH, 4),
                RawStep("推进期", 0.65, "「$cleanTitle」近 3 年真题计时演练与复盘", TaskPriority.HIGH, 3),
                RawStep("冲刺期", 0.82, "「$cleanTitle」错题本清零与高频考点速记", TaskPriority.HIGH, 3),
                RawStep("冲刺期", 0.94, "「$cleanTitle」考前全真模拟与物资/作息确认", TaskPriority.MEDIUM, 2)
            )
            GoalBlueprintTemplate.PROJECT -> listOf(
                RawStep("筑基期", 0.10, "「$cleanTitle」明确交付标准、拆解核心大纲", TaskPriority.HIGH, 2),
                RawStep("筑基期", 0.28, "「$cleanTitle」收集关键资料与前置素材", TaskPriority.MEDIUM, 2),
                RawStep("推进期", 0.50, "「$cleanTitle」完成主体初稿（先完成再完美）", TaskPriority.HIGH, 5),
                RawStep("推进期", 0.72, "「$cleanTitle」关键细节打磨与查漏补缺", TaskPriority.HIGH, 3),
                RawStep("冲刺期", 0.88, "「$cleanTitle」通篇自查、排版/演示预演", TaskPriority.MEDIUM, 2),
                RawStep("冲刺期", 0.96, "「$cleanTitle」最终验收与提前归档交付", TaskPriority.HIGH, 1)
            )
            GoalBlueprintTemplate.SKILL -> listOf(
                RawStep("筑基期", 0.10, "「$cleanTitle」选定 1 套核心教材与每日最小练习量", TaskPriority.HIGH, 1),
                RawStep("筑基期", 0.30, "「$cleanTitle」攻克前 3 个最常用基础动作/概念", TaskPriority.MEDIUM, 3),
                RawStep("推进期", 0.55, "「$cleanTitle」完成 1 个小型模仿练习作品", TaskPriority.HIGH, 4),
                RawStep("推进期", 0.76, "「$cleanTitle」针对卡壳难点做刻意练习复盘", TaskPriority.MEDIUM, 3),
                RawStep("冲刺期", 0.92, "「$cleanTitle」独立输出阶段成果并记录复盘", TaskPriority.HIGH, 3)
            )
            GoalBlueprintTemplate.FITNESS -> listOf(
                RawStep("筑基期", 0.10, "「$cleanTitle」测试当前基线并定好保底训练频次", TaskPriority.MEDIUM, 1),
                RawStep("筑基期", 0.30, "「$cleanTitle」完成适应期连续 3 次打卡", TaskPriority.MEDIUM, 2),
                RawStep("推进期", 0.55, "「$cleanTitle」核心强度/产量爬坡阶段突破", TaskPriority.HIGH, 3),
                RawStep("推进期", 0.78, "「$cleanTitle」阶段拉练与节奏调整", TaskPriority.HIGH, 3),
                RawStep("冲刺期", 0.93, "「$cleanTitle」赛前/验收前状态恢复与装备检查", TaskPriority.MEDIUM, 1)
            )
        }

        val maxOffset = if (spanDays >= 3) spanDays - 1 else spanDays
        return rawSteps.mapIndexed { idx, s ->
            val dayOffset = (spanDays * s.frac).roundToInt().coerceIn(0, maxOffset.coerceAtLeast(0))
            GoalBlueprintStep(
                id = "${template.id}_$idx",
                phaseLabel = s.phase,
                title = s.title,
                dueDate = today.plusDays(dayOffset),
                priority = s.priority,
                estimatedPomodoros = s.pomos,
                selected = true
            )
        }
    }

    fun computeDayPlanRealism(
        tasks: List<TaskEntity>,
        mitIdsToday: List<Long>,
        estimatedPomos: Map<Long, Int>,
        pomodoroMinutes: Int,
        dayLoad: DayLoadEstimate,
        today: DateYmd = DateTimeUtil.today()
    ): DayPlanRealismInfo {
        val todayStart = today.toStartOfDayMillis()
        val todayEnd = today.toEndOfDayMillis()
        val todayTodos = tasks.filter {
            !it.isNote && it.status == TaskStatus.TODO && it.dueAt != null && it.dueAt in todayStart..todayEnd
        }
        val pomoMin = pomodoroMinutes.coerceIn(15, 60)
        val estimatedTotalMins = todayTodos.sumOf { t ->
            val p = estimatedPomos[t.id] ?: 1
            p * pomoMin
        }
        val effectiveBudgetMins = (dayLoad.freeMinutes * 0.70).roundToInt().coerceAtLeast(90)
        val overloaded = todayTodos.size >= 5 && estimatedTotalMins > effectiveBudgetMins + 45

        val mitSet = mitIdsToday.toHashSet()
        val movable = todayTodos
            .filter {
                it.id !in mitSet &&
                    it.effectivePriority() != TaskPriority.HIGH &&
                    it.effectiveQuadrant() != TaskQuadrant.URGENT_IMPORTANT
            }
            .sortedWith(compareBy<TaskEntity> { it.effectivePriority() }.thenByDescending { estimatedPomos[it.id] ?: 1 })
            .take(((todayTodos.size - 3).coerceAtLeast(1)).coerceAtMost(4))
            .map { it.id }

        val estHours = String.format("%.1f", estimatedTotalMins / 60.0)
        val freeHours = String.format("%.1f", effectiveBudgetMins / 60.0)
        val msg = "今日 ${todayTodos.size} 条待办约需 ${estHours}h，而扣除日程/课表后的专注预算约 ${freeHours}h。先减负更易完成！"
        return DayPlanRealismInfo(
            isOverloaded = overloaded,
            estimatedTaskMinutes = estimatedTotalMins,
            availableFreeMinutes = effectiveBudgetMins,
            todayTodoCount = todayTodos.size,
            movableLowPriorityTaskIds = movable,
            summaryMessage = msg
        )
    }

    fun computeTimeCalibrationStats(
        tasks: List<TaskEntity>,
        focusSessions: List<FocusSessionEntity>,
        estimatedPomos: Map<Long, Int>,
        completedRecords: List<CompletedTaskRecordEntity> = emptyList(),
        subtasksById: Map<Long, SubtaskEntity> = emptyMap()
    ): TimeCalibrationStats {
        if (estimatedPomos.isEmpty()) {
            return TimeCalibrationStats(
                sampleCount = 0,
                totalEstimatedPomos = 0,
                totalActualPomos = 0,
                biasPercent = 0,
                accuracyLabel = "待积累样本",
                advice = "在任务编辑页为重要任务标上「预估番茄数」并用番茄钟完成，即可解锁你的个人时间感校准报告。"
            )
        }
        val actualByTask = focusSessions
            .filter { it.completed && it.effectiveSeconds >= FocusGoalFilter.DEEP_FOCUS_MIN_SECONDS && it.taskId != null }
            .mapNotNull { session ->
                val rawId = session.taskId ?: return@mapNotNull null
                val subId = FocusGoalFilter.decodeSubtaskId(rawId)
                if (subId != null) subtasksById[subId]?.taskId else rawId.takeIf { it > 0L }
            }
            .groupingBy { it }
            .eachCount()

        val occurrenceCountByTask = LinkedHashMap<Long, Int>()
        CompletedTaskLedger.mergeCompletedTasks(tasks, completedRecords).forEach { t ->
            val resolvedTaskId = CompletedTaskLedger.decodeRecurringTaskId(t.id) ?: t.id
            occurrenceCountByTask[resolvedTaskId] = (occurrenceCountByTask[resolvedTaskId] ?: 0) + 1
        }
        var samples = 0
        var sumEst = 0
        var sumAct = 0
        occurrenceCountByTask.forEach { (resolvedTaskId, occurrenceCount) ->
            val est = estimatedPomos[resolvedTaskId] ?: return@forEach
            val act = actualByTask[resolvedTaskId] ?: return@forEach
            if (est > 0 && act > 0 && occurrenceCount > 0) {
                samples += occurrenceCount
                sumEst += est * occurrenceCount
                sumAct += act
            }
        }
        if (samples == 0 || sumEst == 0) {
            return TimeCalibrationStats(
                sampleCount = 0,
                totalEstimatedPomos = 0,
                totalActualPomos = 0,
                biasPercent = 0,
                accuracyLabel = "待完成首条带预估任务",
                advice = "已设置预估番茄的任务在专注完成后会自动纳入校准，帮助你克服规划谬误。"
            )
        }
        val bias = (((sumAct - sumEst).toDouble() / sumEst) * 100.0).roundToInt()
        val (label, advice) = when {
            abs(bias) <= 15 -> "时间感很准 🎯" to "你的预估与实际消耗误差仅 ${abs(bias)}%，排期节奏非常健康！"
            bias > 15 -> "偏乐观（多花 ${bias}%）" to "实际耗时平均比预估多 ${bias}%，下次排重要任务时建议顺手多留 1 个番茄缓冲，完成率会大幅提升。"
            else -> "偏保守（快了 ${abs(bias)}%）" to "你执行得比预想更快！实际比预估节省 ${abs(bias)}%，可以更自信地安排主线任务。"
        }
        return TimeCalibrationStats(
            sampleCount = samples,
            totalEstimatedPomos = sumEst,
            totalActualPomos = sumAct,
            biasPercent = bias,
            accuracyLabel = label,
            advice = advice
        )
    }

    fun computeWeeklyChallenges(
        tasks: List<TaskEntity>,
        focusSessions: List<FocusSessionEntity>,
        habitLogs: List<HabitLogEntity>,
        weekStartDay: Int,
        storedWeekIso: String,
        claimedIdsCsv: String,
        today: DateYmd = DateTimeUtil.today(),
        habits: List<HabitEntity>? = null,
        completedRecords: List<CompletedTaskRecordEntity> = emptyList()
    ): Pair<String, List<WeeklyChallengeItem>> {
        val weekStart = DateTimeUtil.startOfWeek(today, weekStartDay)
        val weekIso = weekStart.toIsoString()
        val weekStartMs = weekStart.toStartOfDayMillis()
        val weekEndMs = weekStart.plusDays(6).toEndOfDayMillis()
        val prevWeekStartMs = weekStart.plusDays(-7).toStartOfDayMillis()
        val prevWeekEndMs = weekStart.plusDays(-1).toEndOfDayMillis()

        val claimed = if (storedWeekIso == weekIso) {
            claimedIdsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        } else emptySet()

        val thisWeekFocus = focusSessions.filter {
            it.completed && it.effectiveSeconds >= FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS && it.finishedAt in weekStartMs..weekEndMs
        }
        val prevWeekFocusMins = focusSessions
            .filter {
                it.completed && it.effectiveSeconds >= FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS && it.finishedAt in prevWeekStartMs..prevWeekEndMs
            }
            .sumOf { it.effectiveSeconds } / 60

        val focusTarget = ((prevWeekFocusMins * 1.15).roundToInt() / 15 * 15).coerceIn(60, 360)
        val thisWeekFocusMins = thisWeekFocus.sumOf { it.effectiveSeconds } / 60

        val morningFocusSessions = thisWeekFocus.count { s ->
            s.effectiveSeconds >= FocusGoalFilter.DEEP_FOCUS_MIN_SECONDS &&
                DateTimeUtil.timeFromMillis(s.startedAt).hour < 12
        }
        val morningTarget = 3

        val weekDateIsos = (0..6).map { weekStart.plusDays(it).toIsoString() }.toSet()
        val activeDays = mutableSetOf<String>()
        CompletedTaskLedger.mergeCompletedTasks(tasks, completedRecords)
            .filter { it.completedAt != null && it.completedAt in weekStartMs..weekEndMs }
            .forEach { activeDays.add(DateTimeUtil.fromMillis(it.completedAt!!).toIsoString()) }
        thisWeekFocus.forEach { activeDays.add(DateTimeUtil.fromMillis(it.finishedAt).toIsoString()) }
        HabitStatsEngine.completedLogs(habitLogs, habits)
            .filter { it.dateIso in weekDateIsos }
            .forEach { activeDays.add(it.dateIso) }
        val activeDaysTarget = 5

        val items = listOf(
            WeeklyChallengeItem(
                id = "wk_focus_mins",
                emoji = "🔥",
                title = "本周专注达标",
                subtitle = "根据你上周节奏动态定制：本周累计专注 ${focusTarget} 分钟",
                currentValue = thisWeekFocusMins,
                targetValue = focusTarget,
                unit = "分钟",
                rewardBeans = 20,
                isCompleted = thisWeekFocusMins >= focusTarget,
                isClaimed = "wk_focus_mins" in claimed
            ),
            WeeklyChallengeItem(
                id = "wk_morning_focus",
                emoji = "🌅",
                title = "上午黄金启动",
                subtitle = "中午 12:00 前完成 $morningTarget 次专注（≥5 分钟），抢占先机",
                currentValue = morningFocusSessions,
                targetValue = morningTarget,
                unit = "次",
                rewardBeans = 15,
                isCompleted = morningFocusSessions >= morningTarget,
                isClaimed = "wk_morning_focus" in claimed
            ),
            WeeklyChallengeItem(
                id = "wk_active_days",
                emoji = "🛡️",
                title = "本周自律 5 天",
                subtitle = "本周有 $activeDaysTarget 天完成任一任务、专注或习惯打卡",
                currentValue = activeDays.size,
                targetValue = activeDaysTarget,
                unit = "天",
                rewardBeans = 25,
                isCompleted = activeDays.size >= activeDaysTarget,
                isClaimed = "wk_active_days" in claimed
            )
        )
        return weekIso to items
    }

    private fun parseContractObject(o: JSONObject): DisciplineContract? {
        val id = o.optString("id")
        val title = o.optString("title")
        if (id.isBlank() || title.isBlank()) return null
        return DisciplineContract(
            id = id,
            title = title,
            pledge = o.optString("pledge", ""),
            rewardText = o.optString("rewardText", ""),
            durationDays = o.optInt("durationDays", 7).coerceIn(7, 21),
            startDateIso = o.optString("startDateIso"),
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            completedAt = o.optLong("completedAt", 0L).takeIf { it > 0L },
            completedLitDays = if (o.has("completedLitDays") && !o.isNull("completedLitDays")) {
                o.optInt("completedLitDays", -1).takeIf { it >= 0 }
            } else {
                null
            }
        )
    }

    private fun contractToJsonObject(c: DisciplineContract): JSONObject = JSONObject().apply {
        put("id", c.id)
        put("title", c.title)
        put("pledge", c.pledge)
        put("rewardText", c.rewardText)
        put("durationDays", c.durationDays)
        put("startDateIso", c.startDateIso)
        put("createdAt", c.createdAt)
        c.completedAt?.let { put("completedAt", it) }
        c.completedLitDays?.let { put("completedLitDays", it) }
    }

    fun parseActiveContract(json: String): DisciplineContract? {
        if (json.isBlank()) return null
        return runCatching { parseContractObject(JSONObject(json)) }.getOrNull()
    }

    fun serializeContract(c: DisciplineContract): String = contractToJsonObject(c).toString()

    fun parseCompletedContracts(json: String): List<DisciplineContract> {
        if (json.isBlank() || json == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    parseContractObject(o)?.let { add(it) }
                }
            }.sortedByDescending { it.completedAt ?: it.createdAt }
        }.getOrDefault(emptyList())
    }

    fun serializeCompletedContracts(list: List<DisciplineContract>): String {
        val arr = JSONArray()
        list.take(30).forEach { c -> arr.put(contractToJsonObject(c)) }
        return arr.toString()
    }

    fun evaluateContractProgress(
        contract: DisciplineContract,
        tasks: List<TaskEntity>,
        focusSessions: List<FocusSessionEntity>,
        habitLogs: List<HabitLogEntity>,
        shieldDatesCsv: String,
        today: DateYmd = DateTimeUtil.today(),
        habits: List<HabitEntity>? = null,
        completedRecords: List<CompletedTaskRecordEntity> = emptyList()
    ): DisciplineContractProgress {
        val start = DateYmd.parse(contract.startDateIso) ?: today
        val duration = contract.durationDays.coerceAtLeast(1)
        val endDate = start.plusDays(duration - 1)
        val startEpoch = start.toEpochDay()
        val windowStartMs = start.toStartOfDayMillis()
        val windowEndMs = endDate.toEndOfDayMillis()
        val litDays = BooleanArray(duration)

        fun markDate(d: DateYmd) {
            val idx = (d.toEpochDay() - startEpoch).toInt()
            if (idx in 0 until duration) litDays[idx] = true
        }

        if (shieldDatesCsv.isNotBlank()) {
            shieldDatesCsv.split(",").forEach { raw ->
                DateYmd.parse(raw.trim())?.let { markDate(it) }
            }
        }
        CompletedTaskLedger.mergeCompletedTasks(tasks, completedRecords).forEach { t ->
            val ms = t.completedAt ?: return@forEach
            if (ms in windowStartMs..windowEndMs) {
                markDate(DateTimeUtil.fromMillis(ms))
            }
        }
        focusSessions.forEach { s ->
            if (s.completed && s.effectiveSeconds >= FocusGoalFilter.DEEP_FOCUS_MIN_SECONDS && s.finishedAt in windowStartMs..windowEndMs) {
                markDate(DateTimeUtil.fromMillis(s.finishedAt))
            }
        }
        val startIso = start.toIsoString()
        val endIso = endDate.toIsoString()
        HabitStatsEngine.completedLogs(habitLogs, habits).forEach { log ->
            if (log.dateIso in startIso..endIso) {
                DateYmd.parse(log.dateIso)?.let { markDate(it) }
            }
        }

        val todayEpoch = today.toEpochDay()
        var litCount = 0
        val statuses = List(duration) { offset ->
            val d = start.plusDays(offset)
            val lit = litDays[offset] && (startEpoch + offset <= todayEpoch)
            if (lit) litCount++
            d to lit
        }
        val elapsed = ((todayEpoch - startEpoch).toInt() + 1).coerceIn(1, duration)
        val required = ((duration * 0.80).roundToInt()).coerceAtLeast(1)
        val finished = today > endDate || litCount >= duration || (today == endDate && litCount >= required)
        val success = finished && litCount >= required
        return DisciplineContractProgress(
            contract = contract,
            elapsedDays = elapsed,
            litDaysCount = litCount,
            dayStatuses = statuses,
            isPeriodFinished = finished,
            isSuccess = success,
            requiredLitDays = required
        )
    }

    fun computeMonthlyJournal(
        year: Int,
        month: Int,
        tasks: List<TaskEntity>,
        focusSessions: List<FocusSessionEntity>,
        habitLogs: List<HabitLogEntity>,
        reflectionsJson: String,
        habits: List<HabitEntity>? = null,
        completedRecords: List<CompletedTaskRecordEntity> = emptyList()
    ): MonthlyJournalSummary {
        val firstDay = DateYmd(year, month, 1)
        val daysInMonth = DateTimeUtil.daysInMonth(year, month)
        val lastDay = DateYmd(year, month, daysInMonth)
        val startMs = firstDay.toStartOfDayMillis()
        val endMs = lastDay.toEndOfDayMillis()
        val monthPrefix = String.format("%04d-%02d-", year, month)

        val activeDayFlags = BooleanArray(daysInMonth + 1)
        val tagCounts = HashMap<String, Int>()
        var monthTasksCount = 0
        CompletedTaskLedger.mergeCompletedTasks(tasks, completedRecords).forEach { t ->
            val ms = t.completedAt ?: return@forEach
            if (ms !in startMs..endMs) return@forEach
            monthTasksCount++
            val d = DateTimeUtil.fromMillis(ms)
            if (d.day in 1..daysInMonth) activeDayFlags[d.day] = true
            if (t.tagsCsv.isNotBlank()) {
                t.tagsCsv.split(",").forEach { raw ->
                    val tag = raw.trim()
                    if (tag.isNotEmpty()) tagCounts[tag] = (tagCounts[tag] ?: 0) + 1
                }
            }
        }

        val needSessionTitles = tagCounts.isEmpty()
        val sessionTitleCounts = if (needSessionTitles) HashMap<String, Int>() else null
        val secsByDay = IntArray(daysInMonth + 1)
        var totalFocusSecs = 0
        var earliestMin: Int? = null
        var latestMin: Int? = null
        focusSessions.forEach { s ->
            if (!s.completed || s.effectiveSeconds < FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS || s.finishedAt !in startMs..endMs) return@forEach
            totalFocusSecs += s.effectiveSeconds
            val d = DateTimeUtil.fromMillis(s.finishedAt)
            if (d.day in 1..daysInMonth) {
                activeDayFlags[d.day] = true
                secsByDay[d.day] += s.effectiveSeconds
            }
            val st = DateTimeUtil.timeFromMillis(s.startedAt).totalMinutes()
            val ft = DateTimeUtil.timeFromMillis(s.finishedAt).totalMinutes()
            if (st in 4 * 60..11 * 60 && (earliestMin == null || st < earliestMin!!)) earliestMin = st
            if (ft >= 20 * 60 && (latestMin == null || ft > latestMin!!)) latestMin = ft
            if (sessionTitleCounts != null) {
                val snap = s.taskTitleSnapshot
                if (!snap.isNullOrBlank()) {
                    sessionTitleCounts[snap] = (sessionTitleCounts[snap] ?: 0) + 1
                }
            }
        }
        val totalFocusMins = totalFocusSecs / 60

        var monthHabitsCount = 0
        HabitStatsEngine.completedLogs(habitLogs, habits).forEach { log ->
            if (!log.dateIso.startsWith(monthPrefix)) return@forEach
            monthHabitsCount++
            val dayNum = DateYmd.parse(log.dateIso)?.day ?: 0
            if (dayNum in 1..daysInMonth) activeDayFlags[dayNum] = true
        }

        var activeDaysCount = 0
        var bestDayNum = 0
        var bestDaySecs = 0
        for (day in 1..daysInMonth) {
            if (activeDayFlags[day]) activeDaysCount++
            if (secsByDay[day] > bestDaySecs) {
                bestDaySecs = secsByDay[day]
                bestDayNum = day
            }
        }

        val equivalent = when {
            totalFocusMins >= 3600 -> "相当于完整深修完 ${totalFocusMins / 900} 门精品课程"
            totalFocusMins >= 1200 -> "相当于静心精读完 ${totalFocusMins / 300} 本 300 页好书"
            totalFocusMins >= 300 -> "相当于把 ${totalFocusMins / 120} 场电影的时间全部投资给了自己"
            totalFocusMins > 0 -> "已经攒下 ${totalFocusMins} 分钟纯粹心流，每一分钟都算数"
            else -> "本月故事刚刚翻开，从今天第一个 5 分钟专注写下第一笔吧"
        }

        val topTheme = tagCounts.maxByOrNull { it.value }?.let { "#${it.key}" }
            ?: sessionTitleCounts?.maxByOrNull { it.value }?.key
            ?: "稳步日常"

        fun fmtMin(m: Int?): String? = m?.let { String.format("%02d:%02d", it / 60, it % 60) }

        val reflectionHighlight = runCatching {
            val obj = JSONObject(reflectionsJson.ifBlank { "{}" })
            val keys = buildList {
                val it = obj.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    if (k.startsWith(monthPrefix)) add(k)
                }
            }.sortedDescending()
            keys.firstNotNullOfOrNull { k ->
                obj.optJSONObject(k)?.optString("note", "")?.trim()?.takeIf { it.isNotEmpty() }
            }
        }.getOrNull()

        return MonthlyJournalSummary(
            year = year,
            month = month,
            totalFocusMinutes = totalFocusMins,
            totalCompletedTasks = monthTasksCount,
            totalHabitCheckIns = monthHabitsCount,
            activeDaysCount = activeDaysCount,
            totalDaysInMonth = daysInMonth,
            equivalentMilestoneText = equivalent,
            topTagOrTheme = topTheme,
            earliestStartHm = fmtMin(earliestMin),
            latestFinishHm = fmtMin(latestMin),
            bestDayIso = if (bestDayNum > 0) DateYmd(year, month, bestDayNum).toIsoString() else null,
            bestDayFocusMins = bestDaySecs / 60,
            reflectionHighlight = reflectionHighlight
        )
    }

    fun parseTimeCapsules(json: String): List<TimeCapsuleLetter> {
        if (json.isBlank() || json == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    val body = o.optString("body")
                    if (id.isBlank() || body.isBlank()) continue
                    add(
                        TimeCapsuleLetter(
                            id = id,
                            title = o.optString("title", "给未来自己的一封信"),
                            body = body,
                            createdDateIso = o.optString("createdDateIso"),
                            unlockDateIso = o.optString("unlockDateIso"),
                            createdFocusMinutesSnapshot = o.optInt("createdFocusMinutesSnapshot", 0),
                            createdTasksDoneSnapshot = o.optInt("createdTasksDoneSnapshot", 0),
                            createdStreakSnapshot = o.optInt("createdStreakSnapshot", 0),
                            openedAt = o.optLong("openedAt", 0L).takeIf { it > 0L }
                        )
                    )
                }
            }.sortedBy { it.unlockDateIso }
        }.getOrDefault(emptyList())
    }

    const val MAX_TIME_CAPSULES = 40

    fun serializeTimeCapsules(list: List<TimeCapsuleLetter>): String {
        val deduped = LinkedHashMap<String, TimeCapsuleLetter>(list.size)
        list.forEach { c ->
            if (c.id.isNotBlank() && c.body.isNotBlank()) {
                deduped[c.id] = c
            }
        }
        val all = deduped.values.toList()
        val retained = if (all.size <= MAX_TIME_CAPSULES) {
            all.sortedBy { it.unlockDateIso }
        } else {
            val (unopened, opened) = all.partition { it.openedAt == null }
            val keptUnopened = unopened.sortedBy { it.unlockDateIso }.takeLast(MAX_TIME_CAPSULES)
            val remainingSlots = (MAX_TIME_CAPSULES - keptUnopened.size).coerceAtLeast(0)
            val keptOpened = if (remainingSlots > 0) {
                opened.sortedWith(
                    compareByDescending<TimeCapsuleLetter> { it.openedAt ?: 0L }
                        .thenByDescending { it.unlockDateIso }
                ).take(remainingSlots)
            } else {
                emptyList()
            }
            (keptUnopened + keptOpened).sortedBy { it.unlockDateIso }
        }
        val arr = JSONArray()
        retained.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("title", c.title)
                    put("body", c.body)
                    put("createdDateIso", c.createdDateIso)
                    put("unlockDateIso", c.unlockDateIso)
                    put("createdFocusMinutesSnapshot", c.createdFocusMinutesSnapshot)
                    put("createdTasksDoneSnapshot", c.createdTasksDoneSnapshot)
                    put("createdStreakSnapshot", c.createdStreakSnapshot)
                    c.openedAt?.let { put("openedAt", it) }
                }
            )
        }
        return arr.toString()
    }
}
