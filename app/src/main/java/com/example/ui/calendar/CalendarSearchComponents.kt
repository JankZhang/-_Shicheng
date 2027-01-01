package com.example.ui.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.core.DateTimeUtil
import com.example.core.DateYmd
import com.example.core.RecurrenceEngine
import com.example.data.local.CalendarEventEntity
import com.example.data.local.TaskEntity
import com.example.data.local.TaskPriority
import com.example.data.local.TaskQuadrant
import com.example.data.local.TaskStatus
import com.example.ui.components.EditorialSurfaceCard
import com.example.ui.components.EmptyStateView
import kotlin.math.abs

enum class CalendarSearchScope(val label: String) {
    ALL("全部"),
    EVENTS("日程"),
    TASKS("任务")
}

enum class CalendarDateFilter(val label: String) {
    ALL_DATES("全部日期"),
    SELECTED_DATE("仅选中日")
}

sealed interface CalendarSearchResultItem {
    val stableKey: String
    val displayDate: DateYmd?
    val sortMillis: Long

    @Immutable
    data class EventItem(
        val event: CalendarEventEntity,
        override val displayDate: DateYmd,
        val startMillis: Long,
        val endMillis: Long,
        val matchHint: String?
    ) : CalendarSearchResultItem {
        override val stableKey: String = "ev_${event.id}_${displayDate.toIsoString()}"
        override val sortMillis: Long = startMillis
    }

    @Immutable
    data class TaskItem(
        val task: TaskEntity,
        override val displayDate: DateYmd?,
        val matchHint: String?
    ) : CalendarSearchResultItem {
        override val stableKey: String = "tk_${task.id}"
        override val sortMillis: Long = task.dueAt ?: Long.MAX_VALUE
    }
}

@Immutable
data class CalendarSearchDateGroup(
    val date: DateYmd?,
    val items: List<CalendarSearchResultItem>
)

/**
 * Pure search engine for Calendar events & tasks supporting keyword matching,
 * multi-token queries (e.g. "11/28 会议"), relative/explicit date tokens,
 * recurring event occurrence lookup, and selected-date scoping.
 */
object CalendarSearchEngine {
    private val YMD_REGEX = Regex("""^(\d{4})[-/.年](\d{1,2})[-/.月](\d{1,2})日?$""")
    private val MD_REGEX = Regex("""^(\d{1,2})[-/.月](\d{1,2})日?$""")
    private val WHITESPACE_REGEX = Regex("""\s+""")

    fun parseDateToken(token: String, today: DateYmd): DateYmd? {
        val t = token.trim()
        if (t.isEmpty()) return null
        when (t) {
            "今天", "今日" -> return today
            "明天", "明日" -> return today.plusDays(1)
            "后天" -> return today.plusDays(2)
            "昨天", "昨日" -> return today.plusDays(-1)
            "前天" -> return today.plusDays(-2)
        }
        YMD_REGEX.matchEntire(t)?.let { m ->
            val y = m.groupValues[1].toIntOrNull() ?: return null
            val mo = m.groupValues[2].toIntOrNull() ?: return null
            val d = m.groupValues[3].toIntOrNull() ?: return null
            if (mo in 1..12 && d in 1..DateTimeUtil.daysInMonth(y, mo)) {
                return DateYmd(y, mo, d)
            }
        }
        MD_REGEX.matchEntire(t)?.let { m ->
            val mo = m.groupValues[1].toIntOrNull() ?: return null
            val d = m.groupValues[2].toIntOrNull() ?: return null
            if (mo in 1..12 && d in 1..DateTimeUtil.daysInMonth(today.year, mo)) {
                return DateYmd(today.year, mo, d)
            }
        }
        return null
    }

    fun search(
        query: String,
        events: List<CalendarEventEntity>,
        tasks: List<TaskEntity>,
        scope: CalendarSearchScope = CalendarSearchScope.ALL,
        dateFilter: CalendarDateFilter = CalendarDateFilter.ALL_DATES,
        selectedDate: DateYmd,
        today: DateYmd = DateTimeUtil.today()
    ): List<CalendarSearchDateGroup> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()

