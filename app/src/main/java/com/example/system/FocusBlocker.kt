package com.example.system

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.InputMethodManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import com.example.R
import com.example.ShichengApp
import com.example.core.DeepLinkRouter
import com.example.ui.theme.ShichengTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Shared 1:1 package filter between WhitelistScreen, AccessibilityService, and UsageStats monitor.
 * Guarantees ONLY launchable apps (the exact set shown in "管理白名单") can ever be blocked —
 * never system processes like "android" ("Android 系统"), keyboards/IMEs, launchers, or system dialogs.
 */
object FocusBlockerFilter {
    private const val CACHE_TTL_MS = 60_000L

    private val ALWAYS_EXEMPT_PACKAGES = setOf(
        "android",
        "com.android.systemui",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.keychain",
        "com.android.nfc",
        "com.android.bluetooth"
    )

    private val launchablePackages = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var exemptPackages: Set<String> = ALWAYS_EXEMPT_PACKAGES

    @Volatile
    private var launcherPackages: Set<String> = emptySet()

    @Volatile
    private var cacheInitialized: Boolean = false

    @Volatile
    private var lastRefreshElapsedMs: Long = 0L

    private val labelCache = ConcurrentHashMap<String, String>()
    private val nonLaunchableCache = ConcurrentHashMap<String, Boolean>()

    fun ensureInitialized(context: Context) {
        val now = SystemClock.elapsedRealtime()
        if (cacheInitialized && (now - lastRefreshElapsedMs) < CACHE_TTL_MS) return
        refreshNow(context.applicationContext)
    }

    fun refreshNow(context: Context) {
        val pm = context.packageManager
        val launchable = HashSet<String>(128)
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        runCatching {
            pm.queryIntentActivities(launcherIntent, 0).forEach { ri ->
                val pkg = ri.activityInfo?.packageName ?: return@forEach
                launchable.add(pkg)
                if (!labelCache.containsKey(pkg)) {
                    val label = ri.loadLabel(pm)?.toString()?.trim()
                    if (!label.isNullOrEmpty()) labelCache[pkg] = label
                }
            }
        }

        val exempt = HashSet<String>(ALWAYS_EXEMPT_PACKAGES)
        exempt.add(context.packageName)

        // Exempt all installed Home / Launcher apps
        val launchers = HashSet<String>()
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        runCatching {
            pm.queryIntentActivities(homeIntent, 0).forEach { ri ->
                ri.activityInfo?.packageName?.let {
                    exempt.add(it)
                    launchers.add(it)
                }
            }
        }

        // Exempt all enabled Input Methods (keyboards)
        runCatching {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.enabledInputMethodList?.forEach { info ->
                info.packageName?.let { exempt.add(it) }
            }
        }

        launchablePackages.addAll(launchable)
        launchablePackages.retainAll(launchable)
        exemptPackages = exempt
        launcherPackages = launchers
        nonLaunchableCache.clear()
        cacheInitialized = true
        lastRefreshElapsedMs = SystemClock.elapsedRealtime()
    }

    /**
     * Zero-IPC fast check for whether [pkg] should be intercepted.
     * Strictly blocks ONLY launchable apps (matching "管理白名单") that are not exempt or whitelisted.
     * Pass [allowPackageManagerIpc] = false on Main-thread Accessibility callbacks to avoid Binder IPC stalls.
     */
    fun shouldBlockPackageFast(
        context: Context,
        pkg: String,
        effectiveWhitelist: Set<String>,
        allowPackageManagerIpc: Boolean = true
    ): Boolean {
        if (pkg.isBlank() || pkg == context.packageName) return false
        if (pkg in exemptPackages) return false
        if (pkg in effectiveWhitelist) return false

        if (cacheInitialized) {
            if (pkg in launchablePackages) return true
            if (nonLaunchableCache.containsKey(pkg)) return false
            if (!allowPackageManagerIpc) return false
            val hasLauncher = runCatching { context.packageManager.getLaunchIntentForPackage(pkg) != null }
                .getOrDefault(false)
            if (hasLauncher) {
                launchablePackages.add(pkg)
                return true
            } else {
                nonLaunchableCache[pkg] = true
                return false
            }
        }

        if (pkg in ALWAYS_EXEMPT_PACKAGES) return false
        if (!allowPackageManagerIpc) return false
        val hasLauncher = runCatching { context.packageManager.getLaunchIntentForPackage(pkg) != null }
            .getOrDefault(false)
        if (!hasLauncher) {
            nonLaunchableCache[pkg] = true
            return false
        }
        launchablePackages.add(pkg)
        return true
    }

