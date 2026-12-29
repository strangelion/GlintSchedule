package com.glintschedule.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.glintschedule.app.ui.theme.LocalPureColors
import com.glintschedule.app.ui.theme.PureCard
import com.glintschedule.app.ui.theme.PureHeaderBar
import com.glintschedule.app.ui.theme.PureSelectablePill
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glintschedule.app.data.db.CourseEntity
import com.glintschedule.app.data.db.CourseSessionEntity
import com.glintschedule.app.data.db.CourseWithSessions
import com.glintschedule.app.data.repository.AutomationRuleResolver
import com.glintschedule.app.engine.ScheduleCalculator
import com.glintschedule.app.ui.automation.PostClassRuleEditor
import com.glintschedule.app.ui.automation.PreClassRuleEditor
import com.glintschedule.app.ui.automation.SwitchRow
import com.glintschedule.app.ui.schedule.AppUiState
import com.glintschedule.app.data.prefs.ThemePrefs
import com.glintschedule.app.ui.theme.CourseColorPalette
import com.glintschedule.app.ui.theme.PureColorWheelDialog
import com.glintschedule.app.ui.theme.parseCourseColor
import androidx.compose.runtime.collectAsState
import com.glintschedule.app.util.WeekMaskUtils
import com.glintschedule.app.util.WeekMode

