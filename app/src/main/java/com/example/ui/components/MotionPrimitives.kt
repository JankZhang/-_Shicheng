package com.example.ui.components

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Material Design 3 Motion Tokens & Shared Axis Transitions (Best Practices).
 * Uses official M3 Emphasized Decelerate / Accelerate cubic-bezier curves.
 */
object ShichengMotion {
    val EmphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val EmphasizedAccelerate: Easing = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)
    val StandardEasing: Easing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

    const val DURATION_ENTER_MS = 340
    const val DURATION_EXIT_MS = 220
    const val DURATION_TAB_ENTER_MS = 300
    const val DURATION_TAB_EXIT_MS = 190

    /**
     * M3 Shared Axis X: directional horizontal slide + fade for peer views, tabs, and date steps.
     */
    fun sharedAxisX(forward: Boolean, slideFraction: Float = 0.14f): ContentTransform {
        val dir = if (forward) 1 else -1
        return (slideInHorizontally(
            animationSpec = tween(DURATION_TAB_ENTER_MS, easing = EmphasizedDecelerate),
            initialOffsetX = { (it * slideFraction * dir).toInt() }
        ) + fadeIn(
            animationSpec = tween(DURATION_TAB_ENTER_MS, easing = EmphasizedDecelerate)
        )).togetherWith(
            slideOutHorizontally(
                animationSpec = tween(DURATION_TAB_EXIT_MS, easing = EmphasizedAccelerate),
                targetOffsetX = { (-it * slideFraction * 0.75f * dir).toInt() }
            ) + fadeOut(
                animationSpec = tween(DURATION_TAB_EXIT_MS, easing = EmphasizedAccelerate)
            )
        )
    }

    /**
     * M3 Shared Axis Y: vertical slide + fade for contextual bars, modals, and search state swaps.
     */
    fun sharedAxisY(forward: Boolean = true, slideFraction: Float = 0.14f): ContentTransform {
        val dir = if (forward) 1 else -1
        return (slideInVertically(
            animationSpec = tween(DURATION_TAB_ENTER_MS, easing = EmphasizedDecelerate),
            initialOffsetY = { (it * slideFraction * dir).toInt() }
        ) + fadeIn(
            animationSpec = tween(DURATION_TAB_ENTER_MS, easing = EmphasizedDecelerate)
        )).togetherWith(
            slideOutVertically(
                animationSpec = tween(DURATION_TAB_EXIT_MS, easing = EmphasizedAccelerate),
                targetOffsetY = { (-it * slideFraction * 0.7f * dir).toInt() }
            ) + fadeOut(
                animationSpec = tween(DURATION_TAB_EXIT_MS, easing = EmphasizedAccelerate)
            )
        )
    }

    /**
     * M3 Shared Axis Z: depth zoom + fade for major scene transitions (AppLock, Onboarding, Fullscreen).
     */
    fun sharedAxisZ(forward: Boolean = true): ContentTransform {
        val enterScale = if (forward) 0.92f else 1.06f
        val exitScale = if (forward) 1.06f else 0.92f
        return (scaleIn(
            initialScale = enterScale,
            animationSpec = tween(DURATION_ENTER_MS, easing = EmphasizedDecelerate)
        ) + fadeIn(
            animationSpec = tween(DURATION_ENTER_MS, easing = EmphasizedDecelerate)
        )).togetherWith(
            scaleOut(
                targetScale = exitScale,
                animationSpec = tween(DURATION_EXIT_MS, easing = EmphasizedAccelerate)
            ) + fadeOut(
                animationSpec = tween(DURATION_EXIT_MS, easing = EmphasizedAccelerate)
            )
        )
    }

    /**
     * Soft tonal dissolve with gentle micro-lift for in-page filter/mode switches (fast, zero-jank).
     */
    fun softCrossDissolve(): ContentTransform {
        return (fadeIn(
            animationSpec = tween(210, easing = FastOutSlowInEasing)
        ) + scaleIn(
            initialScale = 0.985f,
            animationSpec = tween(220, easing = EmphasizedDecelerate)
        )).togetherWith(
            fadeOut(
                animationSpec = tween(150, easing = FastOutSlowInEasing)
            )
        )
    }

    /**
     * Semantic perspective morph for Calendar views:
     * zooming into finer time scales (Month -> Week -> Day) scales inward;
     * zooming out scales outward; switching to/from Agenda glides vertically.
     */
    fun calendarModeMorph(fromIndex: Int, toIndex: Int, isAgendaTransition: Boolean): ContentTransform {
        if (isAgendaTransition) {
            return sharedAxisY(forward = toIndex > fromIndex, slideFraction = 0.08f)
        }
        val zoomIn = toIndex > fromIndex
        val enterScale = if (zoomIn) 0.95f else 1.04f
        val exitScale = if (zoomIn) 1.04f else 0.95f
        return (scaleIn(
            initialScale = enterScale,
            animationSpec = tween(250, easing = EmphasizedDecelerate)
        ) + fadeIn(
            animationSpec = tween(210, easing = FastOutSlowInEasing)
        )).togetherWith(
            scaleOut(
                targetScale = exitScale,
                animationSpec = tween(180, easing = EmphasizedAccelerate)
            ) + fadeOut(
                animationSpec = tween(150, easing = FastOutSlowInEasing)
            )
        )
    }
}

