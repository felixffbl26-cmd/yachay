package com.yachay.app.ui.components

/** La acción principal de una [IosAlert]: su rótulo, qué hace, y si borra algo. */
class IosAlertButton(
    val label: String,
    val onClick: () -> Unit,
    val destructive: Boolean = false,
    val enabled: Boolean = true,
)
