package com.example.ui.stats

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Drafts
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.DateTimeUtil
import com.example.core.DateYmd
import com.example.core.MonthlyJournalSummary
import com.example.core.MotivationAdvancedEngine
import com.example.core.TimeCapsuleLetter
import com.example.data.local.CountdownEntity
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandIndigo
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.LocalShichengAtmosphere
import com.example.ui.theme.MonoNumeralStyle

/**
 * Monthly Time-Capsule Journal Card:
 * Turns monthly numbers into a warm story with concrete real-world metaphors and 1-tap share.
 */
@Composable
fun MonthlyJournalCard(
    summary: MonthlyJournalSummary,
    canGoNextMonth: Boolean,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onShareJournal: () -> Unit,
    equippedSeal: com.example.core.CommemorativeSeal? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "📖 月度拾光手账",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "把每一寸认真度过的时光装订成册",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrevMonth) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "上一个月")
                }
                Text(
                    text = "${summary.year}年${summary.month}月",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                IconButton(enabled = canGoNextMonth, onClick = onNextMonth) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "下一个月")
                }
            }
        }

        // Metaphor highlight banner (with optional equipped commemorative seal stamp)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = BrandAmber.copy(alpha = 0.14f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "✨ ${summary.equivalentMilestoneText}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (equippedSeal != null) {
                    EasternSealStamp(
                        seal = equippedSeal,
                        sizeDp = 46.dp,
                        modifier = Modifier.testTag("monthly_journal_equipped_seal")
                    )
                }
            }
        }

        val hoursText = String.format("%.1fh", summary.totalFocusMinutes / 60.0)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            JournalMetricBox(
                value = if (summary.totalFocusMinutes >= 60) hoursText else "${summary.totalFocusMinutes}分",
                label = "累计专注",
                modifier = Modifier.weight(1f)
            )
            JournalMetricBox(
                value = "${summary.totalCompletedTasks}项",
                label = "完成任务",
                modifier = Modifier.weight(1f)
            )
            JournalMetricBox(
                value = "${summary.totalHabitCheckIns}次",
                label = "习惯打卡",
                modifier = Modifier.weight(1f)
            )
        }

        val activeFrac = (summary.activeDaysCount.toFloat() / summary.totalDaysInMonth.coerceAtLeast(1)).coerceIn(0f, 1f)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "本月点亮自律日",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${summary.activeDaysCount} / ${summary.totalDaysInMonth} 天",
                    style = MonoNumeralStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = BrandTeal)
                )
            }
            LinearProgressIndicator(
                progress = { activeFrac },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = BrandTeal,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
        }

        // Personal footprint details
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = LocalShichengAtmosphere.current.tonalPillBg.copy(alpha = 0.65f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "🏷️ 本月关键词：${summary.topTagOrTheme}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
                if (summary.earliestStartHm != null || summary.latestFinishHm != null) {
                    val timePieces = buildList {
                        summary.earliestStartHm?.let { add("最早开跑 $it") }
                        summary.latestFinishHm?.let { add("最晚伏案 $it") }
                    }.joinToString(" · ")
                    Text(
                        text = "🕰️ 足迹时刻：$timePieces",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (summary.bestDayIso != null && summary.bestDayFocusMins > 0) {
                    Text(
                        text = "🏆 巅峰专注日：${summary.bestDayIso}（单日 ${summary.bestDayFocusMins} 分钟）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                summary.reflectionHighlight?.let { quote ->
                    Text(
                        text = "💭 晚间复盘摘录：「$quote」",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        OutlinedButton(
            onClick = onShareJournal,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("share_monthly_journal_button")
        ) {
            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (equippedSeal != null) {
                    "生成 ${summary.month} 月手账长图（附「${equippedSeal.inscription}」印章）"
                } else {
                    "生成并分享 ${summary.month} 月拾光手账长图"
                },
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun JournalMetricBox(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = LocalShichengAtmosphere.current.tonalPillBg.copy(alpha = 0.68f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MonoNumeralStyle.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                ),
                textAlign = TextAlign.Center
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * "Write to 30-Day Future Self" Sealed Time Capsule Letters Card.
 */
@Composable
fun TimeCapsuleLettersCard(
    letters: List<TimeCapsuleLetter>,
    countdowns: List<CountdownEntity>,
    today: DateYmd,
    currentTotalFocusMinutes: Int,
    currentTotalTasksDone: Int,
    currentStreakDays: Int,
    onCreateLetter: (title: String, body: String, unlockDateIso: String) -> Unit,
    onMarkOpened: (letterId: String) -> Unit,
    onDeleteLetter: (letterId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showWriteDialog by remember { mutableStateOf(false) }
    var readingLetter by remember { mutableStateOf<TimeCapsuleLetter?>(null) }
    var pendingDeleteLetter by remember { mutableStateOf<TimeCapsuleLetter?>(null) }
    val todayIso = today.toIsoString()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "✉️ 写给未来自己的时光胶囊",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "封存此刻的心境与数据，等到目标日再拆封见证蜕变",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = { showWriteDialog = true },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.testTag("write_time_capsule_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("写一封信", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }

        if (letters.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = BrandIndigo.copy(alpha = 0.10f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showWriteDialog = true }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Default.MarkEmailUnread,
                        contentDescription = null,
                        tint = BrandIndigo,
                        modifier = Modifier.size(26.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "封存你的第一封时光胶囊",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "写给 30 天后的自己，或绑定到某个重要倒计时当天自动解锁。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            letters.forEach { letter ->
                val isUnlocked = letter.unlockDateIso <= todayIso
                val unlockDate = DateYmd.parse(letter.unlockDateIso)
                val daysLeft = unlockDate?.let { DateTimeUtil.daysBetween(today, it).coerceAtLeast(0) } ?: 0
                val isUnreadUnlocked = isUnlocked && letter.openedAt == null

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = when {
                        isUnreadUnlocked -> BrandAmber.copy(alpha = 0.16f)
                        isUnlocked -> BrandTeal.copy(alpha = 0.10f)
                        else -> LocalShichengAtmosphere.current.tonalPillBg.copy(alpha = 0.65f)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(enabled = isUnlocked) {
                            readingLetter = letter
                            if (letter.openedAt == null) {
                                onMarkOpened(letter.id)
                            }
                        }
                        .testTag("capsule_item_${letter.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = when {
                                !isUnlocked -> Icons.Default.Lock
                                isUnreadUnlocked -> Icons.Default.MarkEmailUnread
                                else -> Icons.Default.Drafts
                            },
                            contentDescription = null,
                            tint = when {
                                isUnreadUnlocked -> BrandAmber
                                isUnlocked -> BrandTeal
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = letter.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isUnlocked) {
                                    "写于 ${letter.createdDateIso} · 已于 ${letter.unlockDateIso} 解锁"
                                } else {
                                    "封存中 · 还有 $daysLeft 天可拆封（${letter.unlockDateIso}）"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isUnlocked) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isUnreadUnlocked) BrandAmber else BrandTeal.copy(alpha = 0.20f)
                            ) {
                                Text(
                                    text = if (isUnreadUnlocked) "拆封读信" else "重读",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isUnreadUnlocked) Color.White else BrandTeal,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        } else {
                            IconButton(
                                onClick = { pendingDeleteLetter = letter }
                            ) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = "删除封存信",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showWriteDialog) {
        val initialAutoTitle = "给 30 天后自己的信"
        var title by remember { mutableStateOf(initialAutoTitle) }
        var lastAutoTitle by remember { mutableStateOf(initialAutoTitle) }
        var body by remember { mutableStateOf("") }
        val unlockChoices = remember(today, countdowns) {
            buildList {
                add("30天后" to today.plusDays(30).toIsoString())
                add("60天后" to today.plusDays(60).toIsoString())
                add("90天后" to today.plusDays(90).toIsoString())
                com.example.core.CountdownEngine.sortCountdowns(countdowns, today)
                    .filter { (_, info) -> info.nextSolarDate > today }
                    .take(3)
                    .forEach { (cd, info) ->
                        add("${cd.name.take(6)}当天" to info.nextSolarDate.toIsoString())
                    }
            }
        }
        var selectedUnlockIso by remember { mutableStateOf(unlockChoices.first().second) }

        AlertDialog(
            onDismissRequest = { showWriteDialog = false },
            title = { Text("封存时光胶囊", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "拆封日期（到期前正文会严格保密）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        unlockChoices.forEach { (label, iso) ->
                            FilterChip(
                                selected = selectedUnlockIso == iso,
                                onClick = {
                                    selectedUnlockIso = iso
                                    val nextAutoTitle = "给${label}的自己"
                                    if (title.isBlank() || title == lastAutoTitle) {
                                        title = nextAutoTitle
                                    }
                                    lastAutoTitle = nextAutoTitle
                                },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it.take(30) },
                        label = { Text("信件标题") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it.take(320) },
                        label = { Text("想对未来的自己说什么") },
                        placeholder = { Text("比如：现在的你正在咬牙坚持哪件事？希望拆封那天已经走到哪一步了？") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "📌 将同时封存此刻快照：累计专注 ${currentTotalFocusMinutes} 分 · 已完成 ${currentTotalTasksDone} 项任务 · 连胜 ${currentStreakDays} 天",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = body.trim().isNotEmpty(),
                    onClick = {
                        onCreateLetter(
                            title.trim().ifBlank { "给未来自己的一封信" },
                            body.trim(),
                            selectedUnlockIso
                        )
                        showWriteDialog = false
                    },
                    modifier = Modifier.testTag("confirm_seal_capsule_button")
                ) {
                    Text("正式封存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showWriteDialog = false }) { Text("取消") }
            }
        )
    }

    readingLetter?.let { letter ->
        val focusDelta = (currentTotalFocusMinutes - letter.createdFocusMinutesSnapshot).coerceAtLeast(0)
        val tasksDelta = (currentTotalTasksDone - letter.createdTasksDoneSnapshot).coerceAtLeast(0)
        AlertDialog(
            onDismissRequest = { readingLetter = null },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("💌 ${letter.title}", fontWeight = FontWeight.Bold)
                    Text(
                        text = "来自 ${letter.createdDateIso} 的自己",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = BrandAmber.copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = letter.body,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = BrandTeal.copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "🌱 从写信那天到今天，你已经走了这么远：",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = BrandTeal
                            )
                            Text(
                                text = "• 累计专注新增 +$focusDelta 分钟（${letter.createdFocusMinutesSnapshot} → $currentTotalFocusMinutes）",
                                style = MaterialTheme.typography.labelSmall
                            )
                            Text(
                                text = "• 完成任务新增 +$tasksDelta 项（${letter.createdTasksDoneSnapshot} → $currentTotalTasksDone）",
                                style = MaterialTheme.typography.labelSmall
                            )
                            Text(
                                text = "• 当时连续自律 ${letter.createdStreakSnapshot} 天 → 当前连续自律 $currentStreakDays 天",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { readingLetter = null },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandTeal, contentColor = Color.White)
                ) {
                    Text("珍藏这份成长")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingDeleteLetter = letter
                    }
                ) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            }
        )
    }

    pendingDeleteLetter?.let { target ->
        val isStillSealed = target.unlockDateIso > todayIso
        AlertDialog(
            onDismissRequest = { pendingDeleteLetter = null },
            title = { Text("确认删除时光胶囊？", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    if (isStillSealed) {
                        "「${target.title}」尚未到达拆封日期（${target.unlockDateIso}），删除后无法恢复，确定要销毁这封封存信吗？"
                    } else {
                        "确定要永久删除「${target.title}」吗？删除后无法恢复。"
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteLetter(target.id)
                        if (readingLetter?.id == target.id) {
                            readingLetter = null
                        }
                        pendingDeleteLetter = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_capsule_button")
                ) {
                    Text("确认删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteLetter = null }) { Text("取消") }
            }
        )
    }
}
