package com.example.ui.tasks

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.BatchTaskDraft
import com.example.core.DateYmd
import com.example.core.DisciplinePlusEngine
import com.example.core.NextMorningDomino
import com.example.core.NotToDoRule
import com.example.core.WelcomeBackStatus
import com.example.data.local.TaskEntity
import com.example.data.local.TaskListEntity
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandIndigo
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.LocalShichengAtmosphere
import com.example.ui.theme.MonoNumeralStyle
import kotlinx.coroutines.delay

/**
 * 1. Multi-line Batch Task Capture / Brain-Dump ModalBottomSheet.
 * One task per line with live natural-language parsing for dates, times, priorities, #tags, and 🍅 pomodoros.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchTaskQuickAddSheet(
    today: DateYmd,
    lists: List<TaskListEntity>,
    initialListId: Long?,
    onCreateBatch: (drafts: List<BatchTaskDraft>, listId: Long?) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var rawText by remember { mutableStateOf("") }
    var targetListId by remember { mutableStateOf(initialListId) }
    val parsedDrafts = remember(rawText, today) {
        DisciplinePlusEngine.parseBatchTaskLines(rawText, today)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp)
                .testTag("batch_task_add_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "📝 脑暴批量录入任务",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "每行一条，自动识别日期/时间/#标签/高优先/🍅番茄数",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "关闭批量录入")
                }
            }

            OutlinedTextField(
                value = rawText,
                onValueChange = { rawText = it },
                placeholder = {
                    Text(
                        "每行一条任务，例如：\n明天下午3点 提交周报 #工作 高优先 2番茄\n周五 买猫粮和牛奶 #生活\n背诵 30 个英语单词 1番茄"
                    )
                },
                minLines = 4,
                maxLines = 7,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("batch_task_multiline_input")
            )

            // Target list selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "放入：",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilterChip(
                    selected = targetListId == null,
                    onClick = { targetListId = null },
                    label = { Text("收集箱", style = MaterialTheme.typography.labelSmall) }
                )
                lists.filter { !it.isDefault }.forEach { list ->
                    FilterChip(
                        selected = targetListId == list.id,
                        onClick = { targetListId = list.id },
                        label = { Text(list.name, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            // Live parsed preview list
            if (parsedDrafts.isNotEmpty()) {
                Text(
                    text = "已解析 ${parsedDrafts.size} 条待办（将逐条自动排期与打标签）：",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(parsedDrafts) { draft ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = draft.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (draft.previewChips.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        draft.previewChips.forEach { chip ->
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = BrandIndigo.copy(alpha = 0.12f)
                                            ) {
                                                Text(
                                                    text = chip,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = BrandIndigo,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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

            Button(
                enabled = parsedDrafts.isNotEmpty(),
                onClick = {
                    onCreateBatch(parsedDrafts, targetListId)
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("batch_task_confirm_button")
            ) {
                Icon(Icons.Default.PlaylistAddCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (parsedDrafts.isEmpty()) "输入多行文本即可一键拆分" else "一键创建 ${parsedDrafts.size} 项任务",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * 2. Daily Not-To-Do Restraint Card (今日不做清单).
 * Positive restraint contract: 1~2 boundaries per day, +8 Light Beans per kept boundary.
 */
