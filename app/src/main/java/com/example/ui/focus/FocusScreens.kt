package com.example.ui.focus

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.view.OrientationEventListener
import android.view.Surface
import android.view.WindowManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.DateTimeUtil
import com.example.core.FocusGoalFilter
import com.example.data.local.FocusDurationRules
import com.example.data.local.TaskEntity
import com.example.data.local.TaskStatus
import com.example.system.FocusPhase
import com.example.system.OriginOsHelper
import com.example.ui.ShichengViewModel
import com.example.ui.components.*
import com.example.ui.stats.FocusLightScrollCard
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FocusScreen(
    vm: ShichengViewModel,
    isActiveTab: Boolean = true,
    onOpenWhitelist: () -> Unit = {},
    onOpenFocusSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusState by remember(vm.focusState) {
        vm.focusState.map { it.copy(displaySeconds = 0) }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = vm.focusState.value.copy(displaySeconds = 0))
    val canRecordStop by remember(vm.focusState) {
        vm.focusState.map { st ->
            when (st.phase) {
                FocusPhase.COUNTDOWN -> st.activeStakeBeans <= 0 &&
                    (st.totalPhaseSeconds - st.displaySeconds).coerceAtLeast(0) >= 60
                FocusPhase.STOPWATCH -> st.displaySeconds >= 5
                else -> false
            }
        }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(
        initialValue = run {
            val st = vm.focusState.value
            when (st.phase) {
                FocusPhase.COUNTDOWN -> st.activeStakeBeans <= 0 &&
                    (st.totalPhaseSeconds - st.displaySeconds).coerceAtLeast(0) >= 60
                FocusPhase.STOPWATCH -> st.displaySeconds >= 5
                else -> false
            }
        }
    )
    val pendingFocusPrelude by vm.pendingFocusPrelude.collectAsStateWithLifecycle()
    val isFocusFullscreen by vm.isFocusFullscreen.collectAsStateWithLifecycle()
    val prefs by vm.appPrefs.collectAsStateWithLifecycle()
    val perms by vm.permissions.collectAsStateWithLifecycle()
    val sessions by vm.focusSessions.collectAsStateWithLifecycle()
    val namedTimers by vm.namedTimers.collectAsStateWithLifecycle()
    val allTasks by vm.tasks.collectAsStateWithLifecycle()
    val allSubtasks by vm.subtasks.collectAsStateWithLifecycle()
    val completedTaskRecords by vm.completedTaskRecords.collectAsStateWithLifecycle()
    val subtasksByTask = remember(allSubtasks) { allSubtasks.groupBy { it.taskId } }

    val rewardWallet by vm.rewardWallet.collectAsStateWithLifecycle()
    val goalTractionInfo by vm.goalTractionInfo.collectAsStateWithLifecycle()

    // Flip-to-Focus hardware accelerometer controller (zero extra permissions; stops when backgrounded to another app,
    // while keeping active face-down monitoring alive when the screen turns off during a flip-armed focus session)
    val flipController = remember(context) { com.example.system.FlipToFocusSensorController(context) }
    val isFaceDown by flipController.isFaceDown.collectAsState()
    var flipArmedSession by remember { mutableStateOf(false) }
    var liftGraceSeconds by remember { mutableStateOf<Int?>(null) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var isAppInForeground by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED))
    }
    var isScreenOffWhileFlipFocused by remember { mutableStateOf(false) }
    val latestFlipArmed by rememberUpdatedState(flipArmedSession)
    val latestFocusPhase by rememberUpdatedState(focusState.phase)

    DisposableEffect(lifecycleOwner, context) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_START -> {
                    isAppInForeground = true
                    isScreenOffWhileFlipFocused = false
                }
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> {
                    val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
                    val screenOff = pm?.isInteractive == false
                    isAppInForeground = false
                    isScreenOffWhileFlipFocused = screenOff && latestFlipArmed && latestFocusPhase != FocusPhase.IDLE
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val shouldListenFlip = prefs.flipToFocusEnabled &&
        flipController.isHardwareSupported &&
        ((isAppInForeground && isActiveTab) || (flipArmedSession && focusState.phase != FocusPhase.IDLE && (isAppInForeground || isScreenOffWhileFlipFocused)))

    DisposableEffect(shouldListenFlip) {
        if (shouldListenFlip) {
            flipController.start()
        } else {
            flipController.stop()
        }
        onDispose { flipController.stop() }
    }

    LaunchedEffect(focusState.lastStakeOutcomeMessage) {
        val msg = focusState.lastStakeOutcomeMessage
        if (!msg.isNullOrBlank()) {
            vm.showMessage(msg)
            vm.focusEngine.clearStakeOutcomeMessage()
        }
    }

    var selectedTab by rememberSaveable { mutableIntStateOf(prefs.focusSelectedTab) }
    LaunchedEffect(prefs.focusSelectedTab) {
        if (focusState.phase == FocusPhase.IDLE) {
            selectedTab = prefs.focusSelectedTab
        }
    }
    val customCountdownMins = prefs.focusCountdownMinutes
    var showAddNamedTimer by remember { mutableStateOf(false) }
    var showBindTaskSheet by remember { mutableStateOf(false) }
    var showGoalExclusionSheet by remember { mutableStateOf(false) }
    var showManualLogDialog by remember { mutableStateOf(false) }
    var showSoundPicker by remember { mutableStateOf(false) }
    var showDistractionDialog by remember { mutableStateOf(false) }
    var showCalmAbortDialog by remember { mutableStateOf(false) }
    var showMicroGoalDialog by remember { mutableStateOf(false) }
    var showSprintQueueSheet by remember { mutableStateOf(false) }
    var showStakeSheet by remember { mutableStateOf(false) }
    var showFlowtimeSheet by remember { mutableStateOf(false) }
    var showGoalPickerSheet by remember { mutableStateOf(false) }
    var showQuickPomoDurationDialog by remember { mutableStateOf(false) }
    var showQuickCountdownDurationDialog by remember { mutableStateOf(false) }

    LaunchedEffect(pendingFocusPrelude) {
        when (val pending = pendingFocusPrelude) {
            is com.example.ui.PendingFocusPreludeLaunch.TaskLaunch -> {
                selectedTab = when (pending.request.mode) {
                    com.example.system.TaskFocusLaunchMode.STOPWATCH -> 1
                    com.example.system.TaskFocusLaunchMode.COUNTDOWN -> 2
                    else -> 0
                }
            }
            is com.example.ui.PendingFocusPreludeLaunch.SprintLaunch -> {
                selectedTab = 0
            }
            null -> Unit
        }
    }

    // Keep top mode tab aligned when restoring an active/paused session after process kill
    LaunchedEffect(focusState.phase) {
        when (focusState.phase) {
            FocusPhase.STOPWATCH -> selectedTab = 1
            FocusPhase.COUNTDOWN -> selectedTab = 2
            FocusPhase.FOCUSING, FocusPhase.SHORT_BREAK, FocusPhase.LONG_BREAK, FocusPhase.FLOW_OVERTIME -> selectedTab = 0
            FocusPhase.IDLE -> Unit
        }
    }

    DisposableEffect(Unit) {
        onDispose { vm.focusEngine.stopWhiteNoiseOnLeave() }
    }

    val hasOpenFocusOverlay = pendingFocusPrelude != null ||
        focusState.pendingCompletion != null ||
        showAddNamedTimer ||
        showBindTaskSheet ||
        showGoalExclusionSheet ||
        showManualLogDialog ||
        showSoundPicker ||
        showDistractionDialog ||
        showCalmAbortDialog ||
        showMicroGoalDialog ||
        showSprintQueueSheet ||
        showStakeSheet ||
        showFlowtimeSheet ||
        showGoalPickerSheet ||
        showQuickPomoDurationDialog ||
        showQuickCountdownDurationDialog

    LaunchedEffect(
        shouldListenFlip,
        isActiveTab,
        isFaceDown,
        hasOpenFocusOverlay,
        focusState.phase,
        focusState.isPaused,
        focusState.pendingCompletion,
        selectedTab,
        customCountdownMins
    ) {
        if (!shouldListenFlip) {
            if (focusState.phase == FocusPhase.IDLE) flipArmedSession = false
            liftGraceSeconds = null
            return@LaunchedEffect
        }
        when (focusState.phase) {
            FocusPhase.IDLE -> {
                flipArmedSession = false
                liftGraceSeconds = null
                if (isActiveTab && isFaceDown && !hasOpenFocusOverlay) {
                    delay(500L)
                    var effectiveBoundId = focusState.boundTaskId
                    if (effectiveBoundId != null) {
                        val subId = FocusGoalFilter.decodeSubtaskId(effectiveBoundId)
                        val isBindingValid = if (subId != null) {
                            val sub = allSubtasks.firstOrNull { it.id == subId }
                            val parent = sub?.let { s -> allTasks.firstOrNull { it.id == s.taskId } }
                            sub != null && !sub.isDone && parent != null && !parent.isNote && (parent.status == TaskStatus.TODO || parent.status == TaskStatus.DONE)
                        } else {
                            val t = allTasks.firstOrNull { it.id == effectiveBoundId }
                            t != null && !t.isNote && t.status == TaskStatus.TODO
                        }
                        if (!isBindingValid) {
                            vm.focusEngine.bindTask(null, null)
                            effectiveBoundId = null
                            vm.showMessage(
                                if (subId != null) "原绑定子任务已失效，已自动切换为自由专注"
                                else "原绑定任务已失效，已自动切换为自由专注"
                            )
                        }
                    }
                    if (effectiveBoundId != null && !vm.checkTaskUnlockedOrPrompt(effectiveBoundId, "开启专注")) {
                        return@LaunchedEffect
                    }
                    flipController.pulseFlipConfirm()
                    flipArmedSession = true
                    when (selectedTab) {
                        0 -> vm.focusEngine.startPomodoro()
                        1 -> vm.focusEngine.startStopwatch()
                        2 -> vm.focusEngine.startCountdown(customCountdownMins)
                    }
                }
            }
            FocusPhase.FOCUSING, FocusPhase.COUNTDOWN, FocusPhase.STOPWATCH -> {
                if (isFaceDown) {
                    val wasInLiftGrace = liftGraceSeconds != null
                    liftGraceSeconds = null
                    when {
                        focusState.isPaused && focusState.pendingCompletion == null -> {
                            delay(500L)
                            flipController.pulseFlipConfirm()
                            flipArmedSession = true
                            vm.focusEngine.resume()
                            vm.showMessage("检测到扣屏，已自动恢复专注")
                        }
                        !focusState.isPaused && focusState.pendingCompletion == null && !flipArmedSession -> {
                            delay(450L)
                            flipController.pulseFlipConfirm()
                            flipArmedSession = true
                        }
                        !focusState.isPaused && focusState.pendingCompletion == null && wasInLiftGrace -> {
                            delay(250L)
                            flipController.pulseFlipResumeConfirm()
                        }
                        else -> {
                            flipArmedSession = true
                        }
                    }
                } else if (flipArmedSession && !focusState.isPaused && focusState.pendingCompletion == null) {
                    for (sec in 8 downTo 1) {
                        liftGraceSeconds = sec
                        delay(1000L)
                    }
                    liftGraceSeconds = null
                    flipController.pulseFlipPause()
                    vm.focusEngine.pause()
                    vm.showMessage("检测到已拿起手机，已为你轻暂停专注")
                } else {
                    liftGraceSeconds = null
                }
            }
            else -> {
                liftGraceSeconds = null
            }
        }
    }

    val isBreakPhase = focusState.phase == FocusPhase.SHORT_BREAK || focusState.phase == FocusPhase.LONG_BREAK
    val isActivelyRunning = focusState.phase != FocusPhase.IDLE && !focusState.isPaused
    val atmosphere = com.example.ui.theme.LocalShichengAtmosphere.current
    val isDarkTheme = atmosphere.isDark

    val dialAccentStart by animateColorAsState(
        targetValue = if (isBreakPhase) BrandTealDark else Color(0xFF7AA2F7),
        animationSpec = tween(520, easing = FastOutSlowInEasing),
        label = "focus_dial_start"
    )
    val dialAccentEnd by animateColorAsState(
        targetValue = if (isBreakPhase) Color(0xFF93E5D8) else HeroGoldWarm,
        animationSpec = tween(520, easing = FastOutSlowInEasing),
        label = "focus_dial_end"
    )
    val dialTrackColor = Color.White.copy(alpha = 0.14f)

    val today by vm.currentDate.collectAsStateWithLifecycle()
    val tasksById = remember(allTasks) { allTasks.associateBy { it.id } }
    val subtasksById = remember(allSubtasks) { allSubtasks.associateBy { it.id } }
    val completedRecordsById = remember(completedTaskRecords) { completedTaskRecords.associateBy { it.taskId } }
    val todayGoalBreakdown = remember(
        sessions,
        today,
        prefs.focusGoalExcludedTaskIds,
        prefs.focusGoalExcludedKeywords,
        tasksById,
        subtasksById,
        completedRecordsById
    ) {
        FocusGoalFilter.computeDayGoalBreakdown(
            sessions = sessions,
            date = today,
            excludedTaskIds = prefs.focusGoalExcludedTaskIds,
            excludedKeywords = prefs.focusGoalExcludedKeywords,
            tasksById = tasksById,
            subtasksById = subtasksById,
            completedRecordsById = completedRecordsById
        )
    }
    val todayMinutes = todayGoalBreakdown.goalMinutes
    val last7DaysData = remember(sessions, today) {
        val startDate = today.plusDays(-6)
        val startEpoch = startDate.toEpochDay()
        val startMs = startDate.toStartOfDayMillis()
        val endMs = today.toEndOfDayMillis()
        val secBuckets = IntArray(7)
        sessions.forEach { s ->
            if (!s.completed || s.effectiveSeconds < FocusGoalFilter.EFFECTIVE_FOCUS_MIN_SECONDS || s.finishedAt !in startMs..endMs) return@forEach
            val idx = (DateTimeUtil.fromMillis(s.finishedAt).toEpochDay() - startEpoch).toInt()
            if (idx in 0..6) {
                secBuckets[idx] += s.effectiveSeconds
            }
        }
        List(7) { idx ->
            startDate.plusDays(idx).toMmDd() to (secBuckets[idx] / 60)
        }
    }
    val todayMitIdSet = remember(prefs.dailyMitDateIso, prefs.dailyMitTaskIds, today) {
        if (prefs.dailyMitDateIso == today.toIsoString()) prefs.dailyMitTaskIds.toSet() else emptySet()
    }
    val todayFocusCombo = remember(sessions, today) {
        com.example.core.DisciplinePlusEngine.computeTodayFocusCombo(sessions, today)
    }
    val taskWoopPlans = remember(prefs.taskWoopPlansJson) {
        com.example.core.DisciplinePlusEngine.parseTaskWoopPlans(prefs.taskWoopPlansJson)
    }

    val heroPrimaryText = Color.White
    val heroSecondaryText = Color.White.copy(alpha = 0.72f)

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                expandedHeight = 52.dp,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                ),
                title = {
                    Text(
                        "专注计时",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    IconButton(
                        onClick = { showSoundPicker = true },
                        modifier = Modifier
                            .testTag("focus_top_sound_button")
                    ) {
                        Icon(
                            imageVector = if (focusState.isWhiteNoisePlaying) Icons.Default.VolumeUp else Icons.Default.MusicNote,
                            contentDescription = "专注声景与音量设置",
                            tint = if (focusState.isWhiteNoisePlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    IconButton(
                        onClick = { showManualLogDialog = true },
                        modifier = Modifier
                            .testTag("focus_manual_log_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreTime,
                            contentDescription = "手动补录专注",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    IconButton(
                        onClick = onOpenFocusSettings,
                        modifier = Modifier
                            .testTag("focus_open_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "番茄钟与专注屏蔽设置",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (isDarkTheme) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            atmosphere.tonalPillBg
                        },
                        contentColor = if (isDarkTheme) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier
                            .padding(start = 2.dp, end = 8.dp)
                            .heightIn(min = 32.dp)
                            .pressScale()
                            .clip(CircleShape)
                            .clickable {
                                val nextDark = !isDarkTheme
                                scope.launch {
                                    vm.prefs.setThemeStyle(
                                        if (nextDark) prefs.themeStyle.darkCounterpart()
                                        else prefs.themeStyle.lightCounterpart()
                                    )
                                    vm.prefs.setThemeMode(
                                        if (nextDark) com.example.ui.theme.AppThemeMode.DARK
                                        else com.example.ui.theme.AppThemeMode.LIGHT
                                    )
                                }
                            }
                            .testTag("focus_minimal_night_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = if (isDarkTheme) Icons.Default.DarkMode else Icons.Default.Bedtime,
                                contentDescription = "切换全局深色主题",
                                tint = if (isDarkTheme) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "黑夜",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isDarkTheme) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                color = if (isDarkTheme) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (prefs.appBlockerEnabled && !perms.isBlockerDirectJumpReady) {
                val missingUsage = !perms.hasUsageStatsPermission
                EditorialSurfaceCard(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (missingUsage) {
                                "已开启应用屏蔽，第 1 步：授予「使用情况访问权限」（授权一次长期有效）"
                            } else {
                                "还差一步：开启「显示在其他应用上层」，切到非白名单应用时将直接弹出专注返回页（一次授权永久有效）"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                if (missingUsage) OriginOsHelper.openUsageAccessSettings(context)
                                else OriginOsHelper.openOverlaySettings(context)
                            }
                        ) {
                            Text(if (missingUsage) "去授权" else "去开启")
                        }
                    }
                }
            }

            goalTractionInfo?.let { activeGoal ->
                com.example.ui.tasks.GoalTractionBanner(
                    info = activeGoal,
                    onClick = { showGoalPickerSheet = true }
                )
            }

            // Borderless tonal Mode Tabs
            com.example.ui.theme.TonalSegmentedTabs(
                items = listOf(0, 1, 2),
                selectedItem = selectedTab,
                labelOf = { idx -> listOf("番茄钟", "正计时", "倒计时")[idx] },
                onSelect = { idx ->
                    if (focusState.phase == FocusPhase.IDLE) {
                        selectedTab = idx
                        scope.launch { vm.prefs.setFocusSelectedTab(idx) }
                    }
                }
            )

            if (prefs.flipToFocusEnabled && flipController.isHardwareSupported) {
                FocusFlipToFocusBanner(
                    isIdle = focusState.phase == FocusPhase.IDLE,
                    isPaused = focusState.isPaused,
                    isFaceDown = isFaceDown,
                    liftGraceSecondsRemaining = liftGraceSeconds
                )
            }

            // Atmospheric Hero Dial Card (double-tap anywhere on card to enter Fullscreen Focus)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("focus_timer_hero_card")
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = { vm.enterFocusFullscreen() }
                        )
                    },
                shape = RoundedCornerShape(28.dp),
                color = FocusMidnightTop,
                contentColor = Color.White
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    val zenBitmap = rememberCachedDrawableBitmap(R.drawable.img_focus_zen, reqMaxPx = 900)
                    if (zenBitmap != null) {
                        Image(
                            bitmap = zenBitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize().alpha(if (atmosphere.isDark) 0.42f else 0.65f)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        FocusMidnightTop.copy(alpha = if (atmosphere.isDark) 0.72f else 0.58f),
                                        FocusMidnightBottom.copy(alpha = if (atmosphere.isDark) 0.84f else 0.72f),
                                        FocusMidnightTop.copy(alpha = 0.90f)
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        val pendingCompletion = focusState.pendingCompletion
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.14f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (pendingCompletion != null) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = dialAccentEnd,
                                        modifier = Modifier.size(14.dp)
                                    )
                                } else if (isActivelyRunning) {
                                    PulsingLiveDot(color = dialAccentEnd, size = 6.dp)
                                }
                                val statusLabel = if (pendingCompletion != null) {
                                    when {
                                        pendingCompletion.isMicroStart -> "5 分钟微启动达成 ✨"
                                        pendingCompletion.completedPhase == FocusPhase.FOCUSING -> "专注完成 · 第 ${focusState.sessionPomodoros} 轮"
                                        pendingCompletion.completedPhase == FocusPhase.FLOW_OVERTIME -> "心流顺延已结算 ✨"
                                        pendingCompletion.completedPhase == FocusPhase.SHORT_BREAK || pendingCompletion.completedPhase == FocusPhase.LONG_BREAK ->
                                            "${pendingCompletion.completedPhase.label}已结束"
                                        pendingCompletion.completedPhase == FocusPhase.COUNTDOWN -> "倒计时已完成"
                                        else -> "本阶段已完成"
                                    }
                                } else {
                                    val baseLabel = if (focusState.isMicroStart && focusState.phase == FocusPhase.COUNTDOWN) {
                                        "⚡ 5 分钟微启动"
                                    } else if (focusState.phase == FocusPhase.FLOW_OVERTIME) {
                                        "🌊 心流顺延中"
                                    } else {
                                        focusState.phase.label
                                    }
                                    baseLabel + (if (focusState.isPaused) " · 已暂停" else "")
                                }
                                Text(
                                    statusLabel + if (focusState.isInSprintQueue) " · 连跑 ${focusState.sprintIndex + 1}/${focusState.sprintQueue.size}" else "",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = heroPrimaryText,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        FocusLiveDialSection(
                            vm = vm,
                            selectedTab = selectedTab,
                            customCountdownMins = customCountdownMins,
                            dialAccentStart = dialAccentStart,
                            dialAccentEnd = dialAccentEnd,
                            dialTrackColor = dialTrackColor,
                            heroPrimaryText = heroPrimaryText,
                            onClickQuickPomoDuration = { showQuickPomoDurationDialog = true },
                            onClickQuickCountdownDuration = { showQuickCountdownDurationDialog = true }
                        )

                        val boundTitle = focusState.boundTaskTitle
                        val boundIsExcluded = remember(
                            focusState.boundTaskId,
                            boundTitle,
                            tasksById,
                            subtasksById,
                            prefs.focusGoalExcludedTaskIds,
                            prefs.focusGoalExcludedKeywords
                        ) {
                            val boundId = focusState.boundTaskId
                            if (boundTitle == null && boundId == null) {
                                false
                            } else {
                                val boundSub = FocusGoalFilter.decodeSubtaskId(boundId)?.let { subtasksById[it] }
                                if (boundSub != null) {
                                    FocusGoalFilter.isSubtaskExcludedFromDailyGoal(
                                        subtask = boundSub,
                                        parentTask = tasksById[boundSub.taskId],
                                        excludedTaskIds = prefs.focusGoalExcludedTaskIds,
                                        excludedKeywords = prefs.focusGoalExcludedKeywords
                                    )
                                } else {
                                    FocusGoalFilter.isTaskExcludedFromDailyGoal(
                                        taskId = boundId,
                                        title = boundTitle,
                                        tagsCsv = boundId?.let { tasksById[it]?.tagsCsv },
                                        excludedTaskIds = prefs.focusGoalExcludedTaskIds,
                                        excludedKeywords = prefs.focusGoalExcludedKeywords
                                    )
                                }
                            }
                        }
                        if (boundTitle != null) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .then(
                                        if (focusState.phase == FocusPhase.IDLE) {
                                            Modifier.clickable { showBindTaskSheet = true }
                                        } else Modifier
                                    )
                                    .testTag("focus_bound_task_pill")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.TaskAlt,
                                        contentDescription = null,
                                        tint = dialAccentEnd,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (boundIsExcluded) "$boundTitle（不计目标）" else boundTitle,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = 0.92f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 220.dp)
                                    )
                                    if (focusState.phase == FocusPhase.IDLE) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "解除关联任务",
                                            tint = Color.White.copy(alpha = 0.72f),
                                            modifier = Modifier
                                                .size(15.dp)
                                                .clickable { vm.focusEngine.bindTask(null, null) }
                                        )
                                    }
                                }
                            }
                        }

                        if (focusState.phase == FocusPhase.IDLE) {
                            val showPomoOptions = selectedTab == 0 || selectedTab == 2
                            val flowOn = prefs.focusFlowtimeAutoOvertime
                            val stakeAmt = focusState.activeStakeBeans
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (boundTitle == null) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.White.copy(alpha = 0.14f),
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable { showBindTaskSheet = true }
                                            .testTag("focus_bind_task_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AddTask,
                                                contentDescription = null,
                                                tint = Color.White.copy(alpha = 0.85f),
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "关联任务",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color.White.copy(alpha = 0.88f)
                                            )
                                        }
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = HeroGoldWarm.copy(alpha = 0.20f),
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { showSprintQueueSheet = true }
                                        .testTag("focus_open_sprint_sheet_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.FastForward,
                                            contentDescription = null,
                                            tint = HeroGoldWarm,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "连跑冲刺",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = HeroGoldWarm
                                        )
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = if (focusState.sessionMicroGoal.isNotBlank()) HeroGoldWarm.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.12f),
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { showMicroGoalDialog = true }
                                        .testTag("focus_set_micro_goal_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Flag,
                                            contentDescription = null,
                                            tint = if (focusState.sessionMicroGoal.isNotBlank()) HeroGoldWarm else Color.White.copy(alpha = 0.80f),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = if (focusState.sessionMicroGoal.isNotBlank()) focusState.sessionMicroGoal else "小目标",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (focusState.sessionMicroGoal.isNotBlank()) HeroGoldWarm else Color.White.copy(alpha = 0.86f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 150.dp)
                                        )
                                    }
                                }
                                if (showPomoOptions) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (stakeAmt > 0) HeroGoldWarm.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.12f),
                                        border = if (stakeAmt > 0) BorderStroke(1.dp, HeroGoldWarm.copy(alpha = 0.55f)) else null,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable { showStakeSheet = true }
                                            .testTag("focus_stake_pill_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = if (stakeAmt > 0) "🪙 押注 ${stakeAmt}豆" else "🪙 勇气押注",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (stakeAmt > 0) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (stakeAmt > 0) HeroGoldWarm else Color.White.copy(alpha = 0.86f)
                                            )
                                            if (stakeAmt == 0 && prefs.stakeRecoveryPoolBeans > 0) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(6.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(0xFF93E5D8))
                                                )
                                            }
                                        }
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = if (flowOn) Color(0xFF93E5D8).copy(alpha = 0.22f) else Color.White.copy(alpha = 0.12f),
                                        border = if (flowOn) BorderStroke(1.dp, Color(0xFF93E5D8).copy(alpha = 0.50f)) else null,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable { showFlowtimeSheet = true }
                                            .testTag("focus_flowtime_auto_toggle_pill")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = if (flowOn) "🌊 心流顺延 · 开" else "🌊 心流顺延",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (flowOn) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (flowOn) Color(0xFF93E5D8) else Color.White.copy(alpha = 0.86f)
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            if (focusState.sessionMicroGoal.isNotBlank()) {
                                Surface(
                                    shape = CircleShape,
                                    color = HeroGoldWarm.copy(alpha = 0.15f),
                                    modifier = Modifier.testTag("focus_active_micro_goal_pill")
                                ) {
                                    Text(
                                        text = "🎯 ${focusState.sessionMicroGoal}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = HeroGoldWarm,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .widthIn(max = 260.dp)
                                            .padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }
                            }

                            val showMidFlowPill = pendingCompletion == null &&
                                !focusState.isMicroStart &&
                                (focusState.phase == FocusPhase.FOCUSING || focusState.phase == FocusPhase.COUNTDOWN)
                            if (focusState.activeStakeBeans > 0 || showMidFlowPill) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (focusState.activeStakeBeans > 0) {
                                        Surface(
                                            shape = CircleShape,
                                            color = HeroGoldWarm.copy(alpha = 0.22f)
                                        ) {
                                            Text(
                                                text = "🪙 押注 ${focusState.activeStakeBeans}豆",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = HeroGoldWarm,
                                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                    if (showMidFlowPill) {
                                        val flowOn = prefs.focusFlowtimeAutoOvertime
                                        Surface(
                                            shape = CircleShape,
                                            color = if (flowOn) Color(0xFF93E5D8).copy(alpha = 0.22f) else Color.White.copy(alpha = 0.12f),
                                            border = if (flowOn) BorderStroke(1.dp, Color(0xFF93E5D8).copy(alpha = 0.45f)) else null,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { showFlowtimeSheet = true }
                                                .testTag("focus_flowtime_auto_toggle_pill")
                                        ) {
                                            Text(
                                                text = if (flowOn) "🌊 心流顺延 · 开" else "🌊 心流顺延",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (flowOn) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (flowOn) Color(0xFF93E5D8) else Color.White.copy(alpha = 0.80f),
                                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (pendingCompletion != null) {
                            if (pendingCompletion.completedPhase == FocusPhase.FOCUSING ||
                                pendingCompletion.completedPhase == FocusPhase.COUNTDOWN ||
                                pendingCompletion.completedPhase == FocusPhase.FLOW_OVERTIME
                            ) {
                                FocusComboCompletionBurstBadge(
                                    combo = todayFocusCombo,
                                    completedAtKey = pendingCompletion.completedAtMillis
                                )
                            }
                            val boundSubtask = remember(focusState.boundTaskId, subtasksById) {
                                FocusGoalFilter.decodeSubtaskId(focusState.boundTaskId)?.let { subtasksById[it] }
                            }
                            val boundTask = (boundSubtask?.let { tasksById[it.taskId] }
                                ?: focusState.boundTaskId?.let { tasksById[it] })
                                ?.takeIf {
                                    !it.isNote &&
                                        it.status != TaskStatus.TRASHED &&
                                        it.status != TaskStatus.ARCHIVED &&
                                        it.status != TaskStatus.PURGED_HIDDEN
                                }
                            if (boundTask != null) {
                                val nextSub = remember(boundSubtask, subtasksByTask, boundTask.id) {
                                    boundSubtask?.takeIf { !it.isDone }
                                        ?: subtasksByTask[boundTask.id]?.firstOrNull { !it.isDone }
                                }
                                FocusCompletionTaskCheckOffBar(
                                    task = boundTask,
                                    nextUndoneSubtask = nextSub,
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
                            if (!isFocusFullscreen && pendingCompletion.hasNextSprintTask && !pendingCompletion.nextSprintTaskTitle.isNullOrBlank()) {
                                FocusSprintAutoAdvanceBar(
                                    currentStepIndex = focusState.sprintIndex,
                                    totalSteps = focusState.sprintQueue.size,
                                    nextTaskTitle = pendingCompletion.nextSprintTaskTitle,
                                    completedAtKey = pendingCompletion.completedAtMillis,
                                    onAdvanceNow = { vm.focusEngine.advanceSprintToNext(pendingCompletion.completedAtMillis) },
                                    onStopSprint = { vm.focusEngine.clearSprintQueue() }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val primaryCtaBg = HeroGoldWarm
                            val breakCtaBg = Color(0xFF93E5D8)
                            val secondaryActionBg = Color.White.copy(alpha = 0.18f)
                            if (pendingCompletion != null) {
                                val nextPhase = pendingCompletion.suggestedNextPhase
                                if (pendingCompletion.isMicroStart && nextPhase != null) {
                                    val nextMins = (pendingCompletion.suggestedNextDurationSeconds / 60).coerceAtLeast(1)
                                    Button(
                                        onClick = { vm.focusEngine.confirmStartNextPhase() },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = primaryCtaBg,
                                            contentColor = FocusMidnightTop
                                        ),
                                        shape = RoundedCornerShape(16.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier.weight(1f, fill = false).height(48.dp).pressScale().testTag("focus_micro_continue_pomo")
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("续 ${nextMins} 分番茄", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                    }
                                    Button(
                                        onClick = {
                                            vm.focusEngine.continueCountdownFromCompletion(10)
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = secondaryActionBg,
                                            contentColor = heroPrimaryText
                                        ),
                                        shape = RoundedCornerShape(16.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier.height(48.dp).testTag("focus_micro_add_10m")
                                    ) {
                                        Text("+10分", color = heroPrimaryText, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                                    }
                                    Button(
                                        onClick = { vm.focusEngine.dismissCompletionAndReset() },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = secondaryActionBg,
                                            contentColor = heroPrimaryText
                                        ),
                                        shape = RoundedCornerShape(16.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier.height(48.dp).testTag("focus_dismiss_complete_button")
                                    ) {
                                        Text("收工", color = heroPrimaryText, maxLines = 1, softWrap = false)
                                    }
                                } else if (nextPhase != null) {
                                    val isNextBreak = nextPhase == FocusPhase.SHORT_BREAK || nextPhase == FocusPhase.LONG_BREAK
                                    val nextMins = (pendingCompletion.suggestedNextDurationSeconds / 60).coerceAtLeast(1)
                                    val nextLabel = if (isNextBreak) {
                                        "开始${nextPhase.label}(${nextMins}分)"
                                    } else {
                                        "开始下一轮专注"
                                    }
                                    Button(
                                        onClick = { vm.focusEngine.confirmStartNextPhase() },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isNextBreak) breakCtaBg else primaryCtaBg,
                                            contentColor = FocusMidnightTop
                                        ),
                                        shape = RoundedCornerShape(16.dp),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                        modifier = Modifier.weight(1f, fill = false).height(50.dp).pressScale().testTag("focus_confirm_next_button")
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
                                            containerColor = secondaryActionBg,
                                            contentColor = heroPrimaryText
                                        ),
                                        shape = RoundedCornerShape(16.dp),
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                        modifier = Modifier.height(50.dp).testTag("focus_dismiss_complete_button")
                                    ) {
                                        Text(
                                            text = "结束本轮",
                                            color = heroPrimaryText,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                } else {
                                    Button(
                                        onClick = { vm.focusEngine.dismissCompletionAndReset() },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = primaryCtaBg,
                                            contentColor = FocusMidnightTop
                                        ),
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier.height(50.dp).pressScale().testTag("focus_dismiss_complete_button")
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("完成", fontWeight = FontWeight.Bold)
                                    }
                                }
                            } else when (focusState.phase) {
                                FocusPhase.IDLE -> {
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
                                            containerColor = primaryCtaBg,
                                            contentColor = FocusMidnightTop
                                        ),
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier.height(50.dp).pressScale().testTag("focus_start_button")
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("开始专注", fontWeight = FontWeight.Bold)
                                    }
                                    Button(
                                        onClick = {
                                            vm.requestFocusLaunchWithPrelude(
                                                com.example.ui.PendingFocusPreludeLaunch.TaskLaunch(
                                                    com.example.system.TaskFocusLaunchRequest(
                                                        taskId = focusState.boundTaskId,
                                                        taskTitle = focusState.boundTaskTitle.orEmpty(),
                                                        mode = com.example.system.TaskFocusLaunchMode.MICRO_5_MIN,
                                                        countdownMinutes = 5
                                                    )
                                                )
                                            )
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = secondaryActionBg,
                                            contentColor = heroPrimaryText
                                        ),
                                        shape = RoundedCornerShape(16.dp),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                        modifier = Modifier.height(50.dp).pressScale().testTag("focus_micro_5min_button")
                                    ) {
                                        Icon(Icons.Default.Bolt, contentDescription = null, tint = HeroGoldWarm, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("先做5分", fontWeight = FontWeight.SemiBold, color = heroPrimaryText)
                                    }
                                }
                                FocusPhase.SHORT_BREAK, FocusPhase.LONG_BREAK -> {
                                    if (focusState.isPaused) {
                                        Button(
                                            onClick = { vm.focusEngine.resume() },
                                            colors = ButtonDefaults.buttonColors(containerColor = dialAccentEnd, contentColor = FocusMidnightTop),
                                            shape = RoundedCornerShape(16.dp)
                                        ) { Text("继续休息", fontWeight = FontWeight.SemiBold) }
                                    } else {
                                        Button(
                                            onClick = { vm.focusEngine.pause() },
                                            colors = ButtonDefaults.buttonColors(containerColor = secondaryActionBg, contentColor = heroPrimaryText),
                                            shape = RoundedCornerShape(16.dp)
                                        ) { Text("暂停") }
                                    }
                                    Button(
                                        onClick = { vm.focusEngine.skipBreak() },
                                        colors = ButtonDefaults.buttonColors(containerColor = secondaryActionBg, contentColor = heroPrimaryText),
                                        shape = RoundedCornerShape(16.dp)
                                    ) { Text("跳过休息", color = heroPrimaryText) }
                                }
                                else -> {
                                    if (focusState.isPaused) {
                                        Button(
                                            onClick = { vm.focusEngine.resume() },
                                            colors = ButtonDefaults.buttonColors(containerColor = primaryCtaBg, contentColor = FocusMidnightTop),
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier.testTag("focus_resume_button")
                                        ) { Text("继续", fontWeight = FontWeight.Bold) }
                                    } else {
                                        Button(
                                            onClick = { vm.focusEngine.pause() },
                                            colors = ButtonDefaults.buttonColors(containerColor = secondaryActionBg, contentColor = heroPrimaryText),
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier.testTag("focus_pause_button")
                                        ) { Text("暂停") }
                                    }
                                    val isStakedCountdown = focusState.phase == FocusPhase.COUNTDOWN && focusState.activeStakeBeans > 0
                                    Button(
                                        onClick = {
                                            if (focusState.phase == FocusPhase.FLOW_OVERTIME) {
                                                vm.focusEngine.finishFlowtimeOvertime()
                                            } else if (focusState.phase == FocusPhase.FOCUSING || isStakedCountdown) {
                                                val elapsedSecs = vm.focusEngine.currentElapsedActiveSeconds()
                                                if (prefs.focusCalmAbortEnabled || elapsedSecs >= 60 || focusState.activeStakeBeans > 0) {
                                                    showCalmAbortDialog = true
                                                } else {
                                                    vm.focusEngine.finishEarly()
                                                }
                                            } else {
                                                vm.focusEngine.finishEarly()
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = secondaryActionBg, contentColor = heroPrimaryText),
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier.testTag("focus_finish_button")
                                    ) {
                                        Text(
                                            when {
                                                focusState.phase == FocusPhase.FOCUSING || isStakedCountdown -> "结束"
                                                focusState.phase == FocusPhase.FLOW_OVERTIME -> "结算心流"
                                                canRecordStop -> "结束并记录"
                                                else -> "结束"
                                            },
                                            color = heroPrimaryText
                                        )
                                    }
                                }
                            }
                        }

                        // Flowtime Overtime pill when a Pomodoro / Countdown completes cleanly
                        if (pendingCompletion != null &&
                            !pendingCompletion.isMicroStart &&
                            (pendingCompletion.completedPhase == FocusPhase.FOCUSING ||
                                pendingCompletion.completedPhase == FocusPhase.COUNTDOWN)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFF93E5D8).copy(alpha = 0.22f),
                                modifier = Modifier
                                    .pressScale()
                                    .clip(CircleShape)
                                    .clickable { vm.focusEngine.enterFlowtimeOvertime() }
                                    .testTag("focus_enter_flowtime_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "🌊 继续心流",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF93E5D8)
                                    )
                                }
                            }
                        }

                        // Distraction Note quick pill while focusing (captures stray thoughts without pausing)
                        if (pendingCompletion == null &&
                            (focusState.phase == FocusPhase.FOCUSING ||
                                focusState.phase == FocusPhase.STOPWATCH ||
                                focusState.phase == FocusPhase.COUNTDOWN ||
                                focusState.phase == FocusPhase.FLOW_OVERTIME)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.13f),
                                modifier = Modifier
                                    .pressScale()
                                    .clip(CircleShape)
                                    .clickable { showDistractionDialog = true }
                                    .testTag("focus_distraction_note_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.EditNote,
                                        contentDescription = null,
                                        tint = HeroGoldWarm,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "记杂念",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = 0.90f)
                                    )
                                }
                            }
                        }

                        if (focusState.isBlockingEligible && prefs.appBlockerEnabled && perms.isBlockerPermissionReady) {
                            Text(
                                if (perms.isBlockerDirectJumpReady) {
                                    if (prefs.breakKeepBlockingEnabled) {
                                        "🛡️ 专注强力屏蔽已生效（休息期间继续屏蔽，暂停时放行）"
                                    } else {
                                        "🛡️ 专注强力屏蔽已生效（暂停或休息时自动放行）"
                                    }
                                } else {
                                    "🛡️ 专注提醒屏蔽已生效（开启悬浮窗可直跳返回页）"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = BrandTealDark
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
            if (isBreakPhase) {
                BreakRecoveryCard(
                    breakKeepBlockingEnabled = prefs.breakKeepBlockingEnabled,
                    onToggleBreakKeepBlocking = { enabled ->
                        scope.launch { vm.prefs.setBreakKeepBlockingEnabled(enabled) }
                    },
                    isActiveTab = isActiveTab
                )
            } else if (prefs.focusCompanionEnabled || prefs.focusNoteToSelf.isNotBlank()) {
                if (prefs.focusCompanionEnabled) {
                    FocusLiveDeskCompanionSlot(
                        vm = vm,
                        noteToSelf = prefs.focusNoteToSelf,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    FocusNoteToSelfCard(
                        note = prefs.focusNoteToSelf,
                        onDarkCanvas = false
                    )
                }
            }

            // Daily Focus Goal Card with animated progress bar
            val goalMins = prefs.focusDailyGoalMinutes.coerceAtLeast(10)
            val goalProgress by animateFloatAsState(
                targetValue = (todayMinutes.toFloat() / goalMins.toFloat()).coerceIn(0f, 1f),
                animationSpec = tween(550, easing = FastOutSlowInEasing),
                label = "goal_progress"
            )
            EditorialSurfaceCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TintedIconBadge(icon = Icons.Default.TrackChanges, tint = MaterialTheme.colorScheme.primary, size = 32.dp, iconSize = 17.dp, cornerRadius = 10.dp)
                            Text("今日专注目标", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "$todayMinutes / $goalMins 分钟",
                                style = MonoNumeralStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            )
                            TextButton(
                                onClick = { showGoalExclusionSheet = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(30.dp)
                                    .testTag("focus_goal_exclusion_button")
                            ) {
                                val extraExcludedSubtaskCount = remember(allSubtasks, prefs.focusGoalExcludedTaskIds) {
                                    allSubtasks.count { sub ->
                                        sub.excludeFromFocusGoal &&
                                            com.example.core.FocusGoalFilter.encodeSubtaskFocusId(sub.id) !in prefs.focusGoalExcludedTaskIds
                                    }
                                }
                                val ruleCount = prefs.focusGoalExcludedKeywords.size +
                                    prefs.focusGoalExcludedTaskIds.size +
                                    extraExcludedSubtaskCount
                                Text(
                                    text = if (ruleCount > 0) "排除($ruleCount)" else "排除规则",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                    LinearProgressIndicator(
                        progress = { goalProgress },
                        modifier = Modifier.fillMaxWidth().height(9.dp).clip(CircleShape),
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                    if (todayGoalBreakdown.excludedMinutes > 0 || todayGoalBreakdown.excludedSessionCount > 0) {
                        Text(
                            text = "今日总记录 ${todayGoalBreakdown.totalMinutes} 分钟（含 ${todayGoalBreakdown.excludedMinutes} 分钟不计入今日目标）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Light Scroll (拾光画卷) Visual Focus Accumulation Card
            FocusLightScrollCard(
                sessions = sessions,
                today = today
            )

            AnimatedVisibility(
                visible = selectedTab == 2,
                enter = expandVertically(tween(280, easing = ShichengMotion.EmphasizedDecelerate)) + fadeIn(tween(240)),
                exit = shrinkVertically(tween(200, easing = ShichengMotion.EmphasizedAccelerate)) + fadeOut(tween(160))
            ) {
                EditorialSurfaceCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("常用命名计时器", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = { showAddNamedTimer = true }) { Text("＋ 新增") }
                        }
                        if (namedTimers.isEmpty()) {
                            Text("可保存「泡茶 5 分钟」「冥想 10 分钟」等快捷倒计时", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            namedTimers.forEach { nt ->
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text("${nt.name} · ${nt.durationMinutes} 分钟", modifier = Modifier.weight(1f))
                                    val canStartNamed = focusState.phase == FocusPhase.IDLE
                                    TextButton(
                                        enabled = canStartNamed,
                                        onClick = {
                                            if (focusState.phase != FocusPhase.IDLE) {
                                                vm.showMessage("请先结束当前专注后再启动命名计时器")
                                                return@TextButton
                                            }
                                            val boundId = focusState.boundTaskId
                                            val launchTitle = focusState.boundTaskTitle?.takeIf { it.isNotBlank() } ?: nt.name
                                            vm.requestFocusLaunchWithPrelude(
                                                com.example.ui.PendingFocusPreludeLaunch.TaskLaunch(
                                                    com.example.system.TaskFocusLaunchRequest(
                                                        taskId = boundId,
                                                        taskTitle = launchTitle,
                                                        mode = com.example.system.TaskFocusLaunchMode.COUNTDOWN,
                                                        countdownMinutes = nt.durationMinutes
                                                    )
                                                )
                                            )
                                        }
                                    ) { Text(if (canStartNamed) "启动" else "专注中") }
                                    IconButton(onClick = { scope.launch { vm.repo.deleteNamedTimer(nt.id) } }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "删除", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Animated Last 7 Days Bar Chart
            EditorialSurfaceCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TintedIconBadge(icon = Icons.Default.BarChart, tint = BrandAmber, size = 32.dp, iconSize = 17.dp, cornerRadius = 10.dp)
                        Text("近 7 天专注时长（分钟）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                    val maxMins = (last7DaysData.maxOfOrNull { it.second } ?: 0).coerceAtLeast(30)
                    Row(
                        modifier = Modifier.fillMaxWidth().height(120.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        last7DaysData.forEachIndexed { idx, (label, mins) ->
                            val targetRatio = (mins.toFloat() / maxMins.toFloat()).coerceIn(0.06f, 1f)
                            val animRatio by animateFloatAsState(
                                targetValue = targetRatio,
                                animationSpec = tween(durationMillis = 520 + idx * 55, easing = FastOutSlowInEasing),
                                label = "focus_bar_$idx"
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                Text(
                                    if (mins > 0) "$mins" else "",
                                    style = MonoNumeralStyle.copy(fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                                )
                                Spacer(Modifier.height(3.dp))
                                Box(
                                    modifier = Modifier
                                        .width(20.dp)
                                        .height((74 * animRatio).dp)
                                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                                        .background(
                                            if (mins > 0) Brush.verticalGradient(
                                                listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)
                                            ) else Brush.verticalGradient(
                                                listOf(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.surfaceContainerHigh)
                                            )
                                        )
                                )
                                Spacer(Modifier.height(5.dp))
                                Text(label.takeLast(2), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            }
        }
    }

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
    }

    if (showBindTaskSheet) {
        FocusBindTaskPickerSheet(
            tasks = allTasks,
            subtasksByTask = subtasksByTask,
            currentBoundTaskId = focusState.boundTaskId,
            currentBoundTaskTitle = focusState.boundTaskTitle,
            excludedTaskIds = prefs.focusGoalExcludedTaskIds,
            excludedKeywords = prefs.focusGoalExcludedKeywords,
            onSelectTask = { tid, tTitle ->
                if (tid == null || vm.checkTaskUnlockedOrPrompt(tid, "绑定专注")) {
                    vm.focusEngine.bindTask(tid, tTitle)
                }
            },
            onDismiss = { showBindTaskSheet = false }
        )
    }

    if (showGoalExclusionSheet) {
        FocusGoalExclusionSheet(
            tasks = allTasks,
            subtasks = allSubtasks,
            excludedTaskIds = prefs.focusGoalExcludedTaskIds,
            excludedKeywords = prefs.focusGoalExcludedKeywords,
            onToggleKeyword = { kw -> scope.launch { vm.prefs.toggleFocusGoalExcludedKeyword(kw) } },
            onAddKeyword = { kw ->
                scope.launch { vm.prefs.setFocusGoalExcludedKeywords(prefs.focusGoalExcludedKeywords + kw) }
            },
            onToggleTask = { tid, excluded ->
                vm.toggleFocusGoalExclusion(tid, excluded)
            },
            onDismiss = { showGoalExclusionSheet = false }
        )
    }

    if (showAddNamedTimer) {
        var name by remember { mutableStateOf("") }
        var mins by remember { mutableStateOf("15") }
        AlertDialog(
            onDismissRequest = { showAddNamedTimer = false },
            title = { Text("新增命名计时器") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = mins, onValueChange = { mins = it.filter(Char::isDigit).take(3) }, label = { Text("时长（1-360 分钟）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = name.trim().isNotEmpty() && (mins.toIntOrNull() ?: 0) > 0,
                    onClick = {
                        val m = mins.toIntOrNull() ?: 15
                        showAddNamedTimer = false
                        scope.launch { vm.repo.addNamedTimer(name.trim(), m.coerceIn(1, 360)) }
                    }
                ) { Text("添加") }
            },
            dismissButton = { TextButton(onClick = { showAddNamedTimer = false }) { Text("取消") } }
        )
    }

    if (showManualLogDialog) {
        FocusManualLogDialog(
            tasks = allTasks,
            subtasks = allSubtasks,
            onDismiss = { showManualLogDialog = false },
            onConfirm = { mins, taskId, title, finishedAt ->
                showManualLogDialog = false
                vm.recordManualFocusSession(mins, taskId, title, finishedAt)
            }
        )
    }

    if (showDistractionDialog) {
        FocusDistractionNoteDialog(
            onSaveDistraction = { thought ->
                showDistractionDialog = false
                scope.launch {
                    vm.repo.saveTask(
                        TaskEntity(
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
        val liveFocusState by vm.focusState.collectAsStateWithLifecycle()
        val elapsedSecs = (liveFocusState.totalPhaseSeconds - liveFocusState.displaySeconds)
            .coerceAtLeast(0)
            .coerceAtLeast(vm.focusEngine.currentElapsedActiveSeconds())
        val elapsedMins = elapsedSecs / 60
        val remainingMins = (liveFocusState.displaySeconds + 59) / 60
        val resolvedWoopTaskId = liveFocusState.boundTaskId?.let { bid ->
            FocusGoalFilter.decodeSubtaskId(bid)?.let { sid -> subtasksById[sid]?.taskId } ?: bid
        }
        val boundWoop = resolvedWoopTaskId?.let { taskWoopPlans[it] }.orEmpty()
        FocusCalmAbortDialog(
            elapsedMinutes = elapsedMins,
            remainingMinutes = remainingMins,
            elapsedSeconds = elapsedSecs,
            calmCountdownEnabled = prefs.focusCalmAbortEnabled,
            woopObstaclePlan = boundWoop,
            stakedBeans = liveFocusState.activeStakeBeans,
            isCountdown = liveFocusState.phase == FocusPhase.COUNTDOWN,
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
    if (!isFocusFullscreen && pendingPrelude != null) {
        FocusBreathPreludeOverlay(
            boundTaskTitle = pendingPrelude.displayTitle?.takeIf { it.isNotBlank() } ?: focusState.boundTaskTitle,
            onReadyToStart = { vm.confirmPendingFocusPrelude() },
            onCancel = { vm.cancelPendingFocusPrelude() }
        )
    }

    if (showMicroGoalDialog) {
        FocusMicroGoalDialog(
            initialGoal = focusState.sessionMicroGoal,
            onConfirm = { goal ->
                showMicroGoalDialog = false
                vm.focusEngine.setSessionMicroGoal(goal)
                if (goal.isNotBlank()) vm.showMessage("已设定本轮小目标 🎯")
            },
            onDismiss = { showMicroGoalDialog = false }
        )
    }

    if (showSprintQueueSheet) {
        val sprintCompletedRecords by vm.completedTaskRecords.collectAsStateWithLifecycle()
        val sprintLockedNodeIds = remember(allTasks, allSubtasks, sprintCompletedRecords, prefs.taskPrerequisitesJson, today) {
            val prereqMap = com.example.core.TaskDependencyEngine.parsePrerequisites(prefs.taskPrerequisitesJson)
            if (prereqMap.isEmpty()) {
                emptySet()
            } else {
                val tasksById = allTasks.associateBy { it.id }
                val subtasksById = allSubtasks.associateBy { it.id }
                val completedIdSet = com.example.core.TaskDependencyEngine.extractCompletedRecordIds(sprintCompletedRecords)
                buildSet {
                    allTasks.forEach { t ->
                        if (!t.isNote && t.status == TaskStatus.TODO &&
                            com.example.core.TaskDependencyEngine.blockingPrerequisitesForNode(
                                nodeId = t.id,
                                tasksById = tasksById,
                                subtasksById = subtasksById,
                                prerequisitesMap = prereqMap,
                                completedRecordIds = completedIdSet,
                                today = today
                            ).isNotEmpty()
                        ) {
                            add(t.id)
                        }
                    }
                    allSubtasks.forEach { s ->
                        if (!s.isDone) {
                            val subNodeId = com.example.core.FocusGoalFilter.encodeSubtaskFocusId(s.id)
                            if (com.example.core.TaskDependencyEngine.blockingPrerequisitesForNode(
                                    nodeId = subNodeId,
                                    tasksById = tasksById,
                                    subtasksById = subtasksById,
                                    prerequisitesMap = prereqMap,
                                    completedRecordIds = completedIdSet,
                                    today = today
                                ).isNotEmpty()
                            ) {
                                add(subNodeId)
                            }
                        }
                    }
                }
            }
        }
        FocusSprintQueueSheet(
            candidateTasks = allTasks,
            subtasksByTask = subtasksByTask,
            mitIds = todayMitIdSet,
            lockedNodeIds = sprintLockedNodeIds,
            onStartSprint = { items ->
                val blockedNodeId = vm.findSprintLaunchBlockingNodeId(items)
                if (blockedNodeId != null) {
                    vm.checkTaskUnlockedOrPrompt(blockedNodeId, "开启连跑冲刺")
                } else {
                    showSprintQueueSheet = false
                    vm.requestFocusLaunchWithPrelude(com.example.ui.PendingFocusPreludeLaunch.SprintLaunch(items))
                }
            },
            onDismiss = { showSprintQueueSheet = false }
        )
    }

    if (showStakeSheet) {
        FocusStakeBottomSheet(
            selectedStake = focusState.activeStakeBeans,
            availableBeans = rewardWallet.availablePoints,
            recoveryPoolBeans = prefs.stakeRecoveryPoolBeans,
            onSelectStake = { amt ->
                vm.focusEngine.setSessionStakeBeans(amt)
                vm.showMessage(if (amt > 0) "已押注 $amt 拾光豆" else "已取消勇气押注")
            },
            onDismiss = { showStakeSheet = false }
        )
    }

    if (showFlowtimeSheet) {
        FocusFlowtimeBottomSheet(
            enabled = prefs.focusFlowtimeAutoOvertime,
            onToggle = { next ->
                scope.launch {
                    vm.prefs.setFocusFlowtimeAutoOvertime(next)
                    vm.showMessage(if (next) "已开启心流顺延" else "已关闭心流顺延")
                }
            },
            onDismiss = { showFlowtimeSheet = false }
        )
    }

    if (showGoalPickerSheet) {
        val countdowns by vm.countdowns.collectAsStateWithLifecycle()
        val activeCountdowns = remember(countdowns, today) {
            com.example.core.CountdownEngine.sortCountdowns(countdowns, today)
        }
        val hasLivePinnedGoal = remember(prefs.pinnedGoalCountdownId, activeCountdowns) {
            prefs.pinnedGoalCountdownId > 0L && activeCountdowns.any { it.first.id == prefs.pinnedGoalCountdownId }
        }
        var selectedCountdownId by remember(prefs.pinnedGoalCountdownId, hasLivePinnedGoal) {
            mutableLongStateOf(if (hasLivePinnedGoal) prefs.pinnedGoalCountdownId else -1L)
        }
        var linkTagInput by remember(prefs.pinnedGoalLinkTag) {
            mutableStateOf(prefs.pinnedGoalLinkTag)
        }
        ModalBottomSheet(
            onDismissRequest = { showGoalPickerSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 6.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "切换目标牵引",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (hasLivePinnedGoal) {
                        TextButton(
                            onClick = {
                                showGoalPickerSheet = false
                                scope.launch {
                                    vm.prefs.setPinnedGoalCountdown(-1L, "")
                                    vm.showMessage("已取消顶部目标牵引")
                                }
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.testTag("focus_goal_picker_clear")
                        ) {
                            Text("取消牵引")
                        }
                    }
                }

                OutlinedTextField(
                    value = linkTagInput,
                    onValueChange = { linkTagInput = it },
                    label = { Text("关联标签筛选（可选，如 考研/论文）") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("focus_goal_picker_tag_input")
                )

                if (activeCountdowns.isEmpty()) {
                    Text(
                        text = "暂无可用的倒计时目标，请先在「倒计时」页新建目标。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        activeCountdowns.forEach { (cd, eval) ->
                            val isSelected = cd.id == selectedCountdownId
                            val daysLeft = eval.daysRemaining
                            val daysLabel = when {
                                daysLeft > 0 -> "还剩 ${daysLeft} 天"
                                daysLeft == 0 -> "就是今天"
                                else -> "已过 ${-daysLeft} 天"
                            }
                            val dateSummary = if (eval.lunarLabel != null) {
                                "${eval.lunarLabel} (${eval.nextSolarDate.toIsoString()})"
                            } else {
                                eval.nextSolarDate.toIsoString()
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { selectedCountdownId = cd.id }
                                    .testTag("focus_goal_picker_item_${cd.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(cd.icon.ifBlank { "🎯" }, style = MaterialTheme.typography.titleMedium)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cd.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "$dateSummary · $daysLabel",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "已选中",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        showGoalPickerSheet = false
                        if (selectedCountdownId > 0L) {
                            scope.launch {
                                vm.prefs.setPinnedGoalCountdown(selectedCountdownId, linkTagInput.trim().trimStart('#').trim())
                                val name = activeCountdowns.firstOrNull { it.first.id == selectedCountdownId }?.first?.name ?: "目标"
                                vm.showMessage("已切换目标牵引：$name 🎯")
                            }
                        }
                    },
                    enabled = selectedCountdownId > 0L && activeCountdowns.any { it.first.id == selectedCountdownId },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("focus_goal_picker_confirm")
                ) {
                    Text("应用该目标牵引")
                }
            }
        }
    }

    if (showQuickPomoDurationDialog) {
        var customInput by remember(prefs.focusPomodoroMinutes) {
            mutableStateOf(prefs.focusPomodoroMinutes.toString())
        }
        ModalBottomSheet(
            onDismissRequest = { showQuickPomoDurationDialog = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "快捷切换番茄时长",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(15, 20, 25, 30, 35, 45, 60, 90).forEach { mins ->
                        val selected = prefs.focusPomodoroMinutes == mins
                        FilterChip(
                            selected = selected,
                            onClick = {
                                showQuickPomoDurationDialog = false
                                scope.launch {
                                    vm.prefs.updateFocusConfig(pomodoro = mins)
                                    vm.showMessage("番茄时长已切换为 $mins 分钟")
                                }
                            },
                            label = { Text("${mins} 分钟") },
                            border = null,
                            colors = shichengTonalFilterChipColors(),
                            modifier = Modifier.testTag("focus_quick_pomo_$mins")
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = customInput,
                        onValueChange = { raw -> customInput = raw.filter { it.isDigit() }.take(3) },
                        label = { Text("自定义分钟（${FocusDurationRules.POMODORO_MIN}-${FocusDurationRules.POMODORO_MAX}）") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f).testTag("focus_quick_pomo_custom_input")
                    )
                    Button(
                        onClick = {
                            val parsed = customInput.toIntOrNull()
                            if (parsed == null || parsed !in FocusDurationRules.POMODORO_MIN..FocusDurationRules.POMODORO_MAX) {
                                vm.showMessage("请输入 ${FocusDurationRules.POMODORO_MIN} 至 ${FocusDurationRules.POMODORO_MAX} 之间的分钟数")
                                return@Button
                            }
                            showQuickPomoDurationDialog = false
                            scope.launch {
                                vm.prefs.updateFocusConfig(pomodoro = parsed)
                                vm.showMessage("番茄时长已切换为 $parsed 分钟")
                            }
                        },
                        modifier = Modifier.testTag("focus_quick_pomo_custom_apply")
                    ) { Text("应用") }
                }
            }
        }
    }

    if (showQuickCountdownDurationDialog) {
        var customInput by remember(customCountdownMins) {
            mutableStateOf(customCountdownMins.toString())
        }
        ModalBottomSheet(
            onDismissRequest = { showQuickCountdownDurationDialog = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "快捷切换倒计时时长",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(5, 10, 15, 20, 25, 30, 45, 60, 90).forEach { mins ->
                        val selected = customCountdownMins == mins
                        FilterChip(
                            selected = selected,
                            onClick = {
                                showQuickCountdownDurationDialog = false
                                scope.launch { vm.prefs.setFocusCountdownMinutes(mins) }
                                vm.showMessage("倒计时时长已切换为 $mins 分钟")
                            },
                            label = { Text("${mins} 分钟") },
                            border = null,
                            colors = shichengTonalFilterChipColors(),
                            modifier = Modifier.testTag("focus_quick_countdown_$mins")
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = customInput,
                        onValueChange = { raw -> customInput = raw.filter { it.isDigit() }.take(3) },
                        label = { Text("自定义分钟（1-360）") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f).testTag("focus_quick_countdown_custom_input")
                    )
                    Button(
                        onClick = {
                            val parsed = customInput.toIntOrNull()
                            if (parsed == null || parsed !in 1..360) {
                                vm.showMessage("请输入 1 至 360 之间的分钟数")
                                return@Button
                            }
                            showQuickCountdownDurationDialog = false
                            scope.launch { vm.prefs.setFocusCountdownMinutes(parsed) }
                            vm.showMessage("倒计时时长已切换为 $parsed 分钟")
                        },
                        modifier = Modifier.testTag("focus_quick_countdown_custom_apply")
                    ) { Text("应用") }
                }
            }
        }
    }
}

@Composable
private fun FocusLiveDialSection(
    vm: ShichengViewModel,
    selectedTab: Int,
    customCountdownMins: Int,
    dialAccentStart: Color,
    dialAccentEnd: Color,
    dialTrackColor: Color,
    heroPrimaryText: Color,
    onClickQuickPomoDuration: () -> Unit,
    onClickQuickCountdownDuration: () -> Unit
) {
    val focusState by vm.focusState.collectAsStateWithLifecycle()
    val pendingCompletion = focusState.pendingCompletion
    val isActivelyRunning = focusState.phase != FocusPhase.IDLE && !focusState.isPaused
    val dialProgress = remember(focusState, selectedTab) {
        when {
            pendingCompletion != null -> 1f
            focusState.phase == FocusPhase.IDLE -> 1f
            focusState.phase == FocusPhase.STOPWATCH || focusState.phase == FocusPhase.FLOW_OVERTIME ->
                ((focusState.displaySeconds % 60) / 60f).coerceIn(0.02f, 1f)
            else -> {
                val tot = focusState.totalPhaseSeconds.coerceAtLeast(1)
                (focusState.displaySeconds.toFloat() / tot.toFloat()).coerceIn(0f, 1f)
            }
        }
    }

    FocusBreathingDial(
        progress = dialProgress,
        isRunning = isActivelyRunning,
        accentStart = dialAccentStart,
        accentEnd = dialAccentEnd,
        trackColor = dialTrackColor,
        dimmed = false,
        modifier = Modifier.size(226.dp)
    ) {
        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = { ShichengMotion.sharedAxisX(forward = targetState > initialState, slideFraction = 0.22f) },
            label = "focus_dial_mode"
        ) { tab ->
            val tabDialText = if (focusState.phase == FocusPhase.IDLE && tab == 2) String.format("%02d:00", customCountdownMins)
            else if (focusState.phase == FocusPhase.IDLE && tab == 1) "00:00"
            else focusState.formattedTime()
            val isIdlePomodoro = focusState.phase == FocusPhase.IDLE && tab == 0 && pendingCompletion == null
            val isIdleCountdown = focusState.phase == FocusPhase.IDLE && tab == 2 && pendingCompletion == null
            val canQuickEditDuration = isIdlePomodoro || isIdleCountdown
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .then(
                        if (canQuickEditDuration) {
                            Modifier
                                .clickable {
                                    if (isIdlePomodoro) onClickQuickPomoDuration()
                                    else onClickQuickCountdownDuration()
                                }
                                .testTag(if (isIdlePomodoro) "focus_dial_quick_duration_btn" else "focus_dial_quick_countdown_btn")
                        } else Modifier
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = tabDialText,
                    style = MonoNumeralStyle.copy(
                        fontSize = 44.sp,
                        lineHeight = 50.sp,
                        fontWeight = FontWeight.Bold,
                        color = heroPrimaryText
                    )
                )
                if (pendingCompletion != null) {
                    val completedHint = when {
                        pendingCompletion.isMicroStart -> "最难的起步已完成 · 趁热续跑吗？"
                        pendingCompletion.completedPhase == FocusPhase.FOCUSING -> "已振动提醒 · 已记录本次专注"
                        pendingCompletion.completedPhase == FocusPhase.FLOW_OVERTIME -> "已合并心流时长 · 建议按比例休息"
                        pendingCompletion.completedPhase == FocusPhase.SHORT_BREAK || pendingCompletion.completedPhase == FocusPhase.LONG_BREAK -> "已振动提醒 · 准备下一轮"
                        pendingCompletion.completedPhase == FocusPhase.COUNTDOWN -> "已振动提醒 · 倒计时结束"
                        else -> "已振动提醒"
                    }
                    Text(
                        completedHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = dialAccentEnd
                    )
                } else if (focusState.phase == FocusPhase.FLOW_OVERTIME) {
                    Text(
                        "静音正计时 · 随时结束并按比例休息",
                        style = MaterialTheme.typography.labelSmall,
                        color = dialAccentEnd
                    )
                } else if (focusState.sessionPomodoros > 0) {
                    Text(
                        "本轮已完成 ${focusState.sessionPomodoros} 番茄",
                        style = MaterialTheme.typography.labelSmall,
                        color = dialAccentEnd
                    )
                }
            }
        }
    }
}

@Composable
private fun FocusLiveDeskCompanionSlot(
    vm: ShichengViewModel,
    noteToSelf: String,
    modifier: Modifier = Modifier
) {
    val liveFocusState by vm.focusState.collectAsStateWithLifecycle()
    FocusDeskCompanionBanner(
        focusState = liveFocusState,
        noteToSelf = noteToSelf,
        onDarkCanvas = false,
        modifier = modifier
    )
}

