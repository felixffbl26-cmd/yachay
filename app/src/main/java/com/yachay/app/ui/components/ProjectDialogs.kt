package com.yachay.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val DATE_FORMAT = DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.forLanguageTag("es-PE"))
private val DEFAULT_BADGE_SIZE = 40.dp

/**
 * La inicial del nombre en un círculo de color determinista derivado del nombre.
 */
@Composable
fun InitialBadge(
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = DEFAULT_BADGE_SIZE,
) {
    val palette = MaterialTheme.colorScheme
    val tones = listOf(palette.primary, palette.secondary, palette.tertiary, palette.error)
    val tone = tones[(name.hashCode().mod(tones.size))]
    Surface(
        color = tone,
        shape = CircleShape,
        modifier = modifier.size(size),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text =
                    name
                        .trim()
                        .take(1)
                        .uppercase()
                        .ifBlank { "?" },
                style = MaterialTheme.typography.titleMedium,
                color = palette.surface,
            )
        }
    }
}

/**
 * Diálogo de confirmación para borrado en cascada.
 */
@Composable
fun ConfirmDeleteDialog(
    what: String,
    consequence: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    IosAlert(
        title = "¿Eliminar $what?",
        message = consequence,
        confirm = IosAlertButton("Eliminar", onConfirm, destructive = true),
        onDismiss = onDismiss,
    )
}

fun deleteConsequence(lectureCount: Int): String =
    when (lectureCount) {
        0 -> "No tiene clases, así que no se pierde nada más. Esto no se puede deshacer."
        1 -> "Se elimina también su clase, con el audio y los apuntes. Esto no se puede deshacer."
        else ->
            "Se eliminan también sus $lectureCount clases, con sus audios y apuntes. Esto no se puede deshacer."
    }

fun formatDate(epochMs: Long): String = DATE_FORMAT.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))

/**
 * Diálogo con campo de texto para crear o renombrar entidades.
 */
@Composable
fun NameDialog(
    title: String,
    confirmLabel: String,
    initialName: String = "",
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    IosAlert(
        title = title,
        message = null,
        confirm =
            IosAlertButton(
                confirmLabel,
                onClick = { if (name.isNotBlank()) onConfirm(name.trim()) },
                enabled = name.isNotBlank() && name.trim() != initialName,
            ),
        onDismiss = onDismiss,
    ) {
        TextField(
            value = name,
            onValueChange = { name = it },
            placeholder = { Text("Nombre") },
            singleLine = true,
            shape = IosTextFieldShape,
            colors = iosTextFieldColors(),
        )
    }
}
