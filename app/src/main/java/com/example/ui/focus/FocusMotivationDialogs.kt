package com.example.ui.focus

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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
import com.example.core.MotivationEngine
import com.example.data.local.SubtaskEntity
import com.example.data.local.TaskEntity
import com.example.data.local.TaskStatus
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.HeroGoldWarm
import com.example.ui.theme.shichengTonalFilterChipColors
import kotlinx.coroutines.delay

/**
 * Quick Distraction Note Dialog ("杂念便签") usable during active focus:
 * Captures sudden stray thoughts into Inbox with tag "杂念" without stopping or pausing the timer.
 */
@Composable
fun FocusDistractionNoteDialog(
    onSaveDistraction: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var thought by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.EditNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("杂念便签", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "先把脑海里冒出的想法快速存进收集箱（自动打上 #杂念 标签），放心回到当下专注，计时不会中断。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = thought,
                    onValueChange = { thought = it },
                    placeholder = { Text("例如：待会回复快递短信、查一下机票…") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("focus_distraction_input")
                )
            }
        },
        confirmButton = {
            Button(
                enabled = thought.trim().isNotEmpty() && !isSubmitting,
                onClick = {
                    if (isSubmitting) return@Button
                    val text = thought.trim()
                    if (text.isNotEmpty()) {
                        isSubmitting = true
                        onSaveDistraction(text)
                    }
                },
                modifier = Modifier.testTag("focus_distraction_save_btn")
            ) {
                Text("存入收集箱")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

/**
 * Gentle 5-second Calm Abort Dialog ("冷静 5 秒温和挽留 + 分心复盘"):
 * Helps users surf the impulse to quit mid-Pomodoro while logging optional interruption reasons.
 */
@Composable
fun FocusCalmAbortDialog(
    elapsedMinutes: Int,
    remainingMinutes: Int,
    elapsedSeconds: Int = elapsedMinutes * 60,
    calmCountdownEnabled: Boolean = true,
    woopObstaclePlan: String = "",
    stakedBeans: Int = 0,
    isCountdown: Boolean = false,
    onKeepFocusing: () -> Unit,
    onCompleteEarly: (() -> Unit)? = null,
    onConfirmAbort: (reason: String?, disableFuturePrompt: Boolean) -> Unit
) {
    var secondsLeft by remember(calmCountdownEnabled) { mutableIntStateOf(if (calmCountdownEnabled) 5 else 0) }
    var selectedReason by remember { mutableStateOf<String?>(null) }
    var disablePrompt by remember { mutableStateOf(false) }
    val canCompleteEarly = onCompleteEarly != null && elapsedSeconds >= 60
    val displayElapsedMinutes = (elapsedSeconds / 60).coerceAtLeast(elapsedMinutes)
    val sessionLabel = if (isCountdown) "倒计时" else "番茄钟"

    LaunchedEffect(calmCountdownEnabled) {
        while (secondsLeft > 0) {
            delay(1000L)
            secondsLeft--
        }
    }

    AlertDialog(
        onDismissRequest = onKeepFocusing,
        icon = {
            Icon(
                imageVector = if (canCompleteEarly) Icons.Default.TaskAlt else Icons.Default.SelfImprovement,
                contentDescription = null,
                tint = if (canCompleteEarly) BrandTeal else BrandAmber
            )
        },
        title = {
            Text(
                text = when {
                    canCompleteEarly -> "结束本轮$sessionLabel"
                    calmCountdownEnabled -> "先深呼吸 5 秒再决定？"
                    else -> "确认放弃本轮$sessionLabel？"
                },
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (stakedBeans > 0) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("focus_calm_abort_stake_warning")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "⚠️ 本轮已押注 $stakedBeans 颗拾光豆",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = if (canCompleteEarly) {
                                    "选择「放弃（不计入）」会将押注暂存至待赎回池；若任务确实提前完成，可点「提前完成并记录」原额退回押注（不派发额外奖励）。"
                                } else {
                                    "此时放弃会将押注的 $stakedBeans 颗拾光豆暂存至「待赎回池」，需完成下一轮 10 分钟以上专注方可领回。"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f)
                            )
                        }
                    }
                }

                if (woopObstaclePlan.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = BrandTeal.copy(alpha = 0.12f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("focus_calm_abort_woop_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "🛡️ 你提前写下的卡点预案",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = BrandTeal
                            )
                            Text(
                                text = woopObstaclePlan.trim(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Text(
                    text = if (canCompleteEarly) {
                        "已专注 $displayElapsedMinutes 分钟（剩余约 ${remainingMinutes.coerceAtLeast(1)} 分钟）。如果任务已提前做完，可以直接按实际时长记录；如果是中途分心放弃，则不计入今日专注时长。"
                    } else {
                        "已专注不足 1 分钟，距离本轮结束还有约 ${remainingMinutes.coerceAtLeast(1)} 分钟。此时结束将按放弃处理，不计入完成时长。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (canCompleteEarly) {
                    FilledTonalButton(
                        onClick = { onCompleteEarly?.invoke() },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = BrandTeal.copy(alpha = 0.16f),
                            contentColor = BrandTeal
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("focus_complete_early_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "提前完成并记录（$displayElapsedMinutes 分钟）",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (calmCountdownEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "若中途放弃，可顺手记一下分心原因（可选，用于复盘）",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MotivationEngine.DEFAULT_ABORT_REASONS.forEach { reason ->
                                val picked = selectedReason == reason
                                FilterChip(
                                    selected = picked,
                                    onClick = { selectedReason = if (picked) null else reason },
                                    label = { Text(reason, style = MaterialTheme.typography.labelSmall) },
                                    border = null,
                                    colors = shichengTonalFilterChipColors()
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { disablePrompt = !disablePrompt }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "下次跳过放弃前的 5 秒冷静倒计时",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Switch(
                            checked = disablePrompt,
                            onCheckedChange = { disablePrompt = it }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onKeepFocusing,
                modifier = Modifier.testTag("focus_calm_abort_keep_btn")
            ) {
                Text("继续专注", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                enabled = secondsLeft == 0,
                onClick = { onConfirmAbort(selectedReason, disablePrompt) },
                modifier = Modifier.testTag("focus_calm_abort_confirm_btn")
            ) {
                Text(
                    text = if (secondsLeft > 0) "放弃不计入 (${secondsLeft}s)" else "放弃（不计入）",
                    color = if (secondsLeft == 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}

/**
 * Post-focus instant reward action strip rendered on dark Focus Hero / Fullscreen overlay
 * when a bound task is present during `pendingCompletion`: closes the Focus -> Task Progress loop in 1 tap!
 */
@Composable
fun FocusCompletionTaskCheckOffBar(
    task: TaskEntity,
    nextUndoneSubtask: SubtaskEntity?,
    onCompleteTask: () -> Unit,
    onCompleteSubtask: (SubtaskEntity) -> Unit,
    onBumpProgress25: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDone = task.status == TaskStatus.DONE
    val allDone = isDone && nextUndoneSubtask == null
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.13f),
        modifier = modifier
            .fillMaxWidth()
            .testTag("focus_completion_task_checkoff_bar")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (allDone) Icons.Default.CheckCircle else Icons.Default.Flag,
                    contentDescription = null,
                    tint = if (allDone) BrandTeal else HeroGoldWarm,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = when {
                        allDone -> "关联任务「${task.title}」已完成 🎉"
                        isDone -> "父任务已完成，可继续勾选子任务："
                        else -> "趁热更新「${task.title}」进度："
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.92f),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!allDone) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!isDone) {
                        Surface(
                            shape = CircleShape,
                            color = BrandTeal.copy(alpha = 0.28f),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = onCompleteTask)
                                .testTag("focus_checkoff_complete_task")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.Done, contentDescription = null, tint = Color(0xFF93E5D8), modifier = Modifier.size(14.dp))
                                Text("标记已完成", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    if (nextUndoneSubtask != null) {
                        Surface(
                            shape = CircleShape,
                            color = HeroGoldWarm.copy(alpha = 0.24f),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { onCompleteSubtask(nextUndoneSubtask) }
                                .testTag("focus_checkoff_complete_subtask")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.Checklist, contentDescription = null, tint = HeroGoldWarm, modifier = Modifier.size(14.dp))
                                Text(
                                    text = "勾选：${nextUndoneSubtask.title.take(10)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    if (!isDone) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = onBumpProgress25)
                                .testTag("focus_checkoff_bump_progress")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.TrendingUp, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                Text(
                                    text = "进度 +25%（现 ${task.progress}%）",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
