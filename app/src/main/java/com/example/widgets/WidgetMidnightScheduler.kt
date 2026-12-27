package com.example.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.ShichengApp
import com.example.core.CourseScheduleEngine
import com.example.core.DateTimeUtil
import com.example.core.TimeHm
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Precision alarm scheduler for date-sensitive and course-bell-sensitive desktop widgets:
 * 1) Daily 00:00:05 midnight rollover refresh.
 * 2) Exact next class start/end boundary refresh so「今日课程」&「今日议程」flip「上课中 / 下节 / 已下课」right on the bell.
 */
object WidgetMidnightScheduler {
    private const val MIDNIGHT_REQ_CODE = 9801
    private const val COURSE_BOUNDARY_REQ_CODE = 9802
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val scheduleLock = Any()
    private var courseScheduleJob: Job? = null

    private val ALL_WIDGET_PROVIDERS = arrayOf(
        TodayTasksWidgetProvider::class.java,
        TodayAgendaWidgetProvider::class.java,
        QuickAddWidgetProvider::class.java,
        TodayHabitsWidgetProvider::class.java,
        FocusControlWidgetProvider::class.java,
        CountdownWidgetProvider::class.java,
        TodayCoursesWidgetProvider::class.java,
        QuadHubWidgetProvider::class.java
    )

    private val COURSE_BOUNDARY_PROVIDERS = arrayOf(
        TodayCoursesWidgetProvider::class.java,
        TodayAgendaWidgetProvider::class.java
    )

    private fun hasAnyWidgetOf(context: Context, providers: Array<Class<out BaseShichengWidgetProvider>>): Boolean {
        val mgr = runCatching { AppWidgetManager.getInstance(context) }.getOrNull() ?: return false
        return providers.any { clazz ->
            runCatching { mgr.getAppWidgetIds(ComponentName(context, clazz)).isNotEmpty() }.getOrDefault(false)
        }
    }

    fun scheduleNextMidnightRefresh(context: Context) {
        val appCtx = context.applicationContext
        val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(appCtx, WidgetActionReceiver::class.java).apply {
            action = WidgetActionReceiver.ACTION_MIDNIGHT_REFRESH
        }
        val pi = PendingIntent.getBroadcast(
            appCtx,
            MIDNIGHT_REQ_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (!hasAnyWidgetOf(appCtx, ALL_WIDGET_PROVIDERS)) {
            runCatching { alarmManager.cancel(pi) }
            return
        }
        val nextMidnight = DateTimeUtil.today().plusDays(1).toStartOfDayMillis() + 5_000L
        scheduleAlarmAt(alarmManager, nextMidnight, pi)
    }

    fun scheduleNextCourseBoundaryRefreshAsync(context: Context) {
        val appCtx = context.applicationContext
        synchronized(scheduleLock) {
            courseScheduleJob?.cancel()
            courseScheduleJob = scope.launch {
                scheduleNextCourseBoundaryRefresh(appCtx)
            }
        }
    }

    suspend fun scheduleNextCourseBoundaryRefresh(context: Context) {
        val appCtx = context.applicationContext
        val app = appCtx as? ShichengApp ?: return
        val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

        val intent = Intent(appCtx, WidgetActionReceiver::class.java).apply {
            action = WidgetActionReceiver.ACTION_COURSE_BOUNDARY_REFRESH
        }
        val pi = PendingIntent.getBroadcast(
            appCtx,
            COURSE_BOUNDARY_REQ_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val hasCoursesWidget = hasAnyWidgetOf(appCtx, arrayOf(TodayCoursesWidgetProvider::class.java))
        val hasAgendaWidget = hasAnyWidgetOf(appCtx, arrayOf(TodayAgendaWidgetProvider::class.java))
        if (!hasCoursesWidget && !hasAgendaWidget) {
            runCatching { alarmManager.cancel(pi) }
            return
        }

        val pref = app.container.prefs.getSnapshot()
        if (!hasCoursesWidget && !pref.calendarShowCourses) {
            runCatching { alarmManager.cancel(pi) }
            return
        }
        val today = DateTimeUtil.today()
        val courses = app.container.db.utilityDao().getAllCoursesOnce().filter { !it.isTrashed }
        val periodMap = CourseScheduleEngine.resolvePeriodMap(app.container.db.utilityDao().getPeriodTimesOnce())
        val (_, todayCourses) = CourseScheduleEngine.coursesForDate(courses, pref.semesterStartDateIso, today)

        val nowMs = System.currentTimeMillis()
        val boundaryTimestamps = mutableListOf<Long>()
        todayCourses.forEach { c ->
            TimeHm.parse(periodMap[c.startPeriod]?.startHm.orEmpty())?.let { hm ->
                val ts = today.toMillisAt(hm.hour, hm.minute) + 3_000L
                if (ts > nowMs) boundaryTimestamps.add(ts)
            }
            TimeHm.parse(periodMap[c.endPeriod]?.endHm.orEmpty())?.let { hm ->
                val ts = today.toMillisAt(hm.hour, hm.minute) + 61_000L
                if (ts > nowMs) boundaryTimestamps.add(ts)
            }
        }

        val nextTs = boundaryTimestamps.minOrNull()
        if (nextTs != null) {
            scheduleAlarmAt(alarmManager, nextTs, pi)
        } else {
            runCatching { alarmManager.cancel(pi) }
        }
    }

    private fun scheduleAlarmAt(alarmManager: AlarmManager, triggerAtMillis: Long, pi: PendingIntent) {
        runCatching {
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC, triggerAtMillis, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC, triggerAtMillis, pi)
            }
        }
    }
}
