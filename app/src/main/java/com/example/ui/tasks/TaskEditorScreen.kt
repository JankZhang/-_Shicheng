package com.example.ui.tasks

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.DateTimeUtil
import com.example.core.FocusGoalFilter
import com.example.core.RecurrenceEngine
import com.example.core.TaskReminderEngine
import com.example.core.TimeHm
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

private fun taskQuadrantAccentColor(quadrant: Int): Color? = when (quadrant) {
    TaskQuadrant.URGENT_IMPORTANT -> QuadrantUrgentImportant
    TaskQuadrant.IMPORTANT -> QuadrantImportant
    TaskQuadrant.URGENT -> QuadrantUrgent
    TaskQuadrant.NORMAL -> QuadrantNormal
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditorScreen(
    vm: ShichengViewModel,
    taskId: Long?,
    initialListIdArg: Long = -2L,
    onBack: () -> Unit,
    onStartFocusForTask: (TaskFocusLaunchRequest) -> Unit,
    onOpenSubtaskEditor: (Long) -> Unit,
    onOpenImageCrop: (Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by vm.appPrefs.collectAsStateWithLifecycle()
    val lists by vm.lists.collectAsStateWithLifecycle()
    val allSections by vm.sections.collectAsStateWithLifecycle()
    val allTags by vm.tags.collectAsStateWithLifecycle()
    val allTasks by vm.tasks.collectAsStateWithLifecycle()
    val allSubtasks by vm.subtasks.collectAsStateWithLifecycle()
    val completedRecords by vm.completedTaskRecords.collectAsStateWithLifecycle()
    val events by vm.events.collectAsStateWithLifecycle()
    val busyBlocks by vm.busyBlocks.collectAsStateWithLifecycle()
    val courses by vm.courses.collectAsStateWithLifecycle()
    val periodTimes by vm.periodTimes.collectAsStateWithLifecycle()
    val today by vm.currentDate.collectAsStateWithLifecycle()

    var loaded by remember(taskId) { mutableStateOf(taskId == null) }
    var existingTask by remember(taskId) { mutableStateOf<TaskEntity?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var isNote by remember { mutableStateOf(false) }
    var listId by remember(taskId, initialListIdArg) {
        mutableStateOf<Long?>(
            when {
                taskId != null -> null
                initialListIdArg == -1L -> null
                initialListIdArg > 0L -> initialListIdArg
                else -> prefs.defaultListId.takeIf { it > 0L }
            }
        )
    }
    LaunchedEffect(lists, taskId) {
        if (taskId == null && listId != null && lists.isNotEmpty() && lists.none { it.id == listId && !it.isDefault }) {
            listId = null
        }
    }
    var sectionId by remember { mutableStateOf<Long?>(null) }
    var dueAt by remember { mutableStateOf<Long?>(if (taskId == null) vm.defaultDueForNewTask(prefs) else null) }
    var isAllDay by remember { mutableStateOf(false) }
    var quadrant by remember {
        mutableIntStateOf(if (taskId == null) TaskQuadrant.fromPriority(prefs.defaultPriority) else TaskQuadrant.UNASSIGNED)
    }
    var priority by remember { mutableIntStateOf(TaskQuadrant.toPriority(quadrant)) }
    var progress by remember { mutableIntStateOf(0) }
    var recurrenceRule by remember { mutableStateOf<String?>(null) }
    var selectedTags by remember { mutableStateOf(setOf<String>()) }
    var draftReminders by remember {
        mutableStateOf(
            if (taskId == null && prefs.defaultReminderOffsetMinutes >= 0) {
                listOf(TaskReminderEntity(taskId = 0, offsetMinutes = prefs.defaultReminderOffsetMinutes))
            } else emptyList()
        )
    }

    val subtasks by remember(taskId) {
        if (taskId != null) vm.repo.observeSubtasks(taskId) else kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsStateWithLifecycle(emptyList())

    val attachments by remember(taskId) {
        if (taskId != null) vm.repo.observeAttachmentsForTask(taskId) else kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsStateWithLifecycle(emptyList())

    var estimatedPomodoros by remember { mutableIntStateOf(0) }
    var woopPlan by remember { mutableStateOf("") }
    var prerequisiteIds by remember(taskId) { mutableStateOf<List<Long>>(emptyList()) }
    var initialEstimatedPomodoros by remember(taskId) { mutableIntStateOf(0) }
    var initialWoopPlan by remember(taskId) { mutableStateOf("") }
    var initialPrerequisiteIds by remember(taskId) { mutableStateOf<List<Long>>(emptyList()) }
    var draftExcludeFromFocusGoal by remember(taskId) { mutableStateOf(false) }

    LaunchedEffect(taskId) {
        if (taskId != null) {
            val t = vm.repo.getTaskById(taskId)
            if (t == null || t.status == TaskStatus.PURGED_HIDDEN) {
                vm.showMessage("该任务已不存在")
                onBack()
                return@LaunchedEffect
            }
            val rems = vm.repo.db.taskDao().getRemindersForTaskOnce(taskId)
            val estMap = com.example.core.MotivationAdvancedEngine.parseTaskEstimatedPomodoros(prefs.taskEstimatedPomodorosJson)
            val loadedEst = estMap[taskId] ?: 0
            estimatedPomodoros = loadedEst
            initialEstimatedPomodoros = loadedEst
            val woopMap = com.example.core.DisciplinePlusEngine.parseTaskWoopPlans(prefs.taskWoopPlansJson)
            val loadedWoop = woopMap[taskId].orEmpty()
            woopPlan = loadedWoop
            initialWoopPlan = loadedWoop
            val prereqMapLoaded = com.example.core.TaskDependencyEngine.parsePrerequisites(prefs.taskPrerequisitesJson)
            val loadedPrereqs = prereqMapLoaded[taskId].orEmpty()
            prerequisiteIds = loadedPrereqs
            initialPrerequisiteIds = loadedPrereqs

            existingTask = t
            title = t.title
            content = t.content
            isNote = t.isNote
            listId = t.listId
            sectionId = t.sectionId
            dueAt = t.dueAt
            isAllDay = t.isAllDay
            quadrant = t.effectiveQuadrant()
            priority = TaskQuadrant.toPriority(quadrant)
            progress = t.progress
            recurrenceRule = t.recurrenceRule
            selectedTags = ShichengRepository.parseTagNames(t.tagsCsv).toSet()
            draftReminders = rems
            loaded = true
        }
    }

    var draftSubtaskTitles by remember(taskId) { mutableStateOf<List<String>>(emptyList()) }
    // Subtask quick input, quick focus picker & long-press action sheet
    var newSubtaskTitle by remember(taskId) { mutableStateOf("") }
    var initialFingerprint by remember(taskId) { mutableStateOf<String?>(null) }
    val currentFingerprint = remember(
        title, content, isNote, listId, sectionId, dueAt, isAllDay,
        priority, progress, quadrant, recurrenceRule, selectedTags, draftReminders,
        estimatedPomodoros, woopPlan, prerequisiteIds, draftSubtaskTitles, newSubtaskTitle, draftExcludeFromFocusGoal
    ) {
        listOf(
            title.trim(),
            content,
            isNote.toString(),
            listId?.toString().orEmpty(),
            sectionId?.toString().orEmpty(),
            dueAt?.toString().orEmpty(),
            isAllDay.toString(),
            priority.toString(),
            progress.toString(),
            quadrant.toString(),
            recurrenceRule.orEmpty(),
            selectedTags.sorted().joinToString(","),
            draftReminders.joinToString("|") { "${it.offsetMinutes}:${it.absoluteTimeHm.orEmpty()}" },
            estimatedPomodoros.toString(),
            woopPlan.trim(),
            prerequisiteIds.joinToString(","),
            draftSubtaskTitles.joinToString("\n"),
            if (!isNote) newSubtaskTitle.trim() else "",
            draftExcludeFromFocusGoal.toString()
        ).joinToString("::")
    }
    var syncFingerprintAfterDirectPersist by remember(taskId) { mutableStateOf(false) }
    LaunchedEffect(loaded) {
        if (loaded && initialFingerprint == null) {
            initialFingerprint = currentFingerprint
        }
    }
    LaunchedEffect(syncFingerprintAfterDirectPersist, currentFingerprint) {
        if (syncFingerprintAfterDirectPersist) {
            initialFingerprint = currentFingerprint
            syncFingerprintAfterDirectPersist = false
        }
    }
    val hasUnsavedChanges = loaded && initialFingerprint != null && currentFingerprint != initialFingerprint
    var showDiscardDialog by remember { mutableStateOf(false) }

    var showWheelPicker by remember { mutableStateOf(false) }
    var showRecurrenceDialog by remember { mutableStateOf(false) }
    var showReminderDialog by remember { mutableStateOf(false) }
    var showListPickerSheet by remember { mutableStateOf(false) }
    var showQuadrantPickerSheet by remember { mutableStateOf(false) }
    var showTagPickerSheet by remember { mutableStateOf(false) }
    var showPomoEstimateSheet by remember { mutableStateOf(false) }
    var showProgressSheet by remember { mutableStateOf(false) }
    var showWoopSheet by remember { mutableStateOf(false) }
    var showPrerequisiteSheet by remember { mutableStateOf(false) }
    var showAddTagDialog by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showSaveTemplateDialog by remember { mutableStateOf(false) }
    var showRecurringDelete by remember { mutableStateOf(false) }
    var showPermanentDeleteConfirm by remember { mutableStateOf(false) }
    var showFocusModePicker by remember { mutableStateOf(false) }
    var showBatchAddSheet by remember { mutableStateOf(false) }
    var showTwoMinKillDialog by remember { mutableStateOf(false) }
    var showDetoxSheet by remember { mutableStateOf(false) }
    var showQuickTimeboxDialog by remember { mutableStateOf(false) }
    val isTrashed = existingTask?.status == TaskStatus.TRASHED
    val isArchived = existingTask?.status == TaskStatus.ARCHIVED
    val isSubtasksReadOnly = isTrashed || isArchived

    var focusTargetSubtask by remember { mutableStateOf<SubtaskEntity?>(null) }
    var subtaskActionTarget by remember { mutableStateOf<SubtaskEntity?>(null) }

    val listSections = remember(allSections, listId) {
        if (listId == null) emptyList() else allSections.filter { it.listId == listId }
    }
    val allTasksById = remember(allTasks) { allTasks.associateBy { it.id } }
    val allSubtasksById = remember(allSubtasks) { allSubtasks.associateBy { it.id } }
    val completedRecordIds = remember(completedRecords) {
        com.example.core.TaskDependencyEngine.extractCompletedRecordIds(completedRecords)
    }
    val prereqMap = remember(prefs.taskPrerequisitesJson) {
        com.example.core.TaskDependencyEngine.parsePrerequisites(prefs.taskPrerequisitesJson)
    }
    val savedTaskDirectPrereqs = remember(prereqMap, taskId) {
        if (taskId == null) emptyList() else prereqMap[taskId].orEmpty()
    }
    val postponeMap = remember(prefs.taskPostponeCountsJson) {
        com.example.core.RetentionAndRitualEngine.parseTaskPostponeCounts(prefs.taskPostponeCountsJson)
    }

    fun guardTaskActionWithDraftPrereqs(
        actionLabel: String,
        includeUndoneSubtaskPrerequisites: Boolean = false,
        onAllowed: () -> Unit
    ) {
        if (taskId == null) {
            onAllowed()
            return
        }
        if (!vm.checkTaskUnlockedWithDraftPrerequisitesOrPrompt(
                rawNodeId = taskId,
                draftDirectPrerequisiteIds = prerequisiteIds,
                actionLabel = actionLabel,
                includeUndoneSubtaskPrerequisites = includeUndoneSubtaskPrerequisites
            )
        ) return
        if (savedTaskDirectPrereqs != prerequisiteIds) {
            scope.launch {
                vm.syncTaskPrerequisitesNow(taskId, prerequisiteIds, allSubtasksById)
                initialPrerequisiteIds = prerequisiteIds
                onAllowed()
            }
            return
        }
        onAllowed()
    }

    suspend fun persistCurrentTaskDraft(finalTitle: String): Long {
        val base = existingTask ?: TaskEntity(title = finalTitle)
        val updated = base.copy(
            title = finalTitle,
            content = content,
            isNote = isNote,
            listId = listId,
            sectionId = sectionId,
            dueAt = if (isNote) null else dueAt,
            isAllDay = if (isNote) false else isAllDay,
            priority = TaskQuadrant.toPriority(quadrant),
            progress = if (isNote) 0 else progress,
            quadrant = quadrant,
            recurrenceRule = if (isNote) null else recurrenceRule,
            tagsCsv = selectedTags.joinToString(",")
        )
        val savedId = vm.repo.saveTask(updated, if (isNote) emptyList() else draftReminders)
        if (!isNote) {
            val shouldWriteEst = if (taskId == null) estimatedPomodoros > 0 else estimatedPomodoros != initialEstimatedPomodoros
            if (shouldWriteEst) {
                vm.prefs.setTaskEstimatedPomodoros(savedId, estimatedPomodoros)
            }
            val shouldWriteWoop = if (taskId == null) woopPlan.isNotBlank() else woopPlan.trim() != initialWoopPlan.trim()
            if (shouldWriteWoop) {
                vm.prefs.setTaskWoopPlan(savedId, woopPlan)
            }
            val shouldWritePrereqs = if (taskId == null) prerequisiteIds.isNotEmpty() else prerequisiteIds != savedTaskDirectPrereqs
            if (shouldWritePrereqs) {
                vm.prefs.setTaskPrerequisites(savedId, prerequisiteIds, allSubtasksById)
            }
            val pendingText = newSubtaskTitle.trim()
            if (taskId == null) {
                if (draftExcludeFromFocusGoal) {
                    vm.prefs.toggleTaskExcludedFromFocusGoal(savedId, true)
                }
                val pendingSubs = buildList {
                    addAll(draftSubtaskTitles)
                    if (pendingText.isNotEmpty()) add(pendingText)
                }
                if (pendingSubs.isNotEmpty()) {
                    vm.repo.addSubtasksBatch(savedId, pendingSubs)
                }
            } else if (pendingText.isNotEmpty() && !isSubtasksReadOnly) {
                vm.repo.addSubtasksBatch(savedId, listOf(pendingText))
            }
            if (pendingText.isNotEmpty()) {
                newSubtaskTitle = ""
            }
        }
        return savedId
    }

    fun saveAndExit() {
        if (isSaving) return
        if (isTrashed) {
            vm.showMessage("该任务位于回收站中，请先恢复后再编辑")
            return
        }
        val finalTitle = title.trim()

        if (finalTitle.isEmpty()) {
            vm.showMessage("请输入标题")
            return
        }
        isSaving = true
        scope.launch {
            try {
                persistCurrentTaskDraft(finalTitle)
                vm.showMessage(if (taskId == null) "已创建" else "已保存")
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
    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                title = { Text(if (taskId == null) (if (isNote) "新建笔记" else "新建任务") else "编辑详情") },
                navigationIcon = {
                    IconButton(onClick = {
                        if (hasUnsavedChanges) showDiscardDialog = true else onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (taskId == null && !isNote) {
                        TextButton(
                            onClick = { showBatchAddSheet = true },
                            modifier = Modifier.testTag("task_editor_batch_add_btn")
                        ) {
                            Text("批量录入", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Button(
                        enabled = loaded && !isSaving && !isTrashed,
                        onClick = { saveAndExit() },
                        modifier = Modifier.testTag("task_save_button")
                    ) { Text(if (isSaving) "保存中…" else "保存") }
                    if (taskId != null && existingTask != null) {
                        Box {
                            IconButton(onClick = { showMoreMenu = true }, modifier = Modifier.testTag("task_editor_more")) {
                                Icon(Icons.Default.MoreVert, contentDescription = "更多操作")
                            }
                            DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                                if (!isTrashed) {
                                    DropdownMenuItem(
                                        text = { Text("复制任务") },
                                        leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                                        onClick = {
                                            showMoreMenu = false
                                            scope.launch {
                                                vm.repo.duplicateTask(taskId)
                                                vm.showMessage("已复制任务")
                                                onBack()
                                            }
                                        }
                                    )
                                }
                                if (!isNote) {
                                    if (existingTask?.status == TaskStatus.TODO) {
                                        DropdownMenuItem(
                                            text = { Text("开始专注") },
                                            leadingIcon = { Icon(Icons.Default.Timer, contentDescription = null) },
                                            onClick = {
                                                showMoreMenu = false
                                                guardTaskActionWithDraftPrereqs("开启专注") {
                                                    showFocusModePicker = true
                                                }
                                            }
                                        )
                                    }
                                    if (!isTrashed && !isArchived) {
                                        DropdownMenuItem(
                                            text = { Text("排入日程（时间盒）") },
                                            leadingIcon = { Icon(Icons.Default.EventAvailable, contentDescription = null) },
                                            onClick = {
                                                showMoreMenu = false
                                                showQuickTimeboxDialog = true
                                            }
                                        )
                                    }
                                }
                                if (!isTrashed) {
                                    DropdownMenuItem(
                                        text = { Text("存为模板") },
                                        leadingIcon = { Icon(Icons.Default.BookmarkAdd, contentDescription = null) },
                                        onClick = { showMoreMenu = false; showSaveTemplateDialog = true }
                                    )
                                }
                                if (isTrashed) {
                                    DropdownMenuItem(
                                        text = { Text("恢复任务") },
                                        leadingIcon = { Icon(Icons.Default.RestoreFromTrash, contentDescription = null) },
                                        onClick = {
                                            showMoreMenu = false
                                            vm.restoreTaskFromTrash(taskId)
                                            onBack()
                                        }
                                    )
                                } else {
                                    DropdownMenuItem(
                                        text = { Text(if (isArchived) "取消归档" else "归档任务") },
                                        leadingIcon = { Icon(Icons.Default.Archive, contentDescription = null) },
                                        onClick = {
                                            showMoreMenu = false
                                            scope.launch {
                                                if (isArchived) vm.repo.restoreArchivedTask(taskId) else vm.repo.archiveTask(taskId)
                                                vm.showMessage(if (isArchived) "已恢复任务" else "已归档")
                                                onBack()
                                            }
                                        }
                                    )
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text(if (isTrashed) "彻底删除" else "移入回收站", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = {
                                        Icon(
                                            if (isTrashed) Icons.Default.DeleteForever else Icons.Default.Delete,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = {
                                        showMoreMenu = false
                                        if (isTrashed) {
                                            showPermanentDeleteConfirm = true
                                        } else if (!recurrenceRule.isNullOrBlank()) {
                                            showRecurringDelete = true
                                        } else {
                                            vm.deleteTaskWithUndo(taskId)
                                            onBack()
                                        }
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
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (isTrashed && taskId != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth().testTag("task_editor_trash_banner")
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
                            "该任务位于回收站中，请先恢复后再编辑",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                vm.restoreTaskFromTrash(taskId)
                                onBack()
                            }
                        ) { Text("恢复") }
                        TextButton(
                            onClick = { showPermanentDeleteConfirm = true }
                        ) { Text("彻底删除", color = MaterialTheme.colorScheme.error) }
                    }
                }
            } else if (isArchived && taskId != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth().testTag("task_editor_archived_banner")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.Archive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            "该任务已归档，子任务与时间盒处于只读状态",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                scope.launch {
                                    vm.repo.restoreArchivedTask(taskId)
                                    vm.showMessage("已恢复任务")
                                    onBack()
                                }
                            },
                            modifier = Modifier.testTag("task_editor_unarchive_btn")
                        ) { Text("取消归档") }
                    }
                }
            }

            // Task vs Note segmented toggle
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    enabled = !isTrashed,
                    selected = !isNote,
                    onClick = { isNote = false },
                    border = null,
                    colors = shichengTonalFilterChipColors(),
                    label = { Text("任务") },
                    leadingIcon = { Icon(Icons.Default.CheckCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                FilterChip(
                    enabled = !isTrashed,
                    selected = isNote,
                    onClick = { isNote = true },
                    border = null,
                    colors = shichengTonalFilterChipColors(),
                    label = { Text("笔记") },
                    leadingIcon = { Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
            }

            OutlinedTextField(
                value = title,
                onValueChange = { if (!isTrashed) title = it },
                readOnly = isTrashed,
                label = { Text(if (isNote) "笔记标题" else "任务标题") },
                placeholder = { Text(if (isNote) "输入笔记标题" else "输入任务标题") },
                singleLine = false,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth().testTag("task_title_input")
            )

            // Direct anti-procrastination action bar for existing unfinished tasks
            val openTask = existingTask
            if (taskId != null && !isNote && openTask != null && openTask.status == TaskStatus.TODO) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            guardTaskActionWithDraftPrereqs("开启 2 分钟秒杀") {
                                showTwoMinKillDialog = true
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 42.dp)
                            .testTag("task_editor_two_min_kill_btn")
                    ) {
                        Text("⚡ 2分钟秒杀", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = { showDetoxSheet = true },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 42.dp)
                            .testTag("task_editor_detox_btn")
                    ) {
                        Text("🩺 拖延急救", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = {
                            guardTaskActionWithDraftPrereqs("开启专注") {
                                showFocusModePicker = true
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(0.8f)
                            .heightIn(min = 42.dp)
                            .testTag("task_editor_quick_focus_btn")
                    ) {
                        Text("🍅 专注", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
            }

            // Compact quick-action attribute bar (tap any pill to open its sheet/dialog)
            val currentListName = remember(listId, lists) {
                if (listId == null) "收集箱" else lists.firstOrNull { it.id == listId }?.name ?: "收集箱"
            }
            val currentSectionName = remember(sectionId, listSections) {
                sectionId?.let { id -> listSections.firstOrNull { it.id == id }?.name }
            }
            val listChipLabel = if (currentSectionName != null) "$currentListName · $currentSectionName" else currentListName
            val dueChipLabel = dueAt?.let { DateTimeUtil.formatTaskDue(it, isAllDay) } ?: "截止日期"
            val recurrenceChipLabel = if (!recurrenceRule.isNullOrBlank()) RecurrenceEngine.humanSummary(recurrenceRule) else "重复"
            val reminderChipLabel = when {
                draftReminders.isEmpty() -> "提醒"
                draftReminders.size == 1 -> formatReminderLabel(draftReminders.first())
                else -> "${draftReminders.size}个提醒"
            }
            val quadrantChipLabel = if (quadrant != TaskQuadrant.UNASSIGNED) TaskQuadrant.label(quadrant) else "四象限"
            val tagsChipLabel = when {
                selectedTags.isEmpty() -> "标签"
                selectedTags.size == 1 -> "#${selectedTags.first()}"
                else -> "#${selectedTags.first()} +${selectedTags.size - 1}"
            }
            val explicitExcluded = if (taskId != null) {
                taskId in prefs.focusGoalExcludedTaskIds
            } else {
                draftExcludeFromFocusGoal
            }
            val matchedKeyword = if (!isNote) {
                FocusGoalFilter.matchingExcludedKeyword(
                    title = title.ifBlank { existingTask?.title.orEmpty() },
                    tagsCsv = selectedTags.joinToString(","),
                    excludedKeywords = prefs.focusGoalExcludedKeywords
                )
            } else null

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    enabled = !isTrashed,
                    selected = listId != null || sectionId != null,
                    onClick = { showListPickerSheet = true },
                    border = null,
                    colors = shichengTonalFilterChipColors(),
                    leadingIcon = { Icon(Icons.Default.List, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(listChipLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("task_attr_list_btn")
                )
                if (!isNote) {
                    FilterChip(
                        enabled = !isTrashed,
                        selected = dueAt != null,
                        onClick = { showWheelPicker = true },
                        border = null,
                        colors = shichengTonalFilterChipColors(),
                        leadingIcon = { Icon(Icons.Default.Event, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        trailingIcon = if (dueAt != null && !isTrashed) {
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
                        modifier = Modifier.testTag("task_due_button")
                    )
                    FilterChip(
                        enabled = !isTrashed,
                        selected = !recurrenceRule.isNullOrBlank(),
                        onClick = { showRecurrenceDialog = true },
                        border = null,
                        colors = shichengTonalFilterChipColors(),
                        leadingIcon = { Icon(Icons.Default.Repeat, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(recurrenceChipLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("task_attr_recurrence_btn")
                    )
                    FilterChip(
                        enabled = !isTrashed,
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
                        modifier = Modifier.testTag("task_attr_reminder_btn")
                    )
                }
                if (!isNote) {
                    val qColor = taskQuadrantAccentColor(quadrant)
                    FilterChip(
                        enabled = !isTrashed,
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
                        modifier = Modifier.testTag("task_attr_quadrant_btn")
                    )
                }
                FilterChip(
                    enabled = !isTrashed,
                    selected = selectedTags.isNotEmpty(),
                    onClick = { showTagPickerSheet = true },
                    border = null,
                    colors = shichengTonalFilterChipColors(),
                    leadingIcon = { Icon(Icons.Default.Tag, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(tagsChipLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("task_attr_tags_btn")
                )
                if (!isNote) {
                    FilterChip(
                        enabled = !isTrashed,
                        selected = estimatedPomodoros > 0,
                        onClick = { showPomoEstimateSheet = true },
                        border = null,
                        colors = shichengTonalFilterChipColors(),
                        leadingIcon = { Icon(Icons.Default.Timer, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(if (estimatedPomodoros > 0) "🍅 ${estimatedPomodoros}个" else "预估番茄") },
                        modifier = Modifier.testTag("task_attr_pomo_btn")
                    )
                    FilterChip(
                        enabled = !isTrashed,
                        selected = progress > 0,
                        onClick = { showProgressSheet = true },
                        border = null,
                        colors = shichengTonalFilterChipColors(),
                        leadingIcon = { Icon(Icons.Default.DonutLarge, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(if (progress > 0) "进度 $progress%" else "进度") },
                        modifier = Modifier.testTag("task_attr_progress_btn")
                    )
                    FilterChip(
                        enabled = !isTrashed,
                        selected = woopPlan.isNotBlank(),
                        onClick = { showWoopSheet = true },
                        border = null,
                        colors = shichengTonalFilterChipColors(),
                        leadingIcon = { Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(if (woopPlan.isNotBlank()) "预案已设" else "卡点预案") },
                        modifier = Modifier.testTag("task_attr_woop_btn")
                    )
                    val editorTasksById = remember(allTasks) { allTasks.associateBy { it.id } }
                    val editorSubtasksById = remember(allSubtasks) { allSubtasks.associateBy { it.id } }
                    val editorCompletedIds = remember(completedRecords) {
                        com.example.core.TaskDependencyEngine.extractCompletedRecordIds(completedRecords)
                    }
                    val draftBlockingPrereqs = remember(prerequisiteIds, editorTasksById, editorSubtasksById, editorCompletedIds, today) {
                        prerequisiteIds.mapNotNull { pid ->
                            if (!com.example.core.TaskDependencyEngine.isNodeSatisfied(pid, editorTasksById, editorSubtasksById, editorCompletedIds, today)) {
                                com.example.core.TaskDependencyEngine.resolveNodeRef(pid, editorTasksById, editorSubtasksById)
                            } else null
                        }
                    }
                    val prereqChipLabel = when {
                        prerequisiteIds.isEmpty() -> "前置任务"
                        draftBlockingPrereqs.isEmpty() -> "前置已达成"
                        draftBlockingPrereqs.size == 1 -> "前置: ${draftBlockingPrereqs.first().displayTitle.take(8)}"
                        else -> "前置锁 (${draftBlockingPrereqs.size}项)"
                    }
                    FilterChip(
                        enabled = !isTrashed,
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
                        modifier = Modifier.testTag("task_attr_prerequisite_btn")
                    )
                }
                if (!isNote) {
                    val isExcluded = explicitExcluded || matchedKeyword != null
                    FilterChip(
                        selected = isExcluded,
                        onClick = {
                            if (matchedKeyword != null && !explicitExcluded) {
                                vm.showMessage("已匹配排除关键词「$matchedKeyword」，不计入今日专注目标")
                            } else if (taskId != null) {
                                scope.launch {
                                    vm.prefs.toggleTaskExcludedFromFocusGoal(taskId, !explicitExcluded)
                                    vm.showMessage(if (!explicitExcluded) "已设为不计入今日专注目标" else "已恢复计入今日专注目标")
                                }
                            } else {
                                draftExcludeFromFocusGoal = !draftExcludeFromFocusGoal
                                vm.showMessage(if (draftExcludeFromFocusGoal) "创建后将不计入今日专注目标" else "创建后将计入今日专注目标")
                            }
                        },
                        border = null,
                        colors = shichengTonalFilterChipColors(),
                        leadingIcon = { Icon(Icons.Default.TrackChanges, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(if (isExcluded) "不计专注目标" else "计入专注目标") },
                        modifier = Modifier.testTag("task_editor_exclude_focus_goal_switch")
                    )
                }
            }

            // Prerequisite lock / downstream unlock summary banner
            if (!isNote) {
                val liveBlocking = remember(prerequisiteIds, allTasksById, allSubtasksById, completedRecordIds, today) {
                    prerequisiteIds.mapNotNull { pid ->
                        if (!com.example.core.TaskDependencyEngine.isNodeSatisfied(pid, allTasksById, allSubtasksById, completedRecordIds, today)) {
                            com.example.core.TaskDependencyEngine.resolveNodeRef(pid, allTasksById, allSubtasksById)
                        } else null
                    }
                }
                val downstreamNodes = remember(taskId, allTasks, allSubtasks, prereqMap) {
                    if (taskId != null) {
                        com.example.core.TaskDependencyEngine.downstreamDependentNodes(taskId, allTasks, allSubtasks, prereqMap)
                    } else emptyList()
                }
                if (liveBlocking.isNotEmpty() && (existingTask == null || existingTask?.status == TaskStatus.TODO)) {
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
                                    text = "需先完成：" + liveBlocking.joinToString("、") { it.displayLabel },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            val firstBlock = liveBlocking.first()
                            FilledTonalButton(
                                onClick = {
                                    onStartFocusForTask(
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
                if (downstreamNodes.isNotEmpty() && existingTask?.status == TaskStatus.TODO) {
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
            }

            OutlinedTextField(
                value = content,
                onValueChange = { if (!isTrashed) content = it },
                readOnly = isTrashed,
                label = { Text("备注 / 正文") },
                minLines = 2,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth().testTag("task_content_input")
            )

            // Subtasks section (available once task exists)
            if (taskId != null && !isNote) {
                val parentAllowsSubtaskSwipe = existingTask?.status == TaskStatus.TODO || existingTask?.status == TaskStatus.DONE
                val haptic = LocalHapticFeedback.current
                var localSubtasks by remember { mutableStateOf(subtasks) }
                var draggingSubtaskId by remember { mutableStateOf<Long?>(null) }
                var dragOffsetY by remember { mutableFloatStateOf(0f) }
                val rowHeightsPx = remember { mutableStateMapOf<Long, Float>() }
                LaunchedEffect(subtasks) {
                    if (draggingSubtaskId == null) {
                        localSubtasks = subtasks
                    }
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "子任务（${subtasks.count { it.isDone }}/${subtasks.size}）",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (localSubtasks.isNotEmpty() && !isSubtasksReadOnly) {
                            Text(
                                text = if (localSubtasks.size >= 2) "拖左侧排序 · 左右滑/长按操作" else "左右滑/长按快捷操作",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (localSubtasks.isEmpty() && !isSubtasksReadOnly) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("task_editor_first_step_helper")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "不知从何下手？先写下 2 分钟能开干的「最小第一步」",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    com.example.core.MotivationEngine.FIRST_STEP_TEMPLATES.forEachIndexed { idx, tpl ->
                                        AssistChip(
                                            onClick = {
                                                scope.launch {
                                                    tpl.steps.forEach { step ->
                                                        vm.repo.addSubtask(taskId, step)
                                                    }
                                                    vm.showMessage("已填入「${tpl.label}」拆解步骤，先从第一步开始吧")
                                                }
                                            },
                                            label = { Text("${tpl.emoji} ${tpl.label}", style = MaterialTheme.typography.labelSmall) },
                                            modifier = Modifier.testTag("task_editor_first_step_tpl_$idx")
                                        )
                                    }
                                }
                            }
                        }
                    }
                    localSubtasks.forEach { sub ->
                        key(sub.id) {
                            val isDragging = draggingSubtaskId == sub.id
                            val canSwipeSubtask = parentAllowsSubtaskSwipe && !sub.isDone && draggingSubtaskId == null
                            val subRems = remember(sub.remindersCsv, sub.reminderTimeHm) {
                                TaskReminderEngine.decodeRemindersCsv(sub.remindersCsv, sub.reminderTimeHm, sub.taskId)
                            }
                            val subQColor = taskQuadrantAccentColor(sub.effectiveQuadrant())
                            val subStripeColor = if (sub.isDone) null else subQColor
                            val subTags = remember(sub.tagsCsv) { ShichengRepository.parseTagNames(sub.tagsCsv) }
                            val subNow = remember { System.currentTimeMillis() }
                            val subDueLabel = remember(sub.dueAt, sub.isAllDay) {
                                sub.dueAt?.let { DateTimeUtil.formatTaskDue(it, sub.isAllDay) }
                            }
                            val subIsOverdue = !sub.isDone && sub.dueAt != null && (
                                if (sub.isAllDay) DateTimeUtil.fromMillis(sub.dueAt) < today else sub.dueAt < subNow
                            )
                            val subIsDueToday = !sub.isDone && sub.dueAt != null && DateTimeUtil.fromMillis(sub.dueAt) == today && !subIsOverdue

                            val latestConfirmSubSwipe by rememberUpdatedState<(SwipeToDismissBoxValue) -> Boolean> { dir ->
                                if (!canSwipeSubtask) return@rememberUpdatedState false
                                val action = when (dir) {
                                    SwipeToDismissBoxValue.StartToEnd -> prefs.swipeRightAction
                                    SwipeToDismissBoxValue.EndToStart -> prefs.swipeLeftAction
                                    else -> SwipeAction.NONE
                                }
                                when (action) {
                                    SwipeAction.COMPLETE -> {
                                        vm.toggleSubtaskCompletion(sub, markDoneOverride = true)
                                        false
                                    }
                                    SwipeAction.FOCUS_5_MIN -> {
                                        onStartFocusForTask(
                                            TaskFocusLaunchRequest(
                                                taskId = FocusGoalFilter.encodeSubtaskFocusId(sub.id),
                                                taskTitle = sub.title.ifBlank { "专注子任务" },
                                                mode = TaskFocusLaunchMode.MICRO_5_MIN,
                                                countdownMinutes = 5
                                            )
                                        )
                                        false
                                    }
                                    SwipeAction.POSTPONE_TOMORROW -> {
                                        val plan = com.example.core.TaskScheduleEngine.computeSwipePostponePlan(
                                            currentDueAt = sub.dueAt,
                                            currentIsAllDay = sub.isAllDay,
                                            today = today
                                        )
                                        scope.launch {
                                            vm.repo.updateSubtask(sub.copy(dueAt = plan.targetDueAtMillis, isAllDay = plan.targetIsAllDay))
                                            val toast = if (plan.isTomorrow) {
                                                "已推迟至明天：${sub.title}"
                                            } else {
                                                "已顺延至 ${plan.targetDate.month}/${plan.targetDate.day}：${sub.title}"
                                            }
                                            vm.showMessage(toast)
                                        }
                                        false
                                    }
                                    SwipeAction.DELETE -> {
                                        scope.launch {
                                            vm.repo.deleteSubtask(sub.id)
                                            vm.showMessage("已删除子任务：${sub.title}")
                                        }
                                        false
                                    }
                                    SwipeAction.NONE -> false
                                }
                            }
                            val dismissState = rememberSwipeToDismissBoxState(
                                confirmValueChange = { dir -> latestConfirmSubSwipe(dir) }
                            )
                            SwipeToDismissBox(
                                state = dismissState,
                                enableDismissFromStartToEnd = canSwipeSubtask && prefs.swipeRightAction != SwipeAction.NONE,
                                enableDismissFromEndToStart = canSwipeSubtask && prefs.swipeLeftAction != SwipeAction.NONE,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .zIndex(if (isDragging) 10f else 0f)
                                    .onSizeChanged { size ->
                                        rowHeightsPx[sub.id] = size.height.toFloat().coerceAtLeast(48f)
                                    }
                                    .graphicsLayer {
                                        if (isDragging) {
                                            translationY = dragOffsetY
                                            scaleX = 1.02f
                                            scaleY = 1.02f
                                            shadowElevation = 12f
                                        }
                                    },
                                backgroundContent = {
                                    TaskSwipeActionBackground(
                                        direction = dismissState.dismissDirection,
                                        rightAction = prefs.swipeRightAction,
                                        leftAction = prefs.swipeLeftAction
                                    )
                                }
                            ) {
                                EditorialSurfaceCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            enabled = draggingSubtaskId == null,
                                            onClick = { onOpenSubtaskEditor(sub.id) },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                subtaskActionTarget = sub
                                            }
                                        )
                                        .testTag("subtask_row_${sub.id}"),
                                    containerColor = if (isDragging) {
                                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.88f)
                                    } else {
                                        atmosphere.cardSurface
                                    },
                                    accentColor = subStripeColor
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (localSubtasks.size >= 2 && !isSubtasksReadOnly) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(width = 26.dp, height = 40.dp)
                                                    .pointerInput(sub.id) {
                                                        detectDragGestures(
                                                            onDragStart = {
                                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                draggingSubtaskId = sub.id
                                                                dragOffsetY = 0f
                                                            },
                                                            onDrag = { change, dragAmount ->
                                                                change.consume()
                                                                dragOffsetY += dragAmount.y
                                                                val curIdx = localSubtasks.indexOfFirst { it.id == sub.id }
                                                                if (curIdx >= 0 && curIdx < localSubtasks.lastIndex) {
                                                                    val nextItem = localSubtasks[curIdx + 1]
                                                                    val nextH = rowHeightsPx[nextItem.id] ?: 110f
                                                                    if (dragOffsetY > nextH * 0.52f) {
                                                                        val mutable = localSubtasks.toMutableList()
                                                                        val moved = mutable.removeAt(curIdx)
                                                                        mutable.add(curIdx + 1, moved)
                                                                        localSubtasks = mutable
                                                                        dragOffsetY -= nextH
                                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    }
                                                                }
                                                                val refreshedIdx = localSubtasks.indexOfFirst { it.id == sub.id }
                                                                if (refreshedIdx > 0) {
                                                                    val prevItem = localSubtasks[refreshedIdx - 1]
                                                                    val prevH = rowHeightsPx[prevItem.id] ?: 110f
                                                                    if (dragOffsetY < -prevH * 0.52f) {
                                                                        val mutable = localSubtasks.toMutableList()
                                                                        val moved = mutable.removeAt(refreshedIdx)
                                                                        mutable.add(refreshedIdx - 1, moved)
                                                                        localSubtasks = mutable
                                                                        dragOffsetY += prevH
                                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    }
                                                                }
                                                            },
                                                            onDragEnd = {
                                                                val finalOrder = localSubtasks
                                                                draggingSubtaskId = null
                                                                dragOffsetY = 0f
                                                                scope.launch {
                                                                    finalOrder.forEachIndexed { idx, item ->
                                                                        if (item.sortOrder != idx) {
                                                                            vm.repo.updateSubtask(item.copy(sortOrder = idx))
                                                                        }
                                                                    }
                                                                }
                                                            },
                                                            onDragCancel = {
                                                                draggingSubtaskId = null
                                                                dragOffsetY = 0f
                                                                localSubtasks = subtasks
                                                            }
                                                        )
                                                    }
                                                    .testTag("subtask_drag_handle_${sub.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.DragIndicator,
                                                    contentDescription = "拖动子任务排序",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isDragging) 0.95f else 0.45f),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        val subEncodedId = FocusGoalFilter.encodeSubtaskFocusId(sub.id)
                                        val subBlocking = remember(sub.id, sub.isDone, allTasksById, allSubtasksById, prereqMap, completedRecordIds, today) {
                                            if (sub.isDone || prereqMap.isEmpty()) emptyList()
                                            else com.example.core.TaskDependencyEngine.blockingPrerequisitesForNode(
                                                nodeId = subEncodedId,
                                                tasksById = allTasksById,
                                                subtasksById = allSubtasksById,
                                                prerequisitesMap = prereqMap,
                                                completedRecordIds = completedRecordIds,
                                                today = today
                                            )
                                        }
                                        val subLocked = !sub.isDone && subBlocking.isNotEmpty()
                                        if (subLocked) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f))
                                                    .clickable {
                                                        vm.checkTaskUnlockedOrPrompt(subEncodedId, "完成此子任务")
                                                    }
                                                    .testTag("subtask_lock_${sub.id}")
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
                                                onToggle = {
                                                    if (isSubtasksReadOnly) {
                                                        vm.showMessage(if (isTrashed) "该任务位于回收站中，请先恢复后再操作子任务" else "该任务已归档，请先取消归档后再操作子任务")
                                                    } else {
                                                        vm.toggleSubtaskCompletion(sub)
                                                    }
                                                },
                                                accentColor = MaterialTheme.colorScheme.secondary,
                                                uncheckedBorderColor = subQColor ?: MaterialTheme.colorScheme.outline,
                                                modifier = Modifier.testTag("subtask_check_${sub.id}")
                                            )
                                        }
                                        Spacer(Modifier.width(4.dp))
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .alpha(if (sub.isDone) 0.62f else 1f)
                                        ) {
                                            Text(
                                                text = sub.title.ifBlank { "(无标题子任务)" },
                                                style = MaterialTheme.typography.bodyLarge.copy(
                                                    fontWeight = FontWeight.Medium,
                                                    textDecoration = if (sub.isDone) TextDecoration.LineThrough else TextDecoration.None
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (subLocked) {
                                                Spacer(Modifier.height(3.dp))
                                                val lockLabel = if (subBlocking.size == 1) {
                                                    "🔒 先完成：${subBlocking.first().displayTitle}"
                                                } else {
                                                    "🔒 先完成：${subBlocking.first().displayTitle} 等${subBlocking.size}项"
                                                }
                                                Text(
                                                    text = lockLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.secondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (subDueLabel != null || !sub.recurrenceRule.isNullOrBlank() || subRems.isNotEmpty()) {
                                                Spacer(Modifier.height(4.dp))
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    subDueLabel?.let { label ->
                                                        Text(
                                                            text = label,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = if (subIsOverdue || subIsDueToday) FontWeight.SemiBold else FontWeight.Normal,
                                                            color = when {
                                                                subIsOverdue -> MaterialTheme.colorScheme.error
                                                                subIsDueToday -> MaterialTheme.colorScheme.primary
                                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                            }
                                                        )
                                                    }
                                                    if (!sub.recurrenceRule.isNullOrBlank()) {
                                                        Text(
                                                            text = "↻ ${RecurrenceEngine.humanSummary(sub.recurrenceRule)}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    if (subRems.isNotEmpty()) {
                                                        Text(
                                                            text = "${subRems.size}个提醒",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                            if (sub.progress > 0 || subTags.isNotEmpty()) {
                                                Spacer(Modifier.height(5.dp))
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    if (sub.progress > 0) {
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                                        ) {
                                                            Text(
                                                                "${sub.progress}%",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                                            )
                                                        }
                                                    }
                                                    subTags.take(3).forEach { tag ->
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
                                    }
                                }
                            }
                        }
                    }
                    if (!isSubtasksReadOnly) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = newSubtaskTitle,
                                onValueChange = { newSubtaskTitle = it },
                                placeholder = { Text(if (subtasks.isEmpty()) "写下 2 分钟能开干的最小第一步…" else "添加子任务") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalButton(
                                enabled = newSubtaskTitle.trim().isNotEmpty(),
                                onClick = {
                                    val s = newSubtaskTitle.trim()
                                    newSubtaskTitle = ""
                                    scope.launch { vm.repo.addSubtask(taskId, s) }
                                }
                            ) { Text("添加") }
                        }
                    }
                }
            }

            // Draft subtasks section when creating a new task
            if (taskId == null && !isNote) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (draftSubtaskTitles.isEmpty()) "子任务" else "子任务（已预填 ${draftSubtaskTitles.size} 条）",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (draftSubtaskTitles.isNotEmpty()) {
                            Text(
                                text = "保存任务时一并创建",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    draftSubtaskTitles.forEachIndexed { idx, subTitle ->
                        EditorialSurfaceCard(
                            containerColor = atmosphere.cardSurface,
                            cornerRadius = 14.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SubdirectoryArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = subTitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        draftSubtaskTitles = draftSubtaskTitles.filterIndexed { i, _ -> i != idx }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "移除预填子任务",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newSubtaskTitle,
                            onValueChange = { newSubtaskTitle = it },
                            placeholder = { Text(if (draftSubtaskTitles.isEmpty()) "顺手拆解第一步子任务（选填）" else "继续添加子任务") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("task_draft_subtask_input")
                        )
                        FilledTonalButton(
                            enabled = newSubtaskTitle.trim().isNotEmpty(),
                            onClick = {
                                val s = newSubtaskTitle.trim()
                                newSubtaskTitle = ""
                                draftSubtaskTitles = draftSubtaskTitles + s
                            },
                            modifier = Modifier.testTag("task_draft_subtask_add_btn")
                        ) { Text("添加") }
                    }
                }
            }

            // Attachments section (Images via Photo Picker, Files via SAF, Audio via MediaRecorder)
            if (taskId != null) {
                TaskAttachmentsSection(
                    vm = vm,
                    taskId = taskId,
                    attachments = attachments,
                    onOpenImageCrop = onOpenImageCrop,
                    readOnly = isTrashed
                )
            } else {
                Text(
                    "保存任务后即可添加图片、文件与语音附件。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            existingTask?.let { saved ->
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
                                DateTimeUtil.formatFullDateTime(saved.createdAt),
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
                                DateTimeUtil.formatFullDateTime(saved.updatedAt),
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

    if (showFocusModePicker && taskId != null) {
        val resolvedTitle = title.ifBlank { existingTask?.title.orEmpty() }
        val isExcluded = FocusGoalFilter.isTaskExcludedFromDailyGoal(
            taskId = taskId,
            title = resolvedTitle,
            tagsCsv = selectedTags.joinToString(","),
            excludedTaskIds = prefs.focusGoalExcludedTaskIds,
            excludedKeywords = prefs.focusGoalExcludedKeywords
        )
        TaskFocusModePickerSheet(
            taskId = taskId,
            taskTitle = resolvedTitle,
            pomodoroMinutes = prefs.focusPomodoroMinutes,
            isExcludedFromDailyGoal = isExcluded,
            onDismiss = { showFocusModePicker = false },
            onLaunch = { req ->
                showFocusModePicker = false
                onStartFocusForTask(req)
            }
        )
    }

    if (showBatchAddSheet) {
        BatchTaskQuickAddSheet(
            today = today,
            lists = lists,
            initialListId = listId,
            onCreateBatch = { drafts, targetListId ->
                scope.launch {
                    val savedIds = vm.repo.batchCreateTasks(
                        tasks = drafts.map { d ->
                            TaskEntity(
                                title = d.title,
                                listId = targetListId,
                                dueAt = d.dueAt,
                                isAllDay = d.isAllDay,
                                priority = d.priority,
                                tagsCsv = d.tagsCsv
                            )
                        },
                        defaultReminderOffsetMinutes = prefs.defaultReminderOffsetMinutes.takeIf { it >= 0 }
                    )
                    val estEntries = buildMap<Long, Int> {
                        savedIds.forEachIndexed { idx, savedId ->
                            val est = drafts.getOrNull(idx)?.estimatedPomodoros ?: 0
                            if (est > 0) put(savedId, est)
                        }
                    }
                    if (estEntries.isNotEmpty()) {
                        vm.prefs.setTaskEstimatedPomodorosBatch(estEntries)
                    }
                    vm.showMessage("📝 已一键创建 ${savedIds.size} 项任务！")
                    onBack()
                }
            },
            onDismiss = { showBatchAddSheet = false }
        )
    }

    val liveOpenTask = existingTask
    if (showTwoMinKillDialog && taskId != null && liveOpenTask != null) {
        TwoMinuteKillDialog(
            task = liveOpenTask.copy(title = title.ifBlank { liveOpenTask.title }),
            onMarkCompleted = {
                if (isSaving || isTrashed || liveOpenTask.status != TaskStatus.TODO) return@TwoMinuteKillDialog
                if (!vm.checkTaskUnlockedWithDraftPrerequisitesOrPrompt(
                        rawNodeId = taskId,
                        draftDirectPrerequisiteIds = prerequisiteIds,
                        actionLabel = "完成此任务",
                        includeUndoneSubtaskPrerequisites = true
                    )
                ) {
                    return@TwoMinuteKillDialog
                }
                isSaving = true
                scope.launch {
                    try {
                        val effectiveTitle = title.trim().ifBlank { liveOpenTask.title.trim().ifBlank { "未命名任务" } }
                        if (hasUnsavedChanges) {
                            persistCurrentTaskDraft(effectiveTitle)
                        } else if (savedTaskDirectPrereqs != prerequisiteIds) {
                            vm.syncTaskPrerequisitesNow(taskId, prerequisiteIds, allSubtasksById)
                            initialPrerequisiteIds = prerequisiteIds
                        }
                        val msg = vm.repo.toggleTaskCompletion(taskId)
                        if (msg != null && msg.startsWith("🔒")) {
                            vm.showMessage(msg)
                            return@launch
                        }
                        vm.showMessage(msg ?: "⚡ 已完成「$effectiveTitle」")
                        onBack()
                    } finally {
                        isSaving = false
                    }
                }
            },
            onEscalateToFiveMinFocus = {
                guardTaskActionWithDraftPrereqs("开启专注") {
                    onStartFocusForTask(
                        TaskFocusLaunchRequest(
                            taskId = taskId,
                            taskTitle = title.ifBlank { liveOpenTask.title }.ifBlank { "破冰任务" },
                            mode = com.example.system.TaskFocusLaunchMode.MICRO_5_MIN,
                            countdownMinutes = 5
                        )
                    )
                }
            },
            onDismiss = { showTwoMinKillDialog = false }
        )
    }

    if (showDetoxSheet && taskId != null && liveOpenTask != null) {
        ProcrastinationDetoxSheet(
            task = liveOpenTask.copy(title = title.ifBlank { liveOpenTask.title }),
            postponeCount = postponeMap[taskId] ?: 0,
            onAddMinimalFirstStep = { firstStepTitle ->
                scope.launch {
                    vm.repo.addSubtask(taskId, firstStepTitle)
                    vm.prefs.clearTaskPostponeCount(taskId)
                    vm.showMessage("🧩 已拆出 2 分钟起手动作，拖延阻力已解除！")
                }
            },
            onStartFiveMinFocus = {
                guardTaskActionWithDraftPrereqs("开启专注") {
                    scope.launch { vm.prefs.clearTaskPostponeCount(taskId) }
                    onStartFocusForTask(
                        TaskFocusLaunchRequest(
                            taskId = taskId,
                            taskTitle = title.ifBlank { liveOpenTask.title }.ifBlank { "破冰任务" },
                            mode = com.example.system.TaskFocusLaunchMode.MICRO_5_MIN,
                            countdownMinutes = 5
                        )
                    )
                }
            },
            onStartTwoMinKill = {
                guardTaskActionWithDraftPrereqs("开启 2 分钟秒杀") {
                    showTwoMinKillDialog = true
                }
            },
            onStartBoredWhiteNoiseFocus = {
                guardTaskActionWithDraftPrereqs("开启专注") {
                    scope.launch { vm.prefs.clearTaskPostponeCount(taskId) }
                    onStartFocusForTask(
                        TaskFocusLaunchRequest(
                            taskId = taskId,
                            taskTitle = title.ifBlank { liveOpenTask.title }.ifBlank { "轻番茄任务" },
                            mode = com.example.system.TaskFocusLaunchMode.COUNTDOWN,
                            countdownMinutes = 10,
                            enableWhiteNoise = true
                        )
                    )
                }
            },
            onDeferToTomorrow = {
                val hadUnsavedBefore = hasUnsavedChanges
                scope.launch {
                    val baseDueAt = existingTask?.dueAt ?: dueAt
                    val baseIsAllDay = if (baseDueAt == null) true else (existingTask?.isAllDay ?: isAllDay)
                    val plan = com.example.core.TaskScheduleEngine.computeSwipePostponePlan(
                        currentDueAt = baseDueAt,
                        currentIsAllDay = baseIsAllDay,
                        today = today
                    )
                    val updated = vm.repo.batchRescheduleTasksPreservingTime(
                        ids = setOf(taskId),
                        targetDate = plan.targetDate,
                        defaultAllDayHour = 9
                    )
                    if (updated > 0) {
                        val refreshed = vm.repo.getTaskById(taskId)
                        dueAt = refreshed?.dueAt ?: plan.targetDueAtMillis
                        isAllDay = refreshed?.isAllDay ?: plan.targetIsAllDay
                        existingTask = refreshed ?: existingTask?.copy(dueAt = plan.targetDueAtMillis, isAllDay = plan.targetIsAllDay)
                        if (!hadUnsavedBefore) syncFingerprintAfterDirectPersist = true
                        val toast = if (plan.isTomorrow) {
                            "🪫 已温柔顺延至明天，今晚好好休息充电"
                        } else {
                            "🪫 已温柔顺延至 ${plan.targetDate.month}/${plan.targetDate.day}"
                        }
                        vm.showMessage(toast)
                    } else {
                        vm.showMessage("当前任务状态不可顺延")
                    }
                }
            },
            onReleaseToSomeday = {
                val hadUnsavedBefore = hasUnsavedChanges
                scope.launch {
                    vm.repo.batchRescheduleTasks(setOf(taskId), null, isAllDay = false)
                    vm.prefs.clearTaskPostponeCount(taskId)
                    dueAt = null
                    isAllDay = false
                    recurrenceRule = null
                    draftReminders = draftReminders.filterNot { TaskReminderEngine.dependsOnDueDate(it) }
                    existingTask = existingTask?.copy(
                        dueAt = null,
                        isAllDay = false,
                        recurrenceRule = null,
                        recurrenceAnchorDate = null
                    )
                    if (!hadUnsavedBefore) syncFingerprintAfterDirectPersist = true
                    vm.showMessage("🍃 已放回待定，轻装前行")
                }
            },
            onDismiss = { showDetoxSheet = false }
        )
    }

    if (showQuickTimeboxDialog && taskId != null) {
        val estDur = ((estimatedPomodoros.takeIf { it > 0 } ?: 1) * prefs.focusPomodoroMinutes).coerceIn(25, 120)
        QuickTimeboxTaskDialog(
            taskTitle = title.ifBlank { existingTask?.title.orEmpty() },
            taskDueAt = dueAt,
            today = today,
            defaultDurationMinutes = estDur,
            events = events,
            busyBlocks = busyBlocks,
            courses = courses,
            periodTimes = periodTimes,
            semesterStartDateIso = prefs.semesterStartDateIso,
            dailyRoutineJson = prefs.dailyRoutineJson,
            onDismiss = { showQuickTimeboxDialog = false },
            onConfirm = { date, startMin, endMin ->
                showQuickTimeboxDialog = false
                scope.launch {
                    val effectiveTitle = title.trim().ifBlank { existingTask?.title.orEmpty() }
                    val ev = CalendarEventEntity(
                        title = com.example.core.TimeboxEventUtil.formatTitle(effectiveTitle),
                        startTime = date.toMillisAt(startMin / 60, startMin % 60),
                        endTime = date.toMillisAt(endMin / 60, endMin % 60),
                        isAllDay = false,
                        notes = com.example.core.TimeboxEventUtil.formatNotes(taskId),
                        reminderOffsetsCsv = "5"
                    )
                    val savedId = vm.repo.saveEvent(ev)
                    vm.repo.getEventById(savedId)?.let { vm.systemCalendarSync.writeBackIfEnabled(it) }
                    val slotLabel = com.example.core.TimeboxSlot(startMin, endMin).formatRange()
                    vm.showMessage("已将「${effectiveTitle.ifBlank { "任务" }}」排入 ${date.month}/${date.day} $slotLabel")
                }
            }
        )
    }

    if (showWheelPicker) {
        WheelDateTimePickerDialog(
            title = "选择截止时间",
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
            dueAt = dueAt,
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

    if (showSaveTemplateDialog && taskId != null) {
        SimpleInputDialog(
            title = "存为任务模板",
            label = "模板名称",
            initialValue = title.ifBlank { "我的模板" },
            onDismiss = { showSaveTemplateDialog = false },
            onConfirm = { name ->
                showSaveTemplateDialog = false
                scope.launch {
                    vm.repo.saveTaskAsTemplate(taskId, name)
                        .onSuccess { vm.showMessage("已存为模板「$name」") }
                        .onFailure { vm.showMessage(it.message ?: "存模板失败") }
                }
            }
        )
    }

    if (showPermanentDeleteConfirm && taskId != null) {
        val delayDays = prefs.trashPurgeDelayDays
        val msg = if (delayDays > 0) {
            "确定从回收站清除该任务？清除后将先隐藏保留 $delayDays 天，到期后自动彻底清理。已获得的拾光豆与成就进度不受影响。"
        } else {
            "确定立即永久删除该任务及其子任务与附件？此操作无法撤销，但已获得的拾光豆与成就进度不受影响。"
        }
        ConfirmDialog(
            title = if (delayDays > 0) "清除回收站任务" else "彻底删除任务",
            message = msg,
            confirmText = if (delayDays > 0) "确认清除" else "彻底删除",
            isDestructive = true,
            onDismiss = { showPermanentDeleteConfirm = false },
            onConfirm = {
                showPermanentDeleteConfirm = false
                vm.permanentlyDeleteTask(taskId)
                onBack()
            }
        )
    }

    if (showRecurringDelete && taskId != null) {
        RecurringDeleteScopeDialog(
            title = "删除重复任务",
            onDismiss = { showRecurringDelete = false },
            onSelectScope = { scopeInt ->
                showRecurringDelete = false
                val inst = dueAt?.let { DateTimeUtil.fromMillis(it) } ?: DateTimeUtil.today()
                scope.launch {
                    val res = vm.repo.deleteRecurringTaskScope(taskId, inst, scopeInt)
                    if (res.trashedSnapshot != null) {
                        vm.showUndo(res.trashedSnapshot)
                    } else if (res.message != null) {
                        vm.showMessage(res.message)
                    }
                    if (res.ok) onBack()
                }
            }
        )
    }

    if (showListPickerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showListPickerSheet = false },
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
                Text("所属清单", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = listId == null,
                        onClick = { listId = null; sectionId = null },
                        border = null,
                        colors = shichengTonalFilterChipColors(),
                        label = { Text("收集箱") }
                    )
                    lists.filter { !it.isDefault }.forEach { l ->
                        FilterChip(
                            selected = listId == l.id,
                            onClick = { listId = l.id; sectionId = null },
                            border = null,
                            colors = shichengTonalFilterChipColors(),
                            label = { Text(l.name) }
                        )
                    }
                }
                if (listSections.isNotEmpty()) {
                    HorizontalDivider()
                    Text("清单分组", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = sectionId == null,
                            onClick = { sectionId = null },
                            border = null,
                            colors = shichengTonalFilterChipColors(),
                            label = { Text("未分组") }
                        )
                        listSections.forEach { sec ->
                            FilterChip(
                                selected = sectionId == sec.id,
                                onClick = { sectionId = sec.id },
                                border = null,
                                colors = shichengTonalFilterChipColors(),
                                label = { Text(sec.name) }
                            )
                        }
                    }
                }
            }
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
                    val optionColor = taskQuadrantAccentColor(q)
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

    if (showPomoEstimateSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPomoEstimateSheet = false },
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
                    Text("预估番茄数", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (estimatedPomodoros > 0) "约 ${estimatedPomodoros * prefs.focusPomodoroMinutes} 分钟" else "未设置",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0, 1, 2, 3, 4, 5, 6, 8, 10, 12).forEach { count ->
                        FilterChip(
                            selected = estimatedPomodoros == count,
                            onClick = {
                                estimatedPomodoros = count
                                showPomoEstimateSheet = false
                            },
                            border = null,
                            colors = shichengTonalFilterChipColors(),
                            label = { Text(if (count == 0) "不设" else "${count} 🍅") },
                            modifier = Modifier.testTag("task_est_pomo_$count")
                        )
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

    if (showWoopSheet) {
        ModalBottomSheet(
            onDismissRequest = { showWoopSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("🛡️ 卡点预案（WOOP 障碍应对）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = "如果专注此任务时想刷手机或卡壳，专注中断拦截页会立刻用这句话提醒你：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = woopPlan,
                    onValueChange = { woopPlan = it },
                    placeholder = { Text("例如：如果卡住了，我就先写下 3 个关键词，绝不打开短视频") },
                    singleLine = false,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("task_woop_plan_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    if (woopPlan.isNotBlank()) {
                        TextButton(onClick = { woopPlan = "" }) { Text("清空") }
                    }
                    Button(onClick = { showWoopSheet = false }) { Text("完成") }
                }
            }
        }
    }

    if (showPrerequisiteSheet) {
        PrerequisitePickerSheet(
            currentNodeId = taskId ?: -1L,
            currentParentTaskId = null,
            allTasks = allTasks,
            allSubtasks = allSubtasks,
            existingPrereqMap = prereqMap,
            selectedPrereqIds = prerequisiteIds,
            onUpdateSelected = { prerequisiteIds = it },
            onDismiss = { showPrerequisiteSheet = false }
        )
    }

    subtaskActionTarget?.let { sub ->
        ModalBottomSheet(
            onDismissRequest = { subtaskActionTarget = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
            ) {
                Text(
                    text = sub.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
                HorizontalDivider()
                if (!isSubtasksReadOnly) {
                    ListItem(
                        headlineContent = { Text(if (sub.isDone) "标为未完成" else "标记为已完成") },
                        leadingContent = {
                            Icon(
                                if (sub.isDone) Icons.Default.Replay else Icons.Default.CheckCircleOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        modifier = Modifier.clickable {
                            subtaskActionTarget = null
                            vm.toggleSubtaskCompletion(sub)
                        }
                    )
                }
                val parentIsActiveTodo = !isNote && (existingTask == null || existingTask?.status == TaskStatus.TODO || existingTask?.status == TaskStatus.DONE)
                if (!sub.isDone && parentIsActiveTodo) {
                    ListItem(
                        headlineContent = { Text("开始专注计时") },
                        leadingContent = { Icon(Icons.Default.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        modifier = Modifier.clickable {
                            subtaskActionTarget = null
                            if (vm.checkTaskUnlockedOrPrompt(FocusGoalFilter.encodeSubtaskFocusId(sub.id), "开启专注")) {
                                focusTargetSubtask = sub
                            }
                        }
                    )
                    ListItem(
                        headlineContent = { Text("⚡ 5 分钟微启动") },
                        leadingContent = { Icon(Icons.Default.Bolt, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        modifier = Modifier.clickable {
                            subtaskActionTarget = null
                            onStartFocusForTask(
                                TaskFocusLaunchRequest(
                                    taskId = FocusGoalFilter.encodeSubtaskFocusId(sub.id),
                                    taskTitle = sub.title.ifBlank { "专注子任务" },
                                    mode = TaskFocusLaunchMode.MICRO_5_MIN,
                                    countdownMinutes = 5
                                )
                            )
                        }
                    )
                    val postponePlan = com.example.core.TaskScheduleEngine.computeSwipePostponePlan(
                        currentDueAt = sub.dueAt,
                        currentIsAllDay = sub.isAllDay,
                        today = today
                    )
                    ListItem(
                        headlineContent = {
                            Text(
                                if (postponePlan.isTomorrow) "推迟至明天"
                                else "顺延至 ${postponePlan.targetDate.month}/${postponePlan.targetDate.day}"
                            )
                        },
                        leadingContent = { Icon(Icons.Default.Schedule, contentDescription = null) },
                        modifier = Modifier.clickable {
                            subtaskActionTarget = null
                            scope.launch {
                                vm.repo.updateSubtask(
                                    sub.copy(
                                        dueAt = postponePlan.targetDueAtMillis,
                                        isAllDay = postponePlan.targetIsAllDay
                                    )
                                )
                                val toast = if (postponePlan.isTomorrow) {
                                    "已推迟至明天：${sub.title}"
                                } else {
                                    "已顺延至 ${postponePlan.targetDate.month}/${postponePlan.targetDate.day}：${sub.title}"
                                }
                                vm.showMessage(toast)
                            }
                        }
                    )
                }
                ListItem(
                    headlineContent = { Text(if (isSubtasksReadOnly) "查看子任务详情" else "编辑子任务详情") },
                    leadingContent = { Icon(Icons.Default.Edit, contentDescription = null) },
                    modifier = Modifier.clickable {
                        subtaskActionTarget = null
                        onOpenSubtaskEditor(sub.id)
                    }
                )
                if (!isSubtasksReadOnly) {
                    ListItem(
                        headlineContent = { Text("复制子任务") },
                        leadingContent = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                        modifier = Modifier.clickable {
                            subtaskActionTarget = null
                            scope.launch {
                                vm.repo.duplicateSubtask(sub.id)
                                vm.showMessage("已复制子任务")
                            }
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ListItem(
                        headlineContent = { Text("删除子任务", color = MaterialTheme.colorScheme.error) },
                        leadingContent = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                        modifier = Modifier.clickable {
                            subtaskActionTarget = null
                            scope.launch {
                                vm.repo.deleteSubtask(sub.id)
                                vm.showMessage("已删除子任务：${sub.title}")
                            }
                        }
                    )
                }
            }
        }
    }

    focusTargetSubtask?.let { sub ->
        val encodedId = FocusGoalFilter.encodeSubtaskFocusId(sub.id)
        val isSubExcluded = FocusGoalFilter.isSubtaskExcludedFromDailyGoal(
            subtask = sub,
            parentTask = existingTask,
            excludedTaskIds = prefs.focusGoalExcludedTaskIds,
            excludedKeywords = prefs.focusGoalExcludedKeywords
        )
        TaskFocusModePickerSheet(
            taskId = encodedId,
            taskTitle = sub.title,
            pomodoroMinutes = prefs.focusPomodoroMinutes,
            isExcludedFromDailyGoal = isSubExcluded,
            onDismiss = { focusTargetSubtask = null },
            onLaunch = { req ->
                focusTargetSubtask = null
                onStartFocusForTask(req)
            }
        )
    }
}

internal fun formatReminderLabel(r: TaskReminderEntity): String =
    TaskReminderEngine.formatLabel(r)

@Composable
internal fun TaskRemindersDialog(
    reminders: List<TaskReminderEntity>,
    dueAt: Long?,
    onDismiss: () -> Unit,
    onChange: (List<TaskReminderEntity>) -> Unit
) {
    val presets = listOf(0 to "准时", 5 to "提前 5 分钟", 15 to "提前 15 分钟", 30 to "提前 30 分钟", 60 to "提前 1 小时", 1440 to "提前 1 天")
    var showAddDailyWheel by remember { mutableStateOf(false) }
    var editingDailyReminder by remember { mutableStateOf<TaskReminderEntity?>(null) }
    var showAddDateTimeWheel by remember { mutableStateOf(false) }
    var editingCustomDateTime by remember { mutableStateOf<TaskReminderEntity?>(null) }

    val dailyReminders = remember(reminders) {
        reminders.filter { TaskReminderEngine.isDailyBeforeDue(it) }
            .sortedBy { TimeHm.parse(it.absoluteTimeHm.orEmpty())?.totalMinutes() ?: Int.MAX_VALUE }
    }
    val customDateTimeReminders = remember(reminders) {
        reminders.filter { TaskReminderEngine.isCustomDateTime(it) }
            .sortedBy { TaskReminderEngine.sortKey(it) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("任务提醒") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { (offset, label) ->
                    val exists = reminders.any { TaskReminderEngine.isRelative(it) && it.offsetMinutes == offset }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val next = if (exists) {
                                    reminders.filterNot { TaskReminderEngine.isRelative(it) && it.offsetMinutes == offset }
                                } else {
                                    reminders + TaskReminderEntity(taskId = 0, offsetMinutes = offset)
                                }
                                onChange(next)
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = exists, onCheckedChange = null)
                        Spacer(Modifier.width(8.dp))
                        Text(label)
                    }
                }

                HorizontalDivider()

                // Daily reminder before due date
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "截止前每天提醒",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            if (dueAt == null) "需先设置截止日期，截止日前每天固定时刻提醒"
                            else "在截止日期前每天按以下时刻提醒（可添加多个）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    FilledTonalButton(
                        onClick = { showAddDailyWheel = true },
                        modifier = Modifier.testTag("reminder_add_daily_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("添加")
                    }
                }
                if (dailyReminders.isNotEmpty()) {
                    dailyReminders.forEach { r ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { editingDailyReminder = r },
                            shape = RoundedCornerShape(12.dp),
                            color = LocalShichengAtmosphere.current.tonalPillBg
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Repeat,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        "每天 ${r.absoluteTimeHm}",
                                        style = MonoNumeralStyle.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    )
                                }
                                IconButton(onClick = { onChange(reminders - r) }) {
                                    Icon(Icons.Default.Close, contentDescription = "移除每日提醒", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                // Custom specific date-time reminders (multiple supported)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "自定义提醒时间",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "指定具体日期与时刻，支持添加多个提醒",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    FilledTonalButton(
                        onClick = { showAddDateTimeWheel = true },
                        modifier = Modifier.testTag("reminder_add_custom_time_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("添加")
                    }
                }
                if (customDateTimeReminders.isEmpty()) {
                    Text(
                        "暂未添加自定义提醒时间",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    customDateTimeReminders.forEach { r ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { editingCustomDateTime = r },
                            shape = RoundedCornerShape(12.dp),
                            color = LocalShichengAtmosphere.current.tonalPillBg
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Alarm,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        TaskReminderEngine.formatCustomDateTimeFull(r),
                                        style = MonoNumeralStyle.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    )
                                }
                                IconButton(onClick = { onChange(reminders - r) }) {
                                    Icon(Icons.Default.Close, contentDescription = "移除提醒", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("完成") } }
    )

    if (showAddDailyWheel) {
        val defaultDaily = remember { TimeHm(9, 0) }
        WheelTimePickerDialog(
            title = "截止前每天提醒时间",
            initialTime = defaultDaily,
            onDismiss = { showAddDailyWheel = false },
            onConfirm = { picked ->
                val hm = picked.toHmString()
                if (reminders.none { it.offsetMinutes == TaskReminderEngine.OFFSET_DAILY_BEFORE_DUE && it.absoluteTimeHm == hm }) {
                    onChange(reminders + TaskReminderEngine.createDailyBeforeDue(picked))
                }
                showAddDailyWheel = false
            }
        )
    }

    editingDailyReminder?.let { target ->
        val initTime = remember(target) {
            TimeHm.parse(target.absoluteTimeHm.orEmpty()) ?: TimeHm(9, 0)
        }
        WheelTimePickerDialog(
            title = "调整每日提醒时间",
            initialTime = initTime,
            onDismiss = { editingDailyReminder = null },
            onConfirm = { picked ->
                val hm = picked.toHmString()
                val withoutTarget = reminders.filterNot {
                    it === target || (it.offsetMinutes == TaskReminderEngine.OFFSET_DAILY_BEFORE_DUE && it.absoluteTimeHm == target.absoluteTimeHm)
                }
                val updated = if (withoutTarget.none { it.offsetMinutes == TaskReminderEngine.OFFSET_DAILY_BEFORE_DUE && it.absoluteTimeHm == hm }) {
                    withoutTarget + target.copy(offsetMinutes = TaskReminderEngine.OFFSET_DAILY_BEFORE_DUE, absoluteTimeHm = hm)
                } else {
                    withoutTarget
                }
                onChange(updated)
                editingDailyReminder = null
            }
        )
    }

    if (showAddDateTimeWheel) {
        val defaultMillis = remember(dueAt) {
            dueAt ?: DateTimeUtil.nowTruncatedToMinute()
        }
        WheelDateTimePickerDialog(
            title = "选择自定义提醒时间",
            initialMillis = defaultMillis,
            isAllDay = false,
            showAllDayToggle = false,
            onDismiss = { showAddDateTimeWheel = false },
            onConfirm = { millis, _ ->
                val encoded = TaskReminderEngine.encodeDateTime(millis)
                if (reminders.none { it.offsetMinutes == TaskReminderEngine.OFFSET_CUSTOM_DATETIME && it.absoluteTimeHm == encoded }) {
                    onChange(reminders + TaskReminderEngine.createCustomDateTime(millis))
                }
                showAddDateTimeWheel = false
            }
        )
    }

    editingCustomDateTime?.let { target ->
        val initMillis = remember(target, dueAt) {
            TaskReminderEngine.parseDateTimeMillis(target.absoluteTimeHm)
                ?: run {
                    val hm = TimeHm.parse(target.absoluteTimeHm.orEmpty())
                    val baseDate = dueAt?.let { DateTimeUtil.fromMillis(it) } ?: DateTimeUtil.today()
                    if (hm != null) baseDate.toMillisAt(hm.hour, hm.minute) else DateTimeUtil.nowTruncatedToMinute()
                }
        }
        WheelDateTimePickerDialog(
            title = "调整自定义提醒时间",
            initialMillis = initMillis,
            isAllDay = false,
            showAllDayToggle = false,
            onDismiss = { editingCustomDateTime = null },
            onConfirm = { millis, _ ->
                val encoded = TaskReminderEngine.encodeDateTime(millis)
                val withoutTarget = reminders.filterNot {
                    it === target || (it.offsetMinutes == TaskReminderEngine.OFFSET_CUSTOM_DATETIME && it.absoluteTimeHm == target.absoluteTimeHm)
                }
                val updated = if (withoutTarget.none { it.offsetMinutes == TaskReminderEngine.OFFSET_CUSTOM_DATETIME && it.absoluteTimeHm == encoded }) {
                    withoutTarget + target.copy(offsetMinutes = TaskReminderEngine.OFFSET_CUSTOM_DATETIME, absoluteTimeHm = encoded)
                } else {
                    withoutTarget
                }
                onChange(updated)
                editingCustomDateTime = null
            }
        )
    }
}
