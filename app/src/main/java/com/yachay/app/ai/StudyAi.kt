package com.yachay.app.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.anthropic.models.beta.messages.BetaContentBlockParam
import com.anthropic.models.messages.Base64ImageSource
import com.anthropic.models.messages.ContentBlockParam
import com.yachay.app.data.TaskKind
import com.yachay.app.speech.parseClock
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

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

/** Una clase lista para mandar como contexto al chat. */
data class ChatSource(val title: String, val date: String, val text: String, val lectureId: Long = 0)

/**
 * Las herramientas de estudio: todas con el modelo rápido, y todas a partir de los **apuntes** y no
 * de la transcripción cruda (son 5 a 10 veces más cortos: más barato y con menos ruido).
 */
class StudyAi(apiKey: () -> String?) {
    private val claude = Claude(apiKey)

    fun flashcards(subject: String, notes: String): List<CardDraft> {
        val r =
            claude.fastText(
                """
                Haces tarjetas de estudio (flashcards) en español para un universitario, a partir de sus
                apuntes de clase. Entre 10 y 20 tarjetas: una idea por tarjeta, la pregunta corta y la
                respuesta en una o dos líneas. Cubre definiciones, fórmulas (en LaTeX entre ${'$'}), pasos de
                procedimientos y lo que el profesor dijo que entra en el examen.
                Responde SOLO con un arreglo JSON: [{"frente": "...", "reverso": "..."}]
                """.trimIndent(),
                "Materia: $subject\n\n<apuntes>\n$notes\n</apuntes>",
            )
        return parseCards(r.text)
    }

    fun quiz(subject: String, notes: String): List<QuizQuestion> {
        val r =
            claude.fastText(
                """
                Haces un cuestionario de práctica en español sobre una clase universitaria, a partir de los
                apuntes. 8 preguntas: 6 de opción múltiple (4 opciones, una sola correcta, distractores
                creíbles) y 2 abiertas. Cada una con el tema corto al que pertenece (2 a 4 palabras, el
                mismo texto para preguntas del mismo tema) y una explicación breve. Fórmulas en LaTeX
                entre ${'$'}.
                Responde SOLO con un arreglo JSON:
                [{"tipo": "opcion", "pregunta": "...", "opciones": ["...","...","...","..."], "correcta": 0,
                  "explicacion": "...", "tema": "..."},
                 {"tipo": "abierta", "pregunta": "...", "respuesta": "...", "tema": "..."}]
                """.trimIndent(),
                "Materia: $subject\n\n<apuntes>\n$notes\n</apuntes>",
            )
        return parseQuiz(r.text)
    }

    /** Los avisos del profe que hay que hacer o estudiar, para la lista de pendientes. */
    fun tasks(subject: String, notes: String): List<TaskDraft> {
        val r =
            claude.fastText(
                """
                De los apuntes de una clase, extrae los pendientes que dejó el profesor: lo que entra en el
                examen, tareas, trabajos, cosas que hay que traer, fechas de prácticas y avisos. Nada más.
                tipo: "examen", "tarea" o "aviso". fecha: tal como la dijo ("el viernes", "15 de
                diciembre") o "" si no dijo. minuto: el [mm:ss] de los apuntes, o "" si no aparece.
                Responde SOLO con un arreglo JSON (vacío si no hay nada):
                [{"tipo": "tarea", "texto": "...", "fecha": "...", "minuto": "12:34"}]
                """.trimIndent(),
                "Materia: $subject\n\n<apuntes>\n$notes\n</apuntes>",
                maxTokens = 4_000,
            )
        return parseTasks(r.text)
    }

    fun conceptMap(subject: String, notes: String): ConceptNode {
        val r =
            claude.fastText(
                """
                Haces el mapa conceptual de una clase a partir de sus apuntes. La raíz es el tema de la
                clase; de 3 a 6 ramas principales; cada rama con 1 a 5 hijos; como mucho 3 niveles. Textos
                cortos (de 1 a 6 palabras), sin LaTeX.
                Responde SOLO con JSON: {"t": "tema", "c": [{"t": "...", "c": [...]}]}
                """.trimIndent(),
                "Materia: $subject\n\n<apuntes>\n$notes\n</apuntes>",
                maxTokens = 4_000,
            )
        return parseConceptMap(r.text)
    }

    /** Reescribe una parte de los apuntes en palabras sencillas, con un ejemplo. */
    fun explainSimple(
        subject: String,
        section: String,
        onText: (String) -> Unit,
    ): String =
        claude.fastText(
            """
            Eres un buen compañero que explica fácil. Reescribe la parte de los apuntes que te pasan para
            que la entienda alguien que se perdió la clase: palabras sencillas, frases cortas, una
            analogía de la vida diaria en Perú y un ejemplo resuelto paso a paso. Máximo 250 palabras.
            Markdown simple; fórmulas en LaTeX entre ${'$'}. Empieza directo, sin saludo.
            """.trimIndent(),
            "Materia: $subject\n\n<parte>\n$section\n</parte>",
            maxTokens = 6_000,
            think = true,
            onText = onText,
        ).text

