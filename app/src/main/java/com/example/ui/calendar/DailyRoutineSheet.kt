package com.example.ui.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.DinnerDining
import androidx.compose.material.icons.filled.FreeBreakfast
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.DailyRoutineConfig
import com.example.core.DailyRoutineSlot
import com.example.core.RoutineSlotKind
import com.example.core.TimeHm
import com.example.ui.components.WheelTimePickerDialog
import com.example.ui.theme.LocalShichengAtmosphere

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyRoutineSheet(
    config: DailyRoutineConfig,
    onUpdateConfig: (DailyRoutineConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val atmosphere = LocalShichengAtmosphere.current
    var editingTarget by remember { mutableStateOf<Pair<RoutineSlotKind, Boolean>?>(null) } // (kind, isStart)
    var timeValidationError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "固定作息时段",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "仅在「日视图」背景展示并自动避开排程，不会在「日程」列表中重复显示",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            timeValidationError?.let { err ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth().testTag("routine_time_validation_error")
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val enabledCount = config.enabledCount()
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                ) {
                    Text(
                        text = "已启用 $enabledCount / ${RoutineSlotKind.entries.size}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = {
                        val allOn = DailyRoutineConfig(
                            RoutineSlotKind.entries.map { k -> config.slotOf(k).copy(enabled = true) }
                        )
                        onUpdateConfig(allOn)
                    },
                    modifier = Modifier.testTag("routine_enable_all_btn")
                ) { Text("全部开启") }
                TextButton(
                    onClick = {
                        val allOff = DailyRoutineConfig(
                            RoutineSlotKind.entries.map { k -> config.slotOf(k).copy(enabled = false) }
                        )
                        onUpdateConfig(allOff)
                    },
                    modifier = Modifier.testTag("routine_disable_all_btn")
                ) { Text("全部关闭") }
            }

            RoutineSlotKind.entries.forEach { kind ->
                val slot = config.slotOf(kind)
                val accent = Color(kind.colorArgb)
                val icon: ImageVector = when (kind) {
                    RoutineSlotKind.BREAKFAST -> Icons.Default.FreeBreakfast
                    RoutineSlotKind.LUNCH -> Icons.Default.Restaurant
                    RoutineSlotKind.DINNER -> Icons.Default.DinnerDining
                    RoutineSlotKind.SLEEP -> Icons.Default.Bedtime
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (slot.enabled) {
                        accent.copy(alpha = if (atmosphere.isDark) 0.14f else 0.08f)
                    } else {
                        atmosphere.cardSurface
                    },
                    border = BorderStroke(
                        1.dp,
                        if (slot.enabled) accent.copy(alpha = 0.32f)
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("routine_card_${kind.id}")
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(11.dp),
                                color = accent.copy(alpha = if (slot.enabled) 0.22f else 0.12f),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = kind.label,
                                        tint = accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = kind.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (slot.isCrossMidnight) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = accent.copy(alpha = 0.18f)
                                        ) {
                                            Text(
                                                text = "跨天",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = accent,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = slot.formattedRange(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = slot.enabled,
                                onCheckedChange = { checked ->
                                    onUpdateConfig(config.withUpdated(slot.copy(enabled = checked)))
                                },
                                modifier = Modifier.testTag("routine_switch_${kind.id}")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RoutineTimePill(
                                label = "开始 ${DailyRoutineSlot.formatMinute(slot.startMinute)}",
                                accent = accent,
                                enabled = slot.enabled,
                                onClick = { editingTarget = kind to true },
                                modifier = Modifier.weight(1f).testTag("routine_start_${kind.id}")
                            )
                            RoutineTimePill(
                                label = if (slot.isCrossMidnight) {
                                    "结束 次日 ${DailyRoutineSlot.formatMinute(slot.endMinute)}"
                                } else {
                                    "结束 ${DailyRoutineSlot.formatMinute(slot.endMinute)}"
                                },
                                accent = accent,
                                enabled = slot.enabled,
                                onClick = { editingTarget = kind to false },
                                modifier = Modifier.weight(1f).testTag("routine_end_${kind.id}")
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
        }
    }

    editingTarget?.let { (kind, isStart) ->
        val slot = config.slotOf(kind)
        val initialMin = if (isStart) slot.startMinute else slot.endMinute
        WheelTimePickerDialog(
            title = if (isStart) "设置${kind.label}开始时间" else "设置${kind.label}结束时间",
            initialTime = TimeHm(initialMin / 60, initialMin % 60),
            onDismiss = { editingTarget = null },
            onConfirm = { hm ->
                val mins = (hm.hour * 60 + hm.minute).coerceIn(0, 1439)
                val nextStart = if (isStart) mins else slot.startMinute
                val nextEnd = if (isStart) slot.endMinute else mins
                if (nextStart == nextEnd) {
                    timeValidationError = "${kind.label}的开始与结束时间不能相同，请重新选择"
                    editingTarget = null
                    return@WheelTimePickerDialog
                }
                timeValidationError = null
                val updated = slot.copy(enabled = true, startMinute = nextStart, endMinute = nextEnd)
                onUpdateConfig(config.withUpdated(updated))
                editingTarget = null
            }
        )
    }
}

@Composable
private fun RoutineTimePill(
    label: String,
    accent: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (enabled) MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            0.8.dp,
            if (enabled) accent.copy(alpha = 0.30f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        ),
        modifier = modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.Schedule,
                contentDescription = null,
                tint = if (enabled) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
