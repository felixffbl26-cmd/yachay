package com.yachay.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Radios de curvatura Soft UI de UKHU.
 */
object YachayShapes {
    val RadiusSmall = RoundedCornerShape(8.dp) // Chips, micro-botones, badges
    val RadiusMedium = RoundedCornerShape(16.dp) // Tarjetas Soft UI, menús
    val RadiusLarge = RoundedCornerShape(24.dp) // Hojas inferiores (BottomSheets), modales
    val RadiusPill = RoundedCornerShape(32.dp) // Floating Navigation Dock, botón ¡ESTOY ACÁ!
}

val AppShapes =
    Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = YachayShapes.RadiusSmall,
        medium = YachayShapes.RadiusMedium,
        large = YachayShapes.RadiusLarge,
        extraLarge = YachayShapes.RadiusPill,
    )
