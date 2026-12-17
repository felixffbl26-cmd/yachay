package com.yachay.app.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.yachay.app.data.TaskKind
import com.yachay.app.speech.parseClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class CardDraft(val front: String, val back: String)

data class TaskDraft(val kind: TaskKind, val text: String, val due: String, val positionMs: Long)

/** Una pregunta de cuestionario: de opción múltiple ([options] con la [correct]) o abierta. */
data class QuizQuestion(
    val question: String,
    val options: List<String>,
    val correct: Int,
    /** Respuesta modelo de una pregunta abierta, o la explicación de la correcta. */
    val explanation: String,
    val topic: String,
) {
    val open: Boolean get() = options.isEmpty()
}

/** Un nodo del mapa conceptual. */
data class ConceptNode(val title: String, val children: List<ConceptNode>)

/** Una clase lista para mandar como contexto al chat o a la guía. */
data class ChatSource(val title: String, val date: String, val text: String, val lectureId: Long = 0, val transcript: String = "")

/**
 * Las herramientas de estudio. La IA del teléfono es lenta y tiene memoria corta, así que cada
 * herramienta le pide poco y lo demás se saca directo del texto:
 * - Tarjetas y cuestionarios: la IA, sección por sección de los apuntes, en un formato de líneas
 *   que un modelo chico escribe bien (P:/R:) en vez de JSON.
 * - Pendientes y mapa conceptual: sin IA (son instantáneos).
 * - Fotos y PDF: lector de texto de Google (ML Kit) dentro del teléfono.
 */
class StudyAi(private val llm: LocalLlm) {
    private fun ready() {
        if (!llm.isReady) throw AiException(Ai.MISSING_MODEL)
    }

    /** Las secciones ### de los apuntes, juntadas hasta [maxChars] cada grupo. */
    private fun sections(
        notes: String,
        maxChars: Int,
    ): List<String> {
        val body = notes.substringAfter("## Apuntes", notes).substringBefore("\n## Conceptos clave").substringBefore("\n## Para el examen")
        val secs = body.split(Regex("(?m)^(?=### )")).map { it.trim() }.filter { it.length > 40 }
        if (secs.isEmpty()) return StudyText.chunks(notes, maxChars)
        val out = ArrayList<String>()
        val sb = StringBuilder()
        for (s in secs) {
            if (sb.isNotEmpty() && sb.length + s.length > maxChars) {
                out += sb.toString()
                sb.setLength(0)
            }
            sb.append(s.take(maxChars)).append("\n\n")
        }
        if (sb.isNotBlank()) out += sb.toString()
        return out
    }

    suspend fun flashcards(
        subject: String,
        notes: String,
        onProgress: (String) -> Unit = {},
    ): List<CardDraft> {
        ready()
        val groups = sections(notes, 5_000).take(5)
        val cards = ArrayList<CardDraft>()
        groups.forEachIndexed { i, g ->
            onProgress("Parte ${i + 1} de ${groups.size}")
            val r =
                llm.generate(
                    """
                    Haces tarjetas de estudio en español a partir de apuntes de clase. Escribe 5 tarjetas:
                    una idea por tarjeta, pregunta corta y respuesta en una o dos líneas. Fórmulas en LaTeX
                    entre ${'$'}. Formato exacto, sin nada más:
                    P: pregunta
                    R: respuesta
                    """.trimIndent(),
                    "Materia: $subject\n\n<apuntes>\n$g\n</apuntes>",
                    maxOutput = 420,
                )
            cards += parseCards(r)
        }
        return cards.distinctBy { StudyText.fold(it.front) }
    }

    suspend fun quiz(
        subject: String,
        notes: String,
    ): List<QuizQuestion> {
        ready()
        val groups = sections(notes, 5_000).take(4)
        val out = ArrayList<QuizQuestion>()
        for (g in groups) {
            val r =
                llm.generate(
                    """
                    Haces preguntas de práctica en español sobre unos apuntes de clase. Escribe 2 preguntas de
                    opción múltiple con 4 opciones y una sola correcta. Formato exacto, sin nada más:
                    P: pregunta
                    A) opción
                    B) opción
                    C) opción
                    D) opción
                    Correcta: letra
                    Explicación: por qué
                    Tema: tema en 2 a 4 palabras
                    """.trimIndent(),
                    "Materia: $subject\n\n<apuntes>\n$g\n</apuntes>",
                    maxOutput = 480,
                    temperature = 0.5,
                )
            out += parseQuiz(r)
        }
        return out.distinctBy { StudyText.fold(it.question) }.take(8)
    }

