package com.pureschedule.app.ui.settings

import android.Manifest
import android.app.DatePickerDialog
import android.appwidget.AppWidgetManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SwapHoriz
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pureschedule.app.data.db.SemesterConfigEntity
import com.pureschedule.app.data.prefs.AppThemeMode
import com.pureschedule.app.data.prefs.IslandMode
import com.pureschedule.app.data.prefs.ThemePrefs
import com.pureschedule.app.data.prefs.WallpaperType
import com.pureschedule.app.engine.DynamicIslandAdapter
import com.pureschedule.app.engine.NotificationHelper
import com.pureschedule.app.importer.CourseImportParsers
import com.pureschedule.app.ui.automation.SwitchRow
import com.pureschedule.app.ui.schedule.AppUiState
import com.pureschedule.app.ui.schedule.CourseGridCard
import com.pureschedule.app.ui.theme.CourseCardStyle
import com.pureschedule.app.ui.theme.OverlapDisplayMode
import com.pureschedule.app.ui.theme.LocalPureColors
import com.pureschedule.app.ui.theme.PureCard
import com.pureschedule.app.ui.theme.PureColorWheelDialog
import com.pureschedule.app.ui.theme.PureHeaderBar
import com.pureschedule.app.ui.theme.PureSectionTitle
import com.pureschedule.app.ui.theme.PureSegmentedControl
import com.pureschedule.app.ui.theme.PureSelectablePill
import com.pureschedule.app.ui.theme.ThemeCssCodec
import com.pureschedule.app.ui.theme.parseCourseColor
import com.pureschedule.app.widget.TodayWidgetProvider
import com.pureschedule.app.widget.WeekWidgetProvider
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
    val liquidGlass by ThemePrefs.liquidGlass.collectAsState()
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
                        title = "液态玻璃质感",
                        subtitle = "悬浮折射胶囊底栏与通透高光卡片",
                        checked = liquidGlass,
                        onCheckedChange = { ThemePrefs.setLiquidGlass(context, it) }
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
                        Icon(Icons.Rounded.ColorLens, null, tint = colors.accent, modifier = Modifier.size(20.dp))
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
                        Icon(Icons.Rounded.Code, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("类 CSS 样式表 / 预设主题", fontSize = 13.sp)
                    }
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
                            Icon(Icons.Rounded.Image, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("图片壁纸", fontSize = 12.5.sp)
                        }
                        OutlinedButton(
                            onClick = { videoPicker.launch("video/*") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.Videocam, null, modifier = Modifier.size(16.dp))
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

            PureSectionTitle("课程卡片自定义")
            PureCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Live miniature preview
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.canvas)
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy((cardGapDp * 2).dp)
                        ) {
                            CourseGridCard(
                                name = "光电子学",
                                location = if (showLocation) "教七-110" else "",
                                teacher = if (showTeacher) "董福龙" else "",
                                badgeText = null,
                                baseColor = parseCourseColor(palette.getOrElse(0) { "#2563EB" }),
                                style = cardStyle,
                                cornerRadiusDp = cardCornerRadiusDp,
                                opacity = cardOpacity,
                                fontScale = fontScale,
                                showStripe = showCardStripe,
                                modifier = Modifier.weight(1f).height(76.dp)
                            )
                            CourseGridCard(
                                name = "量子力学",
                                location = if (showLocation) "综合楼-208" else "",
                                teacher = if (showTeacher) "李老师" else "",
                                badgeText = "调课",
                                baseColor = parseCourseColor(palette.getOrElse(1) { "#0D9488" }),
                                style = cardStyle,
                                cornerRadiusDp = cardCornerRadiusDp,
                                opacity = cardOpacity,
                                fontScale = fontScale,
                                showStripe = showCardStripe,
                                hasDot = true,
                                modifier = Modifier.weight(1f).height(76.dp)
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
                        Text("卡片圆角：${cardCornerRadiusDp}dp", fontWeight = FontWeight.Medium, fontSize = 13.5.sp, color = colors.textPrimary)
                        Slider(
                            value = cardCornerRadiusDp.toFloat(),
                            onValueChange = { ThemePrefs.setCardCornerRadiusDp(context, it.roundToInt()) },
                            valueRange = 6f..18f,
                            steps = 11
                        )
                    }
                    Column {
                        Text("卡片不透明度：${(cardOpacity * 100).roundToInt()}%", fontWeight = FontWeight.Medium, fontSize = 13.5.sp, color = colors.textPrimary)
                        Slider(
                            value = cardOpacity,
                            onValueChange = { ThemePrefs.setCardOpacity(context, it) },
                            valueRange = 0.25f..1.0f
                        )
                    }
                    Column {
                        Text("卡片字体大小：${(fontScale * 100).roundToInt()}%", fontWeight = FontWeight.Medium, fontSize = 13.5.sp, color = colors.textPrimary)
                        Slider(
                            value = fontScale,
                            onValueChange = { ThemePrefs.setFontScale(context, it) },
                            valueRange = 0.85f..1.25f
                        )
                    }
                    SwitchRow(
                        title = "显示网格分割线",
                        checked = showGridLines,
                        onCheckedChange = { ThemePrefs.setShowGridLines(context, it) }
                    )
                    SwitchRow(
                        title = "显示左侧彩色竖条",
                        checked = showCardStripe,
                        onCheckedChange = { ThemePrefs.setShowCardStripe(context, it) }
                    )
                    SwitchRow(
                        title = "卡片显示上课教室",
                        checked = showLocation,
                        onCheckedChange = { ThemePrefs.setShowLocationOnCard(context, it) }
                    )
                    SwitchRow(
                        title = "卡片显示任课教师",
                        checked = showTeacher,
                        onCheckedChange = { ThemePrefs.setShowTeacherOnCard(context, it) }
                    )
                    SwitchRow(
                        title = "显示非本周课程",
                        subtitle = "以浅灰虚化样式同时展示非本周课程",
                        checked = showNonCurrentWeek,
                        onCheckedChange = { ThemePrefs.setShowNonCurrentWeek(context, it) }
                    )
                }
            }

            PureSectionTitle("桌面小组件")
            PureCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "一键添加到桌面，无需在桌面小部件列表逐层查找",
                        fontSize = 12.sp,
                        color = colors.textSecondary
                    )
                    fun pinWidget(providerClass: Class<*>) {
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
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { pinWidget(TodayWidgetProvider::class.java) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) { Text("添加「今日课表」", fontSize = 12.sp) }
                        OutlinedButton(
                            onClick = { pinWidget(WeekWidgetProvider::class.java) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) { Text("添加「本周课表」", fontSize = 12.sp) }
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
    var cssText by remember { mutableStateOf(ThemeCssCodec.toCss(ThemePrefs.currentStyleSheet())) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("类 CSS 主题样式表", fontWeight = FontWeight.SemiBold) },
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
                    icon = Icons.Rounded.CloudDownload,
                    title = "搜索学校教务导入",
                    subtitle = "选择学校登录教务，一键同步课程与作息",
                    onClick = onOpenPortalImport
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "AI 截图转课表",
                    subtitle = "复制提示词发给任意 AI 识别课表截图，粘贴结果即可导入",
                    onClick = { showAiDialog = true }
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Rounded.FileDownload,
                    title = "导入 WakeUp / JSON 备份",
                    subtitle = "兼容 WakeUp 导出文件与琉课备份文件",
                    onClick = onImportJsonOrWakeUp
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Rounded.CalendarMonth,
                    title = "导入 .ics 日历文件",
                    subtitle = "自动解析课程名称、教室与重复周次",
                    onClick = onImportIcs
                )
            }

            PureSectionTitle("导出备份")
            PureCard {
                SettingsRow(
                    icon = Icons.Rounded.FileUpload,
                    title = "导出 JSON 备份",
                    subtitle = "完整备份常规课、未排时间课与作息时间",
                    onClick = onExportJson
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Rounded.FileUpload,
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
    var rawText by remember { mutableStateOf("") }
    var replaceExisting by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("AI 截图转课表") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "1. 复制提示词，连同课表截图发给 DeepSeek / Gemini / 豆包 / ChatGPT。\n2. 复制 AI 返回的 JSON 粘贴到下方即可导入。",
                    fontSize = 12.sp
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setPrimaryClip(ClipData.newPlainText("ai_prompt", CourseImportParsers.AI_TIMETABLE_PROMPT))
                            Toast.makeText(context, "已复制提示词", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(15.dp))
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
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.ContentPaste, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("粘贴结果", fontSize = 11.5.sp)
                    }
                }
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    modifier = Modifier.fillMaxWidth().height(140.dp),
                    placeholder = { Text("粘贴 AI 返回的 JSON（支持直接含 ```json 代码块）", fontSize = 12.sp) }
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("清空现有课表并覆盖导入", modifier = Modifier.weight(1f), fontSize = 12.5.sp)
                    Switch(checked = replaceExisting, onCheckedChange = { replaceExisting = it })
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
        confirmButton = {
            TextButton(
                enabled = rawText.isNotBlank(),
                onClick = { onConfirmImport(rawText, replaceExisting) }
            ) { Text("解析并导入") }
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
    val context = LocalContext.current
    val colors = LocalPureColors.current
    val cfg = state.semesterConfig
    val startDate = LocalDate.ofEpochDay(cfg.startDateEpochDay)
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
                            .clickable {
                                DatePickerDialog(
                                    context,
                                    { _, y, m, d ->
                                        val picked = LocalDate.of(y, m + 1, d)
                                            .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                                        onSaveSemesterConfig(cfg.copy(startDateEpochDay = picked.toEpochDay()))
                                    },
                                    startDate.year,
                                    startDate.monthValue - 1,
                                    startDate.dayOfMonth
                                ).show()
                            }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("开学日期（第1周周一）", fontWeight = FontWeight.Medium, fontSize = 14.sp, color = colors.textPrimary)
                            Text("当前为第 ${state.currentWeek} 周", fontSize = 11.5.sp, color = colors.textSecondary)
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
                    icon = Icons.Rounded.Schedule,
                    title = "作息时间表",
                    subtitle = "自定义每节课时间，支持冬/夏季作息一键生成",
                    onClick = onOpenSectionTimes
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Rounded.Checklist,
                    title = "批量编辑课程",
                    subtitle = "批量删除、周次顺延 ±1 周、改颜色",
                    onClick = onOpenBatchEdit
                )
                SettingsDivider()
                SettingsRow(
                    icon = Icons.Rounded.SwapHoriz,
                    title = "调课 · 调休 · 考试倒计时",
                    subtitle = "管理节假日停课、补课调休与考试安排",
                    onClick = onOpenExceptions
                )
            }

            PureSectionTitle("数据清理")
            PureCard {
                SettingsRow(
                    icon = Icons.Rounded.DeleteSweep,
                    title = "清空全部课程",
                    subtitle = "一键清除所有已导入或异常课程，重新干净导入",
                    onClick = { showClearConfirm = true }
                )
            }
        }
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
