package com.example.ui.tasks

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import com.example.data.local.AppPreferences
import com.example.data.local.SwipeAction
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.TaskListGroupEntity
import com.example.data.local.SmartListEntity
import com.example.data.local.TaskListEntity
import com.example.data.local.TaskSortOrder
import com.example.ui.components.pressScale

@Composable
internal fun TasksThreeControlBar(
    viewLabel: String,
    viewHighlighted: Boolean,
    listLabel: String,
    listHighlighted: Boolean,
    sortLabel: String,
    sortEnabled: Boolean,
    onOpenViewSheet: () -> Unit,
    onOpenListSheet: () -> Unit,
    onOpenSortSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TasksSelectorTriggerButton(
            icon = Icons.Default.Today,
            label = viewLabel,
            highlighted = viewHighlighted,
            onClick = onOpenViewSheet,
            modifier = Modifier.weight(1f).testTag("tasks_picker_view_btn")
        )
        TasksSelectorTriggerButton(
            icon = Icons.Default.FolderOpen,
            label = listLabel,
            highlighted = listHighlighted,
            onClick = onOpenListSheet,
            modifier = Modifier.weight(1f).testTag("tasks_picker_list_btn")
        )
        TasksSelectorTriggerButton(
            icon = Icons.AutoMirrored.Filled.Sort,
            label = sortLabel,
            highlighted = sortEnabled,
            enabled = sortEnabled,
            onClick = onOpenSortSheet,
            modifier = Modifier.weight(1f).testTag("tasks_picker_sort_btn")
        )
    }
}

