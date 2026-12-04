package com.yachay.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp

/**
 * El "⋯" azul al final de una fila, con el menú de lo que se le puede hacer: renombrar y eliminar.
 *
 * Reemplaza al lápiz y la papelera sueltos en cada fila, que en iOS no existen: ahí esas acciones
 * viven en un menú, y la papelera roja a la vista en cada fila invita a tocarla sin querer.
 */
@Composable
fun IosRowMenu(
    name: String,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = iosPalette()
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreHoriz, contentDescription = "Opciones de $name", tint = palette.blue)
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(14.dp),
            containerColor = palette.groupFill,
        ) {
            DropdownMenuItem(
                text = { Text("Renombrar", color = MaterialTheme.colorScheme.onSurface) },
                onClick = {
                    open = false
                    onRename()
                },
            )
            DropdownMenuItem(
                text = { Text("Eliminar", color = palette.red) },
                onClick = {
                    open = false
                    onDelete()
                },
            )
        }
    }
}
