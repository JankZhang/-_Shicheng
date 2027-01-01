package com.example.core

import com.example.data.local.TaskEntity
import com.example.data.local.TaskSortOrder
import com.example.data.local.TaskStatus

/**
 * Shared scheduling, continuous due-date visibility, and sorting engine for tasks and notes.
 *
 * Visibility rule:
 * A TODO task with a due date D remains continuously visible from its active start date
 * min(createdDate, D) through D (inclusive) — so before day D it is always shown rather than
 * only appearing on day D itself. Overdue TODO tasks (D < today) remain visible on today as well.
 */
object TaskScheduleEngine {

    fun activeStartDate(task: TaskEntity): DateYmd {
        val dueAt = task.dueAt ?: return DateTimeUtil.fromMillis(task.createdAt)
        val dueDate = DateTimeUtil.fromMillis(dueAt)
        val createdDate = DateTimeUtil.fromMillis(task.createdAt)
        return minOf(createdDate, dueDate)
    }

    /**
     * Whether a TODO task with a due date should appear on [date] in calendar / agenda views.
     */
    fun isVisibleOnDate(task: TaskEntity, date: DateYmd, today: DateYmd = DateTimeUtil.today()): Boolean {
        if (task.status != TaskStatus.TODO) return false
        val dueAt = task.dueAt ?: return false
        val dueDate = DateTimeUtil.fromMillis(dueAt)
        val startDate = minOf(DateTimeUtil.fromMillis(task.createdAt), dueDate)
        if (date in startDate..dueDate) return true
        // Keep overdue uncompleted tasks visible on today so they are not silently lost
        if (dueDate < today && date == today) return true
        return false
    }

    /**
     * Whether a task belongs to the "今天" active deadline view (overdue, due today, or before its deadline).
     */
    fun isActiveOnOrBeforeDeadline(task: TaskEntity, @Suppress("UNUSED_PARAMETER") referenceDate: DateYmd): Boolean {
        return task.status == TaskStatus.TODO && task.dueAt != null
    }

    /**
     * Whether a task is active on a future target date (e.g. tomorrow): still before or on its deadline.
     */
    fun isActiveOnTargetFutureDate(task: TaskEntity, targetDate: DateYmd): Boolean {
        if (task.status != TaskStatus.TODO) return false
        val dueAt = task.dueAt ?: return false
        val dueDate = DateTimeUtil.fromMillis(dueAt)
        return dueDate >= targetDate
    }

    /**
     * Single-day placement rule for Calendar views (Month / Week / Day / Agenda):
     * Unlike the Tasks list (which surfaces active tasks before their due date every day),
     * Calendar views show each active due-dated TODO task ONLY ONCE on [today] so it never
     * duplicates across multiple calendar cells, while dynamically updating its subtitle based
     * on what day [today] is relative to the deadline.
     */
    fun calendarDisplayDate(
        task: TaskEntity,
        today: DateYmd = DateTimeUtil.today()
    ): DateYmd? {
        if (task.status != TaskStatus.TODO || task.isNote) return null
        if (task.dueAt == null) return null
        return today
    }

    /**
     * Groups active due-dated TODO tasks for Calendar views within [windowStart]..[windowEnd].
     * Each task appears at most once (on [today]), avoiding daily duplication across calendar views.
     */
    fun groupTasksForCalendarRange(
        tasks: List<TaskEntity>,
        windowStart: DateYmd,
        windowEnd: DateYmd,
        today: DateYmd = DateTimeUtil.today()
    ): Map<DateYmd, List<TaskEntity>> {
        if (windowEnd < windowStart) return emptyMap()
        val map = LinkedHashMap<DateYmd, MutableList<TaskEntity>>()

        for (task in tasks) {
            val displayDate = calendarDisplayDate(task, today) ?: continue
            if (displayDate in windowStart..windowEnd) {
                map.getOrPut(displayDate) { mutableListOf() }.add(task)
            }
        }

        map.values.forEach { it.sortWith(PER_DAY_COMPARATOR) }
        return map
    }

