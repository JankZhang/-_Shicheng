package com.example.ui.focus

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.system.FocusSoundTrack
import com.example.ui.components.ShichengMotion
import com.example.ui.components.pressScale
import com.example.ui.theme.BrandTealDark
import com.example.ui.theme.FocusMidnightTop
import com.example.ui.theme.HeroGoldWarm

/**
 * Compact glassmorphic sound control pill shown ONLY inside Fullscreen Focus.
 * - Left section: quick mute/play toggle.
 * - Right section: displays active track name and opens the in-fullscreen track picker.
 */
@Composable
fun FocusFullscreenSoundPill(
    isPlaying: Boolean,
    activeTrack: FocusSoundTrack,
    pickerExpanded: Boolean,
    onTogglePlay: () -> Unit,
    onTogglePicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.heightIn(min = 48.dp),
        shape = CircleShape,
        color = Color(0xFF141824).copy(alpha = if (isPlaying || pickerExpanded) 0.86f else 0.68f)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
        ) {
            // Quick play / mute button
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .pressScale()
                    .clip(CircleShape)
                    .background(if (isPlaying) HeroGoldWarm.copy(alpha = 0.20f) else Color.Transparent)
                    .clickable(onClick = onTogglePlay)
                    .testTag("focus_fullscreen_sound_toggle"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                    contentDescription = if (isPlaying) "关闭专注声景" else "开启专注声景",
                    tint = if (isPlaying) HeroGoldWarm else Color.White.copy(alpha = 0.80f),
                    modifier = Modifier.size(20.dp)
                )
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(20.dp)
                    .background(Color.White.copy(alpha = 0.14f))
            )

            // Track name + picker button
            Row(
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .pressScale()
                    .clip(CircleShape)
                    .clickable(onClick = onTogglePicker)
                    .padding(start = 10.dp, end = 12.dp)
                    .testTag("focus_fullscreen_sound_picker_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isPlaying) {
                    AnimatedSoundBars(color = HeroGoldWarm)
                } else {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = if (isPlaying) activeTrack.title else "声景 · ${activeTrack.title}",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isPlaying) Color.White else Color.White.copy(alpha = 0.84f),
                    fontWeight = if (isPlaying) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = if (pickerExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = "选择声景曲目",
                    tint = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * In-fullscreen glassmorphic track picker overlay.
 * Rendered inside FocusFullscreenOverlay so system bars stay strictly hidden in immersive mode.
 */
@Composable
fun FocusFullscreenSoundPickerOverlay(
    visible: Boolean,
    isPlaying: Boolean,
    activeTrack: FocusSoundTrack,
    volume: Float = 0.72f,
    secondaryTrack: FocusSoundTrack? = null,
    secondaryVolume: Float = 0.45f,
    continueOutsideFullscreen: Boolean = false,
    onSelectTrack: (FocusSoundTrack) -> Unit,
    onToggleMute: () -> Unit,
    onVolumeChange: (Float) -> Unit = {},
    onSelectSecondaryTrack: (FocusSoundTrack?) -> Unit = {},
    onSecondaryVolumeChange: (Float) -> Unit = {},
    onToggleContinueOutside: (Boolean) -> Unit = {},
    onDismiss: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200, easing = ShichengMotion.EmphasizedDecelerate)),
        exit = fadeOut(tween(160, easing = ShichengMotion.EmphasizedAccelerate)),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = scaleIn(
                    initialScale = 0.92f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ) + fadeIn(tween(220)),
                exit = scaleOut(targetScale = 0.94f, animationSpec = tween(150)) + fadeOut(tween(140))
            ) {
                Surface(
                    modifier = Modifier
                        .widthIn(max = 400.dp)
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .testTag("focus_sound_picker_panel"),
                    shape = RoundedCornerShape(28.dp),
                    color = Color(0xFF131826).copy(alpha = 0.96f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "专注声景与轻音乐",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "立体声现场柔滤合成 · 点击即听",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.62f)
                                )
                            }
                            if (isPlaying) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.12f),
                                    modifier = Modifier
                                        .pressScale()
                                        .clip(CircleShape)
                                        .clickable(onClick = onToggleMute)
                                        .testTag("focus_sound_picker_mute")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.VolumeOff,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.85f),
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            "静音",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White.copy(alpha = 0.9f)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(4.dp))
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.size(40.dp).testTag("focus_sound_picker_close")
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "关闭选曲面板",
                                    tint = Color.White.copy(alpha = 0.78f)
                                )
                            }
                        }

                        Spacer(Modifier.height(2.dp))

                        FocusSoundTrack.entries.forEach { track ->
                            val isSelected = track == activeTrack
                            val isTrackPlaying = isSelected && isPlaying
                            SoundTrackRow(
                                track = track,
                                isSelected = isSelected,
                                isPlaying = isTrackPlaying,
                                onClick = {
                                    if (isTrackPlaying) {
                                        onToggleMute()
                                    } else {
                                        onSelectTrack(track)
                                    }
                                }
                            )
                        }

                        // Volume & continue-outside-fullscreen controls
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color.White.copy(alpha = 0.065f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (volume <= 0.02f) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                            contentDescription = "声景音量",
                                            tint = HeroGoldWarm,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "声景音量",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = Color.White,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    Text(
                                        text = "${(volume * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = HeroGoldWarm,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VolumeDown,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.55f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Slider(
                                        value = volume,
                                        onValueChange = onVolumeChange,
                                        valueRange = 0f..1f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = HeroGoldWarm,
                                            activeTrackColor = HeroGoldWarm,
                                            inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("focus_sound_volume_slider")
                                    )
                                    Icon(
                                        imageVector = Icons.Default.VolumeUp,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.55f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                // Dual-track ambient layer mixer
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "双轨混音叠加（可选，如 钢琴 + 细雨）",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = 0.88f),
                                        fontWeight = FontWeight.Medium
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        val noneSelected = secondaryTrack == null
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = if (noneSelected) HeroGoldWarm.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .clickable { onSelectSecondaryTrack(null) }
                                        ) {
                                            Text(
                                                "关闭副轨",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (noneSelected) HeroGoldWarm else Color.White.copy(alpha = 0.78f),
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                        FocusSoundTrack.entries.filter { it != activeTrack }.forEach { sec ->
                                            val sel = secondaryTrack == sec
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = if (sel) HeroGoldWarm.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .clickable { onSelectSecondaryTrack(if (sel) null else sec) }
                                            ) {
                                                Text(
                                                    "+ ${sec.title}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (sel) HeroGoldWarm else Color.White.copy(alpha = 0.82f),
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (secondaryTrack != null) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                "副轨音量 ${(secondaryVolume * 100).toInt()}%",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = HeroGoldWarm
                                            )
                                            Slider(
                                                value = secondaryVolume,
                                                onValueChange = onSecondaryVolumeChange,
                                                valueRange = 0f..1f,
                                                colors = SliderDefaults.colors(
                                                    thumbColor = HeroGoldWarm,
                                                    activeTrackColor = HeroGoldWarm,
                                                    inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("focus_secondary_sound_volume_slider")
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onToggleContinueOutside(!continueOutsideFullscreen) }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                        Text(
                                            text = "退出全屏继续播放",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = Color.White,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "离开全屏或切换页面时保持背景白噪音",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.58f)
                                        )
                                    }
                                    Switch(
                                        checked = continueOutsideFullscreen,
                                        onCheckedChange = onToggleContinueOutside,
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = FocusMidnightTop,
                                            checkedTrackColor = HeroGoldWarm,
                                            uncheckedThumbColor = Color.White.copy(alpha = 0.85f),
                                            uncheckedTrackColor = Color.White.copy(alpha = 0.16f),
                                            uncheckedBorderColor = Color.Transparent
                                        ),
                                        modifier = Modifier.testTag("focus_sound_continue_outside_switch")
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

@Composable
private fun SoundTrackRow(
    track: FocusSoundTrack,
    isSelected: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit
) {
    val accentColor = when (track.category) {
        "音乐" -> HeroGoldWarm
        "冥想" -> Color(0xFFB79CED)
        else -> BrandTealDark
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("focus_sound_track_${track.id}"),
        shape = RoundedCornerShape(18.dp),
        color = when {
            isPlaying -> accentColor.copy(alpha = 0.22f)
            isSelected -> Color.White.copy(alpha = 0.12f)
            else -> Color.White.copy(alpha = 0.055f)
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (isPlaying) accentColor else Color.White.copy(alpha = 0.10f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = trackIcon(track),
                    contentDescription = null,
                    tint = if (isPlaying) FocusMidnightTop else accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accentColor.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = track.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
                Text(
                    text = track.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.68f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isPlaying) {
                AnimatedSoundBars(color = accentColor)
            } else {
                Text(
                    text = if (isSelected) "已暂停" else "播放",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSelected) accentColor else Color.White.copy(alpha = 0.54f),
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

private fun trackIcon(track: FocusSoundTrack): ImageVector = when (track) {
    FocusSoundTrack.PIANO_NIGHT -> Icons.Default.Piano
    FocusSoundTrack.MUSIC_BOX -> Icons.Default.AutoAwesome
    FocusSoundTrack.ZEN_CHIMES -> Icons.Default.SelfImprovement
    FocusSoundTrack.WARM_RAIN -> Icons.Default.WaterDrop
    FocusSoundTrack.OCEAN_WAVES -> Icons.Default.Waves
}

@Composable
private fun AnimatedSoundBars(
    color: Color,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "sound_bars")
    val bar1 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(520, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.95f,
        targetValue = 0.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(610, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar3"
    )
    Row(
        modifier = modifier.height(14.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.5.dp)
    ) {
        listOf(bar1, bar2, bar3).forEach { frac ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight(frac)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}
