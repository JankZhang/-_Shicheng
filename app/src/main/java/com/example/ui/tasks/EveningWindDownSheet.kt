package com.example.ui.tasks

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.DailyWindDownSummary
import com.example.core.DateTimeUtil
import com.example.core.DisciplineStreakInfo
import com.example.core.TimeHm
import com.example.system.ShareCardRenderer
import com.example.ui.components.WheelTimePickerDialog
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandIndigo
import com.example.ui.theme.BrandTeal

/**
 * 30-Second Evening Wind-Down Ritual BottomSheet:
 * 1) One-glance summary of today's wins (completed tasks, focus mins, habits, MIT)
 * 2) One-tap carry-over of today's unfinished tasks to tomorrow ("轻装入睡")
 * 3) 1-5 star mood rating + 1-sentence reflection note + shareable Daily Report PNG card
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EveningWindDownSheet(
    summary: DailyWindDownSummary,
    streak: DisciplineStreakInfo,
    windDownTimeHm: String,
    todayNotToDoRules: List<com.example.core.NotToDoRule> = emptyList(),
    onToggleNotToDoKept: (com.example.core.NotToDoRule) -> Unit = {},
    tomorrowDominoCandidates: List<com.example.data.local.TaskEntity> = emptyList(),
    initialDominoTitle: String = "",
    initialDominoTaskId: Long = 0L,
    initialDominoFirstStep: String = "",
    onSaveTomorrowDomino: (taskId: Long, title: String, firstStep: String) -> Unit = { _, _, _ -> },
    equippedSeal: com.example.core.CommemorativeSeal? = null,
    onCarryOverUnfinishedToTomorrow: () -> Unit,
    onUpdateWindDownTime: (String) -> Unit,
    onSaveReflection: (rating: Int, note: String) -> Unit,
    onShareResultMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var rating by remember(summary.savedReflection) {
        mutableIntStateOf(summary.savedReflection?.rating ?: 4)
    }
    var note by remember(summary.savedReflection) {
        mutableStateOf(summary.savedReflection?.note.orEmpty())
    }
    var dominoTaskId by remember(initialDominoTaskId) { mutableLongStateOf(initialDominoTaskId) }
    var dominoTitle by remember(initialDominoTitle) { mutableStateOf(initialDominoTitle) }
    var dominoFirstStep by remember(initialDominoFirstStep) { mutableStateOf(initialDominoFirstStep) }
    var showTimePicker by remember { mutableStateOf(false) }

    val dateLabel = "${summary.today.year}年${summary.today.month}月${summary.today.day}日 · ${DateTimeUtil.weekdayFullCn(summary.today.dayOfWeekIso())}"

    fun commitAllAndSave() {
        val trimmedTitle = dominoTitle.trim()
        if (trimmedTitle.isNotEmpty() || initialDominoTitle.isNotBlank()) {
            onSaveTomorrowDomino(
                if (trimmedTitle.isEmpty()) 0L else dominoTaskId,
                trimmedTitle,
                if (trimmedTitle.isEmpty()) "" else dominoFirstStep.trim()
            )
        }
        onSaveReflection(rating, note)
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
                .testTag("evening_winddown_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = BrandIndigo.copy(alpha = 0.14f),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Bedtime, contentDescription = null, tint = BrandIndigo, modifier = Modifier.size(20.dp))
                        }
                    }
                    Column {
                        Text("今日 30 秒收尾仪式", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(dateLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showTimePicker = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.Schedule, contentDescription = "修改晚间收尾时间", modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(windDownTimeHm, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 3-metric overview grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WindDownMetricTile(
                        label = "完成任务",
                        value = "${summary.completedTasksToday} 项",
                        accent = BrandIndigo,
                        modifier = Modifier.weight(1f)
                    )
                    WindDownMetricTile(
                        label = "有效专注",
                        value = "${summary.focusMinutesToday} 分",
                        accent = BrandAmber,
                        modifier = Modifier.weight(1f)
                    )
                    WindDownMetricTile(
                        label = "习惯打卡",
                        value = if (summary.habitsScheduledToday > 0) "${summary.habitsCheckedToday}/${summary.habitsScheduledToday}" else "${summary.habitsCheckedToday} 项",
                        accent = BrandTeal,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Today Not-To-Do check-off
                if (todayNotToDoRules.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF7C3AED).copy(alpha = 0.08f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "🛡️ 今日不做清单：今天守住了吗？",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            todayNotToDoRules.forEach { rule ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onToggleNotToDoKept(rule) }
                                        .padding(vertical = 4.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (rule.kept) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                        contentDescription = if (rule.kept) "已守住" else "标记守住",
                                        tint = if (rule.kept) BrandTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = rule.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (rule.kept) "已守住 +8豆" else "点我确认",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (rule.kept) BrandTeal else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Unfinished carry-over card
                if (summary.unfinishedTodayTasks.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = BrandAmber.copy(alpha = 0.10f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "今日还有 ${summary.unfinishedTodayTasks.size} 项未完待办",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "把没做完的事体面交给明天，今晚安心休息",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            FilledTonalButton(
                                onClick = onCarryOverUnfinishedToTomorrow,
                                modifier = Modifier.testTag("winddown_carryover_tomorrow")
                            ) {
                                Text("转至明天")
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = BrandTeal.copy(alpha = 0.10f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Verified, contentDescription = null, tint = BrandTeal, modifier = Modifier.size(18.dp))
                            Text(
                                text = "今日到期任务已全部清空，干得漂亮！",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = BrandTeal
                            )
                        }
                    }
                }

                // Tomorrow's #1 Domino Lock-In
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "🌅 锁定明早第一颗多米诺（选填）",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "睡前定好明早起床后推倒的第 1 件事，明早醒来零犹豫直接开跑：",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (tomorrowDominoCandidates.isNotEmpty()) {
                            androidx.compose.foundation.layout.FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                tomorrowDominoCandidates.take(5).forEach { cand ->
                                    FilterChip(
                                        selected = dominoTaskId == cand.id && dominoTitle == cand.title,
                                        onClick = {
                                            dominoTaskId = cand.id
                                            dominoTitle = cand.title
                                        },
                                        label = {
                                            Text(
                                                text = cand.title.take(14),
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1
                                            )
                                        }
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = dominoTitle,
                            onValueChange = {
                                dominoTitle = it
                                if (tomorrowDominoCandidates.none { c -> c.title == it }) dominoTaskId = 0L
                            },
                            label = { Text("明早最先做的第 1 件事") },
                            placeholder = { Text("例如：写完开题报告第一段") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("winddown_domino_title_input")
                        )
                        if (dominoTitle.isNotBlank()) {
                            OutlinedTextField(
                                value = dominoFirstStep,
                                onValueChange = { dominoFirstStep = it },
                                label = { Text("2 分钟起手动作（选填）") },
                                placeholder = { Text("例如：打开文档先列 3 个小标题") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("winddown_domino_step_input")
                            )
                        }
                    }
                }

                // Star self-rating
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val moodHint = when (rating) {
                        5 -> "满格状态 · 成就感拉满"
                        4 -> "稳步推进 · 值得肯定"
                        3 -> "平实度过 · 保持节奏"
                        2 -> "略显疲惫 · 允许慢一点"
                        else -> "辛苦了 · 明天重新出发"
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("今日状态自评", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Text(moodHint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        (1..5).forEach { star ->
                            IconButton(
                                onClick = { rating = star },
                                modifier = Modifier.testTag("winddown_star_$star")
                            ) {
                                Icon(
                                    imageVector = if (star <= rating) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = "$star 颗星",
                                    tint = if (star <= rating) BrandAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                    }
                }

                // 1-sentence reflection / gratitude
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("今日一句话小确幸 / 复盘（选填）") },
                    placeholder = { Text("例如：攻克了拖延两天的难题，早点睡！") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("winddown_reflection_input")
                )

                if (equippedSeal != null) {
                    Text(
                        text = "🏮 战报图将自动加盖当前佩戴印章「${equippedSeal.inscription}」",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(equippedSeal.colorArgb)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        commitAllAndSave()
                        ShareCardRenderer.shareDailyWindDownCard(
                            context = context,
                            dateLabel = dateLabel,
                            streakDays = streak.currentStreakDays,
                            completedTasks = summary.completedTasksToday,
                            focusMinutes = summary.focusMinutesToday,
                            habitsChecked = summary.habitsCheckedToday,
                            habitsScheduled = summary.habitsScheduledToday,
                            mitCompleted = summary.mitCompletedCount,
                            mitTotal = summary.mitTotalCount,
                            rating = rating,
                            reflectionNote = note,
                            seal = equippedSeal,
                            onFailure = { onShareResultMessage(it.message ?: "生成战报图失败") }
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("winddown_share_btn")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("战报图")
                }
                Button(
                    onClick = { commitAllAndSave() },
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("winddown_save_btn")
                ) {
                    Icon(Icons.Default.Done, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("完成今日收尾")
                }
            }
        }
    }

    if (showTimePicker) {
        WheelTimePickerDialog(
            title = "设置晚间收尾高亮时间",
            initialTime = TimeHm.parse(windDownTimeHm) ?: TimeHm(21, 30),
            onDismiss = { showTimePicker = false },
            onConfirm = { picked ->
                showTimePicker = false
                onUpdateWindDownTime(picked.toHmString())
            }
        )
    }
}

@Composable
private fun WindDownMetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.10f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
