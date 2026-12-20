package com.example.ui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.HabitEntity
import com.example.ui.components.EditorialSurfaceCard
import com.example.ui.theme.TonalPillChip

enum class UnifiedArchiveScope(val label: String) {
    ALL("全部"),
    TASKS("任务"),
    HABITS("习惯")
}

enum class UnifiedTrashScope(val label: String) {
    ALL("全部"),
    TASKS("任务"),
    EVENTS("日程"),
    HABITS("习惯"),
    COUNTDOWNS("倒计时"),
    COURSES("课程")
}

@Composable
internal fun UnifiedArchiveScopeBar(
    selected: UnifiedArchiveScope,
    taskCount: Int,
    habitCount: Int,
    onSelect: (UnifiedArchiveScope) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        UnifiedArchiveScope.entries.forEach { scope ->
            val count = when (scope) {
                UnifiedArchiveScope.ALL -> taskCount + habitCount
                UnifiedArchiveScope.TASKS -> taskCount
                UnifiedArchiveScope.HABITS -> habitCount
            }
            val label = if (count > 0) "${scope.label} ($count)" else scope.label
            TonalPillChip(
                label = label,
                selected = selected == scope,
                onClick = { onSelect(scope) },
                modifier = Modifier.testTag("archive_scope_${scope.name.lowercase()}")
            )
        }
    }
}

@Composable
internal fun UnifiedTrashScopeBar(
    selected: UnifiedTrashScope,
    taskCount: Int,
    eventCount: Int,
    habitCount: Int,
    countdownCount: Int,
    courseCount: Int,
    onSelect: (UnifiedTrashScope) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val total = taskCount + eventCount + habitCount + countdownCount + courseCount
        UnifiedTrashScope.entries.forEach { scope ->
            val count = when (scope) {
                UnifiedTrashScope.ALL -> total
                UnifiedTrashScope.TASKS -> taskCount
                UnifiedTrashScope.EVENTS -> eventCount
                UnifiedTrashScope.HABITS -> habitCount
                UnifiedTrashScope.COUNTDOWNS -> countdownCount
                UnifiedTrashScope.COURSES -> courseCount
            }
            val label = if (count > 0) "${scope.label} ($count)" else scope.label
            TonalPillChip(
                label = label,
                selected = selected == scope,
                onClick = { onSelect(scope) },
                modifier = Modifier.testTag("trash_scope_${scope.name.lowercase()}")
            )
        }
    }
}

@Composable
internal fun ArchivedHabitRowCard(
    habit: HabitEntity,
    onClick: () -> Unit,
    onUnarchive: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = Color(habit.colorArgb)
    EditorialSurfaceCard(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("archived_habit_card_${habit.id}"),
        accentColor = accent
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Text(habit.icon, style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = habit.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (habit.isNumeric) "已归档习惯 · 每日目标 ${habit.targetValue}${habit.unit}" else "已归档习惯 · 每日打卡",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = onUnarchive,
                modifier = Modifier.testTag("unarchive_habit_${habit.id}")
            ) {
                Icon(Icons.Default.Unarchive, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("恢复")
            }
        }
    }
}
