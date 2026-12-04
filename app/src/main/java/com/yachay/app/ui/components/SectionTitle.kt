package com.yachay.app.ui.components

import androidx.compose.runtime.Composable

/**
 * Título de sección de una pantalla o panel: el encabezado chico en gris de las listas agrupadas de
 * iOS (ver [IosSectionHeader]). Antes era azul, en negrita y numerado, que es el estilo de Material.
 */
@Composable
fun SectionTitle(text: String) {
    IosSectionHeader(text)
}
