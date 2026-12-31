package com.glintschedule.app.ui.tasks

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.glintschedule.app.data.db.CourseWithSessions
import com.glintschedule.app.model.TaskTriggerPhase
import com.glintschedule.app.ui.theme.GlintIcons
import com.glintschedule.app.ui.theme.GlintInlineDateTimeRow
import com.glintschedule.app.ui.theme.GlintPillChip
import com.glintschedule.app.ui.theme.LocalPureColors
import com.glintschedule.app.ui.theme.PureCard
import com.glintschedule.app.ui.theme.PureSelectablePill
import com.glintschedule.app.util.TaskPhotoStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Full-screen pinch-to-zoom homework / blackboard photo viewer with 1-tap AI analysis handoff.
 */
@Composable
fun TaskPhotoViewerDialog(
    photoPath: String,
    title: String,
    onDismiss: () -> Unit,
    onAskAi: (() -> Unit)? = null
) {
    val colors = LocalPureColors.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, photoPath) {
        value = withContext(Dispatchers.IO) {
            TaskPhotoStore.decodeFull(photoPath, 1800)?.asImageBitmap()
        }
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
        ) {
            bitmap?.let { img ->
                Image(
                    bitmap = img,
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(1f, 4f)
                                scale = nextScale
                                offset = if (nextScale > 1f) offset + pan else Offset.Zero
                            }
                        }
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        }
                )
            } ?: Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("正在加载照片...", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier.weight(1f).padding(end = 12.dp)
                )
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(GlintIcons.Close, contentDescription = "关闭", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }

            if (onAskAi != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 28.dp)
                        .clip(RoundedCornerShape(50))
                        .background(colors.accent)
                        .clickable {
                            onDismiss()
                            onAskAi()
                        }
                        .padding(horizontal = 20.dp, vertical = 11.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(GlintIcons.Sparkles, null, tint = Color.White, modifier = Modifier.size(17.dp))
                        Text("让 AI 看图整理", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

/**
 * Thumb-friendly quick homework/photo composer sheet with:
 * - Instant camera / gallery attachment
 * - Next-class pre-reminder toggle
 * - Custom timed reminder (inline swipeable calendar + circular time wheel)
 * - 1-tap AI photo analysis handoff
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickHomeworkComposerSheet(
    courses: List<CourseWithSessions>,
    initialCourseId: Long?,
    initialCourseBadge: String?,
    photoPath: String?,
    onCapturePhoto: () -> Unit,
    onPickGalleryPhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    onAskAiWithPhoto: (photoPath: String, courseName: String) -> Unit,
    onDismiss: () -> Unit,
    onSave: (
        courseId: Long?,
        title: String,
        phase: TaskTriggerPhase,
        isRecurring: Boolean,
        photoPath: String?,
        remindBeforeNextClass: Boolean,
        customReminderAtMillis: Long?
    ) -> Unit
) {
    val colors = LocalPureColors.current
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden }
    )
    val blockDismissScroll = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                Offset(0f, available.y.coerceAtLeast(0f))
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
                Velocity(0f, available.y.coerceAtLeast(0f))
        }
    }

    var title by remember { mutableStateOf("") }
    var phase by remember { mutableStateOf(TaskTriggerPhase.POST_CLASS) }
    var selectedCourseId by remember(initialCourseId) { mutableStateOf(initialCourseId) }
    var isRecurring by remember { mutableStateOf(false) }
    var remindBeforeNext by remember(initialCourseId) { mutableStateOf(true) }

    val now = remember { LocalDateTime.now() }
    val defaultReminder = remember {
        if (now.toLocalTime().isBefore(LocalTime.of(19, 30))) {
            now.toLocalDate() to LocalTime.of(20, 0)
        } else {
            now.toLocalDate().plusDays(1) to LocalTime.of(8, 0)
        }
    }
    var enableCustomReminder by remember { mutableStateOf(false) }
    var reminderDate by remember { mutableStateOf(defaultReminder.first) }
    var reminderHour by remember { mutableIntStateOf(defaultReminder.second.hour) }
    var reminderMinute by remember { mutableIntStateOf(defaultReminder.second.minute) }
    var expandedSlot by remember { mutableStateOf<String?>("time") }
    var viewingPhoto by remember { mutableStateOf(false) }

    val thumbBitmap by produceState<ImageBitmap?>(initialValue = null, photoPath) {
        value = if (!photoPath.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                TaskPhotoStore.decodeThumbnail(photoPath, 420)?.asImageBitmap()
            }
        } else null
    }

    val selectedCourseName = courses.firstOrNull { it.course.id == selectedCourseId }?.course?.name.orEmpty()
    val canSave = title.isNotBlank() || !photoPath.isNullOrBlank()

    fun doSave() {
        val finalTitle = title.trim().ifBlank {
            val timeStr = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
            if (selectedCourseName.isNotBlank()) "$selectedCourseName · 课堂板书 $timeStr"
            else "课堂板书 $timeStr"
        }
        val customMs = if (enableCustomReminder) {
            LocalDateTime.of(reminderDate, LocalTime.of(reminderHour, reminderMinute))
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        } else null
        onSave(
            selectedCourseId,
            finalTitle,
            phase,
            isRecurring,
            photoPath,
            selectedCourseId != null && remindBeforeNext,
            customMs
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        containerColor = colors.canvas,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .nestedScroll(blockDismissScroll)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(top = 16.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "速记作业 / 拍板书",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )

            if (!initialCourseBadge.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.accentSoft)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(GlintIcons.Sparkles, null, tint = colors.accent, modifier = Modifier.size(15.dp))
                    Text(
                        text = initialCourseBadge,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.accent
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                placeholder = {
                    Text(if (photoPath != null) "可留空，自动生成标题或补充备注..." else "如：完成第3章习题、带实验报告")
                },
                singleLine = false,
                maxLines = 3,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            // Photo capture / preview section
            PureCard(cornerRadius = 16.dp) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onCapturePhoto,
                            modifier = Modifier.weight(1f).height(40.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border)
                        ) {
                            Icon(GlintIcons.Camera, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(if (photoPath != null) "重拍" else "立刻拍照", fontSize = 12.5.sp)
                        }
                        OutlinedButton(
                            onClick = onPickGalleryPhoto,
                            modifier = Modifier.weight(1f).height(40.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border)
                        ) {
                            Icon(GlintIcons.ImageFrame, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("相册选图", fontSize = 12.5.sp)
                        }
                    }

                    if (!photoPath.isNullOrBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.cardSubtle)
                                    .clickable { viewingPhoto = true }
                            ) {
                                thumbBitmap?.let { bmp ->
                                    Image(
                                        bitmap = bmp,
                                        contentDescription = "已拍板书",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("已附带私有照片（点图放大）", fontSize = 12.sp, color = colors.textSecondary)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    GlintPillChip(
                                        text = "AI 看图整理",
                                        active = true,
                                        onClick = { onAskAiWithPhoto(photoPath, selectedCourseName) }
                                    )
                                    GlintPillChip(
                                        text = "移除",
                                        active = false,
                                        onClick = onRemovePhoto
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Phase & course binding
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TaskTriggerPhase.entries.forEach { p ->
                    PureSelectablePill(label = p.label, selected = phase == p, onClick = { phase = p })
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PureSelectablePill(label = "通用", selected = selectedCourseId == null, onClick = { selectedCourseId = null })
                courses.take(10).forEach { cws ->
                    PureSelectablePill(
                        label = cws.course.name,
                        selected = selectedCourseId == cws.course.id,
                        onClick = { selectedCourseId = cws.course.id }
                    )
                }
            }

            // Reminders card (next-class + timed custom reminder)
            PureCard(cornerRadius = 16.dp) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("下节该课前自动提醒", fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                            Text("未完成时自动附带在该课的课前提醒中", fontSize = 11.sp, color = colors.textMuted)
                        }
                        Switch(
                            checked = selectedCourseId != null && remindBeforeNext,
                            enabled = selectedCourseId != null,
                            onCheckedChange = { remindBeforeNext = it }
                        )
                    }
                    HorizontalDivider(thickness = 0.6.dp, color = colors.border.copy(alpha = 0.55f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("定时提醒", fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                            Text("到点弹出通知（附照片预览与一键完成）", fontSize = 11.sp, color = colors.textMuted)
                        }
                        Switch(
                            checked = enableCustomReminder,
                            onCheckedChange = { enableCustomReminder = it }
                        )
                    }
                    AnimatedVisibility(
                        visible = enableCustomReminder,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        GlintInlineDateTimeRow(
                            label = "提醒时间",
                            date = reminderDate,
                            dateExpanded = expandedSlot == "date",
                            onToggleDate = { expandedSlot = if (expandedSlot == "date") null else "date" },
                            onSelectDate = { reminderDate = it },
                            showTime = true,
                            hour = reminderHour,
                            minute = reminderMinute,
                            timeExpanded = expandedSlot == "time",
                            onToggleTime = { expandedSlot = if (expandedSlot == "time") null else "time" },
                            onTimeChange = { h, m ->
                                reminderHour = h
                                reminderMinute = m
                            }
                        )
                    }
                }
            }

            // Thumb-zone bottom actions
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    Text("取消", fontSize = 14.sp, color = colors.textSecondary)
                }
                Button(
                    onClick = { doSave() },
                    enabled = canSave,
                    modifier = Modifier.weight(1.4f).height(46.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(GlintIcons.Check, null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("保存作业", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (viewingPhoto && !photoPath.isNullOrBlank()) {
        TaskPhotoViewerDialog(
            photoPath = photoPath,
            title = selectedCourseName.ifBlank { "课堂板书" },
            onDismiss = { viewingPhoto = false },
            onAskAi = { onAskAiWithPhoto(photoPath, selectedCourseName) }
        )
    }
}
