package com.example.ui.theme

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

enum class AppThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色")
}

enum class AppThemeCategory(val label: String) {
    GRADIENT("流光渐变"),
    LIGHT("清润浅色"),
    DARK("深境暗夜")
}

/**
 * Curated atmospheric theme collection combining soft tonal hierarchies with
 * multi-stop ambient canvas & hero gradients (no flat solid monotony).
 */
enum class AppThemeStyle(
    val label: String,
    val subtitle: String,
    val category: AppThemeCategory,
    val isDark: Boolean
) {
    AZURE_MIST("晴空流云", "冰蓝青雾渐变", AppThemeCategory.GRADIENT, false),
    SUNSET_AMBER("落日橘海", "暮光暖杏渐变", AppThemeCategory.GRADIENT, false),
    WISTERIA_DUSK("紫藤暮霞", "烟紫玫瑰渐变", AppThemeCategory.GRADIENT, false),
    MORNING_PORCELAIN("晨雾瓷蓝", "克莱因瓷白", AppThemeCategory.LIGHT, false),
    JADE_BAMBOO("青岚竹影", "松石水墨青", AppThemeCategory.LIGHT, false),
    AURORA_ABYSS("极光深海", "深海极光渐变", AppThemeCategory.DARK, true),
    CYBER_TWILIGHT("霓虹暗涌", "靛紫星云渐变", AppThemeCategory.DARK, true),
    OBSIDIAN_GOLD("星夜鎏金", "曜石香槟金", AppThemeCategory.DARK, true);

    fun darkCounterpart(): AppThemeStyle = when (this) {
        AZURE_MIST, MORNING_PORCELAIN, JADE_BAMBOO -> AURORA_ABYSS
        SUNSET_AMBER -> OBSIDIAN_GOLD
        WISTERIA_DUSK -> CYBER_TWILIGHT
        AURORA_ABYSS, CYBER_TWILIGHT, OBSIDIAN_GOLD -> this
    }

    fun lightCounterpart(): AppThemeStyle = when (this) {
        AURORA_ABYSS -> AZURE_MIST
        OBSIDIAN_GOLD -> SUNSET_AMBER
        CYBER_TWILIGHT -> WISTERIA_DUSK
        AZURE_MIST, SUNSET_AMBER, WISTERIA_DUSK, MORNING_PORCELAIN, JADE_BAMBOO -> this
    }
}

@Immutable
data class ShichengAtmosphere(
    val style: AppThemeStyle,
    val isDark: Boolean,
    val canvasTop: Color,
    val canvasMid: Color,
    val canvasBottom: Color,
    val glowPrimary: Color,
    val glowSecondary: Color,
    val heroStart: Color,
    val heroMid: Color,
    val heroEnd: Color,
    val cardSurface: Color,
    val cardSurfaceElevated: Color,
    val tonalPillBg: Color,
    val selectedPillStart: Color,
    val selectedPillEnd: Color,
    val navBarSurface: Color
) {
    val canvasBrush: Brush
        get() = Brush.verticalGradient(listOf(canvasTop, canvasMid, canvasBottom))

    val heroBrush: Brush
        get() = Brush.linearGradient(listOf(heroStart, heroMid, heroEnd))

    val selectedPillBrush: Brush
        get() = Brush.horizontalGradient(listOf(selectedPillStart, selectedPillEnd))
}

internal data class ThemeSpec(
    val colors: ColorScheme,
    val atmosphere: ShichengAtmosphere
)

