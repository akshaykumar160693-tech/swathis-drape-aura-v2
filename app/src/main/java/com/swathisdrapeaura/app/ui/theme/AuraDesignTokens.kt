package com.swathisdrapeaura.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Shared visual tokens for Swathi's Drape Aura.
 * Centralizes the existing boutique palette and reusable layout values.
 */
object AuraPalette {
    val Plum = Color(0xFF380D2E)
    val Burgundy = Color(0xFF7A2E44)
    val Champagne = Color(0xFFD5B17D)
    val Ivory = Color(0xFFF8EFE7)
    val Blush = Color(0xFFE6C1C9)
    val Ink = Color(0xFF241A20)
    val SoftRose = Color(0xFFF3E3E6)
    val Success = Color(0xFF2D7754)
    val Warning = Color(0xFFB47728)
}

object AuraSpacing {
    val xSmall = 4.dp
    val small = 8.dp
    val medium = 12.dp
    val large = 16.dp
    val xLarge = 24.dp
    val screenHorizontal = 20.dp
    val sectionVertical = 24.dp
}

object AuraShapes {
    val card = RoundedCornerShape(24.dp)
    val hero = RoundedCornerShape(28.dp)
    val button = RoundedCornerShape(16.dp)
    val chip = RoundedCornerShape(12.dp)
}
