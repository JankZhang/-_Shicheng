package com.example.core

import android.content.Context
import android.content.Intent
import com.example.MainActivity

/**
 * Unified DeepLink & Navigation Route Contract across App, 8 Widgets, Notifications, and Shortcuts.
 * Fixes B-11 (inconsistent widget/notification landing targets).
 */
object DeepLinkRouter {
    const val EXTRA_ROUTE = "shicheng_route"
    const val EXTRA_ENTITY_ID = "shicheng_entity_id"

    const val ROUTE_TASKS = "tasks"
    const val ROUTE_TASKS_TODAY = "tasks_today"
    const val ROUTE_TASK_EDITOR_NEW = "task_editor_new"
    const val ROUTE_TASK_EDITOR = "task_editor"
    const val ROUTE_SUBTASK_EDITOR = "subtask_editor"
    const val ROUTE_CALENDAR = "calendar"
    const val ROUTE_CALENDAR_DAY = "calendar_day"
    const val ROUTE_EVENT_EDITOR = "event_editor"
    const val ROUTE_HABITS = "habits"
    const val ROUTE_HABIT_DETAIL = "habit_detail"
    const val ROUTE_HABIT_EDITOR_NEW = "habit_editor_new"
    const val ROUTE_FOCUS = "focus"
    const val ROUTE_COUNTDOWN = "countdown"
    const val ROUTE_COUNTDOWN_EDITOR = "countdown_editor"
    const val ROUTE_COURSES = "courses"
    const val ROUTE_STATS = "stats"
    const val ROUTE_SETTINGS = "settings"
    const val ROUTE_MORNING_START = "morning_start"
    const val ROUTE_EVENING_WINDDOWN = "evening_winddown"
    const val ROUTE_WEEKLY_REVIEW = "weekly_review"
    const val ROUTE_TIME_CAPSULES = "time_capsules"
    const val ROUTE_FOCUS_FIVE_MIN = "focus_five_min"

    data class DeepLinkTarget(
        val route: String,
        val entityId: Long? = null
    )

    fun createLaunchIntent(context: Context, route: String, entityId: Long? = null): Intent {
        return Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_ROUTE, route)
            if (entityId != null) putExtra(EXTRA_ENTITY_ID, entityId)
        }
    }

    fun parseIntent(intent: Intent?): DeepLinkTarget? {
        if (intent == null) return null
        val route = intent.getStringExtra(EXTRA_ROUTE)?.takeIf { it.isNotBlank() } ?: return null
        val id = if (intent.hasExtra(EXTRA_ENTITY_ID)) {
            intent.getLongExtra(EXTRA_ENTITY_ID, -1L).takeIf { it > 0L }
        } else null
        return DeepLinkTarget(route, id)
    }
}
