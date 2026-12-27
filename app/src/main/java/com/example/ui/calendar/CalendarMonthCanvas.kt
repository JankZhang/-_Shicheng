package com.example.ui.calendar

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.CalendarSubLabel
import com.example.core.CalendarSubLabelKind
import com.example.core.DateTimeUtil
import com.example.core.DateYmd
import com.example.core.DayCalendarDecoration
import com.example.core.HolidayBadge
import com.example.core.LunarCalendar
import java.util.concurrent.ConcurrentHashMap

@Immutable
internal data class MonthGridPageData(
    val year: Int,
    val month: Int,
    val dates: List<DateYmd>,
    val decorations: List<DayCalendarDecoration>,
    val subLabels: List<CalendarSubLabel>
)

@Immutable
internal data class WeekStripData(
    val weekStart: DateYmd,
    val dates: List<DateYmd>,
    val decorations: List<DayCalendarDecoration>,
    val subLabels: List<CalendarSubLabel>
)

/**
 * Thread-safe in-memory cache of precomputed 42-cell month grids so swiping across months
 * performs zero DateYmd / LunarCalendar / Holiday computations on the main thread.
 */
internal object CalendarMonthGridCache {
    private val monthCache = ConcurrentHashMap<Long, MonthGridPageData>()

    private fun cacheKey(
        year: Int,
        month: Int,
        weekStartDay: Int,
        showLunar: Boolean,
        showHolidays: Boolean
    ): Long {
        val flags = ((weekStartDay and 0x7) shl 2) or
            (if (showLunar) 2 else 0) or
            (if (showHolidays) 1 else 0)
        return ((year.toLong() * 16L + month.toLong()) shl 6) or flags.toLong()
    }

    fun getMonth(
        year: Int,
        month: Int,
        weekStartDay: Int,
        showLunar: Boolean,
        showHolidays: Boolean
    ): MonthGridPageData {
        val key = cacheKey(year, month, weekStartDay, showLunar, showHolidays)
        return monthCache.getOrPut(key) {
            // Keep memory bounded while retaining plenty of recently browsed months
            if (monthCache.size > 96) {
                monthCache.clear()
            }
            val first = DateYmd(year, month, 1)
            val start = DateTimeUtil.startOfWeek(first, weekStartDay)
            val dates = List(42) { start.plusDays(it) }
            val decorations = dates.map { LunarCalendar.decorate(it) }
            val subLabels = decorations.map { it.resolvedSubLabel(showLunar, showHolidays) }
            MonthGridPageData(year, month, dates, decorations, subLabels)
        }
    }

    fun warmAround(
        year: Int,
        month: Int,
        weekStartDay: Int,
        showLunar: Boolean,
        showHolidays: Boolean
    ) {
        val anchor = DateYmd(year, month, 1)
        for (offset in -2..2) {
            val target = anchor.plusMonths(offset)
            if (target.year in 1900..2100) {
                getMonth(target.year, target.month, weekStartDay, showLunar, showHolidays)
            }
        }
    }

    fun buildWeekStrip(
        weekStart: DateYmd,
        showLunar: Boolean,
        showHolidays: Boolean
    ): WeekStripData {
        val dates = List(7) { weekStart.plusDays(it) }
        val decorations = dates.map { LunarCalendar.decorate(it) }
        val subLabels = decorations.map { it.resolvedSubLabel(showLunar, showHolidays) }
        return WeekStripData(weekStart, dates, decorations, subLabels)
    }
}

@Immutable
internal data class CalendarGridPalette(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val secondary: Color,
    val secondaryContainer: Color,
    val tertiary: Color,
    val error: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color
)

@Composable
internal fun rememberCalendarGridPalette(): CalendarGridPalette {
    val cs = MaterialTheme.colorScheme
    return remember(
        cs.primary,
        cs.onPrimary,
        cs.primaryContainer,
        cs.secondary,
        cs.secondaryContainer,
        cs.tertiary,
        cs.error,
        cs.onSurface,
        cs.onSurfaceVariant
    ) {
        CalendarGridPalette(
            primary = cs.primary,
            onPrimary = cs.onPrimary,
            primaryContainer = cs.primaryContainer,
            secondary = cs.secondary,
            secondaryContainer = cs.secondaryContainer,
            tertiary = cs.tertiary,
            error = cs.error,
            onSurface = cs.onSurface,
            onSurfaceVariant = cs.onSurfaceVariant
        )
    }
}

