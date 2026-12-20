package com.example.core

import com.example.data.local.CalendarEventEntity

/**
 * Single source of truth for identifying and formatting Calendar events created
 * by timeboxing a Task onto the Day View timeline.
 */
object TimeboxEventUtil {
    private val NOTE_REGEX = Regex("""时间盒任务\s*#(\d+)""")

    fun isTaskTimeboxEvent(event: CalendarEventEntity): Boolean =
        NOTE_REGEX.containsMatchIn(event.notes)

    fun extractLinkedTaskId(event: CalendarEventEntity): Long? =
        NOTE_REGEX.find(event.notes)?.groupValues?.getOrNull(1)?.toLongOrNull()

    fun formatTitle(taskTitle: String): String =
        "🎯 ${taskTitle.ifBlank { "专注任务" }}"

    fun formatNotes(taskId: Long): String =
        "时间盒任务 #$taskId"
}
