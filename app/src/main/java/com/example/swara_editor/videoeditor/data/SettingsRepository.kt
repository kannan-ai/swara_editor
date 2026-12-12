package com.example.swara_editor.videoeditor.data

import android.content.Context
import com.example.swara_editor.videoeditor.models.Resolution

data class AppSettings(
    val isOledEnabled: Boolean = false,
    val defaultExportResolution: Resolution = Resolution.R_1080P
)

class SettingsRepository(context: Context) {
    private val prefs = context.getSharedPreferences("swara_settings", Context.MODE_PRIVATE)

    fun getSettings(): AppSettings {
        val isOled = prefs.getBoolean("is_oled_enabled", false)
        val resName = prefs.getString("default_export_resolution", Resolution.R_1080P.name) ?: Resolution.R_1080P.name
        val res = runCatching { Resolution.valueOf(resName) }.getOrDefault(Resolution.R_1080P)
        return AppSettings(isOledEnabled = isOled, defaultExportResolution = res)
    }

    fun updateOledEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("is_oled_enabled", enabled).apply()
    }

    fun updateDefaultExportResolution(resolution: Resolution) {
        prefs.edit().putString("default_export_resolution", resolution.name).apply()
    }
}
