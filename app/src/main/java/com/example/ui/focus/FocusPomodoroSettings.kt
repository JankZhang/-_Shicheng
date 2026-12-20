package com.example.ui.focus

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AppPreferences
import com.example.data.local.FocusDurationRules
import com.example.ui.ShichengViewModel
import com.example.ui.theme.LocalShichengAtmosphere
import com.example.ui.theme.MonoNumeralStyle
import com.example.ui.theme.shichengTonalFilterChipColors
import kotlinx.coroutines.launch

enum class FocusDurationEditTarget(
    val title: String,
    val min: Int,
    val max: Int,
    val presets: List<Int>
) {
    POMODORO("设置专注时长", FocusDurationRules.POMODORO_MIN, FocusDurationRules.POMODORO_MAX, listOf(1, 5, 15, 25, 30, 45, 60)),
    SHORT_BREAK("设置短休时长", FocusDurationRules.SHORT_BREAK_MIN, FocusDurationRules.SHORT_BREAK_MAX, listOf(1, 3, 5, 10, 15)),
    LONG_BREAK("设置长休时长", FocusDurationRules.LONG_BREAK_MIN, FocusDurationRules.LONG_BREAK_MAX, listOf(5, 10, 15, 20, 30, 45))
}

@Composable
fun FocusPomodoroConfigControls(
    vm: ShichengViewModel,
    prefs: AppPreferences
) {
    val scope = rememberCoroutineScope()
    var editingDurationTarget by remember { mutableStateOf<FocusDurationEditTarget?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "番茄钟时长",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FocusDurationStepperCard(
                label = "专注时长",
                minutes = prefs.focusPomodoroMinutes,
                onMinus = {
                    val next = FocusDurationRules.stepAligned(
                        current = prefs.focusPomodoroMinutes,
                        increase = false,
                        step = FocusDurationRules.POMODORO_STEP,
                        min = FocusDurationRules.POMODORO_MIN,
                        max = FocusDurationRules.POMODORO_MAX
                    )
                    scope.launch { vm.prefs.updateFocusConfig(pomodoro = next) }
                },
                onPlus = {
                    val next = FocusDurationRules.stepAligned(
                        current = prefs.focusPomodoroMinutes,
                        increase = true,
                        step = FocusDurationRules.POMODORO_STEP,
                        min = FocusDurationRules.POMODORO_MIN,
                        max = FocusDurationRules.POMODORO_MAX
                    )
                    scope.launch { vm.prefs.updateFocusConfig(pomodoro = next) }
                },
                minusEnabled = prefs.focusPomodoroMinutes > FocusDurationRules.POMODORO_MIN,
                plusEnabled = prefs.focusPomodoroMinutes < FocusDurationRules.POMODORO_MAX,
                onValueClick = { editingDurationTarget = FocusDurationEditTarget.POMODORO },
                minusTestTag = "focus_pomo_minus",
                plusTestTag = "focus_pomo_plus",
                valueTestTag = "focus_pomo_value",
                modifier = Modifier.weight(1f)
            )
            FocusDurationStepperCard(
                label = "短休时长",
                minutes = prefs.focusShortBreakMinutes,
                onMinus = {
                    val next = FocusDurationRules.stepAligned(
                        current = prefs.focusShortBreakMinutes,
                        increase = false,
                        step = FocusDurationRules.SHORT_BREAK_STEP,
                        min = FocusDurationRules.SHORT_BREAK_MIN,
                        max = FocusDurationRules.SHORT_BREAK_MAX
                    )
                    scope.launch { vm.prefs.updateFocusConfig(shortBreak = next) }
                },
                onPlus = {
                    val next = FocusDurationRules.stepAligned(
                        current = prefs.focusShortBreakMinutes,
                        increase = true,
                        step = FocusDurationRules.SHORT_BREAK_STEP,
                        min = FocusDurationRules.SHORT_BREAK_MIN,
                        max = FocusDurationRules.SHORT_BREAK_MAX
                    )
                    scope.launch { vm.prefs.updateFocusConfig(shortBreak = next) }
                },
                minusEnabled = prefs.focusShortBreakMinutes > FocusDurationRules.SHORT_BREAK_MIN,
                plusEnabled = prefs.focusShortBreakMinutes < FocusDurationRules.SHORT_BREAK_MAX,
                onValueClick = { editingDurationTarget = FocusDurationEditTarget.SHORT_BREAK },
                minusTestTag = "focus_short_minus",
                plusTestTag = "focus_short_plus",
                valueTestTag = "focus_short_value",
                modifier = Modifier.weight(1f)
            )
            FocusDurationStepperCard(
                label = "长休时长",
                minutes = prefs.focusLongBreakMinutes,
                onMinus = {
                    val next = FocusDurationRules.stepAligned(
                        current = prefs.focusLongBreakMinutes,
                        increase = false,
                        step = FocusDurationRules.LONG_BREAK_STEP,
                        min = FocusDurationRules.LONG_BREAK_MIN,
                        max = FocusDurationRules.LONG_BREAK_MAX
                    )
                    scope.launch { vm.prefs.updateFocusConfig(longBreak = next) }
                },
                onPlus = {
                    val next = FocusDurationRules.stepAligned(
                        current = prefs.focusLongBreakMinutes,
                        increase = true,
                        step = FocusDurationRules.LONG_BREAK_STEP,
                        min = FocusDurationRules.LONG_BREAK_MIN,
                        max = FocusDurationRules.LONG_BREAK_MAX
                    )
                    scope.launch { vm.prefs.updateFocusConfig(longBreak = next) }
                },
                minusEnabled = prefs.focusLongBreakMinutes > FocusDurationRules.LONG_BREAK_MIN,
                plusEnabled = prefs.focusLongBreakMinutes < FocusDurationRules.LONG_BREAK_MAX,
                onValueClick = { editingDurationTarget = FocusDurationEditTarget.LONG_BREAK },
                minusTestTag = "focus_long_minus",
                plusTestTag = "focus_long_plus",
                valueTestTag = "focus_long_value",
                modifier = Modifier.weight(1f)
            )
        }
        val isGlobalDark = com.example.ui.theme.LocalShichengAtmosphere.current.isDark
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("深色模式（全局）", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(
                checked = isGlobalDark,
                onCheckedChange = { toDark ->
                    scope.launch {
                        vm.prefs.setThemeStyle(
                            if (toDark) prefs.themeStyle.darkCounterpart()
                            else prefs.themeStyle.lightCounterpart()
                        )
                        vm.prefs.setThemeMode(
                            if (toDark) com.example.ui.theme.AppThemeMode.DARK
                            else com.example.ui.theme.AppThemeMode.LIGHT
                        )
                    }
                }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("阶段结束振动提醒", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(
                checked = prefs.focusVibrateOnComplete,
                onCheckedChange = { scope.launch { vm.prefs.updateFocusConfig(vibrateOnComplete = it) } },
                modifier = Modifier.testTag("focus_vibrate_switch")
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("自动开始休息", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(
                checked = prefs.focusAutoStartBreak,
                onCheckedChange = { scope.launch { vm.prefs.updateFocusConfig(autoBreak = it) } }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("休息后自动开始专注", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(
                checked = prefs.focusAutoStartPomodoro,
                onCheckedChange = { scope.launch { vm.prefs.updateFocusConfig(autoPomo = it) } }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("放弃专注前冷静 5 秒挽留", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "番茄钟中途点放弃时温和提示并记录分心原因",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = prefs.focusCalmAbortEnabled,
                onCheckedChange = { scope.launch { vm.prefs.setFocusCalmAbortEnabled(it) } },
                modifier = Modifier.testTag("focus_calm_abort_switch")
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("10 秒入静呼吸前奏", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "开启专注前引导深呼吸与收心清单，可随时一键跳过",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = prefs.focusBreathPreludeEnabled,
                onCheckedChange = { scope.launch { vm.prefs.setFocusBreathPreludeEnabled(it) } },
                modifier = Modifier.testTag("focus_breath_prelude_switch")
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("🌊 心流顺延模式（到点静音自动顺延）", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "番茄钟/倒计时到 00:00 时不振动不打断，自动转入静音正计时 (+MM:SS) 直至你主动结算",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = prefs.focusFlowtimeAutoOvertime,
                onCheckedChange = { scope.launch { vm.prefs.setFocusFlowtimeAutoOvertime(it) } },
                modifier = Modifier.testTag("focus_flowtime_auto_switch")
            )
        }
        val dndContext = androidx.compose.ui.platform.LocalContext.current
        val dndGranted = com.example.system.FocusDndController.isDndPermissionGranted(dndContext)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("专注时自动开启系统勿扰 (DND)", style = MaterialTheme.typography.bodyMedium)
                Text(
                    if (dndGranted) "静音弹窗通知打扰，休息或结束时自动恢复原状" else "开启时需授予系统勿扰访问权限",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = prefs.focusAutoDndEnabled,
                onCheckedChange = { enabled ->
                    scope.launch {
                        vm.prefs.setFocusAutoDndEnabled(enabled)
                        if (enabled && !com.example.system.FocusDndController.isDndPermissionGranted(dndContext)) {
                            vm.showMessage("请授予「勿扰权限」以在专注时自动静音通知")
                            com.example.system.FocusDndController.openDndPermissionSettings(dndContext)
                        }
                    }
                },
                modifier = Modifier.testTag("focus_auto_dnd_switch")
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("翻转手机即自动专注", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "专注页屏幕朝下扣在桌面自动开始计时，中途拿屏温和提醒",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = prefs.flipToFocusEnabled,
                onCheckedChange = { scope.launch { vm.prefs.setFlipToFocusEnabled(it) } },
                modifier = Modifier.testTag("focus_flip_to_focus_switch")
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("休息期继续拦截分心应用", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "开启应用屏蔽时，短/长休息也防刷短视频滑坡",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = prefs.breakKeepBlockingEnabled,
                onCheckedChange = { scope.launch { vm.prefs.setBreakKeepBlockingEnabled(it) } },
                modifier = Modifier.testTag("focus_break_keep_blocking_switch")
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("书桌暖灯陪伴语", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "在全屏专注时展示随进度变化的温柔陪伴状态",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = prefs.focusCompanionEnabled,
                onCheckedChange = { scope.launch { vm.prefs.setFocusCompanionEnabled(it) } },
                modifier = Modifier.testTag("focus_companion_switch")
            )
        }
        var noteToSelfDraft by remember(prefs.focusNoteToSelf) { mutableStateOf(prefs.focusNoteToSelf) }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("💌 给想放弃时的自己写张纸条", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = noteToSelfDraft,
                    onValueChange = { noteToSelfDraft = it.take(60) },
                    placeholder = { Text("例：熬过这 25 分钟晚上安心放松") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("focus_note_to_self_input")
                )
                TextButton(
                    onClick = {
                        scope.launch {
                            vm.prefs.setFocusNoteToSelf(noteToSelfDraft)
                            vm.showMessage("已保存纸条，专注页与拦截页将轻声提醒你 💌")
                        }
                    },
                    modifier = Modifier.testTag("focus_note_to_self_save")
                ) {
                    Text("保存")
                }
            }
            if (noteToSelfDraft.isNotBlank()) {
                FocusNoteToSelfCard(
                    note = noteToSelfDraft,
                    onDarkCanvas = false
                )
            }
        }
    }

    editingDurationTarget?.let { target ->
        val currentMinutes = when (target) {
            FocusDurationEditTarget.POMODORO -> prefs.focusPomodoroMinutes
            FocusDurationEditTarget.SHORT_BREAK -> prefs.focusShortBreakMinutes
            FocusDurationEditTarget.LONG_BREAK -> prefs.focusLongBreakMinutes
        }
        var inputText by remember(target) { mutableStateOf(currentMinutes.toString()) }
        val parsed = inputText.trim().toIntOrNull()
        val isValid = parsed != null && parsed in target.min..target.max

        AlertDialog(
            onDismissRequest = { editingDurationTarget = null },
            title = { Text(target.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        target.presets.forEach { preset ->
                            FilterChip(
                                selected = parsed == preset,
                                onClick = { inputText = preset.toString() },
                                label = { Text("${preset}分") },
                                border = null,
                                colors = shichengTonalFilterChipColors(),
                                modifier = Modifier.testTag("focus_duration_preset_$preset")
                            )
                        }
                    }
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { raw ->
                            inputText = raw.filter { it.isDigit() }.take(3)
                        },
                        label = { Text("自定义时长（${target.min}–${target.max} 分钟）") },
                        singleLine = true,
                        isError = inputText.isNotEmpty() && !isValid,
                        supportingText = {
                            if (inputText.isNotEmpty() && !isValid) {
                                Text("请输入 ${target.min} 到 ${target.max} 之间的整数")
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("focus_duration_custom_input")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = isValid,
                    onClick = {
                        val minutes = parsed ?: return@TextButton
                        editingDurationTarget = null
                        scope.launch {
                            when (target) {
                                FocusDurationEditTarget.POMODORO -> vm.prefs.updateFocusConfig(pomodoro = minutes)
                                FocusDurationEditTarget.SHORT_BREAK -> vm.prefs.updateFocusConfig(shortBreak = minutes)
                                FocusDurationEditTarget.LONG_BREAK -> vm.prefs.updateFocusConfig(longBreak = minutes)
                            }
                        }
                    },
                    modifier = Modifier.testTag("focus_duration_confirm_btn")
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { editingDurationTarget = null }) { Text("取消") }
            }
        )
    }
}

@Composable
fun FocusDurationStepperCard(
    label: String,
    minutes: Int,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    minusEnabled: Boolean,
    plusEnabled: Boolean,
    onValueClick: () -> Unit,
    minusTestTag: String,
    plusTestTag: String,
    valueTestTag: String,
    modifier: Modifier = Modifier
) {
    val atmosphere = LocalShichengAtmosphere.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = atmosphere.tonalPillBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = atmosphere.cardSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onValueClick)
                    .testTag(valueTestTag)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        text = "$minutes",
                        style = MonoNumeralStyle.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(Modifier.width(2.dp))
                    Text(
                        text = "分",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilledTonalIconButton(
                    onClick = onMinus,
                    enabled = minusEnabled,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .testTag(minusTestTag)
                ) {
                    Icon(
                        imageVector = Icons.Default.Remove,
                        contentDescription = "减少$label",
                        modifier = Modifier.size(16.dp)
                    )
                }
                FilledTonalIconButton(
                    onClick = onPlus,
                    enabled = plusEnabled,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .testTag(plusTestTag)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "增加$label",
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
