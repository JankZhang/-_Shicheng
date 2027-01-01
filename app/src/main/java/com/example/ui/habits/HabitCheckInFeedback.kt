package com.example.ui.habits

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.CombinedVibration
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.HabitComputedStats
import com.example.data.local.HabitEntity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Immutable
data class HabitAchievementEvent(
    val eventId: Long,
    val habitId: Long,
    val habitName: String,
    val habitIcon: String,
    val accentArgb: Long,
    val title: String,
    val subtitle: String,
    val isMilestone: Boolean
)

@Immutable
data class HabitCheckInPlan(
    val willComplete: Boolean,
    val projectedStreak: Int,
    val achievementEvent: HabitAchievementEvent?
)

/**
 * Pure domain planner determining whether a habit check-in tap completes today's target
 * and constructing the celebratory achievement banner payload.
 */
object HabitCheckInFeedbackPlanner {
    private val STREAK_MILESTONES = setOf(3, 7, 14, 21, 30, 50, 66, 100, 200, 365)

    fun planCheckInFeedback(
        habit: HabitEntity,
        stats: HabitComputedStats,
        activeTodayCheckedCount: Int = 0,
        activeTotalCount: Int = 0,
        forceFull: Boolean = false,
        isRetroactiveDate: Boolean = false,
        dateLabel: String? = null,
        eventId: Long = System.currentTimeMillis(),
        isScheduledToday: Boolean = true
    ): HabitCheckInPlan {
        if (stats.isTodayFrozen && !isRetroactiveDate) {
            return HabitCheckInPlan(willComplete = false, projectedStreak = stats.currentStreak, achievementEvent = null)
        }
        val willComplete = if (isRetroactiveDate) {
            true
        } else if (stats.isTodayChecked) {
            false
        } else if (!habit.isNumeric || forceFull) {
            true
        } else {
            val target = habit.targetValue.coerceAtLeast(1)
            val step = habit.stepValue.coerceAtLeast(1)
            (stats.todayValue + step) >= target
        }

        if (!willComplete) {
            return HabitCheckInPlan(willComplete = false, projectedStreak = stats.currentStreak, achievementEvent = null)
        }

        val projectedStreak = if (isRetroactiveDate) {
            (stats.currentStreak + 1).coerceAtLeast(1)
        } else {
            stats.currentStreak + 1
        }

        val completesAllToday = !isRetroactiveDate &&
            isScheduledToday &&
            activeTotalCount > 1 &&
            (activeTodayCheckedCount + 1) >= activeTotalCount

        val isStreakMilestone = !isRetroactiveDate && projectedStreak in STREAK_MILESTONES
        val isMilestone = completesAllToday || isStreakMilestone

        val title = when {
            isRetroactiveDate && !dateLabel.isNullOrBlank() -> "补卡达成"
            completesAllToday -> "今日习惯全部达成"
            isStreakMilestone -> "连续达成 ${projectedStreak} 天"
            projectedStreak >= 2 -> "打卡达成 · 连胜 ${projectedStreak} 天"
            else -> "习惯打卡达成"
        }

        val subtitle = when {
            isRetroactiveDate && !dateLabel.isNullOrBlank() ->
                "${habit.name} · 已补记 $dateLabel"
            completesAllToday ->
                "${habit.name} · 今日 ${activeTotalCount}/${activeTotalCount} 项全部完成"
            habit.isNumeric ->
                "${habit.name} · 完成 ${habit.targetValue}${habit.unit} 目标"
            else ->
                "${habit.name} · 累计第 ${stats.totalCheckIns + 1} 次坚持"
        }

        return HabitCheckInPlan(
            willComplete = true,
            projectedStreak = projectedStreak,
            achievementEvent = HabitAchievementEvent(
                eventId = eventId,
                habitId = habit.id,
                habitName = habit.name,
                habitIcon = habit.icon,
                accentArgb = habit.colorArgb,
                title = title,
                subtitle = subtitle,
                isMilestone = isMilestone
            )
        )
    }
}

/**
 * Tactile haptic feedback engine for habit check-ins (in-app, notification action, and desktop widget).
 * Uses VibrationAttributes.USAGE_ALARM + CombinedVibration + DEFAULT_AMPLITUDE on Android 12+ so
 * Silent mode, DND, Touch-Haptics-Off, Power Saver, and OEM (OriginOS/HyperOS) attenuation never silence it.
 */
