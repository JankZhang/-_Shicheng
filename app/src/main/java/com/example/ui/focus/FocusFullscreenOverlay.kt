package com.example.ui.focus

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.OrientationEventListener
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.system.FocusPhase
import com.example.system.FocusUiState
import com.example.ui.ShichengViewModel
import com.example.ui.components.AnimatedCornerRotateButton
import com.example.ui.components.FocusBreathingDial
import com.example.ui.components.PulsingLiveDot
import com.example.ui.components.ShichengMotion
import com.example.ui.components.currentActivityOrientation
import com.example.ui.components.pressScale
import com.example.ui.components.rememberCachedDrawableBitmap
import com.example.ui.components.resolvePromptIconRotation
import com.example.ui.components.resolveRotationPromptCorner
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.BrandTealDark
import com.example.ui.theme.FocusMidnightTop
import com.example.ui.theme.HeroGoldWarm
import com.example.ui.theme.MonoNumeralStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * True Fullscreen Focus Overlay rendered above root Scaffold (completely hides NavigationBar & system bars).
 * Features:
 * - Locks orientation on entry so tilting never exits fullscreen or auto-rotates unexpectedly.
 * - Uses OrientationEventListener to detect physical device rotation and shows an animated
 *   corner rotation confirmation button in the exact rotated corner.
 * - Adaptive Portrait / Landscape layouts with smooth M3 transitions.
 */
