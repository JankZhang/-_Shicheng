package com.example.core

import androidx.compose.runtime.Immutable
import com.example.data.local.CompletedTaskRecordEntity
import com.example.data.local.SubtaskEntity
import com.example.data.local.TaskEntity
import com.example.data.local.TaskPriority
import com.example.data.local.TaskStatus
import org.json.JSONArray

/**
 * Signed ID encoding for Daily MIT targets so parent tasks (> 0) and subtasks (< 0)
 * coexist seamlessly in existing `dailyMitTaskIds` preferences and JSON backups.
 */
object MitTargetId {
    fun forTask(taskId: Long): Long = taskId
    fun forSubtask(subtaskId: Long): Long = -subtaskId
    fun isTask(rawId: Long): Boolean = rawId > 0L
    fun isSubtask(rawId: Long): Boolean = rawId < 0L
    fun taskIdOrNull(rawId: Long): Long? = if (rawId > 0L) rawId else null
    fun subtaskIdOrNull(rawId: Long): Long? = if (rawId < 0L) -rawId else null
}

@Immutable
data class TodayMitItem(
    val mitId: Long,
    val taskId: Long,
    val subtaskId: Long?,
    val title: String,
    val parentTitle: String?,
    val isDone: Boolean,
    val priority: Int,
    val dueAt: Long?,
    val isAllDay: Boolean
) {
    val isSubtask: Boolean get() = subtaskId != null
}

@Immutable
data class MitCompletedSnapshot(
    val taskId: Long,
    val title: String,
    val dateIso: String
)

/**
 * Unified permanent completion ledger helpers so trashing, hiding, or permanently deleting
 * completed tasks NEVER revokes earned Light Beans, Achievements, Streaks, Growth Rank,
 * Today Done List entries, Weekly Challenges, Discipline Contracts, or Stats.
 */
object CompletedTaskLedger {

    private const val RECURRING_RECORD_ID_MULTIPLIER = 100_000_000L
    private const val RECURRING_SUBTASK_RECORD_BASE = -1_000_000_000_000_000L

    /**
     * Generates a deterministic negative record ID for a recurring task completion on [date]
     * so each completed occurrence is preserved in `completed_task_records` without colliding
     * with positive task IDs or overwriting other dates' completions.
     */
    fun recurringOccurrenceRecordId(taskId: Long, date: DateYmd): Long {
        val yyyymmdd = date.year.toLong() * 10_000L + date.month.toLong() * 100L + date.day.toLong()
        return -(taskId.coerceAtLeast(1L) * RECURRING_RECORD_ID_MULTIPLIER + yyyymmdd)
    }

    fun isRecurringOccurrenceRecordId(recordId: Long): Boolean =
        recordId <= -RECURRING_RECORD_ID_MULTIPLIER && recordId > RECURRING_SUBTASK_RECORD_BASE

    fun decodeRecurringTaskId(recordId: Long): Long? {
        if (!isRecurringOccurrenceRecordId(recordId)) return null
        val id = (-recordId) / RECURRING_RECORD_ID_MULTIPLIER
        return id.takeIf { it > 0L }
    }

    /**
     * Generates a disjoint deterministic negative record ID for a recurring subtask completion on [date],
     * used exclusively for prerequisite satisfaction without inflating parent-task stats or Light Beans.
     */
    fun recurringSubtaskOccurrenceRecordId(subtaskId: Long, date: DateYmd): Long {
        val yyyymmdd = date.year.toLong() * 10_000L + date.month.toLong() * 100L + date.day.toLong()
        return RECURRING_SUBTASK_RECORD_BASE - (subtaskId.coerceAtLeast(1L) * RECURRING_RECORD_ID_MULTIPLIER + yyyymmdd)
    }

    fun isRecurringSubtaskOccurrenceRecordId(recordId: Long): Boolean =
        recordId <= RECURRING_SUBTASK_RECORD_BASE

    fun decodeRecurringSubtaskId(recordId: Long): Long? {
        if (!isRecurringSubtaskOccurrenceRecordId(recordId)) return null
        val id = (RECURRING_SUBTASK_RECORD_BASE - recordId) / RECURRING_RECORD_ID_MULTIPLIER
        return id.takeIf { it > 0L }
    }