// 1. 晴空流云 (Azure Mist — Gradient Light)
private val AzureMistSpec = ThemeSpec(
    colors = lightColorScheme(
        primary = Color(0xFF1A65D6),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFD5E9FF),
        onPrimaryContainer = Color(0xFF0A2E66),
        secondary = Color(0xFF0E9488),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFCDEFEA),
        onSecondaryContainer = Color(0xFF073B36),
        tertiary = Color(0xFF4F6EF7),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFE0E7FF),
        onTertiaryContainer = Color(0xFF1D2D7A),
        error = Color(0xFFD93848),
        onError = Color.White,
        errorContainer = Color(0xFFFFE2E6),
        onErrorContainer = Color(0xFF7B1623),
        background = Color(0xFFEAF3FB),
        onBackground = Color(0xFF102035),
        surface = Color(0xFFFDFEFF),
        onSurface = Color(0xFF102035),
        surfaceVariant = Color(0xFFDCEBF8),
        onSurfaceVariant = Color(0xFF4E627A),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF4F9FE),
        surfaceContainer = Color(0xFFE6F0FA),
        surfaceContainerHigh = Color(0xFFD9E7F6),
        outline = Color(0xFFADC4DC),
        outlineVariant = Color(0xFFD1E2F3)
    ),
    atmosphere = ShichengAtmosphere(
        style = AppThemeStyle.AZURE_MIST,
        isDark = false,
        canvasTop = Color(0xFFDCEEFF),
        canvasMid = Color(0xFFEDF6FC),
        canvasBottom = Color(0xFFE4F5F3),
        glowPrimary = Color(0xFF56A8FF).copy(alpha = 0.24f),
        glowSecondary = Color(0xFF2DD4BF).copy(alpha = 0.20f),
        heroStart = Color(0xFF154596),
        heroMid = Color(0xFF1C6ED0),
        heroEnd = Color(0xFF159B95),
        cardSurface = Color(0xF5FFFFFF),
        cardSurfaceElevated = Color(0xFFEAF3FC),
        tonalPillBg = Color(0xFFE2EFFB),
        selectedPillStart = Color(0xFFD0E7FF),
        selectedPillEnd = Color(0xFFCFF2EE),
        navBarSurface = Color(0xF2F7FBFF)
    )
)

// 2. 落日橘海 (Sunset Amber — Warm Multi-Hue Gradient)
private val SunsetAmberSpec = ThemeSpec(
    colors = lightColorScheme(
        primary = Color(0xFFD45526),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFFDFD1),
        onPrimaryContainer = Color(0xFF631E06),
        secondary = Color(0xFFB87414),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFFEEBC8),
        onSecondaryContainer = Color(0xFF523102),
        tertiary = Color(0xFFC94A6A),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFFFDDE6),
        onTertiaryContainer = Color(0xFF63172C),
        error = Color(0xFFC9303E),
        onError = Color.White,
        errorContainer = Color(0xFFFFDFE2),
        onErrorContainer = Color(0xFF73121C),
        background = Color(0xFFFBF1E9),
        onBackground = Color(0xFF2B1A12),
        surface = Color(0xFFFFFCF9),
        onSurface = Color(0xFF2B1A12),
        surfaceVariant = Color(0xFFF5E3D5),
        onSurfaceVariant = Color(0xFF77594B),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFCF4EE),
        surfaceContainer = Color(0xFFF6E7DC),
        surfaceContainerHigh = Color(0xFFEFDACE),
        outline = Color(0xFFD9BCAE),
        outlineVariant = Color(0xFFECD8CC)
    ),
    atmosphere = ShichengAtmosphere(
        style = AppThemeStyle.SUNSET_AMBER,
        isDark = false,
        canvasTop = Color(0xFFFFE4D6),
        canvasMid = Color(0xFFFDF3EA),
        canvasBottom = Color(0xFFFFEBD8),
        glowPrimary = Color(0xFFFF8F5C).copy(alpha = 0.25f),
        glowSecondary = Color(0xFFF472B6).copy(alpha = 0.16f),
        heroStart = Color(0xFF8C2D19),
        heroMid = Color(0xFFCC4E28),
        heroEnd = Color(0xFFE68A3E),
        cardSurface = Color(0xF5FFFDFB),
        cardSurfaceElevated = Color(0xFFFAF0E8),
        tonalPillBg = Color(0xFFF5E5D9),
        selectedPillStart = Color(0xFFFFD8C7),
        selectedPillEnd = Color(0xFFFEE8C6),
        navBarSurface = Color(0xF2FFF8F3)
    )
)

