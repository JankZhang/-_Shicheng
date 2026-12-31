package com.example.ui.stats

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.AchievementCelebrationEvent
import com.example.core.AchievementEngine
import com.example.core.BlessingKind
import com.example.core.CelebrationTier
import com.example.core.DateTimeUtil
import com.example.core.DateYmd
import com.example.core.FocusGoalFilter
import com.example.core.MotivationAdvancedEngine
import com.example.core.MotivationEngine
import com.example.core.PeriodAchievementReport
import com.example.core.RewardShopItem
import com.example.core.StatsAndAchievementEngine
import com.example.core.StatsDateRange
import com.example.core.StatsPeriodGranularity
import com.example.core.StatsPeriodSnapshot
import com.example.data.local.FocusSessionEntity
import com.example.data.local.NotificationCategory
import com.example.system.ShareCardRenderer
import com.example.ui.ShichengViewModel
import com.example.ui.components.*
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandIndigo
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.LocalShichengAtmosphere
import com.example.ui.theme.MonoNumeralStyle
import com.example.ui.theme.TonalPillChip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class StatsSectionId {
    PERIOD_SUMMARY,
    PERIOD_ACHIEVEMENTS,
    WEEKLY_TREND,
    MONTHLY_HEATMAP,
    ANNUAL_REPORT,
    WEEKLY_REVIEW,
    CHALLENGES_AND_CONTRACTS,
    MONTHLY_JOURNAL_AND_CAPSULES,
    REFLECTION_JOURNAL_WALL,
    GROWTH_RANK,
    LIGHT_SCROLL,
    FOCUS_TIMELINE,
    ACHIEVEMENTS
}

private enum class StatsSubTab(val label: String) {
    OVERVIEW("数据概览"),
    REVIEW("复盘画卷"),
    ACHIEVEMENTS("成就挑战")
}

