package com.example.ui.tasks

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Notifications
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.CountdownEngine
import com.example.core.CourseScheduleEngine
import com.example.core.DateTimeUtil
import com.example.core.DateYmd
import com.example.core.FocusGoalFilter
import com.example.core.LunarCalendar
import com.example.core.MotivationEngine
import com.example.core.RecurrenceEngine
import com.example.core.TaskDueBucket
import com.example.core.TaskScheduleEngine
import com.example.data.local.*
import com.example.data.repository.ShichengRepository
import com.example.system.TaskFocusLaunchMode
import com.example.system.TaskFocusLaunchRequest
import com.example.ui.ShichengViewModel
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class HomeDayLoadInput(
    val needDayLoad: Boolean,
    val events: List<CalendarEventEntity>,
    val courses: List<CourseEntity>,
    val periodTimes: List<PeriodTimeEntity>,
    val busyBlocks: List<BusyBlockEntity>,
    val semesterStartDateIso: String,
    val dailyRoutineJson: String,
    val today: DateYmd,
    val todayIso: String
)

private data class HomeDoneTimelineInput(
    val needDoneTimeline: Boolean,
    val today: DateYmd,
    val tasks: List<TaskEntity>,
    val completedTaskRecords: List<CompletedTaskRecordEntity>,
    val focusSessions: List<FocusSessionEntity>,
    val habits: List<HabitEntity>,
    val habitLogs: List<HabitLogEntity>,
    val unplannedWinsJson: String,
    val notToDoJson: String
)

private data class HomePrereqInput(
    val tasksById: Map<Long, TaskEntity>,
    val subtasks: List<SubtaskEntity>,
    val subtasksById: Map<Long, SubtaskEntity>,
    val prereqMap: Map<Long, List<Long>>,
    val completedRecordIds: Set<Long>,
    val today: DateYmd
)

private data class HomePrereqMetrics(
    val blockingPrereqTitlesByTask: Map<Long, List<String>> = emptyMap(),
    val blockingPrereqTitlesBySubtask: Map<Long, List<String>> = emptyMap(),
    val unlocksCountByNode: Map<Long, Int> = emptyMap()
)

