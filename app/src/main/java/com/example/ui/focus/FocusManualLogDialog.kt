package com.example.ui.focus

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.DateTimeUtil
import com.example.core.FocusGoalFilter
import com.example.data.local.SubtaskEntity
import com.example.data.local.TaskEntity
import com.example.data.local.TaskStatus
import com.example.ui.components.WheelDateTimePickerDialog
import com.example.ui.theme.MonoNumeralStyle
import com.example.ui.theme.shichengTonalFilterChipColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FocusManualLogDialog(
    tasks: List<TaskEntity>,
    subtasks: List<SubtaskEntity> = emptyList(),
    onDismiss: () -> Unit,
    onConfirm: (durationMinutes: Int, taskId: Long?, taskTitle: String?, finishedAtMillis: Long) -> Unit
) {
    val tasksById = remember(tasks) { tasks.associateBy { it.id } }
    val selectableTasks = remember(tasks) {
        val recentTodo = tasks.filter { !it.isNote && it.status == TaskStatus.TODO }
            .sortedByDescending { it.updatedAt }
            .take(18)
        val recentDone = tasks.filter { !it.isNote && it.status == TaskStatus.DONE }
            .sortedByDescending { it.completedAt ?: it.updatedAt }
            .take(10)
        recentTodo + recentDone
    }
    val selectableSubtasks = remember(subtasks, tasksById) {
        subtasks.filter { sub ->
            val parent = tasksById[sub.taskId] ?: return@filter false
            !parent.isNote && (parent.status == TaskStatus.TODO || parent.status == TaskStatus.DONE)
        }
            .sortedWith(compareBy<SubtaskEntity> { it.isDone }.thenByDescending { it.updatedAt })
            .take(14)
    }
    val titleByBindId = remember(selectableTasks, selectableSubtasks) {
        buildMap<Long, String> {
            selectableTasks.forEach { put(it.id, it.title) }
            selectableSubtasks.forEach { put(FocusGoalFilter.encodeSubtaskFocusId(it.id), it.title) }
        }
    }
    var minutesInput by remember { mutableStateOf("25") }
    var selectedTaskId by remember { mutableStateOf<Long?>(null) }
    var customTitle by remember { mutableStateOf("") }
    var finishedAtMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var futureTimeClampedNotice by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }

    val parsedMinutes = minutesInput.trim().toIntOrNull()
    val isMinutesValid = parsedMinutes != null && parsedMinutes in 1..480

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("手动补录专注", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("专注时长（分钟）", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(15, 25, 45, 60, 90).forEach { preset ->
                        FilterChip(
                            selected = parsedMinutes == preset,
                            onClick = { minutesInput = preset.toString() },
                            label = { Text("${preset}分") },
                            border = null,
                            colors = shichengTonalFilterChipColors()
                        )
                    }
                }
                OutlinedTextField(
                    value = minutesInput,
                    onValueChange = { raw -> minutesInput = raw.filter { it.isDigit() }.take(3) },
                    label = { Text("自定义时长（1–480 分钟）") },
                    singleLine = true,
                    isError = minutesInput.isNotEmpty() && !isMinutesValid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("manual_focus_minutes_input")
                )

                Text("结束时刻", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showTimePicker = true }
                        .testTag("manual_focus_time_btn")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Text("完成时间", style = MaterialTheme.typography.bodySmall)
                        }
                        Text(
                            DateTimeUtil.formatFullDateTime(finishedAtMillis),
                            style = MonoNumeralStyle.copy(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                        )
                    }
                }
                if (futureTimeClampedNotice) {
                    Text(
                        text = "补录完成时间不能晚于当前时刻，已自动调整为现在。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Text("关联任务或专注内容（可选）", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                if (selectableTasks.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedTaskId == null,
                            onClick = { selectedTaskId = null },
                            label = { Text("不绑定任务") },
                            border = null,
                            colors = shichengTonalFilterChipColors()
                        )
                        selectableTasks.forEach { t ->
                            val chipLabel = if (t.status == TaskStatus.DONE) "✓ ${t.title}" else t.title
                            FilterChip(
                                selected = selectedTaskId == t.id,
                                onClick = {
                                    selectedTaskId = t.id
                                    customTitle = t.title
                                },
                                label = { Text(chipLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                border = null,
                                colors = shichengTonalFilterChipColors()
                            )
                        }
                    }
                }
                if (selectableSubtasks.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        selectableSubtasks.forEach { sub ->
                            val encodedId = FocusGoalFilter.encodeSubtaskFocusId(sub.id)
                            val chipLabel = if (sub.isDone) "✓ 子任务 · ${sub.title}" else "子任务 · ${sub.title}"
                            FilterChip(
                                selected = selectedTaskId == encodedId,
                                onClick = {
                                    selectedTaskId = encodedId
                                    customTitle = sub.title
                                },
                                label = { Text(chipLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                border = null,
                                colors = shichengTonalFilterChipColors()
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = customTitle,
                    onValueChange = {
                        customTitle = it
                        if (selectedTaskId != null) {
                            val linkedTitle = titleByBindId[selectedTaskId]
                            if (linkedTitle != it) selectedTaskId = null
                        }
                    },
                    label = { Text("专注主题（如：阅读、复盘）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("manual_focus_title_input")
                )
                Spacer(Modifier.height(2.dp))
            }
        },
        confirmButton = {
            Button(
                enabled = isMinutesValid && !isSubmitting,
                onClick = {
                    if (isSubmitting) return@Button
                    val mins = parsedMinutes ?: return@Button
                    isSubmitting = true
                    val linkedTitle = selectedTaskId?.let { titleByBindId[it] }
                    val finalTitle = customTitle.trim().takeIf { it.isNotEmpty() } ?: linkedTitle
                    val safeFinishedAt = finishedAtMillis.coerceAtMost(System.currentTimeMillis())
                    onConfirm(mins, selectedTaskId, finalTitle, safeFinishedAt)
                },
                modifier = Modifier.testTag("manual_focus_confirm_btn")
            ) {
                Text("保存补录")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )

    if (showTimePicker) {
        WheelDateTimePickerDialog(
            title = "选择专注完成时间",
            initialMillis = finishedAtMillis,
            isAllDay = false,
            showAllDayToggle = false,
            onDismiss = { showTimePicker = false },
            onConfirm = { millis, _ ->
                val nowMs = System.currentTimeMillis()
                if (millis > nowMs) {
                    finishedAtMillis = nowMs
                    futureTimeClampedNotice = true
                } else {
                    finishedAtMillis = millis
                    futureTimeClampedNotice = false
                }
                showTimePicker = false
            }
        )
    }
}