    fun isPackageKnownInCache(pkg: String): Boolean =
        cacheInitialized && (pkg in launchablePackages || pkg in exemptPackages || nonLaunchableCache.containsKey(pkg))

    /**
     * Returns true only when the user genuinely switched to Shicheng, a Home launcher,
     * or an explicitly whitelisted app (never transient system UI like notification shade/IME).
     */
    fun shouldDismissShieldForPackage(
        context: Context,
        pkg: String,
        effectiveWhitelist: Set<String>
    ): Boolean {
        if (pkg.isBlank()) return false
        if (pkg == context.packageName) return true
        if (pkg in launcherPackages) return true
        if (pkg in effectiveWhitelist && pkg !in ALWAYS_EXEMPT_PACKAGES) return true
        return false
    }

    fun getCachedLabel(context: Context, pkg: String): String? {
        labelCache[pkg]?.let { return it }
        val resolved = runCatching {
            val ai = context.packageManager.getApplicationInfo(pkg, 0)
            context.packageManager.getApplicationLabel(ai)?.toString()?.trim()
        }.getOrNull()
        if (!resolved.isNullOrEmpty()) {
            labelCache[pkg] = resolved
        }
        return resolved
    }
}

/**
 * Full-screen native WindowManager shield (TYPE_APPLICATION_OVERLAY) used whenever
 * SYSTEM_ALERT_WINDOW is granted. Guarantees instant full-screen blocking even on strict OEM ROMs
 * (OriginOS / MIUI / ColorOS) that throttle background startActivity(), without needing Accessibility!
 */
object FocusOverlayShield {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var overlayView: View? = null
    private var titleView: TextView? = null
    private var appLabelView: TextView? = null
    private var hintView: TextView? = null
    private var currentWindowManager: WindowManager? = null
    private var typefacesLoaded = false
    private var cachedKaitiBase: Typeface? = null
    private var cachedKaitiBold: Typeface = Typeface.DEFAULT_BOLD

    @Volatile
    var isShowing: Boolean = false
        private set

    private fun resolveKaitiTypefaces(appCtx: Context): Pair<Typeface?, Typeface> {
        if (!typefacesLoaded) {
            val base = runCatching {
                androidx.core.content.res.ResourcesCompat.getFont(appCtx, R.font.lxgw_wenkai)
            }.getOrNull()
            cachedKaitiBase = base
            cachedKaitiBold = if (base != null) Typeface.create(base, Typeface.BOLD) else Typeface.DEFAULT_BOLD
            typefacesLoaded = true
        }
        return cachedKaitiBase to cachedKaitiBold
    }

