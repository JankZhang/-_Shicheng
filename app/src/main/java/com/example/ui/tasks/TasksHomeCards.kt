package com.example.ui.tasks

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.DateTimeUtil
import com.example.core.DateYmd
import com.example.ui.theme.BrandTeal
import com.example.core.RecurrenceEngine
import com.example.core.TaskScheduleEngine
import com.example.data.local.TaskEntity
import com.example.data.local.TaskPriority
import com.example.data.local.TaskSortOrder
import com.example.data.local.TaskStatus
import com.example.data.repository.ShichengRepository
import com.example.ui.components.AnimatedCheckCircle
import com.example.ui.components.AnimatedProgressRing
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.EditorialSurfaceCard
import com.example.ui.components.TintedIconBadge
import com.example.ui.components.pressScale
import com.example.ui.components.rememberCachedDrawableBitmap
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.MonoNumeralStyle
import com.example.ui.theme.PriorityHighColor
import com.example.ui.theme.PriorityLowColor
import com.example.ui.theme.PriorityMediumColor

@Composable
internal fun TodayEditorialHeroCard(
    todayLabel: String,
    lunarLabel: String,
    completedCount: Int,
    remainingCount: Int,
    progress: Float,
    isActiveTab: Boolean = true,
    onOpenStats: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    var hour by remember { mutableIntStateOf(DateTimeUtil.timeFromMillis(System.currentTimeMillis()).hour) }
    LaunchedEffect(isActiveTab) {
        if (!isActiveTab) return@LaunchedEffect
        while (true) {
            val nowMs = System.currentTimeMillis()
            hour = DateTimeUtil.timeFromMillis(nowMs).hour
            val msUntilNextMinute = (60_000L - (nowMs % 60_000L)).coerceAtLeast(1_000L)
            delay(msUntilNextMinute)
        }
    }
    val greeting = when (hour) {
        in 5..11 -> "晨光正好 · 专注当下"
        in 12..17 -> "午后节律 · 稳步推进"
        else -> "星夜静思 · 从容收尾"
    }

    val atmosphere = com.example.ui.theme.LocalShichengAtmosphere.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale()
            .clickable(onClick = onOpenStats),
        shape = RoundedCornerShape(24.dp),
        color = atmosphere.cardSurface
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            val heroBitmap = rememberCachedDrawableBitmap(R.drawable.img_hero_morning, reqMaxPx = 900)
            if (heroBitmap != null) {
                Image(
                    bitmap = heroBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .alpha(if (isDark) 0.24f else 0.92f)
                )
            }
            // Adaptive horizontal scrim ensuring razor-sharp typography on left while keeping art vibrant on right
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            0.0f to MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.92f else 0.96f),
                            0.62f to MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.78f else 0.80f),
                            1.0f to MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.55f else 0.18f)
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = todayLabel + if (lunarLabel.isNotEmpty()) " · $lunarLabel" else "",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = greeting,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "今日已完成 $completedCount 项",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (remainingCount > 0) {
                            Text(
                                text = "待办 $remainingCount",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Spacer(Modifier.width(12.dp))

                Surface(
                    shape = CircleShape,
                    color = atmosphere.cardSurface.copy(alpha = 0.90f)
                ) {
                    AnimatedProgressRing(
                        progress = progress,
                        strokeWidth = 6.dp,
                        startColor = MaterialTheme.colorScheme.primary,
                        endColor = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(64.dp).padding(5.dp)
                    ) {
                        Text(
                            text = "${(progress * 100).toInt()}%",
                            style = MonoNumeralStyle.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun QuickToolTile(
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    EditorialSurfaceCard(
        onClick = onClick,
        cornerRadius = 16.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TintedIconBadge(
                icon = icon,
                tint = tint,
                size = 36.dp,
                iconSize = 18.dp,
                cornerRadius = 11.dp
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun EditorialFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else com.example.ui.theme.LocalShichengAtmosphere.current.tonalPillBg,
        animationSpec = tween(200),
        label = "pill_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(200),
        label = "pill_fg"
    )

    Surface(
        modifier = modifier
            .pressScale()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = bg
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = fg,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

@Composable
internal fun CompactListPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = tween(180),
        label = "list_pill_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(180),
        label = "list_pill_fg"
    )
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(11.dp),
        color = bg
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = fg,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun TaskRowCard(
    task: TaskEntity,
    today: DateYmd,
    activeSortOrder: TaskSortOrder,
    listName: String,
    sectionName: String?,
    subtaskDone: Int,
    subtaskTotal: Int,
    isManualSort: Boolean,
    canMoveUp: Boolean = false,
    canMoveDown: Boolean = false,
    multiSelectMode: Boolean,
    isSelected: Boolean,
    onToggleComplete: () -> Unit,
    onMoveUp: () -> Unit = {},
    onMoveDown: () -> Unit = {},
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    completedPomodoros: Int = 0,
    estimatedPomodoros: Int = 0,
    postponeCount: Int = 0,
    onOpenProcrastinationDetox: (() -> Unit)? = null,
    isDragging: Boolean = false,
    dragModifier: Modifier = Modifier,
    subtasks: List<com.example.data.local.SubtaskEntity> = emptyList(),
    isSubtasksExpanded: Boolean = false,
    onToggleSubtasksExpanded: (() -> Unit)? = null,
    onToggleSubtaskDone: ((com.example.data.local.SubtaskEntity) -> Unit)? = null,
    onClickSubtask: ((com.example.data.local.SubtaskEntity) -> Unit)? = null,
    onLongClickSubtask: ((com.example.data.local.SubtaskEntity) -> Unit)? = null,
    swipeRightAction: com.example.data.local.SwipeAction = com.example.data.local.SwipeAction.NONE,
    swipeLeftAction: com.example.data.local.SwipeAction = com.example.data.local.SwipeAction.NONE,
    canSwipeSubtask: Boolean = false,
    onSwipeSubtaskAction: ((com.example.data.local.SubtaskEntity, com.example.data.local.SwipeAction) -> Unit)? = null,
    blockingPrereqTitles: List<String> = emptyList(),
    unlocksCount: Int = 0,
    blockingPrereqTitlesBySubtask: Map<Long, List<String>> = emptyMap(),
    unlocksCountBySubtask: Map<Long, Int> = emptyMap()
) {
    val isDone = task.status == TaskStatus.DONE
    val isLocked = !isDone && !task.isNote && blockingPrereqTitles.isNotEmpty()
    val now = remember { System.currentTimeMillis() }
    val isOverdue = !isDone && TaskScheduleEngine.isTaskOverdue(task, today, now)
    val dueLabel = remember(task.dueAt, task.isAllDay, task.status, today) {
        TaskScheduleEngine.formatTaskDueBadge(task, today, now)
    }
    val isDueToday = !isDone && task.dueAt != null && DateTimeUtil.fromMillis(task.dueAt) == today && !isOverdue

    val effPriority = task.effectivePriority()
    val priorityColor = when (effPriority) {
        TaskPriority.HIGH -> PriorityHighColor
        TaskPriority.MEDIUM -> PriorityMediumColor
        TaskPriority.LOW -> PriorityLowColor
        else -> MaterialTheme.colorScheme.outline
    }
    val stripeColor = when {
        isDone -> null
        task.isPinned -> BrandAmber
        effPriority == TaskPriority.HIGH -> PriorityHighColor
        effPriority == TaskPriority.MEDIUM -> PriorityMediumColor
        effPriority == TaskPriority.LOW -> PriorityLowColor
        else -> null
    }
    val contentAlpha by animateFloatAsState(
        targetValue = when {
            isDone -> 0.62f
            isLocked -> 0.74f
            else -> 1f
        },
        animationSpec = tween(220),
        label = "task_done_alpha"
    )

    val atmosphere = com.example.ui.theme.LocalShichengAtmosphere.current
    val pinnedWashColor = if (atmosphere.isDark) Color(0xFFFCD34D) else BrandAmber
    val pinnedTextTint = if (atmosphere.isDark) Color(0xFFFDE68A) else BrandAmber
    EditorialSurfaceCard(
        modifier = dragModifier
            .fillMaxWidth()
            .then(
                if (isManualSort) Modifier.clickable(enabled = !isDragging, onClick = onClick)
                else Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
            )
            .testTag("task_card_${task.id}"),
        containerColor = when {
            isDragging -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.88f)
            isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.68f)
            else -> atmosphere.cardSurface
        },
        accentColor = stripeColor
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (task.isPinned && !isSelected) {
                        Modifier.background(
                            Brush.linearGradient(
                                listOf(
                                    pinnedWashColor.copy(alpha = if (atmosphere.isDark) 0.22f else 0.16f),
                                    Color.Transparent
                                )
                            )
                        )
                    } else Modifier
                )
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (multiSelectMode) {
                Checkbox(checked = isSelected, onCheckedChange = { onClick() })
            } else if (task.isNote) {
                TintedIconBadge(
                    icon = Icons.Default.Description,
                    tint = BrandAmber,
                    size = 36.dp,
                    iconSize = 18.dp,
                    cornerRadius = 11.dp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            } else if (isLocked) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onToggleComplete)
                        .testTag("task_lock_${task.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "已锁定：需先完成前置任务",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            } else {
                AnimatedCheckCircle(
                    checked = isDone,
                    onToggle = onToggleComplete,
                    accentColor = MaterialTheme.colorScheme.secondary,
                    uncheckedBorderColor = priorityColor,
                    modifier = Modifier.testTag("task_check_${task.id}")
                )
            }

            Spacer(Modifier.width(4.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .alpha(contentAlpha)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = task.title.ifBlank { "(无标题)" },
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = if (task.isPinned) FontWeight.SemiBold else FontWeight.Medium,
                            textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (task.isPinned) {
                        Surface(
                            shape = CircleShape,
                            color = pinnedWashColor.copy(alpha = if (atmosphere.isDark) 0.28f else 0.20f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    Icons.Default.PushPin,
                                    contentDescription = "已置顶",
                                    tint = pinnedTextTint,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    "置顶",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = pinnedTextTint
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    dueLabel?.let { label ->
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isOverdue || isDueToday) FontWeight.SemiBold else FontWeight.Normal,
                            color = when {
                                isOverdue -> MaterialTheme.colorScheme.error
                                isDueToday -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    if (!task.recurrenceRule.isNullOrBlank()) {
                        Text(
                            text = "↻ ${RecurrenceEngine.humanSummary(task.recurrenceRule)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (sectionName != null) "$listName / $sectionName" else listName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (subtaskTotal > 0 && (onToggleSubtasksExpanded == null || multiSelectMode)) {
                        Text(
                            text = "$subtaskDone/$subtaskTotal",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
                val showProcrastinationBadge = !isDone && postponeCount >= com.example.core.RetentionAndRitualEngine.PROCRASTINATION_ALERT_THRESHOLD
                val showUnlocksBadge = !isDone && !isLocked && unlocksCount > 0
                if (isLocked || showUnlocksBadge || task.progress > 0 || estimatedPomodoros > 0 || showProcrastinationBadge || task.tagsCsv.isNotBlank()) {
                    Spacer(Modifier.height(5.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isLocked) {
                            val lockLabel = if (blockingPrereqTitles.size == 1) {
                                "🔒 先完成：${blockingPrereqTitles.first().take(10)}"
                            } else {
                                "🔒 需先完成 ${blockingPrereqTitles.size} 项前置"
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f))
                                    .clickable { onToggleComplete() }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                    .testTag("task_prereq_lock_badge_${task.id}")
                            ) {
                                Text(
                                    text = lockLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else if (showUnlocksBadge) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                    .testTag("task_unlocks_badge_${task.id}")
                            ) {
                                Text(
                                    text = "🔓 完成后解锁 ${unlocksCount} 项",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1
                                )
                            }
                        }
                        if (showProcrastinationBadge) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFFD97706).copy(alpha = 0.16f))
                                    .clickable { onOpenProcrastinationDetox?.invoke() }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                    .testTag("task_procrastination_badge_${task.id}")
                            ) {
                                Text(
                                    text = "🐢 已顺延${postponeCount}次",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFB45309)
                                )
                            }
                        }
                        if (estimatedPomodoros > 0) {
                            val reached = completedPomodoros >= estimatedPomodoros
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (reached) BrandTeal.copy(alpha = 0.16f)
                                        else Color(0xFFEA580C).copy(alpha = 0.12f)
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "🍅 $completedPomodoros/$estimatedPomodoros",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (reached) BrandTeal else Color(0xFFEA580C)
                                )
                            }
                        }
                        if (task.progress > 0) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.secondaryContainer)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    "${task.progress}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                        val displayTags = remember(task.tagsCsv) {
                            ShichengRepository.parseTagNames(task.tagsCsv).take(3)
                        }
                        displayTags.forEach { tag ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    "#$tag",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (subtaskTotal > 0 && !multiSelectMode && onToggleSubtasksExpanded != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onToggleSubtasksExpanded() }
                        .testTag("task_subtasks_toggle_${task.id}")
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSubtasksExpanded) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "$subtaskDone/$subtaskTotal",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isSubtasksExpanded) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Icon(
                                imageVector = if (isSubtasksExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = if (isSubtasksExpanded) "折叠子任务" else "展开子任务",
                                tint = if (isSubtasksExpanded) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            if (isManualSort) {
                Icon(
                    imageVector = Icons.Default.DragIndicator,
                    contentDescription = "长按拖动调整顺序",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isDragging) 0.95f else 0.55f),
                    modifier = Modifier.padding(start = 6.dp).size(20.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = isSubtasksExpanded && subtasks.isNotEmpty() && !multiSelectMode,
            enter = expandVertically(tween(200)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )
                subtasks.forEach { sub ->
                    key(sub.id) {
                        val subQColor = when (sub.effectiveQuadrant()) {
                            com.example.data.local.TaskQuadrant.URGENT_IMPORTANT -> com.example.ui.theme.QuadrantUrgentImportant
                            com.example.data.local.TaskQuadrant.IMPORTANT -> com.example.ui.theme.QuadrantImportant
                            com.example.data.local.TaskQuadrant.URGENT -> com.example.ui.theme.QuadrantUrgent
                            com.example.data.local.TaskQuadrant.NORMAL -> com.example.ui.theme.QuadrantNormal
                            else -> MaterialTheme.colorScheme.outline
                        }
                        val subDueLabel = remember(sub.dueAt, sub.isAllDay) {
                            sub.dueAt?.let { DateTimeUtil.formatTaskDue(it, sub.isAllDay) }
                        }
                        val subSwipeEnabled = canSwipeSubtask && !sub.isDone && onSwipeSubtaskAction != null
                        val latestConfirmSubSwipe by rememberUpdatedState<(SwipeToDismissBoxValue) -> Boolean> { dir ->
                            if (!subSwipeEnabled) return@rememberUpdatedState false
                            val action = when (dir) {
                                SwipeToDismissBoxValue.StartToEnd -> swipeRightAction
                                SwipeToDismissBoxValue.EndToStart -> swipeLeftAction
                                else -> com.example.data.local.SwipeAction.NONE
                            }
                            if (action != com.example.data.local.SwipeAction.NONE) {
                                onSwipeSubtaskAction?.invoke(sub, action)
                            }
                            false
                        }
                        val subDismissState = rememberSwipeToDismissBoxState(
                            confirmValueChange = { dir -> latestConfirmSubSwipe(dir) }
                        )
                        SwipeToDismissBox(
                            state = subDismissState,
                            enableDismissFromStartToEnd = subSwipeEnabled && swipeRightAction != com.example.data.local.SwipeAction.NONE,
                            enableDismissFromEndToStart = subSwipeEnabled && swipeLeftAction != com.example.data.local.SwipeAction.NONE,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            backgroundContent = {
                                TaskSwipeActionBackground(
                                    direction = subDismissState.dismissDirection,
                                    rightAction = swipeRightAction,
                                    leftAction = swipeLeftAction
                                )
                            }
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = atmosphere.cardSurface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .combinedClickable(
                                            enabled = onClickSubtask != null || onLongClickSubtask != null,
                                            onClick = { onClickSubtask?.invoke(sub) },
                                            onLongClick = { onLongClickSubtask?.invoke(sub) }
                                        )
                                        .padding(start = 12.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)
                                        .testTag("task_expanded_subtask_${sub.id}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val subBlockingTitles = blockingPrereqTitlesBySubtask[sub.id].orEmpty()
                                    val subLocked = !sub.isDone && subBlockingTitles.isNotEmpty()
                                    val subUnlocks = unlocksCountBySubtask[sub.id] ?: 0
                                    if (subLocked) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f))
                                                .clickable { onToggleSubtaskDone?.invoke(sub) }
                                                .testTag("task_expanded_subtask_lock_${sub.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Lock,
                                                contentDescription = "前置未完成已锁定",
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    } else {
                                        AnimatedCheckCircle(
                                            checked = sub.isDone,
                                            onToggle = { onToggleSubtaskDone?.invoke(sub) },
                                            accentColor = MaterialTheme.colorScheme.secondary,
                                            uncheckedBorderColor = subQColor,
                                            modifier = Modifier.testTag("task_expanded_subtask_check_${sub.id}")
                                        )
                                    }
                                    Spacer(Modifier.width(4.dp))
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .alpha(if (sub.isDone) 0.58f else 1f)
                                    ) {
                                        Text(
                                            text = sub.title.ifBlank { "(无标题子任务)" },
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = FontWeight.Medium,
                                                textDecoration = if (sub.isDone) TextDecoration.LineThrough else TextDecoration.None
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (subLocked) {
                                            val lockLabel = if (subBlockingTitles.size == 1) {
                                                "🔒 先完成：${subBlockingTitles.first().take(12)}"
                                            } else {
                                                "🔒 需先完成 ${subBlockingTitles.size} 项前置"
                                            }
                                            Text(
                                                text = lockLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.secondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        } else if (!sub.isDone && subUnlocks > 0) {
                                            Text(
                                                text = "🔓 完成后解锁 ${subUnlocks} 项",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (subDueLabel != null || sub.progress > 0) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                subDueLabel?.let { lbl ->
                                                    Text(
                                                        text = lbl,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                if (sub.progress > 0) {
                                                    Text(
                                                        text = "${sub.progress}%",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.secondary,
                                                        fontWeight = FontWeight.SemiBold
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
            }
        }
        }
    }
}

@Composable
fun RecurringDeleteScopeDialog(
    title: String,
    onDismiss: () -> Unit,
    onSelectScope: (Int) -> Unit
) {
    var confirmAll by remember { mutableStateOf(false) }
    if (confirmAll) {
        ConfirmDialog(
            title = "删除整个重复序列",
            message = "将永久删除该重复条目的全部过去与未来记录，无法撤销，确定继续？",
            confirmText = "永久删除",
            isDestructive = true,
            onDismiss = { confirmAll = false },
            onConfirm = {
                confirmAll = false
                onSelectScope(2)
            }
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("请选择删除范围：", style = MaterialTheme.typography.bodyMedium)
                androidx.compose.material3.FilledTonalButton(onClick = { onSelectScope(0) }, modifier = Modifier.fillMaxWidth()) {
                    Text("仅此实例（跳过这一次）")
                }
                androidx.compose.material3.FilledTonalButton(onClick = { onSelectScope(1) }, modifier = Modifier.fillMaxWidth()) {
                    Text("此实例及以后（截断后续重复）")
                }
                Button(
                    onClick = { confirmAll = true },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("整个序列（全部删除）")
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
