package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks WHERE status != 4 ORDER BY isPinned DESC, pinnedAt DESC, dueAt ASC, updatedAt DESC")
    fun observeAllTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE status != 4")
    suspend fun getAllTasksOnce(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE status = 4 ORDER BY purgedAt DESC")
    fun observeHiddenPurgedTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE status = 4")
    suspend fun getHiddenPurgedTasksOnce(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getTaskById(id: Long): TaskEntity?

    @Query("SELECT * FROM tasks WHERE id IN (:ids)")
    suspend fun getTasksByIds(ids: Collection<Long>): List<TaskEntity>

    @Query("SELECT id FROM tasks WHERE status = 3")
    suspend fun getTrashedTaskIdsOnce(): List<Long>

    @Query("SELECT id FROM tasks WHERE status = 1 AND (recurrenceRule IS NULL OR recurrenceRule = '')")
    suspend fun getClearableCompletedTaskIdsOnce(): List<Long>

    @Query("SELECT * FROM tasks WHERE id = :id")
    fun observeTaskById(id: Long): Flow<TaskEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: TaskEntity): Long

    @Update
    suspend fun updateTask(task: TaskEntity)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteTaskById(id: Long)

    @Query("UPDATE tasks SET updatedAt = :now WHERE id = :taskId")
    suspend fun touchTaskUpdatedAt(taskId: Long, now: Long)

    @Query("DELETE FROM tasks WHERE status = 1 AND (recurrenceRule IS NULL OR recurrenceRule = '')")
    suspend fun clearNonRecurringCompletedTasks()

    @Query("SELECT COUNT(*) FROM tasks WHERE listId = :listId AND status IN (0, 1)")
    suspend fun countTasksInList(listId: Long): Int

    @Query("UPDATE tasks SET listId = NULL, sectionId = NULL, updatedAt = :now WHERE listId = :listId")
    suspend fun moveListTasksToInbox(listId: Long, now: Long)

    @Query("UPDATE tasks SET sectionId = NULL, updatedAt = :now WHERE sectionId = :sectionId")
    suspend fun clearSectionFromTasks(sectionId: Long, now: Long)

    @Query("UPDATE tasks SET kanbanColumnId = NULL, updatedAt = :now WHERE kanbanColumnId = :columnId")
    suspend fun clearKanbanColumnFromTasks(columnId: Long, now: Long)

    @Query("SELECT * FROM tasks WHERE status NOT IN (2, 3, 4) AND (title LIKE '%' || :query || '%' ESCAPE '\\' OR content LIKE '%' || :query || '%' ESCAPE '\\' OR tagsCsv LIKE '%' || :query || '%' ESCAPE '\\') ORDER BY updatedAt DESC LIMIT 100")
    suspend fun searchTasks(query: String): List<TaskEntity>

    // Permanent completed-task ledger
    @Query("SELECT * FROM completed_task_records ORDER BY completedAt DESC")
    fun observeCompletedTaskRecords(): Flow<List<CompletedTaskRecordEntity>>

    @Query("SELECT * FROM completed_task_records")
    suspend fun getAllCompletedTaskRecordsOnce(): List<CompletedTaskRecordEntity>

    @Query("SELECT * FROM completed_task_records WHERE taskId = :taskId LIMIT 1")
    suspend fun getCompletedTaskRecordById(taskId: Long): CompletedTaskRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCompletedTaskRecord(record: CompletedTaskRecordEntity)

    @Query("DELETE FROM completed_task_records WHERE taskId = :taskId")
    suspend fun deleteCompletedTaskRecord(taskId: Long)

    // Subtasks
    @Query("SELECT * FROM subtasks ORDER BY sortOrder ASC, id ASC")
    fun observeAllSubtasks(): Flow<List<SubtaskEntity>>

    @Query("SELECT * FROM subtasks WHERE taskId = :taskId ORDER BY sortOrder ASC, id ASC")
    fun observeSubtasks(taskId: Long): Flow<List<SubtaskEntity>>

    @Query("SELECT * FROM subtasks WHERE taskId = :taskId ORDER BY sortOrder ASC, id ASC")
    suspend fun getSubtasksOnce(taskId: Long): List<SubtaskEntity>

    @Query("SELECT * FROM subtasks WHERE taskId IN (:taskIds)")
    suspend fun getSubtasksByTaskIds(taskIds: Collection<Long>): List<SubtaskEntity>

    @Query("SELECT * FROM subtasks WHERE id = :id LIMIT 1")
    fun observeSubtaskById(id: Long): Flow<SubtaskEntity?>

    @Query("SELECT * FROM subtasks WHERE id = :id LIMIT 1")
    suspend fun getSubtaskById(id: Long): SubtaskEntity?

    @Query("SELECT * FROM subtasks")
    suspend fun getAllSubtasksOnce(): List<SubtaskEntity>

    @Query(
        """
        SELECT s.* FROM subtasks s
        INNER JOIN tasks t ON s.taskId = t.id
        WHERE t.status NOT IN (2, 3, 4)
          AND t.isNote = 0
          AND (s.title LIKE '%' || :query || '%' ESCAPE '\'
            OR s.content LIKE '%' || :query || '%' ESCAPE '\'
            OR s.tagsCsv LIKE '%' || :query || '%' ESCAPE '\')
        ORDER BY s.updatedAt DESC LIMIT 100
        """
    )
    suspend fun searchSubtasks(query: String): List<SubtaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubtask(subtask: SubtaskEntity): Long

    @Update
    suspend fun updateSubtask(subtask: SubtaskEntity)

    @Query("SELECT taskId FROM subtasks WHERE id = :id LIMIT 1")
    suspend fun getTaskIdForSubtask(id: Long): Long?

    @Query("DELETE FROM subtasks WHERE id = :id")
    suspend fun deleteSubtaskById(id: Long)

    @Query("DELETE FROM subtasks WHERE taskId = :taskId")
    suspend fun deleteSubtasksByTaskId(taskId: Long)

    @Query("UPDATE subtasks SET isDone = :done WHERE taskId = :taskId")
    suspend fun setAllSubtasksDone(taskId: Long, done: Boolean)

    // Reminders
    @Query("SELECT * FROM task_reminders")
    fun observeAllReminders(): Flow<List<TaskReminderEntity>>

    @Query("SELECT * FROM task_reminders")
    suspend fun getAllRemindersOnce(): List<TaskReminderEntity>

    @Query("SELECT * FROM task_reminders WHERE taskId = :taskId ORDER BY offsetMinutes ASC")
    fun observeRemindersForTask(taskId: Long): Flow<List<TaskReminderEntity>>

    @Query("SELECT * FROM task_reminders WHERE taskId = :taskId ORDER BY offsetMinutes ASC")
    suspend fun getRemindersForTaskOnce(taskId: Long): List<TaskReminderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReminder(reminder: TaskReminderEntity): Long

    @Query("SELECT taskId FROM task_reminders WHERE id = :id LIMIT 1")
    suspend fun getTaskIdForReminder(id: Long): Long?

    @Query("DELETE FROM task_reminders WHERE id = :id")
    suspend fun deleteReminderById(id: Long)

    @Query("DELETE FROM task_reminders WHERE taskId = :taskId")
    suspend fun deleteRemindersByTaskId(taskId: Long)

    // Attachments
    @Query("SELECT * FROM task_attachments WHERE taskId = :taskId ORDER BY createdAt ASC")
    fun observeAttachmentsForTask(taskId: Long): Flow<List<TaskAttachmentEntity>>

    @Query("SELECT * FROM task_attachments WHERE taskId = :taskId")
    suspend fun getAttachmentsForTaskOnce(taskId: Long): List<TaskAttachmentEntity>

    @Query("SELECT * FROM task_attachments WHERE taskId IN (:taskIds)")
    suspend fun getAttachmentsByTaskIds(taskIds: Collection<Long>): List<TaskAttachmentEntity>

    @Query("SELECT * FROM task_attachments")
    suspend fun getAllAttachmentsOnce(): List<TaskAttachmentEntity>

    @Query("SELECT * FROM task_attachments WHERE id = :id")
    suspend fun getAttachmentById(id: Long): TaskAttachmentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttachment(attachment: TaskAttachmentEntity): Long

    @Update
    suspend fun updateAttachment(attachment: TaskAttachmentEntity)

    @Query("DELETE FROM task_attachments WHERE id = :id")
    suspend fun deleteAttachmentById(id: Long)

    @Query("DELETE FROM task_attachments WHERE taskId = :taskId")
    suspend fun deleteAttachmentsByTaskId(taskId: Long)
}

