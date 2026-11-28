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

// Housekeeper 0.38+ Trademark Maroon / Oxblood Glass Palette + Rounded Shapes
private val MaroonPrimaryLight = Color(0xFF9E2F27)
private val MaroonAccentDark = Color(0xFFEE9486)
private val MaroonContainerLight = Color(0xFFEFE5E0)
private val MaroonContainerDark = Color(0xFF97393A)

private val LightColors = lightColorScheme(
    primary = MaroonPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = MaroonContainerLight,
    onPrimaryContainer = Color(0xFF280705),
    secondary = Color(0xFF166C36),
    onSecondary = Color.White,
    background = Color(0xFFF9F4F1),
    onBackground = Color(0xFF260C10),
    surface = Color(0xFFFFFCFA),
    onSurface = Color(0xFF260C10),
    surfaceVariant = Color(0xFFF0E4DF),
    onSurfaceVariant = Color(0xFF6B4A45),
    error = Color(0xFFB91C1C)
)

private val DarkColors = darkColorScheme(
    primary = MaroonAccentDark,
    onPrimary = Color(0xFF280705),
    primaryContainer = MaroonContainerDark,
    onPrimaryContainer = Color(0xFFF9F4F1),
    secondary = Color(0xFF6FC798),
    onSecondary = Color(0xFF062E19),
    background = Color(0xFF260A0C),
    onBackground = Color(0xFFF6EAE7),
    surface = Color(0xFF381216),
    onSurface = Color(0xFFF6EAE7),
    surfaceVariant = Color(0xFF4A191E),
    onSurfaceVariant = Color(0xFFD2ACA4),
    error = Color(0xFFFF6C56)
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
