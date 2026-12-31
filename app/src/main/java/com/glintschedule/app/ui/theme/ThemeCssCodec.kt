package com.glintschedule.app.ui.theme

import kotlin.math.roundToInt

enum class CourseCardStyle(val key: String, val label: String) {
    GLASS("glass", "琉璃磨砂"),
    SOFT("soft", "柔彩渐变"),
    SOLID("solid", "鲜明纯色"),
    OUTLINE("outline", "极简线框");

    companion object {
        fun fromKey(key: String): CourseCardStyle? =
            entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }
    }
}

enum class OverlapDisplayMode(val key: String, val label: String) {
    STACKED("stacked", "层叠卡片"),
    SIDE_BY_SIDE("side-by-side", "并排分栏");

    companion object {
        fun fromKey(key: String): OverlapDisplayMode? =
            entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }
    }
}

data class ThemeStyleSheet(
    val accentHex: String? = null,
    val canvasHex: String? = null,
    val cardStyle: CourseCardStyle = CourseCardStyle.GLASS,
    val overlapMode: OverlapDisplayMode = OverlapDisplayMode.STACKED,
    val cardRadiusDp: Int = 11,
    val cardOpacity: Float = 0.86f,
    val cardGapDp: Int = 2,
    val rowHeightDp: Int = 64,
    val fontScale: Float = 1.0f,
    val showGridLines: Boolean = true,
    val showCardStripe: Boolean = false,
    val showTeacher: Boolean = false,
    val showLocation: Boolean = true,
    val wallpaperDimAlpha: Float = 0.34f,
    val paletteHexes: List<String> = ThemeCssCodec.DEFAULT_PALETTE,
    val showSaturday: Boolean = true,
    val showSunday: Boolean = true,
    val autoHideEmptyWeekend: Boolean = false,
    val showSectionTime: Boolean = true,
    val headerFontSizeSp: Int = 11,
    val nonCurrentWeekOpacity: Float = 0.48f,
    val cardTextCenterH: Boolean = false,
    val cardTextCenterV: Boolean = false,
    val showTimeOnCard: Boolean = false,
    val showLocationAtPrefix: Boolean = false,
    val showNoteOnCard: Boolean = false,
    val dashedCardBorder: Boolean = false,
    val cardBorderUseCourseColor: Boolean = true
)

data class ThemePreset(
    val name: String,
    val desc: String,
    val sheet: ThemeStyleSheet
)

data class CssParseResult(
    val sheet: ThemeStyleSheet,
    val appliedCount: Int,
    val warnings: List<String>
)

object ThemeCssCodec {
    val DEFAULT_PALETTE: List<String> = listOf(
        "#2563EB", "#0D9488", "#D97706", "#7C3AED",
        "#E11D48", "#0284C7", "#4F46E5", "#16A34A",
        "#C026D3", "#EA580C", "#475569", "#059669"
    )

    val MORANDI_PALETTE: List<String> = listOf(
        "#6B8CAE", "#7FA695", "#C99A6B", "#9A84A8",
        "#C47D7D", "#6CA3A3", "#8FA36C", "#8592B8"
    )

