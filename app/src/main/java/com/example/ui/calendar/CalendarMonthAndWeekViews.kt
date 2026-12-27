package com.example.ui.calendar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.*
import com.example.data.local.CalendarEventEntity
import com.example.data.local.CourseEntity
import com.example.data.local.TaskEntity
import com.example.ui.components.EditorialSurfaceCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ShichengMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

@Immutable
internal data class EventOccurrence(
    val event: CalendarEventEntity,
    val date: DateYmd,
    val startMillis: Long,
    val endMillis: Long,
    val fullStartMillis: Long = startMillis,
    val fullEndMillis: Long = endMillis,
    val isContinuationFromPrevDay: Boolean = false,
    val continuesToNextDay: Boolean = false
)

@Immutable
internal data class CalendarCourseOccurrence(
    val course: CourseEntity,
    val date: DateYmd,
    val startMillis: Long,
    val endMillis: Long,
    val timeLabel: String
)

@Immutable
internal data class CalendarEventsSnapshot(
    val eventsByDate: Map<DateYmd, List<EventOccurrence>>,
    val tasksByDate: Map<DateYmd, List<TaskEntity>>,
    val coursesByDate: Map<DateYmd, List<CalendarCourseOccurrence>> = emptyMap()
)

internal fun expandCoursesInRange(
    courses: List<CourseEntity>,
    periodMap: Map<Int, PeriodSlot>,
    semesterStartIso: String,
    start: DateYmd,
    end: DateYmd
): Map<DateYmd, List<CalendarCourseOccurrence>> {
    val activeCourses = courses.filter { !it.isTrashed }
    if (activeCourses.isEmpty()) return emptyMap()

    val semesterMondayEpoch: Long? = DateYmd.parse(semesterStartIso)
        ?.let { DateTimeUtil.startOfWeek(it, 1).toEpochDay() }
    val defaultSlot = CourseScheduleEngine.DEFAULT_PERIODS.first()
    val parsedSlots = HashMap<Int, Triple<PeriodSlot, TimeHm, TimeHm>>(periodMap.size + 1)
    periodMap.forEach { (period, slot) ->
        val sHm = TimeHm.parse(slot.startHm) ?: TimeHm(8, 0)
        val eHm = TimeHm.parse(slot.endHm) ?: TimeHm(8, 45)
        parsedSlots[period] = Triple(slot, sHm, eHm)
    }
    val defaultParsed = Triple(
        defaultSlot,
        TimeHm.parse(defaultSlot.startHm) ?: TimeHm(8, 0),
        TimeHm.parse(defaultSlot.endHm) ?: TimeHm(8, 45)
    )

    class PreparsedCourse(
        val course: CourseEntity,
        val weekMask: Int,
        val startHm: TimeHm,
        val endHm: TimeHm,
        val timeLabel: String
    )

    val byDow = Array<MutableList<PreparsedCourse>>(8) { mutableListOf() }
    activeCourses.forEach { c ->
        val dow = c.dayOfWeek
        if (dow !in 1..7) return@forEach
        var mask = 0
        CourseScheduleEngine.resolvedWeeks(c).forEach { w ->
            if (w in 1..CourseScheduleEngine.MAX_WEEKS) mask = mask or (1 shl w)
        }
        if (mask == 0) return@forEach
        val startParsed = parsedSlots[c.startPeriod] ?: defaultParsed
        val endParsed = parsedSlots[c.endPeriod] ?: startParsed
        val periodText = if (c.startPeriod == c.endPeriod) "第${c.startPeriod}节" else "第${c.startPeriod}-${c.endPeriod}节"
        byDow[dow].add(
            PreparsedCourse(
                course = c,
                weekMask = mask,
                startHm = startParsed.second,
                endHm = endParsed.third,
                timeLabel = "${startParsed.first.startHm}–${endParsed.first.endHm} · $periodText"
            )
        )
    }
    for (dow in 1..7) {
        if (byDow[dow].size > 1) {
            byDow[dow].sortBy { it.course.startPeriod }
        }
    }

    val result = linkedMapOf<DateYmd, List<CalendarCourseOccurrence>>()
    var d = start
    while (d <= end) {
        val week = if (semesterMondayEpoch == null) {
            1
        } else {
            val diffDays = d.toEpochDay() - semesterMondayEpoch
            if (diffDays < 0L) {
                d = d.plusDays(1)
                continue
            }
            ((diffDays / 7L).toInt() + 1).coerceAtLeast(1)
        }
        if (week in 1..CourseScheduleEngine.MAX_WEEKS) {
            val weekBit = 1 shl week
            val bucket = byDow[d.dayOfWeekIso()]
            if (bucket.isNotEmpty()) {
                var dayList: MutableList<CalendarCourseOccurrence>? = null
                bucket.forEach { pc ->
                    if ((pc.weekMask and weekBit) != 0) {
                        val sMs = d.toMillisAt(pc.startHm.hour, pc.startHm.minute)
                        val eMs = d.toMillisAt(pc.endHm.hour, pc.endHm.minute).coerceAtLeast(sMs + 30 * 60_000L)
                        val target = dayList ?: ArrayList<CalendarCourseOccurrence>(bucket.size).also { dayList = it }
                        target.add(
                            CalendarCourseOccurrence(
                                course = pc.course,
                                date = d,
                                startMillis = sMs,
                                endMillis = eMs,
                                timeLabel = pc.timeLabel
                            )
                        )
                    }
                }
                if (dayList != null) {
                    result[d] = dayList!!
                }
            }
        }
        d = d.plusDays(1)
    }
    return result
}

