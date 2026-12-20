package com.example.ui.tasks

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.DateTimeUtil
import com.example.core.DoneListEntry
import com.example.core.DoneListKind
import com.example.data.local.TaskEntity
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandIndigo
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.LocalShichengAtmosphere
import com.example.ui.theme.MonoNumeralStyle

/**
 * Emotion-Diagnosed Procrastination Detox ModalBottomSheet.
 * Diagnoses the real emotional blocker (太难 / 怕做不好 / 太无聊 / 太累) and offers 1-tap targeted remedies,
 * plus 2-minute breakdown, 5-minute ignition, and guilt-free release.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProcrastinationDetoxSheet(
    task: TaskEntity,
    postponeCount: Int,
    onAddMinimalFirstStep: (String) -> Unit,
    onStartFiveMinFocus: () -> Unit,
    onStartTwoMinKill: () -> Unit = {},
    onStartBoredWhiteNoiseFocus: () -> Unit = {},
    onDeferToTomorrow: () -> Unit = {},
    onReleaseToSomeday: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedEmotion by remember { mutableStateOf<com.example.core.ProcrastinationEmotion?>(null) }
    var firstStepInput by remember { mutableStateOf("") }
    var showStepEditor by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("procrastination_detox_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("🩺", fontSize = 24.sp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (postponeCount > 0) "拖延情绪急救 · 已顺延 $postponeCount 次" else "拖延情绪对症急救",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "「${task.title}」迟迟动不了？先选一下此刻最真实的卡点感受：",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 2x2 Emotion Diagnosis Grid
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val emotions = com.example.core.ProcrastinationEmotion.entries
                emotions.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { emotion ->
                            val isSelected = selectedEmotion == emotion
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) BrandIndigo.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) BrandIndigo else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        selectedEmotion = emotion
                                        if (emotion == com.example.core.ProcrastinationEmotion.TOO_HARD) {
                                            showStepEditor = true
                                        }
                                    }
                                    .testTag("detox_emotion_${emotion.code}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(emotion.emoji, fontSize = 16.sp)
                                    Text(
                                        text = emotion.title,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) BrandIndigo else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Tailored 1-tap remedy banner for selected emotion
            selectedEmotion?.let { emo ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = BrandTeal.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, BrandTeal.copy(alpha = 0.32f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${emo.emoji} 对症处方：${emo.subtitle}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        Button(
                            onClick = {
                                when (emo) {
                                    com.example.core.ProcrastinationEmotion.TOO_HARD -> {
                                        if (firstStepInput.trim().isNotEmpty()) {
                                            onAddMinimalFirstStep(firstStepInput.trim())
                                        }
                                        onDismiss()
                                        onStartTwoMinKill()
                                    }
                                    com.example.core.ProcrastinationEmotion.PERFECTIONISM -> {
                                        onDismiss()
                                        onStartFiveMinFocus()
                                    }
                                    com.example.core.ProcrastinationEmotion.BORED -> {
                                        onDismiss()
                                        onStartBoredWhiteNoiseFocus()
                                    }
                                    com.example.core.ProcrastinationEmotion.TIRED -> {
                                        onDeferToTomorrow()
                                        onDismiss()
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp)
                                .testTag("detox_emotion_apply_btn")
                        ) {
                            Text(emo.actionLabel, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Option 1: Break down into a 2-minute minimal first step
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = BrandIndigo.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, BrandIndigo.copy(alpha = 0.22f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { showStepEditor = !showStepEditor }
                    .testTag("detox_option_breakdown")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("🧩", fontSize = 18.sp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("降维拆解：写下 2 分钟起手动作", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("把大任务缩小到一个小到不可能失败的第一步", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    AnimatedVisibility(visible = showStepEditor) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = firstStepInput,
                                onValueChange = { firstStepInput = it },
                                placeholder = { Text("例如：打开文档写下标题") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("detox_first_step_input")
                            )
                            Button(
                                enabled = firstStepInput.trim().isNotEmpty(),
                                onClick = {
                                    onAddMinimalFirstStep(firstStepInput.trim())
                                    onDismiss()
                                },
                                modifier = Modifier.testTag("detox_add_step_button")
                            ) { Text("添加") }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        onDismiss()
                        onStartTwoMinKill()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .testTag("detox_option_two_min")
                ) { Text("⚡ 2分钟秒杀", style = MaterialTheme.typography.labelMedium) }
                FilledTonalButton(
                    onClick = {
                        onStartFiveMinFocus()
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .testTag("detox_option_five_min")
                ) { Text("🔥 5分钟破冰", style = MaterialTheme.typography.labelMedium) }
            }

            // Guilt-free release to Someday / clear due date
            TextButton(
                onClick = {
                    onReleaseToSomeday()
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("detox_option_release")
            ) {
                Text("🍃 坦然减负：取消截止日，放回「以后再说」", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * Expandable Today Done List (今日战果时间轴) + Unplanned Win logger.
 * Replaces To-Do anxiety with visible dopamine & self-efficacy.
 */
