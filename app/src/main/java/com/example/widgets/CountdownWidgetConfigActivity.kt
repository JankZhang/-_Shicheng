package com.example.widgets

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.example.ShichengApp
import com.example.core.CountdownDisplayInfo
import com.example.core.CountdownEngine
import com.example.data.local.AppPreferences
import com.example.data.local.CountdownEntity
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.AppThemeStyle
import com.example.ui.theme.LocalShichengAtmosphere
import com.example.ui.theme.ShichengTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Native AppWidget configuration & reconfiguration Activity for「倒计时」desktop widget.
 * Supports picking a specific Countdown (or auto-following pinned/nearest) and toggling
 * synchronization with the countdown's 9-style card theme color.
 */
class CountdownWidgetConfigActivity : ComponentActivity() {
    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setResult(RESULT_CANCELED)
        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val app = applicationContext as? ShichengApp
        if (app == null) {
            finish()
            return
        }

        val initialBoundId = WidgetInstanceStore.getBoundCountdownId(this, appWidgetId)
        val initialUseCardTheme = WidgetInstanceStore.isCountdownUseCardTheme(this, appWidgetId)

        setContent {
            var prefs by remember { mutableStateOf<AppPreferences?>(null) }
            var countdowns by remember { mutableStateOf<List<Pair<CountdownEntity, CountdownDisplayInfo>>>(emptyList()) }
            var loaded by remember { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                val (p, list) = withContext(Dispatchers.IO) {
                    val pSnap = app.container.prefs.getSnapshot()
                    val all = CountdownEngine.sortCountdowns(
                        app.container.db.utilityDao().getAllCountdownsOnce().filter { !it.isTrashed }
                    )
                    pSnap to all
                }
                prefs = p
                countdowns = list
                loaded = true
            }

            ShichengTheme(
                themeMode = prefs?.themeMode ?: AppThemeMode.SYSTEM,
                themeStyle = prefs?.themeStyle ?: AppThemeStyle.AZURE_MIST,
                dynamicColor = prefs?.dynamicColor ?: false
            ) {
                CountdownWidgetConfigScreen(
                    countdowns = countdowns,
                    loaded = loaded,
                    initialSelectedId = initialBoundId,
                    initialUseCardTheme = initialUseCardTheme,
                    onCancel = { finish() },
                    onConfirm = { selectedId, useCardTheme ->
                        applyAndFinish(selectedId, useCardTheme)
                    }
                )
            }
        }
    }

    private fun applyAndFinish(selectedId: Long, useCardTheme: Boolean) {
        WidgetInstanceStore.setBoundCountdownId(this, appWidgetId, selectedId)
        WidgetInstanceStore.setCountdownUseCardTheme(this, appWidgetId, useCardTheme)

        lifecycleScope.launch(Dispatchers.IO) {
            val mgr = AppWidgetManager.getInstance(applicationContext)
            WidgetRenderer.updateCountdown(applicationContext, mgr, intArrayOf(appWidgetId))
            withContext(Dispatchers.Main) {
                val resultIntent = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                setResult(RESULT_OK, resultIntent)
                finish()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CountdownWidgetConfigScreen(
    countdowns: List<Pair<CountdownEntity, CountdownDisplayInfo>>,
    loaded: Boolean,
    initialSelectedId: Long,
    initialUseCardTheme: Boolean,
    onCancel: () -> Unit,
    onConfirm: (Long, Boolean) -> Unit
) {
    val atmosphere = LocalShichengAtmosphere.current
    var selectedId by remember { mutableLongStateOf(initialSelectedId) }
    var useCardTheme by remember { mutableStateOf(initialUseCardTheme) }
    var staleBoundFallbackNotice by remember { mutableStateOf(false) }

    LaunchedEffect(loaded, countdowns) {
        if (loaded && selectedId > 0L && countdowns.none { it.first.id == selectedId }) {
            selectedId = -1L
            staleBoundFallbackNotice = true
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("配置倒计时小组件", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier.testTag("countdown_widget_config_close")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "关闭")
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Button(
                        enabled = loaded,
                        onClick = {
                            val effectiveId = if (selectedId > 0L && countdowns.none { it.first.id == selectedId }) {
                                -1L
                            } else {
                                selectedId
                            }
                            onConfirm(effectiveId, useCardTheme)
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                            .testTag("countdown_widget_config_save")
                    ) {
                        Text(
                            text = "应用到桌面小组件",
                            modifier = Modifier.padding(vertical = 4.dp),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (staleBoundFallbackNotice) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("countdown_widget_stale_fallback_notice")
                        ) {
                            Text(
                                text = "原绑定的倒计时已删除或位于回收站中，已自动切换为「自动跟随」模式。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = atmosphere.cardSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { useCardTheme = !useCardTheme }
                            .testTag("countdown_widget_card_theme_toggle")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Palette,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "跟随倒计时卡片专属配色",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "同步展示该倒计时的色卡 / 渐变 / 复古等专属风格",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = useCardTheme,
                                onCheckedChange = { useCardTheme = it }
                            )
                        }
                    }
                }

                item {
                    Text(
                        text = "选择绑定的倒计时",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                    )
                }

                item {
                    val isAuto = selectedId <= 0L
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isAuto) MaterialTheme.colorScheme.primaryContainer else atmosphere.cardSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { selectedId = -1L }
                            .testTag("countdown_widget_option_auto")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "自动跟随置顶 / 最近倒计时",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isAuto) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "未指定固定项时自动展示排序第一的事件",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isAuto) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isAuto) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = "已选中",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }

                if (loaded && countdowns.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = atmosphere.cardSurface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "当前还没有倒计时事件，先应用后可在「拾程」中新建倒计时。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(countdowns, key = { it.first.id }) { (cd, info) ->
                        val isSelected = selectedId == cd.id
                        val accentColor = Color(cd.colorArgb.toInt())
                        val daysTxt = when {
                            info.daysRemaining == 0 -> "就是今天"
                            info.daysRemaining > 0 -> "还有 ${info.daysRemaining} 天"
                            else -> "已过 ${-info.daysRemaining} 天"
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else atmosphere.cardSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { selectedId = cd.id }
                                .testTag("countdown_widget_option_${cd.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(accentColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(text = cd.icon, style = MaterialTheme.typography.bodyMedium)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (cd.isPinned) "[置顶] ${cd.name}" else cd.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "$daysTxt · ${info.nextSolarDate.toIsoString()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = "已选中",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                } else {
                                    Spacer(modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
