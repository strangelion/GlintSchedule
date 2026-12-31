package com.glintschedule.app.data.prefs

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.glintschedule.app.ui.theme.CourseCardStyle
import com.glintschedule.app.ui.theme.OverlapDisplayMode
import com.glintschedule.app.ui.theme.ThemeCssCodec
import com.glintschedule.app.ui.theme.ThemeStyleSheet
import com.glintschedule.app.widget.WidgetUpdater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream

enum class AppThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("极简瓷白"),
    DARK("曜石暗黑")
}

enum class IslandMode(val label: String) {
    AUTO("自动适配"),
    STANDARD("仅标准"),
    FORCE_ALL("全厂商注入")
}

enum class WallpaperType {
    NONE,
    IMAGE,
    VIDEO
}

enum class SystemUiStyle(val label: String, val tag: String) {
    GLINT("琉课默认", "极简瓷白"),
    HYPEROS("小米 HyperOS", "圆润通透"),
    COLOROS("OPPO ColorOS", "水生灵动"),
    ORIGINOS("vivo OriginOS", "原子几何"),
    ONEUI("三星 OneUI", "大圆角极简"),
    IOS("Apple iOS", "分组毛玻璃")
}

enum class MotionPreset(val label: String, val desc: String) {
    SPRING_FLUID("灵动弹簧", "物理阻尼推入与微缩放"),
    COLOROS_AQUA("水生柔和", "丝滑缓动平推与淡入"),
    SCALE_FADE("缩放景深", "聚焦缩放转场"),
    SHARED_AXIS("横向平移", "干净的左右滑动切换"),
    SNAPPY("极速利落", "短时长快速响应"),
    REDUCED("简约无动效", "关闭过渡动画更省电")
}

enum class WindowEffectMode(val label: String) {
    NONE("无"),
    ACRYLIC("亚克力"),
    MICA("Mica"),
    MICA_ALT("Mica Alt"),
    LIQUID_GLASS("液态玻璃")
}

enum class LiquidGlassStyle(
    val label: String,
    val desc: String,
    val blurDp: Float,
    val refractMul: Float,
    val dispMul: Float,
    val tintLight: Float,
    val tintDark: Float,
    val sheenMul: Float
) {
    CLEAR_DROPLET("清透水滴", "低雾高透 · 强透镜折射", 3f, 1.30f, 0.95f, 0.16f, 0.22f, 1.15f),
    STANDARD_LIQUID("标准液态", "原生透镜折射 · 均衡通透", 10f, 1.00f, 1.00f, 0.38f, 0.44f, 1.00f),
    FROSTED_JELLY("柔雾凝脂", "重度柔焦磨砂 · 温润柔和", 20f, 0.55f, 0.40f, 0.58f, 0.62f, 0.72f),
    PRISM_RAINBOW("流光棱镜", "高色散棱镜边缘 · 璀璨折射", 4.5f, 1.48f, 2.75f, 0.20f, 0.26f, 1.48f)
}

object ThemePrefs {
    private const val PREFS_NAME = "ui_theme_prefs"
    private const val KEY_MODE = "theme_mode"
    private const val KEY_LIQUID_GLASS = "liquid_glass"
    private const val KEY_WINDOW_EFFECT = "window_effect_mode"
    private const val KEY_LIQUID_GLASS_STYLE = "liquid_glass_style"
    private const val KEY_ISLAND_MODE = "island_mode"
    private const val KEY_AUTO_HIDE_DOCK = "auto_hide_dock"
    private const val KEY_WIDGET_HIDE_FINISHED = "widget_hide_finished"
    private const val KEY_WIDGET_AUTO_TOMORROW = "widget_auto_tomorrow"
    private const val KEY_SYSTEM_STYLE = "system_ui_style"
    private const val KEY_MOTION_PRESET = "motion_preset"
    private const val KEY_PREDICTIVE_BACK = "predictive_back"
    private const val KEY_ROW_HEIGHT_DP = "row_height_dp"
    private const val KEY_CARD_CORNER_DP = "card_corner_radius_dp"
    private const val KEY_SHOW_NON_CURRENT_WEEK = "show_non_current_week"
    private const val KEY_WALLPAPER_TYPE = "wallpaper_type"
    private const val KEY_WALLPAPER_PATH = "wallpaper_path"
    private const val KEY_VIDEO_WALLPAPER_PATH = "video_wallpaper_path"
    private const val KEY_WALLPAPER_VERSION = "wallpaper_version"
    private const val KEY_WALLPAPER_DIM_ALPHA = "wallpaper_dim_alpha"