    /**
     * Resolves signed Daily MIT target IDs (positive = parent task, negative = subtask)
     * into ordered live [TodayMitItem] entries, excluding trashed/archived/purged parent tasks.
     * Passing [doneSnapshotIds] ensures recurring MIT tasks/subtasks completed today still show as done
     * even after advancing to the next occurrence.
     */
    fun resolveMitItems(
        mitIds: List<Long>,
        tasksById: Map<Long, TaskEntity>,
        subtasksById: Map<Long, SubtaskEntity>,
        doneSnapshotIds: Set<Long> = emptySet()
    ): List<TodayMitItem> = mitIds.mapNotNull { rawId ->
        when {
            rawId > 0L -> {
                val task = tasksById[rawId] ?: return@mapNotNull null
                if (task.isNote || task.status == TaskStatus.TRASHED || task.status == TaskStatus.ARCHIVED || task.status == TaskStatus.PURGED_HIDDEN) {
                    return@mapNotNull null
                }
                TodayMitItem(
                    mitId = rawId,
                    taskId = task.id,
                    subtaskId = null,
                    title = task.title.ifBlank { "(无标题)" },
                    parentTitle = null,
                    isDone = task.status == TaskStatus.DONE || rawId in doneSnapshotIds,
                    priority = task.effectivePriority(),
                    dueAt = task.dueAt,
                    isAllDay = task.isAllDay
                )
            }
            rawId < 0L -> {
                val subId = -rawId
                val sub = subtasksById[subId] ?: return@mapNotNull null
                val parent = tasksById[sub.taskId] ?: return@mapNotNull null
                if (parent.isNote || parent.status == TaskStatus.TRASHED || parent.status == TaskStatus.ARCHIVED || parent.status == TaskStatus.PURGED_HIDDEN) {
                    return@mapNotNull null
                }
                val subEffectivePriority = sub.effectivePriority()
                TodayMitItem(
                    mitId = rawId,
                    taskId = parent.id,
                    subtaskId = sub.id,
                    title = sub.title.ifBlank { "(无标题子任务)" },
                    parentTitle = parent.title.ifBlank { "(无标题)" },
                    isDone = sub.isDone || parent.status == TaskStatus.DONE || rawId in doneSnapshotIds,
                    priority = if (subEffectivePriority != TaskPriority.NONE) subEffectivePriority else parent.effectivePriority(),
                    dueAt = sub.dueAt ?: parent.dueAt,
                    isAllDay = if (sub.dueAt != null) sub.isAllDay else parent.isAllDay
                )
            }
            else -> null
        }
    }

    /**
     * Merges live [tasks] (including DONE, ARCHIVED, and TRASHED tasks that still have [TaskEntity.completedAt] != null)
     * with physically-purged [records] from `completed_task_records`, deduplicated by `taskId`.
     *
     * If a live task is explicitly toggled back to TODO (`completedAt == null`), it is removed so
     * users cannot farm rewards by checking/unchecking a task repeatedly.
     */
    fun mergeCompletedTasks(
        tasks: List<TaskEntity>,
        records: List<CompletedTaskRecordEntity> = emptyList()
    ): List<TaskEntity> {
        val byId = LinkedHashMap<Long, TaskEntity>(records.size + tasks.size)
        records.forEach { rec ->
            if (isRecurringSubtaskOccurrenceRecordId(rec.taskId)) return@forEach
            byId[rec.taskId] = TaskEntity(
                id = rec.taskId,
                title = rec.title,
                isNote = false,
                status = TaskStatus.DONE,
                tagsCsv = rec.tagsCsv,
                createdAt = rec.createdAt,
                updatedAt = rec.completedAt,
                completedAt = rec.completedAt
            )
        }
        tasks.forEach { t ->
            if (t.isNote) return@forEach
            if (t.completedAt != null) {
                byId[t.id] = t.copy(status = TaskStatus.DONE)
            } else if (t.status == TaskStatus.TODO) {
                byId.remove(t.id)
            }
        }
        return byId.values.toList()
    }

    fun parseMitDoneSnapshots(json: String, todayIso: String): List<MitCompletedSnapshot> {
        if (json.isBlank() || json == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val d = o.optString("dateIso")
                    val id = o.optLong("taskId", 0L)
                    if (d == todayIso && id != 0L) {
                        add(
                            MitCompletedSnapshot(
                                taskId = id,
                                title = o.optString("title", "(无标题)"),
                                dateIso = d
                            )
                        )
                    }
                }
            }.distinctBy { it.taskId }.take(3)
        }.getOrDefault(emptyList())
    }
}