// 3. 紫藤暮霞 (Wisteria Dusk — Soft Lavender-Rose Gradient)
private val WisteriaDuskSpec = ThemeSpec(
    colors = lightColorScheme(
        primary = Color(0xFF6D4AD6),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFE7DFFF),
        onPrimaryContainer = Color(0xFF2A146B),
        secondary = Color(0xFFBE4B86),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFFCDCEB),
        onSecondaryContainer = Color(0xFF5D133A),
        tertiary = Color(0xFF3E78D4),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFDCEAFF),
        onTertiaryContainer = Color(0xFF102F63),
        error = Color(0xFFD63653),
        onError = Color.White,
        errorContainer = Color(0xFFFFDFE6),
        onErrorContainer = Color(0xFF751226),
        background = Color(0xFFF3EFFB),
        onBackground = Color(0xFF1D172E),
        surface = Color(0xFFFEFCFF),
        onSurface = Color(0xFF1D172E),
        surfaceVariant = Color(0xFFE9E0F7),
        onSurfaceVariant = Color(0xFF60557A),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF8F4FD),
        surfaceContainer = Color(0xFFEEE7F9),
        surfaceContainerHigh = Color(0xFFE4DAF5),
        outline = Color(0xFFC4B7DF),
        outlineVariant = Color(0xFFDFD5F2)
    ),
    atmosphere = ShichengAtmosphere(
        style = AppThemeStyle.WISTERIA_DUSK,
        isDark = false,
        canvasTop = Color(0xFFE8DFFE),
        canvasMid = Color(0xFFF5F0FC),
        canvasBottom = Color(0xFFFCE9F2),
        glowPrimary = Color(0xFFA78BFA).copy(alpha = 0.24f),
        glowSecondary = Color(0xFFF472B6).copy(alpha = 0.20f),
        heroStart = Color(0xFF3D2584),
        heroMid = Color(0xFF6A48C9),
        heroEnd = Color(0xFFC25892),
        cardSurface = Color(0xF5FEFCFF),
        cardSurfaceElevated = Color(0xFFF2ECFA),
        tonalPillBg = Color(0xFFEBE4F7),
        selectedPillStart = Color(0xFFE4DAFF),
        selectedPillEnd = Color(0xFFF9D9EA),
        navBarSurface = Color(0xF2FBF8FF)
    )
)

// 4. 晨雾瓷蓝 (Morning Porcelain — Refined Light)
private val MorningPorcelainSpec = ThemeSpec(
    colors = lightColorScheme(
        primary = BrandIndigo,
        onPrimary = Color.White,
        primaryContainer = Color(0xFFDCE6FF),
        onPrimaryContainer = Color(0xFF0C2461),
        secondary = BrandTeal,
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFD2F3EE),
        onSecondaryContainer = Color(0xFF043B34),
        tertiary = BrandAmber,
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFFEF0D5),
        onTertiaryContainer = Color(0xFF6B3404),
        error = BrandCrimson,
        onError = Color.White,
        errorContainer = Color(0xFFFEE2E2),
        onErrorContainer = Color(0xFF7F1D1D),
        background = PaperBackground,
        onBackground = PaperOnSurface,
        surface = PaperSurface,
        onSurface = PaperOnSurface,
        surfaceVariant = PaperSurfaceContainer,
        onSurfaceVariant = PaperOnSurfaceVariant,
        surfaceContainerLowest = PaperSurface,
        surfaceContainerLow = PaperSurfaceLow,
        surfaceContainer = PaperSurfaceContainer,
        surfaceContainerHigh = PaperSurfaceHigh,
        outline = PaperOutline,
        outlineVariant = PaperOutlineVariant
    ),
    atmosphere = ShichengAtmosphere(
        style = AppThemeStyle.MORNING_PORCELAIN,
        isDark = false,
        canvasTop = Color(0xFFECEFE9),
        canvasMid = Color(0xFFF5F3EE),
        canvasBottom = Color(0xFFECEEF4),
        glowPrimary = BrandIndigo.copy(alpha = 0.11f),
        glowSecondary = BrandTeal.copy(alpha = 0.09f),
        heroStart = Color(0xFF132D63),
        heroMid = Color(0xFF1E4ED8),
        heroEnd = Color(0xFF0F7A70),
        cardSurface = Color(0xFFFFFFFF),
        cardSurfaceElevated = Color(0xFFF4F1EA),
        tonalPillBg = Color(0xFFEDEAE2),
        selectedPillStart = Color(0xFFDCE6FF),
        selectedPillEnd = Color(0xFFD4EFEA),
        navBarSurface = Color(0xF6FAF9F6)
    )
)

