package com.yachay.app.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** Los colores con nombre que usan los componentes, tomados del tema. */
@Immutable
data class IosPalette(
    val groupedBackground: Color,
    val groupFill: Color,
    val panelFill: Color,
    val separator: Color,
    /** Relleno neutro de campos, chips y botones secundarios. */
    val fill: Color,
    val blue: Color,
    val green: Color,
    val red: Color,
    val secondaryLabel: Color,
)

@Composable
fun iosPalette(): IosPalette {
    val c = MaterialTheme.colorScheme
    val dark = c.surface.luminance() < 0.5f
    return IosPalette(
        groupedBackground = c.background,
        groupFill = c.surface,
        panelFill = c.surface,
        separator = c.outlineVariant,
        fill = c.surfaceVariant,
        blue = c.primary,
        green = if (dark) Color(0xFF6FCF8E) else Color(0xFF1F7A45),
        red = c.error,
        secondaryLabel = c.onSurfaceVariant,
    )
}