    private const val KEY_ACCENT_HEX = "accent_color_hex"
    private const val KEY_CANVAS_HEX = "custom_canvas_hex"
    private const val KEY_CARD_STYLE = "card_style"
    private const val KEY_OVERLAP_MODE = "overlap_display_mode"
    private const val KEY_CARD_OPACITY = "card_opacity"
    private const val KEY_CARD_GAP_DP = "card_gap_dp"
    private const val KEY_FONT_SCALE = "font_scale"
    private const val KEY_SHOW_GRID_LINES = "show_grid_lines"
    private const val KEY_SHOW_CARD_STRIPE = "show_card_stripe"
    private const val KEY_SHOW_TEACHER = "show_teacher_on_card"
    private const val KEY_SHOW_LOCATION = "show_location_on_card"
    private const val KEY_PALETTE_HEXES = "custom_palette_hexes"
    private const val KEY_SHOW_SATURDAY = "show_saturday"
    private const val KEY_SHOW_SUNDAY = "show_sunday"
    private const val KEY_AUTO_HIDE_EMPTY_WEEKEND = "auto_hide_empty_weekend"
    private const val KEY_SHOW_SECTION_TIME = "show_section_time"
    private const val KEY_HEADER_FONT_SIZE = "header_font_size_sp"
    private const val KEY_NON_CURRENT_WEEK_OPACITY = "non_current_week_opacity"
    private const val KEY_CARD_TEXT_CENTER_H = "card_text_center_h"
    private const val KEY_CARD_TEXT_CENTER_V = "card_text_center_v"
    private const val KEY_SHOW_TIME_ON_CARD = "show_time_on_card"
    private const val KEY_SHOW_LOCATION_AT_PREFIX = "show_location_at_prefix"
    private const val KEY_SHOW_NOTE_ON_CARD = "show_note_on_card"
    private const val KEY_DASHED_CARD_BORDER = "dashed_card_border"
    private const val KEY_CARD_BORDER_USE_COURSE_COLOR = "card_border_use_course_color"
    private const val KEY_HAS_SEEN_HOME_GUIDE = "has_seen_home_guide"

    private const val WALLPAPER_IMAGE_FILE = "schedule_wallpaper.jpg"
    private const val WALLPAPER_VIDEO_FILE = "schedule_wallpaper.mp4"
    private const val MAX_VIDEO_BYTES = 80L * 1024L * 1024L // 80 MB safety limit

    private val _mode = MutableStateFlow(AppThemeMode.SYSTEM)
    val mode: StateFlow<AppThemeMode> = _mode.asStateFlow()

    private val _liquidGlass = MutableStateFlow(true)
    val liquidGlass: StateFlow<Boolean> = _liquidGlass.asStateFlow()

    private val _windowEffect = MutableStateFlow(WindowEffectMode.LIQUID_GLASS)
    val windowEffect: StateFlow<WindowEffectMode> = _windowEffect.asStateFlow()

    private val _liquidGlassStyle = MutableStateFlow(LiquidGlassStyle.STANDARD_LIQUID)
    val liquidGlassStyle: StateFlow<LiquidGlassStyle> = _liquidGlassStyle.asStateFlow()

    private val _islandMode = MutableStateFlow(IslandMode.AUTO)
    val islandMode: StateFlow<IslandMode> = _islandMode.asStateFlow()

    private val _autoHideDock = MutableStateFlow(true)
    val autoHideDock: StateFlow<Boolean> = _autoHideDock.asStateFlow()

    private val _widgetHideFinished = MutableStateFlow(true)
    val widgetHideFinished: StateFlow<Boolean> = _widgetHideFinished.asStateFlow()

    private val _widgetAutoTomorrow = MutableStateFlow(true)
    val widgetAutoTomorrow: StateFlow<Boolean> = _widgetAutoTomorrow.asStateFlow()

    private val _systemStyle = MutableStateFlow(SystemUiStyle.GLINT)
    val systemStyle: StateFlow<SystemUiStyle> = _systemStyle.asStateFlow()

    private val _motionPreset = MutableStateFlow(MotionPreset.SPRING_FLUID)
    val motionPreset: StateFlow<MotionPreset> = _motionPreset.asStateFlow()

    private val _predictiveBack = MutableStateFlow(true)
    val predictiveBack: StateFlow<Boolean> = _predictiveBack.asStateFlow()

    private val _rowHeightDp = MutableStateFlow(64)
    val rowHeightDp: StateFlow<Int> = _rowHeightDp.asStateFlow()

    private val _cardCornerRadiusDp = MutableStateFlow(11)
    val cardCornerRadiusDp: StateFlow<Int> = _cardCornerRadiusDp.asStateFlow()

    private val _showNonCurrentWeek = MutableStateFlow(false)
    val showNonCurrentWeek: StateFlow<Boolean> = _showNonCurrentWeek.asStateFlow()

    private val _wallpaperType = MutableStateFlow(WallpaperType.NONE)
    val wallpaperType: StateFlow<WallpaperType> = _wallpaperType.asStateFlow()

    private val _wallpaperPath = MutableStateFlow<String?>(null)
    val wallpaperPath: StateFlow<String?> = _wallpaperPath.asStateFlow()

    private val _videoWallpaperPath = MutableStateFlow<String?>(null)
    val videoWallpaperPath: StateFlow<String?> = _videoWallpaperPath.asStateFlow()

    private val _wallpaperVersion = MutableStateFlow(0L)
    val wallpaperVersion: StateFlow<Long> = _wallpaperVersion.asStateFlow()

