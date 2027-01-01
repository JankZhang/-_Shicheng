package com.example.ui.tasks

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.*
import com.example.data.repository.ShichengRepository
import com.example.ui.ShichengViewModel
import com.example.ui.components.ColorDotPickerRow
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.EditorialSurfaceCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SimpleInputDialog
import com.example.ui.theme.LocalShichengAtmosphere
import com.example.ui.theme.PresetSixColors
import com.example.ui.theme.shichengTonalFilterChipColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private sealed interface ListDragPayload {
    data class ListItem(val list: TaskListEntity) : ListDragPayload
    data class GroupItem(val group: TaskListGroupEntity) : ListDragPayload
}

private class ListManageDragState {
    var payload by mutableStateOf<ListDragPayload?>(null)
    var pointerInRoot by mutableStateOf(Offset.Zero)
    var overlayOriginInRoot by mutableStateOf(Offset.Zero)
    val groupBounds = mutableStateMapOf<Long, Rect>()
    var unassignedBounds by mutableStateOf<Rect?>(null)

    // For list-to-group drag
    var hoveredGroupId by mutableStateOf<Long?>(null)
    var hoveringUnassigned by mutableStateOf(false)

    // For group-to-group reorder drag
    var hoveredReorderGroupId by mutableStateOf<Long?>(null)
    var reorderInsertAfter by mutableStateOf(false)

    val isDragging: Boolean get() = payload != null

    fun startDrag(item: ListDragPayload, startPointerInRoot: Offset) {
        payload = item
        pointerInRoot = startPointerInRoot
        resolveHover(startPointerInRoot)
    }

    fun updateDrag(delta: Offset): Boolean {
        val prevGroup = hoveredGroupId
        val prevUnassigned = hoveringUnassigned
        val prevReorder = hoveredReorderGroupId
        val prevAfter = reorderInsertAfter
        pointerInRoot += delta
        resolveHover(pointerInRoot)
        return prevGroup != hoveredGroupId ||
            prevUnassigned != hoveringUnassigned ||
            prevReorder != hoveredReorderGroupId ||
            prevAfter != reorderInsertAfter
    }

    private fun resolveHover(point: Offset) {
        when (val active = payload) {
            is ListDragPayload.ListItem -> {
                hoveredReorderGroupId = null
                val hitGroup = groupBounds.entries.firstOrNull { (_, rect) -> rect.contains(point) }?.key
                if (hitGroup != null) {
                    hoveredGroupId = hitGroup
                    hoveringUnassigned = false
                } else {
                    hoveredGroupId = null
                    val uRect = unassignedBounds
                    hoveringUnassigned = active.list.groupId != null && uRect != null &&
                        (uRect.contains(point) || point.y >= uRect.top - 12f)
                }
            }
            is ListDragPayload.GroupItem -> {
                hoveredGroupId = null
                hoveringUnassigned = false
                val hit = groupBounds.entries.firstOrNull { (id, rect) ->
                    id != active.group.id && rect.contains(point)
                }
                if (hit != null) {
                    hoveredReorderGroupId = hit.key
                    reorderInsertAfter = point.y >= hit.value.center.y
                } else {
                    hoveredReorderGroupId = null
                }
            }
            null -> {
                hoveredGroupId = null
                hoveringUnassigned = false
                hoveredReorderGroupId = null
            }
        }
    }

