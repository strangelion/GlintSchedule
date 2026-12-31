package com.glintschedule.app.ui.schedule

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.glintschedule.app.AppContainer
import com.glintschedule.app.data.db.CourseEntity
import com.glintschedule.app.data.db.CourseExceptionEntity
import com.glintschedule.app.data.db.CourseExceptionType
import com.glintschedule.app.data.db.CourseSessionEntity
import com.glintschedule.app.data.db.CourseTaskEntity
import com.glintschedule.app.data.db.CourseWithSessions
import com.glintschedule.app.data.db.DaySwapEntity
import com.glintschedule.app.data.db.GlintScheduleDatabase
import com.glintschedule.app.data.db.SectionTimeEntity
import com.glintschedule.app.data.db.SemesterConfigEntity
import com.glintschedule.app.engine.ExecutionSummary
import com.glintschedule.app.engine.LiveScheduleStatus
import com.glintschedule.app.engine.ResolvedClassInstance
import com.glintschedule.app.engine.ScheduleCalculator
import com.glintschedule.app.importer.CourseImportParsers
import com.glintschedule.app.importer.ImportResult
import com.glintschedule.app.model.PostClassActionConfig
import com.glintschedule.app.model.PreClassActionConfig
import com.glintschedule.app.model.TaskTriggerPhase
import com.glintschedule.app.util.TaskPhotoStore
import com.glintschedule.app.util.WeekMaskUtils
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.LocalDateTime

data class AppUiState(
    val semesterConfig: SemesterConfigEntity = GlintScheduleDatabase.defaultSemesterConfig(),
    val sectionTimes: List<SectionTimeEntity> = GlintScheduleDatabase.defaultSectionTimes(),
    val courses: List<CourseWithSessions> = emptyList(),
    val tasks: List<CourseTaskEntity> = emptyList(),
    val exceptions: List<CourseExceptionEntity> = emptyList(),
    val daySwaps: List<DaySwapEntity> = emptyList(),
    val currentWeek: Int = 1,
    val liveStatus: LiveScheduleStatus = LiveScheduleStatus.NoClassToday
)

private data class BaseDataBundle(
    val cfg: SemesterConfigEntity,
    val times: List<SectionTimeEntity>,
    val courses: List<CourseWithSessions>,
    val tasks: List<CourseTaskEntity>
)

class MainViewModel(val container: AppContainer) : ViewModel() {

    private val repo = container.repository
    private val jsonParser = Json { ignoreUnknownKeys = true }
    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents = _toastEvents.asSharedFlow()

    private val baseFlow = combine(
        repo.observeSemesterConfig(),
        repo.observeSectionTimes(),
        repo.observeAllCoursesWithSessions(),
        repo.observeAllTasks()
    ) { cfg, times, courses, tasks ->
        BaseDataBundle(cfg, times, courses, tasks)
    }

    val uiState: StateFlow<AppUiState> = combine(
        baseFlow,
        repo.observeExceptions(),
        repo.observeDaySwaps()
    ) { base, exceptions, daySwaps ->
        val today = LocalDate.now()
        val week = WeekMaskUtils.currentWeekNumber(base.cfg.startDateEpochDay, today)
        val todayClasses = ScheduleCalculator.getClassesForDate(
            today, base.cfg, base.courses, base.times, exceptions, daySwaps
        )
        AppUiState(
            semesterConfig = base.cfg,
            sectionTimes = base.times,
            courses = base.courses,
            tasks = base.tasks,
            exceptions = exceptions,
            daySwaps = daySwaps,
            currentWeek = week,
            liveStatus = ScheduleCalculator.computeLiveStatus(LocalDateTime.now(), todayClasses)
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppUiState())

    private fun emitMessage(msg: String) {
        _toastEvents.tryEmit(msg)
    }

    fun saveCourse(course: CourseEntity, sessions: List<CourseSessionEntity>, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            repo.saveCourseWithSessions(course, sessions)
            emitMessage("已保存课程「${course.name}」并更新提醒")
            onSaved()
        }
    }

    fun deleteCourses(ids: List<Long>) {
        viewModelScope.launch {
            repo.deleteCourses(ids)
            emitMessage("已删除 ${ids.size} 门课程")
        }
    }

    fun clearAllCourses() {
        viewModelScope.launch {
            repo.clearAllCourses()
            emitMessage("已清空全部课程")
        }
    }

    fun batchUpdateColor(ids: List<Long>, colorHex: String) {
        viewModelScope.launch {
            repo.batchUpdateColor(ids, colorHex)
            emitMessage("已批量更新颜色")
        }
    }

    fun applyPaletteToAllCourses(paletteHexes: List<String>) {
        viewModelScope.launch {
            val count = repo.applyPaletteToAllCourses(paletteHexes)
            emitMessage(if (count > 0) "已将新配色应用到全部 $count 门课程" else "当前暂无课程可更新配色")
        }
    }

