package com.example.ui.tasks

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.TaskReminderEngine
import com.example.core.TimeHm
import com.example.data.local.*
import com.example.data.repository.ShichengRepository
import com.example.ui.components.WheelTimePickerDialog
import com.example.ui.theme.TonalPillChip
import org.json.JSONArray
import org.json.JSONObject

internal fun parseTemplateSubtasks(json: String): List<String> = runCatching {
    val arr = JSONArray(json)
    buildList {
        for (i in 0 until arr.length()) {
            val s = arr.optString(i).trim()
            if (s.isNotEmpty()) add(s)
        }
    }
}.getOrDefault(emptyList())

internal fun encodeTemplateSubtasks(items: List<String>): String {
    val arr = JSONArray()
    items.map { it.trim() }.filter { it.isNotEmpty() }.forEach { arr.put(it) }
    return arr.toString()
}

internal data class TemplateAbsoluteReminder(
    val offset: Int,
    val abs: String
)

internal fun parseTemplateAbsoluteReminders(json: String): List<TemplateAbsoluteReminder> = runCatching {
    val arr = JSONArray(json)
    buildList {
        val seen = HashSet<Pair<Int, String>>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val abs = obj.optString("abs").trim()
            if (abs.isNotEmpty()) {
                val offset = obj.optInt("offset", TaskReminderEngine.OFFSET_CUSTOM_DATETIME)
                if (seen.add(offset to abs)) {
                    add(TemplateAbsoluteReminder(offset = offset, abs = abs))
                }
            }
        }
    }
}.getOrDefault(emptyList())

internal fun parseTemplateReminderOffsets(json: String): Set<Int> = runCatching {
    val arr = JSONArray(json)
    buildSet {
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val abs = obj.optString("abs")
            if (abs.isNullOrBlank()) {
                add(obj.optInt("offset", 0))
            }
        }
    }
}.getOrDefault(emptySet())

internal fun countTemplateReminders(json: String): Int = runCatching {
    JSONArray(json).length()
}.getOrDefault(0)

internal fun encodeTemplateReminders(
    offsets: Collection<Int>,
    absoluteReminders: List<TemplateAbsoluteReminder>,
    hasDueTime: Boolean
): String {
    val arr = JSONArray()
    val filteredAbs = if (hasDueTime) {
        absoluteReminders
    } else {
        absoluteReminders.filter {
            it.offset == TaskReminderEngine.OFFSET_CUSTOM_DATETIME &&
                TaskReminderEngine.parseDateTimeMillis(it.abs) != null
        }
    }
    filteredAbs.distinctBy { it.offset to it.abs }.forEach { item ->
        arr.put(JSONObject().apply {
            put("offset", item.offset)
            put("abs", item.abs)
        })
    }
    if (hasDueTime) {
        offsets.distinct().sorted().forEach { offset ->
            arr.put(JSONObject().apply {
                put("offset", offset)
                put("abs", "")
            })
        }
    }
    return arr.toString()
}

