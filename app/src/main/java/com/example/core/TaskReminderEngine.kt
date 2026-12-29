package com.example.core

import com.example.data.local.TaskEntity
import com.example.data.local.TaskReminderEntity

/**
 * Pure reminder parsing, formatting, and trigger calculation engine for tasks.
 *
 * Supported TaskReminderEntity encodings (zero DB schema migration):
 * 1. Relative offset (`offsetMinutes >= 0`, `absoluteTimeHm == null`): fires N minutes before dueAt.
 * 2. Custom date-time (`offsetMinutes == OFFSET_CUSTOM_DATETIME`, `absoluteTimeHm == "yyyy-MM-dd HH:mm"`
 *    or legacy `"HH:mm"`): fires at the exact chosen date & time (works with or without a due date; multiple allowed).
 * 3. Daily before due date (`offsetMinutes == OFFSET_DAILY_BEFORE_DUE`, `absoluteTimeHm == "HH:mm"`):
 *    fires every day at HH:mm from active start up through the task's due date (multiple daily times allowed).
 */
object TaskReminderEngine {
    const val OFFSET_CUSTOM_DATETIME = -1
    const val OFFSET_DAILY_BEFORE_DUE = -2

    fun encodeDateTime(millis: Long): String {
        val d = DateTimeUtil.fromMillis(millis)
        val t = DateTimeUtil.timeFromMillis(millis)
        return "${d.toIsoString()} ${t.toHmString()}"
    }

    fun parseDateTimeMillis(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.trim().split(" ")
        if (parts.size != 2) return null
        val d = DateYmd.parse(parts[0]) ?: return null
        val t = TimeHm.parse(parts[1]) ?: return null
        return d.toMillisAt(t.hour, t.minute)
    }

    fun isDailyBeforeDue(r: TaskReminderEntity): Boolean {
        return r.offsetMinutes == OFFSET_DAILY_BEFORE_DUE && TimeHm.parse(r.absoluteTimeHm.orEmpty()) != null
    }

    fun isCustomDateTime(r: TaskReminderEntity): Boolean {
        return r.offsetMinutes == OFFSET_CUSTOM_DATETIME && !r.absoluteTimeHm.isNullOrBlank()
    }

    fun isRelative(r: TaskReminderEntity): Boolean {
        return r.offsetMinutes >= 0 && r.absoluteTimeHm.isNullOrBlank()
    }

    /**
     * Returns true for reminder types that require a dueAt date to fire
     * (relative offsets, daily-before-due reminders, and legacy time-only "HH:mm" reminders).
     */
    fun dependsOnDueDate(r: TaskReminderEntity): Boolean {
        if (isRelative(r) || isDailyBeforeDue(r)) return true
        return isCustomDateTime(r) && parseDateTimeMillis(r.absoluteTimeHm) == null
    }

    fun createCustomDateTime(millis: Long, taskId: Long = 0L): TaskReminderEntity {
        return TaskReminderEntity(
            taskId = taskId,
            offsetMinutes = OFFSET_CUSTOM_DATETIME,
            absoluteTimeHm = encodeDateTime(millis)
        )
    }

    fun createDailyBeforeDue(time: TimeHm, taskId: Long = 0L): TaskReminderEntity {
        return TaskReminderEntity(
            taskId = taskId,
            offsetMinutes = OFFSET_DAILY_BEFORE_DUE,
            absoluteTimeHm = time.toHmString()
        )
    }

    fun formatLabel(r: TaskReminderEntity, today: DateYmd = DateTimeUtil.today()): String {
        if (isDailyBeforeDue(r)) {
            return "截止前每天 ${r.absoluteTimeHm}"
        }
        if (isCustomDateTime(r)) {
            val raw = r.absoluteTimeHm.orEmpty().trim()
            val millis = parseDateTimeMillis(raw)
            if (millis != null) {
                val d = DateTimeUtil.fromMillis(millis)
                val hm = DateTimeUtil.timeFromMillis(millis).toHmString()
                return if (d.year == today.year) "${d.toMmDd()} $hm" else "${d.toIsoString()} $hm"
            }
            return "当天 $raw"
        }
        return when (r.offsetMinutes) {
            0 -> "准时"
            5 -> "提前5分"
            15 -> "提前15分"
            30 -> "提前30分"
            60 -> "提前1小时"
            1440 -> "提前1天"
            else -> "提前${r.offsetMinutes}分"
        }
    }

    fun formatCustomDateTimeFull(r: TaskReminderEntity): String {
        val raw = r.absoluteTimeHm.orEmpty().trim()
        val millis = parseDateTimeMillis(raw)
        if (millis != null) {
            val d = DateTimeUtil.fromMillis(millis)
            val hm = DateTimeUtil.timeFromMillis(millis).toHmString()
            return "${d.toIsoString()} $hm"
        }
        return "当天 $raw"
    }

    fun sortKey(r: TaskReminderEntity): Long {
        val raw = r.absoluteTimeHm.orEmpty().trim()
        return parseDateTimeMillis(raw)
            ?: TimeHm.parse(raw)?.totalMinutes()?.toLong()
            ?: Long.MAX_VALUE
    }

