package com.yachay.app.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild

/**
 * El estado de desenfoque de la pantalla: el contenido lo marca como fuente y las piezas de vidrio
 * que flotan encima (el dock) lo desenfocan.
 */
val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }

/** El desenfoque real sólo existe desde Android 12; antes, el vidrio es un velo más opaco. */
val canBlur: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/**
 * Liquid Glass de iOS 27: un cuerpo translúcido (desenfocado si hay [haze]), un filo de luz que
 * es más brillante arriba a la izquierda, como si la luz viniera de ahí, y un brillo interior
 * suave en la mitad de arriba.
 *
 * [tint] tiñe el vidrio (el botón principal azul, una tarjeta de aviso roja) sin volverlo opaco.
 */
@Composable
fun Modifier.liquidGlass(
    shape: Shape,
    tint: Color? = null,
    haze: HazeState? = null,
): Modifier {
    val dark = isDarkGlass()
    val base = tint ?: if (dark) Color(0xFF2C2C2E) else Color.White
    val blurring = haze != null && canBlur
    val alpha =
        when {
            tint != null -> if (blurring) 0.72f else 0.88f
            blurring -> if (dark) 0.42f else 0.55f
            else -> if (dark) 0.88f else 0.92f
        }
    val rim =
        Brush.linearGradient(
            colors =
                listOf(
                    Color.White.copy(alpha = if (dark) 0.42f else 0.95f),
                    Color.White.copy(alpha = if (dark) 0.06f else 0.30f),
                    Color.White.copy(alpha = if (dark) 0.20f else 0.70f),
                ),
            start = Offset.Zero,
            end = Offset.Infinite,
        )
    val glow = Color.White.copy(alpha = if (dark) 0.07f else 0.35f)
    val body =
        if (blurring) {
            Modifier.hazeChild(
                state = haze!!,
                style = HazeStyle(backgroundColor = MaterialTheme.colorScheme.background, tint = HazeTint(base.copy(alpha = alpha)), blurRadius = 24.dp, noiseFactor = 0f),
            )
        } else {
            Modifier.background(base.copy(alpha = alpha), shape)
        }
    return this
        .clip(shape)
        .then(body)
        .drawWithContent {
            drawRect(Brush.verticalGradient(listOf(glow, Color.Transparent), endY = size.height * 0.55f))
            drawContent()
        }.border(0.8.dp, rim, shape)
}

/**
 * Botón redondo de vidrio, como los de las barras de iOS 27 (atrás, compartir, "+").
 */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    enabled: Boolean = true,
) {
    Box(
        modifier =
            Modifier
                .size(44.dp)
                .liquidGlass(CircleShape)
                .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = if (enabled) tint else tint.copy(alpha = 0.35f), modifier = Modifier.size(21.dp))
    }
}

/** Varias acciones juntas en una sola cápsula de vidrio, como agrupa iOS 27 los botones de una barra. */
@Composable
fun GlassCapsule(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.liquidGlass(CircleShape).padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