object HabitHaptics {
    @Suppress("DEPRECATION")
    private fun dispatchAlarmVibration(context: Context, timings: LongArray): Boolean {
        val appCtx = context.applicationContext ?: context
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = runCatching {
                appCtx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            }.getOrNull()
            if (vm != null && vm.defaultVibrator.hasVibrator()) {
                val effect = if (timings.size == 1) {
                    VibrationEffect.createOneShot(timings[0], VibrationEffect.DEFAULT_AMPLITUDE)
                } else {
                    VibrationEffect.createWaveform(timings, -1)
                }
                val attrs = VibrationAttributes.Builder()
                    .setUsage(VibrationAttributes.USAGE_ALARM)
                    .build()
                val ok = runCatching {
                    vm.cancel()
                    vm.vibrate(CombinedVibration.createParallel(effect), attrs)
                    true
                }.getOrElse {
                    runCatching {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            vm.defaultVibrator.vibrate(effect, attrs)
                        } else {
                            vm.defaultVibrator.vibrate(effect)
                        }
                        true
                    }.getOrDefault(false)
                }
                if (ok) return true
            }
        }

        val vibrator = runCatching {
            appCtx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }.getOrNull()
        if (vibrator != null && vibrator.hasVibrator()) {
            val ok = runCatching {
                vibrator.cancel()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val effect = if (timings.size == 1) {
                        VibrationEffect.createOneShot(timings[0], VibrationEffect.DEFAULT_AMPLITUDE)
                    } else {
                        VibrationEffect.createWaveform(timings, -1)
                    }
                    val attrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    vibrator.vibrate(effect, attrs)
                } else {
                    if (timings.size == 1) {
                        vibrator.vibrate(timings[0])
                    } else {
                        vibrator.vibrate(timings, -1)
                    }
                }
                true
            }.getOrDefault(false)
            if (ok) return true
        }
        return false
    }

    /**
     * Distinct tactile vibration for daily habit check-in reminders.
     * Dispatched with USAGE_ALARM so it still vibrates clearly even when the phone is in Silent mode.
     */
    fun triggerHabitReminder(context: Context) {
        dispatchAlarmVibration(
            context = context,
            timings = longArrayOf(0L, 260L, 140L, 260L, 140L, 360L)
        )
    }

    /**
     * Unmistakably clear tactile confirmation when a habit check-in completes today's target.
     */
    @Suppress("DEPRECATION")
    fun triggerHabitComplete(
        context: Context,
        view: View?,
        isMilestone: Boolean = false,
        enabled: Boolean = true
    ): Boolean {
        if (!enabled) return false
        val timings = if (isMilestone) {
            longArrayOf(0L, 120L, 75L, 145L, 75L, 260L)
        } else {
            longArrayOf(0L, 120L, 85L, 200L)
        }
        if (dispatchAlarmVibration(context, timings)) return true
        if (view != null) {
            return view.performHapticFeedback(
                HapticFeedbackConstants.LONG_PRESS,
                HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
            )
        }
        return false
    }

    /**
     * Clear, crisp single tactile pulse for intermediate numeric habit increments or check-in resets.
     */
    @Suppress("DEPRECATION")
    fun triggerStepTick(
        context: Context,
        view: View?,
        enabled: Boolean = true
    ): Boolean {
        if (!enabled) return false
        if (dispatchAlarmVibration(context, longArrayOf(85L))) return true
        if (view != null) {
            return view.performHapticFeedback(
                HapticFeedbackConstants.LONG_PRESS,
                HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
            )
        }
        return false
    }
}

/**
 * In-place radial sparkle burst drawn directly around the checked-in habit icon badge.
 */
@Composable
fun HabitBadgeCelebrationHalo(
    burstTriggerKey: Long,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val progress = remember { Animatable(1f) }

    LaunchedEffect(burstTriggerKey) {
        if (burstTriggerKey > 0L) {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing)
            )
        }
    }

    val p = progress.value
    if (burstTriggerKey > 0L && p < 0.995f) {
        val gold = Color(0xFFF5B731)
        Canvas(modifier = modifier) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension * 0.42f
            val alpha = (1f - p).coerceIn(0f, 1f)

            // Expanding soft ripple ring
            drawCircle(
                color = accentColor.copy(alpha = alpha * 0.48f),
                radius = baseRadius * (1.0f + p * 0.95f),
                center = center,
                style = Stroke(width = (2.4f * alpha).dp.toPx())
            )

            // 8 radiating accent + gold sparks
            val rays = 8
            for (i in 0 until rays) {
                val angle = (i * 45f - 22.5f) * (PI / 180.0)
                val dist = baseRadius * (0.95f + p * 0.92f)
                val dot = Offset(
                    x = center.x + (cos(angle) * dist).toFloat(),
                    y = center.y + (sin(angle) * dist).toFloat()
                )
                val sparkColor = if (i % 2 == 0) accentColor else gold
                val dotRadius = (if (i % 2 == 0) 2.6f else 2.0f).dp.toPx() * (1f - p * 0.45f)
                drawCircle(
                    color = sparkColor.copy(alpha = alpha * 0.9f),
                    radius = dotRadius,
                    center = dot
                )
            }
        }
    }
}

/**
 * Brief, floating editorial achievement celebration overlay shown when a habit is completed.
 * Automatically dismisses after ~1.65s without blocking screen interaction below it.
 */
