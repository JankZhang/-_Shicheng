package com.example

import android.app.Application
import android.content.Context
import com.example.core.CrashLogger
import com.example.data.local.PreferencesRepository
import com.example.data.local.ShichengDatabase
import com.example.data.repository.ShichengRepository
import com.example.system.*
import com.example.widgets.WidgetUpdateBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val containerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val db: ShichengDatabase = ShichengDatabase.getInstance(appContext)
    val prefs: PreferencesRepository = PreferencesRepository(appContext)
    val widgetUpdateBus: WidgetUpdateBus = WidgetUpdateBus(appContext)
    val reminderScheduler: ReminderScheduler = ReminderScheduler(appContext, db, prefs)

    val backupManager: BackupExportManager = BackupExportManager(
        context = appContext,
        db = db,
        prefs = prefs,
        onBeforeRestore = {
            widgetUpdateBus.clearTaskUndoState()
            withContext(Dispatchers.Main.immediate) {
                focusEngine.resetForBackupRestore()
            }
            reminderScheduler.cancelAllScheduledAlarmsAndWork()
        },
        onRestored = {
            withContext(Dispatchers.Main.immediate) {
                focusEngine.reloadSoundPreferences()
            }
            reminderScheduler.scheduleDebouncedRebuild()
            containerScope.launch {
                RitualReminderScheduler.syncAll(appContext, prefs.getSnapshot())
                com.example.widgets.WidgetMidnightScheduler.scheduleNextMidnightRefresh(appContext)
                com.example.widgets.WidgetMidnightScheduler.scheduleNextCourseBoundaryRefresh(appContext)
            }
            widgetUpdateBus.requestRefresh(immediate = true)
        }
    )

    val systemCalendarSync: SystemCalendarSyncManager = SystemCalendarSyncManager(
        context = appContext,
        db = db,
        prefs = prefs,
        onDataMutated = {
            reminderScheduler.scheduleDebouncedRebuild()
            backupManager.notifyDataMutated()
            widgetUpdateBus.requestRefresh()
        }
    )

    val repository: ShichengRepository = ShichengRepository(
        db = db,
        prefs = prefs,
        onDataMutated = {
            reminderScheduler.scheduleDebouncedRebuild()
            backupManager.notifyDataMutated()
            widgetUpdateBus.requestRefresh()
        },
        onDataMutatedNoAlarms = {
            backupManager.notifyDataMutated()
            widgetUpdateBus.requestRefresh()
        },
        onSourceInvalidated = { type, id ->
            reminderScheduler.cancelForSourceAsync(type, id)
        },
        onSourceRescheduled = { type, id ->
            reminderScheduler.cancelRetryAlarmsForSourceAsync(type, id, cancelNotification = true)
        },
        onAchievementUnlocked = { event ->
            AchievementNotifier.notifyUnlocked(appContext, event)
        },
        onSystemCalendarEventsPurged = { systemEventIds ->
            systemCalendarSync.deleteRemoteEventsIfEnabled(systemEventIds)
        }
    )

    val focusEngine: FocusEngine = FocusEngine(
        context = appContext,
        repository = repository,
        prefs = prefs,
        onWidgetTick = {
            widgetUpdateBus.refreshFocusWidgetOnly()
            FocusQuickTileService.requestSync(appContext)
        }
    )
}

class ShichengApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastNightModeMask: Int = 0

    override fun onCreate() {
        super.onCreate()
        CrashLogger.install(this)
        NotificationChannels.ensureAll(this)
        container = AppContainer(this)
        lastNightModeMask = resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK

        // Asynchronous cold-start setup so first frame renders fast (< 2.5s even with 10k tasks!)
        appScope.launch {
            container.backupManager.checkAndCreatePreUpgradeSnapshot()
            container.repository.ensureInitialSeedData()
            container.repository.purgeExpiredHiddenItems()
            val pref = container.prefs.getSnapshot()
            IconAliasManager.applyAlias(this@ShichengApp, pref.iconAlias)
            container.reminderScheduler.ensureSelfCheckWorker()
            container.reminderScheduler.rebuildAllAlarms(logIfRebuilt = false)
            RitualReminderScheduler.syncAll(this@ShichengApp, pref)
            com.example.widgets.WidgetMidnightScheduler.scheduleNextMidnightRefresh(this@ShichengApp)
            com.example.widgets.WidgetMidnightScheduler.scheduleNextCourseBoundaryRefresh(this@ShichengApp)
            container.widgetUpdateBus.requestRefresh()
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        val nightMask = newConfig.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
        if (nightMask != lastNightModeMask) {
            lastNightModeMask = nightMask
            if (::container.isInitialized) {
                container.widgetUpdateBus.requestRefresh(immediate = true)
            }
        }
    }
}