    /**
     * Computes all strictly future trigger timestamps in milliseconds falling within
     * [(nowMillis + 1s) .. windowEndMillis] so a just-fired reminder is never re-scheduled.
     */
    fun computeTriggerTimes(
        task: TaskEntity,
        reminder: TaskReminderEntity,
        nowMillis: Long,
        windowEndMillis: Long
    ): List<Long> {
        val minTrigger = nowMillis + 1_000L

        // 1. Daily reminder before due date
        if (isDailyBeforeDue(reminder)) {
            val dueAt = task.dueAt ?: return emptyList()
            val hm = TimeHm.parse(reminder.absoluteTimeHm.orEmpty()) ?: return emptyList()
            val dueDate = DateTimeUtil.fromMillis(dueAt)
            val today = DateTimeUtil.fromMillis(nowMillis)
            val windowEndDate = DateTimeUtil.fromMillis(windowEndMillis)
            val activeStart = minOf(DateTimeUtil.fromMillis(task.createdAt), dueDate)
            val startDay = maxOf(today, activeStart)
            val endDay = minOf(dueDate, windowEndDate)
            if (startDay > endDay) return emptyList()

            val triggers = mutableListOf<Long>()
            var dayEpoch = startDay.toEpochDay()
            val endEpoch = endDay.toEpochDay()
            while (dayEpoch <= endEpoch) {
                val d = DateTimeUtil.fromEpochDay(dayEpoch)
                val trig = d.toMillisAt(hm.hour, hm.minute)
                // On a non-all-day due date, don't fire after the exact due deadline
                val pastDueTime = !task.isAllDay && d == dueDate && trig > dueAt
                if (!pastDueTime && trig in minTrigger..windowEndMillis) {
                    triggers.add(trig)
                }
                dayEpoch++
            }
            return triggers
        }

        // 2. Custom specific date-time reminder (or legacy HH:mm on due day)
        if (isCustomDateTime(reminder)) {
            val fullMillis = parseDateTimeMillis(reminder.absoluteTimeHm)
            if (fullMillis != null) {
                return if (fullMillis in minTrigger..windowEndMillis) listOf(fullMillis) else emptyList()
            }
            val hm = TimeHm.parse(reminder.absoluteTimeHm.orEmpty()) ?: return emptyList()
            val dueAt = task.dueAt ?: return emptyList()
            val trig = DateTimeUtil.fromMillis(dueAt).toMillisAt(hm.hour, hm.minute)
            return if (trig in minTrigger..windowEndMillis) listOf(trig) else emptyList()
        }

        // 3. Relative offset before dueAt
        val dueAt = task.dueAt ?: return emptyList()
        val baseTrigger = if (task.isAllDay) {
            DateTimeUtil.fromMillis(dueAt).toMillisAt(9, 0)
        } else {
            dueAt
        }
        val trig = baseTrigger - reminder.offsetMinutes * 60_000L
        return if (trig in minTrigger..windowEndMillis) listOf(trig) else emptyList()
    }

    /**
     * Serializes a list of [TaskReminderEntity] into a compact pipe-separated string for [SubtaskEntity.remindersCsv].
     */
    fun encodeRemindersCsv(reminders: List<TaskReminderEntity>): String {
        return reminders.mapNotNull { r ->
            when {
                isDailyBeforeDue(r) -> "daily:${r.absoluteTimeHm.orEmpty().trim()}"
                isCustomDateTime(r) -> "dt:${r.absoluteTimeHm.orEmpty().trim()}"
                isRelative(r) -> "rel:${r.offsetMinutes}"
                else -> null
            }
        }.distinct().joinToString("|")
    }

    /**
     * Decodes [SubtaskEntity.remindersCsv] (falling back to legacy [legacyReminderHm] if CSV is empty).
     */
    fun decodeRemindersCsv(
        csv: String,
        legacyReminderHm: String? = null,
        taskId: Long = 0L
    ): List<TaskReminderEntity> {
        val parsed = csv.split("|")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { token ->
                when {
                    token.startsWith("rel:") -> {
                        val off = token.removePrefix("rel:").toIntOrNull() ?: return@mapNotNull null
                        TaskReminderEntity(taskId = taskId, offsetMinutes = off)
                    }
                    token.startsWith("daily:") -> {
                        val hm = token.removePrefix("daily:").trim()
                        if (TimeHm.parse(hm) == null) return@mapNotNull null
                        TaskReminderEntity(taskId = taskId, offsetMinutes = OFFSET_DAILY_BEFORE_DUE, absoluteTimeHm = hm)
                    }
                    token.startsWith("dt:") -> {
                        val raw = token.removePrefix("dt:").trim()
                        if (raw.isEmpty()) return@mapNotNull null
                        TaskReminderEntity(taskId = taskId, offsetMinutes = OFFSET_CUSTOM_DATETIME, absoluteTimeHm = raw)
                    }
                    else -> null
                }
            }
        if (parsed.isNotEmpty()) return parsed
        val legacy = legacyReminderHm?.trim()?.takeIf { TimeHm.parse(it) != null } ?: return emptyList()
        return listOf(
            TaskReminderEntity(
                taskId = taskId,
                offsetMinutes = OFFSET_CUSTOM_DATETIME,
                absoluteTimeHm = legacy
            )
        )
    }

    /**
     * Computes trigger timestamps for a subtask reminder using the subtask's own due date
     * (or parent task's due date as fallback).
     */
    fun computeSubtaskTriggerTimes(
        subtask: com.example.data.local.SubtaskEntity,
        parentDueAt: Long?,
        reminder: TaskReminderEntity,
        nowMillis: Long,
        windowEndMillis: Long,
        parentIsAllDay: Boolean = true
    ): List<Long> {
        val syntheticTask = TaskEntity(
            id = subtask.taskId,
            title = subtask.title,
            dueAt = subtask.dueAt ?: parentDueAt,
            isAllDay = if (subtask.dueAt != null) subtask.isAllDay else parentIsAllDay,
            createdAt = if (subtask.createdAt > 0L) subtask.createdAt else nowMillis
        )
        return computeTriggerTimes(syntheticTask, reminder, nowMillis, windowEndMillis)
    }
}
