package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object TaskStatus {
    const val TODO = 0
    const val DONE = 1
    const val ARCHIVED = 2
    const val TRASHED = 3
    /** Cleared from Recycle Bin and hidden for user-configured retention days before physical deletion. */
    const val PURGED_HIDDEN = 4
}

object TaskPriority {
    const val NONE = 0
    const val LOW = 1
    const val MEDIUM = 2
    const val HIGH = 3

    fun label(value: Int): String = when (value) {
        LOW -> "低"
        MEDIUM -> "中"
        HIGH -> "高"
        else -> "无"
    }
}

object TaskQuadrant {
    const val UNASSIGNED = 0
    const val URGENT_IMPORTANT = 1
    const val IMPORTANT = 2
    const val URGENT = 3
    const val NORMAL = 4

    fun label(value: Int): String = when (value) {
        URGENT_IMPORTANT -> "重要紧急"
        IMPORTANT -> "重要"
        URGENT -> "紧急"
        NORMAL -> "普通"
        else -> "未分"
    }

    /**
     * Unified Priority <-> Four Quadrant mapping:
     * 重要紧急 = 高 (HIGH), 重要 = 中 (MEDIUM), 紧急 = 低 (LOW), 普通/未分 = 无 (NONE).
     */
    fun toPriority(quadrant: Int): Int = when (quadrant) {
        URGENT_IMPORTANT -> TaskPriority.HIGH
        IMPORTANT -> TaskPriority.MEDIUM
        URGENT -> TaskPriority.LOW
        else -> TaskPriority.NONE
    }

    fun fromPriority(priority: Int): Int = when (priority) {
        TaskPriority.HIGH -> URGENT_IMPORTANT
        TaskPriority.MEDIUM -> IMPORTANT
        TaskPriority.LOW -> URGENT
        else -> UNASSIGNED
    }
}

object AttachmentType {
    const val IMAGE = 0
    const val FILE = 1
    const val AUDIO = 2
}

object NotificationCategory {
    const val REMINDER = 0
    const val SYSTEM = 1
    const val ACHIEVEMENT = 2
}

@Entity(tableName = "task_list_groups")
data class TaskListGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val sortOrder: Int = 0
)

@Entity(
    tableName = "task_lists",
    indices = [Index("groupId"), Index("isDefault")]
)
data class TaskListEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val groupId: Long? = null,
    val sortOrder: Int = 0,
    val isDefault: Boolean = false
)

@Entity(
    tableName = "task_sections",
    indices = [Index("listId")]
)
data class TaskSectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val listId: Long,
    val name: String,
    val sortOrder: Int = 0
)

@Entity(
    tableName = "tasks",
    indices = [
        Index("status"),
        Index("dueAt"),
        Index("listId"),
        Index("sectionId"),
        Index("updatedAt"),
        Index("quadrant"),
        Index("kanbanColumnId")
    ]
)
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String = "",
    val isNote: Boolean = false,
    val status: Int = TaskStatus.TODO,
    val listId: Long? = null, // null = Inbox (收集箱)
    val sectionId: Long? = null,
    val dueAt: Long? = null,
    val isAllDay: Boolean = false,
    val priority: Int = TaskPriority.NONE,
    val progress: Int = 0,
    val quadrant: Int = TaskQuadrant.UNASSIGNED,
    val isPinned: Boolean = false,
    val pinnedAt: Long = 0L,
    val kanbanColumnId: Long? = null,
    val manualOrder: Double = 0.0,
    val recurrenceRule: String? = null,
    val recurrenceAnchorDate: String? = null, // yyyy-MM-dd
    val exceptionDatesCsv: String = "",
    val tagsCsv: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val purgedAt: Long? = null
) {
    fun effectiveQuadrant(): Int =
        if (quadrant != TaskQuadrant.UNASSIGNED) quadrant else TaskQuadrant.fromPriority(priority)

    fun effectivePriority(): Int =
        if (quadrant != TaskQuadrant.UNASSIGNED) TaskQuadrant.toPriority(quadrant) else priority
}

@Entity(
    tableName = "subtasks",
    indices = [Index("taskId")]
)
data class SubtaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val title: String,
    val content: String = "",
    val isDone: Boolean = false,
    val dueAt: Long? = null,
    val isAllDay: Boolean = true,
    val priority: Int = TaskPriority.NONE,
    val progress: Int = 0,
    val quadrant: Int = TaskQuadrant.UNASSIGNED,
    val recurrenceRule: String? = null,
    val recurrenceAnchorDate: String? = null, // yyyy-MM-dd
    val reminderTimeHm: String? = null, // Legacy single HH:mm
    val remindersCsv: String = "", // Multi-reminder encoding matching TaskReminderEngine
    val tagsCsv: String = "",
    val excludeFromFocusGoal: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun effectiveQuadrant(): Int =
        if (quadrant != TaskQuadrant.UNASSIGNED) quadrant else TaskQuadrant.fromPriority(priority)

    fun effectivePriority(): Int =
        if (quadrant != TaskQuadrant.UNASSIGNED) TaskQuadrant.toPriority(quadrant) else priority
}