    /** Los avisos del profe (examen, tareas, cosas que traer) sacados de lo que se dijo. Sin IA. */
    fun tasks(transcript: String): List<TaskDraft> =
        StudyText.notices(transcript).map { n ->
            TaskDraft(n.kind, n.line.text.trim().replaceFirstChar { it.uppercase() }.take(200), n.due, n.line.positionMs)
        }

    /** El mapa conceptual sale del esquema de los apuntes. Sin IA. */
    fun conceptMap(
        title: String,
        notes: String,
    ): ConceptNode = StudyText.conceptMap(title, notes).also { if (it.children.isEmpty()) throw AiException("Los apuntes no tienen temas para armar el mapa. Genera los apuntes primero.") }

    /** Reescribe una parte de los apuntes en palabras sencillas, con un ejemplo. */
    suspend fun explainSimple(
        subject: String,
        section: String,
        onText: (String) -> Unit,
    ): String {
        ready()
        return llm.generate(
            """
            Eres un buen compañero que explica fácil. Reescribe esta parte de los apuntes para que la
            entienda alguien que se perdió la clase: palabras sencillas, frases cortas, una comparación con
            la vida diaria y un ejemplo paso a paso. Máximo 200 palabras, en español. Fórmulas en LaTeX
            entre ${'$'}. Empieza directo, sin saludo.
            """.trimIndent(),
            "Materia: $subject\n\n<parte>\n${section.take(5_000)}\n</parte>",
            maxOutput = 420,
            temperature = 0.5,
            onText = onText,
        )
    }

    /** Lee una foto de la pizarra o de una diapositiva con el lector de texto del teléfono. */
    suspend fun readPhoto(file: File): String =
        withContext(Dispatchers.Default) {
            val bitmap = downscale(file) ?: throw AiException("No se pudo abrir la foto.")
            ocr(bitmap).ifBlank { "(no se lee)" }
        }

    /** El texto de un PDF de diapositivas, página por página: "(diap. 3) …". Máximo 60 páginas. */
    suspend fun readPdf(file: File): String =
        withContext(Dispatchers.Default) {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { pdf ->
                    buildString {
                        for (i in 0 until minOf(pdf.pageCount, 60)) {
                            pdf.openPage(i).use { page ->
                                val scale = 1400f / maxOf(page.width, page.height)
                                val bmp = Bitmap.createBitmap((page.width * scale).toInt(), (page.height * scale).toInt(), Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                val text = ocr(bmp).trim()
                                bmp.recycle()
                                if (text.isNotEmpty()) append("(diap. ").append(i + 1).append(") ").append(text.replace("\n", " · ").take(600)).append('\n')
                            }
                        }
                    }
                }
            }
        }

    /**
     * Responde una pregunta sobre las clases de una materia, citando la clase y el minuto. A la IA
     * sólo le llegan los pedazos de las clases que tienen que ver con la pregunta.
     */
    suspend fun chat(
        subject: String,
        sources: List<ChatSource>,
        history: List<Pair<String, String>>,
        question: String,
        onText: (String) -> Unit,
    ): ChatAnswer {
        ready()
        val passages =
            StudyText.retrieve(
                question + " " + history.lastOrNull()?.first.orEmpty(),
                sources.map { Triple(it.lectureId, it.title, it.text to it.transcript) },
                CHAT_CONTEXT_CHARS,
            )
        if (passages.isEmpty()) return ChatAnswer("En tus clases de $subject no encontré nada sobre eso.", emptyList())
        val context =
            passages.joinToString("\n\n") { p -> "[${StudyText.citation(p)}]\n${p.text}" }
        val previous = history.takeLast(2).joinToString("\n") { (q, a) -> "Estudiante: $q\nAsistente: ${a.take(400)}" }
        val text =
            llm.generate(
                """
                Eres el asistente de estudio de un universitario. Responde su pregunta en español, claro y
                breve, usando SOLO los fragmentos de sus clases que tienes abajo. Al final de cada idea pon
                entre corchetes de qué fragmento sale, copiando su etiqueta, por ejemplo [Clase 3 · 12:34].
                Si los fragmentos no hablan de eso, dilo y no inventes.
                """.trimIndent(),
                buildString {
                    append("Materia: ").append(subject).append("\n\n<fragmentos>\n").append(context).append("\n</fragmentos>\n\n")
                    if (previous.isNotBlank()) append("<conversacion_anterior>\n").append(previous).append("\n</conversacion_anterior>\n\n")
                    append("Pregunta: ").append(question)
                },
                maxOutput = 500,
                onText = onText,
            )
        return ChatAnswer(text, passages.map { it.lectureId }.distinct())
    }

    data class ChatAnswer(val text: String, val lectureIds: List<Long>)

