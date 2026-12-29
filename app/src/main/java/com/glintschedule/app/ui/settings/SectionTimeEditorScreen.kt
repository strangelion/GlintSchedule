package com.glintschedule.app.ui.settings

import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.glintschedule.app.ui.theme.LocalPureColors
import com.glintschedule.app.ui.theme.PureCard
import com.glintschedule.app.ui.theme.PureHeaderBar
import com.glintschedule.app.ui.theme.PureIconActionButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.glintschedule.app.data.db.SectionTimeEntity
import com.glintschedule.app.util.WeekMaskUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SectionTimeEditorScreen(
    initialTimes: List<SectionTimeEntity>,
    onSave: (List<SectionTimeEntity>) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val items = remember(initialTimes) { mutableStateListOf<SectionTimeEntity>().apply { addAll(initialTimes) } }
    var showGenerator by remember { mutableStateOf(false) }

    val colors = LocalPureColors.current
    Column(modifier = Modifier.fillMaxSize().background(colors.canvas)) {
        PureHeaderBar(
            title = "作息时间表",
            onBack = onBack,
            actions = {
                PureIconActionButton(
                    icon = Icons.Rounded.AutoFixHigh,
                    contentDescription = "快速生成",
                    onClick = { showGenerator = true }
                )
                TextButton(onClick = { onSave(items.toList()); onBack() }) {
                    Icon(Icons.Rounded.Check, null)
                    Spacer(Modifier.width(4.dp))
                    Text("保存", fontWeight = FontWeight.Bold)
                }
            }
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(items) { idx, slot ->
                PureCard(cornerRadius = 14.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("第 ${slot.sectionNumber} 节", fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                TimePickerDialog(
                                    context,
                                    { _, h, m ->
                                        val newStart = h * 60 + m
                                        val duration = (slot.endMinuteOfDay - slot.startMinuteOfDay).coerceAtLeast(30)
                                        items[idx] = slot.copy(startMinuteOfDay = newStart, endMinuteOfDay = (newStart + duration).coerceAtMost(23 * 60 + 59))
                                    },
                                    slot.startMinuteOfDay / 60,
                                    slot.startMinuteOfDay % 60,
                                    true
                                ).show()
                            }) { Text(WeekMaskUtils.formatMinuteOfDay(slot.startMinuteOfDay)) }
                            Text("—")
                            OutlinedButton(onClick = {
                                TimePickerDialog(
                                    context,
                                    { _, h, m ->
                                        val newEnd = (h * 60 + m).coerceAtLeast(slot.startMinuteOfDay + 10)
                                        items[idx] = slot.copy(endMinuteOfDay = newEnd)
                                    },
                                    slot.endMinuteOfDay / 60,
                                    slot.endMinuteOfDay % 60,
                                    true
                                ).show()
                            }) { Text(WeekMaskUtils.formatMinuteOfDay(slot.endMinuteOfDay)) }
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
            title = { Text("一键生成 12 节作息时间") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            afternoonStart = "14:00"; eveningStart = "19:00"
                        }, modifier = Modifier.weight(1f)) { Text("冬季作息") }
                        OutlinedButton(onClick = {
                            afternoonStart = "14:30"; eveningStart = "19:30"
                        }, modifier = Modifier.weight(1f)) { Text("夏季作息") }
                    }
                    OutlinedTextField(durationStr, { durationStr = it }, label = { Text("每节课时长（分钟）") }, singleLine = true)
                    OutlinedTextField(breakStr, { breakStr = it }, label = { Text("课间休息（分钟）") }, singleLine = true)
                    OutlinedTextField(morningStart, { morningStart = it }, label = { Text("上午第1节开始（HH:mm）") }, singleLine = true)
                    OutlinedTextField(afternoonStart, { afternoonStart = it }, label = { Text("下午第5节开始（HH:mm）") }, singleLine = true)
                    OutlinedTextField(eveningStart, { eveningStart = it }, label = { Text("晚上第9节开始（HH:mm）") }, singleLine = true)
                    Text(
                        "自动按 4+4+4 节生成，生成后仍可单独微调任意一节。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            dismissButton = { TextButton(onClick = { showGenerator = false }) { Text("取消") } },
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
                }) { Text("生成") }
            }
        )
    }
}
