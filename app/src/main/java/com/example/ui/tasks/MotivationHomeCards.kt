package com.example.ui.tasks

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.DateTimeUtil
import com.example.core.DisciplineStreakInfo
import com.example.core.MitTargetId
import com.example.core.TimeHm
import com.example.core.TodayMitItem
import com.example.data.local.SubtaskEntity
import com.example.data.local.TaskEntity
import com.example.data.local.TaskPriority
import com.example.data.local.TaskStatus
import com.example.ui.components.AnimatedCheckCircle
import com.example.ui.components.AnimatedProgressRing
import com.example.ui.components.EditorialSurfaceCard
import com.example.ui.components.pressScale
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandIndigo
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.LocalShichengAtmosphere
import com.example.ui.theme.MonoNumeralStyle
import kotlinx.coroutines.launch

/**
 * Two-state Discipline Flame Icon:
 * - Unlit: muted extinguished outline ember (or amber warning outline when yesterday is shieldable).
 * - Lit: multi-layered flickering live fire with swaying flame tongues, warm pulsing glow halo, and rising ember sparks.
 */
@Composable
fun LiveDisciplineFlameIcon(
    isLit: Boolean,
    isRescueWarning: Boolean = false,
    modifier: Modifier = Modifier
) {
    val unlitStroke = if (isRescueWarning) BrandAmber else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.58f)
    val unlitBg = if (isRescueWarning) BrandAmber.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)

    if (!isLit) {
        Box(
            modifier = modifier
                .clip(CircleShape)
                .background(unlitBg)
                .testTag("discipline_flame_unlit"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(7.dp)) {
                val w = size.width
                val h = size.height
                val cx = w * 0.50f
                val outlinePath = Path().apply {
                    moveTo(cx, h * 0.10f)
                    cubicTo(
                        w * 0.78f, h * 0.34f,
                        w * 0.90f, h * 0.60f,
                        w * 0.76f, h * 0.82f
                    )
                    cubicTo(
                        w * 0.66f, h * 0.94f,
                        w * 0.34f, h * 0.94f,
                        w * 0.24f, h * 0.82f
                    )
                    cubicTo(
                        w * 0.10f, h * 0.60f,
                        w * 0.24f, h * 0.36f,
                        cx, h * 0.10f
                    )
                    close()
                }
                drawPath(
                    path = outlinePath,
                    color = unlitStroke.copy(alpha = 0.12f)
                )
                drawPath(
                    path = outlinePath,
                    color = unlitStroke,
                    style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                // Dim inner ember wick waiting to be ignited
                val wickPath = Path().apply {
                    moveTo(cx, h * 0.48f)
                    cubicTo(w * 0.64f, h * 0.62f, w * 0.64f, h * 0.80f, cx, h * 0.83f)
                    cubicTo(w * 0.36f, h * 0.80f, w * 0.36f, h * 0.62f, cx, h * 0.48f)
                    close()
                }
                drawPath(
                    path = wickPath,
                    color = unlitStroke.copy(alpha = 0.26f)
                )
            }
        }
        return
    }

    val transition = rememberInfiniteTransition(label = "discipline_live_flame")
    val swayA by transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 820, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "flame_sway_a"
    )
    val swayB by transition.animateFloat(
        initialValue = 1f,
        targetValue = -1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 590, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "flame_sway_b"
    )
    val stretch by transition.animateFloat(
        initialValue = 0.93f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 470, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "flame_stretch"
    )
    val sparkPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "flame_sparks"
    )

    Box(
        modifier = modifier.testTag("discipline_flame_lit"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.50f
            val glowRadius = size.minDimension * (0.48f + (stretch - 1f) * 0.35f)

            // Warm pulsing firelight halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFF9F1C).copy(alpha = 0.34f),
                        Color(0xFFEA580C).copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(cx, h * 0.56f),
                    radius = glowRadius
                ),
                radius = glowRadius,
                center = Offset(cx, h * 0.56f)
            )

            // Outer red-orange flame tongue
            val tipX = cx + swayA * w * 0.065f
            val tipY = h * (0.14f - (stretch - 1f) * 0.55f)
            val outerFlame = Path().apply {
                moveTo(tipX, tipY)
                cubicTo(
                    w * (0.74f + swayB * 0.04f), h * 0.34f,
                    w * 0.84f, h * 0.58f,
                    w * 0.72f, h * 0.78f
                )
                cubicTo(
                    w * 0.63f, h * 0.89f,
                    w * 0.37f, h * 0.89f,
                    w * 0.28f, h * 0.78f
                )
                cubicTo(
                    w * 0.16f, h * 0.58f,
                    w * (0.28f + swayA * 0.04f), h * 0.36f,
                    tipX, tipY
                )
                close()
            }
            drawPath(
                path = outerFlame,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFFB923C),
                        Color(0xFFEA580C),
                        Color(0xFFDC2626)
                    ),
                    startY = tipY,
                    endY = h * 0.88f
                )
            )

            // Middle golden-amber flickering tongue
            val midTipX = cx + swayB * w * 0.055f
            val midTipY = h * (0.31f - (stretch - 1f) * 0.45f)
            val midFlame = Path().apply {
                moveTo(midTipX, midTipY)
                cubicTo(
                    w * (0.68f + swayA * 0.03f), h * 0.48f,
                    w * 0.72f, h * 0.68f,
                    w * 0.63f, h * 0.80f
                )
                cubicTo(
                    w * 0.56f, h * 0.86f,
                    w * 0.44f, h * 0.86f,
                    w * 0.37f, h * 0.80f
                )
                cubicTo(
                    w * 0.28f, h * 0.68f,
                    w * (0.33f + swayB * 0.03f), h * 0.48f,
                    midTipX, midTipY
                )
                close()
            }
            drawPath(
                path = midFlame,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFFDE047),
                        Color(0xFFF59E0B),
                        Color(0xFFF97316)
                    ),
                    startY = midTipY,
                    endY = h * 0.85f
                )
            )

            // Bright white-gold incandescent core
            val coreTipX = cx + swayA * w * 0.025f
            val coreTipY = h * (0.50f - (stretch - 1f) * 0.28f)
            val coreFlame = Path().apply {
                moveTo(coreTipX, coreTipY)
                cubicTo(w * 0.59f, h * 0.62f, w * 0.59f, h * 0.77f, cx, h * 0.82f)
                cubicTo(w * 0.41f, h * 0.77f, w * 0.41f, h * 0.62f, coreTipX, coreTipY)
                close()
            }
            drawPath(
                path = coreFlame,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFFFFFBEB), Color(0xFFFEF08A)),
                    startY = coreTipY,
                    endY = h * 0.82f
                )
            )

            // Two rising micro ember sparks
            val spark1Alpha = (1f - sparkPhase).coerceIn(0f, 1f) * 0.85f
            val spark1X = cx + swayA * w * 0.06f + (sparkPhase * w * 0.12f)
            val spark1Y = h * (0.22f - sparkPhase * 0.16f)
            drawCircle(
                color = Color(0xFFFDE047).copy(alpha = spark1Alpha),
                radius = (1.5f * (1f - sparkPhase * 0.45f)).dp.toPx(),
                center = Offset(spark1X, spark1Y)
            )

            val spark2Phase = (sparkPhase + 0.52f) % 1f
            val spark2Alpha = (1f - spark2Phase).coerceIn(0f, 1f) * 0.78f
            val spark2X = cx + swayB * w * 0.05f - (spark2Phase * w * 0.11f)
            val spark2Y = h * (0.25f - spark2Phase * 0.17f)
            drawCircle(
                color = Color(0xFFFB923C).copy(alpha = spark2Alpha),
                radius = (1.35f * (1f - spark2Phase * 0.45f)).dp.toPx(),
                center = Offset(spark2X, spark2Y)
            )
        }
    }
}

