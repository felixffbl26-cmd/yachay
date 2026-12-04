package com.yachay.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * La barra de navegación de iOS con título grande: arriba, "‹ Atrás" en azul a la izquierda y las
 * acciones a la derecha; debajo, el título en negrita a 34 sp alineado a la izquierda.
 *
 * Reemplaza a la `TopAppBar` de Material, con su flecha y su título chico centrado en una franja.
 * Las acciones que antes flotaban en un botón redondo abajo (el "+") pasan acá, como en iOS.
 */
@Composable
fun IosLargeTopBar(
    title: String,
    back: PanelBack? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // iOS 27: el "atrás" es un círculo de vidrio con el chevrón, y las acciones van juntas
            // en una cápsula de vidrio a la derecha.
            if (back != null) {
                GlassIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBackIos,
                    contentDescription = back.label,
                    onClick = back.onBack,
                )
            }
            Spacer(Modifier.weight(1f))
            if (actions != null) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                    GlassCapsule(content = actions)
                }
            }
        }
        Text(
            text = title,
            fontSize = 34.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        )
    }
}