private fun appendSegmentedOccurrence(
    ev: CalendarEventEntity,
    instanceStart: Long,
    instanceEnd: Long,
    windowStart: DateYmd,
    windowEnd: DateYmd,
    out: MutableList<EventOccurrence>
) {
    if (ev.isAllDay) {
        val startDate = DateTimeUtil.fromMillis(instanceStart)
        val endDate = maxOf(startDate, DateTimeUtil.fromMillis(instanceEnd))
        var d = maxOf(startDate, windowStart)
        val limit = minOf(endDate, windowEnd)
        while (d <= limit) {
            out.add(
                EventOccurrence(
                    event = ev,
                    date = d,
                    startMillis = d.toStartOfDayMillis(),
                    endMillis = d.toEndOfDayMillis(),
                    fullStartMillis = instanceStart,
                    fullEndMillis = instanceEnd,
                    isContinuationFromPrevDay = d > startDate,
                    continuesToNextDay = d < endDate
                )
            )
            d = d.plusDays(1)
        }
        return
    }

    val safeEnd = instanceEnd.coerceAtLeast(instanceStart)
    val startDate = DateTimeUtil.fromMillis(instanceStart)
    // Subtract 1ms when safeEnd > instanceStart so an event ending at exact 00:00 does not spill a 0-min stub into the next day
    val lastDate = if (safeEnd > instanceStart) {
        DateTimeUtil.fromMillis(safeEnd - 1L).coerceAtLeast(startDate)
    } else {
        startDate
    }

    var d = maxOf(startDate, windowStart)
    val limit = minOf(lastDate, windowEnd)
    while (d <= limit) {
        val dayStartMs = d.toStartOfDayMillis()
        val nextDayStartMs = d.plusDays(1).toStartOfDayMillis()
        val segStart = maxOf(instanceStart, dayStartMs)
        val segEnd = minOf(safeEnd, nextDayStartMs)
        if (segEnd > segStart || (safeEnd == instanceStart && d == startDate)) {
            out.add(
                EventOccurrence(
                    event = ev,
                    date = d,
                    startMillis = segStart,
                    endMillis = segEnd,
                    fullStartMillis = instanceStart,
                    fullEndMillis = safeEnd,
                    isContinuationFromPrevDay = instanceStart < dayStartMs,
                    continuesToNextDay = safeEnd > nextDayStartMs
                )
            )
        }
        d = d.plusDays(1)
    }
}

internal fun expandEventsInRange(
    events: List<CalendarEventEntity>,
    start: DateYmd,
    end: DateYmd
): List<EventOccurrence> {
    val result = mutableListOf<EventOccurrence>()
    events.forEach { ev ->
        if (ev.isTrashed) return@forEach
        val anchor = DateTimeUtil.fromMillis(ev.startTime)
        val duration = (ev.endTime - ev.startTime).coerceAtLeast(0L)
        val allDaySpanDays = if (ev.isAllDay) {
            val rawEnd = DateTimeUtil.fromMillis(ev.endTime).let { if (it < anchor) anchor else it }
            DateTimeUtil.daysBetween(anchor, rawEnd).coerceAtLeast(0)
        } else 0
        val startHm = DateTimeUtil.timeFromMillis(ev.startTime)
        if (ev.recurrenceRule.isNullOrBlank()) {
            appendSegmentedOccurrence(ev, ev.startTime, ev.endTime, start, end, result)
        } else {
            val exceptions = RecurrenceEngine.parseExceptions(ev.exceptionDatesCsv).toSet()
            // Look back enough days so cross-midnight or multi-day recurring instances spill into `start`
            val lookbackDays = if (ev.isAllDay) {
                allDaySpanDays.coerceIn(0, 30)
            } else {
                ((duration / 86_400_000L).toInt() + 1).coerceIn(1, 14)
            }
            val dates = RecurrenceEngine.expand(
                anchor,
                ev.recurrenceRule,
                exceptions,
                start.plusDays(-lookbackDays),
                end
            )
            dates.forEach { d ->
                val sMs = if (ev.isAllDay) d.toStartOfDayMillis() else d.toMillisAt(startHm.hour, startHm.minute)
                val eMs = if (ev.isAllDay) d.plusDays(allDaySpanDays).toEndOfDayMillis() else sMs + duration
                appendSegmentedOccurrence(ev, sMs, eMs, start, end, result)
            }
        }
    }
    return result.sortedWith(compareBy<EventOccurrence>({ it.date.toEpochDay() }, { it.startMillis }, { it.event.id }))
}

