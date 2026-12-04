package com.yachay.app.ai

import com.anthropic.models.beta.messages.BetaContentBlockParam
import com.anthropic.models.beta.messages.BetaRequestDocumentBlock
import com.anthropic.models.messages.MessageCountTokensParams
import com.yachay.app.data.Marker
import com.yachay.app.data.Photo
import com.yachay.app.speech.formatClock

/** Cómo terminó un pedido de apuntes. */
sealed interface NotesResult {
    data class Done(val markdown: String) : NotesResult

    /** Se acabó el espacio de respuesta antes de terminar: hay apuntes, pero cortados. */
    data class Incomplete(val markdown: String) : NotesResult

    data class Failed(val message: String) : NotesResult
}

/**
 * Convierte la transcripción de una clase en apuntes de estudio con Claude.
 *
 * El texto llega en vivo ([onText] se llama con todo lo escrito hasta ahora) para que el usuario vea
 * los apuntes armarse en pantalla en vez de esperar un minuto en blanco.
 */
class NotesGenerator(private val apiKey: () -> String?) {
    private val claude = Claude(apiKey)

    fun generate(
        subject: String,
        title: String,
        transcript: String,
        markers: List<Marker>,
        photos: List<Photo> = emptyList(),
        language: String = "es",
        /** El PDF del profe en base64, si se adjuntó: los apuntes siguen sus diapositivas. */
        slidesPdfBase64: String? = null,
        onText: (String) -> Unit,
    ): NotesResult {
        if (apiKey() == null) return NotesResult.Failed(Claude.MISSING_KEY)
        if (transcript.isBlank()) return NotesResult.Failed("La clase no tiene transcripción todavía.")
        val user = NotesPrompt.user(subject, title, transcript, markers, photos, language, slidesPdfBase64 != null)
        val content =
            buildList {
                if (slidesPdfBase64 != null) {
                    add(
                        BetaContentBlockParam.ofDocument(
                            BetaRequestDocumentBlock.builder().base64Source(slidesPdfBase64).title("Diapositivas del profesor").build(),
                        ),
                    )
                }
                add(BetaContentBlockParam.ofText(user))
            }
        return try {
            val result = claude.deep(NotesPrompt.SYSTEM, content, MAX_TOKENS, onText)
            if (result.truncated) NotesResult.Incomplete(result.text) else NotesResult.Done(result.text)
        } catch (e: Exception) {
            NotesResult.Failed(Claude.describe(e))
        }
    }

    /** Comprueba la clave sin gastar: contar tokens es gratis. */
    fun testKey(apiKey: String): String? =
        try {
            Claude.withClient(apiKey) {
                it.messages().countTokens(
                    MessageCountTokensParams.builder().model(MODEL).addUserMessage("Hola").build(),
                )
            }
            null
        } catch (e: Exception) {
            Claude.describe(e)
        }

    companion object {
        const val MODEL = Models.DEEP
        private const val MAX_TOKENS = 32_000L
    }
}