@Entity(
    tableName = "tags",
    indices = [Index(value = ["name"], unique = true)]
)
data class TagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val colorArgb: Long
)

@Entity(
    tableName = "task_reminders",
    indices = [Index("taskId")]
)
data class TaskReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    /**
     * >= 0: Offset in minutes before dueAt (0 = on time, 5, 15, 30, 60, 1440)
     * -1: Custom absolute date-time ("yyyy-MM-dd HH:mm", or legacy "HH:mm")
     * -2: Daily reminder before due date ("HH:mm")
     */
    val offsetMinutes: Int = 0,
    /** "yyyy-MM-dd HH:mm" when offsetMinutes == -1, or "HH:mm" when offsetMinutes == -2 */
    val absoluteTimeHm: String? = null
)

@Entity(
    tableName = "task_attachments",
    indices = [Index("taskId")]
)
data class TaskAttachmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val type: Int,
    val displayName: String,
    val filePath: String,
    val sizeBytes: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "smart_lists")
data class SmartListEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** 0 = all, 1 = todo, 2 = done */
    val statusFilter: Int = 1,
    /** 0 = any, 1 = low+, 2 = medium+, 3 = high only */
    val minPriority: Int = 0,
    /** 0 = any, 1 = has due, 2 = overdue, 3 = due today, 4 = within 7 days */
    val dueFilter: Int = 0,
    val tagContains: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "kanban_columns")
data class KanbanColumnEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val sortOrder: Int = 0
)

@Entity(tableName = "task_templates")
data class TaskTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val title: String,
    val content: String = "",
    val listId: Long? = null,
    val priority: Int = TaskPriority.NONE,
    val tagsCsv: String = "",
    val quadrant: Int = TaskQuadrant.UNASSIGNED,
    val isAllDay: Boolean = false,
    val hasDueTime: Boolean = true,
    val defaultTimeHm: String? = null, // HH:mm
    val recurrenceRule: String? = null,
    val subtasksJson: String = "[]",
    val remindersJson: String = "[]",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "calendar_events",
    indices = [Index("startTime"), Index("systemEventId"), Index("icsUid")]
)
data class CalendarEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val startTime: Long,
    val endTime: Long,
    val isAllDay: Boolean = false,
    val location: String = "",
    val notes: String = "",
    val recurrenceRule: String? = null,
    val exceptionDatesCsv: String = "",
    val reminderOffsetsCsv: String = "", // comma-separated minutes: "0,15"
    /** Comma-separated custom date-time reminders ("yyyy-MM-dd HH:mm") */
    val customRemindersCsv: String = "",
    val colorArgb: Long? = null,
    val listId: Long? = null,
    val systemEventId: Long? = null,
    val systemCalendarId: Long? = null,
    val icsUid: String? = null,
    val lastSyncedAt: Long = 0L,
    val isTrashed: Boolean = false,
    val trashedAt: Long? = null,
    val purgedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "busy_blocks",
    indices = [Index("startTime")]
)
data class BusyBlockEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateIso: String, // yyyy-MM-dd
    val startTime: Long,
    val endTime: Long,
    val note: String = ""
)

@Entity(tableName = "habit_groups")
data class HabitGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val sortOrder: Int = 0
)

@Entity(
    tableName = "habits",
    indices = [Index("isArchived"), Index("groupId")]
)
data class HabitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val icon: String = "✅",
    val colorArgb: Long = 0xFF1B6EF3L,
    val isNumeric: Boolean = false,
    val targetValue: Int = 1,
    val stepValue: Int = 1,
    val unit: String = "",
    /** Empty = everyday; otherwise comma-separated ISO weekdays 1..7 */
    val repeatDaysCsv: String = "",
    val groupId: Long? = null,
    val reminderTimeHm: String? = null,
    val goalDays: Int? = null, // null / 7 / 21 / 30 / 66 / 100
    val cycleStartDateIso: String? = null,
    val completedCycles: Int = 0,
    val isArchived: Boolean = false,
    val archivedAt: Long? = null,
    val isTrashed: Boolean = false,
    val trashedAt: Long? = null,
    val purgedAt: Long? = null,
    val isPinned: Boolean = false,
    val sortOrder: Int = 0,
    val createdDateIso: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "habit_logs",
    indices = [Index("habitId"), Index(value = ["habitId", "dateIso"], unique = true)]
)
data class HabitLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val habitId: Long,
    val dateIso: String, // yyyy-MM-dd
    val value: Int = 1,
    val isSkipped: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "habit_freezes",
    indices = [Index("habitId")]
)
data class HabitFreezeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val habitId: Long,
    val startDateIso: String, // yyyy-MM-dd
    val endDateIso: String? = null // null = indefinite until manually unfrozen
)

