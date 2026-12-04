package com.yachay.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.yachay.app.ui.theme.YachayShapes

/**
 * Superficie de vidrio flotante, al estilo del dock de Apple: un relleno translúcido parejo y un
 * filo de luz finísimo en el borde. Nada más.
 *
 * **Sin sombra, a propósito.** Android dibuja la sombra de elevación debajo de toda la superficie,
 * y si la superficie es translúcida la sombra se ve *a través* de ella: un marco gris grueso con un
 * rectángulo adentro. Era exactamente el "cuadro horrible" de la versión anterior. El vidrio se
 * separa del fondo por su tinte y su filo, no por una sombra.
 *
 * **Sin desenfoque real detrás.** La escena 3D es un `SurfaceView` de Filament, cuyos píxeles no
 * pasan por la jerarquía de vistas: Compose no puede desenfocarlos. Por eso el relleno es algo más
 * opaco que el de Apple: sin desenfoque, es lo que mantiene el texto legible sobre el terreno.
 */
@Composable
fun HudSurface(
    modifier: Modifier = Modifier,
    shape: Shape = YachayShapes.RadiusMedium,
    alpha: Float = HudSurfaceDefaults.BACKGROUND_ALPHA,
    content: @Composable () -> Unit,
) {
    val glass = floatingGlass(alpha)
    Box(
        modifier =
            modifier
                .clip(shape)
                .background(glass.fill, shape)
                .border(HudSurfaceDefaults.HAIRLINE, glass.hairline, shape),
    ) {
        content()
    }
}

/** Los dos colores que hacen un vidrio: el tinte del cuerpo y el filo de luz del borde. */
@Immutable
data class GlassColors(
    val fill: Color,
    val hairline: Color,
)

/** El tema es oscuro si su superficie lo es: así los tres temas resuelven solos su vidrio. */
@Composable
internal fun isDarkGlass(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

/**
 * Vidrio que flota sobre la escena: dock, mandos, paneles del visor, hojas.
 *
 * Claro: blanco lechoso con filo blanco, que es lo que lo despega de un terreno de colores vivos.
 * Oscuro: el gris casi negro de los materiales oscuros de Apple, con un filo blanco muy tenue.
 */
@Composable
fun floatingGlass(alpha: Float = HudSurfaceDefaults.BACKGROUND_ALPHA): GlassColors =
    if (isDarkGlass()) {
        GlassColors(
            fill = Color(0xFF1C1C1E).copy(alpha = alpha),
            hairline = Color.White.copy(alpha = 0.14f),
        )
    } else {
        GlassColors(
            fill = Color(0xFFF9F9FB).copy(alpha = alpha),
            hairline = Color.White.copy(alpha = 0.75f),
        )
    }

/**
 * Vidrio de contenido: las tarjetas que viven *dentro* de una hoja o de una pantalla.
 *
 * Vidrio sobre vidrio con el mismo tinte se empasta y vuelve a parecer un recuadro, así que acá el
 * cuerpo es apenas un velo del color del texto (el mismo recurso de las filas agrupadas de iOS) y
 * no lleva filo: la separación la da el espacio entre tarjetas.
 */
@Composable
fun contentGlass(): GlassColors {
    val ink = MaterialTheme.colorScheme.onSurface
    return GlassColors(
        fill = ink.copy(alpha = if (isDarkGlass()) 0.07f else 0.045f),
        hairline = Color.Transparent,
    )
}

/**
 * Constantes de las superficies de vidrio.
 */
object HudSurfaceDefaults {
    const val BACKGROUND_ALPHA: Float = 0.72f
    const val CARD_ALPHA: Float = BACKGROUND_ALPHA
    const val PAD_ALPHA: Float = BACKGROUND_ALPHA
    const val WALK_ALPHA: Float = BACKGROUND_ALPHA
    const val LEGEND_ALPHA: Float = BACKGROUND_ALPHA

    /** Medio dp: en el S24 son un par de píxeles, un filo de luz y no un marco. */
    val HAIRLINE = 0.5.dp

    fun hudColor(
        color: Color,
        alpha: Float = BACKGROUND_ALPHA,
    ): Color = color.copy(alpha = alpha)
}