@Dao
interface OrganizationDao {
    // Lists
    @Query("SELECT * FROM task_lists ORDER BY isDefault DESC, sortOrder ASC, id ASC")
    fun observeLists(): Flow<List<TaskListEntity>>

    @Query("SELECT * FROM task_lists ORDER BY isDefault DESC, sortOrder ASC, id ASC")
    suspend fun getListsOnce(): List<TaskListEntity>

    @Query("SELECT * FROM task_lists WHERE id = :id LIMIT 1")
    suspend fun getListById(id: Long): TaskListEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertList(list: TaskListEntity): Long

    @Update
    suspend fun updateList(list: TaskListEntity)

    @Query("DELETE FROM task_lists WHERE id = :id")
    suspend fun deleteListById(id: Long)

    // List Groups
    @Query("SELECT * FROM task_list_groups ORDER BY sortOrder ASC, id ASC")
    fun observeListGroups(): Flow<List<TaskListGroupEntity>>

    @Query("SELECT * FROM task_list_groups")
    suspend fun getListGroupsOnce(): List<TaskListGroupEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertListGroup(group: TaskListGroupEntity): Long

    @Update
    suspend fun updateListGroup(group: TaskListGroupEntity)

    @Query("UPDATE task_lists SET groupId = NULL WHERE groupId = :groupId")
    suspend fun clearGroupFromLists(groupId: Long)