        val rawTokens = trimmed.split(WHITESPACE_REGEX).filter { it.isNotBlank() }
        val parsedDatesSet = LinkedHashSet<DateYmd>()
        val textTokens = ArrayList<String>(rawTokens.size)
        val nonDateTextTokens = ArrayList<String>(rawTokens.size)
        for (tok in rawTokens) {
            val parsed = parseDateToken(tok, today)
            if (parsed != null) {
                parsedDatesSet.add(parsed)
            } else {
                val lower = tok.lowercase()
                textTokens.add(lower)
                if (!canMatchDateIndex(lower)) {
                    nonDateTextTokens.add(lower)
                }
            }
        }
        val parsedDates = parsedDatesSet.toList()

        val results = mutableListOf<CalendarSearchResultItem>()

        if (scope == CalendarSearchScope.ALL || scope == CalendarSearchScope.EVENTS) {
            val conflictingDateFilter = dateFilter == CalendarDateFilter.SELECTED_DATE &&
                parsedDates.isNotEmpty() &&
                parsedDates.any { it != selectedDate }
            val targetDateConstraint: DateYmd? = when {
                dateFilter == CalendarDateFilter.SELECTED_DATE -> selectedDate
                parsedDates.size == 1 -> parsedDates.first()
                else -> null
            }

            if (!conflictingDateFilter) events.asSequence()
                .filter { !it.isTrashed && !com.example.core.TimeboxEventUtil.isTaskTimeboxEvent(it) }
                .forEach { ev ->
                    if (nonDateTextTokens.isNotEmpty()) {
                        var allNonDateMatched = true
                        for (tok in nonDateTextTokens) {
                            if (!ev.title.contains(tok, ignoreCase = true) &&
                                !ev.notes.contains(tok, ignoreCase = true) &&
                                !ev.location.contains(tok, ignoreCase = true)
                            ) {
                                allNonDateMatched = false
                                break
                            }
                        }
                        if (!allNonDateMatched) return@forEach
                    }

                    val anchorDate = DateTimeUtil.fromMillis(ev.startTime)
                    val effectiveEndMs = if (!ev.isAllDay && ev.endTime > ev.startTime) ev.endTime - 1L else ev.endTime
                    val endDate = DateTimeUtil.fromMillis(effectiveEndMs).let { if (it < anchorDate) anchorDate else it }

                    val matchedPair: Pair<DateYmd, Pair<Long, Long>>? = if (targetDateConstraint != null) {
                        resolveEventOccurrence(ev, targetDateConstraint)?.let { targetDateConstraint to it }
                    } else if (parsedDates.isNotEmpty()) {
                        // Must match all parsed date tokens (usually 1)
                        val firstDate = parsedDates.first()
                        val firstRange = resolveEventOccurrence(ev, firstDate)
                        if (firstRange != null && parsedDates.drop(1).all { resolveEventOccurrence(ev, it) != null }) {
                            firstDate to firstRange
                        } else null
                    } else {
                        val repDate = resolveRepresentativeEventDate(ev, anchorDate, endDate, today)
                        repDate?.let { d ->
                            resolveEventOccurrence(ev, d)?.let { d to it }
                        }
                    }

                    if (matchedPair != null) {
                        val (matchedOccurrenceDate, occRange) = matchedPair
                        if (dateFilter == CalendarDateFilter.SELECTED_DATE && matchedOccurrenceDate != selectedDate) {
                            return@forEach
                        }
                        val allTextMatched = if (textTokens.size == nonDateTextTokens.size) {
                            true
                        } else {
                            val dateStrings = buildDateSearchIndex(matchedOccurrenceDate)
                            textTokens.all { tok ->
                                ev.title.contains(tok, ignoreCase = true) ||
                                    ev.notes.contains(tok, ignoreCase = true) ||
                                    ev.location.contains(tok, ignoreCase = true) ||
                                    dateStrings.contains(tok)
                            }
                        }
                        if (allTextMatched) {
                            val sMs = occRange.first
                            val eMs = occRange.second
                            val hint = buildEventMatchHint(ev, textTokens)
                            results.add(
                                CalendarSearchResultItem.EventItem(
                                    event = ev,
                                    displayDate = matchedOccurrenceDate,
                                    startMillis = sMs,
                                    endMillis = eMs,
                                    matchHint = hint
                                )
                            )
                        }
                    }
                }
        }

