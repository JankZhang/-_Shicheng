package com.example.widgets

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import android.os.SystemClock
import com.example.R
import com.example.ShichengApp
import com.example.core.*
import com.example.data.local.*
import kotlinx.coroutines.runBlocking
import java.util.concurrent.ConcurrentHashMap

internal data class WidgetListRowModel(
    val stableId: Long,
    val actionGlyph: String,
    val actionColor: Int,
    val actionIntent: Intent,
    val bodyText: CharSequence,
    val bodyColor: Int,
    val bodyIntent: Intent,
    val metaText: String?,
    val metaColor: Int
)

internal data class WidgetListSnapshot(
    val totalCount: Int,
    val shownCount: Int,
    val subtitleHint: String? = null,
    val rows: List<WidgetListRowModel>,
    val filteredTotalCount: Int = totalCount
)

/**
 * Per-refresh lazy cache so each Room table is queried at most once across all desktop widgets
 * (and only when at least one active widget actually needs that table).
 */
internal class WidgetDataSnapshot(
    private val app: ShichengApp,
    val pref: AppPreferences
) {
    private var tasksCache: List<TaskEntity>? = null
    private var subtasksCache: List<SubtaskEntity>? = null
    private var completedRecordsCache: List<CompletedTaskRecordEntity>? = null
    private var eventsCache: List<CalendarEventEntity>? = null
    private var habitsCache: List<HabitEntity>? = null
    private var habitLogsCache: List<HabitLogEntity>? = null
    private var habitFreezesCache: List<HabitFreezeEntity>? = null
    private var countdownsCache: List<CountdownEntity>? = null
    private var coursesCache: List<CourseEntity>? = null
    private var periodTimesCache: List<PeriodTimeEntity>? = null
    private var focusSessionsCache: List<FocusSessionEntity>? = null
    private var achievementLocksCache: List<AchievementLockEntity>? = null

    suspend fun getTasks(): List<TaskEntity> =
        tasksCache ?: app.container.db.taskDao().getAllTasksOnce().also { tasksCache = it }

    suspend fun getSubtasks(): List<SubtaskEntity> =
        subtasksCache ?: app.container.db.taskDao().getAllSubtasksOnce().also { subtasksCache = it }

    suspend fun getCompletedRecords(): List<CompletedTaskRecordEntity> =
        completedRecordsCache ?: app.container.db.taskDao().getAllCompletedTaskRecordsOnce().also { completedRecordsCache = it }

    suspend fun getEvents(): List<CalendarEventEntity> =
        eventsCache ?: app.container.db.calendarDao().getAllEventsOnce().also { eventsCache = it }

    suspend fun getHabits(): List<HabitEntity> =
        habitsCache ?: app.container.db.habitDao().getAllHabitsOnce().also { habitsCache = it }

    suspend fun getHabitLogs(): List<HabitLogEntity> =
        habitLogsCache ?: app.container.db.habitDao().getAllLogsOnce().also { habitLogsCache = it }

    suspend fun getHabitFreezes(): List<HabitFreezeEntity> =
        habitFreezesCache ?: app.container.db.habitDao().getAllFreezesOnce().also { habitFreezesCache = it }

    suspend fun getCountdowns(): List<CountdownEntity> =
        countdownsCache ?: app.container.db.utilityDao().getAllCountdownsOnce().also { countdownsCache = it }

    suspend fun getCourses(): List<CourseEntity> =
        coursesCache ?: app.container.db.utilityDao().getAllCoursesOnce().also { coursesCache = it }

    suspend fun getPeriodTimes(): List<PeriodTimeEntity> =
        periodTimesCache ?: app.container.db.utilityDao().getPeriodTimesOnce().also { periodTimesCache = it }

    suspend fun getFocusSessions(): List<FocusSessionEntity> =
        focusSessionsCache ?: app.container.db.utilityDao().getFocusSessionsOnce().also { focusSessionsCache = it }

    suspend fun getAchievementLocks(): List<AchievementLockEntity> =
        achievementLocksCache ?: app.container.db.utilityDao().getAchievementLocksOnce().also { achievementLocksCache = it }
}

internal object WidgetListQueries {
    private const val ROW_CACHE_TTL_MS = 5_000L

    private data class CachedWidgetRows(
        val rows: List<WidgetListRowModel>,
        val cachedAtElapsedMs: Long
    )

    private val pendingRowsCache = ConcurrentHashMap<Long, CachedWidgetRows>()

    private fun cacheKey(widgetType: Int, appWidgetId: Int): Long =
        (widgetType.toLong() shl 32) or (appWidgetId.toLong() and 0xFFFF_FFFFL)

