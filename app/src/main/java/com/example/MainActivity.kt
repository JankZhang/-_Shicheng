package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.runtime.*
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.ui.ShichengViewModel
import com.example.ui.applock.AppLockOverlay
import com.example.ui.components.AppImageCache
import com.example.ui.components.ShichengMotion
import com.example.ui.navigation.ShichengRootScaffold
import com.example.ui.splash.ShichengSplashScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.ShichengTheme
import kotlinx.coroutines.launch

private enum class RootStage {
    SPLASH,
    LOCKED,
    MAIN
}

/**
 * MainActivity extends FragmentActivity so Jetpack BiometricPrompt works cleanly.
 * Implements edge-to-edge rendering, branded cold-start splash choreography + background asset prewarming,
 * App Lock lifecycle + FLAG_SECURE protection, live permission refresh on resume, and unified DeepLinks.
 */
class MainActivity : FragmentActivity() {
    private val viewModel: ShichengViewModel by viewModels()

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshPermissions()
        if (granted) {
            viewModel.showMessage("已授予通知权限")
        } else {
            viewModel.showMessage("未授予通知权限，可在设置中重新开启")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // Prewarm downsampled UI bitmaps off the Main thread during the splash animation
        lifecycleScope.launch {
            AppImageCache.prewarmCoreAssets(applicationContext)
        }

        // Check cold-start App Lock state once per ViewModel lifecycle (survives config recreations)
        if (!viewModel.coldStartLockChecked.value) {
            lifecycleScope.launch {
                val pref = viewModel.prefs.getSnapshot()
                if (pref.appLockEnabled && !viewModel.coldStartLockChecked.value) {
                    viewModel.setAppLocked(true)
                    updateSecureFlag(true)
                }
                viewModel.markColdStartLockChecked()
            }
        }

        if (savedInstanceState == null) {
            dispatchOrQueueShareIntent(intent)
        }

        setContent {
            val loadedPrefs by viewModel.appPrefsLoaded.collectAsStateWithLifecycle()
            val lockChecked by viewModel.coldStartLockChecked.collectAsStateWithLifecycle()
            val splashDone by viewModel.splashAnimationFinished.collectAsStateWithLifecycle()
            val locked by viewModel.isAppLocked.collectAsStateWithLifecycle()

            val resolvedPrefs = loadedPrefs
            val shouldSecureWindow = locked || (resolvedPrefs?.appLockEnabled == true)
            LaunchedEffect(shouldSecureWindow) {
                updateSecureFlag(shouldSecureWindow)
            }

            val stage = when {
                resolvedPrefs == null || !lockChecked || !splashDone -> RootStage.SPLASH
                locked -> RootStage.LOCKED
                else -> RootStage.MAIN
            }

            LaunchedEffect(stage) {
                if (stage == RootStage.MAIN) {
                    viewModel.consumePendingShareIntent()?.let { queued ->
                        viewModel.handleIncomingShareIntent(queued)
                    }
                }
            }

            ShichengTheme(
                themeMode = resolvedPrefs?.themeMode ?: AppThemeMode.SYSTEM,
                themeStyle = resolvedPrefs?.themeStyle ?: com.example.ui.theme.AppThemeStyle.AZURE_MIST,
                dynamicColor = resolvedPrefs?.dynamicColor ?: false
            ) {
                AnimatedContent(
                    targetState = stage,
                    transitionSpec = { ShichengMotion.sharedAxisZ(forward = true) },
                    label = "root_stage_transition"
                ) { currentStage ->
                    when (currentStage) {
                        RootStage.SPLASH -> {
                            ShichengSplashScreen(
                                onMinimumDurationFinished = {
                                    viewModel.markSplashAnimationFinished()
                                }
                            )
                        }
                        RootStage.LOCKED -> {
                            AppLockOverlay(
                                onUnlocked = { viewModel.setAppLocked(false) },
                                onDisableLockWhenUnavailable = {
                                    lifecycleScope.launch {
                                        viewModel.prefs.setAppLockEnabled(false)
                                        viewModel.setAppLocked(false)
                                    }
                                }
                            )
                        }
                        RootStage.MAIN -> {
                            ShichengRootScaffold(
                                vm = viewModel,
                                onRequestNotificationPermission = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dispatchOrQueueShareIntent(intent)
    }

    private fun dispatchOrQueueShareIntent(incoming: Intent?) {
        if (incoming == null) return
        val action = incoming.action
        val isShareAction = action == Intent.ACTION_SEND ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && action == Intent.ACTION_PROCESS_TEXT)
        val isDeepLink = com.example.core.DeepLinkRouter.parseIntent(incoming) != null
        if (!isShareAction && !isDeepLink) return

        val loaded = viewModel.appPrefsLoaded.value
        val bgAt = viewModel.backgroundedAtElapsedMs
        val needsTimeoutLock = loaded?.appLockEnabled == true && bgAt > 0L && run {
            val timeoutMs = loaded.appLockTimeoutMinutes * 60_000L
            val elapsedMs = SystemClock.elapsedRealtime() - bgAt
            timeoutMs == 0L || elapsedMs >= timeoutMs
        }
        if (needsTimeoutLock) {
            viewModel.setAppLocked(true)
            updateSecureFlag(true)
        }

        if (!viewModel.coldStartLockChecked.value || !viewModel.splashAnimationFinished.value || viewModel.isAppLocked.value || loaded == null) {
            viewModel.queuePendingShareIntent(Intent(incoming))
        } else {
            viewModel.handleIncomingShareIntent(incoming)
        }
    }

    override fun onStart() {
        super.onStart()
        val bgAt = viewModel.backgroundedAtElapsedMs
        if (bgAt > 0L) {
            val elapsedMs = SystemClock.elapsedRealtime() - bgAt
            val cachedPref = viewModel.appPrefsLoaded.value
            if (cachedPref != null) {
                if (cachedPref.appLockEnabled) {
                    val timeoutMs = cachedPref.appLockTimeoutMinutes * 60_000L
                    if (timeoutMs == 0L || elapsedMs >= timeoutMs) {
                        viewModel.setAppLocked(true)
                        updateSecureFlag(true)
                    }
                }
                viewModel.backgroundedAtElapsedMs = 0L
            } else {
                lifecycleScope.launch {
                    val pref = viewModel.prefs.getSnapshot()
                    if (pref.appLockEnabled) {
                        val timeoutMs = pref.appLockTimeoutMinutes * 60_000L
                        if (timeoutMs == 0L || elapsedMs >= timeoutMs) {
                            viewModel.setAppLocked(true)
                            updateSecureFlag(true)
                        }
                    }
                    if (viewModel.backgroundedAtElapsedMs == bgAt) {
                        viewModel.backgroundedAtElapsedMs = 0L
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        com.example.system.FocusBlockerDispatcher.cancelBlockAlert(this)
        viewModel.refreshPermissions()
        viewModel.refreshCurrentDate()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && !viewModel.isAppLocked.value) {
            viewModel.backgroundedAtElapsedMs = SystemClock.elapsedRealtime()
        }
        if (viewModel.appPrefsLoaded.value?.appLockEnabled == true) {
            updateSecureFlag(true)
        }
    }

    private fun updateSecureFlag(secure: Boolean) {
        if (secure) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}