    /**
     * Expands TODO tasks with due dates across every date in [windowStart]..[windowEnd]
     * where each task is continuously visible up through its due date.
     */
    fun expandTasksByDateInRange(
        tasks: List<TaskEntity>,
        windowStart: DateYmd,
        windowEnd: DateYmd,
        today: DateYmd = DateTimeUtil.today()
    ): Map<DateYmd, List<TaskEntity>> {
        if (windowEnd < windowStart) return emptyMap()
        val map = LinkedHashMap<DateYmd, MutableList<TaskEntity>>()
        val startEpoch = windowStart.toEpochDay()
        val endEpoch = windowEnd.toEpochDay()
        val todayEpoch = today.toEpochDay()

        for (task in tasks) {
            if (task.status != TaskStatus.TODO) continue
            val dueAt = task.dueAt ?: continue
            val dueDate = DateTimeUtil.fromMillis(dueAt)
            val createdDate = DateTimeUtil.fromMillis(task.createdAt)
            val activeStart = minOf(createdDate, dueDate)

            val spanStart = maxOf(activeStart.toEpochDay(), startEpoch)
            val spanEnd = minOf(dueDate.toEpochDay(), endEpoch)
            if (spanStart <= spanEnd) {
                var dayEpoch = spanStart
                while (dayEpoch <= spanEnd) {
                    val d = DateTimeUtil.fromEpochDay(dayEpoch)
                    map.getOrPut(d) { mutableListOf() }.add(task)
                    dayEpoch++
                }
            }
            // If overdue and today falls inside the window, also surface on today
            if (dueDate < today && todayEpoch in startEpoch..endEpoch) {
                val list = map.getOrPut(today) { mutableListOf() }
                if (list.none { it.id == task.id }) {
                    list.add(task)
                }
            }
        }

        map.values.forEach { it.sortWith(PER_DAY_COMPARATOR) }
        return map
    }

    fun isTaskOverdue(
        task: TaskEntity,
        today: DateYmd = DateTimeUtil.today(),
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (task.status != TaskStatus.TODO) return false
        val dueAt = task.dueAt ?: return false
        return if (task.isAllDay) {
            DateTimeUtil.fromMillis(dueAt) < today
        } else {
            dueAt < nowMillis
        }
    }

    private fun formatDueWithDate(dueDate: DateYmd, timeHm: String?): String {
        val base = dueDate.toMmDd()
        return if (timeHm != null) "$base $timeHm" else base
    }

    /**
     * Formats contextual due-date status for task cards relative to [today].
     */
    fun formatTaskDueBadge(
        task: TaskEntity,
        today: DateYmd = DateTimeUtil.today(),
        nowMillis: Long = System.currentTimeMillis()
    ): String? {
        val dueAt = task.dueAt ?: return null
        val dueDate = DateTimeUtil.fromMillis(dueAt)
        val timeHm = if (task.isAllDay) null else DateTimeUtil.timeFromMillis(dueAt).toHmString()
        val formatted = formatDueWithDate(dueDate, timeHm)
        if (task.status != TaskStatus.TODO) return formatted

        val daysLeft = DateTimeUtil.daysBetween(today, dueDate)
        val overdue = if (task.isAllDay) dueDate < today else dueAt < nowMillis
        return when {
            overdue && daysLeft < 0 -> "已逾期 ${-daysLeft}天 · $formatted"
            overdue -> "已逾期 · $formatted"
            daysLeft == 0 -> {
                if (timeHm == null) "今天截止"
                else "今天 $timeHm 截止"
            }
            daysLeft == 1 -> {
                if (timeHm == null) "明天截止 · 剩1天"
                else "明天 $timeHm 截止 · 剩1天"
            }
            else -> "$formatted 截止 · 剩${daysLeft}天"
        }
    }

