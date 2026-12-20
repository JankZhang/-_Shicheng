package com.example.ui.focus

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.FocusComboStatus
import com.example.ui.components.EditorialSurfaceCard
import com.example.ui.components.pressScale
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.FocusMidnightBottom
import com.example.ui.theme.FocusMidnightTop
import com.example.ui.theme.HeroGoldWarm
import com.example.ui.theme.MonoNumeralStyle
import kotlinx.coroutines.delay

/**
 * 10-second calm breathing prelude before launching a focus round.
 * Helps users detach from notifications, breathe deeply, and enter flow intentionally,
 * with a zero-friction instant skip button.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FocusBreathPreludeOverlay(
    boundTaskTitle: String?,
    onReadyToStart: () -> Unit,
    onCancel: () -> Unit
) {
    var secondsLeft by remember { mutableIntStateOf(10) }

    LaunchedEffect(Unit) {
        while (secondsLeft > 0) {
            delay(1000L)
            secondsLeft--
        }
        onReadyToStart()
    }

    val breathPrompt = remember(secondsLeft) {
        when {
            secondsLeft >= 7 -> "深深吸气，放下杂念"
            secondsLeft >= 4 -> "屏息片刻，收拢心神"
            else -> "缓缓呼气，准备进入心流"
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "prelude_breath")
    val haloScale by infiniteTransition.animateFloat(
        initialValue = 0.82f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "prelude_halo_scale"
    )

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            FocusMidnightTop,
                            FocusMidnightBottom,
                            Color(0xFF0A101E)
                        )
                    )
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp)
                .testTag("focus_breath_prelude_overlay"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.10f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SelfImprovement,
                            contentDescription = null,
                            tint = HeroGoldWarm,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "10 秒入静启动仪式",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.92f),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Box(
                    modifier = Modifier.size(210.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val baseRadius = size.minDimension / 2f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    HeroGoldWarm.copy(alpha = 0.28f),
                                    BrandTeal.copy(alpha = 0.14f),
                                    Color.Transparent
                                )
                            ),
                            radius = (baseRadius * haloScale).coerceAtMost(baseRadius)
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.12f),
                            radius = baseRadius * 0.64f
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = secondsLeft.toString(),
                            style = MonoNumeralStyle.copy(
                                fontSize = 56.sp,
                                lineHeight = 62.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        )
                        Text(
                            text = breathPrompt,
                            style = MaterialTheme.typography.labelMedium,
                            color = HeroGoldWarm
                        )
                    }
                }

                if (!boundTaskTitle.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White.copy(alpha = 0.10f)
                    ) {
                        Text(
                            text = "本轮专注：$boundTaskTitle",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.92f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("🥤 水杯就位", "🔕 屏幕静音", "🎯 本轮只做这一件").forEach { cue ->
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.10f)
                        ) {
                            Text(
                                text = cue,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.86f),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("focus_prelude_cancel_btn")
                    ) {
                        Text("取消", color = Color.White.copy(alpha = 0.72f))
                    }
                    Button(
                        onClick = onReadyToStart,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HeroGoldWarm,
                            contentColor = FocusMidnightTop
                        ),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .pressScale()
                            .testTag("focus_prelude_skip_btn")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("跳过，立即开始", fontWeight = FontWeight.Bold)
                    }
                }

                Text(
                    text = "可在「专注设置」中随时关闭 10 秒呼吸前奏",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.50f),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/**
 * Focus Combo Chain Pill rendered on FocusScreen:
 * Shows today's qualifying focus rounds (>= 5 min), current Combo multiplier,
 * earned bonus beans, and next-round reward preview without clipping on narrow screens.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FocusComboPill(
    combo: FocusComboStatus,
    modifier: Modifier = Modifier
) {
    val hasCombo = combo.qualifyingRoundsToday > 0
    val accentColor = if (hasCombo) BrandAmber else MaterialTheme.colorScheme.primary

    EditorialSurfaceCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("focus_combo_chain_card"),
        containerColor = if (hasCombo) {
            BrandAmber.copy(alpha = 0.11f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        borderColor = if (hasCombo) {
            BrandAmber.copy(alpha = 0.30f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (hasCombo) Icons.Default.LocalFireDepartment else Icons.Default.Bolt,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (hasCombo) {
                            "今日专注连击 · 已完成 ${combo.qualifyingRoundsToday} 轮"
                        } else {
                            "今日专注连击链条"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = accentColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = if (hasCombo) combo.currentMultiplierLabel else "待点亮",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (!hasCombo) {
                    Text(
                        text = "完成首轮 ≥5 分钟专注即点亮连击，第 2/3/4+ 轮分别额外奖 +3/+5/+8 拾光豆（日上限 +${combo.dailyCapBeans} 豆）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    if (combo.todayBonusBeansEarned > 0) {
                        Surface(
                            shape = CircleShape,
                            color = BrandAmber.copy(alpha = 0.15f)
                        ) {
                            Text(
                                text = "🪙 连击已奖 +${combo.todayBonusBeansEarned} 豆",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = BrandAmber,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }
                    val nextTip = if (combo.nextRoundBonusBeans > 0) {
                        "下轮达成 ${combo.nextMultiplierLabel} · 额外 +${combo.nextRoundBonusBeans} 豆"
                    } else {
                        "今日连击加成已达上限 +${combo.dailyCapBeans} 豆 ✨"
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            text = nextTip,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Animated combo celebration badge shown ONLY when a focus round completes.
 */
