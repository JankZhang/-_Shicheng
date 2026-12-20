package com.example.ui.stats

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.AchievementCelebrationEvent
import com.example.core.CelebrationTier
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandIndigo
import com.example.ui.theme.BrandTeal
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Global in-app celebratory overlay for unlocked achievements, Long-Term Stage Blessings,
 * and All-Achievements Grand Slam Blessings. Queues multiple unlocks smoothly.
 */
@Composable
fun GlobalAchievementCelebrationHost(
    celebrationFlow: SharedFlow<AchievementCelebrationEvent>,
    onOpenStats: () -> Unit,
    modifier: Modifier = Modifier
) {
    val queue = remember { mutableStateListOf<AchievementCelebrationEvent>() }
    var activeEvent by remember { mutableStateOf<AchievementCelebrationEvent?>(null) }

    LaunchedEffect(Unit) {
        celebrationFlow.collect { ev ->
            queue.add(ev)
        }
    }

    LaunchedEffect(activeEvent, queue.size) {
        if (activeEvent == null && queue.isNotEmpty()) {
            activeEvent = queue.removeAt(0)
        }
    }

    val current = activeEvent
    if (current != null && current.tier != CelebrationTier.STANDARD) {
        GrandBlessingCelebrationDialog(
            event = current,
            onDismiss = { activeEvent = null },
            onOpenStats = {
                activeEvent = null
                onOpenStats()
            }
        )
    }

    StandardAchievementToastOverlay(
        event = current?.takeIf { it.tier == CelebrationTier.STANDARD },
        onDismiss = { activeEvent = null },
        onClick = {
            activeEvent = null
            onOpenStats()
        },
        modifier = modifier
    )
}