internal class CalendarCanvasPaints(
    dayTextSizePx: Float,
    subTextSizePx: Float,
    badgeTextSizePx: Float,
    kaitiBase: Typeface?
) {
    private val normalTf: Typeface = kaitiBase ?: Typeface.DEFAULT
    private val boldTf: Typeface = if (kaitiBase != null) Typeface.create(kaitiBase, Typeface.BOLD) else Typeface.create(Typeface.DEFAULT, Typeface.BOLD)

    val dayBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dayTextSizePx
        textAlign = Paint.Align.CENTER
        typeface = boldTf
    }
    val dayMedium = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dayTextSizePx
        textAlign = Paint.Align.CENTER
        typeface = normalTf
    }
    val subBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = subTextSizePx
        textAlign = Paint.Align.CENTER
        typeface = boldTf
    }
    val subNormal = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = subTextSizePx
        textAlign = Paint.Align.CENTER
        typeface = normalTf
    }
    val badgeBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = badgeTextSizePx
        textAlign = Paint.Align.CENTER
        typeface = boldTf
    }
    val restBadgeWidth: Float = badgeBold.measureText("休")
    val workBadgeWidth: Float = badgeBold.measureText("班")
}

@Composable
internal fun rememberCalendarCanvasPaints(): CalendarCanvasPaints {
    val context = androidx.compose.ui.platform.LocalContext.current
    val density = LocalDensity.current
    val dayPx = with(density) { 14.5.sp.toPx() }
    val subPx = with(density) { 9.5.sp.toPx() }
    val badgePx = with(density) { 8.sp.toPx() }
    val kaitiBase = remember(context) {
        androidx.core.content.res.ResourcesCompat.getFont(context, com.example.R.font.lxgw_wenkai)
    }
    return remember(dayPx, subPx, badgePx, kaitiBase) {
        CalendarCanvasPaints(dayPx, subPx, badgePx, kaitiBase)
    }
}

/**
 * Ultra-lightweight single-Canvas calendar grid (renders 42 month cells or 7 collapsed week cells
 * in 1 LayoutNode with zero per-frame allocations, reading selectedDate & events in the draw phase).
 */