    @Query("DELETE FROM task_list_groups WHERE id = :id")
    suspend fun deleteListGroupById(id: Long)

    // Sections
    @Query("SELECT * FROM task_sections ORDER BY sortOrder ASC, id ASC")
    fun observeAllSections(): Flow<List<TaskSectionEntity>>

    @Query("SELECT * FROM task_sections WHERE listId = :listId ORDER BY sortOrder ASC, id ASC")
    suspend fun getSectionsForListOnce(listId: Long): List<TaskSectionEntity>

    @Query("SELECT * FROM task_sections")
    suspend fun getAllSectionsOnce(): List<TaskSectionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSection(section: TaskSectionEntity): Long

    @Update
    suspend fun updateSection(section: TaskSectionEntity)

    @Query("DELETE FROM task_sections WHERE id = :id")
    suspend fun deleteSectionById(id: Long)

    @Query("DELETE FROM task_sections WHERE listId = :listId")
    suspend fun deleteSectionsByListId(listId: Long)

    // Tags
    @Query("SELECT * FROM tags ORDER BY id ASC")
    fun observeTags(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags")
    suspend fun getTagsOnce(): List<TagEntity>

    @Query("SELECT * FROM tags WHERE name = :name LIMIT 1")
    suspend fun getTagByName(name: String): TagEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTagIgnore(tag: TagEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTagReplace(tag: TagEntity): Long

    @Update
    suspend fun updateTag(tag: TagEntity)

    @Query("DELETE FROM tags WHERE id = :id")
    suspend fun deleteTagById(id: Long)

    // Smart Lists
    @Query("SELECT * FROM smart_lists ORDER BY createdAt ASC")
    fun observeSmartLists(): Flow<List<SmartListEntity>>

    @Query("SELECT * FROM smart_lists")
    suspend fun getSmartListsOnce(): List<SmartListEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSmartList(smartList: SmartListEntity): Long

    @Query("DELETE FROM smart_lists WHERE id = :id")
    suspend fun deleteSmartListById(id: Long)

    // Kanban Columns
    @Query("SELECT * FROM kanban_columns ORDER BY sortOrder ASC, id ASC")
    fun observeKanbanColumns(): Flow<List<KanbanColumnEntity>>

    @Query("SELECT * FROM kanban_columns")
    suspend fun getKanbanColumnsOnce(): List<KanbanColumnEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKanbanColumn(col: KanbanColumnEntity): Long

    @Update
    suspend fun updateKanbanColumn(col: KanbanColumnEntity)

    @Query("DELETE FROM kanban_columns WHERE id = :id")
    suspend fun deleteKanbanColumnById(id: Long)

    // Templates
    @Query("SELECT * FROM task_templates ORDER BY createdAt DESC")
    fun observeTemplates(): Flow<List<TaskTemplateEntity>>

    @Query("SELECT * FROM task_templates")
    suspend fun getTemplatesOnce(): List<TaskTemplateEntity>

    @Query("SELECT * FROM task_templates WHERE id = :id")
    suspend fun getTemplateById(id: Long): TaskTemplateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplate(template: TaskTemplateEntity): Long

    @Update
    suspend fun updateTemplate(template: TaskTemplateEntity)

    @Query("DELETE FROM task_templates WHERE id = :id")
    suspend fun deleteTemplateById(id: Long)

    @Query("UPDATE task_templates SET listId = NULL WHERE listId = :listId")
    suspend fun clearListFromTemplates(listId: Long)
}

@Dao
interface CalendarDao {
    @Query("SELECT * FROM calendar_events WHERE purgedAt IS NULL ORDER BY startTime ASC")
    fun observeAllEvents(): Flow<List<CalendarEventEntity>>

    @Query("SELECT * FROM calendar_events WHERE purgedAt IS NULL")
    suspend fun getAllEventsOnce(): List<CalendarEventEntity>

    @Query("SELECT * FROM calendar_events WHERE purgedAt IS NULL AND notes LIKE '%时间盒任务%'")
    suspend fun getTimeboxEventsOnce(): List<CalendarEventEntity>

    @Query("SELECT * FROM calendar_events WHERE notes LIKE '%时间盒任务%'")
    suspend fun getAllTimeboxEventsIncludingHiddenOnce(): List<CalendarEventEntity>

    @Query("SELECT * FROM calendar_events WHERE purgedAt IS NOT NULL ORDER BY purgedAt DESC")
    fun observeHiddenPurgedEvents(): Flow<List<CalendarEventEntity>>

    @Query("SELECT * FROM calendar_events WHERE purgedAt IS NOT NULL")
    suspend fun getHiddenPurgedEventsOnce(): List<CalendarEventEntity>

    @Query("SELECT * FROM calendar_events WHERE id = :id")
    suspend fun getEventById(id: Long): CalendarEventEntity?

    @Query("SELECT * FROM calendar_events WHERE systemEventId = :sysId LIMIT 1")
    suspend fun getEventBySystemId(sysId: Long): CalendarEventEntity?

    @Query("SELECT * FROM calendar_events WHERE icsUid = :uid AND isTrashed = 0 AND purgedAt IS NULL LIMIT 1")
    suspend fun getEventByIcsUid(uid: String): CalendarEventEntity?

    @Query("SELECT * FROM calendar_events WHERE isTrashed = 0 AND purgedAt IS NULL AND (title LIKE '%' || :query || '%' ESCAPE '\\' OR location LIKE '%' || :query || '%' ESCAPE '\\' OR notes LIKE '%' || :query || '%' ESCAPE '\\') ORDER BY startTime DESC LIMIT 50")
    suspend fun searchEvents(query: String): List<CalendarEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: CalendarEventEntity): Long

    @Update
    suspend fun updateEvent(event: CalendarEventEntity)

    @Query("UPDATE calendar_events SET lastSyncedAt = :lastSyncedAt WHERE id = :id AND updatedAt = :expectedUpdatedAt AND isTrashed = 0 AND purgedAt IS NULL")
    suspend fun updateEventSyncTimestampIfUnchanged(id: Long, lastSyncedAt: Long, expectedUpdatedAt: Long): Int

    @Query("UPDATE calendar_events SET systemEventId = NULL, systemCalendarId = NULL, lastSyncedAt = :lastSyncedAt WHERE id = :id AND systemEventId = :expectedSysId")
    suspend fun unlinkSystemEventIfMatching(id: Long, expectedSysId: Long, lastSyncedAt: Long): Int

    @Query("DELETE FROM calendar_events WHERE id = :id")
    suspend fun deleteEventById(id: Long)

    @Query("DELETE FROM calendar_events WHERE id IN (:ids)")
    suspend fun deleteEventsByIds(ids: List<Long>)

    @Query("SELECT * FROM calendar_events WHERE isTrashed = 1 AND purgedAt IS NULL")
    suspend fun getTrashedEventsOnce(): List<CalendarEventEntity>

    @Query("DELETE FROM calendar_events WHERE isTrashed = 1 AND purgedAt IS NULL")
    suspend fun deleteAllTrashedEvents()

    @Query("UPDATE calendar_events SET listId = NULL WHERE listId = :listId")
    suspend fun clearListFromEvents(listId: Long)

    // Busy blocks
    @Query("SELECT * FROM busy_blocks ORDER BY startTime ASC")
    fun observeAllBusyBlocks(): Flow<List<BusyBlockEntity>>

    @Query("SELECT * FROM busy_blocks")
    suspend fun getAllBusyBlocksOnce(): List<BusyBlockEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBusyBlock(block: BusyBlockEntity): Long

    @Query("DELETE FROM busy_blocks WHERE id = :id")
    suspend fun deleteBusyBlockById(id: Long)
}

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits WHERE purgedAt IS NULL ORDER BY sortOrder ASC, createdAt ASC")
    fun observeAllHabits(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits WHERE purgedAt IS NULL")
    suspend fun getAllHabitsOnce(): List<HabitEntity>

    @Query("SELECT * FROM habits WHERE purgedAt IS NOT NULL ORDER BY purgedAt DESC")
    fun observeHiddenPurgedHabits(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits WHERE purgedAt IS NOT NULL")
    suspend fun getHiddenPurgedHabitsOnce(): List<HabitEntity>

    @Query("SELECT * FROM habits WHERE id = :id")
    suspend fun getHabitById(id: Long): HabitEntity?

    @Query("SELECT * FROM habits WHERE id = :id")
    fun observeHabitById(id: Long): Flow<HabitEntity?>

    @Query("SELECT * FROM habits WHERE isArchived = 0 AND isTrashed = 0 AND purgedAt IS NULL AND name LIKE '%' || :query || '%' ESCAPE '\\' ORDER BY sortOrder ASC, createdAt ASC LIMIT 50")
    suspend fun searchActiveHabits(query: String): List<HabitEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHabit(habit: HabitEntity): Long

    @Update
    suspend fun updateHabit(habit: HabitEntity)

    @Query("DELETE FROM habits WHERE id = :id")
    suspend fun deleteHabitById(id: Long)

    @Query("SELECT * FROM habits WHERE isTrashed = 1 AND purgedAt IS NULL")
    suspend fun getTrashedHabitsOnce(): List<HabitEntity>

    @Query("DELETE FROM habits WHERE isTrashed = 1 AND purgedAt IS NULL")
    suspend fun deleteAllTrashedHabits()

    // Groups
    @Query("SELECT * FROM habit_groups ORDER BY sortOrder ASC, id ASC")
    fun observeHabitGroups(): Flow<List<HabitGroupEntity>>

    @Query("SELECT * FROM habit_groups")
    suspend fun getHabitGroupsOnce(): List<HabitGroupEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHabitGroup(group: HabitGroupEntity): Long

    @Update
    suspend fun updateHabitGroup(group: HabitGroupEntity)

    @Query("UPDATE habits SET groupId = :groupId WHERE id = :habitId")
    suspend fun updateHabitGroupId(habitId: Long, groupId: Long?)

    @Query("UPDATE habits SET groupId = NULL WHERE groupId = :groupId")
    suspend fun clearGroupFromHabits(groupId: Long)

    @Query("DELETE FROM habit_groups WHERE id = :id")
    suspend fun deleteHabitGroupById(id: Long)

    // Logs
    @Query("SELECT * FROM habit_logs")
    fun observeAllLogs(): Flow<List<HabitLogEntity>>

    @Query("SELECT * FROM habit_logs")
    suspend fun getAllLogsOnce(): List<HabitLogEntity>

    @Query("SELECT * FROM habit_logs WHERE habitId = :habitId")
    fun observeLogsForHabit(habitId: Long): Flow<List<HabitLogEntity>>

    @Query("SELECT * FROM habit_logs WHERE habitId = :habitId")
    suspend fun getLogsForHabitOnce(habitId: Long): List<HabitLogEntity>

    @Query("SELECT * FROM habit_logs WHERE habitId = :habitId AND dateIso = :dateIso LIMIT 1")
    suspend fun getLogForDate(habitId: Long, dateIso: String): HabitLogEntity?

    @Query("SELECT * FROM habit_logs WHERE dateIso = :dateIso")
    suspend fun getLogsForDateOnce(dateIso: String): List<HabitLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: HabitLogEntity): Long

    @Query("DELETE FROM habit_logs WHERE habitId = :habitId AND dateIso = :dateIso")
    suspend fun deleteLogForDate(habitId: Long, dateIso: String)

    @Query("DELETE FROM habit_logs WHERE habitId = :habitId")
    suspend fun deleteLogsByHabitId(habitId: Long)

    // Freezes
    @Query("SELECT * FROM habit_freezes")
    fun observeAllFreezes(): Flow<List<HabitFreezeEntity>>

    @Query("SELECT * FROM habit_freezes")
    suspend fun getAllFreezesOnce(): List<HabitFreezeEntity>

    @Query("SELECT * FROM habit_freezes WHERE habitId = :habitId")
    suspend fun getFreezesForHabitOnce(habitId: Long): List<HabitFreezeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFreeze(freeze: HabitFreezeEntity): Long

    @Query("DELETE FROM habit_freezes WHERE id = :id")
    suspend fun deleteFreezeById(id: Long)

    @Query("DELETE FROM habit_freezes WHERE habitId = :habitId")
    suspend fun deleteFreezesByHabitId(habitId: Long)
}

@Dao
interface UtilityDao {
    // Countdowns
    @Query("SELECT * FROM countdowns WHERE purgedAt IS NULL")
    fun observeAllCountdowns(): Flow<List<CountdownEntity>>