    fun show(context: Context, appLabel: String?) {
        if (!Settings.canDrawOverlays(context)) return
        val appCtx = context.applicationContext
        mainHandler.post {
            val focusState = (appCtx as? ShichengApp)?.container?.focusEngine?.state?.value
            if (focusState?.isBlockingEligible != true) {
                dismissInternal()
                return@post
            }
            val isBreakPhase = focusState.phase == FocusPhase.SHORT_BREAK || focusState.phase == FocusPhase.LONG_BREAK
            val titleText = if (isBreakPhase) "正在休息防干扰中" else "正在专注中"
            val labelText = if (!appLabel.isNullOrBlank()) "「$appLabel」已被屏蔽" else "该应用已被屏蔽"
            val hintText = if (focusState.breakKeepBlocking) {
                "专注暂停或整轮结束后自动解除（已开启休息仍防干扰）；白名单应用不受影响"
            } else {
                "专注暂停、休息或结束后自动解除；白名单应用不受影响"
            }
            if (overlayView != null) {
                titleView?.text = titleText
                appLabelView?.text = labelText
                hintView?.text = hintText
                return@post
            }

            val wm = appCtx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return@post
            val density = appCtx.resources.displayMetrics.density
            fun dp(v: Int): Int = (v * density).toInt()

            val root = LinearLayout(appCtx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(32), dp(48), dp(32), dp(48))
                setBackgroundColor(AndroidColor.parseColor("#F50B1224"))
                isClickable = true
                isFocusable = true
            }

            val shieldIcon = ImageView(appCtx).apply {
                setImageResource(R.drawable.ic_component_focus_blocker)
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = LinearLayout.LayoutParams(dp(76), dp(76))
                contentDescription = "专注防干扰护盾"
            }
            val (kaitiBase, kaitiBold) = resolveKaitiTypefaces(appCtx)

            val title = TextView(appCtx).apply {
                text = titleText
                setTextColor(AndroidColor.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
                typeface = kaitiBold
                gravity = Gravity.CENTER
                setPadding(0, dp(18), 0, dp(10))
            }
            val subtitle = TextView(appCtx).apply {
                text = labelText
                setTextColor(AndroidColor.parseColor("#FFF0B866"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                typeface = kaitiBold
                gravity = Gravity.CENTER
            }
            val hint = TextView(appCtx).apply {
                text = hintText
                setTextColor(AndroidColor.parseColor("#B8FFFFFF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                if (kaitiBase != null) typeface = kaitiBase
                gravity = Gravity.CENTER
                setPadding(0, dp(10), 0, dp(32))
            }
            val btnBg = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(AndroidColor.parseColor("#FF4F6AF5"))
            }
            val returnBtn = TextView(appCtx).apply {
                text = "回到专注页"
                setTextColor(AndroidColor.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                typeface = kaitiBold
                gravity = Gravity.CENTER
                background = btnBg
                setPadding(dp(24), dp(15), dp(24), dp(15))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                setOnClickListener {
                    dismiss()
                    FocusBlockerDispatcher.cancelBlockAlert(appCtx)
                    val launch = DeepLinkRouter.createLaunchIntent(appCtx, DeepLinkRouter.ROUTE_FOCUS)
                    runCatching { appCtx.startActivity(launch) }
                }
            }

            root.addView(shieldIcon)
            root.addView(title)
            root.addView(subtitle)
            root.addView(hint)
            root.addView(returnBtn)

            val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                windowType,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.CENTER
            }

            runCatching {
                wm.addView(root, params)
                overlayView = root
                titleView = title
                appLabelView = subtitle
                hintView = hint
                currentWindowManager = wm
                isShowing = true
            }
        }
    }

    fun dismiss() {
        isShowing = false
        mainHandler.post {
            dismissInternal()
        }
    }

    private fun dismissInternal() {
        isShowing = false
        val v = overlayView ?: return
        runCatching { currentWindowManager?.removeViewImmediate(v) }
        overlayView = null
        titleView = null
        appLabelView = null
        hintView = null
        currentWindowManager = null
    }
}

/**
 * Coordinates instant direct-jump interception across AccessibilityService (push) and
 * UsageStatsMonitor + SYSTEM_ALERT_WINDOW (permanent one-time grants).
 */
object FocusBlockerDispatcher {
    private const val BLOCK_ALERT_NOTIFICATION_ID = 9003
    private const val SAME_PKG_ACTIVITY_COOLDOWN_MS = 450L
    private const val SAME_PKG_NOTIF_COOLDOWN_MS = 4_000L

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var lastBlockedPkg: String? = null

    @Volatile
    private var lastBlockedAtMs: Long = 0L

    @Volatile
    private var lastNotifiedPkg: String? = null

    @Volatile
    private var lastNotifiedAtMs: Long = 0L

    @Volatile
    var isBlockedActivityVisible: Boolean = false

    private var pendingOverlayFallback: Runnable? = null

    fun dispatchBlock(
        context: Context,
        pkg: String,
        fromAccessibility: Boolean
    ) {
        val now = SystemClock.elapsedRealtime()
        val samePkg = pkg == lastBlockedPkg
        if (samePkg && (now - lastBlockedAtMs) < SAME_PKG_ACTIVITY_COOLDOWN_MS) return

        lastBlockedPkg = pkg
        lastBlockedAtMs = now

        val appCtx = context.applicationContext
        val appLabel = FocusBlockerFilter.getCachedLabel(appCtx, pkg)
        val hasOverlay = Settings.canDrawOverlays(appCtx)

        val blockIntent = Intent(appCtx, FocusBlockedActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            )
            putExtra(FocusBlockedActivity.EXTRA_BLOCKED_LABEL, appLabel)
            putExtra(FocusBlockedActivity.EXTRA_BLOCKED_PACKAGE, pkg)
        }

        // 1) Always directly jump to FocusBlockedActivity (BAL-exempt when Accessibility OR Overlay is granted)
        runCatching { appCtx.startActivity(blockIntent) }

        // 2) If Overlay permission is granted, schedule an instant 160ms check: if a strict OEM ROM
        //    blocked background startActivity, immediately cover the screen with FocusOverlayShield!
        if (hasOverlay) {
            mainHandler.post {
                pendingOverlayFallback?.let { mainHandler.removeCallbacks(it) }
                val fallback = Runnable {
                    val shichengApp = appCtx as? ShichengApp
                    val stillEligible = shichengApp?.container?.focusEngine?.state?.value?.isBlockingEligible == true
                    if (stillEligible && !isBlockedActivityVisible) {
                        FocusOverlayShield.show(appCtx, appLabel)
                    }
                }
                pendingOverlayFallback = fallback
                mainHandler.postDelayed(fallback, 160L)
            }
            return
        }

        // 3) Only fall back to heads-up notification if NEITHER Accessibility NOR Overlay is granted
        if (!fromAccessibility && !FocusBlockerAccessibilityService.isServiceConnected) {
            val shouldPostNotif = pkg != lastNotifiedPkg || (now - lastNotifiedAtMs) >= SAME_PKG_NOTIF_COOLDOWN_MS
            if (shouldPostNotif) {
                lastNotifiedPkg = pkg
                lastNotifiedAtMs = now
                postHeadsUpBlockAlert(appCtx, appLabel, blockIntent)
            }
        }
    }

    fun onBlockedActivityResumed() {
        isBlockedActivityVisible = true
        mainHandler.post {
            pendingOverlayFallback?.let { mainHandler.removeCallbacks(it) }
            pendingOverlayFallback = null
        }
        FocusOverlayShield.dismiss()
    }

    fun onBlockedActivityPaused() {
        isBlockedActivityVisible = false
    }

    fun cancelBlockAlert(context: Context) {
        lastBlockedPkg = null
        lastBlockedAtMs = 0L
        lastNotifiedPkg = null
        lastNotifiedAtMs = 0L
        mainHandler.post {
            pendingOverlayFallback?.let { mainHandler.removeCallbacks(it) }
            pendingOverlayFallback = null
        }
        FocusOverlayShield.dismiss()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancel(BLOCK_ALERT_NOTIFICATION_ID)
    }

    private fun postHeadsUpBlockAlert(context: Context, appLabel: String?, blockIntent: Intent) {
        NotificationChannels.ensureAll(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val contentPi = PendingIntent.getActivity(
            context,
            BLOCK_ALERT_NOTIFICATION_ID,
            blockIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val focusPi = PendingIntent.getActivity(
            context,
            BLOCK_ALERT_NOTIFICATION_ID + 1,
            DeepLinkRouter.createLaunchIntent(context, DeepLinkRouter.ROUTE_FOCUS),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val labelText = if (!appLabel.isNullOrBlank()) "「$appLabel」不在专注白名单中" else "当前应用不在专注白名单中"
        val builder = NotificationCompat.Builder(context, NotificationChannels.FOCUS_BLOCK_ALERT)
            .setSmallIcon(R.drawable.ic_notif_blocker)
            .setContentTitle("正在专注中 · 请回到任务")
            .setContentText("$labelText（开启「显示在其他应用上层」可直接拦截跳转）")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .addAction(0, "回到专注", focusPi)
        val canUseFsi = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || nm.canUseFullScreenIntent()
        if (canUseFsi) {
            builder.setFullScreenIntent(contentPi, true)
        }
        runCatching { nm.notify(BLOCK_ALERT_NOTIFICATION_ID, builder.build()) }
    }
}

/**
 * Persistent foreground-app monitor backed by UsageStatsManager (PACKAGE_USAGE_STATS).
 * Unlike AccessibilityService on OEM ROMs (OriginOS/MIUI/ColorOS), Usage Access stays
 * permanently granted after a single user authorization — surviving recents clear and reboots.
 */
object UsageStatsBlockerMonitor {
    private const val STALE_FOREGROUND_TTL_MS = 10_000L

    @Volatile
    private var lastObservedForegroundPkg: String? = null

    @Volatile
    private var lastObservedEventTs: Long = 0L

    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun resetTracking() {
        lastObservedForegroundPkg = null
        lastObservedEventTs = 0L
    }

    /**
     * Polled off the Main thread every ~350ms ONLY while Focus is actively running (not paused/break/idle).
     */
    fun pollAndBlockIfNeeded(
        context: Context,
        effectiveWhitelist: Set<String>
    ) {
        if (FocusBlockerDispatcher.isBlockedActivityVisible) return
        if (!hasUsageStatsPermission(context)) return
        FocusBlockerFilter.ensureInitialized(context)

        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return
        val now = System.currentTimeMillis()
        val events = runCatching { usm.queryEvents(now - 6_000L, now) }.getOrNull() ?: return

        val event = UsageEvents.Event()
        var latestResumedPkg: String? = null
        var latestResumedTs = 0L
        var latestClearedTs = 0L
        var latestBackgroundedPkg: String? = null
        var latestBackgroundedTs = 0L

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val ts = event.timeStamp
            val isForegroundEvent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
            } else {
                @Suppress("DEPRECATION")
                event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            }
            val isBackgroundEvent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                event.eventType == UsageEvents.Event.ACTIVITY_PAUSED ||
                    event.eventType == UsageEvents.Event.ACTIVITY_STOPPED
            } else {
                @Suppress("DEPRECATION")
                event.eventType == UsageEvents.Event.MOVE_TO_BACKGROUND
            }
            val isScreenOffEvent = event.eventType == UsageEvents.Event.SCREEN_NON_INTERACTIVE

            when {
                isForegroundEvent && ts >= latestResumedTs -> {
                    val pkg = event.packageName
                    if (!pkg.isNullOrBlank()) {
                        latestResumedPkg = pkg
                        latestResumedTs = ts
                    }
                }
                isScreenOffEvent && ts >= latestClearedTs -> {
                    latestClearedTs = ts
                }
                isBackgroundEvent && ts >= latestBackgroundedTs -> {
                    val pkg = event.packageName
                    if (!pkg.isNullOrBlank()) {
                        latestBackgroundedPkg = pkg
                        latestBackgroundedTs = ts
                    }
                }
            }
        }

        if (latestClearedTs > latestResumedTs && latestClearedTs >= lastObservedEventTs) {
            lastObservedForegroundPkg = null
            lastObservedEventTs = latestClearedTs
            if (FocusOverlayShield.isShowing) {
                FocusBlockerDispatcher.cancelBlockAlert(context)
            }
            return
        }

        if (latestResumedPkg != null && latestResumedTs >= lastObservedEventTs) {
            lastObservedForegroundPkg = latestResumedPkg
            lastObservedEventTs = latestResumedTs
        } else if (
            latestBackgroundedPkg != null &&
            latestBackgroundedPkg == lastObservedForegroundPkg &&
            latestBackgroundedTs >= lastObservedEventTs
        ) {
            lastObservedForegroundPkg = null
            lastObservedEventTs = latestBackgroundedTs
            return
        } else if (
            lastObservedForegroundPkg != null &&
            lastObservedEventTs > 0L &&
            (now - lastObservedEventTs) > STALE_FOREGROUND_TTL_MS
        ) {
            lastObservedForegroundPkg = null
            return
        }

        val currentFg = lastObservedForegroundPkg ?: return
        if (FocusBlockerFilter.shouldBlockPackageFast(context, currentFg, effectiveWhitelist)) {
            if (!FocusOverlayShield.isShowing) {
                FocusBlockerDispatcher.dispatchBlock(context, currentFg, fromAccessibility = false)
            }
        } else if (FocusBlockerFilter.shouldDismissShieldForPackage(context, currentFg, effectiveWhitelist)) {
            FocusBlockerDispatcher.cancelBlockAlert(context)
        }
    }
}

/**
 * Privacy-preserving AccessibilityService for instant Focus App Blocking (F-22):
 * - Only inspects event.packageName on TYPE_WINDOW_STATE_CHANGED; NEVER reads screen content.
 * - Zero async DataStore reads or PackageManager IPC on the event hot path (<1ms response).
 * - Active ONLY when appBlockerEnabled && FocusEngine.isBlockingEligible (never when paused or on break!).
 */
class FocusBlockerAccessibilityService : AccessibilityService() {
    private var serviceScope: CoroutineScope? = null

    @Volatile
    private var cachedBlockerEnabled: Boolean = false

    @Volatile
    private var cachedWhitelist: Set<String> = DEFAULT_SYSTEM_WHITELIST

    override fun onServiceConnected() {
        super.onServiceConnected()
        isServiceConnected = true
        serviceScope?.cancel()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        serviceScope = scope

        scope.launch {
            FocusBlockerFilter.refreshNow(applicationContext)
        }
        val app = applicationContext as? ShichengApp
        if (app != null) {
            scope.launch {
                app.container.prefs.preferencesFlow
                    .map { pref ->
                        Triple(
                            pref.appBlockerEnabled,
                            pref.blockerWhitelistInitialized,
                            pref.blockerWhitelist
                        )
                    }
                    .distinctUntilChanged()
                    .collect { (enabled, initialized, whitelist) ->
                        cachedBlockerEnabled = enabled
                        cachedWhitelist = if (initialized) {
                            whitelist
                        } else {
                            DEFAULT_SYSTEM_WHITELIST
                        }
                    }
            }
        }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        isServiceConnected = false
        serviceScope?.cancel()
        serviceScope = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        isServiceConnected = false
        serviceScope?.cancel()
        serviceScope = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString()?.takeIf { it.isNotBlank() } ?: return
        if (pkg == packageName) {
            FocusBlockerDispatcher.cancelBlockAlert(this)
            return
        }

        val app = applicationContext as? ShichengApp ?: return
        val focusState = app.container.focusEngine.state.value
        if (!focusState.isBlockingEligible) return
        if (!cachedBlockerEnabled) return

        if (FocusBlockerFilter.shouldBlockPackageFast(this, pkg, cachedWhitelist, allowPackageManagerIpc = false)) {
            FocusBlockerDispatcher.dispatchBlock(this, pkg, fromAccessibility = true)
        } else if (FocusBlockerFilter.shouldDismissShieldForPackage(this, pkg, cachedWhitelist)) {
            FocusBlockerDispatcher.cancelBlockAlert(this)
        } else if (!FocusBlockerFilter.isPackageKnownInCache(pkg)) {
            val appCtx = applicationContext
            val whitelistSnap = cachedWhitelist
            serviceScope?.launch {
                if (FocusBlockerFilter.shouldBlockPackageFast(appCtx, pkg, whitelistSnap, allowPackageManagerIpc = true)) {
                    val stillEligible = app.container.focusEngine.state.value.isBlockingEligible
                    if (stillEligible && cachedBlockerEnabled) {
                        FocusBlockerDispatcher.dispatchBlock(appCtx, pkg, fromAccessibility = true)
                    }
                }
            }
        }
    }

    override fun onInterrupt() = Unit

    companion object {
        @Volatile
        var isServiceConnected: Boolean = false

        val DEFAULT_SYSTEM_WHITELIST = setOf(
            "com.android.dialer",
            "com.android.incallui",
            "com.android.server.telecom",
            "com.android.contacts",
            "com.android.mms",
            "com.android.messaging",
            "com.google.android.apps.messaging",
            "com.android.settings",
            "com.android.systemui",
            "com.android.deskclock",
            "com.google.android.deskclock",
            "com.vivo.daemonService",
            "com.android.bbkclock"
        )

        fun isEnabledInSettings(context: Context): Boolean {
            if (isServiceConnected) return true
            val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            val running = runCatching {
                am?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                    ?.any { info ->
                        val si = info.resolveInfo?.serviceInfo
                        si != null &&
                            si.packageName == context.packageName &&
                            si.name.endsWith(FocusBlockerAccessibilityService::class.java.simpleName)
                    } == true
            }.getOrDefault(false)
            if (running) return true

            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return enabled.contains(context.packageName) &&
                enabled.contains(FocusBlockerAccessibilityService::class.java.simpleName)
        }
    }
}

class FocusBlockedActivity : ComponentActivity() {
    private val blockedLabelState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        blockedLabelState.value = intent.getStringExtra(EXTRA_BLOCKED_LABEL)

        val goToFocus = {
            FocusBlockerDispatcher.cancelBlockAlert(this)
            startActivity(DeepLinkRouter.createLaunchIntent(this, DeepLinkRouter.ROUTE_FOCUS))
            finish()
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                goToFocus()
            }
        })

