package com.reillyfarrell.stockroom.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF2F5D50),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDE5DC),
    onPrimaryContainer = Color(0xFF0B2A22),
    secondaryContainer = Color(0xFFF6E3B8),
    onSecondaryContainer = Color(0xFF3D2C00),
    background = Color(0xFFFBF9F4),
    onBackground = Color(0xFF1C1C19),
    surface = Color(0xFFFBF9F4),
    onSurface = Color(0xFF1C1C19),
    surfaceContainer = Color(0xFFF1EEE6),
    surfaceContainerLow = Color(0xFFF6F3EB),
    surfaceContainerHigh = Color(0xFFEBE8DF),
    onSurfaceVariant = Color(0xFF54564F),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9CCFBF),
    onPrimary = Color(0xFF05372B),
    primaryContainer = Color(0xFF1F4A3F),
    onPrimaryContainer = Color(0xFFCDE5DC),
    secondaryContainer = Color(0xFF574419),
    onSecondaryContainer = Color(0xFFF6E3B8),
    background = Color(0xFF141512),
    onBackground = Color(0xFFE5E3DB),
    surface = Color(0xFF141512),
    onSurface = Color(0xFFE5E3DB),
    surfaceContainer = Color(0xFF20211D),
    surfaceContainerLow = Color(0xFF1B1C18),
    surfaceContainerHigh = Color(0xFF2A2C27),
    onSurfaceVariant = Color(0xFFC3C5BB),
)

@Composable
fun StockroomTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}
