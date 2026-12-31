// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.ui

import android.content.Context
import androidx.compose.ui.graphics.Color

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

enum class ProfileColorTag(
    val storageKey: String,
    val lightContainer: Color?,
    val lightContent: Color?,
    val darkContainer: Color?,
    val darkContent: Color?,
) {
    NONE("none", null, null, null, null),
    BLUE("blue", Color(0xFFD7E3FA), Color(0xFF1A4B8C), Color(0xFF1B457E), Color(0xFFA8C7FA)),
    TEAL("teal", Color(0xFFBCEEE2), Color(0xFF0E5A4C), Color(0xFF005144), Color(0xFF8CD5C4)),
    AMBER("amber", Color(0xFFFFE6B8), Color(0xFF7A4B00), Color(0xFF5D3A00), Color(0xFFFFCF7C)),
    CORAL("coral", Color(0xFFFFDAD6), Color(0xFF8C1D18), Color(0xFF691A16), Color(0xFFFFB4AB)),
    PURPLE("purple", Color(0xFFE9DDFF), Color(0xFF502A8F), Color(0xFF3E236E), Color(0xFFD0BCFF)),
    ;

    companion object {
        fun fromStorage(raw: String?): ProfileColorTag = entries.firstOrNull { it.storageKey == raw } ?: NONE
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
    private const val KEY_PROFILE_TAG_PREFIX = "profile_tag_"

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

    fun loadProfileTags(context: Context): Map<String, ProfileColorTag> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.all.entries
            .filter { it.key.startsWith(KEY_PROFILE_TAG_PREFIX) }
            .mapNotNull { (key, value) ->
                val tag = ProfileColorTag.fromStorage(value as? String)
                if (tag == ProfileColorTag.NONE) null else key.removePrefix(KEY_PROFILE_TAG_PREFIX) to tag
            }.toMap()
    }

    fun saveProfileTag(
        context: Context,
        profileKey: String,
        tag: ProfileColorTag,
    ) {
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        val key = KEY_PROFILE_TAG_PREFIX + profileKey
        if (tag == ProfileColorTag.NONE) {
            editor.remove(key)
        } else {
            editor.putString(key, tag.storageKey)
        }
        editor.apply()
    }

    fun clearProfileTags(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        prefs.all.keys
            .filter { it.startsWith(KEY_PROFILE_TAG_PREFIX) }
            .forEach { editor.remove(it) }
        editor.apply()
    }
}
