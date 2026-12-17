package com.yachay.app.ai

import com.yachay.app.data.TaskKind
import com.yachay.app.speech.TranscriptLine
import com.yachay.app.speech.formatClock
import com.yachay.app.speech.parseTranscript
import java.text.Normalizer

/**
 * Lo que se puede sacar de una clase **sin IA**: es instantáneo, no se equivoca y deja a la IA
 * (lenta en un celular) sólo lo que de verdad necesita redactar.
 */
object StudyText {
    /** Corta la transcripción en partes que caben en la memoria corta de la IA, sin partir frases. */
    fun chunks(
        transcript: String,
        maxChars: Int,
    ): List<String> {
        val lines = transcript.lines().filter { it.isNotBlank() }
        val out = ArrayList<String>()
        val sb = StringBuilder()
        for (line in lines) {
            if (sb.isNotEmpty() && sb.length + line.length + 1 > maxChars) {
                out += sb.toString()
                sb.setLength(0)
            }
            // Una sola línea gigante (transcripción sin minutos): se corta por espacios.
            var rest = line
            while (rest.length > maxChars) {
                val cut = rest.lastIndexOf(' ', maxChars).takeIf { it > maxChars / 2 } ?: maxChars
                out += rest.substring(0, cut)
                rest = rest.substring(cut).trimStart()
            }
            sb.append(rest).append('\n')
        }
        if (sb.isNotBlank()) out += sb.toString()
        return out
    }

    private val NOTICE =
        Regex(
            "(examen|evaluaci[oó]n|pr[aá]ctica calificada|parcial|final|entra(?:r[aá])?\\b|tarea|trabajo|entreg|exposici[oó]n|" +
                "traigan|trae[rn]?\\b|lean|leer|para el (?:lunes|martes|mi[eé]rcoles|jueves|viernes|s[aá]bado)|" +
                "pr[oó]xima clase|no se olviden|ojo|importante|homework|assignment|exam|quiz)",
            RegexOption.IGNORE_CASE,
        )

    private val DATE =
        Regex(
            "(el (?:pr[oó]ximo )?(?:lunes|martes|mi[eé]rcoles|jueves|viernes|s[aá]bado|domingo)|ma[nñ]ana|pasado ma[nñ]ana|" +
                "la (?:pr[oó]xima|siguiente) (?:clase|semana)|\\d{1,2} de (?:enero|febrero|marzo|abril|mayo|junio|julio|agosto|setiembre|septiembre|octubre|noviembre|diciembre)|" +
                "fin de (?:mes|ciclo))",
            RegexOption.IGNORE_CASE,
        )

    data class Notice(val line: TranscriptLine, val kind: TaskKind, val due: String)

    /** Las frases del profe que suenan a examen, tarea o aviso, con su minuto. */
    fun notices(transcript: String): List<Notice> =
        parseTranscript(transcript)
            .filter { NOTICE.containsMatchIn(it.text) && it.text.length > 12 }
            .map { l ->
                val t = fold(l.text)
                val kind =
                    when {
                        Regex("examen|evaluacion|practica calificada|parcial|entra\\b|entrara|exam|quiz").containsMatchIn(t) -> TaskKind.EXAM
                        Regex("tarea|trabajo|entreg|exposicion|lean|leer|homework|assignment").containsMatchIn(t) -> TaskKind.TASK
                        else -> TaskKind.NOTICE
                    }
                Notice(l, kind, DATE.find(l.text)?.value ?: "")
            }
            .distinctBy { fold(it.line.text).take(60) }
            .take(15)

    /** Lo que se dijo cerca de un minuto (para explicar una marca del estudiante). */
    fun around(
        transcript: String,
        positionMs: Long,
        windowMs: Long = 45_000,
    ): String =
        parseTranscript(transcript)
            .filter { it.positionMs in (positionMs - windowMs)..(positionMs + windowMs / 3) }
            .joinToString(" ") { it.text }
            .take(900)

    /** Todas las fórmulas de unos apuntes, sin repetir. */
    fun formulas(markdown: String): List<String> =
        com.yachay.app.text.Latex.DOLLARS.findAll(markdown).mapNotNull { com.yachay.app.text.Latex.body(it)?.trim() }.filter { it.length > 2 }.distinct().toList()

    private val BOLD = Regex("""\*\*([^*\n]{2,60})\*\*""")

    /** Los términos en negrita de unos apuntes con la frase donde aparecen: los conceptos clave. */
    fun keyTerms(markdown: String): List<Pair<String, String>> =
        markdown.lines().flatMap { line ->
            BOLD.findAll(line).map { m ->
                val rest = line.substring(m.range.last + 1).trimStart(':', ' ', '-', '—', '–').trim()
                m.groupValues[1].trim().trimEnd(':') to rest.take(140)
            }.toList()
        }.distinctBy { fold(it.first) }.take(15)

