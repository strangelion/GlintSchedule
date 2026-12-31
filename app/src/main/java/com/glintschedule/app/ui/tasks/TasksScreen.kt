package com.glintschedule.app.ui.tasks

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
import com.glintschedule.app.ui.theme.PureSquircleFab
import com.glintschedule.app.util.TaskPhotoStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun TasksScreen(
    state: AppUiState,
    onOpenQuickComposer: (courseId: Long?, launchCameraFirst: Boolean) -> Unit,
    onAskAiWithPhoto: (photoPath: String, courseName: String) -> Unit,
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
    var viewingPhotoTask by remember { mutableStateOf<CourseTaskEntity?>(null) }
    val reminderFmt = remember { DateTimeFormatter.ofPattern("MM/dd HH:mm") }
    val zone = remember { ZoneId.systemDefault() }

    val courseNameMap = remember(state.courses) {
        state.courses.associate { it.course.id to it.course.name }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            PureHeaderBar(
                title = "清单与作业",
                subtitle = "课前自动提醒 · 定时提醒 · 板书照片 · AI 整理",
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
                                    "可从桌面长按图标、灵动岛通知栏或右下角「+」速记作业与拍板书，支持下节课前提醒和定时提醒。",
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
                                    val photoPath = task.photoPath
                                    val thumb by produceState<ImageBitmap?>(initialValue = null, photoPath) {
                                        value = if (!photoPath.isNullOrBlank()) {
                                            withContext(Dispatchers.IO) {
                                                TaskPhotoStore.decodeThumbnail(photoPath, 200)?.asImageBitmap()
                                            }
                                        } else null
                                    }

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
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(5.dp))
                                                            .background(colors.accentSoft)
                                                            .padding(horizontal = 6.dp, vertical = 1.dp)
                                                    ) {
                                                        Text(phaseLabel, fontSize = 10.sp, color = colors.accent, fontWeight = FontWeight.SemiBold)
                                                    }
                                                    if (!task.completed && task.courseId != null && task.remindBeforeNextClass) {
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(5.dp))
                                                                .background(colors.cardSubtle)
                                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                                        ) {
                                                            Text("下节课提醒", fontSize = 9.5.sp, color = colors.textSecondary)
                                                        }
                                                    }
                                                    task.customReminderAtMillis?.takeIf { !task.completed }?.let { ms ->
                                                        val label = Instant.ofEpochMilli(ms).atZone(zone).toLocalDateTime().format(reminderFmt)
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(5.dp))
                                                                .background(colors.warning.copy(alpha = 0.14f))
                                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                                        ) {
                                                            Text("定时 $label", fontSize = 9.5.sp, color = colors.warning)
                                                        }
                                                    }
                                                }
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    text = courseName + if (task.isRecurring) " · 每次提醒" else "",
                                                    fontSize = 11.sp,
                                                    color = colors.textSecondary
                                                )
                                            }
                                            if (!photoPath.isNullOrBlank()) {
                                                Box(
                                                    modifier = Modifier
                                                        .padding(end = 4.dp)
                                                        .size(52.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(colors.cardSubtle)
                                                        .clickable { viewingPhotoTask = task }
                                                ) {
                                                    thumb?.let { bmp ->
                                                        Image(
                                                            bitmap = bmp,
                                                            contentDescription = "查看板书照片",
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.fillMaxSize()
                                                        )
                                                    }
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
            contentDescription = "新增作业/待办",
            onClick = { onOpenQuickComposer(null, false) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = fabBottomPad)
        )
    }

    viewingPhotoTask?.let { task ->
        val path = task.photoPath
        if (!path.isNullOrBlank()) {
            val cName = task.courseId?.let { courseNameMap[it] }.orEmpty()
            TaskPhotoViewerDialog(
                photoPath = path,
                title = task.title,
                onDismiss = { viewingPhotoTask = null },
                onAskAi = { onAskAiWithPhoto(path, cName) }
            )
        }
    }
}