object CountdownMilestoneMode {
    const val NONE = 0
    const val ANNIVERSARY = 1
    const val AGE = 2
}

@Entity(tableName = "countdowns")
data class CountdownEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val icon: String = "📅",
    val targetDateIso: String, // yyyy-MM-dd
    val isLunar: Boolean = false,
    val lunarMonth: Int = 1,
    val lunarDay: Int = 1,
    val repeatYearly: Boolean = true,
    val remindAt9Am: Boolean = false,
    /** Comma-separated days-before offsets at 09:00, e.g. "0,1,3,7" (0 = on the day) */
    val reminderDaysBeforeCsv: String = "",
    /** Legacy compatibility flag; kept synced with milestoneMode != NONE */
    val showAge: Boolean = false,
    /** 0 = 不显示, 1 = 周年, 2 = 年龄 */
    val milestoneMode: Int = CountdownMilestoneMode.NONE,
    /** Optional user-defined count for the anchored upcoming occurrence */
    val customMilestoneCount: Int? = null,
    /** Occurrence year (lunar year when isLunar, else solar year) corresponding to customMilestoneCount */
    val customMilestoneAnchorYear: Int? = null,
    val note: String = "",
    /** 0..8: 色卡/日历/渐变/极简/进度环/进度条/深色/柔和/复古 */
    val cardStyle: Int = 0,
    val colorArgb: Long = 0xFF1B6EF3L,
    val isPinned: Boolean = false,
    val isTrashed: Boolean = false,
    val trashedAt: Long? = null,
    val purgedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "courses",
    indices = [Index("dayOfWeek")]
)
data class CourseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val teacher: String = "",
    val location: String = "",
    val dayOfWeek: Int = 1, // 1..7
    val startPeriod: Int = 1, // 1..12
    val endPeriod: Int = 1,
    val startWeek: Int = 1, // 1..30
    val endWeek: Int = 16,
    /** 0 = weekly, 1 = odd weeks, 2 = even weeks, 3 = custom irregular weeks */
    val weekType: Int = 0,
    /** Comma-separated sorted active week numbers (1..30). Empty falls back to startWeek..endWeek + weekType. */
    val customWeeksCsv: String = "",
    /** Shared group identifier allowing linked course sessions to have different names. Empty falls back to same-name grouping. */
    val groupKey: String = "",
    val colorArgb: Long = 0xFF1B6EF3L,
    /** -1 = no reminder, 0 = on time, 5, 15, 30 */
    val reminderMinutes: Int = -1,
    val isTrashed: Boolean = false,
    val trashedAt: Long? = null,
    val purgedAt: Long? = null
)

@Entity(tableName = "period_times")
data class PeriodTimeEntity(
    @PrimaryKey val period: Int, // 1..12
    val startHm: String,
    val endHm: String
)

@Entity(
    tableName = "focus_sessions",
    indices = [Index("finishedAt")]
)
data class FocusSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 0 = pomodoro, 1 = stopwatch, 2 = countdown */
    val mode: Int = 0,
    val taskId: Long? = null,
    val taskTitleSnapshot: String? = null,
    val startedAt: Long,
    val finishedAt: Long,
    val effectiveSeconds: Int,
    val completed: Boolean = true
)

@Entity(tableName = "named_timers")
data class NamedTimerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val durationMinutes: Int,
    val sortOrder: Int = 0
)

@Entity(
    tableName = "notification_records",
    indices = [Index("timestamp"), Index("isRead")]
)
data class NotificationRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: Int = NotificationCategory.REMINDER,
    val title: String,
    val body: String,
    val route: String? = null,
    val entityId: Long? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val isRead: Boolean = false
)

@Entity(
    tableName = "scheduled_alarms",
    indices = [Index("sourceType", "sourceId")]
)
data class ScheduledAlarmEntity(
    @PrimaryKey val requestCode: Int,
    /** "task", "subtask", "event", "habit", "countdown", "course", "digest" */
    val sourceType: String,
    val sourceId: Long,
    val triggerAtMillis: Long,
    val notificationId: Int,
    val retryCount: Int = 0,
    val channelId: String = "",
    val title: String = "",
    val body: String = "",
    val route: String = ""
)

@Entity(
    tableName = "search_history",
    indices = [Index(value = ["keyword"], unique = true)]
)
data class SearchHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val keyword: String,
    val searchedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "achievement_locks")
data class AchievementLockEntity(
    @PrimaryKey val badgeKey: String,
    val unlockedAt: Long
)

/**
 * Permanent completion ledger preserving earned Light Beans, Achievements, Streaks,
 * Growth Rank, Today Done List, and Stats even after completed tasks are trashed or deleted.
 */
@Entity(
    tableName = "completed_task_records",
    indices = [Index("completedAt")]
)
data class CompletedTaskRecordEntity(
    @PrimaryKey val taskId: Long,
    val title: String,
    val tagsCsv: String = "",
    val createdAt: Long = 0L,
    val completedAt: Long
)
