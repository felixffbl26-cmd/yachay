package com.yachay.app.speech

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.vosk.Model
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/** Estado del modelo de voz en español (se baja una sola vez, unos 40 MB). */
sealed interface SpeechModelState {
    data object Missing : SpeechModelState

    data class Downloading(val progress: Float) : SpeechModelState

    data object Ready : SpeechModelState

    data class Failed(val message: String) : SpeechModelState
}

/**
 * El modelo de reconocimiento de voz de Vosk en español.
 *
 * Funciona **sin internet** una vez bajado: la clase se transcribe en el propio teléfono, gratis y
 * sin que el audio salga del equipo.
 */
class SpeechModelManager(
    context: Context,
    /** "es" o "en". */
    val language: String = "es",
) {
    private val modelUrl = if (language == "en") EN_URL else MODEL_URL
    private val dir = File(context.filesDir, "vosk-$language")
    private val marker = File(dir, ".listo")
    private val _state = MutableStateFlow<SpeechModelState>(if (marker.exists()) SpeechModelState.Ready else SpeechModelState.Missing)
    val state: StateFlow<SpeechModelState> = _state.asStateFlow()

    @Volatile private var model: Model? = null

    val isReady: Boolean get() = marker.exists()

    /** Carga el modelo (1–2 s la primera vez) y lo reutiliza. */
    @Synchronized
    fun load(): Model {
        model?.let { return it }
        check(isReady) { "El modelo de voz no está descargado" }
        return Model(dir.absolutePath).also { model = it }
    }

    suspend fun download() =
        withContext(Dispatchers.IO) {
            if (_state.value is SpeechModelState.Downloading) return@withContext
            _state.value = SpeechModelState.Downloading(0f)
            try {
                dir.deleteRecursively()
                dir.mkdirs()
                val connection = URL(modelUrl).openConnection() as HttpURLConnection
                connection.connectTimeout = 20_000
                connection.readTimeout = 60_000
                val total = connection.contentLengthLong.takeIf { it > 0 } ?: APPROX_SIZE
                CountingStream(connection.inputStream) { read ->
                    _state.value = SpeechModelState.Downloading((read.toFloat() / total).coerceIn(0f, 1f))
                }.use { counted -> unzipFlattening(ZipInputStream(counted)) }
                marker.writeText(modelUrl)
                _state.value = SpeechModelState.Ready
            } catch (e: Exception) {
                dir.deleteRecursively()
                _state.value = SpeechModelState.Failed(e.message ?: e.javaClass.simpleName)
            }
        }

    fun delete() {
        synchronized(this) {
            model?.close()
            model = null
        }
        dir.deleteRecursively()
        _state.value = SpeechModelState.Missing
    }

    /** El zip trae todo dentro de una carpeta `vosk-model-small-es-0.42/`: se la quita. */
    private fun unzipFlattening(zip: ZipInputStream) {
        zip.use {
            var entry = it.nextEntry
            while (entry != null) {
                val relative = entry.name.substringAfter('/', "")
                if (relative.isNotEmpty() && !relative.contains("..")) {
                    val out = File(dir, relative)
                    if (entry.isDirectory) {
                        out.mkdirs()
                    } else {
                        out.parentFile?.mkdirs()
                        FileOutputStream(out).use { fos -> it.copyTo(fos) }
                    }
                }
                entry = it.nextEntry
            }
        }
    }

    private class CountingStream(
        private val inner: java.io.InputStream,
        private val onRead: (Long) -> Unit,
    ) : java.io.InputStream() {
        private var count = 0L
        private var lastReport = 0L

        override fun read(): Int = inner.read().also { if (it >= 0) bump(1) }

        override fun read(b: ByteArray, off: Int, len: Int): Int = inner.read(b, off, len).also { if (it > 0) bump(it.toLong()) }

        private fun bump(n: Long) {
            count += n
            if (count - lastReport > REPORT_EVERY) {
                lastReport = count
                onRead(count)
            }
        }

        override fun close() = inner.close()
    }

    companion object {
        const val MODEL_URL = "https://alphacephei.com/vosk/models/vosk-model-small-es-0.42.zip"
        const val EN_URL = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip"
        private const val APPROX_SIZE = 39_817_833L
        private const val REPORT_EVERY = 256 * 1024L
    }
}
