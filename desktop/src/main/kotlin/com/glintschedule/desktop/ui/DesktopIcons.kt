package com.glintschedule.desktop.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Custom thin-line minimalist geometric icon set for 琉课 Desktop.
 * Mirrors Android's GlintIcons (24dp viewport, 1.75f rounded strokes, zero stock Material icons).
 */
object DesktopGlintIcons {
    private val stroke = SolidColor(Color.Black)

    private inline fun lineIcon(
        name: String,
        block: ImageVector.Builder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = "DesktopGlint.$name",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply(block).build()

    private fun ImageVector.Builder.strokePath(
        strokeWidth: Float = 1.75f,
        block: PathBuilder.() -> Unit
    ) {
        path(
            fill = null,
            stroke = stroke,
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block
        )
    }

    private fun ImageVector.Builder.dot(cx: Float, cy: Float, r: Float = 1.0f) {
        path(fill = stroke) {
            moveTo(cx - r, cy)
            arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, cx + r, cy)
            arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, cx - r, cy)
            close()
        }
    }

    // ---- Navigation (5) ----

    val Schedule: ImageVector by lazy {
        lineIcon("Schedule") {
            strokePath {
                moveTo(5.5f, 4.5f)
                lineTo(18.5f, 4.5f)
                quadTo(20.5f, 4.5f, 20.5f, 6.5f)
                lineTo(20.5f, 18.5f)
                quadTo(20.5f, 20.5f, 18.5f, 20.5f)
                lineTo(5.5f, 20.5f)
                quadTo(3.5f, 20.5f, 3.5f, 18.5f)
                lineTo(3.5f, 6.5f)
                quadTo(3.5f, 4.5f, 5.5f, 4.5f)
                close()
                moveTo(8f, 2.8f); lineTo(8f, 6.2f)
                moveTo(16f, 2.8f); lineTo(16f, 6.2f)
                moveTo(3.5f, 9.5f); lineTo(20.5f, 9.5f)
                moveTo(7.5f, 13.5f); lineTo(11f, 13.5f)
                moveTo(14f, 13.5f); lineTo(16.5f, 13.5f)
                moveTo(7.5f, 16.8f); lineTo(13f, 16.8f)
            }
        }
    }

    val Tasks: ImageVector by lazy {
        lineIcon("Tasks") {
            strokePath {
                moveTo(6f, 3.8f)
                lineTo(18f, 3.8f)
                quadTo(20f, 3.8f, 20f, 5.8f)
                lineTo(20f, 18.2f)
                quadTo(20f, 20.2f, 18f, 20.2f)
                lineTo(6f, 20.2f)
                quadTo(4f, 20.2f, 4f, 18.2f)
                lineTo(4f, 5.8f)
                quadTo(4f, 3.8f, 6f, 3.8f)
                close()
                moveTo(7.6f, 9.4f); lineTo(9.1f, 10.9f); lineTo(11.4f, 8.2f)
                moveTo(13.6f, 9.6f); lineTo(16.6f, 9.6f)
                moveTo(7.8f, 14.8f); lineTo(16.6f, 14.8f)
            }
        }
    }

    val Sync: ImageVector by lazy {
        lineIcon("Sync") {
            strokePath {
                moveTo(4.5f, 8.8f); lineTo(19.2f, 8.8f)
                moveTo(15.6f, 5.4f); lineTo(19.2f, 8.8f); lineTo(15.6f, 12.2f)
                moveTo(19.5f, 15.2f); lineTo(4.8f, 15.2f)
                moveTo(8.4f, 11.8f); lineTo(4.8f, 15.2f); lineTo(8.4f, 18.6f)
            }
        }
    }

    val Sparkles: ImageVector by lazy {
        lineIcon("Sparkles") {
            strokePath {
                moveTo(11f, 3.5f)
                quadTo(11.6f, 10.4f, 18.5f, 11f)
                quadTo(11.6f, 11.6f, 11f, 18.5f)
                quadTo(10.4f, 11.6f, 3.5f, 11f)
                quadTo(10.4f, 10.4f, 11f, 3.5f)
                close()
                moveTo(18.5f, 15.8f); lineTo(18.5f, 19.6f)
                moveTo(16.6f, 17.7f); lineTo(20.4f, 17.7f)
            }
        }
    }

    val Settings: ImageVector by lazy {
        lineIcon("Settings") {
            strokePath {
                moveTo(4f, 6.5f); lineTo(7.2f, 6.5f)
                moveTo(11.2f, 6.5f); lineTo(20f, 6.5f)
                moveTo(11.2f, 6.5f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 7.2f, 6.5f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 11.2f, 6.5f)
                moveTo(4f, 12f); lineTo(13.2f, 12f)
                moveTo(17.2f, 12f); lineTo(20f, 12f)
                moveTo(17.2f, 12f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 13.2f, 12f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 17.2f, 12f)
                moveTo(4f, 17.5f); lineTo(8.8f, 17.5f)
                moveTo(12.8f, 17.5f); lineTo(20f, 17.5f)
                moveTo(12.8f, 17.5f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 8.8f, 17.5f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 12.8f, 17.5f)
            }
        }
    }

    // ---- Actions & Controls ----

    val ChevronLeft: ImageVector by lazy {
        lineIcon("ChevronLeft") {
            strokePath { moveTo(14.5f, 6.5f); lineTo(9f, 12f); lineTo(14.5f, 17.5f) }
        }
    }

    val ChevronRight: ImageVector by lazy {
        lineIcon("ChevronRight") {
            strokePath { moveTo(9.5f, 6.5f); lineTo(15f, 12f); lineTo(9.5f, 17.5f) }
        }
    }

    val Plus: ImageVector by lazy {
        lineIcon("Plus") {
            strokePath(strokeWidth = 1.9f) {
                moveTo(12f, 5f); lineTo(12f, 19f)
                moveTo(5f, 12f); lineTo(19f, 12f)
            }
        }
    }

    val Edit: ImageVector by lazy {
        lineIcon("Edit") {
            strokePath {
                moveTo(4.5f, 19.5f)
                lineTo(5.8f, 14.5f)
                lineTo(15.8f, 4.5f)
                quadTo(17.2f, 3.1f, 18.6f, 4.5f)
                lineTo(19.5f, 5.4f)
                quadTo(20.9f, 6.8f, 19.5f, 8.2f)
                lineTo(9.5f, 18.2f)
                close()
                moveTo(13.8f, 6.5f); lineTo(17.5f, 10.2f)
            }
        }
    }

    val Trash: ImageVector by lazy {
        lineIcon("Trash") {
            strokePath {
                moveTo(4.2f, 6.8f); lineTo(19.8f, 6.8f)
                moveTo(9f, 6.8f); lineTo(9f, 4.8f)
                quadTo(9f, 3.8f, 10f, 3.8f); lineTo(14f, 3.8f)
                quadTo(15f, 3.8f, 15f, 4.8f); lineTo(15f, 6.8f)
                moveTo(6.2f, 6.8f); lineTo(7.1f, 18.6f)
                quadTo(7.3f, 20.2f, 8.9f, 20.2f); lineTo(15.1f, 20.2f)
                quadTo(16.7f, 20.2f, 16.9f, 18.6f); lineTo(17.8f, 6.8f)
                moveTo(10.2f, 10.8f); lineTo(10.5f, 16.4f)
                moveTo(13.8f, 10.8f); lineTo(13.5f, 16.4f)
            }
        }
    }

    val Check: ImageVector by lazy {
        lineIcon("Check") {
            strokePath(strokeWidth = 2.0f) {
                moveTo(5f, 12.6f); lineTo(9.6f, 17.2f); lineTo(19f, 7.2f)
            }
        }
    }

    val CheckBoxEmpty: ImageVector by lazy {
        lineIcon("CheckBoxEmpty") {
            strokePath {
                moveTo(7f, 4.5f)
                lineTo(17f, 4.5f)
                quadTo(19.5f, 4.5f, 19.5f, 7f)
                lineTo(19.5f, 17f)
                quadTo(19.5f, 19.5f, 17f, 19.5f)
                lineTo(7f, 19.5f)
                quadTo(4.5f, 19.5f, 4.5f, 17f)
                lineTo(4.5f, 7f)
                quadTo(4.5f, 4.5f, 7f, 4.5f)
                close()
            }
        }
    }

    val CheckBoxChecked: ImageVector by lazy {
        lineIcon("CheckBoxChecked") {
            strokePath {
                moveTo(7f, 4.5f)
                lineTo(17f, 4.5f)
                quadTo(19.5f, 4.5f, 19.5f, 7f)
                lineTo(19.5f, 17f)
                quadTo(19.5f, 19.5f, 17f, 19.5f)
                lineTo(7f, 19.5f)
                quadTo(4.5f, 19.5f, 4.5f, 17f)
                lineTo(4.5f, 7f)
                quadTo(4.5f, 4.5f, 7f, 4.5f)
                close()
                moveTo(8.2f, 12.4f); lineTo(10.8f, 15.0f); lineTo(15.8f, 9.2f)
            }
        }
    }

    val Refresh: ImageVector by lazy {
        lineIcon("Refresh") {
            strokePath {
                moveTo(19.2f, 12f)
                arcTo(7.2f, 7.2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 16.5f, 6.4f)
                moveTo(16.6f, 3.6f); lineTo(16.6f, 7f); lineTo(20f, 7f)
            }
        }
    }

    val Send: ImageVector by lazy {
        lineIcon("Send") {
            strokePath {
                moveTo(20f, 4.2f)
                lineTo(3.8f, 10.6f)
                lineTo(10.4f, 13.6f)
                lineTo(13.4f, 20.2f)
                close()
                moveTo(20f, 4.2f); lineTo(10.4f, 13.6f)
            }
        }
    }

    val Shield: ImageVector by lazy {
        lineIcon("Shield") {
            strokePath {
                moveTo(12f, 3.4f)
                lineTo(19f, 6.2f)
                lineTo(19f, 11.8f)
                curveTo(19f, 16.2f, 15.8f, 19.2f, 12f, 20.6f)
                curveTo(8.2f, 19.2f, 5f, 16.2f, 5f, 11.8f)
                lineTo(5f, 6.2f)
                close()
                moveTo(9.2f, 12f); lineTo(11.2f, 14f); lineTo(15f, 9.8f)
            }
        }
    }

    val Warning: ImageVector by lazy {
        lineIcon("Warning") {
            strokePath {
                moveTo(10.6f, 4.8f)
                quadTo(12f, 2.8f, 13.4f, 4.8f)
                lineTo(20.1f, 16.8f)
                quadTo(21.2f, 18.8f, 19f, 19.2f)
                lineTo(5f, 19.2f)
                quadTo(2.8f, 18.8f, 3.9f, 16.8f)
                close()
                moveTo(12f, 9.4f); lineTo(12f, 13.6f)
            }
            dot(12f, 16.5f, 0.9f)
        }
    }

    val Folder: ImageVector by lazy {
        lineIcon("Folder") {
            strokePath {
                moveTo(4f, 7f)
                quadTo(4f, 5f, 6f, 5f)
                lineTo(9.5f, 5f)
                lineTo(11.5f, 7.5f)
                lineTo(18f, 7.5f)
                quadTo(20f, 7.5f, 20f, 9.5f)
                lineTo(20f, 17f)
                quadTo(20f, 19f, 18f, 19f)
                lineTo(6f, 19f)
                quadTo(4f, 19f, 4f, 17f)
                close()
            }
        }
    }

    val Download: ImageVector by lazy {
        lineIcon("Download") {
            strokePath {
                moveTo(12f, 3.8f); lineTo(12f, 14.5f)
                moveTo(8f, 10.8f); lineTo(12f, 14.8f); lineTo(16f, 10.8f)
                moveTo(4.2f, 14.5f); lineTo(4.2f, 17.8f)
                quadTo(4.2f, 19.8f, 6.2f, 19.8f); lineTo(17.8f, 19.8f)
                quadTo(19.8f, 19.8f, 19.8f, 17.8f); lineTo(19.8f, 14.5f)
            }
        }
    }

    val Upload: ImageVector by lazy {
        lineIcon("Upload") {
            strokePath {
                moveTo(12f, 14.8f); lineTo(12f, 4.2f)
                moveTo(8f, 7.8f); lineTo(12f, 3.8f); lineTo(16f, 7.8f)
                moveTo(4.2f, 14.5f); lineTo(4.2f, 17.8f)
                quadTo(4.2f, 19.8f, 6.2f, 19.8f); lineTo(17.8f, 19.8f)
                quadTo(19.8f, 19.8f, 19.8f, 17.8f); lineTo(19.8f, 14.5f)
            }
        }
    }

    val Memory: ImageVector by lazy {
        lineIcon("Memory") {
            strokePath {
                moveTo(6f, 4.5f)
                lineTo(18f, 4.5f)
                quadTo(19.5f, 4.5f, 19.5f, 6f)
                lineTo(19.5f, 19.5f)
                lineTo(12f, 15.2f)
                lineTo(4.5f, 19.5f)
                lineTo(4.5f, 6f)
                quadTo(4.5f, 4.5f, 6f, 4.5f)
                close()
            }
        }
    }

    val Compact: ImageVector by lazy {
        lineIcon("Compact") {
            strokePath {
                moveTo(5f, 5.5f); lineTo(19f, 5.5f)
                moveTo(5f, 18.5f); lineTo(19f, 18.5f)
                moveTo(12f, 8f); lineTo(12f, 16f)
                moveTo(9.4f, 10.6f); lineTo(12f, 8f); lineTo(14.6f, 10.6f)
                moveTo(9.4f, 13.4f); lineTo(12f, 16f); lineTo(14.6f, 13.4f)
            }
        }
    }

    val Moon: ImageVector by lazy {
        lineIcon("Moon") {
            strokePath {
                moveTo(18.2f, 14.8f)
                arcTo(7.2f, 7.2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 9.2f, 5.8f)
                arcTo(5.6f, 5.6f, 0f, isMoreThanHalf = false, isPositiveArc = false, 18.2f, 14.8f)
                close()
            }
        }
    }

    val Sun: ImageVector by lazy {
        lineIcon("Sun") {
            strokePath {
                moveTo(16f, 12f)
                arcTo(4f, 4f, 0f, isMoreThanHalf = true, isPositiveArc = true, 8f, 12f)
                arcTo(4f, 4f, 0f, isMoreThanHalf = true, isPositiveArc = true, 16f, 12f)
                moveTo(12f, 3.2f); lineTo(12f, 5.2f)
                moveTo(12f, 18.8f); lineTo(12f, 20.8f)
                moveTo(3.2f, 12f); lineTo(5.2f, 12f)
                moveTo(18.8f, 12f); lineTo(20.8f, 12f)
                moveTo(5.8f, 5.8f); lineTo(7.2f, 7.2f)
                moveTo(16.8f, 16.8f); lineTo(18.2f, 18.2f)
                moveTo(18.2f, 5.8f); lineTo(16.8f, 7.2f)
                moveTo(7.2f, 16.8f); lineTo(5.8f, 18.2f)
            }
        }
    }

    val Close: ImageVector by lazy {
        lineIcon("Close") {
            strokePath {
                moveTo(6.5f, 6.5f); lineTo(17.5f, 17.5f)
                moveTo(17.5f, 6.5f); lineTo(6.5f, 17.5f)
            }
        }
    }

    val Help: ImageVector by lazy {
        lineIcon("Help") {
            strokePath {
                moveTo(20.5f, 12f)
                arcTo(8.5f, 8.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 3.5f, 12f)
                arcTo(8.5f, 8.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 20.5f, 12f)
                moveTo(9.4f, 9.5f)
                curveTo(9.4f, 7.6f, 11f, 6.8f, 12.4f, 7f)
                curveTo(13.9f, 7.2f, 14.8f, 8.2f, 14.6f, 9.6f)
                curveTo(14.4f, 11f, 12f, 11.4f, 12f, 13.4f)
            }
            dot(12f, 16.6f, 0.9f)
        }
    }

    val Copy: ImageVector by lazy {
        lineIcon("Copy") {
            strokePath {
                moveTo(9.5f, 9f)
                lineTo(18f, 9f)
                quadTo(19.8f, 9f, 19.8f, 10.8f)
                lineTo(19.8f, 18.2f)
                quadTo(19.8f, 20f, 18f, 20f)
                lineTo(9.5f, 20f)
                quadTo(7.7f, 20f, 7.7f, 18.2f)
                lineTo(7.7f, 10.8f)
                quadTo(7.7f, 9f, 9.5f, 9f)
                close()
                moveTo(15.5f, 6.5f)
                lineTo(15.5f, 5.8f)
                quadTo(15.5f, 4f, 13.7f, 4f)
                lineTo(6f, 4f)
                quadTo(4.2f, 4f, 4.2f, 5.8f)
                lineTo(4.2f, 13.5f)
                quadTo(4.2f, 15.3f, 6f, 15.3f)
            }
        }
    }

    val Keyboard: ImageVector by lazy {
        lineIcon("Keyboard") {
            strokePath {
                moveTo(5f, 6.5f)
                lineTo(19f, 6.5f)
                quadTo(21f, 6.5f, 21f, 8.5f)
                lineTo(21f, 15.5f)
                quadTo(21f, 17.5f, 19f, 17.5f)
                lineTo(5f, 17.5f)
                quadTo(3f, 17.5f, 3f, 15.5f)
                lineTo(3f, 8.5f)
                quadTo(3f, 6.5f, 5f, 6.5f)
                close()
                moveTo(7f, 14.5f); lineTo(17f, 14.5f)
            }
            dot(6.8f, 10.3f, 0.85f)
            dot(10.2f, 10.3f, 0.85f)
            dot(13.8f, 10.3f, 0.85f)
            dot(17.2f, 10.3f, 0.85f)
        }
    }
}

