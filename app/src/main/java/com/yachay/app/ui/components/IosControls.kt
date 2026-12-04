package com.yachay.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * El interruptor de iOS: pista verde al encenderse y un pulgar blanco que se desliza. Mismos
 * parámetros que el `Switch` de Material, para cambiar uno por otro sin tocar la lógica.
 */
@Composable
fun IosSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = iosPalette()
    val track by animateColorAsState(if (checked) palette.green else palette.fill, label = "pista")
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) THUMB_TRAVEL else 0.dp,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
        label = "pulgar",
    )
    val toggle =
        if (onCheckedChange != null) {
            Modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
        } else {
            Modifier
        }
    Box(
        modifier =
            modifier
                .size(width = 51.dp, height = 31.dp)
                .clip(CircleShape)
                .background(track)
                .then(toggle)
                .alpha(if (enabled) 1f else DISABLED_ALPHA)
                .padding(2.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier =
                Modifier
                    .offset(x = thumbOffset)
                    .size(27.dp)
                    .shadow(2.dp, CircleShape)
                    .background(Color.White, CircleShape),
        )
    }
}

/**
 * Un chip de opción: una cápsula gris, azul translúcida con texto azul si está elegida. Reemplaza
 * a los `FilterChip` de Material, que traen borde y marca de verificación.
 */
@Composable
fun IosChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = iosPalette()
    val color = if (selected) palette.blue else MaterialTheme.colorScheme.onSurface
    Box(
        modifier =
            modifier
                .clip(CircleShape)
                .background(if (selected) palette.blue.copy(alpha = 0.15f) else palette.fill)
                .clickable(enabled = enabled, onClick = onClick)
                .alpha(if (enabled) 1f else DISABLED_ALPHA)
                .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides color) {
            androidx.compose.material3.ProvideTextStyle(
                MaterialTheme.typography.labelLarge.copy(
                    color = color,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                ),
                content = label,
            )
        }
    }
}

/** Los tres estilos de botón de iOS que usa la app. */
enum class IosButtonStyle {
    /** Relleno azul, texto blanco: la acción principal de una pantalla. */
    FILLED,

    /** Azul translúcido con texto azul: una acción secundaria visible. */
    TINTED,

    /** Rojo translúcido con texto rojo: una acción que borra o no se puede deshacer. */
    DESTRUCTIVE,

    /** Vidrio claro con texto del color de la letra: una acción neutra (iOS 27). */
    GLASS,
}

/**
 * Botón en cápsula al estilo de iOS. Mismo contenido que un botón de Material (`RowScope`), para
 * reemplazar `Button`, `OutlinedButton` y `FilledTonalButton` sin tocar lo que muestran.
 */
@Composable
fun IosButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: IosButtonStyle = IosButtonStyle.TINTED,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val palette = iosPalette()
    val (container, text) =
        when (style) {
            IosButtonStyle.FILLED -> palette.blue to Color.White
            IosButtonStyle.GLASS -> Color.Transparent to MaterialTheme.colorScheme.onSurface
            IosButtonStyle.TINTED -> palette.blue.copy(alpha = 0.15f) to palette.blue
            IosButtonStyle.DESTRUCTIVE -> palette.red.copy(alpha = 0.15f) to palette.red
        }
    Row(
        modifier =
            modifier
                .heightIn(min = 48.dp)
                .then(
                    when (style) {
                        IosButtonStyle.GLASS -> Modifier.liquidGlass(BUTTON_SHAPE)
                        IosButtonStyle.FILLED -> Modifier.liquidGlass(BUTTON_SHAPE, tint = container)
                        else -> Modifier.clip(BUTTON_SHAPE).background(container)
                    },
                )
                .clickable(enabled = enabled, onClick = onClick)
                .alpha(if (enabled) 1f else DISABLED_ALPHA)
                .padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides text) {
            androidx.compose.material3.ProvideTextStyle(
                MaterialTheme.typography.labelLarge.copy(
                    color = text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            ) { content() }
        }
    }
}

/**
 * Colores para los `TextField`: sin la raya de abajo de Material, con el relleno gris redondeado
 * de los campos de iOS y la etiqueta adentro. Se usa con [IosTextFieldShape].
 */
@Composable
fun iosTextFieldColors(): TextFieldColors {
    val palette = iosPalette()
    return TextFieldDefaults.colors(
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
        errorIndicatorColor = Color.Transparent,
        focusedContainerColor = palette.fill,
        unfocusedContainerColor = palette.fill,
        disabledContainerColor = palette.fill,
        errorContainerColor = palette.red.copy(alpha = 0.12f),
        cursorColor = palette.blue,
        focusedLabelColor = palette.blue,
    )
}

val IosTextFieldShape: Shape = RoundedCornerShape(14.dp)

/** Un texto de valor gris a la derecha de una fila ("5 m", "EPSG:32719"). */
@Composable
fun IosValue(text: String) {
    Text(text, fontSize = 17.sp, color = iosPalette().secondaryLabel, maxLines = 1)
}

/** iOS 27: los botones son cápsulas. */
private val BUTTON_SHAPE = RoundedCornerShape(50)
private val THUMB_TRAVEL = 20.dp
private const val DISABLED_ALPHA = 0.4f
