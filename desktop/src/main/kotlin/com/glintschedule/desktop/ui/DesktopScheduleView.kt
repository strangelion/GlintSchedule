package com.glintschedule.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glintschedule.sync.GlintSyncSnapshot
import com.glintschedule.sync.SyncConflictEngine
import com.glintschedule.sync.SyncCourse
import com.glintschedule.sync.SyncDaySwap
import com.glintschedule.sync.SyncKeyGenerator
import com.glintschedule.sync.SyncSession
import com.glintschedule.sync.SyncWeekMask
import java.time.LocalDate

@Composable
fun DesktopScheduleView(
    snapshot: GlintSyncSnapshot,
    onUpdateSnapshot: (GlintSyncSnapshot) -> Unit,
    onNotify: (String) -> Unit
) {
    val c = LocalDesktopColors.current
    val realCurrentWeek = remember(snapshot.semester.startDateEpochDay) {
        SyncWeekMask.currentWeekNumber(snapshot.semester.startDateEpochDay).coerceIn(1, snapshot.semester.totalWeeks.coerceAtLeast(1))
    }
    var viewWeek by remember(realCurrentWeek) { mutableStateOf(realCurrentWeek) }
    var selectedCourse by remember { mutableStateOf<SyncCourse?>(null) }

    // Inspector form state
    var formName by remember { mutableStateOf("") }
    var formTeacher by remember { mutableStateOf("") }
    var formLocation by remember { mutableStateOf("") }
    var formDay by remember { mutableStateOf("1") }
    var formStartSec by remember { mutableStateOf("1") }
    var formEndSec by remember { mutableStateOf("2") }
    var formStartWeek by remember { mutableStateOf("1") }
    var formEndWeek by remember { mutableStateOf("16") }
    var formHolidayDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var formHolidayLabel by remember { mutableStateOf("放假") }

    val collisions = remember(snapshot.courses) { SyncConflictEngine.detectScheduleCollisions(snapshot.courses) }
    val days = if (snapshot.semester.showWeekends) (1..7).toList() else (1..5).toList()
    val maxSection = remember(snapshot.sectionTimes) { snapshot.sectionTimes.maxOfOrNull { it.sectionNumber } ?: 12 }
    val timeMap = remember(snapshot.sectionTimes) { snapshot.sectionTimes.associateBy { it.sectionNumber } }
    val swapByDate = remember(snapshot.daySwaps) { snapshot.daySwaps.associateBy { it.dateEpochDay } }

    fun loadCourseToForm(course: SyncCourse) {
        selectedCourse = course
        formName = course.name
        formTeacher = course.teacher
        formLocation = course.location
        val s = course.sessions.firstOrNull()
        if (s != null) {
            formDay = s.dayOfWeek.toString()
            formStartSec = s.startSection.toString()
            formEndSec = s.endSection.toString()
        }
    }

    Row(modifier = Modifier.fillMaxSize().padding(18.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        // Left: Weekly Timetable Grid
        Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("第 $viewWeek 周课表", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                    Text("${snapshot.semester.semesterName} · 共 ${snapshot.courses.size} 门课程", fontSize = 12.sp, color = c.textSecondary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { viewWeek = (viewWeek - 1).coerceAtLeast(1) }) { Text("上一周") }
                    OutlinedButton(onClick = { viewWeek = realCurrentWeek }) { Text("本周") }
                    OutlinedButton(onClick = { viewWeek = (viewWeek + 1).coerceAtMost(snapshot.semester.totalWeeks.coerceAtLeast(1)) }) { Text("下一周") }
                }
            }

            if (collisions.isNotEmpty()) {
                DesktopCard(
                    backgroundColor = c.danger.copy(alpha = 0.08f),
                    borderColor = c.danger.copy(alpha = 0.45f)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text(
                            text = "检测到 ${collisions.size} 处排课时间冲突",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.danger
                        )
                        collisions.take(3).forEach { col ->
                            Text(
                                text = "• ${col.courseAName} ↔ ${col.courseBName}：${SyncWeekMask.weekdayLabel(col.dayOfWeek)} ${col.overlapSections} (${col.overlapWeeks})",
                                fontSize = 11.5.sp,
                                color = c.textPrimary
                            )
                        }
                    }
                }
            }

            DesktopCard(modifier = Modifier.weight(1f).fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Header Row
                    Row(
                        modifier = Modifier.fillMaxWidth().background(c.subtle).padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.width(62.dp), contentAlignment = Alignment.Center) {
                            Text("节次", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = c.textSecondary)
                        }
                        days.forEach { d ->
                            val date = SyncWeekMask.dateForWeekAndDay(snapshot.semester.startDateEpochDay, viewWeek, d)
                            val swap = swapByDate[date.toEpochDay()]
                            val isToday = date == LocalDate.now()
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = SyncWeekMask.weekdayLabel(d),
                                    fontSize = 12.sp,
                                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isToday) c.accent else c.textPrimary
                                )
                                Text(
                                    text = buildString {
                                        append("${date.monthValue}/${date.dayOfMonth}")
                                        if (swap != null) append(if (swap.mode == "HOLIDAY") " 假" else " 调")
                                    },
                                    fontSize = 10.sp,
                                    color = if (swap != null) c.warning else c.textMuted
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = c.border, thickness = 0.8.dp)

                    Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        for (sec in 1..maxSection) {
                            val t = timeMap[sec]
                            Row(
                                modifier = Modifier.fillMaxWidth().height(56.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.width(62.dp).fillMaxHeight(),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("$sec", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                                    if (t != null) {
                                        Text(SyncWeekMask.formatMinute(t.startMinuteOfDay), fontSize = 9.5.sp, color = c.textMuted)
                                    }
                                }
                                days.forEach { d ->
                                    val date = SyncWeekMask.dateForWeekAndDay(snapshot.semester.startDateEpochDay, viewWeek, d)
                                    val swap = swapByDate[date.toEpochDay()]
                                    val effectiveDay = when {
                                        swap?.mode == "HOLIDAY" -> -1
                                        swap?.mode == "USE_WEEKDAY" -> swap.sourceDayOfWeek ?: d
                                        else -> d
                                    }
                                    val hits = if (effectiveDay < 0) emptyList() else snapshot.courses.filter { course ->
                                        !course.isUnscheduled && course.sessions.any { s ->
                                            s.dayOfWeek == effectiveDay &&
                                                SyncWeekMask.isActiveInWeek(s.weeksMask, viewWeek) &&
                                                sec in s.startSection..s.endSection
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .border(0.4.dp, c.border.copy(alpha = 0.6f))
                                            .padding(2.dp)
                                            .clickable {
                                                if (hits.isNotEmpty()) {
                                                    loadCourseToForm(hits.first())
                                                } else {
                                                    selectedCourse = null
                                                    formDay = d.toString()
                                                    formStartSec = sec.toString()
                                                    formEndSec = (sec + 1).coerceAtMost(maxSection).toString()
                                                }
                                            }
                                    ) {
                                        if (hits.isNotEmpty()) {
                                            val first = hits.first()
                                            val bg = parseHexColor(first.colorHex)
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(RoundedCornerShape(7.dp))
                                                    .background(bg.copy(alpha = if (c.isDark) 0.34f else 0.16f))
                                                    .border(
                                                        1.dp,
                                                        if (hits.size > 1) c.danger else bg.copy(alpha = 0.55f),
                                                        RoundedCornerShape(7.dp)
                                                    )
                                                    .padding(horizontal = 5.dp, vertical = 3.dp),
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                Text(
                                                    text = if (hits.size > 1) "${first.name} +${hits.size - 1}" else first.name,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = c.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (first.location.isNotBlank()) {
                                                    Text(
                                                        text = first.location,
                                                        fontSize = 9.5.sp,
                                                        color = c.textSecondary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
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
        }

        // Right: Inspector Pane (Add/Edit Course + Quick Holiday)
        DesktopCard(modifier = Modifier.width(310.dp).fillMaxHeight()) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (selectedCourse != null) "编辑课程" else "新增课程",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary
                )
                OutlinedTextField(
                    value = formName,
                    onValueChange = { formName = it },
                    label = { Text("课程名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = formTeacher,
                    onValueChange = { formTeacher = it },
                    label = { Text("教师") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = formLocation,
                    onValueChange = { formLocation = it },
                    label = { Text("教室地点") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = formDay,
                        onValueChange = { formDay = it.filter(Char::isDigit).take(1) },
                        label = { Text("星期(1-7)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = formStartSec,
                        onValueChange = { formStartSec = it.filter(Char::isDigit).take(2) },
                        label = { Text("起始节") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = formEndSec,
                        onValueChange = { formEndSec = it.filter(Char::isDigit).take(2) },
                        label = { Text("结束节") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = formStartWeek,
                        onValueChange = { formStartWeek = it.filter(Char::isDigit).take(2) },
                        label = { Text("起始周") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = formEndWeek,
                        onValueChange = { formEndWeek = it.filter(Char::isDigit).take(2) },
                        label = { Text("结束周") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val name = formName.trim()
                            if (name.isEmpty()) {
                                onNotify("请填写课程名称")
                                return@Button
                            }
                            val d = formDay.toIntOrNull()?.coerceIn(1, 7) ?: 1
                            val ss = formStartSec.toIntOrNull()?.coerceAtLeast(1) ?: 1
                            val es = (formEndSec.toIntOrNull() ?: ss).coerceAtLeast(ss)
                            val sw = formStartWeek.toIntOrNull()?.coerceIn(1, 40) ?: 1
                            val ew = (formEndWeek.toIntOrNull() ?: 16).coerceIn(sw, 40)
                            val session = SyncSession(d, ss, es, weeksMask = SyncWeekMask.fromRange(sw, ew))
                            val palette = listOf("#5B8FB9", "#65A88D", "#E09F5A", "#9E7BB5", "#D97B7B", "#52A8A8")
                            val prev = selectedCourse
                            val nextCourse = (prev ?: SyncCourse(
                                syncKey = SyncKeyGenerator.courseKey(name, formTeacher),
                                name = name,
                                colorHex = palette[snapshot.courses.size % palette.size]
                            )).copy(
                                syncKey = SyncKeyGenerator.courseKey(name, formTeacher),
                                name = name,
                                teacher = formTeacher.trim(),
                                location = formLocation.trim(),
                                isUnscheduled = false,
                                sessions = if (prev != null) (prev.sessions.drop(1) + session).distinct() else listOf(session)
                            )
                            val rest = snapshot.courses.filterNot {
                                SyncKeyGenerator.normalize(it.name) == SyncKeyGenerator.normalize(prev?.name ?: name)
                            }
                            val updatedCourses = rest + nextCourse
                            onUpdateSnapshot(snapshot.copy(courses = updatedCourses, exportedAtMillis = System.currentTimeMillis()))
                            val colCount = SyncConflictEngine.detectScheduleCollisions(updatedCourses).size
                            onNotify(if (colCount > 0) "已保存「$name」（当前有 $colCount 处时间冲突）" else "已保存课程「$name」")
                            selectedCourse = null
                            formName = ""; formTeacher = ""; formLocation = ""
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text(if (selectedCourse != null) "更新" else "添加") }

                    if (selectedCourse != null) {
                        OutlinedButton(
                            onClick = {
                                val target = selectedCourse!!
                                onUpdateSnapshot(
                                    snapshot.copy(
                                        courses = snapshot.courses.filterNot { it.name == target.name },
                                        exportedAtMillis = System.currentTimeMillis()
                                    )
                                )
                                selectedCourse = null
                                formName = ""; formTeacher = ""; formLocation = ""
                                onNotify("已删除课程「${target.name}」")
                            }
                        ) { Text("删除", color = c.danger) }
                    }
                }

                HorizontalDivider(color = c.border, modifier = Modifier.padding(vertical = 4.dp))
                Text("快速放假设置", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                OutlinedTextField(
                    value = formHolidayDate,
                    onValueChange = { formHolidayDate = it },
                    label = { Text("日期 (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = formHolidayLabel,
                    onValueChange = { formHolidayLabel = it },
                    label = { Text("备注") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            runCatching { LocalDate.parse(formHolidayDate.trim()) }.onSuccess { dt ->
                                val rest = snapshot.daySwaps.filterNot { it.dateEpochDay == dt.toEpochDay() }
                                onUpdateSnapshot(
                                    snapshot.copy(
                                        daySwaps = (rest + SyncDaySwap(dt.toEpochDay(), "HOLIDAY", label = formHolidayLabel.ifBlank { "放假" })).sortedBy { it.dateEpochDay },
                                        exportedAtMillis = System.currentTimeMillis()
                                    )
                                )
                                onNotify("已设置 $dt 放假停课")
                            }.onFailure { onNotify("日期格式应为 YYYY-MM-DD") }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("设为放假") }
                    OutlinedButton(
                        onClick = {
                            runCatching { LocalDate.parse(formHolidayDate.trim()) }.onSuccess { dt ->
                                val rest = snapshot.daySwaps.filterNot { it.dateEpochDay == dt.toEpochDay() }
                                onUpdateSnapshot(snapshot.copy(daySwaps = rest, exportedAtMillis = System.currentTimeMillis()))
                                onNotify("已清除 $dt 放假/调休")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("清除") }
                }
            }
        }
    }
}
