// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val lightColors =
    lightColorScheme(
        primary = Color(0xFF315D9B),
        onPrimary = Color.White,
        background = Color(0xFFF9F9FC),
        onBackground = Color(0xFF191C20),
        surface = Color.White,
        onSurface = Color(0xFF191C20),
    )

private val darkColors =
    darkColorScheme(
        primary = Color(0xFFADC6FF),
        onPrimary = Color(0xFF002E69),
        background = Color(0xFF111318),
        onBackground = Color(0xFFE2E3E8),
        surface = Color(0xFF1B1F25),
        onSurface = Color(0xFFE2E3E8),
    )

@Composable
fun DnsCompanionTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colors =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            if (darkTheme) darkColors else lightColors
        }

    MaterialTheme(colorScheme = colors, content = content)
}
