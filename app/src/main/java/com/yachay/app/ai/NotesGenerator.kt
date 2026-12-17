package com.yachay.app.ai

import com.yachay.app.data.Marker
import com.yachay.app.data.MarkerKind
import com.yachay.app.data.Photo
import com.yachay.app.data.TaskKind
import com.yachay.app.speech.formatClock
import com.yachay.app.speech.parseTranscript

/** Cómo terminó un pedido de apuntes. */
sealed interface NotesResult {
    data class Done(val markdown: String) : NotesResult

    /** Se acabó el espacio de respuesta antes de terminar: hay apuntes, pero cortados. */
    data class Incomplete(val markdown: String) : NotesResult

    data class Failed(val message: String) : NotesResult
}

/**
 * Convierte la transcripción de una clase en apuntes con la IA del teléfono.
 *
 * La IA local tiene memoria corta (unas pocas páginas), así que una clase de una hora no le cabe
 * entera. Por eso los apuntes se arman en partes:
 * 1. La clase se corta en tramos y la IA hace los apuntes de cada tramo (lo único lento).
 * 2. Lo que no necesita IA se saca directo del texto, al instante y sin errores: los avisos de
 *    examen y tareas, las fórmulas, los conceptos en negrita y lo que se dijo en cada marca.
 * 3. La IA escribe el resumen y las preguntas de repaso a partir de los apuntes ya hechos (cortos).
 */
class NotesGenerator(private val llm: LocalLlm) {
    suspend fun generate(
        subject: String,
        title: String,
        transcript: String,
        markers: List<Marker>,
        photos: List<Photo> = emptyList(),
        language: String = "es",
        /** El texto de las diapositivas del profe (leído de su PDF), si se adjuntó. */
        slidesText: String? = null,
        /** Lo que el estudiante pidió en su perfil (largo de los apuntes, su carrera…). */
        profileHint: String = "",
        /** Se llama al terminar cada parte con lo escrito hasta ahí, para guardarlo. */
        onPartDone: suspend (done: Int, total: Int, markdown: String) -> Unit = { _, _, _ -> },
        onText: (String) -> Unit,
    ): NotesResult {
        if (transcript.isBlank()) return NotesResult.Failed("La clase no tiene transcripción todavía.")
        if (!llm.isReady) return NotesResult.Failed(Ai.MISSING_MODEL)
        return try {
            val parts = StudyText.chunks(transcript, CHUNK_CHARS)
            val written = ArrayList<String>()
            var truncated = false
            for ((i, chunk) in parts.withIndex()) {
                val header = "_Escribiendo la parte ${i + 1} de ${parts.size}…_\n\n"
                val lines = parseTranscript(chunk)
                val from = lines.firstOrNull()?.positionMs ?: 0L
                val to = lines.lastOrNull()?.positionMs ?: Long.MAX_VALUE
                val board = photos.filter { it.text.isNotBlank() && it.positionMs in from..to + 30_000 }
                val text =
                    llm.generate(
                        NotesPrompt.partSystem(profileHint),
                        NotesPrompt.part(subject, title, chunk, board, language, i + 1, parts.size),
                        maxOutput = PART_TOKENS,
                    ) { partial -> onText(header + (written + partial).joinToString("\n\n")) }
                val clean = NotesPrompt.tidyPart(text)
                if (clean.isNotBlank()) written += clean
                onPartDone(i + 1, parts.size, written.joinToString("\n\n"))
                // Si la parte llegó al tope de palabras, quedó cortada.
                if (text.length > PART_TOKENS * 4) truncated = true
            }
            if (written.isEmpty()) return NotesResult.Failed("La IA no pudo escribir apuntes de esta clase. Vuelve a intentar.")
            val body = written.joinToString("\n\n")

            onText("_Escribiendo el resumen…_\n\n$body")
            val summary =
                llm.generate(
                    NotesPrompt.SUMMARY_SYSTEM,
                    "Materia: $subject\nClase: $title\n\n<apuntes>\n${body.take(SUMMARY_INPUT)}\n</apuntes>" +
                        (slidesText?.let { "\n\n<diapositivas>\n${it.take(1500)}\n</diapositivas>" } ?: ""),
                    maxOutput = 260,
                ).trim()

            val doubts = markers.filter { it.kind == MarkerKind.DOUBT }.take(3)
            val explained = HashMap<Long, String>()
            for (m in doubts) {
                val said = StudyText.around(transcript, m.positionMs)
                if (said.isBlank()) continue
                onText("_Explicando lo que marcaste como «No entendí»…_\n\n$body")
                explained[m.id] =
                    llm.generate(
                        NotesPrompt.EXPLAIN_SYSTEM,
                        "Materia: $subject\nLo que dijo el profesor:\n$said",
                        maxOutput = 220,
                    ).trim()
            }

            onText("_Escribiendo preguntas de repaso…_\n\n$body")
            val questions =
                llm.generate(
                    NotesPrompt.QUESTIONS_SYSTEM,
                    "Materia: $subject\n\n<resumen>\n$summary\n</resumen>\n\n<apuntes>\n${body.take(QUESTIONS_INPUT)}\n</apuntes>",
                    maxOutput = 450,
                ).trim()

            val md = NotesPrompt.assemble(summary, body, transcript, markers, explained, questions, slidesText)
            onText(md)
            if (truncated) NotesResult.Incomplete(md) else NotesResult.Done(md)
        } catch (e: Exception) {
            NotesResult.Failed(Ai.describe(e))
        }
    }

