package com.example.ui.settings

import android.content.Intent
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.CrashLogger
import com.example.core.CrashReportSummary
import com.example.core.DateTimeUtil
import com.example.data.repository.HiddenPurgedEntry
import com.example.system.IcsImportSummary
import com.example.system.LocalBackupFileInfo
import com.example.system.OriginOsHelper
import com.example.ui.ShichengViewModel
import com.example.ui.components.ConfirmDialog
import com.example.ui.theme.LocalShichengAtmosphere
import com.example.ui.theme.TonalPillChip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil

/**
 * Confirmed UX improvement: In-app one-tap restore dialog listing all local auto-backups & pre-import/pre-upgrade snapshots.
 */
@Composable
fun LocalBackupRestoreDialog(
    vm: ShichengViewModel,
    onDismiss: () -> Unit
) {
    var backups by remember { mutableStateOf<List<LocalBackupFileInfo>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var confirmTarget by remember { mutableStateOf<LocalBackupFileInfo?>(null) }

    LaunchedEffect(Unit) {
        backups = withContext(Dispatchers.IO) { vm.backupManager.listRestorableBackups() }
        isLoading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("本地备份与快照恢复") },
        text = {
            if (isLoading) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("正在扫描本地备份…", style = MaterialTheme.typography.bodyMedium)
                }
            } else if (backups.isEmpty()) {
                Text("暂无本地自动备份或快照")
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(backups, key = { it.file.absolutePath }) { info ->
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable { confirmTarget = info }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${info.kind} · ${DateTimeUtil.formatFullDateTime(info.timestamp)}", style = MaterialTheme.typography.titleSmall)
                                    Text("包含约 ${info.itemCount} 条主要数据 · v${info.schemaVersion}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(Icons.Default.Restore, contentDescription = "恢复此备份", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { vm.recoverDeletedCompletedRecordsFromBackups() },
                modifier = Modifier.testTag("backup_dialog_recover_rewards_btn")
            ) {
                Text("仅补回已删任务奖励")
            }
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )

    confirmTarget?.let { target ->
        ConfirmDialog(
            title = "确认恢复本地备份",
            message = "将使用「${target.kind}（${DateTimeUtil.formatFullDateTime(target.timestamp)}）」覆盖当前全部数据，恢复前会自动保存一份导入前快照。确定继续？",
            confirmText = "立即恢复",
            isDestructive = true,
            onDismiss = { confirmTarget = null },
            onConfirm = {
                confirmTarget = null
                onDismiss()
                vm.restoreFromLocalBackup(target.file)
            }
        )
    }
}

@Composable
fun CrashReportsDialog(
    vm: ShichengViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var reports by remember { mutableStateOf<List<CrashReportSummary>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var viewingReport by remember { mutableStateOf<CrashReportSummary?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        reports = withContext(Dispatchers.IO) { CrashLogger.listReports(context) }
        isLoading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("崩溃报告（${reports.size}）") },
        text = {
            if (isLoading) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("正在加载崩溃记录…", style = MaterialTheme.typography.bodyMedium)
                }
            } else if (reports.isEmpty()) {
                Text("暂无崩溃记录，运行平稳。")
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(reports, key = { it.fileName }) { rep ->
                        Card(modifier = Modifier.fillMaxWidth().clickable { viewingReport = rep }) {
                            Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(rep.displayName, style = MaterialTheme.typography.bodyMedium)
                                    Text(DateTimeUtil.formatFullDateTime(rep.timestamp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = {
                                    runCatching {
                                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", rep.file)
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(share, "分享崩溃报告"))
                                    }.onFailure { vm.showMessage("分享失败") }
                                }) { Icon(Icons.Default.Share, contentDescription = "分享报告", modifier = Modifier.size(18.dp)) }
                                IconButton(onClick = {
                                    scope.launch {
                                        reports = withContext(Dispatchers.IO) {
                                            CrashLogger.deleteReport(rep.file)
                                            CrashLogger.listReports(context)
                                        }
                                    }
                                }) { Icon(Icons.Default.DeleteOutline, contentDescription = "删除报告", modifier = Modifier.size(18.dp)) }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (reports.isNotEmpty()) {
                TextButton(onClick = { showClearConfirm = true }) { Text("全部清空", color = MaterialTheme.colorScheme.error) }
            }
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )

    viewingReport?.let { rep ->
        var content by remember(rep) { mutableStateOf<String?>(null) }
        LaunchedEffect(rep) {
            content = withContext(Dispatchers.IO) { CrashLogger.readReport(rep.file) }
        }
        AlertDialog(
            onDismissRequest = { viewingReport = null },
            title = { Text(rep.displayName) },
            text = {
                val loaded = content
                if (loaded == null) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("正在读取崩溃日志…", style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    Text(
                        loaded,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())
                    )
                }
            },
            confirmButton = { TextButton(onClick = { viewingReport = null }) { Text("关闭") } }
        )
    }

    if (showClearConfirm) {
        ConfirmDialog(
            title = "清空崩溃报告",
            message = "确定删除全部本地崩溃日志文件？",
            confirmText = "清空",
            isDestructive = true,
            onDismiss = { showClearConfirm = false },
            onConfirm = {
                showClearConfirm = false
                scope.launch {
                    withContext(Dispatchers.IO) { CrashLogger.clearAll(context) }
                    reports = emptyList()
                    vm.showMessage("已清空崩溃报告")
                }
            }
        )
    }
}

@Composable
fun OriginOsGuideDialog(
    vm: ShichengViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("后台保活与准时提醒引导") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("为确保 OriginOS / vivo / iQOO 等设备在锁屏或后台时能准时触发提醒与番茄钟，建议完成以下系统设置：", style = MaterialTheme.typography.bodySmall)
                Text("1. 开启「自启动」与「允许后台高耗电」", style = MaterialTheme.typography.bodyMedium)
                Text("2. 授予「通知权限」与「闹钟和提醒」精确闹钟权限", style = MaterialTheme.typography.bodyMedium)
                Text("3. 在多任务界面下滑锁定「拾程」卡片", style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = {
            Button(onClick = {
                OriginOsHelper.openBackgroundSettings(context)
                    .onFailure { vm.showMessage(it.message ?: "请手动前往系统应用详情页设置") }
            }) { Text("打开系统设置") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("我知道了") } }
    )
}

@Composable
fun IcsImportResultDialog(
    summary: IcsImportSummary,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ICS 日历导入完成") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("成功导入：${summary.importedCount} 条", style = MaterialTheme.typography.bodyMedium)
                Text("跳过重复：${summary.skippedDuplicateCount} 条", style = MaterialTheme.typography.bodyMedium)
                if (summary.skippedCancelledCount > 0) {
                    Text("跳过已取消：${summary.skippedCancelledCount} 条", style = MaterialTheme.typography.bodyMedium)
                }
                if (summary.failedReasons.isNotEmpty()) {
                    HorizontalDivider()
                    Text("失败明细（${summary.failedReasons.size} 条）：", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
                    summary.failedReasons.forEach { reason ->
                        Text("• $reason", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("确定") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashPurgeRetentionSheet(
    vm: ShichengViewModel,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val prefs by vm.appPrefs.collectAsStateWithLifecycle()
    val hiddenEntries by vm.hiddenPurgedEntries.collectAsStateWithLifecycle()

    var daysText by remember(prefs.trashPurgeDelayDays) { mutableStateOf(prefs.trashPurgeDelayDays.toString()) }
    var confirmForceAll by remember { mutableStateOf(false) }
    var confirmForceSingle by remember { mutableStateOf<HiddenPurgedEntry?>(null) }

    val parsedDays = daysText.toIntOrNull()?.coerceIn(0, 90)
    val currentDelayDays = prefs.trashPurgeDelayDays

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
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp)
                .testTag("trash_purge_retention_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "回收站清除后隐藏保留期",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "从回收站清除后先隐藏保护几天，到期再彻底删除；设为 0 天则立即清除。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "关闭")
                }
            }

            // Quick presets
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    0 to "0天（立即）",
                    3 to "3天",
                    7 to "7天（默认）",
                    14 to "14天",
                    30 to "30天"
                ).forEach { (d, label) ->
                    TonalPillChip(
                        label = label,
                        selected = parsedDays == d,
                        onClick = { daysText = d.toString() },
                        modifier = Modifier.testTag("purge_delay_preset_$d")
                    )
                }
            }

            // Custom days stepper + input (0..90 days)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = LocalShichengAtmosphere.current.tonalPillBg,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable {
                            val next = ((parsedDays ?: currentDelayDays) - 1).coerceAtLeast(0)
                            daysText = next.toString()
                        }
                        .testTag("purge_delay_minus_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Remove, contentDescription = "减少 1 天")
                    }
                }

                OutlinedTextField(
                    value = daysText,
                    onValueChange = { raw -> daysText = raw.filter(Char::isDigit).take(2) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text("自定义保留天数（0–90）") },
                    suffix = { Text("天") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("purge_delay_days_input")
                )

                Surface(
                    shape = CircleShape,
                    color = LocalShichengAtmosphere.current.tonalPillBg,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable {
                            val next = ((parsedDays ?: currentDelayDays) + 1).coerceAtMost(90)
                            daysText = next.toString()
                        }
                        .testTag("purge_delay_plus_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Add, contentDescription = "增加 1 天")
                    }
                }
            }

            Button(
                enabled = parsedDays != null && parsedDays != currentDelayDays,
                onClick = {
                    parsedDays?.let { vm.updateTrashPurgeDelayDays(it) }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_purge_delay_days_btn")
            ) {
                Text(
                    text = if (parsedDays == currentDelayDays) "当前已生效（${currentDelayDays} 天）" else "保存为 ${parsedDays ?: currentDelayDays} 天",
                    fontWeight = FontWeight.SemiBold
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "待自动清理的隐藏记录（${hiddenEntries.size}）",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (hiddenEntries.isNotEmpty()) {
                    TextButton(
                        onClick = { confirmForceAll = true },
                        modifier = Modifier.testTag("purge_hidden_clear_all_btn")
                    ) {
                        Text("立即全部清理", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            if (hiddenEntries.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = LocalShichengAtmosphere.current.tonalPillBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "当前没有处于隐藏保留期的已清除记录（v2.0.6 及更早版本已永久删除的记录不在此列表中）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    )
                }
            } else {
                val nowMs = System.currentTimeMillis()
                val retentionMs = currentDelayDays.coerceAtLeast(0) * 86_400_000L
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(hiddenEntries, key = { "${it.kind}_${it.id}" }) { entry ->
                        val expireAt = entry.purgedAt + retentionMs
                        val remainMs = (expireAt - nowMs).coerceAtLeast(0L)
                        val remainDays = ceil(remainMs / 86_400_000.0).toInt()
                        val remainLabel = if (remainDays <= 0) "即将彻底清理" else "约 ${remainDays} 天后彻底清理"

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = LocalShichengAtmosphere.current.tonalPillBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Text(
                                                text = entry.kindLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                        Text(
                                            text = entry.title.ifBlank { "(无标题)" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                    }
                                    Text(
                                        text = "清除于 ${DateTimeUtil.formatFullDateTime(entry.purgedAt)} · $remainLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                FilledTonalButton(
                                    onClick = { vm.restoreHiddenPurgedItem(entry) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .heightIn(min = 36.dp)
                                        .testTag("restore_hidden_${entry.kind}_${entry.id}")
                                ) {
                                    Text("找回", style = MaterialTheme.typography.labelMedium)
                                }
                                IconButton(
                                    onClick = { confirmForceSingle = entry }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteForever,
                                        contentDescription = "立即彻底删除",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            FilledTonalButton(
                onClick = { vm.recoverDeletedCompletedRecordsFromBackups() },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .testTag("purge_sheet_recover_from_backup_btn")
            ) {
                Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("扫描本地历史备份 · 补回已删任务奖励与焦点", style = MaterialTheme.typography.labelMedium)
            }
        }
    }

    if (confirmForceAll) {
        ConfirmDialog(
            title = "立即彻底清理全部",
            message = "确定立即物理删除全部 ${hiddenEntries.size} 条处于隐藏保留期的记录？此操作无法撤销（已完成任务的拾光豆与成就记录仍会保留）。",
            confirmText = "立即清理",
            isDestructive = true,
            onDismiss = { confirmForceAll = false },
            onConfirm = {
                confirmForceAll = false
                vm.forcePurgeAllHiddenItems()
            }
        )
    }

    confirmForceSingle?.let { target ->
        ConfirmDialog(
            title = "立即彻底删除",
            message = "确定立即物理删除「${target.title}」？此操作无法撤销。",
            confirmText = "立即删除",
            isDestructive = true,
            onDismiss = { confirmForceSingle = null },
            onConfirm = {
                confirmForceSingle = null
                vm.forcePurgeHiddenItem(target)
            }
        )
    }
}
