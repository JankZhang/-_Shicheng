package com.example.ui.splash

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.ui.components.ShichengMotion
import com.example.ui.components.rememberCachedDrawableBitmap
import com.example.ui.theme.HeroGoldWarm
import com.example.ui.theme.LocalShichengAtmosphere
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Branded cold-start splash choreography for Shicheng ("拾程").
 * Smoothly covers DataStore hydration and background image prewarming with
 * an orbital compass ring draw-in, spring emblem reveal, and staggered editorial typography,
 * fully harmonized with the user's active atmospheric theme.
 */
@Composable
fun ShichengSplashScreen(
    onMinimumDurationFinished: () -> Unit
) {
    val atmosphere = LocalShichengAtmosphere.current
    val isDark = atmosphere.isDark
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val titleColor = if (isDark) Color.White else MaterialTheme.colorScheme.onBackground
    val subtitleColor = if (isDark) Color.White.copy(alpha = 0.72f) else MaterialTheme.colorScheme.onSurfaceVariant
    val trackRingColor = if (isDark) Color.White.copy(alpha = 0.10f) else primaryColor.copy(alpha = 0.12f)
    val innerRingColor = if (isDark) Color.White.copy(alpha = 0.22f) else primaryColor.copy(alpha = 0.24f)
    val badgeBgColor = if (isDark) Color.White.copy(alpha = 0.12f) else atmosphere.tonalPillBg

    val ringSweep = remember { Animatable(0f) }
    val emblemScale = remember { Animatable(0.74f) }
    val emblemAlpha = remember { Animatable(0f) }
    val titleAlpha = remember { Animatable(0f) }
    val titleOffsetY = remember { Animatable(24f) }
    val tagAlpha = remember { Animatable(0f) }

    val iconBitmap = rememberCachedDrawableBitmap(R.drawable.img_app_icon_shicheng, reqMaxPx = 256)

    LaunchedEffect(Unit) {
        launch {
            ringSweep.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 680, easing = ShichengMotion.EmphasizedDecelerate)
            )
        }
        launch {
            emblemAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 360, easing = ShichengMotion.EmphasizedDecelerate)
            )
        }
        launch {
            emblemScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        delay(130L)
        launch {
            titleAlpha.animateTo(1f, tween(340, easing = ShichengMotion.EmphasizedDecelerate))
        }
        launch {
            titleOffsetY.animateTo(0f, tween(420, easing = ShichengMotion.EmphasizedDecelerate))
        }
        delay(150L)
        launch {
            tagAlpha.animateTo(1f, tween(320, easing = ShichengMotion.EmphasizedDecelerate))
        }
        delay(560L)
        onMinimumDurationFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(atmosphere.canvasBrush)
            .testTag("shicheng_splash_screen"),
        contentAlignment = Alignment.Center
    ) {
        // Subtle ambient atmospheric glow orbs matched to the active theme
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(atmosphere.glowPrimary.copy(alpha = if (isDark) 0.34f else 0.32f), Color.Transparent),
                    center = Offset(size.width * 0.22f, size.height * 0.24f),
                    radius = size.minDimension * 0.65f
                ),
                radius = size.minDimension * 0.65f,
                center = Offset(size.width * 0.22f, size.height * 0.24f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(atmosphere.glowSecondary.copy(alpha = if (isDark) 0.26f else 0.24f), Color.Transparent),
                    center = Offset(size.width * 0.82f, size.height * 0.72f),
                    radius = size.minDimension * 0.58f
                ),
                radius = size.minDimension * 0.58f,
                center = Offset(size.width * 0.82f, size.height * 0.72f)
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        ) {
            // Animated orbital time rings + brand emblem
            Box(
                modifier = Modifier.size(164.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val p = ringSweep.value
                    val center = Offset(size.width / 2f, size.height / 2f)

                    // Outer luminous progress orbit
                    val outerRadius = size.minDimension / 2f - 8.dp.toPx()
                    val outerTopLeft = Offset(center.x - outerRadius, center.y - outerRadius)
                    val outerSize = Size(outerRadius * 2f, outerRadius * 2f)
                    drawArc(
                        color = trackRingColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = outerTopLeft,
                        size = outerSize,
                        style = Stroke(width = 2.dp.toPx())
                    )
                    if (p > 0.01f) {
                        val sweep = 360f * p
                        drawArc(
                            brush = Brush.sweepGradient(
                                0.0f to secondaryColor,
                                0.55f to HeroGoldWarm,
                                1.0f to primaryColor
                            ),
                            startAngle = -90f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = outerTopLeft,
                            size = outerSize,
                            style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
                        )
                        // Comet tip spark
                        val rad = (sweep - 90f) * (PI / 180.0)
                        val tip = Offset(
                            x = center.x + (cos(rad) * outerRadius).toFloat(),
                            y = center.y + (sin(rad) * outerRadius).toFloat()
                        )
                        drawCircle(color = HeroGoldWarm.copy(alpha = 0.42f), radius = 7.dp.toPx(), center = tip)
                        drawCircle(color = if (isDark) Color.White else primaryColor, radius = 2.8.dp.toPx(), center = tip)
                    }

                    // Inner counter-rotating subtle dial ring
                    val innerRadius = outerRadius - 14.dp.toPx()
                    val innerTopLeft = Offset(center.x - innerRadius, center.y - innerRadius)
                    val innerSize = Size(innerRadius * 2f, innerRadius * 2f)
                    if (p > 0.05f) {
                        drawArc(
                            color = innerRingColor.copy(alpha = innerRingColor.alpha * p),
                            startAngle = 90f,
                            sweepAngle = -240f * p,
                            useCenter = false,
                            topLeft = innerTopLeft,
                            size = innerSize,
                            style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }

                // Centered rounded-square Shicheng emblem
                Surface(
                    modifier = Modifier
                        .size(86.dp)
                        .graphicsLayer {
                            scaleX = emblemScale.value
                            scaleY = emblemScale.value
                            alpha = emblemAlpha.value
                        },
                    shape = RoundedCornerShape(24.dp),
                    color = atmosphere.cardSurfaceElevated,
                    shadowElevation = if (isDark) 10.dp else 6.dp
                ) {
                    if (iconBitmap != null) {
                        Image(
                            bitmap = iconBitmap,
                            contentDescription = "拾程图标",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp))
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Text(
                                text = "拾",
                                style = MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.Bold,
                                color = primaryColor
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(28.dp))

            Text(
                text = "拾程",
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 34.sp,
                    letterSpacing = 6.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = titleColor,
                modifier = Modifier.graphicsLayer {
                    alpha = titleAlpha.value
                    translationY = titleOffsetY.value
                }
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = "拾起每一程时间 · 纯本地专注规划",
                style = MaterialTheme.typography.bodyMedium.copy(letterSpacing = 1.2.sp),
                color = subtitleColor,
                modifier = Modifier.graphicsLayer {
                    alpha = tagAlpha.value
                }
            )
        }

        // Bottom subtle version badge
        Surface(
            shape = CircleShape,
            color = badgeBgColor,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 32.dp)
                .graphicsLayer { alpha = tagAlpha.value }
        ) {
            Text(
                text = "v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp),
                color = subtitleColor,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
            )
        }
    }
}
