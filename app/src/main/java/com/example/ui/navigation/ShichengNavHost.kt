package com.example.ui.navigation

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import com.example.core.DeepLinkRouter
import com.example.ui.ShichengViewModel
import com.example.ui.calendar.CalendarScreen
import com.example.ui.calendar.CalendarViewMode
import com.example.ui.calendar.EventEditorScreen
import com.example.ui.components.GlobalOrientationPromptOverlay
import com.example.ui.components.ShichengMotion
import com.example.ui.countdown.CountdownEditorScreen
import com.example.ui.countdown.CountdownScreen
import com.example.ui.courses.CourseEditorScreen
import com.example.ui.courses.CoursesScreen
import com.example.ui.focus.FocusFullscreenOverlay
import com.example.ui.focus.FocusScreen
import com.example.ui.focus.WhitelistScreen
import com.example.ui.habits.HabitDetailScreen
import com.example.ui.habits.HabitEditorScreen
import com.example.ui.habits.HabitsScreen
import com.example.ui.onboarding.OnboardingScreen
import com.example.ui.settings.ChangelogScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.stats.GlobalAchievementCelebrationHost
import com.example.ui.stats.NotificationCenterScreen
import com.example.ui.stats.StatsScreen
import com.example.ui.tasks.*
import com.example.ui.theme.LocalShichengAtmosphere
import com.example.ui.theme.shichengAtmosphereBackground
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class TopTabKey(
    val orderIndex: Int,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    TASKS(0, "任务", Icons.Filled.CheckCircle, Icons.Outlined.CheckCircle),
    CALENDAR(1, "日历", Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth),
    HABITS(2, "习惯", Icons.Filled.EmojiEvents, Icons.Outlined.EmojiEvents),
    FOCUS(3, "专注", Icons.Filled.Timer, Icons.Outlined.Timer),
    COUNTDOWN(4, "倒计时", Icons.Filled.HourglassTop, Icons.Outlined.HourglassEmpty),
    SETTINGS(5, "设置", Icons.Filled.Settings, Icons.Outlined.Settings)
}

private const val ROUTE_MAIN_TABS = "main_tabs"

private fun isEditorSheetRoute(route: String?): Boolean {
    if (route == null) return false
    return route.startsWith("task_editor") ||
        route.startsWith("subtask_editor") ||
        route.startsWith("event_editor") ||
        route.startsWith("habit_editor") ||
        route.startsWith("countdown_editor") ||
        route.startsWith("course_editor")
}

private fun isSpotlightSearchRoute(route: String?): Boolean = route == "search"

private fun isOverviewCanvasRoute(route: String?): Boolean {
    if (route == null) return false
    return route == "stats" || route == "quadrant" || route == "kanban" || route == "courses" || route == "templates"
}

private fun isModalSheetRoute(route: String?): Boolean {
    return isEditorSheetRoute(route) || isSpotlightSearchRoute(route)
}

@Composable
private fun SubScreenBackdrop(content: @Composable () -> Unit) {
    val atmosphere = LocalShichengAtmosphere.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .shichengAtmosphereBackground(atmosphere)
    ) {
        content()
    }
}