    /**
     * Formats intelligent, day-aware due-date info for calendar day/week/month/agenda rows
     * based on what day [displayDate]/[today] is relative to the task's deadline.
     */
    fun formatCalendarTaskSubtitle(
        task: TaskEntity,
        displayDate: DateYmd,
        today: DateYmd = DateTimeUtil.today(),
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val dueAt = task.dueAt ?: return "待办任务"
        val dueDate = DateTimeUtil.fromMillis(dueAt)
        val timeHm = if (task.isAllDay) null else DateTimeUtil.timeFromMillis(dueAt).toHmString()
        val formatted = formatDueWithDate(dueDate, timeHm)
        val daysToDue = DateTimeUtil.daysBetween(displayDate, dueDate)
        val overdueNow = displayDate == today && task.status == TaskStatus.TODO &&
            (if (task.isAllDay) dueDate < today else dueAt < nowMillis)
        return when {
            daysToDue < 0 -> "已逾期 ${-daysToDue}天 · 原定 $formatted"
            overdueNow && daysToDue == 0 -> "今日已逾期 · 原定 ${timeHm ?: formatted}"
            daysToDue == 0 && dueDate < today -> "已逾期 · 原定 $formatted"
            daysToDue == 0 -> {
                if (timeHm != null) "今日截止 · $timeHm" else "今日截止 · $formatted"
            }
            daysToDue == 1 -> {
                if (timeHm != null) "进行中 · 明天 $timeHm 截止（剩1天）"
                else "进行中 · 明天截止（$formatted）"
            }
            daysToDue == 2 -> {
                if (timeHm != null) "进行中 · 后天 $timeHm 截止（剩2天）"
                else "进行中 · 后天截止（$formatted）"
            }
            else -> "进行中 · $formatted 截止（剩${daysToDue}天）"
        }
    }

    private val PER_DAY_COMPARATOR: Comparator<TaskEntity> = compareBy(
        { !it.isPinned },
        { it.dueAt ?: Long.MAX_VALUE },
        { -it.effectivePriority() },
        { -it.id }
    )

    private val BASE_TASK_COMPARATOR: Comparator<TaskEntity> = compareBy(
        { it.status == TaskStatus.DONE },
        { !it.isPinned },
        { if (it.isPinned) -it.pinnedAt else 0L }
    )

    private val SORT_DUE_LATEST_FIRST: Comparator<TaskEntity> = BASE_TASK_COMPARATOR
        .then(compareBy<TaskEntity>({ it.dueAt == null }, { -(it.dueAt ?: Long.MIN_VALUE) }))
        .thenByDescending { it.id }
    private val SORT_DUE_EARLIEST_FIRST: Comparator<TaskEntity> = BASE_TASK_COMPARATOR
        .then(compareBy<TaskEntity>({ it.dueAt == null }, { it.dueAt ?: Long.MAX_VALUE }))
        .thenByDescending { it.id }
    private val SORT_PRIORITY_ASC: Comparator<TaskEntity> = BASE_TASK_COMPARATOR
        .then(compareBy<TaskEntity>({ it.effectivePriority() }, { it.dueAt ?: Long.MAX_VALUE }))
        .thenByDescending { it.id }
    private val SORT_PRIORITY_DESC: Comparator<TaskEntity> = BASE_TASK_COMPARATOR
        .then(compareByDescending<TaskEntity> { it.effectivePriority() }.thenBy { it.dueAt ?: Long.MAX_VALUE })
        .thenByDescending { it.id }
    private val SORT_CREATED_ASC: Comparator<TaskEntity> = BASE_TASK_COMPARATOR
        .then(compareBy<TaskEntity> { it.createdAt })
        .thenByDescending { it.id }
    private val SORT_CREATED_DESC: Comparator<TaskEntity> = BASE_TASK_COMPARATOR
        .then(compareByDescending<TaskEntity> { it.createdAt })
        .thenByDescending { it.id }
    private val SORT_UPDATED_ASC: Comparator<TaskEntity> = BASE_TASK_COMPARATOR
        .then(compareBy<TaskEntity> { it.updatedAt })
        .thenByDescending { it.id }
    private val SORT_UPDATED_DESC: Comparator<TaskEntity> = BASE_TASK_COMPARATOR
        .then(compareByDescending<TaskEntity> { it.updatedAt })
        .thenByDescending { it.id }
    private val SORT_MANUAL: Comparator<TaskEntity> = BASE_TASK_COMPARATOR
        .then(compareBy<TaskEntity> { it.manualOrder })
        .thenByDescending { it.id }