    fun batchShiftWeeks(ids: List<Long>, delta: Int) {
        viewModelScope.launch {
            repo.batchShiftWeeks(ids, delta)
            val sign = if (delta > 0) "+$delta" else "$delta"
            emitMessage("已将选中课程周次顺延 $sign 周")
        }
    }

    fun batchUpdateOverride(ids: List<Long>, override: Boolean) {
        viewModelScope.launch {
            repo.batchUpdateOverride(ids, override)
            emitMessage(if (override) "已开启单独自动化规则" else "已恢复跟随全局规则")
        }
    }

    fun saveException(exception: CourseExceptionEntity) {
        viewModelScope.launch {
            repo.saveException(exception)
            val label = runCatching { CourseExceptionType.valueOf(exception.type).label }.getOrDefault("调整")
            emitMessage("已保存「$label」并重算提醒")
        }
    }

    fun deleteException(exception: CourseExceptionEntity) {
        viewModelScope.launch {
            repo.deleteException(exception)
            emitMessage("已撤销该条课程调整")
        }
    }

    fun quickCancelSession(instance: ResolvedClassInstance) {
        if (instance.exceptionId != null) {
            viewModelScope.launch {
                val target = uiState.value.exceptions.firstOrNull { it.id == instance.exceptionId }
                if (target != null) repo.deleteException(target)
                emitMessage("已移除本次临时安排")
            }
            return
        }
        saveException(
            CourseExceptionEntity(
                type = CourseExceptionType.CANCELLED.name,
                courseId = instance.course.id,
                sessionId = instance.session.id,
                originalDateEpochDay = instance.date.toEpochDay(),
                titleOverride = instance.course.name,
                note = "单次停课"
            )
        )
    }

    fun quickMoveSession(
        instance: ResolvedClassInstance,
        targetDate: LocalDate,
        startSection: Int,
        endSection: Int,
        newLocation: String
    ) {
        saveException(
            CourseExceptionEntity(
                type = CourseExceptionType.MOVED.name,
                courseId = instance.course.id,
                sessionId = instance.session.id,
                originalDateEpochDay = instance.date.toEpochDay(),
                targetDateEpochDay = targetDate.toEpochDay(),
                targetStartSection = startSection,
                targetEndSection = maxOf(startSection, endSection),
                titleOverride = instance.course.name,
                locationOverride = newLocation.trim().takeIf { it.isNotEmpty() },
                note = "从 ${instance.date} 调至 $targetDate"
            )
        )
    }

    fun saveDaySwap(swap: DaySwapEntity) {
        viewModelScope.launch {
            repo.saveDaySwap(swap)
            emitMessage("已保存调休设置并重算提醒")
        }
    }

    fun saveDaySwaps(swaps: List<DaySwapEntity>) {
        if (swaps.isEmpty()) return
        viewModelScope.launch {
            repo.saveDaySwaps(swaps)
            val msg = if (swaps.size > 1) "已保存放假时间段（共 ${swaps.size} 天）并重算提醒" else "已保存放假/调休设置并重算提醒"
            emitMessage(msg)
        }
    }

    fun deleteDaySwap(swap: DaySwapEntity) {
        viewModelScope.launch {
            repo.deleteDaySwap(swap)
            emitMessage("已删除该条调休设置")
        }
    }

    fun deleteDaySwaps(swaps: List<DaySwapEntity>) {
        if (swaps.isEmpty()) return
        viewModelScope.launch {
            repo.deleteDaySwaps(swaps)
            val msg = if (swaps.size > 1) "已删除放假时间段（共 ${swaps.size} 天）" else "已删除该条调休设置"
            emitMessage(msg)
        }
    }

    fun saveSemesterConfig(config: SemesterConfigEntity) {
        viewModelScope.launch {
            repo.saveSemesterConfig(config)
            emitMessage("已更新学期与自动化设置")
        }
    }

    fun saveSectionTimes(times: List<SectionTimeEntity>) {
        viewModelScope.launch {
            repo.saveSectionTimes(times)
            emitMessage("已保存作息时间并重算提醒")
        }
    }

    fun addTask(
        courseId: Long?,
        title: String,
        phase: TaskTriggerPhase,
        isRecurring: Boolean,
        photoPath: String? = null,
        remindBeforeNextClass: Boolean = true,
        customReminderAtMillis: Long? = null,
        targetDateEpochDay: Long? = null
    ) {
        if (title.isBlank()) return
        viewModelScope.launch {
            repo.saveTask(
                CourseTaskEntity(
                    courseId = courseId,
                    title = title.trim(),
                    triggerPhase = phase.name,
                    isRecurring = isRecurring,
                    targetDateEpochDay = targetDateEpochDay,
                    photoPath = photoPath,
                    remindBeforeNextClass = remindBeforeNextClass,
                    customReminderAtMillis = customReminderAtMillis
                )
            )
            val msg = when {
                customReminderAtMillis != null -> "已添加待办并设定定时提醒"
                photoPath != null -> "已保存带照片的作业待办"
                else -> "已添加待办"
            }
            emitMessage(msg)
        }
    }

