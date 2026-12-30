package com.example.ui.countdown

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.DateTimeUtil
import com.example.core.DateYmd
import com.example.core.GoalBlueprintStep
import com.example.core.GoalBlueprintTemplate
import com.example.core.MomentumProEngine
import com.example.core.MotivationAdvancedEngine
import com.example.data.local.CountdownEntity
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.BrandIndigo
import com.example.ui.theme.BrandTeal

/**
 * Generates a 3-phase dated milestone task package from a Countdown goal
 * (筑基期 -> 推进期 -> 冲刺期) with automatic tag linking & optional Goal Traction pinning.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalBlueprintSheet(
    countdown: CountdownEntity,
    today: DateYmd,
    onCreateBlueprintTasks: (steps: List<GoalBlueprintStep>, linkTag: String, pinAsGoalTraction: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val resolvedTargetDate = remember(countdown, today) {
        MotivationAdvancedEngine.resolveNextCountdownDate(countdown, today) ?: today.plusDays(30)
    }
    val remainingDays = remember(resolvedTargetDate, today) {
        DateTimeUtil.daysBetween(today, resolvedTargetDate)
    }
    val isExpired = remainingDays < 0
    val isUrgentShortSpan = remainingDays in 0..2

    var selectedTemplate by remember { mutableStateOf(GoalBlueprintTemplate.EXAM) }
    var steps by remember(countdown.id, today) {
        mutableStateOf(MomentumProEngine.buildGoalBlueprintSteps(countdown, GoalBlueprintTemplate.EXAM, today))
    }
    var linkTag by remember(countdown.id) {
        mutableStateOf(countdown.name.trim().take(12).replace(",", ""))
    }
    var pinAsTraction by remember(countdown.id, isExpired) { mutableStateOf(!isExpired) }

    LaunchedEffect(selectedTemplate, countdown.id, today) {
        steps = MomentumProEngine.buildGoalBlueprintSteps(countdown, selectedTemplate, today)
    }

    val selectedCount = steps.count { it.selected }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(BrandIndigo, BrandTeal))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
                Column {
                    Text(
                        "拆解阶段计划：${countdown.name}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "把倒计时焦虑变成筑基 / 推进 / 冲刺三阶段可执行待办",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isExpired) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "该倒计时的目标日期（${resolvedTargetDate.year}年${resolvedTargetDate.month}月${resolvedTargetDate.day}日）已过去，请先在倒计时详情中调整目标日期或开启每年重复后再拆解阶段计划。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                if (isUrgentShortSpan) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BrandAmber.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val spanDesc = when (remainingDays) {
                            0 -> "目标就在今天"
                            1 -> "距离目标仅剩明天（1 天）"
                            else -> "距离目标仅剩 $remainingDays 天"
                        }
                        Text(
                            text = "${spanDesc}，已自动压缩排期以确保所有阶段任务均不晚于目标日（${resolvedTargetDate.month}月${resolvedTargetDate.day}日）。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }
                }

                // Template chooser
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GoalBlueprintTemplate.entries.forEach { tpl ->
                        FilterChip(
                            selected = selectedTemplate == tpl,
                            onClick = { selectedTemplate = tpl },
                            label = { Text("${tpl.emoji} ${tpl.title}") },
                            modifier = Modifier.testTag("blueprint_template_${tpl.id}")
                        )
                    }
                }

                Text(
                    text = selectedTemplate.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                // Tag input
                OutlinedTextField(
                    value = linkTag,
                    onValueChange = { linkTag = it.take(18).replace(",", "").trimStart('#') },
                    label = { Text("统一关联标签（自动打在生成的任务上）") },
                    prefix = { Text("#") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("blueprint_tag_input")
                )
            }

            // Step preview list
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                steps.forEachIndexed { index, step ->
                    val phaseColor = when (step.phaseLabel) {
                        "筑基期" -> BrandTeal
                        "推进期" -> BrandIndigo
                        else -> BrandAmber
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (step.selected) {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.18f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                steps = steps.mapIndexed { i, item ->
                                    if (i == index) item.copy(selected = !item.selected) else item
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (step.selected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (step.selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = phaseColor.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            step.phaseLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = phaseColor,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                    Text(
                                        "${step.dueDate.month}月${step.dueDate.day}日 · 🍅×${step.estimatedPomodoros}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = step.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            if (!isExpired) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { pinAsTraction = !pinAsTraction }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = pinAsTraction, onCheckedChange = { pinAsTraction = it })
                    Text(
                        "同时将此倒计时钉选为首页 & 专注目标牵引条",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Button(
                    onClick = {
                        val chosen = steps.filter { it.selected }
                        if (chosen.isNotEmpty()) {
                            onCreateBlueprintTasks(chosen, linkTag.trim().trimStart('#').trim(), pinAsTraction)
                            onDismiss()
                        }
                    },
                    enabled = selectedCount > 0,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("blueprint_confirm_create_button")
                ) {
                    Text("一键生成 $selectedCount 条阶段任务", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}
