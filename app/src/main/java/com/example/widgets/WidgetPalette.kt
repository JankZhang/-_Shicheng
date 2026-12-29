package com.example.widgets

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import com.example.R
import com.example.data.local.CountdownEntity
import com.example.data.local.TaskPriority
import com.example.data.local.WidgetBgOpacity
import com.example.data.local.WidgetTaskScope
import com.example.data.local.WidgetThemeMode
import com.example.ui.theme.AppThemeStyle

internal data class WidgetPalette(
    val isDark: Boolean,
    val bgRes: Int,
    val pillRes: Int,
    val chipRes: Int,
    val primaryText: Int,
    val secondaryText: Int,
    val mutedText: Int,
    val accentText: Int,
    val secondaryAccent: Int,
    val pinnedText: Int,
    val focusAccent: Int,
    val pillText: Int,
    val progressTrackColor: Int
)

internal data class WidgetSizeClass(
    val widthDp: Int,
    val heightDp: Int
) {
    val isNarrow: Boolean get() = widthDp in 1..179
    val isVeryNarrow: Boolean get() = widthDp in 1..139
    val isWide: Boolean get() = widthDp >= 245
    val isCompactHeight: Boolean get() = heightDp in 1..115
    val isTall: Boolean get() = heightDp >= 200
}

