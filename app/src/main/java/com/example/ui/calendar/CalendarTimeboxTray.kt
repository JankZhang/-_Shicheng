package com.example.ui.calendar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddTask
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.DateTimeUtil
import com.example.core.DateYmd
import com.example.core.MotivationAdvancedEngine
import com.example.core.RoutineDaySegment
import com.example.data.local.BusyBlockEntity
import com.example.data.local.TaskEntity
import com.example.ui.components.EditorialSurfaceCard
import com.example.ui.components.pressScale
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandIndigo
import kotlinx.coroutines.delay

/**
 * Collapsible Timeboxing Task Tray inside Calendar Day Timeline:
 * Supports both 1-tap auto-scheduling into the next free slot AND direct long-press drag
 * down onto the Day View timeline with 5-minute precision.
 */
@Composable
internal fun DayTimeboxTaskTray(
    date: DateYmd,
    today: DateYmd,
    candidateTasks: List<TaskEntity>,
    mitTaskIds: Set<Long>,
    mitSubtaskLabelsByTaskId: Map<Long, String> = emptyMap(),
    estimatedPomodoros: Map<Long, Int>,
    pomodoroMinutes: Int,
    pageEvents: List<EventOccurrence>,
    pageCourses: List<CalendarCourseOccurrence>,
    pageBusyBlocks: List<BusyBlockEntity>,
    routineSegments: List<RoutineDaySegment> = emptyList(),
    draggingTaskId: Long? = null,
    onStartTaskDrag: ((task: TaskEntity, durationMinutes: Int, rootOffset: Offset) -> Unit)? = null,
    onUpdateTaskDrag: ((dragDelta: Offset) -> Unit)? = null,
    onEndTaskDrag: (() -> Unit)? = null,
    onCancelTaskDrag: (() -> Unit)? = null,
    onQuickTimeboxTask: (task: TaskEntity, date: DateYmd, startMinute: Int, endMinute: Int) -> Unit,
    onClickTask: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val alreadyScheduledIds = remember(pageEvents) {
        pageEvents.mapNotNull { occ ->
            com.example.core.TimeboxEventUtil.extractLinkedTaskId(occ.event)
        }.toSet()
    }
    val remainingTasks = remember(candidateTasks, alreadyScheduledIds) {
        candidateTasks.filterNot { it.id in alreadyScheduledIds }
    }
    if (remainingTasks.isEmpty()) return

    val dayStartMs = remember(date) { date.toStartOfDayMillis() }
    val busyIntervals = remember(pageEvents, pageCourses, pageBusyBlocks, routineSegments, dayStartMs) {
        buildList {
            pageEvents.filter { !it.event.isAllDay }.forEach { occ ->
                val s = ((occ.startMillis - dayStartMs) / 60_000L).toInt().coerceIn(0, 1435)
                val e = ((occ.endMillis - dayStartMs) / 60_000L).toInt().coerceIn(s + 5, 1440)
                add(s to e)
            }
            pageCourses.forEach { c ->
                val s = ((c.startMillis - dayStartMs) / 60_000L).toInt().coerceIn(0, 1435)
                val e = ((c.endMillis - dayStartMs) / 60_000L).toInt().coerceIn(s + 15, 1440)
                add(s to e)
            }
            pageBusyBlocks.forEach { b ->
                val s = ((b.startTime - dayStartMs) / 60_000L).toInt().coerceIn(0, 1435)
                val e = ((b.endTime - dayStartMs) / 60_000L).toInt().coerceIn(s + 5, 1440)
                add(s to e)
            }
            routineSegments.forEach { seg ->
                if (seg.endMinute > seg.startMinute) {
                    add(seg.startMinute to seg.endMinute)
                }
            }
        }
    }

    var expanded by rememberSaveable(date.toIsoString()) { mutableStateOf(false) }
    var liveNowMinute by remember {
        mutableIntStateOf(DateTimeUtil.timeFromMillis(System.currentTimeMillis()).totalMinutes())
    }
    LaunchedEffect(expanded, date, today) {
        if (!expanded) return@LaunchedEffect
        liveNowMinute = DateTimeUtil.timeFromMillis(System.currentTimeMillis()).totalMinutes()
        if (date != today) return@LaunchedEffect
        while (true) {
            val nowMs = System.currentTimeMillis()
            val waitMs = (60_000L - (nowMs % 60_000L)).coerceAtLeast(1_000L)
            delay(waitMs)
            liveNowMinute = DateTimeUtil.timeFromMillis(System.currentTimeMillis()).totalMinutes()
        }
    }
    val trayListScrollState = rememberScrollState()

    EditorialSurfaceCard(
        containerColor = MaterialTheme.colorScheme.surface,
        borderColor = BrandIndigo.copy(alpha = 0.18f),
        cornerRadius = 16.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("calendar_timebox_tray")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 9.dp)
                    .testTag("calendar_timebox_tray_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AddTask,
                    contentDescription = "待排程任务盒",
                    tint = BrandIndigo,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "待排程任务盒",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (expanded) "收起任务盒" else "展开任务盒",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .verticalScroll(trayListScrollState, enabled = draggingTaskId == null)
                            .testTag("calendar_timebox_tray_list"),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        remainingTasks.forEach { task ->
                        val isMit = task.id in mitTaskIds
                        val mitSubLabel = mitSubtaskLabelsByTaskId[task.id]
                        val estPomos = estimatedPomodoros[task.id] ?: 0
                        val durationMin = if (estPomos > 0) {
                            (estPomos * pomodoroMinutes.coerceIn(15, 60)).coerceIn(30, 120)
                        } else {
                            30
                        }
                        val slot = remember(date, today, busyIntervals, durationMin, liveNowMinute) {
                            MotivationAdvancedEngine.findNextFreeTimeboxSlot(
                                date = date,
                                durationMinutes = durationMin,
                                busyIntervals = busyIntervals,
                                today = today,
                                nowMinute = liveNowMinute
                            )
                        }
                        var itemTopLeftInRoot by remember(task.id) { mutableStateOf(Offset.Zero) }
                        val latestTopLeft by rememberUpdatedState(itemTopLeftInRoot)
                        val latestOnStart by rememberUpdatedState(onStartTaskDrag)
                        val latestOnUpdate by rememberUpdatedState(onUpdateTaskDrag)
                        val latestOnEnd by rememberUpdatedState(onEndTaskDrag)
                        val latestOnCancel by rememberUpdatedState(onCancelTaskDrag)
                        val isBeingDragged = draggingTaskId == task.id

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isBeingDragged) {
                                BrandIndigo.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(if (isBeingDragged) 0.55f else 1f)
                                .onGloballyPositioned { coords ->
                                    itemTopLeftInRoot = coords.positionInRoot()
                                }
                                .then(
                                    if (onStartTaskDrag != null) {
                                        Modifier.pointerInput(task.id, durationMin, date) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = { localOffset ->
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    latestOnStart?.invoke(task, durationMin, latestTopLeft + localOffset)
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    latestOnUpdate?.invoke(dragAmount)
                                                },
                                                onDragEnd = {
                                                    latestOnEnd?.invoke()
                                                },
                                                onDragCancel = {
                                                    latestOnCancel?.invoke()
                                                }
                                            )
                                        }
                                    } else Modifier
                                )
                                .testTag("calendar_timebox_task_row_${task.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DragIndicator,
                                    contentDescription = "长按拖动到时间轴",
                                    tint = BrandIndigo.copy(alpha = 0.65f),
                                    modifier = Modifier.size(16.dp)
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onClickTask(task.id) }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        if (isMit) {
                                            Surface(
                                                shape = RoundedCornerShape(5.dp),
                                                color = BrandAmber.copy(alpha = 0.2f)
                                            ) {
                                                Text(
                                                    text = if (mitSubLabel != null) "子焦点" else "焦点",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = BrandAmber,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = task.title.ifBlank { "(无标题)" },
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = buildString {
                                            if (mitSubLabel != null) {
                                                append("含焦点子任务：")
                                                append(mitSubLabel)
                                                append(" · ")
                                            }
                                            append("约${durationMin}分 · ${slot.formatRange()}")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                FilledTonalButton(
                                    onClick = {
                                        val latestNowMin = DateTimeUtil.timeFromMillis(System.currentTimeMillis()).totalMinutes()
                                        val freshSlot = MotivationAdvancedEngine.findNextFreeTimeboxSlot(
                                            date = date,
                                            durationMinutes = durationMin,
                                            busyIntervals = busyIntervals,
                                            today = today,
                                            nowMinute = latestNowMin
                                        )
                                        onQuickTimeboxTask(task, date, freshSlot.startMinute, freshSlot.endMinute)
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .height(32.dp)
                                        .pressScale()
                                        .testTag("calendar_timebox_schedule_${task.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Schedule,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("排入空闲", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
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
