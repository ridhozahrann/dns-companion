// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.ui

import android.content.Context

enum class ThemeMode(
    val storageKey: String,
) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark"),
    ;

    companion object {
        fun fromStorage(raw: String?): ThemeMode = entries.firstOrNull { it.storageKey == raw } ?: SYSTEM
    }
}

data class AppearanceSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val amoledBlack: Boolean = false,
    val dynamicColor: Boolean = true,
)

internal object AppearancePreferences {
    private const val PREFS_NAME = "dns_companion_appearance"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_AMOLED_BLACK = "amoled_black"
    private const val KEY_DYNAMIC_COLOR = "dynamic_color"

    fun load(context: Context): AppearanceSettings {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return AppearanceSettings(
            themeMode = ThemeMode.fromStorage(prefs.getString(KEY_THEME_MODE, null)),
            amoledBlack = prefs.getBoolean(KEY_AMOLED_BLACK, false),
            dynamicColor = prefs.getBoolean(KEY_DYNAMIC_COLOR, true),
        )
    }

    fun save(
        context: Context,
        settings: AppearanceSettings,
    ) {
        context
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_MODE, settings.themeMode.storageKey)
            .putBoolean(KEY_AMOLED_BLACK, settings.amoledBlack)
            .putBoolean(KEY_DYNAMIC_COLOR, settings.dynamicColor)
            .apply()
    }
}