@Composable
private fun TasksSelectorTriggerButton(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atmosphere = com.example.ui.theme.LocalShichengAtmosphere.current
    val container = when {
        !enabled -> atmosphere.tonalPillBg.copy(alpha = 0.55f)
        highlighted -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
        else -> atmosphere.cardSurface
    }
    val content = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        highlighted -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }

    Surface(
        modifier = modifier
            .heightIn(min = 42.dp)
            .pressScale()
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = container
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted && enabled) MaterialTheme.colorScheme.primary else content.copy(alpha = 0.75f),
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.size(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = null,
                tint = content.copy(alpha = 0.75f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TasksSmartFilterPickerSheet(
    currentFilter: TaskSmartFilter,
    isSmartFilterActive: Boolean,
    archivedTotalCount: Int,
    trashedTotalCount: Int,
    onSelect: (TaskSmartFilter) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                Text(
                    text = "选择视图",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "按时间与完成状态快速切换视图",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TaskSmartFilter.entries.forEach { f ->
                val selected = isSmartFilterActive && currentFilter == f
                val icon = when (f) {
                    TaskSmartFilter.TODAY -> Icons.Default.Today
                    TaskSmartFilter.TOMORROW -> Icons.Default.WbSunny
                    TaskSmartFilter.NEXT_7_DAYS -> Icons.Default.DateRange
                    TaskSmartFilter.ALL -> Icons.Default.ViewAgenda
                    TaskSmartFilter.DONE -> Icons.Default.CheckCircleOutline
                    TaskSmartFilter.ARCHIVED -> Icons.Default.Archive
                    TaskSmartFilter.TRASH -> Icons.Default.DeleteOutline
                }
                val suffix = when (f) {
                    TaskSmartFilter.ARCHIVED -> if (archivedTotalCount > 0) " ($archivedTotalCount)" else ""
                    TaskSmartFilter.TRASH -> if (trashedTotalCount > 0) " ($trashedTotalCount)" else ""
                    else -> ""
                }
                ListItem(
                    headlineContent = {
                        Text(
                            text = "${f.label}$suffix",
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    },
                    leadingContent = {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingContent = if (selected) {
                        { Icon(Icons.Default.Check, contentDescription = "已选中", tint = MaterialTheme.colorScheme.primary) }
                    } else null,
                    colors = ListItemDefaults.colors(
                        containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else Color.Transparent
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelect(f) }
                        .testTag("smart_filter_${f.name.lowercase()}")
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TasksListPickerSheet(
    selectedListMode: Long?,
    selectedSmartListId: Long?,
    lists: List<TaskListEntity>,
    listGroups: List<TaskListGroupEntity> = emptyList(),
    smartLists: List<SmartListEntity>,
    onSelectListMode: (Long?) -> Unit,
    onSelectSmartList: (Long) -> Unit,
    onOpenListManage: () -> Unit,
    onDismiss: () -> Unit
) {
    val selectedListGroupId = remember(selectedListMode, lists) {
        lists.firstOrNull { it.id == selectedListMode }?.groupId
    }
    var expandedGroupIds by remember(selectedListGroupId) {
        mutableStateOf(setOfNotNull(selectedListGroupId))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "选择清单",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenListManage()
                    }
                ) {
                    Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("管理清单")
                }
            }

            ListPickerRow(
                label = "返回视图（不限清单）",
                icon = Icons.Default.ListAlt,
                selected = selectedSmartListId == null && selectedListMode == null,
                onClick = { onSelectListMode(null) }
            )
            ListPickerRow(
                label = "收集箱",
                icon = Icons.Default.Inbox,
                selected = selectedSmartListId == null && selectedListMode == -1L,
                onClick = { onSelectListMode(-1L) }
            )

            val customLists = lists.filter { !it.isDefault }
            val validGroupIds = listGroups.map { it.id }.toSet()
            val ungroupedLists = customLists.filter { it.groupId == null || it.groupId !in validGroupIds }

            if (listGroups.isNotEmpty() || ungroupedLists.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "自定义清单",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
                listGroups.forEach { grp ->
                    val children = customLists.filter { it.groupId == grp.id }
                    val isExp = grp.id in expandedGroupIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                expandedGroupIds = if (isExp) expandedGroupIds - grp.id else expandedGroupIds + grp.id
                            }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            if (isExp) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
                            contentDescription = if (isExp) "收起" else "展开",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Icon(
                            if (isExp) Icons.Default.FolderOpen else Icons.Default.Folder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = grp.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${children.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isExp) {
                        Column(modifier = Modifier.padding(start = 22.dp)) {
                            children.forEach { list ->
                                ListPickerRow(
                                    label = list.name,
                                    icon = Icons.Default.ListAlt,
                                    selected = selectedSmartListId == null && selectedListMode == list.id,
                                    onClick = { onSelectListMode(list.id) }
                                )
                            }
                        }
                    }
                }
                ungroupedLists.forEach { list ->
                    ListPickerRow(
                        label = list.name,
                        icon = Icons.Default.ListAlt,
                        selected = selectedSmartListId == null && selectedListMode == list.id,
                        onClick = { onSelectListMode(list.id) }
                    )
                }
            }

            if (smartLists.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "智能清单",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
                smartLists.forEach { sl ->
                    ListPickerRow(
                        label = "✦ ${sl.name}",
                        icon = Icons.Default.AutoAwesome,
                        selected = selectedSmartListId == sl.id,
                        onClick = { onSelectSmartList(sl.id) }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ListPickerRow(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    ListItem(
        headlineContent = {
            Text(
                text = label,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
        },
        leadingContent = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        trailingContent = if (selected) {
            { Icon(Icons.Default.Check, contentDescription = "已选中", tint = MaterialTheme.colorScheme.primary) }
        } else null,
        colors = ListItemDefaults.colors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else Color.Transparent
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TasksSortPickerSheet(
    currentOrder: TaskSortOrder,
    ascending: Boolean,
    onSelectOrder: (TaskSortOrder) -> Unit,
    onToggleAscending: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "排序方式",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            )
            if (currentOrder != TaskSortOrder.MANUAL) {
                val dirLabel = when (currentOrder) {
                    TaskSortOrder.CREATED_AT -> if (ascending) "最早新建优先" else "最新新建优先"
                    TaskSortOrder.UPDATED_AT -> if (ascending) "最早编辑优先" else "最新编辑优先"
                    TaskSortOrder.DUE_DATE -> if (ascending) "最晚截止优先" else "最近截止优先"
                    TaskSortOrder.PRIORITY -> if (ascending) "普通任务在前（无→高）" else "重要紧急优先（高→无）"
                    TaskSortOrder.MANUAL -> ""
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onToggleAscending)
                        .testTag("task_sort_direction_toggle")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (ascending) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                            contentDescription = "切换排序方向",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "当前顺序：$dirLabel",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "点击此处可立即反转升降序",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.72f)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "切换",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )
            }
            TaskSortOrder.entries.forEach { order ->
                val selected = currentOrder == order
                ListItem(
                    headlineContent = {
                        Text(
                            text = order.label,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Sort,
                            contentDescription = null,
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingContent = if (selected) {
                        { Icon(Icons.Default.Check, contentDescription = "已选中", tint = MaterialTheme.colorScheme.primary) }
                    } else null,
                    colors = ListItemDefaults.colors(
                        containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else Color.Transparent
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectOrder(order) }
                        .testTag("task_sort_chip_${order.name.lowercase()}")
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeWorkspaceModulesSheet(
    prefs: AppPreferences,
    onToggleHeroCard: (Boolean) -> Unit,
    onToggleQuickTools: (Boolean) -> Unit,
    onToggleGoalBanner: (Boolean) -> Unit,
    onToggleRitualBanners: (Boolean) -> Unit,
    onToggleWeeklyBig3: (Boolean) -> Unit,
    onSelectSwipeRight: (SwipeAction) -> Unit,
    onSelectSwipeLeft: (SwipeAction) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .testTag("home_workspace_modules_sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "自定义首页与手势",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            HomeModuleSwitchRow(
                label = "今日进度头图",
                checked = prefs.homeShowHeroCard,
                onCheckedChange = onToggleHeroCard,
                tag = "home_mod_hero"
            )
            HomeModuleSwitchRow(
                label = "快捷工具栏（四象限 / 看板 / 模板 / 课程表）",
                checked = prefs.homeShowQuickTools,
                onCheckedChange = onToggleQuickTools,
                tag = "home_mod_quick_tools"
            )
            HomeModuleSwitchRow(
                label = "倒计时目标牵引条",
                checked = prefs.homeShowGoalBanner,
                onCheckedChange = onToggleGoalBanner,
                tag = "home_mod_goal_banner"
            )
            HomeModuleSwitchRow(
                label = "晨间启动 / 负荷预警 / 多米诺提醒",
                checked = prefs.homeShowRitualBanners,
                onCheckedChange = onToggleRitualBanners,
                tag = "home_mod_ritual_banners"
            )
            HomeModuleSwitchRow(
                label = "本周 3 件大事卡片",
                checked = prefs.homeShowWeeklyBig3,
                onCheckedChange = onToggleWeeklyBig3,
                tag = "home_mod_weekly_big3"
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Text(
                text = "右滑任务卡片",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SwipeAction.entries.forEach { act ->
                    com.example.ui.theme.TonalPillChip(
                        label = act.label,
                        selected = prefs.swipeRightAction == act,
                        onClick = { onSelectSwipeRight(act) },
                        modifier = Modifier.testTag("home_swipe_right_${act.name.lowercase()}")
                    )
                }
            }

            Text(
                text = "左滑任务卡片",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SwipeAction.entries.forEach { act ->
                    com.example.ui.theme.TonalPillChip(
                        label = act.label,
                        selected = prefs.swipeLeftAction == act,
                        onClick = { onSelectSwipeLeft(act) },
                        modifier = Modifier.testTag("home_swipe_left_${act.name.lowercase()}")
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun HomeModuleSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f).padding(end = 12.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
internal fun QuickTimeboxTaskDialog(
    taskTitle: String,
    taskDueAt: Long?,
    today: com.example.core.DateYmd,
    defaultDurationMinutes: Int,
    events: List<com.example.data.local.CalendarEventEntity>,
    busyBlocks: List<com.example.data.local.BusyBlockEntity>,
    courses: List<com.example.data.local.CourseEntity> = emptyList(),
    periodTimes: List<com.example.data.local.PeriodTimeEntity> = emptyList(),
    semesterStartDateIso: String = "",
    dailyRoutineJson: String = "",
    onDismiss: () -> Unit,
    onConfirm: (date: com.example.core.DateYmd, startMinute: Int, endMinute: Int) -> Unit
) {
    val tomorrow = remember(today) { today.plusDays(1) }
    val dueDate = remember(taskDueAt) { taskDueAt?.let { com.example.core.DateTimeUtil.fromMillis(it) } }
    val dateOptions = remember(today, tomorrow, dueDate) {
        buildList {
            add(today to "今天")
            add(tomorrow to "明天")
            if (dueDate != null && dueDate > today && dueDate != tomorrow) {
                add(dueDate to "截止日 ${dueDate.month}/${dueDate.day}")
            }
        }
    }
    var selectedDate by remember(today) { mutableStateOf(today) }
    var durationMinutes by remember(defaultDurationMinutes) {
        mutableStateOf(defaultDurationMinutes.coerceIn(15, 180))
    }

    val busyIntervals = remember(selectedDate, events, busyBlocks, courses, periodTimes, semesterStartDateIso, dailyRoutineJson) {
        val iso = selectedDate.toIsoString()
        val dayBusy = busyBlocks.filter { it.dateIso == iso && it.endTime > it.startTime }
        val dayCourses = com.example.core.CourseScheduleEngine
            .coursesForDate(courses, semesterStartDateIso, selectedDate)
            .second
        com.example.core.MotivationAdvancedEngine.collectBusyIntervals(
            events = events,
            coursesToday = dayCourses,
            periodTimes = periodTimes,
            busyBlocks = dayBusy,
            targetDate = selectedDate,
            dailyRoutineJson = dailyRoutineJson
        )
    }

    val suggestedSlot = remember(selectedDate, durationMinutes, busyIntervals, today) {
        com.example.core.MotivationAdvancedEngine.findNextFreeTimeboxSlot(
            date = selectedDate,
            durationMinutes = durationMinutes,
            busyIntervals = busyIntervals,
            today = today
        )
    }

    var startMinute by remember(suggestedSlot) { mutableStateOf(suggestedSlot.startMinute) }
    var endMinute by remember(suggestedSlot) { mutableStateOf(suggestedSlot.endMinute) }
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }

    fun fmtMin(m: Int): String = "%02d:%02d".format((m / 60).coerceIn(0, 23), (m % 60).coerceIn(0, 59))

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "排入日程（时间盒）",
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = taskTitle.ifBlank { "(无标题任务)" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = "选择日期",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    dateOptions.forEach { (d, label) ->
                        com.example.ui.theme.TonalPillChip(
                            label = label,
                            selected = selectedDate == d,
                            onClick = { selectedDate = d },
                            modifier = Modifier.testTag("timebox_date_${d.toIsoString()}")
                        )
                    }
                }

                Text(
                    text = "快捷时长（自动匹配空闲时段）",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(25, 45, 60, 90).forEach { mins ->
                        com.example.ui.theme.TonalPillChip(
                            label = "${mins}分钟",
                            selected = durationMinutes == mins,
                            onClick = { durationMinutes = mins },
                            modifier = Modifier.testTag("timebox_dur_$mins")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { pickingStart = true }
                            .testTag("timebox_start_btn")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("开始时间", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(2.dp))
                            Text(fmtMin(startMinute), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Text("→", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { pickingEnd = true }
                            .testTag("timebox_end_btn")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("结束时间", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(2.dp))
                            Text(fmtMin(endMinute), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                val actualDur = (endMinute - startMinute).coerceAtLeast(5)
                Text(
                    text = "已智能避开已有日程与忙碌段，共 $actualDur 分钟",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = {
            androidx.compose.material3.Button(
                onClick = {
                    val safeEnd = endMinute.coerceAtLeast(startMinute + 5).coerceAtMost(23 * 60 + 55)
                    onConfirm(selectedDate, startMinute, safeEnd)
                },
                modifier = Modifier.testTag("timebox_confirm_btn")
            ) {
                Text("排入日程")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )

    if (pickingStart) {
        com.example.ui.components.WheelTimePickerDialog(
            title = "开始时间",
            initialTime = com.example.core.TimeHm(startMinute / 60, startMinute % 60),
            onDismiss = { pickingStart = false },
            onConfirm = { picked ->
                val newStart = picked.totalMinutes().coerceIn(0, 23 * 60 + 50)
                val keepDur = (endMinute - startMinute).coerceAtLeast(5)
                startMinute = newStart
                endMinute = (newStart + keepDur).coerceAtMost(23 * 60 + 55)
                pickingStart = false
            }
        )
    }

    if (pickingEnd) {
        com.example.ui.components.WheelTimePickerDialog(
            title = "结束时间",
            initialTime = com.example.core.TimeHm(endMinute / 60, endMinute % 60),
            onDismiss = { pickingEnd = false },
            onConfirm = { picked ->
                val newEnd = picked.totalMinutes().coerceIn(startMinute + 5, 23 * 60 + 55)
                endMinute = newEnd
                pickingEnd = false
            }
        )
    }
}