    fun cacheRows(widgetType: Int, appWidgetId: Int, rows: List<WidgetListRowModel>) {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        val now = SystemClock.elapsedRealtime()
        if (pendingRowsCache.size > 64) {
            pendingRowsCache.entries.removeIf { now - it.value.cachedAtElapsedMs > ROW_CACHE_TTL_MS }
        }
        pendingRowsCache[cacheKey(widgetType, appWidgetId)] = CachedWidgetRows(rows, now)
    }

    fun consumeCachedRows(widgetType: Int, appWidgetId: Int): List<WidgetListRowModel>? {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return null
        val entry = pendingRowsCache.remove(cacheKey(widgetType, appWidgetId)) ?: return null
        return if (SystemClock.elapsedRealtime() - entry.cachedAtElapsedMs <= ROW_CACHE_TTL_MS) {
            entry.rows
        } else {
            null
        }
    }

    fun clearWidgetCache(appWidgetId: Int) {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        pendingRowsCache.remove(cacheKey(ShichengWidgetListService.TYPE_TASKS, appWidgetId))
        pendingRowsCache.remove(cacheKey(ShichengWidgetListService.TYPE_AGENDA, appWidgetId))
        pendingRowsCache.remove(cacheKey(ShichengWidgetListService.TYPE_HABITS, appWidgetId))
        pendingRowsCache.remove(cacheKey(ShichengWidgetListService.TYPE_COURSES, appWidgetId))
    }

    fun resolveCap(widgetDisplayCount: Int): Int? =
        if (widgetDisplayCount <= 0) null else widgetDisplayCount.coerceIn(3, 20)

    private fun openRouteFillIn(route: String, entityId: Long? = null): Intent = Intent().apply {
        action = WidgetActionReceiver.ACTION_OPEN_ROUTE
        putExtra(WidgetActionReceiver.EXTRA_ROUTE, route)
        if (entityId != null) putExtra(WidgetActionReceiver.EXTRA_ID, entityId)
    }

    private fun actionFillIn(actionName: String, entityId: Long): Intent = Intent().apply {
        action = actionName
        putExtra(WidgetActionReceiver.EXTRA_ID, entityId)
    }

