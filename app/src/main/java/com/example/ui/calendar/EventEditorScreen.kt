package com.example.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.DateTimeUtil
import com.example.core.DateYmd
import com.example.core.RecurrenceEngine
import com.example.data.local.BusyBlockEntity
import com.example.data.local.CalendarEventEntity
import com.example.system.ReminderScheduler
import com.example.ui.ShichengViewModel
import com.example.ui.components.ColorDotPickerRow
import com.example.ui.components.RecurrencePickerDialog
import com.example.ui.components.UnsavedChangesGuard
import com.example.ui.components.WheelDateTimePickerDialog
import com.example.ui.theme.LocalShichengAtmosphere
import com.example.ui.theme.PresetSixColors
import com.example.ui.theme.TonalSegmentedTabs
import com.example.ui.theme.shichengTonalFilterChipColors
import kotlinx.coroutines.launch

private enum class EventEditorEntryType(val label: String) {
    EVENT("日程"),
    BUSY("占用时段")
}

private val EVENT_REMINDER_OPTIONS = listOf(
    0 to "准时",
    15 to "提前15分",
    30 to "提前30分",
    60 to "提前1时",
    1440 to "提前1天"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EventEditorScreen(
    vm: ShichengViewModel,
    eventId: Long?,
    initialDateIso: String?,
    initialStartMinute: Int? = null,
    initialEndMinute: Int? = null,
    splitInstanceDateIso: String? = null,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val splitInstanceDate = remember(splitInstanceDateIso) { splitInstanceDateIso?.let { DateYmd.parse(it) } }
    val isSplittingInstance = eventId != null && splitInstanceDate != null
    val initDate = remember(initialDateIso) { initialDateIso?.let { DateYmd.parse(it) } ?: vm.currentDate.value }
    val defaultPair = remember(initDate, initialStartMinute, initialEndMinute) {
        if (initialStartMinute != null && initialStartMinute in 0..1439) {
            val start = initDate.toMillisAt(initialStartMinute / 60, initialStartMinute % 60)
            val resolvedEndMin = (initialEndMinute ?: (initialStartMinute + 60))
                .coerceIn((initialStartMinute + 5).coerceAtMost(1439), 1439)
            val end = initDate.toMillisAt(resolvedEndMin / 60, resolvedEndMin % 60)
            start to end
        } else {
            DateTimeUtil.defaultNonAllDayStartFor(initDate)
        }
    }

    var loaded by remember(eventId, splitInstanceDateIso) { mutableStateOf(eventId == null) }
    var existing by remember(eventId, splitInstanceDateIso) { mutableStateOf<CalendarEventEntity?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    var entryType by remember { mutableStateOf(EventEditorEntryType.EVENT) }
    var title by remember { mutableStateOf("") }
    var startTime by remember { mutableLongStateOf(defaultPair.first) }
    var endTime by remember { mutableLongStateOf(defaultPair.second) }
    var isAllDay by remember { mutableStateOf(false) }
    var location by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var recurrenceRule by remember { mutableStateOf<String?>(null) }
    var reminderOffsets by remember { mutableStateOf(setOf<Int>()) }
    var customReminderTokens by remember { mutableStateOf<List<String>>(emptyList()) }
    var colorArgb by remember { mutableStateOf<Long?>(null) }

    var showStartWheel by remember { mutableStateOf(false) }
    var showEndWheel by remember { mutableStateOf(false) }
    var showRecurrence by remember { mutableStateOf(false) }
    var showReminderSheet by remember { mutableStateOf(false) }
    var showLocationSheet by remember { mutableStateOf(false) }
    var showColorSheet by remember { mutableStateOf(false) }
    var showCustomReminderWheel by remember { mutableStateOf(false) }
    var editingCustomToken by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(eventId, splitInstanceDateIso) {
        if (eventId != null) {
            val ev = vm.repo.getEventById(eventId)
            if (ev == null || ev.purgedAt != null) {
                vm.showMessage("该日程已不存在")
                onBack()
                return@LaunchedEffect
            }
            if (splitInstanceDate != null && ev.isTrashed) {
                vm.showMessage("该日程位于回收站中，无法拆分实例")
                onBack()
                return@LaunchedEffect
            }
            existing = ev
            title = ev.title
            if (splitInstanceDate != null) {
                val duration = (ev.endTime - ev.startTime).coerceAtLeast(0L)
                val origStartDate = DateTimeUtil.fromMillis(ev.startTime)
                val origEndDate = DateTimeUtil.fromMillis(ev.endTime).let { if (it < origStartDate) origStartDate else it }
                val allDaySpanDays = DateTimeUtil.daysBetween(origStartDate, origEndDate).coerceAtLeast(0)
                val startHm = DateTimeUtil.timeFromMillis(ev.startTime)
                startTime = if (ev.isAllDay) {
                    splitInstanceDate.toStartOfDayMillis()
                } else {
                    splitInstanceDate.toMillisAt(startHm.hour, startHm.minute)
                }
                endTime = if (ev.isAllDay) {
                    splitInstanceDate.plusDays(allDaySpanDays).toEndOfDayMillis()
                } else {
                    startTime + duration
                }
                recurrenceRule = null
                customReminderTokens = emptyList()
            } else {
                startTime = ev.startTime
                endTime = ev.endTime
                recurrenceRule = ev.recurrenceRule
                customReminderTokens = ReminderScheduler.parseCustomDateTimeTokens(ev.customRemindersCsv)
            }
            isAllDay = ev.isAllDay
            location = ev.location
            notes = ev.notes
            reminderOffsets = ev.reminderOffsetsCsv.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
            colorArgb = ev.colorArgb
            loaded = true
        }
    }

    var initialFingerprint by remember(eventId, splitInstanceDateIso) { mutableStateOf<String?>(null) }
    val currentFingerprint = remember(
        entryType, title, startTime, endTime, isAllDay, location, notes,
        recurrenceRule, reminderOffsets, customReminderTokens, colorArgb
    ) {
        listOf(
            entryType.name,
            title.trim(),
            startTime.toString(),
            endTime.toString(),
            isAllDay.toString(),
            location.trim(),
            notes.trim(),
            recurrenceRule.orEmpty(),
            reminderOffsets.sorted().joinToString(","),
            customReminderTokens.sorted().joinToString(","),
            colorArgb?.toString().orEmpty()
        ).joinToString("::")
    }
    LaunchedEffect(loaded) {
        if (loaded && initialFingerprint == null) {
            initialFingerprint = currentFingerprint
        }
    }
    val isTrashed = existing?.isTrashed == true
    val hasUnsavedChanges = loaded && !isTrashed && initialFingerprint != null && currentFingerprint != initialFingerprint
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showPermanentDeleteConfirm by remember { mutableStateOf(false) }

    UnsavedChangesGuard(
        hasUnsavedChanges = hasUnsavedChanges,
        showDialog = showDiscardDialog,
        onShowDialog = { showDiscardDialog = true },
        onDismissDialog = { showDiscardDialog = false },
        onConfirmDiscard = onBack
    )

    if (showPermanentDeleteConfirm && eventId != null) {
        com.example.ui.components.ConfirmDialog(
            title = "彻底删除日程",
            message = "彻底删除后无法从回收站恢复该日程，是否继续？",
            confirmText = "彻底删除",
            isDestructive = true,
            onDismiss = { showPermanentDeleteConfirm = false },
            onConfirm = {
                showPermanentDeleteConfirm = false
                vm.deleteEventPermanently(eventId)
                onBack()
            }
        )
    }

    val atmosphere = LocalShichengAtmosphere.current
    val totalReminderCount = reminderOffsets.size + customReminderTokens.size
    val reminderPillLabel = when {
        totalReminderCount == 0 -> "提醒"
        totalReminderCount == 1 && reminderOffsets.size == 1 ->
            EVENT_REMINDER_OPTIONS.firstOrNull { it.first == reminderOffsets.first() }?.second ?: "1个提醒"
        totalReminderCount == 1 -> customReminderTokens.first()
        else -> "${totalReminderCount}个提醒"
    }
    val recurrencePillLabel = if (!recurrenceRule.isNullOrBlank()) {
        RecurrenceEngine.humanSummary(recurrenceRule)
    } else {
        "重复"
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            val barTitle = when {
                entryType == EventEditorEntryType.BUSY && eventId == null -> "新建占用时段"
                entryType == EventEditorEntryType.BUSY -> "转为占用时段"
                isSplittingInstance -> "编辑此日程实例"
                eventId == null -> "新建日程"
                else -> "编辑日程"
            }
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text(barTitle) },
                navigationIcon = {
                    IconButton(onClick = { if (hasUnsavedChanges) showDiscardDialog = true else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (eventId != null && !isTrashed) {
                        IconButton(
                            enabled = loaded && !isSaving,
                            onClick = {
                                if (isSaving) return@IconButton
                                if (splitInstanceDate != null) {
                                    isSaving = true
                                    scope.launch {
                                        try {
                                            val delRes = vm.repo.deleteRecurringEventScope(eventId, splitInstanceDate, 0)
                                            if (delRes.ok) {
                                                vm.repo.getEventById(eventId)?.let { vm.systemCalendarSync.writeBackIfEnabled(it) }
                                                vm.showMessage(delRes.message ?: "已删除此日程实例")
                                                onBack()
                                            } else {
                                                isSaving = false
                                                vm.showMessage(delRes.message ?: "删除失败")
                                            }
                                        } catch (t: Throwable) {
                                            isSaving = false
                                            vm.showMessage("删除失败：${t.message ?: "请重试"}")
                                        }
                                    }
                                } else {
                                    vm.trashEventWithUndo(eventId)
                                    onBack()
                                }
                            },
                            modifier = Modifier.testTag("event_trash_button")
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "移入回收站", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                    Button(
                        enabled = loaded && !isSaving && !isTrashed,
                        onClick = {
                            if (isSaving || isTrashed) return@Button
                            if (eventId != null && existing == null) return@Button
                            if (entryType == EventEditorEntryType.BUSY) {
                                isSaving = true
                                scope.launch {
                                    try {
                                        val busyDate = DateTimeUtil.fromMillis(startTime)
                                        val startHm = DateTimeUtil.timeFromMillis(startTime)
                                        val endDate = DateTimeUtil.fromMillis(endTime)
                                        val endHm = DateTimeUtil.timeFromMillis(endTime)
                                        val busyStartMs = busyDate.toMillisAt(startHm.hour, startHm.minute)
                                        val clampedMultiDay = endDate != busyDate
                                        val rawEndMs = if (!clampedMultiDay) {
                                            busyDate.toMillisAt(endHm.hour, endHm.minute)
                                        } else {
                                            busyDate.toMillisAt(23, 55)
                                        }
                                        val busyEndMs = if (rawEndMs > busyStartMs) {
                                            rawEndMs
                                        } else {
                                            (busyStartMs + 30 * 60_000L).coerceAtMost(busyDate.toMillisAt(23, 59))
                                        }
                                        val busyNote = title.trim().ifBlank { notes.trim() }
                                        var scopeWarn: String? = null
                                        if (eventId != null && splitInstanceDate != null) {
                                            val delRes = vm.repo.deleteRecurringEventScope(eventId, splitInstanceDate, 0)
                                            if (!delRes.ok) {
                                                vm.showMessage(delRes.message ?: "无法移除原重复日程实例，未创建占用时段")
                                                return@launch
                                            }
                                            vm.repo.getEventById(eventId)?.let { vm.systemCalendarSync.writeBackIfEnabled(it) }
                                            scopeWarn = delRes.message
                                        }
                                        vm.repo.addBusyBlock(
                                            BusyBlockEntity(
                                                dateIso = busyDate.toIsoString(),
                                                startTime = busyStartMs,
                                                endTime = busyEndMs,
                                                note = busyNote
                                            )
                                        )
                                        if (eventId != null && splitInstanceDate == null) {
                                            vm.repo.moveEventToTrash(eventId)
                                        }
                                        val baseMsg = if (eventId == null) "已添加占用时段" else "已转为占用时段"
                                        val clampHint = if (clampedMultiDay) "（跨天部分已截断至当日 23:55）" else ""
                                        vm.showMessage(
                                            if (!scopeWarn.isNullOrBlank()) "$baseMsg$clampHint · $scopeWarn"
                                            else "$baseMsg$clampHint"
                                        )
                                        onBack()
                                    } finally {
                                        isSaving = false
                                    }
                                }
                                return@Button
                            }
                            val cleanTitle = title.trim()
                            if (cleanTitle.isEmpty()) {
                                vm.showMessage("请输入日程标题")
                                return@Button
                            }
                            isSaving = true
                            scope.launch {
                                try {
                                    val base = existing ?: CalendarEventEntity(title = cleanTitle, startTime = startTime, endTime = endTime)
                                    val finalStartTime = if (isAllDay) {
                                        DateTimeUtil.fromMillis(startTime).toStartOfDayMillis()
                                    } else {
                                        startTime
                                    }
                                    val finalEndTime = if (isAllDay) {
                                        val sDay = DateTimeUtil.fromMillis(finalStartTime)
                                        val eDay = DateTimeUtil.fromMillis(endTime).let { if (it < sDay) sDay else it }
                                        eDay.toEndOfDayMillis()
                                    } else {
                                        if (endTime < finalStartTime) finalStartTime else endTime
                                    }
                                    val savedEntity = base.copy(
                                        title = cleanTitle,
                                        startTime = finalStartTime,
                                        endTime = finalEndTime,
                                        isAllDay = isAllDay,
                                        location = location.trim(),
                                        notes = notes.trim(),
                                        recurrenceRule = if (isSplittingInstance) null else recurrenceRule,
                                        reminderOffsetsCsv = reminderOffsets.sorted().joinToString(","),
                                        customRemindersCsv = customReminderTokens.distinct().sorted().joinToString(","),
                                        colorArgb = colorArgb
                                    )
                                    val newId = if (isSplittingInstance && eventId != null && splitInstanceDate != null) {
                                        val splitId = vm.repo.saveSplitRecurringEventInstance(
                                            parentEventId = eventId,
                                            instanceDate = splitInstanceDate,
                                            editedEvent = savedEntity
                                        )
                                        if (splitId == null) {
                                            vm.showMessage("例外已达上限，无法拆分此实例")
                                            return@launch
                                        }
                                        splitId
                                    } else {
                                        vm.repo.saveEvent(savedEntity)
                                    }
                                    val persisted = vm.repo.getEventById(newId) ?: savedEntity.copy(id = newId)
                                    if (isSplittingInstance && eventId != null) {
                                        vm.repo.getEventById(eventId)?.let { vm.systemCalendarSync.writeBackIfEnabled(it) }
                                    }
                                    vm.systemCalendarSync.writeBackIfEnabled(persisted)
                                    vm.showMessage(
                                        when {
                                            isSplittingInstance -> "已保存此日程实例"
                                            eventId == null -> "日程已创建"
                                            else -> "日程已保存"
                                        }
                                    )
                                    onBack()
                                } finally {
                                    isSaving = false
                                }
                            }
                        },
                        modifier = Modifier.testTag("event_save_button")
                    ) { Text(if (isSaving) "保存中…" else "保存") }
                }
            )
        }
    ) { innerPadding ->
        if (!loaded) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (isTrashed && eventId != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth().testTag("event_editor_trash_banner")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            "该日程位于回收站中，请先恢复后再编辑",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                vm.restoreEventFromTrash(eventId)
                                onBack()
                            },
                            modifier = Modifier.testTag("event_editor_restore_button")
                        ) { Text("恢复") }
                        TextButton(
                            onClick = { showPermanentDeleteConfirm = true },
                            modifier = Modifier.testTag("event_editor_purge_button")
                        ) { Text("彻底删除", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
            TonalSegmentedTabs(
                items = EventEditorEntryType.entries,
                selectedItem = entryType,
                labelOf = { it.label },
                onSelect = { picked ->
                    if (isTrashed) return@TonalSegmentedTabs
                    entryType = picked
                    if (picked == EventEditorEntryType.BUSY && isAllDay) {
                        isAllDay = false
                        val pair = DateTimeUtil.defaultNonAllDayStartFor(DateTimeUtil.fromMillis(startTime))
                        startTime = pair.first
                        endTime = pair.second
                    }
                },
                testTagPrefix = "event_editor_mode"
            )

            if (entryType == EventEditorEntryType.BUSY) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (!isTrashed) title = it },
                    readOnly = isTrashed,
                    label = { Text("占用说明（选填，如：会议 / 通勤 / 午休）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("event_busy_note_input")
                )

                Card(colors = CardDefaults.cardColors(containerColor = atmosphere.cardSurface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isTrashed) { showStartWheel = true }
                                .padding(vertical = 4.dp)
                                .testTag("event_busy_start_row"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("开始时间", style = MaterialTheme.typography.labelLarge)
                            Text(DateTimeUtil.formatTaskDue(startTime, false), color = MaterialTheme.colorScheme.primary)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isTrashed) { showEndWheel = true }
                                .padding(vertical = 4.dp)
                                .testTag("event_busy_end_row"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("结束时间", style = MaterialTheme.typography.labelLarge)
                            Text(DateTimeUtil.formatTaskDue(endTime, false), color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (!isTrashed) title = it },
                    readOnly = isTrashed,
                    label = { Text("日程标题") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("event_title_input")
                )

                // Compact quick-action attribute bar (matching Task & Subtask editors)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!isSplittingInstance) {
                        FilterChip(
                            enabled = !isTrashed,
                            selected = !recurrenceRule.isNullOrBlank(),
                            onClick = { showRecurrence = true },
                            border = null,
                            colors = shichengTonalFilterChipColors(),
                            leadingIcon = { Icon(Icons.Default.Repeat, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(recurrencePillLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.testTag("event_attr_recurrence_btn")
                        )
                    }
                    FilterChip(
                        enabled = !isTrashed,
                        selected = totalReminderCount > 0,
                        onClick = { showReminderSheet = true },
                        border = null,
                        colors = shichengTonalFilterChipColors(),
                        leadingIcon = {
                            Icon(
                                if (totalReminderCount > 0) Icons.Default.NotificationsActive else Icons.Default.NotificationsNone,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(reminderPillLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("event_attr_reminder_btn")
                    )
                    FilterChip(
                        enabled = !isTrashed,
                        selected = location.isNotBlank(),
                        onClick = { showLocationSheet = true },
                        border = null,
                        colors = shichengTonalFilterChipColors(),
                        leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(location.trim().ifBlank { "地点" }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("event_attr_location_btn")
                    )
                    val pickedColor = colorArgb?.let { Color(it) }
                    FilterChip(
                        enabled = !isTrashed,
                        selected = pickedColor != null,
                        onClick = { showColorSheet = true },
                        border = null,
                        colors = if (pickedColor != null) {
                            FilterChipDefaults.filterChipColors(
                                selectedContainerColor = pickedColor.copy(alpha = if (atmosphere.isDark) 0.24f else 0.14f),
                                selectedLabelColor = pickedColor,
                                selectedLeadingIconColor = pickedColor
                            )
                        } else {
                            shichengTonalFilterChipColors()
                        },
                        leadingIcon = {
                            if (pickedColor != null) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(pickedColor)
                                )
                            } else {
                                Icon(Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        },
                        label = { Text(if (pickedColor != null) "已选配色" else "颜色", maxLines = 1) },
                        modifier = Modifier.testTag("event_attr_color_btn")
                    )
                }

                // Core date/time card
                Card(colors = CardDefaults.cardColors(containerColor = atmosphere.cardSurface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("全天日程", style = MaterialTheme.typography.labelLarge)
                            Switch(
                                enabled = !isTrashed,
                                checked = isAllDay,
                                onCheckedChange = { checked ->
                                    if (isTrashed) return@Switch
                                    isAllDay = checked
                                    val curStartDate = DateTimeUtil.fromMillis(startTime)
                                    if (checked) {
                                        startTime = curStartDate.toStartOfDayMillis()
                                        endTime = DateTimeUtil.fromMillis(endTime).coerceAtLeast(curStartDate).toEndOfDayMillis()
                                    } else {
                                        val pair = DateTimeUtil.defaultNonAllDayStartFor(curStartDate)
                                        startTime = pair.first
                                        endTime = pair.second
                                    }
                                },
                                modifier = Modifier.testTag("event_all_day_switch")
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isTrashed) { showStartWheel = true }
                                .padding(vertical = 4.dp)
                                .testTag("event_start_row"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("开始时间", style = MaterialTheme.typography.labelLarge)
                            Text(DateTimeUtil.formatTaskDue(startTime, isAllDay), color = MaterialTheme.colorScheme.primary)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isTrashed) { showEndWheel = true }
                                .padding(vertical = 4.dp)
                                .testTag("event_end_row"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("结束时间", style = MaterialTheme.typography.labelLarge)
                            Text(DateTimeUtil.formatTaskDue(endTime, isAllDay), color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { if (!isTrashed) notes = it },
                    readOnly = isTrashed,
                    label = { Text("备注") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("event_notes_input")
                )
            }
        }
    }

    if (showReminderSheet) {
        ModalBottomSheet(
            onDismissRequest = { showReminderSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("日程提醒", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    FilledTonalButton(
                        onClick = {
                            editingCustomToken = null
                            showCustomReminderWheel = true
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("event_add_custom_reminder_btn")
                    ) {
                        Icon(Icons.Default.AddAlert, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("自定义时刻", style = MaterialTheme.typography.labelMedium)
                    }
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EVENT_REMINDER_OPTIONS.forEach { (m, label) ->
                        val sel = m in reminderOffsets
                        FilterChip(
                            selected = sel,
                            onClick = { reminderOffsets = if (sel) reminderOffsets - m else reminderOffsets + m },
                            label = { Text(label) },
                            border = null,
                            colors = shichengTonalFilterChipColors(),
                            modifier = Modifier.testTag("event_reminder_offset_$m")
                        )
                    }
                }
                if (customReminderTokens.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    Text(
                        "已设自定义提醒",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        customReminderTokens.forEach { token ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        editingCustomToken = token
                                        showCustomReminderWheel = true
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.NotificationsActive,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = token,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                    IconButton(
                                        onClick = { customReminderTokens = customReminderTokens.filterNot { it == token } }
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "删除此自定义提醒",
                                            modifier = Modifier.size(16.dp)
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

    if (showLocationSheet) {
        var draftLoc by remember(location) { mutableStateOf(location) }
        ModalBottomSheet(
            onDismissRequest = { showLocationSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("日程地点", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = draftLoc,
                    onValueChange = { draftLoc = it },
                    label = { Text("地点") },
                    placeholder = { Text("如：3楼会议室 / 线上腾讯会议") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("event_location_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (location.isNotBlank()) {
                        TextButton(onClick = {
                            location = ""
                            showLocationSheet = false
                        }) { Text("清除") }
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = {
                        location = draftLoc.trim()
                        showLocationSheet = false
                    }) { Text("确定") }
                }
            }
        }
    }

    if (showColorSheet) {
        ModalBottomSheet(
            onDismissRequest = { showColorSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("日程颜色", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                ColorDotPickerRow(
                    colors = PresetSixColors,
                    selectedColor = colorArgb,
                    includeDefaultOption = true,
                    onSelect = {
                        colorArgb = it
                        showColorSheet = false
                    }
                )
            }
        }
    }

    if (showStartWheel) {
        val wheelAllDay = if (entryType == EventEditorEntryType.BUSY) false else isAllDay
        WheelDateTimePickerDialog(
            title = "选择开始时间",
            initialMillis = startTime,
            isAllDay = wheelAllDay,
            showAllDayToggle = entryType != EventEditorEntryType.BUSY,
            onDismiss = { showStartWheel = false },
            onConfirm = { ms, pickedAllDay ->
                val effectiveAllDay = if (entryType == EventEditorEntryType.BUSY) false else pickedAllDay
                if (entryType != EventEditorEntryType.BUSY) {
                    isAllDay = effectiveAllDay
                }
                if (effectiveAllDay) {
                    val startDay = DateTimeUtil.fromMillis(ms)
                    startTime = startDay.toStartOfDayMillis()
                    val endDay = DateTimeUtil.fromMillis(endTime).let { if (it < startDay) startDay else it }
                    endTime = endDay.toEndOfDayMillis()
                } else {
                    startTime = ms
                    if (wheelAllDay || endTime < ms) {
                        endTime = ms + 3600_000L
                    }
                }
                showStartWheel = false
            }
        )
    }

    if (showEndWheel) {
        val wheelAllDay = if (entryType == EventEditorEntryType.BUSY) false else isAllDay
        WheelDateTimePickerDialog(
            title = "选择结束时间",
            initialMillis = endTime,
            isAllDay = wheelAllDay,
            showAllDayToggle = entryType != EventEditorEntryType.BUSY,
            onDismiss = { showEndWheel = false },
            onConfirm = { ms, pickedAllDay ->
                val effectiveAllDay = if (entryType == EventEditorEntryType.BUSY) false else pickedAllDay
                if (entryType != EventEditorEntryType.BUSY) {
                    isAllDay = effectiveAllDay
                }
                if (effectiveAllDay) {
                    val startDay = DateTimeUtil.fromMillis(startTime)
                    val pickedDay = DateTimeUtil.fromMillis(ms)
                    startTime = startDay.toStartOfDayMillis()
                    endTime = (if (pickedDay < startDay) startDay else pickedDay).toEndOfDayMillis()
                } else if (ms < startTime) {
                    val startDate = DateTimeUtil.fromMillis(startTime)
                    val pickedDate = DateTimeUtil.fromMillis(ms)
                    if (pickedDate == startDate && entryType != EventEditorEntryType.BUSY) {
                        val hm = DateTimeUtil.timeFromMillis(ms)
                        endTime = startDate.plusDays(1).toMillisAt(hm.hour, hm.minute)
                        vm.showMessage("已自动顺延结束时间至次日 %02d:%02d".format(hm.hour, hm.minute))
                    } else {
                        endTime = maxOf(ms, startTime)
                    }
                } else {
                    endTime = maxOf(ms, startTime)
                }
                showEndWheel = false
            }
        )
    }

    if (showCustomReminderWheel) {
        val seedMillis = editingCustomToken?.let { ReminderScheduler.parseSingleDateTimeMillis(it) }
            ?: (startTime - 15 * 60_000L).coerceAtLeast(System.currentTimeMillis() + 5 * 60_000L)
        WheelDateTimePickerDialog(
            title = if (editingCustomToken == null) "添加自定义提醒时刻" else "修改自定义提醒时刻",
            initialMillis = seedMillis,
            isAllDay = false,
            showAllDayToggle = false,
            onDismiss = {
                showCustomReminderWheel = false
                editingCustomToken = null
            },
            onConfirm = { ms, _ ->
                val d = DateTimeUtil.fromMillis(ms)
                val hm = DateTimeUtil.timeFromMillis(ms)
                val token = ReminderScheduler.formatCustomDateTimeToken(d, hm)
                customReminderTokens = (customReminderTokens.filterNot { it == editingCustomToken } + token)
                    .distinct()
                    .sorted()
                showCustomReminderWheel = false
                editingCustomToken = null
            }
        )
    }

    if (showRecurrence) {
        RecurrencePickerDialog(
            initialRule = recurrenceRule,
            anchorDate = DateTimeUtil.fromMillis(startTime),
            onDismiss = { showRecurrence = false },
            onConfirm = { r -> recurrenceRule = r; showRecurrence = false }
        )
    }
}