private fun visibleSectionsFor(
    granularity: StatsPeriodGranularity,
    subTab: StatsSubTab
): List<StatsSectionId> = when (subTab) {
    StatsSubTab.OVERVIEW -> when (granularity) {
        StatsPeriodGranularity.DAY -> listOf(
            StatsSectionId.PERIOD_SUMMARY,
            StatsSectionId.FOCUS_TIMELINE
        )
        StatsPeriodGranularity.WEEK -> listOf(
            StatsSectionId.PERIOD_SUMMARY,
            StatsSectionId.WEEKLY_TREND,
            StatsSectionId.FOCUS_TIMELINE
        )
        StatsPeriodGranularity.MONTH -> listOf(
            StatsSectionId.PERIOD_SUMMARY,
            StatsSectionId.MONTHLY_HEATMAP,
            StatsSectionId.FOCUS_TIMELINE
        )
        StatsPeriodGranularity.YEAR -> listOf(
            StatsSectionId.PERIOD_SUMMARY,
            StatsSectionId.ANNUAL_REPORT,
            StatsSectionId.FOCUS_TIMELINE
        )
    }
    StatsSubTab.REVIEW -> when (granularity) {
        StatsPeriodGranularity.DAY -> listOf(
            StatsSectionId.LIGHT_SCROLL
        )
        StatsPeriodGranularity.WEEK -> listOf(
            StatsSectionId.WEEKLY_REVIEW,
            StatsSectionId.LIGHT_SCROLL
        )
        StatsPeriodGranularity.MONTH -> listOf(
            StatsSectionId.MONTHLY_JOURNAL_AND_CAPSULES,
            StatsSectionId.REFLECTION_JOURNAL_WALL,
            StatsSectionId.LIGHT_SCROLL
        )
        StatsPeriodGranularity.YEAR -> listOf(
            StatsSectionId.REFLECTION_JOURNAL_WALL
        )
    }
    StatsSubTab.ACHIEVEMENTS -> when (granularity) {
        StatsPeriodGranularity.DAY -> listOf(
            StatsSectionId.PERIOD_ACHIEVEMENTS,
            StatsSectionId.ACHIEVEMENTS
        )
        StatsPeriodGranularity.WEEK -> listOf(
            StatsSectionId.PERIOD_ACHIEVEMENTS,
            StatsSectionId.CHALLENGES_AND_CONTRACTS,
            StatsSectionId.ACHIEVEMENTS
        )
        StatsPeriodGranularity.MONTH -> listOf(
            StatsSectionId.PERIOD_ACHIEVEMENTS,
            StatsSectionId.ACHIEVEMENTS
        )
        StatsPeriodGranularity.YEAR -> listOf(
            StatsSectionId.PERIOD_ACHIEVEMENTS,
            StatsSectionId.GROWTH_RANK,
            StatsSectionId.ACHIEVEMENTS
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    vm: ShichengViewModel,
    onBack: () -> Unit,
    initialExpandWeeklyReview: Boolean = false,
    onWeeklyReviewExpanded: () -> Unit = {},
    initialExpandTimeCapsules: Boolean = false,
    onTimeCapsulesExpanded: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val allSubtasks by vm.subtasks.collectAsStateWithLifecycle()
    val completedTaskRecords by vm.completedTaskRecords.collectAsStateWithLifecycle()
    val focusSessions by vm.focusSessions.collectAsStateWithLifecycle()
    val habits by vm.habits.collectAsStateWithLifecycle()
    val habitLogs by vm.habitLogs.collectAsStateWithLifecycle()
    val habitFreezes by vm.habitFreezes.collectAsStateWithLifecycle()
    val countdowns by vm.countdowns.collectAsStateWithLifecycle()
    val locks by vm.achievementLocks.collectAsStateWithLifecycle()
    val prefs by vm.appPrefs.collectAsStateWithLifecycle()
    val abortSummary = remember(prefs.focusAbortReasonsJson) {
        MotivationEngine.analyzeAbortReasons(prefs.focusAbortReasonsJson)
    }

    val today by vm.currentDate.collectAsStateWithLifecycle()
    val currentYear = today.year
    var selectedYear by rememberSaveable { mutableIntStateOf(currentYear) }
    var granularityName by rememberSaveable {
        mutableStateOf(
            when {
                initialExpandTimeCapsules -> StatsPeriodGranularity.MONTH.name
                initialExpandWeeklyReview -> StatsPeriodGranularity.WEEK.name
                else -> prefs.statsGranularity
            }
        )
    }
    var periodOffset by rememberSaveable { mutableIntStateOf(0) }
    val granularity = remember(granularityName) {
        StatsPeriodGranularity.entries.firstOrNull { it.name == granularityName }
            ?: StatsPeriodGranularity.WEEK
    }
    var inspectedFocusDateIso by rememberSaveable { mutableStateOf<String?>(null) }
    val inspectedFocusDate = remember(inspectedFocusDateIso) {
        inspectedFocusDateIso?.let { DateYmd.parse(it) }
    }
    BackHandler(enabled = inspectedFocusDateIso != null) {
        inspectedFocusDateIso = null
    }
    var editingFocusSession by remember { mutableStateOf<FocusSessionEntity?>(null) }
    var editingAchievementTarget by remember { mutableStateOf<EditableAchievementTarget?>(null) }
    var showRewardShop by remember { mutableStateOf(false) }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    var subTabName by rememberSaveable {
        mutableStateOf(
            if (initialExpandWeeklyReview || initialExpandTimeCapsules) StatsSubTab.REVIEW.name
            else prefs.statsSubTab
        )
    }
    val activeSubTab = remember(subTabName) {
        runCatching { StatsSubTab.valueOf(subTabName) }.getOrDefault(StatsSubTab.OVERVIEW)
    }
    fun updateGranularity(next: StatsPeriodGranularity) {
        granularityName = next.name
        periodOffset = 0
        scope.launch { vm.prefs.setStatsGranularity(next.name) }
    }
    fun updateSubTab(next: StatsSubTab) {
        subTabName = next.name
        scope.launch { vm.prefs.setStatsSubTab(next.name) }
    }
    val visibleSections = remember(granularity, activeSubTab) {
        visibleSectionsFor(granularity, activeSubTab)
    }
    val expandedSections = remember {
        mutableStateMapOf<StatsSectionId, Boolean>().apply {
            this[StatsSectionId.PERIOD_SUMMARY] = true
        }
    }
    LaunchedEffect(initialExpandWeeklyReview) {
        if (initialExpandWeeklyReview) {
            granularityName = StatsPeriodGranularity.WEEK.name
            periodOffset = 0
            subTabName = StatsSubTab.REVIEW.name
            expandedSections[StatsSectionId.WEEKLY_REVIEW] = true
            onWeeklyReviewExpanded()
        }
    }
    LaunchedEffect(initialExpandTimeCapsules) {
        if (initialExpandTimeCapsules) {
            granularityName = StatsPeriodGranularity.MONTH.name
            periodOffset = 0
            subTabName = StatsSubTab.REVIEW.name
            expandedSections[StatsSectionId.MONTHLY_JOURNAL_AND_CAPSULES] = true
            onTimeCapsulesExpanded()
        }
    }
    val allSectionsExpanded by remember(visibleSections, activeSubTab, granularity) {
        derivedStateOf {
            visibleSections.all { id ->
                if (activeSubTab == StatsSubTab.REVIEW &&
                    granularity == StatsPeriodGranularity.DAY &&
                    id == StatsSectionId.LIGHT_SCROLL
                ) {
                    expandedSections[id] != false
                } else {
                    expandedSections[id] == true
                }
            }
        }
    }

    val rewardWallet by vm.rewardWallet.collectAsStateWithLifecycle()
    val disciplineStreak by vm.disciplineStreak.collectAsStateWithLifecycle()
    val equippedSeal = remember(prefs.equippedSealId) {
        com.example.core.DisciplinePlusEngine.findSealById(prefs.equippedSealId)
    }
    var reflectionWallQuery by rememberSaveable { mutableStateOf("") }
    val rewardShopItems = remember(prefs.rewardShopItemsJson) {
        MotivationAdvancedEngine.parseRewardShopItems(prefs.rewardShopItemsJson)
    }
    val activeContract = remember(prefs.activeDisciplineContractJson) {
        com.example.core.MomentumProEngine.parseActiveContract(prefs.activeDisciplineContractJson)
    }
    val completedContracts = remember(prefs.completedContractsJson) {
        com.example.core.MomentumProEngine.parseCompletedContracts(prefs.completedContractsJson)
    }
    val taskEstimatedPomos = remember(prefs.taskEstimatedPomodorosJson) {
        MotivationAdvancedEngine.parseTaskEstimatedPomodoros(prefs.taskEstimatedPomodorosJson)
    }
    var journalYear by rememberSaveable { mutableIntStateOf(today.year) }
    var journalMonth by rememberSaveable { mutableIntStateOf(today.month) }
    val timeCapsules = remember(prefs.timeCapsulesJson) {
        com.example.core.MomentumProEngine.parseTimeCapsules(prefs.timeCapsulesJson)
    }
    val totalFocusMinutesAllTime = remember(focusSessions) {
        focusSessions
            .filter { it.completed && it.effectiveSeconds >= FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS }
            .sumOf { it.effectiveSeconds } / 60
    }
    val tasksById = remember(tasks) { tasks.associateBy { it.id } }
    val subtasksById = remember(allSubtasks) { allSubtasks.associateBy { it.id } }
    val completedRecordsById = remember(completedTaskRecords) { completedTaskRecords.associateBy { it.taskId } }

    val activeRange = remember(granularity, periodOffset, prefs.weekStartDay, today) {
        StatsAndAchievementEngine.resolveDateRange(
            granularity = granularity,
            offset = periodOffset,
            weekStartDay = prefs.weekStartDay,
            today = today
        )
    }

    LaunchedEffect(granularity, activeRange.startDate) {
        when (granularity) {
            StatsPeriodGranularity.MONTH -> {
                journalYear = activeRange.startDate.year
                journalMonth = activeRange.startDate.month
            }
            StatsPeriodGranularity.YEAR -> {
                selectedYear = activeRange.startDate.year
            }
            else -> Unit
        }
    }

    // Decoupled stats keys: range-independent aggregates stay cached across day/week/month/year navigation
    val baseStatsKey = remember(
        tasks, allSubtasks, completedTaskRecords, focusSessions, habits, habitLogs, habitFreezes, locks,
        prefs.weekStartDay, prefs.focusDailyGoalMinutes, prefs.focusGoalExcludedTaskIds, prefs.focusGoalExcludedKeywords,
        prefs.eveningReflectionsJson, prefs.unplannedWinsJson, prefs.streakShieldDatesCsv,
        prefs.archivedEveningReflectionCount, prefs.archivedUnplannedWinsCount, today
    ) {
        listOf(
            tasks, allSubtasks, completedTaskRecords, focusSessions, habits, habitLogs, habitFreezes, locks,
            prefs.weekStartDay, prefs.focusDailyGoalMinutes, prefs.focusGoalExcludedTaskIds, prefs.focusGoalExcludedKeywords,
            prefs.eveningReflectionsJson, prefs.unplannedWinsJson, prefs.streakShieldDatesCsv,
            prefs.archivedEveningReflectionCount, prefs.archivedUnplannedWinsCount, today
        )
    }
    val periodStatsKey = remember(activeRange, baseStatsKey) { activeRange to baseStatsKey }

    val needPeriodSnapshot = StatsSectionId.PERIOD_SUMMARY in visibleSections
    val periodSnapshot by produceState<StatsPeriodSnapshot?>(
        initialValue = null,
        key1 = needPeriodSnapshot,
        key2 = periodStatsKey
    ) {
        if (!needPeriodSnapshot) return@produceState
        value = withContext(Dispatchers.Default) {
            StatsAndAchievementEngine.computePeriodSnapshot(
                range = activeRange,
                tasks = tasks,
                focusSessions = focusSessions,
                habitLogs = habitLogs,
                excludedGoalTaskIds = prefs.focusGoalExcludedTaskIds,
                excludedGoalKeywords = prefs.focusGoalExcludedKeywords,
                habits = habits,
                completedRecords = completedTaskRecords,
                subtasksById = subtasksById
            )
        }
    }

    val sharedActivityIndex by produceState<AchievementEngine.DailyActivityIndex?>(
        initialValue = null,
        key1 = baseStatsKey
    ) {
        value = withContext(Dispatchers.Default) {
            AchievementEngine.buildActivityIndex(
                tasks = tasks,
                focusSessions = focusSessions,
                habits = habits,
                habitLogs = habitLogs,
                habitFreezes = habitFreezes,
                excludedGoalTaskIds = prefs.focusGoalExcludedTaskIds,
                excludedGoalKeywords = prefs.focusGoalExcludedKeywords,
                completedRecords = completedTaskRecords,
                subtasksById = subtasksById
            )
        }
    }

    val needPeriodAchievementReport = StatsSectionId.PERIOD_SUMMARY in visibleSections ||
        StatsSectionId.PERIOD_ACHIEVEMENTS in visibleSections
    val periodAchievementReport by produceState<PeriodAchievementReport?>(
        initialValue = null,
        key1 = needPeriodAchievementReport,
        key2 = activeRange,
        key3 = sharedActivityIndex to prefs.focusDailyGoalMinutes
    ) {
        val idx = sharedActivityIndex
        if (!needPeriodAchievementReport || idx == null) return@produceState
        value = withContext(Dispatchers.Default) {
            AchievementEngine.computePeriodAchievementReport(
                range = activeRange,
                tasks = tasks,
                focusSessions = focusSessions,
                habits = habits,
                habitLogs = habitLogs,
                weekStartDay = prefs.weekStartDay,
                dailyFocusGoalMinutes = prefs.focusDailyGoalMinutes,
                excludedGoalTaskIds = prefs.focusGoalExcludedTaskIds,
                excludedGoalKeywords = prefs.focusGoalExcludedKeywords,
                completedRecords = completedTaskRecords,
                subtasksById = subtasksById,
                habitFreezes = habitFreezes,
                prebuiltIndex = idx
            )
        }
    }

    val overall by produceState<com.example.core.OverallStatsSnapshot?>(
        initialValue = null,
        key1 = baseStatsKey,
        key2 = sharedActivityIndex
    ) {
        val idx = sharedActivityIndex ?: return@produceState
        value = withContext(Dispatchers.Default) {
            StatsAndAchievementEngine.computeOverall(
                tasks = tasks,
                focusSessions = focusSessions,
                habits = habits,
                habitLogs = habitLogs,
                habitFreezes = habitFreezes,
                locks = locks,
                weekStartDay = prefs.weekStartDay,
                today = today,
                excludedGoalTaskIds = prefs.focusGoalExcludedTaskIds,
                excludedGoalKeywords = prefs.focusGoalExcludedKeywords,
                dailyFocusGoalMinutes = prefs.focusDailyGoalMinutes,
                completedRecords = completedTaskRecords,
                subtasksById = subtasksById,
                prebuiltIndex = idx
            )
        }
    }
    val totalTasksDoneAllTime = overall?.completedTasks ?: 0

    val growthProfile by produceState<com.example.core.GrowthRankProfile?>(initialValue = null, key1 = baseStatsKey) {
        value = withContext(Dispatchers.Default) {
            com.example.core.RetentionAndRitualEngine.computeGrowthRankProfile(
                tasks = tasks,
                focusSessions = focusSessions,
                habitLogs = habitLogs,
                reflectionsJson = prefs.eveningReflectionsJson,
                unplannedWinsJson = prefs.unplannedWinsJson,
                shieldDatesCsv = prefs.streakShieldDatesCsv,
                habits = habits,
                completedRecords = completedTaskRecords,
                archivedReflectionCount = prefs.archivedEveningReflectionCount,
                archivedUnplannedWinsCount = prefs.archivedUnplannedWinsCount
            )
        }
    }

    // Lazy, sub-tab-gated background computations (skip work when corresponding section is not visible)
    val needWeeklyReview = StatsSectionId.WEEKLY_REVIEW in visibleSections
    val weeklyReviewBundle by produceState<Pair<com.example.core.GoldenHoursProfile, com.example.core.WeeklyReviewLetter>?>(
        initialValue = null,
        key1 = needWeeklyReview,
        key2 = baseStatsKey,
        key3 = prefs.focusAbortReasonsJson
    ) {
        if (!needWeeklyReview) return@produceState
        value = withContext(Dispatchers.Default) {
            val golden = MotivationAdvancedEngine.computeGoldenHoursProfile(focusSessions)
            val letter = MotivationAdvancedEngine.computeWeeklyReviewLetter(
                tasks = tasks,
                focusSessions = focusSessions,
                habitLogs = habitLogs,
                shieldDatesCsv = prefs.streakShieldDatesCsv,
                abortReasonsJson = prefs.focusAbortReasonsJson,
                weekStartDay = prefs.weekStartDay,
                today = today,
                habits = habits,
                completedRecords = completedTaskRecords
            )
            golden to letter
        }
    }

    val needMonthlyJournal = StatsSectionId.MONTHLY_JOURNAL_AND_CAPSULES in visibleSections
    val monthlyJournal by produceState<com.example.core.MonthlyJournalSummary?>(
        initialValue = null,
        key1 = needMonthlyJournal,
        key2 = journalYear to journalMonth,
        key3 = baseStatsKey
    ) {
        if (!needMonthlyJournal) return@produceState
        value = withContext(Dispatchers.Default) {
            com.example.core.MomentumProEngine.computeMonthlyJournal(
                year = journalYear,
                month = journalMonth,
                tasks = tasks,
                focusSessions = focusSessions,
                habitLogs = habitLogs,
                reflectionsJson = prefs.eveningReflectionsJson,
                habits = habits,
                completedRecords = completedTaskRecords
            )
        }
    }

    val needChallenges = StatsSectionId.CHALLENGES_AND_CONTRACTS in visibleSections
    val challengesBundle by produceState<Triple<Pair<String, List<com.example.core.WeeklyChallengeItem>>, com.example.core.DisciplineContractProgress?, com.example.core.TimeCalibrationStats>?>(
        initialValue = null,
        key1 = needChallenges,
        key2 = Triple(activeContract, prefs.weeklyChallengeWeekIso, prefs.weeklyChallengeClaimedIdsCsv),
        key3 = baseStatsKey to taskEstimatedPomos
    ) {
        if (!needChallenges) return@produceState
        value = withContext(Dispatchers.Default) {
            val challengesPair = com.example.core.MomentumProEngine.computeWeeklyChallenges(
                tasks = tasks,
                focusSessions = focusSessions,
                habitLogs = habitLogs,
                weekStartDay = prefs.weekStartDay,
                storedWeekIso = prefs.weeklyChallengeWeekIso,
                claimedIdsCsv = prefs.weeklyChallengeClaimedIdsCsv,
                today = today,
                habits = habits,
                completedRecords = completedTaskRecords
            )
            val contractProg = activeContract?.let {
                com.example.core.MomentumProEngine.evaluateContractProgress(
                    contract = it,
                    tasks = tasks,
                    focusSessions = focusSessions,
                    habitLogs = habitLogs,
                    shieldDatesCsv = prefs.streakShieldDatesCsv,
                    today = today,
                    habits = habits,
                    completedRecords = completedTaskRecords
                )
            }
            val calibration = com.example.core.MomentumProEngine.computeTimeCalibrationStats(
                tasks = tasks,
                focusSessions = focusSessions,
                estimatedPomos = taskEstimatedPomos,
                completedRecords = completedTaskRecords,
                subtasksById = subtasksById
            )
            Triple(challengesPair, contractProg, calibration)
        }
    }

    val needAnnualReport = StatsSectionId.ANNUAL_REPORT in visibleSections
    val annual by produceState<com.example.core.AnnualReportStats?>(
        initialValue = null,
        key1 = needAnnualReport,
        key2 = selectedYear,
        key3 = Triple(tasks, completedTaskRecords, focusSessions)
    ) {
        if (!needAnnualReport) return@produceState
        value = withContext(Dispatchers.Default) {
            StatsAndAchievementEngine.computeAnnualReport(selectedYear, tasks, focusSessions, completedTaskRecords)
        }
    }

    val badgesByKey = remember(overall) { overall?.badges?.associateBy { it.key }.orEmpty() }

    fun openBadgeRewardSheet(key: String) {
        val badge = badgesByKey[key] ?: return
        editingAchievementTarget = EditableAchievementTarget(
            key = badge.key,
            title = badge.title,
            subtitle = badge.subtitle,
            categoryLabel = badge.category.label,
            isUnlocked = badge.isUnlocked,
            unlockedAt = badge.unlockedAt,
            progressLabel = if (badge.isUnlocked) "已完成" else "${badge.currentProgress}/${badge.targetProgress}${badge.unitLabel}",
            progressFraction = badge.progressFraction,
            blessingMessage = badge.blessingMessage
        )
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text("统计与成就", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") } },
                actions = {
                    IconButton(
                        onClick = {
                            val expandAll = !allSectionsExpanded
                            visibleSections.forEach { id ->
                                expandedSections[id] = expandAll
                            }
                        },
                        modifier = Modifier.testTag("stats_expand_all_toggle")
                    ) {
                        Icon(
                            imageVector = if (allSectionsExpanded) Icons.Default.UnfoldLess else Icons.Default.UnfoldMore,
                            contentDescription = if (allSectionsExpanded) "全部收起" else "全部展开"
                        )
                    }
                    IconButton(
                        enabled = overall != null,
                        onClick = {
                            val ov = overall ?: return@IconButton
                            ShareCardRenderer.shareAchievementsCard(
                                context = context,
                                completionRatePercent = ov.completionRatePercent,
                                completedTasks = ov.completedTasks,
                                weekCompleted = ov.weekCompletedTasks,
                                weekPomodoros = ov.focusWeekPomodoros,
                                badges = ov.badges,
                                onFailure = { vm.showMessage("分享失败：${it.message}") }
                            )
                        },
                        modifier = Modifier.testTag("stats_share_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "分享成就卡片")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Editorial Hero Overview Banner
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = LocalShichengAtmosphere.current.cardSurface
            ) {
                Box(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_morning),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize().alpha(if (isDark) 0.22f else 0.85f)
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    0.0f to MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.92f else 0.96f),
                                    0.65f to MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.78f else 0.80f),
                                    1.0f to MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.50f else 0.22f)
                                )
                            )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("成长全景", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = BrandIndigo.copy(alpha = if (isDark) 0.24f else 0.14f)
                                ) {
                                    Text(
                                        text = growthProfile?.let { "${it.currentTier.emoji} Lv.${it.currentTier.level} ${it.currentTier.title}" } ?: "计算中…",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = BrandIndigo,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text("累计完成 ${overall?.completedTasks ?: totalTasksDoneAllTime} 项任务", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(
                                overall?.let { ov ->
                                    "本周已完成 ${ov.weekCompletedTasks} 项 · 已解锁 ${ov.badges.count { it.isUnlocked }} 枚成就"
                                } ?: "正在整理统计数据…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = BrandAmber.copy(alpha = if (isDark) 0.22f else 0.16f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .testTag("stats_open_reward_shop_pill")
                                    .clickable { showRewardShop = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text("🪙", style = MaterialTheme.typography.labelMedium)
                                    Text(
                                        text = "拾光豆 ${rewardWallet.availablePoints} · 犒劳小店",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isDark) BrandAmber else Color(0xFFB45309)
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = "打开犒劳小店",
                                        tint = if (isDark) BrandAmber else Color(0xFFB45309),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        val rate = (overall?.completionRatePercent ?: 0) / 100f
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)) {
                            AnimatedProgressRing(
                                progress = rate,
                                strokeWidth = 6.5.dp,
                                startColor = MaterialTheme.colorScheme.primary,
                                endColor = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(72.dp).padding(5.dp)
                            ) {
                                Text(
                                    overall?.completionRatePercent?.let { "$it%" } ?: "—",
                                    style = MonoNumeralStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }
                }
            }

            // Date Range Selector (日 / 周 / 月 / 年) + Period Navigation
            StatsDateRangeSelectorCard(
                granularity = granularity,
                activeRange = activeRange,
                onSelectGranularity = { next ->
                    if (next != granularity) {
                        updateGranularity(next)
                    }
                },
                onPrevPeriod = { periodOffset-- },
                onNextPeriod = { if (periodOffset < 0) periodOffset++ },
                onJumpCurrent = { periodOffset = 0 }
            )

            // Sub-Tab Switcher (数据概览 / 复盘画卷 / 成就挑战) to prevent long vertical stacking
            com.example.ui.theme.TonalSegmentedTabs(
                items = StatsSubTab.entries,
                selectedItem = activeSubTab,
                labelOf = { it.label },
                onSelect = { updateSubTab(it) },
                testTagPrefix = "stats_subtab"
            )

            val snapFocusMins = periodSnapshot?.focusTotalMinutes ?: 0
            val periodFocusBadge = if (snapFocusMins >= 60) {
                val h = snapFocusMins / 60
                val m = snapFocusMins % 60
                if (m == 0) "${h}小时" else "${h}h${m}m"
            } else {
                "${snapFocusMins}分"
            }

            when (activeSubTab) {
                StatsSubTab.OVERVIEW -> {
                    CollapsibleStatsCard(
                        id = StatsSectionId.PERIOD_SUMMARY,
                        title = "${activeRange.label}区间统计",
                        icon = Icons.Default.DateRange,
                        accent = BrandIndigo,
                        summaryBadge = periodSnapshot?.let { "完成 ${it.completedTasks} · $periodFocusBadge" } ?: "统计中…",
                        isExpanded = expandedSections[StatsSectionId.PERIOD_SUMMARY] == true,
                        onToggle = {
                            expandedSections[StatsSectionId.PERIOD_SUMMARY] =
                                !(expandedSections[StatsSectionId.PERIOD_SUMMARY] == true)
                        }
                    ) {
                        val snap = periodSnapshot
                        val rep = periodAchievementReport
                        if (snap != null && rep != null) {
                            PeriodStatsSummaryBody(
                                snapshot = snap,
                                achievementReport = rep,
                                dailyGoalMinutes = prefs.focusDailyGoalMinutes,
                                onInspectDay = { d -> inspectedFocusDateIso = d.toIsoString() }
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
                        }
                    }

                    when (granularity) {
                        StatsPeriodGranularity.DAY -> {
                            if (abortSummary.totalAborts > 0) {
                                FocusAbortInsightCard(
                                    summary = abortSummary,
                                    onResetStats = {
                                        scope.launch {
                                            vm.prefs.clearFocusAbortReasons()
                                            vm.showMessage("已清零专注中断复盘统计")
                                        }
                                    }
                                )
                            }
                        }

                        StatsPeriodGranularity.WEEK -> {
                            CollapsibleStatsCard(
                                id = StatsSectionId.WEEKLY_TREND,
                                title = "周度专注趋势",
                                icon = Icons.Default.ShowChart,
                                accent = BrandTeal,
                                summaryBadge = "${activeRange.label} $periodFocusBadge",
                                isExpanded = expandedSections[StatsSectionId.WEEKLY_TREND] == true,
                                onToggle = {
                                    expandedSections[StatsSectionId.WEEKLY_TREND] =
                                        !(expandedSections[StatsSectionId.WEEKLY_TREND] == true)
                                }
                            ) {
                                WeeklyFocusTrendCard(
                                    focusSessions = focusSessions,
                                    weekStartDay = prefs.weekStartDay,
                                    dailyGoalMinutes = prefs.focusDailyGoalMinutes,
                                    syncAnchorDate = activeRange.startDate,
                                    embeddedInAccordion = true,
                                    excludedTaskIds = prefs.focusGoalExcludedTaskIds,
                                    excludedKeywords = prefs.focusGoalExcludedKeywords,
                                    tasksById = tasksById,
                                    subtasksById = subtasksById,
                                    completedRecordsById = completedRecordsById
                                )
                            }
                        }

                        StatsPeriodGranularity.MONTH -> {
                            val heatmapBadgeGreen = if (LocalShichengAtmosphere.current.isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)
                            CollapsibleStatsCard(
                                id = StatsSectionId.MONTHLY_HEATMAP,
                                title = "月度专注热力表",
                                icon = Icons.Default.GridView,
                                accent = heatmapBadgeGreen,
                                summaryBadge = "${activeRange.startDate.month}月复盘",
                                isExpanded = expandedSections[StatsSectionId.MONTHLY_HEATMAP] == true,
                                onToggle = {
                                    expandedSections[StatsSectionId.MONTHLY_HEATMAP] =
                                        !(expandedSections[StatsSectionId.MONTHLY_HEATMAP] == true)
                                }
                            ) {
                                MonthlyFocusHeatmapCard(
                                    focusSessions = focusSessions,
                                    weekStartDay = prefs.weekStartDay,
                                    dailyGoalMinutes = prefs.focusDailyGoalMinutes,
                                    selectedInspectDate = inspectedFocusDate,
                                    onSelectDate = { d -> inspectedFocusDateIso = d.toIsoString() },
                                    syncAnchorDate = activeRange.startDate,
                                    today = today,
                                    embeddedInAccordion = true,
                                    excludedTaskIds = prefs.focusGoalExcludedTaskIds,
                                    excludedKeywords = prefs.focusGoalExcludedKeywords,
                                    tasksById = tasksById,
                                    subtasksById = subtasksById,
                                    completedRecordsById = completedRecordsById
                                )
                            }
                        }

                        StatsPeriodGranularity.YEAR -> {
                            CollapsibleStatsCard(
                                id = StatsSectionId.ANNUAL_REPORT,
                                title = "年度报告",
                                icon = Icons.Default.AutoGraph,
                                accent = MaterialTheme.colorScheme.primary,
                                summaryBadge = "${selectedYear}年",
                                isExpanded = expandedSections[StatsSectionId.ANNUAL_REPORT] == true,
                                onToggle = {
                                    expandedSections[StatsSectionId.ANNUAL_REPORT] =
                                        !(expandedSections[StatsSectionId.ANNUAL_REPORT] == true)
                                }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = annual?.let { "${selectedYear}年累计专注 ${it.focusMinutes} 分钟" } ?: "${selectedYear}年统计加载中…",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            enabled = selectedYear > 2000,
                                            onClick = { selectedYear-- }
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "上一年")
                                        }
                                        Text("${selectedYear}年", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        IconButton(
                                            enabled = selectedYear < currentYear,
                                            onClick = { selectedYear++ }
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "下一年")
                                        }
                                    }
                                }
                                val yrReport = annual
                                if (yrReport != null) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                            MetricTile("年度完成", "${yrReport.completedTasks}/${yrReport.createdTasks}", Modifier.weight(1f))
                                            MetricTile("最忙月份", yrReport.busiestMonth?.let { "${it}月 (${yrReport.busiestMonthCount})" } ?: "—", Modifier.weight(1f))
                                            MetricTile("专注天数", "${yrReport.focusDays} 天", Modifier.weight(1f))
                                        }
                                        Text(
                                            "${yrReport.year}年累计专注 ${yrReport.focusMinutes} 分钟（${yrReport.focusPomodoros} 个番茄）",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                                }
                            }
                        }
                    }

                    CollapsibleStatsCard(
                        id = StatsSectionId.FOCUS_TIMELINE,
                        title = "专注历史明细",
                        icon = Icons.Default.History,
                        accent = BrandIndigo,
                        summaryBadge = "${periodSnapshot?.focusSessionsCount ?: 0} 条",
                        isExpanded = expandedSections[StatsSectionId.FOCUS_TIMELINE] == true,
                        onToggle = {
                            expandedSections[StatsSectionId.FOCUS_TIMELINE] =
                                !(expandedSections[StatsSectionId.FOCUS_TIMELINE] == true)
                        }
                    ) {
                        FocusHistoryTimelineCard(
                            focusSessions = focusSessions,
                            onInspectDate = { d -> inspectedFocusDateIso = d.toIsoString() },
                            onEditSession = { s -> editingFocusSession = s },
                            activeDateRange = activeRange,
                            excludedGoalTaskIds = prefs.focusGoalExcludedTaskIds,
                            excludedGoalKeywords = prefs.focusGoalExcludedKeywords,
                            tasksById = tasksById,
                            subtasksById = subtasksById,
                            completedRecordsById = completedRecordsById,
                            today = today,
                            embeddedInAccordion = true
                        )
                    }
                }

                StatsSubTab.REVIEW -> {
                    when (granularity) {
                        StatsPeriodGranularity.DAY -> {
                            CollapsibleStatsCard(
                                id = StatsSectionId.LIGHT_SCROLL,
                                title = "本周拾光画卷 · 专注微光",
                                icon = Icons.Default.AutoAwesome,
                                accent = BrandAmber,
                                summaryBadge = "本周画卷",
                                isExpanded = expandedSections[StatsSectionId.LIGHT_SCROLL] != false,
                                onToggle = {
                                    expandedSections[StatsSectionId.LIGHT_SCROLL] =
                                        !(expandedSections[StatsSectionId.LIGHT_SCROLL] != false)
                                }
                            ) {
                                FocusLightScrollCard(
                                    sessions = focusSessions,
                                    today = today,
                                    defaultMonthScope = false
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        updateGranularity(StatsPeriodGranularity.WEEK)
                                        expandedSections[StatsSectionId.WEEKLY_REVIEW] = true
                                    },
                                    modifier = Modifier.weight(1f).testTag("stats_jump_week_review")
                                ) { Text("查看本周复盘信") }
                                FilledTonalButton(
                                    onClick = {
                                        updateGranularity(StatsPeriodGranularity.MONTH)
                                        expandedSections[StatsSectionId.MONTHLY_JOURNAL_AND_CAPSULES] = true
                                    },
                                    modifier = Modifier.weight(1f).testTag("stats_jump_month_journal")
                                ) { Text("查看月度手账") }
                            }
                        }

                        StatsPeriodGranularity.WEEK -> {
                            val wrBundle = weeklyReviewBundle
                            CollapsibleStatsCard(
                                id = StatsSectionId.WEEKLY_REVIEW,
                                title = "每周复盘信与黄金时段",
                                icon = Icons.Default.MarkEmailRead,
                                accent = BrandIndigo,
                                summaryBadge = wrBundle?.let { (gp, wl) ->
                                    gp.bestBucket?.let { "⭐ ${it.label}最强" } ?: "本周 ${wl.activeDisciplineDays}/7天"
                                } ?: "生成中…",
                                isExpanded = expandedSections[StatsSectionId.WEEKLY_REVIEW] == true,
                                onToggle = {
                                    expandedSections[StatsSectionId.WEEKLY_REVIEW] =
                                        !(expandedSections[StatsSectionId.WEEKLY_REVIEW] == true)
                                }
                            ) {
                                if (wrBundle != null) {
                                    val (gp, wl) = wrBundle
                                    WeeklyReviewLetterCard(
                                        letter = wl,
                                        onShareClick = {
                                            ShareCardRenderer.shareWeeklyReviewCard(
                                                context = context,
                                                letter = wl,
                                                onFailure = { vm.showMessage("分享失败：${it.message}") }
                                            )
                                        }
                                    )
                                    GoldenHoursProfileCard(profile = gp)
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
                                }
                            }

                            CollapsibleStatsCard(
                                id = StatsSectionId.LIGHT_SCROLL,
                                title = "本周拾光画卷 · 专注微光",
                                icon = Icons.Default.AutoAwesome,
                                accent = BrandAmber,
                                summaryBadge = "本周画卷",
                                isExpanded = expandedSections[StatsSectionId.LIGHT_SCROLL] == true,
                                onToggle = {
                                    expandedSections[StatsSectionId.LIGHT_SCROLL] =
                                        !(expandedSections[StatsSectionId.LIGHT_SCROLL] == true)
                                }
                            ) {
                                FocusLightScrollCard(
                                    sessions = focusSessions,
                                    today = today,
                                    defaultMonthScope = false
                                )
                            }
                        }

                        StatsPeriodGranularity.MONTH -> {
                            val todayIsoStr = today.toIsoString()
                            val unreadUnlockedCapsules = timeCapsules.count { it.unlockDateIso <= todayIsoStr && it.openedAt == null }
                            val mj = monthlyJournal
                            val capsuleSummaryBadge = when {
                                unreadUnlockedCapsules > 0 -> "✉️ $unreadUnlockedCapsules 封可拆封"
                                timeCapsules.isNotEmpty() -> "${mj?.month ?: journalMonth}月手账 · ${timeCapsules.size}封信"
                                else -> "${mj?.month ?: journalMonth}月手账"
                            }
                            CollapsibleStatsCard(
                                id = StatsSectionId.MONTHLY_JOURNAL_AND_CAPSULES,
                                title = "月度拾光手账与时光胶囊",
                                icon = Icons.Default.AutoStories,
                                accent = BrandAmber,
                                summaryBadge = capsuleSummaryBadge,
                                isExpanded = expandedSections[StatsSectionId.MONTHLY_JOURNAL_AND_CAPSULES] == true,
                                onToggle = {
                                    expandedSections[StatsSectionId.MONTHLY_JOURNAL_AND_CAPSULES] =
                                        !(expandedSections[StatsSectionId.MONTHLY_JOURNAL_AND_CAPSULES] == true)
                                }
                            ) {
                                val canGoNextMonth = journalYear < today.year || (journalYear == today.year && journalMonth < today.month)
                                if (mj != null) {
                                    MonthlyJournalCard(
                                        summary = mj,
                                        canGoNextMonth = canGoNextMonth,
                                        onPrevMonth = {
                                            if (journalMonth == 1) {
                                                journalYear -= 1
                                                journalMonth = 12
                                            } else {
                                                journalMonth -= 1
                                            }
                                        },
                                        onNextMonth = {
                                            if (canGoNextMonth) {
                                                if (journalMonth == 12) {
                                                    journalYear += 1
                                                    journalMonth = 1
                                                } else {
                                                    journalMonth += 1
                                                }
                                            }
                                        },
                                        onShareJournal = {
                                            ShareCardRenderer.shareMonthlyJournalCard(
                                                context = context,
                                                summary = mj,
                                                seal = equippedSeal,
                                                onFailure = { vm.showMessage("分享失败：${it.message}") }
                                            )
                                        },
                                        equippedSeal = equippedSeal
                                    )
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
                                }
                                TimeCapsuleLettersCard(
                                    letters = timeCapsules,
                                    countdowns = countdowns,
                                    today = today,
                                    currentTotalFocusMinutes = totalFocusMinutesAllTime,
                                    currentTotalTasksDone = totalTasksDoneAllTime,
                                    currentStreakDays = disciplineStreak.currentStreakDays,
                                    onCreateLetter = { title, body, unlockIso ->
                                        val newLetter = com.example.core.TimeCapsuleLetter(
                                            id = "capsule_${System.currentTimeMillis()}",
                                            title = title,
                                            body = body,
                                            createdDateIso = todayIsoStr,
                                            unlockDateIso = unlockIso,
                                            createdFocusMinutesSnapshot = totalFocusMinutesAllTime,
                                            createdTasksDoneSnapshot = totalTasksDoneAllTime,
                                            createdStreakSnapshot = disciplineStreak.currentStreakDays
                                        )
                                        scope.launch {
                                            val added = vm.prefs.addTimeCapsule(newLetter)
                                            if (added) {
                                                com.example.system.RitualReminderScheduler.syncKind(
                                                    context,
                                                    vm.prefs.getSnapshot(),
                                                    com.example.system.RitualReminderScheduler.KIND_CAPSULE,
                                                    force = true
                                                )
                                                vm.showMessage("✉️ 时光胶囊已封存，将于 $unlockIso 解锁")
                                            } else {
                                                vm.showMessage("未启封时光胶囊已达上限（${com.example.core.MomentumProEngine.MAX_TIME_CAPSULES} 封），请先清理部分胶囊后再封存")
                                            }
                                        }
                                    },
                                    onMarkOpened = { id ->
                                        val now = System.currentTimeMillis()
                                        scope.launch {
                                            vm.prefs.markTimeCapsuleOpened(id, now)
                                            com.example.system.RitualReminderScheduler.syncKind(
                                                context,
                                                vm.prefs.getSnapshot(),
                                                com.example.system.RitualReminderScheduler.KIND_CAPSULE,
                                                force = true
                                            )
                                        }
                                    },
                                    onDeleteLetter = { id ->
                                        scope.launch {
                                            vm.prefs.deleteTimeCapsule(id)
                                            com.example.system.RitualReminderScheduler.syncKind(
                                                context,
                                                vm.prefs.getSnapshot(),
                                                com.example.system.RitualReminderScheduler.KIND_CAPSULE,
                                                force = true
                                            )
                                            vm.showMessage("已删除时光胶囊")
                                        }
                                    }
                                )
                            }

                            val wallExpanded = expandedSections[StatsSectionId.REFLECTION_JOURNAL_WALL] == true
                            val rawMonthWallEntries by produceState<List<com.example.core.ReflectionWallEntry>>(
                                initialValue = emptyList(),
                                key1 = wallExpanded,
                                key2 = journalYear to journalMonth,
                                key3 = Pair(baseStatsKey, Triple(prefs.eveningReflectionsJson, prefs.unplannedWinsJson, prefs.notToDoJson))
                            ) {
                                value = if (!wallExpanded) {
                                    emptyList()
                                } else {
                                    withContext(Dispatchers.Default) {
                                        com.example.core.DisciplinePlusEngine.buildReflectionJournalWall(
                                            tasks = tasks,
                                            completedRecords = completedTaskRecords,
                                            focusSessions = focusSessions,
                                            habits = habits,
                                            habitLogs = habitLogs,
                                            reflectionsJson = prefs.eveningReflectionsJson,
                                            unplannedWinsJson = prefs.unplannedWinsJson,
                                            notToDoJson = prefs.notToDoJson,
                                            year = journalYear,
                                            month = journalMonth,
                                            query = ""
                                        )
                                    }
                                }
                            }
                            val monthWallEntries = remember(rawMonthWallEntries, reflectionWallQuery) {
                                val cleanQuery = reflectionWallQuery.trim()
                                if (cleanQuery.isEmpty()) {
                                    rawMonthWallEntries
                                } else {
                                    rawMonthWallEntries.filter { entry ->
                                        entry.dateIso.contains(cleanQuery, ignoreCase = true) ||
                                            entry.note.contains(cleanQuery, ignoreCase = true) ||
                                            entry.wins.any { it.contains(cleanQuery, ignoreCase = true) } ||
                                            entry.keptNotToDo.any { it.contains(cleanQuery, ignoreCase = true) }
                                    }
                                }
                            }
                            CollapsibleStatsCard(
                                id = StatsSectionId.REFLECTION_JOURNAL_WALL,
                                title = "拾光复盘日记墙",
                                icon = Icons.Default.MenuBook,
                                accent = BrandTeal,
                                summaryBadge = if (wallExpanded) "${monthWallEntries.size} 篇" else "点击展开",
                                isExpanded = wallExpanded,
                                onToggle = {
                                    expandedSections[StatsSectionId.REFLECTION_JOURNAL_WALL] = !wallExpanded
                                }
                            ) {
                                ReflectionJournalWallCard(
                                    entries = monthWallEntries,
                                    periodLabel = "${journalYear}年${journalMonth}月",
                                    searchQuery = reflectionWallQuery,
                                    onSearchQueryChange = { reflectionWallQuery = it }
                                )
                            }

                            CollapsibleStatsCard(
                                id = StatsSectionId.LIGHT_SCROLL,
                                title = "本月拾光画卷 · 专注微光",
                                icon = Icons.Default.AutoAwesome,
                                accent = BrandAmber,
                                summaryBadge = "本月画卷",
                                isExpanded = expandedSections[StatsSectionId.LIGHT_SCROLL] == true,
                                onToggle = {
                                    expandedSections[StatsSectionId.LIGHT_SCROLL] =
                                        !(expandedSections[StatsSectionId.LIGHT_SCROLL] == true)
                                }
                            ) {
                                FocusLightScrollCard(
                                    sessions = focusSessions,
                                    today = today,
                                    defaultMonthScope = true
                                )
                            }
                        }

                        StatsPeriodGranularity.YEAR -> {
                            val yearWallExpanded = expandedSections[StatsSectionId.REFLECTION_JOURNAL_WALL] == true
                            val rawYearWallEntries by produceState<List<com.example.core.ReflectionWallEntry>>(
                                initialValue = emptyList(),
                                key1 = yearWallExpanded,
                                key2 = selectedYear,
                                key3 = Pair(baseStatsKey, Triple(prefs.eveningReflectionsJson, prefs.unplannedWinsJson, prefs.notToDoJson))
                            ) {
                                value = if (!yearWallExpanded) {
                                    emptyList()
                                } else {
                                    withContext(Dispatchers.Default) {
                                        com.example.core.DisciplinePlusEngine.buildReflectionJournalWall(
                                            tasks = tasks,
                                            completedRecords = completedTaskRecords,
                                            focusSessions = focusSessions,
                                            habits = habits,
                                            habitLogs = habitLogs,
                                            reflectionsJson = prefs.eveningReflectionsJson,
                                            unplannedWinsJson = prefs.unplannedWinsJson,
                                            notToDoJson = prefs.notToDoJson,
                                            year = selectedYear,
                                            month = null,
                                            query = ""
                                        )
                                    }
                                }
                            }
                            val yearWallEntries = remember(rawYearWallEntries, reflectionWallQuery) {
                                val cleanQuery = reflectionWallQuery.trim()
                                if (cleanQuery.isEmpty()) {
                                    rawYearWallEntries
                                } else {
                                    rawYearWallEntries.filter { entry ->
                                        entry.dateIso.contains(cleanQuery, ignoreCase = true) ||
                                            entry.note.contains(cleanQuery, ignoreCase = true) ||
                                            entry.wins.any { it.contains(cleanQuery, ignoreCase = true) } ||
                                            entry.keptNotToDo.any { it.contains(cleanQuery, ignoreCase = true) }
                                    }
                                }
                            }
                            CollapsibleStatsCard(
                                id = StatsSectionId.REFLECTION_JOURNAL_WALL,
                                title = "拾光复盘日记墙",
                                icon = Icons.Default.MenuBook,
                                accent = BrandTeal,
                                summaryBadge = if (yearWallExpanded) "${yearWallEntries.size} 篇" else "点击展开",
                                isExpanded = yearWallExpanded,
                                onToggle = {
                                    expandedSections[StatsSectionId.REFLECTION_JOURNAL_WALL] = !yearWallExpanded
                                }
                            ) {
                                ReflectionJournalWallCard(
                                    entries = yearWallEntries,
                                    periodLabel = "${selectedYear}年",
                                    searchQuery = reflectionWallQuery,
                                    onSearchQueryChange = { reflectionWallQuery = it }
                                )
                            }
                        }
                    }
                }

                StatsSubTab.ACHIEVEMENTS -> {
                    val periodAchTitle = when (granularity) {
                        StatsPeriodGranularity.DAY -> "${activeRange.label}成就统计"
                        StatsPeriodGranularity.WEEK -> "${activeRange.label}成就与每日达成"
                        StatsPeriodGranularity.MONTH -> "${activeRange.label}成就与周/日达成"
                        StatsPeriodGranularity.YEAR -> "${activeRange.label}成就与月/周/日达成"
                    }
                    CollapsibleStatsCard(
                        id = StatsSectionId.PERIOD_ACHIEVEMENTS,
                        title = periodAchTitle,
                        icon = Icons.Default.EmojiEvents,
                        accent = BrandAmber,
                        summaryBadge = periodAchievementReport?.let { "${it.primaryCompletedCount}/${it.primaryTotalCount} 项" } ?: "计算中…",
                        isExpanded = expandedSections[StatsSectionId.PERIOD_ACHIEVEMENTS] == true,
                        onToggle = {
                            expandedSections[StatsSectionId.PERIOD_ACHIEVEMENTS] =
                                !(expandedSections[StatsSectionId.PERIOD_ACHIEVEMENTS] == true)
                        }
                    ) {
                        val rep = periodAchievementReport
                        if (rep != null) {
                            PeriodAchievementsCardBody(
                                report = rep,
                                rewards = prefs.achievementRewards,
                                claimedRewards = prefs.claimedAchievementRewards,
                                onInspectKey = { key -> openBadgeRewardSheet(key) }
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
                        }
                    }

                    if (granularity == StatsPeriodGranularity.WEEK) {
                        val chBundle = challengesBundle
                        val challengeSummaryBadge = if (chBundle != null) {
                            val (_, wChallenges) = chBundle.first
                            val activeProg = chBundle.second
                            val claimableChallengesCount = wChallenges.count { it.isCompleted && !it.isClaimed }
                            when {
                                claimableChallengesCount > 0 -> "🎁 $claimableChallengesCount 项可领"
                                activeProg != null -> "契约 ${activeProg.litDaysCount}/${activeProg.contract.durationDays}天"
                                else -> "${wChallenges.count { it.isCompleted }}/${wChallenges.size} 达标"
                            }
                        } else {
                            "加载中…"
                        }
                        CollapsibleStatsCard(
                            id = StatsSectionId.CHALLENGES_AND_CONTRACTS,
                            title = "每周小挑战、自律契约与时间校准",
                            icon = Icons.Default.EmojiEvents,
                            accent = BrandTeal,
                            summaryBadge = challengeSummaryBadge,
                            isExpanded = expandedSections[StatsSectionId.CHALLENGES_AND_CONTRACTS] == true,
                            onToggle = {
                                expandedSections[StatsSectionId.CHALLENGES_AND_CONTRACTS] =
                                    !(expandedSections[StatsSectionId.CHALLENGES_AND_CONTRACTS] == true)
                            }
                        ) {
                            if (chBundle != null) {
                                val (cWeekIso, wChallenges) = chBundle.first
                                val activeProg = chBundle.second
                                val calibStats = chBundle.third
                                WeeklyChallengesCard(
                                    challenges = wChallenges,
                                    onClaim = { ch ->
                                        scope.launch {
                                            val claimed = vm.prefs.claimWeeklyChallenge(cWeekIso, ch.id, ch.rewardBeans)
                                            if (claimed) {
                                                vm.showMessage("🎉 领取「${ch.title}」奖励 +${ch.rewardBeans} 拾光豆！")
                                            }
                                        }
                                    }
                                )
                                DisciplineContractCard(
                                    activeProgress = activeProg,
                                    completedContracts = completedContracts,
                                    today = today,
                                    onCreateContract = { title, pledge, reward, days ->
                                        val created = com.example.core.DisciplineContract(
                                            id = "contract_${System.currentTimeMillis()}",
                                            title = title,
                                            pledge = pledge,
                                            rewardText = reward,
                                            durationDays = days,
                                            startDateIso = today.toIsoString()
                                        )
                                        scope.launch {
                                            vm.prefs.saveActiveDisciplineContractJson(
                                                com.example.core.MomentumProEngine.serializeContract(created)
                                            )
                                            vm.showMessage("📜 已签下 ${days} 天自律契约，今天就开始点亮！")
                                        }
                                    },
                                    onCompleteContract = { contract, litDays ->
                                        scope.launch {
                                            val completedNow = vm.prefs.completeDisciplineContract(
                                                contractId = contract.id,
                                                completedAt = System.currentTimeMillis(),
                                                rewardBeans = 50,
                                                completedLitDays = litDays
                                            )
                                            if (completedNow) {
                                                vm.showMessage("🏆 自律契约达成！奖励 +50 拾光豆，已收录纪念墙")
                                            }
                                        }
                                    },
                                    onAbandonContract = {
                                        scope.launch {
                                            vm.prefs.saveActiveDisciplineContractJson("")
                                            vm.showMessage("已解除当前自律契约")
                                        }
                                    },
                                    onShareCertificate = { contract, litDays ->
                                        ShareCardRenderer.shareDisciplineContractCard(
                                            context = context,
                                            contract = contract,
                                            litDaysCount = litDays,
                                            onFailure = { vm.showMessage("分享失败：${it.message}") }
                                        )
                                    }
                                )
                                TimeCalibrationCard(stats = calibStats)
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
                            }
                        }
                    }

                    if (granularity == StatsPeriodGranularity.YEAR) {
                        val gp = growthProfile
                        CollapsibleStatsCard(
                            id = StatsSectionId.GROWTH_RANK,
                            title = "拾光成长阶位与自律里程碑",
                            icon = Icons.Default.MilitaryTech,
                            accent = BrandAmber,
                            summaryBadge = gp?.let { "Lv.${it.currentTier.level} ${it.currentTier.title}" } ?: "计算中…",
                            isExpanded = expandedSections[StatsSectionId.GROWTH_RANK] == true,
                            onToggle = {
                                expandedSections[StatsSectionId.GROWTH_RANK] =
                                    !(expandedSections[StatsSectionId.GROWTH_RANK] == true)
                            }
                        ) {
                            if (gp != null) {
                                GrowthRankAndMilestonesCard(profile = gp)
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
                            }
                        }
                    }

                    val ov = overall
                    val unlockedCount = ov?.badges?.count { it.isUnlocked } ?: 0
                    CollapsibleStatsCard(
                        id = StatsSectionId.ACHIEVEMENTS,
                        title = "全部成就、祝福与奖励",
                        icon = Icons.Default.WorkspacePremium,
                        accent = BrandAmber,
                        summaryBadge = ov?.let { "$unlockedCount / ${it.badges.size}" } ?: "加载中…",
                        isExpanded = expandedSections[StatsSectionId.ACHIEVEMENTS] == true,
                        onToggle = {
                            expandedSections[StatsSectionId.ACHIEVEMENTS] =
                                !(expandedSections[StatsSectionId.ACHIEVEMENTS] == true)
                        }
                    ) {
                        if (ov != null) {
                            AllAchievementsShowcaseBody(
                                badges = ov.badges,
                                milestoneBlessings = ov.milestoneBlessings,
                                rewards = prefs.achievementRewards,
                                claimedRewards = prefs.claimedAchievementRewards,
                                onInspectBadge = { badge -> openBadgeRewardSheet(badge.key) },
                                onInspectBlessing = { b ->
                                    editingAchievementTarget = EditableAchievementTarget(
                                        key = b.key,
                                        title = b.title,
                                        subtitle = b.stageLabel,
                                        categoryLabel = if (b.kind == BlessingKind.ALL_ACHIEVEMENTS) "全成就祝福" else "阶段祝福",
                                        isUnlocked = b.isUnlocked,
                                        unlockedAt = b.unlockedAt,
                                        progressLabel = "${b.currentUnlockedCount}/${b.requiredUnlockedCount} 枚",
                                        progressFraction = b.progressFraction,
                                        blessingMessage = b.message
                                    )
                                },
                                onReplayBlessing = { b ->
                                    vm.replayAchievementCelebration(
                                        AchievementCelebrationEvent(
                                            key = b.key,
                                            tier = if (b.kind == BlessingKind.ALL_ACHIEVEMENTS) CelebrationTier.GRAND_BLESSING else CelebrationTier.STAGE_BLESSING,
                                            badgeLabel = b.stageLabel,
                                            title = b.title,
                                            message = b.message,
                                            rewardText = prefs.achievementRewards[b.key]
                                        )
                                    )
                                }
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    inspectedFocusDate?.let { targetDate ->
        FocusDayDetailBottomSheet(
            date = targetDate,
            focusSessions = focusSessions,
            dailyGoalMinutes = prefs.focusDailyGoalMinutes,
            onStepDate = { next -> inspectedFocusDateIso = next.toIsoString() },
            onDismiss = { inspectedFocusDateIso = null },
            onEditSession = { s -> editingFocusSession = s },
            excludedGoalTaskIds = prefs.focusGoalExcludedTaskIds,
            excludedGoalKeywords = prefs.focusGoalExcludedKeywords,
            tasksById = tasksById,
            subtasksById = subtasksById,
            tasks = tasks,
            completedRecords = completedTaskRecords,
            habitLogs = habitLogs,
            habits = habits,
            today = today
        )
    }

    editingFocusSession?.let { targetSession ->
        FocusSessionEditSheet(
            session = targetSession,
            tasks = tasks,
            subtasksById = subtasksById,
            onSave = { updated ->
                editingFocusSession = null
                vm.updateFocusSession(updated)
            },
            onDelete = { toDelete ->
                editingFocusSession = null
                vm.deleteFocusSessionWithUndo(toDelete)
            },
            onDismiss = { editingFocusSession = null }
        )
    }

    editingAchievementTarget?.let { target ->
        val blessingsList = overall?.milestoneBlessings.orEmpty()
        val isBlessing = blessingsList.any { it.key == target.key }
        val blessingMatch = blessingsList.firstOrNull { it.key == target.key }
        val rewardVal = prefs.achievementRewards[target.key].orEmpty()
        val isClaimed = target.key in prefs.claimedAchievementRewards
        AchievementDetailAndRewardSheet(
            target = target,
            initialReward = rewardVal,
            isClaimed = isClaimed,
            onSaveReward = { text -> vm.setAchievementReward(target.key, text) },
            onToggleClaimed = { claimed -> vm.setAchievementRewardClaimed(target.key, claimed) },
            onReplayCelebration = if (target.isUnlocked) {
                {
                    val tier = when {
                        blessingMatch?.kind == BlessingKind.ALL_ACHIEVEMENTS -> CelebrationTier.GRAND_BLESSING
                        isBlessing -> CelebrationTier.STAGE_BLESSING
                        else -> CelebrationTier.STANDARD
                    }
                    vm.replayAchievementCelebration(
                        AchievementCelebrationEvent(
                            key = target.key,
                            tier = tier,
                            badgeLabel = target.categoryLabel,
                            title = target.title,
                            message = target.blessingMessage.ifBlank { target.subtitle },
                            rewardText = rewardVal.takeIf { it.isNotBlank() }
                        )
                    )
                }
            } else null,
            onDismiss = { editingAchievementTarget = null }
        )
    }

    if (showRewardShop) {
        RewardShopSheet(
            wallet = rewardWallet,
            shopItems = rewardShopItems,
            onRedeemItem = { item ->
                scope.launch {
                    val ok = vm.redeemRewardItem(item)
                    if (ok) {
                        vm.showMessage("🎉 已兑换「${item.title}」，好好犒劳自己！")
                    } else {
                        vm.showMessage("拾光豆余额不足")
                    }
                }
            },
            onAddCustomItem = { emoji, title, cost ->
                scope.launch {
                    val newItem = RewardShopItem(
                        id = "custom_${System.currentTimeMillis()}",
                        emoji = emoji,
                        title = title,
                        cost = cost,
                        isCustom = true
                    )
                    vm.prefs.addRewardShopItem(newItem)
                    vm.showMessage("已上架自定义犒劳「$title」")
                }
            },
            onDeleteItem = { item ->
                scope.launch {
                    vm.prefs.deleteRewardShopItem(item.id)
                    vm.showMessage("已移除「${item.title}」")
                }
            },
            unlockedSealIdsCsv = prefs.unlockedSealIdsCsv,
            equippedSealId = prefs.equippedSealId,
            onUnlockSeal = { seal ->
                scope.launch {
                    val unlocked = vm.unlockSealIfAffordable(seal, autoEquip = true)
                    if (unlocked) {
                        vm.showMessage("🏮 已刻成「${seal.inscription}」印章并佩戴到战报！")
                    } else {
                        vm.showMessage("拾光豆余额不足，继续完成任务或专注再来刻章吧")
                    }
                }
            },
            onEquipSeal = { sealId ->
                scope.launch {
                    vm.prefs.equipSeal(sealId)
                    val label = com.example.core.DisciplinePlusEngine.findSealById(sealId)?.inscription
                    vm.showMessage(if (label != null) "已佩戴「$label」印章至分享战报" else "已卸下战报印章")
                }
            },
            onDismiss = { showRewardShop = false }
        )
    }
}

@Composable
private fun StatsDateRangeSelectorCard(
    granularity: StatsPeriodGranularity,
    activeRange: StatsDateRange,
    onSelectGranularity: (StatsPeriodGranularity) -> Unit,
    onPrevPeriod: () -> Unit,
    onNextPeriod: () -> Unit,
    onJumpCurrent: () -> Unit
) {
    EditorialSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_date_range_selector_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 4-way segmented granularity bar (日 / 周 / 月 / 年)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = LocalShichengAtmosphere.current.tonalPillBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StatsPeriodGranularity.entries.forEach { item ->
                        val selected = item == granularity
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .testTag("stats_granularity_${item.name.lowercase()}")
                                .clickable { onSelectGranularity(item) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Period navigator (< label > + 回到当前)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onPrevPeriod,
                    modifier = Modifier
                        .testTag("stats_period_prev")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "上一区间"
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = activeRange.label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!activeRange.isCurrentPeriod) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .testTag("stats_period_jump_current")
                                    .clickable(onClick = onJumpCurrent)
                            ) {
                                Text(
                                    text = "回到当前",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = activeRange.rangeSubLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    enabled = !activeRange.isCurrentPeriod,
                    onClick = onNextPeriod,
                    modifier = Modifier
                        .testTag("stats_period_next")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "下一区间"
                    )
                }
            }
        }
    }
}

@Composable
private fun CollapsibleStatsCard(
    id: StatsSectionId,
    title: String,
    icon: ImageVector,
    accent: Color,
    summaryBadge: String,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "stats_chevron_${id.name}"
    )

    EditorialSurfaceCard(
        cornerRadius = 18.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("stats_section_card_${id.name.lowercase()}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("stats_section_header_${id.name.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TintedIconBadge(
                    icon = icon,
                    tint = accent,
                    size = 32.dp,
                    iconSize = 17.dp,
                    cornerRadius = 10.dp
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (!isExpanded && summaryBadge.isNotBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = accent.copy(alpha = 0.13f)
                    ) {
                        Text(
                            text = summaryBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Default.ExpandMore,
                    contentDescription = if (isExpanded) "收起$title" else "展开$title",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = chevronRotation }
                )
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically(animationSpec = tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
                exit = shrinkVertically(animationSpec = tween(190, easing = FastOutSlowInEasing)) + fadeOut(tween(140))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Spacer(Modifier.height(2.dp))
                    content()
                }
            }
        }
    }
}

@Composable
private fun PeriodStatsSummaryBody(
    snapshot: StatsPeriodSnapshot,
    achievementReport: PeriodAchievementReport,
    dailyGoalMinutes: Int,
    onInspectDay: (DateYmd) -> Unit
) {
    val range = snapshot.range
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_period_summary_card"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = range.rangeSubLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (range.granularity == StatsPeriodGranularity.DAY) {
                TextButton(
                    onClick = { onInspectDay(range.startDate) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Text("当日明细 ›", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        AnimatedContent(
            targetState = snapshot,
            transitionSpec = {
                val forward = targetState.range.startDate >= initialState.range.startDate
                ShichengMotion.sharedAxisX(forward = forward)
            },
            label = "stats_period_snapshot"
        ) { snap ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val focusValueText = if (snap.focusTotalMinutes >= 60) {
                    val h = snap.focusTotalMinutes / 60
                    val m = snap.focusTotalMinutes % 60
                    if (m == 0) "${h}小时" else "${h}h${m}m"
                } else {
                    "${snap.focusTotalMinutes} 分"
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    MetricTile(
                        label = "完成/新建",
                        value = "${snap.completedTasks}/${snap.createdTasks}",
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "区间专注",
                        value = focusValueText,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "习惯打卡",
                        value = "${snap.habitCheckIns} 次",
                        modifier = Modifier.weight(1f)
                    )
                }

                // Period achievement summary bar inside the interval stats card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = BrandAmber.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val nestedLine = achievementReport.nestedGroups.joinToString(" · ") { grp ->
                        "${grp.sourceCategory.shortLabel}累计达成 ${grp.totalCompletions} 次"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.EmojiEvents,
                            contentDescription = null,
                            tint = BrandAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${snap.range.label}成就达成 ${achievementReport.primaryCompletedCount}/${achievementReport.primaryTotalCount} 项",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = BrandAmber
                            )
                            if (nestedLine.isNotBlank()) {
                                Text(
                                    text = nestedLine,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                val goalText = if (snap.range.granularity == StatsPeriodGranularity.DAY) {
                    "计入目标 ${snap.focusGoalMinutes}/${dailyGoalMinutes} 分"
                } else {
                    "计入目标 ${snap.focusGoalMinutes} 分"
                }
                val excludedPart = if (snap.focusExcludedMinutes > 0) {
                    " · 不计目标 ${snap.focusExcludedMinutes} 分"
                } else {
                    ""
                }
                Text(
                    text = "$goalText$excludedPart · ${snap.focusSessionsCount} 次专注（${snap.focusPomodoros} 番茄，活跃 ${snap.focusActiveDays} 天）· 习惯活跃 ${snap.habitActiveDays} 天",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = LocalShichengAtmosphere.current.tonalPillBg
    ) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MonoNumeralStyle.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary))
            Spacer(Modifier.height(2.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun NotificationCenterScreen(
    vm: ShichengViewModel,
    onBack: () -> Unit,
    onOpenDeepLink: (route: String, entityId: Long?) -> Unit = { _, _ -> }
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val notifications by vm.notifications.collectAsStateWithLifecycle()
    val atmosphere = com.example.ui.theme.LocalShichengAtmosphere.current
    var filter by rememberSaveable { mutableIntStateOf(-1) }
    var onlyUnread by rememberSaveable { mutableStateOf(false) }
    var showClearAllConfirm by remember { mutableStateOf(false) }
    var multiSelectMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var showBatchActionsSheet by remember { mutableStateOf(false) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }

    val visibleNotifications = remember(notifications, filter, onlyUnread) {
        notifications.filter { item ->
            (filter < 0 || item.category == filter) &&
                (!onlyUnread || !item.isRead)
        }
    }
    val unreadCount = remember(notifications) { notifications.count { !it.isRead } }

    LaunchedEffect(notifications) {
        val validIds = notifications.map { it.id }.toSet()
        selectedIds = selectedIds.intersect(validIds)
        if (notifications.isEmpty() && multiSelectMode) {
            multiSelectMode = false
            showBatchActionsSheet = false
        }
    }

    BackHandler(enabled = multiSelectMode) {
        multiSelectMode = false
        selectedIds = emptySet()
        showBatchActionsSheet = false
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            if (multiSelectMode) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = { Text("已选 ${selectedIds.size} 项", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                multiSelectMode = false
                                selectedIds = emptySet()
                                showBatchActionsSheet = false
                            },
                            modifier = Modifier.testTag("notif_batch_close_btn")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "退出批量选择")
                        }
                    },
                    actions = {
                        val allVisibleSelected = visibleNotifications.isNotEmpty() &&
                            visibleNotifications.all { it.id in selectedIds }
                        TextButton(
                            onClick = {
                                selectedIds = if (allVisibleSelected) {
                                    selectedIds - visibleNotifications.map { it.id }.toSet()
                                } else {
                                    selectedIds + visibleNotifications.map { it.id }.toSet()
                                }
                            },
                            modifier = Modifier.testTag("notif_batch_select_all_btn")
                        ) {
                            Text(if (allVisibleSelected) "全不选" else "全选")
                        }
                        FilledTonalButton(
                            enabled = selectedIds.isNotEmpty(),
                            onClick = { showBatchActionsSheet = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .testTag("notif_batch_actions_btn")
                        ) {
                            Text("批量操作")
                        }
                    }
                )
            } else {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = { Text("通知中心", fontWeight = FontWeight.Bold) },
                    navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") } },
                    actions = {
                        if (notifications.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    multiSelectMode = true
                                    selectedIds = emptySet()
                                },
                                modifier = Modifier.testTag("notif_multi_select_btn")
                            ) { Text("多选") }
                        }
                        if (unreadCount > 0) {
                            TextButton(onClick = { scope.launch { vm.repo.markAllNotificationsRead() } }) { Text("全部已读") }
                        }
                        if (notifications.isNotEmpty()) {
                            TextButton(onClick = { showClearAllConfirm = true }) { Text("清空") }
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TonalPillChip(label = "全部 (${notifications.size})", selected = filter == -1 && !onlyUnread, onClick = { filter = -1; onlyUnread = false })
                TonalPillChip(
                    label = if (unreadCount > 0) "仅看未读 ($unreadCount)" else "仅看未读",
                    selected = onlyUnread,
                    onClick = { onlyUnread = !onlyUnread },
                    modifier = Modifier.testTag("notifications_filter_unread")
                )
                TonalPillChip(label = "提醒", selected = filter == NotificationCategory.REMINDER, onClick = { filter = NotificationCategory.REMINDER })
                TonalPillChip(label = "成就", selected = filter == NotificationCategory.ACHIEVEMENT, onClick = { filter = NotificationCategory.ACHIEVEMENT })
                TonalPillChip(label = "系统", selected = filter == NotificationCategory.SYSTEM, onClick = { filter = NotificationCategory.SYSTEM })
            }

            AnimatedContent(
                targetState = filter to onlyUnread,
                transitionSpec = { ShichengMotion.sharedAxisX(forward = targetState.first >= initialState.first) },
                label = "notifications_filter_tab",
                modifier = Modifier.weight(1f)
            ) { (currentFilter, unreadOnly) ->
                val tabFiltered = remember(notifications, currentFilter, unreadOnly, filter, onlyUnread, visibleNotifications) {
                    if (currentFilter == filter && unreadOnly == onlyUnread) {
                        visibleNotifications
                    } else {
                        notifications.filter { item ->
                            (currentFilter < 0 || item.category == currentFilter) &&
                                (!unreadOnly || !item.isRead)
                        }
                    }
                }
                if (tabFiltered.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Default.NotificationsNone,
                        title = if (unreadOnly) "暂无未读通知" else "暂无通知记录",
                        subtitle = "",
                        actionLabel = if (unreadOnly) "查看全部" else null,
                        onAction = if (unreadOnly) ({ onlyUnread = false }) else null,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(tabFiltered, key = { it.id }) { item ->
                            val isReminder = item.category == NotificationCategory.REMINDER
                            val isAchievement = item.category == NotificationCategory.ACHIEVEMENT
                            val hasTarget = !item.route.isNullOrBlank()
                            val isSelected = item.id in selectedIds
                            val latestConfirmDismiss by rememberUpdatedState<(SwipeToDismissBoxValue) -> Boolean> { value ->
                                if (!multiSelectMode && value == SwipeToDismissBoxValue.EndToStart) {
                                    vm.deleteNotificationWithUndo(item)
                                    true
                                } else false
                            }
                            val dismissState = rememberSwipeToDismissBoxState(
                                confirmValueChange = { value -> latestConfirmDismiss(value) }
                            )
                            SwipeToDismissBox(
                                state = dismissState,
                                enableDismissFromStartToEnd = false,
                                enableDismissFromEndToStart = !multiSelectMode,
                                modifier = Modifier.fillMaxWidth().animateItem(
                                    fadeInSpec = tween(200),
                                    placementSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                ),
                                backgroundContent = {
                                    val showBg = !multiSelectMode && (
                                        dismissState.targetValue == SwipeToDismissBoxValue.EndToStart ||
                                            dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart
                                        )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(if (showBg) MaterialTheme.colorScheme.errorContainer else Color.Transparent)
                                            .padding(horizontal = 20.dp),
                                        contentAlignment = Alignment.CenterEnd
                                    ) {
                                        if (showBg) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = "删除消息",
                                                tint = MaterialTheme.colorScheme.onErrorContainer
                                            )
                                        }
                                    }
                                }
                            ) {
                                EditorialSurfaceCard(
                                    onClick = null,
                                    containerColor = when {
                                        multiSelectMode && isSelected -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (atmosphere.isDark) 0.52f else 0.65f)
                                        !item.isRead -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (atmosphere.isDark) 0.28f else 0.36f)
                                        else -> MaterialTheme.colorScheme.surface
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("notification_card_${item.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .combinedClickable(
                                                onClick = {
                                                    if (multiSelectMode) {
                                                        selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                                    } else {
                                                        if (!item.isRead) scope.launch { vm.repo.markNotificationRead(item.id) }
                                                        item.route?.takeIf { it.isNotBlank() }?.let { r ->
                                                            onOpenDeepLink(r, item.entityId)
                                                        }
                                                    }
                                                },
                                                onLongClick = {
                                                    if (!multiSelectMode) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        multiSelectMode = true
                                                        selectedIds = setOf(item.id)
                                                    }
                                                }
                                            )
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (multiSelectMode) {
                                            Checkbox(
                                                checked = isSelected,
                                                onCheckedChange = { checked ->
                                                    selectedIds = if (checked) selectedIds + item.id else selectedIds - item.id
                                                },
                                                modifier = Modifier.testTag("notification_checkbox_${item.id}")
                                            )
                                        }
                                        TintedIconBadge(
                                            icon = when {
                                                isAchievement -> Icons.Default.EmojiEvents
                                                isReminder -> Icons.Default.Alarm
                                                else -> Icons.Default.Info
                                            },
                                            tint = when {
                                                isAchievement -> BrandAmber
                                                isReminder -> BrandIndigo
                                                else -> BrandTeal
                                            },
                                            size = 36.dp,
                                            iconSize = 18.dp,
                                            cornerRadius = 11.dp
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    if (!item.isRead) {
                                                        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                                                    }
                                                    Text(
                                                        item.title,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = if (!item.isRead) FontWeight.Bold else FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                                    )
                                                }
                                                Spacer(Modifier.width(6.dp))
                                                Text(DateTimeUtil.formatNotificationTime(item.timestamp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    item.body,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (hasTarget && !multiSelectMode) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                        contentDescription = "打开对应条目",
                                                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBatchActionsSheet && multiSelectMode && selectedIds.isNotEmpty()) {
        val count = selectedIds.size
        ModalBottomSheet(
            onDismissRequest = { showBatchActionsSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            ) {
                Text(
                    text = "批量操作 · 已选 $count 条通知",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                ListItem(
                    headlineContent = { Text("标记为已读") },
                    supportingContent = { Text("将所选 $count 条通知全部设为已读") },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.DoneAll,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    modifier = Modifier
                        .clickable {
                            val ids = selectedIds
                            showBatchActionsSheet = false
                            multiSelectMode = false
                            selectedIds = emptySet()
                            scope.launch {
                                vm.repo.batchMarkNotificationsRead(ids)
                                vm.showMessage("已将 ${ids.size} 条通知标记为已读")
                            }
                        }
                        .testTag("notif_batch_mark_read_action")
                )
                ListItem(
                    headlineContent = { Text("删除所选通知", color = MaterialTheme.colorScheme.error) },
                    supportingContent = { Text("永久移除所选 $count 条通知记录") },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    },
                    modifier = Modifier
                        .clickable {
                            showBatchActionsSheet = false
                            showBatchDeleteConfirm = true
                        }
                        .testTag("notif_batch_delete_action")
                )
            }
        }
    }

    if (showBatchDeleteConfirm && selectedIds.isNotEmpty()) {
        val count = selectedIds.size
        ConfirmDialog(
            title = "删除所选通知",
            message = "确定删除已选中的 $count 条通知记录？",
            confirmText = "删除",
            isDestructive = true,
            onDismiss = { showBatchDeleteConfirm = false },
            onConfirm = {
                val ids = selectedIds
                showBatchDeleteConfirm = false
                multiSelectMode = false
                selectedIds = emptySet()
                scope.launch {
                    vm.repo.batchDeleteNotifications(ids)
                    vm.showMessage("已删除 ${ids.size} 条通知")
                }
            }
        )
    }

    if (showClearAllConfirm) {
        ConfirmDialog(
            title = "清空全部通知",
            message = "确定清空通知中心内的所有历史记录？",
            confirmText = "清空",
            isDestructive = true,
            onDismiss = { showClearAllConfirm = false },
            onConfirm = {
                showClearAllConfirm = false
                scope.launch { vm.repo.clearAllNotifications(); vm.showMessage("已清空通知") }
            }
        )
    }
}
