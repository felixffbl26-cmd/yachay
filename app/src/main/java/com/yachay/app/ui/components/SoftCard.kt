package com.yachay.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Tarjeta de contenido: el bloque de un grupo de iOS, blanco sobre el gris del fondo (o gris
 * oscuro sobre negro), sin marco ni sombra (ver [HudSurface] para el porqué de la sombra).
 *
 * [tint] es para las tarjetas que **significan** algo por su color (un aviso de error, un
 * elemento elegido): se aplica translúcido para que siga siendo vidrio. Sin tinte, es el velo
 * neutro.
 *
 * [onClick] va acá adentro y no en el `modifier` de quien llama: aplicado afuera, el destello del
 * toque se dibuja antes del recorte y sale rectangular sobre una tarjeta redonda.
 */
@Composable
fun SoftCard(
    modifier: Modifier = Modifier,
    tint: Color? = null,
    shape: Shape = RoundedCornerShape(10.dp),
    contentPadding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val baseFill = if (LocalGlassPanelContent.current) contentGlass().fill else iosPalette().groupFill
    val fill = tint?.copy(alpha = SoftCardDefaults.TINT_ALPHA) ?: baseFill
    Column(
        modifier =
            modifier
                .clip(shape)
                .background(fill, shape)
                .then(if (tint == null) Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape) else Modifier)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(contentPadding),
        content = content,
    )
}

object SoftCardDefaults {
    /** Cuánto se nota el color de una tarjeta con tinte: lo justo para leerlo sin tapar el fondo. */
    const val TINT_ALPHA: Float = 0.55f

    /**
     * Opacidad de las hojas inferiores. Alta a propósito: sin desenfoque detrás (ver [HudSurface]),
     * con menos se transparentan la cruceta y el dock que quedan debajo y ensucian la hoja.
     */
    const val SHEET_ALPHA: Float = 0.96f
}
