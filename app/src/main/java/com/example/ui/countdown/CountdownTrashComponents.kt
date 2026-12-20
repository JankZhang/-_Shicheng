package com.example.ui.countdown

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.CountdownDisplayInfo
import com.example.core.DateTimeUtil
import com.example.data.local.CountdownEntity
import com.example.ui.components.EditorialSurfaceCard
import com.example.ui.components.TintedIconBadge

@Composable
fun CountdownTrashSummaryBanner(
    trashedCount: Int,
    onEmptyTrash: () -> Unit,
    modifier: Modifier = Modifier
) {
    EditorialSurfaceCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("countdown_trash_summary_banner"),
        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.32f),
        borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.22f),
        cornerRadius = 18.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TintedIconBadge(
                icon = Icons.Default.DeleteOutline,
                tint = MaterialTheme.colorScheme.error,
                size = 34.dp,
                iconSize = 18.dp,
                cornerRadius = 10.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "倒计时回收站（共 $trashedCount 项）",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "误删的倒计时可随时恢复原状，回收站内的项目不会触发提醒",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (trashedCount > 0) {
                TextButton(
                    onClick = onEmptyTrash,
                    modifier = Modifier.testTag("countdown_trash_empty_button")
                ) {
                    Text(
                        text = "清空",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrashedCountdownRowCard(
    item: CountdownEntity,
    info: CountdownDisplayInfo,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = Color(item.colorArgb)
    val deletedAt = item.trashedAt ?: item.createdAt
    val deletedDate = DateTimeUtil.fromMillis(deletedAt)
    val deletedTime = DateTimeUtil.timeFromMillis(deletedAt)
    val deletedLabel = "删除于 ${deletedDate.toMmDd()} ${deletedTime.toHmString()}"

    EditorialSurfaceCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("trashed_countdown_card_${item.id}"),
        containerColor = MaterialTheme.colorScheme.surface,
        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
        cornerRadius = 18.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(accent.copy(alpha = 0.13f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(item.icon, style = MaterialTheme.typography.titleLarge)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        CountdownTrashChip(label = deletedLabel)
                        CountdownTrashChip(label = info.nextSolarDate.toIsoString())
                        info.lunarLabel?.let { CountdownTrashChip(label = it) }
                        info.milestoneLabel?.let { CountdownTrashChip(label = it) }
                    }
                    if (item.note.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = item.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onRestore,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("countdown_trash_restore_button_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.RestoreFromTrash,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("恢复", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(6.dp))
                IconButton(
                    onClick = onDeleteForever,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("countdown_trash_delete_forever_button_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteForever,
                        contentDescription = "彻底删除",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CountdownTrashChip(label: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