@Composable
fun ShichengRootScaffold(
    vm: ShichengViewModel,
    onRequestNotificationPermission: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val loadedPrefs by vm.appPrefsLoaded.collectAsStateWithLifecycle()
    val prefs = loadedPrefs ?: return
    val isFocusFullscreen by vm.isFocusFullscreen.collectAsStateWithLifecycle()
    val activeUsageGuide by vm.activeUsageGuideHint.collectAsStateWithLifecycle()
    val pendingFocusSwitchConfirm by vm.pendingFocusSwitchConfirm.collectAsStateWithLifecycle()
    val pendingBlockedTaskPrompt by vm.pendingBlockedTaskPrompt.collectAsStateWithLifecycle()

    var replayingOnboarding by remember { mutableStateOf(false) }
    val showOnboarding = !prefs.onboardingCompleted || replayingOnboarding

    AnimatedContent(
        targetState = showOnboarding,
        transitionSpec = { ShichengMotion.sharedAxisZ(forward = !targetState) },
        label = "onboarding_root_transition"
    ) { onboardingVisible ->
        if (onboardingVisible) {
            BackHandler(enabled = replayingOnboarding) {
                replayingOnboarding = false
            }
            OnboardingScreen(
                selectedThemeStyle = prefs.themeStyle,
                onSelectThemeStyle = { style ->
                    scope.launch {
                        vm.prefs.setThemeStyle(style)
                        vm.prefs.setThemeMode(
                            if (style.isDark) com.example.ui.theme.AppThemeMode.DARK
                            else com.example.ui.theme.AppThemeMode.LIGHT
                        )
                    }
                },
                onFinished = {
                    replayingOnboarding = false
                    scope.launch { vm.prefs.setOnboardingCompleted(true) }
                }
            )
            return@AnimatedContent
        }

        val navController = rememberNavController()
        val snackbarHostState = remember { SnackbarHostState() }

        // Saveable active top tab + warm visited set so bottom-tab switching NEVER rebuilds screens!
        var activeTabName by rememberSaveable { mutableStateOf(TopTabKey.TASKS.name) }
        val activeTab = remember(activeTabName) {
            runCatching { TopTabKey.valueOf(activeTabName) }.getOrDefault(TopTabKey.TASKS)
        }
        val visitedTabs = remember { mutableStateListOf<TopTabKey>().apply { add(activeTab) } }
        var prewarmingTab by remember { mutableStateOf<TopTabKey?>(null) }
        LaunchedEffect(activeTab) {
            if (activeTab !in visitedTabs) {
                visitedTabs.add(activeTab)
            }
        }

        // Pre-warm Calendar month grid lunar/solar-term/holiday cache off the main thread
        // so even the very first tap onto the Calendar tab renders with zero cold-start jank.
        LaunchedEffect(prefs.weekStartDay, prefs.showLunar, prefs.showHolidays) {
            kotlinx.coroutines.delay(250L)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                val today = com.example.core.DateTimeUtil.today()
                com.example.ui.calendar.CalendarMonthGridCache.warmAround(
                    year = today.year,
                    month = today.month,
                    weekStartDay = prefs.weekStartDay,
                    showLunar = prefs.showLunar,
                    showHolidays = prefs.showHolidays
                )
            }
        }

        fun selectTopTab(target: TopTabKey) {
            if (target !in visitedTabs) {
                visitedTabs.add(target)
            }
            activeTabName = target.name
            if (navController.currentDestination?.route != ROUTE_MAIN_TABS) {
                navController.popBackStack(ROUTE_MAIN_TABS, inclusive = false)
            }
        }

        fun launchFocusFromExternal(launch: com.example.ui.PendingFocusPreludeLaunch) {
            if (vm.requestFocusLaunchWithPrelude(launch)) {
                selectTopTab(TopTabKey.FOCUS)
            }
        }

        // Global Snackbar + 5-second Undo handler
        LaunchedEffect(Unit) {
            vm.snackbarEvents.collect { ev ->
                snackbarHostState.currentSnackbarData?.dismiss()
                val res = snackbarHostState.showSnackbar(
                    message = ev.message,
                    actionLabel = if (ev.undoSnapshot != null) "撤销" else null,
                    duration = if (ev.undoSnapshot != null) SnackbarDuration.Long else SnackbarDuration.Short
                )
                if (res == SnackbarResult.ActionPerformed && ev.undoSnapshot != null) {
                    vm.restoreUndo(ev.undoSnapshot)
                }
            }
        }

        var morningStartDeepLinkNonce by remember { mutableIntStateOf(0) }
        var eveningWindDownDeepLinkNonce by remember { mutableIntStateOf(0) }
        var nowPickerGuideNonce by remember { mutableIntStateOf(0) }
        var tasksTodayDeepLinkNonce by remember { mutableIntStateOf(0) }
        var autoExpandWeeklyReview by remember { mutableStateOf(false) }
        var autoExpandTimeCapsules by remember { mutableStateOf(false) }

        fun launchUsageGuide(entry: com.example.core.UsageGuideEntry) {
            vm.exitFocusFullscreen()
            vm.showUsageGuideCoach(entry)
            when (entry.target) {
                com.example.core.UsageGuideTarget.TASKS_HOME -> selectTopTab(TopTabKey.TASKS)
                com.example.core.UsageGuideTarget.TASKS_MORNING_START -> {
                    selectTopTab(TopTabKey.TASKS)
                    morningStartDeepLinkNonce++
                }
                com.example.core.UsageGuideTarget.TASKS_NOW_PICKER -> {
                    selectTopTab(TopTabKey.TASKS)
                    nowPickerGuideNonce++
                }
                com.example.core.UsageGuideTarget.TASKS_KANBAN ->
                    navController.navigate("kanban") { launchSingleTop = true }
                com.example.core.UsageGuideTarget.TASKS_QUADRANT ->
                    navController.navigate("quadrant") { launchSingleTop = true }
                com.example.core.UsageGuideTarget.TASKS_TEMPLATES ->
                    navController.navigate("templates") { launchSingleTop = true }
                com.example.core.UsageGuideTarget.TASKS_SEARCH ->
                    navController.navigate("search") { launchSingleTop = true }
                com.example.core.UsageGuideTarget.CALENDAR_MONTH -> selectTopTab(TopTabKey.CALENDAR)
                com.example.core.UsageGuideTarget.COURSES ->
                    navController.navigate("courses") { launchSingleTop = true }
                com.example.core.UsageGuideTarget.HABITS_HOME -> selectTopTab(TopTabKey.HABITS)
                com.example.core.UsageGuideTarget.FOCUS_HOME -> selectTopTab(TopTabKey.FOCUS)
                com.example.core.UsageGuideTarget.COUNTDOWN_HOME -> selectTopTab(TopTabKey.COUNTDOWN)
                com.example.core.UsageGuideTarget.STATS_OVERVIEW -> {
                    autoExpandWeeklyReview = false
                    navController.navigate("stats") { launchSingleTop = true }
                }
                com.example.core.UsageGuideTarget.NOTIFICATIONS ->
                    navController.navigate("notifications") { launchSingleTop = true }
                com.example.core.UsageGuideTarget.SETTINGS_APPEARANCE -> {
                    vm.requestOpenSettingsSection(com.example.data.local.SettingsSectionId.APPEARANCE)
                    selectTopTab(TopTabKey.SETTINGS)
                }
                com.example.core.UsageGuideTarget.SETTINGS_GESTURES_WIDGETS -> {
                    vm.requestOpenSettingsSection(com.example.data.local.SettingsSectionId.GESTURES_NAV_WIDGET)
                    selectTopTab(TopTabKey.SETTINGS)
                }
                com.example.core.UsageGuideTarget.SETTINGS_NOTIFICATIONS -> {
                    vm.requestOpenSettingsSection(com.example.data.local.SettingsSectionId.NOTIFICATIONS)
                    selectTopTab(TopTabKey.SETTINGS)
                }
                com.example.core.UsageGuideTarget.SETTINGS_FOCUS_BLOCKER -> {
                    vm.requestOpenSettingsSection(com.example.data.local.SettingsSectionId.FOCUS_BLOCKER)
                    selectTopTab(TopTabKey.SETTINGS)
                }
                com.example.core.UsageGuideTarget.SETTINGS_APP_LOCK -> {
                    vm.requestOpenSettingsSection(com.example.data.local.SettingsSectionId.APP_LOCK)
                    selectTopTab(TopTabKey.SETTINGS)
                }
                com.example.core.UsageGuideTarget.SETTINGS_BACKUP -> {
                    vm.requestOpenSettingsSection(com.example.data.local.SettingsSectionId.LOCAL_BACKUP)
                    selectTopTab(TopTabKey.SETTINGS)
                }
                com.example.core.UsageGuideTarget.SETTINGS_IMPORT_EXPORT -> {
                    vm.requestOpenSettingsSection(com.example.data.local.SettingsSectionId.IMPORT_EXPORT)
                    selectTopTab(TopTabKey.SETTINGS)
                }
            }
        }

        fun navigateDeepLink(route: String, entityId: Long?, popCurrent: Boolean = false) {
            vm.exitFocusFullscreen()
            // Tapping a reminder notification (or notification center entry) stops any queued 10-min follow-up retries
            when (route) {
                DeepLinkRouter.ROUTE_TASK_EDITOR,
                DeepLinkRouter.ROUTE_TASKS,
                DeepLinkRouter.ROUTE_TASKS_TODAY -> {
                    if (entityId != null && entityId > 0L) {
                        vm.reminderScheduler.cancelRetryAlarmsForSourceAsync("task", entityId, cancelNotification = true)
                    }
                }
                DeepLinkRouter.ROUTE_SUBTASK_EDITOR -> {
                    if (entityId != null && entityId > 0L) {
                        vm.reminderScheduler.cancelRetryAlarmsForSourceAsync("subtask", entityId, cancelNotification = true)
                    }
                }
                DeepLinkRouter.ROUTE_EVENT_EDITOR -> {
                    if (entityId != null && entityId > 0L) {
                        vm.reminderScheduler.cancelRetryAlarmsForSourceAsync("event", entityId, cancelNotification = true)
                    }
                }
                DeepLinkRouter.ROUTE_COUNTDOWN,
                DeepLinkRouter.ROUTE_COUNTDOWN_EDITOR -> {
                    vm.reminderScheduler.cancelRetryAlarmsForSourceAsync(
                        sourceType = "countdown",
                        sourceId = entityId ?: -1L,
                        cancelNotification = entityId != null && entityId > 0L
                    )
                }
                DeepLinkRouter.ROUTE_COURSES -> {
                    vm.reminderScheduler.cancelRetryAlarmsForSourceAsync(
                        sourceType = "course",
                        sourceId = entityId ?: -1L,
                        cancelNotification = entityId != null && entityId > 0L
                    )
                }
                DeepLinkRouter.ROUTE_HABIT_DETAIL -> {
                    if (entityId != null && entityId > 0L) {
                        vm.reminderScheduler.cancelRetryAlarmsForSourceAsync("habit", entityId, cancelNotification = true)
                    }
                }
            }
            if (popCurrent) {
                navController.popBackStack()
            }
            when (route) {
                DeepLinkRouter.ROUTE_TASKS -> selectTopTab(TopTabKey.TASKS)
                DeepLinkRouter.ROUTE_TASKS_TODAY -> {
                    selectTopTab(TopTabKey.TASKS)
                    tasksTodayDeepLinkNonce++
                }
                DeepLinkRouter.ROUTE_MORNING_START -> {
                    selectTopTab(TopTabKey.TASKS)
                    morningStartDeepLinkNonce++
                }
                DeepLinkRouter.ROUTE_EVENING_WINDDOWN -> {
                    selectTopTab(TopTabKey.TASKS)
                    eveningWindDownDeepLinkNonce++
                }
                DeepLinkRouter.ROUTE_TASK_EDITOR_NEW -> navController.navigate("task_editor/-1")
                DeepLinkRouter.ROUTE_TASK_EDITOR -> navController.navigate("task_editor/${entityId ?: -1L}")
                DeepLinkRouter.ROUTE_SUBTASK_EDITOR -> entityId?.let { navController.navigate("subtask_editor/$it") }
                DeepLinkRouter.ROUTE_CALENDAR -> {
                    vm.requestCalendarMode(CalendarViewMode.MONTH.name)
                    selectTopTab(TopTabKey.CALENDAR)
                }
                DeepLinkRouter.ROUTE_CALENDAR_DAY -> {
                    vm.requestCalendarMode(CalendarViewMode.DAY.name, resetToToday = true)
                    selectTopTab(TopTabKey.CALENDAR)
                }
                DeepLinkRouter.ROUTE_EVENT_EDITOR -> navController.navigate("event_editor/${entityId ?: -1L}?date=&startMin=-1&endMin=-1")
                DeepLinkRouter.ROUTE_HABITS -> selectTopTab(TopTabKey.HABITS)
                DeepLinkRouter.ROUTE_HABIT_DETAIL -> entityId?.let { navController.navigate("habit_detail/$it") }
                DeepLinkRouter.ROUTE_HABIT_EDITOR_NEW -> navController.navigate("habit_editor/-1")
                DeepLinkRouter.ROUTE_FOCUS -> selectTopTab(TopTabKey.FOCUS)
                DeepLinkRouter.ROUTE_FOCUS_FIVE_MIN -> {
                    launchFocusFromExternal(
                        com.example.ui.PendingFocusPreludeLaunch.TaskLaunch(
                            com.example.system.TaskFocusLaunchRequest(
                                taskId = null,
                                taskTitle = "5 分钟破冰启动",
                                mode = com.example.system.TaskFocusLaunchMode.MICRO_5_MIN,
                                countdownMinutes = 5
                            )
                        )
                    )
                }
                DeepLinkRouter.ROUTE_COUNTDOWN -> selectTopTab(TopTabKey.COUNTDOWN)
                DeepLinkRouter.ROUTE_COUNTDOWN_EDITOR -> navController.navigate("countdown_editor/${entityId ?: -1L}")
                DeepLinkRouter.ROUTE_COURSES -> navController.navigate("courses") { launchSingleTop = true }
                DeepLinkRouter.ROUTE_STATS -> {
                    autoExpandWeeklyReview = false
                    autoExpandTimeCapsules = false
                    navController.navigate("stats") { launchSingleTop = true }
                }
                DeepLinkRouter.ROUTE_WEEKLY_REVIEW -> {
                    autoExpandTimeCapsules = false
                    autoExpandWeeklyReview = true
                    navController.navigate("stats") { launchSingleTop = true }
                }
                DeepLinkRouter.ROUTE_TIME_CAPSULES -> {
                    autoExpandWeeklyReview = false
                    autoExpandTimeCapsules = true
                    navController.navigate("stats") { launchSingleTop = true }
                }
                DeepLinkRouter.ROUTE_SETTINGS -> selectTopTab(TopTabKey.SETTINGS)
            }
        }

        // Unified DeepLink listener (works even when a bottom nav tab is hidden!)
        LaunchedEffect(Unit) {
            vm.deepLinkEvents.collect { target ->
                navigateDeepLink(target.route, target.entityId, popCurrent = false)
            }
        }

        val visibleTabs = remember(prefs.showNavCalendar, prefs.showNavHabits, prefs.showNavFocus, prefs.showNavCountdown) {
            buildList {
                add(TopTabKey.TASKS)
                if (prefs.showNavCalendar) add(TopTabKey.CALENDAR)
                if (prefs.showNavHabits) add(TopTabKey.HABITS)
                if (prefs.showNavFocus) add(TopTabKey.FOCUS)
                if (prefs.showNavCountdown) add(TopTabKey.COUNTDOWN)
                add(TopTabKey.SETTINGS)
            }
        }

        // Staggered silent background pre-warming of remaining visible top tabs after initial frame settles,
        // so the very first switch to any of the 6 tabs has zero cold-composition stutter or ghosting.
        LaunchedEffect(visibleTabs) {
            delay(260L)
            for (tab in visibleTabs) {
                if (tab == activeTab || tab in visitedTabs) continue
                visitedTabs.add(tab)
                prewarmingTab = tab
                withFrameNanos {}
                withFrameNanos {}
                if (prewarmingTab == tab) {
                    prewarmingTab = null
                }
                delay(90L)
            }
            prewarmingTab = null
        }

        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route
        val isTopLevel = currentRoute == null || currentRoute == ROUTE_MAIN_TABS

        val atmosphere = LocalShichengAtmosphere.current
        // Keep status bar & navigation bar icon contrast synced with active theme
        val view = LocalView.current
        val globalDark = atmosphere.isDark
        LaunchedEffect(isFocusFullscreen, globalDark) {
            val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
            val useLightStatusIcons = !globalDark && !isFocusFullscreen
            val ctrl = WindowCompat.getInsetsController(window, view)
            ctrl.isAppearanceLightStatusBars = useLightStatusIcons
            ctrl.isAppearanceLightNavigationBars = useLightStatusIcons
        }

        val navBarBg by animateColorAsState(
            targetValue = atmosphere.navBarSurface,
            animationSpec = tween(360, easing = FastOutSlowInEasing),
            label = "root_navbar_bg"
        )
        val navBarSelectedColor by animateColorAsState(
            targetValue = MaterialTheme.colorScheme.primary,
            animationSpec = tween(360, easing = FastOutSlowInEasing),
            label = "root_navbar_sel"
        )
        val navBarUnselectedColor by animateColorAsState(
            targetValue = MaterialTheme.colorScheme.onSurfaceVariant,
            animationSpec = tween(360, easing = FastOutSlowInEasing),
            label = "root_navbar_unsel"
        )
        val navBarIndicator by animateColorAsState(
            targetValue = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
            animationSpec = tween(360, easing = FastOutSlowInEasing),
            label = "root_navbar_indicator"
        )

        // Root Box paints the shared atmospheric gradient backdrop once so tab switches never flash
        Box(
            modifier = Modifier
                .fillMaxSize()
                .shichengAtmosphereBackground(atmosphere)
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp
                val density = LocalDensity.current
                var bottomBarHeightPx by remember { mutableIntStateOf(0) }
                val bottomBarHeightDp = with(density) { bottomBarHeightPx.toDp() }
                val navBarsBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                val tabsBottomReserveDp = if (!useRail) {
                    if (bottomBarHeightPx > 0) bottomBarHeightDp else 80.dp + navBarsBottomDp
                } else {
                    0.dp
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        AnimatedVisibility(
                            visible = isTopLevel && useRail && !isFocusFullscreen,
                            enter = slideInHorizontally(
                                animationSpec = tween(240, easing = ShichengMotion.EmphasizedDecelerate),
                                initialOffsetX = { -it }
                            ) + expandHorizontally(tween(240)) + fadeIn(tween(180)),
                            exit = slideOutHorizontally(
                                animationSpec = tween(180, easing = ShichengMotion.EmphasizedAccelerate),
                                targetOffsetX = { -it }
                            ) + shrinkHorizontally(tween(180)) + fadeOut(tween(140))
                        ) {
                            Row(modifier = Modifier.fillMaxHeight()) {
                                NavigationRail(
                                    containerColor = navBarBg,
                                    windowInsets = WindowInsets.safeDrawing.only(
                                        WindowInsetsSides.Vertical + WindowInsetsSides.Start
                                    )
                                ) {
                                    Spacer(Modifier.weight(1f))
                                    visibleTabs.forEach { tab ->
                                        val selected = activeTab == tab
                                        val iconScale by animateFloatAsState(
                                            targetValue = if (selected) 1.08f else 1f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMedium
                                            ),
                                            label = "rail_icon_scale_${tab.label}"
                                        )
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = { selectTopTab(tab) },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tab.label,
                                                    modifier = Modifier.graphicsLayer {
                                                        scaleX = iconScale
                                                        scaleY = iconScale
                                                    }
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = tab.label,
                                                    maxLines = 1,
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                                )
                                            },
                                            colors = NavigationRailItemDefaults.colors(
                                                selectedIconColor = navBarSelectedColor,
                                                selectedTextColor = navBarSelectedColor,
                                                indicatorColor = navBarIndicator,
                                                unselectedIconColor = navBarUnselectedColor,
                                                unselectedTextColor = navBarUnselectedColor
                                            ),
                                            modifier = Modifier.testTag("nav_rail_${tab.label}")
                                        )
                                    }
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                        val contentMaxWidthMod = if (useRail && isModalSheetRoute(currentRoute)) {
                            Modifier.fillMaxHeight().widthIn(max = 760.dp).fillMaxWidth()
                        } else {
                            Modifier.fillMaxSize()
                        }
                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_MAIN_TABS,
                            modifier = contentMaxWidthMod,
                            enterTransition = {
                                val target = targetState.destination.route
                                when {
                                    isEditorSheetRoute(target) -> {
                                        // Smooth rising editorial sheet glide (no harsh zoom pop)
                                        slideInVertically(
                                            animationSpec = tween(360, easing = ShichengMotion.EmphasizedDecelerate),
                                            initialOffsetY = { (it * 0.24f).toInt() }
                                        ) + fadeIn(tween(240, easing = FastOutSlowInEasing))
                                    }
                                    isSpotlightSearchRoute(target) -> {
                                        // Soft spotlight drop-fade for global search
                                        slideInVertically(
                                            animationSpec = tween(280, easing = ShichengMotion.EmphasizedDecelerate),
                                            initialOffsetY = { -(it * 0.04f).toInt() }
                                        ) + fadeIn(tween(200, easing = FastOutSlowInEasing))
                                    }
                                    isOverviewCanvasRoute(target) -> {
                                        // Fluid shared-axis horizontal glide with subtle depth for Quadrant, Kanban, Templates, Courses & Stats
                                        slideIntoContainer(
                                            towards = AnimatedContentTransitionScope.SlideDirection.Start,
                                            initialOffset = { (it * 0.20f).toInt() },
                                            animationSpec = tween(360, easing = ShichengMotion.EmphasizedDecelerate)
                                        ) + scaleIn(
                                            initialScale = 0.975f,
                                            animationSpec = tween(360, easing = ShichengMotion.EmphasizedDecelerate)
                                        ) + fadeIn(tween(240, easing = FastOutSlowInEasing))
                                    }
                                    else -> {
                                        // Smooth lateral push for management & detail screens
                                        slideIntoContainer(
                                            towards = AnimatedContentTransitionScope.SlideDirection.Start,
                                            initialOffset = { (it * 0.26f).toInt() },
                                            animationSpec = tween(340, easing = ShichengMotion.EmphasizedDecelerate)
                                        ) + fadeIn(tween(220, easing = FastOutSlowInEasing))
                                    }
                                }
                            },
                            exitTransition = {
                                val target = targetState.destination.route
                                when {
                                    isEditorSheetRoute(target) -> {
                                        scaleOut(
                                            targetScale = 0.975f,
                                            animationSpec = tween(320, easing = ShichengMotion.EmphasizedDecelerate)
                                        ) + fadeOut(targetAlpha = 0.86f, animationSpec = tween(260))
                                    }
                                    isSpotlightSearchRoute(target) -> {
                                        fadeOut(targetAlpha = 0.88f, animationSpec = tween(180))
                                    }
                                    else -> {
                                        slideOutOfContainer(
                                            towards = AnimatedContentTransitionScope.SlideDirection.Start,
                                            targetOffset = { (it * 0.08f).toInt() },
                                            animationSpec = tween(340, easing = ShichengMotion.EmphasizedDecelerate)
                                        ) + fadeOut(targetAlpha = 0.88f, animationSpec = tween(240))
                                    }
                                }
                            },
                            popEnterTransition = {
                                val initial = initialState.destination.route
                                when {
                                    isEditorSheetRoute(initial) -> {
                                        scaleIn(
                                            initialScale = 0.975f,
                                            animationSpec = tween(300, easing = ShichengMotion.EmphasizedDecelerate)
                                        ) + fadeIn(initialAlpha = 0.86f, animationSpec = tween(240))
                                    }
                                    isSpotlightSearchRoute(initial) -> {
                                        fadeIn(initialAlpha = 0.88f, animationSpec = tween(180))
                                    }
                                    else -> {
                                        slideIntoContainer(
                                            towards = AnimatedContentTransitionScope.SlideDirection.End,
                                            initialOffset = { (it * 0.08f).toInt() },
                                            animationSpec = tween(320, easing = ShichengMotion.EmphasizedDecelerate)
                                        ) + fadeIn(initialAlpha = 0.88f, animationSpec = tween(220))
                                    }
                                }
                            },
                            popExitTransition = {
                                val initial = initialState.destination.route
                                when {
                                    isEditorSheetRoute(initial) -> {
                                        slideOutVertically(
                                            animationSpec = tween(260, easing = ShichengMotion.EmphasizedAccelerate),
                                            targetOffsetY = { (it * 0.24f).toInt() }
                                        ) + fadeOut(tween(200, easing = ShichengMotion.EmphasizedAccelerate))
                                    }
                                    isSpotlightSearchRoute(initial) -> {
                                        slideOutVertically(
                                            animationSpec = tween(200, easing = ShichengMotion.EmphasizedAccelerate),
                                            targetOffsetY = { -(it * 0.04f).toInt() }
                                        ) + fadeOut(tween(160, easing = ShichengMotion.EmphasizedAccelerate))
                                    }
                                    isOverviewCanvasRoute(initial) -> {
                                        slideOutOfContainer(
                                            towards = AnimatedContentTransitionScope.SlideDirection.End,
                                            targetOffset = { (it * 0.22f).toInt() },
                                            animationSpec = tween(260, easing = ShichengMotion.EmphasizedAccelerate)
                                        ) + scaleOut(
                                            targetScale = 0.975f,
                                            animationSpec = tween(250, easing = ShichengMotion.EmphasizedAccelerate)
                                        ) + fadeOut(tween(200, easing = ShichengMotion.EmphasizedAccelerate))
                                    }
                                    else -> {
                                        slideOutOfContainer(
                                            towards = AnimatedContentTransitionScope.SlideDirection.End,
                                            targetOffset = { (it * 0.26f).toInt() },
                                            animationSpec = tween(260, easing = ShichengMotion.EmphasizedAccelerate)
                                        ) + fadeOut(tween(200, easing = ShichengMotion.EmphasizedAccelerate))
                                    }
                                }
                            }
                        ) {
                            composable(ROUTE_MAIN_TABS) {
                                BackHandler(enabled = activeTab != TopTabKey.TASKS) {
                                    activeTabName = TopTabKey.TASKS.name
                                }

                                WarmTopTabHost(
                                    activeTab = activeTab,
                                    visitedTabs = visitedTabs,
                                    prewarmingTab = prewarmingTab,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(bottom = tabsBottomReserveDp)
                                ) { tab ->
                                    when (tab) {
                                        TopTabKey.TASKS -> TasksHomeScreen(
                                            vm = vm,
                                            isActiveTab = activeTab == TopTabKey.TASKS,
                                            onRequestNotificationPermission = onRequestNotificationPermission,
                                            onOpenTaskEditor = { id -> navController.navigate("task_editor/${id ?: -1L}") },
                                            onCreateTaskInList = { listArg ->
                                                if (listArg != null) {
                                                    navController.navigate("task_editor/-1?listId=$listArg")
                                                } else {
                                                    navController.navigate("task_editor/-1")
                                                }
                                            },
                                            onOpenSubtaskEditor = { subId -> navController.navigate("subtask_editor/$subId") },
                                            onOpenSearch = { navController.navigate("search") },
                                            onOpenQuadrant = { navController.navigate("quadrant") },
                                            onOpenListManage = { navController.navigate("list_manage") },
                                            onOpenSmartLists = { navController.navigate("smart_lists") },
                                            onOpenTags = { navController.navigate("tags") },
                                            onOpenKanban = { navController.navigate("kanban") },
                                            onOpenTemplates = { navController.navigate("templates") },
                                            onOpenCourses = { navController.navigate("courses") },
                                            onOpenNotifications = { navController.navigate("notifications") },
                                            onOpenStats = {
                                                autoExpandWeeklyReview = false
                                                navController.navigate("stats") { launchSingleTop = true }
                                            },
                                            onOpenHabitDetail = { id -> navController.navigate("habit_detail/$id") },
                                            onStartFocusForTask = { req ->
                                                launchFocusFromExternal(
                                                    com.example.ui.PendingFocusPreludeLaunch.TaskLaunch(req)
                                                )
                                            },
                                            onStartSprintMit = { items ->
                                                launchFocusFromExternal(
                                                    com.example.ui.PendingFocusPreludeLaunch.SprintLaunch(items)
                                                )
                                            },
                                            onOpenCountdownTab = {
                                                selectTopTab(TopTabKey.COUNTDOWN)
                                            },
                                            openMorningStartNonce = morningStartDeepLinkNonce,
                                            openEveningWindDownNonce = eveningWindDownDeepLinkNonce,
                                            openNowPickerNonce = nowPickerGuideNonce,
                                            resetToTodayNonce = tasksTodayDeepLinkNonce
                                        )
                                        TopTabKey.CALENDAR -> CalendarScreen(
                                            vm = vm,
                                            isActiveTab = activeTab == TopTabKey.CALENDAR,
                                            initialMode = CalendarViewMode.MONTH,
                                            onOpenEventEditor = { id, dateIso, startMin, endMin ->
                                                navController.navigate("event_editor/${id ?: -1L}?date=${dateIso.orEmpty()}&startMin=${startMin ?: -1}&endMin=${endMin ?: -1}&splitDate=")
                                            },
                                            onOpenSplitEventInstance = { id, splitDateIso ->
                                                navController.navigate("event_editor/$id?date=&startMin=-1&endMin=-1&splitDate=$splitDateIso")
                                            },
                                            onOpenTaskEditor = { id -> navController.navigate("task_editor/$id") },
                                            onOpenCourseEditor = { id -> navController.navigate("course_editor/$id?dow=-1&period=-1&endPeriod=-1") },
                                            onStartFocusForTask = { req ->
                                                launchFocusFromExternal(
                                                    com.example.ui.PendingFocusPreludeLaunch.TaskLaunch(req)
                                                )
                                            }
                                        )
                                        TopTabKey.HABITS -> HabitsScreen(
                                            vm = vm,
                                            isActiveTab = activeTab == TopTabKey.HABITS,
                                            onOpenHabitDetail = { id -> navController.navigate("habit_detail/$id") },
                                            onOpenHabitEditor = { id -> navController.navigate("habit_editor/${id ?: -1L}") }
                                        )
                                        TopTabKey.FOCUS -> FocusScreen(
                                            vm = vm,
                                            isActiveTab = activeTab == TopTabKey.FOCUS,
                                            onOpenWhitelist = { navController.navigate("whitelist") },
                                            onOpenFocusSettings = {
                                                vm.requestOpenSettingsSection(com.example.data.local.SettingsSectionId.FOCUS_BLOCKER)
                                                selectTopTab(TopTabKey.SETTINGS)
                                            }
                                        )
                                        TopTabKey.COUNTDOWN -> CountdownScreen(
                                            vm = vm,
                                            isActiveTab = activeTab == TopTabKey.COUNTDOWN,
                                            onOpenEditor = { id -> navController.navigate("countdown_editor/${id ?: -1L}") }
                                        )
                                        TopTabKey.SETTINGS -> SettingsScreen(
                                            vm = vm,
                                            isActiveTab = activeTab == TopTabKey.SETTINGS,
                                            onOpenNotifications = { navController.navigate("notifications") },
                                            onOpenStats = {
                                                autoExpandWeeklyReview = false
                                                navController.navigate("stats") { launchSingleTop = true }
                                            },
                                            onOpenTemplates = { navController.navigate("templates") },
                                            onOpenWhitelist = { navController.navigate("whitelist") },
                                            onOpenChangelog = { navController.navigate("changelog") },
                                            onReplayOnboarding = { replayingOnboarding = true },
                                            onLaunchGuideEntry = { entry -> launchUsageGuide(entry) }
                                        )
                                    }
                                }
                            }

                            composable(
                                route = "task_editor/{taskId}?listId={listId}",
                                arguments = listOf(
                                    navArgument("taskId") { type = NavType.LongType },
                                    navArgument("listId") {
                                        type = NavType.LongType
                                        defaultValue = -2L
                                    }
                                )
                            ) { back ->
                                val tid = back.arguments?.getLong("taskId")?.takeIf { it > 0L }
                                val listArg = back.arguments?.getLong("listId") ?: -2L
                                SubScreenBackdrop {
                                    TaskEditorScreen(
                                        vm = vm,
                                        taskId = tid,
                                        initialListIdArg = listArg,
                                        onBack = { navController.popBackStack() },
                                        onStartFocusForTask = { req ->
                                            launchFocusFromExternal(
                                                com.example.ui.PendingFocusPreludeLaunch.TaskLaunch(req)
                                            )
                                        },
                                        onOpenSubtaskEditor = { subId -> navController.navigate("subtask_editor/$subId") },
                                        onOpenImageCrop = { attId -> navController.navigate("image_crop/$attId") }
                                    )
                                }
                            }

                            composable(
                                route = "subtask_editor/{subtaskId}",
                                arguments = listOf(navArgument("subtaskId") { type = NavType.LongType })
                            ) { back ->
                                val sid = back.arguments?.getLong("subtaskId") ?: -1L
                                SubScreenBackdrop {
                                    SubtaskEditorScreen(
                                        vm = vm,
                                        subtaskId = sid,
                                        onBack = { navController.popBackStack() },
                                        onStartFocusForSubtask = { req ->
                                            launchFocusFromExternal(
                                                com.example.ui.PendingFocusPreludeLaunch.TaskLaunch(req)
                                            )
                                        }
                                    )
                                }
                            }

                            composable(
                                route = "image_crop/{attachmentId}",
                                arguments = listOf(navArgument("attachmentId") { type = NavType.LongType })
                            ) { back ->
                                val attId = back.arguments?.getLong("attachmentId") ?: -1L
                                SubScreenBackdrop {
                                    ImageCropScreen(vm = vm, attachmentId = attId, onBack = { navController.popBackStack() })
                                }
                            }

                            composable("list_manage") {
                                SubScreenBackdrop { ListManageScreen(vm = vm, onBack = { navController.popBackStack() }) }
                            }
                            composable("smart_lists") {
                                SubScreenBackdrop { SmartListScreen(vm = vm, onBack = { navController.popBackStack() }) }
                            }
                            composable("tags") {
                                SubScreenBackdrop {
                                    TagsScreen(vm = vm, onBack = { navController.popBackStack() }, onFilterByTag = { navController.popBackStack() })
                                }
                            }
                            composable("kanban") {
                                SubScreenBackdrop {
                                    KanbanScreen(
                                        vm = vm,
                                        onBack = { navController.popBackStack() },
                                        onOpenTask = { id -> navController.navigate("task_editor/$id") },
                                        onStartFocusForTask = { req ->
                                            launchFocusFromExternal(
                                                com.example.ui.PendingFocusPreludeLaunch.TaskLaunch(req)
                                            )
                                        }
                                    )
                                }
                            }
                            composable("quadrant") {
                                SubScreenBackdrop {
                                    QuadrantScreen(
                                        vm = vm,
                                        onBack = { navController.popBackStack() },
                                        onOpenTask = { id -> navController.navigate("task_editor/$id") },
                                        onStartFocusForTask = { req ->
                                            launchFocusFromExternal(
                                                com.example.ui.PendingFocusPreludeLaunch.TaskLaunch(req)
                                            )
                                        }
                                    )
                                }
                            }
                            composable("templates") {
                                SubScreenBackdrop {
                                    TemplatesScreen(vm = vm, onBack = { navController.popBackStack() }, onCreatedTask = { id -> navController.navigate("task_editor/$id") })
                                }
                            }
                            composable("search") {
                                SubScreenBackdrop {
                                    SearchScreen(
                                        vm = vm,
                                        onBack = { navController.popBackStack() },
                                        onOpenTask = { id -> navController.navigate("task_editor/$id") },
                                        onOpenSubtask = { subId -> navController.navigate("subtask_editor/$subId") },
                                        onOpenEvent = { id -> navController.navigate("event_editor/$id?date=&startMin=-1&endMin=-1") },
                                        onOpenHabit = { id -> navController.navigate("habit_detail/$id") },
                                        onOpenCountdown = { id -> navController.navigate("countdown_editor/$id") },
                                        onOpenCourse = { id -> navController.navigate("course_editor/$id?dow=-1&period=-1&endPeriod=-1") }
                                    )
                                }
                            }

                            composable(
                                route = "event_editor/{eventId}?date={date}&startMin={startMin}&endMin={endMin}&splitDate={splitDate}",
                                arguments = listOf(
                                    navArgument("eventId") { type = NavType.LongType },
                                    navArgument("date") { type = NavType.StringType; defaultValue = "" },
                                    navArgument("startMin") { type = NavType.IntType; defaultValue = -1 },
                                    navArgument("endMin") { type = NavType.IntType; defaultValue = -1 },
                                    navArgument("splitDate") { type = NavType.StringType; defaultValue = "" }
                                )
                            ) { back ->
                                val eid = back.arguments?.getLong("eventId")?.takeIf { it > 0L }
                                val dateIso = back.arguments?.getString("date")?.takeIf { it.isNotBlank() }
                                val initStartMin = back.arguments?.getInt("startMin")?.takeIf { it in 0..1439 }
                                val initEndMin = back.arguments?.getInt("endMin")?.takeIf { it in 0..1439 }
                                val splitDateIso = back.arguments?.getString("splitDate")?.takeIf { it.isNotBlank() }
                                SubScreenBackdrop {
                                    EventEditorScreen(
                                        vm = vm,
                                        eventId = eid,
                                        initialDateIso = dateIso,
                                        initialStartMinute = initStartMin,
                                        initialEndMinute = initEndMin,
                                        splitInstanceDateIso = splitDateIso,
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                            }

                            composable(
                                route = "habit_editor/{habitId}",
                                arguments = listOf(navArgument("habitId") { type = NavType.LongType })
                            ) { back ->
                                val hid = back.arguments?.getLong("habitId")?.takeIf { it > 0L }
                                SubScreenBackdrop {
                                    HabitEditorScreen(vm = vm, habitId = hid, onBack = { navController.popBackStack() })
                                }
                            }
                            composable(
                                route = "habit_detail/{habitId}",
                                arguments = listOf(navArgument("habitId") { type = NavType.LongType })
                            ) { back ->
                                val hid = back.arguments?.getLong("habitId") ?: -1L
                                SubScreenBackdrop {
                                    HabitDetailScreen(
                                        vm = vm,
                                        habitId = hid,
                                        onBack = { navController.popBackStack() },
                                        onEdit = { id -> navController.navigate("habit_editor/$id") }
                                    )
                                }
                            }

                            composable("whitelist") {
                                SubScreenBackdrop { WhitelistScreen(vm = vm, onBack = { navController.popBackStack() }) }
                            }

                            composable(
                                route = "countdown_editor/{countdownId}",
                                arguments = listOf(navArgument("countdownId") { type = NavType.LongType })
                            ) { back ->
                                val cid = back.arguments?.getLong("countdownId")?.takeIf { it > 0L }
                                SubScreenBackdrop {
                                    CountdownEditorScreen(vm = vm, countdownId = cid, onBack = { navController.popBackStack() })
                                }
                            }

                            composable("courses") {
                                SubScreenBackdrop {
                                    CoursesScreen(
                                        vm = vm,
                                        onBack = { navController.popBackStack() },
                                        onOpenCourseEditor = { id, dow, startPeriod, endPeriod, templateId ->
                                            navController.navigate(
                                                "course_editor/${id ?: -1L}?dow=${dow ?: -1}&period=${startPeriod ?: -1}&endPeriod=${endPeriod ?: -1}&templateId=${templateId ?: -1L}"
                                            )
                                        }
                                    )
                                }
                            }
                            composable(
                                route = "course_editor/{courseId}?dow={dow}&period={period}&endPeriod={endPeriod}&templateId={templateId}",
                                arguments = listOf(
                                    navArgument("courseId") { type = NavType.LongType },
                                    navArgument("dow") { type = NavType.IntType; defaultValue = -1 },
                                    navArgument("period") { type = NavType.IntType; defaultValue = -1 },
                                    navArgument("endPeriod") { type = NavType.IntType; defaultValue = -1 },
                                    navArgument("templateId") { type = NavType.LongType; defaultValue = -1L }
                                )
                            ) { back ->
                                val cid = back.arguments?.getLong("courseId")?.takeIf { it > 0L }
                                val initDow = back.arguments?.getInt("dow")?.takeIf { it in 1..7 }
                                val initPeriod = back.arguments?.getInt("period")?.takeIf { it in 1..12 }
                                val initEndPeriod = back.arguments?.getInt("endPeriod")?.takeIf { it in 1..12 }
                                val templateId = back.arguments?.getLong("templateId")?.takeIf { it > 0L }
                                SubScreenBackdrop {
                                    CourseEditorScreen(
                                        vm = vm,
                                        courseId = cid,
                                        initialDayOfWeek = initDow,
                                        initialStartPeriod = initPeriod,
                                        initialEndPeriod = initEndPeriod,
                                        templateCourseId = templateId,
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                            }

                            composable("stats") {
                                DisposableEffect(Unit) {
                                    onDispose {
                                        autoExpandWeeklyReview = false
                                        autoExpandTimeCapsules = false
                                    }
                                }
                                SubScreenBackdrop {
                                    StatsScreen(
                                        vm = vm,
                                        initialExpandWeeklyReview = autoExpandWeeklyReview,
                                        onWeeklyReviewExpanded = { autoExpandWeeklyReview = false },
                                        initialExpandTimeCapsules = autoExpandTimeCapsules,
                                        onTimeCapsulesExpanded = { autoExpandTimeCapsules = false },
                                        onBack = {
                                            autoExpandWeeklyReview = false
                                            autoExpandTimeCapsules = false
                                            navController.popBackStack()
                                        }
                                    )
                                }
                            }
                            composable("notifications") {
                                SubScreenBackdrop {
                                    NotificationCenterScreen(
                                        vm = vm,
                                        onBack = { navController.popBackStack() },
                                        onOpenDeepLink = { route, entityId ->
                                            navigateDeepLink(route, entityId, popCurrent = true)
                                        }
                                    )
                                }
                            }
                            composable("changelog") {
                                SubScreenBackdrop { ChangelogScreen(onBack = { navController.popBackStack() }) }
                            }
                        }
                        }
                    }

                    // Overlay NavigationBar slides smoothly without resizing NavHost during detail transitions
                    AnimatedVisibility(
                        visible = isTopLevel && !useRail && !isFocusFullscreen,
                        enter = slideInVertically(
                            animationSpec = tween(260, easing = ShichengMotion.EmphasizedDecelerate),
                            initialOffsetY = { it }
                        ) + fadeIn(tween(200)),
                        exit = slideOutVertically(
                            animationSpec = tween(200, easing = ShichengMotion.EmphasizedAccelerate),
                            targetOffsetY = { it }
                        ) + fadeOut(tween(150)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .onSizeChanged { sz ->
                                if (sz.height > 0) bottomBarHeightPx = sz.height
                            }
                    ) {
                        NavigationBar(
                            containerColor = navBarBg,
                            tonalElevation = 0.dp
                        ) {
                                visibleTabs.forEach { tab ->
                                    val selected = activeTab == tab
                                    val iconScale by animateFloatAsState(
                                        targetValue = if (selected) 1.10f else 1f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        ),
                                        label = "nav_icon_scale_${tab.label}"
                                    )
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { selectTopTab(tab) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label,
                                                modifier = Modifier.graphicsLayer {
                                                    scaleX = iconScale
                                                    scaleY = iconScale
                                                }
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = tab.label,
                                                maxLines = 1,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = navBarSelectedColor,
                                            selectedTextColor = navBarSelectedColor,
                                            indicatorColor = navBarIndicator,
                                            unselectedIconColor = navBarUnselectedColor,
                                            unselectedTextColor = navBarUnselectedColor
                                        ),
                                        modifier = Modifier.testTag("nav_${tab.label}")
                                    )
                                }
                            }
                    }

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(
                                bottom = if (isTopLevel && !useRail && !isFocusFullscreen) tabsBottomReserveDp else 0.dp
                            )
                            .then(
                                if (!isTopLevel || useRail) {
                                    Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                                } else {
                                    Modifier
                                }
                            )
                    )
                    // Live Interactive Usage Guide Coach Banner floating cleanly above bottom nav/insets
                    AnimatedVisibility(
                        visible = activeUsageGuide != null && !isFocusFullscreen,
                        enter = slideInVertically(
                            animationSpec = tween(260, easing = ShichengMotion.EmphasizedDecelerate),
                            initialOffsetY = { it / 2 }
                        ) + fadeIn(tween(200)),
                        exit = slideOutVertically(
                            animationSpec = tween(180, easing = ShichengMotion.EmphasizedAccelerate),
                            targetOffsetY = { it / 2 }
                        ) + fadeOut(tween(150)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(
                                start = 14.dp,
                                end = 14.dp,
                                bottom = if (isTopLevel && !useRail) tabsBottomReserveDp + 10.dp else 14.dp
                            )
                            .then(
                                if (!isTopLevel || useRail) {
                                    Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        activeUsageGuide?.let { guide ->
                            UsageGuideCoachBanner(
                                entry = guide,
                                onReturnToGuide = {
                                    vm.dismissUsageGuideCoach()
                                    vm.requestOpenSettingsSection(com.example.data.local.SettingsSectionId.USER_GUIDE)
                                    selectTopTab(TopTabKey.SETTINGS)
                                },
                                onDismiss = { vm.dismissUsageGuideCoach() }
                            )
                        }
                    }

                    // Global high-visibility pulsing corner rotation button for ALL non-fullscreen screens
                    GlobalOrientationPromptOverlay(
                        isEnabled = !isFocusFullscreen,
                        bottomReservedPadding = if (isTopLevel && !useRail) {
                            (tabsBottomReserveDp - navBarsBottomDp).coerceAtLeast(0.dp)
                        } else {
                            0.dp
                        }
                    )

                    pendingFocusSwitchConfirm?.let { targetLaunch ->
                        val activeState = vm.focusState.value
                        val elapsedSecs = vm.focusEngine.currentElapsedActiveSeconds()
                        val elapsedMins = elapsedSecs / 60
                        val elapsedRemSecs = elapsedSecs % 60
                        val elapsedText = when {
                            elapsedMins > 0 && elapsedRemSecs > 0 -> "${elapsedMins} 分 ${elapsedRemSecs} 秒"
                            elapsedMins > 0 -> "${elapsedMins} 分钟"
                            else -> "${elapsedRemSecs} 秒"
                        }
                        val currentLabel = activeState.boundTaskTitle?.takeIf { it.isNotBlank() }
                            ?: activeState.phase.label
                        val nextLabel = targetLaunch.displayTitle?.takeIf { it.isNotBlank() } ?: "新专注任务"
                        val willSaveCompleted = when (activeState.phase) {
                            com.example.system.FocusPhase.FLOW_OVERTIME -> true
                            com.example.system.FocusPhase.STOPWATCH -> elapsedSecs >= 5
                            com.example.system.FocusPhase.COUNTDOWN -> activeState.activeStakeBeans <= 0 && elapsedSecs >= 60
                            else -> false
                        }
                        val stakeWarning = if (
                            activeState.activeStakeBeans > 0 &&
                            (activeState.phase == com.example.system.FocusPhase.FOCUSING ||
                                activeState.phase == com.example.system.FocusPhase.COUNTDOWN)
                        ) {
                            "\n\n⚠️ 注意：当前会话已押注 ${activeState.activeStakeBeans} 颗拾光豆，中途切换将暂存至「待赎回池」（需完成一轮 10 分钟以上专注后领回）。"
                        } else {
                            ""
                        }
                        val switchBody = if (willSaveCompleted) {
                            "「$currentLabel」已专注 $elapsedText。\n\n是否保存当前已专注时长，并切换开始「$nextLabel」？"
                        } else {
                            "「$currentLabel」已专注 $elapsedText。现在切换将按中断处理，不计入已完成专注时长。$stakeWarning\n\n确定结束当前专注并切换开始「$nextLabel」吗？"
                        }
                        AlertDialog(
                            onDismissRequest = { vm.cancelPendingFocusSwitch() },
                            title = { Text("当前已有专注在进行中") },
                            text = { Text(text = switchBody) },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        if (vm.confirmPendingFocusSwitch()) {
                                            selectTopTab(TopTabKey.FOCUS)
                                        }
                                    },
                                    modifier = Modifier.testTag("focus_switch_confirm_btn")
                                ) {
                                    Text(if (willSaveCompleted) "保存并切换" else "中断并切换")
                                }
                            },
                            dismissButton = {
                                TextButton(
                                    onClick = { vm.cancelPendingFocusSwitch() },
                                    modifier = Modifier.testTag("focus_switch_cancel_btn")
                                ) {
                                    Text("继续当前专注")
                                }
                            }
                        )
                    }

                    pendingBlockedTaskPrompt?.let { blocked ->
                        val firstPrereq = blocked.blockingPrerequisites.firstOrNull()
                        val openPrereqRoute: (com.example.core.PrerequisiteNodeRef) -> Unit = { prereq ->
                            vm.dismissBlockedTaskPrompt()
                            vm.exitFocusFullscreen()
                            val subId = prereq.subtaskId
                            if (subId != null) {
                                navController.navigate("subtask_editor/$subId")
                            } else {
                                navController.navigate("task_editor/${prereq.nodeId}")
                            }
                        }
                        AlertDialog(
                            onDismissRequest = { vm.dismissBlockedTaskPrompt() },
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            title = {
                                Text(
                                    text = "需先完成前置任务",
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    val targetLabel = if (blocked.targetIsSubtask && !blocked.targetParentTitle.isNullOrBlank()) {
                                        "子任务「${blocked.targetTitle}」（所属：${blocked.targetParentTitle}）"
                                    } else {
                                        "「${blocked.targetTitle}」"
                                    }
                                    Text(
                                        text = "${targetLabel}已开启前置锁，完成以下前置项后才能${blocked.actionLabel}：",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    blocked.blockingPrerequisites.forEach { prereq ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { openPrereqRoute(prereq) }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Flag,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text(
                                                        text = prereq.displayTitle,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (prereq.isSubtask && !prereq.parentTitle.isNullOrBlank()) {
                                                        Text(
                                                            text = "子任务 · ${prereq.parentTitle}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                Icon(
                                                    imageVector = Icons.Default.ChevronRight,
                                                    contentDescription = "查看前置任务",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = "先拿下前置巩固任务，解锁后再推进下一项吧！",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            },
                            confirmButton = {
                                if (firstPrereq != null) {
                                    Button(
                                        onClick = {
                                            vm.dismissBlockedTaskPrompt()
                                            vm.exitFocusFullscreen()
                                            launchFocusFromExternal(
                                                com.example.ui.PendingFocusPreludeLaunch.TaskLaunch(
                                                    com.example.system.TaskFocusLaunchRequest(
                                                        taskId = firstPrereq.nodeId,
                                                        taskTitle = firstPrereq.displayTitle,
                                                        mode = com.example.system.TaskFocusLaunchMode.POMODORO
                                                    )
                                                )
                                            )
                                        },
                                        modifier = Modifier.testTag("blocked_task_focus_prereq_btn")
                                    ) {
                                        Text("去专注前置", maxLines = 1, softWrap = false)
                                    }
                                }
                            },
                            dismissButton = {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (firstPrereq != null) {
                                        TextButton(
                                            onClick = { openPrereqRoute(firstPrereq) },
                                            modifier = Modifier.testTag("blocked_task_view_prereq_btn")
                                        ) {
                                            Text("查看", maxLines = 1, softWrap = false)
                                        }
                                    }
                                    TextButton(
                                        onClick = { vm.dismissBlockedTaskPrompt() },
                                        modifier = Modifier.testTag("blocked_task_dismiss_btn")
                                    ) {
                                        Text("知道了", maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        )
                    }
                }
            }

            // True Fullscreen Focus Overlay sits above Scaffold (zero bottom bar / rail / chrome)
            AnimatedVisibility(
                visible = isFocusFullscreen,
                enter = scaleIn(
                    initialScale = 0.90f,
                    animationSpec = tween(360, easing = ShichengMotion.EmphasizedDecelerate)
                ) + fadeIn(tween(280, easing = ShichengMotion.EmphasizedDecelerate)),
                exit = scaleOut(
                    targetScale = 0.94f,
                    animationSpec = tween(220, easing = ShichengMotion.EmphasizedAccelerate)
                ) + fadeOut(tween(180, easing = ShichengMotion.EmphasizedAccelerate))
            ) {
                FocusFullscreenOverlay(
                    vm = vm,
                    preserveOrientationOnExit = true,
                    onExit = { vm.exitFocusFullscreen() }
                )
            }
            // Global in-app achievement unlock & milestone blessing celebration overlay
            GlobalAchievementCelebrationHost(
                celebrationFlow = vm.achievementCelebrations,
                onOpenStats = {
                    autoExpandWeeklyReview = false
                    vm.exitFocusFullscreen()
                    navController.navigate("stats") { launchSingleTop = true }
                }
            )
        }
    }
}

@Composable
private fun UsageGuideCoachBanner(
    entry: com.example.core.UsageGuideEntry,
    onReturnToGuide: () -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
        color = cs.inverseSurface,
        contentColor = cs.inverseOnSurface,
        shadowElevation = 10.dp,
        modifier = Modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .testTag("usage_guide_coach_banner")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = cs.inversePrimary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "实操指引 · ${entry.guideBannerTitle}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = cs.inverseOnSurface,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("usage_guide_coach_close")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "关闭引导",
                        tint = cs.inverseOnSurface.copy(alpha = 0.8f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = entry.guideBannerSteps,
                style = MaterialTheme.typography.bodySmall,
                color = cs.inverseOnSurface.copy(alpha = 0.92f)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onReturnToGuide,
                    colors = ButtonDefaults.textButtonColors(contentColor = cs.inversePrimary),
                    modifier = Modifier.testTag("usage_guide_coach_return")
                ) {
                    Text("返回指南", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(4.dp))
                FilledTonalButton(
                    onClick = onDismiss,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = cs.inversePrimary,
                        contentColor = cs.onPrimaryContainer
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    modifier = Modifier
                        .heightIn(min = 34.dp)
                        .testTag("usage_guide_coach_got_it")
                ) {
                    Text("知道了", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Zero-ghosting, interruptible Warm Top-Level Tab Host (Material Fade-Through):
 * - Staggered silent pre-warming composes & measures remaining visible tabs off-screen after launch,
 *   eliminating cold-start frame drops on the very first tab switch.
 * - Outgoing tab clears swiftly (85ms FastOutLinearIn) while incoming tab waits a brief 50ms breath
 *   before gliding in (175ms–210ms EmphasizedDecelerate), preventing transparent double-vision ghosting.
 * - Uses per-tab Animatable initialized at alpha=0f (except initial launch tab) + 1-frame readiness
 *   barrier for un-warmed tabs so even an immediate first tap animates identically to later switches.
 * - Applies CompositingStrategy.Offscreen strictly while alpha is mid-transition for crisp uniform fading,
 *   and unmeasures/unplaces idle tabs (alpha <= 0.004f) for zero resting overdraw or hit-testing.
 */
@Composable
private fun WarmTopTabHost(
    activeTab: TopTabKey,
    visitedTabs: List<TopTabKey>,
    prewarmingTab: TopTabKey?,
    modifier: Modifier = Modifier,
    content: @Composable (TopTabKey) -> Unit
) {
    val mountedActiveTab = remember { activeTab }
    var previousTab by remember { mutableStateOf(activeTab) }
    var movingForward by remember { mutableStateOf(true) }
    if (activeTab != previousTab) {
        movingForward = activeTab.orderIndex >= previousTab.orderIndex
        previousTab = activeTab
    }

    val alphaAnims = remember { mutableStateMapOf<TopTabKey, Animatable<Float, *>>() }
    val offsetAnims = remember { mutableStateMapOf<TopTabKey, Animatable<Float, *>>() }
    val scaleAnims = remember { mutableStateMapOf<TopTabKey, Animatable<Float, *>>() }

    visitedTabs.forEach { tab ->
        key(tab) {
            val isActive = tab == activeTab
            val startOpaque = tab == mountedActiveTab && isActive
            val alphaAnim = remember { Animatable(if (startOpaque) 1f else 0f) }
            val offsetAnim = remember { Animatable(0f) }
            val scaleAnim = remember { Animatable(if (startOpaque) 1f else 0.988f) }
            var isInitialMount by remember { mutableStateOf(startOpaque) }
            var hasComposedFrame by remember { mutableStateOf(startOpaque) }

            alphaAnims[tab] = alphaAnim
            offsetAnims[tab] = offsetAnim
            scaleAnims[tab] = scaleAnim

            LaunchedEffect(Unit) {
                if (!hasComposedFrame) {
                    withFrameNanos {}
                    hasComposedFrame = true
                }
            }

            LaunchedEffect(isActive) {
                if (isActive) {
                    if (isInitialMount) {
                        isInitialMount = false
                        return@LaunchedEffect
                    }
                    if (!hasComposedFrame) {
                        withFrameNanos {}
                        hasComposedFrame = true
                    }
                    val startingFromHidden = alphaAnim.value < 0.25f
                    if (alphaAnim.value < 0.08f) {
                        offsetAnim.snapTo(if (movingForward) 0.026f else -0.026f)
                        scaleAnim.snapTo(0.988f)
                    }
                    if (startingFromHidden) {
                        delay(50L)
                    }
                    coroutineScope {
                        launch {
                            alphaAnim.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(175, easing = ShichengMotion.EmphasizedDecelerate)
                            )
                        }
                        launch {
                            offsetAnim.animateTo(
                                targetValue = 0f,
                                animationSpec = tween(210, easing = ShichengMotion.EmphasizedDecelerate)
                            )
                        }
                        launch {
                            scaleAnim.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(210, easing = ShichengMotion.EmphasizedDecelerate)
                            )
                        }
                    }
                } else {
                    isInitialMount = false
                    if (alphaAnim.value <= 0.004f) {
                        alphaAnim.snapTo(0f)
                        offsetAnim.snapTo(0f)
                        scaleAnim.snapTo(0.988f)
                        return@LaunchedEffect
                    }
                    val exitOffset = if (movingForward) -0.022f else 0.022f
                    coroutineScope {
                        launch {
                            alphaAnim.animateTo(
                                targetValue = 0f,
                                animationSpec = tween(85, easing = FastOutLinearInEasing)
                            )
                        }
                        launch {
                            offsetAnim.animateTo(
                                targetValue = exitOffset,
                                animationSpec = tween(95, easing = FastOutLinearInEasing)
                            )
                        }
                        launch {
                            scaleAnim.animateTo(
                                targetValue = 0.992f,
                                animationSpec = tween(95, easing = FastOutLinearInEasing)
                            )
                        }
                    }
                }
            }
        }
    }

    Layout(
        modifier = modifier,
        content = {
            visitedTabs.forEach { tab ->
                key(tab) {
                    val alphaAnim = alphaAnims[tab]
                    val offsetAnim = offsetAnims[tab]
                    val scaleAnim = scaleAnims[tab]
                    Box(
                        modifier = Modifier
                            .layoutId(tab)
                            .fillMaxSize()
                            .graphicsLayer {
                                val a = alphaAnim?.value ?: if (tab == activeTab) 1f else 0f
                                val ox = offsetAnim?.value ?: 0f
                                val sc = scaleAnim?.value ?: 1f
                                alpha = a
                                translationX = ox * size.width
                                scaleX = sc
                                scaleY = sc
                                compositingStrategy = if (a in 0.005f..0.995f) {
                                    CompositingStrategy.Offscreen
                                } else {
                                    CompositingStrategy.Auto
                                }
                            }
                    ) {
                        content(tab)
                    }
                }
            }
        }
    ) { measurables, constraints ->
        val activeMeasurable = measurables.firstOrNull { it.layoutId == activeTab }
        val fadingPlaceables = measurables.mapNotNull { m ->
            val key = m.layoutId as? TopTabKey ?: return@mapNotNull null
            if (key == activeTab) return@mapNotNull null
            val a = alphaAnims[key]?.value ?: 0f
            when {
                a > 0.004f -> m.measure(constraints)
                key == prewarmingTab -> {
                    // Silent off-screen measure to warm LazyColumn/Pager/Canvas layouts without placing/drawing
                    m.measure(constraints)
                    null
                }
                else -> null
            }
        }
        val activePlaceable = activeMeasurable?.measure(constraints)

        layout(constraints.maxWidth, constraints.maxHeight) {
            fadingPlaceables.forEach { it.placeRelative(0, 0) }
            activePlaceable?.placeRelative(0, 0)
        }
    }
}
