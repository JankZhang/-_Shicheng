package com.example.core

import com.example.data.local.CalendarEventEntity

/**
 * Single source of truth for identifying and formatting Calendar events created
 * by timeboxing a Task onto the Day View timeline.
 */
object TimeboxEventUtil {
    private const val MARKER_PREFIX = "时间盒任务"
    private val NOTE_REGEX = Regex("""时间盒任务\s*#(\d+)""")

    fun isTaskTimeboxEvent(event: CalendarEventEntity): Boolean {
        val notes = event.notes
        if (notes.length < MARKER_PREFIX.length || !notes.contains(MARKER_PREFIX)) return false
        return NOTE_REGEX.containsMatchIn(notes)
    }

    fun extractLinkedTaskId(event: CalendarEventEntity): Long? {
        val notes = event.notes
        if (notes.length < MARKER_PREFIX.length || !notes.contains(MARKER_PREFIX)) return null
        return NOTE_REGEX.find(notes)?.groupValues?.getOrNull(1)?.toLongOrNull()
    }

    fun formatTitle(taskTitle: String): String =
        "🎯 ${taskTitle.ifBlank { "专注任务" }}"

    fun formatNotes(taskId: Long): String =
        "时间盒任务 #$taskId"
}