    private val _wallpaperDimAlpha = MutableStateFlow(0.34f)
    val wallpaperDimAlpha: StateFlow<Float> = _wallpaperDimAlpha.asStateFlow()

    private val _accentColorHex = MutableStateFlow<String?>(null)
    val accentColorHex: StateFlow<String?> = _accentColorHex.asStateFlow()

    private val _customCanvasHex = MutableStateFlow<String?>(null)
    val customCanvasHex: StateFlow<String?> = _customCanvasHex.asStateFlow()

    private val _cardStyle = MutableStateFlow(CourseCardStyle.GLASS)
    val cardStyle: StateFlow<CourseCardStyle> = _cardStyle.asStateFlow()

    private val _overlapMode = MutableStateFlow(OverlapDisplayMode.STACKED)
    val overlapMode: StateFlow<OverlapDisplayMode> = _overlapMode.asStateFlow()

    private val _cardOpacity = MutableStateFlow(0.86f)
    val cardOpacity: StateFlow<Float> = _cardOpacity.asStateFlow()

    private val _cardGapDp = MutableStateFlow(2)
    val cardGapDp: StateFlow<Int> = _cardGapDp.asStateFlow()

    private val _fontScale = MutableStateFlow(1.0f)
    val fontScale: StateFlow<Float> = _fontScale.asStateFlow()

    private val _showGridLines = MutableStateFlow(true)
    val showGridLines: StateFlow<Boolean> = _showGridLines.asStateFlow()

    private val _showCardStripe = MutableStateFlow(false)
    val showCardStripe: StateFlow<Boolean> = _showCardStripe.asStateFlow()

    private val _showTeacherOnCard = MutableStateFlow(false)
    val showTeacherOnCard: StateFlow<Boolean> = _showTeacherOnCard.asStateFlow()

    private val _showLocationOnCard = MutableStateFlow(true)
    val showLocationOnCard: StateFlow<Boolean> = _showLocationOnCard.asStateFlow()

    private val _customPaletteHexes = MutableStateFlow(ThemeCssCodec.DEFAULT_PALETTE)
    val customPaletteHexes: StateFlow<List<String>> = _customPaletteHexes.asStateFlow()

    private val _showSaturday = MutableStateFlow(true)
    val showSaturday: StateFlow<Boolean> = _showSaturday.asStateFlow()

    private val _showSunday = MutableStateFlow(true)
    val showSunday: StateFlow<Boolean> = _showSunday.asStateFlow()

    private val _autoHideEmptyWeekend = MutableStateFlow(false)
    val autoHideEmptyWeekend: StateFlow<Boolean> = _autoHideEmptyWeekend.asStateFlow()

    private val _showSectionTime = MutableStateFlow(true)
    val showSectionTime: StateFlow<Boolean> = _showSectionTime.asStateFlow()

    private val _headerFontSizeSp = MutableStateFlow(11)
    val headerFontSizeSp: StateFlow<Int> = _headerFontSizeSp.asStateFlow()

    private val _nonCurrentWeekOpacity = MutableStateFlow(0.48f)
    val nonCurrentWeekOpacity: StateFlow<Float> = _nonCurrentWeekOpacity.asStateFlow()

    private val _cardTextCenterH = MutableStateFlow(false)
    val cardTextCenterH: StateFlow<Boolean> = _cardTextCenterH.asStateFlow()

    private val _cardTextCenterV = MutableStateFlow(false)
    val cardTextCenterV: StateFlow<Boolean> = _cardTextCenterV.asStateFlow()

    private val _showTimeOnCard = MutableStateFlow(false)
    val showTimeOnCard: StateFlow<Boolean> = _showTimeOnCard.asStateFlow()

    private val _showLocationAtPrefix = MutableStateFlow(false)
    val showLocationAtPrefix: StateFlow<Boolean> = _showLocationAtPrefix.asStateFlow()

    private val _showNoteOnCard = MutableStateFlow(false)
    val showNoteOnCard: StateFlow<Boolean> = _showNoteOnCard.asStateFlow()

    private val _dashedCardBorder = MutableStateFlow(false)
    val dashedCardBorder: StateFlow<Boolean> = _dashedCardBorder.asStateFlow()

    private val _cardBorderUseCourseColor = MutableStateFlow(true)
    val cardBorderUseCourseColor: StateFlow<Boolean> = _cardBorderUseCourseColor.asStateFlow()

