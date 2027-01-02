package com.example.data.repository

import androidx.room.withTransaction
import com.example.core.AchievementCelebrationEvent
import com.example.core.AchievementEngine
import com.example.core.AppUsageGuide
import com.example.core.CelebrationTier
import com.example.core.CompletedTaskLedger
import com.example.core.DateTimeUtil
import com.example.core.DateYmd
import com.example.core.DeepLinkRouter
import com.example.core.FocusGoalFilter
import com.example.core.HabitStatsEngine
import com.example.core.MitTargetId
import com.example.core.RecurrenceEngine
import com.example.core.StatsAndAchievementEngine
import com.example.core.TaskDependencyEngine
import com.example.core.TaskReminderEngine
import com.example.core.TimeHm
import com.example.core.TimeboxEventUtil
import com.example.data.local.*
import com.example.ui.theme.PresetSixColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

data class SubtaskUpdateResult(
    val updated: Boolean,
    val message: String? = null
)

data class RecurringTaskDeleteResult(
    val ok: Boolean,
    val message: String? = null,
    val trashedSnapshot: UndoSnapshot.TrashedTask? = null
)

data class RecurringEventDeleteResult(
    val ok: Boolean,
    val message: String? = null,
    val trashedSnapshot: UndoSnapshot.TrashedEvent? = null
)

/**
 * Snapshot used to implement consistent 5-second Undo for single-entity deletions.
 */
sealed class UndoSnapshot(val message: String) {
    data class TrashedTask(
        val previousTask: TaskEntity,
        val linkedTimeboxEvents: List<CalendarEventEntity> = emptyList()
    ) : UndoSnapshot("已移入回收站")

    data class DeletedTask(
        val task: TaskEntity,
        val subtasks: List<SubtaskEntity>,
        val reminders: List<TaskReminderEntity>,
        val attachments: List<TaskAttachmentEntity>,
        val linkedTimeboxEvents: List<CalendarEventEntity> = emptyList(),
        val affectedPrerequisiteEdges: List<Pair<Long, Long>> = emptyList()
    ) : UndoSnapshot("已删除任务")

    data class TrashedEvent(val previousEvent: CalendarEventEntity) : UndoSnapshot("已移入日程回收站")
    data class DeletedEvent(
        val event: CalendarEventEntity,
        val customLabel: String = "已彻底删除日程"
    ) : UndoSnapshot(customLabel)

    data class TrashedHabit(val previousHabit: HabitEntity) : UndoSnapshot("已移入习惯回收站")
    data class DeletedHabit(
        val habit: HabitEntity,
        val logs: List<HabitLogEntity>,
        val freezes: List<HabitFreezeEntity>
    ) : UndoSnapshot("已彻底删除习惯")

    data class TrashedCountdown(val previousCountdown: CountdownEntity) : UndoSnapshot("已移入倒计时回收站")
    data class DeletedCountdown(val countdown: CountdownEntity) : UndoSnapshot("已彻底删除倒计时")

    data class TrashedCourse(val previousCourse: CourseEntity) : UndoSnapshot("已移入课程回收站")
    data class TrashedCourseGroup(val previousCourses: List<CourseEntity>) : UndoSnapshot("已移入课程回收站")
    data class DeletedCourse(val course: CourseEntity) : UndoSnapshot("已彻底删除课程")
    data class DeletedNotification(val record: NotificationRecordEntity) : UndoSnapshot("已删除消息")
    data class DeletedFocusSession(val session: FocusSessionEntity) : UndoSnapshot("已删除专注记录")
    data class HabitCheckInChange(
        val habitId: Long,
        val dateIso: String,
        val previousLog: HabitLogEntity?,
        val previousHabit: HabitEntity,
        val label: String
    ) : UndoSnapshot(label)
}

