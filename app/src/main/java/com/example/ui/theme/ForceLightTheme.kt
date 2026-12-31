package com.example.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

/**
 * Forces the content below to always use the light frosted-glass palette:
 * bright white/ice background with dark text, regardless of the app's dark/light theme.
 * Used for the Downloads screen.
 */
@Composable
fun ForceLightTheme(content: @Composable () -> Unit) {
    val glass = LocalGlassStyle.current
    val lightScheme = lightColorScheme(
        primary = glass.accentColor,
        onPrimary = Color.White,
        background = Color(0xFFEEF3FA),
        onBackground = Color(0xFF0F172A),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF0F172A),
        surfaceVariant = Color(0xFFE6ECF5),
        onSurfaceVariant = Color(0xFF334155),
        outline = Color(0xFF0F172A).copy(alpha = 0.22f),
        outlineVariant = Color(0xFF0F172A).copy(alpha = 0.12f),
        error = Color(0xFFDC2626)
    )
    CompositionLocalProvider(LocalGlassStyle provides glass.copy(isDark = false)) {
        MaterialTheme(
            colorScheme = lightScheme,
            typography = MaterialTheme.typography
        ) {
            CompositionLocalProvider(
                LocalContentColor provides lightScheme.onBackground,
                LocalTextStyle provides LocalTextStyle.current.copy(color = lightScheme.onBackground)
            ) {
                content()
            }
        }
    }
}
