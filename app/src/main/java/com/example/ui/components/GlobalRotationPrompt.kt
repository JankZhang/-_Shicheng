package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.view.OrientationEventListener
import android.view.Surface
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.FocusMidnightTop
import com.example.ui.theme.HeroGoldWarm
import kotlinx.coroutines.delay

/**
 * Global orientation-confirmation overlay mounted at the root of the app so EVERY non-fullscreen
 * screen (Tasks, Calendar, Habits, Focus, Countdown, Stats, Settings, Editors, etc.) uses the
 * exact same high-visibility pulsing golden corner rotation button as Fullscreen Focus mode.
 *
 * When [isEnabled] becomes false (e.g., while FocusFullscreenOverlay is mounted and managing
 * immersive fullscreen rotation itself), this controller pauses without resetting the activity's
 * orientation, and resumes seamlessly from the current orientation when [isEnabled] returns true.
 */
@Composable
fun BoxScope.GlobalOrientationPromptOverlay(
    isEnabled: Boolean,
    bottomReservedPadding: Dp = 0.dp
) {
    val context = LocalContext.current
    val activity = context as? Activity

    var lockedOrientation by remember { mutableIntStateOf(currentActivityOrientation(context)) }
    var suggestedOrientation by remember { mutableStateOf<Int?>(null) }
    var candidateOrientation by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(isEnabled) {
        if (isEnabled) {
            val current = currentActivityOrientation(context)
            lockedOrientation = current
            activity?.requestedOrientation = current
        } else {
            suggestedOrientation = null
            candidateOrientation = null
        }
    }

    LaunchedEffect(lockedOrientation, isEnabled) {
        if (isEnabled) {
            activity?.requestedOrientation = lockedOrientation
        }
    }

    // Stabilize physical sensor tilt for 180ms before showing the corner prompt
    LaunchedEffect(candidateOrientation, lockedOrientation, isEnabled) {
        if (!isEnabled) {
            suggestedOrientation = null
            return@LaunchedEffect
        }
        val cand = candidateOrientation
        if (cand == null || cand == lockedOrientation) {
            suggestedOrientation = null
            return@LaunchedEffect
        }
        delay(180L)
        if (isEnabled && candidateOrientation == cand && cand != lockedOrientation) {
            suggestedOrientation = cand
        }
    }

    // Auto-dismiss prompt after 8 seconds if user doesn't tap it
    LaunchedEffect(suggestedOrientation) {
        val shown = suggestedOrientation ?: return@LaunchedEffect
        delay(8_000L)
        if (suggestedOrientation == shown) {
            suggestedOrientation = null
        }
    }

    DisposableEffect(context, isEnabled) {
        if (!isEnabled) {
            onDispose { }
        } else {
            val listener = object : OrientationEventListener(context) {
                override fun onOrientationChanged(orientation: Int) {
                    if (orientation == ORIENTATION_UNKNOWN) return
                    val detected = when {
                        orientation >= 325 || orientation <= 35 -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        orientation in 55..125 -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
                        orientation in 235..305 -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                        else -> null
                    } ?: return
                    if (detected != candidateOrientation) {
                        candidateOrientation = detected
                    }
                }
            }
            if (listener.canDetectOrientation()) {
                listener.enable()
            }
            onDispose {
                listener.disable()
            }
        }
    }

    val targetOrient = suggestedOrientation
    var lastPromptCorner by remember { mutableStateOf(Alignment.BottomEnd) }
    var lastIconRotationDeg by remember { mutableFloatStateOf(90f) }
    var lastTargetLabel by remember { mutableStateOf("旋转屏幕") }

    if (targetOrient != null) {
        lastPromptCorner = resolveRotationPromptCorner(lockedOrientation, targetOrient)
        lastIconRotationDeg = resolvePromptIconRotation(lockedOrientation, targetOrient)
        lastTargetLabel = when (targetOrient) {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
            ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE -> "切换横屏"
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT -> "切换竖屏"
            else -> "旋转屏幕"
        }
    }

    val extraBottom = if (lastPromptCorner == Alignment.BottomEnd || lastPromptCorner == Alignment.BottomStart) {
        bottomReservedPadding
    } else {
        0.dp
    }

    AnimatedVisibility(
        visible = isEnabled && targetOrient != null,
        enter = scaleIn(
            initialScale = 0.55f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            )
        ) + fadeIn(tween(240, easing = ShichengMotion.EmphasizedDecelerate)),
        exit = scaleOut(
            targetScale = 0.65f,
            animationSpec = tween(180, easing = ShichengMotion.EmphasizedAccelerate)
        ) + fadeOut(tween(160)),
        modifier = Modifier
            .align(lastPromptCorner)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(
                PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 18.dp,
                    bottom = 18.dp + extraBottom
                )
            )
    ) {
        AnimatedCornerRotateButton(
            contentDescription = lastTargetLabel,
            baseRotationDeg = lastIconRotationDeg,
            onClick = {
                if (targetOrient != null) {
                    lockedOrientation = targetOrient
                    suggestedOrientation = null
                }
            }
        )
    }
}

