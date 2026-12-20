package com.roomcraft.scanner.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = TerracottaPrimary,
    onPrimary = OnTerracotta,
    primaryContainer = TerracottaContainer,
    onPrimaryContainer = OnTerracottaContainer,
    secondary = SlateSecondary,
    onSecondary = OnSlate,
    secondaryContainer = SlateContainer,
    onSecondaryContainer = Color(0xFF0E2533),
    tertiary = SageTertiary,
    onTertiary = Color.White,
    tertiaryContainer = SageContainer,
    onTertiaryContainer = Color(0xFF0F2619),
    background = WarmBackground,
    onBackground = InkOnBackground,
    surface = WarmSurface,
    onSurface = InkOnBackground,
    surfaceVariant = WarmSurfaceVariant,
    onSurfaceVariant = InkMuted
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFE58C6B),
    onPrimary = Color(0xFF431604),
    primaryContainer = Color(0xFF6A2B13),
    onPrimaryContainer = TerracottaContainer,
    secondary = Color(0xFF9AC0D8),
    onSecondary = Color(0xFF102837),
    secondaryContainer = SlateSecondary,
    onSecondaryContainer = SlateContainer,
    tertiary = Color(0xFF9BC6A9),
    background = DarkBackground,
    onBackground = Color(0xFFECEAE6),
    surface = DarkSurface,
    onSurface = Color(0xFFECEAE6),
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFB5B0A8)
)

@Composable
fun RoomCraft3DTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography,
        content = content
    )
}
