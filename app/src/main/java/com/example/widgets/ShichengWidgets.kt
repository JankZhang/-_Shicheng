package com.example.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.example.R
import com.example.ShichengApp
import com.example.core.*
import com.example.data.local.*
import com.example.system.FocusPhase
import com.example.ui.habits.HabitCheckInFeedbackPlanner
import com.example.ui.habits.HabitHaptics
import kotlinx.coroutines.*

/**
 * Debounced + targeted refresh bus for all 8 Shicheng desktop widgets.
 * Supports surgical single-widget updates so interactive taps never flicker unrelated widgets.
 */
class WidgetUpdateBus(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobLock = Any()
    private var debounceJob: Job? = null
    private var undoDismissJob: Job? = null

    fun requestRefresh(immediate: Boolean = false) {
        synchronized(jobLock) {
            debounceJob?.cancel()
            debounceJob = scope.launch {
                if (!immediate) delay(1200L)
                refreshAllNow()
            }
        }
    }

    fun scheduleTaskUndoAutoDismiss(delayMs: Long) {
        synchronized(jobLock) {
            undoDismissJob?.cancel()
            undoDismissJob = scope.launch {
                delay(delayMs.coerceAtLeast(500L))
                WidgetInstanceStore.clearTaskUndo()
                refreshTasksWidgetNow()
            }
        }
    }

    fun cancelTaskUndoAutoDismiss() {
        synchronized(jobLock) {
            undoDismissJob?.cancel()
            undoDismissJob = null
        }
    }

    fun clearTaskUndoState() {
        cancelTaskUndoAutoDismiss()
        WidgetInstanceStore.clearTaskUndo()
    }

    fun refreshFocusWidgetOnly() {
        scope.launch {
            refreshFocusAndQuickAddNow()
        }
    }

    suspend fun refreshTasksWidgetNow() {
        val mgr = AppWidgetManager.getInstance(context)
        val ids = mgr.getAppWidgetIds(ComponentName(context, TodayTasksWidgetProvider::class.java))
        if (ids.isNotEmpty()) WidgetRenderer.updateTodayTasks(context, mgr, ids)
    }

    suspend fun refreshAgendaWidgetNow() {
        val mgr = AppWidgetManager.getInstance(context)
        val ids = mgr.getAppWidgetIds(ComponentName(context, TodayAgendaWidgetProvider::class.java))
        if (ids.isNotEmpty()) WidgetRenderer.updateTodayAgenda(context, mgr, ids)
    }

    suspend fun refreshHabitsWidgetNow() {
        val mgr = AppWidgetManager.getInstance(context)
        val ids = mgr.getAppWidgetIds(ComponentName(context, TodayHabitsWidgetProvider::class.java))
        if (ids.isNotEmpty()) WidgetRenderer.updateTodayHabits(context, mgr, ids)
    }

    suspend fun refreshCountdownWidgetNow() {
        val mgr = AppWidgetManager.getInstance(context)
        val ids = mgr.getAppWidgetIds(ComponentName(context, CountdownWidgetProvider::class.java))
        if (ids.isNotEmpty()) WidgetRenderer.updateCountdown(context, mgr, ids)
    }

    suspend fun refreshCoursesAndAgendaNow() {
        val app = context.applicationContext as? ShichengApp ?: return
        val mgr = AppWidgetManager.getInstance(context)
        val courseIds = mgr.getAppWidgetIds(ComponentName(context, TodayCoursesWidgetProvider::class.java))
        val agendaIds = mgr.getAppWidgetIds(ComponentName(context, TodayAgendaWidgetProvider::class.java))
        if (courseIds.isEmpty() && agendaIds.isEmpty()) return
        val snapshot = WidgetDataSnapshot(app, app.container.prefs.getSnapshot())
        if (courseIds.isNotEmpty()) WidgetRenderer.updateTodayCourses(context, mgr, courseIds, snapshot)
        if (agendaIds.isNotEmpty()) WidgetRenderer.updateTodayAgenda(context, mgr, agendaIds, snapshot)
    }

    suspend fun refreshFocusAndQuickAddNow() {
        val app = context.applicationContext as? ShichengApp ?: return
        val mgr = AppWidgetManager.getInstance(context)
        val focusIds = mgr.getAppWidgetIds(ComponentName(context, FocusControlWidgetProvider::class.java))
        val quickIds = mgr.getAppWidgetIds(ComponentName(context, QuickAddWidgetProvider::class.java))
        if (focusIds.isEmpty() && quickIds.isEmpty()) return
        val snapshot = WidgetDataSnapshot(app, app.container.prefs.getSnapshot())
        if (focusIds.isNotEmpty()) WidgetRenderer.updateFocusControl(context, mgr, focusIds, snapshot)
        if (quickIds.isNotEmpty()) WidgetRenderer.updateQuickAdd(context, mgr, quickIds, snapshot)
    }

    suspend fun refreshQuadHubNow() {
        val mgr = AppWidgetManager.getInstance(context)
        val quadIds = mgr.getAppWidgetIds(ComponentName(context, QuadHubWidgetProvider::class.java))
        if (quadIds.isNotEmpty()) WidgetRenderer.updateQuadHub(context, mgr, quadIds)
    }

    suspend fun refreshAllNow() {
        val app = context.applicationContext as? ShichengApp ?: return
        val mgr = AppWidgetManager.getInstance(context)
        fun idsOf(cls: Class<*>): IntArray = mgr.getAppWidgetIds(ComponentName(context, cls))

        val taskIds = idsOf(TodayTasksWidgetProvider::class.java)
        val agendaIds = idsOf(TodayAgendaWidgetProvider::class.java)
        val quickIds = idsOf(QuickAddWidgetProvider::class.java)
        val habitIds = idsOf(TodayHabitsWidgetProvider::class.java)
        val focusIds = idsOf(FocusControlWidgetProvider::class.java)
        val countdownIds = idsOf(CountdownWidgetProvider::class.java)
        val courseIds = idsOf(TodayCoursesWidgetProvider::class.java)
        val quadIds = idsOf(QuadHubWidgetProvider::class.java)

        if (taskIds.isEmpty() && agendaIds.isEmpty() && quickIds.isEmpty() &&
            habitIds.isEmpty() && focusIds.isEmpty() && countdownIds.isEmpty() &&
            courseIds.isEmpty() && quadIds.isEmpty()
        ) return

        val snapshot = WidgetDataSnapshot(app, app.container.prefs.getSnapshot())
        if (taskIds.isNotEmpty()) WidgetRenderer.updateTodayTasks(context, mgr, taskIds, snapshot)
        if (agendaIds.isNotEmpty()) WidgetRenderer.updateTodayAgenda(context, mgr, agendaIds, snapshot)
        if (quickIds.isNotEmpty()) WidgetRenderer.updateQuickAdd(context, mgr, quickIds, snapshot)
        if (habitIds.isNotEmpty()) WidgetRenderer.updateTodayHabits(context, mgr, habitIds, snapshot)
        if (focusIds.isNotEmpty()) WidgetRenderer.updateFocusControl(context, mgr, focusIds, snapshot)
        if (countdownIds.isNotEmpty()) WidgetRenderer.updateCountdown(context, mgr, countdownIds, snapshot)
        if (courseIds.isNotEmpty()) WidgetRenderer.updateTodayCourses(context, mgr, courseIds, snapshot)
        if (quadIds.isNotEmpty()) WidgetRenderer.updateQuadHub(context, mgr, quadIds, snapshot)
    }
}

object WidgetRenderer {

