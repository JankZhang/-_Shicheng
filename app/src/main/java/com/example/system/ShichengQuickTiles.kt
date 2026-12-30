package com.example.system

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.R
import com.example.ShichengApp
import com.example.core.DeepLinkRouter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Quick Settings Tile 1: 「快速专注」
 * - Displays live Focus timer state & remaining time when control center is open.
 * - One tap toggles Start Pomodoro / Pause / Resume / Start Suggested Next Phase.
 */
class FocusQuickTileService : TileService() {

    private var listeningScope: CoroutineScope? = null
    private val actionScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectJob: Job? = null
    private var pendingClickJob: Job? = null
    private var lastRenderedState: Int = -1
    private var lastRenderedSubtitle: String? = null

    private val cachedIcon: Icon by lazy { Icon.createWithResource(this, R.drawable.ic_notif_focus) }
    private val cachedLabel: String by lazy { getString(R.string.qs_tile_focus) }

    override fun onStartListening() {
        super.onStartListening()
        lastRenderedState = -1
        lastRenderedSubtitle = null
        val app = applicationContext as? ShichengApp ?: run {
            renderTile(FocusUiState())
            return
        }
        val engine = app.container.focusEngine
        renderTile(engine.state.value)

        collectJob?.cancel()
        listeningScope?.cancel()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        listeningScope = scope
        collectJob = scope.launch {
            engine.state.collect { st ->
                renderTile(st)
            }
        }
    }

    override fun onStopListening() {
        collectJob?.cancel()
        collectJob = null
        listeningScope?.cancel()
        listeningScope = null
        super.onStopListening()
    }

    override fun onDestroy() {
        collectJob?.cancel()
        listeningScope?.cancel()
        pendingClickJob?.cancel()
        actionScope.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        if (pendingClickJob?.isActive == true) return
        val app = applicationContext as? ShichengApp ?: return
        val engine = app.container.focusEngine
        val st = engine.state.value
        when {
            st.phase == FocusPhase.IDLE -> {
                val boundId = st.boundTaskId
                if (boundId != null) {
                    // Run on actionScope so collapsing the notification shade (onStopListening) does not abort focus launch
                    pendingClickJob = actionScope.launch {
                        val resolved = engine.resolveRunnableBoundTask(boundId, st.boundTaskTitle)
                        if (resolved.blockedMessage != null) {
                            android.widget.Toast.makeText(applicationContext, resolved.blockedMessage, android.widget.Toast.LENGTH_SHORT).show()
                        } else if (engine.state.value.phase == FocusPhase.IDLE) {
                            resolved.unboundNotice?.let {
                                android.widget.Toast.makeText(applicationContext, it, android.widget.Toast.LENGTH_SHORT).show()
                            }
                            engine.startPomodoro(
                                taskId = resolved.taskId,
                                taskTitle = resolved.taskTitle,
                                onStarted = { renderTile(engine.state.value) }
                            )
                            return@launch
                        }
                        renderTile(engine.state.value)
                    }
                    return
                }
                engine.startPomodoro(onStarted = { renderTile(engine.state.value) })
                return
            }
            st.pendingCompletion != null -> {
                val pending = st.pendingCompletion
                pendingClickJob = actionScope.launch {
                    if (pending.hasNextSprintTask && pending.suggestedNextPhase != FocusPhase.FOCUSING) {
                        engine.advanceSprintToNextAndWait(pending.completedAtMillis)
                    } else {
                        engine.confirmStartNextPhaseAndWait()
                    }
                    renderTile(engine.state.value)
                }
                return
            }
            st.isPaused -> engine.resume()
            else -> engine.pause()
        }
        renderTile(engine.state.value)
    }

    private fun renderTile(st: FocusUiState) {
        val tile = qsTile ?: return
        val pending = st.pendingCompletion
        val nextState: Int
        val nextSubtitle: String
        when {
            st.phase == FocusPhase.IDLE -> {
                nextState = Tile.STATE_INACTIVE
                nextSubtitle = "点击开始番茄"
            }
            pending != null -> {
                nextState = Tile.STATE_ACTIVE
                val nextLabel = pending.suggestedNextPhase?.label
                nextSubtitle = when {
                    pending.hasNextSprintTask -> "点按连跑下一项"
                    nextLabel != null -> "点按开始$nextLabel"
                    else -> "专注已完成"
                }
            }
            st.isPaused -> {
                nextState = Tile.STATE_INACTIVE
                nextSubtitle = "已暂停 · ${st.formattedTime()}"
            }
            else -> {
                nextState = Tile.STATE_ACTIVE
                nextSubtitle = "${st.phase.label} · ${st.formattedTime()}"
            }
        }

        if (nextState == lastRenderedState && nextSubtitle == lastRenderedSubtitle) return
        lastRenderedState = nextState
        lastRenderedSubtitle = nextSubtitle

        tile.icon = cachedIcon
        tile.label = cachedLabel
        tile.state = nextState
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = nextSubtitle
        }
        runCatching { tile.updateTile() }
    }

    companion object {
        fun requestSync(context: Context) {
            runCatching {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, FocusQuickTileService::class.java)
                )
            }
        }
    }
}

/**
 * Quick Settings Tile 2: 「速记任务」
 * - One tap from any app or lock screen collapses control center and jumps directly into New Task Editor.
 */
class QuickAddTaskTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile ?: return
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_quick_add)
        tile.label = getString(R.string.qs_tile_quick_add)
        tile.state = Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = "快速新建待办"
        }
        runCatching { tile.updateTile() }
    }

    override fun onClick() {
        super.onClick()
        unlockAndRun {
            val launchIntent = DeepLinkRouter.createLaunchIntent(
                context = this,
                route = DeepLinkRouter.ROUTE_TASK_EDITOR_NEW
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pi = PendingIntent.getActivity(
                    this,
                    9102,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                runCatching { startActivityAndCollapse(pi) }
            } else {
                @Suppress("DEPRECATION")
                runCatching { startActivityAndCollapse(launchIntent) }
            }
        }
    }
}
