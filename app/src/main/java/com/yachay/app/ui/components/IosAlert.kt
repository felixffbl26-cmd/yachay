package com.yachay.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

/**
 * Una alerta de iOS: tarjeta angosta centrada, título y mensaje centrados, y abajo "Cancelar" y la
 * acción uno al lado del otro, separados por líneas finas. La acción va en negrita, o en rojo si
 * borra algo. [content] es para lo que haga falta entre el mensaje y los botones (un campo).
 */
@Composable
fun IosAlert(
    title: String,
    message: String?,
    confirm: IosAlertButton,
    onDismiss: () -> Unit,
    content: (@Composable () -> Unit)? = null,
) {
    val palette = iosPalette()
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier =
                Modifier
                    .width(290.dp)
                    .clip(RoundedCornerShape(30.dp))
                    .background(palette.groupFill),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (message != null) {
                    Text(
                        message,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (content != null) Box(Modifier.padding(top = 12.dp)) { content() }
            }
            Box(Modifier.fillMaxWidth().height(HAIRLINE).background(palette.separator))
            Row(modifier = Modifier.fillMaxWidth().height(44.dp)) {
                AlertButton("Cancelar", color = palette.blue, bold = false, onClick = onDismiss)
                Box(Modifier.width(HAIRLINE).fillMaxHeight().background(palette.separator))
                AlertButton(
                    confirm.label,
                    color = if (confirm.destructive) palette.red else palette.blue,
                    bold = true,
                    enabled = confirm.enabled,
                    onClick = confirm.onClick,
                )
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.AlertButton(
    label: String,
    color: androidx.compose.ui.graphics.Color,
    bold: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .clickable(enabled = enabled, onClick = onClick)
                .alpha(if (enabled) 1f else DISABLED_ALPHA),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = color, fontSize = 17.sp, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal)
    }
}

private val HAIRLINE = 0.5.dp
private const val DISABLED_ALPHA = 0.4f
