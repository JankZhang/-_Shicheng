package com.example.ui.tasks

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import com.example.ui.components.EditorialSurfaceCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.DateTimeUtil
import com.example.data.local.TaskEntity
import com.example.data.local.TaskPriority
import com.example.data.local.TaskQuadrant
import com.example.data.local.TaskStatus
import com.example.ui.ShichengViewModel
import com.example.ui.theme.PriorityHighColor
import com.example.ui.theme.PriorityLowColor
import com.example.ui.theme.PriorityMediumColor
import com.example.ui.theme.QuadrantImportant
import com.example.ui.theme.QuadrantNormal
import com.example.ui.theme.QuadrantUrgent
import com.example.ui.theme.LocalShichengAtmosphere
import com.example.ui.theme.QuadrantUrgentImportant
import kotlinx.coroutines.launch

@Immutable
private data class QuadrantMeta(
    val id: Int,
    val title: String,
    val shortTitle: String,
    val subtitle: String,
    val accent: Color
)

private val QuadrantMetaList = listOf(
    QuadrantMeta(
        id = TaskQuadrant.URGENT_IMPORTANT,
        title = "重要且紧急",
        shortTitle = "重要紧急",
        subtitle = "立即执行",
        accent = QuadrantUrgentImportant
    ),
    QuadrantMeta(
        id = TaskQuadrant.IMPORTANT,
        title = "重要不紧急",
        shortTitle = "重要不紧急",
        subtitle = "计划推进",
        accent = QuadrantImportant
    ),
    QuadrantMeta(
        id = TaskQuadrant.URGENT,
        title = "紧急不重要",
        shortTitle = "紧急不重要",
        subtitle = "授权快处",
        accent = QuadrantUrgent
    ),
    QuadrantMeta(
        id = TaskQuadrant.NORMAL,
        title = "不重要不紧急",
        shortTitle = "不重要不紧急",
        subtitle = "精简延后",
        accent = QuadrantNormal
    )
)

private fun quadrantMetaOf(quadrant: Int): QuadrantMeta? =
    QuadrantMetaList.firstOrNull { it.id == quadrant }

private fun quadrantFullLabel(quadrant: Int): String = when (quadrant) {
    TaskQuadrant.URGENT_IMPORTANT -> "重要且紧急"
    TaskQuadrant.IMPORTANT -> "重要不紧急"
    TaskQuadrant.URGENT -> "紧急不重要"
    TaskQuadrant.NORMAL -> "不重要不紧急"
    else -> "未分配象限"
}

private class QuadrantDragState {
    var draggingTask by mutableStateOf<TaskEntity?>(null)
    var pointerInRoot by mutableStateOf(Offset.Zero)
    var hoveredQuadrant by mutableStateOf<Int?>(null)
    var showFloatingDock by mutableStateOf(false)
    var viewportBoundsInRoot by mutableStateOf(Rect.Zero)
    val matrixBounds = mutableStateMapOf<Int, Rect>()
    val dockBounds = mutableStateMapOf<Int, Rect>()
    var unassignedHeaderBounds by mutableStateOf<Rect?>(null)

    val isDragging: Boolean
        get() = draggingTask != null

    fun isMatrixComfortablyVisible(): Boolean {
        val vp = viewportBoundsInRoot
        if (vp.isEmpty) return true
        return QuadrantMetaList.all { meta ->
            val rect = matrixBounds[meta.id] ?: return false
            val visible = rect.intersect(vp)
            !visible.isEmpty && visible.height >= rect.height * 0.45f
        }
    }

    fun resolveHoveredQuadrant(point: Offset): Int? {
        val task = draggingTask ?: return null
        val vp = viewportBoundsInRoot

        if (showFloatingDock) {
            dockBounds.entries.firstOrNull { (_, rect) -> rect.contains(point) }?.let {
                return it.key
            }
        }

        for (meta in QuadrantMetaList) {
            val rect = matrixBounds[meta.id] ?: continue
            val visibleRect = if (vp.isEmpty) rect else rect.intersect(vp)
            if (!visibleRect.isEmpty && visibleRect.contains(point)) {
                return meta.id
            }
        }

        if (task.effectiveQuadrant() != TaskQuadrant.UNASSIGNED) {
            val unassignedTop = unassignedHeaderBounds?.top
            if (unassignedTop != null && point.y >= unassignedTop - 16f && (vp.isEmpty || vp.contains(point))) {
                return TaskQuadrant.UNASSIGNED
            }
        }

        return null
    }

