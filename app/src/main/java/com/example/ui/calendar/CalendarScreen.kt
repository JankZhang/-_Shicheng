package com.example.ui.calendar

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.*
import com.example.data.local.*
import com.example.ui.ShichengViewModel
import com.example.ui.components.ShichengMotion
import com.example.ui.components.WheelDateTimePickerDialog
import com.example.ui.components.WheelYearMonthPickerDialog
import com.example.ui.components.pressScale
import com.example.ui.tasks.RecurringDeleteScopeDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class CalendarViewMode(val label: String) {
    MONTH("月"),
    WEEK("周"),
    DAY("日"),
    AGENDA("日程")
}

private data class CalendarExpansionInput(
    val activeEvents: List<CalendarEventEntity>,
    val tasks: List<TaskEntity>,
    val courses: List<CourseEntity>,
    val periodMap: Map<Int, PeriodSlot>,
    val calendarShowCourses: Boolean,
    val semesterStartDateIso: String,
    val expansionRange: Pair<DateYmd, DateYmd>,
    val today: DateYmd
)

private data class CalendarExpansionOutput(
    val expandedEvents: List<EventOccurrence> = emptyList(),
    val eventsByDate: Map<DateYmd, List<EventOccurrence>> = emptyMap(),
    val overviewEventsByDate: Map<DateYmd, List<EventOccurrence>> = emptyMap(),
    val tasksByDate: Map<DateYmd, List<TaskEntity>> = emptyMap(),
    val coursesByDate: Map<DateYmd, List<CalendarCourseOccurrence>> = emptyMap()
)

