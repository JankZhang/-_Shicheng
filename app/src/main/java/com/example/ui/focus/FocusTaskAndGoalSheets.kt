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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.FocusGoalFilter
import com.example.data.local.SubtaskEntity
import com.example.data.local.TaskEntity
import com.example.data.local.TaskStatus
import com.example.system.TaskFocusLaunchMode
import com.example.system.TaskFocusLaunchRequest
import com.example.ui.components.TintedIconBadge
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandIndigo
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.shichengTonalFilterChipColors

/**
 * BottomSheet launched from a Task allowing the user to start focus in
 * Pomodoro, Stopwatch (正计时), or Countdown (倒计时) mode.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskFocusModePickerSheet(
    taskId: Long,
    taskTitle: String,
    pomodoroMinutes: Int,
    isExcludedFromDailyGoal: Boolean,
    onDismiss: () -> Unit,
    onLaunch: (TaskFocusLaunchRequest) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var countdownMins by rememberSaveable { mutableIntStateOf(20) }
    var customMinText by rememberSaveable { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 6.dp)
                .testTag("task_focus_mode_picker_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "选择任务专注模式",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "关联任务：${taskTitle.ifBlank { "未命名任务" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isExcludedFromDailyGoal) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "不计今日目标",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            // Option 0: 5-Minute Micro-Start (anti-procrastination warm-up)
            FocusModeOptionCard(
                icon = Icons.Default.Bolt,
                tint = BrandAmber,
                title = "先做 5 分钟（防拖延微启动）",
                subtitle = "零压力破冰，5 分钟后可顺势续跑番茄钟",
                actionLabel = "破冰",
                testTag = "task_focus_mode_micro_5min",
                onClick = {
                    onLaunch(
                        TaskFocusLaunchRequest(
                            taskId = taskId,
                            taskTitle = taskTitle,
                            mode = TaskFocusLaunchMode.MICRO_5_MIN,
                            countdownMinutes = 5
                        )
                    )
                }
            )

            // Option 1: Pomodoro
            FocusModeOptionCard(
                icon = Icons.Default.LocalFireDepartment,
                tint = BrandIndigo,
                title = "番茄钟专注",
                subtitle = "$pomodoroMinutes 分钟专注",
                actionLabel = "开始",
                testTag = "task_focus_mode_pomodoro",
                onClick = {
                    onLaunch(
                        TaskFocusLaunchRequest(
                            taskId = taskId,
                            taskTitle = taskTitle,
                            mode = TaskFocusLaunchMode.POMODORO
                        )
                    )
                }
            )

            // Option 2: Stopwatch
            FocusModeOptionCard(
                icon = Icons.Default.Timer,
                tint = BrandTeal,
                title = "正计时",
                subtitle = "自由向上累计",
                actionLabel = "开始",
                testTag = "task_focus_mode_stopwatch",
                onClick = {
                    onLaunch(
                        TaskFocusLaunchRequest(
                            taskId = taskId,
                            taskTitle = taskTitle,
                            mode = TaskFocusLaunchMode.STOPWATCH
                        )
                    )
                }
            )

            // Option 3: Countdown with presets & custom minutes
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TintedIconBadge(
                            icon = Icons.Default.HourglassBottom,
                            tint = BrandAmber,
                            size = 38.dp,
                            iconSize = 20.dp,
                            cornerRadius = 11.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "倒计时",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "自定义时长",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(5, 10, 15, 20, 30, 45, 60).forEach { m ->
                            FilterChip(
                                selected = customMinText.isBlank() && countdownMins == m,
                                onClick = {
                                    countdownMins = m
                                    customMinText = ""
                                },
                                label = { Text("${m}分") },
                                border = null,
                                colors = shichengTonalFilterChipColors()
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = customMinText,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }.take(3)
                                customMinText = digits
                                digits.toIntOrNull()?.takeIf { it in 1..360 }?.let { countdownMins = it }
                            },
                            placeholder = { Text("自定义分钟（默认 ${countdownMins}）") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val resolved = (customMinText.toIntOrNull() ?: countdownMins).coerceIn(1, 360)
                                onLaunch(
                                    TaskFocusLaunchRequest(
                                        taskId = taskId,
                                        taskTitle = taskTitle,
                                        mode = TaskFocusLaunchMode.COUNTDOWN,
                                        countdownMinutes = resolved
                                    )
                                )
                            },
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("task_focus_mode_countdown")
                        ) {
                            Text("开始", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun FocusModeOptionCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    actionLabel: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .testTag(testTag)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TintedIconBadge(
                icon = icon,
                tint = tint,
                size = 38.dp,
                iconSize = 20.dp,
                cornerRadius = 11.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FilledTonalButton(
                onClick = onClick,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(actionLabel, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/**
 * BottomSheet opened inside FocusScreen so users can bind or switch any unfinished task
 * before starting Pomodoro, Stopwatch, or Countdown right from the Focus tab.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusBindTaskPickerSheet(
    tasks: List<TaskEntity>,
    subtasksByTask: Map<Long, List<SubtaskEntity>> = emptyMap(),
    currentBoundTaskId: Long?,
    currentBoundTaskTitle: String? = null,
    excludedTaskIds: Set<Long>,
    excludedKeywords: Set<String>,
    onSelectTask: (Long?, String?) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by rememberSaveable { mutableStateOf("") }

    val selectableSubtasksByTask = remember(subtasksByTask) {
        subtasksByTask.mapValues { (_, subs) ->
            subs.filter { !it.isDone }.sortedBy { it.sortOrder }
        }
    }
    val activeTasks = remember(tasks, selectableSubtasksByTask, query) {
        val q = query.trim()
        tasks
            .filter {
                !it.isNote && (
                    it.status == TaskStatus.TODO ||
                        (it.status == TaskStatus.DONE && selectableSubtasksByTask[it.id].orEmpty().isNotEmpty())
                )
            }
            .filter { t ->
                if (q.isEmpty()) true
                else {
                    t.title.contains(q, ignoreCase = true) ||
                        t.tagsCsv.contains(q, ignoreCase = true) ||
                        selectableSubtasksByTask[t.id].orEmpty().any { it.title.contains(q, ignoreCase = true) }
                }
            }
            .sortedWith(
                compareBy<TaskEntity> { it.status != TaskStatus.TODO }
                    .thenByDescending { it.isPinned }
                    .thenBy { it.dueAt ?: Long.MAX_VALUE }
            )
    }
    val boundSubtaskId = remember(currentBoundTaskId) {
        FocusGoalFilter.decodeSubtaskId(currentBoundTaskId)
    }
    val expandedParentIds = remember(currentBoundTaskId, currentBoundTaskTitle, query, selectableSubtasksByTask) {
        mutableStateMapOf<Long, Boolean>().apply {
            if (boundSubtaskId != null) {
                val ownerTaskId = selectableSubtasksByTask.entries
                    .firstOrNull { (_, subs) -> subs.any { it.id == boundSubtaskId } }
                    ?.key
                if (ownerTaskId != null) {
                    put(ownerTaskId, true)
                }
            } else if (currentBoundTaskId != null && currentBoundTaskTitle?.contains(" · ") == true) {
                put(currentBoundTaskId, true)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 6.dp)
                .testTag("focus_bind_task_sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("关联专注任务", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        "支持选择父任务或展开选择子任务，三模式通用",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (currentBoundTaskId != null) {
                    TextButton(onClick = { onSelectTask(null, null); onDismiss() }) {
                        Text("解除关联")
                    }
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("搜索待办任务、子任务或标签") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "清除搜索")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (activeTasks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (query.isBlank()) "暂无待办任务，可直接在下方开始自由专注" else "未找到匹配的任务",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    items(activeTasks, key = { it.id }) { task ->
                        val q = query.trim()
                        val allTaskSubs = selectableSubtasksByTask[task.id].orEmpty()
                        val matchedSubHit = q.isNotEmpty() && allTaskSubs.any { it.title.contains(q, ignoreCase = true) }
                        val visibleSubs = if (matchedSubHit) {
                            allTaskSubs.filter { it.title.contains(q, ignoreCase = true) }
                        } else allTaskSubs
                        val parentSelectable = task.status == TaskStatus.TODO
                        val isExpanded = expandedParentIds[task.id] ?: (matchedSubHit || !parentSelectable)
                        val selected = parentSelectable && boundSubtaskId == null && task.id == currentBoundTaskId
                        val excluded = FocusGoalFilter.isTaskExcludedFromDailyGoal(
                            taskId = task.id,
                            title = task.title,
                            tagsCsv = task.tagsCsv,
                            excludedTaskIds = excludedTaskIds,
                            excludedKeywords = excludedKeywords
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        if (parentSelectable) {
                                            onSelectTask(task.id, task.title)
                                            onDismiss()
                                        } else {
                                            expandedParentIds[task.id] = !isExpanded
                                        }
                                    }
                                    .testTag("focus_bind_task_${task.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = when {
                                            selected -> Icons.Default.CheckCircle
                                            !parentSelectable -> Icons.Default.CheckCircle
                                            else -> Icons.Default.RadioButtonUnchecked
                                        },
                                        contentDescription = null,
                                        tint = when {
                                            selected -> MaterialTheme.colorScheme.primary
                                            !parentSelectable -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = task.title.ifBlank { "(无标题)" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (parentSelectable) MaterialTheme.colorScheme.onSurface
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!parentSelectable) {
                                            Text(
                                                text = "已完成父任务 · 可选择下方子任务",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        } else if (task.tagsCsv.isNotBlank()) {
                                            Text(
                                                text = task.tagsCsv.split(",").filter { it.isNotBlank() }.joinToString(" ") { "#$it" },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (excluded) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.secondaryContainer
                                        ) {
                                            Text(
                                                text = "不计目标",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (allTaskSubs.isNotEmpty()) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.8f),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { expandedParentIds[task.id] = !isExpanded }
                                                .testTag("focus_bind_expand_subs_${task.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = "子任务 ${allTaskSubs.size}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Icon(
                                                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                                    contentDescription = if (isExpanded) "收起子任务" else "展开子任务",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (visibleSubs.isNotEmpty() && isExpanded) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 18.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    visibleSubs.forEach { sub ->
                                        val combinedTitle = if (task.title.isNotBlank()) {
                                            "${sub.title.ifBlank { "子任务" }} · ${task.title}"
                                        } else {
                                            sub.title.ifBlank { "专注子任务" }
                                        }
                                        val encodedSubId = FocusGoalFilter.encodeSubtaskFocusId(sub.id)
                                        val subSelected = encodedSubId == currentBoundTaskId
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (subSelected) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surfaceContainerLowest,
                                            border = BorderStroke(
                                                width = 1.dp,
                                                color = if (subSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable {
                                                    onSelectTask(encodedSubId, combinedTitle)
                                                    onDismiss()
                                                }
                                                .testTag("focus_bind_sub_${sub.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (subSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                                    contentDescription = null,
                                                    tint = if (subSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = sub.title.ifBlank { "(无标题子任务)" },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = if (subSelected) FontWeight.Bold else FontWeight.Normal,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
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
        }
    }
}

/**
 * BottomSheet to configure which tasks or keywords (e.g. 吃饭、洗澡、家务) are
 * recorded in focus history but excluded from Today's Focus Goal statistics.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusGoalExclusionSheet(
    tasks: List<TaskEntity>,
    subtasks: List<SubtaskEntity> = emptyList(),
    excludedTaskIds: Set<Long>,
    excludedKeywords: Set<String>,
    onToggleKeyword: (String) -> Unit,
    onAddKeyword: (String) -> Unit,
    onToggleTask: (Long, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var customKeyword by rememberSaveable { mutableStateOf("") }
    var taskSearch by rememberSaveable { mutableStateOf("") }

    data class ExclusionCandidate(
        val id: Long,
        val title: String,
        val subtitlePrefix: String?,
        val tagsCsv: String,
        val explicitExcluded: Boolean,
        val inheritedParentExcluded: Boolean,
        val matchedKeyword: String?,
        val isDone: Boolean,
        val updatedAt: Long
    )

    val activeTaskMap = remember(tasks) {
        tasks.filter {
            !it.isNote &&
                it.status != TaskStatus.TRASHED &&
                it.status != TaskStatus.PURGED_HIDDEN &&
                it.status != TaskStatus.ARCHIVED
        }.associateBy { it.id }
    }

    val allCandidates = remember(activeTaskMap, subtasks, excludedTaskIds, excludedKeywords) {
        val list = mutableListOf<ExclusionCandidate>()
        activeTaskMap.values.forEach { t ->
            list.add(
                ExclusionCandidate(
                    id = t.id,
                    title = t.title.ifBlank { "(无标题)" },
                    subtitlePrefix = null,
                    tagsCsv = t.tagsCsv,
                    explicitExcluded = t.id in excludedTaskIds,
                    inheritedParentExcluded = false,
                    matchedKeyword = FocusGoalFilter.matchingExcludedKeyword(t.title, t.tagsCsv, excludedKeywords),
                    isDone = t.status != TaskStatus.TODO,
                    updatedAt = t.updatedAt
                )
            )
        }
        subtasks.forEach { sub ->
            val parent = activeTaskMap[sub.taskId] ?: return@forEach
            val encodedId = FocusGoalFilter.encodeSubtaskFocusId(sub.id)
            val explicit = sub.excludeFromFocusGoal || encodedId in excludedTaskIds
            val parentExcluded = parent.id in excludedTaskIds ||
                FocusGoalFilter.matchingExcludedKeyword(parent.title, parent.tagsCsv, excludedKeywords) != null
            val matchedKw = FocusGoalFilter.matchingExcludedKeyword(sub.title, sub.tagsCsv, excludedKeywords)
            list.add(
                ExclusionCandidate(
                    id = encodedId,
                    title = sub.title.ifBlank { "(无标题子任务)" },
                    subtitlePrefix = "子任务 · ${parent.title.ifBlank { "(无标题)" }}",
                    tagsCsv = sub.tagsCsv,
                    explicitExcluded = explicit,
                    inheritedParentExcluded = parentExcluded,
                    matchedKeyword = matchedKw,
                    isDone = sub.isDone,
                    updatedAt = sub.updatedAt
                )
            )
        }
        list
    }

    val activeExplicitCount = remember(allCandidates) {
        allCandidates.count { it.explicitExcluded }
    }

    val candidateRows = remember(allCandidates, taskSearch) {
        val q = taskSearch.trim()
        allCandidates
            .filter { row ->
                if (q.isEmpty()) {
                    // Without search query, show all main tasks plus any explicitly excluded subtasks so the list stays uncluttered
                    row.subtitlePrefix == null || row.explicitExcluded
                } else {
                    row.title.contains(q, ignoreCase = true) ||
                        row.tagsCsv.contains(q, ignoreCase = true) ||
                        (row.subtitlePrefix?.contains(q, ignoreCase = true) == true)
                }
            }
            .sortedWith(
                compareByDescending<ExclusionCandidate> { it.explicitExcluded }
                    .thenBy { it.subtitlePrefix != null }
                    .thenBy { it.isDone }
                    .thenByDescending { it.updatedAt }
            )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 6.dp)
                .testTag("focus_goal_exclusion_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "今日专注目标排除规则",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "符合下方关键词或手动勾选的任务/子任务，专注后仍会完整保存至「专注历史明细」与「月度热力表」，但不会计入「今日专注目标」进度。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Section 1: Keywords / Tags
            Text(
                text = "按标题 / 标签关键词自动排除",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val allKeywords = (FocusGoalFilter.SUGGESTED_KEYWORDS + excludedKeywords).distinct()
                allKeywords.forEach { kw ->
                    val selected = kw in excludedKeywords
                    FilterChip(
                        selected = selected,
                        onClick = { onToggleKeyword(kw) },
                        label = { Text(kw) },
                        leadingIcon = if (selected) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        border = null,
                        colors = shichengTonalFilterChipColors()
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = customKeyword,
                    onValueChange = { customKeyword = it },
                    placeholder = { Text("添加自定义关键词（如：买菜、散步）") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    enabled = customKeyword.trim().isNotEmpty(),
                    onClick = {
                        val kw = customKeyword.trim()
                        customKeyword = ""
                        onAddKeyword(kw)
                    },
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("focus_goal_add_keyword_btn")
                ) {
                    Text("添加")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            // Section 2: Per-task & subtask toggles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "按具体任务 / 子任务单独排除",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "已选 $activeExplicitCount 项",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            OutlinedTextField(
                value = taskSearch,
                onValueChange = { taskSearch = it },
                placeholder = { Text("筛选任务或子任务...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (candidateRows.isEmpty()) {
                Text(
                    text = "暂无可筛选的任务",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = 14.dp)
                ) {
                    items(candidateRows, key = { it.id }) { row ->
                        val explicit = row.explicitExcluded
                        val matchedKw = row.matchedKeyword
                        val lockedByAuto = (matchedKw != null || row.inheritedParentExcluded) && !explicit
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !lockedByAuto) { onToggleTask(row.id, !explicit) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = row.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val statusHint = when {
                                        explicit && matchedKw != null -> "已手动排除 · 同时命中关键词「$matchedKw」"
                                        explicit -> "已手动排除，不计入今日目标"
                                        row.inheritedParentExcluded -> "随所属父任务自动排除"
                                        matchedKw != null -> "已自动命中关键词「$matchedKw」"
                                        else -> "默认计入今日专注目标"
                                    }
                                    val fullHint = if (row.subtitlePrefix != null) {
                                        "${row.subtitlePrefix} · $statusHint"
                                    } else {
                                        statusHint
                                    }
                                    Text(
                                        text = fullHint,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (explicit || matchedKw != null || row.inheritedParentExcluded) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Switch(
                                    checked = explicit || matchedKw != null || row.inheritedParentExcluded,
                                    enabled = !lockedByAuto,
                                    onCheckedChange = { checked -> onToggleTask(row.id, checked) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