@Composable
internal fun CalendarCellsCanvasGrid(
    dates: List<DateYmd>,
    decorations: List<DayCalendarDecoration>,
    subLabels: List<CalendarSubLabel>,
    rows: Int,
    activeMonth: Int,
    today: DateYmd,
    showHolidays: Boolean,
    palette: CalendarGridPalette,
    paints: CalendarCanvasPaints,
    selectedDateProvider: () -> DateYmd,
    snapshotProvider: () -> CalendarEventsSnapshot,
    onSelectDate: (DateYmd) -> Unit,
    onDoubleTapDate: ((DateYmd) -> Unit)? = null,
    accessibilityLabel: String,
    cellHeight: Dp = 56.dp,
    modifier: Modifier = Modifier
) {
    val latestOnSelectDate = rememberUpdatedState(onSelectDate)
    val latestOnDoubleTapDate = rememberUpdatedState(onDoubleTapDate)
    val latestDates = rememberUpdatedState(dates)
    val totalHeight = cellHeight * rows

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(totalHeight)
            .semantics { contentDescription = accessibilityLabel }
            .pointerInput(rows) {
                var lastTapDate: DateYmd? = null
                var lastTapTimeMs = 0L
                detectTapGestures { offset ->
                    val list = latestDates.value
                    if (list.isEmpty() || size.width <= 0 || size.height <= 0) return@detectTapGestures
                    val col = ((offset.x / size.width) * 7f).toInt().coerceIn(0, 6)
                    val row = ((offset.y / size.height) * rows).toInt().coerceIn(0, rows - 1)
                    val idx = row * 7 + col
                    if (idx in list.indices) {
                        val tapped = list[idx]
                        val nowMs = System.currentTimeMillis()
                        if (lastTapDate == tapped && nowMs - lastTapTimeMs <= 340L && latestOnDoubleTapDate.value != null) {
                            lastTapDate = null
                            lastTapTimeMs = 0L
                            latestOnDoubleTapDate.value?.invoke(tapped)
                        } else {
                            lastTapDate = tapped
                            lastTapTimeMs = nowMs
                            latestOnSelectDate.value(tapped)
                        }
                    }
                }
            }
    ) {
        val selectedDate = selectedDateProvider()
        val snapshot = snapshotProvider()
        val eventsByDate = snapshot.eventsByDate
        val tasksByDate = snapshot.tasksByDate
        val coursesByDate = snapshot.coursesByDate

        val cellW = size.width / 7f
        val cellH = size.height / rows.toFloat()
        val inset = 1.5.dp.toPx()
        val cornerPx = 13.dp.toPx()
        val borderStroke = Stroke(width = 1.dp.toPx())
        val badgeCorner = 4.dp.toPx()
        val badgePadH = 3.dp.toPx()
        val badgePadV = 1.dp.toPx()
        val badgeMargin = 2.5.dp.toPx()
        val solarPillCorner = 4.dp.toPx()
        val solarPillPadH = 3.dp.toPx()
        val solarPillPadV = 1.dp.toPx()
        val dotRadius = 2.dp.toPx()
        val dotGap = 6.dp.toPx()
        val underlineW = 12.dp.toPx()
        val underlineH = 1.dp.toPx()

        val selectedBg = palette.primary
        val todayBg = palette.primaryContainer.copy(alpha = 0.55f)
        val todayBorder = palette.primary.copy(alpha = 0.45f)
        val holidayBg = palette.secondaryContainer.copy(alpha = 0.24f)
        val solarPillBg = palette.secondary.copy(alpha = 0.13f)

        val restBadgeBgSelected = palette.onPrimary.copy(alpha = 0.22f)
        val restBadgeBgNormal = palette.secondary.copy(alpha = 0.16f)
        val workBadgeBgNormal = palette.error.copy(alpha = 0.14f)

        val onPrimaryArgb = palette.onPrimary.toArgb()
        val onPrimary94Argb = palette.onPrimary.copy(alpha = 0.94f).toArgb()
        val onPrimary84Argb = palette.onPrimary.copy(alpha = 0.84f).toArgb()
        val primaryArgb = palette.primary.toArgb()
        val primary45Argb = palette.primary.copy(alpha = 0.45f).toArgb()
        val secondaryArgb = palette.secondary.toArgb()
        val secondary45Argb = palette.secondary.copy(alpha = 0.45f).toArgb()
        val tertiary96Argb = palette.tertiary.copy(alpha = 0.96f).toArgb()
        val tertiary42Argb = palette.tertiary.copy(alpha = 0.42f).toArgb()
        val errorArgb = palette.error.toArgb()
        val onSurfaceArgb = palette.onSurface.toArgb()
        val onSurface80Argb = palette.onSurface.copy(alpha = 0.80f).toArgb()
        val onSurface38Argb = palette.onSurface.copy(alpha = 0.38f).toArgb()
        val onSurfaceVar82Argb = palette.onSurfaceVariant.copy(alpha = 0.82f).toArgb()
        val onSurfaceVar36Argb = palette.onSurfaceVariant.copy(alpha = 0.36f).toArgb()

        val count = minOf(dates.size, rows * 7)
        val dayFm = paints.dayMedium.fontMetrics
        val subFm = paints.subNormal.fontMetrics
        val badgeFm = paints.badgeBold.fontMetrics
        val badgeTextH = badgeFm.descent - badgeFm.ascent
        val oneDpPx = 1.dp.toPx()
        val dotBottomOffsetPx = 4.5.dp.toPx()
        val nativeCanvas = drawContext.canvas.nativeCanvas

        for (idx in 0 until count) {
            val row = idx / 7
            val col = idx % 7
            val d = dates[idx]
            val deco = decorations[idx]
            val sub = subLabels[idx]
            val inMonth = d.month == activeMonth
            val isSelected = d == selectedDate
            val isToday = d == today
            val isRest = deco.badge == HolidayBadge.REST
            val isWork = deco.badge == HolidayBadge.WORK

            val left = col * cellW + inset
            val top = row * cellH + inset
            val w = (cellW - inset * 2f).coerceAtLeast(1f)
            val h = (cellH - inset * 2f).coerceAtLeast(1f)
            val cx = left + w * 0.5f

            // 1. Cell background & today outline
            val bg = when {
                isSelected -> selectedBg
                isToday -> todayBg
                showHolidays && isRest && inMonth -> holidayBg
                else -> Color.Transparent
            }
            if (bg != Color.Transparent) {
                drawRoundRect(
                    color = bg,
                    topLeft = Offset(left, top),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(cornerPx, cornerPx)
                )
            }
            if (isToday && !isSelected) {
                drawRoundRect(
                    color = todayBorder,
                    topLeft = Offset(left, top),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                    style = borderStroke
                )
            }

            // 2. Corner holiday badge (休 / 班)
            if (showHolidays && (isRest || isWork)) {
                val label = if (isRest) "休" else "班"
                val bTextW = if (isRest) paints.restBadgeWidth else paints.workBadgeWidth
                val bw = bTextW + badgePadH * 2f
                val bh = badgeTextH + badgePadV * 2f
                val bLeft = left + w - bw - badgeMargin
                val bTop = top + badgeMargin
                val bBg = when {
                    isSelected -> restBadgeBgSelected
                    isRest -> restBadgeBgNormal
                    else -> workBadgeBgNormal
                }
                drawRoundRect(
                    color = bBg,
                    topLeft = Offset(bLeft, bTop),
                    size = Size(bw, bh),
                    cornerRadius = CornerRadius(badgeCorner, badgeCorner)
                )
                paints.badgeBold.color = when {
                    isSelected -> onPrimaryArgb
                    isRest -> secondaryArgb
                    else -> errorArgb
                }
                val bBaseline = bTop + bh * 0.5f - (badgeFm.ascent + badgeFm.descent) * 0.5f
                nativeCanvas.drawText(label, bLeft + bw * 0.5f, bBaseline, paints.badgeBold)
            }

            // 3. Day number
            val dayCenterY = top + h * 0.34f
            val dayPaint = if (isToday || isSelected) paints.dayBold else paints.dayMedium
            dayPaint.color = when {
                isSelected -> onPrimaryArgb
                !inMonth -> onSurfaceVar36Argb
                showHolidays && isRest -> secondaryArgb
                else -> onSurfaceArgb
            }
            val dayBaseline = dayCenterY - (dayFm.ascent + dayFm.descent) * 0.5f
            nativeCanvas.drawText(DAY_NUMBER_STRINGS[d.day], cx, dayBaseline, dayPaint)

            // 4. Sub-label (Lunar / Solar term / Festival)
            if (sub.text.isNotEmpty()) {
                val displaySub = if (sub.text.length > 3) sub.text.substring(0, 3) else sub.text
                val subCenterY = top + h * 0.67f
                val isBoldSub = sub.kind == CalendarSubLabelKind.SOLAR_TERM ||
                    sub.kind == CalendarSubLabelKind.STATUTORY_FESTIVAL
                val subPaint = if (isBoldSub) paints.subBold else paints.subNormal

                if (sub.kind == CalendarSubLabelKind.SOLAR_TERM && inMonth && !isSelected) {
                    val tw = subPaint.measureText(displaySub)
                    val pillW = tw + solarPillPadH * 2f
                    val pillH = (subFm.descent - subFm.ascent) + solarPillPadV * 2f
                    drawRoundRect(
                        color = solarPillBg,
                        topLeft = Offset(cx - pillW * 0.5f, subCenterY - pillH * 0.5f),
                        size = Size(pillW, pillH),
                        cornerRadius = CornerRadius(solarPillCorner, solarPillCorner)
                    )
                }

                subPaint.color = when {
                    isSelected -> when (sub.kind) {
                        CalendarSubLabelKind.SOLAR_TERM,
                        CalendarSubLabelKind.STATUTORY_FESTIVAL -> onPrimaryArgb
                        CalendarSubLabelKind.TRADITIONAL_FESTIVAL,
                        CalendarSubLabelKind.LUNAR_MONTH_FIRST -> onPrimary94Argb
                        else -> onPrimary84Argb
                    }
                    sub.kind == CalendarSubLabelKind.SOLAR_TERM ->
                        if (inMonth) secondaryArgb else secondary45Argb
                    sub.kind == CalendarSubLabelKind.STATUTORY_FESTIVAL ->
                        if (inMonth) primaryArgb else primary45Argb
                    sub.kind == CalendarSubLabelKind.TRADITIONAL_FESTIVAL ->
                        if (inMonth) tertiary96Argb else tertiary42Argb
                    sub.kind == CalendarSubLabelKind.LUNAR_MONTH_FIRST ->
                        if (inMonth) onSurface80Argb else onSurface38Argb
                    else ->
                        if (inMonth) onSurfaceVar82Argb else onSurfaceVar36Argb
                }
                val subBaseline = subCenterY - (subFm.ascent + subFm.descent) * 0.5f
                nativeCanvas.drawText(displaySub, cx, subBaseline, subPaint)

                if (sub.kind == CalendarSubLabelKind.LUNAR_MONTH_FIRST && inMonth) {
                    val lineY = subCenterY + (subFm.descent - subFm.ascent) * 0.5f + oneDpPx
                    drawRoundRect(
                        color = if (isSelected) palette.onPrimary.copy(alpha = 0.72f) else palette.primary.copy(alpha = 0.48f),
                        topLeft = Offset(cx - underlineW * 0.5f, lineY),
                        size = Size(underlineW, underlineH),
                        cornerRadius = CornerRadius(underlineH, underlineH)
                    )
                }
            }

            // 5. Event, task & course indicator dots
            val dayEvs = eventsByDate[d]
            val evCount = dayEvs?.size ?: 0
            val hasTask = !tasksByDate[d].isNullOrEmpty()
            val dayCourses = coursesByDate[d]
            val hasCourse = !dayCourses.isNullOrEmpty()
            val dotCount = (if (evCount >= 1) 1 else 0) +
                (if (evCount >= 2) 1 else 0) +
                (if (hasTask) 1 else 0) +
                (if (hasCourse) 1 else 0)
            if (dotCount > 0) {
                val dotY = top + h - dotBottomOffsetPx
                val startX = cx - (dotCount - 1) * dotGap * 0.5f
                var slot = 0
                if (evCount >= 1) {
                    val c1 = if (isSelected) palette.onPrimary
                    else (dayEvs!![0].event.colorArgb?.let { Color(it) } ?: palette.primary)
                    drawCircle(color = c1, radius = dotRadius, center = Offset(startX + slot * dotGap, dotY))
                    slot++
                }
                if (evCount >= 2) {
                    val c2 = if (isSelected) palette.onPrimary
                    else (dayEvs!![1].event.colorArgb?.let { Color(it) } ?: palette.primary)
                    drawCircle(color = c2, radius = dotRadius, center = Offset(startX + slot * dotGap, dotY))
                    slot++
                }
                if (hasTask) {
                    val ct = if (isSelected) palette.onPrimary.copy(alpha = 0.8f) else palette.secondary
                    drawCircle(color = ct, radius = dotRadius, center = Offset(startX + slot * dotGap, dotY))
                    slot++
                }
                if (hasCourse) {
                    val cc = if (isSelected) palette.onPrimary.copy(alpha = 0.85f) else Color(dayCourses!![0].course.colorArgb)
                    drawCircle(color = cc, radius = dotRadius, center = Offset(startX + slot * dotGap, dotY))
                }
            }
        }
    }
}

private val DAY_NUMBER_STRINGS: Array<String> = Array(32) { it.toString() }