        if (scope == CalendarSearchScope.ALL || scope == CalendarSearchScope.TASKS) {
            tasks.asSequence()
                .filter {
                    it.status != TaskStatus.TRASHED &&
                        it.status != TaskStatus.PURGED_HIDDEN &&
                        it.status != TaskStatus.ARCHIVED &&
                        !it.isNote
                }
                .forEach { task ->
                    if (nonDateTextTokens.isNotEmpty()) {
                        var allNonDateMatched = true
                        for (tok in nonDateTextTokens) {
                            if (!task.title.contains(tok, ignoreCase = true) &&
                                !task.content.contains(tok, ignoreCase = true) &&
                                !task.tagsCsv.contains(tok, ignoreCase = true)
                            ) {
                                allNonDateMatched = false
                                break
                            }
                        }
                        if (!allNonDateMatched) return@forEach
                    }

                    val dueDate = task.dueAt?.let { DateTimeUtil.fromMillis(it) }
                    if (dateFilter == CalendarDateFilter.SELECTED_DATE && dueDate != selectedDate) {
                        return@forEach
                    }
                    if (parsedDates.isNotEmpty() && (dueDate == null || parsedDates.any { it != dueDate })) {
                        return@forEach
                    }
                    val allTextMatched = if (textTokens.size == nonDateTextTokens.size) {
                        true
                    } else {
                        val dateStrings = dueDate?.let { buildDateSearchIndex(it) }.orEmpty()
                        textTokens.all { tok ->
                            task.title.contains(tok, ignoreCase = true) ||
                                task.content.contains(tok, ignoreCase = true) ||
                                task.tagsCsv.contains(tok, ignoreCase = true) ||
                                dateStrings.contains(tok)
                        }
                    }
                    if (allTextMatched) {
                        val hint = buildTaskMatchHint(task, textTokens)
                        results.add(
                            CalendarSearchResultItem.TaskItem(
                                task = task,
                                displayDate = dueDate,
                                matchHint = hint
                            )
                        )
                    }
                }
        }

        // Group by date: today & upcoming dates first (ascending), then past dates (descending), then undated tasks
        val grouped = results.groupBy { it.displayDate }
        val sortedDates = grouped.keys.sortedWith(
            compareBy<DateYmd?>(
                { d ->
                    when {
                        d == null -> 2
                        d >= today -> 0
                        else -> 1
                    }
                },
                { d ->
                    when {
                        d == null -> Long.MAX_VALUE
                        d >= today -> d.toEpochDay()
                        else -> -d.toEpochDay()
                    }
                }
            )
        )