/**
 * Discipline Streak, Light Beans & Evening Wind-Down Card on Home (placed below Today Done List):
 * Two-row layout guarantees full visibility on narrow screens with zero text truncation/ellipsis.
 */
@Composable
fun DisciplineStreakStrip(
    streak: DisciplineStreakInfo,
    windDownTimeHm: String,
    hasSavedReflectionToday: Boolean,
    onOpenStreakSheet: () -> Unit,
    onOpenWindDown: () -> Unit,
    availablePoints: Int? = null,
    onOpenRewardShop: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val nowHm = remember { DateTimeUtil.timeFromMillis(System.currentTimeMillis()) }
    val targetHm = remember(windDownTimeHm) { TimeHm.parse(windDownTimeHm) ?: TimeHm(21, 30) }
    val isEveningTime = (nowHm.hour * 60 + nowHm.minute) >= (targetHm.hour * 60 + targetHm.minute)

    EditorialSurfaceCard(
        cornerRadius = 18.dp,
        borderColor = if (streak.todayLit) {
            Color(0xFFEA580C).copy(alpha = 0.24f)
        } else {
            Color.Transparent
        },
        accentColor = if (streak.todayLit) Color(0xFFEA580C) else null,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Row 1: Full-width animated flame + non-truncating streak title & subtitle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenStreakSheet)
                    .padding(vertical = 2.dp)
                    .testTag("home_discipline_streak_pill"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LiveDisciplineFlameIcon(
                    isLit = streak.todayLit,
                    isRescueWarning = streak.yesterdayMissedAndShieldable,
                    modifier = Modifier.size(40.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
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
                            Text(
                                text = if (streak.currentStreakDays > 0) "连续自律 ${streak.currentStreakDays} 天" else "开启自律连胜",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (streak.todayLit) {
                                    Color(0xFFEA580C).copy(alpha = 0.14f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                }
                            ) {
                                Text(
                                    text = if (streak.todayLit) "已点亮" else "未点亮",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (streak.todayLit) Color(0xFFEA580C) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                        if (streak.remainingShieldsThisMonth > 0) {
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = BrandTeal.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "护盾×${streak.remainingShieldsThisMonth}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BrandTeal,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    val subtitle = when {
                        streak.yesterdayMissedAndShieldable -> "昨日未点亮 · 点此使用护盾挽回连胜"
                        streak.todayShielded -> "今日已开启休整护盾 · 安心休息"
                        streak.todayLit -> "今日自律火苗已点亮 ✨ 继续保持这份好状态"
                        else -> "完成 1 件事 / 专注 15 分钟 / 完成 1 项习惯即点亮今日"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (streak.yesterdayMissedAndShieldable) BrandAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2
                    )
                }
            }

            // Row 2: Dedicated action pills for 拾光豆 & 今日收尾 (spacious on narrow screens)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (availablePoints != null && onOpenRewardShop != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BrandAmber.copy(alpha = 0.14f),
                        modifier = Modifier
                            .weight(1f)
                            .pressScale()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenRewardShop)
                            .testTag("home_reward_shop_pill")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text("🪙", style = MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "拾光豆",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF92400E)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "$availablePoints",
                                style = MonoNumeralStyle.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color(0xFFB45309)
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = when {
                        hasSavedReflectionToday -> MaterialTheme.colorScheme.secondaryContainer
                        isEveningTime -> MaterialTheme.colorScheme.primaryContainer
                        else -> LocalShichengAtmosphere.current.tonalPillBg
                    },
                    modifier = Modifier
                        .weight(1f)
                        .pressScale()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenWindDown)
                        .testTag("home_evening_winddown_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (hasSavedReflectionToday) Icons.Default.CheckCircle else Icons.Default.Bedtime,
                            contentDescription = null,
                            tint = when {
                                hasSavedReflectionToday -> MaterialTheme.colorScheme.onSecondaryContainer
                                isEveningTime -> MaterialTheme.colorScheme.onPrimaryContainer
                                else -> MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (hasSavedReflectionToday) "今日已收尾" else "今日收尾",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = when {
                                hasSavedReflectionToday -> MaterialTheme.colorScheme.onSecondaryContainer
                                isEveningTime -> MaterialTheme.colorScheme.onPrimaryContainer
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Detail BottomSheet for App-wide Discipline Streak & Streak Shield management.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DisciplineStreakDetailSheet(
    streak: DisciplineStreakInfo,
    todayIso: String,
    onUseShieldForDate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp)
                .testTag("discipline_streak_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiveDisciplineFlameIcon(
                        isLit = streak.todayLit,
                        isRescueWarning = streak.yesterdayMissedAndShieldable,
                        modifier = Modifier.size(38.dp)
                    )
                    Column {
                        Text(
                            text = "自律连胜 · ${streak.currentStreakDays} 天",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "历史最长连续 ${streak.longestStreakDays} 天",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "关闭")
                }
            }

            // Today's 3 micro-qualifiers
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "每日点亮标准（任意完成 1 项即点亮今日火苗）",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    StreakCriterionRow("完成任意 1 件任务", streak.todayTaskLit)
                    StreakCriterionRow("有效专注累计满 15 分钟（今日已专注 ${streak.todayFocusMinutes} 分）", streak.todayFocusLit)
                    StreakCriterionRow("完成任意 1 项习惯打卡", streak.todayHabitLit)
                }
            }

            // Streak Shield Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = BrandTeal.copy(alpha = 0.09f),
                border = BorderStroke(1.dp, BrandTeal.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Shield, contentDescription = null, tint = BrandTeal, modifier = Modifier.size(18.dp))
                            Text("连胜保护盾", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = "本月剩余 ${streak.remainingShieldsThisMonth} / ${streak.totalShieldsThisMonth} 张",
                            style = MaterialTheme.typography.labelMedium,
                            color = BrandTeal,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "每月自动赠送 2 张保护盾，本月每累计自然点亮 7 天再赠 1 张（已获赠 ${streak.bonusShieldsThisMonth} 张）。状态疲惫、生病或临时忙碌时使用护盾，不会中断连胜，远离完美主义焦虑。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (streak.yesterdayMissedAndShieldable) {
                        Button(
                            onClick = { onUseShieldForDate(streak.yesterdayDateIso) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("streak_shield_recover_yesterday")
                        ) {
                            Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("消耗 1 张护盾 · 挽回昨日（${streak.yesterdayDateIso}）连胜")
                        }
                    } else if (!streak.todayLit && streak.remainingShieldsThisMonth > 0) {
                        FilledTonalButton(
                            onClick = { onUseShieldForDate(todayIso) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("streak_shield_today")
                        ) {
                            Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("今天太累了 · 开启今日休整护盾")
                        }
                    } else if (streak.todayShielded) {
                        Text(
                            text = "✓ 今日已受休整护盾保护，安心放松吧",
                            style = MaterialTheme.typography.labelMedium,
                            color = BrandTeal,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StreakCriterionRow(label: String, done: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (done) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (done) BrandTeal else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (done) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Today's Top 3 Most Important Tasks (今日焦点) card on Home:
 * Cuts through decision paralysis by spotlighting 1~3 key tasks for today with direct completion & 5-min micro-start!
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TodayMitFocusCard(
    mitItems: List<TodayMitItem>,
    onPickMit: () -> Unit,
    onToggleComplete: (TodayMitItem) -> Unit,
    onOpenItem: (TodayMitItem) -> Unit,
    onMicroStartItem: (TodayMitItem) -> Unit,
    morningEnergy: com.example.core.MorningEnergyLevel? = null,
    onOpenMorningStart: (() -> Unit)? = null,
    onStartSprintMit: (() -> Unit)? = null,
    isConfirmedToday: Boolean = mitItems.isNotEmpty() || morningEnergy != null,
    completedSnapshots: List<com.example.core.MitCompletedSnapshot> = emptyList(),
    isAllClearedOverride: Boolean = false,
    modifier: Modifier = Modifier
) {
    var showLongPressMenu by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val deletedDoneSnapshots = remember(completedSnapshots, mitItems) {
        completedSnapshots.filter { snap -> mitItems.none { it.mitId == snap.taskId } }
    }
    val doneCount = mitItems.count { it.isDone } + deletedDoneSnapshots.size
    val totalCount = mitItems.size + deletedDoneSnapshots.size
    val hasUndoneLive = mitItems.any { !it.isDone }
    val allCleared = !hasUndoneLive && (
        (totalCount > 0 && doneCount == totalCount) || isAllClearedOverride
    )
    var expanded by remember(allCleared) { mutableStateOf(!allCleared) }
    val isAllThreeCompleted = doneCount >= 3
    val remainingAdjustable = (3 - doneCount).coerceAtLeast(0)
    val progress = when {
        allCleared -> 1f
        totalCount == 0 -> 0f
        else -> (doneCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
    }

    EditorialSurfaceCard(
        containerColor = if (allCleared) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        } else {
            LocalShichengAtmosphere.current.cardSurface
        },
        borderColor = if (allCleared) {
            BrandTeal.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
        },
        cornerRadius = 20.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_mit_card")
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { if (totalCount > 0) expanded = !expanded else if (!allCleared) onPickMit() },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            showLongPressMenu = true
                        }
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AnimatedProgressRing(
                        progress = progress,
                        strokeWidth = 3.5.dp,
                        startColor = if (allCleared) BrandTeal else MaterialTheme.colorScheme.primary,
                        endColor = BrandAmber,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Text(
                            text = "$doneCount/$totalCount",
                            style = MonoNumeralStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (allCleared) "今日焦点 · 全部通关 ✨" else "今日焦点",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isConfirmedToday && morningEnergy != null) {
                                Text(
                                    text = morningEnergy.emoji,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                        Text(
                            text = when {
                                isAllThreeCompleted -> "今日 3 件焦点已全部通关，今天已锁定 ✨"
                                allCleared -> "主线全部完成！长按卡片可补充剩余焦点或定调"
                                totalCount == 0 && !isConfirmedToday -> "先定下今天最想攻克的 1~3 件主线任务或子任务"
                                totalCount == 0 -> "长按卡片可调整今日焦点或重新定调"
                                else -> "点右侧 ⚡ 5分轻启动 · 长按卡片可调整或定调"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val undoneMitCount = mitItems.count { !it.isDone }
                    if (undoneMitCount >= 2 && onStartSprintMit != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = BrandIndigo.copy(alpha = 0.14f),
                            modifier = Modifier
                                .pressScale()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onStartSprintMit)
                                .testTag("home_mit_sprint_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FastForward,
                                    contentDescription = "连跑今日焦点",
                                    tint = BrandIndigo,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "连跑",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = BrandIndigo
                                )
                            }
                        }
                    }
                    // Show direct "定目标" button only before today's focus is confirmed; once confirmed, hidden into long-press menu
                    if (!isConfirmedToday) {
                        FilledTonalButton(
                            onClick = onPickMit,
                            contentPadding = PaddingValues(horizontal = 11.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(32.dp)
                                .testTag("home_mit_pick_button")
                        ) {
                            Text(
                                text = "定目标",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    if (totalCount > 0) {
                        IconButton(
                            onClick = { expanded = !expanded }
                        ) {
                            Icon(
                                imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = if (expanded) "收起今日焦点" else "展开今日焦点",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

            AnimatedVisibility(
                visible = expanded && (mitItems.isNotEmpty() || deletedDoneSnapshots.isNotEmpty()),
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    mitItems.forEachIndexed { idx, item ->
                        val isDone = item.isDone
                        Surface(
                            shape = RoundedCornerShape(13.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = if (isDone) 0.55f else 0.9f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(13.dp))
                                .clickable { onOpenItem(item) }
                                .testTag("mit_item_${item.mitId}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AnimatedCheckCircle(
                                    checked = isDone,
                                    onToggle = { onToggleComplete(item) },
                                    uncheckedBorderColor = when (item.priority) {
                                        TaskPriority.HIGH -> MaterialTheme.colorScheme.error
                                        TaskPriority.MEDIUM -> BrandAmber
                                        else -> MaterialTheme.colorScheme.primary
                                    },
                                    modifier = Modifier.testTag("mit_check_${item.mitId}")
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Text(
                                        text = "${idx + 1}. ${item.title.ifBlank { "(无标题)" }}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isDone) FontWeight.Normal else FontWeight.Medium,
                                        textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                                        color = if (isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (item.isSubtask) {
                                        Text(
                                            text = "子任务 · ${item.parentTitle?.ifBlank { "(无标题)" } ?: "(无标题)"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (!isDone) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = BrandAmber.copy(alpha = 0.16f),
                                        modifier = Modifier
                                            .pressScale()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onMicroStartItem(item) }
                                            .testTag("mit_micro_start_${item.mitId}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Bolt,
                                                contentDescription = "先做5分钟",
                                                tint = Color(0xFFD97706),
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "5分",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFD97706)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    deletedDoneSnapshots.forEachIndexed { snapIdx, snap ->
                        Surface(
                            shape = RoundedCornerShape(13.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "已完成焦点",
                                    tint = BrandTeal,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "${mitItems.size + snapIdx + 1}. ${snap.title.ifBlank { "(无标题)" }}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    textDecoration = TextDecoration.LineThrough,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = BrandTeal.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = "已完成·已清理",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = BrandTeal,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }

            DropdownMenu(
                expanded = showLongPressMenu,
                onDismissRequest = { showLongPressMenu = false }
            ) {
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = if (isAllThreeCompleted) "调整今日焦点（今日已锁定）" else "调整今日焦点",
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = when {
                                    isAllThreeCompleted -> "今日 3 件焦点已全部完成，今天不可再调整"
                                    doneCount > 0 -> "已完成 $doneCount 项已锁定，可调整剩余 $remainingAdjustable 项"
                                    else -> "挑选或调整今日 1~3 件核心主线或子任务"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isAllThreeCompleted) Icons.Default.Lock else Icons.Default.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    enabled = !isAllThreeCompleted,
                    onClick = {
                        showLongPressMenu = false
                        onPickMit()
                    },
                    modifier = Modifier.testTag("home_mit_longpress_adjust")
                )
                if (onOpenMorningStart != null) {
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    text = "晨间 30 秒定调",
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (morningEnergy != null) "当前状态：${morningEnergy.emoji} ${morningEnergy.label}" else "评估今日精力与档期节奏",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.WbSunny,
                                contentDescription = null,
                                tint = BrandAmber,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            showLongPressMenu = false
                            onOpenMorningStart()
                        },
                        modifier = Modifier.testTag("home_mit_longpress_morning")
                    )
                }
            }
        }
    }
}

/**
 * Picker BottomSheet to choose up to 3 Today's MIT tasks or subtasks, or create a new MIT task inline.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayMitPickerSheet(
    candidateTasks: List<TaskEntity>,
    subtasksByTask: Map<Long, List<SubtaskEntity>> = emptyMap(),
    initialSelectedIds: List<Long>,
    lockedDoneItems: List<TodayMitItem> = emptyList(),
    lockedDeletedSnapshots: List<com.example.core.MitCompletedSnapshot> = emptyList(),
    onDismiss: () -> Unit,
    onCreateAndPinTask: suspend (String) -> Long?,
    onConfirmSelection: (List<Long>) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val lockedIds = remember(lockedDoneItems, lockedDeletedSnapshots) {
        (lockedDoneItems.map { it.mitId } + lockedDeletedSnapshots.map { it.taskId }).toSet()
    }
    val lockedCount = lockedDoneItems.size + lockedDeletedSnapshots.size
    val maxEditable = (3 - lockedCount).coerceAtLeast(0)
    val selectableSubtasksByTask = remember(candidateTasks, subtasksByTask, lockedIds) {
        candidateTasks
            .filterNot { it.isNote }
            .associate { task ->
                val subs = subtasksByTask[task.id].orEmpty()
                    .filter { !it.isDone && MitTargetId.forSubtask(it.id) !in lockedIds }
                    .sortedBy { it.sortOrder }
                task.id to subs
            }
    }
    val pickableParentIds = remember(candidateTasks, lockedIds) {
        candidateTasks
            .filter { !it.isNote && it.status == TaskStatus.TODO && it.id !in lockedIds }
            .map { it.id }
            .toSet()
    }
    val editableCandidates = remember(candidateTasks, pickableParentIds, selectableSubtasksByTask) {
        candidateTasks.filter { task ->
            task.id in pickableParentIds || selectableSubtasksByTask[task.id].orEmpty().isNotEmpty()
        }
    }
    val validEditableCandidateIds = remember(editableCandidates, pickableParentIds, selectableSubtasksByTask) {
        buildSet {
            editableCandidates.forEach { task ->
                if (task.id in pickableParentIds) {
                    add(task.id)
                }
                selectableSubtasksByTask[task.id].orEmpty().forEach { sub ->
                    add(MitTargetId.forSubtask(sub.id))
                }
            }
        }
    }
    val validInitialEditableIds = remember(initialSelectedIds, lockedIds, validEditableCandidateIds, maxEditable) {
        initialSelectedIds
            .distinct()
            .filter { it !in lockedIds && it in validEditableCandidateIds }
            .take(maxEditable)
    }
    var selectedEditableIds by remember(initialSelectedIds, lockedIds, maxEditable) {
        mutableStateOf(validInitialEditableIds)
    }
    val expandedParentIds = remember(validInitialEditableIds, selectableSubtasksByTask, pickableParentIds) {
        mutableStateMapOf<Long, Boolean>().apply {
            val selectedSet = validInitialEditableIds.toSet()
            selectableSubtasksByTask.forEach { (taskId, subs) ->
                if (subs.any { MitTargetId.forSubtask(it.id) in selectedSet } ||
                    (taskId !in pickableParentIds && subs.isNotEmpty())
                ) {
                    put(taskId, true)
                }
            }
        }
    }
    var quickTitle by remember { mutableStateOf("") }
    val totalSelectedCount = lockedCount + selectedEditableIds.size

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
                .testTag("mit_picker_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (lockedCount == 0) "定下今日焦点（$totalSelectedCount/3）" else "调整今日焦点（$totalSelectedCount/3）",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when {
                            maxEditable == 0 -> "今日 3 件焦点已全部完成，今天已锁定不可再调整 ✨"
                            lockedCount > 0 -> "已完成 $lockedCount 项已锁定，本次最多可调整其余 $maxEditable 项"
                            else -> "少即是多：圈出今天最值得完成的 1~3 件事（支持展开选择子任务）"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "关闭") }
            }

            if (maxEditable > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = quickTitle,
                        onValueChange = { quickTitle = it },
                        placeholder = { Text("或直接写一件今日大事…") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mit_quick_create_input")
                    )
                    FilledTonalButton(
                        enabled = quickTitle.isNotBlank() && selectedEditableIds.size < maxEditable,
                        onClick = {
                            val t = quickTitle.trim()
                            if (t.isNotEmpty()) {
                                quickTitle = ""
                                scope.launch {
                                    val newId = onCreateAndPinTask(t)
                                    if (newId != null && newId > 0L && newId !in selectedEditableIds && newId !in lockedIds && selectedEditableIds.size < maxEditable) {
                                        selectedEditableIds = selectedEditableIds + newId
                                    }
                                }
                            }
                        },
                        modifier = Modifier.testTag("mit_quick_create_btn")
                    ) {
                        Text("添加")
                    }
                }
            }

            if (lockedCount == 0 && editableCandidates.isEmpty()) {
                Text(
                    text = "当前暂无可选待办，可以在上方直接写一件今日大事。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(lockedDoneItems, key = { "locked_${it.mitId}" }) { item ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = "已完成锁定",
                                    tint = BrandTeal,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title.ifBlank { "(无标题)" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        textDecoration = TextDecoration.LineThrough,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (item.isSubtask) {
                                            "子任务 · ${item.parentTitle?.ifBlank { "(无标题)" } ?: "(无标题)"} · 已完成锁定"
                                        } else {
                                            "已完成 · 今日锁定"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BrandTeal,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    items(lockedDeletedSnapshots, key = { "locked_del_${it.taskId}" }) { snap ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = "已完成锁定",
                                    tint = BrandTeal,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = snap.title.ifBlank { "(无标题)" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        textDecoration = TextDecoration.LineThrough,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "已完成 · 已清理 · 今日锁定",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BrandTeal,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    if (maxEditable > 0) {
                        items(editableCandidates, key = { it.id }) { task ->
                            val canPickParent = task.id in pickableParentIds
                            val picked = canPickParent && task.id in selectedEditableIds
                            val disabled = canPickParent && !picked && selectedEditableIds.size >= maxEditable
                            val taskSubs = selectableSubtasksByTask[task.id].orEmpty()
                            val selectedSubCount = taskSubs.count { MitTargetId.forSubtask(it.id) in selectedEditableIds }
                            val isExpanded = expandedParentIds[task.id] == true

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (picked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    else MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable(enabled = !disabled) {
                                            if (!canPickParent) {
                                                if (taskSubs.isNotEmpty()) {
                                                    expandedParentIds[task.id] = !isExpanded
                                                }
                                            } else {
                                                selectedEditableIds = if (picked) {
                                                    selectedEditableIds - task.id
                                                } else {
                                                    (selectedEditableIds + task.id).take(maxEditable)
                                                }
                                            }
                                        }
                                        .testTag("mit_picker_task_${task.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = when {
                                                !canPickParent -> Icons.Default.Lock
                                                picked -> Icons.Default.CheckCircle
                                                else -> Icons.Default.RadioButtonUnchecked
                                            },
                                            contentDescription = null,
                                            tint = when {
                                                !canPickParent -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                                picked -> MaterialTheme.colorScheme.primary
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = task.title.ifBlank { "(无标题)" },
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (canPickParent) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (!canPickParent) {
                                                Text(
                                                    text = if (task.status == TaskStatus.DONE) "父任务已完成 · 展开选择未完成子任务" else "父任务已锁定 · 展开选择未完成子任务",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            } else {
                                                task.dueAt?.let { due ->
                                                    Text(
                                                        text = DateTimeUtil.formatTaskDue(due, task.isAllDay),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                        if (taskSubs.isNotEmpty()) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (selectedSubCount > 0) {
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.8f)
                                                },
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable {
                                                        expandedParentIds[task.id] = !isExpanded
                                                    }
                                                    .testTag("mit_picker_expand_subs_${task.id}")
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text(
                                                        text = if (selectedSubCount > 0) "子任务 $selectedSubCount/${taskSubs.size}" else "子任务 ${taskSubs.size}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Medium,
                                                        color = if (selectedSubCount > 0) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        }
                                                    )
                                                    Icon(
                                                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                                        contentDescription = if (isExpanded) "收起子任务" else "展开子任务",
                                                        tint = if (selectedSubCount > 0) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                if (taskSubs.isNotEmpty() && isExpanded) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 20.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        taskSubs.forEach { sub ->
                                            val subMitId = MitTargetId.forSubtask(sub.id)
                                            val subPicked = subMitId in selectedEditableIds
                                            val subDisabled = !subPicked && selectedEditableIds.size >= maxEditable
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (subPicked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                                else MaterialTheme.colorScheme.surfaceContainerLowest,
                                                border = BorderStroke(
                                                    width = 1.dp,
                                                    color = if (subPicked) {
                                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                                    } else {
                                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                                    }
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable(enabled = !subDisabled) {
                                                        selectedEditableIds = if (subPicked) {
                                                            selectedEditableIds - subMitId
                                                        } else {
                                                            (selectedEditableIds + subMitId).take(maxEditable)
                                                        }
                                                    }
                                                    .testTag("mit_picker_sub_${sub.id}")
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (subPicked) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                                        contentDescription = null,
                                                        tint = if (subPicked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = sub.title.ifBlank { "(无标题子任务)" },
                                                            style = MaterialTheme.typography.bodySmall,
                                                            fontWeight = if (subPicked) FontWeight.SemiBold else FontWeight.Normal,
                                                            color = if (subDisabled) {
                                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                                            } else {
                                                                MaterialTheme.colorScheme.onSurface
                                                            },
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        sub.dueAt?.let { due ->
                                                            Text(
                                                                text = DateTimeUtil.formatTaskDue(due, sub.isAllDay),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                    }
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                                                    ) {
                                                        Text(
                                                            text = "子任务",
                                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (selectedEditableIds.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { selectedEditableIds = emptyList() },
                        modifier = Modifier.weight(1f)
                    ) { Text(if (lockedCount > 0) "清空未完成" else "清空") }
                }
                Button(
                    onClick = {
                        onConfirmSelection(lockedDoneItems.map { it.mitId } + selectedEditableIds)
                    },
                    modifier = Modifier
                        .weight(1.5f)
                        .testTag("mit_picker_confirm")
                ) {
                    Text(
                        if (maxEditable == 0) "好的" else "确定今日焦点（$totalSelectedCount/3）"
                    )
                }
            }
        }
    }
}

/**
 * Warm, non-judgmental Overdue Relief Sheet ("逾期减负 · 轻装重启").
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverdueReliefSheet(
    overdueCount: Int,
    onMoveAllToToday: () -> Unit,
    onMoveAllToTomorrow: () -> Unit,
    onClearDueToInbox: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("overdue_relief_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = BrandTeal.copy(alpha = 0.14f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Spa, contentDescription = null, tint = BrandTeal, modifier = Modifier.size(22.dp))
                    }
                }
                Column {
                    Text("逾期减负 · 轻装重启", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        "共有 $overdueCount 项逾期任务，放下愧疚、重新安排比硬撑更有效",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OverdueReliefOptionRow(
                icon = Icons.Default.Today,
                tint = BrandIndigo,
                title = "全部顺延到今天",
                subtitle = "把逾期红字清零，今天从容逐项推进",
                testTag = "overdue_relief_today",
                onClick = onMoveAllToToday
            )
            OverdueReliefOptionRow(
                icon = Icons.Default.WbTwilight,
                tint = BrandAmber,
                title = "全部顺延到明天",
                subtitle = "今天先专注眼下最重要的事，明天再来处理",
                testTag = "overdue_relief_tomorrow",
                onClick = onMoveAllToTomorrow
            )
            OverdueReliefOptionRow(
                icon = Icons.Default.Inbox,
                tint = BrandTeal,
                title = "取消截止日，放回待定",
                subtitle = "清除过期时间压力，留在清单中随时拾起",
                testTag = "overdue_relief_clear_due",
                onClick = onClearDueToInbox
            )
        }
    }
}

@Composable
private fun OverdueReliefOptionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = tint.copy(alpha = 0.14f),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
