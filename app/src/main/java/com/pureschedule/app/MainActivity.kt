package com.pureschedule.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pureschedule.app.data.prefs.ThemePrefs
import com.pureschedule.app.ui.PureScheduleNavHost
import com.pureschedule.app.ui.schedule.MainViewModel
import com.pureschedule.app.ui.theme.PureScheduleTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as PureScheduleApp
        setContent {
            val themeMode by ThemePrefs.mode.collectAsState()
            PureScheduleTheme(themeMode = themeMode) {
                val vm: MainViewModel = viewModel(factory = MainViewModel.Factory(app.container))
                PureScheduleNavHost(viewModel = vm)
            }
        }
    }
}
