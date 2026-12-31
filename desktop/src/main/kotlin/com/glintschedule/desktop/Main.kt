package com.glintschedule.desktop

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.glintschedule.desktop.ui.DesktopApp
import java.awt.Dimension

fun main() = application {
    val state = rememberWindowState(width = 1240.dp, height = 800.dp)
    Window(
        onCloseRequest = ::exitApplication,
        title = "琉课 GlintSchedule — 桌面端",
        state = state
    ) {
        window.minimumSize = Dimension(920, 640)
        DesktopApp()
    }
}
