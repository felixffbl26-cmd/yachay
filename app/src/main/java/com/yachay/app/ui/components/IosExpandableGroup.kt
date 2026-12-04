package com.yachay.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Un grupo de filas que se pliega, con el estilo de las listas agrupadas de iOS.
 *
 * ## Por qué plegar
 *
 * El menú de herramientas creció por acumulación hasta veinte filas que hay que recorrer para
 * encontrar cualquier cosa. Plegado, cada familia ocupa una línea y la hoja entra en una pantalla.
 *
 * ## Y por qué la cabecera dice qué hay activo
 *
 * Porque plegar **esconde el estado**, y ese estado hoy se ve de un vistazo: que el vuelo esté
 * encendido, que el GPS esté siguiendo, que se esté midiendo. [summary] lo trae de vuelta al
 * único renglón que queda a la vista. Sin eso, el menú ganaría espacio y perdería lo que más
 * importa adentro de una galería: saber en qué modo está el equipo sin abrir nada.
 */
@Composable
fun IosExpandableGroup(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    /** Qué hay activo adentro, para poder leerlo con el grupo cerrado. `null` si no hay nada. */
    summary: String? = null,
    content: @Composable () -> Unit,
) {
    val palette = iosPalette()
    val chevron by animateFloatAsState(if (expanded) OPEN_DEGREES else 0f, label = "chevron del grupo")
    IosGroup(modifier = modifier) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = HEADER_HEIGHT)
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (summary != null) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.blue,
                )
            }
            Icon(
                imageVector = Icons.Default.ExpandMore,
                contentDescription = if (expanded) "Plegar $title" else "Desplegar $title",
                tint = palette.secondaryLabel,
                modifier = Modifier.size(CHEVRON_SIZE).rotate(chevron),
            )
        }
        // El mismo muelle del resto de los paneles: abrir un grupo se siente igual que abrir una
        // hoja, que es lo que es.
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(panelSpring()) + fadeIn(panelSpring()),
            exit = shrinkVertically(panelSpring()) + fadeOut(panelSpring()),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) { content() }
        }
    }
}

private val HEADER_HEIGHT = 48.dp
private val CHEVRON_SIZE = 20.dp
private const val OPEN_DEGREES = 180f