    fun startDrag(task: TaskEntity, startPointerInRoot: Offset) {
        draggingTask = task
        pointerInRoot = startPointerInRoot
        showFloatingDock = !isMatrixComfortablyVisible()
        hoveredQuadrant = resolveHoveredQuadrant(startPointerInRoot)
    }

    fun updateDrag(delta: Offset): Int? {
        val prevHover = hoveredQuadrant
        val nextPointer = pointerInRoot + delta
        pointerInRoot = nextPointer
        val nextHover = resolveHoveredQuadrant(nextPointer)
        hoveredQuadrant = nextHover
        return if (nextHover != prevHover) nextHover else null
    }

    fun finishDrag(): Pair<TaskEntity, Int>? {
        val task = draggingTask
        val target = hoveredQuadrant
        clear()
        return if (task != null && target != null && target != task.effectiveQuadrant()) {
            task to target
        } else {
            null
        }
    }

    fun clear() {
        draggingTask = null
        hoveredQuadrant = null
        showFloatingDock = false
    }
}

/**
 * Quadrant (Eisenhower Matrix) Screen:
 * - Supports long-press drag & drop for both in-quadrant tasks and unassigned tasks.
 * - Supports dragging in-quadrant tasks back to Unassigned.
 * - Automatically reveals a floating 2x2 Quick-Drop Dock when dragging from scrolled-down Unassigned items.
 * - Preserves full scrollable Unassigned task list (zero truncation) and quick tap reassignment dialog.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuadrantScreen(
    vm: ShichengViewModel,
    onBack: () -> Unit,
    onOpenTask: (Long) -> Unit,
    onStartFocusForTask: (com.example.system.TaskFocusLaunchRequest) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val dragState = remember { QuadrantDragState() }

    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val todoTasks = remember(tasks) { tasks.filter { it.status == TaskStatus.TODO && !it.isNote } }
    var reassignTask by remember { mutableStateOf<TaskEntity?>(null) }
    var expandUnassigned by rememberSaveable { mutableStateOf(true) }

    val q1 = remember(todoTasks) { todoTasks.filter { it.effectiveQuadrant() == TaskQuadrant.URGENT_IMPORTANT } }
    val q2 = remember(todoTasks) { todoTasks.filter { it.effectiveQuadrant() == TaskQuadrant.IMPORTANT } }
    val q3 = remember(todoTasks) { todoTasks.filter { it.effectiveQuadrant() == TaskQuadrant.URGENT } }
    val q4 = remember(todoTasks) { todoTasks.filter { it.effectiveQuadrant() == TaskQuadrant.NORMAL } }
    val unassigned = remember(todoTasks) { todoTasks.filter { it.effectiveQuadrant() == TaskQuadrant.UNASSIGNED } }

    val onTaskDragStart: (TaskEntity, Offset) -> Unit = { task, startPointer ->
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        dragState.startDrag(task, startPointer)
    }
    val onTaskDragDelta: (Offset) -> Unit = { delta ->
        val changedTo = dragState.updateDrag(delta)
        val srcQuadrant = dragState.draggingTask?.effectiveQuadrant()
        if (changedTo != null && changedTo != srcQuadrant) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    val onTaskDragEnd: () -> Unit = {
        val result = dragState.finishDrag()
        if (result != null) {
            val (task, targetQuadrant) = result
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            scope.launch {
                vm.repo.updateTaskQuadrant(task.id, targetQuadrant)
                val targetName = quadrantFullLabel(targetQuadrant)
                vm.showMessage(
                    if (targetQuadrant == TaskQuadrant.UNASSIGNED) {
                        "「${task.title.take(12)}」已移回$targetName"
                    } else {
                        "「${task.title.take(12)}」已移至「$targetName」"
                    }
                )
            }
        }
    }
    val onTaskDragCancel: () -> Unit = {
        dragState.clear()
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = {
                    Text("四象限", style = MaterialTheme.typography.titleLarge)
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("quadrant_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .onGloballyPositioned { coords ->
                    dragState.viewportBoundsInRoot = coords.boundsInRoot()
                }
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 860.dp)
                    .align(Alignment.TopCenter)
                    .testTag("quadrant_lazy_column"),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "quadrant_row_1") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuadrantBox(
                            meta = QuadrantMetaList[0],
                            tasks = q1,
                            dragState = dragState,
                            onOpenTask = onOpenTask,
                            onStartFocus = { t ->
                                onStartFocusForTask(
                                    com.example.system.TaskFocusLaunchRequest(
                                        taskId = t.id,
                                        taskTitle = t.title,
                                        mode = com.example.system.TaskFocusLaunchMode.POMODORO
                                    )
                                )
                            },
                            onReassign = { reassignTask = it },
                            onDragStart = onTaskDragStart,
                            onDragDelta = onTaskDragDelta,
                            onDragEnd = onTaskDragEnd,
                            onDragCancel = onTaskDragCancel,
                            modifier = Modifier.weight(1f)
                        )
                        QuadrantBox(
                            meta = QuadrantMetaList[1],
                            tasks = q2,
                            dragState = dragState,
                            onOpenTask = onOpenTask,
                            onStartFocus = { t ->
                                onStartFocusForTask(
                                    com.example.system.TaskFocusLaunchRequest(
                                        taskId = t.id,
                                        taskTitle = t.title,
                                        mode = com.example.system.TaskFocusLaunchMode.POMODORO
                                    )
                                )
                            },
                            onReassign = { reassignTask = it },
                            onDragStart = onTaskDragStart,
                            onDragDelta = onTaskDragDelta,
                            onDragEnd = onTaskDragEnd,
                            onDragCancel = onTaskDragCancel,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item(key = "quadrant_row_2") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuadrantBox(
                            meta = QuadrantMetaList[2],
                            tasks = q3,
                            dragState = dragState,
                            onOpenTask = onOpenTask,
                            onStartFocus = { t ->
                                onStartFocusForTask(
                                    com.example.system.TaskFocusLaunchRequest(
                                        taskId = t.id,
                                        taskTitle = t.title,
                                        mode = com.example.system.TaskFocusLaunchMode.POMODORO
                                    )
                                )
                            },
                            onReassign = { reassignTask = it },
                            onDragStart = onTaskDragStart,
                            onDragDelta = onTaskDragDelta,
                            onDragEnd = onTaskDragEnd,
                            onDragCancel = onTaskDragCancel,
                            modifier = Modifier.weight(1f)
                        )
                        QuadrantBox(
                            meta = QuadrantMetaList[3],
                            tasks = q4,
                            dragState = dragState,
                            onOpenTask = onOpenTask,
                            onStartFocus = { t ->
                                onStartFocusForTask(
                                    com.example.system.TaskFocusLaunchRequest(
                                        taskId = t.id,
                                        taskTitle = t.title,
                                        mode = com.example.system.TaskFocusLaunchMode.POMODORO
                                    )
                                )
                            },
                            onReassign = { reassignTask = it },
                            onDragStart = onTaskDragStart,
                            onDragDelta = onTaskDragDelta,
                            onDragEnd = onTaskDragEnd,
                            onDragCancel = onTaskDragCancel,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item(key = "unassigned_header") {
                    val isDraggingFromMatrix = dragState.isDragging &&
                        dragState.draggingTask?.effectiveQuadrant() != TaskQuadrant.UNASSIGNED
                    val isUnassignedHovered = isDraggingFromMatrix &&
                        dragState.hoveredQuadrant == TaskQuadrant.UNASSIGNED

                    DisposableEffect(Unit) {
                        onDispose { dragState.unassignedHeaderBounds = null }
                    }

                    val headerBg by animateColorAsState(
                        targetValue = when {
                            isUnassignedHovered -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                            isDraggingFromMatrix -> MaterialTheme.colorScheme.surfaceContainerHigh
                            else -> Color.Transparent
                        },
                        label = "unassigned_header_bg"
                    )

                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = headerBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp)
                            .onGloballyPositioned { coords ->
                                dragState.unassignedHeaderBounds = coords.boundsInRoot()
                            }
                            .testTag("quadrant_unassigned_drop_zone")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { expandUnassigned = !expandUnassigned }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Inbox,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "未分配象限（共 ${unassigned.size} 项）",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (isDraggingFromMatrix) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isUnassignedHovered) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    }
                                ) {
                                    Text(
                                        text = if (isUnassignedHovered) "移回未分配" else "未分配",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isUnassignedHovered) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = if (expandUnassigned) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = "展开或收起未分配任务",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (expandUnassigned) {
                    if (unassigned.isEmpty()) {
                        item(key = "unassigned_empty") {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircleOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "所有待办任务均已分配象限",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(unassigned, key = { it.id }) { task ->
                            UnassignedDraggableTaskCard(
                                task = task,
                                isBeingDragged = dragState.draggingTask?.id == task.id,
                                onOpenTask = onOpenTask,
                                onStartFocus = {
                                    onStartFocusForTask(
                                        com.example.system.TaskFocusLaunchRequest(
                                            taskId = task.id,
                                            taskTitle = task.title,
                                            mode = com.example.system.TaskFocusLaunchMode.POMODORO
                                        )
                                    )
                                },
                                onReassign = { reassignTask = task },
                                onDragStart = onTaskDragStart,
                                onDragDelta = onTaskDragDelta,
                                onDragEnd = onTaskDragEnd,
                                onDragCancel = onTaskDragCancel
                            )
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(Modifier.height(24.dp))
                }
            }

            // Floating 2x2 Quick-Drop Dock: glides down when dragging from a scrolled-down Unassigned item
            AnimatedVisibility(
                visible = dragState.isDragging && dragState.showFloatingDock,
                enter = slideInVertically(
                    initialOffsetY = { -it },
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                ) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .widthIn(max = 860.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .zIndex(5f)
            ) {
                FloatingQuadrantQuickDropDock(dragState = dragState)
            }

            // Floating drag preview card following the user's finger in root space
            val activeDraggingTask = dragState.draggingTask
            if (activeDraggingTask != null) {
                FloatingDragTaskOverlay(
                    task = activeDraggingTask,
                    pointerInRoot = dragState.pointerInRoot,
                    viewportBoundsInRoot = dragState.viewportBoundsInRoot,
                    hoveredQuadrant = dragState.hoveredQuadrant
                )
            }
        }
    }

    reassignTask?.let { t ->
        AlertDialog(
            onDismissRequest = { reassignTask = null },
            title = { Text("设置「${t.title.take(16)}」所属象限") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        TaskQuadrant.URGENT_IMPORTANT to "重要且紧急",
                        TaskQuadrant.IMPORTANT to "重要不紧急",
                        TaskQuadrant.URGENT to "紧急不重要",
                        TaskQuadrant.NORMAL to "不重要不紧急",
                        TaskQuadrant.UNASSIGNED to "移回未分配"
                    ).forEach { (qVal, label) ->
                        FilledTonalButton(
                            onClick = {
                                reassignTask = null
                                scope.launch { vm.repo.updateTaskQuadrant(t.id, qVal) }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quadrant_dialog_option_$qVal")
                        ) { Text(label) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { reassignTask = null }) { Text("取消") } }
        )
    }
}

@Composable
private fun QuadrantBox(
    meta: QuadrantMeta,
    tasks: List<TaskEntity>,
    dragState: QuadrantDragState,
    onOpenTask: (Long) -> Unit,
    onStartFocus: (TaskEntity) -> Unit,
    onReassign: (TaskEntity) -> Unit,
    onDragStart: (TaskEntity, Offset) -> Unit,
    onDragDelta: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDraggingAny = dragState.isDragging
    val isSource = dragState.draggingTask?.effectiveQuadrant() == meta.id
    val isHovered = isDraggingAny && dragState.hoveredQuadrant == meta.id && !isSource

    DisposableEffect(meta.id) {
        onDispose { dragState.matrixBounds.remove(meta.id) }
    }

    val atmosphere = LocalShichengAtmosphere.current
    val containerColor by animateColorAsState(
        targetValue = when {
            isHovered -> meta.accent.copy(alpha = 0.18f)
            isDraggingAny && !isSource -> MaterialTheme.colorScheme.surfaceContainerHigh
            else -> atmosphere.cardSurface
        },
        label = "quadrant_bg_${meta.id}"
    )
    val scale by animateFloatAsState(
        targetValue = if (isHovered) 1.02f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "quadrant_scale_${meta.id}"
    )

    Surface(
        modifier = modifier
            .height(216.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onGloballyPositioned { coords ->
                dragState.matrixBounds[meta.id] = coords.boundsInRoot()
            }
            .testTag("quadrant_box_${meta.id}"),
        shape = MaterialTheme.shapes.large,
        color = containerColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(meta.accent)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = meta.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isHovered) {
                    Surface(
                        shape = CircleShape,
                        color = meta.accent
                    ) {
                        Text(
                            text = "${tasks.size + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                } else {
                    Surface(
                        shape = CircleShape,
                        color = meta.accent.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "${tasks.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = meta.accent,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            if (tasks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isHovered) meta.shortTitle else "暂无任务",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isHovered) meta.accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tasks.forEach { t ->
                        QuadrantDraggableTaskItem(
                            task = t,
                            accent = meta.accent,
                            isBeingDragged = dragState.draggingTask?.id == t.id,
                            onOpenTask = onOpenTask,
                            onStartFocus = { onStartFocus(t) },
                            onReassign = { onReassign(t) },
                            onDragStart = onDragStart,
                            onDragDelta = onDragDelta,
                            onDragEnd = onDragEnd,
                            onDragCancel = onDragCancel
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuadrantDraggableTaskItem(
    task: TaskEntity,
    accent: Color,
    isBeingDragged: Boolean,
    onOpenTask: (Long) -> Unit,
    onStartFocus: () -> Unit,
    onReassign: () -> Unit,
    onDragStart: (TaskEntity, Offset) -> Unit,
    onDragDelta: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit
) {
    var itemPositionInRoot by remember { mutableStateOf(Offset.Zero) }
    var lastDragEndMs by remember { mutableLongStateOf(0L) }
    val latestTask by rememberUpdatedState(task)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnDragDelta by rememberUpdatedState(onDragDelta)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)
    val latestOnDragCancel by rememberUpdatedState(onDragCancel)

    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (isBeingDragged) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
        tonalElevation = if (isBeingDragged) 0.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isBeingDragged) 0.28f else 1f)
            .onGloballyPositioned { coords ->
                itemPositionInRoot = coords.positionInRoot()
            }
            .clickable {
                if (!isBeingDragged && android.os.SystemClock.uptimeMillis() - lastDragEndMs > 280L) {
                    onOpenTask(task.id)
                }
            }
            .pointerInput(task.id) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { localOffset ->
                        latestOnDragStart(latestTask, itemPositionInRoot + localOffset)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        latestOnDragDelta(dragAmount)
                    },
                    onDragEnd = {
                        lastDragEndMs = android.os.SystemClock.uptimeMillis()
                        latestOnDragEnd()
                    },
                    onDragCancel = {
                        lastDragEndMs = android.os.SystemClock.uptimeMillis()
                        latestOnDragCancel()
                    }
                )
            }
            .testTag("quadrant_task_card_${task.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp)
                .padding(start = 4.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.DragIndicator,
                contentDescription = "长按拖动",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(3.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                task.dueAt?.let { due ->
                    Text(
                        text = DateTimeUtil.formatTaskDue(due, task.isAllDay),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(
                onClick = onStartFocus,
                modifier = Modifier
                    .testTag("quadrant_task_focus_${task.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "开始专注",
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
            }
            IconButton(
                onClick = onReassign,
                modifier = Modifier
                    .testTag("quadrant_task_swap_${task.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.SwapHoriz,
                    contentDescription = "调象限",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun UnassignedDraggableTaskCard(
    task: TaskEntity,
    isBeingDragged: Boolean,
    onOpenTask: (Long) -> Unit,
    onStartFocus: () -> Unit,
    onReassign: () -> Unit,
    onDragStart: (TaskEntity, Offset) -> Unit,
    onDragDelta: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit
) {
    var cardPositionInRoot by remember { mutableStateOf(Offset.Zero) }
    var lastDragEndMs by remember { mutableLongStateOf(0L) }
    val latestTask by rememberUpdatedState(task)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnDragDelta by rememberUpdatedState(onDragDelta)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)
    val latestOnDragCancel by rememberUpdatedState(onDragCancel)

    EditorialSurfaceCard(
        cornerRadius = 16.dp,
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isBeingDragged) 0.28f else 1f)
            .onGloballyPositioned { coords ->
                cardPositionInRoot = coords.positionInRoot()
            }
            .clickable {
                if (!isBeingDragged && android.os.SystemClock.uptimeMillis() - lastDragEndMs > 280L) {
                    onOpenTask(task.id)
                }
            }
            .pointerInput(task.id) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { localOffset ->
                        latestOnDragStart(latestTask, cardPositionInRoot + localOffset)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        latestOnDragDelta(dragAmount)
                    },
                    onDragEnd = {
                        lastDragEndMs = android.os.SystemClock.uptimeMillis()
                        latestOnDragEnd()
                    },
                    onDragCancel = {
                        lastDragEndMs = android.os.SystemClock.uptimeMillis()
                        latestOnDragCancel()
                    }
                )
            }
            .testTag("quadrant_unassigned_card_${task.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(start = 10.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.DragIndicator,
                contentDescription = "长按拖动分配象限",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val priorityColor = when (task.effectivePriority()) {
                        TaskPriority.HIGH -> PriorityHighColor
                        TaskPriority.MEDIUM -> PriorityMediumColor
                        TaskPriority.LOW -> PriorityLowColor
                        else -> null
                    }
                    if (priorityColor != null) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(priorityColor)
                        )
                    }
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                task.dueAt?.let { due ->
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = DateTimeUtil.formatTaskDue(due, task.isAllDay),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
            IconButton(
                onClick = onStartFocus,
                modifier = Modifier
                    .testTag("quadrant_unassigned_focus_${task.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "开始专注",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            FilledTonalButton(
                onClick = onReassign,
                modifier = Modifier.testTag("quadrant_assign_btn_${task.id}")
            ) {
                Text("分配象限")
            }
        }
    }
}

@Composable
private fun FloatingQuadrantQuickDropDock(
    dragState: QuadrantDragState
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.97f),
        shadowElevation = 10.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("quadrant_floating_drop_dock")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.OpenWith,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "快捷象限",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickDropDockCell(meta = QuadrantMetaList[0], dragState = dragState, modifier = Modifier.weight(1f))
                QuickDropDockCell(meta = QuadrantMetaList[1], dragState = dragState, modifier = Modifier.weight(1f))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickDropDockCell(meta = QuadrantMetaList[2], dragState = dragState, modifier = Modifier.weight(1f))
                QuickDropDockCell(meta = QuadrantMetaList[3], dragState = dragState, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun QuickDropDockCell(
    meta: QuadrantMeta,
    dragState: QuadrantDragState,
    modifier: Modifier = Modifier
) {
    val isSource = dragState.draggingTask?.effectiveQuadrant() == meta.id
    val isHovered = dragState.hoveredQuadrant == meta.id && !isSource

    DisposableEffect(meta.id) {
        onDispose { dragState.dockBounds.remove(meta.id) }
    }

    val bg by animateColorAsState(
        targetValue = if (isHovered) meta.accent.copy(alpha = 0.24f) else LocalShichengAtmosphere.current.tonalPillBg,
        label = "dock_bg_${meta.id}"
    )
    val scale by animateFloatAsState(
        targetValue = if (isHovered) 1.03f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "dock_scale_${meta.id}"
    )

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = bg,
        modifier = modifier
            .height(50.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onGloballyPositioned { coords ->
                dragState.dockBounds[meta.id] = coords.boundsInRoot()
            }
            .testTag("quadrant_dock_cell_${meta.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(meta.accent)
                )
                Text(
                    text = meta.shortTitle,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FloatingDragTaskOverlay(
    task: TaskEntity,
    pointerInRoot: Offset,
    viewportBoundsInRoot: Rect,
    hoveredQuadrant: Int?
) {
    var overlaySize by remember { mutableStateOf(IntSize.Zero) }
    val effQuadrant = task.effectiveQuadrant()
    val targetChanged = hoveredQuadrant != null && hoveredQuadrant != effQuadrant
    val accentColor by animateColorAsState(
        targetValue = when {
            hoveredQuadrant == TaskQuadrant.UNASSIGNED && targetChanged -> MaterialTheme.colorScheme.primary
            targetChanged -> quadrantMetaOf(hoveredQuadrant ?: 0)?.accent ?: MaterialTheme.colorScheme.primary
            else -> quadrantMetaOf(effQuadrant)?.accent ?: MaterialTheme.colorScheme.primary
        },
        label = "drag_ghost_accent"
    )

    val localX = pointerInRoot.x - viewportBoundsInRoot.left
    val localY = pointerInRoot.y - viewportBoundsInRoot.top

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(10f)
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 14.dp,
            tonalElevation = 4.dp,
            modifier = Modifier
                .width(220.dp)
                .onSizeChanged { overlaySize = it }
                .graphicsLayer {
                    val halfW = overlaySize.width / 2f
                    val liftH = overlaySize.height * 0.78f
                    translationX = localX - halfW
                    translationY = localY - liftH
                    scaleX = 1.04f
                    scaleY = 1.04f
                    rotationZ = -1.2f
                }
                .testTag("quadrant_drag_ghost_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(32.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (targetChanged && hoveredQuadrant != null) {
                        Spacer(Modifier.height(3.dp))
                        Surface(
                            shape = CircleShape,
                            color = accentColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = if (hoveredQuadrant == TaskQuadrant.UNASSIGNED) {
                                    "→ 移回未分配"
                                } else {
                                    "→ ${quadrantFullLabel(hoveredQuadrant)}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