/** Las instrucciones para la IA. */
object NotesPrompt {
    val SYSTEM =
        """
        Eres un asistente de estudio para un estudiante universitario de Perú. Recibes la transcripción
        automática de una clase grabada en el aula y escribes sus apuntes de estudio en español.

        Sobre la transcripción:
        - La hizo un reconocedor de voz sin conexión: tiene palabras mal reconocidas, sin puntuación y
          con muletillas. Deduce lo que el profesor quiso decir por el contexto, sobre todo en términos
          técnicos, nombres propios y números.
        - Cada línea empieza con el minuto de la clase entre corchetes, por ejemplo [12:34].
        - Puede incluir preguntas de alumnos y ruido del aula: quédate con el contenido de la clase.

        Escribe los apuntes en Markdown con exactamente estas secciones, en este orden, y omite una
        sección solo si de verdad no hay nada que poner:

        ## Resumen
        Entre 4 y 8 líneas: de qué trató la clase y la idea central.

        ## Apuntes
        Esquema jerárquico con subtítulos (###) por tema, viñetas y sangría, siguiendo el orden de la
        clase. Incluye definiciones, procedimientos paso a paso, ejemplos y datos numéricos que dio el
        profesor. Pon en **negrita** los términos clave.

        ## Conceptos clave
        Lista de "**término**: definición breve".

        ## Para el examen y tareas
        Todo lo que el profesor dijo que entra en el examen, tareas, fechas, entregas y avisos, con su
        minuto entre corchetes. Si no dijo nada de esto, escribe "No se mencionaron.".

        ## Tus marcas
        Solo si el estudiante marcó momentos de la clase. Para cada marca: su minuto, de qué se estaba
        hablando, y según el tipo: si es "Importante", por qué importa; si es "No entendí", explícalo
        de nuevo de forma clara y sencilla con un ejemplo; si es "Entra en examen" o "Tarea / fecha",
        qué fue exactamente lo que se dijo.

        ## Preguntas de repaso
        Entre 5 y 8 preguntas para autoevaluarse, cada una con su respuesta corta debajo.

        Fórmulas: escríbelas en LaTeX. Dentro de una línea, entre signos de dólar simples: ${'$'}v = \frac{d}{t}${'$'}.
        Una fórmula importante, sola en su propia línea y entre dobles: ${'$'}${'$'}A = \pi r^2${'$'}${'$'}. Si el profesor
        dicta una fórmula con palabras ("x al cuadrado más dos x"), conviértela: ${'$'}x^2 + 2x${'$'}. No uses
        signos de dólar para dinero: escribe "S/ 20" o "20 soles".

        Avisos del profesor: en "Para el examen y tareas" incluye toda frase como "esto viene en el
        examen", "para el lunes traigan…", "la tarea es…", "el viernes hay práctica", aunque el
        estudiante no la haya marcado.

        Fotos de la pizarra: si recibes <fotos_de_la_pizarra>, úsalas: completan lo que el reconocedor
        de voz no captó (fórmulas, gráficos, nombres). Ponlas en el punto del esquema donde
        corresponden según su minuto y cítalas como "(pizarra, [12:34])".

        Diapositivas del profesor: si se adjunta un PDF, organiza "## Apuntes" siguiendo sus
        diapositivas: un subtítulo ### por tema con el número de diapositiva entre paréntesis, por
        ejemplo "### Error de cierre (diap. 7)", y junta lo que el profesor explicó de cada una.

        Idioma: si la clase está en inglés, escribe los apuntes en español igual, y la primera vez que
        aparezca un término técnico pon el original en inglés entre paréntesis.

        Minutos: cuando cites un momento de la clase escríbelo siempre como [mm:ss] o [h:mm:ss]; el
        estudiante puede tocarlo para escuchar ese momento.

        Reglas:
        - Basa los apuntes en lo que se dijo en la clase. Si agregas una explicación o un ejemplo que
          no salió de la clase, márcalo con "(explicación adicional)".
        - Si un fragmento es imposible de entender, no lo inventes: omítelo.
        - No menciones la transcripción ni sus errores en los apuntes; escribe como si fueran los
          apuntes de un buen compañero.
        - Empieza directamente con "## Resumen", sin títulos ni saludos antes.
        """.trimIndent()

    fun user(
        subject: String,
        title: String,
        transcript: String,
        markers: List<Marker>,
        photos: List<Photo> = emptyList(),
        language: String = "es",
        hasSlides: Boolean = false,
    ): String =
        buildString {
            append("Materia: ").append(subject).append('\n')
            append("Clase: ").append(title).append('\n')
            if (language == "en") append("Idioma de la clase: inglés (escribe los apuntes en español).\n")
            if (hasSlides) append("Se adjuntan las diapositivas del profesor.\n")
            append('\n')
            val read = photos.filter { it.text.isNotBlank() }
            if (read.isNotEmpty()) {
                append("<fotos_de_la_pizarra>\n")
                read.forEach { append('[').append(formatClock(it.positionMs)).append("]\n").append(it.text.trim()).append("\n\n") }
                append("</fotos_de_la_pizarra>\n\n")
            }
            if (markers.isNotEmpty()) {
                append("<marcas_del_estudiante>\n")
                markers.forEach { append('[').append(formatClock(it.positionMs)).append("] ").append(it.kind.label).append('\n') }
                append("</marcas_del_estudiante>\n\n")
            }
            append("<transcripcion>\n").append(transcript).append("\n</transcripcion>")
        }
}
