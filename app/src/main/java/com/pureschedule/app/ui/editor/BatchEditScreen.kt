package com.pureschedule.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.pureschedule.app.ui.theme.LocalPureColors
import com.pureschedule.app.ui.theme.PureCard
import com.pureschedule.app.ui.theme.PureHeaderBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pureschedule.app.data.db.CourseWithSessions
import com.pureschedule.app.ui.theme.CourseColorPalette
import com.pureschedule.app.ui.theme.parseCourseColor

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BatchEditScreen(
    courses: List<CourseWithSessions>,
    onDelete: (List<Long>) -> Unit,
    onShiftWeeks: (List<Long>, Int) -> Unit,
    onUpdateColor: (List<Long>, String) -> Unit,
    onToggleOverride: (List<Long>, Boolean) -> Unit,
    onBack: () -> Unit
) {
    val selectedIds = remember { mutableStateListOf<Long>() }
    var showColorDialog by remember { mutableStateOf(false) }

    val colors = LocalPureColors.current
    Column(modifier = Modifier.fillMaxSize().background(colors.canvas)) {
        PureHeaderBar(
            title = "批量编辑 (${selectedIds.size}/${courses.size})",
            onBack = onBack,
            actions = {
                TextButton(onClick = {
                    if (selectedIds.size == courses.size) selectedIds.clear()
                    else {
                        selectedIds.clear()
                        selectedIds.addAll(courses.map { it.course.id })
                    }
                }) {
                    Text(if (selectedIds.size == courses.size) "全不选" else "全选")
                }
            }
        )
        Column(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp)
            ) {
                items(courses, key = { it.course.id }) { cws ->
                    val checked = selectedIds.contains(cws.course.id)
                    PureCard(
                        cornerRadius = 14.dp,
                        onClick = {
                            if (checked) selectedIds.remove(cws.course.id)
                            else selectedIds.add(cws.course.id)
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    if (checked) selectedIds.remove(cws.course.id)
                                    else selectedIds.add(cws.course.id)
                                }
                            )
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(parseCourseColor(cws.course.colorHex))
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cws.course.name, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${cws.sessions.size} 个时间段 · ${cws.course.location.ifBlank { "未设教室" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (selectedIds.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(onClick = { onShiftWeeks(selectedIds.toList(), -1) }) { Text("周次 -1") }
                    OutlinedButton(onClick = { onShiftWeeks(selectedIds.toList(), +1) }) { Text("周次 +1") }
                    OutlinedButton(onClick = { showColorDialog = true }) { Text("改颜色") }
                    OutlinedButton(onClick = { onToggleOverride(selectedIds.toList(), false) }) { Text("跟随全局规则") }
                    Button(onClick = {
                        onDelete(selectedIds.toList())
                        selectedIds.clear()
                    }) { Text("批量删除") }
                }
            }
        }
    }

    if (showColorDialog) {
        AlertDialog(
            onDismissRequest = { showColorDialog = false },
            title = { Text("选择批量颜色") },
            text = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CourseColorPalette.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(parseCourseColor(hex))
                                .clickable {
                                    onUpdateColor(selectedIds.toList(), hex)
                                    showColorDialog = false
                                }
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showColorDialog = false }) { Text("关闭") } }
        )
    }
}