@Composable
internal fun CalendarCellSubLabel(
    subLabel: CalendarSubLabel,
    isSelected: Boolean,
    inMonth: Boolean
) {
    if (subLabel.text.isEmpty()) return

    val textColor = when {
        isSelected -> when (subLabel.kind) {
            CalendarSubLabelKind.SOLAR_TERM,
            CalendarSubLabelKind.STATUTORY_FESTIVAL -> MaterialTheme.colorScheme.onPrimary
            CalendarSubLabelKind.TRADITIONAL_FESTIVAL,
            CalendarSubLabelKind.LUNAR_MONTH_FIRST -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.94f)
            else -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.84f)
        }
        subLabel.kind == CalendarSubLabelKind.SOLAR_TERM ->
            MaterialTheme.colorScheme.secondary.copy(alpha = if (inMonth) 1f else 0.45f)
        subLabel.kind == CalendarSubLabelKind.STATUTORY_FESTIVAL ->
            MaterialTheme.colorScheme.primary.copy(alpha = if (inMonth) 1f else 0.45f)
        subLabel.kind == CalendarSubLabelKind.TRADITIONAL_FESTIVAL ->
            MaterialTheme.colorScheme.tertiary.copy(alpha = if (inMonth) 0.96f else 0.42f)
        subLabel.kind == CalendarSubLabelKind.LUNAR_MONTH_FIRST ->
            MaterialTheme.colorScheme.onSurface.copy(alpha = if (inMonth) 0.80f else 0.38f)
        else ->
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (inMonth) 0.82f else 0.36f)
    }

    val fontWeight = when (subLabel.kind) {
        CalendarSubLabelKind.SOLAR_TERM,
        CalendarSubLabelKind.STATUTORY_FESTIVAL -> FontWeight.SemiBold
        CalendarSubLabelKind.TRADITIONAL_FESTIVAL,
        CalendarSubLabelKind.LUNAR_MONTH_FIRST -> FontWeight.Medium
        else -> FontWeight.Normal
    }

    val isSolarTermPill = subLabel.kind == CalendarSubLabelKind.SOLAR_TERM && inMonth && !isSelected

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = if (isSolarTermPill) {
                Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.13f))
                    .padding(horizontal = 3.dp, vertical = 0.5.dp)
            } else {
                Modifier
            },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = subLabel.text.take(3),
                fontSize = 9.5.sp,
                lineHeight = 11.5.sp,
                fontWeight = fontWeight,
                color = textColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                textAlign = TextAlign.Center
            )
        }
        if (subLabel.kind == CalendarSubLabelKind.LUNAR_MONTH_FIRST && inMonth) {
            Box(
                modifier = Modifier
                    .padding(top = 0.5.dp)
                    .width(12.dp)
                    .height(1.dp)
                    .clip(CircleShape)
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.72f)
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.48f)
                    )
            )
        }
    }
}

@Composable
internal fun CalendarHighlightBadge(
    label: String,
    isSolarTerm: Boolean
) {
    val bgColor = if (isSolarTerm) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer
    val fgColor = if (isSolarTerm) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimaryContainer
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bgColor
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fgColor,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

private const val MONTH_PAGER_BASE_YEAR = 1900
private const val MONTH_PAGER_PAGE_COUNT = 201 * 12 // 1900-01 .. 2100-12

private fun yearMonthToPage(year: Int, month: Int): Int =
    ((year - MONTH_PAGER_BASE_YEAR) * 12 + (month - 1)).coerceIn(0, MONTH_PAGER_PAGE_COUNT - 1)

private fun pageToYearMonth(page: Int): Pair<Int, Int> {
    val clamped = page.coerceIn(0, MONTH_PAGER_PAGE_COUNT - 1)
    return (MONTH_PAGER_BASE_YEAR + clamped / 12) to (clamped % 12 + 1)
}

@Composable
internal fun CalendarHolidayCornerBadge(
    label: String,
    isRest: Boolean,
    isSelected: Boolean,
    modifier: Modifier = Modifier
) {
    val bgColor = when {
        isSelected -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.22f)
        isRest -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
        else -> MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
    }
    val fgColor = when {
        isSelected -> MaterialTheme.colorScheme.onPrimary
        isRest -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.error
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bgColor)
            .padding(horizontal = 3.dp, vertical = 0.5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 8.sp,
            lineHeight = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = fgColor
        )
    }
}

