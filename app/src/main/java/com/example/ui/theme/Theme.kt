package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

private val AppDarkColorScheme = darkColorScheme(
    primary = AppAccent,
    secondary = AppAccent2,
    background = AppBg,
    surface = AppSurface,
    onPrimary = AppBg,
    onSecondary = AppBg,
    onBackground = AppInk,
    onSurface = AppInk,
    error = AppDanger
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalNumberFontFamily provides SpaceGroteskFontFamily) {
        MaterialTheme(
            colorScheme = AppDarkColorScheme,
            typography = Typography,
            content = content
        )
    }
}
