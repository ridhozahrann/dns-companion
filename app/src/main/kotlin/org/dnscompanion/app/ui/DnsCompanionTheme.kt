// SPDX-License-Identifier: GPL-3.0-only

package org.dnscompanion.app.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val lightColors =
    lightColorScheme(
        primary = Color(0xFF285EA8),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFD7E3FA),
        onPrimaryContainer = Color(0xFF0A1D3D),
        secondary = Color(0xFF4F6078),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFD8E3F4),
        onSecondaryContainer = Color(0xFF101C2B),
        tertiary = Color(0xFF1F6B5D),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFBCEEE2),
        onTertiaryContainer = Color(0xFF00201A),
        error = Color(0xFFBA1A1A),
        onError = Color.White,
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        background = Color(0xFFF6F8FC),
        onBackground = Color(0xFF181C22),
        surface = Color(0xFFF6F8FC),
        onSurface = Color(0xFF181C22),
        surfaceVariant = Color(0xFFE0E5EE),
        onSurfaceVariant = Color(0xFF434955),
        outline = Color(0xFF737985),
        outlineVariant = Color(0xFFC4CAD5),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFFFFFF),
        surfaceContainer = Color(0xFFEEF2F8),
        surfaceContainerHigh = Color(0xFFE6ECF4),
        surfaceContainerHighest = Color(0xFFDFE5EE),
    )

private val darkColors =
    darkColorScheme(
        primary = Color(0xFFA8C7FA),
        onPrimary = Color(0xFF002F65),
        primaryContainer = Color(0xFF1B457E),
        onPrimaryContainer = Color(0xFFD7E3FA),
        secondary = Color(0xFFB7C7DF),
        onSecondary = Color(0xFF213147),
        secondaryContainer = Color(0xFF37485F),
        onSecondaryContainer = Color(0xFFD8E3F4),
        tertiary = Color(0xFF8CD5C4),
        onTertiary = Color(0xFF00382F),
        tertiaryContainer = Color(0xFF005144),
        onTertiaryContainer = Color(0xFFBCEEE2),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF8C1D18),
        onErrorContainer = Color(0xFFFFDAD6),
        background = Color(0xFF101318),
        onBackground = Color(0xFFE2E6EC),
        surface = Color(0xFF101318),
        onSurface = Color(0xFFE2E6EC),
        surfaceVariant = Color(0xFF2A303A),
        onSurfaceVariant = Color(0xFFC1C7D2),
        outline = Color(0xFF8B929E),
        outlineVariant = Color(0xFF3C434F),
        surfaceContainerLowest = Color(0xFF0B0E12),
        surfaceContainerLow = Color(0xFF171B22),
        surfaceContainer = Color(0xFF1C212A),
        surfaceContainerHigh = Color(0xFF242A34),
        surfaceContainerHighest = Color(0xFF2E3540),
    )

private val DnsTypography =
    Typography(
        headlineMedium =
            TextStyle(
                fontSize = 28.sp,
                lineHeight = 34.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.25).sp,
            ),
        headlineSmall =
            TextStyle(
                fontSize = 24.sp,
                lineHeight = 30.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.15).sp,
            ),
        titleLarge =
            TextStyle(
                fontSize = 20.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.SemiBold,
            ),
        titleMedium =
            TextStyle(
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Medium,
            ),
        titleSmall =
            TextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.1.sp,
            ),
        bodyLarge =
            TextStyle(
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Normal,
            ),
        bodyMedium =
            TextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
            ),
        bodySmall =
            TextStyle(
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Normal,
            ),
        labelLarge =
            TextStyle(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
            ),
        labelMedium =
            TextStyle(
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
            ),
        labelSmall =
            TextStyle(
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Medium,
            ),
    )

internal fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

@Composable
fun DnsCompanionTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    amoledBlack: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val baseColors =
        if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            if (darkTheme) darkColors else lightColors
        }
    val colors =
        if (darkTheme && amoledBlack) {
            baseColors.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceContainerLowest = Color.Black,
                surfaceContainerLow = Color(0xFF0A0C10),
                surfaceContainer = Color(0xFF12151B),
                surfaceContainerHigh = Color(0xFF191D25),
                surfaceContainerHighest = Color(0xFF222731),
            )
        } else {
            baseColors
        }

    MaterialTheme(colorScheme = colors, typography = DnsTypography, content = content)
}