    val PRESETS: List<ThemePreset> = listOf(
        ThemePreset(
            name = "琉璃浅蓝",
            desc = "清透磨砂质感 + 柔和留白",
            sheet = ThemeStyleSheet(
                accentHex = "#1D63ED",
                canvasHex = null,
                cardStyle = CourseCardStyle.GLASS,
                cardRadiusDp = 12,
                cardOpacity = 0.86f,
                cardGapDp = 2,
                rowHeightDp = 64,
                fontScale = 1.0f,
                showGridLines = true,
                showCardStripe = false,
                showTeacher = false,
                showLocation = true,
                wallpaperDimAlpha = 0.34f,
                paletteHexes = DEFAULT_PALETTE
            )
        ),
        ThemePreset(
            name = "莫兰迪柔彩",
            desc = "低饱和温柔渐变，护眼耐看",
            sheet = ThemeStyleSheet(
                accentHex = "#5B7C99",
                canvasHex = null,
                cardStyle = CourseCardStyle.SOFT,
                cardRadiusDp = 12,
                cardOpacity = 0.90f,
                cardGapDp = 2,
                rowHeightDp = 64,
                fontScale = 1.0f,
                showGridLines = true,
                showCardStripe = false,
                showTeacher = false,
                showLocation = true,
                wallpaperDimAlpha = 0.32f,
                paletteHexes = MORANDI_PALETTE
            )
        ),
        ThemePreset(
            name = "壁纸透视",
            desc = "极简线框 + 无网格线，适合动态壁纸",
            sheet = ThemeStyleSheet(
                accentHex = "#2563EB",
                canvasHex = null,
                cardStyle = CourseCardStyle.OUTLINE,
                cardRadiusDp = 14,
                cardOpacity = 0.82f,
                cardGapDp = 2,
                rowHeightDp = 64,
                fontScale = 1.0f,
                showGridLines = false,
                showCardStripe = false,
                showTeacher = false,
                showLocation = true,
                wallpaperDimAlpha = 0.22f,
                paletteHexes = DEFAULT_PALETTE
            )
        ),
        ThemePreset(
            name = "高对比纯色",
            desc = "鲜明饱满纯色卡片，一眼辨识课程",
            sheet = ThemeStyleSheet(
                accentHex = "#2563EB",
                canvasHex = null,
                cardStyle = CourseCardStyle.SOLID,
                cardRadiusDp = 11,
                cardOpacity = 0.92f,
                cardGapDp = 2,
                rowHeightDp = 64,
                fontScale = 1.0f,
                showGridLines = true,
                showCardStripe = false,
                showTeacher = false,
                showLocation = true,
                wallpaperDimAlpha = 0.30f,
                paletteHexes = DEFAULT_PALETTE
            )
        )
    )

    fun normalizeHex(raw: String): String? {
        val cleaned = raw.trim().removePrefix("#")
        return when {
            cleaned.length == 3 && cleaned.all { it.isHexDigit() } -> {
                val r = cleaned[0]
                val g = cleaned[1]
                val b = cleaned[2]
                "#$r$r$g$g$b$b".uppercase()
            }
            cleaned.length == 6 && cleaned.all { it.isHexDigit() } -> "#${cleaned.uppercase()}"
            else -> null
        }
    }

    private fun Char.isHexDigit(): Boolean =
        this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'

    fun toCss(sheet: ThemeStyleSheet): String {
        val accent = sheet.accentHex ?: "auto"
        val canvas = sheet.canvasHex ?: "auto"
        val opacityPct = (sheet.cardOpacity * 100).roundToInt() / 100f
        val font = (sheet.fontScale * 100).roundToInt() / 100f
        val dim = (sheet.wallpaperDimAlpha * 100).roundToInt() / 100f
        return buildString {
            appendLine("/* 琉课主题样式表 · 支持直接修改并导入 */")
            appendLine(":root {")
            appendLine("  --accent: $accent;")
            appendLine("  --canvas: $canvas;")
            appendLine("  --card-style: ${sheet.cardStyle.key}; /* glass | soft | solid | outline */")
            appendLine("  --overlap-mode: ${sheet.overlapMode.key}; /* stacked | side-by-side */")
            appendLine("  --card-radius: ${sheet.cardRadiusDp}dp;")
            appendLine("  --card-opacity: $opacityPct;")
            appendLine("  --card-gap: ${sheet.cardGapDp}dp;")
            appendLine("  --row-height: ${sheet.rowHeightDp}dp;")
            appendLine("  --font-scale: $font;")
            appendLine("  --show-grid: ${sheet.showGridLines};")
            appendLine("  --show-stripe: ${sheet.showCardStripe};")
            appendLine("  --show-teacher: ${sheet.showTeacher};")
            appendLine("  --show-location: ${sheet.showLocation};")
            appendLine("  --wallpaper-dim: $dim;")
            appendLine("  --show-saturday: ${sheet.showSaturday};")
            appendLine("  --show-sunday: ${sheet.showSunday};")
            appendLine("  --auto-hide-weekend: ${sheet.autoHideEmptyWeekend};")
            appendLine("  --show-section-time: ${sheet.showSectionTime};")
            appendLine("  --header-font-size: ${sheet.headerFontSizeSp}sp;")
            appendLine("  --off-week-opacity: ${(sheet.nonCurrentWeekOpacity * 100).roundToInt() / 100f};")
            appendLine("  --card-center-h: ${sheet.cardTextCenterH};")
            appendLine("  --card-center-v: ${sheet.cardTextCenterV};")
            appendLine("  --show-time: ${sheet.showTimeOnCard};")
            appendLine("  --location-at-prefix: ${sheet.showLocationAtPrefix};")
            appendLine("  --show-note: ${sheet.showNoteOnCard};")
            appendLine("  --dashed-border: ${sheet.dashedCardBorder};")
            appendLine("  --border-use-course-color: ${sheet.cardBorderUseCourseColor};")
            appendLine("  --palette: ${sheet.paletteHexes.joinToString(", ")};")
            append("}")
        }
    }

