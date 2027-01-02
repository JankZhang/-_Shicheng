package com.example.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.core.AppUsageGuide
import com.example.core.DateTimeUtil
import com.example.core.UsageGuideCategory
import com.example.ui.habits.HabitHaptics
import com.example.data.local.AppPreferences
import com.example.data.local.DefaultDueRule
import com.example.data.local.IconAliasOption
import com.example.data.local.SettingsSectionId
import com.example.data.local.SwipeAction
import com.example.data.local.WidgetBgOpacity
import com.example.data.local.WidgetTaskScope
import com.example.data.local.WidgetThemeMode
import com.example.data.local.TaskPriority
import com.example.system.AppLockManager
import com.example.system.BiometricAvailability
import com.example.system.OriginOsHelper
import com.example.ui.PermissionStatusSnapshot
import com.example.ui.ShichengViewModel
import com.example.ui.components.pressScale
import com.example.ui.components.rememberCachedDrawableBitmap
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.LocalShichengAtmosphere
import com.example.ui.theme.ThemeStyleGallery
import com.example.ui.theme.TonalPillChip
import kotlinx.coroutines.launch

internal data class SettingsCallbacks(
    val onPickDigestTime: () -> Unit,
    val onOpenWhitelist: () -> Unit,
    val onOpenTemplates: () -> Unit,
    val onOpenRestoreDialog: () -> Unit,
    val onOpenPurgeRetentionSheet: () -> Unit,
    val onExportJson: () -> Unit,
    val onImportJson: () -> Unit,
    val onExportIcs: () -> Unit,
    val onImportIcs: () -> Unit,
    val onExportCsv: () -> Unit,
    val onSyncSystemCalendar: () -> Unit,
    val onOpenNotifications: () -> Unit,
    val onOpenStats: () -> Unit,
    val onOpenChangelog: () -> Unit,
    val onReplayOnboarding: () -> Unit,
    val onOpenOriginOsGuide: () -> Unit,
    val onOpenCrashReports: () -> Unit,
    val onLaunchGuideEntry: (com.example.core.UsageGuideEntry) -> Unit = {}
)

@Composable
internal fun SettingsSectionBody(
    sectionId: SettingsSectionId,
    vm: ShichengViewModel,
    prefs: AppPreferences,
    perms: PermissionStatusSnapshot,
    callbacks: SettingsCallbacks
) {
    when (sectionId) {
        SettingsSectionId.APPEARANCE -> AppearanceSectionContent(vm, prefs)
        SettingsSectionId.CALENDAR_DISPLAY -> CalendarDisplaySectionContent(vm, prefs)
        SettingsSectionId.APP_LOCK -> AppLockSectionContent(vm, prefs)
        SettingsSectionId.GESTURES_NAV_WIDGET -> GesturesNavWidgetSectionContent(vm, prefs)
        SettingsSectionId.NOTIFICATIONS -> NotificationsSectionContent(vm, prefs, perms, callbacks.onPickDigestTime)
        SettingsSectionId.FOCUS_BLOCKER -> FocusBlockerSectionContent(vm, prefs, perms, callbacks.onOpenWhitelist)
        SettingsSectionId.TASK_DEFAULTS -> TaskDefaultsSectionContent(vm, prefs, callbacks.onOpenTemplates)
        SettingsSectionId.LOCAL_BACKUP -> LocalBackupSectionContent(
            vm = vm,
            prefs = prefs,
            onOpenRestoreDialog = callbacks.onOpenRestoreDialog,
            onOpenPurgeRetentionSheet = callbacks.onOpenPurgeRetentionSheet
        )
        SettingsSectionId.IMPORT_EXPORT -> ImportExportSectionContent(
            onExportJson = callbacks.onExportJson,
            onImportJson = callbacks.onImportJson,
            onExportIcs = callbacks.onExportIcs,
            onImportIcs = callbacks.onImportIcs,
            onExportCsv = callbacks.onExportCsv
        )
        SettingsSectionId.SYSTEM_CALENDAR -> SystemCalendarSectionContent(vm, prefs, callbacks.onSyncSystemCalendar)
        SettingsSectionId.FEATURE_ENTRIES -> FeatureEntriesSectionContent(
            onOpenNotifications = callbacks.onOpenNotifications,
            onOpenStats = callbacks.onOpenStats,
            onReplayOnboarding = callbacks.onReplayOnboarding
        )
        SettingsSectionId.USER_GUIDE -> UserGuideSectionContent(
            onReplayOnboarding = callbacks.onReplayOnboarding,
            onLaunchGuideEntry = callbacks.onLaunchGuideEntry
        )
        SettingsSectionId.KEEP_ALIVE_DIAG -> KeepAliveDiagSectionContent(
            onOpenOriginOsGuide = callbacks.onOpenOriginOsGuide,
            onOpenCrashReports = callbacks.onOpenCrashReports
        )
        SettingsSectionId.ABOUT -> AboutSectionContent(vm, callbacks.onOpenChangelog)
    }
}