    /**
     * Deterministic task & note sorting supporting creation time, latest edit time,
     * due date, priority, and manual order, with ascending/descending toggle.
     */
    fun sortTasks(
        tasks: List<TaskEntity>,
        sortOrder: TaskSortOrder,
        ascending: Boolean = false
    ): List<TaskEntity> {
        val comparator = when (sortOrder) {
            TaskSortOrder.DUE_DATE -> if (ascending) SORT_DUE_LATEST_FIRST else SORT_DUE_EARLIEST_FIRST
            TaskSortOrder.PRIORITY -> if (ascending) SORT_PRIORITY_ASC else SORT_PRIORITY_DESC
            TaskSortOrder.CREATED_AT -> if (ascending) SORT_CREATED_ASC else SORT_CREATED_DESC
            TaskSortOrder.UPDATED_AT -> if (ascending) SORT_UPDATED_ASC else SORT_UPDATED_DESC
            TaskSortOrder.MANUAL -> SORT_MANUAL
        }
        return tasks.sortedWith(comparator)
    }

    /**
     * Classifies a due-dated TODO task into a clear urgency bucket relative to [today].
     * Preserves continuous visibility before deadline while letting smart views ("今天 / 明天 / 7天")
     * separate urgent deadlines from far-future active tasks.
     */
    fun classifyDueBucket(
        task: TaskEntity,
        today: DateYmd = DateTimeUtil.today(),
        nowMillis: Long = System.currentTimeMillis()
    ): TaskDueBucket {
        val dueAt = task.dueAt ?: return TaskDueBucket.UPCOMING_LATER
        if (isTaskOverdue(task, today, nowMillis)) return TaskDueBucket.OVERDUE
        val dueDate = DateTimeUtil.fromMillis(dueAt)
        val daysLeft = DateTimeUtil.daysBetween(today, dueDate)
        return when {
            daysLeft <= 0 -> TaskDueBucket.DUE_TODAY
            daysLeft == 1 -> TaskDueBucket.DUE_TOMORROW
            daysLeft <= 6 -> TaskDueBucket.DUE_WITHIN_7_DAYS
            else -> TaskDueBucket.UPCOMING_LATER
        }
    }