    /**
     * Guía de examen de varias clases. Lo que se puede juntar sin IA se junta directo (temas,
     * fórmulas, avisos de examen); la IA escribe el panorama y el simulacro.
     */
    suspend fun examGuide(
        subject: String,
        lectures: List<ChatSource>,
        onText: (String) -> Unit,
    ): AiText {
        ready()
        val summaries =
            lectures.joinToString("\n\n") { l ->
                val resumen = l.text.substringAfter("## Resumen", "").substringBefore("\n## ").trim()
                val temas = Regex("(?m)^### (.+)$").findAll(l.text).map { it.groupValues[1].trim() }.take(8).joinToString("; ")
                "${l.title}: ${resumen.ifBlank { l.text.take(500) }}\nTemas: $temas"
            }.take(7_000)
        val body =
            buildString {
                append("## Temas\n")
                lectures.forEach { l ->
                    val temas = Regex("(?m)^### (.+)$").findAll(l.text).map { it.groupValues[1].trim() }.toList()
                    append("### ").append(l.title).append(" · ").append(l.date).append('\n')
                    if (temas.isEmpty()) append("- (sin apuntes: genera los apuntes de esta clase)\n") else temas.forEach { append("- ").append(it).append('\n') }
                    append('\n')
                }
                val exam = lectures.flatMap { l -> StudyText.notices(l.transcript).filter { it.kind == TaskKind.EXAM }.map { l.title to it } }
                append("## Lo que el profesor dijo que entra\n")
                if (exam.isEmpty()) append("No se mencionó en estas clases.\n\n") else exam.forEach { (t, n) -> append("- ").append(n.line.text.trim()).append(" — *").append(t).append("*\n") }
                append('\n')
                val formulas = lectures.flatMap { StudyText.formulas(it.text) }.distinct()
                if (formulas.isNotEmpty()) {
                    append("## Fórmulas\n")
                    formulas.forEach { append("- ${'$'}").append(it).append("${'$'}\n") }
                    append('\n')
                }
            }
        onText("_Escribiendo el panorama…_\n\n$body")
        val panorama =
            llm.generate(
                "Escribe en español, en un párrafo de 5 a 7 líneas, qué abarca el examen y cómo se conectan los temas de estas clases. Sin títulos ni saludos.",
                "Materia: $subject\n\n$summaries",
                maxOutput = 300,
            ).trim()
        onText("## Panorama\n$panorama\n\n$body\n\n_Escribiendo el simulacro…_")
        val mock =
            llm.generate(
                """
                Escribe un simulacro de examen en español: 6 preguntas tipo examen sobre estas clases, numeradas.
                Después escribe "Respuestas:" y la respuesta corta de cada una.
                """.trimIndent(),
                "Materia: $subject\n\n$summaries",
                maxOutput = 700,
                temperature = 0.5,
            ).trim()
        val md = "## Panorama\n$panorama\n\n$body## Simulacro\n$mock"
        onText(md)
        return AiText(md, truncated = false)
    }

    companion object {
        private const val CHAT_CONTEXT_CHARS = 7_000

        private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

        suspend fun ocr(bitmap: Bitmap): String =
            suspendCancellableCoroutine { cont ->
                recognizer.process(InputImage.fromBitmap(bitmap, 0))
                    .addOnSuccessListener { cont.resume(it.text) }
                    .addOnFailureListener { cont.resumeWithException(AiException("No se pudo leer el texto: ${it.message}")) }
            }

        /** La foto achicada a 2048 px por lado: el lector de texto no necesita más. */
        fun downscale(file: File): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 2048) sample *= 2
            return BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    }
}

/** El JSON de la respuesta, aunque venga con texto o ``` alrededor. */
internal fun jsonArrayIn(text: String): JSONArray {
    val start = text.indexOf('[')
    val end = text.lastIndexOf(']')
    if (start < 0 || end <= start) throw AiException("La IA respondió en un formato inesperado. Vuelve a intentar.")
    return JSONArray(text.substring(start, end + 1))
}

internal fun jsonObjectIn(text: String): JSONObject {
    val start = text.indexOf('{')
    val end = text.lastIndexOf('}')
    if (start < 0 || end <= start) throw AiException("La IA respondió en un formato inesperado. Vuelve a intentar.")
    return JSONObject(text.substring(start, end + 1))
}

private inline fun <T> JSONArray.mapObjects(transform: (JSONObject) -> T?): List<T> =
    (0 until length()).mapNotNull { i -> optJSONObject(i)?.let(transform) }

private val CARD_Q = Regex("""^\s*(?:\d+[.)]\s*)?(?:\*\*)?(?:P|Pregunta|Q)\s*[:.]\s*(?:\*\*)?\s*(.+)$""", RegexOption.IGNORE_CASE)
private val CARD_A = Regex("""^\s*(?:\*\*)?(?:R|Respuesta|A)\s*[:.]\s*(?:\*\*)?\s*(.+)$""", RegexOption.IGNORE_CASE)

