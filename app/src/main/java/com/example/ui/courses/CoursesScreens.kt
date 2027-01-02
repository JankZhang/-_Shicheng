package com.example.ui.courses

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.*
import com.example.data.local.CourseEntity
import com.example.ui.ShichengViewModel
import com.example.ui.components.ColorDotPickerRow
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.EditorialSurfaceCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ModuleTrashItemCard
import com.example.ui.components.ModuleTrashSummaryBanner
import com.example.ui.components.ShichengMotion
import com.example.ui.components.StepperPill
import com.example.ui.components.TintedIconBadge
import com.example.ui.components.UnsavedChangesGuard
import com.example.ui.components.WheelDateTimePickerDialog
import com.example.ui.components.WheelTimePickerDialog
import com.example.ui.theme.LocalShichengAtmosphere
import com.example.ui.theme.MonoNumeralStyle
import com.example.ui.theme.PresetCourseColors
import com.example.ui.theme.TonalPillChip
import com.example.ui.theme.shichengTonalFilterChipColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class CourseDragRange(
    val weekNum: Int,
    val dow: Int,
    val anchorPeriod: Int,
    val currentPeriod: Int,
    val pointerY: Float
) {
    val startPeriod: Int get() = minOf(anchorPeriod, currentPeriod).coerceIn(1, 12)
    val endPeriod: Int get() = maxOf(anchorPeriod, currentPeriod).coerceIn(startPeriod, 12)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun CoursesScreen(
    vm: ShichengViewModel,
    onBack: () -> Unit,
    onOpenCourseEditor: (courseId: Long?, initialDow: Int?, initialStartPeriod: Int?, initialEndPeriod: Int?, templateCourseId: Long?) -> Unit
) {
    val scope = rememberCoroutineScope()
    val prefs by vm.appPrefs.collectAsStateWithLifecycle()
    val allCourses by vm.courses.collectAsStateWithLifecycle()
    val customPeriods by vm.periodTimes.collectAsStateWithLifecycle()
    val courses = remember(allCourses) { allCourses.filter { !it.isTrashed } }
    val courseGroups = remember(courses) { CourseScheduleEngine.groupCoursesByName(courses) }
    val groupCountByKey = remember(courseGroups) { courseGroups.associate { it.groupKey to it.sessionCount } }

    val periodMap = remember(customPeriods) { CourseScheduleEngine.resolvePeriodMap(customPeriods) }
    val today by vm.currentDate.collectAsStateWithLifecycle()
    val semesterInfo = remember(prefs.semesterStartDateIso, today) {
        CourseScheduleEngine.computeSemesterInfo(prefs.semesterStartDateIso, today)
    }
    val currentWeekClamped = semesterInfo.currentWeek.coerceIn(1, 30)

    var viewedWeek by rememberSaveable { mutableIntStateOf(currentWeekClamped) }
    var viewTab by rememberSaveable { mutableIntStateOf(0) } // 0=Week Grid, 1=All Courses
    val hideWeekend = prefs.coursesHideWeekend
    BackHandler(enabled = viewTab != 0) {
        viewTab = 0
    }
    var showPeriodDialog by remember { mutableStateOf(false) }
    var showSemesterDatePicker by remember { mutableStateOf(false) }
    var courseActionSheetTarget by remember { mutableStateOf<CourseEntity?>(null) }
    var manageGroupTargetKey by remember { mutableStateOf<String?>(null) }
    val haptic = LocalHapticFeedback.current
    val weekPagerState = rememberPagerState(initialPage = (viewedWeek - 1).coerceIn(0, 29), pageCount = { 30 })

    LaunchedEffect(weekPagerState.settledPage) {
        val pageWeek = weekPagerState.settledPage + 1
        if (viewedWeek != pageWeek) viewedWeek = pageWeek
    }
    LaunchedEffect(viewedWeek) {
        val targetPage = (viewedWeek - 1).coerceIn(0, 29)
        if (weekPagerState.currentPage != targetPage) {
            weekPagerState.animateScrollToPage(targetPage)
        }
    }

    var nowMinuteOfDay by remember {
        mutableIntStateOf(
            DateTimeUtil.timeFromMillis(System.currentTimeMillis()).let { it.hour * 60 + it.minute }
        )
    }
    LaunchedEffect(Unit) {
        while (true) {
            val nowMs = System.currentTimeMillis()
            val hm = DateTimeUtil.timeFromMillis(nowMs)
            val minuteOfDay = hm.hour * 60 + hm.minute
            if (nowMinuteOfDay != minuteOfDay) {
                nowMinuteOfDay = minuteOfDay
            }
            val delayMs = (60_000L - (nowMs % 60_000L)).coerceAtLeast(1_000L)
            delay(delayMs)
        }
    }
    val periodMinuteRanges = remember(periodMap) {
        IntArray(24) { idx ->
            val p = (idx / 2) + 1
            val slot = periodMap[p]
            val raw = if (idx % 2 == 0) slot?.startHm else slot?.endHm
            raw?.let { parseHmMinutes(it) } ?: -1
        }
    }
    val currentOngoingPeriod = remember(periodMinuteRanges, nowMinuteOfDay) {
        var found: Int? = null
        for (p in 1..12) {
            val sMin = periodMinuteRanges[(p - 1) * 2]
            val eMin = periodMinuteRanges[(p - 1) * 2 + 1]
            if (sMin >= 0 && eMin >= 0 && nowMinuteOfDay in sMin..eMin) {
                found = p
                break
            }
        }
        found
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text("课程表 · 第${viewedWeek}周", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (viewTab == 0) {
                        TextButton(
                            onClick = {
                                val next = !hideWeekend
                                scope.launch { vm.prefs.setCoursesHideWeekend(next) }
                            },
                            modifier = Modifier.testTag("courses_toggle_weekend_btn")
                        ) {
                            Text(if (hideWeekend) "含周末" else "隐周末")
                        }
                    }
                    TextButton(onClick = { showPeriodDialog = true }) { Text("作息时间") }
                }
            )
        },
        floatingActionButton = {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AnimatedVisibility(
                    visible = viewedWeek != currentWeekClamped,
                    enter = scaleIn(
                        initialScale = 0.78f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                    ) + fadeIn(tween(180)),
                    exit = scaleOut(targetScale = 0.78f, animationSpec = tween(140)) + fadeOut(tween(120))
                ) {
                    FloatingActionButton(
                        onClick = { viewedWeek = currentWeekClamped },
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.testTag("courses_fab_back_current_week")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Today,
                                contentDescription = "回到本周",
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "本周",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                FloatingActionButton(
                    onClick = { onOpenCourseEditor(null, null, null, null, null) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("courses_fab_add")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "添加课程")
                }
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            // Semester start bar + week switcher
            Surface(
                color = LocalShichengAtmosphere.current.cardSurface,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                shape = MaterialTheme.shapes.medium
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val semText = when {
                            !semesterInfo.isConfigured -> "开学周：未设置"
                            semesterInfo.isBeforeSemester -> "距开学 ${semesterInfo.daysUntilSemester} 天"
                            else -> "开学：${semesterInfo.semesterMonday?.toIsoString()}"
                        }
                        Surface(
                            onClick = { showSemesterDatePicker = true },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.testTag("courses_semester_date_picker_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    Icons.Default.CalendarMonth,
                                    contentDescription = "选择开学日期",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    semText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Text(
                            text = if (semesterInfo.isConfigured) "当前第 $currentWeekClamped 周" else "未设置开学周",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                enabled = viewedWeek > 1,
                                onClick = { viewedWeek-- },
                                modifier = Modifier.testTag("courses_prev_week_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "上一周")
                            }
                            Text(
                                "第 $viewedWeek 周",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            IconButton(
                                enabled = viewedWeek < 30,
                                onClick = { viewedWeek++ },
                                modifier = Modifier.testTag("courses_next_week_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "下一周")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TonalPillChip(
                                label = "周视图",
                                selected = viewTab == 0,
                                onClick = { viewTab = 0 },
                                modifier = Modifier.testTag("courses_tab_week")
                            )
                            TonalPillChip(
                                label = "全部课程",
                                selected = viewTab == 1,
                                onClick = { viewTab = 1 },
                                modifier = Modifier.testTag("courses_tab_all")
                            )
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = viewTab,
                transitionSpec = { ShichengMotion.sharedAxisX(forward = targetState >= initialState) },
                label = "courses_view_tab",
                modifier = Modifier.weight(1f)
            ) { currentTab ->
                if (currentTab == 0) {
                    val atmosphere = LocalShichengAtmosphere.current
                    val density = LocalDensity.current
                    var activeDragRange by remember { mutableStateOf<CourseDragRange?>(null) }
                    HorizontalPager(
                        state = weekPagerState,
                        userScrollEnabled = activeDragRange == null,
                        beyondViewportPageCount = 1,
                        modifier = Modifier.fillMaxSize().testTag("courses_week_pager")
                    ) { page ->
                        val weekNum = page + 1
                        val stepWeekDates = remember(semesterInfo, weekNum, today) {
                            CourseScheduleEngine.datesForWeek(semesterInfo, weekNum, today)
                        }
                        val activeWeekCourses = remember(courses, weekNum) {
                            courses.filter { CourseScheduleEngine.isCourseActiveInWeek(it, weekNum) }
                        }
                        val rowHeight = 62.dp
                        val rowHeightPx = with(density) { rowHeight.toPx() }
                        val totalGridHeight = rowHeight * 12
                        val gridScrollState = rememberScrollState()
                        var gridViewportHeightPx by remember { mutableIntStateOf(0) }

                        LaunchedEffect(activeDragRange?.weekNum == weekNum, weekNum) {
                            if (activeDragRange?.weekNum != weekNum) return@LaunchedEffect
                            val edgeZonePx = with(density) { 52.dp.toPx() }
                            val maxStepPx = with(density) { 10.dp.toPx() }
                            while (true) {
                                delay(16L)
                                val cur = activeDragRange?.takeIf { it.weekNum == weekNum } ?: break
                                val vpH = gridViewportHeightPx
                                if (vpH <= 0) continue
                                val visibleTop = gridScrollState.value.toFloat()
                                val visibleBottom = visibleTop + vpH
                                val delta = when {
                                    cur.pointerY > visibleBottom - edgeZonePx && gridScrollState.value < gridScrollState.maxValue -> {
                                        val ratio = ((cur.pointerY - (visibleBottom - edgeZonePx)) / edgeZonePx).coerceIn(0.2f, 1.5f)
                                        maxStepPx * ratio
                                    }
                                    cur.pointerY < visibleTop + edgeZonePx && gridScrollState.value > 0 -> {
                                        val ratio = (((visibleTop + edgeZonePx) - cur.pointerY) / edgeZonePx).coerceIn(0.2f, 1.5f)
                                        -maxStepPx * ratio
                                    }
                                    else -> 0f
                                }
                                if (delta != 0f) {
                                    val consumed = gridScrollState.scrollBy(delta)
                                    if (consumed != 0f) {
                                        val nextY = (cur.pointerY + consumed).coerceIn(0f, rowHeightPx * 12f - 1f)
                                        val nextP = ((nextY / rowHeightPx).toInt() + 1).coerceIn(1, 12)
                                        if (nextP != cur.currentPeriod) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        activeDragRange = cur.copy(currentPeriod = nextP, pointerY = nextY)
                                    }
                                }
                            }
                        }

                        val visibleDays = remember(hideWeekend) { if (hideWeekend) (1..5).toList() else (1..7).toList() }
                        val visibleWeekDates = remember(stepWeekDates, hideWeekend) {
                            if (hideWeekend) stepWeekDates.take(5) else stepWeekDates
                        }

                        Column(modifier = Modifier.fillMaxSize()) {
                            // Header row: Period + Mon..Fri/Sun with exact dates for viewedWeek
                            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp)) {
                                Text("节次", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(42.dp), textAlign = TextAlign.Center)
                                visibleWeekDates.forEach { d ->
                                    val isToday = d == today
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isToday) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                            .padding(vertical = 2.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            DateTimeUtil.weekdayShortCn(d.dayOfWeekIso()),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isToday) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            "${d.month}/${d.day}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isToday) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .onSizeChanged { gridViewportHeightPx = it.height }
                                        .verticalScroll(gridScrollState, enabled = activeDragRange == null)
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                        .padding(bottom = 84.dp)
                                ) {
                                // Left period axis (period number + start & end time)
                                Column(modifier = Modifier.width(42.dp)) {
                                    for (p in 1..12) {
                                        val slot = periodMap[p]
                                        val isCurrentP = weekNum == currentWeekClamped && currentOngoingPeriod == p
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(rowHeight)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (isCurrentP) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent)
                                                .padding(vertical = 2.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                "$p",
                                                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, lineHeight = 13.sp),
                                                fontWeight = FontWeight.Bold,
                                                color = if (isCurrentP) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1
                                            )
                                            Text(
                                                slot?.startHm.orEmpty(),
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 10.sp),
                                                color = if (isCurrentP) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                            Text(
                                                slot?.endHm.orEmpty(),
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 10.sp),
                                                color = if (isCurrentP) MaterialTheme.colorScheme.primary.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }

                                // Visible weekday columns with tap-to-add, long-press vertical drag range selection, and merged course blocks
                                for (dow in visibleDays) {
                                    val colDate = stepWeekDates.getOrNull(dow - 1)
                                    val isTodayColumn = colDate == today
                                    val dayCourses = remember(activeWeekCourses, dow) {
                                        activeWeekCourses.filter { it.dayOfWeek == dow }.sortedBy { it.startPeriod }
                                    }
                                    val nextCourseIdToday = remember(isTodayColumn, dayCourses, periodMap, nowMinuteOfDay) {
                                        if (!isTodayColumn) null
                                        else dayCourses.firstOrNull { c ->
                                            val sMin = periodMap[c.startPeriod]?.startHm?.let { parseHmMinutes(it) } ?: return@firstOrNull false
                                            sMin > nowMinuteOfDay
                                        }?.id
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(totalGridHeight)
                                    ) {
                                        // Background empty slots layer with long-press drag multi-period selection
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .pointerInput(dow, weekNum, rowHeightPx) {
                                                    detectDragGesturesAfterLongPress(
                                                        onDragStart = { offset ->
                                                            val p = ((offset.y / rowHeightPx).toInt() + 1).coerceIn(1, 12)
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            activeDragRange = CourseDragRange(
                                                                weekNum = weekNum,
                                                                dow = dow,
                                                                anchorPeriod = p,
                                                                currentPeriod = p,
                                                                pointerY = offset.y.coerceIn(0f, rowHeightPx * 12f - 1f)
                                                            )
                                                        },
                                                        onDrag = { change, dragAmount ->
                                                            change.consume()
                                                            val cur = activeDragRange?.takeIf { it.weekNum == weekNum } ?: return@detectDragGesturesAfterLongPress
                                                            val nextY = (cur.pointerY + dragAmount.y).coerceIn(0f, rowHeightPx * 12f - 1f)
                                                            val nextP = ((nextY / rowHeightPx).toInt() + 1).coerceIn(1, 12)
                                                            if (nextP != cur.currentPeriod) {
                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            }
                                                            activeDragRange = cur.copy(currentPeriod = nextP, pointerY = nextY)
                                                        },
                                                        onDragEnd = {
                                                            val finalRange = activeDragRange?.takeIf { it.weekNum == weekNum }
                                                            if (activeDragRange?.weekNum == weekNum) {
                                                                activeDragRange = null
                                                            }
                                                            if (finalRange != null) {
                                                                onOpenCourseEditor(null, finalRange.dow, finalRange.startPeriod, finalRange.endPeriod, null)
                                                            }
                                                        },
                                                        onDragCancel = {
                                                            if (activeDragRange?.weekNum == weekNum) {
                                                                activeDragRange = null
                                                            }
                                                        }
                                                    )
                                                }
                                        ) {
                                            for (p in 1..12) {
                                                val isNowCell = isTodayColumn && currentOngoingPeriod == p
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(rowHeight)
                                                        .offset(y = rowHeight * (p - 1))
                                                        .padding(1.5.dp)
                                                        .clip(RoundedCornerShape(7.dp))
                                                        .background(
                                                            if (isNowCell) {
                                                                MaterialTheme.colorScheme.primary.copy(alpha = if (atmosphere.isDark) 0.22f else 0.14f)
                                                            } else {
                                                                atmosphere.cardSurface.copy(alpha = if (atmosphere.isDark) 0.42f else 0.56f)
                                                            }
                                                        )
                                                        .clickable { onOpenCourseEditor(null, dow, p, null, null) }
                                                        .testTag("course_slot_${dow}_${p}")
                                                )
                                            }
                                        }

                                        // Merged continuous course blocks spanning startPeriod..endPeriod
                                        dayCourses.forEach { c ->
                                            val startP = c.startPeriod.coerceIn(1, 12)
                                            val endP = c.endPeriod.coerceIn(startP, 12)
                                            val spanCount = endP - startP + 1
                                            val blockColor = Color(c.colorArgb)
                                            val linkedCount = groupCountByKey[CourseScheduleEngine.effectiveGroupKey(c)] ?: 1
                                            val isOngoingNow = isTodayColumn && run {
                                                val sMin = periodMap[startP]?.startHm?.let { parseHmMinutes(it) }
                                                val eMin = periodMap[endP]?.endHm?.let { parseHmMinutes(it) }
                                                sMin != null && eMin != null && nowMinuteOfDay in sMin..eMin
                                            }
                                            val isNextToday = !isOngoingNow && nextCourseIdToday == c.id
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(rowHeight * spanCount)
                                                    .offset(y = rowHeight * (startP - 1))
                                                    .padding(1.5.dp)
                                                    .clip(RoundedCornerShape(9.dp))
                                                    .background(blockColor.copy(alpha = if (isOngoingNow) 0.98f else 0.90f))
                                                    .then(
                                                        if (isOngoingNow) {
                                                            Modifier.border(
                                                                BorderStroke(2.dp, Color.White.copy(alpha = 0.92f)),
                                                                RoundedCornerShape(9.dp)
                                                            )
                                                        } else Modifier
                                                    )
                                                    .combinedClickable(
                                                        onClick = { onOpenCourseEditor(c.id, null, null, null, null) },
                                                        onLongClick = {
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            courseActionSheetTarget = c
                                                        }
                                                    )
                                                    .padding(horizontal = 3.dp, vertical = 4.dp)
                                                    .testTag("course_block_${c.id}"),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (linkedCount > 1 && !isOngoingNow && !isNextToday) {
                                                    Box(
                                                        modifier = Modifier
                                                            .align(Alignment.TopEnd)
                                                            .size(6.dp)
                                                            .clip(CircleShape)
                                                            .background(Color.White.copy(alpha = 0.85f))
                                                    )
                                                }
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    if (isOngoingNow || isNextToday) {
                                                        Surface(
                                                            shape = RoundedCornerShape(4.dp),
                                                            color = if (isOngoingNow) Color.White.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.22f)
                                                        ) {
                                                            Text(
                                                                text = if (isOngoingNow) "上课中" else "下节",
                                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 10.sp),
                                                                fontWeight = FontWeight.Bold,
                                                                color = Color.White,
                                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                            )
                                                        }
                                                    }
                                                    Text(
                                                        text = c.name,
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontSize = 11.sp,
                                                            lineHeight = 13.sp
                                                        ),
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = Color.White,
                                                        maxLines = if (spanCount >= 2) 3 else 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        textAlign = TextAlign.Center
                                                    )
                                                    if (c.location.isNotBlank()) {
                                                        Text(
                                                            text = "@${c.location}",
                                                            style = MaterialTheme.typography.labelSmall.copy(
                                                                fontSize = 9.5.sp,
                                                                lineHeight = 11.sp
                                                            ),
                                                            color = Color.White.copy(alpha = 0.88f),
                                                            maxLines = if (spanCount >= 2) 2 else 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            textAlign = TextAlign.Center
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        // Live visual drag-selection overlay when long-press dragging periods
                                        val dragSel = activeDragRange?.takeIf { it.weekNum == weekNum }
                                        if (dragSel != null && dragSel.dow == dow) {
                                            val selSpan = dragSel.endPeriod - dragSel.startPeriod + 1
                                            val accent = MaterialTheme.colorScheme.primary
                                            val compactRangeLabel = if (dragSel.startPeriod == dragSel.endPeriod) {
                                                "${dragSel.startPeriod}"
                                            } else {
                                                "${dragSel.startPeriod}–${dragSel.endPeriod}"
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(rowHeight * selSpan)
                                                    .offset(y = rowHeight * (dragSel.startPeriod - 1))
                                                    .padding(1.5.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(accent.copy(alpha = 0.28f))
                                                    .testTag("course_drag_selection_preview")
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopCenter)
                                                        .fillMaxWidth()
                                                        .height(3.dp)
                                                        .background(accent)
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.BottomCenter)
                                                        .fillMaxWidth()
                                                        .height(3.dp)
                                                        .background(accent)
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopCenter)
                                                        .padding(top = 1.dp)
                                                        .size(7.dp)
                                                        .clip(CircleShape)
                                                        .background(accent)
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.BottomCenter)
                                                        .padding(bottom = 1.dp)
                                                        .size(7.dp)
                                                        .clip(CircleShape)
                                                        .background(accent)
                                                )
                                                Text(
                                                    text = compactRangeLabel,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    fontWeight = FontWeight.Bold,
                                                    color = accent,
                                                    textAlign = TextAlign.Center,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    modifier = Modifier
                                                        .align(Alignment.Center)
                                                        .padding(horizontal = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Full-width floating live range pill above the grid so narrow screens never clip
                            activeDragRange?.takeIf { it.weekNum == weekNum }?.let { sel ->
                                val dayName = DateTimeUtil.weekdayFullCn(sel.dow)
                                val periodText = if (sel.startPeriod == sel.endPeriod) {
                                    "第 ${sel.startPeriod} 节"
                                } else {
                                    "第 ${sel.startPeriod}–${sel.endPeriod} 节"
                                }
                                val startHm = periodMap[sel.startPeriod]?.startHm
                                val endHm = periodMap[sel.endPeriod]?.endHm
                                val timeSuffix = if (!startHm.isNullOrBlank() && !endHm.isNullOrBlank()) {
                                    " · $startHm–$endHm"
                                } else {
                                    ""
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    shadowElevation = 6.dp,
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = 8.dp, start = 16.dp, end = 16.dp)
                                        .testTag("course_drag_selection_pill")
                                ) {
                                    Text(
                                        text = "$dayName · $periodText$timeSuffix",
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
                } else {
                    if (courseGroups.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Default.School,
                            title = "还没有课程",
                            subtitle = "",
                            actionLabel = "添加课程",
                            onAction = { onOpenCourseEditor(null, null, null, null, null) },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 84.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(courseGroups, key = { it.groupKey }) { group ->
                                CourseGroupParentCard(
                                    group = group,
                                    onEditSession = { session ->
                                        onOpenCourseEditor(session.id, null, null, null, null)
                                    },
                                    onLongPressSession = { session ->
                                        courseActionSheetTarget = session
                                    },
                                    onAddLinkedSession = { template ->
                                        onOpenCourseEditor(null, null, null, null, template.id)
                                    },
                                    onManageGroup = { g ->
                                        manageGroupTargetKey = g.groupKey
                                    },
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = tween(220),
                                        placementSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    courseActionSheetTarget?.let { target ->
        val siblings = remember(target, courses) {
            CourseScheduleEngine.siblingCoursesOf(target, courses)
        }
        ModalBottomSheet(
            onDismissRequest = { courseActionSheetTarget = null },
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
                        icon = Icons.Default.School,
                        tint = Color(target.colorArgb),
                        size = 40.dp,
                        iconSize = 20.dp,
                        cornerRadius = 12.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(target.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "${DateTimeUtil.weekdayFullCn(target.dayOfWeek)} 第${target.startPeriod}-${target.endPeriod}节 · ${CourseScheduleEngine.formatWeeksSummary(target)}" +
                                if (target.location.isNotBlank()) " · ${target.location}" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (siblings.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "本学期关联课程 · 共 ${siblings.size + 1} 个时段",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "另有：${
                                    siblings.joinToString("、") {
                                        val timePart = "${DateTimeUtil.weekdayShortCn(it.dayOfWeek)} ${it.startPeriod}-${it.endPeriod}节"
                                        if (it.name.trim() != target.name.trim()) "${it.name.trim()}($timePart)" else timePart
                                    }
                                }",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                ListItem(
                    headlineContent = { Text("编辑当前时段", fontWeight = FontWeight.Medium) },
                    leadingContent = {
                        Icon(Icons.Default.Edit, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            courseActionSheetTarget = null
                            onOpenCourseEditor(target.id, null, null, null, null)
                        }
                        .testTag("course_sheet_edit")
                )
                ListItem(
                    headlineContent = { Text("添加关联时段", fontWeight = FontWeight.Medium) },
                    supportingContent = { Text("支持不同课程名关联，自动分配独立配色并单独设星期和周次") },
                    leadingContent = {
                        Icon(Icons.Default.AddCircleOutline, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            courseActionSheetTarget = null
                            onOpenCourseEditor(null, null, null, null, target.id)
                        }
                        .testTag("course_sheet_add_linked")
                )
                ListItem(
                    headlineContent = {
                        Text(
                            if (siblings.isNotEmpty()) "统一管理关联课程（${siblings.size + 1}个时段）" else "管理课程共享信息",
                            fontWeight = FontWeight.Medium
                        )
                    },
                    supportingContent = { Text("按需同步修改名称、教师、颜色与课前提醒") },
                    leadingContent = {
                        Icon(Icons.Default.AccountTree, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            courseActionSheetTarget = null
                            manageGroupTargetKey = CourseScheduleEngine.effectiveGroupKey(target)
                        }
                        .testTag("course_sheet_manage_group")
                )
                ListItem(
                    headlineContent = {
                        Text(
                            if (siblings.isNotEmpty()) "仅删除当前时段" else "删除课程",
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.error
                        )
                    },
                    supportingContent = { Text("移入回收站，可在任务页回收站恢复") },
                    leadingContent = {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            courseActionSheetTarget = null
                            vm.deleteCourseWithUndo(target.id)
                        }
                        .testTag("course_sheet_delete")
                )
                if (siblings.isNotEmpty()) {
                    ListItem(
                        headlineContent = {
                            Text(
                                "删除整组关联课程（全部 ${siblings.size + 1} 个时段）",
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.error
                            )
                        },
                        supportingContent = { Text("将本学期该关联组的全部时段一起移入回收站，可撤销") },
                        leadingContent = {
                            Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                courseActionSheetTarget = null
                                vm.trashCourseGroupWithUndo(CourseScheduleEngine.effectiveGroupKey(target))
                            }
                            .testTag("course_sheet_delete_group")
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    manageGroupTargetKey?.let { gKey ->
        val group = courseGroups.firstOrNull { it.groupKey == gKey }
        if (group != null) {
            CourseGroupManageSheet(
                group = group,
                onDismiss = { manageGroupTargetKey = null },
                onSaveShared = { groupKey, newName, applyNameToAll, newTeacher, newColor, newReminder ->
                    manageGroupTargetKey = null
                    scope.launch {
                        val updated = vm.repo.updateCourseGroupShared(
                            groupKey = groupKey,
                            newName = newName,
                            applyNameToAll = applyNameToAll,
                            newTeacher = newTeacher,
                            newColorArgb = newColor,
                            newReminderMinutes = newReminder
                        )
                        val label = newName?.takeIf { applyNameToAll } ?: group.displayTitle
                        vm.showMessage("已同步更新「$label」全部 $updated 个时段")
                    }
                },
                onAddLinkedSession = { template ->
                    onOpenCourseEditor(null, null, null, null, template.id)
                },
                onEditSession = { session ->
                    onOpenCourseEditor(session.id, null, null, null, null)
                },
                onTrashWholeGroup = { keyToTrash ->
                    vm.trashCourseGroupWithUndo(keyToTrash)
                }
            )
        } else {
            manageGroupTargetKey = null
        }
    }

    if (showSemesterDatePicker) {
        val pickerContext = androidx.compose.ui.platform.LocalContext.current
        val initDate = semesterInfo.semesterMonday ?: DateTimeUtil.startOfWeek(today, 1)
        WheelDateTimePickerDialog(
            title = "选择开学日期（自动对齐至该周周一）",
            initialMillis = initDate.toStartOfDayMillis(),
            isAllDay = true,
            showAllDayToggle = false,
            onDismiss = { showSemesterDatePicker = false },
            onConfirm = { millis, _ ->
                showSemesterDatePicker = false
                val picked = DateTimeUtil.fromMillis(millis)
                val monday = DateTimeUtil.startOfWeek(picked, 1)
                scope.launch {
                    vm.prefs.setSemesterStartDate(monday.toIsoString())
                    vm.reminderScheduler.scheduleDebouncedRebuild()
                    com.example.widgets.WidgetMidnightScheduler.scheduleNextCourseBoundaryRefreshAsync(pickerContext)
                    vm.refreshWidgetsNow()
                    vm.showMessage("开学周一已设为 ${monday.toIsoString()}")
                }
                val nextInfo = CourseScheduleEngine.computeSemesterInfo(monday.toIsoString(), today)
                viewedWeek = nextInfo.currentWeek.coerceIn(1, 30)
            }
        )
    }

    if (showPeriodDialog) {
        PeriodTimeEditorDialog(
            periodMap = periodMap,
            onDismiss = { showPeriodDialog = false },
            onSave = { p, start, end ->
                val updatedSlots = CourseScheduleEngine.cascadePeriodTimes(
                    currentMap = periodMap,
                    editedPeriod = p,
                    newStartHm = start,
                    newEndHm = end
                )
                scope.launch {
                    vm.repo.savePeriodTimes(updatedSlots)
                    val selfSlot = updatedSlots.firstOrNull { it.period == p }
                    val selfShifted = selfSlot != null && (selfSlot.startHm != start || selfSlot.endHm != end)
                    val cascadedLaterCount = updatedSlots.count { it.period > p }
                    val msg = when {
                        selfShifted && cascadedLaterCount > 0 ->
                            "第${p}节与前节冲突已顺延至 ${selfSlot!!.startHm}-${selfSlot.endHm}，并顺延后续 ${cascadedLaterCount} 节"
                        selfShifted ->
                            "第${p}节已自动调整为 ${selfSlot!!.startHm}-${selfSlot.endHm}"
                        cascadedLaterCount > 0 ->
                            "已更新第${p}节时间，并自动顺延后续 ${cascadedLaterCount} 节冲突时段"
                        else -> "已更新第${p}节时间"
                    }
                    vm.showMessage(msg)
                }
            }
        )
    }
}

@Composable
private fun PeriodTimeEditorDialog(
    periodMap: Map<Int, PeriodSlot>,
    onDismiss: () -> Unit,
    onSave: (Int, String, String) -> Unit
) {
    var selectedPeriod by remember { mutableIntStateOf(1) }
    val slot = periodMap[selectedPeriod] ?: CourseScheduleEngine.DEFAULT_PERIODS.first()
    var startHm by remember(selectedPeriod, slot) { mutableStateOf(slot.startHm) }
    var endHm by remember(selectedPeriod, slot) { mutableStateOf(slot.endHm) }
    var pickingField by remember { mutableStateOf<String?>(null) } // "start" | "end"

    val startMin = parseHmMinutes(startHm)
    val endMin = parseHmMinutes(endHm)
    val isRangeInvalid = startMin == null || endMin == null || endMin <= startMin

    val cascadePreview = remember(periodMap, selectedPeriod, startHm, endHm, isRangeInvalid) {
        if (isRangeInvalid) {
            emptyList()
        } else {
            CourseScheduleEngine.cascadePeriodTimes(
                currentMap = periodMap,
                editedPeriod = selectedPeriod,
                newStartHm = startHm,
                newEndHm = endHm
            )
        }
    }
    val previewSelfSlot = cascadePreview.firstOrNull { it.period == selectedPeriod }
    val willShiftSelf = previewSelfSlot != null && (previewSelfSlot.startHm != startHm || previewSelfSlot.endHm != endHm)
    val shiftedLaterSlots = remember(cascadePreview, selectedPeriod) {
        cascadePreview.filter { it.period > selectedPeriod }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("自定义作息时间（1–12节）") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    (1..12).forEach { p ->
                        FilterChip(
                            selected = selectedPeriod == p,
                            onClick = { selectedPeriod = p },
                            label = { Text("第${p}节") },
                            border = null,
                            colors = shichengTonalFilterChipColors()
                        )
                    }
                }
                Surface(
                    onClick = { pickingField = "start" },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth().testTag("period_start_time_btn")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text("上课时间", style = MaterialTheme.typography.bodyMedium)
                        }
                        Text(
                            startHm,
                            style = MonoNumeralStyle.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        )
                    }
                }
                Surface(
                    onClick = { pickingField = "end" },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth().testTag("period_end_time_btn")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                            Text("下课时间", style = MaterialTheme.typography.bodyMedium)
                        }
                        Text(
                            endHm,
                            style = MonoNumeralStyle.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                        )
                    }
                }
                if (isRangeInvalid) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "下课时间必须晚于上课时间，请重新选择。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                } else if (willShiftSelf || shiftedLaterSlots.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val hintText = buildString {
                            if (willShiftSelf && previewSelfSlot != null) {
                                val prevEnd = periodMap[selectedPeriod - 1]?.endHm.orEmpty()
                                append("与第${selectedPeriod - 1}节下课时间($prevEnd)冲突，保存后将顺延至 ${previewSelfSlot.startHm}-${previewSelfSlot.endHm}")
                                if (shiftedLaterSlots.isNotEmpty()) append("；")
                            }
                            if (shiftedLaterSlots.isNotEmpty()) {
                                val firstLater = shiftedLaterSlots.first()
                                append("后续 ${shiftedLaterSlots.size} 节时间冲突，将自动顺延（第${firstLater.period}节→${firstLater.startHm}-${firstLater.endHm}")
                                if (shiftedLaterSlots.size > 1) append(" 等")
                                append("）")
                            }
                        }
                        Text(
                            text = hintText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                } else {
                    Text(
                        text = "提示：若调整后与前后节次时间重叠，保存时会自动顺延冲突节次。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isRangeInvalid,
                onClick = {
                    val s = TimeHm.parse(startHm)?.toHmString() ?: return@Button
                    val e = TimeHm.parse(endHm)?.toHmString() ?: return@Button
                    onSave(selectedPeriod, s, e)
                }
            ) { Text("保存该节") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )

    if (pickingField == "start") {
        WheelTimePickerDialog(
            title = "第${selectedPeriod}节 · 上课时间",
            initialTime = TimeHm.parse(startHm) ?: TimeHm(8, 0),
            onDismiss = { pickingField = null },
            onConfirm = { hm ->
                val oldS = parseHmMinutes(startHm)
                val oldE = parseHmMinutes(endHm)
                val dur = if (oldS != null && oldE != null && oldE > oldS) (oldE - oldS).coerceIn(15, 240) else 45
                val newSMin = hm.hour * 60 + hm.minute
                startHm = hm.toHmString()
                if (oldE == null || oldE <= newSMin) {
                    val adjustedEnd = (newSMin + dur).coerceAtMost(23 * 60 + 59)
                    endHm = TimeHm(adjustedEnd / 60, adjustedEnd % 60).toHmString()
                }
                pickingField = null
            }
        )
    } else if (pickingField == "end") {
        WheelTimePickerDialog(
            title = "第${selectedPeriod}节 · 下课时间",
            initialTime = TimeHm.parse(endHm) ?: TimeHm(8, 45),
            onDismiss = { pickingField = null },
            onConfirm = { hm ->
                endHm = hm.toHmString()
                pickingField = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CourseEditorScreen(
    vm: ShichengViewModel,
    courseId: Long?,
    initialDayOfWeek: Int? = null,
    initialStartPeriod: Int? = null,
    initialEndPeriod: Int? = null,
    templateCourseId: Long? = null,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val allCourses by vm.courses.collectAsStateWithLifecycle()
    val customPeriods by vm.periodTimes.collectAsStateWithLifecycle()
    val periodMap = remember(customPeriods) { CourseScheduleEngine.resolvePeriodMap(customPeriods) }
    val existingGroups = remember(allCourses) { CourseScheduleEngine.groupCoursesByName(allCourses) }

    var activeCourseId by remember(courseId) { mutableStateOf(courseId) }
    var activeTemplateId by remember(templateCourseId) { mutableStateOf(templateCourseId) }

    val prefillDow = (initialDayOfWeek ?: 1).coerceIn(1, 7)
    val prefillStart = (initialStartPeriod ?: 1).coerceIn(1, 12)
    val prefillEnd = (initialEndPeriod ?: (prefillStart + 1)).coerceIn(prefillStart, 12)

    var loaded by remember(courseId, templateCourseId) { mutableStateOf(courseId == null && templateCourseId == null) }
    var originalName by remember(courseId, templateCourseId) { mutableStateOf<String?>(null) }
    var originalTeacher by remember(courseId, templateCourseId) { mutableStateOf("") }
    var originalColorArgb by remember(courseId, templateCourseId) { mutableLongStateOf(PresetCourseColors.first()) }
    var originalReminderMinutes by remember(courseId, templateCourseId) { mutableIntStateOf(-1) }
    var originalGroupKey by remember(courseId, templateCourseId) { mutableStateOf("") }

    var name by remember { mutableStateOf("") }
    var teacher by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var dayOfWeek by remember { mutableIntStateOf(prefillDow) }
    var startPeriod by remember { mutableIntStateOf(prefillStart) }
    var endPeriod by remember { mutableIntStateOf(prefillEnd) }
    var selectedWeeks by remember { mutableStateOf((1..16).toSet()) }
    var colorArgb by remember {
        mutableLongStateOf(CourseScheduleEngine.pickDistinctCourseColor(allCourses, PresetCourseColors))
    }
    var userPickedColor by remember(courseId, templateCourseId) { mutableStateOf(false) }
    var reminderMinutes by remember { mutableIntStateOf(-1) }
    var syncSharedFields by remember(courseId, templateCourseId) { mutableStateOf(true) }
    var linkedGroupKey by remember(courseId, templateCourseId) { mutableStateOf<String?>(null) }
    var explicitlyUnlinked by remember(courseId, templateCourseId) { mutableStateOf(false) }
    var lastAutoLinkedName by remember(courseId, templateCourseId) { mutableStateOf<String?>(null) }

    var pendingConflictAction by remember { mutableStateOf<Triple<CourseEntity, List<CourseEntity>, Boolean>?>(null) }

    var initialFingerprint by remember(courseId, templateCourseId) { mutableStateOf<String?>(null) }
    var existingCourse by remember(courseId, templateCourseId) { mutableStateOf<CourseEntity?>(null) }

    LaunchedEffect(activeCourseId, activeTemplateId) {
        val cid = activeCourseId
        val tid = activeTemplateId
        if (cid != null) {
            loaded = false
            val c = vm.repo.getCourseById(cid)
            if (c == null || c.purgedAt != null) {
                vm.showMessage("该课程已不存在")
                onBack()
                return@LaunchedEffect
            }
            existingCourse = c
            originalName = c.name
            originalTeacher = c.teacher
            originalColorArgb = c.colorArgb
            originalReminderMinutes = c.reminderMinutes
            originalGroupKey = c.groupKey
            name = c.name
            teacher = c.teacher
            location = c.location
            dayOfWeek = c.dayOfWeek
            startPeriod = c.startPeriod
            endPeriod = c.endPeriod
            selectedWeeks = CourseScheduleEngine.resolvedWeeks(c).toSet().ifEmpty { (1..16).toSet() }
            colorArgb = c.colorArgb
            reminderMinutes = c.reminderMinutes
            val effKey = CourseScheduleEngine.effectiveGroupKey(c)
            linkedGroupKey = if (
                c.groupKey.isNotBlank() ||
                CourseScheduleEngine.findCoursesInGroup(effKey, allCourses).any { it.id != c.id }
            ) effKey else null
            explicitlyUnlinked = false
            lastAutoLinkedName = c.name.trim()
            initialFingerprint = null
            loaded = true
        } else if (tid != null) {
            loaded = false
            existingCourse = null
            val t = vm.repo.getCourseById(tid)
            if (t == null || t.isTrashed || t.purgedAt != null) {
                vm.showMessage("原参考课程已不存在")
                onBack()
                return@LaunchedEffect
            }
            val distinctColor = CourseScheduleEngine.pickDistinctCourseColor(
                existingCourses = allCourses,
                palette = PresetCourseColors,
                extraExcludedColors = setOf(t.colorArgb)
            )
            originalName = t.name
            originalTeacher = t.teacher
            originalColorArgb = distinctColor
            originalReminderMinutes = t.reminderMinutes
            originalGroupKey = t.groupKey
            name = t.name
            teacher = t.teacher
            location = t.location
            dayOfWeek = initialDayOfWeek?.coerceIn(1, 7) ?: ((t.dayOfWeek % 7) + 1)
            startPeriod = initialStartPeriod?.coerceIn(1, 12) ?: t.startPeriod
            endPeriod = initialEndPeriod?.coerceIn(startPeriod, 12) ?: t.endPeriod.coerceAtLeast(startPeriod)
            selectedWeeks = CourseScheduleEngine.resolvedWeeks(t).toSet().ifEmpty { (1..16).toSet() }
            colorArgb = distinctColor
            reminderMinutes = t.reminderMinutes
            linkedGroupKey = CourseScheduleEngine.effectiveGroupKey(t)
            explicitlyUnlinked = false
            lastAutoLinkedName = t.name.trim()
            initialFingerprint = null
            loaded = true
        }
    }

    // For any newly created course (including linked template slots), auto-select an unused color
    // whenever existing courses finish loading and the user hasn't manually picked a color yet.
    LaunchedEffect(allCourses, activeCourseId, activeTemplateId, userPickedColor, loaded) {
        if (activeCourseId == null && loaded && !userPickedColor) {
            val excluded = if (activeTemplateId != null) {
                allCourses.firstOrNull { it.id == activeTemplateId }?.colorArgb?.let { setOf(it) } ?: emptySet()
            } else {
                emptySet()
            }
            val nextColor = CourseScheduleEngine.pickDistinctCourseColor(
                existingCourses = allCourses,
                palette = PresetCourseColors,
                extraExcludedColors = excluded
            )
            if (colorArgb != nextColor) {
                val wasUntouched = initialFingerprint == null || (
                    name.isBlank() && teacher.isBlank() && location.isBlank() && activeTemplateId == null
                )
                colorArgb = nextColor
                if (wasUntouched) initialFingerprint = null
            }
        }
    }

    // Sibling courses in the currently linked group (supports cross-name linked groups!)
    val linkedSiblings = remember(linkedGroupKey, explicitlyUnlinked, activeCourseId, allCourses) {
        val targetKey = linkedGroupKey?.takeIf { !explicitlyUnlinked && it.isNotBlank() }
        if (targetKey == null) emptyList()
        else CourseScheduleEngine.findCoursesInGroup(targetKey, allCourses)
            .filter { it.id != (activeCourseId ?: -1L) }
    }

    // Auto-link when typing an existing course name if the user hasn't manually chosen/unlinked a group
    LaunchedEffect(name, activeCourseId, allCourses, linkedGroupKey, explicitlyUnlinked) {
        if (activeCourseId == null && loaded && linkedGroupKey == null && !explicitlyUnlinked) {
            val trimmed = name.trim()
            if (trimmed.isNotEmpty() && trimmed != lastAutoLinkedName) {
                val match = existingGroups.firstOrNull { g -> g.distinctNames.any { it == trimmed } }
                if (match != null) {
                    lastAutoLinkedName = trimmed
                    linkedGroupKey = match.groupKey
                    if (teacher.isBlank() && match.primaryTeacher.isNotBlank()) teacher = match.primaryTeacher
                    if (location.isBlank() && match.distinctLocations.size == 1) location = match.distinctLocations.first()
                    if (!userPickedColor) {
                        val siblingColors = match.sessions.map { it.colorArgb }.toSet()
                        if (colorArgb in siblingColors) {
                            colorArgb = CourseScheduleEngine.pickDistinctCourseColor(
                                existingCourses = allCourses,
                                palette = PresetCourseColors,
                                extraExcludedColors = siblingColors
                            )
                        }
                    }
                    reminderMinutes = match.reminderMinutes
                }
            }
        }
    }

    fun buildCandidate(): CourseEntity {
        val sortedWeeks = selectedWeeks.sorted()
        val (sWeek, eWeek, wType) = CourseScheduleEngine.inferWeekSummaryFields(sortedWeeks)
        val resolvedGroupKey = when {
            explicitlyUnlinked -> ""
            !linkedGroupKey.isNullOrBlank() && !linkedGroupKey!!.startsWith("name:") -> linkedGroupKey!!
            !linkedGroupKey.isNullOrBlank() && linkedGroupKey!!.startsWith("name:") -> ""
            else -> originalGroupKey
        }
        return CourseEntity(
            id = activeCourseId ?: 0L,
            name = name.trim(),
            teacher = teacher.trim(),
            location = location.trim(),
            dayOfWeek = dayOfWeek,
            startPeriod = startPeriod,
            endPeriod = maxOf(endPeriod, startPeriod),
            startWeek = sWeek,
            endWeek = eWeek,
            weekType = wType,
            customWeeksCsv = CourseScheduleEngine.encodeCustomWeeks(sortedWeeks),
            groupKey = resolvedGroupKey,
            colorArgb = colorArgb,
            reminderMinutes = reminderMinutes
        )
    }

    val currentFingerprint = remember(
        name, teacher, location, dayOfWeek, startPeriod, endPeriod,
        selectedWeeks, colorArgb, reminderMinutes, linkedGroupKey, explicitlyUnlinked
    ) {
        listOf(
            name.trim(), teacher.trim(), location.trim(),
            dayOfWeek, startPeriod, endPeriod,
            CourseScheduleEngine.encodeCustomWeeks(selectedWeeks),
            colorArgb, reminderMinutes, linkedGroupKey.orEmpty(), explicitlyUnlinked
        ).joinToString("::")
    }
    var fingerprintEpoch by remember { mutableIntStateOf(0) }
    LaunchedEffect(loaded, activeCourseId, activeTemplateId, fingerprintEpoch) {
        if (loaded && initialFingerprint == null) {
            initialFingerprint = currentFingerprint
        }
    }
    val isTrashed = existingCourse?.isTrashed == true
    val hasUnsavedChanges = loaded && !isTrashed && initialFingerprint != null && currentFingerprint != initialFingerprint
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showPermanentDeleteConfirm by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    fun persistCourse(cand: CourseEntity, continueAddSlot: Boolean) {
        if (isSaving) return
        isSaving = true
        scope.launch {
            try {
                val siblings = linkedSiblings
                val activeTargetKey = linkedGroupKey?.takeIf { !explicitlyUnlinked && it.isNotBlank() }
                val savedId = if (activeTargetKey != null && siblings.isNotEmpty()) {
                    val teacherChanged = activeCourseId == null || originalTeacher.trim() != cand.teacher.trim()
                    val reminderChanged = activeCourseId == null || originalReminderMinutes != cand.reminderMinutes
                    vm.repo.saveCourseAndSyncSiblings(
                        course = cand,
                        targetGroupKey = activeTargetKey,
                        syncName = false,
                        syncTeacher = syncSharedFields && teacherChanged && (activeCourseId != null || cand.teacher.isNotBlank()),
                        syncColor = false,
                        syncReminder = syncSharedFields && reminderChanged
                    )
                } else {
                    // If user explicitly unlinked a course whose name still matches another legacy course,
                    // give it its own unique groupKey so it stays cleanly separated.
                    val hasSameNameOther = explicitlyUnlinked && allCourses.any {
                        !it.isTrashed && it.id != cand.id &&
                            CourseScheduleEngine.normalizeCourseName(it.name) == CourseScheduleEngine.normalizeCourseName(cand.name)
                    }
                    val finalCand = if (explicitlyUnlinked) {
                        cand.copy(groupKey = if (hasSameNameOther) CourseScheduleEngine.generateGroupKey() else "")
                    } else {
                        cand
                    }
                    vm.repo.saveCourse(finalCand)
                }

                if (continueAddSlot) {
                    val savedCourse = vm.repo.getCourseById(savedId)
                    val nextGroupKey = savedCourse?.let { CourseScheduleEngine.effectiveGroupKey(it) }
                        ?: activeTargetKey
                        ?: CourseScheduleEngine.effectiveGroupKey(cand)
                    val nextDistinctColor = CourseScheduleEngine.pickDistinctCourseColor(
                        existingCourses = allCourses + (savedCourse ?: cand),
                        palette = PresetCourseColors,
                        extraExcludedColors = setOf(cand.colorArgb)
                    )
                    activeCourseId = null
                    activeTemplateId = null
                    originalName = cand.name
                    originalTeacher = cand.teacher
                    originalColorArgb = nextDistinctColor
                    originalReminderMinutes = cand.reminderMinutes
                    originalGroupKey = savedCourse?.groupKey.orEmpty()
                    linkedGroupKey = nextGroupKey
                    explicitlyUnlinked = false
                    colorArgb = nextDistinctColor
                    userPickedColor = false
                    lastAutoLinkedName = cand.name
                    dayOfWeek = (cand.dayOfWeek % 7) + 1
                    initialFingerprint = null
                    fingerprintEpoch++
                    isSaving = false
                    vm.showMessage("已保存该时段，请继续设置下一关联时段（可修改为不同课程名）")
                } else {
                    vm.showMessage(
                        if (activeTargetKey != null && siblings.isNotEmpty()) {
                            if (syncSharedFields) "课程已保存并关联同期课程" else "课程已保存并加入关联组"
                        } else "课程已保存"
                    )
                    onBack()
                }
            } catch (t: Throwable) {
                isSaving = false
                vm.showMessage("保存失败：${t.message ?: "请重试"}")
            }
        }
    }

    fun attemptSave(continueAddSlot: Boolean) {
        if (isSaving) return
        if (isTrashed) {
            vm.showMessage("该课程位于回收站中，请先恢复后再编辑")
            return
        }
        if (activeCourseId != null && existingCourse == null) return
        if (name.trim().isEmpty()) {
            vm.showMessage("请输入课程名称")
            return
        }
        if (selectedWeeks.isEmpty()) {
            vm.showMessage("请至少选择 1 个上课周次")
            return
        }
        val cand = buildCandidate()
        val conflicts = CourseScheduleEngine.findConflicts(cand, allCourses)
        if (conflicts.isNotEmpty()) {
            pendingConflictAction = Triple(cand, conflicts, continueAddSlot)
        } else {
            persistCourse(cand, continueAddSlot)
        }
    }

    UnsavedChangesGuard(
        hasUnsavedChanges = hasUnsavedChanges,
        showDialog = showDiscardDialog,
        onShowDialog = { showDiscardDialog = true },
        onDismissDialog = { showDiscardDialog = false },
        onConfirmDiscard = onBack
    )

    val trashedCourseId = activeCourseId
    if (showPermanentDeleteConfirm && trashedCourseId != null) {
        ConfirmDialog(
            title = "彻底删除课程",
            message = "彻底删除后无法从回收站恢复该课程时段，是否继续？",
            confirmText = "彻底删除",
            isDestructive = true,
            onDismiss = { showPermanentDeleteConfirm = false },
            onConfirm = {
                showPermanentDeleteConfirm = false
                vm.deleteCoursePermanently(trashedCourseId)
                onBack()
            }
        )
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = {
                    Text(
                        when {
                            activeCourseId != null -> "编辑上课时段"
                            activeTemplateId != null -> "添加关联时段"
                            else -> "添加课程"
                        }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { if (hasUnsavedChanges) showDiscardDialog = true else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (!isTrashed) {
                        activeCourseId?.let { cid ->
                            IconButton(
                                enabled = loaded && !isSaving,
                                onClick = {
                                    if (isSaving) return@IconButton
                                    vm.trashCourseWithUndo(cid)
                                    onBack()
                                },
                                modifier = Modifier.testTag("course_editor_trash_button")
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "移入回收站", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    Button(
                        enabled = loaded && !isSaving && !isTrashed,
                        onClick = { attemptSave(continueAddSlot = false) },
                        modifier = Modifier.testTag("course_save_button")
                    ) { Text("保存") }
                }
            )
        }
    ) { innerPadding ->
        if (!loaded) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        var showScheduleSheet by remember { mutableStateOf(false) }
        var showWeeksSheet by remember { mutableStateOf(false) }
        var showReminderSheet by remember { mutableStateOf(false) }
        var showColorSheet by remember { mutableStateOf(false) }
        var pendingSwitchSiblingId by remember { mutableStateOf<Long?>(null) }

        val courseAccent = remember(colorArgb) { Color(colorArgb) }
        val periodClockSpan = remember(startPeriod, endPeriod, periodMap) {
            val s = periodMap[startPeriod]?.startHm
            val e = periodMap[endPeriod]?.endHm
            if (!s.isNullOrBlank() && !e.isNullOrBlank()) "$s-$e" else null
        }
        val periodLabel = remember(startPeriod, endPeriod) {
            if (startPeriod == endPeriod) "第${startPeriod}节" else "第${startPeriod}-${endPeriod}节"
        }
        val scheduleSummary = remember(dayOfWeek, periodLabel) {
            "${DateTimeUtil.weekdayFullCn(dayOfWeek)} $periodLabel"
        }
        val weeksSummary = remember(selectedWeeks) {
            if (selectedWeeks.isEmpty()) "未选周次" else CourseScheduleEngine.formatWeeksSummary(selectedWeeks)
        }
        val reminderSummary = remember(reminderMinutes) {
            when (reminderMinutes) {
                -1 -> "不提醒"
                0 -> "准时提醒"
                else -> "提前${reminderMinutes}分"
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isTrashed && trashedCourseId != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth().testTag("course_editor_trash_banner")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            "该课程位于回收站中，请先恢复后再编辑",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                vm.restoreCourseFromTrash(trashedCourseId)
                                onBack()
                            },
                            modifier = Modifier.testTag("course_editor_restore_button")
                        ) { Text("恢复") }
                        TextButton(
                            onClick = { showPermanentDeleteConfirm = true },
                            modifier = Modifier.testTag("course_editor_purge_button")
                        ) { Text("彻底删除", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
            // Top live preview card
            EditorialSurfaceCard(
                cornerRadius = 20.dp,
                containerColor = courseAccent.copy(alpha = 0.11f),
                borderColor = courseAccent.copy(alpha = 0.28f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(4.dp))
                            .background(courseAccent)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = name.trim().ifEmpty { "课程名称预览" },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (name.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = courseAccent.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = weeksSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = courseAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = buildString {
                                append(scheduleSummary)
                                if (periodClockSpan != null) append(" · $periodClockSpan")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val metaLine = listOfNotNull(
                            location.trim().takeIf { it.isNotEmpty() }?.let { "地点：$it" },
                            teacher.trim().takeIf { it.isNotEmpty() }?.let { "教师：$it" },
                            reminderSummary.takeIf { reminderMinutes >= 0 }
                        ).joinToString(" · ")
                        if (metaLine.isNotEmpty()) {
                            Text(
                                text = metaLine,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Compact core identity & location card
            EditorialSurfaceCard(cornerRadius = 18.dp) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            enabled = !isTrashed,
                            onClick = { showColorSheet = true },
                            shape = CircleShape,
                            color = courseAccent.copy(alpha = 0.16f),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("course_color_swatch_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(courseAccent)
                                )
                            }
                        }
                        OutlinedTextField(
                            value = name,
                            onValueChange = { if (!isTrashed) name = it },
                            readOnly = isTrashed,
                            label = { Text("课程名称（可与关联课程不同名）") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("course_name_input")
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = teacher,
                            onValueChange = { if (!isTrashed) teacher = it },
                            readOnly = isTrashed,
                            label = { Text("教师") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = location,
                            onValueChange = { if (!isTrashed) location = it },
                            readOnly = isTrashed,
                            label = { Text("教室/地点") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    // Inline quick course color picker (with auto-distinct default color hint for new courses)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (activeCourseId == null) "课程颜色（已自动避开已有配色）" else "课程颜色",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                enabled = !isTrashed,
                                onClick = { showColorSheet = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.testTag("course_more_colors_btn")
                            ) {
                                Text("全部 ${PresetCourseColors.size} 色", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        val quickSwatches = remember(colorArgb) {
                            val base = PresetCourseColors.take(6).toMutableList()
                            if (colorArgb !in base) {
                                base[base.lastIndex] = colorArgb
                            }
                            base
                        }
                        ColorDotPickerRow(
                            colors = quickSwatches,
                            selectedColor = colorArgb,
                            onSelect = { c ->
                                if (!isTrashed) {
                                    c?.let {
                                        colorArgb = it
                                        userPickedColor = true
                                    }
                                }
                            }
                        )
                    }
                }
            }

            // Quick-link chips to any existing course group in this semester (works for both new & existing courses, and allows different names!)
            val linkableGroups = remember(existingGroups, activeCourseId) {
                existingGroups.filter { g -> g.sessions.any { it.id != (activeCourseId ?: -1L) } }
            }
            if (linkableGroups.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "关联本学期已有课程（支持不同名关联，点选切换）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        linkableGroups.forEach { g ->
                            val isSelected = !explicitlyUnlinked && linkedGroupKey == g.groupKey
                            val otherCount = g.sessions.count { it.id != (activeCourseId ?: -1L) }
                            FilterChip(
                                enabled = !isTrashed,
                                selected = isSelected,
                                onClick = {
                                    if (isSelected) {
                                        linkedGroupKey = null
                                        explicitlyUnlinked = true
                                    } else {
                                        linkedGroupKey = g.groupKey
                                        explicitlyUnlinked = false
                                        // Only fill course name when blank so user can freely link a differently named course
                                        if (name.isBlank()) {
                                            name = g.name
                                            lastAutoLinkedName = g.name
                                        }
                                        if (teacher.isBlank() && g.primaryTeacher.isNotBlank()) teacher = g.primaryTeacher
                                        if (location.isBlank() && g.distinctLocations.size == 1) location = g.distinctLocations.first()
                                        if (activeCourseId == null && !userPickedColor) {
                                            val siblingColors = g.sessions.map { it.colorArgb }.toSet()
                                            if (colorArgb in siblingColors) {
                                                colorArgb = CourseScheduleEngine.pickDistinctCourseColor(
                                                    existingCourses = allCourses,
                                                    palette = PresetCourseColors,
                                                    extraExcludedColors = siblingColors
                                                )
                                            }
                                        }
                                        if (reminderMinutes < 0 && g.reminderMinutes >= 0) {
                                            reminderMinutes = g.reminderMinutes
                                        }
                                        if (activeCourseId == null) {
                                            val refWeeks = CourseScheduleEngine.resolvedWeeks(g.sessions.first())
                                            if (refWeeks.isNotEmpty()) selectedWeeks = refWeeks.toSet()
                                        }
                                    }
                                },
                                label = { Text("${g.displayTitle} ($otherCount)") },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(g.colorArgb))
                                    )
                                },
                                border = null,
                                colors = shichengTonalFilterChipColors(),
                                modifier = Modifier.testTag("course_link_group_chip_${g.groupKey}")
                            )
                        }
                    }
                }
            }

            // Horizontal quick-action attribute pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    enabled = !isTrashed,
                    selected = true,
                    onClick = { showScheduleSheet = true },
                    leadingIcon = {
                        Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text(scheduleSummary) },
                    border = null,
                    colors = shichengTonalFilterChipColors(),
                    modifier = Modifier.testTag("course_pill_schedule")
                )
                FilterChip(
                    enabled = !isTrashed,
                    selected = selectedWeeks.isNotEmpty(),
                    onClick = { showWeeksSheet = true },
                    leadingIcon = {
                        Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text(weeksSummary) },
                    border = null,
                    colors = shichengTonalFilterChipColors(),
                    modifier = Modifier.testTag("course_pill_weeks")
                )
                FilterChip(
                    enabled = !isTrashed,
                    selected = reminderMinutes >= 0,
                    onClick = { showReminderSheet = true },
                    leadingIcon = {
                        Icon(
                            if (reminderMinutes >= 0) Icons.Default.NotificationsActive else Icons.Default.NotificationsNone,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(reminderSummary) },
                    border = null,
                    colors = shichengTonalFilterChipColors(),
                    modifier = Modifier.testTag("course_pill_reminder")
                )
                FilterChip(
                    enabled = !isTrashed,
                    selected = false,
                    onClick = { showColorSheet = true },
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(courseAccent)
                        )
                    },
                    label = { Text("课程颜色") },
                    border = null,
                    colors = shichengTonalFilterChipColors(),
                    modifier = Modifier.testTag("course_pill_color")
                )
            }

            // Subtask-like linked sibling sessions overview & sync toggle
            if (linkedSiblings.isNotEmpty()) {
                LinkedSiblingSessionsCard(
                    courseName = name.trim().ifEmpty { originalName.orEmpty() },
                    siblings = linkedSiblings,
                    syncSharedFields = syncSharedFields,
                    onToggleSyncShared = { if (!isTrashed) syncSharedFields = it },
                    onSelectSibling = if (activeCourseId != null) { sib ->
                        if (hasUnsavedChanges) {
                            pendingSwitchSiblingId = sib.id
                        } else {
                            activeCourseId = sib.id
                            activeTemplateId = null
                        }
                    } else null,
                    onUnlink = if (isTrashed) null else ({
                        linkedGroupKey = null
                        explicitlyUnlinked = true
                    }),
                    readOnly = isTrashed
                )
            }

            Spacer(Modifier.height(4.dp))
            FilledTonalButton(
                enabled = !isSaving && !isTrashed,
                onClick = { attemptSave(continueAddSlot = true) },
                modifier = Modifier.fillMaxWidth().testTag("course_save_and_add_another_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("保存并继续添加本课下一关联时段")
            }
            Spacer(Modifier.height(16.dp))
        }

        if (showScheduleSheet) {
            ModalBottomSheet(onDismissRequest = { showScheduleSheet = false }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("星期与节次", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = buildString {
                                    append(scheduleSummary)
                                    if (periodClockSpan != null) append(" · $periodClockSpan")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        TextButton(onClick = { showScheduleSheet = false }) { Text("完成") }
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        (1..7).forEach { d ->
                            FilterChip(
                                selected = dayOfWeek == d,
                                onClick = { dayOfWeek = d },
                                label = { Text(DateTimeUtil.weekdayShortCn(d)) },
                                border = null,
                                colors = shichengTonalFilterChipColors(),
                                modifier = Modifier.testTag("course_weekday_$d")
                            )
                        }
                    }
                    StepperPill(
                        label = "开始节",
                        display = "第 $startPeriod 节",
                        onMinus = { if (startPeriod > 1) startPeriod -= 1 },
                        onPlus = {
                            if (startPeriod < 12) {
                                startPeriod += 1
                                if (endPeriod < startPeriod) endPeriod = startPeriod
                            }
                        },
                        minusEnabled = startPeriod > 1,
                        plusEnabled = startPeriod < 12,
                        minusTestTag = "course_start_period_minus",
                        plusTestTag = "course_start_period_plus",
                        modifier = Modifier.fillMaxWidth()
                    )
                    StepperPill(
                        label = "结束节",
                        display = "第 $endPeriod 节",
                        onMinus = { if (endPeriod > startPeriod) endPeriod -= 1 },
                        onPlus = { if (endPeriod < 12) endPeriod += 1 },
                        minusEnabled = endPeriod > startPeriod,
                        plusEnabled = endPeriod < 12,
                        minusTestTag = "course_end_period_minus",
                        plusTestTag = "course_end_period_plus",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        if (showWeeksSheet) {
            ModalBottomSheet(onDismissRequest = { showWeeksSheet = false }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("选择上课周次", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { showWeeksSheet = false }) { Text("完成") }
                    }
                    CourseWeeksSelectorCard(
                        selectedWeeks = selectedWeeks,
                        onWeeksChange = { selectedWeeks = it }
                    )
                }
            }
        }

        if (showReminderSheet) {
            ModalBottomSheet(onDismissRequest = { showReminderSheet = false }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("课前提醒", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(-1 to "不提醒", 0 to "准时", 5 to "提前5分", 15 to "提前15分", 30 to "提前30分").forEach { (m, l) ->
                            FilterChip(
                                selected = reminderMinutes == m,
                                onClick = {
                                    reminderMinutes = m
                                    showReminderSheet = false
                                },
                                label = { Text(l) },
                                border = null,
                                colors = shichengTonalFilterChipColors()
                            )
                        }
                    }
                }
            }
        }

        if (showColorSheet) {
            ModalBottomSheet(onDismissRequest = { showColorSheet = false }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("课程颜色", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { showColorSheet = false }) { Text("完成") }
                    }
                    PresetCourseColors.chunked(6).forEach { rowColors ->
                        ColorDotPickerRow(
                            colors = rowColors,
                            selectedColor = colorArgb,
                            onSelect = { c ->
                                c?.let {
                                    colorArgb = it
                                    userPickedColor = true
                                    showColorSheet = false
                                }
                            }
                        )
                    }
                }
            }
        }

        pendingSwitchSiblingId?.let { targetSibId ->
            AlertDialog(
                onDismissRequest = { pendingSwitchSiblingId = null },
                title = { Text("切换关联时段？") },
                text = { Text("当前上课时段有未保存的修改，切换后将放弃这些更改。") },
                confirmButton = {
                    Button(
                        onClick = {
                            pendingSwitchSiblingId = null
                            activeCourseId = targetSibId
                            activeTemplateId = null
                        }
                    ) { Text("放弃修改并切换") }
                },
                dismissButton = {
                    TextButton(onClick = { pendingSwitchSiblingId = null }) { Text("继续编辑") }
                }
            )
        }
    }

    pendingConflictAction?.let { (cand, conflicts, continueAddSlot) ->
        AlertDialog(
            onDismissRequest = { pendingConflictAction = null },
            title = { Text("课程时间冲突") },
            text = {
                Text("与已有课程「${conflicts.joinToString("、") { it.name }}」存在周次和节次重叠，是否仍要保存？")
            },
            confirmButton = {
                Button(onClick = {
                    pendingConflictAction = null
                    persistCourse(cand, continueAddSlot)
                }) { Text("仍要保存") }
            },
            dismissButton = {
                TextButton(onClick = { pendingConflictAction = null }) { Text("返回修改") }
            }
        )
    }
}

private fun parseHmMinutes(hm: String): Int? {
    val parts = hm.trim().split(":")
    if (parts.size != 2) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    if (h !in 0..23 || m !in 0..59) return null
    return h * 60 + m
}