@Composable
fun TodayDoneListCard(
    entries: List<DoneListEntry>,
    onAddUnplannedWin: (String) -> Unit,
    onDeleteUnplannedWin: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalShichengAtmosphere.current
    var expanded by remember { mutableStateOf(false) }
    var showAddWinDialog by remember { mutableStateOf(false) }
    var winInput by remember { mutableStateOf("") }
    val totalBeans = remember(entries) { entries.sumOf { it.beansEarned } }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("today_done_list_card"),
        shape = RoundedCornerShape(18.dp),
        color = atm.cardSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { expanded = !expanded },
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("✨", fontSize = 18.sp)
                    Text(
                        text = "今日战果流 (${entries.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = { showAddWinDialog = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .heightIn(min = 30.dp)
                            .testTag("done_list_add_win_button")
                    ) {
                        Text("+ 小胜利", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "收起今日战果" else "展开今日战果",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = if (entries.isEmpty()) "完成任意事项或随手记一件小胜利，看见今天的自己" else "今天已累积 +$totalBeans 拾光豆，每一步都算数",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (entries.isEmpty()) {
                        Text(
                            text = "今天还没有记录。哪怕是「主动喝完一杯水」「忍住没刷短视频」也值得记下来奖励自己 +5 拾光豆！",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        entries.take(20).forEach { entry ->
                            val hm = if (entry.timestampMillis > 0L) {
                                DateTimeUtil.timeFromMillis(entry.timestampMillis).toHmString()
                            } else "今日"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = hm,
                                    style = MonoNumeralStyle.copy(fontSize = 11.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(38.dp)
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = when (entry.kind) {
                                        DoneListKind.TASK -> BrandIndigo.copy(alpha = 0.14f)
                                        DoneListKind.FOCUS -> BrandAmber.copy(alpha = 0.16f)
                                        DoneListKind.HABIT -> BrandTeal.copy(alpha = 0.14f)
                                        DoneListKind.WIN -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                        DoneListKind.RESTRAINT -> Color(0xFF7C3AED).copy(alpha = 0.14f)
                                    },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(entry.kind.emoji, fontSize = 12.sp)
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = entry.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = BrandAmber.copy(alpha = 0.15f)
                                ) {
                                    Text(
                                        text = "+${entry.beansEarned}豆",
                                        style = MonoNumeralStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                        color = if (atm.isDark) BrandAmber else Color(0xFFB45309),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                if (entry.winId != null) {
                                    IconButton(
                                        onClick = { onDeleteUnplannedWin(entry.winId) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "删除该条小胜利",
                                            modifier = Modifier.size(14.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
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

    if (showAddWinDialog) {
        AlertDialog(
            onDismissRequest = { showAddWinDialog = false },
            title = { Text("✨ 记一件计划外小胜利") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "哪怕不在清单里，每一次克制与行动都值得被看见（+5 拾光豆）：",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = winInput,
                        onValueChange = { winInput = it },
                        placeholder = { Text("例如：忍住没熬夜刷手机 / 主动散步 20 分钟") },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("unplanned_win_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = winInput.trim().isNotEmpty(),
                    onClick = {
                        onAddUnplannedWin(winInput.trim())
                        winInput = ""
                        showAddWinDialog = false
                        expanded = true
                    },
                    modifier = Modifier.testTag("unplanned_win_save_button")
                ) { Text("记入战果 (+5豆)") }
            },
            dismissButton = {
                TextButton(onClick = { showAddWinDialog = false }) { Text("取消") }
            }
        )
    }
}
