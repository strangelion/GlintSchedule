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
import com.glintschedule.app.util.AppShortcutHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

data class ShortcutLaunchRequest(
    val action: String,
    val courseId: Long? = null,
    val courseName: String? = null,
    val triggerId: Long = System.nanoTime()
)

class MainActivity : ComponentActivity() {
    private val pendingShortcut = MutableStateFlow<ShortcutLaunchRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        captureShortcut(intent)
        val app = application as GlintScheduleApp
        setContent {
            val themeMode by ThemePrefs.mode.collectAsState()
            val shortcutRequest by pendingShortcut.collectAsState()
            GlintScheduleTheme(themeMode = themeMode) {
                val vm: MainViewModel = viewModel(factory = MainViewModel.Factory(app.container))
                GlintScheduleNavHost(
                    viewModel = vm,
                    shortcutRequest = shortcutRequest,
                    onShortcutConsumed = { pendingShortcut.value = null }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        CoroutineScope(Dispatchers.IO).launch {
            AppShortcutHelper.refreshDynamicShortcuts(applicationContext)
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
            val courseId = intent.getLongExtra(AppShortcutHelper.EXTRA_COURSE_ID, -1L).takeIf { it > 0L }
            val courseName = intent.getStringExtra(AppShortcutHelper.EXTRA_COURSE_NAME)?.takeIf { it.isNotBlank() }
            pendingShortcut.value = ShortcutLaunchRequest(
                action = action,
                courseId = courseId,
                courseName = courseName
            )
        }
    }
}
