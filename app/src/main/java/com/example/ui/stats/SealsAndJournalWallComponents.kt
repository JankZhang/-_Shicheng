package com.example.ui.stats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.CommemorativeSeal
import com.example.core.DisciplinePlusEngine
import com.example.core.ReflectionWallEntry
import com.example.core.SealShapeStyle
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.LocalShichengAtmosphere

/**
 * Authentic Eastern vermilion/ink commemorative seal stamp composable.
 * Matches the 2x2 right-to-left vertical calligraphy layout rendered on share cards.
 */
@Composable
fun EasternSealStamp(
    seal: CommemorativeSeal,
    sizeDp: Dp = 54.dp,
    locked: Boolean = false,
    modifier: Modifier = Modifier
) {
    val sealColor = Color(seal.colorArgb)
    val shape = when (seal.shape) {
        SealShapeStyle.SQUARE -> RoundedCornerShape(5.dp)
        SealShapeStyle.ROUNDED -> RoundedCornerShape(13.dp)
        SealShapeStyle.OVAL -> CircleShape
    }
    val chars = seal.inscription.take(4)
    val fontSizeSp = (sizeDp.value * 0.30f).coerceIn(11f, 22f).sp

    Surface(
        shape = shape,
        color = sealColor.copy(alpha = if (locked) 0.05f else 0.11f),
        border = BorderStroke(1.8.dp, sealColor.copy(alpha = if (locked) 0.36f else 0.90f)),
        modifier = modifier
            .size(sizeDp)
            .alpha(if (locked) 0.65f else 1f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(3.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = shape,
                color = Color.Transparent,
                border = BorderStroke(0.8.dp, sealColor.copy(alpha = if (locked) 0.28f else 0.55f)),
                modifier = Modifier.fillMaxSize()
            ) {
                if (chars.length == 4) {
                    // Traditional 2x2 vertical right-to-left layout:
                    // [char 2] [char 0]
                    // [char 3] [char 1]
                    Column(
                        modifier = Modifier.fillMaxSize().padding(2.dp),
                        verticalArrangement = Arrangement.SpaceEvenly,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            Text(
                                text = chars[2].toString(),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = fontSizeSp,
                                    lineHeight = fontSizeSp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = sealColor
                            )
                            Text(
                                text = chars[0].toString(),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = fontSizeSp,
                                    lineHeight = fontSizeSp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = sealColor
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            Text(
                                text = chars[3].toString(),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = fontSizeSp,
                                    lineHeight = fontSizeSp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = sealColor
                            )
                            Text(
                                text = chars[1].toString(),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = fontSizeSp,
                                    lineHeight = fontSizeSp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = sealColor
                            )
                        }
                    }
                } else {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Text(
                            text = chars,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = sealColor,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Collectible Commemorative Seal Gallery rendered inside RewardShopSheet ("纪念印章馆" tab).
 * Users spend Light Beans to carve Eastern seals and equip one to stamp onto evening & monthly share cards.
 */
@Composable
fun CommemorativeSealGalleryContent(
    availableBeans: Int,
    unlockedSealIdsCsv: String,
    equippedSealId: String,
    onUnlockSeal: (CommemorativeSeal) -> Unit,
    onEquipSeal: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val unlockedSet = remember(unlockedSealIdsCsv) {
        DisciplinePlusEngine.parseUnlockedSealIds(unlockedSealIdsCsv)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("commemorative_seal_gallery"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "印章一旦刻成永久珍藏；佩戴后将自动落款到「晚间战报」与「月度拾光手账」分享图 ✨",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 310.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(DisciplinePlusEngine.COMMEMORATIVE_SEALS, key = { it.id }) { seal ->
                val isUnlocked = seal.id in unlockedSet
                val isEquipped = isUnlocked && equippedSealId == seal.id
                val affordable = availableBeans >= seal.costBeans

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isEquipped) {
                        Color(seal.colorArgb).copy(alpha = 0.08f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = if (isEquipped) {
                        BorderStroke(1.dp, Color(seal.colorArgb).copy(alpha = 0.35f))
                    } else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        EasternSealStamp(
                            seal = seal,
                            sizeDp = 50.dp,
                            locked = !isUnlocked
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = seal.inscription,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isEquipped) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(seal.colorArgb).copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = "战报佩戴中",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(seal.colorArgb),
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = seal.meaning,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isUnlocked) "已收藏" else "${seal.costBeans} 拾光豆刻章",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isUnlocked) BrandTeal else if (affordable) BrandAmber else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (isUnlocked) {
                            if (isEquipped) {
                                OutlinedButton(
                                    onClick = { onEquipSeal("") },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .height(34.dp)
                                        .testTag("seal_unequip_${seal.id}")
                                ) {
                                    Text("卸下", style = MaterialTheme.typography.labelMedium)
                                }
                            } else {
                                FilledTonalButton(
                                    onClick = { onEquipSeal(seal.id) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .height(34.dp)
                                        .testTag("seal_equip_${seal.id}")
                                ) {
                                    Text("佩戴", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        } else {
                            Button(
                                onClick = { onUnlockSeal(seal) },
                                enabled = affordable,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(seal.colorArgb),
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("seal_unlock_${seal.id}")
                            ) {
                                Text(
                                    text = if (affordable) "刻章" else "差${seal.costBeans - availableBeans}豆",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Chronological Reflection Journal Wall ("拾光复盘日记墙") strictly displayed inside
 * StatsScreen MONTH and YEAR views. Searches & renders evening reflections, unplanned wins,
 * and kept Not-To-Do contracts alongside each day's completion snapshot.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReflectionJournalWallCard(
    entries: List<ReflectionWallEntry>,
    periodLabel: String,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAll by remember(periodLabel) { mutableStateOf(false) }
    val visibleEntries = remember(entries, showAll) {
        if (showAll) entries else entries.take(6)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("reflection_journal_wall_card"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text("检索${periodLabel}复盘感悟、小胜利或守戒关键词…", style = MaterialTheme.typography.bodySmall) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "搜索复盘日记",
                    modifier = Modifier.size(18.dp)
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "清空搜索",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("reflection_wall_search_input")
        )

        if (entries.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = LocalShichengAtmosphere.current.tonalPillBg.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (searchQuery.isBlank()) "${periodLabel}暂未留存复盘日记" else "没有找到包含「$searchQuery」的日记",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "每晚在任务页「晚间收尾」记下一句话复盘、小胜利或今日守戒，这里就会织成你的成长时光轴 ✨",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            visibleEntries.forEach { entry ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                            ) {
                                Text(
                                    text = entry.dateIso,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                            if (entry.rating > 0) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    repeat(entry.rating.coerceIn(1, 5)) {
                                        Icon(
                                            imageVector = Icons.Default.Star,
                                            contentDescription = null,
                                            tint = BrandAmber,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (entry.note.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        color = BrandAmber.copy(alpha = 0.08f),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "“${entry.note}”",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        if (entry.wins.isNotEmpty() || entry.keptNotToDo.isNotEmpty()) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                entry.wins.forEach { win ->
                                    Surface(
                                        shape = CircleShape,
                                        color = BrandAmber.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = "✨ $win",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                entry.keptNotToDo.forEach { rule ->
                                    Surface(
                                        shape = CircleShape,
                                        color = BrandTeal.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = "🛡️ 守戒：$rule",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = BrandTeal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "✅ 任务 ${entry.tasksDoneCount} 项",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "🍅 专注 ${entry.focusMinutes} 分",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "🌿 习惯 ${entry.habitsDoneCount} 次",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (entries.size > 6) {
                TextButton(
                    onClick = { showAll = !showAll },
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .testTag("reflection_wall_toggle_all_btn")
                ) {
                    Text(if (showAll) "收起部分记录" else "展开全部 ${entries.size} 天复盘记录")
                }
            }
        }
    }
}
