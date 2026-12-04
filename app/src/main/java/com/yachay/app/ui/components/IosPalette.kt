package com.yachay.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Los colores de sistema de iOS que usa el kit de interfaz, resueltos para el tema activo.
 *
 * Son los de las guías de Apple (azul de acción, verde de interruptor, rojo destructivo, gris de
 * separador, fondo agrupado) y no los de Material: son los que hacen que una lista se lea "a lo
 * Apple" aunque la estructura sea la misma.
 */
@Immutable
data class IosPalette(
    /** Fondo de una pantalla de listas agrupadas (el gris claro detrás de los grupos). */
    val groupedBackground: Color,
    /** El cuerpo de un grupo de filas. */
    val groupFill: Color,
    /** El cuerpo de un panel flotante. */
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
fun iosPalette(): IosPalette =
    if (isDarkGlass()) {
        IosPalette(
            groupedBackground = Color(0xFF000000),
            groupFill = Color(0xFF1C1C1E),
            panelFill = Color(0xFF1C1C1E).copy(alpha = PANEL_ALPHA),
            separator = Color(0x99545458),
            fill = Color(0x3D767680),
            blue = Color(0xFF0A84FF),
            green = Color(0xFF30D158),
            red = Color(0xFFFF453A),
            secondaryLabel = Color(0x99EBEBF5),
        )
    } else {
        IosPalette(
            groupedBackground = Color(0xFFF2F2F7),
            groupFill = Color(0xFFFFFFFF),
            panelFill = Color(0xFFF2F2F7).copy(alpha = PANEL_ALPHA),
            separator = Color(0x4A3C3C43),
            fill = Color(0x1F787880),
            blue = Color(0xFF007AFF),
            green = Color(0xFF34C759),
            red = Color(0xFFFF3B30),
            secondaryLabel = Color(0x993C3C43),
        )
    }

/**
 * Casi opaco a propósito: la escena 3D es un `SurfaceView` y no se puede desenfocar lo que queda
 * detrás (ver [HudSurface]); con menos se transparentan los controles de abajo.
 */
private const val PANEL_ALPHA = 0.97f
