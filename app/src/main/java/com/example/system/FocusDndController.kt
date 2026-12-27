package com.example.system

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings

/**
 * Manages optional Automatic Do Not Disturb (DND) during active Focus sessions.
 * Safely remembers the user's previous interruption filter and restores it on pause/break/completion.
 */
object FocusDndController {
    private const val PREFS_NAME = "shicheng_focus_dnd"
    private const val KEY_ENGAGED = "dnd_engaged"
    private const val KEY_PREV_FILTER = "dnd_prev_filter"

    fun isDndPermissionGranted(context: Context): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        return runCatching { nm.isNotificationPolicyAccessGranted }.getOrDefault(false)
    }

    fun openDndPermissionSettings(context: Context) {
        runCatching {
            val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        }
    }

    fun syncDndState(context: Context, shouldEngage: Boolean) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val engaged = sp.getBoolean(KEY_ENGAGED, false)

        if (shouldEngage) {
            if (engaged) return
            if (!isDndPermissionGranted(context)) return
            runCatching {
                val prevFilter = nm.currentInterruptionFilter
                if (prevFilter == NotificationManager.INTERRUPTION_FILTER_ALL ||
                    prevFilter == NotificationManager.INTERRUPTION_FILTER_UNKNOWN
                ) {
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                    sp.edit()
                        .putBoolean(KEY_ENGAGED, true)
                        .putInt(KEY_PREV_FILTER, prevFilter)
                        .apply()
                }
            }
        } else {
            if (!engaged) return
            try {
                runCatching {
                    if (isDndPermissionGranted(context) &&
                        nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_PRIORITY
                    ) {
                        val prevFilter = sp.getInt(KEY_PREV_FILTER, NotificationManager.INTERRUPTION_FILTER_ALL)
                        val safeRestore = if (prevFilter == NotificationManager.INTERRUPTION_FILTER_UNKNOWN) {
                            NotificationManager.INTERRUPTION_FILTER_ALL
                        } else prevFilter
                        nm.setInterruptionFilter(safeRestore)
                    }
                }
            } finally {
                sp.edit().putBoolean(KEY_ENGAGED, false).apply()
            }
        }
    }
}
