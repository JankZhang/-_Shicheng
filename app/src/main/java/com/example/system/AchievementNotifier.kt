package com.example.system

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.core.AchievementCelebrationEvent
import com.example.core.CelebrationTier
import com.example.core.DeepLinkRouter
import kotlin.math.abs

/**
 * Posts celebratory system notifications whenever an achievement or long-term stage blessing is unlocked.
 */
object AchievementNotifier {

    fun notifyUnlocked(context: Context, event: AchievementCelebrationEvent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        NotificationChannels.ensureAll(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val title = when (event.tier) {
            CelebrationTier.GRAND_BLESSING -> "🌟 ${event.badgeLabel} · ${event.title}"
            CelebrationTier.STAGE_BLESSING -> "✨ ${event.badgeLabel} · ${event.title}"
            CelebrationTier.STANDARD -> {
                if (event.extraUnlockedCount > 0) {
                    "🏆 ${event.badgeLabel}：${event.title} 等 ${event.extraUnlockedCount + 1} 项"
                } else {
                    "🏆 ${event.badgeLabel}：${event.title}"
                }
            }
        }
        val body = buildString {
            append(event.message)
            val reward = event.rewardText?.trim().orEmpty()
            if (reward.isNotEmpty()) {
                append("\n🎁 专属奖励：$reward")
            }
        }

        val launchIntent = DeepLinkRouter.createLaunchIntent(context, DeepLinkRouter.ROUTE_STATS)
        val notifId = 820_000 + abs("${event.key}_${event.eventId}".hashCode() % 70_000)
        val contentPending = PendingIntent.getActivity(
            context,
            notifId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, NotificationChannels.ACHIEVEMENT)
            .setSmallIcon(R.drawable.ic_notif_habit)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPending)

        runCatching { nm.notify(notifId, builder.build()) }
    }
}
