package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.*
import com.example.ui.theme.MonoNumeralStyle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 5-column vertical wheel picker (Year / Month / Day / Hour / Minute).
 * Hides Hour and Minute columns when isAllDay == true (per F-13.2).
 */
@Composable
fun WheelDateTimePickerDialog(
    title: String,
    initialMillis: Long,
    isAllDay: Boolean,
    showAllDayToggle: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (millis: Long, allDay: Boolean) -> Unit
) {
    val initDate = remember(initialMillis) { DateTimeUtil.fromMillis(initialMillis) }
    val initTime = remember(initialMillis) { DateTimeUtil.timeFromMillis(initialMillis) }

    var allDay by remember { mutableStateOf(isAllDay) }
    var year by remember { mutableIntStateOf(initDate.year.coerceIn(1970, 2099)) }
    var month by remember { mutableIntStateOf(initDate.month) }
    var day by remember { mutableIntStateOf(initDate.day) }
    var hour by remember { mutableIntStateOf(initTime.hour) }
    var minute by remember { mutableIntStateOf(initTime.minute) }

    val maxDays = remember(year, month) { DateTimeUtil.daysInMonth(year, month) }
    LaunchedEffect(maxDays) {
        if (day > maxDays) day = maxDays
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 460.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    if (showAllDayToggle) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("全天", style = MaterialTheme.typography.labelLarge)
                            Spacer(Modifier.width(6.dp))
                            Switch(
                                checked = allDay,
                                onCheckedChange = { allDay = it },
                                modifier = Modifier.testTag("wheel_all_day_switch")
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                val preview = if (allDay) {
                    DateYmd(year, month, day.coerceAtMost(maxDays)).toIsoString() + "（全天）"
                } else {
                    "${DateYmd(year, month, day.coerceAtMost(maxDays)).toIsoString()} ${TimeHm(hour, minute).toHmString()}"
                }
                Text(
                    text = preview,
                    style = MonoNumeralStyle.copy(color = MaterialTheme.colorScheme.primary)
                )
                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(168.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val years = remember { (1970..2099).toList() }
                    val months = remember { (1..12).toList() }
                    val days = remember(maxDays) { (1..maxDays).toList() }
                    val hours = remember { (0..23).toList() }
                    val minutes = remember { (0..59).toList() }

                    WheelColumn(
                        label = "年",
                        items = years,
                        selectedValue = year,
                        formatter = { "$it" },
                        onSelected = { year = it },
                        modifier = Modifier.weight(1.3f)
                    )
                    WheelColumn(
                        label = "月",
                        items = months,
                        selectedValue = month,
                        formatter = { String.format("%02d", it) },
                        onSelected = { month = it },
                        modifier = Modifier.weight(1f)
                    )
                    WheelColumn(
                        label = "日",
                        items = days,
                        selectedValue = day.coerceAtMost(maxDays),
                        formatter = { String.format("%02d", it) },
                        onSelected = { day = it },
                        modifier = Modifier.weight(1f)
                    )
                    if (!allDay) {
                        WheelColumn(
                            label = "时",
                            items = hours,
                            selectedValue = hour,
                            formatter = { String.format("%02d", it) },
                            onSelected = { hour = it },
                            modifier = Modifier.weight(1f)
                        )
                        WheelColumn(
                            label = "分",
                            items = minutes,
                            selectedValue = minute,
                            formatter = { String.format("%02d", it) },
                            onSelected = { minute = it },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("取消") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val d = DateYmd(year, month, day.coerceAtMost(maxDays))
                            val millis = if (allDay) d.toStartOfDayMillis() else d.toMillisAt(hour, minute)
                            onConfirm(millis, allDay)
                        },
                        modifier = Modifier.testTag("wheel_confirm_button")
                    ) {
                        Text("确定")
                    }
                }
            }
        }
    }
}

/**
 * 2-column vertical wheel picker (Hour / Minute) matching [WheelDateTimePickerDialog].
 */
@Composable
fun WheelTimePickerDialog(
    title: String,
    initialTime: TimeHm = TimeHm(9, 0),
    onDismiss: () -> Unit,
    onConfirm: (TimeHm) -> Unit
) {
    var hour by remember(initialTime) { mutableIntStateOf(initialTime.hour.coerceIn(0, 23)) }
    var minute by remember(initialTime) { mutableIntStateOf(initialTime.minute.coerceIn(0, 59)) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .widthIn(max = 380.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = TimeHm(hour, minute).toHmString(),
                    style = MonoNumeralStyle.copy(color = MaterialTheme.colorScheme.primary)
                )
                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(168.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val hours = remember { (0..23).toList() }
                    val minutes = remember { (0..59).toList() }

                    WheelColumn(
                        label = "时",
                        items = hours,
                        selectedValue = hour,
                        formatter = { String.format("%02d", it) },
                        onSelected = { hour = it },
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = ":",
                        style = MonoNumeralStyle.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.padding(top = 18.dp)
                    )
                    WheelColumn(
                        label = "分",
                        items = minutes,
                        selectedValue = minute,
                        formatter = { String.format("%02d", it) },
                        onSelected = { minute = it },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("取消") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onConfirm(TimeHm(hour, minute)) },
                        modifier = Modifier.testTag("wheel_time_confirm_button")
                    ) {
                        Text("确定")
                    }
                }
            }
        }
    }
}