/**
 * Animated pulsing corner rotation confirmation button with rocking screen-rotation glyph.
 * Shared identically between Fullscreen Focus mode and all non-fullscreen screens.
 */
@Composable
fun AnimatedCornerRotateButton(
    contentDescription: String,
    baseRotationDeg: Float,
    onClick: () -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "rotate_prompt")
    val ringScale by infinite.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.42f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotate_ring_scale"
    )
    val ringAlpha by infinite.animateFloat(
        initialValue = 0.55f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotate_ring_alpha"
    )
    val iconRock by infinite.animateFloat(
        initialValue = -14f,
        targetValue = 14f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rotate_icon_rock"
    )

    Box(
        modifier = Modifier.size(64.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .graphicsLayer {
                    scaleX = ringScale
                    scaleY = ringScale
                    alpha = ringAlpha
                }
                .clip(CircleShape)
                .background(HeroGoldWarm)
        )
        Surface(
            modifier = Modifier
                .size(54.dp)
                .pressScale(pressedScale = 0.90f)
                .clip(CircleShape)
                .clickable(onClick = onClick)
                .testTag("focus_rotate_confirm_button"),
            shape = CircleShape,
            color = FocusMidnightTop.copy(alpha = 0.92f),
            shadowElevation = 8.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.ScreenRotation,
                    contentDescription = contentDescription,
                    tint = HeroGoldWarm,
                    modifier = Modifier
                        .size(26.dp)
                        .graphicsLayer {
                            rotationZ = baseRotationDeg + iconRock
                        }
                )
            }
        }
    }
}

fun currentActivityOrientation(context: Context): Int {
    val rotation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        context.display?.rotation
    } else {
        @Suppress("DEPRECATION")
        (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay?.rotation
    }
    return when (rotation) {
        Surface.ROTATION_90 -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        Surface.ROTATION_270 -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
        Surface.ROTATION_0 -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        else -> if (context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }
}

/**
 * Corner placement geometry for the rotation confirmation button:
 * - From Portrait to either Landscape: Bottom-Right corner (Alignment.BottomEnd).
 * - From Landscape back to Portrait: Top-Right corner (Alignment.TopEnd).
 * - From Reverse Landscape back to Portrait: Bottom-Left corner (Alignment.BottomStart).
 */
fun resolveRotationPromptCorner(currentOrientation: Int, targetOrientation: Int?): Alignment {
    return when (currentOrientation) {
        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT -> Alignment.BottomEnd
        ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE -> when (targetOrientation) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT -> Alignment.TopEnd
            else -> Alignment.BottomEnd
        }
        ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE -> when (targetOrientation) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT -> Alignment.BottomStart
            else -> Alignment.BottomEnd
        }
        else -> Alignment.BottomEnd
    }
}

fun resolvePromptIconRotation(currentOrientation: Int, targetOrientation: Int?): Float {
    return when (currentOrientation to targetOrientation) {
        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT to ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE -> 90f
        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT to ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE -> -90f
        ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE to ActivityInfo.SCREEN_ORIENTATION_PORTRAIT -> -90f
        ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE to ActivityInfo.SCREEN_ORIENTATION_PORTRAIT -> 90f
        else -> 180f
    }
}
