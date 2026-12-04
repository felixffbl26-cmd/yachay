package com.yachay.app.ui.components

/** Todo lo que decide cómo se ve el dock ahora mismo. */
class DockNavigationState(
    val currentRoute: String,
    val isLandscape: Boolean,
    /** Punto rojo sobre "Grabar" mientras hay una clase grabándose. */
    val recording: Boolean = false,
    /** Tarjetas por repasar hoy: el número sobre "Estudiar". */
    val dueCards: Int = 0,
    val destinations: List<DockDestination> = DockDestination.entries,
)