internal object WidgetThemeResolver {
    fun resolveSize(mgr: AppWidgetManager, appWidgetId: Int): WidgetSizeClass {
        val opts = runCatching { mgr.getAppWidgetOptions(appWidgetId) }.getOrNull()
        val w = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
        val h = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) ?: 0
        return WidgetSizeClass(widthDp = w, heightDp = h)
    }

    fun resolvePalette(
        context: Context,
        mode: WidgetThemeMode,
        themeStyle: AppThemeStyle = AppThemeStyle.AZURE_MIST,
        opacity: WidgetBgOpacity = WidgetBgOpacity.SOLID
    ): WidgetPalette {
        val isDark = when (mode) {
            WidgetThemeMode.DARK -> true
            WidgetThemeMode.LIGHT -> false
            WidgetThemeMode.SYSTEM ->
                (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
        val bgRes = if (isDark) {
            when (opacity) {
                WidgetBgOpacity.SOLID -> R.drawable.widget_bg_dark
                WidgetBgOpacity.TRANSLUCENT -> R.drawable.widget_bg_dark_85
                WidgetBgOpacity.GLASS -> R.drawable.widget_bg_dark_65
                WidgetBgOpacity.CLEAR -> R.drawable.widget_bg_dark_35
            }
        } else {
            when (opacity) {
                WidgetBgOpacity.SOLID -> R.drawable.widget_bg_light
                WidgetBgOpacity.TRANSLUCENT -> R.drawable.widget_bg_light_85
                WidgetBgOpacity.GLASS -> R.drawable.widget_bg_light_65
                WidgetBgOpacity.CLEAR -> R.drawable.widget_bg_light_35
            }
        }
        val pillRes = when (themeStyle) {
            AppThemeStyle.SUNSET_AMBER -> R.drawable.widget_pill_amber
            AppThemeStyle.OBSIDIAN_GOLD -> R.drawable.widget_pill_gold
            AppThemeStyle.WISTERIA_DUSK, AppThemeStyle.CYBER_TWILIGHT -> R.drawable.widget_pill_violet
            AppThemeStyle.JADE_BAMBOO -> R.drawable.widget_pill_jade
            AppThemeStyle.AZURE_MIST, AppThemeStyle.AURORA_ABYSS, AppThemeStyle.MORNING_PORCELAIN -> R.drawable.widget_pill_primary
        }
        val accentHex = when (themeStyle) {
            AppThemeStyle.AZURE_MIST, AppThemeStyle.AURORA_ABYSS -> if (isDark) "#67C4FF" else "#1A65D6"
            AppThemeStyle.SUNSET_AMBER -> if (isDark) "#FFA574" else "#D45526"
            AppThemeStyle.OBSIDIAN_GOLD -> if (isDark) "#F2BE72" else "#B87414"
            AppThemeStyle.WISTERIA_DUSK, AppThemeStyle.CYBER_TWILIGHT -> if (isDark) "#B49BFF" else "#6D4AD6"
            AppThemeStyle.MORNING_PORCELAIN -> if (isDark) "#8AB4F8" else "#1E4ED8"
            AppThemeStyle.JADE_BAMBOO -> if (isDark) "#4EE0CA" else "#0F7B6C"
        }
        val secondaryHex = when (themeStyle) {
            AppThemeStyle.SUNSET_AMBER, AppThemeStyle.OBSIDIAN_GOLD -> if (isDark) "#6CD9C4" else "#B87414"
            AppThemeStyle.WISTERIA_DUSK, AppThemeStyle.CYBER_TWILIGHT -> if (isDark) "#FF88B8" else "#BE4B86"
            AppThemeStyle.JADE_BAMBOO -> if (isDark) "#86EFAC" else "#4B7F52"
            else -> if (isDark) "#4EE0CA" else "#0E9488"
        }
        val isVeryTransparentLight = !isDark && opacity == WidgetBgOpacity.CLEAR
        val isVeryTransparentDark = isDark && opacity == WidgetBgOpacity.CLEAR
        return if (isDark) {
            WidgetPalette(
                isDark = true,
                bgRes = bgRes,
                pillRes = pillRes,
                chipRes = R.drawable.widget_chip_dark,
                primaryText = Color.parseColor(if (isVeryTransparentDark) "#FFFFFF" else "#F8FAFC"),
                secondaryText = Color.parseColor(if (isVeryTransparentDark) "#E2E8F0" else "#CBD5E1"),
                mutedText = Color.parseColor("#8A9AB0"),
                accentText = Color.parseColor(accentHex),
                secondaryAccent = Color.parseColor(secondaryHex),
                pinnedText = Color.parseColor("#FCD34D"),
                focusAccent = Color.parseColor("#FB7185"),
                pillText = Color.parseColor("#FFFFFF"),
                progressTrackColor = Color.parseColor("#33FFFFFF")
            )
        } else {
            WidgetPalette(
                isDark = false,
                bgRes = bgRes,
                pillRes = pillRes,
                chipRes = R.drawable.widget_chip_light,
                primaryText = Color.parseColor(if (isVeryTransparentLight) "#090F1D" else "#141820"),
                secondaryText = Color.parseColor(if (isVeryTransparentLight) "#1E293B" else "#566070"),
                mutedText = Color.parseColor("#7D8A9B"),
                accentText = Color.parseColor(accentHex),
                secondaryAccent = Color.parseColor(secondaryHex),
                pinnedText = Color.parseColor("#B45309"),
                focusAccent = Color.parseColor("#DC2626"),
                pillText = Color.parseColor("#FFFFFF"),
                progressTrackColor = Color.parseColor("#240F172A")
            )
        }
    }

    fun priorityColor(priority: Int, isDark: Boolean, fallback: Int): Int = when (priority) {
        TaskPriority.HIGH -> Color.parseColor(if (isDark) "#F87171" else "#DC2626")
        TaskPriority.MEDIUM -> Color.parseColor(if (isDark) "#FBBF24" else "#D97706")
        TaskPriority.LOW -> Color.parseColor(if (isDark) "#60A5FA" else "#2563EB")
        else -> fallback
    }

    fun buildPinnedText(
        prefix: String,
        pinTag: String,
        body: String,
        pinColor: Int
    ): CharSequence {
        val full = "$prefix$pinTag$body"
        val start = prefix.length
        val end = start + pinTag.length
        return SpannableString(full).apply {
            setSpan(ForegroundColorSpan(pinColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }
}

internal data class CountdownCardVisual(
    val backgroundBitmap: Bitmap,
    val primaryText: Int,
    val daysText: Int,
    val subText: Int,
    val pinText: Int,
    val chipRes: Int,
    val chipText: Int
)

/**
 * Renders a crisp, low-memory rounded-rect Bitmap matching the 9 in-app Countdown card styles
 * and custom accent color so desktop Countdown widgets visually echo the Countdown screen.
 */
internal object CountdownWidgetCardRenderer {
    fun render(
        cd: CountdownEntity,
        palette: WidgetPalette,
        opacity: WidgetBgOpacity
    ): CountdownCardVisual {
        val w = 360
        val h = 210
        val radius = 34f
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
        val styleIdx = cd.cardStyle.coerceIn(0, 8)
        val accent = cd.colorArgb.toInt()
        val alphaMultiplier = when (opacity) {
            WidgetBgOpacity.SOLID -> 1.0f
            WidgetBgOpacity.TRANSLUCENT -> 0.88f
            WidgetBgOpacity.GLASS -> 0.72f
            WidgetBgOpacity.CLEAR -> 0.50f
        }

        fun withAlpha(color: Int, factor: Float): Int {
            val baseA = Color.alpha(color)
            val newA = (baseA * factor).toInt().coerceIn(0, 255)
            return Color.argb(newA, Color.red(color), Color.green(color), Color.blue(color))
        }

        val isDarkBg = styleIdx == 0 || styleIdx == 2 || styleIdx == 6
        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        when (styleIdx) {
            0 -> { // 色卡
                basePaint.shader = LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    withAlpha(accent, alphaMultiplier),
                    withAlpha(darken(accent, 0.80f), alphaMultiplier),
                    Shader.TileMode.CLAMP
                )
            }
            2 -> { // 渐变
                basePaint.shader = LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    intArrayOf(
                        withAlpha(accent, alphaMultiplier),
                        withAlpha(Color.parseColor("#1D2B53"), alphaMultiplier),
                        withAlpha(Color.parseColor("#0E1529"), alphaMultiplier)
                    ),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            6 -> { // 深色
                basePaint.shader = LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    withAlpha(Color.parseColor("#172033"), alphaMultiplier),
                    withAlpha(Color.parseColor("#0C101B"), alphaMultiplier),
                    Shader.TileMode.CLAMP
                )
            }
            7 -> { // 柔和
                val base = if (palette.isDark) Color.parseColor("#181D27") else Color.parseColor("#FFFFFF")
                val blended = blendColor(base, accent, if (palette.isDark) 0.28f else 0.18f)
                basePaint.color = withAlpha(blended, alphaMultiplier)
            }
            8 -> { // 复古
                basePaint.shader = LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    withAlpha(Color.parseColor("#F8F2E6"), alphaMultiplier),
                    withAlpha(Color.parseColor("#EFE4CF"), alphaMultiplier),
                    Shader.TileMode.CLAMP
                )
            }
            3 -> { // 极简
                val base = if (palette.isDark) Color.parseColor("#161A23") else Color.parseColor("#FCFDFF")
                basePaint.color = withAlpha(base, alphaMultiplier)
            }
            else -> { // 经典/柔和双色横渐
                val surface = if (palette.isDark) Color.parseColor("#161A23") else Color.parseColor("#FFFFFF")
                val left = blendColor(surface, accent, if (palette.isDark) 0.24f else 0.13f)
                basePaint.shader = LinearGradient(
                    0f, 0f, w.toFloat(), 0f,
                    withAlpha(left, alphaMultiplier),
                    withAlpha(surface, alphaMultiplier),
                    Shader.TileMode.CLAMP
                )
            }
        }
        canvas.drawRoundRect(rect, radius, radius, basePaint)

        // Subtle luminous glow on dark/colored cards
        if (isDarkBg) {
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    w * 0.88f, h * 0.18f, w * 0.45f,
                    Color.argb(if (styleIdx == 6) 28 else 48, 255, 255, 255),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(rect, radius, radius, glowPaint)
        }

        // Subtle pinned top-left golden wash
        if (cd.isPinned) {
            val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                val gold = if (isDarkBg) Color.parseColor("#FCD34D") else Color.parseColor("#D97706")
                shader = LinearGradient(
                    0f, 0f, w * 0.65f, h * 0.65f,
                    withAlpha(gold, if (isDarkBg) 0.22f else 0.15f),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(rect, radius, radius, pinPaint)
        }

        // Hairline rim for crisp edges against any wallpaper
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = if (isDarkBg) Color.argb(46, 255, 255, 255)
            else if (styleIdx == 8) Color.argb(80, 180, 155, 118)
            else if (palette.isDark) Color.argb(56, 148, 163, 184)
            else Color.argb(54, 148, 163, 184)
        }
        val inset = RectF(1f, 1f, w - 1f, h - 1f)
        canvas.drawRoundRect(inset, radius, radius, strokePaint)

        return when {
            isDarkBg -> CountdownCardVisual(
                backgroundBitmap = bmp,
                primaryText = Color.WHITE,
                daysText = Color.WHITE,
                subText = Color.argb(215, 255, 255, 255),
                pinText = Color.parseColor("#FDE68A"),
                chipRes = R.drawable.widget_chip_dark,
                chipText = Color.WHITE
            )
            styleIdx == 8 -> CountdownCardVisual(
                backgroundBitmap = bmp,
                primaryText = Color.parseColor("#3E2D1C"),
                daysText = Color.parseColor("#7C4A19"),
                subText = Color.parseColor("#7B6244"),
                pinText = Color.parseColor("#B45309"),
                chipRes = R.drawable.widget_chip_light,
                chipText = Color.parseColor("#3E2D1C")
            )
            else -> CountdownCardVisual(
                backgroundBitmap = bmp,
                primaryText = palette.primaryText,
                daysText = accent,
                subText = palette.secondaryText,
                pinText = palette.pinnedText,
                chipRes = palette.chipRes,
                chipText = palette.primaryText
            )
        }
    }

    private fun darken(color: Int, factor: Float): Int {
        val r = (Color.red(color) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        return Color.argb(Color.alpha(color), r, g, b)
    }

    private fun blendColor(base: Int, overlay: Int, ratio: Float): Int {
        val inv = 1f - ratio
        val r = (Color.red(base) * inv + Color.red(overlay) * ratio).toInt().coerceIn(0, 255)
        val g = (Color.green(base) * inv + Color.green(overlay) * ratio).toInt().coerceIn(0, 255)
        val b = (Color.blue(base) * inv + Color.blue(overlay) * ratio).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }
}

internal data class WidgetTaskUndoState(
    val taskId: Long,
    val title: String,
    val previousStatus: Int,
    val previousDueAt: Long?,
    val previousCompletedAt: Long?,
    val previousProgress: Int = 0,
    val previousSubtaskStates: Map<Long, Triple<Boolean, Long?, Int>>,
    val completedRecordIdToDelete: Long? = null,
    val expiresAtMs: Long,
    val isSubtask: Boolean = false
)

/**
 * Lightweight per-widget-instance preferences for Countdown binding/theme,
 * Task scope override, Agenda day offset, Habit filter, and transient Task undo buffer.
 */
object WidgetInstanceStore {
    private const val PREFS_NAME = "shicheng_widget_instances"
    private const val KEY_COUNTDOWN_PREFIX = "cd_id_"
    private const val KEY_COUNTDOWN_CARD_THEME_PREFIX = "cd_theme_"
    private const val KEY_TASK_SCOPE_PREFIX = "task_scope_"
    private const val KEY_AGENDA_DAY_OFFSET_PREFIX = "agenda_day_"
    private const val KEY_HABIT_PENDING_ONLY_PREFIX = "habit_pending_"

    @Volatile
    private var lastTaskUndo: WidgetTaskUndoState? = null

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getBoundCountdownId(context: Context, appWidgetId: Int): Long =
        prefs(context).getLong("$KEY_COUNTDOWN_PREFIX$appWidgetId", -1L)

    fun setBoundCountdownId(context: Context, appWidgetId: Int, countdownId: Long) {
        prefs(context).edit().putLong("$KEY_COUNTDOWN_PREFIX$appWidgetId", countdownId).apply()
    }

    fun isCountdownUseCardTheme(context: Context, appWidgetId: Int): Boolean =
        prefs(context).getBoolean("$KEY_COUNTDOWN_CARD_THEME_PREFIX$appWidgetId", true)

    fun setCountdownUseCardTheme(context: Context, appWidgetId: Int, useCardTheme: Boolean) {
        prefs(context).edit().putBoolean("$KEY_COUNTDOWN_CARD_THEME_PREFIX$appWidgetId", useCardTheme).apply()
    }

    fun getTaskScopeOverride(context: Context, appWidgetId: Int): WidgetTaskScope? {
        val raw = prefs(context).getString("$KEY_TASK_SCOPE_PREFIX$appWidgetId", null) ?: return null
        return runCatching { WidgetTaskScope.valueOf(raw) }.getOrNull()
    }

    fun setTaskScopeOverride(context: Context, appWidgetId: Int, scope: WidgetTaskScope) {
        prefs(context).edit().putString("$KEY_TASK_SCOPE_PREFIX$appWidgetId", scope.name).apply()
    }

    fun getAgendaDayOffset(context: Context, appWidgetId: Int): Int =
        prefs(context).getInt("$KEY_AGENDA_DAY_OFFSET_PREFIX$appWidgetId", 0).coerceIn(0, 1)

    fun toggleAgendaDayOffset(context: Context, appWidgetId: Int): Int {
        val next = if (getAgendaDayOffset(context, appWidgetId) == 0) 1 else 0
        prefs(context).edit().putInt("$KEY_AGENDA_DAY_OFFSET_PREFIX$appWidgetId", next).apply()
        return next
    }

    fun isHabitPendingOnly(context: Context, appWidgetId: Int): Boolean =
        prefs(context).getBoolean("$KEY_HABIT_PENDING_ONLY_PREFIX$appWidgetId", false)

    fun toggleHabitPendingOnly(context: Context, appWidgetId: Int): Boolean {
        val next = !isHabitPendingOnly(context, appWidgetId)
        prefs(context).edit().putBoolean("$KEY_HABIT_PENDING_ONLY_PREFIX$appWidgetId", next).apply()
        return next
    }

    internal fun recordTaskUndo(state: WidgetTaskUndoState) {
        lastTaskUndo = state
    }

    internal fun peekActiveTaskUndo(nowMs: Long = System.currentTimeMillis()): WidgetTaskUndoState? {
        val cur = lastTaskUndo ?: return null
        if (nowMs >= cur.expiresAtMs) {
            lastTaskUndo = null
            return null
        }
        return cur
    }

    internal fun clearTaskUndo() {
        lastTaskUndo = null
    }

    fun clearWidget(context: Context, appWidgetId: Int) {
        prefs(context).edit()
            .remove("$KEY_COUNTDOWN_PREFIX$appWidgetId")
            .remove("$KEY_COUNTDOWN_CARD_THEME_PREFIX$appWidgetId")
            .remove("$KEY_TASK_SCOPE_PREFIX$appWidgetId")
            .remove("$KEY_AGENDA_DAY_OFFSET_PREFIX$appWidgetId")
            .remove("$KEY_HABIT_PENDING_ONLY_PREFIX$appWidgetId")
            .apply()
    }
}