    /**
     * El mapa conceptual sale de la forma de los apuntes: el título de la clase al centro, cada
     * subtítulo (###) es una rama y sus viñetas son las hojas.
     */
    fun conceptMap(
        title: String,
        markdown: String,
    ): ConceptNode {
        val branches = ArrayList<ConceptNode>()
        var current: String? = null
        var leaves = ArrayList<ConceptNode>()
        var lastLeaf: Pair<String, ArrayList<ConceptNode>>? = null

        fun closeLeaf() {
            lastLeaf?.let { (t, kids) -> leaves += ConceptNode(t, kids.take(4)) }
            lastLeaf = null
        }

        fun closeBranch() {
            closeLeaf()
            current?.let { if (leaves.isNotEmpty()) branches += ConceptNode(it, leaves.take(6)) }
            leaves = ArrayList()
        }
        var inApuntes = !markdown.contains("## Apuntes")
        for (raw in markdown.lines()) {
            val line = raw.trimEnd()
            if (line.startsWith("## ")) {
                closeBranch()
                current = null
                inApuntes = line.removePrefix("## ").trim().startsWith("Apuntes")
                continue
            }
            if (!inApuntes) continue
            if (line.startsWith("### ")) {
                closeBranch()
                current = short(line.removePrefix("### "), 6)
                continue
            }
            val bullet = Regex("""^(\s*)[-*•]\s+(.*)$""").find(line) ?: Regex("""^(\s*)\d+[.)]\s+(.*)$""").find(line) ?: continue
            if (current == null) current = short(title, 6)
            val depth = bullet.groupValues[1].length
            val text = short(bullet.groupValues[2], 7)
            if (text.isEmpty()) continue
            if (depth == 0) {
                closeLeaf()
                lastLeaf = text to ArrayList()
            } else {
                lastLeaf?.second?.add(ConceptNode(text, emptyList())) ?: run { lastLeaf = text to ArrayList() }
            }
        }
        closeBranch()
        return ConceptNode(short(title, 8), branches.take(7))
    }

    /** Un texto de apuntes acortado a [words] palabras, sin Markdown ni fórmulas largas. */
    fun short(
        text: String,
        words: Int,
    ): String {
        val clean =
            text.replace(Regex("""\[\d{1,2}:\d{2}(?::\d{2})?]"""), "")
                .replace("**", "")
                .replace(Regex("""\$+"""), "")
                .substringBefore(": ")
                .trim()
                .trimEnd('.', ':', ',')
        val parts = clean.split(Regex("\\s+")).filter { it.isNotEmpty() }
        return if (parts.size <= words) parts.joinToString(" ") else parts.take(words).joinToString(" ") + "…"
    }

    /** Sin tildes y en minúsculas, para comparar palabras ("Entropía" = "entropia"). */
    fun fold(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    private val STOP =
        setOf(
            "que", "para", "como", "cual", "cuales", "donde", "cuando", "sobre", "dijo", "profe", "profesor", "clase", "clases",
            "esto", "esta", "este", "pero", "porque", "explica", "explicame", "entonces", "tiene", "hace", "habla", "hablo",
        )

    fun keywords(question: String): List<String> =
        fold(question).split(Regex("[^a-z0-9ñ]+")).filter { it.length > 2 && it !in STOP }.distinct()

    data class Passage(val lectureId: Long, val title: String, val positionMs: Long?, val text: String)

    /**
     * Los pedazos de las clases que más tienen que ver con una pregunta, hasta [maxChars]. La IA del
     * teléfono no puede leer todas las clases de golpe: se le dan sólo los pedazos que importan.
     */
    fun retrieve(
        question: String,
        lectures: List<Triple<Long, String, Pair<String, String>>>,
        maxChars: Int,
    ): List<Passage> {
        val words = keywords(question)
        val passages = ArrayList<Pair<Passage, Double>>()
        for ((id, title, texts) in lectures) {
            val (notes, transcript) = texts
            // Apuntes por sección.
            notes.split(Regex("(?m)^(?=#{2,3} )")).filter { it.isNotBlank() }.forEach { sec ->
                sec.chunked(700).forEach { passages += Passage(id, title, null, it.trim()) to 0.0 }
            }
            // Transcripción en ventanas de ~10 líneas, con su minuto.
            parseTranscript(transcript).chunked(10).forEach { group ->
                passages += Passage(id, title, group.first().positionMs, group.joinToString(" ") { it.text }) to 0.0
            }
        }
        if (passages.isEmpty()) return emptyList()
        val scored =
            passages.map { (p, _) ->
                val t = fold(p.text)
                val score =
                    words.sumOf { w ->
                        val n = Regex(Regex.escape(w)).findAll(t).count()
                        // Palabras raras pesan más que palabras comunes.
                        if (n == 0) 0.0 else (1.0 + kotlin.math.ln(n.toDouble())) * (1.0 + w.length / 6.0)
                    } + if (p.positionMs == null) 0.3 else 0.0
                p to score
            }.sortedByDescending { it.second }
        val out = ArrayList<Passage>()
        var used = 0
        for ((p, s) in scored) {
            if (s <= 0.0 && out.isNotEmpty()) break
            if (used + p.text.length > maxChars) continue
            out += p
            used += p.text.length
        }
        return out
    }

    fun citation(p: Passage): String = p.title + (p.positionMs?.let { " · " + formatClock(it) } ?: "")
}
