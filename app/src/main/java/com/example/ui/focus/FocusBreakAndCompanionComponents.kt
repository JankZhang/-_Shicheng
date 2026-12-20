package com.example.ui.focus

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.ScreenLockRotation
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.system.FocusPhase
import com.example.system.FocusUiState
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.HeroGoldWarm
import kotlinx.coroutines.delay

/**
 * Light Beans Stake Commitment selector shown inside Focus Hero Card while IDLE.
 * Uses gentle loss-aversion: completing earns +50% bonus beans; aborting parks beans in
 * the Recovery Pool until the next >=10 min completed focus.
 */
@Composable
fun FocusStakeSelectorRow(
    selectedStake: Int,
    availableBeans: Int,
    recoveryPoolBeans: Int,
    onSelectStake: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "🪙 勇气押注:",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.72f)
            )
            listOf(0, 5, 10, 20).forEach { amt ->
                val enabled = amt == 0 || availableBeans >= amt
                val selected = selectedStake == amt
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = when {
                        selected && amt > 0 -> HeroGoldWarm.copy(alpha = 0.28f)
                        selected -> Color.White.copy(alpha = 0.18f)
                        else -> Color.White.copy(alpha = 0.08f)
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(enabled = enabled) { onSelectStake(amt) }
                        .testTag("focus_stake_chip_$amt")
                ) {
                    Text(
                        text = if (amt == 0) "不押注" else "${amt}豆(+${(amt + 1) / 2})",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = when {
                            !enabled -> Color.White.copy(alpha = 0.30f)
                            selected && amt > 0 -> HeroGoldWarm
                            else -> Color.White.copy(alpha = 0.86f)
                        },
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
        }
        if (recoveryPoolBeans > 0) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = BrandTeal.copy(alpha = 0.22f)
            ) {
                Text(
                    text = "🌱 待赎回池 $recoveryPoolBeans 豆 · 完成 1 轮 ≥10 分钟专注自动全额领回",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.90f),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }
    }
}

/**
 * Flip-to-Focus physical posture strip & lifted-phone grace countdown alert.
 */
@Composable
fun FocusFlipToFocusBanner(
    isIdle: Boolean,
    isPaused: Boolean = false,
    isFaceDown: Boolean,
    liftGraceSecondsRemaining: Int?,
    modifier: Modifier = Modifier
) {
    val isAlert = liftGraceSecondsRemaining != null
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (isAlert) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.ScreenLockRotation,
                contentDescription = null,
                tint = if (isAlert) MaterialTheme.colorScheme.error else BrandTeal,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        isAlert -> "📱 检测到拿起手机 · ${liftGraceSecondsRemaining} 秒内扣回桌面继续专注"
                        isIdle && isFaceDown -> "检测到屏幕朝下 · 即将自动启动专注…"
                        isIdle -> "翻转专注已开启：将手机屏幕朝下扣在桌面即可自动计时"
                        isPaused && isFaceDown -> "检测到屏幕朝下 · 即将自动恢复专注…"
                        isPaused -> "专注已暂停：将手机屏幕朝下扣回桌面即可自动恢复"
                        isFaceDown -> "手机已扣置桌面 · 安心沉浸当前任务"
                        else -> "翻转护航开启中：将手机扣在桌面可防中途拿屏走神"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isAlert) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/**
 * Break-time Anti-Drift Recovery Card:
 * Replaces aimless short-video scrolling during breaks with a 4-7-8 breathing orb,
 * off-screen recovery checklist, and an optional "Keep Blocker Active During Break" toggle.
 */