@Composable
private fun StandardAchievementToastOverlay(
    event: AchievementCelebrationEvent?,
    onDismiss: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val burstProgress = remember { Animatable(0f) }
    val badgePop = remember { Animatable(0.65f) }

    LaunchedEffect(event?.eventId) {
        if (event != null) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            burstProgress.snapTo(0f)
            badgePop.snapTo(0.60f)
            launch {
                burstProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 950, easing = FastOutSlowInEasing)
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
            delay(3600L)
            onDismiss()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 12.dp, start = 14.dp, end = 14.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        AnimatedVisibility(
            visible = event != null,
            enter = slideInVertically(
                initialOffsetY = { -it },
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 400f)
            ) + scaleIn(
                initialScale = 0.88f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 400f)
            ) + fadeIn(tween(180)),
            exit = slideOutVertically(
                targetOffsetY = { -it },
                animationSpec = tween(220, easing = FastOutSlowInEasing)
            ) + fadeOut(tween(180))
        ) {
            val active = event ?: return@AnimatedVisibility
            val gold = Color(0xFFF5B731)
            val burst = burstProgress.value

            Box(
                modifier = Modifier
                    .widthIn(max = 400.dp)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                // Radial gold & accent confetti sparks behind the card
                Canvas(modifier = Modifier.matchParentSize()) {
                    if (burst in 0.001f..0.999f) {
                        val alpha = (1f - burst).coerceIn(0f, 1f)
                        val cx = 42.dp.toPx()
                        val cy = size.height / 2f
                        val particles = 16
                        for (i in 0 until particles) {
                            val angleDeg = i * (360f / particles) - 12f
                            val rad = angleDeg * (PI / 180.0)
                            val radius = 16.dp.toPx() + burst * (if (i % 2 == 0) 56.dp.toPx() else 38.dp.toPx())
                            val px = cx + (cos(rad) * radius).toFloat()
                            val py = cy + (sin(rad) * radius).toFloat()
                            val color = when (i % 3) {
                                0 -> gold
                                1 -> BrandIndigo
                                else -> BrandTeal
                            }
                            drawCircle(
                                color = color.copy(alpha = alpha * 0.85f),
                                radius = (if (i % 2 == 0) 3.4f else 2.2f).dp.toPx() * (1f - burst * 0.35f),
                                center = Offset(px, py)
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 6.dp,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = onClick)
                        .testTag("achievement_celebration_banner")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        BrandAmber.copy(alpha = 0.22f),
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.30f),
                                        Color.Transparent
                                    )
                                )
                            )
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = BrandAmber.copy(alpha = 0.22f),
                                modifier = Modifier
                                    .size(44.dp)
                                    .graphicsLayer {
                                        scaleX = badgePop.value
                                        scaleY = badgePop.value
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.EmojiEvents,
                                        contentDescription = null,
                                        tint = BrandAmber,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = active.badgeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = BrandAmber
                                    )
                                    if (active.extraUnlockedCount > 0) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = "+${active.extraUnlockedCount}项",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = active.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = active.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                active.rewardText?.takeIf { it.isNotBlank() }?.let { reward ->
                                    Spacer(Modifier.height(2.dp))
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = BrandAmber.copy(alpha = 0.16f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CardGiftcard,
                                                contentDescription = null,
                                                tint = BrandAmber,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = "奖励：$reward",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = BrandAmber,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "关闭成就提示",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Grand celebratory modal for Long-Term Stage Blessings (25%/50%/75%/100%)
 * and the All-Achievements Grand Slam Blessing.
 */
@Composable
fun GrandBlessingCelebrationDialog(
    event: AchievementCelebrationEvent,
    onDismiss: () -> Unit,
    onOpenStats: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val isGrand = event.tier == CelebrationTier.GRAND_BLESSING
    val popScale = remember { Animatable(0.7f) }
    val infinite = rememberInfiniteTransition(label = "blessing_fireworks")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "blessing_phase"
    )

    LaunchedEffect(event.eventId) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        popScale.snapTo(0.68f)
        popScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow
            )
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val gold = Color(0xFFF5B731)
        val rose = Color(0xFFF43F5E)
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .widthIn(max = 420.dp)
                .graphicsLayer {
                    scaleX = popScale.value
                    scaleY = popScale.value
                }
                .testTag("achievement_grand_blessing_dialog")
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                // Animated radiant confetti halo
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                ) {
                    val cx = size.width / 2f
                    val cy = 84.dp.toPx()
                    val count = if (isGrand) 24 else 16
                    for (i in 0 until count) {
                        val localPhase = (phase + i * 0.06f) % 1f
                        val angle = (i * (360f / count)) * (PI / 180.0)
                        val r = 24.dp.toPx() + localPhase * (if (isGrand) 110.dp.toPx() else 85.dp.toPx())
                        val alpha = (1f - localPhase).coerceIn(0f, 1f) * 0.78f
                        val px = cx + (cos(angle) * r).toFloat()
                        val py = cy + (sin(angle) * r * 0.65f).toFloat()
                        val dotColor = when (i % 4) {
                            0 -> gold
                            1 -> BrandIndigo
                            2 -> BrandTeal
                            else -> if (isGrand) rose else BrandAmber
                        }
                        drawCircle(
                            color = dotColor.copy(alpha = alpha),
                            radius = (if (i % 2 == 0) 3.8f else 2.4f).dp.toPx() * (1f - localPhase * 0.4f),
                            center = Offset(px, py)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    (if (isGrand) gold else BrandAmber).copy(alpha = 0.18f),
                                    Color.Transparent
                                )
                            )
                        )
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = (if (isGrand) gold else BrandAmber).copy(alpha = 0.22f),
                        modifier = Modifier.size(72.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isGrand) Icons.Default.AutoAwesome else Icons.Default.WorkspacePremium,
                                contentDescription = null,
                                tint = if (isGrand) gold else BrandAmber,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = BrandAmber.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = event.badgeLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = BrandAmber,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }

                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 21.sp),
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = event.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        lineHeight = 22.sp
                    )

                    event.rewardText?.takeIf { it.isNotBlank() }?.let { reward ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = BrandAmber.copy(alpha = 0.15f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CardGiftcard,
                                    contentDescription = null,
                                    tint = BrandAmber,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "专属奖励：$reward",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = BrandAmber
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onOpenStats,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("查看成就")
                        }
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("收下祝福")
                        }
                    }
                }
            }
        }
    }
}