@Composable
fun FocusFullscreenOverlay(
    vm: ShichengViewModel,
    preserveOrientationOnExit: Boolean = false,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val focusState by vm.focusState.collectAsStateWithLifecycle()
    val allTasks by vm.tasks.collectAsStateWithLifecycle()
    val allSubtasks by vm.subtasks.collectAsStateWithLifecycle()
    val latestPreserveOrientation by rememberUpdatedState(preserveOrientationOnExit)

    var showSoundPicker by remember { mutableStateOf(false) }
    var showSubtaskOverlay by remember { mutableStateOf(false) }
    var showDistractionDialog by remember { mutableStateOf(false) }
    var showCalmAbortDialog by remember { mutableStateOf(false) }

    BackHandler {
        when {
            showSoundPicker -> showSoundPicker = false
            showSubtaskOverlay -> showSubtaskOverlay = false
            showDistractionDialog -> showDistractionDialog = false
            showCalmAbortDialog -> showCalmAbortDialog = false
            else -> onExit()
        }
    }

    // Determine initial physical orientation and lock it on entry
    var lockedOrientation by remember {
        mutableIntStateOf(currentActivityOrientation(context))
    }
    var suggestedOrientation by remember { mutableStateOf<Int?>(null) }
    var candidateOrientation by remember { mutableStateOf<Int?>(null) }

    // Apply immersive fullscreen bars, keep-screen-on, and orientation lock
    DisposableEffect(Unit) {
        val window = activity?.window
        if (window != null) {
            val ctrl = WindowCompat.getInsetsController(window, window.decorView)
            ctrl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            ctrl.hide(WindowInsetsCompat.Type.systemBars())
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        activity?.requestedOrientation = lockedOrientation

        onDispose {
            // Stop ambient sound cleanly when leaving fullscreen since sound controls live exclusively inside fullscreen
            vm.focusEngine.stopWhiteNoiseOnLeave()
            val w = activity?.window
            if (w != null) {
                WindowCompat.getInsetsController(w, w.decorView).show(WindowInsetsCompat.Type.systemBars())
                w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            if (!latestPreserveOrientation) {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    // Apply newly confirmed orientation when user taps the corner rotation prompt
    LaunchedEffect(lockedOrientation) {
        activity?.requestedOrientation = lockedOrientation
    }

    // Stabilize raw sensor candidate for 180ms before showing prompt; clear immediately if back to locked
    LaunchedEffect(candidateOrientation, lockedOrientation) {
        val cand = candidateOrientation
        if (cand == null || cand == lockedOrientation) {
            suggestedOrientation = null
            return@LaunchedEffect
        }
        delay(180L)
        if (candidateOrientation == cand && cand != lockedOrientation) {
            suggestedOrientation = cand
        }
    }

    // Auto-dismiss suggestion after 8 seconds if user doesn't tap it
    LaunchedEffect(suggestedOrientation) {
        val shown = suggestedOrientation ?: return@LaunchedEffect
        delay(8_000L)
        if (suggestedOrientation == shown) {
            suggestedOrientation = null
        }
    }

    // Physical device orientation listener (requires zero extra Android permissions)
    DisposableEffect(context) {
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

    val prefs by vm.appPrefs.collectAsStateWithLifecycle()
    val subtasksById = remember(allSubtasks) { allSubtasks.associateBy { it.id } }
    val subtasksByTask = remember(allSubtasks) { allSubtasks.groupBy { it.taskId } }
    val woopMap = remember(prefs.taskWoopPlansJson) {
        com.example.core.DisciplinePlusEngine.parseTaskWoopPlans(prefs.taskWoopPlansJson)
    }
    val pendingFocusPrelude by vm.pendingFocusPrelude.collectAsStateWithLifecycle()
    val dialText = when {
        focusState.phase == FocusPhase.IDLE && prefs.focusSelectedTab == 1 -> "00:00"
        focusState.phase == FocusPhase.IDLE && prefs.focusSelectedTab == 2 -> String.format("%02d:00", prefs.focusCountdownMinutes)
        else -> focusState.formattedTime()
    }
    val isBreakPhase = focusState.phase == FocusPhase.SHORT_BREAK || focusState.phase == FocusPhase.LONG_BREAK
    val isActivelyRunning = focusState.phase != FocusPhase.IDLE && !focusState.isPaused
    val minimalNightEnabled = com.example.ui.theme.LocalShichengAtmosphere.current.isDark
    val isMinimalNightDimmed = minimalNightEnabled && focusState.isBlockingEligible

    val dialAccentStart by animateColorAsState(
        targetValue = when {
            isMinimalNightDimmed && isBreakPhase -> Color(0xFF335B55)
            isMinimalNightDimmed -> Color(0xFF3E4D6B)
            minimalNightEnabled && isBreakPhase -> Color(0xFF479187)
            minimalNightEnabled -> Color(0xFF566E9E)
            isBreakPhase -> BrandTealDark
            else -> Color(0xFF7AA2F7)
        },
        animationSpec = tween(650, easing = FastOutSlowInEasing),
        label = "fs_dial_start"
    )
    val dialAccentEnd by animateColorAsState(
        targetValue = when {
            isMinimalNightDimmed && isBreakPhase -> Color(0xFF537E77)
            isMinimalNightDimmed -> Color(0xFF8C7753)
            minimalNightEnabled && isBreakPhase -> Color(0xFF6BA89E)
            minimalNightEnabled -> Color(0xFFB39869)
            isBreakPhase -> Color(0xFF93E5D8)
            else -> HeroGoldWarm
        },
        animationSpec = tween(650, easing = FastOutSlowInEasing),
        label = "fs_dial_end"
    )
    val fsTrackColor by animateColorAsState(
        targetValue = if (isMinimalNightDimmed) Color.White.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.14f),
        animationSpec = tween(650, easing = FastOutSlowInEasing),
        label = "fs_dial_track"
    )
    val fsNumeralColor by animateColorAsState(
        targetValue = when {
            isMinimalNightDimmed -> Color(0xFF97A0B0)
            minimalNightEnabled -> Color(0xFFD0D8E6)
            else -> Color.White
        },
        animationSpec = tween(650, easing = FastOutSlowInEasing),
        label = "fs_numeral_color"
    )
    val fsBgPhotoAlpha by animateFloatAsState(
        targetValue = when {
            isMinimalNightDimmed -> 0f
            minimalNightEnabled -> 0.06f
            else -> 0.36f
        },
        animationSpec = tween(650, easing = FastOutSlowInEasing),
        label = "fs_photo_alpha"
    )
    val boundSubtasks = remember(focusState.boundTaskId, allTasks, subtasksById, subtasksByTask) {
        val tid = focusState.boundTaskId ?: return@remember emptyList()
        val resolvedParentId = com.example.core.FocusGoalFilter.decodeSubtaskId(tid)
            ?.let { sid -> subtasksById[sid]?.taskId }
            ?: tid
        val parent = allTasks.firstOrNull { it.id == resolvedParentId }
        if (parent == null || parent.isNote || parent.status == com.example.data.local.TaskStatus.TRASHED ||
            parent.status == com.example.data.local.TaskStatus.ARCHIVED ||
            parent.status == com.example.data.local.TaskStatus.PURGED_HIDDEN
        ) {
            return@remember emptyList()
        }
        subtasksByTask[resolvedParentId].orEmpty().sortedBy { it.sortOrder }
    }
    var chromeVisible by remember { mutableStateOf(true) }
    var chromeInteractionNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(
        isActivelyRunning,
        focusState.pendingCompletion,
        chromeVisible,
        chromeInteractionNonce,
        showSoundPicker,
        showSubtaskOverlay,
        showDistractionDialog,
        showCalmAbortDialog
    ) {
        if (!isActivelyRunning || focusState.pendingCompletion != null) {
            chromeVisible = true
            return@LaunchedEffect
        }
        if (chromeVisible && !showSoundPicker && !showSubtaskOverlay && !showDistractionDialog && !showCalmAbortDialog) {
            delay(6_000L)
            chromeVisible = false
        }
    }

    // Subtle OLED burn-in pixel shift (±5dp/±4dp every 60s in dark running mode)
    var burnInStep by remember { mutableIntStateOf(0) }
    LaunchedEffect(isMinimalNightDimmed, isActivelyRunning) {
        if (!isMinimalNightDimmed || !isActivelyRunning) {
            burnInStep = 0
            return@LaunchedEffect
        }
        while (true) {
            delay(60_000L)
            burnInStep = (burnInStep + 1) % 5
        }
    }
    val burnInTargets = remember { listOf(0 to 0, 5 to -4, -5 to -3, -4 to 5, 4 to 4) }
    val (targetShiftX, targetShiftY) = burnInTargets[burnInStep % burnInTargets.size]
    val burnInOffsetX by animateDpAsState(
        targetValue = targetShiftX.dp,
        animationSpec = tween(1_200, easing = FastOutSlowInEasing),
        label = "fs_oled_shift_x"
    )
    val burnInOffsetY by animateDpAsState(
        targetValue = targetShiftY.dp,
        animationSpec = tween(1_200, easing = FastOutSlowInEasing),
        label = "fs_oled_shift_y"
    )

    val fsChromeAlpha by animateFloatAsState(
        targetValue = when {
            !chromeVisible && isActivelyRunning && focusState.pendingCompletion == null -> 0f
            isMinimalNightDimmed -> 0.52f
            else -> 1f
        },
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "fs_chrome_alpha"
    )

    val dialProgress = remember(focusState) {
        when {
            focusState.pendingCompletion != null -> 1f
            focusState.phase == FocusPhase.IDLE -> 1f
            focusState.phase == FocusPhase.STOPWATCH || focusState.phase == FocusPhase.FLOW_OVERTIME ->
                ((focusState.displaySeconds % 60) / 60f).coerceIn(0.02f, 1f)
            else -> {
                val tot = focusState.totalPhaseSeconds.coerceAtLeast(1)
                (focusState.displaySeconds.toFloat() / tot.toFloat()).coerceIn(0f, 1f)
            }
        }
    }

    val isLandscapeLayout = lockedOrientation == ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE ||
        lockedOrientation == ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
    val latestShowPicker by rememberUpdatedState(showSoundPicker)
    val latestShowSubtask by rememberUpdatedState(showSubtaskOverlay)
    val latestOnExit by rememberUpdatedState(onExit)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        if (!latestShowPicker && !latestShowSubtask) {
                            chromeVisible = !chromeVisible
                            chromeInteractionNonce++
                        }
                    },
                    onDoubleTap = {
                        if (!latestShowPicker && !latestShowSubtask) {
                            latestOnExit()
                        }
                    }
                )
            }
            .testTag("focus_fullscreen_overlay")
    ) {
        val fullscreenZenBitmap = rememberCachedDrawableBitmap(R.drawable.img_focus_zen, reqMaxPx = 900)
        if (fullscreenZenBitmap != null && fsBgPhotoAlpha > 0.01f) {
            Image(
                bitmap = fullscreenZenBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().alpha(fsBgPhotoAlpha)
            )
        }
        if (!isMinimalNightDimmed) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.72f),
                                Color.Black.copy(alpha = 0.46f),
                                Color.Black.copy(alpha = 0.86f)
                            )
                        )
                    )
            )
        }

        val scope = rememberCoroutineScope()

        // Fullscreen-only sound pill (play/mute + curated track picker; never collides with corner rotation prompt)
        FocusFullscreenSoundPill(
            isPlaying = focusState.isWhiteNoisePlaying,
            activeTrack = focusState.soundTrack,
            pickerExpanded = showSoundPicker,
            onTogglePlay = { vm.focusEngine.toggleWhiteNoise(!focusState.isWhiteNoisePlaying) },
            onTogglePicker = { showSoundPicker = !showSoundPicker },
            modifier = Modifier
                .align(Alignment.TopStart)
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .alpha(if (showSoundPicker) 1f else fsChromeAlpha)
        )

        // Top-end compact glassmorphic pill: quick dark/light theme toggle + 1-tap exit fullscreen
        Surface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .heightIn(min = 48.dp)
                .alpha(if (showSoundPicker) 0.4f else fsChromeAlpha),
            shape = CircleShape,
            color = Color(0xFF141824).copy(alpha = 0.68f)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .pressScale()
                        .clip(CircleShape)
                        .background(if (minimalNightEnabled) HeroGoldWarm.copy(alpha = 0.18f) else Color.Transparent)
                        .clickable {
                            scope.launch {
                                val nextStyle = if (minimalNightEnabled) {
                                    prefs.themeStyle.lightCounterpart()
                                } else {
                                    prefs.themeStyle.darkCounterpart()
                                }
                                vm.prefs.setThemeStyle(nextStyle)
                                vm.prefs.setThemeMode(if (nextStyle.isDark) AppThemeMode.DARK else AppThemeMode.LIGHT)
                            }
                        }
                        .testTag("focus_fullscreen_dark_toggle"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (minimalNightEnabled) Icons.Default.DarkMode else Icons.Default.LightMode,
                        contentDescription = if (minimalNightEnabled) "切换回浅色主题" else "切换为深色暗夜",
                        tint = if (minimalNightEnabled) HeroGoldWarm else Color.White.copy(alpha = 0.82f),
                        modifier = Modifier.size(19.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(20.dp)
                        .background(Color.White.copy(alpha = 0.14f))
                )
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .pressScale()
                        .clip(CircleShape)
                        .clickable(onClick = onExit)
                        .testTag("focus_fullscreen_exit_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.FullscreenExit,
                        contentDescription = "退出全屏专注",
                        tint = Color.White.copy(alpha = 0.82f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        val doneSubCount = remember(boundSubtasks) { boundSubtasks.count { it.isDone } }

        // Adaptive Portrait vs Landscape Fullscreen Content (with subtle OLED pixel shift)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .offset(x = burnInOffsetX, y = burnInOffsetY)
                .padding(horizontal = 28.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            val wideMode = isLandscapeLayout || maxWidth > maxHeight
            AnimatedContent(
                targetState = wideMode,
                transitionSpec = { ShichengMotion.sharedAxisZ(forward = true) },
                label = "focus_fullscreen_orientation_layout"
            ) { landscape ->
                if (landscape) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        FocusBreathingDial(
                            progress = dialProgress,
                            isRunning = isActivelyRunning,
                            accentStart = dialAccentStart,
                            accentEnd = dialAccentEnd,
                            trackColor = fsTrackColor,
                            dimmed = isMinimalNightDimmed,
                            modifier = Modifier.size(252.dp)
                        ) {
                            Text(
                                dialText,
                                style = MonoNumeralStyle.copy(
                                    fontSize = 52.sp,
                                    lineHeight = 58.sp,
                                    color = fsNumeralColor,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }

                        val boundSubtask = remember(focusState.boundTaskId, subtasksById) {
                            com.example.core.FocusGoalFilter.decodeSubtaskId(focusState.boundTaskId)
                                ?.let { sid -> subtasksById[sid] }
                        }
                        val boundTask = remember(focusState.boundTaskId, boundSubtask, allTasks) {
                            val parentId = boundSubtask?.taskId ?: focusState.boundTaskId
                            parentId?.let { tid ->
                                allTasks.firstOrNull {
                                    it.id == tid &&
                                        !it.isNote &&
                                        it.status != com.example.data.local.TaskStatus.TRASHED &&
                                        it.status != com.example.data.local.TaskStatus.ARCHIVED &&
                                        it.status != com.example.data.local.TaskStatus.PURGED_HIDDEN
                                }
                            }
                        }
                        val nextUndoneSubtask = remember(boundSubtask, boundTask?.id, subtasksByTask) {
                            boundSubtask?.takeIf { !it.isDone }
                                ?: boundTask?.let { bt -> subtasksByTask[bt.id]?.firstOrNull { !it.isDone } }
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.widthIn(min = 240.dp, max = 360.dp)
                        ) {
                            FocusFullscreenStatusBlock(
                                focusState = focusState,
                                isActivelyRunning = isActivelyRunning,
                                dialAccentEnd = dialAccentEnd,
                                dimmed = isMinimalNightDimmed,
                                flowtimeAutoOvertime = prefs.focusFlowtimeAutoOvertime
                            )
                            if (prefs.focusCompanionEnabled && focusState.pendingCompletion == null) {
                                FocusDeskCompanionBanner(
                                    focusState = focusState,
                                    noteToSelf = prefs.focusNoteToSelf,
                                    dimmed = isMinimalNightDimmed
                                )
                            }
                            if (focusState.pendingCompletion != null && boundTask != null) {
                                FocusCompletionTaskCheckOffBar(
                                    task = boundTask,
                                    nextUndoneSubtask = nextUndoneSubtask,
                                    onCompleteTask = { vm.toggleTaskCompletion(boundTask.id) },
                                    onCompleteSubtask = { sub ->
                                        val encodedSubId = com.example.core.FocusGoalFilter.encodeSubtaskFocusId(sub.id)
                                        if (vm.checkTaskUnlockedOrPrompt(encodedSubId, "完成此子任务")) {
                                            scope.launch {
                                                val msg = vm.repo.updateSubtask(sub.copy(isDone = true))
                                                vm.showMessage(msg ?: "已勾选子任务「${sub.title}」")
                                            }
                                        }
                                    },
                                    onBumpProgress25 = {
                                        scope.launch {
                                            val (newProg, msg) = vm.repo.bumpTaskProgress(boundTask.id, 25)
                                            if (newProg == null && msg != null) {
                                                if (vm.checkTaskUnlockedOrPrompt(boundTask.id, "完成此任务", includeUndoneSubtaskPrerequisites = true)) {
                                                    vm.showMessage(msg)
                                                }
                                            } else if (newProg != null) {
                                                vm.showMessage(
                                                    msg ?: if (newProg >= 100) "进度已达 100%，任务完成！" else "已推进任务进度至 $newProg%"
                                                )
                                            }
                                        }
                                    }
                                )
                            }
                            val fsPending = focusState.pendingCompletion
                            if (fsPending != null && fsPending.hasNextSprintTask && !fsPending.nextSprintTaskTitle.isNullOrBlank()) {
                                FocusSprintAutoAdvanceBar(
                                    currentStepIndex = focusState.sprintIndex,
                                    totalSteps = focusState.sprintQueue.size,
                                    nextTaskTitle = fsPending.nextSprintTaskTitle,
                                    completedAtKey = fsPending.completedAtMillis,
                                    onAdvanceNow = { vm.focusEngine.advanceSprintToNext(fsPending.completedAtMillis) },
                                    onStopSprint = { vm.focusEngine.clearSprintQueue() },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Box(modifier = Modifier.alpha(fsChromeAlpha)) {
                                FocusFullscreenActionRow(
                                    vm = vm,
                                    focusState = focusState,
                                    selectedTab = prefs.focusSelectedTab,
                                    customCountdownMins = prefs.focusCountdownMinutes,
                                    dimmed = isMinimalNightDimmed,
                                    calmAbortEnabled = prefs.focusCalmAbortEnabled,
                                    subtaskDoneCount = doneSubCount,
                                    subtaskTotalCount = boundSubtasks.size,
                                    onOpenSubtasks = {
                                        chromeVisible = true
                                        showSubtaskOverlay = true
                                        chromeInteractionNonce++
                                    },
                                    onRequestCalmAbort = {
                                        chromeVisible = true
                                        showCalmAbortDialog = true
                                    },
                                    onOpenDistractionNote = {
                                        chromeVisible = true
                                        showDistractionDialog = true
                                    }
                                )
                            }
                        }
                    }
                } else {
                    val boundSubtask = remember(focusState.boundTaskId, subtasksById) {
                        com.example.core.FocusGoalFilter.decodeSubtaskId(focusState.boundTaskId)
                            ?.let { sid -> subtasksById[sid] }
                    }
                    val boundTask = remember(focusState.boundTaskId, boundSubtask, allTasks) {
                        val parentId = boundSubtask?.taskId ?: focusState.boundTaskId
                        parentId?.let { tid ->
                            allTasks.firstOrNull {
                                it.id == tid &&
                                    !it.isNote &&
                                    it.status != com.example.data.local.TaskStatus.TRASHED &&
                                    it.status != com.example.data.local.TaskStatus.ARCHIVED &&
                                    it.status != com.example.data.local.TaskStatus.PURGED_HIDDEN
                            }
                        }
                    }
                    val nextUndoneSubtask = remember(boundSubtask, boundTask?.id, subtasksByTask) {
                        boundSubtask?.takeIf { !it.isDone }
                            ?: boundTask?.let { bt -> subtasksByTask[bt.id]?.firstOrNull { !it.isDone } }
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        FocusFullscreenStatusBlock(
                            focusState = focusState,
                            isActivelyRunning = isActivelyRunning,
                            dialAccentEnd = dialAccentEnd,
                            dimmed = isMinimalNightDimmed,
                            flowtimeAutoOvertime = prefs.focusFlowtimeAutoOvertime
                        )
                        FocusBreathingDial(
                            progress = dialProgress,
                            isRunning = isActivelyRunning,
                            accentStart = dialAccentStart,
                            accentEnd = dialAccentEnd,
                            trackColor = fsTrackColor,
                            dimmed = isMinimalNightDimmed,
                            modifier = Modifier.size(286.dp)
                        ) {
                            Text(
                                dialText,
                                style = MonoNumeralStyle.copy(
                                    fontSize = 58.sp,
                                    lineHeight = 64.sp,
                                    color = fsNumeralColor,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        if (prefs.focusCompanionEnabled && focusState.pendingCompletion == null) {
                            FocusDeskCompanionBanner(
                                focusState = focusState,
                                noteToSelf = prefs.focusNoteToSelf,
                                dimmed = isMinimalNightDimmed
                            )
                        }
                        if (focusState.pendingCompletion != null && boundTask != null) {
                            FocusCompletionTaskCheckOffBar(
                                task = boundTask,
                                nextUndoneSubtask = nextUndoneSubtask,
                                onCompleteTask = { vm.toggleTaskCompletion(boundTask.id) },
                                onCompleteSubtask = { sub ->
                                    val encodedSubId = com.example.core.FocusGoalFilter.encodeSubtaskFocusId(sub.id)
                                    if (vm.checkTaskUnlockedOrPrompt(encodedSubId, "完成此子任务")) {
                                        scope.launch {
                                            val msg = vm.repo.updateSubtask(sub.copy(isDone = true))
                                            vm.showMessage(msg ?: "已勾选子任务「${sub.title}」")
                                        }
                                    }
                                },
                                onBumpProgress25 = {
                                    scope.launch {
                                        val (newProg, msg) = vm.repo.bumpTaskProgress(boundTask.id, 25)
                                        if (newProg == null && msg != null) {
                                            if (vm.checkTaskUnlockedOrPrompt(boundTask.id, "完成此任务", includeUndoneSubtaskPrerequisites = true)) {
                                                vm.showMessage(msg)
                                            }
                                        } else if (newProg != null) {
                                            vm.showMessage(
                                                msg ?: if (newProg >= 100) "进度已达 100%，任务完成！" else "已推进任务进度至 $newProg%"
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier.widthIn(max = 360.dp)
                            )
                        }
                        val fsPending = focusState.pendingCompletion
                        if (fsPending != null && fsPending.hasNextSprintTask && !fsPending.nextSprintTaskTitle.isNullOrBlank()) {
                            FocusSprintAutoAdvanceBar(
                                currentStepIndex = focusState.sprintIndex,
                                totalSteps = focusState.sprintQueue.size,
                                nextTaskTitle = fsPending.nextSprintTaskTitle,
                                completedAtKey = fsPending.completedAtMillis,
                                onAdvanceNow = { vm.focusEngine.advanceSprintToNext(fsPending.completedAtMillis) },
                                onStopSprint = { vm.focusEngine.clearSprintQueue() },
                                modifier = Modifier.widthIn(max = 360.dp)
                            )
                        }
                        Box(modifier = Modifier.alpha(fsChromeAlpha)) {
                            FocusFullscreenActionRow(
                                vm = vm,
                                focusState = focusState,
                                selectedTab = prefs.focusSelectedTab,
                                customCountdownMins = prefs.focusCountdownMinutes,
                                dimmed = isMinimalNightDimmed,
                                calmAbortEnabled = prefs.focusCalmAbortEnabled,
                                subtaskDoneCount = doneSubCount,
                                subtaskTotalCount = boundSubtasks.size,
                                onOpenSubtasks = {
                                    chromeVisible = true
                                    showSubtaskOverlay = true
                                    chromeInteractionNonce++
                                },
                                onRequestCalmAbort = {
                                    chromeVisible = true
                                    showCalmAbortDialog = true
                                },
                                onOpenDistractionNote = {
                                    chromeVisible = true
                                    showDistractionDialog = true
                                }
                            )
                        }
                    }
                }
            }
        }

        // Animated Corner Rotation Prompt Button (placed in the exact rotated corner)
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

        AnimatedVisibility(
            visible = targetOrient != null && !showSoundPicker,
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
                .safeDrawingPadding()
                .padding(24.dp)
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

        // In-fullscreen glassmorphic soundscape selector overlay
        FocusFullscreenSoundPickerOverlay(
            visible = showSoundPicker,
            isPlaying = focusState.isWhiteNoisePlaying,
            activeTrack = focusState.soundTrack,
            volume = focusState.soundVolume,
            secondaryTrack = focusState.secondarySoundTrack,
            secondaryVolume = focusState.secondarySoundVolume,
            continueOutsideFullscreen = focusState.continueSoundOutsideFullscreen,
            onSelectTrack = { track ->
                vm.focusEngine.selectSoundTrack(track, autoPlay = true)
            },
            onToggleMute = {
                vm.focusEngine.toggleWhiteNoise(false)
            },
            onVolumeChange = { vol ->
                vm.focusEngine.setSoundVolume(vol)
            },
            onSelectSecondaryTrack = { track ->
                vm.focusEngine.selectSecondarySoundTrack(track)
            },
            onSecondaryVolumeChange = { vol ->
                vm.focusEngine.setSecondarySoundVolume(vol)
            },
            onToggleContinueOutside = { enabled ->
                vm.focusEngine.setContinueSoundOutsideFullscreen(enabled)
            },
            onDismiss = { showSoundPicker = false }
        )

        // In-fullscreen glassmorphic subtask checklist overlay
        FocusFullscreenSubtaskOverlay(
            visible = showSubtaskOverlay && boundSubtasks.isNotEmpty(),
            taskTitle = focusState.boundTaskTitle.orEmpty(),
            subtasks = boundSubtasks,
            onToggleSubtask = { sub -> vm.toggleSubtaskCompletion(sub) },
            onDismiss = { showSubtaskOverlay = false }
        )

        if (showDistractionDialog) {
            FocusDistractionNoteDialog(
                onSaveDistraction = { thought ->
                    showDistractionDialog = false
                    scope.launch {
                        vm.repo.saveTask(
                            com.example.data.local.TaskEntity(
                                title = thought,
                                listId = null,
                                tagsCsv = "杂念"
                            )
                        )
                        vm.showMessage("已记入收集箱 #杂念，继续安心专注")
                    }
                },
                onDismiss = { showDistractionDialog = false }
            )
        }

        if (showCalmAbortDialog) {
            val elapsedSecs = (focusState.totalPhaseSeconds - focusState.displaySeconds)
                .coerceAtLeast(0)
                .coerceAtLeast(vm.focusEngine.currentElapsedActiveSeconds())
            val elapsedMins = elapsedSecs / 60
            val remainingMins = (focusState.displaySeconds + 59) / 60
            val resolvedWoopTaskId = focusState.boundTaskId?.let { bid ->
                com.example.core.FocusGoalFilter.decodeSubtaskId(bid)?.let { sid ->
                    subtasksById[sid]?.taskId
                } ?: bid
            }
            val boundWoop = resolvedWoopTaskId?.let { woopMap[it] }.orEmpty()
            FocusCalmAbortDialog(
                elapsedMinutes = elapsedMins,
                remainingMinutes = remainingMins,
                elapsedSeconds = elapsedSecs,
                calmCountdownEnabled = prefs.focusCalmAbortEnabled,
                woopObstaclePlan = boundWoop,
                stakedBeans = focusState.activeStakeBeans,
                isCountdown = focusState.phase == FocusPhase.COUNTDOWN,
                onKeepFocusing = { showCalmAbortDialog = false },
                onCompleteEarly = {
                    showCalmAbortDialog = false
                    vm.focusEngine.completePomodoroEarly()
                },
                onConfirmAbort = { reason, disablePrompt ->
                    showCalmAbortDialog = false
                    scope.launch {
                        if (!reason.isNullOrBlank()) {
                            vm.prefs.recordFocusAbortReason(reason)
                        }
                        if (disablePrompt) {
                            vm.prefs.setFocusCalmAbortEnabled(false)
                        }
                    }
                    vm.focusEngine.finishEarly()
                }
            )
        }

        val pendingPrelude = pendingFocusPrelude
        if (pendingPrelude != null) {
            FocusBreathPreludeOverlay(
                boundTaskTitle = pendingPrelude.displayTitle?.takeIf { it.isNotBlank() } ?: focusState.boundTaskTitle,
                onReadyToStart = { vm.confirmPendingFocusPrelude() },
                onCancel = { vm.cancelPendingFocusPrelude() }
            )
        }
    }
}

@Composable
private fun FocusFullscreenStatusBlock(
    focusState: FocusUiState,
    isActivelyRunning: Boolean,
    dialAccentEnd: Color,
    dimmed: Boolean = false,
    flowtimeAutoOvertime: Boolean = false
) {
    val pending = focusState.pendingCompletion
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (pending != null) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = dialAccentEnd,
                    modifier = Modifier.size(18.dp)
                )
            } else if (isActivelyRunning) {
                PulsingLiveDot(color = dialAccentEnd, size = 7.dp)
            }
            val headline = if (pending != null) {
                when {
                    pending.isMicroStart -> "5 分钟微启动达成 ✨"
                    pending.completedPhase == FocusPhase.FOCUSING -> "专注完成 · 第 ${focusState.sessionPomodoros} 轮"
                    pending.completedPhase == FocusPhase.FLOW_OVERTIME -> "心流顺延已结算 ✨"
                    pending.completedPhase == FocusPhase.SHORT_BREAK || pending.completedPhase == FocusPhase.LONG_BREAK -> "${pending.completedPhase.label}已结束"
                    pending.completedPhase == FocusPhase.COUNTDOWN -> "倒计时已完成"
                    else -> "本阶段已完成"
                }
            } else {
                val baseLabel = when {
                    focusState.isMicroStart && focusState.phase == FocusPhase.COUNTDOWN -> "5 分钟微启动"
                    focusState.phase == FocusPhase.FLOW_OVERTIME -> "🌊 心流顺延中"
                    else -> focusState.phase.label
                }
                baseLabel +
                    (if (focusState.isPaused) " · 已暂停" else "") +
                    (if (dimmed) " · 极简黑夜" else "")
            }
            Text(
                headline + if (focusState.isInSprintQueue) " · 连跑 ${focusState.sprintIndex + 1}/${focusState.sprintQueue.size}" else "",
                style = MaterialTheme.typography.titleMedium,
                color = if (dimmed) Color(0xFF8A93A3) else Color.White.copy(alpha = 0.92f),
                fontWeight = FontWeight.SemiBold
            )
        }
        if (pending != null) {
            val hint = when {
                pending.isMicroStart -> "已经迈出最难的一步，趁热继续专注吗？"
                pending.completedPhase == FocusPhase.FLOW_OVERTIME -> "已合并心流时长，建议按比例休息"
                else -> "已振动提醒，确认后再进入下一阶段"
            }
            Text(
                hint,
                style = MaterialTheme.typography.labelMedium,
                color = dialAccentEnd
            )
        } else if (flowtimeAutoOvertime && !focusState.isMicroStart &&
            (focusState.phase == FocusPhase.FOCUSING || focusState.phase == FocusPhase.COUNTDOWN)
        ) {
            Text(
                "🌊 已开启心流顺延 · 到点不振动自动续跑",
                style = MaterialTheme.typography.labelSmall,
                color = if (dimmed) Color(0xFF6BA89E) else Color(0xFF93E5D8)
            )
        }
        focusState.boundTaskTitle?.let {
            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = if (dimmed) 0.08f else 0.14f)
            ) {
                Text(
                    "专注任务：$it",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (dimmed) Color(0xFF8A93A3) else Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                )
            }
        }
        if (focusState.sessionMicroGoal.isNotBlank()) {
            Surface(
                shape = CircleShape,
                color = HeroGoldWarm.copy(alpha = if (dimmed) 0.08f else 0.16f)
            ) {
                Text(
                    "🎯 本轮目标：${focusState.sessionMicroGoal}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (dimmed) Color(0xFF9EA8B8) else HeroGoldWarm,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun FocusFullscreenActionRow(
    vm: ShichengViewModel,
    focusState: FocusUiState,
    selectedTab: Int = 0,
    customCountdownMins: Int = 15,
    dimmed: Boolean = false,
    calmAbortEnabled: Boolean = true,
    subtaskDoneCount: Int = 0,
    subtaskTotalCount: Int = 0,
    onOpenSubtasks: () -> Unit = {},
    onRequestCalmAbort: () -> Unit = {},
    onOpenDistractionNote: () -> Unit = {}
) {
    val pending = focusState.pendingCompletion
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (pending != null) {
                val nextPhase = pending.suggestedNextPhase
                if (pending.isMicroStart && nextPhase != null) {
                    val nextMins = (pending.suggestedNextDurationSeconds / 60).coerceAtLeast(1)
                    Button(
                        onClick = { vm.focusEngine.confirmStartNextPhase() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HeroGoldWarm,
                            contentColor = FocusMidnightTop
                        ),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f, fill = false).height(48.dp).pressScale().testTag("fs_focus_micro_continue")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("续 ${nextMins} 分番茄", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                    Button(
                        onClick = { vm.focusEngine.continueCountdownFromCompletion(10) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = 0.16f),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.height(48.dp).testTag("fs_focus_micro_add_10m")
                    ) {
                        Text("+10分", color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    }
                    Button(
                        onClick = { vm.focusEngine.dismissCompletionAndReset() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = 0.14f),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.height(48.dp).testTag("fs_focus_dismiss_complete_button")
                    ) {
                        Text("收工", color = Color.White, maxLines = 1, softWrap = false)
                    }
                } else if (nextPhase != null) {
                    val isNextBreak = nextPhase == FocusPhase.SHORT_BREAK || nextPhase == FocusPhase.LONG_BREAK
                    val nextMins = (pending.suggestedNextDurationSeconds / 60).coerceAtLeast(1)
                    val nextLabel = if (isNextBreak) {
                        "开始${nextPhase.label}(${nextMins}分)"
                    } else {
                        "开始下一轮专注"
                    }
                    Button(
                        onClick = { vm.focusEngine.confirmStartNextPhase() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isNextBreak) Color(0xFF93E5D8) else HeroGoldWarm,
                            contentColor = FocusMidnightTop
                        ),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f, fill = false).height(48.dp).pressScale().testTag("fs_focus_confirm_next_button")
                    ) {
                        Icon(
                            imageVector = if (isNextBreak) Icons.Default.Coffee else Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = nextLabel,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = { vm.focusEngine.dismissCompletionAndReset() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = 0.16f),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier.height(48.dp).testTag("fs_focus_dismiss_complete_button")
                    ) {
                        Text(
                            text = "结束本轮",
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                } else {
                    Button(
                        onClick = { vm.focusEngine.dismissCompletionAndReset() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HeroGoldWarm,
                            contentColor = FocusMidnightTop
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.height(48.dp).pressScale().testTag("fs_focus_dismiss_complete_button")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("完成", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            } else when {
                focusState.phase == FocusPhase.IDLE -> {
                    Button(
                        onClick = {
                            val mode = when (selectedTab) {
                                1 -> com.example.system.TaskFocusLaunchMode.STOPWATCH
                                2 -> com.example.system.TaskFocusLaunchMode.COUNTDOWN
                                else -> com.example.system.TaskFocusLaunchMode.POMODORO
                            }
                            vm.requestFocusLaunchWithPrelude(
                                com.example.ui.PendingFocusPreludeLaunch.TaskLaunch(
                                    com.example.system.TaskFocusLaunchRequest(
                                        taskId = focusState.boundTaskId,
                                        taskTitle = focusState.boundTaskTitle.orEmpty(),
                                        mode = mode,
                                        countdownMinutes = customCountdownMins
                                    )
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HeroGoldWarm,
                            contentColor = FocusMidnightTop
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.height(48.dp).pressScale().testTag("fs_focus_start_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("开始专注", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
                focusState.phase == FocusPhase.SHORT_BREAK || focusState.phase == FocusPhase.LONG_BREAK -> {
                    if (focusState.isPaused) {
                        Button(
                            onClick = { vm.focusEngine.resume() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HeroGoldWarm,
                                contentColor = FocusMidnightTop
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.height(48.dp).pressScale().testTag("fs_focus_resume_button")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("继续休息", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Button(
                            onClick = { vm.focusEngine.pause() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White.copy(alpha = if (dimmed) 0.07f else 0.18f),
                                contentColor = if (dimmed) Color(0xFF8C94A4) else Color.White
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.height(48.dp).pressScale().testTag("fs_focus_pause_button")
                        ) { Text("暂停", fontWeight = FontWeight.Medium) }
                    }
                    Button(
                        onClick = { vm.focusEngine.skipBreak() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = if (dimmed) 0.05f else 0.14f),
                            contentColor = if (dimmed) Color(0xFF8C94A4) else Color.White
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.height(48.dp).pressScale().testTag("fs_focus_skip_break_button")
                    ) {
                        Icon(Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("跳过休息", fontWeight = FontWeight.Medium)
                    }
                }
                focusState.isPaused -> {
                    val isStakedCountdown = focusState.phase == FocusPhase.COUNTDOWN && focusState.activeStakeBeans > 0
                    Button(
                        onClick = { vm.focusEngine.resume() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HeroGoldWarm,
                            contentColor = FocusMidnightTop
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.height(48.dp).pressScale().testTag("fs_focus_resume_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("继续", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            if (focusState.phase == FocusPhase.FLOW_OVERTIME) {
                                vm.focusEngine.finishFlowtimeOvertime()
                            } else if (focusState.phase == FocusPhase.FOCUSING || isStakedCountdown) {
                                val elapsedSecs = vm.focusEngine.currentElapsedActiveSeconds()
                                if (calmAbortEnabled || elapsedSecs >= 60 || focusState.activeStakeBeans > 0) {
                                    onRequestCalmAbort()
                                } else {
                                    vm.focusEngine.finishEarly()
                                }
                            } else {
                                vm.focusEngine.finishEarly()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = if (dimmed) 0.08f else 0.16f),
                            contentColor = if (dimmed) Color(0xFF9AA4B4) else Color.White
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.height(48.dp).pressScale().testTag("fs_focus_stop_button")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        val canRecordStop = when (focusState.phase) {
                            FocusPhase.COUNTDOWN -> !isStakedCountdown &&
                                (focusState.totalPhaseSeconds - focusState.displaySeconds).coerceAtLeast(0) >= 60
                            FocusPhase.STOPWATCH -> focusState.displaySeconds >= 5
                            else -> false
                        }
                        Text(
                            text = when {
                                focusState.phase == FocusPhase.FOCUSING || isStakedCountdown -> "结束"
                                focusState.phase == FocusPhase.FLOW_OVERTIME -> "结算心流"
                                canRecordStop -> "结束并记录"
                                else -> "结束"
                            },
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                else -> {
                    val isStakedCountdown = focusState.phase == FocusPhase.COUNTDOWN && focusState.activeStakeBeans > 0
                    Button(
                        onClick = { vm.focusEngine.pause() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = if (dimmed) 0.07f else 0.18f),
                            contentColor = if (dimmed) Color(0xFF8C94A4) else Color.White
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.height(48.dp).pressScale().testTag("fs_focus_pause_button")
                    ) { Text("暂停", fontWeight = FontWeight.Medium) }
                    Button(
                        onClick = {
                            if (focusState.phase == FocusPhase.FLOW_OVERTIME) {
                                vm.focusEngine.finishFlowtimeOvertime()
                            } else if (focusState.phase == FocusPhase.FOCUSING || isStakedCountdown) {
                                val elapsedSecs = vm.focusEngine.currentElapsedActiveSeconds()
                                if (calmAbortEnabled || elapsedSecs >= 60 || focusState.activeStakeBeans > 0) {
                                    onRequestCalmAbort()
                                } else {
                                    vm.focusEngine.finishEarly()
                                }
                            } else {
                                vm.focusEngine.finishEarly()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = if (dimmed) 0.05f else 0.11f),
                            contentColor = if (dimmed) Color(0xFF7D8596) else Color.White.copy(alpha = 0.85f)
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.height(48.dp).pressScale().testTag("fs_focus_stop_button")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        val canRecordStop = when (focusState.phase) {
                            FocusPhase.COUNTDOWN -> !isStakedCountdown &&
                                (focusState.totalPhaseSeconds - focusState.displaySeconds).coerceAtLeast(0) >= 60
                            FocusPhase.STOPWATCH -> focusState.displaySeconds >= 5
                            else -> false
                        }
                        Text(
                            text = when {
                                focusState.phase == FocusPhase.FOCUSING || isStakedCountdown -> "结束"
                                focusState.phase == FocusPhase.FLOW_OVERTIME -> "结算心流"
                                canRecordStop -> "结束并记录"
                                else -> "结束"
                            },
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        if (pending != null &&
            !pending.isMicroStart &&
            (pending.completedPhase == FocusPhase.FOCUSING || pending.completedPhase == FocusPhase.COUNTDOWN)
        ) {
            Surface(
                shape = CircleShape,
                color = Color(0xFF93E5D8).copy(alpha = if (dimmed) 0.10f else 0.22f),
                modifier = Modifier
                    .pressScale()
                    .clip(CircleShape)
                    .clickable { vm.focusEngine.enterFlowtimeOvertime() }
                    .testTag("fs_focus_enter_flowtime_btn")
            ) {
                Text(
                    text = "🌊 顺势继续心流（静音正计时）",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (dimmed) Color(0xFF6BA89E) else Color(0xFF93E5D8),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
        }

        val showDistractionPill = pending == null &&
            (focusState.phase == FocusPhase.FOCUSING ||
                focusState.phase == FocusPhase.STOPWATCH ||
                focusState.phase == FocusPhase.COUNTDOWN ||
                focusState.phase == FocusPhase.FLOW_OVERTIME)
        val showSubtasksPill = subtaskTotalCount > 0

        if (showDistractionPill || showSubtasksPill) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showDistractionPill) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = if (dimmed) 0.06f else 0.12f),
                        modifier = Modifier
                            .pressScale()
                            .clip(CircleShape)
                            .clickable(onClick = onOpenDistractionNote)
                            .testTag("fs_focus_distraction_note_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.EditNote,
                                contentDescription = null,
                                tint = if (dimmed) Color(0xFF8C7753) else HeroGoldWarm,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "记杂念",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (dimmed) Color(0xFF8A93A3) else Color.White.copy(alpha = 0.88f)
                            )
                        }
                    }
                }
                if (showSubtasksPill) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = if (dimmed) 0.06f else 0.12f),
                        modifier = Modifier
                            .pressScale()
                            .clip(CircleShape)
                            .clickable(onClick = onOpenSubtasks)
                            .testTag("fs_subtasks_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Checklist,
                                contentDescription = "子任务清单",
                                tint = if (dimmed) Color(0xFF8C7753) else HeroGoldWarm,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "子任务 $subtaskDoneCount/$subtaskTotalCount",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (dimmed) Color(0xFF8A93A3) else Color.White.copy(alpha = 0.88f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FocusFullscreenSubtaskOverlay(
    visible: Boolean,
    taskTitle: String,
    subtasks: List<com.example.data.local.SubtaskEntity>,
    onToggleSubtask: (com.example.data.local.SubtaskEntity) -> Unit,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.94f, animationSpec = tween(200)),
        exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.94f, animationSpec = tween(160))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.62f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF151A26).copy(alpha = 0.96f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                modifier = Modifier
                    .fillMaxWidth(0.88f)
                    .widthIn(max = 420.dp)
                    .heightIn(max = 420.dp)
                    .clickable(enabled = false) {}
                    .testTag("fs_subtasks_overlay")
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "子任务清单 (${subtasks.count { it.isDone }}/${subtasks.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            if (taskTitle.isNotBlank()) {
                                Text(
                                    text = taskTitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.62f),
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onDismiss)
                                .testTag("fs_subtasks_close_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "关闭子任务清单",
                                tint = Color.White.copy(alpha = 0.78f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(subtasks, key = { it.id }) { sub ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White.copy(alpha = if (sub.isDone) 0.05f else 0.10f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onToggleSubtask(sub) }
                                    .testTag("fs_subtask_item_${sub.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (sub.isDone) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                        contentDescription = if (sub.isDone) "已完成" else "未完成",
                                        tint = if (sub.isDone) BrandTealDark else HeroGoldWarm,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = sub.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (sub.isDone) Color.White.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.92f),
                                        textDecoration = if (sub.isDone) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

