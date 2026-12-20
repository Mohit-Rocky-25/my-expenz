package com.myexpenz.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

@Immutable
data class MyExpenzExtendedColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceSubtle: Color,
    val border: Color,
    val borderSoft: Color,
    val accent: Color,
    val onAccent: Color,
    val accentMuted: Color,
    val activeGreen: Color,
    val activeGreenBg: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val errorBg: Color,
    val categoryPalette: List<Color>,
)

private val DarkExtendedColors = MyExpenzExtendedColors(
    isDark = true,
    background = DarkBackground,
    surface = DarkSurface,
    surfaceElevated = DarkSurfaceElevated,
    surfaceSubtle = DarkSurfaceSubtle,
    border = DarkBorder,
    borderSoft = DarkBorderSoft,
    accent = DarkPrimary,
    onAccent = DarkOnPrimary,
    accentMuted = DarkPrimaryMuted,
    activeGreen = DarkActiveMint,
    activeGreenBg = DarkActiveMintBg,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    textMuted = DarkTextMuted,
    success = DarkSuccess,
    warning = DarkWarning,
    error = DarkError,
    errorBg = DarkErrorBg,
    categoryPalette = DarkCategoryPalette,
)

private val LightExtendedColors = MyExpenzExtendedColors(
    isDark = false,
    background = LightBackground,
    surface = LightSurface,
    surfaceElevated = LightSurfaceElevated,
    surfaceSubtle = LightSurfaceSubtle,
    border = LightBorder,
    borderSoft = LightBorderSoft,
    accent = LightPrimary,
    onAccent = LightOnPrimary,
    accentMuted = LightPrimaryMuted,
    activeGreen = LightActiveGreen,
    activeGreenBg = LightActiveGreenBg,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    textMuted = LightTextMuted,
    success = LightSuccess,
    warning = LightWarning,
    error = LightError,
    errorBg = LightErrorBg,
    categoryPalette = LightCategoryPalette,
)

private val DarkMaterialColors = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryMuted,
    onPrimaryContainer = DarkPrimary,
    secondary = DarkActiveMint,
    onSecondary = DarkOnPrimary,
    tertiary = DarkTertiary,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceElevated,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkBorder,
    outlineVariant = DarkBorderSoft,
    error = DarkError,
    onError = DarkOnPrimary,
    errorContainer = DarkErrorBg,
    onErrorContainer = DarkError,
)

private val LightMaterialColors = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryMuted,
    onPrimaryContainer = LightPrimary,
    secondary = LightSecondary,
    onSecondary = LightOnPrimary,
    tertiary = LightTertiary,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceElevated,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorder,
    outlineVariant = LightBorderSoft,
    error = LightError,
    onError = LightOnPrimary,
    errorContainer = LightErrorBg,
    onErrorContainer = LightError,
)

private val MyExpenzShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

val LocalMyExpenzColors = staticCompositionLocalOf { DarkExtendedColors }

enum class ThemePreference {
    SYSTEM,
    DARK,
    LIGHT,
}

@Composable
fun MyExpenzTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    content: @Composable () -> Unit,
) {
    val useDark = when (themePreference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
    }

    val extendedColors = if (useDark) DarkExtendedColors else LightExtendedColors
    val colorScheme = if (useDark) DarkMaterialColors else LightMaterialColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !useDark
                    isAppearanceLightNavigationBars = !useDark
                }
            }
        }
    }

    CompositionLocalProvider(LocalMyExpenzColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MyExpenzTypography,
            shapes = MyExpenzShapes,
            content = content,
        )
    }
}

object MyExpenzTheme {
    val colors: MyExpenzExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalMyExpenzColors.current
}