    @Query("SELECT * FROM countdowns WHERE purgedAt IS NULL")
    suspend fun getAllCountdownsOnce(): List<CountdownEntity>

    @Query("SELECT * FROM countdowns WHERE purgedAt IS NOT NULL ORDER BY purgedAt DESC")
    fun observeHiddenPurgedCountdowns(): Flow<List<CountdownEntity>>

    @Query("SELECT * FROM countdowns WHERE purgedAt IS NOT NULL")
    suspend fun getHiddenPurgedCountdownsOnce(): List<CountdownEntity>

    @Query("SELECT * FROM countdowns WHERE id = :id")
    suspend fun getCountdownById(id: Long): CountdownEntity?

    @Query("SELECT * FROM countdowns WHERE isTrashed = 0 AND purgedAt IS NULL AND name LIKE '%' || :query || '%' ESCAPE '\\' ORDER BY isPinned DESC, targetDateIso ASC LIMIT 50")
    suspend fun searchCountdowns(query: String): List<CountdownEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCountdown(item: CountdownEntity): Long

    @Update
    suspend fun updateCountdown(item: CountdownEntity)

    @Query("DELETE FROM countdowns WHERE id = :id")
    suspend fun deleteCountdownById(id: Long)

    @Query("DELETE FROM countdowns WHERE id IN (:ids)")
    suspend fun deleteCountdownsByIds(ids: List<Long>)

