package com.example.ui.calendar

import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.*
import com.example.ui.components.WheelTimePickerDialog
import com.example.data.local.BusyBlockEntity
import com.example.data.local.TaskEntity
import com.example.data.local.TaskStatus
import com.example.ui.components.AnimatedCheckCircle
import com.example.ui.components.EditorialSurfaceCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.PulsingLiveDot
import com.example.ui.components.ShichengMotion
import com.example.ui.theme.BrandIndigo
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs
import kotlin.math.roundToInt

private const val TIMELINE_STEP_MIN = 5

private data class DayTimelineDragRange(
    val anchorMin: Int, // 0..1435 (5-minute increments)
    val startMin: Int,  // 0..1435
    val endMin: Int,    // 5..1440
    val pointerY: Float,
    val anchorY: Float,
    val hasDragged: Boolean = false
) {
    val safeStartMinute: Int get() = startMin.coerceIn(0, 1435)
    val safeEndMinute: Int get() = endMin.coerceIn(safeStartMinute + TIMELINE_STEP_MIN, 1439)
}

private data class DayEventMoveDrag(
    val occ: EventOccurrence,
    val displayDurationMin: Int,
    val newStartMin: Int,
    val rawTopPx: Float,
    val pointerYInTimeline: Float
)

private data class DayEventResizeDrag(
    val occ: EventOccurrence,
    val startMin: Int,
    val newEndMin: Int,
    val rawBottomPx: Float,
    val pointerYInTimeline: Float
)

private data class DayTaskDropDrag(
    val task: TaskEntity,
    val durationMin: Int,
    val pointerInRoot: Offset,
    val snappedStartMin: Int?,
    val isOverTimeline: Boolean
)

private fun formatTimelineMinute(totalMin: Int): String {
    if (totalMin >= 1440) return "24:00"
    val safe = totalMin.coerceIn(0, 1439)
    return String.format("%02d:%02d", safe / 60, safe % 60)
}

private fun formatDurationMinutesLabel(startMin: Int, endMin: Int): String {
    val mins = (endMin - startMin).coerceAtLeast(TIMELINE_STEP_MIN)
    val hrs = mins / 60
    val rem = mins % 60
    return when {
        hrs > 0 && rem > 0 -> "${hrs}小时${rem}分"
        hrs > 0 -> "${hrs}小时"
        else -> "${rem}分钟"
    }
}

private val HOUR_LABELS: Array<String> = Array(24) { h ->
    if (h < 10) "0$h:00" else "$h:00"
}

private val DAY_PAGER_BASE_EPOCH_DAY: Long = DateYmd(1900, 1, 1).toEpochDay()
private val DAY_PAGER_PAGE_COUNT: Int = (DateYmd(2100, 12, 31).toEpochDay() - DAY_PAGER_BASE_EPOCH_DAY + 1L).toInt()

private fun dateToDayPage(date: DateYmd): Int =
    (date.toEpochDay() - DAY_PAGER_BASE_EPOCH_DAY).toInt().coerceIn(0, DAY_PAGER_PAGE_COUNT - 1)

private fun dayPageToDate(page: Int): DateYmd =
    DateTimeUtil.fromEpochDay(DAY_PAGER_BASE_EPOCH_DAY + page.coerceIn(0, DAY_PAGER_PAGE_COUNT - 1))

