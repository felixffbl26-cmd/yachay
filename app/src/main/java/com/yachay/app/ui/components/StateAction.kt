package com.yachay.app.ui.components

/**
 * Acción interactiva opcional para la vista de estado [StateView].
 */
data class StateAction(
    val label: String,
    val onClick: () -> Unit,
)
