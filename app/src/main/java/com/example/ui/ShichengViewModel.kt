package com.example.ui

import android.app.Application
import android.content.Intent
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ShichengApp
import com.example.core.AchievementCelebrationEvent
import com.example.core.DateTimeUtil
import com.example.core.DateYmd
import com.example.core.DeepLinkRouter
import com.example.data.local.*
import com.example.data.repository.HiddenPurgedEntry
import com.example.data.repository.SearchResultBundle
import com.example.data.repository.UndoSnapshot
import com.example.system.FocusBlockerAccessibilityService
import com.example.system.FocusUiState
import com.example.system.IconAliasManager
import com.example.system.UsageStatsBlockerMonitor
import com.example.core.DisciplineStreakInfo
import com.example.core.FocusGoalFilter
import com.example.core.GoalTractionInfo
import com.example.core.MotivationAdvancedEngine
import com.example.core.MotivationEngine
import com.example.core.RewardWalletSummary
import com.example.core.TaskDependencyEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PermissionStatusSnapshot(
    val hasNotificationPermission: Boolean = true,
    val canScheduleExactAlarms: Boolean = true,
    val hasUsageStatsPermission: Boolean = false,
    val hasOverlayPermission: Boolean = false,
    val isAccessibilityBlockerEnabled: Boolean = false,
    val hasCalendarReadPermission: Boolean = false,
    val hasCalendarWritePermission: Boolean = false
) {
    val isBlockerPermissionReady: Boolean
        get() = hasUsageStatsPermission || isAccessibilityBlockerEnabled

    val isBlockerDirectJumpReady: Boolean
        get() = isAccessibilityBlockerEnabled || (hasUsageStatsPermission && hasOverlayPermission)
}

data class SnackbarEvent(
    val id: Long = System.nanoTime(),
    val message: String,
    val undoSnapshot: UndoSnapshot? = null
)

sealed interface PendingFocusPreludeLaunch {
    val displayTitle: String?

    data class TaskLaunch(val request: com.example.system.TaskFocusLaunchRequest) : PendingFocusPreludeLaunch {
        override val displayTitle: String? = request.taskTitle
    }

    data class SprintLaunch(val items: List<com.example.system.SprintQueueItem>) : PendingFocusPreludeLaunch {
        override val displayTitle: String? = items.firstOrNull()?.taskTitle
    }
}

data class BlockedTaskPrompt(
    val targetNodeId: Long,
    val targetTitle: String,
    val targetIsSubtask: Boolean,
    val targetParentTitle: String?,
    val blockingPrerequisites: List<com.example.core.PrerequisiteNodeRef>,
    val actionLabel: String
)

class ShichengViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as ShichengApp
    val container = app.container
    val repo = container.repository
    val prefs = container.prefs
    val focusEngine = container.focusEngine
    val backupManager = container.backupManager
    val reminderScheduler = container.reminderScheduler
    val systemCalendarSync = container.systemCalendarSync

    val appPrefsLoaded: StateFlow<AppPreferences?> = prefs.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val appPrefs: StateFlow<AppPreferences> = appPrefsLoaded
        .filterNotNull()
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppPreferences())

    val tasksLoaded: StateFlow<List<TaskEntity>?> = repo.allTasks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val tasks: StateFlow<List<TaskEntity>> = tasksLoaded
        .filterNotNull()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val subtasks: StateFlow<List<SubtaskEntity>> = repo.allSubtasks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reminders: StateFlow<List<TaskReminderEntity>> = repo.allReminders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val listsLoaded: StateFlow<List<TaskListEntity>?> = repo.allLists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val lists: StateFlow<List<TaskListEntity>> = listsLoaded
        .filterNotNull()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val listGroups: StateFlow<List<TaskListGroupEntity>> = repo.allListGroups
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sections: StateFlow<List<TaskSectionEntity>> = repo.allSections
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val tags: StateFlow<List<TagEntity>> = repo.allTags
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val smartListsLoaded: StateFlow<List<SmartListEntity>?> = repo.allSmartLists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val smartLists: StateFlow<List<SmartListEntity>> = smartListsLoaded
        .filterNotNull()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val kanbanColumns: StateFlow<List<KanbanColumnEntity>> = repo.allKanbanColumns
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val templates: StateFlow<List<TaskTemplateEntity>> = repo.allTemplates
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val events: StateFlow<List<CalendarEventEntity>> = repo.allEvents
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val busyBlocks: StateFlow<List<BusyBlockEntity>> = repo.allBusyBlocks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val habits: StateFlow<List<HabitEntity>> = repo.allHabits
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val habitGroups: StateFlow<List<HabitGroupEntity>> = repo.allHabitGroups
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val habitLogs: StateFlow<List<HabitLogEntity>> = repo.allHabitLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val habitFreezes: StateFlow<List<HabitFreezeEntity>> = repo.allHabitFreezes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val countdowns: StateFlow<List<CountdownEntity>> = repo.allCountdowns
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val courses: StateFlow<List<CourseEntity>> = repo.allCourses
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val periodTimes: StateFlow<List<PeriodTimeEntity>> = repo.allPeriodTimes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val focusSessions: StateFlow<List<FocusSessionEntity>> = repo.allFocusSessions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val namedTimers: StateFlow<List<NamedTimerEntity>> = repo.allNamedTimers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notifications: StateFlow<List<NotificationRecordEntity>> = repo.allNotifications
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unreadNotificationCount: StateFlow<Int> = repo.unreadNotificationCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val searchHistory: StateFlow<List<SearchHistoryEntity>> = repo.searchHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val achievementLocks: StateFlow<List<AchievementLockEntity>> = repo.achievementLocks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val completedTaskRecords: StateFlow<List<CompletedTaskRecordEntity>> = repo.allCompletedTaskRecords
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val hiddenPurgedEntries: StateFlow<List<HiddenPurgedEntry>> = combine(
        repo.hiddenPurgedTasks,
        repo.hiddenPurgedEvents,
        repo.hiddenPurgedHabits,
        repo.hiddenPurgedCountdowns,
        repo.hiddenPurgedCourses
    ) { tasks, events, habits, countdowns, courses ->
        buildList {
            tasks.forEach {
                add(HiddenPurgedEntry("task", if (it.isNote) "笔记" else "任务", it.id, it.title.ifBlank { "(无标题)" }, it.purgedAt ?: it.updatedAt))
            }
            events.filterNot { com.example.core.TimeboxEventUtil.isTaskTimeboxEvent(it) }.forEach {
                add(HiddenPurgedEntry("event", "日程", it.id, it.title.ifBlank { "(无标题)" }, it.purgedAt ?: it.updatedAt))
            }
            habits.forEach {
                add(HiddenPurgedEntry("habit", "习惯", it.id, it.name.ifBlank { "(未命名)" }, it.purgedAt ?: it.createdAt))
            }
            countdowns.forEach {
                add(HiddenPurgedEntry("countdown", "倒计时", it.id, it.name.ifBlank { "(未命名)" }, it.purgedAt ?: it.createdAt))
            }
            courses.forEach {
                add(HiddenPurgedEntry("course", "课程", it.id, it.name.ifBlank { "(未命名)" }, it.purgedAt ?: System.currentTimeMillis()))
            }
        }.sortedByDescending { it.purgedAt }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val focusState: StateFlow<FocusUiState> = focusEngine.state

    private val _permissions = MutableStateFlow(PermissionStatusSnapshot())
    val permissions: StateFlow<PermissionStatusSnapshot> = _permissions.asStateFlow()
    private var refreshPermissionsJob: kotlinx.coroutines.Job? = null

    private val _snackbarEvents = MutableSharedFlow<SnackbarEvent>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<SnackbarEvent> = _snackbarEvents.asSharedFlow()

    private val _deepLinkChannel = Channel<DeepLinkRouter.DeepLinkTarget>(Channel.BUFFERED)
    val deepLinkEvents: Flow<DeepLinkRouter.DeepLinkTarget> = _deepLinkChannel.receiveAsFlow()

    @Volatile
    private var pendingShareIntent: Intent? = null

    fun queuePendingShareIntent(intent: Intent) {
        pendingShareIntent = intent
    }

    fun consumePendingShareIntent(): Intent? {
        val queued = pendingShareIntent
        pendingShareIntent = null
        return queued
    }

    private val _manualCelebrations = MutableSharedFlow<AchievementCelebrationEvent>(extraBufferCapacity = 8)
    val achievementCelebrations: SharedFlow<AchievementCelebrationEvent> =
        merge(repo.achievementCelebrations, _manualCelebrations)
            .shareIn(viewModelScope, SharingStarted.Eagerly, replay = 0)

    private val _activeTagFilter = MutableStateFlow<String?>(null)
    val activeTagFilter: StateFlow<String?> = _activeTagFilter.asStateFlow()

    private val _isFocusFullscreen = MutableStateFlow(false)
    val isFocusFullscreen: StateFlow<Boolean> = _isFocusFullscreen.asStateFlow()

    data class CalendarModeOverride(
        val token: Long,
        val modeName: String,
        val resetToToday: Boolean = false
    )

    private val _calendarModeOverride = MutableStateFlow<CalendarModeOverride?>(null)
    val calendarModeOverride: StateFlow<CalendarModeOverride?> = _calendarModeOverride.asStateFlow()

    private val _pendingFocusPrelude = MutableStateFlow<PendingFocusPreludeLaunch?>(null)
    val pendingFocusPrelude: StateFlow<PendingFocusPreludeLaunch?> = _pendingFocusPrelude.asStateFlow()

    private val _pendingFocusSwitchConfirm = MutableStateFlow<PendingFocusPreludeLaunch?>(null)
    val pendingFocusSwitchConfirm: StateFlow<PendingFocusPreludeLaunch?> = _pendingFocusSwitchConfirm.asStateFlow()

    private val _pendingBlockedTaskPrompt = MutableStateFlow<BlockedTaskPrompt?>(null)
    val pendingBlockedTaskPrompt: StateFlow<BlockedTaskPrompt?> = _pendingBlockedTaskPrompt.asStateFlow()

    fun dismissBlockedTaskPrompt() {
        _pendingBlockedTaskPrompt.value = null
    }

    @Volatile
    private var cachedPrereqPair: Pair<String, Map<Long, List<Long>>>? = null
    @Volatile
    private var cachedTasksPair: Pair<List<TaskEntity>, Map<Long, TaskEntity>>? = null
    @Volatile
    private var cachedSubtasksPair: Pair<List<SubtaskEntity>, Map<Long, SubtaskEntity>>? = null
    @Volatile
    private var cachedCompletedPair: Pair<List<CompletedTaskRecordEntity>, Set<Long>>? = null

    private fun parsedPrereqMap(json: String = appPrefs.value.taskPrerequisitesJson): Map<Long, List<Long>> {
        val snap = cachedPrereqPair
        if (snap != null && snap.first == json) return snap.second
        val parsed = TaskDependencyEngine.parsePrerequisites(json)
        cachedPrereqPair = json to parsed
        return parsed
    }

    private fun cachedTasksMap(): Map<Long, TaskEntity> {
        val current = tasks.value
        val snap = cachedTasksPair
        if (snap != null && snap.first === current) return snap.second
        val map = current.associateBy { it.id }
        cachedTasksPair = current to map
        return map
    }

    private fun cachedSubtasksMap(): Map<Long, SubtaskEntity> {
        val current = subtasks.value
        val snap = cachedSubtasksPair
        if (snap != null && snap.first === current) return snap.second
        val map = current.associateBy { it.id }
        cachedSubtasksPair = current to map
        return map
    }

    private fun cachedCompletedIdSet(): Set<Long> {
        val current = completedTaskRecords.value
        val snap = cachedCompletedPair
        if (snap != null && snap.first === current) return snap.second
        val set = TaskDependencyEngine.extractCompletedRecordIds(current)
        cachedCompletedPair = current to set
        return set
    }

    fun findBlockingPrerequisitesForTask(rawNodeId: Long?): List<com.example.core.PrerequisiteNodeRef> {
        val nodeId = rawNodeId ?: return emptyList()
        if (!TaskDependencyEngine.isValidNodeId(nodeId)) return emptyList()
        val prereqMap = parsedPrereqMap()
        if (prereqMap.isEmpty()) return emptyList()
        return TaskDependencyEngine.blockingPrerequisitesForNode(
            nodeId = nodeId,
            tasksById = cachedTasksMap(),
            subtasksById = cachedSubtasksMap(),
            prerequisitesMap = prereqMap,
            completedRecordIds = cachedCompletedIdSet(),
            today = DateTimeUtil.today()
        )
    }

    fun checkTaskUnlockedOrPrompt(
        rawNodeId: Long?,
        actionLabel: String,
        includeUndoneSubtaskPrerequisites: Boolean = false
    ): Boolean {
        val nodeId = rawNodeId ?: return true
        if (!TaskDependencyEngine.isValidNodeId(nodeId)) return true
        val prereqMap = parsedPrereqMap()
        if (prereqMap.isEmpty()) return true
        val tasksById = cachedTasksMap()
        val subtasksById = cachedSubtasksMap()
        val blocking = TaskDependencyEngine.blockingPrerequisitesForNode(
            nodeId = nodeId,
            tasksById = tasksById,
            subtasksById = subtasksById,
            prerequisitesMap = prereqMap,
            completedRecordIds = cachedCompletedIdSet(),
            today = DateTimeUtil.today(),
            includeUndoneSubtaskPrerequisites = includeUndoneSubtaskPrerequisites
        )
        if (blocking.isEmpty()) return true
        val targetRef = TaskDependencyEngine.resolveNodeRef(nodeId, tasksById, subtasksById) ?: return true
        _pendingBlockedTaskPrompt.value = BlockedTaskPrompt(
            targetNodeId = nodeId,
            targetTitle = targetRef.displayTitle,
            targetIsSubtask = targetRef.isSubtask,
            targetParentTitle = targetRef.parentTitle,
            blockingPrerequisites = blocking,
            actionLabel = actionLabel
        )
        return false
    }

    fun checkTaskUnlockedWithDraftPrerequisitesOrPrompt(
        rawNodeId: Long?,
        draftDirectPrerequisiteIds: List<Long>,
        actionLabel: String,
        includeUndoneSubtaskPrerequisites: Boolean = false
    ): Boolean {
        val nodeId = rawNodeId ?: return true
        if (!TaskDependencyEngine.isValidNodeId(nodeId)) return true
        val prereqMap = parsedPrereqMap().toMutableMap()
        val sanitizedDraft = draftDirectPrerequisiteIds.filter { TaskDependencyEngine.isValidNodeId(it) && it != nodeId }.distinct()
        if (sanitizedDraft.isEmpty()) {
            prereqMap.remove(nodeId)
        } else {
            prereqMap[nodeId] = sanitizedDraft
        }
        val tasksById = cachedTasksMap()
        val subtasksById = cachedSubtasksMap()
        val blocking = TaskDependencyEngine.blockingPrerequisitesForNode(
            nodeId = nodeId,
            tasksById = tasksById,
            subtasksById = subtasksById,
            prerequisitesMap = prereqMap,
            completedRecordIds = cachedCompletedIdSet(),
            today = DateTimeUtil.today(),
            includeUndoneSubtaskPrerequisites = includeUndoneSubtaskPrerequisites
        )
        if (blocking.isEmpty()) return true
        val targetRef = TaskDependencyEngine.resolveNodeRef(nodeId, tasksById, subtasksById) ?: return true
        _pendingBlockedTaskPrompt.value = BlockedTaskPrompt(
            targetNodeId = nodeId,
            targetTitle = targetRef.displayTitle,
            targetIsSubtask = targetRef.isSubtask,
            targetParentTitle = targetRef.parentTitle,
            blockingPrerequisites = blocking,
            actionLabel = actionLabel
        )
        return false
    }

    suspend fun syncTaskPrerequisitesNow(
        nodeId: Long,
        prerequisiteIds: List<Long>,
        subtasksById: Map<Long, SubtaskEntity>
    ) {
        prefs.setTaskPrerequisites(nodeId, prerequisiteIds, subtasksById)
        val latestJson = prefs.getSnapshot().taskPrerequisitesJson
        kotlinx.coroutines.withTimeoutOrNull(500L) {
            appPrefs.first { it.taskPrerequisitesJson == latestJson }
        }
    }

    fun setTagFilter(tag: String?) {
        _activeTagFilter.value = tag
    }

    suspend fun renameTag(tag: TagEntity, newName: String): Result<String> {
        val clean = com.example.data.repository.ShichengRepository.normalizeSmartListTag(newName)
        val res = repo.renameTag(tag, clean)
        if (res.isSuccess && _activeTagFilter.value == tag.name) {
            _activeTagFilter.value = clean
        }
        return res.map { clean }
    }

    suspend fun deleteTag(tag: TagEntity) {
        repo.deleteTag(tag)
        if (_activeTagFilter.value == tag.name) {
            _activeTagFilter.value = null
        }
    }

    private val _isAppLocked = MutableStateFlow(false)
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()

    private val _coldStartLockChecked = MutableStateFlow(false)
    val coldStartLockChecked: StateFlow<Boolean> = _coldStartLockChecked.asStateFlow()

    private val _splashAnimationFinished = MutableStateFlow(false)
    val splashAnimationFinished: StateFlow<Boolean> = _splashAnimationFinished.asStateFlow()

    var backgroundedAtElapsedMs: Long = 0L

    fun setAppLocked(locked: Boolean) {
        _isAppLocked.value = locked
        if (!locked) {
            backgroundedAtElapsedMs = 0L
        }
    }

    fun markColdStartLockChecked() {
        _coldStartLockChecked.value = true
    }

    fun markSplashAnimationFinished() {
        _splashAnimationFinished.value = true
    }

    fun enterFocusFullscreen() {
        _isFocusFullscreen.value = true
    }

    fun exitFocusFullscreen() {
        _isFocusFullscreen.value = false
    }

    fun requestCalendarMode(modeName: String, resetToToday: Boolean = false) {
        _calendarModeOverride.value = CalendarModeOverride(
            token = System.nanoTime(),
            modeName = modeName,
            resetToToday = resetToToday
        )
    }

    fun consumeCalendarModeOverride(token: Long) {
        if (_calendarModeOverride.value?.token == token) {
            _calendarModeOverride.value = null
        }
    }

    /**
     * Checks whether a sprint queue can be launched respecting task prerequisites:
     * - The first item in the queue must be immediately unlocked.
     * - Subsequent items may depend on earlier items in the same queue (they will be
     *   dynamically re-validated by FocusEngine when advancing), but cannot depend on
     *   incomplete external prerequisites outside the preceding queue items.
     * @return the first blocking target nodeId, or null if the queue is valid to launch.
     */
    fun findSprintLaunchBlockingNodeId(items: List<com.example.system.SprintQueueItem>): Long? {
        if (items.isEmpty()) return null
        val precedingNodeIds = HashSet<Long>(items.size)
        items.forEachIndexed { index, item ->
            val blocking = findBlockingPrerequisitesForTask(item.taskId)
            if (blocking.isNotEmpty()) {
                val hasUnmetExternal = index == 0 || blocking.any { ref -> ref.nodeId !in precedingNodeIds }
                if (hasUnmetExternal) return item.taskId
            }
            precedingNodeIds.add(item.taskId)
        }
        return null
    }

    /**
     * Requests a focus launch respecting both active-session overwrite protection and
     * the 10-second Quiet Start breath prelude.
     * @return true if launch started or entered prelude immediately; false if waiting for switch confirmation.
     */
    fun requestFocusLaunchWithPrelude(launch: PendingFocusPreludeLaunch): Boolean {
        val effectiveLaunch: PendingFocusPreludeLaunch = when (launch) {
            is PendingFocusPreludeLaunch.TaskLaunch -> {
                val rawTid = launch.request.taskId?.takeIf { it != -1L }
                if (rawTid != null) {
                    val subId = FocusGoalFilter.decodeSubtaskId(rawTid)
                    val isBindingValid = if (subId != null) {
                        val sub = subtasks.value.firstOrNull { it.id == subId }
                        val parent = sub?.let { s -> tasks.value.firstOrNull { it.id == s.taskId } }
                        sub != null && !sub.isDone && parent != null && !parent.isNote && (parent.status == TaskStatus.TODO || parent.status == TaskStatus.DONE)
                    } else {
                        val t = tasks.value.firstOrNull { it.id == rawTid }
                        t != null && !t.isNote && t.status == TaskStatus.TODO
                    }
                    if (!isBindingValid) {
                        if (focusEngine.state.value.boundTaskId == rawTid) {
                            focusEngine.bindTask(null, null)
                        }
                        showMessage(
                            if (subId != null) "原绑定子任务已完成或失效，已自动切换为自由专注"
                            else "原绑定任务已完成或失效，已自动切换为自由专注"
                        )
                        launch.copy(
                            request = launch.request.copy(
                                taskId = null,
                                taskTitle = ""
                            )
                        )
                    } else {
                        if (!checkTaskUnlockedOrPrompt(rawTid, "开启专注")) {
                            return false
                        }
                        launch
                    }
                } else {
                    launch
                }
            }
            is PendingFocusPreludeLaunch.SprintLaunch -> {
                val blockedNodeId = findSprintLaunchBlockingNodeId(launch.items)
                if (blockedNodeId != null) {
                    checkTaskUnlockedOrPrompt(blockedNodeId, "开启连跑冲刺")
                    return false
                }
                launch
            }
        }
        if (focusEngine.hasActiveSessionInProgress()) {
            _pendingFocusSwitchConfirm.value = effectiveLaunch
            return false
        }
        dispatchFocusLaunchWithPrelude(effectiveLaunch)
        return true
    }

    private fun dispatchFocusLaunchWithPrelude(launch: PendingFocusPreludeLaunch) {
        if (appPrefs.value.focusBreathPreludeEnabled) {
            _pendingFocusPrelude.value = launch
        } else {
            executeFocusLaunch(launch)
        }
    }

    fun confirmPendingFocusSwitch(): Boolean {
        val pending = _pendingFocusSwitchConfirm.value ?: return false
        _pendingFocusSwitchConfirm.value = null
        val recoveryPoolBefore = appPrefs.value.stakeRecoveryPoolBeans
        val archived = focusEngine.archiveCurrentSessionBeforeSwitch()
        val mins = archived.elapsedSeconds / 60
        val secs = archived.elapsedSeconds % 60
        val durLabel = if (mins > 0) "${mins}分${if (secs > 0) "${secs}秒" else ""}" else "${secs}秒"
        when {
            archived.recordedAsCompleted && archived.elapsedSeconds >= 5 -> {
                val redeemSuffix = if (recoveryPoolBefore > 0 && archived.elapsedSeconds >= 600) {
                    " · 🌱 已自动赎回待赎回池的 $recoveryPoolBefore 颗拾光豆"
                } else ""
                showMessage("已保存上一轮 $durLabel 专注记录$redeemSuffix")
            }
            archived.forfeitedStakeBeans > 0 -> {
                showMessage("已中断上一轮专注，押注的 ${archived.forfeitedStakeBeans} 颗拾光豆已暂存至待赎回池")
            }
            archived.recordedAsInterrupted -> {
                showMessage("已中断上一轮专注（未计入完成时长）")
            }
        }
        dispatchFocusLaunchWithPrelude(pending)
        return true
    }

    fun cancelPendingFocusSwitch() {
        _pendingFocusSwitchConfirm.value = null
    }

    fun confirmPendingFocusPrelude() {
        val pending = _pendingFocusPrelude.value ?: return
        _pendingFocusPrelude.value = null
        executeFocusLaunch(pending)
    }

    fun cancelPendingFocusPrelude() {
        _pendingFocusPrelude.value = null
    }

    fun executeFocusLaunch(launch: PendingFocusPreludeLaunch) {
        when (launch) {
            is PendingFocusPreludeLaunch.TaskLaunch -> {
                val req = launch.request
                val normalizedTitle = req.taskTitle.takeIf { it.isNotBlank() }
                when (req.mode) {
                    com.example.system.TaskFocusLaunchMode.POMODORO ->
                        focusEngine.startPomodoro(req.taskId, normalizedTitle)
                    com.example.system.TaskFocusLaunchMode.STOPWATCH ->
                        focusEngine.startStopwatch(req.taskId, normalizedTitle)
                    com.example.system.TaskFocusLaunchMode.COUNTDOWN ->
                        focusEngine.startCountdown(req.countdownMinutes, req.taskId, normalizedTitle)
                    com.example.system.TaskFocusLaunchMode.MICRO_5_MIN ->
                        focusEngine.startMicroFocus(req.countdownMinutes.coerceAtLeast(1), req.taskId, normalizedTitle)
                }
                if (req.enableWhiteNoise) {
                    if (!focusEngine.state.value.isWhiteNoisePlaying) {
                        focusEngine.toggleWhiteNoise(true)
                    }
                    viewModelScope.launch { prefs.updateFocusConfig(whiteNoise = true) }
                }
            }
            is PendingFocusPreludeLaunch.SprintLaunch -> {
                if (launch.items.isNotEmpty()) {
                    focusEngine.startSprintQueue(launch.items)
                    showMessage("连跑冲刺已启动：共 ${launch.items.size} 项任务 🏃")
                }
            }
        }
    }

    private val _currentDate = MutableStateFlow(DateTimeUtil.today())
    val currentDate: StateFlow<DateYmd> = _currentDate.asStateFlow()

    /**
     * Background-computed shared motivation summaries (Dispatchers.Default) so Tasks, Focus,
     * and Stats tabs reuse cached results instead of recomputing synchronously on the UI thread.
     */
    private val rewardWalletFlow: Flow<RewardWalletSummary> = combine(
        combine(tasks, completedTaskRecords, focusSessions, habits, habitLogs) { t, c, f, h, hl ->
            WalletDataSlice(t, c, f, h, hl)
        },
        appPrefs.map {
            WalletPrefSlice(
                eveningReflectionsJson = it.eveningReflectionsJson,
                rewardRedemptionsJson = it.rewardRedemptionsJson,
                rewardArchivedSpentBeans = it.rewardArchivedSpentBeans,
                archivedEveningReflectionCount = it.archivedEveningReflectionCount,
                archivedUnplannedWinsCount = it.archivedUnplannedWinsCount,
                archivedNotToDoKeptCount = it.archivedNotToDoKeptCount,
                unplannedWinsJson = it.unplannedWinsJson,
                stakeBonusBeansEarned = it.stakeBonusBeansEarned,
                stakeRecoveryPoolBeans = it.stakeRecoveryPoolBeans,
                notToDoJson = it.notToDoJson,
                unlockedSealIdsCsv = it.unlockedSealIdsCsv
            )
        }.distinctUntilChanged(),
        focusState.map { it.activeHeldStakeBeans }.distinctUntilChanged()
    ) { data, pref, liveHeldStake ->
        MotivationAdvancedEngine.computeRewardWallet(
            tasks = data.tasks,
            focusSessions = data.focusSessions,
            habitLogs = data.habitLogs,
            reflectionsJson = pref.eveningReflectionsJson,
            redemptionsJson = pref.rewardRedemptionsJson,
            unplannedWinsJson = pref.unplannedWinsJson,
            extraBonusBeans = pref.stakeBonusBeansEarned,
            heldStakeBeans = pref.stakeRecoveryPoolBeans + liveHeldStake,
            habits = data.habits,
            completedRecords = data.completedTaskRecords,
            notToDoJson = pref.notToDoJson,
            unlockedSealIdsCsv = pref.unlockedSealIdsCsv,
            archivedSpentBeans = pref.rewardArchivedSpentBeans,
            archivedReflectionCount = pref.archivedEveningReflectionCount,
            archivedUnplannedWinsCount = pref.archivedUnplannedWinsCount,
            archivedNotToDoKeptCount = pref.archivedNotToDoKeptCount
        )
    }.flowOn(Dispatchers.Default)

    val rewardWallet: StateFlow<RewardWalletSummary> = rewardWalletFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        RewardWalletSummary(0, 0, 0, 0, 0, 0, 0, emptyList())
    )

    private suspend fun awaitCurrentRewardWallet(): RewardWalletSummary =
        rewardWalletFlow.first()

    suspend fun redeemRewardItem(item: com.example.core.RewardShopItem): Boolean {
        val snapPrefs = prefs.getSnapshot()
        val wallet = awaitCurrentRewardWallet()
        val sealSpend = com.example.core.DisciplinePlusEngine.totalSealBeansSpent(snapPrefs.unlockedSealIdsCsv)
        val totalHeldStake = snapPrefs.stakeRecoveryPoolBeans + focusEngine.state.value.activeHeldStakeBeans
        return prefs.redeemRewardIfAffordable(
            itemId = item.id,
            title = item.title,
            emoji = item.emoji,
            cost = item.cost,
            totalEarned = wallet.totalEarned,
            sealSpend = sealSpend,
            heldStakeBeans = totalHeldStake
        )
    }

    suspend fun unlockSealIfAffordable(
        seal: com.example.core.CommemorativeSeal,
        autoEquip: Boolean = true
    ): Boolean {
        val snapPrefs = prefs.getSnapshot()
        val wallet = awaitCurrentRewardWallet()
        val totalHeldStake = snapPrefs.stakeRecoveryPoolBeans + focusEngine.state.value.activeHeldStakeBeans
        return prefs.unlockSealIfAffordable(
            sealId = seal.id,
            sealCostBeans = seal.costBeans,
            totalEarned = wallet.totalEarned,
            heldStakeBeans = totalHeldStake,
            autoEquip = autoEquip
        )
    }

    val disciplineStreak: StateFlow<DisciplineStreakInfo> = combine(
        combine(tasks, completedTaskRecords, focusSessions, habits, habitLogs) { t, c, f, h, hl ->
            WalletDataSlice(t, c, f, h, hl)
        },
        appPrefs.map { it.streakShieldDatesCsv }.distinctUntilChanged(),
        currentDate
    ) { data, shieldCsv, today ->
        MotivationEngine.computeDisciplineStreak(
            tasks = data.tasks,
            focusSessions = data.focusSessions,
            habitLogs = data.habitLogs,
            shieldDatesCsv = shieldCsv,
            today = today,
            habits = data.habits,
            completedRecords = data.completedTaskRecords
        )
    }.flowOn(Dispatchers.Default).stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        DisciplineStreakInfo()
    )

    val goalTractionInfo: StateFlow<GoalTractionInfo?> = run {
        var lastSubtasksRef: List<SubtaskEntity>? = null
        var lastSubtasksMap: Map<Long, SubtaskEntity> = emptyMap()
        combine(
            combine(countdowns, tasks, subtasks, completedTaskRecords, focusSessions) { cd, t, subs, c, f ->
                GoalDataSlice(cd, t, subs, c, f)
            },
            appPrefs.map {
                Triple(it.pinnedGoalCountdownId, it.pinnedGoalLinkTag, it.weekStartDay)
            }.distinctUntilChanged(),
            currentDate
        ) { data, (pinnedId, linkTag, weekStartDay), today ->
            val pinned = data.countdowns.firstOrNull { it.id == pinnedId && !it.isTrashed }
                ?: return@combine null
            val subsById = if (lastSubtasksRef === data.subtasks) {
                lastSubtasksMap
            } else {
                data.subtasks.associateBy { it.id }.also {
                    lastSubtasksRef = data.subtasks
                    lastSubtasksMap = it
                }
            }
            MotivationAdvancedEngine.computeGoalTraction(
                countdown = pinned,
                linkTag = linkTag,
                tasks = data.tasks,
                focusSessions = data.focusSessions,
                weekStartDay = weekStartDay,
                today = today,
                completedRecords = data.completedTaskRecords,
                subtasksById = subsById
            )
        }.flowOn(Dispatchers.Default).stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            null
        )
    }

    init {
        refreshPermissions()
        viewModelScope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                val today = DateTimeUtil.fromMillis(now)
                if (_currentDate.value != today) {
                    _currentDate.value = today
                }
                val nextMidnight = today.plusDays(1).toStartOfDayMillis()
                val waitMs = (nextMidnight - now + 1_000L).coerceIn(1_000L, 60 * 60 * 1000L)
                delay(waitMs)
            }
        }
    }

    fun refreshCurrentDate() {
        val latest = DateTimeUtil.today()
        if (_currentDate.value != latest) {
            _currentDate.value = latest
        }
    }

    fun refreshPermissions() {
        refreshPermissionsJob?.cancel()
        refreshPermissionsJob = viewModelScope.launch(Dispatchers.IO) {
            val prevExact = _permissions.value.canScheduleExactAlarms
            val latest = readPermissions()
            _permissions.value = latest
            if (!prevExact && latest.canScheduleExactAlarms) {
                reminderScheduler.scheduleDebouncedRebuild()
            }
        }
    }

    private fun readPermissions(): PermissionStatusSnapshot = PermissionStatusSnapshot(
        hasNotificationPermission = reminderScheduler.hasNotificationPermission(),
        canScheduleExactAlarms = reminderScheduler.canScheduleExactAlarms(),
        hasUsageStatsPermission = UsageStatsBlockerMonitor.hasUsageStatsPermission(app),
        hasOverlayPermission = Settings.canDrawOverlays(app),
        isAccessibilityBlockerEnabled = FocusBlockerAccessibilityService.isEnabledInSettings(app),
        hasCalendarReadPermission = systemCalendarSync.hasReadPermission(),
        hasCalendarWritePermission = systemCalendarSync.hasWritePermission()
    )

    fun showMessage(message: String) {
        _snackbarEvents.tryEmit(SnackbarEvent(message = message))
    }

    fun showUndo(snapshot: UndoSnapshot) {
        _snackbarEvents.tryEmit(SnackbarEvent(message = snapshot.message, undoSnapshot = snapshot))
    }

    fun restoreUndo(snapshot: UndoSnapshot) {
        viewModelScope.launch {
            repo.restoreUndo(snapshot)
            val feedback = when (snapshot) {
                is UndoSnapshot.HabitCheckInChange -> "已撤销习惯打卡"
                else -> "已撤销删除"
            }
            showMessage(feedback)
        }
    }

    fun dispatchDeepLink(target: DeepLinkRouter.DeepLinkTarget) {
        _deepLinkChannel.trySend(target)
    }

    /**
     * F-33.2 External text share & PROCESS_TEXT intake -> Inbox task.
     */
    fun handleIncomingShareIntent(intent: Intent?) {
        if (intent == null) return
        val deepLink = DeepLinkRouter.parseIntent(intent)
        if (deepLink != null) {
            dispatchDeepLink(deepLink)
            return
        }
        val rawText = when (intent.action) {
            Intent.ACTION_SEND -> if (intent.type == "text/plain") intent.getStringExtra(Intent.EXTRA_TEXT) else null
            Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
            else -> null
        } ?: return

        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            showMessage("分享内容为空，未创建任务")
            return
        }
        val firstLine = trimmed.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: trimmed
        val title = if (firstLine.length > 200) firstLine.take(200) + "…" else firstLine
        viewModelScope.launch {
            repo.saveTask(
                TaskEntity(
                    title = title,
                    content = if (trimmed != title) trimmed else "",
                    listId = null
                )
            )
            showMessage("已添加到收集箱：$title")
        }
    }

    fun toggleTaskCompletion(taskId: Long) {
        val currentStatus = tasks.value.firstOrNull { it.id == taskId }?.status
        if ((currentStatus == null || currentStatus == TaskStatus.TODO) &&
            !checkTaskUnlockedOrPrompt(taskId, "完成此任务", includeUndoneSubtaskPrerequisites = true)
        ) {
            return
        }
        viewModelScope.launch {
            val msg = repo.toggleTaskCompletion(taskId)
            if (msg != null) showMessage(msg)
        }
    }

    fun toggleSubtaskCompletion(subtask: SubtaskEntity, markDoneOverride: Boolean? = null) {
        val targetDone = markDoneOverride ?: !subtask.isDone
        val encodedId = FocusGoalFilter.encodeSubtaskFocusId(subtask.id)
        if (targetDone && !checkTaskUnlockedOrPrompt(encodedId, "完成此子任务")) {
            return
        }
        viewModelScope.launch {
            val msg = repo.updateSubtask(subtask.copy(isDone = targetDone))
            if (msg != null) showMessage(msg)
        }
    }

    fun deleteTaskWithUndo(taskId: Long) {
        viewModelScope.launch {
            val snap = repo.moveTaskToTrash(taskId)
            if (snap != null) showUndo(snap)
        }
    }

    fun restoreTaskFromTrash(taskId: Long) {
        viewModelScope.launch {
            if (repo.restoreTaskFromTrash(taskId)) {
                showMessage("已从回收站恢复任务")
            }
        }
    }

    private fun formatPurgeToast(label: String, count: Int = 1): String {
        val days = appPrefs.value.trashPurgeDelayDays
        return if (days > 0) {
            if (count > 1) "已清除 $count 项$label，将隐藏保留 $days 天后彻底清理"
            else "已清除$label，将隐藏保留 $days 天后彻底清理"
        } else {
            if (count > 1) "已彻底清理 $count 项$label"
            else "已彻底删除$label"
        }
    }

    fun permanentlyDeleteTask(taskId: Long) {
        viewModelScope.launch {
            repo.deleteTaskPermanently(taskId)
            showMessage(formatPurgeToast("任务"))
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            val count = repo.emptyTrash()
            showMessage(if (count > 0) formatPurgeToast("回收站内容", count) else "回收站已清空")
        }
    }

    fun trashEventWithUndo(eventId: Long) {
        viewModelScope.launch {
            val snap = repo.moveEventToTrash(eventId)
            if (snap != null) showUndo(snap)
        }
    }

    fun deleteEventWithUndo(eventId: Long) = trashEventWithUndo(eventId)

    fun restoreEventFromTrash(eventId: Long) {
        viewModelScope.launch {
            if (repo.restoreEventFromTrash(eventId)) {
                showMessage("已从回收站恢复日程")
            }
        }
    }

    fun deleteEventPermanently(eventId: Long) {
        viewModelScope.launch {
            repo.deleteEventPermanently(eventId)
            showMessage(formatPurgeToast("日程"))
        }
    }

    fun emptyEventTrash() {
        viewModelScope.launch {
            val count = repo.emptyEventTrash()
            if (count > 0) showMessage(formatPurgeToast("日程", count))
        }
    }

    fun trashHabitWithUndo(habitId: Long) {
        viewModelScope.launch {
            val snap = repo.moveHabitToTrash(habitId)
            if (snap != null) showUndo(snap)
        }
    }

    fun deleteHabitWithUndo(habitId: Long) = trashHabitWithUndo(habitId)

    fun restoreHabitFromTrash(habitId: Long) {
        viewModelScope.launch {
            if (repo.restoreHabitFromTrash(habitId)) {
                showMessage("已从回收站恢复习惯")
            }
        }
    }

    fun deleteHabitPermanently(habitId: Long) {
        viewModelScope.launch {
            repo.deleteHabitPermanently(habitId)
            showMessage(formatPurgeToast("习惯"))
        }
    }

    fun reorderHabits(orderedIds: List<Long>) {
        viewModelScope.launch {
            repo.reorderHabits(orderedIds)
        }
    }

    fun updateFocusSession(session: FocusSessionEntity) {
        viewModelScope.launch {
            repo.updateFocusSession(session)
            showMessage("已更新专注记录")
        }
    }

    fun deleteFocusSessionWithUndo(session: FocusSessionEntity) {
        viewModelScope.launch {
            val snap = repo.deleteFocusSessionForUndo(session)
            showUndo(snap)
        }
    }

    fun emptyHabitTrash() {
        viewModelScope.launch {
            val count = repo.emptyHabitTrash()
            if (count > 0) showMessage(formatPurgeToast("习惯", count))
        }
    }

    fun trashCountdownWithUndo(id: Long) {
        viewModelScope.launch {
            val snap = repo.moveCountdownToTrash(id)
            if (snap != null) showUndo(snap)
        }
    }

    fun deleteCountdownWithUndo(id: Long) = trashCountdownWithUndo(id)

    fun restoreCountdown(id: Long) {
        viewModelScope.launch {
            repo.restoreCountdownFromTrash(id)
            showMessage("已从回收站恢复倒计时")
        }
    }

    fun deleteCountdownPermanently(id: Long) {
        viewModelScope.launch {
            repo.deleteCountdownPermanently(id)
            showMessage(formatPurgeToast("倒计时"))
        }
    }

    fun emptyCountdownTrash() {
        viewModelScope.launch {
            val count = repo.emptyCountdownTrash()
            if (count > 0) showMessage(formatPurgeToast("倒计时", count))
        }
    }

    fun trashCourseWithUndo(id: Long) {
        viewModelScope.launch {
            val snap = repo.moveCourseToTrash(id)
            if (snap != null) showUndo(snap)
        }
    }

    fun trashCourseGroupWithUndo(groupKeyOrName: String) {
        viewModelScope.launch {
            val snap = repo.moveCourseGroupToTrash(groupKeyOrName)
            if (snap != null) showUndo(snap)
        }
    }

    fun deleteCourseWithUndo(id: Long) = trashCourseWithUndo(id)

    fun restoreCourseFromTrash(id: Long) {
        viewModelScope.launch {
            if (repo.restoreCourseFromTrash(id)) {
                showMessage("已从回收站恢复课程")
            }
        }
    }

    fun deleteCoursePermanently(id: Long) {
        viewModelScope.launch {
            repo.deleteCoursePermanently(id)
            showMessage(formatPurgeToast("课程"))
        }
    }

    fun emptyCourseTrash() {
        viewModelScope.launch {
            val count = repo.emptyCourseTrash()
            if (count > 0) showMessage(formatPurgeToast("课程", count))
        }
    }

    fun updateTrashPurgeDelayDays(days: Int) {
        viewModelScope.launch {
            val safe = days.coerceIn(0, 90)
            prefs.setTrashPurgeDelayDays(safe)
            val purged = repo.purgeExpiredHiddenItems(overrideDelayDays = safe)
            val msg = when {
                safe == 0 && purged > 0 -> "已设为立即清理，并彻底清理了 $purged 项隐藏数据"
                safe == 0 -> "已设为从回收站清除时立即彻底删除"
                purged > 0 -> "已设为隐藏保留 $safe 天，并自动清理了 $purged 项到期数据"
                else -> "回收站清除后将先隐藏保留 $safe 天，到期自动彻底清理"
            }
            showMessage(msg)
        }
    }

    fun restoreHiddenPurgedItem(entry: HiddenPurgedEntry) {
        viewModelScope.launch {
            if (repo.restoreHiddenPurgedItem(entry.kind, entry.id)) {
                showMessage("已恢复${entry.kindLabel}「${entry.title}」")
            }
        }
    }

    fun forcePurgeHiddenItem(entry: HiddenPurgedEntry) {
        viewModelScope.launch {
            repo.forcePurgeHiddenItem(entry.kind, entry.id)
            showMessage("已提前彻底清理「${entry.title}」")
        }
    }

    fun forcePurgeAllHiddenItems() {
        viewModelScope.launch {
            val count = repo.forcePurgeAllHiddenItems()
            showMessage(if (count > 0) "已提前彻底清理全部 $count 项隐藏数据" else "暂无待清理的隐藏数据")
        }
    }

    fun recoverDeletedCompletedRecordsFromBackups() {
        viewModelScope.launch {
            backupManager.recoverDeletedCompletedRecordsFromLocalBackups()
                .onSuccess { res ->
                    if (res.recoveredCompletedLedgerCount > 0 || res.recoveredMitSnapshotsCount > 0) {
                        repo.evaluateAndLockAchievements()
                        refreshWidgetsNow()
                        val mitTip = if (res.recoveredMitSnapshotsCount > 0) "，并恢复今日焦点通关记录 ${res.recoveredMitSnapshotsCount} 项" else ""
                        showMessage("✨ 已从 ${res.scannedBackupCount} 份本地备份补回 ${res.recoveredCompletedLedgerCount} 条已完成任务奖励记录$mitTip")
                    } else if (res.scannedBackupCount == 0) {
                        showMessage("本地暂无历史自动备份可供扫描")
                    } else {
                        showMessage("已扫描 ${res.scannedBackupCount} 份本地备份，未发现可补回的缺失已完成记录")
                    }
                }
                .onFailure {
                    showMessage("扫描备份失败：${it.message}")
                }
        }
    }

    fun restoreFromLocalBackup(file: java.io.File) {
        viewModelScope.launch {
            backupManager.restoreFromLocalBackup(file)
                .onSuccess { count ->
                    refreshWidgetsNow()
                    showMessage("已恢复备份，共 $count 条核心数据")
                }
                .onFailure {
                    showMessage("恢复失败：${it.message}")
                }
        }
    }

    fun deleteNotificationWithUndo(item: NotificationRecordEntity) {
        viewModelScope.launch {
            val snap = repo.deleteNotificationItemForUndo(item)
            showUndo(snap)
        }
    }

    fun switchIconAlias(option: IconAliasOption) {
        viewModelScope.launch {
            prefs.setIconAlias(option)
            IconAliasManager.applyAlias(app, option)
            showMessage("已切换应用图标为「${option.label}」，桌面将在数秒内刷新")
        }
    }

    fun updateWidgetSettings(
        count: Int? = null,
        theme: WidgetThemeMode? = null,
        opacity: WidgetBgOpacity? = null,
        taskScope: WidgetTaskScope? = null
    ) {
        viewModelScope.launch {
            count?.let { prefs.setWidgetDisplayCount(it) }
            theme?.let { prefs.setWidgetThemeMode(it) }
            opacity?.let { prefs.setWidgetBgOpacity(it) }
            taskScope?.let { prefs.setWidgetTaskScope(it) }
            container.widgetUpdateBus.requestRefresh(immediate = true)
        }
    }

    fun refreshWidgetsNow() {
        container.widgetUpdateBus.requestRefresh(immediate = true)
    }

    fun defaultDueForNewTask(pref: AppPreferences): Long? {
        val today = DateTimeUtil.today()
        return when (pref.defaultDueRule) {
            DefaultDueRule.NOW -> null
            DefaultDueRule.TODAY_18 -> today.toMillisAt(18, 0)
            DefaultDueRule.TOMORROW_09 -> today.plusDays(1).toMillisAt(9, 0)
            DefaultDueRule.PLUS_3_DAYS_09 -> today.plusDays(3).toMillisAt(9, 0)
            DefaultDueRule.NEXT_MONDAY_09 -> {
                val thisMon = DateTimeUtil.startOfWeek(today, 1)
                thisMon.plusDays(7).toMillisAt(9, 0)
            }
        }
    }

    private val _pendingSettingsSection = MutableStateFlow<SettingsSectionId?>(null)
    val pendingSettingsSection: StateFlow<SettingsSectionId?> = _pendingSettingsSection.asStateFlow()

    fun requestOpenSettingsSection(section: SettingsSectionId) {
        _pendingSettingsSection.value = section
    }

    fun consumePendingSettingsSection() {
        _pendingSettingsSection.value = null
    }

    private val _activeUsageGuideHint = MutableStateFlow<com.example.core.UsageGuideEntry?>(null)
    val activeUsageGuideHint: StateFlow<com.example.core.UsageGuideEntry?> = _activeUsageGuideHint.asStateFlow()

    fun showUsageGuideCoach(entry: com.example.core.UsageGuideEntry) {
        _activeUsageGuideHint.value = entry
    }

    fun dismissUsageGuideCoach() {
        _activeUsageGuideHint.value = null
    }

    fun checkInHabitWithUndo(
        habitId: Long,
        date: DateYmd = DateTimeUtil.today(),
        forceFull: Boolean = false,
        allowResetWhenDone: Boolean = !forceFull,
        customLabel: String? = null
    ) {
        viewModelScope.launch {
            val snap = repo.checkInHabitWithUndo(
                habitId = habitId,
                date = date,
                forceFull = forceFull,
                allowResetWhenDone = allowResetWhenDone,
                customLabel = customLabel
            )
            if (snap != null) showUndo(snap)
        }
    }

    fun toggleFocusGoalExclusion(encodedOrTaskId: Long, excluded: Boolean) {
        viewModelScope.launch {
            prefs.toggleTaskExcludedFromFocusGoal(encodedOrTaskId, excluded)
            val subId = FocusGoalFilter.decodeSubtaskId(encodedOrTaskId)
            if (subId != null) {
                repo.setSubtaskFocusGoalExcluded(subId, excluded)
            }
        }
    }

    fun recordManualFocusSession(
        durationMinutes: Int,
        taskId: Long?,
        taskTitle: String?,
        finishedAtMillis: Long = System.currentTimeMillis()
    ) {
        viewModelScope.launch {
            repo.recordManualFocusSession(durationMinutes, taskId, taskTitle, finishedAtMillis)
            showMessage("已补录 $durationMinutes 分钟专注记录")
        }
    }

    fun saveBlockerWhitelist(packages: Set<String>) {
        viewModelScope.launch {
            prefs.setBlockerWhitelist(packages)
        }
    }

    fun setAchievementReward(badgeKey: String, rewardText: String) {
        viewModelScope.launch {
            prefs.setAchievementReward(badgeKey, rewardText)
            if (rewardText.isBlank()) {
                prefs.setAchievementRewardClaimed(badgeKey, false)
                showMessage("已清除该成就奖励")
            } else {
                showMessage("已保存成就奖励")
            }
        }
    }

    fun setAchievementRewardClaimed(badgeKey: String, claimed: Boolean) {
        viewModelScope.launch {
            prefs.setAchievementRewardClaimed(badgeKey, claimed)
            showMessage(if (claimed) "已标记兑现奖励，好好犒劳自己吧" else "已重置奖励兑现状态")
        }
    }

    fun replayAchievementCelebration(event: AchievementCelebrationEvent) {
        _manualCelebrations.tryEmit(event.copy(eventId = System.nanoTime()))
    }

    suspend fun performSearch(query: String, recordHistory: Boolean = false): SearchResultBundle =
        repo.searchAll(query, recordHistory = recordHistory)

    fun recordSearchHistory(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            repo.recordSearchHistory(q)
        }
    }
}

private data class WalletDataSlice(
    val tasks: List<TaskEntity>,
    val completedTaskRecords: List<CompletedTaskRecordEntity>,
    val focusSessions: List<FocusSessionEntity>,
    val habits: List<HabitEntity>,
    val habitLogs: List<HabitLogEntity>
)

private data class WalletPrefSlice(
    val eveningReflectionsJson: String,
    val rewardRedemptionsJson: String,
    val rewardArchivedSpentBeans: Int,
    val archivedEveningReflectionCount: Int,
    val archivedUnplannedWinsCount: Int,
    val archivedNotToDoKeptCount: Int,
    val unplannedWinsJson: String,
    val stakeBonusBeansEarned: Int,
    val stakeRecoveryPoolBeans: Int,
    val notToDoJson: String,
    val unlockedSealIdsCsv: String
)

private data class GoalDataSlice(
    val countdowns: List<CountdownEntity>,
    val tasks: List<TaskEntity>,
    val subtasks: List<SubtaskEntity>,
    val completedTaskRecords: List<CompletedTaskRecordEntity>,
    val focusSessions: List<FocusSessionEntity>
)