/**
 * 2-column vertical wheel picker (Year / Month) for quick calendar month jumps.
 */
@Composable
fun WheelYearMonthPickerDialog(
    title: String = "跳转至年月",
    initialYear: Int,
    initialMonth: Int,
    onDismiss: () -> Unit,
    onConfirm: (year: Int, month: Int) -> Unit
) {
    var year by remember(initialYear) { mutableIntStateOf(initialYear.coerceIn(1970, 2099)) }
    var month by remember(initialMonth) { mutableIntStateOf(initialMonth.coerceIn(1, 12)) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .widthIn(max = 380.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "${year}年 ${String.format("%02d", month)}月",
                    style = MonoNumeralStyle.copy(color = MaterialTheme.colorScheme.primary)
                )
                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(168.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val years = remember { (1970..2099).toList() }
                    val months = remember { (1..12).toList() }

                    WheelColumn(
                        label = "年",
                        items = years,
                        selectedValue = year,
                        formatter = { "${it}年" },
                        onSelected = { year = it },
                        modifier = Modifier.weight(1.25f)
                    )
                    WheelColumn(
                        label = "月",
                        items = months,
                        selectedValue = month,
                        formatter = { String.format("%02d月", it) },
                        onSelected = { month = it },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("取消") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onConfirm(year, month) },
                        modifier = Modifier.testTag("wheel_year_month_confirm_button")
                    ) {
                        Text("跳转")
                    }
                }
            }
        }
    }
}