    @Query("SELECT * FROM countdowns WHERE isTrashed = 1 AND purgedAt IS NULL")
    suspend fun getTrashedCountdownsOnce(): List<CountdownEntity>

    @Query("DELETE FROM countdowns WHERE isTrashed = 1 AND purgedAt IS NULL")
    suspend fun deleteAllTrashedCountdowns()

    // Courses
    @Query("SELECT * FROM courses WHERE purgedAt IS NULL ORDER BY dayOfWeek ASC, startPeriod ASC")
    fun observeAllCourses(): Flow<List<CourseEntity>>

    @Query("SELECT * FROM courses WHERE purgedAt IS NULL ORDER BY dayOfWeek ASC, startPeriod ASC")
    suspend fun getAllCoursesOnce(): List<CourseEntity>

    @Query("SELECT * FROM courses WHERE purgedAt IS NOT NULL ORDER BY purgedAt DESC")
    fun observeHiddenPurgedCourses(): Flow<List<CourseEntity>>

    @Query("SELECT * FROM courses WHERE purgedAt IS NOT NULL")
    suspend fun getHiddenPurgedCoursesOnce(): List<CourseEntity>

    @Query("SELECT * FROM courses WHERE id = :id")
    suspend fun getCourseById(id: Long): CourseEntity?