@Composable
fun FocusComboCompletionBurstBadge(
    combo: FocusComboStatus,
    completedAtKey: Long,
    modifier: Modifier = Modifier
) {
    if (combo.qualifyingRoundsToday <= 0) return
    var appeared by remember(completedAtKey) { mutableStateOf(false) }
    LaunchedEffect(completedAtKey) {
        appeared = true
    }
    val popScale by animateFloatAsState(
        targetValue = if (appeared) 1f else 0.72f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "focus_combo_pop_scale"
    )
    val glowPulse by rememberInfiniteTransition(label = "combo_glow").animateFloat(
        initialValue = 0.22f,
        targetValue = 0.36f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "combo_glow_alpha"
    )

    Surface(
        shape = CircleShape,
        color = HeroGoldWarm.copy(alpha = glowPulse),
        border = BorderStroke(1.dp, HeroGoldWarm.copy(alpha = 0.65f)),
        modifier = modifier
            .graphicsLayer {
                scaleX = popScale
                scaleY = popScale
            }
            .testTag("focus_combo_completion_badge")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.LocalFireDepartment,
                contentDescription = null,
                tint = HeroGoldWarm,
                modifier = Modifier.size(16.dp)
            )
            val label = buildString {
                append("连击 ")
                append(combo.currentMultiplierLabel)
                append(" · 今日第 ")
                append(combo.qualifyingRoundsToday)
                append(" 轮")
                if (combo.todayBonusBeansEarned > 0) {
                    append(" · 累计 +${combo.todayBonusBeansEarned} 豆")
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = HeroGoldWarm,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * ModalBottomSheet for configuring Courage Stake (勇气押注).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FocusStakeBottomSheet(
    selectedStake: Int,
    availableBeans: Int,
    recoveryPoolBeans: Int,
    onSelectStake: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("focus_stake_bottom_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "🪙 勇气押注",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = CircleShape,
                    color = BrandAmber.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = "可用 $availableBeans 豆",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = BrandAmber,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = "本轮专注开始前押入少量拾光豆：顺利完成即可拿回本金并额外赢取 50% 奖励；中途放弃将暂存至待赎回池，下次完成 1 轮 ≥10 分钟专注即可全额领回。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(0, 5, 10, 20).forEach { amt ->
                    val enabled = amt == 0 || availableBeans >= amt
                    val selected = selectedStake == amt
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = when {
                            selected -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = if (selected) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        } else null,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = enabled) {
                                onSelectStake(amt)
                                onDismiss()
                            }
                            .testTag("focus_stake_chip_$amt")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (amt == 0) "不押注" else "${amt} 豆",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                                    selected -> MaterialTheme.colorScheme.onPrimaryContainer
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Text(
                                text = if (amt == 0) "常规模式" else "完成 +${(amt + 1) / 2} 豆",
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                    selected -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }

            if (recoveryPoolBeans > 0) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = BrandTeal.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "🌱 待赎回池当前有 $recoveryPoolBeans 豆，完成 1 轮 ≥10 分钟专注自动全额领回。",
                        style = MaterialTheme.typography.labelMedium,
                        color = BrandTeal,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

/**
 * ModalBottomSheet for configuring Flowtime silent auto-overtime (心流顺延).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusFlowtimeBottomSheet(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("focus_flowtime_bottom_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "🌊 心流顺延",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggle(!enabled) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "到点静音自动顺延",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (enabled) "已开启 · 到点不振动不打断" else "已关闭 · 到点按设定提醒结算",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = onToggle,
                        modifier = Modifier.testTag("focus_flowtime_switch")
                    )
                }
            }

            Text(
                text = "开启后，当番茄钟或倒计时到达设定时长时不会振动或弹窗打断，自动转入正计时继续累计心流时长，直到你主动结束，再按实际专注时长按比例建议休息。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(8.dp))
        }
    }
}

