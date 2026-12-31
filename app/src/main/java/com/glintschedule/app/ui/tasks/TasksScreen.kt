package com.glintschedule.app.ui.tasks

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glintschedule.app.data.db.CourseTaskEntity
import com.glintschedule.app.model.TaskTriggerPhase
import com.glintschedule.app.ui.schedule.AppUiState
import com.glintschedule.app.ui.theme.AdaptiveCenteredColumn
import com.glintschedule.app.ui.theme.GlintIcons
import com.glintschedule.app.ui.theme.LocalDockVisible
import com.glintschedule.app.ui.theme.LocalPureColors
import com.glintschedule.app.ui.theme.PureCard
import com.glintschedule.app.ui.theme.PureHeaderBar
import com.glintschedule.app.ui.theme.PureIconActionButton
import com.glintschedule.app.ui.theme.PureSegmentedControl
import com.glintschedule.app.ui.theme.PureSelectablePill
import com.glintschedule.app.ui.theme.PureSquircleFab
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TasksScreen(
    state: AppUiState,
    onAddTask: (courseId: Long?, title: String, phase: TaskTriggerPhase, isRecurring: Boolean) -> Unit,
    onToggleTask: (CourseTaskEntity) -> Unit,
    onDeleteTask: (CourseTaskEntity) -> Unit,
    onDeleteCompleted: () -> Unit
) {
    val colors = LocalPureColors.current
    val dockVisible = LocalDockVisible.current
    val fabBottomPad by animateDpAsState(
        targetValue = if (dockVisible) 92.dp else 20.dp,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "tasks_fab_pad"
    )
    val tabs = listOf("全部", "课前", "课后", "已完成")
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { tabs.size })
    val scope = rememberCoroutineScope()
    var showAddDialog by remember { mutableStateOf(false) }

    val courseNameMap = remember(state.courses) {
        state.courses.associate { it.course.id to it.course.name }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            PureHeaderBar(
                title = "清单与作业",
                subtitle = "课前自动附带 · 课后通知秒记",
                actions = {
                    if (state.tasks.any { it.completed }) {
                        PureIconActionButton(
                            icon = GlintIcons.Sweep,
                            contentDescription = "清理已完成",
                            onClick = onDeleteCompleted
                        )
                    }
                }
            )

            AdaptiveCenteredColumn(maxWidth = 720.dp, modifier = Modifier.weight(1f)) {
                Column(modifier = Modifier.fillMaxSize()) {
                    PureSegmentedControl(
                        items = tabs,
                        selectedIndex = pagerState.currentPage,
                        onSelect = { target -> scope.launch { pagerState.animateScrollToPage(target) } },
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) { page ->
                        val pageTasks = remember(state.tasks, page) {
                            when (page) {
                                1 -> state.tasks.filter { !it.completed && it.triggerPhase == TaskTriggerPhase.PRE_CLASS.name }
                                2 -> state.tasks.filter { !it.completed && it.triggerPhase == TaskTriggerPhase.POST_CLASS.name }
                                3 -> state.tasks.filter { it.completed }
                                else -> state.tasks.filter { !it.completed }
                            }
                        }
                        if (pageTasks.isEmpty()) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(32.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("暂无待办事项", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.textSecondary)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "课前准备项会在课前提醒自动附带显示；课后作业也可在通知栏直接回复记录。",
                                    fontSize = 12.sp,
                                    color = colors.textMuted
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(14.dp, 4.dp, 14.dp, 96.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(pageTasks, key = { it.id }) { task ->
                                    val phaseLabel = runCatching { TaskTriggerPhase.valueOf(task.triggerPhase).label }.getOrDefault("待办")
                                    val courseName = task.courseId?.let { courseNameMap[it] } ?: "通用课程"

                                    PureCard(cornerRadius = 14.dp) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            IconButton(onClick = { onToggleTask(task) }) {
                                                Icon(
                                                    imageVector = if (task.completed) GlintIcons.CheckBoxChecked else GlintIcons.CheckBoxEmpty,
                                                    contentDescription = if (task.completed) "标为未完成" else "标为已完成",
                                                    tint = if (task.completed) colors.accent else colors.textMuted
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                                                Text(
                                                    text = task.title,
                                                    fontWeight = FontWeight.Medium,
                                                    color = if (task.completed) colors.textMuted else colors.textPrimary,
                                                    textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None
                                                )
                                                Spacer(Modifier.height(3.dp))
                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(5.dp))
                                                            .background(colors.accentSoft)
                                                            .padding(horizontal = 6.dp, vertical = 1.dp)
                                                    ) {
                                                        Text(phaseLabel, fontSize = 10.sp, color = colors.accent, fontWeight = FontWeight.SemiBold)
                                                    }
                                                    Text(
                                                        text = courseName + if (task.isRecurring) " · 每次提醒" else "",
                                                        fontSize = 11.sp,
                                                        color = colors.textSecondary
                                                    )
                                                }
                                            }
                                            IconButton(onClick = { onDeleteTask(task) }) {
                                                Icon(GlintIcons.Trash, contentDescription = "删除", tint = colors.textMuted)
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

        PureSquircleFab(
            icon = GlintIcons.Plus,
            contentDescription = "新增待办",
            onClick = { showAddDialog = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = fabBottomPad)
        )
    }

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var phase by remember { mutableStateOf(TaskTriggerPhase.PRE_CLASS) }
        var selectedCourseId by remember { mutableStateOf<Long?>(null) }
        var isRecurring by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("新建课前清单 / 作业") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("待办内容 *") },
                        placeholder = { Text("如：带实验报告、交第3章习题") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("提醒阶段", fontSize = 12.sp, color = colors.textSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TaskTriggerPhase.entries.forEach { p ->
                            PureSelectablePill(label = p.label, selected = phase == p, onClick = { phase = p })
                        }
                    }
                    Text("关联课程", fontSize = 12.sp, color = colors.textSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PureSelectablePill(label = "通用", selected = selectedCourseId == null, onClick = { selectedCourseId = null })
                        state.courses.take(8).forEach { cws ->
                            PureSelectablePill(
                                label = cws.course.name,
                                selected = selectedCourseId == cws.course.id,
                                onClick = { selectedCourseId = cws.course.id }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("每次上课时都提醒", modifier = Modifier.weight(1f), fontSize = 13.sp)
                        Switch(checked = isRecurring, onCheckedChange = { isRecurring = it })
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("取消") } },
            confirmButton = {
                TextButton(
                    enabled = title.isNotBlank(),
                    onClick = {
                        onAddTask(selectedCourseId, title, phase, isRecurring)
                        showAddDialog = false
                    }
                ) { Text("添加") }
            }
        )
    }
}
