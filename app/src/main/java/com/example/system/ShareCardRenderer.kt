package com.example.system

import android.content.Context
import android.content.Intent
import android.graphics.*
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.core.BadgeItem
import com.example.core.DateTimeUtil
import com.example.core.DateYmd
import com.example.data.local.TaskEntity
import com.example.data.local.TaskPriority
import com.example.data.local.TaskQuadrant
import com.example.data.local.TaskStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Generates crisp high-DPI share card PNGs asynchronously off the main thread and launches
 * Android share sheet via FileProvider.
 * Fixes B-13 (note rows display only 📝, never ☐ 📝) and enforces safe max-height cap to prevent OOM.
 */
object ShareCardRenderer {
    private const val WIDTH = 1080
    private const val PADDING = 72f
    private const val MAX_LIST_ROWS = 48
    private const val MAX_CACHED_SHARE_FILES = 8
    private const val SHARE_FILE_TTL_MS = 24L * 60L * 60L * 1000L

    private val shareScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val isRendering = AtomicBoolean(false)

    private val typefaceLock = Any()
    @Volatile
    private var typefacesLoaded = false
    @Volatile
    private var cachedKaitiBase: Typeface? = null
    @Volatile
    private var cachedKaitiBold: Typeface = Typeface.DEFAULT_BOLD

    private fun resolveKaitiTypefaces(context: Context): Pair<Typeface?, Typeface> {
        if (!typefacesLoaded) {
            synchronized(typefaceLock) {
                if (!typefacesLoaded) {
                    val base = runCatching {
                        androidx.core.content.res.ResourcesCompat.getFont(
                            context.applicationContext,
                            com.example.R.font.lxgw_wenkai
                        )
                    }.getOrNull()
                    cachedKaitiBase = base
                    cachedKaitiBold = if (base != null) {
                        Typeface.create(base, Typeface.BOLD)
                    } else {
                        Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    }
                    typefacesLoaded = true
                }
            }
        }
        return cachedKaitiBase to cachedKaitiBold
    }

    private fun ellipsizeToWidth(text: String, paint: Paint, maxWidthPx: Float): String {
        if (text.isEmpty() || maxWidthPx <= 0f) return ""
        val sanitized = text.replace('\n', ' ').replace('\r', ' ')
        if (paint.measureText(sanitized) <= maxWidthPx) return sanitized
        val ellipsis = "…"
        val avail = (maxWidthPx - paint.measureText(ellipsis)).coerceAtLeast(0f)
        val count = paint.breakText(sanitized, true, avail, null)
        if (count <= 0) return ellipsis
        val safeCount = if (count < sanitized.length && Character.isHighSurrogate(sanitized[count - 1])) {
            (count - 1).coerceAtLeast(0)
        } else {
            count
        }
        return sanitized.substring(0, safeCount).trimEnd() + ellipsis
    }

    private fun pruneOldShareFiles(shareDir: File, nowMs: Long) {
        val files = shareDir.listFiles { f -> f.isFile && f.name.endsWith(".png", ignoreCase = true) } ?: return
        if (files.isEmpty()) return
        val cutoff = nowMs - SHARE_FILE_TTL_MS
        val survivors = ArrayList<File>(files.size)
        for (f in files) {
            if (f.lastModified() < cutoff) {
                runCatching { f.delete() }
            } else {
                survivors.add(f)
            }
        }
        if (survivors.size >= MAX_CACHED_SHARE_FILES) {
            survivors.sortByDescending { it.lastModified() }
            for (i in (MAX_CACHED_SHARE_FILES - 1) until survivors.size) {
                runCatching { survivors[i].delete() }
            }
        }
    }

    fun shareTaskCard(
        context: Context,
        task: TaskEntity,
        listName: String,
        subtaskDone: Int,
        subtaskTotal: Int,
        onFailure: ((Throwable) -> Unit)? = null
    ) {
        val lines = mutableListOf<String>()
        task.dueAt?.let { lines.add("截止：${DateTimeUtil.formatTaskDue(it, task.isAllDay)}") }
        val effQ = task.effectiveQuadrant()
        if (effQ != TaskQuadrant.UNASSIGNED && effQ != TaskQuadrant.NORMAL) {
            lines.add("四象限：${TaskQuadrant.label(effQ)}")
        }
        lines.add("清单：$listName")
        if (task.tagsCsv.isNotBlank()) lines.add("标签：${task.tagsCsv}")
        if (subtaskTotal > 0) lines.add("子任务：$subtaskDone / $subtaskTotal")
        if (task.content.isNotBlank()) lines.add("备注：${task.content.trim()}")

        renderAndShareAsync(
            context = context,
            chooserTitle = "分享任务",
            header = if (task.isNote) "📝 ${task.title.ifBlank { "(无标题)" }}" else task.title.ifBlank { "(无标题)" },
            subtitle = if (task.status == TaskStatus.DONE) "已完成" else "进行中",
            rows = lines,
            filePrefix = "task",
            onFailure = onFailure
        )
    }

