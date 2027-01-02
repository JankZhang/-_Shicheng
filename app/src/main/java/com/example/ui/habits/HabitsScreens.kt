package com.example.ui.habits

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.*
import com.example.data.local.*
import com.example.system.HabitReminderWorkManager
import com.example.system.ShareCardRenderer
import com.example.ui.ShichengViewModel
import com.example.ui.components.*
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.LocalShichengAtmosphere
import com.example.ui.theme.MonoNumeralStyle
import com.example.ui.theme.PresetSixColors
import com.example.ui.theme.shichengTonalFilterChipColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private sealed interface HabitDragPayload {
    data class HabitItem(val habit: HabitEntity) : HabitDragPayload
    data class GroupItem(val group: HabitGroupEntity) : HabitDragPayload
}

private class HabitFolderDragState {
    var payload by mutableStateOf<HabitDragPayload?>(null)
    var pointerInRoot by mutableStateOf(Offset.Zero)
    var overlayOriginInRoot by mutableStateOf(Offset.Zero)
    val groupBounds = mutableStateMapOf<Long, Rect>()
    var unassignedBounds by mutableStateOf<Rect?>(null)

    var hoveredGroupId by mutableStateOf<Long?>(null)
    var hoveringUnassigned by mutableStateOf(false)
    var hoveredReorderGroupId by mutableStateOf<Long?>(null)
    var reorderInsertAfter by mutableStateOf(false)

    fun startDrag(item: HabitDragPayload, startRoot: Offset) {
        payload = item
        pointerInRoot = startRoot
        resolveHover(startRoot)
    }

    fun updateDrag(delta: Offset): Boolean {
        val prevG = hoveredGroupId
        val prevU = hoveringUnassigned
        val prevR = hoveredReorderGroupId
        val prevA = reorderInsertAfter
        pointerInRoot += delta
        resolveHover(pointerInRoot)
        return prevG != hoveredGroupId || prevU != hoveringUnassigned || prevR != hoveredReorderGroupId || prevA != reorderInsertAfter
    }

    private fun resolveHover(point: Offset) {
        when (val active = payload) {
            is HabitDragPayload.HabitItem -> {
                hoveredReorderGroupId = null
                val hitGroup = groupBounds.entries.firstOrNull { (_, rect) -> rect.contains(point) }?.key
                if (hitGroup != null) {
                    hoveredGroupId = hitGroup
                    hoveringUnassigned = false
                } else {
                    hoveredGroupId = null
                    val uRect = unassignedBounds
                    hoveringUnassigned = active.habit.groupId != null && uRect != null &&
                        (uRect.contains(point) || point.y >= uRect.top - 12f)
                }
            }
            is HabitDragPayload.GroupItem -> {
                hoveredGroupId = null
                hoveringUnassigned = false
                val hit = groupBounds.entries.firstOrNull { (id, rect) ->
                    id != active.group.id && rect.contains(point)
                }
                if (hit != null) {
                    hoveredReorderGroupId = hit.key
                    reorderInsertAfter = point.y >= hit.value.center.y
                } else {
                    hoveredReorderGroupId = null
                }
            }
            null -> {
                hoveredGroupId = null
                hoveringUnassigned = false
                hoveredReorderGroupId = null
            }
        }
    }

    fun clear() {
        payload = null
        hoveredGroupId = null
        hoveringUnassigned = false
        hoveredReorderGroupId = null
        reorderInsertAfter = false
    }
}

