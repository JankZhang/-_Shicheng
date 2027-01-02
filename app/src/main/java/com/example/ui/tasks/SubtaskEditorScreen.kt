package com.example.ui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.DateTimeUtil
import com.example.core.FocusGoalFilter
import com.example.core.RecurrenceEngine
import com.example.core.TaskReminderEngine
import com.example.data.local.*
import com.example.data.repository.ShichengRepository
import com.example.system.TaskFocusLaunchMode
import com.example.system.TaskFocusLaunchRequest
import com.example.ui.ShichengViewModel
import com.example.ui.components.*
import com.example.ui.focus.TaskFocusModePickerSheet
import com.example.ui.theme.LocalShichengAtmosphere
import com.example.ui.theme.MonoNumeralStyle
import com.example.ui.theme.QuadrantImportant
import com.example.ui.theme.QuadrantNormal
import com.example.ui.theme.QuadrantUrgent
import com.example.ui.theme.QuadrantUrgentImportant
import com.example.ui.theme.shichengTonalFilterChipColors
import kotlinx.coroutines.launch

private fun subtaskQuadrantAccentColor(quadrant: Int): Color? = when (quadrant) {
    TaskQuadrant.URGENT_IMPORTANT -> QuadrantUrgentImportant
    TaskQuadrant.IMPORTANT -> QuadrantImportant
    TaskQuadrant.URGENT -> QuadrantUrgent
    TaskQuadrant.NORMAL -> QuadrantNormal
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SubtaskEditorScreen(
    vm: ShichengViewModel,
    subtaskId: Long,
    onBack: () -> Unit,
    onStartFocusForSubtask: (TaskFocusLaunchRequest) -> Unit
) {
    val scope = rememberCoroutineScope()
    val prefs by vm.appPrefs.collectAsStateWithLifecycle()
    val lists by vm.lists.collectAsStateWithLifecycle()
    val allSections by vm.sections.collectAsStateWithLifecycle()
    val allTags by vm.tags.collectAsStateWithLifecycle()
    val allTasks by vm.tasks.collectAsStateWithLifecycle()
    val allSubtasks by vm.subtasks.collectAsStateWithLifecycle()
    val completedRecords by vm.completedTaskRecords.collectAsStateWithLifecycle()
    val today by vm.currentDate.collectAsStateWithLifecycle()

    var loaded by remember(subtaskId) { mutableStateOf(false) }
    var isSaving by remember(subtaskId) { mutableStateOf(false) }
    var existingSubtask by remember(subtaskId) { mutableStateOf<SubtaskEntity?>(null) }
    var parentTask by remember(subtaskId) { mutableStateOf<TaskEntity?>(null) }

    var title by remember(subtaskId) { mutableStateOf("") }
    var content by remember(subtaskId) { mutableStateOf("") }
    var isDone by remember(subtaskId) { mutableStateOf(false) }
    var dueAt by remember(subtaskId) { mutableStateOf<Long?>(null) }
    var isAllDay by remember(subtaskId) { mutableStateOf(true) }
    var priority by remember(subtaskId) { mutableIntStateOf(TaskPriority.NONE) }
    var progress by remember(subtaskId) { mutableIntStateOf(0) }
    var quadrant by remember(subtaskId) { mutableIntStateOf(TaskQuadrant.UNASSIGNED) }
    var recurrenceRule by remember(subtaskId) { mutableStateOf<String?>(null) }
    var selectedTags by remember(subtaskId) { mutableStateOf(setOf<String>()) }
    var draftReminders by remember(subtaskId) { mutableStateOf<List<TaskReminderEntity>>(emptyList()) }
    var prerequisiteIds by remember(subtaskId) { mutableStateOf<List<Long>>(emptyList()) }
    var initialPrerequisiteIds by remember(subtaskId) { mutableStateOf<List<Long>>(emptyList()) }
    var excludeFromFocusGoalDraft by remember(subtaskId) { mutableStateOf(false) }

    val focusEncodedId = remember(subtaskId) { FocusGoalFilter.encodeSubtaskFocusId(subtaskId) }

    LaunchedEffect(subtaskId) {
        val sub = vm.repo.getSubtaskById(subtaskId)
        val parent = sub?.let { vm.repo.getTaskById(it.taskId) }
        if (sub != null && parent != null && parent.status != TaskStatus.PURGED_HIDDEN) {
            existingSubtask = sub
            parentTask = parent
            title = sub.title
            content = sub.content
            isDone = sub.isDone
            dueAt = sub.dueAt
            isAllDay = sub.isAllDay
            quadrant = sub.effectiveQuadrant()
            priority = TaskQuadrant.toPriority(quadrant)
            progress = sub.progress
            recurrenceRule = sub.recurrenceRule
            selectedTags = ShichengRepository.parseTagNames(sub.tagsCsv).toSet()
            draftReminders = TaskReminderEngine.decodeRemindersCsv(
                csv = sub.remindersCsv,
                legacyReminderHm = sub.reminderTimeHm,
                taskId = sub.taskId
            )
            excludeFromFocusGoalDraft = sub.excludeFromFocusGoal || (focusEncodedId in prefs.focusGoalExcludedTaskIds)
            val prereqMap = com.example.core.TaskDependencyEngine.parsePrerequisites(prefs.taskPrerequisitesJson)
            prerequisiteIds = prereqMap[focusEncodedId].orEmpty()
            initialPrerequisiteIds = prerequisiteIds
        }
        loaded = true
    }

    var initialFingerprint by remember(subtaskId) { mutableStateOf<String?>(null) }
    val currentFingerprint = remember(
        title, content, isDone, dueAt, isAllDay,
        priority, progress, quadrant, recurrenceRule, selectedTags, draftReminders
    ) {
        listOf(
            title.trim(),
            content,
            isDone.toString(),
            dueAt?.toString().orEmpty(),
            isAllDay.toString(),
            priority.toString(),
            progress.toString(),
            quadrant.toString(),
            recurrenceRule.orEmpty(),
            selectedTags.sorted().joinToString(","),
            draftReminders.joinToString("|") { "${it.offsetMinutes}:${it.absoluteTimeHm.orEmpty()}" }
        ).joinToString("::")
    }
    LaunchedEffect(loaded) {
        if (loaded && initialFingerprint == null) {
            initialFingerprint = currentFingerprint
        }
    }
    val isParentTrashed = parentTask?.status == TaskStatus.TRASHED
    val isParentArchived = parentTask?.status == TaskStatus.ARCHIVED
    val isParentNote = parentTask?.isNote == true
    val isParentReadOnly = isParentTrashed || isParentArchived || isParentNote
    val hasUnsavedChanges = loaded && !isParentReadOnly && initialFingerprint != null &&
        (currentFingerprint != initialFingerprint || prerequisiteIds != initialPrerequisiteIds)
    var showDiscardDialog by remember { mutableStateOf(false) }

    var showWheelPicker by remember { mutableStateOf(false) }
    var showRecurrenceDialog by remember { mutableStateOf(false) }
    var showReminderDialog by remember { mutableStateOf(false) }
    var showQuadrantPickerSheet by remember { mutableStateOf(false) }
    var showTagPickerSheet by remember { mutableStateOf(false) }
    var showProgressSheet by remember { mutableStateOf(false) }
    var showPrerequisiteSheet by remember { mutableStateOf(false) }
    var showAddTagDialog by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showFocusModePicker by remember { mutableStateOf(false) }

    val tasksByIdMap = remember(allTasks) { allTasks.associateBy { it.id } }
    val subtasksByIdMap = remember(allSubtasks) { allSubtasks.associateBy { it.id } }
    val completedRecordIds = remember(completedRecords) {
        com.example.core.TaskDependencyEngine.extractCompletedRecordIds(completedRecords)
    }
    val savedPrereqMap = remember(prefs.taskPrerequisitesJson) {
        com.example.core.TaskDependencyEngine.parsePrerequisites(prefs.taskPrerequisitesJson)
    }
    val draftBlockingPrereqs = remember(
        prerequisiteIds, parentTask, savedPrereqMap, tasksByIdMap, subtasksByIdMap, completedRecordIds, today
    ) {
        val parentPrereqs = parentTask?.let { savedPrereqMap[it.id].orEmpty() }.orEmpty()
        (prerequisiteIds + parentPrereqs).distinct().mapNotNull { pid ->
            if (!com.example.core.TaskDependencyEngine.isNodeSatisfied(pid, tasksByIdMap, subtasksByIdMap, completedRecordIds, today)) {
                com.example.core.TaskDependencyEngine.resolveNodeRef(pid, tasksByIdMap, subtasksByIdMap)
            } else null
        }
    }

    fun guardAction(
        actionLabel: String,
        syncDraftPrerequisitesFirst: Boolean = false,
        onAllowed: () -> Unit
    ) {
        if (!vm.checkTaskUnlockedWithDraftPrerequisitesOrPrompt(focusEncodedId, prerequisiteIds, actionLabel)) return
        if (syncDraftPrerequisitesFirst && savedPrereqMap[focusEncodedId].orEmpty() != prerequisiteIds) {
            scope.launch {
                vm.syncTaskPrerequisitesNow(focusEncodedId, prerequisiteIds, subtasksByIdMap)
                initialPrerequisiteIds = prerequisiteIds
                onAllowed()
            }
            return
        }
        onAllowed()
    }

    fun saveAndExit() {
        if (isSaving) return
        if (isParentReadOnly) {
            vm.showMessage(
                when {
                    isParentTrashed -> "所属父任务位于回收站中，请先恢复父任务后再编辑"
                    isParentArchived -> "所属父任务已归档，请先取消归档后再编辑"
                    else -> "所属父任务已转为笔记，无法编辑子任务"
                }
            )
            return
        }
        val current = existingSubtask ?: run {
            onBack()
            return
        }
        if (!current.isDone && isDone) {
            if (!vm.checkTaskUnlockedWithDraftPrerequisitesOrPrompt(focusEncodedId, prerequisiteIds, "完成此子任务")) return
        }
        val finalTitle = title.trim().ifBlank { current.title }
        val encodedReminders = TaskReminderEngine.encodeRemindersCsv(draftReminders)
        val legacySingleHm = draftReminders.firstOrNull { TaskReminderEngine.isDailyBeforeDue(it) }?.absoluteTimeHm
        val explicitExcluded = excludeFromFocusGoalDraft
        isSaving = true
        scope.launch {
            try {
                val result = vm.repo.updateSubtaskDetailed(
                    subtask = current.copy(
                        title = finalTitle,
                        content = content,
                        isDone = isDone,
                        dueAt = dueAt,
                        isAllDay = isAllDay,
                        priority = TaskQuadrant.toPriority(quadrant),
                        progress = progress,
                        quadrant = quadrant,
                        recurrenceRule = recurrenceRule,
                        reminderTimeHm = legacySingleHm,
                        remindersCsv = encodedReminders,
                        tagsCsv = selectedTags.joinToString(","),
                        excludeFromFocusGoal = explicitExcluded
                    ),
                    draftDirectPrerequisites = prerequisiteIds
                )
                if (!result.updated) {
                    vm.showMessage(result.message ?: "无法保存子任务")
                    return@launch
                }
                vm.prefs.setTaskPrerequisites(focusEncodedId, prerequisiteIds, subtasksByIdMap)
                vm.prefs.toggleTaskExcludedFromFocusGoal(focusEncodedId, explicitExcluded)
                vm.showMessage(result.message ?: "子任务已保存")
                onBack()
            } finally {
                isSaving = false
            }
        }
    }

    UnsavedChangesGuard(
        hasUnsavedChanges = hasUnsavedChanges,
        showDialog = showDiscardDialog,
        onShowDialog = { showDiscardDialog = true },
        onDismissDialog = { showDiscardDialog = false },
        onConfirmDiscard = onBack
    )

    val atmosphere = LocalShichengAtmosphere.current

    val parentListName = remember(parentTask, lists) {
        val lid = parentTask?.listId
        if (lid == null) "收集箱" else lists.firstOrNull { it.id == lid }?.name ?: "收集箱"
    }
    val parentSectionName = remember(parentTask, allSections) {
        val sid = parentTask?.sectionId ?: return@remember null
        allSections.firstOrNull { it.id == sid }?.name
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                ),
                title = { Text("子任务详情", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = {
                        if (hasUnsavedChanges) showDiscardDialog = true else onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    Button(
                        enabled = existingSubtask != null && !isParentReadOnly && title.trim().isNotEmpty() && !isSaving,
                        onClick = { saveAndExit() },
                        modifier = Modifier.testTag("subtask_save_button")
                    ) {
                        Text(if (isSaving) "保存中…" else "保存")
                    }
                    if (existingSubtask != null && !isParentReadOnly) {
                        Box {
                            IconButton(
                                onClick = { showMoreMenu = true },
                                modifier = Modifier.testTag("subtask_more_menu")
                            ) {
                                Icon(Icons.Default.MoreVert, contentDescription = "更多操作")
                            }
                            DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                                val canStartSubtaskFocus = !isDone && (parentTask == null || parentTask?.status == TaskStatus.TODO || parentTask?.status == TaskStatus.DONE)
                                if (canStartSubtaskFocus) {
                                    DropdownMenuItem(
                                        text = { Text("开始专注") },
                                        leadingIcon = { Icon(Icons.Default.Timer, contentDescription = null) },
                                        onClick = {
                                            showMoreMenu = false
                                            guardAction("开启专注", syncDraftPrerequisitesFirst = true) { showFocusModePicker = true }
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(if (isDone) "标记为未完成" else "标记为已完成") },
                                    leadingIcon = { Icon(Icons.Default.CheckCircleOutline, contentDescription = null) },
                                    onClick = {
                                        showMoreMenu = false
                                        if (!isDone) {
                                            guardAction("完成此子任务") {
                                                isDone = true
                                                if (progress < 100) progress = 100
                                            }
                                        } else {
                                            isDone = false
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("复制子任务") },
                                    leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                                    onClick = {
                                        showMoreMenu = false
                                        scope.launch {
                                            vm.repo.duplicateSubtask(subtaskId)
                                            vm.showMessage("已复制子任务")
                                        }
                                    }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("删除子任务", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        showMoreMenu = false
                                        showDeleteConfirm = true
                                    }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (!loaded) {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }
        val current = existingSubtask
        if (current == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("子任务不存在或已被删除", style = MaterialTheme.typography.bodyLarge)
                    FilledTonalButton(onClick = onBack) { Text("返回") }
                }
            }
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
            if (isParentReadOnly) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isParentTrashed) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                    },
                    modifier = Modifier.fillMaxWidth().testTag("subtask_editor_parent_readonly_banner")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = when {
                                isParentTrashed -> Icons.Default.DeleteOutline
                                isParentArchived -> Icons.Default.Archive
                                else -> Icons.Default.Description
                            },
                            contentDescription = null,
                            tint = if (isParentTrashed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = when {
                                isParentTrashed -> "所属父任务位于回收站中，请先恢复父任务后再编辑或完成子任务"
                                isParentArchived -> "所属父任务已归档，请先取消归档后再编辑或完成子任务"
                                else -> "所属父任务已转为笔记，子任务当前仅可查看"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isParentTrashed) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        parentTask?.id?.let { pid ->
                            when {
                                isParentTrashed -> {
                                    TextButton(
                                        onClick = {
                                            vm.restoreTaskFromTrash(pid)
                                            onBack()
                                        },
                                        modifier = Modifier.testTag("subtask_editor_restore_parent_button")
                                    ) { Text("恢复父任务") }
                                }
                                isParentArchived -> {
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                vm.repo.restoreArchivedTask(pid)
                                                vm.showMessage("已取消父任务归档")
                                                onBack()
                                            }
                                        },
                                        modifier = Modifier.testTag("subtask_editor_unarchive_parent_button")
                                    ) { Text("取消归档") }
                                }
                            }
                        }
                    }
                }
            }
            // Inherited parent task info banner (read-only: list & section follow parent task)
            EditorialSurfaceCard(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                cornerRadius = 16.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SubdirectoryArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "所属父任务：${parentTask?.title?.ifBlank { "未命名任务" } ?: "父任务"}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append("跟随父任务清单：$parentListName")
                                if (!parentSectionName.isNullOrBlank()) append(" / $parentSectionName")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    FilterChip(
                        enabled = !isParentReadOnly,
                        selected = isDone,
                        onClick = {
                            if (isParentReadOnly) return@FilterChip
                            if (!isDone) {
                                guardAction("完成此子任务") {
                                    isDone = true
                                    if (progress < 100) progress = 100
                                }
                            } else {
                                isDone = false
                            }
                        },
                        border = null,
                        colors = shichengTonalFilterChipColors(),
                        label = { Text(if (isDone) "已完成" else "进行中") },
                        modifier = Modifier.testTag("subtask_done_chip")
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { if (!isParentReadOnly) title = it },
                readOnly = isParentReadOnly,
                label = { Text("子任务标题") },
                placeholder = { Text("输入子任务标题") },
                singleLine = false,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth().testTag("subtask_title_input")
            )

            // Compact quick-action attribute bar (matching TaskEditorScreen)
            val dueChipLabel = dueAt?.let { DateTimeUtil.formatTaskDue(it, isAllDay) } ?: "截止日期"
            val recurrenceChipLabel = if (!recurrenceRule.isNullOrBlank()) RecurrenceEngine.humanSummary(recurrenceRule) else "重复"
            val reminderChipLabel = when {
                draftReminders.isEmpty() -> "提醒"
                draftReminders.size == 1 -> formatReminderLabel(draftReminders.first())
                else -> "${draftReminders.size}个提醒"
            }
            val quadrantChipLabel = if (quadrant != TaskQuadrant.UNASSIGNED) TaskQuadrant.label(quadrant) else "四象限"
            val qColor = subtaskQuadrantAccentColor(quadrant)
            val tagsChipLabel = when {
                selectedTags.isEmpty() -> "标签"
                selectedTags.size == 1 -> "#${selectedTags.first()}"
                else -> "#${selectedTags.first()} +${selectedTags.size - 1}"
            }
            val explicitExcluded = excludeFromFocusGoalDraft
            val matchedKeyword = FocusGoalFilter.matchingExcludedKeyword(
                title = title.ifBlank { current.title },
                tagsCsv = selectedTags.joinToString(","),
                excludedKeywords = prefs.focusGoalExcludedKeywords
            )
            val parentExcluded = parentTask?.let { pt ->
                FocusGoalFilter.isTaskExcludedFromDailyGoal(
                    taskId = pt.id,
                    title = pt.title,
                    tagsCsv = pt.tagsCsv,
                    excludedTaskIds = prefs.focusGoalExcludedTaskIds,
                    excludedKeywords = prefs.focusGoalExcludedKeywords
                )
            } == true
            val isExcluded = explicitExcluded || matchedKeyword != null || parentExcluded

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    enabled = !isParentReadOnly,
                    selected = dueAt != null,
                    onClick = { showWheelPicker = true },
                    border = null,
                    colors = shichengTonalFilterChipColors(),
                    leadingIcon = { Icon(Icons.Default.Event, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    trailingIcon = if (dueAt != null && !isParentReadOnly) {
                        {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "清除截止日期",
                                modifier = Modifier
                                    .size(15.dp)
                                    .clickable {
                                        dueAt = null
                                        recurrenceRule = null
                                        draftReminders = draftReminders.filterNot { TaskReminderEngine.dependsOnDueDate(it) }
                                    }
                            )
                        }
                    } else null,
                    label = { Text(dueChipLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("subtask_due_button")
                )
                FilterChip(
                    enabled = !isParentReadOnly,
                    selected = !recurrenceRule.isNullOrBlank(),
                    onClick = { showRecurrenceDialog = true },
                    border = null,
                    colors = shichengTonalFilterChipColors(),
                    leadingIcon = { Icon(Icons.Default.Repeat, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(recurrenceChipLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("subtask_attr_recurrence_btn")
                )
                FilterChip(
                    enabled = !isParentReadOnly,
                    selected = draftReminders.isNotEmpty(),
                    onClick = { showReminderDialog = true },
                    border = null,
                    colors = shichengTonalFilterChipColors(),
                    leadingIcon = {
                        Icon(
                            if (draftReminders.isNotEmpty()) Icons.Default.NotificationsActive else Icons.Default.NotificationsNone,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(reminderChipLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("subtask_attr_reminder_btn")
                )
                FilterChip(
                    enabled = !isParentReadOnly,
                    selected = quadrant != TaskQuadrant.UNASSIGNED,
                    onClick = { showQuadrantPickerSheet = true },
                    border = null,
                    colors = if (qColor != null) {
                        FilterChipDefaults.filterChipColors(
                            selectedContainerColor = qColor.copy(alpha = if (atmosphere.isDark) 0.24f else 0.14f),
                            selectedLabelColor = qColor,
                            selectedLeadingIconColor = qColor
                        )
                    } else {
                        shichengTonalFilterChipColors()
                    },
                    leadingIcon = {
                        if (qColor != null) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(qColor)
                            )
                        } else {
                            Icon(Icons.Default.GridView, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    },
                    label = { Text(quadrantChipLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("subtask_attr_quadrant_btn")
                )
                FilterChip(
                    enabled = !isParentReadOnly,
                    selected = selectedTags.isNotEmpty(),
                    onClick = { showTagPickerSheet = true },
                    border = null,
                    colors = shichengTonalFilterChipColors(),
                    leadingIcon = { Icon(Icons.Default.Tag, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(tagsChipLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("subtask_attr_tags_btn")
                )
                FilterChip(
                    enabled = !isParentReadOnly,
                    selected = progress > 0,
                    onClick = { showProgressSheet = true },
                    border = null,
                    colors = shichengTonalFilterChipColors(),
                    leadingIcon = { Icon(Icons.Default.DonutLarge, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(if (progress > 0) "进度 $progress%" else "进度") },
                    modifier = Modifier.testTag("subtask_attr_progress_btn")
                )
                val prereqChipLabel = when {
                    prerequisiteIds.isEmpty() -> "前置任务"
                    draftBlockingPrereqs.isEmpty() -> "前置已达成"
                    draftBlockingPrereqs.size == 1 -> "前置: ${draftBlockingPrereqs.first().displayTitle.take(8)}"
                    else -> "前置锁 (${draftBlockingPrereqs.size}项)"
                }
                FilterChip(
                    enabled = !isParentReadOnly,
                    selected = prerequisiteIds.isNotEmpty(),
                    onClick = { showPrerequisiteSheet = true },
                    border = null,
                    colors = shichengTonalFilterChipColors(),
                    leadingIcon = {
                        Icon(
                            if (draftBlockingPrereqs.isNotEmpty()) Icons.Default.Lock else Icons.Default.LockOpen,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(prereqChipLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("subtask_attr_prerequisite_btn")
                )
                val parentIsActiveTodo = parentTask == null || (!parentTask!!.isNote && (parentTask!!.status == TaskStatus.TODO || parentTask!!.status == TaskStatus.DONE))
                if (!isDone && parentIsActiveTodo) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            guardAction("开启专注", syncDraftPrerequisitesFirst = true) {
                                showFocusModePicker = true
                            }
                        },
                        border = null,
                        colors = shichengTonalFilterChipColors(),
                        leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("专注") },
                        modifier = Modifier.testTag("subtask_editor_start_focus_btn")
                    )
                }
                FilterChip(
                    selected = isExcluded,
                    onClick = {
                        if (matchedKeyword != null && !explicitExcluded) {
                            vm.showMessage("已匹配排除关键词「$matchedKeyword」，不计入今日专注目标")
                        } else if (parentExcluded && !explicitExcluded) {
                            vm.showMessage("所属父任务已设为不计入专注目标，子任务将自动继承")
                        } else {
                            val nextVal = !explicitExcluded
                            excludeFromFocusGoalDraft = nextVal
                            vm.toggleFocusGoalExclusion(focusEncodedId, nextVal)
                            vm.showMessage(if (nextVal) "已设为不计入今日专注目标" else "已恢复计入今日专注目标")
                        }
                    },
                    border = null,
                    colors = shichengTonalFilterChipColors(),
                    leadingIcon = { Icon(Icons.Default.TrackChanges, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(if (isExcluded) "不计目标" else "计入目标") },
                    modifier = Modifier.testTag("subtask_editor_exclude_focus_goal_switch")
                )
            }

            // Prerequisite lock / downstream unlock summary banners for subtask
            val downstreamNodes = remember(focusEncodedId, allTasks, allSubtasks, savedPrereqMap) {
                com.example.core.TaskDependencyEngine.downstreamDependentNodes(
                    prereqNodeId = focusEncodedId,
                    tasks = allTasks,
                    subtasks = allSubtasks,
                    prerequisitesMap = savedPrereqMap
                )
            }
            if (draftBlockingPrereqs.isNotEmpty() && !isDone) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "前置任务锁生效中",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "需先完成：" + draftBlockingPrereqs.joinToString("、") { it.displayLabel },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val firstBlock = draftBlockingPrereqs.first()
                        FilledTonalButton(
                            onClick = {
                                onStartFocusForSubtask(
                                    TaskFocusLaunchRequest(
                                        taskId = firstBlock.nodeId,
                                        taskTitle = firstBlock.displayTitle,
                                        mode = TaskFocusLaunchMode.POMODORO
                                    )
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 36.dp)
                        ) {
                            Text("去专注前置", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
            if (downstreamNodes.isNotEmpty() && !isDone) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.LockOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "完成后将解锁：" + downstreamNodes.joinToString("、") { it.displayLabel },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            OutlinedTextField(
                value = content,
                onValueChange = { if (!isParentReadOnly) content = it },
                readOnly = isParentReadOnly,
                label = { Text("备注 / 说明") },
                minLines = 2,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth().testTag("subtask_content_input")
            )

            // Created / Updated timestamps
            if (current.createdAt > 0L || current.updatedAt > 0L) {
                val createdMs = if (current.createdAt > 0L) current.createdAt else current.updatedAt
                val updatedMs = if (current.updatedAt > 0L) current.updatedAt else createdMs
                EditorialSurfaceCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    cornerRadius = 16.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(
                                    Icons.Default.HistoryToggleOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    "新建时间",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                DateTimeUtil.formatFullDateTime(createdMs),
                                style = MonoNumeralStyle.copy(
                                    fontSize = MaterialTheme.typography.labelMedium.fontSize,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(
                                    Icons.Default.Update,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    "最新编辑",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                DateTimeUtil.formatFullDateTime(updatedMs),
                                style = MonoNumeralStyle.copy(
                                    fontSize = MaterialTheme.typography.labelMedium.fontSize,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium
                                )
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(36.dp))
        }
    }

    if (showQuadrantPickerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQuadrantPickerSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            ) {
                Text(
                    "选择四象限",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
                HorizontalDivider()
                listOf(
                    TaskQuadrant.URGENT_IMPORTANT to "立即专注处理的核心要事",
                    TaskQuadrant.IMPORTANT to "安排计划稳步推进的长期价值",
                    TaskQuadrant.URGENT to "快速处理或委托的突发事务",
                    TaskQuadrant.NORMAL to "空闲时顺手处理的常规事项",
                    TaskQuadrant.UNASSIGNED to "暂不划分四象限"
                ).forEach { (q, desc) ->
                    val optionColor = subtaskQuadrantAccentColor(q)
                    ListItem(
                        leadingContent = {
                            if (optionColor != null) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(optionColor)
                                )
                            } else {
                                Icon(
                                    Icons.Default.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        },
                        headlineContent = {
                            Text(
                                text = TaskQuadrant.label(q),
                                fontWeight = if (quadrant == q) FontWeight.Bold else FontWeight.Normal,
                                color = optionColor ?: MaterialTheme.colorScheme.onSurface
                            )
                        },
                        supportingContent = { Text(desc) },
                        trailingContent = if (quadrant == q) {
                            { Icon(Icons.Default.Check, contentDescription = null, tint = optionColor ?: MaterialTheme.colorScheme.primary) }
                        } else null,
                        modifier = Modifier.clickable {
                            quadrant = q
                            priority = TaskQuadrant.toPriority(q)
                            showQuadrantPickerSheet = false
                        }
                    )
                }
            }
        }
    }

    if (showTagPickerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTagPickerSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("选择标签", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { showAddTagDialog = true }) { Text("＋ 新建标签") }
                }
                val combinedNames = (allTags.map { it.name } + selectedTags).distinct()
                if (combinedNames.isEmpty()) {
                    Text("暂无标签，点右上角新建一个吧", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        combinedNames.forEach { tagName ->
                            val sel = tagName in selectedTags
                            FilterChip(
                                selected = sel,
                                onClick = {
                                    selectedTags = if (sel) selectedTags - tagName else selectedTags + tagName
                                },
                                border = null,
                                colors = shichengTonalFilterChipColors(),
                                label = { Text("#$tagName") }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showProgressSheet) {
        ModalBottomSheet(
            onDismissRequest = { showProgressSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("完成进度", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("$progress%", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = progress.toFloat(),
                    onValueChange = { progress = it.toInt() },
                    valueRange = 0f..100f,
                    steps = 19
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 25, 50, 75, 100).forEach { pct ->
                        FilterChip(
                            selected = progress == pct,
                            onClick = { progress = pct },
                            border = null,
                            colors = shichengTonalFilterChipColors(),
                            label = { Text("$pct%") }
                        )
                    }
                }
            }
        }
    }

    if (showFocusModePicker && existingSubtask != null) {
        val resolvedTitle = title.trim().ifBlank { existingSubtask!!.title }
        val isExcluded = FocusGoalFilter.isSubtaskExcludedFromDailyGoal(
            subtask = existingSubtask!!.copy(
                title = resolvedTitle,
                tagsCsv = selectedTags.joinToString(","),
                excludeFromFocusGoal = excludeFromFocusGoalDraft
            ),
            parentTask = parentTask,
            excludedTaskIds = if (excludeFromFocusGoalDraft) {
                prefs.focusGoalExcludedTaskIds + focusEncodedId
            } else {
                prefs.focusGoalExcludedTaskIds - focusEncodedId
            },
            excludedKeywords = prefs.focusGoalExcludedKeywords
        )
        TaskFocusModePickerSheet(
            taskId = focusEncodedId,
            taskTitle = resolvedTitle,
            pomodoroMinutes = prefs.focusPomodoroMinutes,
            isExcludedFromDailyGoal = isExcluded,
            onDismiss = { showFocusModePicker = false },
            onLaunch = { req ->
                showFocusModePicker = false
                onStartFocusForSubtask(req)
            }
        )
    }

    if (showWheelPicker) {
        WheelDateTimePickerDialog(
            title = "选择子任务截止时间",
            initialMillis = dueAt ?: DateTimeUtil.nowTruncatedToMinute(),
            isAllDay = isAllDay,
            showAllDayToggle = true,
            onDismiss = { showWheelPicker = false },
            onConfirm = { millis, allDay ->
                dueAt = millis
                isAllDay = allDay
                showWheelPicker = false
            }
        )
    }

    if (showRecurrenceDialog) {
        val anchor = dueAt?.let { DateTimeUtil.fromMillis(it) } ?: DateTimeUtil.today()
        RecurrencePickerDialog(
            initialRule = recurrenceRule,
            anchorDate = anchor,
            onDismiss = { showRecurrenceDialog = false },
            onConfirm = { rule ->
                recurrenceRule = rule
                if (!rule.isNullOrBlank() && dueAt == null) {
                    dueAt = DateTimeUtil.today().toStartOfDayMillis()
                    isAllDay = true
                }
                showRecurrenceDialog = false
            }
        )
    }

    if (showReminderDialog) {
        TaskRemindersDialog(
            reminders = draftReminders,
            dueAt = dueAt ?: parentTask?.dueAt,
            onDismiss = { showReminderDialog = false },
            onChange = { draftReminders = it }
        )
    }

    if (showAddTagDialog) {
        SimpleInputDialog(
            title = "新建标签",
            label = "标签名称",
            onDismiss = { showAddTagDialog = false },
            onConfirm = { name ->
                val clean = ShichengRepository.normalizeSmartListTag(name)
                if (clean.isEmpty()) {
                    vm.showMessage("标签名不能为空")
                    return@SimpleInputDialog
                }
                showAddTagDialog = false
                selectedTags = selectedTags + clean
                scope.launch { vm.repo.createTag(clean) }
            }
        )
    }

    if (showPrerequisiteSheet) {
        PrerequisitePickerSheet(
            currentNodeId = focusEncodedId,
            currentParentTaskId = existingSubtask?.taskId,
            allTasks = allTasks,
            allSubtasks = allSubtasks,
            existingPrereqMap = savedPrereqMap,
            selectedPrereqIds = prerequisiteIds,
            onUpdateSelected = { prerequisiteIds = it },
            onDismiss = { showPrerequisiteSheet = false }
        )
    }

    if (showDeleteConfirm) {
        ConfirmDialog(
            title = "删除子任务",
            message = "确定删除该子任务？此操作无法撤销。",
            confirmText = "删除",
            isDestructive = true,
            onDismiss = { showDeleteConfirm = false },
            onConfirm = {
                showDeleteConfirm = false
                scope.launch {
                    vm.repo.deleteSubtask(subtaskId)
                    vm.showMessage("已删除子任务")
                    onBack()
                }
            }
        )
    }
}
