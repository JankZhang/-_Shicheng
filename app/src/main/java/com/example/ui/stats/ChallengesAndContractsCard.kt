package com.example.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Verified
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
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.core.DateYmd
import com.example.core.DisciplineContract
import com.example.core.DisciplineContractProgress
import com.example.core.TimeCalibrationStats
import com.example.core.WeeklyChallengeItem
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandIndigo
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.LocalShichengAtmosphere
import com.example.ui.theme.MonoNumeralStyle
import kotlin.math.abs

/**
 * Adaptive Weekly Micro-Challenges Card:
 * 3 dynamic weekly missions calibrated against last week's real pace, awarding Light Beans on claim.
 */
@Composable
fun WeeklyChallengesCard(
    challenges: List<WeeklyChallengeItem>,
    onClaim: (WeeklyChallengeItem) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "🎯 本周自适应小挑战",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "基于你上周真实节奏动态定制，完成后一键领取拾光豆。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        challenges.forEach { item ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = LocalShichengAtmosphere.current.tonalPillBg.copy(alpha = 0.65f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("weekly_challenge_${item.id}")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(item.emoji, fontSize = 22.sp)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        when {
                            item.isClaimed -> {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = BrandTeal.copy(alpha = 0.16f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = null,
                                            tint = BrandTeal,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            "已领取",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = BrandTeal
                                        )
                                    }
                                }
                            }
                            item.isCompleted -> {
                                Button(
                                    onClick = { onClaim(item) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = BrandAmber,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .height(34.dp)
                                        .testTag("claim_challenge_${item.id}")
                                ) {
                                    Text(
                                        "领 +${item.rewardBeans} 豆",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            else -> {
                                Text(
                                    text = "${item.currentValue}/${item.targetValue}${item.unit}",
                                    style = MonoNumeralStyle.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }
                        }
                    }
                    LinearProgressIndicator(
                        progress = { item.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = if (item.isCompleted) BrandTeal else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                }
            }
        }
    }
}

/**
 * 7 / 14 / 21-Day Personal Discipline Contract Card + Certificate Share.
 */
