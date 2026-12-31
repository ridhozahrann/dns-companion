// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppearanceSettingsTest {
    @Test
    fun themeModeFromStorageHandlesValidAndUnknownValues() {
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStorage(null))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStorage("unexpected"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStorage("system"))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromStorage("light"))
        assertEquals(ThemeMode.DARK, ThemeMode.fromStorage("dark"))
    }

    @Test
    fun defaultAppearanceSettingsFollowSystemWithDynamicColor() {
        val defaults = AppearanceSettings()
        assertEquals(ThemeMode.SYSTEM, defaults.themeMode)
        assertFalse(defaults.amoledBlack)
        assertTrue(defaults.dynamicColor)
    }
}