// 5. 青岚竹影 (Jade Bamboo — Botanical Light)
private val JadeBambooSpec = ThemeSpec(
    colors = lightColorScheme(
        primary = Color(0xFF0F7B6C),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFCDEEE5),
        onPrimaryContainer = Color(0xFF053730),
        secondary = Color(0xFF4B7F52),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFD9EEDB),
        onSecondaryContainer = Color(0xFF153A1B),
        tertiary = Color(0xFFC58227),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFFBE9CA),
        onTertiaryContainer = Color(0xFF563405),
        error = Color(0xFFC93D3D),
        onError = Color.White,
        errorContainer = Color(0xFFFEE2E2),
        onErrorContainer = Color(0xFF7A1919),
        background = Color(0xFFECF4F0),
        onBackground = Color(0xFF13241E),
        surface = Color(0xFFFBFEFC),
        onSurface = Color(0xFF13241E),
        surfaceVariant = Color(0xFFDFECE6),
        onSurfaceVariant = Color(0xFF4D665C),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF4FAF7),
        surfaceContainer = Color(0xFFE5F0EB),
        surfaceContainerHigh = Color(0xFFD8E8E0),
        outline = Color(0xFFAEC8BC),
        outlineVariant = Color(0xFFD0E3DA)
    ),
    atmosphere = ShichengAtmosphere(
        style = AppThemeStyle.JADE_BAMBOO,
        isDark = false,
        canvasTop = Color(0xFFDDF0E7),
        canvasMid = Color(0xFFEEF6F2),
        canvasBottom = Color(0xFFF1F5E8),
        glowPrimary = Color(0xFF10B981).copy(alpha = 0.16f),
        glowSecondary = Color(0xFFF59E0B).copy(alpha = 0.12f),
        heroStart = Color(0xFF0A433C),
        heroMid = Color(0xFF127566),
        heroEnd = Color(0xFF3E8E63),
        cardSurface = Color(0xF6FCFFFD),
        cardSurfaceElevated = Color(0xFFE8F3EE),
        tonalPillBg = Color(0xFFE0EDE7),
        selectedPillStart = Color(0xFFCAEFE5),
        selectedPillEnd = Color(0xFFD9EED9),
        navBarSurface = Color(0xF2F7FCF9)
    )
)

