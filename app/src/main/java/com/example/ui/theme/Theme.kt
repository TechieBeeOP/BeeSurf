package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

import dev.chrisbanes.haze.HazeState

enum class AppThemeMode(val id: String, val displayLabel: String) {
    DARK_OBSIDIAN("DARK_OBSIDIAN", "Dark Obsidian"),
    LIGHT_FROST("LIGHT_FROST", "Light Frost"),
    GLASSY_LIGHT("GLASSY_LIGHT", "Glassy Light"),
    GLASSY_DARK("GLASSY_DARK", "Glassy Dark");

    val isGlassy: Boolean get() = this == GLASSY_LIGHT || this == GLASSY_DARK

    companion object {
        fun fromId(id: String): AppThemeMode = when (id) {
            "GLASSY_UI" -> GLASSY_DARK
            "SYSTEM" -> DARK_OBSIDIAN
            else -> entries.firstOrNull { it.id == id } ?: DARK_OBSIDIAN
        }
    }
}

@Immutable
data class GlassStyle(
    val translucency: Float = 0.42f,
    val blurRadiusDp: Float = 20f,
    val reflection: Float = 0.22f,
    val isDark: Boolean = true,
    val accentColor: Color = AccentPeriwinkle,
    val themeDisplayLabel: String = "Dark Obsidian",
    val isGlassyUi: Boolean = false
)

val LocalGlassStyle = staticCompositionLocalOf { GlassStyle() }
val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }

@Composable
fun BeeSurfTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK_OBSIDIAN,
    accentOption: AccentOption = AccentOption.PERIWINKLE,
    translucency: Float = 0.42f,
    blurRadiusDp: Float = 20f,
    reflection: Float = 0.22f,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        AppThemeMode.DARK_OBSIDIAN, AppThemeMode.GLASSY_DARK -> true
        AppThemeMode.LIGHT_FROST, AppThemeMode.GLASSY_LIGHT -> false
    }

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = accentOption.color,
            onPrimary = Color(0xFF0E1320),
            primaryContainer = ObsidianElevated,
            onPrimaryContainer = TextPrimaryDark,
            secondary = OrbLavender,
            onSecondary = Color(0xFF101423),
            background = ObsidianBg,
            onBackground = TextPrimaryDark,
            surface = ObsidianSurface,
            onSurface = TextPrimaryDark,
            surfaceVariant = ObsidianElevated,
            onSurfaceVariant = TextSecondaryDark,
            outline = Color.White.copy(alpha = 0.18f),
            error = StatusDangerRed
        )
    } else {
        lightColorScheme(
            primary = accentOption.color,
            onPrimary = Color.White,
            primaryContainer = LightFrostElevated,
            onPrimaryContainer = TextPrimaryLight,
            secondary = AccentViolet,
            onSecondary = Color.White,
            background = LightFrostBg,
            onBackground = TextPrimaryLight,
            surface = LightFrostSurface,
            onSurface = TextPrimaryLight,
            surfaceVariant = LightFrostElevated,
            onSurfaceVariant = TextSecondaryLight,
            outline = Color(0xFF1E293B).copy(alpha = 0.14f),
            error = StatusDangerRed
        )
    }

    val glassStyle = GlassStyle(
        translucency = translucency.coerceIn(0.05f, 0.85f),
        blurRadiusDp = blurRadiusDp.coerceIn(0f, 35f),
        reflection = reflection.coerceIn(0.05f, 0.80f),
        isDark = isDark,
        accentColor = accentOption.color,
        themeDisplayLabel = themeMode.displayLabel,
        isGlassyUi = themeMode.isGlassy
    )

    CompositionLocalProvider(LocalGlassStyle provides glassStyle) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = BeeSurfTypography,
        ) {
            // Plain Text outside a Surface otherwise falls back to black, which is unreadable on dark backgrounds
            CompositionLocalProvider(
                LocalContentColor provides colorScheme.onBackground,
                LocalTextStyle provides LocalTextStyle.current.copy(color = colorScheme.onBackground)
            ) {
                content()
            }
        }
    }
}
