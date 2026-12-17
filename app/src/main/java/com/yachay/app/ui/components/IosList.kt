package com.yachay.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Un grupo de filas al estilo de las listas agrupadas de iOS: un bloque redondeado con las filas
 * una debajo de la otra, separadas por una línea finísima que arranca donde empieza el texto.
 *
 * Los separadores los pone el grupo y no cada fila, así ninguna fila tiene que saber si es la
 * última — que es lo que en iOS evita la línea colgando al final del bloque.
 */
@Composable
fun IosGroup(
    modifier: Modifier = Modifier,
    header: String? = null,
    footer: String? = null,
    dividerInset: Dp = 16.dp,
    content: @Composable () -> Unit,
) {
    val palette = iosPalette()
    Column(modifier = modifier.fillMaxWidth()) {
        if (header != null) IosSectionHeader(header)
        // Posiciones de los separadores: las calcula el layout y las lee el dibujo del mismo cuadro.
        val dividers = remember { FloatArrayHolder() }
        Layout(
            content = content,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(GROUP_SHAPE)
                    .background(if (LocalGlassPanelContent.current) contentGlass().fill else palette.groupFill)
                    .border(1.dp, palette.separator, GROUP_SHAPE)
                    .drawWithContent {
                        drawContent()
                        val inset = dividerInset.toPx()
                        dividers.values.forEach { y ->
                            drawLine(
                                palette.separator,
                                Offset(inset, y),
                                Offset(size.width, y),
                                strokeWidth = HAIRLINE_PX,
                            )
                        }
                    },
        ) { measurables, constraints ->
            val placeables = measurables.map { it.measure(constraints.copy(minHeight = 0)) }
            val height = placeables.sumOf { it.height }
            var y = 0
            val bounds = ArrayList<Float>(placeables.size)
            layout(constraints.maxWidth, height) {
                placeables.forEachIndexed { index, placeable ->
                    placeable.placeRelative(0, y)
                    y += placeable.height
                    if (index < placeables.lastIndex && placeable.height > 0) bounds += y.toFloat()
                }
                dividers.values = bounds
            }
        }
        if (footer != null) {
            Text(
                footer,
                fontSize = 13.sp,
                color = palette.secondaryLabel,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp),
            )
        }
    }
}

/** Contenedor mutable sin estado de Compose: se escribe en el layout y se lee al dibujar. */
private class FloatArrayHolder {
    var values: List<Float> = emptyList()
}

/** El título chico en gris que va sobre un grupo, como en Ajustes de iOS. */
@Composable
fun IosSectionHeader(text: String) {
    Text(
        text,
        fontSize = 15.sp,
        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 16.dp, bottom = 8.dp),
    )
}

/**
 * Una fila de lista: ícono opcional, título, subtítulo opcional y algo a la derecha (un
 * interruptor, un valor, una flecha). Si tiene [onClick], toda la fila responde al toque.
 */
@Composable
fun IosRow(
    title: String,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .then(if (onClick != null && enabled) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .alpha(if (enabled) 1f else DISABLED_ALPHA),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (leading != null) leading()
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                fontSize = 17.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    fontSize = 13.sp,
                    color = iosPalette().secondaryLabel,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) trailing()
    }
}

/**
 * Una fila que es sólo una acción: texto azul, o rojo si es destructiva ("Eliminar capa"), como
 * los botones que iOS pone dentro de una lista.
 */
@Composable
fun IosActionRow(
    title: String,
    onClick: () -> Unit,
    destructive: Boolean = false,
    enabled: Boolean = true,
) {
    val palette = iosPalette()
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .alpha(if (enabled) 1f else DISABLED_ALPHA),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(title, fontSize = 17.sp, color = if (destructive) palette.red else palette.blue)
    }
}

/** El ícono de una fila: un trazo en tinta, sin cuadro de color. [color] sólo marca lo que urge. */
@Composable
fun IosIconBadge(
    icon: ImageVector,
    color: Color,
) {
    Box(modifier = Modifier.size(30.dp), contentAlignment = Alignment.Center) {
        val tint = if (color == Color(0xFFFF3B30)) iosPalette().red else iosPalette().blue
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
    }
}

/** La flecha gris ">" de una fila que lleva a otro nivel. */
@Composable
fun IosChevron(value: String? = null) {
    val palette = iosPalette()
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (value != null) {
            Text(value, fontSize = 17.sp, color = palette.secondaryLabel, maxLines = 1)
            Spacer(Modifier.width(4.dp))
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.secondaryLabel.copy(alpha = 0.6f),
        )
    }
}

/** La marca azul de la opción elegida en una lista de opciones (en vez de un botón de radio). */
@Composable
fun IosCheckmark(selected: Boolean) {
    Box(modifier = Modifier.size(22.dp), contentAlignment = Alignment.Center) {
        if (selected) {
            Icon(Icons.Filled.Check, contentDescription = "Elegido", tint = iosPalette().blue)
        }
    }
}

/** iOS 27 redondea mucho más los grupos que las versiones anteriores. */
private val GROUP_SHAPE = RoundedCornerShape(10.dp)

/** Un píxel y medio en el S24: la línea de separación de iOS. */
private const val HAIRLINE_PX = 1.5f
private const val DISABLED_ALPHA = 0.4f