@Composable
fun NotToDoTodayCard(
    todayRules: List<NotToDoRule>,
    yesterdayRules: List<NotToDoRule>,
    onToggleKept: (NotToDoRule) -> Unit,
    onDeleteRule: (NotToDoRule) -> Unit,
    onCarryYesterday: () -> Unit,
    onOpenAddDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalShichengAtmosphere.current
    val keptCount = todayRules.count { it.kept }
    val accent = Color(0xFF7C3AED)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("not_to_do_card"),
        shape = RoundedCornerShape(18.dp),
        color = atm.cardSurface,
        border = BorderStroke(1.dp, accent.copy(alpha = if (todayRules.isNotEmpty()) 0.30f else 0.18f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("🛡️", fontSize = 18.sp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "今日不做清单",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (todayRules.isEmpty()) {
                            "少做干扰项，比多列待办更易自律（守住 +8豆）"
                        } else {
                            "已守住 $keptCount/${todayRules.size} 条克制契约"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (todayRules.isEmpty() && yesterdayRules.isNotEmpty()) {
                    TextButton(
                        onClick = onCarryYesterday,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("not_to_do_carry_yesterday")
                    ) {
                        Text("沿用昨日", style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (todayRules.size < 2) {
                    FilledTonalButton(
                        onClick = onOpenAddDialog,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .heightIn(min = 32.dp)
                            .testTag("not_to_do_add_button")
                    ) {
                        Text("+ 定守戒", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (todayRules.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    todayRules.forEach { rule ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (rule.kept) BrandTeal.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onToggleKept(rule) }
                                .testTag("not_to_do_rule_${rule.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (rule.kept) Icons.Default.VerifiedUser else Icons.Default.Shield,
                                    contentDescription = if (rule.kept) "已守住" else "点击标记今日守住",
                                    tint = if (rule.kept) BrandTeal else accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = rule.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (rule.kept) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (rule.kept) BrandTeal else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (rule.kept) BrandTeal.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = if (rule.kept) "守住了 +8豆" else "点我打卡",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (rule.kept) BrandTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteRule(rule) },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "删除守戒",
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

@Composable
fun NotToDoAddDialog(
    existingTitlesToday: Set<String>,
    onAddRule: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("🛡️ 定一条今日不做清单") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "每天定 1~2 条温柔底线，守住即可在晚间收尾或首页打卡领取 +8 拾光豆：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("例如：22点前不刷短视频") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("not_to_do_dialog_input")
                )
                Text("快速点选常见守戒：", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DisciplinePlusEngine.NOT_TO_DO_PRESETS
                        .filterNot { it in existingTitlesToday }
                        .take(4)
                        .forEach { preset ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onAddRule(preset)
                                        onDismiss()
                                    }
                            ) {
                                Text(
                                    text = "+ $preset",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = input.trim().isNotEmpty(),
                onClick = {
                    onAddRule(input.trim())
                    onDismiss()
                },
                modifier = Modifier.testTag("not_to_do_dialog_confirm")
            ) { Text("立下守戒") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

/**
 * 3. Next Morning #1 Domino Sunrise Banner (明早第一颗多米诺).
 * Shown cleanly at the top of Today view when locked last night.
 */
@Composable
fun NextMorningDominoCard(
    domino: NextMorningDomino,
    onLaunchNow: () -> Unit,
    onMarkToppled: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalShichengAtmosphere.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("next_morning_domino_card"),
        shape = RoundedCornerShape(18.dp),
        color = BrandAmber.copy(alpha = if (atm.isDark) 0.16f else 0.10f),
        border = BorderStroke(1.dp, BrandAmber.copy(alpha = 0.36f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("🌅", fontSize = 20.sp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "昨晚为你锁定的「第一颗多米诺」",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (atm.isDark) BrandAmber else Color(0xFFB45309),
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = domino.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "关闭多米诺卡片", modifier = Modifier.size(16.dp))
                }
            }

            if (domino.firstStep.isNotBlank()) {
                Text(
                    text = "起手第一步：${domino.firstStep}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onLaunchNow,
                    modifier = Modifier
                        .weight(1.2f)
                        .heightIn(min = 42.dp)
                        .testTag("domino_launch_now_btn")
                ) {
                    Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("立刻开跑 5 分钟", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
                FilledTonalButton(
                    onClick = onMarkToppled,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = BrandTeal.copy(alpha = 0.18f),
                        contentColor = BrandTeal
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .testTag("domino_done_btn")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("已推倒", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * 10. Gentle Welcome-Back Sheet (温柔回归模式 · 防破窗救生圈).
 * Shown when user returns after 3+ inactive days.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WelcomeBackSheet(
    status: WelcomeBackStatus,
    onPackOverdueToSomeday: () -> Unit,
    onPackOverdueToTomorrow: () -> Unit,
    onCreateWarmupTask: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var overdueHandled by remember { mutableStateOf(false) }
    var warmupInput by remember { mutableStateOf("") }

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
                .testTag("welcome_back_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = BrandTeal.copy(alpha = 0.14f),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("🌿", fontSize = 22.sp)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "好久不见，欢迎回到拾程",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "离开的 ${status.inactiveDays} 天不算失败，重新打开就是新的开始",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (status.overdueTaskCount > 0 && !overdueHandled) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = BrandAmber.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, BrandAmber.copy(alpha = 0.26f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "先帮大脑减负：有 ${status.overdueTaskCount} 条历史逾期任务",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "别让满屏红色逾期吓退自己，一键温柔打包，今天从零负担重启：",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    onPackOverdueToSomeday()
                                    overdueHandled = true
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("welcome_pack_someday_btn")
                            ) {
                                Text("全部放入待定", style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = {
                                    onPackOverdueToTomorrow()
                                    overdueHandled = true
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("welcome_pack_tomorrow_btn")
                            ) {
                                Text("全移至明天", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            } else if (overdueHandled) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = BrandTeal.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "🍃 历史逾期已温柔打包完毕，页面瞬间清爽！",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandTeal,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "点亮今日火苗：定 1 件 2 分钟就能完成的小事",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("喝一杯温水", "整理书桌 2 分钟", "打开待办清掉 1 件小事", "做 5 次深呼吸").forEach { quick ->
                        AssistChip(
                            onClick = { warmupInput = quick },
                            label = { Text(quick, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = warmupInput,
                    onValueChange = { warmupInput = it },
                    placeholder = { Text("写下今天第一件微小热身任务（选填）") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("welcome_warmup_input")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) { Text("直接进入") }
                Button(
                    onClick = {
                        if (warmupInput.trim().isNotEmpty()) {
                            onCreateWarmupTask(warmupInput.trim())
                        }
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .heightIn(min = 48.dp)
                        .testTag("welcome_start_fresh_btn")
                ) {
                    Text(
                        text = if (warmupInput.trim().isNotEmpty()) "创建热身并重启 ✨" else "轻装重启今天 ✨",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * 4. Dedicated 2-Minute Lightning Kill Micro-Timer Dialog (⚡ 2 分钟极速秒杀).
 * 120-second crisp countdown for overcoming action inertia on small tasks.
 */
@Composable
fun TwoMinuteKillDialog(
    task: TaskEntity,
    onMarkCompleted: () -> Unit,
    onEscalateToFiveMinFocus: () -> Unit,
    onDismiss: () -> Unit
) {
    val totalSeconds = 120
    var remainingSeconds by remember(task.id) { mutableIntStateOf(totalSeconds) }
    var isRunning by remember(task.id) { mutableStateOf(true) }
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(isRunning, remainingSeconds) {
        if (isRunning && remainingSeconds > 0) {
            delay(1000L)
            remainingSeconds = (remainingSeconds - 1).coerceAtLeast(0)
            if (remainingSeconds == 0) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    }

    val progress = remainingSeconds.toFloat() / totalSeconds.toFloat()
    val mm = remainingSeconds / 60
    val ss = remainingSeconds % 60
    val timeText = "%02d:%02d".format(mm, ss)
    val ringColor = if (remainingSeconds == 0) BrandTeal else BrandAmber

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("two_min_kill_dialog")
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "⚡ 2 分钟极速秒杀",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = BrandAmber
                )
                Text(
                    text = task.title.ifBlank { "(无标题)" },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(168.dp)
                ) {
                    val trackColor = MaterialTheme.colorScheme.surfaceVariant
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
                        drawArc(
                            color = trackColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = stroke
                        )
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = 360f * progress,
                            useCenter = false,
                            style = stroke
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = timeText,
                            style = MonoNumeralStyle.copy(fontSize = 36.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = when {
                                remainingSeconds == 0 -> "时间到！搞定了吗？"
                                isRunning -> "别想太多，先做完它"
                                else -> "已暂停"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onMarkCompleted()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandTeal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("two_min_kill_done_btn")
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("搞定了！立即标记完成 (+10豆)", fontWeight = FontWeight.Bold)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { isRunning = !isRunning },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                    ) {
                        Text(if (isRunning) "暂停" else "继续")
                    }
                    FilledTonalButton(
                        onClick = {
                            onDismiss()
                            onEscalateToFiveMinFocus()
                        },
                        modifier = Modifier
                            .weight(1.2f)
                            .heightIn(min = 44.dp)
                            .testTag("two_min_escalate_btn")
                    ) {
                        Text("顺势转 5 分钟")
                    }
                }

                TextButton(onClick = onDismiss) {
                    Text("稍后再说", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
