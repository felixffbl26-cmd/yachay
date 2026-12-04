package com.yachay.app.speech

import com.yachay.app.audio.SAMPLE_RATE
import com.yachay.app.audio.WAV_HEADER_SIZE
import com.yachay.app.audio.bytesToMs
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.FileInputStream

/**
 * Pasa audio PCM (16 kHz mono) por Vosk y arma la transcripción con el minuto de cada frase.
 *
 * Se usa igual en vivo (el servicio de grabación le va pasando lo que escucha) y desde un archivo
 * (re-transcribir o un audio importado).
 */
class Transcriber(model: Model) : AutoCloseable {
    private val recognizer = Recognizer(model, SAMPLE_RATE.toFloat())
    private val lines = StringBuilder()
    private var processedBytes = 0L
    private var segmentStartMs = 0L

    /** Lo que se está diciendo ahora mismo, todavía sin cerrar (para mostrar en vivo). */
    var partial: String = ""
        private set

    val text: String get() = lines.toString().trimEnd()

    /** @return true si se cerró una frase nueva. */
    fun accept(buffer: ByteArray, length: Int): Boolean {
        val finished = recognizer.acceptWaveForm(buffer, length)
        processedBytes += length
        return if (finished) {
            appendLine(JSONObject(recognizer.result).optString("text"))
            partial = ""
            true
        } else {
            partial = JSONObject(recognizer.partialResult).optString("partial")
            false
        }
    }

    /** Cierra la última frase. Llamar al terminar el audio. */
    fun finish(): String {
        appendLine(JSONObject(recognizer.finalResult).optString("text"))
        partial = ""
        return text
    }

    private fun appendLine(sentence: String) {
        val endMs = bytesToMs(processedBytes)
        if (sentence.isNotBlank()) {
            lines.append('[').append(formatClock(segmentStartMs)).append("] ")
                .append(sentence.trim().replaceFirstChar { it.uppercase() }).append('\n')
        }
        segmentStartMs = endMs
    }

    override fun close() = recognizer.close()

    companion object {
        /** Transcribe un WAV completo de la app. @param onProgress fracción 0..1. */
        fun transcribeFile(
            model: Model,
            wav: File,
            onProgress: (Float) -> Unit,
        ): String {
            val total = (wav.length() - WAV_HEADER_SIZE).coerceAtLeast(1)
            Transcriber(model).use { t ->
                FileInputStream(wav).use { input ->
                    input.skip(WAV_HEADER_SIZE.toLong())
                    val buffer = ByteArray(8192)
                    var done = 0L
                    var lastReport = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n <= 0) break
                        t.accept(buffer, n)
                        done += n
                        if (done - lastReport > 32 * 8192) {
                            lastReport = done
                            onProgress(done.toFloat() / total)
                        }
                    }
                }
                return t.finish()
            }
        }
    }
}

/** 754_000 ms → "12:34"; con horas, "1:02:03". */
fun formatClock(ms: Long): String {
    val totalSeconds = ms / 1000
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

/** Una línea de transcripción ya separada: su minuto y su texto. */
data class TranscriptLine(val positionMs: Long, val text: String)

private val LINE = Regex("""^\[(?:(\d+):)?(\d+):(\d{2})]\s*(.*)$""")

fun parseTranscript(transcript: String): List<TranscriptLine> =
    transcript.lineSequence().mapNotNull { line ->
        val m = LINE.find(line.trim()) ?: return@mapNotNull null
        val (h, min, sec, text) = m.destructured
        val ms = ((h.toLongOrNull() ?: 0) * 3600 + min.toLong() * 60 + sec.toLong()) * 1000
        TranscriptLine(ms, text)
    }.toList()

private val CLOCK = Regex("""^\[?(?:(\d+):)?(\d+):(\d{2})]?$""")

/** "12:34" o "[1:02:03]" → milisegundos; null si no es un minuto. */
fun parseClock(text: String): Long? {
    val m = CLOCK.find(text.trim()) ?: return null
    val (h, min, sec) = m.destructured
    return ((h.toLongOrNull() ?: 0) * 3600 + min.toLong() * 60 + sec.toLong()) * 1000
}