        return sortedDates.map { d ->
            val itemsForDate = grouped[d].orEmpty().sortedWith(
                compareBy<CalendarSearchResultItem>(
                    { if (it is CalendarSearchResultItem.EventItem) 0 else 1 },
                    { it.sortMillis }
                )
            )
            CalendarSearchDateGroup(date = d, items = itemsForDate)
        }
    }

    private fun resolveEventOccurrence(ev: CalendarEventEntity, target: DateYmd): Pair<Long, Long>? {
        return RecurrenceEngine.resolveEventOccurrenceOnDate(
            startTime = ev.startTime,
            endTime = ev.endTime,
            isAllDay = ev.isAllDay,
            recurrenceRule = ev.recurrenceRule,
            exceptionDatesCsv = ev.exceptionDatesCsv,
            targetDate = target
        )
    }

    private fun resolveRepresentativeEventDate(
        ev: CalendarEventEntity,
        anchorDate: DateYmd,
        endDate: DateYmd,
        today: DateYmd
    ): DateYmd? {
        if (ev.recurrenceRule.isNullOrBlank()) {
            return if (today in anchorDate..endDate) today else anchorDate
        }
        if (resolveEventOccurrence(ev, today) != null) return today
        val exceptions = RecurrenceEngine.parseExceptions(ev.exceptionDatesCsv).toSet()
        val upcoming = RecurrenceEngine.expand(anchorDate, ev.recurrenceRule, exceptions, today, today.plusDays(180), maxResults = 1)
        if (upcoming.isNotEmpty()) return upcoming.first()
        val recent = RecurrenceEngine.expand(anchorDate, ev.recurrenceRule, exceptions, today.plusDays(-180), today)
        if (recent.isNotEmpty()) return recent.last()
        val futureFar = RecurrenceEngine.expand(anchorDate, ev.recurrenceRule, exceptions, today.plusDays(181), today.plusDays(3650), maxResults = 1)
        if (futureFar.isNotEmpty()) return futureFar.first()
        if (anchorDate < today.plusDays(-180)) {
            val pastFar = RecurrenceEngine.expand(anchorDate, ev.recurrenceRule, exceptions, anchorDate, today.plusDays(-181))
            if (pastFar.isNotEmpty()) return pastFar.last()
        }
        return null
    }

    private fun canMatchDateIndex(token: String): Boolean {
        if (token.isEmpty()) return false
        for (i in token.indices) {
            val ch = token[i]
            if (ch !in '0'..'9' && ch != '-' && ch != '/' && ch != '年' && ch != '月' && ch != '日') {
                return false
            }
        }
        return true
    }

    private fun buildDateSearchIndex(date: DateYmd): String {
        return "${date.toIsoString()} ${date.month}/${date.day} ${date.month}-${date.day} ${date.month}月${date.day}日 ${date.year}年${date.month}月${date.day}日"
    }

    private fun buildEventMatchHint(ev: CalendarEventEntity, tokens: List<String>): String? {
        if (ev.location.isNotBlank() && (tokens.isEmpty() || tokens.any { ev.location.lowercase().contains(it) })) {
            return ev.location
        }
        if (ev.notes.isNotBlank()) {
            return ev.notes.replace('\n', ' ').take(60)
        }
        return if (ev.location.isNotBlank()) ev.location else null
    }

    private fun buildTaskMatchHint(task: TaskEntity, tokens: List<String>): String? {
        val tags = task.tagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (tags.isNotEmpty() && tokens.any { tok -> tags.any { it.lowercase().contains(tok) } }) {
            return tags.joinToString(" ") { "#$it" }
        }
        if (task.content.isNotBlank()) {
            return task.content.replace('\n', ' ').take(60)
        }
        return if (tags.isNotEmpty()) tags.joinToString(" ") { "#$it" } else null
    }

    fun highlightTerms(text: String, query: String, highlightColor: Color, highlightBg: Color): AnnotatedString {
        val terms = query.trim().split(WHITESPACE_REGEX).filter { it.isNotBlank() }
        if (terms.isEmpty() || text.isEmpty()) return AnnotatedString(text)
        val lower = text.lowercase()
        val ranges = mutableListOf<IntRange>()
        terms.forEach { term ->
            val needle = term.lowercase()
            var start = 0
            while (start < lower.length) {
                val idx = lower.indexOf(needle, start)
                if (idx < 0) break
                ranges.add(idx until (idx + needle.length))
                start = idx + needle.length
            }
        }
        if (ranges.isEmpty()) return AnnotatedString(text)
        // Merge overlapping ranges
        val sorted = ranges.sortedBy { it.first }
        val merged = mutableListOf<IntRange>()
        for (r in sorted) {
            val prev = merged.lastOrNull()
            if (prev != null && r.first <= prev.last + 1) {
                merged[merged.lastIndex] = prev.first..maxOf(prev.last, r.last)
            } else {
                merged.add(r)
            }
        }
        return buildAnnotatedString {
            var cursor = 0
            for (r in merged) {
                if (cursor < r.first) {
                    append(text.substring(cursor, r.first))
                }
                withStyle(
                    SpanStyle(
                        color = highlightColor,
                        background = highlightBg,
                        fontWeight = FontWeight.Bold
                    )
                ) {
                    append(text.substring(r.first, (r.last + 1).coerceAtMost(text.length)))
                }
                cursor = (r.last + 1).coerceAtMost(text.length)
            }
            if (cursor < text.length) {
                append(text.substring(cursor))
            }
        }
    }
}

