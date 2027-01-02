package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

val LocalIsaiColors = staticCompositionLocalOf { DarkIsaiPalette }

object IsaiTheme {
    val colors: IsaiPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalIsaiColors.current
}

private val IsaiDarkColorScheme = darkColorScheme(
    primary = DarkIsaiPalette.accentPrimary,
    onPrimary = DarkIsaiPalette.onAccentPlayPill,
    primaryContainer = Color(0xFF0E332E),
    onPrimaryContainer = DarkIsaiPalette.accentPrimary,
    secondary = DarkIsaiPalette.accentSecondary,
    onSecondary = Color.White,
    secondaryContainer = DarkIsaiPalette.elevated,
    onSecondaryContainer = DarkIsaiPalette.textPrimary,
    tertiary = WarmAmber,
    onTertiary = Color.Black,
    background = DarkIsaiPalette.background,
    onBackground = DarkIsaiPalette.textPrimary,
    surface = DarkIsaiPalette.surface,
    onSurface = DarkIsaiPalette.textPrimary,
    surfaceVariant = DarkIsaiPalette.elevated,
    onSurfaceVariant = DarkIsaiPalette.textSecondary,
    surfaceContainerLowest = DarkIsaiPalette.background,
    surfaceContainerLow = DarkIsaiPalette.surface,
    surfaceContainer = DarkIsaiPalette.elevated,
    surfaceContainerHigh = DarkIsaiPalette.card,
    outline = DarkIsaiPalette.border,
    outlineVariant = DarkIsaiPalette.border,
    error = CrimsonError,
    onError = Color.White
)

private val IsaiLightColorScheme = lightColorScheme(
    primary = LightIsaiPalette.accentPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E7FF),
    onPrimaryContainer = LightIsaiPalette.accentPrimary,
    secondary = LightIsaiPalette.accentSecondary,
    onSecondary = Color.White,
    secondaryContainer = LightIsaiPalette.inputSurface,
    onSecondaryContainer = LightIsaiPalette.textPrimary,
    tertiary = LightIsaiPalette.accentPlayPill,
    onTertiary = Color.White,
    background = LightIsaiPalette.background,
    onBackground = LightIsaiPalette.textPrimary,
    surface = LightIsaiPalette.surface,
    onSurface = LightIsaiPalette.textPrimary,
    surfaceVariant = LightIsaiPalette.inputSurface,
    onSurfaceVariant = LightIsaiPalette.textSecondary,
    surfaceContainerLowest = LightIsaiPalette.surface,
    surfaceContainerLow = LightIsaiPalette.background,
    surfaceContainer = LightIsaiPalette.surface,
    surfaceContainerHigh = LightIsaiPalette.inputSurface,
    outline = LightIsaiPalette.border,
    outlineVariant = LightIsaiPalette.border,
    error = LightIsaiPalette.danger,
    onError = Color.White
)

val IsaiShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun IsaiStreamTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkIsaiPalette else LightIsaiPalette
    val colorScheme = if (darkTheme) IsaiDarkColorScheme else IsaiLightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalIsaiColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = IsaiTypography,
            shapes = IsaiShapes,
            content = content
        )
    }
}