    fun shareListCard(
        context: Context,
        listTitle: String,
        tasks: List<TaskEntity>,
        onFailure: ((Throwable) -> Unit)? = null
    ) {
        val visible = tasks.take(MAX_LIST_ROWS)
        val rows = visible.map { t ->
            // Fixes B-13: Notes show 📝 only; tasks show ☑ or ☐
            val prefix = when {
                t.isNote -> "📝"
                t.status == TaskStatus.DONE -> "☑"
                else -> "☐"
            }
            val due = t.dueAt?.let { "  [${DateTimeUtil.formatTaskDue(it, t.isAllDay)}]" }.orEmpty()
            "$prefix ${t.title.ifBlank { "(无标题)" }}$due"
        }.toMutableList()
        if (tasks.size > MAX_LIST_ROWS) {
            rows.add("…… 还有 ${tasks.size - MAX_LIST_ROWS} 项未展开")
        }
        if (rows.isEmpty()) rows.add("暂无条目")
        renderAndShareAsync(
            context = context,
            chooserTitle = "分享清单",
            header = listTitle,
            subtitle = "共 ${tasks.size} 项",
            rows = rows,
            filePrefix = "list",
            onFailure = onFailure
        )
    }

    fun shareCalendarWindowCard(
        context: Context,
        startDate: DateYmd,
        endDate: DateYmd,
        items: List<Pair<String, String>>, // (timeLabel, title)
        onFailure: ((Throwable) -> Unit)? = null
    ) {
        val header = if (startDate == endDate) {
            "${startDate.month}月${startDate.day}日日程"
        } else {
            "${startDate.month}月${startDate.day}日–${endDate.month}月${endDate.day}日日程"
        }
        val subtitle = if (items.isEmpty()) "无日程" else "共 ${items.size} 条"
        val rows = items.take(MAX_LIST_ROWS).map { (time, title) -> "☐ $time  ${title.ifBlank { "(无标题)" }}" }.toMutableList()
        if (items.size > MAX_LIST_ROWS) rows.add("…… 还有 ${items.size - MAX_LIST_ROWS} 条")
        renderAndShareAsync(context, "分享日程", header, subtitle, rows, "calendar", onFailure = onFailure)
    }

    fun shareHabitCard(
        context: Context,
        habitName: String,
        streak: Int,
        longest: Int,
        total: Int,
        last14States: List<Pair<String, String>>,
        onFailure: ((Throwable) -> Unit)? = null
    ) {
        val rows = last14States.map { (d, st) -> "$d   $st" }
        renderAndShareAsync(
            context = context,
            chooserTitle = "分享习惯打卡",
            header = habitName,
            subtitle = "连续 $streak 天 · 最长 $longest 天 · 累计 $total 次",
            rows = rows,
            filePrefix = "habit",
            onFailure = onFailure
        )
    }

    fun shareDailyWindDownCard(
        context: Context,
        dateLabel: String,
        streakDays: Int,
        completedTasks: Int,
        focusMinutes: Int,
        habitsChecked: Int,
        habitsScheduled: Int,
        mitCompleted: Int,
        mitTotal: Int,
        rating: Int,
        reflectionNote: String,
        seal: com.example.core.CommemorativeSeal? = null,
        onFailure: ((Throwable) -> Unit)? = null
    ) {
        val stars = "★".repeat(rating.coerceIn(1, 5)) + "☆".repeat((5 - rating.coerceIn(1, 5)).coerceAtLeast(0))
        val rows = mutableListOf<String>().apply {
            add("🔥 连续自律：第 $streakDays 天")
            add("✅ 今日完成任务：$completedTasks 项")
            if (mitTotal > 0) add("🎯 今日焦点主线：$mitCompleted / $mitTotal")
            add("⏱️ 今日有效专注：$focusMinutes 分钟")
            if (habitsScheduled > 0) add("🌱 今日习惯打卡：$habitsChecked / $habitsScheduled 项")
            add("✨ 今日状态自评：$stars")
            if (reflectionNote.isNotBlank()) {
                add("💬 今日一记：${reflectionNote.trim()}")
            }
        }
        renderAndShareAsync(
            context = context,
            chooserTitle = "分享今日自律战报",
            header = "拾程 · 今日自律战报",
            subtitle = dateLabel,
            rows = rows,
            filePrefix = "winddown",
            seal = seal,
            onFailure = onFailure
        )
    }

