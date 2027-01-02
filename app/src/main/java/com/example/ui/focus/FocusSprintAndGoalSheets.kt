package com.example.ui.focus

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.FocusGoalFilter
import com.example.core.MitTargetId
import com.example.data.local.SubtaskEntity
import com.example.data.local.TaskEntity
import com.example.data.local.TaskStatus
import com.example.system.SprintQueueItem
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.FocusMidnightTop
import com.example.ui.theme.HeroGoldWarm
import kotlinx.coroutines.delay

private val MICRO_GOAL_PRESETS = listOf(
    "写完开头 300 字",
    "搞定当前 2 道例题",
    "整理完核心提纲",
    "把最难的那一步跑通"
)

/**
 * Lightweight dialog to set an optional 1-line micro-goal for the upcoming focus session.
 */
@Composable
fun FocusMicroGoalDialog(
    initialGoal: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(initialGoal) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("本轮专注一句话小目标") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "明确本轮具体要交付的小产出，能显著降低中途走神和无所适从感。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(50) },
                    placeholder = { Text("例如：写完第三节草稿 / 读完 15 页") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("focus_micro_goal_input")
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MICRO_GOAL_PRESETS.forEach { preset ->
                        AssistChip(
                            onClick = { text = preset },
                            label = { Text(preset, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(text.trim()) },
                modifier = Modifier.testTag("focus_micro_goal_confirm")
            ) {
                Text("确定")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (initialGoal.isNotBlank()) {
                    TextButton(onClick = { onConfirm("") }) {
                        Text("清除")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("取消")
                }
            }
        }
    )
}

/**
 * ModalBottomSheet for assembling a 2–5 task Sprint Queue (专注任务连跑 / 冲刺串烧).
 */
private data class SprintSelectableEntry(
    val mitId: Long,
    val taskId: Long,
    val title: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusSprintQueueSheet(
    candidateTasks: List<TaskEntity>,
    subtasksByTask: Map<Long, List<SubtaskEntity>> = emptyMap(),
    mitIds: Set<Long>,
    lockedNodeIds: Set<Long> = emptySet(),
    onStartSprint: (List<SprintQueueItem>) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val mitParentTaskIds = remember(mitIds, subtasksByTask) {
        buildSet {
            mitIds.forEach { rawId ->
                if (MitTargetId.isTask(rawId)) {
                    add(rawId)
                } else {
                    val subId = MitTargetId.subtaskIdOrNull(rawId)
                    if (subId != null) {
                        subtasksByTask.entries.firstOrNull { (_, subs) -> subs.any { it.id == subId } }
                            ?.key?.let { add(it) }
                    }
                }
            }
        }
    }
    val rawSelectableSubtasksByTask = remember(subtasksByTask) {
        subtasksByTask.mapValues { (_, subs) ->
            subs.filter { !it.isDone }.sortedBy { it.sortOrder }
        }
    }
    val orderedCandidates = remember(candidateTasks, mitParentTaskIds, rawSelectableSubtasksByTask) {
        candidateTasks
            .filter {
                !it.isNote && (
                    it.status == TaskStatus.TODO ||
                        (it.status == TaskStatus.DONE && rawSelectableSubtasksByTask[it.id].orEmpty().isNotEmpty())
                )
            }
            .sortedWith(
                compareByDescending<TaskEntity> { it.id in mitParentTaskIds }
                    .thenBy { it.status != TaskStatus.TODO }
                    .thenByDescending { it.effectivePriority() }
                    .thenBy { it.dueAt ?: Long.MAX_VALUE }
            )
            .take(20)
    }
    val selectableSubtasksByTask = remember(orderedCandidates, rawSelectableSubtasksByTask) {
        orderedCandidates.associate { task ->
            task.id to rawSelectableSubtasksByTask[task.id].orEmpty()
        }
    }
    val totalSelectableCount = remember(orderedCandidates, selectableSubtasksByTask) {
        orderedCandidates.count { it.status == TaskStatus.TODO } + selectableSubtasksByTask.values.sumOf { it.size }
    }
    val selectedOrder = remember(orderedCandidates, selectableSubtasksByTask, mitIds, lockedNodeIds) {
        mutableStateListOf<SprintSelectableEntry>().apply {
            val defaults = buildList {
                orderedCandidates.forEach { task ->
                    if (task.status == TaskStatus.TODO && task.id in mitIds && task.id !in lockedNodeIds) {
                        add(SprintSelectableEntry(task.id, task.id, task.title.ifBlank { "专注任务" }))
                    }
                    selectableSubtasksByTask[task.id].orEmpty().forEach { sub ->
                        val subMitId = MitTargetId.forSubtask(sub.id)
                        val subFocusId = FocusGoalFilter.encodeSubtaskFocusId(sub.id)
                        if (subMitId in mitIds && subFocusId !in lockedNodeIds) {
                            val combined = if (task.title.isNotBlank()) {
                                "${sub.title.ifBlank { "子任务" }} · ${task.title}"
                            } else {
                                sub.title.ifBlank { "专注子任务" }
                            }
                            add(SprintSelectableEntry(subMitId, subFocusId, combined))
                        }
                    }
                }
            }.take(3)
            if (defaults.size >= 2) addAll(defaults)
        }
    }
    val expandedParentIds = remember(orderedCandidates, selectableSubtasksByTask, mitIds) {
        mutableStateMapOf<Long, Boolean>().apply {
            orderedCandidates.forEach { task ->
                val subs = selectableSubtasksByTask[task.id].orEmpty()
                if (task.status == TaskStatus.DONE || subs.any { MitTargetId.forSubtask(it.id) in mitIds }) {
                    put(task.id, true)
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
                .testTag("focus_sprint_queue_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "专注任务连跑（冲刺串烧）",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "按顺序勾选 2~5 项任务或子任务，每轮结束后 5 秒自动切入下一项",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "关闭连跑配置")
                }
            }

            if (totalSelectableCount < 2) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "当前未完成任务少于 2 项，先去添加几条待办即可开启连跑冲刺。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(orderedCandidates, key = { it.id }) { task ->
                        val parentSelectable = task.status == TaskStatus.TODO
                        val idx = if (parentSelectable) selectedOrder.indexOfFirst { it.mitId == task.id } else -1
                        val picked = idx >= 0
                        val isTaskLocked = parentSelectable && task.id in lockedNodeIds
                        val taskSubs = selectableSubtasksByTask[task.id].orEmpty()
                        val selectedSubCount = taskSubs.count { sub ->
                            val sid = MitTargetId.forSubtask(sub.id)
                            selectedOrder.any { it.mitId == sid }
                        }
                        val isExpanded = expandedParentIds[task.id] == true
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (picked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                else MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (!parentSelectable) {
                                            expandedParentIds[task.id] = !isExpanded
                                        } else if (picked) {
                                            selectedOrder.removeAt(idx)
                                        } else if (selectedOrder.size < 5) {
                                            selectedOrder.add(
                                                SprintSelectableEntry(
                                                    mitId = task.id,
                                                    taskId = task.id,
                                                    title = task.title.ifBlank { "专注任务" }
                                                )
                                            )
                                        }
                                    }
                                    .testTag("sprint_pick_task_${task.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (picked) {
                                                Text(
                                                    text = "${idx + 1}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onPrimary
                                                )
                                            } else if (!parentSelectable) {
                                                Icon(
                                                    imageVector = Icons.Default.CheckCircle,
                                                    contentDescription = "已完成父任务",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            } else if (isTaskLocked) {
                                                Icon(
                                                    imageVector = Icons.Default.Lock,
                                                    contentDescription = "受前置任务锁定",
                                                    tint = BrandAmber,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = task.title.ifBlank { "(无标题)" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                            color = when {
                                                !parentSelectable -> MaterialTheme.colorScheme.onSurfaceVariant
                                                isTaskLocked && !picked -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                                else -> MaterialTheme.colorScheme.onSurface
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!parentSelectable || task.id in mitIds || isTaskLocked) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (!parentSelectable) {
                                                    Text(
                                                        text = "已完成父任务",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                if (parentSelectable && task.id in mitIds) {
                                                    Text(
                                                        text = "今日焦点",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = BrandAmber
                                                    )
                                                }
                                                if (isTaskLocked) {
                                                    Text(
                                                        text = "前置未完成",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (taskSubs.isNotEmpty()) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (selectedSubCount > 0) {
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.8f)
                                            },
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { expandedParentIds[task.id] = !isExpanded }
                                                .testTag("sprint_expand_subs_${task.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = if (selectedSubCount > 0) "子任务 $selectedSubCount/${taskSubs.size}" else "子任务 ${taskSubs.size}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (selectedSubCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Icon(
                                                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                                    contentDescription = if (isExpanded) "收起子任务" else "展开子任务",
                                                    tint = if (selectedSubCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (taskSubs.isNotEmpty() && isExpanded) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 18.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    taskSubs.forEach { sub ->
                                        val subMitId = MitTargetId.forSubtask(sub.id)
                                        val subFocusId = FocusGoalFilter.encodeSubtaskFocusId(sub.id)
                                        val subIdx = selectedOrder.indexOfFirst { it.mitId == subMitId }
                                        val subPicked = subIdx >= 0
                                        val isSubMit = subMitId in mitIds
                                        val isSubLocked = subFocusId in lockedNodeIds
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (subPicked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                            else MaterialTheme.colorScheme.surfaceContainerLowest,
                                            border = BorderStroke(
                                                width = 1.dp,
                                                color = if (subPicked) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable {
                                                    if (subPicked) {
                                                        selectedOrder.removeAt(subIdx)
                                                    } else if (selectedOrder.size < 5) {
                                                        val combined = if (task.title.isNotBlank()) {
                                                            "${sub.title.ifBlank { "子任务" }} · ${task.title}"
                                                        } else {
                                                            sub.title.ifBlank { "专注子任务" }
                                                        }
                                                        selectedOrder.add(
                                                            SprintSelectableEntry(
                                                                mitId = subMitId,
                                                                taskId = subFocusId,
                                                                title = combined
                                                            )
                                                        )
                                                    }
                                                }
                                                .testTag("sprint_pick_sub_${sub.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = if (subPicked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow,
                                                    modifier = Modifier.size(20.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        if (subPicked) {
                                                            Text(
                                                                text = "${subIdx + 1}",
                                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                                fontWeight = FontWeight.Bold,
                                                                color = MaterialTheme.colorScheme.onPrimary
                                                            )
                                                        } else if (isSubLocked) {
                                                            Icon(
                                                                imageVector = Icons.Default.Lock,
                                                                contentDescription = "受前置任务锁定",
                                                                tint = BrandAmber,
                                                                modifier = Modifier.size(11.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = sub.title.ifBlank { "(无标题子任务)" },
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = if (subPicked) FontWeight.SemiBold else FontWeight.Normal,
                                                        color = if (isSubLocked && !subPicked) {
                                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurface
                                                        },
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (isSubMit || isSubLocked) {
                                                        Row(
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            if (isSubMit) {
                                                                Text(
                                                                    text = "今日焦点 · 子任务",
                                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                                    color = BrandAmber
                                                                )
                                                            }
                                                            if (isSubLocked) {
                                                                Text(
                                                                    text = "前置未完成",
                                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                                    color = MaterialTheme.colorScheme.error
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                                                ) {
                                                    Text(
                                                        text = "子任务",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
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

            if (selectedOrder.firstOrNull()?.taskId in lockedNodeIds) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "队列第 1 项受前置任务锁定，请先勾选前置任务排在首位或解除锁定。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            Button(
                onClick = {
                    val items = selectedOrder.map {
                        SprintQueueItem(taskId = it.taskId, taskTitle = it.title.ifBlank { "专注任务" })
                    }
                    onStartSprint(items)
                },
                enabled = selectedOrder.size >= 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("focus_sprint_start_confirm")
            ) {
                Icon(Icons.Default.FastForward, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (selectedOrder.size >= 2) "开始连跑冲刺（${selectedOrder.size} 项）" else "请至少勾选 2 项任务或子任务",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * 5-second auto-advance sprint countdown card shown on FocusScreen & FocusFullscreenOverlay
 * when a round completes with remaining items in the Sprint Queue.
 */
@Composable
fun FocusSprintAutoAdvanceBar(
    currentStepIndex: Int,
    totalSteps: Int,
    nextTaskTitle: String,
    completedAtKey: Long,
    onAdvanceNow: () -> Unit,
    onStopSprint: () -> Unit,
    modifier: Modifier = Modifier
) {
    var secondsLeft by remember(completedAtKey, nextTaskTitle) { mutableIntStateOf(5) }

    LaunchedEffect(completedAtKey, nextTaskTitle) {
        for (s in 5 downTo 1) {
            secondsLeft = s
            delay(1_000L)
        }
        onAdvanceNow()
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = HeroGoldWarm.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, HeroGoldWarm.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("focus_sprint_auto_advance_bar")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.FastForward,
                    contentDescription = null,
                    tint = HeroGoldWarm,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "连跑 ${currentStepIndex + 1}/$totalSteps 完成 · ${secondsLeft}s 后自动切入下一项",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = HeroGoldWarm
                )
            }
            Text(
                text = "下一项：$nextTaskTitle",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.92f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onAdvanceNow,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HeroGoldWarm,
                        contentColor = FocusMidnightTop
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .testTag("focus_sprint_advance_now")
                ) {
                    Text("立即切下一项", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onStopSprint,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("focus_sprint_stop_button")
                ) {
                    Text("停止连跑", style = MaterialTheme.typography.labelMedium, color = Color.White)
                }
            }
        }
    }
}
