package com.example.ui.stats

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.DateTimeUtil
import com.example.core.DateYmd
import com.example.core.FocusGoalFilter
import com.example.core.StatsDateRange
import com.example.data.local.FocusSessionEntity
import com.example.data.local.HabitEntity
import com.example.data.local.HabitLogEntity
import com.example.data.local.SubtaskEntity
import com.example.data.local.TaskEntity
import com.example.data.local.TaskStatus
import com.example.ui.components.EditorialSurfaceCard
import com.example.ui.components.TintedIconBadge
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandIndigo
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.LocalShichengAtmosphere
import com.example.ui.theme.MonoNumeralStyle
import com.example.ui.theme.shichengTonalFilterChipColors

/**
 * GitHub-inspired 5-step emerald contribution palette adapted for Light & Dark themes.
 */
private fun heatmapLevelColor(level: Int, isDark: Boolean): Color {
    return if (isDark) {
        when (level) {
            1 -> Color(0xFF0E4429)
            2 -> Color(0xFF006D32)
            3 -> Color(0xFF26A641)
            4 -> Color(0xFF39D353)
            else -> Color(0xFF1F2630)
        }
    } else {
        when (level) {
            1 -> Color(0xFF9BE9A8)
            2 -> Color(0xFF40C463)
            3 -> Color(0xFF30A14E)
            4 -> Color(0xFF216E39)
            else -> Color(0xFFEBEDF0)
        }
    }
}

private fun modeAccentColor(mode: Int): Color = when (mode) {
    0 -> BrandIndigo
    1 -> BrandTeal
    2 -> BrandAmber
    else -> BrandIndigo
}

private fun modeIcon(mode: Int) = when (mode) {
    0 -> Icons.Default.LocalFireDepartment
    1 -> Icons.Default.Timer
    2 -> Icons.Default.HourglassBottom
    else -> Icons.Default.Schedule
}

/**
 * GitHub-style Monthly Focus Heatmap Card.
 * Users can browse months and tap any day square to inspect that day's timeline records.
 */
