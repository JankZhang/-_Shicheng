package com.example.system

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.ShichengApp
import com.example.core.DeepLinkRouter
import com.example.data.local.FocusSessionEntity
import com.example.data.local.PreferencesRepository
import com.example.data.repository.ShichengRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

enum class FocusPhase(val label: String) {
    IDLE("准备就绪"),
    FOCUSING("专注中"),
    SHORT_BREAK("短休息"),
    LONG_BREAK("长休息"),
    STOPWATCH("正计时"),
    COUNTDOWN("倒计时"),
    FLOW_OVERTIME("心流顺延")
}

enum class TaskFocusLaunchMode {
    POMODORO,
    STOPWATCH,
    COUNTDOWN,
    MICRO_5_MIN
}

data class TaskFocusLaunchRequest(
    val taskId: Long? = null,
    val taskTitle: String,
    val mode: TaskFocusLaunchMode,
    val countdownMinutes: Int = 25,
    val enableWhiteNoise: Boolean = false
)

data class SprintQueueItem(
    val taskId: Long,
    val taskTitle: String
)

data class FocusPhaseCompletion(
    val completedPhase: FocusPhase,
    val suggestedNextPhase: FocusPhase?,
    val suggestedNextDurationSeconds: Int,
    val isMicroStart: Boolean = false,
    val hasNextSprintTask: Boolean = false,
    val nextSprintTaskTitle: String? = null,
    val completedAtMillis: Long = System.currentTimeMillis(),
    val lastCompletedEffectiveSeconds: Int = 0
)

data class FocusUiState(
    val phase: FocusPhase = FocusPhase.IDLE,
    val isPaused: Boolean = false,
    val displaySeconds: Int = 25 * 60,
    val totalPhaseSeconds: Int = 25 * 60,
    val sessionPomodoros: Int = 0,
    val boundTaskId: Long? = null,
    val boundTaskTitle: String? = null,
    val isMicroStart: Boolean = false,
    val sessionMicroGoal: String = "",
    val sprintQueue: List<SprintQueueItem> = emptyList(),
    val sprintIndex: Int = 0,
    val isWhiteNoisePlaying: Boolean = false,
    val soundTrack: FocusSoundTrack = FocusSoundTrack.PIANO_NIGHT,
    val soundVolume: Float = 0.72f,
    val secondarySoundTrack: FocusSoundTrack? = null,
    val secondarySoundVolume: Float = 0.45f,
    val continueSoundOutsideFullscreen: Boolean = false,
    val breakKeepBlocking: Boolean = false,
    val activeStakeBeans: Int = 0,
    val lastStakeOutcomeMessage: String? = null,
    val pendingCompletion: FocusPhaseCompletion? = null,
    val flowBaseSeconds: Int = 0
) {
    val isInSprintQueue: Boolean
        get() = sprintQueue.size >= 2 && sprintIndex in sprintQueue.indices

    val hasNextSprintItem: Boolean
        get() = isInSprintQueue && (sprintIndex + 1) < sprintQueue.size

    val nextSprintItem: SprintQueueItem?
        get() = if (hasNextSprintItem) sprintQueue[sprintIndex + 1] else null

    /**
     * Beans actively staked by an in-progress Pomodoro or Countdown (before completion settlement),
     * held from the spendable wallet so they cannot be double-spent mid-session.
     */
    val activeHeldStakeBeans: Int
        get() = if (
            pendingCompletion == null &&
            activeStakeBeans > 0 &&
            (phase == FocusPhase.FOCUSING || phase == FocusPhase.COUNTDOWN)
        ) activeStakeBeans else 0

    /**
     * App blocking is active while Focusing / Stopwatch / Countdown / Flowtime Overtime, and optionally during
     * ShortBreak / LongBreak when user explicitly enables breakKeepBlocking to prevent short-video drift.
     */
    val isBlockingEligible: Boolean
        get() = !isPaused && pendingCompletion == null && (
            phase == FocusPhase.FOCUSING ||
                phase == FocusPhase.STOPWATCH ||
                phase == FocusPhase.COUNTDOWN ||
                phase == FocusPhase.FLOW_OVERTIME ||
                (breakKeepBlocking && (phase == FocusPhase.SHORT_BREAK || phase == FocusPhase.LONG_BREAK))
            )

    fun formattedTime(): String {
        val s = displaySeconds.coerceAtLeast(0)
        val hrs = s / 3600
        val mins = (s % 3600) / 60
        val secs = s % 60
        val body = if (hrs > 0) String.format("%d:%02d:%02d", hrs, mins, secs)
        else String.format("%02d:%02d", mins, secs)
        return if (phase == FocusPhase.FLOW_OVERTIME && pendingCompletion == null) "+$body" else body
    }
}

/**
 * Real-clock (SystemClock.elapsedRealtime + wall-clock snapshot persistence) Focus Engine:
 * - Accurate across 60Hz–144Hz (iQOO Z10 Turbo), never frame-count based.
 * - Persists active/paused runtime progress across process kills ("清后台") and reboots.
 * - Coordinates persistent UsageStats foreground blocker monitor off the Main thread.
 */