    /** Lee una foto de la pizarra o de una diapositiva: texto, fórmulas y una descripción de gráficos. */
    fun readPhoto(file: File): String {
        val jpeg = downscale(file)
        val image =
            ContentBlockParam.ofImage(
                Base64ImageSource.builder().data(Base64.encodeToString(jpeg, Base64.NO_WRAP)).mediaType(Base64ImageSource.MediaType.IMAGE_JPEG).build(),
            )
        val r =
            claude.fast(
                """
                Transcribes fotos de la pizarra o de diapositivas tomadas en una clase universitaria.
                Copia todo el texto legible en orden; las fórmulas en LaTeX entre ${'$'}; si hay un gráfico,
                tabla o dibujo, descríbelo en una o dos líneas entre corchetes, por ejemplo
                [Gráfico: curva de oferta y demanda que se cruzan en P*]. No agregues nada que no esté.
                Si la foto no se lee, responde solo "(no se lee)".
                """.trimIndent(),
                listOf(image, ContentBlockParam.ofText("Transcribe esta foto.")),
                maxTokens = 4_000,
            )
        return r.text.trim()
    }

    /**
     * Responde una pregunta sobre las clases de una materia, citando la clase y el minuto.
     * [sources] va en caché: las preguntas siguientes de la misma conversación cuestan mucho menos.
     */
    fun chat(
        subject: String,
        sources: List<ChatSource>,
        history: List<Pair<String, String>>,
        question: String,
        onText: (String) -> Unit,
    ): String {
        val context =
            buildString {
                append("Materia: ").append(subject).append("\n\n")
                sources.forEach { s ->
                    append("<clase titulo=\"").append(s.title).append("\" fecha=\"").append(s.date).append("\">\n")
                    append(s.text).append("\n</clase>\n\n")
                }
            }
        return claude.fast(
            """
            Eres el asistente de estudio de un universitario. Respondes preguntas sobre sus clases usando
            SOLO el material de las clases que tienes abajo. Responde en español, claro y breve.
            Cita siempre de dónde sale: al final de la frase pon la cita así: [Título de la clase · mm:ss].
            Si en las clases no se habló de eso, dilo claramente y no lo inventes; puedes agregar una
            explicación general marcada como "(fuera de clase)". Fórmulas en LaTeX entre ${'$'}.
            """.trimIndent(),
            listOf(ContentBlockParam.ofText(question)),
            maxTokens = 6_000,
            think = true,
            context = context,
            history = history,
            onText = onText,
        ).text
    }

    /** Guía de examen que junta varias clases: con el modelo grande, que razona mejor sobre todo junto. */
    fun examGuide(
        subject: String,
        lectures: List<ChatSource>,
        onText: (String) -> Unit,
    ): AiText {
        val user =
            buildString {
                append("Materia: ").append(subject).append("\n\n")
                lectures.forEach { l ->
                    append("<clase titulo=\"").append(l.title).append("\" fecha=\"").append(l.date).append("\">\n").append(l.text).append("\n</clase>\n\n")
                }
            }
        return claude.deep(
            """
            Armas una guía de estudio para el examen a partir de los apuntes de varias clases de una misma
            materia. En español y en Markdown, con estas secciones:
            ## Panorama — qué abarca el examen y cómo se conectan los temas (5 a 8 líneas).
            ## Temas — un ### por tema (no por clase), juntando lo de todas las clases; definiciones,
            fórmulas (LaTeX entre ${'$'}), procedimientos y ejemplos; al final de cada tema, de qué clases sale.
            ## Lo que el profesor dijo que entra — todo aviso de examen de las clases, con la clase.
            ## Fórmulas — todas juntas, en una lista.
            ## Errores comunes — trampas típicas de estos temas.
            ## Simulacro — 10 preguntas tipo examen, con sus respuestas al final.
            Empieza directo con "## Panorama".
            """.trimIndent(),
            listOf(BetaContentBlockParam.ofText(user)),
            32_000,
            onText,
        )
    }

    companion object {
        /** La foto achicada a 1568 px por lado (lo que la IA aprovecha) y en JPEG: sube rápido y cuesta menos. */
        fun downscale(file: File): ByteArray {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1568) sample *= 2
            val bitmap = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample }) ?: throw AiException("No se pudo abrir la foto.")
            val scale = 1568f / maxOf(bitmap.width, bitmap.height)
            val sized = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true) else bitmap
            return ByteArrayOutputStream().use { out ->
                sized.compress(Bitmap.CompressFormat.JPEG, 85, out)
                out.toByteArray()
            }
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

fun parseCards(text: String): List<CardDraft> =
    jsonArrayIn(text).mapObjects { o ->
        val front = o.optString("frente").trim()
        val back = o.optString("reverso").trim()
        if (front.isEmpty() || back.isEmpty()) null else CardDraft(front, back)
    }

fun parseQuiz(text: String): List<QuizQuestion> =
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