private fun normalizeTemplateListId(rawListId: Long?, availableLists: List<TaskListEntity>): Long? {
    if (rawListId == null || rawListId <= 0L) return null
    if (availableLists.isEmpty()) return rawListId
    val matched = availableLists.firstOrNull { it.id == rawListId } ?: return null
    return if (matched.isDefault) null else matched.id
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TemplateEditorSheet(
    initial: TaskTemplateEntity?,
    lists: List<TaskListEntity>,
    tags: List<TagEntity>,
    onDismiss: () -> Unit,
    onSave: (TaskTemplateEntity) -> Unit
) {
    val isEditing = initial != null
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var title by remember(initial) { mutableStateOf(initial?.title.orEmpty()) }
    var content by remember(initial) { mutableStateOf(initial?.content.orEmpty()) }
    var selectedListId by remember(initial) {
        mutableStateOf(normalizeTemplateListId(initial?.listId, lists))
    }
    LaunchedEffect(lists, initial?.id) {
        val normalized = normalizeTemplateListId(selectedListId, lists)
        if (normalized != selectedListId) {
            selectedListId = normalized
        }
    }
    var quadrant by remember(initial) {
        val initQ = initial?.quadrant ?: TaskQuadrant.UNASSIGNED
        val resolved = if (initQ != TaskQuadrant.UNASSIGNED) initQ else TaskQuadrant.fromPriority(initial?.priority ?: TaskPriority.NONE)
        mutableIntStateOf(resolved)
    }
    // dueMode: 0 = 无截止, 1 = 全天, 2 = 指定时间
    var dueMode by remember(initial) {
        mutableIntStateOf(
            when {
                initial == null -> 1
                !initial.hasDueTime -> 0
                initial.isAllDay -> 1
                else -> 2
            }
        )
    }
    var defaultTime by remember(initial) {
        mutableStateOf(initial?.defaultTimeHm?.let { TimeHm.parse(it) } ?: TimeHm(9, 0))
    }
    var showTimePicker by remember { mutableStateOf(false) }

    var tagsInput by remember(initial) { mutableStateOf(initial?.tagsCsv.orEmpty()) }
    var subtasks by remember(initial) {
        mutableStateOf(parseTemplateSubtasks(initial?.subtasksJson ?: "[]"))
    }
    var newSubtaskText by remember { mutableStateOf("") }
    var selectedOffsets by remember(initial) {
        mutableStateOf(parseTemplateReminderOffsets(initial?.remindersJson ?: "[]"))
    }
    var absoluteReminders by remember(initial) {
        mutableStateOf(parseTemplateAbsoluteReminders(initial?.remindersJson ?: "[]"))
    }
    var isSaving by remember(initial) { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isEditing) "编辑任务模板" else "新建任务模板",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "关闭")
                }
            }

            Spacer(Modifier.height(8.dp))

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errorMsg = null
                    },
                    label = { Text("模板名称 *") },
                    placeholder = { Text("例如：周报整理、出行清单") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("template_editor_name")
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        errorMsg = null
                    },
                    label = { Text("套用后的默认任务标题 *") },
                    placeholder = { Text("例如：完成本周工作周报") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("template_editor_title")
                )

                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("任务备注（可选）") },
                    placeholder = { Text("填写流程说明、要点或模板正文") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("template_editor_content")
                )

                // List selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "默认所属清单",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TonalPillChip(
                            label = "收集箱",
                            selected = selectedListId == null,
                            onClick = { selectedListId = null }
                        )
                        lists.filter { !it.isDefault }.forEach { list ->
                            TonalPillChip(
                                label = list.name,
                                selected = selectedListId == list.id,
                                onClick = { selectedListId = list.id }
                            )
                        }
                    }
                }

                // Unified Four Quadrant selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "四象限",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            TaskQuadrant.UNASSIGNED to "未分",
                            TaskQuadrant.URGENT_IMPORTANT to "重要紧急",
                            TaskQuadrant.IMPORTANT to "重要",
                            TaskQuadrant.URGENT to "紧急",
                            TaskQuadrant.NORMAL to "普通"
                        ).forEach { (qVal, qLabel) ->
                            TonalPillChip(
                                label = qLabel,
                                selected = quadrant == qVal,
                                onClick = { quadrant = qVal }
                            )
                        }
                    }
                }

                // Due date/time behavior
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "套用时的默认截止时间",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TonalPillChip(label = "不设截止", selected = dueMode == 0, onClick = { dueMode = 0 })
                        TonalPillChip(label = "当天全天", selected = dueMode == 1, onClick = { dueMode = 1 })
                        TonalPillChip(
                            label = "当天 ${defaultTime.toHmString()}",
                            selected = dueMode == 2,
                            onClick = {
                                dueMode = 2
                                showTimePicker = true
                            }
                        )
                    }
                }

                // Reminder offsets & preserved absolute-time reminders
                val visibleAbsoluteReminders = remember(absoluteReminders, dueMode) {
                    if (dueMode != 0) {
                        absoluteReminders
                    } else {
                        absoluteReminders.filter {
                            it.offset == TaskReminderEngine.OFFSET_CUSTOM_DATETIME &&
                                TaskReminderEngine.parseDateTimeMillis(it.abs) != null
                        }
                    }
                }
                if (dueMode != 0 || visibleAbsoluteReminders.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "默认提醒",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (dueMode != 0) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    0 to "准时",
                                    5 to "提前 5 分钟",
                                    15 to "提前 15 分钟",
                                    30 to "提前 30 分钟",
                                    60 to "提前 1 小时"
                                ).forEach { (mins, label) ->
                                    val active = mins in selectedOffsets
                                    TonalPillChip(
                                        label = label,
                                        selected = active,
                                        onClick = {
                                            selectedOffsets = if (active) selectedOffsets - mins else selectedOffsets + mins
                                        }
                                    )
                                }
                            }
                        }
                        if (visibleAbsoluteReminders.isNotEmpty()) {
                            Text(
                                text = if (dueMode == 0) {
                                    "独立指定日期提醒（无截止时仍生效，点 × 移除）"
                                } else {
                                    "已保存的指定时间 / 每日提醒（点 × 移除）"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                visibleAbsoluteReminders.forEach { item ->
                                    val label = remember(item) {
                                        TaskReminderEngine.formatLabel(
                                            TaskReminderEntity(
                                                taskId = 0L,
                                                offsetMinutes = item.offset,
                                                absoluteTimeHm = item.abs
                                            )
                                        )
                                    }
                                    InputChip(
                                        selected = true,
                                        onClick = { absoluteReminders = absoluteReminders - item },
                                        label = { Text(label) },
                                        trailingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "移除提醒 $label",
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Tags
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = tagsInput,
                        onValueChange = { tagsInput = it },
                        label = { Text("标签（逗号分隔，可选）") },
                        placeholder = { Text("例如：工作,复盘") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (tags.isNotEmpty()) {
                        val currentTags = remember(tagsInput) {
                            ShichengRepository.parseTagNames(tagsInput).toSet()
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            tags.take(12).forEach { tag ->
                                val selected = tag.name in currentTags
                                TonalPillChip(
                                    label = "#${tag.name}",
                                    selected = selected,
                                    onClick = {
                                        val next = if (selected) currentTags - tag.name else currentTags + tag.name
                                        tagsInput = next.joinToString(",")
                                    }
                                )
                            }
                        }
                    }
                }

                // Subtasks editor
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "模板子任务（${subtasks.size} 项）",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    subtasks.forEachIndexed { idx, sub ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${idx + 1}. $sub",
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (idx > 0) {
                                    IconButton(
                                        onClick = {
                                            val mutable = subtasks.toMutableList()
                                            val item = mutable.removeAt(idx)
                                            mutable.add(idx - 1, item)
                                            subtasks = mutable
                                        }
                                    ) {
                                        Icon(Icons.Default.KeyboardArrowUp, contentDescription = "上移子任务", modifier = Modifier.size(18.dp))
                                    }
                                }
                                if (idx < subtasks.lastIndex) {
                                    IconButton(
                                        onClick = {
                                            val mutable = subtasks.toMutableList()
                                            val item = mutable.removeAt(idx)
                                            mutable.add(idx + 1, item)
                                            subtasks = mutable
                                        }
                                    ) {
                                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "下移子任务", modifier = Modifier.size(18.dp))
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        subtasks = subtasks.toMutableList().also { it.removeAt(idx) }
                                    }
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "删除子任务",
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newSubtaskText,
                            onValueChange = { newSubtaskText = it },
                            placeholder = { Text("输入子任务内容后点击添加") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("template_editor_subtask_input")
                        )
                        FilledTonalButton(
                            onClick = {
                                val cleaned = newSubtaskText.trim()
                                if (cleaned.isNotEmpty()) {
                                    subtasks = subtasks + cleaned
                                    newSubtaskText = ""
                                }
                            },
                            enabled = newSubtaskText.isNotBlank(),
                            modifier = Modifier.testTag("template_editor_subtask_add")
                        ) {
                            Text("添加")
                        }
                    }
                }

                errorMsg?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(Modifier.height(4.dp))
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("取消")
                }
                Button(
                    enabled = !isSaving,
                    onClick = {
                        if (isSaving) return@Button
                        val trimmedName = name.trim()
                        val trimmedTitle = title.trim().ifEmpty { trimmedName }
                        if (trimmedName.isEmpty()) {
                            errorMsg = "请先填写模板名称"
                            return@Button
                        }
                        isSaving = true
                        val pendingSub = newSubtaskText.trim()
                        val finalSubtasks = if (pendingSub.isNotEmpty()) subtasks + pendingSub else subtasks
                        val result = (initial ?: TaskTemplateEntity(name = trimmedName, title = trimmedTitle)).copy(
                            name = trimmedName,
                            title = trimmedTitle,
                            content = content.trim(),
                            listId = normalizeTemplateListId(selectedListId, lists),
                            priority = TaskQuadrant.toPriority(quadrant),
                            tagsCsv = ShichengRepository.parseTagNames(tagsInput).joinToString(","),
                            quadrant = quadrant,
                            hasDueTime = dueMode != 0,
                            isAllDay = dueMode == 1,
                            defaultTimeHm = if (dueMode == 2) defaultTime.toHmString() else null,
                            recurrenceRule = if (dueMode == 0) null else initial?.recurrenceRule,
                            subtasksJson = encodeTemplateSubtasks(finalSubtasks),
                            remindersJson = encodeTemplateReminders(
                                offsets = selectedOffsets,
                                absoluteReminders = absoluteReminders,
                                hasDueTime = dueMode != 0
                            )
                        )
                        onSave(result)
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("template_editor_save")
                ) {
                    Text(if (isEditing) "保存修改" else "创建模板")
                }
            }
        }
    }

    if (showTimePicker) {
        WheelTimePickerDialog(
            title = "选择模板默认时间",
            initialTime = defaultTime,
            onDismiss = { showTimePicker = false },
            onConfirm = { picked ->
                defaultTime = picked
                dueMode = 2
                showTimePicker = false
            }
        )
    }
}