@Composable
internal fun DayTimelineView(
    today: DateYmd,
    date: DateYmd,
    showLunar: Boolean,
    showHolidays: Boolean,
    eventsByDate: Map<DateYmd, List<EventOccurrence>>,
    tasksByDate: Map<DateYmd, List<TaskEntity>>,
    tasksById: Map<Long, TaskEntity> = emptyMap(),
    coursesByDate: Map<DateYmd, List<CalendarCourseOccurrence>> = emptyMap(),
    busyBlocksByDate: Map<String, List<BusyBlockEntity>>,
    routineSegments: List<RoutineDaySegment> = emptyList(),
    hourHeightDp: Float = 62f,
    onUpdateHourHeightDp: (Float) -> Unit = {},
    onSelectDate: (DateYmd) -> Unit,
    onClickEvent: (EventOccurrence) -> Unit,
    onMoveEvent: (EventOccurrence, DateYmd, Int) -> Unit = { _, _, _ -> },
    onResizeEvent: (EventOccurrence, DateYmd, Int) -> Unit = { _, _, _ -> },
    onClickBusyBlock: (BusyBlockEntity) -> Unit = {},
    onDeleteBusy: (Long) -> Unit = {},
    onClickTask: (Long) -> Unit,
    onClickCourse: (Long) -> Unit = {},
    onCreateEventInRange: (DateYmd, Int, Int) -> Unit = { _, _, _ -> },
    timeboxCandidateTasks: List<TaskEntity> = emptyList(),
    mitTaskIds: Set<Long> = emptySet(),
    mitSubtaskLabelsByTaskId: Map<Long, String> = emptyMap(),
    estimatedPomodoros: Map<Long, Int> = emptyMap(),
    pomodoroMinutes: Int = 25,
    onQuickTimeboxTask: ((TaskEntity, DateYmd, Int, Int) -> Unit)? = null,
    isActiveTab: Boolean = true,
    modifier: Modifier = Modifier
) {
    val targetPage = remember(date) { dateToDayPage(date) }
    val pagerState = rememberPagerState(
        initialPage = targetPage,
        pageCount = { DAY_PAGER_PAGE_COUNT }
    )
    var isDraggingTimeRange by remember { mutableStateOf(false) }
    val latestDate by rememberUpdatedState(date)
    val latestOnSelectDate by rememberUpdatedState(onSelectDate)

    LaunchedEffect(targetPage) {
        if (pagerState.currentPage != targetPage) {
            if (kotlin.math.abs(pagerState.currentPage - targetPage) <= 3) {
                pagerState.animateScrollToPage(
                    page = targetPage,
                    animationSpec = tween(durationMillis = 195, easing = ShichengMotion.EmphasizedDecelerate)
                )
            } else {
                pagerState.scrollToPage(targetPage)
            }
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settled ->
                val curPage = dateToDayPage(latestDate)
                if (settled != curPage) {
                    latestOnSelectDate(dayPageToDate(settled))
                }
            }
    }

    HorizontalPager(
        state = pagerState,
        beyondViewportPageCount = 1,
        userScrollEnabled = !isDraggingTimeRange,
        key = { it },
        modifier = modifier.testTag("calendar_day_pager")
    ) { page ->
        val pageDate = remember(page) { dayPageToDate(page) }
        val pageEvents = eventsByDate[pageDate].orEmpty()
        val pageTasks = tasksByDate[pageDate].orEmpty()
        val pageCourses = coursesByDate[pageDate].orEmpty()
        val pageBusyBlocks = busyBlocksByDate[pageDate.toIsoString()].orEmpty()
        DayTimelinePageContent(
            today = today,
            date = pageDate,
            showLunar = showLunar,
            showHolidays = showHolidays,
            events = pageEvents,
            tasks = pageTasks,
            tasksById = tasksById,
            courses = pageCourses,
            busyBlocks = pageBusyBlocks,
            routineSegments = routineSegments,
            hourHeightDp = hourHeightDp,
            onUpdateHourHeightDp = onUpdateHourHeightDp,
            onClickEvent = onClickEvent,
            onMoveEvent = onMoveEvent,
            onResizeEvent = onResizeEvent,
            onClickBusyBlock = onClickBusyBlock,
            onDeleteBusy = onDeleteBusy,
            onClickTask = onClickTask,
            onClickCourse = onClickCourse,
            onCreateEventInRange = onCreateEventInRange,
            timeboxCandidateTasks = timeboxCandidateTasks,
            mitTaskIds = mitTaskIds,
            mitSubtaskLabelsByTaskId = mitSubtaskLabelsByTaskId,
            estimatedPomodoros = estimatedPomodoros,
            pomodoroMinutes = pomodoroMinutes,
            onQuickTimeboxTask = onQuickTimeboxTask,
            isActiveTab = isActiveTab,
            onDragStateChange = { dragging -> isDraggingTimeRange = dragging },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun DayTimelinePageContent(
    today: DateYmd,
    date: DateYmd,
    showLunar: Boolean,
    showHolidays: Boolean,
    events: List<EventOccurrence>,
    tasks: List<TaskEntity>,
    tasksById: Map<Long, TaskEntity>,
    courses: List<CalendarCourseOccurrence>,
    busyBlocks: List<BusyBlockEntity>,
    routineSegments: List<RoutineDaySegment>,
    hourHeightDp: Float,
    onUpdateHourHeightDp: (Float) -> Unit,
    onClickEvent: (EventOccurrence) -> Unit,
    onMoveEvent: (EventOccurrence, DateYmd, Int) -> Unit,
    onResizeEvent: (EventOccurrence, DateYmd, Int) -> Unit,
    onClickBusyBlock: (BusyBlockEntity) -> Unit,
    onDeleteBusy: (Long) -> Unit,
    onClickTask: (Long) -> Unit,
    onClickCourse: (Long) -> Unit,
    onCreateEventInRange: (DateYmd, Int, Int) -> Unit,
    timeboxCandidateTasks: List<TaskEntity>,
    mitTaskIds: Set<Long>,
    mitSubtaskLabelsByTaskId: Map<Long, String> = emptyMap(),
    estimatedPomodoros: Map<Long, Int>,
    pomodoroMinutes: Int,
    onQuickTimeboxTask: ((TaskEntity, DateYmd, Int, Int) -> Unit)?,
    isActiveTab: Boolean = true,
    onDragStateChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val allDayEvents = remember(events) { events.filter { it.event.isAllDay } }
    val dayTasks = remember(tasks) { tasks.sortedBy { it.status == TaskStatus.DONE } }
    val timedEvents = remember(events) { events.filter { !it.event.isAllDay }.sortedBy { it.startMillis } }
    val placedEvents = remember(timedEvents) { computeSideBySideLayout(timedEvents) }
    var liveHourHeightDp by remember { mutableFloatStateOf(hourHeightDp.coerceIn(36f, 110f)) }
    var isPinchZooming by remember { mutableStateOf(false) }
    LaunchedEffect(hourHeightDp) {
        if (!isPinchZooming) {
            liveHourHeightDp = hourHeightDp.coerceIn(36f, 110f)
        }
    }
    val hourHeight: Dp = liveHourHeightDp.dp
    val latestOnUpdateHourHeight by rememberUpdatedState(onUpdateHourHeightDp)
    var nowTime by remember { mutableStateOf(DateTimeUtil.timeFromMillis(System.currentTimeMillis())) }
    LaunchedEffect(date == today, isActiveTab) {
        if (date != today || !isActiveTab) return@LaunchedEffect
        while (true) {
            val nowMs = System.currentTimeMillis()
            nowTime = DateTimeUtil.timeFromMillis(nowMs)
            val msUntilNextMinute = (60_000L - (nowMs % 60_000L)).coerceAtLeast(1_000L)
            delay(msUntilNextMinute)
        }
    }
    val deco = remember(date) { LunarCalendar.decorate(date) }
    val dayTags = remember(deco, showHolidays) { deco.highlightTags(showHolidays) }
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val hourHeightPx = with(density) { hourHeight.toPx() }
    val fiveMinPx = hourHeightPx / 12f
    val topPaddingPx = with(density) { 6.dp.toPx() }
    var viewportHeightPx by remember { mutableIntStateOf(0) }
    var timelineViewportRectInRoot by remember { mutableStateOf(Rect.Zero) }

    var dragRange by remember(date) { mutableStateOf<DayTimelineDragRange?>(null) }
    var eventMoveDrag by remember(date) { mutableStateOf<DayEventMoveDrag?>(null) }
    var eventResizeDrag by remember(date) { mutableStateOf<DayEventResizeDrag?>(null) }
    var taskDropDrag by remember(date) { mutableStateOf<DayTaskDropDrag?>(null) }

    val anyDragging = dragRange != null || eventMoveDrag != null || eventResizeDrag != null || taskDropDrag != null || isPinchZooming

    fun resolveTaskDropMinute(rootPointer: Offset, durationMin: Int): Pair<Boolean, Int?> {
        val rect = timelineViewportRectInRoot
        if (rect.height <= 0f) return false to null
        val over = rootPointer.y >= rect.top - 24f && rootPointer.y <= rect.bottom + 48f
        if (!over) return false to null
        val yInViewport = (rootPointer.y - rect.top).coerceIn(0f, rect.height)
        val yInTimeline = (yInViewport + scrollState.value.toFloat() - topPaddingPx).coerceIn(0f, hourHeightPx * 24f)
        val maxStart = (1440 - durationMin.coerceAtLeast(TIMELINE_STEP_MIN)).coerceIn(0, 1435)
        val snapped = ((yInTimeline / fiveMinPx).roundToInt() * TIMELINE_STEP_MIN).coerceIn(0, maxStart)
        return true to snapped
    }

    LaunchedEffect(anyDragging) {
        onDragStateChange(anyDragging)
    }
    DisposableEffect(Unit) {
        onDispose { onDragStateChange(false) }
    }

    LaunchedEffect(date) {
        val targetHour = if (date == today) (nowTime.hour - 1).coerceIn(0, 18) else 8
        val targetPx = with(density) { (hourHeight * targetHour).roundToPx() }
        scrollState.scrollTo(targetPx)
    }

    // Smooth edge auto-scroll when long-press dragging (create range, move event, or drop task from tray)
    LaunchedEffect(anyDragging, date) {
        if (!anyDragging) return@LaunchedEffect
        val edgeZonePx = with(density) { 56.dp.toPx() }
        val maxStepPx = with(density) { 12.dp.toPx() }
        while (true) {
            delay(16L)
            val vpH = viewportHeightPx
            if (vpH <= 0) continue
            val visibleTop = scrollState.value.toFloat()
            val visibleBottom = visibleTop + vpH

            val curCreate = dragRange
            if (curCreate != null) {
                val delta = when {
                    curCreate.pointerY > visibleBottom - edgeZonePx && scrollState.value < scrollState.maxValue -> {
                        val ratio = ((curCreate.pointerY - (visibleBottom - edgeZonePx)) / edgeZonePx).coerceIn(0.2f, 1.5f)
                        maxStepPx * ratio
                    }
                    curCreate.pointerY < visibleTop + edgeZonePx && scrollState.value > 0 -> {
                        val ratio = (((visibleTop + edgeZonePx) - curCreate.pointerY) / edgeZonePx).coerceIn(0.2f, 1.5f)
                        -maxStepPx * ratio
                    }
                    else -> 0f
                }
                if (delta != 0f) {
                    val consumed = scrollState.scrollBy(delta)
                    if (consumed != 0f) {
                        val nextY = (curCreate.pointerY + consumed).coerceIn(0f, hourHeightPx * 24f)
                        val targetMin = ((nextY / fiveMinPx).roundToInt() * TIMELINE_STEP_MIN).coerceIn(0, 1440)
                        val (newStart, newEnd) = if (targetMin >= curCreate.anchorMin) {
                            curCreate.anchorMin to maxOf(targetMin, curCreate.anchorMin + TIMELINE_STEP_MIN).coerceAtMost(1440)
                        } else {
                            targetMin.coerceAtLeast(0) to (curCreate.anchorMin + TIMELINE_STEP_MIN).coerceAtMost(1440)
                        }
                        if (newStart != curCreate.startMin || newEnd != curCreate.endMin) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        dragRange = curCreate.copy(
                            startMin = newStart,
                            endMin = newEnd,
                            pointerY = nextY,
                            hasDragged = true
                        )
                    }
                }
                continue
            }

            val curMove = eventMoveDrag
            if (curMove != null) {
                val delta = when {
                    curMove.pointerYInTimeline > visibleBottom - edgeZonePx && scrollState.value < scrollState.maxValue -> {
                        val ratio = ((curMove.pointerYInTimeline - (visibleBottom - edgeZonePx)) / edgeZonePx).coerceIn(0.2f, 1.5f)
                        maxStepPx * ratio
                    }
                    curMove.pointerYInTimeline < visibleTop + edgeZonePx && scrollState.value > 0 -> {
                        val ratio = (((visibleTop + edgeZonePx) - curMove.pointerYInTimeline) / edgeZonePx).coerceIn(0.2f, 1.5f)
                        -maxStepPx * ratio
                    }
                    else -> 0f
                }
                if (delta != 0f) {
                    val consumed = scrollState.scrollBy(delta)
                    if (consumed != 0f) {
                        val maxTopPx = ((1440 - TIMELINE_STEP_MIN) / 60f) * hourHeightPx
                        val nextTopPx = (curMove.rawTopPx + consumed).coerceIn(0f, maxTopPx)
                        val snapped = ((nextTopPx / fiveMinPx).roundToInt() * TIMELINE_STEP_MIN).coerceIn(0, 1435)
                        if (snapped != curMove.newStartMin) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        eventMoveDrag = curMove.copy(
                            newStartMin = snapped,
                            rawTopPx = nextTopPx,
                            pointerYInTimeline = (curMove.pointerYInTimeline + consumed).coerceIn(0f, hourHeightPx * 24f)
                        )
                    }
                }
                continue
            }

            val curResize = eventResizeDrag
            if (curResize != null) {
                val delta = when {
                    curResize.pointerYInTimeline > visibleBottom - edgeZonePx && scrollState.value < scrollState.maxValue -> {
                        val ratio = ((curResize.pointerYInTimeline - (visibleBottom - edgeZonePx)) / edgeZonePx).coerceIn(0.2f, 1.5f)
                        maxStepPx * ratio
                    }
                    curResize.pointerYInTimeline < visibleTop + edgeZonePx && scrollState.value > 0 -> {
                        val ratio = (((visibleTop + edgeZonePx) - curResize.pointerYInTimeline) / edgeZonePx).coerceIn(0.2f, 1.5f)
                        -maxStepPx * ratio
                    }
                    else -> 0f
                }
                if (delta != 0f) {
                    val consumed = scrollState.scrollBy(delta)
                    if (consumed != 0f) {
                        val minBottomPx = ((curResize.startMin + TIMELINE_STEP_MIN) / 60f) * hourHeightPx
                        val nextBottomPx = (curResize.rawBottomPx + consumed).coerceIn(minBottomPx, hourHeightPx * 24f)
                        val snappedEnd = ((nextBottomPx / fiveMinPx).roundToInt() * TIMELINE_STEP_MIN)
                            .coerceIn(curResize.startMin + TIMELINE_STEP_MIN, 1440)
                        if (snappedEnd != curResize.newEndMin) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        eventResizeDrag = curResize.copy(
                            newEndMin = snappedEnd,
                            rawBottomPx = nextBottomPx,
                            pointerYInTimeline = (curResize.pointerYInTimeline + consumed).coerceIn(0f, hourHeightPx * 24f)
                        )
                    }
                }
                continue
            }

            val curTask = taskDropDrag
            if (curTask != null && curTask.isOverTimeline) {
                val rect = timelineViewportRectInRoot
                val yInVp = curTask.pointerInRoot.y - rect.top
                val delta = when {
                    yInVp > rect.height - edgeZonePx && scrollState.value < scrollState.maxValue -> {
                        val ratio = ((yInVp - (rect.height - edgeZonePx)) / edgeZonePx).coerceIn(0.2f, 1.5f)
                        maxStepPx * ratio
                    }
                    yInVp < edgeZonePx && scrollState.value > 0 -> {
                        val ratio = ((edgeZonePx - yInVp) / edgeZonePx).coerceIn(0.2f, 1.5f)
                        -maxStepPx * ratio
                    }
                    else -> 0f
                }
                if (delta != 0f) {
                    val consumed = scrollState.scrollBy(delta)
                    if (consumed != 0f) {
                        val (over, snapped) = resolveTaskDropMinute(curTask.pointerInRoot, curTask.durationMin)
                        if (snapped != curTask.snappedStartMin && snapped != null) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        taskDropDrag = curTask.copy(isOverTimeline = over, snappedStartMin = snapped)
                    }
                }
            }
        }
    }

    Column(modifier = modifier) {
        if ((showLunar && deco.lunar != null) || dayTags.isNotEmpty() || (showHolidays && deco.badge != HolidayBadge.NONE)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (showLunar && deco.lunar != null) {
                    Text(
                        deco.lunar.fullLabel(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                dayTags.forEach { tag ->
                    CalendarHighlightBadge(
                        label = tag,
                        isSolarTerm = tag == deco.solarTerm && tag != deco.statutoryFestival
                    )
                }
                if (showHolidays && deco.isStatutoryHoliday) {
                    CalendarHighlightBadge(label = "休", isSolarTerm = true)
                } else if (showHolidays && deco.isMakeupWorkday) {
                    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.errorContainer) {
                        Text(
                            "班",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        if (allDayEvents.isNotEmpty() || dayTasks.isNotEmpty()) {
            val stripLabel = when {
                allDayEvents.isNotEmpty() && dayTasks.isNotEmpty() -> "全天·任务"
                allDayEvents.isNotEmpty() -> "全天"
                else -> "到期任务"
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .testTag("day_view_all_day_and_tasks_strip")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stripLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        allDayEvents.forEach { occ ->
                            val accent = occ.event.colorArgb?.let { Color(it.toInt()) } ?: BrandIndigo
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onClickEvent(occ) }
                                    .testTag("day_view_all_day_event_${occ.event.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = accent.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(accent)
                                        )
                                        Text(
                                            text = occ.event.title.ifBlank { "全天日程" },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 156.dp)
                                        )
                                    }
                                }
                            }
                        }
                        dayTasks.forEach { task ->
                            val isDone = task.status == TaskStatus.DONE
                            val tint = if (isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onClickTask(task.id) }
                                    .testTag("day_view_due_task_${task.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isDone) {
                                        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f)
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        tint.copy(alpha = if (isDone) 0.25f else 0.35f)
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.TaskAlt,
                                            contentDescription = if (isDone) "已完成任务" else "待办任务",
                                            tint = tint,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = task.title.ifBlank { "未命名任务" },
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None
                                            ),
                                            color = if (isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 156.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (onQuickTimeboxTask != null && timeboxCandidateTasks.isNotEmpty()) {
            DayTimeboxTaskTray(
                date = date,
                today = today,
                candidateTasks = timeboxCandidateTasks,
                mitTaskIds = mitTaskIds,
                mitSubtaskLabelsByTaskId = mitSubtaskLabelsByTaskId,
                estimatedPomodoros = estimatedPomodoros,
                pomodoroMinutes = pomodoroMinutes,
                pageEvents = events,
                pageCourses = courses,
                pageBusyBlocks = busyBlocks,
                routineSegments = routineSegments,
                draggingTaskId = taskDropDrag?.task?.id,
                onStartTaskDrag = { task, durationMin, rootOffset ->
                    val (over, snapped) = resolveTaskDropMinute(rootOffset, durationMin)
                    taskDropDrag = DayTaskDropDrag(
                        task = task,
                        durationMin = durationMin,
                        pointerInRoot = rootOffset,
                        snappedStartMin = snapped,
                        isOverTimeline = over
                    )
                },
                onUpdateTaskDrag = { dragDelta ->
                    val cur = taskDropDrag ?: return@DayTimeboxTaskTray
                    val nextRoot = cur.pointerInRoot + dragDelta
                    val (over, snapped) = resolveTaskDropMinute(nextRoot, cur.durationMin)
                    if (snapped != null && snapped != cur.snappedStartMin) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    taskDropDrag = cur.copy(
                        pointerInRoot = nextRoot,
                        isOverTimeline = over,
                        snappedStartMin = snapped
                    )
                },
                onEndTaskDrag = {
                    val finalDrop = taskDropDrag
                    taskDropDrag = null
                    if (finalDrop != null && finalDrop.isOverTimeline && finalDrop.snappedStartMin != null) {
                        val sMin = finalDrop.snappedStartMin.coerceIn(0, 1434)
                        val eMin = (sMin + finalDrop.durationMin.coerceAtLeast(TIMELINE_STEP_MIN)).coerceAtMost(1439)
                        onQuickTimeboxTask(finalDrop.task, date, sMin, eMin)
                    }
                },
                onCancelTaskDrag = { taskDropDrag = null },
                onQuickTimeboxTask = onQuickTimeboxTask,
                onClickTask = onClickTask,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    timelineViewportRectInRoot = coords.boundsInRoot()
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        var zooming = false
                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                val zoom = event.calculateZoom()
                                if (!zooming && abs(zoom - 1f) > 0.012f) {
                                    zooming = true
                                    isPinchZooming = true
                                }
                                if (zooming && zoom != 1f) {
                                    val prev = liveHourHeightDp
                                    val next = (prev * zoom).coerceIn(36f, 110f)
                                    if (abs(next - prev) > 0.05f) {
                                        val centerBefore = scrollState.value + viewportHeightPx * 0.5f
                                        val ratio = next / prev
                                        liveHourHeightDp = next
                                        val targetScroll = (centerBefore * ratio - viewportHeightPx * 0.5f).coerceAtLeast(0f)
                                        scrollState.dispatchRawDelta(targetScroll - scrollState.value)
                                    }
                                    event.changes.forEach { it.consume() }
                                }
                            } else if (pressedCount == 0) {
                                break
                            }
                        }
                        if (zooming) {
                            isPinchZooming = false
                            latestOnUpdateHourHeight(liveHourHeightDp)
                        }
                    }
                }
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { viewportHeightPx = it.height }
                .verticalScroll(scrollState, enabled = !anyDragging)
                .padding(bottom = 92.dp, top = 6.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(date, hourHeightPx) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { offset ->
                                val clampedY = offset.y.coerceIn(0f, hourHeightPx * 24f - 1f)
                                val anchorMin = ((clampedY / fiveMinPx).toInt() * TIMELINE_STEP_MIN).coerceIn(0, 1435)
                                val initEndMin = (anchorMin + 30).coerceAtMost(1440)
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                dragRange = DayTimelineDragRange(
                                    anchorMin = anchorMin,
                                    startMin = anchorMin,
                                    endMin = initEndMin,
                                    pointerY = clampedY,
                                    anchorY = clampedY,
                                    hasDragged = false
                                )
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val cur = dragRange ?: return@detectDragGesturesAfterLongPress
                                val nextY = (cur.pointerY + dragAmount.y).coerceIn(0f, hourHeightPx * 24f)
                                val moved = cur.hasDragged || abs(nextY - cur.anchorY) > fiveMinPx * 0.65f
                                if (moved) {
                                    val targetMin = ((nextY / fiveMinPx).roundToInt() * TIMELINE_STEP_MIN).coerceIn(0, 1440)
                                    val (newStart, newEnd) = if (targetMin >= cur.anchorMin) {
                                        cur.anchorMin to maxOf(targetMin, cur.anchorMin + TIMELINE_STEP_MIN).coerceAtMost(1440)
                                    } else {
                                        targetMin.coerceAtLeast(0) to (cur.anchorMin + TIMELINE_STEP_MIN).coerceAtMost(1440)
                                    }
                                    if (newStart != cur.startMin || newEnd != cur.endMin) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    dragRange = cur.copy(
                                        startMin = newStart,
                                        endMin = newEnd,
                                        pointerY = nextY,
                                        hasDragged = true
                                    )
                                } else {
                                    dragRange = cur.copy(pointerY = nextY)
                                }
                            },
                            onDragEnd = {
                                val finalRange = dragRange
                                dragRange = null
                                if (finalRange != null) {
                                    onCreateEventInRange(date, finalRange.safeStartMinute, finalRange.safeEndMinute)
                                }
                            },
                            onDragCancel = {
                                dragRange = null
                            }
                        )
                    }
            ) {
                for (h in 0..23) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(hourHeight)
                            .clickable {
                                val startMin = h * 60
                                val endMin = if (h < 23) (h + 1) * 60 else 23 * 60 + 59
                                onCreateEventInRange(date, startMin, endMin)
                            }
                            .semantics { contentDescription = "在 ${HOUR_LABELS[h]} 新建日程，或长按拖动选择时段（5分钟精度）" }
                            .testTag("calendar_day_hour_slot_$h"),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            HOUR_LABELS[h],
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(52.dp).padding(start = 10.dp)
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    }
                }
            }

            val dayStartMs = remember(date) { date.toStartOfDayMillis() }
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(hourHeight * 24)
                    .padding(start = 56.dp, end = 12.dp)
            ) {
                val totalWidth = maxWidth

                // Fixed daily meal & sleep routine background bands (Day View only, non-blocking for taps/drags)
                routineSegments.forEach { seg ->
                    val sMin = seg.startMinute.coerceIn(0, 1435)
                    val eMin = seg.endMinute.coerceIn(sMin + 5, 1440)
                    val topDp = hourHeight * (sMin / 60f)
                    val hDp = (hourHeight * ((eMin - sMin) / 60f)).coerceAtLeast(18.dp)
                    val accent = Color(seg.kind.colorArgb)
                    Box(
                        modifier = Modifier
                            .offset(x = 0.dp, y = topDp)
                            .width(totalWidth)
                            .height(hDp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(accent.copy(alpha = 0.08f))
                    ) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .width(2.5.dp)
                                    .fillMaxHeight()
                                    .background(accent.copy(alpha = 0.42f))
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${seg.label} · ${formatTimelineMinute(sMin)}–${formatTimelineMinute(eMin)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent.copy(alpha = 0.78f),
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                busyBlocks.forEach { b ->
                    val startMin = ((b.startTime - dayStartMs) / 60_000L).toInt().coerceIn(0, 1435)
                    val endMin = ((b.endTime - dayStartMs) / 60_000L).toInt().coerceIn(startMin + 5, 1440)
                    val topDp = hourHeight * (startMin / 60f)
                    val hDp = (hourHeight * ((endMin - startMin) / 60f)).coerceAtLeast(24.dp)
                    Box(
                        modifier = Modifier
                            .offset(x = totalWidth * 0.72f, y = topDp)
                            .width(totalWidth * 0.28f)
                            .height(hDp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.78f))
                            .clickable { onClickBusyBlock(b) }
                            .padding(5.dp)
                            .testTag("calendar_day_busy_${b.id}")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                "占用 ${b.note}".trim(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (hDp >= 34.dp) {
                                Text(
                                    "${formatTimelineMinute(startMin)}–${formatTimelineMinute(endMin)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                placedEvents.forEach { pe ->
                    val startMin = ((pe.occ.startMillis - dayStartMs) / 60_000L).toInt().coerceIn(0, 1435)
                    val endMin = ((pe.occ.endMillis - dayStartMs) / 60_000L).toInt().coerceIn(startMin + TIMELINE_STEP_MIN, 1440)
                    val segDurationMin = (endMin - startMin).coerceAtLeast(TIMELINE_STEP_MIN)
                    val topDp = hourHeight * (startMin / 60f)
                    val hDp = (hourHeight * (segDurationMin / 60f)).coerceAtLeast(26.dp)
                    val colWidth = totalWidth / pe.totalColumns
                    val leftDp = colWidth * pe.columnIndex
                    val accent = pe.occ.event.colorArgb?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
                    val linkedTaskId = TimeboxEventUtil.extractLinkedTaskId(pe.occ.event)
                    val linkedTask = linkedTaskId?.let { tasksById[it] }
                    val isCompletedTimebox = linkedTask?.status == TaskStatus.DONE
                    val displayTitle = if (isCompletedTimebox) {
                        "✓ ${pe.occ.event.title.removePrefix("🎯 ").trim()}"
                    } else {
                        pe.occ.event.title
                    }
                    val isBeingMoved = eventMoveDrag?.occ?.let {
                        it.event.id == pe.occ.event.id && it.startMillis == pe.occ.startMillis
                    } == true
                    val isBeingResized = eventResizeDrag?.occ?.let {
                        it.event.id == pe.occ.event.id && it.startMillis == pe.occ.startMillis
                    } == true
                    val timeSubLabel = when {
                        pe.occ.isContinuationFromPrevDay && pe.occ.continuesToNextDay -> "← 续昨日 · 跨天 →"
                        pe.occ.isContinuationFromPrevDay -> "← 续昨日 · 00:00–${formatTimelineMinute(endMin)}"
                        pe.occ.continuesToNextDay -> "${formatTimelineMinute(startMin)}–24:00 · 跨天 →"
                        else -> "${formatTimelineMinute(startMin)}–${formatTimelineMinute(endMin)}"
                    }
                    val latestOnMove by rememberUpdatedState(onMoveEvent)
                    val latestOnResize by rememberUpdatedState(onResizeEvent)

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = accent.copy(alpha = if (isCompletedTimebox) 0.08f else 0.17f),
                        modifier = Modifier
                            .offset(x = leftDp + 2.dp, y = topDp)
                            .width((colWidth - 4.dp).coerceAtLeast(36.dp))
                            .height(hDp)
                            .alpha(if (isBeingMoved || isBeingResized) 0.28f else if (isCompletedTimebox) 0.72f else 1f)
                            .then(
                                if (!pe.occ.isContinuationFromPrevDay) {
                                    Modifier.pointerInput(pe.occ.event.id, pe.occ.startMillis, date, hourHeightPx) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { localOffset ->
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                val initTopPx = (startMin / 60f) * hourHeightPx
                                                val snappedInit = ((startMin.toFloat() / TIMELINE_STEP_MIN).roundToInt() * TIMELINE_STEP_MIN).coerceIn(0, 1435)
                                                val fullDurMin = ((pe.occ.fullEndMillis - pe.occ.fullStartMillis) / 60_000L)
                                                    .toInt()
                                                    .coerceAtLeast(TIMELINE_STEP_MIN)
                                                eventMoveDrag = DayEventMoveDrag(
                                                    occ = pe.occ,
                                                    displayDurationMin = fullDurMin,
                                                    newStartMin = snappedInit,
                                                    rawTopPx = initTopPx,
                                                    pointerYInTimeline = initTopPx + localOffset.y
                                                )
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                val cur = eventMoveDrag ?: return@detectDragGesturesAfterLongPress
                                                val maxTopPx = ((1440 - TIMELINE_STEP_MIN) / 60f) * hourHeightPx
                                                val nextTopPx = (cur.rawTopPx + dragAmount.y).coerceIn(0f, maxTopPx)
                                                val snapped = ((nextTopPx / fiveMinPx).roundToInt() * TIMELINE_STEP_MIN).coerceIn(0, 1435)
                                                if (snapped != cur.newStartMin) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                eventMoveDrag = cur.copy(
                                                    newStartMin = snapped,
                                                    rawTopPx = nextTopPx,
                                                    pointerYInTimeline = (cur.pointerYInTimeline + dragAmount.y).coerceIn(0f, hourHeightPx * 24f)
                                                )
                                            },
                                            onDragEnd = {
                                                val finalMove = eventMoveDrag
                                                eventMoveDrag = null
                                                if (finalMove != null) {
                                                    latestOnMove(finalMove.occ, date, finalMove.newStartMin)
                                                }
                                            },
                                            onDragCancel = {
                                                eventMoveDrag = null
                                            }
                                        )
                                    }
                                } else {
                                    Modifier
                                }
                            )
                            .clickable { onClickEvent(pe.occ) }
                            .testTag("calendar_day_event_${pe.occ.event.id}_${startMin}")
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                Box(
                                    modifier = Modifier
                                        .width(3.5.dp)
                                        .fillMaxHeight()
                                        .background(accent.copy(alpha = if (isCompletedTimebox) 0.45f else 1f))
                                )
                                Column(
                                    modifier = Modifier
                                        .padding(start = 7.dp, end = 7.dp, top = 3.dp, bottom = if (!pe.occ.continuesToNextDay && hDp >= 34.dp) 10.dp else 3.dp),
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Text(
                                        text = displayTitle,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isCompletedTimebox) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                        textDecoration = if (isCompletedTimebox) TextDecoration.LineThrough else TextDecoration.None,
                                        maxLines = if (hDp >= 48.dp) 2 else 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (hDp >= 34.dp || pe.occ.isContinuationFromPrevDay || pe.occ.continuesToNextDay) {
                                        Text(
                                            text = timeSubLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (pe.occ.isContinuationFromPrevDay || pe.occ.continuesToNextDay) {
                                                accent
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            // Bottom-edge drag handle to resize duration in 5-minute steps
                            if (!pe.occ.continuesToNextDay) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(14.dp)
                                        .pointerInput(pe.occ.event.id, pe.occ.startMillis, endMin, date, hourHeightPx) {
                                            detectVerticalDragGestures(
                                                onDragStart = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    val initBottomPx = (endMin / 60f) * hourHeightPx
                                                    val snappedInit = ((endMin.toFloat() / TIMELINE_STEP_MIN).roundToInt() * TIMELINE_STEP_MIN)
                                                        .coerceIn(startMin + TIMELINE_STEP_MIN, 1440)
                                                    eventResizeDrag = DayEventResizeDrag(
                                                        occ = pe.occ,
                                                        startMin = startMin,
                                                        newEndMin = snappedInit,
                                                        rawBottomPx = initBottomPx,
                                                        pointerYInTimeline = initBottomPx
                                                    )
                                                },
                                                onVerticalDrag = { change, dragAmount ->
                                                    change.consume()
                                                    val cur = eventResizeDrag ?: return@detectVerticalDragGestures
                                                    val minBottomPx = ((cur.startMin + TIMELINE_STEP_MIN) / 60f) * hourHeightPx
                                                    val nextBottomPx = (cur.rawBottomPx + dragAmount).coerceIn(minBottomPx, hourHeightPx * 24f)
                                                    val snappedEnd = ((nextBottomPx / fiveMinPx).roundToInt() * TIMELINE_STEP_MIN)
                                                        .coerceIn(cur.startMin + TIMELINE_STEP_MIN, 1440)
                                                    if (snappedEnd != cur.newEndMin) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    }
                                                    eventResizeDrag = cur.copy(
                                                        newEndMin = snappedEnd,
                                                        rawBottomPx = nextBottomPx,
                                                        pointerYInTimeline = nextBottomPx
                                                    )
                                                },
                                                onDragEnd = {
                                                    val finalResize = eventResizeDrag
                                                    eventResizeDrag = null
                                                    if (finalResize != null) {
                                                        latestOnResize(finalResize.occ, date, finalResize.newEndMin)
                                                    }
                                                },
                                                onDragCancel = {
                                                    eventResizeDrag = null
                                                }
                                            )
                                        }
                                        .testTag("calendar_day_event_resize_${pe.occ.event.id}"),
                                    contentAlignment = Alignment.BottomCenter
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(bottom = 3.dp)
                                            .width(26.dp)
                                            .height(3.dp)
                                            .clip(CircleShape)
                                            .background(accent.copy(alpha = 0.45f))
                                    )
                                }
                            }
                        }
                    }
                }

                // Optional overlaid courses on Day timeline
                courses.forEach { co ->
                    val startMin = ((co.startMillis - dayStartMs) / 60_000L).toInt().coerceIn(0, 1420)
                    val endMin = ((co.endMillis - dayStartMs) / 60_000L).toInt().coerceIn(startMin + 30, 1440)
                    val topDp = hourHeight * (startMin / 60f)
                    val hDp = (hourHeight * ((endMin - startMin) / 60f)).coerceAtLeast(34.dp)
                    val accent = Color(co.course.colorArgb)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = accent.copy(alpha = 0.14f),
                        modifier = Modifier
                            .offset(x = 2.dp, y = topDp)
                            .width((totalWidth - 4.dp).coerceAtLeast(48.dp))
                            .height(hDp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onClickCourse(co.course.id) }
                    ) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            Box(modifier = Modifier.width(3.5.dp).fillMaxHeight().background(accent))
                            Column(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(1.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.School,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = co.course.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                val sub = listOfNotNull(
                                    co.course.location.takeIf { it.isNotBlank() },
                                    co.timeLabel
                                ).joinToString(" · ")
                                if (sub.isNotBlank()) {
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                if (date == today) {
                    val nowOffset = hourHeight * (nowTime.totalMinutes() / 60f)
                    Row(
                        modifier = Modifier
                            .offset(x = (-8).dp, y = nowOffset - 8.dp)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PulsingLiveDot(color = MaterialTheme.colorScheme.error, size = 7.dp)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(2.dp)
                                .background(MaterialTheme.colorScheme.error)
                        )
                    }
                }

                // Live visual range preview while long-press dragging on empty Day timeline (5-min granularity)
                dragRange?.let { sel ->
                    val topDp = hourHeight * (sel.startMin / 60f)
                    val hDp = (hourHeight * ((sel.endMin - sel.startMin) / 60f)).coerceAtLeast(22.dp)
                    val accent = MaterialTheme.colorScheme.primary
                    Box(
                        modifier = Modifier
                            .offset(x = 2.dp, y = topDp)
                            .width((totalWidth - 4.dp).coerceAtLeast(60.dp))
                            .height(hDp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(accent.copy(alpha = 0.24f))
                            .testTag("calendar_day_drag_selection_preview")
                    ) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            Box(modifier = Modifier.width(4.dp).fillMaxHeight().background(accent))
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 10.dp, vertical = 2.dp),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "${formatTimelineMinute(sel.startMin)} – ${formatTimelineMinute(sel.endMin)} · ${formatDurationMinutesLabel(sel.startMin, sel.endMin)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 2.dp, end = 10.dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(accent)
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(bottom = 2.dp, end = 10.dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(accent)
                        )
                    }
                }

                // Live elevated preview while long-press dragging an existing event to reschedule (5-min granularity)
                eventMoveDrag?.let { mv ->
                    val endMinRaw = mv.newStartMin + mv.displayDurationMin
                    val endMinClamped = endMinRaw.coerceAtMost(1440)
                    val endLabel = when {
                        endMinRaw > 1440 -> {
                            val extraDays = endMinRaw / 1440
                            val remMin = endMinRaw % 1440
                            if (extraDays == 1) "次日 ${formatTimelineMinute(remMin)}" else "+${extraDays}天 ${formatTimelineMinute(remMin)}"
                        }
                        else -> formatTimelineMinute(endMinRaw)
                    }
                    val topDp = hourHeight * (mv.newStartMin / 60f)
                    val hDp = (hourHeight * ((endMinClamped - mv.newStartMin) / 60f)).coerceAtLeast(28.dp)
                    val accent = mv.occ.event.colorArgb?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = accent.copy(alpha = 0.28f),
                        border = BorderStroke(1.5.dp, accent),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .offset(x = 2.dp, y = topDp)
                            .width((totalWidth - 4.dp).coerceAtLeast(60.dp))
                            .height(hDp)
                            .testTag("calendar_day_event_move_preview")
                    ) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            Box(modifier = Modifier.width(4.dp).fillMaxHeight().background(accent))
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "${mv.occ.event.title} · ${formatTimelineMinute(mv.newStartMin)}–$endLabel",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Live elevated preview while dragging the bottom edge of an event to resize duration (5-min granularity)
                eventResizeDrag?.let { rs ->
                    val topDp = hourHeight * (rs.startMin / 60f)
                    val hDp = (hourHeight * ((rs.newEndMin - rs.startMin) / 60f)).coerceAtLeast(26.dp)
                    val accent = rs.occ.event.colorArgb?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = accent.copy(alpha = 0.28f),
                        border = BorderStroke(1.5.dp, accent),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .offset(x = 2.dp, y = topDp)
                            .width((totalWidth - 4.dp).coerceAtLeast(60.dp))
                            .height(hDp)
                            .testTag("calendar_day_event_resize_preview")
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                Box(modifier = Modifier.width(4.dp).fillMaxHeight().background(accent))
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = "${rs.occ.event.title} · ${formatTimelineMinute(rs.startMin)}–${formatTimelineMinute(rs.newEndMin)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 3.dp)
                                    .width(34.dp)
                                    .height(3.5.dp)
                                    .clip(CircleShape)
                                    .background(accent)
                            )
                        }
                    }
                }

                // Live ghost drop target when dragging a task directly from DayTimeboxTaskTray onto the timeline
                taskDropDrag?.let { td ->
                    val sMin = td.snappedStartMin
                    if (td.isOverTimeline && sMin != null) {
                        val eMin = (sMin + td.durationMin).coerceAtMost(1440)
                        val topDp = hourHeight * (sMin / 60f)
                        val hDp = (hourHeight * ((eMin - sMin) / 60f)).coerceAtLeast(28.dp)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = BrandIndigo.copy(alpha = 0.24f),
                            border = BorderStroke(1.5.dp, BrandIndigo),
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .offset(x = 2.dp, y = topDp)
                                .width((totalWidth - 4.dp).coerceAtLeast(60.dp))
                                .height(hDp)
                                .testTag("calendar_day_task_drop_preview")
                        ) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                Box(modifier = Modifier.width(4.dp).fillMaxHeight().background(BrandIndigo))
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = "🎯 ${td.task.title} · ${formatTimelineMinute(sMin)}–${formatTimelineMinute(eMin)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = BrandIndigo,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        // Floating live time pill above the timeline while any drag or zoom is active so finger never obscures readout
        val pillText = when {
            isPinchZooming -> "时间轴缩放 · ${liveHourHeightDp.roundToInt()}dp/小时"
            dragRange != null -> {
                val sel = dragRange!!
                "新建时段：${formatTimelineMinute(sel.startMin)} – ${formatTimelineMinute(sel.endMin)} · ${formatDurationMinutesLabel(sel.startMin, sel.endMin)}"
            }
            eventResizeDrag != null -> {
                val rs = eventResizeDrag!!
                "调整时长：${formatTimelineMinute(rs.startMin)} – ${formatTimelineMinute(rs.newEndMin)} · ${formatDurationMinutesLabel(rs.startMin, rs.newEndMin)}"
            }
            eventMoveDrag != null -> {
                val mv = eventMoveDrag!!
                val endMinRaw = mv.newStartMin + mv.displayDurationMin
                val endLabel = when {
                    endMinRaw > 1440 -> {
                        val extraDays = endMinRaw / 1440
                        val remMin = endMinRaw % 1440
                        if (extraDays == 1) "次日 ${formatTimelineMinute(remMin)}" else "+${extraDays}天 ${formatTimelineMinute(remMin)}"
                    }
                    else -> formatTimelineMinute(endMinRaw)
                }
                "调整时间：${formatTimelineMinute(mv.newStartMin)} – $endLabel · ${mv.occ.event.title}"
            }
            taskDropDrag != null -> {
                val td = taskDropDrag!!
                val sMin = td.snappedStartMin
                if (td.isOverTimeline && sMin != null) {
                    val eMin = (sMin + td.durationMin).coerceAtMost(1440)
                    "松手排入：${formatTimelineMinute(sMin)} – ${formatTimelineMinute(eMin)} · ${td.task.title}"
                } else {
                    "向下拖至时间轴排程（5分钟精度）：${td.task.title}"
                }
            }
            else -> null
        }
        if (pillText != null) {
            Surface(
                shape = CircleShape,
                color = if (taskDropDrag != null) BrandIndigo else MaterialTheme.colorScheme.primary,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp, start = 16.dp, end = 16.dp)
                    .testTag("calendar_day_drag_selection_pill")
            ) {
                Text(
                    text = pillText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }
        }
    }
}

private data class PlacedTimelineEvent(
    val occ: EventOccurrence,
    val columnIndex: Int,
    val totalColumns: Int
)

private fun computeSideBySideLayout(events: List<EventOccurrence>): List<PlacedTimelineEvent> {
    if (events.isEmpty()) return emptyList()
    val result = mutableListOf<PlacedTimelineEvent>()
    val sorted = events.sortedBy { it.startMillis }
    var cluster = mutableListOf<EventOccurrence>()
    var clusterMaxEnd = Long.MIN_VALUE

    fun flushCluster() {
        if (cluster.isEmpty()) return
        val colEnds = mutableListOf<Long>()
        val assignments = mutableListOf<Pair<EventOccurrence, Int>>()
        for (ev in cluster) {
            var assigned = -1
            for (c in colEnds.indices) {
                if (colEnds[c] <= ev.startMillis) {
                    assigned = c
                    colEnds[c] = maxOf(ev.endMillis, ev.startMillis + 15 * 60_000L)
                    break
                }
            }
            if (assigned < 0) {
                assigned = colEnds.size
                colEnds.add(maxOf(ev.endMillis, ev.startMillis + 15 * 60_000L))
            }
            assignments.add(ev to assigned)
        }
        val totalCols = colEnds.size.coerceAtLeast(1)
        assignments.forEach { (ev, col) -> result.add(PlacedTimelineEvent(ev, col, totalCols)) }
        cluster = mutableListOf()
        clusterMaxEnd = Long.MIN_VALUE
    }

    for (ev in sorted) {
        val effEnd = maxOf(ev.endMillis, ev.startMillis + 15 * 60_000L)
        if (cluster.isEmpty() || ev.startMillis < clusterMaxEnd) {
            cluster.add(ev)
            if (effEnd > clusterMaxEnd) clusterMaxEnd = effEnd
        } else {
            flushCluster()
            cluster.add(ev)
            clusterMaxEnd = effEnd
        }
    }
    flushCluster()
    return result
}

@Composable
internal fun AgendaViewContent(
    today: DateYmd,
    startDate: DateYmd,
    endDate: DateYmd,
    showLunar: Boolean,
    showHolidays: Boolean,
    eventsByDate: Map<DateYmd, List<EventOccurrence>>,
    tasksByDate: Map<DateYmd, List<TaskEntity>>,
    coursesByDate: Map<DateYmd, List<CalendarCourseOccurrence>> = emptyMap(),
    busyBlocksByDate: Map<String, List<BusyBlockEntity>> = emptyMap(),
    onClickEvent: (EventOccurrence) -> Unit,
    onDeleteEvent: (EventOccurrence) -> Unit,
    onClickTask: (Long) -> Unit,
    onToggleTaskComplete: (Long) -> Unit = {},
    onClickCourse: (Long) -> Unit = {},
    onClickBusyBlock: (BusyBlockEntity) -> Unit = {},
    onDeleteBusy: (Long) -> Unit = {},
    onOpenDayView: (DateYmd) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var agendaFilter by rememberSaveable { mutableStateOf("ALL") } // ALL / EVENT / TASK / COURSE / BUSY
    val busyByDateYmd = remember(busyBlocksByDate) {
        buildMap<DateYmd, List<BusyBlockEntity>> {
            busyBlocksByDate.forEach { (iso, list) ->
                val parsed = DateYmd.parse(iso)
                if (parsed != null && list.isNotEmpty()) put(parsed, list)
            }
        }
    }
    val hasAnyBusyInRange = remember(startDate, endDate, busyByDateYmd) {
        busyByDateYmd.any { (d, list) -> d in startDate..endDate && list.isNotEmpty() }
    }
    LaunchedEffect(hasAnyBusyInRange) {
        if (!hasAnyBusyInRange && agendaFilter == "BUSY") agendaFilter = "ALL"
    }

    val allDates = remember(startDate, endDate, eventsByDate, tasksByDate, coursesByDate, busyByDateYmd, agendaFilter) {
        val keys = buildSet {
            if (agendaFilter == "ALL" || agendaFilter == "EVENT") addAll(eventsByDate.keys)
            if (agendaFilter == "ALL" || agendaFilter == "TASK") addAll(tasksByDate.keys)
            if (agendaFilter == "ALL" || agendaFilter == "COURSE") addAll(coursesByDate.keys)
            if (agendaFilter == "ALL" || agendaFilter == "BUSY") addAll(busyByDateYmd.keys)
        }
        keys.filter { it in startDate..endDate }.sorted()
    }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val filterItems = buildList {
                add("ALL" to "全部")
                add("EVENT" to "日程")
                add("TASK" to "任务")
                if (coursesByDate.isNotEmpty()) add("COURSE" to "课程")
                if (hasAnyBusyInRange) add("BUSY" to "占用")
            }
            filterItems.forEach { (key, label) ->
                com.example.ui.theme.TonalPillChip(
                    label = label,
                    selected = agendaFilter == key,
                    onClick = { agendaFilter = key },
                    modifier = Modifier.testTag("agenda_filter_${key.lowercase()}")
                )
            }
        }

        if (allDates.isEmpty()) {
            EmptyStateView(
                icon = Icons.Default.EventAvailable,
                title = "该时间范围内暂无安排",
                subtitle = "${startDate.toIsoString()} 至 ${endDate.toIsoString()} 无匹配日程",
                actionLabel = if (agendaFilter != "ALL") "查看全部" else null,
                onAction = if (agendaFilter != "ALL") ({ agendaFilter = "ALL" }) else null,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
            return@Column
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp, 6.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            allDates.forEach { d ->
                val dayCourses = if (agendaFilter == "ALL" || agendaFilter == "COURSE") coursesByDate[d].orEmpty() else emptyList()
                val dayEvents = if (agendaFilter == "ALL" || agendaFilter == "EVENT") eventsByDate[d].orEmpty() else emptyList()
                val dayTasks = if (agendaFilter == "ALL" || agendaFilter == "TASK") tasksByDate[d].orEmpty() else emptyList()
                val dayBusy = if (agendaFilter == "ALL" || agendaFilter == "BUSY") busyByDateYmd[d].orEmpty() else emptyList()
                if (dayCourses.isEmpty() && dayEvents.isEmpty() && dayTasks.isEmpty() && dayBusy.isEmpty()) return@forEach

                item(key = "ag_hdr_${d.toIsoString()}") {
                    val deco = remember(d) { LunarCalendar.decorate(d) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        var lastAgendaHdrTapMs by remember(d) { mutableLongStateOf(0L) }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    val nowMs = System.currentTimeMillis()
                                    if (nowMs - lastAgendaHdrTapMs <= 340L) {
                                        lastAgendaHdrTapMs = 0L
                                        onOpenDayView(d)
                                    } else {
                                        lastAgendaHdrTapMs = nowMs
                                    }
                                }
                                .padding(vertical = 2.dp)
                                .testTag("agenda_open_day_${d.toIsoString()}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val headerText = buildString {
                                append("${d.toIsoString()} · ${DateTimeUtil.weekdayFullCn(d.dayOfWeekIso())}")
                                if (showLunar && deco.lunar != null) {
                                    append(" · ${deco.lunar.monthNameCn()}${deco.lunar.dayNameCn()}")
                                }
                            }
                            Text(
                                headerText,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (d == today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            deco.highlightTags(showHolidays).take(1).forEach { tag ->
                                CalendarHighlightBadge(
                                    label = tag,
                                    isSolarTerm = tag == deco.solarTerm && tag != deco.statutoryFestival
                                )
                            }
                        }
                    }
                }
                items(dayCourses, key = { "ag_cs_${d.toIsoString()}_${it.course.id}_${it.course.startPeriod}" }) { occ ->
                    CalendarCourseCard(occ = occ, onClick = { onClickCourse(occ.course.id) })
                }
                items(dayEvents, key = { "ag_ev_${d.toIsoString()}_${it.event.id}_${it.startMillis}" }) { occ ->
                    CalendarEventCard(occ, onClick = { onClickEvent(occ) }, onDelete = { onDeleteEvent(occ) })
                }
                items(dayBusy, key = { "ag_bs_${d.toIsoString()}_${it.id}" }) { block ->
                    val sStr = DateTimeUtil.timeFromMillis(block.startTime).toHmString()
                    val eStr = DateTimeUtil.timeFromMillis(block.endTime).toHmString()
                    EditorialSurfaceCard(
                        onClick = { onClickBusyBlock(block) },
                        accentColor = MaterialTheme.colorScheme.outline,
                        cornerRadius = 16.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Block,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = block.note.ifBlank { "占用时段" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "占用时段 · $sStr – $eStr",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onDeleteBusy(block.id) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "删除占用时段", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                items(dayTasks, key = { "ag_tk_${d.toIsoString()}_${it.id}" }) { t ->
                    CalendarTaskCard(
                        task = t,
                        displayDate = d,
                        today = today,
                        onClick = { onClickTask(t.id) },
                        onToggleComplete = { onToggleTaskComplete(t.id) }
                    )
                }
            }
        }
    }
}

@Composable
internal fun CalendarTaskCard(
    task: TaskEntity,
    displayDate: DateYmd,
    today: DateYmd,
    onClick: () -> Unit,
    onToggleComplete: () -> Unit
) {
    val isOverdue = TaskScheduleEngine.isTaskOverdue(task, today)
    val isDueToday = task.dueAt?.let { DateTimeUtil.fromMillis(it) == today } == true
    val isDone = task.status == TaskStatus.DONE
    val accent = when {
        isOverdue -> MaterialTheme.colorScheme.error
        isDueToday -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.secondary
    }
    EditorialSurfaceCard(onClick = onClick, accentColor = accent) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AnimatedCheckCircle(
                checked = isDone,
                onToggle = onToggleComplete,
                accentColor = accent,
                uncheckedBorderColor = accent.copy(alpha = 0.72f),
                modifier = Modifier
                    .semantics {
                        contentDescription = if (isDone) "取消完成：${task.title}" else "标记完成：${task.title}"
                    }
                    .testTag("calendar_task_check_${task.id}")
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    task.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    TaskScheduleEngine.formatCalendarTaskSubtitle(task, displayDate, today),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun CalendarEventCard(
    occ: EventOccurrence,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val accent = occ.event.colorArgb?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
    val timeLabel = when {
        occ.event.isAllDay -> "全天"
        occ.isContinuationFromPrevDay && occ.continuesToNextDay -> "全天跨越（续昨日 → 跨次日）"
        occ.isContinuationFromPrevDay -> "续昨日 · 00:00 – ${DateTimeUtil.timeFromMillis(occ.endMillis).toHmString()}"
        occ.continuesToNextDay -> "${DateTimeUtil.timeFromMillis(occ.startMillis).toHmString()} – 24:00（跨至次日）"
        else -> "${DateTimeUtil.timeFromMillis(occ.startMillis).toHmString()} – ${DateTimeUtil.timeFromMillis(occ.endMillis).toHmString()}"
    }

    EditorialSurfaceCard(
        onClick = onClick,
        accentColor = accent,
        cornerRadius = 18.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(occ.event.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(2.dp))
                val sub = listOfNotNull(timeLabel, occ.event.location.takeIf { it.isNotBlank() }).joinToString(" · ")
                Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "移入回收站", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
internal fun CalendarCourseCard(
    occ: CalendarCourseOccurrence,
    onClick: () -> Unit
) {
    val accent = Color(occ.course.colorArgb)
    val sub = listOfNotNull(
        occ.timeLabel,
        occ.course.location.takeIf { it.isNotBlank() },
        occ.course.teacher.takeIf { it.isNotBlank() }
    ).joinToString(" · ")

    EditorialSurfaceCard(
        onClick = onClick,
        accentColor = accent,
        cornerRadius = 18.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.School,
                contentDescription = "课程",
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = occ.course.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = sub,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = accent.copy(alpha = 0.14f)
            ) {
                Text(
                    text = "课程",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
internal fun BusyBlockEditorDialog(
    date: DateYmd,
    existing: BusyBlockEntity? = null,
    onDismiss: () -> Unit,
    onSave: (startMin: Int, endMin: Int, note: String) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val dayStartMs = remember(date) { date.toStartOfDayMillis() }
    val initStartMin = remember(existing, dayStartMs) {
        existing?.let { ((it.startTime - dayStartMs) / 60_000L).toInt().coerceIn(0, 1430) } ?: (9 * 60)
    }
    val initEndMin = remember(existing, dayStartMs, initStartMin) {
        existing?.let { ((it.endTime - dayStartMs) / 60_000L).toInt().coerceIn(initStartMin + 5, 1439) } ?: (11 * 60)
    }
    var startMin by remember(existing?.id, date) { mutableIntStateOf(initStartMin) }
    var endMin by remember(existing?.id, date) { mutableIntStateOf(initEndMin) }
    var note by remember(existing?.id, date) { mutableStateOf(existing?.note.orEmpty()) }
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (existing == null) "添加占用时段（${date.toMmDd()}）" else "编辑占用时段（${date.toMmDd()}）")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { pickingStart = true }
                        .testTag("busy_block_start_time_btn")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text("开始时间", style = MaterialTheme.typography.bodyMedium)
                        }
                        Text(
                            text = formatTimelineMinute(startMin),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { pickingEnd = true }
                        .testTag("busy_block_end_time_btn")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text("结束时间", style = MaterialTheme.typography.bodyMedium)
                        }
                        Text(
                            text = formatTimelineMinute(endMin),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    text = "时长：${formatDurationMinutesLabel(startMin, endMin)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注（可选，如开会/外出）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("busy_block_note_input")
                )
                if (existing != null && onDelete != null) {
                    if (confirmDelete) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "确认删除该占用时段？",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { confirmDelete = false }) { Text("保留") }
                            FilledTonalButton(
                                onClick = onDelete,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                                ),
                                modifier = Modifier.testTag("busy_block_confirm_delete_btn")
                            ) { Text("确认删除") }
                        }
                    } else {
                        TextButton(
                            onClick = { confirmDelete = true },
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.testTag("busy_block_delete_btn")
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("删除此占用时段")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(startMin, endMin.coerceAtLeast(startMin + 5), note.trim()) },
                modifier = Modifier.testTag("busy_block_save_btn")
            ) {
                Text(if (existing == null) "添加" else "保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )

    if (pickingStart) {
        WheelTimePickerDialog(
            title = "选择开始时间",
            initialTime = TimeHm(startMin / 60, startMin % 60),
            onDismiss = { pickingStart = false },
            onConfirm = { picked ->
                pickingStart = false
                val nextStart = picked.totalMinutes().coerceIn(0, 1430)
                startMin = nextStart
                if (endMin <= nextStart) {
                    endMin = (nextStart + 30).coerceAtMost(1439)
                }
            }
        )
    }

    if (pickingEnd) {
        WheelTimePickerDialog(
            title = "选择结束时间",
            initialTime = TimeHm(endMin / 60, endMin % 60),
            onDismiss = { pickingEnd = false },
            onConfirm = { picked ->
                pickingEnd = false
                val nextEnd = picked.totalMinutes().coerceIn(5, 1439)
                if (nextEnd <= startMin) {
                    endMin = (startMin + 5).coerceAtMost(1439)
                } else {
                    endMin = nextEnd
                }
            }
        )
    }
}
