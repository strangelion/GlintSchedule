package com.glintschedule.app.ui.settings

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glintschedule.app.data.db.SemesterConfigEntity
import com.glintschedule.app.data.prefs.AppThemeMode
import com.glintschedule.app.data.prefs.IslandMode
import com.glintschedule.app.data.prefs.LiquidGlassStyle
import com.glintschedule.app.data.prefs.MotionPreset
import com.glintschedule.app.data.prefs.SystemUiStyle
import com.glintschedule.app.data.prefs.ThemePrefs
import com.glintschedule.app.data.prefs.WallpaperType
import com.glintschedule.app.data.prefs.WindowEffectMode
import com.glintschedule.app.engine.DynamicIslandAdapter
import com.glintschedule.app.engine.NotificationHelper
import com.glintschedule.app.importer.CourseImportParsers
import com.glintschedule.app.ui.automation.SwitchRow
import com.glintschedule.app.ui.schedule.AppUiState
import com.glintschedule.app.ui.schedule.CourseGridCard
import com.glintschedule.app.ui.theme.AdaptiveCenteredColumn
import com.glintschedule.app.ui.theme.CourseCardStyle
import com.glintschedule.app.ui.theme.GlintCalendarDialog
import com.glintschedule.app.ui.theme.GlintIcons
import com.glintschedule.app.ui.theme.OverlapDisplayMode
import com.glintschedule.app.ui.theme.LocalPureColors
import com.glintschedule.app.ui.theme.PureCard
import com.glintschedule.app.ui.theme.PureColorWheelDialog
import com.glintschedule.app.ui.theme.PureHeaderBar
import com.glintschedule.app.ui.theme.PureSectionTitle
import com.glintschedule.app.ui.theme.PureSegmentedControl
import com.glintschedule.app.ui.theme.PureSelectablePill
import com.glintschedule.app.ui.theme.ThemeCssCodec
import com.glintschedule.app.ui.theme.parseCourseColor
import com.glintschedule.app.util.AppShortcutHelper
import com.glintschedule.app.util.WeekMaskUtils
import com.glintschedule.app.widget.AgendaWidgetProvider
import com.glintschedule.app.widget.NextClassWidgetProvider
import com.glintschedule.app.widget.TodayWidgetProvider
import com.glintschedule.app.widget.WeekWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceSettingsScreen(
    onApplyPaletteToCourses: (List<String>) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalPureColors.current
    val scope = rememberCoroutineScope()
    val themeMode by ThemePrefs.mode.collectAsState()
    val systemStyle by ThemePrefs.systemStyle.collectAsState()
    val motionPreset by ThemePrefs.motionPreset.collectAsState()
    val predictiveBack by ThemePrefs.predictiveBack.collectAsState()
    val windowEffect by ThemePrefs.windowEffect.collectAsState()
    val glassStyle by ThemePrefs.liquidGlassStyle.collectAsState()
    val autoHideDock by ThemePrefs.autoHideDock.collectAsState()
    val wallpaperType by ThemePrefs.wallpaperType.collectAsState()
    val wallpaperDimAlpha by ThemePrefs.wallpaperDimAlpha.collectAsState()
    val rowHeightDp by ThemePrefs.rowHeightDp.collectAsState()
    val cardCornerRadiusDp by ThemePrefs.cardCornerRadiusDp.collectAsState()
    val showNonCurrentWeek by ThemePrefs.showNonCurrentWeek.collectAsState()
    val accentHex by ThemePrefs.accentColorHex.collectAsState()
    val cardStyle by ThemePrefs.cardStyle.collectAsState()
    val overlapMode by ThemePrefs.overlapMode.collectAsState()
    val cardOpacity by ThemePrefs.cardOpacity.collectAsState()
    val cardGapDp by ThemePrefs.cardGapDp.collectAsState()
    val fontScale by ThemePrefs.fontScale.collectAsState()
    val showGridLines by ThemePrefs.showGridLines.collectAsState()
    val showCardStripe by ThemePrefs.showCardStripe.collectAsState()
    val showTeacher by ThemePrefs.showTeacherOnCard.collectAsState()
    val showLocation by ThemePrefs.showLocationOnCard.collectAsState()
    val palette by ThemePrefs.customPaletteHexes.collectAsState()
    val showSaturday by ThemePrefs.showSaturday.collectAsState()
    val showSunday by ThemePrefs.showSunday.collectAsState()
    val autoHideEmptyWeekend by ThemePrefs.autoHideEmptyWeekend.collectAsState()
    val showSectionTime by ThemePrefs.showSectionTime.collectAsState()
    val headerFontSizeSp by ThemePrefs.headerFontSizeSp.collectAsState()
    val nonCurrentWeekOpacity by ThemePrefs.nonCurrentWeekOpacity.collectAsState()
    val cardTextCenterH by ThemePrefs.cardTextCenterH.collectAsState()
    val cardTextCenterV by ThemePrefs.cardTextCenterV.collectAsState()
    val showTimeOnCard by ThemePrefs.showTimeOnCard.collectAsState()
    val showLocationAtPrefix by ThemePrefs.showLocationAtPrefix.collectAsState()
    val showNoteOnCard by ThemePrefs.showNoteOnCard.collectAsState()
    val dashedCardBorder by ThemePrefs.dashedCardBorder.collectAsState()
    val cardBorderUseCourseColor by ThemePrefs.cardBorderUseCourseColor.collectAsState()

    var showAccentWheel by remember { mutableStateOf(false) }
    var showCssDialog by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { ThemePrefs.saveWallpaperFromUri(context, uri) }
                Toast.makeText(
                    context,
                    if (ok) "已应用图片壁纸" else "壁纸读取失败，请换一张图片重试",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            Toast.makeText(context, "正在导入视频壁纸...", Toast.LENGTH_SHORT).show()
            scope.launch {
                val ok = withContext(Dispatchers.IO) { ThemePrefs.saveVideoWallpaperFromUri(context, uri) }
                Toast.makeText(
                    context,
                    if (ok) "已应用动态视频壁纸（静音循环）" else "视频导入失败（建议 80MB 以内的 MP4）",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    val heightPresets = listOf(54 to "紧凑", 64 to "标准", 74 to "舒展")
    val heightSelectedIdx = heightPresets.indexOfFirst { it.first == rowHeightDp }.let { if (it >= 0) it else 1 }

    Column(modifier = Modifier.fillMaxSize()) {
        PureHeaderBar(title = "外观与课表视效", subtitle = "主题 · 色彩轮盘 · 视频壁纸 · 卡片样式", onBack = onBack)

        AdaptiveCenteredColumn(maxWidth = 720.dp, modifier = Modifier.weight(1f)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PureSectionTitle("主题与色彩")
            PureCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("界面主题", fontWeight = FontWeight.Medium, fontSize = 14.sp, color = colors.textPrimary)
                    PureSegmentedControl(
                        items = AppThemeMode.entries.map { it.label },
                        selectedIndex = AppThemeMode.entries.indexOf(themeMode),
                        onSelect = { idx -> ThemePrefs.setMode(context, AppThemeMode.entries[idx]) }
                    )
                    SwitchRow(
                        title = "滚动时自动隐藏底栏",
                        subtitle = "下滑浏览时收起底栏释放视野，上滑或轻触底部唤回",
                        checked = autoHideDock,
                        onCheckedChange = { ThemePrefs.setAutoHideDock(context, it) }
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAccentWheel = true }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(GlintIcons.Palette, null, tint = colors.accent, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("全局主题强调色", fontWeight = FontWeight.Medium, fontSize = 14.sp, color = colors.textPrimary)
                            Text(accentHex ?: "默认冰蓝", fontSize = 11.5.sp, color = colors.textSecondary)
                        }
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(colors.accent)
                                .border(1.dp, colors.border, CircleShape)
                        )
                    }
                    OutlinedButton(
                        onClick = { showCssDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(GlintIcons.Code, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("类 CSS 样式表 / 预设主题", fontSize = 13.sp)
                    }
                }
            }

            PureSectionTitle("窗口效果与液态玻璃")
            PureCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column {
                        Text("窗口效果", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.textPrimary)
                        Text("改变窗口、卡片、底栏与弹窗的光学材质，立即生效", fontSize = 11.5.sp, color = colors.textSecondary)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WindowEffectMode.entries.forEach { mode ->
                            WindowEffectPreviewTile(
                                mode = mode,
                                selected = windowEffect == mode,
                                onClick = { ThemePrefs.setWindowEffect(context, mode) }
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = windowEffect == WindowEffectMode.LIQUID_GLASS,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(2.5.dp)
                                        .height(28.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(colors.accent)
                                )
                                Spacer(Modifier.width(9.dp))
                                Column {
                                    Text("液态玻璃风格", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, color = colors.textPrimary)
                                    Text(
                                        "当前：${glassStyle.label} · ${glassStyle.desc}",
                                        fontSize = 11.sp,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LiquidGlassStyle.entries.forEach { style ->
                                    LiquidGlassStylePreviewTile(
                                        style = style,
                                        selected = glassStyle == style,
                                        onClick = { ThemePrefs.setLiquidGlassStyle(context, style) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            PureSectionTitle("系统风格与交互动效")
            PureCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("官方系统风格", fontWeight = FontWeight.Medium, fontSize = 14.sp, color = colors.textPrimary)
                            Text("${systemStyle.label} · ${systemStyle.tag}", fontSize = 11.5.sp, color = colors.textSecondary)
                        }
                        PureSelectablePill(
                            label = "匹配本机",
                            selected = false,
                            onClick = {
                                val m = Build.MANUFACTURER.lowercase()
                                val matched = when {
                                    m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") -> SystemUiStyle.HYPEROS
                                    m.contains("oppo") || m.contains("oneplus") || m.contains("realme") -> SystemUiStyle.COLOROS
                                    m.contains("vivo") || m.contains("iqoo") -> SystemUiStyle.ORIGINOS
                                    m.contains("samsung") -> SystemUiStyle.ONEUI
                                    else -> SystemUiStyle.GLINT
                                }
                                ThemePrefs.setSystemStyle(context, matched)
                                Toast.makeText(context, "已匹配为「${matched.label}」风格", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SystemUiStyle.entries.forEach { style ->
                            PureSelectablePill(
                                label = style.label,
                                selected = systemStyle == style,
                                onClick = { ThemePrefs.setSystemStyle(context, style) }
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("页面切换动画", fontWeight = FontWeight.Medium, fontSize = 14.sp, color = colors.textPrimary)
                        Text(motionPreset.desc, fontSize = 11.5.sp, color = colors.textSecondary)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MotionPreset.entries.forEach { preset ->
                                PureSelectablePill(
                                    label = preset.label,
                                    selected = motionPreset == preset,
                                    onClick = { ThemePrefs.setMotionPreset(context, preset) }
                                )
                            }
                        }
                    }

                    SwitchRow(
                        title = "预判式返回手势",
                        subtitle = "侧滑返回时实时预览上一页并跟随手势缩放（Android 14+）",
                        checked = predictiveBack,
                        onCheckedChange = { ThemePrefs.setPredictiveBack(context, it) }
                    )
                }
            }

            PureSectionTitle("课表背景（图片 / 动态视频）")
            PureCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = when (wallpaperType) {
                            WallpaperType.IMAGE -> "已启用本地图片壁纸（仅保存在设备内）"
                            WallpaperType.VIDEO -> "已启用本地视频壁纸（静音循环，仅前台播放省电）"
                            WallpaperType.NONE -> "当前使用默认素雅背景"
                        },
                        fontSize = 12.5.sp,
                        color = colors.textSecondary
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { imagePicker.launch("image/*") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(GlintIcons.ImageFrame, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("图片壁纸", fontSize = 12.5.sp)
                        }
                        OutlinedButton(
                            onClick = { videoPicker.launch("video/*") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(GlintIcons.VideoFrame, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("视频壁纸", fontSize = 12.5.sp)
                        }
                    }
                    if (wallpaperType != WallpaperType.NONE) {
                        Column {
                            Text(
                                "壁纸遮罩浓度：${(wallpaperDimAlpha * 100).roundToInt()}%",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.textPrimary
                            )
                            Slider(
                                value = wallpaperDimAlpha,
                                onValueChange = { ThemePrefs.setWallpaperDimAlpha(context, it) },
                                valueRange = 0.05f..0.75f
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                ThemePrefs.clearWallpaper(context)
                                Toast.makeText(context, "已恢复默认背景", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) { Text("清除当前壁纸", fontSize = 12.5.sp) }
                    }
                }
            }

            PureSectionTitle("课表整体")
            PureCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwitchRow(
                        title = "显示网格辅助线",
                        subtitle = "清晰划分节次与日期列",
                        checked = showGridLines,
                        onCheckedChange = { ThemePrefs.setShowGridLines(context, it) }
                    )
                    SwitchRow(
                        title = "节数栏显示起止时间",
                        subtitle = "关闭后左侧节次栏更紧凑，留出更多课程宽度",
                        checked = showSectionTime,
                        onCheckedChange = { ThemePrefs.setShowSectionTime(context, it) }
                    )
                    Column {
                        Text("表头文字大小：${headerFontSizeSp}sp", fontWeight = FontWeight.Medium, fontSize = 13.5.sp, color = colors.textPrimary)
                        Slider(
                            value = headerFontSizeSp.toFloat(),
                            onValueChange = { ThemePrefs.setHeaderFontSizeSp(context, it.roundToInt()) },
                            valueRange = 9f..15f,
                            steps = 5
                        )
                    }
                    SwitchRow(
                        title = "显示周六",
                        checked = showSaturday,
                        onCheckedChange = { ThemePrefs.setShowSaturday(context, it) }
                    )
                    SwitchRow(
                        title = "显示周日",
                        checked = showSunday,
                        onCheckedChange = { ThemePrefs.setShowSunday(context, it) }
                    )
                    SwitchRow(
                        title = "周末无课时自动隐藏",
                        subtitle = "当前周六/周日没有课程时自动收起对应列，周一至周五更宽敞",
                        checked = autoHideEmptyWeekend,
                        onCheckedChange = { ThemePrefs.setAutoHideEmptyWeekend(context, it) }
                    )
                    SwitchRow(
                        title = "显示非本周课程",
                        subtitle = "以淡化样式同时展示非本周课程",
                        checked = showNonCurrentWeek,
                        onCheckedChange = { ThemePrefs.setShowNonCurrentWeek(context, it) }
                    )
                    AnimatedVisibility(visible = showNonCurrentWeek) {
                        Column {
                            Text(
                                "非本周课程不透明比：${(nonCurrentWeekOpacity * 100).roundToInt()}%",
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.5.sp,
                                color = colors.textPrimary
                            )
                            Slider(
                                value = nonCurrentWeekOpacity,
                                onValueChange = { ThemePrefs.setNonCurrentWeekOpacity(context, it) },
                                valueRange = 0.15f..0.85f
                            )
                        }
                    }
                }
            }

            PureSectionTitle("课程格子")
            PureCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Live miniature preview reflecting all grid/card options immediately
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.canvas)
                            .padding(10.dp)
                    ) {
                        val previewLoc = if (showLocation) {
                            if (showLocationAtPrefix) "@教七-110" else "教七-110"
                        } else ""
                        val previewLoc2 = if (showLocation) {
                            if (showLocationAtPrefix) "@综合楼-208" else "综合楼-208"
                        } else ""
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy((cardGapDp * 2).dp)
                        ) {
                            CourseGridCard(
                                name = "光电子学",
                                location = previewLoc,
                                teacher = if (showTeacher) "董福龙" else "",
                                timeLabel = if (showTimeOnCard) "08:00-09:40" else "",
                                noteText = if (showNoteOnCard) "带实验报告" else "",
                                badgeText = null,
                                baseColor = parseCourseColor(palette.getOrElse(0) { "#2563EB" }),
                                style = cardStyle,
                                cornerRadiusDp = cardCornerRadiusDp,
                                opacity = cardOpacity,
                                fontScale = fontScale,
                                showStripe = showCardStripe,
                                centerH = cardTextCenterH,
                                centerV = cardTextCenterV,
                                dashedBorder = dashedCardBorder,
                                borderUseCourseColor = cardBorderUseCourseColor,
                                modifier = Modifier.weight(1f).height(86.dp)
                            )
                            CourseGridCard(
                                name = "量子力学",
                                location = previewLoc2,
                                teacher = if (showTeacher) "李老师" else "",
                                timeLabel = if (showTimeOnCard) "10:10-11:50" else "",
                                noteText = if (showNoteOnCard) "随堂测验" else "",
                                badgeText = "调课",
                                baseColor = parseCourseColor(palette.getOrElse(1) { "#0D9488" }),
                                style = cardStyle,
                                cornerRadiusDp = cardCornerRadiusDp,
                                opacity = cardOpacity,
                                fontScale = fontScale,
                                showStripe = showCardStripe,
                                centerH = cardTextCenterH,
                                centerV = cardTextCenterV,
                                dashedBorder = dashedCardBorder,
                                borderUseCourseColor = cardBorderUseCourseColor,
                                hasDot = true,
                                modifier = Modifier.weight(1f).height(86.dp)
                            )
                        }
                    }

                    Text("卡片风格", fontWeight = FontWeight.Medium, fontSize = 14.sp, color = colors.textPrimary)
                    PureSegmentedControl(
                        items = CourseCardStyle.entries.map { it.label },
                        selectedIndex = CourseCardStyle.entries.indexOf(cardStyle),
                        onSelect = { idx -> ThemePrefs.setCardStyle(context, CourseCardStyle.entries[idx]) }
                    )

                    Text("重叠课程显示方式", fontWeight = FontWeight.Medium, fontSize = 14.sp, color = colors.textPrimary)
                    PureSegmentedControl(
                        items = OverlapDisplayMode.entries.map { it.label },
                        selectedIndex = OverlapDisplayMode.entries.indexOf(overlapMode),
                        onSelect = { idx -> ThemePrefs.setOverlapMode(context, OverlapDisplayMode.entries[idx]) }
                    )

                    Text("单节格子高度（${rowHeightDp}dp）", fontWeight = FontWeight.Medium, fontSize = 14.sp, color = colors.textPrimary)
                    PureSegmentedControl(
                        items = heightPresets.map { it.second },
                        selectedIndex = heightSelectedIdx,
                        onSelect = { idx -> ThemePrefs.setRowHeightDp(context, heightPresets[idx].first) }
                    )

                    Column {
                        Text("格子圆角半径：${cardCornerRadiusDp}dp", fontWeight = FontWeight.Medium, fontSize = 13.5.sp, color = colors.textPrimary)
                        Slider(
                            value = cardCornerRadiusDp.toFloat(),
                            onValueChange = { ThemePrefs.setCardCornerRadiusDp(context, it.roundToInt()) },
                            valueRange = 6f..18f,
                            steps = 11
                        )
                    }
                    Column {
                        Text("课程格子不透明度：${(cardOpacity * 100).roundToInt()}%", fontWeight = FontWeight.Medium, fontSize = 13.5.sp, color = colors.textPrimary)
                        Slider(
                            value = cardOpacity,
                            onValueChange = { ThemePrefs.setCardOpacity(context, it) },
                            valueRange = 0.25f..1.0f
                        )
                    }
                    Column {
                        Text("课程显示文字大小：${(fontScale * 100).roundToInt()}%", fontWeight = FontWeight.Medium, fontSize = 13.5.sp, color = colors.textPrimary)
                        Slider(
                            value = fontScale,
                            onValueChange = { ThemePrefs.setFontScale(context, it) },
                            valueRange = 0.85f..1.25f
                        )
                    }
                    SwitchRow(
                        title = "边框使用课程颜色",
                        subtitle = "关闭后使用柔和中性细边框",
                        checked = cardBorderUseCourseColor,
                        onCheckedChange = { ThemePrefs.setCardBorderUseCourseColor(context, it) }
                    )
                    SwitchRow(
                        title = "格子使用虚线边框",
                        checked = dashedCardBorder,
                        onCheckedChange = { ThemePrefs.setDashedCardBorder(context, it) }
                    )
                    SwitchRow(
                        title = "显示左侧彩色竖条",
                        checked = showCardStripe,
                        onCheckedChange = { ThemePrefs.setShowCardStripe(context, it) }
                    )
                    SwitchRow(
                        title = "格子文字水平居中",
                        checked = cardTextCenterH,
                        onCheckedChange = { ThemePrefs.setCardTextCenterH(context, it) }
                    )
                    SwitchRow(
                        title = "格子文字竖直居中",
                        checked = cardTextCenterV,
                        onCheckedChange = { ThemePrefs.setCardTextCenterV(context, it) }
                    )
                    SwitchRow(
                        title = "在格子内显示上课时间",
                        checked = showTimeOnCard,
                        onCheckedChange = { ThemePrefs.setShowTimeOnCard(context, it) }
                    )
                    SwitchRow(
                        title = "在格子内显示上课地点",
                        checked = showLocation,
                        onCheckedChange = { ThemePrefs.setShowLocationOnCard(context, it) }
                    )
                    if (showLocation) {
                        SwitchRow(
                            title = "上课地点前显示 @",
                            checked = showLocationAtPrefix,
                            onCheckedChange = { ThemePrefs.setShowLocationAtPrefix(context, it) }
                        )
                    }
                    SwitchRow(
                        title = "在格子内显示授课老师",
                        checked = showTeacher,
                        onCheckedChange = { ThemePrefs.setShowTeacherOnCard(context, it) }
                    )
                    SwitchRow(
                        title = "在格子内显示备注",
                        checked = showNoteOnCard,
                        onCheckedChange = { ThemePrefs.setShowNoteOnCard(context, it) }
                    )
                }
            }

            PureSectionTitle("桌面小组件")
            PureCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    WidgetShowcaseGallery(
                        onPin = { providerClass ->
                            val mgr = AppWidgetManager.getInstance(context)
                            if (mgr.isRequestPinAppWidgetSupported) {
                                val requested = mgr.requestPinAppWidget(ComponentName(context, providerClass), null, null)
                                if (!requested) {
                                    Toast.makeText(context, "请在桌面 → 安卓小部件中手动添加", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                Toast.makeText(context, "当前桌面不支持一键添加，请在桌面 → 安卓小部件中手动添加", Toast.LENGTH_LONG).show()
                            }
                        }
                    )
                }
            }
        }
        }
    }

    if (showAccentWheel) {
        PureColorWheelDialog(
            title = "选择全局主题强调色",
            initialHex = accentHex ?: "#1D63ED",
            quickSwatches = palette,
            onDismiss = { showAccentWheel = false },
            onResetDefault = {
                ThemePrefs.setAccentColorHex(context, null)
                Toast.makeText(context, "已恢复默认主题色", Toast.LENGTH_SHORT).show()
            },
            onConfirm = { hex -> ThemePrefs.setAccentColorHex(context, hex) }
        )
    }

    if (showCssDialog) {
        CssThemeEditorDialog(
            onDismiss = { showCssDialog = false },
            onApplyPaletteToCourses = onApplyPaletteToCourses
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CssThemeEditorDialog(
    onDismiss: () -> Unit,
    onApplyPaletteToCourses: (List<String>) -> Unit
) {
    val context = LocalContext.current
    val clipboard = remember { context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager }
    val colors = LocalPureColors.current
    var cssText by remember { mutableStateOf(ThemeCssCodec.toCss(ThemePrefs.currentStyleSheet())) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        shape = RoundedCornerShape(24.dp),
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = { Text("类 CSS 主题样式表", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("点击预设一键填充，或直接编辑 CSS 变量分享/导入：", fontSize = 11.5.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ThemeCssCodec.PRESETS.forEach { preset ->
                        PureSelectablePill(
                            label = preset.name,
                            selected = false,
                            onClick = { cssText = ThemeCssCodec.toCss(preset.sheet) }
                        )
                    }
                }
                OutlinedTextField(
                    value = cssText,
                    onValueChange = { cssText = it },
                    modifier = Modifier.fillMaxWidth().height(210.dp),
                    shape = RoundedCornerShape(12.dp),
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp)
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setPrimaryClip(ClipData.newPlainText("glint_theme_css", cssText))
                            Toast.makeText(context, "已复制 CSS 样式", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(9.dp)
                    ) { Text("复制", fontSize = 11.5.sp) }
                    OutlinedButton(
                        onClick = {
                            val pasted = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            if (pasted.isNotBlank()) cssText = pasted
                            else Toast.makeText(context, "剪贴板为空", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(9.dp)
                    ) { Text("粘贴", fontSize = 11.5.sp) }
                    OutlinedButton(
                        onClick = {
                            ThemePrefs.resetStyleDefaults(context)
                            cssText = ThemeCssCodec.toCss(ThemePrefs.currentStyleSheet())
                            Toast.makeText(context, "已恢复默认样式", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(9.dp)
                    ) { Text("重置", fontSize = 11.5.sp) }
                }
                OutlinedButton(
                    onClick = {
                        val parsed = ThemeCssCodec.parseCss(cssText, ThemePrefs.currentStyleSheet())
                        ThemePrefs.applyStyleSheet(context, parsed.sheet)
                        onApplyPaletteToCourses(parsed.sheet.paletteHexes)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(9.dp)
                ) { Text("应用并同步色板到全部课程", fontSize = 12.sp) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
        confirmButton = {
            TextButton(onClick = {
                val parsed = ThemeCssCodec.parseCss(cssText, ThemePrefs.currentStyleSheet())
                if (parsed.appliedCount == 0) {
                    Toast.makeText(context, parsed.warnings.firstOrNull() ?: "未识别到有效样式属性", Toast.LENGTH_LONG).show()
                } else {
                    ThemePrefs.applyStyleSheet(context, parsed.sheet)
                    val warnSuffix = if (parsed.warnings.isNotEmpty()) "（忽略 ${parsed.warnings.size} 项无效行）" else ""
                    Toast.makeText(context, "已应用 ${parsed.appliedCount} 项样式$warnSuffix", Toast.LENGTH_SHORT).show()
                    onDismiss()
                }
            }) { Text("应用样式表", fontWeight = FontWeight.Bold) }
        }
    )
}

@Composable
fun IslandReminderSettingsScreen(
    state: AppUiState,
    onSaveSemesterConfig: (SemesterConfigEntity) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalPureColors.current
    val islandMode by ThemePrefs.islandMode.collectAsState()
    val cfg = state.semesterConfig

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val res = NotificationHelper(context).showTestIslandNotification()
            Toast.makeText(context, res.statusHint, Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(context, "通知权限被拒绝，无法展示灵动岛或提醒", Toast.LENGTH_LONG).show()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PureHeaderBar(title = "灵动岛与通知提醒", subtitle = "多品牌实时活动 · 通知栏倒计时", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PureSectionTitle("灵动岛适配")
            PureCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val promotedOk = DynamicIslandAdapter.canPostPromotedNotifications(context)
                    val focusOk = DynamicIslandAdapter.checkHyperOsFocusPermission(context)
                    val statusLine = buildString {
                        append("识别设备：${DynamicIslandAdapter.detectBrand().label}")
                        if (Build.VERSION.SDK_INT >= 36) append(if (promotedOk) " · 实况权限已开" else " · 实况权限未开")
                        if (focusOk != null) append(if (focusOk) " · 焦点白名单已授" else " · 焦点白名单未授")
                    }
                    Text(statusLine, fontSize = 12.sp, color = colors.textSecondary)
                    PureSegmentedControl(
                        items = IslandMode.entries.map { it.label },
                        selectedIndex = IslandMode.entries.indexOf(islandMode),
                        onSelect = { idx -> ThemePrefs.setIslandMode(context, IslandMode.entries[idx]) }
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { DynamicIslandAdapter.openPromotedNotificationSettings(context) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) { Text("实况/通知权限", fontSize = 12.sp) }
                        OutlinedButton(
                            onClick = {
                                val res = NotificationHelper(context).showTestIslandNotification()
                                if (res.missingNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    Toast.makeText(context, res.statusHint, Toast.LENGTH_LONG).show()
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) { Text("测试灵动岛", fontSize = 12.sp) }
                    }
                }
            }

            PureSectionTitle("通知栏倒计时")
            PureCard {
                Column(modifier = Modifier.padding(14.dp)) {
                    SwitchRow(
                        title = "通知栏实时课程倒计时",
                        subtitle = "在通知栏静默显示当前或下节课程倒计时与教室",
                        checked = cfg.showOngoingNotification,
                        onCheckedChange = { onSaveSemesterConfig(cfg.copy(showOngoingNotification = it)) }
                    )
                }
            }
        }
    }
}

@Composable
fun ImportBackupSettingsScreen(
    onOpenPortalImport: () -> Unit,
    onOpenAiAssistant: () -> Unit,
    onImportAiJson: (String, Boolean) -> Unit,
    onImportJsonOrWakeUp: () -> Unit,
    onImportIcs: () -> Unit,
    onExportJson: () -> Unit,
    onExportIcs: () -> Unit,
    onBack: () -> Unit
) {
    var showAiDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        PureHeaderBar(title = "课表导入与备份", subtitle = "教务导入 · AI 识图 · WakeUp · 日历", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PureSectionTitle("快捷导入")
            PureCard {
                SettingsRow(
                    icon = GlintIcons.Import,
                    title = "搜索学校教务导入",
                    subtitle = "选择学校登录教务，一键同步课程与作息",
                    onClick = onOpenPortalImport
                )
                SettingsDivider()
                SettingsRow(
                    icon = GlintIcons.Sparkles,
                    title = "内置 AI 助手（发截图直接录入）",
                    subtitle = "支持 o/ 与 a/ 多模态 API，识别后自动写入课表与考试",
                    onClick = onOpenAiAssistant
                )
                SettingsDivider()
                SettingsRow(
                    icon = GlintIcons.Automation,
                    title = "AI 截图转课表（免 Key 复制提示词）",
                    subtitle = "复制提示词发给任意 AI 识别课表截图，粘贴结果即可导入",
                    onClick = { showAiDialog = true }
                )
                SettingsDivider()
                SettingsRow(
                    icon = GlintIcons.BoxArchive,
                    title = "导入 WakeUp / JSON 备份",
                    subtitle = "兼容 WakeUp 导出文件与琉课备份文件",
                    onClick = onImportJsonOrWakeUp
                )
                SettingsDivider()
                SettingsRow(
                    icon = GlintIcons.Calendar,
                    title = "导入 .ics 日历文件",
                    subtitle = "自动解析课程名称、教室与重复周次",
                    onClick = onImportIcs
                )
            }

            PureSectionTitle("导出备份")
            PureCard {
                SettingsRow(
                    icon = GlintIcons.ExternalLink,
                    title = "导出 JSON 备份",
                    subtitle = "完整备份常规课、未排时间课与作息时间",
                    onClick = onExportJson
                )
                SettingsDivider()
                SettingsRow(
                    icon = GlintIcons.ExternalLink,
                    title = "导出 .ics 日历",
                    subtitle = "可导入系统日历、Google 日历或 Outlook",
                    onClick = onExportIcs
                )
            }
        }
    }

    if (showAiDialog) {
        AiImportDialog(
            onDismiss = { showAiDialog = false },
            onConfirmImport = { raw, replace ->
                showAiDialog = false
                onImportAiJson(raw, replace)
            }
        )
    }
}

@Composable
private fun AiImportDialog(
    onDismiss: () -> Unit,
    onConfirmImport: (String, Boolean) -> Unit
) {
    val context = LocalContext.current
    val clipboard = remember { context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager }
    val colors = LocalPureColors.current
    var rawText by remember { mutableStateOf("") }
    var replaceExisting by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.card,
        shape = RoundedCornerShape(24.dp),
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = { Text("AI 截图转课表", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "1. 复制提示词，连同课表截图发给 DeepSeek / Gemini / 豆包 / ChatGPT。\n2. 复制 AI 返回的 JSON 粘贴到下方即可导入。",
                    fontSize = 12.sp,
                    color = colors.textSecondary,
                    lineHeight = 17.sp
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setPrimaryClip(ClipData.newPlainText("ai_prompt", CourseImportParsers.AI_TIMETABLE_PROMPT))
                            Toast.makeText(context, "已复制提示词", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border)
                    ) {
                        Icon(GlintIcons.Copy, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("复制提示词", fontSize = 11.5.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            val pasted = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            if (pasted.isNotBlank()) rawText = pasted
                            else Toast.makeText(context, "剪贴板为空", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border)
                    ) {
                        Icon(GlintIcons.BoxArchive, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("粘贴结果", fontSize = 11.5.sp)
                    }
                }
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    modifier = Modifier.fillMaxWidth().height(140.dp),
                    shape = RoundedCornerShape(12.dp),
                    placeholder = { Text("粘贴 AI 返回的 JSON（支持直接含 ```json 代码块）", fontSize = 12.sp, color = colors.textMuted) }
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("清空现有课表并覆盖导入", modifier = Modifier.weight(1f), fontSize = 12.5.sp, color = colors.textPrimary)
                    Switch(checked = replaceExisting, onCheckedChange = { replaceExisting = it })
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = colors.textSecondary) }
        },
        confirmButton = {
            val enabled = rawText.isNotBlank()
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (enabled) colors.accent else colors.cardSubtle)
                    .clickable(enabled = enabled) { onConfirmImport(rawText, replaceExisting) }
                    .padding(horizontal = 18.dp, vertical = 9.dp)
            ) {
                Text(
                    "解析并导入",
                    color = if (enabled) Color.White else colors.textMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    )
}

@Composable
fun SemesterManageSettingsScreen(
    state: AppUiState,
    onSaveSemesterConfig: (SemesterConfigEntity) -> Unit,
    onOpenSectionTimes: () -> Unit,
    onOpenBatchEdit: () -> Unit,
    onOpenExceptions: () -> Unit,
    onClearAllCourses: () -> Unit,
    onBack: () -> Unit
) {
    val colors = LocalPureColors.current
    val cfg = state.semesterConfig
    val startDate = LocalDate.ofEpochDay(cfg.startDateEpochDay)
    var showStartDatePicker by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        PureHeaderBar(title = "学期与排课管理", subtitle = "开学日 · 作息 · 调课 · 批量与清理", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PureSectionTitle("学期设置")
            PureCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showStartDatePicker = true }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("开学日期（第1周周一）", fontWeight = FontWeight.Medium, fontSize = 14.sp, color = colors.textPrimary)
                            Text(
                                text = "当前：${WeekMaskUtils.formatSemesterStatus(cfg.startDateEpochDay, cfg.totalWeeks)}",
                                fontSize = 11.5.sp,
                                color = colors.textSecondary
                            )
                        }
                        Text("$startDate", color = colors.accent, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                    Column {
                        Text("学期总周数：${cfg.totalWeeks} 周", fontWeight = FontWeight.Medium, fontSize = 14.sp, color = colors.textPrimary)
                        Slider(
                            value = cfg.totalWeeks.toFloat(),
                            onValueChange = { onSaveSemesterConfig(cfg.copy(totalWeeks = it.roundToInt())) },
                            valueRange = 10f..30f,
                            steps = 19
                        )
                    }
                    SwitchRow(
                        title = "显示周六与周日",
                        checked = cfg.showWeekends,
                        onCheckedChange = { onSaveSemesterConfig(cfg.copy(showWeekends = it)) }
                    )
                }
            }

            PureSectionTitle("排课工具")
            PureCard {
                SettingsRow(
                    icon = GlintIcons.Clock,
                    title = "作息时间表",
                    subtitle = "自定义每节课时间，支持冬/夏季作息一键生成",
                    onClick = onOpenSectionTimes
                )
                SettingsDivider()
                SettingsRow(
                    icon = GlintIcons.Tasks,
                    title = "批量编辑课程",
                    subtitle = "批量删除、周次顺延 ±1 周、改颜色",
                    onClick = onOpenBatchEdit
                )
                SettingsDivider()
                SettingsRow(
                    icon = GlintIcons.Swap,
                    title = "调课 · 调休 · 考试倒计时",
                    subtitle = "管理节假日停课、补课调休与考试安排",
                    onClick = onOpenExceptions
                )
            }

            PureSectionTitle("数据清理")
            PureCard {
                SettingsRow(
                    icon = GlintIcons.Sweep,
                    title = "清空全部课程",
                    subtitle = "一键清除所有已导入或异常课程，重新干净导入",
                    onClick = { showClearConfirm = true }
                )
            }
        }
    }

    if (showStartDatePicker) {
        GlintCalendarDialog(
            initialDate = startDate,
            title = "选择开学日期",
            subtitle = "将自动对齐到当周周一",
            onDismiss = { showStartDatePicker = false },
            onConfirm = { picked ->
                val monday = picked.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                onSaveSemesterConfig(cfg.copy(startDateEpochDay = monday.toEpochDay()))
                showStartDatePicker = false
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("确认清空全部课程？") },
            text = { Text("此操作会删除本地所有常规与未排时间课程（不影响作息时间、学期配置与自动化偏好）。清空后可重新导入。") },
            dismissButton = { TextButton(onClick = { showClearConfirm = false }) { Text("取消") } },
        confirmButton = {
            TextButton(onClick = {
                showClearConfirm = false
                onClearAllCourses()
            }) { Text("确认清空", color = colors.danger) }
        }
        )
    }
}

@Composable
private fun WidgetShowcaseGallery(
    onPin: (Class<*>) -> Unit
) {
    val context = LocalContext.current
    val colors = LocalPureColors.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var permTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val shortcutGranted = remember(permTick) {
        AppShortcutHelper.isDesktopShortcutPermissionGranted(context)
    }
    val hideFinished by ThemePrefs.widgetHideFinished.collectAsState()
    val autoTomorrow by ThemePrefs.widgetAutoTomorrow.collectAsState()
    var pendingPinClass by remember { mutableStateOf<Class<*>?>(null) }

    val items = remember {
        listOf(
            Triple("今日课程", "2×2 小号方卡 · 点击打开琉课", NextClassWidgetProvider::class.java),
            Triple("日视图", "4×2 中号列表 · 可拖拽缩放", TodayWidgetProvider::class.java),
            Triple("一周课程", "4×2 宽版总览 · 高亮今天", WeekWidgetProvider::class.java),
            Triple("近日课程", "4×4 大号卡片 · 今日与明日", AgendaWidgetProvider::class.java)
        )
    }
    var selectedIdx by remember { mutableIntStateOf(0) }
    val selected = items[selectedIdx]

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 4 style selector tabs
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            items.forEachIndexed { idx, (label, _, _) ->
                val isSel = idx == selectedIdx
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { selectedIdx = idx }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = label,
                        fontSize = 12.5.sp,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSel) colors.textPrimary else colors.textMuted
                    )
                    Spacer(Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .width(if (isSel) 18.dp else 0.dp)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(colors.accent)
                    )
                }
            }
        }

        // Live card preview stage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.canvas)
                .padding(vertical = 18.dp, horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            when (selectedIdx) {
                0 -> WidgetPreviewNextCard()
                1 -> WidgetPreviewTodayCard()
                2 -> WidgetPreviewWeekCard()
                else -> WidgetPreviewAgendaCard()
            }
        }

        // Dot indicator row
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            items.indices.forEach { idx ->
                val isSel = idx == selectedIdx
                Box(
                    modifier = Modifier
                        .height(6.dp)
                        .width(if (isSel) 16.dp else 6.dp)
                        .clip(CircleShape)
                        .background(if (isSel) colors.accent else colors.textMuted.copy(alpha = 0.3f))
                        .clickable { selectedIdx = idx }
                )
            }
        }

        Text(selected.second, fontSize = 11.5.sp, color = colors.textSecondary)

        Button(
            onClick = {
                if (shortcutGranted == false) {
                    pendingPinClass = selected.third
                } else {
                    onPin(selected.third)
                }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(GlintIcons.Widget, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("一键添加「${selected.first}」到桌面", fontSize = 13.sp)
        }

        if (shortcutGranted == false) {
            OutlinedButton(
                onClick = { AppShortcutHelper.openDesktopShortcutPermissionSettings(context) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, colors.warning.copy(alpha = 0.55f))
            ) {
                Icon(GlintIcons.WarningTriangle, null, tint = colors.warning, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("开启「桌面快捷方式」权限", fontSize = 12.sp, color = colors.warning)
            }
        }

        SwitchRow(
            title = "自动隐藏已结束课程",
            subtitle = "下课后从 4×2 / 4×4 列表中隐藏，仅留进行中与待上课程",
            checked = hideFinished,
            onCheckedChange = { ThemePrefs.setWidgetHideFinished(context, it) }
        )
        SwitchRow(
            title = "今日结课后自动显示明日课程",
            subtitle = "今日无课或最后一节下课后，2×2 与 4×2 自动切为明日课表",
            checked = autoTomorrow,
            onCheckedChange = { ThemePrefs.setWidgetAutoTomorrow(context, it) }
        )

        Text(
            "也可长按桌面空白处 → 添加小组件 → 安卓小部件 → 搜索「琉课」添加，支持自由拖拽调整大小。",
            fontSize = 11.sp,
            color = colors.textMuted,
            lineHeight = 15.sp
        )
    }

    pendingPinClass?.let { targetClass ->
        AlertDialog(
            onDismissRequest = { pendingPinClass = null },
            containerColor = colors.card,
            shape = RoundedCornerShape(24.dp),
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text("需要「桌面快捷方式」权限", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "当前系统限制了「桌面快捷方式」权限，可能导致一键添加小组件无弹窗。请前往权限管理开启「桌面快捷方式」后重试，或直接长按桌面手动添加。",
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp
                )
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingPinClass = null
                    onPin(targetClass)
                }) { Text("仍然尝试添加", color = colors.textSecondary) }
            },
            confirmButton = {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.accent)
                        .clickable {
                            pendingPinClass = null
                            AppShortcutHelper.openDesktopShortcutPermissionSettings(context)
                        }
                        .padding(horizontal = 18.dp, vertical = 9.dp)
                ) {
                    Text("去开启权限", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

@Composable
private fun WidgetPreviewNextCard() {
    val colors = LocalPureColors.current
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .width(152.dp)
            .clip(shape)
            .background(Color.White)
            .border(1.dp, Color(0xFFDDE5EC), shape)
            .padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("12.29", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1A2630))
            Spacer(Modifier.width(5.dp))
            Text("周二", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = colors.accent)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(3.5.dp).height(46.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFE85A2B)))
            Spacer(Modifier.width(9.dp))
            Column {
                Text("光电子学", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1A2630))
                Text("教七-110", fontSize = 10.5.sp, color = Color(0xFF546A7B))
                Text("10:10 - 12:00", fontSize = 10.sp, color = Color(0xFF7A8D9E))
            }
        }
        Text("今日共 4 门 ›", fontSize = 10.5.sp, color = Color(0xFF546A7B), modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
private fun WidgetPreviewTodayCard() {
    val colors = LocalPureColors.current
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White)
            .border(1.dp, Color(0xFFDDE5EC), shape)
            .padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("今日课表", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1A2630))
            Text("第18周 · 12月29日", fontSize = 10.5.sp, color = Color(0xFF546A7B))
        }
        listOf(
            Triple("光电子学", "08:20-10:00 · 教七-110", Color(0xFF2563EB)),
            Triple("高等数学", "10:15-11:55 · 教三-204", Color(0xFF0EA5E9))
        ).forEach { (name, meta, bar) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFFF3F6FA))
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.width(3.dp).height(24.dp).clip(RoundedCornerShape(2.dp)).background(bar))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1A2630))
                    Text(meta, fontSize = 9.5.sp, color = Color(0xFF546A7B))
                }
                Text("待上课", fontSize = 9.5.sp, color = colors.accent, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun WidgetPreviewWeekCard() {
    val colors = LocalPureColors.current
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White)
            .border(1.dp, Color(0xFFDDE5EC), shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("第18周 · 琉课", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1A2630))
            Text("共 14 节", fontSize = 10.sp, color = Color(0xFF546A7B))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("一", "二•", "三", "四", "五", "六", "日").forEachIndexed { idx, label ->
                val isToday = idx == 1
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(60.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isToday) colors.accentSoft else Color(0xFFF3F6FA))
                        .padding(vertical = 5.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (isToday) colors.accent else Color(0xFF1A2630))
                    Spacer(Modifier.height(4.dp))
                    if (idx < 5) {
                        Box(Modifier.fillMaxWidth(0.8f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(colors.accent.copy(alpha = if (isToday) 0.7f else 0.35f)))
                        Spacer(Modifier.height(3.dp))
                        if (idx % 2 == 0) {
                            Box(Modifier.fillMaxWidth(0.8f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF0EA5E9).copy(alpha = 0.4f)))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetPreviewAgendaCard() {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White)
            .border(1.dp, Color(0xFFDDE5EC), shape)
            .padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("今日课程", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1A2630))
            Text("第18周 · 12月29日", fontSize = 10.5.sp, color = Color(0xFF546A7B))
        }
        listOf("光电子学 · 08:20", "高等数学 · 10:15", "数字电路 · 14:00").forEachIndexed { idx, txt ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFF3F6FA))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .width(3.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(listOf(Color(0xFF2563EB), Color(0xFF0EA5E9), Color(0xFFF59E0B))[idx])
                )
                Spacer(Modifier.width(7.dp))
                Text(txt, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, color = Color(0xFF1A2630))
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFE2E8F0)))
        Text("明日预告 · 2 门课", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1A2630))
        Text("08:20  大学英语  教五-301\n14:00  数据结构  实验楼-208", fontSize = 10.sp, color = Color(0xFF546A7B), lineHeight = 14.sp)
    }
}