@Composable
internal fun MonthViewContent(
    today: DateYmd,
    selectedDate: DateYmd,
    weekStartDay: Int,
    showLunar: Boolean,
    showHolidays: Boolean,
    snapshot: CalendarEventsSnapshot,
    onSelectDate: (DateYmd) -> Unit,
    onClickEvent: (EventOccurrence) -> Unit,
    onDeleteEvent: (EventOccurrence) -> Unit,
    onClickTask: (Long) -> Unit,
    onToggleTaskComplete: (Long) -> Unit = {},
    onClickCourse: (Long) -> Unit = {},
    onOpenDayTimeline: (DateYmd) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val eventsByDate = snapshot.eventsByDate
    val tasksByDate = snapshot.tasksByDate
    val coursesByDate = snapshot.coursesByDate
    val weekdayOrder = remember(weekStartDay) { DateTimeUtil.weekDayOrder(weekStartDay) }
    val targetPage = remember(selectedDate.year, selectedDate.month) {
        yearMonthToPage(selectedDate.year, selectedDate.month)
    }
    val pagerState = rememberPagerState(
        initialPage = targetPage,
        pageCount = { MONTH_PAGER_PAGE_COUNT }
    )

    var isMonthCollapsed by rememberSaveable { mutableStateOf(false) }
    val agendaListState = rememberLazyListState()
    val density = LocalDensity.current
    val dragThresholdPx = remember(density) { with(density) { 40.dp.toPx() } }

    val latestSelectedDate by rememberUpdatedState(selectedDate)
    val latestToday by rememberUpdatedState(today)
    val latestOnSelectDate by rememberUpdatedState(onSelectDate)
    val latestIsCollapsed by rememberUpdatedState(isMonthCollapsed)
    val latestSnapshot by rememberUpdatedState(snapshot)

    val gridPalette = rememberCalendarGridPalette()
    val canvasPaints = rememberCalendarCanvasPaints()

    // Warm adjacent ±2 months off the UI thread so month swipes do zero calculation
    LaunchedEffect(selectedDate.year, selectedDate.month, weekStartDay, showLunar, showHolidays) {
        withContext(Dispatchers.Default) {
            CalendarMonthGridCache.warmAround(
                year = selectedDate.year,
                month = selectedDate.month,
                weekStartDay = weekStartDay,
                showLunar = showLunar,
                showHolidays = showHolidays
            )
        }
    }

    LaunchedEffect(targetPage, isMonthCollapsed) {
        if (!isMonthCollapsed && pagerState.currentPage != targetPage) {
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
                if (latestIsCollapsed) return@collect
                val cur = latestSelectedDate
                val curPage = yearMonthToPage(cur.year, cur.month)
                if (settled != curPage) {
                    val (y, m) = pageToYearMonth(settled)
                    val nowToday = latestToday
                    val nextDate = if (y == nowToday.year && m == nowToday.month) {
                        nowToday
                    } else {
                        val clampedDay = cur.day.coerceAtMost(DateTimeUtil.daysInMonth(y, m))
                        DateYmd(y, m, clampedDay)
                    }
                    latestOnSelectDate(nextDate)
                }
            }
    }

    val nestedScrollConnection = remember(dragThresholdPx, agendaListState) {
        object : NestedScrollConnection {
            private var upAccum = 0f
            private var downAccum = 0f

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val collapsed = latestIsCollapsed
                val atListTop = agendaListState.firstVisibleItemIndex == 0 &&
                    agendaListState.firstVisibleItemScrollOffset == 0

                if (!collapsed && available.y < 0f) {
                    downAccum = 0f
                    upAccum += -available.y
                    if (upAccum >= dragThresholdPx) {
                        isMonthCollapsed = true
                        upAccum = 0f
                    }
                    return Offset(0f, available.y)
                }

                if (collapsed && atListTop && available.y > 0f) {
                    upAccum = 0f
                    downAccum += available.y
                    if (downAccum >= dragThresholdPx) {
                        isMonthCollapsed = false
                        downAccum = 0f
                    }
                    return Offset(0f, available.y)
                }

                if (available.y > 0f) upAccum = 0f
                if (available.y < 0f) downAccum = 0f
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val collapsed = latestIsCollapsed
                val atListTop = agendaListState.firstVisibleItemIndex == 0 &&
                    agendaListState.firstVisibleItemScrollOffset == 0
                upAccum = 0f
                downAccum = 0f

                if (!collapsed && available.y < -450f) {
                    isMonthCollapsed = true
                    return Velocity(0f, available.y)
                }
                if (collapsed && atListTop && available.y > 450f) {
                    isMonthCollapsed = false
                    return Velocity(0f, available.y)
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                upAccum = 0f
                downAccum = 0f
                return Velocity.Zero
            }
        }
    }

    Column(modifier = modifier.nestedScroll(nestedScrollConnection)) {
        EditorialSurfaceCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .pointerInput(dragThresholdPx) {
                    var dragTotal = 0f
                    detectVerticalDragGestures(
                        onDragStart = { dragTotal = 0f },
                        onDragEnd = {
                            if (dragTotal <= -dragThresholdPx) isMonthCollapsed = true
                            else if (dragTotal >= dragThresholdPx) isMonthCollapsed = false
                            dragTotal = 0f
                        },
                        onDragCancel = { dragTotal = 0f },
                        onVerticalDrag = { _, dragAmount -> dragTotal += dragAmount }
                    )
                },
            cornerRadius = 22.dp
        ) {
            Column(modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 10.dp, bottom = 4.dp)) {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    weekdayOrder.forEach { dow ->
                        val isWeekend = dow == 6 || dow == 7
                        Text(
                            DateTimeUtil.weekdayShortCn(dow),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isWeekend) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))

                AnimatedContent(
                    targetState = isMonthCollapsed,
                    transitionSpec = {
                        (fadeIn(tween(170, easing = FastOutSlowInEasing)) togetherWith fadeOut(tween(110)))
                            .using(
                                SizeTransform(clip = true) { _, _ ->
                                    tween(durationMillis = 220, easing = FastOutSlowInEasing)
                                }
                            )
                    },
                    label = "month_calendar_collapse_switch"
                ) { collapsed ->
                    if (collapsed) {
                        val weekStart = remember(selectedDate, weekStartDay) {
                            DateTimeUtil.startOfWeek(selectedDate, weekStartDay)
                        }
                        val strip = remember(weekStart, showLunar, showHolidays) {
                            CalendarMonthGridCache.buildWeekStrip(weekStart, showLunar, showHolidays)
                        }

                        CalendarCellsCanvasGrid(
                            dates = strip.dates,
                            decorations = strip.decorations,
                            subLabels = strip.subLabels,
                            rows = 1,
                            activeMonth = selectedDate.month,
                            today = today,
                            showHolidays = showHolidays,
                            palette = gridPalette,
                            paints = canvasPaints,
                            selectedDateProvider = { latestSelectedDate },
                            snapshotProvider = { latestSnapshot },
                            onSelectDate = onSelectDate,
                            onDoubleTapDate = onOpenDayTimeline,
                            accessibilityLabel = "本周日历快捷栏",
                            modifier = Modifier
                                .testTag("calendar_month_collapsed_week_strip")
                                .pointerInput(Unit) {
                                    var hDrag = 0f
                                    detectHorizontalDragGestures(
                                        onDragStart = { hDrag = 0f },
                                        onDragEnd = {
                                            if (hDrag <= -72f) latestOnSelectDate(latestSelectedDate.plusDays(7))
                                            else if (hDrag >= 72f) latestOnSelectDate(latestSelectedDate.plusDays(-7))
                                            hDrag = 0f
                                        },
                                        onDragCancel = { hDrag = 0f },
                                        onHorizontalDrag = { _, amount -> hDrag += amount }
                                    )
                                }
                        )
                    } else {
                        HorizontalPager(
                            state = pagerState,
                            beyondViewportPageCount = 1,
                            key = { it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("calendar_month_pager")
                        ) { page ->
                            val (pageYear, pageMonth) = remember(page) { pageToYearMonth(page) }
                            val pageData = remember(pageYear, pageMonth, weekStartDay, showLunar, showHolidays) {
                                CalendarMonthGridCache.getMonth(
                                    year = pageYear,
                                    month = pageMonth,
                                    weekStartDay = weekStartDay,
                                    showLunar = showLunar,
                                    showHolidays = showHolidays
                                )
                            }

                            CalendarCellsCanvasGrid(
                                dates = pageData.dates,
                                decorations = pageData.decorations,
                                subLabels = pageData.subLabels,
                                rows = 6,
                                activeMonth = pageMonth,
                                today = today,
                                showHolidays = showHolidays,
                                palette = gridPalette,
                                paints = canvasPaints,
                                selectedDateProvider = { latestSelectedDate },
                                snapshotProvider = { latestSnapshot },
                                onSelectDate = onSelectDate,
                                onDoubleTapDate = onOpenDayTimeline,
                                accessibilityLabel = "${pageYear}年${pageMonth}月日历网格",
                                modifier = Modifier.testTag("calendar_month_grid_${pageYear}_${pageMonth}")
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { isMonthCollapsed = !isMonthCollapsed }
                        .padding(vertical = 5.dp)
                        .testTag("calendar_month_collapse_toggle"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(28.dp)
                            .height(3.5.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.outlineVariant)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isMonthCollapsed) "展开月历" else "收起为周栏",
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    )
                    Icon(
                        imageVector = if (isMonthCollapsed) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                        contentDescription = if (isMonthCollapsed) "展开月历" else "收起月历",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        val dayEvents = eventsByDate[selectedDate].orEmpty()
        val dayTasks = tasksByDate[selectedDate].orEmpty()
        val dayCourses = coursesByDate[selectedDate].orEmpty()
        val deco = remember(selectedDate) { LunarCalendar.decorate(selectedDate) }
        val selectedTags = remember(deco, showHolidays) { deco.highlightTags(showHolidays) }

        LazyColumn(
            state = agendaListState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        val dateTitle = buildString {
                            append("${selectedDate.month}月${selectedDate.day}日")
                            if (showLunar && deco.lunar != null) {
                                append(" · ${deco.lunar.fullLabel()}")
                            }
                        }
                        Text(
                            dateTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        selectedTags.forEach { tag ->
                            CalendarHighlightBadge(
                                label = tag,
                                isSolarTerm = tag == deco.solarTerm && tag != deco.statutoryFestival
                            )
                        }
                    }
                    val countSummary = buildString {
                        append("${dayEvents.size} 日程 · ${dayTasks.size} 任务")
                        if (dayCourses.isNotEmpty()) append(" · ${dayCourses.size} 课程")
                    }
                    Text(
                        countSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (showLunar) {
                item(key = "selected_day_almanac") {
                    LunarAlmanacCard(
                        date = selectedDate,
                        deco = deco,
                        showHolidays = showHolidays,
                        defaultExpanded = false
                    )
                }
            }
            if (dayEvents.isEmpty() && dayTasks.isEmpty() && dayCourses.isEmpty()) {
                item {
                    EditorialSurfaceCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Text(
                            "当天暂无日程或待办任务",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
            items(dayCourses, key = { "cs_${selectedDate.toIsoString()}_${it.course.id}_${it.course.startPeriod}" }) { occ ->
                CalendarCourseCard(occ = occ, onClick = { onClickCourse(occ.course.id) })
            }
            items(dayEvents, key = { "ev_${it.event.id}_${it.startMillis}" }) { occ ->
                CalendarEventCard(occ, onClick = { onClickEvent(occ) }, onDelete = { onDeleteEvent(occ) })
            }
            items(dayTasks, key = { "tk_${selectedDate.toIsoString()}_${it.id}" }) { t ->
                CalendarTaskCard(
                    task = t,
                    displayDate = selectedDate,
                    today = today,
                    onClick = { onClickTask(t.id) },
                    onToggleComplete = { onToggleTaskComplete(t.id) }
                )
            }
        }
    }
}


private val WEEK_PAGER_BASE_DATE = DateYmd(2020, 1, 6) // Monday
private const val WEEK_PAGER_CENTER = 6300
private const val WEEK_PAGER_COUNT = 12601

private fun weekStartToPage(weekStart: DateYmd, weekStartDay: Int): Int {
    val anchor = DateTimeUtil.startOfWeek(WEEK_PAGER_BASE_DATE, weekStartDay)
    val diffDays = DateTimeUtil.daysBetween(anchor, weekStart)
    val weekDiff = kotlin.math.floor(diffDays / 7.0).toInt()
    return (WEEK_PAGER_CENTER + weekDiff).coerceIn(0, WEEK_PAGER_COUNT - 1)
}

private fun pageToWeekStart(page: Int, weekStartDay: Int): DateYmd {
    val anchor = DateTimeUtil.startOfWeek(WEEK_PAGER_BASE_DATE, weekStartDay)
    return anchor.plusDays((page - WEEK_PAGER_CENTER) * 7)
}

@Composable
internal fun WeekViewContent(
    today: DateYmd,
    selectedDate: DateYmd,
    weekStartDay: Int,
    showLunar: Boolean,
    showHolidays: Boolean,
    eventsByDate: Map<DateYmd, List<EventOccurrence>>,
    tasksByDate: Map<DateYmd, List<TaskEntity>>,
    coursesByDate: Map<DateYmd, List<CalendarCourseOccurrence>> = emptyMap(),
    onSelectDate: (DateYmd) -> Unit,
    onStepWeek: (Int) -> Unit,
    onClickEvent: (EventOccurrence) -> Unit,
    onDeleteEvent: (EventOccurrence) -> Unit = {},
    onClickTask: (Long) -> Unit,
    onToggleTaskComplete: (Long) -> Unit = {},
    onClickCourse: (Long) -> Unit = {},
    onOpenDayTimeline: (DateYmd) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val selectedWeekStart = remember(selectedDate, weekStartDay) {
        DateTimeUtil.startOfWeek(selectedDate, weekStartDay)
    }
    val targetPage = remember(selectedWeekStart, weekStartDay) {
        weekStartToPage(selectedWeekStart, weekStartDay)
    }
    val pagerState = rememberPagerState(
        initialPage = targetPage,
        pageCount = { WEEK_PAGER_COUNT }
    )
    val latestSelectedDate by rememberUpdatedState(selectedDate)
    val latestOnSelectDate by rememberUpdatedState(onSelectDate)
    val latestWeekStartDay by rememberUpdatedState(weekStartDay)

    LaunchedEffect(targetPage) {
        if (pagerState.currentPage != targetPage && !pagerState.isScrollInProgress) {
            pagerState.animateScrollToPage(
                page = targetPage,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            )
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settled ->
                val settledStart = pageToWeekStart(settled, latestWeekStartDay)
                val curStart = DateTimeUtil.startOfWeek(latestSelectedDate, latestWeekStartDay)
                if (settledStart != curStart) {
                    val offsetInWeek = DateTimeUtil.daysBetween(curStart, latestSelectedDate).coerceIn(0, 6)
                    latestOnSelectDate(settledStart.plusDays(offsetInWeek))
                }
            }
    }

    HorizontalPager(
        state = pagerState,
        beyondViewportPageCount = 1,
        modifier = modifier
    ) { page ->
        val pageWeekStart = remember(page, weekStartDay) { pageToWeekStart(page, weekStartDay) }
        val weekDates = remember(pageWeekStart) { (0 until 7).map { pageWeekStart.plusDays(it) } }
        val weekDecorations = remember(weekDates) { weekDates.map { LunarCalendar.decorate(it) } }
        val activeDayInPage = remember(selectedDate, weekDates) {
            if (selectedDate in weekDates) selectedDate else weekDates.first()
        }
        val selectedDeco = remember(activeDayInPage) { LunarCalendar.decorate(activeDayInPage) }
        val weekListState = rememberLazyListState()
        val dayHeaderIndexMap = remember(weekDates, showLunar, eventsByDate, tasksByDate, coursesByDate) {
            val map = linkedMapOf<DateYmd, Int>()
            var itemIdx = if (showLunar) 1 else 0
            weekDates.forEach { d ->
                val evs = eventsByDate[d].orEmpty()
                val tks = tasksByDate[d].orEmpty()
                val css = coursesByDate[d].orEmpty()
                if (evs.isNotEmpty() || tks.isNotEmpty() || css.isNotEmpty()) {
                    map[d] = itemIdx
                    itemIdx += 1 + css.size + evs.size + tks.size
                }
            }
            map
        }
        val weekHasAnyItems = dayHeaderIndexMap.isNotEmpty()

        LaunchedEffect(selectedDate, pageWeekStart) {
            if (selectedDate in weekDates) {
                val targetIndex = dayHeaderIndexMap[selectedDate]
                if (targetIndex != null) {
                    weekListState.animateScrollToItem(targetIndex)
                }
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            EditorialSurfaceCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                cornerRadius = 20.dp
            ) {
                var lastWeekTapDate by remember { mutableStateOf<DateYmd?>(null) }
                var lastWeekTapMs by remember { mutableLongStateOf(0L) }
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp)) {
                    weekDates.forEachIndexed { idx, d ->
                        val deco = weekDecorations[idx]
                        val sel = d == selectedDate
                        val isToday = d == today
                        val subLabel = deco.resolvedSubLabel(showLunar, showHolidays)
                        val count = (eventsByDate[d]?.size ?: 0) + (tasksByDate[d]?.size ?: 0) + (coursesByDate[d]?.size ?: 0)
                        val cellBg = when {
                            sel -> MaterialTheme.colorScheme.primary
                            isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            showHolidays && deco.isStatutoryHoliday ->
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.24f)
                            else -> Color.Transparent
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 1.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(cellBg)
                                .testTag("calendar_week_day_${d.toIsoString()}")
                                .clickable {
                                    val nowMs = System.currentTimeMillis()
                                    if (lastWeekTapDate == d && nowMs - lastWeekTapMs <= 340L) {
                                        lastWeekTapDate = null
                                        lastWeekTapMs = 0L
                                        onOpenDayTimeline(d)
                                    } else {
                                        lastWeekTapDate = d
                                        lastWeekTapMs = nowMs
                                        onSelectDate(d)
                                    }
                                }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (showHolidays && deco.isStatutoryHoliday) {
                                CalendarHolidayCornerBadge(
                                    label = "休",
                                    isRest = true,
                                    isSelected = sel,
                                    modifier = Modifier.align(Alignment.TopEnd).padding(end = 2.dp)
                                )
                            } else if (showHolidays && deco.isMakeupWorkday) {
                                CalendarHolidayCornerBadge(
                                    label = "班",
                                    isRest = false,
                                    isSelected = sel,
                                    modifier = Modifier.align(Alignment.TopEnd).padding(end = 2.dp)
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    DateTimeUtil.weekdayShortCn(d.dayOfWeekIso()),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (sel) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "${d.day}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = when {
                                        sel -> MaterialTheme.colorScheme.onPrimary
                                        showHolidays && deco.isStatutoryHoliday -> MaterialTheme.colorScheme.secondary
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                Spacer(Modifier.height(1.dp))
                                CalendarCellSubLabel(
                                    subLabel = subLabel,
                                    isSelected = sel,
                                    inMonth = true
                                )
                                Spacer(Modifier.height(3.dp))
                                if (count > 0) {
                                    Box(
                                        modifier = Modifier
                                            .size(4.5.dp)
                                            .clip(CircleShape)
                                            .background(if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary)
                                    )
                                } else {
                                    Spacer(Modifier.height(4.5.dp))
                                }
                            }
                        }
                    }
                }
            }
            LazyColumn(
                state = weekListState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp, 10.dp, 16.dp, 92.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (showLunar) {
                    item(key = "week_selected_almanac_${pageWeekStart.toIsoString()}") {
                        LunarAlmanacCard(
                            date = activeDayInPage,
                            deco = selectedDeco,
                            showHolidays = showHolidays
                        )
                    }
                }
                if (!weekHasAnyItems) {
                    item(key = "week_empty_state_${pageWeekStart.toIsoString()}") {
                        EmptyStateView(
                            icon = Icons.Default.EventAvailable,
                            title = "本周暂无日程与任务",
                            subtitle = "",
                            actionLabel = "打开日视图排程",
                            onAction = { onOpenDayTimeline(activeDayInPage) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp)
                        )
                    }
                }
                weekDates.forEachIndexed { idx, d ->
                    val deco = weekDecorations[idx]
                    val evs = eventsByDate[d].orEmpty()
                    val tks = tasksByDate[d].orEmpty()
                    val css = coursesByDate[d].orEmpty()
                    if (evs.isNotEmpty() || tks.isNotEmpty() || css.isNotEmpty()) {
                        item(key = "hdr_${d.toIsoString()}") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    val headerText = buildString {
                                        append("${d.month}月${d.day}日 ${DateTimeUtil.weekdayFullCn(d.dayOfWeekIso())}")
                                        if (showLunar && deco.lunar != null) {
                                            append(" · ${deco.lunar.monthNameCn()}${deco.lunar.dayNameCn()}")
                                        }
                                    }
                                    Text(
                                        headerText,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    deco.highlightTags(showHolidays).forEach { tag ->
                                        CalendarHighlightBadge(
                                            label = tag,
                                            isSolarTerm = tag == deco.solarTerm && tag != deco.statutoryFestival
                                        )
                                    }
                                }
                            }
                        }
                        items(css, key = { "w_cs_${d.toIsoString()}_${it.course.id}_${it.course.startPeriod}" }) { occ ->
                            CalendarCourseCard(occ = occ, onClick = { onClickCourse(occ.course.id) })
                        }
                        items(evs, key = { "w_ev_${it.event.id}_${it.startMillis}" }) { occ ->
                            CalendarEventCard(
                                occ = occ,
                                onClick = { onClickEvent(occ) },
                                onDelete = { onDeleteEvent(occ) }
                            )
                        }
                        items(tks, key = { "w_tk_${d.toIsoString()}_${it.id}" }) { t ->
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
    }
}