    fun clear() {
        payload = null
        hoveredGroupId = null
        hoveringUnassigned = false
        hoveredReorderGroupId = null
        reorderInsertAfter = false
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListManageScreen(
    vm: ShichengViewModel,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val lists by vm.lists.collectAsStateWithLifecycle()
    val groups by vm.listGroups.collectAsStateWithLifecycle()
    val allSections by vm.sections.collectAsStateWithLifecycle()
    val tasks by vm.tasks.collectAsStateWithLifecycle()

    var showCreateList by remember { mutableStateOf(false) }
    var showCreateGroup by remember { mutableStateOf(false) }
    var editingListId by remember { mutableStateOf<Long?>(null) }
    var deletingList by remember { mutableStateOf<TaskListEntity?>(null) }
    var editingGroup by remember { mutableStateOf<TaskListGroupEntity?>(null) }
    var renamingGroup by remember { mutableStateOf<TaskListGroupEntity?>(null) }
    var deletingGroup by remember { mutableStateOf<TaskListGroupEntity?>(null) }
    var expandedGroupIds by remember { mutableStateOf(setOf<Long>()) }

    val dragState = remember { ListManageDragState() }
    val userLists = remember(lists) { lists.filter { !it.isDefault } }
    val validGroupIds = remember(groups) { groups.map { it.id }.toSet() }
    val groupedListsMap = remember(userLists, validGroupIds) {
        userLists.filter { it.groupId != null && it.groupId in validGroupIds }.groupBy { it.groupId!! }
    }
    val unassignedLists = remember(userLists, validGroupIds) {
        userLists.filter { it.groupId == null || it.groupId !in validGroupIds }
    }
    val activeTodoCountByList = remember(tasks) {
        tasks.filter { it.status == TaskStatus.TODO && !it.isNote }
            .groupingBy { it.listId }
            .eachCount()
    }
    val editingList = remember(editingListId, userLists) {
        editingListId?.let { id -> userLists.firstOrNull { it.id == id } }
    }

    val latestGroups by rememberUpdatedState(groups)

    LaunchedEffect(validGroupIds) {
        dragState.groupBounds.keys.retainAll(validGroupIds)
        if (dragState.hoveredGroupId != null && dragState.hoveredGroupId !in validGroupIds) {
            dragState.hoveredGroupId = null
        }
        if (dragState.hoveredReorderGroupId != null && dragState.hoveredReorderGroupId !in validGroupIds) {
            dragState.hoveredReorderGroupId = null
        }
    }

    val handleDragEnd: () -> Unit = {
        val active = dragState.payload
        val targetGroupId = dragState.hoveredGroupId
        val dropUnassigned = dragState.hoveringUnassigned
        val reorderTargetId = dragState.hoveredReorderGroupId
        val insertAfter = dragState.reorderInsertAfter
        dragState.clear()

        when (active) {
            is ListDragPayload.ListItem -> {
                val targetGroup = targetGroupId?.let { id -> latestGroups.firstOrNull { it.id == id } }
                if (targetGroup != null && targetGroup.id != active.list.groupId) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    scope.launch {
                        vm.repo.assignListGroup(active.list, targetGroup.id)
                        vm.showMessage("「${active.list.name}」已移入分组「${targetGroup.name}」")
                    }
                } else if (dropUnassigned && active.list.groupId != null) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    scope.launch {
                        vm.repo.assignListGroup(active.list, null)
                        vm.showMessage("「${active.list.name}」已移出分组")
                    }
                }
            }
            is ListDragPayload.GroupItem -> {
                if (reorderTargetId != null && reorderTargetId != active.group.id) {
                    val currentIds = latestGroups.map { it.id }.toMutableList()
                    val fromIdx = currentIds.indexOf(active.group.id)
                    if (fromIdx >= 0) {
                        currentIds.removeAt(fromIdx)
                        val targetIdx = currentIds.indexOf(reorderTargetId)
                        if (targetIdx >= 0) {
                            val insertIdx = if (insertAfter) targetIdx + 1 else targetIdx
                            currentIds.add(insertIdx.coerceIn(0, currentIds.size), active.group.id)
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            scope.launch {
                                vm.repo.reorderListGroups(currentIds)
                            }
                        }
                    }
                }
            }
            null -> Unit
        }
    }