    private fun launchPi(context: Context, reqCode: Int, route: String, entityId: Long? = null): PendingIntent {
        return PendingIntent.getActivity(
            context,
            reqCode,
            DeepLinkRouter.createLaunchIntent(context, route, entityId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun actionPi(
        context: Context,
        reqCode: Int,
        action: String,
        id: Long = -1L,
        appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
    ): PendingIntent {
        val intent = Intent(context, WidgetActionReceiver::class.java).apply {
            this.action = action
            putExtra(WidgetActionReceiver.EXTRA_ID, id)
            if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                putExtra(WidgetActionReceiver.EXTRA_WIDGET_ID, appWidgetId)
            }
        }
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun listTemplatePi(context: Context, reqCode: Int): PendingIntent {
        val intent = Intent(context, WidgetActionReceiver::class.java)
        val mutableFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or mutableFlag
        )
    }

    private fun bindScrollableList(
        context: Context,
        rv: RemoteViews,
        appWidgetId: Int,
        listType: Int,
        templateReqCode: Int
    ) {
        val adapterIntent = Intent(context, ShichengWidgetListService::class.java).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            putExtra(ShichengWidgetListService.EXTRA_WIDGET_TYPE, listType)
            data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
        }
        @Suppress("DEPRECATION")
        rv.setRemoteAdapter(R.id.widget_list_view, adapterIntent)
        rv.setEmptyView(R.id.widget_list_view, R.id.widget_empty)
        rv.setPendingIntentTemplate(R.id.widget_list_view, listTemplatePi(context, templateReqCode))
    }

    private fun applyProgressTheme(rv: RemoteViews, viewId: Int, palette: WidgetPalette) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            rv.setColorStateList(viewId, "setProgressTintList", ColorStateList.valueOf(palette.accentText))
            rv.setColorStateList(viewId, "setProgressBackgroundTintList", ColorStateList.valueOf(palette.progressTrackColor))
        }
    }

    internal suspend fun updateTodayTasks(
        context: Context,
        mgr: AppWidgetManager,
        ids: IntArray,
        snapshot: WidgetDataSnapshot? = null
    ) {
        val app = context.applicationContext as? ShichengApp ?: return
        val data = snapshot ?: WidgetDataSnapshot(app, app.container.prefs.getSnapshot())
        val pref = data.pref
        val palette = WidgetThemeResolver.resolvePalette(context, pref.widgetThemeMode, pref.themeStyle, pref.widgetBgOpacity)
        val activeUndo = WidgetInstanceStore.peekActiveTaskUndo()

        val todayForStreak = DateTimeUtil.today()
        val disciplineStreakDays = MotivationEngine.computeDisciplineStreak(
            tasks = data.getTasks(),
            focusSessions = data.getFocusSessions(),
            habitLogs = data.getHabitLogs(),
            shieldDatesCsv = pref.streakShieldDatesCsv,
            today = todayForStreak,
            habits = data.getHabits(),
            completedRecords = data.getCompletedRecords()
        ).currentStreakDays

        ids.forEach { appWidgetId ->
            val size = WidgetThemeResolver.resolveSize(mgr, appWidgetId)
            val scope = WidgetInstanceStore.getTaskScopeOverride(context, appWidgetId) ?: pref.widgetTaskScope
            val snap = WidgetListQueries.loadTodayTasks(app, pref, palette, scope, data)
            val rv = RemoteViews(context.packageName, R.layout.widget_list_card)

            rv.setInt(R.id.widget_root, "setBackgroundResource", palette.bgRes)
            rv.setImageViewResource(R.id.widget_icon, R.drawable.ic_widget_today_tasks)
            val streakSuffix = if (disciplineStreakDays > 0 && !size.isNarrow) " 🔥${disciplineStreakDays}天" else ""
            val headerTitle = when (scope) {
                WidgetTaskScope.TODAY_AND_OVERDUE -> "今日任务(${snap.totalCount})$streakSuffix"
                WidgetTaskScope.NEXT_7_DAYS -> "近7天(${snap.totalCount})$streakSuffix"
                WidgetTaskScope.ALL_DATED -> "全部待办(${snap.totalCount})$streakSuffix"
            }
            rv.setTextViewText(R.id.widget_title, headerTitle)
            rv.setTextColor(R.id.widget_title, palette.primaryText)
            rv.setTextViewTextSize(R.id.widget_title, TypedValue.COMPLEX_UNIT_SP, if (size.isNarrow) 13f else 14f)

            // Scope cycle chip right on header
            rv.setViewVisibility(R.id.widget_secondary_chip, View.VISIBLE)
            rv.setInt(R.id.widget_secondary_chip, "setBackgroundResource", palette.chipRes)
            rv.setTextViewText(R.id.widget_secondary_chip, "${scope.shortLabel} ▾")
            rv.setTextColor(R.id.widget_secondary_chip, palette.primaryText)
            rv.setOnClickPendingIntent(
                R.id.widget_secondary_chip,
                actionPi(context, 6100 + appWidgetId, WidgetActionReceiver.ACTION_CYCLE_TASK_SCOPE, appWidgetId = appWidgetId)
            )

            // Action button themed with active atmosphere pill
            rv.setViewVisibility(R.id.widget_action_btn, View.VISIBLE)
            rv.setInt(R.id.widget_action_btn, "setBackgroundResource", palette.pillRes)
            rv.setTextColor(R.id.widget_action_btn, palette.pillText)
            rv.setTextViewText(R.id.widget_action_btn, if (size.isNarrow) "＋" else "＋ 新建")

            val openTasksPi = launchPi(context, 4001, DeepLinkRouter.ROUTE_TASKS_TODAY)
            rv.setOnClickPendingIntent(R.id.widget_icon, openTasksPi)
            rv.setOnClickPendingIntent(R.id.widget_title, openTasksPi)
            rv.setOnClickPendingIntent(R.id.widget_action_btn, launchPi(context, 4002, DeepLinkRouter.ROUTE_TASK_EDITOR_NEW))

            val emptyMsg = when (scope) {
                WidgetTaskScope.TODAY_AND_OVERDUE -> "今日待办都清完啦 🎉"
                WidgetTaskScope.NEXT_7_DAYS -> "近 7 天暂无待办 ✨"
                WidgetTaskScope.ALL_DATED -> "全部待办都清空啦 🎉"
            }
            rv.setTextViewText(R.id.widget_empty, emptyMsg)
            rv.setTextColor(R.id.widget_empty, palette.secondaryText)
            rv.setOnClickPendingIntent(R.id.widget_empty, openTasksPi)

            bindScrollableList(context, rv, appWidgetId, ShichengWidgetListService.TYPE_TASKS, 7100 + appWidgetId)

            // Transient 6-second undo bar after completing a task on desktop
            if (activeUndo != null) {
                rv.setViewVisibility(R.id.widget_undo_bar, View.VISIBLE)
                rv.setInt(R.id.widget_undo_bar, "setBackgroundResource", palette.chipRes)
                rv.setTextViewText(R.id.widget_undo_label, "已完成「${activeUndo.title}」")
                rv.setTextColor(R.id.widget_undo_label, palette.primaryText)
                rv.setInt(R.id.widget_undo_btn, "setBackgroundResource", palette.pillRes)
                rv.setTextColor(R.id.widget_undo_btn, palette.pillText)
                rv.setOnClickPendingIntent(
                    R.id.widget_undo_btn,
                    actionPi(context, 6501, WidgetActionReceiver.ACTION_UNDO_TASK, id = activeUndo.taskId)
                )
            } else {
                rv.setViewVisibility(R.id.widget_undo_bar, View.GONE)
            }

            if (activeUndo == null && snap.totalCount > snap.shownCount) {
                rv.setViewVisibility(R.id.widget_footer, View.VISIBLE)
                rv.setTextViewText(R.id.widget_footer, "共 ${snap.totalCount} 项（已显示 ${snap.shownCount} 项，点此查看全部）")
                rv.setTextColor(R.id.widget_footer, palette.secondaryText)
                rv.setOnClickPendingIntent(R.id.widget_footer, openTasksPi)
            } else {
                rv.setViewVisibility(R.id.widget_footer, View.GONE)
            }
            WidgetListQueries.cacheRows(ShichengWidgetListService.TYPE_TASKS, appWidgetId, snap.rows)
            mgr.updateAppWidget(appWidgetId, rv)
        }
        mgr.notifyAppWidgetViewDataChanged(ids, R.id.widget_list_view)
    }

    internal suspend fun updateTodayAgenda(
        context: Context,
        mgr: AppWidgetManager,
        ids: IntArray,
        snapshot: WidgetDataSnapshot? = null
    ) {
        val app = context.applicationContext as? ShichengApp ?: return
        val data = snapshot ?: WidgetDataSnapshot(app, app.container.prefs.getSnapshot())
        val pref = data.pref
        val palette = WidgetThemeResolver.resolvePalette(context, pref.widgetThemeMode, pref.themeStyle, pref.widgetBgOpacity)
        val today = DateTimeUtil.today()

        ids.forEach { appWidgetId ->
            val size = WidgetThemeResolver.resolveSize(mgr, appWidgetId)
            val dayOffset = WidgetInstanceStore.getAgendaDayOffset(context, appWidgetId)
            val targetDate = today.plusDays(dayOffset)
            val snap = WidgetListQueries.loadTodayAgenda(app, pref, palette, dayOffset, data)
            val rv = RemoteViews(context.packageName, R.layout.widget_list_card)
            rv.setInt(R.id.widget_root, "setBackgroundResource", palette.bgRes)
            rv.setImageViewResource(R.id.widget_icon, R.drawable.ic_widget_today_agenda)

            val dayWord = if (dayOffset == 0) "今日" else "明日"
            val title = if (size.isNarrow) "${dayWord}议程(${snap.totalCount})" else "${dayWord}议程 · ${targetDate.toMmDd()}"
            rv.setTextViewText(R.id.widget_title, title)
            rv.setTextColor(R.id.widget_title, palette.primaryText)
            rv.setTextViewTextSize(R.id.widget_title, TypedValue.COMPLEX_UNIT_SP, if (size.isNarrow) 13f else 14f)

            // Today / Tomorrow switch chip
            rv.setViewVisibility(R.id.widget_secondary_chip, View.VISIBLE)
            rv.setInt(R.id.widget_secondary_chip, "setBackgroundResource", palette.chipRes)
            rv.setTextViewText(R.id.widget_secondary_chip, if (dayOffset == 0) "今天 ▾" else "明天 ▾")
            rv.setTextColor(R.id.widget_secondary_chip, palette.primaryText)
            rv.setOnClickPendingIntent(
                R.id.widget_secondary_chip,
                actionPi(context, 6600 + appWidgetId, WidgetActionReceiver.ACTION_TOGGLE_AGENDA_DAY, appWidgetId = appWidgetId)
            )

            rv.setViewVisibility(R.id.widget_action_btn, View.VISIBLE)
            rv.setInt(R.id.widget_action_btn, "setBackgroundResource", palette.pillRes)
            rv.setTextColor(R.id.widget_action_btn, palette.pillText)
            rv.setTextViewText(R.id.widget_action_btn, if (size.isNarrow) "＋" else "＋ 日程")

            val openCalPi = launchPi(context, 4010, DeepLinkRouter.ROUTE_CALENDAR_DAY)
            rv.setOnClickPendingIntent(R.id.widget_icon, openCalPi)
            rv.setOnClickPendingIntent(R.id.widget_title, openCalPi)
            rv.setOnClickPendingIntent(R.id.widget_action_btn, launchPi(context, 4011, DeepLinkRouter.ROUTE_EVENT_EDITOR, -1L))

            rv.setTextViewText(
                R.id.widget_empty,
                if (dayOffset == 0) "今天没有日程，享受当下 ✨" else "明天暂无日程安排 ✨"
            )
            rv.setTextColor(R.id.widget_empty, palette.secondaryText)
            rv.setOnClickPendingIntent(R.id.widget_empty, openCalPi)
            rv.setViewVisibility(R.id.widget_undo_bar, View.GONE)

            bindScrollableList(context, rv, appWidgetId, ShichengWidgetListService.TYPE_AGENDA, 7200 + appWidgetId)

            if (snap.totalCount > snap.shownCount) {
                rv.setViewVisibility(R.id.widget_footer, View.VISIBLE)
                rv.setTextViewText(R.id.widget_footer, "还有 ${snap.totalCount - snap.shownCount} 项日程，点此展开…")
                rv.setTextColor(R.id.widget_footer, palette.secondaryText)
                rv.setOnClickPendingIntent(R.id.widget_footer, openCalPi)
            } else {
                rv.setViewVisibility(R.id.widget_footer, View.GONE)
            }
            WidgetListQueries.cacheRows(ShichengWidgetListService.TYPE_AGENDA, appWidgetId, snap.rows)
            mgr.updateAppWidget(appWidgetId, rv)
        }
        mgr.notifyAppWidgetViewDataChanged(ids, R.id.widget_list_view)
        if (pref.calendarShowCourses) {
            WidgetMidnightScheduler.scheduleNextCourseBoundaryRefresh(context)
        }
    }

    internal suspend fun updateQuickAdd(
        context: Context,
        mgr: AppWidgetManager,
        ids: IntArray,
        snapshot: WidgetDataSnapshot? = null
    ) {
        val app = context.applicationContext as? ShichengApp ?: return
        val pref = snapshot?.pref ?: app.container.prefs.getSnapshot()
        val palette = WidgetThemeResolver.resolvePalette(context, pref.widgetThemeMode, pref.themeStyle, pref.widgetBgOpacity)
        val focusRunning = app.container.focusEngine.state.value.phase != FocusPhase.IDLE

        ids.forEach { appWidgetId ->
            val size = WidgetThemeResolver.resolveSize(mgr, appWidgetId)
            val rv = RemoteViews(context.packageName, R.layout.widget_quick_add)
            rv.setInt(R.id.widget_root, "setBackgroundResource", palette.bgRes)

            val tileIds = intArrayOf(
                R.id.widget_quick_task,
                R.id.widget_quick_event,
                R.id.widget_quick_focus,
                R.id.widget_quick_countdown
            )
            val lblIds = intArrayOf(
                R.id.widget_quick_task_lbl,
                R.id.widget_quick_event_lbl,
                R.id.widget_quick_focus_lbl,
                R.id.widget_quick_countdown_lbl
            )
            tileIds.forEach { rv.setInt(it, "setBackgroundResource", palette.chipRes) }
            lblIds.forEach {
                rv.setTextColor(it, palette.primaryText)
                rv.setTextViewTextSize(it, TypedValue.COMPLEX_UNIT_SP, if (size.isNarrow) 10f else 11f)
            }
            rv.setTextViewText(R.id.widget_quick_focus_lbl, if (focusRunning) "专注中" else "专注")
            if (focusRunning) {
                rv.setTextColor(R.id.widget_quick_focus_lbl, palette.accentText)
            }

            // Very narrow 2x1 phones gracefully show 3 spacious buttons instead of cramming 4
            rv.setViewVisibility(
                R.id.widget_quick_countdown,
                if (size.isVeryNarrow) View.GONE else View.VISIBLE
            )

            rv.setOnClickPendingIntent(R.id.widget_quick_task, launchPi(context, 4020, DeepLinkRouter.ROUTE_TASK_EDITOR_NEW))
            rv.setOnClickPendingIntent(R.id.widget_quick_event, launchPi(context, 4021, DeepLinkRouter.ROUTE_EVENT_EDITOR, -1L))
            rv.setOnClickPendingIntent(
                R.id.widget_quick_focus,
                actionPi(context, 5220, WidgetActionReceiver.ACTION_QUICK_FOCUS)
            )
            rv.setOnClickPendingIntent(R.id.widget_quick_countdown, launchPi(context, 4022, DeepLinkRouter.ROUTE_COUNTDOWN_EDITOR, -1L))
            mgr.updateAppWidget(appWidgetId, rv)
        }
    }

    internal suspend fun updateTodayHabits(
        context: Context,
        mgr: AppWidgetManager,
        ids: IntArray,
        snapshot: WidgetDataSnapshot? = null
    ) {
        val app = context.applicationContext as? ShichengApp ?: return
        val data = snapshot ?: WidgetDataSnapshot(app, app.container.prefs.getSnapshot())
        val pref = data.pref
        val palette = WidgetThemeResolver.resolvePalette(context, pref.widgetThemeMode, pref.themeStyle, pref.widgetBgOpacity)

        ids.forEach { appWidgetId ->
            val size = WidgetThemeResolver.resolveSize(mgr, appWidgetId)
            val pendingOnly = WidgetInstanceStore.isHabitPendingOnly(context, appWidgetId)
            val (snap, checkedCount, totalActive) = WidgetListQueries.loadTodayHabits(app, pref, palette, pendingOnly, data)
            val rv = RemoteViews(context.packageName, R.layout.widget_list_card)
            rv.setInt(R.id.widget_root, "setBackgroundResource", palette.bgRes)
            rv.setImageViewResource(R.id.widget_icon, R.drawable.ic_widget_today_habits)
            rv.setTextViewText(R.id.widget_title, "今日习惯（$checkedCount/${snap.totalCount}）")
            rv.setTextColor(R.id.widget_title, palette.primaryText)
            rv.setTextViewTextSize(R.id.widget_title, TypedValue.COMPLEX_UNIT_SP, if (size.isNarrow) 13f else 14f)

            // Pending-only vs All filter chip
            rv.setViewVisibility(R.id.widget_secondary_chip, View.VISIBLE)
            rv.setInt(R.id.widget_secondary_chip, "setBackgroundResource", palette.chipRes)
            rv.setTextViewText(R.id.widget_secondary_chip, if (pendingOnly) "未打卡 ▾" else "全部 ▾")
            rv.setTextColor(R.id.widget_secondary_chip, palette.primaryText)
            rv.setOnClickPendingIntent(
                R.id.widget_secondary_chip,
                actionPi(context, 6700 + appWidgetId, WidgetActionReceiver.ACTION_TOGGLE_HABIT_FILTER, appWidgetId = appWidgetId)
            )

            // Quick add habit button matching other list widgets
            rv.setViewVisibility(R.id.widget_action_btn, View.VISIBLE)
            rv.setInt(R.id.widget_action_btn, "setBackgroundResource", palette.pillRes)
            rv.setTextColor(R.id.widget_action_btn, palette.pillText)
            rv.setTextViewText(R.id.widget_action_btn, if (size.isNarrow) "＋" else "＋ 新建")

            val openHabitsPi = launchPi(context, 4030, DeepLinkRouter.ROUTE_HABITS)
            rv.setOnClickPendingIntent(R.id.widget_icon, openHabitsPi)
            rv.setOnClickPendingIntent(R.id.widget_title, openHabitsPi)
            rv.setOnClickPendingIntent(R.id.widget_action_btn, launchPi(context, 4031, DeepLinkRouter.ROUTE_HABIT_EDITOR_NEW))

            val emptyMsg = snap.subtitleHint ?: if (totalActive == 0) "还没有习惯，点我创建" else "今日习惯都完成啦 🎉"
            rv.setTextViewText(R.id.widget_empty, emptyMsg)
            rv.setTextColor(R.id.widget_empty, palette.secondaryText)
            rv.setOnClickPendingIntent(R.id.widget_empty, openHabitsPi)
            rv.setViewVisibility(R.id.widget_undo_bar, View.GONE)

            bindScrollableList(context, rv, appWidgetId, ShichengWidgetListService.TYPE_HABITS, 7300 + appWidgetId)

            val displayedPoolCount = snap.filteredTotalCount
            if (displayedPoolCount > snap.shownCount) {
                rv.setViewVisibility(R.id.widget_footer, View.VISIBLE)
                rv.setTextViewText(R.id.widget_footer, "还有 ${displayedPoolCount - snap.shownCount} 个习惯，点此查看全部…")
                rv.setTextColor(R.id.widget_footer, palette.secondaryText)
                rv.setOnClickPendingIntent(R.id.widget_footer, openHabitsPi)
            } else {
                rv.setViewVisibility(R.id.widget_footer, View.GONE)
            }
            WidgetListQueries.cacheRows(ShichengWidgetListService.TYPE_HABITS, appWidgetId, snap.rows)
            mgr.updateAppWidget(appWidgetId, rv)
        }
        mgr.notifyAppWidgetViewDataChanged(ids, R.id.widget_list_view)
    }

    internal suspend fun updateFocusControl(
        context: Context,
        mgr: AppWidgetManager,
        ids: IntArray,
        snapshot: WidgetDataSnapshot? = null
    ) {
        val app = context.applicationContext as? ShichengApp ?: return
        val data = snapshot ?: WidgetDataSnapshot(app, app.container.prefs.getSnapshot())
        val pref = data.pref
        val palette = WidgetThemeResolver.resolvePalette(context, pref.widgetThemeMode, pref.themeStyle, pref.widgetBgOpacity)
        val st = app.container.focusEngine.state.value
        val chronoBase = app.container.focusEngine.currentChronometerBaseElapsedMs()
        val useLiveChrono = st.phase != FocusPhase.IDLE && !st.isPaused && st.pendingCompletion == null && chronoBase > 0L

        val today = DateTimeUtil.today()
        val todayStart = today.toStartOfDayMillis()
        val todayEnd = today.toEndOfDayMillis()
        val sessions = data.getFocusSessions()
        val todayPomos = sessions.count {
            it.completed &&
                it.mode == 0 &&
                it.effectiveSeconds >= FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS &&
                it.finishedAt in todayStart..todayEnd
        }
        val tasksById = data.getTasks().associateBy { it.id }
        val subtasksById = data.getSubtasks().associateBy { it.id }
        val completedRecordsById = if (pref.focusGoalExcludedKeywords.isNotEmpty()) {
            data.getCompletedRecords().associateBy { it.taskId }
        } else {
            emptyMap()
        }
        val todayGoalMins = FocusGoalFilter.computeDayGoalBreakdown(
            sessions = sessions,
            date = today,
            excludedTaskIds = pref.focusGoalExcludedTaskIds,
            excludedKeywords = pref.focusGoalExcludedKeywords,
            tasksById = tasksById,
            subtasksById = subtasksById,
            completedRecordsById = completedRecordsById
        ).goalMinutes

        ids.forEach { appWidgetId ->
            val size = WidgetThemeResolver.resolveSize(mgr, appWidgetId)
            val rv = RemoteViews(context.packageName, R.layout.widget_focus_control)
            rv.setInt(R.id.widget_root, "setBackgroundResource", palette.bgRes)
            rv.setImageViewResource(R.id.widget_icon, R.drawable.ic_widget_focus_control)

            val pendingComp = st.pendingCompletion
            val phaseLabel = when {
                pendingComp != null -> "${pendingComp.completedPhase.label}完成"
                st.isPaused -> "${st.phase.label} · 已暂停"
                else -> st.phase.label
            }
            rv.setTextViewText(R.id.widget_focus_phase, phaseLabel)
            rv.setTextColor(R.id.widget_focus_phase, palette.primaryText)

            val statsText = if (size.isNarrow) {
                "${todayPomos}🍅 ${todayGoalMins}分"
            } else {
                "今日 ${todayPomos}🍅 · ${todayGoalMins}/${pref.focusDailyGoalMinutes}分"
            }
            rv.setTextViewText(R.id.widget_focus_count, statsText)
            rv.setTextColor(R.id.widget_focus_count, palette.secondaryText)

            // Bound task or completion hint line
            val taskLine = when {
                pendingComp != null && pendingComp.hasNextSprintTask ->
                    "连跑下一项：${pendingComp.nextSprintTaskTitle?.takeIf { it.isNotBlank() } ?: "下一项任务"}"
                pendingComp != null && pendingComp.suggestedNextPhase != null ->
                    "下一步：${pendingComp.suggestedNextPhase.label}（${pendingComp.suggestedNextDurationSeconds / 60}分钟）"
                !st.boundTaskTitle.isNullOrBlank() -> "当前任务：${st.boundTaskTitle}"
                else -> null
            }
            if (taskLine != null) {
                rv.setViewVisibility(R.id.widget_focus_task, View.VISIBLE)
                rv.setTextViewText(R.id.widget_focus_task, taskLine)
                rv.setTextColor(R.id.widget_focus_task, palette.secondaryText)
            } else {
                rv.setViewVisibility(R.id.widget_focus_task, View.GONE)
            }

            // Native Chronometer when actively ticking (zero 1s IPCs!); static TextView when idle/paused
            val timerSp = when {
                size.isVeryNarrow -> 23f
                size.isNarrow -> 26f
                size.isWide -> 32f
                else -> 28f
            }
            val isCountUpPhase = st.phase == FocusPhase.STOPWATCH || st.phase == FocusPhase.FLOW_OVERTIME
            if (useLiveChrono) {
                rv.setViewVisibility(R.id.widget_focus_timer, View.GONE)
                rv.setViewVisibility(R.id.widget_focus_chronometer, View.VISIBLE)
                rv.setTextColor(R.id.widget_focus_chronometer, palette.accentText)
                rv.setTextViewTextSize(R.id.widget_focus_chronometer, TypedValue.COMPLEX_UNIT_SP, timerSp)
                rv.setChronometer(R.id.widget_focus_chronometer, chronoBase, null, true)
                rv.setChronometerCountDown(R.id.widget_focus_chronometer, !isCountUpPhase)
            } else {
                rv.setChronometer(R.id.widget_focus_chronometer, 0L, null, false)
                rv.setViewVisibility(R.id.widget_focus_chronometer, View.GONE)
                rv.setViewVisibility(R.id.widget_focus_timer, View.VISIBLE)
                rv.setTextViewText(R.id.widget_focus_timer, st.formattedTime())
                rv.setTextColor(R.id.widget_focus_timer, palette.accentText)
                rv.setTextViewTextSize(R.id.widget_focus_timer, TypedValue.COMPLEX_UNIT_SP, timerSp)
            }

            // Theme-matched progress bar for timed running/paused phases
            val showProgress = pendingComp == null &&
                st.phase != FocusPhase.IDLE &&
                !isCountUpPhase &&
                st.totalPhaseSeconds > 0
            if (showProgress) {
                val elapsed = (st.totalPhaseSeconds - st.displaySeconds).coerceIn(0, st.totalPhaseSeconds)
                val progress = ((elapsed.toFloat() / st.totalPhaseSeconds.toFloat()) * 1000f).toInt().coerceIn(0, 1000)
                rv.setViewVisibility(R.id.widget_focus_progress, View.VISIBLE)
                rv.setProgressBar(R.id.widget_focus_progress, 1000, progress, false)
                applyProgressTheme(rv, R.id.widget_focus_progress, palette)
            } else {
                rv.setViewVisibility(R.id.widget_focus_progress, View.GONE)
            }

            // Theme-matched pills
            rv.setInt(R.id.widget_focus_primary_btn, "setBackgroundResource", palette.pillRes)
            rv.setTextColor(R.id.widget_focus_primary_btn, palette.pillText)
            rv.setInt(R.id.widget_focus_stop_btn, "setBackgroundResource", palette.chipRes)
            rv.setTextColor(R.id.widget_focus_stop_btn, palette.focusAccent)

            val openFocusPi = launchPi(context, 4040, DeepLinkRouter.ROUTE_FOCUS)
            rv.setOnClickPendingIntent(R.id.widget_icon, openFocusPi)
            rv.setOnClickPendingIntent(R.id.widget_focus_phase, openFocusPi)
            rv.setOnClickPendingIntent(R.id.widget_focus_timer, openFocusPi)
            rv.setOnClickPendingIntent(R.id.widget_focus_chronometer, openFocusPi)
            rv.setOnClickPendingIntent(R.id.widget_focus_task, openFocusPi)

            when {
                pendingComp != null -> {
                    val useSprintAdvance = pendingComp.hasNextSprintTask && pendingComp.suggestedNextPhase != FocusPhase.FOCUSING
                    val nextLabel = when {
                        pendingComp.hasNextSprintTask -> "连跑下一项"
                        pendingComp.suggestedNextPhase == FocusPhase.SHORT_BREAK -> "开始短休"
                        pendingComp.suggestedNextPhase == FocusPhase.LONG_BREAK -> "开始长休"
                        pendingComp.suggestedNextPhase == FocusPhase.FOCUSING -> "下一轮专注"
                        else -> "完成确认"
                    }
                    rv.setTextViewText(R.id.widget_focus_primary_btn, nextLabel)
                    rv.setOnClickPendingIntent(
                        R.id.widget_focus_primary_btn,
                        if (useSprintAdvance) {
                            actionPi(context, 5210, WidgetActionReceiver.ACTION_FOCUS_ADVANCE_SPRINT)
                        } else {
                            actionPi(context, 5206, WidgetActionReceiver.ACTION_FOCUS_CONFIRM_NEXT)
                        }
                    )
                    rv.setViewVisibility(R.id.widget_focus_stop_btn, View.VISIBLE)
                    rv.setTextViewText(R.id.widget_focus_stop_btn, "结束")
                    rv.setOnClickPendingIntent(
                        R.id.widget_focus_stop_btn,
                        actionPi(context, 5207, WidgetActionReceiver.ACTION_FOCUS_DISMISS_COMPLETION)
                    )
                    rv.setViewVisibility(R.id.widget_focus_modes_row, View.GONE)
                }
                st.phase == FocusPhase.IDLE -> {
                    rv.setTextViewText(R.id.widget_focus_primary_btn, "开始番茄 (${pref.focusPomodoroMinutes}分)")
                    rv.setOnClickPendingIntent(R.id.widget_focus_primary_btn, actionPi(context, 5201, WidgetActionReceiver.ACTION_FOCUS_START))
                    rv.setViewVisibility(R.id.widget_focus_stop_btn, View.GONE)

                    // Show quick mode switches when height permits
                    val showModes = !size.isCompactHeight
                    rv.setViewVisibility(R.id.widget_focus_modes_row, if (showModes) View.VISIBLE else View.GONE)
                    if (showModes) {
                        rv.setInt(R.id.widget_focus_stopwatch_btn, "setBackgroundResource", palette.chipRes)
                        rv.setTextColor(R.id.widget_focus_stopwatch_btn, palette.primaryText)
                        rv.setOnClickPendingIntent(
                            R.id.widget_focus_stopwatch_btn,
                            actionPi(context, 5208, WidgetActionReceiver.ACTION_FOCUS_START_STOPWATCH)
                        )
                        rv.setInt(R.id.widget_focus_countdown_btn, "setBackgroundResource", palette.chipRes)
                        rv.setTextColor(R.id.widget_focus_countdown_btn, palette.accentText)
                        rv.setTextViewText(R.id.widget_focus_countdown_btn, "⚡ 先做5分")
                        rv.setOnClickPendingIntent(
                            R.id.widget_focus_countdown_btn,
                            actionPi(context, 5209, WidgetActionReceiver.ACTION_FOCUS_START_FIVE_MIN)
                        )
                    }
                }
                st.isPaused -> {
                    val isBreak = st.phase == FocusPhase.SHORT_BREAK || st.phase == FocusPhase.LONG_BREAK
                    val isStakedCountdown = st.phase == FocusPhase.COUNTDOWN && st.activeStakeBeans > 0
                    val isGuardedFocus = st.phase == FocusPhase.FOCUSING || isStakedCountdown
                    val guardedElapsedSecs = if (isGuardedFocus) {
                        (st.totalPhaseSeconds - st.displaySeconds)
                            .coerceAtLeast(0)
                            .coerceAtLeast(app.container.focusEngine.currentElapsedActiveSeconds())
                    } else 0
                    val stopLabel = when {
                        isBreak -> "跳过"
                        st.phase == FocusPhase.FLOW_OVERTIME -> "结算"
                        isGuardedFocus && guardedElapsedSecs < 60 && st.activeStakeBeans <= 0 -> "放弃"
                        else -> "结束"
                    }
                    val stopPi = when {
                        isBreak -> actionPi(context, 5203, WidgetActionReceiver.ACTION_FOCUS_SKIP_BREAK)
                        isGuardedFocus && (guardedElapsedSecs >= 60 || st.activeStakeBeans > 0) ->
                            launchPi(context, 4041, DeepLinkRouter.ROUTE_FOCUS)
                        else -> actionPi(context, 5203, WidgetActionReceiver.ACTION_FOCUS_STOP)
                    }
                    rv.setTextViewText(R.id.widget_focus_primary_btn, "继续")
                    rv.setOnClickPendingIntent(R.id.widget_focus_primary_btn, actionPi(context, 5202, WidgetActionReceiver.ACTION_FOCUS_RESUME))
                    rv.setViewVisibility(R.id.widget_focus_stop_btn, View.VISIBLE)
                    rv.setTextViewText(R.id.widget_focus_stop_btn, stopLabel)
                    rv.setOnClickPendingIntent(R.id.widget_focus_stop_btn, stopPi)
                    rv.setViewVisibility(R.id.widget_focus_modes_row, View.GONE)
                }
                else -> {
                    val isBreak = st.phase == FocusPhase.SHORT_BREAK || st.phase == FocusPhase.LONG_BREAK
                    val isStakedCountdown = st.phase == FocusPhase.COUNTDOWN && st.activeStakeBeans > 0
                    val isGuardedFocus = st.phase == FocusPhase.FOCUSING || isStakedCountdown
                    val guardedElapsedSecs = if (isGuardedFocus) {
                        (st.totalPhaseSeconds - st.displaySeconds)
                            .coerceAtLeast(0)
                            .coerceAtLeast(app.container.focusEngine.currentElapsedActiveSeconds())
                    } else 0
                    val stopLabel = when {
                        isBreak -> "跳过"
                        st.phase == FocusPhase.FLOW_OVERTIME -> "结算"
                        isGuardedFocus && guardedElapsedSecs < 60 && st.activeStakeBeans <= 0 -> "放弃"
                        else -> "结束"
                    }
                    val stopPi = when {
                        isBreak -> actionPi(context, 5205, WidgetActionReceiver.ACTION_FOCUS_SKIP_BREAK)
                        isGuardedFocus && (guardedElapsedSecs >= 60 || st.activeStakeBeans > 0) ->
                            launchPi(context, 4042, DeepLinkRouter.ROUTE_FOCUS)
                        else -> actionPi(context, 5205, WidgetActionReceiver.ACTION_FOCUS_STOP)
                    }
                    rv.setTextViewText(R.id.widget_focus_primary_btn, "暂停")
                    rv.setOnClickPendingIntent(R.id.widget_focus_primary_btn, actionPi(context, 5204, WidgetActionReceiver.ACTION_FOCUS_PAUSE))
                    rv.setViewVisibility(R.id.widget_focus_stop_btn, View.VISIBLE)
                    rv.setTextViewText(R.id.widget_focus_stop_btn, stopLabel)
                    rv.setOnClickPendingIntent(R.id.widget_focus_stop_btn, stopPi)
                    rv.setViewVisibility(R.id.widget_focus_modes_row, View.GONE)
                }
            }
            mgr.updateAppWidget(appWidgetId, rv)
        }
    }

    internal suspend fun updateCountdown(
        context: Context,
        mgr: AppWidgetManager,
        ids: IntArray,
        snapshot: WidgetDataSnapshot? = null
    ) {
        val app = context.applicationContext as? ShichengApp ?: return
        val data = snapshot ?: WidgetDataSnapshot(app, app.container.prefs.getSnapshot())
        val pref = data.pref
        val palette = WidgetThemeResolver.resolvePalette(context, pref.widgetThemeMode, pref.themeStyle, pref.widgetBgOpacity)
        val sorted = CountdownEngine.sortCountdowns(
            data.getCountdowns().filter { !it.isTrashed }
        )

        ids.forEach { appWidgetId ->
            val size = WidgetThemeResolver.resolveSize(mgr, appWidgetId)
            val rv = RemoteViews(context.packageName, R.layout.widget_countdown)
            rv.setImageViewResource(R.id.widget_icon, R.drawable.ic_widget_countdown)

            val daysSp = when {
                size.isVeryNarrow -> 21f
                size.isNarrow -> 24f
                size.isWide -> 32f
                else -> 26f
            }
            rv.setTextViewTextSize(R.id.widget_cd_days, TypedValue.COMPLEX_UNIT_SP, daysSp)

            if (sorted.isEmpty()) {
                rv.setInt(R.id.widget_root, "setBackgroundResource", palette.bgRes)
                rv.setViewVisibility(R.id.widget_cd_card_bg, View.GONE)
                rv.setTextColor(R.id.widget_cd_name, palette.primaryText)
                rv.setTextColor(R.id.widget_cd_days, palette.accentText)
                rv.setTextColor(R.id.widget_cd_sub, palette.secondaryText)
                rv.setViewVisibility(R.id.widget_cd_prev, View.GONE)
                rv.setViewVisibility(R.id.widget_cd_index, View.GONE)
                rv.setViewVisibility(R.id.widget_cd_next, View.GONE)
                rv.setTextViewText(R.id.widget_cd_name, "倒计时")
                rv.setTextViewText(R.id.widget_cd_days, "暂无倒计时")
                rv.setTextViewText(R.id.widget_cd_sub, "点我前往创建")
                rv.setOnClickPendingIntent(R.id.widget_root, launchPi(context, 4050, DeepLinkRouter.ROUTE_COUNTDOWN))
            } else {
                val boundId = WidgetInstanceStore.getBoundCountdownId(context, appWidgetId)
                val useCardTheme = WidgetInstanceStore.isCountdownUseCardTheme(context, appWidgetId)
                val idx = sorted.indexOfFirst { it.first.id == boundId }.let { if (it >= 0) it else 0 }
                val (cd, info) = sorted[idx]

                val primaryColor: Int
                val daysColor: Int
                val subColor: Int
                val pinColor: Int
                val chipRes: Int
                val chipTextColor: Int

                if (useCardTheme) {
                    val cardVisual = CountdownWidgetCardRenderer.render(cd, palette, pref.widgetBgOpacity)
                    rv.setInt(R.id.widget_root, "setBackgroundResource", 0)
                    rv.setViewVisibility(R.id.widget_cd_card_bg, View.VISIBLE)
                    rv.setImageViewBitmap(R.id.widget_cd_card_bg, cardVisual.backgroundBitmap)
                    primaryColor = cardVisual.primaryText
                    daysColor = cardVisual.daysText
                    subColor = cardVisual.subText
                    pinColor = cardVisual.pinText
                    chipRes = cardVisual.chipRes
                    chipTextColor = cardVisual.chipText
                } else {
                    rv.setInt(R.id.widget_root, "setBackgroundResource", palette.bgRes)
                    rv.setViewVisibility(R.id.widget_cd_card_bg, View.GONE)
                    primaryColor = palette.primaryText
                    daysColor = palette.accentText
                    subColor = palette.secondaryText
                    pinColor = palette.pinnedText
                    chipRes = palette.chipRes
                    chipTextColor = palette.primaryText
                }

                rv.setTextColor(R.id.widget_cd_name, primaryColor)
                rv.setTextColor(R.id.widget_cd_days, daysColor)
                rv.setTextColor(R.id.widget_cd_sub, subColor)

                if (sorted.size > 1) {
                    rv.setViewVisibility(R.id.widget_cd_prev, View.VISIBLE)
                    rv.setViewVisibility(R.id.widget_cd_next, View.VISIBLE)
                    rv.setInt(R.id.widget_cd_prev, "setBackgroundResource", chipRes)
                    rv.setInt(R.id.widget_cd_next, "setBackgroundResource", chipRes)
                    rv.setTextColor(R.id.widget_cd_prev, chipTextColor)
                    rv.setTextColor(R.id.widget_cd_next, chipTextColor)
                    rv.setOnClickPendingIntent(
                        R.id.widget_cd_prev,
                        actionPi(context, 6200 + appWidgetId, WidgetActionReceiver.ACTION_COUNTDOWN_PREV, appWidgetId = appWidgetId)
                    )
                    rv.setOnClickPendingIntent(
                        R.id.widget_cd_next,
                        actionPi(context, 6400 + appWidgetId, WidgetActionReceiver.ACTION_COUNTDOWN_NEXT, appWidgetId = appWidgetId)
                    )
                    if (!size.isVeryNarrow) {
                        rv.setViewVisibility(R.id.widget_cd_index, View.VISIBLE)
                        rv.setTextViewText(R.id.widget_cd_index, "${idx + 1}/${sorted.size}")
                        rv.setTextColor(R.id.widget_cd_index, subColor)
                    } else {
                        rv.setViewVisibility(R.id.widget_cd_index, View.GONE)
                    }
                } else {
                    rv.setViewVisibility(R.id.widget_cd_prev, View.GONE)
                    rv.setViewVisibility(R.id.widget_cd_index, View.GONE)
                    rv.setViewVisibility(R.id.widget_cd_next, View.GONE)
                }

                val titleText: CharSequence = if (cd.isPinned) {
                    WidgetThemeResolver.buildPinnedText("", "[置顶] ", "${cd.icon} ${cd.name}", pinColor)
                } else {
                    "${cd.icon} ${cd.name}"
                }
                rv.setTextViewText(R.id.widget_cd_name, titleText)
                val daysTxt = when {
                    info.daysRemaining == 0 -> "就是今天"
                    info.daysRemaining > 0 -> "${info.daysRemaining} 天"
                    else -> "已过 ${-info.daysRemaining} 天"
                }
                rv.setTextViewText(R.id.widget_cd_days, daysTxt)
                val sub = listOfNotNull(
                    info.nextSolarDate.toIsoString(),
                    info.lunarLabel,
                    info.milestoneLabel
                ).joinToString(" · ")
                rv.setTextViewText(R.id.widget_cd_sub, sub)

                val openCdPi = launchPi(context, 4050 + appWidgetId, DeepLinkRouter.ROUTE_COUNTDOWN)
                rv.setOnClickPendingIntent(R.id.widget_icon, openCdPi)
                rv.setOnClickPendingIntent(R.id.widget_cd_name, openCdPi)
                rv.setOnClickPendingIntent(R.id.widget_cd_days, openCdPi)
                rv.setOnClickPendingIntent(R.id.widget_cd_sub, openCdPi)
            }
            mgr.updateAppWidget(appWidgetId, rv)
        }
    }

    internal suspend fun updateTodayCourses(
        context: Context,
        mgr: AppWidgetManager,
        ids: IntArray,
        snapshot: WidgetDataSnapshot? = null
    ) {
        val app = context.applicationContext as? ShichengApp ?: return
        val data = snapshot ?: WidgetDataSnapshot(app, app.container.prefs.getSnapshot())
        val pref = data.pref
        val palette = WidgetThemeResolver.resolvePalette(context, pref.widgetThemeMode, pref.themeStyle, pref.widgetBgOpacity)
        val (week, snap) = WidgetListQueries.loadTodayCourses(app, pref, palette, data)

        ids.forEach { appWidgetId ->
            val size = WidgetThemeResolver.resolveSize(mgr, appWidgetId)
            val rv = RemoteViews(context.packageName, R.layout.widget_list_card)
            rv.setInt(R.id.widget_root, "setBackgroundResource", palette.bgRes)
            rv.setImageViewResource(R.id.widget_icon, R.drawable.ic_widget_today_courses)
            rv.setTextViewText(R.id.widget_title, "今日课程 · 第${week}周")
            rv.setTextColor(R.id.widget_title, palette.primaryText)
            rv.setTextViewTextSize(R.id.widget_title, TypedValue.COMPLEX_UNIT_SP, if (size.isNarrow) 13f else 14f)
            rv.setViewVisibility(R.id.widget_secondary_chip, View.GONE)
            rv.setViewVisibility(R.id.widget_action_btn, View.GONE)
            rv.setViewVisibility(R.id.widget_undo_bar, View.GONE)

            val openCoursesPi = launchPi(context, 4060, DeepLinkRouter.ROUTE_COURSES)
            rv.setOnClickPendingIntent(R.id.widget_icon, openCoursesPi)
            rv.setOnClickPendingIntent(R.id.widget_title, openCoursesPi)

            rv.setTextViewText(R.id.widget_empty, snap.subtitleHint ?: "今天没有课 🎉")
            rv.setTextColor(R.id.widget_empty, palette.secondaryText)
            rv.setOnClickPendingIntent(R.id.widget_empty, openCoursesPi)

            bindScrollableList(context, rv, appWidgetId, ShichengWidgetListService.TYPE_COURSES, 7400 + appWidgetId)

            if (snap.totalCount > snap.shownCount) {
                rv.setViewVisibility(R.id.widget_footer, View.VISIBLE)
                rv.setTextViewText(R.id.widget_footer, "还有 ${snap.totalCount - snap.shownCount} 节课，点此查看课表…")
                rv.setTextColor(R.id.widget_footer, palette.secondaryText)
                rv.setOnClickPendingIntent(R.id.widget_footer, openCoursesPi)
            } else {
                rv.setViewVisibility(R.id.widget_footer, View.GONE)
            }
            WidgetListQueries.cacheRows(ShichengWidgetListService.TYPE_COURSES, appWidgetId, snap.rows)
            mgr.updateAppWidget(appWidgetId, rv)
        }
        mgr.notifyAppWidgetViewDataChanged(ids, R.id.widget_list_view)
        // Arm exact alarm for the next class start/end bell so ongoing/ended state flips right on time
        WidgetMidnightScheduler.scheduleNextCourseBoundaryRefresh(context)
    }

    internal suspend fun updateQuadHub(
        context: Context,
        mgr: AppWidgetManager,
        ids: IntArray,
        snapshot: WidgetDataSnapshot? = null
    ) {
        val app = context.applicationContext as? ShichengApp ?: return
        val data = snapshot ?: WidgetDataSnapshot(app, app.container.prefs.getSnapshot())
        val pref = data.pref
        val palette = WidgetThemeResolver.resolvePalette(context, pref.widgetThemeMode, pref.themeStyle, pref.widgetBgOpacity)
        val today = DateTimeUtil.today()

        val todayIso = today.toIsoString()
        val allTasks = data.getTasks().filter { !it.isNote }
        val tasksById = allTasks.associateBy { it.id }
        val subtasksById = data.getSubtasks().associateBy { it.id }
        val mitDoneSnaps = com.example.core.CompletedTaskLedger.parseMitDoneSnapshots(
            pref.dailyMitDoneSnapshotsJson,
            todayIso
        )
        val mitTodayItems = if (pref.dailyMitDateIso == todayIso) {
            com.example.core.CompletedTaskLedger.resolveMitItems(
                mitIds = pref.dailyMitTaskIds,
                tasksById = tasksById,
                subtasksById = subtasksById,
                doneSnapshotIds = mitDoneSnaps.map { it.taskId }.toSet()
            )
        } else {
            emptyList()
        }
        val mitParentTaskIdsToday = mitTodayItems.filter { !it.isDone }.map { it.taskId }.toSet()
        val mitSubtaskParentIdsToday = mitTodayItems.filter { !it.isDone && it.isSubtask }.map { it.taskId }.toSet()
        val activeWidgetTasks = allTasks.filter { t ->
            t.status == TaskStatus.TODO || (t.status == TaskStatus.DONE && t.id in mitSubtaskParentIdsToday)
        }
        val totalTodoCount = activeWidgetTasks.size
        val todayDueTodoCount = activeWidgetTasks.count { t ->
            if (t.id in mitParentTaskIdsToday) return@count true
            val due = t.dueAt ?: return@count false
            DateTimeUtil.fromMillis(due) <= today
        }
        val todayTaskCount = allTasks.count { TaskScheduleEngine.isVisibleOnDate(it, today, today) }
        val todayEventCount = data.getEvents()
            .filter { !it.isTrashed && !com.example.core.TimeboxEventUtil.isTaskTimeboxEvent(it) }
            .count { ev ->
                RecurrenceEngine.resolveEventOccurrenceOnDate(
                    startTime = ev.startTime,
                    endTime = ev.endTime,
                    isAllDay = ev.isAllDay,
                    recurrenceRule = ev.recurrenceRule,
                    exceptionDatesCsv = ev.exceptionDatesCsv,
                    targetDate = today
                ) != null
            }
        val todayCourseCount = if (pref.calendarShowCourses) {
            val courses = data.getCourses().filter { !it.isTrashed }
            CourseScheduleEngine.coursesForDate(courses, pref.semesterStartDateIso, today).second.size
        } else 0

        val allHabits = data.getHabits().filter { !it.isArchived && !it.isTrashed }
        val allHabitLogs = data.getHabitLogs()
        val logsByHabit = allHabitLogs.groupBy { it.habitId }
        val allHabitFreezes = data.getHabitFreezes()
        val freezesByHabit = allHabitFreezes.groupBy { it.habitId }
        var checkedHabits = 0
        var effectiveActiveHabits = 0
        var bestCurrentStreak = 0
        allHabits.forEach { h ->
            val hs = HabitStatsEngine.computeStats(h, logsByHabit[h.id].orEmpty(), freezesByHabit[h.id].orEmpty(), today)
            if (hs.currentStreak > bestCurrentStreak) bestCurrentStreak = hs.currentStreak
            if (HabitStatsEngine.isScheduledDay(h, today)) {
                if (hs.isTodayChecked) checkedHabits++
                if (hs.isTodayChecked || (!hs.isTodayFrozen && !hs.isTodaySkipped)) effectiveActiveHabits++
            }
        }

        val sessions = data.getFocusSessions()
        val completedRecords = data.getCompletedRecords()
        val completedRecordsById = if (pref.focusGoalExcludedKeywords.isNotEmpty()) {
            completedRecords.associateBy { it.taskId }
        } else {
            emptyMap()
        }
        val todayFocusMin = FocusGoalFilter.computeDayGoalBreakdown(
            sessions = sessions,
            date = today,
            excludedTaskIds = pref.focusGoalExcludedTaskIds,
            excludedKeywords = pref.focusGoalExcludedKeywords,
            tasksById = tasksById,
            subtasksById = subtasksById,
            completedRecordsById = completedRecordsById
        ).goalMinutes
        val goalMins = pref.focusDailyGoalMinutes.coerceAtLeast(1)
        val focusProgress = ((todayFocusMin.toFloat() / goalMins.toFloat()) * 1000f).toInt().coerceIn(0, 1000)

        // Compute today's daily achievements for the bottom Stats/Achievement bar
        val dailyReport = AchievementEngine.computePeriodAchievementReport(
            range = StatsDateRange(
                granularity = StatsPeriodGranularity.DAY,
                startDate = today,
                endDate = today,
                label = "今日",
                rangeSubLabel = today.toIsoString(),
                isCurrentPeriod = true
            ),
            tasks = allTasks,
            focusSessions = sessions,
            habits = allHabits,
            habitLogs = allHabitLogs,
            weekStartDay = pref.weekStartDay,
            dailyFocusGoalMinutes = pref.focusDailyGoalMinutes,
            excludedGoalTaskIds = pref.focusGoalExcludedTaskIds,
            excludedGoalKeywords = pref.focusGoalExcludedKeywords,
            completedRecords = completedRecords,
            subtasksById = subtasksById,
            habitFreezes = allHabitFreezes
        )
        val dailyDone = dailyReport.primaryCompletedCount
        val dailyTotal = dailyReport.primaryTotalCount
        val unlockedLocks = data.getAchievementLocks()
            .count { !it.badgeKey.startsWith(AchievementEngine.PERIOD_LOCK_PREFIX) && !it.badgeKey.startsWith(AchievementEngine.BLESSING_LOCK_PREFIX) }

        val disciplineStreak = MotivationEngine.computeDisciplineStreak(
            tasks = allTasks,
            focusSessions = sessions,
            habitLogs = allHabitLogs,
            shieldDatesCsv = pref.streakShieldDatesCsv,
            today = today,
            habits = allHabits,
            completedRecords = completedRecords
        ).currentStreakDays
        val deletedMitDoneCount = mitDoneSnaps.count { snap -> mitTodayItems.none { it.mitId == snap.taskId } }
        val mitDone = mitTodayItems.count { it.isDone } + deletedMitDoneCount
        val mitTotal = mitTodayItems.size + deletedMitDoneCount

        ids.forEach { appWidgetId ->
            val size = WidgetThemeResolver.resolveSize(mgr, appWidgetId)
            val rv = RemoteViews(context.packageName, R.layout.widget_quad_hub)
            rv.setInt(R.id.widget_root, "setBackgroundResource", palette.bgRes)

            // Aligned Today+Overdue task metric (matches TodayTasksWidgetProvider!)
            val taskValText = if (size.isWide && totalTodoCount > todayDueTodoCount) {
                "$todayDueTodoCount/$totalTodoCount"
            } else {
                "$todayDueTodoCount"
            }
            rv.setTextViewText(R.id.quad_tasks_val, taskValText)
            rv.setTextViewText(R.id.quad_tasks_lbl, if (size.isWide && totalTodoCount > todayDueTodoCount) "今日/总待办" else "今日待办")
            rv.setTextViewText(R.id.quad_agenda_val, "${todayTaskCount + todayEventCount + todayCourseCount}")
            rv.setTextViewText(R.id.quad_habits_val, "$checkedHabits/$effectiveActiveHabits")
            rv.setTextViewText(R.id.quad_focus_val, if (size.isWide) "${todayFocusMin}/${goalMins}分" else "${todayFocusMin}分")

            val valSp = if (size.isNarrow) 17f else 20f
            rv.setTextViewTextSize(R.id.quad_tasks_val, TypedValue.COMPLEX_UNIT_SP, valSp)
            rv.setTextViewTextSize(R.id.quad_agenda_val, TypedValue.COMPLEX_UNIT_SP, valSp)
            rv.setTextViewTextSize(R.id.quad_habits_val, TypedValue.COMPLEX_UNIT_SP, valSp - 1f)
            rv.setTextViewTextSize(R.id.quad_focus_val, TypedValue.COMPLEX_UNIT_SP, valSp - 1f)

            rv.setTextColor(R.id.quad_tasks_val, palette.accentText)
            rv.setTextColor(R.id.quad_agenda_val, palette.secondaryAccent)
            rv.setTextColor(R.id.quad_habits_val, palette.pinnedText)
            rv.setTextColor(R.id.quad_focus_val, palette.focusAccent)
            rv.setTextColor(R.id.quad_tasks_lbl, palette.secondaryText)
            rv.setTextColor(R.id.quad_agenda_lbl, palette.secondaryText)
            rv.setTextColor(R.id.quad_habits_lbl, palette.secondaryText)
            rv.setTextColor(R.id.quad_focus_lbl, palette.secondaryText)

            // Focus goal progress bar
            rv.setViewVisibility(R.id.quad_focus_progress, if (size.isCompactHeight) View.GONE else View.VISIBLE)
            rv.setProgressBar(R.id.quad_focus_progress, 1000, focusProgress, false)
            applyProgressTheme(rv, R.id.quad_focus_progress, palette)

            // Motivation Control Bar: Discipline Streak + MITs / Daily Achievements + 1-tap 5-Min Starter
            rv.setViewVisibility(R.id.quad_achievement_bar, if (size.isCompactHeight) View.GONE else View.VISIBLE)
            rv.setInt(R.id.quad_achievement_bar, "setBackgroundResource", palette.chipRes)
            val leftStatus = when {
                disciplineStreak > 0 && mitTotal > 0 -> "🔥${disciplineStreak}天 · ⭐焦点 $mitDone/$mitTotal"
                disciplineStreak > 0 -> "🔥自律 ${disciplineStreak}天 · 🏆$dailyDone/$dailyTotal"
                mitTotal > 0 -> "⭐今日焦点 $mitDone/$mitTotal"
                else -> "🏆 成就 $dailyDone/$dailyTotal"
            }
            rv.setTextViewText(R.id.quad_achievement_title, leftStatus)
            rv.setTextColor(R.id.quad_achievement_title, palette.primaryText)
            rv.setTextViewText(R.id.quad_achievement_streak, "⚡5分破冰 ›")
            rv.setTextColor(R.id.quad_achievement_streak, palette.accentText)
            rv.setTextColor(R.id.quad_refresh_btn, palette.secondaryText)

            rv.setOnClickPendingIntent(R.id.quad_tasks, launchPi(context, 4071, DeepLinkRouter.ROUTE_TASKS_TODAY))
            rv.setOnClickPendingIntent(R.id.quad_agenda, launchPi(context, 4072, DeepLinkRouter.ROUTE_CALENDAR_DAY))
            rv.setOnClickPendingIntent(R.id.quad_habits, launchPi(context, 4073, DeepLinkRouter.ROUTE_HABITS))
            rv.setOnClickPendingIntent(R.id.quad_focus, launchPi(context, 4074, DeepLinkRouter.ROUTE_FOCUS))
            rv.setOnClickPendingIntent(R.id.quad_achievement_title, launchPi(context, 4075, DeepLinkRouter.ROUTE_STATS))
            rv.setOnClickPendingIntent(R.id.quad_achievement_streak, launchPi(context, 4076, DeepLinkRouter.ROUTE_FOCUS_FIVE_MIN))
            rv.setOnClickPendingIntent(
                R.id.quad_refresh_btn,
                actionPi(context, 6800 + appWidgetId, WidgetActionReceiver.ACTION_QUAD_REFRESH, appWidgetId = appWidgetId)
            )
            mgr.updateAppWidget(appWidgetId, rv)
        }
    }
}

class WidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? ShichengApp ?: return

        // Handle Activity launches synchronously inside onReceive to preserve Android 14+ BAL token
        if (intent.action == ACTION_OPEN_ROUTE) {
            val route = intent.getStringExtra(EXTRA_ROUTE) ?: DeepLinkRouter.ROUTE_TASKS
            val entityId = intent.getLongExtra(EXTRA_ID, -1L).takeIf { it > 0L }
            context.startActivity(DeepLinkRouter.createLaunchIntent(context, route, entityId))
            return
        }
        val isWidgetFocusStartAction = intent.action == ACTION_QUICK_FOCUS ||
            intent.action == ACTION_FOCUS_START ||
            intent.action == ACTION_FOCUS_START_FIVE_MIN ||
            intent.action == ACTION_FOCUS_START_STOPWATCH ||
            intent.action == ACTION_FOCUS_START_COUNTDOWN
        if (isWidgetFocusStartAction && app.container.focusEngine.state.value.phase != FocusPhase.IDLE) {
            app.container.widgetUpdateBus.refreshFocusWidgetOnly()
            context.startActivity(DeepLinkRouter.createLaunchIntent(context, DeepLinkRouter.ROUTE_FOCUS))
            return
        }
        if (intent.action == ACTION_FOCUS_STOP) {
            val st = app.container.focusEngine.state.value
            val isStakedCountdown = st.phase == FocusPhase.COUNTDOWN && st.activeStakeBeans > 0
            val isGuardedFocus = st.phase == FocusPhase.FOCUSING || isStakedCountdown
            if (isGuardedFocus) {
                val elapsedSecs = (st.totalPhaseSeconds - st.displaySeconds)
                    .coerceAtLeast(0)
                    .coerceAtLeast(app.container.focusEngine.currentElapsedActiveSeconds())
                if (elapsedSecs >= 60 || st.activeStakeBeans > 0) {
                    app.container.widgetUpdateBus.refreshFocusWidgetOnly()
                    context.startActivity(DeepLinkRouter.createLaunchIntent(context, DeepLinkRouter.ROUTE_FOCUS))
                    return
                }
            }
        }

        val id = intent.getLongExtra(EXTRA_ID, -1L)
        val widgetId = intent.getIntExtra(EXTRA_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val bus = app.container.widgetUpdateBus
                when (intent.action) {
                    ACTION_TOGGLE_TASK -> if (id > 0) {
                        val before = app.container.repository.getTaskById(id)
                        val beforeSubs = if (before != null) {
                            app.container.repository.getSubtasksOnce(id).associate { it.id to Triple(it.isDone, it.dueAt, it.progress) }
                        } else emptyMap()
                        val preToggleNow = System.currentTimeMillis()
                        val expectedRecordId = if (before != null && !before.isNote && before.status == TaskStatus.TODO) {
                            if (!before.recurrenceRule.isNullOrBlank()) {
                                val curDate = DateTimeUtil.fromMillis(before.dueAt ?: preToggleNow)
                                com.example.core.CompletedTaskLedger.recurringOccurrenceRecordId(before.id, curDate)
                            } else {
                                before.id
                            }
                        } else null
                        val resultMsg = app.container.repository.toggleTaskCompletion(id)
                        if (resultMsg != null && resultMsg.startsWith("🔒")) {
                            withContext(Dispatchers.Main) {
                                android.widget.Toast.makeText(context.applicationContext, resultMsg, android.widget.Toast.LENGTH_SHORT).show()
                            }
                        } else if (before != null && !before.isNote && before.status == TaskStatus.TODO) {
                            WidgetInstanceStore.recordTaskUndo(
                                WidgetTaskUndoState(
                                    taskId = before.id,
                                    title = before.title.ifBlank { "无标题任务" },
                                    previousStatus = before.status,
                                    previousDueAt = before.dueAt,
                                    previousCompletedAt = before.completedAt,
                                    previousProgress = before.progress,
                                    previousSubtaskStates = beforeSubs,
                                    completedRecordIdToDelete = expectedRecordId,
                                    expiresAtMs = System.currentTimeMillis() + 6_500L
                                )
                            )
                            bus.scheduleTaskUndoAutoDismiss(6_500L)
                        }
                        bus.refreshTasksWidgetNow()
                        bus.refreshAgendaWidgetNow()
                        bus.refreshQuadHubNow()
                    }
                    ACTION_TOGGLE_SUBTASK -> if (id > 0) {
                        val before = app.container.repository.getSubtaskById(id)
                        if (before != null) {
                            val preToggleNow = System.currentTimeMillis()
                            val expectedRecordId = if (!before.isDone && !before.recurrenceRule.isNullOrBlank()) {
                                val curDate = DateTimeUtil.fromMillis(before.dueAt ?: preToggleNow)
                                com.example.core.CompletedTaskLedger.recurringSubtaskOccurrenceRecordId(before.id, curDate)
                            } else null
                            val resultMsg = app.container.repository.updateSubtask(before.copy(isDone = !before.isDone))
                            val after = app.container.repository.getSubtaskById(id)
                            val toggledSucceeded = after != null && (after.isDone != before.isDone || after.dueAt != before.dueAt)
                            if (!toggledSucceeded) {
                                if (!resultMsg.isNullOrBlank()) {
                                    withContext(Dispatchers.Main) {
                                        android.widget.Toast.makeText(context.applicationContext, resultMsg, android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                }
                            } else if (!before.isDone) {
                                WidgetInstanceStore.recordTaskUndo(
                                    WidgetTaskUndoState(
                                        taskId = before.id,
                                        title = before.title.ifBlank { "无标题子任务" },
                                        previousStatus = TaskStatus.TODO,
                                        previousDueAt = before.dueAt,
                                        previousCompletedAt = null,
                                        previousProgress = before.progress,
                                        previousSubtaskStates = emptyMap(),
                                        completedRecordIdToDelete = expectedRecordId,
                                        expiresAtMs = System.currentTimeMillis() + 6_500L,
                                        isSubtask = true
                                    )
                                )
                                bus.scheduleTaskUndoAutoDismiss(6_500L)
                            }
                        }
                        bus.refreshTasksWidgetNow()
                        bus.refreshAgendaWidgetNow()
                        bus.refreshQuadHubNow()
                    }
                    ACTION_UNDO_TASK -> {
                        val snap = WidgetInstanceStore.peekActiveTaskUndo()
                        if (snap != null && (id <= 0L || snap.taskId == id)) {
                            bus.cancelTaskUndoAutoDismiss()
                            WidgetInstanceStore.clearTaskUndo()
                            if (snap.isSubtask) {
                                app.container.repository.restoreSubtaskSnapshotForUndo(
                                    subtaskId = snap.taskId,
                                    previousIsDone = false,
                                    previousDueAt = snap.previousDueAt,
                                    previousProgress = snap.previousProgress,
                                    completedRecordIdToDelete = snap.completedRecordIdToDelete
                                )
                            } else {
                                app.container.repository.restoreTaskSnapshotForUndo(
                                    taskId = snap.taskId,
                                    previousStatus = snap.previousStatus,
                                    previousDueAt = snap.previousDueAt,
                                    previousCompletedAt = snap.previousCompletedAt,
                                    previousProgress = snap.previousProgress,
                                    previousSubtaskStates = snap.previousSubtaskStates,
                                    completedRecordIdToDelete = snap.completedRecordIdToDelete
                                )
                            }
                        } else {
                            WidgetInstanceStore.clearTaskUndo()
                        }
                        bus.refreshTasksWidgetNow()
                        bus.refreshAgendaWidgetNow()
                        bus.refreshQuadHubNow()
                    }
                    ACTION_CHECKIN_HABIT -> if (id > 0) {
                        handleHabitCheckIn(context, app, id)
                        bus.refreshHabitsWidgetNow()
                        bus.refreshQuadHubNow()
                    }
                    ACTION_FOCUS_START, ACTION_QUICK_FOCUS -> {
                        if (focusStartInFlight.compareAndSet(false, true)) {
                            try {
                                val cur = app.container.focusEngine.state.value
                                if (cur.phase == FocusPhase.IDLE) {
                                    val resolved = app.container.focusEngine.resolveRunnableBoundTask(cur.boundTaskId, cur.boundTaskTitle)
                                    if (resolved.blockedMessage != null) {
                                        withContext(Dispatchers.Main) {
                                            android.widget.Toast.makeText(context.applicationContext, resolved.blockedMessage, android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    } else if (app.container.focusEngine.state.value.phase == FocusPhase.IDLE) {
                                        resolved.unboundNotice?.let { notice ->
                                            withContext(Dispatchers.Main) {
                                                android.widget.Toast.makeText(context.applicationContext, notice, android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                        app.container.focusEngine.startPomodoroAndWait(
                                            taskId = resolved.taskId,
                                            taskTitle = resolved.taskTitle
                                        )
                                    }
                                }
                            } finally {
                                focusStartInFlight.set(false)
                            }
                        }
                        bus.refreshFocusAndQuickAddNow()
                    }
                    ACTION_FOCUS_START_FIVE_MIN -> {
                        if (focusStartInFlight.compareAndSet(false, true)) {
                            try {
                                val cur = app.container.focusEngine.state.value
                                if (cur.phase == FocusPhase.IDLE) {
                                    val resolved = app.container.focusEngine.resolveRunnableBoundTask(cur.boundTaskId, cur.boundTaskTitle)
                                    if (resolved.blockedMessage != null) {
                                        withContext(Dispatchers.Main) {
                                            android.widget.Toast.makeText(context.applicationContext, resolved.blockedMessage, android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    } else {
                                        val title = resolved.taskTitle?.takeIf { it.isNotBlank() } ?: "5 分钟破冰启动"
                                        withContext(Dispatchers.Main) {
                                            if (app.container.focusEngine.state.value.phase == FocusPhase.IDLE) {
                                                resolved.unboundNotice?.let { notice ->
                                                    android.widget.Toast.makeText(context.applicationContext, notice, android.widget.Toast.LENGTH_SHORT).show()
                                                }
                                                app.container.focusEngine.startMicroFocus(5, resolved.taskId, title)
                                            }
                                        }
                                    }
                                }
                            } finally {
                                focusStartInFlight.set(false)
                            }
                        }
                        bus.refreshFocusAndQuickAddNow()
                    }
                    ACTION_FOCUS_START_STOPWATCH -> {
                        if (focusStartInFlight.compareAndSet(false, true)) {
                            try {
                                val cur = app.container.focusEngine.state.value
                                if (cur.phase == FocusPhase.IDLE) {
                                    val resolved = app.container.focusEngine.resolveRunnableBoundTask(cur.boundTaskId, cur.boundTaskTitle)
                                    if (resolved.blockedMessage != null) {
                                        withContext(Dispatchers.Main) {
                                            android.widget.Toast.makeText(context.applicationContext, resolved.blockedMessage, android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    } else {
                                        withContext(Dispatchers.Main) {
                                            if (app.container.focusEngine.state.value.phase == FocusPhase.IDLE) {
                                                resolved.unboundNotice?.let { notice ->
                                                    android.widget.Toast.makeText(context.applicationContext, notice, android.widget.Toast.LENGTH_SHORT).show()
                                                }
                                                app.container.focusEngine.startStopwatch(
                                                    taskId = resolved.taskId,
                                                    taskTitle = resolved.taskTitle
                                                )
                                            }
                                        }
                                    }
                                }
                            } finally {
                                focusStartInFlight.set(false)
                            }
                        }
                        bus.refreshFocusAndQuickAddNow()
                    }
                    ACTION_FOCUS_START_COUNTDOWN -> {
                        if (focusStartInFlight.compareAndSet(false, true)) {
                            try {
                                val cur = app.container.focusEngine.state.value
                                if (cur.phase == FocusPhase.IDLE) {
                                    val resolved = app.container.focusEngine.resolveRunnableBoundTask(cur.boundTaskId, cur.boundTaskTitle)
                                    if (resolved.blockedMessage != null) {
                                        withContext(Dispatchers.Main) {
                                            android.widget.Toast.makeText(context.applicationContext, resolved.blockedMessage, android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    } else {
                                        val mins = app.container.prefs.getSnapshot().focusCountdownMinutes.coerceAtLeast(1)
                                        if (app.container.focusEngine.state.value.phase == FocusPhase.IDLE) {
                                            resolved.unboundNotice?.let { notice ->
                                                withContext(Dispatchers.Main) {
                                                    android.widget.Toast.makeText(context.applicationContext, notice, android.widget.Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                            app.container.focusEngine.startCountdownAndWait(
                                                minutes = mins,
                                                taskId = resolved.taskId,
                                                taskTitle = resolved.taskTitle
                                            )
                                        }
                                    }
                                }
                            } finally {
                                focusStartInFlight.set(false)
                            }
                        }
                        bus.refreshFocusAndQuickAddNow()
                    }
                    ACTION_FOCUS_PAUSE -> {
                        withContext(Dispatchers.Main) { app.container.focusEngine.pause() }
                        bus.refreshFocusAndQuickAddNow()
                    }
                    ACTION_FOCUS_RESUME -> {
                        withContext(Dispatchers.Main) { app.container.focusEngine.resume() }
                        bus.refreshFocusAndQuickAddNow()
                    }
                    ACTION_FOCUS_STOP -> {
                        app.container.focusEngine.finishEarlyAndWait()
                        bus.refreshFocusAndQuickAddNow()
                        bus.refreshQuadHubNow()
                    }
                    ACTION_FOCUS_SKIP_BREAK -> {
                        app.container.focusEngine.skipBreakAndWait()
                        bus.refreshFocusAndQuickAddNow()
                    }
                    ACTION_FOCUS_CONFIRM_NEXT -> {
                        app.container.focusEngine.confirmStartNextPhaseAndWait()
                        bus.refreshFocusAndQuickAddNow()
                        bus.refreshQuadHubNow()
                    }
                    ACTION_FOCUS_ADVANCE_SPRINT -> {
                        app.container.focusEngine.advanceSprintToNextAndWait()
                        bus.refreshFocusAndQuickAddNow()
                        bus.refreshQuadHubNow()
                    }
                    ACTION_FOCUS_DISMISS_COMPLETION -> {
                        app.container.focusEngine.dismissCompletionAndResetAndWait()
                        bus.refreshFocusAndQuickAddNow()
                        bus.refreshQuadHubNow()
                    }
                    ACTION_CYCLE_TASK_SCOPE -> if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                        val pref = app.container.prefs.getSnapshot()
                        val cur = WidgetInstanceStore.getTaskScopeOverride(context, widgetId) ?: pref.widgetTaskScope
                        WidgetInstanceStore.setTaskScopeOverride(context, widgetId, cur.next())
                        bus.refreshTasksWidgetNow()
                    }
                    ACTION_TOGGLE_AGENDA_DAY -> if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                        WidgetInstanceStore.toggleAgendaDayOffset(context, widgetId)
                        bus.refreshAgendaWidgetNow()
                    }
                    ACTION_TOGGLE_HABIT_FILTER -> if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                        WidgetInstanceStore.toggleHabitPendingOnly(context, widgetId)
                        bus.refreshHabitsWidgetNow()
                    }
                    ACTION_COUNTDOWN_PREV, ACTION_COUNTDOWN_NEXT -> if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                        val sorted = CountdownEngine.sortCountdowns(
                            app.container.db.utilityDao().getAllCountdownsOnce().filter { !it.isTrashed }
                        )
                        if (sorted.size > 1) {
                            val boundId = WidgetInstanceStore.getBoundCountdownId(context, widgetId)
                            val curIdx = sorted.indexOfFirst { it.first.id == boundId }.let { if (it >= 0) it else 0 }
                            val delta = if (intent.action == ACTION_COUNTDOWN_NEXT) 1 else -1
                            val nextIdx = (curIdx + delta + sorted.size) % sorted.size
                            WidgetInstanceStore.setBoundCountdownId(context, widgetId, sorted[nextIdx].first.id)
                        }
                        bus.refreshCountdownWidgetNow()
                    }
                    ACTION_COURSE_BOUNDARY_REFRESH -> {
                        bus.refreshCoursesAndAgendaNow()
                        WidgetMidnightScheduler.scheduleNextCourseBoundaryRefresh(context)
                    }
                    ACTION_QUAD_REFRESH -> {
                        bus.refreshQuadHubNow()
                    }
                    ACTION_MIDNIGHT_REFRESH -> {
                        WidgetMidnightScheduler.scheduleNextMidnightRefresh(context)
                        WidgetMidnightScheduler.scheduleNextCourseBoundaryRefresh(context)
                        bus.refreshAllNow()
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun handleHabitCheckIn(context: Context, app: ShichengApp, id: Long) {
        val pref = app.container.prefs.getSnapshot()
        var feedbackPlan: com.example.ui.habits.HabitCheckInPlan? = null
        if (pref.habitHapticsEnabled) {
            val today = DateTimeUtil.today()
            val habitDao = app.container.db.habitDao()
            val target = habitDao.getHabitById(id)
            if (target != null && !target.isArchived && !target.isTrashed && target.purgedAt == null) {
                val targetLogs = habitDao.getLogsForHabitOnce(target.id)
                val targetFreezes = habitDao.getFreezesForHabitOnce(target.id)
                val st = HabitStatsEngine.computeStats(
                    habit = target,
                    logs = targetLogs,
                    freezes = targetFreezes,
                    today = today
                )
                if (!st.isTodayFrozen && !st.isTodayChecked) {
                    val isTargetScheduledToday = HabitStatsEngine.isScheduledDay(target, today)
                    val todayIso = today.toIsoString()
                    val scheduledHabits = habitDao.getAllHabitsOnce()
                        .filter { !it.isArchived && !it.isTrashed && HabitStatsEngine.isScheduledDay(it, today) }
                    val todayLogByHabit = habitDao.getLogsForDateOnce(todayIso).associateBy { it.habitId }
                    val freezesByHabit = habitDao.getAllFreezesOnce().groupBy { it.habitId }
                    val effectiveActiveHabits = scheduledHabits.filter { h ->
                        val log = todayLogByHabit[h.id]
                        val checkedToday = HabitStatsEngine.isLogCompleted(h, log)
                        val frozenToday = HabitStatsEngine.isFrozenOn(freezesByHabit[h.id].orEmpty(), today) != null
                        val skippedToday = log?.isSkipped == true
                        (isTargetScheduledToday && h.id == target.id) || checkedToday || (!frozenToday && !skippedToday)
                    }
                    val activeChecked = effectiveActiveHabits.count { h ->
                        HabitStatsEngine.isLogCompleted(h, todayLogByHabit[h.id])
                    }
                    feedbackPlan = HabitCheckInFeedbackPlanner.planCheckInFeedback(
                        habit = target,
                        stats = st,
                        activeTodayCheckedCount = activeChecked,
                        activeTotalCount = effectiveActiveHabits.size,
                        isScheduledToday = isTargetScheduledToday
                    )
                }
            }
        }
        val checkInResult = app.container.repository.checkInHabit(id)
        if (checkInResult == com.example.data.repository.ShichengRepository.HabitCheckInResult.CHECKED_IN && feedbackPlan != null) {
            val appCtx = context.applicationContext
            if (feedbackPlan.willComplete) {
                HabitHaptics.triggerHabitComplete(
                    context = appCtx,
                    view = null,
                    isMilestone = feedbackPlan.achievementEvent?.isMilestone == true,
                    enabled = true
                )
            } else {
                HabitHaptics.triggerStepTick(context = appCtx, view = null, enabled = true)
            }
            delay(420L)
        }
    }

    companion object {
        private val focusStartInFlight = java.util.concurrent.atomic.AtomicBoolean(false)
        const val EXTRA_ID = "entity_id"
        const val EXTRA_ROUTE = "widget_route"
        const val EXTRA_WIDGET_ID = "widget_instance_id"
        const val ACTION_OPEN_ROUTE = "com.example.shicheng.WIDGET_OPEN_ROUTE"
        const val ACTION_TOGGLE_TASK = "com.example.shicheng.WIDGET_TOGGLE_TASK"
        const val ACTION_TOGGLE_SUBTASK = "com.example.shicheng.WIDGET_TOGGLE_SUBTASK"
        const val ACTION_UNDO_TASK = "com.example.shicheng.WIDGET_UNDO_TASK"
        const val ACTION_CHECKIN_HABIT = "com.example.shicheng.WIDGET_CHECKIN_HABIT"
        const val ACTION_FOCUS_START = "com.example.shicheng.WIDGET_FOCUS_START"
        const val ACTION_FOCUS_START_STOPWATCH = "com.example.shicheng.WIDGET_FOCUS_START_STOPWATCH"
        const val ACTION_FOCUS_START_COUNTDOWN = "com.example.shicheng.WIDGET_FOCUS_START_COUNTDOWN"
        const val ACTION_FOCUS_START_FIVE_MIN = "com.example.shicheng.WIDGET_FOCUS_START_FIVE_MIN"
        const val ACTION_FOCUS_PAUSE = "com.example.shicheng.WIDGET_FOCUS_PAUSE"
        const val ACTION_FOCUS_RESUME = "com.example.shicheng.WIDGET_FOCUS_RESUME"
        const val ACTION_FOCUS_STOP = "com.example.shicheng.WIDGET_FOCUS_STOP"
        const val ACTION_FOCUS_SKIP_BREAK = "com.example.shicheng.WIDGET_FOCUS_SKIP_BREAK"
        const val ACTION_FOCUS_CONFIRM_NEXT = "com.example.shicheng.WIDGET_FOCUS_CONFIRM_NEXT"
        const val ACTION_FOCUS_ADVANCE_SPRINT = "com.example.shicheng.WIDGET_FOCUS_ADVANCE_SPRINT"
        const val ACTION_FOCUS_DISMISS_COMPLETION = "com.example.shicheng.WIDGET_FOCUS_DISMISS_COMPLETION"
        const val ACTION_QUICK_FOCUS = "com.example.shicheng.WIDGET_QUICK_FOCUS"
        const val ACTION_CYCLE_TASK_SCOPE = "com.example.shicheng.WIDGET_CYCLE_TASK_SCOPE"
        const val ACTION_TOGGLE_AGENDA_DAY = "com.example.shicheng.WIDGET_TOGGLE_AGENDA_DAY"
        const val ACTION_TOGGLE_HABIT_FILTER = "com.example.shicheng.WIDGET_TOGGLE_HABIT_FILTER"
        const val ACTION_COUNTDOWN_PREV = "com.example.shicheng.WIDGET_COUNTDOWN_PREV"
        const val ACTION_COUNTDOWN_NEXT = "com.example.shicheng.WIDGET_COUNTDOWN_NEXT"
        const val ACTION_COURSE_BOUNDARY_REFRESH = "com.example.shicheng.WIDGET_COURSE_BOUNDARY_REFRESH"
        const val ACTION_QUAD_REFRESH = "com.example.shicheng.WIDGET_QUAD_REFRESH"
        const val ACTION_MIDNIGHT_REFRESH = "com.example.shicheng.WIDGET_MIDNIGHT_REFRESH"
    }
}

abstract class BaseShichengWidgetProvider : AppWidgetProvider() {
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetMidnightScheduler.scheduleNextMidnightRefresh(context)
        WidgetMidnightScheduler.scheduleNextCourseBoundaryRefreshAsync(context)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                render(context, appWidgetManager, appWidgetIds)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                render(context, appWidgetManager, intArrayOf(appWidgetId))
            } finally {
                pending.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach {
            WidgetInstanceStore.clearWidget(context, it)
            WidgetListQueries.clearWidgetCache(it)
        }
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetMidnightScheduler.scheduleNextMidnightRefresh(context)
        WidgetMidnightScheduler.scheduleNextCourseBoundaryRefreshAsync(context)
    }

    abstract suspend fun render(context: Context, mgr: AppWidgetManager, ids: IntArray)
}

class TodayTasksWidgetProvider : BaseShichengWidgetProvider() {
    override suspend fun render(context: Context, mgr: AppWidgetManager, ids: IntArray) = WidgetRenderer.updateTodayTasks(context, mgr, ids)
}

class TodayAgendaWidgetProvider : BaseShichengWidgetProvider() {
    override suspend fun render(context: Context, mgr: AppWidgetManager, ids: IntArray) = WidgetRenderer.updateTodayAgenda(context, mgr, ids)
}

class QuickAddWidgetProvider : BaseShichengWidgetProvider() {
    override suspend fun render(context: Context, mgr: AppWidgetManager, ids: IntArray) = WidgetRenderer.updateQuickAdd(context, mgr, ids)
}

class TodayHabitsWidgetProvider : BaseShichengWidgetProvider() {
    override suspend fun render(context: Context, mgr: AppWidgetManager, ids: IntArray) = WidgetRenderer.updateTodayHabits(context, mgr, ids)
}

class FocusControlWidgetProvider : BaseShichengWidgetProvider() {
    override suspend fun render(context: Context, mgr: AppWidgetManager, ids: IntArray) = WidgetRenderer.updateFocusControl(context, mgr, ids)
}

class CountdownWidgetProvider : BaseShichengWidgetProvider() {
    override suspend fun render(context: Context, mgr: AppWidgetManager, ids: IntArray) = WidgetRenderer.updateCountdown(context, mgr, ids)
}

class TodayCoursesWidgetProvider : BaseShichengWidgetProvider() {
    override suspend fun render(context: Context, mgr: AppWidgetManager, ids: IntArray) = WidgetRenderer.updateTodayCourses(context, mgr, ids)
}

class QuadHubWidgetProvider : BaseShichengWidgetProvider() {
    override suspend fun render(context: Context, mgr: AppWidgetManager, ids: IntArray) = WidgetRenderer.updateQuadHub(context, mgr, ids)
}
