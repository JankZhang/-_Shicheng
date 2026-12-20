package com.example.ui.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.example.R
import com.example.ui.components.pressScale
import com.example.ui.theme.AppThemeStyle
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandIndigo
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.LocalShichengAtmosphere
import com.example.ui.theme.ThemeStyleGallery
import com.example.ui.theme.shichengAtmosphereBackground
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

private data class OnboardingGuideTip(
    val title: String,
    val hint: String
)

private data class OnboardingPage(
    val icon: ImageVector,
    val badge: String,
    val title: String,
    val body: String,
    val accentStart: Color,
    val accentEnd: Color,
    val highlights: List<String> = emptyList(),
    val tips: List<OnboardingGuideTip> = emptyList(),
    val useHeroArtwork: Boolean = false,
    val isThemePickerPage: Boolean = false
)

private val Pages = listOf(
    OnboardingPage(
        icon = Icons.Default.CheckCircle,
        badge = "拾程 · SHICHENG",
        title = "把时间整理成清晰的风景",
        body = "集计划、日历、习惯、专注、倒计时与课表于一体的纯本地自律伴侣。",
        accentStart = BrandIndigo,
        accentEnd = BrandTeal,
        highlights = listOf("今日焦点", "反拖延破冰", "沉浸专注"),
        useHeroArtwork = true
    ),
    OnboardingPage(
        icon = Icons.Default.AutoAwesome,
        badge = "告别拖延 · 轻松开干",
        title = "不再面对清单发呆",
        body = "先定主线，再顺手迈出第一步，让列计划与执行都轻盈无压力。",
        accentStart = BrandIndigo,
        accentEnd = Color(0xFF4F46E5),
        tips = listOf(
            OnboardingGuideTip("今日焦点 & 极简工作台", "锁定 1~3 件主线大事，一键隐去干扰只看当下"),
            OnboardingGuideTip("「现在做什么？」与 5 分钟轻启动", "按精力智能推荐下一件事，微启动 5 分钟打破拖延"),
            OnboardingGuideTip("看板、四象限与目标蓝图", "按进度列推进看板、拖拽分象限、倒计时一键拆任务")
        )
    ),
    OnboardingPage(
        icon = Icons.Default.Timer,
        badge = "沉浸专注 · 温暖陪伴",
        title = "稳住心流，坚持看得见",
        body = "手机扣放即进入专注，有暖灯纸条相伴，也有习惯与契约记录成长。",
        accentStart = BrandTeal,
        accentEnd = Color(0xFF0284C7),
        tips = listOf(
            OnboardingGuideTip("翻面专注 & 能量豆押注", "扣放桌面自动计时，押注光豆并开启防干扰护盾"),
            OnboardingGuideTip("书桌暖灯 & 给自己的纸条", "双击进全屏轻音乐，暖光便签陪你走过冲刺时段"),
            OnboardingGuideTip("习惯锚点 & 自律契约", "绑定日常触发场景，发起 7/14/21 天契约与周挑战")
        )
    ),
    OnboardingPage(
        icon = Icons.Default.Lock,
        badge = "复盘成长 · 隐私可控",
        title = "轨迹留给时间，数据只属于你",
        body = "纯本地离线畅用，所有详细技巧都在「设置 → 使用指南」里支持一键直达体验。",
        accentStart = BrandAmber,
        accentEnd = Color(0xFFEA580C),
        tips = listOf(
            OnboardingGuideTip("多维复盘 & 时间胶囊", "热力图回看轨迹，写月度手账与给未来自己的信"),
            OnboardingGuideTip("8 款小组件 & 快捷手势", "桌面直接勾选撤销，日历与课表长按可拖动框选多时段"),
            OnboardingGuideTip("指纹锁 & 自动滚动备份", "零云端依赖，支持本地快照一键恢复与 JSON 换机")
        )
    ),
    OnboardingPage(
        icon = Icons.Default.Palette,
        badge = "氛围主题工坊",
        title = "挑一款顺眼的主题色",
        body = "8 款氛围主题搭配全应用温润楷体，随时可在设置中更换。",
        accentStart = BrandIndigo,
        accentEnd = BrandTeal,
        isThemePickerPage = true
    )
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    selectedThemeStyle: AppThemeStyle,
    onSelectThemeStyle: (AppThemeStyle) -> Unit,
    onFinished: () -> Unit
) {
    val pagerState = rememberPagerState(pageCount = { Pages.size })
    val scope = rememberCoroutineScope()
    val atmosphere = LocalShichengAtmosphere.current
    val infiniteTransition = rememberInfiniteTransition(label = "onboarding_float")
    val floatOffset by infiniteTransition.animateFloat(
        initialValue = -4f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "float_offset"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .shichengAtmosphereBackground(atmosphere)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .align(Alignment.Center)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = atmosphere.tonalPillBg
                ) {
                    Text(
                        text = "${pagerState.currentPage + 1} / ${Pages.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
                if (pagerState.currentPage < Pages.lastIndex) {
                    TextButton(
                        onClick = onFinished,
                        modifier = Modifier.testTag("onboarding_skip_button")
                    ) {
                        Text("跳过")
                    }
                } else {
                    Spacer(Modifier.height(48.dp))
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f)
            ) { idx ->
                val page = Pages[idx]
                val pageOffset = ((pagerState.currentPage - idx) + pagerState.currentPageOffsetFraction).absoluteValue
                val scale = lerp(0.93f, 1f, 1f - pageOffset.coerceIn(0f, 1f))
                val alpha = lerp(0.45f, 1f, 1f - pageOffset.coerceIn(0f, 1f))
                val pageScrollState = rememberScrollState()

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            this.alpha = alpha
                        }
                ) {
                    val minContentHeight = maxHeight

                    if (page.isThemePickerPage) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = minContentHeight)
                                .verticalScroll(pageScrollState)
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                            ) {
                                Text(
                                    text = page.badge,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = page.title,
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = page.body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(16.dp))
                            ThemeStyleGallery(
                                selectedStyle = selectedThemeStyle,
                                onSelectStyle = onSelectThemeStyle,
                                compact = true,
                                showCategoryFilter = false,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                    } else {
                        val isCompactHeight = minContentHeight < 560.dp
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = minContentHeight)
                                .verticalScroll(pageScrollState)
                                .padding(horizontal = 4.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            // Visual centerpiece scaled gracefully for compact & narrow screens
                            Box(
                                modifier = Modifier.offset(y = floatOffset.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (page.useHeroArtwork) {
                                    Surface(
                                        shape = RoundedCornerShape(30.dp),
                                        color = atmosphere.cardSurface,
                                        shadowElevation = 10.dp,
                                        modifier = Modifier.size(if (isCompactHeight) 168.dp else 198.dp)
                                    ) {
                                        Image(
                                            painter = painterResource(id = R.drawable.img_onboarding_journey),
                                            contentDescription = page.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                } else {
                                    val outerSize = if (isCompactHeight) 104.dp else 124.dp
                                    val midSize = if (isCompactHeight) 82.dp else 96.dp
                                    val coreSize = if (isCompactHeight) 62.dp else 72.dp
                                    Box(contentAlignment = Alignment.Center) {
                                        Box(
                                            modifier = Modifier
                                                .size(outerSize)
                                                .clip(CircleShape)
                                                .background(page.accentStart.copy(alpha = 0.10f))
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(midSize)
                                                .clip(CircleShape)
                                                .background(
                                                    Brush.linearGradient(
                                                        listOf(
                                                            page.accentStart.copy(alpha = 0.20f),
                                                            page.accentEnd.copy(alpha = 0.16f)
                                                        )
                                                    )
                                                )
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(coreSize)
                                                .clip(RoundedCornerShape(22.dp))
                                                .background(
                                                    Brush.linearGradient(listOf(page.accentStart, page.accentEnd))
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                page.icon,
                                                contentDescription = page.title,
                                                tint = Color.White,
                                                modifier = Modifier.size(if (isCompactHeight) 30.dp else 36.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(if (isCompactHeight) 14.dp else 20.dp))

                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                            ) {
                                Text(
                                    text = page.badge,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                                )
                            }

                            Spacer(Modifier.height(10.dp))

                            Text(
                                text = page.title,
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                textAlign = TextAlign.Center
                            )

                            Spacer(Modifier.height(8.dp))

                            Text(
                                text = page.body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )

                            if (page.highlights.isNotEmpty()) {
                                Spacer(Modifier.height(16.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    page.highlights.forEach { tag ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = atmosphere.cardSurface
                                        ) {
                                            Text(
                                                text = tag,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (page.tips.isNotEmpty()) {
                                Spacer(Modifier.height(14.dp))
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    page.tips.forEach { tip ->
                                        Surface(
                                            shape = RoundedCornerShape(15.dp),
                                            color = atmosphere.cardSurface,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(RoundedCornerShape(9.dp))
                                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.TouchApp,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                }
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text(
                                                        text = tip.title,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = tip.hint,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            }

            // Spring animated page indicator pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(Pages.size) { i ->
                    val active = i == pagerState.currentPage
                    val width by animateDpAsState(
                        targetValue = if (active) 28.dp else 8.dp,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "dot_w_$i"
                    )
                    val color by animateColorAsState(
                        targetValue = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
                        animationSpec = tween(250),
                        label = "dot_c_$i"
                    )
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .height(8.dp)
                            .width(width)
                            .clip(CircleShape)
                            .background(color)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            val isLast = pagerState.currentPage == Pages.lastIndex
            Button(
                onClick = {
                    if (isLast) {
                        onFinished()
                    } else {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .pressScale()
                    .testTag("onboarding_next_button"),
                shape = RoundedCornerShape(18.dp)
            ) {
                Text(
                    text = if (isLast) "开始使用拾程" else "继续探索",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}