    fun shareWeeklyReviewCard(
        context: Context,
        letter: com.example.core.WeeklyReviewLetter,
        onFailure: ((Throwable) -> Unit)? = null
    ) {
        val deltaText = when {
            letter.focusDeltaPercent != null && letter.focusDeltaPercent > 0 -> " (较上周 +${letter.focusDeltaPercent}%)"
            letter.focusDeltaPercent != null && letter.focusDeltaPercent < 0 -> " (较上周 ${letter.focusDeltaPercent}%)"
            else -> ""
        }
        val rows = mutableListOf<String>().apply {
            add("✨ ${letter.headline}")
            add("🔥 本周点亮自律日：${letter.activeDisciplineDays} / 7 天")
            add("✅ 完成任务：${letter.thisWeekTasksDone} 项（上周 ${letter.lastWeekTasksDone} 项）")
            add("⏱️ 有效专注：${letter.thisWeekFocusMinutes} 分钟$deltaText")
            add("🌱 习惯打卡：${letter.thisWeekHabitsChecked} 次")
            letter.topTag?.let { add("🏷️ 本周高频主题：#$it") }
            letter.goldenWindowLabel?.let { add("🌟 个人黄金时段：$it") }
            add("💡 ${letter.nextWeekTip}")
        }
        renderAndShareAsync(
            context = context,
            chooserTitle = "分享每周自律复盘信",
            header = "拾程 · 每周复盘信",
            subtitle = letter.weekRangeLabel,
            rows = rows,
            filePrefix = "weekly_review",
            onFailure = onFailure
        )
    }

    fun shareAchievementsCard(
        context: Context,
        completionRatePercent: Int?,
        completedTasks: Int,
        weekCompleted: Int,
        weekPomodoros: Int,
        badges: List<BadgeItem>,
        onFailure: ((Throwable) -> Unit)? = null
    ) {
        val line1 = if (completionRatePercent != null) "总完成率 $completionRatePercent% · 累计完成 $completedTasks 件"
        else "累计完成 $completedTasks 件"
        val line2 = "本周完成 $weekCompleted 件 · 番茄 $weekPomodoros 个"
        val rows = mutableListOf(line2, "")
        badges.forEach { b ->
            val icon = if (b.isUnlocked) "☑" else "☐"
            rows.add("$icon ${b.title} · ${b.subtitle}")
        }
        renderAndShareAsync(
            context = context,
            chooserTitle = "分享成就",
            header = "拾程 · 我的成就",
            subtitle = line1,
            rows = rows,
            filePrefix = "achievements",
            onFailure = onFailure
        )
    }

    fun shareDisciplineContractCard(
        context: Context,
        contract: com.example.core.DisciplineContract,
        litDaysCount: Int,
        onFailure: ((Throwable) -> Unit)? = null
    ) {
        val rows = mutableListOf<String>().apply {
            add("📜 契约主题：${contract.title}")
            add("🗓️ 周期：${contract.durationDays} 天（自 ${contract.startDateIso} 起）")
            add("🔥 实际点亮：$litDaysCount / ${contract.durationDays} 天")
            if (contract.pledge.isNotBlank()) add("✍️ 承诺：${contract.pledge}")
            if (contract.rewardText.isNotBlank()) add("🎁 履约奖励：${contract.rewardText}")
            add("🏅 每一天微小的兑现，都在重塑更稳的自己。")
        }
        renderAndShareAsync(
            context = context,
            chooserTitle = "分享自律契约证书",
            header = "拾程 · 自律契约纪念书",
            subtitle = "${contract.durationDays} 天契约履约见证",
            rows = rows,
            filePrefix = "contract",
            onFailure = onFailure
        )
    }

