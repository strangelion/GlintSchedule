package com.glintschedule.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glintschedule.sync.GlintSyncSnapshot
import com.glintschedule.sync.SyncKeyGenerator
import com.glintschedule.sync.SyncTask
import com.glintschedule.sync.SyncWeekMask
import java.time.LocalDateTime

@Composable
fun DesktopTasksView(
    snapshot: GlintSyncSnapshot,
    shortcutEvent: DesktopShortcutEvent? = null,
    prefilledCourseName: String? = null,
    onPrefilledCourseConsumed: () -> Unit = {},
    onUpdateSnapshot: (GlintSyncSnapshot) -> Unit,
    onSendToAi: (String) -> Unit,
    onNotify: (String) -> Unit
) {
    val c = LocalDesktopColors.current
    val clipboard = LocalClipboardManager.current
    val titleFocus = remember { FocusRequester() }
    val tabs = listOf("全部", "课前", "课后", "已完成")
    var selectedTab by remember { mutableStateOf(0) }
    var newTitle by remember { mutableStateOf("") }
    var newCourseName by remember { mutableStateOf("") }
    var newPhase by remember { mutableStateOf("POST_CLASS") }
    var menuTaskKey by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(prefilledCourseName) {
        if (!prefilledCourseName.isNullOrBlank()) {
            newCourseName = prefilledCourseName
            onPrefilledCourseConsumed()
            runCatching { titleFocus.requestFocus() }
        }
    }

    LaunchedEffect(shortcutEvent?.seq) {
        if (shortcutEvent?.action == DesktopShortcutAction.NEW_ITEM) {
            runCatching { titleFocus.requestFocus() }
        } else if (shortcutEvent?.action == DesktopShortcutAction.ESCAPE) {
            menuTaskKey = null
        }
    }

    fun submitNewTask() {
        val t = newTitle.trim()
        if (t.isEmpty()) return
        val cn = newCourseName.trim().takeIf { it.isNotEmpty() }
        val task = SyncTask(
            syncKey = SyncKeyGenerator.taskKey(t, cn, System.currentTimeMillis()),
            courseName = cn,
            title = t,
            triggerPhase = newPhase,
            remindBeforeNextClass = cn != null
        )
        onUpdateSnapshot(snapshot.copy(tasks = listOf(task) + snapshot.tasks, exportedAtMillis = System.currentTimeMillis()))
        newTitle = ""
        onNotify("已添加待办「$t」")
    }

    val filtered = remember(snapshot.tasks, selectedTab) {
        when (selectedTab) {
            1 -> snapshot.tasks.filter { !it.completed && it.triggerPhase == "PRE_CLASS" }
            2 -> snapshot.tasks.filter { !it.completed && it.triggerPhase == "POST_CLASS" }
            3 -> snapshot.tasks.filter { it.completed }
            else -> snapshot.tasks.filter { !it.completed }
        }
    }

    fun nextPreClassText(task: SyncTask): String? {
        if (task.completed || !task.remindBeforeNextClass || task.courseName.isNullOrBlank()) return null
        val norm = SyncKeyGenerator.normalize(task.courseName!!)
        val course = snapshot.courses.firstOrNull { SyncKeyGenerator.normalize(it.name) == norm } ?: return null
        val timeMap = snapshot.sectionTimes.associateBy { it.sectionNumber }
        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        val lead = snapshot.semester.defaultPreClassLeadMinutes.toLong()
        for (offset in 0L..35L) {
            val date = today.plusDays(offset)
            val week = SyncWeekMask.currentWeekNumber(snapshot.semester.startDateEpochDay, date)
            val hit = course.sessions
                .filter { it.dayOfWeek == date.dayOfWeek.value && SyncWeekMask.isActiveInWeek(it.weeksMask, week) }
                .mapNotNull { s ->
                    val startMin = timeMap[s.startSection]?.startMinuteOfDay ?: return@mapNotNull null
                    val startDt = date.atTime(startMin / 60, startMin % 60)
                    if (startDt.isAfter(now)) startDt.minusMinutes(lead) else null
                }
                .minOrNull()
            if (hit != null) {
                return "课前 ${SyncWeekMask.weekdayLabel(hit.dayOfWeek.value)} %02d:%02d".format(hit.hour, hit.minute)
            }
        }
        return null
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("清单与作业", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                Text("支持课前精确时间提醒与手机端双向同步", fontSize = 12.sp, color = c.textSecondary)
            }
            DesktopSegmentedControl(
                items = tabs,
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                modifier = Modifier.width(340.dp)
            )
        }

        // Quick Add Bar
        DesktopCard {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    placeholder = { Text("输入新作业或课前准备事项（Enter 添加）...") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1.5f)
                        .focusRequester(titleFocus)
                        .onPreviewKeyEvent { ev ->
                            if (ev.type == KeyEventType.KeyDown && ev.key == Key.Enter) {
                                submitNewTask()
                                true
                            } else false
                        }
                )
                OutlinedTextField(
                    value = newCourseName,
                    onValueChange = { newCourseName = it },
                    placeholder = { Text("关联课程（可空）") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(0.9f)
                )
                DesktopPill(
                    label = if (newPhase == "PRE_CLASS") "课前" else "课后",
                    selected = true,
                    onClick = { newPhase = if (newPhase == "PRE_CLASS") "POST_CLASS" else "PRE_CLASS" }
                )
                DesktopPrimaryButton(
                    text = "添加",
                    icon = DesktopGlintIcons.Plus,
                    onClick = { submitNewTask() }
                )
            }
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(DesktopGlintIcons.Tasks, null, tint = c.textMuted, modifier = Modifier.size(32.dp))
                    Text("当前分类暂无待办", fontSize = 14.sp, color = c.textMuted)
                }
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered, key = { "${it.syncKey}_${it.createdAtMillis}_${it.title}" }) { task ->
                    val preHint = nextPreClassText(task)
                    val rowKey = "${task.syncKey}_${task.createdAtMillis}_${task.title}"
                    val interactionSource = remember(rowKey) { MutableInteractionSource() }
                    val hovered by interactionSource.collectIsHoveredAsState()

                    fun toggleTask() {
                        val next = snapshot.tasks.map {
                            if (it === task || (it.syncKey == task.syncKey && it.title == task.title)) {
                                it.copy(completed = !task.completed)
                            } else it
                        }
                        onUpdateSnapshot(snapshot.copy(tasks = next, exportedAtMillis = System.currentTimeMillis()))
                    }

                    fun togglePhase() {
                        val nextPhase = if (task.triggerPhase == "PRE_CLASS") "POST_CLASS" else "PRE_CLASS"
                        val next = snapshot.tasks.map {
                            if (it === task || (it.syncKey == task.syncKey && it.title == task.title)) {
                                it.copy(triggerPhase = nextPhase)
                            } else it
                        }
                        onUpdateSnapshot(snapshot.copy(tasks = next, exportedAtMillis = System.currentTimeMillis()))
                    }

                    Box {
                        DesktopCard(
                            cornerRadius = 14.dp,
                            borderColor = if (hovered) c.accent.copy(alpha = 0.55f) else null
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .hoverable(interactionSource)
                                    .desktopContextTrigger(
                                        onClick = {},
                                        onDoubleClick = { toggleTask() },
                                        onContextMenu = { menuTaskKey = rowKey }
                                    )
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { toggleTask() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (task.completed) DesktopGlintIcons.CheckBoxChecked else DesktopGlintIcons.CheckBoxEmpty,
                                        contentDescription = if (task.completed) "标为未完成" else "标为已完成",
                                        tint = if (task.completed) c.accent else c.textMuted,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = task.title,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (task.completed) c.textMuted else c.textPrimary,
                                        textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = if (task.triggerPhase == "PRE_CLASS") "课前准备" else "课后作业",
                                            fontSize = 10.5.sp,
                                            color = c.accent,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(c.accentSoft).padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                        if (!task.courseName.isNullOrBlank()) {
                                            Text(task.courseName!!, fontSize = 11.sp, color = c.textSecondary)
                                        }
                                        if (preHint != null) {
                                            Text(
                                                text = preHint,
                                                fontSize = 10.5.sp,
                                                color = c.textSecondary,
                                                modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(c.subtle).padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                DesktopGhostButton(
                                    text = "问 AI",
                                    icon = DesktopGlintIcons.Sparkles,
                                    tint = c.accent,
                                    onClick = {
                                        onSendToAi("关于待办「${task.title}」（课程：${task.courseName ?: "通用"}），请帮我拆解执行步骤并给出时间规划建议。")
                                    }
                                )
                                DesktopIconButton(
                                    icon = DesktopGlintIcons.Trash,
                                    contentDescription = "删除待办",
                                    tint = c.danger,
                                    onClick = {
                                        val next = snapshot.tasks.filterNot { it.syncKey == task.syncKey && it.title == task.title }
                                        onUpdateSnapshot(snapshot.copy(tasks = next, exportedAtMillis = System.currentTimeMillis()))
                                    }
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = menuTaskKey == rowKey,
                            onDismissRequest = { menuTaskKey = null }
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (task.completed) "恢复未完成" else "标记已完成") },
                                leadingIcon = { Icon(DesktopGlintIcons.Check, null, modifier = Modifier.size(16.dp)) },
                                onClick = { menuTaskKey = null; toggleTask() }
                            )
                            DropdownMenuItem(
                                text = { Text("切换课前/课后") },
                                leadingIcon = { Icon(DesktopGlintIcons.Refresh, null, modifier = Modifier.size(16.dp)) },
                                onClick = { menuTaskKey = null; togglePhase() }
                            )
                            DropdownMenuItem(
                                text = { Text("发给 AI 拆解") },
                                leadingIcon = { Icon(DesktopGlintIcons.Sparkles, null, modifier = Modifier.size(16.dp)) },
                                onClick = {
                                    menuTaskKey = null
                                    onSendToAi("关于待办「${task.title}」（课程：${task.courseName ?: "通用"}），请帮我拆解执行步骤并给出时间规划建议。")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("复制标题") },
                                leadingIcon = { Icon(DesktopGlintIcons.Copy, null, modifier = Modifier.size(16.dp)) },
                                onClick = {
                                    menuTaskKey = null
                                    clipboard.setText(AnnotatedString(task.title))
                                    onNotify("已复制待办标题")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("删除", color = c.danger) },
                                leadingIcon = { Icon(DesktopGlintIcons.Trash, null, tint = c.danger, modifier = Modifier.size(16.dp)) },
                                onClick = {
                                    menuTaskKey = null
                                    val next = snapshot.tasks.filterNot { it.syncKey == task.syncKey && it.title == task.title }
                                    onUpdateSnapshot(snapshot.copy(tasks = next, exportedAtMillis = System.currentTimeMillis()))
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
