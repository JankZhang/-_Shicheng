package com.example.ui.stats

import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.*
import com.example.ui.components.TintedIconBadge
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandIndigo
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.LocalShichengAtmosphere
import com.example.ui.theme.MonoNumeralStyle
import com.example.ui.theme.TonalPillChip

@Immutable
data class EditableAchievementTarget(
    val key: String,
    val title: String,
    val subtitle: String,
    val categoryLabel: String,
    val isUnlocked: Boolean,
    val unlockedAt: Long?,
    val progressLabel: String,
    val progressFraction: Float,
    val blessingMessage: String
)

/**
 * Period-scoped achievement breakdown card:
 * Shows primary achievements for the current granularity (Day/Week/Month/Year)
 * plus nested lower-granularity achievement completion stats (e.g., Daily in Week,
 * Weekly & Daily in Month, Monthly & Weekly & Daily in Year).
 */
@Composable
fun PeriodAchievementsCardBody(
    report: PeriodAchievementReport,
    rewards: Map<String, String>,
    claimedRewards: Set<String>,
    onInspectKey: (key: String) -> Unit
) {
    val tabLabels = remember(report) {
        buildList {
            add("${report.range.label}成就 (${report.primaryCompletedCount}/${report.primaryTotalCount})")
            report.nestedGroups.forEach { grp ->
                val shortCat = when (grp.sourceCategory) {
                    AchievementCategory.DAILY -> "日成就"
                    AchievementCategory.WEEKLY -> "周成就"
                    AchievementCategory.MONTHLY -> "月成就"
                    else -> grp.sourceCategory.shortLabel
                }
                add("$shortCat (${grp.totalCompletions})")
            }
        }
    }
    var selectedTab by remember(report.range.granularity) { mutableIntStateOf(0) }
    val safeTab = selectedTab.coerceIn(0, (tabLabels.size - 1).coerceAtLeast(0))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_period_achievements_body"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (tabLabels.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tabLabels.forEachIndexed { idx, label ->
                    TonalPillChip(
                        label = label,
                        selected = safeTab == idx,
                        onClick = { selectedTab = idx },
                        modifier = Modifier.testTag("period_ach_tab_$idx")
                    )
                }
            }
        }

        if (safeTab == 0) {
            report.primaryItems.forEach { item ->
                val reward = rewards[item.key]
                val claimed = item.key in claimedRewards
                PeriodAchievementItemRow(
                    item = item,
                    reward = reward,
                    claimed = claimed,
                    onClick = { onInspectKey(item.key) }
                )
            }
        } else {
            val group = report.nestedGroups.getOrNull(safeTab - 1)
            if (group != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LocalShichengAtmosphere.current.tonalPillBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = group.groupTitle,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "累计达成 ${group.totalCompletions} 次",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                group.rows.forEach { row ->
                    val reward = rewards[row.key]
                    val claimed = row.key in claimedRewards
                    NestedAchievementStatRow(
                        row = row,
                        reward = reward,
                        claimed = claimed,
                        onClick = { onInspectKey(row.key) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PeriodAchievementItemRow(
    item: PeriodAchievementItem,
    reward: String?,
    claimed: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val accent = if (item.isCompleted) BrandAmber else MaterialTheme.colorScheme.primary
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                if (item.isCompleted) {
                    Brush.horizontalGradient(
                        listOf(
                            BrandAmber.copy(alpha = 0.16f),
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                        )
                    )
                } else {
                    Brush.horizontalGradient(
                        listOf(
                            MaterialTheme.colorScheme.surfaceContainerLow,
                            MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    )
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TintedIconBadge(
                icon = if (item.isCompleted) Icons.Default.EmojiEvents else Icons.Default.TrackChanges,
                tint = if (item.isCompleted) BrandAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                size = 34.dp,
                iconSize = 18.dp,
                cornerRadius = 10.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = CircleShape,
                color = if (item.isCompleted) BrandAmber.copy(alpha = 0.20f) else MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Text(
                    text = if (item.isCompleted) "已达成" else "${item.currentValue}/${item.targetValue}${item.unitLabel}",
                    style = MonoNumeralStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    color = if (item.isCompleted) BrandAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
        }

        LinearProgressIndicator(
            progress = { item.progressFraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(CircleShape),
            color = accent,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
        )

        if (!reward.isNullOrBlank()) {
            RewardInlineBadge(reward = reward, claimed = claimed)
        }
    }
}

@Composable
private fun NestedAchievementStatRow(
    row: NestedAchievementRow,
    reward: String?,
    claimed: Boolean,
    onClick: () -> Unit
) {
    val pct = if (row.totalUnits > 0) (row.completedUnits * 100) / row.totalUnits else 0
    val hasAny = row.completedUnits > 0
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = row.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = row.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = if (hasAny) BrandTeal.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = "${row.completedUnits}/${row.totalUnits}${row.unitName} · ${pct}%",
                        style = MonoNumeralStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                        color = if (hasAny) BrandTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            if (row.slotHits.isNotEmpty() && row.slotHits.size <= 12) {
                // Visual mini slot pills (7 days for week, 4-6 weeks for month, 12 months for year)
                val rowsOfSlots = if (row.slotHits.size > 7) {
                    row.slotHits.indices.chunked(6)
                } else {
                    listOf(row.slotHits.indices.toList())
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    rowsOfSlots.forEach { chunk ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            chunk.forEach { i ->
                                val hit = row.slotHits[i]
                                val lbl = row.slotLabels.getOrNull(i).orEmpty()
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = if (hit) {
                                        BrandAmber.copy(alpha = 0.24f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(24.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = lbl,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            fontWeight = if (hit) FontWeight.Bold else FontWeight.Normal,
                                            color = if (hit) BrandAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LinearProgressIndicator(
                    progress = { row.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                    color = if (hasAny) BrandTeal else MaterialTheme.colorScheme.outlineVariant,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            }

            if (!reward.isNullOrBlank()) {
                RewardInlineBadge(reward = reward, claimed = claimed)
            }
        }
    }
}

/**
 * Full multi-category Achievement Showcase + Long-Term Stage & Grand Slam Blessings + Reward Management.
 */
@Composable
fun AllAchievementsShowcaseBody(
    badges: List<BadgeItem>,
    milestoneBlessings: List<AchievementMilestoneBlessing>,
    rewards: Map<String, String>,
    claimedRewards: Set<String>,
    onInspectBadge: (BadgeItem) -> Unit,
    onInspectBlessing: (AchievementMilestoneBlessing) -> Unit,
    onReplayBlessing: (AchievementMilestoneBlessing) -> Unit
) {
    // null = All, "REWARDS" = Only with rewards, else AchievementCategory.name
    var selectedFilter by remember { mutableStateOf("ALL") }

    val longTermCount = remember(badges) { badges.count { it.category == AchievementCategory.LONG_TERM } }
    val longTermUnlocked = remember(badges) { badges.count { it.category == AchievementCategory.LONG_TERM && it.isUnlocked } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("stats_all_achievements_body"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Long-Term Stage Blessings & All-Achievements Grand Slam Panel
        if (milestoneBlessings.isNotEmpty()) {
            MilestoneBlessingsPanel(
                longTermUnlocked = longTermUnlocked,
                longTermTotal = longTermCount,
                blessings = milestoneBlessings,
                rewards = rewards,
                onInspectBlessing = onInspectBlessing,
                onReplayBlessing = onReplayBlessing
            )
        }

        // Category Filter Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TonalPillChip(
                label = "全部 (${badges.count { it.isUnlocked }}/${badges.size})",
                selected = selectedFilter == "ALL",
                onClick = { selectedFilter = "ALL" }
            )
            AchievementCategory.entries.forEach { cat ->
                val catBadges = badges.filter { it.category == cat }
                TonalPillChip(
                    label = "${cat.shortLabel} (${catBadges.count { it.isUnlocked }}/${catBadges.size})",
                    selected = selectedFilter == cat.name,
                    onClick = { selectedFilter = cat.name },
                    modifier = Modifier.testTag("ach_filter_${cat.name.lowercase()}")
                )
            }
            val rewardedBadgeCount = remember(badges, rewards) {
                badges.count { !rewards[it.key].isNullOrBlank() }
            }
            LaunchedEffect(rewardedBadgeCount) {
                if (selectedFilter == "REWARDS" && rewardedBadgeCount == 0) {
                    selectedFilter = "ALL"
                }
            }
            if (rewardedBadgeCount > 0) {
                TonalPillChip(
                    label = "已设奖励 ($rewardedBadgeCount)",
                    selected = selectedFilter == "REWARDS",
                    onClick = { selectedFilter = "REWARDS" }
                )
            }
        }

        val displayed = remember(badges, selectedFilter, rewards) {
            when (selectedFilter) {
                "ALL" -> badges
                "REWARDS" -> badges.filter { !rewards[it.key].isNullOrBlank() }
                else -> badges.filter { it.category.name == selectedFilter }
            }
        }

        if (displayed.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "暂无匹配成就",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            displayed.forEach { badge ->
                val reward = rewards[badge.key]
                val claimed = badge.key in claimedRewards
                BadgeShowcaseCard(
                    badge = badge,
                    reward = reward,
                    claimed = claimed,
                    onClick = { onInspectBadge(badge) }
                )
            }
        }
    }
}

@Composable
private fun MilestoneBlessingsPanel(
    longTermUnlocked: Int,
    longTermTotal: Int,
    blessings: List<AchievementMilestoneBlessing>,
    rewards: Map<String, String>,
    onInspectBlessing: (AchievementMilestoneBlessing) -> Unit,
    onReplayBlessing: (AchievementMilestoneBlessing) -> Unit
) {
    val ltFraction = if (longTermTotal > 0) (longTermUnlocked.toFloat() / longTermTotal).coerceIn(0f, 1f) else 0f
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            BrandAmber.copy(alpha = 0.12f),
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                        )
                    )
                )
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = BrandAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "长期积累阶段祝福与全成就满贯",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "$longTermUnlocked/$longTermTotal",
                    style = MonoNumeralStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    color = BrandAmber
                )
            }

            LinearProgressIndicator(
                progress = { ltFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = BrandAmber,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                blessings.forEach { b ->
                    val isGrand = b.kind == BlessingKind.ALL_ACHIEVEMENTS
                    val hasReward = !rewards[b.key].isNullOrBlank()
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (b.isUnlocked) {
                            BrandAmber.copy(alpha = if (isGrand) 0.26f else 0.18f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        modifier = Modifier
                            .widthIn(min = 136.dp, max = 188.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                if (b.isUnlocked) onReplayBlessing(b) else onInspectBlessing(b)
                            }
                            .testTag("milestone_blessing_${b.key}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (b.isUnlocked) Icons.Default.AutoAwesome else Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = if (b.isUnlocked) BrandAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = b.stageLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (b.isUnlocked) BrandAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = b.title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (b.isUnlocked) "点按重温祝福" else "${b.currentUnlockedCount}/${b.requiredUnlockedCount}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = if (b.isUnlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                IconButton(
                                    onClick = { onInspectBlessing(b) }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CardGiftcard,
                                        contentDescription = "设置阶段奖励",
                                        tint = if (hasReward) BrandAmber else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                        modifier = Modifier.size(14.dp)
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
private fun BadgeShowcaseCard(
    badge: BadgeItem,
    reward: String?,
    claimed: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val catColor = when (badge.category) {
        AchievementCategory.LONG_TERM -> BrandAmber
        AchievementCategory.DAILY -> BrandTeal
        AchievementCategory.WEEKLY -> BrandIndigo
        AchievementCategory.MONTHLY -> Color(0xFF8B5CF6)
        AchievementCategory.YEARLY -> Color(0xFFEC4899)
        AchievementCategory.STREAK -> Color(0xFFF97316)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                if (badge.isUnlocked) Brush.horizontalGradient(
                    listOf(
                        BrandAmber.copy(alpha = 0.16f),
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    )
                ) else Brush.horizontalGradient(
                    listOf(
                        MaterialTheme.colorScheme.surfaceContainerLow,
                        MaterialTheme.colorScheme.surfaceContainerLow
                    )
                )
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("achievement_card_${badge.key}"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TintedIconBadge(
                icon = if (badge.isUnlocked) Icons.Default.WorkspacePremium else Icons.Default.Lock,
                tint = if (badge.isUnlocked) BrandAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                size = 36.dp,
                iconSize = 19.dp,
                cornerRadius = 11.dp
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = badge.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = catColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = badge.category.shortLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.SemiBold,
                            color = catColor,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
                Text(
                    text = badge.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(6.dp))
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Surface(
                    shape = CircleShape,
                    color = if (badge.isUnlocked) BrandAmber.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = if (badge.isUnlocked) "已解锁" else "${badge.currentProgress}/${badge.targetProgress}",
                        style = MonoNumeralStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                        color = if (badge.isUnlocked) BrandAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }

        if (!badge.isUnlocked && badge.targetProgress > 1) {
            LinearProgressIndicator(
                progress = { badge.progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape),
                color = catColor,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (!reward.isNullOrBlank()) {
                RewardInlineBadge(reward = reward, claimed = claimed)
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CardGiftcard,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "设置完成奖励",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    )
                }
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun RewardInlineBadge(reward: String, claimed: Boolean) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (claimed) BrandTeal.copy(alpha = 0.14f) else BrandAmber.copy(alpha = 0.14f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (claimed) Icons.Default.CheckCircle else Icons.Default.CardGiftcard,
                contentDescription = null,
                tint = if (claimed) BrandTeal else BrandAmber,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = if (claimed) "已兑现：$reward" else "奖励：$reward",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (claimed) BrandTeal else BrandAmber,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * BottomSheet for viewing achievement details, setting a custom personal reward,
 * and marking the reward as claimed once unlocked.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AchievementDetailAndRewardSheet(
    target: EditableAchievementTarget,
    initialReward: String,
    isClaimed: Boolean,
    onSaveReward: (String) -> Unit,
    onToggleClaimed: (Boolean) -> Unit,
    onReplayCelebration: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    var rewardInput by remember(target.key, initialReward) { mutableStateOf(initialReward) }
    val presets = remember {
        listOf("喝一杯奶茶", "看一场电影", "吃一顿大餐", "休息半天", "买件心仪小物", "睡到自然醒")
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TintedIconBadge(
                    icon = if (target.isUnlocked) Icons.Default.EmojiEvents else Icons.Default.Lock,
                    tint = if (target.isUnlocked) BrandAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                    size = 46.dp,
                    iconSize = 24.dp,
                    cornerRadius = 14.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = target.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = target.categoryLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = target.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Progress block
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (target.isUnlocked) "已解锁" else "当前进度",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (target.isUnlocked) BrandAmber else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = target.progressLabel,
                            style = MonoNumeralStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { target.progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = if (target.isUnlocked) BrandAmber else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                    if (target.isUnlocked && target.blessingMessage.isNotBlank()) {
                        Text(
                            text = target.blessingMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Custom reward configuration
            Text(
                text = "自定义达成奖励",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = rewardInput,
                onValueChange = { if (it.length <= 60) rewardInput = it },
                placeholder = { Text("例如：喝一杯喜欢的奶茶、买本心仪的书…") },
                singleLine = true,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.CardGiftcard,
                        contentDescription = null,
                        tint = BrandAmber
                    )
                },
                trailingIcon = {
                    if (rewardInput.isNotEmpty()) {
                        IconButton(onClick = { rewardInput = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "清空奖励")
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("achievement_reward_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                presets.forEach { preset ->
                    TonalPillChip(
                        label = preset,
                        selected = rewardInput == preset,
                        onClick = { rewardInput = preset }
                    )
                }
            }

            if (target.isUnlocked && initialReward.isNotBlank()) {
                FilledTonalButton(
                    onClick = { onToggleClaimed(!isClaimed) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = if (isClaimed) BrandTeal.copy(alpha = 0.18f) else BrandAmber.copy(alpha = 0.18f),
                        contentColor = if (isClaimed) BrandTeal else BrandAmber
                    )
                ) {
                    Icon(
                        imageVector = if (isClaimed) Icons.Default.CheckCircle else Icons.Default.CardGiftcard,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isClaimed) "已兑现这份奖励（点击取消标记）" else "标记「$initialReward」为已兑现")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (target.isUnlocked && onReplayCelebration != null) {
                    FilledTonalButton(
                        onClick = {
                            onDismiss()
                            onReplayCelebration()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("重温庆祝")
                    }
                } else {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("取消")
                    }
                }
                Button(
                    onClick = {
                        onSaveReward(rewardInput.trim())
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("achievement_reward_save_btn"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("保存奖励")
                }
            }
        }
    }
}
