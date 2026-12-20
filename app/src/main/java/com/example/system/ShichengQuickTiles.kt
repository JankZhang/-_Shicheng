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

/**
 * Quick Settings Tile 1: 「快速专注」
 * - Displays live Focus timer state & remaining time when control center is open.
 * - One tap toggles Start Pomodoro / Pause / Resume / Start Suggested Next Phase.
 */
class FocusQuickTileService : TileService() {

    private var tileScope: CoroutineScope? = null
    private var collectJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        val app = applicationContext as? ShichengApp ?: run {
            renderTile(FocusUiState())
            return
        }
        val engine = app.container.focusEngine
        renderTile(engine.state.value)

        collectJob?.cancel()
        tileScope?.cancel()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        tileScope = scope
        collectJob = scope.launch {
            engine.state.collect { st ->
                renderTile(st)
            }
        }
    }

    override fun onStopListening() {
        collectJob?.cancel()
        collectJob = null
        tileScope?.cancel()
        tileScope = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val app = applicationContext as? ShichengApp ?: return
        val engine = app.container.focusEngine
        val st = engine.state.value
        when {
            st.phase == FocusPhase.IDLE -> {
                val boundId = st.boundTaskId
                if (boundId != null) {
                    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                        val lockMsg = app.container.repository.getBlockingPrerequisitesMessage(boundId)
                        CoroutineScope(Dispatchers.Main.immediate).launch {
                            if (lockMsg != null) {
                                android.widget.Toast.makeText(applicationContext, lockMsg, android.widget.Toast.LENGTH_SHORT).show()
                            } else {
                                engine.startPomodoro()
                            }
                            renderTile(engine.state.value)
                        }
                    }
                    return
                }
                engine.startPomodoro()
            }
            st.pendingCompletion != null -> engine.confirmStartNextPhase()
            st.isPaused -> engine.resume()
            else -> engine.pause()
        }
        renderTile(engine.state.value)
    }

    private fun renderTile(st: FocusUiState) {
        val tile = qsTile ?: return
        tile.icon = Icon.createWithResource(this, R.drawable.ic_notif_focus)
        tile.label = getString(R.string.qs_tile_focus)

        val pending = st.pendingCompletion
        when {
            st.phase == FocusPhase.IDLE -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "点击开始番茄"
                }
            }
            pending != null -> {
                tile.state = Tile.STATE_ACTIVE
                val nextLabel = pending.suggestedNextPhase?.label
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = if (nextLabel != null) "点按开始$nextLabel" else "专注已完成"
                }
            }
            st.isPaused -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "已暂停 · ${st.formattedTime()}"
                }
            }
            else -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "${st.phase.label} · ${st.formattedTime()}"
                }
            }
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
