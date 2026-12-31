package com.glintschedule.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeCssCodecTest {

    @Test
    fun roundTripPreservesAllThemeProperties() {
        val original = ThemeStyleSheet(
            accentHex = "#FF4D6D",
            canvasHex = "#F8F4F0",
            cardStyle = CourseCardStyle.SOFT,
            overlapMode = OverlapDisplayMode.SIDE_BY_SIDE,
            cardRadiusDp = 15,
            cardOpacity = 0.78f,
            cardGapDp = 3,
            rowHeightDp = 72,
            fontScale = 1.12f,
            showGridLines = false,
            showCardStripe = false,
            showTeacher = true,
            showLocation = true,
            wallpaperDimAlpha = 0.28f,
            paletteHexes = listOf("#112233", "#445566", "#778899"),
            showSaturday = false,
            showSunday = true,
            autoHideEmptyWeekend = true,
            showSectionTime = false,
            headerFontSizeSp = 13,
            nonCurrentWeekOpacity = 0.35f,
            cardTextCenterH = true,
            cardTextCenterV = true,
            showTimeOnCard = true,
            showLocationAtPrefix = true,
            showNoteOnCard = true,
            dashedCardBorder = true,
            cardBorderUseCourseColor = false
        )
        val css = ThemeCssCodec.toCss(original)
        val parsed = ThemeCssCodec.parseCss(css)
        assertTrue(parsed.warnings.isEmpty())
        assertEquals(original.accentHex, parsed.sheet.accentHex)
        assertEquals(original.canvasHex, parsed.sheet.canvasHex)
        assertEquals(original.cardStyle, parsed.sheet.cardStyle)
        assertEquals(original.overlapMode, parsed.sheet.overlapMode)
        assertEquals(original.cardRadiusDp, parsed.sheet.cardRadiusDp)
        assertEquals(original.cardOpacity, parsed.sheet.cardOpacity, 0.01f)
        assertEquals(original.cardGapDp, parsed.sheet.cardGapDp)
        assertEquals(original.rowHeightDp, parsed.sheet.rowHeightDp)
        assertEquals(original.fontScale, parsed.sheet.fontScale, 0.01f)
        assertEquals(original.showGridLines, parsed.sheet.showGridLines)
        assertEquals(original.showCardStripe, parsed.sheet.showCardStripe)
        assertEquals(original.showTeacher, parsed.sheet.showTeacher)
        assertEquals(original.showLocation, parsed.sheet.showLocation)
        assertEquals(original.wallpaperDimAlpha, parsed.sheet.wallpaperDimAlpha, 0.01f)
        assertEquals(original.paletteHexes, parsed.sheet.paletteHexes)
        assertEquals(original.showSaturday, parsed.sheet.showSaturday)
        assertEquals(original.showSunday, parsed.sheet.showSunday)
        assertEquals(original.autoHideEmptyWeekend, parsed.sheet.autoHideEmptyWeekend)
        assertEquals(original.showSectionTime, parsed.sheet.showSectionTime)
        assertEquals(original.headerFontSizeSp, parsed.sheet.headerFontSizeSp)
        assertEquals(original.nonCurrentWeekOpacity, parsed.sheet.nonCurrentWeekOpacity, 0.01f)
        assertEquals(original.cardTextCenterH, parsed.sheet.cardTextCenterH)
        assertEquals(original.cardTextCenterV, parsed.sheet.cardTextCenterV)
        assertEquals(original.showTimeOnCard, parsed.sheet.showTimeOnCard)
        assertEquals(original.showLocationAtPrefix, parsed.sheet.showLocationAtPrefix)
        assertEquals(original.showNoteOnCard, parsed.sheet.showNoteOnCard)
        assertEquals(original.dashedCardBorder, parsed.sheet.dashedCardBorder)
        assertEquals(original.cardBorderUseCourseColor, parsed.sheet.cardBorderUseCourseColor)
    }

    @Test
    fun parsesCommentsShortHexClampsAndReportsWarnings() {
        val css = """
            /* custom user theme */
            :root {
              --ACCENT: #09f;
              --canvas: auto;
              --card-style: outline;
              --card-radius: 99dp;
              --card-opacity: 0.05;
              --unknown-prop: abc;
              --palette: #f00, zzz, #00ff00;
            }
        """.trimIndent()
        val res = ThemeCssCodec.parseCss(css)
        assertEquals("#0099FF", res.sheet.accentHex)
        assertNull(res.sheet.canvasHex)
        assertEquals(CourseCardStyle.OUTLINE, res.sheet.cardStyle)
        assertEquals(18, res.sheet.cardRadiusDp) // clamped
        assertEquals(0.25f, res.sheet.cardOpacity, 0.001f) // clamped
        assertEquals(listOf("#FF0000", "#00FF00"), res.sheet.paletteHexes)
        assertTrue(res.warnings.any { it.contains("unknown-prop") })
    }

    @Test
    fun allCuratedPresetsSerializeCleanlyWithZeroWarnings() {
        ThemeCssCodec.PRESETS.forEach { preset ->
            val css = ThemeCssCodec.toCss(preset.sheet)
            val parsed = ThemeCssCodec.parseCss(css)
            assertTrue("Preset ${preset.name} had warnings: ${parsed.warnings}", parsed.warnings.isEmpty())
            assertEquals(preset.sheet.cardStyle, parsed.sheet.cardStyle)
        }
    }
}