/**
 * Spring tactile press-scale micro-interaction for cards, buttons, and tiles.
 */
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource? = null,
    pressedScale: Float = 0.965f
): Modifier = composed {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "press_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Borderless Editorial Surface Card distinguished purely via soft tonal color & luminance contrast
 * against the active theme's atmospheric backdrop, with optional left accent stripe.
 */
@Composable
fun EditorialSurfaceCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = com.example.ui.theme.LocalShichengAtmosphere.current.cardSurface,
    @Suppress("UNUSED_PARAMETER") borderColor: Color = Color.Transparent,
    cornerRadius: Dp = 20.dp,
    accentColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(cornerRadius)
    val baseMod = if (onClick != null) {
        modifier.pressScale(interactionSource, pressedScale = 0.985f)
    } else {
        modifier
    }

    Surface(
        modifier = baseMod,
        shape = shape,
        color = containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = null,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        val clickMod = if (onClick != null) {
            Modifier.clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
        } else {
            Modifier
        }

        if (accentColor != null) {
            Row(modifier = clickMod.fillMaxWidth().height(IntrinsicSize.Min)) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .fillMaxHeight()
                        .padding(vertical = 12.dp)
                        .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                        .background(accentColor)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    content = content
                )
            }
        } else {
            Column(
                modifier = clickMod.fillMaxWidth(),
                content = content
            )
        }
    }
}

/**
 * Custom Canvas animated completion circle with stroke-drawn checkmark and subtle
 * celebratory radial burst ring when checked.
 */