    suspend fun loadTodayTasks(
        app: ShichengApp,
        pref: AppPreferences,
        palette: WidgetPalette,
        scope: WidgetTaskScope,
        snapshot: WidgetDataSnapshot? = null
    ): WidgetListSnapshot {
        val today = DateTimeUtil.today()
        val nowMs = System.currentTimeMillis()
        val todayIso = today.toIsoString()
        val allTasksRaw = snapshot?.getTasks() ?: app.container.db.taskDao().getAllTasksOnce()
        val allSubtasksRaw = snapshot?.getSubtasks() ?: app.container.db.taskDao().getAllSubtasksOnce()
        val tasksById = allTasksRaw.associateBy { it.id }
        val subtasksById = allSubtasksRaw.associateBy { it.id }
        val subtasksByTask = allSubtasksRaw.groupBy { it.taskId }
        val mitDoneSnapIds = com.example.core.CompletedTaskLedger.parseMitDoneSnapshots(
            pref.dailyMitDoneSnapshotsJson,
            todayIso
        ).map { it.taskId }.toSet()
        val mitItemsToday = if (pref.dailyMitDateIso == todayIso) {
            com.example.core.CompletedTaskLedger.resolveMitItems(
                mitIds = pref.dailyMitTaskIds,
                tasksById = tasksById,
                subtasksById = subtasksById,
                doneSnapshotIds = mitDoneSnapIds
            )
        } else emptyList()
        val activeMitItems = mitItemsToday.filter { !it.isDone }
        val mitDirectTaskIds = activeMitItems.filter { !it.isSubtask }.map { it.taskId }.toSet()
        val mitSubtasksByParent = activeMitItems.filter { it.isSubtask }.groupBy { it.taskId }
        val mitParentTaskIdsToday = activeMitItems.map { it.taskId }.toSet()
        val end7 = today.plusDays(6)
        fun targetMitSubFor(task: TaskEntity): com.example.core.TodayMitItem? {
            if (task.status == TaskStatus.TODO && task.id in mitDirectTaskIds) return null
            return mitSubtasksByParent[task.id]?.firstOrNull()
        }
        val all = allTasksRaw
            .filter { t ->
                if (t.isNote) return@filter false
                val isTodo = t.status == TaskStatus.TODO
                val isDoneWithActiveMitSub = t.status == TaskStatus.DONE && t.id in mitSubtasksByParent
                if (!isTodo && !isDoneWithActiveMitSub) return@filter false
                when (scope) {
                    WidgetTaskScope.TODAY_AND_OVERDUE -> {
                        if (t.id in mitParentTaskIdsToday) return@filter true
                        val dueAt = t.dueAt ?: return@filter false
                        DateTimeUtil.fromMillis(dueAt) <= today
                    }
                    WidgetTaskScope.NEXT_7_DAYS -> {
                        if (t.id in mitParentTaskIdsToday) return@filter true
                        val dueAt = t.dueAt ?: return@filter false
                        DateTimeUtil.fromMillis(dueAt) <= end7
                    }
                    WidgetTaskScope.ALL_DATED -> true // Includes both dated and undated TODO tasks
                }
            }
            .sortedWith(
                compareByDescending<TaskEntity> { it.id in mitParentTaskIdsToday }
                    .thenByDescending { it.isPinned }
                    .thenBy { (targetMitSubFor(it)?.dueAt ?: it.dueAt) == null }
                    .thenBy { targetMitSubFor(it)?.dueAt ?: it.dueAt ?: Long.MAX_VALUE }
                    .thenByDescending { targetMitSubFor(it)?.priority ?: it.effectivePriority() }
                    .thenByDescending { it.createdAt }
            )
        val cap = resolveCap(pref.widgetDisplayCount)
        val visible = if (cap != null) all.take(cap) else all
        val rows = visible.map { t ->
            val baseTitle = t.title.ifBlank { "(无标题)" }
            val focusSubs = mitSubtasksByParent[t.id].orEmpty()
            val isMit = t.id in mitParentTaskIdsToday
            val targetMitSub = targetMitSubFor(t)
            val targetMitSubId = targetMitSub?.subtaskId
            val dueAt = targetMitSub?.dueAt ?: t.dueAt
            val isAllDay = targetMitSub?.isAllDay ?: t.isAllDay
            val dueDate = dueAt?.let { DateTimeUtil.fromMillis(it) }
            val isOverdue = if (targetMitSub != null) {
                dueAt != null && dueDate != null && (if (isAllDay) dueDate < today else dueAt < nowMs)
            } else {
                TaskScheduleEngine.isTaskOverdue(t, today, nowMs)
            }
            val dateMeta = when {
                dueAt == null || dueDate == null -> "无日期"
                isOverdue && dueDate == today && !isAllDay -> "逾期 ${DateTimeUtil.timeFromMillis(dueAt).toHmString()}"
                isOverdue -> "逾期"
                dueDate > today -> "${dueDate.toMmDd()}止"
                !isAllDay -> DateTimeUtil.timeFromMillis(dueAt).toHmString()
                else -> "全天"
            }
            val subs = subtasksByTask[t.id].orEmpty()
            val subProgress = if (targetMitSub == null && subs.isNotEmpty()) {
                "${subs.count { it.isDone }}/${subs.size}"
            } else {
                null
            }
            val meta = when {
                subProgress != null && (dateMeta == "全天" || dateMeta == "无日期") -> subProgress
                subProgress != null -> "$subProgress · $dateMeta"
                else -> dateMeta
            }
            val metaColor = when {
                isOverdue -> palette.focusAccent
                subProgress != null -> palette.accentText
                else -> palette.secondaryText
            }
            val displayTitle = if (targetMitSub != null) {
                val subTitle = targetMitSub.title.ifBlank { "(无标题子任务)" }
                if (focusSubs.size > 1) "$subTitle (+${focusSubs.size - 1}) · $baseTitle" else "$subTitle · $baseTitle"
            } else {
                baseTitle
            }
            val body: CharSequence = when {
                isMit -> WidgetThemeResolver.buildPinnedText("", "⭐ ", displayTitle, palette.accentText)
                t.isPinned -> WidgetThemeResolver.buildPinnedText("", "[置顶] ", displayTitle, palette.pinnedText)
                else -> displayTitle
            }
            val prioColor = if (targetMitSub != null) {
                WidgetThemeResolver.priorityColor(targetMitSub.priority, palette.isDark, palette.secondaryText)
            } else {
                WidgetThemeResolver.priorityColor(t.effectivePriority(), palette.isDark, palette.secondaryText)
            }
            WidgetListRowModel(
                stableId = targetMitSubId?.let { -it } ?: t.id,
                actionGlyph = "☐",
                actionColor = prioColor,
                actionIntent = if (targetMitSubId != null) {
                    actionFillIn(WidgetActionReceiver.ACTION_TOGGLE_SUBTASK, targetMitSubId)
                } else {
                    actionFillIn(WidgetActionReceiver.ACTION_TOGGLE_TASK, t.id)
                },
                bodyText = body,
                bodyColor = palette.primaryText,
                bodyIntent = if (targetMitSubId != null) {
                    openRouteFillIn(DeepLinkRouter.ROUTE_SUBTASK_EDITOR, targetMitSubId)
                } else {
                    openRouteFillIn(DeepLinkRouter.ROUTE_TASK_EDITOR, t.id)
                },
                metaText = meta,
                metaColor = metaColor
            )
        }
        return WidgetListSnapshot(totalCount = all.size, shownCount = rows.size, rows = rows)
    }