private data class CalendarSearchInput(
    val query: String,
    val events: List<CalendarEventEntity>,
    val tasks: List<TaskEntity>,
    val scope: CalendarSearchScope,
    val dateFilter: CalendarDateFilter,
    val selectedDate: DateYmd,
    val today: DateYmd
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    vm: ShichengViewModel,
    isActiveTab: Boolean = true,
    initialMode: CalendarViewMode = CalendarViewMode.MONTH,
    onOpenEventEditor: (Long?, String?, Int?, Int?) -> Unit,
    onOpenSplitEventInstance: (Long, String) -> Unit = { id, _ -> onOpenEventEditor(id, null, null, null) },
    onOpenTaskEditor: (Long) -> Unit,
    onOpenCourseEditor: (Long) -> Unit = {},
    onStartFocusForTask: (com.example.system.TaskFocusLaunchRequest) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val prefs by vm.appPrefs.collectAsStateWithLifecycle()
    val events by vm.events.collectAsStateWithLifecycle()
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val subtasks by vm.subtasks.collectAsStateWithLifecycle()
    val courses by vm.courses.collectAsStateWithLifecycle()
    val periodTimes by vm.periodTimes.collectAsStateWithLifecycle()
    val busyBlocks by vm.busyBlocks.collectAsStateWithLifecycle()
    val modeOverride by vm.calendarModeOverride.collectAsStateWithLifecycle()
    val today by vm.currentDate.collectAsStateWithLifecycle()

    val activeEvents = remember(events) { events.filter { !it.isTrashed } }
    val periodMap = remember(periodTimes) { CourseScheduleEngine.resolvePeriodMap(periodTimes) }

    var modeName by rememberSaveable { mutableStateOf(prefs.calendarViewMode) }
    var selectedDateIso by rememberSaveable { mutableStateOf(today.toIsoString()) }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchScope by rememberSaveable { mutableStateOf(CalendarSearchScope.ALL) }
    var searchDateFilter by rememberSaveable { mutableStateOf(CalendarDateFilter.ALL_DATES) }

    LaunchedEffect(prefs.calendarViewMode) {
        modeName = prefs.calendarViewMode
    }

    LaunchedEffect(modeOverride) {
        val ov = modeOverride ?: return@LaunchedEffect
        modeName = ov.modeName
        if (ov.resetToToday) {
            selectedDateIso = DateTimeUtil.today().toIsoString()
            searchExpanded = false
            searchQuery = ""
        }
        vm.prefs.setCalendarViewMode(ov.modeName)
        vm.consumeCalendarModeOverride(ov.token)
    }

    val mode = remember(modeName) {
        runCatching { CalendarViewMode.valueOf(modeName) }.getOrDefault(initialMode)
    }
    val selectedDate = remember(selectedDateIso, today) {
        DateYmd.parse(selectedDateIso) ?: today
    }
    fun updateMode(newMode: CalendarViewMode) {
        modeName = newMode.name
        scope.launch { vm.prefs.setCalendarViewMode(newMode.name) }
    }
    val updateSelectedDate: (DateYmd) -> Unit = remember {
        { newDate -> selectedDateIso = newDate.toIsoString() }
    }

    BackHandler(enabled = isActiveTab && (searchExpanded || mode != CalendarViewMode.MONTH)) {
        if (searchExpanded) {
            searchQuery = ""
            searchExpanded = false
        } else if (mode != CalendarViewMode.MONTH) {
            updateMode(CalendarViewMode.MONTH)
        }
    }

    var showBusyDialog by remember { mutableStateOf(false) }
    var editingBusyBlock by remember { mutableStateOf<BusyBlockEntity?>(null) }
    var timeboxActionTarget by remember { mutableStateOf<EventOccurrence?>(null) }
    var showQuickJumpPicker by remember { mutableStateOf(false) }
    var recurringEditTarget by remember { mutableStateOf<EventOccurrence?>(null) }
    var recurringDeleteTarget by remember { mutableStateOf<EventOccurrence?>(null) }

    val routineConfig = remember(prefs.dailyRoutineJson) {
        DailyRoutineConfig.parse(prefs.dailyRoutineJson)
    }
    val routineSegments = remember(routineConfig) {
        DailyRoutineConfig.expandSegmentsForDay(routineConfig)
    }
    val estPomoMap = remember(prefs.taskEstimatedPomodorosJson) {
        com.example.core.MotivationAdvancedEngine.parseTaskEstimatedPomodoros(prefs.taskEstimatedPomodorosJson)
    }

    val periodOrderKey = remember(mode, selectedDate, prefs.weekStartDay) {
        when (mode) {
            CalendarViewMode.MONTH -> selectedDate.year * 12L + selectedDate.month
            CalendarViewMode.WEEK -> DateTimeUtil.startOfWeek(selectedDate, prefs.weekStartDay).toEpochDay()
            CalendarViewMode.DAY, CalendarViewMode.AGENDA -> selectedDate.toEpochDay()
        }
    }

    // Wide half-year cache bucket (±2 months buffer = 10 months per bucket) so swiping across
    // months, weeks, or days NEVER re-expands events or tasks on the UI thread!
    val expansionBucketKey = remember(selectedDate.year, selectedDate.month) {
        selectedDate.year * 2 + (selectedDate.month - 1) / 6
    }
    val agendaExtraEndDate = remember(mode, selectedDate, prefs.agendaRangeDays) {
        if (mode == CalendarViewMode.AGENDA) {
            selectedDate.plusDays((prefs.agendaRangeDays - 1).coerceAtLeast(0))
        } else {
            null
        }
    }
    val expansionRange = remember(expansionBucketKey, agendaExtraEndDate) {
        val bucketYear = expansionBucketKey / 2
        val bucketStartMonth = if (expansionBucketKey % 2 == 0) 1 else 7
        val bucketStart = DateYmd(bucketYear, bucketStartMonth, 1).plusMonths(-2)
        val bucketEnd = DateYmd(bucketYear, bucketStartMonth, 1).plusMonths(8).plusDays(7)
        val finalEnd = if (agendaExtraEndDate != null && agendaExtraEndDate > bucketEnd) {
            agendaExtraEndDate
        } else {
            bucketEnd
        }
        bucketStart to finalEnd
    }

    val agendaRange = remember(selectedDate, prefs.agendaRangeDays) {
        selectedDate to selectedDate.plusDays((prefs.agendaRangeDays - 1).coerceAtLeast(0))
    }

    val expansionInput = remember(
        activeEvents,
        tasks,
        courses,
        periodMap,
        prefs.calendarShowCourses,
        prefs.semesterStartDateIso,
        expansionRange,
        today
    ) {
        CalendarExpansionInput(
            activeEvents = activeEvents,
            tasks = tasks,
            courses = courses,
            periodMap = periodMap,
            calendarShowCourses = prefs.calendarShowCourses,
            semesterStartDateIso = prefs.semesterStartDateIso,
            expansionRange = expansionRange,
            today = today
        )
    }

    val expansionOutput by produceState(
        initialValue = CalendarExpansionOutput(),
        key1 = expansionInput
    ) {
        value = withContext(Dispatchers.Default) {
            val expanded = expandEventsInRange(
                expansionInput.activeEvents,
                expansionInput.expansionRange.first,
                expansionInput.expansionRange.second
            )
            val allEventsMap = HashMap<DateYmd, MutableList<EventOccurrence>>()
            val overviewEventsMap = HashMap<DateYmd, MutableList<EventOccurrence>>()
            expanded.forEach { item ->
                allEventsMap.getOrPut(item.date) { mutableListOf() }.add(item)
                if (!TimeboxEventUtil.isTaskTimeboxEvent(item.event)) {
                    overviewEventsMap.getOrPut(item.date) { mutableListOf() }.add(item)
                }
            }
            val groupedTasks = TaskScheduleEngine.groupTasksForCalendarRange(
                tasks = expansionInput.tasks,
                windowStart = expansionInput.expansionRange.first,
                windowEnd = expansionInput.expansionRange.second,
                today = expansionInput.today
            )
            val groupedCourses = if (!expansionInput.calendarShowCourses) {
                emptyMap()
            } else {
                expandCoursesInRange(
                    courses = expansionInput.courses,
                    periodMap = expansionInput.periodMap,
                    semesterStartIso = expansionInput.semesterStartDateIso,
                    start = expansionInput.expansionRange.first,
                    end = expansionInput.expansionRange.second
                )
            }
            CalendarExpansionOutput(
                expandedEvents = expanded,
                eventsByDate = allEventsMap,
                overviewEventsByDate = overviewEventsMap,
                tasksByDate = groupedTasks,
                coursesByDate = groupedCourses
            )
        }
    }

    val expandedEvents = expansionOutput.expandedEvents
    val eventsByDate = expansionOutput.eventsByDate
    val overviewEventsByDate = expansionOutput.overviewEventsByDate
    val tasksByDate = expansionOutput.tasksByDate
    val coursesByDate = expansionOutput.coursesByDate
    val tasksById = remember(tasks) { tasks.associateBy { it.id } }
    val calendarSnapshot = remember(overviewEventsByDate, tasksByDate, coursesByDate) {
        CalendarEventsSnapshot(overviewEventsByDate, tasksByDate, coursesByDate)
    }
    val busyBlocksByDate = remember(busyBlocks) {
        busyBlocks.groupBy { it.dateIso }
    }

    fun stepPeriod(dir: Int) {
        val next = when (mode) {
            CalendarViewMode.MONTH -> selectedDate.plusMonths(dir)
            CalendarViewMode.WEEK -> selectedDate.plusDays(dir * 7)
            CalendarViewMode.DAY -> selectedDate.plusDays(dir)
            CalendarViewMode.AGENDA -> selectedDate.plusDays(dir * prefs.agendaRangeDays)
        }
        updateSelectedDate(next)
    }

    val headerTitle = remember(mode, selectedDate, agendaRange, prefs.weekStartDay, prefs.agendaRangeDays) {
        when (mode) {
            CalendarViewMode.MONTH -> "${selectedDate.year}年${selectedDate.month}月"
            CalendarViewMode.WEEK -> {
                val ws = DateTimeUtil.startOfWeek(selectedDate, prefs.weekStartDay)
                val we = ws.plusDays(6)
                "${ws.month}/${ws.day} – ${we.month}/${we.day}"
            }
            CalendarViewMode.DAY -> "${selectedDate.month}月${selectedDate.day}日 ${DateTimeUtil.weekdayShortCn(selectedDate.dayOfWeekIso())}"
            CalendarViewMode.AGENDA -> "${agendaRange.first.month}/${agendaRange.first.day}起${prefs.agendaRangeDays}天"
        }
    }

    val quickJumpTitle = when (mode) {
        CalendarViewMode.MONTH -> "快速跳转至年月"
        CalendarViewMode.WEEK -> "快速跳转至所在周"
        CalendarViewMode.DAY -> "快速跳转至日期"
        CalendarViewMode.AGENDA -> "快速跳转至日程起始日"
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                expandedHeight = 52.dp,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { stepPeriod(-1) }) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "上一周期",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showQuickJumpPicker = true }
                                .semantics { contentDescription = "$headerTitle，$quickJumpTitle" }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("calendar_header_jump_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            AnimatedContent(
                                targetState = headerTitle,
                                transitionSpec = {
                                    (fadeIn(tween(130)) togetherWith fadeOut(tween(80)))
                                        .using(SizeTransform(clip = false) { _, _ -> snap() })
                                },
                                label = "calendar_header_title"
                            ) { titleText ->
                                Text(
                                    titleText,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(onClick = { stepPeriod(1) }) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "下一周期",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (searchExpanded) {
                                searchQuery = ""
                                searchExpanded = false
                            } else {
                                searchExpanded = true
                            }
                        },
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .testTag("calendar_search_toggle_btn")
                    ) {
                        Icon(
                            imageVector = if (searchExpanded) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = if (searchExpanded) "关闭日历搜索" else "搜索日历日程与任务",
                            tint = if (searchExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AnimatedVisibility(
                    visible = selectedDate != today,
                    enter = scaleIn(
                        initialScale = 0.78f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                    ) + fadeIn(tween(180)),
                    exit = scaleOut(targetScale = 0.78f, animationSpec = tween(140)) + fadeOut(tween(120))
                ) {
                    FloatingActionButton(
                        onClick = { updateSelectedDate(today) },
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.pressScale().testTag("calendar_fab_back_today")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Today,
                                contentDescription = "回到今日",
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "今日",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                FloatingActionButton(
                    onClick = { onOpenEventEditor(null, selectedDate.toIsoString(), null, null) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.pressScale().testTag("calendar_fab_add")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "新建日程")
                }
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                        AnimatedVisibility(visible = searchExpanded) {
                            CalendarSearchBar(
                                query = searchQuery,
                                onQueryChange = { searchQuery = it },
                                onClear = { searchQuery = "" },
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp)
                            )
                        }

                        if (searchExpanded && searchQuery.isNotBlank()) {
                            val searchInput = remember(
                                searchQuery,
                                activeEvents,
                                tasks,
                                searchScope,
                                searchDateFilter,
                                selectedDate,
                                today
                            ) {
                                CalendarSearchInput(
                                    query = searchQuery,
                                    events = activeEvents.filterNot { TimeboxEventUtil.isTaskTimeboxEvent(it) },
                                    tasks = tasks,
                                    scope = searchScope,
                                    dateFilter = searchDateFilter,
                                    selectedDate = selectedDate,
                                    today = today
                                )
                            }
                            val searchGroups by produceState<List<CalendarSearchDateGroup>>(
                                initialValue = emptyList(),
                                key1 = searchInput
                            ) {
                                delay(180L)
                                value = withContext(Dispatchers.Default) {
                                    CalendarSearchEngine.search(
                                        query = searchInput.query,
                                        events = searchInput.events,
                                        tasks = searchInput.tasks,
                                        scope = searchInput.scope,
                                        dateFilter = searchInput.dateFilter,
                                        selectedDate = searchInput.selectedDate,
                                        today = searchInput.today
                                    )
                                }
                            }
                            CalendarSearchResultsPane(
                                query = searchQuery,
                                groups = searchGroups,
                                scope = searchScope,
                                dateFilter = searchDateFilter,
                                selectedDate = selectedDate,
                                today = today,
                                onScopeChange = { searchScope = it },
                                onDateFilterChange = { searchDateFilter = it },
                                onJumpToDate = { targetDate ->
                                    updateSelectedDate(targetDate)
                                    searchQuery = ""
                                    searchExpanded = false
                                },
                                onClickEvent = { ev, occDate, startMs, endMs ->
                                    if (!ev.recurrenceRule.isNullOrBlank()) {
                                        recurringEditTarget = EventOccurrence(
                                            event = ev,
                                            date = occDate,
                                            startMillis = startMs,
                                            endMillis = endMs,
                                            fullStartMillis = startMs,
                                            fullEndMillis = endMs
                                        )
                                    } else {
                                        onOpenEventEditor(ev.id, null, null, null)
                                    }
                                },
                                onClickTask = onOpenTaskEditor,
                                onClearSearch = { searchQuery = "" },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                        com.example.ui.theme.TonalSegmentedTabs(
                            items = CalendarViewMode.entries,
                            selectedItem = mode,
                            labelOf = { it.label },
                            onSelect = { updateMode(it) },
                            testTagPrefix = "calendar_mode",
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 6.dp)
                        )

                        AnimatedContent(
                            targetState = mode,
                            transitionSpec = {
                                ShichengMotion.calendarModeMorph(
                                    fromIndex = initialState.ordinal,
                                    toIndex = targetState.ordinal,
                                    isAgendaTransition = initialState == CalendarViewMode.AGENDA || targetState == CalendarViewMode.AGENDA
                                )
                            },
                            label = "calendar_view_mode",
                            modifier = Modifier.weight(1f)
                        ) { currentMode ->
                            var lastPeriodKey by remember(currentMode) { mutableLongStateOf(periodOrderKey) }
                            val stepProgress = remember(currentMode) { Animatable(1f) }
                            var stepDirection by remember(currentMode) { mutableIntStateOf(1) }

                            LaunchedEffect(currentMode, periodOrderKey) {
                                val usesNativePager = currentMode == CalendarViewMode.MONTH ||
                                    currentMode == CalendarViewMode.WEEK ||
                                    currentMode == CalendarViewMode.DAY
                                if (!usesNativePager && periodOrderKey != lastPeriodKey) {
                                    stepDirection = if (periodOrderKey > lastPeriodKey) 1 else -1
                                    lastPeriodKey = periodOrderKey
                                    stepProgress.snapTo(0f)
                                    stepProgress.animateTo(
                                        targetValue = 1f,
                                        animationSpec = tween(durationMillis = 155, easing = FastOutSlowInEasing)
                                    )
                                } else {
                                    lastPeriodKey = periodOrderKey
                                }
                            }

                            val contentModifier = if (
                                currentMode == CalendarViewMode.MONTH ||
                                currentMode == CalendarViewMode.WEEK ||
                                currentMode == CalendarViewMode.DAY
                            ) {
                                Modifier.fillMaxSize()
                            } else {
                                Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val p = stepProgress.value
                                        if (p < 1f) {
                                            translationX = (1f - p) * 24.dp.toPx() * stepDirection
                                            alpha = 0.84f + 0.16f * p
                                        }
                                    }
                            }

                            Box(modifier = contentModifier) {
                                when (currentMode) {
                                    CalendarViewMode.MONTH -> MonthViewContent(
                                        today = today,
                                        selectedDate = selectedDate,
                                        weekStartDay = prefs.weekStartDay,
                                        showLunar = prefs.showLunar,
                                        showHolidays = prefs.showHolidays,
                                        snapshot = calendarSnapshot,
                                        onSelectDate = updateSelectedDate,
                                        onClickEvent = { occ ->
                                            if (!occ.event.recurrenceRule.isNullOrBlank()) recurringEditTarget = occ
                                            else onOpenEventEditor(occ.event.id, null, null, null)
                                        },
                                        onDeleteEvent = { occ ->
                                            if (!occ.event.recurrenceRule.isNullOrBlank()) recurringDeleteTarget = occ
                                            else vm.deleteEventWithUndo(occ.event.id)
                                        },
                                        onClickTask = onOpenTaskEditor,
                                        onToggleTaskComplete = { vm.toggleTaskCompletion(it) },
                                        onClickCourse = onOpenCourseEditor,
                                        onOpenDayTimeline = { targetDate ->
                                            updateSelectedDate(targetDate)
                                            updateMode(CalendarViewMode.DAY)
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    CalendarViewMode.WEEK -> WeekViewContent(
                                        today = today,
                                        selectedDate = selectedDate,
                                        weekStartDay = prefs.weekStartDay,
                                        showLunar = prefs.showLunar,
                                        showHolidays = prefs.showHolidays,
                                        eventsByDate = calendarSnapshot.eventsByDate,
                                        tasksByDate = calendarSnapshot.tasksByDate,
                                        coursesByDate = calendarSnapshot.coursesByDate,
                                        onSelectDate = updateSelectedDate,
                                        onStepWeek = { dir -> stepPeriod(dir) },
                                        onClickEvent = { occ ->
                                            if (!occ.event.recurrenceRule.isNullOrBlank()) recurringEditTarget = occ
                                            else onOpenEventEditor(occ.event.id, null, null, null)
                                        },
                                        onDeleteEvent = { occ ->
                                            if (!occ.event.recurrenceRule.isNullOrBlank()) recurringDeleteTarget = occ
                                            else vm.deleteEventWithUndo(occ.event.id)
                                        },
                                        onClickTask = onOpenTaskEditor,
                                        onToggleTaskComplete = { vm.toggleTaskCompletion(it) },
                                        onClickCourse = onOpenCourseEditor,
                                        onOpenDayTimeline = { targetDate ->
                                            updateSelectedDate(targetDate)
                                            updateMode(CalendarViewMode.DAY)
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    CalendarViewMode.DAY -> {
                                        val todayIso = today.toIsoString()
                                        val subtasksById = remember(subtasks) { subtasks.associateBy { it.id } }
                                        val mitDoneSnapIds = remember(prefs.dailyMitDoneSnapshotsJson, todayIso) {
                                            com.example.core.CompletedTaskLedger.parseMitDoneSnapshots(
                                                prefs.dailyMitDoneSnapshotsJson,
                                                todayIso
                                            ).map { it.taskId }.toSet()
                                        }
                                        val mitItemsToday = remember(prefs.dailyMitDateIso, prefs.dailyMitTaskIds, todayIso, tasksById, subtasksById, mitDoneSnapIds) {
                                            if (prefs.dailyMitDateIso == todayIso) {
                                                com.example.core.CompletedTaskLedger.resolveMitItems(
                                                    mitIds = prefs.dailyMitTaskIds,
                                                    tasksById = tasksById,
                                                    subtasksById = subtasksById,
                                                    doneSnapshotIds = mitDoneSnapIds
                                                )
                                            } else emptyList()
                                        }
                                        val mitIdSet = remember(mitItemsToday) {
                                            mitItemsToday.map { it.taskId }.toSet()
                                        }
                                        val mitSubtaskLabelsByTaskId = remember(mitItemsToday) {
                                            mitItemsToday
                                                .filter { it.isSubtask && !it.isDone }
                                                .groupBy { it.taskId }
                                                .mapValues { (_, items) -> items.joinToString(" / ") { it.title } }
                                        }
                                        val timeboxCandidates = remember(tasks, mitIdSet, selectedDate) {
                                            val selEnd = selectedDate.toEndOfDayMillis()
                                            tasks.filter { !it.isNote && it.status == TaskStatus.TODO }
                                                .sortedWith(
                                                    compareByDescending<TaskEntity> { it.id in mitIdSet }
                                                        .thenByDescending { it.dueAt != null && it.dueAt <= selEnd }
                                                        .thenByDescending { it.effectivePriority() }
                                                        .thenBy { it.dueAt ?: Long.MAX_VALUE }
                                                )
                                        }
                                        DayTimelineView(
                                            today = today,
                                            date = selectedDate,
                                            isActiveTab = isActiveTab,
                                            showLunar = prefs.showLunar,
                                            showHolidays = prefs.showHolidays,
                                            eventsByDate = eventsByDate,
                                            tasksByDate = calendarSnapshot.tasksByDate,
                                            tasksById = tasksById,
                                            coursesByDate = calendarSnapshot.coursesByDate,
                                            busyBlocksByDate = busyBlocksByDate,
                                            routineSegments = routineSegments,
                                            hourHeightDp = prefs.calendarDayHourHeightDp,
                                            onUpdateHourHeightDp = { h ->
                                                scope.launch { vm.prefs.setCalendarDayHourHeightDp(h) }
                                            },
                                            onSelectDate = updateSelectedDate,
                                            onClickEvent = { occ ->
                                                if (TimeboxEventUtil.isTaskTimeboxEvent(occ.event)) {
                                                    timeboxActionTarget = occ
                                                } else if (!occ.event.recurrenceRule.isNullOrBlank()) {
                                                    recurringEditTarget = occ
                                                } else {
                                                    onOpenEventEditor(occ.event.id, null, null, null)
                                                }
                                            },
                                            onMoveEvent = { occ, targetDate, newStartMin ->
                                                if (occ.isContinuationFromPrevDay) return@DayTimelineView
                                                scope.launch {
                                                    val durationMs = (occ.fullEndMillis - occ.fullStartMillis).coerceAtLeast(5 * 60_000L)
                                                    val newStartMs = targetDate.toMillisAt(newStartMin / 60, newStartMin % 60)
                                                    val newEndMs = newStartMs + durationMs
                                                    val startText = DailyRoutineSlot.formatMinute(newStartMin)
                                                    val endText = DateTimeUtil.timeFromMillis(newEndMs).toHmString()
                                                    val crossDaySuffix = if (DateTimeUtil.fromMillis(newEndMs) > targetDate) "（跨天）" else ""
                                                    if (!occ.event.recurrenceRule.isNullOrBlank()) {
                                                        val instanceDate = DateTimeUtil.fromMillis(occ.fullStartMillis)
                                                        val splitId = vm.repo.splitRecurringEventInstance(occ.event.id, instanceDate)
                                                        val targetEv = if (splitId != null) vm.repo.getEventById(splitId) else null
                                                        if (targetEv != null) {
                                                            val savedSplitId = vm.repo.saveEvent(targetEv.copy(startTime = newStartMs, endTime = newEndMs, isAllDay = false))
                                                            vm.repo.getEventById(occ.event.id)?.let { vm.systemCalendarSync.writeBackIfEnabled(it) }
                                                            vm.repo.getEventById(savedSplitId)?.let { vm.systemCalendarSync.writeBackIfEnabled(it) }
                                                            vm.showMessage("已拆分并调整该次日程至 $startText–$endText$crossDaySuffix")
                                                        } else {
                                                            vm.showMessage("重复日程例外已达上限，请点开编辑")
                                                        }
                                                    } else {
                                                        val savedId = vm.repo.saveEvent(occ.event.copy(startTime = newStartMs, endTime = newEndMs, isAllDay = false))
                                                        vm.repo.getEventById(savedId)?.let { vm.systemCalendarSync.writeBackIfEnabled(it) }
                                                        vm.showMessage("已调整「${occ.event.title}」至 $startText–$endText$crossDaySuffix")
                                                    }
                                                }
                                            },
                                            onResizeEvent = { occ, targetDate, newEndMin ->
                                                scope.launch {
                                                    val newEndMs = if (newEndMin >= 1440) {
                                                        targetDate.plusDays(1).toStartOfDayMillis()
                                                    } else {
                                                        targetDate.toMillisAt(newEndMin / 60, newEndMin % 60)
                                                    }
                                                    val safeEndMs = newEndMs.coerceAtLeast(occ.fullStartMillis + 5 * 60_000L)
                                                    val durMins = ((safeEndMs - occ.fullStartMillis) / 60_000L).toInt().coerceAtLeast(5)
                                                    val endLabel = if (newEndMin >= 1440) "24:00" else DailyRoutineSlot.formatMinute(newEndMin)
                                                    if (!occ.event.recurrenceRule.isNullOrBlank()) {
                                                        val instanceDate = DateTimeUtil.fromMillis(occ.fullStartMillis)
                                                        val splitId = vm.repo.splitRecurringEventInstance(occ.event.id, instanceDate)
                                                        val targetEv = if (splitId != null) vm.repo.getEventById(splitId) else null
                                                        if (targetEv != null) {
                                                            val savedSplitId = vm.repo.saveEvent(targetEv.copy(endTime = safeEndMs, isAllDay = false))
                                                            vm.repo.getEventById(occ.event.id)?.let { vm.systemCalendarSync.writeBackIfEnabled(it) }
                                                            vm.repo.getEventById(savedSplitId)?.let { vm.systemCalendarSync.writeBackIfEnabled(it) }
                                                            vm.showMessage("已调整该次日程结束至 $endLabel（${durMins}分钟）")
                                                        } else {
                                                            vm.showMessage("重复日程例外已达上限，请点开编辑")
                                                        }
                                                    } else {
                                                        val savedId = vm.repo.saveEvent(occ.event.copy(endTime = safeEndMs, isAllDay = false))
                                                        vm.repo.getEventById(savedId)?.let { vm.systemCalendarSync.writeBackIfEnabled(it) }
                                                        vm.showMessage("已调整「${occ.event.title}」结束至 $endLabel（${durMins}分钟）")
                                                    }
                                                }
                                            },
                                            onClickBusyBlock = { block ->
                                                editingBusyBlock = block
                                                showBusyDialog = true
                                            },
                                            onDeleteBusy = { id -> scope.launch { vm.repo.deleteBusyBlock(id) } },
                                            onClickTask = onOpenTaskEditor,
                                            onClickCourse = onOpenCourseEditor,
                                            onCreateEventInRange = { d, startMin, endMin ->
                                                onOpenEventEditor(null, d.toIsoString(), startMin, endMin)
                                            },
                                            timeboxCandidateTasks = timeboxCandidates,
                                            mitTaskIds = mitIdSet,
                                            mitSubtaskLabelsByTaskId = mitSubtaskLabelsByTaskId,
                                            estimatedPomodoros = estPomoMap,
                                            pomodoroMinutes = prefs.focusPomodoroMinutes,
                                            onQuickTimeboxTask = { task, d, startMin, endMin ->
                                                scope.launch {
                                                    val startMs = d.toMillisAt(startMin / 60, startMin % 60)
                                                    val endMs = d.toMillisAt(endMin / 60, endMin % 60)
                                                    val ev = CalendarEventEntity(
                                                        title = TimeboxEventUtil.formatTitle(task.title),
                                                        startTime = startMs,
                                                        endTime = endMs,
                                                        isAllDay = false,
                                                        notes = TimeboxEventUtil.formatNotes(task.id),
                                                        reminderOffsetsCsv = "5"
                                                    )
                                                    val savedTimeboxId = vm.repo.saveEvent(ev)
                                                    vm.repo.getEventById(savedTimeboxId)?.let { vm.systemCalendarSync.writeBackIfEnabled(it) }
                                                    val slotLabel = com.example.core.TimeboxSlot(startMin, endMin).formatRange()
                                                    vm.showMessage("已将「${task.title}」排入 $slotLabel")
                                                }
                                            },
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    CalendarViewMode.AGENDA -> AgendaViewContent(
                                        today = today,
                                        startDate = agendaRange.first,
                                        endDate = agendaRange.second,
                                        showLunar = prefs.showLunar,
                                        showHolidays = prefs.showHolidays,
                                        eventsByDate = calendarSnapshot.eventsByDate,
                                        tasksByDate = calendarSnapshot.tasksByDate,
                                        coursesByDate = calendarSnapshot.coursesByDate,
                                        busyBlocksByDate = busyBlocksByDate,
                                        onClickEvent = { occ ->
                                            if (!occ.event.recurrenceRule.isNullOrBlank()) recurringEditTarget = occ
                                            else onOpenEventEditor(occ.event.id, null, null, null)
                                        },
                                        onDeleteEvent = { occ ->
                                            if (!occ.event.recurrenceRule.isNullOrBlank()) recurringDeleteTarget = occ
                                            else vm.deleteEventWithUndo(occ.event.id)
                                        },
                                        onClickTask = onOpenTaskEditor,
                                        onToggleTaskComplete = { vm.toggleTaskCompletion(it) },
                                        onClickCourse = onOpenCourseEditor,
                                        onClickBusyBlock = { block ->
                                            editingBusyBlock = block
                                            showBusyDialog = true
                                        },
                                        onDeleteBusy = { id ->
                                            scope.launch {
                                                vm.repo.deleteBusyBlock(id)
                                                vm.showMessage("已删除占用时段")
                                            }
                                        },
                                        onOpenDayView = { d ->
                                            updateSelectedDate(d)
                                            updateMode(CalendarViewMode.DAY)
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                        }
        }
    }

    if (showBusyDialog) {
        val targetBusy = editingBusyBlock
        val targetDate = targetBusy?.dateIso?.let { DateYmd.parse(it) } ?: selectedDate
        BusyBlockEditorDialog(
            date = targetDate,
            existing = targetBusy,
            onDismiss = {
                showBusyDialog = false
                editingBusyBlock = null
            },
            onSave = { startMin, endMin, note ->
                showBusyDialog = false
                editingBusyBlock = null
                scope.launch {
                    val startMs = targetDate.toMillisAt(startMin / 60, startMin % 60)
                    val endMs = targetDate.toMillisAt(endMin / 60, endMin % 60)
                    val entity = if (targetBusy != null) {
                        targetBusy.copy(startTime = startMs, endTime = endMs, note = note)
                    } else {
                        BusyBlockEntity(
                            dateIso = targetDate.toIsoString(),
                            startTime = startMs,
                            endTime = endMs,
                            note = note
                        )
                    }
                    vm.repo.addBusyBlock(entity)
                    vm.showMessage(if (targetBusy == null) "已添加占用时段" else "已更新占用时段")
                }
            },
            onDelete = targetBusy?.let { existing ->
                {
                    showBusyDialog = false
                    editingBusyBlock = null
                    scope.launch {
                        vm.repo.deleteBusyBlock(existing.id)
                        vm.showMessage("已删除占用时段")
                    }
                }
            }
        )
    }

    timeboxActionTarget?.let { occ ->
        val linkedId = TimeboxEventUtil.extractLinkedTaskId(occ.event)
        val linkedTask = linkedId?.let { tasksById[it] }
        val startStr = DateTimeUtil.timeFromMillis(occ.startMillis).toHmString()
        val endStr = DateTimeUtil.timeFromMillis(occ.endMillis).toHmString()
        val blockDurationMin = ((occ.fullEndMillis - occ.fullStartMillis) / 60_000L).toInt().coerceIn(5, 180)
        ModalBottomSheet(
            onDismissRequest = { timeboxActionTarget = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.TaskAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = linkedTask?.title ?: occ.event.title.removePrefix("🎯 ").trim(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "时间盒时段 · $startStr – $endStr",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (linkedTask != null) {
                        val isTodo = linkedTask.status == TaskStatus.TODO
                        val isDone = linkedTask.status == TaskStatus.DONE
                        val isArchived = linkedTask.status == TaskStatus.ARCHIVED
                        val isTrashed = linkedTask.status == TaskStatus.TRASHED || linkedTask.status == TaskStatus.PURGED_HIDDEN
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = when {
                                isDone -> MaterialTheme.colorScheme.primaryContainer
                                isTrashed -> MaterialTheme.colorScheme.errorContainer
                                isArchived -> MaterialTheme.colorScheme.surfaceVariant
                                else -> MaterialTheme.colorScheme.secondaryContainer
                            }
                        ) {
                            Text(
                                text = when {
                                    isDone -> "已完成"
                                    isArchived -> "已归档"
                                    isTrashed -> "回收站"
                                    else -> "进行中"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = when {
                                    isDone -> MaterialTheme.colorScheme.onPrimaryContainer
                                    isTrashed -> MaterialTheme.colorScheme.onErrorContainer
                                    isArchived -> MaterialTheme.colorScheme.onSurfaceVariant
                                    else -> MaterialTheme.colorScheme.onSecondaryContainer
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                if (linkedTask != null) {
                    val isTodo = linkedTask.status == TaskStatus.TODO
                    val isDone = linkedTask.status == TaskStatus.DONE
                    val isArchived = linkedTask.status == TaskStatus.ARCHIVED
                    val isTrashed = linkedTask.status == TaskStatus.TRASHED || linkedTask.status == TaskStatus.PURGED_HIDDEN
                    if (isTodo || isDone) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    timeboxActionTarget = null
                                    vm.toggleTaskCompletion(linkedTask.id)
                                },
                                modifier = Modifier.weight(1f).testTag("timebox_sheet_toggle_done")
                            ) {
                                Icon(
                                    imageVector = if (isDone) Icons.Default.Undo else Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(if (isDone) "标为未完成" else "完成任务")
                            }
                            if (isTodo) {
                                FilledTonalButton(
                                    onClick = {
                                        timeboxActionTarget = null
                                        val targetMins = blockDurationMin.coerceIn(15, 90)
                                        val mode = if (targetMins == prefs.focusPomodoroMinutes) {
                                            com.example.system.TaskFocusLaunchMode.POMODORO
                                        } else {
                                            com.example.system.TaskFocusLaunchMode.COUNTDOWN
                                        }
                                        onStartFocusForTask(
                                            com.example.system.TaskFocusLaunchRequest(
                                                taskId = linkedTask.id,
                                                taskTitle = linkedTask.title,
                                                mode = mode,
                                                countdownMinutes = targetMins
                                            )
                                        )
                                    },
                                    modifier = Modifier.weight(1f).testTag("timebox_sheet_start_focus")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("开始专注")
                                }
                            }
                        }
                        if (isTodo) {
                            OutlinedButton(
                                onClick = {
                                    timeboxActionTarget = null
                                    onStartFocusForTask(
                                        com.example.system.TaskFocusLaunchRequest(
                                            taskId = linkedTask.id,
                                            taskTitle = linkedTask.title,
                                            mode = com.example.system.TaskFocusLaunchMode.MICRO_5_MIN,
                                            countdownMinutes = 5
                                        )
                                    )
                                },
                                modifier = Modifier.fillMaxWidth().testTag("timebox_sheet_focus_5min")
                            ) {
                                Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("先做 5 分钟破冰")
                            }
                        }
                    } else if (isArchived || isTrashed) {
                        FilledTonalButton(
                            onClick = {
                                timeboxActionTarget = null
                                scope.launch {
                                    if (isArchived) {
                                        vm.repo.restoreArchivedTask(linkedTask.id)
                                        vm.showMessage("已取消归档并恢复为待办")
                                    } else {
                                        vm.repo.restoreTaskFromTrash(linkedTask.id)
                                        vm.showMessage("已从回收站恢复该任务")
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("timebox_sheet_restore_task")
                        ) {
                            Icon(Icons.Default.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isArchived) "取消归档并恢复待办" else "从回收站恢复该任务")
                        }
                    }
                    if (!isTrashed) {
                        ListItem(
                            headlineContent = { Text("打开原任务详情") },
                            leadingContent = { Icon(Icons.Default.EditNote, contentDescription = null) },
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    timeboxActionTarget = null
                                    onOpenTaskEditor(linkedTask.id)
                                }
                                .testTag("timebox_sheet_open_task")
                        )
                    }
                }

                ListItem(
                    headlineContent = { Text("编辑该时间块时段") },
                    leadingContent = { Icon(Icons.Default.Schedule, contentDescription = null) },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            timeboxActionTarget = null
                            onOpenEventEditor(occ.event.id, null, null, null)
                        }
                        .testTag("timebox_sheet_edit_event")
                )

                ListItem(
                    headlineContent = { Text("从时间轴移除（保留原任务）", color = MaterialTheme.colorScheme.error) },
                    leadingContent = {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            timeboxActionTarget = null
                            vm.deleteEventWithUndo(occ.event.id)
                        }
                        .testTag("timebox_sheet_remove_block")
                )
            }
        }
    }

    recurringEditTarget?.let { occ ->
        AlertDialog(
            onDismissRequest = { recurringEditTarget = null },
            title = { Text("编辑重复日程") },
            text = { Text("请选择编辑范围：") },
            confirmButton = {
                Button(onClick = {
                    recurringEditTarget = null
                    val instanceDate = DateTimeUtil.fromMillis(occ.fullStartMillis)
                    val existingExceptions = RecurrenceEngine.parseExceptions(occ.event.exceptionDatesCsv)
                    if (instanceDate !in existingExceptions && existingExceptions.size >= RecurrenceEngine.EXCEPTION_MAX_LIMIT) {
                        vm.showMessage("例外已达上限，无法拆分此实例")
                    } else {
                        onOpenSplitEventInstance(occ.event.id, instanceDate.toIsoString())
                    }
                }) { Text("仅编辑此实例") }
            },
            dismissButton = {
                TextButton(onClick = {
                    recurringEditTarget = null
                    onOpenEventEditor(occ.event.id, null, null, null)
                }) { Text("编辑整个序列") }
            }
        )
    }

    recurringDeleteTarget?.let { occ ->
        RecurringDeleteScopeDialog(
            title = "删除重复日程",
            onDismiss = { recurringDeleteTarget = null },
            onSelectScope = { scopeInt ->
                recurringDeleteTarget = null
                scope.launch {
                    val instanceDate = DateTimeUtil.fromMillis(occ.fullStartMillis)
                    val res = vm.repo.deleteRecurringEventScope(occ.event.id, instanceDate, scopeInt)
                    val updatedEv = if (res.ok) vm.repo.getEventById(occ.event.id) else null
                    if (res.ok && (scopeInt == 0 || scopeInt == 1) && updatedEv != null && !updatedEv.isTrashed) {
                        vm.systemCalendarSync.writeBackIfEnabled(updatedEv)
                    }
                    if (res.ok && res.trashedSnapshot != null) {
                        vm.showUndo(res.trashedSnapshot)
                    } else {
                        val defaultMsg = when {
                            !res.ok -> "删除失败"
                            updatedEv == null -> "已移除时间块"
                            updatedEv.isTrashed || scopeInt == 2 -> "已移入日程回收站"
                            scopeInt == 0 -> "已删除此日程实例"
                            else -> "已删除此实例及以后"
                        }
                        vm.showMessage(res.message ?: defaultMsg)
                    }
                }
            }
        )
    }

    if (showQuickJumpPicker) {
        if (mode == CalendarViewMode.MONTH) {
            WheelYearMonthPickerDialog(
                title = quickJumpTitle,
                initialYear = selectedDate.year,
                initialMonth = selectedDate.month,
                onDismiss = { showQuickJumpPicker = false },
                onConfirm = { year, month ->
                    showQuickJumpPicker = false
                    val clampedDay = selectedDate.day.coerceAtMost(DateTimeUtil.daysInMonth(year, month))
                    updateSelectedDate(DateYmd(year, month, clampedDay))
                }
            )
        } else {
            WheelDateTimePickerDialog(
                title = quickJumpTitle,
                initialMillis = selectedDate.toStartOfDayMillis(),
                isAllDay = true,
                showAllDayToggle = false,
                onDismiss = { showQuickJumpPicker = false },
                onConfirm = { millis, _ ->
                    showQuickJumpPicker = false
                    updateSelectedDate(DateTimeUtil.fromMillis(millis))
                }
            )
        }
    }
}