@Composable
private fun WindowEffectPreviewTile(
    mode: WindowEffectMode,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalPureColors.current
    val outerShape = RoundedCornerShape(14.dp)
    val backdropBrush = androidx.compose.ui.graphics.Brush.linearGradient(
        listOf(Color(0xFF0F172A), Color(0xFF312E81), Color(0xFF7C3AED), Color(0xFFEA580C))
    )
    Column(
        modifier = Modifier
            .width(86.dp)
            .clip(outerShape)
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(outerShape)
                .background(backdropBrush)
                .border(
                    width = if (selected) 2.dp else 0.8.dp,
                    color = if (selected) colors.accent else colors.border,
                    shape = outerShape
                )
        ) {
            val windowFill = when (mode) {
                WindowEffectMode.NONE -> Color(0xFF1F242D)
                WindowEffectMode.ACRYLIC -> Color(0xFF282E3B).copy(alpha = 0.62f)
                WindowEffectMode.MICA -> Color(0xFF232533).copy(alpha = 0.86f)
                WindowEffectMode.MICA_ALT -> Color(0xFF361F42).copy(alpha = 0.74f)
                WindowEffectMode.LIQUID_GLASS -> Color.White.copy(alpha = 0.16f)
            }
            val windowRim = when (mode) {
                WindowEffectMode.LIQUID_GLASS -> androidx.compose.ui.graphics.Brush.linearGradient(
                    listOf(Color(0xFF38BDF8), Color(0xFFE879F9), Color(0xFFFBBF24))
                )
                else -> androidx.compose.ui.graphics.Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0.35f), Color.White.copy(alpha = 0.12f))
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(7.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(windowFill)
                    .border(if (mode == WindowEffectMode.LIQUID_GLASS) 1.2.dp else 0.6.dp, windowRim, RoundedCornerShape(8.dp))
                    .padding(5.dp)
            ) {
                Box(
                    Modifier
                        .width(20.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.6f))
                )
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .width(22.dp)
                        .height(22.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.White.copy(alpha = if (mode == WindowEffectMode.LIQUID_GLASS) 0.18f else 0.12f))
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(3.dp)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(colors.accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(GlintIcons.Check, null, tint = Color.White, modifier = Modifier.size(10.dp))
                }
            }
        }
        Text(
            text = mode.label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) colors.accent else colors.textSecondary
        )
    }
}

