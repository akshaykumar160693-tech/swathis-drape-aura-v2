package com.swathisdrapeaura.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Shared dark-luxury design tokens for Swathi's Drape Aura.
 * Deep plum-charcoal surfaces, warm ivory typography and restrained champagne accents.
 */
object AuraPalette {
    val TextPrimary = Color(0xFFF4ECE7)
    val TextSecondary = Color(0xFFC2B6BF)
    val AccentRose = Color(0xFFD19AAF)
    val Champagne = Color(0xFFD5B17D)
    val Background = Color(0xFF100D12)
    val Surface = Color(0xFF1B161E)
    val SurfaceRaised = Color(0xFF251C27)
    val Header = Color(0xFF1A1019)
    val ImageOverlay = Color(0xFF21151F)
    val AccentPanel = Color(0xFF351B2A)
    val SurfaceSelected = Color(0xFF302330)
    val Border = Color(0xFF493743)
    val OnChampagne = Color(0xFF281B22)
    val QrInk = Color(0xFF281B22)
    val Success = Color(0xFF70C99D)
    val Warning = Color(0xFFE7B96E)
    val Error = Color(0xFFE7A0A7)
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
