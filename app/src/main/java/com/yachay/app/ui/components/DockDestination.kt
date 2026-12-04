package com.yachay.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

/** Las pestañas de la barra flotante de vidrio. La búsqueda va aparte, en su círculo (iOS 27). */
enum class DockDestination(
    val id: String,
    val label: String,
    val icon: ImageVector,
) {
    SUBJECTS("home", "Materias", Icons.AutoMirrored.Filled.MenuBook),
    STUDY("study", "Estudiar", Icons.Filled.School),
    RECORD("record", "Grabar", Icons.Default.Mic),
    SETTINGS("settings", "Ajustes", Icons.Default.Settings),
}