    fun updateTask(task: CourseTaskEntity) {
        if (task.title.isBlank()) return
        viewModelScope.launch {
            repo.updateTask(task)
            emitMessage("已更新待办与提醒")
        }
    }

    fun toggleTaskCompleted(task: CourseTaskEntity) {
        viewModelScope.launch {
            repo.setTaskCompleted(task.id, !task.completed)
        }
    }

    fun deleteTask(task: CourseTaskEntity) {
        viewModelScope.launch {
            TaskPhotoStore.deletePhoto(container.appContext, task.photoPath)
            repo.deleteTask(task)
        }
    }

    fun deleteCompletedTasks() {
        viewModelScope.launch {
            repo.getAllTasks().filter { it.completed }.forEach {
                TaskPhotoStore.deletePhoto(container.appContext, it.photoPath)
            }
            repo.deleteCompletedTasks()
            emitMessage("已清理已完成待办")
        }
    }

    fun importFromPortalResultJson(resultJson: String, replaceExisting: Boolean) {
        viewModelScope.launch {
            val result = runCatching {
                jsonParser.decodeFromString<ImportResult>(resultJson)
            }.getOrNull()
            if (result == null || (result.courses.isEmpty() && result.unscheduledCourses.isEmpty())) {
                emitMessage("未收到有效课程数据")
                return@launch
            }
            val count = repo.applyImportResult(result, replaceExisting)
            emitMessage("已从教务网站导入 $count 条课程")
        }
    }

    fun importFromJsonOrWakeUp(raw: String, replaceExisting: Boolean) {
        viewModelScope.launch {
            val result = CourseImportParsers.parseScheduleJsonOrWakeUp(raw)
            if (result.courses.isEmpty() && result.unscheduledCourses.isEmpty()) {
                emitMessage(result.warnings.firstOrNull() ?: "未解析出任何课程")
                return@launch
            }
            val count = repo.applyImportResult(result, replaceExisting)
            emitMessage("已导入 $count 条课程")
        }
    }

    fun importFromAiJson(raw: String, replaceExisting: Boolean) {
        viewModelScope.launch {
            val result = CourseImportParsers.parsePortalExtractedJson(raw)
            if (result.courses.isEmpty() && result.unscheduledCourses.isEmpty()) {
                emitMessage(result.warnings.firstOrNull() ?: "未从 AI 返回内容中识别出课程，请检查 JSON 格式")
                return@launch
            }
            val count = repo.applyImportResult(result, replaceExisting)
            emitMessage("已通过 AI 导入 $count 条课程")
        }
    }

    fun importFromIcs(raw: String, replaceExisting: Boolean) {
        viewModelScope.launch {
            val cfg = repo.getSemesterConfig()
            val times = repo.getSectionTimes()
            val result = CourseImportParsers.parseIcs(raw, cfg.startDateEpochDay, times, cfg.totalWeeks)
            if (result.courses.isEmpty()) {
                emitMessage("ICS 文件中未解析出课程事件")
                return@launch
            }
            val count = repo.applyImportResult(result, replaceExisting)
            emitMessage("已从日历导入 $count 条课程安排")
        }
    }

    suspend fun buildExportJson(): String {
        val cfg = repo.getSemesterConfig()
        val times = repo.getSectionTimes()
        val courses = repo.getAllCoursesWithSessions()
        return CourseImportParsers.exportGlintScheduleJson(cfg, times, courses)
    }

    suspend fun buildExportIcs(): String {
        val cfg = repo.getSemesterConfig()
        val times = repo.getSectionTimes()
        val courses = repo.getAllCoursesWithSessions()
        return CourseImportParsers.exportIcs(cfg, times, courses)
    }

    fun testPreClassAutomation(preConfig: PreClassActionConfig, leadMinutes: Int) {
        viewModelScope.launch {
            val notes = container.automationExecutor.executeTestPreClass(preConfig)
            container.notificationHelper.showPreClassNotification(
                courseId = 9001L,
                courseName = "示例 · 高等数学",
                location = "教三-204",
                timeText = "08:00-09:40",
                leadMinutes = leadMinutes,
                config = preConfig,
                summary = ExecutionSummary(
                    notes = notes,
                    checklistItems = listOf("携带高数教材与练习册", "提前打开签到应用")
                ),
                notificationId = 9001
            )
            emitMessage(if (notes.isEmpty()) "已发送课前测试提醒" else "课前测试：${notes.joinToString("、")}")
        }
    }

    fun testPostClassAutomation(postConfig: PostClassActionConfig) {
        viewModelScope.launch {
            val notes = container.automationExecutor.executeTestPostClass(postConfig)
            container.notificationHelper.showPostClassNotification(
                courseId = 9002L,
                courseName = "示例 · 高等数学",
                config = postConfig,
                summary = ExecutionSummary(
                    notes = notes,
                    checklistItems = listOf("整理课堂笔记", "确认课后作业截止时间")
                ),
                notificationId = 9002
            )
            emitMessage(if (notes.isEmpty()) "已发送课后测试通知" else "课后测试：${notes.joinToString("、")}")
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(container) as T
        }
    }
}
