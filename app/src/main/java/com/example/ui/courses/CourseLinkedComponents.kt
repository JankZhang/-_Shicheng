package com.example.ui.courses

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.CourseGroup
import com.example.core.CourseScheduleEngine
import com.example.core.DateTimeUtil
import com.example.data.local.CourseEntity
import com.example.ui.components.ColorDotPickerRow
import com.example.ui.components.EditorialSurfaceCard
import com.example.ui.components.TintedIconBadge
import com.example.ui.theme.LocalShichengAtmosphere
import com.example.ui.theme.PresetCourseColors
import com.example.ui.theme.shichengTonalFilterChipColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CourseWeeksSelectorCard(
    selectedWeeks: Set<Int>,
    onWeeksChange: (Set<Int>) -> Unit,
    modifier: Modifier = Modifier
) {
    val atmosphere = LocalShichengAtmosphere.current
    val haptic = LocalHapticFeedback.current
    var showExtendedWeeks by remember { mutableStateOf(selectedWeeks.any { it > 20 }) }
    LaunchedEffect(selectedWeeks) {
        if (selectedWeeks.any { it > 20 }) showExtendedWeeks = true
    }

    val totalWeeksShown = if (showExtendedWeeks) CourseScheduleEngine.MAX_WEEKS else 20
    var gridSize by remember { mutableStateOf(IntSize.Zero) }
    var dragAnchorWeek by remember { mutableStateOf<Int?>(null) }
    var dragCurrentWeek by remember { mutableStateOf<Int?>(null) }
    var dragAddMode by remember { mutableStateOf(true) }

    val latestSelected by rememberUpdatedState(selectedWeeks)
    val latestOnWeeksChange by rememberUpdatedState(onWeeksChange)
    val latestTotalWeeks by rememberUpdatedState(totalWeeksShown)

    fun weekAtOffset(offset: Offset): Int? {
        if (gridSize.width <= 0 || gridSize.height <= 0) return null
        val cols = 5
        val rowsCount = (latestTotalWeeks + cols - 1) / cols
        val col = ((offset.x / gridSize.width.toFloat()) * cols).toInt().coerceIn(0, cols - 1)
        val row = ((offset.y / gridSize.height.toFloat()) * rowsCount).toInt().coerceIn(0, rowsCount - 1)
        val week = row * cols + col + 1
        return if (week in 1..latestTotalWeeks) week else null
    }

    val activeDragRange = remember(dragAnchorWeek, dragCurrentWeek) {
        val a = dragAnchorWeek
        val b = dragCurrentWeek
        if (a != null && b != null) minOf(a, b)..maxOf(a, b) else null
    }

    val previewSelectedWeeks = remember(selectedWeeks, activeDragRange, dragAddMode) {
        if (activeDragRange == null) selectedWeeks
        else if (dragAddMode) selectedWeeks + activeDragRange.toSet()
        else selectedWeeks - activeDragRange.toSet()
    }

    val summaryText = remember(previewSelectedWeeks) {
        if (previewSelectedWeeks.isEmpty()) "请至少选择 1 个上课周次"
        else "已选 ${previewSelectedWeeks.size} 周 · ${CourseScheduleEngine.formatWeeksSummary(previewSelectedWeeks)}"
    }

    EditorialSurfaceCard(cornerRadius = 18.dp, modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "上课周次（点按或长按拖动连选）",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (previewSelectedWeeks.isEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }

            // Quick preset buttons (all operate across full visible week range 1..totalWeeksShown)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QuickWeekPresetChip(label = "全选", testTag = "week_preset_all") {
                    onWeeksChange((1..totalWeeksShown).toSet())
                }
                QuickWeekPresetChip(label = "单周", testTag = "week_preset_odd") {
                    onWeeksChange((1..totalWeeksShown).filter { it % 2 == 1 }.toSet())
                }
                QuickWeekPresetChip(label = "双周", testTag = "week_preset_even") {
                    onWeeksChange((1..totalWeeksShown).filter { it % 2 == 0 }.toSet())
                }
                QuickWeekPresetChip(label = "反选", testTag = "week_preset_invert") {
                    val universe = (1..totalWeeksShown).toSet()
                    onWeeksChange(universe - selectedWeeks)
                }
                QuickWeekPresetChip(label = "清空", testTag = "week_preset_clear") {
                    onWeeksChange(emptySet())
                }
            }

            AnimatedVisibility(visible = activeDragRange != null) {
                activeDragRange?.let { range ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (dragAddMode) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                        } else {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (dragAddMode) {
                                "正在连选：第 ${range.first}–${range.last} 周（松手生效）"
                            } else {
                                "正在取消：第 ${range.first}–${range.last} 周（松手生效）"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (dragAddMode) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onErrorContainer
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // 5-column interactive grid with tap toggle + long-press drag range select/deselect
            val rows = (1..totalWeeksShown).chunked(5)
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { gridSize = it }
                    .pointerInput(Unit) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { startOffset ->
                                val w = weekAtOffset(startOffset) ?: return@detectDragGesturesAfterLongPress
                                dragAddMode = w !in latestSelected
                                dragAnchorWeek = w
                                dragCurrentWeek = w
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val w = weekAtOffset(change.position) ?: return@detectDragGesturesAfterLongPress
                                if (w != dragCurrentWeek) {
                                    dragCurrentWeek = w
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            onDragEnd = {
                                val a = dragAnchorWeek
                                val b = dragCurrentWeek
                                if (a != null && b != null) {
                                    val range = (minOf(a, b)..maxOf(a, b)).toSet()
                                    val next = if (dragAddMode) latestSelected + range else latestSelected - range
                                    latestOnWeeksChange(next)
                                }
                                dragAnchorWeek = null
                                dragCurrentWeek = null
                            },
                            onDragCancel = {
                                dragAnchorWeek = null
                                dragCurrentWeek = null
                            }
                        )
                    }
                    .testTag("course_weeks_drag_grid")
            ) {
                rows.forEach { rowWeeks ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowWeeks.forEach { w ->
                            val isSelected = w in previewSelectedWeeks
                            val inDragRange = activeDragRange != null && w in activeDragRange
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    atmosphere.tonalPillBg.copy(alpha = 0.72f)
                                },
                                border = when {
                                    inDragRange -> BorderStroke(
                                        1.6.dp,
                                        if (dragAddMode) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
                                    )
                                    isSelected -> null
                                    else -> BorderStroke(
                                        0.75.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        val next = if (w in selectedWeeks) selectedWeeks - w else selectedWeeks + w
                                        onWeeksChange(next)
                                    }
                                    .testTag("course_week_cell_$w")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "$w",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                        repeat(5 - rowWeeks.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "轻点单选 · 长按后拖动连选/取消",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = { showExtendedWeeks = !showExtendedWeeks },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.testTag("course_weeks_toggle_extended")
                ) {
                    Text(
                        text = if (showExtendedWeeks) "收起 21–30 周" else "展开 21–30 周",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickWeekPresetChip(
    label: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
        modifier = Modifier.testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CourseGroupParentCard(
    group: CourseGroup,
    onEditSession: (CourseEntity) -> Unit,
    onLongPressSession: (CourseEntity) -> Unit,
    onAddLinkedSession: (CourseEntity) -> Unit,
    onManageGroup: (CourseGroup) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val accent = Color(group.colorArgb)
    var expanded by remember(group.groupKey) { mutableStateOf(true) }

    EditorialSurfaceCard(
        accentColor = accent,
        modifier = modifier
            .fillMaxWidth()
            .testTag("course_group_card_${group.groupKey}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Parent course header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        if (group.sessionCount > 1) expanded = !expanded
                        else onEditSession(group.sessions.first())
                    }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TintedIconBadge(
                    icon = Icons.Default.School,
                    tint = accent,
                    size = 40.dp,
                    iconSize = 20.dp,
                    cornerRadius = 12.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = group.displayTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = accent.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "${group.sessionCount}个时段",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                fontWeight = FontWeight.SemiBold,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    val metaParts = buildList {
                        if (group.distinctTeachers.isNotEmpty()) add(group.distinctTeachers.joinToString("/"))
                        add(CourseScheduleEngine.formatWeeksSummary(group.allActiveWeeks))
                    }
                    Text(
                        text = metaParts.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { onManageGroup(group) },
                    modifier = Modifier.testTag("course_group_manage_${group.name}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "统一管理课程",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (group.sessionCount > 1) {
                    IconButton(
                        onClick = { expanded = !expanded }
                    ) {
                        Icon(
                            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (expanded) "收起子时段" else "展开子时段",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Subtask-like linked child schedule sessions
            AnimatedVisibility(visible = expanded || group.sessionCount == 1) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    group.sessions.forEachIndexed { idx, session ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .combinedClickable(
                                    onClick = { onEditSession(session) },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onLongPressSession(session)
                                    }
                                )
                                .testTag("course_child_session_${session.id}")
                        ) {
                            val sessionAccent = Color(session.colorArgb)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(28.dp)
                                        .clip(CircleShape)
                                        .background(sessionAccent.copy(alpha = 0.85f))
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        val sessionTitlePrefix = if (group.distinctNames.size > 1) {
                                            "${session.name.trim()} · "
                                        } else {
                                            "时段${idx + 1} · "
                                        }
                                        Text(
                                            text = "$sessionTitlePrefix${DateTimeUtil.weekdayFullCn(session.dayOfWeek)} 第${session.startPeriod}-${session.endPeriod}节",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (session.location.isNotBlank()) {
                                            Text(
                                                text = "@${session.location}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = sessionAccent,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    val detailParts = buildList {
                                        add(CourseScheduleEngine.formatWeeksSummary(session))
                                        if (session.teacher.isNotBlank() && session.teacher.trim() != group.primaryTeacher.trim()) {
                                            add(session.teacher.trim())
                                        }
                                    }
                                    Text(
                                        text = detailParts.joinToString(" · "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = "编辑该时段",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { onAddLinkedSession(group.sessions.first()) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("course_group_add_slot_${group.name}")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("添加关联时段", style = MaterialTheme.typography.labelMedium)
                        }
                        if (group.sessionCount > 1) {
                            TextButton(
                                onClick = { onManageGroup(group) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("统一修改", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LinkedSiblingSessionsCard(
    courseName: String,
    siblings: List<CourseEntity>,
    syncSharedFields: Boolean,
    onToggleSyncShared: (Boolean) -> Unit,
    onSelectSibling: ((CourseEntity) -> Unit)? = null,
    onUnlink: (() -> Unit)? = null,
    readOnly: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (siblings.isEmpty()) return
    EditorialSurfaceCard(
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f),
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
        cornerRadius = 16.dp,
        modifier = modifier.fillMaxWidth().testTag("course_linked_siblings_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountTree,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = "已关联本学期课程（另有 ${siblings.size} 个时段）",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (onUnlink != null && !readOnly) {
                    TextButton(
                        onClick = onUnlink,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.testTag("course_unlink_group_btn")
                    ) {
                        Text("解除关联", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                siblings.forEach { sib ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (onSelectSibling != null) {
                                    Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onSelectSibling(sib) }
                                } else Modifier
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(24.dp)
                                    .clip(CircleShape)
                                    .background(Color(sib.colorArgb))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                val titlePrefix = if (sib.name.trim() != courseName.trim()) "${sib.name.trim()} · " else ""
                                Text(
                                    text = "$titlePrefix${DateTimeUtil.weekdayFullCn(sib.dayOfWeek)} 第${sib.startPeriod}-${sib.endPeriod}节" +
                                        if (sib.location.isNotBlank()) " · ${sib.location}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = CourseScheduleEngine.formatWeeksSummary(sib),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (onSelectSibling != null) {
                                Text(
                                    text = "切换编辑",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "同步教师与提醒到全部关联时段",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "课程名称、颜色、地点和周次各自独立（支持不同名关联）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    enabled = !readOnly,
                    checked = syncSharedFields,
                    onCheckedChange = { if (!readOnly) onToggleSyncShared(it) },
                    modifier = Modifier.testTag("course_sync_siblings_switch")
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CourseGroupManageSheet(
    group: CourseGroup,
    onDismiss: () -> Unit,
    onSaveShared: (
        groupKey: String,
        newName: String?,
        applyNameToAll: Boolean,
        newTeacher: String,
        newColor: Long?,
        newReminder: Int
    ) -> Unit,
    onAddLinkedSession: (CourseEntity) -> Unit,
    onEditSession: (CourseEntity) -> Unit,
    onTrashWholeGroup: (String) -> Unit
) {
    val hasDistinctNames = group.distinctNames.size > 1
    val hasDistinctColors = remember(group.sessions) { group.sessions.map { it.colorArgb }.distinct().size > 1 }
    var name by remember(group.groupKey) { mutableStateOf(group.name) }
    var applyNameToAll by remember(group.groupKey) { mutableStateOf(!hasDistinctNames) }
    var teacher by remember(group.groupKey) { mutableStateOf(group.primaryTeacher) }
    var colorArgb by remember(group.groupKey) { mutableLongStateOf(group.colorArgb) }
    var applyColorToAll by remember(group.groupKey) { mutableStateOf(!hasDistinctColors) }
    var reminderMinutes by remember(group.groupKey) { mutableIntStateOf(group.reminderMinutes) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TintedIconBadge(
                    icon = Icons.Default.AccountTree,
                    tint = Color(colorArgb),
                    size = 40.dp,
                    iconSize = 20.dp,
                    cornerRadius = 12.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "关联课程管理 · ${group.displayTitle}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "共 ${group.sessionCount} 个关联上课时段，可按需批量同步共享信息",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (hasDistinctNames) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("统一修改全部时段名称", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        Text(
                            "关闭则保留各时段独立课名（${group.distinctNames.joinToString("、")}）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = applyNameToAll, onCheckedChange = { applyNameToAll = it })
                }
            }
            if (applyNameToAll) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("课程名称（同步全部时段）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            OutlinedTextField(
                value = teacher,
                onValueChange = { teacher = it },
                label = { Text("任课教师（同步全部时段）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text("课前提醒", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(-1 to "不提醒", 0 to "准时", 5 to "提前5分", 15 to "提前15分", 30 to "提前30分").forEach { (m, l) ->
                    FilterChip(
                        selected = reminderMinutes == m,
                        onClick = { reminderMinutes = m },
                        label = { Text(l) },
                        border = null,
                        colors = shichengTonalFilterChipColors()
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("统一全部时段颜色", style = MaterialTheme.typography.labelLarge)
                    if (!applyColorToAll) {
                        Text(
                            "保持各时段独立颜色不变",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(checked = applyColorToAll, onCheckedChange = { applyColorToAll = it })
            }
            if (applyColorToAll) {
                PresetCourseColors.chunked(6).forEach { rowColors ->
                    ColorDotPickerRow(
                        colors = rowColors,
                        selectedColor = colorArgb,
                        onSelect = { c -> c?.let { colorArgb = it } }
                    )
                }
            }

            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (!applyNameToAll || trimmed.isNotEmpty()) {
                        onSaveShared(
                            group.groupKey,
                            trimmed.takeIf { applyNameToAll },
                            applyNameToAll,
                            teacher.trim(),
                            colorArgb.takeIf { applyColorToAll },
                            reminderMinutes
                        )
                    }
                },
                enabled = !applyNameToAll || name.trim().isNotEmpty(),
                modifier = Modifier.fillMaxWidth().testTag("course_group_save_shared_btn")
            ) {
                Text("同步保存至全部 ${group.sessionCount} 个时段")
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "关联子时段 (${group.sessionCount})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(onClick = {
                    onDismiss()
                    onAddLinkedSession(group.sessions.first())
                }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("新增时段")
                }
            }

            group.sessions.forEachIndexed { idx, s ->
                ListItem(
                    headlineContent = {
                        val prefix = if (hasDistinctNames) "${s.name.trim()} · " else "时段${idx + 1} · "
                        Text(
                            "$prefix${DateTimeUtil.weekdayFullCn(s.dayOfWeek)} 第${s.startPeriod}-${s.endPeriod}节",
                            fontWeight = FontWeight.Medium
                        )
                    },
                    supportingContent = {
                        Text(
                            buildString {
                                append(CourseScheduleEngine.formatWeeksSummary(s))
                                if (s.location.isNotBlank()) append(" · ${s.location}")
                            }
                        )
                    },
                    leadingContent = {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(s.colorArgb))
                        )
                    },
                    trailingContent = {
                        Icon(Icons.Default.Edit, contentDescription = "编辑", modifier = Modifier.size(18.dp))
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onDismiss()
                            onEditSession(s)
                        }
                )
            }

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onTrashWholeGroup(group.groupKey)
                },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth().testTag("course_group_trash_all_btn")
            ) {
                Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("删除整组关联课程（全部 ${group.sessionCount} 个时段）")
            }

            Spacer(Modifier.height(10.dp))
        }
    }
}
