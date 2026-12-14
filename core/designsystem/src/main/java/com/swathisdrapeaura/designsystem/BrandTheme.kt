package com.swathisdrapeaura.designsystem

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Plum = Color(0xFF380D2E)
private val Burgundy = Color(0xFF7A2E44)
private val Champagne = Color(0xFFD5B17D)
private val Ivory = Color(0xFFF8EFE7)
private val Blush = Color(0xFFE6C1C9)

private val BrandColors = lightColorScheme(
    primary = Burgundy, onPrimary = Color.White,
    secondary = Champagne, onSecondary = Plum,
    tertiary = Plum, background = Ivory, surface = Color(0xFFFFFBF7),
    onBackground = Plum, onSurface = Plum, error = Color(0xFFB3261E)
)

@Composable fun DrapeAuraTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = BrandColors, typography = Typography(), content = content)
}
