package com.example.ui.tasks

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import com.example.core.DateTimeUtil
import com.example.data.local.*
import com.example.data.repository.SearchResultBundle
import com.example.ui.ShichengViewModel
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.EditorialSurfaceCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.HighlightText
import com.example.ui.components.ShichengMotion
import com.example.ui.components.SimpleInputDialog
import com.example.ui.theme.LocalShichengAtmosphere
import com.example.ui.theme.TonalPillChip
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KanbanScreen(
    vm: ShichengViewModel,
    onBack: () -> Unit,
    onOpenTask: (Long) -> Unit,
    onStartFocusForTask: (com.example.system.TaskFocusLaunchRequest) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val columns by vm.kanbanColumns.collectAsStateWithLifecycle()
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val lists by vm.lists.collectAsStateWithLifecycle()
    val prefs by vm.appPrefs.collectAsStateWithLifecycle()
    val activeTasks = remember(tasks) { tasks.filter { it.status == TaskStatus.TODO && !it.isNote } }

    var showAddCol by remember { mutableStateOf(false) }
    var renamingCol by remember { mutableStateOf<KanbanColumnEntity?>(null) }
    var deletingCol by remember { mutableStateOf<KanbanColumnEntity?>(null) }
    var movingTask by remember { mutableStateOf<TaskEntity?>(null) }
    var quickAddColumnTarget by remember { mutableStateOf<Pair<Long?, String>?>(null) }

    val hScroll = rememberScrollState()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val columnBounds = remember { mutableStateMapOf<String, Rect>() }
    var boardOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var boardWidthPx by remember { mutableFloatStateOf(0f) }
    var draggingTask by remember { mutableStateOf<TaskEntity?>(null) }
    var dragPointerRoot by remember { mutableStateOf(Offset.Zero) }
    var hoveredColumnKey by remember { mutableStateOf<String?>(null) }

    fun resolveHoveredColumn(pointerRoot: Offset): String? {
        columnBounds.entries.firstOrNull { it.value.contains(pointerRoot) }?.let { return it.key }
        // Fallback by horizontal band when finger drifts slightly above/below column
        return columnBounds.entries.firstOrNull { (_, r) ->
            pointerRoot.x in r.left..r.right
        }?.key
    }

    // Auto-scroll horizontally when dragging near viewport edges
    LaunchedEffect(draggingTask) {
        if (draggingTask == null) return@LaunchedEffect
        val edgePx = with(density) { 64.dp.toPx() }
        while (draggingTask != null) {
            val localX = dragPointerRoot.x - boardOriginInRoot.x
            if (boardWidthPx > 0f) {
                if (localX < edgePx && hScroll.value > 0) {
                    hScroll.scrollTo((hScroll.value - 24).coerceAtLeast(0))
                    hoveredColumnKey = resolveHoveredColumn(dragPointerRoot)
                } else if (localX > boardWidthPx - edgePx && hScroll.value < hScroll.maxValue) {
                    hScroll.scrollTo((hScroll.value + 24).coerceAtMost(hScroll.maxValue))
                    hoveredColumnKey = resolveHoveredColumn(dragPointerRoot)
                }
            }
            delay(16L)
        }
    }

    val validColumnIds = remember(columns) { columns.map { it.id }.toSet() }
    val tasksByColumn = remember(activeTasks, validColumnIds) {
        val grouped = HashMap<Long?, MutableList<TaskEntity>>(validColumnIds.size + 2)
        activeTasks.forEach { t ->
            val key = t.kanbanColumnId?.takeIf { it in validColumnIds }
            grouped.getOrPut(key) { mutableListOf() }.add(t)
        }
        grouped
    }
    LaunchedEffect(validColumnIds) {
        val activeKeys = HashSet<String>(validColumnIds.size + 1).apply {
            add("unassigned")
            validColumnIds.forEach { add("col_$it") }
        }
        columnBounds.keys.retainAll(activeKeys)
        if (hoveredColumnKey != null && hoveredColumnKey !in activeKeys) {
            hoveredColumnKey = null
        }
    }

    fun finishDrag() {
        val task = draggingTask
        val targetKey = hoveredColumnKey
        draggingTask = null
        hoveredColumnKey = null
        if (task == null || targetKey == null) return
        val targetColId: Long? = if (targetKey == "unassigned") {
            null
        } else {
            val parsedId = targetKey.removePrefix("col_").toLongOrNull() ?: return
            if (parsedId !in validColumnIds) return
            parsedId
        }
        if (targetColId != task.kanbanColumnId) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            val targetName = if (targetColId == null) "未分列" else columns.firstOrNull { it.id == targetColId }?.name ?: "目标列"
            scope.launch {
                vm.repo.updateTaskKanbanColumn(task.id, targetColId)
                vm.showMessage("已移入「$targetName」")
            }
        }
    }

    fun moveColumnOrder(index: Int, delta: Int) {
        val targetIndex = index + delta
        if (index !in columns.indices || targetIndex !in columns.indices) return
        val reordered = columns.toMutableList()
        val moved = reordered.removeAt(index)
        reordered.add(targetIndex, moved)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch {
            vm.repo.reorderKanbanColumns(reordered.map { it.id })
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text("看板视图") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") } },
                actions = {
                    TextButton(onClick = { showAddCol = true }, modifier = Modifier.testTag("kanban_add_col")) { Text("＋ 新增列") }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .onGloballyPositioned { coords ->
                    boardOriginInRoot = coords.positionInRoot()
                    boardWidthPx = coords.size.width.toFloat()
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .horizontalScroll(hScroll)
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Unassigned column (also catches any tasks referencing a deleted column)
                val unassigned = tasksByColumn[null].orEmpty()
                KanbanColumnCard(
                    title = "未分列（${unassigned.size}）",
                    columnKey = "unassigned",
                    tasks = unassigned,
                    canEditColumn = false,
                    canMoveLeft = false,
                    canMoveRight = false,
                    isDropTarget = draggingTask != null && hoveredColumnKey == "unassigned",
                    draggingTaskId = draggingTask?.id,
                    onBoundsChanged = { rect -> columnBounds["unassigned"] = rect },
                    onQuickAddTask = { quickAddColumnTarget = null to "未分列" },
                    onMoveColumnLeft = {},
                    onMoveColumnRight = {},
                    onRenameColumn = {},
                    onDeleteColumn = {},
                    onCompleteTask = { vm.toggleTaskCompletion(it.id) },
                    onClickTask = onOpenTask,
                    onFocusTask = { t ->
                        onStartFocusForTask(
                            com.example.system.TaskFocusLaunchRequest(
                                taskId = t.id,
                                taskTitle = t.title,
                                mode = com.example.system.TaskFocusLaunchMode.POMODORO
                            )
                        )
                    },
                    onMoveTask = { movingTask = it },
                    onDragStart = { task, rootPos ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        draggingTask = task
                        dragPointerRoot = rootPos
                        hoveredColumnKey = resolveHoveredColumn(rootPos)
                    },
                    onDragMove = { rootPos ->
                        dragPointerRoot = rootPos
                        hoveredColumnKey = resolveHoveredColumn(rootPos)
                    },
                    onDragEnd = { finishDrag() },
                    onDragCancel = {
                        draggingTask = null
                        hoveredColumnKey = null
                    }
                )

                columns.forEachIndexed { idx, col ->
                    key(col.id) {
                        val colKey = "col_${col.id}"
                        DisposableEffect(colKey) {
                            onDispose { columnBounds.remove(colKey) }
                        }
                        val colTasks = tasksByColumn[col.id].orEmpty()
                        KanbanColumnCard(
                            title = "${col.name}（${colTasks.size}）",
                            columnKey = colKey,
                            tasks = colTasks,
                            canEditColumn = true,
                            canMoveLeft = idx > 0,
                            canMoveRight = idx < columns.lastIndex,
                            isDropTarget = draggingTask != null && hoveredColumnKey == colKey,
                            draggingTaskId = draggingTask?.id,
                            onBoundsChanged = { rect -> columnBounds[colKey] = rect },
                            onQuickAddTask = { quickAddColumnTarget = col.id to col.name },
                            onMoveColumnLeft = { moveColumnOrder(idx, -1) },
                            onMoveColumnRight = { moveColumnOrder(idx, +1) },
                            onRenameColumn = { renamingCol = col },
                            onDeleteColumn = { deletingCol = col },
                            onCompleteTask = { vm.toggleTaskCompletion(it.id) },
                            onClickTask = onOpenTask,
                            onFocusTask = { t ->
                                onStartFocusForTask(
                                    com.example.system.TaskFocusLaunchRequest(
                                        taskId = t.id,
                                        taskTitle = t.title,
                                        mode = com.example.system.TaskFocusLaunchMode.POMODORO
                                    )
                                )
                            },
                            onMoveTask = { movingTask = it },
                            onDragStart = { task, rootPos ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                draggingTask = task
                                dragPointerRoot = rootPos
                                hoveredColumnKey = resolveHoveredColumn(rootPos)
                            },
                            onDragMove = { rootPos ->
                                dragPointerRoot = rootPos
                                hoveredColumnKey = resolveHoveredColumn(rootPos)
                            },
                            onDragEnd = { finishDrag() },
                            onDragCancel = {
                                draggingTask = null
                                hoveredColumnKey = null
                            }
                        )
                    }
                }
            }

            // Floating ghost card following finger during cross-column drag
            draggingTask?.let { task ->
                val ghostWidthPx = with(density) { 256.dp.toPx() }
                val ghostX = (dragPointerRoot.x - boardOriginInRoot.x - ghostWidthPx / 2f).roundToInt()
                val ghostY = (dragPointerRoot.y - boardOriginInRoot.y - with(density) { 36.dp.toPx() }).roundToInt()
                val accent = kanbanQuadrantAccent(task.effectiveQuadrant())
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shadowElevation = 10.dp,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .offset { IntOffset(ghostX, ghostY) }
                        .width(256.dp)
                        .zIndex(20f)
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(28.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(accent)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = task.title.ifBlank { "(无标题)" },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val targetLabel = when (val k = hoveredColumnKey) {
                                null -> "拖动到目标列松手"
                                "unassigned" -> "松手移入：未分列"
                                else -> {
                                    val cId = k.removePrefix("col_").toLongOrNull()
                                    val cName = columns.firstOrNull { it.id == cId }?.name
                                    if (cName != null) "松手移入：$cName" else "拖动到目标列松手"
                                }
                            }
                            Text(
                                text = targetLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }

    quickAddColumnTarget?.let { (colId, colName) ->
        SimpleInputDialog(
            title = "在「$colName」新建任务",
            label = "任务标题",
            placeholder = "输入后回车保存",
            onDismiss = { quickAddColumnTarget = null },
            onConfirm = { title ->
                quickAddColumnTarget = null
                scope.launch {
                    val defaultListId = prefs.defaultListId.takeIf { id -> id > 0L && lists.any { it.id == id && !it.isDefault } }
                    val defaultDue = vm.defaultDueForNewTask(prefs)
                    val defaultQuad = TaskQuadrant.fromPriority(prefs.defaultPriority)
                    val defaultReminders = if (defaultDue != null && prefs.defaultReminderOffsetMinutes >= 0) {
                        listOf(TaskReminderEntity(taskId = 0, offsetMinutes = prefs.defaultReminderOffsetMinutes))
                    } else {
                        emptyList()
                    }
                    val newId = vm.repo.saveTask(
                        TaskEntity(
                            title = title.trim(),
                            listId = defaultListId,
                            dueAt = defaultDue,
                            priority = TaskQuadrant.toPriority(defaultQuad),
                            quadrant = defaultQuad,
                            kanbanColumnId = colId
                        ),
                        reminders = defaultReminders
                    )
                    if (newId > 0) vm.showMessage("已添加到「$colName」")
                }
            }
        )
    }

    if (showAddCol) {
        SimpleInputDialog(
            title = "新增看板列",
            label = "列名称",
            onDismiss = { showAddCol = false },
            onConfirm = { name ->
                showAddCol = false
                scope.launch { vm.repo.createKanbanColumn(name) }
            }
        )
    }

    renamingCol?.let { col ->
        SimpleInputDialog(
            title = "重命名列",
            label = "新名称",
            initialValue = col.name,
            onDismiss = { renamingCol = null },
            onConfirm = { name ->
                renamingCol = null
                scope.launch { vm.repo.renameKanbanColumn(col, name) }
            }
        )
    }

    deletingCol?.let { col ->
        ConfirmDialog(
            title = "删除列「${col.name}」",
            message = "删除后该列中的卡片将自动归回「未分列」，不会删除任务。",
            confirmText = "删除",
            isDestructive = true,
            onDismiss = { deletingCol = null },
            onConfirm = {
                deletingCol = null
                scope.launch { vm.repo.deleteKanbanColumn(col.id) }
            }
        )
    }

    movingTask?.let { t ->
        AlertDialog(
            onDismissRequest = { movingTask = null },
            title = { Text("移动卡片到列") },
            text = {
                Column {
                    TextButton(onClick = {
                        movingTask = null
                        scope.launch { vm.repo.updateTaskKanbanColumn(t.id, null) }
                    }, modifier = Modifier.fillMaxWidth()) { Text("未分列") }
                    columns.forEach { col ->
                        TextButton(onClick = {
                            movingTask = null
                            scope.launch { vm.repo.updateTaskKanbanColumn(t.id, col.id) }
                        }, modifier = Modifier.fillMaxWidth()) { Text(col.name) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { movingTask = null }) { Text("关闭") } }
        )
    }
}

private fun kanbanQuadrantAccent(quadrant: Int): Color = when (quadrant) {
    TaskQuadrant.URGENT_IMPORTANT -> Color(0xFFE53935)
    TaskQuadrant.IMPORTANT -> Color(0xFF1E88E5)
    TaskQuadrant.URGENT -> Color(0xFFFB8C00)
    TaskQuadrant.NORMAL -> Color(0xFF43A047)
    else -> Color(0xFF90A4AE)
}

@Composable
private fun KanbanColumnCard(
    title: String,
    columnKey: String,
    tasks: List<TaskEntity>,
    canEditColumn: Boolean,
    canMoveLeft: Boolean,
    canMoveRight: Boolean,
    isDropTarget: Boolean,
    draggingTaskId: Long?,
    onBoundsChanged: (Rect) -> Unit,
    onQuickAddTask: () -> Unit,
    onMoveColumnLeft: () -> Unit,
    onMoveColumnRight: () -> Unit,
    onRenameColumn: () -> Unit,
    onDeleteColumn: () -> Unit,
    onCompleteTask: (TaskEntity) -> Unit,
    onClickTask: (Long) -> Unit,
    onFocusTask: (TaskEntity) -> Unit,
    onMoveTask: (TaskEntity) -> Unit,
    onDragStart: (TaskEntity, Offset) -> Unit,
    onDragMove: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit
) {
    var showColumnMenu by remember { mutableStateOf(false) }
    val baseSurface = LocalShichengAtmosphere.current.cardSurface
    val containerColor = if (isDropTarget) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
    } else {
        baseSurface
    }
    val borderStroke = if (isDropTarget) {
        BorderStroke(1.8.dp, MaterialTheme.colorScheme.primary)
    } else {
        null
    }

    Surface(
        modifier = Modifier
            .width(284.dp)
            .fillMaxHeight()
            .onGloballyPositioned { coords -> onBoundsChanged(coords.boundsInRoot()) }
            .testTag("kanban_col_$columnKey"),
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        border = borderStroke
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onQuickAddTask,
                        modifier = Modifier.testTag("kanban_quick_add_$columnKey")
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = "在该列新建任务",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (canEditColumn) {
                        Box {
                            IconButton(
                                onClick = { showColumnMenu = true },
                                modifier = Modifier.testTag("kanban_col_menu_$columnKey")
                            ) {
                                Icon(Icons.Default.MoreVert, contentDescription = "列操作", modifier = Modifier.size(18.dp))
                            }
                            DropdownMenu(expanded = showColumnMenu, onDismissRequest = { showColumnMenu = false }) {
                                if (canMoveLeft) {
                                    DropdownMenuItem(
                                        text = { Text("向左移动") },
                                        leadingIcon = { Icon(Icons.Default.ChevronLeft, contentDescription = null) },
                                        onClick = {
                                            showColumnMenu = false
                                            onMoveColumnLeft()
                                        }
                                    )
                                }
                                if (canMoveRight) {
                                    DropdownMenuItem(
                                        text = { Text("向右移动") },
                                        leadingIcon = { Icon(Icons.Default.ChevronRight, contentDescription = null) },
                                        onClick = {
                                            showColumnMenu = false
                                            onMoveColumnRight()
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("重命名列") },
                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                    onClick = {
                                        showColumnMenu = false
                                        onRenameColumn()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("删除列", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        showColumnMenu = false
                                        onDeleteColumn()
                                    }
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(tasks, key = { it.id }) { task ->
                    var cardOriginInRoot by remember { mutableStateOf(Offset.Zero) }
                    val isDraggingThis = draggingTaskId == task.id
                    val effQuad = task.effectiveQuadrant()
                    val quadColor = kanbanQuadrantAccent(effQuad)
                    val quadLabel = TaskQuadrant.label(effQuad)

                    EditorialSurfaceCard(
                        onClick = { onClickTask(task.id) },
                        cornerRadius = 16.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (isDraggingThis) 0.28f else 1f)
                            .onGloballyPositioned { coords -> cardOriginInRoot = coords.positionInRoot() }
                            .pointerInput(task.id) {
                                var currentRootPos = Offset.Zero
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { localOffset ->
                                        currentRootPos = cardOriginInRoot + localOffset
                                        onDragStart(task, currentRootPos)
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        currentRootPos += dragAmount
                                        onDragMove(currentRootPos)
                                    },
                                    onDragEnd = { onDragEnd() },
                                    onDragCancel = { onDragCancel() }
                                )
                            }
                            .testTag("kanban_card_${task.id}")
                    ) {
                        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .fillMaxHeight()
                                    .background(quadColor.copy(alpha = if (effQuad == TaskQuadrant.UNASSIGNED) 0.35f else 0.9f))
                            )
                            Column(modifier = Modifier.weight(1f).padding(start = 8.dp, end = 10.dp, top = 10.dp, bottom = 8.dp)) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    IconButton(
                                        onClick = { onCompleteTask(task) },
                                        modifier = Modifier
                                            .testTag("kanban_complete_task_${task.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.RadioButtonUnchecked,
                                            contentDescription = "标记任务完成",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    Text(
                                        task.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f).padding(top = 5.dp)
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(start = 36.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        if (effQuad != TaskQuadrant.UNASSIGNED) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = quadColor.copy(alpha = 0.14f)
                                            ) {
                                                Text(
                                                    text = quadLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = quadColor,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            task.dueAt?.let { DateTimeUtil.formatTaskDue(it, task.isAllDay) } ?: "无截止",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(
                                            onClick = { onFocusTask(task) },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                            modifier = Modifier.testTag("kanban_focus_task_${task.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(Modifier.width(2.dp))
                                            Text("专注", style = MaterialTheme.typography.labelSmall)
                                        }
                                        TextButton(
                                            onClick = { onMoveTask(task) },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                        ) {
                                            Text("移动", style = MaterialTheme.typography.labelSmall)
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


@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TemplatesScreen(
    vm: ShichengViewModel,
    onBack: () -> Unit,
    onCreatedTask: (Long) -> Unit
) {
    val scope = rememberCoroutineScope()
    val templates by vm.templates.collectAsStateWithLifecycle()
    val lists by vm.lists.collectAsStateWithLifecycle()
    val tags by vm.tags.collectAsStateWithLifecycle()
    val listNameById = remember(lists) { lists.associate { it.id to it.name } }

    var showCreateSheet by remember { mutableStateOf(false) }
    var editingTemplate by remember { mutableStateOf<TaskTemplateEntity?>(null) }
    var deletingTemplate by remember { mutableStateOf<TaskTemplateEntity?>(null) }
    var applyingTemplateId by remember { mutableStateOf<Long?>(null) }

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                title = { Text("任务模板") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(
                        onClick = { showCreateSheet = true },
                        modifier = Modifier.testTag("templates_add_new")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("新建模板")
                    }
                }
            )
        }
    ) { innerPadding ->
        if (templates.isEmpty()) {
            EmptyStateView(
                icon = Icons.Default.ContentCopy,
                title = "暂无任务模板",
                subtitle = "把重复执行的流程、检查清单保存为模板，一键套用更省心",
                actionLabel = "新建任务模板",
                onAction = { showCreateSheet = true },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(templates, key = { it.id }) { tpl ->
                    val subtaskCount = remember(tpl.subtasksJson) { parseTemplateSubtasks(tpl.subtasksJson).size }
                    val reminderCount = remember(tpl.remindersJson) { countTemplateReminders(tpl.remindersJson) }
                    val dueBadge = remember(tpl.hasDueTime, tpl.isAllDay, tpl.defaultTimeHm) {
                        when {
                            !tpl.hasDueTime -> "无截止"
                            tpl.isAllDay -> "全天"
                            !tpl.defaultTimeHm.isNullOrBlank() -> tpl.defaultTimeHm
                            else -> "09:00"
                        }
                    }
                    val listLabel = tpl.listId?.let { listNameById[it] } ?: "收集箱"
                    val tagNames = remember(tpl.tagsCsv) {
                        com.example.data.repository.ShichengRepository.parseTagNames(tpl.tagsCsv)
                    }

                    EditorialSurfaceCard(
                        onClick = { editingTemplate = tpl },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("template_card_${tpl.id}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tpl.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "默认标题：${tpl.title}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                FilledTonalButton(
                                    enabled = applyingTemplateId == null,
                                    onClick = {
                                        if (applyingTemplateId != null) return@FilledTonalButton
                                        applyingTemplateId = tpl.id
                                        scope.launch {
                                            try {
                                                vm.repo.createTaskFromTemplate(tpl.id)
                                                    .onSuccess { newId ->
                                                        vm.showMessage("已由模板「${tpl.name}」创建任务")
                                                        onCreatedTask(newId)
                                                    }
                                                    .onFailure { vm.showMessage(it.message ?: "创建失败") }
                                            } finally {
                                                applyingTemplateId = null
                                            }
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("template_apply_${tpl.id}")
                                ) { Text(if (applyingTemplateId == tpl.id) "创建中…" else "套用") }
                                IconButton(
                                    onClick = { editingTemplate = tpl },
                                    modifier = Modifier.testTag("template_edit_${tpl.id}")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "编辑模板")
                                }
                                IconButton(
                                    onClick = { deletingTemplate = tpl },
                                    modifier = Modifier.testTag("template_delete_${tpl.id}")
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "删除模板")
                                }
                            }

                            if (tpl.content.isNotBlank()) {
                                Text(
                                    text = tpl.content,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                TemplateMetaBadge(text = listLabel)
                                TemplateMetaBadge(text = dueBadge)
                                if (tpl.priority != TaskPriority.NONE) {
                                    TemplateMetaBadge(
                                        text = "${TaskPriority.label(tpl.priority)}优先",
                                        highlighted = tpl.priority == TaskPriority.HIGH
                                    )
                                }
                                if (subtaskCount > 0) {
                                    TemplateMetaBadge(text = "$subtaskCount 项子任务")
                                }
                                if (reminderCount > 0) {
                                    TemplateMetaBadge(text = "$reminderCount 个提醒")
                                }
                                tagNames.take(3).forEach { tag ->
                                    TemplateMetaBadge(text = "#$tag")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateSheet || editingTemplate != null) {
        val target = editingTemplate
        TemplateEditorSheet(
            initial = target,
            lists = lists,
            tags = tags,
            onDismiss = {
                showCreateSheet = false
                editingTemplate = null
            },
            onSave = { updated ->
                val wasEditing = target != null
                showCreateSheet = false
                editingTemplate = null
                scope.launch {
                    vm.repo.saveTemplate(updated)
                        .onSuccess {
                            vm.showMessage(if (wasEditing) "已更新模板「${updated.name}」" else "已创建模板「${updated.name}」")
                        }
                        .onFailure { vm.showMessage(it.message ?: "保存模板失败") }
                }
            }
        )
    }

    deletingTemplate?.let { tpl ->
        ConfirmDialog(
            title = "删除任务模板？",
            message = "确定永久删除模板「${tpl.name}」？已使用该模板创建的任务不受影响。",
            confirmText = "删除",
            isDestructive = true,
            onDismiss = { deletingTemplate = null },
            onConfirm = {
                deletingTemplate = null
                scope.launch {
                    vm.repo.deleteTemplate(tpl.id)
                    vm.showMessage("已删除模板「${tpl.name}」")
                }
            }
        )
    }
}

@Composable
private fun TemplateMetaBadge(
    text: String,
    highlighted: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (highlighted) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (highlighted) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

/**
 * Global Search Screen (F-11):
 * - 220ms debounce
 * - Scope tabs: 全部 / 任务 / 日程 / 习惯 / 倒计时 / 课程
 * - Subtask hit matching + inline preview
 * - Status filter (全部状态 / 仅未完成 / 仅子任务命中)
 * - Deduplicated history (max 20) & keyword highlighting
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    vm: ShichengViewModel,
    onBack: () -> Unit,
    onOpenTask: (Long) -> Unit,
    onOpenSubtask: (Long) -> Unit = {},
    onOpenEvent: (Long) -> Unit,
    onOpenHabit: (Long) -> Unit,
    onOpenCountdown: (Long) -> Unit,
    onOpenCourse: (Long) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val history by vm.searchHistory.collectAsStateWithLifecycle()
    val today by vm.currentDate.collectAsStateWithLifecycle()
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val haptic = LocalHapticFeedback.current

    var query by rememberSaveable { mutableStateOf("") }
    var activeScope by rememberSaveable { mutableIntStateOf(0) } // 0=all,1=tasks,2=events,3=habits,4=countdowns,5=courses
    var onlyIncompleteTasks by rememberSaveable { mutableStateOf(false) }
    var onlySubtaskHits by rememberSaveable { mutableStateOf(false) }
    var results by remember { mutableStateOf(SearchResultBundle()) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var resumeRefreshNonce by remember { mutableIntStateOf(0) }
    var hasPausedOnce by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> hasPausedOnce = true
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
                    if (hasPausedOnce) {
                        resumeRefreshNonce++
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        delay(80L)
        runCatching { focusRequester.requestFocus() }
    }

    val trimmedQuery = query.trim()
    LaunchedEffect(trimmedQuery) {
        if (trimmedQuery.isEmpty()) {
            results = SearchResultBundle()
            onlySubtaskHits = false
            return@LaunchedEffect
        }
        delay(220L)
        results = vm.performSearch(trimmedQuery, recordHistory = false)
    }
    LaunchedEffect(resumeRefreshNonce) {
        if (resumeRefreshNonce > 0 && trimmedQuery.isNotEmpty()) {
            results = vm.performSearch(trimmedQuery, recordHistory = false)
        }
    }

    val filteredTasks = remember(results, onlyIncompleteTasks, onlySubtaskHits) {
        results.tasks.filter { task ->
            val passStatus = !onlyIncompleteTasks || task.status == TaskStatus.TODO
            val passSubtask = !onlySubtaskHits || results.matchedSubtasksByTaskId[task.id].orEmpty().isNotEmpty()
            passStatus && passSubtask
        }
    }
    val subtaskHitTaskCount = remember(results, onlyIncompleteTasks) {
        results.tasks.count { task ->
            (!onlyIncompleteTasks || task.status == TaskStatus.TODO) &&
                results.matchedSubtasksByTaskId[task.id].orEmpty().isNotEmpty()
        }
    }
    val evaluatedCountdowns = remember(results.countdowns, today) {
        com.example.core.CountdownEngine.sortCountdowns(results.countdowns, today)
    }
    val filteredTotalCount = remember(filteredTasks, results) {
        filteredTasks.size + results.events.size + results.habits.size + results.countdowns.size + results.courses.size
    }

    val atmosphere = LocalShichengAtmosphere.current
    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = {
            TopAppBar(
                expandedHeight = 56.dp,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                title = {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = atmosphere.cardSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 8.dp)
                            .height(40.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (query.isEmpty()) {
                                    Text(
                                        "搜索任务、子任务、日程、习惯、课程…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = query,
                                    onValueChange = { query = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(
                                        onSearch = {
                                            vm.recordSearchHistory(query)
                                            keyboardController?.hide()
                                            focusManager.clearFocus()
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(focusRequester)
                                        .testTag("global_search_input")
                                )
                            }
                            if (query.isNotEmpty()) {
                                IconButton(
                                    onClick = { query = "" }
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "清空搜索",
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
                }
            )
        }
    ) { innerPadding ->
        AnimatedContent(
            targetState = query.trim().isEmpty(),
            transitionSpec = { ShichengMotion.sharedAxisY(forward = !targetState, slideFraction = 0.08f) },
            label = "search_mode_transition",
            modifier = Modifier.fillMaxSize().padding(innerPadding)
        ) { isQueryEmpty ->
            if (isQueryEmpty) {
                Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("最近搜索", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        if (history.isNotEmpty()) {
                            TextButton(onClick = { scope.launch { vm.repo.clearSearchHistory() } }) { Text("清空历史") }
                        }
                    }
                    if (history.isEmpty()) {
                        Text("暂无搜索记录", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            history.forEach { h ->
                                InputChip(
                                    selected = false,
                                    onClick = {
                                        query = h.keyword
                                        vm.recordSearchHistory(h.keyword)
                                        keyboardController?.hide()
                                        focusManager.clearFocus()
                                    },
                                    label = {
                                        Text(
                                            text = h.keyword,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "删除历史记录「${h.keyword}」",
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .clickable {
                                                    scope.launch { vm.repo.deleteSearchHistory(h.id) }
                                                }
                                                .testTag("search_history_delete_${h.id}")
                                        )
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    border = null,
                                    colors = InputChipDefaults.inputChipColors(
                                        containerColor = atmosphere.cardSurface,
                                        labelColor = MaterialTheme.colorScheme.onSurface,
                                        trailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("search_history_chip_${h.id}")
                                )
                            }
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            0 to "全部 ($filteredTotalCount)",
                            1 to "任务 (${filteredTasks.size})",
                            2 to "日程 (${results.events.size})",
                            3 to "习惯 (${results.habits.size})",
                            4 to "倒计时 (${results.countdowns.size})",
                            5 to "课程 (${results.courses.size})"
                        ).forEach { (idx, label) ->
                            TonalPillChip(
                                label = label,
                                selected = activeScope == idx,
                                onClick = { activeScope = idx }
                            )
                        }
                    }

                    if (activeScope == 0 || activeScope == 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = !onlyIncompleteTasks,
                                onClick = { onlyIncompleteTasks = false },
                                label = { Text("全部状态", style = MaterialTheme.typography.labelMedium) },
                                modifier = Modifier.testTag("search_filter_all_status")
                            )
                            FilterChip(
                                selected = onlyIncompleteTasks,
                                onClick = { onlyIncompleteTasks = !onlyIncompleteTasks },
                                label = { Text("仅未完成", style = MaterialTheme.typography.labelMedium) },
                                leadingIcon = if (onlyIncompleteTasks) {
                                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                modifier = Modifier.testTag("search_filter_only_todo")
                            )
                            if (subtaskHitTaskCount > 0 || onlySubtaskHits) {
                                FilterChip(
                                    selected = onlySubtaskHits,
                                    onClick = { onlySubtaskHits = !onlySubtaskHits },
                                    label = { Text("子任务命中 ($subtaskHitTaskCount)", style = MaterialTheme.typography.labelMedium) },
                                    leadingIcon = {
                                        Icon(Icons.Default.Checklist, contentDescription = null, modifier = Modifier.size(16.dp))
                                    },
                                    modifier = Modifier.testTag("search_filter_subtask_hits")
                                )
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = activeScope,
                        transitionSpec = { ShichengMotion.sharedAxisX(forward = targetState >= initialState) },
                        label = "search_scope_transition",
                        modifier = Modifier.weight(1f)
                    ) { scopeTab ->
                        val tabEmpty = when (scopeTab) {
                            1 -> filteredTasks.isEmpty()
                            2 -> results.events.isEmpty()
                            3 -> results.habits.isEmpty()
                            4 -> results.countdowns.isEmpty()
                            5 -> results.courses.isEmpty()
                            else -> filteredTotalCount == 0
                        }
                        if (tabEmpty) {
                            EmptyStateView(
                                icon = Icons.Default.SearchOff,
                                title = "未找到「$query」相关结果",
                                subtitle = if (onlyIncompleteTasks || onlySubtaskHits) "试试切换筛选条件或更换关键词" else "",
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (scopeTab == 0 || scopeTab == 1) {
                                    items(filteredTasks, key = { "t_${it.id}" }) { t ->
                                        val matchedSubs = results.matchedSubtasksByTaskId[t.id].orEmpty()
                                        val matchedTagHit = remember(t.tagsCsv, query) {
                                            val qLower = query.trim().lowercase()
                                            qLower.isNotEmpty() && t.tagsCsv.lowercase().contains(qLower)
                                        }
                                        EditorialSurfaceCard(
                                            onClick = {
                                                vm.recordSearchHistory(query)
                                                onOpenTask(t.id)
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        if (t.isNote) "笔记" else "任务",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    val effPriority = t.effectivePriority()
                                                    if (effPriority != TaskPriority.NONE) {
                                                        Surface(
                                                            shape = RoundedCornerShape(6.dp),
                                                            color = if (effPriority == TaskPriority.HIGH) {
                                                                MaterialTheme.colorScheme.errorContainer
                                                            } else {
                                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                                            }
                                                        ) {
                                                            Text(
                                                                "${TaskPriority.label(effPriority)}优先",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = if (effPriority == TaskPriority.HIGH) {
                                                                    MaterialTheme.colorScheme.onErrorContainer
                                                                } else {
                                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                                },
                                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                            )
                                                        }
                                                    }
                                                    if (t.status == TaskStatus.DONE) {
                                                        Surface(
                                                            shape = RoundedCornerShape(6.dp),
                                                            color = MaterialTheme.colorScheme.secondaryContainer
                                                        ) {
                                                            Text(
                                                                "已完成",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                            )
                                                        }
                                                    } else if (t.status == TaskStatus.ARCHIVED) {
                                                        Surface(
                                                            shape = RoundedCornerShape(6.dp),
                                                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                                                        ) {
                                                            Text(
                                                                "已归档",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                                HighlightText(text = t.title, keyword = query)
                                                if (t.content.isNotBlank()) {
                                                    HighlightText(text = t.content.take(80), keyword = query, style = MaterialTheme.typography.bodySmall)
                                                }
                                                if (matchedTagHit) {
                                                    HighlightText(
                                                        text = "标签：${t.tagsCsv}",
                                                        keyword = query,
                                                        style = MaterialTheme.typography.labelSmall
                                                    )
                                                }
                                                if (matchedSubs.isNotEmpty()) {
                                                    Surface(
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(top = 2.dp)
                                                    ) {
                                                        Column(
                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            matchedSubs.take(2).forEach { sub ->
                                                                Row(
                                                                    modifier = Modifier
                                                                        .fillMaxWidth()
                                                                        .clip(RoundedCornerShape(8.dp))
                                                                        .clickable {
                                                                            vm.recordSearchHistory(query)
                                                                            onOpenSubtask(sub.id)
                                                                        }
                                                                        .padding(vertical = 3.dp, horizontal = 2.dp)
                                                                        .testTag("search_subtask_row_${sub.id}"),
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                                ) {
                                                                    val isArchivedParent = t.status == TaskStatus.ARCHIVED
                                                                    Box(
                                                                        modifier = Modifier
                                                                            .minimumInteractiveComponentSize()
                                                                            .size(28.dp)
                                                                            .clip(CircleShape)
                                                                            .clickable {
                                                                                if (isArchivedParent) {
                                                                                    vm.showMessage("该任务已归档，请先恢复后再操作子任务")
                                                                                    return@clickable
                                                                                }
                                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                                val targetDone = !sub.isDone
                                                                                if (targetDone && !vm.checkTaskUnlockedOrPrompt(com.example.core.FocusGoalFilter.encodeSubtaskFocusId(sub.id), "完成此子任务")) {
                                                                                    return@clickable
                                                                                }
                                                                                val toggled = sub.copy(isDone = targetDone)
                                                                                scope.launch {
                                                                                    val msg = vm.repo.updateSubtask(toggled)
                                                                                    if (trimmedQuery.isNotEmpty()) {
                                                                                        results = vm.performSearch(trimmedQuery, recordHistory = false)
                                                                                    }
                                                                                    if (msg != null) vm.showMessage(msg)
                                                                                }
                                                                            }
                                                                            .testTag("search_subtask_toggle_${sub.id}"),
                                                                        contentAlignment = Alignment.Center
                                                                    ) {
                                                                        Icon(
                                                                            imageVector = if (sub.isDone) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                                                            contentDescription = if (sub.isDone) "标为未完成" else "标为已完成",
                                                                            tint = (if (sub.isDone) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary)
                                                                                .copy(alpha = if (isArchivedParent) 0.4f else 1f),
                                                                            modifier = Modifier.size(16.dp)
                                                                        )
                                                                    }
                                                                    Box(modifier = Modifier.weight(1f)) {
                                                                        HighlightText(
                                                                            text = sub.title,
                                                                            keyword = query,
                                                                            style = MaterialTheme.typography.bodySmall
                                                                        )
                                                                    }
                                                                    Icon(
                                                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                                        contentDescription = "编辑子任务",
                                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                                                        modifier = Modifier.size(16.dp)
                                                                    )
                                                                }
                                                            }
                                                            if (matchedSubs.size > 2) {
                                                                Text(
                                                                    text = "另有 ${matchedSubs.size - 2} 项子任务命中",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                if (scopeTab == 0 || scopeTab == 2) {
                                    items(results.events, key = { "e_${it.id}" }) { e ->
                                        EditorialSurfaceCard(
                                            onClick = {
                                                vm.recordSearchHistory(query)
                                                onOpenEvent(e.id)
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text("日程 · ${DateTimeUtil.formatTaskDue(e.startTime, e.isAllDay)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                                HighlightText(text = e.title, keyword = query)
                                                if (e.location.isNotBlank()) {
                                                    HighlightText(text = e.location, keyword = query, style = MaterialTheme.typography.bodySmall)
                                                }
                                            }
                                        }
                                    }
                                }
                                if (scopeTab == 0 || scopeTab == 3) {
                                    items(results.habits, key = { "h_${it.id}" }) { h ->
                                        EditorialSurfaceCard(
                                            onClick = {
                                                vm.recordSearchHistory(query)
                                                onOpenHabit(h.id)
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text("习惯", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                                                HighlightText(text = "${h.icon} ${h.name}", keyword = query)
                                            }
                                        }
                                    }
                                }
                                if (scopeTab == 0 || scopeTab == 4) {
                                    items(evaluatedCountdowns, key = { "c_${it.first.id}" }) { (c, info) ->
                                        val dateDesc = listOfNotNull(
                                            info.lunarLabel,
                                            info.nextSolarDate.toIsoString(),
                                            when {
                                                info.daysRemaining > 0 -> "还有 ${info.daysRemaining} 天"
                                                info.daysRemaining == 0 -> "就是今天"
                                                else -> "已过 ${-info.daysRemaining} 天"
                                            }
                                        ).joinToString(" · ")
                                        EditorialSurfaceCard(
                                            onClick = {
                                                vm.recordSearchHistory(query)
                                                onOpenCountdown(c.id)
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text("倒计时 · $dateDesc", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                                HighlightText(text = "${c.icon} ${c.name}", keyword = query)
                                            }
                                        }
                                    }
                                }
                                if (scopeTab == 0 || scopeTab == 5) {
                                    items(results.courses, key = { "course_${it.id}" }) { course ->
                                        EditorialSurfaceCard(
                                            onClick = {
                                                vm.recordSearchHistory(query)
                                                onOpenCourse(course.id)
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text(
                                                    "课程 · ${DateTimeUtil.weekdayFullCn(course.dayOfWeek)} 第${course.startPeriod}-${course.endPeriod}节",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.secondary
                                                )
                                                HighlightText(text = course.name, keyword = query)
                                                val meta = listOfNotNull(
                                                    course.teacher.takeIf { it.isNotBlank() }?.let { "教师：$it" },
                                                    course.location.takeIf { it.isNotBlank() }?.let { "地点：$it" }
                                                ).joinToString(" · ")
                                                if (meta.isNotBlank()) {
                                                    HighlightText(text = meta, keyword = query, style = MaterialTheme.typography.bodySmall)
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
}
