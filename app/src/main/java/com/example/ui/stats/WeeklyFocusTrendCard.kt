package com.example.ui.stats

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.DateTimeUtil
import com.example.core.DateYmd
import com.example.core.StatsAndAchievementEngine
import com.example.core.WeeklyFocusDayPoint
import com.example.core.WeeklyFocusTrend
import com.example.data.local.FocusSessionEntity
import com.example.ui.components.EditorialSurfaceCard
import com.example.ui.components.TintedIconBadge
import com.example.ui.theme.BrandIndigo
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.MonoNumeralStyle
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

private enum class TrendChartMode {
    AREA,
    BAR
}

/**
 * Interactive Weekly Focus Time Trend Chart (native Jetpack Compose Canvas):
 * Inspired by Recharts <AreaChart type="monotone"> & <BarChart> with:
 * - Fritsch-Carlson monotone cubic Bezier curve (zero undershoot below baseline)
 * - Soft vertical area gradient fill, dashed Cartesian gridlines, Y-axis minute ticks, & daily goal reference line
 * - Tap or horizontal drag crosshair scrubbing with live per-day tooltip readout
 * - Week switcher (This Week / Previous Weeks) respecting user's weekStartDay preference
 */
@Composable
fun WeeklyFocusTrendCard(
    focusSessions: List<FocusSessionEntity>,
    weekStartDay: Int,
    dailyGoalMinutes: Int,
    syncAnchorDate: DateYmd? = null,
    embeddedInAccordion: Boolean = false,
    excludedTaskIds: Set<Long> = emptySet(),
    excludedKeywords: Set<String> = emptySet(),
    tasksById: Map<Long, com.example.data.local.TaskEntity> = emptyMap(),
    subtasksById: Map<Long, com.example.data.local.SubtaskEntity> = emptyMap(),
    completedRecordsById: Map<Long, com.example.data.local.CompletedTaskRecordEntity> = emptyMap(),
    modifier: Modifier = Modifier
) {
    var weekOffset by rememberSaveable { mutableIntStateOf(0) }
    var chartMode by rememberSaveable { mutableStateOf(TrendChartMode.AREA) }

    LaunchedEffect(syncAnchorDate, weekStartDay) {
        if (syncAnchorDate != null) {
            val todayWeekStart = DateTimeUtil.startOfWeek(DateTimeUtil.today(), weekStartDay)
            val anchorWeekStart = DateTimeUtil.startOfWeek(syncAnchorDate, weekStartDay)
            val diffWeeks = (DateTimeUtil.daysBetween(todayWeekStart, anchorWeekStart) / 7).coerceAtMost(0)
            weekOffset = diffWeeks
        }
    }

    val trend = remember(
        focusSessions, weekStartDay, weekOffset, excludedTaskIds, excludedKeywords, tasksById, subtasksById, completedRecordsById
    ) {
        StatsAndAchievementEngine.computeWeeklyFocusTrend(
            focusSessions = focusSessions,
            weekStartDay = weekStartDay,
            weekOffset = weekOffset,
            excludedTaskIds = excludedTaskIds,
            excludedKeywords = excludedKeywords,
            tasksById = tasksById,
            subtasksById = subtasksById,
            completedRecordsById = completedRecordsById
        )
    }

    val defaultSelectedIndex = remember(trend) {
        val todayIdx = trend.days.indexOfFirst { it.isToday }
        when {
            todayIdx >= 0 -> todayIdx
            trend.peakDay != null -> trend.days.indexOfFirst { it.date == trend.peakDay.date }.coerceAtLeast(0)
            else -> 0
        }
    }
    var selectedIndex by remember(weekOffset, weekStartDay) { mutableIntStateOf(defaultSelectedIndex) }
    val safeIndex = selectedIndex.coerceIn(0, (trend.days.size - 1).coerceAtLeast(0))
    val selectedDay = trend.days.getOrNull(safeIndex)

    // Smooth draw-in animation on mount and when switching weeks / chart mode
    var animTarget by remember(weekOffset, chartMode) { mutableFloatStateOf(0f) }
    LaunchedEffect(weekOffset, chartMode) { animTarget = 1f }
    val revealProgress by animateFloatAsState(
        targetValue = animTarget,
        animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing),
        label = "weekly_focus_chart_reveal"
    )

    val yAxisMax = remember(trend, dailyGoalMinutes) {
        computeNiceAxisMax(
            peakMinutes = trend.days.maxOfOrNull { it.minutes } ?: 0,
            dailyGoalMinutes = dailyGoalMinutes
        )
    }
    val showGoalLine = dailyGoalMinutes in 5..yAxisMax

    val lineStartColor = BrandTeal
    val lineEndColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    val goalLineColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.65f)
    val crosshairColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val nodeHoleColor = MaterialTheme.colorScheme.surface

    val weekLabel = when (weekOffset) {
        0 -> "本周"
        -1 -> "上周"
        else -> "${trend.weekStart.toMmDd()}~${trend.weekEnd.toMmDd()}"
    }

    val cardBody: @Composable () -> Unit = {
        Column(
            modifier = if (embeddedInAccordion) Modifier.fillMaxWidth() else Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row: title (when standalone) + week range + week stepper
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (embeddedInAccordion) {
                    Text(
                        text = "${trend.weekStart.toMmDd()} 至 ${trend.weekEnd.toMmDd()} · 活跃 ${trend.activeDays}/7 天",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        TintedIconBadge(
                            icon = Icons.Default.ShowChart,
                            tint = BrandTeal,
                            size = 32.dp,
                            iconSize = 18.dp,
                            cornerRadius = 10.dp
                        )
                        Column {
                            Text(
                                text = "周度专注趋势",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${trend.weekStart.toMmDd()} 至 ${trend.weekEnd.toMmDd()} · 活跃 ${trend.activeDays}/7 天",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = { weekOffset-- },
                        modifier = Modifier
                            .testTag("weekly_trend_prev_week")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "上一周",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (weekOffset == 0) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(enabled = weekOffset != 0) { weekOffset = 0 }
                            .testTag("weekly_trend_week_label")
                    ) {
                        Text(
                            text = weekLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (weekOffset == 0) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    IconButton(
                        enabled = weekOffset < 0,
                        onClick = { weekOffset++ },
                        modifier = Modifier
                            .testTag("weekly_trend_next_week")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "下一周",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Summary KPI pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WeeklyKpiPill(
                    label = "本周累计",
                    value = formatFocusDurationShort(trend.totalMinutes),
                    accent = BrandTeal,
                    modifier = Modifier.weight(1f)
                )
                WeeklyKpiPill(
                    label = "日均专注",
                    value = "${trend.averageMinutes} 分钟",
                    accent = BrandIndigo,
                    modifier = Modifier.weight(1f)
                )
                WeeklyKpiPill(
                    label = "单日峰值",
                    value = trend.peakDay?.let { "${it.dayOfWeekLabel} ${it.minutes}分" } ?: "—",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            }

            // Interactive Tooltip Bar + Area/Bar mode switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (selectedDay != null) {
                    SelectedDayTooltipChip(
                        day = selectedDay,
                        dailyGoalMinutes = dailyGoalMinutes,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.width(8.dp))
                ChartModeToggle(
                    mode = chartMode,
                    onSelect = { chartMode = it }
                )
            }

            // Main Interactive Recharts-style Chart Area (Y-Axis + Canvas + X-Axis)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    // Left Y-axis ticks (max, mid, 0)
                    Column(
                        modifier = Modifier
                            .width(34.dp)
                            .fillMaxHeight()
                            .padding(top = 8.dp, bottom = 6.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = "${yAxisMax}m",
                            style = MonoNumeralStyle.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${yAxisMax / 2}m",
                            style = MonoNumeralStyle.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "0",
                            style = MonoNumeralStyle.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(Modifier.width(6.dp))

                    // Interactive Chart Canvas
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .pointerInput(trend.days) {
                                detectTapGestures { offset ->
                                    selectedIndex = resolveDayIndexFromX(offset.x, size.width.toFloat(), trend.days.size)
                                }
                            }
                            .pointerInput(trend.days) {
                                detectHorizontalDragGestures { change, _ ->
                                    change.consume()
                                    selectedIndex = resolveDayIndexFromX(change.position.x, size.width.toFloat(), trend.days.size)
                                }
                            }
                            .testTag("weekly_trend_chart_canvas")
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val padTop = 14.dp.toPx()
                            val padBottom = 10.dp.toPx()
                            val padH = 12.dp.toPx()
                            val plotW = (size.width - padH * 2f).coerceAtLeast(1f)
                            val plotH = (size.height - padTop - padBottom).coerceAtLeast(1f)
                            val baselineY = padTop + plotH
                            val n = trend.days.size
                            if (n == 0) return@Canvas

                            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                            // Horizontal dashed Cartesian gridlines (top, mid, bottom)
                            listOf(0f, 0.5f, 1f).forEach { frac ->
                                val y = padTop + plotH * frac
                                drawLine(
                                    color = gridColor,
                                    start = Offset(padH, y),
                                    end = Offset(size.width - padH, y),
                                    strokeWidth = if (frac == 1f) 1.2.dp.toPx() else 0.9.dp.toPx(),
                                    pathEffect = if (frac == 1f) null else dashEffect
                                )
                            }

                            // Daily goal ReferenceLine (Recharts style)
                            if (showGoalLine) {
                                val goalRatio = (dailyGoalMinutes.toFloat() / yAxisMax.toFloat()).coerceIn(0f, 1f)
                                val goalY = baselineY - plotH * goalRatio
                                drawLine(
                                    color = goalLineColor,
                                    start = Offset(padH, goalY),
                                    end = Offset(size.width - padH, goalY),
                                    strokeWidth = 1.2.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                                )
                            }

                            val stepX = if (n > 1) plotW / (n - 1) else 0f
                            val points = trend.days.mapIndexed { idx, day ->
                                val x = padH + idx * stepX
                                val ratio = (day.minutes.toFloat() / yAxisMax.toFloat()).coerceIn(0f, 1f) * revealProgress
                                val y = baselineY - plotH * ratio
                                Offset(x, y)
                            }

                            // Vertical dashed crosshair for active selected day
                            val activePt = points[safeIndex]
                            drawLine(
                                color = crosshairColor,
                                start = Offset(activePt.x, padTop),
                                end = Offset(activePt.x, baselineY),
                                strokeWidth = 1.2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                            )

                            if (chartMode == TrendChartMode.AREA) {
                                val curvePath = buildMonotoneCubicPath(points)
                                val fillPath = Path().apply {
                                    addPath(curvePath)
                                    lineTo(points.last().x, baselineY)
                                    lineTo(points.first().x, baselineY)
                                    close()
                                }

                                drawPath(
                                    path = fillPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            lineStartColor.copy(alpha = 0.28f),
                                            lineEndColor.copy(alpha = 0.10f),
                                            Color.Transparent
                                        ),
                                        startY = padTop,
                                        endY = baselineY
                                    )
                                )

                                drawPath(
                                    path = curvePath,
                                    brush = Brush.horizontalGradient(listOf(lineStartColor, lineEndColor)),
                                    style = Stroke(
                                        width = 2.8.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )

                                // Data nodes
                                points.forEachIndexed { idx, pt ->
                                    val day = trend.days[idx]
                                    val isSelected = idx == safeIndex
                                    val nodeColor = if (day.isToday) lineStartColor else lineEndColor
                                    if (isSelected) {
                                        drawCircle(
                                            color = nodeColor.copy(alpha = 0.20f),
                                            radius = 10.dp.toPx(),
                                            center = pt
                                        )
                                        drawCircle(
                                            color = nodeColor,
                                            radius = 5.5.dp.toPx(),
                                            center = pt
                                        )
                                        drawCircle(
                                            color = nodeHoleColor,
                                            radius = 2.4.dp.toPx(),
                                            center = pt
                                        )
                                    } else if (day.minutes > 0 || day.isToday) {
                                        drawCircle(
                                            color = nodeColor,
                                            radius = 3.8.dp.toPx(),
                                            center = pt
                                        )
                                        drawCircle(
                                            color = nodeHoleColor,
                                            radius = 1.8.dp.toPx(),
                                            center = pt
                                        )
                                    } else {
                                        drawCircle(
                                            color = gridColor,
                                            radius = 2.5.dp.toPx(),
                                            center = pt
                                        )
                                    }
                                }
                            } else {
                                // Bar mode
                                val barWidth = (stepX * 0.46f).coerceIn(14.dp.toPx(), 26.dp.toPx())
                                val cornerR = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                points.forEachIndexed { idx, pt ->
                                    val day = trend.days[idx]
                                    val isSelected = idx == safeIndex
                                    val rawH = (baselineY - pt.y).coerceAtLeast(if (day.minutes > 0) 4.dp.toPx() else 2.dp.toPx())
                                    val left = pt.x - barWidth / 2f
                                    val top = baselineY - rawH
                                    val barBrush = if (day.minutes > 0) {
                                        Brush.verticalGradient(
                                            colors = if (isSelected) {
                                                listOf(lineStartColor, lineEndColor)
                                            } else {
                                                listOf(lineStartColor.copy(alpha = 0.72f), lineEndColor.copy(alpha = 0.52f))
                                            },
                                            startY = top,
                                            endY = baselineY
                                        )
                                    } else {
                                        Brush.verticalGradient(
                                            colors = listOf(gridColor, gridColor),
                                            startY = top,
                                            endY = baselineY
                                        )
                                    }
                                    drawRoundRect(
                                        brush = barBrush,
                                        topLeft = Offset(left, top),
                                        size = Size(barWidth, rawH),
                                        cornerRadius = cornerR
                                    )
                                }
                            }
                        }

                        // Subtle right-aligned goal label tag
                        if (showGoalLine) {
                            Text(
                                text = "日目标 ${dailyGoalMinutes}分",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(end = 10.dp, top = 0.dp)
                            )
                        }
                    }
                }

                // Bottom X-axis weekday labels aligned with data points
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 40.dp, end = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    trend.days.forEachIndexed { idx, day ->
                        val isSelected = idx == safeIndex
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                Color.Transparent
                            },
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectedIndex = idx }
                                .testTag("weekly_trend_day_$idx")
                        ) {
                            Text(
                                text = day.dayOfWeekLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isSelected || day.isToday) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 11.sp
                                ),
                                color = when {
                                    isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                                    day.isToday -> BrandTeal
                                    day.isFuture -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            if (trend.totalMinutes == 0) {
                Text(
                    text = if (weekOffset == 0) {
                        "本周暂无专注记录"
                    } else {
                        "该周暂无专注记录"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (embeddedInAccordion) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .testTag("stats_weekly_focus_trend_card")
        ) {
            cardBody()
        }
    } else {
        EditorialSurfaceCard(
            modifier = modifier
                .fillMaxWidth()
                .testTag("stats_weekly_focus_trend_card")
        ) {
            cardBody()
        }
    }
}

@Composable
private fun WeeklyKpiPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = com.example.ui.theme.LocalShichengAtmosphere.current.tonalPillBg
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MonoNumeralStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = accent),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun SelectedDayTooltipChip(
    day: WeeklyFocusDayPoint,
    dailyGoalMinutes: Int,
    modifier: Modifier = Modifier
) {
    val reachedGoal = dailyGoalMinutes > 0 && day.goalMinutes >= dailyGoalMinutes
    val hasExcluded = day.minutes > day.goalMinutes
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = com.example.ui.theme.LocalShichengAtmosphere.current.tonalPillBg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (day.minutes > 0) BrandTeal else MaterialTheme.colorScheme.outlineVariant)
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "${day.dayOfWeekLabel} · ${day.date.toMmDd()}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (day.isToday) {
                        Surface(
                            shape = CircleShape,
                            color = BrandTeal.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "今日",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = BrandTeal,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    text = buildString {
                        append("${day.minutes} 分钟")
                        if (hasExcluded) append("（目标 ${day.goalMinutes}分）")
                        if (day.pomodoros > 0) append(" · ${day.pomodoros} 番茄")
                        if (reachedGoal) append(" · 已达日目标")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (reachedGoal) BrandTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ChartModeToggle(
    mode: TrendChartMode,
    onSelect: (TrendChartMode) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = com.example.ui.theme.LocalShichengAtmosphere.current.tonalPillBg
    ) {
        Row(modifier = Modifier.padding(2.dp)) {
            listOf(
                TrendChartMode.AREA to (Icons.Default.ShowChart to "曲线图"),
                TrendChartMode.BAR to (Icons.Default.BarChart to "柱状图")
            ).forEach { (itemMode, iconAndDesc) ->
                val selected = mode == itemMode
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                    tonalElevation = if (selected) 2.dp else 0.dp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelect(itemMode) }
                        .testTag("weekly_trend_mode_${itemMode.name.lowercase()}")
                ) {
                    Box(
                        modifier = Modifier.size(30.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = iconAndDesc.first,
                            contentDescription = iconAndDesc.second,
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun resolveDayIndexFromX(x: Float, width: Float, count: Int): Int {
    if (count <= 1 || width <= 0f) return 0
    val ratio = (x / width).coerceIn(0f, 1f)
    return (ratio * (count - 1)).roundToInt().coerceIn(0, count - 1)
}

private fun computeNiceAxisMax(peakMinutes: Int, dailyGoalMinutes: Int): Int {
    val target = when {
        peakMinutes == 0 -> dailyGoalMinutes.coerceIn(30, 60)
        dailyGoalMinutes in (peakMinutes + 1)..(peakMinutes * 3 / 2) -> dailyGoalMinutes
        else -> peakMinutes
    }
    val niceSteps = listOf(30, 60, 90, 120, 150, 180, 240, 300, 360, 480, 600, 720, 960)
    return niceSteps.firstOrNull { it >= target } ?: (((target + 59) / 60) * 60)
}

private fun formatFocusDurationShort(minutes: Int): String {
    if (minutes < 60) return "${minutes} 分钟"
    val hours = minutes / 60
    val rem = minutes % 60
    return if (rem == 0) "${hours} 小时" else "${hours}h ${rem}m"
}

/**
 * Fritsch-Carlson monotone cubic interpolation (identical behavior to Recharts `type="monotone"`),
 * guaranteeing smooth curves without unnatural overshoot or dipping below the baseline.
 */
private fun buildMonotoneCubicPath(points: List<Offset>): Path {
    val path = Path()
    val n = points.size
    if (n == 0) return path
    path.moveTo(points[0].x, points[0].y)
    if (n == 1) return path
    if (n == 2) {
        path.lineTo(points[1].x, points[1].y)
        return path
    }

    val dx = FloatArray(n - 1)
    val delta = FloatArray(n - 1)
    for (i in 0 until n - 1) {
        dx[i] = (points[i + 1].x - points[i].x).coerceAtLeast(1e-4f)
        delta[i] = (points[i + 1].y - points[i].y) / dx[i]
    }

    val m = FloatArray(n)
    m[0] = delta[0]
    m[n - 1] = delta[n - 2]
    for (i in 1 until n - 1) {
        m[i] = if (delta[i - 1] * delta[i] <= 0f) 0f else (delta[i - 1] + delta[i]) * 0.5f
    }

    for (i in 0 until n - 1) {
        if (abs(delta[i]) < 1e-6f) {
            m[i] = 0f
            m[i + 1] = 0f
        } else {
            val a = m[i] / delta[i]
            val b = m[i + 1] / delta[i]
            val h = sqrt(a * a + b * b)
            if (h > 3f) {
                val scale = 3f / h
                m[i] = scale * a * delta[i]
                m[i + 1] = scale * b * delta[i]
            }
        }
    }

    for (i in 0 until n - 1) {
        val seg = dx[i] / 3f
        val cp1x = points[i].x + seg
        val cp1y = points[i].y + m[i] * seg
        val cp2x = points[i + 1].x - seg
        val cp2y = points[i + 1].y - m[i + 1] * seg
        path.cubicTo(cp1x, cp1y, cp2x, cp2y, points[i + 1].x, points[i + 1].y)
    }

    return path
}
