package com.example.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.ImportExport
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.SettingsSectionId
import com.example.ui.components.TintedIconBadge
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandIndigo
import com.example.ui.theme.BrandTeal

@Immutable
internal data class SettingsSectionMeta(
    val id: SettingsSectionId,
    val title: String,
    val groupHint: String,
    val icon: ImageVector,
    val accent: Color,
    val searchKeywords: String
)

internal fun settingsSectionMeta(id: SettingsSectionId): SettingsSectionMeta = when (id) {
    SettingsSectionId.APPEARANCE -> SettingsSectionMeta(
        id = id,
        title = "外观与主题",
        groupHint = "通用与外观",
        icon = Icons.Default.Palette,
        accent = BrandIndigo,
        searchKeywords = "主题 浅色 深色 暗黑 跟随系统 莫兰迪 配色 颜色 莫兰迪绿 莫兰迪蓝 莫兰迪粉 护眼 字体 紧凑 动态取色 appearance theme dark light"
    )
    SettingsSectionId.CALENDAR_DISPLAY -> SettingsSectionMeta(
        id = id,
        title = "日历与日程展示",
        groupHint = "通用与外观",
        icon = Icons.Default.CalendarMonth,
        accent = BrandTeal,
        searchKeywords = "日历 农历 节气 节假日 调休 起始星期 周一 周日 课程表 固定作息 作息 早餐 午餐 晚餐 睡眠 合并 视图 默认月视图 周视图 日视图 calendar lunar routine"
    )
    SettingsSectionId.APP_LOCK -> SettingsSectionMeta(
        id = id,
        title = "应用锁与隐私",
        groupHint = "通用与外观",
        icon = Icons.Default.Fingerprint,
        accent = BrandAmber,
        searchKeywords = "应用锁 密码 指纹 生物识别 隐私 锁定 后台锁定 截屏 保护 lock privacy fingerprint biometric"
    )
    SettingsSectionId.GESTURES_NAV_WIDGET -> SettingsSectionMeta(
        id = id,
        title = "手势、底栏与桌面小组件",
        groupHint = "通用与外观",
        icon = Icons.Default.Tune,
        accent = Color(0xFF7C3AED),
        searchKeywords = "手势 左滑 右滑 滑动 震动 触感 反馈 底部导航 导航栏 底栏 标签页 排序 隐藏 桌面小组件 小组件 刷新 widget gesture navigation haptic"
    )
    SettingsSectionId.NOTIFICATIONS -> SettingsSectionMeta(
        id = id,
        title = "通知与准时提醒",
        groupHint = "提醒与专注",
        icon = Icons.Default.NotificationsActive,
        accent = BrandIndigo,
        searchKeywords = "通知 提醒 闹钟 精确闹钟 每日摘要 摘要时间 推送 静音 铃声 震动 延迟 notification alarm digest reminder"
    )
    SettingsSectionId.FOCUS_BLOCKER -> SettingsSectionMeta(
        id = id,
        title = "番茄钟与专注屏蔽设置",
        groupHint = "提醒与专注",
        icon = Icons.Default.Timer,
        accent = BrandTeal,
        searchKeywords = "番茄钟 专注 休息 短休息 长休息 自动开始 自动进入 屏蔽 分心 严格模式 白名单 应用屏蔽 悬浮窗 使用情况 权限 每日目标 排除任务 pomodoro focus blocker whitelist"
    )
    SettingsSectionId.TASK_DEFAULTS -> SettingsSectionMeta(
        id = id,
        title = "新建任务默认项",
        groupHint = "提醒与专注",
        icon = Icons.Default.EditNote,
        accent = BrandAmber,
        searchKeywords = "任务 默认清单 默认四象限 四象限 默认提醒 自然语言 日期解析 自动识别 排序 模板 task default quadrant list"
    )
    SettingsSectionId.LOCAL_BACKUP -> SettingsSectionMeta(
        id = id,
        title = "纯本地自动备份与一键恢复",
        groupHint = "数据与备份",
        icon = Icons.Default.Backup,
        accent = BrandIndigo,
        searchKeywords = "自动备份 本地备份 快照 恢复 还原 备份频率 保留份数 回收站 隐藏 保留期 延迟清理 找回 backup restore snapshot trash purge retention"
    )
    SettingsSectionId.IMPORT_EXPORT -> SettingsSectionMeta(
        id = id,
        title = "导入与导出（换机迁移）",
        groupHint = "数据与备份",
        icon = Icons.Default.ImportExport,
        accent = BrandTeal,
        searchKeywords = "导入 导出 换机 迁移 json ics csv 日历文件 表格 备份文件 import export migrate"
    )
    SettingsSectionId.SYSTEM_CALENDAR -> SettingsSectionMeta(
        id = id,
        title = "系统日历同步",
        groupHint = "数据与备份",
        icon = Icons.Default.Sync,
        accent = BrandAmber,
        searchKeywords = "系统日历 同步 双向同步 回写 手机日历 权限 calendar sync"
    )
    SettingsSectionId.FEATURE_ENTRIES -> SettingsSectionMeta(
        id = id,
        title = "功能入口",
        groupHint = "帮助与系统",
        icon = Icons.Default.Explore,
        accent = BrandIndigo,
        searchKeywords = "通知中心 统计 报表 复盘 任务模板 模板 白名单 功能 入口 stats notifications templates"
    )
    SettingsSectionId.USER_GUIDE -> SettingsSectionMeta(
        id = id,
        title = "使用指南",
        groupHint = "帮助与系统",
        icon = Icons.AutoMirrored.Filled.MenuBook,
        accent = BrandAmber,
        searchKeywords = "指南 教程 引导 新手 重播 帮助 说明书 技巧 guide onboarding help"
    )
    SettingsSectionId.KEEP_ALIVE_DIAG -> SettingsSectionMeta(
        id = id,
        title = "系统保活与诊断",
        groupHint = "帮助与系统",
        icon = Icons.Default.HealthAndSafety,
        accent = BrandTeal,
        searchKeywords = "保活 后台 电池优化 白名单 自启动 originos 崩溃日志 诊断 权限 状态 keep alive battery crash"
    )
    SettingsSectionId.ABOUT -> SettingsSectionMeta(
        id = id,
        title = "关于拾程",
        groupHint = "帮助与系统",
        icon = Icons.Default.Info,
        accent = BrandAmber,
        searchKeywords = "关于 版本 更新日志 历史版本 版权 隐私 离线 纯本地 about version changelog"
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsLayoutCustomizeSheet(
    order: List<SettingsSectionId>,
    expandedSections: Set<SettingsSectionId>,
    onOrderChange: (List<SettingsSectionId>) -> Unit,
    onExpandedChange: (Set<SettingsSectionId>) -> Unit,
    onResetDefault: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val stepPx = with(density) { 58.dp.toPx() }

    val latestOrder by rememberUpdatedState(order)
    val latestOnOrderChange by rememberUpdatedState(onOrderChange)
    var draggingId by remember { mutableStateOf<SettingsSectionId?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "排序与默认展开设置",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("settings_layout_done_button")
                ) {
                    Text("完成", fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(10.dp))

            // Quick batch actions row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = { onExpandedChange(emptySet()) },
                    enabled = expandedSections.isNotEmpty(),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_layout_collapse_all")
                ) {
                    Text("全部收起", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
                FilledTonalButton(
                    onClick = { onExpandedChange(SettingsSectionId.defaultOrder.toSet()) },
                    enabled = expandedSections.size < SettingsSectionId.defaultOrder.size,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_layout_expand_all")
                ) {
                    Text("全部展开", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
                FilledTonalButton(
                    onClick = onResetDefault,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("settings_layout_reset_default")
                ) {
                    Text("重置", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }

            Spacer(Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                itemsIndexed(order, key = { _, id -> id.name }) { index, sectionId ->
                    val meta = remember(sectionId) { settingsSectionMeta(sectionId) }
                    val isPinnedExpanded = sectionId in expandedSections
                    val isDragging = draggingId == sectionId
                    var dragAccumY by remember(sectionId) { mutableFloatStateOf(0f) }

                    val cardBg by animateColorAsState(
                        targetValue = if (isDragging) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        label = "layout_row_bg_${sectionId.name}"
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = cardBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem()
                            .testTag("settings_layout_item_${sectionId.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Drag handle with smooth live swap
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(38.dp)
                                    .pointerInput(sectionId) {
                                        detectDragGestures(
                                            onDragStart = {
                                                draggingId = sectionId
                                                dragAccumY = 0f
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragAccumY += dragAmount.y
                                                val currentList = latestOrder
                                                val curIdx = currentList.indexOf(sectionId)
                                                if (curIdx >= 0) {
                                                    if (dragAccumY > stepPx && curIdx < currentList.lastIndex) {
                                                        val updated = currentList.toMutableList()
                                                        updated.removeAt(curIdx)
                                                        updated.add(curIdx + 1, sectionId)
                                                        dragAccumY -= stepPx
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        latestOnOrderChange(updated)
                                                    } else if (dragAccumY < -stepPx && curIdx > 0) {
                                                        val updated = currentList.toMutableList()
                                                        updated.removeAt(curIdx)
                                                        updated.add(curIdx - 1, sectionId)
                                                        dragAccumY += stepPx
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        latestOnOrderChange(updated)
                                                    }
                                                }
                                            },
                                            onDragEnd = {
                                                draggingId = null
                                                dragAccumY = 0f
                                            },
                                            onDragCancel = {
                                                draggingId = null
                                                dragAccumY = 0f
                                            }
                                        )
                                    }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DragHandle,
                                    contentDescription = "拖动调整顺序",
                                    tint = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            TintedIconBadge(
                                icon = meta.icon,
                                tint = meta.accent,
                                size = 30.dp,
                                iconSize = 16.dp,
                                cornerRadius = 9.dp
                            )

                            Spacer(Modifier.width(8.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = meta.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isPinnedExpanded) "${meta.groupHint} · 默认展开" else "${meta.groupHint} · 默认收起",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isPinnedExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            IconButton(
                                enabled = index > 0,
                                onClick = {
                                    if (index > 0) {
                                        val updated = order.toMutableList()
                                        updated.removeAt(index)
                                        updated.add(index - 1, sectionId)
                                        onOrderChange(updated)
                                    }
                                },
                                modifier = Modifier
                                    .size(32.dp)
                                    .testTag("settings_move_up_${sectionId.name.lowercase()}")
                            ) {
                                Icon(
                                    Icons.Default.KeyboardArrowUp,
                                    contentDescription = "上移${meta.title}",
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            IconButton(
                                enabled = index < order.lastIndex,
                                onClick = {
                                    if (index < order.lastIndex) {
                                        val updated = order.toMutableList()
                                        updated.removeAt(index)
                                        updated.add(index + 1, sectionId)
                                        onOrderChange(updated)
                                    }
                                },
                                modifier = Modifier
                                    .size(32.dp)
                                    .testTag("settings_move_down_${sectionId.name.lowercase()}")
                            ) {
                                Icon(
                                    Icons.Default.KeyboardArrowDown,
                                    contentDescription = "下移${meta.title}",
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            Switch(
                                checked = isPinnedExpanded,
                                onCheckedChange = { checked ->
                                    val next = expandedSections.toMutableSet()
                                    if (checked) next.add(sectionId) else next.remove(sectionId)
                                    onExpandedChange(next)
                                },
                                modifier = Modifier
                                    .padding(start = 2.dp)
                                    .testTag("settings_pin_expand_${sectionId.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }
    }
}