private val HABIT_ICONS = listOf("✅", "💧", "🏃", "📖", "🧘", "💪", "🛌", "✍️", "🍎", "🎸", "🧠", "🌿")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HabitsScreen(
    vm: ShichengViewModel,
    isActiveTab: Boolean = true,
    onOpenHabitDetail: (Long) -> Unit,
    onOpenHabitEditor: (Long?) -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val habits by vm.habits.collectAsStateWithLifecycle()
    val groups by vm.habitGroups.collectAsStateWithLifecycle()
    val logs by vm.habitLogs.collectAsStateWithLifecycle()
    val freezes by vm.habitFreezes.collectAsStateWithLifecycle()
    val prefs by vm.appPrefs.collectAsStateWithLifecycle()

    var selectedGroupId by rememberSaveable { mutableStateOf<Long?>(null) }
    val onlyTodayScheduled = prefs.habitsOnlyToday
    var showArchivedMode by rememberSaveable { mutableStateOf(false) }
    val weeklyMatrixMode = prefs.habitsWeeklyMatrix
    var showGroupsDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = isActiveTab && (showArchivedMode || weeklyMatrixMode)) {
        if (showArchivedMode) {
            showArchivedMode = false
        } else if (weeklyMatrixMode) {
            scope.launch { vm.prefs.setHabitsWeeklyMatrix(false) }
        }
    }
    var showReorderSheet by remember { mutableStateOf(false) }
    var showStackConfigSheet by remember { mutableStateOf(false) }
    var activeAchievement by remember { mutableStateOf<HabitAchievementEvent?>(null) }
    var habitActionSheetTarget by remember { mutableStateOf<HabitEntity?>(null) }
    var editingHabitGroup by remember { mutableStateOf<HabitGroupEntity?>(null) }
    var renamingHabitGroup by remember { mutableStateOf<HabitGroupEntity?>(null) }
    val expandedHabitGroupIds = prefs.expandedHabitGroupIds
    val haptic = LocalHapticFeedback.current
    val burstTriggerByHabit = remember { mutableStateMapOf<Long, Long>() }
    val dragState = remember { HabitFolderDragState() }

    val logsByHabit = remember(logs) { logs.groupBy { it.habitId } }
    val freezesByHabit = remember(freezes) { freezes.groupBy { it.habitId } }
    val habitCueMap = remember(prefs.habitCueAndFallbackJson) {
        com.example.core.MotivationAdvancedEngine.parseHabitCueAndFallbackMap(prefs.habitCueAndFallbackJson)
    }
    val habitRoutineMap = remember(prefs.habitRoutineGroupsJson) {
        com.example.core.RetentionAndRitualEngine.parseHabitRoutineGroups(prefs.habitRoutineGroupsJson)
    }
    var activeStackFlow by remember { mutableStateOf<Pair<com.example.core.HabitRoutineSlot, List<HabitEntity>>?>(null) }
    val today by vm.currentDate.collectAsStateWithLifecycle()

    val habitStatsById = remember(habits, logsByHabit, freezesByHabit, today, showArchivedMode) {
        val map = HashMap<Long, HabitComputedStats>(habits.size * 2)
        habits.forEach { h ->
            if (h.isTrashed) return@forEach
            if (!showArchivedMode && h.isArchived) return@forEach
            map[h.id] = HabitStatsEngine.computeStats(
                habit = h,
                logs = logsByHabit[h.id].orEmpty(),
                freezes = freezesByHabit[h.id].orEmpty(),
                today = today
            )
        }
        map
    }

    val scheduledTodayIds = remember(habits, today) {
        val set = HashSet<Long>(habits.size * 2)
        habits.forEach { h ->
            if (!h.isTrashed && !h.isArchived && HabitStatsEngine.isScheduledDay(h, today)) {
                set.add(h.id)
            }
        }
        set
    }

    val activeTodayStats = remember(habits, habitStatsById, scheduledTodayIds) {
        var activeCount = 0
        var scheduledCount = 0
        var checkedCount = 0
        habits.forEach { h ->
            if (!h.isArchived && !h.isTrashed) {
                activeCount++
                if (h.id in scheduledTodayIds) {
                    scheduledCount++
                    if (habitStatsById[h.id]?.isTodayChecked == true) checkedCount++
                }
            }
        }
        Triple(checkedCount, scheduledCount, activeCount - scheduledCount)
    }

    val activeHabits = remember(habits, selectedGroupId, onlyTodayScheduled, scheduledTodayIds) {
        habits.filter { !it.isTrashed && !it.isArchived }
            .filter { selectedGroupId == null || it.groupId == selectedGroupId }
            .filter { !onlyTodayScheduled || it.id in scheduledTodayIds }
            .sortedWith(
                compareByDescending<HabitEntity> { it.isPinned }
                    .thenByDescending { if (it.id in scheduledTodayIds) 1 else 0 }
                    .thenBy { it.sortOrder }
                    .thenBy { it.id }
            )
    }
    val archivedHabits = remember(habits) {
        habits.filter { !it.isTrashed && it.isArchived }
            .sortedByDescending { it.archivedAt ?: it.createdAt }
    }
    LaunchedEffect(archivedHabits.size) {
        if (archivedHabits.isEmpty() && showArchivedMode) {
            showArchivedMode = false
        }
    }
    val pinnedHabits = remember(activeHabits) { activeHabits.filter { it.isPinned } }
    val regularHabits = remember(activeHabits) { activeHabits.filter { !it.isPinned } }
    val validGroupIds = remember(groups) { groups.map { it.id }.toSet() }
    val useFolderMode = groups.isNotEmpty() && selectedGroupId == null
    val regularByGroup = remember(regularHabits, validGroupIds) {
        regularHabits.filter { it.groupId != null && it.groupId in validGroupIds }.groupBy { it.groupId!! }
    }
    val ungroupedRegularHabits = remember(regularHabits, validGroupIds) {
        regularHabits.filter { it.groupId == null || it.groupId !in validGroupIds }
    }

    val latestGroups by rememberUpdatedState(groups)
    val handleFolderDragEnd: () -> Unit = {
        val active = dragState.payload
        val targetGroupId = dragState.hoveredGroupId
        val dropUnassigned = dragState.hoveringUnassigned
        val reorderTargetId = dragState.hoveredReorderGroupId
        val insertAfter = dragState.reorderInsertAfter
        dragState.clear()

        when (active) {
            is HabitDragPayload.HabitItem -> {
                if (targetGroupId != null && targetGroupId != active.habit.groupId) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    val gName = latestGroups.firstOrNull { it.id == targetGroupId }?.name.orEmpty()
                    scope.launch {
                        vm.repo.assignHabitGroup(active.habit.id, targetGroupId)
                        vm.showMessage("「${active.habit.name}」已移入分组「$gName」")
                    }
                } else if (dropUnassigned && active.habit.groupId != null) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    scope.launch {
                        vm.repo.assignHabitGroup(active.habit.id, null)
                        vm.showMessage("「${active.habit.name}」已移出分组")
                    }
                }
            }
            is HabitDragPayload.GroupItem -> {
                if (reorderTargetId != null && reorderTargetId != active.group.id) {
                    val currentIds = latestGroups.map { it.id }.toMutableList()
                    val fromIdx = currentIds.indexOf(active.group.id)
                    if (fromIdx >= 0) {
                        currentIds.removeAt(fromIdx)
                        val targetIdx = currentIds.indexOf(reorderTargetId)
                        if (targetIdx >= 0) {
                            val insertIdx = if (insertAfter) targetIdx + 1 else targetIdx
                            currentIds.add(insertIdx.coerceIn(0, currentIds.size), active.group.id)
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            scope.launch {
                                vm.repo.reorderHabitGroups(currentIds)
                            }
                        }
                    }
                }
            }
            null -> Unit
        }
    }

    val triggerHabitCheckIn: (HabitEntity, HabitComputedStats) -> Unit = { habit, st ->
        val plan = HabitCheckInFeedbackPlanner.planCheckInFeedback(
            habit = habit,
            stats = st,
            activeTodayCheckedCount = activeTodayStats.first,
            activeTotalCount = activeTodayStats.second,
            isScheduledToday = habit.id in scheduledTodayIds
        )
        if (plan.willComplete) {
            val evt = plan.achievementEvent
            HabitHaptics.triggerHabitComplete(
                context = context,
                view = view,
                isMilestone = evt?.isMilestone == true,
                enabled = prefs.habitHapticsEnabled
            )
            if (evt != null) {
                burstTriggerByHabit[habit.id] = evt.eventId
                activeAchievement = evt
            }
        } else {
            HabitHaptics.triggerStepTick(context, view, enabled = prefs.habitHapticsEnabled)
        }
        vm.checkInHabitWithUndo(habit.id, today)
    }

    val triggerHabitFallbackCheckIn: (HabitEntity, HabitComputedStats, String) -> Unit = { habit, st, fallbackText ->
        val plan = HabitCheckInFeedbackPlanner.planCheckInFeedback(
            habit = habit,
            stats = st,
            activeTodayCheckedCount = activeTodayStats.first,
            activeTotalCount = activeTodayStats.second,
            forceFull = true,
            isScheduledToday = habit.id in scheduledTodayIds
        )
        scope.launch {
            val snap = vm.repo.checkInHabitWithUndo(
                habitId = habit.id,
                date = today,
                forceFull = true,
                allowResetWhenDone = false,
                customLabel = "⚡ 保底完成「${habit.name}」：$fallbackText"
            )
            if (snap != null) {
                val evt = plan.achievementEvent
                HabitHaptics.triggerHabitComplete(
                    context = context,
                    view = view,
                    isMilestone = evt?.isMilestone == true,
                    enabled = prefs.habitHapticsEnabled
                )
                if (evt != null) {
                    burstTriggerByHabit[habit.id] = evt.eventId
                    activeAchievement = evt
                }
                vm.showUndo(snap)
            }
        }
    }

    val atmosphere = LocalShichengAtmosphere.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                dragState.overlayOriginInRoot = coords.localToRoot(Offset.Zero)
            }
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    expandedHeight = 52.dp,
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = { Text("习惯打卡", fontWeight = FontWeight.Bold) },
                    actions = {
                        TextButton(
                            onClick = { scope.launch { vm.prefs.setHabitsWeeklyMatrix(!weeklyMatrixMode) } },
                            modifier = Modifier.testTag("habits_toggle_matrix_mode")
                        ) {
                            Icon(
                                imageVector = if (weeklyMatrixMode) Icons.Default.ViewAgenda else Icons.Default.GridOn,
                                contentDescription = if (weeklyMatrixMode) "切换今日视图" else "切换周矩阵视图",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (weeklyMatrixMode) "今日" else "周矩阵")
                        }
                        val allReorderableCount = remember(habits) { habits.count { !it.isTrashed && !it.isArchived } }
                        if (allReorderableCount >= 2 && !weeklyMatrixMode) {
                            TextButton(
                                onClick = { showReorderSheet = true },
                                modifier = Modifier.testTag("habits_reorder_button")
                            ) { Text("排序") }
                        }
                        TextButton(
                            onClick = { showGroupsDialog = true },
                            modifier = Modifier.testTag("habits_groups_button")
                        ) { Text("分组") }
                    }
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { onOpenHabitEditor(null) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.pressScale().testTag("habits_fab_add")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "新建习惯")
                }
            }
        ) { innerPadding ->
            Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!weeklyMatrixMode) {
                        com.example.ui.theme.TonalPillChip(
                            label = "今日应打卡 (${activeTodayStats.second})",
                            selected = !showArchivedMode && onlyTodayScheduled,
                            onClick = {
                                showArchivedMode = false
                                scope.launch { vm.prefs.setHabitsOnlyToday(true) }
                            },
                            modifier = Modifier.testTag("habits_filter_today")
                        )
                        com.example.ui.theme.TonalPillChip(
                            label = "全部进行中",
                            selected = !showArchivedMode && !onlyTodayScheduled,
                            onClick = {
                                showArchivedMode = false
                                scope.launch { vm.prefs.setHabitsOnlyToday(false) }
                            },
                            modifier = Modifier.testTag("habits_filter_all")
                        )
                        if (archivedHabits.isNotEmpty()) {
                            com.example.ui.theme.TonalPillChip(
                                label = "已归档 (${archivedHabits.size})",
                                selected = showArchivedMode,
                                onClick = {
                                    showArchivedMode = true
                                    selectedGroupId = null
                                },
                                modifier = Modifier.testTag("habits_filter_archived")
                            )
                        }
                    }
                    if (groups.isNotEmpty() && !showArchivedMode) {
                        com.example.ui.theme.TonalPillChip(label = "全部分组", selected = selectedGroupId == null, onClick = { selectedGroupId = null })
                        groups.forEach { g ->
                            com.example.ui.theme.TonalPillChip(label = g.name, selected = selectedGroupId == g.id, onClick = { selectedGroupId = g.id })
                        }
                    }
                }

                if (weeklyMatrixMode) {
                    val matrixHabits = remember(habits, selectedGroupId) {
                        habits.filter { !it.isTrashed && !it.isArchived }
                            .filter { selectedGroupId == null || it.groupId == selectedGroupId }
                            .sortedWith(
                                compareByDescending<HabitEntity> { it.isPinned }
                                    .thenBy { it.sortOrder }
                                    .thenBy { it.id }
                            )
                    }
                    if (matrixHabits.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Default.GridOn,
                            title = "还没有进行中的习惯",
                            subtitle = "",
                            actionLabel = "新建习惯",
                            onAction = { onOpenHabitEditor(null) },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        HabitsWeeklyMatrixView(
                            habits = matrixHabits,
                            logsByHabit = logsByHabit,
                            freezesByHabit = freezesByHabit,
                            today = today,
                            onOpenHabitDetail = onOpenHabitDetail,
                            onToggleCell = { habit, date ->
                                val frozen = HabitStatsEngine.isFrozenOn(freezesByHabit[habit.id].orEmpty(), date) != null
                                if (frozen) {
                                    vm.showMessage("「${habit.name}」该日处于冻结保护中")
                                } else {
                                    HabitHaptics.triggerStepTick(context, view, enabled = prefs.habitHapticsEnabled)
                                    vm.checkInHabitWithUndo(
                                        habitId = habit.id,
                                        date = date,
                                        forceFull = true,
                                        allowResetWhenDone = true
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else if (showArchivedMode) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("habits_archived_list"),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 100.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(archivedHabits, key = { "arch_${it.id}" }) { h ->
                            val stats = habitStatsById[h.id] ?: HabitStatsEngine.computeStats(h, logsByHabit[h.id].orEmpty(), freezesByHabit[h.id].orEmpty(), today)
                            EditorialSurfaceCard(
                                onClick = { onOpenHabitDetail(h.id) },
                                cornerRadius = 18.dp,
                                modifier = Modifier.fillMaxWidth().testTag("archived_habit_card_${h.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(h.icon, fontSize = 24.sp)
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = h.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "累计打卡 ${stats.totalCheckIns} 天 · 最长连胜 ${stats.longestStreak} 天",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            scope.launch {
                                                vm.repo.archiveHabit(h.id, false)
                                                vm.showMessage("已恢复习惯「${h.name}」")
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("restore_archived_habit_${h.id}")
                                    ) {
                                        Text("恢复", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                } else if (activeHabits.isEmpty() && (!useFolderMode || groups.isEmpty())) {
                    val hasOtherActiveHabits = activeTodayStats.third > 0 || (selectedGroupId != null && (activeTodayStats.second + activeTodayStats.third) > 0)
                    EmptyStateView(
                        icon = Icons.Default.EmojiEvents,
                        title = if (onlyTodayScheduled && hasOtherActiveHabits) "今天没有待打卡习惯" else "还没有习惯",
                        subtitle = "",
                        actionLabel = if (onlyTodayScheduled && hasOtherActiveHabits) "查看全部习惯" else "新建习惯",
                        onAction = if (onlyTodayScheduled && hasOtherActiveHabits) ({ scope.launch { vm.prefs.setHabitsOnlyToday(false) } }) else ({ onOpenHabitEditor(null) }),
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 100.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (activeTodayStats.second > 0 || activeTodayStats.third > 0) {
                            item(key = "habit_today_summary") {
                                val ratio = if (activeTodayStats.second > 0) {
                                    activeTodayStats.first.toFloat() / activeTodayStats.second.toFloat()
                                } else 1f
                                val restSuffix = if (activeTodayStats.third > 0) " · ${activeTodayStats.third} 项今日休息" else ""
                                EditorialSurfaceCard(cornerRadius = 22.dp) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                                            Text("今日打卡节律", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text(
                                                if (activeTodayStats.second > 0) {
                                                    "今日应打卡 ${activeTodayStats.first} / ${activeTodayStats.second} 项$restSuffix"
                                                } else {
                                                    "今日全部习惯处于休息日（共 ${activeTodayStats.third} 项）"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        AnimatedProgressRing(
                                            progress = ratio,
                                            strokeWidth = 5.5.dp,
                                            startColor = MaterialTheme.colorScheme.secondary,
                                            endColor = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(54.dp)
                                        ) {
                                            Text(
                                                "${(ratio * 100).toInt()}%",
                                                style = MonoNumeralStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Compact Habit Stacking Pills (long-press for info & slot config)
                        item(key = "habit_stack_routine_bar") {
                            val scheduledTodayList = remember(habits, habitStatsById, today) {
                                habits.filter { h ->
                                    !h.isTrashed &&
                                        !h.isArchived &&
                                        HabitStatsEngine.isScheduledDay(h, today) &&
                                        habitStatsById[h.id]?.isTodayFrozen != true &&
                                        habitStatsById[h.id]?.isTodaySkipped != true
                                }.sortedWith(compareByDescending<HabitEntity> { it.isPinned }.thenBy { it.sortOrder }.thenBy { it.id })
                            }
                            val checkedTodayIds = remember(scheduledTodayList, habitStatsById) {
                                scheduledTodayList.filter { h ->
                                    habitStatsById[h.id]?.isTodayChecked == true
                                }.map { it.id }.toSet()
                            }
                            HabitStackRoutineBar(
                                scheduledHabits = scheduledTodayList,
                                checkedIds = checkedTodayIds,
                                routineMap = habitRoutineMap,
                                onLaunchRoutine = { slot, queue ->
                                    activeStackFlow = slot to queue
                                },
                                onOpenRoutineConfig = { showStackConfigSheet = true }
                            )
                        }

                        if (pinnedHabits.isNotEmpty()) {
                            item(key = "habits_pinned_header") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PushPin,
                                        contentDescription = null,
                                        tint = BrandAmber,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "已置顶 (${pinnedHabits.size})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = BrandAmber
                                    )
                                    HorizontalDivider(
                                        modifier = Modifier.weight(1f),
                                        color = BrandAmber.copy(alpha = 0.28f)
                                    )
                                }
                            }
                            items(pinnedHabits, key = { it.id }) { habit ->
                                val isScheduledToday = remember(habit, today) { HabitStatsEngine.isScheduledDay(habit, today) }
                                val st = habitStatsById[habit.id] ?: HabitStatsEngine.computeStats(habit, logsByHabit[habit.id].orEmpty(), freezesByHabit[habit.id].orEmpty(), today)
                                val missedYesterday = remember(habit, logsByHabit[habit.id], freezesByHabit[habit.id], today) {
                                    com.example.core.MotivationAdvancedEngine.isHabitMissedYesterday(
                                        habit = habit,
                                        logs = logsByHabit[habit.id].orEmpty(),
                                        freezes = freezesByHabit[habit.id].orEmpty(),
                                        today = today
                                    )
                                }
                                val cueMeta = habitCueMap[habit.id]
                                HabitListRowCard(
                                    habit = habit,
                                    st = st,
                                    isScheduledToday = isScheduledToday,
                                    cueAndFallback = cueMeta,
                                    missedYesterday = missedYesterday,
                                    burstTriggerKey = burstTriggerByHabit[habit.id] ?: 0L,
                                    isDragging = (dragState.payload as? HabitDragPayload.HabitItem)?.habit?.id == habit.id,
                                    dragEnabled = useFolderMode,
                                    onClick = { onOpenHabitDetail(habit.id) },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        habitActionSheetTarget = habit
                                    },
                                    onDragStart = { startRoot ->
                                        dragState.startDrag(HabitDragPayload.HabitItem(habit), startRoot)
                                    },
                                    onDragDelta = { delta ->
                                        if (dragState.updateDrag(delta)) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    },
                                    onDragEnd = handleFolderDragEnd,
                                    onDragCancel = { dragState.clear() },
                                    onCheckIn = { triggerHabitCheckIn(habit, st) },
                                    onFallbackCheckIn = {
                                        triggerHabitFallbackCheckIn(habit, st, cueMeta?.fallback.orEmpty())
                                    },
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = tween(220),
                                        placementSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                    )
                                )
                            }
                        }

                        if (useFolderMode) {
                            itemsIndexed(groups, key = { _, g -> "hgrp_${g.id}" }) { _, group ->
                                val children = regularByGroup[group.id].orEmpty()
                                val checkedInGroup = remember(children, habitStatsById) {
                                    children.count { h -> habitStatsById[h.id]?.isTodayChecked == true }
                                }
                                val isExpanded = group.id in expandedHabitGroupIds
                                val isHabitDropTarget = dragState.payload is HabitDragPayload.HabitItem &&
                                    dragState.hoveredGroupId == group.id &&
                                    (dragState.payload as? HabitDragPayload.HabitItem)?.habit?.groupId != group.id
                                val isDraggingThisGroup = (dragState.payload as? HabitDragPayload.GroupItem)?.group?.id == group.id
                                val isReorderTarget = dragState.payload is HabitDragPayload.GroupItem &&
                                    dragState.hoveredReorderGroupId == group.id

                                val chevronRotation by animateFloatAsState(
                                    targetValue = if (isExpanded) 90f else 0f,
                                    animationSpec = tween(200),
                                    label = "habit_group_chevron_${group.id}"
                                )
                                var groupCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
                                val latestGroup by rememberUpdatedState(group)
                                DisposableEffect(group.id) {
                                    onDispose { dragState.groupBounds.remove(group.id) }
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onGloballyPositioned { coords ->
                                            groupCoords = coords
                                            dragState.groupBounds[group.id] = coords.boundsInRoot()
                                        }
                                ) {
                                    if (isReorderTarget && !dragState.reorderInsertAfter) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(bottom = 4.dp)
                                                .height(3.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary)
                                        )
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = if (isHabitDropTarget) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f)
                                        } else {
                                            atmosphere.cardSurface
                                        },
                                        border = BorderStroke(
                                            width = if (isHabitDropTarget) 1.5.dp else 1.dp,
                                            color = if (isHabitDropTarget) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .alpha(if (isDraggingThisGroup) 0.35f else 1f)
                                            .testTag("habit_group_folder_${group.id}")
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        scope.launch { vm.prefs.toggleHabitGroupExpanded(group.id) }
                                                    }
                                                    .pointerInput(group.id) {
                                                        detectDragGesturesAfterLongPress(
                                                            onDragStart = { localOffset ->
                                                                val rootPt = groupCoords?.localToRoot(localOffset) ?: Offset.Zero
                                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                dragState.startDrag(HabitDragPayload.GroupItem(latestGroup), rootPt)
                                                            },
                                                            onDrag = { change, dragAmount ->
                                                                change.consume()
                                                                if (dragState.updateDrag(dragAmount)) {
                                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                }
                                                            },
                                                            onDragEnd = handleFolderDragEnd,
                                                            onDragCancel = { dragState.clear() }
                                                        )
                                                    }
                                                    .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Default.DragIndicator,
                                                    contentDescription = "长按拖动调整分组顺序",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Icon(
                                                    Icons.Default.ChevronRight,
                                                    contentDescription = if (isExpanded) "收起分组" else "展开分组",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier
                                                        .size(18.dp)
                                                        .rotate(chevronRotation)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Icon(
                                                    if (isExpanded) Icons.Default.FolderOpen else Icons.Default.Folder,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                                Spacer(Modifier.width(9.dp))
                                                Text(
                                                    text = group.name,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (isHabitDropTarget) {
                                                    Text(
                                                        "松手移入",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.padding(end = 6.dp)
                                                    )
                                                } else {
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                                                    ) {
                                                        Text(
                                                            text = if (children.isEmpty()) "0" else "$checkedInGroup/${children.size}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                IconButton(
                                                    onClick = { editingHabitGroup = group },
                                                    modifier = Modifier.testTag("habit_group_more_${group.id}")
                                                ) {
                                                    Icon(
                                                        Icons.Default.MoreVert,
                                                        contentDescription = "分组操作",
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }

                                            AnimatedVisibility(
                                                visible = isExpanded,
                                                enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                                                exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                                    if (children.isEmpty()) {
                                                        Text(
                                                            "暂无习惯",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                                        )
                                                    } else {
                                                        children.forEach { habit ->
                                                            val isScheduledToday = remember(habit, today) { HabitStatsEngine.isScheduledDay(habit, today) }
                                                            val st = habitStatsById[habit.id] ?: HabitStatsEngine.computeStats(habit, logsByHabit[habit.id].orEmpty(), freezesByHabit[habit.id].orEmpty(), today)
                                                            val missedYesterday = remember(habit, logsByHabit[habit.id], freezesByHabit[habit.id], today) {
                                                                com.example.core.MotivationAdvancedEngine.isHabitMissedYesterday(
                                                                    habit = habit,
                                                                    logs = logsByHabit[habit.id].orEmpty(),
                                                                    freezes = freezesByHabit[habit.id].orEmpty(),
                                                                    today = today
                                                                )
                                                            }
                                                            val cueMeta = habitCueMap[habit.id]
                                                            HabitListRowCard(
                                                                habit = habit,
                                                                st = st,
                                                                isScheduledToday = isScheduledToday,
                                                                cueAndFallback = cueMeta,
                                                                missedYesterday = missedYesterday,
                                                                burstTriggerKey = burstTriggerByHabit[habit.id] ?: 0L,
                                                                isDragging = (dragState.payload as? HabitDragPayload.HabitItem)?.habit?.id == habit.id,
                                                                dragEnabled = true,
                                                                onClick = { onOpenHabitDetail(habit.id) },
                                                                onLongClick = {
                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                    habitActionSheetTarget = habit
                                                                },
                                                                onDragStart = { startRoot ->
                                                                    dragState.startDrag(HabitDragPayload.HabitItem(habit), startRoot)
                                                                },
                                                                onDragDelta = { delta ->
                                                                    if (dragState.updateDrag(delta)) {
                                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    }
                                                                },
                                                                onDragEnd = handleFolderDragEnd,
                                                                onDragCancel = { dragState.clear() },
                                                                onCheckIn = { triggerHabitCheckIn(habit, st) },
                                                                onFallbackCheckIn = {
                                                                    triggerHabitFallbackCheckIn(habit, st, cueMeta?.fallback.orEmpty())
                                                                }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (isReorderTarget && dragState.reorderInsertAfter) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 4.dp)
                                                .height(3.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary)
                                        )
                                    }
                                }
                            }

                            if (ungroupedRegularHabits.isNotEmpty() || (dragState.payload as? HabitDragPayload.HabitItem)?.habit?.groupId != null) {
                                item(key = "habits_unassigned_header") {
                                    DisposableEffect(Unit) {
                                        onDispose { dragState.unassignedBounds = null }
                                    }
                                    val showUnassignedDrop = (dragState.payload as? HabitDragPayload.HabitItem)?.habit?.groupId != null
                                    val highlighted = showUnassignedDrop && dragState.hoveringUnassigned
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (highlighted) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f) else Color.Transparent,
                                        border = if (showUnassignedDrop) {
                                            BorderStroke(
                                                width = if (highlighted) 1.5.dp else 1.dp,
                                                color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                            )
                                        } else null,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 2.dp)
                                            .onGloballyPositioned { coords ->
                                                dragState.unassignedBounds = coords.boundsInRoot()
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(
                                                    horizontal = if (showUnassignedDrop) 12.dp else 4.dp,
                                                    vertical = if (showUnassignedDrop) 8.dp else 2.dp
                                                ),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "未分组 (${ungroupedRegularHabits.size})",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (showUnassignedDrop) {
                                                Text(
                                                    text = if (highlighted) "松手移出分组" else "拖到此处移出分组",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            items(ungroupedRegularHabits, key = { it.id }) { habit ->
                                val isScheduledToday = remember(habit, today) { HabitStatsEngine.isScheduledDay(habit, today) }
                                val st = habitStatsById[habit.id] ?: HabitStatsEngine.computeStats(habit, logsByHabit[habit.id].orEmpty(), freezesByHabit[habit.id].orEmpty(), today)
                                val missedYesterday = remember(habit, logsByHabit[habit.id], freezesByHabit[habit.id], today) {
                                    com.example.core.MotivationAdvancedEngine.isHabitMissedYesterday(
                                        habit = habit,
                                        logs = logsByHabit[habit.id].orEmpty(),
                                        freezes = freezesByHabit[habit.id].orEmpty(),
                                        today = today
                                    )
                                }
                                val cueMeta = habitCueMap[habit.id]
                                HabitListRowCard(
                                    habit = habit,
                                    st = st,
                                    isScheduledToday = isScheduledToday,
                                    cueAndFallback = cueMeta,
                                    missedYesterday = missedYesterday,
                                    burstTriggerKey = burstTriggerByHabit[habit.id] ?: 0L,
                                    isDragging = (dragState.payload as? HabitDragPayload.HabitItem)?.habit?.id == habit.id,
                                    dragEnabled = true,
                                    onClick = { onOpenHabitDetail(habit.id) },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        habitActionSheetTarget = habit
                                    },
                                    onDragStart = { startRoot ->
                                        dragState.startDrag(HabitDragPayload.HabitItem(habit), startRoot)
                                    },
                                    onDragDelta = { delta ->
                                        if (dragState.updateDrag(delta)) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    },
                                    onDragEnd = handleFolderDragEnd,
                                    onDragCancel = { dragState.clear() },
                                    onCheckIn = { triggerHabitCheckIn(habit, st) },
                                    onFallbackCheckIn = {
                                        triggerHabitFallbackCheckIn(habit, st, cueMeta?.fallback.orEmpty())
                                    },
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = tween(220),
                                        placementSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                    )
                                )
                            }
                        } else {
                            if (pinnedHabits.isNotEmpty() && regularHabits.isNotEmpty()) {
                                item(key = "habits_regular_header") {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                                    ) {
                                        Text(
                                            text = "其他习惯 (${regularHabits.size})",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        HorizontalDivider(
                                            modifier = Modifier.weight(1f),
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                        )
                                    }
                                }
                            }

                            items(regularHabits, key = { it.id }) { habit ->
                                val isScheduledToday = remember(habit, today) { HabitStatsEngine.isScheduledDay(habit, today) }
                                val st = habitStatsById[habit.id] ?: HabitStatsEngine.computeStats(habit, logsByHabit[habit.id].orEmpty(), freezesByHabit[habit.id].orEmpty(), today)
                                val missedYesterday = remember(habit, logsByHabit[habit.id], freezesByHabit[habit.id], today) {
                                    com.example.core.MotivationAdvancedEngine.isHabitMissedYesterday(
                                        habit = habit,
                                        logs = logsByHabit[habit.id].orEmpty(),
                                        freezes = freezesByHabit[habit.id].orEmpty(),
                                        today = today
                                    )
                                }
                                val cueMeta = habitCueMap[habit.id]
                                HabitListRowCard(
                                    habit = habit,
                                    st = st,
                                    isScheduledToday = isScheduledToday,
                                    cueAndFallback = cueMeta,
                                    missedYesterday = missedYesterday,
                                    burstTriggerKey = burstTriggerByHabit[habit.id] ?: 0L,
                                    isDragging = false,
                                    dragEnabled = false,
                                    onClick = { onOpenHabitDetail(habit.id) },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        habitActionSheetTarget = habit
                                    },
                                    onCheckIn = { triggerHabitCheckIn(habit, st) },
                                    onFallbackCheckIn = {
                                        triggerHabitFallbackCheckIn(habit, st, cueMeta?.fallback.orEmpty())
                                    },
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = tween(220),
                                        placementSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        // Floating drag ghost for habits & habit groups
        dragState.payload?.let { active ->
            val relOffset = dragState.pointerInRoot - dragState.overlayOriginInRoot
            val label = when (active) {
                is HabitDragPayload.HabitItem -> "${active.habit.icon} ${active.habit.name}"
                is HabitDragPayload.GroupItem -> active.group.name
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                shadowElevation = 8.dp,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .zIndex(20f)
                    .offset {
                        IntOffset(
                            x = (relOffset.x - 110f).roundToInt(),
                            y = (relOffset.y - 64f).roundToInt()
                        )
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (active is HabitDragPayload.GroupItem) {
                        Icon(
                            Icons.Default.Folder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 190.dp)
                    )
                }
            }
        }

        HabitAchievementOverlay(
            event = activeAchievement,
            onDismissed = { activeAchievement = null }
        )
    }

    habitActionSheetTarget?.let { target ->
        val targetStats = habitStatsById[target.id] ?: HabitStatsEngine.computeStats(
            target,
            logsByHabit[target.id].orEmpty(),
            freezesByHabit[target.id].orEmpty(),
            today
        )
        ModalBottomSheet(
            onDismissRequest = { habitActionSheetTarget = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(bottom = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(Color(target.colorArgb).copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(target.icon, style = MaterialTheme.typography.titleLarge)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = target.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = buildList {
                                if (target.isPinned) add("当前已置顶")
                                add("连续 ${targetStats.currentStreak} 天")
                                if (targetStats.isTodayChecked) add("今日已完成")
                                else if (targetStats.isTodayFrozen) add("今日冻结中")
                                else if (targetStats.isTodaySkipped) add("今日已跳过")
                            }.joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (target.isPinned) BrandAmber else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                ListItem(
                    headlineContent = {
                        Text(if (target.isPinned) "取消置顶" else "置顶习惯", fontWeight = FontWeight.Medium)
                    },
                    supportingContent = {
                        Text(if (target.isPinned) "移回普通习惯列表" else "固定在顶部「已置顶」分组并高亮标识")
                    },
                    leadingContent = {
                        Icon(Icons.Default.PushPin, contentDescription = null, tint = BrandAmber)
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            val wasPinned = target.isPinned
                            habitActionSheetTarget = null
                            scope.launch {
                                vm.repo.toggleHabitPin(target.id)
                                vm.showMessage(if (wasPinned) "已取消置顶" else "已置顶「${target.name}」")
                            }
                        }
                        .testTag("habit_sheet_pin")
                )
                if (targetStats.isTodayChecked || targetStats.todayValue > 0) {
                    ListItem(
                        headlineContent = { Text("撤销今日打卡", fontWeight = FontWeight.Medium) },
                        supportingContent = { Text("清除今天的打卡记录，恢复待打卡状态") },
                        leadingContent = {
                            Icon(Icons.Default.Undo, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                habitActionSheetTarget = null
                                scope.launch {
                                    vm.repo.undoHabitCheckInToday(target.id, today)
                                    vm.showMessage("已撤销「${target.name}」今日打卡")
                                }
                            }
                            .testTag("habit_sheet_undo_checkin")
                    )
                }
                if (target.isNumeric && targetStats.isTodayChecked && !targetStats.isTodayFrozen) {
                    val step = target.stepValue.coerceAtLeast(1)
                    ListItem(
                        headlineContent = { Text("再记一次（+$step${target.unit}）", fontWeight = FontWeight.Medium) },
                        supportingContent = { Text("当前今日进度 ${targetStats.todayValue}/${target.targetValue}${target.unit}") },
                        leadingContent = {
                            Icon(Icons.Default.AddCircleOutline, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                habitActionSheetTarget = null
                                scope.launch {
                                    val next = vm.repo.incrementNumericHabitExtra(target.id, today)
                                    if (next != null) {
                                        HabitHaptics.triggerStepTick(context, view, enabled = prefs.habitHapticsEnabled)
                                        vm.showMessage("「${target.name}」已累计至 $next${target.unit}")
                                    }
                                }
                            }
                            .testTag("habit_sheet_extra_step")
                    )
                }
                if (!targetStats.isTodayFrozen) {
                    ListItem(
                        headlineContent = {
                            Text(if (targetStats.isTodaySkipped) "取消今日跳过" else "今日跳过（保留连胜）", fontWeight = FontWeight.Medium)
                        },
                        leadingContent = {
                            Icon(Icons.Default.FastForward, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                val wasSkipped = targetStats.isTodaySkipped
                                habitActionSheetTarget = null
                                scope.launch {
                                    vm.repo.toggleSkipHabit(target.id, today)
                                    vm.showMessage(if (wasSkipped) "已取消跳过" else "已将「${target.name}」今日设为跳过")
                                }
                            }
                            .testTag("habit_sheet_skip")
                    )
                }
                ListItem(
                    headlineContent = {
                        Text(if (targetStats.isTodayFrozen) "解除今日冻结" else "今日冻结（请假保连胜）", fontWeight = FontWeight.Medium)
                    },
                    leadingContent = {
                        Icon(Icons.Default.AcUnit, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            val wasFrozen = targetStats.isTodayFrozen
                            habitActionSheetTarget = null
                            scope.launch {
                                if (wasFrozen) {
                                    vm.repo.unfreezeHabitToday(target.id)
                                    vm.showMessage("已解除「${target.name}」冻结")
                                } else {
                                    vm.repo.freezeHabit(target.id, durationDays = 1)
                                    vm.showMessage("已将「${target.name}」今日冻结")
                                }
                            }
                        }
                        .testTag("habit_sheet_freeze")
                )
                ListItem(
                    headlineContent = { Text("编辑习惯", fontWeight = FontWeight.Medium) },
                    leadingContent = {
                        Icon(Icons.Default.Edit, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            habitActionSheetTarget = null
                            onOpenHabitEditor(target.id)
                        }
                        .testTag("habit_sheet_edit")
                )
                ListItem(
                    headlineContent = { Text("归档习惯", fontWeight = FontWeight.Medium) },
                    supportingContent = { Text("保留完整历史记录并暂停提醒，可在任务页已归档恢复") },
                    leadingContent = {
                        Icon(Icons.Default.Archive, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            habitActionSheetTarget = null
                            scope.launch {
                                vm.repo.archiveHabit(target.id, true)
                                vm.showMessage("已归档习惯「${target.name}」")
                            }
                        }
                        .testTag("habit_sheet_archive")
                )
                ListItem(
                    headlineContent = {
                        Text("删除习惯", fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.error)
                    },
                    supportingContent = { Text("移入回收站，可随时恢复") },
                    leadingContent = {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            habitActionSheetTarget = null
                            vm.trashHabitWithUndo(target.id)
                        }
                        .testTag("habit_sheet_delete")
                )
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    activeStackFlow?.let { (slot, queue) ->
        val actionableQueue = remember(queue, freezesByHabit, habitStatsById, today) {
            queue.filter { h ->
                HabitStatsEngine.isFrozenOn(freezesByHabit[h.id].orEmpty(), today) == null &&
                    habitStatsById[h.id]?.isTodaySkipped != true
            }
        }
        val checkedTodayIds = remember(actionableQueue, habitStatsById) {
            actionableQueue.filter { h ->
                habitStatsById[h.id]?.isTodayChecked == true
            }.map { it.id }.toSet()
        }
        val routineWinText = "完成「${slot.flowTitle}」连打"
        val todayIso = today.toIsoString()
        val bonusAlreadyClaimedToday = remember(prefs.unplannedWinsJson, todayIso, routineWinText) {
            com.example.core.RetentionAndRitualEngine.parseUnplannedWins(prefs.unplannedWinsJson)
                .any { it.dateIso == todayIso && it.text.trim() == routineWinText }
        }
        HabitStackingFlowSheet(
            slot = slot,
            queue = actionableQueue,
            checkedIds = checkedTodayIds,
            cueMap = habitCueMap,
            bonusAlreadyClaimedToday = bonusAlreadyClaimedToday,
            onCheckInFull = { habit ->
                val st = habitStatsById[habit.id]
                    ?: HabitStatsEngine.computeStats(habit, logsByHabit[habit.id].orEmpty(), freezesByHabit[habit.id].orEmpty(), today)
                val plan = HabitCheckInFeedbackPlanner.planCheckInFeedback(
                    habit = habit,
                    stats = st,
                    activeTodayCheckedCount = activeTodayStats.first,
                    activeTotalCount = activeTodayStats.second,
                    forceFull = true
                )
                scope.launch {
                    val res = vm.repo.checkInHabit(habit.id, today, forceFull = true, allowResetWhenDone = false)
                    if (res == com.example.data.repository.ShichengRepository.HabitCheckInResult.CHECKED_IN) {
                        val evt = plan.achievementEvent
                        HabitHaptics.triggerHabitComplete(
                            context = context,
                            view = view,
                            isMilestone = evt?.isMilestone == true,
                            enabled = prefs.habitHapticsEnabled
                        )
                        if (evt != null) {
                            burstTriggerByHabit[habit.id] = evt.eventId
                            activeAchievement = evt
                        }
                    }
                }
            },
            onCheckInFallback = { habit, fbText ->
                val st = habitStatsById[habit.id]
                    ?: HabitStatsEngine.computeStats(habit, logsByHabit[habit.id].orEmpty(), freezesByHabit[habit.id].orEmpty(), today)
                val plan = HabitCheckInFeedbackPlanner.planCheckInFeedback(
                    habit = habit,
                    stats = st,
                    activeTodayCheckedCount = activeTodayStats.first,
                    activeTotalCount = activeTodayStats.second,
                    forceFull = true
                )
                scope.launch {
                    val res = vm.repo.checkInHabit(habit.id, today, forceFull = true, allowResetWhenDone = false)
                    if (res == com.example.data.repository.ShichengRepository.HabitCheckInResult.CHECKED_IN) {
                        val evt = plan.achievementEvent
                        HabitHaptics.triggerHabitComplete(
                            context = context,
                            view = view,
                            isMilestone = evt?.isMilestone == true,
                            enabled = prefs.habitHapticsEnabled
                        )
                        if (evt != null) {
                            burstTriggerByHabit[habit.id] = evt.eventId
                            activeAchievement = evt
                        }
                        vm.showMessage("⚡ 保底完成「${habit.name}」：$fbText")
                    }
                }
            },
            onRoutineCompleteBonus = {
                scope.launch {
                    val granted = vm.prefs.addUnplannedWinOncePerDay(todayIso, routineWinText)
                    if (granted) {
                        vm.showMessage("🎉 「${slot.flowTitle}」通关，奖励 +5 拾光豆！")
                    } else {
                        vm.showMessage("🎉 「${slot.flowTitle}」已全部完成！（今日通关奖励已领取）")
                    }
                }
            },
            onDismiss = { activeStackFlow = null }
        )
    }

    if (showStackConfigSheet) {
        val activeAllHabits = remember(habits) {
            habits.filter { !it.isTrashed && !it.isArchived }
                .sortedWith(compareByDescending<HabitEntity> { it.isPinned }.thenBy { it.sortOrder }.thenBy { it.id })
        }
        HabitStackInfoAndConfigSheet(
            habits = activeAllHabits,
            routineMap = habitRoutineMap,
            onAssignSlot = { habitId, slot ->
                scope.launch {
                    vm.prefs.setHabitRoutineGroup(habitId, slot.code)
                }
            },
            onDismiss = { showStackConfigSheet = false }
        )
    }

    editingHabitGroup?.let { g ->
        ModalBottomSheet(
            onDismissRequest = { editingHabitGroup = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    g.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
                ListItem(
                    headlineContent = { Text("重命名分组") },
                    leadingContent = { Icon(Icons.Default.Edit, contentDescription = null) },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            editingHabitGroup = null
                            renamingHabitGroup = g
                        }
                )
                ListItem(
                    headlineContent = { Text("删除分组", color = MaterialTheme.colorScheme.error) },
                    leadingContent = {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            editingHabitGroup = null
                            scope.launch {
                                if (selectedGroupId == g.id) selectedGroupId = null
                                vm.repo.deleteHabitGroup(g.id)
                            }
                        }
                )
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    renamingHabitGroup?.let { g ->
        SimpleInputDialog(
            title = "重命名习惯分组",
            label = "分组名称",
            initialValue = g.name,
            onDismiss = { renamingHabitGroup = null },
            onConfirm = { newName ->
                renamingHabitGroup = null
                scope.launch { vm.repo.renameHabitGroup(g, newName) }
            }
        )
    }

    if (showGroupsDialog) {
        HabitGroupsManageSheet(
            groups = groups,
            onCreateGroup = { name -> scope.launch { vm.repo.createHabitGroup(name) } },
            onRenameGroup = { g, newName -> scope.launch { vm.repo.renameHabitGroup(g, newName) } },
            onReorderGroups = { ids -> scope.launch { vm.repo.reorderHabitGroups(ids) } },
            onDeleteGroup = { g ->
                scope.launch {
                    if (selectedGroupId == g.id) selectedGroupId = null
                    vm.repo.deleteHabitGroup(g.id)
                }
            },
            onDismiss = { showGroupsDialog = false }
        )
    }

    if (showReorderSheet) {
        val reorderCandidates = remember(habits) {
            habits.filter { !it.isTrashed && !it.isArchived }
                .sortedWith(compareBy<HabitEntity> { it.sortOrder }.thenBy { it.id })
        }
        HabitReorderBottomSheet(
            habits = reorderCandidates,
            onSaveOrder = { orderedIds ->
                showReorderSheet = false
                vm.reorderHabits(orderedIds)
                vm.showMessage("已保存习惯顺序")
            },
            onDismiss = { showReorderSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HabitReorderBottomSheet(
    habits: List<HabitEntity>,
    onSaveOrder: (List<Long>) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var ordered by remember(habits) { mutableStateOf(habits) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .testTag("habits_reorder_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "自定义习惯顺序",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { onSaveOrder(ordered.map { it.id }) },
                    modifier = Modifier.testTag("habits_reorder_save_btn")
                ) {
                    Text("保存", fontWeight = FontWeight.SemiBold)
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(ordered, key = { _, h -> h.id }) { idx, habit ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = LocalShichengAtmosphere.current.tonalPillBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(
                                fadeInSpec = tween(160),
                                placementSpec = spring(stiffness = Spring.StiffnessMediumLow)
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(Color(habit.colorArgb).copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(habit.icon, style = MaterialTheme.typography.titleMedium)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = habit.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (habit.isPinned) {
                                        Icon(
                                            imageVector = Icons.Default.PushPin,
                                            contentDescription = "已置顶",
                                            tint = BrandAmber,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "第 ${idx + 1} 位",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                enabled = idx > 0,
                                onClick = {
                                    if (idx > 0) {
                                        val next = ordered.toMutableList()
                                        val item = next.removeAt(idx)
                                        next.add(idx - 1, item)
                                        ordered = next
                                    }
                                },
                                modifier = Modifier.size(48.dp).testTag("habit_reorder_up_${habit.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowUp,
                                    contentDescription = "上移「${habit.name}」"
                                )
                            }
                            IconButton(
                                enabled = idx < ordered.lastIndex,
                                onClick = {
                                    if (idx < ordered.lastIndex) {
                                        val next = ordered.toMutableList()
                                        val item = next.removeAt(idx)
                                        next.add(idx + 1, item)
                                        ordered = next
                                    }
                                },
                                modifier = Modifier.size(48.dp).testTag("habit_reorder_down_${habit.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "下移「${habit.name}」"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HabitGroupsManageSheet(
    groups: List<HabitGroupEntity>,
    onCreateGroup: (String) -> Unit,
    onRenameGroup: (HabitGroupEntity, String) -> Unit,
    onReorderGroups: (List<Long>) -> Unit,
    onDeleteGroup: (HabitGroupEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var newName by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf<HabitGroupEntity?>(null) }
    var draggingGroup by remember { mutableStateOf<HabitGroupEntity?>(null) }
    var pointerInRoot by remember { mutableStateOf(Offset.Zero) }
    var hoveredId by remember { mutableStateOf<Long?>(null) }
    var insertAfter by remember { mutableStateOf(false) }
    val rowBounds = remember { mutableStateMapOf<Long, Rect>() }
    val latestGroups by rememberUpdatedState(groups)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("habit_groups_manage_sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "习惯分组管理",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = { Text("新分组名称") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    enabled = newName.trim().isNotEmpty(),
                    onClick = {
                        val n = newName.trim()
                        newName = ""
                        onCreateGroup(n)
                    },
                    modifier = Modifier.height(48.dp)
                ) { Text("添加") }
            }

            if (groups.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(groups, key = { _, g -> g.id }) { _, g ->
                        var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
                        val latestG by rememberUpdatedState(g)
                        val isTarget = draggingGroup != null && hoveredId == g.id && draggingGroup?.id != g.id

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onGloballyPositioned {
                                    coords = it
                                    rowBounds[g.id] = it.boundsInRoot()
                                }
                        ) {
                            if (isTarget && !insertAfter) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 3.dp)
                                        .height(3.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .alpha(if (draggingGroup?.id == g.id) 0.4f else 1f)
                                    .pointerInput(g.id) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { local ->
                                                draggingGroup = latestG
                                                pointerInRoot = coords?.localToRoot(local) ?: Offset.Zero
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                pointerInRoot += dragAmount
                                                val hit = rowBounds.entries.firstOrNull { (id, rect) ->
                                                    id != latestG.id && rect.contains(pointerInRoot)
                                                }
                                                val nextHover = hit?.key
                                                val nextAfter = hit?.let { pointerInRoot.y >= it.value.center.y } ?: false
                                                if (nextHover != hoveredId || nextAfter != insertAfter) {
                                                    hoveredId = nextHover
                                                    insertAfter = nextAfter
                                                    if (nextHover != null) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    }
                                                }
                                            },
                                            onDragEnd = {
                                                val active = draggingGroup
                                                val target = hoveredId
                                                val after = insertAfter
                                                draggingGroup = null
                                                hoveredId = null
                                                if (active != null && target != null && target != active.id) {
                                                    val ids = latestGroups.map { it.id }.toMutableList()
                                                    val from = ids.indexOf(active.id)
                                                    if (from >= 0) {
                                                        ids.removeAt(from)
                                                        val to = ids.indexOf(target)
                                                        if (to >= 0) {
                                                            ids.add((if (after) to + 1 else to).coerceIn(0, ids.size), active.id)
                                                            onReorderGroups(ids)
                                                        }
                                                    }
                                                }
                                            },
                                            onDragCancel = {
                                                draggingGroup = null
                                                hoveredId = null
                                            }
                                        )
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.DragIndicator,
                                        contentDescription = "长按拖动排序",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = g.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { renaming = g }) {
                                        Icon(Icons.Default.Edit, contentDescription = "重命名", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { onDeleteGroup(g) }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "删除分组", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            if (isTarget && insertAfter) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 3.dp)
                                        .height(3.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    renaming?.let { g ->
        SimpleInputDialog(
            title = "重命名分组",
            label = "分组名称",
            initialValue = g.name,
            onDismiss = { renaming = null },
            onConfirm = { name ->
                renaming = null
                onRenameGroup(g, name)
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HabitListRowCard(
    habit: HabitEntity,
    st: HabitComputedStats,
    isScheduledToday: Boolean,
    cueAndFallback: com.example.core.HabitCueAndFallback? = null,
    missedYesterday: Boolean = false,
    burstTriggerKey: Long,
    isDragging: Boolean = false,
    dragEnabled: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDragStart: ((Offset) -> Unit)? = null,
    onDragDelta: ((Offset) -> Unit)? = null,
    onDragEnd: (() -> Unit)? = null,
    onDragCancel: (() -> Unit)? = null,
    onCheckIn: () -> Unit,
    onFallbackCheckIn: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val atmosphere = LocalShichengAtmosphere.current
    val haptic = LocalHapticFeedback.current
    val accent = Color(habit.colorArgb)
    val pinnedWashColor = if (atmosphere.isDark) Color(0xFFFCD34D) else BrandAmber
    val pinnedTextTint = if (atmosphere.isDark) Color(0xFFFDE68A) else BrandAmber
    val btnBg by animateColorAsState(
        targetValue = if (st.isTodayChecked) accent else MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = tween(240),
        label = "habit_btn_bg_${habit.id}"
    )
    val btnFg by animateColorAsState(
        targetValue = if (st.isTodayChecked) Color.White else MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(240),
        label = "habit_btn_fg_${habit.id}"
    )
    val badgeScale by animateFloatAsState(
        targetValue = if (st.isTodayChecked) 1.06f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "habit_badge_scale_${habit.id}"
    )
    var cardCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val latestOnLongClick by rememberUpdatedState(onLongClick)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnDragDelta by rememberUpdatedState(onDragDelta)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)
    val latestOnDragCancel by rememberUpdatedState(onDragCancel)

    EditorialSurfaceCard(
        accentColor = if (habit.isPinned) BrandAmber else accent,
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (isDragging) 0.32f else 1f)
            .onGloballyPositioned { cardCoords = it }
            .then(
                if (dragEnabled && onDragStart != null && onDragDelta != null && onDragEnd != null) {
                    Modifier
                        .clickable(onClick = onClick)
                        .pointerInput(habit.id, dragEnabled) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val longPress = awaitLongPressOrCancellation(down.id)
                                if (longPress != null) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    var draggingStarted = false
                                    var totalMove = Offset.Zero
                                    val completed = drag(longPress.id) { change ->
                                        val delta = change.positionChange()
                                        totalMove += delta
                                        if (!draggingStarted && totalMove.getDistance() > viewConfiguration.touchSlop) {
                                            draggingStarted = true
                                            val startRoot = cardCoords?.localToRoot(change.position) ?: Offset.Zero
                                            latestOnDragStart?.invoke(startRoot)
                                        }
                                        if (draggingStarted) {
                                            change.consume()
                                            latestOnDragDelta?.invoke(delta)
                                        }
                                    }
                                    if (draggingStarted) {
                                        if (completed) latestOnDragEnd?.invoke() else latestOnDragCancel?.invoke()
                                    } else {
                                        latestOnLongClick()
                                    }
                                }
                            }
                        }
                } else {
                    Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
                }
            )
            .testTag("habit_card_${habit.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (habit.isPinned) {
                        Modifier.background(
                            Brush.linearGradient(
                                listOf(
                                    pinnedWashColor.copy(alpha = if (atmosphere.isDark) 0.22f else 0.16f),
                                    Color.Transparent
                                )
                            )
                        )
                    } else Modifier
                )
                .padding(horizontal = 12.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center
            ) {
                HabitBadgeCelebrationHalo(
                    burstTriggerKey = burstTriggerKey,
                    accentColor = accent,
                    modifier = Modifier.size(64.dp)
                )
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .graphicsLayer { scaleX = badgeScale; scaleY = badgeScale }
                        .clip(RoundedCornerShape(15.dp))
                        .background(accent.copy(alpha = if (st.isTodayChecked) 0.22f else 0.13f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(habit.icon, style = MaterialTheme.typography.titleLarge)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        habit.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (habit.isPinned) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (!isScheduledToday && !st.isTodayChecked) {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                    if (habit.isPinned) {
                        Surface(
                            shape = CircleShape,
                            color = pinnedWashColor.copy(alpha = if (atmosphere.isDark) 0.28f else 0.20f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    Icons.Default.PushPin,
                                    contentDescription = "已置顶",
                                    tint = pinnedTextTint,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    "置顶",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = pinnedTextTint
                                )
                            }
                        }
                    }
                    if (!isScheduledToday) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                "今日休息",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                val sub = buildList {
                    add("连续 ${st.currentStreak} 天")
                    add("累计 ${st.totalCheckIns} 次")
                    if (habit.isNumeric && st.isTodayChecked) {
                        add("今日 ${st.todayValue}/${habit.targetValue}${habit.unit}")
                    }
                    if (st.isTodayFrozen) add("已冻结")
                    else if (st.isTodaySkipped) add("今日跳过")
                    if (habit.goalDays != null) add("周期 ${st.cycleDaysDone}/${habit.goalDays}")
                    val remDisplay = HabitReminderWorkManager.formatReminderDisplay(habit.reminderTimeHm)
                    if (remDisplay.isNotEmpty()) add("提醒 $remDisplay")
                }.joinToString(" · ")
                Spacer(Modifier.height(2.dp))
                Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!cueAndFallback?.cue.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "🪝 ${cueAndFallback?.cue}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isScheduledToday && missedYesterday && !st.isTodayChecked && !st.isTodayFrozen && !st.isTodaySkipped) {
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = BrandAmber.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "昨日漏卡",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFB45309),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                if (!cueAndFallback?.fallback.isNullOrBlank() && !st.isTodayChecked && !st.isTodayFrozen && !st.isTodaySkipped && onFallbackCheckIn != null) {
                    Spacer(Modifier.height(5.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onFallbackCheckIn)
                            .testTag("habit_fallback_checkin_${habit.id}")
                    ) {
                        Text(
                            text = "⚡ 保底打卡：${cueAndFallback?.fallback}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                if (habit.isNumeric) {
                    Spacer(Modifier.height(6.dp))
                    val progress by animateFloatAsState(
                        targetValue = (st.todayValue.toFloat() / habit.targetValue.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f),
                        animationSpec = tween(350, easing = FastOutSlowInEasing),
                        label = "habit_prog_${habit.id}"
                    )
                    LinearProgressIndicator(
                        progress = { progress },
                        color = accent,
                        trackColor = accent.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            val canCheckIn = !st.isTodayFrozen && !st.isTodayChecked
            val checkIconScale by animateFloatAsState(
                targetValue = if (st.isTodayChecked) 1f else 0.4f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "habit_check_icon_${habit.id}"
            )
            Surface(
                modifier = Modifier
                    .heightIn(min = 42.dp)
                    .then(if (canCheckIn) Modifier.pressScale() else Modifier)
                    .clip(RoundedCornerShape(14.dp))
                    .then(if (canCheckIn) Modifier.clickable(onClick = onCheckIn) else Modifier)
                    .testTag("habit_checkin_${habit.id}"),
                shape = RoundedCornerShape(14.dp),
                color = btnBg
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (st.isTodayChecked) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = btnFg,
                            modifier = Modifier
                                .size(16.dp)
                                .graphicsLayer {
                                    scaleX = checkIconScale
                                    scaleY = checkIconScale
                                }
                        )
                    }
                    Text(
                        text = when {
                            st.isTodayFrozen -> "冻结中"
                            st.isTodayChecked -> "已完成"
                            habit.isNumeric -> "${st.todayValue}/${habit.targetValue}${habit.unit}"
                            else -> "打卡"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = btnFg
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HabitEditorScreen(
    vm: ShichengViewModel,
    habitId: Long?,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val groups by vm.habitGroups.collectAsStateWithLifecycle()
    val prefs by vm.appPrefs.collectAsStateWithLifecycle()

    var loaded by remember(habitId) { mutableStateOf(habitId == null) }
    var existing by remember(habitId) { mutableStateOf<HabitEntity?>(null) }

    var name by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf("✅") }
    var colorArgb by remember { mutableLongStateOf(PresetSixColors.first()) }
    var isNumeric by remember { mutableStateOf(false) }
    var targetValue by remember { mutableStateOf("8") }
    var stepValue by remember { mutableStateOf("1") }
    var unit by remember { mutableStateOf("杯") }
    var repeatDays by remember { mutableStateOf(setOf(1, 2, 3, 4, 5, 6, 7)) }
    var groupId by remember { mutableStateOf<Long?>(null) }
    var reminderTimes by remember { mutableStateOf<List<TimeHm>>(emptyList()) }
    var showEditorAddTimePicker by remember { mutableStateOf(false) }
    var editingReminderTime by remember { mutableStateOf<TimeHm?>(null) }
    var goalDays by remember { mutableStateOf<Int?>(null) }
    var triggerCue by remember { mutableStateOf("") }
    var lowEnergyFallback by remember { mutableStateOf("") }
    var routineSlot by remember { mutableStateOf(com.example.core.HabitRoutineSlot.ANY) }

    LaunchedEffect(habitId) {
        if (habitId != null) {
            val h = vm.repo.getHabitById(habitId)
            if (h == null || h.purgedAt != null) {
                vm.showMessage("该习惯已不存在")
                onBack()
                return@LaunchedEffect
            }
            val cueMap = com.example.core.MotivationAdvancedEngine.parseHabitCueAndFallbackMap(prefs.habitCueAndFallbackJson)
            val routineMap = com.example.core.RetentionAndRitualEngine.parseHabitRoutineGroups(prefs.habitRoutineGroupsJson)
            val meta = cueMap[habitId]
            triggerCue = meta?.cue.orEmpty()
            lowEnergyFallback = meta?.fallback.orEmpty()
            routineSlot = routineMap[habitId] ?: com.example.core.HabitRoutineSlot.ANY
            existing = h
            name = h.name
            icon = h.icon
            colorArgb = h.colorArgb
            isNumeric = h.isNumeric
            targetValue = h.targetValue.toString()
            stepValue = h.stepValue.toString()
            unit = h.unit
            repeatDays = HabitStatsEngine.scheduledWeekdays(h)
            groupId = h.groupId
            reminderTimes = HabitReminderWorkManager.parseReminderTimes(h.reminderTimeHm)
            goalDays = h.goalDays
            loaded = true
        }
    }

    var initialFingerprint by remember(habitId) { mutableStateOf<String?>(null) }
    var isSaving by remember(habitId) { mutableStateOf(false) }
    val currentFingerprint = remember(
        name, icon, colorArgb, isNumeric, targetValue, stepValue, unit,
        repeatDays, groupId, reminderTimes, goalDays, triggerCue, lowEnergyFallback, routineSlot
    ) {
        listOf(
            name.trim(), icon, colorArgb.toString(), isNumeric.toString(),
            targetValue, stepValue, unit.trim(),
            repeatDays.sorted().joinToString(","),
            groupId?.toString().orEmpty(),
            HabitReminderWorkManager.formatReminderTimesCsv(reminderTimes).orEmpty(),
            goalDays?.toString().orEmpty(),
            triggerCue.trim(),
            lowEnergyFallback.trim(),
            routineSlot.code
        ).joinToString("::")
    }
    LaunchedEffect(loaded) {
        if (loaded && initialFingerprint == null) {
            initialFingerprint = currentFingerprint
        }
    }
    val isTrashed = existing?.isTrashed == true
    val hasUnsavedChanges = loaded && !isTrashed && initialFingerprint != null && currentFingerprint != initialFingerprint
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showPermanentDeleteConfirm by remember { mutableStateOf(false) }

    UnsavedChangesGuard(
        hasUnsavedChanges = hasUnsavedChanges,
        showDialog = showDiscardDialog,
        onShowDialog = { showDiscardDialog = true },
        onDismissDialog = { showDiscardDialog = false },
        onConfirmDiscard = onBack
    )

    if (showPermanentDeleteConfirm && habitId != null) {
        ConfirmDialog(
            title = "彻底删除习惯",
            message = "彻底删除后无法从回收站恢复该习惯，是否继续？",
            confirmText = "彻底删除",
            isDestructive = true,
            onDismiss = { showPermanentDeleteConfirm = false },
            onConfirm = {
                showPermanentDeleteConfirm = false
                vm.deleteHabitPermanently(habitId)
                onBack()
            }
        )
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text(if (habitId == null) "新建习惯" else "编辑习惯", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = { if (hasUnsavedChanges) showDiscardDialog = true else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (habitId != null && !isTrashed) {
                        IconButton(
                            enabled = loaded && !isSaving,
                            onClick = {
                                if (isSaving) return@IconButton
                                vm.trashHabitWithUndo(habitId)
                                onBack()
                            },
                            modifier = Modifier.testTag("habit_editor_trash_button")
                        ) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = "移入回收站",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    Button(
                        enabled = loaded && !isSaving && !isTrashed,
                        onClick = {
                            if (isSaving || isTrashed) return@Button
                            if (habitId != null && existing == null) return@Button
                            val cleanName = name.trim()
                            if (cleanName.isEmpty()) {
                                vm.showMessage("请输入习惯名称")
                                return@Button
                            }
                            val daysCsv = if (repeatDays.size == 7 || repeatDays.isEmpty()) "" else repeatDays.sorted().joinToString(",")
                            val validRem = HabitReminderWorkManager.formatReminderTimesCsv(reminderTimes)
                            isSaving = true
                            scope.launch {
                                try {
                                    val base = existing ?: HabitEntity(name = cleanName, createdDateIso = DateTimeUtil.today().toIsoString())
                                    val savedId = vm.repo.saveHabit(
                                        base.copy(
                                            name = cleanName,
                                            icon = icon,
                                            colorArgb = colorArgb,
                                            isNumeric = isNumeric,
                                            targetValue = if (isNumeric) (targetValue.toIntOrNull() ?: 1).coerceAtLeast(1) else 1,
                                            stepValue = if (isNumeric) (stepValue.toIntOrNull() ?: 1).coerceAtLeast(1) else 1,
                                            unit = if (isNumeric) unit.trim() else "",
                                            repeatDaysCsv = daysCsv,
                                            groupId = groupId,
                                            reminderTimeHm = validRem,
                                            goalDays = goalDays
                                        )
                                    )
                                    val finalHabitId = if (base.id > 0L) base.id else savedId
                                    vm.prefs.setHabitCueAndFallback(finalHabitId, triggerCue, lowEnergyFallback)
                                    vm.prefs.setHabitRoutineGroup(finalHabitId, routineSlot.code)
                                    vm.reminderScheduler.syncHabitReminder(finalHabitId)
                                    vm.showMessage("习惯已保存")
                                    onBack()
                                } catch (t: Throwable) {
                                    isSaving = false
                                    vm.showMessage("保存失败：${t.message ?: "请重试"}")
                                }
                            }
                        },
                        modifier = Modifier.testTag("habit_save_button")
                    ) { Text("保存") }
                }
            )
        }
    ) { innerPadding ->
        if (!loaded) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }

        val editorAccent = Color(colorArgb)
        val atmosphere = LocalShichengAtmosphere.current
        var showAppearanceSheet by remember { mutableStateOf(false) }
        var showNumericSheet by remember { mutableStateOf(false) }
        var showRepeatDaysSheet by remember { mutableStateOf(false) }
        var showGoalDaysSheet by remember { mutableStateOf(false) }
        var showRoutineSlotSheet by remember { mutableStateOf(false) }
        var showGroupSheet by remember { mutableStateOf(false) }
        var showAnchorSheet by remember { mutableStateOf(false) }
        var showReminderSheet by remember { mutableStateOf(false) }

        val repeatDaysLabel = when {
            repeatDays.size == 7 || repeatDays.isEmpty() -> "每天"
            repeatDays == setOf(1, 2, 3, 4, 5) -> "工作日"
            repeatDays == setOf(6, 7) -> "周末"
            else -> repeatDays.sorted().joinToString("、") { DateTimeUtil.weekdayShortCn(it) }
        }
        val numericLabel = if (isNumeric) {
            val t = targetValue.toIntOrNull()?.coerceAtLeast(1) ?: 1
            val u = unit.trim()
            "数值 ${t}$u"
        } else {
            "数值目标"
        }
        val reminderLabel = when {
            reminderTimes.isEmpty() -> "提醒"
            reminderTimes.size == 1 -> reminderTimes.first().toHmString()
            else -> "${reminderTimes.size}个提醒"
        }
        val currentGroupName = remember(groupId, groups) {
            groupId?.let { id -> groups.firstOrNull { it.id == id }?.name }
        }
        val hasAnchor = triggerCue.isNotBlank() || lowEnergyFallback.isNotBlank()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (isTrashed && habitId != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth().testTag("habit_editor_trash_banner")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            "该习惯位于回收站中，请先恢复后再编辑",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                vm.restoreHabitFromTrash(habitId)
                                onBack()
                            },
                            modifier = Modifier.testTag("habit_editor_restore_button")
                        ) { Text("恢复") }
                        TextButton(
                            onClick = { showPermanentDeleteConfirm = true },
                            modifier = Modifier.testTag("habit_editor_purge_button")
                        ) { Text("彻底删除", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
            // Compact identity row: tappable icon/color badge + habit name input
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    enabled = !isTrashed,
                    onClick = { showAppearanceSheet = true },
                    shape = RoundedCornerShape(16.dp),
                    color = editorAccent.copy(alpha = if (atmosphere.isDark) 0.24f else 0.14f),
                    border = BorderStroke(1.2.dp, editorAccent.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .size(56.dp)
                        .testTag("habit_editor_appearance_badge")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(icon, style = MaterialTheme.typography.headlineSmall)
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (!isTrashed) name = it },
                    readOnly = isTrashed,
                    label = { Text("习惯名称") },
                    placeholder = { Text("如：每天喝水 8 杯") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("habit_editor_name_input")
                )
            }

            // Compact quick-action attribute bar (consistent with Task, Subtask & Event editors)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    enabled = !isTrashed,
                    selected = true,
                    onClick = { showAppearanceSheet = true },
                    border = null,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = editorAccent.copy(alpha = if (atmosphere.isDark) 0.24f else 0.14f),
                        selectedLabelColor = editorAccent,
                        selectedLeadingIconColor = editorAccent
                    ),
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(editorAccent)
                        )
                    },
                    label = { Text("图标与配色", maxLines = 1) },
                    modifier = Modifier.testTag("habit_attr_appearance_btn")
                )
                FilterChip(
                    enabled = !isTrashed,
                    selected = repeatDays.size in 1..6,
                    onClick = { showRepeatDaysSheet = true },
                    border = null,
                    colors = shichengTonalFilterChipColors(),
                    leadingIcon = { Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(repeatDaysLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("habit_attr_repeat_btn")
                )
                FilterChip(
                    enabled = !isTrashed,
                    selected = reminderTimes.isNotEmpty(),
                    onClick = { showReminderSheet = true },
                    border = null,
                    colors = shichengTonalFilterChipColors(),
                    leadingIcon = {
                        Icon(
                            if (reminderTimes.isNotEmpty()) Icons.Default.NotificationsActive else Icons.Default.NotificationsNone,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(reminderLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("habit_attr_reminder_btn")
                )
                FilterChip(
                    enabled = !isTrashed,
                    selected = isNumeric,
                    onClick = { showNumericSheet = true },
                    border = null,
                    colors = shichengTonalFilterChipColors(),
                    leadingIcon = { Icon(Icons.Default.TrendingUp, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(numericLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("habit_attr_numeric_btn")
                )
                FilterChip(
                    enabled = !isTrashed,
                    selected = goalDays != null,
                    onClick = { showGoalDaysSheet = true },
                    border = null,
                    colors = shichengTonalFilterChipColors(),
                    leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(goalDays?.let { "${it}天周期" } ?: "目标周期", maxLines = 1) },
                    modifier = Modifier.testTag("habit_attr_goal_btn")
                )
                FilterChip(
                    enabled = !isTrashed,
                    selected = routineSlot != com.example.core.HabitRoutineSlot.ANY,
                    onClick = { showRoutineSlotSheet = true },
                    border = null,
                    colors = shichengTonalFilterChipColors(),
                    leadingIcon = { Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = {
                        Text(
                            if (routineSlot == com.example.core.HabitRoutineSlot.ANY) "串联时段"
                            else "${routineSlot.emoji} ${routineSlot.label}",
                            maxLines = 1
                        )
                    },
                    modifier = Modifier.testTag("habit_attr_routine_btn")
                )
                if (groups.isNotEmpty()) {
                    FilterChip(
                        enabled = !isTrashed,
                        selected = currentGroupName != null,
                        onClick = { showGroupSheet = true },
                        border = null,
                        colors = shichengTonalFilterChipColors(),
                        leadingIcon = { Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(currentGroupName ?: "分组", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("habit_attr_group_btn")
                    )
                }
                FilterChip(
                    enabled = !isTrashed,
                    selected = hasAnchor,
                    onClick = { showAnchorSheet = true },
                    border = null,
                    colors = shichengTonalFilterChipColors(),
                    leadingIcon = { Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(if (hasAnchor) "已设行为锚点" else "防断签锚点", maxLines = 1) },
                    modifier = Modifier.testTag("habit_attr_anchor_btn")
                )
            }

            // Compact live summary when advanced options are configured
            if (hasAnchor || reminderTimes.isNotEmpty() || isNumeric) {
                EditorialSurfaceCard(containerColor = atmosphere.cardSurface, cornerRadius = 16.dp) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isNumeric) {
                            val t = targetValue.toIntOrNull()?.coerceAtLeast(1) ?: 1
                            val s = stepValue.toIntOrNull()?.coerceAtLeast(1) ?: 1
                            val u = unit.trim()
                            Text(
                                text = "每日累计目标：$t$u（每次 +$s$u）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (reminderTimes.isNotEmpty()) {
                            Text(
                                text = "每日提醒：${reminderTimes.joinToString(" · ") { it.toHmString() }}（静音也振动）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (triggerCue.isNotBlank()) {
                            Text(
                                text = "🪝 触发锚点：$triggerCue",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (lowEnergyFallback.isNotBlank()) {
                            Text(
                                text = "⚡ 低电量保底：$lowEnergyFallback",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }
        }

        if (showAppearanceSheet) {
            ModalBottomSheet(
                onDismissRequest = { showAppearanceSheet = false },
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
                    Text("图标与主题色", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("图标", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HABIT_ICONS.forEach { ic ->
                            FilterChip(
                                selected = icon == ic,
                                onClick = { icon = ic },
                                label = { Text(ic) },
                                border = null,
                                colors = shichengTonalFilterChipColors()
                            )
                        }
                    }
                    Text("主题色", style = MaterialTheme.typography.labelLarge)
                    ColorDotPickerRow(
                        colors = PresetSixColors,
                        selectedColor = colorArgb,
                        onSelect = { c -> c?.let { colorArgb = it } }
                    )
                }
            }
        }

        if (showRepeatDaysSheet) {
            ModalBottomSheet(
                onDismissRequest = { showRepeatDaysSheet = false },
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("打卡日", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = repeatDays.size == 7,
                            onClick = { repeatDays = setOf(1, 2, 3, 4, 5, 6, 7) },
                            label = { Text("每天") },
                            border = null,
                            colors = shichengTonalFilterChipColors()
                        )
                        FilterChip(
                            selected = repeatDays == setOf(1, 2, 3, 4, 5),
                            onClick = { repeatDays = setOf(1, 2, 3, 4, 5) },
                            label = { Text("工作日") },
                            border = null,
                            colors = shichengTonalFilterChipColors()
                        )
                        FilterChip(
                            selected = repeatDays == setOf(6, 7),
                            onClick = { repeatDays = setOf(6, 7) },
                            label = { Text("周末") },
                            border = null,
                            colors = shichengTonalFilterChipColors()
                        )
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        (1..7).forEach { dow ->
                            val sel = dow in repeatDays
                            FilterChip(
                                selected = sel,
                                onClick = {
                                    repeatDays = if (sel && repeatDays.size > 1) repeatDays - dow else repeatDays + dow
                                },
                                label = { Text(DateTimeUtil.weekdayShortCn(dow)) },
                                border = null,
                                colors = shichengTonalFilterChipColors()
                            )
                        }
                    }
                }
            }
        }

        if (showNumericSheet) {
            ModalBottomSheet(
                onDismissRequest = { showNumericSheet = false },
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("数值累加型习惯", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("如喝水 8 杯、阅读 30 分钟", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = isNumeric, onCheckedChange = { isNumeric = it })
                    }
                    if (isNumeric) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = targetValue,
                                onValueChange = { targetValue = it.filter(Char::isDigit) },
                                label = { Text("每日目标") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = stepValue,
                                onValueChange = { stepValue = it.filter(Char::isDigit) },
                                label = { Text("步进") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = unit,
                                onValueChange = { unit = it },
                                label = { Text("单位") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        if (showGoalDaysSheet) {
            ModalBottomSheet(
                onDismissRequest = { showGoalDaysSheet = false },
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("目标周期", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf<Int?>(null, 7, 21, 30, 66, 100).forEach { g ->
                            FilterChip(
                                selected = goalDays == g,
                                onClick = {
                                    goalDays = g
                                    showGoalDaysSheet = false
                                },
                                label = { Text(g?.let { "${it}天" } ?: "无目标") },
                                border = null,
                                colors = shichengTonalFilterChipColors()
                            )
                        }
                    }
                }
            }
        }

        if (showRoutineSlotSheet) {
            ModalBottomSheet(
                onDismissRequest = { showRoutineSlotSheet = false },
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("习惯串联流程时段", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        com.example.core.HabitRoutineSlot.entries.forEach { slot ->
                            FilterChip(
                                selected = routineSlot == slot,
                                onClick = {
                                    routineSlot = slot
                                    showRoutineSlotSheet = false
                                },
                                label = { Text("${slot.emoji} ${slot.label}") },
                                border = null,
                                colors = shichengTonalFilterChipColors(),
                                modifier = Modifier.testTag("habit_routine_slot_${slot.code.lowercase()}")
                            )
                        }
                    }
                }
            }
        }

        if (showGroupSheet && groups.isNotEmpty()) {
            ModalBottomSheet(
                onDismissRequest = { showGroupSheet = false },
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("所属分组", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = groupId == null,
                            onClick = {
                                groupId = null
                                showGroupSheet = false
                            },
                            label = { Text("无分组") },
                            border = null,
                            colors = shichengTonalFilterChipColors()
                        )
                        groups.forEach { g ->
                            FilterChip(
                                selected = groupId == g.id,
                                onClick = {
                                    groupId = g.id
                                    showGroupSheet = false
                                },
                                label = { Text(g.name) },
                                border = null,
                                colors = shichengTonalFilterChipColors()
                            )
                        }
                    }
                }
            }
        }

        if (showAnchorSheet) {
            ModalBottomSheet(
                onDismissRequest = { showAnchorSheet = false },
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("防断签行为锚点（选填）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = triggerCue,
                        onValueChange = { triggerCue = it.take(70) },
                        label = { Text("「如果…就…」触发锚点") },
                        placeholder = { Text("如：晚饭刷完碗后，立刻换鞋出门") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("habit_editor_cue_input")
                    )
                    OutlinedTextField(
                        value = lowEnergyFallback,
                        onValueChange = { lowEnergyFallback = it.take(50) },
                        label = { Text("低电量保底目标") },
                        placeholder = { Text("如：太累时拉伸 2 分钟 / 读 1 页也算完成") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("habit_editor_fallback_input")
                    )
                }
            }
        }

        if (showReminderSheet) {
            ModalBottomSheet(
                onDismissRequest = { showReminderSheet = false },
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                val remOn = reminderTimes.isNotEmpty()
                val remDisplay = reminderTimes.joinToString(" · ") { it.toHmString() }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                if (reminderTimes.size > 1) "每日定时提醒（${reminderTimes.size} 个时刻）" else "每日定时提醒",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                if (remOn) "每天 $remDisplay 发送通知（静音模式也振动）" else "支持多个提醒时刻，静音模式也会振动提醒",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = remOn,
                            onCheckedChange = { on ->
                                reminderTimes = if (on) {
                                    listOf(TimeHm.parse(HabitReminderWorkManager.DEFAULT_REMINDER_HM) ?: TimeHm(20, 0))
                                } else {
                                    emptyList()
                                }
                            },
                            modifier = Modifier.testTag("habit_editor_reminder_switch")
                        )
                    }
                    if (remOn) {
                        HabitMultiReminderTimesFlow(
                            times = reminderTimes,
                            accent = editorAccent,
                            onEditTime = { editingReminderTime = it },
                            onRemoveTime = { target ->
                                reminderTimes = reminderTimes.filterNot { it.totalMinutes() == target.totalMinutes() }
                            },
                            onAddClick = { showEditorAddTimePicker = true },
                            addButtonTag = "habit_editor_add_reminder_btn"
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HABIT_REMINDER_PRESETS.forEach { preset ->
                                val presetTime = TimeHm.parse(preset) ?: return@forEach
                                val selected = reminderTimes.any { it.totalMinutes() == presetTime.totalMinutes() }
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        val next = if (selected) {
                                            reminderTimes.filterNot { it.totalMinutes() == presetTime.totalMinutes() }
                                        } else {
                                            reminderTimes + presetTime
                                        }
                                        reminderTimes = next.distinctBy { it.totalMinutes() }
                                            .sortedBy { it.totalMinutes() }
                                            .take(HabitReminderWorkManager.MAX_DAILY_REMINDERS)
                                    },
                                    label = { Text(preset, style = MaterialTheme.typography.labelSmall) },
                                    border = null,
                                    colors = shichengTonalFilterChipColors()
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditorAddTimePicker) {
        val defaultInit = reminderTimes.lastOrNull()?.let { TimeHm((it.hour + 2) % 24, it.minute) } ?: TimeHm(20, 0)
        WheelTimePickerDialog(
            title = "添加每日提醒时刻",
            initialTime = defaultInit,
            onDismiss = { showEditorAddTimePicker = false },
            onConfirm = { picked ->
                showEditorAddTimePicker = false
                reminderTimes = (reminderTimes + picked)
                    .distinctBy { it.totalMinutes() }
                    .sortedBy { it.totalMinutes() }
                    .take(HabitReminderWorkManager.MAX_DAILY_REMINDERS)
            }
        )
    }

    editingReminderTime?.let { oldTime ->
        WheelTimePickerDialog(
            title = "修改提醒时刻",
            initialTime = oldTime,
            onDismiss = { editingReminderTime = null },
            onConfirm = { picked ->
                editingReminderTime = null
                reminderTimes = (reminderTimes.filterNot { it.totalMinutes() == oldTime.totalMinutes() } + picked)
                    .distinctBy { it.totalMinutes() }
                    .sortedBy { it.totalMinutes() }
                    .take(HabitReminderWorkManager.MAX_DAILY_REMINDERS)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitDetailScreen(
    vm: ShichengViewModel,
    habitId: Long,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    // Read synchronously from already-warm StateFlows so frame 0 renders full detail immediately (zero "习惯不存在" flash!)
    val allHabits by vm.habits.collectAsStateWithLifecycle()
    val allLogs by vm.habitLogs.collectAsStateWithLifecycle()
    val allFreezes by vm.habitFreezes.collectAsStateWithLifecycle()
    val perms by vm.permissions.collectAsStateWithLifecycle()
    val prefs by vm.appPrefs.collectAsStateWithLifecycle()

    val liveHabit = remember(allHabits, habitId) { allHabits.firstOrNull { it.id == habitId } }
    // Keep last known habit snapshot while animating out after deletion
    var cachedHabit by remember(habitId) { mutableStateOf(liveHabit) }
    if (liveHabit != null) {
        cachedHabit = liveHabit
    }
    var hasExited by remember(habitId) { mutableStateOf(false) }
    fun triggerBack() {
        if (!hasExited) {
            hasExited = true
            onBack()
        }
    }
    var wasActiveOnEntry by remember(habitId) { mutableStateOf(false) }
    LaunchedEffect(liveHabit?.id, liveHabit?.isTrashed) {
        val current = liveHabit
        if (current != null && !current.isTrashed) {
            wasActiveOnEntry = true
        } else if (wasActiveOnEntry && (current == null || current.isTrashed)) {
            triggerBack()
        }
    }

    val logs = remember(allLogs, habitId) { allLogs.filter { it.habitId == habitId } }
    val freezes = remember(allFreezes, habitId) { allFreezes.filter { it.habitId == habitId } }
    val today by vm.currentDate.collectAsStateWithLifecycle()

    var showFreezeDialog by remember { mutableStateOf(false) }
    var showPermanentDeleteConfirm by remember { mutableStateOf(false) }
    var detailAchievement by remember { mutableStateOf<HabitAchievementEvent?>(null) }

    val h = liveHabit ?: cachedHabit
    if (h == null) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    expandedHeight = 52.dp,
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = { Text("习惯详情") },
                    navigationIcon = { IconButton(onClick = { triggerBack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") } }
                )
            }
        ) { p ->
            Box(Modifier.fillMaxSize().padding(p), contentAlignment = Alignment.Center) { Text("习惯不存在") }
        }
        return
    }

    val stats = remember(h, logs, freezes, today) { HabitStatsEngine.computeStats(h, logs, freezes, today) }
    val logMap = remember(logs) { logs.associateBy { it.dateIso } }
    val accent = remember(h.colorArgb) { Color(h.colorArgb) }
    val last30Rows = remember(h, logMap, freezes, today) {
        (29 downTo 0).map { offset ->
            val d = today.plusDays(-offset)
            d to HabitStatsEngine.dayState(h, d, logMap, freezes, today)
        }.chunked(6)
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                expandedHeight = 52.dp,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text("${h.icon} ${h.name}", fontWeight = FontWeight.SemiBold) },
                navigationIcon = { IconButton(onClick = { triggerBack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") } },
                actions = {
                    if (!h.isTrashed) {
                        IconButton(onClick = {
                            val last14 = (13 downTo 0).map { offset ->
                                val d = today.plusDays(-offset)
                                val stLabel = when (HabitStatsEngine.dayState(h, d, logMap, freezes, today)) {
                                    HabitDayState.CHECKED -> "☑ 已打卡"
                                    HabitDayState.FROZEN -> "❄ 已冻结"
                                    HabitDayState.SKIPPED -> "⏭ 已跳过"
                                    HabitDayState.UNSCHEDULED -> "· 休息日"
                                    else -> "☐ 未打卡"
                                }
                                d.toMmDd() to stLabel
                            }
                            ShareCardRenderer.shareHabitCard(
                                context = context,
                                habitName = "${h.icon} ${h.name}",
                                streak = stats.currentStreak,
                                longest = stats.longestStreak,
                                total = stats.totalCheckIns,
                                last14States = last14,
                                onFailure = { vm.showMessage("分享失败：${it.message}") }
                            )
                        }) { Icon(Icons.Default.Share, contentDescription = "分享打卡卡片") }
                        IconButton(onClick = { onEdit(h.id) }) { Icon(Icons.Default.Edit, contentDescription = "编辑习惯") }
                        IconButton(onClick = {
                            vm.deleteHabitWithUndo(h.id)
                            triggerBack()
                        }) { Icon(Icons.Default.DeleteOutline, contentDescription = "删除习惯", tint = MaterialTheme.colorScheme.error) }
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
                .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatMiniCard("当前连续", "${stats.currentStreak} 天", accent, Modifier.weight(1f))
                StatMiniCard("最长连续", "${stats.longestStreak} 天", MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
                StatMiniCard("累计打卡", "${stats.totalCheckIns} 次", MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
            }

            if (h.goalDays != null) {
                val cycleProgress by animateFloatAsState(
                    targetValue = (stats.cycleDaysDone.toFloat() / h.goalDays.toFloat()).coerceIn(0f, 1f),
                    animationSpec = tween(420),
                    label = "habit_cycle_prog"
                )
                EditorialSurfaceCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("目标周期：${stats.cycleDaysDone} / ${h.goalDays} 天（已完成 ${h.completedCycles} 个周期）", style = MaterialTheme.typography.labelLarge)
                        LinearProgressIndicator(
                            progress = { cycleProgress },
                            color = accent,
                            trackColor = accent.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth().height(9.dp).clip(CircleShape)
                        )
                    }
                }
            }

            if (h.isTrashed) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth().testTag("habit_detail_trash_banner")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            "该习惯位于回收站中，请先恢复后再打卡或设置提醒",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { vm.restoreHabitFromTrash(h.id) },
                            modifier = Modifier.testTag("habit_detail_restore_trash_btn")
                        ) { Text("恢复") }
                        TextButton(
                            onClick = { showPermanentDeleteConfirm = true },
                            modifier = Modifier.testTag("habit_detail_purge_trash_btn")
                        ) { Text("彻底删除", color = MaterialTheme.colorScheme.error) }
                    }
                }
            } else if (h.isArchived) {
                EditorialSurfaceCard(
                    cornerRadius = 16.dp,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "该习惯已归档（只读暂停）",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "恢复为进行中后即可继续打卡、补卡与冻结保护",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    vm.repo.archiveHabit(h.id, false)
                                    vm.showMessage("已恢复习惯「${h.name}」")
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("habit_detail_restore_archived_btn")
                        ) {
                            Text("恢复习惯")
                        }
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        enabled = !stats.isTodayFrozen,
                        onClick = {
                            if (!stats.isTodayChecked) {
                                val plan = HabitCheckInFeedbackPlanner.planCheckInFeedback(
                                    habit = h,
                                    stats = stats
                                )
                                if (plan.willComplete) {
                                    HabitHaptics.triggerHabitComplete(
                                        context = context,
                                        view = view,
                                        isMilestone = plan.achievementEvent?.isMilestone == true,
                                        enabled = prefs.habitHapticsEnabled
                                    )
                                    detailAchievement = plan.achievementEvent
                                } else {
                                    HabitHaptics.triggerStepTick(context, view, enabled = prefs.habitHapticsEnabled)
                                }
                            } else {
                                HabitHaptics.triggerStepTick(context, view, enabled = prefs.habitHapticsEnabled)
                            }
                            scope.launch { vm.repo.checkInHabit(h.id, today, allowResetWhenDone = true) }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).pressScale().testTag("habit_detail_checkin_button")
                    ) { Text(if (stats.isTodayChecked) "重置今日打卡" else "今日打卡") }

                    FilledTonalButton(
                        onClick = {
                            if (stats.isTodayFrozen) {
                                scope.launch { vm.repo.unfreezeHabitToday(h.id); vm.showMessage("已解除冻结") }
                            } else {
                                showFreezeDialog = true
                            }
                        },
                        shape = RoundedCornerShape(14.dp)
                    ) { Text(if (stats.isTodayFrozen) "解除冻结" else "假期冻结") }

                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                vm.repo.archiveHabit(h.id, true)
                                vm.showMessage("已归档习惯")
                                triggerBack()
                            }
                        },
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("归档") }
                }
            }

            if (!h.isTrashed) {
                HabitDetailReminderCard(
                    habit = h,
                    freezes = freezes,
                    isTodayChecked = stats.isTodayChecked,
                    isTodaySkipped = stats.isTodaySkipped,
                    notificationsGranted = perms.hasNotificationPermission,
                    accent = accent,
                    onRefreshPermissions = { vm.refreshPermissions() },
                    onUpdateReminder = { newHm ->
                        scope.launch {
                            vm.repo.updateHabitReminder(h.id, newHm)
                            val nextMillis = vm.reminderScheduler.syncHabitReminder(h.id)
                            val display = HabitReminderWorkManager.formatReminderDisplay(newHm)
                            if (display.isEmpty()) {
                                vm.showMessage("已关闭「${h.name}」的每日提醒")
                            } else if (nextMillis != null) {
                                val summary = HabitReminderWorkManager.formatNextTriggerSummary(nextMillis)
                                vm.showMessage("已设置每日 $display 提醒（$summary）")
                            } else {
                                vm.showMessage("已设置每日 $display 提醒")
                            }
                        }
                    },
                    onPermissionDenied = {
                        vm.showMessage("未授予通知权限，请在系统设置中开启通知后重试")
                    }
                )
            }

            EditorialSurfaceCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("近 30 天记录", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    val frozenBg = MaterialTheme.colorScheme.tertiaryContainer
                    val skippedBg = MaterialTheme.colorScheme.secondaryContainer
                    val defaultBg = MaterialTheme.colorScheme.surfaceContainerLow
                    val onSurfaceCol = MaterialTheme.colorScheme.onSurface

                    last30Rows.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            row.forEach { (d, st) ->
                                val bg = when (st) {
                                    HabitDayState.CHECKED -> accent
                                    HabitDayState.FROZEN -> frozenBg
                                    HabitDayState.SKIPPED -> skippedBg
                                    else -> defaultBg
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(bg)
                                        .clickable {
                                            if (h.isTrashed) {
                                                vm.showMessage("该习惯位于回收站中，请先恢复后再操作")
                                                return@clickable
                                            }
                                            if (h.isArchived) {
                                                vm.showMessage("已归档习惯处于暂停状态，请先恢复后再补卡或修改")
                                                return@clickable
                                            }
                                            if (st != HabitDayState.FROZEN) {
                                                if (st != HabitDayState.CHECKED) {
                                                    val plan = HabitCheckInFeedbackPlanner.planCheckInFeedback(
                                                        habit = h,
                                                        stats = stats,
                                                        forceFull = true,
                                                        isRetroactiveDate = d != today,
                                                        dateLabel = d.toMmDd()
                                                    )
                                                    if (plan.willComplete) {
                                                        HabitHaptics.triggerHabitComplete(
                                                            context = context,
                                                            view = view,
                                                            isMilestone = plan.achievementEvent?.isMilestone == true,
                                                            enabled = prefs.habitHapticsEnabled
                                                        )
                                                        detailAchievement = plan.achievementEvent
                                                    }
                                                } else {
                                                    HabitHaptics.triggerStepTick(context, view, enabled = prefs.habitHapticsEnabled)
                                                }
                                                scope.launch { vm.repo.checkInHabit(h.id, d, forceFull = true, allowResetWhenDone = true) }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            "${d.month}/${d.day}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (st == HabitDayState.CHECKED) FontWeight.Bold else FontWeight.Normal,
                                            color = if (st == HabitDayState.CHECKED) Color.White else onSurfaceCol
                                        )
                                        if (st == HabitDayState.SKIPPED) {
                                            Text("跳过", style = MaterialTheme.typography.labelSmall)
                                        } else if (st == HabitDayState.FROZEN) {
                                            Text("冻", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (!h.isTrashed && !h.isArchived && !stats.isTodayFrozen) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { scope.launch { vm.repo.toggleSkipHabit(h.id, today) } }) {
                                Text(if (stats.isTodaySkipped) "取消今日跳过" else "标记今日为跳过（不中断连续）")
                            }
                        }
                    }
                }
            }
        }
    }

    HabitAchievementOverlay(
        event = detailAchievement,
        onDismissed = { detailAchievement = null }
    )
    }

    if (showPermanentDeleteConfirm) {
        ConfirmDialog(
            title = "彻底删除习惯",
            message = "彻底删除后无法从回收站恢复该习惯，是否继续？",
            confirmText = "彻底删除",
            isDestructive = true,
            onDismiss = { showPermanentDeleteConfirm = false },
            onConfirm = {
                showPermanentDeleteConfirm = false
                vm.deleteHabitPermanently(h.id)
                triggerBack()
            }
        )
    }

    if (showFreezeDialog) {
        AlertDialog(
            onDismissRequest = { showFreezeDialog = false },
            title = { Text("冻结习惯（假期保护）") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("冻结期间无需打卡，不会中断连续天数：", style = MaterialTheme.typography.bodySmall)
                    listOf(7 to "冻结 7 天", 14 to "冻结 14 天", 30 to "冻结 30 天", null to "无限期冻结").forEach { (days, label) ->
                        FilledTonalButton(
                            onClick = {
                                showFreezeDialog = false
                                scope.launch { vm.repo.freezeHabit(h.id, days); vm.showMessage("已开启$label") }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(label) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showFreezeDialog = false }) { Text("取消") } }
        )
    }
}

@Composable
private fun StatMiniCard(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    EditorialSurfaceCard(modifier = modifier, cornerRadius = 18.dp) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MonoNumeralStyle.copy(color = accent, fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(3.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun HabitsWeeklyMatrixView(
    habits: List<HabitEntity>,
    logsByHabit: Map<Long, List<HabitLogEntity>>,
    freezesByHabit: Map<Long, List<HabitFreezeEntity>>,
    today: DateYmd,
    onOpenHabitDetail: (Long) -> Unit,
    onToggleCell: (HabitEntity, DateYmd) -> Unit,
    modifier: Modifier = Modifier
) {
    val maxPastWeeks = 104
    val pagerScope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = maxPastWeeks, pageCount = { maxPastWeeks + 1 })
    val weekOffset = pagerState.currentPage - maxPastWeeks
    val weekdayChars = remember { listOf("一", "二", "三", "四", "五", "六", "日") }

    val logsMapByHabitAndIso = remember(logsByHabit) {
        logsByHabit.mapValues { (_, list) -> list.associateBy { it.dateIso } }
    }

    HorizontalPager(
        state = pagerState,
        beyondViewportPageCount = 1,
        modifier = modifier.testTag("habits_weekly_matrix_pager")
    ) { page ->
        val pageOffset = page - maxPastWeeks
        val endDate = remember(today, pageOffset) { today.plusDays(pageOffset * 7) }
        val days = remember(endDate) { (-6..0).map { endDate.plusDays(it) } }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("habits_weekly_matrix_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "matrix_header_card") {
            EditorialSurfaceCard(cornerRadius = 20.dp) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            enabled = page > 0,
                            onClick = { pagerScope.launch { pagerState.animateScrollToPage((page - 1).coerceAtLeast(0)) } },
                            modifier = Modifier.testTag("habits_matrix_prev_week")
                        ) {
                            Icon(Icons.Default.ChevronLeft, contentDescription = "前7天", modifier = Modifier.size(20.dp))
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val first = days.first()
                            val last = days.last()
                            Text(
                                text = "${first.month}/${first.day} - ${last.month}/${last.day}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (weekOffset != 0) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable { pagerScope.launch { pagerState.animateScrollToPage(maxPastWeeks) } }
                                        .testTag("habits_matrix_back_today")
                                ) {
                                    Text(
                                        text = "近7天",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = { if (page < maxPastWeeks) pagerScope.launch { pagerState.animateScrollToPage(page + 1) } },
                            enabled = page < maxPastWeeks,
                            modifier = Modifier.testTag("habits_matrix_next_week")
                        ) {
                            Icon(Icons.Default.ChevronRight, contentDescription = "后7天", modifier = Modifier.size(20.dp))
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "习惯 (${habits.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(104.dp).padding(start = 4.dp)
                        )
                        days.forEach { d ->
                            val isToday = d == today
                            val wk = weekdayChars[(d.dayOfWeekIso() - 1).coerceIn(0, 6)]
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = wk,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(2.dp))
                                Surface(
                                    shape = CircleShape,
                                    color = if (isToday) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    modifier = Modifier.size(22.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "${d.day}",
                                            style = MonoNumeralStyle.copy(
                                                fontSize = 11.sp,
                                                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        items(habits, key = { it.id }) { habit ->
            val accent = remember(habit.colorArgb) { Color(habit.colorArgb.toInt()) }
            val logMap = logsMapByHabitAndIso[habit.id].orEmpty()
            val habitFreezes = freezesByHabit[habit.id].orEmpty()
            val st = remember(habit, logsByHabit[habit.id], habitFreezes, today) {
                HabitStatsEngine.computeStats(habit, logsByHabit[habit.id].orEmpty(), habitFreezes, today)
            }
            val doneInWindow = remember(days, logMap, habit) {
                days.count { d -> HabitStatsEngine.isLogCompleted(habit, logMap[d.toIsoString()]) }
            }

            EditorialSurfaceCard(cornerRadius = 18.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .width(104.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenHabitDetail(habit.id) }
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(habit.icon, fontSize = 14.sp)
                            Text(
                                text = habit.name,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (st.currentStreak > 0) "🔥${st.currentStreak}天 · $doneInWindow/7" else "本周 $doneInWindow/7",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }

                    days.forEach { d ->
                        val iso = d.toIsoString()
                        val log = logMap[iso]
                        val completed = HabitStatsEngine.isLogCompleted(habit, log)
                        val partial = !completed && log != null && !log.isSkipped && log.value > 0
                        val skipped = log?.isSkipped == true
                        val frozen = HabitStatsEngine.isFrozenOn(habitFreezes, d) != null
                        val scheduled = HabitStatsEngine.isScheduledDay(habit, d)
                        val isFuture = d > today

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(CircleShape)
                                .clickable(enabled = !isFuture) { onToggleCell(habit, d) }
                                .testTag("habit_matrix_cell_${habit.id}_$iso"),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                frozen -> {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("❄", fontSize = 12.sp)
                                        }
                                    }
                                }
                                completed -> {
                                    Surface(
                                        shape = CircleShape,
                                        color = accent,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = "已完成",
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                                partial -> {
                                    Surface(
                                        shape = CircleShape,
                                        color = accent.copy(alpha = 0.24f),
                                        border = BorderStroke(1.5.dp, accent),
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "${log?.value ?: 0}",
                                                style = MonoNumeralStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = accent)
                                            )
                                        }
                                    }
                                }
                                skipped -> {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                        modifier = Modifier.size(26.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("—", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                                scheduled -> {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.Transparent,
                                        border = BorderStroke(
                                            width = if (d == today) 1.6.dp else 1.1.dp,
                                            color = if (d == today) accent.copy(alpha = 0.75f) else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier.size(26.dp)
                                    ) {}
                                }
                                else -> {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