// 6. 极光深海 (Aurora Abyss — Deep Teal-Navy Gradient)
private val AuroraAbyssSpec = ThemeSpec(
    colors = darkColorScheme(
        primary = Color(0xFF67C4FF),
        onPrimary = Color(0xFF03233A),
        primaryContainer = Color(0xFF13395B),
        onPrimaryContainer = Color(0xFFD1ECFF),
        secondary = Color(0xFF4EE0CA),
        onSecondary = Color(0xFF00322B),
        secondaryContainer = Color(0xFF0E4442),
        onSecondaryContainer = Color(0xFFC1FAF0),
        tertiary = Color(0xFF9EA8FF),
        onTertiary = Color(0xFF171E5C),
        tertiaryContainer = Color(0xFF283173),
        onTertiaryContainer = Color(0xFFE0E4FF),
        error = Color(0xFFFF828C),
        onError = Color(0xFF4F0911),
        errorContainer = Color(0xFF6E1A24),
        onErrorContainer = Color(0xFFFFDEE1),
        background = Color(0xFF07111E),
        onBackground = Color(0xFFECF4FC),
        surface = Color(0xFF101D2E),
        onSurface = Color(0xFFECF4FC),
        surfaceVariant = Color(0xFF17283D),
        onSurfaceVariant = Color(0xFF93ADC7),
        surfaceContainerLowest = Color(0xFF081220),
        surfaceContainerLow = Color(0xFF112033),
        surfaceContainer = Color(0xFF172A41),
        surfaceContainerHigh = Color(0xFF203652),
        outline = Color(0xFF3B5778),
        outlineVariant = Color(0xFF233852)
    ),
    atmosphere = ShichengAtmosphere(
        style = AppThemeStyle.AURORA_ABYSS,
        isDark = true,
        canvasTop = Color(0xFF081B2E),
        canvasMid = Color(0xFF07111F),
        canvasBottom = Color(0xFF061A24),
        glowPrimary = Color(0xFF38BDF8).copy(alpha = 0.22f),
        glowSecondary = Color(0xFF2DD4BF).copy(alpha = 0.18f),
        heroStart = Color(0xFF0F2C52),
        heroMid = Color(0xFF134873),
        heroEnd = Color(0xFF0E6466),
        cardSurface = Color(0xEB122236),
        cardSurfaceElevated = Color(0xFF192D45),
        tonalPillBg = Color(0xFF162940),
        selectedPillStart = Color(0xFF15436B),
        selectedPillEnd = Color(0xFF0E4B4B),
        navBarSurface = Color(0xF00B1726)
    )
)

// 7. 霓虹暗涌 (Cyber Twilight — Indigo-Rose Nocturnal Gradient)
private val CyberTwilightSpec = ThemeSpec(
    colors = darkColorScheme(
        primary = Color(0xFFB49BFF),
        onPrimary = Color(0xFF230E59),
        primaryContainer = Color(0xFF342269),
        onPrimaryContainer = Color(0xFFEBE2FF),
        secondary = Color(0xFFFF88B8),
        onSecondary = Color(0xFF4D0B28),
        secondaryContainer = Color(0xFF5D1F3F),
        onSecondaryContainer = Color(0xFFFFDCEB),
        tertiary = Color(0xFF68D2FF),
        onTertiary = Color(0xFF042A3E),
        tertiaryContainer = Color(0xFF14405C),
        onTertiaryContainer = Color(0xFFD2F1FF),
        error = Color(0xFFFF808E),
        onError = Color(0xFF4E0A14),
        errorContainer = Color(0xFF6C1A28),
        onErrorContainer = Color(0xFFFFDDE1),
        background = Color(0xFF0C0A1B),
        onBackground = Color(0xFFF3EFFC),
        surface = Color(0xFF16132B),
        onSurface = Color(0xFFF3EFFC),
        surfaceVariant = Color(0xFF201B3B),
        onSurfaceVariant = Color(0xFFA79DC4),
        surfaceContainerLowest = Color(0xFF0D0B1D),
        surfaceContainerLow = Color(0xFF17142E),
        surfaceContainer = Color(0xFF211C3E),
        surfaceContainerHigh = Color(0xFF2B254F),
        outline = Color(0xFF4C437A),
        outlineVariant = Color(0xFF302954)
    ),
    atmosphere = ShichengAtmosphere(
        style = AppThemeStyle.CYBER_TWILIGHT,
        isDark = true,
        canvasTop = Color(0xFF1A1136),
        canvasMid = Color(0xFF0E0B1F),
        canvasBottom = Color(0xFF1D0F29),
        glowPrimary = Color(0xFF8B5CF6).copy(alpha = 0.25f),
        glowSecondary = Color(0xFFEC4899).copy(alpha = 0.20f),
        heroStart = Color(0xFF2B1963),
        heroMid = Color(0xFF4F2B94),
        heroEnd = Color(0xFF8E2F6B),
        cardSurface = Color(0xEB181530),
        cardSurfaceElevated = Color(0xFF231E42),
        tonalPillBg = Color(0xFF1F1B3B),
        selectedPillStart = Color(0xFF382470),
        selectedPillEnd = Color(0xFF5D2148),
        navBarSurface = Color(0xF0120F24)
    )
)

