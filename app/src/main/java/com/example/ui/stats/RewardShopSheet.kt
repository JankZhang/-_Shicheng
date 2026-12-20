package com.example.ui.stats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.DateTimeUtil
import com.example.core.RewardShopItem
import com.example.core.RewardWalletSummary
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.MonoNumeralStyle

private val REWARD_EMOJI_PRESETS = listOf("🎁", "🧋", "🎬", "🎮", "🍰", "🛏️", "🛍️", "🎵", "🍜", "🌿")

/**
 * Light Beans (拾光豆) & Personal Reward Shop ModalBottomSheet.
 * Turns real completed tasks, focus rounds, habit check-ins, and reflections into guilt-free self-rewards.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RewardShopSheet(
    wallet: RewardWalletSummary,
    shopItems: List<RewardShopItem>,
    onRedeemItem: (RewardShopItem) -> Unit,
    onAddCustomItem: (emoji: String, title: String, cost: Int) -> Unit,
    onDeleteItem: (RewardShopItem) -> Unit,
    onDismiss: () -> Unit,
    unlockedSealIdsCsv: String = "",
    equippedSealId: String = "",
    onUnlockSeal: (com.example.core.CommemorativeSeal) -> Unit = {},
    onEquipSeal: (String) -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showAddDialog by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = 犒劳小店, 1 = 纪念印章馆, 2 = 兑换记录
    var lastRedeemTapMs by remember { mutableLongStateOf(0L) }
    val unlockedSealCount = remember(unlockedSealIdsCsv) {
        com.example.core.DisciplinePlusEngine.parseUnlockedSealIds(unlockedSealIdsCsv).size
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
                .testTag("reward_shop_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("🪙", style = MaterialTheme.typography.headlineSmall)
                    Column {
                        Text(
                            text = "拾光豆 · 我的犒劳小店",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "把每一份自律努力，兑换成毫无负罪感的快乐",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "关闭犒劳小店")
                }
            }

            // Wallet balance card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = BrandAmber.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, BrandAmber.copy(alpha = 0.35f)),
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
                        Column {
                            Text(
                                text = "当前可用拾光豆",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${wallet.availablePoints} 豆",
                                style = MonoNumeralStyle.copy(
                                    fontSize = MaterialTheme.typography.headlineMedium.fontSize,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = Color(0xFFB45309)
                            )
                        }
                        FilledTonalButton(
                            onClick = { showAddDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("reward_shop_add_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("自定义奖励", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Text(
                        text = "累计获得 ${wallet.totalEarned}（任务 +${wallet.earnedFromTasks} · 专注 +${wallet.earnedFromFocus} · 习惯 +${wallet.earnedFromHabits} · 复盘 +${wallet.earnedFromReflections}）· 已兑换 ${wallet.totalSpent}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "规则：任务 +10｜专注每5分 +1 & 完播 +5｜连击最高 +30/日｜习惯 +8｜守戒 +8｜复盘 +10",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                    )
                }
            }

            // Tab selector (horizontalScroll keeps narrow phones crisp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    label = { Text("犒劳小店 (${shopItems.size})") },
                    modifier = Modifier.testTag("reward_tab_shop")
                )
                FilterChip(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    label = { Text("纪念印章 ($unlockedSealCount/${com.example.core.DisciplinePlusEngine.COMMEMORATIVE_SEALS.size})") },
                    modifier = Modifier.testTag("reward_tab_seals")
                )
                FilterChip(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    label = { Text("兑换记录 (${wallet.redemptions.size})") },
                    modifier = Modifier.testTag("reward_tab_history")
                )
            }

            when (selectedTab) {
                0 -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 310.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(shopItems, key = { it.id }) { item ->
                        val affordable = wallet.availablePoints >= item.cost
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(item.emoji, style = MaterialTheme.typography.titleMedium)
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.cost} 拾光豆",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (affordable) BrandTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (item.isCustom) {
                                    IconButton(
                                        onClick = { onDeleteItem(item) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "删除自定义奖励",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Button(
                                    onClick = {
                                        val nowMs = System.currentTimeMillis()
                                        if (nowMs - lastRedeemTapMs < 450L) return@Button
                                        lastRedeemTapMs = nowMs
                                        onRedeemItem(item)
                                    },
                                    enabled = affordable,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .height(34.dp)
                                        .testTag("reward_redeem_${item.id}")
                                ) {
                                    Text(
                                        text = if (affordable) "兑换" else "差${item.cost - wallet.availablePoints}豆",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }
                }
                }
                1 -> {
                    CommemorativeSealGalleryContent(
                        availableBeans = wallet.availablePoints,
                        unlockedSealIdsCsv = unlockedSealIdsCsv,
                        equippedSealId = equippedSealId,
                        onUnlockSeal = onUnlockSeal,
                        onEquipSeal = onEquipSeal
                    )
                }
                else -> {
                if (wallet.redemptions.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "还没有兑换过犒劳，攒够拾光豆就奖励一下自己吧 ✨",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 310.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(wallet.redemptions, key = { it.id }) { rec ->
                            val dateStr = remember(rec.redeemedAt) {
                                val d = DateTimeUtil.fromMillis(rec.redeemedAt)
                                val hm = DateTimeUtil.timeFromMillis(rec.redeemedAt)
                                "${d.month}月${d.day}日 ${hm.toHmString()}"
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(rec.emoji, style = MaterialTheme.typography.titleMedium)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = rec.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "兑换于 $dateStr",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "-${rec.cost} 豆",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFB45309)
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

    if (showAddDialog) {
        var emoji by remember { mutableStateOf("🎁") }
        var title by remember { mutableStateOf("") }
        var costText by remember { mutableStateOf("60") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("添加自定义犒劳") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        REWARD_EMOJI_PRESETS.forEach { e ->
                            val picked = emoji == e
                            Surface(
                                shape = CircleShape,
                                color = if (picked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .clickable { emoji = e }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(e, style = MaterialTheme.typography.titleMedium)
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it.take(30) },
                        label = { Text("犒劳内容") },
                        placeholder = { Text("例如：去吃一顿火锅 / 买本喜欢的书") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reward_add_title_input")
                    )
                    OutlinedTextField(
                        value = costText,
                        onValueChange = { costText = it.filter { ch -> ch.isDigit() }.take(4) },
                        label = { Text("所需拾光豆") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reward_add_cost_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanTitle = title.trim()
                        val cost = costText.toIntOrNull()?.coerceIn(5, 9999) ?: 50
                        if (cleanTitle.isNotEmpty()) {
                            onAddCustomItem(emoji, cleanTitle, cost)
                            showAddDialog = false
                        }
                    },
                    enabled = title.trim().isNotEmpty(),
                    modifier = Modifier.testTag("reward_add_confirm_button")
                ) {
                    Text("添加")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}
