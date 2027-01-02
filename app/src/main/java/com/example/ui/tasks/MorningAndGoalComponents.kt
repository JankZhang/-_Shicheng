package com.example.ui.tasks

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.example.core.DayLoadEstimate
import com.example.core.GoalTractionInfo
import com.example.core.MitTargetId
import com.example.core.MorningEnergyLevel
import com.example.core.TodayMitItem
import com.example.data.local.SubtaskEntity
import com.example.data.local.TaskEntity
import com.example.data.local.TaskStatus
import com.example.ui.components.EditorialSurfaceCard
import com.example.ui.components.pressScale
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandIndigo
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.LocalShichengAtmosphere
import java.util.Locale

/**
 * Compact 1-line Goal Traction Strip linking a pinned Countdown to weekly focus & task momentum.
 * Reusable across TasksHomeScreen and FocusScreen.
 */
@Composable
fun GoalTractionBanner(
    info: GoalTractionInfo,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = remember(info.colorArgb) { Color(info.colorArgb) }
    val dayText = when {
        info.daysRemaining > 0 -> "还有 ${info.daysRemaining} 天"
        info.daysRemaining == 0 -> "就是今天！"
        else -> "已过去 ${-info.daysRemaining} 天"
    }
    val focusLabel = if (info.weekFocusMinutes >= 60) {
        String.format(Locale.getDefault(), "%.1fh", info.weekFocusMinutes / 60f)
    } else {
        "${info.weekFocusMinutes}m"
    }
    val scopeSuffix = if (info.linkTag.isNotBlank()) " (#${info.linkTag})" else ""

    EditorialSurfaceCard(
        containerColor = accent.copy(alpha = if (LocalShichengAtmosphere.current.isDark) 0.16f else 0.09f),
        borderColor = accent.copy(alpha = 0.28f),
        cornerRadius = 16.dp,
        modifier = modifier
            .fillMaxWidth()
            .pressScale()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("goal_traction_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = accent.copy(alpha = 0.18f),
                modifier = Modifier.size(30.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(info.icon, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "距离「${info.title}」$dayText",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "本周已专注 $focusLabel · 完成 ${info.weekCompletedRelatedTasks} 项任务$scopeSuffix",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = "查看目标倒计时",
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * Lightweight 30-second Morning Start entry banner on Today view.
 */
@Composable
fun MorningStartBanner(
    dayLoad: DayLoadEstimate,
    onOpenMorningSheet: () -> Unit,
    onDismissToday: () -> Unit,
    modifier: Modifier = Modifier
) {
    val freeHours = String.format(Locale.getDefault(), "%.1f", dayLoad.freeMinutes / 60f)
    EditorialSurfaceCard(
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
        cornerRadius = 18.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("morning_start_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenMorningSheet)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = BrandAmber.copy(alpha = 0.18f),
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.WbSunny,
                        contentDescription = "晨间定调",
                        tint = Color(0xFFD97706),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "晨间 30 秒定调 · 开启今日节奏",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "今日白天空闲约 ${freeHours}h · 选定精力状态与核心主线",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FilledTonalButton(
                onClick = onOpenMorningSheet,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier
                    .height(32.dp)
                    .testTag("morning_start_open_button")
            ) {
                Text("定调", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
            IconButton(
                onClick = onDismissToday,
                modifier = Modifier
                    .testTag("morning_start_dismiss_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "今天不再提示晨间定调",
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * 30-second Morning Start Ritual ModalBottomSheet:
 * 1) Pick today's energy level (Low / Steady / High)
 * 2) See realistic daytime load (calendar events + courses vs free hours)
 * 3) Quickly check 1~3 Today MIT tasks
 * 4) Optionally apply energy-matched Pomodoro duration in 1 tap
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MorningStartSheet(
    initialEnergy: MorningEnergyLevel,
    dayLoad: DayLoadEstimate,
    candidateTasks: List<TaskEntity>,
    subtasksByTask: Map<Long, List<SubtaskEntity>> = emptyMap(),
    initialMitIds: List<Long>,
    lockedDoneItems: List<TodayMitItem> = emptyList(),
    lockedDeletedSnapshots: List<com.example.core.MitCompletedSnapshot> = emptyList(),
    currentPomodoroMinutes: Int,
    onConfirm: (energy: MorningEnergyLevel, selectedMitIds: List<Long>, applyPomodoroMin: Int?) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedEnergy by remember { mutableStateOf(initialEnergy) }
    val lockedIds = remember(lockedDoneItems, lockedDeletedSnapshots) {
        (lockedDoneItems.map { it.mitId } + lockedDeletedSnapshots.map { it.taskId }).toSet()
    }
    val lockedCount = lockedDoneItems.size + lockedDeletedSnapshots.size
    val maxEditable = (3 - lockedCount).coerceAtLeast(0)
    val initialEditableSet = remember(initialMitIds, lockedIds) {
        initialMitIds.filter { it !in lockedIds }.toSet()
    }
    val selectableSubtasksByTask = remember(candidateTasks, subtasksByTask, lockedIds) {
        candidateTasks
            .filterNot { it.isNote }
            .associate { task ->
                val subs = subtasksByTask[task.id].orEmpty()
                    .filter { !it.isDone && MitTargetId.forSubtask(it.id) !in lockedIds }
                    .sortedBy { it.sortOrder }
                task.id to subs
            }
    }
    val pickableParentIds = remember(candidateTasks, lockedIds) {
        candidateTasks
            .filter { !it.isNote && it.status == TaskStatus.TODO && it.id !in lockedIds }
            .map { it.id }
            .toSet()
    }
    val undoneCandidates = remember(candidateTasks, pickableParentIds, selectableSubtasksByTask, initialEditableSet) {
        val eligible = candidateTasks.filter { task ->
            task.id in pickableParentIds || selectableSubtasksByTask[task.id].orEmpty().isNotEmpty()
        }
        val mustKeep = eligible.filter { task ->
            task.id in initialEditableSet ||
                selectableSubtasksByTask[task.id].orEmpty().any { MitTargetId.forSubtask(it.id) in initialEditableSet }
        }
        val mustKeepIds = mustKeep.map { it.id }.toSet()
        val remainingLimit = (16 - mustKeep.size).coerceAtLeast(0)
        mustKeep + eligible.filter { it.id !in mustKeepIds }.take(remainingLimit)
    }
    val validEditableCandidateIds = remember(undoneCandidates, pickableParentIds, selectableSubtasksByTask) {
        buildSet {
            undoneCandidates.forEach { task ->
                if (task.id in pickableParentIds) {
                    add(task.id)
                }
                selectableSubtasksByTask[task.id].orEmpty().forEach { sub ->
                    add(MitTargetId.forSubtask(sub.id))
                }
            }
        }
    }
    val selectedEditableIds = remember(initialMitIds, lockedIds, validEditableCandidateIds, maxEditable) {
        mutableStateListOf<Long>().apply {
            addAll(
                initialMitIds
                    .distinct()
                    .filter { it !in lockedIds && it in validEditableCandidateIds }
                    .take(maxEditable)
            )
        }
    }
    val expandedParentIds = remember(initialMitIds, selectableSubtasksByTask, pickableParentIds) {
        mutableStateMapOf<Long, Boolean>().apply {
            val initSet = initialMitIds.toSet()
            selectableSubtasksByTask.forEach { (taskId, subs) ->
                if (subs.any { MitTargetId.forSubtask(it.id) in initSet } ||
                    (taskId !in pickableParentIds && subs.isNotEmpty())
                ) {
                    put(taskId, true)
                }
            }
        }
    }
    val totalSelectedCount = lockedCount + selectedEditableIds.size
    var applyEnergyPomodoro by remember(selectedEnergy) {
        mutableStateOf(
            selectedEnergy == MorningEnergyLevel.LOW && currentPomodoroMinutes > 20
        )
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
                .testTag("morning_start_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "晨间 30 秒定调",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "顺着今天的精力状态排计划，不给自己设陷阱",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "关闭晨间定调")
                }
            }

            // Step 1: Energy level selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MorningEnergyLevel.entries.forEach { level ->
                    val isSelected = selectedEnergy == level
                    val tint = when (level) {
                        MorningEnergyLevel.LOW -> BrandTeal
                        MorningEnergyLevel.STEADY -> BrandIndigo
                        MorningEnergyLevel.HIGH -> Color(0xFFEA580C)
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) tint.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) tint else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                selectedEnergy = level
                            }
                            .testTag("morning_energy_${level.code}")
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(level.emoji, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = level.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) tint else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "建议 ${level.suggestedMaxMit} 项",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Step 2: Realistic Day Load card
            val busyH = String.format(Locale.getDefault(), "%.1f", dayLoad.busyMinutes / 60f)
            val freeH = String.format(Locale.getDefault(), "%.1f", dayLoad.freeMinutes / 60f)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "今日档期体检",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "已占 ${busyH}h · 空闲 ${freeH}h",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "${selectedEnergy.subtitle}。${dayLoad.loadLabel}。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Optional 1-tap Pomodoro rhythm matcher
            if (selectedEnergy.suggestedPomodoroMin != currentPomodoroMinutes) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { applyEnergyPomodoro = !applyEnergyPomodoro }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = applyEnergyPomodoro,
                            onCheckedChange = { applyEnergyPomodoro = it },
                            modifier = Modifier.testTag("morning_apply_pomo_checkbox")
                        )
                        Text(
                            text = "将番茄钟临时调为 ${selectedEnergy.suggestedPomodoroMin} 分钟（当前 ${currentPomodoroMinutes} 分）",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Step 3: Quick pick Today MITs (preserving completed locked MITs, supporting subtasks)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "锁定今日焦点（$totalSelectedCount/3）",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (maxEditable == 0) {
                        Text(
                            text = "今日 3 项已全部完成 · 已锁定",
                            style = MaterialTheme.typography.labelSmall,
                            color = BrandTeal,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else if (lockedCount > 0) {
                        Text(
                            text = "已锁 $lockedCount 项 · 可调 $maxEditable 项",
                            style = MaterialTheme.typography.labelSmall,
                            color = BrandTeal
                        )
                    } else if (totalSelectedCount > selectedEnergy.suggestedMaxMit) {
                        Text(
                            text = "偏多，建议精简至 ${selectedEnergy.suggestedMaxMit} 项",
                            style = MaterialTheme.typography.labelSmall,
                            color = BrandAmber
                        )
                    }
                }
                if (maxEditable == 0) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "今日 3 件焦点已全部通关，焦点列表今日已锁定；你仍可在此更新今日精力与番茄时长 ✨",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                } else if (lockedCount == 0 && undoneCandidates.isEmpty()) {
                    Text(
                        text = "当前暂无未完成待办，定调后可点击右下角 + 添加今天最重要的一件事。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(lockedDoneItems, key = { "morning_locked_${it.mitId}" }) { item ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = "已完成锁定",
                                        tint = BrandTeal,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title.ifBlank { "(无标题)" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (item.isSubtask) {
                                            Text(
                                                text = "子任务 · ${item.parentTitle?.ifBlank { "(无标题)" } ?: "(无标题)"}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Text(
                                        text = "已锁定",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BrandTeal
                                    )
                                }
                            }
                        }
                        items(lockedDeletedSnapshots, key = { "morning_locked_del_${it.taskId}" }) { snap ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = "已完成锁定",
                                        tint = BrandTeal,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = snap.title.ifBlank { "(无标题)" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "已清理·锁定",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BrandTeal
                                    )
                                }
                            }
                        }
                        items(undoneCandidates, key = { it.id }) { task ->
                            val canPickParent = task.id in pickableParentIds
                            val picked = canPickParent && task.id in selectedEditableIds
                            val taskSubs = selectableSubtasksByTask[task.id].orEmpty()
                            val selectedSubCount = taskSubs.count { MitTargetId.forSubtask(it.id) in selectedEditableIds }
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
                                            if (!canPickParent) {
                                                if (taskSubs.isNotEmpty()) {
                                                    expandedParentIds[task.id] = !isExpanded
                                                }
                                            } else if (picked) {
                                                selectedEditableIds.remove(task.id)
                                            } else if (selectedEditableIds.size < maxEditable) {
                                                selectedEditableIds.add(task.id)
                                            }
                                        }
                                        .testTag("morning_pick_task_${task.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = when {
                                                !canPickParent -> Icons.Default.Lock
                                                picked -> Icons.Default.CheckCircle
                                                else -> Icons.Default.RadioButtonUnchecked
                                            },
                                            contentDescription = null,
                                            tint = when {
                                                !canPickParent -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                                picked -> MaterialTheme.colorScheme.primary
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = task.title.ifBlank { "(无标题)" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (canPickParent) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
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
                                                    .clickable {
                                                        expandedParentIds[task.id] = !isExpanded
                                                    }
                                                    .testTag("morning_expand_subs_${task.id}")
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text(
                                                        text = if (selectedSubCount > 0) "子任务 $selectedSubCount/${taskSubs.size}" else "子任务 ${taskSubs.size}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (selectedSubCount > 0) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        }
                                                    )
                                                    Icon(
                                                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                                        contentDescription = if (isExpanded) "收起子任务" else "展开子任务",
                                                        tint = if (selectedSubCount > 0) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                        modifier = Modifier.size(14.dp)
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
                                            val subPicked = subMitId in selectedEditableIds
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (subPicked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                                else MaterialTheme.colorScheme.surfaceContainerLowest,
                                                border = BorderStroke(
                                                    width = 1.dp,
                                                    color = if (subPicked) {
                                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                                    } else {
                                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                                    }
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable {
                                                        if (subPicked) {
                                                            selectedEditableIds.remove(subMitId)
                                                        } else if (selectedEditableIds.size < maxEditable) {
                                                            selectedEditableIds.add(subMitId)
                                                        }
                                                    }
                                                    .testTag("morning_pick_sub_${sub.id}")
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (subPicked) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                                        contentDescription = null,
                                                        tint = if (subPicked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Text(
                                                        text = sub.title.ifBlank { "(无标题子任务)" },
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = if (subPicked) FontWeight.SemiBold else FontWeight.Normal,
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

            Button(
                onClick = {
                    val pomoToApply = if (applyEnergyPomodoro) selectedEnergy.suggestedPomodoroMin else null
                    val finalIds = lockedDoneItems.map { it.mitId } + selectedEditableIds.toList()
                    onConfirm(selectedEnergy, finalIds, pomoToApply)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("morning_start_confirm_button")
            ) {
                Text(
                    text = "以「${selectedEnergy.label}」状态开启今天",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
