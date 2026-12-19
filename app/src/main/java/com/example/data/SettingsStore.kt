package com.example.data

import android.content.Context
import com.example.model.IdeSettings

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("vscodroid_settings", Context.MODE_PRIVATE)

    fun load(): IdeSettings {
        val recentRaw = prefs.getString("recent_workspaces", "starter-android-app") ?: "starter-android-app"
        val recent = recentRaw.split('|').filter { it.isNotBlank() }.ifEmpty { listOf("starter-android-app") }
        return IdeSettings(
            themeId = prefs.getString("theme_id", "dark_plus") ?: "dark_plus",
            fontSizeSp = prefs.getInt("font_size_sp", 13).coerceIn(10, 22),
            tabSize = prefs.getInt("tab_size", 4).coerceIn(2, 8),
            wordWrap = prefs.getBoolean("word_wrap", false),
            showLineNumbers = prefs.getBoolean("show_line_numbers", true),
            showMinimap = prefs.getBoolean("show_minimap", true),
            autoSave = prefs.getBoolean("auto_save", true),
            allowPreviewJs = prefs.getBoolean("allow_preview_js", false),
            activeWorkspaceName = prefs.getString("active_workspace", recent.first()) ?: recent.first(),
            recentWorkspaces = recent,
        )
    }

    fun save(settings: IdeSettings) {
        prefs.edit()
            .putString("theme_id", settings.themeId)
            .putInt("font_size_sp", settings.fontSizeSp)
            .putInt("tab_size", settings.tabSize)
            .putBoolean("word_wrap", settings.wordWrap)
            .putBoolean("show_line_numbers", settings.showLineNumbers)
            .putBoolean("show_minimap", settings.showMinimap)
            .putBoolean("auto_save", settings.autoSave)
            .putBoolean("allow_preview_js", settings.allowPreviewJs)
            .putString("active_workspace", settings.activeWorkspaceName)
            .putString("recent_workspaces", settings.recentWorkspaces.distinct().take(12).joinToString("|"))
            .apply()
    }
}