    fun parseCss(rawCss: String, base: ThemeStyleSheet = ThemeStyleSheet()): CssParseResult {
        val warnings = mutableListOf<String>()
        var sheet = base
        var applied = 0

        // Strip block comments /* ... */
        val noComments = Regex("/\\*[\\s\\S]*?\\*/").replace(rawCss, "")
        // If enclosed in { ... }, use inner declarations
        val body = if (noComments.contains('{') && noComments.contains('}')) {
            noComments.substringAfter('{').substringBeforeLast('}')
        } else {
            noComments
        }

        val declarations = body.split(';', '\n')
        for (rawLine in declarations) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("//")) continue
            val colonIdx = line.indexOf(':')
            if (colonIdx <= 0) {
                warnings.add("已忽略无法解析的行：$line")
                continue
            }
            val key = line.substring(0, colonIdx).trim().lowercase().removePrefix("--")
            val value = line.substring(colonIdx + 1).trim().removeSuffix(";")
            if (value.isEmpty()) continue

            when (key) {
                "accent" -> {
                    if (value.equals("auto", true) || value.equals("default", true)) {
                        sheet = sheet.copy(accentHex = null); applied++
                    } else {
                        val hex = normalizeHex(value)
                        if (hex != null) { sheet = sheet.copy(accentHex = hex); applied++ }
                        else warnings.add("无效强调色：$value")
                    }
                }
                "canvas" -> {
                    if (value.equals("auto", true) || value.equals("default", true)) {
                        sheet = sheet.copy(canvasHex = null); applied++
                    } else {
                        val hex = normalizeHex(value)
                        if (hex != null) { sheet = sheet.copy(canvasHex = hex); applied++ }
                        else warnings.add("无效背景色：$value")
                    }
                }
                "card-style" -> {
                    val style = CourseCardStyle.fromKey(value)
                    if (style != null) { sheet = sheet.copy(cardStyle = style); applied++ }
                    else warnings.add("未知卡片风格：$value（可选 glass/soft/solid/outline）")
                }
                "overlap-mode" -> {
                    val mode = OverlapDisplayMode.fromKey(value)
                    if (mode != null) { sheet = sheet.copy(overlapMode = mode); applied++ }
                    else warnings.add("未知重叠显示方式：$value（可选 stacked/side-by-side）")
                }
                "card-radius" -> parseNumber(value)?.let {
                    sheet = sheet.copy(cardRadiusDp = it.roundToInt().coerceIn(6, 18)); applied++
                } ?: warnings.add("无效圆角：$value")
                "card-opacity" -> parseNumber(value)?.let {
                    sheet = sheet.copy(cardOpacity = it.coerceIn(0.25f, 1.0f)); applied++
                } ?: warnings.add("无效不透明度：$value")
                "card-gap" -> parseNumber(value)?.let {
                    sheet = sheet.copy(cardGapDp = it.roundToInt().coerceIn(1, 5)); applied++
                } ?: warnings.add("无效间距：$value")
                "row-height" -> parseNumber(value)?.let {
                    sheet = sheet.copy(rowHeightDp = it.roundToInt().coerceIn(48, 88)); applied++
                } ?: warnings.add("无效行高：$value")
                "font-scale" -> parseNumber(value)?.let {
                    sheet = sheet.copy(fontScale = it.coerceIn(0.85f, 1.25f)); applied++
                } ?: warnings.add("无效字体缩放：$value")
                "show-grid" -> parseBool(value)?.let {
                    sheet = sheet.copy(showGridLines = it); applied++
                } ?: warnings.add("无效布尔值：$value")
                "show-stripe" -> parseBool(value)?.let {
                    sheet = sheet.copy(showCardStripe = it); applied++
                } ?: warnings.add("无效布尔值：$value")
                "show-teacher" -> parseBool(value)?.let {
                    sheet = sheet.copy(showTeacher = it); applied++
                } ?: warnings.add("无效布尔值：$value")
                "show-location" -> parseBool(value)?.let {
                    sheet = sheet.copy(showLocation = it); applied++
                } ?: warnings.add("无效布尔值：$value")
                "wallpaper-dim" -> parseNumber(value)?.let {
                    sheet = sheet.copy(wallpaperDimAlpha = it.coerceIn(0.05f, 0.75f)); applied++
                } ?: warnings.add("无效遮罩浓度：$value")
                "show-saturday" -> parseBool(value)?.let {
                    sheet = sheet.copy(showSaturday = it); applied++
                } ?: warnings.add("无效布尔值：$value")
                "show-sunday" -> parseBool(value)?.let {
                    sheet = sheet.copy(showSunday = it); applied++
                } ?: warnings.add("无效布尔值：$value")
                "auto-hide-weekend" -> parseBool(value)?.let {
                    sheet = sheet.copy(autoHideEmptyWeekend = it); applied++
                } ?: warnings.add("无效布尔值：$value")
                "show-section-time" -> parseBool(value)?.let {
                    sheet = sheet.copy(showSectionTime = it); applied++
                } ?: warnings.add("无效布尔值：$value")
                "header-font-size" -> parseNumber(value.removeSuffix("sp"))?.let {
                    sheet = sheet.copy(headerFontSizeSp = it.roundToInt().coerceIn(9, 15)); applied++
                } ?: warnings.add("无效表头字号：$value")
                "off-week-opacity" -> parseNumber(value)?.let {
                    sheet = sheet.copy(nonCurrentWeekOpacity = it.coerceIn(0.15f, 0.85f)); applied++
                } ?: warnings.add("无效非本周不透明度：$value")
                "card-center-h" -> parseBool(value)?.let {
                    sheet = sheet.copy(cardTextCenterH = it); applied++
                } ?: warnings.add("无效布尔值：$value")
                "card-center-v" -> parseBool(value)?.let {
                    sheet = sheet.copy(cardTextCenterV = it); applied++
                } ?: warnings.add("无效布尔值：$value")
                "show-time" -> parseBool(value)?.let {
                    sheet = sheet.copy(showTimeOnCard = it); applied++
                } ?: warnings.add("无效布尔值：$value")
                "location-at-prefix" -> parseBool(value)?.let {
                    sheet = sheet.copy(showLocationAtPrefix = it); applied++
                } ?: warnings.add("无效布尔值：$value")
                "show-note" -> parseBool(value)?.let {
                    sheet = sheet.copy(showNoteOnCard = it); applied++
                } ?: warnings.add("无效布尔值：$value")
                "dashed-border" -> parseBool(value)?.let {
                    sheet = sheet.copy(dashedCardBorder = it); applied++
                } ?: warnings.add("无效布尔值：$value")
                "border-use-course-color" -> parseBool(value)?.let {
                    sheet = sheet.copy(cardBorderUseCourseColor = it); applied++
                } ?: warnings.add("无效布尔值：$value")
                "palette" -> {
                    val colors = value.split(',').mapNotNull { normalizeHex(it) }
                    if (colors.isNotEmpty()) {
                        sheet = sheet.copy(paletteHexes = colors); applied++
                    } else {
                        warnings.add("色板中无有效色值：$value")
                    }
                }
                else -> warnings.add("未知属性：--$key")
            }
        }
        return CssParseResult(sheet = sheet, appliedCount = applied, warnings = warnings)
    }

    private fun parseNumber(raw: String): Float? =
        raw.trim().removeSuffix("dp").removeSuffix("px").trim().toFloatOrNull()

    private fun parseBool(raw: String): Boolean? = when (raw.trim().lowercase()) {
        "true", "1", "yes", "on" -> true
        "false", "0", "no", "off" -> false
        else -> null
    }
}