@Composable
fun BreakRecoveryCard(
    breakKeepBlockingEnabled: Boolean,
    onToggleBreakKeepBlocking: (Boolean) -> Unit,
    isActiveTab: Boolean = true,
    modifier: Modifier = Modifier
) {
    // 19-second 4-7-8 breathing phase loop (pauses cleanly when Focus tab is not active)
    var breathSec by remember { mutableIntStateOf(0) }
    LaunchedEffect(isActiveTab) {
        if (!isActiveTab) return@LaunchedEffect
        while (true) {
            delay(1000L)
            breathSec = (breathSec + 1) % 19
        }
    }
    val (breathLabel, targetScale) = when {
        breathSec < 4 -> "鼻吸气 · ${4 - breathSec}s" to 1.18f
        breathSec < 11 -> "轻屏息 · ${11 - breathSec}s" to 1.18f
        else -> "缓呼气 · ${19 - breathSec}s" to 0.84f
    }
    val pulse = if (isActiveTab) {
        val infiniteTransition = rememberInfiniteTransition(label = "break_breath_glow")
        val animatedPulse by infiniteTransition.animateFloat(
            initialValue = 0.94f,
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(
                animation = tween(2200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "break_pulse"
        )
        animatedPulse
    } else {
        1f
    }
    val checklist = remember {
        listOf("👀 远眺窗外 20 秒，放松睫状肌", "💧 站起来喝一口温水", "🧘 慢慢转动肩颈 3 圈")
    }
    var doneSet by remember { mutableStateOf(emptySet<Int>()) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = BrandTeal.copy(alpha = 0.12f)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .scale(if (targetScale > 1f) pulse * 1.06f else 0.90f)
                        .clip(CircleShape)
                        .background(Brush.radialGradient(listOf(BrandTeal.copy(alpha = 0.65f), BrandTeal.copy(alpha = 0.18f)))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.SelfImprovement,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "科学微休息 · 防刷手机滑坡",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "4-7-8 呼吸引导：$breathLabel",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = BrandTeal
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                checklist.forEachIndexed { idx, label ->
                    val checked = idx in doneSet
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                doneSet = if (checked) doneSet - idx else doneSet + idx
                            }
                            .padding(vertical = 4.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (checked) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (checked) BrandTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "休息期继续拦截分心应用",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        "防止 5 分钟休息滑入短视频 1 小时",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = breakKeepBlockingEnabled,
                    onCheckedChange = onToggleBreakKeepBlocking,
                    modifier = Modifier.testTag("break_keep_blocking_switch")
                )
            }
        }
    }
}

/**
 * Handcrafted stationery-style "Note to Self" card (给自己的纸条):
 * Warm ivory/parchment card in light mode, warm amber-obsidian stationery on dark/fullscreen canvases,
 * with a vertical gold bookmark stripe, delicate header rule, and calligraphy quote framing.
 */
@Composable
fun FocusNoteToSelfCard(
    note: String,
    onDarkCanvas: Boolean = false,
    dimmed: Boolean = false,
    modifier: Modifier = Modifier
) {
    val cleanNote = note.trim()
    if (cleanNote.isEmpty()) return

    val isDarkTheme = com.example.ui.theme.LocalShichengAtmosphere.current.isDark
    val useDarkPalette = onDarkCanvas || isDarkTheme
    val textAlpha = if (dimmed) 0.62f else 0.94f

    val cardBg = when {
        onDarkCanvas && dimmed -> Color(0xFF1A1611).copy(alpha = 0.72f)
        onDarkCanvas -> Color(0xFF231D15).copy(alpha = 0.88f)
        isDarkTheme -> Color(0xFF231D16)
        else -> Color(0xFFFFFBF0)
    }
    val borderColor = when {
        onDarkCanvas -> HeroGoldWarm.copy(alpha = if (dimmed) 0.22f else 0.42f)
        isDarkTheme -> HeroGoldWarm.copy(alpha = 0.34f)
        else -> Color(0xFFE7C888)
    }
    val accentBarColor = if (useDarkPalette) HeroGoldWarm.copy(alpha = textAlpha) else BrandAmber
    val headerColor = if (useDarkPalette) HeroGoldWarm.copy(alpha = textAlpha * 0.90f) else Color(0xFF9A6314)
    val bodyColor = if (useDarkPalette) Color(0xFFFFF6E5).copy(alpha = textAlpha) else Color(0xFF3E2C14)
    val dividerColor = if (useDarkPalette) HeroGoldWarm.copy(alpha = 0.20f) else Color(0xFFEBD6A7)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("focus_note_to_self_card"),
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor),
        shadowElevation = if (useDarkPalette) 0.dp else 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Warm vertical bookmark ribbon
            Box(
                modifier = Modifier
                    .size(width = 3.5.dp, height = 46.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(accentBarColor, accentBarColor.copy(alpha = 0.38f))
                        )
                    )
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "💌 给自己的纸条",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = headerColor
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(1.dp)
                            .background(dividerColor)
                    )
                    Text(
                        text = "✦",
                        style = MaterialTheme.typography.labelSmall,
                        color = headerColor.copy(alpha = 0.72f)
                    )
                }
                Text(
                    text = "「$cleanNote」",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = bodyColor,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Quiet Offline Study Desk Companion + Handcrafted Stationery Note-to-Self Card.
 * Shown gently inside Fullscreen Focus and on the main Focus screen to reduce loneliness without social noise.
 */
@Composable
fun FocusDeskCompanionBanner(
    focusState: FocusUiState,
    noteToSelf: String,
    dimmed: Boolean = false,
    onDarkCanvas: Boolean = true,
    modifier: Modifier = Modifier
) {
    val total = focusState.totalPhaseSeconds.coerceAtLeast(1)
    val elapsedFrac = when (focusState.phase) {
        FocusPhase.STOPWATCH -> (focusState.displaySeconds / 1500f).coerceIn(0f, 1f)
        FocusPhase.FOCUSING, FocusPhase.COUNTDOWN -> ((total - focusState.displaySeconds).toFloat() / total).coerceIn(0f, 1f)
        FocusPhase.FLOW_OVERTIME -> 1f
        else -> 0f
    }
    val (stageTitle, stageLine) = when {
        focusState.phase == FocusPhase.IDLE ->
            "书桌暖灯 · 静候落座" to "案头暖灯已为你点亮，随时开启今天的专注时光。"
        focusState.phase == FocusPhase.SHORT_BREAK || focusState.phase == FocusPhase.LONG_BREAK ->
            "暖灯小憩" to "书桌暖灯为你留着，闭眼舒展片刻再继续。"
        focusState.phase == FocusPhase.FLOW_OVERTIME ->
            "心流顺延 · 深度沉浸" to "本轮目标已达成，正处于难得的心流状态，顺着这份惯性继续往前。"
        elapsedFrac < 0.2f ->
            "书桌点灯 · 破冰起步" to "最难的前几分钟已经跨过，我在书桌旁陪你稳稳开篇。"
        elapsedFrac < 0.65f ->
            "伏案深潜 · 渐入心流" to "外界喧嚣已隔绝，此刻只需照亮眼前的这一小步。"
        elapsedFrac < 0.90f ->
            "余光稳进 · 即将抵达" to "已经走过大半程，稳住呼吸，把这一轮漂亮收官。"
        else ->
            "最后冲刺 · 即将收卷" to "马上就能收获本轮拾光豆，坚持完最后这几分钟！"
    }

    val isDarkTheme = com.example.ui.theme.LocalShichengAtmosphere.current.isDark
    val useDarkPalette = onDarkCanvas || isDarkTheme
    val textAlpha = if (dimmed) 0.60f else 0.92f
    val containerColor = when {
        onDarkCanvas -> Color.White.copy(alpha = if (dimmed) 0.05f else 0.10f)
        isDarkTheme -> Color(0xFF1B1C24)
        else -> Color(0xFFFFFDF7)
    }
    val containerBorder = when {
        onDarkCanvas -> HeroGoldWarm.copy(alpha = if (dimmed) 0.14f else 0.24f)
        isDarkTheme -> HeroGoldWarm.copy(alpha = 0.22f)
        else -> Color(0xFFEDE1C5)
    }
    val titleColor = if (useDarkPalette) HeroGoldWarm.copy(alpha = textAlpha) else Color(0xFF9A6314)
    val lineColor = if (useDarkPalette) Color.White.copy(alpha = textAlpha * 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = modifier.widthIn(max = if (onDarkCanvas) 360.dp else 600.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = containerColor,
            border = androidx.compose.foundation.BorderStroke(1.dp, containerBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    HeroGoldWarm.copy(alpha = if (dimmed) 0.22f else 0.36f),
                                    HeroGoldWarm.copy(alpha = 0.06f)
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Lightbulb,
                        contentDescription = null,
                        tint = titleColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stageTitle,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = titleColor
                    )
                    Text(
                        text = stageLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = lineColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (noteToSelf.isNotBlank()) {
            FocusNoteToSelfCard(
                note = noteToSelf,
                onDarkCanvas = onDarkCanvas,
                dimmed = dimmed
            )
        }
    }
}

