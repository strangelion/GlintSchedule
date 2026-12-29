package com.glintschedule.app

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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as GlintScheduleApp
        setContent {
            val themeMode by ThemePrefs.mode.collectAsState()
            GlintScheduleTheme(themeMode = themeMode) {
                val vm: MainViewModel = viewModel(factory = MainViewModel.Factory(app.container))
                GlintScheduleNavHost(viewModel = vm)
            }
        }
    }
}