        val app = applicationContext as? ShichengApp
        if (app == null || !app.container.focusEngine.state.value.isBlockingEligible) {
            finish()
            return
        }
        val initialPrefs = app.container.prefs.lastKnownPreferences
            ?: com.example.data.local.AppPreferences()
        setContent {
            val prefs by app.container.prefs.preferencesFlow.collectAsState(initial = initialPrefs)
            val focusState by app.container.focusEngine.state.collectAsState()
            val blockedLabel by blockedLabelState

            // Auto-close immediately if Focus was paused, completed, or entered a break
            LaunchedEffect(focusState.isBlockingEligible) {
                if (!focusState.isBlockingEligible) {
                    finish()
                }
            }

            ShichengTheme(
                themeMode = prefs.themeMode,
                themeStyle = prefs.themeStyle,
                dynamicColor = prefs.dynamicColor
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val isBreakPhase = focusState.phase == FocusPhase.SHORT_BREAK || focusState.phase == FocusPhase.LONG_BREAK
                    val isStopwatch = focusState.phase == FocusPhase.STOPWATCH
                    val isFlowOvertime = focusState.phase == FocusPhase.FLOW_OVERTIME
                    val rewardOrPhaseLine = when {
                        isBreakPhase ->
                            "☕ 当前处于${focusState.phase.label}（已开启休息仍防干扰），先远离干扰应用放松片刻"
                        isFlowOvertime -> {
                            val totalMins = ((focusState.flowBaseSeconds + focusState.displaySeconds) / 60).coerceAtLeast(1)
                            val projectedBeans = 5 + (totalMins / 5)
                            "🌊 心流顺延中 · 已累计专注 $totalMins 分钟（本轮基础预计 +$projectedBeans 拾光豆）"
                        }
                        isStopwatch -> {
                            val elapsedMins = (focusState.displaySeconds / 60).coerceAtLeast(0)
                            if (elapsedMins >= 1) {
                                val projectedBeans = 5 + (elapsedMins / 5)
                                "⏱ 正计时已专注 $elapsedMins 分钟 · 结束结算基础预计 +$projectedBeans 拾光豆"
                            } else {
                                "⏱ 正计时专注中 · 满 1 分钟后结束结算基础预计 +5 拾光豆起"
                            }
                        }
                        focusState.activeStakeBeans > 0 ->
                            "🪙 本轮押注 ${focusState.activeStakeBeans} 豆 · 坚持完成额外奖 +${(focusState.activeStakeBeans + 1) / 2} 豆"
                        else -> {
                            val expectedMins = (focusState.totalPhaseSeconds / 60).coerceAtLeast(1)
                            val expectedBeans = 5 + (expectedMins / 5)
                            "🪙 坚持完成本轮基础预计 +$expectedBeans 拾光豆（当日连续专注另享连击加成）"
                        }
                    }
                    val unlockHintText = if (focusState.breakKeepBlocking) {
                        "专注暂停或整轮结束后自动解除（已开启休息仍防干扰）；白名单应用不受影响"
                    } else {
                        "专注暂停、休息或结束后自动解除；白名单应用不受影响"
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .safeDrawingPadding()
                            .padding(horizontal = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_component_focus_blocker),
                            contentDescription = "专注防干扰护盾",
                            modifier = Modifier.size(72.dp)
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = if (!blockedLabel.isNullOrBlank()) "「$blockedLabel」已暂时拦截" else "干扰应用已暂时拦截",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(12.dp))
                        // Live Focus Goal & Countdown Card
                        Surface(
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = focusState.formattedTime(),
                                    style = MaterialTheme.typography.displaySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (!focusState.boundTaskTitle.isNullOrBlank()) {
                                    Text(
                                        text = "当前任务：${focusState.boundTaskTitle}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                if (focusState.sessionMicroGoal.isNotBlank()) {
                                    Surface(
                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                    ) {
                                        Text(
                                            text = "🎯 本轮小目标：${focusState.sessionMicroGoal}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = rewardOrPhaseLine,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.secondary,
                                    textAlign = TextAlign.Center
                                )
                                if (prefs.focusNoteToSelf.isNotBlank()) {
                                    com.example.ui.focus.FocusNoteToSelfCard(
                                        note = prefs.focusNoteToSelf,
                                        onDarkCanvas = false
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = unlockHintText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(26.dp))
                        Button(
                            onClick = goToFocus,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                        ) {
                            Text("收心，回到专注页", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        FocusBlockerDispatcher.onBlockedActivityResumed()
    }

    override fun onPause() {
        FocusBlockerDispatcher.onBlockedActivityPaused()
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        blockedLabelState.value = intent.getStringExtra(EXTRA_BLOCKED_LABEL)
    }

    companion object {
        const val EXTRA_BLOCKED_LABEL = "blocked_label"
        const val EXTRA_BLOCKED_PACKAGE = "blocked_package"
    }
}