/**
 * Brand app icon Painter matching Android's ic_launcher_foreground.xml:
 * blue-to-indigo squircle gradient + white frosted calendar card + 4 colored timetable blocks.
 */
class GlintBrandIconPainter : Painter() {
    override val intrinsicSize: Size = Size(128f, 128f)

    override fun DrawScope.onDraw() {
        val w = size.width
        val h = size.height
        val s = minOf(w, h)
        val ox = (w - s) * 0.5f
        val oy = (h - s) * 0.5f

        // Background squircle gradient
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF2563EB), Color(0xFF4F46E5)),
                start = Offset(ox, oy),
                end = Offset(ox + s, oy + s)
            ),
            topLeft = Offset(ox, oy),
            size = Size(s, s),
            cornerRadius = CornerRadius(s * 0.24f, s * 0.24f)
        )

        // Subtle top glass sheen
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                startY = oy,
                endY = oy + s * 0.45f
            ),
            topLeft = Offset(ox, oy),
            size = Size(s, s),
            cornerRadius = CornerRadius(s * 0.24f, s * 0.24f)
        )

        // Calendar card geometry (normalized to Android 108dp safe zone)
        val cardL = ox + s * 0.20f
        val cardT = oy + s * 0.24f
        val cardW = s * 0.60f
        val cardH = s * 0.56f
        val cardR = s * 0.085f

        // Soft drop shadow
        drawRoundRect(
            color = Color(0x380B1D47),
            topLeft = Offset(cardL, cardT + s * 0.025f),
            size = Size(cardW, cardH),
            cornerRadius = CornerRadius(cardR, cardR)
        )

        // Main white frosted body
        drawRoundRect(
            color = Color(0xFFF8FAFC),
            topLeft = Offset(cardL, cardT),
            size = Size(cardW, cardH),
            cornerRadius = CornerRadius(cardR, cardR)
        )

        // Header strip
        drawRoundRect(
            color = Color(0xFFDBEAFE),
            topLeft = Offset(cardL, cardT),
            size = Size(cardW, cardH * 0.24f),
            cornerRadius = CornerRadius(cardR, cardR)
        )
        drawRect(
            color = Color(0xFFDBEAFE),
            topLeft = Offset(cardL, cardT + cardH * 0.12f),
            size = Size(cardW, cardH * 0.13f)
        )

        // Two white binding pins
        val pinW = s * 0.068f
        val pinH = s * 0.115f
        val pinT = cardT - s * 0.055f
        val pinR = CornerRadius(s * 0.025f, s * 0.025f)
        drawRoundRect(color = Color.White, topLeft = Offset(cardL + cardW * 0.20f, pinT), size = Size(pinW, pinH), cornerRadius = pinR)
        drawRoundRect(color = Color.White, topLeft = Offset(cardL + cardW * 0.69f, pinT), size = Size(pinW, pinH), cornerRadius = pinR)

        // 4 colorful timetable blocks inside card
        val innerL = cardL + cardW * 0.10f
        val innerW = cardW * 0.80f
        val row1T = cardT + cardH * 0.36f
        val row1H = cardH * 0.25f
        val row2T = cardT + cardH * 0.69f
        val row2H = cardH * 0.18f
        val gap = cardW * 0.07f
        val blkR = CornerRadius(s * 0.032f, s * 0.032f)

        val b1W = innerW * 0.52f
        val b2W = innerW - b1W - gap
        drawRoundRect(color = Color(0xFF2563EB), topLeft = Offset(innerL, row1T), size = Size(b1W, row1H), cornerRadius = blkR)
        drawRoundRect(color = Color(0xFF10B981), topLeft = Offset(innerL + b1W + gap, row1T), size = Size(b2W, row1H), cornerRadius = blkR)

        val b3W = innerW * 0.64f
        val b4W = innerW - b3W - gap
        drawRoundRect(color = Color(0xFFF59E0B), topLeft = Offset(innerL, row2T), size = Size(b3W, row2H), cornerRadius = blkR)
        drawRoundRect(color = Color(0xFF8B5CF6), topLeft = Offset(innerL + b3W + gap, row2T), size = Size(b4W, row2H), cornerRadius = blkR)
    }
}