class ShichengRepository(
    val db: ShichengDatabase,
    val prefs: PreferencesRepository,
    private val onDataMutated: () -> Unit = {},
    private val onDataMutatedNoAlarms: () -> Unit = onDataMutated,
    private val onSourceInvalidated: (String, Long) -> Unit = { _, _ -> },
    private val onSourceRescheduled: (String, Long) -> Unit = { _, _ -> },
    private val onAchievementUnlocked: (AchievementCelebrationEvent) -> Unit = {},
    private val onSystemCalendarEventsPurged: suspend (Collection<Long>) -> Set<Long> = { emptySet() }
) {
    private val _achievementCelebrations = MutableSharedFlow<AchievementCelebrationEvent>(extraBufferCapacity = 16)
    val achievementCelebrations: SharedFlow<AchievementCelebrationEvent> = _achievementCelebrations.asSharedFlow()
    private val achievementEvalMutex = Mutex()
    private val achievementEvalRerunRequested = AtomicBoolean(false)
    private val taskDao = db.taskDao()
    private val orgDao = db.organizationDao()
    private val calDao = db.calendarDao()
    private val habitDao = db.habitDao()
    private val utilDao = db.utilityDao()

    // Reactive Flows
    val allTasks: Flow<List<TaskEntity>> = taskDao.observeAllTasks()
    val allSubtasks: Flow<List<SubtaskEntity>> = taskDao.observeAllSubtasks()
    val allReminders: Flow<List<TaskReminderEntity>> = taskDao.observeAllReminders()
    val allLists: Flow<List<TaskListEntity>> = orgDao.observeLists()
    val allListGroups: Flow<List<TaskListGroupEntity>> = orgDao.observeListGroups()
    val allSections: Flow<List<TaskSectionEntity>> = orgDao.observeAllSections()
    val allTags: Flow<List<TagEntity>> = orgDao.observeTags()
    val allSmartLists: Flow<List<SmartListEntity>> = orgDao.observeSmartLists()
    val allKanbanColumns: Flow<List<KanbanColumnEntity>> = orgDao.observeKanbanColumns()
    val allTemplates: Flow<List<TaskTemplateEntity>> = orgDao.observeTemplates()
    val allEvents: Flow<List<CalendarEventEntity>> = calDao.observeAllEvents()
    val allBusyBlocks: Flow<List<BusyBlockEntity>> = calDao.observeAllBusyBlocks()
    val allHabits: Flow<List<HabitEntity>> = habitDao.observeAllHabits()
    val allHabitGroups: Flow<List<HabitGroupEntity>> = habitDao.observeHabitGroups()
    val allHabitLogs: Flow<List<HabitLogEntity>> = habitDao.observeAllLogs()
    val allHabitFreezes: Flow<List<HabitFreezeEntity>> = habitDao.observeAllFreezes()
    val allCountdowns: Flow<List<CountdownEntity>> = utilDao.observeAllCountdowns()
    val allCourses: Flow<List<CourseEntity>> = utilDao.observeAllCourses()
    val allPeriodTimes: Flow<List<PeriodTimeEntity>> = utilDao.observePeriodTimes()
    val allFocusSessions: Flow<List<FocusSessionEntity>> = utilDao.observeFocusSessions()
    val allNamedTimers: Flow<List<NamedTimerEntity>> = utilDao.observeNamedTimers()
    val allNotifications: Flow<List<NotificationRecordEntity>> = utilDao.observeNotifications()
    val unreadNotificationCount: Flow<Int> = utilDao.observeUnreadNotificationCount()
    val searchHistory: Flow<List<SearchHistoryEntity>> = utilDao.observeSearchHistory()
    val achievementLocks: Flow<List<AchievementLockEntity>> = utilDao.observeAchievementLocks()
    val allCompletedTaskRecords: Flow<List<CompletedTaskRecordEntity>> = taskDao.observeCompletedTaskRecords()
    val hiddenPurgedTasks: Flow<List<TaskEntity>> = taskDao.observeHiddenPurgedTasks()
    val hiddenPurgedEvents: Flow<List<CalendarEventEntity>> = calDao.observeHiddenPurgedEvents()
    val hiddenPurgedHabits: Flow<List<HabitEntity>> = habitDao.observeHiddenPurgedHabits()
    val hiddenPurgedCountdowns: Flow<List<CountdownEntity>> = utilDao.observeHiddenPurgedCountdowns()
    val hiddenPurgedCourses: Flow<List<CourseEntity>> = utilDao.observeHiddenPurgedCourses()

    fun observeTaskById(id: Long): Flow<TaskEntity?> = taskDao.observeTaskById(id)
    fun observeSubtasks(taskId: Long): Flow<List<SubtaskEntity>> = taskDao.observeSubtasks(taskId)
    fun observeSubtaskById(id: Long): Flow<SubtaskEntity?> = taskDao.observeSubtaskById(id)
    suspend fun getSubtaskById(id: Long): SubtaskEntity? = taskDao.getSubtaskById(id)
    fun observeRemindersForTask(taskId: Long): Flow<List<TaskReminderEntity>> = taskDao.observeRemindersForTask(taskId)
    fun observeAttachmentsForTask(taskId: Long): Flow<List<TaskAttachmentEntity>> = taskDao.observeAttachmentsForTask(taskId)
    fun observeHabitById(id: Long): Flow<HabitEntity?> = habitDao.observeHabitById(id)
    fun observeLogsForHabit(habitId: Long): Flow<List<HabitLogEntity>> = habitDao.observeLogsForHabit(habitId)

    /**
     * First-launch & upgrade initialization:
     * 1) Ensure default "收集箱" list exists.
     * 2) Usage guide now lives in "设置 → 使用指南" (never pollutes the task list).
     * 3) One-time safe cleanup removes untouched legacy seeded "使用指南" tasks & empty "使用指南" list.
     */
    suspend fun ensureInitialSeedData() {
        val lists = orgDao.getListsOnce()
        if (lists.none { it.isDefault }) {
            orgDao.insertList(TaskListEntity(name = "收集箱", sortOrder = 0, isDefault = true))
        }
        val prefSnapshot = prefs.getSnapshot()
        if (!prefSnapshot.guideTasksMigrated) {
            val guideLists = lists.filter { !it.isDefault && it.name == "使用指南" }
            if (guideLists.isNotEmpty()) {
                val allTasks = taskDao.getAllTasksOnce()
                var removedAny = false
                guideLists.forEach { gList ->
                    val tasksInGuideList = allTasks.filter { it.listId == gList.id }
                    val legacyTasks = tasksInGuideList.filter { it.title in AppUsageGuide.legacySeededTitles }
                    legacyTasks.forEach { t ->
                        taskDao.deleteSubtasksByTaskId(t.id)
                        taskDao.deleteRemindersByTaskId(t.id)
                        taskDao.deleteAttachmentsByTaskId(t.id)
                        taskDao.deleteTaskById(t.id)
                        onSourceInvalidated("task", t.id)
                        removedAny = true
                    }
                    // Delete the "使用指南" list itself only if no user-created tasks remain inside it
                    val remainingUserTasks = tasksInGuideList.size - legacyTasks.size
                    if (remainingUserTasks == 0) {
                        orgDao.deleteSectionsByListId(gList.id)
                        orgDao.deleteListById(gList.id)
                        removedAny = true
                    }
                }
                if (removedAny) {
                    onDataMutated()
                }
            }
            prefs.setGuideSeeded(true)
            prefs.setGuideTasksMigrated(true)
        }
    }

    // --- Task CRUD & Lifecycle ---

    suspend fun getTaskById(id: Long): TaskEntity? = taskDao.getTaskById(id)

    suspend fun getSubtasksOnce(taskId: Long): List<SubtaskEntity> = taskDao.getSubtasksOnce(taskId)

    /**
     * Restores a task (and its subtask completion flags/due dates) after an accidental widget checkmark tap.
     */
    suspend fun restoreTaskSnapshotForUndo(
        taskId: Long,
        previousStatus: Int,
        previousDueAt: Long?,
        previousCompletedAt: Long?,
        previousProgress: Int = 0,
        previousSubtaskStates: Map<Long, Triple<Boolean, Long?, Int>>,
        completedRecordIdToDelete: Long? = null
    ) {
        val current = taskDao.getTaskById(taskId) ?: return
        val now = System.currentTimeMillis()
        val today = DateTimeUtil.today()
        val restoredSubtasks = mutableListOf<SubtaskEntity>()
        db.withTransaction {
            taskDao.updateTask(
                current.copy(
                    status = previousStatus,
                    dueAt = previousDueAt,
                    completedAt = previousCompletedAt,
                    progress = previousProgress,
                    updatedAt = now
                )
            )
            if (previousSubtaskStates.isNotEmpty()) {
                val subs = taskDao.getSubtasksOnce(taskId)
                subs.forEach { sub ->
                    val prev = previousSubtaskStates[sub.id]
                    if (prev != null) {
                        val prevDue = prev.second
                        val dueChanged = sub.dueAt != prevDue
                        taskDao.updateSubtask(sub.copy(isDone = prev.first, dueAt = prevDue, progress = prev.third))
                        restoredSubtasks.add(sub)
                        if (!prev.first && prevDue != null && dueChanged) {
                            taskDao.deleteCompletedTaskRecord(
                                CompletedTaskLedger.recurringSubtaskOccurrenceRecordId(sub.id, DateTimeUtil.fromMillis(prevDue))
                            )
                        }
                    }
                }
            }
            if (!current.isNote) {
                if (previousCompletedAt != null) {
                    taskDao.upsertCompletedTaskRecord(
                        CompletedTaskRecordEntity(
                            taskId = current.id,
                            title = current.title,
                            tagsCsv = current.tagsCsv,
                            createdAt = current.createdAt,
                            completedAt = previousCompletedAt
                        )
                    )
                } else if (previousStatus == TaskStatus.TODO) {
                    if (current.status == TaskStatus.DONE || current.recurrenceRule.isNullOrBlank()) {
                        taskDao.deleteCompletedTaskRecord(taskId)
                    }
                    if (completedRecordIdToDelete != null) {
                        taskDao.deleteCompletedTaskRecord(completedRecordIdToDelete)
                    } else if (previousDueAt != null) {
                        taskDao.deleteCompletedTaskRecord(
                            CompletedTaskLedger.recurringOccurrenceRecordId(taskId, DateTimeUtil.fromMillis(previousDueAt))
                        )
                    } else if (!current.recurrenceRule.isNullOrBlank()) {
                        taskDao.deleteCompletedTaskRecord(
                            CompletedTaskLedger.recurringOccurrenceRecordId(taskId, today)
                        )
                    }
                }
            }
        }
        val todayIso = today.toIsoString()
        if (!current.isNote) {
            val stillHasTodayRecurringCompletion = !current.recurrenceRule.isNullOrBlank() &&
                taskDao.getCompletedTaskRecordById(
                    CompletedTaskLedger.recurringOccurrenceRecordId(taskId, today)
                ) != null
            if (previousStatus == TaskStatus.TODO && previousCompletedAt == null && !stillHasTodayRecurringCompletion) {
                prefs.removeDailyMitDoneSnapshot(todayIso, taskId)
            }
            syncWeeklyBig3LinkedTaskIfApplicable(
                taskId = taskId,
                isDone = previousStatus == TaskStatus.DONE || stillHasTodayRecurringCompletion,
                today = today
            )
        }
        restoredSubtasks.forEach { sub ->
            val prev = previousSubtaskStates[sub.id]
            if (prev != null && !prev.first) {
                val stillHasTodaySubRecurringCompletion = !sub.recurrenceRule.isNullOrBlank() &&
                    taskDao.getCompletedTaskRecordById(
                        CompletedTaskLedger.recurringSubtaskOccurrenceRecordId(sub.id, today)
                    ) != null
                if (!stillHasTodaySubRecurringCompletion) {
                    prefs.removeDailyMitDoneSnapshot(todayIso, MitTargetId.forSubtask(sub.id))
                }
            }
        }
        onDataMutated()
    }

    suspend fun restoreSubtaskSnapshotForUndo(
        subtaskId: Long,
        previousIsDone: Boolean,
        previousDueAt: Long?,
        previousProgress: Int,
        completedRecordIdToDelete: Long? = null
    ) {
        val current = taskDao.getSubtaskById(subtaskId) ?: return
        val now = System.currentTimeMillis()
        val today = DateTimeUtil.today()
        db.withTransaction {
            taskDao.updateSubtask(
                current.copy(
                    isDone = previousIsDone,
                    dueAt = previousDueAt,
                    progress = previousProgress,
                    updatedAt = now
                )
            )
            taskDao.touchTaskUpdatedAt(current.taskId, now)
            if (!previousIsDone) {
                if (completedRecordIdToDelete != null) {
                    taskDao.deleteCompletedTaskRecord(completedRecordIdToDelete)
                } else if (previousDueAt != null) {
                    taskDao.deleteCompletedTaskRecord(
                        CompletedTaskLedger.recurringSubtaskOccurrenceRecordId(subtaskId, DateTimeUtil.fromMillis(previousDueAt))
                    )
                } else if (!current.recurrenceRule.isNullOrBlank()) {
                    taskDao.deleteCompletedTaskRecord(
                        CompletedTaskLedger.recurringSubtaskOccurrenceRecordId(subtaskId, today)
                    )
                }
            }
        }
        if (!previousIsDone) {
            val stillHasTodaySubRecurringCompletion = !current.recurrenceRule.isNullOrBlank() &&
                taskDao.getCompletedTaskRecordById(
                    CompletedTaskLedger.recurringSubtaskOccurrenceRecordId(subtaskId, today)
                ) != null
            if (!stillHasTodaySubRecurringCompletion) {
                prefs.removeDailyMitDoneSnapshot(today.toIsoString(), MitTargetId.forSubtask(subtaskId))
            }
        }
        onDataMutated()
    }

    suspend fun saveTask(
        task: TaskEntity,
        reminders: List<TaskReminderEntity>? = null
    ): Long {
        val now = System.currentTimeMillis()
        val normalizedTags = parseTagNames(task.tagsCsv)
        val normalizedTagsCsv = normalizedTags.joinToString(",")
        val existingTask = if (task.id != 0L) taskDao.getTaskById(task.id) else null
        val prevDueDate = existingTask?.dueAt?.let { DateTimeUtil.fromMillis(it) }
        val nextDueDate = task.dueAt?.let { DateTimeUtil.fromMillis(it) }
        val ruleChanged = existingTask == null || existingTask.recurrenceRule != task.recurrenceRule
        val dueDateChanged = existingTask != null && nextDueDate != null && prevDueDate != nextDueDate
        val anchorDate = if (!task.recurrenceRule.isNullOrBlank()) {
            if (ruleChanged || dueDateChanged) {
                nextDueDate?.toIsoString() ?: DateTimeUtil.today().toIsoString()
            } else {
                task.recurrenceAnchorDate
                    ?: existingTask?.recurrenceAnchorDate
                    ?: nextDueDate?.toIsoString()
                    ?: DateTimeUtil.today().toIsoString()
            }
        } else null

        // Normalize default Inbox or deleted/missing list row ID to null so tasks never become orphaned
        val normalizedListId = task.listId?.let { lid ->
            val targetList = orgDao.getListById(lid)
            if (targetList == null || targetList.isDefault) null else lid
        }
        // Confirmed rule: if moving to a list where sectionId doesn't match, try matching same-name section, else clear
        var finalSectionId = task.sectionId
        if (normalizedListId == null) {
            finalSectionId = null
        } else if (finalSectionId != null) {
            val targetSections = orgDao.getSectionsForListOnce(normalizedListId)
            if (targetSections.none { it.id == finalSectionId }) {
                val allSec = orgDao.getAllSectionsOnce()
                val oldName = allSec.firstOrNull { it.id == finalSectionId }?.name
                finalSectionId = oldName?.let { n -> targetSections.firstOrNull { it.name == n }?.id }
            }
        }

        val preservedCreatedAt = existingTask?.createdAt
            ?: if (task.id == 0L) now else task.createdAt.takeIf { it > 0L } ?: now

        val normalizedQuadrant = if (task.quadrant != TaskQuadrant.UNASSIGNED) {
            task.quadrant
        } else {
            TaskQuadrant.fromPriority(task.priority)
        }
        val normalizedPriority = TaskQuadrant.toPriority(normalizedQuadrant)

        val toSave = if (task.isNote) {
            task.copy(
                listId = normalizedListId,
                dueAt = null,
                isAllDay = false,
                recurrenceRule = null,
                recurrenceAnchorDate = null,
                exceptionDatesCsv = "",
                progress = 0,
                status = if (task.status == TaskStatus.DONE) TaskStatus.TODO else task.status,
                completedAt = if (task.status == TaskStatus.DONE) null else task.completedAt,
                quadrant = normalizedQuadrant,
                priority = normalizedPriority,
                tagsCsv = normalizedTagsCsv,
                sectionId = finalSectionId,
                createdAt = preservedCreatedAt,
                updatedAt = now
            )
        } else {
            task.copy(
                listId = normalizedListId,
                quadrant = normalizedQuadrant,
                priority = normalizedPriority,
                tagsCsv = normalizedTagsCsv,
                sectionId = finalSectionId,
                recurrenceAnchorDate = anchorDate,
                createdAt = preservedCreatedAt,
                updatedAt = now
            )
        }

        val convertedTaskToNote = existingTask != null && !existingTask.isNote && toSave.isNote
        var remindersChanged = false
        var deletedTimeboxIds: List<Long> = emptyList()
        val savedId = db.withTransaction {
            val canonicalTags = canonicalizeAndRegisterTagsInTx(normalizedTags)
            val taskToPersist = if (canonicalTags != normalizedTags) {
                toSave.copy(tagsCsv = canonicalTags.joinToString(","))
            } else {
                toSave
            }
            val id = taskDao.insertTask(taskToPersist)
            if (toSave.isNote) {
                if (existingTask != null) {
                    val existingRems = taskDao.getRemindersForTaskOnce(id)
                    if (existingRems.isNotEmpty()) {
                        remindersChanged = true
                        taskDao.deleteRemindersByTaskId(id)
                    }
                }
            } else if (reminders != null) {
                val existingRems = if (existingTask != null) taskDao.getRemindersForTaskOnce(id) else emptyList()
                val oldKey = existingRems.map { it.offsetMinutes to it.absoluteTimeHm }
                    .sortedWith(compareBy({ it.first }, { it.second.orEmpty() }))
                val newKey = reminders.map { it.offsetMinutes to it.absoluteTimeHm }
                    .sortedWith(compareBy({ it.first }, { it.second.orEmpty() }))
                if (oldKey != newKey) {
                    remindersChanged = true
                    taskDao.deleteRemindersByTaskId(id)
                    reminders.forEach { r ->
                        taskDao.insertReminder(r.copy(id = 0, taskId = id))
                    }
                }
            }
            if (toSave.isNote) {
                if (convertedTaskToNote) {
                    taskDao.deleteCompletedTaskRecord(id)
                    val linkedIds = calDao.getTimeboxEventsOnce()
                        .filter { TimeboxEventUtil.extractLinkedTaskId(it) == id }
                        .map { it.id }
                    if (linkedIds.isNotEmpty()) {
                        linkedIds.chunked(500).forEach { calDao.deleteEventsByIds(it) }
                        deletedTimeboxIds = linkedIds
                    }
                }
            } else {
                if (toSave.status == TaskStatus.DONE && toSave.completedAt != null) {
                    taskDao.upsertCompletedTaskRecord(
                        CompletedTaskRecordEntity(
                            taskId = id,
                            title = toSave.title,
                            tagsCsv = toSave.tagsCsv,
                            createdAt = toSave.createdAt,
                            completedAt = toSave.completedAt
                        )
                    )
                } else if (toSave.status == TaskStatus.TODO && toSave.completedAt == null) {
                    taskDao.deleteCompletedTaskRecord(id)
                }
            }
            // Keep linked Day View timebox event titles in sync when a task is renamed
            if (!toSave.isNote && existingTask != null && existingTask.title != toSave.title) {
                val expectedTitle = TimeboxEventUtil.formatTitle(toSave.title)
                calDao.getTimeboxEventsOnce()
                    .filter { !it.isTrashed && TimeboxEventUtil.extractLinkedTaskId(it) == id }
                    .forEach { ev ->
                        if (ev.title != expectedTitle) {
                            calDao.updateEvent(ev.copy(title = expectedTitle, updatedAt = now))
                        }
                    }
            }
            id
        }
        if (convertedTaskToNote) {
            val today = DateTimeUtil.today()
            val todayIso = today.toIsoString()
            val subIds = taskDao.getSubtasksOnce(savedId).map { it.id }
            prefs.removeTaskFromDailyMitAndDomino(todayIso, savedId, subIds)
            recomputeDailyMitClearedState(todayIso)
            syncWeeklyBig3LinkedTaskIfApplicable(savedId, isDone = false, today = today)
            prefs.setTaskEstimatedPomodoros(savedId, 0)
            prefs.setTaskWoopPlan(savedId, "")
            val distinctFocusIds = utilDao.getDistinctFocusSessionTaskIdsOnce()
            val excludedIds = prefs.getSnapshot().focusGoalExcludedTaskIds
            if (savedId in excludedIds) {
                subIds.forEach { subId ->
                    val encodedSubId = FocusGoalFilter.encodeSubtaskFocusId(subId)
                    if (encodedSubId in distinctFocusIds) {
                        prefs.toggleTaskExcludedFromFocusGoal(encodedSubId, true)
                    }
                }
            }
            val hasFocusHistory = savedId in distinctFocusIds
            if (!hasFocusHistory) {
                prefs.toggleTaskExcludedFromFocusGoal(savedId, false)
            }
            prefs.clearTaskPostponeCount(savedId)
            val removedNodeIds = buildList {
                add(savedId)
                subIds.forEach { add(com.example.core.FocusGoalFilter.encodeSubtaskFocusId(it)) }
            }
            prefs.removeNodesFromPrerequisites(removedNodeIds)
            deletedTimeboxIds.forEach { onSourceInvalidated("event", it) }
        } else if (!toSave.isNote && existingTask != null && existingTask.status != toSave.status) {
            val today = DateTimeUtil.today()
            val todayIso = today.toIsoString()
            if (toSave.status == TaskStatus.DONE) {
                recordMitCompletionIfApplicable(savedId, toSave.title, todayIso)
                syncWeeklyBig3LinkedTaskIfApplicable(savedId, isDone = true, today = today)
            } else if (existingTask.status == TaskStatus.DONE && toSave.status == TaskStatus.TODO) {
                prefs.removeDailyMitDoneSnapshot(todayIso, savedId)
                syncWeeklyBig3LinkedTaskIfApplicable(savedId, isDone = false, today = today)
            }
        }
        val parentDisablesSubtasks = toSave.isNote || (toSave.status != TaskStatus.TODO && toSave.status != TaskStatus.DONE)
        if (toSave.isNote || toSave.status != TaskStatus.TODO) {
            onSourceInvalidated("task", savedId)
            val prevDisabledSubtasks = existingTask != null && (
                existingTask.isNote || (existingTask.status != TaskStatus.TODO && existingTask.status != TaskStatus.DONE)
            )
            if (existingTask != null && parentDisablesSubtasks && !prevDisabledSubtasks) {
                taskDao.getSubtasksOnce(savedId).forEach { onSourceInvalidated("subtask", it.id) }
            }
        } else if (existingTask != null && (existingTask.dueAt != toSave.dueAt || existingTask.isAllDay != toSave.isAllDay || remindersChanged)) {
            onSourceRescheduled("task", savedId)
        }
        val alarmRelevantChanged = existingTask == null ||
            existingTask.title != toSave.title ||
            existingTask.dueAt != toSave.dueAt ||
            existingTask.isAllDay != toSave.isAllDay ||
            existingTask.status != toSave.status ||
            existingTask.isNote != toSave.isNote ||
            existingTask.recurrenceRule != toSave.recurrenceRule ||
            existingTask.recurrenceAnchorDate != toSave.recurrenceAnchorDate ||
            existingTask.exceptionDatesCsv != toSave.exceptionDatesCsv ||
            remindersChanged ||
            deletedTimeboxIds.isNotEmpty()
        if (alarmRelevantChanged) onDataMutated() else onDataMutatedNoAlarms()
        return savedId
    }

    /**
     * Toggle completion of a task.
     * Confirmed rules:
     * - Non-recurring task marked DONE -> automatically marks all subtasks DONE.
     * - Recurring task marked DONE -> advances dueAt to next occurrence, stays TODO, resets all subtasks to undone.
     */
    /**
     * Authoritative prerequisite lock check for any parent task (`nodeId > 0`) or encoded subtask node.
     * Returns a user-facing lock reason starting with "🔒" if blocked, or null if unlocked.
     */
    suspend fun getBlockingPrerequisitesMessage(
        nodeId: Long,
        includeUndoneSubtaskPrerequisites: Boolean = false
    ): String? {
        if (!TaskDependencyEngine.isValidNodeId(nodeId)) return null
        val prereqMap = TaskDependencyEngine.parsePrerequisites(prefs.getSnapshot().taskPrerequisitesJson)
        if (prereqMap.isEmpty()) return null
        val subId = TaskDependencyEngine.decodeSubtaskNodeId(nodeId)
        val hasDirectPrereq = prereqMap[nodeId]?.isNotEmpty() == true
        val parentId = if (subId != null) taskDao.getSubtaskById(subId)?.taskId else null
        val hasParentPrereq = parentId != null && prereqMap[parentId]?.isNotEmpty() == true
        val needsSubtaskScan = nodeId > 0L && includeUndoneSubtaskPrerequisites
        if (!hasDirectPrereq && !hasParentPrereq && !needsSubtaskScan) return null

        val allTasksById = taskDao.getAllTasksOnce().associateBy { it.id }
        val allSubtasksById = taskDao.getAllSubtasksOnce().associateBy { it.id }
        val completedIds = TaskDependencyEngine.extractCompletedRecordIds(taskDao.getAllCompletedTaskRecordsOnce())
        val blocking = TaskDependencyEngine.blockingPrerequisitesForNode(
            nodeId = nodeId,
            tasksById = allTasksById,
            subtasksById = allSubtasksById,
            prerequisitesMap = prereqMap,
            completedRecordIds = completedIds,
            today = DateTimeUtil.today(),
            includeUndoneSubtaskPrerequisites = includeUndoneSubtaskPrerequisites
        )
        if (blocking.isEmpty()) return null
        val firstTitle = blocking.first().displayTitle
        val suffix = if (blocking.size > 1) " 等 ${blocking.size} 项" else ""
        return "🔒 需先完成前置任务「$firstTitle」$suffix"
    }

    private suspend fun pruneDeletedTaskPreferencesPreservingFocusHistory(
        taskIds: Collection<Long>,
        subtaskNodeIds: Collection<Long> = emptyList(),
        excludedSubtaskNodeIdsBeforeDelete: Set<Long> = emptySet()
    ) {
        val candidateIds = buildSet {
            taskIds.forEach { if (it > 0L) add(it) }
            subtaskNodeIds.forEach { if (TaskDependencyEngine.isValidNodeId(it)) add(it) }
        }
        if (candidateIds.isEmpty()) return
        val referencedFocusNodeIds = utilDao.getDistinctFocusSessionTaskIdsOnce()
            .asSequence()
            .filter { it in candidateIds }
            .toSet()
        val materializeExcludedSubNodes = excludedSubtaskNodeIdsBeforeDelete
            .asSequence()
            .filter { it in referencedFocusNodeIds }
            .toSet()
        prefs.pruneDeletedTaskPreferences(
            taskIds = taskIds,
            subtaskNodeIds = subtaskNodeIds,
            preserveFocusGoalExcludedNodeIds = referencedFocusNodeIds,
            addFocusGoalExcludedNodeIds = materializeExcludedSubNodes
        )
    }

    suspend fun toggleTaskCompletion(taskId: Long): String? =
        toggleTaskCompletionInternal(taskId = taskId, skipPostHooks = false).first

    private suspend fun toggleTaskCompletionInternal(
        taskId: Long,
        skipPostHooks: Boolean,
        prereqMapOverride: Map<Long, List<Long>>? = null,
        tasksByIdOverride: Map<Long, TaskEntity>? = null,
        subtasksByIdOverride: Map<Long, SubtaskEntity>? = null,
        completedIdsOverride: Set<Long>? = null
    ): Pair<String?, List<Long>> {
        val task = tasksByIdOverride?.get(taskId) ?: taskDao.getTaskById(taskId) ?: return null to emptyList()
        if (task.isNote || task.status == TaskStatus.PURGED_HIDDEN) return null to emptyList()
        val now = System.currentTimeMillis()
        var toastMsg: String? = null

        val today = DateTimeUtil.today()
        val todayIso = today.toIsoString()
        var cachedTasksById: Map<Long, TaskEntity>? = tasksByIdOverride
        var cachedSubtasksById: Map<Long, SubtaskEntity>? = subtasksByIdOverride
        var cachedCompletedIds: Set<Long>? = completedIdsOverride
        val prereqMap = prereqMapOverride ?: if (task.status == TaskStatus.TODO) {
            TaskDependencyEngine.parsePrerequisites(prefs.getSnapshot().taskPrerequisitesJson)
        } else {
            emptyMap()
        }
        if (task.status == TaskStatus.TODO && prereqMap.isNotEmpty()) {
            val allTasksById = cachedTasksById ?: taskDao.getAllTasksOnce().associateBy { it.id }.also { cachedTasksById = it }
            val allSubtasksById = cachedSubtasksById ?: taskDao.getAllSubtasksOnce().associateBy { it.id }.also { cachedSubtasksById = it }
            val completedIds = cachedCompletedIds ?: TaskDependencyEngine.extractCompletedRecordIds(taskDao.getAllCompletedTaskRecordsOnce()).also { cachedCompletedIds = it }
            val blocking = TaskDependencyEngine.blockingPrerequisitesForNode(
                nodeId = taskId,
                tasksById = allTasksById,
                subtasksById = allSubtasksById,
                prerequisitesMap = prereqMap,
                completedRecordIds = completedIds,
                today = today,
                includeUndoneSubtaskPrerequisites = true
            )
            if (blocking.isNotEmpty()) {
                val firstTitle = blocking.first().displayTitle
                val suffix = if (blocking.size > 1) " 等 ${blocking.size} 项" else ""
                return "🔒 需先完成前置任务「$firstTitle」$suffix" to emptyList()
            }
        }
        var markedDoneNow = false
        var markedUndoneNow = false
        var subtasksAutoCompleted = false
        var advancedRecurring = false
        var updatedTaskAfterTx: TaskEntity? = null
        val subtaskIdsToInvalidate = mutableListOf<Long>()
        val completedRecurringSubtaskIds = mutableListOf<Long>()
        val completedSubtasksForMit = mutableListOf<Pair<Long, String>>()

        db.withTransaction {
            if (task.status == TaskStatus.ARCHIVED || task.status == TaskStatus.TRASHED) {
                // Restore archived or trashed task to TODO
                taskDao.updateTask(task.copy(status = TaskStatus.TODO, completedAt = null, updatedAt = now))
                taskDao.deleteCompletedTaskRecord(taskId)
                markedUndoneNow = true
                toastMsg = "已恢复为未完成任务"
            } else if (!task.recurrenceRule.isNullOrBlank() && task.status == TaskStatus.TODO) {
                val curDue = task.dueAt ?: now
                val curDate = DateTimeUtil.fromMillis(curDue)
                val anchor = task.recurrenceAnchorDate?.let { DateYmd.parse(it) } ?: curDate
                val exceptions = RecurrenceEngine.parseExceptions(task.exceptionDatesCsv).toSet()
                val nextDate = RecurrenceEngine.nextOccurrenceAfter(anchor, curDate, task.recurrenceRule, exceptions)
                if (nextDate != null) {
                    val nextDue = if (task.isAllDay) {
                        nextDate.toStartOfDayMillis()
                    } else {
                        val hm = DateTimeUtil.timeFromMillis(curDue)
                        nextDate.toMillisAt(hm.hour, hm.minute)
                    }
                    val patched = task.copy(dueAt = nextDue, progress = 0, updatedAt = now)
                    taskDao.updateTask(patched)
                    updatedTaskAfterTx = patched
                    taskDao.upsertCompletedTaskRecord(
                        CompletedTaskRecordEntity(
                            taskId = CompletedTaskLedger.recurringOccurrenceRecordId(task.id, curDate),
                            title = task.title,
                            tagsCsv = task.tagsCsv,
                            createdAt = task.createdAt,
                            completedAt = now
                        )
                    )
                    markedDoneNow = true
                    advancedRecurring = true
                    // Reset subtasks and advance subtasks with independent recurrence
                    val subs = taskDao.getSubtasksOnce(taskId)
                    subs.forEach { sub ->
                        if (!sub.recurrenceRule.isNullOrBlank() && sub.dueAt != null) {
                            val subDate = DateTimeUtil.fromMillis(sub.dueAt)
                            if (subDate > curDate) {
                                // Already completed/advanced for the parent's current cycle: preserve its future dueAt
                                // and avoid fabricating a future recurring completion record or cancelling future alarms.
                                if (sub.isDone || sub.progress != 0) {
                                    taskDao.updateSubtask(sub.copy(isDone = false, progress = 0))
                                }
                            } else {
                                subtaskIdsToInvalidate.add(sub.id)
                                completedSubtasksForMit.add(MitTargetId.forSubtask(sub.id) to sub.title)
                                completedRecurringSubtaskIds.add(sub.id)
                                val subAnchor = sub.recurrenceAnchorDate?.let { DateYmd.parse(it) } ?: subDate
                                val subNext = RecurrenceEngine.nextOccurrenceAfter(subAnchor, subDate, sub.recurrenceRule)
                                if (subNext != null) {
                                    val nextSubDue = if (sub.isAllDay) subNext.toStartOfDayMillis()
                                    else {
                                        val hm = DateTimeUtil.timeFromMillis(sub.dueAt)
                                        subNext.toMillisAt(hm.hour, hm.minute)
                                    }
                                    taskDao.upsertCompletedTaskRecord(
                                        CompletedTaskRecordEntity(
                                            taskId = CompletedTaskLedger.recurringSubtaskOccurrenceRecordId(sub.id, subDate),
                                            title = sub.title,
                                            tagsCsv = sub.tagsCsv,
                                            createdAt = sub.createdAt,
                                            completedAt = now
                                        )
                                    )
                                    taskDao.updateSubtask(
                                        sub.copy(
                                            isDone = false,
                                            progress = 0,
                                            dueAt = nextSubDue,
                                            recurrenceAnchorDate = subAnchor.toIsoString()
                                        )
                                    )
                                } else {
                                    taskDao.updateSubtask(
                                        sub.copy(
                                            isDone = true,
                                            recurrenceAnchorDate = subAnchor.toIsoString()
                                        )
                                    )
                                }
                            }
                        } else {
                            subtaskIdsToInvalidate.add(sub.id)
                            completedSubtasksForMit.add(MitTargetId.forSubtask(sub.id) to sub.title)
                            taskDao.updateSubtask(sub.copy(isDone = false, progress = 0))
                        }
                    }
                    toastMsg = "已推进至下一次：${nextDate.toIsoString()}"
                } else {
                    val patched = task.copy(status = TaskStatus.DONE, completedAt = now, updatedAt = now)
                    taskDao.updateTask(patched)
                    updatedTaskAfterTx = patched
                    taskDao.getSubtasksOnce(taskId).forEach { sub ->
                        subtaskIdsToInvalidate.add(sub.id)
                        completedSubtasksForMit.add(MitTargetId.forSubtask(sub.id) to sub.title)
                    }
                    taskDao.setAllSubtasksDone(taskId, true)
                    taskDao.upsertCompletedTaskRecord(
                        CompletedTaskRecordEntity(
                            taskId = task.id,
                            title = task.title,
                            tagsCsv = task.tagsCsv,
                            createdAt = task.createdAt,
                            completedAt = now
                        )
                    )
                    markedDoneNow = true
                    subtasksAutoCompleted = true
                }
            } else if (task.status == TaskStatus.TODO) {
                val patched = task.copy(status = TaskStatus.DONE, completedAt = now, updatedAt = now)
                taskDao.updateTask(patched)
                updatedTaskAfterTx = patched
                // Confirmed rule: completing parent auto-completes all subtasks!
                taskDao.getSubtasksOnce(taskId).forEach { sub ->
                    subtaskIdsToInvalidate.add(sub.id)
                    completedSubtasksForMit.add(MitTargetId.forSubtask(sub.id) to sub.title)
                }
                taskDao.setAllSubtasksDone(taskId, true)
                taskDao.upsertCompletedTaskRecord(
                    CompletedTaskRecordEntity(
                        taskId = task.id,
                        title = task.title,
                        tagsCsv = task.tagsCsv,
                        createdAt = task.createdAt,
                        completedAt = now
                    )
                )
                markedDoneNow = true
                subtasksAutoCompleted = true
            } else {
                taskDao.updateTask(task.copy(status = TaskStatus.TODO, completedAt = null, updatedAt = now))
                taskDao.deleteCompletedTaskRecord(taskId)
                markedUndoneNow = true
            }
        }
        if (markedDoneNow) {
            recordMitCompletionsIfApplicable(
                items = listOf(task.id to task.title) + completedSubtasksForMit,
                todayIso = todayIso
            )
            syncWeeklyBig3LinkedTaskIfApplicable(task.id, isDone = true, today = today)
            if (!skipPostHooks && prereqMap.isNotEmpty()) {
                val preloadedTasks = cachedTasksById
                val preloadedSubtasks = cachedSubtasksById
                val preloadedCompleted = cachedCompletedIds
                val allTasksAfter: List<TaskEntity>
                val allSubtasksAfter: List<SubtaskEntity>
                val completedIdsAfter: Set<Long>
                if (!advancedRecurring && preloadedTasks != null && preloadedSubtasks != null && preloadedCompleted != null) {
                    val patchedTask = updatedTaskAfterTx ?: task.copy(status = TaskStatus.DONE, completedAt = now, updatedAt = now)
                    val tasksMut = HashMap(preloadedTasks)
                    tasksMut[task.id] = patchedTask
                    allTasksAfter = tasksMut.values.toList()
                    val autoDoneSubSet = if (subtasksAutoCompleted) subtaskIdsToInvalidate.toSet() else emptySet()
                    allSubtasksAfter = if (autoDoneSubSet.isEmpty()) {
                        preloadedSubtasks.values.toList()
                    } else {
                        preloadedSubtasks.values.map { sub ->
                            if (sub.id in autoDoneSubSet) sub.copy(isDone = true) else sub
                        }
                    }
                    completedIdsAfter = preloadedCompleted + task.id
                } else {
                    allTasksAfter = taskDao.getAllTasksOnce()
                    allSubtasksAfter = taskDao.getAllSubtasksOnce()
                    completedIdsAfter = TaskDependencyEngine.extractCompletedRecordIds(taskDao.getAllCompletedTaskRecordsOnce())
                }
                val completedNodes = buildSet {
                    add(task.id)
                    if (subtasksAutoCompleted) {
                        subtaskIdsToInvalidate.forEach { add(FocusGoalFilter.encodeSubtaskFocusId(it)) }
                    }
                    completedRecurringSubtaskIds.forEach { add(FocusGoalFilter.encodeSubtaskFocusId(it)) }
                }
                val newlyUnlocked = TaskDependencyEngine.nodesNewlyUnlockedByCompleting(
                    completedNodeIds = completedNodes,
                    tasksAfterCompletion = allTasksAfter,
                    subtasksAfterCompletion = allSubtasksAfter,
                    prerequisitesMap = prereqMap,
                    completedRecordIdsAfter = completedIdsAfter,
                    today = today
                )
                if (newlyUnlocked.isNotEmpty()) {
                    val unlockMsg = if (newlyUnlocked.size == 1) {
                        "🔓 已解锁「${newlyUnlocked.first().displayTitle}」"
                    } else {
                        "🔓 已解锁 ${newlyUnlocked.size} 项后续任务"
                    }
                    toastMsg = if (toastMsg.isNullOrBlank()) unlockMsg else "$toastMsg · $unlockMsg"
                }
            }
        } else if (markedUndoneNow) {
            prefs.removeDailyMitDoneSnapshot(todayIso, taskId)
            syncWeeklyBig3LinkedTaskIfApplicable(taskId, isDone = false, today = today)
        }
        onSourceInvalidated("task", taskId)
        subtaskIdsToInvalidate.forEach { onSourceInvalidated("subtask", it) }
        if (!skipPostHooks) {
            evaluateAndLockAchievements()
            onDataMutated()
        }
        return toastMsg to subtaskIdsToInvalidate
    }

    private suspend fun syncWeeklyBig3LinkedTaskIfApplicable(taskId: Long, isDone: Boolean, today: DateYmd) {
        val pref = prefs.getSnapshot()
        if (pref.weeklyBig3Json.isBlank() || !pref.weeklyBig3Json.contains("linkedTaskId")) return
        val weekIso = com.example.core.RetentionAndRitualEngine.currentWeekIso(today, pref.weekStartDay)
        if (pref.weeklyPlanWeekIso != weekIso) return
        prefs.setWeeklyBig3LinkedTaskDone(weekIso = weekIso, taskId = taskId, isDone = isDone)
    }

    private suspend fun recordMitCompletionIfApplicable(rawMitId: Long, title: String, todayIso: String) {
        recordMitCompletionsIfApplicable(listOf(rawMitId to title), todayIso)
    }

    private suspend fun recordMitCompletionsIfApplicable(items: List<Pair<Long, String>>, todayIso: String) {
        if (items.isEmpty()) return
        val pref = prefs.getSnapshot()
        if (pref.dailyMitDateIso != todayIso) return
        val matched = items.filter { (rawMitId, _) -> rawMitId in pref.dailyMitTaskIds }
        if (matched.isEmpty()) return
        val existingSnaps = CompletedTaskLedger.parseMitDoneSnapshots(pref.dailyMitDoneSnapshotsJson, todayIso)
        val donePairs = LinkedHashMap<Long, String>()
        existingSnaps.forEach { donePairs[it.taskId] = it.title }
        matched.forEach { (rawMitId, title) ->
            val fallback = if (rawMitId < 0L) "(无标题子任务)" else "(无标题)"
            donePairs[rawMitId] = title.ifBlank { fallback }
        }

        var anyUndoneLive = false
        for (id in pref.dailyMitTaskIds) {
            if (id > 0L) {
                val t = taskDao.getTaskById(id) ?: continue
                if (t.isNote || t.status == TaskStatus.TRASHED || t.status == TaskStatus.ARCHIVED || t.status == TaskStatus.PURGED_HIDDEN) continue
                if (t.status == TaskStatus.DONE || t.id in donePairs) {
                    donePairs[t.id] = t.title.ifBlank { "(无标题)" }
                } else {
                    anyUndoneLive = true
                }
            } else if (id < 0L) {
                val sub = taskDao.getSubtaskById(-id) ?: continue
                val parent = taskDao.getTaskById(sub.taskId) ?: continue
                if (parent.isNote || parent.status == TaskStatus.TRASHED || parent.status == TaskStatus.ARCHIVED || parent.status == TaskStatus.PURGED_HIDDEN) continue
                if (sub.isDone || id in donePairs) {
                    donePairs[id] = sub.title.ifBlank { "(无标题子任务)" }
                } else {
                    anyUndoneLive = true
                }
            }
        }
        val allCleared = !anyUndoneLive && donePairs.isNotEmpty()
        prefs.recordDailyMitDoneSnapshots(
            dateIso = todayIso,
            doneItems = donePairs.entries.map { it.key to it.value },
            markAllCleared = allCleared
        )
    }

    suspend fun updateDailyMit(dateIso: String, taskIds: List<Long>) {
        prefs.setDailyMit(dateIso, taskIds)
        recomputeDailyMitClearedState(dateIso)
    }

    private suspend fun recomputeDailyMitClearedState(todayIso: String) {
        val pref = prefs.getSnapshot()
        val existingSnaps = CompletedTaskLedger.parseMitDoneSnapshots(pref.dailyMitDoneSnapshotsJson, todayIso)
        val hasTodayMitList = pref.dailyMitDateIso == todayIso && pref.dailyMitTaskIds.isNotEmpty()
        if (!hasTodayMitList && existingSnaps.isEmpty()) {
            if (pref.dailyMitClearedDateIso == todayIso) {
                prefs.clearDailyMitAllClearedIfMatching(todayIso)
            }
            return
        }
        val donePairs = LinkedHashMap<Long, String>()
        existingSnaps.forEach { donePairs[it.taskId] = it.title }
        var anyUndoneLive = false
        if (hasTodayMitList) {
            for (id in pref.dailyMitTaskIds) {
                if (id > 0L) {
                    val t = taskDao.getTaskById(id) ?: continue
                    if (t.isNote || t.status == TaskStatus.TRASHED || t.status == TaskStatus.ARCHIVED || t.status == TaskStatus.PURGED_HIDDEN) continue
                    if (t.status == TaskStatus.DONE || t.id in donePairs) {
                        donePairs[t.id] = t.title.ifBlank { "(无标题)" }
                    } else {
                        anyUndoneLive = true
                    }
                } else if (id < 0L) {
                    val sub = taskDao.getSubtaskById(-id) ?: continue
                    val parent = taskDao.getTaskById(sub.taskId) ?: continue
                    if (parent.isNote || parent.status == TaskStatus.TRASHED || parent.status == TaskStatus.ARCHIVED || parent.status == TaskStatus.PURGED_HIDDEN) continue
                    if (sub.isDone || id in donePairs) {
                        donePairs[id] = sub.title.ifBlank { "(无标题子任务)" }
                    } else {
                        anyUndoneLive = true
                    }
                }
            }
        }
        val allCleared = !anyUndoneLive && donePairs.isNotEmpty()
        if (allCleared) {
            prefs.recordDailyMitDoneSnapshots(
                dateIso = todayIso,
                doneItems = donePairs.entries.map { it.key to it.value },
                markAllCleared = true
            )
        } else if (pref.dailyMitClearedDateIso == todayIso) {
            prefs.clearDailyMitAllClearedIfMatching(todayIso)
        }
    }

    suspend fun toggleTaskPin(taskId: Long) {
        val task = taskDao.getTaskById(taskId) ?: return
        val now = System.currentTimeMillis()
        taskDao.updateTask(
            task.copy(
                isPinned = !task.isPinned,
                pinnedAt = if (!task.isPinned) now else 0L,
                updatedAt = now
            )
        )
        onDataMutatedNoAlarms()
    }

    suspend fun archiveTask(taskId: Long) {
        val task = taskDao.getTaskById(taskId) ?: return
        val subIds = taskDao.getSubtasksOnce(taskId).map { it.id }
        var deletedTimeboxIds: List<Long> = emptyList()
        db.withTransaction {
            taskDao.updateTask(task.copy(status = TaskStatus.ARCHIVED, updatedAt = System.currentTimeMillis()))
            val linkedIds = calDao.getTimeboxEventsOnce()
                .filter { TimeboxEventUtil.extractLinkedTaskId(it) == taskId }
                .map { it.id }
            if (linkedIds.isNotEmpty()) {
                linkedIds.chunked(500).forEach { calDao.deleteEventsByIds(it) }
                deletedTimeboxIds = linkedIds
            }
        }
        if (!task.isNote) {
            recomputeDailyMitClearedState(DateTimeUtil.today().toIsoString())
        }
        onSourceInvalidated("task", taskId)
        subIds.forEach { onSourceInvalidated("subtask", it) }
        deletedTimeboxIds.forEach { onSourceInvalidated("event", it) }
        onDataMutated()
    }

    suspend fun restoreArchivedTask(taskId: Long) {
        val task = taskDao.getTaskById(taskId) ?: return
        val today = DateTimeUtil.today()
        val todayIso = today.toIsoString()
        db.withTransaction {
            taskDao.updateTask(task.copy(status = TaskStatus.TODO, completedAt = null, updatedAt = System.currentTimeMillis()))
            taskDao.deleteCompletedTaskRecord(taskId)
        }
        prefs.removeDailyMitDoneSnapshot(todayIso, taskId)
        if (!task.isNote) {
            recomputeDailyMitClearedState(todayIso)
        }
        syncWeeklyBig3LinkedTaskIfApplicable(taskId, isDone = false, today = today)
        evaluateAndLockAchievements()
        onDataMutated()
    }

    suspend fun batchRestoreArchivedTasks(ids: Set<Long>): Int {
        if (ids.isEmpty()) return 0
        val today = DateTimeUtil.today()
        val todayIso = today.toIsoString()
        val now = System.currentTimeMillis()
        val restoredIds = mutableListOf<Long>()
        var anyNonNoteRestored = false
        db.withTransaction {
            val taskMap = ids.chunked(500).flatMap { taskDao.getTasksByIds(it) }.associateBy { it.id }
            ids.forEach { id ->
                val task = taskMap[id] ?: return@forEach
                if (task.status == TaskStatus.ARCHIVED) {
                    taskDao.updateTask(task.copy(status = TaskStatus.TODO, completedAt = null, updatedAt = now))
                    taskDao.deleteCompletedTaskRecord(id)
                    restoredIds.add(id)
                    if (!task.isNote) anyNonNoteRestored = true
                }
            }
        }
        if (restoredIds.isNotEmpty()) {
            restoredIds.forEach { id ->
                prefs.removeDailyMitDoneSnapshot(todayIso, id)
                syncWeeklyBig3LinkedTaskIfApplicable(id, isDone = false, today = today)
            }
            if (anyNonNoteRestored) {
                recomputeDailyMitClearedState(todayIso)
            }
            evaluateAndLockAchievements()
            onDataMutated()
        }
        return restoredIds.size
    }

    suspend fun duplicateTask(taskId: Long): Long? {
        val original = taskDao.getTaskById(taskId) ?: return null
        val subtasks = taskDao.getSubtasksOnce(taskId)
        val reminders = taskDao.getRemindersForTaskOnce(taskId)
        val now = System.currentTimeMillis()
        val origExcludedIds = prefs.getSnapshot().focusGoalExcludedTaskIds
        val duplicatedExcludedSubNodeIds = mutableListOf<Long>()
        val newId = db.withTransaction {
            val inserted = taskDao.insertTask(
                original.copy(
                    id = 0,
                    status = TaskStatus.TODO,
                    progress = 0,
                    isPinned = false,
                    pinnedAt = 0L,
                    exceptionDatesCsv = "", // F-13.7: clear exceptions when duplicating
                    completedAt = null,
                    createdAt = now,
                    updatedAt = now
                )
            )
            subtasks.forEach { s ->
                val subExcluded = s.excludeFromFocusGoal || FocusGoalFilter.encodeSubtaskFocusId(s.id) in origExcludedIds
                val newSubId = taskDao.insertSubtask(
                    s.copy(
                        id = 0,
                        taskId = inserted,
                        isDone = false,
                        progress = 0,
                        excludeFromFocusGoal = subExcluded,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                if (subExcluded) {
                    duplicatedExcludedSubNodeIds.add(FocusGoalFilter.encodeSubtaskFocusId(newSubId))
                }
            }
            reminders.forEach { r ->
                taskDao.insertReminder(r.copy(id = 0, taskId = inserted))
            }
            inserted
        }
        if (!original.isNote) {
            prefs.copyTaskMetadata(
                sourceTaskId = taskId,
                targetTaskId = newId,
                excludedSubtaskNodeIds = duplicatedExcludedSubNodeIds
            )
        }
        val needsAlarms = !original.isNote && (
            reminders.isNotEmpty() ||
                subtasks.any { !it.reminderTimeHm.isNullOrBlank() || it.remindersCsv.isNotBlank() }
        )
        if (needsAlarms) onDataMutated() else onDataMutatedNoAlarms()
        return newId
    }

    /**
     * Soft-delete a task into the Recycle Bin (preserving subtasks, reminders, and attachments for restoration).
     * Immediately revokes active alarms/notifications and returns a 5-second Undo snapshot.
     */
    suspend fun moveTaskToTrash(taskId: Long): UndoSnapshot.TrashedTask? {
        val task = taskDao.getTaskById(taskId) ?: return null
        if (task.status == TaskStatus.TRASHED || task.status == TaskStatus.PURGED_HIDDEN) return null
        val now = System.currentTimeMillis()
        val subs = taskDao.getSubtasksOnce(taskId)
        val subIds = subs.map { it.id }
        var linkedTimeboxes: List<CalendarEventEntity> = emptyList()
        db.withTransaction {
            if (!task.isNote && task.completedAt != null) {
                taskDao.upsertCompletedTaskRecord(
                    CompletedTaskRecordEntity(
                        taskId = task.id,
                        title = task.title,
                        tagsCsv = task.tagsCsv,
                        createdAt = task.createdAt,
                        completedAt = task.completedAt
                    )
                )
            }
            taskDao.updateTask(
                task.copy(
                    status = TaskStatus.TRASHED,
                    isPinned = false,
                    pinnedAt = 0L,
                    updatedAt = now
                )
            )
            // Soft-trash any linked Day View timebox blocks so they disappear from Calendar
            // while remaining restorable via Undo, Recycle Bin restore, or hidden retention recovery.
            linkedTimeboxes = calDao.getTimeboxEventsOnce()
                .filter { !it.isTrashed && TimeboxEventUtil.extractLinkedTaskId(it) == taskId }
            linkedTimeboxes.forEach { ev ->
                calDao.updateEvent(ev.copy(isTrashed = true, trashedAt = now, updatedAt = now))
            }
        }
        if (!task.isNote) {
            val todayIso = DateTimeUtil.today().toIsoString()
            val mitSyncItems = buildList {
                if (task.completedAt != null) add(task.id to task.title)
                subs.forEach { sub ->
                    if (sub.isDone) {
                        add(MitTargetId.forSubtask(sub.id) to sub.title)
                    }
                }
            }
            if (mitSyncItems.isNotEmpty()) {
                recordMitCompletionsIfApplicable(mitSyncItems, todayIso)
            }
            recomputeDailyMitClearedState(todayIso)
        }
        onSourceInvalidated("task", taskId)
        subIds.forEach { onSourceInvalidated("subtask", it) }
        linkedTimeboxes.forEach { onSourceInvalidated("event", it.id) }
        onDataMutated()
        return UndoSnapshot.TrashedTask(previousTask = task, linkedTimeboxEvents = linkedTimeboxes)
    }

    /**
     * Restore a task from the Recycle Bin or hidden retention pool back to its prior completion state
     * (DONE if completedAt != null, else TODO), restoring any soft-trashed/hidden linked timebox blocks too.
     */
    suspend fun restoreTaskFromTrash(taskId: Long): Boolean {
        val task = taskDao.getTaskById(taskId) ?: return false
        if (task.status != TaskStatus.TRASHED && task.status != TaskStatus.PURGED_HIDDEN) return false
        val targetStatus = if (task.completedAt != null) TaskStatus.DONE else TaskStatus.TODO
        val now = System.currentTimeMillis()
        db.withTransaction {
            taskDao.updateTask(
                task.copy(
                    status = targetStatus,
                    purgedAt = null,
                    updatedAt = now
                )
            )
            calDao.getAllTimeboxEventsIncludingHiddenOnce()
                .filter { (it.isTrashed || it.purgedAt != null) && TimeboxEventUtil.extractLinkedTaskId(it) == taskId }
                .forEach { ev ->
                    calDao.updateEvent(
                        ev.copy(
                            isTrashed = false,
                            trashedAt = null,
                            purgedAt = null,
                            updatedAt = now
                        )
                    )
                }
        }
        if (!task.isNote) {
            recomputeDailyMitClearedState(DateTimeUtil.today().toIsoString())
        }
        onDataMutated()
        return true
    }

    /**
     * Single permanent delete returning UndoSnapshot (kept for explicit undoable permanent actions).
     */
    suspend fun deleteTaskForUndo(taskId: Long): UndoSnapshot.DeletedTask? {
        val task = taskDao.getTaskById(taskId) ?: return null
        val subs = taskDao.getSubtasksOnce(taskId)
        val rems = taskDao.getRemindersForTaskOnce(taskId)
        val atts = taskDao.getAttachmentsForTaskOnce(taskId)
        val removedNodeIds = buildSet {
            add(taskId)
            subs.forEach { add(FocusGoalFilter.encodeSubtaskFocusId(it.id)) }
        }
        val currentPrereqMap = TaskDependencyEngine.parsePrerequisites(prefs.getSnapshot().taskPrerequisitesJson)
        val affectedEdges = buildList {
            currentPrereqMap.forEach { (depId, prereqs) ->
                prereqs.forEach { prereqId ->
                    if (depId in removedNodeIds || prereqId in removedNodeIds) {
                        add(depId to prereqId)
                    }
                }
            }
        }
        var linkedTimeboxes: List<CalendarEventEntity> = emptyList()
        db.withTransaction {
            if (!task.isNote && task.completedAt != null) {
                taskDao.upsertCompletedTaskRecord(
                    CompletedTaskRecordEntity(
                        taskId = task.id,
                        title = task.title,
                        tagsCsv = task.tagsCsv,
                        createdAt = task.createdAt,
                        completedAt = task.completedAt
                    )
                )
            }
            taskDao.deleteSubtasksByTaskId(taskId)
            taskDao.deleteRemindersByTaskId(taskId)
            taskDao.deleteAttachmentsByTaskId(taskId)
            taskDao.deleteTaskById(taskId)
            linkedTimeboxes = calDao.getTimeboxEventsOnce()
                .filter { TimeboxEventUtil.extractLinkedTaskId(it) == taskId }
            if (linkedTimeboxes.isNotEmpty()) {
                linkedTimeboxes.map { it.id }.chunked(500).forEach { calDao.deleteEventsByIds(it) }
            }
        }
        // Fixes B-01: immediately revoke alarm, snooze, and active notification
        onSourceInvalidated("task", taskId)
        subs.forEach { onSourceInvalidated("subtask", it.id) }
        linkedTimeboxes.forEach { onSourceInvalidated("event", it.id) }
        prefs.removeNodesFromPrerequisites(removedNodeIds)
        onDataMutated()
        return UndoSnapshot.DeletedTask(task, subs, rems, atts, linkedTimeboxes, affectedEdges)
    }

    /**
     * Permanently clear a task from Recycle Bin.
     * When [forceImmediate] is false and `trashPurgeDelayDays > 0`, hides the task in pending-purge state
     * before physical deletion. Always preserves completed-task reward credit in `completed_task_records`.
     */
    suspend fun deleteTaskPermanently(taskId: Long, forceImmediate: Boolean = false) {
        val task = taskDao.getTaskById(taskId) ?: return
        val subs = taskDao.getSubtasksOnce(taskId)
        val subIds = subs.map { it.id }
        val prefSnap = prefs.getSnapshot()
        val delayDays = if (forceImmediate) 0 else prefSnap.trashPurgeDelayDays
        val now = System.currentTimeMillis()
        if (!task.isNote) {
            if (task.completedAt != null) {
                taskDao.upsertCompletedTaskRecord(
                    CompletedTaskRecordEntity(
                        taskId = task.id,
                        title = task.title,
                        tagsCsv = task.tagsCsv,
                        createdAt = task.createdAt,
                        completedAt = task.completedAt
                    )
                )
            }
            val mitSyncItems = buildList {
                if (task.completedAt != null) add(task.id to task.title)
                subs.forEach { sub ->
                    if (sub.isDone) {
                        add(MitTargetId.forSubtask(sub.id) to sub.title)
                    }
                }
            }
            if (mitSyncItems.isNotEmpty()) {
                recordMitCompletionsIfApplicable(mitSyncItems, DateTimeUtil.today().toIsoString())
            }
        }
        val affectedTimeboxIds = mutableListOf<Long>()
        if (delayDays > 0) {
            db.withTransaction {
                taskDao.updateTask(
                    task.copy(
                        status = TaskStatus.PURGED_HIDDEN,
                        purgedAt = now,
                        isPinned = false,
                        pinnedAt = 0L,
                        updatedAt = now
                    )
                )
                calDao.getAllTimeboxEventsIncludingHiddenOnce()
                    .filter { TimeboxEventUtil.extractLinkedTaskId(it) == taskId }
                    .forEach { ev ->
                        calDao.updateEvent(
                            ev.copy(
                                isTrashed = true,
                                trashedAt = ev.trashedAt ?: now,
                                purgedAt = now,
                                updatedAt = now
                            )
                        )
                        affectedTimeboxIds.add(ev.id)
                    }
            }
        } else {
            val atts = taskDao.getAttachmentsForTaskOnce(taskId)
            db.withTransaction {
                taskDao.deleteSubtasksByTaskId(taskId)
                taskDao.deleteRemindersByTaskId(taskId)
                taskDao.deleteAttachmentsByTaskId(taskId)
                taskDao.deleteTaskById(taskId)
                val linkedIds = calDao.getAllTimeboxEventsIncludingHiddenOnce()
                    .filter { TimeboxEventUtil.extractLinkedTaskId(it) == taskId }
                    .map { it.id }
                if (linkedIds.isNotEmpty()) {
                    linkedIds.chunked(500).forEach { calDao.deleteEventsByIds(it) }
                    affectedTimeboxIds.addAll(linkedIds)
                }
            }
            atts.forEach { runCatching { File(it.filePath).delete() } }
            val excludedIds = prefSnap.focusGoalExcludedTaskIds
            val excludedSubNodeIds = subs.asSequence()
                .filter { sub ->
                    val encoded = FocusGoalFilter.encodeSubtaskFocusId(sub.id)
                    sub.excludeFromFocusGoal || taskId in excludedIds || encoded in excludedIds
                }
                .map { FocusGoalFilter.encodeSubtaskFocusId(it.id) }
                .toSet()
            pruneDeletedTaskPreferencesPreservingFocusHistory(
                taskIds = listOf(taskId),
                subtaskNodeIds = subIds.map { FocusGoalFilter.encodeSubtaskFocusId(it) },
                excludedSubtaskNodeIdsBeforeDelete = excludedSubNodeIds
            )
        }
        if (!task.isNote) {
            recomputeDailyMitClearedState(DateTimeUtil.today().toIsoString())
        }
        onSourceInvalidated("task", taskId)
        subIds.forEach { onSourceInvalidated("subtask", it) }
        affectedTimeboxIds.forEach { onSourceInvalidated("event", it) }
        onDataMutated()
    }

    /**
     * Recurring task instance deletion:
     * scope: 0 = this instance only, 1 = this and future, 2 = entire series (moves to Recycle Bin).
     * Returns structured result with optional warning/error string and UndoSnapshot when moved to Recycle Bin.
     */
    suspend fun deleteRecurringTaskScope(taskId: Long, instanceDate: DateYmd, scope: Int): RecurringTaskDeleteResult {
        val task = taskDao.getTaskById(taskId) ?: return RecurringTaskDeleteResult(ok = false, message = "任务不存在")
        val rule = task.recurrenceRule
        if (rule.isNullOrBlank() || scope == 2) {
            val snap = moveTaskToTrash(taskId)
            return RecurringTaskDeleteResult(
                ok = true,
                message = if (snap == null) "已移入回收站" else null,
                trashedSnapshot = snap
            )
        }
        val anchor = task.recurrenceAnchorDate?.let { DateYmd.parse(it) }
            ?: task.dueAt?.let { DateTimeUtil.fromMillis(it) }
            ?: instanceDate
        val now = System.currentTimeMillis()
        if (scope == 0) {
            val exceptions = RecurrenceEngine.parseExceptions(task.exceptionDatesCsv).toMutableSet()
            if (exceptions.size >= RecurrenceEngine.EXCEPTION_MAX_LIMIT && instanceDate !in exceptions) {
                // Fixes B-03: Visible block at 200 instead of silent truncation
                return RecurringTaskDeleteResult(
                    ok = false,
                    message = "该重复任务的例外已达上限（200 条），请改用「此实例及以后」或「整个序列」删除"
                )
            }
            exceptions.add(instanceDate)
            val updatedExceptionsCsv = RecurrenceEngine.serializeExceptions(exceptions)
            val currentDueDate = task.dueAt?.let { DateTimeUtil.fromMillis(it) }
            val subIdsToInvalidate = mutableListOf<Long>()
            if (currentDueDate == null || currentDueDate == instanceDate) {
                val nextDate = RecurrenceEngine.nextOccurrenceAfter(anchor, instanceDate, rule, exceptions)
                if (nextDate == null) {
                    val snap = moveTaskToTrash(taskId)
                    return RecurringTaskDeleteResult(
                        ok = true,
                        message = if (snap == null) "已移入回收站" else null,
                        trashedSnapshot = snap
                    )
                } else {
                    val nextDue = if (task.isAllDay || task.dueAt == null) nextDate.toStartOfDayMillis()
                    else {
                        val hm = DateTimeUtil.timeFromMillis(task.dueAt)
                        nextDate.toMillisAt(hm.hour, hm.minute)
                    }
                    db.withTransaction {
                        taskDao.updateTask(
                            task.copy(
                                dueAt = nextDue,
                                progress = 0,
                                exceptionDatesCsv = updatedExceptionsCsv,
                                updatedAt = now
                            )
                        )
                        val subs = taskDao.getSubtasksOnce(taskId)
                        subs.forEach { sub ->
                            if (sub.recurrenceRule.isNullOrBlank()) {
                                taskDao.updateSubtask(sub.copy(isDone = false, progress = 0, updatedAt = now))
                                subIdsToInvalidate.add(sub.id)
                            }
                        }
                    }
                }
            } else {
                // Deleting a future occurrence: record exception without skipping earlier pending occurrences
                taskDao.updateTask(task.copy(exceptionDatesCsv = updatedExceptionsCsv, updatedAt = now))
            }
            onSourceInvalidated("task", taskId)
            subIdsToInvalidate.forEach { onSourceInvalidated("subtask", it) }
            onDataMutated()
            val warn = if (exceptions.size >= RecurrenceEngine.EXCEPTION_WARN_THRESHOLD) {
                "该重复任务的例外已接近上限（${exceptions.size}/200 条），建议后续改用「此实例及以后」"
            } else null
            return RecurringTaskDeleteResult(ok = true, message = warn)
        } else {
            // scope == 1: this instance and future
            val cutBefore = instanceDate.plusDays(-1)
            val currentDueDate = task.dueAt?.let { DateTimeUtil.fromMillis(it) }
            if (cutBefore < anchor || currentDueDate == null || currentDueDate >= instanceDate) {
                // No uncompleted occurrence remains before instanceDate: move to Recycle Bin
                // without fabricating a fake DONE completion or rewards.
                val snap = moveTaskToTrash(taskId)
                return RecurringTaskDeleteResult(
                    ok = true,
                    message = if (snap == null) "已删除此实例及以后（已移入回收站）" else null,
                    trashedSnapshot = snap
                )
            } else {
                // Keep the earlier pending occurrence active as TODO, truncating future recurrences.
                val truncatedRule = RecurrenceEngine.truncateUntil(rule, instanceDate)
                taskDao.updateTask(
                    task.copy(
                        recurrenceRule = truncatedRule,
                        updatedAt = now
                    )
                )
                onSourceInvalidated("task", taskId)
                onDataMutated()
                return RecurringTaskDeleteResult(ok = true, message = "已终止后续重复计划")
            }
        }
    }

    /**
     * Completes selected TODO tasks in topological passes so that if both a prerequisite and its
     * dependent task are selected together, completing the prerequisite unlocks the dependent task
     * in the next pass. Returns `(completedCount, blockedCount)`.
     */
    suspend fun batchCompleteTasks(ids: Set<Long>): Pair<Int, Int> {
        if (ids.isEmpty()) return 0 to 0
        val prereqMap = TaskDependencyEngine.parsePrerequisites(prefs.getSnapshot().taskPrerequisitesJson)
        var tasksById = if (prereqMap.isEmpty()) {
            ids.chunked(500).flatMap { taskDao.getTasksByIds(it) }.associateBy { it.id }
        } else {
            taskDao.getAllTasksOnce().associateBy { it.id }
        }
        var subtasksById = if (prereqMap.isNotEmpty()) taskDao.getAllSubtasksOnce().associateBy { it.id } else emptyMap()
        var completedIds = if (prereqMap.isNotEmpty()) {
            TaskDependencyEngine.extractCompletedRecordIds(taskDao.getAllCompletedTaskRecordsOnce())
        } else emptySet()

        val pending = ids.filter { id ->
            val t = tasksById[id]
            t != null && !t.isNote && t.status == TaskStatus.TODO
        }.toMutableList()
        var completedCount = 0
        while (pending.isNotEmpty()) {
            var progressed = false
            var anySubtaskChanged = false
            val remaining = mutableListOf<Long>()
            for (id in pending) {
                val (msg, invalidatedSubIds) = toggleTaskCompletionInternal(
                    taskId = id,
                    skipPostHooks = true,
                    prereqMapOverride = prereqMap,
                    tasksByIdOverride = tasksById,
                    subtasksByIdOverride = subtasksById,
                    completedIdsOverride = completedIds
                )
                if (msg != null && msg.startsWith("🔒")) {
                    remaining.add(id)
                } else {
                    completedCount++
                    progressed = true
                    if (invalidatedSubIds.isNotEmpty()) {
                        anySubtaskChanged = true
                    }
                }
            }
            pending.clear()
            pending.addAll(remaining)
            if (!progressed) break
            if (pending.isNotEmpty() && prereqMap.isNotEmpty()) {
                // Refresh snapshots once per dependency pass so newly completed prerequisites unlock dependents
                tasksById = taskDao.getAllTasksOnce().associateBy { it.id }
                if (anySubtaskChanged) {
                    subtasksById = taskDao.getAllSubtasksOnce().associateBy { it.id }
                }
                completedIds = TaskDependencyEngine.extractCompletedRecordIds(taskDao.getAllCompletedTaskRecordsOnce())
            }
        }
        if (completedCount > 0) {
            evaluateAndLockAchievements()
            onDataMutated()
        }
        return completedCount to pending.size
    }

    suspend fun batchRescheduleTasks(ids: Set<Long>, targetDueAt: Long?, isAllDay: Boolean): Int {
        if (ids.isEmpty()) return 0
        val now = System.currentTimeMillis()
        val fallbackAnchor = targetDueAt?.let { DateTimeUtil.fromMillis(it).toIsoString() }
        val rescheduledIds = mutableListOf<Long>()
        db.withTransaction {
            val taskMap = ids.chunked(500).flatMap { taskDao.getTasksByIds(it) }.associateBy { it.id }
            ids.forEach { id ->
                val t = taskMap[id] ?: return@forEach
                if (!t.isNote && t.status == TaskStatus.TODO) {
                    val hasRecurrence = !t.recurrenceRule.isNullOrBlank()
                    taskDao.updateTask(
                        t.copy(
                            dueAt = targetDueAt,
                            isAllDay = if (targetDueAt == null) false else isAllDay,
                            recurrenceRule = if (targetDueAt == null) null else t.recurrenceRule,
                            recurrenceAnchorDate = when {
                                targetDueAt == null -> null
                                hasRecurrence -> t.recurrenceAnchorDate?.takeIf { it.isNotBlank() } ?: fallbackAnchor
                                else -> t.recurrenceAnchorDate
                            },
                            exceptionDatesCsv = if (targetDueAt == null) "" else t.exceptionDatesCsv,
                            updatedAt = now
                        )
                    )
                    if (targetDueAt == null) {
                        val existingRems = taskDao.getRemindersForTaskOnce(id)
                        val independentRems = existingRems.filterNot { TaskReminderEngine.dependsOnDueDate(it) }
                        if (independentRems.size != existingRems.size) {
                            taskDao.deleteRemindersByTaskId(id)
                            independentRems.forEach { r ->
                                taskDao.insertReminder(r.copy(id = 0, taskId = id))
                            }
                        }
                    }
                    rescheduledIds.add(id)
                }
            }
        }
        if (rescheduledIds.isNotEmpty()) {
            rescheduledIds.forEach { onSourceRescheduled("task", it) }
            onDataMutated()
        }
        return rescheduledIds.size
    }

    suspend fun batchRescheduleTasksPreservingTimeIds(
        ids: Collection<Long>,
        targetDate: DateYmd,
        defaultAllDayHour: Int = 9
    ): List<Long> {
        if (ids.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        val safeHour = defaultAllDayHour.coerceIn(0, 23)
        val rescheduledIds = mutableListOf<Long>()
        db.withTransaction {
            val taskMap = ids.distinct().chunked(500).flatMap { taskDao.getTasksByIds(it) }.associateBy { it.id }
            ids.distinct().forEach { id ->
                val t = taskMap[id] ?: return@forEach
                if (!t.isNote && t.status == TaskStatus.TODO) {
                    val targetMs = if (t.dueAt != null && !t.isAllDay) {
                        val hm = DateTimeUtil.timeFromMillis(t.dueAt)
                        targetDate.toMillisAt(hm.hour, hm.minute)
                    } else {
                        targetDate.toMillisAt(safeHour, 0)
                    }
                    val targetIsAllDay = if (t.dueAt == null) true else t.isAllDay
                    val nextAnchor = if (!t.recurrenceRule.isNullOrBlank()) {
                        t.recurrenceAnchorDate?.takeIf { it.isNotBlank() }
                            ?: t.dueAt?.let { DateTimeUtil.fromMillis(it).toIsoString() }
                            ?: targetDate.toIsoString()
                    } else {
                        t.recurrenceAnchorDate
                    }
                    taskDao.updateTask(
                        t.copy(
                            dueAt = targetMs,
                            isAllDay = targetIsAllDay,
                            recurrenceAnchorDate = nextAnchor,
                            updatedAt = now
                        )
                    )
                    rescheduledIds.add(id)
                }
            }
        }
        if (rescheduledIds.isNotEmpty()) {
            rescheduledIds.forEach { onSourceRescheduled("task", it) }
            onDataMutated()
        }
        return rescheduledIds
    }

    suspend fun batchRescheduleTasksPreservingTime(
        ids: Collection<Long>,
        targetDate: DateYmd,
        defaultAllDayHour: Int = 9
    ): Int = batchRescheduleTasksPreservingTimeIds(ids, targetDate, defaultAllDayHour).size

    suspend fun batchPostponeTasksToTomorrowIds(ids: Collection<Long>, tomorrow: DateYmd): List<Long> =
        batchRescheduleTasksPreservingTimeIds(ids = ids, targetDate = tomorrow, defaultAllDayHour = 9)

    suspend fun batchPostponeTasksToTomorrow(ids: Collection<Long>, tomorrow: DateYmd): Int =
        batchPostponeTasksToTomorrowIds(ids = ids, tomorrow = tomorrow).size

    suspend fun batchCreateTasks(
        tasks: List<TaskEntity>,
        defaultReminderOffsetMinutes: Int? = null
    ): List<Long> {
        if (tasks.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        val insertedIds = mutableListOf<Long>()
        var anyAlarmRelevant = false
        db.withTransaction {
            val existingTags = orgDao.getTagsOnce()
            val validCustomListIds = orgDao.getListsOnce().filter { !it.isDefault }.mapTo(HashSet()) { it.id }
            val validSectionsByList = orgDao.getAllSectionsOnce()
                .groupBy({ it.listId }, { it.id })
                .mapValues { (_, secIds) -> secIds.toHashSet() }
            var nextColorIdx = existingTags.size
            val canonicalTagsByLower = HashMap<String, String>(existingTags.size * 2)
            existingTags.forEach { existing ->
                canonicalTagsByLower.putIfAbsent(existing.name.lowercase(Locale.ROOT), existing.name)
            }
            tasks.forEach { raw ->
                val rawNormalizedTags = parseTagNames(raw.tagsCsv)
                val canonicalTaskTags = rawNormalizedTags.map { tagName ->
                    val key = tagName.lowercase(Locale.ROOT)
                    val existingName = canonicalTagsByLower[key]
                    if (existingName != null) {
                        existingName
                    } else {
                        val color = PresetSixColors[nextColorIdx % PresetSixColors.size]
                        orgDao.insertTagIgnore(TagEntity(name = tagName, colorArgb = color))
                        canonicalTagsByLower[key] = tagName
                        nextColorIdx++
                        tagName
                    }
                }.distinct()
                val normalizedTagsCsv = canonicalTaskTags.joinToString(",")
                val normalizedQuadrant = if (raw.quadrant != TaskQuadrant.UNASSIGNED) {
                    raw.quadrant
                } else {
                    TaskQuadrant.fromPriority(raw.priority)
                }
                val normalizedPriority = TaskQuadrant.toPriority(normalizedQuadrant)
                val nextDueDate = raw.dueAt?.let { DateTimeUtil.fromMillis(it) }
                val anchorDate = if (!raw.recurrenceRule.isNullOrBlank()) {
                    raw.recurrenceAnchorDate ?: nextDueDate?.toIsoString() ?: DateTimeUtil.today().toIsoString()
                } else null
                val normalizedListId = raw.listId?.takeIf { it in validCustomListIds }
                val normalizedSectionId = if (normalizedListId == null) {
                    null
                } else {
                    raw.sectionId?.takeIf { it in validSectionsByList[normalizedListId].orEmpty() }
                }
                val toSave = raw.copy(
                    id = 0,
                    listId = normalizedListId,
                    quadrant = normalizedQuadrant,
                    priority = normalizedPriority,
                    tagsCsv = normalizedTagsCsv,
                    sectionId = normalizedSectionId,
                    recurrenceAnchorDate = anchorDate,
                    createdAt = now,
                    updatedAt = now
                )
                val insertedId = taskDao.insertTask(toSave)
                if (!toSave.isNote && toSave.status == TaskStatus.TODO && toSave.dueAt != null) {
                    anyAlarmRelevant = true
                    if (defaultReminderOffsetMinutes != null && defaultReminderOffsetMinutes >= 0) {
                        taskDao.insertReminder(
                            TaskReminderEntity(taskId = insertedId, offsetMinutes = defaultReminderOffsetMinutes)
                        )
                    }
                }
                insertedIds.add(insertedId)
            }
        }
        if (insertedIds.isNotEmpty()) {
            if (anyAlarmRelevant) onDataMutated() else onDataMutatedNoAlarms()
        }
        return insertedIds
    }

    suspend fun batchUpdateTasksQuadrant(ids: Set<Long>, quadrant: Int): Int {
        if (ids.isEmpty()) return 0
        val now = System.currentTimeMillis()
        val mappedPriority = TaskQuadrant.toPriority(quadrant)
        var updated = 0
        db.withTransaction {
            val taskMap = ids.chunked(500).flatMap { taskDao.getTasksByIds(it) }.associateBy { it.id }
            ids.forEach { id ->
                val t = taskMap[id] ?: return@forEach
                if (!t.isNote && t.status != TaskStatus.TRASHED && t.status != TaskStatus.PURGED_HIDDEN) {
                    taskDao.updateTask(
                        t.copy(
                            quadrant = quadrant,
                            priority = mappedPriority,
                            updatedAt = now
                        )
                    )
                    updated++
                }
            }
        }
        if (updated > 0) onDataMutatedNoAlarms()
        return updated
    }

    /**
     * Bumps a task's progress percentage. If reaching 100% on a TODO task that is blocked by
     * unfinished prerequisites, aborts before mutating progress and returns `null to lockMessage`.
     */
    suspend fun bumpTaskProgress(taskId: Long, deltaPercent: Int = 25): Pair<Int?, String?> {
        val task = taskDao.getTaskById(taskId) ?: return null to null
        if (task.isNote || task.status != TaskStatus.TODO) return null to null
        val next = (task.progress + deltaPercent).coerceIn(0, 100)
        if (next >= 100 && task.status == TaskStatus.TODO) {
            val lockMsg = getBlockingPrerequisitesMessage(taskId, includeUndoneSubtaskPrerequisites = true)
            if (lockMsg != null) {
                return null to lockMsg
            }
        }
        val now = System.currentTimeMillis()
        taskDao.updateTask(task.copy(progress = next, updatedAt = now))
        val msg = if (next >= 100 && task.status == TaskStatus.TODO) {
            toggleTaskCompletion(taskId)
        } else {
            onDataMutatedNoAlarms()
            null
        }
        return next to msg
    }

    suspend fun batchMoveTasksToList(ids: Set<Long>, targetListId: Long?) {
        if (ids.isEmpty()) return
        val now = System.currentTimeMillis()
        val normalizedTargetListId = targetListId?.let { lid ->
            val targetList = orgDao.getListById(lid)
            if (targetList == null || targetList.isDefault) null else lid
        }
        val targetSections = normalizedTargetListId?.let { orgDao.getSectionsForListOnce(it) }.orEmpty()
        val targetSectionIdByName = if (targetSections.isNotEmpty()) {
            targetSections.associate { it.name to it.id }
        } else {
            emptyMap()
        }
        val allSecMap = if (targetSectionIdByName.isNotEmpty()) {
            orgDao.getAllSectionsOnce().associateBy { it.id }
        } else {
            emptyMap()
        }
        db.withTransaction {
            val taskMap = ids.chunked(500).flatMap { taskDao.getTasksByIds(it) }.associateBy { it.id }
            ids.forEach { id ->
                val t = taskMap[id] ?: return@forEach
                if (t.status == TaskStatus.PURGED_HIDDEN) return@forEach
                val newSecId = if (normalizedTargetListId == null || t.sectionId == null || targetSectionIdByName.isEmpty()) {
                    null
                } else {
                    allSecMap[t.sectionId]?.name?.let { targetSectionIdByName[it] }
                }
                taskDao.updateTask(t.copy(listId = normalizedTargetListId, sectionId = newSecId, updatedAt = now))
            }
        }
        onDataMutatedNoAlarms()
    }

    suspend fun batchMoveTasksToTrash(ids: Set<Long>) {
        if (ids.isEmpty()) return
        val now = System.currentTimeMillis()
        val doneTasksToSync = mutableListOf<Pair<Long, String>>()
        val trashedTaskIds = mutableSetOf<Long>()
        val subtaskIdsToInvalidate = mutableListOf<Long>()
        val timeboxIdsToInvalidate = mutableListOf<Long>()
        db.withTransaction {
            val idChunks = ids.chunked(500)
            val taskMap = idChunks.flatMap { taskDao.getTasksByIds(it) }.associateBy { it.id }
            val subtasksByTaskId = idChunks.flatMap { taskDao.getSubtasksByTaskIds(it) }.groupBy { it.taskId }
            ids.forEach { id ->
                val t = taskMap[id] ?: return@forEach
                if (t.status != TaskStatus.TRASHED && t.status != TaskStatus.PURGED_HIDDEN) {
                    if (!t.isNote) {
                        if (t.completedAt != null) {
                            taskDao.upsertCompletedTaskRecord(
                                CompletedTaskRecordEntity(
                                    taskId = t.id,
                                    title = t.title,
                                    tagsCsv = t.tagsCsv,
                                    createdAt = t.createdAt,
                                    completedAt = t.completedAt
                                )
                            )
                            doneTasksToSync.add(t.id to t.title)
                        }
                        subtasksByTaskId[id]?.forEach { sub ->
                            if (sub.isDone) {
                                doneTasksToSync.add(MitTargetId.forSubtask(sub.id) to sub.title)
                            }
                        }
                    }
                    taskDao.updateTask(t.copy(status = TaskStatus.TRASHED, isPinned = false, pinnedAt = 0L, updatedAt = now))
                    trashedTaskIds.add(id)
                    subtasksByTaskId[id]?.forEach { subtaskIdsToInvalidate.add(it.id) }
                }
            }
            if (trashedTaskIds.isNotEmpty()) {
                // Soft-trash linked Day View timebox blocks so restoring from Trash restores them too
                calDao.getTimeboxEventsOnce()
                    .filter { !it.isTrashed && TimeboxEventUtil.extractLinkedTaskId(it) in trashedTaskIds }
                    .forEach { ev ->
                        calDao.updateEvent(ev.copy(isTrashed = true, trashedAt = now, updatedAt = now))
                        timeboxIdsToInvalidate.add(ev.id)
                    }
            }
        }
        val todayIso = DateTimeUtil.today().toIsoString()
        if (doneTasksToSync.isNotEmpty()) {
            recordMitCompletionsIfApplicable(doneTasksToSync, todayIso)
        }
        if (trashedTaskIds.isNotEmpty()) {
            recomputeDailyMitClearedState(todayIso)
        }
        ids.forEach { onSourceInvalidated("task", it) }
        subtaskIdsToInvalidate.forEach { onSourceInvalidated("subtask", it) }
        timeboxIdsToInvalidate.forEach { onSourceInvalidated("event", it) }
        onDataMutated()
    }

    suspend fun batchRestoreTasksFromTrash(ids: Set<Long>) {
        if (ids.isEmpty()) return
        val now = System.currentTimeMillis()
        val restoredIds = mutableSetOf<Long>()
        var anyNonNoteRestored = false
        db.withTransaction {
            val taskMap = ids.chunked(500).flatMap { taskDao.getTasksByIds(it) }.associateBy { it.id }
            ids.forEach { id ->
                val t = taskMap[id] ?: return@forEach
                if (t.status == TaskStatus.TRASHED || t.status == TaskStatus.PURGED_HIDDEN) {
                    val targetStatus = if (t.completedAt != null) TaskStatus.DONE else TaskStatus.TODO
                    taskDao.updateTask(t.copy(status = targetStatus, purgedAt = null, updatedAt = now))
                    restoredIds.add(id)
                    if (!t.isNote) anyNonNoteRestored = true
                }
            }
            if (restoredIds.isNotEmpty()) {
                calDao.getAllTimeboxEventsIncludingHiddenOnce()
                    .filter { (it.isTrashed || it.purgedAt != null) && TimeboxEventUtil.extractLinkedTaskId(it) in restoredIds }
                    .forEach { ev ->
                        calDao.updateEvent(
                            ev.copy(
                                isTrashed = false,
                                trashedAt = null,
                                purgedAt = null,
                                updatedAt = now
                            )
                        )
                    }
            }
        }
        if (anyNonNoteRestored) {
            recomputeDailyMitClearedState(DateTimeUtil.today().toIsoString())
        }
        onDataMutated()
    }

    suspend fun batchDeleteTasksPermanently(ids: Set<Long>, forceImmediate: Boolean = false): Int {
        if (ids.isEmpty()) return 0
        val pref = prefs.getSnapshot()
        val delayDays = if (forceImmediate) 0 else pref.trashPurgeDelayDays
        val now = System.currentTimeMillis()
        val todayIso = DateTimeUtil.today().toIsoString()
        val filesToDelete = mutableListOf<String>()
        val nodeIdsToPrune = mutableListOf<Long>()
        val excludedSubNodeIdsToMaterialize = HashSet<Long>()
        val taskIdsProcessed = mutableListOf<Long>()
        val subtaskIdsToInvalidate = mutableListOf<Long>()
        val mitCandidates = mutableListOf<Pair<Long, String>>()
        var anyActiveDeleted = false

        val timeboxIdsToInvalidate = mutableListOf<Long>()

        db.withTransaction {
            val idChunks = ids.chunked(500)
            val taskMap = idChunks.flatMap { taskDao.getTasksByIds(it) }.associateBy { it.id }
            val subtasksByTaskId = idChunks.flatMap { taskDao.getSubtasksByTaskIds(it) }.groupBy { it.taskId }
            val attachmentsByTaskId = if (delayDays <= 0) {
                idChunks.flatMap { taskDao.getAttachmentsByTaskIds(it) }.groupBy { it.taskId }
            } else {
                emptyMap()
            }
            val timeboxesByTaskId = calDao.getAllTimeboxEventsIncludingHiddenOnce()
                .mapNotNull { ev -> TimeboxEventUtil.extractLinkedTaskId(ev)?.let { tid -> tid to ev } }
                .groupBy({ it.first }, { it.second })
            val timeboxIdsToDelete = mutableListOf<Long>()

            ids.forEach { taskId ->
                val task = taskMap[taskId] ?: return@forEach
                if (task.status != TaskStatus.TRASHED && task.status != TaskStatus.PURGED_HIDDEN) {
                    anyActiveDeleted = true
                }
                val taskSubs = subtasksByTaskId[taskId].orEmpty()
                val subIds = taskSubs.map { it.id }
                if (!task.isNote) {
                    if (task.completedAt != null) {
                        taskDao.upsertCompletedTaskRecord(
                            CompletedTaskRecordEntity(
                                taskId = task.id,
                                title = task.title,
                                tagsCsv = task.tagsCsv,
                                createdAt = task.createdAt,
                                completedAt = task.completedAt
                            )
                        )
                        if (pref.dailyMitDateIso == todayIso && task.id in pref.dailyMitTaskIds) {
                            mitCandidates.add(task.id to task.title)
                        }
                    }
                    if (pref.dailyMitDateIso == todayIso) {
                        taskSubs.forEach { sub ->
                            val subMitId = MitTargetId.forSubtask(sub.id)
                            if (sub.isDone && subMitId in pref.dailyMitTaskIds) {
                                mitCandidates.add(subMitId to sub.title)
                            }
                        }
                    }
                }
                if (delayDays > 0) {
                    taskDao.updateTask(
                        task.copy(
                            status = TaskStatus.PURGED_HIDDEN,
                            purgedAt = now,
                            isPinned = false,
                            pinnedAt = 0L,
                            updatedAt = now
                        )
                    )
                    timeboxesByTaskId[taskId]?.forEach { ev ->
                        calDao.updateEvent(
                            ev.copy(
                                isTrashed = true,
                                trashedAt = ev.trashedAt ?: now,
                                purgedAt = now,
                                updatedAt = now
                            )
                        )
                        timeboxIdsToInvalidate.add(ev.id)
                    }
                } else {
                    attachmentsByTaskId[taskId]?.forEach { filesToDelete.add(it.filePath) }
                    taskDao.deleteSubtasksByTaskId(taskId)
                    taskDao.deleteRemindersByTaskId(taskId)
                    taskDao.deleteAttachmentsByTaskId(taskId)
                    taskDao.deleteTaskById(taskId)
                    nodeIdsToPrune.add(taskId)
                    val parentExcluded = taskId in pref.focusGoalExcludedTaskIds
                    taskSubs.forEach { sub ->
                        val encoded = FocusGoalFilter.encodeSubtaskFocusId(sub.id)
                        nodeIdsToPrune.add(encoded)
                        if (sub.excludeFromFocusGoal || parentExcluded || encoded in pref.focusGoalExcludedTaskIds) {
                            excludedSubNodeIdsToMaterialize.add(encoded)
                        }
                    }
                    timeboxesByTaskId[taskId]?.forEach { ev ->
                        timeboxIdsToDelete.add(ev.id)
                        timeboxIdsToInvalidate.add(ev.id)
                    }
                }
                taskIdsProcessed.add(taskId)
                subtaskIdsToInvalidate.addAll(subIds)
            }
            if (timeboxIdsToDelete.isNotEmpty()) {
                timeboxIdsToDelete.chunked(500).forEach { calDao.deleteEventsByIds(it) }
            }
        }
        if (taskIdsProcessed.isEmpty()) return 0
        if (mitCandidates.isNotEmpty()) {
            recordMitCompletionsIfApplicable(mitCandidates, todayIso)
        }
        filesToDelete.forEach { path -> runCatching { File(path).delete() } }
        if (nodeIdsToPrune.isNotEmpty()) {
            val deletedTaskIds = nodeIdsToPrune.filter { it > 0L }
            val deletedSubNodeIds = nodeIdsToPrune.filter { it < 0L }
            pruneDeletedTaskPreferencesPreservingFocusHistory(
                taskIds = deletedTaskIds,
                subtaskNodeIds = deletedSubNodeIds,
                excludedSubtaskNodeIdsBeforeDelete = excludedSubNodeIdsToMaterialize
            )
        }
        recomputeDailyMitClearedState(todayIso)
        taskIdsProcessed.forEach { onSourceInvalidated("task", it) }
        subtaskIdsToInvalidate.forEach { onSourceInvalidated("subtask", it) }
        timeboxIdsToInvalidate.forEach { onSourceInvalidated("event", it) }
        if (anyActiveDeleted) onDataMutated() else onDataMutatedNoAlarms()
        return taskIdsProcessed.size
    }

    suspend fun batchDeleteTasks(ids: Set<Long>) {
        batchDeleteTasksPermanently(ids)
    }

    suspend fun emptyTrash(): Int {
        val trashedIds = taskDao.getTrashedTaskIdsOnce().toSet()
        return batchDeleteTasksPermanently(trashedIds)
    }

    suspend fun clearCompletedTasks(): Int {
        val toTrashIds = taskDao.getClearableCompletedTaskIdsOnce().toSet()
        if (toTrashIds.isNotEmpty()) {
            batchMoveTasksToTrash(toTrashIds)
        }
        return toTrashIds.size
    }

    suspend fun updateTaskQuadrant(taskId: Long, quadrant: Int) {
        val t = taskDao.getTaskById(taskId) ?: return
        taskDao.updateTask(
            t.copy(
                quadrant = quadrant,
                priority = TaskQuadrant.toPriority(quadrant),
                updatedAt = System.currentTimeMillis()
            )
        )
        onDataMutatedNoAlarms()
    }

    suspend fun updateTaskKanbanColumn(taskId: Long, columnId: Long?) {
        val t = taskDao.getTaskById(taskId) ?: return
        taskDao.updateTask(t.copy(kanbanColumnId = columnId, updatedAt = System.currentTimeMillis()))
        onDataMutatedNoAlarms()
    }

    suspend fun reorderTasksManually(orderedIds: List<Long>) {
        if (orderedIds.isEmpty()) return
        db.withTransaction {
            val taskMap = orderedIds.distinct().chunked(500).flatMap { taskDao.getTasksByIds(it) }.associateBy { it.id }
            orderedIds.forEachIndexed { index, id ->
                val t = taskMap[id] ?: return@forEachIndexed
                taskDao.updateTask(t.copy(manualOrder = index.toDouble()))
            }
        }
        onDataMutatedNoAlarms()
    }

    // --- Subtasks ---
    private suspend fun isParentTaskEditableForSubtask(taskId: Long): Boolean {
        val parent = taskDao.getTaskById(taskId) ?: return false
        return !parent.isNote &&
            parent.status != TaskStatus.TRASHED &&
            parent.status != TaskStatus.ARCHIVED &&
            parent.status != TaskStatus.PURGED_HIDDEN
    }

    private suspend fun isParentTaskEditableForAttachment(taskId: Long): Boolean {
        val parent = taskDao.getTaskById(taskId) ?: return false
        return parent.status != TaskStatus.TRASHED &&
            parent.status != TaskStatus.PURGED_HIDDEN
    }

    suspend fun addSubtask(taskId: Long, title: String): Long {
        if (!isParentTaskEditableForSubtask(taskId)) return -1L
        val now = System.currentTimeMillis()
        val existing = taskDao.getSubtasksOnce(taskId)
        val id = db.withTransaction {
            val inserted = taskDao.insertSubtask(
                SubtaskEntity(
                    taskId = taskId,
                    title = title.trim(),
                    sortOrder = existing.size,
                    createdAt = now,
                    updatedAt = now
                )
            )
            taskDao.touchTaskUpdatedAt(taskId, now)
            inserted
        }
        onDataMutatedNoAlarms()
        return id
    }

    suspend fun addSubtasksBatch(taskId: Long, titles: List<String>): List<Long> {
        val cleaned = titles.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return emptyList()
        if (!isParentTaskEditableForSubtask(taskId)) return emptyList()
        val now = System.currentTimeMillis()
        val insertedIds = mutableListOf<Long>()
        db.withTransaction {
            var nextSort = taskDao.getSubtasksOnce(taskId).size
            cleaned.forEach { title ->
                val inserted = taskDao.insertSubtask(
                    SubtaskEntity(
                        taskId = taskId,
                        title = title,
                        sortOrder = nextSort++,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                insertedIds.add(inserted)
            }
            taskDao.touchTaskUpdatedAt(taskId, now)
        }
        onDataMutatedNoAlarms()
        return insertedIds
    }

    suspend fun updateSubtask(subtask: SubtaskEntity): String? =
        updateSubtaskDetailed(subtask).message

    suspend fun updateSubtaskDetailed(
        subtask: SubtaskEntity,
        draftDirectPrerequisites: List<Long>? = null
    ): SubtaskUpdateResult {
        val prev = taskDao.getSubtaskById(subtask.id)
        val parent = taskDao.getTaskById(subtask.taskId)
        if (parent == null || parent.status == TaskStatus.PURGED_HIDDEN) {
            return SubtaskUpdateResult(updated = false, message = "所属父任务不存在或已删除")
        }
        if (parent.isNote) {
            return SubtaskUpdateResult(updated = false, message = "所属父任务已转为笔记，无法编辑子任务")
        }
        if (parent.status == TaskStatus.TRASHED) {
            return SubtaskUpdateResult(updated = false, message = "所属父任务位于回收站中，请先恢复父任务后再操作")
        }
        if (parent.status == TaskStatus.ARCHIVED) {
            return SubtaskUpdateResult(updated = false, message = "所属父任务已归档，请先取消归档后再操作")
        }
        val now = System.currentTimeMillis()
        val today = DateTimeUtil.today()
        val encodedSubId = FocusGoalFilter.encodeSubtaskFocusId(subtask.id)
        val markingDoneNow = prev != null && !prev.isDone && subtask.isDone
        val prereqMap = if (markingDoneNow) {
            val base = TaskDependencyEngine.parsePrerequisites(prefs.getSnapshot().taskPrerequisitesJson)
            if (draftDirectPrerequisites != null) {
                base.toMutableMap().apply {
                    val clean = draftDirectPrerequisites
                        .filter { TaskDependencyEngine.isValidNodeId(it) && it != encodedSubId }
                        .distinct()
                    if (clean.isEmpty()) remove(encodedSubId) else put(encodedSubId, clean)
                }
            } else {
                base
            }
        } else {
            emptyMap()
        }
        var cachedTasksById: Map<Long, TaskEntity>? = null
        var cachedSubtasksById: Map<Long, SubtaskEntity>? = null
        var cachedCompletedIds: Set<Long>? = null
        if (markingDoneNow && prereqMap.isNotEmpty()) {
            val allTasksById = taskDao.getAllTasksOnce().associateBy { it.id }.also { cachedTasksById = it }
            val allSubtasksById = taskDao.getAllSubtasksOnce().associateBy { it.id }.also { cachedSubtasksById = it }
            val completedIds = TaskDependencyEngine.extractCompletedRecordIds(taskDao.getAllCompletedTaskRecordsOnce()).also { cachedCompletedIds = it }
            val blocking = TaskDependencyEngine.blockingPrerequisitesForNode(
                nodeId = encodedSubId,
                tasksById = allTasksById,
                subtasksById = allSubtasksById,
                prerequisitesMap = prereqMap,
                completedRecordIds = completedIds,
                today = today
            )
            if (blocking.isNotEmpty()) {
                val firstTitle = blocking.first().displayTitle
                val suffix = if (blocking.size > 1) " 等 ${blocking.size} 项" else ""
                return SubtaskUpdateResult(updated = false, message = "🔒 需先完成前置任务「$firstTitle」$suffix")
            }
        }
        val prevSubDueDate = prev?.dueAt?.let { DateTimeUtil.fromMillis(it) }
        val nextSubDueDate = subtask.dueAt?.let { DateTimeUtil.fromMillis(it) }
        val subDueDateChanged = prev != null && nextSubDueDate != null && prevSubDueDate != nextSubDueDate
        val resolvedAnchorDate = if (subtask.recurrenceRule.isNullOrBlank()) {
            null
        } else if (prev == null || prev.recurrenceRule != subtask.recurrenceRule || subDueDateChanged) {
            DateTimeUtil.fromMillis(subtask.dueAt ?: now).toIsoString()
        } else {
            subtask.recurrenceAnchorDate
                ?: prev.recurrenceAnchorDate
                ?: DateTimeUtil.fromMillis(subtask.dueAt ?: now).toIsoString()
        }
        val normalizedTags = parseTagNames(subtask.tagsCsv)
        val normalizedTagsCsv = normalizedTags.joinToString(",")
        val normalizedQuadrant = if (subtask.quadrant != TaskQuadrant.UNASSIGNED) {
            subtask.quadrant
        } else {
            TaskQuadrant.fromPriority(subtask.priority)
        }
        val normalizedPriority = TaskQuadrant.toPriority(normalizedQuadrant)
        val stamped = subtask.copy(
            quadrant = normalizedQuadrant,
            priority = normalizedPriority,
            tagsCsv = normalizedTagsCsv,
            recurrenceAnchorDate = resolvedAnchorDate,
            createdAt = if (subtask.createdAt > 0L) subtask.createdAt else now,
            updatedAt = now
        )
        var toastMsg: String? = null
        var recurringAdvanced = false
        var completedSubOccurrenceDate = today
        val finalSubtask = if (
            markingDoneNow &&
            !stamped.recurrenceRule.isNullOrBlank()
        ) {
            val baseDue = stamped.dueAt ?: now
            val curDate = DateTimeUtil.fromMillis(baseDue)
            val anchorDate = stamped.recurrenceAnchorDate?.let { DateYmd.parse(it) } ?: curDate
            val nextDate = RecurrenceEngine.nextOccurrenceAfter(anchorDate, curDate, stamped.recurrenceRule)
            if (nextDate != null) {
                val nextDue = if (stamped.isAllDay) {
                    nextDate.toStartOfDayMillis()
                } else {
                    val hm = DateTimeUtil.timeFromMillis(baseDue)
                    nextDate.toMillisAt(hm.hour, hm.minute)
                }
                recurringAdvanced = true
                completedSubOccurrenceDate = curDate
                toastMsg = "子任务已推进至下一次：${nextDate.toIsoString()}"
                stamped.copy(
                    isDone = false,
                    progress = 0,
                    dueAt = nextDue,
                    recurrenceAnchorDate = anchorDate.toIsoString()
                )
            } else {
                stamped
            }
        } else {
            stamped
        }
        var persistedSubtask = finalSubtask
        db.withTransaction {
            val canonicalTags = canonicalizeAndRegisterTagsInTx(normalizedTags)
            if (canonicalTags != normalizedTags) {
                persistedSubtask = finalSubtask.copy(tagsCsv = canonicalTags.joinToString(","))
            }
            taskDao.updateSubtask(persistedSubtask)
            taskDao.touchTaskUpdatedAt(subtask.taskId, now)
            if (recurringAdvanced) {
                taskDao.upsertCompletedTaskRecord(
                    CompletedTaskRecordEntity(
                        taskId = CompletedTaskLedger.recurringSubtaskOccurrenceRecordId(persistedSubtask.id, completedSubOccurrenceDate),
                        title = persistedSubtask.title,
                        tagsCsv = persistedSubtask.tagsCsv,
                        createdAt = persistedSubtask.createdAt,
                        completedAt = now
                    )
                )
            }
        }
        val todayIso = today.toIsoString()
        val mitId = com.example.core.MitTargetId.forSubtask(finalSubtask.id)
        if (recurringAdvanced) {
            recordMitCompletionIfApplicable(mitId, finalSubtask.title, todayIso)
            onSourceInvalidated("subtask", finalSubtask.id)
        } else if (prev != null && prev.isDone != finalSubtask.isDone) {
            if (finalSubtask.isDone) {
                recordMitCompletionIfApplicable(mitId, finalSubtask.title, todayIso)
                onSourceInvalidated("subtask", finalSubtask.id)
            } else {
                prefs.removeDailyMitDoneSnapshot(todayIso, mitId)
            }
        }
        if ((recurringAdvanced || (markingDoneNow && finalSubtask.isDone)) && prereqMap.isNotEmpty()) {
            val preTasks = cachedTasksById
            val preSubs = cachedSubtasksById
            val preCompleted = cachedCompletedIds
            val allTasksAfter: List<TaskEntity>
            val allSubtasksAfter: List<SubtaskEntity>
            val completedIdsAfter: Set<Long>
            if (!recurringAdvanced && preTasks != null && preSubs != null && preCompleted != null) {
                allTasksAfter = preTasks.values.toList()
                val patchedSubs = HashMap(preSubs)
                patchedSubs[finalSubtask.id] = finalSubtask
                allSubtasksAfter = patchedSubs.values.toList()
                completedIdsAfter = preCompleted
            } else {
                allTasksAfter = taskDao.getAllTasksOnce()
                allSubtasksAfter = taskDao.getAllSubtasksOnce()
                completedIdsAfter = TaskDependencyEngine.extractCompletedRecordIds(taskDao.getAllCompletedTaskRecordsOnce())
            }
            val newlyUnlocked = TaskDependencyEngine.nodesNewlyUnlockedByCompleting(
                completedNodeIds = setOf(encodedSubId),
                tasksAfterCompletion = allTasksAfter,
                subtasksAfterCompletion = allSubtasksAfter,
                prerequisitesMap = prereqMap,
                completedRecordIdsAfter = completedIdsAfter,
                today = today
            )
            if (newlyUnlocked.isNotEmpty()) {
                val unlockMsg = if (newlyUnlocked.size == 1) {
                    "🔓 已解锁「${newlyUnlocked.first().displayTitle}」"
                } else {
                    "🔓 已解锁 ${newlyUnlocked.size} 项后续任务"
                }
                toastMsg = if (toastMsg.isNullOrBlank()) unlockMsg else "$toastMsg · $unlockMsg"
            }
        }
        if (prev != null && !finalSubtask.isDone && (
                prev.dueAt != finalSubtask.dueAt ||
                    prev.isAllDay != finalSubtask.isAllDay ||
                    prev.reminderTimeHm != finalSubtask.reminderTimeHm ||
                    prev.remindersCsv != finalSubtask.remindersCsv
                )
        ) {
            onSourceRescheduled("subtask", finalSubtask.id)
        }
        val alarmRelevantChanged = prev == null ||
            prev.title != finalSubtask.title ||
            prev.dueAt != finalSubtask.dueAt ||
            prev.isAllDay != finalSubtask.isAllDay ||
            prev.isDone != finalSubtask.isDone ||
            prev.recurrenceRule != finalSubtask.recurrenceRule ||
            prev.recurrenceAnchorDate != finalSubtask.recurrenceAnchorDate ||
            prev.reminderTimeHm != finalSubtask.reminderTimeHm ||
            prev.remindersCsv != finalSubtask.remindersCsv
        if (alarmRelevantChanged) onDataMutated() else onDataMutatedNoAlarms()
        return SubtaskUpdateResult(updated = true, message = toastMsg)
    }

    /**
     * Directly synchronizes a subtask's focus-goal exclusion flag regardless of parent task
     * archived/trashed/note state so global exclusion rules never get stuck out of sync.
     */
    suspend fun setSubtaskFocusGoalExcluded(subtaskId: Long, excluded: Boolean): Boolean {
        val current = taskDao.getSubtaskById(subtaskId) ?: return false
        if (current.excludeFromFocusGoal == excluded) return false
        taskDao.updateSubtask(
            current.copy(
                excludeFromFocusGoal = excluded,
                updatedAt = System.currentTimeMillis()
            )
        )
        onDataMutatedNoAlarms()
        return true
    }

    suspend fun duplicateSubtask(subtaskId: Long): Long? {
        val src = taskDao.getSubtaskById(subtaskId) ?: return null
        if (!isParentTaskEditableForSubtask(src.taskId)) return null
        val now = System.currentTimeMillis()
        val existing = taskDao.getSubtasksOnce(src.taskId)
        val srcExcluded = src.excludeFromFocusGoal ||
            FocusGoalFilter.encodeSubtaskFocusId(src.id) in prefs.getSnapshot().focusGoalExcludedTaskIds
        val newId = db.withTransaction {
            val inserted = taskDao.insertSubtask(
                src.copy(
                    id = 0,
                    title = "${src.title}（副本）",
                    isDone = false,
                    progress = 0,
                    excludeFromFocusGoal = srcExcluded,
                    sortOrder = existing.size,
                    createdAt = now,
                    updatedAt = now
                )
            )
            taskDao.touchTaskUpdatedAt(src.taskId, now)
            inserted
        }
        if (srcExcluded) {
            prefs.toggleTaskExcludedFromFocusGoal(FocusGoalFilter.encodeSubtaskFocusId(newId), true)
        }
        val needsAlarms = !src.reminderTimeHm.isNullOrBlank() || src.remindersCsv.isNotBlank()
        if (needsAlarms) onDataMutated() else onDataMutatedNoAlarms()
        return newId
    }

    suspend fun deleteSubtask(id: Long) {
        val sub = taskDao.getSubtaskById(id) ?: return
        val parentTaskId = sub.taskId
        if (!isParentTaskEditableForSubtask(parentTaskId)) return
        val now = System.currentTimeMillis()
        val todayIso = DateTimeUtil.today().toIsoString()
        val encodedSubId = FocusGoalFilter.encodeSubtaskFocusId(id)
        val excludedIds = prefs.getSnapshot().focusGoalExcludedTaskIds
        val wasExcluded = sub.excludeFromFocusGoal || parentTaskId in excludedIds || encodedSubId in excludedIds
        if (sub.isDone) {
            recordMitCompletionsIfApplicable(
                listOf(MitTargetId.forSubtask(id) to sub.title),
                todayIso
            )
        }
        db.withTransaction {
            taskDao.deleteSubtaskById(id)
            taskDao.touchTaskUpdatedAt(parentTaskId, now)
        }
        pruneDeletedTaskPreferencesPreservingFocusHistory(
            taskIds = emptyList(),
            subtaskNodeIds = listOf(encodedSubId),
            excludedSubtaskNodeIdsBeforeDelete = if (wasExcluded) setOf(encodedSubId) else emptySet()
        )
        if (!sub.isDone) {
            prefs.removeTaskFromDailyMitAndDomino(
                dateIso = todayIso,
                taskId = 0L,
                subtaskIds = listOf(id)
            )
        }
        recomputeDailyMitClearedState(todayIso)
        onSourceInvalidated("subtask", id)
        onDataMutated()
    }

    // --- Reminders & Attachments ---
    suspend fun addTaskReminder(taskId: Long, offsetMinutes: Int, absoluteTimeHm: String?): Boolean {
        if (!isParentTaskEditableForSubtask(taskId)) return false
        val existing = taskDao.getRemindersForTaskOnce(taskId)
        val duplicate = existing.any { it.offsetMinutes == offsetMinutes && it.absoluteTimeHm == absoluteTimeHm }
        if (duplicate) return false
        val now = System.currentTimeMillis()
        db.withTransaction {
            taskDao.insertReminder(TaskReminderEntity(taskId = taskId, offsetMinutes = offsetMinutes, absoluteTimeHm = absoluteTimeHm))
            taskDao.touchTaskUpdatedAt(taskId, now)
        }
        onDataMutated()
        return true
    }

    suspend fun removeTaskReminder(reminderId: Long) {
        val parentTaskId = taskDao.getTaskIdForReminder(reminderId) ?: return
        if (!isParentTaskEditableForSubtask(parentTaskId)) return
        val now = System.currentTimeMillis()
        db.withTransaction {
            taskDao.deleteReminderById(reminderId)
            taskDao.touchTaskUpdatedAt(parentTaskId, now)
        }
        onDataMutated()
    }

    suspend fun addAttachment(att: TaskAttachmentEntity): Long {
        if (!isParentTaskEditableForAttachment(att.taskId)) return -1L
        val now = System.currentTimeMillis()
        val id = db.withTransaction {
            val inserted = taskDao.insertAttachment(att)
            taskDao.touchTaskUpdatedAt(att.taskId, now)
            inserted
        }
        onDataMutatedNoAlarms()
        return id
    }

    suspend fun isAttachmentParentEditable(taskId: Long): Boolean = isParentTaskEditableForAttachment(taskId)

    suspend fun updateAttachment(att: TaskAttachmentEntity): Boolean {
        if (!isParentTaskEditableForAttachment(att.taskId)) return false
        val now = System.currentTimeMillis()
        val updated = db.withTransaction {
            val existing = taskDao.getAttachmentById(att.id) ?: return@withTransaction false
            if (existing.taskId != att.taskId) return@withTransaction false
            taskDao.updateAttachment(att)
            taskDao.touchTaskUpdatedAt(att.taskId, now)
            true
        }
        if (updated) {
            onDataMutatedNoAlarms()
        }
        return updated
    }

    suspend fun computeAvailableRewardBeans(
        pref: AppPreferences,
        activeHeldStakeBeans: Int = 0
    ): Int = withContext(Dispatchers.IO) {
        val wallet = com.example.core.MotivationAdvancedEngine.computeRewardWallet(
            tasks = taskDao.getAllTasksOnce(),
            focusSessions = utilDao.getFocusSessionsOnce(),
            habitLogs = habitDao.getAllLogsOnce(),
            reflectionsJson = pref.eveningReflectionsJson,
            redemptionsJson = pref.rewardRedemptionsJson,
            unplannedWinsJson = pref.unplannedWinsJson,
            extraBonusBeans = pref.stakeBonusBeansEarned,
            heldStakeBeans = pref.stakeRecoveryPoolBeans + activeHeldStakeBeans.coerceAtLeast(0),
            habits = habitDao.getAllHabitsOnce(),
            completedRecords = taskDao.getAllCompletedTaskRecordsOnce(),
            notToDoJson = pref.notToDoJson,
            unlockedSealIdsCsv = pref.unlockedSealIdsCsv,
            archivedSpentBeans = pref.rewardArchivedSpentBeans,
            archivedReflectionCount = pref.archivedEveningReflectionCount,
            archivedUnplannedWinsCount = pref.archivedUnplannedWinsCount,
            archivedNotToDoKeptCount = pref.archivedNotToDoKeptCount
        )
        wallet.availablePoints
    }

    suspend fun getAttachmentById(id: Long): TaskAttachmentEntity? = taskDao.getAttachmentById(id)

    suspend fun deleteAttachment(att: TaskAttachmentEntity) {
        if (!isParentTaskEditableForAttachment(att.taskId)) return
        val now = System.currentTimeMillis()
        db.withTransaction {
            taskDao.deleteAttachmentById(att.id)
            taskDao.touchTaskUpdatedAt(att.taskId, now)
        }
        runCatching { File(att.filePath).delete() }
        onDataMutatedNoAlarms()
    }

    // --- Lists, Groups, Sections ---
    suspend fun createList(name: String): Long {
        val existing = orgDao.getListsOnce()
        val id = orgDao.insertList(TaskListEntity(name = name.trim(), sortOrder = existing.size, isDefault = false))
        onDataMutatedNoAlarms()
        return id
    }

    suspend fun renameList(list: TaskListEntity, newName: String) {
        orgDao.updateList(list.copy(name = newName.trim()))
        onDataMutatedNoAlarms()
    }

    suspend fun assignListGroup(list: TaskListEntity, groupId: Long?) {
        orgDao.updateList(list.copy(groupId = groupId))
        onDataMutatedNoAlarms()
    }

    suspend fun swapListOrder(a: TaskListEntity, b: TaskListEntity) {
        db.withTransaction {
            orgDao.updateList(a.copy(sortOrder = b.sortOrder))
            orgDao.updateList(b.copy(sortOrder = a.sortOrder))
        }
        onDataMutatedNoAlarms()
    }

    suspend fun deleteList(list: TaskListEntity): Int {
        if (list.isDefault) return 0
        val now = System.currentTimeMillis()
        val movedCount = taskDao.countTasksInList(list.id)
        db.withTransaction {
            taskDao.moveListTasksToInbox(list.id, now)
            calDao.clearListFromEvents(list.id) // Confirmed rule: keep events, clear list link
            orgDao.clearListFromTemplates(list.id)
            orgDao.deleteSectionsByListId(list.id)
            orgDao.deleteListById(list.id)
        }
        if (prefs.getSnapshot().defaultListId == list.id) {
            prefs.setDefaultListId(-1L)
        }
        onDataMutatedNoAlarms()
        return movedCount
    }

    suspend fun reorderLists(orderedIds: List<Long>) {
        db.withTransaction {
            val all = orgDao.getListsOnce().associateBy { it.id }
            orderedIds.forEachIndexed { idx, id ->
                all[id]?.let { orgDao.updateList(it.copy(sortOrder = idx)) }
            }
        }
        onDataMutatedNoAlarms()
    }

    suspend fun createListGroup(name: String): Long {
        val existing = orgDao.getListGroupsOnce()
        val maxSort = existing.maxOfOrNull { it.sortOrder } ?: -1
        val id = orgDao.insertListGroup(TaskListGroupEntity(name = name.trim(), sortOrder = maxSort + 1))
        onDataMutatedNoAlarms()
        return id
    }

    suspend fun renameListGroup(group: TaskListGroupEntity, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        orgDao.updateListGroup(group.copy(name = clean))
        onDataMutatedNoAlarms()
    }

    suspend fun reorderListGroups(orderedIds: List<Long>) {
        db.withTransaction {
            val all = orgDao.getListGroupsOnce().associateBy { it.id }
            orderedIds.forEachIndexed { idx, id ->
                all[id]?.let { orgDao.updateListGroup(it.copy(sortOrder = idx)) }
            }
        }
        onDataMutatedNoAlarms()
    }

    suspend fun deleteListGroup(groupId: Long) {
        db.withTransaction {
            orgDao.clearGroupFromLists(groupId)
            orgDao.deleteListGroupById(groupId)
        }
        onDataMutatedNoAlarms()
    }

    suspend fun createSection(listId: Long, name: String): Long {
        val existing = orgDao.getSectionsForListOnce(listId)
        val id = orgDao.insertSection(TaskSectionEntity(listId = listId, name = name.trim(), sortOrder = existing.size))
        onDataMutatedNoAlarms()
        return id
    }

    suspend fun renameSection(section: TaskSectionEntity, newName: String) {
        orgDao.updateSection(section.copy(name = newName.trim()))
        onDataMutatedNoAlarms()
    }

    suspend fun deleteSection(sectionId: Long) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            taskDao.clearSectionFromTasks(sectionId, now)
            orgDao.deleteSectionById(sectionId)
        }
        onDataMutatedNoAlarms()
    }

    private suspend fun canonicalizeAndRegisterTagsInTx(rawTags: List<String>): List<String> {
        if (rawTags.isEmpty()) return emptyList()
        val existingTags = orgDao.getTagsOnce()
        var nextColorIdx = existingTags.size
        val canonicalByLower = HashMap<String, String>(existingTags.size * 2)
        existingTags.forEach { existing ->
            canonicalByLower.putIfAbsent(existing.name.lowercase(Locale.ROOT), existing.name)
        }
        return rawTags.map { tagName ->
            val key = tagName.lowercase(Locale.ROOT)
            val existingName = canonicalByLower[key]
            if (existingName != null) {
                existingName
            } else {
                val color = PresetSixColors[nextColorIdx % PresetSixColors.size]
                orgDao.insertTagIgnore(TagEntity(name = tagName, colorArgb = color))
                canonicalByLower[key] = tagName
                nextColorIdx++
                tagName
            }
        }.distinct()
    }

    // --- Tags (strictly unique by case-insensitive trimmed/normalized name without leading '#') ---
    suspend fun createTag(name: String): Result<Long> {
        val clean = normalizeSmartListTag(name)
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("标签名不能为空"))
        val existingTags = orgDao.getTagsOnce()
        if (existingTags.any { it.name.equals(clean, ignoreCase = true) }) {
            return Result.failure(IllegalArgumentException("已存在同名标签"))
        }
        val count = existingTags.size
        val id = orgDao.insertTagReplace(TagEntity(name = clean, colorArgb = PresetSixColors[count % PresetSixColors.size]))
        onDataMutatedNoAlarms()
        return Result.success(id)
    }

    suspend fun updateTagColor(tag: TagEntity, colorArgb: Long) {
        orgDao.updateTag(tag.copy(colorArgb = colorArgb))
        onDataMutatedNoAlarms()
    }

    suspend fun renameTag(tag: TagEntity, newName: String): Result<Unit> {
        val clean = normalizeSmartListTag(newName)
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("重命名失败：新名为空或已存在同名标签"))
        val existingTags = orgDao.getTagsOnce()
        val conflict = existingTags.firstOrNull { it.id != tag.id && it.name.equals(clean, ignoreCase = true) }
        if (conflict != null) {
            return Result.failure(IllegalArgumentException("重命名失败：新名为空或已存在同名标签"))
        }
        val hasCaseSibling = existingTags.any { it.id != tag.id && it.name.equals(tag.name, ignoreCase = true) }
        val matchIgnoreCase = !hasCaseSibling
        val now = System.currentTimeMillis()
        db.withTransaction {
            orgDao.updateTag(tag.copy(name = clean))
            val allTasks = taskDao.getAllTasksOnce() + taskDao.getHiddenPurgedTasksOnce()
            allTasks.forEach { task ->
                if (!task.tagsCsv.contains(tag.name, ignoreCase = matchIgnoreCase)) return@forEach
                val tags = parseTagNames(task.tagsCsv)
                if (tags.any { it.equals(tag.name, ignoreCase = matchIgnoreCase) }) {
                    val replaced = tags.map {
                        if (it.equals(tag.name, ignoreCase = matchIgnoreCase) || (matchIgnoreCase && it.equals(clean, ignoreCase = true))) clean else it
                    }.distinct()
                    taskDao.updateTask(task.copy(tagsCsv = replaced.joinToString(","), updatedAt = now))
                }
            }
            val allCompletedRecords = taskDao.getAllCompletedTaskRecordsOnce()
            allCompletedRecords.forEach { rec ->
                if (!rec.tagsCsv.contains(tag.name, ignoreCase = matchIgnoreCase)) return@forEach
                val tags = parseTagNames(rec.tagsCsv)
                if (tags.any { it.equals(tag.name, ignoreCase = matchIgnoreCase) }) {
                    val replaced = tags.map {
                        if (it.equals(tag.name, ignoreCase = matchIgnoreCase) || (matchIgnoreCase && it.equals(clean, ignoreCase = true))) clean else it
                    }.distinct()
                    taskDao.upsertCompletedTaskRecord(rec.copy(tagsCsv = replaced.joinToString(",")))
                }
            }
            val allSubtasks = taskDao.getAllSubtasksOnce()
            allSubtasks.forEach { sub ->
                if (!sub.tagsCsv.contains(tag.name, ignoreCase = matchIgnoreCase)) return@forEach
                val tags = parseTagNames(sub.tagsCsv)
                if (tags.any { it.equals(tag.name, ignoreCase = matchIgnoreCase) }) {
                    val replaced = tags.map {
                        if (it.equals(tag.name, ignoreCase = matchIgnoreCase) || (matchIgnoreCase && it.equals(clean, ignoreCase = true))) clean else it
                    }.distinct()
                    taskDao.updateSubtask(sub.copy(tagsCsv = replaced.joinToString(","), updatedAt = now))
                }
            }
            val allTemplates = orgDao.getTemplatesOnce()
            allTemplates.forEach { tpl ->
                if (!tpl.tagsCsv.contains(tag.name, ignoreCase = matchIgnoreCase)) return@forEach
                val tags = parseTagNames(tpl.tagsCsv)
                if (tags.any { it.equals(tag.name, ignoreCase = matchIgnoreCase) }) {
                    val replaced = tags.map {
                        if (it.equals(tag.name, ignoreCase = matchIgnoreCase) || (matchIgnoreCase && it.equals(clean, ignoreCase = true))) clean else it
                    }.distinct()
                    orgDao.updateTemplate(tpl.copy(tagsCsv = replaced.joinToString(",")))
                }
            }
            orgDao.getSmartListsOnce().forEach { sl ->
                if (normalizeSmartListTag(sl.tagContains).equals(tag.name, ignoreCase = matchIgnoreCase)) {
                    orgDao.insertSmartList(sl.copy(tagContains = clean))
                }
            }
        }
        val pref = prefs.getSnapshot()
        if (normalizeSmartListTag(pref.pinnedGoalLinkTag).equals(tag.name, ignoreCase = matchIgnoreCase)) {
            prefs.setPinnedGoalCountdown(pref.pinnedGoalCountdownId, clean)
        }
        onDataMutatedNoAlarms()
        return Result.success(Unit)
    }

    suspend fun deleteTag(tag: TagEntity) {
        val now = System.currentTimeMillis()
        val hasCaseSibling = orgDao.getTagsOnce().any { it.id != tag.id && it.name.equals(tag.name, ignoreCase = true) }
        val matchIgnoreCase = !hasCaseSibling
        db.withTransaction {
            orgDao.deleteTagById(tag.id)
            val allTasks = taskDao.getAllTasksOnce() + taskDao.getHiddenPurgedTasksOnce()
            allTasks.forEach { task ->
                if (!task.tagsCsv.contains(tag.name, ignoreCase = matchIgnoreCase)) return@forEach
                val tags = parseTagNames(task.tagsCsv)
                if (tags.any { it.equals(tag.name, ignoreCase = matchIgnoreCase) }) {
                    val remaining = tags.filterNot { it.equals(tag.name, ignoreCase = matchIgnoreCase) }
                    taskDao.updateTask(task.copy(tagsCsv = remaining.joinToString(","), updatedAt = now))
                }
            }
            val allCompletedRecords = taskDao.getAllCompletedTaskRecordsOnce()
            allCompletedRecords.forEach { rec ->
                if (!rec.tagsCsv.contains(tag.name, ignoreCase = matchIgnoreCase)) return@forEach
                val tags = parseTagNames(rec.tagsCsv)
                if (tags.any { it.equals(tag.name, ignoreCase = matchIgnoreCase) }) {
                    val remaining = tags.filterNot { it.equals(tag.name, ignoreCase = matchIgnoreCase) }
                    taskDao.upsertCompletedTaskRecord(rec.copy(tagsCsv = remaining.joinToString(",")))
                }
            }
            val allSubtasks = taskDao.getAllSubtasksOnce()
            allSubtasks.forEach { sub ->
                if (!sub.tagsCsv.contains(tag.name, ignoreCase = matchIgnoreCase)) return@forEach
                val tags = parseTagNames(sub.tagsCsv)
                if (tags.any { it.equals(tag.name, ignoreCase = matchIgnoreCase) }) {
                    val remaining = tags.filterNot { it.equals(tag.name, ignoreCase = matchIgnoreCase) }
                    taskDao.updateSubtask(sub.copy(tagsCsv = remaining.joinToString(","), updatedAt = now))
                }
            }
            val allTemplates = orgDao.getTemplatesOnce()
            allTemplates.forEach { tpl ->
                if (!tpl.tagsCsv.contains(tag.name, ignoreCase = matchIgnoreCase)) return@forEach
                val tags = parseTagNames(tpl.tagsCsv)
                if (tags.any { it.equals(tag.name, ignoreCase = matchIgnoreCase) }) {
                    val remaining = tags.filterNot { it.equals(tag.name, ignoreCase = matchIgnoreCase) }
                    orgDao.updateTemplate(tpl.copy(tagsCsv = remaining.joinToString(",")))
                }
            }
            orgDao.getSmartListsOnce().forEach { sl ->
                if (normalizeSmartListTag(sl.tagContains).equals(tag.name, ignoreCase = matchIgnoreCase)) {
                    orgDao.insertSmartList(sl.copy(tagContains = ""))
                }
            }
        }
        val pref = prefs.getSnapshot()
        if (normalizeSmartListTag(pref.pinnedGoalLinkTag).equals(tag.name, ignoreCase = matchIgnoreCase)) {
            prefs.setPinnedGoalCountdown(pref.pinnedGoalCountdownId, "")
        }
        onDataMutatedNoAlarms()
    }

    // --- Smart Lists ---
    suspend fun createSmartList(smartList: SmartListEntity): Long {
        val normalized = smartList.copy(
            name = smartList.name.trim(),
            tagContains = normalizeSmartListTag(smartList.tagContains)
        )
        val id = orgDao.insertSmartList(normalized)
        onDataMutatedNoAlarms()
        return id
    }

    suspend fun deleteSmartList(id: Long) {
        orgDao.deleteSmartListById(id)
        onDataMutatedNoAlarms()
    }

    // --- Kanban ---
    suspend fun createKanbanColumn(name: String): Long {
        val existing = orgDao.getKanbanColumnsOnce()
        val id = orgDao.insertKanbanColumn(KanbanColumnEntity(name = name.trim(), sortOrder = existing.size))
        onDataMutatedNoAlarms()
        return id
    }

    suspend fun renameKanbanColumn(col: KanbanColumnEntity, newName: String) {
        orgDao.updateKanbanColumn(col.copy(name = newName.trim()))
        onDataMutatedNoAlarms()
    }

    suspend fun deleteKanbanColumn(columnId: Long) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            // Confirmed rule: cards return to "未分列"
            taskDao.clearKanbanColumnFromTasks(columnId, now)
            orgDao.deleteKanbanColumnById(columnId)
        }
        onDataMutatedNoAlarms()
    }

    suspend fun reorderKanbanColumns(orderedIds: List<Long>) {
        if (orderedIds.isEmpty()) return
        val existingById = orgDao.getKanbanColumnsOnce().associateBy { it.id }
        db.withTransaction {
            orderedIds.forEachIndexed { idx, colId ->
                val col = existingById[colId] ?: return@forEachIndexed
                if (col.sortOrder != idx) {
                    orgDao.updateKanbanColumn(col.copy(sortOrder = idx))
                }
            }
        }
        onDataMutatedNoAlarms()
    }

    // --- Templates ---
    suspend fun saveTaskAsTemplate(taskId: Long, templateName: String): Result<Long> {
        val task = taskDao.getTaskById(taskId) ?: return Result.failure(IllegalStateException("存模板失败：任务不存在或已被删除"))
        val subs = taskDao.getSubtasksOnce(taskId)
        val rems = taskDao.getRemindersForTaskOnce(taskId)
        val subsJson = JSONArray().apply { subs.forEach { put(it.title) } }.toString()
        val remsJson = JSONArray().apply {
            rems.forEach { r ->
                put(JSONObject().apply {
                    put("offset", r.offsetMinutes)
                    r.absoluteTimeHm?.let { put("abs", it) }
                })
            }
        }.toString()
        val defaultHm = if (task.dueAt != null && !task.isAllDay) DateTimeUtil.timeFromMillis(task.dueAt).toHmString() else null
        val normalizedQuadrant = task.effectiveQuadrant()
        val normalizedPriority = TaskQuadrant.toPriority(normalizedQuadrant)
        val normalizedTagsCsv = parseTagNames(task.tagsCsv).joinToString(",")
        val normalizedListId = task.listId?.let { targetId ->
            val targetList = orgDao.getListById(targetId)
            if (targetList == null || targetList.isDefault) null else targetId
        }
        val id = orgDao.insertTemplate(
            TaskTemplateEntity(
                name = templateName.trim(),
                title = task.title,
                content = task.content,
                listId = normalizedListId,
                priority = normalizedPriority,
                tagsCsv = normalizedTagsCsv,
                quadrant = normalizedQuadrant,
                isAllDay = task.isAllDay,
                hasDueTime = task.dueAt != null,
                defaultTimeHm = defaultHm,
                recurrenceRule = if (task.dueAt != null) task.recurrenceRule else null,
                subtasksJson = subsJson,
                remindersJson = remsJson
            )
        )
        onDataMutatedNoAlarms()
        return Result.success(id)
    }

    suspend fun createTaskFromTemplate(templateId: Long): Result<Long> {
        val tpl = orgDao.getTemplateById(templateId) ?: return Result.failure(IllegalStateException("模板不存在或已被删除"))
        val today = DateTimeUtil.today()
        val dueAt = if (!tpl.hasDueTime) {
            null
        } else if (tpl.isAllDay) {
            today.toStartOfDayMillis()
        } else {
            val hm = tpl.defaultTimeHm?.let { TimeHm.parse(it) } ?: TimeHm(9, 0)
            today.toMillisAt(hm.hour, hm.minute)
        }
        val validListId = tpl.listId?.let { targetId ->
            val targetList = orgDao.getListById(targetId)
            if (targetList == null || targetList.isDefault) null else targetId
        }
        val now = System.currentTimeMillis()
        val effectiveRecurrenceRule = if (dueAt != null) tpl.recurrenceRule else null
        val normalizedQuadrant = if (tpl.quadrant != TaskQuadrant.UNASSIGNED) {
            tpl.quadrant
        } else {
            TaskQuadrant.fromPriority(tpl.priority)
        }
        val normalizedPriority = TaskQuadrant.toPriority(normalizedQuadrant)
        val normalizedTags = parseTagNames(tpl.tagsCsv)
        val taskId = db.withTransaction {
            val canonicalTagsCsv = canonicalizeAndRegisterTagsInTx(normalizedTags).joinToString(",")
            val newId = taskDao.insertTask(
                TaskEntity(
                    title = tpl.title,
                    content = tpl.content,
                    listId = validListId,
                    dueAt = dueAt,
                    isAllDay = if (dueAt != null) tpl.isAllDay else false,
                    priority = normalizedPriority,
                    tagsCsv = canonicalTagsCsv,
                    quadrant = normalizedQuadrant,
                    recurrenceRule = effectiveRecurrenceRule,
                    recurrenceAnchorDate = if (!effectiveRecurrenceRule.isNullOrBlank()) today.toIsoString() else null,
                    createdAt = now,
                    updatedAt = now
                )
            )
            runCatching {
                val arr = JSONArray(tpl.subtasksJson)
                for (i in 0 until arr.length()) {
                    val sTitle = arr.optString(i)
                    if (sTitle.isNotBlank()) {
                        taskDao.insertSubtask(SubtaskEntity(taskId = newId, title = sTitle, sortOrder = i))
                    }
                }
            }
            runCatching {
                val arr = JSONArray(tpl.remindersJson)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val offset = obj.optInt("offset", 0)
                    val rawAbs = obj.optString("abs").takeIf { it.isNotBlank() }
                    if (dueAt == null && offset != TaskReminderEngine.OFFSET_CUSTOM_DATETIME) continue
                    val resolvedAbs = if (offset == TaskReminderEngine.OFFSET_CUSTOM_DATETIME && rawAbs != null) {
                        val parsedMs = TaskReminderEngine.parseDateTimeMillis(rawAbs)
                        if (parsedMs != null) {
                            val hm = DateTimeUtil.timeFromMillis(parsedMs)
                            TaskReminderEngine.encodeDateTime(today.toMillisAt(hm.hour, hm.minute))
                        } else {
                            rawAbs
                        }
                    } else {
                        rawAbs
                    }
                    if (dueAt == null && TaskReminderEngine.parseDateTimeMillis(resolvedAbs) == null) continue
                    taskDao.insertReminder(TaskReminderEntity(taskId = newId, offsetMinutes = offset, absoluteTimeHm = resolvedAbs))
                }
            }
            newId
        }
        onDataMutated()
        return Result.success(taskId)
    }

    suspend fun saveTemplate(template: TaskTemplateEntity): Result<Long> {
        val cleanName = template.name.trim()
        val cleanTitle = template.title.trim()
        if (cleanName.isEmpty()) return Result.failure(IllegalArgumentException("模板名称不能为空"))
        if (cleanTitle.isEmpty()) return Result.failure(IllegalArgumentException("默认任务标题不能为空"))
        val normalizedQuadrant = if (template.quadrant != TaskQuadrant.UNASSIGNED) {
            template.quadrant
        } else {
            TaskQuadrant.fromPriority(template.priority)
        }
        val normalizedPriority = TaskQuadrant.toPriority(normalizedQuadrant)
        val sanitizedRemindersJson = if (template.hasDueTime) {
            template.remindersJson
        } else {
            val kept = JSONArray()
            runCatching {
                val arr = JSONArray(template.remindersJson)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val offset = obj.optInt("offset", 0)
                    val rawAbs = obj.optString("abs").takeIf { it.isNotBlank() }
                    if (offset == TaskReminderEngine.OFFSET_CUSTOM_DATETIME &&
                        TaskReminderEngine.parseDateTimeMillis(rawAbs) != null
                    ) {
                        kept.put(obj)
                    }
                }
            }
            kept.toString()
        }
        val normalizedListId = template.listId?.let { targetId ->
            val targetList = orgDao.getListById(targetId)
            if (targetList == null || targetList.isDefault) null else targetId
        }
        val normalized = template.copy(
            name = cleanName,
            title = cleanTitle,
            content = template.content.trim(),
            listId = normalizedListId,
            priority = normalizedPriority,
            quadrant = normalizedQuadrant,
            tagsCsv = parseTagNames(template.tagsCsv).joinToString(","),
            recurrenceRule = if (template.hasDueTime) template.recurrenceRule else null,
            remindersJson = sanitizedRemindersJson
        )
        val id = if (normalized.id > 0L) {
            orgDao.updateTemplate(normalized)
            normalized.id
        } else {
            orgDao.insertTemplate(normalized.copy(createdAt = System.currentTimeMillis()))
        }
        onDataMutatedNoAlarms()
        return Result.success(id)
    }

    suspend fun renameTemplate(tpl: TaskTemplateEntity, newName: String) {
        orgDao.updateTemplate(tpl.copy(name = newName.trim()))
        onDataMutatedNoAlarms()
    }

    suspend fun deleteTemplate(id: Long) {
        orgDao.deleteTemplateById(id)
        onDataMutatedNoAlarms()
    }

    // --- Calendar Events & Busy Blocks ---
    suspend fun getEventById(id: Long): CalendarEventEntity? = calDao.getEventById(id)

    suspend fun saveEvent(event: CalendarEventEntity): Long {
        val prev = if (event.id > 0L) calDao.getEventById(event.id) else null
        val correctedEnd = if (event.endTime < event.startTime) event.startTime else event.endTime
        val normalized = event.copy(endTime = correctedEnd, updatedAt = System.currentTimeMillis())
        val id = calDao.insertEvent(normalized)
        if (normalized.isTrashed || normalized.purgedAt != null) {
            onSourceInvalidated("event", id)
        } else if (prev != null && (
                prev.startTime != normalized.startTime ||
                    prev.isAllDay != normalized.isAllDay ||
                    prev.reminderOffsetsCsv != normalized.reminderOffsetsCsv ||
                    prev.customRemindersCsv != normalized.customRemindersCsv
                )
        ) {
            onSourceRescheduled("event", id)
        }
        val hasReminders = normalized.reminderOffsetsCsv.isNotBlank() || normalized.customRemindersCsv.isNotBlank()
        val alarmRelevantChanged = if (prev == null) {
            !normalized.isTrashed && normalized.purgedAt == null && hasReminders
        } else {
            prev.title != normalized.title ||
                prev.startTime != normalized.startTime ||
                prev.isAllDay != normalized.isAllDay ||
                prev.recurrenceRule != normalized.recurrenceRule ||
                prev.exceptionDatesCsv != normalized.exceptionDatesCsv ||
                prev.reminderOffsetsCsv != normalized.reminderOffsetsCsv ||
                prev.customRemindersCsv != normalized.customRemindersCsv ||
                prev.isTrashed != normalized.isTrashed ||
                prev.purgedAt != normalized.purgedAt
        }
        if (alarmRelevantChanged) onDataMutated() else onDataMutatedNoAlarms()
        return id
    }

    suspend fun moveEventToTrash(eventId: Long): UndoSnapshot? {
        val ev = calDao.getEventById(eventId) ?: return null
        if (ev.isTrashed) return null
        if (TimeboxEventUtil.isTaskTimeboxEvent(ev)) {
            // Task timebox blocks are excluded from the Event Recycle Bin; delete directly (with Undo restore)
            // so removing a block never leaves an invisible zombie or resurrects on future parent-task restore.
            calDao.deleteEventById(eventId)
            onSourceInvalidated("event", eventId)
            onDataMutated()
            return UndoSnapshot.DeletedEvent(ev, customLabel = "已从时间轴移除（保留原任务）")
        }
        calDao.updateEvent(ev.copy(isTrashed = true, trashedAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis()))
        onSourceInvalidated("event", eventId)
        onDataMutated()
        return UndoSnapshot.TrashedEvent(ev)
    }

    suspend fun restoreEventFromTrash(eventId: Long): Boolean {
        val ev = calDao.getEventById(eventId) ?: return false
        calDao.updateEvent(ev.copy(isTrashed = false, trashedAt = null, purgedAt = null, updatedAt = System.currentTimeMillis()))
        onDataMutated()
        return true
    }

    suspend fun deleteEventPermanently(eventId: Long, forceImmediate: Boolean = false) {
        val ev = calDao.getEventById(eventId) ?: return
        val wasActive = !ev.isTrashed && ev.purgedAt == null
        val isTimebox = TimeboxEventUtil.isTaskTimeboxEvent(ev)
        val delayDays = if (forceImmediate || isTimebox) 0 else prefs.getSnapshot().trashPurgeDelayDays
        val now = System.currentTimeMillis()
        val sysId = if (!isTimebox) ev.systemEventId else null
        val deletedRemoteIds = if (sysId != null) onSystemCalendarEventsPurged(listOf(sysId)) else emptySet()
        if (delayDays > 0) {
            val unlinkRemote = sysId != null && sysId in deletedRemoteIds
            calDao.updateEvent(
                ev.copy(
                    isTrashed = true,
                    trashedAt = ev.trashedAt ?: now,
                    purgedAt = now,
                    systemEventId = if (unlinkRemote) null else ev.systemEventId,
                    systemCalendarId = if (unlinkRemote) null else ev.systemCalendarId,
                    updatedAt = now
                )
            )
        } else {
            calDao.deleteEventById(eventId)
        }
        onSourceInvalidated("event", eventId)
        if (wasActive) onDataMutated() else onDataMutatedNoAlarms()
    }

    suspend fun emptyEventTrash(): Int {
        val allTrashed = calDao.getTrashedEventsOnce()
        val trashed = allTrashed.filterNot { TimeboxEventUtil.isTaskTimeboxEvent(it) }
        val legacyZombieTimeboxes = allTrashed.filter { ev ->
            if (!TimeboxEventUtil.isTaskTimeboxEvent(ev)) return@filter false
            val linkedId = TimeboxEventUtil.extractLinkedTaskId(ev) ?: return@filter true
            val parent = taskDao.getTaskById(linkedId)
            parent == null || (parent.status != TaskStatus.TRASHED && parent.status != TaskStatus.PURGED_HIDDEN)
        }
        if (trashed.isEmpty() && legacyZombieTimeboxes.isEmpty()) return 0
        val delayDays = prefs.getSnapshot().trashPurgeDelayDays
        val now = System.currentTimeMillis()
        val remoteSysIds = trashed.mapNotNull { it.systemEventId }
        val deletedRemoteIds = if (remoteSysIds.isNotEmpty()) onSystemCalendarEventsPurged(remoteSysIds) else emptySet()
        db.withTransaction {
            if (legacyZombieTimeboxes.isNotEmpty()) {
                legacyZombieTimeboxes.map { it.id }.chunked(500).forEach { calDao.deleteEventsByIds(it) }
            }
            if (trashed.isNotEmpty()) {
                if (delayDays > 0) {
                    trashed.forEach { ev ->
                        val unlinkRemote = ev.systemEventId != null && ev.systemEventId in deletedRemoteIds
                        calDao.updateEvent(
                            ev.copy(
                                isTrashed = true,
                                trashedAt = ev.trashedAt ?: now,
                                purgedAt = now,
                                systemEventId = if (unlinkRemote) null else ev.systemEventId,
                                systemCalendarId = if (unlinkRemote) null else ev.systemCalendarId,
                                updatedAt = now
                            )
                        )
                    }
                } else {
                    trashed.map { it.id }.chunked(500).forEach { calDao.deleteEventsByIds(it) }
                }
            }
        }
        trashed.forEach { onSourceInvalidated("event", it.id) }
        legacyZombieTimeboxes.forEach { onSourceInvalidated("event", it.id) }
        onDataMutatedNoAlarms()
        return trashed.size
    }

    suspend fun deleteEventForUndo(eventId: Long): UndoSnapshot.DeletedEvent? {
        val ev = calDao.getEventById(eventId) ?: return null
        calDao.deleteEventById(eventId)
        onSourceInvalidated("event", eventId)
        onDataMutated()
        return UndoSnapshot.DeletedEvent(ev)
    }

    suspend fun deleteRecurringEventScope(eventId: Long, instanceDate: DateYmd, scope: Int): RecurringEventDeleteResult {
        val ev = calDao.getEventById(eventId) ?: return RecurringEventDeleteResult(ok = false, message = "日程不存在")
        val rule = ev.recurrenceRule
        if (rule.isNullOrBlank() || scope == 2) {
            val snap = if (TimeboxEventUtil.isTaskTimeboxEvent(ev)) {
                calDao.deleteEventById(eventId)
                null
            } else {
                val now = System.currentTimeMillis()
                calDao.updateEvent(ev.copy(isTrashed = true, trashedAt = now, updatedAt = now))
                UndoSnapshot.TrashedEvent(ev)
            }
            onSourceInvalidated("event", eventId)
            onDataMutated()
            return RecurringEventDeleteResult(ok = true, message = null, trashedSnapshot = snap)
        }
        val anchor = DateTimeUtil.fromMillis(ev.startTime)
        if (scope == 0) {
            val exceptions = RecurrenceEngine.parseExceptions(ev.exceptionDatesCsv).toMutableSet()
            if (exceptions.size >= RecurrenceEngine.EXCEPTION_MAX_LIMIT && instanceDate !in exceptions) {
                return RecurringEventDeleteResult(
                    ok = false,
                    message = "该重复日程的例外已达上限（200 条），请改用「此实例及以后」或「整个序列」删除"
                )
            }
            exceptions.add(instanceDate)
            calDao.updateEvent(ev.copy(exceptionDatesCsv = RecurrenceEngine.serializeExceptions(exceptions), updatedAt = System.currentTimeMillis()))
            onSourceInvalidated("event", eventId)
            onDataMutated()
            val warn = if (exceptions.size >= RecurrenceEngine.EXCEPTION_WARN_THRESHOLD) {
                "该重复日程的例外已接近上限（${exceptions.size}/200 条）"
            } else null
            return RecurringEventDeleteResult(ok = true, message = warn)
        } else {
            val cutBefore = instanceDate.plusDays(-1)
            val truncated = RecurrenceEngine.truncateUntil(rule, instanceDate)
            val exceptions = RecurrenceEngine.parseExceptions(ev.exceptionDatesCsv).toSet()
            val hasRemainingBefore = cutBefore >= anchor && RecurrenceEngine.expand(
                anchorDate = anchor,
                rawRule = truncated,
                exceptionDates = exceptions,
                windowStart = anchor,
                windowEnd = cutBefore,
                maxResults = 1
            ).isNotEmpty()
            val snap = if (!hasRemainingBefore) {
                if (TimeboxEventUtil.isTaskTimeboxEvent(ev)) {
                    calDao.deleteEventById(eventId)
                    null
                } else {
                    val now = System.currentTimeMillis()
                    calDao.updateEvent(ev.copy(isTrashed = true, trashedAt = now, updatedAt = now))
                    UndoSnapshot.TrashedEvent(ev)
                }
            } else {
                calDao.updateEvent(ev.copy(recurrenceRule = truncated, updatedAt = System.currentTimeMillis()))
                null
            }
            onSourceInvalidated("event", eventId)
            onDataMutated()
            return RecurringEventDeleteResult(ok = true, message = null, trashedSnapshot = snap)
        }
    }

    /**
     * Split a single recurring event instance into a standalone event (F-13.5).
     */
    suspend fun splitRecurringEventInstance(eventId: Long, instanceDate: DateYmd): Long? {
        val ev = calDao.getEventById(eventId) ?: return null
        val duration = (ev.endTime - ev.startTime).coerceAtLeast(0L)
        val origStartDate = DateTimeUtil.fromMillis(ev.startTime)
        val origEndDate = DateTimeUtil.fromMillis(ev.endTime).let { if (it < origStartDate) origStartDate else it }
        val allDaySpanDays = DateTimeUtil.daysBetween(origStartDate, origEndDate).coerceAtLeast(0)
        val startHm = DateTimeUtil.timeFromMillis(ev.startTime)
        val newStart = if (ev.isAllDay) instanceDate.toStartOfDayMillis()
        else instanceDate.toMillisAt(startHm.hour, startHm.minute)
        val newEnd = if (ev.isAllDay) instanceDate.plusDays(allDaySpanDays).toEndOfDayMillis() else newStart + duration
        val exceptions = RecurrenceEngine.parseExceptions(ev.exceptionDatesCsv).toMutableSet()
        if (instanceDate !in exceptions && exceptions.size >= RecurrenceEngine.EXCEPTION_MAX_LIMIT) return null
        exceptions.add(instanceDate)
        val now = System.currentTimeMillis()
        val standaloneId = db.withTransaction {
            calDao.updateEvent(ev.copy(exceptionDatesCsv = RecurrenceEngine.serializeExceptions(exceptions), updatedAt = now))
            calDao.insertEvent(
                ev.copy(
                    id = 0,
                    startTime = newStart,
                    endTime = newEnd,
                    recurrenceRule = null,
                    exceptionDatesCsv = "",
                    customRemindersCsv = "",
                    systemEventId = null,
                    systemCalendarId = null,
                    lastSyncedAt = 0L,
                    icsUid = null,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
        onSourceInvalidated("event", eventId)
        onDataMutated()
        return standaloneId
    }

    /**
     * Atomically split a single recurring event instance and persist the user's edited fields
     * only when the user actually saves in EventEditorScreen (so backing out leaves parent untouched).
     */
    suspend fun saveSplitRecurringEventInstance(
        parentEventId: Long,
        instanceDate: DateYmd,
        editedEvent: CalendarEventEntity
    ): Long? {
        val parent = calDao.getEventById(parentEventId) ?: return null
        val exceptions = RecurrenceEngine.parseExceptions(parent.exceptionDatesCsv).toMutableSet()
        if (instanceDate !in exceptions && exceptions.size >= RecurrenceEngine.EXCEPTION_MAX_LIMIT) {
            return null
        }
        exceptions.add(instanceDate)
        val now = System.currentTimeMillis()
        val standaloneId = db.withTransaction {
            calDao.updateEvent(
                parent.copy(
                    exceptionDatesCsv = RecurrenceEngine.serializeExceptions(exceptions),
                    updatedAt = now
                )
            )
            calDao.insertEvent(
                editedEvent.copy(
                    id = 0,
                    endTime = maxOf(editedEvent.endTime, editedEvent.startTime),
                    recurrenceRule = null,
                    exceptionDatesCsv = "",
                    systemEventId = null,
                    systemCalendarId = null,
                    lastSyncedAt = 0L,
                    icsUid = null,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
        onSourceInvalidated("event", parentEventId)
        onDataMutated()
        return standaloneId
    }

    suspend fun addBusyBlock(block: BusyBlockEntity): Long {
        val id = calDao.insertBusyBlock(block)
        onDataMutatedNoAlarms()
        return id
    }

    suspend fun deleteBusyBlock(id: Long) {
        calDao.deleteBusyBlockById(id)
        onDataMutatedNoAlarms()
    }

    // --- Habits ---
    suspend fun getHabitById(id: Long): HabitEntity? = habitDao.getHabitById(id)

    suspend fun saveHabit(habit: HabitEntity): Long {
        val prev = if (habit.id > 0L) habitDao.getHabitById(habit.id) else null
        val id = habitDao.insertHabit(habit)
        val savedHabit = if (habit.id > 0L) habit else habit.copy(id = id)
        val goalOrTargetChanged = prev != null &&
            !savedHabit.isArchived &&
            !savedHabit.isTrashed &&
            savedHabit.purgedAt == null &&
            (prev.goalDays != savedHabit.goalDays ||
                prev.targetValue != savedHabit.targetValue ||
                prev.isNumeric != savedHabit.isNumeric)
        if (goalOrTargetChanged) {
            val today = DateTimeUtil.today()
            db.withTransaction {
                recomputeHabitCyclesFromHistory(savedHabit, today)
            }
            evaluateAndLockAchievements()
        }
        val targetRuleChanged = prev != null &&
            (prev.targetValue != savedHabit.targetValue || prev.isNumeric != savedHabit.isNumeric)
        if (prev != null) {
            val reminderDisabled = savedHabit.isArchived ||
                savedHabit.isTrashed ||
                savedHabit.purgedAt != null ||
                savedHabit.reminderTimeHm.isNullOrBlank()
            val scheduleChanged = prev.reminderTimeHm != savedHabit.reminderTimeHm ||
                prev.repeatDaysCsv != savedHabit.repeatDaysCsv
            val completedTodayAfterTargetChange = !reminderDisabled && targetRuleChanged && run {
                val todayLog = habitDao.getLogForDate(id, DateTimeUtil.today().toIsoString())
                HabitStatsEngine.isLogCompleted(savedHabit, todayLog)
            }
            if (reminderDisabled) {
                onSourceInvalidated("habit", id)
            } else if (scheduleChanged || completedTodayAfterTargetChange) {
                onSourceRescheduled("habit", id)
            }
        }
        val alarmRelevantChanged = if (prev == null) {
            !savedHabit.isArchived && !savedHabit.isTrashed && savedHabit.purgedAt == null && !savedHabit.reminderTimeHm.isNullOrBlank()
        } else {
            prev.reminderTimeHm != savedHabit.reminderTimeHm ||
                prev.repeatDaysCsv != savedHabit.repeatDaysCsv ||
                prev.isArchived != savedHabit.isArchived ||
                prev.isTrashed != savedHabit.isTrashed ||
                prev.purgedAt != savedHabit.purgedAt ||
                (targetRuleChanged && !savedHabit.isArchived && !savedHabit.isTrashed && savedHabit.purgedAt == null && !savedHabit.reminderTimeHm.isNullOrBlank())
        }
        if (alarmRelevantChanged) onDataMutated() else onDataMutatedNoAlarms()
        return id
    }

    suspend fun moveHabitToTrash(habitId: Long): UndoSnapshot.TrashedHabit? {
        val h = habitDao.getHabitById(habitId) ?: return null
        if (h.isTrashed) return null
        habitDao.updateHabit(h.copy(isTrashed = true, trashedAt = System.currentTimeMillis()))
        onSourceInvalidated("habit", habitId)
        onDataMutated()
        return UndoSnapshot.TrashedHabit(h)
    }

    suspend fun restoreHabitFromTrash(habitId: Long): Boolean {
        val h = habitDao.getHabitById(habitId) ?: return false
        habitDao.updateHabit(h.copy(isTrashed = false, trashedAt = null, purgedAt = null))
        onDataMutated()
        return true
    }

    suspend fun deleteHabitPermanently(habitId: Long, forceImmediate: Boolean = false) {
        val h = habitDao.getHabitById(habitId) ?: return
        val wasAlarmActive = !h.isTrashed && !h.isArchived && h.purgedAt == null && !h.reminderTimeHm.isNullOrBlank()
        val delayDays = if (forceImmediate) 0 else prefs.getSnapshot().trashPurgeDelayDays
        val now = System.currentTimeMillis()
        if (delayDays > 0) {
            habitDao.updateHabit(h.copy(isTrashed = true, trashedAt = h.trashedAt ?: now, purgedAt = now))
        } else {
            db.withTransaction {
                habitDao.deleteLogsByHabitId(habitId)
                habitDao.deleteFreezesByHabitId(habitId)
                habitDao.deleteHabitById(habitId)
            }
            prefs.pruneDeletedHabitPreferences(listOf(habitId))
        }
        onSourceInvalidated("habit", habitId)
        if (wasAlarmActive) onDataMutated() else onDataMutatedNoAlarms()
    }

    suspend fun emptyHabitTrash(): Int {
        val trashed = habitDao.getTrashedHabitsOnce()
        if (trashed.isEmpty()) return 0
        val delayDays = prefs.getSnapshot().trashPurgeDelayDays
        val now = System.currentTimeMillis()
        db.withTransaction {
            if (delayDays > 0) {
                trashed.forEach { h ->
                    habitDao.updateHabit(h.copy(isTrashed = true, trashedAt = h.trashedAt ?: now, purgedAt = now))
                }
            } else {
                trashed.forEach { h ->
                    habitDao.deleteLogsByHabitId(h.id)
                    habitDao.deleteFreezesByHabitId(h.id)
                }
                habitDao.deleteAllTrashedHabits()
            }
        }
        if (delayDays <= 0) {
            prefs.pruneDeletedHabitPreferences(trashed.map { it.id })
        }
        trashed.forEach { onSourceInvalidated("habit", it.id) }
        onDataMutatedNoAlarms()
        return trashed.size
    }

    suspend fun deleteHabitForUndo(habitId: Long): UndoSnapshot.DeletedHabit? {
        val h = habitDao.getHabitById(habitId) ?: return null
        val logs = habitDao.getLogsForHabitOnce(habitId)
        val freezes = habitDao.getFreezesForHabitOnce(habitId)
        db.withTransaction {
            habitDao.deleteLogsByHabitId(habitId)
            habitDao.deleteFreezesByHabitId(habitId)
            habitDao.deleteHabitById(habitId)
        }
        onSourceInvalidated("habit", habitId)
        onDataMutated()
        return UndoSnapshot.DeletedHabit(h, logs, freezes)
    }

    suspend fun archiveHabit(habitId: Long, archive: Boolean) {
        val h = habitDao.getHabitById(habitId) ?: return
        if (h.isArchived == archive) return
        habitDao.updateHabit(h.copy(isArchived = archive, archivedAt = if (archive) System.currentTimeMillis() else null))
        if (archive) onSourceInvalidated("habit", habitId)
        if (!h.isTrashed && h.purgedAt == null && !h.reminderTimeHm.isNullOrBlank()) {
            onDataMutated()
        } else {
            onDataMutatedNoAlarms()
        }
    }

    suspend fun updateHabitReminder(habitId: Long, reminderTimeHm: String?) {
        val h = habitDao.getHabitById(habitId) ?: return
        val normalized = com.example.system.HabitReminderWorkManager.normalizeReminderCsv(reminderTimeHm)
        if (normalized == h.reminderTimeHm) return
        habitDao.updateHabit(h.copy(reminderTimeHm = normalized))
        if (normalized == null) {
            onSourceInvalidated("habit", habitId)
        } else {
            onSourceRescheduled("habit", habitId)
        }
        onDataMutated()
    }

    suspend fun toggleHabitPin(habitId: Long): Boolean {
        val h = habitDao.getHabitById(habitId) ?: return false
        val next = !h.isPinned
        habitDao.updateHabit(h.copy(isPinned = next))
        onDataMutatedNoAlarms()
        return next
    }

    suspend fun undoHabitCheckInToday(habitId: Long, date: DateYmd = DateTimeUtil.today()) {
        val iso = date.toIsoString()
        val today = DateTimeUtil.today()
        var needsReminderRestore = false
        db.withTransaction {
            val habit = habitDao.getHabitById(habitId)
            val existing = habitDao.getLogForDate(habitId, iso)
            val wasCompleted = habit != null && HabitStatsEngine.isLogCompleted(habit, existing)
            habitDao.deleteLogForDate(habitId, iso)
            if (habit != null && wasCompleted) {
                val freezes = habitDao.getFreezesForHabitOnce(habitId)
                val rolledBack = rollbackHabitCycleIfNeeded(habit, date)
                advanceHabitCycleIfCompleted(rolledBack, date, freezes, today)
            }
            if (habit != null && date == today && !habit.isTrashed && !habit.isArchived && !habit.reminderTimeHm.isNullOrBlank()) {
                needsReminderRestore = true
            }
        }
        evaluateAndLockAchievements()
        if (needsReminderRestore) onDataMutated() else onDataMutatedNoAlarms()
    }

    suspend fun incrementNumericHabitExtra(habitId: Long, date: DateYmd = DateTimeUtil.today()): Int? {
        val iso = date.toIsoString()
        val today = DateTimeUtil.today()
        var completedToday = false
        var needsReminderSync = false
        val nextVal = db.withTransaction {
            val habit = habitDao.getHabitById(habitId) ?: return@withTransaction null
            if (habit.isTrashed || habit.isArchived) return@withTransaction null
            if (!habit.isNumeric) return@withTransaction null
            val freezes = habitDao.getFreezesForHabitOnce(habitId)
            if (HabitStatsEngine.isFrozenOn(freezes, date) != null) return@withTransaction null
            val existing = habitDao.getLogForDate(habitId, iso)
            val wasSkipTodayEligible = HabitStatsEngine.isLogCompleted(habit, existing) || (existing?.isSkipped == true)
            val curVal = if (existing != null && !existing.isSkipped) existing.value else 0
            val computed = curVal + habit.stepValue.coerceAtLeast(1)
            habitDao.insertLog(
                HabitLogEntity(
                    id = existing?.id ?: 0,
                    habitId = habitId,
                    dateIso = iso,
                    value = computed,
                    isSkipped = false
                )
            )
            val nowCompleted = computed >= habit.targetValue.coerceAtLeast(1)
            if (date == today && nowCompleted) {
                completedToday = true
            }
            if (date == today && !habit.reminderTimeHm.isNullOrBlank() && wasSkipTodayEligible != nowCompleted) {
                needsReminderSync = true
            }
            advanceHabitCycleIfCompleted(habit, date, freezes, today)
            computed
        } ?: return null
        if (completedToday) {
            onSourceRescheduled("habit", habitId)
        }
        evaluateAndLockAchievements()
        if (needsReminderSync) onDataMutated() else onDataMutatedNoAlarms()
        return nextVal
    }

    enum class HabitCheckInResult {
        CHECKED_IN,
        RESET,
        BLOCKED_FROZEN,
        ALREADY_DONE,
        NOT_FOUND
    }

    suspend fun checkInHabit(
        habitId: Long,
        date: DateYmd = DateTimeUtil.today(),
        forceFull: Boolean = false,
        allowResetWhenDone: Boolean = false
    ): HabitCheckInResult {
        val iso = date.toIsoString()
        val today = DateTimeUtil.today()
        var completedTodayNow = false
        var needsReminderSync = false
        val result = db.withTransaction {
            val habit = habitDao.getHabitById(habitId) ?: return@withTransaction HabitCheckInResult.NOT_FOUND
            if (habit.isTrashed || habit.isArchived) return@withTransaction HabitCheckInResult.NOT_FOUND
            val freezes = habitDao.getFreezesForHabitOnce(habitId)
            if (HabitStatsEngine.isFrozenOn(freezes, date) != null) return@withTransaction HabitCheckInResult.BLOCKED_FROZEN
            val existing = habitDao.getLogForDate(habitId, iso)
            val wasCompletedBefore = HabitStatsEngine.isLogCompleted(habit, existing)
            val wasSkipTodayEligible = wasCompletedBefore || (existing?.isSkipped == true)
            var logDeleted = false
            var isCompletedAfter = false

            if (!habit.isNumeric) {
                if (existing != null && !existing.isSkipped && existing.value > 0) {
                    if (!allowResetWhenDone) return@withTransaction HabitCheckInResult.ALREADY_DONE
                    habitDao.deleteLogForDate(habitId, iso)
                    logDeleted = true
                } else {
                    habitDao.insertLog(HabitLogEntity(id = existing?.id ?: 0, habitId = habitId, dateIso = iso, value = 1, isSkipped = false))
                    isCompletedAfter = true
                    if (date == today) completedTodayNow = true
                }
            } else {
                val target = habit.targetValue.coerceAtLeast(1)
                val step = habit.stepValue.coerceAtLeast(1)
                val curVal = if (existing != null && !existing.isSkipped) existing.value else 0
                if (forceFull) {
                    if (curVal >= target) {
                        if (!allowResetWhenDone) return@withTransaction HabitCheckInResult.ALREADY_DONE
                        habitDao.deleteLogForDate(habitId, iso)
                        logDeleted = true
                    } else {
                        habitDao.insertLog(HabitLogEntity(id = existing?.id ?: 0, habitId = habitId, dateIso = iso, value = target, isSkipped = false))
                        isCompletedAfter = true
                        if (date == today) completedTodayNow = true
                    }
                } else {
                    if (curVal >= target) {
                        if (!allowResetWhenDone) return@withTransaction HabitCheckInResult.ALREADY_DONE
                        habitDao.deleteLogForDate(habitId, iso)
                        logDeleted = true
                    } else {
                        val nextVal = (curVal + step).coerceAtMost(target)
                        habitDao.insertLog(HabitLogEntity(id = existing?.id ?: 0, habitId = habitId, dateIso = iso, value = nextVal, isSkipped = false))
                        isCompletedAfter = nextVal >= target
                        if (date == today && isCompletedAfter) completedTodayNow = true
                    }
                }
            }

            if (date == today && !habit.reminderTimeHm.isNullOrBlank() && wasSkipTodayEligible != isCompletedAfter) {
                needsReminderSync = true
            }

            val effectiveHabit = if (logDeleted && wasCompletedBefore) {
                rollbackHabitCycleIfNeeded(habit, date)
            } else {
                habit
            }
            advanceHabitCycleIfCompleted(effectiveHabit, date, freezes, today)
            if (logDeleted) HabitCheckInResult.RESET else HabitCheckInResult.CHECKED_IN
        }
        if (result != HabitCheckInResult.CHECKED_IN && result != HabitCheckInResult.RESET) {
            return result
        }
        if (completedTodayNow) {
            onSourceRescheduled("habit", habitId)
        }
        evaluateAndLockAchievements()
        if (needsReminderSync) onDataMutated() else onDataMutatedNoAlarms()
        return result
    }

    /**
     * Recalculates completed goal cycles chronologically whenever a completed log before
     * [HabitEntity.cycleStartDateIso] is deleted/unchecked, so unchecking a date in either the
     * latest cycle or any earlier historical cycle keeps completedCycles and cycleStartDateIso exact.
     */
    private suspend fun rollbackHabitCycleIfNeeded(
        habit: HabitEntity,
        removedDate: DateYmd
    ): HabitEntity {
        val goal = habit.goalDays ?: return habit
        if (goal <= 0 || habit.completedCycles <= 0) return habit
        val curCycleStart = habit.cycleStartDateIso?.let { DateYmd.parse(it) } ?: return habit
        if (removedDate >= curCycleStart) return habit

        val today = DateTimeUtil.today()
        val createdDate = DateYmd.parse(habit.createdDateIso)
        val updatedLogs = habitDao.getLogsForHabitOnce(habit.id)
        val completedDates = updatedLogs
            .filter { HabitStatsEngine.isLogCompleted(habit, it) }
            .mapNotNull { DateYmd.parse(it.dateIso) }
            .filter { (createdDate == null || it >= createdDate) && it <= today }
            .distinct()
            .sorted()

        var recomputedCycles = 0
        var lastCycleEnd: DateYmd? = null
        var idx = 0
        while (recomputedCycles < habit.completedCycles && idx + goal <= completedDates.size) {
            lastCycleEnd = completedDates[idx + goal - 1]
            recomputedCycles++
            idx += goal
        }

        val newCycleStartIso = if (recomputedCycles == 0) {
            null
        } else {
            lastCycleEnd?.plusDays(1)?.toIsoString()
        }
        if (recomputedCycles == habit.completedCycles && newCycleStartIso == habit.cycleStartDateIso) {
            return habit
        }
        val rolledBack = habit.copy(
            completedCycles = recomputedCycles,
            cycleStartDateIso = newCycleStartIso
        )
        habitDao.updateHabit(rolledBack)
        return rolledBack
    }

    /**
     * Checks cycle auto-advance using the chronological Nth completed date in the cycle
     * so backfilling an earlier date never pushes the new cycle start past today.
     */
    private suspend fun advanceHabitCycleIfCompleted(
        habit: HabitEntity,
        actionDate: DateYmd,
        freezes: List<HabitFreezeEntity>,
        today: DateYmd = DateTimeUtil.today()
    ) {
        val goal = habit.goalDays ?: return
        if (goal <= 0) return
        val updatedLogs = habitDao.getLogsForHabitOnce(habit.id)
        var current = habit
        var changed = false
        var guard = 0
        while (guard < 500) {
            guard++
            val st = HabitStatsEngine.computeStats(current, updatedLogs, freezes, today)
            if (!st.isCycleCompleted) break
            val fallbackStart = DateYmd.parse(current.createdDateIso) ?: today
            val cycleStart = current.cycleStartDateIso?.let { DateYmd.parse(it) } ?: fallbackStart
            val cycleCompletedDates = updatedLogs
                .filter { HabitStatsEngine.isLogCompleted(current, it) }
                .mapNotNull { DateYmd.parse(it.dateIso) }
                .filter { it >= cycleStart && it <= today }
                .distinct()
                .sorted()
            val thresholdDate = cycleCompletedDates.getOrNull(goal - 1) ?: minOf(actionDate, today)
            val nextCycleStart = thresholdDate.plusDays(1)
            if (nextCycleStart <= cycleStart) break
            current = current.copy(
                completedCycles = current.completedCycles + 1,
                cycleStartDateIso = nextCycleStart.toIsoString()
            )
            changed = true
        }
        if (changed) {
            habitDao.updateHabit(current)
        }
    }

    /**
     * Recomputes [HabitEntity.completedCycles] and [HabitEntity.cycleStartDateIso] chronologically
     * from check-in logs whenever a habit's goalDays/targetValue/isNumeric rule changes.
     * Clears stale cycle progress when goalDays is removed, rolls back inflated cycles when rules
     * are tightened, and advances completed cycles when rules are relaxed.
     */
    private suspend fun recomputeHabitCyclesFromHistory(
        habit: HabitEntity,
        today: DateYmd = DateTimeUtil.today()
    ): HabitEntity {
        val goal = habit.goalDays
        if (goal == null || goal <= 0) {
            if (habit.completedCycles == 0 && habit.cycleStartDateIso == null) return habit
            val cleared = habit.copy(completedCycles = 0, cycleStartDateIso = null)
            habitDao.updateHabit(cleared)
            return cleared
        }
        val createdDate = DateYmd.parse(habit.createdDateIso)
        val logs = habitDao.getLogsForHabitOnce(habit.id)
        val completedDates = logs
            .filter { HabitStatsEngine.isLogCompleted(habit, it) }
            .mapNotNull { DateYmd.parse(it.dateIso) }
            .filter { (createdDate == null || it >= createdDate) && it <= today }
            .distinct()
            .sorted()

        var recomputedCycles = 0
        var lastCycleEnd: DateYmd? = null
        var idx = 0
        while (idx + goal <= completedDates.size) {
            lastCycleEnd = completedDates[idx + goal - 1]
            recomputedCycles++
            idx += goal
        }
        val newCycleStartIso = if (recomputedCycles == 0) {
            null
        } else {
            lastCycleEnd?.plusDays(1)?.toIsoString()
        }
        if (recomputedCycles == habit.completedCycles && newCycleStartIso == habit.cycleStartDateIso) {
            return habit
        }
        val updated = habit.copy(
            completedCycles = recomputedCycles,
            cycleStartDateIso = newCycleStartIso
        )
        habitDao.updateHabit(updated)
        return updated
    }

    suspend fun checkInHabitWithUndo(
        habitId: Long,
        date: DateYmd = DateTimeUtil.today(),
        forceFull: Boolean = false,
        allowResetWhenDone: Boolean = !forceFull,
        customLabel: String? = null
    ): UndoSnapshot.HabitCheckInChange? {
        val habit = habitDao.getHabitById(habitId) ?: return null
        if (habit.isTrashed || habit.isArchived) return null
        val freezes = habitDao.getFreezesForHabitOnce(habitId)
        if (HabitStatsEngine.isFrozenOn(freezes, date) != null) return null
        val iso = date.toIsoString()
        val prevLog = habitDao.getLogForDate(habitId, iso)
        val res = checkInHabit(habitId, date, forceFull = forceFull, allowResetWhenDone = allowResetWhenDone)
        if (res != HabitCheckInResult.CHECKED_IN && res != HabitCheckInResult.RESET) return null
        val afterLog = habitDao.getLogForDate(habitId, iso)
        if (afterLog == prevLog) return null
        val isToday = date == DateTimeUtil.today()
        val dateLabel = if (isToday) "今日" else "${date.month}/${date.day}"
        val defaultLabel = if (res == HabitCheckInResult.RESET) {
            "已取消「${habit.name}」${dateLabel}打卡"
        } else if (habit.isNumeric) {
            if (isToday) {
                "「${habit.name}」已记录 ${afterLog?.value ?: 0}/${habit.targetValue}${habit.unit}"
            } else {
                "「${habit.name}」${dateLabel}已记录 ${afterLog?.value ?: 0}/${habit.targetValue}${habit.unit}"
            }
        } else {
            if (isToday) {
                "已完成「${habit.name}」打卡"
            } else {
                "已补打「${habit.name}」${dateLabel}打卡"
            }
        }
        return UndoSnapshot.HabitCheckInChange(
            habitId = habitId,
            dateIso = iso,
            previousLog = prevLog,
            previousHabit = habit,
            label = customLabel?.takeIf { it.isNotBlank() } ?: defaultLabel
        )
    }

    suspend fun recordManualFocusSession(
        durationMinutes: Int,
        taskId: Long?,
        taskTitle: String?,
        finishedAtMillis: Long = System.currentTimeMillis()
    ) {
        val safeMins = durationMinutes.coerceIn(1, 480)
        val seconds = safeMins * 60
        val safeFinishedAt = finishedAtMillis.coerceAtMost(System.currentTimeMillis())
        val startedAt = (safeFinishedAt - seconds * 1000L).coerceAtLeast(0L)
        utilDao.insertFocusSession(
            FocusSessionEntity(
                mode = 2,
                taskId = taskId,
                taskTitleSnapshot = taskTitle?.trim()?.takeIf { it.isNotEmpty() },
                startedAt = startedAt,
                finishedAt = safeFinishedAt,
                effectiveSeconds = seconds,
                completed = true
            )
        )
        evaluateAndLockAchievements()
        onDataMutatedNoAlarms()
    }

    suspend fun toggleSkipHabit(habitId: Long, date: DateYmd): Boolean {
        val iso = date.toIsoString()
        val today = DateTimeUtil.today()
        var skippedTodayNow = false
        var needsReminderSync = false
        val toggled = db.withTransaction {
            val habit = habitDao.getHabitById(habitId) ?: return@withTransaction false
            if (habit.isTrashed || habit.isArchived) return@withTransaction false
            val freezes = habitDao.getFreezesForHabitOnce(habitId)
            if (HabitStatsEngine.isFrozenOn(freezes, date) != null) return@withTransaction false
            val existing = habitDao.getLogForDate(habitId, iso)
            val wasCompleted = HabitStatsEngine.isLogCompleted(habit, existing)
            if (existing != null && existing.isSkipped) {
                habitDao.deleteLogForDate(habitId, iso)
                if (date == today && !habit.reminderTimeHm.isNullOrBlank()) {
                    needsReminderSync = true
                }
            } else {
                habitDao.insertLog(HabitLogEntity(id = existing?.id ?: 0, habitId = habitId, dateIso = iso, value = 0, isSkipped = true))
                if (date == today) {
                    skippedTodayNow = true
                    if (!habit.reminderTimeHm.isNullOrBlank()) {
                        needsReminderSync = true
                    }
                }
                if (wasCompleted) {
                    val rolledBack = rollbackHabitCycleIfNeeded(habit, date)
                    advanceHabitCycleIfCompleted(rolledBack, date, freezes, today)
                }
            }
            true
        }
        if (toggled) {
            if (skippedTodayNow) {
                onSourceRescheduled("habit", habitId)
            }
            evaluateAndLockAchievements()
            if (needsReminderSync) onDataMutated() else onDataMutatedNoAlarms()
        }
        return toggled
    }

    suspend fun freezeHabit(habitId: Long, durationDays: Int?) {
        val today = DateTimeUtil.today()
        val todayIso = today.toIsoString()
        val newEndDate = durationDays?.let { today.plusDays((it - 1).coerceAtLeast(0)) }
        val endIso = newEndDate?.toIsoString()
        val frozen = db.withTransaction {
            val habit = habitDao.getHabitById(habitId) ?: return@withTransaction false
            if (habit.isTrashed || habit.isArchived) return@withTransaction false
            val existing = habitDao.getFreezesForHabitOnce(habitId)
            val activeToday = existing.filter { f ->
                val start = DateYmd.parse(f.startDateIso) ?: return@filter false
                val end = f.endDateIso?.let { DateYmd.parse(it) }
                today >= start && (end == null || today <= end)
            }
            if (activeToday.isEmpty()) {
                habitDao.insertFreeze(HabitFreezeEntity(habitId = habitId, startDateIso = todayIso, endDateIso = endIso))
            } else {
                val primary = activeToday.minBy { it.startDateIso }
                var mergedEnd: DateYmd? = newEndDate
                var indefinite = newEndDate == null
                activeToday.forEach { f ->
                    val fEnd = f.endDateIso?.let { DateYmd.parse(it) }
                    if (fEnd == null) {
                        indefinite = true
                    } else if (!indefinite && (mergedEnd == null || fEnd > mergedEnd!!)) {
                        mergedEnd = fEnd
                    }
                    if (f.id != primary.id) {
                        habitDao.deleteFreezeById(f.id)
                    }
                }
                val finalEndIso = if (indefinite) null else mergedEnd?.toIsoString()
                if (primary.endDateIso != finalEndIso) {
                    habitDao.insertFreeze(primary.copy(endDateIso = finalEndIso))
                }
            }
            true
        }
        if (!frozen) return
        onSourceRescheduled("habit", habitId)
        evaluateAndLockAchievements()
        onDataMutated()
    }

    suspend fun unfreezeHabitToday(habitId: Long) {
        val today = DateTimeUtil.today()
        val yesterdayIso = today.plusDays(-1).toIsoString()
        db.withTransaction {
            val freezes = habitDao.getFreezesForHabitOnce(habitId)
            freezes.forEach { f ->
                val start = DateYmd.parse(f.startDateIso) ?: return@forEach
                val end = f.endDateIso?.let { DateYmd.parse(it) }
                if (today >= start && (end == null || today <= end)) {
                    if (today > start) {
                        // Preserve historical frozen days prior to today so past streaks stay intact
                        habitDao.insertFreeze(f.copy(endDateIso = yesterdayIso))
                    } else {
                        habitDao.deleteFreezeById(f.id)
                    }
                }
            }
        }
        onDataMutated()
    }

    suspend fun createHabitGroup(name: String): Long {
        val existing = habitDao.getHabitGroupsOnce()
        val maxSort = existing.maxOfOrNull { it.sortOrder } ?: -1
        val id = habitDao.insertHabitGroup(HabitGroupEntity(name = name.trim(), sortOrder = maxSort + 1))
        onDataMutatedNoAlarms()
        return id
    }

    suspend fun renameHabitGroup(group: HabitGroupEntity, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        habitDao.updateHabitGroup(group.copy(name = clean))
        onDataMutatedNoAlarms()
    }

    suspend fun reorderHabitGroups(orderedIds: List<Long>) {
        db.withTransaction {
            val all = habitDao.getHabitGroupsOnce().associateBy { it.id }
            orderedIds.forEachIndexed { idx, id ->
                all[id]?.let { habitDao.updateHabitGroup(it.copy(sortOrder = idx)) }
            }
        }
        onDataMutatedNoAlarms()
    }

    suspend fun assignHabitGroup(habitId: Long, groupId: Long?) {
        habitDao.updateHabitGroupId(habitId, groupId)
        onDataMutatedNoAlarms()
    }

    suspend fun deleteHabitGroup(groupId: Long) {
        db.withTransaction {
            habitDao.clearGroupFromHabits(groupId)
            habitDao.deleteHabitGroupById(groupId)
        }
        onDataMutatedNoAlarms()
    }

    // --- Countdowns ---
    suspend fun getCountdownById(id: Long): CountdownEntity? = utilDao.getCountdownById(id)

    suspend fun saveCountdown(item: CountdownEntity): Long {
        val prev = if (item.id > 0L) utilDao.getCountdownById(item.id) else null
        val id = utilDao.insertCountdown(item)
        if (prev != null) {
            val reminderDisabled = item.isTrashed ||
                item.purgedAt != null ||
                (!item.remindAt9Am && item.reminderDaysBeforeCsv.isBlank())
            val scheduleChanged = prev.targetDateIso != item.targetDateIso ||
                prev.isLunar != item.isLunar ||
                prev.lunarMonth != item.lunarMonth ||
                prev.lunarDay != item.lunarDay ||
                prev.repeatYearly != item.repeatYearly ||
                prev.remindAt9Am != item.remindAt9Am ||
                prev.reminderDaysBeforeCsv != item.reminderDaysBeforeCsv
            if (reminderDisabled) {
                onSourceInvalidated("countdown", id)
            } else if (scheduleChanged) {
                onSourceRescheduled("countdown", id)
            }
        }
        val alarmRelevantChanged = if (prev == null) {
            !item.isTrashed && item.purgedAt == null && (item.remindAt9Am || item.reminderDaysBeforeCsv.isNotBlank())
        } else {
            prev.name != item.name ||
                prev.targetDateIso != item.targetDateIso ||
                prev.isLunar != item.isLunar ||
                prev.lunarMonth != item.lunarMonth ||
                prev.lunarDay != item.lunarDay ||
                prev.repeatYearly != item.repeatYearly ||
                prev.remindAt9Am != item.remindAt9Am ||
                prev.reminderDaysBeforeCsv != item.reminderDaysBeforeCsv ||
                prev.isTrashed != item.isTrashed ||
                prev.purgedAt != item.purgedAt
        }
        if (alarmRelevantChanged) onDataMutated() else onDataMutatedNoAlarms()
        return id
    }

    suspend fun toggleCountdownPin(item: CountdownEntity) {
        utilDao.updateCountdown(item.copy(isPinned = !item.isPinned))
        onDataMutatedNoAlarms()
    }

    suspend fun moveCountdownToTrash(id: Long): UndoSnapshot.TrashedCountdown? {
        val item = utilDao.getCountdownById(id) ?: return null
        if (item.isTrashed) return null
        utilDao.updateCountdown(item.copy(isTrashed = true, trashedAt = System.currentTimeMillis()))
        onSourceInvalidated("countdown", id)
        onDataMutated()
        return UndoSnapshot.TrashedCountdown(item)
    }

    suspend fun restoreCountdownFromTrash(id: Long) {
        val item = utilDao.getCountdownById(id) ?: return
        utilDao.updateCountdown(item.copy(isTrashed = false, trashedAt = null, purgedAt = null))
        onDataMutated()
    }

    private suspend fun clearPinnedGoalIfCountdownDeleted(deletedIds: Collection<Long>) {
        if (deletedIds.isEmpty()) return
        val pinnedId = prefs.getSnapshot().pinnedGoalCountdownId
        if (pinnedId > 0L && pinnedId in deletedIds) {
            prefs.setPinnedGoalCountdown(-1L, "")
        }
    }

    suspend fun deleteCountdownPermanently(id: Long, forceImmediate: Boolean = false) {
        val item = utilDao.getCountdownById(id) ?: return
        val wasAlarmActive = !item.isTrashed && item.purgedAt == null &&
            (item.remindAt9Am || item.reminderDaysBeforeCsv.isNotBlank())
        val delayDays = if (forceImmediate) 0 else prefs.getSnapshot().trashPurgeDelayDays
        val now = System.currentTimeMillis()
        if (delayDays > 0) {
            utilDao.updateCountdown(item.copy(isTrashed = true, trashedAt = item.trashedAt ?: now, purgedAt = now))
        } else {
            utilDao.deleteCountdownById(id)
        }
        clearPinnedGoalIfCountdownDeleted(listOf(id))
        onSourceInvalidated("countdown", id)
        if (wasAlarmActive) onDataMutated() else onDataMutatedNoAlarms()
    }

    suspend fun emptyCountdownTrash(): Int {
        val trashed = utilDao.getTrashedCountdownsOnce()
        if (trashed.isEmpty()) return 0
        val delayDays = prefs.getSnapshot().trashPurgeDelayDays
        val now = System.currentTimeMillis()
        if (delayDays > 0) {
            db.withTransaction {
                trashed.forEach { item ->
                    utilDao.updateCountdown(item.copy(isTrashed = true, trashedAt = item.trashedAt ?: now, purgedAt = now))
                }
            }
        } else {
            utilDao.deleteAllTrashedCountdowns()
        }
        clearPinnedGoalIfCountdownDeleted(trashed.map { it.id })
        trashed.forEach { onSourceInvalidated("countdown", it.id) }
        onDataMutatedNoAlarms()
        return trashed.size
    }

    suspend fun deleteCountdownForUndo(id: Long): UndoSnapshot.DeletedCountdown? {
        val item = utilDao.getCountdownById(id) ?: return null
        utilDao.deleteCountdownById(id)
        clearPinnedGoalIfCountdownDeleted(listOf(id))
        onSourceInvalidated("countdown", id)
        onDataMutated()
        return UndoSnapshot.DeletedCountdown(item)
    }

    // --- Courses ---
    suspend fun getCourseById(id: Long): CourseEntity? = utilDao.getCourseById(id)
    suspend fun getAllCoursesOnce(): List<CourseEntity> = utilDao.getAllCoursesOnce()

    private fun isCourseAlarmRelevantChanged(prev: CourseEntity?, next: CourseEntity): Boolean {
        return if (prev == null) {
            !next.isTrashed && next.purgedAt == null && next.reminderMinutes >= 0
        } else {
            prev.name != next.name ||
                prev.location != next.location ||
                prev.dayOfWeek != next.dayOfWeek ||
                prev.startPeriod != next.startPeriod ||
                prev.endPeriod != next.endPeriod ||
                prev.startWeek != next.startWeek ||
                prev.endWeek != next.endWeek ||
                prev.weekType != next.weekType ||
                prev.customWeeksCsv != next.customWeeksCsv ||
                prev.reminderMinutes != next.reminderMinutes ||
                prev.isTrashed != next.isTrashed ||
                prev.purgedAt != next.purgedAt
        }
    }

    private fun syncCourseReminderLifecycle(prev: CourseEntity?, next: CourseEntity, courseId: Long) {
        if (prev == null || courseId <= 0L) return
        val reminderDisabled = next.isTrashed || next.purgedAt != null || next.reminderMinutes < 0
        val scheduleChanged = prev.dayOfWeek != next.dayOfWeek ||
            prev.startPeriod != next.startPeriod ||
            prev.endPeriod != next.endPeriod ||
            prev.startWeek != next.startWeek ||
            prev.endWeek != next.endWeek ||
            prev.weekType != next.weekType ||
            prev.customWeeksCsv != next.customWeeksCsv ||
            prev.reminderMinutes != next.reminderMinutes
        if (reminderDisabled) {
            onSourceInvalidated("course", courseId)
        } else if (scheduleChanged) {
            onSourceRescheduled("course", courseId)
        }
    }

    suspend fun saveCourse(course: CourseEntity): Long {
        // Fixes B-02: always saves reminderMinutes even when user clicks "仍要保存" on conflict!
        val prev = if (course.id > 0L) utilDao.getCourseById(course.id) else null
        val id = utilDao.insertCourse(course)
        syncCourseReminderLifecycle(prev, course, id)
        if (isCourseAlarmRelevantChanged(prev, course)) onDataMutated() else onDataMutatedNoAlarms()
        return id
    }

    suspend fun saveCourseAndSyncSiblings(
        course: CourseEntity,
        targetGroupKey: String?,
        syncName: Boolean,
        syncTeacher: Boolean,
        syncColor: Boolean,
        syncReminder: Boolean
    ): Long {
        val lifecycleUpdates = mutableListOf<Triple<CourseEntity?, CourseEntity, Long>>()
        val (savedId, alarmRelevantChanged) = db.withTransaction {
            val allActive = utilDao.getAllCoursesOnce().filter { !it.isTrashed }
            val prevSelf = if (course.id > 0L) {
                allActive.firstOrNull { it.id == course.id } ?: utilDao.getCourseById(course.id)
            } else {
                null
            }
            var alarmChanged = isCourseAlarmRelevantChanged(prevSelf, course)
            val trimmedTargetKey = targetGroupKey?.trim().orEmpty()
            val siblings = if (trimmedTargetKey.isNotEmpty()) {
                allActive.filter {
                    it.id != course.id &&
                        com.example.core.CourseScheduleEngine.effectiveGroupKey(it) == trimmedTargetKey
                }
            } else {
                emptyList()
            }

            if (siblings.isEmpty()) {
                val id = utilDao.insertCourse(course)
                lifecycleUpdates.add(Triple(prevSelf, course, id))
                return@withTransaction id to alarmChanged
            }

            // Promote legacy name-based groups to a stable explicit groupKey so members stay linked
            // even when individual sessions have different titles. Prioritize the target group over
            // any previous groupKey on the edited course so re-linking never merges two unrelated groups.
            val sharedKey = when {
                trimmedTargetKey.isNotEmpty() && !trimmedTargetKey.startsWith("name:") -> trimmedTargetKey
                siblings.firstOrNull { it.groupKey.isNotBlank() } != null ->
                    siblings.first { it.groupKey.isNotBlank() }.groupKey.trim()
                trimmedTargetKey.startsWith("name:") ->
                    com.example.core.CourseScheduleEngine.generateGroupKey()
                course.groupKey.isNotBlank() && !course.groupKey.startsWith("name:") -> course.groupKey.trim()
                else -> com.example.core.CourseScheduleEngine.generateGroupKey()
            }

            val savedCourse = course.copy(groupKey = sharedKey)
            val id = utilDao.insertCourse(savedCourse)
            lifecycleUpdates.add(Triple(prevSelf, savedCourse, id))
            siblings.forEach { sib ->
                val updatedSib = sib.copy(
                    groupKey = sharedKey,
                    name = if (syncName) course.name.trim() else sib.name,
                    teacher = if (syncTeacher) course.teacher.trim() else sib.teacher,
                    colorArgb = if (syncColor) course.colorArgb else sib.colorArgb,
                    reminderMinutes = if (syncReminder) course.reminderMinutes else sib.reminderMinutes
                )
                if (!alarmChanged && isCourseAlarmRelevantChanged(sib, updatedSib)) {
                    alarmChanged = true
                }
                utilDao.updateCourse(updatedSib)
                lifecycleUpdates.add(Triple(sib, updatedSib, sib.id))
            }
            id to alarmChanged
        }
        lifecycleUpdates.forEach { (prev, next, cid) -> syncCourseReminderLifecycle(prev, next, cid) }
        if (alarmRelevantChanged) onDataMutated() else onDataMutatedNoAlarms()
        return savedId
    }

    suspend fun updateCourseGroupShared(
        groupKey: String,
        newName: String?,
        applyNameToAll: Boolean = true,
        newTeacher: String?,
        newColorArgb: Long?,
        newReminderMinutes: Int
    ): Int {
        val key = groupKey.trim()
        val trimmedNewName = newName?.trim().orEmpty()
        if (key.isEmpty()) return 0
        if (applyNameToAll && trimmedNewName.isEmpty()) return 0
        val lifecycleUpdates = mutableListOf<Triple<CourseEntity, CourseEntity, Long>>()
        val (count, alarmRelevantChanged) = db.withTransaction {
            val isRawNameKey = !key.startsWith("grp_") && !key.startsWith("name:")
            val matches = utilDao.getAllCoursesOnce().filter {
                !it.isTrashed && (
                    com.example.core.CourseScheduleEngine.effectiveGroupKey(it) == key ||
                        (isRawNameKey && it.groupKey.isBlank() && it.name.trim() == key)
                    )
            }
            val sharedKey = if (matches.size > 1) {
                matches.firstOrNull { it.groupKey.isNotBlank() }?.groupKey?.trim()
                    ?: com.example.core.CourseScheduleEngine.generateGroupKey()
            } else {
                matches.firstOrNull()?.groupKey.orEmpty()
            }
            var alarmChanged = false
            matches.forEach { c ->
                val updated = c.copy(
                    groupKey = sharedKey,
                    name = if (applyNameToAll && trimmedNewName.isNotEmpty()) trimmedNewName else c.name,
                    teacher = newTeacher?.trim() ?: c.teacher,
                    colorArgb = newColorArgb ?: c.colorArgb,
                    reminderMinutes = newReminderMinutes
                )
                if (!alarmChanged && isCourseAlarmRelevantChanged(c, updated)) {
                    alarmChanged = true
                }
                utilDao.updateCourse(updated)
                lifecycleUpdates.add(Triple(c, updated, c.id))
            }
            matches.size to alarmChanged
        }
        lifecycleUpdates.forEach { (prev, next, cid) -> syncCourseReminderLifecycle(prev, next, cid) }
        if (count > 0) {
            if (alarmRelevantChanged) onDataMutated() else onDataMutatedNoAlarms()
        }
        return count
    }

    suspend fun moveCourseGroupToTrash(groupKeyOrName: String): UndoSnapshot.TrashedCourseGroup? {
        val key = groupKeyOrName.trim()
        if (key.isEmpty()) return null
        val isRawNameKey = !key.startsWith("grp_") && !key.startsWith("name:")
        val matches = utilDao.getAllCoursesOnce().filter {
            !it.isTrashed && (
                com.example.core.CourseScheduleEngine.effectiveGroupKey(it) == key ||
                    (isRawNameKey && it.groupKey.isBlank() && it.name.trim() == key)
                )
        }
        if (matches.isEmpty()) return null
        val now = System.currentTimeMillis()
        db.withTransaction {
            matches.forEach { c ->
                utilDao.updateCourse(c.copy(isTrashed = true, trashedAt = now))
            }
        }
        matches.forEach { onSourceInvalidated("course", it.id) }
        onDataMutated()
        return UndoSnapshot.TrashedCourseGroup(matches)
    }

    suspend fun moveCourseToTrash(id: Long): UndoSnapshot.TrashedCourse? {
        val c = utilDao.getCourseById(id) ?: return null
        if (c.isTrashed) return null
        utilDao.updateCourse(c.copy(isTrashed = true, trashedAt = System.currentTimeMillis()))
        onSourceInvalidated("course", id)
        onDataMutated()
        return UndoSnapshot.TrashedCourse(c)
    }

    suspend fun restoreCourseFromTrash(id: Long): Boolean {
        val c = utilDao.getCourseById(id) ?: return false
        utilDao.updateCourse(c.copy(isTrashed = false, trashedAt = null, purgedAt = null))
        onDataMutated()
        return true
    }

    suspend fun deleteCoursePermanently(id: Long, forceImmediate: Boolean = false) {
        val c = utilDao.getCourseById(id) ?: return
        val wasAlarmActive = !c.isTrashed && c.purgedAt == null && c.reminderMinutes >= 0
        val delayDays = if (forceImmediate) 0 else prefs.getSnapshot().trashPurgeDelayDays
        val now = System.currentTimeMillis()
        if (delayDays > 0) {
            utilDao.updateCourse(c.copy(isTrashed = true, trashedAt = c.trashedAt ?: now, purgedAt = now))
        } else {
            utilDao.deleteCourseById(id)
        }
        onSourceInvalidated("course", id)
        if (wasAlarmActive) onDataMutated() else onDataMutatedNoAlarms()
    }

    suspend fun emptyCourseTrash(): Int {
        val trashed = utilDao.getTrashedCoursesOnce()
        if (trashed.isEmpty()) return 0
        val delayDays = prefs.getSnapshot().trashPurgeDelayDays
        val now = System.currentTimeMillis()
        if (delayDays > 0) {
            db.withTransaction {
                trashed.forEach { c ->
                    utilDao.updateCourse(c.copy(isTrashed = true, trashedAt = c.trashedAt ?: now, purgedAt = now))
                }
            }
        } else {
            utilDao.deleteAllTrashedCourses()
        }
        trashed.forEach { onSourceInvalidated("course", it.id) }
        onDataMutatedNoAlarms()
        return trashed.size
    }

    // --- Delayed Purge Expiration & Recovery ---
    suspend fun purgeExpiredHiddenItems(overrideDelayDays: Int? = null): Int {
        val prefSnap = prefs.getSnapshot()
        val delayDays = (overrideDelayDays ?: prefSnap.trashPurgeDelayDays).coerceIn(0, 90)
        val now = System.currentTimeMillis()
        val cutoff = if (delayDays <= 0) Long.MAX_VALUE else now - delayDays * 86_400_000L
        var removed = 0

        val hiddenTasks = taskDao.getHiddenPurgedTasksOnce().filter { (it.purgedAt ?: 0L) <= cutoff }
        val removedPrereqNodeIds = mutableListOf<Long>()
        val excludedSubNodeIdsToMaterialize = HashSet<Long>()
        val attachmentPathsToDelete = mutableListOf<String>()
        val deletedLinkedTimeboxIds = mutableSetOf<Long>()
        if (hiddenTasks.isNotEmpty()) {
            db.withTransaction {
                val purgedTaskIds = hiddenTasks.mapTo(HashSet(hiddenTasks.size)) { it.id }
                val idChunks = hiddenTasks.map { it.id }.chunked(500)
                val subtasksByTaskId = idChunks.flatMap { taskDao.getSubtasksByTaskIds(it) }.groupBy { it.taskId }
                val attachmentsByTaskId = idChunks.flatMap { taskDao.getAttachmentsByTaskIds(it) }.groupBy { it.taskId }
                hiddenTasks.forEach { t ->
                    if (!t.isNote && t.completedAt != null) {
                        taskDao.upsertCompletedTaskRecord(
                            CompletedTaskRecordEntity(
                                taskId = t.id,
                                title = t.title,
                                tagsCsv = t.tagsCsv,
                                createdAt = t.createdAt,
                                completedAt = t.completedAt
                            )
                        )
                    }
                    val taskSubs = subtasksByTaskId[t.id].orEmpty()
                    val parentExcluded = t.id in prefSnap.focusGoalExcludedTaskIds
                    removedPrereqNodeIds.add(t.id)
                    taskSubs.forEach { sub ->
                        val encoded = FocusGoalFilter.encodeSubtaskFocusId(sub.id)
                        removedPrereqNodeIds.add(encoded)
                        if (sub.excludeFromFocusGoal || parentExcluded || encoded in prefSnap.focusGoalExcludedTaskIds) {
                            excludedSubNodeIdsToMaterialize.add(encoded)
                        }
                    }
                    attachmentsByTaskId[t.id]?.forEach { attachmentPathsToDelete.add(it.filePath) }
                    taskDao.deleteSubtasksByTaskId(t.id)
                    taskDao.deleteRemindersByTaskId(t.id)
                    taskDao.deleteAttachmentsByTaskId(t.id)
                    taskDao.deleteTaskById(t.id)
                    removed++
                }
                val linkedTimeboxIds = calDao.getAllTimeboxEventsIncludingHiddenOnce()
                    .filter { TimeboxEventUtil.extractLinkedTaskId(it) in purgedTaskIds }
                    .map { it.id }
                if (linkedTimeboxIds.isNotEmpty()) {
                    linkedTimeboxIds.chunked(500).forEach { calDao.deleteEventsByIds(it) }
                    deletedLinkedTimeboxIds.addAll(linkedTimeboxIds)
                }
            }
            attachmentPathsToDelete.forEach { path -> runCatching { File(path).delete() } }
        }
        if (removedPrereqNodeIds.isNotEmpty()) {
            val purgedTaskIds = removedPrereqNodeIds.filter { it > 0L }
            val purgedSubNodeIds = removedPrereqNodeIds.filter { it < 0L }
            pruneDeletedTaskPreferencesPreservingFocusHistory(
                taskIds = purgedTaskIds,
                subtaskNodeIds = purgedSubNodeIds,
                excludedSubtaskNodeIdsBeforeDelete = excludedSubNodeIdsToMaterialize
            )
        }

        val hiddenEvents = calDao.getHiddenPurgedEventsOnce()
            .filter { (it.purgedAt ?: 0L) <= cutoff && it.id !in deletedLinkedTimeboxIds }
        val hiddenHabits = habitDao.getHiddenPurgedHabitsOnce().filter { (it.purgedAt ?: 0L) <= cutoff }
        val hiddenCountdowns = utilDao.getHiddenPurgedCountdownsOnce().filter { (it.purgedAt ?: 0L) <= cutoff }
        val hiddenCourses = utilDao.getHiddenPurgedCoursesOnce().filter { (it.purgedAt ?: 0L) <= cutoff }

        val hiddenEventRemoteIds = hiddenEvents
            .filter { !TimeboxEventUtil.isTaskTimeboxEvent(it) }
            .mapNotNull { it.systemEventId }
        if (hiddenEventRemoteIds.isNotEmpty()) {
            onSystemCalendarEventsPurged(hiddenEventRemoteIds)
        }

        if (hiddenEvents.isNotEmpty() || hiddenHabits.isNotEmpty() || hiddenCountdowns.isNotEmpty() || hiddenCourses.isNotEmpty()) {
            db.withTransaction {
                if (hiddenEvents.isNotEmpty()) {
                    hiddenEvents.map { it.id }.chunked(500).forEach { calDao.deleteEventsByIds(it) }
                    removed += hiddenEvents.count { !TimeboxEventUtil.isTaskTimeboxEvent(it) }
                }
                if (hiddenHabits.isNotEmpty()) {
                    hiddenHabits.forEach { h ->
                        habitDao.deleteLogsByHabitId(h.id)
                        habitDao.deleteFreezesByHabitId(h.id)
                        habitDao.deleteHabitById(h.id)
                    }
                    removed += hiddenHabits.size
                }
                if (hiddenCountdowns.isNotEmpty()) {
                    hiddenCountdowns.map { it.id }.chunked(500).forEach { utilDao.deleteCountdownsByIds(it) }
                    removed += hiddenCountdowns.size
                }
                if (hiddenCourses.isNotEmpty()) {
                    hiddenCourses.map { it.id }.chunked(500).forEach { utilDao.deleteCoursesByIds(it) }
                    removed += hiddenCourses.size
                }
            }
            if (hiddenHabits.isNotEmpty()) {
                prefs.pruneDeletedHabitPreferences(hiddenHabits.map { it.id })
            }
            if (hiddenCountdowns.isNotEmpty()) {
                clearPinnedGoalIfCountdownDeleted(hiddenCountdowns.map { it.id })
            }
        }

        if (removed > 0) {
            // Hidden purged items already have purgedAt != null and are not scheduled in system alarms.
            onDataMutatedNoAlarms()
        }
        return removed
    }

    suspend fun restoreHiddenPurgedItem(kind: String, id: Long): Boolean {
        return when (kind) {
            "task" -> restoreTaskFromTrash(id)
            "event" -> restoreEventFromTrash(id)
            "habit" -> restoreHabitFromTrash(id)
            "countdown" -> {
                restoreCountdownFromTrash(id)
                true
            }
            "course" -> restoreCourseFromTrash(id)
            else -> false
        }
    }

    suspend fun forcePurgeHiddenItem(kind: String, id: Long) {
        when (kind) {
            "task" -> deleteTaskPermanently(id, forceImmediate = true)
            "event" -> deleteEventPermanently(id, forceImmediate = true)
            "habit" -> deleteHabitPermanently(id, forceImmediate = true)
            "countdown" -> deleteCountdownPermanently(id, forceImmediate = true)
            "course" -> deleteCoursePermanently(id, forceImmediate = true)
        }
    }

    suspend fun forcePurgeAllHiddenItems(): Int = purgeExpiredHiddenItems(overrideDelayDays = 0)

    suspend fun deleteCourseForUndo(id: Long): UndoSnapshot.DeletedCourse? {
        val c = utilDao.getCourseById(id) ?: return null
        utilDao.deleteCourseById(id)
        onSourceInvalidated("course", id)
        onDataMutated()
        return UndoSnapshot.DeletedCourse(c)
    }

    suspend fun savePeriodTime(period: Int, startHm: String, endHm: String) {
        utilDao.insertPeriodTime(PeriodTimeEntity(period, startHm, endHm))
        onSourceRescheduled("course", -1L)
        onDataMutated()
    }

    suspend fun savePeriodTimes(slots: List<com.example.core.PeriodSlot>) {
        if (slots.isEmpty()) return
        db.withTransaction {
            slots.forEach { s ->
                utilDao.insertPeriodTime(PeriodTimeEntity(s.period, s.startHm, s.endHm))
            }
        }
        onSourceRescheduled("course", -1L)
        onDataMutated()
    }

    // --- Focus & Named Timers ---
    suspend fun recordFocusSession(session: FocusSessionEntity): Long {
        val id = utilDao.insertFocusSession(session)
        evaluateAndLockAchievements()
        onDataMutatedNoAlarms()
        return id
    }

    suspend fun getFocusSessionById(id: Long): FocusSessionEntity? = utilDao.getFocusSessionById(id)

    suspend fun findCompletedFocusSession(mode: Int, startedAt: Long, finishedAt: Long): FocusSessionEntity? =
        utilDao.findCompletedFocusSession(mode, startedAt, finishedAt)

    suspend fun updateFocusSession(session: FocusSessionEntity) {
        utilDao.updateFocusSession(session)
        evaluateAndLockAchievements()
        onDataMutatedNoAlarms()
    }

    suspend fun deleteFocusSessionForUndo(session: FocusSessionEntity): UndoSnapshot.DeletedFocusSession {
        utilDao.deleteFocusSessionById(session.id)
        onDataMutatedNoAlarms()
        return UndoSnapshot.DeletedFocusSession(session)
    }

    suspend fun reorderHabits(orderedIds: List<Long>) {
        db.withTransaction {
            val allById = habitDao.getAllHabitsOnce().associateBy { it.id }
            orderedIds.forEachIndexed { idx, id ->
                val cur = allById[id]
                if (cur != null && cur.sortOrder != idx) {
                    habitDao.updateHabit(cur.copy(sortOrder = idx))
                }
            }
        }
        onDataMutatedNoAlarms()
    }

    suspend fun addNamedTimer(name: String, minutes: Int): Long {
        val id = utilDao.insertNamedTimer(
            NamedTimerEntity(name = name.trim().ifEmpty { "计时器" }, durationMinutes = minutes)
        )
        onDataMutatedNoAlarms()
        return id
    }

    suspend fun deleteNamedTimer(id: Long) {
        utilDao.deleteNamedTimerById(id)
        onDataMutatedNoAlarms()
    }

    // --- Notification Center ---
    suspend fun logNotification(
        category: Int,
        title: String,
        body: String,
        route: String? = null,
        entityId: Long? = null
    ) {
        db.withTransaction {
            utilDao.insertNotification(
                NotificationRecordEntity(
                    category = category,
                    title = title,
                    body = body,
                    route = route,
                    entityId = entityId
                )
            )
            utilDao.trimNotificationsTo200()
        }
    }

    suspend fun markNotificationRead(id: Long) = utilDao.markNotificationRead(id)
    suspend fun markAllNotificationsRead() = utilDao.markAllNotificationsRead()
    suspend fun clearAllNotifications() = utilDao.clearAllNotifications()

    suspend fun batchMarkNotificationsRead(ids: Set<Long>) {
        if (ids.isEmpty()) return
        db.withTransaction {
            ids.chunked(500).forEach { chunk -> utilDao.markNotificationsReadByIds(chunk) }
        }
    }

    suspend fun batchDeleteNotifications(ids: Set<Long>) {
        if (ids.isEmpty()) return
        db.withTransaction {
            ids.chunked(500).forEach { chunk -> utilDao.deleteNotificationsByIds(chunk) }
        }
    }

    suspend fun deleteNotificationItemForUndo(item: NotificationRecordEntity): UndoSnapshot.DeletedNotification {
        utilDao.deleteNotificationById(item.id)
        return UndoSnapshot.DeletedNotification(item)
    }

    // --- Search ---
    suspend fun recordSearchHistory(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        // Fixes B-10: Upsert deduplicates search history by unique keyword!
        db.withTransaction {
            utilDao.upsertSearchHistory(SearchHistoryEntity(keyword = q, searchedAt = System.currentTimeMillis()))
            utilDao.trimSearchHistoryTo20()
        }
    }

    suspend fun searchAll(query: String, recordHistory: Boolean = false): SearchResultBundle {
        val q = query.trim()
        if (q.isEmpty()) return SearchResultBundle()
        if (recordHistory) {
            recordSearchHistory(q)
        }
        val escaped = escapeLikeQuery(q)
        val directTasks = taskDao.searchTasks(escaped)
        val matchedSubtasks = taskDao.searchSubtasks(escaped)
        val subtasksByTaskId = matchedSubtasks.groupBy { it.taskId }

        val mergedTasks = LinkedHashMap<Long, TaskEntity>(directTasks.size + subtasksByTaskId.size)
        directTasks.forEach { mergedTasks[it.id] = it }
        val missingParentIds = subtasksByTaskId.keys.filter { it !in mergedTasks }
        if (missingParentIds.isNotEmpty()) {
            val parentsById = missingParentIds.chunked(500)
                .flatMap { taskDao.getTasksByIds(it) }
                .associateBy { it.id }
            for (parentId in missingParentIds) {
                val parent = parentsById[parentId]
                if (parent != null && !parent.isNote && parent.status != TaskStatus.ARCHIVED && parent.status != TaskStatus.TRASHED && parent.status != TaskStatus.PURGED_HIDDEN) {
                    mergedTasks[parent.id] = parent
                }
            }
        }
        val validMatchedSubtasks = subtasksByTaskId.filterKeys { id ->
            val parent = mergedTasks[id]
            parent != null && !parent.isNote
        }

        return SearchResultBundle(
            tasks = mergedTasks.values.toList(),
            matchedSubtasksByTaskId = validMatchedSubtasks,
            events = calDao.searchEvents(escaped).filterNot { TimeboxEventUtil.isTaskTimeboxEvent(it) },
            habits = habitDao.searchActiveHabits(escaped),
            countdowns = utilDao.searchCountdowns(escaped),
            courses = utilDao.searchCourses(escaped)
        )
    }

    suspend fun deleteSearchHistory(id: Long) = utilDao.deleteSearchHistoryById(id)

    suspend fun clearSearchHistory() = utilDao.clearSearchHistory()

    // --- Undo Restore ---
    suspend fun restoreUndo(snapshot: UndoSnapshot) {
        db.withTransaction {
            when (snapshot) {
                is UndoSnapshot.TrashedTask -> {
                    taskDao.updateTask(snapshot.previousTask)
                    snapshot.linkedTimeboxEvents.forEach { calDao.insertEvent(it) }
                }
                is UndoSnapshot.DeletedTask -> {
                    taskDao.insertTask(snapshot.task)
                    snapshot.subtasks.forEach { taskDao.insertSubtask(it) }
                    snapshot.reminders.forEach { taskDao.insertReminder(it) }
                    snapshot.attachments.forEach { taskDao.insertAttachment(it) }
                    snapshot.linkedTimeboxEvents.forEach { calDao.insertEvent(it) }
                }
                is UndoSnapshot.TrashedEvent -> calDao.updateEvent(snapshot.previousEvent)
                is UndoSnapshot.DeletedEvent -> calDao.insertEvent(snapshot.event)
                is UndoSnapshot.TrashedHabit -> habitDao.updateHabit(snapshot.previousHabit)
                is UndoSnapshot.DeletedHabit -> {
                    habitDao.insertHabit(snapshot.habit)
                    snapshot.logs.forEach { habitDao.insertLog(it) }
                    snapshot.freezes.forEach { habitDao.insertFreeze(it) }
                }
                is UndoSnapshot.TrashedCountdown -> utilDao.updateCountdown(snapshot.previousCountdown)
                is UndoSnapshot.DeletedCountdown -> utilDao.insertCountdown(snapshot.countdown)
                is UndoSnapshot.TrashedCourse -> utilDao.updateCourse(snapshot.previousCourse)
                is UndoSnapshot.TrashedCourseGroup -> snapshot.previousCourses.forEach { utilDao.updateCourse(it) }
                is UndoSnapshot.DeletedCourse -> utilDao.insertCourse(snapshot.course)
                is UndoSnapshot.DeletedNotification -> utilDao.insertNotification(snapshot.record)
                is UndoSnapshot.DeletedFocusSession -> utilDao.insertFocusSession(snapshot.session)
                is UndoSnapshot.HabitCheckInChange -> {
                    if (snapshot.previousLog == null) {
                        habitDao.deleteLogForDate(snapshot.habitId, snapshot.dateIso)
                    } else {
                        habitDao.insertLog(snapshot.previousLog)
                    }
                    val liveHabit = habitDao.getHabitById(snapshot.habitId)
                    if (liveHabit != null) {
                        habitDao.updateHabit(
                            liveHabit.copy(
                                completedCycles = snapshot.previousHabit.completedCycles,
                                cycleStartDateIso = snapshot.previousHabit.cycleStartDateIso
                            )
                        )
                    }
                }
            }
        }
        if (snapshot is UndoSnapshot.DeletedTask && snapshot.affectedPrerequisiteEdges.isNotEmpty()) {
            prefs.restorePrerequisiteEdges(snapshot.affectedPrerequisiteEdges)
        }
        if (snapshot is UndoSnapshot.TrashedTask || snapshot is UndoSnapshot.DeletedTask) {
            val isNote = when (snapshot) {
                is UndoSnapshot.TrashedTask -> snapshot.previousTask.isNote
                is UndoSnapshot.DeletedTask -> snapshot.task.isNote
                else -> true
            }
            if (!isNote) {
                recomputeDailyMitClearedState(DateTimeUtil.today().toIsoString())
            }
        }
        if (snapshot is UndoSnapshot.HabitCheckInChange &&
            snapshot.dateIso == DateTimeUtil.today().toIsoString()
        ) {
            val liveHabit = habitDao.getHabitById(snapshot.habitId)
            if (liveHabit != null && !liveHabit.isTrashed && !liveHabit.isArchived &&
                (HabitStatsEngine.isLogCompleted(liveHabit, snapshot.previousLog) ||
                    snapshot.previousLog?.isSkipped == true)
            ) {
                onSourceRescheduled("habit", snapshot.habitId)
            }
        }
        onDataMutated()
    }

    // --- Achievements permanent & period locking + celebration/notification dispatch ---
    suspend fun evaluateAndLockAchievements() {
        if (!achievementEvalMutex.tryLock()) {
            achievementEvalRerunRequested.set(true)
            return
        }
        try {
            do {
                achievementEvalRerunRequested.set(false)
                evaluateAndLockAchievementsLocked()
            } while (achievementEvalRerunRequested.getAndSet(false))
        } finally {
            achievementEvalMutex.unlock()
        }
    }

    private suspend fun evaluateAndLockAchievementsLocked() = withContext(Dispatchers.Default) {
        val pref = prefs.getSnapshot()
        val tasks = taskDao.getAllTasksOnce()
        val subtasksById = taskDao.getAllSubtasksOnce().associateBy { it.id }
        val completedRecords = taskDao.getAllCompletedTaskRecordsOnce()
        val focusSessions = utilDao.getFocusSessionsOnce()
        val habits = habitDao.getAllHabitsOnce()
        val habitLogs = habitDao.getAllLogsOnce()
        val habitFreezes = habitDao.getAllFreezesOnce()
        val existingLocks = utilDao.getAchievementLocksOnce()
        val today = DateTimeUtil.today()

        val activityIndex = AchievementEngine.buildActivityIndex(
            tasks = tasks,
            focusSessions = focusSessions,
            habits = habits,
            habitLogs = habitLogs,
            habitFreezes = habitFreezes,
            excludedGoalTaskIds = pref.focusGoalExcludedTaskIds,
            excludedGoalKeywords = pref.focusGoalExcludedKeywords,
            completedRecords = completedRecords,
            subtasksById = subtasksById
        )

        val stats = StatsAndAchievementEngine.computeOverall(
            tasks = tasks,
            focusSessions = focusSessions,
            habits = habits,
            habitLogs = habitLogs,
            habitFreezes = habitFreezes,
            locks = existingLocks,
            weekStartDay = pref.weekStartDay,
            today = today,
            excludedGoalTaskIds = pref.focusGoalExcludedTaskIds,
            excludedGoalKeywords = pref.focusGoalExcludedKeywords,
            dailyFocusGoalMinutes = pref.focusDailyGoalMinutes,
            completedRecords = completedRecords,
            subtasksById = subtasksById,
            prebuiltIndex = activityIndex
        )

        val eval = AchievementEngine.evaluateNewUnlocks(
            overall = stats,
            tasks = tasks,
            focusSessions = focusSessions,
            habits = habits,
            habitLogs = habitLogs,
            existingLocks = existingLocks,
            rewards = pref.achievementRewards,
            weekStartDay = pref.weekStartDay,
            dailyFocusGoalMinutes = pref.focusDailyGoalMinutes,
            excludedGoalTaskIds = pref.focusGoalExcludedTaskIds,
            excludedGoalKeywords = pref.focusGoalExcludedKeywords,
            today = today,
            completedRecords = completedRecords,
            subtasksById = subtasksById,
            habitFreezes = habitFreezes,
            prebuiltIndex = activityIndex
        )

        val now = System.currentTimeMillis()
        if (eval.newLockKeys.isNotEmpty() || eval.celebrations.isNotEmpty()) {
            db.withTransaction {
                eval.newLockKeys.forEach { key ->
                    utilDao.insertAchievementLock(AchievementLockEntity(badgeKey = key, unlockedAt = now))
                }
                eval.celebrations.forEach { ev ->
                    val notifTitle = when (ev.tier) {
                        CelebrationTier.GRAND_BLESSING -> "${ev.badgeLabel} · ${ev.title}"
                        CelebrationTier.STAGE_BLESSING -> "${ev.badgeLabel} · ${ev.title}"
                        CelebrationTier.STANDARD -> if (ev.extraUnlockedCount > 0) {
                            "${ev.badgeLabel}：${ev.title} 等 ${ev.extraUnlockedCount + 1} 项"
                        } else {
                            "${ev.badgeLabel}：${ev.title}"
                        }
                    }
                    val notifBody = buildString {
                        append(ev.message)
                        ev.rewardText?.takeIf { it.isNotBlank() }?.let { reward ->
                            append("（专属奖励：$reward）")
                        }
                    }
                    utilDao.insertNotification(
                        NotificationRecordEntity(
                            category = NotificationCategory.ACHIEVEMENT,
                            title = notifTitle,
                            body = notifBody,
                            route = DeepLinkRouter.ROUTE_STATS,
                            timestamp = now
                        )
                    )
                }
            }
        }
        eval.celebrations.forEach { ev ->
            _achievementCelebrations.tryEmit(ev)
            onAchievementUnlocked(ev)
        }
    }

    companion object {
        fun parseTagNames(csv: String): List<String> =
            csv.split(",", "，").map { it.trim().removePrefix("#") }.filter { it.isNotEmpty() }.distinct()

        fun normalizeSmartListTag(raw: String): String =
            raw.trim().trimStart('#').trim()

        fun matchesSmartList(
            task: TaskEntity,
            smartList: SmartListEntity,
            parsedTaskTags: List<String>,
            today: DateYmd,
            todayStart: Long = today.toStartOfDayMillis(),
            todayEnd: Long = today.toEndOfDayMillis(),
            next7End: Long = today.plusDays(6).toEndOfDayMillis(),
            nowMs: Long = System.currentTimeMillis(),
            parsedSubtaskTags: Collection<String> = emptyList()
        ): Boolean {
            val statusOk = when (smartList.statusFilter) {
                1 -> !task.isNote && task.status == TaskStatus.TODO
                2 -> !task.isNote && task.status == TaskStatus.DONE
                else -> task.status != TaskStatus.ARCHIVED &&
                    task.status != TaskStatus.TRASHED &&
                    task.status != TaskStatus.PURGED_HIDDEN
            }
            if (!statusOk) return false
            if (task.effectivePriority() < smartList.minPriority) return false
            val dueOk = when (smartList.dueFilter) {
                1 -> !task.isNote && task.dueAt != null
                2 -> !task.isNote && com.example.core.TaskScheduleEngine.isTaskOverdue(task, today, nowMs)
                3 -> !task.isNote && task.dueAt != null && task.dueAt in todayStart..todayEnd
                4 -> !task.isNote && task.dueAt != null && task.dueAt in todayStart..next7End
                else -> true
            }
            if (!dueOk) return false
            val cleanTag = normalizeSmartListTag(smartList.tagContains)
            return cleanTag.isBlank() ||
                parsedTaskTags.any { it.equals(cleanTag, ignoreCase = true) } ||
                (!task.isNote && parsedSubtaskTags.any { it.equals(cleanTag, ignoreCase = true) })
        }

        fun escapeLikeQuery(raw: String): String =
            raw.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_")
    }
}

data class SearchResultBundle(
    val tasks: List<TaskEntity> = emptyList(),
    val matchedSubtasksByTaskId: Map<Long, List<SubtaskEntity>> = emptyMap(),
    val events: List<CalendarEventEntity> = emptyList(),
    val habits: List<HabitEntity> = emptyList(),
    val countdowns: List<CountdownEntity> = emptyList(),
    val courses: List<CourseEntity> = emptyList()
) {
    val totalCount: Int get() = tasks.size + events.size + habits.size + countdowns.size + courses.size
}

data class HiddenPurgedEntry(
    val kind: String,
    val kindLabel: String,
    val id: Long,
    val title: String,
    val purgedAt: Long
)