    private val _hasSeenHomeGuide = MutableStateFlow(false)
    val hasSeenHomeGuide: StateFlow<Boolean> = _hasSeenHomeGuide.asStateFlow()

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawMode = prefs.getString(KEY_MODE, AppThemeMode.SYSTEM.name)
        _mode.value = runCatching { AppThemeMode.valueOf(rawMode ?: AppThemeMode.SYSTEM.name) }
            .getOrDefault(AppThemeMode.SYSTEM)
        val legacyGlass = prefs.getBoolean(KEY_LIQUID_GLASS, true)
        val rawEffect = prefs.getString(KEY_WINDOW_EFFECT, null)
        val parsedEffect = rawEffect?.let { runCatching { WindowEffectMode.valueOf(it) }.getOrNull() }
            ?: if (legacyGlass) WindowEffectMode.LIQUID_GLASS else WindowEffectMode.NONE
        _windowEffect.value = parsedEffect
        _liquidGlass.value = parsedEffect != WindowEffectMode.NONE
        val rawGlassStyle = prefs.getString(KEY_LIQUID_GLASS_STYLE, LiquidGlassStyle.STANDARD_LIQUID.name)
        _liquidGlassStyle.value = runCatching {
            LiquidGlassStyle.valueOf(rawGlassStyle ?: LiquidGlassStyle.STANDARD_LIQUID.name)
        }.getOrDefault(LiquidGlassStyle.STANDARD_LIQUID)
        val rawIsland = prefs.getString(KEY_ISLAND_MODE, IslandMode.AUTO.name)
        _islandMode.value = runCatching { IslandMode.valueOf(rawIsland ?: IslandMode.AUTO.name) }
            .getOrDefault(IslandMode.AUTO)
        _autoHideDock.value = prefs.getBoolean(KEY_AUTO_HIDE_DOCK, true)
        _widgetHideFinished.value = prefs.getBoolean(KEY_WIDGET_HIDE_FINISHED, true)
        _widgetAutoTomorrow.value = prefs.getBoolean(KEY_WIDGET_AUTO_TOMORROW, true)
        val rawStyle = prefs.getString(KEY_SYSTEM_STYLE, SystemUiStyle.GLINT.name)
        _systemStyle.value = runCatching { SystemUiStyle.valueOf(rawStyle ?: SystemUiStyle.GLINT.name) }
            .getOrDefault(SystemUiStyle.GLINT)
        val rawMotion = prefs.getString(KEY_MOTION_PRESET, MotionPreset.SPRING_FLUID.name)
        _motionPreset.value = runCatching { MotionPreset.valueOf(rawMotion ?: MotionPreset.SPRING_FLUID.name) }
            .getOrDefault(MotionPreset.SPRING_FLUID)
        _predictiveBack.value = prefs.getBoolean(KEY_PREDICTIVE_BACK, true)
        _rowHeightDp.value = prefs.getInt(KEY_ROW_HEIGHT_DP, 64).coerceIn(48, 88)
        _cardCornerRadiusDp.value = prefs.getInt(KEY_CARD_CORNER_DP, 11).coerceIn(6, 18)
        _showNonCurrentWeek.value = prefs.getBoolean(KEY_SHOW_NON_CURRENT_WEEK, false)

        val imgPath = prefs.getString(KEY_WALLPAPER_PATH, null)?.takeIf { File(it).exists() }
        val vidPath = prefs.getString(KEY_VIDEO_WALLPAPER_PATH, null)?.takeIf { File(it).exists() }
        _wallpaperPath.value = imgPath
        _videoWallpaperPath.value = vidPath
        val rawType = prefs.getString(KEY_WALLPAPER_TYPE, null)
        val parsedType = rawType?.let { runCatching { WallpaperType.valueOf(it) }.getOrNull() }
        _wallpaperType.value = when {
            parsedType == WallpaperType.VIDEO && vidPath != null -> WallpaperType.VIDEO
            imgPath != null -> WallpaperType.IMAGE
            vidPath != null -> WallpaperType.VIDEO
            else -> WallpaperType.NONE
        }
        _wallpaperVersion.value = prefs.getLong(KEY_WALLPAPER_VERSION, 0L)
        _wallpaperDimAlpha.value = prefs.getFloat(KEY_WALLPAPER_DIM_ALPHA, 0.34f).coerceIn(0.05f, 0.75f)

