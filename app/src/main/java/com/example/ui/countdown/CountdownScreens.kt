package com.example.ui.countdown

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.*
import com.example.data.local.CountdownEntity
import com.example.data.local.CountdownMilestoneMode
import com.example.data.local.TaskEntity
import com.example.ui.ShichengViewModel
import com.example.ui.components.*
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.MonoNumeralStyle
import com.example.ui.theme.PresetCountdownColors
import com.example.ui.theme.shichengTonalFilterChipColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CountdownScreen(
    vm: ShichengViewModel,
    isActiveTab: Boolean = true,
    onOpenEditor: (Long?) -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val countdowns by vm.countdowns.collectAsStateWithLifecycle()
    val prefs by vm.appPrefs.collectAsStateWithLifecycle()
    val tags by vm.tags.collectAsStateWithLifecycle()
    val today by vm.currentDate.collectAsStateWithLifecycle()
    val activeSorted = remember(countdowns, today) { CountdownEngine.sortCountdowns(countdowns, today) }

    val filterMode = prefs.countdownFilterMode // ALL / ANNIVERSARY / AGE
    val sortMode = prefs.countdownSortMode // SOONEST / NAME
    BackHandler(enabled = isActiveTab && filterMode != "ALL") {
        scope.launch { vm.prefs.setCountdownFilterMode("ALL") }
    }
    var actionSheetTarget by remember { mutableStateOf<CountdownEntity?>(null) }
    var goalTractionConfigTarget by remember { mutableStateOf<CountdownEntity?>(null) }
    var blueprintTarget by remember { mutableStateOf<CountdownEntity?>(null) }

    val displayedActive = remember(activeSorted, filterMode, sortMode) {
        val filtered = if (filterMode == "ALL") {
            activeSorted
        } else {
            activeSorted.filter { (item, _) ->
                when (filterMode) {
                    "ANNIVERSARY" -> CountdownEngine.resolvedMilestoneMode(item) == CountdownMilestoneMode.ANNIVERSARY
                    "AGE" -> CountdownEngine.resolvedMilestoneMode(item) == CountdownMilestoneMode.AGE
                    else -> true
                }
            }
        }
        if (sortMode == "NAME") {
            filtered.sortedWith(
                compareBy<Pair<CountdownEntity, CountdownDisplayInfo>>(
                    { !it.first.isPinned },
                    { it.first.name.lowercase() }
                )
            )
        } else {
            filtered
        }
    }

    val pinnedItems = remember(displayedActive) { displayedActive.filter { it.first.isPinned } }
    val regularItems = remember(displayedActive) { displayedActive.filter { !it.first.isPinned } }
    val upcomingRegularItems = remember(regularItems) { regularItems.filter { it.second.daysRemaining >= 0 } }
    val pastRegularItems = remember(regularItems) { regularItems.filter { it.second.daysRemaining < 0 } }
    val expandPastSection = prefs.countdownExpandPast

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                expandedHeight = 52.dp,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = {
                    Text(
                        text = "倒计时与纪念日",
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onOpenEditor(null) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.pressScale().testTag("countdown_fab_add")
            ) {
                Icon(Icons.Default.Add, contentDescription = "新建倒计时")
            }
        }
    ) { innerPadding ->
        if (activeSorted.isEmpty()) {
            EmptyStateView(
                icon = Icons.Default.HourglassTop,
                title = "还没有倒计时",
                subtitle = "记录重要考试、生日与纪念日",
                actionLabel = "新建倒计时",
                onAction = { onOpenEditor(null) },
                modifier = Modifier.fillMaxSize().padding(innerPadding)
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("ALL" to "全部", "ANNIVERSARY" to "周年", "AGE" to "年龄").forEach { (key, label) ->
                        com.example.ui.theme.TonalPillChip(
                            label = label,
                            selected = filterMode == key,
                            onClick = { scope.launch { vm.prefs.setCountdownFilterMode(key) } },
                            modifier = Modifier.testTag("countdown_filter_${key.lowercase()}")
                        )
                    }
                    val sortLabel = if (sortMode == "NAME") "名称排序" else "临近排序"
                    com.example.ui.theme.TonalPillChip(
                        label = sortLabel,
                        selected = false,
                        onClick = {
                            val nextSort = if (sortMode == "SOONEST") "NAME" else "SOONEST"
                            scope.launch { vm.prefs.setCountdownSortMode(nextSort) }
                        },
                        leadingIcon = {
                            Icon(Icons.Default.SwapVert, contentDescription = null, modifier = Modifier.size(15.dp))
                        },
                        modifier = Modifier.testTag("countdown_sort_toggle")
                    )
                }

                if (displayedActive.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Default.FilterAltOff,
                        title = "没有符合条件的倒计时",
                        subtitle = "",
                        actionLabel = "查看全部",
                        onAction = { scope.launch { vm.prefs.setCountdownFilterMode("ALL") } },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 100.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (pinnedItems.isNotEmpty()) {
                            item(key = "section_pinned_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 2.dp, bottom = 0.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PushPin,
                                        contentDescription = null,
                                        tint = BrandAmber,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "已置顶 (${pinnedItems.size})",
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
                            items(pinnedItems, key = { it.first.id }) { (item, info) ->
                                CountdownStyledCard(
                                    item = item,
                                    info = info,
                                    isGoalTraction = prefs.pinnedGoalCountdownId == item.id,
                                    onClick = { onOpenEditor(item.id) },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        actionSheetTarget = item
                                    },
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = tween(220),
                                        placementSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                    )
                                )
                            }
                            if (upcomingRegularItems.isNotEmpty()) {
                                item(key = "section_regular_header") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "即将到来 (${upcomingRegularItems.size})",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        HorizontalDivider(
                                            modifier = Modifier.weight(1f),
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                        )
                                    }
                                }
                            }
                        }

                        items(upcomingRegularItems, key = { it.first.id }) { (item, info) ->
                            CountdownStyledCard(
                                item = item,
                                info = info,
                                isGoalTraction = prefs.pinnedGoalCountdownId == item.id,
                                onClick = { onOpenEditor(item.id) },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    actionSheetTarget = item
                                },
                                modifier = Modifier.animateItem(
                                    fadeInSpec = tween(220),
                                    placementSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                )
                            )
                        }

                        if (pastRegularItems.isNotEmpty()) {
                            val isForcedExpanded = pinnedItems.isEmpty() && upcomingRegularItems.isEmpty()
                            val showPastItems = expandPastSection || isForcedExpanded
                            item(key = "section_past_header") {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .then(
                                            if (isForcedExpanded) Modifier
                                            else Modifier.clickable { scope.launch { vm.prefs.setCountdownExpandPast(!expandPastSection) } }
                                        )
                                        .testTag("countdown_past_toggle")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.History,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "已过去 (${pastRegularItems.size})",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (!isForcedExpanded) {
                                            Icon(
                                                imageVector = if (showPastItems) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                                contentDescription = if (showPastItems) "收起已过去" else "展开已过去",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            if (showPastItems) {
                                items(pastRegularItems, key = { "past_${it.first.id}" }) { (item, info) ->
                                    CountdownStyledCard(
                                        item = item,
                                        info = info,
                                        isGoalTraction = prefs.pinnedGoalCountdownId == item.id,
                                        onClick = { onOpenEditor(item.id) },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            actionSheetTarget = item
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
        }
    }

    actionSheetTarget?.let { target ->
        ModalBottomSheet(
            onDismissRequest = { actionSheetTarget = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(bottom = 6.dp)
                ) {
                    Text(target.icon, style = MaterialTheme.typography.headlineSmall)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = target.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (target.isPinned) "当前已置顶" else "未置顶",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (target.isPinned) BrandAmber else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                ListItem(
                    headlineContent = {
                        Text(
                            if (target.isPinned) "取消置顶" else "置顶倒计时",
                            fontWeight = FontWeight.Medium
                        )
                    },
                    supportingContent = {
                        Text(if (target.isPinned) "移回普通倒计时列表" else "固定在顶部「已置顶」分组并高亮标识")
                    },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.PushPin,
                            contentDescription = null,
                            tint = BrandAmber
                        )
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            actionSheetTarget = null
                            scope.launch {
                                vm.repo.toggleCountdownPin(target)
                                vm.showMessage(if (target.isPinned) "已取消置顶" else "已置顶「${target.name}」")
                            }
                        }
                        .testTag("countdown_action_pin_${target.id}")
                )
                val isCurrentGoal = prefs.pinnedGoalCountdownId == target.id
                ListItem(
                    headlineContent = {
                        Text(
                            if (isCurrentGoal) "取消首页目标牵引" else "设为首页 & 专注目标牵引",
                            fontWeight = FontWeight.Medium
                        )
                    },
                    supportingContent = {
                        Text(
                            if (isCurrentGoal) {
                                val tagSuffix = prefs.pinnedGoalLinkTag.takeIf { it.isNotBlank() }?.let { "（关联 #$it）" }.orEmpty()
                                "当前正在首页与专注页展示牵引条$tagSuffix"
                            } else {
                                "在任务首页和专注页顶部展示倒计时与本周专注推进"
                            }
                        )
                    },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.Flag,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            actionSheetTarget = null
                            if (isCurrentGoal) {
                                scope.launch {
                                    vm.prefs.setPinnedGoalCountdown(-1L, "")
                                    vm.showMessage("已取消首页目标牵引")
                                }
                            } else {
                                goalTractionConfigTarget = target
                            }
                        }
                        .testTag("countdown_action_goal_traction_${target.id}")
                )
                val blueprintTargetDate = com.example.core.MotivationAdvancedEngine.resolveNextCountdownDate(target, today)
                val isBlueprintExpired = blueprintTargetDate != null && DateTimeUtil.daysBetween(today, blueprintTargetDate) < 0
                ListItem(
                    headlineContent = {
                        Text(
                            "拆解为阶段里程碑计划包",
                            fontWeight = FontWeight.Medium,
                            color = if (isBlueprintExpired) {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    },
                    supportingContent = {
                        Text(
                            if (isBlueprintExpired) {
                                "目标日期已过去，请先编辑目标日期或开启每年重复后再拆解"
                            } else {
                                "按剩余天数一键生成筑基/推进/冲刺三阶段排期任务"
                            }
                        )
                    },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = if (isBlueprintExpired) {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            } else {
                                MaterialTheme.colorScheme.secondary
                            }
                        )
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            actionSheetTarget = null
                            if (isBlueprintExpired) {
                                vm.showMessage("该倒计时已过期，请先编辑目标日期后再拆解阶段计划")
                            } else {
                                blueprintTarget = target
                            }
                        }
                        .testTag("countdown_action_blueprint_${target.id}")
                )
                ListItem(
                    headlineContent = { Text("编辑详情", fontWeight = FontWeight.Medium) },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            actionSheetTarget = null
                            onOpenEditor(target.id)
                        }
                        .testTag("countdown_action_edit_${target.id}")
                )
                ListItem(
                    headlineContent = {
                        Text(
                            "删除（移入回收站）",
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Medium
                        )
                    },
                    supportingContent = {
                        Text("可在「任务 → 回收站」中随时恢复")
                    },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            actionSheetTarget = null
                            vm.trashCountdownWithUndo(target.id)
                        }
                        .testTag("countdown_action_delete_${target.id}")
                )
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    blueprintTarget?.let { target ->
        GoalBlueprintSheet(
            countdown = target,
            today = today,
            onCreateBlueprintTasks = { chosenSteps, linkTag, pinAsTraction ->
                scope.launch {
                    val cleanLinkTag = linkTag.trim().trimStart('#').trim()
                    val now = System.currentTimeMillis()
                    val entities = chosenSteps.map { step ->
                        TaskEntity(
                            title = step.title,
                            content = "来自倒计时「${target.name}」的${step.phaseLabel}里程碑",
                            dueAt = step.dueDate.toMillisAt(9, 0),
                            isAllDay = true,
                            priority = step.priority,
                            quadrant = com.example.data.local.TaskQuadrant.fromPriority(step.priority),
                            tagsCsv = cleanLinkTag,
                            createdAt = now,
                            updatedAt = now
                        )
                    }
                    val createdIds = vm.repo.batchCreateTasks(
                        tasks = entities,
                        defaultReminderOffsetMinutes = prefs.defaultReminderOffsetMinutes.takeIf { it >= 0 }
                    )
                    val estEntries = buildMap<Long, Int> {
                        createdIds.forEachIndexed { idx, createdId ->
                            val est = chosenSteps.getOrNull(idx)?.estimatedPomodoros ?: 0
                            if (createdId > 0L && est > 0) {
                                put(createdId, est)
                            }
                        }
                    }
                    if (estEntries.isNotEmpty()) {
                        vm.prefs.setTaskEstimatedPomodorosBatch(estEntries)
                    }
                    if (pinAsTraction) {
                        vm.prefs.setPinnedGoalCountdown(target.id, cleanLinkTag)
                    }
                    vm.showMessage("🗺️ 已生成 ${createdIds.size} 条阶段里程碑任务！")
                }
            },
            onDismiss = { blueprintTarget = null }
        )
    }

    goalTractionConfigTarget?.let { target ->
        var selectedLinkTag by remember(target.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { goalTractionConfigTarget = null },
            title = { Text("设为目标牵引：${target.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "将在任务首页和专注页顶部显示距离此目标的剩余天数，以及本周专注与完成进度。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = selectedLinkTag,
                        onValueChange = { selectedLinkTag = it.take(24) },
                        label = { Text("可选：只统计关联标签 / 关键词") },
                        placeholder = { Text("留空则统计本周全部专注与完成任务") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("countdown_goal_tag_input")
                    )
                    if (tags.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = selectedLinkTag.isBlank(),
                                onClick = { selectedLinkTag = "" },
                                label = { Text("全部") }
                            )
                            tags.take(10).forEach { tag ->
                                FilterChip(
                                    selected = selectedLinkTag == tag.name,
                                    onClick = { selectedLinkTag = tag.name },
                                    label = { Text("#${tag.name}") }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val tag = selectedLinkTag.trim().trimStart('#').trim()
                        goalTractionConfigTarget = null
                        scope.launch {
                            vm.prefs.setPinnedGoalCountdown(target.id, tag)
                            vm.showMessage("已将「${target.name}」设为首页目标牵引 🎯")
                        }
                    },
                    modifier = Modifier.testTag("countdown_goal_confirm_button")
                ) {
                    Text("确认牵引")
                }
            },
            dismissButton = {
                TextButton(onClick = { goalTractionConfigTarget = null }) {
                    Text("取消")
                }
            }
        )
    }
}

/**
 * Elevated 9 visual styles (F-19):
 * 0 色卡 / 1 日历 / 2 渐变 / 3 极简 / 4 进度环 / 5 进度条 / 6 深色 / 7 柔和 / 8 复古
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CountdownStyledCard(
    item: CountdownEntity,
    info: CountdownDisplayInfo,
    isGoalTraction: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val accent = Color(item.colorArgb)
    val daysNum = when {
        info.daysRemaining == 0 -> "今天"
        info.daysRemaining > 0 -> "${info.daysRemaining}"
        else -> "${-info.daysRemaining}"
    }
    val daysUnit = when {
        info.daysRemaining == 0 -> ""
        info.daysRemaining > 0 -> "天后"
        else -> "天前"
    }
    val subMeta = buildList {
        add(info.nextSolarDate.toIsoString())
        info.lunarLabel?.let { add(it) }
        info.milestoneLabel?.let { add(it) }
    }.joinToString(" · ")

    val shape = RoundedCornerShape(22.dp)
    val styleIdx = item.cardStyle.coerceIn(0, 8)
    val isDarkBg = styleIdx == 0 || styleIdx == 2 || styleIdx == 6
    val fg = when {
        isDarkBg -> Color.White
        styleIdx == 8 -> Color(0xFF3E2D1C)
        else -> MaterialTheme.colorScheme.onSurface
    }
    val subFg = when {
        isDarkBg -> Color.White.copy(alpha = 0.80f)
        styleIdx == 8 -> Color(0xFF7B6244)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val atmosphere = com.example.ui.theme.LocalShichengAtmosphere.current
    val cardModifier = modifier
        .fillMaxWidth()
        .pressScale()
        .clip(shape)
        .let { m ->
            when (styleIdx) {
                0 -> m.background(Brush.linearGradient(listOf(accent, accent.copy(alpha = 0.84f)))) // 色卡
                2 -> m.background(Brush.linearGradient(listOf(accent, Color(0xFF1D2B53), Color(0xFF0E1529)))) // 渐变
                6 -> m.background(Brush.linearGradient(listOf(Color(0xFF172033), Color(0xFF0C101B)))) // 深色
                7 -> m.background(accent.copy(alpha = 0.16f)) // 柔和
                8 -> m.background(Brush.linearGradient(listOf(Color(0xFFF8F2E6), Color(0xFFEFE4CF)))) // 复古
                3 -> m.background(atmosphere.cardSurface) // 极简
                else -> m.background(
                    Brush.horizontalGradient(
                        listOf(
                            accent.copy(alpha = if (atmosphere.isDark) 0.16f else 0.09f),
                            atmosphere.cardSurface
                        )
                    )
                )
            }
        }
        .let { m ->
            if (item.isPinned) {
                // Soft golden luminous top-left wash distinguishing pinned cards with zero borders
                m.background(
                    Brush.linearGradient(
                        listOf(
                            (if (isDarkBg) Color(0xFFFCD34D) else BrandAmber).copy(alpha = if (isDarkBg) 0.22f else 0.16f),
                            Color.Transparent
                        )
                    )
                )
            } else m
        }
        .combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick
        )
        .testTag("countdown_card_${item.id}")

    Box(modifier = cardModifier) {
        if (isDarkBg) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = if (styleIdx == 6) 0.10f else 0.18f), Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.18f),
                        radius = size.maxDimension * 0.45f
                    ),
                    radius = size.maxDimension * 0.45f,
                    center = Offset(size.width * 0.88f, size.height * 0.18f)
                )
            }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            if (styleIdx == 1) {
                Row(
                    modifier = Modifier.fillMaxWidth().background(accent).padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${info.nextSolarDate.year}年${info.nextSolarDate.month}月",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(2) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.85f))
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isDarkBg) Color.White.copy(alpha = 0.16f) else accent.copy(alpha = 0.13f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(item.icon, style = MaterialTheme.typography.headlineSmall)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(item.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = fg)
                        if (item.isPinned) {
                            Surface(
                                shape = CircleShape,
                                color = if (isDarkBg) Color(0xFFFCD34D).copy(alpha = 0.30f) else BrandAmber.copy(alpha = 0.20f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        Icons.Default.PushPin,
                                        contentDescription = "已置顶",
                                        tint = if (isDarkBg) Color(0xFFFDE68A) else BrandAmber,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        "置顶",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = if (isDarkBg) Color(0xFFFDE68A) else BrandAmber
                                    )
                                }
                            }
                        }
                        if (isGoalTraction) {
                            Surface(
                                shape = CircleShape,
                                color = if (isDarkBg) Color.White.copy(alpha = 0.22f) else MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "🎯牵引中",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDarkBg) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(subMeta, style = MaterialTheme.typography.labelSmall, color = subFg)
                    if (item.note.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(item.note, style = MaterialTheme.typography.bodySmall, color = subFg, maxLines = 1)
                    }
                    if (styleIdx == 5) {
                        Spacer(Modifier.height(8.dp))
                        val animBar by animateFloatAsState(
                            targetValue = info.annualProgress.coerceIn(0f, 1f),
                            animationSpec = tween(550, easing = FastOutSlowInEasing),
                            label = "cd_bar_${item.id}"
                        )
                        LinearProgressIndicator(
                            progress = { animBar },
                            color = accent,
                            trackColor = accent.copy(alpha = 0.15f),
                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape)
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                if (styleIdx == 4) {
                    AnimatedProgressRing(
                        progress = info.annualProgress,
                        strokeWidth = 5.5.dp,
                        startColor = accent,
                        endColor = accent.copy(alpha = 0.55f),
                        modifier = Modifier.size(62.dp)
                    ) {
                        Text(
                            daysNum,
                            style = MonoNumeralStyle.copy(fontSize = 15.sp, color = fg, fontWeight = FontWeight.Bold)
                        )
                    }
                } else {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            daysNum,
                            style = MonoNumeralStyle.copy(
                                fontSize = 26.sp,
                                lineHeight = 30.sp,
                                color = if (isDarkBg) Color.White else accent,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        if (daysUnit.isNotEmpty()) {
                            Text(daysUnit, style = MaterialTheme.typography.labelSmall, color = subFg)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CountdownEditorScreen(
    vm: ShichengViewModel,
    countdownId: Long?,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val today by vm.currentDate.collectAsStateWithLifecycle()
    var loaded by remember(countdownId) { mutableStateOf(countdownId == null) }
    var existing by remember(countdownId) { mutableStateOf<CountdownEntity?>(null) }

    var name by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf("📅") }
    var targetDate by remember { mutableStateOf(today.plusDays(30)) }
    var isLunar by remember { mutableStateOf(false) }
    var lunarMonth by remember { mutableIntStateOf(1) }
    var lunarDay by remember { mutableIntStateOf(1) }
    var repeatYearly by remember { mutableStateOf(true) }
    var reminderDays by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var milestoneMode by remember { mutableIntStateOf(CountdownMilestoneMode.NONE) }
    var useCustomMilestone by remember { mutableStateOf(false) }
    var customMilestoneText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var cardStyle by remember { mutableIntStateOf(0) }
    var colorArgb by remember { mutableLongStateOf(PresetCountdownColors.first()) }
    var showDateWheel by remember { mutableStateOf(false) }

    LaunchedEffect(countdownId) {
        if (countdownId != null) {
            val c = vm.repo.getCountdownById(countdownId)
            if (c == null || c.purgedAt != null) {
                vm.showMessage("该倒计时已不存在")
                onBack()
                return@LaunchedEffect
            }
            existing = c
            name = c.name
            icon = c.icon
            targetDate = DateYmd.parse(c.targetDateIso) ?: today
            isLunar = c.isLunar
            lunarMonth = c.lunarMonth
            lunarDay = c.lunarDay
            repeatYearly = c.repeatYearly
            reminderDays = CountdownEngine.parseReminderDays(c)
            milestoneMode = CountdownEngine.resolvedMilestoneMode(c)
            if (c.customMilestoneCount != null) {
                val evalNow = CountdownEngine.evaluate(c, today)
                useCustomMilestone = true
                customMilestoneText = (evalNow.milestoneCount ?: c.customMilestoneCount).toString()
            } else {
                useCustomMilestone = false
                customMilestoneText = ""
            }
            note = c.note
            cardStyle = c.cardStyle
            colorArgb = c.colorArgb
            loaded = true
        }
    }

    val minMilestoneCount = if (milestoneMode == CountdownMilestoneMode.ANNIVERSARY) 1 else 0
    val preserveSingleLunarAnchor = existing != null &&
        existing!!.isLunar &&
        !existing!!.repeatYearly &&
        lunarMonth == existing!!.lunarMonth &&
        lunarDay == existing!!.lunarDay
    val baseDraft = remember(targetDate, isLunar, lunarMonth, lunarDay, repeatYearly, milestoneMode, preserveSingleLunarAnchor) {
        CountdownEntity(
            name = "preview",
            targetDateIso = if (isLunar && !repeatYearly && !preserveSingleLunarAnchor) "" else targetDate.toIsoString(),
            isLunar = isLunar,
            lunarMonth = lunarMonth,
            lunarDay = lunarDay,
            repeatYearly = repeatYearly,
            showAge = milestoneMode != CountdownMilestoneMode.NONE,
            milestoneMode = milestoneMode
        )
    }
    val baseEval = remember(baseDraft, today) { CountdownEngine.evaluate(baseDraft, today) }
    val autoCount = remember(baseDraft, baseEval) {
        CountdownEngine.computeAutoMilestoneCount(baseDraft, baseEval.nextSolarDate, baseEval.occurrenceYear)
    }
    val autoUsable = !isLunar && repeatYearly && autoCount != null && autoCount >= minMilestoneCount

    val resolvedCustomPair: Pair<Int?, Int?> = remember(
        milestoneMode, useCustomMilestone, customMilestoneText, autoUsable, minMilestoneCount, baseEval.occurrenceYear
    ) {
        if (milestoneMode == CountdownMilestoneMode.NONE) {
            null to null
        } else if (useCustomMilestone) {
            val parsed = customMilestoneText.toIntOrNull()?.coerceIn(minMilestoneCount, 999)
            if (parsed != null) parsed to baseEval.occurrenceYear else null to null
        } else if (autoUsable) {
            null to null
        } else {
            minMilestoneCount to baseEval.occurrenceYear
        }
    }

    val previewInfo = remember(baseDraft, resolvedCustomPair, today) {
        CountdownEngine.evaluate(
            baseDraft.copy(
                customMilestoneCount = resolvedCustomPair.first,
                customMilestoneAnchorYear = resolvedCustomPair.second
            ),
            today
        )
    }
    val displayedMilestoneCount = previewInfo.milestoneCount ?: minMilestoneCount

    var initialFingerprint by remember(countdownId) { mutableStateOf<String?>(null) }
    val currentFingerprint = remember(
        name, icon, targetDate, isLunar, lunarMonth, lunarDay, repeatYearly,
        reminderDays, milestoneMode, useCustomMilestone, customMilestoneText,
        note, cardStyle, colorArgb
    ) {
        listOf(
            name.trim(), icon, targetDate.toIsoString(), isLunar, lunarMonth, lunarDay,
            repeatYearly, CountdownEngine.encodeReminderDays(reminderDays), milestoneMode, useCustomMilestone, customMilestoneText,
            note.trim(), cardStyle, colorArgb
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
    var isSaving by remember(countdownId) { mutableStateOf(false) }

    UnsavedChangesGuard(
        hasUnsavedChanges = hasUnsavedChanges,
        showDialog = showDiscardDialog,
        onShowDialog = { showDiscardDialog = true },
        onDismissDialog = { showDiscardDialog = false },
        onConfirmDiscard = onBack
    )

    if (showPermanentDeleteConfirm && countdownId != null) {
        ConfirmDialog(
            title = "彻底删除倒计时",
            message = "彻底删除后无法从回收站恢复该倒计时，是否继续？",
            confirmText = "彻底删除",
            isDestructive = true,
            onDismiss = { showPermanentDeleteConfirm = false },
            onConfirm = {
                showPermanentDeleteConfirm = false
                vm.deleteCountdownPermanently(countdownId)
                onBack()
            }
        )
    }

    var showDateSheet by remember { mutableStateOf(false) }
    var showReminderSheet by remember { mutableStateOf(false) }
    var showMilestoneSheet by remember { mutableStateOf(false) }
    var showAppearanceSheet by remember { mutableStateOf(false) }

    val previewEntity = remember(
        countdownId, name, icon, targetDate, previewInfo.nextSolarDate, isLunar, lunarMonth, lunarDay, repeatYearly,
        milestoneMode, resolvedCustomPair, note, cardStyle, colorArgb
    ) {
        CountdownEntity(
            id = countdownId ?: 0L,
            name = name.trim().ifEmpty { "重要纪念日" },
            icon = icon,
            targetDateIso = if (isLunar && !repeatYearly) previewInfo.nextSolarDate.toIsoString() else targetDate.toIsoString(),
            isLunar = isLunar,
            lunarMonth = lunarMonth,
            lunarDay = lunarDay,
            repeatYearly = repeatYearly,
            showAge = milestoneMode != CountdownMilestoneMode.NONE,
            milestoneMode = milestoneMode,
            customMilestoneCount = resolvedCustomPair.first,
            customMilestoneAnchorYear = resolvedCustomPair.second,
            note = note.trim(),
            cardStyle = cardStyle,
            colorArgb = colorArgb
        )
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text(if (countdownId == null) "新建倒计时" else "编辑倒计时", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = { if (hasUnsavedChanges) showDiscardDialog = true else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (countdownId != null && !isTrashed) {
                        IconButton(
                            enabled = loaded && !isSaving,
                            onClick = {
                                if (isSaving) return@IconButton
                                vm.trashCountdownWithUndo(countdownId)
                                onBack()
                            },
                            modifier = Modifier.testTag("countdown_editor_trash_button")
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
                            if (countdownId != null && existing == null) return@Button
                            val clean = name.trim()
                            if (clean.isEmpty()) {
                                vm.showMessage("请输入名称")
                                return@Button
                            }
                            if (milestoneMode != CountdownMilestoneMode.NONE && useCustomMilestone) {
                                val parsed = customMilestoneText.toIntOrNull()
                                if (parsed == null || parsed < minMilestoneCount) {
                                    val unitHint = if (milestoneMode == CountdownMilestoneMode.ANNIVERSARY) "至少为 1 的周年数" else "不小于 0 的年龄"
                                    vm.showMessage("请输入$unitHint")
                                    return@Button
                                }
                            }
                            isSaving = true
                            scope.launch {
                                try {
                                    val resolvedTargetDateIso = if (isLunar && !repeatYearly) {
                                        previewInfo.nextSolarDate.toIsoString()
                                    } else {
                                        targetDate.toIsoString()
                                    }
                                    val base = existing ?: CountdownEntity(name = clean, targetDateIso = resolvedTargetDateIso)
                                    vm.repo.saveCountdown(
                                        base.copy(
                                            name = clean,
                                            icon = icon,
                                            targetDateIso = resolvedTargetDateIso,
                                            isLunar = isLunar,
                                            lunarMonth = lunarMonth,
                                            lunarDay = lunarDay,
                                            repeatYearly = repeatYearly,
                                            remindAt9Am = reminderDays.isNotEmpty(),
                                            reminderDaysBeforeCsv = CountdownEngine.encodeReminderDays(reminderDays),
                                            showAge = milestoneMode != CountdownMilestoneMode.NONE,
                                            milestoneMode = milestoneMode,
                                            customMilestoneCount = resolvedCustomPair.first,
                                            customMilestoneAnchorYear = resolvedCustomPair.second,
                                            note = note.trim(),
                                            cardStyle = cardStyle,
                                            colorArgb = colorArgb
                                        )
                                    )
                                    vm.showMessage("倒计时已保存")
                                    onBack()
                                } catch (t: Throwable) {
                                    isSaving = false
                                    vm.showMessage("保存失败：${t.message ?: "请重试"}")
                                }
                            }
                        },
                        modifier = Modifier.testTag("countdown_save_button")
                    ) { Text("保存") }
                }
            )
        }
    ) { innerPadding ->
        if (!loaded) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        val dateChipLabel = if (isLunar) {
            "农历 ${LunarCalendar.monthNameCn(lunarMonth)}${LunarCalendar.dayNameCn(lunarDay)}"
        } else {
            targetDate.toIsoString()
        }
        val reminderChipLabel = if (reminderDays.isEmpty()) "提醒" else "提醒 · ${reminderDays.size}项"
        val milestoneChipLabel = when (milestoneMode) {
            CountdownMilestoneMode.ANNIVERSARY -> previewInfo.milestoneLabel ?: "显示周年"
            CountdownMilestoneMode.AGE -> previewInfo.milestoneLabel ?: "显示年龄"
            else -> "周年/年龄"
        }
        val styleChipLabel = CountdownEngine.CARD_STYLES.getOrElse(cardStyle) { "样式" }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (isTrashed && countdownId != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth().testTag("countdown_editor_trash_banner")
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
                            "该倒计时位于回收站中，请先恢复后再编辑",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                vm.restoreCountdown(countdownId)
                                onBack()
                            },
                            modifier = Modifier.testTag("countdown_editor_restore_button")
                        ) { Text("恢复") }
                        TextButton(
                            onClick = { showPermanentDeleteConfirm = true },
                            modifier = Modifier.testTag("countdown_editor_purge_button")
                        ) { Text("彻底删除", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    enabled = !isTrashed,
                    onClick = { showAppearanceSheet = true },
                    shape = RoundedCornerShape(16.dp),
                    color = Color(colorArgb).copy(alpha = 0.16f),
                    modifier = Modifier.size(54.dp).testTag("countdown_identity_badge")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(icon, fontSize = 24.sp)
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (!isTrashed) name = it },
                    readOnly = isTrashed,
                    label = { Text("名称") },
                    placeholder = { Text("如：妈妈生日 / 结婚纪念日 / 考研初试") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("countdown_name_input")
                )
            }

            CountdownStyledCard(
                item = previewEntity,
                info = previewInfo,
                onClick = { if (!isTrashed) showAppearanceSheet = true },
                modifier = Modifier.testTag("countdown_live_preview_card")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CountdownQuickActionPill(
                    icon = Icons.Default.CalendarMonth,
                    label = dateChipLabel,
                    active = true,
                    enabled = !isTrashed,
                    onClick = { showDateSheet = true },
                    testTag = "countdown_quick_date"
                )
                CountdownQuickActionPill(
                    icon = Icons.Default.Repeat,
                    label = if (repeatYearly) "每年重复" else "单次",
                    active = repeatYearly,
                    enabled = !isTrashed,
                    onClick = { repeatYearly = !repeatYearly },
                    testTag = "countdown_quick_repeat"
                )
                CountdownQuickActionPill(
                    icon = Icons.Default.NotificationsActive,
                    label = reminderChipLabel,
                    active = reminderDays.isNotEmpty(),
                    enabled = !isTrashed,
                    onClick = { showReminderSheet = true },
                    testTag = "countdown_quick_reminder"
                )
                CountdownQuickActionPill(
                    icon = Icons.Default.Cake,
                    label = milestoneChipLabel,
                    active = milestoneMode != CountdownMilestoneMode.NONE,
                    enabled = !isTrashed,
                    onClick = { showMilestoneSheet = true },
                    testTag = "countdown_quick_milestone"
                )
                CountdownQuickActionPill(
                    icon = Icons.Default.Palette,
                    label = styleChipLabel,
                    active = true,
                    accentColor = Color(colorArgb),
                    enabled = !isTrashed,
                    onClick = { showAppearanceSheet = true },
                    testTag = "countdown_quick_appearance"
                )
            }

            OutlinedTextField(
                value = note,
                onValueChange = { if (!isTrashed) note = it },
                readOnly = isTrashed,
                label = { Text("备注（可选）") },
                placeholder = { Text("记录礼物想法、备考计划或祝福语…") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth().testTag("countdown_note_input")
            )
        }
    }

    if (showDateSheet) {
        ModalBottomSheet(onDismissRequest = { showDateSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("目标日期与历法", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("使用农历日期", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Switch(checked = isLunar, onCheckedChange = { isLunar = it })
                }
                if (isLunar) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StepperPill(
                            label = "农历月",
                            display = LunarCalendar.monthNameCn(lunarMonth),
                            onMinus = { lunarMonth = if (lunarMonth <= 1) 12 else lunarMonth - 1 },
                            onPlus = { lunarMonth = if (lunarMonth >= 12) 1 else lunarMonth + 1 },
                            modifier = Modifier.weight(1f)
                        )
                        StepperPill(
                            label = "农历日",
                            display = LunarCalendar.dayNameCn(lunarDay),
                            onMinus = { lunarDay = if (lunarDay <= 1) 30 else lunarDay - 1 },
                            onPlus = { lunarDay = if (lunarDay >= 30) 1 else lunarDay + 1 },
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Surface(
                        onClick = { showDateWheel = true },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth().testTag("countdown_date_picker_row")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("目标公历日期", style = MaterialTheme.typography.labelLarge)
                            Text(targetDate.toIsoString(), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("每年重复", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = repeatYearly, onCheckedChange = { repeatYearly = it })
                }
            }
        }
    }

    if (showReminderSheet) {
        ModalBottomSheet(onDismissRequest = { showReminderSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("09:00 提醒节点", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (reminderDays.isEmpty()) "未开启" else "已选 ${reminderDays.size} 项",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (reminderDays.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CountdownEngine.REMINDER_DAY_OPTIONS.forEach { (daysBefore, label) ->
                        val selected = daysBefore in reminderDays
                        FilterChip(
                            selected = selected,
                            onClick = {
                                reminderDays = if (selected) reminderDays - daysBefore else reminderDays + daysBefore
                            },
                            label = { Text(label, maxLines = 1) },
                            border = null,
                            colors = shichengTonalFilterChipColors(),
                            modifier = Modifier.testTag("countdown_remind_day_$daysBefore")
                        )
                    }
                }
            }
        }
    }

    if (showMilestoneSheet) {
        ModalBottomSheet(onDismissRequest = { showMilestoneSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("周年 / 年龄显示", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (milestoneMode != CountdownMilestoneMode.NONE && useCustomMilestone && autoUsable) {
                        TextButton(
                            onClick = {
                                useCustomMilestone = false
                                customMilestoneText = ""
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(32.dp).testTag("countdown_milestone_reset_auto")
                        ) {
                            Text("恢复自动计算", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val modes = listOf(
                        Triple(CountdownMilestoneMode.NONE, "不显示", "countdown_milestone_none"),
                        Triple(CountdownMilestoneMode.ANNIVERSARY, "显示周年", "countdown_milestone_anniversary"),
                        Triple(CountdownMilestoneMode.AGE, "显示年龄", "countdown_milestone_age")
                    )
                    modes.forEach { (modeValue, label, tag) ->
                        FilterChip(
                            selected = milestoneMode == modeValue,
                            onClick = {
                                milestoneMode = modeValue
                                if (modeValue == CountdownMilestoneMode.ANNIVERSARY && useCustomMilestone && customMilestoneText == "0") {
                                    customMilestoneText = "1"
                                }
                            },
                            label = {
                                Text(
                                    text = label,
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center
                                )
                            },
                            border = null,
                            colors = shichengTonalFilterChipColors(),
                            modifier = Modifier.weight(1f).testTag(tag)
                        )
                    }
                }
                if (milestoneMode != CountdownMilestoneMode.NONE) {
                    val isAnniversary = milestoneMode == CountdownMilestoneMode.ANNIVERSARY
                    val unitLabel = if (isAnniversary) "周年" else "岁"
                    val heading = if (isAnniversary) "即将到来的最近一次是第几周年" else "即将到来的最近一次是多少岁"
                    val fieldText = if (useCustomMilestone) customMilestoneText else displayedMilestoneCount.toString()

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = heading,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilledTonalIconButton(
                                onClick = {
                                    val nextVal = (displayedMilestoneCount - 1).coerceAtLeast(minMilestoneCount)
                                    useCustomMilestone = true
                                    customMilestoneText = nextVal.toString()
                                },
                                enabled = displayedMilestoneCount > minMilestoneCount,
                                modifier = Modifier.testTag("countdown_milestone_minus")
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "减少")
                            }

                            OutlinedTextField(
                                value = fieldText,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }.take(3)
                                    useCustomMilestone = true
                                    customMilestoneText = digits
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                textStyle = MonoNumeralStyle.copy(
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                prefix = if (isAnniversary) ({ Text("第", style = MaterialTheme.typography.bodyMedium) }) else null,
                                suffix = { Text(unitLabel, style = MaterialTheme.typography.bodyMedium) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("countdown_milestone_count_input")
                            )

                            FilledTonalIconButton(
                                onClick = {
                                    val nextVal = (displayedMilestoneCount + 1).coerceAtMost(999)
                                    useCustomMilestone = true
                                    customMilestoneText = nextVal.toString()
                                },
                                modifier = Modifier.testTag("countdown_milestone_plus")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "增加")
                            }
                        }

                        val previewBadge = previewInfo.milestoneLabel ?: "待输入有效数值"
                        val dateSummary = listOfNotNull(
                            previewInfo.nextSolarDate.toIsoString(),
                            previewInfo.lunarLabel
                        ).joinToString(" · ")
                        val repeatHint = if (repeatYearly) " · 之后每年自动 +1" else ""

                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "最近一次（$dateSummary）将显示：$previewBadge$repeatHint",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAppearanceSheet) {
        ModalBottomSheet(onDismissRequest = { showAppearanceSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("外观样式、图标与主题色", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("图标", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CountdownEngine.PRESET_ICONS.forEach { ic ->
                        FilterChip(
                            selected = icon == ic,
                            onClick = { icon = ic },
                            label = { Text(ic) },
                            border = null,
                            colors = shichengTonalFilterChipColors()
                        )
                    }
                }
                Text("卡片样式（9 种）", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CountdownEngine.CARD_STYLES.forEachIndexed { idx, label ->
                        FilterChip(
                            selected = cardStyle == idx,
                            onClick = { cardStyle = idx },
                            label = { Text(label) },
                            border = null,
                            colors = shichengTonalFilterChipColors()
                        )
                    }
                }
                Text("主题色", style = MaterialTheme.typography.labelLarge)
                ColorDotPickerRow(colors = PresetCountdownColors, selectedColor = colorArgb, onSelect = { c -> c?.let { colorArgb = it } })
            }
        }
    }

    if (showDateWheel) {
        WheelDateTimePickerDialog(
            title = "选择目标日期",
            initialMillis = targetDate.toStartOfDayMillis(),
            isAllDay = true,
            onDismiss = { showDateWheel = false },
            onConfirm = { ms, _ ->
                targetDate = DateTimeUtil.fromMillis(ms)
                showDateWheel = false
            }
        )
    }
}

@Composable
private fun CountdownQuickActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String,
    accentColor: Color? = null,
    enabled: Boolean = true
) {
    val activeTint = accentColor ?: MaterialTheme.colorScheme.primary
    Surface(
        enabled = enabled,
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (active) activeTint.copy(alpha = if (enabled) 0.14f else 0.08f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .heightIn(min = 38.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) activeTint else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                color = if (active) activeTint else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
