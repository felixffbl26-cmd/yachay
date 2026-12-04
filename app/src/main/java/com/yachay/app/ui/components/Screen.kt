package com.yachay.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * El esqueleto de casi todas las pantallas: la barra con título grande y, debajo, el contenido que
 * se desplaza, con aire al final para el dock (si la pantalla lo tiene) o para la barra del sistema.
 */
@Composable
fun IosScreen(
    title: String,
    back: PanelBack? = null,
    withDock: Boolean = false,
    scroll: Boolean = true,
    spacing: Dp = 10.dp,
    actions: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        IosLargeTopBar(title = title, back = back, actions = actions)
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .padding(horizontal = 16.dp)
                    .then(if (withDock) Modifier.padding(bottom = DOCK_CLEARANCE_PORTRAIT + 16.dp) else Modifier.navigationBarsPadding().padding(bottom = 24.dp)),
            verticalArrangement = Arrangement.spacedBy(spacing),
            content = content,
        )
    }
}

/**
 * Una hoja de vidrio centrada (para un resultado de la IA o un menú), con una ✕ de vidrio para
 * cerrarla. En iOS 27 las hojas son tarjetas muy redondeadas que flotan.
 */
@Composable
fun GlassSheet(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 40.dp)
                    .liquidGlass(RoundedCornerShape(34.dp), tint = MaterialTheme.colorScheme.surface)
                    .padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(iosPalette().fill).clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Close, contentDescription = "Cerrar", tint = iosPalette().secondaryLabel, modifier = Modifier.size(18.dp)) }
            }
            Column(Modifier.padding(top = 12.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    }
}

/**
 * Un mosaico de herramienta: ícono en su color, título y una línea. Van de a dos por fila.
 */
@Composable
fun ToolTile(
    icon: ImageVector,
    color: Color,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    onClick: () -> Unit,
) {
    Column(
        modifier =
            modifier
                .heightIn(min = 108.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(iosPalette().groupFill)
                .clickable(enabled = !busy, onClick = onClick)
                .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
            if (busy) {
                androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
            } else {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
            }
        }
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        Text(subtitle, fontSize = 12.sp, lineHeight = 15.sp, color = iosPalette().secondaryLabel)
    }
}

/** Dos mosaicos por fila. */
@Composable
fun TileRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

/** Un texto gris de ayuda, a la altura del contenido de los grupos. */
@Composable
fun Hint(
    text: String,
    color: Color = iosPalette().secondaryLabel,
) {
    Text(text, fontSize = 14.sp, color = color, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
}

/** Un número grande con su etiqueta, para los resúmenes ("12 tarjetas para hoy"). */
@Composable
fun BigStat(
    value: String,
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.clip(RoundedCornerShape(22.dp)).background(iosPalette().groupFill).padding(14.dp),
    ) {
        Text(value, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = color)
        Text(label, fontSize = 13.sp, color = iosPalette().secondaryLabel, textAlign = TextAlign.Start)
    }
}