@Composable
private fun LiquidGlassStylePreviewTile(
    style: LiquidGlassStyle,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalPureColors.current
    val outerShape = RoundedCornerShape(14.dp)
    val backdropBrush = androidx.compose.ui.graphics.Brush.linearGradient(
        listOf(Color(0xFF0C1222), Color(0xFF9D174D), Color(0xFFF59E0B), Color(0xFF4F46E5))
    )
    val capsuleFill = when (style) {
        LiquidGlassStyle.CLEAR_DROPLET -> androidx.compose.ui.graphics.Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.22f), Color(0xFF38BDF8).copy(alpha = 0.12f), Color(0xFFEC4899).copy(alpha = 0.16f))
        )
        LiquidGlassStyle.STANDARD_LIQUID -> androidx.compose.ui.graphics.Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.34f), Color(0xFFA855F7).copy(alpha = 0.26f), Color(0xFFFB923C).copy(alpha = 0.28f))
        )
        LiquidGlassStyle.FROSTED_JELLY -> androidx.compose.ui.graphics.Brush.linearGradient(
            listOf(Color(0xFF94A3B8).copy(alpha = 0.62f), Color(0xFF64748B).copy(alpha = 0.56f))
        )
        LiquidGlassStyle.PRISM_RAINBOW -> androidx.compose.ui.graphics.Brush.linearGradient(
            listOf(Color(0xFFFACC15).copy(alpha = 0.38f), Color(0xFFEC4899).copy(alpha = 0.36f), Color(0xFF38BDF8).copy(alpha = 0.36f))
        )
    }
    val capsuleRim = when (style) {
        LiquidGlassStyle.PRISM_RAINBOW -> androidx.compose.ui.graphics.Brush.linearGradient(
            listOf(Color(0xFFFDE047), Color(0xFFF472B6), Color(0xFF38BDF8))
        )
        LiquidGlassStyle.CLEAR_DROPLET -> androidx.compose.ui.graphics.Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.92f), Color(0xFF7DD3FC).copy(alpha = 0.72f))
        )
        LiquidGlassStyle.FROSTED_JELLY -> androidx.compose.ui.graphics.Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.18f))
        )
        LiquidGlassStyle.STANDARD_LIQUID -> androidx.compose.ui.graphics.Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.72f), Color(0xFFFDBA74).copy(alpha = 0.52f))
        )
    }

    Column(
        modifier = Modifier
            .width(92.dp)
            .clip(outerShape)
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(outerShape)
                .background(backdropBrush)
                .border(
                    width = if (selected) 2.dp else 0.8.dp,
                    color = if (selected) colors.accent else colors.border,
                    shape = outerShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(64.dp)
                    .height(26.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(capsuleFill)
                    .border(if (style == LiquidGlassStyle.PRISM_RAINBOW) 1.4.dp else 1.dp, capsuleRim, RoundedCornerShape(13.dp))
            )
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(3.dp)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(colors.accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(GlintIcons.Check, null, tint = Color.White, modifier = Modifier.size(10.dp))
                }
            }
        }
        Text(
            text = style.label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) colors.accent else colors.textSecondary
        )
    }
}
