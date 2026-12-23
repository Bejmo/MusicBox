package com.musicbox.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

internal val AppBackground = Color(0xFF111112)
internal val AppSurface = Color(0xFF242426)
internal val AppAccent = Color(0xFF9690D8)
internal val DestructiveRed = Color(0xFF8A3030)

@Composable
internal fun MusicBoxTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = AppAccent,
            onPrimary = Color.White,
            background = AppBackground,
            onBackground = Color.White,
            surface = AppSurface,
            onSurface = Color.White,
            secondary = AppAccent,
        ),
        content = content,
    )
}