@Composable
fun HabitAchievementOverlay(
    event: HabitAchievementEvent?,
    onDismissed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visible = event != null
    val burstProgress = remember { Animatable(0f) }
    val badgePop = remember { Animatable(0.75f) }

    LaunchedEffect(event?.eventId) {
        if (event != null) {
            burstProgress.snapTo(0f)
            badgePop.snapTo(0.62f)
            launch {
                burstProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 820, easing = FastOutSlowInEasing)
                )
            }
            launch {
                badgePop.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            }
            delay(1750L)
            onDismissed()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 58.dp, start = 16.dp, end = 16.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(
                initialOffsetY = { -it / 2 },
                animationSpec = spring(
                    dampingRatio = 0.72f,
                    stiffness = 420f
                )
            ) + scaleIn(
                initialScale = 0.88f,
                animationSpec = spring(
                    dampingRatio = 0.72f,
                    stiffness = 420f
                )
            ) + fadeIn(tween(180)),
            exit = slideOutVertically(
                targetOffsetY = { -it / 2 },
                animationSpec = tween(220, easing = FastOutSlowInEasing)
            ) + scaleOut(
                targetScale = 0.94f,
                animationSpec = tween(200)
            ) + fadeOut(tween(200))
        ) {
            val active = event ?: return@AnimatedVisibility
            val accent = Color(active.accentArgb)
            val gold = Color(0xFFF5B731)
            val surfaceBg = MaterialTheme.colorScheme.surfaceContainerHigh
            val burst = burstProgress.value

            Box(
                modifier = Modifier
                    .widthIn(max = 360.dp)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                // Ambient confetti & star burst behind the achievement capsule
                Canvas(
                    modifier = Modifier
                        .matchParentSize()
                ) {
                    if (burst in 0.001f..0.999f) {
                        val alpha = (1f - burst).coerceIn(0f, 1f)
                        val cx = 42.dp.toPx()
                        val cy = size.height / 2f
                        val particles = 12
                        for (i in 0 until particles) {
                            val angleDeg = i * (360f / particles) - 15f
                            val rad = angleDeg * (PI / 180.0)
                            val radius = (18.dp.toPx() + burst * (if (i % 2 == 0) 48.dp.toPx() else 36.dp.toPx()))
                            val px = cx + (cos(rad) * radius).toFloat()
                            val py = cy + (sin(rad) * radius).toFloat()
                            val color = when (i % 3) {
                                0 -> accent
                                1 -> gold
                                else -> accent.copy(alpha = 0.85f)
                            }
                            if (i % 3 == 1) {
                                // Tiny 4-point star sparkle
                                val r = (4.2f * (1f - burst * 0.4f)).dp.toPx()
                                rotate(degrees = burst * 65f + i * 20f, pivot = Offset(px, py)) {
                                    val star = Path().apply {
                                        moveTo(px, py - r)
                                        lineTo(px + r * 0.32f, py - r * 0.32f)
                                        lineTo(px + r, py)
                                        lineTo(px + r * 0.32f, py + r * 0.32f)
                                        lineTo(px, py + r)
                                        lineTo(px - r * 0.32f, py + r * 0.32f)
                                        lineTo(px - r, py)
                                        lineTo(px - r * 0.32f, py - r * 0.32f)
                                        close()
                                    }
                                    drawPath(star, color = color.copy(alpha = alpha * 0.92f))
                                }
                            } else {
                                // Crisp confetti capsule / dot
                                drawCircle(
                                    color = color.copy(alpha = alpha * 0.88f),
                                    radius = (2.6f * (1f - burst * 0.45f)).dp.toPx(),
                                    center = Offset(px, py)
                                )
                            }
                        }
                    }
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("habit_achievement_banner"),
                    shape = RoundedCornerShape(22.dp),
                    color = surfaceBg,
                    tonalElevation = 6.dp,
                    shadowElevation = 8.dp
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        // Subtle gradient sheen overlay
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            accent.copy(alpha = 0.14f),
                                            Color.Transparent,
                                            gold.copy(alpha = if (active.isMilestone) 0.12f else 0.05f)
                                        )
                                    )
                                )
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Spring-popping medal badge with habit icon & progress ring
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .graphicsLayer {
                                        scaleX = badgePop.value
                                        scaleY = badgePop.value
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val sweep = (burst * 1.45f).coerceIn(0f, 1f) * 360f
                                    drawCircle(
                                        color = accent.copy(alpha = 0.16f),
                                        radius = size.minDimension / 2f
                                    )
                                    drawArc(
                                        brush = Brush.sweepGradient(listOf(accent, gold, accent)),
                                        startAngle = -90f,
                                        sweepAngle = sweep,
                                        useCenter = false,
                                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                                    )
                                }
                                Text(
                                    text = active.habitIcon,
                                    fontSize = 20.sp
                                )
                            }

                            Spacer(Modifier.width(12.dp))

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = active.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = active.subtitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(Modifier.width(8.dp))

                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (active.isMilestone) gold.copy(alpha = 0.2f)
                                        else accent.copy(alpha = 0.16f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (active.isMilestone) Icons.Default.EmojiEvents else Icons.Default.AutoAwesome,
                                    contentDescription = "成就达成",
                                    tint = if (active.isMilestone) gold else accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