    val atmosphere = LocalShichengAtmosphere.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                dragState.overlayOriginInRoot = coords.localToRoot(Offset.Zero)
            }
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = { Text("清单管理") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = { showCreateGroup = true },
                            modifier = Modifier.testTag("list_group_add_button")
                        ) { Text("新建分组") }
                        TextButton(
                            onClick = { showCreateList = true },
                            modifier = Modifier.testTag("list_add_button")
                        ) { Text("新建清单") }
                    }
                )
            }
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "inbox_default") {
                    EditorialSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Default.Inbox,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                "收集箱",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "默认",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (groups.isNotEmpty()) {
                    item(key = "groups_section_header") {
                        Text(
                            "清单分组（${groups.size}）",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                        )
                    }
                    itemsIndexed(groups, key = { _, g -> "grp_${g.id}" }) { _, group ->
                        val childLists = groupedListsMap[group.id].orEmpty()
                        val isExpanded = group.id in expandedGroupIds
                        val isListDropTarget = dragState.payload is ListDragPayload.ListItem &&
                            dragState.hoveredGroupId == group.id &&
                            (dragState.payload as? ListDragPayload.ListItem)?.list?.groupId != group.id
                        val isDraggingThisGroup = (dragState.payload as? ListDragPayload.GroupItem)?.group?.id == group.id
                        val isReorderTarget = dragState.payload is ListDragPayload.GroupItem &&
                            dragState.hoveredReorderGroupId == group.id

                        val chevronRotation by animateFloatAsState(
                            targetValue = if (isExpanded) 90f else 0f,
                            animationSpec = tween(200),
                            label = "list_group_chevron_${group.id}"
                        )
                        var groupCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
                        val latestGroup by rememberUpdatedState(group)
                        DisposableEffect(group.id) {
                            onDispose { dragState.groupBounds.remove(group.id) }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onGloballyPositioned { coords ->
                                    groupCoords = coords
                                    dragState.groupBounds[group.id] = coords.boundsInRoot()
                                }
                        ) {
                            if (isReorderTarget && !dragState.reorderInsertAfter) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 4.dp)
                                        .height(3.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = when {
                                    isListDropTarget -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    else -> atmosphere.cardSurface
                                },
                                border = BorderStroke(
                                    width = if (isListDropTarget) 1.5.dp else 1.dp,
                                    color = if (isListDropTarget) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .alpha(if (isDraggingThisGroup) 0.35f else 1f)
                                    .testTag("list_group_folder_${group.id}")
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                expandedGroupIds = if (isExpanded) {
                                                    expandedGroupIds - group.id
                                                } else {
                                                    expandedGroupIds + group.id
                                                }
                                            }
                                            .pointerInput(group.id) {
                                                detectDragGesturesAfterLongPress(
                                                    onDragStart = { localOffset ->
                                                        val rootPt = groupCoords?.localToRoot(localOffset) ?: Offset.Zero
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        dragState.startDrag(ListDragPayload.GroupItem(latestGroup), rootPt)
                                                    },
                                                    onDrag = { change, dragAmount ->
                                                        change.consume()
                                                        if (dragState.updateDrag(dragAmount)) {
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                    },
                                                    onDragEnd = { handleDragEnd() },
                                                    onDragCancel = { dragState.clear() }
                                                )
                                            }
                                            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Default.DragIndicator,
                                            contentDescription = "长按拖动调整分组顺序",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            Icons.Default.ChevronRight,
                                            contentDescription = if (isExpanded) "收起分组" else "展开分组",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .rotate(chevronRotation)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Icon(
                                            if (isExpanded) Icons.Default.FolderOpen else Icons.Default.Folder,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = group.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (isListDropTarget) {
                                            Text(
                                                "松手移入",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(end = 6.dp)
                                            )
                                        } else {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                                            ) {
                                                Text(
                                                    "${childLists.size}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { editingGroup = group },
                                            modifier = Modifier.testTag("list_group_more_${group.id}")
                                        ) {
                                            Icon(
                                                Icons.Default.MoreVert,
                                                contentDescription = "分组操作",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    AnimatedVisibility(
                                        visible = isExpanded,
                                        enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                                        exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 14.dp, end = 10.dp, bottom = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            HorizontalDivider(
                                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                                modifier = Modifier.padding(bottom = 2.dp)
                                            )
                                            if (childLists.isEmpty()) {
                                                Text(
                                                    "暂无清单",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                                                )
                                            } else {
                                                childLists.forEach { list ->
                                                    MinimalListRowCard(
                                                        list = list,
                                                        sectionCount = allSections.count { it.listId == list.id },
                                                        todoCount = activeTodoCountByList[list.id] ?: 0,
                                                        isNested = true,
                                                        isDragging = (dragState.payload as? ListDragPayload.ListItem)?.list?.id == list.id,
                                                        onClick = { editingListId = list.id },
                                                        onDragStart = { startRoot ->
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            dragState.startDrag(ListDragPayload.ListItem(list), startRoot)
                                                        },
                                                        onDragDelta = { delta ->
                                                            if (dragState.updateDrag(delta)) {
                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            }
                                                        },
                                                        onDragEnd = handleDragEnd,
                                                        onDragCancel = { dragState.clear() }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (isReorderTarget && dragState.reorderInsertAfter) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp)
                                        .height(3.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                    }
                }

                item(key = "unassigned_lists_header") {
                    val showUnassignedDrop = dragState.payload is ListDragPayload.ListItem &&
                        (dragState.payload as? ListDragPayload.ListItem)?.list?.groupId != null
                    val highlighted = showUnassignedDrop && dragState.hoveringUnassigned
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (highlighted) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            Color.Transparent
                        },
                        border = if (showUnassignedDrop) {
                            BorderStroke(
                                width = if (highlighted) 1.5.dp else 1.dp,
                                color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            )
                        } else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .onGloballyPositioned { coords ->
                                dragState.unassignedBounds = coords.boundsInRoot()
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = if (showUnassignedDrop) 12.dp else 4.dp, vertical = if (showUnassignedDrop) 8.dp else 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (groups.isNotEmpty()) "未分组清单（${unassignedLists.size}）" else "自定义清单（${unassignedLists.size}）",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (showUnassignedDrop) {
                                Text(
                                    text = if (highlighted) "松手移出分组" else "拖到此处移出分组",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (unassignedLists.isEmpty()) {
                    item(key = "unassigned_empty") {
                        Text(
                            text = if (userLists.isEmpty()) "点击右上角新建清单" else "暂无未分组清单",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                        )
                    }
                } else {
                    itemsIndexed(unassignedLists, key = { _, l -> "list_${l.id}" }) { _, list ->
                        MinimalListRowCard(
                            list = list,
                            sectionCount = allSections.count { it.listId == list.id },
                            todoCount = activeTodoCountByList[list.id] ?: 0,
                            isNested = false,
                            isDragging = (dragState.payload as? ListDragPayload.ListItem)?.list?.id == list.id,
                            onClick = { editingListId = list.id },
                            onDragStart = { startRoot ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                dragState.startDrag(ListDragPayload.ListItem(list), startRoot)
                            },
                            onDragDelta = { delta ->
                                if (dragState.updateDrag(delta)) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            onDragEnd = handleDragEnd,
                            onDragCancel = { dragState.clear() }
                        )
                    }
                }
            }
        }

        // Floating drag ghost overlay
        dragState.payload?.let { active ->
            val relOffset = dragState.pointerInRoot - dragState.overlayOriginInRoot
            val label = when (active) {
                is ListDragPayload.ListItem -> active.list.name
                is ListDragPayload.GroupItem -> active.group.name
            }
            val icon = when (active) {
                is ListDragPayload.ListItem -> Icons.Default.ListAlt
                is ListDragPayload.GroupItem -> Icons.Default.Folder
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                shadowElevation = 8.dp,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .zIndex(20f)
                    .offset {
                        IntOffset(
                            x = (relOffset.x - 110f).roundToInt(),
                            y = (relOffset.y - 64f).roundToInt()
                        )
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 180.dp)
                    )
                }
            }
        }
    }

    // List detail & edit bottom sheet (minimal card -> tap to edit everything here)
    editingList?.let { list ->
        val siblings = remember(list.groupId, userLists) {
            userLists.filter { it.groupId == list.groupId }
        }
        val idxInSiblings = siblings.indexOfFirst { it.id == list.id }
        val listSecs = remember(allSections, list.id) {
            allSections.filter { it.listId == list.id }
        }
        ListDetailEditSheet(
            list = list,
            groups = groups,
            sections = listSecs,
            canMoveUp = idxInSiblings > 0,
            canMoveDown = idxInSiblings >= 0 && idxInSiblings < siblings.lastIndex,
            onRename = { newName ->
                scope.launch { vm.repo.renameList(list, newName) }
            },
            onAssignGroup = { groupId ->
                scope.launch {
                    vm.repo.assignListGroup(list, groupId)
                    val gName = groups.firstOrNull { it.id == groupId }?.name
                    vm.showMessage(if (gName != null) "已移入分组「$gName」" else "已移出分组")
                }
            },
            onMoveUp = {
                if (idxInSiblings > 0) {
                    scope.launch { vm.repo.swapListOrder(siblings[idxInSiblings - 1], list) }
                }
            },
            onMoveDown = {
                if (idxInSiblings >= 0 && idxInSiblings < siblings.lastIndex) {
                    scope.launch { vm.repo.swapListOrder(list, siblings[idxInSiblings + 1]) }
                }
            },
            onAddSection = { secName ->
                scope.launch { vm.repo.createSection(list.id, secName) }
            },
            onDeleteSection = { secId ->
                scope.launch { vm.repo.deleteSection(secId) }
            },
            onRequestDelete = {
                editingListId = null
                deletingList = list
            },
            onDismiss = { editingListId = null }
        )
    }

    // Group action sheet (rename / delete)
    editingGroup?.let { g ->
        ModalBottomSheet(
            onDismissRequest = { editingGroup = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    g.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                ListItem(
                    headlineContent = { Text("重命名分组") },
                    leadingContent = { Icon(Icons.Default.Edit, contentDescription = null) },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            editingGroup = null
                            renamingGroup = g
                        }
                )
                ListItem(
                    headlineContent = { Text("删除分组", color = MaterialTheme.colorScheme.error) },
                    leadingContent = {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            editingGroup = null
                            deletingGroup = g
                        }
                )
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    if (showCreateList) {
        SimpleInputDialog(
            title = "新建清单",
            label = "清单名称",
            onDismiss = { showCreateList = false },
            onConfirm = { name ->
                showCreateList = false
                scope.launch { vm.repo.createList(name); vm.showMessage("已创建清单「$name」") }
            }
        )
    }

    if (showCreateGroup) {
        SimpleInputDialog(
            title = "新建清单分组",
            label = "分组名称",
            onDismiss = { showCreateGroup = false },
            onConfirm = { name ->
                showCreateGroup = false
                scope.launch { vm.repo.createListGroup(name) }
            }
        )
    }

    renamingGroup?.let { g ->
        SimpleInputDialog(
            title = "重命名分组",
            label = "分组名称",
            initialValue = g.name,
            onDismiss = { renamingGroup = null },
            onConfirm = { name ->
                renamingGroup = null
                scope.launch { vm.repo.renameListGroup(g, name) }
            }
        )
    }

    deletingList?.let { l ->
        ConfirmDialog(
            title = "删除清单「${l.name}」",
            message = "该清单下所有任务将自动移动到「收集箱」，关联日程保留，分区将被移除。确定删除？",
            confirmText = "删除",
            isDestructive = true,
            onDismiss = { deletingList = null },
            onConfirm = {
                deletingList = null
                scope.launch {
                    val moved = vm.repo.deleteList(l)
                    vm.showMessage("已删除清单，迁移 $moved 条任务至收集箱")
                }
            }
        )
    }

    deletingGroup?.let { g ->
        ConfirmDialog(
            title = "删除分组「${g.name}」",
            message = "分组下的清单将恢复为未分组，不会删除清单或任务。",
            confirmText = "删除",
            isDestructive = true,
            onDismiss = { deletingGroup = null },
            onConfirm = {
                deletingGroup = null
                scope.launch { vm.repo.deleteListGroup(g.id) }
            }
        )
    }
}

@Composable
private fun MinimalListRowCard(
    list: TaskListEntity,
    sectionCount: Int,
    todoCount: Int,
    isNested: Boolean,
    isDragging: Boolean,
    onClick: () -> Unit,
    onDragStart: (Offset) -> Unit,
    onDragDelta: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit
) {
    val atmosphere = LocalShichengAtmosphere.current
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnDragDelta by rememberUpdatedState(onDragDelta)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)
    val latestOnDragCancel by rememberUpdatedState(onDragCancel)

    Surface(
        shape = RoundedCornerShape(if (isNested) 12.dp else 16.dp),
        color = if (isNested) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            atmosphere.cardSurface
        },
        border = if (isNested) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isDragging) 0.32f else 1f)
            .onGloballyPositioned { coords = it }
            .clip(RoundedCornerShape(if (isNested) 12.dp else 16.dp))
            .clickable(onClick = onClick)
            .pointerInput(list.id) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { localOffset ->
                        val rootPt = coords?.localToRoot(localOffset) ?: Offset.Zero
                        latestOnDragStart(rootPt)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        latestOnDragDelta(dragAmount)
                    },
                    onDragEnd = { latestOnDragEnd() },
                    onDragCancel = { latestOnDragCancel() }
                )
            }
            .testTag("list_row_${list.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.DragIndicator,
                contentDescription = "长按拖动至分组",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f),
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Default.ListAlt,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.82f),
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = list.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            val meta = buildList {
                if (todoCount > 0) add("$todoCount")
                if (sectionCount > 0) add("$sectionCount 分区")
            }.joinToString(" · ")
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 4.dp)
                )
            }
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = "编辑清单",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ListDetailEditSheet(
    list: TaskListEntity,
    groups: List<TaskListGroupEntity>,
    sections: List<TaskSectionEntity>,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onRename: (String) -> Unit,
    onAssignGroup: (Long?) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onAddSection: (String) -> Unit,
    onDeleteSection: (Long) -> Unit,
    onRequestDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var nameDraft by remember(list.id, list.name) { mutableStateOf(list.name) }
    var newSecName by remember(list.id) { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("清单设置", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(enabled = canMoveUp, onClick = onMoveUp) {
                        Icon(Icons.Default.KeyboardArrowUp, contentDescription = "上移")
                    }
                    IconButton(enabled = canMoveDown, onClick = onMoveDown) {
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "下移")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    label = { Text("清单名称") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    enabled = nameDraft.trim().isNotEmpty() && nameDraft.trim() != list.name,
                    onClick = { onRename(nameDraft.trim()) },
                    modifier = Modifier.height(48.dp)
                ) { Text("保存") }
            }

            if (groups.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "所属分组",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = list.groupId == null,
                            onClick = { if (list.groupId != null) onAssignGroup(null) },
                            border = null,
                            colors = shichengTonalFilterChipColors(),
                            label = { Text("未分组") }
                        )
                        groups.forEach { g ->
                            FilterChip(
                                selected = list.groupId == g.id,
                                onClick = { if (list.groupId != g.id) onAssignGroup(g.id) },
                                border = null,
                                colors = shichengTonalFilterChipColors(),
                                label = { Text(g.name) }
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "分区管理（${sections.size}）",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                sections.forEach { sec ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(sec.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        IconButton(onClick = { onDeleteSection(sec.id) }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "删除分区", modifier = Modifier.size(18.dp))
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newSecName,
                        onValueChange = { newSecName = it },
                        placeholder = { Text("新增分区名") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        enabled = newSecName.trim().isNotEmpty(),
                        onClick = {
                            val clean = newSecName.trim()
                            newSecName = ""
                            onAddSection(clean)
                        },
                        modifier = Modifier.height(48.dp)
                    ) { Text("添加") }
                }
            }

            HorizontalDivider()

            TextButton(
                onClick = onRequestDelete,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("list_detail_delete_button")
            ) {
                Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("删除此清单")
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartListScreen(
    vm: ShichengViewModel,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val smartLists by vm.smartLists.collectAsStateWithLifecycle()
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val subtasks by vm.subtasks.collectAsStateWithLifecycle()
    val tags by vm.tags.collectAsStateWithLifecycle()
    val today by vm.currentDate.collectAsStateWithLifecycle()
    var showEditor by remember { mutableStateOf(false) }
    var editingSmartList by remember { mutableStateOf<SmartListEntity?>(null) }

    val matchCountById = remember(smartLists, tasks, subtasks, today) {
        if (smartLists.isEmpty()) {
            emptyMap()
        } else {
            val todayStart = today.toStartOfDayMillis()
            val todayEnd = today.toEndOfDayMillis()
            val next7End = today.plusDays(6).toEndOfDayMillis()
            val nowMs = System.currentTimeMillis()
            val parsedTagsByTaskId = tasks.associate { it.id to ShichengRepository.parseTagNames(it.tagsCsv) }
            val parsedSubtaskTagsByTaskId = subtasks
                .groupBy { it.taskId }
                .mapValues { (_, subs) ->
                    subs.flatMap { ShichengRepository.parseTagNames(it.tagsCsv) }.distinct()
                }
            smartLists.associate { sl ->
                sl.id to tasks.count { t ->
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
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text("智能清单") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
                },
                actions = {
                    TextButton(
                        onClick = {
                            editingSmartList = null
                            showEditor = true
                        },
                        modifier = Modifier.testTag("smart_list_add_button")
                    ) { Text("新建") }
                }
            )
        }
    ) { innerPadding ->
        if (smartLists.isEmpty()) {
            EmptyStateView(
                icon = Icons.Default.AutoAwesome,
                title = "还没有智能清单",
                subtitle = "",
                actionLabel = "创建智能清单",
                onAction = {
                    editingSmartList = null
                    showEditor = true
                },
                modifier = Modifier.fillMaxSize().padding(innerPadding)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(smartLists, key = { _, item -> item.id }) { _, sl ->
                    val cleanTag = ShichengRepository.normalizeSmartListTag(sl.tagContains)
                    val matchedCount = matchCountById[sl.id] ?: 0
                    val desc = buildList {
                        add(when (sl.statusFilter) { 1 -> "未完成"; 2 -> "已完成"; else -> "全部状态" })
                        if (sl.minPriority > 0) add("象限≥${TaskQuadrant.label(TaskQuadrant.fromPriority(sl.minPriority))}")
                        when (sl.dueFilter) {
                            1 -> add("有截止日期")
                            2 -> add("已逾期")
                            3 -> add("今日到期")
                            4 -> add("7日内到期")
                        }
                        if (cleanTag.isNotBlank()) add("标签 #$cleanTag")
                        add("命中 $matchedCount 项")
                    }.joinToString(" · ")
                    EditorialSurfaceCard(
                        onClick = {
                            editingSmartList = sl
                            showEditor = true
                        },
                        modifier = Modifier.fillMaxWidth().testTag("smart_list_item_${sl.id}")
                    ) {
                        ListItem(
                            headlineContent = { Text(sl.name) },
                            supportingContent = { Text(desc) },
                            trailingContent = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            editingSmartList = sl
                                            showEditor = true
                                        },
                                        modifier = Modifier.testTag("smart_list_edit_${sl.id}")
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = "编辑智能清单")
                                    }
                                    IconButton(
                                        onClick = { scope.launch { vm.repo.deleteSmartList(sl.id) } },
                                        modifier = Modifier.testTag("smart_list_delete_${sl.id}")
                                    ) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "删除智能清单")
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showEditor) {
        val editing = editingSmartList
        var name by remember(editing?.id) { mutableStateOf(editing?.name.orEmpty()) }
        var statusFilter by remember(editing?.id) { mutableIntStateOf(editing?.statusFilter ?: 1) }
        var minPrio by remember(editing?.id) { mutableIntStateOf(editing?.minPriority ?: 0) }
        var dueFilter by remember(editing?.id) { mutableIntStateOf(editing?.dueFilter ?: 0) }
        var tagContains by remember(editing?.id) {
            mutableStateOf(editing?.tagContains?.let { ShichengRepository.normalizeSmartListTag(it) }.orEmpty())
        }
        AlertDialog(
            onDismissRequest = { showEditor = false },
            title = { Text(if (editing == null) "新建智能清单" else "编辑智能清单") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("清单名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("smart_list_name_input")
                    )
                    Text("状态条件", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0 to "全部", 1 to "未完成", 2 to "已完成").forEach { (v, l) ->
                            FilterChip(
                                selected = statusFilter == v,
                                onClick = { statusFilter = v },
                                border = null,
                                colors = shichengTonalFilterChipColors(),
                                label = { Text(l) }
                            )
                        }
                    }
                    Text("最低象限级别", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0 to "不限", 1 to "紧急+", 2 to "重要+", 3 to "重要紧急").forEach { (v, l) ->
                            FilterChip(
                                selected = minPrio == v,
                                onClick = { minPrio = v },
                                border = null,
                                colors = shichengTonalFilterChipColors(),
                                label = { Text(l) }
                            )
                        }
                    }
                    Text("截止范围", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0 to "不限", 1 to "有截止", 2 to "逾期", 3 to "今日", 4 to "7天").forEach { (v, l) ->
                            FilterChip(
                                selected = dueFilter == v,
                                onClick = { dueFilter = v },
                                border = null,
                                colors = shichengTonalFilterChipColors(),
                                label = { Text(l) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = tagContains,
                        onValueChange = { tagContains = it },
                        label = { Text("指定标签（可选，无需输入 #）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("smart_list_tag_input")
                    )
                    if (tags.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val normalizedCurrent = ShichengRepository.normalizeSmartListTag(tagContains)
                            tags.forEach { tg ->
                                val selected = normalizedCurrent.equals(tg.name, ignoreCase = true)
                                FilterChip(
                                    selected = selected,
                                    onClick = { tagContains = if (selected) "" else tg.name },
                                    border = null,
                                    colors = shichengTonalFilterChipColors(),
                                    label = { Text("#${tg.name}") }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = name.trim().isNotEmpty(),
                    onClick = {
                        showEditor = false
                        val normalizedTag = ShichengRepository.normalizeSmartListTag(tagContains)
                        scope.launch {
                            val entity = if (editing != null) {
                                editing.copy(
                                    name = name.trim(),
                                    statusFilter = statusFilter,
                                    minPriority = minPrio,
                                    dueFilter = dueFilter,
                                    tagContains = normalizedTag
                                )
                            } else {
                                SmartListEntity(
                                    name = name.trim(),
                                    statusFilter = statusFilter,
                                    minPriority = minPrio,
                                    dueFilter = dueFilter,
                                    tagContains = normalizedTag
                                )
                            }
                            vm.repo.createSmartList(entity)
                            vm.showMessage(if (editing == null) "已创建智能清单" else "已更新智能清单")
                        }
                    },
                    modifier = Modifier.testTag("smart_list_save_button")
                ) { Text(if (editing == null) "创建" else "保存") }
            },
            dismissButton = { TextButton(onClick = { showEditor = false }) { Text("取消") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagsScreen(
    vm: ShichengViewModel,
    onBack: () -> Unit,
    onFilterByTag: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val tags by vm.tags.collectAsStateWithLifecycle()
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val subtasks by vm.subtasks.collectAsStateWithLifecycle()

    var showAdd by remember { mutableStateOf(false) }
    var renamingTag by remember { mutableStateOf<TagEntity?>(null) }
    var colorTag by remember { mutableStateOf<TagEntity?>(null) }
    var deletingTag by remember { mutableStateOf<TagEntity?>(null) }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text("标签管理") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
                },
                actions = {
                    TextButton(onClick = { showAdd = true }, modifier = Modifier.testTag("tag_add_button")) { Text("新建标签") }
                }
            )
        }
    ) { innerPadding ->
        if (tags.isEmpty()) {
            EmptyStateView(
                icon = Icons.Default.Label,
                title = "暂无标签",
                subtitle = "",
                actionLabel = "新建标签",
                onAction = { showAdd = true },
                modifier = Modifier.fillMaxSize().padding(innerPadding)
            )
        } else {
            val tagStatsByName = remember(tasks, subtasks) {
                val subtasksByTask = subtasks.groupBy { it.taskId }
                // Triple(todoTaskCount, doneTaskCount, taggedSubtaskCount)
                val stats = mutableMapOf<String, Triple<Int, Int, Int>>()
                tasks.forEach { t ->
                    if (t.status == TaskStatus.TRASHED || t.status == TaskStatus.ARCHIVED || t.status == TaskStatus.PURGED_HIDDEN) {
                        return@forEach
                    }
                    val isTodo = t.status == TaskStatus.TODO
                    val isDone = t.status == TaskStatus.DONE
                    if (!isTodo && !isDone) return@forEach
                    val parentTags = ShichengRepository.parseTagNames(t.tagsCsv).toSet()
                    val subTagCounts = mutableMapOf<String, Int>()
                    if (!t.isNote) {
                        subtasksByTask[t.id].orEmpty().forEach { sub ->
                            ShichengRepository.parseTagNames(sub.tagsCsv).forEach { subTag ->
                                subTagCounts[subTag] = (subTagCounts[subTag] ?: 0) + 1
                            }
                        }
                    }
                    val allTagsForTask = parentTags + subTagCounts.keys
                    allTagsForTask.forEach { name ->
                        val prev = stats[name] ?: Triple(0, 0, 0)
                        val subDelta = subTagCounts[name] ?: 0
                        stats[name] = if (isTodo) {
                            Triple(prev.first + 1, prev.second, prev.third + subDelta)
                        } else {
                            Triple(prev.first, prev.second + 1, prev.third + subDelta)
                        }
                    }
                }
                stats
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(tags, key = { _, t -> t.id }) { _, tag ->
                    val (todoCount, doneCount, subCount) = tagStatsByName[tag.name] ?: Triple(0, 0, 0)
                    val baseLabel = if (doneCount > 0) {
                        "关联 $todoCount 项待办 · $doneCount 项已完成"
                    } else {
                        "关联 $todoCount 项任务"
                    }
                    val countLabel = if (subCount > 0) "$baseLabel（含 $subCount 条子任务）" else baseLabel
                    EditorialSurfaceCard(
                        onClick = {
                            vm.setTagFilter(tag.name)
                            onFilterByTag(tag.name)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(Color(tag.colorArgb))
                                    .clickable { colorTag = tag }
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("#${tag.name}", style = MaterialTheme.typography.titleMedium)
                                Text(countLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { colorTag = tag }) { Icon(Icons.Default.Palette, contentDescription = "修改颜色") }
                            IconButton(onClick = { renamingTag = tag }) { Icon(Icons.Default.Edit, contentDescription = "重命名") }
                            IconButton(onClick = { deletingTag = tag }) { Icon(Icons.Default.DeleteOutline, contentDescription = "删除标签") }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        SimpleInputDialog(
            title = "新建标签",
            label = "标签名（不可重名）",
            onDismiss = { showAdd = false },
            onConfirm = { name ->
                showAdd = false
                val clean = com.example.data.repository.ShichengRepository.normalizeSmartListTag(name)
                scope.launch {
                    vm.repo.createTag(clean)
                        .onSuccess { vm.showMessage("已创建标签 #$clean") }
                        .onFailure { vm.showMessage(it.message ?: "创建失败") }
                }
            }
        )
    }

    renamingTag?.let { t ->
        SimpleInputDialog(
            title = "重命名标签",
            label = "新标签名",
            initialValue = t.name,
            onDismiss = { renamingTag = null },
            onConfirm = { newName ->
                renamingTag = null
                scope.launch {
                    vm.renameTag(t, newName)
                        .onSuccess { cleanName -> vm.showMessage("标签已重命名为 #$cleanName") }
                        .onFailure { vm.showMessage(it.message ?: "重命名失败") }
                }
            }
        )
    }

    colorTag?.let { t ->
        AlertDialog(
            onDismissRequest = { colorTag = null },
            title = { Text("选择标签颜色") },
            text = {
                ColorDotPickerRow(
                    colors = PresetSixColors,
                    selectedColor = t.colorArgb,
                    onSelect = { c ->
                        if (c != null) {
                            colorTag = null
                            scope.launch { vm.repo.updateTagColor(t, c) }
                        }
                    }
                )
            },
            confirmButton = { TextButton(onClick = { colorTag = null }) { Text("关闭") } }
        )
    }

    deletingTag?.let { t ->
        ConfirmDialog(
            title = "删除标签「#${t.name}」",
            message = "删除后将从所有关联任务中移除该标签，不会删除任务本身。",
            confirmText = "删除",
            isDestructive = true,
            onDismiss = { deletingTag = null },
            onConfirm = {
                deletingTag = null
                scope.launch { vm.deleteTag(t); vm.showMessage("已删除标签") }
            }
        )
    }
}