    @Query("SELECT * FROM courses WHERE isTrashed = 0 AND purgedAt IS NULL AND (name LIKE '%' || :query || '%' ESCAPE '\\' OR teacher LIKE '%' || :query || '%' ESCAPE '\\' OR location LIKE '%' || :query || '%' ESCAPE '\\') ORDER BY dayOfWeek ASC, startPeriod ASC LIMIT 50")
    suspend fun searchCourses(query: String): List<CourseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCourse(course: CourseEntity): Long

    @Update
    suspend fun updateCourse(course: CourseEntity)

    @Query("DELETE FROM courses WHERE id = :id")
    suspend fun deleteCourseById(id: Long)

    @Query("DELETE FROM courses WHERE id IN (:ids)")
    suspend fun deleteCoursesByIds(ids: List<Long>)

    @Query("SELECT * FROM courses WHERE isTrashed = 1 AND purgedAt IS NULL")
    suspend fun getTrashedCoursesOnce(): List<CourseEntity>

    @Query("DELETE FROM courses WHERE isTrashed = 1 AND purgedAt IS NULL")
    suspend fun deleteAllTrashedCourses()

    // Period Times
    @Query("SELECT * FROM period_times ORDER BY period ASC")
    fun observePeriodTimes(): Flow<List<PeriodTimeEntity>>

