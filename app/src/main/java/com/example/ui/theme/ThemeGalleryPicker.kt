package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.pressScale

/**
 * Reusable borderless tonal pill chip — zero outlines, distinguishes selection
 * purely via soft color & luminance transition.
 */
@Composable
fun TonalPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val atmosphere = LocalShichengAtmosphere.current
    val bg by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            atmosphere.tonalPillBg
        },
        animationSpec = tween(200),
        label = "tonal_chip_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(200),
        label = "tonal_chip_fg"
    )
    Surface(
        modifier = modifier
            .heightIn(min = 36.dp)
            .pressScale(pressedScale = 0.96f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = bg,
        contentColor = contentColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (leadingIcon != null) leadingIcon()
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Borderless tonal segmented bar distinguishing active selection via smooth
 * luminance & primary-container tint instead of M3 segmented outlines.
 */
@Composable
fun <T> TonalSegmentedTabs(
    items: List<T>,
    selectedItem: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String? = null
) {
    val atmosphere = LocalShichengAtmosphere.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = atmosphere.tonalPillBg,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { idx, item ->
                val selected = item == selectedItem
                val itemBg by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    animationSpec = tween(200),
                    label = "seg_bg_$idx"
                )
                val itemFg by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(200),
                    label = "seg_fg_$idx"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(itemBg)
                        .clickable { onSelect(item) }
                        .then(
                            if (testTagPrefix != null) Modifier.testTag("${testTagPrefix}_${item.toString().lowercase()}")
                            else Modifier
                        )
                        .padding(horizontal = 6.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = labelOf(item),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = itemFg,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Borderless FilterChip color defaults matching the soft tonal selection aesthetic.
 */
@Composable
fun shichengTonalFilterChipColors() = androidx.compose.material3.FilterChipDefaults.filterChipColors(
    containerColor = LocalShichengAtmosphere.current.tonalPillBg,
    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
)

/**
 * Visual multi-theme studio gallery showing live gradient/light/dark previews
 * with zero borders (relying purely on color & luminance elevation).
 */
@Composable
fun ThemeStyleGallery(
    selectedStyle: AppThemeStyle,
    onSelectStyle: (AppThemeStyle) -> Unit,
    modifier: Modifier = Modifier,
    showCategoryFilter: Boolean = true,
    compact: Boolean = false
) {
    var activeCategory by remember { mutableStateOf<AppThemeCategory?>(null) }
    val filteredStyles = remember(activeCategory) {
        if (activeCategory == null) AppThemeStyle.entries
        else AppThemeStyle.entries.filter { it.category == activeCategory }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (showCategoryFilter) {
            val atmosphere = LocalShichengAtmosphere.current
            val filterItems: List<Pair<AppThemeCategory?, String>> = remember {
                listOf(null to "全部") + AppThemeCategory.entries.map { it to it.label }
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = atmosphere.tonalPillBg,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    filterItems.forEach { (cat, label) ->
                        val selected = activeCategory == cat
                        val itemBg by animateColorAsState(
                            targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                            animationSpec = tween(200),
                            label = "theme_cat_bg_${cat?.name ?: "all"}"
                        )
                        val itemFg by animateColorAsState(
                            targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            animationSpec = tween(200),
                            label = "theme_cat_fg_${cat?.name ?: "all"}"
                        )
                        Box(
                            modifier = Modifier
                                .weight(if (cat == null) 0.68f else 1f)
                                .heightIn(min = 34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(itemBg)
                                .clickable { activeCategory = cat }
                                .testTag("theme_category_${cat?.name?.lowercase() ?: "all"}")
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = itemFg,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        val rows = remember(filteredStyles) { filteredStyles.chunked(2) }
        rows.forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { style ->
                    ThemePreviewCard(
                        style = style,
                        selected = selectedStyle == style,
                        compact = compact,
                        onClick = { onSelectStyle(style) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ThemePreviewCard(
    style: AppThemeStyle,
    selected: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spec = remember(style) { themeSpecFor(style) }
    val atmo = spec.atmosphere
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.015f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "theme_card_scale_${style.name}"
    )
    val wrapperColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = tween(220),
        label = "theme_card_wrap_${style.name}"
    )

    Surface(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .pressScale(pressedScale = 0.97f)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("theme_style_${style.name.lowercase()}"),
        shape = RoundedCornerShape(18.dp),
        color = wrapperColor,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier.padding(if (compact) 7.dp else 9.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            // Miniature live atmospheric preview canvas (borderless layered luminance)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (compact) 58.dp else 72.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .drawBehind {
                        drawRect(brush = atmo.canvasBrush)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(atmo.glowPrimary, Color.Transparent),
                                center = Offset(size.width * 0.18f, size.height * 0.22f),
                                radius = size.maxDimension * 0.65f
                            ),
                            radius = size.maxDimension * 0.65f,
                            center = Offset(size.width * 0.18f, size.height * 0.22f)
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(atmo.glowSecondary, Color.Transparent),
                                center = Offset(size.width * 0.85f, size.height * 0.82f),
                                radius = size.maxDimension * 0.60f
                            ),
                            radius = size.maxDimension * 0.60f,
                            center = Offset(size.width * 0.85f, size.height * 0.82f)
                        )
                    }
                    .padding(8.dp)
            ) {
                // Mini hero bar + mini tonal card
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .height(12.dp)
                                .width(42.dp)
                                .clip(CircleShape)
                                .background(atmo.heroBrush)
                        )
                        if (selected) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(spec.colors.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "已选主题",
                                    tint = spec.colors.onPrimary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(spec.colors.secondary)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(if (compact) 20.dp else 24.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(atmo.cardSurface)
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.62f)
                                    .height(5.dp)
                                    .clip(CircleShape)
                                    .background(spec.colors.onSurface.copy(alpha = 0.28f))
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(if (compact) 20.dp else 24.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(atmo.selectedPillBrush)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = style.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!compact) {
                        Text(
                            text = style.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                ) {
                    Text(
                        text = when (style.category) {
                            AppThemeCategory.GRADIENT -> "渐变"
                            AppThemeCategory.LIGHT -> "浅色"
                            AppThemeCategory.DARK -> "深色"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}