private data class SessionDraft(
    var dayOfWeek: Int = 1,
    var startSection: Int = 1,
    var endSection: Int = 2,
    var locationOverride: String = "",
    var teacherOverride: String = "",
    var weeksMask: Long = WeekMaskUtils.fromRange(1, 16)
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CourseEditorScreen(
    existingCourse: CourseWithSessions?,
    initialDayOfWeek: Int?,
    initialStartSection: Int?,
    appState: AppUiState,
    onSave: (CourseEntity, List<CourseSessionEntity>) -> Unit,
    onBack: () -> Unit
) {
    val totalWeeks = appState.semesterConfig.totalWeeks.coerceIn(10, 30)
    val maxSection = (appState.sectionTimes.maxOfOrNull { it.sectionNumber } ?: 12).coerceAtLeast(8)

    var name by remember { mutableStateOf(existingCourse?.course?.name.orEmpty()) }
    var teacher by remember { mutableStateOf(existingCourse?.course?.teacher.orEmpty()) }
    var location by remember { mutableStateOf(existingCourse?.course?.location.orEmpty()) }
    var note by remember { mutableStateOf(existingCourse?.course?.note.orEmpty()) }
    var creditsStr by remember {
        mutableStateOf(existingCourse?.course?.credits?.takeIf { it > 0f }?.toString().orEmpty())
    }
    var isUnscheduled by remember { mutableStateOf(existingCourse?.course?.isUnscheduled ?: false) }
    var colorHex by remember {
        mutableStateOf(existingCourse?.course?.colorHex ?: CourseColorPalette.random())
    }

    val sessions = remember {
        mutableStateListOf<SessionDraft>().apply {
            if (existingCourse != null && existingCourse.sessions.isNotEmpty()) {
                existingCourse.sessions.forEach { s ->
                    add(
                        SessionDraft(
                            dayOfWeek = s.dayOfWeek,
                            startSection = s.startSection,
                            endSection = s.endSection,
                            locationOverride = s.locationOverride.orEmpty(),
                            teacherOverride = s.teacherOverride.orEmpty(),
                            weeksMask = s.weeksMask
                        )
                    )
                }
            } else {
                val startSec = (initialStartSection ?: 1).coerceIn(1, maxSection)
                add(
                    SessionDraft(
                        dayOfWeek = (initialDayOfWeek ?: 1).coerceIn(1, 7),
                        startSection = startSec,
                        endSection = (startSec + 1).coerceAtMost(maxSection),
                        weeksMask = WeekMaskUtils.fromRange(1, minOf(16, totalWeeks))
                    )
                )
            }
        }
    }

    var overrideAutomation by remember { mutableStateOf(existingCourse?.course?.overrideAutomation ?: false) }
    var leadMinutes by remember {
        mutableIntStateOf(
            existingCourse?.course?.preClassLeadMinutes ?: appState.semesterConfig.defaultPreClassLeadMinutes
        )
    }
    var postDelayMinutes by remember {
        mutableIntStateOf(
            existingCourse?.course?.postClassDelayMinutes ?: appState.semesterConfig.defaultPostClassDelayMinutes
        )
    }
    var preConfig by remember {
        mutableStateOf(
            if (existingCourse != null && existingCourse.course.overrideAutomation) {
                AutomationRuleResolver.decodePre(existingCourse.course.preActionsJson)
            } else {
                AutomationRuleResolver.decodePre(appState.semesterConfig.defaultPreActionsJson)
            }
        )
    }
    var postConfig by remember {
        mutableStateOf(
            if (existingCourse != null && existingCourse.course.overrideAutomation) {
                AutomationRuleResolver.decodePost(existingCourse.course.postActionsJson)
            } else {
                AutomationRuleResolver.decodePost(appState.semesterConfig.defaultPostActionsJson)
            }
        )
    }

    val colors = LocalPureColors.current
    val customPalette by ThemePrefs.customPaletteHexes.collectAsState()
    var showColorWheel by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize().background(colors.canvas)) {
        PureHeaderBar(
            title = if (existingCourse == null) "新建课程" else "编辑课程",
            onBack = onBack,
            actions = {
                TextButton(
                    enabled = name.isNotBlank() && (isUnscheduled || sessions.isNotEmpty()),
                    onClick = {
                        val entity = CourseEntity(
                            id = existingCourse?.course?.id ?: 0L,
                            name = name.trim(),
                            teacher = teacher.trim(),
                            location = location.trim(),
                            colorHex = colorHex,
                            note = note.trim(),
                            credits = creditsStr.toFloatOrNull() ?: 0f,
                            isUnscheduled = isUnscheduled,
                            overrideAutomation = overrideAutomation,
                            preClassLeadMinutes = if (overrideAutomation) leadMinutes else null,
                            postClassDelayMinutes = if (overrideAutomation) postDelayMinutes else null,
                            preActionsJson = if (overrideAutomation) AutomationRuleResolver.encodePre(preConfig) else null,
                            postActionsJson = if (overrideAutomation) AutomationRuleResolver.encodePost(postConfig) else null
                        )
                        val sessionEntities = if (isUnscheduled) emptyList() else sessions.map { d ->
                            CourseSessionEntity(
                                courseId = entity.id,
                                dayOfWeek = d.dayOfWeek,
                                startSection = d.startSection,
                                endSection = maxOf(d.startSection, d.endSection),
                                locationOverride = d.locationOverride.trim().takeIf { it.isNotEmpty() },
                                teacherOverride = d.teacherOverride.trim().takeIf { it.isNotEmpty() },
                                weeksMask = if (d.weeksMask != 0L) d.weeksMask else WeekMaskUtils.fromRange(1, totalWeeks)
                            )
                        }
                        onSave(entity, sessionEntities)
                    }
                ) {
                    Icon(Icons.Rounded.Check, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("保存", fontWeight = FontWeight.Bold)
                }
            }
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("课程名称 *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = location,
                        onValueChange = { location = it },
                        label = { Text("默认教室 / 地点") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = teacher,
                        onValueChange = { teacher = it },
                        label = { Text("任课教师") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = creditsStr,
                        onValueChange = { creditsStr = it },
                        label = { Text("学分（选填，如 2.5）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("备注（选填）") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    SwitchRow(
                        title = "未排时间课程（网课/慕课/实践课）",
                        subtitle = "不占用周视图格子，收纳在课表顶部折叠区",
                        checked = isUnscheduled,
                        onCheckedChange = { isUnscheduled = it }
                    )
                    Text("课程卡片颜色（${colorHex.uppercase()}）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        (customPalette.ifEmpty { CourseColorPalette }).forEach { hex ->
                            val selected = hex.equals(colorHex, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(parseCourseColor(hex))
                                    .border(
                                        width = if (selected) 2.5.dp else 0.dp,
                                        color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                        shape = CircleShape
                                    )
                                    .clickable { colorHex = hex }
                            )
                        }
                        PureSelectablePill(
                            label = "色轮自选",
                            selected = false,
                            onClick = { showColorWheel = true }
                        )
                    }
                    if (showColorWheel) {
                        PureColorWheelDialog(
                            title = "自定义课程颜色",
                            initialHex = colorHex,
                            quickSwatches = customPalette,
                            onDismiss = { showColorWheel = false },
                            onConfirm = { picked -> colorHex = picked }
                        )
                    }
                }
            }

            // Live conflict detection
            val conflicts = if (isUnscheduled) emptyList() else {
                val candSessions = sessions.map { d ->
                    CourseSessionEntity(
                        courseId = existingCourse?.course?.id ?: 0L,
                        dayOfWeek = d.dayOfWeek,
                        startSection = d.startSection,
                        endSection = maxOf(d.startSection, d.endSection),
                        weeksMask = d.weeksMask
                    )
                }
                ScheduleCalculator.detectConflicts(candSessions, appState.courses, existingCourse?.course?.id ?: 0L)
            }
            if (conflicts.isNotEmpty()) {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("检测到时间冲突（仍可强制保存）", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
                        conflicts.take(4).forEach { c ->
                            Text(
                                "• 与「${c.existingCourseName}」在 ${WeekMaskUtils.dayOfWeekLabel(c.dayOfWeek)} ${c.overlapSections}（${c.overlapWeeks}）重叠",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            // Time slots
            if (!isUnscheduled) sessions.forEachIndexed { idx, draft ->
                Card(shape = RoundedCornerShape(16.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("上课时间段 ${idx + 1}", fontWeight = FontWeight.SemiBold)
                            if (sessions.size > 1) {
                                IconButton(onClick = { sessions.removeAt(idx) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "移除时间段")
                                }
                            }
                        }

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (day in 1..7) {
                                PureSelectablePill(
                                    selected = draft.dayOfWeek == day,
                                    onClick = { sessions[idx] = draft.copy(dayOfWeek = day) },
                                    label = WeekMaskUtils.dayOfWeekShortLabel(day)
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("第", style = MaterialTheme.typography.bodyMedium)
                            StepperChip(
                                value = draft.startSection,
                                min = 1,
                                max = maxSection,
                                onChange = { s ->
                                    sessions[idx] = draft.copy(
                                        startSection = s,
                                        endSection = maxOf(s, draft.endSection)
                                    )
                                }
                            )
                            Text("节 到 第", style = MaterialTheme.typography.bodyMedium)
                            StepperChip(
                                value = draft.endSection,
                                min = draft.startSection,
                                max = maxSection,
                                onChange = { e -> sessions[idx] = draft.copy(endSection = e) }
                            )
                            Text("节", style = MaterialTheme.typography.bodyMedium)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "周次：${WeekMaskUtils.formatWeeks(draft.weeksMask, totalWeeks)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                            Row {
                                TextButton(onClick = {
                                    sessions[idx] = draft.copy(weeksMask = WeekMaskUtils.fromRange(1, totalWeeks, WeekMode.ALL))
                                }) { Text("全选", fontSize = 11.sp) }
                                TextButton(onClick = {
                                    sessions[idx] = draft.copy(weeksMask = WeekMaskUtils.fromRange(1, totalWeeks, WeekMode.ODD))
                                }) { Text("单", fontSize = 11.sp) }
                                TextButton(onClick = {
                                    sessions[idx] = draft.copy(weeksMask = WeekMaskUtils.fromRange(1, totalWeeks, WeekMode.EVEN))
                                }) { Text("双", fontSize = 11.sp) }
                                TextButton(onClick = {
                                    sessions[idx] = draft.copy(weeksMask = 0L)
                                }) { Text("清空", fontSize = 11.sp) }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (w in 1..totalWeeks) {
                                val active = WeekMaskUtils.isActiveInWeek(draft.weeksMask, w)
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (active) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        )
                                        .clickable {
                                            sessions[idx] = draft.copy(weeksMask = WeekMaskUtils.toggleWeek(draft.weeksMask, w))
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "$w",
                                        fontSize = 12.sp,
                                        textAlign = TextAlign.Center,
                                        color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = draft.locationOverride,
                            onValueChange = { sessions[idx] = draft.copy(locationOverride = it) },
                            label = { Text("该时段单独教室（可选，覆盖默认教室）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            if (!isUnscheduled) OutlinedButton(
                onClick = {
                    sessions.add(
                        SessionDraft(
                            dayOfWeek = 1,
                            startSection = 1,
                            endSection = 2,
                            weeksMask = WeekMaskUtils.fromRange(1, minOf(16, totalWeeks))
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("添加另一个上课时间段")
            }

            // Per-course automation override card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SwitchRow(
                        title = "为此课程单独配置提醒与操作",
                        subtitle = "例如：实验课/体育课单独设置提前提醒、震动或关联应用",
                        checked = overrideAutomation,
                        onCheckedChange = { overrideAutomation = it }
                    )
                    if (overrideAutomation) {
                        Text("课前操作", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        PreClassRuleEditor(
                            leadMinutes = leadMinutes,
                            onLeadMinutesChange = { leadMinutes = it },
                            config = preConfig,
                            onConfigChange = { preConfig = it }
                        )
                        Spacer(Modifier.height(4.dp))
                        Text("课后操作", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        PostClassRuleEditor(
                            delayMinutes = postDelayMinutes,
                            onDelayMinutesChange = { postDelayMinutes = it },
                            config = postConfig,
                            onConfigChange = { postConfig = it }
                        )
                    }
                }
            }

            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun StepperChip(value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 4.dp)
    ) {
        TextButton(
            onClick = { if (value > min) onChange(value - 1) },
            modifier = Modifier.size(32.dp)
        ) { Text("−") }
        Text("$value", fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp))
        TextButton(
            onClick = { if (value < max) onChange(value + 1) },
            modifier = Modifier.size(32.dp)
        ) { Text("+") }
    }
}