@Composable
private fun AppearanceSectionContent(vm: ShichengViewModel, prefs: AppPreferences) {
    val scope = rememberCoroutineScope()
    val atmosphere = LocalShichengAtmosphere.current
    val effectiveStyle = atmosphere.style

    ThemeStyleGallery(
        selectedStyle = effectiveStyle,
        onSelectStyle = { style ->
            scope.launch {
                vm.prefs.setThemeStyle(style)
                vm.prefs.setThemeMode(if (style.isDark) AppThemeMode.DARK else AppThemeMode.LIGHT)
                vm.refreshWidgetsNow()
            }
        }
    )

    SettingsSwitchRow(
        title = "跟随系统切换深浅",
        subtitle = null,
        checked = prefs.themeMode == AppThemeMode.SYSTEM
    ) { follow ->
        scope.launch {
            vm.prefs.setThemeMode(
                if (follow) AppThemeMode.SYSTEM
                else if (prefs.themeStyle.isDark) AppThemeMode.DARK else AppThemeMode.LIGHT
            )
            vm.refreshWidgetsNow()
        }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        SettingsSwitchRow("系统壁纸取色", null, prefs.dynamicColor) {
            scope.launch { vm.prefs.setDynamicColor(it) }
        }
    }

    Text("应用图标", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        val iconMeta = listOf(
            Triple(IconAliasOption.BLUE, R.drawable.img_app_icon_shicheng, "深钴蓝"),
            Triple(IconAliasOption.TEAL, R.drawable.img_app_icon_teal, "青碧玉"),
            Triple(IconAliasOption.AMBER, R.drawable.img_app_icon_amber, "琥珀金")
        )
        iconMeta.forEach { (opt, resId, caption) ->
            val sel = prefs.iconAlias == opt
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .pressScale()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { vm.switchIconAlias(opt) },
                shape = RoundedCornerShape(16.dp),
                color = if (sel) MaterialTheme.colorScheme.primaryContainer else atmosphere.tonalPillBg
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val iconBmp = rememberCachedDrawableBitmap(resId, reqMaxPx = 220)
                    if (iconBmp != null) {
                        Image(
                            bitmap = iconBmp,
                            contentDescription = caption,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(13.dp))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        )
                    }
                    Text(
                        caption,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                        color = if (sel) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarDisplaySectionContent(vm: ShichengViewModel, prefs: AppPreferences) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showRoutineSheet by remember { mutableStateOf(false) }
    val routineConfig = remember(prefs.dailyRoutineJson) {
        com.example.core.DailyRoutineConfig.parse(prefs.dailyRoutineJson)
    }
    val enabledRoutineCount = routineConfig.enabledCount()

    Text("每周起始日", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(1 to "周一", 7 to "周日", 6 to "周六").forEach { (d, l) ->
            TonalPillChip(
                label = l,
                selected = prefs.weekStartDay == d,
                onClick = { scope.launch { vm.prefs.setWeekStartDay(d) } }
            )
        }
    }
    SettingsSwitchRow("显示农历与节气", null, prefs.showLunar) { scope.launch { vm.prefs.setShowLunar(it) } }
    SettingsSwitchRow("显示法定节假日", null, prefs.showHolidays) { scope.launch { vm.prefs.setShowHolidays(it) } }
    SettingsSwitchRow("日历中叠加显示课程表", "在月/周/日/日程视图中同步展示排课安排", prefs.calendarShowCourses) {
        scope.launch {
            vm.prefs.setCalendarShowCourses(it)
            com.example.widgets.WidgetMidnightScheduler.scheduleNextCourseBoundaryRefreshAsync(context)
            vm.refreshWidgetsNow()
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { showRoutineSheet = true }
            .padding(vertical = 8.dp, horizontal = 2.dp)
            .testTag("settings_calendar_daily_routine_row"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("固定作息时间", style = MaterialTheme.typography.bodyMedium)
            Text(
                text = if (enabledRoutineCount > 0) {
                    "已启用 $enabledRoutineCount 个时段 · 仅在日视图背景展示并避让排程"
                } else {
                    "未开启 · 配置早餐、午休、睡眠等日视图参考时段"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (enabledRoutineCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = "配置固定作息时间",
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    Text("日程视图跨度", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(7, 14, 30, 60).forEach { days ->
            TonalPillChip(
                label = "${days}天",
                selected = prefs.agendaRangeDays == days,
                onClick = { scope.launch { vm.prefs.setAgendaRangeDays(days) } }
            )
        }
    }

    if (showRoutineSheet) {
        com.example.ui.calendar.DailyRoutineSheet(
            config = routineConfig,
            onUpdateConfig = { updated ->
                scope.launch {
                    vm.prefs.setDailyRoutineJson(com.example.core.DailyRoutineConfig.serialize(updated))
                }
            },
            onDismiss = { showRoutineSheet = false }
        )
    }
}

@Composable
private fun AppLockSectionContent(vm: ShichengViewModel, prefs: AppPreferences) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    SettingsSwitchRow("启用应用锁", "启动或后台超时后需解锁", prefs.appLockEnabled) { enable ->
        if (enable) {
            when (val av = AppLockManager.checkAvailability(context)) {
                is BiometricAvailability.Available -> scope.launch { vm.prefs.setAppLockEnabled(true) }
                is BiometricAvailability.Unavailable -> vm.showMessage(av.reason)
            }
        } else {
            scope.launch { vm.prefs.setAppLockEnabled(false) }
        }
    }
    if (prefs.appLockEnabled) {
        Text("自动锁定超时", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0 to "立即", 1 to "1分钟", 5 to "5分钟", 15 to "15分钟").forEach { (m, l) ->
                TonalPillChip(
                    label = l,
                    selected = prefs.appLockTimeoutMinutes == m,
                    onClick = { scope.launch { vm.prefs.setAppLockTimeout(m) } }
                )
            }
        }
    }
}

@Composable
private fun GesturesNavWidgetSectionContent(vm: ShichengViewModel, prefs: AppPreferences) {
    val scope = rememberCoroutineScope()
    Text("右滑任务卡片", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SwipeAction.entries.forEach { act ->
            TonalPillChip(
                label = act.label,
                selected = prefs.swipeRightAction == act,
                onClick = { scope.launch { vm.prefs.setSwipeRightAction(act) } }
            )
        }
    }
    Text("左滑任务卡片", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SwipeAction.entries.forEach { act ->
            TonalPillChip(
                label = act.label,
                selected = prefs.swipeLeftAction == act,
                onClick = { scope.launch { vm.prefs.setSwipeLeftAction(act) } }
            )
        }
    }
    Text("底部导航栏", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    SettingsSwitchRow("显示「日历」", null, prefs.showNavCalendar) { scope.launch { vm.prefs.setNavVisibility(calendar = it) } }
    SettingsSwitchRow("显示「习惯」", null, prefs.showNavHabits) { scope.launch { vm.prefs.setNavVisibility(habits = it) } }
    SettingsSwitchRow("显示「专注」", null, prefs.showNavFocus) { scope.launch { vm.prefs.setNavVisibility(focus = it) } }
    SettingsSwitchRow("显示「倒计时」", null, prefs.showNavCountdown) { scope.launch { vm.prefs.setNavVisibility(countdown = it) } }
    Text("小组件列表条数", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf(3 to "3条", 5 to "5条", 8 to "8条", 0 to "全部(滚动)").forEach { (c, label) ->
            TonalPillChip(
                label = label,
                selected = prefs.widgetDisplayCount == c,
                onClick = { vm.updateWidgetSettings(count = c) },
                modifier = Modifier.testTag("widget_count_$c")
            )
        }
    }
    Text("任务小组件默认范围", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        WidgetTaskScope.entries.forEach { scopeOption ->
            TonalPillChip(
                label = scopeOption.label,
                selected = prefs.widgetTaskScope == scopeOption,
                onClick = { vm.updateWidgetSettings(taskScope = scopeOption) },
                modifier = Modifier.testTag("widget_task_scope_${scopeOption.name.lowercase()}")
            )
        }
    }
    Text("小组件主题", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        WidgetThemeMode.entries.forEach { m ->
            TonalPillChip(
                label = m.label,
                selected = prefs.widgetThemeMode == m,
                onClick = { vm.updateWidgetSettings(theme = m) },
                modifier = Modifier.testTag("widget_theme_${m.name.lowercase()}")
            )
        }
    }
    Text("小组件背景透明度", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        WidgetBgOpacity.entries.forEach { op ->
            TonalPillChip(
                label = op.label,
                selected = prefs.widgetBgOpacity == op,
                onClick = { vm.updateWidgetSettings(opacity = op) },
                modifier = Modifier.testTag("widget_opacity_${op.name.lowercase()}")
            )
        }
    }
}

@Composable
private fun NotificationsSectionContent(
    vm: ShichengViewModel,
    prefs: AppPreferences,
    perms: PermissionStatusSnapshot,
    onPickDigestTime: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    SettingsActionRow(
        title = "通知权限",
        subtitle = if (perms.hasNotificationPermission) "已开启" else "未开启",
        onClick = { OriginOsHelper.openNotificationSettings(context) }
    )
    SettingsActionRow(
        title = "精确闹钟权限",
        subtitle = if (perms.canScheduleExactAlarms) "已授权" else "未授权",
        onClick = { OriginOsHelper.openExactAlarmSettings(context) }
    )
    SettingsSwitchRow("锁屏隐藏提醒详情", null, prefs.lockScreenHideContent) {
        scope.launch { vm.prefs.setLockScreenHideContent(it) }
    }
    SettingsSwitchRow("每日摘要推送", "每日 ${prefs.dailyDigestTimeHm} 推送今日汇总", prefs.dailyDigestEnabled) {
        scope.launch {
            vm.prefs.setDailyDigest(it)
            vm.reminderScheduler.scheduleDebouncedRebuild()
        }
    }
    if (prefs.dailyDigestEnabled) {
        SettingsActionRow("每日摘要时间", prefs.dailyDigestTimeHm, onClick = onPickDigestTime)
    }
    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    SettingsSwitchRow(
        title = "晨间定调提醒",
        subtitle = "每日 ${prefs.morningReminderTimeHm} 提醒 30 秒定调今日重点",
        checked = prefs.morningReminderEnabled
    ) { enabled ->
        scope.launch {
            vm.prefs.updateRitualReminders(morningEnabled = enabled)
            com.example.system.RitualReminderScheduler.syncKind(context, vm.prefs.getSnapshot(), com.example.system.RitualReminderScheduler.KIND_MORNING)
        }
    }
    if (prefs.morningReminderEnabled) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("07:30", "08:00", "08:30", "09:00", "09:30").forEach { hm ->
                FilterChip(
                    selected = prefs.morningReminderTimeHm == hm,
                    onClick = {
                        scope.launch {
                            vm.prefs.updateRitualReminders(morningTimeHm = hm)
                            com.example.system.RitualReminderScheduler.syncKind(context, vm.prefs.getSnapshot(), com.example.system.RitualReminderScheduler.KIND_MORNING)
                        }
                    },
                    label = { Text(hm) }
                )
            }
        }
    }
    SettingsSwitchRow(
        title = "晚间收尾仪式提醒",
        subtitle = "每日 ${prefs.eveningWindDownTimeHm} 提醒回顾战果与顺延待办",
        checked = prefs.eveningReminderEnabled
    ) { enabled ->
        scope.launch {
            vm.prefs.updateRitualReminders(eveningEnabled = enabled)
            com.example.system.RitualReminderScheduler.syncKind(context, vm.prefs.getSnapshot(), com.example.system.RitualReminderScheduler.KIND_EVENING)
        }
    }
    SettingsSwitchRow(
        title = "连胜断签急救提醒",
        subtitle = "晚间 ${prefs.eveningWindDownTimeHm} 若今日尚未点亮自律日，主动发保火苗提醒",
        checked = prefs.streakRescueReminderEnabled
    ) { enabled ->
        scope.launch {
            vm.prefs.updateRitualReminders(streakRescueEnabled = enabled)
            com.example.system.RitualReminderScheduler.syncKind(context, vm.prefs.getSnapshot(), com.example.system.RitualReminderScheduler.KIND_EVENING)
        }
    }
    if (prefs.eveningReminderEnabled || prefs.streakRescueReminderEnabled) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("20:30", "21:00", "21:30", "22:00", "22:30").forEach { hm ->
                FilterChip(
                    selected = prefs.eveningWindDownTimeHm == hm,
                    onClick = {
                        scope.launch {
                            vm.prefs.updateRitualReminders(eveningTimeHm = hm)
                            com.example.system.RitualReminderScheduler.syncKind(context, vm.prefs.getSnapshot(), com.example.system.RitualReminderScheduler.KIND_EVENING)
                        }
                    },
                    label = { Text(hm) }
                )
            }
        }
    }
    SettingsSwitchRow(
        title = "周日复盘信送达通知",
        subtitle = "每周日 ${prefs.weeklyReviewReminderTimeHm} 送达本周复盘信与黄金时段画像",
        checked = prefs.weeklyReviewReminderEnabled
    ) { enabled ->
        scope.launch {
            vm.prefs.updateRitualReminders(weeklyReviewEnabled = enabled)
            com.example.system.RitualReminderScheduler.syncKind(context, vm.prefs.getSnapshot(), com.example.system.RitualReminderScheduler.KIND_WEEKLY)
        }
    }
    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    SettingsSwitchRow(
        title = "未处理时 10 分钟追提醒",
        subtitle = "关闭时到点仅提醒 1 次；开启后每隔 10 分钟补提醒 1 次（最多共 3 次），划掉或点开通知后自动停止",
        checked = prefs.reminderPersistentRetryEnabled,
        modifier = Modifier.testTag("settings_reminder_persistent_retry_switch")
    ) { enabled ->
        scope.launch {
            vm.prefs.setReminderPersistentRetryEnabled(enabled)
            if (!enabled) {
                vm.reminderScheduler.cancelAllRetryAlarmsAsync()
            }
        }
    }
    SettingsSwitchRow(
        title = "静音模式下提醒仍强振动",
        subtitle = "任务、日程、课程与倒计时在静音时同样振动",
        checked = prefs.silentModeForceVibrate
    ) { enabled ->
        scope.launch { vm.prefs.setSilentModeForceVibrate(enabled) }
        if (enabled) {
            HabitHaptics.triggerHabitReminder(context)
        }
    }
    SettingsSwitchRow(
        title = "习惯打卡振动反馈",
        subtitle = "静音模式下同样生效",
        checked = prefs.habitHapticsEnabled
    ) { enabled ->
        scope.launch { vm.prefs.setHabitHapticsEnabled(enabled) }
        if (enabled) {
            val fired = HabitHaptics.triggerHabitComplete(context, view, isMilestone = false, enabled = true)
            if (!fired) vm.showMessage("当前设备未检测到可用振动马达")
        }
    }
    if (prefs.habitHapticsEnabled) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = {
                    val fired = HabitHaptics.triggerStepTick(context, view, enabled = true)
                    if (!fired) vm.showMessage("当前设备未检测到可用振动马达")
                },
                modifier = Modifier.weight(1f).testTag("settings_test_habit_tick_vibrate")
            ) {
                Text("试震：单次打卡")
            }
            FilledTonalButton(
                onClick = {
                    val fired = HabitHaptics.triggerHabitComplete(context, view, isMilestone = false, enabled = true)
                    if (!fired) vm.showMessage("当前设备未检测到可用振动马达")
                },
                modifier = Modifier.weight(1f).testTag("settings_test_habit_complete_vibrate")
            ) {
                Text("试震：目标达成")
            }
        }
        TextButton(
            onClick = {
                runCatching {
                    context.startActivity(
                        android.content.Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }.onFailure { vm.showMessage("无法打开系统声音与振动设置") }
            },
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
            modifier = Modifier.testTag("settings_open_system_sound_settings")
        ) {
            Text(
                text = "若仍无震感，点此检查系统「声音与振动」设置 ›",
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
private fun FocusBlockerSectionContent(
    vm: ShichengViewModel,
    prefs: AppPreferences,
    perms: PermissionStatusSnapshot,
    onOpenWhitelist: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allTasks by vm.tasks.collectAsStateWithLifecycle()
    val allSubtasks by vm.subtasks.collectAsStateWithLifecycle()
    var showGoalExclusionSheet by remember { mutableStateOf(false) }

    com.example.ui.focus.FocusPomodoroConfigControls(vm = vm, prefs = prefs)
    Text("每日专注目标", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf(30, 60, 90, 120, 180).forEach { m ->
            TonalPillChip(
                label = "${m}分",
                selected = prefs.focusDailyGoalMinutes == m,
                onClick = { scope.launch { vm.prefs.updateFocusConfig(dailyGoal = m) } }
            )
        }
    }
    val excludedSummary = remember(prefs.focusGoalExcludedKeywords, prefs.focusGoalExcludedTaskIds, allSubtasks) {
        val activeExcludedSubtaskCount = allSubtasks.count { sub ->
            sub.excludeFromFocusGoal && com.example.core.FocusGoalFilter.encodeSubtaskFocusId(sub.id) !in prefs.focusGoalExcludedTaskIds
        }
        val totalExcludedCount = prefs.focusGoalExcludedTaskIds.size + activeExcludedSubtaskCount
        val parts = buildList {
            if (prefs.focusGoalExcludedKeywords.isNotEmpty()) {
                add("关键词：${prefs.focusGoalExcludedKeywords.take(4).joinToString("、")}${if (prefs.focusGoalExcludedKeywords.size > 4) "等" else ""}")
            }
            if (totalExcludedCount > 0) {
                add("已排除 $totalExcludedCount 项")
            }
        }
        if (parts.isEmpty()) "未设置" else parts.joinToString(" · ")
    }
    SettingsActionRow(
        title = "不计入今日专注目标的任务",
        subtitle = excludedSummary,
        onClick = { showGoalExclusionSheet = true }
    )
    SettingsSwitchRow("专注时屏蔽干扰应用", null, prefs.appBlockerEnabled) {
        scope.launch { vm.prefs.setAppBlockerEnabled(it) }
    }

    if (showGoalExclusionSheet) {
        com.example.ui.focus.FocusGoalExclusionSheet(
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
    SettingsActionRow(
        title = "使用情况访问权限",
        subtitle = if (perms.hasUsageStatsPermission) "已授权" else "未授权（必选）",
        onClick = { OriginOsHelper.openUsageAccessSettings(context) }
    )
    SettingsActionRow(
        title = "悬浮窗权限",
        subtitle = if (perms.hasOverlayPermission) "已授权" else "未授权（必选）",
        onClick = { OriginOsHelper.openOverlaySettings(context) }
    )
    SettingsActionRow(
        title = "无障碍增强",
        subtitle = if (perms.isAccessibilityBlockerEnabled) "已开启" else "未开启（可选）",
        onClick = { OriginOsHelper.openAccessibilitySettings(context) }
    )
    SettingsActionRow("专注白名单", "允许在专注期间打开的应用", onClick = onOpenWhitelist)
}

@Composable
private fun TaskDefaultsSectionContent(
    vm: ShichengViewModel,
    prefs: AppPreferences,
    onOpenTemplates: () -> Unit
) {
    val scope = rememberCoroutineScope()
    Text("默认提醒", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf(-1 to "无", 0 to "准时", 15 to "提前15分", 60 to "提前1时", 1440 to "提前1天").forEach { (m, l) ->
            TonalPillChip(
                label = l,
                selected = prefs.defaultReminderOffsetMinutes == m,
                onClick = { scope.launch { vm.prefs.setDefaultReminder(m) } }
            )
        }
    }
    Text("默认四象限", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf(
            TaskPriority.NONE to "普通",
            TaskPriority.LOW to "紧急",
            TaskPriority.MEDIUM to "重要",
            TaskPriority.HIGH to "重要紧急"
        ).forEach { (p, label) ->
            TonalPillChip(
                label = label,
                selected = prefs.defaultPriority == p,
                onClick = { scope.launch { vm.prefs.setDefaultPriority(p) } }
            )
        }
    }
    Text("默认截止规则", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DefaultDueRule.entries.forEach { r ->
            TonalPillChip(
                label = r.label,
                selected = prefs.defaultDueRule == r,
                onClick = { scope.launch { vm.prefs.setDefaultDueRule(r) } }
            )
        }
    }
    SettingsActionRow("管理任务模板", "套用或编辑任务模板", onClick = onOpenTemplates)
}

@Composable
private fun LocalBackupSectionContent(
    vm: ShichengViewModel,
    prefs: AppPreferences,
    onOpenRestoreDialog: () -> Unit,
    onOpenPurgeRetentionSheet: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val hiddenEntries by vm.hiddenPurgedEntries.collectAsStateWithLifecycle()
    val statusText = when {
        prefs.lastBackupError.isNotEmpty() -> "最近备份失败：${prefs.lastBackupError}"
        prefs.lastBackupAt > 0L -> "上次自动备份：${DateTimeUtil.formatFullDateTime(prefs.lastBackupAt)}（本地保留 ${prefs.lastBackupCount} 份）"
        else -> "数据变动 30 秒后自动备份，最多滚动保留 7 份"
    }
    Text(statusText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(
            onClick = {
                scope.launch {
                    vm.backupManager.performAutoBackup()
                        .onSuccess { c -> vm.showMessage("立即备份完成（约 $c 条核心数据）") }
                        .onFailure { vm.showMessage("备份失败：${it.message}") }
                }
            },
            shape = RoundedCornerShape(12.dp)
        ) { Text("立即备份") }
        Button(
            onClick = onOpenRestoreDialog,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.testTag("settings_restore_backup_button")
        ) {
            Text("从备份/快照恢复")
        }
    }
    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    val delaySummary = if (prefs.trashPurgeDelayDays > 0) {
        "清除后先隐藏 ${prefs.trashPurgeDelayDays} 天再自动彻底清理"
    } else {
        "从回收站清除时立即彻底删除"
    }
    val pendingSuffix = if (hiddenEntries.isNotEmpty()) " · 待清理 ${hiddenEntries.size} 项" else ""
    SettingsActionRow(
        title = "回收站清除后隐藏保留期",
        subtitle = "$delaySummary$pendingSuffix",
        onClick = onOpenPurgeRetentionSheet
    )
}

@Composable
private fun ImportExportSectionContent(
    onExportJson: () -> Unit,
    onImportJson: () -> Unit,
    onExportIcs: () -> Unit,
    onImportIcs: () -> Unit,
    onExportCsv: () -> Unit
) {
    SettingsActionRow("导出 JSON 备份", "全量数据备份", onClick = onExportJson)
    SettingsActionRow("导入 JSON 备份", "导入前自动保存快照", onClick = onImportJson)
    SettingsActionRow("导出日程为 ICS", "标准日历格式", onClick = onExportIcs)
    SettingsActionRow("导入 ICS 日历", "自动去重导入", onClick = onImportIcs)
    SettingsActionRow("导出任务为 CSV", "表格文件", onClick = onExportCsv)
}

@Composable
private fun SystemCalendarSectionContent(
    vm: ShichengViewModel,
    prefs: AppPreferences,
    onSyncSystemCalendar: () -> Unit
) {
    val scope = rememberCoroutineScope()
    SettingsActionRow("立即同步系统日历", "保留本地优先修改", onClick = onSyncSystemCalendar)
    SettingsSwitchRow("启用双向回写", null, prefs.systemCalendarTwoWaySync) {
        scope.launch { vm.prefs.setSystemCalendarTwoWay(it) }
    }
}

@Composable
private fun FeatureEntriesSectionContent(
    onOpenNotifications: () -> Unit,
    onOpenStats: () -> Unit,
    onReplayOnboarding: () -> Unit
) {
    SettingsActionRow("通知中心", "提醒与系统消息", onClick = onOpenNotifications)
    SettingsActionRow("统计与成就", "数据报告与徽章", onClick = onOpenStats)
    SettingsActionRow("重看新手引导", "快速浏览核心功能", onClick = onReplayOnboarding)
}

@Composable
private fun UserGuideSectionContent(
    onReplayOnboarding: () -> Unit,
    onLaunchGuideEntry: (com.example.core.UsageGuideEntry) -> Unit
) {
    val atmosphere = LocalShichengAtmosphere.current
    var selectedCategory by remember { mutableStateOf(UsageGuideCategory.ALL) }
    var expandedId by remember { mutableStateOf<String?>(null) }

    val filteredEntries = remember(selectedCategory) {
        if (selectedCategory == UsageGuideCategory.ALL) {
            AppUsageGuide.entries
        } else {
            AppUsageGuide.entries.filter { it.category == selectedCategory }
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "点击任意词条展开详情，点击「前往体验」即可直接跳转到对应区域并弹出实操指引。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        UsageGuideCategory.entries.forEach { category ->
            TonalPillChip(
                label = category.label,
                selected = selectedCategory == category,
                onClick = { selectedCategory = category },
                modifier = Modifier.testTag("guide_category_${category.name.lowercase()}")
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        filteredEntries.forEach { entry ->
            val isExpanded = expandedId == entry.id
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isExpanded) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    atmosphere.tonalPillBg
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { expandedId = if (isExpanded) null else entry.id }
                    .testTag("guide_item_${entry.id}")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = if (isExpanded) 2 else 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (selectedCategory == UsageGuideCategory.ALL) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                                    ) {
                                        Text(
                                            text = entry.category.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = entry.summary,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = if (isExpanded) 3 else 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (isExpanded) "收起${entry.title}" else "展开${entry.title}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    AnimatedVisibility(
                        visible = isExpanded,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = entry.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 20.sp
                            )
                            Button(
                                onClick = { onLaunchGuideEntry(entry) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 42.dp)
                                    .testTag("guide_jump_${entry.id}")
                            ) {
                                Text(
                                    text = entry.actionLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    SettingsActionRow(
        title = "重看新手引导",
        subtitle = "快速上手核心操作与主题切换",
        onClick = onReplayOnboarding
    )
}

@Composable
private fun KeepAliveDiagSectionContent(
    onOpenOriginOsGuide: () -> Unit,
    onOpenCrashReports: () -> Unit
) {
    SettingsActionRow("后台保活与准时提醒", "适配 OriginOS / vivo / iQOO", onClick = onOpenOriginOsGuide)
    SettingsActionRow("崩溃报告", "本地日志查看与清理", onClick = onOpenCrashReports)
}

@Composable
private fun AboutSectionContent(
    vm: ShichengViewModel,
    onOpenChangelog: () -> Unit
) {
    val context = LocalContext.current
    val dataDir = remember { context.filesDir.absolutePath }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onOpenChangelog)
            .padding(vertical = 2.dp)
    ) {
        val aboutIconBmp = rememberCachedDrawableBitmap(R.drawable.img_app_icon_shicheng, reqMaxPx = 220)
        if (aboutIconBmp != null) {
            Image(
                bitmap = aboutIconBmp,
                contentDescription = "拾程图标",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
        } else {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "拾程 v${BuildConfig.VERSION_NAME}（Build ${BuildConfig.VERSION_CODE}）",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                "纯本地个人规划工具",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    SettingsActionRow(
        title = "更新日志",
        subtitle = "v${BuildConfig.VERSION_NAME} 及历次版本记录",
        onClick = onOpenChangelog
    )
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            "本地数据目录：$dataDir",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("shicheng_dir", dataDir))
            vm.showMessage("已复制数据目录路径")
        }) { Text("复制") }
    }
}

@Composable
internal fun SettingsSwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    modifier: Modifier = Modifier,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
internal fun SettingsActionRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
