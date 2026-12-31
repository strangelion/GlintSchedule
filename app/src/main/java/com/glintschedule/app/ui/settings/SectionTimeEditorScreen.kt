package com.glintschedule.app.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glintschedule.app.data.db.SectionTimeEntity
import com.glintschedule.app.ui.theme.AdaptiveCenteredColumn
import com.glintschedule.app.ui.theme.GlintIcons
import com.glintschedule.app.ui.theme.GlintInlineTimeWheel
import com.glintschedule.app.ui.theme.GlintPillChip
import com.glintschedule.app.ui.theme.LocalPureColors
import com.glintschedule.app.ui.theme.PureCard
import com.glintschedule.app.ui.theme.PureHeaderBar
import com.glintschedule.app.ui.theme.PureIconActionButton
import com.glintschedule.app.util.WeekMaskUtils

private data class EditingSlotTarget(val index: Int, val isStart: Boolean)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SectionTimeEditorScreen(
    initialTimes: List<SectionTimeEntity>,
    onSave: (List<SectionTimeEntity>) -> Unit,
    onBack: () -> Unit
) {
    val items = remember(initialTimes) { mutableStateListOf<SectionTimeEntity>().apply { addAll(initialTimes) } }
    var showGenerator by remember { mutableStateOf(false) }
    var editingTarget by remember { mutableStateOf<EditingSlotTarget?>(null) }

    val colors = LocalPureColors.current
    Column(modifier = Modifier.fillMaxSize().background(colors.canvas)) {
        PureHeaderBar(
            title = "作息时间表",
            onBack = onBack,
            actions = {
                PureIconActionButton(
                    icon = GlintIcons.Automation,
                    contentDescription = "快速生成",
                    onClick = { showGenerator = true }
                )
                TextButton(onClick = { onSave(items.toList()); onBack() }) {
                    Icon(GlintIcons.Check, null, tint = colors.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("保存", fontWeight = FontWeight.Bold, color = colors.accent)
                }
            }
        )
        AdaptiveCenteredColumn(maxWidth = 720.dp, modifier = Modifier.weight(1f)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(items) { idx, slot ->
                val isStartActive = editingTarget?.index == idx && editingTarget?.isStart == true
                val isEndActive = editingTarget?.index == idx && editingTarget?.isStart == false
                val isExpanded = isStartActive || isEndActive
                PureCard(cornerRadius = 16.dp) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("第 ${slot.sectionNumber} 节", fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, color = colors.textPrimary)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GlintPillChip(
                                    text = WeekMaskUtils.formatMinuteOfDay(slot.startMinuteOfDay),
                                    active = isStartActive,
                                    onClick = {
                                        editingTarget = if (isStartActive) null else EditingSlotTarget(idx, isStart = true)
                                    }
                                )
                                Text("—", color = colors.textMuted)
                                GlintPillChip(
                                    text = WeekMaskUtils.formatMinuteOfDay(slot.endMinuteOfDay),
                                    active = isEndActive,
                                    onClick = {
                                        editingTarget = if (isEndActive) null else EditingSlotTarget(idx, isStart = false)
                                    }
                                )
                            }
                        }
                        AnimatedVisibility(
                            visible = isExpanded,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            val editStart = editingTarget?.isStart ?: true
                            val activeMin = if (editStart) slot.startMinuteOfDay else slot.endMinuteOfDay
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                                HorizontalDivider(thickness = 0.6.dp, color = colors.border.copy(alpha = 0.55f))
                                Text(
                                    text = if (editStart) "调整开始时间（自动保持课时时长）" else "调整结束时间（≥ 开始后 10 分钟）",
                                    fontSize = 11.5.sp,
                                    color = colors.textMuted,
                                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                                )
                                GlintInlineTimeWheel(
                                    hour = activeMin / 60,
                                    minute = activeMin % 60,
                                    onTimeChange = { h, m ->
                                        val picked = h * 60 + m
                                        val cur = items[idx]
                                        if (editStart) {
                                            val duration = (cur.endMinuteOfDay - cur.startMinuteOfDay).coerceAtLeast(30)
                                            items[idx] = cur.copy(
                                                startMinuteOfDay = picked,
                                                endMinuteOfDay = (picked + duration).coerceAtMost(23 * 60 + 59)
                                            )
                                        } else {
                                            items[idx] = cur.copy(
                                                endMinuteOfDay = picked.coerceAtLeast(cur.startMinuteOfDay + 10)
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }

    if (showGenerator) {
        var durationStr by remember { mutableStateOf("45") }
        var breakStr by remember { mutableStateOf("10") }
        var morningStart by remember { mutableStateOf("08:00") }
        var afternoonStart by remember { mutableStateOf("14:00") }
        var eveningStart by remember { mutableStateOf("19:00") }

        AlertDialog(
            onDismissRequest = { showGenerator = false },
            containerColor = colors.card,
            shape = RoundedCornerShape(24.dp),
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text("一键生成 12 节作息时间", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { afternoonStart = "14:00"; eveningStart = "19:00" },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, colors.border)
                        ) { Text("冬季作息") }
                        OutlinedButton(
                            onClick = { afternoonStart = "14:30"; eveningStart = "19:30" },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, colors.border)
                        ) { Text("夏季作息") }
                    }
                    OutlinedTextField(durationStr, { durationStr = it }, label = { Text("每节课时长（分钟）") }, singleLine = true, shape = RoundedCornerShape(12.dp))
                    OutlinedTextField(breakStr, { breakStr = it }, label = { Text("课间休息（分钟）") }, singleLine = true, shape = RoundedCornerShape(12.dp))
                    OutlinedTextField(morningStart, { morningStart = it }, label = { Text("上午第1节开始（HH:mm）") }, singleLine = true, shape = RoundedCornerShape(12.dp))
                    OutlinedTextField(afternoonStart, { afternoonStart = it }, label = { Text("下午第5节开始（HH:mm）") }, singleLine = true, shape = RoundedCornerShape(12.dp))
                    OutlinedTextField(eveningStart, { eveningStart = it }, label = { Text("晚上第9节开始（HH:mm）") }, singleLine = true, shape = RoundedCornerShape(12.dp))
                    Text(
                        "自动按 4+4+4 节生成，生成后仍可单独微调任意一节。",
                        fontSize = 11.5.sp,
                        color = colors.textMuted
                    )
                }
            },
            dismissButton = { TextButton(onClick = { showGenerator = false }) { Text("取消", color = colors.textSecondary) } },
            confirmButton = {
                TextButton(onClick = {
                    val dur = durationStr.toIntOrNull()?.coerceIn(25, 120) ?: 45
                    val brk = breakStr.toIntOrNull()?.coerceIn(0, 40) ?: 10
                    val generated = mutableListOf<SectionTimeEntity>()
                    val blocks = listOf(
                        1 to WeekMaskUtils.parseMinuteOfDay(morningStart, 8 * 60),
                        5 to WeekMaskUtils.parseMinuteOfDay(afternoonStart, 14 * 60),
                        9 to WeekMaskUtils.parseMinuteOfDay(eveningStart, 19 * 60)
                    )
                    for ((baseSec, startMin) in blocks) {
                        var cursor = startMin
                        for (i in 0..3) {
                            val end = (cursor + dur).coerceAtMost(23 * 60 + 59)
                            generated.add(SectionTimeEntity(baseSec + i, cursor, end))
                            cursor = end + if (i == 1) maxOf(brk, 20) else brk
                        }
                    }
                    items.clear()
                    items.addAll(generated)
                    showGenerator = false
                }) { Text("生成", fontWeight = FontWeight.SemiBold) }
            }
        )
    }
}