enum class TaskSmartFilter(val label: String) {
    TODAY("今天"),
    TOMORROW("明天"),
    NEXT_7_DAYS("7天"),
    ALL("全部"),
    DONE("已完成"),
    ARCHIVED("已归档"),
    TRASH("回收站")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TasksHomeScreen(
    vm: ShichengViewModel,
    isActiveTab: Boolean = true,
    initialFilter: TaskSmartFilter = TaskSmartFilter.TODAY,
    onRequestNotificationPermission: () -> Unit,
    onOpenTaskEditor: (Long?) -> Unit,
    onCreateTaskInList: (Long?) -> Unit = { onOpenTaskEditor(null) },
    onOpenSubtaskEditor: (Long) -> Unit = {},
    onOpenSearch: () -> Unit,
    onOpenQuadrant: () -> Unit,
    onOpenListManage: () -> Unit,
    onOpenSmartLists: () -> Unit,
    onOpenTags: () -> Unit,
    onOpenKanban: () -> Unit,
    onOpenTemplates: () -> Unit,
    onOpenCourses: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenHabitDetail: (Long) -> Unit = {},
    onStartFocusForTask: (com.example.system.TaskFocusLaunchRequest) -> Unit = {},
    onStartSprintMit: (List<com.example.system.SprintQueueItem>) -> Unit = {},
    onOpenCountdownTab: () -> Unit = {},
    openMorningStartNonce: Int = 0,
    openEveningWindDownNonce: Int = 0,
    openNowPickerNonce: Int = 0,
    resetToTodayNonce: Int = 0
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val tasksLoadedState by vm.tasksLoaded.collectAsStateWithLifecycle()
    val tasksReady = tasksLoadedState != null
    val tasks = tasksLoadedState ?: emptyList()
    val completedTaskRecords by vm.completedTaskRecords.collectAsStateWithLifecycle()
    val subtasks by vm.subtasks.collectAsStateWithLifecycle()
    val listsLoadedState by vm.listsLoaded.collectAsStateWithLifecycle()
    val lists = listsLoadedState ?: emptyList()
    val listGroups by vm.listGroups.collectAsStateWithLifecycle()
    val sections by vm.sections.collectAsStateWithLifecycle()
    val smartListsLoadedState by vm.smartListsLoaded.collectAsStateWithLifecycle()
    val smartLists = smartListsLoadedState ?: emptyList()
    val focusSessions by vm.focusSessions.collectAsStateWithLifecycle()
    val prefs by vm.appPrefs.collectAsStateWithLifecycle()
    val perms by vm.permissions.collectAsStateWithLifecycle()
    val unreadCount by vm.unreadNotificationCount.collectAsStateWithLifecycle()
    val activeTag by vm.activeTagFilter.collectAsStateWithLifecycle()

    var smartFilterName by rememberSaveable { mutableStateOf(initialFilter.name) }
    val smartFilter = remember(smartFilterName) {
        runCatching { TaskSmartFilter.valueOf(smartFilterName) }.getOrDefault(TaskSmartFilter.TODAY)
    }
    var selectedListMode by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedSmartListId by rememberSaveable { mutableStateOf<Long?>(null) }

    LaunchedEffect(listsLoadedState, selectedListMode) {
        val loaded = listsLoadedState ?: return@LaunchedEffect
        val mode = selectedListMode
        if (mode != null && mode > 0L && loaded.none { it.id == mode }) {
            selectedListMode = null
        }
    }
    LaunchedEffect(smartListsLoadedState, selectedSmartListId) {
        val loaded = smartListsLoadedState ?: return@LaunchedEffect
        val sid = selectedSmartListId
        if (sid != null && loaded.none { it.id == sid }) {
            selectedSmartListId = null
        }
    }

    fun postponeTaskBySwipe(task: TaskEntity, currentToday: DateYmd) {
        if (task.isNote) return
        val plan = TaskScheduleEngine.computeSwipePostponePlan(
            currentDueAt = task.dueAt,
            currentIsAllDay = task.isAllDay,
            today = currentToday
        )
        scope.launch {
            vm.repo.saveTask(
                task.copy(
                    dueAt = plan.targetDueAtMillis,
                    isAllDay = plan.targetIsAllDay,
                    updatedAt = System.currentTimeMillis()
                )
            )
            if (plan.isDeferral) {
                vm.prefs.incrementTaskPostponeCounts(listOf(task.id))
            }
            val msg = when {
                !plan.isDeferral -> "已安排至明天：${task.title}"
                plan.isTomorrow -> "已推迟至明天：${task.title}"
                else -> "已推迟一天至 ${plan.targetDate.month}/${plan.targetDate.day}：${task.title}"
            }
            vm.showMessage(msg)
        }
    }

    fun postponeSubtaskBySwipe(sub: SubtaskEntity, currentToday: DateYmd) {
        val plan = TaskScheduleEngine.computeSwipePostponePlan(
            currentDueAt = sub.dueAt,
            currentIsAllDay = sub.isAllDay,
            today = currentToday
        )
        scope.launch {
            vm.repo.updateSubtask(sub.copy(dueAt = plan.targetDueAtMillis, isAllDay = plan.targetIsAllDay))
            val msg = when {
                !plan.isDeferral -> "已安排至明天：${sub.title}"
                plan.isTomorrow -> "已推迟至明天：${sub.title}"
                else -> "已推迟一天至 ${plan.targetDate.month}/${plan.targetDate.day}：${sub.title}"
            }
            vm.showMessage(msg)
        }
    }

    var archiveScopeName by rememberSaveable { mutableStateOf(UnifiedArchiveScope.ALL.name) }
    val archiveScope = remember(archiveScopeName) {
        runCatching { UnifiedArchiveScope.valueOf(archiveScopeName) }.getOrDefault(UnifiedArchiveScope.ALL)
    }
    var trashScopeName by rememberSaveable { mutableStateOf(UnifiedTrashScope.ALL.name) }
    val trashScope = remember(trashScopeName) {
        runCatching { UnifiedTrashScope.valueOf(trashScopeName) }.getOrDefault(UnifiedTrashScope.ALL)
    }

    var showViewPickerSheet by remember { mutableStateOf(false) }
    var subtaskActionTarget by remember { mutableStateOf<SubtaskEntity?>(null) }
    var focusTargetSubtask by remember { mutableStateOf<SubtaskEntity?>(null) }
    val expandedSubtaskTaskIds = prefs.expandedSubtaskTaskIds
    var showListPickerSheet by remember { mutableStateOf(false) }
    var showSortPickerSheet by remember { mutableStateOf(false) }
    var showHomeModulesSheet by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showClearCompletedConfirm by remember { mutableStateOf(false) }
    var showEmptyTrashConfirm by remember { mutableStateOf(false) }
    var permanentDeleteTarget by remember { mutableStateOf<TaskEntity?>(null) }
    var permanentDeleteEventTarget by remember { mutableStateOf<CalendarEventEntity?>(null) }
    var permanentDeleteHabitTarget by remember { mutableStateOf<HabitEntity?>(null) }
    var permanentDeleteCountdownTarget by remember { mutableStateOf<CountdownEntity?>(null) }
    var permanentDeleteCourseTarget by remember { mutableStateOf<CourseEntity?>(null) }

    var multiSelectMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    val hasNonDefaultTaskView = selectedListMode != null ||
        selectedSmartListId != null ||
        smartFilter != TaskSmartFilter.TODAY
    BackHandler(enabled = isActiveTab && (multiSelectMode || activeTag != null || hasNonDefaultTaskView)) {
        when {
            multiSelectMode -> {
                multiSelectMode = false
                selectedIds = emptySet()
            }
            activeTag != null -> {
                vm.setTagFilter(null)
            }
            hasNonDefaultTaskView -> {
                selectedListMode = null
                selectedSmartListId = null
                smartFilterName = TaskSmartFilter.TODAY.name
            }
        }
    }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }
    var showBatchMoveDialog by remember { mutableStateOf(false) }
    var showBatchDateDialog by remember { mutableStateOf(false) }
    var showBatchQuadrantDialog by remember { mutableStateOf(false) }
    var showBatchActionsSheet by remember { mutableStateOf(false) }
    var quickTimeboxTarget by remember { mutableStateOf<TaskEntity?>(null) }
    var taskActionSheetTarget by remember { mutableStateOf<TaskEntity?>(null) }
    var focusLaunchTarget by remember { mutableStateOf<TaskEntity?>(null) }
    var showStreakDetailSheet by remember { mutableStateOf(false) }
    var showMitPickerSheet by remember { mutableStateOf(false) }
    var showOverdueReliefSheet by remember { mutableStateOf(false) }
    var showEveningWindDownSheet by remember { mutableStateOf(false) }
    var showMorningStartSheet by remember { mutableStateOf(false) }
    var showRewardShopSheet by remember { mutableStateOf(false) }
    var showInboxTriageSheet by remember { mutableStateOf(false) }
    var showWeeklyPlanningSheet by remember { mutableStateOf(false) }
    var procrastinationDetoxTarget by remember { mutableStateOf<TaskEntity?>(null) }
    var showNowPickerSheet by remember { mutableStateOf(false) }
    var showBatchAddSheet by remember { mutableStateOf(false) }
    var showNotToDoAddDialog by remember { mutableStateOf(false) }
    var twoMinKillTarget by remember { mutableStateOf<TaskEntity?>(null) }
    var welcomeBackStatus by remember { mutableStateOf<com.example.core.WelcomeBackStatus?>(null) }
    var overloadBannerDismissed by rememberSaveable { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(openMorningStartNonce) {
        if (openMorningStartNonce > 0) {
            smartFilterName = TaskSmartFilter.TODAY.name
            selectedListMode = null
            selectedSmartListId = null
            showMorningStartSheet = true
        }
    }
    LaunchedEffect(openEveningWindDownNonce) {
        if (openEveningWindDownNonce > 0) {
            smartFilterName = TaskSmartFilter.TODAY.name
            selectedListMode = null
            selectedSmartListId = null
            showEveningWindDownSheet = true
        }
    }
    LaunchedEffect(openNowPickerNonce) {
        if (openNowPickerNonce > 0) {
            smartFilterName = TaskSmartFilter.TODAY.name
            selectedListMode = null
            selectedSmartListId = null
            showNowPickerSheet = true
        }
    }
    LaunchedEffect(resetToTodayNonce) {
        if (resetToTodayNonce > 0) {
            smartFilterName = TaskSmartFilter.TODAY.name
            selectedListMode = null
            selectedSmartListId = null
            vm.setTagFilter(null)
        }
    }

    var recurringDeleteTarget by remember { mutableStateOf<TaskEntity?>(null) }

    val isSmartViewActive = selectedListMode == null && selectedSmartListId == null
    val isSmartFilterActive = isSmartViewActive
    val isArchiveView = isSmartViewActive && smartFilter == TaskSmartFilter.ARCHIVED
    val isTrashView = isSmartViewActive && smartFilter == TaskSmartFilter.TRASH
    val isDoneView = isSmartViewActive && smartFilter == TaskSmartFilter.DONE
    val isTodaySmartView = isSmartViewActive && smartFilter == TaskSmartFilter.TODAY
    val canMultiSelectTasks = when {
        isTrashView -> trashScope == UnifiedTrashScope.ALL || trashScope == UnifiedTrashScope.TASKS
        isArchiveView -> archiveScope == UnifiedArchiveScope.ALL || archiveScope == UnifiedArchiveScope.TASKS
        else -> true
    }
    LaunchedEffect(canMultiSelectTasks) {
        if (!canMultiSelectTasks && multiSelectMode) {
            multiSelectMode = false
            selectedIds = emptySet()
            showBatchActionsSheet = false
        }
    }

    val needDayLoad = (!prefs.minimalHomeWorkspace && prefs.homeShowRitualBanners && isTodaySmartView && !multiSelectMode) || showMorningStartSheet
    val needDoneTimeline = !prefs.minimalHomeWorkspace && isTodaySmartView && !multiSelectMode
    val needStreakStrip = !prefs.minimalHomeWorkspace && !isTrashView && !isArchiveView && !multiSelectMode

    val events by vm.events.collectAsStateWithLifecycle()
    val habits by vm.habits.collectAsStateWithLifecycle()
    val habitLogs by vm.habitLogs.collectAsStateWithLifecycle()
    val countdowns by vm.countdowns.collectAsStateWithLifecycle()
    val courses by vm.courses.collectAsStateWithLifecycle()
    val periodTimes by vm.periodTimes.collectAsStateWithLifecycle()
    val busyBlocks by vm.busyBlocks.collectAsStateWithLifecycle()

    val today by vm.currentDate.collectAsStateWithLifecycle()

    val archivedTasksCount = remember(tasks) { tasks.count { it.status == TaskStatus.ARCHIVED } }
    val archivedHabits = remember(habits) {
        habits.filter { !it.isTrashed && it.isArchived }.sortedByDescending { it.archivedAt ?: it.createdAt }
    }
    val totalArchivedCount = archivedTasksCount + archivedHabits.size

    val trashedTasksCount = remember(tasks) { tasks.count { it.status == TaskStatus.TRASHED } }
    val trashedEvents = remember(events) {
        events.filter { it.isTrashed && !com.example.core.TimeboxEventUtil.isTaskTimeboxEvent(it) }
            .sortedByDescending { it.trashedAt ?: it.updatedAt }
    }
    val trashedHabits = remember(habits) {
        habits.filter { it.isTrashed }.sortedByDescending { it.trashedAt ?: it.createdAt }
    }
    val habitLogsByHabit = remember(habitLogs) { habitLogs.groupBy { it.habitId } }
    val trashedCountdowns = remember(countdowns, today) {
        countdowns
            .filter { it.isTrashed }
            .sortedByDescending { it.trashedAt ?: it.createdAt }
            .map { it to CountdownEngine.evaluate(it, today) }
    }
    val trashedCourses = remember(courses) {
        courses.filter { it.isTrashed }.sortedByDescending { it.trashedAt ?: it.id }
    }
    val totalTrashedCount = trashedTasksCount + trashedEvents.size + trashedHabits.size + trashedCountdowns.size + trashedCourses.size

    val subtasksByTask = remember(subtasks) { subtasks.groupBy { it.taskId } }
    val listNameMap = remember(lists) { lists.associate { it.id to it.name } }
    val sectionNameMap = remember(sections) { sections.associate { it.id to it.name } }

    // Today progress metrics for Editorial Hero Card
    val todayIso = remember(today) { today.toIsoString() }
    val todayDeco = remember(today) { LunarCalendar.decorate(today) }
    val tasksById = remember(tasks) { tasks.associateBy { it.id } }
    val subtasksById = remember(subtasks) { subtasks.associateBy { it.id } }
    val streakInfo by vm.disciplineStreak.collectAsStateWithLifecycle()
    val hasSavedReflectionToday = remember(prefs.eveningReflectionsJson, todayIso) {
        MotivationEngine.parseEveningReflection(prefs.eveningReflectionsJson, todayIso) != null
    }
    val mitTaskIdsToday = remember(prefs.dailyMitDateIso, prefs.dailyMitTaskIds, todayIso) {
        if (prefs.dailyMitDateIso == todayIso) prefs.dailyMitTaskIds else emptyList()
    }
    val mitDoneSnapshotsToday = remember(prefs.dailyMitDoneSnapshotsJson, todayIso) {
        com.example.core.CompletedTaskLedger.parseMitDoneSnapshots(prefs.dailyMitDoneSnapshotsJson, todayIso)
    }
    val mitDoneSnapshotIdSet = remember(mitDoneSnapshotsToday) {
        mitDoneSnapshotsToday.map { it.taskId }.toSet()
    }
    val mitItemsToday = remember(mitTaskIdsToday, tasksById, subtasksById, mitDoneSnapshotIdSet) {
        com.example.core.CompletedTaskLedger.resolveMitItems(
            mitIds = mitTaskIdsToday,
            tasksById = tasksById,
            subtasksById = subtasksById,
            doneSnapshotIds = mitDoneSnapshotIdSet
        )
    }
    val mitHighlightTaskIdsToday = remember(mitItemsToday) {
        mitItemsToday.map { it.taskId }.distinct()
    }
    val activeMitTaskIdsToday = remember(mitItemsToday) {
        mitItemsToday.filter { !it.isDone }.map { it.taskId }.distinct()
    }
    val activeMitSubtaskIdsToday = remember(mitItemsToday) {
        mitItemsToday.filter { !it.isDone }.mapNotNull { it.subtaskId }.toSet()
    }
    val deletedDoneMitSnaps = remember(mitDoneSnapshotsToday, mitItemsToday) {
        mitDoneSnapshotsToday.filter { snap -> mitItemsToday.none { it.mitId == snap.taskId } }
    }
    val todayMorningEnergy = remember(prefs.morningEnergyDateIso, prefs.morningEnergyLevel, todayIso) {
        if (prefs.morningEnergyDateIso == todayIso) {
            com.example.core.MorningEnergyLevel.fromCode(prefs.morningEnergyLevel)
        } else null
    }
    val lockedDoneMitItems = remember(mitItemsToday) {
        mitItemsToday.filter { it.isDone }
    }
    val totalMitDoneCount = lockedDoneMitItems.size + deletedDoneMitSnaps.size
    val hasLiveUndoneMit = remember(mitItemsToday) {
        mitItemsToday.any { !it.isDone }
    }
    val isMitAllCleared = remember(hasLiveUndoneMit, totalMitDoneCount, prefs.dailyMitClearedDateIso, todayIso) {
        !hasLiveUndoneMit && (totalMitDoneCount > 0 || prefs.dailyMitClearedDateIso == todayIso)
    }
    val toggleMitItem: (com.example.core.TodayMitItem) -> Unit = { item ->
        val subId = item.subtaskId
        if (subId != null) {
            val sub = subtasksById[subId]
            if (sub != null) {
                vm.toggleSubtaskCompletion(sub)
            }
        } else {
            vm.toggleTaskCompletion(item.taskId)
        }
    }
    val openMitItem: (com.example.core.TodayMitItem) -> Unit = { item ->
        val subId = item.subtaskId
        if (subId != null) {
            onOpenSubtaskEditor(subId)
        } else {
            onOpenTaskEditor(item.taskId)
        }
    }
    val microStartMitItem: (com.example.core.TodayMitItem) -> Unit = { item ->
        val focusTaskId = item.subtaskId?.let { com.example.core.FocusGoalFilter.encodeSubtaskFocusId(it) } ?: item.taskId
        val displayTitle = if (item.isSubtask && !item.parentTitle.isNullOrBlank()) {
            "${item.title.ifBlank { "今日焦点" }} · ${item.parentTitle}"
        } else {
            item.title.ifBlank { "今日焦点" }
        }
        onStartFocusForTask(
            TaskFocusLaunchRequest(
                taskId = focusTaskId,
                taskTitle = displayTitle,
                mode = TaskFocusLaunchMode.MICRO_5_MIN,
                countdownMinutes = 5
            )
        )
    }
    // Defensive backfill: if completed MIT items exist today without persisted snapshots, persist them now
    LaunchedEffect(mitItemsToday, mitDoneSnapshotsToday, todayIso, prefs.dailyMitClearedDateIso) {
        val doneLive = mitItemsToday.filter { it.isDone }
        val snapIds = mitDoneSnapshotsToday.map { it.taskId }.toSet()
        val missingSnaps = doneLive.filter { it.mitId !in snapIds }
        val shouldMarkCleared = !hasLiveUndoneMit &&
            (doneLive.isNotEmpty() || deletedDoneMitSnaps.isNotEmpty()) &&
            prefs.dailyMitClearedDateIso != todayIso
        if (missingSnaps.isNotEmpty() || shouldMarkCleared) {
            vm.prefs.recordDailyMitDoneSnapshots(
                dateIso = todayIso,
                doneItems = doneLive.map { it.mitId to it.title },
                markAllCleared = !hasLiveUndoneMit && (doneLive.isNotEmpty() || deletedDoneMitSnaps.isNotEmpty())
            )
        }
    }
    val isTodayFocusConfirmed = mitItemsToday.isNotEmpty() ||
        deletedDoneMitSnaps.isNotEmpty() ||
        prefs.dailyMitClearedDateIso == todayIso ||
        todayMorningEnergy != null
    val showMorningStartBanner = remember(
        prefs.morningEnergyDateIso,
        prefs.morningStartDismissedDateIso,
        mitItemsToday,
        deletedDoneMitSnaps,
        prefs.dailyMitClearedDateIso,
        todayIso
    ) {
        prefs.morningEnergyDateIso != todayIso &&
            prefs.morningStartDismissedDateIso != todayIso &&
            mitItemsToday.isEmpty() &&
            deletedDoneMitSnaps.isEmpty() &&
            prefs.dailyMitClearedDateIso != todayIso
    }
    val dayLoadInput = remember(needDayLoad, events, courses, periodTimes, busyBlocks, prefs.semesterStartDateIso, prefs.dailyRoutineJson, today, todayIso) {
        HomeDayLoadInput(
            needDayLoad = needDayLoad,
            events = events,
            courses = courses,
            periodTimes = periodTimes,
            busyBlocks = busyBlocks,
            semesterStartDateIso = prefs.semesterStartDateIso,
            dailyRoutineJson = prefs.dailyRoutineJson,
            today = today,
            todayIso = todayIso
        )
    }
    val todayDayLoad by produceState(
        initialValue = com.example.core.DayLoadEstimate(0, 0, 0, 0, ""),
        key1 = dayLoadInput
    ) {
        value = if (!dayLoadInput.needDayLoad) {
            com.example.core.DayLoadEstimate(0, 0, 0, 0, "")
        } else {
            withContext(Dispatchers.Default) {
                val todayEvents = dayLoadInput.events.filter { ev ->
                    !ev.isTrashed &&
                        !com.example.core.TimeboxEventUtil.isTaskTimeboxEvent(ev) &&
                        RecurrenceEngine.resolveEventOccurrenceOnDate(
                            startTime = ev.startTime,
                            endTime = ev.endTime,
                            isAllDay = ev.isAllDay,
                            recurrenceRule = ev.recurrenceRule,
                            exceptionDatesCsv = ev.exceptionDatesCsv,
                            targetDate = dayLoadInput.today
                        ) != null
                }
                val todayBusy = dayLoadInput.busyBlocks.filter { it.dateIso == dayLoadInput.todayIso }
                val todayCourses = CourseScheduleEngine.coursesForDate(
                    dayLoadInput.courses,
                    dayLoadInput.semesterStartDateIso,
                    dayLoadInput.today
                ).second
                com.example.core.MotivationAdvancedEngine.estimateDayLoad(
                    events = todayEvents,
                    coursesToday = todayCourses,
                    periodTimes = dayLoadInput.periodTimes,
                    busyBlocks = todayBusy,
                    targetDate = dayLoadInput.today,
                    dailyRoutineJson = dayLoadInput.dailyRoutineJson
                )
            }
        }
    }
    val rewardWallet by vm.rewardWallet.collectAsStateWithLifecycle()
    val allNotToDoRules = remember(prefs.notToDoJson) {
        com.example.core.DisciplinePlusEngine.parseNotToDoRules(prefs.notToDoJson)
    }
    val todayNotToDoRules = remember(allNotToDoRules, todayIso) {
        allNotToDoRules.filter { it.dateIso == todayIso }
    }
    val yesterdayIso = remember(today) { today.plusDays(-1).toIsoString() }
    val yesterdayNotToDoRules = remember(allNotToDoRules, yesterdayIso) {
        allNotToDoRules.filter { it.dateIso == yesterdayIso }
    }
    val activeDominoToday = remember(
        prefs.nextMorningDominoDateIso,
        prefs.nextMorningDominoTaskId,
        prefs.nextMorningDominoTitle,
        prefs.nextMorningDominoFirstStep,
        tasksById,
        todayIso
    ) {
        if (prefs.nextMorningDominoDateIso == todayIso && prefs.nextMorningDominoTitle.isNotBlank()) {
            val linkedId = prefs.nextMorningDominoTaskId
            if (linkedId > 0L) {
                val linked = tasksById[linkedId]
                if (linked != null && !linked.isNote && linked.status == TaskStatus.TODO) {
                    com.example.core.NextMorningDomino(
                        dateIso = todayIso,
                        taskId = linkedId,
                        title = linked.title.ifBlank { prefs.nextMorningDominoTitle },
                        firstStep = prefs.nextMorningDominoFirstStep
                    )
                } else null
            } else {
                com.example.core.NextMorningDomino(
                    dateIso = todayIso,
                    taskId = 0L,
                    title = prefs.nextMorningDominoTitle,
                    firstStep = prefs.nextMorningDominoFirstStep
                )
            }
        } else null
    }
    LaunchedEffect(prefs.nextMorningDominoDateIso, prefs.nextMorningDominoTaskId, tasksById, todayIso) {
        val linkedId = prefs.nextMorningDominoTaskId
        if (prefs.nextMorningDominoDateIso == todayIso && linkedId > 0L && tasksById.isNotEmpty()) {
            val linked = tasksById[linkedId]
            if (linked == null || linked.isNote || linked.status != TaskStatus.TODO) {
                vm.prefs.clearNextMorningDomino()
            }
        }
    }
    val equippedSeal = remember(prefs.equippedSealId) {
        com.example.core.DisciplinePlusEngine.findSealById(prefs.equippedSealId)
    }
    LaunchedEffect(
        prefs.onboardingCompleted,
        todayIso,
        prefs.lastActiveDateIso,
        prefs.welcomeBackDismissedDateIso,
        tasksReady
    ) {
        if (!prefs.onboardingCompleted) return@LaunchedEffect
        if (prefs.lastActiveDateIso.isBlank()) {
            vm.prefs.recordActiveDate(todayIso)
            return@LaunchedEffect
        }
        if (!tasksReady) return@LaunchedEffect
        val eval = com.example.core.DisciplinePlusEngine.evaluateWelcomeBack(
            lastActiveDateIso = prefs.lastActiveDateIso,
            welcomeBackDismissedDateIso = prefs.welcomeBackDismissedDateIso,
            tasks = tasks,
            today = today
        )
        if (eval != null) {
            welcomeBackStatus = eval
        } else if (prefs.lastActiveDateIso != todayIso) {
            vm.prefs.recordActiveDate(todayIso)
        }
    }
    val estimatedPomosMap = remember(prefs.taskEstimatedPomodorosJson) {
        com.example.core.MotivationAdvancedEngine.parseTaskEstimatedPomodoros(prefs.taskEstimatedPomodorosJson)
    }
    val dayPlanRealism = remember(
        needDayLoad, tasks, activeMitTaskIdsToday, estimatedPomosMap,
        prefs.focusPomodoroMinutes, todayDayLoad, today
    ) {
        if (!needDayLoad) {
            com.example.core.DayPlanRealismInfo(false, 0, 0, 0, emptyList(), "")
        } else {
            com.example.core.MomentumProEngine.computeDayPlanRealism(
                tasks = tasks,
                mitIdsToday = activeMitTaskIdsToday,
                estimatedPomos = estimatedPomosMap,
                pomodoroMinutes = prefs.focusPomodoroMinutes,
                dayLoad = todayDayLoad,
                today = today
            )
        }
    }
    val rewardShopItems = remember(prefs.rewardShopItemsJson) {
        com.example.core.MotivationAdvancedEngine.parseRewardShopItems(prefs.rewardShopItemsJson)
    }
    val postponeCountMap = remember(prefs.taskPostponeCountsJson) {
        com.example.core.RetentionAndRitualEngine.parseTaskPostponeCounts(prefs.taskPostponeCountsJson)
    }
    val currentWeekIso = remember(today, prefs.weekStartDay) {
        com.example.core.RetentionAndRitualEngine.currentWeekIso(today, prefs.weekStartDay)
    }
    val weekStartYmd = remember(today, prefs.weekStartDay) {
        DateTimeUtil.startOfWeek(today, prefs.weekStartDay)
    }
    val weekRangeLabel = remember(weekStartYmd) {
        val end = weekStartYmd.plusDays(6)
        "${weekStartYmd.month}/${weekStartYmd.day}–${end.month}/${end.day}"
    }
    val weeklyBig3 = remember(prefs.weeklyPlanWeekIso, prefs.weeklyBig3Json, currentWeekIso) {
        com.example.core.RetentionAndRitualEngine.parseWeeklyBig3(
            storedWeekIso = prefs.weeklyPlanWeekIso,
            json = prefs.weeklyBig3Json,
            currentWeekIso = currentWeekIso
        )
    }
    val doneTimelineInput = remember(
        needDoneTimeline, today, tasks, completedTaskRecords, focusSessions, habits, habitLogs,
        prefs.unplannedWinsJson, prefs.notToDoJson
    ) {
        HomeDoneTimelineInput(
            needDoneTimeline = needDoneTimeline,
            today = today,
            tasks = tasks,
            completedTaskRecords = completedTaskRecords,
            focusSessions = focusSessions,
            habits = habits,
            habitLogs = habitLogs,
            unplannedWinsJson = prefs.unplannedWinsJson,
            notToDoJson = prefs.notToDoJson
        )
    }
    val todayDoneTimeline by produceState(
        initialValue = emptyList<com.example.core.DoneListEntry>(),
        key1 = doneTimelineInput
    ) {
        value = if (!doneTimelineInput.needDoneTimeline) {
            emptyList()
        } else {
            withContext(Dispatchers.Default) {
                com.example.core.RetentionAndRitualEngine.buildTodayDoneTimeline(
                    today = doneTimelineInput.today,
                    tasks = doneTimelineInput.tasks,
                    focusSessions = doneTimelineInput.focusSessions,
                    habits = doneTimelineInput.habits,
                    habitLogs = doneTimelineInput.habitLogs,
                    unplannedWinsJson = doneTimelineInput.unplannedWinsJson,
                    completedRecords = doneTimelineInput.completedTaskRecords,
                    notToDoJson = doneTimelineInput.notToDoJson
                )
            }
        }
    }
    val inboxTodoTasks = remember(tasks, lists) {
        val defaultListId = lists.firstOrNull { it.isDefault }?.id
        tasks.filter {
            !it.isNote && it.status == TaskStatus.TODO && (it.listId == null || it.listId == defaultListId) && it.dueAt == null
        }.sortedByDescending { it.createdAt }
    }
    val goalTractionInfo by vm.goalTractionInfo.collectAsStateWithLifecycle()
    val prereqMap = remember(prefs.taskPrerequisitesJson) {
        com.example.core.TaskDependencyEngine.parsePrerequisites(prefs.taskPrerequisitesJson)
    }
    val completedRecordIds = remember(completedTaskRecords) {
        com.example.core.TaskDependencyEngine.extractCompletedRecordIds(completedTaskRecords)
    }
    val prereqInput = remember(tasksById, subtasks, subtasksById, prereqMap, completedRecordIds, today) {
        HomePrereqInput(
            tasksById = tasksById,
            subtasks = subtasks,
            subtasksById = subtasksById,
            prereqMap = prereqMap,
            completedRecordIds = completedRecordIds,
            today = today
        )
    }
    val prereqMetrics by produceState(
        initialValue = HomePrereqMetrics(),
        key1 = prereqInput
    ) {
        value = if (prereqInput.prereqMap.isEmpty()) {
            HomePrereqMetrics()
        } else {
            withContext(Dispatchers.Default) {
                val pMap = prereqInput.prereqMap
                val tById = prereqInput.tasksById
                val sById = prereqInput.subtasksById
                val compIds = prereqInput.completedRecordIds
                val d = prereqInput.today

                val taskBlocking = pMap.keys.filter { it > 0L }.associateWith { tid ->
                    com.example.core.TaskDependencyEngine.blockingPrerequisitesForNode(
                        nodeId = tid,
                        tasksById = tById,
                        subtasksById = sById,
                        prerequisitesMap = pMap,
                        completedRecordIds = compIds,
                        today = d
                    ).map { it.displayTitle }
                }.filterValues { it.isNotEmpty() }

                val subBlocking = HashMap<Long, List<String>>()
                prereqInput.subtasks.forEach { sub ->
                    if (!sub.isDone) {
                        val encId = FocusGoalFilter.encodeSubtaskFocusId(sub.id)
                        if (pMap.containsKey(encId) || pMap.containsKey(sub.taskId)) {
                            val blocking = com.example.core.TaskDependencyEngine.blockingPrerequisitesForNode(
                                nodeId = encId,
                                tasksById = tById,
                                subtasksById = sById,
                                prerequisitesMap = pMap,
                                completedRecordIds = compIds,
                                today = d
                            )
                            if (blocking.isNotEmpty()) {
                                subBlocking[sub.id] = blocking.map { it.displayTitle }
                            }
                        }
                    }
                }

                val counts = HashMap<Long, Int>()
                pMap.forEach { (depId, prereqs) ->
                    val depActive = if (depId > 0L) {
                        val dep = tById[depId]
                        dep != null && !dep.isNote && dep.status == TaskStatus.TODO
                    } else {
                        val subId = FocusGoalFilter.decodeSubtaskId(depId)
                        val sub = subId?.let { sById[it] }
                        val parent = sub?.let { tById[it.taskId] }
                        sub != null && !sub.isDone && parent != null && !parent.isNote && (parent.status == TaskStatus.TODO || parent.status == TaskStatus.DONE)
                    }
                    if (depActive) {
                        prereqs.forEach { pid -> counts[pid] = (counts[pid] ?: 0) + 1 }
                    }
                }

                HomePrereqMetrics(
                    blockingPrereqTitlesByTask = taskBlocking,
                    blockingPrereqTitlesBySubtask = subBlocking,
                    unlocksCountByNode = counts
                )
            }
        }
    }
    val blockingPrereqTitlesByTask = prereqMetrics.blockingPrereqTitlesByTask
    val blockingPrereqTitlesBySubtask = prereqMetrics.blockingPrereqTitlesBySubtask
    val lockedTaskIds = remember(blockingPrereqTitlesByTask) { blockingPrereqTitlesByTask.keys }
    val unlocksCountByNode = prereqMetrics.unlocksCountByNode
    val unlocksCountByTask = remember(unlocksCountByNode) {
        unlocksCountByNode.filterKeys { it > 0L }
    }
    val unlocksCountBySubtask = remember(unlocksCountByNode) {
        val map = HashMap<Long, Int>()
        unlocksCountByNode.forEach { (nid, cnt) ->
            val subId = FocusGoalFilter.decodeSubtaskId(nid)
            if (subId != null) map[subId] = cnt
        }
        map
    }
    var minuteTickMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(isActiveTab) {
        if (!isActiveTab) return@LaunchedEffect
        minuteTickMillis = System.currentTimeMillis()
        while (true) {
            val now = System.currentTimeMillis()
            val delayMs = (60_000L - (now % 60_000L) + 200L).coerceIn(1_000L, 60_500L)
            delay(delayMs)
            minuteTickMillis = System.currentTimeMillis()
        }
    }
    val completedPomosByTask = remember(focusSessions, subtasksById) {
        val counts = HashMap<Long, Int>()
        for (s in focusSessions) {
            if (!s.completed || s.effectiveSeconds < FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS) continue
            val rawId = s.taskId ?: continue
            val resolvedTaskId = FocusGoalFilter.decodeSubtaskId(rawId)
                ?.let { subId -> subtasksById[subId]?.taskId }
                ?: rawId
            if (resolvedTaskId > 0L) {
                counts[resolvedTaskId] = (counts[resolvedTaskId] ?: 0) + 1
            }
        }
        counts
    }
    val overdueTodoTasks = remember(tasks, today, minuteTickMillis) {
        val nowMs = maxOf(minuteTickMillis, System.currentTimeMillis())
        tasks.filter { !it.isNote && TaskScheduleEngine.isTaskOverdue(it, today, nowMs) }
    }
    val completedTasksForLedger = remember(tasks) {
        tasks.filter { !it.isNote && (it.status == TaskStatus.DONE || it.completedAt != null) }
    }
    val completedTodayCount = remember(completedTasksForLedger, completedTaskRecords, today) {
        val todayEnd = today.toEndOfDayMillis()
        val todayStart = today.toStartOfDayMillis()
        val overriddenIds = HashSet<Long>(completedTasksForLedger.size * 2)
        var count = 0
        for (t in completedTasksForLedger) {
            val doneAt = t.completedAt ?: continue
            overriddenIds.add(t.id)
            if (doneAt in todayStart..todayEnd) count++
        }
        val countedRecordIds = HashSet<Long>()
        for (rec in completedTaskRecords) {
            if (com.example.core.CompletedTaskLedger.isRecurringSubtaskOccurrenceRecordId(rec.taskId)) continue
            if (rec.completedAt !in todayStart..todayEnd) continue
            if (rec.taskId in overriddenIds) continue
            if (countedRecordIds.add(rec.taskId)) count++
        }
        count
    }
    val remainingTodayCount = remember(tasks, today) {
        val todayEnd = today.toEndOfDayMillis()
        tasks.count {
            !it.isNote && it.status == TaskStatus.TODO && it.dueAt != null && it.dueAt <= todayEnd
        }
    }
    val todaySummary = remember(completedTodayCount, remainingTodayCount) {
        val denom = (completedTodayCount + remainingTodayCount).coerceAtLeast(1)
        val ratio = if (completedTodayCount == 0 && remainingTodayCount == 0) 0f else completedTodayCount.toFloat() / denom.toFloat()
        Triple(completedTodayCount, remainingTodayCount, ratio)
    }

    val filteredTasks by remember(
        tasks, subtasksByTask, today, minuteTickMillis, smartFilter, selectedListMode, selectedSmartListId, smartLists, activeTag, prefs.taskSortOrder, prefs.taskSortAscending
    ) {
        derivedStateOf {
            val todayStart = today.toStartOfDayMillis()
            val todayEnd = today.toEndOfDayMillis()
            val nowMs = maxOf(minuteTickMillis, System.currentTimeMillis())
            val tomorrowDate = today.plusDays(1)
            val next7End = today.plusDays(6).toEndOfDayMillis()

            val needTagMap = (selectedSmartListId != null &&
                smartLists.firstOrNull { it.id == selectedSmartListId }?.let {
                    ShichengRepository.normalizeSmartListTag(it.tagContains).isNotBlank()
                } == true) ||
                !activeTag.isNullOrBlank()
            val parsedTagsByTaskId = if (needTagMap) {
                tasks.associate { it.id to ShichengRepository.parseTagNames(it.tagsCsv) }
            } else {
                emptyMap()
            }
            val parsedSubtaskTagsByTaskId = if (needTagMap) {
                subtasksByTask.mapValues { (_, subs) ->
                    subs.flatMap { ShichengRepository.parseTagNames(it.tagsCsv) }.distinct()
                }
            } else {
                emptyMap()
            }

            val base = when {
                selectedSmartListId != null -> {
                    val sl = smartLists.firstOrNull { it.id == selectedSmartListId }
                    if (sl == null) emptyList() else tasks.filter { t ->
                        ShichengRepository.matchesSmartList(
                            task = t,
                            smartList = sl,
                            parsedTaskTags = parsedTagsByTaskId[t.id].orEmpty(),
                            today = today,
                            todayStart = todayStart,
                            todayEnd = todayEnd,
                            next7End = next7End,
                            nowMs = nowMs,
                            parsedSubtaskTags = if (t.isNote) emptyList() else parsedSubtaskTagsByTaskId[t.id].orEmpty()
                        )
                    }
                }
                selectedListMode == -1L -> tasks.filter { it.listId == null && it.status == TaskStatus.TODO }
                selectedListMode != null && selectedListMode != -2L -> tasks.filter { it.listId == selectedListMode && it.status == TaskStatus.TODO }
                else -> when (smartFilter) {
                    TaskSmartFilter.TODAY -> tasks.filter {
                        it.status == TaskStatus.TODO && it.dueAt != null
                    }
                    TaskSmartFilter.TOMORROW -> tasks.filter {
                        TaskScheduleEngine.isActiveOnTargetFutureDate(it, tomorrowDate)
                    }
                    TaskSmartFilter.NEXT_7_DAYS -> tasks.filter {
                        it.status == TaskStatus.TODO && it.dueAt != null
                    }
                    TaskSmartFilter.ALL -> tasks.filter { it.status == TaskStatus.TODO }
                    TaskSmartFilter.DONE -> tasks.filter { it.status == TaskStatus.DONE }
                    TaskSmartFilter.ARCHIVED -> tasks.filter { it.status == TaskStatus.ARCHIVED }
                    TaskSmartFilter.TRASH -> tasks.filter { it.status == TaskStatus.TRASHED }
                }
            }

            val tagFiltered = if (!activeTag.isNullOrBlank()) {
                base.filter { task ->
                    activeTag in parsedTagsByTaskId[task.id].orEmpty() ||
                        (!task.isNote && activeTag in parsedSubtaskTagsByTaskId[task.id].orEmpty())
                }
            } else base

            if (isTrashView) {
                when (prefs.taskSortOrder) {
                    TaskSortOrder.CREATED_AT -> TaskScheduleEngine.sortTasks(tagFiltered, TaskSortOrder.CREATED_AT, prefs.taskSortAscending)
                    TaskSortOrder.UPDATED_AT -> TaskScheduleEngine.sortTasks(tagFiltered, TaskSortOrder.UPDATED_AT, prefs.taskSortAscending)
                    else -> tagFiltered.sortedByDescending { it.updatedAt }
                }
            } else {
                TaskScheduleEngine.sortTasks(tagFiltered, prefs.taskSortOrder, prefs.taskSortAscending)
            }
        }
    }

    val currentViewTitle = remember(smartFilter, selectedListMode, selectedSmartListId, lists, smartLists) {
        when {
            selectedSmartListId != null -> smartLists.firstOrNull { it.id == selectedSmartListId }?.name ?: "智能清单"
            selectedListMode == -1L -> "收集箱"
            selectedListMode != null && selectedListMode != -2L -> listNameMap[selectedListMode] ?: "清单"
            else -> smartFilter.label
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            AnimatedContent(
                targetState = multiSelectMode,
                transitionSpec = { ShichengMotion.sharedAxisY(forward = targetState, slideFraction = 0.25f) },
                label = "tasks_topbar_mode"
            ) { isMulti ->
                if (isMulti) {
                TopAppBar(
                    expandedHeight = 52.dp,
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = { Text("已选 ${selectedIds.size} 项", fontWeight = FontWeight.SemiBold) },
                    navigationIcon = {
                        IconButton(onClick = {
                            multiSelectMode = false
                            selectedIds = emptySet()
                            showBatchActionsSheet = false
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "退出多选")
                        }
                    },
                    actions = {
                        val selectableTasks = if (canMultiSelectTasks) filteredTasks else emptyList()
                        TextButton(onClick = {
                            val allIds = selectableTasks.map { it.id }.toSet()
                            selectedIds = if (selectedIds.size == allIds.size && allIds.isNotEmpty()) emptySet() else allIds
                        }) {
                            Text(if (selectedIds.size == selectableTasks.size && selectableTasks.isNotEmpty()) "全不选" else "全选")
                        }
                        FilledTonalButton(
                            enabled = selectedIds.isNotEmpty(),
                            onClick = { showBatchActionsSheet = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(34.dp)
                                .padding(end = 8.dp)
                                .testTag("batch_actions_sheet_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("批量操作", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        }
                    }
                )
            } else {
                TopAppBar(
                    expandedHeight = 56.dp,
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    scope.launch {
                                        val next = !prefs.minimalHomeWorkspace
                                        vm.prefs.setMinimalHomeWorkspace(next)
                                        vm.showMessage(if (next) "已切换至极简心流模式" else "已切回完整工作台")
                                    }
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("tasks_minimal_mode_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        Brush.linearGradient(
                                            if (prefs.minimalHomeWorkspace) {
                                                listOf(BrandTeal, BrandTealDark)
                                            } else {
                                                listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)
                                            }
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (prefs.minimalHomeWorkspace) Icons.Default.SelfImprovement else Icons.Default.Check,
                                    contentDescription = if (prefs.minimalHomeWorkspace) "切回完整工作台" else "切换极简心流模式",
                                    tint = Color.White,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Column {
                                val topCount = when {
                                    isTrashView -> when (trashScope) {
                                        UnifiedTrashScope.ALL -> totalTrashedCount
                                        UnifiedTrashScope.TASKS -> filteredTasks.size
                                        UnifiedTrashScope.EVENTS -> trashedEvents.size
                                        UnifiedTrashScope.HABITS -> trashedHabits.size
                                        UnifiedTrashScope.COUNTDOWNS -> trashedCountdowns.size
                                        UnifiedTrashScope.COURSES -> trashedCourses.size
                                    }
                                    isArchiveView -> when (archiveScope) {
                                        UnifiedArchiveScope.ALL -> filteredTasks.size + archivedHabits.size
                                        UnifiedArchiveScope.TASKS -> filteredTasks.size
                                        UnifiedArchiveScope.HABITS -> archivedHabits.size
                                    }
                                    else -> filteredTasks.size
                                }
                                Text(
                                    text = if (prefs.minimalHomeWorkspace) "极简心流" else "拾程",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$currentViewTitle · $topCount 项",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    actions = {
                        if (!prefs.minimalHomeWorkspace) {
                            IconButton(
                                onClick = { showNowPickerSheet = true },
                                modifier = Modifier
                                    .testTag("tasks_now_picker_button")
                            ) {
                                Icon(
                                    Icons.Default.Explore,
                                    contentDescription = "现在做什么",
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            IconButton(
                                onClick = onOpenSearch,
                                modifier = Modifier
                                    .testTag("tasks_search_button")
                            ) {
                                Icon(
                                    Icons.Default.Search,
                                    contentDescription = "全局搜索",
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            IconButton(
                                onClick = onOpenNotifications,
                                modifier = Modifier
                                    .testTag("tasks_notifications_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (unreadCount > 0) {
                                            Badge { Text(if (unreadCount > 99) "99+" else "$unreadCount") }
                                        }
                                    }
                                ) {
                                    Icon(
                                        Icons.Outlined.Notifications,
                                        contentDescription = "通知中心",
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Box {
                                IconButton(
                                    onClick = { showMoreMenu = true },
                                    modifier = Modifier
                                        .testTag("tasks_more_button")
                                ) {
                                    Icon(
                                        Icons.Default.MoreVert,
                                        contentDescription = "更多功能",
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text("批量多选") },
                                        leadingIcon = { Icon(Icons.Default.Checklist, contentDescription = null, tint = BrandIndigo) },
                                        onClick = {
                                            showMoreMenu = false
                                            if (!canMultiSelectTasks) {
                                                vm.showMessage("当前分页非任务列表，请切回「全部」或「任务」分页进行多选")
                                            } else if (filteredTasks.isEmpty()) {
                                                vm.showMessage("当前列表暂无可多选的任务")
                                            } else {
                                                multiSelectMode = true
                                                selectedIds = emptySet()
                                            }
                                        },
                                        modifier = Modifier.testTag("tasks_multiselect_menu_item")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("脑暴批量录入任务") },
                                        leadingIcon = { Icon(Icons.Default.PlaylistAdd, contentDescription = null, tint = BrandIndigo) },
                                        onClick = { showMoreMenu = false; showBatchAddSheet = true },
                                        modifier = Modifier.testTag("tasks_batch_add_menu_item")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("自定义首页与手势") },
                                        leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null, tint = BrandIndigo) },
                                        onClick = { showMoreMenu = false; showHomeModulesSheet = true },
                                        modifier = Modifier.testTag("tasks_home_modules_menu_item")
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("清单管理") },
                                        leadingIcon = { Icon(Icons.Default.ListAlt, contentDescription = null) },
                                        onClick = { showMoreMenu = false; onOpenListManage() }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("智能清单") },
                                        leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) },
                                        onClick = { showMoreMenu = false; onOpenSmartLists() }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("标签管理") },
                                        leadingIcon = { Icon(Icons.Default.Label, contentDescription = null) },
                                        onClick = { showMoreMenu = false; onOpenTags() }
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text(if (totalArchivedCount > 0) "统一归档 ($totalArchivedCount)" else "统一归档") },
                                        leadingIcon = { Icon(Icons.Default.Archive, contentDescription = null) },
                                        onClick = {
                                            showMoreMenu = false
                                            selectedListMode = null
                                            selectedSmartListId = null
                                            smartFilterName = TaskSmartFilter.ARCHIVED.name
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (totalTrashedCount > 0) "统一回收站 ($totalTrashedCount)" else "统一回收站") },
                                        leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null) },
                                        onClick = {
                                            showMoreMenu = false
                                            selectedListMode = null
                                            selectedSmartListId = null
                                            smartFilterName = TaskSmartFilter.TRASH.name
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("清理已完成非重复任务") },
                                        leadingIcon = { Icon(Icons.Default.CleaningServices, contentDescription = null) },
                                        onClick = { showMoreMenu = false; showClearCompletedConfirm = true }
                                    )
                                }
                            }
                        }
                    }
                )
                }
            }
        },
        floatingActionButton = {
            AnimatedVisibility(
                visible = !multiSelectMode,
                enter = scaleIn(
                    initialScale = 0.78f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
                ) + fadeIn(tween(200)),
                exit = scaleOut(targetScale = 0.78f, animationSpec = tween(160)) + fadeOut(tween(150))
            ) {
                val fabHaptic = LocalHapticFeedback.current
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .size(56.dp)
                        .pressScale()
                        .clip(RoundedCornerShape(16.dp))
                        .combinedClickable(
                            onClick = {
                                val targetListArg = selectedListMode?.takeIf { it == -1L || it > 0L }
                                onCreateTaskInList(targetListArg)
                            },
                            onLongClick = {
                                fabHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                showBatchAddSheet = true
                            }
                        )
                        .testTag("tasks_fab_add")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Add, contentDescription = "新建任务（长按可多行批量录入）")
                    }
                }
            }
        }
    ) { innerPadding ->
        val taskListState = rememberLazyListState()
        val density = LocalDensity.current
        var draggingTaskId by remember { mutableStateOf<Long?>(null) }
        var draggingTaskDeltaY by remember { mutableFloatStateOf(0f) }
        var manualTaskOrder by remember { mutableStateOf<List<TaskEntity>>(emptyList()) }
        LaunchedEffect(filteredTasks, prefs.taskSortOrder) {
            if (draggingTaskId == null && prefs.taskSortOrder == TaskSortOrder.MANUAL) {
                manualTaskOrder = filteredTasks
            }
        }
        LazyColumn(
            state = taskListState,
            userScrollEnabled = draggingTaskId == null,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Notification permission banner (only emitted when visible so it adds zero ghost top spacing)
            if (!perms.hasNotificationPermission && !prefs.notificationBannerDismissed) {
                item(key = "perm_banner") {
                    EditorialSurfaceCard(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                        borderColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.3f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.NotificationsOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "开启通知权限后，任务与习惯提醒才能准时送达",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onRequestNotificationPermission) { Text("授权") }
                            IconButton(
                                onClick = { scope.launch { vm.prefs.setNotificationBannerDismissed(true) } }
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "暂不提示", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            if (!prefs.minimalHomeWorkspace) {
                // Editorial Today Hero Banner Card
                if (prefs.homeShowHeroCard) {
                    item(key = "hero_banner") {
                        TodayEditorialHeroCard(
                            todayLabel = "${today.month}月${today.day}日 · ${DateTimeUtil.weekdayFullCn(today.dayOfWeekIso())}",
                            lunarLabel = listOfNotNull(
                                todayDeco.lunar?.fullLabel(),
                                todayDeco.highlightTags().joinToString(" · ").takeIf { it.isNotEmpty() }
                            ).joinToString(" · "),
                            completedCount = todaySummary.first,
                            remainingCount = todaySummary.second,
                            progress = todaySummary.third,
                            isActiveTab = isActiveTab,
                            onOpenStats = onOpenStats
                        )
                    }
                }

                // Pinned Countdown Goal Traction Strip
                if (prefs.homeShowGoalBanner && goalTractionInfo != null) {
                    item(key = "goal_traction_banner") {
                        GoalTractionBanner(
                            info = goalTractionInfo!!,
                            onClick = onOpenCountdownTab
                        )
                    }
                }

                // Clean 4-Tile Quick Workspace Row (replaces cluttered AssistChip wall)
                if (prefs.homeShowQuickTools) {
                    item(key = "quick_tools") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            QuickToolTile(
                                label = "四象限",
                                icon = Icons.Default.GridView,
                                tint = BrandIndigo,
                                onClick = onOpenQuadrant,
                                modifier = Modifier.weight(1f).testTag("tasks_quadrant_button")
                            )
                            QuickToolTile(
                                label = "看板",
                                icon = Icons.Default.ViewKanban,
                                tint = BrandTeal,
                                onClick = onOpenKanban,
                                modifier = Modifier.weight(1f)
                            )
                            QuickToolTile(
                                label = "模板",
                                icon = Icons.Default.ContentCopy,
                                tint = BrandAmber,
                                onClick = onOpenTemplates,
                                modifier = Modifier.weight(1f)
                            )
                            QuickToolTile(
                                label = "课程表",
                                icon = Icons.Default.School,
                                tint = Color(0xFF7C3AED),
                                onClick = onOpenCourses,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Compact 3-button selector bar (Smart View / List / Sort) replacing 3 bulky chip rows
            item(key = "filters_strip") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val viewBtnLabel = if (isSmartViewActive) smartFilter.label else "视图"
                    val listBtnLabel = when {
                        selectedSmartListId != null -> smartLists.firstOrNull { it.id == selectedSmartListId }?.name ?: "智能清单"
                        selectedListMode == -1L -> "收集箱"
                        selectedListMode != null && selectedListMode != -2L -> listNameMap[selectedListMode] ?: "清单"
                        else -> "清单"
                    }
                    val dirGlyph = when {
                        prefs.taskSortOrder == TaskSortOrder.MANUAL -> ""
                        prefs.taskSortOrder == TaskSortOrder.DUE_DATE -> if (prefs.taskSortAscending) "↓" else "↑"
                        else -> if (prefs.taskSortAscending) "↑" else "↓"
                    }
                    val sortBtnLabel = "${prefs.taskSortOrder.shortLabel}$dirGlyph"

                    TasksThreeControlBar(
                        viewLabel = viewBtnLabel,
                        viewHighlighted = isSmartViewActive,
                        listLabel = listBtnLabel,
                        listHighlighted = selectedSmartListId != null || (selectedListMode != null && selectedListMode != -2L),
                        sortLabel = sortBtnLabel,
                        sortEnabled = !isTrashView,
                        onOpenViewSheet = { showViewPickerSheet = true },
                        onOpenListSheet = { showListPickerSheet = true },
                        onOpenSortSheet = { showSortPickerSheet = true }
                    )

                    if (!activeTag.isNullOrBlank()) {
                        InputChip(
                            selected = true,
                            onClick = { vm.setTagFilter(null) },
                            label = { Text("#$activeTag") },
                            border = null,
                            trailingIcon = { Icon(Icons.Default.Close, contentDescription = "清除标签筛选", modifier = Modifier.size(16.dp)) }
                        )
                    }

                    if (isArchiveView) {
                        UnifiedArchiveScopeBar(
                            selected = archiveScope,
                            taskCount = filteredTasks.size,
                            habitCount = archivedHabits.size,
                            onSelect = {
                                archiveScopeName = it.name
                                multiSelectMode = false
                                selectedIds = emptySet()
                            }
                        )
                    }

                    if (isTrashView) {
                        UnifiedTrashScopeBar(
                            selected = trashScope,
                            taskCount = filteredTasks.size,
                            eventCount = trashedEvents.size,
                            habitCount = trashedHabits.size,
                            countdownCount = trashedCountdowns.size,
                            courseCount = trashedCourses.size,
                            onSelect = {
                                trashScopeName = it.name
                                multiSelectMode = false
                                selectedIds = emptySet()
                            }
                        )
                    }
                }
            }

            // Morning 30-second Start Ritual Banner on TODAY view
            if (!prefs.minimalHomeWorkspace && prefs.homeShowRitualBanners && isSmartFilterActive && smartFilter == TaskSmartFilter.TODAY && !multiSelectMode && showMorningStartBanner) {
                item(key = "morning_start_banner") {
                    MorningStartBanner(
                        dayLoad = todayDayLoad,
                        onOpenMorningSheet = { showMorningStartSheet = true },
                        onDismissToday = {
                            scope.launch { vm.prefs.dismissMorningStart(todayIso) }
                        }
                    )
                }
            }

            // Day Plan Overload Warning on TODAY view (full workspace mode)
            if (!prefs.minimalHomeWorkspace && prefs.homeShowRitualBanners && isSmartFilterActive && smartFilter == TaskSmartFilter.TODAY && !multiSelectMode && dayPlanRealism.isOverloaded && !overloadBannerDismissed) {
                item(key = "day_plan_overload_banner") {
                    DayPlanOverloadBanner(
                        info = dayPlanRealism,
                        onDeferLowPriority = {
                            val ids = dayPlanRealism.movableLowPriorityTaskIds
                            if (ids.isNotEmpty()) {
                                val tomorrow = today.plusDays(1)
                                scope.launch {
                                    val movedIds = vm.repo.batchPostponeTasksToTomorrowIds(ids, tomorrow)
                                    if (movedIds.isNotEmpty()) {
                                        vm.prefs.incrementTaskPostponeCounts(movedIds)
                                        vm.showMessage("🍃 已将 ${movedIds.size} 条非核心待办移至明天，今天轻装聚焦！")
                                    }
                                }
                            }
                        },
                        onDismissSession = { overloadBannerDismissed = true }
                    )
                }
            }

            // Next Morning #1 Domino locked last night
            if (prefs.homeShowRitualBanners && isSmartFilterActive && smartFilter == TaskSmartFilter.TODAY && !multiSelectMode && activeDominoToday != null) {
                item(key = "next_morning_domino_card") {
                    NextMorningDominoCard(
                        domino = activeDominoToday,
                        onLaunchNow = {
                            onStartFocusForTask(
                                TaskFocusLaunchRequest(
                                    taskId = activeDominoToday.taskId.takeIf { it > 0L },
                                    taskTitle = activeDominoToday.title,
                                    mode = TaskFocusLaunchMode.MICRO_5_MIN,
                                    countdownMinutes = 5
                                )
                            )
                        },
                        onMarkToppled = {
                            scope.launch {
                                if (activeDominoToday.taskId > 0L) {
                                    val linked = tasksById[activeDominoToday.taskId]
                                    if (linked != null && linked.status == TaskStatus.TODO) {
                                        if (!vm.checkTaskUnlockedOrPrompt(linked.id, "完成此任务", includeUndoneSubtaskPrerequisites = true)) {
                                            return@launch
                                        }
                                        vm.toggleTaskCompletion(linked.id)
                                    }
                                } else {
                                    vm.prefs.addUnplannedWin(todayIso, "推倒今日第一颗多米诺：${activeDominoToday.title}")
                                }
                                vm.prefs.clearNextMorningDomino()
                                vm.showMessage("🎉 第一颗多米诺已推倒，全天势能拉满！")
                            }
                        },
                        onDismiss = {
                            scope.launch { vm.prefs.clearNextMorningDomino() }
                        }
                    )
                }
            }

            // Today's Top 3 Most Important Tasks (今日焦点) card on TODAY view (stays at top while active; moves folded above Today Done List once all cleared)
            if (isSmartFilterActive && smartFilter == TaskSmartFilter.TODAY && !multiSelectMode) {
                if (!isMitAllCleared) {
                    item(key = "today_mit_focus_card") {
                        TodayMitFocusCard(
                            mitItems = mitItemsToday,
                            onPickMit = {
                                if (totalMitDoneCount >= 3) {
                                    vm.showMessage("今日 3 件焦点已全部完成，今天不能再调整啦 ✨")
                                } else {
                                    showMitPickerSheet = true
                                }
                            },
                            onToggleComplete = toggleMitItem,
                            onOpenItem = openMitItem,
                            onMicroStartItem = microStartMitItem,
                            morningEnergy = todayMorningEnergy,
                            onOpenMorningStart = { showMorningStartSheet = true },
                            isConfirmedToday = isTodayFocusConfirmed,
                            completedSnapshots = mitDoneSnapshotsToday,
                            isAllClearedOverride = prefs.dailyMitClearedDateIso == todayIso,
                            onStartSprintMit = {
                                val candidates = mitItemsToday
                                    .filter { !it.isDone }
                                    .map {
                                        val sprintTitle = if (it.isSubtask && !it.parentTitle.isNullOrBlank()) {
                                            "${it.title.ifBlank { "今日焦点" }} · ${it.parentTitle}"
                                        } else {
                                            it.title.ifBlank { "今日焦点" }
                                        }
                                        val focusTargetId = it.subtaskId?.let { sid ->
                                            com.example.core.FocusGoalFilter.encodeSubtaskFocusId(sid)
                                        } ?: it.taskId
                                        com.example.system.SprintQueueItem(
                                            taskId = focusTargetId,
                                            taskTitle = sprintTitle
                                        )
                                    }
                                val runnableQueue = mutableListOf<com.example.system.SprintQueueItem>()
                                val scheduledNodeIds = HashSet<Long>()
                                var firstBlockedNodeId: Long? = null
                                var skippedLockedCount = 0
                                candidates.forEach { item ->
                                    val blocking = vm.findBlockingPrerequisitesForTask(item.taskId)
                                    val canSchedule = blocking.isEmpty() ||
                                        (runnableQueue.isNotEmpty() && blocking.all { ref -> ref.nodeId in scheduledNodeIds })
                                    if (canSchedule) {
                                        runnableQueue.add(item)
                                        scheduledNodeIds.add(item.taskId)
                                    } else {
                                        if (firstBlockedNodeId == null) firstBlockedNodeId = item.taskId
                                        skippedLockedCount++
                                    }
                                }
                                if (runnableQueue.size >= 2) {
                                    if (skippedLockedCount > 0) {
                                        vm.showMessage("已自动跳过 $skippedLockedCount 项前置未解锁焦点，开启其余 ${runnableQueue.size} 项连跑")
                                    }
                                    onStartSprintMit(runnableQueue)
                                } else if (firstBlockedNodeId != null) {
                                    vm.checkTaskUnlockedOrPrompt(firstBlockedNodeId, "开启连跑冲刺")
                                }
                            }
                        )
                    }
                }
                if (!prefs.minimalHomeWorkspace && prefs.homeShowWeeklyBig3) {
                    item(key = "weekly_big3_banner") {
                        WeeklyBig3Banner(
                            weekRangeLabel = weekRangeLabel,
                            items = weeklyBig3,
                            onToggleItem = { item ->
                                val linkedId = item.linkedTaskId
                                val linkedTask = linkedId?.let { id ->
                                    tasks.firstOrNull {
                                        it.id == id &&
                                            !it.isNote &&
                                            it.status != TaskStatus.TRASHED &&
                                            it.status != TaskStatus.PURGED_HIDDEN &&
                                            it.status != TaskStatus.ARCHIVED
                                    }
                                }
                                if (linkedTask != null &&
                                    ((!item.isDone && linkedTask.status == TaskStatus.TODO) ||
                                        (item.isDone && linkedTask.status == TaskStatus.DONE))
                                ) {
                                    vm.toggleTaskCompletion(linkedTask.id)
                                } else {
                                    scope.launch {
                                        vm.prefs.toggleWeeklyBig3Item(currentWeekIso, item.id)
                                    }
                                }
                            },
                            onOpenWeeklyPlan = { showWeeklyPlanningSheet = true }
                        )
                    }
                }
            }

            // Inbox Zero Triage Quick Bar on Inbox (收集箱) or All view with untriaged items
            if ((selectedListMode == -1L || (isSmartFilterActive && smartFilter == TaskSmartFilter.ALL && inboxTodoTasks.isNotEmpty())) && !multiSelectMode) {
                item(key = "inbox_zero_quick_bar") {
                    InboxZeroQuickBar(
                        inboxCount = inboxTodoTasks.size,
                        onStartTriage = { showInboxTriageSheet = true }
                    )
                }
            }

            if (isTrashView) {
                val scopeCount = when (trashScope) {
                    UnifiedTrashScope.ALL -> totalTrashedCount
                    UnifiedTrashScope.TASKS -> filteredTasks.size
                    UnifiedTrashScope.EVENTS -> trashedEvents.size
                    UnifiedTrashScope.HABITS -> trashedHabits.size
                    UnifiedTrashScope.COUNTDOWNS -> trashedCountdowns.size
                    UnifiedTrashScope.COURSES -> trashedCourses.size
                }
                if (scopeCount > 0) {
                    item(key = "trash_banner") {
                        ModuleTrashSummaryBanner(
                            moduleLabel = if (trashScope == UnifiedTrashScope.ALL) "全部模块" else trashScope.label,
                            trashedCount = scopeCount,
                            onEmptyTrash = { showEmptyTrashConfirm = true }
                        )
                    }
                }

                if (scopeCount == 0) {
                    item(key = "trash_empty_state") {
                        EmptyStateView(
                            icon = Icons.Default.DeleteOutline,
                            title = if (trashScope == UnifiedTrashScope.ALL) "回收站空空如也" else "「${trashScope.label}」回收站空空如也",
                            subtitle = ""
                        )
                    }
                } else {
                    if (trashScope == UnifiedTrashScope.ALL || trashScope == UnifiedTrashScope.TASKS) {
                        if (trashScope == UnifiedTrashScope.ALL && filteredTasks.isNotEmpty()) {
                            item(key = "trash_hdr_tasks") {
                                Text(
                                    "任务 (${filteredTasks.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        itemsIndexed(filteredTasks, key = { _, item -> "tr_task_${item.id}" }) { _, task ->
                            val subs = subtasksByTask[task.id].orEmpty()
                            val isSelected = task.id in selectedIds
                            TrashedTaskRowCard(
                                task = task,
                                listName = task.listId?.let { listNameMap[it] } ?: "收集箱",
                                subtaskTotal = subs.size,
                                multiSelectMode = multiSelectMode,
                                isSelected = isSelected,
                                onRestore = { vm.restoreTaskFromTrash(task.id) },
                                onDeleteForever = { permanentDeleteTarget = task },
                                onClick = {
                                    if (multiSelectMode) {
                                        selectedIds = if (isSelected) selectedIds - task.id else selectedIds + task.id
                                    } else {
                                        onOpenTaskEditor(task.id)
                                    }
                                },
                                onLongClick = {
                                    if (!multiSelectMode) {
                                        multiSelectMode = true
                                        selectedIds = setOf(task.id)
                                    }
                                },
                                modifier = Modifier.animateItem(
                                    fadeInSpec = tween(220),
                                    placementSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                )
                            )
                        }
                    }

                    if (trashScope == UnifiedTrashScope.ALL || trashScope == UnifiedTrashScope.EVENTS) {
                        if (trashScope == UnifiedTrashScope.ALL && trashedEvents.isNotEmpty()) {
                            item(key = "trash_hdr_events") {
                                Text(
                                    "日程 (${trashedEvents.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        itemsIndexed(trashedEvents, key = { _, item -> "tr_ev_${item.id}" }) { _, ev ->
                            val dateStr = DateTimeUtil.fromMillis(ev.startTime).toIsoString()
                            val sub = buildString {
                                if (ev.isAllDay) {
                                    append("$dateStr · 全天")
                                } else {
                                    val sHm = DateTimeUtil.timeFromMillis(ev.startTime).toHmString()
                                    val eHm = DateTimeUtil.timeFromMillis(ev.endTime).toHmString()
                                    append("$dateStr $sHm – $eHm")
                                }
                                if (ev.location.isNotBlank()) append(" · ${ev.location}")
                            }
                            ModuleTrashItemCard(
                                title = ev.title,
                                subtitle = sub,
                                trashedAt = ev.trashedAt,
                                accentColor = ev.colorArgb?.let { Color(it) } ?: MaterialTheme.colorScheme.primary,
                                itemKeyTag = "event_${ev.id}",
                                onRestore = { vm.restoreEventFromTrash(ev.id) },
                                onDeleteForever = { permanentDeleteEventTarget = ev },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }

                    if (trashScope == UnifiedTrashScope.ALL || trashScope == UnifiedTrashScope.HABITS) {
                        if (trashScope == UnifiedTrashScope.ALL && trashedHabits.isNotEmpty()) {
                            item(key = "trash_hdr_habits") {
                                Text(
                                    "习惯 (${trashedHabits.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        itemsIndexed(trashedHabits, key = { _, item -> "tr_habit_${item.id}" }) { _, habit ->
                            val logCount = habitLogsByHabit[habit.id]?.count { com.example.core.HabitStatsEngine.isLogCompleted(habit, it) } ?: 0
                            val sub = buildString {
                                if (habit.isNumeric) append("数值型 · 每日目标 ${habit.targetValue}${habit.unit}")
                                else append("每日打卡习惯")
                                if (logCount > 0) append(" · 保留 $logCount 次记录")
                            }
                            ModuleTrashItemCard(
                                title = habit.name,
                                subtitle = sub,
                                trashedAt = habit.trashedAt,
                                accentColor = Color(habit.colorArgb),
                                leadingText = habit.icon,
                                itemKeyTag = "habit_${habit.id}",
                                onRestore = { vm.restoreHabitFromTrash(habit.id) },
                                onDeleteForever = { permanentDeleteHabitTarget = habit },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }

                    if (trashScope == UnifiedTrashScope.ALL || trashScope == UnifiedTrashScope.COUNTDOWNS) {
                        if (trashScope == UnifiedTrashScope.ALL && trashedCountdowns.isNotEmpty()) {
                            item(key = "trash_hdr_countdowns") {
                                Text(
                                    "倒计时 (${trashedCountdowns.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        itemsIndexed(trashedCountdowns, key = { _, pair -> "tr_cd_${pair.first.id}" }) { _, (item, info) ->
                            val sub = buildList {
                                add(info.nextSolarDate.toIsoString())
                                info.lunarLabel?.let { add(it) }
                                info.milestoneLabel?.let { add(it) }
                            }.joinToString(" · ")
                            ModuleTrashItemCard(
                                title = item.name,
                                subtitle = sub,
                                trashedAt = item.trashedAt,
                                accentColor = Color(item.colorArgb),
                                leadingText = item.icon,
                                itemKeyTag = "countdown_${item.id}",
                                onRestore = { vm.restoreCountdown(item.id) },
                                onDeleteForever = { permanentDeleteCountdownTarget = item },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }

                    if (trashScope == UnifiedTrashScope.ALL || trashScope == UnifiedTrashScope.COURSES) {
                        if (trashScope == UnifiedTrashScope.ALL && trashedCourses.isNotEmpty()) {
                            item(key = "trash_hdr_courses") {
                                Text(
                                    "课程 (${trashedCourses.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        itemsIndexed(trashedCourses, key = { _, item -> "tr_course_${item.id}" }) { _, c ->
                            val sub = buildString {
                                append("${DateTimeUtil.weekdayFullCn(c.dayOfWeek)} 第${c.startPeriod}-${c.endPeriod}节 · ${CourseScheduleEngine.formatWeeksSummary(c)}")
                                if (c.location.isNotBlank()) append(" · ${c.location}")
                            }
                            ModuleTrashItemCard(
                                title = c.name,
                                subtitle = sub,
                                trashedAt = c.trashedAt,
                                accentColor = Color(c.colorArgb),
                                itemKeyTag = "course_${c.id}",
                                onRestore = { vm.restoreCourseFromTrash(c.id) },
                                onDeleteForever = { permanentDeleteCourseTarget = c },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }
                }
            } else if (isArchiveView) {
                val showArchivedTasks = archiveScope == UnifiedArchiveScope.ALL || archiveScope == UnifiedArchiveScope.TASKS
                val showArchivedHabits = archiveScope == UnifiedArchiveScope.ALL || archiveScope == UnifiedArchiveScope.HABITS
                val archivedEmpty = (!showArchivedTasks || filteredTasks.isEmpty()) && (!showArchivedHabits || archivedHabits.isEmpty())

                if (archivedEmpty) {
                    item(key = "archive_empty_state") {
                        EmptyStateView(
                            icon = Icons.Default.Archive,
                            title = if (archiveScope == UnifiedArchiveScope.ALL) "暂无已归档内容" else "暂无已归档${archiveScope.label}",
                            subtitle = ""
                        )
                    }
                } else {
                    if (showArchivedTasks && filteredTasks.isNotEmpty()) {
                        if (archiveScope == UnifiedArchiveScope.ALL) {
                            item(key = "arch_hdr_tasks") {
                                Text(
                                    "任务 (${filteredTasks.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        itemsIndexed(filteredTasks, key = { _, item -> "arch_task_${item.id}" }) { _, task ->
                            val subs = subtasksByTask[task.id].orEmpty()
                            val isSelected = task.id in selectedIds
                            TaskRowCard(
                                task = task,
                                today = today,
                                activeSortOrder = prefs.taskSortOrder,
                                listName = task.listId?.let { listNameMap[it] } ?: "收集箱",
                                sectionName = task.sectionId?.let { sectionNameMap[it] },
                                subtaskDone = subs.count { it.isDone },
                                subtaskTotal = subs.size,
                                completedPomodoros = completedPomosByTask[task.id] ?: 0,
                                estimatedPomodoros = estimatedPomosMap[task.id] ?: 0,
                                postponeCount = postponeCountMap[task.id] ?: 0,
                                blockingPrereqTitles = blockingPrereqTitlesByTask[task.id].orEmpty(),
                                unlocksCount = unlocksCountByTask[task.id] ?: 0,
                                blockingPrereqTitlesBySubtask = blockingPrereqTitlesBySubtask,
                                unlocksCountBySubtask = unlocksCountBySubtask,
                                onOpenProcrastinationDetox = { procrastinationDetoxTarget = task },
                                isManualSort = false,
                                canMoveUp = false,
                                canMoveDown = false,
                                multiSelectMode = multiSelectMode,
                                isSelected = isSelected,
                                onToggleComplete = { vm.toggleTaskCompletion(task.id) },
                                onMoveUp = {},
                                onMoveDown = {},
                                onClick = {
                                    if (multiSelectMode) {
                                        selectedIds = if (isSelected) selectedIds - task.id else selectedIds + task.id
                                    } else {
                                        onOpenTaskEditor(task.id)
                                    }
                                },
                                onLongClick = {
                                    if (!multiSelectMode) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        taskActionSheetTarget = task
                                    }
                                },
                                subtasks = subs,
                                isSubtasksExpanded = task.id in expandedSubtaskTaskIds,
                                onToggleSubtasksExpanded = {
                                    scope.launch { vm.prefs.toggleTaskSubtasksExpanded(task.id) }
                                },
                                onToggleSubtaskDone = { sub -> vm.toggleSubtaskCompletion(sub) },
                                onClickSubtask = { sub -> onOpenSubtaskEditor(sub.id) },
                                onLongClickSubtask = { sub ->
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    subtaskActionTarget = sub
                                }
                            )
                        }
                    }

                    if (showArchivedHabits && archivedHabits.isNotEmpty()) {
                        if (archiveScope == UnifiedArchiveScope.ALL) {
                            item(key = "arch_hdr_habits") {
                                Text(
                                    "习惯 (${archivedHabits.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        itemsIndexed(archivedHabits, key = { _, item -> "arch_habit_${item.id}" }) { _, habit ->
                            ArchivedHabitRowCard(
                                habit = habit,
                                onClick = { onOpenHabitDetail(habit.id) },
                                onUnarchive = {
                                    scope.launch {
                                        vm.repo.archiveHabit(habit.id, false)
                                        vm.showMessage("已恢复习惯「${habit.name}」")
                                    }
                                },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }
                }
            } else if (filteredTasks.isEmpty()) {
                item(key = "empty_state") {
                    EmptyStateView(
                        icon = Icons.Default.TaskAlt,
                        title = "「$currentViewTitle」此刻一片清朗",
                        subtitle = "",
                        actionLabel = "新建任务",
                        onAction = {
                            val targetListArg = selectedListMode?.takeIf { it == -1L || it > 0L }
                            onCreateTaskInList(targetListArg)
                        }
                    )
                }
            } else {
                val isManualSort = prefs.taskSortOrder == TaskSortOrder.MANUAL
                val useDueBuckets = isSmartViewActive &&
                    !isManualSort &&
                    (smartFilter == TaskSmartFilter.TODAY ||
                        smartFilter == TaskSmartFilter.TOMORROW ||
                        smartFilter == TaskSmartFilter.NEXT_7_DAYS)

                val pinnedTasks = if (!isManualSort) filteredTasks.filter { it.isPinned } else emptyList()
                val regularTasks = if (!isManualSort) filteredTasks.filter { !it.isPinned } else filteredTasks

                val bucketGroups = if (useDueBuckets) {
                    TaskScheduleEngine.groupTasksForSmartView(regularTasks, smartFilter.name, today)
                } else emptyList()

                if (pinnedTasks.isNotEmpty()) {
                    item(key = "tasks_pinned_header") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PushPin,
                                contentDescription = null,
                                tint = BrandAmber,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "已置顶 (${pinnedTasks.size})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = BrandAmber
                            )
                            HorizontalDivider(
                                modifier = Modifier.weight(1f),
                                color = BrandAmber.copy(alpha = 0.28f)
                            )
                        }
                    }
                    itemsIndexed(pinnedTasks, key = { _, item -> item.id }) { _, task ->
                        val subs = subtasksByTask[task.id].orEmpty()
                        val isSelected = task.id in selectedIds
                        val canSwipeTask = task.status == TaskStatus.TODO && !multiSelectMode
                        val latestConfirmSwipe by rememberUpdatedState<(SwipeToDismissBoxValue) -> Boolean> { dir ->
                            if (!canSwipeTask) return@rememberUpdatedState false
                            val action = when (dir) {
                                SwipeToDismissBoxValue.StartToEnd -> prefs.swipeRightAction
                                SwipeToDismissBoxValue.EndToStart -> prefs.swipeLeftAction
                                else -> SwipeAction.NONE
                            }
                            when (action) {
                                SwipeAction.COMPLETE -> {
                                    if (!task.isNote) vm.toggleTaskCompletion(task.id)
                                    false
                                }
                                SwipeAction.FOCUS_5_MIN -> {
                                    if (!task.isNote) {
                                        onStartFocusForTask(
                                            TaskFocusLaunchRequest(
                                                taskId = task.id,
                                                taskTitle = task.title.ifBlank { "专注任务" },
                                                mode = TaskFocusLaunchMode.MICRO_5_MIN,
                                                countdownMinutes = 5
                                            )
                                        )
                                    }
                                    false
                                }
                                SwipeAction.POSTPONE_TOMORROW -> {
                                    postponeTaskBySwipe(task, today)
                                    false
                                }
                                SwipeAction.DELETE -> {
                                    if (!task.recurrenceRule.isNullOrBlank()) {
                                        recurringDeleteTarget = task
                                    } else {
                                        vm.deleteTaskWithUndo(task.id)
                                    }
                                    false
                                }
                                SwipeAction.NONE -> false
                            }
                        }
                        val dismissState = rememberSwipeToDismissBoxState(
                            confirmValueChange = { dir -> latestConfirmSwipe(dir) }
                        )
                        SwipeToDismissBox(
                            modifier = Modifier.animateItem(
                                fadeInSpec = tween(220),
                                placementSpec = spring(stiffness = Spring.StiffnessMediumLow)
                            ),
                            state = dismissState,
                            enableDismissFromStartToEnd = canSwipeTask && prefs.swipeRightAction != SwipeAction.NONE,
                            enableDismissFromEndToStart = canSwipeTask && prefs.swipeLeftAction != SwipeAction.NONE,
                            backgroundContent = {
                                TaskSwipeActionBackground(
                                    direction = dismissState.dismissDirection,
                                    rightAction = prefs.swipeRightAction,
                                    leftAction = prefs.swipeLeftAction
                                )
                            }
                        ) {
                            TaskRowCard(
                                task = task,
                                today = today,
                                activeSortOrder = prefs.taskSortOrder,
                                listName = task.listId?.let { listNameMap[it] } ?: "收集箱",
                                sectionName = task.sectionId?.let { sectionNameMap[it] },
                                subtaskDone = subs.count { it.isDone },
                                subtaskTotal = subs.size,
                                completedPomodoros = completedPomosByTask[task.id] ?: 0,
                                estimatedPomodoros = estimatedPomosMap[task.id] ?: 0,
                                postponeCount = postponeCountMap[task.id] ?: 0,
                                blockingPrereqTitles = blockingPrereqTitlesByTask[task.id].orEmpty(),
                                unlocksCount = unlocksCountByTask[task.id] ?: 0,
                                blockingPrereqTitlesBySubtask = blockingPrereqTitlesBySubtask,
                                unlocksCountBySubtask = unlocksCountBySubtask,
                                onOpenProcrastinationDetox = { procrastinationDetoxTarget = task },
                                isManualSort = false,
                                canMoveUp = false,
                                canMoveDown = false,
                                multiSelectMode = multiSelectMode,
                                isSelected = isSelected,
                                onToggleComplete = { vm.toggleTaskCompletion(task.id) },
                                onMoveUp = {},
                                onMoveDown = {},
                                onClick = {
                                    if (multiSelectMode) {
                                        selectedIds = if (isSelected) selectedIds - task.id else selectedIds + task.id
                                    } else {
                                        onOpenTaskEditor(task.id)
                                    }
                                },
                                onLongClick = {
                                    if (!multiSelectMode) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        taskActionSheetTarget = task
                                    }
                                },
                                subtasks = subs,
                                isSubtasksExpanded = task.id in expandedSubtaskTaskIds,
                                onToggleSubtasksExpanded = {
                                    scope.launch { vm.prefs.toggleTaskSubtasksExpanded(task.id) }
                                },
                                onToggleSubtaskDone = { sub -> vm.toggleSubtaskCompletion(sub) },
                                onClickSubtask = { sub -> onOpenSubtaskEditor(sub.id) },
                                onLongClickSubtask = { sub ->
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    subtaskActionTarget = sub
                                },
                                swipeRightAction = prefs.swipeRightAction,
                                swipeLeftAction = prefs.swipeLeftAction,
                                canSwipeSubtask = canSwipeTask,
                                onSwipeSubtaskAction = { sub, act ->
                                    when (act) {
                                        SwipeAction.COMPLETE -> vm.toggleSubtaskCompletion(sub, markDoneOverride = true)
                                        SwipeAction.FOCUS_5_MIN -> onStartFocusForTask(
                                            TaskFocusLaunchRequest(
                                                taskId = FocusGoalFilter.encodeSubtaskFocusId(sub.id),
                                                taskTitle = sub.title.ifBlank { "专注子任务" },
                                                mode = TaskFocusLaunchMode.MICRO_5_MIN,
                                                countdownMinutes = 5
                                            )
                                        )
                                        SwipeAction.POSTPONE_TOMORROW -> postponeSubtaskBySwipe(sub, today)
                                        SwipeAction.DELETE -> scope.launch {
                                            vm.repo.deleteSubtask(sub.id)
                                            vm.showMessage("已删除子任务：${sub.title}")
                                        }
                                        SwipeAction.NONE -> {}
                                    }
                                }
                            )
                        }
                    }
                }

                if (useDueBuckets && bucketGroups.isNotEmpty()) {
                    bucketGroups.forEach { group ->
                        item(key = "bucket_hdr_${smartFilter.name}_${group.bucket.name}") {
                            TaskDueBucketHeader(
                                bucket = group.bucket,
                                count = group.tasks.size,
                                trailingAction = if (group.bucket == TaskDueBucket.OVERDUE && !multiSelectMode) {
                                    {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                                            modifier = Modifier
                                                .pressScale()
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { showOverdueReliefSheet = true }
                                                .testTag("overdue_relief_trigger_btn")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Spa,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Text(
                                                    text = "一键减负",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onErrorContainer
                                                )
                                            }
                                        }
                                    }
                                } else null
                            )
                        }
                        itemsIndexed(group.tasks, key = { _, item -> item.id }) { _, task ->
                            val subs = subtasksByTask[task.id].orEmpty()
                            val isSelected = task.id in selectedIds
                            val canSwipeTask = task.status == TaskStatus.TODO && !multiSelectMode
                            val latestConfirmSwipe by rememberUpdatedState<(SwipeToDismissBoxValue) -> Boolean> { dir ->
                                if (!canSwipeTask) return@rememberUpdatedState false
                                val action = when (dir) {
                                    SwipeToDismissBoxValue.StartToEnd -> prefs.swipeRightAction
                                    SwipeToDismissBoxValue.EndToStart -> prefs.swipeLeftAction
                                    else -> SwipeAction.NONE
                                }
                                when (action) {
                                    SwipeAction.COMPLETE -> {
                                        if (!task.isNote) vm.toggleTaskCompletion(task.id)
                                        false
                                    }
                                    SwipeAction.FOCUS_5_MIN -> {
                                        if (!task.isNote) {
                                            onStartFocusForTask(
                                                TaskFocusLaunchRequest(
                                                    taskId = task.id,
                                                    taskTitle = task.title.ifBlank { "专注任务" },
                                                    mode = TaskFocusLaunchMode.MICRO_5_MIN,
                                                    countdownMinutes = 5
                                                )
                                            )
                                        }
                                        false
                                    }
                                    SwipeAction.POSTPONE_TOMORROW -> {
                                        postponeTaskBySwipe(task, today)
                                        false
                                    }
                                    SwipeAction.DELETE -> {
                                        if (!task.recurrenceRule.isNullOrBlank()) {
                                            recurringDeleteTarget = task
                                        } else {
                                            vm.deleteTaskWithUndo(task.id)
                                        }
                                        false
                                    }
                                    SwipeAction.NONE -> false
                                }
                            }
                            val dismissState = rememberSwipeToDismissBoxState(
                                confirmValueChange = { dir -> latestConfirmSwipe(dir) }
                            )

                            SwipeToDismissBox(
                                modifier = Modifier.animateItem(
                                    fadeInSpec = tween(220),
                                    placementSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                ),
                                state = dismissState,
                                enableDismissFromStartToEnd = canSwipeTask && prefs.swipeRightAction != SwipeAction.NONE,
                                enableDismissFromEndToStart = canSwipeTask && prefs.swipeLeftAction != SwipeAction.NONE,
                                backgroundContent = {
                                    TaskSwipeActionBackground(
                                        direction = dismissState.dismissDirection,
                                        rightAction = prefs.swipeRightAction,
                                        leftAction = prefs.swipeLeftAction
                                    )
                                }
                            ) {
                                TaskRowCard(
                                    task = task,
                                    today = today,
                                    activeSortOrder = prefs.taskSortOrder,
                                    listName = task.listId?.let { listNameMap[it] } ?: "收集箱",
                                    sectionName = task.sectionId?.let { sectionNameMap[it] },
                                    subtaskDone = subs.count { it.isDone },
                                    subtaskTotal = subs.size,
                                    completedPomodoros = completedPomosByTask[task.id] ?: 0,
                                    estimatedPomodoros = estimatedPomosMap[task.id] ?: 0,
                                    postponeCount = postponeCountMap[task.id] ?: 0,
                                    blockingPrereqTitles = blockingPrereqTitlesByTask[task.id].orEmpty(),
                                    unlocksCount = unlocksCountByTask[task.id] ?: 0,
                                    blockingPrereqTitlesBySubtask = blockingPrereqTitlesBySubtask,
                                    unlocksCountBySubtask = unlocksCountBySubtask,
                                    onOpenProcrastinationDetox = { procrastinationDetoxTarget = task },
                                    isManualSort = false,
                                    canMoveUp = false,
                                    canMoveDown = false,
                                    multiSelectMode = multiSelectMode,
                                    isSelected = isSelected,
                                    onToggleComplete = { vm.toggleTaskCompletion(task.id) },
                                    onMoveUp = {},
                                    onMoveDown = {},
                                    onClick = {
                                        if (multiSelectMode) {
                                            selectedIds = if (isSelected) selectedIds - task.id else selectedIds + task.id
                                        } else {
                                            onOpenTaskEditor(task.id)
                                        }
                                    },
                                    onLongClick = {
                                        if (!multiSelectMode) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            taskActionSheetTarget = task
                                        }
                                    },
                                    subtasks = subs,
                                    isSubtasksExpanded = task.id in expandedSubtaskTaskIds,
                                    onToggleSubtasksExpanded = {
                                        scope.launch { vm.prefs.toggleTaskSubtasksExpanded(task.id) }
                                    },
                                    onToggleSubtaskDone = { sub -> vm.toggleSubtaskCompletion(sub) },
                                    onClickSubtask = { sub -> onOpenSubtaskEditor(sub.id) },
                                    onLongClickSubtask = { sub ->
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        subtaskActionTarget = sub
                                    },
                                    swipeRightAction = prefs.swipeRightAction,
                                    swipeLeftAction = prefs.swipeLeftAction,
                                    canSwipeSubtask = canSwipeTask,
                                    onSwipeSubtaskAction = { sub, act ->
                                        when (act) {
                                            SwipeAction.COMPLETE -> vm.toggleSubtaskCompletion(sub, markDoneOverride = true)
                                            SwipeAction.FOCUS_5_MIN -> onStartFocusForTask(
                                                TaskFocusLaunchRequest(
                                                    taskId = FocusGoalFilter.encodeSubtaskFocusId(sub.id),
                                                    taskTitle = sub.title.ifBlank { "专注子任务" },
                                                    mode = TaskFocusLaunchMode.MICRO_5_MIN,
                                                    countdownMinutes = 5
                                                )
                                            )
                                            SwipeAction.POSTPONE_TOMORROW -> postponeSubtaskBySwipe(sub, today)
                                            SwipeAction.DELETE -> scope.launch {
                                                vm.repo.deleteSubtask(sub.id)
                                                vm.showMessage("已删除子任务：${sub.title}")
                                            }
                                            SwipeAction.NONE -> {}
                                        }
                                    }
                                )
                            }
                        }
                    }
                } else {
                    if (pinnedTasks.isNotEmpty() && regularTasks.isNotEmpty()) {
                        item(key = "tasks_regular_header") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                            ) {
                                Text(
                                    text = "其他任务 (${regularTasks.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                HorizontalDivider(
                                    modifier = Modifier.weight(1f),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                    val displayRegularTasks = if (
                        isManualSort &&
                        manualTaskOrder.size == regularTasks.size &&
                        manualTaskOrder.isNotEmpty()
                    ) manualTaskOrder else regularTasks
                    if (isManualSort && !multiSelectMode && displayRegularTasks.size >= 2) {
                        item(key = "tasks_manual_drag_hint") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DragIndicator,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "手动排序模式 · 长按任务卡片上下拖动调整顺序",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    itemsIndexed(displayRegularTasks, key = { _, item -> item.id }) { _, task ->
                        val subs = subtasksByTask[task.id].orEmpty()
                        val isSelected = task.id in selectedIds
                        val isDraggingTask = draggingTaskId == task.id
                        val canDragReorder = isManualSort && !multiSelectMode && displayRegularTasks.size >= 2
                        val canSwipeTask = task.status == TaskStatus.TODO && !multiSelectMode && draggingTaskId == null
                        val latestConfirmSwipe by rememberUpdatedState<(SwipeToDismissBoxValue) -> Boolean> { dir ->
                            if (!canSwipeTask) return@rememberUpdatedState false
                            val action = when (dir) {
                                SwipeToDismissBoxValue.StartToEnd -> prefs.swipeRightAction
                                SwipeToDismissBoxValue.EndToStart -> prefs.swipeLeftAction
                                else -> SwipeAction.NONE
                            }
                            when (action) {
                                SwipeAction.COMPLETE -> {
                                    if (!task.isNote) vm.toggleTaskCompletion(task.id)
                                    false
                                }
                                SwipeAction.FOCUS_5_MIN -> {
                                    if (!task.isNote) {
                                        onStartFocusForTask(
                                            TaskFocusLaunchRequest(
                                                taskId = task.id,
                                                taskTitle = task.title.ifBlank { "专注任务" },
                                                mode = TaskFocusLaunchMode.MICRO_5_MIN,
                                                countdownMinutes = 5
                                            )
                                        )
                                    }
                                    false
                                }
                                SwipeAction.POSTPONE_TOMORROW -> {
                                    postponeTaskBySwipe(task, today)
                                    false
                                }
                                SwipeAction.DELETE -> {
                                    if (!task.recurrenceRule.isNullOrBlank()) {
                                        recurringDeleteTarget = task
                                    } else {
                                        vm.deleteTaskWithUndo(task.id)
                                    }
                                    false
                                }
                                SwipeAction.NONE -> false
                            }
                        }
                        val dismissState = rememberSwipeToDismissBoxState(
                            confirmValueChange = { dir -> latestConfirmSwipe(dir) }
                        )

                        val taskDragModifier = if (canDragReorder) {
                            Modifier.pointerInput(task.id, canDragReorder) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        if (manualTaskOrder.size != regularTasks.size) {
                                            manualTaskOrder = regularTasks
                                        }
                                        draggingTaskId = task.id
                                        draggingTaskDeltaY = 0f
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        draggingTaskDeltaY += dragAmount.y
                                        val visibleInfos = taskListState.layoutInfo.visibleItemsInfo
                                        val spacingPx = 10f * density.density
                                        val curIdx = manualTaskOrder.indexOfFirst { it.id == task.id }
                                        if (curIdx >= 0 && curIdx < manualTaskOrder.lastIndex) {
                                            val nextId = manualTaskOrder[curIdx + 1].id
                                            val nextSize = (visibleInfos.firstOrNull { it.key == nextId }?.size?.toFloat() ?: 180f) + spacingPx
                                            if (draggingTaskDeltaY > nextSize * 0.5f) {
                                                val mutable = manualTaskOrder.toMutableList()
                                                val moved = mutable.removeAt(curIdx)
                                                mutable.add(curIdx + 1, moved)
                                                manualTaskOrder = mutable
                                                draggingTaskDeltaY -= nextSize
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                        val refreshedIdx = manualTaskOrder.indexOfFirst { it.id == task.id }
                                        if (refreshedIdx > 0) {
                                            val prevId = manualTaskOrder[refreshedIdx - 1].id
                                            val prevSize = (visibleInfos.firstOrNull { it.key == prevId }?.size?.toFloat() ?: 180f) + spacingPx
                                            if (draggingTaskDeltaY < -prevSize * 0.5f) {
                                                val mutable = manualTaskOrder.toMutableList()
                                                val moved = mutable.removeAt(refreshedIdx)
                                                mutable.add(refreshedIdx - 1, moved)
                                                manualTaskOrder = mutable
                                                draggingTaskDeltaY += prevSize
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    },
                                    onDragEnd = {
                                        val finalIds = manualTaskOrder.map { it.id }
                                        draggingTaskId = null
                                        draggingTaskDeltaY = 0f
                                        if (finalIds.isNotEmpty()) {
                                            scope.launch { vm.repo.reorderTasksManually(finalIds) }
                                        }
                                    },
                                    onDragCancel = {
                                        draggingTaskId = null
                                        draggingTaskDeltaY = 0f
                                        manualTaskOrder = regularTasks
                                    }
                                )
                            }
                        } else Modifier

                        SwipeToDismissBox(
                            modifier = Modifier
                                .zIndex(if (isDraggingTask) 10f else 0f)
                                .then(
                                    if (!isDraggingTask) {
                                        Modifier.animateItem(
                                            fadeInSpec = tween(220),
                                            placementSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                        )
                                    } else Modifier
                                )
                                .graphicsLayer {
                                    if (isDraggingTask) {
                                        translationY = draggingTaskDeltaY
                                        scaleX = 1.02f
                                        scaleY = 1.02f
                                        shadowElevation = 14f
                                    }
                                },
                            state = dismissState,
                            enableDismissFromStartToEnd = canSwipeTask && prefs.swipeRightAction != SwipeAction.NONE,
                            enableDismissFromEndToStart = canSwipeTask && prefs.swipeLeftAction != SwipeAction.NONE,
                            backgroundContent = {
                                TaskSwipeActionBackground(
                                    direction = dismissState.dismissDirection,
                                    rightAction = prefs.swipeRightAction,
                                    leftAction = prefs.swipeLeftAction
                                )
                            }
                        ) {
                            TaskRowCard(
                                task = task,
                                today = today,
                                activeSortOrder = prefs.taskSortOrder,
                                listName = task.listId?.let { listNameMap[it] } ?: "收集箱",
                                sectionName = task.sectionId?.let { sectionNameMap[it] },
                                subtaskDone = subs.count { it.isDone },
                                subtaskTotal = subs.size,
                                completedPomodoros = completedPomosByTask[task.id] ?: 0,
                                estimatedPomodoros = estimatedPomosMap[task.id] ?: 0,
                                postponeCount = postponeCountMap[task.id] ?: 0,
                                blockingPrereqTitles = blockingPrereqTitlesByTask[task.id].orEmpty(),
                                unlocksCount = unlocksCountByTask[task.id] ?: 0,
                                blockingPrereqTitlesBySubtask = blockingPrereqTitlesBySubtask,
                                unlocksCountBySubtask = unlocksCountBySubtask,
                                onOpenProcrastinationDetox = { procrastinationDetoxTarget = task },
                                isManualSort = isManualSort && !multiSelectMode,
                                multiSelectMode = multiSelectMode,
                                isSelected = isSelected,
                                isDragging = isDraggingTask,
                                dragModifier = taskDragModifier,
                                onToggleComplete = { vm.toggleTaskCompletion(task.id) },
                                onClick = {
                                    if (multiSelectMode) {
                                        selectedIds = if (isSelected) selectedIds - task.id else selectedIds + task.id
                                    } else {
                                        onOpenTaskEditor(task.id)
                                    }
                                },
                                onLongClick = {
                                    if (!multiSelectMode) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        taskActionSheetTarget = task
                                    }
                                },
                                subtasks = subs,
                                isSubtasksExpanded = task.id in expandedSubtaskTaskIds,
                                onToggleSubtasksExpanded = {
                                    scope.launch { vm.prefs.toggleTaskSubtasksExpanded(task.id) }
                                },
                                onToggleSubtaskDone = { sub -> vm.toggleSubtaskCompletion(sub) },
                                onClickSubtask = { sub -> onOpenSubtaskEditor(sub.id) },
                                onLongClickSubtask = { sub ->
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    subtaskActionTarget = sub
                                },
                                swipeRightAction = prefs.swipeRightAction,
                                swipeLeftAction = prefs.swipeLeftAction,
                                canSwipeSubtask = canSwipeTask,
                                onSwipeSubtaskAction = { sub, act ->
                                    when (act) {
                                        SwipeAction.COMPLETE -> vm.toggleSubtaskCompletion(sub, markDoneOverride = true)
                                        SwipeAction.FOCUS_5_MIN -> onStartFocusForTask(
                                            TaskFocusLaunchRequest(
                                                taskId = FocusGoalFilter.encodeSubtaskFocusId(sub.id),
                                                taskTitle = sub.title.ifBlank { "专注子任务" },
                                                mode = TaskFocusLaunchMode.MICRO_5_MIN,
                                                countdownMinutes = 5
                                            )
                                        )
                                        SwipeAction.POSTPONE_TOMORROW -> postponeSubtaskBySwipe(sub, today)
                                        SwipeAction.DELETE -> scope.launch {
                                            vm.repo.deleteSubtask(sub.id)
                                            vm.showMessage("已删除子任务：${sub.title}")
                                        }
                                        SwipeAction.NONE -> {}
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Completed Today Focus stays folded directly above Today Done List so it does not crowd the top viewport
            if (isSmartFilterActive && smartFilter == TaskSmartFilter.TODAY && !multiSelectMode && isMitAllCleared) {
                item(key = "today_mit_focus_card_done") {
                    TodayMitFocusCard(
                        mitItems = mitItemsToday,
                        onPickMit = {
                            if (totalMitDoneCount >= 3) {
                                vm.showMessage("今日 3 件焦点已全部完成，今天不能再调整啦 ✨")
                            } else {
                                showMitPickerSheet = true
                            }
                        },
                        onToggleComplete = toggleMitItem,
                        onOpenItem = openMitItem,
                        onMicroStartItem = microStartMitItem,
                        morningEnergy = todayMorningEnergy,
                        onOpenMorningStart = { showMorningStartSheet = true },
                        isConfirmedToday = isTodayFocusConfirmed,
                        completedSnapshots = mitDoneSnapshotsToday,
                        isAllClearedOverride = prefs.dailyMitClearedDateIso == todayIso,
                        onStartSprintMit = null
                    )
                }
            }

            // Daily Not-To-Do Restraint Card on TODAY view
            if (!prefs.minimalHomeWorkspace && isSmartFilterActive && smartFilter == TaskSmartFilter.TODAY && !multiSelectMode) {
                item(key = "not_to_do_today_card") {
                    NotToDoTodayCard(
                        todayRules = todayNotToDoRules,
                        yesterdayRules = yesterdayNotToDoRules,
                        onToggleKept = { rule ->
                            scope.launch {
                                val toggled = vm.prefs.toggleNotToDoRuleKept(rule.id)
                                if (toggled?.kept == true) vm.showMessage("🛡️ 守住「${toggled.title}」(+8 拾光豆)")
                            }
                        },
                        onDeleteRule = { rule ->
                            scope.launch {
                                vm.prefs.deleteNotToDoRule(rule.id)
                            }
                        },
                        onCarryYesterday = {
                            val now = System.currentTimeMillis()
                            val carried = yesterdayNotToDoRules.take(2).mapIndexed { idx, old ->
                                com.example.core.NotToDoRule(
                                    id = "ntd_${now}_$idx",
                                    dateIso = todayIso,
                                    title = old.title,
                                    kept = false,
                                    createdAt = now + idx
                                )
                            }
                            scope.launch {
                                vm.prefs.addNotToDoRules(carried)
                                vm.showMessage("🛡️ 已沿用昨日 ${carried.size} 条克制契约")
                            }
                        },
                        onOpenAddDialog = { showNotToDoAddDialog = true }
                    )
                }
            }

            // Expandable Today Done List (今日战果时间轴) + Unplanned Win logger on TODAY view
            if (!prefs.minimalHomeWorkspace && isSmartFilterActive && smartFilter == TaskSmartFilter.TODAY && !multiSelectMode) {
                item(key = "today_done_list_card") {
                    TodayDoneListCard(
                        entries = todayDoneTimeline,
                        onAddUnplannedWin = { text ->
                            scope.launch {
                                vm.prefs.addUnplannedWin(todayIso, text)
                                vm.showMessage("✨ 已记入今日战果 (+5 拾光豆)")
                            }
                        },
                        onDeleteUnplannedWin = { winId ->
                            scope.launch {
                                vm.prefs.deleteUnplannedWin(winId)
                            }
                        }
                    )
                }
            }

            // App-wide Discipline Streak, Light Beans Coin Pill & Evening Wind-Down Strip (below Today Done List)
            if (!prefs.minimalHomeWorkspace && !isTrashView && !isArchiveView && !multiSelectMode) {
                item(key = "discipline_streak_strip") {
                    DisciplineStreakStrip(
                        streak = streakInfo,
                        windDownTimeHm = prefs.eveningWindDownTimeHm,
                        hasSavedReflectionToday = hasSavedReflectionToday,
                        onOpenStreakSheet = { showStreakDetailSheet = true },
                        onOpenWindDown = { showEveningWindDownSheet = true },
                        availablePoints = rewardWallet.availablePoints,
                        onOpenRewardShop = { showRewardShopSheet = true }
                    )
                }
            }
        }
    }

    taskActionSheetTarget?.let { target ->
        val actionSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { taskActionSheetTarget = null },
            sheetState = actionSheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(bottom = 6.dp)
                ) {
                    TintedIconBadge(
                        icon = if (target.isPinned) Icons.Default.PushPin else if (target.isNote) Icons.Default.Description else Icons.Default.TaskAlt,
                        tint = if (target.isPinned) BrandAmber else MaterialTheme.colorScheme.primary,
                        size = 40.dp,
                        iconSize = 20.dp,
                        cornerRadius = 12.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = target.title.ifBlank { "(无标题)" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (target.isPinned) "当前已置顶" else "未置顶",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (target.isPinned) BrandAmber else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Prominent 2-column anti-procrastination quick bar right at top of sheet
                if (!target.isNote && target.status == TaskStatus.TODO) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = BrandAmber.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, BrandAmber.copy(alpha = 0.32f)),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    taskActionSheetTarget = null
                                    if (vm.checkTaskUnlockedOrPrompt(target.id, "开启 2 分钟秒杀")) {
                                        twoMinKillTarget = target
                                    }
                                }
                                .testTag("task_sheet_two_min_kill")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text("⚡ 2 分钟秒杀", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text("120秒清爽倒计时", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF7C3AED).copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, Color(0xFF7C3AED).copy(alpha = 0.30f)),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    taskActionSheetTarget = null
                                    procrastinationDetoxTarget = target
                                }
                                .testTag("task_sheet_emotion_detox")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text("🩺 拖延急救", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text("4种阻力对症处方", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                if (target.status != TaskStatus.ARCHIVED && target.status != TaskStatus.TRASHED) {
                    ListItem(
                        headlineContent = {
                            Text(
                                if (target.isPinned) "取消置顶" else "置顶任务",
                                fontWeight = FontWeight.Medium
                            )
                        },
                        supportingContent = {
                            Text(if (target.isPinned) "移回普通任务列表" else "固定在顶部「已置顶」分组并高亮标识")
                        },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.PushPin,
                                contentDescription = null,
                                tint = BrandAmber
                            )
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                val wasPinned = target.isPinned
                                taskActionSheetTarget = null
                                scope.launch {
                                    vm.repo.toggleTaskPin(target.id)
                                    vm.showMessage(if (wasPinned) "已取消置顶" else "已置顶「${target.title.ifBlank { "任务" }}」")
                                }
                            }
                            .testTag("task_sheet_pin")
                    )
                }
                if (!target.isNote && target.status != TaskStatus.ARCHIVED && target.status != TaskStatus.TRASHED) {
                    if (target.status == TaskStatus.TODO) {
                        ListItem(
                            headlineContent = { Text("先做 5 分钟（防拖延微启动）", fontWeight = FontWeight.SemiBold) },
                            supportingContent = { Text("零心理压力热身 5 分钟，进入状态后再顺势续跑番茄钟") },
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Default.Bolt,
                                    contentDescription = null,
                                    tint = BrandAmber
                                )
                            },
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    taskActionSheetTarget = null
                                    onStartFocusForTask(
                                        TaskFocusLaunchRequest(
                                            taskId = target.id,
                                            taskTitle = target.title.ifBlank { "(无标题)" },
                                            mode = TaskFocusLaunchMode.MICRO_5_MIN,
                                            countdownMinutes = 5
                                        )
                                    )
                                }
                                .testTag("task_sheet_micro_5min")
                        )
                        ListItem(
                            headlineContent = { Text("顺延到明天", fontWeight = FontWeight.Medium) },
                            supportingContent = { Text("减轻今日负担，放到明天从容处理") },
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Default.WbTwilight,
                                    contentDescription = null,
                                    tint = BrandTeal
                                )
                            },
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    taskActionSheetTarget = null
                                    scope.launch {
                                        val movedIds = vm.repo.batchPostponeTasksToTomorrowIds(
                                            ids = setOf(target.id),
                                            tomorrow = today.plusDays(1)
                                        )
                                        if (movedIds.isNotEmpty()) {
                                            vm.prefs.incrementTaskPostponeCounts(movedIds)
                                            vm.showMessage("已将「${target.title.ifBlank { "任务" }}」顺延到明天")
                                        }
                                    }
                                }
                                .testTag("task_sheet_push_tomorrow")
                        )
                    }
                    if (!target.isNote && target.status == TaskStatus.TODO) {
                        ListItem(
                            headlineContent = { Text("排入日程（时间盒）", fontWeight = FontWeight.Medium) },
                            supportingContent = { Text("自动寻找空闲时段，直接排入日视图时间轴") },
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Default.EventAvailable,
                                    contentDescription = null,
                                    tint = BrandTeal
                                )
                            },
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    taskActionSheetTarget = null
                                    quickTimeboxTarget = target
                                }
                                .testTag("task_sheet_timebox")
                        )
                    }
                    ListItem(
                        headlineContent = { Text("开始专注", fontWeight = FontWeight.Medium) },
                        supportingContent = { Text("以此任务为目标开启番茄钟、正计时或倒计时") },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.PlayCircleOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                taskActionSheetTarget = null
                                focusLaunchTarget = target
                            }
                            .testTag("task_sheet_focus")
                    )
                    val isDone = target.status == TaskStatus.DONE
                    ListItem(
                        headlineContent = {
                            Text(if (isDone) "标记为未完成" else "标记为已完成", fontWeight = FontWeight.Medium)
                        },
                        leadingContent = {
                            Icon(
                                imageVector = if (isDone) Icons.Default.Replay else Icons.Default.CheckCircleOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                taskActionSheetTarget = null
                                vm.toggleTaskCompletion(target.id)
                            }
                            .testTag("task_sheet_complete")
                    )
                }
                ListItem(
                    headlineContent = { Text("编辑详情", fontWeight = FontWeight.Medium) },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            taskActionSheetTarget = null
                            onOpenTaskEditor(target.id)
                        }
                        .testTag("task_sheet_edit")
                )
                if (target.status != TaskStatus.TRASHED) {
                    ListItem(
                        headlineContent = {
                            Text(
                                "删除任务",
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.error
                            )
                        },
                        supportingContent = { Text("移入回收站，可随时恢复") },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                taskActionSheetTarget = null
                                if (!target.recurrenceRule.isNullOrBlank()) {
                                    recurringDeleteTarget = target
                                } else {
                                    vm.deleteTaskWithUndo(target.id)
                                }
                            }
                            .testTag("task_sheet_delete")
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    focusLaunchTarget?.let { target ->
        val isExcluded = com.example.core.FocusGoalFilter.isTaskExcludedFromDailyGoal(
            taskId = target.id,
            title = target.title,
            tagsCsv = target.tagsCsv,
            excludedTaskIds = prefs.focusGoalExcludedTaskIds,
            excludedKeywords = prefs.focusGoalExcludedKeywords
        )
        com.example.ui.focus.TaskFocusModePickerSheet(
            taskId = target.id,
            taskTitle = target.title.ifBlank { "(无标题)" },
            pomodoroMinutes = prefs.focusPomodoroMinutes,
            isExcludedFromDailyGoal = isExcluded,
            onDismiss = { focusLaunchTarget = null },
            onLaunch = { req ->
                focusLaunchTarget = null
                onStartFocusForTask(req)
            }
        )
    }

    if (showClearCompletedConfirm) {
        ConfirmDialog(
            title = "清理已完成任务",
            message = "将把所有已完成的非重复任务移入回收站（保留重复任务与归档任务），你可以在回收站中随时恢复或彻底清理。",
            confirmText = "移入回收站",
            isDestructive = true,
            onDismiss = { showClearCompletedConfirm = false },
            onConfirm = {
                showClearCompletedConfirm = false
                scope.launch {
                    val moved = vm.repo.clearCompletedTasks()
                    vm.showMessage(if (moved > 0) "已将 $moved 项已完成任务移入回收站" else "暂无可清理的已完成任务")
                }
            }
        )
    }

    if (showViewPickerSheet) {
        TasksSmartFilterPickerSheet(
            currentFilter = smartFilter,
            isSmartFilterActive = isSmartViewActive,
            archivedTotalCount = totalArchivedCount,
            trashedTotalCount = totalTrashedCount,
            onSelect = { f ->
                showViewPickerSheet = false
                selectedSmartListId = null
                selectedListMode = null
                smartFilterName = f.name
                multiSelectMode = false
                selectedIds = emptySet()
            },
            onDismiss = { showViewPickerSheet = false }
        )
    }

    if (showListPickerSheet) {
        TasksListPickerSheet(
            selectedListMode = selectedListMode?.takeIf { it != -2L },
            selectedSmartListId = selectedSmartListId,
            lists = lists,
            listGroups = listGroups,
            smartLists = smartLists,
            onSelectListMode = { modeId ->
                showListPickerSheet = false
                selectedSmartListId = null
                selectedListMode = modeId
                multiSelectMode = false
                selectedIds = emptySet()
            },
            onSelectSmartList = { slId ->
                showListPickerSheet = false
                selectedListMode = null
                selectedSmartListId = slId
                multiSelectMode = false
                selectedIds = emptySet()
            },
            onOpenListManage = onOpenListManage,
            onDismiss = { showListPickerSheet = false }
        )
    }

    if (showSortPickerSheet) {
        TasksSortPickerSheet(
            currentOrder = prefs.taskSortOrder,
            ascending = prefs.taskSortAscending,
            onSelectOrder = { order ->
                showSortPickerSheet = false
                scope.launch {
                    vm.prefs.setTaskSortOrder(order)
                    vm.prefs.setTaskSortAscending(false)
                }
            },
            onToggleAscending = {
                scope.launch { vm.prefs.setTaskSortAscending(!prefs.taskSortAscending) }
            },
            onDismiss = { showSortPickerSheet = false }
        )
    }

    if (showEmptyTrashConfirm) {
        val delayDays = prefs.trashPurgeDelayDays
        val retentionHint = if (delayDays > 0) {
            "清除后将先隐藏保留 $delayDays 天，到期后自动彻底清理（期间可在「设置 → 数据与备份」中调整天数或找回）。"
        } else {
            "此操作将立即彻底删除，无法撤销。"
        }
        val taskRewardHint = "\n已完成任务的拾光豆、连胜与成就进度将被永久保留。"
        val emptyTitle = if (trashScope == UnifiedTrashScope.ALL) "清空全部回收站" else "清空${trashScope.label}回收站"
        val emptyMsg = when (trashScope) {
            UnifiedTrashScope.ALL -> "确定清除回收站内的全部 $totalTrashedCount 项记录（包含任务、日程、习惯、倒计时、课程）？$retentionHint$taskRewardHint"
            UnifiedTrashScope.TASKS -> "确定清除回收站内的全部 $trashedTasksCount 项任务及其子任务与附件？$retentionHint$taskRewardHint"
            UnifiedTrashScope.EVENTS -> "确定清除回收站内的全部 ${trashedEvents.size} 条日程？$retentionHint"
            UnifiedTrashScope.HABITS -> "确定清除回收站内的全部 ${trashedHabits.size} 个习惯及历史打卡记录？$retentionHint"
            UnifiedTrashScope.COUNTDOWNS -> "确定清除回收站内的全部 ${trashedCountdowns.size} 项倒计时？$retentionHint"
            UnifiedTrashScope.COURSES -> "确定清除回收站内的全部 ${trashedCourses.size} 门课程？$retentionHint"
        }
        ConfirmDialog(
            title = emptyTitle,
            message = emptyMsg,
            confirmText = if (delayDays > 0) "确认清除" else "彻底清空",
            isDestructive = true,
            onDismiss = { showEmptyTrashConfirm = false },
            onConfirm = {
                showEmptyTrashConfirm = false
                multiSelectMode = false
                selectedIds = emptySet()
                when (trashScope) {
                    UnifiedTrashScope.ALL -> {
                        if (trashedTasksCount > 0) vm.emptyTrash()
                        if (trashedEvents.isNotEmpty()) vm.emptyEventTrash()
                        if (trashedHabits.isNotEmpty()) vm.emptyHabitTrash()
                        if (trashedCountdowns.isNotEmpty()) vm.emptyCountdownTrash()
                        if (trashedCourses.isNotEmpty()) vm.emptyCourseTrash()
                    }
                    UnifiedTrashScope.TASKS -> vm.emptyTrash()
                    UnifiedTrashScope.EVENTS -> vm.emptyEventTrash()
                    UnifiedTrashScope.HABITS -> vm.emptyHabitTrash()
                    UnifiedTrashScope.COUNTDOWNS -> vm.emptyCountdownTrash()
                    UnifiedTrashScope.COURSES -> vm.emptyCourseTrash()
                }
            }
        )
    }

    permanentDeleteTarget?.let { target ->
        val delayDays = prefs.trashPurgeDelayDays
        val msg = if (delayDays > 0) {
            "确定从回收站清除「${target.title}」？清除后将先隐藏保留 $delayDays 天，到期后自动彻底清理。已获得的拾光豆与成就进度不受影响。"
        } else {
            "确定立即永久删除「${target.title}」及其子任务与附件？此操作无法撤销，但已获得的拾光豆与成就进度不受影响。"
        }
        ConfirmDialog(
            title = if (delayDays > 0) "清除回收站任务" else "彻底删除任务",
            message = msg,
            confirmText = if (delayDays > 0) "确认清除" else "彻底删除",
            isDestructive = true,
            onDismiss = { permanentDeleteTarget = null },
            onConfirm = {
                val id = target.id
                permanentDeleteTarget = null
                vm.permanentlyDeleteTask(id)
            }
        )
    }

    permanentDeleteEventTarget?.let { target ->
        val delayDays = prefs.trashPurgeDelayDays
        val msg = if (delayDays > 0) {
            "「${target.title}」将从回收站隐藏保留 $delayDays 天，到期后自动彻底清理。"
        } else {
            "「${target.title}」将被立即永久移除，无法恢复。"
        }
        ConfirmDialog(
            title = if (delayDays > 0) "清除回收站日程" else "彻底删除日程",
            message = msg,
            confirmText = if (delayDays > 0) "确认清除" else "彻底删除",
            isDestructive = true,
            onDismiss = { permanentDeleteEventTarget = null },
            onConfirm = {
                val id = target.id
                permanentDeleteEventTarget = null
                vm.deleteEventPermanently(id)
            }
        )
    }

    permanentDeleteHabitTarget?.let { target ->
        val delayDays = prefs.trashPurgeDelayDays
        val msg = if (delayDays > 0) {
            "「${target.name}」将从回收站隐藏保留 $delayDays 天，到期后自动彻底清理。"
        } else {
            "「${target.name}」及其全部打卡历史将被立即永久移除，无法恢复。"
        }
        ConfirmDialog(
            title = if (delayDays > 0) "清除回收站习惯" else "彻底删除习惯",
            message = msg,
            confirmText = if (delayDays > 0) "确认清除" else "彻底删除",
            isDestructive = true,
            onDismiss = { permanentDeleteHabitTarget = null },
            onConfirm = {
                val id = target.id
                permanentDeleteHabitTarget = null
                vm.deleteHabitPermanently(id)
            }
        )
    }

    permanentDeleteCountdownTarget?.let { target ->
        val delayDays = prefs.trashPurgeDelayDays
        val msg = if (delayDays > 0) {
            "「${target.name}」将从回收站隐藏保留 $delayDays 天，到期后自动彻底清理。"
        } else {
            "「${target.name}」将被立即永久移除，无法恢复。"
        }
        ConfirmDialog(
            title = if (delayDays > 0) "清除回收站倒计时" else "彻底删除倒计时",
            message = msg,
            confirmText = if (delayDays > 0) "确认清除" else "彻底删除",
            isDestructive = true,
            onDismiss = { permanentDeleteCountdownTarget = null },
            onConfirm = {
                val id = target.id
                permanentDeleteCountdownTarget = null
                vm.deleteCountdownPermanently(id)
            }
        )
    }

    permanentDeleteCourseTarget?.let { target ->
        val delayDays = prefs.trashPurgeDelayDays
        val msg = if (delayDays > 0) {
            "「${target.name}」将从回收站隐藏保留 $delayDays 天，到期后自动彻底清理。"
        } else {
            "「${target.name}」将被立即永久移除，无法恢复。"
        }
        ConfirmDialog(
            title = if (delayDays > 0) "清除回收站课程" else "彻底删除课程",
            message = msg,
            confirmText = if (delayDays > 0) "确认清除" else "彻底删除",
            isDestructive = true,
            onDismiss = { permanentDeleteCourseTarget = null },
            onConfirm = {
                val id = target.id
                permanentDeleteCourseTarget = null
                vm.deleteCoursePermanently(id)
            }
        )
    }

    if (showBatchActionsSheet && multiSelectMode && selectedIds.isNotEmpty()) {
        ModalBottomSheet(
            onDismissRequest = { showBatchActionsSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Checklist,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "已选择 ${selectedIds.size} 项任务",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                if (isTrashView) {
                    ListItem(
                        headlineContent = { Text("恢复所选任务", fontWeight = FontWeight.Medium) },
                        supportingContent = { Text("将所选任务从回收站还原回原清单") },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.RestoreFromTrash,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                val target = selectedIds
                                showBatchActionsSheet = false
                                multiSelectMode = false
                                selectedIds = emptySet()
                                scope.launch {
                                    vm.repo.batchRestoreTasksFromTrash(target)
                                    vm.showMessage("已恢复 ${target.size} 项任务")
                                }
                            }
                            .testTag("batch_sheet_restore")
                    )
                    ListItem(
                        headlineContent = {
                            Text(
                                if (prefs.trashPurgeDelayDays > 0) "清除所选任务" else "彻底删除",
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.error
                            )
                        },
                        supportingContent = {
                            Text(
                                if (prefs.trashPurgeDelayDays > 0) "从回收站隐藏并按保留期自动彻底清理" else "立即永久删除所选任务，无法恢复"
                            )
                        },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.DeleteForever,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                showBatchActionsSheet = false
                                showBatchDeleteConfirm = true
                            }
                            .testTag("batch_sheet_delete_forever")
                    )
                } else if (isArchiveView) {
                    ListItem(
                        headlineContent = { Text("取消归档（恢复为待办）", fontWeight = FontWeight.Medium) },
                        supportingContent = { Text("将所选归档任务恢复回原清单待办") },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.Unarchive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                val target = selectedIds
                                showBatchActionsSheet = false
                                multiSelectMode = false
                                selectedIds = emptySet()
                                scope.launch {
                                    val restored = vm.repo.batchRestoreArchivedTasks(target)
                                    vm.showMessage(if (restored > 0) "已取消归档 $restored 项任务" else "所选项目无需取消归档")
                                }
                            }
                            .testTag("batch_sheet_unarchive")
                    )
                    ListItem(
                        headlineContent = { Text("移动到清单", fontWeight = FontWeight.Medium) },
                        supportingContent = { Text("将所选任务统一移动至收集箱或指定清单") },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.DriveFileMove,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                showBatchActionsSheet = false
                                showBatchMoveDialog = true
                            }
                            .testTag("batch_move_btn")
                    )
                    ListItem(
                        headlineContent = {
                            Text(
                                "移入回收站",
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.error
                            )
                        },
                        supportingContent = { Text("暂时移出归档列表，可在回收站随时恢复") },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                showBatchActionsSheet = false
                                showBatchDeleteConfirm = true
                            }
                            .testTag("batch_delete_btn")
                    )
                } else {
                    if (!isDoneView) {
                        ListItem(
                            headlineContent = { Text("标记为已完成", fontWeight = FontWeight.Medium) },
                            supportingContent = { Text("一键勾选完成当前选中的所有待办任务") },
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Default.DoneAll,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    val target = selectedIds
                                    showBatchActionsSheet = false
                                    scope.launch {
                                        val (completedCount, blockedCount) = vm.repo.batchCompleteTasks(target)
                                        val msg = when {
                                            blockedCount > 0 && completedCount > 0 ->
                                                "已完成 $completedCount 项任务，另有 $blockedCount 项受前置任务锁定未完成"
                                            blockedCount > 0 ->
                                                "🔒 所选 $blockedCount 项任务均受前置任务锁定，请先完成前置任务"
                                            completedCount > 0 ->
                                                "已完成 $completedCount 项任务"
                                            else ->
                                                "所选项目无可完成的待办任务"
                                        }
                                        vm.showMessage(msg)
                                        multiSelectMode = false
                                        selectedIds = emptySet()
                                    }
                                }
                                .testTag("batch_sheet_complete")
                        )
                        ListItem(
                            headlineContent = { Text("修改截止日期", fontWeight = FontWeight.Medium) },
                            supportingContent = { Text("统一调整为今天、明天、下周一或清除日期") },
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Default.CalendarMonth,
                                    contentDescription = null,
                                    tint = BrandTeal
                                )
                            },
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    showBatchActionsSheet = false
                                    showBatchDateDialog = true
                                }
                                .testTag("batch_reschedule_btn")
                        )
                    }
                    ListItem(
                        headlineContent = { Text("设置四象限", fontWeight = FontWeight.Medium) },
                        supportingContent = { Text("批量归类为重要紧急、重要、紧急或普通") },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.GridView,
                                contentDescription = null,
                                tint = BrandAmber
                            )
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                showBatchActionsSheet = false
                                showBatchQuadrantDialog = true
                            }
                            .testTag("batch_quadrant_btn")
                    )
                    ListItem(
                        headlineContent = { Text("移动到清单", fontWeight = FontWeight.Medium) },
                        supportingContent = { Text("将所选任务统一移动至收集箱或指定清单") },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.DriveFileMove,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                showBatchActionsSheet = false
                                showBatchMoveDialog = true
                            }
                            .testTag("batch_move_btn")
                    )
                    ListItem(
                        headlineContent = {
                            Text(
                                "移入回收站",
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.error
                            )
                        },
                        supportingContent = { Text("暂时移出列表，可在回收站随时恢复") },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                showBatchActionsSheet = false
                                showBatchDeleteConfirm = true
                            }
                            .testTag("batch_delete_btn")
                    )
                }
            }
        }
    }

    if (showBatchDeleteConfirm) {
        val delayDays = prefs.trashPurgeDelayDays
        ConfirmDialog(
            title = if (isTrashView) (if (delayDays > 0) "批量清除回收站" else "批量彻底删除") else "移入回收站",
            message = if (isTrashView) {
                if (delayDays > 0) {
                    "确定从回收站清除已选中的 ${selectedIds.size} 项任务？清除后将先隐藏保留 $delayDays 天再自动清理，已获得的拾光豆与成就进度不受影响。"
                } else {
                    "确定立即永久删除已选中的 ${selectedIds.size} 项任务及其子任务与附件？此操作无法撤销，已获得的拾光豆与成就进度不受影响。"
                }
            } else {
                "确定将已选中的 ${selectedIds.size} 项任务移入回收站？你可以随时在回收站中恢复。"
            },
            confirmText = if (isTrashView) (if (delayDays > 0) "确认清除" else "彻底删除") else "移入回收站",
            isDestructive = true,
            onDismiss = { showBatchDeleteConfirm = false },
            onConfirm = {
                showBatchDeleteConfirm = false
                val target = selectedIds
                multiSelectMode = false
                selectedIds = emptySet()
                scope.launch {
                    if (isTrashView) {
                        vm.repo.batchDeleteTasks(target)
                        val msg = if (delayDays > 0) {
                            "已隐藏 ${target.size} 项任务，${delayDays}天后自动彻底清理"
                        } else {
                            "已彻底删除 ${target.size} 项任务"
                        }
                        vm.showMessage(msg)
                    } else {
                        vm.repo.batchMoveTasksToTrash(target)
                        vm.showMessage("已将 ${target.size} 项任务移入回收站")
                    }
                }
            }
        )
    }

    if (showBatchMoveDialog) {
        AlertDialog(
            onDismissRequest = { showBatchMoveDialog = false },
            title = { Text("移动到清单") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            val target = selectedIds
                            showBatchMoveDialog = false
                            multiSelectMode = false
                            selectedIds = emptySet()
                            scope.launch {
                                vm.repo.batchMoveTasksToList(target, null)
                                vm.showMessage("已移动到收集箱")
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("收集箱") }
                    lists.filter { !it.isDefault }.forEach { l ->
                        TextButton(
                            onClick = {
                                val target = selectedIds
                                showBatchMoveDialog = false
                                multiSelectMode = false
                                selectedIds = emptySet()
                                scope.launch {
                                    vm.repo.batchMoveTasksToList(target, l.id)
                                    vm.showMessage("已移动到「${l.name}」")
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(l.name) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBatchMoveDialog = false }) { Text("取消") }
            }
        )
    }

    if (showBatchDateDialog) {
        val nextMonday = remember(today) {
            val daysToNextMon = ((8 - today.dayOfWeekIso()) % 7).let { if (it == 0) 7 else it }
            today.plusDays(daysToNextMon)
        }
        val dateChoices = remember(today, nextMonday) {
            listOf(
                Triple("今天 (${today.month}/${today.day})", today.toMillisAt(9, 0), true),
                Triple("明天 (${today.plusDays(1).month}/${today.plusDays(1).day})", today.plusDays(1).toMillisAt(9, 0), true),
                Triple("下周一 (${nextMonday.month}/${nextMonday.day})", nextMonday.toMillisAt(9, 0), true),
                Triple("清除日期（待定）", null, false)
            )
        }
        AlertDialog(
            onDismissRequest = { showBatchDateDialog = false },
            title = { Text("批量修改日期") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    dateChoices.forEachIndexed { idx, (label, dueMs, allDay) ->
                        TextButton(
                            onClick = {
                                val target = selectedIds
                                showBatchDateDialog = false
                                multiSelectMode = false
                                selectedIds = emptySet()
                                scope.launch {
                                    val updated = vm.repo.batchRescheduleTasks(target, dueMs, allDay)
                                    val skipped = target.size - updated
                                    val msg = when {
                                        updated == 0 -> "所选项目无可改期的待办任务"
                                        skipped > 0 && dueMs == null -> "已清除 $updated 项待办任务日期（跳过 $skipped 项非待办/笔记）"
                                        skipped > 0 -> "已将 $updated 项待办任务改期为$label（跳过 $skipped 项非待办/笔记）"
                                        dueMs == null -> "已清除 $updated 项任务的日期"
                                        else -> "已将 $updated 项任务改期为$label"
                                    }
                                    vm.showMessage(msg)
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("batch_date_opt_$idx")
                        ) { Text(label) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBatchDateDialog = false }) { Text("取消") }
            }
        )
    }

    if (showBatchQuadrantDialog) {
        val quadChoices = remember {
            listOf(
                TaskQuadrant.URGENT_IMPORTANT to "重要紧急",
                TaskQuadrant.IMPORTANT to "重要",
                TaskQuadrant.URGENT to "紧急",
                TaskQuadrant.NORMAL to "普通"
            )
        }
        AlertDialog(
            onDismissRequest = { showBatchQuadrantDialog = false },
            title = { Text("批量设置四象限") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    quadChoices.forEach { (q, label) ->
                        TextButton(
                            onClick = {
                                val target = selectedIds
                                showBatchQuadrantDialog = false
                                multiSelectMode = false
                                selectedIds = emptySet()
                                scope.launch {
                                    val updated = vm.repo.batchUpdateTasksQuadrant(target, q)
                                    val skipped = target.size - updated
                                    val msg = when {
                                        updated == 0 -> "所选项目均为笔记，无需设置四象限"
                                        skipped > 0 -> "已将 $updated 项任务设为「$label」（跳过 $skipped 项笔记）"
                                        else -> "已将 $updated 项任务设为「$label」"
                                    }
                                    vm.showMessage(msg)
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("batch_quad_opt_$q")
                        ) { Text(label) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBatchQuadrantDialog = false }) { Text("取消") }
            }
        )
    }

    quickTimeboxTarget?.let { target ->
        val estDur = ((estimatedPomosMap[target.id] ?: 1) * prefs.focusPomodoroMinutes).coerceIn(25, 120)
        QuickTimeboxTaskDialog(
            taskTitle = target.title,
            taskDueAt = target.dueAt,
            today = today,
            defaultDurationMinutes = estDur,
            events = events,
            busyBlocks = busyBlocks,
            courses = courses,
            periodTimes = periodTimes,
            semesterStartDateIso = prefs.semesterStartDateIso,
            dailyRoutineJson = prefs.dailyRoutineJson,
            onDismiss = { quickTimeboxTarget = null },
            onConfirm = { date, startMin, endMin ->
                quickTimeboxTarget = null
                scope.launch {
                    val ev = CalendarEventEntity(
                        title = com.example.core.TimeboxEventUtil.formatTitle(target.title),
                        startTime = date.toMillisAt(startMin / 60, startMin % 60),
                        endTime = date.toMillisAt(endMin / 60, endMin % 60),
                        isAllDay = false,
                        notes = com.example.core.TimeboxEventUtil.formatNotes(target.id),
                        reminderOffsetsCsv = "5"
                    )
                    val savedId = vm.repo.saveEvent(ev)
                    vm.repo.getEventById(savedId)?.let { vm.systemCalendarSync.writeBackIfEnabled(it) }
                    val slotLabel = com.example.core.TimeboxSlot(startMin, endMin).formatRange()
                    vm.showMessage("已将「${target.title.ifBlank { "任务" }}」排入 ${date.month}/${date.day} $slotLabel")
                }
            }
        )
    }

    recurringDeleteTarget?.let { target ->
        RecurringDeleteScopeDialog(
            title = "删除重复任务",
            onDismiss = { recurringDeleteTarget = null },
            onSelectScope = { scopeInt ->
                recurringDeleteTarget = null
                val instDate = target.dueAt?.let { DateTimeUtil.fromMillis(it) } ?: DateTimeUtil.today()
                scope.launch {
                    val res = vm.repo.deleteRecurringTaskScope(target.id, instDate, scopeInt)
                    if (res.trashedSnapshot != null) {
                        vm.showUndo(res.trashedSnapshot)
                    } else if (res.message != null) {
                        vm.showMessage(res.message)
                    } else if (res.ok) {
                        vm.showMessage("已删除重复任务")
                    }
                }
            }
        )
    }

    if (showStreakDetailSheet) {
        DisciplineStreakDetailSheet(
            streak = streakInfo,
            todayIso = todayIso,
            onUseShieldForDate = { dateIso ->
                showStreakDetailSheet = false
                scope.launch {
                    vm.prefs.addStreakShieldDate(dateIso)
                    vm.showMessage(
                        if (dateIso == todayIso) "已开启今日休整护盾，好好放松一下吧"
                        else "已消耗 1 张保护盾，成功挽回 $dateIso 连胜！"
                    )
                }
            },
            onDismiss = { showStreakDetailSheet = false }
        )
    }

    if (showMitPickerSheet) {
        val candidates = remember(tasks, subtasksByTask, mitHighlightTaskIdsToday) {
            tasks
                .filter { task ->
                    !task.isNote &&
                        task.status != TaskStatus.ARCHIVED &&
                        task.status != TaskStatus.TRASHED &&
                        task.status != TaskStatus.PURGED_HIDDEN &&
                        (task.status == TaskStatus.TODO ||
                            task.id in mitHighlightTaskIdsToday ||
                            subtasksByTask[task.id].orEmpty().any { !it.isDone })
                }
                .sortedWith(
                    compareByDescending<TaskEntity> { it.id in mitHighlightTaskIdsToday }
                        .thenByDescending { it.isPinned }
                        .thenByDescending { it.effectivePriority() }
                        .thenBy { it.dueAt ?: Long.MAX_VALUE }
                )
        }
        TodayMitPickerSheet(
            candidateTasks = candidates,
            subtasksByTask = subtasksByTask,
            initialSelectedIds = mitItemsToday.map { it.mitId },
            lockedDoneItems = lockedDoneMitItems,
            lockedDeletedSnapshots = deletedDoneMitSnaps,
            onDismiss = { showMitPickerSheet = false },
            onCreateAndPinTask = { title ->
                val newId = vm.repo.saveTask(
                    TaskEntity(
                        title = title,
                        dueAt = today.toMillisAt(18, 0),
                        isAllDay = true,
                        priority = TaskPriority.HIGH
                    )
                )
                newId
            },
            onConfirmSelection = { ids ->
                showMitPickerSheet = false
                scope.launch {
                    vm.repo.updateDailyMit(todayIso, ids)
                    vm.showMessage(if (ids.isEmpty()) "已清空今日焦点" else "已锁定 ${ids.size} 件今日焦点大事")
                }
            }
        )
    }

    if (showOverdueReliefSheet && overdueTodoTasks.isNotEmpty()) {
        val overdueIds = remember(overdueTodoTasks) { overdueTodoTasks.map { it.id }.toSet() }
        OverdueReliefSheet(
            overdueCount = overdueIds.size,
            onMoveAllToToday = {
                showOverdueReliefSheet = false
                scope.launch {
                    val movedIds = vm.repo.batchRescheduleTasksPreservingTimeIds(overdueIds, today, defaultAllDayHour = 18)
                    if (movedIds.isNotEmpty()) {
                        vm.prefs.incrementTaskPostponeCounts(movedIds)
                    }
                    vm.showMessage("已将 ${movedIds.size} 项逾期任务轻装顺延至今天")
                }
            },
            onMoveAllToTomorrow = {
                showOverdueReliefSheet = false
                scope.launch {
                    val movedIds = vm.repo.batchPostponeTasksToTomorrowIds(overdueIds, today.plusDays(1))
                    if (movedIds.isNotEmpty()) {
                        vm.prefs.incrementTaskPostponeCounts(movedIds)
                    }
                    vm.showMessage("已将 ${movedIds.size} 项逾期任务顺延至明天")
                }
            },
            onClearDueToInbox = {
                showOverdueReliefSheet = false
                scope.launch {
                    val n = vm.repo.batchRescheduleTasks(overdueIds, null, isAllDay = false)
                    vm.showMessage("已取消 $n 项任务的逾期截止日，放回待定")
                }
            },
            onDismiss = { showOverdueReliefSheet = false }
        )
    }

    if (showEveningWindDownSheet) {
        val habitFreezes by vm.habitFreezes.collectAsStateWithLifecycle()
        val windDownSummary = remember(
            tasks,
            subtasks,
            completedTaskRecords,
            focusSessions,
            habits,
            habitLogs,
            habitFreezes,
            prefs.dailyMitDateIso,
            prefs.dailyMitTaskIds,
            prefs.dailyMitDoneSnapshotsJson,
            prefs.eveningReflectionsJson,
            today
        ) {
            MotivationEngine.computeDailyWindDownSummary(
                tasks = tasks,
                focusSessions = focusSessions,
                habits = habits,
                habitLogs = habitLogs,
                habitFreezes = habitFreezes,
                mitDateIso = prefs.dailyMitDateIso,
                mitTaskIds = prefs.dailyMitTaskIds,
                reflectionsJson = prefs.eveningReflectionsJson,
                today = today,
                completedRecords = completedTaskRecords,
                mitDoneSnapshotsJson = prefs.dailyMitDoneSnapshotsJson,
                subtasks = subtasks
            )
        }
        val tomorrowIso = remember(today) { today.plusDays(1).toIsoString() }
        val dominoCandidates = remember(tasks) {
            tasks.filter { !it.isNote && it.status == TaskStatus.TODO }
                .sortedWith(compareByDescending<TaskEntity> { it.effectivePriority() }.thenBy { it.dueAt ?: Long.MAX_VALUE })
                .take(6)
        }
        EveningWindDownSheet(
            summary = windDownSummary,
            streak = streakInfo,
            windDownTimeHm = prefs.eveningWindDownTimeHm,
            todayNotToDoRules = todayNotToDoRules,
            onToggleNotToDoKept = { rule ->
                scope.launch {
                    vm.prefs.toggleNotToDoRuleKept(rule.id)
                }
            },
            tomorrowDominoCandidates = dominoCandidates,
            initialDominoTitle = if (prefs.nextMorningDominoDateIso == tomorrowIso) prefs.nextMorningDominoTitle else "",
            initialDominoTaskId = if (prefs.nextMorningDominoDateIso == tomorrowIso) prefs.nextMorningDominoTaskId else 0L,
            initialDominoFirstStep = if (prefs.nextMorningDominoDateIso == tomorrowIso) prefs.nextMorningDominoFirstStep else "",
            onSaveTomorrowDomino = { taskId, title, step ->
                scope.launch {
                    if (title.isBlank()) {
                        vm.prefs.clearNextMorningDomino()
                    } else {
                        vm.prefs.setNextMorningDomino(tomorrowIso, taskId, title, step)
                    }
                }
            },
            equippedSeal = equippedSeal,
            onCarryOverUnfinishedToTomorrow = {
                val ids = windDownSummary.unfinishedTodayTasks.map { it.id }.toSet()
                if (ids.isNotEmpty()) {
                    scope.launch {
                        val movedIds = vm.repo.batchPostponeTasksToTomorrowIds(ids, today.plusDays(1))
                        if (movedIds.isNotEmpty()) {
                            vm.prefs.incrementTaskPostponeCounts(movedIds)
                        }
                        vm.showMessage("已将 ${movedIds.size} 项未完成任务顺延到明天，安心休息吧")
                    }
                }
            },
            onUpdateWindDownTime = { hm ->
                scope.launch {
                    vm.prefs.setEveningWindDownTime(hm)
                    com.example.system.RitualReminderScheduler.syncKind(context, vm.prefs.getSnapshot(), com.example.system.RitualReminderScheduler.KIND_EVENING)
                    vm.showMessage("已将晚间收尾提醒时段调整为 $hm")
                }
            },
            onSaveReflection = { rating, note ->
                showEveningWindDownSheet = false
                scope.launch {
                    vm.prefs.saveEveningReflection(todayIso, rating, note)
                    vm.showMessage("今日收尾复盘已保存，晚安 ✨")
                }
            },
            onShareResultMessage = { msg -> vm.showMessage(msg) },
            onDismiss = { showEveningWindDownSheet = false }
        )
    }

    if (showMorningStartSheet) {
        val morningCandidates = remember(tasks, subtasksByTask, mitHighlightTaskIdsToday, today) {
            val endMs = today.toEndOfDayMillis()
            tasks.filter { task ->
                !task.isNote &&
                    task.status != TaskStatus.ARCHIVED &&
                    task.status != TaskStatus.TRASHED &&
                    task.status != TaskStatus.PURGED_HIDDEN &&
                    (task.status == TaskStatus.TODO ||
                        task.id in mitHighlightTaskIdsToday ||
                        subtasksByTask[task.id].orEmpty().any { !it.isDone })
            }
                .sortedWith(
                    compareByDescending<TaskEntity> { it.id in mitHighlightTaskIdsToday }
                        .thenByDescending { it.dueAt != null && it.dueAt <= endMs }
                        .thenByDescending { it.effectivePriority() }
                        .thenBy { it.dueAt ?: Long.MAX_VALUE }
                )
        }
        MorningStartSheet(
            initialEnergy = todayMorningEnergy ?: com.example.core.MorningEnergyLevel.STEADY,
            dayLoad = todayDayLoad,
            candidateTasks = morningCandidates,
            subtasksByTask = subtasksByTask,
            initialMitIds = mitItemsToday.map { it.mitId },
            lockedDoneItems = lockedDoneMitItems,
            lockedDeletedSnapshots = deletedDoneMitSnaps,
            currentPomodoroMinutes = prefs.focusPomodoroMinutes,
            onConfirm = { energy, pickedMitIds, applyPomo ->
                showMorningStartSheet = false
                scope.launch {
                    vm.prefs.setMorningEnergy(todayIso, energy.code)
                    vm.repo.updateDailyMit(todayIso, pickedMitIds)
                    if (applyPomo != null) {
                        vm.prefs.updateFocusConfig(pomodoro = applyPomo)
                    }
                    val pomoTip = if (applyPomo != null) "，番茄钟已设为 ${applyPomo} 分钟" else ""
                    vm.showMessage("已以「${energy.label}」定调今日$pomoTip ✨")
                }
            },
            onDismiss = { showMorningStartSheet = false }
        )
    }

    if (showRewardShopSheet) {
        com.example.ui.stats.RewardShopSheet(
            wallet = rewardWallet,
            shopItems = rewardShopItems,
            onRedeemItem = { item ->
                scope.launch {
                    val ok = vm.redeemRewardItem(item)
                    if (ok) {
                        vm.showMessage("已兑换「${item.emoji} ${item.title}」(-${item.cost} 拾光豆)，好好犒劳自己吧！")
                    } else {
                        vm.showMessage("拾光豆余额不足")
                    }
                }
            },
            onAddCustomItem = { emoji, title, cost ->
                scope.launch {
                    val newItem = com.example.core.RewardShopItem(
                        id = "custom_${System.currentTimeMillis()}",
                        emoji = emoji,
                        title = title,
                        cost = cost,
                        isCustom = true
                    )
                    vm.prefs.addRewardShopItem(newItem)
                    vm.showMessage("已添加自定义犒劳「$emoji $title」")
                }
            },
            onDeleteItem = { item ->
                scope.launch {
                    vm.prefs.deleteRewardShopItem(item.id)
                    vm.showMessage("已删除「${item.title}」")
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
            onDismiss = { showRewardShopSheet = false }
        )
    }

    if (showInboxTriageSheet) {
        val userLists = remember(lists) { lists.filter { !it.isDefault } }
        InboxZeroTriageSheet(
            inboxTasks = inboxTodoTasks,
            userLists = userLists,
            onScheduleToday = { task ->
                scope.launch {
                    vm.repo.batchRescheduleTasks(setOf(task.id), today.toMillisAt(18, 0), isAllDay = true)
                }
            },
            onScheduleTomorrow = { task ->
                scope.launch {
                    vm.repo.batchRescheduleTasks(setOf(task.id), today.plusDays(1).toMillisAt(9, 0), isAllDay = true)
                }
            },
            onMoveToList = { task, listId ->
                scope.launch {
                    vm.repo.saveTask(task.copy(listId = listId, sectionId = null))
                }
            },
            onQuickComplete = { task ->
                vm.toggleTaskCompletion(task.id)
            },
            onStartTwoMinKill = { task ->
                showInboxTriageSheet = false
                if (vm.checkTaskUnlockedOrPrompt(task.id, "开启 2 分钟秒杀")) {
                    twoMinKillTarget = task
                }
            },
            onTrash = { task ->
                vm.deleteTaskWithUndo(task.id)
            },
            onAllCleared = {
                scope.launch {
                    val granted = vm.prefs.addUnplannedWinOncePerDay(todayIso, "清空收集箱（Inbox Zero）")
                    if (granted) {
                        vm.showMessage("🎉 收集箱已清零，奖励 +5 拾光豆！")
                    } else {
                        vm.showMessage("🎉 收集箱已清零（今日清空奖励已领取）")
                    }
                }
            },
            onDismiss = { showInboxTriageSheet = false }
        )
    }

    if (showWeeklyPlanningSheet) {
        val unscheduledOpenTasks = remember(tasks) {
            tasks.filter { !it.isNote && it.status == TaskStatus.TODO && it.dueAt == null }
                .sortedByDescending { it.effectivePriority() }
        }
        WeeklyPlanningSheet(
            today = today,
            weekStartDay = prefs.weekStartDay,
            initialBig3 = weeklyBig3,
            overdueTasks = overdueTodoTasks,
            unscheduledTasks = unscheduledOpenTasks,
            onPostponeTaskToDate = { task, targetDate ->
                scope.launch {
                    val prevDueDate = task.dueAt?.let { DateTimeUtil.fromMillis(it) }
                    val updated = vm.repo.batchRescheduleTasksPreservingTime(setOf(task.id), targetDate, defaultAllDayHour = 18)
                    if (updated > 0 && prevDueDate != null && targetDate > prevDueDate) {
                        vm.prefs.incrementTaskPostponeCounts(setOf(task.id))
                    }
                    vm.showMessage("已将「${task.title}」排入 ${targetDate.month}/${targetDate.day}")
                }
            },
            onClearTaskDueDate = { task ->
                scope.launch {
                    vm.repo.batchRescheduleTasks(setOf(task.id), null, isAllDay = false)
                    vm.showMessage("已将「${task.title}」放入待定")
                }
            },
            onSaveBig3 = { updated ->
                scope.launch {
                    vm.prefs.saveWeeklyBig3(
                        currentWeekIso,
                        com.example.core.RetentionAndRitualEngine.serializeWeeklyBig3(updated)
                    )
                    vm.showMessage("已保存本周 ${updated.size} 大主线 🗺️")
                }
            },
            onDismiss = { showWeeklyPlanningSheet = false }
        )
    }

    procrastinationDetoxTarget?.let { target ->
        ProcrastinationDetoxSheet(
            task = target,
            postponeCount = postponeCountMap[target.id] ?: 0,
            onAddMinimalFirstStep = { firstStepTitle ->
                scope.launch {
                    vm.repo.addSubtask(target.id, firstStepTitle)
                    vm.prefs.clearTaskPostponeCount(target.id)
                    vm.showMessage("🧩 已拆出 2 分钟起手动作，拖延阻力已解除！")
                }
            },
            onStartFiveMinFocus = {
                if (vm.checkTaskUnlockedOrPrompt(target.id, "开启专注")) {
                    scope.launch { vm.prefs.clearTaskPostponeCount(target.id) }
                    onStartFocusForTask(
                        TaskFocusLaunchRequest(
                            taskId = target.id,
                            taskTitle = target.title.ifBlank { "破冰任务" },
                            mode = TaskFocusLaunchMode.MICRO_5_MIN,
                            countdownMinutes = 5
                        )
                    )
                }
            },
            onStartTwoMinKill = {
                if (vm.checkTaskUnlockedOrPrompt(target.id, "开启 2 分钟秒杀")) {
                    twoMinKillTarget = target
                }
            },
            onStartBoredWhiteNoiseFocus = {
                if (vm.checkTaskUnlockedOrPrompt(target.id, "开启专注")) {
                    scope.launch { vm.prefs.clearTaskPostponeCount(target.id) }
                    onStartFocusForTask(
                        TaskFocusLaunchRequest(
                            taskId = target.id,
                            taskTitle = target.title.ifBlank { "轻番茄任务" },
                            mode = TaskFocusLaunchMode.COUNTDOWN,
                            countdownMinutes = 10,
                            enableWhiteNoise = true
                        )
                    )
                }
            },
            onDeferToTomorrow = {
                scope.launch {
                    val plan = TaskScheduleEngine.computeSwipePostponePlan(
                        currentDueAt = target.dueAt,
                        currentIsAllDay = target.isAllDay,
                        today = today
                    )
                    val updated = vm.repo.batchRescheduleTasksPreservingTime(
                        ids = setOf(target.id),
                        targetDate = plan.targetDate,
                        defaultAllDayHour = 9
                    )
                    if (updated > 0) {
                        val toast = if (plan.isTomorrow) {
                            "🪫 已温柔顺延至明天，今晚好好休息充电"
                        } else {
                            "🪫 已温柔顺延至 ${plan.targetDate.month}/${plan.targetDate.day}"
                        }
                        vm.showMessage(toast)
                    } else {
                        vm.showMessage("当前任务状态不可顺延")
                    }
                }
            },
            onReleaseToSomeday = {
                scope.launch {
                    vm.repo.batchRescheduleTasks(setOf(target.id), null, isAllDay = false)
                    vm.prefs.clearTaskPostponeCount(target.id)
                    vm.showMessage("🍃 已将「${target.title}」放入待定，轻装前行")
                }
            },
            onDismiss = { procrastinationDetoxTarget = null }
        )
    }

    if (showBatchAddSheet) {
        BatchTaskQuickAddSheet(
            today = today,
            lists = lists,
            initialListId = when {
                selectedListMode == -1L -> null
                selectedListMode != null && selectedListMode!! > 0L -> selectedListMode
                else -> prefs.defaultListId.takeIf { id -> id > 0L && lists.any { it.id == id && !it.isDefault } }
            },
            onCreateBatch = { drafts, targetListId ->
                scope.launch {
                    val savedIds = vm.repo.batchCreateTasks(
                        tasks = drafts.map { d ->
                            TaskEntity(
                                title = d.title,
                                listId = targetListId,
                                dueAt = d.dueAt,
                                isAllDay = d.isAllDay,
                                priority = d.priority,
                                tagsCsv = d.tagsCsv
                            )
                        },
                        defaultReminderOffsetMinutes = prefs.defaultReminderOffsetMinutes.takeIf { it >= 0 }
                    )
                    val estEntries = buildMap<Long, Int> {
                        savedIds.forEachIndexed { idx, savedId ->
                            val est = drafts.getOrNull(idx)?.estimatedPomodoros ?: 0
                            if (est > 0) put(savedId, est)
                        }
                    }
                    if (estEntries.isNotEmpty()) {
                        vm.prefs.setTaskEstimatedPomodorosBatch(estEntries)
                    }
                    vm.showMessage("📝 已一键创建 ${savedIds.size} 项任务！")
                }
            },
            onDismiss = { showBatchAddSheet = false }
        )
    }

    if (showNotToDoAddDialog) {
        NotToDoAddDialog(
            existingTitlesToday = todayNotToDoRules.map { it.title }.toSet(),
            onAddRule = { title ->
                val now = System.currentTimeMillis()
                val newRule = com.example.core.NotToDoRule(
                    id = "ntd_$now",
                    dateIso = todayIso,
                    title = title,
                    kept = false,
                    createdAt = now
                )
                scope.launch {
                    vm.prefs.addNotToDoRules(listOf(newRule))
                    vm.showMessage("🛡️ 已立下今日守戒「$title」")
                }
            },
            onDismiss = { showNotToDoAddDialog = false }
        )
    }

    twoMinKillTarget?.let { target ->
        TwoMinuteKillDialog(
            task = target,
            onMarkCompleted = {
                vm.toggleTaskCompletion(target.id)
            },
            onEscalateToFiveMinFocus = {
                onStartFocusForTask(
                    TaskFocusLaunchRequest(
                        taskId = target.id,
                        taskTitle = target.title.ifBlank { "破冰任务" },
                        mode = TaskFocusLaunchMode.MICRO_5_MIN,
                        countdownMinutes = 5
                    )
                )
            },
            onDismiss = { twoMinKillTarget = null }
        )
    }

    welcomeBackStatus?.let { status ->
        WelcomeBackSheet(
            status = status.copy(overdueTaskCount = overdueTodoTasks.size),
            onPackOverdueToSomeday = {
                val ids = overdueTodoTasks.map { it.id }.toSet()
                if (ids.isNotEmpty()) {
                    scope.launch {
                        vm.repo.batchRescheduleTasks(ids, null, isAllDay = false)
                    }
                }
            },
            onPackOverdueToTomorrow = {
                val ids = overdueTodoTasks.map { it.id }.toSet()
                if (ids.isNotEmpty()) {
                    scope.launch {
                        vm.repo.batchPostponeTasksToTomorrow(ids, today.plusDays(1))
                    }
                }
            },
            onCreateWarmupTask = { warmupTitle ->
                scope.launch {
                    vm.repo.saveTask(
                        TaskEntity(
                            title = warmupTitle,
                            dueAt = today.toMillisAt(18, 0),
                            isAllDay = true,
                            priority = TaskPriority.MEDIUM
                        )
                    )
                    vm.showMessage("🌿 热身任务已就位，点亮今天的火苗吧！")
                }
            },
            onDismiss = {
                welcomeBackStatus = null
                scope.launch { vm.prefs.dismissWelcomeBack(todayIso) }
            }
        )
    }

    if (showNowPickerSheet) {
        val nowPickerLockedNodeIds = remember(lockedTaskIds, blockingPrereqTitlesBySubtask) {
            buildSet {
                addAll(lockedTaskIds)
                blockingPrereqTitlesBySubtask.keys.forEach { subId ->
                    add(FocusGoalFilter.encodeSubtaskFocusId(subId))
                }
            }
        }
        NowPickerSheet(
            tasks = tasks,
            subtasksByTask = subtasksByTask,
            mitIdsToday = activeMitTaskIdsToday,
            estimatedPomos = estimatedPomosMap,
            postponeCounts = postponeCountMap,
            pomodoroMinutes = prefs.focusPomodoroMinutes,
            initialEnergyCode = todayMorningEnergy?.code ?: 1,
            today = today,
            onStartFiveMin = { task ->
                onStartFocusForTask(
                    TaskFocusLaunchRequest(
                        taskId = task.id,
                        taskTitle = task.title.ifBlank { "破冰任务" },
                        mode = TaskFocusLaunchMode.MICRO_5_MIN,
                        countdownMinutes = 5
                    )
                )
            },
            onStartFocus = { task, mins ->
                onStartFocusForTask(
                    TaskFocusLaunchRequest(
                        taskId = task.id,
                        taskTitle = task.title.ifBlank { "专注任务" },
                        mode = if (mins == prefs.focusPomodoroMinutes) TaskFocusLaunchMode.POMODORO else TaskFocusLaunchMode.COUNTDOWN,
                        countdownMinutes = mins
                    )
                )
            },
            onOpenTask = onOpenTaskEditor,
            onStartTwoMinKill = { task ->
                if (vm.checkTaskUnlockedOrPrompt(task.id, "开启 2 分钟秒杀")) {
                    twoMinKillTarget = task
                }
            },
            onOpenProcrastinationDetox = { task -> procrastinationDetoxTarget = task },
            lockedNodeIds = nowPickerLockedNodeIds,
            mitSubtaskIdsToday = activeMitSubtaskIdsToday,
            onDismiss = { showNowPickerSheet = false }
        )
    }

    if (showHomeModulesSheet) {
        HomeWorkspaceModulesSheet(
            prefs = prefs,
            onToggleHeroCard = { show -> scope.launch { vm.prefs.setHomeShowHeroCard(show) } },
            onToggleQuickTools = { show -> scope.launch { vm.prefs.setHomeShowQuickTools(show) } },
            onToggleGoalBanner = { show -> scope.launch { vm.prefs.setHomeShowGoalBanner(show) } },
            onToggleRitualBanners = { show -> scope.launch { vm.prefs.setHomeShowRitualBanners(show) } },
            onToggleWeeklyBig3 = { show -> scope.launch { vm.prefs.setHomeShowWeeklyBig3(show) } },
            onSelectSwipeRight = { act -> scope.launch { vm.prefs.setSwipeRightAction(act) } },
            onSelectSwipeLeft = { act -> scope.launch { vm.prefs.setSwipeLeftAction(act) } },
            onDismiss = { showHomeModulesSheet = false }
        )
    }

    subtaskActionTarget?.let { sub ->
        ModalBottomSheet(
            onDismissRequest = { subtaskActionTarget = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            ) {
                Text(
                    text = sub.title.ifBlank { "(无标题子任务)" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
                HorizontalDivider()
                ListItem(
                    headlineContent = { Text(if (sub.isDone) "标为未完成" else "标记为已完成") },
                    leadingContent = {
                        Icon(
                            if (sub.isDone) Icons.Default.Replay else Icons.Default.CheckCircleOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    modifier = Modifier.clickable {
                        subtaskActionTarget = null
                        vm.toggleSubtaskCompletion(sub)
                    }
                )
                val parentIsActiveForSubtask = tasksById[sub.taskId]?.let { !it.isNote && (it.status == TaskStatus.TODO || it.status == TaskStatus.DONE) } == true
                if (!sub.isDone && parentIsActiveForSubtask) {
                    ListItem(
                        headlineContent = { Text("开始专注计时") },
                        leadingContent = { Icon(Icons.Default.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        modifier = Modifier.clickable {
                            subtaskActionTarget = null
                            if (vm.checkTaskUnlockedOrPrompt(FocusGoalFilter.encodeSubtaskFocusId(sub.id), "开启专注")) {
                                focusTargetSubtask = sub
                            }
                        }
                    )
                    ListItem(
                        headlineContent = { Text("⚡ 5 分钟微启动") },
                        leadingContent = { Icon(Icons.Default.Bolt, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        modifier = Modifier.clickable {
                            subtaskActionTarget = null
                            onStartFocusForTask(
                                TaskFocusLaunchRequest(
                                    taskId = FocusGoalFilter.encodeSubtaskFocusId(sub.id),
                                    taskTitle = sub.title.ifBlank { "专注子任务" },
                                    mode = TaskFocusLaunchMode.MICRO_5_MIN,
                                    countdownMinutes = 5
                                )
                            )
                        }
                    )
                    val postponePlan = com.example.core.TaskScheduleEngine.computeSwipePostponePlan(
                        currentDueAt = sub.dueAt,
                        currentIsAllDay = sub.isAllDay,
                        today = today
                    )
                    ListItem(
                        headlineContent = {
                            Text(
                                if (postponePlan.isTomorrow) "推迟至明天"
                                else "顺延至 ${postponePlan.targetDate.month}/${postponePlan.targetDate.day}"
                            )
                        },
                        leadingContent = { Icon(Icons.Default.Schedule, contentDescription = null) },
                        modifier = Modifier.clickable {
                            subtaskActionTarget = null
                            scope.launch {
                                vm.repo.updateSubtask(
                                    sub.copy(
                                        dueAt = postponePlan.targetDueAtMillis,
                                        isAllDay = postponePlan.targetIsAllDay
                                    )
                                )
                                val toast = if (postponePlan.isTomorrow) {
                                    "已推迟至明天：${sub.title}"
                                } else {
                                    "已顺延至 ${postponePlan.targetDate.month}/${postponePlan.targetDate.day}：${sub.title}"
                                }
                                vm.showMessage(toast)
                            }
                        }
                    )
                }
                ListItem(
                    headlineContent = { Text("编辑子任务") },
                    leadingContent = { Icon(Icons.Default.Edit, contentDescription = null) },
                    modifier = Modifier.clickable {
                        subtaskActionTarget = null
                        onOpenSubtaskEditor(sub.id)
                    }
                )
                ListItem(
                    headlineContent = { Text("复制子任务") },
                    leadingContent = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                    modifier = Modifier.clickable {
                        subtaskActionTarget = null
                        scope.launch {
                            vm.repo.duplicateSubtask(sub.id)
                            vm.showMessage("已复制子任务")
                        }
                    }
                )
                HorizontalDivider()
                ListItem(
                    headlineContent = { Text("删除子任务", color = MaterialTheme.colorScheme.error) },
                    leadingContent = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                    modifier = Modifier.clickable {
                        subtaskActionTarget = null
                        scope.launch {
                            vm.repo.deleteSubtask(sub.id)
                            vm.showMessage("已删除子任务：${sub.title}")
                        }
                    }
                )
            }
        }
    }

    focusTargetSubtask?.let { sub ->
        val encodedId = FocusGoalFilter.encodeSubtaskFocusId(sub.id)
        val isExcluded = FocusGoalFilter.isSubtaskExcludedFromDailyGoal(
            subtask = sub,
            parentTask = tasksById[sub.taskId],
            excludedTaskIds = prefs.focusGoalExcludedTaskIds,
            excludedKeywords = prefs.focusGoalExcludedKeywords
        )
        com.example.ui.focus.TaskFocusModePickerSheet(
            taskId = encodedId,
            taskTitle = sub.title.ifBlank { "专注子任务" },
            pomodoroMinutes = prefs.focusPomodoroMinutes,
            isExcludedFromDailyGoal = isExcluded,
            onDismiss = { focusTargetSubtask = null },
            onLaunch = { req ->
                focusTargetSubtask = null
                onStartFocusForTask(req)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TaskSwipeActionBackground(
    direction: SwipeToDismissBoxValue,
    rightAction: SwipeAction,
    leftAction: SwipeAction
) {
    if (direction == SwipeToDismissBoxValue.Settled) {
        Box(modifier = Modifier.fillMaxSize())
        return
    }
    val act = if (direction == SwipeToDismissBoxValue.StartToEnd) rightAction else leftAction
    val bg = when (act) {
        SwipeAction.COMPLETE -> MaterialTheme.colorScheme.secondaryContainer
        SwipeAction.FOCUS_5_MIN -> BrandIndigo.copy(alpha = 0.22f)
        SwipeAction.POSTPONE_TOMORROW -> BrandAmber.copy(alpha = 0.22f)
        SwipeAction.DELETE -> MaterialTheme.colorScheme.errorContainer
        SwipeAction.NONE -> Color.Transparent
    }
    val fg = when (act) {
        SwipeAction.COMPLETE -> MaterialTheme.colorScheme.onSecondaryContainer
        SwipeAction.FOCUS_5_MIN -> BrandIndigo
        SwipeAction.POSTPONE_TOMORROW -> BrandAmber
        SwipeAction.DELETE -> MaterialTheme.colorScheme.onErrorContainer
        SwipeAction.NONE -> Color.Transparent
    }
    val icon = when (act) {
        SwipeAction.COMPLETE -> Icons.Default.Done
        SwipeAction.FOCUS_5_MIN -> Icons.Default.Bolt
        SwipeAction.POSTPONE_TOMORROW -> Icons.Default.Schedule
        SwipeAction.DELETE -> Icons.Default.DeleteOutline
        SwipeAction.NONE -> Icons.Default.Done
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 2.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .padding(horizontal = 22.dp),
        contentAlignment = if (direction == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd
    ) {
        if (act != SwipeAction.NONE) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    act.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = fg
                )
            }
        }
    }
}
