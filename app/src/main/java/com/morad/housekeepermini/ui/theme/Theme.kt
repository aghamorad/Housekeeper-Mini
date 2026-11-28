package com.morad.housekeepermini.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Housekeeper 0.37+ Sleek Obsidian-Glass & Ruby-Oxblood Palette (aligned with macOS)
private val RubyPrimaryLight = Color(0xFFB2262A)
private val RubyAccentDark = Color(0xFFF27266)
private val RubyContainerLight = Color(0xFFF3E7E7)
private val RubyContainerDark = Color(0xFF471C20)

private val LightColors = lightColorScheme(
    primary = RubyPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = RubyContainerLight,
    onPrimaryContainer = Color(0xFF2A0C0E),
    secondary = Color(0xFF166C36),
    onSecondary = Color.White,
    background = Color(0xFFF6F5F7),
    onBackground = Color(0xFF17151A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF17151A),
    surfaceVariant = Color(0xFFECEAEF),
    onSurfaceVariant = Color(0xFF5D5763),
    error = Color(0xFFC42329)
)

private val DarkColors = darkColorScheme(
    primary = RubyAccentDark,
    onPrimary = Color(0xFF2B0B0D),
    primaryContainer = RubyContainerDark,
    onPrimaryContainer = Color(0xFFFFE9E6),
    secondary = Color(0xFF6FC798),
    onSecondary = Color(0xFF062E19),
    background = Color(0xFF121114),
    onBackground = Color(0xFFF3F0F4),
    surface = Color(0xFF1E1C22),
    onSurface = Color(0xFFF3F0F4),
    surfaceVariant = Color(0xFF2A2730),
    onSurfaceVariant = Color(0xFFB3ABB8),
    error = Color(0xFFFF5C5C)
)

private val HousekeeperShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun HousekeeperMiniTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        shapes = HousekeeperShapes,
        content = content
    )
}
