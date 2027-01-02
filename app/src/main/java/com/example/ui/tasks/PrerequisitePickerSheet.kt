package com.example.ui.tasks

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.DateTimeUtil
import com.example.core.FocusGoalFilter
import com.example.core.TaskDependencyEngine
import com.example.data.local.SubtaskEntity
import com.example.data.local.TaskEntity
import com.example.data.local.TaskStatus

private data class ParentCandidateGroup(
    val parent: TaskEntity,
    val parentSelectable: Boolean,
    val parentMatchesQuery: Boolean,
    val subtasks: List<SubtaskEntity>,
    val selectedChildCount: Int
)

/**
 * Unified Prerequisite Picker BottomSheet supporting full interoperability across:
 * - Same-parent sibling subtasks (pinned at top when editing a subtask)
 * - Cross-parent subtasks
 * - Parent tasks
 * With real-time search, multi-select, and cycle/structural-deadlock prevention.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrerequisitePickerSheet(
    currentNodeId: Long,
    currentParentTaskId: Long?,
    allTasks: List<TaskEntity>,
    allSubtasks: List<SubtaskEntity>,
    existingPrereqMap: Map<Long, List<Long>>,
    selectedPrereqIds: List<Long>,
    onUpdateSelected: (List<Long>) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var expandedParentIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var collapsedParentIds by remember { mutableStateOf<Set<Long>>(emptySet()) }

    val tasksById = remember(allTasks) { allTasks.associateBy { it.id } }
    val subtasksById = remember(allSubtasks) { allSubtasks.associateBy { it.id } }
    val subtasksByParent = remember(allSubtasks) {
        allSubtasks.groupBy { it.taskId }.mapValues { (_, list) ->
            list.sortedWith(compareBy<SubtaskEntity> { it.isDone }.thenBy { it.sortOrder }.thenBy { it.id })
        }
    }

    val effectiveMap = remember(existingPrereqMap, currentNodeId, selectedPrereqIds) {
        if (!TaskDependencyEngine.isValidNodeId(currentNodeId)) existingPrereqMap
        else existingPrereqMap.toMutableMap().apply {
            if (selectedPrereqIds.isEmpty()) remove(currentNodeId)
            else put(currentNodeId, selectedPrereqIds)
        }
    }

    val q = query.trim()
    LaunchedEffect(q) {
        collapsedParentIds = emptySet()
    }

    fun toggleParentExpanded(parentId: Long, currentlyExpanded: Boolean) {
        if (currentlyExpanded) {
            expandedParentIds = expandedParentIds - parentId
            collapsedParentIds = collapsedParentIds + parentId
        } else {
            collapsedParentIds = collapsedParentIds - parentId
            expandedParentIds = expandedParentIds + parentId
        }
    }

    fun toggleNode(nodeId: Long) {
        val next = if (nodeId in selectedPrereqIds) {
            selectedPrereqIds.filterNot { it == nodeId }
        } else {
            (selectedPrereqIds + nodeId).distinct()
        }
        onUpdateSelected(next)
    }

    fun canPick(candidateNodeId: Long): Boolean {
        if (candidateNodeId == currentNodeId) return false
        if (candidateNodeId in selectedPrereqIds) return true
        if (!TaskDependencyEngine.isValidNodeId(currentNodeId)) return true
        return !TaskDependencyEngine.wouldCreateCycle(
            nodeId = currentNodeId,
            candidatePrereqId = candidateNodeId,
            prerequisitesMap = effectiveMap,
            subtasksById = subtasksById
        )
    }

    // 1. Same-parent sibling subtasks (only when editing a subtask)
    val siblingSubtasks = remember(
        currentParentTaskId, currentNodeId, subtasksByParent, selectedPrereqIds, effectiveMap, q
    ) {
        if (currentParentTaskId == null) emptyList()
        else {
            subtasksByParent[currentParentTaskId].orEmpty().filter { sub ->
                val encId = FocusGoalFilter.encodeSubtaskFocusId(sub.id)
                encId != currentNodeId &&
                    (!sub.isDone || encId in selectedPrereqIds) &&
                    canPick(encId) &&
                    (q.isEmpty() || sub.title.contains(q, ignoreCase = true) || sub.tagsCsv.contains(q, ignoreCase = true))
            }.sortedWith(
                compareByDescending<SubtaskEntity> { FocusGoalFilter.encodeSubtaskFocusId(it.id) in selectedPrereqIds }
                    .thenBy { it.isDone }
                    .thenBy { it.sortOrder }
                    .thenBy { it.id }
            )
        }
    }

    // 2. Parent tasks & their subtasks
    val parentGroups = remember(
        allTasks, subtasksByParent, currentNodeId, currentParentTaskId, selectedPrereqIds, effectiveMap, q
    ) {
        allTasks.mapNotNull { parent ->
            if (parent.isNote) return@mapNotNull null
            if (parent.id == currentNodeId || parent.id == currentParentTaskId) return@mapNotNull null
            val parentSelected = parent.id in selectedPrereqIds
            val parentActive = parent.status == TaskStatus.TODO || parentSelected

            val rawChildren = subtasksByParent[parent.id].orEmpty()
            val candidateChildren = rawChildren.filter { sub ->
                val encId = FocusGoalFilter.encodeSubtaskFocusId(sub.id)
                val childSelected = encId in selectedPrereqIds
                val childEligible = ((parent.status == TaskStatus.TODO || parent.status == TaskStatus.DONE) && !sub.isDone) || childSelected
                childEligible && canPick(encId)
            }
            val selectedChildCount = candidateChildren.count {
                FocusGoalFilter.encodeSubtaskFocusId(it.id) in selectedPrereqIds
            }
            val parentSelectable = parentActive && canPick(parent.id)
            if (!parentSelectable && candidateChildren.isEmpty()) return@mapNotNull null

            val parentMatchesQuery = q.isEmpty() ||
                parent.title.contains(q, ignoreCase = true) ||
                parent.tagsCsv.contains(q, ignoreCase = true)
            val filteredChildren = if (q.isEmpty() || parentMatchesQuery) {
                candidateChildren
            } else {
                candidateChildren.filter { sub ->
                    sub.title.contains(q, ignoreCase = true) || sub.tagsCsv.contains(q, ignoreCase = true)
                }
            }
            if (!parentMatchesQuery && filteredChildren.isEmpty()) return@mapNotNull null

            ParentCandidateGroup(
                parent = parent,
                parentSelectable = parentSelectable,
                parentMatchesQuery = parentMatchesQuery,
                subtasks = filteredChildren,
                selectedChildCount = selectedChildCount
            )
        }.sortedWith(
            compareByDescending<ParentCandidateGroup> { it.parent.id in selectedPrereqIds || it.selectedChildCount > 0 }
                .thenBy { it.parent.dueAt ?: Long.MAX_VALUE }
                .thenByDescending { it.parent.updatedAt }
        )
    }

    // Selected summary refs
    val selectedRefs = remember(selectedPrereqIds, tasksById, subtasksById) {
        selectedPrereqIds.mapNotNull { nid ->
            TaskDependencyEngine.resolveNodeRef(nid, tasksById, subtasksById)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "选择前置任务",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (selectedPrereqIds.isNotEmpty()) {
                    TextButton(
                        onClick = { onUpdateSelected(emptyList()) },
                        modifier = Modifier.testTag("prerequisite_clear_all_btn")
                    ) {
                        Text("清空")
                    }
                }
            }
            Text(
                text = "支持父任务与任意子任务互通设置；勾选的前置项全部完成后，当前项才会解锁。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (selectedRefs.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    selectedRefs.forEach { ref ->
                        InputChip(
                            selected = true,
                            onClick = { toggleNode(ref.nodeId) },
                            label = {
                                Text(
                                    text = if (ref.isSubtask) "子·${ref.displayTitle}" else ref.displayTitle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "移除前置",
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            modifier = Modifier.testTag("prereq_selected_chip_${ref.nodeId}")
                        )
                    }
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("搜索父任务、子任务或标签…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "清除搜索")
                        }
                    }
                } else null,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("prerequisite_search_input")
            )

            if (siblingSubtasks.isEmpty() && parentGroups.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (q.isNotEmpty()) "没有匹配的待办任务或子任务" else "暂无可选的前置任务或子任务",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (siblingSubtasks.isNotEmpty()) {
                        item(key = "section_siblings_header") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SubdirectoryArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "同父任务下的子任务",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        items(siblingSubtasks, key = { "sib_${it.id}" }) { sib ->
                            val encId = FocusGoalFilter.encodeSubtaskFocusId(sib.id)
                            val selected = encId in selectedPrereqIds
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                border = if (selected) {
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                                } else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { toggleNode(encId) }
                                    .testTag("prereq_subtask_option_${sib.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Checkbox(
                                        checked = selected,
                                        onCheckedChange = { toggleNode(encId) }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = sib.title.ifBlank { "(无标题子任务)" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val subMeta = buildList {
                                            if (sib.isDone) add("已完成")
                                            sib.dueAt?.let { add(DateTimeUtil.formatTaskDue(it, sib.isAllDay)) }
                                        }.joinToString(" · ")
                                        if (subMeta.isNotEmpty()) {
                                            Text(
                                                text = subMeta,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (parentGroups.isNotEmpty()) {
                        item(key = "section_parents_header") {
                            Text(
                                text = if (currentParentTaskId != null) "其他父任务及其子任务" else "父任务及其子任务",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = if (siblingSubtasks.isNotEmpty()) 6.dp else 2.dp, bottom = 2.dp)
                            )
                        }
                        items(parentGroups, key = { "parent_${it.parent.id}" }) { group ->
                            val parent = group.parent
                            val parentSelected = parent.id in selectedPrereqIds
                            val hasChildren = group.subtasks.isNotEmpty()
                            val autoExpanded = (q.isNotEmpty() && !group.parentMatchesQuery && hasChildren) ||
                                group.selectedChildCount > 0
                            val isExpanded = if (parent.id in collapsedParentIds) {
                                false
                            } else {
                                parent.id in expandedParentIds || autoExpanded
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (parentSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (group.parentSelectable) {
                                                    toggleNode(parent.id)
                                                } else if (hasChildren) {
                                                    toggleParentExpanded(parent.id, isExpanded)
                                                }
                                            }
                                            .padding(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
                                            .testTag("prereq_option_${parent.id}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (group.parentSelectable) {
                                            Checkbox(
                                                checked = parentSelected,
                                                onCheckedChange = { toggleNode(parent.id) }
                                            )
                                        } else {
                                            Spacer(Modifier.width(12.dp))
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = parent.title.ifBlank { "(无标题)" },
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (parentSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val metaText = buildList {
                                                if (parent.status == TaskStatus.DONE) add("已完成")
                                                parent.dueAt?.let { add(DateTimeUtil.formatTaskDue(it, parent.isAllDay)) }
                                                if (group.selectedChildCount > 0) {
                                                    add("已选 ${group.selectedChildCount} 个子任务")
                                                } else if (hasChildren) {
                                                    add("${group.subtasks.size} 个子任务可选")
                                                }
                                            }.joinToString(" · ")
                                            if (metaText.isNotEmpty()) {
                                                Text(
                                                    text = metaText,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (group.selectedChildCount > 0) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    }
                                                )
                                            }
                                        }
                                        if (hasChildren) {
                                            IconButton(
                                                onClick = { toggleParentExpanded(parent.id, isExpanded) },
                                                modifier = Modifier.testTag("prereq_expand_parent_${parent.id}")
                                            ) {
                                                Icon(
                                                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                                    contentDescription = if (isExpanded) "收起子任务" else "展开子任务",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }

                                    if (isExpanded && hasChildren) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 24.dp, end = 10.dp, bottom = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            group.subtasks.forEach { sub ->
                                                val encId = FocusGoalFilter.encodeSubtaskFocusId(sub.id)
                                                val subSelected = encId in selectedPrereqIds
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = if (subSelected) {
                                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                                    } else {
                                                        MaterialTheme.colorScheme.surfaceContainer
                                                    },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable { toggleNode(encId) }
                                                        .testTag("prereq_subtask_option_${sub.id}")
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .width(2.dp)
                                                                .height(18.dp)
                                                                .background(
                                                                    MaterialTheme.colorScheme.primary.copy(
                                                                        alpha = if (subSelected) 0.85f else 0.35f
                                                                    ),
                                                                    RoundedCornerShape(2.dp)
                                                                )
                                                        )
                                                        Checkbox(
                                                            checked = subSelected,
                                                            onCheckedChange = { toggleNode(encId) }
                                                        )
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = sub.title.ifBlank { "(无标题子任务)" },
                                                                style = MaterialTheme.typography.bodySmall,
                                                                fontWeight = if (subSelected) FontWeight.SemiBold else FontWeight.Normal,
                                                                maxLines = 2,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            val subMeta = buildList {
                                                                add("子任务")
                                                                if (sub.isDone) add("已完成")
                                                                sub.dueAt?.let { add(DateTimeUtil.formatTaskDue(it, sub.isAllDay)) }
                                                            }.joinToString(" · ")
                                                            Text(
                                                                text = subMeta,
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
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("prerequisite_done_btn")
                ) {
                    Text(if (selectedPrereqIds.isEmpty()) "完成" else "确定 (${selectedPrereqIds.size})")
                }
            }
        }
    }
}