        _accentColorHex.value = prefs.getString(KEY_ACCENT_HEX, null)?.let { ThemeCssCodec.normalizeHex(it) }
        _customCanvasHex.value = prefs.getString(KEY_CANVAS_HEX, null)?.let { ThemeCssCodec.normalizeHex(it) }
        _cardStyle.value = prefs.getString(KEY_CARD_STYLE, null)
            ?.let { CourseCardStyle.fromKey(it) } ?: CourseCardStyle.GLASS
        _overlapMode.value = prefs.getString(KEY_OVERLAP_MODE, null)
            ?.let { OverlapDisplayMode.fromKey(it) } ?: OverlapDisplayMode.STACKED
        _cardOpacity.value = prefs.getFloat(KEY_CARD_OPACITY, 0.86f).coerceIn(0.25f, 1.0f)
        _cardGapDp.value = prefs.getInt(KEY_CARD_GAP_DP, 2).coerceIn(1, 5)
        _fontScale.value = prefs.getFloat(KEY_FONT_SCALE, 1.0f).coerceIn(0.85f, 1.25f)
        _showGridLines.value = prefs.getBoolean(KEY_SHOW_GRID_LINES, true)
        _showCardStripe.value = prefs.getBoolean(KEY_SHOW_CARD_STRIPE, false)
        _showTeacherOnCard.value = prefs.getBoolean(KEY_SHOW_TEACHER, false)
        _showLocationOnCard.value = prefs.getBoolean(KEY_SHOW_LOCATION, true)
        val rawPalette = prefs.getString(KEY_PALETTE_HEXES, null)
        val parsedPalette = rawPalette?.split(',')?.mapNotNull { ThemeCssCodec.normalizeHex(it) }.orEmpty()
        _customPaletteHexes.value = parsedPalette.ifEmpty { ThemeCssCodec.DEFAULT_PALETTE }
        _showSaturday.value = prefs.getBoolean(KEY_SHOW_SATURDAY, true)
        _showSunday.value = prefs.getBoolean(KEY_SHOW_SUNDAY, true)
        _autoHideEmptyWeekend.value = prefs.getBoolean(KEY_AUTO_HIDE_EMPTY_WEEKEND, false)
        _showSectionTime.value = prefs.getBoolean(KEY_SHOW_SECTION_TIME, true)
        _headerFontSizeSp.value = prefs.getInt(KEY_HEADER_FONT_SIZE, 11).coerceIn(9, 15)
        _nonCurrentWeekOpacity.value = prefs.getFloat(KEY_NON_CURRENT_WEEK_OPACITY, 0.48f).coerceIn(0.15f, 0.85f)
        _cardTextCenterH.value = prefs.getBoolean(KEY_CARD_TEXT_CENTER_H, false)
        _cardTextCenterV.value = prefs.getBoolean(KEY_CARD_TEXT_CENTER_V, false)
        _showTimeOnCard.value = prefs.getBoolean(KEY_SHOW_TIME_ON_CARD, false)
        _showLocationAtPrefix.value = prefs.getBoolean(KEY_SHOW_LOCATION_AT_PREFIX, false)
        _showNoteOnCard.value = prefs.getBoolean(KEY_SHOW_NOTE_ON_CARD, false)
        _dashedCardBorder.value = prefs.getBoolean(KEY_DASHED_CARD_BORDER, false)
        _cardBorderUseCourseColor.value = prefs.getBoolean(KEY_CARD_BORDER_USE_COURSE_COLOR, true)
        _hasSeenHomeGuide.value = prefs.getBoolean(KEY_HAS_SEEN_HOME_GUIDE, false)
    }

    fun setMode(context: Context, mode: AppThemeMode) {
        _mode.value = mode
        prefs(context).edit().putString(KEY_MODE, mode.name).apply()
    }

    fun setLiquidGlass(context: Context, enabled: Boolean) {
        setWindowEffect(context, if (enabled) WindowEffectMode.LIQUID_GLASS else WindowEffectMode.NONE)
    }

    fun setWindowEffect(context: Context, mode: WindowEffectMode) {
        _windowEffect.value = mode
        _liquidGlass.value = mode != WindowEffectMode.NONE
        prefs(context).edit()
            .putString(KEY_WINDOW_EFFECT, mode.name)
            .putBoolean(KEY_LIQUID_GLASS, mode != WindowEffectMode.NONE)
            .apply()
    }

    fun setLiquidGlassStyle(context: Context, style: LiquidGlassStyle) {
        _liquidGlassStyle.value = style
        prefs(context).edit().putString(KEY_LIQUID_GLASS_STYLE, style.name).apply()
    }

    fun setIslandMode(context: Context, mode: IslandMode) {
        _islandMode.value = mode
        prefs(context).edit().putString(KEY_ISLAND_MODE, mode.name).apply()
    }

    fun setAutoHideDock(context: Context, enabled: Boolean) {
        _autoHideDock.value = enabled
        prefs(context).edit().putBoolean(KEY_AUTO_HIDE_DOCK, enabled).apply()
    }

    fun setWidgetHideFinished(context: Context, enabled: Boolean) {
        _widgetHideFinished.value = enabled
        prefs(context).edit().putBoolean(KEY_WIDGET_HIDE_FINISHED, enabled).apply()
        WidgetUpdater.updateAllWidgets(context)
    }

    fun setWidgetAutoTomorrow(context: Context, enabled: Boolean) {
        _widgetAutoTomorrow.value = enabled
        prefs(context).edit().putBoolean(KEY_WIDGET_AUTO_TOMORROW, enabled).apply()
        WidgetUpdater.updateAllWidgets(context)
    }

    fun setSystemStyle(context: Context, style: SystemUiStyle) {
        _systemStyle.value = style
        prefs(context).edit().putString(KEY_SYSTEM_STYLE, style.name).apply()
    }

    fun setMotionPreset(context: Context, preset: MotionPreset) {
        _motionPreset.value = preset
        prefs(context).edit().putString(KEY_MOTION_PRESET, preset.name).apply()
    }

    fun setPredictiveBack(context: Context, enabled: Boolean) {
        _predictiveBack.value = enabled
        prefs(context).edit().putBoolean(KEY_PREDICTIVE_BACK, enabled).apply()
    }

    fun setRowHeightDp(context: Context, heightDp: Int) {
        val clamped = heightDp.coerceIn(48, 88)
        _rowHeightDp.value = clamped
        prefs(context).edit().putInt(KEY_ROW_HEIGHT_DP, clamped).apply()
    }

    fun setCardCornerRadiusDp(context: Context, radiusDp: Int) {
        val clamped = radiusDp.coerceIn(6, 18)
        _cardCornerRadiusDp.value = clamped
        prefs(context).edit().putInt(KEY_CARD_CORNER_DP, clamped).apply()
    }

    fun setShowNonCurrentWeek(context: Context, show: Boolean) {
        _showNonCurrentWeek.value = show
        prefs(context).edit().putBoolean(KEY_SHOW_NON_CURRENT_WEEK, show).apply()
    }

    fun setWallpaperDimAlpha(context: Context, alpha: Float) {
        val clamped = alpha.coerceIn(0.05f, 0.75f)
        _wallpaperDimAlpha.value = clamped
        prefs(context).edit().putFloat(KEY_WALLPAPER_DIM_ALPHA, clamped).apply()
    }

    fun setAccentColorHex(context: Context, hex: String?) {
        val normalized = hex?.let { ThemeCssCodec.normalizeHex(it) }
        _accentColorHex.value = normalized
        val editor = prefs(context).edit()
        if (normalized != null) editor.putString(KEY_ACCENT_HEX, normalized) else editor.remove(KEY_ACCENT_HEX)
        editor.apply()
    }

    fun setCustomCanvasHex(context: Context, hex: String?) {
        val normalized = hex?.let { ThemeCssCodec.normalizeHex(it) }
        _customCanvasHex.value = normalized
        val editor = prefs(context).edit()
        if (normalized != null) editor.putString(KEY_CANVAS_HEX, normalized) else editor.remove(KEY_CANVAS_HEX)
        editor.apply()
    }

    fun setCardStyle(context: Context, style: CourseCardStyle) {
        _cardStyle.value = style
        prefs(context).edit().putString(KEY_CARD_STYLE, style.key).apply()
    }

    fun setOverlapMode(context: Context, mode: OverlapDisplayMode) {
        _overlapMode.value = mode
        prefs(context).edit().putString(KEY_OVERLAP_MODE, mode.key).apply()
    }

    fun setCardOpacity(context: Context, opacity: Float) {
        val clamped = opacity.coerceIn(0.25f, 1.0f)
        _cardOpacity.value = clamped
        prefs(context).edit().putFloat(KEY_CARD_OPACITY, clamped).apply()
    }

    fun setCardGapDp(context: Context, gapDp: Int) {
        val clamped = gapDp.coerceIn(1, 5)
        _cardGapDp.value = clamped
        prefs(context).edit().putInt(KEY_CARD_GAP_DP, clamped).apply()
    }

    fun setFontScale(context: Context, scale: Float) {
        val clamped = scale.coerceIn(0.85f, 1.25f)
        _fontScale.value = clamped
        prefs(context).edit().putFloat(KEY_FONT_SCALE, clamped).apply()
    }

    fun setShowGridLines(context: Context, show: Boolean) {
        _showGridLines.value = show
        prefs(context).edit().putBoolean(KEY_SHOW_GRID_LINES, show).apply()
    }

    fun setShowCardStripe(context: Context, show: Boolean) {
        _showCardStripe.value = show
        prefs(context).edit().putBoolean(KEY_SHOW_CARD_STRIPE, show).apply()
    }

    fun setShowTeacherOnCard(context: Context, show: Boolean) {
        _showTeacherOnCard.value = show
        prefs(context).edit().putBoolean(KEY_SHOW_TEACHER, show).apply()
    }

    fun setShowLocationOnCard(context: Context, show: Boolean) {
        _showLocationOnCard.value = show
        prefs(context).edit().putBoolean(KEY_SHOW_LOCATION, show).apply()
    }

    fun setCustomPaletteHexes(context: Context, palette: List<String>) {
        val cleaned = palette.mapNotNull { ThemeCssCodec.normalizeHex(it) }.ifEmpty { ThemeCssCodec.DEFAULT_PALETTE }
        _customPaletteHexes.value = cleaned
        prefs(context).edit().putString(KEY_PALETTE_HEXES, cleaned.joinToString(",")).apply()
    }

    fun setShowSaturday(context: Context, show: Boolean) {
        _showSaturday.value = show
        prefs(context).edit().putBoolean(KEY_SHOW_SATURDAY, show).apply()
    }

    fun setShowSunday(context: Context, show: Boolean) {
        _showSunday.value = show
        prefs(context).edit().putBoolean(KEY_SHOW_SUNDAY, show).apply()
    }

    fun setAutoHideEmptyWeekend(context: Context, enabled: Boolean) {
        _autoHideEmptyWeekend.value = enabled
        prefs(context).edit().putBoolean(KEY_AUTO_HIDE_EMPTY_WEEKEND, enabled).apply()
    }

    fun setShowSectionTime(context: Context, show: Boolean) {
        _showSectionTime.value = show
        prefs(context).edit().putBoolean(KEY_SHOW_SECTION_TIME, show).apply()
    }

    fun setHeaderFontSizeSp(context: Context, sp: Int) {
        val clamped = sp.coerceIn(9, 15)
        _headerFontSizeSp.value = clamped
        prefs(context).edit().putInt(KEY_HEADER_FONT_SIZE, clamped).apply()
    }

    fun setNonCurrentWeekOpacity(context: Context, opacity: Float) {
        val clamped = opacity.coerceIn(0.15f, 0.85f)
        _nonCurrentWeekOpacity.value = clamped
        prefs(context).edit().putFloat(KEY_NON_CURRENT_WEEK_OPACITY, clamped).apply()
    }

    fun setCardTextCenterH(context: Context, centered: Boolean) {
        _cardTextCenterH.value = centered
        prefs(context).edit().putBoolean(KEY_CARD_TEXT_CENTER_H, centered).apply()
    }

    fun setCardTextCenterV(context: Context, centered: Boolean) {
        _cardTextCenterV.value = centered
        prefs(context).edit().putBoolean(KEY_CARD_TEXT_CENTER_V, centered).apply()
    }

    fun setShowTimeOnCard(context: Context, show: Boolean) {
        _showTimeOnCard.value = show
        prefs(context).edit().putBoolean(KEY_SHOW_TIME_ON_CARD, show).apply()
    }

    fun setShowLocationAtPrefix(context: Context, show: Boolean) {
        _showLocationAtPrefix.value = show
        prefs(context).edit().putBoolean(KEY_SHOW_LOCATION_AT_PREFIX, show).apply()
    }

    fun setShowNoteOnCard(context: Context, show: Boolean) {
        _showNoteOnCard.value = show
        prefs(context).edit().putBoolean(KEY_SHOW_NOTE_ON_CARD, show).apply()
    }

    fun setDashedCardBorder(context: Context, dashed: Boolean) {
        _dashedCardBorder.value = dashed
        prefs(context).edit().putBoolean(KEY_DASHED_CARD_BORDER, dashed).apply()
    }

    fun setCardBorderUseCourseColor(context: Context, useColor: Boolean) {
        _cardBorderUseCourseColor.value = useColor
        prefs(context).edit().putBoolean(KEY_CARD_BORDER_USE_COURSE_COLOR, useColor).apply()
    }

    fun setHasSeenHomeGuide(context: Context, seen: Boolean) {
        _hasSeenHomeGuide.value = seen
        prefs(context).edit().putBoolean(KEY_HAS_SEEN_HOME_GUIDE, seen).apply()
    }

    fun currentStyleSheet(): ThemeStyleSheet = ThemeStyleSheet(
        accentHex = _accentColorHex.value,
        canvasHex = _customCanvasHex.value,
        cardStyle = _cardStyle.value,
        overlapMode = _overlapMode.value,
        cardRadiusDp = _cardCornerRadiusDp.value,
        cardOpacity = _cardOpacity.value,
        cardGapDp = _cardGapDp.value,
        rowHeightDp = _rowHeightDp.value,
        fontScale = _fontScale.value,
        showGridLines = _showGridLines.value,
        showCardStripe = _showCardStripe.value,
        showTeacher = _showTeacherOnCard.value,
        showLocation = _showLocationOnCard.value,
        wallpaperDimAlpha = _wallpaperDimAlpha.value,
        paletteHexes = _customPaletteHexes.value,
        showSaturday = _showSaturday.value,
        showSunday = _showSunday.value,
        autoHideEmptyWeekend = _autoHideEmptyWeekend.value,
        showSectionTime = _showSectionTime.value,
        headerFontSizeSp = _headerFontSizeSp.value,
        nonCurrentWeekOpacity = _nonCurrentWeekOpacity.value,
        cardTextCenterH = _cardTextCenterH.value,
        cardTextCenterV = _cardTextCenterV.value,
        showTimeOnCard = _showTimeOnCard.value,
        showLocationAtPrefix = _showLocationAtPrefix.value,
        showNoteOnCard = _showNoteOnCard.value,
        dashedCardBorder = _dashedCardBorder.value,
        cardBorderUseCourseColor = _cardBorderUseCourseColor.value
    )

    fun applyStyleSheet(context: Context, sheet: ThemeStyleSheet) {
        setAccentColorHex(context, sheet.accentHex)
        setCustomCanvasHex(context, sheet.canvasHex)
        setCardStyle(context, sheet.cardStyle)
        setOverlapMode(context, sheet.overlapMode)
        setCardCornerRadiusDp(context, sheet.cardRadiusDp)
        setCardOpacity(context, sheet.cardOpacity)
        setCardGapDp(context, sheet.cardGapDp)
        setRowHeightDp(context, sheet.rowHeightDp)
        setFontScale(context, sheet.fontScale)
        setShowGridLines(context, sheet.showGridLines)
        setShowCardStripe(context, sheet.showCardStripe)
        setShowTeacherOnCard(context, sheet.showTeacher)
        setShowLocationOnCard(context, sheet.showLocation)
        setWallpaperDimAlpha(context, sheet.wallpaperDimAlpha)
        setCustomPaletteHexes(context, sheet.paletteHexes)
        setShowSaturday(context, sheet.showSaturday)
        setShowSunday(context, sheet.showSunday)
        setAutoHideEmptyWeekend(context, sheet.autoHideEmptyWeekend)
        setShowSectionTime(context, sheet.showSectionTime)
        setHeaderFontSizeSp(context, sheet.headerFontSizeSp)
        setNonCurrentWeekOpacity(context, sheet.nonCurrentWeekOpacity)
        setCardTextCenterH(context, sheet.cardTextCenterH)
        setCardTextCenterV(context, sheet.cardTextCenterV)
        setShowTimeOnCard(context, sheet.showTimeOnCard)
        setShowLocationAtPrefix(context, sheet.showLocationAtPrefix)
        setShowNoteOnCard(context, sheet.showNoteOnCard)
        setDashedCardBorder(context, sheet.dashedCardBorder)
        setCardBorderUseCourseColor(context, sheet.cardBorderUseCourseColor)
    }

    fun resetStyleDefaults(context: Context) {
        applyStyleSheet(context, ThemeStyleSheet())
    }

    fun saveWallpaperFromUri(context: Context, uri: Uri): Boolean {
        return runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) return false

            val maxDim = 1600
            var sampleSize = 1
            while (srcW / sampleSize > maxDim * 2 || srcH / sampleSize > maxDim * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return false

            val oldVideo = File(context.filesDir, WALLPAPER_VIDEO_FILE)
            if (oldVideo.exists()) oldVideo.delete()

            val outFile = File(context.filesDir, WALLPAPER_IMAGE_FILE)
            FileOutputStream(outFile).use { fos ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
            decoded.recycle()

            val nextVer = _wallpaperVersion.value + 1L
            _wallpaperPath.value = outFile.absolutePath
            _videoWallpaperPath.value = null
            _wallpaperType.value = WallpaperType.IMAGE
            _wallpaperVersion.value = nextVer
            prefs(context).edit()
                .putString(KEY_WALLPAPER_TYPE, WallpaperType.IMAGE.name)
                .putString(KEY_WALLPAPER_PATH, outFile.absolutePath)
                .remove(KEY_VIDEO_WALLPAPER_PATH)
                .putLong(KEY_WALLPAPER_VERSION, nextVer)
                .apply()
            true
        }.getOrDefault(false)
    }

    /** Copies a local video into app-private storage (max 80 MB) for muted looping wallpaper playback. */
    fun saveVideoWallpaperFromUri(context: Context, uri: Uri): Boolean {
        val outFile = File(context.filesDir, WALLPAPER_VIDEO_FILE)
        val tmpFile = File(context.filesDir, "$WALLPAPER_VIDEO_FILE.tmp")
        return runCatching {
            val input = context.contentResolver.openInputStream(uri) ?: return false
            var copied = 0L
            input.use { src ->
                FileOutputStream(tmpFile).use { dst ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = src.read(buf)
                        if (read <= 0) break
                        copied += read
                        if (copied > MAX_VIDEO_BYTES) {
                            tmpFile.delete()
                            return false
                        }
                        dst.write(buf, 0, read)
                    }
                }
            }
            if (copied <= 0L) {
                tmpFile.delete()
                return false
            }
            val oldImg = File(context.filesDir, WALLPAPER_IMAGE_FILE)
            if (oldImg.exists()) oldImg.delete()
            if (outFile.exists()) outFile.delete()
            if (!tmpFile.renameTo(outFile)) {
                tmpFile.copyTo(outFile, overwrite = true)
                tmpFile.delete()
            }

            val nextVer = _wallpaperVersion.value + 1L
            _videoWallpaperPath.value = outFile.absolutePath
            _wallpaperPath.value = null
            _wallpaperType.value = WallpaperType.VIDEO
            _wallpaperVersion.value = nextVer
            prefs(context).edit()
                .putString(KEY_WALLPAPER_TYPE, WallpaperType.VIDEO.name)
                .putString(KEY_VIDEO_WALLPAPER_PATH, outFile.absolutePath)
                .remove(KEY_WALLPAPER_PATH)
                .putLong(KEY_WALLPAPER_VERSION, nextVer)
                .apply()
            true
        }.onFailure {
            if (tmpFile.exists()) tmpFile.delete()
        }.getOrDefault(false)
    }

    fun clearWallpaper(context: Context) {
        val imgFile = File(context.filesDir, WALLPAPER_IMAGE_FILE)
        if (imgFile.exists()) imgFile.delete()
        val vidFile = File(context.filesDir, WALLPAPER_VIDEO_FILE)
        if (vidFile.exists()) vidFile.delete()
        val nextVer = _wallpaperVersion.value + 1L
        _wallpaperPath.value = null
        _videoWallpaperPath.value = null
        _wallpaperType.value = WallpaperType.NONE
        _wallpaperVersion.value = nextVer
        prefs(context).edit()
            .putString(KEY_WALLPAPER_TYPE, WallpaperType.NONE.name)
            .remove(KEY_WALLPAPER_PATH)
            .remove(KEY_VIDEO_WALLPAPER_PATH)
            .putLong(KEY_WALLPAPER_VERSION, nextVer)
            .apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