    companion object {
        // Cabe aunque el motor use la memoria por defecto del modelo (4096 tokens): ~2300 de texto,
        // ~400 de instrucciones y hasta 700 de respuesta.
        const val CHUNK_CHARS = 7_000
        const val PART_TOKENS = 700
        // Tienen que caber en 4096 tokens junto con las instrucciones y la respuesta.
        private const val SUMMARY_INPUT = 8_000
        private const val QUESTIONS_INPUT = 7_000
    }
}

/** Las instrucciones para la IA y el armado final de los apuntes. */
object NotesPrompt {
    fun partSystem(profileHint: String): String =
        """
        Eres un asistente de estudio. Recibes un tramo de la transcripción automática de una clase
        universitaria y escribes sus apuntes en español, en Markdown.
        La transcripción tiene errores de reconocimiento de voz: deduce lo que el profesor quiso decir.
        Cada línea empieza con el minuto entre corchetes, por ejemplo [12:34].

        Formato:
        ### Tema
        - idea principal con los **términos clave** en negrita [mm:ss]
          - detalle, ejemplo o dato numérico

        Reglas:
        - Un ### por cada tema del tramo, en el orden de la clase.
        - Fórmulas en LaTeX entre signos de dólar: ${'$'}v = \frac{d}{t}${'$'}. "x al cuadrado" es ${'$'}x^2${'$'}.
        - Si la clase está en inglés, escribe en español y pon el término en inglés entre paréntesis.
        - No inventes nada que no se haya dicho. Sin saludos ni introducciones: empieza con ###.
        $profileHint
        """.trimIndent()

    fun part(
        subject: String,
        title: String,
        chunk: String,
        photos: List<Photo>,
        language: String,
        index: Int,
        total: Int,
    ): String =
        buildString {
            append("Materia: ").append(subject).append('\n')
            append("Clase: ").append(title).append(" (parte ").append(index).append(" de ").append(total).append(")\n")
            if (language == "en") append("La clase está en inglés: escribe los apuntes en español.\n")
            if (photos.isNotEmpty()) {
                append("\n<pizarra>\n")
                photos.forEach { append('[').append(formatClock(it.positionMs)).append("] ").append(it.text.trim().take(800)).append('\n') }
                append("</pizarra>\n")
            }
            append("\n<transcripcion>\n").append(chunk.trim()).append("\n</transcripcion>")
        }