    @Query("SELECT * FROM period_times ORDER BY period ASC")
    suspend fun getPeriodTimesOnce(): List<PeriodTimeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPeriodTime(pt: PeriodTimeEntity)

    // Focus Sessions
    @Query("SELECT * FROM focus_sessions ORDER BY finishedAt DESC")
    fun observeFocusSessions(): Flow<List<FocusSessionEntity>>

    @Query("SELECT * FROM focus_sessions")
    suspend fun getFocusSessionsOnce(): List<FocusSessionEntity>

    @Query("SELECT DISTINCT taskId FROM focus_sessions WHERE taskId IS NOT NULL")
    suspend fun getDistinctFocusSessionTaskIdsOnce(): List<Long>

    @Query("SELECT * FROM focus_sessions WHERE id = :id LIMIT 1")
    suspend fun getFocusSessionById(id: Long): FocusSessionEntity?

    @Query("SELECT * FROM focus_sessions WHERE mode = :mode AND startedAt = :startedAt AND finishedAt = :finishedAt AND completed = 1 LIMIT 1")
    suspend fun findCompletedFocusSession(mode: Int, startedAt: Long, finishedAt: Long): FocusSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFocusSession(session: FocusSessionEntity): Long

    @Update
    suspend fun updateFocusSession(session: FocusSessionEntity)

    @Query("DELETE FROM focus_sessions WHERE id = :id")
    suspend fun deleteFocusSessionById(id: Long)