@Composable
fun AnimatedCheckCircle(
    checked: Boolean,
    onToggle: () -> Unit,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    uncheckedBorderColor: Color = MaterialTheme.colorScheme.outline,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp
) {
    val scope = rememberCoroutineScope()
    var prevChecked by remember { mutableStateOf(checked) }
    val burstProgress = remember { Animatable(0f) }

    LaunchedEffect(checked) {
        if (checked && !prevChecked) {
            burstProgress.snapTo(0f)
            scope.launch {
                burstProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing)
                )
            }
        }
        prevChecked = checked
    }

    val checkFraction by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "check_fraction"
    )
    val scale by animateFloatAsState(
        targetValue = if (checked) 1f else 0.96f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "check_scale"
    )
    val fillColor by animateColorAsState(
        targetValue = if (checked) accentColor else Color.Transparent,
        animationSpec = tween(220),
        label = "check_fill"
    )
    val ringColor by animateColorAsState(
        targetValue = if (checked) accentColor else uncheckedBorderColor,
        animationSpec = tween(220),
        label = "check_ring"
    )

    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(role = Role.Checkbox, onClick = onToggle),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
        ) {
            val radius = this.size.minDimension / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)

            // Celebratory radial burst dots + halo on fresh check
            val burst = burstProgress.value
            if (burst > 0f && burst < 1f) {
                val alpha = (1f - burst).coerceIn(0f, 1f)
                drawCircle(
                    color = accentColor.copy(alpha = alpha * 0.35f),
                    radius = radius * (1f + burst * 0.85f),
                    center = center,
                    style = Stroke(width = 2.dp.toPx() * alpha)
                )
                val rays = 6
                for (i in 0 until rays) {
                    val angle = (i * 60f - 30f) * (PI / 180.0)
                    val dist = radius * (1.15f + burst * 0.72f)
                    val dotCenter = Offset(
                        x = center.x + (cos(angle) * dist).toFloat(),
                        y = center.y + (sin(angle) * dist).toFloat()
                    )
                    drawCircle(
                        color = accentColor.copy(alpha = alpha * 0.85f),
                        radius = 2.dp.toPx() * (1f - burst * 0.5f),
                        center = dotCenter
                    )
                }
            }

            // Fill + outline ring
            if (fillColor.alpha > 0f) {
                drawCircle(color = fillColor, radius = radius, center = center)
            }
            drawCircle(
                color = ringColor,
                radius = radius - 1.dp.toPx(),
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )

            // Animated stroke-drawn checkmark
            if (checkFraction > 0.02f) {
                val p1 = Offset(this.size.width * 0.27f, this.size.height * 0.52f)
                val p2 = Offset(this.size.width * 0.44f, this.size.height * 0.69f)
                val p3 = Offset(this.size.width * 0.74f, this.size.height * 0.35f)
                val strokeW = 2.3.dp.toPx()

                val seg1 = (checkFraction / 0.45f).coerceIn(0f, 1f)
                if (seg1 > 0f) {
                    val end1 = Offset(
                        x = p1.x + (p2.x - p1.x) * seg1,
                        y = p1.y + (p2.y - p1.y) * seg1
                    )
                    drawLine(
                        color = Color.White,
                        start = p1,
                        end = end1,
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )
                }
                val seg2 = ((checkFraction - 0.45f) / 0.55f).coerceIn(0f, 1f)
                if (seg2 > 0f) {
                    val end2 = Offset(
                        x = p2.x + (p3.x - p2.x) * seg2,
                        y = p2.y + (p3.y - p2.y) * seg2
                    )
                    drawLine(
                        color = Color.White,
                        start = p2,
                        end = end2,
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

/**
 * Smooth spring-animated progress ring with rounded caps and optional dual-tone gradient.
 */
@Composable
fun AnimatedProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 7.dp,
    trackColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
    startColor: Color = MaterialTheme.colorScheme.primary,
    endColor: Color = MaterialTheme.colorScheme.secondary,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "ring_progress"
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val topLeft = Offset(inset, inset)

            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            if (animatedProgress > 0.005f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        0.0f to startColor,
                        0.6f to endColor,
                        1.0f to startColor
                    ),
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
        content()
    }
}

/**
 * Atmospheric breathing Focus timer dial with glowing arc, live breathing halos,
 * and glowing comet tip orb.
 */
@Composable
fun FocusBreathingDial(
    progress: Float,
    isRunning: Boolean,
    accentStart: Color,
    accentEnd: Color,
    trackColor: Color = Color.White.copy(alpha = 0.14f),
    dimmed: Boolean = false,
    modifier: Modifier = Modifier.size(236.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "focus_arc"
    )
    val dimFactor by animateFloatAsState(
        targetValue = if (dimmed) 1f else 0f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "focus_dial_dim"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "focus_breathe")
    val breatheScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.045f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe_scale"
    )
    val haloAlpha by infiniteTransition.animateFloat(
        initialValue = 0.10f,
        targetValue = 0.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "halo_alpha"
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension / 2f - 18.dp.toPx()
            val haloAttenuation = 1f - dimFactor * 0.78f

            // Breathing concentric ambiance halos while running
            if (isRunning) {
                drawCircle(
                    color = accentStart.copy(alpha = haloAlpha * 0.55f * haloAttenuation),
                    radius = baseRadius * breatheScale + 10.dp.toPx(),
                    center = center
                )
                drawCircle(
                    color = accentEnd.copy(alpha = haloAlpha * 0.45f * haloAttenuation),
                    radius = baseRadius * (0.98f + (breatheScale - 0.96f) * 0.6f),
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }

            // Subtle dial tick marks around inner ring
            val tickCount = 36
            val majorTickAlpha = 0.26f - dimFactor * 0.17f
            val minorTickAlpha = 0.12f - dimFactor * 0.08f
            for (i in 0 until tickCount) {
                val angle = (i * (360f / tickCount) - 90f) * (PI / 180.0)
                val innerR = baseRadius - 12.dp.toPx()
                val outerR = baseRadius - if (i % 3 == 0) 6.dp.toPx() else 9.dp.toPx()
                drawLine(
                    color = Color.White.copy(alpha = if (i % 3 == 0) majorTickAlpha else minorTickAlpha),
                    start = Offset(center.x + (cos(angle) * innerR).toFloat(), center.y + (sin(angle) * innerR).toFloat()),
                    end = Offset(center.x + (cos(angle) * outerR).toFloat(), center.y + (sin(angle) * outerR).toFloat()),
                    strokeWidth = if (i % 3 == 0) 1.6.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Track ring
            val strokePx = (10f - dimFactor * 3f).dp.toPx()
            val arcTopLeft = Offset(center.x - baseRadius, center.y - baseRadius)
            val arcSize = Size(baseRadius * 2f, baseRadius * 2f)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Luminous sweep arc
            val sweep = (animatedProgress * 360f).coerceIn(0f, 360f)
            if (sweep > 1f) {
                drawArc(
                    brush = Brush.linearGradient(
                        colors = listOf(accentStart, accentEnd),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height)
                    ),
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )

                // Glowing tip orb (softened in dimmed Minimalist Night mode)
                val tipAngle = (sweep - 90f) * (PI / 180.0)
                val tipCenter = Offset(
                    x = center.x + (cos(tipAngle) * baseRadius).toFloat(),
                    y = center.y + (sin(tipAngle) * baseRadius).toFloat()
                )
                drawCircle(
                    color = accentEnd.copy(alpha = 0.42f * (1f - dimFactor * 0.65f)),
                    radius = (10f - dimFactor * 3.5f).dp.toPx(),
                    center = tipCenter
                )
                drawCircle(
                    color = Color.White.copy(alpha = 1f - dimFactor * 0.48f),
                    radius = (4f - dimFactor * 1f).dp.toPx(),
                    center = tipCenter
                )
            }
        }
        content()
    }
}

/**
 * Refined soft-tinted squircle icon badge used in quick-action tiles, settings rows, and headers.
 */
@Composable
fun TintedIconBadge(
    icon: ImageVector,
    tint: Color,
    containerColor: Color = tint.copy(alpha = 0.13f),
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    cornerRadius: Dp = 13.dp,
    contentDescription: String? = null,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Gently pulsing live indicator dot (e.g. active Focus session or current timeline time).
 */
@Composable
fun PulsingLiveDot(
    color: Color,
    size: Dp = 8.dp,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "live_dot")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 2.1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_scale"
    )
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.6f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_alpha"
    )

    Box(modifier = modifier.size(size * 2.2f), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    scaleX = pulse
                    scaleY = pulse
                    this.alpha = alpha
                }
                .clip(CircleShape)
                .background(color)
        )
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(color)
        )
    }
}
