package com.glintschedule.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.glintschedule.desktop.ui.DesktopApp
import com.glintschedule.desktop.ui.DesktopShortcutAction
import com.glintschedule.desktop.ui.DesktopShortcutEvent
import com.glintschedule.desktop.ui.GlintBrandIconPainter
import java.awt.Dimension

fun main() = application {
    val state = rememberWindowState(width = 1260.dp, height = 820.dp)
    val appIcon = remember { GlintBrandIconPainter() }
    var shortcutEvent by remember { mutableStateOf<DesktopShortcutEvent?>(null) }

    Window(
        onCloseRequest = ::exitApplication,
        title = "琉课 GlintSchedule — 桌面端",
        icon = appIcon,
        state = state,
        onPreviewKeyEvent = { ev ->
            if (ev.type != KeyEventType.KeyDown) return@Window false
            val mod = ev.isCtrlPressed || ev.isMetaPressed
            val action = when {
                mod && ev.key == Key.One -> DesktopShortcutAction.TAB_1
                mod && ev.key == Key.Two -> DesktopShortcutAction.TAB_2
                mod && ev.key == Key.Three -> DesktopShortcutAction.TAB_3
                mod && ev.key == Key.Four -> DesktopShortcutAction.TAB_4
                mod && ev.key == Key.Five -> DesktopShortcutAction.TAB_5
                mod && ev.key == Key.Comma -> DesktopShortcutAction.OPEN_SETTINGS
                mod && ev.key == Key.D -> DesktopShortcutAction.TOGGLE_THEME
                (mod && ev.key == Key.Slash) || ev.key == Key.F1 -> DesktopShortcutAction.TOGGLE_HELP
                ev.isAltPressed && ev.key == Key.DirectionLeft -> DesktopShortcutAction.PREV_WEEK
                ev.isAltPressed && ev.key == Key.DirectionRight -> DesktopShortcutAction.NEXT_WEEK
                mod && ev.key == Key.T -> DesktopShortcutAction.JUMP_TODAY
                mod && ev.key == Key.N -> DesktopShortcutAction.NEW_ITEM
                (mod && ev.key == Key.R) || ev.key == Key.F5 -> DesktopShortcutAction.REFRESH_SYNC
                mod && ev.key == Key.K -> DesktopShortcutAction.CLEAR_CHAT
                mod && ev.key == Key.M -> DesktopShortcutAction.TOGGLE_MEMORY
                mod && ev.key == Key.Enter -> DesktopShortcutAction.APPROVE_PENDING
                ev.key == Key.Escape -> DesktopShortcutAction.ESCAPE
                else -> null
            }
            if (action != null) {
                shortcutEvent = DesktopShortcutEvent(action)
                action != DesktopShortcutAction.ESCAPE
            } else {
                false
            }
        }
    ) {
        window.minimumSize = Dimension(940, 640)
        DesktopApp(shortcutEvent = shortcutEvent)
    }
}
