package com.example.ui.stats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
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
import com.example.core.GoldenHoursProfile
import com.example.core.WeeklyReviewLetter
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandIndigo
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.LocalShichengAtmosphere
import com.example.ui.theme.MonoNumeralStyle

/**
 * Editorial Weekly Review Letter card with KPI comparison pills, coaching tip,
 * and 1-tap share PNG button.
 */
@Composable
fun WeeklyReviewLetterCard(
    letter: WeeklyReviewLetter,
    onShareClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val atm = LocalShichengAtmosphere.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("weekly_review_letter_card"),
        shape = RoundedCornerShape(18.dp),
        color = atm.tonalPillBg.copy(alpha = if (atm.isDark) 0.55f else 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header row: period tag + Share button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = BrandIndigo.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "✉️ 每周复盘信",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = BrandIndigo,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = letter.weekRangeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                FilledTonalButton(
                    onClick = onShareClick,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .heightIn(min = 34.dp)
                        .testTag("weekly_review_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "分享每周复盘信",
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("分享复盘信", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                }
            }

            // Headline
            Text(
                text = letter.headline,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            // 4 KPI tiles (2x2 compact grid for narrow screens)
            val taskDiff = letter.thisWeekTasksDone - letter.lastWeekTasksDone
            val taskSub = when {
                letter.lastWeekTasksDone == 0 && letter.thisWeekTasksDone > 0 -> "新突破"
                taskDiff > 0 -> "较上周 +$taskDiff"
                taskDiff < 0 -> "较上周 $taskDiff"
                else -> "持平上周"
            }
            val focusSub = when {
                letter.focusDeltaPercent != null && letter.focusDeltaPercent > 0 -> "较上周 +${letter.focusDeltaPercent}%"
                letter.focusDeltaPercent != null && letter.focusDeltaPercent < 0 -> "较上周 ${letter.focusDeltaPercent}%"
                letter.thisWeekFocusMinutes > 0 && letter.lastWeekFocusMinutes == 0 -> "新势能"
                else -> "累计有效"
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WeeklyKpiTile(
                    label = "自律点亮",
                    value = "${letter.activeDisciplineDays}/7天",
                    sub = if (letter.activeDisciplineDays >= 5) "节奏超稳" else "持续积蓄",
                    accent = BrandAmber,
                    modifier = Modifier.weight(1f)
                )
                WeeklyKpiTile(
                    label = "完成任务",
                    value = "${letter.thisWeekTasksDone}项",
                    sub = taskSub,
                    accent = BrandIndigo,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WeeklyKpiTile(
                    label = "有效专注",
                    value = "${letter.thisWeekFocusMinutes}分",
                    sub = focusSub,
                    accent = BrandTeal,
                    modifier = Modifier.weight(1f)
                )
                WeeklyKpiTile(
                    label = "习惯打卡",
                    value = "${letter.thisWeekHabitsChecked}次",
                    sub = letter.topTag?.let { "主线 #$it" } ?: "日常积累",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            }

            // Editorial body paragraph
            Text(
                text = letter.bodyParagraph,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                lineHeight = 19.sp
            )

            // Coaching tip callout
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = BrandTeal.copy(alpha = if (atm.isDark) 0.16f else 0.10f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.TipsAndUpdates,
                        contentDescription = null,
                        tint = BrandTeal,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(16.dp)
                    )
                    Text(
                        text = letter.nextWeekTip,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 18.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun WeeklyKpiTile(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MonoNumeralStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * 6-window Personal Golden Hours Focus Profile card.
 * Highlights the user's highest-yield time window (清晨/上午/午后/下午/傍晚/深夜)
 * with effective minutes and completion rate bars.
 */
@Composable
fun GoldenHoursProfileCard(
    profile: GoldenHoursProfile,
    modifier: Modifier = Modifier
) {
    val atm = LocalShichengAtmosphere.current
    val maxMinutes = (profile.buckets.maxOfOrNull { it.completedMinutes } ?: 0).coerceAtLeast(1)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("golden_hours_profile_card"),
        shape = RoundedCornerShape(18.dp),
        color = atm.tonalPillBg.copy(alpha = if (atm.isDark) 0.45f else 0.62f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                        imageVector = Icons.Default.WbSunny,
                        contentDescription = null,
                        tint = BrandAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "个人黄金时段画像",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                profile.bestBucket?.let { best ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = BrandAmber.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = "⭐ ${best.label}最强",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (atm.isDark) BrandAmber else Color(0xFFB45309),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                profile.buckets.forEach { bucket ->
                    val isBest = profile.bestBucket?.index == bucket.index
                    val fraction = if (bucket.completedMinutes > 0) {
                        (bucket.completedMinutes.toFloat() / maxMinutes.toFloat()).coerceIn(0.08f, 1f)
                    } else 0f

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.width(56.dp)) {
                            Text(
                                text = bucket.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isBest) FontWeight.Bold else FontWeight.Medium,
                                color = if (isBest) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = bucket.rangeLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                maxLines = 1
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(12.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                        ) {
                            if (fraction > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(fraction)
                                        .clip(CircleShape)
                                        .background(
                                            if (isBest) {
                                                Brush.horizontalGradient(listOf(BrandAmber, Color(0xFFF97316)))
                                            } else {
                                                Brush.horizontalGradient(
                                                    listOf(
                                                        BrandTeal.copy(alpha = 0.75f),
                                                        BrandIndigo.copy(alpha = 0.75f)
                                                    )
                                                )
                                            }
                                        )
                                )
                            }
                        }

                        Text(
                            text = if (bucket.completedMinutes > 0) {
                                "${bucket.completedMinutes}分 · ${bucket.completionRatePercent}%"
                            } else {
                                "—"
                            },
                            style = MonoNumeralStyle.copy(
                                fontSize = 11.sp,
                                fontWeight = if (isBest) FontWeight.Bold else FontWeight.Normal
                            ),
                            color = if (isBest) {
                                if (atm.isDark) BrandAmber else Color(0xFFB45309)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.widthIn(min = 66.dp)
                        )
                    }
                }
            }

            Text(
                text = profile.summaryText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 18.sp
            )
        }
    }
}