    /**
     * Groups already-sorted tasks into ordered visual buckets for smart views while preserving
     * the user's chosen sort order within each bucket.
     */
    fun groupTasksForSmartView(
        sortedTasks: List<TaskEntity>,
        smartFilterName: String,
        today: DateYmd = DateTimeUtil.today(),
        nowMillis: Long = System.currentTimeMillis()
    ): List<TaskDueBucketGroup> {
        if (sortedTasks.isEmpty()) return emptyList()
        return when (smartFilterName) {
            "TODAY" -> {
                val buckets = LinkedHashMap<TaskDueBucket, MutableList<TaskEntity>>()
                sortedTasks.forEach { t ->
                    val raw = classifyDueBucket(t, today, nowMillis)
                    val displayBucket = if (raw == TaskDueBucket.DUE_TOMORROW) TaskDueBucket.DUE_WITHIN_7_DAYS else raw
                    buckets.getOrPut(displayBucket) { mutableListOf() }.add(t)
                }
                listOf(
                    TaskDueBucket.OVERDUE,
                    TaskDueBucket.DUE_TODAY,
                    TaskDueBucket.DUE_WITHIN_7_DAYS,
                    TaskDueBucket.UPCOMING_LATER
                ).mapNotNull { b ->
                    buckets[b]?.takeIf { it.isNotEmpty() }?.let { TaskDueBucketGroup(b, it) }
                }
            }
            "TOMORROW" -> {
                val tomorrowDue = mutableListOf<TaskEntity>()
                val laterActive = mutableListOf<TaskEntity>()
                val tomorrowDate = today.plusDays(1)
                sortedTasks.forEach { t ->
                    val dueDate = t.dueAt?.let { DateTimeUtil.fromMillis(it) }
                    if (dueDate == tomorrowDate) tomorrowDue.add(t) else laterActive.add(t)
                }
                buildList {
                    if (tomorrowDue.isNotEmpty()) add(TaskDueBucketGroup(TaskDueBucket.DUE_TOMORROW, tomorrowDue))
                    if (laterActive.isNotEmpty()) add(TaskDueBucketGroup(TaskDueBucket.UPCOMING_LATER, laterActive))
                }
            }
            "NEXT_7_DAYS" -> {
                val overdue = mutableListOf<TaskEntity>()
                val within7 = mutableListOf<TaskEntity>()
                val later = mutableListOf<TaskEntity>()
                sortedTasks.forEach { t ->
                    when (classifyDueBucket(t, today, nowMillis)) {
                        TaskDueBucket.OVERDUE -> overdue.add(t)
                        TaskDueBucket.DUE_TODAY,
                        TaskDueBucket.DUE_TOMORROW,
                        TaskDueBucket.DUE_WITHIN_7_DAYS -> within7.add(t)
                        TaskDueBucket.UPCOMING_LATER -> later.add(t)
                    }
                }
                buildList {
                    if (overdue.isNotEmpty()) add(TaskDueBucketGroup(TaskDueBucket.OVERDUE, overdue))
                    if (within7.isNotEmpty()) add(TaskDueBucketGroup(TaskDueBucket.DUE_WITHIN_7_DAYS, within7))
                    if (later.isNotEmpty()) add(TaskDueBucketGroup(TaskDueBucket.UPCOMING_LATER, later))
                }
            }
            else -> emptyList()
        }
    }

    /**
     * Computes target due timestamp and postpone semantics for swipe POSTPONE_TOMORROW:
     * - Undated or due <= today -> moves to tomorrow (only counts as a deferral when previously dated).
     * - Already due tomorrow or later -> shifts forward by +1 day (never pulls a future task earlier).
     */
    fun computeSwipePostponePlan(
        currentDueAt: Long?,
        currentIsAllDay: Boolean,
        today: DateYmd
    ): SwipePostponePlan {
        val tomorrow = today.plusDays(1)
        val prevDueDate = currentDueAt?.let { DateTimeUtil.fromMillis(it) }
        val targetDate = if (prevDueDate != null && prevDueDate >= tomorrow) {
            prevDueDate.plusDays(1)
        } else {
            tomorrow
        }
        val targetDueAtMillis = if (currentDueAt != null && !currentIsAllDay) {
            val hm = DateTimeUtil.timeFromMillis(currentDueAt)
            targetDate.toMillisAt(hm.hour, hm.minute)
        } else {
            targetDate.toMillisAt(9, 0)
        }
        val targetIsAllDay = if (currentDueAt == null) true else currentIsAllDay
        val isDeferral = prevDueDate != null && targetDate > prevDueDate
        return SwipePostponePlan(
            targetDate = targetDate,
            targetDueAtMillis = targetDueAtMillis,
            targetIsAllDay = targetIsAllDay,
            isDeferral = isDeferral,
            isTomorrow = targetDate == tomorrow
        )
    }
}

data class SwipePostponePlan(
    val targetDate: DateYmd,
    val targetDueAtMillis: Long,
    val targetIsAllDay: Boolean,
    val isDeferral: Boolean,
    val isTomorrow: Boolean
)

enum class TaskDueBucket(val label: String, val subtitle: String) {
    OVERDUE("已逾期", "建议优先处理"),
    DUE_TODAY("今日截止", "今天内需完成"),
    DUE_TOMORROW("明日截止", "明天到期"),
    DUE_WITHIN_7_DAYS("未来 7 天内到期", "近期推进"),
    UPCOMING_LATER("提前进行中", "7 天后截止，提前跟进")
}

data class TaskDueBucketGroup(
    val bucket: TaskDueBucket,
    val tasks: List<TaskEntity>
)
