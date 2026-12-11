package com.floating.clock.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

val ChronosLightSurface = Color(0xFFF3F4F6)
val ChronosLightSettingsSurface = Color(0xFFF4F5F8)

private val ChronosDarkColorScheme = darkColorScheme(
    primary = ChronosPrimary,
    onPrimary = ChronosOnPrimary,
    primaryContainer = ChronosPrimaryContainer,
    onPrimaryContainer = ChronosOnPrimaryContainer,
    secondary = ChronosSecondary,
    onSecondary = ChronosOnSecondary,
    secondaryContainer = ChronosSecondaryContainer,
    onSecondaryContainer = ChronosOnSecondary,
    tertiary = ChronosTertiary,
    onTertiary = ChronosOnTertiary,
    tertiaryContainer = ChronosTertiaryContainer,
    error = ChronosError,
    onError = ChronosOnPrimary,
    errorContainer = ChronosErrorContainer,
    background = ChronosSurface,
    onBackground = ChronosOnSurface,
    surface = ChronosSurface,
    onSurface = ChronosOnSurface,
    surfaceVariant = ChronosSurfaceContainerHighest,
    onSurfaceVariant = ChronosOnSurfaceVariant,
    outline = ChronosOutline,
    outlineVariant = ChronosOutlineVariant
)

private val ChronosLightColorScheme = lightColorScheme(
    primary = Color(0xFFF97316),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEA580C),
    onPrimaryContainer = Color(0xFF482900),
    secondary = Color(0xFF10B981),
    onSecondary = Color.White,
    background = ChronosLightSurface,
    onBackground = Color(0xFF1A1B1F),
    surface = Color.White,
    onSurface = Color(0xFF1A1B1F),
    surfaceVariant = Color(0xFFE7E8EB),
    onSurfaceVariant = Color(0xFF5A5D64),
    outline = Color(0xFF8E929B),
    outlineVariant = Color(0xFFD2D5DC)
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true,
    appStrings: AppStrings = getAppStrings("system"),
    hapticEnabled: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) ChronosDarkColorScheme else ChronosLightColorScheme
    val barColor = if (darkTheme) ChronosSurface else ChronosLightSurface

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            @Suppress("DEPRECATION")
            window.statusBarColor = barColor.toArgb()
            @Suppress("DEPRECATION")
            window.navigationBarColor = barColor.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(
        LocalIsDarkTheme provides darkTheme,
        LocalAppStrings provides appStrings,
        LocalHapticEnabled provides hapticEnabled
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