// 8. 星夜鎏金 (Obsidian Gold — Luxury Warm Dark)
private val ObsidianGoldSpec = ThemeSpec(
    colors = darkColorScheme(
        primary = Color(0xFFF2BE72),
        onPrimary = Color(0xFF3B2400),
        primaryContainer = Color(0xFF4C3414),
        onPrimaryContainer = Color(0xFFFFE7C2),
        secondary = Color(0xFF6CD9C4),
        onSecondary = Color(0xFF00352C),
        secondaryContainer = Color(0xFF13453D),
        onSecondaryContainer = Color(0xFFC5F7EC),
        tertiary = Color(0xFF8EB1FF),
        onTertiary = Color(0xFF0A2154),
        tertiaryContainer = Color(0xFF1D3263),
        onTertiaryContainer = Color(0xFFDDE7FF),
        error = BrandCrimsonDark,
        onError = Color(0xFF450A0A),
        errorContainer = Color(0xFF6E1A1A),
        onErrorContainer = Color(0xFFFEE2E2),
        background = Color(0xFF09090D),
        onBackground = Color(0xFFF6F3ED),
        surface = Color(0xFF14141A),
        onSurface = Color(0xFFF6F3ED),
        surfaceVariant = Color(0xFF1D1D25),
        onSurfaceVariant = Color(0xFFA8A29A),
        surfaceContainerLowest = Color(0xFF0A0A0E),
        surfaceContainerLow = Color(0xFF15151C),
        surfaceContainer = Color(0xFF1E1E27),
        surfaceContainerHigh = Color(0xFF282834),
        outline = Color(0xFF4A463E),
        outlineVariant = Color(0xFF2D2B28)
    ),
    atmosphere = ShichengAtmosphere(
        style = AppThemeStyle.OBSIDIAN_GOLD,
        isDark = true,
        canvasTop = Color(0xFF17130E),
        canvasMid = Color(0xFF0B0B10),
        canvasBottom = Color(0xFF121016),
        glowPrimary = Color(0xFFF59E0B).copy(alpha = 0.18f),
        glowSecondary = Color(0xFF6366F1).copy(alpha = 0.14f),
        heroStart = Color(0xFF241B11),
        heroMid = Color(0xFF4A3519),
        heroEnd = Color(0xFF273452),
        cardSurface = Color(0xEB15151C),
        cardSurfaceElevated = Color(0xFF201F28),
        tonalPillBg = Color(0xFF1E1E26),
        selectedPillStart = Color(0xFF4B3516),
        selectedPillEnd = Color(0xFF2D2D3D),
        navBarSurface = Color(0xF00E0E14)
    )
)

internal fun themeSpecFor(style: AppThemeStyle): ThemeSpec = when (style) {
    AppThemeStyle.AZURE_MIST -> AzureMistSpec
    AppThemeStyle.SUNSET_AMBER -> SunsetAmberSpec
    AppThemeStyle.WISTERIA_DUSK -> WisteriaDuskSpec
    AppThemeStyle.MORNING_PORCELAIN -> MorningPorcelainSpec
    AppThemeStyle.JADE_BAMBOO -> JadeBambooSpec
    AppThemeStyle.AURORA_ABYSS -> AuroraAbyssSpec
    AppThemeStyle.CYBER_TWILIGHT -> CyberTwilightSpec
    AppThemeStyle.OBSIDIAN_GOLD -> ObsidianGoldSpec
}