@Composable
fun MonthlyFocusHeatmapCard(
    focusSessions: List<FocusSessionEntity>,
    weekStartDay: Int,
    dailyGoalMinutes: Int,
    selectedInspectDate: DateYmd?,
    onSelectDate: (DateYmd) -> Unit,
    syncAnchorDate: DateYmd? = null,
    today: DateYmd = DateTimeUtil.today(),
    embeddedInAccordion: Boolean = false,
    excludedTaskIds: Set<Long> = emptySet(),
    excludedKeywords: Set<String> = emptySet(),
    tasksById: Map<Long, TaskEntity> = emptyMap(),
    subtasksById: Map<Long, com.example.data.local.SubtaskEntity> = emptyMap(),
    completedRecordsById: Map<Long, com.example.data.local.CompletedTaskRecordEntity> = emptyMap(),
    modifier: Modifier = Modifier
) {
    var monthOffset by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(syncAnchorDate) {
        if (syncAnchorDate != null) {
            val deltaMonths = (syncAnchorDate.year - today.year) * 12 + (syncAnchorDate.month - today.month)
            monthOffset = deltaMonths.coerceAtMost(0)
        }
    }

    val targetMonthAnchor = remember(today, monthOffset) {
        DateYmd(today.year, today.month, 1).plusMonths(monthOffset)
    }

    val heatmap = remember(
        focusSessions,
        targetMonthAnchor,
        weekStartDay,
        dailyGoalMinutes,
        today,
        excludedTaskIds,
        excludedKeywords,
        tasksById,
        subtasksById,
        completedRecordsById
    ) {
        FocusHistoryEngine.buildMonthlyHeatmap(
            focusSessions = focusSessions,
            year = targetMonthAnchor.year,
            month = targetMonthAnchor.month,
            weekStartDay = weekStartDay,
            dailyGoalMinutes = dailyGoalMinutes,
            today = today,
            excludedTaskIds = excludedTaskIds,
            excludedKeywords = excludedKeywords,
            tasksById = tasksById,
            subtasksById = subtasksById,
            completedRecordsById = completedRecordsById
        )
    }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val rowCount = remember(heatmap.cells.size) { heatmap.cells.size / 7 }

    val heatmapBody: @Composable () -> Unit = {
        Column(
            modifier = if (embeddedInAccordion) Modifier.fillMaxWidth() else Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Month switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (embeddedInAccordion) {
                    Text(
                        text = "${heatmap.year}年${heatmap.month}月",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val heatmapBadgeGreen = if (LocalShichengAtmosphere.current.isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)
                        TintedIconBadge(
                            icon = Icons.Default.GridView,
                            tint = heatmapBadgeGreen,
                            size = 32.dp,
                            iconSize = 17.dp,
                            cornerRadius = 10.dp
                        )
                        Text(
                            text = "月度专注热力表",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (monthOffset < 0) {
                        TextButton(
                            onClick = { monthOffset = 0 },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text("本月", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    IconButton(
                        onClick = { monthOffset-- },
                        modifier = Modifier
                            .testTag("heatmap_prev_month")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "上个月",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = "${heatmap.year}年${heatmap.month}月",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        enabled = monthOffset < 0,
                        onClick = { monthOffset++ },
                        modifier = Modifier
                            .testTag("heatmap_next_month")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "下个月",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Monthly KPI strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HeatmapStatPill(
                    label = "本月累计",
                    value = "${heatmap.totalMinutes}分",
                    modifier = Modifier.weight(1f)
                )
                HeatmapStatPill(
                    label = "专注天数",
                    value = "${heatmap.activeDays}天",
                    modifier = Modifier.weight(1f)
                )
                HeatmapStatPill(
                    label = "月内连胜",
                    value = "${heatmap.longestStreakInMonth}天",
                    modifier = Modifier.weight(1f)
                )
            }

            // Weekday labels
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                heatmap.weekdayOrder.forEach { dow ->
                    Text(
                        text = DateTimeUtil.weekdayShortCn(dow),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // GitHub-style square grid
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                for (r in 0 until rowCount) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        for (c in 0 until 7) {
                            val cell = heatmap.cells[r * 7 + c]
                            if (!cell.inMonth) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                )
                            } else {
                                val isSelected = selectedInspectDate == cell.date
                                val cellColor by animateColorAsState(
                                    targetValue = when {
                                        isSelected -> MaterialTheme.colorScheme.primary
                                        cell.isToday && cell.level == 0 -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                        else -> heatmapLevelColor(cell.level, isDark)
                                    },
                                    animationSpec = tween(220),
                                    label = "hm_cell_${cell.date.day}"
                                )
                                val textColor = when {
                                    isSelected -> MaterialTheme.colorScheme.onPrimary
                                    cell.level >= 3 -> Color.White
                                    cell.level == 2 && !isDark -> Color(0xFF0A3D1D)
                                    cell.level >= 1 && isDark -> Color(0xFFE6EDF3)
                                    cell.isToday -> MaterialTheme.colorScheme.primary
                                    cell.isFuture -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(cellColor)
                                        .semantics {
                                            contentDescription = if (cell.minutes > cell.goalMinutes) {
                                                "${cell.date.month}月${cell.date.day}日，专注${cell.minutes}分钟（目标${cell.goalMinutes}分钟），共${cell.sessionCount}次"
                                            } else {
                                                "${cell.date.month}月${cell.date.day}日，专注${cell.minutes}分钟，共${cell.sessionCount}次"
                                            }
                                        }
                                        .testTag("heatmap_cell_${cell.date.toIsoString()}")
                                        .clickable { onSelectDate(cell.date) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${cell.date.day}",
                                        fontSize = 11.5.sp,
                                        fontWeight = if (isSelected || cell.isToday || cell.level >= 2) FontWeight.Bold else FontWeight.Medium,
                                        color = textColor
                                    )
                                    if (cell.isToday && !isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .padding(bottom = 3.dp)
                                                .size(4.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (cell.level >= 3) Color.White else MaterialTheme.colorScheme.primary
                                                )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Legend row (GitHub 少 -> 多)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val peakText = heatmap.peakDay?.let {
                    "峰值 ${it.date.month}/${it.date.day} · ${FocusHistoryEngine.formatDurationCn(it.totalSeconds)}"
                } ?: "本月尚无专注记录"
                Text(
                    text = peakText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "少",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    for (lv in 0..4) {
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(heatmapLevelColor(lv, isDark))
                        )
                    }
                    Text(
                        text = "多",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (embeddedInAccordion) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .testTag("stats_monthly_heatmap_card")
        ) {
            heatmapBody()
        }
    } else {
        EditorialSurfaceCard(
            modifier = modifier
                .fillMaxWidth()
                .testTag("stats_monthly_heatmap_card")
        ) {
            heatmapBody()
        }
    }
}

@Composable
private fun HeatmapStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = LocalShichengAtmosphere.current.tonalPillBg
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MonoNumeralStyle.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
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
 * Interactive Focus History Timeline Card displayed on the Statistics screen.
 * Supports date-range scoping (current selected stats period vs all history),
 * sorting by time or duration (longest / shortest), and filtering by duration bucket,
 * focus mode, and linked task tags.
 */
@Composable
fun FocusHistoryTimelineCard(
    focusSessions: List<FocusSessionEntity>,
    onInspectDate: (DateYmd) -> Unit,
    onEditSession: ((FocusSessionEntity) -> Unit)? = null,
    activeDateRange: StatsDateRange? = null,
    excludedGoalTaskIds: Set<Long> = emptySet(),
    excludedGoalKeywords: Set<String> = emptySet(),
    tasksById: Map<Long, TaskEntity> = emptyMap(),
    subtasksById: Map<Long, com.example.data.local.SubtaskEntity> = emptyMap(),
    completedRecordsById: Map<Long, com.example.data.local.CompletedTaskRecordEntity> = emptyMap(),
    today: DateYmd = DateTimeUtil.today(),
    embeddedInAccordion: Boolean = false,
    modifier: Modifier = Modifier
) {
    var limitToActiveRange by rememberSaveable { mutableStateOf(true) }
    var modeFilter by rememberSaveable { mutableIntStateOf(-1) } // -1 = all, 0/1/2
    var sortOptionName by rememberSaveable { mutableStateOf(FocusHistorySortOption.TIME_DESC.name) }
    var durationFilterName by rememberSaveable { mutableStateOf(FocusDurationFilter.ALL.name) }
    var selectedTag by rememberSaveable { mutableStateOf<String?>(null) }
    var showAll by rememberSaveable { mutableStateOf(false) }

    val sortOption = remember(sortOptionName) {
        FocusHistorySortOption.entries.firstOrNull { it.name == sortOptionName }
            ?: FocusHistorySortOption.TIME_DESC
    }
    val durationFilter = remember(durationFilterName) {
        FocusDurationFilter.entries.firstOrNull { it.name == durationFilterName }
            ?: FocusDurationFilter.ALL
    }

    val effectiveDateRange: Pair<DateYmd, DateYmd>? = remember(activeDateRange, limitToActiveRange) {
        if (activeDateRange != null && limitToActiveRange) {
            activeDateRange.startDate to activeDateRange.endDate
        } else {
            null
        }
    }

    // Collect tags across completed sessions within the active scope so tag counts reflect current view
    val scopedCompletedSessions = remember(focusSessions, effectiveDateRange) {
        val startMs = effectiveDateRange?.first?.toStartOfDayMillis()
        val endMs = effectiveDateRange?.second?.toEndOfDayMillis()
        focusSessions.filter { s ->
            s.completed &&
                s.effectiveSeconds >= com.example.core.FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS &&
                (startMs == null || endMs == null || s.finishedAt in startMs..endMs)
        }
    }
    val availableTags = remember(scopedCompletedSessions, tasksById, subtasksById, completedRecordsById) {
        FocusHistoryEngine.collectAvailableTags(scopedCompletedSessions, tasksById, subtasksById, completedRecordsById)
    }
    val hasUntagged = remember(scopedCompletedSessions, tasksById, subtasksById, completedRecordsById) {
        scopedCompletedSessions.any {
            FocusHistoryEngine.extractSessionTags(it, tasksById, subtasksById, completedRecordsById).isEmpty()
        }
    }

    val sortedSessions = remember(
        focusSessions,
        tasksById,
        subtasksById,
        completedRecordsById,
        effectiveDateRange,
        modeFilter,
        durationFilter,
        selectedTag,
        sortOption
    ) {
        FocusHistoryEngine.filterAndSortSessions(
            focusSessions = focusSessions,
            tasksById = tasksById,
            subtasksById = subtasksById,
            completedRecordsById = completedRecordsById,
            dateRange = effectiveDateRange,
            modeFilter = if (modeFilter < 0) null else modeFilter,
            durationFilter = durationFilter,
            selectedTag = selectedTag,
            sortOption = sortOption
        )
    }

    val allGroups = remember(
        focusSessions,
        tasksById,
        subtasksById,
        completedRecordsById,
        effectiveDateRange,
        modeFilter,
        durationFilter,
        selectedTag,
        sortOption
    ) {
        if (sortOption == FocusHistorySortOption.TIME_DESC) {
            FocusHistoryEngine.buildTimelineGroups(
                focusSessions = focusSessions,
                modeFilter = if (modeFilter < 0) null else modeFilter,
                tasksById = tasksById,
                subtasksById = subtasksById,
                completedRecordsById = completedRecordsById,
                dateRange = effectiveDateRange,
                durationFilter = durationFilter,
                selectedTag = selectedTag
            )
        } else {
            emptyList()
        }
    }

    val totalCount = sortedSessions.size
    val totalFilteredSeconds = remember(sortedSessions) {
        sortedSessions.sumOf { it.effectiveSeconds.coerceAtLeast(0) }
    }
    val hasActiveFilters = modeFilter >= 0 ||
        durationFilter != FocusDurationFilter.ALL ||
        selectedTag != null ||
        sortOption != FocusHistorySortOption.TIME_DESC

    // Cap initial inline rendering to 10 sessions so Stats screen stays snappy
    val visibleGroups = remember(allGroups, showAll) {
        if (showAll) allGroups
        else {
            val out = mutableListOf<FocusTimelineDayGroup>()
            var remaining = 10
            for (g in allGroups) {
                if (remaining <= 0) break
                if (g.sessions.size <= remaining) {
                    out.add(g)
                    remaining -= g.sessions.size
                } else {
                    out.add(g.copy(sessions = g.sessions.take(remaining)))
                    remaining = 0
                }
            }
            out
        }
    }
    val visibleFlatSessions = remember(sortedSessions, showAll) {
        if (showAll) sortedSessions else sortedSessions.take(10)
    }

    val timelineBody: @Composable () -> Unit = {
        Column(
            modifier = if (embeddedInAccordion) Modifier.fillMaxWidth() else Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (embeddedInAccordion) {
                    Text(
                        text = if (totalCount > 0) {
                            "筛选合计 ${FocusHistoryEngine.formatDurationCn(totalFilteredSeconds)}"
                        } else {
                            "暂无专注记录"
                        },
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
                            icon = Icons.Default.History,
                            tint = BrandIndigo,
                            size = 32.dp,
                            iconSize = 17.dp,
                            cornerRadius = 10.dp
                        )
                        Column {
                            Text(
                                text = "专注历史明细",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (totalCount > 0) {
                                    "筛选合计 ${FocusHistoryEngine.formatDurationCn(totalFilteredSeconds)}"
                                } else {
                                    "暂无专注记录"
                                },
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
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (hasActiveFilters) {
                        TextButton(
                            onClick = {
                                modeFilter = -1
                                durationFilterName = FocusDurationFilter.ALL.name
                                selectedTag = null
                                sortOptionName = FocusHistorySortOption.TIME_DESC.name
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(28.dp)
                                .testTag("stats_timeline_reset_filters")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text("重置", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = "$totalCount 条",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Scope toggle row (when linked to Stats top date range selector)
            if (activeDateRange != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "范围",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilterChip(
                        selected = limitToActiveRange,
                        onClick = { limitToActiveRange = true },
                        border = null,
                        colors = shichengTonalFilterChipColors(),
                        label = {
                            Text(
                                "仅当前区间（${activeDateRange.label}）",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        modifier = Modifier.testTag("timeline_scope_range")
                    )
                    FilterChip(
                        selected = !limitToActiveRange,
                        onClick = { limitToActiveRange = false },
                        border = null,
                        colors = shichengTonalFilterChipColors(),
                        label = { Text("全部历史", style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.testTag("timeline_scope_all")
                    )
                }
            }

            // Sort options row (Time newest / Duration longest / Duration shortest)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapVert,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "排序",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FocusHistorySortOption.entries.forEach { option ->
                    FilterChip(
                        selected = sortOption == option,
                        onClick = { sortOptionName = option.name },
                        border = null,
                        colors = shichengTonalFilterChipColors(),
                        label = { Text(option.label, style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.testTag("timeline_sort_${option.name.lowercase()}")
                    )
                }
            }

            // Duration bucket filter row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "时长",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FocusDurationFilter.entries.forEach { bucket ->
                    FilterChip(
                        selected = durationFilter == bucket,
                        onClick = { durationFilterName = bucket.name },
                        border = null,
                        colors = shichengTonalFilterChipColors(),
                        label = { Text(bucket.label, style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.testTag("timeline_duration_${bucket.name.lowercase()}")
                    )
                }
            }

            // Mode filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "模式",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                listOf(-1 to "全部", 0 to "番茄专注", 1 to "正计时", 2 to "倒计时").forEach { (key, label) ->
                    FilterChip(
                        selected = modeFilter == key,
                        onClick = { modeFilter = key },
                        border = null,
                        colors = shichengTonalFilterChipColors(),
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.testTag("timeline_mode_$key")
                    )
                }
            }

            // Task Tag filter row (dynamic #tags + untagged option)
            if (availableTags.isNotEmpty() || hasUntagged || selectedTag != null) {
                val renderedTags = remember(availableTags, selectedTag) {
                    val map = LinkedHashMap<String, Int>()
                    availableTags.forEach { (tag, count) -> map[tag] = count }
                    if (selectedTag != null && selectedTag != FocusHistoryEngine.TAG_FILTER_UNTAGGED && !map.containsKey(selectedTag)) {
                        map[selectedTag!!] = 0
                    }
                    map.entries.map { it.key to it.value }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "标签",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilterChip(
                        selected = selectedTag == null,
                        onClick = { selectedTag = null },
                        border = null,
                        colors = shichengTonalFilterChipColors(),
                        label = { Text("全部标签", style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.testTag("timeline_tag_all")
                    )
                    renderedTags.forEach { (tag, count) ->
                        FilterChip(
                            selected = selectedTag == tag,
                            onClick = { selectedTag = if (selectedTag == tag) null else tag },
                            border = null,
                            colors = shichengTonalFilterChipColors(),
                            label = {
                                Text(
                                    text = if (count > 0) "#$tag ($count)" else "#$tag",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            modifier = Modifier.testTag("timeline_tag_$tag")
                        )
                    }
                    if (hasUntagged || selectedTag == FocusHistoryEngine.TAG_FILTER_UNTAGGED) {
                        FilterChip(
                            selected = selectedTag == FocusHistoryEngine.TAG_FILTER_UNTAGGED,
                            onClick = {
                                selectedTag = if (selectedTag == FocusHistoryEngine.TAG_FILTER_UNTAGGED) {
                                    null
                                } else {
                                    FocusHistoryEngine.TAG_FILTER_UNTAGGED
                                }
                            },
                            border = null,
                            colors = shichengTonalFilterChipColors(),
                            label = { Text("无标签", style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.testTag("timeline_tag_untagged")
                        )
                    }
                }
            }

            if (totalCount == 0) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Default.AccessTime,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = if (activeDateRange != null && limitToActiveRange) {
                                    "「${activeDateRange.label}」暂无专注记录"
                                } else {
                                    "暂无专注历史记录"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (hasActiveFilters || (activeDateRange != null && limitToActiveRange)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (hasActiveFilters) {
                                    TextButton(
                                        onClick = {
                                            modeFilter = -1
                                            durationFilterName = FocusDurationFilter.ALL.name
                                            selectedTag = null
                                            sortOptionName = FocusHistorySortOption.TIME_DESC.name
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) {
                                        Text("清除筛选条件", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                                if (activeDateRange != null && limitToActiveRange) {
                                    TextButton(
                                        onClick = { limitToActiveRange = false },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) {
                                        Text("查看全部历史", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (sortOption == FocusHistorySortOption.TIME_DESC) {
                // Default chronological vertical timeline grouped by date
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    visibleGroups.forEach { group ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            // Date group header (tappable to open full day detail sheet)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onInspectDate(group.date) }
                                    .padding(vertical = 3.dp, horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = FocusHistoryEngine.formatDayHeader(group.date, today),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (group.date == today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "共 ${FocusHistoryEngine.formatDurationCn(group.totalSeconds)} · ${group.sessions.size}次 ›",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            // Timeline rows for this date
                            group.sessions.forEachIndexed { idx, session ->
                                val isExcluded = FocusGoalFilter.isExcludedFromDailyGoal(
                                    session = session,
                                    excludedTaskIds = excludedGoalTaskIds,
                                    excludedKeywords = excludedGoalKeywords,
                                    tasksById = tasksById,
                                    subtasksById = subtasksById,
                                    completedRecordsById = completedRecordsById
                                )
                                val sessionTags = FocusHistoryEngine.extractSessionTags(
                                    session = session,
                                    tasksById = tasksById,
                                    subtasksById = subtasksById,
                                    completedRecordsById = completedRecordsById
                                )
                                FocusTimelineSessionRow(
                                    session = session,
                                    isFirst = idx == 0,
                                    isLast = idx == group.sessions.lastIndex,
                                    excludedFromGoal = isExcluded,
                                    tags = sessionTags,
                                    onClick = { onEditSession?.invoke(session) ?: onInspectDate(group.date) }
                                )
                            }
                        }
                    }

                    if (totalCount > 10) {
                        TextButton(
                            onClick = { showAll = !showAll },
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .testTag("stats_timeline_expand_toggle")
                        ) {
                            Text(
                                text = if (showAll) "收起部分历史记录" else "展开全部 $totalCount 条专注记录",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            } else {
                // Duration-sorted flat ranked list (longest first / shortest first)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    visibleFlatSessions.forEachIndexed { index, session ->
                        val sessionDate = remember(session.finishedAt) {
                            DateTimeUtil.fromMillis(session.finishedAt)
                        }
                        val isExcluded = FocusGoalFilter.isExcludedFromDailyGoal(
                            session = session,
                            excludedTaskIds = excludedGoalTaskIds,
                            excludedKeywords = excludedGoalKeywords,
                            tasksById = tasksById,
                            subtasksById = subtasksById,
                            completedRecordsById = completedRecordsById
                        )
                        val sessionTags = FocusHistoryEngine.extractSessionTags(
                            session = session,
                            tasksById = tasksById,
                            subtasksById = subtasksById,
                            completedRecordsById = completedRecordsById
                        )
                        FocusDurationRankedRow(
                            rank = index + 1,
                            session = session,
                            sessionDate = sessionDate,
                            today = today,
                            excludedFromGoal = isExcluded,
                            tags = sessionTags,
                            onClick = { onEditSession?.invoke(session) ?: onInspectDate(sessionDate) }
                        )
                    }

                    if (totalCount > 10) {
                        TextButton(
                            onClick = { showAll = !showAll },
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .testTag("stats_timeline_expand_toggle")
                        ) {
                            Text(
                                text = if (showAll) "收起部分历史记录" else "展开全部 $totalCount 条专注记录",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }

    if (embeddedInAccordion) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .testTag("stats_focus_timeline_card")
        ) {
            timelineBody()
        }
    } else {
        EditorialSurfaceCard(
            modifier = modifier
                .fillMaxWidth()
                .testTag("stats_focus_timeline_card")
        ) {
            timelineBody()
        }
    }
}

@Composable
private fun FocusDurationRankedRow(
    rank: Int,
    session: FocusSessionEntity,
    sessionDate: DateYmd,
    today: DateYmd,
    excludedFromGoal: Boolean,
    tags: List<String>,
    onClick: () -> Unit
) {
    val accent = modeAccentColor(session.mode)
    val rangeText = remember(session.startedAt, session.finishedAt) {
        FocusHistoryEngine.formatTimeRange(session)
    }
    val durationText = remember(session.effectiveSeconds) {
        FocusHistoryEngine.formatDurationCn(session.effectiveSeconds)
    }
    val dateShort = remember(sessionDate, today) {
        if (sessionDate == today) "今天"
        else if (sessionDate.year == today.year) "${sessionDate.month}月${sessionDate.day}日"
        else "${sessionDate.year}/${sessionDate.month}/${sessionDate.day}"
    }
    val titleText = session.taskTitleSnapshot?.takeIf { it.isNotBlank() } ?: "自由专注"
    val rankBg = when (rank) {
        1 -> BrandAmber.copy(alpha = 0.20f)
        2 -> BrandIndigo.copy(alpha = 0.16f)
        3 -> BrandTeal.copy(alpha = 0.16f)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val rankFg = when (rank) {
        1 -> BrandAmber
        2 -> BrandIndigo
        3 -> BrandTeal
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = LocalShichengAtmosphere.current.tonalPillBg
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(rankBg),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "$rank",
                    style = MonoNumeralStyle.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = rankFg
                    )
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$dateShort · ${FocusHistoryEngine.modeLabel(session.mode)} · $rangeText",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (tags.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        tags.take(3).forEach { tag ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                            ) {
                                Text(
                                    text = "#$tag",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                                )
                            }
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = accent.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = durationText,
                            style = MonoNumeralStyle.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            ),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    if (excludedFromGoal) {
                        Text(
                            text = "不计目标",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "编辑专注记录",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.58f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

/**
 * Single vertical timeline row displaying exact start/end times, colored timeline rail,
 * linked task title, mode chip, optional task tags, and duration.
 */
@Composable
fun FocusTimelineSessionRow(
    session: FocusSessionEntity,
    isFirst: Boolean,
    isLast: Boolean,
    excludedFromGoal: Boolean = false,
    tags: List<String> = emptyList(),
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val accent = modeAccentColor(session.mode)
    val startHm = remember(session.startedAt) { FocusHistoryEngine.formatStartHm(session) }
    val endHm = remember(session.finishedAt) { FocusHistoryEngine.formatEndHm(session) }
    val rangeText = remember(session.startedAt, session.finishedAt) {
        FocusHistoryEngine.formatTimeRange(session)
    }
    val durationText = remember(session.effectiveSeconds) {
        FocusHistoryEngine.formatDurationCn(session.effectiveSeconds)
    }
    val titleText = session.taskTitleSnapshot?.takeIf { it.isNotBlank() } ?: "自由专注"
    val railColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(androidx.compose.foundation.layout.IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left time column
        Column(
            modifier = Modifier.width(48.dp),
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = startHm,
                style = MonoNumeralStyle.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            )
            Text(
                text = endHm,
                style = MonoNumeralStyle.copy(
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }

        Spacer(Modifier.width(8.dp))

        // Vertical timeline rail + glowing node dot
        Column(
            modifier = Modifier
                .width(16.dp)
                .fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .weight(1f)
                    .background(if (isFirst) Color.Transparent else railColor)
            )
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
            }
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .weight(1f)
                    .background(if (isLast) Color.Transparent else railColor)
            )
        }

        Spacer(Modifier.width(8.dp))

        // Session detail pill card
        val cardModifier = Modifier
            .weight(1f)
            .padding(vertical = 3.dp)
            .then(
                if (onClick != null) Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)
                else Modifier
            )
        Surface(
            modifier = cardModifier,
            shape = RoundedCornerShape(14.dp),
            color = LocalShichengAtmosphere.current.tonalPillBg
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 11.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = modeIcon(session.mode),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${FocusHistoryEngine.modeLabel(session.mode)} · $rangeText",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (tags.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            tags.take(3).forEach { tag ->
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                                ) {
                                    Text(
                                        text = "#$tag",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = accent.copy(alpha = 0.13f)
                        ) {
                            Text(
                                text = durationText,
                                style = MonoNumeralStyle.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent
                                ),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                        if (excludedFromGoal) {
                            Text(
                                text = "不计目标",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (onClick != null) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "编辑专注记录",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.58f),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Interactive Day Detail BottomSheet opened when tapping any square on the Monthly Heatmap
 * or tapping a date header on the Focus History Timeline.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FocusDayDetailBottomSheet(
    date: DateYmd,
    focusSessions: List<FocusSessionEntity>,
    dailyGoalMinutes: Int,
    onStepDate: (DateYmd) -> Unit,
    onDismiss: () -> Unit,
    onEditSession: ((FocusSessionEntity) -> Unit)? = null,
    excludedGoalTaskIds: Set<Long> = emptySet(),
    excludedGoalKeywords: Set<String> = emptySet(),
    tasksById: Map<Long, TaskEntity> = emptyMap(),
    subtasksById: Map<Long, com.example.data.local.SubtaskEntity> = emptyMap(),
    tasks: List<TaskEntity> = emptyList(),
    completedRecords: List<com.example.data.local.CompletedTaskRecordEntity> = emptyList(),
    habitLogs: List<HabitLogEntity> = emptyList(),
    habits: List<HabitEntity> = emptyList(),
    today: DateYmd = DateTimeUtil.today()
) {
    val successGreen = if (LocalShichengAtmosphere.current.isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val daySessions = remember(focusSessions, date) {
        FocusHistoryEngine.sessionsForDate(focusSessions, date)
    }
    val totalSecs = remember(daySessions) { daySessions.sumOf { it.effectiveSeconds.coerceAtLeast(0) } }
    val completedRecordsById = remember(completedRecords) {
        completedRecords.associateBy { it.taskId }
    }
    val goalBreakdown = remember(
        daySessions, date, excludedGoalTaskIds, excludedGoalKeywords, tasksById, subtasksById, completedRecordsById
    ) {
        FocusGoalFilter.computeDayGoalBreakdown(
            sessions = daySessions,
            date = date,
            excludedTaskIds = excludedGoalTaskIds,
            excludedKeywords = excludedGoalKeywords,
            tasksById = tasksById,
            subtasksById = subtasksById,
            completedRecordsById = completedRecordsById
        )
    }
    val goalMins = goalBreakdown.goalMinutes
    val pomoCount = remember(daySessions) { daySessions.count { it.mode == 0 } }
    val goalProgress = (goalMins.toFloat() / dailyGoalMinutes.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)

    val dayCompletedTasks = remember(tasks, completedRecords, date) {
        val startMs = date.toStartOfDayMillis()
        val endMs = date.toEndOfDayMillis()
        com.example.core.CompletedTaskLedger.mergeCompletedTasks(tasks, completedRecords)
            .filter { t -> (t.completedAt ?: -1L) in startMs..endMs }
            .sortedByDescending { it.completedAt ?: 0L }
    }
    val habitsById = remember(habits) { habits.associateBy { it.id } }
    val dayCheckedHabits = remember(habitLogs, habitsById, date) {
        val iso = date.toIsoString()
        habitLogs.filter { it.dateIso == iso }
            .distinctBy { it.habitId }
            .mapNotNull { log ->
                val h = habitsById[log.habitId]
                if (h != null && com.example.core.HabitStatsEngine.isLogCompleted(h, log)) h to log else null
            }
    }
    val hasAnyActivity = daySessions.isNotEmpty() || dayCompletedTasks.isNotEmpty() || dayCheckedHabits.isNotEmpty()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 4.dp)
                .testTag("focus_day_detail_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header with prev/next day arrows
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = { onStepDate(date.plusDays(-1)) }
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "前一天")
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = FocusHistoryEngine.formatDayHeader(date, today),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (daySessions.isEmpty()) "单日综合复盘"
                        else "共 ${daySessions.size} 次专注 · $pomoCount 番茄 · ${FocusHistoryEngine.formatDurationCn(totalSecs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    enabled = date < today,
                    onClick = { onStepDate(date.plusDays(1)) }
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "后一天")
                }
            }

            // 3-metric single-day overview strip (专注 / 完成任务 / 习惯打卡)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DayReviewMetricTile(
                    label = "专注时长",
                    value = if (totalSecs > 0) FocusHistoryEngine.formatDurationCn(totalSecs) else "0 分钟",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                DayReviewMetricTile(
                    label = "完成任务",
                    value = "${dayCompletedTasks.size} 项",
                    accent = successGreen,
                    modifier = Modifier.weight(1f)
                )
                DayReviewMetricTile(
                    label = "习惯打卡",
                    value = "${dayCheckedHabits.size} 项",
                    accent = Color(0xFFD97706),
                    modifier = Modifier.weight(1f)
                )
            }

            // Daily Goal Progress Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = LocalShichengAtmosphere.current.tonalPillBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "当日目标进度",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "$goalMins / $dailyGoalMinutes 分钟 (${(goalProgress * 100).toInt()}%)",
                            style = MonoNumeralStyle.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (goalProgress >= 1f) successGreen else MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                    LinearProgressIndicator(
                        progress = { goalProgress },
                        color = if (goalProgress >= 1f) successGreen else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(CircleShape)
                    )
                    if (goalBreakdown.excludedMinutes > 0 || goalBreakdown.excludedSessionCount > 0) {
                        Text(
                            text = "另有 ${goalBreakdown.excludedMinutes} 分钟（${goalBreakdown.excludedSessionCount} 次）已记录但不计入当日目标",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

            if (!hasAnyActivity) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccessTime,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = "这一天暂无专注、任务完成或打卡记录",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (dayCompletedTasks.isNotEmpty()) {
                        item(key = "day_completed_tasks_card") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = LocalShichengAtmosphere.current.tonalPillBg,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "当日完成任务（${dayCompletedTasks.size}）",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    dayCompletedTasks.take(8).forEach { t ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = successGreen,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = t.title.ifBlank { "(无标题)" },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (dayCompletedTasks.size > 8) {
                                        Text(
                                            text = "还有 ${dayCompletedTasks.size - 8} 项已完成任务…",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (dayCheckedHabits.isNotEmpty()) {
                        item(key = "day_checked_habits_card") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = LocalShichengAtmosphere.current.tonalPillBg,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "当日习惯打卡（${dayCheckedHabits.size}）",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        dayCheckedHabits.forEach { (habit, log) ->
                                            val qty = if (habit.isNumeric) " ${log.value}/${habit.targetValue}${habit.unit}" else ""
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surface
                                            ) {
                                                Text(
                                                    text = "${habit.icon} ${habit.name}$qty",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (daySessions.isNotEmpty()) {
                        item(key = "day_focus_sessions_header") {
                            Text(
                                text = "专注时间轴（${daySessions.size} 次）",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        itemsIndexed(daySessions, key = { _, s -> "day_sheet_${s.id}_${s.startedAt}" }) { idx, session ->
                            val isExcluded = FocusGoalFilter.isExcludedFromDailyGoal(
                                session = session,
                                excludedTaskIds = excludedGoalTaskIds,
                                excludedKeywords = excludedGoalKeywords,
                                tasksById = tasksById,
                                subtasksById = subtasksById,
                                completedRecordsById = completedRecordsById
                            )
                            val sessionTags = FocusHistoryEngine.extractSessionTags(
                                session = session,
                                tasksById = tasksById,
                                subtasksById = subtasksById,
                                completedRecordsById = completedRecordsById
                            )
                            FocusTimelineSessionRow(
                                session = session,
                                isFirst = idx == 0,
                                isLast = idx == daySessions.lastIndex,
                                excludedFromGoal = isExcluded,
                                tags = sessionTags,
                                onClick = onEditSession?.let { cb -> { cb(session) } }
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun DayReviewMetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = LocalShichengAtmosphere.current.tonalPillBg,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = value,
                style = MonoNumeralStyle.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

/**
 * BottomSheet for editing or deleting an existing focus session record (with undo support on delete).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusSessionEditSheet(
    session: FocusSessionEntity,
    tasks: List<TaskEntity>,
    subtasksById: Map<Long, SubtaskEntity> = emptyMap(),
    onSave: (FocusSessionEntity) -> Unit,
    onDelete: (FocusSessionEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val initialMins = (session.effectiveSeconds / 60).coerceIn(1, 600)
    var minsText by remember(session.id) { mutableStateOf(initialMins.toString()) }
    var durationEdited by remember(session.id) { mutableStateOf(false) }
    var selectedTaskId by remember(session.id) { mutableStateOf(session.taskId) }
    var selectedTaskTitle by remember(session.id) { mutableStateOf(session.taskTitleSnapshot) }

    val originalSubtaskId = remember(session.taskId) {
        FocusGoalFilter.decodeSubtaskId(session.taskId)
    }
    val originalSubtaskTitle = remember(originalSubtaskId, subtasksById, session.taskTitleSnapshot) {
        if (originalSubtaskId != null) {
            subtasksById[originalSubtaskId]?.title?.takeIf { it.isNotBlank() }
                ?: session.taskTitleSnapshot?.takeIf { it.isNotBlank() }
                ?: "原关联子任务"
        } else null
    }
    val originalTaskRecord = remember(tasks, session.taskId) {
        val rawId = session.taskId
        if (rawId != null && rawId > 0L) tasks.firstOrNull { it.id == rawId } else null
    }
    val hasDeletedTaskSnapshot = remember(session.taskId, originalSubtaskId, originalTaskRecord, session.taskTitleSnapshot) {
        val rawId = session.taskId
        rawId != null && originalSubtaskId == null && rawId > 0L && originalTaskRecord == null &&
            !session.taskTitleSnapshot.isNullOrBlank()
    }
    val tasksById = remember(tasks) { tasks.associateBy { it.id } }
    val selectableTasks = remember(tasks, session.taskId, originalTaskRecord) {
        val recentTodo = tasks.filter { !it.isNote && it.status == TaskStatus.TODO && it.id != session.taskId }
            .sortedByDescending { it.updatedAt }
            .take(20)
        val recentDone = tasks.filter { !it.isNote && it.status == TaskStatus.DONE && it.id != session.taskId }
            .sortedByDescending { it.completedAt ?: it.updatedAt }
            .take(12)
        buildList {
            if (originalTaskRecord != null) add(originalTaskRecord)
            addAll(recentTodo)
            addAll(recentDone)
        }
    }
    val selectableSubtasks = remember(subtasksById, tasksById, originalSubtaskId) {
        subtasksById.values
            .filter { sub ->
                if (sub.id == originalSubtaskId) return@filter false
                val parent = tasksById[sub.taskId] ?: return@filter false
                !parent.isNote && (parent.status == TaskStatus.TODO || parent.status == TaskStatus.DONE)
            }
            .sortedWith(compareBy<SubtaskEntity> { it.isDone }.thenByDescending { it.updatedAt })
            .take(16)
    }
    var isSubmitting by remember(session.id) { mutableStateOf(false) }
    val parsedMins = minsText.toIntOrNull()?.takeIf { it in 1..600 }
    val isMinsOutOfRange = minsText.isNotEmpty() && parsedMins == null
    val dateHeader = remember(session.finishedAt) {
        FocusHistoryEngine.formatDayHeader(DateTimeUtil.fromMillis(session.finishedAt), DateTimeUtil.today())
    }
    val timeRange = remember(session.startedAt, session.finishedAt) {
        FocusHistoryEngine.formatTimeRange(session)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .testTag("focus_session_edit_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "编辑专注记录",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "$dateHeader · ${FocusHistoryEngine.modeLabel(session.mode)} · $timeRange",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Duration stepper + input
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "专注时长（分钟）",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = LocalShichengAtmosphere.current.tonalPillBg,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !isSubmitting) {
                                val next = ((parsedMins ?: initialMins) - 5).coerceAtLeast(1)
                                minsText = next.toString()
                                durationEdited = true
                            }
                            .testTag("focus_session_edit_minus_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Remove, contentDescription = "减少 5 分钟")
                        }
                    }

                    OutlinedTextField(
                        value = minsText,
                        onValueChange = { raw ->
                            val filtered = raw.filter(Char::isDigit).take(3)
                            if (filtered != minsText) {
                                minsText = filtered
                                durationEdited = true
                            }
                        },
                        singleLine = true,
                        isError = isMinsOutOfRange,
                        supportingText = if (isMinsOutOfRange) {
                            { Text("请输入 1–600 之间的分钟数") }
                        } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        suffix = { Text("分钟") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("focus_session_edit_minutes_input")
                    )

                    Surface(
                        shape = CircleShape,
                        color = LocalShichengAtmosphere.current.tonalPillBg,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !isSubmitting) {
                                val next = ((parsedMins ?: initialMins) + 5).coerceAtMost(600)
                                minsText = next.toString()
                                durationEdited = true
                            }
                            .testTag("focus_session_edit_plus_btn")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Add, contentDescription = "增加 5 分钟")
                        }
                    }
                }
            }

            // Task binding picker
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "关联任务",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedTaskId == null,
                        onClick = {
                            selectedTaskId = null
                            selectedTaskTitle = null
                        },
                        label = { Text("自由专注") },
                        colors = shichengTonalFilterChipColors(),
                        border = null
                    )
                    if (originalSubtaskId != null && session.taskId != null && originalSubtaskTitle != null) {
                        FilterChip(
                            selected = selectedTaskId == session.taskId,
                            onClick = {
                                selectedTaskId = session.taskId
                                selectedTaskTitle = originalSubtaskTitle
                            },
                            label = {
                                Text(
                                    text = "子任务 · $originalSubtaskTitle",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = shichengTonalFilterChipColors(),
                            border = null
                        )
                    } else if (hasDeletedTaskSnapshot && session.taskId != null) {
                        val snapTitle = session.taskTitleSnapshot.orEmpty()
                        FilterChip(
                            selected = selectedTaskId == session.taskId,
                            onClick = {
                                selectedTaskId = session.taskId
                                selectedTaskTitle = snapTitle
                            },
                            label = {
                                Text(
                                    text = snapTitle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = shichengTonalFilterChipColors(),
                            border = null
                        )
                    }
                    selectableTasks.forEach { task ->
                        val titleLabel = task.title.ifBlank { "(无标题)" }
                        val chipLabel = if (task.status == TaskStatus.DONE) "✓ $titleLabel" else titleLabel
                        FilterChip(
                            selected = selectedTaskId == task.id,
                            onClick = {
                                selectedTaskId = task.id
                                selectedTaskTitle = task.title
                            },
                            label = {
                                Text(
                                    text = chipLabel,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = shichengTonalFilterChipColors(),
                            border = null
                        )
                    }
                }
                if (selectableSubtasks.isNotEmpty()) {
                    Text(
                        text = "或改绑子任务",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        selectableSubtasks.forEach { sub ->
                            val encodedId = FocusGoalFilter.encodeSubtaskFocusId(sub.id)
                            val subTitle = sub.title.ifBlank { "(无标题子任务)" }
                            val chipLabel = if (sub.isDone) "✓ 子任务 · $subTitle" else "子任务 · $subTitle"
                            FilterChip(
                                selected = selectedTaskId == encodedId,
                                onClick = {
                                    selectedTaskId = encodedId
                                    selectedTaskTitle = sub.title
                                },
                                label = {
                                    Text(
                                        text = chipLabel,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = shichengTonalFilterChipColors(),
                                border = null
                            )
                        }
                    }
                }
            }

            // Bottom action buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    enabled = !isSubmitting,
                    onClick = {
                        if (isSubmitting) return@Button
                        isSubmitting = true
                        onDelete(session)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("focus_session_delete_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("删除记录")
                }

                Button(
                    enabled = parsedMins != null && !isSubmitting,
                    onClick = {
                        if (isSubmitting) return@Button
                        val mins = parsedMins ?: return@Button
                        isSubmitting = true
                        val durationChanged = durationEdited && mins != initialMins
                        val newSecs = if (durationChanged) mins * 60 else session.effectiveSeconds
                        val newStartedAt = if (durationChanged) {
                            (session.finishedAt - newSecs * 1000L).coerceAtLeast(0L)
                        } else {
                            session.startedAt
                        }
                        onSave(
                            session.copy(
                                effectiveSeconds = newSecs,
                                startedAt = newStartedAt,
                                taskId = selectedTaskId,
                                taskTitleSnapshot = selectedTaskTitle?.takeIf { it.isNotBlank() }
                            )
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("focus_session_save_btn")
                ) {
                    Text("保存修改", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