    // Named Timers
    @Query("SELECT * FROM named_timers ORDER BY sortOrder ASC, id ASC")
    fun observeNamedTimers(): Flow<List<NamedTimerEntity>>

    @Query("SELECT * FROM named_timers")
    suspend fun getNamedTimersOnce(): List<NamedTimerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNamedTimer(timer: NamedTimerEntity): Long

    @Query("DELETE FROM named_timers WHERE id = :id")
    suspend fun deleteNamedTimerById(id: Long)

    // Notification Center (200 cap)
    @Query("SELECT * FROM notification_records ORDER BY timestamp DESC LIMIT 200")
    fun observeNotifications(): Flow<List<NotificationRecordEntity>>

    @Query("SELECT COUNT(*) FROM notification_records WHERE isRead = 0")
    fun observeUnreadNotificationCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotification(record: NotificationRecordEntity): Long

    @Query("UPDATE notification_records SET isRead = 1 WHERE id = :id")
    suspend fun markNotificationRead(id: Long)

    @Query("UPDATE notification_records SET isRead = 1 WHERE id IN (:ids)")
    suspend fun markNotificationsReadByIds(ids: Collection<Long>)

    @Query("UPDATE notification_records SET isRead = 1")
    suspend fun markAllNotificationsRead()

    @Query("DELETE FROM notification_records WHERE id = :id")
    suspend fun deleteNotificationById(id: Long)

    @Query("DELETE FROM notification_records WHERE id IN (:ids)")
    suspend fun deleteNotificationsByIds(ids: Collection<Long>)

    @Query("DELETE FROM notification_records")
    suspend fun clearAllNotifications()

    @Query("DELETE FROM notification_records WHERE id NOT IN (SELECT id FROM notification_records ORDER BY timestamp DESC LIMIT 200)")
    suspend fun trimNotificationsTo200()

    // Scheduled Alarms tracking (Fixes B-01)
    @Query("SELECT * FROM scheduled_alarms")
    suspend fun getAllScheduledAlarms(): List<ScheduledAlarmEntity>

    @Query("SELECT * FROM scheduled_alarms WHERE sourceType = :type AND sourceId = :id")
    suspend fun getAlarmsForSource(type: String, id: Long): List<ScheduledAlarmEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScheduledAlarm(alarm: ScheduledAlarmEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScheduledAlarms(alarms: List<ScheduledAlarmEntity>)

    @Query("DELETE FROM scheduled_alarms WHERE requestCode = :requestCode")
    suspend fun deleteScheduledAlarm(requestCode: Int)

    @Query("DELETE FROM scheduled_alarms WHERE requestCode IN (:requestCodes)")
    suspend fun deleteScheduledAlarmsByRequestCodes(requestCodes: List<Int>)

    @Query("DELETE FROM scheduled_alarms WHERE sourceType = :type AND sourceId = :id")
    suspend fun deleteAlarmsForSource(type: String, id: Long)

    @Query("DELETE FROM scheduled_alarms")
    suspend fun clearAllScheduledAlarms()

    // Search History (deduped, max 20)
    @Query("SELECT * FROM search_history ORDER BY searchedAt DESC LIMIT 20")
    fun observeSearchHistory(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSearchHistory(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE id NOT IN (SELECT id FROM search_history ORDER BY searchedAt DESC LIMIT 20)")
    suspend fun trimSearchHistoryTo20()

    @Query("DELETE FROM search_history WHERE id = :id")
    suspend fun deleteSearchHistoryById(id: Long)

    @Query("DELETE FROM search_history")
    suspend fun clearSearchHistory()

    // Achievement Locks (permanent unlock per confirmed spec)
    @Query("SELECT * FROM achievement_locks")
    fun observeAchievementLocks(): Flow<List<AchievementLockEntity>>

    @Query("SELECT * FROM achievement_locks")
    suspend fun getAchievementLocksOnce(): List<AchievementLockEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAchievementLock(lock: AchievementLockEntity)
}
