package com.glintschedule.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Custom thin-line minimalist geometric icon set for 琉课 (GlintSchedule).
 * Uniform 24dp viewport, 1.7f rounded stroke caps & joins, zero stock Material Design fill look.
 */
object GlintIcons {
    private val stroke = SolidColor(Color.Black)

    private inline fun lineIcon(
        name: String,
        strokeWidth: Float = 1.75f,
        block: ImageVector.Builder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = "Glint.$name",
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

    // ---- Bottom Dock (4) ----

    /** Minimalist rounded timetable grid with top binding ticks. */
    val Schedule: ImageVector by lazy {
        lineIcon("Schedule") {
            strokePath {
                // Rounded outer frame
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
                // Top binding ticks
                moveTo(8f, 2.8f)
                lineTo(8f, 6.2f)
                moveTo(16f, 2.8f)
                lineTo(16f, 6.2f)
                // Header divider
                moveTo(3.5f, 9.5f)
                lineTo(20.5f, 9.5f)
                // Inner timetable bars
                moveTo(7.5f, 13.5f)
                lineTo(11f, 13.5f)
                moveTo(14f, 13.5f)
                lineTo(16.5f, 13.5f)
                moveTo(7.5f, 16.8f)
                lineTo(13f, 16.8f)
            }
        }
    }

    /** Sleek rounded checklist note card (replaces Material's filled CheckCircle "对"). */
    val Tasks: ImageVector by lazy {
        lineIcon("Tasks") {
            strokePath {
                // Outer rounded card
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
                // Minimal tick + line 1
                moveTo(7.6f, 9.4f)
                lineTo(9.1f, 10.9f)
                lineTo(11.4f, 8.2f)
                moveTo(13.6f, 9.6f)
                lineTo(16.6f, 9.6f)
                // Line 2
                moveTo(7.8f, 14.8f)
                lineTo(16.6f, 14.8f)
            }
        }
    }

    /** Crisp geometric 4-point spark prism + tiny satellite star. */
    val Automation: ImageVector by lazy {
        lineIcon("Automation") {
            strokePath {
                moveTo(11f, 3.5f)
                quadTo(11.6f, 10.4f, 18.5f, 11f)
                quadTo(11.6f, 11.6f, 11f, 18.5f)
                quadTo(10.4f, 11.6f, 3.5f, 11f)
                quadTo(10.4f, 10.4f, 11f, 3.5f)
                close()
                // Secondary small cross spark
                moveTo(18.5f, 15.8f)
                lineTo(18.5f, 19.6f)
                moveTo(16.6f, 17.7f)
                lineTo(20.4f, 17.7f)
            }
        }
    }

    /** Minimalist 3-bar horizontal sliders with circular knobs. */
    val Settings: ImageVector by lazy {
        lineIcon("Settings") {
            strokePath {
                // Row 1
                moveTo(4f, 6.5f)
                lineTo(7.2f, 6.5f)
                moveTo(11.2f, 6.5f)
                lineTo(20f, 6.5f)
                moveTo(11.2f, 6.5f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 7.2f, 6.5f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 11.2f, 6.5f)
                // Row 2
                moveTo(4f, 12f)
                lineTo(13.2f, 12f)
                moveTo(17.2f, 12f)
                lineTo(20f, 12f)
                moveTo(17.2f, 12f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 13.2f, 12f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 17.2f, 12f)
                // Row 3
                moveTo(4f, 17.5f)
                lineTo(8.8f, 17.5f)
                moveTo(12.8f, 17.5f)
                lineTo(20f, 17.5f)
                moveTo(12.8f, 17.5f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 8.8f, 17.5f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 12.8f, 17.5f)
            }
        }
    }

    // ---- Navigation & Common Actions ----

    val Back: ImageVector by lazy {
        lineIcon("Back") {
            strokePath {
                moveTo(14.5f, 5.5f)
                lineTo(8f, 12f)
                lineTo(14.5f, 18.5f)
            }
        }
    }

    val ChevronDown: ImageVector by lazy {
        lineIcon("ChevronDown") {
            strokePath {
                moveTo(6.5f, 9.5f)
                lineTo(12f, 15f)
                lineTo(17.5f, 9.5f)
            }
        }
    }

    val ChevronUp: ImageVector by lazy {
        lineIcon("ChevronUp") {
            strokePath {
                moveTo(6.5f, 14.5f)
                lineTo(12f, 9f)
                lineTo(17.5f, 14.5f)
            }
        }
    }

    val ChevronLeft: ImageVector by lazy {
        lineIcon("ChevronLeft") {
            strokePath {
                moveTo(14.5f, 6.5f)
                lineTo(9f, 12f)
                lineTo(14.5f, 17.5f)
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        lineIcon("ChevronRight") {
            strokePath {
                moveTo(9.5f, 6.5f)
                lineTo(15f, 12f)
                lineTo(9.5f, 17.5f)
            }
        }
    }

    val Close: ImageVector by lazy {
        lineIcon("Close") {
            strokePath {
                moveTo(6.5f, 6.5f)
                lineTo(17.5f, 17.5f)
                moveTo(17.5f, 6.5f)
                lineTo(6.5f, 17.5f)
            }
        }
    }

    val Plus: ImageVector by lazy {
        lineIcon("Plus", strokeWidth = 1.9f) {
            strokePath(strokeWidth = 1.9f) {
                moveTo(12f, 5f)
                lineTo(12f, 19f)
                moveTo(5f, 12f)
                lineTo(19f, 12f)
            }
        }
    }

    /** Clean tray + down arrow (import from school / file). */
    val Import: ImageVector by lazy {
        lineIcon("Import") {
            strokePath {
                moveTo(12f, 3.8f)
                lineTo(12f, 14.5f)
                moveTo(8f, 10.8f)
                lineTo(12f, 14.8f)
                lineTo(16f, 10.8f)
                moveTo(4.2f, 14.5f)
                lineTo(4.2f, 17.8f)
                quadTo(4.2f, 19.8f, 6.2f, 19.8f)
                lineTo(17.8f, 19.8f)
                quadTo(19.8f, 19.8f, 19.8f, 17.8f)
                lineTo(19.8f, 14.5f)
            }
        }
    }

    val Swap: ImageVector by lazy {
        lineIcon("Swap") {
            strokePath {
                moveTo(4.5f, 8.8f)
                lineTo(19.2f, 8.8f)
                moveTo(15.6f, 5.4f)
                lineTo(19.2f, 8.8f)
                lineTo(15.6f, 12.2f)
                moveTo(19.5f, 15.2f)
                lineTo(4.8f, 15.2f)
                moveTo(8.4f, 11.8f)
                lineTo(4.8f, 15.2f)
                lineTo(8.4f, 18.6f)
            }
        }
    }

    val DayView: ImageVector by lazy {
        lineIcon("DayView") {
            strokePath {
                moveTo(5.5f, 4.5f)
                lineTo(18.5f, 4.5f)
                quadTo(20f, 4.5f, 20f, 6f)
                lineTo(20f, 9f)
                quadTo(20f, 10.5f, 18.5f, 10.5f)
                lineTo(5.5f, 10.5f)
                quadTo(4f, 10.5f, 4f, 9f)
                lineTo(4f, 6f)
                quadTo(4f, 4.5f, 5.5f, 4.5f)
                close()
                moveTo(5.5f, 13.5f)
                lineTo(18.5f, 13.5f)
                quadTo(20f, 13.5f, 20f, 15f)
                lineTo(20f, 18f)
                quadTo(20f, 19.5f, 18.5f, 19.5f)
                lineTo(5.5f, 19.5f)
                quadTo(4f, 19.5f, 4f, 18f)
                lineTo(4f, 15f)
                quadTo(4f, 13.5f, 5.5f, 13.5f)
                close()
            }
        }
    }

    val WeekView: ImageVector by lazy {
        lineIcon("WeekView") {
            strokePath {
                moveTo(5.5f, 4.5f)
                lineTo(18.5f, 4.5f)
                quadTo(20.5f, 4.5f, 20.5f, 6.5f)
                lineTo(20.5f, 17.5f)
                quadTo(20.5f, 19.5f, 18.5f, 19.5f)
                lineTo(5.5f, 19.5f)
                quadTo(3.5f, 19.5f, 3.5f, 17.5f)
                lineTo(3.5f, 6.5f)
                quadTo(3.5f, 4.5f, 5.5f, 4.5f)
                close()
                moveTo(9.2f, 4.5f)
                lineTo(9.2f, 19.5f)
                moveTo(14.8f, 4.5f)
                lineTo(14.8f, 19.5f)
            }
        }
    }

    val Calendar: ImageVector by lazy {
        lineIcon("Calendar") {
            strokePath {
                moveTo(5.5f, 5f)
                lineTo(18.5f, 5f)
                quadTo(20.5f, 5f, 20.5f, 7f)
                lineTo(20.5f, 18.5f)
                quadTo(20.5f, 20.5f, 18.5f, 20.5f)
                lineTo(5.5f, 20.5f)
                quadTo(3.5f, 20.5f, 3.5f, 18.5f)
                lineTo(3.5f, 7f)
                quadTo(3.5f, 5f, 5.5f, 5f)
                close()
                moveTo(8f, 3f)
                lineTo(8f, 6.5f)
                moveTo(16f, 3f)
                lineTo(16f, 6.5f)
                moveTo(3.5f, 9.8f)
                lineTo(20.5f, 9.8f)
            }
            dot(8.5f, 14f, 0.9f)
            dot(12f, 14f, 0.9f)
            dot(15.5f, 14f, 0.9f)
            dot(8.5f, 17.2f, 0.9f)
            dot(12f, 17.2f, 0.9f)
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
                moveTo(13.8f, 6.5f)
                lineTo(17.5f, 10.2f)
            }
        }
    }

    val Trash: ImageVector by lazy {
        lineIcon("Trash") {
            strokePath {
                moveTo(4.2f, 6.8f)
                lineTo(19.8f, 6.8f)
                moveTo(9f, 6.8f)
                lineTo(9f, 4.8f)
                quadTo(9f, 3.8f, 10f, 3.8f)
                lineTo(14f, 3.8f)
                quadTo(15f, 3.8f, 15f, 4.8f)
                lineTo(15f, 6.8f)
                moveTo(6.2f, 6.8f)
                lineTo(7.1f, 18.6f)
                quadTo(7.3f, 20.2f, 8.9f, 20.2f)
                lineTo(15.1f, 20.2f)
                quadTo(16.7f, 20.2f, 16.9f, 18.6f)
                lineTo(17.8f, 6.8f)
                moveTo(10.2f, 10.8f)
                lineTo(10.5f, 16.4f)
                moveTo(13.8f, 10.8f)
                lineTo(13.5f, 16.4f)
            }
        }
    }

    val Clock: ImageVector by lazy {
        lineIcon("Clock") {
            strokePath {
                moveTo(20.5f, 12f)
                arcTo(8.5f, 8.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 3.5f, 12f)
                arcTo(8.5f, 8.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 20.5f, 12f)
                moveTo(12f, 7.2f)
                lineTo(12f, 12.2f)
                lineTo(15.4f, 14.2f)
            }
        }
    }

    val Location: ImageVector by lazy {
        lineIcon("Location") {
            strokePath {
                moveTo(12f, 20.5f)
                curveTo(12f, 20.5f, 5.5f, 14.8f, 5.5f, 10f)
                arcTo(6.5f, 6.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 18.5f, 10f)
                curveTo(18.5f, 14.8f, 12f, 20.5f, 12f, 20.5f)
                close()
                moveTo(14.3f, 10f)
                arcTo(2.3f, 2.3f, 0f, isMoreThanHalf = true, isPositiveArc = true, 9.7f, 10f)
                arcTo(2.3f, 2.3f, 0f, isMoreThanHalf = true, isPositiveArc = true, 14.3f, 10f)
            }
        }
    }

    val Person: ImageVector by lazy {
        lineIcon("Person") {
            strokePath {
                moveTo(15.6f, 8f)
                arcTo(3.6f, 3.6f, 0f, isMoreThanHalf = true, isPositiveArc = true, 8.4f, 8f)
                arcTo(3.6f, 3.6f, 0f, isMoreThanHalf = true, isPositiveArc = true, 15.6f, 8f)
                moveTo(4.8f, 19.6f)
                curveTo(4.8f, 15.8f, 8f, 13.8f, 12f, 13.8f)
                curveTo(16f, 13.8f, 19.2f, 15.8f, 19.2f, 19.6f)
            }
        }
    }

    val Check: ImageVector by lazy {
        lineIcon("Check", strokeWidth = 2.0f) {
            strokePath(strokeWidth = 2.0f) {
                moveTo(5f, 12.6f)
                lineTo(9.6f, 17.2f)
                lineTo(19f, 7.2f)
            }
        }
    }

    /** Clean thin-line circle with crisp inner check mark (replaces filled MD CheckCircle & ✅). */
    val CheckCircle: ImageVector by lazy {
        lineIcon("CheckCircle") {
            strokePath {
                moveTo(20.4f, 12f)
                arcTo(8.4f, 8.4f, 0f, isMoreThanHalf = true, isPositiveArc = true, 3.6f, 12f)
                arcTo(8.4f, 8.4f, 0f, isMoreThanHalf = true, isPositiveArc = true, 20.4f, 12f)
                moveTo(8.2f, 12.3f)
                lineTo(10.8f, 14.9f)
                lineTo(15.9f, 9.4f)
            }
        }
    }

    /** Minimalist rounded warning triangle outline. */
    val WarningTriangle: ImageVector by lazy {
        lineIcon("WarningTriangle") {
            strokePath {
                moveTo(10.7f, 4.7f)
                lineTo(3.6f, 17.5f)
                quadTo(2.9f, 19.2f, 4.8f, 19.2f)
                lineTo(19.2f, 19.2f)
                quadTo(21.1f, 19.2f, 20.4f, 17.5f)
                lineTo(13.3f, 4.7f)
                quadTo(12f, 2.7f, 10.7f, 4.7f)
                close()
                moveTo(12f, 9.4f)
                lineTo(12f, 13.6f)
            }
            dot(12f, 16.4f, 0.9f)
        }
    }

    val CheckBoxEmpty: ImageVector by lazy {
        lineIcon("CheckBoxEmpty") {
            strokePath {
                moveTo(7.5f, 4f)
                lineTo(16.5f, 4f)
                quadTo(20f, 4f, 20f, 7.5f)
                lineTo(20f, 16.5f)
                quadTo(20f, 20f, 16.5f, 20f)
                lineTo(7.5f, 20f)
                quadTo(4f, 20f, 4f, 16.5f)
                lineTo(4f, 7.5f)
                quadTo(4f, 4f, 7.5f, 4f)
                close()
            }
        }
    }

    val CheckBoxChecked: ImageVector by lazy {
        lineIcon("CheckBoxChecked") {
            strokePath {
                moveTo(7.5f, 4f)
                lineTo(16.5f, 4f)
                quadTo(20f, 4f, 20f, 7.5f)
                lineTo(20f, 16.5f)
                quadTo(20f, 20f, 16.5f, 20f)
                lineTo(7.5f, 20f)
                quadTo(4f, 20f, 4f, 16.5f)
                lineTo(4f, 7.5f)
                quadTo(4f, 4f, 7.5f, 4f)
                close()
                moveTo(7.8f, 12.2f)
                lineTo(10.8f, 15.2f)
                lineTo(16.4f, 9f)
            }
        }
    }

    val Palette: ImageVector by lazy {
        lineIcon("Palette") {
            strokePath {
                moveTo(12f, 3.6f)
                arcTo(8.4f, 8.4f, 0f, isMoreThanHalf = true, isPositiveArc = false, 20.4f, 12f)
                curveTo(20.4f, 10f, 18.7f, 9.6f, 17.5f, 10.1f)
                curveTo(16.4f, 10.5f, 15.2f, 10.2f, 15f, 9f)
                curveTo(14.8f, 7.8f, 15.6f, 6.2f, 14.5f, 4.7f)
                curveTo(13.8f, 3.9f, 12.9f, 3.6f, 12f, 3.6f)
                close()
            }
            dot(8.2f, 10.2f, 1.0f)
            dot(10.5f, 7.2f, 1.0f)
            dot(7.8f, 14.2f, 1.0f)
            dot(11.6f, 16.8f, 1.0f)
        }
    }

    val Bell: ImageVector by lazy {
        lineIcon("Bell") {
            strokePath {
                moveTo(6.2f, 15.8f)
                lineTo(6.2f, 10.4f)
                arcTo(5.8f, 5.8f, 0f, isMoreThanHalf = true, isPositiveArc = true, 17.8f, 10.4f)
                lineTo(17.8f, 15.8f)
                lineTo(19.6f, 17.5f)
                lineTo(4.4f, 17.5f)
                close()
                moveTo(10f, 17.5f)
                arcTo(2f, 2f, 0f, isMoreThanHalf = false, isPositiveArc = false, 14f, 17.5f)
            }
        }
    }

    val Moon: ImageVector by lazy {
        lineIcon("Moon") {
            strokePath {
                moveTo(18.6f, 14.6f)
                arcTo(7.4f, 7.4f, 0f, isMoreThanHalf = true, isPositiveArc = true, 9.4f, 5.4f)
                arcTo(5.9f, 5.9f, 0f, isMoreThanHalf = false, isPositiveArc = false, 18.6f, 14.6f)
                close()
            }
        }
    }

    val Widget: ImageVector by lazy {
        lineIcon("Widget") {
            strokePath {
                moveTo(7.5f, 3.5f)
                lineTo(16.5f, 3.5f)
                quadTo(18.5f, 3.5f, 18.5f, 5.5f)
                lineTo(18.5f, 18.5f)
                quadTo(18.5f, 20.5f, 16.5f, 20.5f)
                lineTo(7.5f, 20.5f)
                quadTo(5.5f, 20.5f, 5.5f, 18.5f)
                lineTo(5.5f, 5.5f)
                quadTo(5.5f, 3.5f, 7.5f, 3.5f)
                close()
                moveTo(8.5f, 7.2f)
                lineTo(15.5f, 7.2f)
                lineTo(15.5f, 11.4f)
                lineTo(8.5f, 11.4f)
                close()
                moveTo(8.5f, 14.8f)
                lineTo(11.5f, 14.8f)
                moveTo(10.8f, 17.6f)
                lineTo(13.2f, 17.6f)
            }
        }
    }

    val BoxArchive: ImageVector by lazy {
        lineIcon("BoxArchive") {
            strokePath {
                moveTo(4f, 5.2f)
                lineTo(20f, 5.2f)
                lineTo(20f, 8.8f)
                lineTo(4f, 8.8f)
                close()
                moveTo(5.4f, 8.8f)
                lineTo(5.4f, 18.2f)
                quadTo(5.4f, 19.8f, 7f, 19.8f)
                lineTo(17f, 19.8f)
                quadTo(18.6f, 19.8f, 18.6f, 18.2f)
                lineTo(18.6f, 8.8f)
                moveTo(9.8f, 12.6f)
                lineTo(14.2f, 12.6f)
            }
        }
    }

    val Shield: ImageVector by lazy {
        lineIcon("Shield") {
            strokePath {
                moveTo(12f, 3.4f)
                lineTo(19f, 6.2f)
                lineTo(19f, 11.6f)
                curveTo(19f, 16.2f, 15.8f, 19.2f, 12f, 20.6f)
                curveTo(8.2f, 19.2f, 5f, 16.2f, 5f, 11.6f)
                lineTo(5f, 6.2f)
                close()
                moveTo(9f, 12.1f)
                lineTo(11.1f, 14.2f)
                lineTo(15.2f, 9.8f)
            }
        }
    }

    val Update: ImageVector by lazy {
        lineIcon("Update") {
            strokePath {
                moveTo(19.2f, 10.5f)
                arcTo(7.4f, 7.4f, 0f, isMoreThanHalf = false, isPositiveArc = false, 6.8f, 6.9f)
                lineTo(4.6f, 9f)
                moveTo(4.6f, 5f)
                lineTo(4.6f, 9f)
                lineTo(8.6f, 9f)
                moveTo(4.8f, 13.5f)
                arcTo(7.4f, 7.4f, 0f, isMoreThanHalf = false, isPositiveArc = false, 17.2f, 17.1f)
                lineTo(19.4f, 15f)
                moveTo(19.4f, 19f)
                lineTo(19.4f, 15f)
                lineTo(15.4f, 15f)
            }
        }
    }

    val ExternalLink: ImageVector by lazy {
        lineIcon("ExternalLink") {
            strokePath {
                moveTo(14f, 4.5f)
                lineTo(19.5f, 4.5f)
                lineTo(19.5f, 10f)
                moveTo(19.2f, 4.8f)
                lineTo(10.8f, 13.2f)
                moveTo(18f, 13.8f)
                lineTo(18f, 18f)
                quadTo(18f, 19.8f, 16.2f, 19.8f)
                lineTo(6f, 19.8f)
                quadTo(4.2f, 19.8f, 4.2f, 18f)
                lineTo(4.2f, 7.8f)
                quadTo(4.2f, 6f, 6f, 6f)
                lineTo(10.2f, 6f)
            }
        }
    }

    val Refresh: ImageVector by lazy {
        lineIcon("Refresh") {
            strokePath {
                moveTo(19.2f, 12f)
                arcTo(7.2f, 7.2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 16.8f, 6.6f)
                lineTo(19f, 8.6f)
                moveTo(19f, 4.6f)
                lineTo(19f, 8.6f)
                lineTo(15f, 8.6f)
            }
        }
    }

    val EventOff: ImageVector by lazy {
        lineIcon("EventOff") {
            strokePath {
                moveTo(5.5f, 5f)
                lineTo(18.5f, 5f)
                quadTo(20.5f, 5f, 20.5f, 7f)
                lineTo(20.5f, 18.5f)
                quadTo(20.5f, 20.5f, 18.5f, 20.5f)
                lineTo(5.5f, 20.5f)
                quadTo(3.5f, 20.5f, 3.5f, 18.5f)
                lineTo(3.5f, 7f)
                quadTo(3.5f, 5f, 5.5f, 5f)
                close()
                moveTo(8f, 3f)
                lineTo(8f, 6.5f)
                moveTo(16f, 3f)
                lineTo(16f, 6.5f)
                moveTo(3.5f, 9.6f)
                lineTo(20.5f, 9.6f)
                moveTo(9.8f, 13f)
                lineTo(14.2f, 17.4f)
                moveTo(14.2f, 13f)
                lineTo(9.8f, 17.4f)
            }
        }
    }

    val ExamDoc: ImageVector by lazy {
        lineIcon("ExamDoc") {
            strokePath {
                moveTo(6.5f, 3.8f)
                lineTo(15f, 3.8f)
                lineTo(19f, 7.8f)
                lineTo(19f, 18.2f)
                quadTo(19f, 20.2f, 17f, 20.2f)
                lineTo(6.5f, 20.2f)
                quadTo(4.5f, 20.2f, 4.5f, 18.2f)
                lineTo(4.5f, 5.8f)
                quadTo(4.5f, 3.8f, 6.5f, 3.8f)
                close()
                moveTo(14.5f, 3.8f)
                lineTo(14.5f, 8.2f)
                lineTo(19f, 8.2f)
                moveTo(8f, 12.2f)
                lineTo(15.2f, 12.2f)
                moveTo(8f, 15.8f)
                lineTo(12.6f, 15.8f)
            }
        }
    }

    val Copy: ImageVector by lazy {
        lineIcon("Copy") {
            strokePath {
                moveTo(9.5f, 8f)
                lineTo(17.5f, 8f)
                quadTo(19.5f, 8f, 19.5f, 10f)
                lineTo(19.5f, 18f)
                quadTo(19.5f, 20f, 17.5f, 20f)
                lineTo(9.5f, 20f)
                quadTo(7.5f, 20f, 7.5f, 18f)
                lineTo(7.5f, 10f)
                quadTo(7.5f, 8f, 9.5f, 8f)
                close()
                moveTo(15.5f, 8f)
                lineTo(15.5f, 5.8f)
                quadTo(15.5f, 4f, 13.7f, 4f)
                lineTo(6.2f, 4f)
                quadTo(4.5f, 4f, 4.5f, 5.8f)
                lineTo(4.5f, 13.8f)
                quadTo(4.5f, 15.5f, 6.2f, 15.5f)
                lineTo(7.5f, 15.5f)
            }
        }
    }

    val Sweep: ImageVector by lazy {
        lineIcon("Sweep") {
            strokePath {
                moveTo(4f, 8f)
                lineTo(13.5f, 8f)
                moveTo(4f, 12.5f)
                lineTo(11.5f, 12.5f)
                moveTo(4f, 17f)
                lineTo(9.5f, 17f)
                moveTo(14.5f, 11.5f)
                lineTo(19.5f, 16.5f)
                moveTo(19.5f, 11.5f)
                lineTo(14.5f, 16.5f)
            }
        }
    }

    val Play: ImageVector by lazy {
        lineIcon("Play") {
            strokePath {
                moveTo(7.5f, 5.4f)
                lineTo(18.5f, 12f)
                lineTo(7.5f, 18.6f)
                close()
            }
        }
    }

    val ImageFrame: ImageVector by lazy {
        lineIcon("ImageFrame") {
            strokePath {
                moveTo(5.5f, 4.5f)
                lineTo(18.5f, 4.5f)
                quadTo(20.5f, 4.5f, 20.5f, 6.5f)
                lineTo(20.5f, 17.5f)
                quadTo(20.5f, 19.5f, 18.5f, 19.5f)
                lineTo(5.5f, 19.5f)
                quadTo(3.5f, 19.5f, 3.5f, 17.5f)
                lineTo(3.5f, 6.5f)
                quadTo(3.5f, 4.5f, 5.5f, 4.5f)
                close()
                moveTo(4f, 16.2f)
                lineTo(8.8f, 11.5f)
                lineTo(13.2f, 15.8f)
                lineTo(16f, 13.2f)
                lineTo(20f, 17f)
            }
            dot(15.2f, 8.6f, 1.3f)
        }
    }

    val VideoFrame: ImageVector by lazy {
        lineIcon("VideoFrame") {
            strokePath {
                moveTo(5f, 6f)
                lineTo(14f, 6f)
                quadTo(15.8f, 6f, 15.8f, 7.8f)
                lineTo(15.8f, 16.2f)
                quadTo(15.8f, 18f, 14f, 18f)
                lineTo(5f, 18f)
                quadTo(3.2f, 18f, 3.2f, 16.2f)
                lineTo(3.2f, 7.8f)
                quadTo(3.2f, 6f, 5f, 6f)
                close()
                moveTo(15.8f, 10.2f)
                lineTo(20.5f, 7.5f)
                lineTo(20.5f, 16.5f)
                lineTo(15.8f, 13.8f)
            }
        }
    }

    val Code: ImageVector by lazy {
        lineIcon("Code") {
            strokePath {
                moveTo(8.5f, 7.5f)
                lineTo(4f, 12f)
                lineTo(8.5f, 16.5f)
                moveTo(15.5f, 7.5f)
                lineTo(20f, 12f)
                lineTo(15.5f, 16.5f)
                moveTo(13.4f, 5.5f)
                lineTo(10.6f, 18.5f)
            }
        }
    }

    val Sparkles: ImageVector by lazy {
        lineIcon("Sparkles") {
            strokePath {
                moveTo(10.5f, 3.8f)
                quadTo(11.3f, 9.7f, 17.2f, 10.5f)
                quadTo(11.3f, 11.3f, 10.5f, 17.2f)
                quadTo(9.7f, 11.3f, 3.8f, 10.5f)
                quadTo(9.7f, 9.7f, 10.5f, 3.8f)
                close()
                moveTo(18f, 14.5f)
                quadTo(18.3f, 16.9f, 20.7f, 17.2f)
                quadTo(18.3f, 17.5f, 18f, 19.9f)
                quadTo(17.7f, 17.5f, 15.3f, 17.2f)
                quadTo(17.7f, 16.9f, 18f, 14.5f)
                close()
            }
        }
    }

    val Server: ImageVector by lazy {
        lineIcon("Server") {
            strokePath {
                moveTo(5.5f, 4.5f)
                lineTo(18.5f, 4.5f)
                quadTo(20f, 4.5f, 20f, 6f)
                lineTo(20f, 9.5f)
                quadTo(20f, 11f, 18.5f, 11f)
                lineTo(5.5f, 11f)
                quadTo(4f, 11f, 4f, 9.5f)
                lineTo(4f, 6f)
                quadTo(4f, 4.5f, 5.5f, 4.5f)
                close()
                moveTo(5.5f, 13.5f)
                lineTo(18.5f, 13.5f)
                quadTo(20f, 13.5f, 20f, 15f)
                lineTo(20f, 18.5f)
                quadTo(20f, 20f, 18.5f, 20f)
                lineTo(5.5f, 20f)
                quadTo(4f, 20f, 4f, 18.5f)
                lineTo(4f, 15f)
                quadTo(4f, 13.5f, 5.5f, 13.5f)
                close()
                moveTo(11f, 7.8f)
                lineTo(16.8f, 7.8f)
                moveTo(11f, 16.8f)
                lineTo(16.8f, 16.8f)
            }
            dot(7.8f, 7.8f, 0.9f)
            dot(7.8f, 16.8f, 0.9f)
        }
    }

    val Send: ImageVector by lazy {
        lineIcon("Send") {
            strokePath {
                moveTo(20.2f, 4.2f)
                lineTo(3.8f, 10.6f)
                lineTo(10.6f, 13.4f)
                lineTo(13.4f, 20.2f)
                close()
                moveTo(20.2f, 4.2f)
                lineTo(10.6f, 13.4f)
            }
        }
    }

    val Key: ImageVector by lazy {
        lineIcon("Key") {
            strokePath {
                moveTo(11.6f, 12.4f)
                arcTo(3.8f, 3.8f, 0f, isMoreThanHalf = true, isPositiveArc = true, 6.2f, 7f)
                arcTo(3.8f, 3.8f, 0f, isMoreThanHalf = true, isPositiveArc = true, 11.6f, 12.4f)
                moveTo(11.6f, 12.4f)
                lineTo(19.5f, 20.3f)
                moveTo(16.5f, 17.3f)
                lineTo(19f, 14.8f)
                moveTo(14.3f, 15.1f)
                lineTo(16.2f, 13.2f)
            }
        }
    }

    val Lock: ImageVector by lazy {
        lineIcon("Lock") {
            strokePath {
                moveTo(6.5f, 11f)
                lineTo(17.5f, 11f)
                quadTo(19.5f, 11f, 19.5f, 13f)
                lineTo(19.5f, 18.5f)
                quadTo(19.5f, 20.5f, 17.5f, 20.5f)
                lineTo(6.5f, 20.5f)
                quadTo(4.5f, 20.5f, 4.5f, 18.5f)
                lineTo(4.5f, 13f)
                quadTo(4.5f, 11f, 6.5f, 11f)
                close()
                moveTo(8.2f, 11f)
                lineTo(8.2f, 7.8f)
                arcTo(3.8f, 3.8f, 0f, isMoreThanHalf = false, isPositiveArc = true, 15.8f, 7.8f)
                lineTo(15.8f, 11f)
                moveTo(12f, 14.8f)
                lineTo(12f, 17f)
            }
        }
    }

    val Camera: ImageVector by lazy {
        lineIcon("Camera") {
            strokePath {
                moveTo(4f, 8.2f)
                lineTo(7.4f, 8.2f)
                lineTo(9.2f, 5.5f)
                lineTo(14.8f, 5.5f)
                lineTo(16.6f, 8.2f)
                lineTo(20f, 8.2f)
                quadTo(21.4f, 8.2f, 21.4f, 9.6f)
                lineTo(21.4f, 18.2f)
                quadTo(21.4f, 19.6f, 20f, 19.6f)
                lineTo(4f, 19.6f)
                quadTo(2.6f, 19.6f, 2.6f, 18.2f)
                lineTo(2.6f, 9.6f)
                quadTo(2.6f, 8.2f, 4f, 8.2f)
                close()
                moveTo(15.4f, 13.7f)
                arcTo(3.4f, 3.4f, 0f, isMoreThanHalf = true, isPositiveArc = true, 8.6f, 13.7f)
                arcTo(3.4f, 3.4f, 0f, isMoreThanHalf = true, isPositiveArc = true, 15.4f, 13.7f)
            }
        }
    }

    val Search: ImageVector by lazy {
        lineIcon("Search") {
            strokePath {
                moveTo(16.8f, 10.6f)
                arcTo(6.2f, 6.2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 4.4f, 10.6f)
                arcTo(6.2f, 6.2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 16.8f, 10.6f)
                moveTo(15.2f, 15.2f)
                lineTo(19.8f, 19.8f)
            }
        }
    }

    val Globe: ImageVector by lazy {
        lineIcon("Globe") {
            strokePath {
                moveTo(20.5f, 12f)
                arcTo(8.5f, 8.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 3.5f, 12f)
                arcTo(8.5f, 8.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 20.5f, 12f)
                moveTo(3.8f, 12f)
                lineTo(20.2f, 12f)
                moveTo(12f, 3.5f)
                curveTo(15f, 6.5f, 15f, 17.5f, 12f, 20.5f)
                curveTo(9f, 17.5f, 9f, 6.5f, 12f, 3.5f)
            }
        }
    }

    val Desktop: ImageVector by lazy {
        lineIcon("Desktop") {
            strokePath {
                moveTo(5f, 4.8f)
                lineTo(19f, 4.8f)
                quadTo(20.8f, 4.8f, 20.8f, 6.6f)
                lineTo(20.8f, 14.4f)
                quadTo(20.8f, 16.2f, 19f, 16.2f)
                lineTo(5f, 16.2f)
                quadTo(3.2f, 16.2f, 3.2f, 14.4f)
                lineTo(3.2f, 6.6f)
                quadTo(3.2f, 4.8f, 5f, 4.8f)
                close()
                moveTo(12f, 16.2f)
                lineTo(12f, 19.6f)
                moveTo(8.2f, 19.6f)
                lineTo(15.8f, 19.6f)
            }
        }
    }

    val Bug: ImageVector by lazy {
        lineIcon("Bug") {
            strokePath {
                moveTo(9f, 8.8f)
                lineTo(15f, 8.8f)
                curveTo(16.8f, 8.8f, 17.6f, 10.6f, 17.6f, 13.4f)
                curveTo(17.6f, 16.8f, 15.2f, 19.2f, 12f, 19.2f)
                curveTo(8.8f, 19.2f, 6.4f, 16.8f, 6.4f, 13.4f)
                curveTo(6.4f, 10.6f, 7.2f, 8.8f, 9f, 8.8f)
                close()
                moveTo(9.4f, 8.6f)
                curveTo(9.4f, 6.2f, 14.6f, 6.2f, 14.6f, 8.6f)
                moveTo(12f, 9.2f)
                lineTo(12f, 19f)
                moveTo(4f, 12.2f); lineTo(6.4f, 12.2f)
                moveTo(17.6f, 12.2f); lineTo(20f, 12.2f)
                moveTo(4.6f, 16.6f); lineTo(7.1f, 15.4f)
                moveTo(19.4f, 16.6f); lineTo(16.9f, 15.4f)
                moveTo(5.2f, 8.2f); lineTo(7.4f, 9.6f)
                moveTo(18.8f, 8.2f); lineTo(16.6f, 9.6f)
            }
        }
    }
}
