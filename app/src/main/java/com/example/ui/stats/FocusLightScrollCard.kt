package com.example.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.AbortReasonSummary
import com.example.core.DateTimeUtil
import com.example.core.DateYmd
import com.example.core.LightScrollNode
import com.example.core.LightScrollPaletteSlot
import com.example.core.MotivationEngine
import com.example.data.local.FocusSessionEntity
import com.example.ui.components.EditorialSurfaceCard
import com.example.ui.components.TintedIconBadge
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandIndigo
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.MonoNumeralStyle
import kotlin.math.PI
import kotlin.math.sin

/**
 * 「拾光画卷」Visual Focus Growth Scroll:
 * Renders each completed focus session as a luminous Eastern-aesthetic ink & light orb
 * arranged along a flowing silk ribbon across the week or month, colored by time-of-day
 * (Dawn Gold / Day Teal / Dusk Coral / Night Indigo), while interrupted attempts appear
 * as faint misty traces — celebrating accumulation with zero punitive guilt.
 */
@Composable
fun FocusLightScrollCard(
    sessions: List<FocusSessionEntity>,
    today: DateYmd = DateTimeUtil.today(),
    defaultMonthScope: Boolean = false,
    customWeekRange: Pair<DateYmd, DateYmd>? = null,
    customWeekLabel: String? = null,
    modifier: Modifier = Modifier
) {
    var isMonthScope by rememberSaveable(defaultMonthScope) { mutableStateOf(defaultMonthScope) }
    val nodes = remember(sessions, isMonthScope, today, customWeekRange) {
        if (!isMonthScope && customWeekRange != null) {
            MotivationEngine.buildLightScrollNodes(
                sessions = sessions,
                isMonthScope = false,
                today = today,
                rangeStartOverride = customWeekRange.first,
                rangeEndOverride = customWeekRange.second
            )
        } else {
            MotivationEngine.buildLightScrollNodes(sessions, isMonthScope, today)
        }
    }
    val completedNodes = remember(nodes) { nodes.filter { it.completed } }
    val interruptedCount = remember(nodes) { nodes.count { !it.completed } }
    val totalMinutes = remember(completedNodes) { completedNodes.sumOf { it.durationMinutes } }
    val rangeSpanDays = remember(isMonthScope, today, customWeekRange) {
        when {
            isMonthScope -> DateTimeUtil.daysInMonth(today.year, today.month).coerceAtLeast(28)
            customWeekRange != null -> (DateTimeUtil.daysBetween(customWeekRange.first, customWeekRange.second) + 1).coerceAtLeast(1)
            else -> 7
        }
    }
    val realToday = remember { DateTimeUtil.today() }
    val subtitleText = remember(isMonthScope, today, realToday, customWeekRange, customWeekLabel) {
        when {
            isMonthScope -> if (today.year != realToday.year) {
                "${today.year}年${today.month}月专注微光轨迹"
            } else {
                "${today.month}月专注微光轨迹"
            }
            customWeekRange != null -> "${customWeekLabel ?: "本周"}专注微光轨迹（${customWeekRange.first.toMmDd()} – ${customWeekRange.second.toMmDd()}）"
            today != realToday -> "截至 ${today.toMmDd()} 近 7 天专注微光轨迹"
            else -> "近 7 天专注微光轨迹"
        }
    }
    val weekPillLabel = remember(customWeekRange, customWeekLabel) {
        when {
            customWeekRange == null -> "本周"
            !customWeekLabel.isNullOrBlank() && customWeekLabel.length <= 4 -> customWeekLabel
            else -> "所选周"
        }
    }
    val monthPillLabel = remember(today, realToday) {
        if (today.year == realToday.year && today.month == realToday.month) "本月" else "${today.month}月"
    }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    EditorialSurfaceCard(
        cornerRadius = 22.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("focus_light_scroll_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TintedIconBadge(
                        icon = Icons.Default.AutoAwesome,
                        tint = BrandAmber,
                        size = 32.dp,
                        iconSize = 17.dp,
                        cornerRadius = 10.dp
                    )
                    Column {
                        Text("拾光画卷", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(modifier = Modifier.padding(2.dp)) {
                        LightScrollScopePill(weekPillLabel, !isMonthScope) { isMonthScope = false }
                        LightScrollScopePill(monthPillLabel, isMonthScope) { isMonthScope = true }
                    }
                }
            }

            // Custom Canvas Ink-Wash & Luminous Orb Scroll
            val canvasBgTop = if (isDark) Color(0xFF131A29) else Color(0xFFF6F4EE)
            val canvasBgBottom = if (isDark) Color(0xFF1A2236) else Color(0xFFECE9DF)
            val mountainTint = if (isDark) Color(0xFF283552).copy(alpha = 0.45f) else Color(0xFFCBD5E1).copy(alpha = 0.45f)
            val ribbonColor = if (isDark) Color(0xFF94A3B8).copy(alpha = 0.22f) else Color(0xFF64748B).copy(alpha = 0.20f)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.verticalGradient(listOf(canvasBgTop, canvasBgBottom)))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val padX = w * 0.07f
                    val usableW = (w - padX * 2f).coerceAtLeast(1f)

                    // Distant misty hills silhouette
                    val hillPath = Path().apply {
                        moveTo(0f, h)
                        lineTo(0f, h * 0.78f)
                        cubicTo(w * 0.22f, h * 0.56f, w * 0.36f, h * 0.84f, w * 0.56f, h * 0.66f)
                        cubicTo(w * 0.74f, h * 0.52f, w * 0.86f, h * 0.76f, w, h * 0.64f)
                        lineTo(w, h)
                        close()
                    }
                    drawPath(path = hillPath, color = mountainTint)

                    // Flowing silk horizon ribbon
                    val ribbonPath = Path().apply {
                        val midY = h * 0.52f
                        moveTo(padX * 0.5f, midY)
                        val steps = 28
                        for (i in 1..steps) {
                            val t = i.toFloat() / steps.toFloat()
                            val x = padX * 0.5f + (w - padX) * t
                            val y = midY + sin(t * PI * 2.2).toFloat() * (h * 0.14f)
                            lineTo(x, y)
                        }
                    }
                    drawPath(
                        path = ribbonPath,
                        color = ribbonColor,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    )

                    // Plot nodes grouped slightly by day so overlapping sessions fan vertically with grace
                    val byDay = nodes.groupBy { it.dayIndexInRange }
                    byDay.forEach { (dayIdx, dayNodes) ->
                        val t = if (rangeSpanDays <= 1) 0.5f
                        else (dayIdx.toFloat() / (rangeSpanDays - 1).toFloat()).coerceIn(0f, 1f)
                        val baseX = padX + usableW * t
                        val ribbonY = h * 0.52f + sin(t * PI * 2.2).toFloat() * (h * 0.14f)

                        dayNodes.forEachIndexed { idx, node ->
                            val spread = if (dayNodes.size <= 1) 0f else (idx - (dayNodes.size - 1) / 2f)
                            val cx = (baseX + spread * 5.dp.toPx()).coerceIn(14.dp.toPx(), w - 14.dp.toPx())
                            val cy = (ribbonY - spread * 14.dp.toPx()).coerceIn(18.dp.toPx(), h - 18.dp.toPx())
                            val orbColor = nodeColorForSlot(node.paletteSlot)

                            if (node.completed) {
                                val radius = (5.5f + (node.durationMinutes.coerceIn(5, 60) / 10f)).dp.toPx()
                                // Soft outer aura glow
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(orbColor.copy(alpha = 0.42f), Color.Transparent),
                                        center = Offset(cx, cy),
                                        radius = radius * 2.2f
                                    ),
                                    radius = radius * 2.2f,
                                    center = Offset(cx, cy)
                                )
                                // Core light orb
                                drawCircle(
                                    color = orbColor,
                                    radius = radius,
                                    center = Offset(cx, cy)
                                )
                                // Inner specular highlight
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.65f),
                                    radius = radius * 0.34f,
                                    center = Offset(cx - radius * 0.25f, cy - radius * 0.25f)
                                )
                            } else {
                                // Interrupted attempt rendered gently as a faint misty ring
                                val r = 4.5.dp.toPx()
                                drawCircle(
                                    color = orbColor.copy(alpha = 0.35f),
                                    radius = r,
                                    center = Offset(cx, cy),
                                    style = Stroke(width = 1.5.dp.toPx())
                                )
                            }
                        }
                    }
                }

                if (nodes.isEmpty()) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "画卷静待落笔",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "完成任意一次专注，这里将为你点亮第一枚拾光微尘",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                        )
                    }
                }
            }

            // Legend + Poetic accumulation summary
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    LightLegendDot(Color(0xFFF59E0B), "晨曦")
                    LightLegendDot(Color(0xFF0D9488), "白昼")
                    LightLegendDot(Color(0xFFF97316), "薄暮")
                    LightLegendDot(Color(0xFF6366F1), "夜色")
                }
                Text(
                    text = if (interruptedCount > 0) {
                        "点亮 ${completedNodes.size} 枚 · ${totalMinutes}分 · 雾痕 $interruptedCount"
                    } else {
                        "点亮 ${completedNodes.size} 枚微光 · 共 ${totalMinutes} 分钟"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun LightScrollScopePill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun LightLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun nodeColorForSlot(slot: LightScrollPaletteSlot): Color = when (slot) {
    LightScrollPaletteSlot.DAWN_GOLD -> Color(0xFFF59E0B)
    LightScrollPaletteSlot.DAY_TEAL -> Color(0xFF0D9488)
    LightScrollPaletteSlot.DUSK_CORAL -> Color(0xFFF97316)
    LightScrollPaletteSlot.NIGHT_INDIGO -> Color(0xFF6366F1)
}

/**
 * Interruption Reason Analytics Card ("分心复盘洞察") displayed inside StatsScreen.
 */
@Composable
fun FocusAbortInsightCard(
    summary: AbortReasonSummary,
    onResetStats: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (summary.totalAborts <= 0) return

    EditorialSurfaceCard(
        cornerRadius = 20.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("focus_abort_insight_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TintedIconBadge(
                        icon = Icons.Default.Psychology,
                        tint = BrandIndigo,
                        size = 32.dp,
                        iconSize = 17.dp,
                        cornerRadius = 10.dp
                    )
                    Column {
                        Text("专注中断复盘", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "共记录 ${summary.totalAborts} 次主动中断原因",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                TextButton(
                    onClick = onResetStats,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Text("清零", style = MaterialTheme.typography.labelSmall)
                }
            }

            summary.items.forEach { item ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(item.reason, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        Text(
                            text = "${item.count} 次 (${(item.fraction * 100).toInt()}%)",
                            style = MonoNumeralStyle.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LinearProgressIndicator(
                        progress = { item.fraction.coerceIn(0.05f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = BrandIndigo,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                }
            }

            if (summary.advice.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = BrandTeal.copy(alpha = 0.10f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Default.Insights,
                            contentDescription = null,
                            tint = BrandTeal,
                            modifier = Modifier.size(16.dp).padding(top = 1.dp)
                        )
                        Text(
                            text = summary.advice,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}
