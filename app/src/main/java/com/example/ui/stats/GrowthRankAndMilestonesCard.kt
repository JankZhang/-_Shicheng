package com.example.ui.stats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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
import com.example.core.GrowthRankProfile
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandIndigo
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.LocalShichengAtmosphere
import com.example.ui.theme.MonoNumeralStyle
import java.util.Locale

/**
 * Permanent Growth Rank (XP never decreases even when spending Light Beans)
 * + Authentic Date-Stamped Personal Milestones Timeline.
 */
@Composable
fun GrowthRankAndMilestonesCard(
    profile: GrowthRankProfile,
    modifier: Modifier = Modifier
) {
    val atm = LocalShichengAtmosphere.current
    val tier = profile.currentTier
    val next = profile.nextTier

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("growth_rank_milestones_card"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Rank Identity Hero Surface
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = atm.tonalPillBg.copy(alpha = if (atm.isDark) 0.55f else 0.72f),
            border = BorderStroke(1.dp, BrandAmber.copy(alpha = 0.30f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = BrandAmber.copy(alpha = 0.18f),
                        modifier = Modifier.size(50.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(tier.emoji, fontSize = 24.sp)
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = BrandAmber.copy(alpha = 0.20f)
                            ) {
                                Text(
                                    text = "Lv.${tier.level}",
                                    style = MonoNumeralStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                    color = if (atm.isDark) BrandAmber else Color(0xFFB45309),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = tier.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = if (next != null) {
                                "永久成长值 ${profile.totalXp} XP · 距 Lv.${next.level} ${next.title} 还差 ${profile.xpRemainingForNext} XP"
                            } else {
                                "已登顶最高阶位 · 永久成长值 ${profile.totalXp} XP"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Gradient XP Progress Bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(profile.progressToNext.coerceIn(0.04f, 1f))
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(listOf(BrandAmber, BrandTeal, BrandIndigo))
                            )
                    )
                }

                // 4 Lifetime Asset Counters
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LifetimeStatChip(
                        label = "自律天数",
                        value = "${profile.totalDisciplineDays}天",
                        modifier = Modifier.weight(1f)
                    )
                    LifetimeStatChip(
                        label = "累计专注",
                        value = String.format(Locale.US, "%.1fh", profile.totalFocusHours),
                        modifier = Modifier.weight(1f)
                    )
                    LifetimeStatChip(
                        label = "完成任务",
                        value = "${profile.totalCompletedTasks}",
                        modifier = Modifier.weight(1f)
                    )
                    LifetimeStatChip(
                        label = "习惯打卡",
                        value = "${profile.totalHabitCheckIns}",
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = "注：在犒劳小店花掉拾光豆不会降低成长经验与阶位，你的长期自律资产永久累积。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Authentic Date-Stamped Personal Milestones Wall
        val unlockedCount = profile.milestones.count { it.isUnlocked }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "🏛️ 我的自律里程碑",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "已铭刻 $unlockedCount/${profile.milestones.size}",
                style = MaterialTheme.typography.labelSmall,
                color = BrandTeal,
                fontWeight = FontWeight.SemiBold
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            profile.milestones.forEach { ms ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (ms.isUnlocked) {
                        BrandTeal.copy(alpha = if (atm.isDark) 0.14f else 0.08f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.65f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (ms.isUnlocked) BrandTeal.copy(alpha = 0.25f)
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = ms.emoji,
                            fontSize = 20.sp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ms.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (ms.isUnlocked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = ms.detail,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (ms.isUnlocked && ms.achievedDateIso != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "已达成",
                                    tint = BrandTeal,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = ms.achievedDateIso,
                                    style = MonoNumeralStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                                    color = BrandTeal
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "待解锁",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LifetimeStatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MonoNumeralStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
