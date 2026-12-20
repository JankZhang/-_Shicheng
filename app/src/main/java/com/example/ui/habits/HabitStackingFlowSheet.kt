package com.example.ui.habits

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.HabitCueAndFallback
import com.example.core.HabitRoutineSlot
import com.example.data.local.HabitEntity
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandIndigo
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.LocalShichengAtmosphere
import com.example.ui.theme.MonoNumeralStyle
import com.example.ui.theme.shichengTonalFilterChipColors

/**
 * Compact pill bar for Habit Stacking on HabitsScreen.
 * Zero explanatory paragraphs on the main surface — long-press any pill to open info & slot assignment.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HabitStackRoutineBar(
    scheduledHabits: List<HabitEntity>,
    checkedIds: Set<Long>,
    routineMap: Map<Long, HabitRoutineSlot>,
    onLaunchRoutine: (HabitRoutineSlot, List<HabitEntity>) -> Unit,
    onOpenRoutineConfig: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val atm = LocalShichengAtmosphere.current
    val haptic = LocalHapticFeedback.current
    val remainingAll = remember(scheduledHabits, checkedIds) {
        scheduledHabits.filterNot { it.id in checkedIds }
    }
    if (scheduledHabits.isEmpty()) return

    val bySlot = remember(scheduledHabits, routineMap) {
        mapOf(
            HabitRoutineSlot.MORNING to scheduledHabits.filter { routineMap[it.id] == HabitRoutineSlot.MORNING },
            HabitRoutineSlot.NOON to scheduledHabits.filter { routineMap[it.id] == HabitRoutineSlot.NOON },
            HabitRoutineSlot.EVENING to scheduledHabits.filter { routineMap[it.id] == HabitRoutineSlot.EVENING }
        )
    }
    val populatedSlots = remember(bySlot) {
        listOf(HabitRoutineSlot.MORNING, HabitRoutineSlot.NOON, HabitRoutineSlot.EVENING)
            .filter { bySlot[it].orEmpty().isNotEmpty() }
    }

    // Hide completely when all done and no slots need display
    if (remainingAll.isEmpty() && populatedSlots.isEmpty()) return

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("habit_stack_routine_bar"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (remainingAll.isNotEmpty()) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (atm.isDark) 0.55f else 0.72f),
                modifier = Modifier
                    .clip(CircleShape)
                    .combinedClickable(
                        onClick = { onLaunchRoutine(HabitRoutineSlot.ANY, remainingAll) },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onOpenRoutineConfig()
                        }
                    )
                    .testTag("habit_stack_launch_all_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "连打 (${remainingAll.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        populatedSlots.forEach { slot ->
            val slotHabits = bySlot[slot].orEmpty()
            val slotRemaining = slotHabits.filterNot { it.id in checkedIds }
            val allDone = slotRemaining.isEmpty()
            Surface(
                shape = CircleShape,
                color = if (allDone) {
                    BrandTeal.copy(alpha = 0.14f)
                } else {
                    atm.cardSurface
                },
                border = BorderStroke(
                    1.dp,
                    if (allDone) BrandTeal.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                ),
                modifier = Modifier
                    .clip(CircleShape)
                    .combinedClickable(
                        onClick = {
                            if (!allDone) onLaunchRoutine(slot, slotRemaining)
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onOpenRoutineConfig()
                        }
                    )
                    .testTag("habit_stack_slot_${slot.code.lowercase()}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(slot.emoji, style = MaterialTheme.typography.labelMedium)
                    Text(
                        text = "${slot.label} ${slotHabits.size - slotRemaining.size}/${slotHabits.size}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = if (allDone) BrandTeal else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

/**
 * Long-press sheet for Habit Stacking: keeps explanation & slot assignment out of the main screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitStackInfoAndConfigSheet(
    habits: List<HabitEntity>,
    routineMap: Map<Long, HabitRoutineSlot>,
    onAssignSlot: (Long, HabitRoutineSlot) -> Unit,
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
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("habit_stack_config_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "习惯连打设置",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "将习惯归入晨间、午间或晚间时段，点击顶部连打按钮即可按顺序逐项快速打卡；全部通关还能获得额外拾光豆奖励。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            HorizontalDivider()
            habits.forEach { h ->
                val currentSlot = routineMap[h.id] ?: HabitRoutineSlot.ANY
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(h.icon, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = h.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            HabitRoutineSlot.ANY to "不限",
                            HabitRoutineSlot.MORNING to "🌅 晨间",
                            HabitRoutineSlot.NOON to "☀️ 午间",
                            HabitRoutineSlot.EVENING to "🌙 晚间"
                        ).forEach { (slot, label) ->
                            FilterChip(
                                selected = currentSlot == slot,
                                onClick = { onAssignSlot(h.id, slot) },
                                border = null,
                                colors = shichengTonalFilterChipColors(),
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

/**
 * Step-by-step guided Habit Stacking ModalBottomSheet.
 * Walks sequentially through each habit in the stack like dominoes with combo progress & celebration.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitStackingFlowSheet(
    slot: HabitRoutineSlot,
    queue: List<HabitEntity>,
    checkedIds: Set<Long>,
    cueMap: Map<Long, HabitCueAndFallback>,
    bonusAlreadyClaimedToday: Boolean = false,
    onCheckInFull: (HabitEntity) -> Unit,
    onCheckInFallback: (HabitEntity, String) -> Unit,
    onRoutineCompleteBonus: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val initialTotal = remember(queue) { queue.size.coerceAtLeast(1) }
    var skippedIds by remember { mutableStateOf(emptySet<Long>()) }
    var completedIdsInFlow by remember { mutableStateOf(emptySet<Long>()) }
    val completedInFlow = completedIdsInFlow.size

    val remaining = remember(queue, checkedIds, skippedIds, completedIdsInFlow) {
        queue.filter { it.id !in checkedIds && it.id !in skippedIds && it.id !in completedIdsInFlow }
    }
    val completedCount = remember(queue, checkedIds, completedIdsInFlow) {
        queue.count { it.id in checkedIds || it.id in completedIdsInFlow }.coerceIn(0, initialTotal)
    }
    val skippedUncheckedCount = remember(queue, checkedIds, skippedIds, completedIdsInFlow) {
        queue.count { it.id in skippedIds && it.id !in checkedIds && it.id !in completedIdsInFlow }
    }
    val isFullClear = queue.isNotEmpty() && completedCount >= queue.size && skippedUncheckedCount == 0
    val canClaimBonus = isFullClear && completedInFlow > 0 && !bonusAlreadyClaimedToday
    val current = remaining.firstOrNull()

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
                .testTag("habit_stacking_flow_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(slot.emoji, fontSize = 22.sp)
                    Column {
                        Text(slot.flowTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = when {
                                current != null -> "多米诺连打 · 还剩 ${remaining.size} 项"
                                isFullClear -> "本套流程已全部通关！"
                                else -> "已暂跳过 $skippedUncheckedCount 项，未全部完成"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = "$completedCount / $initialTotal",
                    style = MonoNumeralStyle.copy(fontWeight = FontWeight.Bold),
                    color = BrandTeal
                )
            }

            LinearProgressIndicator(
                progress = { (completedCount.toFloat() / initialTotal.toFloat()).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = BrandTeal,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            AnimatedContent(targetState = current, label = "habit_stack_step") { habit ->
                if (habit == null) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (isFullClear) BrandTeal.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(if (isFullClear) "🎉" else "⏭️", fontSize = 42.sp)
                            Text(
                                text = if (isFullClear) "${slot.flowTitle}通关！" else "${slot.flowTitle}暂告一段落",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = when {
                                    canClaimBonus -> "本次连打完成 $completedInFlow 个习惯，自律惯性正在滚雪球！"
                                    isFullClear && bonusAlreadyClaimedToday -> "今日流程已全部完成（今日通关 +5 豆奖励已领取）。"
                                    isFullClear -> "本套流程已全部打卡完成，继续保持这份节奏！"
                                    else -> "本次完成 $completedInFlow 项，尚有 $skippedUncheckedCount 项暂跳过；全部完成后可领取通关 +5 豆奖励。"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (skippedUncheckedCount > 0) {
                                OutlinedButton(
                                    onClick = { skippedIds = emptySet() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("habit_stack_retry_skipped_button")
                                ) {
                                    Text("继续补打暂跳过的 $skippedUncheckedCount 项")
                                }
                            }
                            Button(
                                onClick = {
                                    if (canClaimBonus) onRoutineCompleteBonus()
                                    onDismiss()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("habit_stack_finish_button")
                            ) {
                                Text(
                                    when {
                                        canClaimBonus -> "领取流程通关奖励 (+5豆)"
                                        isFullClear -> "完成返回"
                                        else -> "稍后继续"
                                    }
                                )
                            }
                        }
                    }
                } else {
                    val meta = cueMap[habit.id]
                    val nextHabit = remaining.getOrNull(1)
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, Color(habit.colorArgb).copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(habit.colorArgb).copy(alpha = 0.16f),
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(habit.icon, fontSize = 22.sp)
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = habit.name,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (habit.isNumeric) {
                                            Text(
                                                text = "每日目标：${habit.targetValue} ${habit.unit}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                if (!meta?.cue.isNullOrBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = BrandIndigo.copy(alpha = 0.10f)
                                    ) {
                                        Text(
                                            text = "🪝 触发锚点：${meta!!.cue}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = BrandIndigo,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                                if (nextHabit != null) {
                                    Text(
                                        text = "下一棒衔接：${nextHabit.icon} ${nextHabit.name}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = {
                                if (habit.id !in completedIdsInFlow) {
                                    completedIdsInFlow = completedIdsInFlow + habit.id
                                    onCheckInFull(habit)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("habit_stack_checkin_button")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("完成打卡，接下一棒！", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!meta?.fallback.isNullOrBlank()) {
                                FilledTonalButton(
                                    onClick = {
                                        if (habit.id !in completedIdsInFlow) {
                                            completedIdsInFlow = completedIdsInFlow + habit.id
                                            onCheckInFallback(habit, meta!!.fallback)
                                        }
                                    },
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = BrandAmber.copy(alpha = 0.16f),
                                        contentColor = Color(0xFFB45309)
                                    ),
                                    modifier = Modifier.testTag("habit_stack_fallback_button")
                                ) {
                                    Text("⚡ 保底：${meta!!.fallback.take(12)}", style = MaterialTheme.typography.labelMedium)
                                }
                            } else {
                                Spacer(Modifier.width(1.dp))
                            }
                            TextButton(
                                onClick = { skippedIds = skippedIds + habit.id },
                                modifier = Modifier.testTag("habit_stack_skip_button")
                            ) {
                                Text("暂跳过此项")
                            }
                        }
                    }
                }
            }
        }
    }
}