    /** Los modelos chicos a veces escriben títulos ## o un saludo: se deja sólo el esquema. */
    fun tidyPart(text: String): String {
        val lines = text.trim().lines().map { it.trimEnd() }
        val start = lines.indexOfFirst { it.startsWith("#") || it.trimStart().startsWith("-") || it.trimStart().startsWith("*") }
        if (start < 0) return text.trim()
        return lines.drop(start).joinToString("\n") { l ->
            when {
                l.startsWith("#### ") -> "### " + l.removePrefix("#### ")
                l.startsWith("## ") -> "### " + l.removePrefix("## ")
                l.startsWith("# ") -> "### " + l.removePrefix("# ")
                else -> l
            }
        }.replace(Regex("\n{3,}"), "\n\n").trim()
    }

    val SUMMARY_SYSTEM =
        """
        Escribe el resumen de una clase universitaria a partir de sus apuntes, en español: entre 4 y 6
        líneas en un solo párrafo, de qué trató la clase y la idea central. Sin títulos, sin viñetas,
        sin saludos.
        """.trimIndent()

    val EXPLAIN_SYSTEM =
        """
        Un estudiante no entendió esta parte de la clase. Explícala de nuevo en español, fácil y en
        pocas líneas (máximo 80 palabras), con un ejemplo sencillo. Sin saludos.
        """.trimIndent()

    val QUESTIONS_SYSTEM =
        """
        Escribe 5 preguntas de repaso en español sobre la clase, con su respuesta corta.
        Formato exacto, sin nada más:
        1. ¿Pregunta?
           - Respuesta corta.
        """.trimIndent()

    fun assemble(
        summary: String,
        body: String,
        transcript: String,
        markers: List<Marker>,
        explained: Map<Long, String>,
        questions: String,
        slidesText: String?,
    ): String =
        buildString {
            append("## Resumen\n").append(summary.ifBlank { "—" }).append("\n\n")
            append("## Apuntes\n").append(body).append("\n\n")

            val terms = StudyText.keyTerms(body)
            if (terms.isNotEmpty()) {
                append("## Conceptos clave\n")
                terms.forEach { (t, d) -> append("- **").append(t).append("**").append(if (d.isNotBlank()) ": $d" else "").append('\n') }
                append('\n')
            }

            val formulas = StudyText.formulas(body)
            if (formulas.isNotEmpty()) {
                append("## Fórmulas\n")
                formulas.forEach { append("- ${'$'}").append(it).append("${'$'}\n") }
                append('\n')
            }

            append("## Para el examen y tareas\n")
            val notices = StudyText.notices(transcript)
            if (notices.isEmpty()) {
                append("No se mencionaron.\n\n")
            } else {
                notices.forEach { n ->
                    val icon = when (n.kind) { TaskKind.EXAM -> "📝"; TaskKind.TASK -> "📌"; TaskKind.NOTICE -> "📣" }
                    append("- ").append(icon).append(' ').append(n.line.text.trim().replaceFirstChar { it.uppercase() })
                    if (n.due.isNotBlank()) append(" — **").append(n.due).append("**")
                    append(" [").append(formatClock(n.line.positionMs)).append("]\n")
                }
                append('\n')
            }

            if (markers.isNotEmpty()) {
                append("## Tus marcas\n")
                markers.sortedBy { it.positionMs }.forEach { m ->
                    append("- **[").append(formatClock(m.positionMs)).append("] ").append(m.kind.emoji).append(' ').append(m.kind.label).append("**")
                    val said = StudyText.around(transcript, m.positionMs, 25_000).take(220)
                    if (said.isNotBlank()) append(": «").append(said.trim()).append("…»")
                    append('\n')
                    explained[m.id]?.takeIf { it.isNotBlank() }?.let { append("  - ").append(it.replace("\n", " ")).append('\n') }
                }
                append('\n')
            }

            if (!slidesText.isNullOrBlank()) {
                append("## De las diapositivas\n")
                slidesText.split(Regex("(?m)^(?=\\(diap\\. \\d+\\))")).filter { it.isNotBlank() }.take(40).forEach { slide ->
                    val first = slide.trim().lines().take(2).joinToString(" — ").take(140)
                    append("- ").append(first).append('\n')
                }
                append('\n')
            }

            if (questions.isNotBlank()) append("## Preguntas de repaso\n").append(questions).append('\n')
        }.trim()
}
