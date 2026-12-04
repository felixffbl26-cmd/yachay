package com.yachay.app.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Tokens de color canónicos de UKHU (Uso exclusivo interno al paquete `ui.theme`).
 *
 * Ningún archivo fuera de este paquete debe referenciar [YachayColors] directamente:
 * todos los componentes de la aplicación consumen los colores a través de
 * [androidx.compose.material3.MaterialTheme.colorScheme].
 */
internal object YachayColors {
    // Fondos y Superficies (OLED Dark Minero)
    val ObsidianBase = Color(0xFF0A1219) // Fondo absoluto de pantalla
    val SlateSurface = Color(0xFF13202B) // Superficie base de tarjetas Soft UI
    val SlateElevated = Color(0xFF1B2A38) // Modales, bottom sheets y tarjetas flotantes
    val SlateStroke = Color(0xFF26394D) // Borde suave de definición (1dp)
    val SlateDivider = Color(0xFF1E2F3E) // Separadores y bordes sutiles

    // Acento Minero Primario (Alta Visibilidad)
    val MiningAmber = Color(0xFFFFB300) // Acento primario (Botones, Estaciones activas)
    val MiningAmberHover = Color(0xFFFFC107) // Estado presionado / focus
    val MiningAmberContainer = Color(0xFF332400) // Contenedor ámbar profundo
    val MiningAmberText = Color(0xFFFFD54F) // Texto destacado sobre ámbar oscuro

    // Acentos Topográficos Secundarios
    val SteelBlue40 = Color(0xFF2B5876) // Azul acero profundo
    val SteelBlue80 = Color(0xFF9FC6DE) // Azul topográfico claro
    val SteelBlue90 = Color(0xFFD3E6F0) // Azul claro de selección
    val SteelBlue20 = Color(0xFF13202B) // Fondo azul oscuro
    val LaserCyan = Color(0xFF00E5FF) // Vector de rumbo y flecha direccional

    // Jerarquía de Textos
    val TextPrimary = Color(0xFFFFFFFF) // Lectura principal, cifras hero
    val TextSecondary = Color(0xFFB0BEC5) // Unidades, subtítulos, etiquetas
    val TextMuted = Color(0xFF78909C) // Metadatos, coordenadas secundarias

    // Semáforo de Estado y Sensores
    val StatusSuccess = Color(0xFF00E676) // Rumbo seguro, estación fijada, GPS válido
    val StatusWarning = Color(0xFFFF9100) // Ancla antigua, advertencia
    val StatusError = Color(0xFFFF5252) // Desvío, error, pared de choque
}
