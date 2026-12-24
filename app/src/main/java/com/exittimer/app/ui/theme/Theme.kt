package com.exittimer.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

enum class ThemeMode { DARK, LIGHT, FOLLOW_SYSTEM }

private val HoloDarkScheme = darkColorScheme(
    background = HoloCharcoalBackground,
    surface = HoloPanelDark,
    primary = HoloBlueAccent,
    secondary = HoloBlueAccent,
    onBackground = HoloTextPrimaryDark,
    onSurface = HoloTextPrimaryDark,
    outline = HoloDividerDark,
    error = HoloDangerDark
)

private val HoloLightScheme = lightColorScheme(
    background = HoloLightBackground,
    surface = HoloPanelLight,
    primary = HoloBlueAccentLight,
    secondary = HoloBlueAccentLight,
    onBackground = HoloTextPrimaryLight,
    onSurface = HoloTextPrimaryLight,
    outline = HoloDividerLight,
    error = HoloDangerLight
)

@Composable
fun AppExitTimerTheme(
    themeMode: ThemeMode = ThemeMode.FOLLOW_SYSTEM,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.FOLLOW_SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (useDark) HoloDarkScheme else HoloLightScheme,
        typography = AppExitTimerTypography,
        content = content
    )
}
