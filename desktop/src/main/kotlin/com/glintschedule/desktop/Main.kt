package com.glintschedule.desktop

import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.glintschedule.desktop.ui.DesktopApp
import com.glintschedule.desktop.ui.GlintBrandIconPainter
import java.awt.Dimension

fun main() = application {
    val state = rememberWindowState(width = 1260.dp, height = 820.dp)
    val appIcon = remember { GlintBrandIconPainter() }
    Window(
        onCloseRequest = ::exitApplication,
        title = "琉课 GlintSchedule — 桌面端",
        icon = appIcon,
        state = state
    ) {
        window.minimumSize = Dimension(940, 640)
        DesktopApp()
    }
}