class FocusEngine(
    private val context: Context,
    private val repository: ShichengRepository,
    private val prefs: PreferencesRepository,
    private val onWidgetTick: () -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val runtimePrefs = context.getSharedPreferences(RUNTIME_PREFS_NAME, Context.MODE_PRIVATE)
    private val soundPrefs = context.getSharedPreferences(SOUND_PREFS_NAME, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(
        FocusUiState(
            soundTrack = loadSavedSoundTrack(),
            soundVolume = loadSavedSoundVolume(),
            continueSoundOutsideFullscreen = loadSavedContinueOutside()
        )
    )
    val state: StateFlow<FocusUiState> = _state.asStateFlow()

    private var tickJob: Job? = null
    private var blockerMonitorJob: Job? = null
    private var secondaryVolumeSaveJob: Job? = null

    private var phaseStartedWallMs: Long = 0L
    private var accumulatedActiveMs: Long = 0L
    private var lastResumeElapsedMs: Long = 0L
    private var lastResumeWallMs: Long = 0L
    private var targetDurationMs: Long = 25 * 60_000L
    private var lastCompletedSessionEntity: FocusSessionEntity? = null
    private var flowBaseSessionDeferred: kotlinx.coroutines.CompletableDeferred<FocusSessionEntity?>? = null
    private var restoredFlowBaseSessionId: Long = 0L
    private val sessionGeneration = java.util.concurrent.atomic.AtomicLong(0L)
    private var phaseCompleting: Boolean = false

    @Volatile
    private var cachedBlockerEnabled: Boolean = false
    @Volatile
    private var cachedPomodoroMinutes: Int = 25

    @Volatile
    private var cachedAutoDndEnabled: Boolean = false

    @Volatile
    private var cachedFlowtimeAutoOvertime: Boolean = false

    @Volatile
    private var cachedEffectiveWhitelist: Set<String> = FocusBlockerAccessibilityService.DEFAULT_SYSTEM_WHITELIST

    private val soundscape = FocusSoundscapeEngine()
    private val secondarySoundscape = FocusSoundscapeEngine()

    private val audioManager: AudioManager? by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    private var audioFocusRequest: AudioFocusRequest? = null
    private var hasAudioFocus: Boolean = false
    private var pausedByTransientAudioFocus: Boolean = false
    private var noisyReceiverRegistered: Boolean = false

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                scope.launch {
                    if (_state.value.isWhiteNoisePlaying || pausedByTransientAudioFocus) {
                        stopWhiteNoiseInternal()
                    }
                }
            }
        }
    }

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        scope.launch {
            when (focusChange) {
                AudioManager.AUDIOFOCUS_LOSS -> {
                    pausedByTransientAudioFocus = false
                    stopWhiteNoiseInternal()
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    if (_state.value.isWhiteNoisePlaying) {
                        pausedByTransientAudioFocus = true
                        soundscape.stop()
                        secondarySoundscape.stop()
                    }
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                    soundscape.setDuckFactor(0.25f)
                    secondarySoundscape.setDuckFactor(0.25f)
                }
                AudioManager.AUDIOFOCUS_GAIN -> {
                    soundscape.setDuckFactor(1f)
                    secondarySoundscape.setDuckFactor(1f)
                    if (pausedByTransientAudioFocus && _state.value.isWhiteNoisePlaying) {
                        pausedByTransientAudioFocus = false
                        val cur = _state.value
                        val restarted = soundscape.start(cur.soundTrack)
                        if (restarted) {
                            cur.secondarySoundTrack?.takeIf { it != cur.soundTrack }?.let { sec ->
                                secondarySoundscape.setVolume(cur.secondarySoundVolume)
                                secondarySoundscape.start(sec)
                            }
                        } else {
                            stopWhiteNoiseInternal()
                        }
                    }
                }
            }
        }
    }

    private fun acquireSoundAudioFocusAndNoisyReceiver(): Boolean {
        val am = audioManager
        if (am != null && !hasAudioFocus) {
            val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attrs)
                    .setAcceptsDelayedFocusGain(false)
                    .setOnAudioFocusChangeListener(audioFocusChangeListener)
                    .build()
                audioFocusRequest = req
                am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    audioFocusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
            hasAudioFocus = granted
            if (!granted) return false
        }
        soundscape.setDuckFactor(1f)
        secondarySoundscape.setDuckFactor(1f)
        pausedByTransientAudioFocus = false
        if (!noisyReceiverRegistered) {
            val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            runCatching {
                ContextCompat.registerReceiver(
                    context,
                    becomingNoisyReceiver,
                    filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
                noisyReceiverRegistered = true
            }
        }
        return true
    }

    private fun releaseSoundAudioFocusAndNoisyReceiver() {
        pausedByTransientAudioFocus = false
        soundscape.setDuckFactor(1f)
        secondarySoundscape.setDuckFactor(1f)
        if (noisyReceiverRegistered) {
            runCatching { context.unregisterReceiver(becomingNoisyReceiver) }
            noisyReceiverRegistered = false
        }
        if (hasAudioFocus) {
            val am = audioManager
            if (am != null) {
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                    } else {
                        @Suppress("DEPRECATION")
                        am.abandonAudioFocus(audioFocusChangeListener)
                    }
                }
            }
            hasAudioFocus = false
            audioFocusRequest = null
        }
    }

    private fun stopWhiteNoiseInternal() {
        soundscape.stop()
        secondarySoundscape.stop()
        releaseSoundAudioFocusAndNoisyReceiver()
        if (_state.value.isWhiteNoisePlaying) {
            _state.value = _state.value.copy(isWhiteNoisePlaying = false)
        }
    }

    private data class FocusEnginePrefSlice(
        val appBlockerEnabled: Boolean,
        val focusAutoDndEnabled: Boolean,
        val focusFlowtimeAutoOvertime: Boolean,
        val blockerWhitelistInitialized: Boolean,
        val blockerWhitelist: Set<String>,
        val focusSecondarySoundTrack: String,
        val focusSecondarySoundVolume: Float,
        val breakKeepBlockingEnabled: Boolean,
        val focusPomodoroMinutes: Int
    )

    init {
        soundscape.setVolume(loadSavedSoundVolume())
        // Restore any in-progress or paused focus session synchronously before preferencesFlow collects
        restoreRuntimeSnapshot()

        scope.launch {
            prefs.preferencesFlow
                .map { p ->
                    FocusEnginePrefSlice(
                        appBlockerEnabled = p.appBlockerEnabled,
                        focusAutoDndEnabled = p.focusAutoDndEnabled,
                        focusFlowtimeAutoOvertime = p.focusFlowtimeAutoOvertime,
                        blockerWhitelistInitialized = p.blockerWhitelistInitialized,
                        blockerWhitelist = p.blockerWhitelist,
                        focusSecondarySoundTrack = p.focusSecondarySoundTrack,
                        focusSecondarySoundVolume = p.focusSecondarySoundVolume,
                        breakKeepBlockingEnabled = p.breakKeepBlockingEnabled,
                        focusPomodoroMinutes = p.focusPomodoroMinutes
                    )
                }
                .distinctUntilChanged()
                .collect { p ->
                    cachedBlockerEnabled = p.appBlockerEnabled
                    cachedPomodoroMinutes = p.focusPomodoroMinutes.coerceAtLeast(1)
                    cachedAutoDndEnabled = p.focusAutoDndEnabled
                    cachedFlowtimeAutoOvertime = p.focusFlowtimeAutoOvertime
                    cachedEffectiveWhitelist = if (p.blockerWhitelistInitialized) {
                        p.blockerWhitelist
                    } else {
                        FocusBlockerAccessibilityService.DEFAULT_SYSTEM_WHITELIST
                    }
                    val rawSecTrack = FocusSoundTrack.entries.firstOrNull { it.name == p.focusSecondarySoundTrack }
                    val secTrack = rawSecTrack?.takeIf { it != _state.value.soundTrack }
                    if (rawSecTrack != null && secTrack == null) {
                        secondarySoundscape.stop()
                    }
                    secondarySoundscape.setVolume(p.focusSecondarySoundVolume)
                    val base = _state.value.copy(
                        breakKeepBlocking = p.breakKeepBlockingEnabled,
                        secondarySoundTrack = secTrack,
                        secondarySoundVolume = p.focusSecondarySoundVolume
                    )
                    _state.value = if (base.phase == FocusPhase.IDLE) {
                        base.copy(
                            displaySeconds = p.focusPomodoroMinutes * 60,
                            totalPhaseSeconds = p.focusPomodoroMinutes * 60
                        )
                    } else {
                        base
                    }
                    syncBlockerMonitor()
                }
        }
    }

    fun currentChronometerBaseElapsedMs(): Long {
        val cur = _state.value
        if (cur.phase == FocusPhase.IDLE || cur.isPaused || cur.pendingCompletion != null) return 0L
        val nowElapsed = SystemClock.elapsedRealtime()
        val elapsedMs = accumulatedActiveMs + (nowElapsed - lastResumeElapsedMs).coerceAtLeast(0L)
        return if (cur.phase == FocusPhase.STOPWATCH || cur.phase == FocusPhase.FLOW_OVERTIME) {
            nowElapsed - elapsedMs
        } else {
            val remMs = (targetDurationMs - elapsedMs).coerceAtLeast(0L)
            nowElapsed + remMs
        }
    }

    private fun sanitizeBoundTaskId(taskId: Long?): Long? =
        taskId?.takeIf { it > 0L || com.example.core.FocusGoalFilter.isEncodedSubtaskFocusId(it) }

    fun bindTask(taskId: Long?, taskTitle: String?) {
        _state.value = _state.value.copy(
            boundTaskId = sanitizeBoundTaskId(taskId),
            boundTaskTitle = taskTitle?.takeIf { it.isNotBlank() }
        )
        if (_state.value.phase != FocusPhase.IDLE) {
            persistRuntimeSnapshot()
            updateServiceNotification()
        }
        onWidgetTick()
    }

    fun setSessionMicroGoal(goal: String) {
        val clean = goal.trim().take(60)
        _state.value = _state.value.copy(sessionMicroGoal = clean)
        if (_state.value.phase != FocusPhase.IDLE) {
            persistRuntimeSnapshot()
        }
    }

    fun setSessionStakeBeans(amount: Int) {
        if (_state.value.phase != FocusPhase.IDLE) return
        _state.value = _state.value.copy(activeStakeBeans = amount.coerceIn(0, 50))
    }

    fun clearStakeOutcomeMessage() {
        _state.value = _state.value.copy(lastStakeOutcomeMessage = null)
    }

    fun startSprintQueue(items: List<SprintQueueItem>) {
        if (items.isEmpty()) return
        val first = items.first()
        _state.value = _state.value.copy(
            sprintQueue = items,
            sprintIndex = 0,
            sessionMicroGoal = ""
        )
        startPomodoro(taskId = first.taskId, taskTitle = first.taskTitle, clearSprintQueue = false)
    }

    data class ResolvedFocusBinding(
        val taskId: Long?,
        val taskTitle: String?,
        val blockedMessage: String? = null,
        val unboundNotice: String? = null
    )

    /**
     * Validates a currently bound task or subtask before starting or continuing a focus session.
     * - Completed, archived, trashed, note-converted, or deleted bindings degrade cleanly to free focus.
     * - Active tasks blocked by unfinished prerequisites either return [ResolvedFocusBinding.blockedMessage]
     *   (for explicit launch gates) or degrade to free focus when [fallbackToFreeOnLocked] is true.
     */
    suspend fun resolveRunnableBoundTask(
        boundTaskId: Long?,
        boundTaskTitle: String?,
        fallbackToFreeOnLocked: Boolean = false
    ): ResolvedFocusBinding {
        val tid = sanitizeBoundTaskId(boundTaskId) ?: return ResolvedFocusBinding(null, null)
        val subId = com.example.core.FocusGoalFilter.decodeSubtaskId(tid)
        val activeTitle: String? = withContext(Dispatchers.IO) {
            if (subId != null) {
                val sub = repository.getSubtaskById(subId) ?: return@withContext null
                if (sub.isDone) return@withContext null
                val parent = repository.getTaskById(sub.taskId) ?: return@withContext null
                if (parent.isNote || (parent.status != com.example.data.local.TaskStatus.TODO && parent.status != com.example.data.local.TaskStatus.DONE)) return@withContext null
                "${parent.title} · ${sub.title}"
            } else {
                val task = repository.getTaskById(tid) ?: return@withContext null
                if (task.isNote || task.status != com.example.data.local.TaskStatus.TODO) return@withContext null
                task.title
            }
        }
        if (activeTitle == null) {
            return ResolvedFocusBinding(
                taskId = null,
                taskTitle = null,
                unboundNotice = "原绑定任务已完成或失效，已自动切为自由专注"
            )
        }
        val lockMsg = withContext(Dispatchers.IO) {
            repository.getBlockingPrerequisitesMessage(tid)
        }
        if (lockMsg != null) {
            return if (fallbackToFreeOnLocked) {
                ResolvedFocusBinding(
                    taskId = null,
                    taskTitle = null,
                    unboundNotice = "原绑定任务受前置依赖锁定，已自动切为自由专注"
                )
            } else {
                ResolvedFocusBinding(
                    taskId = tid,
                    taskTitle = activeTitle,
                    blockedMessage = lockMsg
                )
            }
        }
        return ResolvedFocusBinding(
            taskId = tid,
            taskTitle = boundTaskTitle?.takeIf { it.isNotBlank() } ?: activeTitle
        )
    }

    private suspend fun isSprintItemRunnable(item: SprintQueueItem): Boolean {
        val tid = item.taskId ?: return true
        val subId = com.example.core.FocusGoalFilter.decodeSubtaskId(tid)
        if (subId != null) {
            val sub = repository.getSubtaskById(subId) ?: return false
            if (sub.isDone) return false
            val parent = repository.getTaskById(sub.taskId) ?: return false
            if (parent.isNote || (parent.status != com.example.data.local.TaskStatus.TODO && parent.status != com.example.data.local.TaskStatus.DONE)) return false
        } else {
            val task = repository.getTaskById(tid) ?: return false
            if (task.isNote || task.status != com.example.data.local.TaskStatus.TODO) return false
        }
        return repository.getBlockingPrerequisitesMessage(tid) == null
    }

    private suspend fun findNextRunnableSprintItem(
        queue: List<SprintQueueItem>,
        startIndex: Int
    ): Triple<Int, SprintQueueItem, Int>? {
        var skipped = 0
        for (idx in startIndex until queue.size) {
            val candidate = queue[idx]
            if (isSprintItemRunnable(candidate)) {
                return Triple(idx, candidate, skipped)
            }
            skipped++
        }
        return null
    }

    private fun showSprintToast(message: String) {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            android.widget.Toast.makeText(context.applicationContext, message, android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    fun advanceSprintToNext(
        expectedCompletedAtMillis: Long? = null,
        onCompleted: (() -> Unit)? = null
    ) {
        val cur = _state.value
        val pending = cur.pendingCompletion ?: return
        if (phaseCompleting) return
        if (expectedCompletedAtMillis != null && pending.completedAtMillis != expectedCompletedAtMillis) return
        cancelCompletionAlert()
        scope.launch {
            advanceSprintToNextAndWait(expectedCompletedAtMillis)
            onCompleted?.invoke()
        }
    }

    suspend fun advanceSprintToNextAndWait(expectedCompletedAtMillis: Long? = null) {
        val snapshot = withContext(Dispatchers.Main.immediate) {
            val cur = _state.value
            val pending = cur.pendingCompletion ?: return@withContext null
            if (phaseCompleting) return@withContext null
            if (expectedCompletedAtMillis != null && pending.completedAtMillis != expectedCompletedAtMillis) return@withContext null
            cancelCompletionAlert()
            val gen = sessionGeneration.incrementAndGet()
            cur to gen
        } ?: return

        val (cur, gen) = snapshot
        if (cur.nextSprintItem == null) {
            withContext(Dispatchers.Main.immediate) {
                if (sessionGeneration.get() == gen) {
                    clearSprintQueue()
                    stopAndReset(recordAsCompleted = false)
                }
            }
            return
        }
        val nextRunnable = withContext(Dispatchers.IO) {
            findNextRunnableSprintItem(cur.sprintQueue, cur.sprintIndex + 1)
        }
        val p = prefs.getSnapshot()
        withContext(Dispatchers.Main.immediate) {
            if (sessionGeneration.get() != gen) return@withContext
            if (nextRunnable == null) {
                clearSprintQueue()
                stopAndReset(recordAsCompleted = false)
                showSprintToast("剩余连跑任务均已完成、归档或受前置任务锁定，已结束连跑")
                return@withContext
            }
            val (nextIdx, nextItem, skipped) = nextRunnable
            _state.value = _state.value.copy(
                sprintIndex = nextIdx,
                sessionMicroGoal = "",
                pendingCompletion = null
            )
            startTimedPhase(
                phase = FocusPhase.FOCUSING,
                durationSeconds = p.focusPomodoroMinutes * 60,
                taskId = nextItem.taskId,
                taskTitle = nextItem.taskTitle,
                resetSessionCount = false,
                clearSprintQueue = false
            )
            if (skipped > 0) {
                showSprintToast("已自动跳过 $skipped 项不可用或被前置锁定的连跑任务")
            }
        }
    }

    fun clearSprintQueue() {
        val cur = _state.value
        _state.value = cur.copy(
            sprintQueue = emptyList(),
            sprintIndex = 0,
            pendingCompletion = cur.pendingCompletion?.copy(
                hasNextSprintTask = false,
                nextSprintTaskTitle = null
            )
        )
        if (_state.value.phase != FocusPhase.IDLE) {
            persistRuntimeSnapshot()
        }
    }

    private suspend fun resolveAffordableStakeBeans(
        requestedStake: Int,
        pref: com.example.data.local.AppPreferences
    ): Pair<Int, String?> {
        if (requestedStake <= 0) return 0 to null
        val available = repository.computeAvailableRewardBeans(pref, activeHeldStakeBeans = 0)
        if (available >= requestedStake) return requestedStake to null
        val adjusted = available.coerceIn(0, requestedStake)
        val notice = if (adjusted <= 0) {
            "当前可用拾光豆不足，已自动取消本轮押注"
        } else {
            "当前可用拾光豆仅剩 $adjusted 颗，已将本轮押注自动调整为 $adjusted 颗"
        }
        return adjusted to notice
    }

    fun startPomodoro(
        taskId: Long? = _state.value.boundTaskId,
        taskTitle: String? = _state.value.boundTaskTitle,
        onStarted: (() -> Unit)? = null,
        clearSprintQueue: Boolean = true
    ) {
        val startGen = sessionGeneration.incrementAndGet()
        val requestedStake = _state.value.activeStakeBeans
        scope.launch {
            val p = prefs.getSnapshot()
            val (effectiveStake, stakeNotice) = resolveAffordableStakeBeans(requestedStake, p)
            if (sessionGeneration.get() != startGen) return@launch
            startTimedPhase(
                phase = FocusPhase.FOCUSING,
                durationSeconds = p.focusPomodoroMinutes * 60,
                taskId = taskId,
                taskTitle = taskTitle,
                resetSessionCount = _state.value.phase == FocusPhase.IDLE,
                overrideStakeBeans = effectiveStake,
                clearSprintQueue = clearSprintQueue
            )
            stakeNotice?.let { showSprintToast(it) }
            onStarted?.invoke()
        }
    }

    suspend fun startPomodoroAndWait(
        taskId: Long? = _state.value.boundTaskId,
        taskTitle: String? = _state.value.boundTaskTitle
    ) {
        val (startGen, requestedStake) = withContext(Dispatchers.Main.immediate) {
            sessionGeneration.incrementAndGet() to _state.value.activeStakeBeans
        }
        val p = prefs.getSnapshot()
        val (effectiveStake, stakeNotice) = resolveAffordableStakeBeans(requestedStake, p)
        withContext(Dispatchers.Main.immediate) {
            if (sessionGeneration.get() != startGen) return@withContext
            startTimedPhase(
                phase = FocusPhase.FOCUSING,
                durationSeconds = p.focusPomodoroMinutes * 60,
                taskId = taskId,
                taskTitle = taskTitle,
                resetSessionCount = _state.value.phase == FocusPhase.IDLE,
                overrideStakeBeans = effectiveStake
            )
            stakeNotice?.let { showSprintToast(it) }
        }
    }

    fun startStopwatch(
        taskId: Long? = _state.value.boundTaskId,
        taskTitle: String? = _state.value.boundTaskTitle
    ) {
        sessionGeneration.incrementAndGet()
        phaseCompleting = false
        cancelCompletionAlert()
        val nowWall = System.currentTimeMillis()
        phaseStartedWallMs = nowWall
        accumulatedActiveMs = 0L
        lastResumeElapsedMs = SystemClock.elapsedRealtime()
        lastResumeWallMs = nowWall
        targetDurationMs = 0L
        _state.value = _state.value.copy(
            phase = FocusPhase.STOPWATCH,
            isPaused = false,
            displaySeconds = 0,
            totalPhaseSeconds = 0,
            boundTaskId = sanitizeBoundTaskId(taskId),
            boundTaskTitle = taskTitle?.takeIf { it.isNotBlank() },
            isMicroStart = false,
            activeStakeBeans = 0,
            sprintQueue = emptyList(),
            sprintIndex = 0,
            pendingCompletion = null
        )
        persistRuntimeSnapshot()
        startForegroundAndTick()
    }

    fun startCountdown(
        minutes: Int,
        taskId: Long? = _state.value.boundTaskId,
        taskTitle: String? = _state.value.boundTaskTitle
    ) {
        if (minutes <= 0) return
        val requestedStake = _state.value.activeStakeBeans
        if (requestedStake <= 0) {
            startTimedPhase(
                phase = FocusPhase.COUNTDOWN,
                durationSeconds = minutes * 60,
                taskId = taskId,
                taskTitle = taskTitle?.takeIf { it.isNotBlank() },
                resetSessionCount = false,
                isMicroStart = false,
                overrideStakeBeans = 0
            )
            return
        }
        val startGen = sessionGeneration.incrementAndGet()
        scope.launch {
            val p = prefs.getSnapshot()
            val (effectiveStake, stakeNotice) = resolveAffordableStakeBeans(requestedStake, p)
            if (sessionGeneration.get() != startGen) return@launch
            startTimedPhase(
                phase = FocusPhase.COUNTDOWN,
                durationSeconds = minutes * 60,
                taskId = taskId,
                taskTitle = taskTitle?.takeIf { it.isNotBlank() },
                resetSessionCount = false,
                isMicroStart = false,
                overrideStakeBeans = effectiveStake
            )
            stakeNotice?.let { showSprintToast(it) }
        }
    }

    suspend fun startCountdownAndWait(
        minutes: Int,
        taskId: Long? = _state.value.boundTaskId,
        taskTitle: String? = _state.value.boundTaskTitle
    ) {
        if (minutes <= 0) return
        val (startGen, requestedStake) = withContext(Dispatchers.Main.immediate) {
            sessionGeneration.incrementAndGet() to _state.value.activeStakeBeans
        }
        val (effectiveStake, stakeNotice) = if (requestedStake > 0) {
            resolveAffordableStakeBeans(requestedStake, prefs.getSnapshot())
        } else {
            0 to null
        }
        withContext(Dispatchers.Main.immediate) {
            if (sessionGeneration.get() != startGen) return@withContext
            startTimedPhase(
                phase = FocusPhase.COUNTDOWN,
                durationSeconds = minutes * 60,
                taskId = taskId,
                taskTitle = taskTitle?.takeIf { it.isNotBlank() },
                resetSessionCount = false,
                isMicroStart = false,
                overrideStakeBeans = effectiveStake
            )
            stakeNotice?.let { showSprintToast(it) }
        }
    }

    /**
     * Anti-procrastination 5-minute micro-start: low-pressure countdown that seamlessly invites
     * the user to roll into a full Pomodoro once they overcome activation inertia.
     */
    fun startMicroFocus(
        minutes: Int = 5,
        taskId: Long? = _state.value.boundTaskId,
        taskTitle: String? = _state.value.boundTaskTitle
    ) {
        val safeMins = minutes.coerceIn(1, 30)
        startTimedPhase(
            phase = FocusPhase.COUNTDOWN,
            durationSeconds = safeMins * 60,
            taskId = taskId,
            taskTitle = taskTitle?.takeIf { it.isNotBlank() },
            resetSessionCount = false,
            isMicroStart = true
        )
    }

    private fun startTimedPhase(
        phase: FocusPhase,
        durationSeconds: Int,
        taskId: Long?,
        taskTitle: String?,
        resetSessionCount: Boolean,
        isMicroStart: Boolean = false,
        overrideStakeBeans: Int? = null,
        clearSprintQueue: Boolean = true
    ) {
        sessionGeneration.incrementAndGet()
        phaseCompleting = false
        cancelCompletionAlert()
        val nowWall = System.currentTimeMillis()
        phaseStartedWallMs = nowWall
        accumulatedActiveMs = 0L
        lastResumeElapsedMs = SystemClock.elapsedRealtime()
        lastResumeWallMs = nowWall
        targetDurationMs = durationSeconds * 1000L
        _state.value = _state.value.copy(
            phase = phase,
            isPaused = false,
            displaySeconds = durationSeconds,
            totalPhaseSeconds = durationSeconds,
            sessionPomodoros = if (resetSessionCount) 0 else _state.value.sessionPomodoros,
            boundTaskId = sanitizeBoundTaskId(taskId),
            boundTaskTitle = taskTitle,
            isMicroStart = isMicroStart,
            activeStakeBeans = if (isMicroStart || (phase != FocusPhase.FOCUSING && phase != FocusPhase.COUNTDOWN)) {
                0
            } else {
                (overrideStakeBeans ?: _state.value.activeStakeBeans).coerceIn(0, 50)
            },
            sprintQueue = if (clearSprintQueue) emptyList() else _state.value.sprintQueue,
            sprintIndex = if (clearSprintQueue) 0 else _state.value.sprintIndex,
            pendingCompletion = null
        )
        if (!_state.value.isBlockingEligible) {
            FocusBlockerDispatcher.cancelBlockAlert(context)
        }
        persistRuntimeSnapshot()
        startForegroundAndTick()
    }

    fun pause() {
        val cur = _state.value
        if (cur.phase == FocusPhase.IDLE || cur.isPaused || cur.pendingCompletion != null || phaseCompleting) return
        accumulatedActiveMs += (SystemClock.elapsedRealtime() - lastResumeElapsedMs).coerceAtLeast(0L)
        lastResumeWallMs = 0L
        val frozenDisplay = computeDisplaySeconds(cur.phase, accumulatedActiveMs, targetDurationMs)
        _state.value = cur.copy(isPaused = true, displaySeconds = frozenDisplay)
        tickJob?.cancel()
        stopBlockerMonitor()
        FocusDndController.syncDndState(context, shouldEngage = false)
        FocusBlockerDispatcher.cancelBlockAlert(context)
        persistRuntimeSnapshot(synchronous = true)
        updateServiceNotification()
        onWidgetTick()
    }

    fun resume() {
        val cur = _state.value
        if (cur.phase == FocusPhase.IDLE || !cur.isPaused || cur.pendingCompletion != null || phaseCompleting) return
        lastResumeElapsedMs = SystemClock.elapsedRealtime()
        lastResumeWallMs = System.currentTimeMillis()
        _state.value = cur.copy(isPaused = false)
        persistRuntimeSnapshot()
        startForegroundAndTick()
    }

    fun skipBreak(onCompleted: (() -> Unit)? = null) {
        scope.launch {
            skipBreakAndWait()
            onCompleted?.invoke()
        }
    }

    suspend fun skipBreakAndWait() {
        val skipGen = withContext(Dispatchers.Main.immediate) {
            val cur = _state.value
            if ((cur.phase != FocusPhase.SHORT_BREAK && cur.phase != FocusPhase.LONG_BREAK) || cur.pendingCompletion != null || phaseCompleting) {
                return@withContext null
            }
            sessionGeneration.incrementAndGet()
        } ?: return

        val p = prefs.getSnapshot()
        val latestBeforeIo = withContext(Dispatchers.Main.immediate) {
            if (sessionGeneration.get() != skipGen) null else _state.value
        } ?: return

        val hasSprintNext = p.focusAutoStartPomodoro && latestBeforeIo.nextSprintItem != null
        val nextRunnable = if (hasSprintNext) {
            withContext(Dispatchers.IO) {
                findNextRunnableSprintItem(latestBeforeIo.sprintQueue, latestBeforeIo.sprintIndex + 1)
            }
        } else null
        val resolvedBound = if (p.focusAutoStartPomodoro && !hasSprintNext && latestBeforeIo.boundTaskId != null) {
            resolveRunnableBoundTask(
                boundTaskId = latestBeforeIo.boundTaskId,
                boundTaskTitle = latestBeforeIo.boundTaskTitle,
                fallbackToFreeOnLocked = true
            )
        } else null

        withContext(Dispatchers.Main.immediate) {
            if (sessionGeneration.get() != skipGen) return@withContext
            if (p.focusAutoStartPomodoro) {
                val latest = _state.value
                if (hasSprintNext) {
                    if (nextRunnable != null) {
                        val (nextIdx, nextItem, skipped) = nextRunnable
                        _state.value = latest.copy(
                            sprintIndex = nextIdx,
                            sessionMicroGoal = ""
                        )
                        startTimedPhase(
                            phase = FocusPhase.FOCUSING,
                            durationSeconds = p.focusPomodoroMinutes * 60,
                            taskId = nextItem.taskId,
                            taskTitle = nextItem.taskTitle,
                            resetSessionCount = false,
                            clearSprintQueue = false
                        )
                        if (skipped > 0) {
                            showSprintToast("已自动跳过 $skipped 项不可用或被前置锁定的连跑任务")
                        }
                    } else {
                        clearSprintQueue()
                        stopAndReset(recordAsCompleted = false)
                        showSprintToast("剩余连跑任务均已完成、归档或受前置任务锁定，已结束连跑")
                    }
                } else {
                    val targetTaskId = if (resolvedBound != null) resolvedBound.taskId else latest.boundTaskId
                    val targetTaskTitle = if (resolvedBound != null) resolvedBound.taskTitle else latest.boundTaskTitle
                    startTimedPhase(
                        FocusPhase.FOCUSING,
                        p.focusPomodoroMinutes * 60,
                        targetTaskId,
                        targetTaskTitle,
                        false
                    )
                    resolvedBound?.unboundNotice?.let { showSprintToast(it) }
                }
            } else {
                stopAndReset(recordAsCompleted = false)
            }
        }
    }

    fun confirmStartNextPhase(onCompleted: (() -> Unit)? = null) {
        val cur = _state.value
        val comp = cur.pendingCompletion ?: return
        cancelCompletionAlert()
        val nextPhase = comp.suggestedNextPhase
        if (nextPhase == null || comp.suggestedNextDurationSeconds <= 0) {
            stopAndReset(recordAsCompleted = false)
            onCompleted?.invoke()
            return
        }
        if (nextPhase == FocusPhase.FOCUSING && (cur.nextSprintItem != null || cur.boundTaskId != null)) {
            scope.launch {
                confirmStartNextPhaseAndWait()
                onCompleted?.invoke()
            }
            return
        }
        startTimedPhase(
            phase = nextPhase,
            durationSeconds = comp.suggestedNextDurationSeconds,
            taskId = cur.boundTaskId,
            taskTitle = cur.boundTaskTitle,
            resetSessionCount = false,
            clearSprintQueue = nextPhase == FocusPhase.FOCUSING
        )
        onCompleted?.invoke()
    }

    /**
     * Continues from a pending completion (e.g. 5-minute micro-start "+10分") into a fresh countdown,
     * validating that any currently bound task/subtask is still active and unlocked (degrading to free focus if not).
     */
    fun continueCountdownFromCompletion(minutes: Int, onStarted: (() -> Unit)? = null) {
        if (minutes <= 0) return
        val cur = _state.value
        if (cur.pendingCompletion == null) {
            startCountdown(minutes)
            onStarted?.invoke()
            return
        }
        cancelCompletionAlert()
        if (cur.boundTaskId == null) {
            startTimedPhase(
                phase = FocusPhase.COUNTDOWN,
                durationSeconds = minutes * 60,
                taskId = null,
                taskTitle = null,
                resetSessionCount = false,
                isMicroStart = false
            )
            onStarted?.invoke()
            return
        }
        val gen = sessionGeneration.incrementAndGet()
        scope.launch {
            val resolved = resolveRunnableBoundTask(
                boundTaskId = cur.boundTaskId,
                boundTaskTitle = cur.boundTaskTitle,
                fallbackToFreeOnLocked = true
            )
            withContext(Dispatchers.Main.immediate) {
                if (sessionGeneration.get() != gen) return@withContext
                startTimedPhase(
                    phase = FocusPhase.COUNTDOWN,
                    durationSeconds = minutes * 60,
                    taskId = resolved.taskId,
                    taskTitle = resolved.taskTitle,
                    resetSessionCount = false,
                    isMicroStart = false
                )
                resolved.unboundNotice?.let { showSprintToast(it) }
                onStarted?.invoke()
            }
        }
    }

    suspend fun confirmStartNextPhaseAndWait() {
        val snapshot = withContext(Dispatchers.Main.immediate) {
            val cur = _state.value
            val comp = cur.pendingCompletion ?: return@withContext null
            cancelCompletionAlert()
            val nextPhase = comp.suggestedNextPhase
            if (nextPhase == null || comp.suggestedNextDurationSeconds <= 0) {
                stopAndReset(recordAsCompleted = false)
                return@withContext null
            }
            if (nextPhase != FocusPhase.FOCUSING || (cur.nextSprintItem == null && cur.boundTaskId == null)) {
                startTimedPhase(
                    phase = nextPhase,
                    durationSeconds = comp.suggestedNextDurationSeconds,
                    taskId = cur.boundTaskId,
                    taskTitle = cur.boundTaskTitle,
                    resetSessionCount = false,
                    clearSprintQueue = nextPhase == FocusPhase.FOCUSING
                )
                return@withContext null
            }
            val gen = sessionGeneration.incrementAndGet()
            Triple(cur, comp, gen)
        } ?: return

        val (cur, comp, gen) = snapshot
        if (cur.nextSprintItem != null) {
            val nextRunnable = withContext(Dispatchers.IO) {
                findNextRunnableSprintItem(cur.sprintQueue, cur.sprintIndex + 1)
            }
            withContext(Dispatchers.Main.immediate) {
                if (sessionGeneration.get() != gen) return@withContext
                if (nextRunnable != null) {
                    val (nextIdx, nextItem, skipped) = nextRunnable
                    _state.value = _state.value.copy(
                        sprintIndex = nextIdx,
                        sessionMicroGoal = "",
                        pendingCompletion = null
                    )
                    startTimedPhase(
                        phase = FocusPhase.FOCUSING,
                        durationSeconds = comp.suggestedNextDurationSeconds,
                        taskId = nextItem.taskId,
                        taskTitle = nextItem.taskTitle,
                        resetSessionCount = false,
                        clearSprintQueue = false
                    )
                    if (skipped > 0) {
                        showSprintToast("已自动跳过 $skipped 项不可用或被前置锁定的连跑任务")
                    }
                } else {
                    clearSprintQueue()
                    stopAndReset(recordAsCompleted = false)
                    showSprintToast("剩余连跑任务均已完成、归档或受前置任务锁定，已结束连跑")
                }
            }
            return
        }

        val resolvedBound = resolveRunnableBoundTask(
            boundTaskId = cur.boundTaskId,
            boundTaskTitle = cur.boundTaskTitle,
            fallbackToFreeOnLocked = true
        )
        withContext(Dispatchers.Main.immediate) {
            if (sessionGeneration.get() != gen) return@withContext
            startTimedPhase(
                phase = FocusPhase.FOCUSING,
                durationSeconds = comp.suggestedNextDurationSeconds,
                taskId = resolvedBound.taskId,
                taskTitle = resolvedBound.taskTitle,
                resetSessionCount = false
            )
            resolvedBound.unboundNotice?.let { showSprintToast(it) }
        }
    }

    fun dismissCompletionAndReset() {
        dismissCompletionAndResetInternal()
    }

    suspend fun dismissCompletionAndResetAndWait() {
        val job = withContext(Dispatchers.Main.immediate) {
            dismissCompletionAndResetInternal()
        }
        job.join()
    }

    private fun dismissCompletionAndResetInternal(): Job {
        cancelCompletionAlert()
        lastCompletedSessionEntity = null
        return stopAndReset(recordAsCompleted = false)
    }

    /**
     * Flowtime Overtime ("心流顺延模式"):
     * When a Pomodoro or Countdown finishes while the user is deep in flow, continue silently
     * counting upward (+MM:SS) without breaking flow, keeping app blocker & DND engaged.
     */
    fun enterFlowtimeOvertime() {
        val cur = _state.value
        val comp = cur.pendingCompletion ?: return
        if (comp.completedPhase != FocusPhase.FOCUSING && comp.completedPhase != FocusPhase.COUNTDOWN) return
        sessionGeneration.incrementAndGet()
        phaseCompleting = false
        cancelCompletionAlert()
        val nowWall = System.currentTimeMillis()
        phaseStartedWallMs = nowWall
        accumulatedActiveMs = 0L
        lastResumeElapsedMs = SystemClock.elapsedRealtime()
        lastResumeWallMs = nowWall
        targetDurationMs = 0L
        val baseSecs = comp.lastCompletedEffectiveSeconds.takeIf { it > 0 } ?: cur.totalPhaseSeconds
        _state.value = cur.copy(
            phase = FocusPhase.FLOW_OVERTIME,
            isPaused = false,
            displaySeconds = 0,
            totalPhaseSeconds = 0,
            flowBaseSeconds = baseSecs,
            isMicroStart = false,
            pendingCompletion = null
        )
        persistRuntimeSnapshot()
        startForegroundAndTick()
    }

    /**
     * Ends Flowtime Overtime, merges the overtime seconds into the just-completed focus session
     * (so total focus time is accurate without inflating session/combo count), and suggests a
     * proportional break = (totalMinutes / 5).coerceIn(3, 20) minutes.
     */
    fun finishFlowtimeOvertime() {
        finishFlowtimeOvertimeInternal()
    }

    private fun finishFlowtimeOvertimeInternal(): Job? {
        val cur = _state.value
        if (cur.phase != FocusPhase.FLOW_OVERTIME || cur.pendingCompletion != null || phaseCompleting) return null
        val activeMs = if (cur.isPaused) accumulatedActiveMs
        else accumulatedActiveMs + (SystemClock.elapsedRealtime() - lastResumeElapsedMs).coerceAtLeast(0L)
        val overtimeSecs = (activeMs / 1000L).toInt().coerceAtLeast(0)
        val totalSecs = (cur.flowBaseSeconds + overtimeSecs).coerceAtLeast(overtimeSecs)
        val now = System.currentTimeMillis()
        val overtimeStartedWall = phaseStartedWallMs

        sessionGeneration.incrementAndGet()
        tickJob?.cancel()
        stopBlockerMonitor()
        FocusDndController.syncDndState(context, shouldEngage = false)
        FocusBlockerDispatcher.cancelBlockAlert(context)
        cancelCompletionAlert()
        clearRuntimeSnapshot()

        val savedSession = lastCompletedSessionEntity
        val baseDeferred = flowBaseSessionDeferred
        val fallbackSessionId = restoredFlowBaseSessionId
        lastCompletedSessionEntity = null
        flowBaseSessionDeferred = null
        restoredFlowBaseSessionId = 0L

        val totalMins = (totalSecs / 60).coerceAtLeast(1)
        val suggestedBreakMins = (totalMins / 5).coerceIn(3, 20)
        val suggestedBreakPhase = if (suggestedBreakMins >= 12) FocusPhase.LONG_BREAK else FocusPhase.SHORT_BREAK
        // Transition to pendingCompletion synchronously before DB write so rapid double-taps
        // or duplicate notification broadcasts cannot record the overtime session twice.
        enterPendingCompletion(
            cur = cur.copy(
                flowBaseSeconds = 0,
                lastStakeOutcomeMessage = "🌊 本轮心流累计 ${totalMins} 分钟，建议休息 ${suggestedBreakMins} 分钟"
            ),
            completion = FocusPhaseCompletion(
                completedPhase = FocusPhase.FLOW_OVERTIME,
                suggestedNextPhase = suggestedBreakPhase,
                suggestedNextDurationSeconds = suggestedBreakMins * 60,
                hasNextSprintTask = cur.hasNextSprintItem,
                nextSprintTaskTitle = cur.nextSprintItem?.taskTitle,
                completedAtMillis = now,
                lastCompletedEffectiveSeconds = totalSecs
            )
        )

        val flowFinishGen = sessionGeneration.get()
        return if (overtimeSecs >= 5 || totalSecs >= 600) {
            scope.launch {
                val mergedTotalSecs = if (overtimeSecs >= 5) {
                    mergeFlowtimeOvertime(
                        savedSession = savedSession,
                        baseDeferred = baseDeferred,
                        fallbackSessionId = fallbackSessionId,
                        overtimeSecs = overtimeSecs,
                        now = now,
                        overtimeStartedWall = overtimeStartedWall,
                        boundTaskId = cur.boundTaskId,
                        boundTaskTitle = cur.boundTaskTitle
                    ).coerceAtLeast(totalSecs)
                } else {
                    totalSecs
                }
                val redeemed = redeemRecoveryPoolIfQualified(mergedTotalSecs)
                if (redeemed > 0 && sessionGeneration.get() == flowFinishGen) {
                    val curState = _state.value
                    val baseMsg = curState.lastStakeOutcomeMessage
                    val redeemTag = "🌱 已自动赎回待赎回池的 $redeemed 颗拾光豆"
                    val mergedMsg = if (baseMsg.isNullOrBlank()) redeemTag else "$baseMsg · $redeemTag"
                    _state.value = curState.copy(lastStakeOutcomeMessage = mergedMsg)
                }
            }
        } else {
            null
        }
    }

    private suspend fun mergeFlowtimeOvertime(
        savedSession: FocusSessionEntity?,
        baseDeferred: kotlinx.coroutines.CompletableDeferred<FocusSessionEntity?>?,
        fallbackSessionId: Long,
        overtimeSecs: Int,
        now: Long,
        overtimeStartedWall: Long,
        boundTaskId: Long?,
        boundTaskTitle: String?
    ): Int {
        val target = savedSession?.takeIf { it.id > 0L }
            ?: runCatching { baseDeferred?.await() }.getOrNull()?.takeIf { it.id > 0L }
            ?: fallbackSessionId.takeIf { it > 0L }?.let { repository.getFocusSessionById(it) }
        return if (target != null && target.id > 0L) {
            val combinedSecs = target.effectiveSeconds + overtimeSecs
            repository.updateFocusSession(
                target.copy(
                    finishedAt = now,
                    effectiveSeconds = combinedSecs
                )
            )
            combinedSecs
        } else {
            repository.recordFocusSession(
                FocusSessionEntity(
                    mode = 0,
                    taskId = boundTaskId,
                    taskTitleSnapshot = boundTaskTitle,
                    startedAt = overtimeStartedWall,
                    finishedAt = now,
                    effectiveSeconds = overtimeSecs,
                    completed = true
                )
            )
            overtimeSecs
        }
    }

    fun finishEarly() {
        finishEarlyInternal()
    }

    suspend fun finishEarlyAndWait() {
        val job = withContext(Dispatchers.Main.immediate) {
            finishEarlyInternal()
        }
        job?.join()
    }

    private fun finishEarlyInternal(): Job? {
        val cur = _state.value
        if (cur.phase == FocusPhase.IDLE || phaseCompleting) return null
        if (cur.phase == FocusPhase.FLOW_OVERTIME && cur.pendingCompletion == null) {
            return finishFlowtimeOvertimeInternal()
        }
        cancelCompletionAlert()
        // Per F-21.4: ending early during FOCUSING = aborted; STOPWATCH = completed;
        // COUNTDOWN = completed only if unstaked and run >= 60s (staked countdowns must move stake to recovery pool).
        val elapsedSecs = currentElapsedActiveSeconds()
        val shouldRecordCompleted = cur.pendingCompletion == null && when (cur.phase) {
            FocusPhase.STOPWATCH -> true
            FocusPhase.COUNTDOWN -> cur.activeStakeBeans <= 0 && elapsedSecs >= 60
            else -> false
        }
        return stopAndReset(recordAsCompleted = shouldRecordCompleted)
    }

    /**
     * Completes an in-progress Pomodoro early (e.g., bound task finished ahead of schedule):
     * records actual elapsed seconds (>= 60s) as a completed session, settles any eligible
     * recovery-pool redemption (without granting unearned early-stake bonus), and transitions
     * into `pendingCompletion` so the user can check off the bound task or take a break.
     */
    fun completePomodoroEarly() {
        completePomodoroEarlyInternal()
    }

    suspend fun completePomodoroEarlyAndWait(notifyCompletion: Boolean = true) {
        val job = withContext(Dispatchers.Main.immediate) {
            completePomodoroEarlyInternal(notifyCompletion = notifyCompletion)
        }
        job?.join()
    }

    private fun completePomodoroEarlyInternal(notifyCompletion: Boolean = false): Job? {
        val cur = _state.value
        if (cur.pendingCompletion != null || phaseCompleting) return null
        if (cur.phase != FocusPhase.FOCUSING && cur.phase != FocusPhase.COUNTDOWN) {
            return finishEarlyInternal()
        }
        val activeMs = if (cur.isPaused) accumulatedActiveMs
        else accumulatedActiveMs + (SystemClock.elapsedRealtime() - lastResumeElapsedMs).coerceAtLeast(0L)
        val activeSecs = (activeMs / 1000L).toInt().coerceAtLeast(0)
        if (activeSecs < 60) {
            return finishEarlyInternal()
        }

        val now = System.currentTimeMillis()
        val startedWall = phaseStartedWallMs
        val completionGen = sessionGeneration.incrementAndGet()
        phaseCompleting = true
        tickJob?.cancel()
        stopBlockerMonitor()
        FocusDndController.syncDndState(context, shouldEngage = false)
        FocusBlockerDispatcher.cancelBlockAlert(context)
        cancelCompletionAlert()
        clearRuntimeSnapshot()

        val isCountdown = cur.phase == FocusPhase.COUNTDOWN
        val isMicro = isCountdown && cur.isMicroStart
        return scope.launch {
            try {
                val p = prefs.getSnapshot()
                if (sessionGeneration.get() != completionGen) return@launch
                val focusEntity = FocusSessionEntity(
                    mode = if (isCountdown) 2 else 0,
                    taskId = cur.boundTaskId,
                    taskTitleSnapshot = cur.boundTaskTitle,
                    startedAt = startedWall,
                    finishedAt = now,
                    effectiveSeconds = activeSecs,
                    completed = true
                )
                val insertedId = repository.recordFocusSession(focusEntity)
                lastCompletedSessionEntity = focusEntity.copy(id = insertedId)

                val outcomeParts = mutableListOf<String>()
                val actualMins = (activeSecs / 60).coerceAtLeast(1)
                outcomeParts.add("已提前完成并记录 $actualMins 分钟专注")
                if (cur.activeStakeBeans > 0) {
                    outcomeParts.add("押注的 ${cur.activeStakeBeans} 颗拾光豆已退回（未满设定时长不派发额外奖励）")
                }
                if (p.stakeRecoveryPoolBeans > 0 && activeSecs >= 600) {
                    val redeemed = prefs.redeemStakeRecoveryPool()
                    if (redeemed > 0) {
                        outcomeParts.add("🌱 已自动赎回待赎回池的 $redeemed 颗拾光豆")
                    }
                }
                if (sessionGeneration.get() != completionGen) return@launch
                val newCount = if (isCountdown) cur.sessionPomodoros else cur.sessionPomodoros + 1
                val isLong = newCount > 0 && newCount % p.focusLongBreakInterval.coerceAtLeast(1) == 0
                val nextBreakPhase = when {
                    isMicro -> FocusPhase.FOCUSING
                    isCountdown -> null
                    isLong -> FocusPhase.LONG_BREAK
                    else -> FocusPhase.SHORT_BREAK
                }
                val suggestedBreakMins = when {
                    isMicro -> p.focusPomodoroMinutes
                    isCountdown -> 0
                    isLong -> p.focusLongBreakMinutes
                    else -> (actualMins / 5).coerceIn(3, p.focusShortBreakMinutes.coerceAtLeast(5))
                }

                val summaryMessage = outcomeParts.joinToString(" · ")
                enterPendingCompletion(
                    cur = cur.copy(
                        sessionPomodoros = newCount,
                        activeStakeBeans = 0,
                        lastStakeOutcomeMessage = summaryMessage
                    ),
                    completion = FocusPhaseCompletion(
                        completedPhase = cur.phase,
                        suggestedNextPhase = nextBreakPhase,
                        suggestedNextDurationSeconds = suggestedBreakMins * 60,
                        isMicroStart = isMicro,
                        hasNextSprintTask = cur.hasNextSprintItem,
                        nextSprintTaskTitle = cur.nextSprintItem?.taskTitle,
                        completedAtMillis = now,
                        lastCompletedEffectiveSeconds = activeSecs
                    )
                )
                if (notifyCompletion && sessionGeneration.get() == completionGen) {
                    val notifTitle = when {
                        isMicro -> "微启动已提前完成"
                        isCountdown -> "倒计时已提前完成"
                        else -> "本轮专注已提前完成"
                    }
                    val nextLabel = when (nextBreakPhase) {
                        FocusPhase.FOCUSING -> "番茄专注"
                        FocusPhase.LONG_BREAK -> "长休息"
                        FocusPhase.SHORT_BREAK -> "短休息"
                        else -> null
                    }
                    postCompletionNotification(
                        title = notifTitle,
                        body = summaryMessage,
                        suggestedNextPhaseLabel = nextLabel,
                        hasNextSprintTask = cur.hasNextSprintItem
                    )
                }
            } finally {
                if (sessionGeneration.get() == completionGen) {
                    phaseCompleting = false
                }
            }
        }
    }

    fun hasActiveSessionInProgress(): Boolean {
        val cur = _state.value
        return cur.pendingCompletion == null && (
            cur.phase == FocusPhase.FOCUSING ||
                cur.phase == FocusPhase.COUNTDOWN ||
                cur.phase == FocusPhase.STOPWATCH ||
                cur.phase == FocusPhase.FLOW_OVERTIME
            )
    }

    fun currentElapsedActiveSeconds(): Int {
        val cur = _state.value
        if (cur.phase == FocusPhase.IDLE) return 0
        val activeMs = if (cur.isPaused) accumulatedActiveMs
        else accumulatedActiveMs + (SystemClock.elapsedRealtime() - lastResumeElapsedMs).coerceAtLeast(0L)
        val activeSecs = (activeMs / 1000L).toInt().coerceAtLeast(0)
        return if (cur.phase == FocusPhase.FLOW_OVERTIME) cur.flowBaseSeconds + activeSecs else activeSecs
    }

    /**
     * Synchronously stops timers/blockers, resets state cleanly to IDLE, and persists the in-progress
     * session's elapsed focus time to the database so either an immediate new focus launch OR cancelling
     * a 10-second breath prelude leaves the engine consistent with zero duplicate DB records.
     */
    data class FocusSwitchArchiveResult(
        val elapsedSeconds: Int,
        val recordedAsCompleted: Boolean,
        val recordedAsInterrupted: Boolean,
        val forfeitedStakeBeans: Int
    )

    fun archiveCurrentSessionBeforeSwitch(): FocusSwitchArchiveResult {
        val cur = _state.value
        if (!hasActiveSessionInProgress()) {
            return FocusSwitchArchiveResult(0, recordedAsCompleted = false, recordedAsInterrupted = false, forfeitedStakeBeans = 0)
        }
        val switchGen = sessionGeneration.incrementAndGet()
        phaseCompleting = false
        val activeMs = if (cur.isPaused) accumulatedActiveMs
        else accumulatedActiveMs + (SystemClock.elapsedRealtime() - lastResumeElapsedMs).coerceAtLeast(0L)
        val activeSecs = (activeMs / 1000L).toInt().coerceAtLeast(0)
        val now = System.currentTimeMillis()
        val startedWall = phaseStartedWallMs
        val savedFlowSession = lastCompletedSessionEntity
        val savedFlowDeferred = flowBaseSessionDeferred
        val savedFlowFallbackId = restoredFlowBaseSessionId

        accumulatedActiveMs = 0L
        phaseStartedWallMs = 0L
        lastResumeElapsedMs = 0L
        lastResumeWallMs = 0L
        targetDurationMs = 0L
        lastCompletedSessionEntity = null
        flowBaseSessionDeferred = null
        restoredFlowBaseSessionId = 0L

        tickJob?.cancel()
        tickJob = null
        stopBlockerMonitor()
        FocusDndController.syncDndState(context, shouldEngage = false)
        FocusBlockerDispatcher.cancelBlockAlert(context)
        cancelCompletionAlert()
        clearRuntimeSnapshot()

        val activeStake = cur.activeStakeBeans
        val switchStakeMsg = if (activeStake > 0 && (cur.phase == FocusPhase.FOCUSING || cur.phase == FocusPhase.COUNTDOWN)) {
            scope.launch { prefs.moveStakeToRecoveryPool(activeStake) }
            "原会话押注的 $activeStake 颗拾光豆已暂存至「待赎回池」，完成一轮 10 分钟以上专注即可领回"
        } else {
            cur.lastStakeOutcomeMessage
        }
        val fallbackDuration = cur.totalPhaseSeconds.takeIf { it > 0 } ?: (25 * 60)

        // Synchronously transition to IDLE and clear stake/bindings so cancelling the breath prelude
        // never leaves a frozen FOCUSING state or allows the archived session to be recorded twice.
        _state.value = FocusUiState(
            phase = FocusPhase.IDLE,
            isPaused = false,
            displaySeconds = fallbackDuration,
            totalPhaseSeconds = fallbackDuration,
            sessionPomodoros = 0,
            boundTaskId = null,
            boundTaskTitle = null,
            isMicroStart = false,
            sessionMicroGoal = "",
            sprintQueue = emptyList(),
            sprintIndex = 0,
            isWhiteNoisePlaying = cur.isWhiteNoisePlaying,
            soundTrack = cur.soundTrack,
            soundVolume = cur.soundVolume,
            secondarySoundTrack = cur.secondarySoundTrack,
            secondarySoundVolume = cur.secondarySoundVolume,
            continueSoundOutsideFullscreen = cur.continueSoundOutsideFullscreen,
            breakKeepBlocking = cur.breakKeepBlocking,
            activeStakeBeans = 0,
            lastStakeOutcomeMessage = switchStakeMsg,
            pendingCompletion = null,
            flowBaseSeconds = 0
        )
        runCatching { context.stopService(Intent(context, FocusForegroundService::class.java)) }
        onWidgetTick()

        if (cur.phase == FocusPhase.FLOW_OVERTIME) {
            val totalSecs = (cur.flowBaseSeconds + activeSecs).coerceAtLeast(activeSecs)
            scope.launch {
                val mergedTotalSecs = if (activeSecs >= 5) {
                    mergeFlowtimeOvertime(
                        savedSession = savedFlowSession,
                        baseDeferred = savedFlowDeferred,
                        fallbackSessionId = savedFlowFallbackId,
                        overtimeSecs = activeSecs,
                        now = now,
                        overtimeStartedWall = startedWall,
                        boundTaskId = cur.boundTaskId,
                        boundTaskTitle = cur.boundTaskTitle
                    ).coerceAtLeast(totalSecs)
                } else {
                    totalSecs
                }
                redeemRecoveryPoolIfQualified(mergedTotalSecs)
                syncIdleDurationIfUnchanged(switchGen)
            }
            return FocusSwitchArchiveResult(
                elapsedSeconds = totalSecs,
                recordedAsCompleted = true,
                recordedAsInterrupted = false,
                forfeitedStakeBeans = 0
            )
        }

        // Align switch-archive rules with finishEarly():
        // - STOPWATCH >= 5s -> completed = true
        // - Unstaked COUNTDOWN >= 60s -> completed = true
        // - Interrupted FOCUSING or staked / <60s COUNTDOWN >= 30s -> completed = false (trace only, not inflated as completed)
        val shouldRecordCompleted = when (cur.phase) {
            FocusPhase.STOPWATCH -> activeSecs >= 5
            FocusPhase.COUNTDOWN -> activeStake <= 0 && activeSecs >= 60
            else -> false
        }
        val shouldRecordInterrupted = !shouldRecordCompleted &&
            (cur.phase == FocusPhase.FOCUSING || cur.phase == FocusPhase.COUNTDOWN) &&
            activeSecs >= 30
        val modeInt = when (cur.phase) {
            FocusPhase.STOPWATCH -> 1
            FocusPhase.COUNTDOWN -> 2
            else -> 0
        }
        scope.launch {
            if (shouldRecordCompleted) {
                repository.recordFocusSession(
                    FocusSessionEntity(
                        mode = modeInt,
                        taskId = cur.boundTaskId,
                        taskTitleSnapshot = cur.boundTaskTitle,
                        startedAt = startedWall,
                        finishedAt = now,
                        effectiveSeconds = activeSecs,
                        completed = true
                    )
                )
                redeemRecoveryPoolIfQualified(activeSecs)
            } else if (shouldRecordInterrupted) {
                repository.recordFocusSession(
                    FocusSessionEntity(
                        mode = modeInt,
                        taskId = cur.boundTaskId,
                        taskTitleSnapshot = cur.boundTaskTitle,
                        startedAt = startedWall,
                        finishedAt = now,
                        effectiveSeconds = activeSecs,
                        completed = false
                    )
                )
            }
            syncIdleDurationIfUnchanged(switchGen)
        }
        val forfeitedStake = if (activeStake > 0 && (cur.phase == FocusPhase.FOCUSING || cur.phase == FocusPhase.COUNTDOWN)) activeStake else 0
        return FocusSwitchArchiveResult(
            elapsedSeconds = activeSecs,
            recordedAsCompleted = shouldRecordCompleted,
            recordedAsInterrupted = shouldRecordInterrupted,
            forfeitedStakeBeans = forfeitedStake
        )
    }

    private suspend fun syncIdleDurationIfUnchanged(expectedGen: Long) {
        val p = prefs.getSnapshot()
        if (sessionGeneration.get() == expectedGen && _state.value.phase == FocusPhase.IDLE) {
            _state.value = _state.value.copy(
                displaySeconds = p.focusPomodoroMinutes * 60,
                totalPhaseSeconds = p.focusPomodoroMinutes * 60,
                breakKeepBlocking = p.breakKeepBlockingEnabled
            )
            onWidgetTick()
        }
    }

    fun toggleWhiteNoise(enable: Boolean) {
        val cur = _state.value
        val currentTrack = cur.soundTrack
        if (enable) {
            val focusOk = acquireSoundAudioFocusAndNoisyReceiver()
            val started = focusOk && soundscape.start(currentTrack)
            if (!started) {
                releaseSoundAudioFocusAndNoisyReceiver()
                _state.value = _state.value.copy(isWhiteNoisePlaying = false)
                return
            }
            val effectiveSec = cur.secondarySoundTrack?.takeIf { it != currentTrack }
            if (effectiveSec != null) {
                secondarySoundscape.setVolume(cur.secondarySoundVolume)
                secondarySoundscape.start(effectiveSec)
            } else {
                secondarySoundscape.stop()
            }
            _state.value = _state.value.copy(
                isWhiteNoisePlaying = true,
                secondarySoundTrack = effectiveSec
            )
        } else {
            stopWhiteNoiseInternal()
        }
    }

    fun selectSoundTrack(track: FocusSoundTrack, autoPlay: Boolean = true) {
        soundPrefs.edit().putString(KEY_SOUND_TRACK_ID, track.id).apply()
        soundscape.setTrack(track)
        val cur = _state.value
        val conflictedSecondary = cur.secondarySoundTrack == track
        val effectiveSecondary = if (conflictedSecondary) null else cur.secondarySoundTrack
        if (conflictedSecondary) {
            secondarySoundscape.stop()
            scope.launch { prefs.setFocusSecondarySound("NONE") }
        }
        val shouldPlay = autoPlay || cur.isWhiteNoisePlaying
        val playing = if (shouldPlay) {
            acquireSoundAudioFocusAndNoisyReceiver() && soundscape.start(track)
        } else {
            false
        }
        if (playing) {
            effectiveSecondary?.let { sec ->
                secondarySoundscape.setVolume(cur.secondarySoundVolume)
                secondarySoundscape.start(sec)
            }
        } else if (shouldPlay) {
            releaseSoundAudioFocusAndNoisyReceiver()
        }
        _state.value = _state.value.copy(
            soundTrack = track,
            isWhiteNoisePlaying = playing,
            secondarySoundTrack = effectiveSecondary
        )
    }

    fun setSoundVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        soundPrefs.edit().putFloat(KEY_SOUND_VOLUME, clamped).apply()
        soundscape.setVolume(clamped)
        _state.value = _state.value.copy(soundVolume = clamped)
    }

    fun selectSecondarySoundTrack(track: FocusSoundTrack?) {
        val cur = _state.value
        val effectiveTrack = track?.takeIf { it != cur.soundTrack }
        if (effectiveTrack == null) {
            secondarySoundscape.stop()
        } else {
            secondarySoundscape.setTrack(effectiveTrack)
            secondarySoundscape.setVolume(cur.secondarySoundVolume)
            if (cur.isWhiteNoisePlaying && !pausedByTransientAudioFocus) {
                secondarySoundscape.start(effectiveTrack)
            }
        }
        _state.value = cur.copy(secondarySoundTrack = effectiveTrack)
        scope.launch {
            prefs.setFocusSecondarySound(effectiveTrack?.name ?: "NONE")
        }
    }

    fun setSecondarySoundVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        secondarySoundscape.setVolume(clamped)
        val trackName = _state.value.secondarySoundTrack?.name ?: "NONE"
        _state.value = _state.value.copy(secondarySoundVolume = clamped)
        secondaryVolumeSaveJob?.cancel()
        secondaryVolumeSaveJob = scope.launch {
            delay(250L)
            prefs.setFocusSecondarySound(trackName, clamped)
        }
    }

    fun setContinueSoundOutsideFullscreen(enabled: Boolean) {
        soundPrefs.edit().putBoolean(KEY_SOUND_CONTINUE_OUTSIDE, enabled).apply()
        _state.value = _state.value.copy(continueSoundOutsideFullscreen = enabled)
    }

    fun stopWhiteNoiseOnLeave(force: Boolean = false) {
        if (!force && _state.value.continueSoundOutsideFullscreen) return
        if (_state.value.isWhiteNoisePlaying || pausedByTransientAudioFocus) {
            stopWhiteNoiseInternal()
        }
    }

    /**
     * Synchronously halts any active focus/break/overtime session and releases system blockers/DND
     * before a backup restore overwrites the database and preferences, without writing stale records
     * or stake penalties to the incoming restored snapshot.
     */
    fun resetForBackupRestore() {
        sessionGeneration.incrementAndGet()
        phaseCompleting = false
        lastCompletedSessionEntity = null
        flowBaseSessionDeferred = null
        restoredFlowBaseSessionId = 0L
        accumulatedActiveMs = 0L
        phaseStartedWallMs = 0L
        lastResumeElapsedMs = 0L
        lastResumeWallMs = 0L
        targetDurationMs = 0L

        secondaryVolumeSaveJob?.cancel()
        secondaryVolumeSaveJob = null
        tickJob?.cancel()
        tickJob = null
        stopBlockerMonitor()
        FocusDndController.syncDndState(context, shouldEngage = false)
        FocusBlockerDispatcher.cancelBlockAlert(context)
        cancelCompletionAlert()
        clearRuntimeSnapshot()
        soundscape.stop()
        secondarySoundscape.stop()
        releaseSoundAudioFocusAndNoisyReceiver()

        val cur = _state.value
        val fallbackDuration = cur.totalPhaseSeconds.takeIf { it > 0 } ?: (25 * 60)
        _state.value = FocusUiState(
            phase = FocusPhase.IDLE,
            isPaused = false,
            displaySeconds = fallbackDuration,
            totalPhaseSeconds = fallbackDuration,
            sessionPomodoros = 0,
            boundTaskId = null,
            boundTaskTitle = null,
            isMicroStart = false,
            sessionMicroGoal = "",
            sprintQueue = emptyList(),
            sprintIndex = 0,
            isWhiteNoisePlaying = false,
            soundTrack = cur.soundTrack,
            soundVolume = cur.soundVolume,
            secondarySoundTrack = cur.secondarySoundTrack,
            secondarySoundVolume = cur.secondarySoundVolume,
            continueSoundOutsideFullscreen = cur.continueSoundOutsideFullscreen,
            breakKeepBlocking = cur.breakKeepBlocking,
            activeStakeBeans = 0,
            lastStakeOutcomeMessage = null,
            pendingCompletion = null
        )
        runCatching { context.stopService(Intent(context, FocusForegroundService::class.java)) }
        onWidgetTick()
    }

    fun reloadSoundPreferences() {
        val track = loadSavedSoundTrack()
        val volume = loadSavedSoundVolume()
        val continueOutside = loadSavedContinueOutside()
        soundscape.setTrack(track)
        soundscape.setVolume(volume)
        _state.value = _state.value.copy(
            soundTrack = track,
            soundVolume = volume,
            continueSoundOutsideFullscreen = continueOutside
        )
    }

    private fun loadSavedSoundTrack(): FocusSoundTrack =
        FocusSoundTrack.fromId(soundPrefs.getString(KEY_SOUND_TRACK_ID, null))

    private fun loadSavedSoundVolume(): Float =
        soundPrefs.getFloat(KEY_SOUND_VOLUME, DEFAULT_SOUND_VOLUME).coerceIn(0f, 1f)

    private fun loadSavedContinueOutside(): Boolean =
        soundPrefs.getBoolean(KEY_SOUND_CONTINUE_OUTSIDE, false)

    /**
     * Called when user swipes the app away from Recents ("清后台").
     * Synchronously commits exact progress so reopening the app restores every second seamlessly.
     */
    fun onAppTaskRemoved() {
        val cur = _state.value
        if (cur.phase == FocusPhase.IDLE) return
        if (!cur.isPaused) {
            val nowElapsed = SystemClock.elapsedRealtime()
            val nowWall = System.currentTimeMillis()
            accumulatedActiveMs += (nowElapsed - lastResumeElapsedMs).coerceAtLeast(0L)
            lastResumeElapsedMs = nowElapsed
            lastResumeWallMs = nowWall
        }
        persistRuntimeSnapshot(synchronous = true)
    }

    private fun startForegroundAndTick() {
        runCatching {
            val intent = Intent(context, FocusForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
        tickJob?.cancel()
        tickJob = scope.launch {
            while (isActive) {
                val cur = _state.value
                if (cur.phase == FocusPhase.IDLE || cur.isPaused) break
                val elapsedMs = accumulatedActiveMs + (SystemClock.elapsedRealtime() - lastResumeElapsedMs).coerceAtLeast(0L)
                val nextDelayMs: Long
                if (cur.phase == FocusPhase.STOPWATCH || cur.phase == FocusPhase.FLOW_OVERTIME) {
                    val secs = (elapsedMs / 1000L).toInt()
                    if (secs != cur.displaySeconds) {
                        _state.value = cur.copy(displaySeconds = secs)
                        // Native Chronometer drives both notification and desktop widget; sync widget on minute boundary
                        if (secs % 60 == 0) onWidgetTick()
                    }
                    nextDelayMs = (1000L - (elapsedMs % 1000L)).coerceIn(20L, 1000L)
                } else {
                    val remMs = (targetDurationMs - elapsedMs).coerceAtLeast(0L)
                    val remSecs = ((remMs + 999L) / 1000L).toInt()
                    if (remSecs != cur.displaySeconds) {
                        val prevElapsed = (cur.totalPhaseSeconds - cur.displaySeconds).coerceAtLeast(0)
                        val newElapsed = (cur.totalPhaseSeconds - remSecs).coerceAtLeast(0)
                        _state.value = cur.copy(displaySeconds = remSecs)
                        // Notification uses native Chronometer; refresh once when crossing 60s so early-complete action unlocks
                        if (prevElapsed < 60 && newElapsed >= 60 &&
                            (cur.phase == FocusPhase.FOCUSING || cur.phase == FocusPhase.COUNTDOWN)
                        ) {
                            updateServiceNotification()
                        }
                        // Native Chronometer drives per-second desktop countdown; push progress bar every 15s
                        if (remSecs % 15 == 0) onWidgetTick()
                    }
                    if (remMs <= 0L) {
                        onPhaseCompleted()
                        break
                    }
                    nextDelayMs = (((remMs - 1L) % 1000L) + 1L).coerceIn(20L, 1000L)
                }
                delay(nextDelayMs)
            }
        }
        syncBlockerMonitor()
        updateServiceNotification()
        onWidgetTick()
    }

    private fun syncBlockerMonitor() {
        val cur = _state.value
        FocusDndController.syncDndState(context, shouldEngage = cur.isBlockingEligible && cachedAutoDndEnabled)
        if (!cur.isBlockingEligible || !cachedBlockerEnabled) {
            stopBlockerMonitor()
            return
        }
        if (blockerMonitorJob?.isActive == true) return
        UsageStatsBlockerMonitor.resetTracking()
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        blockerMonitorJob = scope.launch(Dispatchers.Default) {
            FocusBlockerFilter.ensureInitialized(context)
            while (isActive) {
                val st = _state.value
                if (!st.isBlockingEligible || !cachedBlockerEnabled) break
                val interactive = powerManager?.isInteractive != false
                if (interactive) {
                    UsageStatsBlockerMonitor.pollAndBlockIfNeeded(
                        context = context,
                        effectiveWhitelist = cachedEffectiveWhitelist
                    )
                    // When AccessibilityService is connected, it pushes window changes in <1ms;
                    // drop UsageStats polling to a low-frequency fallback to cut Binder IPC.
                    delay(if (FocusBlockerAccessibilityService.isServiceConnected) 1500L else 350L)
                } else {
                    delay(1500L)
                }
            }
        }
    }

    private fun stopBlockerMonitor() {
        blockerMonitorJob?.cancel()
        blockerMonitorJob = null
        UsageStatsBlockerMonitor.resetTracking()
    }

    private fun onPhaseCompleted() {
        val cur = _state.value
        if (cur.phase == FocusPhase.IDLE || cur.pendingCompletion != null || phaseCompleting) return
        val now = System.currentTimeMillis()
        val effectiveSecs = ((accumulatedActiveMs + (SystemClock.elapsedRealtime() - lastResumeElapsedMs)) / 1000L).toInt().coerceAtLeast(1)

        val autoFlow = cachedFlowtimeAutoOvertime &&
            !cur.isMicroStart &&
            (cur.phase == FocusPhase.FOCUSING || cur.phase == FocusPhase.COUNTDOWN)

        if (autoFlow) {
            // Silent auto-overtime Flowtime: no vibration, no completion alert, keep blocker & DND engaged
            tickJob?.cancel()
            val newPomodoros = if (cur.phase == FocusPhase.FOCUSING) cur.sessionPomodoros + 1 else cur.sessionPomodoros
            val modeInt = if (cur.phase == FocusPhase.COUNTDOWN) 2 else 0
            val baseStartedWall = phaseStartedWallMs
            val activeStake = cur.activeStakeBeans

            // Synchronously clear previous session reference & prepare a deferred handle
            // so rapid overtime finish / task switch never mutates a prior round's record.
            val baseDeferred = kotlinx.coroutines.CompletableDeferred<FocusSessionEntity?>()
            lastCompletedSessionEntity = null
            restoredFlowBaseSessionId = 0L
            flowBaseSessionDeferred = baseDeferred

            phaseStartedWallMs = now
            accumulatedActiveMs = 0L
            lastResumeElapsedMs = SystemClock.elapsedRealtime()
            lastResumeWallMs = now
            targetDurationMs = 0L

            _state.value = cur.copy(
                phase = FocusPhase.FLOW_OVERTIME,
                isPaused = false,
                displaySeconds = 0,
                totalPhaseSeconds = 0,
                sessionPomodoros = newPomodoros,
                flowBaseSeconds = effectiveSecs,
                activeStakeBeans = 0,
                isMicroStart = false,
                pendingCompletion = null
            )
            persistRuntimeSnapshot()
            startForegroundAndTick()

            val flowGen = sessionGeneration.get()
            scope.launch {
                val p = prefs.getSnapshot()
                val focusEntity = FocusSessionEntity(
                    mode = modeInt,
                    taskId = cur.boundTaskId,
                    taskTitleSnapshot = cur.boundTaskTitle,
                    startedAt = baseStartedWall,
                    finishedAt = now,
                    effectiveSeconds = effectiveSecs,
                    completed = true
                )
                val persisted = runCatching {
                    val insertedId = repository.recordFocusSession(focusEntity)
                    focusEntity.copy(id = insertedId)
                }.getOrNull()
                if (persisted != null && sessionGeneration.get() == flowGen) {
                    lastCompletedSessionEntity = persisted
                    restoredFlowBaseSessionId = persisted.id
                    persistRuntimeSnapshot()
                }
                baseDeferred.complete(persisted)
                val stakeMsg = settleStakeOnCompletion(activeStake, effectiveSecs, p.stakeRecoveryPoolBeans)
                if (!stakeMsg.isNullOrBlank() && sessionGeneration.get() == flowGen) {
                    _state.value = _state.value.copy(lastStakeOutcomeMessage = stakeMsg)
                }
            }
            return
        }

        val completionGen = sessionGeneration.incrementAndGet()
        phaseCompleting = true
        tickJob?.cancel()
        stopBlockerMonitor()
        FocusDndController.syncDndState(context, shouldEngage = false)
        FocusBlockerDispatcher.cancelBlockAlert(context)
        clearRuntimeSnapshot()

        scope.launch {
            try {
            val p = prefs.getSnapshot()
            if (sessionGeneration.get() != completionGen) return@launch
            if (p.focusVibrateOnComplete) {
                triggerCompletionVibration(cur.phase)
            }

            when (cur.phase) {
                FocusPhase.FOCUSING -> {
                    val focusEntity = FocusSessionEntity(
                        mode = 0,
                        taskId = cur.boundTaskId,
                        taskTitleSnapshot = cur.boundTaskTitle,
                        startedAt = phaseStartedWallMs,
                        finishedAt = now,
                        effectiveSeconds = effectiveSecs,
                        completed = true
                    )
                    val insertedId = repository.recordFocusSession(focusEntity)
                    lastCompletedSessionEntity = focusEntity.copy(id = insertedId)
                    val stakeMsg = settleStakeOnCompletion(cur.activeStakeBeans, effectiveSecs, p.stakeRecoveryPoolBeans)
                    if (sessionGeneration.get() != completionGen) return@launch
                    val newCount = cur.sessionPomodoros + 1
                    val isLong = newCount % p.focusLongBreakInterval.coerceAtLeast(1) == 0
                    val nextBreakPhase = if (isLong) FocusPhase.LONG_BREAK else FocusPhase.SHORT_BREAK
                    val nextBreakDur = if (isLong) p.focusLongBreakMinutes * 60 else p.focusShortBreakMinutes * 60
                    val nextBreakMins = nextBreakDur / 60

                    val willAutoStartBreak = p.focusAutoStartBreak && !cur.hasNextSprintItem
                    val nextSprintTitle = cur.nextSprintItem?.taskTitle?.takeIf { it.isNotBlank() }

                    postCompletionNotification(
                        title = "专注完成！已完成第 $newCount 轮",
                        body = when {
                            willAutoStartBreak -> "已自动进入${nextBreakPhase.label}（${nextBreakMins} 分钟）"
                            cur.hasNextSprintItem && nextSprintTitle != null -> "辛苦了，即将连跑下一项：$nextSprintTitle"
                            cur.hasNextSprintItem -> "辛苦了，点击继续连跑下一项或进入${nextBreakPhase.label}"
                            else -> "辛苦了，点击开始${nextBreakPhase.label}（${nextBreakMins} 分钟）"
                        },
                        suggestedNextPhaseLabel = if (willAutoStartBreak) null else nextBreakPhase.label,
                        hasNextSprintTask = !willAutoStartBreak && cur.hasNextSprintItem
                    )

                    if (willAutoStartBreak) {
                        _state.value = cur.copy(
                            sessionPomodoros = newCount,
                            activeStakeBeans = 0,
                            lastStakeOutcomeMessage = stakeMsg,
                            pendingCompletion = null
                        )
                        startTimedPhase(nextBreakPhase, nextBreakDur, cur.boundTaskId, cur.boundTaskTitle, false)
                    } else {
                        enterPendingCompletion(
                            cur = cur.copy(
                                sessionPomodoros = newCount,
                                activeStakeBeans = 0,
                                lastStakeOutcomeMessage = stakeMsg
                            ),
                            completion = FocusPhaseCompletion(
                                completedPhase = FocusPhase.FOCUSING,
                                suggestedNextPhase = nextBreakPhase,
                                suggestedNextDurationSeconds = nextBreakDur,
                                hasNextSprintTask = cur.hasNextSprintItem,
                                nextSprintTaskTitle = cur.nextSprintItem?.taskTitle,
                                completedAtMillis = now,
                                lastCompletedEffectiveSeconds = effectiveSecs
                            )
                        )
                    }
                }
                FocusPhase.SHORT_BREAK, FocusPhase.LONG_BREAK -> {
                    val nextFocusDur = p.focusPomodoroMinutes * 60
                    val hadPendingSprint = cur.nextSprintItem != null
                    val resolvedNext = if (hadPendingSprint) {
                        withContext(Dispatchers.IO) {
                            findNextRunnableSprintItem(cur.sprintQueue, cur.sprintIndex + 1)
                        }
                    } else null
                    val nextSprint = resolvedNext?.second
                    val nextSprintTitle = nextSprint?.taskTitle?.takeIf { it.isNotBlank() }
                    val sprintExhausted = hadPendingSprint && resolvedNext == null
                    val effectiveCur = if (sprintExhausted) {
                        cur.copy(sprintQueue = emptyList(), sprintIndex = 0)
                    } else {
                        cur
                    }
                    postCompletionNotification(
                        title = "${cur.phase.label}已结束",
                        body = when {
                            sprintExhausted ->
                                "剩余连跑任务均已完成、归档或受前置任务锁定，连跑已结束"
                            p.focusAutoStartPomodoro && nextSprintTitle != null ->
                                "已自动连跑下一项：$nextSprintTitle（${p.focusPomodoroMinutes} 分钟）"
                            p.focusAutoStartPomodoro ->
                                "已自动开始下一轮专注（${p.focusPomodoroMinutes} 分钟）"
                            nextSprintTitle != null ->
                                "休息好了吗？点击连跑下一项：$nextSprintTitle（${p.focusPomodoroMinutes} 分钟）"
                            else ->
                                "休息好了吗？点击开始下一轮专注（${p.focusPomodoroMinutes} 分钟）"
                        },
                        suggestedNextPhaseLabel = when {
                            sprintExhausted -> null
                            p.focusAutoStartPomodoro -> null
                            nextSprint != null -> "连跑下一项"
                            else -> "下一轮专注"
                        }
                    )

                    if (sprintExhausted) {
                        clearSprintQueue()
                        stopAndReset(recordAsCompleted = false)
                    } else if (p.focusAutoStartPomodoro) {
                        if (resolvedNext != null) {
                            val (nextIdx, nextItem, _) = resolvedNext
                            _state.value = effectiveCur.copy(
                                sprintIndex = nextIdx,
                                sessionMicroGoal = "",
                                pendingCompletion = null
                            )
                            startTimedPhase(
                                phase = FocusPhase.FOCUSING,
                                durationSeconds = nextFocusDur,
                                taskId = nextItem.taskId,
                                taskTitle = nextItem.taskTitle,
                                resetSessionCount = false,
                                clearSprintQueue = false
                            )
                        } else {
                            val resolvedBound = if (effectiveCur.boundTaskId != null) {
                                resolveRunnableBoundTask(
                                    boundTaskId = effectiveCur.boundTaskId,
                                    boundTaskTitle = effectiveCur.boundTaskTitle,
                                    fallbackToFreeOnLocked = true
                                )
                            } else null
                            if (sessionGeneration.get() != completionGen) return@launch
                            val targetId = if (resolvedBound != null) resolvedBound.taskId else effectiveCur.boundTaskId
                            val targetTitle = if (resolvedBound != null) resolvedBound.taskTitle else effectiveCur.boundTaskTitle
                            startTimedPhase(FocusPhase.FOCUSING, nextFocusDur, targetId, targetTitle, false)
                            resolvedBound?.unboundNotice?.let { showSprintToast(it) }
                        }
                    } else {
                        enterPendingCompletion(
                            cur = effectiveCur,
                            completion = FocusPhaseCompletion(
                                completedPhase = cur.phase,
                                suggestedNextPhase = FocusPhase.FOCUSING,
                                suggestedNextDurationSeconds = nextFocusDur,
                                hasNextSprintTask = nextSprint != null,
                                nextSprintTaskTitle = nextSprint?.taskTitle,
                                completedAtMillis = now
                            )
                        )
                    }
                }
                FocusPhase.COUNTDOWN -> {
                    val cdEntity = FocusSessionEntity(
                        mode = 2,
                        taskId = cur.boundTaskId,
                        taskTitleSnapshot = cur.boundTaskTitle,
                        startedAt = phaseStartedWallMs,
                        finishedAt = now,
                        effectiveSeconds = effectiveSecs,
                        completed = true
                    )
                    val insertedId = repository.recordFocusSession(cdEntity)
                    lastCompletedSessionEntity = cdEntity.copy(id = insertedId)
                    val stakeMsg = settleStakeOnCompletion(cur.activeStakeBeans, effectiveSecs, p.stakeRecoveryPoolBeans)
                    if (sessionGeneration.get() != completionGen) return@launch
                    if (cur.isMicroStart) {
                        val pomoDur = p.focusPomodoroMinutes * 60
                        postCompletionNotification(
                            title = "5 分钟微启动达成！",
                            body = "最难的起步已经跨过了，顺势开启 ${p.focusPomodoroMinutes} 分钟番茄钟吗？",
                            suggestedNextPhaseLabel = "继续专注"
                        )
                        enterPendingCompletion(
                            cur = cur.copy(activeStakeBeans = 0, lastStakeOutcomeMessage = stakeMsg),
                            completion = FocusPhaseCompletion(
                                completedPhase = FocusPhase.COUNTDOWN,
                                suggestedNextPhase = FocusPhase.FOCUSING,
                                suggestedNextDurationSeconds = pomoDur,
                                isMicroStart = true,
                                completedAtMillis = now,
                                lastCompletedEffectiveSeconds = effectiveSecs
                            )
                        )
                    } else {
                        postCompletionNotification(
                            title = "倒计时结束",
                            body = "本次专注时长已自动记录"
                        )
                        enterPendingCompletion(
                            cur = cur.copy(activeStakeBeans = 0, lastStakeOutcomeMessage = stakeMsg),
                            completion = FocusPhaseCompletion(
                                completedPhase = FocusPhase.COUNTDOWN,
                                suggestedNextPhase = null,
                                suggestedNextDurationSeconds = 0,
                                isMicroStart = false,
                                completedAtMillis = now,
                                lastCompletedEffectiveSeconds = effectiveSecs
                            )
                        )
                    }
                }
                else -> stopAndReset(recordAsCompleted = false)
            }
            } finally {
                if (sessionGeneration.get() == completionGen) {
                    phaseCompleting = false
                }
            }
        }
    }

    private suspend fun redeemRecoveryPoolIfQualified(effectiveSecs: Int): Int {
        if (effectiveSecs < 600) return 0
        val existingPool = prefs.getSnapshot().stakeRecoveryPoolBeans
        if (existingPool <= 0) return 0
        return prefs.redeemStakeRecoveryPool()
    }

    private suspend fun settleStakeOnCompletion(
        activeStake: Int,
        effectiveSecs: Int,
        existingRecoveryPool: Int
    ): String? {
        val parts = mutableListOf<String>()
        if (activeStake > 0) {
            val bonus = (activeStake + 1) / 2
            prefs.addStakeBonusBeans(bonus)
            parts.add("🎯 押注 $activeStake 豆通关，额外奖励 +$bonus 拾光豆")
        }
        if (existingRecoveryPool > 0 && effectiveSecs >= 600) {
            val redeemed = prefs.redeemStakeRecoveryPool()
            if (redeemed > 0) {
                parts.add("🌱 已自动赎回待赎回池的 $redeemed 颗拾光豆")
            }
        }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    private fun enterPendingCompletion(cur: FocusUiState, completion: FocusPhaseCompletion) {
        phaseCompleting = false
        _state.value = cur.copy(
            isPaused = true,
            displaySeconds = 0,
            pendingCompletion = completion
        )
        runCatching { context.stopService(Intent(context, FocusForegroundService::class.java)) }
        onWidgetTick()
    }

    private fun triggerCompletionVibration(completedPhase: FocusPhase) {
        runCatching {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator == null || !vibrator.hasVibrator()) return

            // Distinct tactile signatures: 3-pulse celebratory pattern for focus/countdown; 2-pulse gentle nudge for break
            val isBreak = completedPhase == FocusPhase.SHORT_BREAK || completedPhase == FocusPhase.LONG_BREAK
            val timings = if (isBreak) longArrayOf(0, 220, 150, 280) else longArrayOf(0, 260, 140, 260, 140, 420)
            val amplitudes = if (isBreak) intArrayOf(0, 190, 0, 230) else intArrayOf(0, 210, 0, 230, 0, 255)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val effect = if (vibrator.hasAmplitudeControl()) {
                    VibrationEffect.createWaveform(timings, amplitudes, -1)
                } else {
                    VibrationEffect.createWaveform(timings, -1)
                }
                val attrs = VibrationAttributes.Builder()
                    .setUsage(VibrationAttributes.USAGE_ALARM)
                    .build()
                vibrator.vibrate(effect, attrs)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = if (vibrator.hasAmplitudeControl()) {
                    VibrationEffect.createWaveform(timings, amplitudes, -1)
                } else {
                    VibrationEffect.createWaveform(timings, -1)
                }
                @Suppress("DEPRECATION")
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                @Suppress("DEPRECATION")
                vibrator.vibrate(effect, attrs)
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(timings, -1)
            }
        }
    }

    private fun postCompletionNotification(
        title: String,
        body: String,
        suggestedNextPhaseLabel: String? = null,
        hasNextSprintTask: Boolean = false
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        NotificationChannels.ensureAll(context)
        val pi = PendingIntent.getActivity(
            context,
            FOCUS_COMPLETE_NOTIFICATION_ID,
            DeepLinkRouter.createLaunchIntent(context, DeepLinkRouter.ROUTE_FOCUS),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(context, NotificationChannels.FOCUS_COMPLETE)
            .setSmallIcon(R.drawable.ic_notif_focus)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(pi)

        if (hasNextSprintTask) {
            val sprintPi = buildFocusActionPendingIntent(
                context = context,
                action = FocusNotificationActionReceiver.ACTION_ADVANCE_SPRINT,
                requestCode = 9017
            )
            builder.addAction(0, "连跑下一项", sprintPi)
        }
        if (!suggestedNextPhaseLabel.isNullOrBlank()) {
            val nextPi = buildFocusActionPendingIntent(
                context = context,
                action = FocusNotificationActionReceiver.ACTION_START_NEXT,
                requestCode = 9014
            )
            val dismissPi = buildFocusActionPendingIntent(
                context = context,
                action = FocusNotificationActionReceiver.ACTION_DISMISS_COMPLETION,
                requestCode = 9015
            )
            val actionLabel = if (suggestedNextPhaseLabel.startsWith("连跑") || suggestedNextPhaseLabel.startsWith("继续")) {
                suggestedNextPhaseLabel
            } else {
                "开始$suggestedNextPhaseLabel"
            }
            builder.addAction(0, actionLabel, nextPi)
            builder.addAction(0, "结束本轮", dismissPi)
        }

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.notify(FOCUS_COMPLETE_NOTIFICATION_ID, builder.build())
    }

    private fun cancelCompletionAlert() {
        runCatching {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.cancel()
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(FOCUS_COMPLETE_NOTIFICATION_ID)
        }
    }

    private fun stopAndReset(recordAsCompleted: Boolean): Job {
        val resetGen = sessionGeneration.incrementAndGet()
        phaseCompleting = false
        val cur = _state.value
        val activeMs = if (cur.isPaused) accumulatedActiveMs
        else accumulatedActiveMs + (SystemClock.elapsedRealtime() - lastResumeElapsedMs).coerceAtLeast(0L)
        val activeSecs = (activeMs / 1000L).toInt()
        val startedWall = phaseStartedWallMs
        val finishedWall = System.currentTimeMillis()
        lastCompletedSessionEntity = null

        tickJob?.cancel()
        stopBlockerMonitor()
        FocusDndController.syncDndState(context, shouldEngage = false)
        FocusBlockerDispatcher.cancelBlockAlert(context)
        cancelCompletionAlert()
        clearRuntimeSnapshot()

        val shouldMoveStake = !recordAsCompleted && cur.pendingCompletion == null && cur.activeStakeBeans > 0 &&
            (cur.phase == FocusPhase.FOCUSING || cur.phase == FocusPhase.COUNTDOWN)
        val abortStakeMsg = if (shouldMoveStake) {
            "押注的 ${cur.activeStakeBeans} 颗拾光豆已暂存至「待赎回池」，完成下一轮 10 分钟以上专注即可全额领回"
        } else {
            null
        }
        val fallbackDuration = cachedPomodoroMinutes.coerceAtLeast(1) * 60

        // Transition to IDLE and stop foreground service synchronously so an immediate new session
        // launch can never be overwritten or killed by this method's background DB coroutine.
        _state.value = FocusUiState(
            phase = FocusPhase.IDLE,
            isPaused = false,
            displaySeconds = fallbackDuration,
            totalPhaseSeconds = fallbackDuration,
            sessionPomodoros = 0,
            boundTaskId = null,
            boundTaskTitle = null,
            isMicroStart = false,
            sessionMicroGoal = "",
            sprintQueue = emptyList(),
            sprintIndex = 0,
            isWhiteNoisePlaying = cur.isWhiteNoisePlaying,
            soundTrack = cur.soundTrack,
            soundVolume = cur.soundVolume,
            secondarySoundTrack = cur.secondarySoundTrack,
            secondarySoundVolume = cur.secondarySoundVolume,
            continueSoundOutsideFullscreen = cur.continueSoundOutsideFullscreen,
            breakKeepBlocking = cur.breakKeepBlocking,
            activeStakeBeans = 0,
            lastStakeOutcomeMessage = abortStakeMsg,
            pendingCompletion = null
        )
        runCatching { context.stopService(Intent(context, FocusForegroundService::class.java)) }
        onWidgetTick()

        return scope.launch {
            var redeemedBeans = 0
            if (recordAsCompleted && activeSecs >= 5) {
                val modeInt = when (cur.phase) {
                    FocusPhase.STOPWATCH -> 1
                    FocusPhase.COUNTDOWN -> 2
                    else -> 0
                }
                repository.recordFocusSession(
                    FocusSessionEntity(
                        mode = modeInt,
                        taskId = cur.boundTaskId,
                        taskTitleSnapshot = cur.boundTaskTitle,
                        startedAt = startedWall,
                        finishedAt = finishedWall,
                        effectiveSeconds = activeSecs,
                        completed = true
                    )
                )
                redeemedBeans = redeemRecoveryPoolIfQualified(activeSecs)
            } else if (
                !recordAsCompleted &&
                cur.pendingCompletion == null &&
                (cur.phase == FocusPhase.FOCUSING || cur.phase == FocusPhase.COUNTDOWN) &&
                activeSecs >= 30
            ) {
                // Record interrupted Pomodoro / staked Countdown attempt (completed = false) for Light Scroll visual trace without inflating completed totals
                repository.recordFocusSession(
                    FocusSessionEntity(
                        mode = if (cur.phase == FocusPhase.COUNTDOWN) 2 else 0,
                        taskId = cur.boundTaskId,
                        taskTitleSnapshot = cur.boundTaskTitle,
                        startedAt = startedWall,
                        finishedAt = finishedWall,
                        effectiveSeconds = activeSecs,
                        completed = false
                    )
                )
            }
            if (shouldMoveStake) {
                prefs.moveStakeToRecoveryPool(cur.activeStakeBeans)
            }
            val p = prefs.getSnapshot()
            if (sessionGeneration.get() == resetGen && _state.value.phase == FocusPhase.IDLE) {
                val redeemMsg = if (redeemedBeans > 0) {
                    "🌱 已自动赎回待赎回池的 $redeemedBeans 颗拾光豆"
                } else {
                    _state.value.lastStakeOutcomeMessage
                }
                _state.value = _state.value.copy(
                    displaySeconds = p.focusPomodoroMinutes * 60,
                    totalPhaseSeconds = p.focusPomodoroMinutes * 60,
                    breakKeepBlocking = p.breakKeepBlockingEnabled,
                    lastStakeOutcomeMessage = redeemMsg
                )
                onWidgetTick()
            }
        }
    }

    private fun computeDisplaySeconds(phase: FocusPhase, activeMs: Long, targetMs: Long): Int {
        return if (phase == FocusPhase.STOPWATCH || phase == FocusPhase.FLOW_OVERTIME) {
            (activeMs / 1000L).toInt().coerceAtLeast(0)
        } else {
            val remMs = (targetMs - activeMs).coerceAtLeast(0L)
            ((remMs + 999L) / 1000L).toInt()
        }
    }

    private fun persistRuntimeSnapshot(synchronous: Boolean = false) {
        val cur = _state.value
        if (cur.phase == FocusPhase.IDLE) {
            clearRuntimeSnapshot(synchronous)
            return
        }
        val editor = runtimePrefs.edit()
            .putString(KEY_PHASE, cur.phase.name)
            .putBoolean(KEY_IS_PAUSED, cur.isPaused)
            .putLong(KEY_PHASE_STARTED_WALL, phaseStartedWallMs)
            .putLong(KEY_ACCUMULATED_ACTIVE_MS, accumulatedActiveMs)
            .putLong(KEY_LAST_RESUME_WALL, lastResumeWallMs)
            .putLong(KEY_TARGET_DURATION_MS, targetDurationMs)
            .putInt(KEY_TOTAL_PHASE_SECONDS, cur.totalPhaseSeconds)
            .putInt(KEY_SESSION_POMODOROS, cur.sessionPomodoros)
            .putLong(KEY_BOUND_TASK_ID, cur.boundTaskId ?: -1L)
            .putString(KEY_BOUND_TASK_TITLE, cur.boundTaskTitle)
            .putBoolean(KEY_IS_MICRO_START, cur.isMicroStart)
            .putString(KEY_SESSION_MICRO_GOAL, cur.sessionMicroGoal)
            .putString(KEY_SPRINT_QUEUE_JSON, serializeSprintQueue(cur.sprintQueue))
            .putInt(KEY_SPRINT_INDEX, cur.sprintIndex)
            .putInt(KEY_FLOW_BASE_SECONDS, cur.flowBaseSeconds)
            .putLong(
                KEY_FLOW_BASE_SESSION_ID,
                if (cur.phase == FocusPhase.FLOW_OVERTIME) {
                    lastCompletedSessionEntity?.id ?: restoredFlowBaseSessionId
                } else 0L
            )
            .putInt(KEY_ACTIVE_STAKE_BEANS, cur.activeStakeBeans)
        if (synchronous) editor.commit() else editor.apply()
    }

    private fun clearRuntimeSnapshot(synchronous: Boolean = false) {
        val editor = runtimePrefs.edit().clear()
        if (synchronous) editor.commit() else editor.apply()
    }

    private fun restoreRuntimeSnapshot() {
        val phaseName = runtimePrefs.getString(KEY_PHASE, null) ?: return
        val phase = runCatching { FocusPhase.valueOf(phaseName) }.getOrNull() ?: return
        if (phase == FocusPhase.IDLE) {
            clearRuntimeSnapshot()
            return
        }

        val savedPaused = runtimePrefs.getBoolean(KEY_IS_PAUSED, false)
        val savedStartedWall = runtimePrefs.getLong(KEY_PHASE_STARTED_WALL, System.currentTimeMillis())
        val savedAccumMs = runtimePrefs.getLong(KEY_ACCUMULATED_ACTIVE_MS, 0L).coerceAtLeast(0L)
        val savedLastResumeWall = runtimePrefs.getLong(KEY_LAST_RESUME_WALL, 0L)
        val savedTargetMs = runtimePrefs.getLong(KEY_TARGET_DURATION_MS, 25 * 60_000L).coerceAtLeast(0L)
        val savedTotalSecs = runtimePrefs.getInt(KEY_TOTAL_PHASE_SECONDS, (savedTargetMs / 1000L).toInt())
        val savedPomodoros = runtimePrefs.getInt(KEY_SESSION_POMODOROS, 0)
        val rawTaskId = runtimePrefs.getLong(KEY_BOUND_TASK_ID, -1L)
        val savedTaskId = if (rawTaskId != -1L && rawTaskId != 0L) rawTaskId else null
        val savedTaskTitle = runtimePrefs.getString(KEY_BOUND_TASK_TITLE, null)
        val savedMicroStart = runtimePrefs.getBoolean(KEY_IS_MICRO_START, false)
        val savedMicroGoal = runtimePrefs.getString(KEY_SESSION_MICRO_GOAL, "") ?: ""
        val savedSprintQueue = parseSprintQueue(runtimePrefs.getString(KEY_SPRINT_QUEUE_JSON, "[]"))
        val savedSprintIndex = runtimePrefs.getInt(KEY_SPRINT_INDEX, 0).coerceAtLeast(0)
        val savedFlowBaseSeconds = runtimePrefs.getInt(KEY_FLOW_BASE_SECONDS, 0).coerceAtLeast(0)
        val savedFlowBaseSessionId = runtimePrefs.getLong(KEY_FLOW_BASE_SESSION_ID, 0L).coerceAtLeast(0L)
        val savedStakeBeans = runtimePrefs.getInt(KEY_ACTIVE_STAKE_BEANS, 0).coerceAtLeast(0)

        phaseStartedWallMs = savedStartedWall
        targetDurationMs = savedTargetMs
        restoredFlowBaseSessionId = if (phase == FocusPhase.FLOW_OVERTIME) savedFlowBaseSessionId else 0L

        if (savedPaused) {
            accumulatedActiveMs = savedAccumMs
            lastResumeElapsedMs = 0L
            lastResumeWallMs = 0L
            val displaySecs = computeDisplaySeconds(phase, savedAccumMs, savedTargetMs)
            _state.value = FocusUiState(
                phase = phase,
                isPaused = true,
                displaySeconds = displaySecs,
                totalPhaseSeconds = savedTotalSecs,
                sessionPomodoros = savedPomodoros,
                boundTaskId = savedTaskId,
                boundTaskTitle = savedTaskTitle,
                isMicroStart = savedMicroStart,
                sessionMicroGoal = savedMicroGoal,
                sprintQueue = savedSprintQueue,
                sprintIndex = savedSprintIndex,
                flowBaseSeconds = savedFlowBaseSeconds,
                activeStakeBeans = savedStakeBeans,
                soundTrack = loadSavedSoundTrack(),
                soundVolume = loadSavedSoundVolume(),
                continueSoundOutsideFullscreen = loadSavedContinueOutside()
            )
            return
        }

        // Session was actively running before process kill — account for wall-clock elapsed time
        val nowWall = System.currentTimeMillis()
        val offlineDeltaMs = if (savedLastResumeWall > 0L) (nowWall - savedLastResumeWall).coerceAtLeast(0L) else 0L
        val rawElapsedMs = savedAccumMs + offlineDeltaMs
        val totalElapsedMs = if (phase == FocusPhase.STOPWATCH || phase == FocusPhase.FLOW_OVERTIME) {
            rawElapsedMs.coerceAtMost(MAX_OFFLINE_OPEN_ENDED_MS)
        } else {
            rawElapsedMs
        }

        if (phase != FocusPhase.STOPWATCH && phase != FocusPhase.FLOW_OVERTIME && savedTargetMs > 0L && totalElapsedMs >= savedTargetMs) {
            // Immediately consume the runtime snapshot synchronously before async DB settlement so a
            // subsequent process kill or concurrent session start can never replay and double-record/double-pay.
            clearRuntimeSnapshot(synchronous = true)
            // Timed session already finished while app was killed; record completion, settle stakes,
            // and surface pendingCompletion so Pomodoro counts & Sprint queues remain intact.
            if (phase == FocusPhase.FOCUSING || phase == FocusPhase.COUNTDOWN) {
                val effectiveSecs = (savedTargetMs / 1000L).toInt().coerceAtLeast(1)
                val modeInt = if (phase == FocusPhase.COUNTDOWN) 2 else 0
                val remainingAtResumeMs = (savedTargetMs - savedAccumMs).coerceAtLeast(0L)
                val finishedWall = if (savedLastResumeWall > 0L) {
                    (savedLastResumeWall + remainingAtResumeMs)
                        .coerceAtMost(nowWall)
                        .coerceAtLeast(minOf(savedStartedWall, nowWall))
                } else {
                    (savedStartedWall + savedTargetMs).coerceAtMost(nowWall)
                }
                val newPomodoros = if (phase == FocusPhase.FOCUSING) savedPomodoros + 1 else savedPomodoros
                val restoredCur = FocusUiState(
                    phase = phase,
                    isPaused = false,
                    displaySeconds = 0,
                    totalPhaseSeconds = savedTotalSecs,
                    sessionPomodoros = newPomodoros,
                    boundTaskId = savedTaskId,
                    boundTaskTitle = savedTaskTitle,
                    isMicroStart = savedMicroStart,
                    sessionMicroGoal = savedMicroGoal,
                    sprintQueue = savedSprintQueue,
                    sprintIndex = savedSprintIndex,
                    flowBaseSeconds = 0,
                    activeStakeBeans = 0,
                    soundTrack = loadSavedSoundTrack(),
                    soundVolume = loadSavedSoundVolume(),
                    continueSoundOutsideFullscreen = loadSavedContinueOutside()
                )
                val restoreGen = sessionGeneration.get()
                phaseCompleting = true
                scope.launch {
                    try {
                        val existing = repository.findCompletedFocusSession(
                            mode = modeInt,
                            startedAt = savedStartedWall,
                            finishedAt = finishedWall
                        )
                        val entity: FocusSessionEntity
                        val stakeMsg: String?
                        if (existing != null) {
                            entity = existing
                            stakeMsg = null
                        } else {
                            val newEntity = FocusSessionEntity(
                                mode = modeInt,
                                taskId = savedTaskId,
                                taskTitleSnapshot = savedTaskTitle,
                                startedAt = savedStartedWall,
                                finishedAt = finishedWall,
                                effectiveSeconds = effectiveSecs,
                                completed = true
                            )
                            val insertedId = repository.recordFocusSession(newEntity)
                            entity = newEntity.copy(id = insertedId)
                            val p = prefs.getSnapshot()
                            stakeMsg = settleStakeOnCompletion(savedStakeBeans, effectiveSecs, p.stakeRecoveryPoolBeans)
                        }
                        val p = prefs.getSnapshot()
                        if (sessionGeneration.get() == restoreGen) {
                            lastCompletedSessionEntity = entity
                            val completion = if (phase == FocusPhase.FOCUSING) {
                                val isLong = newPomodoros % p.focusLongBreakInterval.coerceAtLeast(1) == 0
                                val nextBreakPhase = if (isLong) FocusPhase.LONG_BREAK else FocusPhase.SHORT_BREAK
                                val nextBreakDur = if (isLong) p.focusLongBreakMinutes * 60 else p.focusShortBreakMinutes * 60
                                FocusPhaseCompletion(
                                    completedPhase = FocusPhase.FOCUSING,
                                    suggestedNextPhase = nextBreakPhase,
                                    suggestedNextDurationSeconds = nextBreakDur,
                                    hasNextSprintTask = restoredCur.hasNextSprintItem,
                                    nextSprintTaskTitle = restoredCur.nextSprintItem?.taskTitle,
                                    completedAtMillis = finishedWall,
                                    lastCompletedEffectiveSeconds = effectiveSecs
                                )
                            } else if (savedMicroStart) {
                                FocusPhaseCompletion(
                                    completedPhase = FocusPhase.COUNTDOWN,
                                    suggestedNextPhase = FocusPhase.FOCUSING,
                                    suggestedNextDurationSeconds = p.focusPomodoroMinutes * 60,
                                    isMicroStart = true,
                                    completedAtMillis = finishedWall,
                                    lastCompletedEffectiveSeconds = effectiveSecs
                                )
                            } else {
                                FocusPhaseCompletion(
                                    completedPhase = FocusPhase.COUNTDOWN,
                                    suggestedNextPhase = null,
                                    suggestedNextDurationSeconds = 0,
                                    isMicroStart = false,
                                    completedAtMillis = finishedWall,
                                    lastCompletedEffectiveSeconds = effectiveSecs
                                )
                            }
                            enterPendingCompletion(
                                cur = restoredCur.copy(lastStakeOutcomeMessage = stakeMsg),
                                completion = completion
                            )
                        }
                        onWidgetTick()
                    } finally {
                        if (sessionGeneration.get() == restoreGen) {
                            phaseCompleting = false
                        }
                    }
                }
            } else if (phase == FocusPhase.SHORT_BREAK || phase == FocusPhase.LONG_BREAK) {
                val finishedWall = (savedStartedWall + savedTargetMs).coerceAtMost(nowWall)
                val restoredCur = FocusUiState(
                    phase = phase,
                    isPaused = false,
                    displaySeconds = 0,
                    totalPhaseSeconds = savedTotalSecs,
                    sessionPomodoros = savedPomodoros,
                    boundTaskId = savedTaskId,
                    boundTaskTitle = savedTaskTitle,
                    isMicroStart = false,
                    sessionMicroGoal = savedMicroGoal,
                    sprintQueue = savedSprintQueue,
                    sprintIndex = savedSprintIndex,
                    flowBaseSeconds = 0,
                    activeStakeBeans = 0,
                    soundTrack = loadSavedSoundTrack(),
                    soundVolume = loadSavedSoundVolume(),
                    continueSoundOutsideFullscreen = loadSavedContinueOutside()
                )
                val restoreGen = sessionGeneration.get()
                phaseCompleting = true
                scope.launch {
                    try {
                        val p = prefs.getSnapshot()
                        val hadPendingSprint = restoredCur.nextSprintItem != null
                        val resolvedNext = if (hadPendingSprint) {
                            withContext(Dispatchers.IO) {
                                findNextRunnableSprintItem(restoredCur.sprintQueue, restoredCur.sprintIndex + 1)
                            }
                        } else null
                        if (sessionGeneration.get() == restoreGen) {
                            val sprintExhausted = hadPendingSprint && resolvedNext == null
                            if (sprintExhausted) {
                                _state.value = restoredCur.copy(
                                    sprintQueue = emptyList(),
                                    sprintIndex = 0,
                                    breakKeepBlocking = p.breakKeepBlockingEnabled
                                )
                                phaseCompleting = false
                                stopAndReset(recordAsCompleted = false)
                                showSprintToast("剩余连跑任务均已完成、归档或受前置任务锁定，连跑已结束")
                            } else {
                                enterPendingCompletion(
                                    cur = restoredCur.copy(breakKeepBlocking = p.breakKeepBlockingEnabled),
                                    completion = FocusPhaseCompletion(
                                        completedPhase = phase,
                                        suggestedNextPhase = FocusPhase.FOCUSING,
                                        suggestedNextDurationSeconds = p.focusPomodoroMinutes * 60,
                                        hasNextSprintTask = resolvedNext != null,
                                        nextSprintTaskTitle = resolvedNext?.second?.taskTitle,
                                        completedAtMillis = finishedWall
                                    )
                                )
                            }
                        }
                        onWidgetTick()
                    } finally {
                        if (sessionGeneration.get() == restoreGen) {
                            phaseCompleting = false
                        }
                    }
                }
            }
            return
        }

        accumulatedActiveMs = totalElapsedMs
        lastResumeElapsedMs = SystemClock.elapsedRealtime()
        lastResumeWallMs = nowWall
        val displaySecs = computeDisplaySeconds(phase, totalElapsedMs, savedTargetMs)
        _state.value = FocusUiState(
            phase = phase,
            isPaused = false,
            displaySeconds = displaySecs,
            totalPhaseSeconds = savedTotalSecs,
            sessionPomodoros = savedPomodoros,
            boundTaskId = savedTaskId,
            boundTaskTitle = savedTaskTitle,
            isMicroStart = savedMicroStart,
            sessionMicroGoal = savedMicroGoal,
            sprintQueue = savedSprintQueue,
            sprintIndex = savedSprintIndex,
            flowBaseSeconds = savedFlowBaseSeconds,
            activeStakeBeans = savedStakeBeans,
            soundTrack = loadSavedSoundTrack(),
            soundVolume = loadSavedSoundVolume(),
            continueSoundOutsideFullscreen = loadSavedContinueOutside()
        )
        persistRuntimeSnapshot()
        startForegroundAndTick()
    }

    private fun serializeSprintQueue(queue: List<SprintQueueItem>): String {
        val arr = org.json.JSONArray()
        queue.forEach { item ->
            arr.put(
                org.json.JSONObject().apply {
                    put("taskId", item.taskId)
                    put("taskTitle", item.taskTitle)
                }
            )
        }
        return arr.toString()
    }

    private fun parseSprintQueue(raw: String?): List<SprintQueueItem> {
        if (raw.isNullOrBlank() || raw == "[]") return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optLong("taskId", -1L)
                    val title = o.optString("taskTitle", "")
                    if ((id > 0L || com.example.core.FocusGoalFilter.isEncodedSubtaskFocusId(id)) && title.isNotBlank()) {
                        add(SprintQueueItem(id, title))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private val cachedNotificationManager: NotificationManager? by lazy {
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    }

    private fun updateServiceNotification() {
        val nm = cachedNotificationManager ?: return
        val st = _state.value
        if (st.phase == FocusPhase.IDLE) {
            nm.cancel(FocusForegroundService.NOTIFICATION_ID)
            return
        }
        nm.notify(FocusForegroundService.NOTIFICATION_ID, buildFocusNotification(context, st))
    }

    companion object {
        private const val FOCUS_COMPLETE_NOTIFICATION_ID = 9002
        private const val RUNTIME_PREFS_NAME = "shicheng_focus_runtime"
        internal const val SOUND_PREFS_NAME = "shicheng_focus_sound"
        internal const val KEY_SOUND_TRACK_ID = "sound_track_id"
        internal const val KEY_SOUND_VOLUME = "sound_volume"
        internal const val KEY_SOUND_CONTINUE_OUTSIDE = "sound_continue_outside"
        internal const val DEFAULT_SOUND_VOLUME = 0.72f
        private const val KEY_PHASE = "phase"
        private const val KEY_IS_PAUSED = "is_paused"
        private const val KEY_PHASE_STARTED_WALL = "phase_started_wall_ms"
        private const val KEY_ACCUMULATED_ACTIVE_MS = "accumulated_active_ms"
        private const val KEY_LAST_RESUME_WALL = "last_resume_wall_ms"
        private const val KEY_TARGET_DURATION_MS = "target_duration_ms"
        private const val KEY_TOTAL_PHASE_SECONDS = "total_phase_seconds"
        private const val KEY_SESSION_POMODOROS = "session_pomodoros"
        private const val KEY_BOUND_TASK_ID = "bound_task_id"
        private const val KEY_BOUND_TASK_TITLE = "bound_task_title"
        private const val KEY_IS_MICRO_START = "is_micro_start"
        private const val KEY_SESSION_MICRO_GOAL = "session_micro_goal"
        private const val KEY_SPRINT_QUEUE_JSON = "sprint_queue_json"
        private const val KEY_SPRINT_INDEX = "sprint_index"
        private const val KEY_FLOW_BASE_SECONDS = "flow_base_seconds"
        private const val KEY_FLOW_BASE_SESSION_ID = "flow_base_session_id"
        private const val KEY_ACTIVE_STAKE_BEANS = "active_stake_beans"
        private const val MAX_OFFLINE_OPEN_ENDED_MS = 12L * 3600_000L

        @Volatile
        private var channelsEnsured = false
        private val actionPendingIntentCache = java.util.concurrent.ConcurrentHashMap<Int, PendingIntent>()
        @Volatile
        private var cachedContentPendingIntent: PendingIntent? = null

        private fun getFocusContentPendingIntent(context: Context): PendingIntent {
            cachedContentPendingIntent?.let { return it }
            val appCtx = context.applicationContext
            val pi = PendingIntent.getActivity(
                appCtx,
                9001,
                DeepLinkRouter.createLaunchIntent(appCtx, DeepLinkRouter.ROUTE_FOCUS),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            cachedContentPendingIntent = pi
            return pi
        }

        fun buildFocusActionPendingIntent(
            context: Context,
            action: String,
            requestCode: Int
        ): PendingIntent {
            actionPendingIntentCache[requestCode]?.let { return it }
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, FocusNotificationActionReceiver::class.java).apply {
                this.action = action
            }
            val pi = PendingIntent.getBroadcast(
                appCtx,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            actionPendingIntentCache[requestCode] = pi
            return pi
        }

        fun buildFocusNotification(context: Context, st: FocusUiState): Notification {
            if (!channelsEnsured) {
                NotificationChannels.ensureAll(context)
                channelsEnsured = true
            }
            val contentTitle = st.boundTaskTitle
                ?.takeIf { it.isNotBlank() }
                ?.let { "拾程专注 · $it" }
                ?: "拾程 · 专注"
            val isRunning = st.phase != FocusPhase.IDLE && !st.isPaused
            val isCountUp = st.phase == FocusPhase.STOPWATCH || st.phase == FocusPhase.FLOW_OVERTIME
            val contentText = if (isRunning) {
                when (st.phase) {
                    FocusPhase.STOPWATCH -> "正计时进行中"
                    FocusPhase.FLOW_OVERTIME -> "心流顺延进行中"
                    else -> "${st.phase.label}进行中"
                }
            } else {
                when (st.phase) {
                    FocusPhase.STOPWATCH -> "正计时 ${st.formattedTime()}（已暂停）"
                    FocusPhase.FLOW_OVERTIME -> "心流顺延 ${st.formattedTime()}（已暂停）"
                    else -> "${st.phase.label} 剩余 ${st.formattedTime()}（已暂停）"
                }
            }
            val pi = getFocusContentPendingIntent(context)
            val builder = NotificationCompat.Builder(context, NotificationChannels.FOCUS)
                .setSmallIcon(R.drawable.ic_notif_focus)
                .setContentTitle(contentTitle)
                .setContentText(contentText)
                .setOngoing(!st.isPaused)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setContentIntent(pi)

            if (isRunning) {
                val nowWall = System.currentTimeMillis()
                val chronometerWhen = if (isCountUp) {
                    nowWall - st.displaySeconds * 1000L
                } else {
                    nowWall + st.displaySeconds * 1000L
                }
                builder.setShowWhen(true)
                    .setWhen(chronometerWhen)
                    .setUsesChronometer(true)
                    .setChronometerCountDown(!isCountUp)
            } else {
                builder.setShowWhen(false)
                    .setUsesChronometer(false)
            }

            if (st.phase != FocusPhase.IDLE) {
                val togglePi = buildFocusActionPendingIntent(
                    context = context,
                    action = FocusNotificationActionReceiver.ACTION_TOGGLE_PAUSE,
                    requestCode = 9011
                )
                builder.addAction(0, if (st.isPaused) "继续" else "暂停", togglePi)

                val isStakedCountdown = st.phase == FocusPhase.COUNTDOWN && st.activeStakeBeans > 0
                when {
                    st.phase == FocusPhase.SHORT_BREAK || st.phase == FocusPhase.LONG_BREAK -> {
                        val skipPi = buildFocusActionPendingIntent(
                            context = context,
                            action = FocusNotificationActionReceiver.ACTION_SKIP_BREAK,
                            requestCode = 9012
                        )
                        builder.addAction(0, "跳过休息", skipPi)
                        val finishPi = buildFocusActionPendingIntent(
                            context = context,
                            action = FocusNotificationActionReceiver.ACTION_FINISH,
                            requestCode = 9013
                        )
                        builder.addAction(0, "结束", finishPi)
                    }
                    st.phase == FocusPhase.FOCUSING || isStakedCountdown -> {
                        val elapsedSecs = (st.totalPhaseSeconds - st.displaySeconds).coerceAtLeast(0)
                        if (elapsedSecs >= 60) {
                            val completeEarlyPi = buildFocusActionPendingIntent(
                                context = context,
                                action = FocusNotificationActionReceiver.ACTION_COMPLETE_EARLY,
                                requestCode = 9016
                            )
                            builder.addAction(0, "提前完成", completeEarlyPi)
                        }
                        if (st.activeStakeBeans > 0) {
                            // Staked sessions require explicit in-app confirmation so users never silently forfeit beans from the notification shade
                            builder.addAction(0, "结束", pi)
                        } else {
                            val abortPi = buildFocusActionPendingIntent(
                                context = context,
                                action = FocusNotificationActionReceiver.ACTION_FINISH,
                                requestCode = 9013
                            )
                            builder.addAction(0, "放弃", abortPi)
                        }
                    }
                    st.phase == FocusPhase.FLOW_OVERTIME -> {
                        val settlePi = buildFocusActionPendingIntent(
                            context = context,
                            action = FocusNotificationActionReceiver.ACTION_FINISH,
                            requestCode = 9013
                        )
                        builder.addAction(0, "结算心流", settlePi)
                    }
                    st.phase == FocusPhase.COUNTDOWN -> {
                        val elapsedSecs = (st.totalPhaseSeconds - st.displaySeconds).coerceAtLeast(0)
                        val finishPi = buildFocusActionPendingIntent(
                            context = context,
                            action = FocusNotificationActionReceiver.ACTION_FINISH,
                            requestCode = 9013
                        )
                        builder.addAction(0, if (elapsedSecs >= 60) "结束并记录" else "结束", finishPi)
                    }
                    else -> {
                        val finishPi = buildFocusActionPendingIntent(
                            context = context,
                            action = FocusNotificationActionReceiver.ACTION_FINISH,
                            requestCode = 9013
                        )
                        builder.addAction(0, "结束并记录", finishPi)
                    }
                }
            }
            return builder.build()
        }
    }
}

class FocusNotificationActionReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? ShichengApp ?: return
        val engine = app.container.focusEngine
        val action = intent.action ?: return
        if (action == ACTION_TOGGLE_PAUSE) {
            val st = engine.state.value
            if (st.phase != FocusPhase.IDLE && st.pendingCompletion == null) {
                if (st.isPaused) engine.resume() else engine.pause()
            }
            return
        }
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                kotlinx.coroutines.withTimeoutOrNull(8_500L) {
                    when (action) {
                        ACTION_SKIP_BREAK -> engine.skipBreakAndWait()
                        ACTION_COMPLETE_EARLY -> engine.completePomodoroEarlyAndWait(notifyCompletion = true)
                        ACTION_FINISH -> engine.finishEarlyAndWait()
                        ACTION_START_NEXT -> engine.confirmStartNextPhaseAndWait()
                        ACTION_ADVANCE_SPRINT -> engine.advanceSprintToNextAndWait()
                        ACTION_DISMISS_COMPLETION -> engine.dismissCompletionAndResetAndWait()
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE_PAUSE = "com.example.shicheng.ACTION_FOCUS_TOGGLE_PAUSE"
        const val ACTION_SKIP_BREAK = "com.example.shicheng.ACTION_FOCUS_SKIP_BREAK"
        const val ACTION_COMPLETE_EARLY = "com.example.shicheng.ACTION_FOCUS_COMPLETE_EARLY"
        const val ACTION_FINISH = "com.example.shicheng.ACTION_FOCUS_FINISH"
        const val ACTION_START_NEXT = "com.example.shicheng.ACTION_FOCUS_START_NEXT"
        const val ACTION_ADVANCE_SPRINT = "com.example.shicheng.ACTION_FOCUS_ADVANCE_SPRINT"
        const val ACTION_DISMISS_COMPLETION = "com.example.shicheng.ACTION_FOCUS_DISMISS_COMPLETION"
    }
}

class FocusForegroundService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = applicationContext as? ShichengApp
        val st = app?.container?.focusEngine?.state?.value
        val notification = FocusEngine.buildFocusNotification(
            this,
            st ?: FocusUiState(phase = FocusPhase.FOCUSING)
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        if (st == null || st.phase == FocusPhase.IDLE) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val app = applicationContext as? ShichengApp
        val engine = app?.container?.focusEngine
        engine?.onAppTaskRemoved()
        // If paused when swiped from recents, stop foreground service cleanly while keeping persisted progress
        if (engine?.state?.value?.isPaused == true) {
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    companion object {
        const val NOTIFICATION_ID = 9001
    }
}
