package com.pureschedule.app.data.prefs

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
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

object ThemePrefs {
    private const val PREFS_NAME = "ui_theme_prefs"
    private const val KEY_MODE = "theme_mode"
    private const val KEY_LIQUID_GLASS = "liquid_glass"
    private const val KEY_ISLAND_MODE = "island_mode"
    private const val KEY_AUTO_HIDE_DOCK = "auto_hide_dock"
    private const val KEY_ROW_HEIGHT_DP = "row_height_dp"
    private const val KEY_CARD_CORNER_DP = "card_corner_radius_dp"
    private const val KEY_SHOW_NON_CURRENT_WEEK = "show_non_current_week"
    private const val KEY_WALLPAPER_PATH = "wallpaper_path"
    private const val KEY_WALLPAPER_VERSION = "wallpaper_version"
    private const val KEY_WALLPAPER_DIM_ALPHA = "wallpaper_dim_alpha"
    private const val WALLPAPER_FILENAME = "schedule_wallpaper.jpg"

    private val _mode = MutableStateFlow(AppThemeMode.SYSTEM)
    val mode: StateFlow<AppThemeMode> = _mode.asStateFlow()

    private val _liquidGlass = MutableStateFlow(true)
    val liquidGlass: StateFlow<Boolean> = _liquidGlass.asStateFlow()

    private val _islandMode = MutableStateFlow(IslandMode.AUTO)
    val islandMode: StateFlow<IslandMode> = _islandMode.asStateFlow()

    private val _autoHideDock = MutableStateFlow(true)
    val autoHideDock: StateFlow<Boolean> = _autoHideDock.asStateFlow()

    private val _rowHeightDp = MutableStateFlow(64)
    val rowHeightDp: StateFlow<Int> = _rowHeightDp.asStateFlow()

    private val _cardCornerRadiusDp = MutableStateFlow(9)
    val cardCornerRadiusDp: StateFlow<Int> = _cardCornerRadiusDp.asStateFlow()

    private val _showNonCurrentWeek = MutableStateFlow(false)
    val showNonCurrentWeek: StateFlow<Boolean> = _showNonCurrentWeek.asStateFlow()

    private val _wallpaperPath = MutableStateFlow<String?>(null)
    val wallpaperPath: StateFlow<String?> = _wallpaperPath.asStateFlow()

    private val _wallpaperVersion = MutableStateFlow(0L)
    val wallpaperVersion: StateFlow<Long> = _wallpaperVersion.asStateFlow()

    private val _wallpaperDimAlpha = MutableStateFlow(0.38f)
    val wallpaperDimAlpha: StateFlow<Float> = _wallpaperDimAlpha.asStateFlow()

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawMode = prefs.getString(KEY_MODE, AppThemeMode.SYSTEM.name)
        _mode.value = runCatching { AppThemeMode.valueOf(rawMode ?: AppThemeMode.SYSTEM.name) }
            .getOrDefault(AppThemeMode.SYSTEM)
        _liquidGlass.value = prefs.getBoolean(KEY_LIQUID_GLASS, true)
        val rawIsland = prefs.getString(KEY_ISLAND_MODE, IslandMode.AUTO.name)
        _islandMode.value = runCatching { IslandMode.valueOf(rawIsland ?: IslandMode.AUTO.name) }
            .getOrDefault(IslandMode.AUTO)
        _autoHideDock.value = prefs.getBoolean(KEY_AUTO_HIDE_DOCK, true)
        _rowHeightDp.value = prefs.getInt(KEY_ROW_HEIGHT_DP, 64).coerceIn(48, 88)
        _cardCornerRadiusDp.value = prefs.getInt(KEY_CARD_CORNER_DP, 9).coerceIn(6, 16)
        _showNonCurrentWeek.value = prefs.getBoolean(KEY_SHOW_NON_CURRENT_WEEK, false)
        val savedPath = prefs.getString(KEY_WALLPAPER_PATH, null)
        _wallpaperPath.value = savedPath?.takeIf { File(it).exists() }
        _wallpaperVersion.value = prefs.getLong(KEY_WALLPAPER_VERSION, 0L)
        _wallpaperDimAlpha.value = prefs.getFloat(KEY_WALLPAPER_DIM_ALPHA, 0.38f).coerceIn(0.05f, 0.75f)
    }

    fun setMode(context: Context, mode: AppThemeMode) {
        _mode.value = mode
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_MODE, mode.name).apply()
    }

    fun setLiquidGlass(context: Context, enabled: Boolean) {
        _liquidGlass.value = enabled
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_LIQUID_GLASS, enabled).apply()
    }

    fun setIslandMode(context: Context, mode: IslandMode) {
        _islandMode.value = mode
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_ISLAND_MODE, mode.name).apply()
    }

    fun setAutoHideDock(context: Context, enabled: Boolean) {
        _autoHideDock.value = enabled
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AUTO_HIDE_DOCK, enabled).apply()
    }

    fun setRowHeightDp(context: Context, heightDp: Int) {
        val clamped = heightDp.coerceIn(48, 88)
        _rowHeightDp.value = clamped
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_ROW_HEIGHT_DP, clamped).apply()
    }

    fun setCardCornerRadiusDp(context: Context, radiusDp: Int) {
        val clamped = radiusDp.coerceIn(6, 16)
        _cardCornerRadiusDp.value = clamped
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_CARD_CORNER_DP, clamped).apply()
    }

    fun setShowNonCurrentWeek(context: Context, show: Boolean) {
        _showNonCurrentWeek.value = show
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SHOW_NON_CURRENT_WEEK, show).apply()
    }

    fun setWallpaperDimAlpha(context: Context, alpha: Float) {
        val clamped = alpha.coerceIn(0.05f, 0.75f)
        _wallpaperDimAlpha.value = clamped
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putFloat(KEY_WALLPAPER_DIM_ALPHA, clamped).apply()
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

            val outFile = File(context.filesDir, WALLPAPER_FILENAME)
            FileOutputStream(outFile).use { fos ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
            decoded.recycle()

            val nextVer = _wallpaperVersion.value + 1L
            _wallpaperPath.value = outFile.absolutePath
            _wallpaperVersion.value = nextVer
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_WALLPAPER_PATH, outFile.absolutePath)
                .putLong(KEY_WALLPAPER_VERSION, nextVer)
                .apply()
            true
        }.getOrDefault(false)
    }

    fun clearWallpaper(context: Context) {
        val outFile = File(context.filesDir, WALLPAPER_FILENAME)
        if (outFile.exists()) outFile.delete()
        val nextVer = _wallpaperVersion.value + 1L
        _wallpaperPath.value = null
        _wallpaperVersion.value = nextVer
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_WALLPAPER_PATH)
            .putLong(KEY_WALLPAPER_VERSION, nextVer)
            .apply()
    }
}
