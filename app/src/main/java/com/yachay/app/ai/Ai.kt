package com.yachay.app.ai

/** Un error de la IA que se puede mostrar tal cual al usuario. */
class AiException(message: String) : Exception(message)

/** El texto que devolvió la IA. [truncated] = se acabó el espacio antes de terminar. */
data class AiText(val text: String, val truncated: Boolean)

object Ai {
    const val MISSING_MODEL = "La IA todavía no está descargada. Ve a Ajustes → Inteligencia artificial."

    /** Un mensaje claro para el usuario, sin trazas técnicas. */
    fun describe(e: Throwable): String =
        when (e) {
            is AiException -> e.message ?: "La IA falló."
            is OutOfMemoryError -> "Al teléfono le faltó memoria para la IA. Cierra otras apps y vuelve a intentar."
            else -> "La IA falló: ${e.message ?: e.javaClass.simpleName}"
        }
}
