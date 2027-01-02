package com.example.ui.settings

import android.Manifest
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Reorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.DateTimeUtil
import com.example.core.TimeHm
import com.example.data.local.SettingsSectionId
import com.example.system.IcsImportSummary
import com.example.ui.ShichengViewModel
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.EditorialSurfaceCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.TintedIconBadge
import com.example.ui.components.WheelTimePickerDialog
import com.example.ui.components.pressScale
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    vm: ShichengViewModel,
    isActiveTab: Boolean = true,
    onOpenNotifications: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenTemplates: () -> Unit,
    onOpenWhitelist: () -> Unit,
    onOpenChangelog: () -> Unit,
    onReplayOnboarding: () -> Unit,
    onLaunchGuideEntry: (com.example.core.UsageGuideEntry) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val prefs by vm.appPrefs.collectAsStateWithLifecycle()
    val perms by vm.permissions.collectAsStateWithLifecycle()
    val pendingSection by vm.pendingSettingsSection.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    var showLayoutCustomizeSheet by remember { mutableStateOf(false) }
    var showBackupRestoreDialog by remember { mutableStateOf(false) }
    var showPurgeRetentionSheet by remember { mutableStateOf(false) }
    var showCrashDialog by remember { mutableStateOf(false) }
    var showOriginOsDialog by remember { mutableStateOf(false) }
    var showDigestTimeDialog by remember { mutableStateOf(false) }
    var pendingJsonImportUri by remember { mutableStateOf<Uri?>(null) }
    var icsImportSummary by remember { mutableStateOf<IcsImportSummary?>(null) }
    var isSearchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val searchFocusRequester = remember { FocusRequester() }

    // Temporary in-session expand/collapse overrides; unset keys follow prefs.settingsExpandedSections
    val sessionExpandOverrides = remember { mutableStateMapOf<SettingsSectionId, Boolean>() }

    BackHandler(enabled = isActiveTab && isSearchOpen) {
        isSearchOpen = false
        searchQuery = ""
    }

    LaunchedEffect(isSearchOpen) {
        if (isSearchOpen) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    val visibleSections = remember(prefs.settingsSectionOrder, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            prefs.settingsSectionOrder
        } else {
            prefs.settingsSectionOrder.filter { id ->
                val meta = settingsSectionMeta(id)
                meta.title.lowercase().contains(q) ||
                    meta.groupHint.lowercase().contains(q) ||
                    meta.searchKeywords.lowercase().contains(q)
            }
        }
    }

    val allCurrentlyExpanded by remember(prefs.settingsSectionOrder, prefs.settingsExpandedSections) {
        derivedStateOf {
            prefs.settingsSectionOrder.isNotEmpty() && prefs.settingsSectionOrder.all { id ->
                sessionExpandOverrides[id] ?: (id in prefs.settingsExpandedSections)
            }
        }
    }

    LaunchedEffect(pendingSection, prefs.settingsSectionOrder) {
        val target = pendingSection ?: return@LaunchedEffect
        isSearchOpen = false
        searchQuery = ""
        sessionExpandOverrides[target] = true
        val idx = prefs.settingsSectionOrder.indexOf(target)
        if (idx >= 0) {
            runCatching { listState.animateScrollToItem(idx) }
        }
        vm.consumePendingSettingsSection()
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            vm.backupManager.exportJsonToUri(uri)
                .onSuccess { c -> vm.showMessage("已导出 JSON 备份（约 $c 条数据）") }
                .onFailure { vm.showMessage("导出失败：${it.message}") }
        }
    }
    val importJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingJsonImportUri = uri
    }
    val exportIcsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/calendar")) { uri ->
        if (uri != null) scope.launch {
            vm.backupManager.exportIcsToUri(uri)
                .onSuccess { c -> vm.showMessage("已导出 $c 条日程为 ICS") }
                .onFailure { vm.showMessage("导出失败：${it.message}") }
        }
    }
    val importIcsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            vm.backupManager.importIcsFromUri(uri)
                .onSuccess { summary -> icsImportSummary = summary }
                .onFailure { vm.showMessage("ICS 导入失败：${it.message}") }
        }
    }
    val exportCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch {
            vm.backupManager.exportCsvToUri(uri)
                .onSuccess { c -> vm.showMessage("已导出 $c 条任务为 CSV") }
                .onFailure { vm.showMessage("导出失败：${it.message}") }
        }
    }
    val calPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        vm.refreshPermissions()
        val readOk = res[Manifest.permission.READ_CALENDAR] == true
        if (readOk) {
            scope.launch {
                vm.systemCalendarSync.syncNow()
                    .onSuccess { r ->
                        val msg = buildString {
                            append("已同步 ${r.importedOrUpdated} 条系统日程")
                            if (r.removedFromRemote > 0) append("，移入回收站 ${r.removedFromRemote} 条已删日程")
                            if (r.writtenBack > 0) append("，回写 ${r.writtenBack} 条")
                            if (!r.writeBackError.isNullOrBlank()) append("（回写跳过：${r.writeBackError}）")
                        }
                        vm.showMessage(msg)
                    }
                    .onFailure { vm.showMessage(it.message ?: "同步失败") }
            }
        } else {
            vm.showMessage("未授予日历权限，无法同步系统日历")
        }
    }

    val callbacks = SettingsCallbacks(
        onPickDigestTime = { showDigestTimeDialog = true },
        onOpenWhitelist = onOpenWhitelist,
        onOpenTemplates = onOpenTemplates,
        onOpenRestoreDialog = { showBackupRestoreDialog = true },
        onOpenPurgeRetentionSheet = { showPurgeRetentionSheet = true },
        onExportJson = { exportJsonLauncher.launch("shicheng-backup-${DateTimeUtil.formatDateFileStamp()}.json") },
        onImportJson = { importJsonLauncher.launch(arrayOf("application/json", "*/*")) },
        onExportIcs = { exportIcsLauncher.launch("shicheng-calendar-${DateTimeUtil.formatDateFileStamp()}.ics") },
        onImportIcs = { importIcsLauncher.launch(arrayOf("text/calendar", "*/*")) },
        onExportCsv = { exportCsvLauncher.launch("shicheng-tasks-${DateTimeUtil.formatDateFileStamp()}.csv") },
        onSyncSystemCalendar = {
            calPermLauncher.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
        },
        onOpenNotifications = onOpenNotifications,
        onOpenStats = onOpenStats,
        onOpenChangelog = onOpenChangelog,
        onReplayOnboarding = onReplayOnboarding,
        onOpenOriginOsGuide = { showOriginOsDialog = true },
        onOpenCrashReports = { showCrashDialog = true },
        onLaunchGuideEntry = onLaunchGuideEntry
    )

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (isSearchOpen) {
                TopAppBar(
                    expandedHeight = 52.dp,
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                isSearchOpen = false
                                searchQuery = ""
                            },
                            modifier = Modifier.testTag("settings_search_close")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "关闭设置搜索")
                        }
                    },
                    title = {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 12.dp)
                                .height(38.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Default.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            "搜索设置项（如：番茄、农历、备份、主题）",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    BasicTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(searchFocusRequester)
                                            .testTag("settings_search_input")
                                    )
                                }
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { searchQuery = "" }
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "清除关键词",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                )
            } else {
                TopAppBar(
                    expandedHeight = 52.dp,
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = { Text("设置", fontWeight = FontWeight.Bold) },
                    actions = {
                        IconButton(
                            onClick = { isSearchOpen = true },
                            modifier = Modifier.testTag("settings_search_button")
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "搜索设置")
                        }
                        IconButton(
                            onClick = {
                                val expandAll = !allCurrentlyExpanded
                                prefs.settingsSectionOrder.forEach { id ->
                                    sessionExpandOverrides[id] = expandAll
                                }
                            },
                            modifier = Modifier.testTag("settings_expand_all_toggle")
                        ) {
                            Icon(
                                imageVector = if (allCurrentlyExpanded) Icons.Default.UnfoldLess else Icons.Default.UnfoldMore,
                                contentDescription = if (allCurrentlyExpanded) "全部收起" else "全部展开"
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .heightIn(min = 34.dp)
                                .pressScale()
                                .clip(CircleShape)
                                .clickable { showLayoutCustomizeSheet = true }
                                .testTag("settings_customize_layout_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Reorder,
                                    contentDescription = "排序与默认展开设置",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "排序",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        if (visibleSections.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                EmptyStateView(
                    icon = Icons.Default.Search,
                    title = "未找到相关设置项",
                    subtitle = ""
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .testTag("settings_sections_list"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(visibleSections, key = { it.name }) { sectionId ->
                    val meta = remember(sectionId) { settingsSectionMeta(sectionId) }
                    val isPinnedExpanded = sectionId in prefs.settingsExpandedSections
                    val isSearching = searchQuery.isNotBlank()
                    val isExpanded = if (isSearching) true else (sessionExpandOverrides[sectionId] ?: isPinnedExpanded)

                    CollapsibleSettingsCard(
                        meta = meta,
                        isExpanded = isExpanded,
                        isPinnedExpanded = isPinnedExpanded,
                        onToggleExpand = {
                            if (!isSearching) {
                                sessionExpandOverrides[sectionId] = !isExpanded
                            }
                        },
                        modifier = Modifier.animateItem()
                    ) {
                        SettingsSectionBody(
                            sectionId = sectionId,
                            vm = vm,
                            prefs = prefs,
                            perms = perms,
                            callbacks = callbacks
                        )
                    }
                }
            }
        }
    }

    if (showLayoutCustomizeSheet) {
        SettingsLayoutCustomizeSheet(
            order = prefs.settingsSectionOrder,
            expandedSections = prefs.settingsExpandedSections,
            onOrderChange = { newOrder ->
                scope.launch { vm.prefs.setSettingsSectionOrder(newOrder) }
            },
            onExpandedChange = { newExpanded ->
                // Clear temporary overrides for sections whose pinned state changed so live UI updates immediately
                SettingsSectionId.defaultOrder.forEach { id ->
                    val oldPinned = id in prefs.settingsExpandedSections
                    val newPinned = id in newExpanded
                    if (oldPinned != newPinned) {
                        sessionExpandOverrides.remove(id)
                    }
                }
                scope.launch { vm.prefs.setSettingsExpandedSections(newExpanded) }
            },
            onResetDefault = {
                sessionExpandOverrides.clear()
                scope.launch {
                    vm.prefs.resetSettingsLayout()
                    vm.showMessage("已恢复默认版块顺序与收起状态")
                }
            },
            onDismiss = { showLayoutCustomizeSheet = false }
        )
    }

    if (showBackupRestoreDialog) {
        LocalBackupRestoreDialog(vm = vm, onDismiss = { showBackupRestoreDialog = false })
    }
    if (showPurgeRetentionSheet) {
        TrashPurgeRetentionSheet(vm = vm, onDismiss = { showPurgeRetentionSheet = false })
    }
    if (showCrashDialog) {
        CrashReportsDialog(vm = vm, onDismiss = { showCrashDialog = false })
    }
    if (showOriginOsDialog) {
        OriginOsGuideDialog(vm = vm, onDismiss = { showOriginOsDialog = false })
    }
    if (showDigestTimeDialog) {
        WheelTimePickerDialog(
            title = "每日摘要推送时间",
            initialTime = TimeHm.parse(prefs.dailyDigestTimeHm) ?: TimeHm(20, 0),
            onDismiss = { showDigestTimeDialog = false },
            onConfirm = { picked ->
                val formatted = picked.toHmString()
                showDigestTimeDialog = false
                scope.launch {
                    vm.prefs.setDailyDigest(prefs.dailyDigestEnabled, formatted)
                    vm.reminderScheduler.scheduleDebouncedRebuild()
                    vm.showMessage("每日摘要时间已更新为 $formatted")
                }
            }
        )
    }
    pendingJsonImportUri?.let { uri ->
        ConfirmDialog(
            title = "确认导入 JSON 备份",
            message = "导入将覆盖当前本地数据（导入前会自动创建一份快照以便随时恢复）。确定继续？",
            confirmText = "确认覆盖导入",
            isDestructive = true,
            onDismiss = { pendingJsonImportUri = null },
            onConfirm = {
                pendingJsonImportUri = null
                scope.launch {
                    vm.backupManager.importJsonFromUri(uri)
                        .onSuccess { c -> vm.showMessage("导入成功，共恢复约 $c 条核心数据") }
                        .onFailure { vm.showMessage("导入失败：${it.message}") }
                }
            }
        )
    }
    icsImportSummary?.let { summary ->
        IcsImportResultDialog(summary = summary, onDismiss = { icsImportSummary = null })
    }
}

@Composable
private fun CollapsibleSettingsCard(
    meta: SettingsSectionMeta,
    isExpanded: Boolean,
    isPinnedExpanded: Boolean,
    onToggleExpand: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "settings_chevron_${meta.id.name}"
    )

    EditorialSurfaceCard(
        cornerRadius = 18.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_section_card_${meta.id.name.lowercase()}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("settings_section_header_${meta.id.name.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TintedIconBadge(
                    icon = meta.icon,
                    tint = meta.accent,
                    size = 32.dp,
                    iconSize = 17.dp,
                    cornerRadius = 10.dp
                )
                Text(
                    text = meta.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isPinnedExpanded) {
                    Surface(
                        shape = CircleShape,
                        color = meta.accent.copy(alpha = 0.13f)
                    ) {
                        Text(
                            text = "默认展开",
                            style = MaterialTheme.typography.labelSmall,
                            color = meta.accent,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Default.ExpandMore,
                    contentDescription = if (isExpanded) "收起${meta.title}" else "展开${meta.title}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = chevronRotation }
                )
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically(animationSpec = tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
                exit = shrinkVertically(animationSpec = tween(190, easing = FastOutSlowInEasing)) + fadeOut(tween(140))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Spacer(Modifier.height(2.dp))
                    content()
                }
            }
        }
    }
}
