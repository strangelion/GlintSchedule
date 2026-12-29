package com.glintschedule.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.glintschedule.app.data.prefs.ThemePrefs
import com.glintschedule.app.ui.GlintScheduleNavHost
import com.glintschedule.app.ui.schedule.MainViewModel
import com.glintschedule.app.ui.theme.GlintScheduleTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val pendingShortcutAction = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        captureShortcut(intent)
        val app = application as GlintScheduleApp
        setContent {
            val themeMode by ThemePrefs.mode.collectAsState()
            val shortcutAction by pendingShortcutAction.collectAsState()
            GlintScheduleTheme(themeMode = themeMode) {
                val vm: MainViewModel = viewModel(factory = MainViewModel.Factory(app.container))
                GlintScheduleNavHost(
                    viewModel = vm,
                    shortcutAction = shortcutAction,
                    onShortcutConsumed = { pendingShortcutAction.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureShortcut(intent)
    }

    private fun captureShortcut(intent: Intent?) {
        val action = intent?.action ?: return
        if (action.startsWith("com.glintschedule.app.SHORTCUT_")) {
            pendingShortcutAction.value = action
        }
    }
}