fun resolveEffectiveThemeStyle(
    themeMode: AppThemeMode,
    themeStyle: AppThemeStyle,
    systemDark: Boolean
): AppThemeStyle = when (themeMode) {
    AppThemeMode.SYSTEM -> if (systemDark) themeStyle.darkCounterpart() else themeStyle.lightCounterpart()
    AppThemeMode.LIGHT -> themeStyle.lightCounterpart()
    AppThemeMode.DARK -> themeStyle.darkCounterpart()
}

val LocalShichengAtmosphere = staticCompositionLocalOf { AzureMistSpec.atmosphere }

/**
 * Draws the active theme's multi-stop atmospheric gradient and dual radial ambient glows
 * directly onto the GPU layer with zero extra child layout nodes.
 */
fun Modifier.shichengAtmosphereBackground(atmosphere: ShichengAtmosphere): Modifier =
    this.drawBehind {
        drawRect(brush = atmosphere.canvasBrush)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(atmosphere.glowPrimary, Color.Transparent),
                center = Offset(size.width * 0.14f, size.height * 0.10f),
                radius = size.minDimension * 0.82f
            ),
            radius = size.minDimension * 0.82f,
            center = Offset(size.width * 0.14f, size.height * 0.10f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(atmosphere.glowSecondary, Color.Transparent),
                center = Offset(size.width * 0.88f, size.height * 0.78f),
                radius = size.minDimension * 0.78f
            ),
            radius = size.minDimension * 0.78f,
            center = Offset(size.width * 0.88f, size.height * 0.78f)
        )
    }

val ShichengShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ShichengTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    themeStyle: AppThemeStyle = AppThemeStyle.AZURE_MIST,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val effectiveStyle = resolveEffectiveThemeStyle(themeMode, themeStyle, systemDark)
    val spec = themeSpecFor(effectiveStyle)
    val isDark = spec.atmosphere.isDark

    val rawColorScheme = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val context = LocalContext.current
        if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        spec.colors
    }

    // Smoothly transition key canvas colors when switching themes so changes glide softly
    val animSpec = tween<Color>(durationMillis = 360, easing = FastOutSlowInEasing)
    val animTop by animateColorAsState(spec.atmosphere.canvasTop, animSpec, label = "atmo_top")
    val animMid by animateColorAsState(spec.atmosphere.canvasMid, animSpec, label = "atmo_mid")
    val animBottom by animateColorAsState(spec.atmosphere.canvasBottom, animSpec, label = "atmo_bot")
    val animPrimaryGlow by animateColorAsState(spec.atmosphere.glowPrimary, animSpec, label = "atmo_glow1")
    val animSecondaryGlow by animateColorAsState(spec.atmosphere.glowSecondary, animSpec, label = "atmo_glow2")
    val animCard by animateColorAsState(spec.atmosphere.cardSurface, animSpec, label = "atmo_card")
    val animNav by animateColorAsState(spec.atmosphere.navBarSurface, animSpec, label = "atmo_nav")

    val resolvedAtmosphere = spec.atmosphere.copy(
        canvasTop = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) rawColorScheme.background else animTop,
        canvasMid = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) rawColorScheme.background else animMid,
        canvasBottom = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) rawColorScheme.surfaceContainerLow else animBottom,
        glowPrimary = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) rawColorScheme.primary.copy(alpha = 0.14f) else animPrimaryGlow,
        glowSecondary = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) rawColorScheme.tertiary.copy(alpha = 0.12f) else animSecondaryGlow,
        cardSurface = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) rawColorScheme.surface else animCard,
        navBarSurface = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) rawColorScheme.surfaceContainerLow else animNav
    )

    CompositionLocalProvider(
        LocalShichengAtmosphere provides resolvedAtmosphere,
        androidx.compose.material3.LocalContentColor provides rawColorScheme.onBackground
    ) {
        MaterialTheme(
            colorScheme = rawColorScheme,
            typography = ShichengTypography,
            shapes = ShichengShapes
        ) {
            androidx.compose.material3.ProvideTextStyle(
                value = ShichengTypography.bodyLarge,
                content = content
            )
        }
    }
}