@Composable
fun CalendarSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val isActive = query.isNotBlank()

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp),
        shape = RoundedCornerShape(14.dp),
        color = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f) else com.example.ui.theme.LocalShichengAtmosphere.current.tonalPillBg
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "搜索日历",
                tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp)
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = "搜索日程、任务或日期（如 11/28、开会）",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calendar_search_input")
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = {
                        onClear()
                        focusManager.clearFocus()
                    },
                    modifier = Modifier
                        .testTag("calendar_search_clear")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "清空搜索",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun CalendarSearchResultsPane(
    query: String,
    groups: List<CalendarSearchDateGroup>,
    scope: CalendarSearchScope,
    dateFilter: CalendarDateFilter,
    selectedDate: DateYmd,
    today: DateYmd,
    onScopeChange: (CalendarSearchScope) -> Unit,
    onDateFilterChange: (CalendarDateFilter) -> Unit,
    onJumpToDate: (DateYmd) -> Unit,
    onClickEvent: (CalendarEventEntity, DateYmd, Long, Long) -> Unit,
    onClickTask: (Long) -> Unit,
    onClearSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val totalCount = remember(groups) { groups.sumOf { it.items.size } }
    val highlightColor = MaterialTheme.colorScheme.primary
    val highlightBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)

    Column(modifier = modifier.fillMaxSize()) {
        // Scope & Date filter strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CalendarSearchScope.entries.forEach { s ->
                FilterChip(
                    selected = scope == s,
                    onClick = { onScopeChange(s) },
                    label = { Text(s.label, style = MaterialTheme.typography.labelMedium) },
                    border = null,
                    colors = com.example.ui.theme.shichengTonalFilterChipColors(),
                    modifier = Modifier.testTag("calendar_search_scope_${s.name.lowercase()}")
                )
            }
            FilterChip(
                selected = dateFilter == CalendarDateFilter.SELECTED_DATE,
                onClick = {
                    onDateFilterChange(
                        if (dateFilter == CalendarDateFilter.SELECTED_DATE) {
                            CalendarDateFilter.ALL_DATES
                        } else {
                            CalendarDateFilter.SELECTED_DATE
                        }
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Default.CalendarToday,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                },
                label = {
                    Text(
                        "仅 ${selectedDate.month}/${selectedDate.day}",
                        style = MaterialTheme.typography.labelMedium
                    )
                },
                border = null,
                colors = com.example.ui.theme.shichengTonalFilterChipColors(),
                modifier = Modifier.testTag("calendar_search_selected_date_chip")
            )
        }

        if (groups.isEmpty()) {
            EmptyStateView(
                icon = Icons.Default.Search,
                title = "未找到匹配的日程或任务",
                subtitle = "",
                actionLabel = "清空搜索",
                onAction = onClearSearch,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("calendar_search_results_list"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "search_summary") {
                    Text(
                        text = "找到 $totalCount 条结果",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
                    )
                }

                groups.forEach { group ->
                    item(key = "hdr_${group.date?.toIsoString() ?: "undated"}") {
                        SearchDateGroupHeader(
                            date = group.date,
                            today = today,
                            count = group.items.size,
                            onJumpToDate = group.date?.let { d -> { onJumpToDate(d) } }
                        )
                    }

                    items(group.items, key = { it.stableKey }) { item ->
                        when (item) {
                            is CalendarSearchResultItem.EventItem -> {
                                val accent = item.event.colorArgb?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
                                val timeText = remember(item.event.isAllDay, item.startMillis, item.endMillis) {
                                    if (item.event.isAllDay) {
                                        "全天"
                                    } else {
                                        val sDate = DateTimeUtil.fromMillis(item.startMillis)
                                        val eDate = DateTimeUtil.fromMillis(if (item.endMillis > item.startMillis) item.endMillis - 1L else item.endMillis)
                                        val sHm = DateTimeUtil.timeFromMillis(item.startMillis).toHmString()
                                        val eHm = DateTimeUtil.timeFromMillis(item.endMillis).toHmString()
                                        if (sDate == eDate) {
                                            "$sHm – $eHm"
                                        } else {
                                            val endDay = DateTimeUtil.fromMillis(item.endMillis)
                                            "${sDate.month}/${sDate.day} $sHm – ${endDay.month}/${endDay.day} $eHm"
                                        }
                                    }
                                }
                                val highlightedEventTitle = remember(item.event.title, query, highlightColor, highlightBg) {
                                    CalendarSearchEngine.highlightTerms(item.event.title, query, highlightColor, highlightBg)
                                }
                                val highlightedEventHint = remember(item.matchHint, query, highlightColor, highlightBg) {
                                    item.matchHint?.takeIf { it.isNotBlank() }?.let {
                                        CalendarSearchEngine.highlightTerms(it, query, highlightColor, highlightBg)
                                    }
                                }
                                EditorialSurfaceCard(
                                    onClick = { onClickEvent(item.event, item.displayDate, item.startMillis, item.endMillis) },
                                    accentColor = accent,
                                    cornerRadius = 16.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, top = 11.dp, bottom = 11.dp, end = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(accent.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Event,
                                                contentDescription = null,
                                                tint = accent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = highlightedEventTitle,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = timeText,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = accent,
                                                    fontWeight = FontWeight.Medium
                                                )
                                                if (!item.event.recurrenceRule.isNullOrBlank()) {
                                                    Icon(
                                                        imageVector = Icons.Default.Repeat,
                                                        contentDescription = "重复日程",
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                }
                                                if (highlightedEventHint != null) {
                                                    if (item.event.location.isNotBlank() && item.matchHint == item.event.location) {
                                                        Icon(
                                                            imageVector = Icons.Default.LocationOn,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(13.dp)
                                                        )
                                                    }
                                                    Text(
                                                        text = highlightedEventHint,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                        IconButton(
                                            onClick = { onJumpToDate(item.displayDate) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.MyLocation,
                                                contentDescription = "在日历中定位到此日期",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            is CalendarSearchResultItem.TaskItem -> {
                                val isDone = item.task.status == TaskStatus.DONE
                                val accent = when (item.task.effectivePriority()) {
                                    TaskPriority.HIGH -> MaterialTheme.colorScheme.error
                                    TaskPriority.MEDIUM -> MaterialTheme.colorScheme.tertiary
                                    TaskPriority.LOW -> MaterialTheme.colorScheme.secondary
                                    else -> MaterialTheme.colorScheme.primary
                                }
                                val highlightedTaskTitle = remember(item.task.title, query, highlightColor, highlightBg) {
                                    CalendarSearchEngine.highlightTerms(item.task.title, query, highlightColor, highlightBg)
                                }
                                val highlightedTaskHint = remember(item.matchHint, query, highlightColor, highlightBg) {
                                    item.matchHint?.takeIf { it.isNotBlank() }?.let {
                                        CalendarSearchEngine.highlightTerms(it, query, highlightColor, highlightBg)
                                    }
                                }
                                val taskDueHmText = remember(item.task.dueAt, item.task.isAllDay) {
                                    if (item.task.dueAt != null && !item.task.isAllDay) {
                                        DateTimeUtil.timeFromMillis(item.task.dueAt).toHmString()
                                    } else null
                                }
                                EditorialSurfaceCard(
                                    onClick = { onClickTask(item.task.id) },
                                    cornerRadius = 16.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, top = 11.dp, bottom = 11.dp, end = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isDone) MaterialTheme.colorScheme.secondaryContainer
                                                    else accent.copy(alpha = 0.12f)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (isDone) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                                contentDescription = if (isDone) "已完成任务" else "待办任务",
                                                tint = if (isDone) MaterialTheme.colorScheme.secondary else accent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = highlightedTaskTitle,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                                                color = if (isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = if (isDone) "已完成任务" else "任务",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isDone) MaterialTheme.colorScheme.secondary else accent,
                                                    fontWeight = FontWeight.Medium
                                                )
                                                if (taskDueHmText != null) {
                                                    Text(
                                                        text = taskDueHmText,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                val effQ = item.task.effectiveQuadrant()
                                                if (effQ != TaskQuadrant.UNASSIGNED && effQ != TaskQuadrant.NORMAL) {
                                                    Text(
                                                        text = TaskQuadrant.label(effQ),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = accent
                                                    )
                                                }
                                                if (highlightedTaskHint != null) {
                                                    Text(
                                                        text = highlightedTaskHint,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                        if (item.displayDate != null) {
                                            IconButton(
                                                onClick = { onJumpToDate(item.displayDate) },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.MyLocation,
                                                    contentDescription = "在日历中定位到此日期",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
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
    }
}

@Composable
private fun SearchDateGroupHeader(
    date: DateYmd?,
    today: DateYmd,
    count: Int,
    onJumpToDate: (() -> Unit)?
) {
    val label = if (date == null) {
        "未设日期的任务"
    } else {
        val diffDays = DateTimeUtil.daysBetween(today, date)
        val rel = when (diffDays) {
            0 -> "今天"
            1 -> "明天"
            2 -> "后天"
            -1 -> "昨天"
            else -> if (abs(diffDays) <= 30) {
                if (diffDays > 0) "${diffDays}天后" else "${-diffDays}天前"
            } else null
        }
        val base = if (date.year == today.year) {
            "${date.month}月${date.day}日 ${DateTimeUtil.weekdayFullCn(date.dayOfWeekIso())}"
        } else {
            "${date.year}年${date.month}月${date.day}日 ${DateTimeUtil.weekdayFullCn(date.dayOfWeekIso())}"
        }
        if (rel != null) "$base · $rel" else base
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (date == today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "($count)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (onJumpToDate != null) {
            TextButton(
                onClick = onJumpToDate,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.height(30.dp)
            ) {
                Text("跳转该日", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
