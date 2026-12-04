package com.yachay.app.ui.components

/**
 * Un paso atrás dentro de un panel: el rótulo del nivel anterior ("‹ Capas") y cómo volver a él.
 */
class PanelBack(
    val label: String,
    val onBack: () -> Unit,
)