@Composable
private fun WheelColumn(
    label: String,
    items: List<Int>,
    selectedValue: Int,
    formatter: (Int) -> String,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val itemHeight = 40.dp
    val initialIndex = remember(items.size) { items.indexOf(selectedValue).coerceAtLeast(0) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val fling = rememberSnapFlingBehavior(lazyListState = listState)
    val scope = rememberCoroutineScope()

    val currentSelected by rememberUpdatedState(selectedValue)
    val currentOnSelected by rememberUpdatedState(onSelected)

    LaunchedEffect(listState, items) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .map { idx -> idx.coerceIn(0, (items.size - 1).coerceAtLeast(0)) }
            .distinctUntilChanged()
            .collect { idx ->
                val v = items.getOrNull(idx)
                if (v != null && v != currentSelected) {
                    currentOnSelected(v)
                }
            }
    }

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(itemHeight * 3)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .height(itemHeight)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
            )
            LazyColumn(
                state = listState,
                flingBehavior = fling,
                contentPadding = PaddingValues(vertical = itemHeight),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(items) { idx, v ->
                    val isSel = v == selectedValue
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(itemHeight)
                            .clickable {
                                onSelected(v)
                                scope.launch { listState.animateScrollToItem(idx) }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = formatter(v),
                            style = if (isSel) {
                                MonoNumeralStyle.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            } else {
                                MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Full Recurrence Picker Dialog with:
 * - Narrow-screen-friendly vertical steppers (no horizontal clipping)
 * - Fully customizable Weekly (multi-day), Monthly (1..31), Yearly (month/day),
 *   Yearly Nth Weekday, Lunar Yearly (month/day), and visual Custom Interval + End Condition builder
 * - Real-time preview of next 3 occurrences
 */
@Composable
fun RecurrencePickerDialog(
    initialRule: String?,
    anchorDate: DateYmd,
    onDismiss: () -> Unit,
    onConfirm: (String?) -> Unit
) {
    val parsedInitial = remember(initialRule) { RecurrenceEngine.parse(initialRule) }
    val initPreset = remember(initialRule) { RecurrenceEngine.detectPreset(initialRule) }
    val initSolar = parsedInitial as? RecurrenceEngine.ParsedRule.Solar
    val initLunarYearly = parsedInitial as? RecurrenceEngine.ParsedRule.LunarYearly
    val initLunarMonthly = parsedInitial as? RecurrenceEngine.ParsedRule.LunarMonthly

    val initLunar = remember(parsedInitial, anchorDate) {
        when (parsedInitial) {
            is RecurrenceEngine.ParsedRule.LunarYearly -> parsedInitial.month to parsedInitial.day
            is RecurrenceEngine.ParsedRule.LunarMonthly -> {
                val l = LunarCalendar.solarToLunar(anchorDate)
                (l?.month ?: 1) to parsedInitial.day
            }
            else -> {
                val l = LunarCalendar.solarToLunar(anchorDate)
                (l?.month ?: 1) to (l?.day ?: 1)
            }
        }
    }

    var selectedPreset by remember { mutableStateOf(initPreset) }

    // Weekly custom days (ISO 1..7)
    var weeklyDays by remember {
        mutableStateOf(
            if (initSolar?.freq == "WEEKLY" && initSolar.byDays.isNotEmpty() && initPreset == RecurrenceEngine.PresetType.WEEKLY) {
                initSolar.byDays.toSet()
            } else {
                setOf(anchorDate.dayOfWeekIso())
            }
        )
    }

    // Monthly custom day (1..31)
    var monthlyDay by remember {
        mutableIntStateOf(
            if (initSolar?.freq == "MONTHLY" && (initSolar.byMonthDay ?: 0) in 1..31) {
                initSolar.byMonthDay!!
            } else {
                anchorDate.day
            }
        )
    }

    // Yearly fixed custom month & day
    var yearlyFixedMonth by remember {
        mutableIntStateOf(
            if (initSolar?.freq == "YEARLY" && initSolar.bySetPos == null && initSolar.byMonth != null) {
                initSolar.byMonth
            } else {
                anchorDate.month
            }
        )
    }
    var yearlyFixedDay by remember {
        mutableIntStateOf(
            if (initSolar?.freq == "YEARLY" && initSolar.bySetPos == null && (initSolar.byMonthDay ?: 0) in 1..31) {
                initSolar.byMonthDay!!
            } else {
                anchorDate.day
            }
        )
    }

    // Yearly Nth Weekday
    var yearlyMonth by remember {
        mutableIntStateOf(
            if (initSolar?.freq == "YEARLY" && initSolar.bySetPos != null && initSolar.byMonth != null) {
                initSolar.byMonth
            } else {
                anchorDate.month
            }
        )
    }
    var yearlyNth by remember {
        mutableIntStateOf(
            if (initSolar?.freq == "YEARLY" && initSolar.bySetPos != null) {
                initSolar.bySetPos
            } else {
                1
            }
        )
    }
    var yearlyWeekday by remember {
        mutableIntStateOf(
            if (initSolar?.freq == "YEARLY" && initSolar.bySetPos != null && initSolar.byDays.isNotEmpty()) {
                initSolar.byDays.first()
            } else {
                anchorDate.dayOfWeekIso()
            }
        )
    }

    // Lunar Yearly / Monthly
    var lunarMonth by remember { mutableIntStateOf(initLunar.first) }
    var lunarDay by remember { mutableIntStateOf(initLunar.second) }
    val initLunarCount = initLunarYearly?.count ?: initLunarMonthly?.count
    val initLunarUntil = initLunarYearly?.until ?: initLunarMonthly?.until
    var lunarEndMode by remember {
        mutableIntStateOf(
            when {
                initLunarCount != null -> 1
                initLunarUntil != null -> 2
                else -> 0
            }
        )
    }
    var lunarCount by remember { mutableIntStateOf((initLunarCount ?: 10).coerceIn(1, 999)) }
    var lunarUntil by remember { mutableStateOf(initLunarUntil ?: anchorDate.plusMonths(12)) }

    // Visual Custom Interval builder
    var customFreq by remember { mutableStateOf(initSolar?.freq ?: "WEEKLY") }
    var customInterval by remember { mutableIntStateOf((initSolar?.interval ?: 2).coerceIn(1, 99)) }
    var customWeeklyDays by remember {
        mutableStateOf(
            if (initSolar?.freq == "WEEKLY" && initSolar.byDays.isNotEmpty()) {
                initSolar.byDays.toSet()
            } else {
                setOf(anchorDate.dayOfWeekIso())
            }
        )
    }
    var customMonthlyDay by remember {
        mutableIntStateOf(
            if (initSolar?.freq == "MONTHLY" && (initSolar.byMonthDay ?: 0) in 1..31) {
                initSolar.byMonthDay!!
            } else {
                anchorDate.day
            }
        )
    }
    var customYearlyMonth by remember {
        mutableIntStateOf(
            if (initSolar?.freq == "YEARLY" && initSolar.byMonth != null) initSolar.byMonth else anchorDate.month
        )
    }
    var customYearlyDay by remember {
        mutableIntStateOf(
            if (initSolar?.freq == "YEARLY" && (initSolar.byMonthDay ?: 0) in 1..31) initSolar.byMonthDay!! else anchorDate.day
        )
    }
    // 0 = never, 1 = count, 2 = until date
    var customEndMode by remember {
        mutableIntStateOf(
            when {
                initSolar?.count != null -> 1
                initSolar?.until != null -> 2
                else -> 0
            }
        )
    }
    var customCount by remember { mutableIntStateOf((initSolar?.count ?: 10).coerceIn(1, 999)) }
    var customUntil by remember { mutableStateOf(initSolar?.until ?: anchorDate.plusMonths(3)) }
    // 0 = closed, 1 = custom until, 2 = lunar until
    var untilPickerTarget by remember { mutableIntStateOf(0) }

    val effectiveRule: String? = remember(
        selectedPreset,
        anchorDate,
        weeklyDays,
        monthlyDay,
        yearlyFixedMonth,
        yearlyFixedDay,
        lunarMonth,
        lunarDay,
        lunarEndMode,
        lunarCount,
        lunarUntil,
        yearlyMonth,
        yearlyNth,
        yearlyWeekday,
        customFreq,
        customInterval,
        customWeeklyDays,
        customMonthlyDay,
        customYearlyMonth,
        customYearlyDay,
        customEndMode,
        customCount,
        customUntil
    ) {
        if (selectedPreset == RecurrenceEngine.PresetType.CUSTOM) {
            RecurrenceEngine.buildCustomRule(
                freq = customFreq,
                interval = customInterval,
                weeklyDays = customWeeklyDays,
                monthlyDay = customMonthlyDay,
                yearlyMonth = customYearlyMonth,
                yearlyDay = customYearlyDay,
                count = if (customEndMode == 1) customCount else null,
                until = if (customEndMode == 2) customUntil else null
            )
        } else {
            val isLunarPreset = selectedPreset == RecurrenceEngine.PresetType.LUNAR_YEARLY ||
                selectedPreset == RecurrenceEngine.PresetType.LUNAR_MONTHLY
            RecurrenceEngine.buildRuleForPreset(
                preset = selectedPreset,
                anchorDate = anchorDate,
                lunarMonth = lunarMonth,
                lunarDay = lunarDay,
                yearlyMonth = yearlyMonth,
                yearlyNth = yearlyNth,
                yearlyWeekday = yearlyWeekday,
                weeklyDays = weeklyDays,
                monthlyDay = monthlyDay,
                yearlyFixedMonth = yearlyFixedMonth,
                yearlyFixedDay = yearlyFixedDay,
                count = if (isLunarPreset && lunarEndMode == 1) lunarCount else null,
                until = if (isLunarPreset && lunarEndMode == 2) lunarUntil else null
            )
        }
    }

    val validationError = remember(effectiveRule) { RecurrenceEngine.validateRule(effectiveRule) }
    val previews = remember(effectiveRule, anchorDate, validationError) {
        if (validationError == null && !effectiveRule.isNullOrBlank()) {
            RecurrenceEngine.previewNextOccurrences(anchorDate, effectiveRule, limit = 3)
        } else emptyList()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 500.dp)
                .heightIn(max = 680.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("重复规则", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    RecurrenceEngine.PresetType.entries.forEach { preset ->
                        val isSelected = selectedPreset == preset
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedPreset = preset }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .testTag("recurrence_preset_${preset.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = { selectedPreset = preset }
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(preset.label, style = MaterialTheme.typography.bodyLarge)
                        }

                        if (isSelected) {
                            when (preset) {
                                RecurrenceEngine.PresetType.WEEKLY -> {
                                    RecurrenceConfigBox {
                                        Text("选择每周重复日", style = MaterialTheme.typography.labelLarge)
                                        WeekdayMultiSelectRow(
                                            selectedDays = weeklyDays,
                                            onToggle = { dow ->
                                                weeklyDays = if (dow in weeklyDays) {
                                                    if (weeklyDays.size > 1) weeklyDays - dow else weeklyDays
                                                } else {
                                                    weeklyDays + dow
                                                }
                                            }
                                        )
                                    }
                                }
                                RecurrenceEngine.PresetType.MONTHLY -> {
                                    RecurrenceConfigBox {
                                        Text(
                                            "选择每月日期（第 ${monthlyDay} 日）",
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                        MonthDayGridSelector(
                                            selectedDay = monthlyDay,
                                            onSelectDay = { monthlyDay = it }
                                        )
                                    }
                                }
                                RecurrenceEngine.PresetType.YEARLY -> {
                                    val maxD = RecurrenceEngine.maxSolarDayForMonth(yearlyFixedMonth)
                                    RecurrenceConfigBox {
                                        Text("选择每年日期", style = MaterialTheme.typography.labelLarge)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            VerticalStepperCard(
                                                label = "月份",
                                                display = "${yearlyFixedMonth}月",
                                                onMinus = {
                                                    yearlyFixedMonth = if (yearlyFixedMonth <= 1) 12 else yearlyFixedMonth - 1
                                                    yearlyFixedDay = yearlyFixedDay.coerceAtMost(RecurrenceEngine.maxSolarDayForMonth(yearlyFixedMonth))
                                                },
                                                onPlus = {
                                                    yearlyFixedMonth = if (yearlyFixedMonth >= 12) 1 else yearlyFixedMonth + 1
                                                    yearlyFixedDay = yearlyFixedDay.coerceAtMost(RecurrenceEngine.maxSolarDayForMonth(yearlyFixedMonth))
                                                },
                                                modifier = Modifier.weight(1f)
                                            )
                                            VerticalStepperCard(
                                                label = "日期",
                                                display = "${yearlyFixedDay}日",
                                                onMinus = {
                                                    yearlyFixedDay = if (yearlyFixedDay <= 1) maxD else yearlyFixedDay - 1
                                                },
                                                onPlus = {
                                                    yearlyFixedDay = if (yearlyFixedDay >= maxD) 1 else yearlyFixedDay + 1
                                                },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                                RecurrenceEngine.PresetType.YEARLY_NTH_WEEKDAY -> {
                                    RecurrenceConfigBox {
                                        Text("设置每年第 N 个星期 X", style = MaterialTheme.typography.labelLarge)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            VerticalStepperCard(
                                                label = "月份",
                                                display = "${yearlyMonth}月",
                                                onMinus = { yearlyMonth = if (yearlyMonth <= 1) 12 else yearlyMonth - 1 },
                                                onPlus = { yearlyMonth = if (yearlyMonth >= 12) 1 else yearlyMonth + 1 },
                                                modifier = Modifier.weight(1f)
                                            )
                                            VerticalStepperCard(
                                                label = "序位",
                                                display = if (yearlyNth == -1) "最后一个" else "第${yearlyNth}个",
                                                onMinus = {
                                                    yearlyNth = when (yearlyNth) {
                                                        1 -> -1
                                                        -1 -> 4
                                                        else -> yearlyNth - 1
                                                    }
                                                },
                                                onPlus = {
                                                    yearlyNth = when (yearlyNth) {
                                                        4 -> -1
                                                        -1 -> 1
                                                        else -> yearlyNth + 1
                                                    }
                                                },
                                                modifier = Modifier.weight(1f)
                                            )
                                            VerticalStepperCard(
                                                label = "星期",
                                                display = DateTimeUtil.weekdayFullCn(yearlyWeekday),
                                                onMinus = { yearlyWeekday = if (yearlyWeekday <= 1) 7 else yearlyWeekday - 1 },
                                                onPlus = { yearlyWeekday = if (yearlyWeekday >= 7) 1 else yearlyWeekday + 1 },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                                RecurrenceEngine.PresetType.LUNAR_YEARLY -> {
                                    RecurrenceConfigBox {
                                        Text("选择农历月日", style = MaterialTheme.typography.labelLarge)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            VerticalStepperCard(
                                                label = "农历月",
                                                display = LunarCalendar.monthNameCn(lunarMonth),
                                                onMinus = { lunarMonth = if (lunarMonth <= 1) 12 else lunarMonth - 1 },
                                                onPlus = { lunarMonth = if (lunarMonth >= 12) 1 else lunarMonth + 1 },
                                                modifier = Modifier.weight(1f)
                                            )
                                            VerticalStepperCard(
                                                label = "农历日",
                                                display = LunarCalendar.dayNameCn(lunarDay),
                                                onMinus = { lunarDay = if (lunarDay <= 1) 30 else lunarDay - 1 },
                                                onPlus = { lunarDay = if (lunarDay >= 30) 1 else lunarDay + 1 },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        RecurrenceEndConditionSection(
                                            tagPrefix = "lunar",
                                            endMode = lunarEndMode,
                                            count = lunarCount,
                                            until = lunarUntil,
                                            onSelectEndMode = { lunarEndMode = it },
                                            onDecrementCount = { if (lunarCount > 1) lunarCount-- },
                                            onIncrementCount = { if (lunarCount < 999) lunarCount++ },
                                            onPickUntilDate = { untilPickerTarget = 2 }
                                        )
                                    }
                                }
                                RecurrenceEngine.PresetType.LUNAR_MONTHLY -> {
                                    RecurrenceConfigBox {
                                        Text("选择农历每月日期", style = MaterialTheme.typography.labelLarge)
                                        VerticalStepperCard(
                                            label = "农历日",
                                            display = LunarCalendar.dayNameCn(lunarDay),
                                            onMinus = { lunarDay = if (lunarDay <= 1) 30 else lunarDay - 1 },
                                            onPlus = { lunarDay = if (lunarDay >= 30) 1 else lunarDay + 1 },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        RecurrenceEndConditionSection(
                                            tagPrefix = "lunar_monthly",
                                            endMode = lunarEndMode,
                                            count = lunarCount,
                                            until = lunarUntil,
                                            onSelectEndMode = { lunarEndMode = it },
                                            onDecrementCount = { if (lunarCount > 1) lunarCount-- },
                                            onIncrementCount = { if (lunarCount < 999) lunarCount++ },
                                            onPickUntilDate = { untilPickerTarget = 2 }
                                        )
                                    }
                                }
                                RecurrenceEngine.PresetType.CUSTOM -> {
                                    val unitDisplay = when (customFreq) {
                                        "DAILY" -> "天"
                                        "WEEKLY" -> "周"
                                        "MONTHLY" -> "个月"
                                        else -> "年"
                                    }
                                    RecurrenceConfigBox {
                                        Text("重复间隔与单位", style = MaterialTheme.typography.labelLarge)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            VerticalStepperCard(
                                                label = "间隔",
                                                display = "每${customInterval}${unitDisplay}",
                                                onMinus = { if (customInterval > 1) customInterval-- },
                                                onPlus = { if (customInterval < 99) customInterval++ },
                                                minusEnabled = customInterval > 1,
                                                plusEnabled = customInterval < 99,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Column(
                                                modifier = Modifier.weight(1.25f),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                val unitOptions = listOf(
                                                    "DAILY" to "天",
                                                    "WEEKLY" to "周",
                                                    "MONTHLY" to "月",
                                                    "YEARLY" to "年"
                                                )
                                                unitOptions.chunked(2).forEach { pair ->
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        pair.forEach { (freqKey, label) ->
                                                            val sel = customFreq == freqKey
                                                            Surface(
                                                                onClick = { customFreq = freqKey },
                                                                shape = RoundedCornerShape(12.dp),
                                                                color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .height(44.dp)
                                                                    .testTag("custom_freq_${freqKey.lowercase()}")
                                                            ) {
                                                                Box(contentAlignment = Alignment.Center) {
                                                                    Text(
                                                                        text = label,
                                                                        style = MaterialTheme.typography.labelLarge,
                                                                        fontWeight = FontWeight.SemiBold,
                                                                        color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        when (customFreq) {
                                            "WEEKLY" -> {
                                                Text("重复星期", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                WeekdayMultiSelectRow(
                                                    selectedDays = customWeeklyDays,
                                                    onToggle = { dow ->
                                                        customWeeklyDays = if (dow in customWeeklyDays) {
                                                            if (customWeeklyDays.size > 1) customWeeklyDays - dow else customWeeklyDays
                                                        } else {
                                                            customWeeklyDays + dow
                                                        }
                                                    }
                                                )
                                            }
                                            "MONTHLY" -> {
                                                Text(
                                                    "重复日期（每月第 ${customMonthlyDay} 日）",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                MonthDayGridSelector(
                                                    selectedDay = customMonthlyDay,
                                                    onSelectDay = { customMonthlyDay = it }
                                                )
                                            }
                                            "YEARLY" -> {
                                                val maxD = RecurrenceEngine.maxSolarDayForMonth(customYearlyMonth)
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    VerticalStepperCard(
                                                        label = "月份",
                                                        display = "${customYearlyMonth}月",
                                                        onMinus = {
                                                            customYearlyMonth = if (customYearlyMonth <= 1) 12 else customYearlyMonth - 1
                                                            customYearlyDay = customYearlyDay.coerceAtMost(RecurrenceEngine.maxSolarDayForMonth(customYearlyMonth))
                                                        },
                                                        onPlus = {
                                                            customYearlyMonth = if (customYearlyMonth >= 12) 1 else customYearlyMonth + 1
                                                            customYearlyDay = customYearlyDay.coerceAtMost(RecurrenceEngine.maxSolarDayForMonth(customYearlyMonth))
                                                        },
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    VerticalStepperCard(
                                                        label = "日期",
                                                        display = "${customYearlyDay}日",
                                                        onMinus = { customYearlyDay = if (customYearlyDay <= 1) maxD else customYearlyDay - 1 },
                                                        onPlus = { customYearlyDay = if (customYearlyDay >= maxD) 1 else customYearlyDay + 1 },
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                            }
                                        }

                                        RecurrenceEndConditionSection(
                                            tagPrefix = "custom",
                                            endMode = customEndMode,
                                            count = customCount,
                                            until = customUntil,
                                            onSelectEndMode = { customEndMode = it },
                                            onDecrementCount = { if (customCount > 1) customCount-- },
                                            onIncrementCount = { if (customCount < 999) customCount++ },
                                            onPickUntilDate = { untilPickerTarget = 1 }
                                        )
                                    }
                                }
                                else -> Unit
                            }
                        }
                    }

                    if (previews.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    "未来 3 次预览（${RecurrenceEngine.humanSummary(effectiveRule)}）",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    previews.joinToString("  ·  ") { "${it.toIsoString()} (${it.dayOfWeekShortCn()})" },
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("取消") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = validationError == null,
                        onClick = { onConfirm(effectiveRule) },
                        modifier = Modifier.testTag("recurrence_confirm_button")
                    ) {
                        Text("应用")
                    }
                }
            }
        }
    }

    if (untilPickerTarget != 0) {
        val initialUntil = if (untilPickerTarget == 2) lunarUntil else customUntil
        WheelDateTimePickerDialog(
            title = "选择重复截止日期",
            initialMillis = initialUntil.toStartOfDayMillis(),
            isAllDay = true,
            showAllDayToggle = false,
            onDismiss = { untilPickerTarget = 0 },
            onConfirm = { millis, _ ->
                val picked = DateTimeUtil.fromMillis(millis)
                if (untilPickerTarget == 2) {
                    lunarUntil = picked
                } else {
                    customUntil = picked
                }
                untilPickerTarget = 0
            }
        )
    }
}

@Composable
private fun RecurrenceEndConditionSection(
    tagPrefix: String,
    endMode: Int,
    count: Int,
    until: DateYmd,
    onSelectEndMode: (Int) -> Unit,
    onDecrementCount: () -> Unit,
    onIncrementCount: () -> Unit,
    onPickUntilDate: () -> Unit
) {
    Text("结束条件", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        listOf(0 to "永不结束", 1 to "按次数", 2 to "截止日期").forEach { (modeIdx, lbl) ->
            val sel = endMode == modeIdx
            Surface(
                onClick = { onSelectEndMode(modeIdx) },
                shape = RoundedCornerShape(10.dp),
                color = if (sel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("${tagPrefix}_end_mode_$modeIdx")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                    Text(
                        text = lbl,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        color = if (sel) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (endMode == 1) {
        VerticalStepperCard(
            label = "重复总次数",
            display = "共 ${count} 次",
            onMinus = onDecrementCount,
            onPlus = onIncrementCount,
            minusEnabled = count > 1,
            plusEnabled = count < 999,
            modifier = Modifier.fillMaxWidth()
        )
    } else if (endMode == 2) {
        Surface(
            onClick = onPickUntilDate,
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("${tagPrefix}_until_date_btn")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "截止日期",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = until.toIsoString(),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun RecurrenceConfigBox(
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 6.dp, top = 2.dp, bottom = 6.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

@Composable
private fun VerticalStepperCard(
    label: String,
    display: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
    minusEnabled: Boolean = true,
    plusEnabled: Boolean = true
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Surface(
                onClick = onPlus,
                enabled = plusEnabled,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "＋",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (plusEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 30.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = display,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center
                )
            }
            Surface(
                onClick = onMinus,
                enabled = minusEnabled,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "−",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (minusEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                    )
                }
            }
        }
    }
}

@Composable
private fun WeekdayMultiSelectRow(
    selectedDays: Set<Int>,
    onToggle: (Int) -> Unit
) {
    val labels = listOf(1 to "一", 2 to "二", 3 to "三", 4 to "四", 5 to "五", 6 to "六", 7 to "日")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        labels.forEach { (dow, text) ->
            val sel = dow in selectedDays
            Surface(
                onClick = { onToggle(dow) },
                shape = RoundedCornerShape(10.dp),
                color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .testTag("recurrence_weekday_$dow")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthDayGridSelector(
    selectedDay: Int,
    onSelectDay: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        (1..31).chunked(7).forEach { rowDays ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                rowDays.forEach { dayNum ->
                    val sel = dayNum == selectedDay
                    Surface(
                        onClick = { onSelectDay(dayNum) },
                        shape = RoundedCornerShape(9.dp),
                        color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .testTag("recurrence_monthday_$dayNum")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "$dayNum",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                repeat(7 - rowDays.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun StepperPill(
    label: String,
    display: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
    minusEnabled: Boolean = true,
    plusEnabled: Boolean = true,
    onValueClick: (() -> Unit)? = null,
    minusTestTag: String? = null,
    plusTestTag: String? = null,
    valueTestTag: String? = null
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        TextButton(
            onClick = onMinus,
            enabled = minusEnabled,
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier
                .size(34.dp)
                .then(if (minusTestTag != null) Modifier.testTag(minusTestTag) else Modifier)
        ) {
            Text("−")
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .then(
                    if (onValueClick != null) Modifier.clickable(onClick = onValueClick) else Modifier
                )
                .then(if (valueTestTag != null) Modifier.testTag(valueTestTag) else Modifier)
                .padding(vertical = 2.dp)
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                display,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
        TextButton(
            onClick = onPlus,
            enabled = plusEnabled,
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier
                .size(34.dp)
                .then(if (plusTestTag != null) Modifier.testTag(plusTestTag) else Modifier)
        ) {
            Text("＋")
        }
    }
}

/**
 * Reusable unsaved-changes guard for editor screens.
 * Intercepts system Back when [hasUnsavedChanges] is true and shows a consistent discard dialog.
 */
@Composable
fun UnsavedChangesGuard(
    hasUnsavedChanges: Boolean,
    showDialog: Boolean,
    onShowDialog: () -> Unit,
    onDismissDialog: () -> Unit,
    onConfirmDiscard: () -> Unit,
    title: String = "放弃未保存的更改？",
    message: String = "当前页面有尚未保存的修改，直接离开将丢失这些更改。"
) {
    BackHandler(enabled = hasUnsavedChanges && !showDialog) {
        onShowDialog()
    }
    if (showDialog) {
        AlertDialog(
            onDismissRequest = onDismissDialog,
            title = { Text(title) },
            text = { Text(message) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDismissDialog()
                        onConfirmDiscard()
                    },
                    modifier = Modifier.testTag("unsaved_discard_confirm_btn")
                ) {
                    Text("放弃更改", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissDialog,
                    modifier = Modifier.testTag("unsaved_continue_edit_btn")
                ) {
                    Text("继续编辑")
                }
            }
        )
    }
}

@Composable
fun ColorDotPickerRow(
    colors: List<Long>,
    selectedColor: Long?,
    includeDefaultOption: Boolean = false,
    onSelect: (Long?) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        if (includeDefaultOption) {
            val isSel = selectedColor == null
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (isSel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable { onSelect(null) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "默",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSel) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        colors.forEach { argb ->
            val isSel = selectedColor == argb
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(argb))
                    .clickable { onSelect(argb) },
                contentAlignment = Alignment.Center
            ) {
                if (isSel) {
                    Icon(Icons.Default.Check, contentDescription = "已选颜色", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    subtitle: String = "",
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = androidx.compose.animation.core.rememberInfiniteTransition(label = "empty_float")
    val floatY by infiniteTransition.animateFloat(
        initialValue = -4f,
        targetValue = 4f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(2400, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "float_y"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 44.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.offset(y = floatY.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.06f))
            )
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.62f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        if (subtitle.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(18.dp))
            FilledTonalButton(
                onClick = onAction,
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(actionLabel)
            }
        }
    }
}

/**
 * Fixes U-08: Highlights matching keywords inside search result titles and snippets.
 */
@Composable
fun HighlightText(
    text: String,
    keyword: String,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyLarge,
    maxLines: Int = 2
) {
    val highlightColor = MaterialTheme.colorScheme.primaryContainer
    val highlightTextColor = MaterialTheme.colorScheme.onPrimaryContainer
    val annotated = remember(text, keyword, highlightColor, highlightTextColor) {
        val q = keyword.trim()
        if (q.isEmpty()) {
            buildAnnotatedString { append(text) }
        } else {
            buildAnnotatedString {
                val lowerText = text.lowercase()
                val lowerQ = q.lowercase()
                var start = 0
                while (start < text.length) {
                    val idx = lowerText.indexOf(lowerQ, start)
                    if (idx < 0) {
                        append(text.substring(start))
                        break
                    }
                    if (idx > start) append(text.substring(start, idx))
                    withStyle(SpanStyle(background = highlightColor, color = highlightTextColor, fontWeight = FontWeight.SemiBold)) {
                        append(text.substring(idx, idx + q.length))
                    }
                    start = idx + q.length
                }
            }
        }
    }
    Text(annotated, style = style, maxLines = maxLines)
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String = "确认",
    isDestructive: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = if (isDestructive) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                else ButtonDefaults.buttonColors()
            ) {
                Text(confirmText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
fun SimpleInputDialog(
    title: String,
    label: String,
    initialValue: String = "",
    placeholder: String = "",
    confirmText: String = "保存",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var value by remember(initialValue) { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text(label) },
                placeholder = if (placeholder.isNotEmpty()) {{ Text(placeholder) }} else null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                enabled = value.trim().isNotEmpty(),
                onClick = { onConfirm(value.trim()) }
            ) { Text(confirmText) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