/** Tarjetas en formato "P: … / R: …" (o JSON, por si acaso). */
fun parseCards(text: String): List<CardDraft> {
    if (text.contains("\"frente\"")) {
        return runCatching {
            jsonArrayIn(text).mapObjects { o ->
                val front = o.optString("frente").trim()
                val back = o.optString("reverso").trim()
                if (front.isEmpty() || back.isEmpty()) null else CardDraft(front, back)
            }
        }.getOrDefault(emptyList())
    }
    val out = ArrayList<CardDraft>()
    var q: String? = null
    for (line in text.lines()) {
        CARD_Q.find(line)?.let { q = it.groupValues[1].trim() }
            ?: CARD_A.find(line)?.let { a ->
                val front = q
                if (!front.isNullOrBlank() && a.groupValues[1].isNotBlank()) out += CardDraft(front, a.groupValues[1].trim())
                q = null
            }
    }
    return out
}

private val OPTION = Regex("""^\s*([A-Da-d])[).:-]\s*(.+)$""")

/** Preguntas en formato de líneas (o JSON, por si acaso). Descarta las que vienen mal armadas. */
fun parseQuiz(text: String): List<QuizQuestion> {
    if (text.trimStart().startsWith("[") || text.contains("\"pregunta\"")) {
        return runCatching {
            jsonArrayIn(text).mapObjects { o ->
                val question = o.optString("pregunta").trim()
                val topic = o.optString("tema").trim().ifEmpty { "General" }
                if (question.isEmpty()) return@mapObjects null
                val options = o.optJSONArray("opciones")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
                if (o.optString("tipo") == "abierta" || options.size < 2) {
                    QuizQuestion(question, emptyList(), -1, o.optString("respuesta").ifEmpty { o.optString("explicacion") }, topic)
                } else {
                    val correct = o.optInt("correcta", -1)
                    if (correct !in options.indices) null else QuizQuestion(question, options, correct, o.optString("explicacion"), topic)
                }
            }
        }.getOrDefault(emptyList())
    }
    val out = ArrayList<QuizQuestion>()
    var q: String? = null
    val options = ArrayList<String>()
    var correct = -1
    var explanation = ""
    var topic = ""

    fun flush() {
        val question = q
        if (!question.isNullOrBlank() && options.size >= 3 && correct in options.indices) {
            out += QuizQuestion(question, options.toList(), correct, explanation, topic.ifBlank { "General" })
        }
        q = null
        options.clear()
        correct = -1
        explanation = ""
        topic = ""
    }
    for (line in text.lines()) {
        val t = line.trim().removePrefix("**").replace("**", "")
        when {
            CARD_Q.containsMatchIn(t) -> {
                flush()
                q = CARD_Q.find(t)!!.groupValues[1].trim()
            }
            t.startsWith("Correcta", ignoreCase = true) -> {
                val letter = t.substringAfter(':').trim().firstOrNull { it.isLetter() }?.uppercaseChar()
                correct = if (letter != null) letter - 'A' else -1
            }
            t.startsWith("Explicaci", ignoreCase = true) -> explanation = t.substringAfter(':').trim()
            t.startsWith("Tema", ignoreCase = true) -> topic = t.substringAfter(':').trim()
            OPTION.matches(t) && q != null && options.size < 4 -> options += OPTION.find(t)!!.groupValues[2].trim()
        }
    }
    flush()
    return out
}

fun parseTasks(text: String): List<TaskDraft> =
    jsonArrayIn(text).mapObjects { o ->
        val body = o.optString("texto").trim()
        if (body.isEmpty()) return@mapObjects null
        val kind =
            when (o.optString("tipo").lowercase()) {
                "examen" -> TaskKind.EXAM
                "tarea" -> TaskKind.TASK
                else -> TaskKind.NOTICE
            }
        TaskDraft(kind, body, o.optString("fecha").trim(), parseClock(o.optString("minuto")) ?: 0L)
    }

fun parseConceptMap(text: String): ConceptNode {
    fun node(o: JSONObject): ConceptNode {
        val children = o.optJSONArray("c")
        return ConceptNode(
            o.optString("t").trim(),
            if (children == null) emptyList() else (0 until children.length()).mapNotNull { children.optJSONObject(it)?.let(::node) },
        )
    }
    return node(jsonObjectIn(text)).also { if (it.title.isEmpty()) throw AiException("El mapa salió vacío. Vuelve a intentar.") }
}

fun ConceptNode.toJson(): String = toJsonObject().toString()

private fun ConceptNode.toJsonObject(): JSONObject =
    JSONObject().put("t", title).put("c", JSONArray().apply { children.forEach { put(it.toJsonObject()) } })