    fun shareMonthlyJournalCard(
        context: Context,
        summary: com.example.core.MonthlyJournalSummary,
        seal: com.example.core.CommemorativeSeal? = null,
        onFailure: ((Throwable) -> Unit)? = null
    ) {
        val focusHours = String.format("%.1f", summary.totalFocusMinutes / 60.0)
        val rows = mutableListOf<String>().apply {
            add("✨ ${summary.equivalentMilestoneText}")
            add("⏱️ 本月累计专注：${summary.totalFocusMinutes} 分钟（约 ${focusHours} 小时）")
            add("✅ 完成任务：${summary.totalCompletedTasks} 项 · 习惯打卡：${summary.totalHabitCheckIns} 次")
            add("🔥 点亮自律天数：${summary.activeDaysCount} / ${summary.totalDaysInMonth} 天")
            add("🏷️ 本月核心主题：${summary.topTagOrTheme}")
            summary.earliestStartHm?.let { add("🌅 本月最早开跑：$it") }
            summary.latestFinishHm?.let { add("🌙 本月最晚伏案：$it") }
            if (summary.bestDayIso != null && summary.bestDayFocusMins > 0) {
                add("🏆 最佳专注日：${summary.bestDayIso}（${summary.bestDayFocusMins} 分钟）")
            }
            summary.reflectionHighlight?.let { add("💭 月度摘录：${it.trim()}") }
        }
        renderAndShareAsync(
            context = context,
            chooserTitle = "分享月度拾光手账",
            header = "拾程 · ${summary.year}年${summary.month}月手账",
            subtitle = "把每一寸用心过的光阴，装订成册",
            rows = rows,
            filePrefix = "monthly_journal",
            seal = seal,
            onFailure = onFailure
        )
    }

    private fun renderAndShareAsync(
        context: Context,
        chooserTitle: String,
        header: String,
        subtitle: String,
        rows: List<String>,
        filePrefix: String,
        seal: com.example.core.CommemorativeSeal? = null,
        onFailure: ((Throwable) -> Unit)? = null
    ) {
        if (!isRendering.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        val rowsSnapshot = rows.toList()
        shareScope.launch {
            try {
                val outFile = renderCardToFile(
                    appContext = appContext,
                    header = header,
                    subtitle = subtitle,
                    rows = rowsSnapshot,
                    filePrefix = filePrefix,
                    seal = seal
                )
                val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", outFile)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(intent, chooserTitle).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                withContext(Dispatchers.Main) {
                    appContext.startActivity(chooser)
                }
            } catch (t: Throwable) {
                withContext(Dispatchers.Main) {
                    if (onFailure != null) {
                        onFailure.invoke(t)
                    } else {
                        Toast.makeText(appContext, "生成分享图失败：${t.message ?: "请稍后重试"}", Toast.LENGTH_SHORT).show()
                    }
                }
            } finally {
                isRendering.set(false)
            }
        }
    }