    suspend fun loadTodayAgenda(
        app: ShichengApp,
        pref: AppPreferences,
        palette: WidgetPalette,
        dayOffset: Int = 0,
        snapshot: WidgetDataSnapshot? = null
    ): WidgetListSnapshot {
        val today = DateTimeUtil.today()
        val nowMs = System.currentTimeMillis()
        val targetDate = today.plusDays(dayOffset)
        val isToday = dayOffset == 0
        val nowHm = DateTimeUtil.timeFromMillis(nowMs)
        val nowMin = nowHm.hour * 60 + nowHm.minute
        val entries = mutableListOf<Pair<Int, WidgetListRowModel>>()

        // 1. Calendar Events (exclude Day View task-timebox blocks so tasks aren't duplicated in widget)
        (snapshot?.getEvents() ?: app.container.db.calendarDao().getAllEventsOnce())
            .filter { !it.isTrashed && !com.example.core.TimeboxEventUtil.isTaskTimeboxEvent(it) }
            .forEach { ev ->
            val occ = RecurrenceEngine.resolveEventOccurrenceOnDate(
                startTime = ev.startTime,
                endTime = ev.endTime,
                isAllDay = ev.isAllDay,
                recurrenceRule = ev.recurrenceRule,
                exceptionDatesCsv = ev.exceptionDatesCsv,
                targetDate = targetDate
            )
            if (occ != null) {
                val (occStartMs, occEndMs) = occ
                val occStartDate = DateTimeUtil.fromMillis(occStartMs)
                val occEndDate = DateTimeUtil.fromMillis(occEndMs).let { if (it < occStartDate) occStartDate else it }
                val isOngoingMultiDay = targetDate > occStartDate
                val startHm = DateTimeUtil.timeFromMillis(occStartMs)
                val startMin = startHm.hour * 60 + startHm.minute

                val isOngoingNow = isToday && !ev.isAllDay && nowMs in occStartMs..occEndMs
                val isEndedNow = isToday && !ev.isAllDay && nowMs > occEndMs

                val meta = when {
                    ev.isAllDay -> "全天"
                    isOngoingNow -> "进行中"
                    isEndedNow -> "已结束"
                    isOngoingMultiDay -> if (targetDate == occEndDate) "${DateTimeUtil.timeFromMillis(occEndMs).toHmString()}止" else "进行中"
                    else -> startHm.toHmString()
                }
                val sortKey = if (ev.isAllDay || isOngoingMultiDay) 10 else (100 + startMin)
                val openEv = openRouteFillIn(DeepLinkRouter.ROUTE_EVENT_EDITOR, ev.id)
                val rawTitle = ev.title.ifBlank { "(无标题日程)" }
                val body: CharSequence = if (isOngoingNow) {
                    SpannableString(rawTitle).apply {
                        setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                } else {
                    rawTitle
                }
                entries.add(
                    sortKey to WidgetListRowModel(
                        stableId = 1_000_000L + ev.id,
                        actionGlyph = if (isEndedNow) "○" else "●",
                        actionColor = when {
                            isOngoingNow -> palette.accentText
                            isEndedNow -> palette.mutedText
                            else -> palette.accentText
                        },
                        actionIntent = openEv,
                        bodyText = body,
                        bodyColor = when {
                            isOngoingNow -> palette.accentText
                            isEndedNow -> palette.mutedText
                            else -> palette.primaryText
                        },
                        bodyIntent = openEv,
                        metaText = meta,
                        metaColor = when {
                            isOngoingNow -> palette.accentText
                            isEndedNow -> palette.mutedText
                            else -> palette.secondaryText
                        }
                    )
                )
            }
        }

        // 2. Tasks scheduled on target date (aligned with cross-day visibility + tomorrow recurring preview)
        val allTasks = snapshot?.getTasks() ?: app.container.db.taskDao().getAllTasksOnce()
        val shownTaskIds = HashSet<Long>()
        allTasks
            .filter { t ->
                if (t.isNote) return@filter false
                TaskScheduleEngine.isVisibleOnDate(t, targetDate, today)
            }
            .forEach { t ->
                val due = t.dueAt ?: return@forEach
                shownTaskIds.add(t.id)
                val dueDate = DateTimeUtil.fromMillis(due)
                val dueHm = DateTimeUtil.timeFromMillis(due)
                val isDone = t.status == TaskStatus.DONE
                val isOverdue = !isDone && TaskScheduleEngine.isTaskOverdue(t, today, nowMs)
                val meta = when {
                    dueDate > targetDate -> "${dueDate.toMmDd()}止"
                    isOverdue && dueDate == today && !t.isAllDay -> "已逾期 ${dueHm.toHmString()}"
                    isOverdue -> "已逾期"
                    t.isAllDay -> "全天"
                    else -> dueHm.toHmString()
                }
                val sortKey = when {
                    isOverdue -> 1
                    t.isAllDay || dueDate > targetDate -> 12
                    else -> 100 + dueHm.hour * 60 + dueHm.minute
                }
                val prioColor = if (isDone) palette.mutedText else WidgetThemeResolver.priorityColor(t.effectivePriority(), palette.isDark, palette.secondaryText)
                entries.add(
                    sortKey to WidgetListRowModel(
                        stableId = 2_000_000L + t.id,
                        actionGlyph = if (isDone) "✓" else "☐",
                        actionColor = prioColor,
                        actionIntent = actionFillIn(WidgetActionReceiver.ACTION_TOGGLE_TASK, t.id),
                        bodyText = t.title.ifBlank { "(无标题)" },
                        bodyColor = if (isDone) palette.mutedText else palette.primaryText,
                        bodyIntent = openRouteFillIn(DeepLinkRouter.ROUTE_TASK_EDITOR, t.id),
                        metaText = meta,
                        metaColor = if (isOverdue) palette.focusAccent else palette.secondaryText
                    )
                )
            }

        if (!isToday) {
            allTasks
                .filter { t ->
                    !t.isNote &&
                        t.status == TaskStatus.TODO &&
                        t.id !in shownTaskIds &&
                        !t.recurrenceRule.isNullOrBlank() &&
                        t.dueAt != null
                }
                .forEach { t ->
                    val due = t.dueAt ?: return@forEach
                    val dueDate = DateTimeUtil.fromMillis(due)
                    if (dueDate >= targetDate) return@forEach
                    val anchorDate = t.recurrenceAnchorDate?.let { DateYmd.parse(it) } ?: dueDate
                    val exceptions = RecurrenceEngine.parseExceptions(t.exceptionDatesCsv).toSet()
                    val hitsTomorrow = RecurrenceEngine.expand(
                        anchorDate = anchorDate,
                        rawRule = t.recurrenceRule,
                        exceptionDates = exceptions,
                        windowStart = targetDate,
                        windowEnd = targetDate,
                        maxResults = 1
                    ).isNotEmpty()
                    if (!hitsTomorrow) return@forEach
                    val dueHm = DateTimeUtil.timeFromMillis(due)
                    val meta = if (t.isAllDay) "循环·全天" else "循环·${dueHm.toHmString()}"
                    val sortKey = if (t.isAllDay) 12 else 100 + dueHm.hour * 60 + dueHm.minute
                    val prioColor = WidgetThemeResolver.priorityColor(t.effectivePriority(), palette.isDark, palette.secondaryText)
                    val openTask = openRouteFillIn(DeepLinkRouter.ROUTE_TASK_EDITOR, t.id)
                    entries.add(
                        sortKey to WidgetListRowModel(
                            stableId = 2_500_000L + t.id,
                            actionGlyph = "↻",
                            actionColor = prioColor,
                            actionIntent = openTask,
                            bodyText = t.title.ifBlank { "(无标题)" },
                            bodyColor = palette.primaryText,
                            bodyIntent = openTask,
                            metaText = meta,
                            metaColor = palette.secondaryText
                        )
                    )
                }
        }

        // 3. Overlaid Courses when calendarShowCourses is enabled
        if (pref.calendarShowCourses) {
            val courses = (snapshot?.getCourses() ?: app.container.db.utilityDao().getAllCoursesOnce()).filter { !it.isTrashed }
            val periodMap = CourseScheduleEngine.resolvePeriodMap(snapshot?.getPeriodTimes() ?: app.container.db.utilityDao().getPeriodTimesOnce())
            val (_, targetCourses) = CourseScheduleEngine.coursesForDate(courses, pref.semesterStartDateIso, targetDate)
            targetCourses.forEach { c ->
                val startHmStr = periodMap[c.startPeriod]?.startHm.orEmpty()
                val endHmStr = periodMap[c.endPeriod]?.endHm.orEmpty()
                val startHm = TimeHm.parse(startHmStr)
                val endHm = TimeHm.parse(endHmStr)
                val startMin = startHm?.let { it.hour * 60 + it.minute }
                val endMin = endHm?.let { it.hour * 60 + it.minute }
                val isOngoing = isToday && startMin != null && endMin != null && nowMin in startMin..endMin
                val isEnded = isToday && endMin != null && nowMin > endMin

                val sortKey = if (startMin != null) 100 + startMin else 15
                val loc = if (c.location.isNotBlank()) " · ${c.location}" else ""
                val rawBody = "${c.name}$loc"
                val body: CharSequence = if (isOngoing) {
                    SpannableString(rawBody).apply {
                        setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                } else rawBody
                val openCourses = openRouteFillIn(DeepLinkRouter.ROUTE_COURSES)
                val meta = when {
                    isOngoing -> "上课中"
                    isEnded -> "已下课"
                    else -> startHmStr.ifBlank { "${c.startPeriod}-${c.endPeriod}节" }
                }
                entries.add(
                    sortKey to WidgetListRowModel(
                        stableId = 3_000_000L + c.id,
                        actionGlyph = "课",
                        actionColor = when {
                            isOngoing -> palette.accentText
                            isEnded -> palette.mutedText
                            else -> palette.secondaryAccent
                        },
                        actionIntent = openCourses,
                        bodyText = body,
                        bodyColor = when {
                            isOngoing -> palette.accentText
                            isEnded -> palette.mutedText
                            else -> palette.primaryText
                        },
                        bodyIntent = openCourses,
                        metaText = meta,
                        metaColor = when {
                            isOngoing -> palette.accentText
                            isEnded -> palette.mutedText
                            else -> palette.secondaryAccent
                        }
                    )
                )
            }
        }

        val sorted = entries.sortedBy { it.first }.map { it.second }
        val cap = resolveCap(pref.widgetDisplayCount)
        val visible = if (cap != null) sorted.take(cap) else sorted
        return WidgetListSnapshot(totalCount = sorted.size, shownCount = visible.size, rows = visible)
    }

    suspend fun loadTodayHabits(
        app: ShichengApp,
        pref: AppPreferences,
        palette: WidgetPalette,
        pendingOnly: Boolean = false,
        snapshot: WidgetDataSnapshot? = null
    ): Triple<WidgetListSnapshot, Int, Int> {
        val today = DateTimeUtil.today()
        val allActive = (snapshot?.getHabits() ?: app.container.db.habitDao().getAllHabitsOnce())
            .filter { !it.isArchived && !it.isTrashed }
        val scheduled = allActive.filter { HabitStatsEngine.isScheduledDay(it, today) }
        val logsByHabit = (snapshot?.getHabitLogs() ?: app.container.db.habitDao().getAllLogsOnce()).groupBy { it.habitId }
        val freezesByHabit = (snapshot?.getHabitFreezes() ?: app.container.db.habitDao().getAllFreezesOnce()).groupBy { it.habitId }

        val evaluated = scheduled
            .map { h ->
                h to HabitStatsEngine.computeStats(h, logsByHabit[h.id].orEmpty(), freezesByHabit[h.id].orEmpty(), today)
            }
            .sortedWith(
                // Unchecked first so actionable habits always float to the top!
                compareBy(
                    { (_, st) ->
                        when {
                            !st.isTodayChecked && !st.isTodayFrozen && !st.isTodaySkipped -> 0
                            st.isTodayFrozen || st.isTodaySkipped -> 1
                            else -> 2
                        }
                    },
                    { (h, _) -> if (h.isPinned) 0 else 1 },
                    { (h, _) -> h.sortOrder },
                    { (h, _) -> h.id }
                )
            )

        val checkedCount = evaluated.count { it.second.isTodayChecked }
        val effectiveTotalCount = evaluated.count { (_, st) ->
            st.isTodayChecked || (!st.isTodayFrozen && !st.isTodaySkipped)
        }
        val filtered = if (pendingOnly) {
            evaluated.filter { !it.second.isTodayChecked && !it.second.isTodayFrozen && !it.second.isTodaySkipped }
        } else {
            evaluated
        }
        val cap = resolveCap(pref.widgetDisplayCount)
        val visible = if (cap != null) filtered.take(cap) else filtered

        val rows = visible.map { (h, st) ->
            val mark = when {
                st.isTodayFrozen -> "❄"
                st.isTodaySkipped -> "⏭"
                st.isTodayChecked -> "✓"
                else -> "☐"
            }
            val markColor = when {
                st.isTodayFrozen -> palette.accentText
                st.isTodaySkipped -> palette.mutedText
                st.isTodayChecked -> palette.secondaryAccent
                else -> palette.primaryText
            }
            val meta = when {
                st.isTodaySkipped -> "已跳过"
                h.isNumeric -> "${st.todayValue}/${h.targetValue}${h.unit}"
                st.currentStreak > 0 -> "🔥${st.currentStreak}天"
                else -> null
            }
            val bodyBase = "${h.icon} ${h.name}"
            val body: CharSequence = if (h.isPinned) {
                WidgetThemeResolver.buildPinnedText("", "[置顶] ", bodyBase, palette.pinnedText)
            } else {
                bodyBase
            }
            WidgetListRowModel(
                stableId = h.id,
                actionGlyph = mark,
                actionColor = markColor,
                actionIntent = actionFillIn(WidgetActionReceiver.ACTION_CHECKIN_HABIT, h.id),
                bodyText = body,
                bodyColor = if (st.isTodayChecked || st.isTodaySkipped) palette.mutedText else palette.primaryText,
                bodyIntent = openRouteFillIn(DeepLinkRouter.ROUTE_HABIT_DETAIL, h.id),
                metaText = meta,
                metaColor = when {
                    st.isTodayChecked -> palette.secondaryAccent
                    st.isTodaySkipped -> palette.mutedText
                    else -> palette.secondaryText
                }
            )
        }
        val hint = when {
            allActive.isNotEmpty() && scheduled.isEmpty() -> "今天是习惯休息日 🌿"
            pendingOnly && evaluated.isNotEmpty() && rows.isEmpty() -> {
                if (effectiveTotalCount > 0 && checkedCount >= effectiveTotalCount) "今日习惯已全部打卡 🎉" else "今日待办习惯已全部处理 🎉"
            }
            else -> null
        }
        return Triple(
            WidgetListSnapshot(
                totalCount = effectiveTotalCount,
                shownCount = rows.size,
                subtitleHint = hint,
                rows = rows,
                filteredTotalCount = filtered.size
            ),
            checkedCount,
            allActive.size
        )
    }

    suspend fun loadTodayCourses(
        app: ShichengApp,
        pref: AppPreferences,
        palette: WidgetPalette,
        snapshot: WidgetDataSnapshot? = null
    ): Pair<Int, WidgetListSnapshot> {
        val today = DateTimeUtil.today()
        val courses = (snapshot?.getCourses() ?: app.container.db.utilityDao().getAllCoursesOnce()).filter { !it.isTrashed }
        val periodMap = CourseScheduleEngine.resolvePeriodMap(snapshot?.getPeriodTimes() ?: app.container.db.utilityDao().getPeriodTimesOnce())
        val (week, todayCourses) = CourseScheduleEngine.coursesForDate(courses, pref.semesterStartDateIso, today)

        val nowHm = DateTimeUtil.timeFromMillis(System.currentTimeMillis())
        val nowMin = nowHm.hour * 60 + nowHm.minute

        // Identify the first upcoming course for "下节" highlight
        var nextUpcomingId: Long? = null
        todayCourses.forEach { c ->
            if (nextUpcomingId == null) {
                val startHm = periodMap[c.startPeriod]?.startHm?.let { TimeHm.parse(it) }
                if (startHm != null && nowMin < startHm.hour * 60 + startHm.minute) {
                    nextUpcomingId = c.id
                }
            }
        }

        val cap = resolveCap(pref.widgetDisplayCount)
        val visible = if (cap != null) todayCourses.take(cap) else todayCourses
        val openCourses = openRouteFillIn(DeepLinkRouter.ROUTE_COURSES)

        val rows = visible.map { c ->
            val startStr = periodMap[c.startPeriod]?.startHm.orEmpty()
            val endStr = periodMap[c.endPeriod]?.endHm.orEmpty()
            val startHm = TimeHm.parse(startStr)
            val endHm = TimeHm.parse(endStr)
            val startMin = startHm?.let { it.hour * 60 + it.minute }
            val endMin = endHm?.let { it.hour * 60 + it.minute }

            val isOngoing = startMin != null && endMin != null && nowMin in startMin..endMin
            val isDone = endMin != null && nowMin > endMin
            val isNext = !isOngoing && !isDone && c.id == nextUpcomingId

            val glyph = "${c.startPeriod}-${c.endPeriod}"
            val glyphColor = when {
                isOngoing -> palette.accentText
                isNext -> palette.secondaryAccent
                isDone -> palette.mutedText
                else -> palette.secondaryText
            }
            val loc = if (c.location.isNotBlank()) " · ${c.location}" else ""
            val rawBody = "${c.name}$loc"
            val body: CharSequence = if (isOngoing) {
                SpannableString(rawBody).apply {
                    setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            } else {
                rawBody
            }
            val bodyColor = when {
                isOngoing -> palette.accentText
                isDone -> palette.mutedText
                else -> palette.primaryText
            }
            val meta = when {
                isOngoing -> "上课中"
                isNext -> "下节 $startStr"
                isDone -> "已下课"
                else -> startStr
            }
            val metaColor = when {
                isOngoing -> palette.accentText
                isNext -> palette.secondaryAccent
                isDone -> palette.mutedText
                else -> palette.secondaryText
            }

            WidgetListRowModel(
                stableId = c.id,
                actionGlyph = glyph,
                actionColor = glyphColor,
                actionIntent = openCourses,
                bodyText = body,
                bodyColor = bodyColor,
                bodyIntent = openCourses,
                metaText = meta,
                metaColor = metaColor
            )
        }

        // Friendly tomorrow preview when today has no courses
        val emptyHint = if (todayCourses.isEmpty()) {
            val tomorrow = today.plusDays(1)
            val (_, tomorrowCourses) = CourseScheduleEngine.coursesForDate(courses, pref.semesterStartDateIso, tomorrow)
            val first = tomorrowCourses.firstOrNull()
            if (first != null) {
                val firstTime = periodMap[first.startPeriod]?.startHm?.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()
                "今天没有课 🎉\n明天第${first.startPeriod}节$firstTime 起共 ${tomorrowCourses.size} 节（${first.name}）"
            } else {
                "今天没有课 🎉\n明天也无排课，自由安排"
            }
        } else null

        return week to WidgetListSnapshot(
            totalCount = todayCourses.size,
            shownCount = rows.size,
            subtitleHint = emptyHint,
            rows = rows
        )
    }
}

class ShichengWidgetListService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        val type = intent.getIntExtra(EXTRA_WIDGET_TYPE, TYPE_TASKS)
        val appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        return ShichengWidgetListFactory(applicationContext, type, appWidgetId)
    }

    companion object {
        const val EXTRA_WIDGET_TYPE = "shicheng_widget_list_type"
        const val TYPE_TASKS = 1
        const val TYPE_AGENDA = 2
        const val TYPE_HABITS = 3
        const val TYPE_COURSES = 4
    }
}

private class ShichengWidgetListFactory(
    private val context: Context,
    private val widgetType: Int,
    private val appWidgetId: Int
) : RemoteViewsService.RemoteViewsFactory {

    private var rows: List<WidgetListRowModel> = emptyList()
    private var isNarrow: Boolean = false

    override fun onCreate() = Unit

    override fun onDataSetChanged() {
        val app = context.applicationContext as? ShichengApp ?: return
        val mgr = AppWidgetManager.getInstance(context)
        isNarrow = WidgetThemeResolver.resolveSize(mgr, appWidgetId).isNarrow
        val cached = WidgetListQueries.consumeCachedRows(widgetType, appWidgetId)
        if (cached != null) {
            rows = cached
            return
        }
        runBlocking {
            val pref = app.container.prefs.getSnapshot()
            val palette = WidgetThemeResolver.resolvePalette(context, pref.widgetThemeMode, pref.themeStyle, pref.widgetBgOpacity)
            rows = when (widgetType) {
                ShichengWidgetListService.TYPE_TASKS -> {
                    val scope = WidgetInstanceStore.getTaskScopeOverride(context, appWidgetId) ?: pref.widgetTaskScope
                    WidgetListQueries.loadTodayTasks(app, pref, palette, scope).rows
                }
                ShichengWidgetListService.TYPE_AGENDA -> {
                    val dayOffset = WidgetInstanceStore.getAgendaDayOffset(context, appWidgetId)
                    WidgetListQueries.loadTodayAgenda(app, pref, palette, dayOffset).rows
                }
                ShichengWidgetListService.TYPE_HABITS -> {
                    val pendingOnly = WidgetInstanceStore.isHabitPendingOnly(context, appWidgetId)
                    WidgetListQueries.loadTodayHabits(app, pref, palette, pendingOnly).first.rows
                }
                ShichengWidgetListService.TYPE_COURSES -> {
                    WidgetListQueries.loadTodayCourses(app, pref, palette).second.rows
                }
                else -> emptyList()
            }
        }
    }

    override fun onDestroy() {
        rows = emptyList()
    }

    override fun getCount(): Int = rows.size

    override fun getViewAt(position: Int): RemoteViews {
        val item = rows.getOrNull(position) ?: return RemoteViews(context.packageName, R.layout.widget_list_row_item)
        val rv = RemoteViews(context.packageName, R.layout.widget_list_row_item)
        rv.setTextViewText(R.id.widget_row_action, item.actionGlyph)
        rv.setTextColor(R.id.widget_row_action, item.actionColor)
        rv.setTextViewTextSize(R.id.widget_row_action, TypedValue.COMPLEX_UNIT_SP, if (isNarrow) 13f else 14.5f)
        rv.setOnClickFillInIntent(R.id.widget_row_action, item.actionIntent)

        rv.setTextViewText(R.id.widget_row_body, item.bodyText)
        rv.setTextColor(R.id.widget_row_body, item.bodyColor)
        rv.setTextViewTextSize(R.id.widget_row_body, TypedValue.COMPLEX_UNIT_SP, if (isNarrow) 12f else 13f)
        rv.setOnClickFillInIntent(R.id.widget_row_body, item.bodyIntent)

        if (!item.metaText.isNullOrBlank()) {
            rv.setViewVisibility(R.id.widget_row_meta, View.VISIBLE)
            rv.setTextViewText(R.id.widget_row_meta, item.metaText)
            rv.setTextColor(R.id.widget_row_meta, item.metaColor)
            rv.setTextViewTextSize(R.id.widget_row_meta, TypedValue.COMPLEX_UNIT_SP, if (isNarrow) 10f else 11f)
            rv.setOnClickFillInIntent(R.id.widget_row_meta, item.bodyIntent)
        } else {
            rv.setViewVisibility(R.id.widget_row_meta, View.GONE)
        }
        return rv
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long = rows.getOrNull(position)?.stableId ?: position.toLong()
    override fun hasStableIds(): Boolean = true
}
