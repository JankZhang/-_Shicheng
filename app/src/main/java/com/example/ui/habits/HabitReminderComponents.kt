package com.example.ui.habits

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.HabitStatsEngine
import com.example.core.TimeHm
import com.example.data.local.HabitEntity
import com.example.data.local.HabitFreezeEntity
import com.example.system.HabitReminderWorkManager
import com.example.ui.components.EditorialSurfaceCard
import com.example.ui.components.WheelTimePickerDialog
import com.example.ui.theme.MonoNumeralStyle

val HABIT_REMINDER_PRESETS = listOf("07:30", "08:30", "12:30", "18:00", "20:00", "21:30", "22:30")

/**
 * Interactive Multi-Time Daily Reminder configuration card rendered on HabitDetailScreen.
 * Supports enabling/disabling daily reminders, adding/editing/removing multiple daily HH:mm times
 * via unified WheelTimePickerDialog or quick multi-select presets, runtime POST_NOTIFICATIONS flow,
 * and live next-fire preview.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HabitDetailReminderCard(
    habit: HabitEntity,
    freezes: List<HabitFreezeEntity>,
    isTodayChecked: Boolean,
    isTodaySkipped: Boolean = false,
    notificationsGranted: Boolean,
    accent: Color,
    onRefreshPermissions: () -> Unit,
    onUpdateReminder: (String?) -> Unit,
    onPermissionDenied: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTimes = remember(habit.reminderTimeHm) {
        HabitReminderWorkManager.parseReminderTimes(habit.reminderTimeHm)
    }
    val isEnabled = activeTimes.isNotEmpty()
    val displayTimes = remember(habit.reminderTimeHm) {
        HabitReminderWorkManager.formatReminderDisplay(habit.reminderTimeHm)
    }
    var lastChosenCsv by remember(habit.id) {
        mutableStateOf(
            HabitReminderWorkManager.normalizeReminderCsv(habit.reminderTimeHm)
                ?: HabitReminderWorkManager.DEFAULT_REMINDER_HM
        )
    }
    LaunchedEffect(habit.reminderTimeHm) {
        val norm = HabitReminderWorkManager.normalizeReminderCsv(habit.reminderTimeHm)
        if (!norm.isNullOrBlank()) {
            lastChosenCsv = norm
        }
    }

    var showAddPicker by remember { mutableStateOf(false) }
    var editingTime by remember { mutableStateOf<TimeHm?>(null) }
    var pendingEnableAfterPermission by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onRefreshPermissions()
        if (granted) {
            if (pendingEnableAfterPermission) {
                pendingEnableAfterPermission = false
                onUpdateReminder(lastChosenCsv)
            }
        } else {
            pendingEnableAfterPermission = false
            onPermissionDenied()
        }
    }

    fun applyTimes(nextTimes: List<TimeHm>) {
        val csv = HabitReminderWorkManager.formatReminderTimesCsv(nextTimes)
        if (!csv.isNullOrBlank()) {
            lastChosenCsv = csv
        }
        onUpdateReminder(csv)
    }

    val nextTriggerMillis = remember(habit, freezes, isTodayChecked, isTodaySkipped) {
        if (!isEnabled) null
        else HabitReminderWorkManager.computeNextTriggerMillis(
            habit = habit,
            freezes = freezes,
            nowMillis = System.currentTimeMillis(),
            skipToday = isTodayChecked || isTodaySkipped
        )
    }

    val scheduleScopeLabel = remember(habit.repeatDaysCsv) {
        val days = HabitStatsEngine.scheduledWeekdays(habit)
        if (days.size == 7) "每天" else "按打卡日"
    }

    EditorialSurfaceCard(
        modifier = modifier.fillMaxWidth(),
        borderColor = if (isEnabled) accent.copy(alpha = 0.38f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.78f),
        cornerRadius = 20.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(
                            if (isEnabled) accent.copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isEnabled) Icons.Default.NotificationsActive else Icons.Default.NotificationsNone,
                        contentDescription = null,
                        tint = if (isEnabled) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (activeTimes.size > 1) "每日定时提醒（${activeTimes.size} 个时刻）" else "每日定时提醒",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(2.dp))
                    val subtitle = when {
                        !isEnabled -> "支持设置多个提醒时刻，静音模式下也会振动提醒"
                        habit.isArchived -> "习惯已归档，恢复后将自动生效"
                        nextTriggerMillis != null -> {
                            val nextText = HabitReminderWorkManager.formatNextTriggerSummary(nextTriggerMillis)
                            when {
                                isTodayChecked -> "今日已完成 · $nextText"
                                isTodaySkipped -> "今日已跳过 · $nextText"
                                else -> "$scheduleScopeLabel $displayTimes · $nextText"
                            }
                        }
                        else -> "$scheduleScopeLabel $displayTimes 提醒"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isEnabled) accent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Switch(
                    checked = isEnabled,
                    onCheckedChange = { wantEnable ->
                        if (wantEnable) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsGranted) {
                                pendingEnableAfterPermission = true
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onUpdateReminder(lastChosenCsv)
                            }
                        } else {
                            onUpdateReminder(null)
                        }
                    },
                    modifier = Modifier.testTag("habit_detail_reminder_switch")
                )
            }

            AnimatedVisibility(
                visible = isEnabled,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HabitMultiReminderTimesFlow(
                        times = activeTimes,
                        accent = accent,
                        onEditTime = { editingTime = it },
                        onRemoveTime = { target ->
                            applyTimes(activeTimes.filterNot { it.totalMinutes() == target.totalMinutes() })
                        },
                        onAddClick = { showAddPicker = true },
                        addButtonTag = "habit_detail_add_reminder_btn"
                    )

                    Text(
                        text = "快捷多选常用时刻",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HABIT_REMINDER_PRESETS.forEach { preset ->
                            val presetTime = TimeHm.parse(preset) ?: return@forEach
                            val selected = activeTimes.any { it.totalMinutes() == presetTime.totalMinutes() }
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val updated = if (selected) {
                                        activeTimes.filterNot { it.totalMinutes() == presetTime.totalMinutes() }
                                    } else {
                                        activeTimes + presetTime
                                    }
                                    applyTimes(updated)
                                },
                                border = null,
                                colors = com.example.ui.theme.shichengTonalFilterChipColors(),
                                label = {
                                    Text(
                                        preset,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                },
                                modifier = Modifier.testTag("habit_reminder_preset_$preset")
                            )
                        }
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsGranted) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.NotificationsOff,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "系统通知权限未开启，提醒将无法弹出",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                                TextButton(
                                    onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Text("去开启", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddPicker) {
        val defaultInit = activeTimes.lastOrNull()?.let {
            TimeHm((it.hour + 2) % 24, it.minute)
        } ?: TimeHm(20, 0)
        WheelTimePickerDialog(
            title = "添加每日提醒时刻",
            initialTime = defaultInit,
            onDismiss = { showAddPicker = false },
            onConfirm = { picked ->
                showAddPicker = false
                applyTimes(activeTimes + picked)
            }
        )
    }

    editingTime?.let { oldTime ->
        WheelTimePickerDialog(
            title = "修改提醒时刻",
            initialTime = oldTime,
            onDismiss = { editingTime = null },
            onConfirm = { picked ->
                editingTime = null
                val updated = activeTimes.filterNot { it.totalMinutes() == oldTime.totalMinutes() } + picked
                applyTimes(updated)
            }
        )
    }
}

/**
 * Reusable flow of removable/editable daily reminder time pills + "+ 添加时刻" button,
 * shared by HabitDetailReminderCard and HabitEditorScreen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HabitMultiReminderTimesFlow(
    times: List<TimeHm>,
    accent: Color,
    onEditTime: (TimeHm) -> Unit,
    onRemoveTime: (TimeHm) -> Unit,
    onAddClick: () -> Unit,
    addButtonTag: String,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        times.forEach { t ->
            val hm = t.toHmString()
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = accent.copy(alpha = 0.14f),
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onEditTime(t) }
                    .testTag("habit_reminder_chip_$hm")
            ) {
                Row(
                    modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = hm,
                        style = MonoNumeralStyle.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    )
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onRemoveTime(t) }
                            .testTag("habit_reminder_remove_$hm"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "移除 $hm 提醒",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        if (times.size < HabitReminderWorkManager.MAX_DAILY_REMINDERS) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onAddClick)
                    .testTag(addButtonTag)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "添加每日提醒时刻",
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "添加时刻",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = accent
                    )
                }
            }
        }
    }
}

/**
 * Unified vertical-wheel time picker dialog for daily habit reminder selection (24-hour).
 */
@Composable
fun HabitReminderTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit
) {
    WheelTimePickerDialog(
        title = "选择每日提醒时间",
        initialTime = TimeHm(initialHour.coerceIn(0, 23), initialMinute.coerceIn(0, 59)),
        onDismiss = onDismiss,
        onConfirm = { picked -> onConfirm(picked.hour, picked.minute) }
    )
}
