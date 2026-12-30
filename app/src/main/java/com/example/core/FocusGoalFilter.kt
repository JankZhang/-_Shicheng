package com.example.core

import androidx.compose.runtime.Immutable
import com.example.data.local.FocusSessionEntity
import com.example.data.local.SubtaskEntity
import com.example.data.local.TaskEntity

@Immutable
data class TodayFocusGoalBreakdown(
    val goalMinutes: Int,
    val totalMinutes: Int,
    val excludedMinutes: Int,
    val excludedSessionCount: Int
)

/**
 * Evaluates whether a recorded [FocusSessionEntity] should be excluded from
 * daily focus goal statistics (e.g. meals, showering, housework) while remaining
 * fully preserved in focus history records and heatmaps.
 */
object FocusGoalFilter {
    const val EFFECTIVE_FOCUS_MIN_SECONDS = 60
    const val DEEP_FOCUS_MIN_SECONDS = 300
    private const val SUBTASK_FOCUS_ID_OFFSET = 100_000L

    /** Encodes a positive subtask ID into a negative ID that never collides with TaskEntity IDs or the -1L unbound sentinel. */
    fun encodeSubtaskFocusId(subtaskId: Long): Long = -(subtaskId + SUBTASK_FOCUS_ID_OFFSET)

    fun isEncodedSubtaskFocusId(id: Long?): Boolean = id != null && id <= -SUBTASK_FOCUS_ID_OFFSET

    fun decodeSubtaskId(encodedId: Long?): Long? =
        if (isEncodedSubtaskFocusId(encodedId)) -(encodedId!!) - SUBTASK_FOCUS_ID_OFFSET else null

    val SUGGESTED_KEYWORDS: List<String> = listOf(
        "吃饭", "洗澡", "家务", "通勤", "午休", "运动", "娱乐"
    )

    fun matchingExcludedKeyword(
        title: String?,
        tagsCsv: String?,
        excludedKeywords: Set<String>
    ): String? {
        if (excludedKeywords.isEmpty()) return null
        val t = title.orEmpty()
        val tags = tagsCsv.orEmpty()
        if (t.isBlank() && tags.isBlank()) return null
        return excludedKeywords.firstOrNull { raw ->
            val kw = raw.trim()
            kw.isNotEmpty() && (t.contains(kw, ignoreCase = true) || tags.contains(kw, ignoreCase = true))
        }
    }

    fun isTaskExcludedFromDailyGoal(
        taskId: Long?,
        title: String?,
        tagsCsv: String?,
        excludedTaskIds: Set<Long>,
        excludedKeywords: Set<String>
    ): Boolean {
        if (taskId != null && taskId in excludedTaskIds) return true
        return matchingExcludedKeyword(title, tagsCsv, excludedKeywords) != null
    }

    /**
     * Checks whether a subtask should be excluded from daily focus goal, inheriting
     * explicit exclusion and excluded keywords from its parent task as well as its own attributes.
     */
    fun isSubtaskExcludedFromDailyGoal(
        subtask: SubtaskEntity,
        parentTask: TaskEntity?,
        excludedTaskIds: Set<Long>,
        excludedKeywords: Set<String>
    ): Boolean {
        val encodedId = encodeSubtaskFocusId(subtask.id)
        if (subtask.excludeFromFocusGoal || encodedId in excludedTaskIds) return true
        if (subtask.taskId in excludedTaskIds) return true
        if (matchingExcludedKeyword(subtask.title, subtask.tagsCsv, excludedKeywords) != null) return true
        if (parentTask != null && matchingExcludedKeyword(parentTask.title, parentTask.tagsCsv, excludedKeywords) != null) {
            return true
        }
        return false
    }

    fun isExcludedFromDailyGoal(
        session: FocusSessionEntity,
        excludedTaskIds: Set<Long>,
        excludedKeywords: Set<String>,
        tasksById: Map<Long, TaskEntity> = emptyMap(),
        subtasksById: Map<Long, SubtaskEntity> = emptyMap(),
        completedRecordsById: Map<Long, com.example.data.local.CompletedTaskRecordEntity> = emptyMap()
    ): Boolean {
        val tid = session.taskId
        if (tid != null && tid in excludedTaskIds) return true
        val sub = decodeSubtaskId(tid)?.let { subtasksById[it] }
        if (sub != null) {
            if (sub.excludeFromFocusGoal) return true
            if (sub.taskId in excludedTaskIds) return true
        }
        if (excludedKeywords.isEmpty()) return false
        val task = if (sub != null) tasksById[sub.taskId] else tid?.let { tasksById[it] }
        val archivedRecord = if (sub == null && task == null && tid != null) completedRecordsById[tid] else null
        val snapshotTitle = session.taskTitleSnapshot?.takeIf { it.isNotBlank() }
        if (matchingExcludedKeyword(snapshotTitle, sub?.tagsCsv ?: task?.tagsCsv ?: archivedRecord?.tagsCsv, excludedKeywords) != null) {
            return true
        }
        if (sub != null && matchingExcludedKeyword(sub.title, sub.tagsCsv, excludedKeywords) != null) {
            return true
        }
        if (task != null && matchingExcludedKeyword(task.title, task.tagsCsv, excludedKeywords) != null) {
            return true
        }
        if (archivedRecord != null && matchingExcludedKeyword(archivedRecord.title, archivedRecord.tagsCsv, excludedKeywords) != null) {
            return true
        }
        return false
    }

    fun computeDayGoalBreakdown(
        sessions: List<FocusSessionEntity>,
        date: DateYmd,
        excludedTaskIds: Set<Long>,
        excludedKeywords: Set<String>,
        tasksById: Map<Long, TaskEntity> = emptyMap(),
        subtasksById: Map<Long, SubtaskEntity> = emptyMap(),
        completedRecordsById: Map<Long, com.example.data.local.CompletedTaskRecordEntity> = emptyMap()
    ): TodayFocusGoalBreakdown {
        val startMs = date.toStartOfDayMillis()
        val endMs = date.toEndOfDayMillis()
        val daySessions = sessions.filter {
            it.completed && it.effectiveSeconds >= EFFECTIVE_FOCUS_MIN_SECONDS && it.finishedAt in startMs..endMs
        }
        var goalSecs = 0
        var excludedSecs = 0
        var excludedCount = 0
        daySessions.forEach { s ->
            val secs = s.effectiveSeconds.coerceAtLeast(0)
            if (isExcludedFromDailyGoal(s, excludedTaskIds, excludedKeywords, tasksById, subtasksById, completedRecordsById)) {
                excludedSecs += secs
                excludedCount++
            } else {
                goalSecs += secs
            }
        }
        val totalSecs = goalSecs + excludedSecs
        return TodayFocusGoalBreakdown(
            goalMinutes = goalSecs / 60,
            totalMinutes = totalSecs / 60,
            excludedMinutes = excludedSecs / 60,
            excludedSessionCount = excludedCount
        )
    }
}
