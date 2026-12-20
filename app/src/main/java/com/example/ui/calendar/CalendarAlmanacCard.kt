package com.example.ui.calendar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.DateYmd
import com.example.core.DayCalendarDecoration
import com.example.core.LunarAlmanacEngine
import com.example.ui.components.EditorialSurfaceCard
import com.example.ui.components.ShichengMotion

/**
 * Editorial Traditional Chinese Almanac card displaying the selected date's
 * Lunar year/date, Sexagenary pillars, 12 Day Officer, Clash/Sha, and 宜/忌 guidance.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LunarAlmanacCard(
    date: DateYmd,
    deco: DayCalendarDecoration,
    showHolidays: Boolean,
    defaultExpanded: Boolean = true,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable { mutableStateOf(defaultExpanded) }
    val almanac = remember(date, deco) { LunarAlmanacEngine.of(date, deco) }
    val suitableAccent = MaterialTheme.colorScheme.secondary
    val avoidAccent = MaterialTheme.colorScheme.error
    val auspiciousAccent = MaterialTheme.colorScheme.tertiary

    EditorialSurfaceCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("calendar_almanac_card"),
        containerColor = MaterialTheme.colorScheme.surface,
        cornerRadius = 18.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header row (toggle expand/collapse)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .semantics {
                        contentDescription = if (expanded) "收起农历宜忌建议" else "展开农历宜忌建议"
                    }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "黄历",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    val lunarHeadline = buildString {
                        append(almanac.yearLabel)
                        deco.lunar?.let {
                            append(" · ")
                            append(it.monthNameCn())
                            append(it.dayNameCn())
                        }
                    }
                    Text(
                        text = lunarHeadline,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (almanac.isAuspicious) {
                            auspiciousAccent.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                    ) {
                        Text(
                            text = almanac.dayOfficerLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (almanac.isAuspicious) auspiciousAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(200, easing = ShichengMotion.EmphasizedDecelerate)) + fadeIn(tween(150)),
                exit = shrinkVertically(tween(160, easing = ShichengMotion.EmphasizedAccelerate)) + fadeOut(tween(120))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 13.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    // Pillars + Mansion + Clash + Statutory Holiday Status
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${almanac.monthGanZhi}月 · ${almanac.dayGanZhi}日 · ${almanac.mansion}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (showHolidays && deco.isStatutoryHoliday) {
                                Text(
                                    text = "法定休假",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = suitableAccent
                                )
                            } else if (showHolidays && deco.isMakeupWorkday) {
                                Text(
                                    text = "调休上班",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = avoidAccent
                                )
                            }
                            Text(
                                text = almanac.clashLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // 宜 (Suitable)
                    AlmanacActionRow(
                        seal = "宜",
                        items = almanac.suitable,
                        sealBg = suitableAccent,
                        sealFg = MaterialTheme.colorScheme.onSecondary,
                        chipBg = suitableAccent.copy(alpha = 0.10f),
                        chipText = suitableAccent,
                        modifier = Modifier.testTag("calendar_almanac_suitable")
                    )

                    // 忌 (Avoid)
                    AlmanacActionRow(
                        seal = "忌",
                        items = almanac.avoid,
                        sealBg = avoidAccent,
                        sealFg = MaterialTheme.colorScheme.onError,
                        chipBg = avoidAccent.copy(alpha = 0.09f),
                        chipText = avoidAccent,
                        modifier = Modifier.testTag("calendar_almanac_avoid")
                    )

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    )

                    // Daily Advice
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .size(14.dp)
                        )
                        Text(
                            text = almanac.dailyAdvice,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlmanacActionRow(
    seal: String,
    items: List<String>,
    sealBg: Color,
    sealFg: Color,
    chipBg: Color,
    chipText: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .padding(top = 1.dp)
                .size(22.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(sealBg),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = seal,
                fontSize = 11.5.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.Bold,
                color = sealFg
            )
        }

        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            items.forEach { label ->
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = chipBg
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
                    )
                }
            }
        }
    }
}
