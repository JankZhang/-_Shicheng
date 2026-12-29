package com.example.ui.tasks

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.DateTimeUtil
import com.example.core.DateYmd
import com.example.core.WeeklyBig3Item
import com.example.data.local.TaskEntity
import com.example.data.local.TaskListEntity
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandIndigo
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.LocalShichengAtmosphere
import com.example.ui.theme.MonoNumeralStyle

/**
 * Compact Inbox Zero banner shown at the top of the Inbox view.
 */
@Composable
fun InboxZeroQuickBar(
    inboxCount: Int,
    onStartTriage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalShichengAtmosphere.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("inbox_zero_quick_bar"),
        shape = RoundedCornerShape(16.dp),
        color = BrandIndigo.copy(alpha = if (atm.isDark) 0.18f else 0.09f),
        border = BorderStroke(1.dp, BrandIndigo.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(if (inboxCount == 0) "✨" else "⚡", style = MaterialTheme.typography.titleMedium)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (inboxCount == 0) "收集箱已清零！" else "收集箱有 $inboxCount 条待整理",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (inboxCount == 0) "大脑清爽无积压，随时轻松记录新灵感" else "1 分钟卡片流快决，清空杂念不焦虑",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (inboxCount > 0) {
                FilledTonalButton(
                    onClick = onStartTriage,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("inbox_start_triage_button")
                ) {
                    Text("闪电整理", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Card-by-card Inbox Zero Triage ModalBottomSheet.
 * Focuses on 1 task at a time with 4 fast decisions: Today, Tomorrow, Move List, 2-min Done / Trash.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxZeroTriageSheet(
    inboxTasks: List<TaskEntity>,
    userLists: List<TaskListEntity>,
    onScheduleToday: (TaskEntity) -> Unit,
    onScheduleTomorrow: (TaskEntity) -> Unit,
    onMoveToList: (TaskEntity, Long) -> Unit,
    onQuickComplete: (TaskEntity) -> Unit,
    onStartTwoMinKill: ((TaskEntity) -> Unit)? = null,
    onTrash: (TaskEntity) -> Unit,
    onAllCleared: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val startedWithTasks = remember { inboxTasks.isNotEmpty() }
    val initialTotal = remember { inboxTasks.size.coerceAtLeast(1) }
    var skippedIds by remember { mutableStateOf(emptySet<Long>()) }
    var showListPicker by remember { mutableStateOf(false) }
    var finishTriggered by remember { mutableStateOf(false) }

    val remaining = remember(inboxTasks, skippedIds) {
        inboxTasks.filterNot { it.id in skippedIds }
    }
    val isTrulyCleared = inboxTasks.isEmpty()
    val processedCount = (initialTotal - remaining.size).coerceIn(0, initialTotal)
    val currentTask = remaining.firstOrNull()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("inbox_triage_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header + progress
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("⚡ 收集箱闪电整理", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = when {
                            currentTask != null -> "剩余 ${remaining.size} 条 · 每次只决定眼前这一条"
                            isTrulyCleared -> "全部处理完毕！"
                            else -> "已浏览全部，仍有 ${inboxTasks.size} 条已跳过待整理"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "$processedCount / $initialTotal",
                    style = MonoNumeralStyle.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            LinearProgressIndicator(
                progress = { (processedCount.toFloat() / initialTotal.toFloat()).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = BrandTeal,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            AnimatedContent(targetState = currentTask, label = "inbox_triage_card") { task ->
                if (task == null) {
                    if (isTrulyCleared) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = BrandTeal.copy(alpha = 0.12f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("🎉", fontSize = 40.sp)
                                Text("收集箱清空达成！", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "所有待办都已各归其位，此刻可以专心推进最重要的事。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    enabled = !finishTriggered,
                                    onClick = {
                                        if (finishTriggered) return@Button
                                        finishTriggered = true
                                        if (startedWithTasks) {
                                            onAllCleared()
                                        }
                                        onDismiss()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("inbox_triage_done_button")
                                ) {
                                    Text("收下清爽感，返回任务")
                                }
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("⏭️", fontSize = 36.sp)
                                Text(
                                    text = "本轮浏览完成，还有 ${inboxTasks.size} 条已跳过",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "跳过的待办仍留在收集箱中；全部归类或完成后即可达成收集箱清零奖励。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = { skippedIds = emptySet() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("inbox_triage_review_skipped_button")
                                ) {
                                    Text("重新整理已跳过的 ${inboxTasks.size} 条")
                                }
                                TextButton(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("inbox_triage_close_skipped_button")
                                ) {
                                    Text("稍后再整理，先返回")
                                }
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = BrandIndigo.copy(alpha = 0.15f)
                                    ) {
                                        Text(
                                            text = "待决策任务",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = BrandIndigo,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                    if (task.tagsCsv.isNotBlank()) {
                                        Text(
                                            text = task.tagsCsv.split(",").filter { it.isNotBlank() }.take(2).joinToString(" ") { "#${it.trim()}" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Text(
                                    text = task.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                if (task.content.isNotBlank()) {
                                    Text(
                                        text = task.content,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // 2x2 fast action buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onScheduleToday(task) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("triage_today_button")
                            ) {
                                Icon(Icons.Default.Today, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("排到今天")
                            }
                            FilledTonalButton(
                                onClick = { onScheduleTomorrow(task) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("triage_tomorrow_button")
                            ) {
                                Icon(Icons.Default.Event, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("排到明天")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    if (onStartTwoMinKill != null) {
                                        onStartTwoMinKill(task)
                                    } else {
                                        onQuickComplete(task)
                                    }
                                },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = BrandAmber.copy(alpha = 0.16f),
                                    contentColor = Color(0xFFB45309)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("triage_complete_button")
                            ) {
                                Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (onStartTwoMinKill != null) "2分钟秒杀" else "2分钟已完成")
                            }
                            OutlinedButton(
                                onClick = {
                                    if (userLists.isNotEmpty()) showListPicker = !showListPicker
                                    else skippedIds = skippedIds + task.id
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("triage_move_list_button")
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (userLists.isNotEmpty()) "归入清单" else "先跳过")
                            }
                        }

                        if (showListPicker && userLists.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                userLists.forEach { list ->
                                    AssistChip(
                                        onClick = {
                                            showListPicker = false
                                            onMoveToList(task, list.id)
                                        },
                                        label = { Text(list.name) },
                                        leadingIcon = { Icon(Icons.Default.List, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(
                                onClick = { onTrash(task) },
                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.testTag("triage_trash_button")
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("放弃删除")
                            }
                            TextButton(
                                onClick = { skippedIds = skippedIds + task.id },
                                modifier = Modifier.testTag("triage_skip_button")
                            ) {
                                Text("跳过看下一条")
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact Weekly Big 3 Banner displayed in Today view or Calendar week view.
 */
@Composable
fun WeeklyBig3Banner(
    weekRangeLabel: String,
    items: List<WeeklyBig3Item>,
    onToggleItem: (WeeklyBig3Item) -> Unit,
    onOpenWeeklyPlan: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalShichengAtmosphere.current
    val doneCount = items.count { it.isDone }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onOpenWeeklyPlan() }
            .testTag("weekly_big3_banner"),
        shape = RoundedCornerShape(16.dp),
        color = atm.cardSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("🗺️", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "本周 3 大主线",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = weekRangeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (items.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = BrandTeal.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "$doneCount/${items.size}",
                                style = MonoNumeralStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                color = BrandTeal,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = if (items.isEmpty()) "2分钟规划 ›" else "调整 ›",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (items.isEmpty()) {
                Text(
                    text = "还没定下本周核心目标？花 2 分钟挑出最重要的 3 件事，告别瞎忙。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                items.forEach { goal ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onToggleItem(goal) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (goal.isDone) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                            contentDescription = if (goal.isDone) "已完成周目标" else "标记周目标完成",
                            tint = if (goal.isDone) BrandTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = goal.title,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (goal.isDone) FontWeight.Normal else FontWeight.Medium,
                            textDecoration = if (goal.isDone) TextDecoration.LineThrough else TextDecoration.None,
                            color = if (goal.isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * 3-step 2-Minute Weekly Planning Ritual ModalBottomSheet:
 * Step 0: Carry over / release overdue tasks from last week
 * Step 1: Set Weekly Big 3 goals (free text or pick from tasks)
 * Step 2: Assign unscheduled open tasks to Mon..Sun days of this week
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeeklyPlanningSheet(
    today: DateYmd,
    weekStartDay: Int,
    initialBig3: List<WeeklyBig3Item>,
    overdueTasks: List<TaskEntity>,
    unscheduledTasks: List<TaskEntity>,
    onPostponeTaskToDate: (TaskEntity, DateYmd) -> Unit,
    onClearTaskDueDate: (TaskEntity) -> Unit,
    onSaveBig3: (List<WeeklyBig3Item>) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var step by remember { mutableIntStateOf(if (overdueTasks.isNotEmpty()) 0 else 1) }
    var big3 by remember { mutableStateOf(initialBig3) }
    var newGoalText by remember { mutableStateOf("") }

    val weekStart = remember(today, weekStartDay) { DateTimeUtil.startOfWeek(today, weekStartDay) }
    val weekDays = remember(weekStart) { (0..6).map { weekStart.plusDays(it) } }
    val schedulableWeekDays = remember(weekDays, today) { weekDays.filter { it >= today } }
    val dayNames = listOf("一", "二", "三", "四", "五", "六", "日")

    val commitPendingBig3: () -> List<WeeklyBig3Item> = {
        val pending = newGoalText.trim()
        if (pending.isNotEmpty() && big3.size < 3) {
            val merged = big3 + WeeklyBig3Item(
                id = "wb_${System.currentTimeMillis()}",
                title = pending
            )
            big3 = merged
            newGoalText = ""
            merged
        } else {
            big3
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
                .padding(bottom = 22.dp)
                .testTag("weekly_planning_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("🗺️ 本周 2 分钟规划仪式", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${weekStart.month}/${weekStart.day} – ${weekDays.last().month}/${weekDays.last().day}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "关闭本周规划")
                }
            }

            // Step switcher chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("1 扫尾(${overdueTasks.size})", "2 周目标(${big3.size}/3)", "3 排入各天").forEachIndexed { idx, label ->
                    FilterChip(
                        selected = step == idx,
                        onClick = {
                            if (step == 1 && idx != 1) {
                                commitPendingBig3()
                            }
                            step = idx
                        },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            when (step) {
                0 -> {
                    if (overdueTasks.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = BrandTeal.copy(alpha = 0.10f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "✨ 上周没有遗留逾期任务，可直接进入第 2 步定下本周三大主线！",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else {
                        Text(
                            text = "快速决定遗留任务去留，不把旧包袱背进新一周：",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(overdueTasks.take(12), key = { it.id }) { task ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = task.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = { onPostponeTaskToDate(task, today) },
                                            contentPadding = PaddingValues(horizontal = 8.dp)
                                        ) { Text("放今天", style = MaterialTheme.typography.labelSmall) }
                                        TextButton(
                                            onClick = { onClearTaskDueDate(task) },
                                            contentPadding = PaddingValues(horizontal = 8.dp)
                                        ) { Text("放待定", style = MaterialTheme.typography.labelSmall) }
                                    }
                                }
                            }
                        }
                    }
                    Button(
                        onClick = { step = 1 },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("下一步：定下本周 3 件大事") }
                }

                1 -> {
                    Text(
                        text = "如果本周只能拿下 3 件最重要的成果，它们是什么？",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (big3.size < 3) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newGoalText,
                                onValueChange = { newGoalText = it },
                                placeholder = { Text("例如：完成论文初稿 / 健身 3 次") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("weekly_big3_input")
                            )
                            FilledTonalButton(
                                enabled = newGoalText.trim().isNotEmpty(),
                                onClick = {
                                    val clean = newGoalText.trim()
                                    if (clean.isNotEmpty() && big3.size < 3) {
                                        big3 = big3 + WeeklyBig3Item(
                                            id = "wb_${System.currentTimeMillis()}",
                                            title = clean
                                        )
                                        newGoalText = ""
                                    }
                                },
                                modifier = Modifier.testTag("weekly_big3_add_button")
                            ) { Text("添加") }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        big3.forEachIndexed { idx, item ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "${idx + 1}.",
                                        style = MonoNumeralStyle.copy(fontWeight = FontWeight.Bold),
                                        color = BrandAmber
                                    )
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    IconButton(
                                        onClick = { big3 = big3.filterNot { it.id == item.id } }
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "删除周目标", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }

                    // Quick pick from existing open tasks
                    val quickCandidates = remember(unscheduledTasks, big3) {
                        val existingTitles = big3.map { it.title }.toSet()
                        val existingLinkedIds = big3.mapNotNull { it.linkedTaskId }.toSet()
                        unscheduledTasks.filterNot { it.id in existingLinkedIds || it.title in existingTitles }.take(5)
                    }
                    if (big3.size < 3 && quickCandidates.isNotEmpty()) {
                        Text("或从待办一键选入：", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            quickCandidates.forEach { t ->
                                AssistChip(
                                    onClick = {
                                        if (big3.size < 3) {
                                            big3 = big3 + WeeklyBig3Item(
                                                id = "wb_${t.id}_${System.currentTimeMillis()}",
                                                title = t.title,
                                                linkedTaskId = t.id
                                            )
                                        }
                                    },
                                    label = { Text(t.title.take(14), maxLines = 1) }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onSaveBig3(commitPendingBig3())
                                onDismiss()
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("保存完成") }
                        Button(
                            onClick = {
                                onSaveBig3(commitPendingBig3())
                                step = 2
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("weekly_plan_next_schedule_button")
                        ) { Text("去分配到各天 ›") }
                    }
                }

                2 -> {
                    Text(
                        text = "挑几件待办一键落位到本周某天，避免全部挤在同一天：",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (unscheduledTasks.isEmpty()) {
                        Text(
                            text = "暂无无日期的待办任务，日程已经井井有条！",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 270.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(unscheduledTasks.take(10), key = { it.id }) { task ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = task.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            schedulableWeekDays.forEach { d ->
                                                val dow = d.dayOfWeekIso()
                                                val isToday = d == today
                                                AssistChip(
                                                    onClick = { onPostponeTaskToDate(task, d) },
                                                    label = {
                                                        Text(
                                                            text = if (isToday) "今天" else "周${dayNames.getOrElse(dow - 1) { "" }} ${d.day}",
                                                            style = MaterialTheme.typography.labelSmall
                                                        )
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Button(
                        onClick = {
                            onSaveBig3(commitPendingBig3())
                            onDismiss()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("weekly_plan_finish_button")
                    ) { Text("完成本周规划，开启高效一周！") }
                }
            }
        }
    }
}