@Composable
fun DisciplineContractCard(
    activeProgress: DisciplineContractProgress?,
    completedContracts: List<DisciplineContract>,
    today: DateYmd,
    onCreateContract: (title: String, pledge: String, reward: String, durationDays: Int) -> Unit,
    onCompleteContract: (DisciplineContract, Int) -> Unit,
    onAbandonContract: () -> Unit,
    onShareCertificate: (DisciplineContract, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var showAbandonConfirm by remember { mutableStateOf(false) }
    var claimingContractId by remember(activeProgress?.contract?.id) { mutableStateOf<String?>(null) }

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
                    text = "📜 7 / 14 / 21 天自律契约",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "给自己签下一份短期约定，达标 ≥80% 即可收获纪念书与 +50 拾光豆",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (activeProgress == null) {
                Button(
                    onClick = { showCreateDialog = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.testTag("create_contract_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("立下契约", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (activeProgress == null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showCreateDialog = true }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Default.Verified,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "尚未开启自律契约",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "点此挑选 7 天试水 / 14 天巩固 / 21 天养成，写下你的承诺与达标犒劳。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            val c = activeProgress.contract
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.26f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("active_discipline_contract_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = c.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "第 ${activeProgress.elapsedDays}/${c.durationDays} 天 · 已点亮 ${activeProgress.litDaysCount} 天（达标线 ${activeProgress.requiredLitDays} 天）",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = BrandIndigo.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "${c.durationDays} 天契约",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = BrandIndigo,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (c.pledge.isNotBlank()) {
                        Text(
                            text = "✍️ 承诺：${c.pledge}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (c.rewardText.isNotBlank()) {
                        Text(
                            text = "🎁 达标奖励：${c.rewardText}",
                            style = MaterialTheme.typography.labelMedium,
                            color = BrandAmber,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    // Visual 7-column day progress grid
                    val rows = activeProgress.dayStatuses.chunked(7)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        rows.forEachIndexed { rowIdx, rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rowItems.forEachIndexed { colIdx, (dayDate, lit) ->
                                    val dayNum = rowIdx * 7 + colIdx + 1
                                    val isToday = dayDate == today
                                    val isFuture = dayDate > today
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    lit -> BrandTeal
                                                    isToday -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                                    isFuture -> MaterialTheme.colorScheme.surfaceContainerHigh
                                                    else -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                                                }
                                            )
                                            .then(
                                                if (isToday) {
                                                    Modifier.border(
                                                        width = 1.5.dp,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        shape = CircleShape
                                                    )
                                                } else Modifier
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (lit) {
                                            Icon(
                                                Icons.Default.Check,
                                                contentDescription = "第${dayNum}天已点亮",
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        } else {
                                            Text(
                                                text = "$dayNum",
                                                style = MonoNumeralStyle.copy(
                                                    fontSize = 11.sp,
                                                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (isFuture) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                                                )
                                            )
                                        }
                                    }
                                }
                                repeat(7 - rowItems.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when {
                            activeProgress.isSuccess -> {
                                Button(
                                    enabled = claimingContractId != c.id,
                                    onClick = {
                                        if (claimingContractId == c.id) return@Button
                                        claimingContractId = c.id
                                        onCompleteContract(c, activeProgress.litDaysCount)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = BrandAmber,
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("complete_contract_button")
                                ) {
                                    Icon(Icons.Default.EmojiEvents, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("契约达成 · 领 +50 豆并归档", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { onShareCertificate(c, activeProgress.litDaysCount) },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = "分享契约纪念书", modifier = Modifier.size(16.dp))
                                }
                            }
                            activeProgress.isPeriodFinished -> {
                                OutlinedButton(
                                    onClick = onAbandonContract,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("周期已结束 · 归零重新立约")
                                }
                            }
                            else -> {
                                OutlinedButton(
                                    onClick = { onShareCertificate(c, activeProgress.litDaysCount) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("分享进度卡片", style = MaterialTheme.typography.labelMedium)
                                }
                                TextButton(onClick = { showAbandonConfirm = true }) {
                                    Text("解除契约", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (completedContracts.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "🏅 已履约纪念墙（${completedContracts.size} 份）",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                completedContracts.take(5).forEach { done ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BrandTeal.copy(alpha = 0.10f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Verified,
                                contentDescription = null,
                                tint = BrandTeal,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${done.title}（${done.durationDays} 天）",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "起于 ${done.startDateIso}" +
                                        (done.completedLitDays?.let { " · 点亮 $it/${done.durationDays} 天" } ?: "") +
                                        if (done.rewardText.isNotBlank()) " · 奖励：${done.rewardText}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { onShareCertificate(done, done.completedLitDays ?: done.durationDays) }
                            ) {
                                Icon(
                                    Icons.Default.Share,
                                    contentDescription = "分享纪念书",
                                    tint = BrandTeal,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var duration by remember { mutableIntStateOf(7) }
        var title by remember { mutableStateOf("") }
        var pledge by remember { mutableStateOf("") }
        var reward by remember { mutableStateOf("") }
        val presets = remember {
            listOf(
                Triple("每日至少 1 轮深度专注", "不刷短视频，先完成 25 分钟再看手机", "吃一顿心仪大餐"),
                Triple("早睡早起节奏重塑", "23:30 前放下手机，次日完成晨间启动", "买一件喜欢的小物"),
                Triple("备考核心任务稳推进", "每天优先推进今日 1 件核心主线", "周末彻底放松半天")
            )
        }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("立下自律契约", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(7 to "7天试水", 14 to "14天巩固", 21 to "21天养成").forEach { (days, lbl) ->
                            FilterChip(
                                selected = duration == days,
                                onClick = { duration = days },
                                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        presets.forEachIndexed { i, (pTitle, pPledge, pReward) ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        title = pTitle
                                        pledge = pPledge
                                        reward = pReward
                                    }
                            ) {
                                Text(
                                    text = listOf("专注", "作息", "备考")[i],
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it.take(28) },
                        label = { Text("契约主题") },
                        placeholder = { Text("例如：连续 7 天完成每日 1 轮专注") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pledge,
                        onValueChange = { pledge = it.take(60) },
                        label = { Text("对自己的承诺（选填）") },
                        placeholder = { Text("例如：哪怕很累也至少做 5 分钟起步") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = reward,
                        onValueChange = { reward = it.take(40) },
                        label = { Text("达标后给自己的奖励（选填）") },
                        placeholder = { Text("例如：喝一杯最喜欢的饮品 / 看场电影") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = title.trim().isNotEmpty(),
                    onClick = {
                        onCreateContract(title.trim(), pledge.trim(), reward.trim(), duration)
                        showCreateDialog = false
                    },
                    modifier = Modifier.testTag("confirm_create_contract_button")
                ) {
                    Text("签下契约")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("取消") }
            }
        )
    }

    if (showAbandonConfirm) {
        AlertDialog(
            onDismissRequest = { showAbandonConfirm = false },
            title = { Text("提前解除当前契约？") },
            text = { Text("解除后当前进度将清空，你随时可以重新立一份更贴合当下节奏的新契约。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showAbandonConfirm = false
                        onAbandonContract()
                    }
                ) { Text("确认解除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showAbandonConfirm = false }) { Text("继续坚持") }
            }
        )
    }
}

/**
 * Time Estimation Calibration Card:
 * Compares estimated vs actual pomodoros on finished tasks to cure the planning fallacy.
 */
@Composable
fun TimeCalibrationCard(
    stats: TimeCalibrationStats,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    Icons.Default.Timer,
                    contentDescription = null,
                    tint = BrandIndigo,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "时间估算校准",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = when {
                    stats.sampleCount == 0 -> MaterialTheme.colorScheme.surfaceContainerHigh
                    abs(stats.biasPercent) <= 15 -> BrandTeal.copy(alpha = 0.16f)
                    else -> BrandAmber.copy(alpha = 0.18f)
                }
            ) {
                Text(
                    text = stats.accuracyLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = when {
                        stats.sampleCount == 0 -> MaterialTheme.colorScheme.onSurfaceVariant
                        abs(stats.biasPercent) <= 15 -> BrandTeal
                        else -> BrandAmber
                    },
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        }

        if (stats.sampleCount > 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CalibrationStatTile(
                    label = "已校准任务",
                    value = "${stats.sampleCount} 项",
                    modifier = Modifier.weight(1f)
                )
                CalibrationStatTile(
                    label = "累计预估",
                    value = "${stats.totalEstimatedPomos} 🍅",
                    modifier = Modifier.weight(1f)
                )
                CalibrationStatTile(
                    label = "实际投入",
                    value = "${stats.totalActualPomos} 🍅",
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Text(
            text = stats.advice,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CalibrationStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = LocalShichengAtmosphere.current.tonalPillBg.copy(alpha = 0.65f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MonoNumeralStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
