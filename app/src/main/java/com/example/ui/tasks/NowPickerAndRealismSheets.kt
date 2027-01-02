package com.example.ui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.DateYmd
import com.example.data.local.TaskStatus
import com.example.core.DayPlanRealismInfo
import com.example.core.MomentumProEngine
import com.example.core.NowEnergyOption
import com.example.data.local.SubtaskEntity
import com.example.data.local.TaskEntity
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandIndigo
import com.example.ui.theme.BrandTeal

/**
 * Calm / Minimalist Workspace top strip shown when minimalHomeWorkspace is ON.
 * Keeps screen ultra-quiet: Today Focus + Tasks + 1-tap Now Picker / 5-min start.
 */
@Composable
fun MinimalWorkspaceBanner(
    onOpenNowPicker: () -> Unit,
    onExitMinimalMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                Icons.Default.SelfImprovement,
                contentDescription = null,
                tint = BrandTeal,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "极简心流工作台",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "已收起次要看板，专注当下待办",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onOpenNowPicker)
                    .testTag("minimal_now_picker_pill")
            ) {
                Text(
                    "🧭 现在做什么",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            TextButton(
                onClick = onExitMinimalMode,
                modifier = Modifier.testTag("minimal_exit_button")
            ) {
                Text("完整版", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

/**
 * Gentle Day Plan Overload Banner:
 * Appears when today's estimated task duration significantly exceeds free daylight budget.
 */
@Composable
fun DayPlanOverloadBanner(
    info: DayPlanRealismInfo,
    onDeferLowPriority: () -> Unit,
    onDismissSession: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = BrandAmber.copy(alpha = 0.12f)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = BrandAmber,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    "今日计划偏满 · 建议先减负",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "忽略",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onDismissSession)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Text(
                text = info.summaryMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (info.movableLowPriorityTaskIds.isNotEmpty()) {
                FilledTonalButton(
                    onClick = onDeferLowPriority,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .testTag("overload_defer_button")
                ) {
                    Text("轻装出发：把 ${info.movableLowPriorityTaskIds.size} 条非核心任务顺延到明天")
                }
            }
        }
    }
}

/**
 * Single-Card Decision Compass ("现在做什么？"):
 * Eliminates choice paralysis by recommending ONE best task for the user's current time + energy.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPickerSheet(
    tasks: List<TaskEntity>,
    subtasksByTask: Map<Long, List<SubtaskEntity>>,
    mitIdsToday: List<Long>,
    estimatedPomos: Map<Long, Int>,
    postponeCounts: Map<Long, Int>,
    pomodoroMinutes: Int,
    initialEnergyCode: Int,
    today: DateYmd,
    onStartFiveMin: (TaskEntity) -> Unit,
    onStartFocus: (TaskEntity, Int) -> Unit,
    onOpenTask: (Long) -> Unit,
    onStartTwoMinKill: ((TaskEntity) -> Unit)? = null,
    onOpenProcrastinationDetox: ((TaskEntity) -> Unit)? = null,
    lockedNodeIds: Set<Long> = emptySet(),
    mitSubtaskIdsToday: Set<Long> = emptySet(),
    onDismiss: () -> Unit
) {
    var availableMins by remember { mutableIntStateOf(25) }
    var energy by remember {
        mutableStateOf(
            when (initialEnergyCode) {
                2 -> NowEnergyOption.HIGH
                0 -> NowEnergyOption.TIRED
                else -> NowEnergyOption.NORMAL
            }
        )
    }
    var skippedIds by remember { mutableStateOf(emptySet<Long>()) }

    val lockedTodoCount = remember(tasks, lockedNodeIds) {
        if (lockedNodeIds.isEmpty()) 0
        else tasks.count { !it.isNote && it.status == TaskStatus.TODO && it.id in lockedNodeIds }
    }

    val recommendation = remember(
        tasks, subtasksByTask, mitIdsToday, mitSubtaskIdsToday, estimatedPomos, postponeCounts,
        availableMins, energy, pomodoroMinutes, skippedIds, today, lockedNodeIds
    ) {
        MomentumProEngine.pickBestTaskForNow(
            tasks = tasks,
            subtasksByTask = subtasksByTask,
            mitIdsToday = mitIdsToday,
            estimatedPomos = estimatedPomos,
            postponeCounts = postponeCounts,
            availableMinutes = availableMins,
            energy = energy,
            pomodoroMinutes = pomodoroMinutes,
            excludedIds = skippedIds,
            today = today,
            lockedNodeIds = lockedNodeIds,
            mitSubtaskIdsToday = mitSubtaskIdsToday
        )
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
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(BrandIndigo, BrandTeal))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Explore, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
                Column {
                    Text("现在做什么？", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "告别选择困难，只给你当下最值得动手的那 1 件事",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Step 1: Available time window (compact equal-width tactile pills for narrow screens)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("1. 我现在大概有", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(10 to "10 分钟", 25 to "25 分钟", 45 to "45 分钟+").forEach { (mins, label) ->
                        val selected = availableMins == mins
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = androidx.compose.foundation.BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    availableMins = mins
                                    skippedIds = emptySet()
                                }
                                .testTag("now_picker_time_$mins")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // Step 2: Current energy (vertical emoji + label cards so narrow phones show full text)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("2. 我现在的状态", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NowEnergyOption.entries.forEach { opt ->
                        val selected = energy == opt
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = androidx.compose.foundation.BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 66.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    energy = opt
                                    skippedIds = emptySet()
                                }
                                .testTag("now_picker_energy_${opt.code}")
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = opt.emoji,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = opt.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // Recommendation Card
            if (recommendation != null) {
                val task = recommendation.task
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = recommendation.reasonTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = "建议 ${recommendation.suggestedMinutes} 分钟",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = BrandTeal
                            )
                        }

                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable {
                                onDismiss()
                                onOpenTask(task.id)
                            }
                        )

                        recommendation.nextSubtaskTitle?.let { sub ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f)
                            ) {
                                Text(
                                    text = "下一步起手：$sub",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        Text(
                            text = recommendation.explanation,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    onDismiss()
                                    if (recommendation.suggestedMinutes <= 5) {
                                        onStartFiveMin(task)
                                    } else {
                                        onStartFocus(task, recommendation.suggestedMinutes)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("now_picker_start_focus")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("立刻做 ${recommendation.suggestedMinutes} 分钟")
                            }
                            FilledTonalButton(
                                onClick = {
                                    onDismiss()
                                    onStartFiveMin(task)
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("now_picker_five_min")
                            ) {
                                Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("5分破冰")
                            }
                        }

                        if (onStartTwoMinKill != null || onOpenProcrastinationDetox != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (onStartTwoMinKill != null) {
                                    OutlinedButton(
                                        onClick = {
                                            onDismiss()
                                            onStartTwoMinKill(task)
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 40.dp)
                                            .testTag("now_picker_two_min_kill")
                                    ) {
                                        Text("⚡ 2分钟秒杀", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                    }
                                }
                                if (onOpenProcrastinationDetox != null) {
                                    OutlinedButton(
                                        onClick = {
                                            onDismiss()
                                            onOpenProcrastinationDetox(task)
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 40.dp)
                                            .testTag("now_picker_procrastination_detox")
                                    ) {
                                        Text("🩺 拖延急救", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = { skippedIds = skippedIds + task.id },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .testTag("now_picker_swap_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("暂时不想做这条，换一条推荐")
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = when {
                                skippedIds.isNotEmpty() -> "候选待办已全部看过一遍啦"
                                lockedTodoCount > 0 -> "当前 $lockedTodoCount 项待办均被前置任务锁定"
                                else -> "太棒了，当前没有未完成待办！"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (skippedIds.isEmpty() && lockedTodoCount > 0) {
                            Text(
                                text = "请先完成对应前置任务或解除依赖锁后，再回来获取推荐。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (skippedIds.isNotEmpty()) {
                            TextButton(onClick = { skippedIds = emptySet() }) {
                                Text("重新从第一条看起")
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
        }
    }
}