    private suspend fun renderCardToFile(
        appContext: Context,
        header: String,
        subtitle: String,
        rows: List<String>,
        filePrefix: String,
        seal: com.example.core.CommemorativeSeal?
    ): File {
        val rowHeight = 62f
        val totalHeight = (360f + rows.size * rowHeight + 140f).toInt().coerceIn(520, 4200)
        val maxContentWidth = WIDTH - PADDING * 2f
        val nowMs = System.currentTimeMillis()
        val (kaitiBase, kaitiBold) = resolveKaitiTypefaces(appContext)

        val bmp = Bitmap.createBitmap(WIDTH, totalHeight, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bmp)

            // Warm editorial paper canvas
            canvas.drawColor(Color.parseColor("#F7F8FA"))
            val cardRect = RectF(40f, 40f, WIDTH - 40f, totalHeight - 40f)
            val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            canvas.drawRoundRect(cardRect, 36f, 36f, cardPaint)

            // Top Indigo accent stripe
            val stripePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1B6EF3") }
            canvas.drawRoundRect(RectF(72f, 84f, 168f, 94f), 5f, 5f, stripePaint)

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#141820")
                textSize = 52f
                typeface = kaitiBold
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#566070")
                textSize = 32f
                if (kaitiBase != null) typeface = kaitiBase
            }
            val rowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1E293B")
                textSize = 34f
                if (kaitiBase != null) typeface = kaitiBase
            }
            val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#E3E8EF")
                strokeWidth = 2f
            }
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#8A94A6")
                textSize = 28f
                if (kaitiBase != null) typeface = kaitiBase
            }

            canvas.drawText(ellipsizeToWidth(header, titlePaint, maxContentWidth), PADDING, 176f, titlePaint)
            canvas.drawText(ellipsizeToWidth(subtitle, subPaint, maxContentWidth), PADDING, 232f, subPaint)
            canvas.drawLine(PADDING, 272f, WIDTH - PADDING, 272f, dividerPaint)

            var y = 340f
            rows.forEach { row ->
                if (y < totalHeight - 130f) {
                    val rowMaxWidth = if (seal != null && y >= totalHeight - 250f) {
                        (maxContentWidth - 160f).coerceAtLeast(360f)
                    } else {
                        maxContentWidth
                    }
                    canvas.drawText(ellipsizeToWidth(row, rowPaint, rowMaxWidth), PADDING, y, rowPaint)
                    y += rowHeight
                }
            }

            canvas.drawLine(PADDING, totalHeight - 120f, WIDTH - PADDING, totalHeight - 120f, dividerPaint)
            canvas.drawText("拾程 · 日程与任务", PADDING, totalHeight - 74f, footerPaint)

            if (seal != null) {
                drawCommemorativeSealOnCanvas(
                    canvas = canvas,
                    seal = seal,
                    centerX = WIDTH - PADDING - 74f,
                    centerY = totalHeight - 178f,
                    size = 128f,
                    typeface = kaitiBold
                )
            }

            return withContext(Dispatchers.IO) {
                val shareDir = File(appContext.cacheDir, "shares").apply { mkdirs() }
                pruneOldShareFiles(shareDir, nowMs)
                val outFile = File(shareDir, "$filePrefix-$nowMs.png")
                FileOutputStream(outFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
                outFile
            }
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    private fun drawCommemorativeSealOnCanvas(
        canvas: Canvas,
        seal: com.example.core.CommemorativeSeal,
        centerX: Float,
        centerY: Float,
        size: Float,
        typeface: Typeface
    ) {
        val sealColor = seal.colorArgb.toInt()
        val half = size / 2f
        val rect = RectF(centerX - half, centerY - half, centerX + half, centerY + half)
        canvas.save()
        canvas.rotate(-7f, centerX, centerY)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = sealColor
            alpha = 24
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = sealColor
            alpha = 225
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        val innerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = sealColor
            alpha = 140
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val innerRect = RectF(rect.left + 8f, rect.top + 8f, rect.right - 8f, rect.bottom - 8f)
        when (seal.shape) {
            com.example.core.SealShapeStyle.OVAL -> {
                canvas.drawOval(rect, bgPaint)
                canvas.drawOval(rect, borderPaint)
                canvas.drawOval(innerRect, innerBorderPaint)
            }
            com.example.core.SealShapeStyle.ROUNDED -> {
                canvas.drawRoundRect(rect, 24f, 24f, bgPaint)
                canvas.drawRoundRect(rect, 24f, 24f, borderPaint)
                canvas.drawRoundRect(innerRect, 18f, 18f, innerBorderPaint)
            }
            com.example.core.SealShapeStyle.SQUARE -> {
                canvas.drawRoundRect(rect, 8f, 8f, bgPaint)
                canvas.drawRoundRect(rect, 8f, 8f, borderPaint)
                canvas.drawRoundRect(innerRect, 4f, 4f, innerBorderPaint)
            }
        }

        val chars = seal.inscription.take(4)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = sealColor
            alpha = 235
            textSize = size * 0.30f
            this.typeface = typeface
            textAlign = Paint.Align.CENTER
        }
        val fm = textPaint.fontMetrics
        val baselineOffset = -(fm.ascent + fm.descent) / 2f
        // Traditional Chinese 2x2 vertical right-to-left seal reading order (or clean 2x2 grid)
        val colLeft = centerX - size * 0.19f
        val colRight = centerX + size * 0.19f
        val rowTop = centerY - size * 0.19f + baselineOffset
        val rowBottom = centerY + size * 0.19f + baselineOffset
        if (chars.length >= 4) {
            canvas.drawText(chars[0].toString(), colRight, rowTop, textPaint)
            canvas.drawText(chars[1].toString(), colRight, rowBottom, textPaint)
            canvas.drawText(chars[2].toString(), colLeft, rowTop, textPaint)
            canvas.drawText(chars[3].toString(), colLeft, rowBottom, textPaint)
        } else {
            canvas.drawText(chars, centerX, centerY + baselineOffset, textPaint)
        }
        canvas.restore()
    }
}
