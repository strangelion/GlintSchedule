package com.glintschedule.app.data.prefs

import android.content.Context
import android.content.SharedPreferences

data class SystemSnapshot(
    val hasActiveSnapshot: Boolean,
    val activeSessionKey: String?,
    val ringerMode: Int?,
    val interruptionFilter: Int?,
    val brightnessMode: Int?,
    val brightnessValue: Int?
)

/**
 * Persists the device's original audio/DND/brightness state before a class modifies it,
 * so back-to-back classes never overwrite the user's true baseline settings.
 */
class SystemSnapshotStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("system_snapshot_prefs", Context.MODE_PRIVATE)

    fun saveSnapshotIfAbsent(
        sessionKey: String,
        ringerMode: Int?,
        interruptionFilter: Int?,
        brightnessMode: Int?,
        brightnessValue: Int?
    ) {
        if (prefs.getBoolean(KEY_ACTIVE, false)) {
            // Keep original baseline during back-to-back classes, just refresh active key
            prefs.edit().putString(KEY_SESSION, sessionKey).apply()
            return
        }
        prefs.edit().apply {
            putBoolean(KEY_ACTIVE, true)
            putString(KEY_SESSION, sessionKey)
            if (ringerMode != null) putInt(KEY_RINGER, ringerMode) else remove(KEY_RINGER)
            if (interruptionFilter != null) putInt(KEY_DND, interruptionFilter) else remove(KEY_DND)
            if (brightnessMode != null) putInt(KEY_BRIGHTNESS_MODE, brightnessMode) else remove(KEY_BRIGHTNESS_MODE)
            if (brightnessValue != null) putInt(KEY_BRIGHTNESS_VAL, brightnessValue) else remove(KEY_BRIGHTNESS_VAL)
            apply()
        }
    }

    fun getSnapshot(): SystemSnapshot {
        if (!prefs.getBoolean(KEY_ACTIVE, false)) {
            return SystemSnapshot(false, null, null, null, null, null)
        }
        return SystemSnapshot(
            hasActiveSnapshot = true,
            activeSessionKey = prefs.getString(KEY_SESSION, null),
            ringerMode = if (prefs.contains(KEY_RINGER)) prefs.getInt(KEY_RINGER, -1) else null,
            interruptionFilter = if (prefs.contains(KEY_DND)) prefs.getInt(KEY_DND, -1) else null,
            brightnessMode = if (prefs.contains(KEY_BRIGHTNESS_MODE)) prefs.getInt(KEY_BRIGHTNESS_MODE, -1) else null,
            brightnessValue = if (prefs.contains(KEY_BRIGHTNESS_VAL)) prefs.getInt(KEY_BRIGHTNESS_VAL, -1) else null
        )
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val KEY_ACTIVE = "active"
        private const val KEY_SESSION = "session_key"
        private const val KEY_RINGER = "ringer_mode"
        private const val KEY_DND = "interruption_filter"
        private const val KEY_BRIGHTNESS_MODE = "brightness_mode"
        private const val KEY_BRIGHTNESS_VAL = "brightness_val"
    }
}
