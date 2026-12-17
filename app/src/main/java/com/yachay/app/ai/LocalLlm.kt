package com.yachay.app.ai

import android.content.Context
import android.os.Process
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import com.google.ai.edge.litertlm.ActivationDataType
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** Un modelo de IA que corre dentro del teléfono (sin internet, sin clave, gratis). */
enum class LocalModel(
    val label: String,
    val detail: String,
    val fileName: String,
    val url: String,
    /** Tokens de contexto que se le piden al motor (entrada + salida). */
    val contextTokens: Int,
) {
    LIGERO(
        "Ligero",
        "Qwen3 0.6B · 343 MB · rápida en celulares nuevos (procesador con instrucciones de IA)",
        "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
        "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
        8192,
    ),
    COMPATIBLE(
        "Compatible",
        "Qwen3 0.6B · 614 MB · la misma IA, para celulares de gama media y baja",
        "Qwen3-0.6B.litertlm",
        "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B.litertlm",
        4096,
    ),
    CALIDAD(
        "Mejor calidad",
        "Gemma 4 E2B · 2,6 GB · apuntes mucho mejores, necesita 6 GB de RAM",
        "gemma-4-E2B-it.litertlm",
        "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
        8192,
    ),
}

sealed interface LocalModelState {
    data object Missing : LocalModelState

    data class Downloading(val progress: Float, val mb: Long, val totalMb: Long) : LocalModelState

    data object Ready : LocalModelState

    data class Failed(val message: String) : LocalModelState
}

/**
 * La IA de Yachay: un modelo pequeño que se baja una vez y después corre en el procesador del
 * teléfono. No necesita clave ni internet, y nada de la clase sale del equipo.
 *
 * Sólo hay un motor cargado a la vez (pesa cientos de MB en RAM) y un trabajo a la vez: los
 * pedidos se encolan con [lock].
 */
class LocalLlm(private val context: Context) {
    private val prefs = context.getSharedPreferences("ia_local", Context.MODE_PRIVATE)
    private val dir = File(context.filesDir, "ia").apply { mkdirs() }

    /**
     * La IA que mejor anda en este procesador. Los procesadores sin "dot product" (Snapdragon 680/685,
     * Helio G85…, muy comunes en gama media) son lentísimos con el modelo de 4 bits: ahí conviene el
     * de 8 bits, que pesa más pero escribe varias veces más rápido.
     */
    private val cpuFeatures: String = runCatching { File("/proc/cpuinfo").readText() }.getOrDefault("")
    private val cpuHasFp16 = cpuFeatures.contains("asimdhp")

    val recommended: LocalModel = if (cpuFeatures.contains("asimddp")) LocalModel.LIGERO else LocalModel.COMPATIBLE

    /** El modelo en uso: el que eligió la persona en Ajustes o, si nunca eligió, el recomendado. */
    var model: LocalModel =
        runCatching { LocalModel.valueOf(prefs.getString("elegido", null) ?: "") }.getOrDefault(recommended)
        private set

    private val _state = MutableStateFlow(stateOf(model))
    val state: StateFlow<LocalModelState> = _state.asStateFlow()

    private val lock = Mutex()

    /**
     * Un hilo propio, con menos prioridad que la pantalla: los hilos del motor la heredan y la app
     * sigue fluida mientras la IA escribe.
     */
    private val dispatcher =
        Executors.newSingleThreadExecutor { task ->
            Thread({
                Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT + 5)
                task.run()
            }, "yachay-ia")
        }.asCoroutineDispatcher()
    private var engine: Engine? = null
    private var engineModel: LocalModel? = null

    val isReady: Boolean get() = fileOf(model).let { it.exists() && marker(model).exists() }

    fun isDownloaded(m: LocalModel): Boolean = fileOf(m).exists() && marker(m).exists()

    private fun fileOf(m: LocalModel) = File(dir, m.fileName)

    private fun marker(m: LocalModel) = File(dir, m.fileName + ".listo")

    private fun stateOf(m: LocalModel): LocalModelState = if (isDownloaded(m)) LocalModelState.Ready else LocalModelState.Missing

    /** Cambia de modelo. Si el nuevo no está bajado, hay que llamar a [download]. */
    suspend fun select(m: LocalModel) {
        lock.withLock {
            closeEngine()
            model = m
            prefs.edit().putString("elegido", m.name).apply()
            _state.value = stateOf(m)
        }
    }

    /** Borra un modelo que ya no se usa (libera espacio). */
    suspend fun delete(m: LocalModel) {
        lock.withLock {
            if (engineModel == m) closeEngine()
            fileOf(m).delete()
            marker(m).delete()
            File(dir, m.fileName + ".part").delete()
            if (m == model) _state.value = LocalModelState.Missing
        }
    }

    /**
     * Baja el modelo elegido. Si se corta (sin señal, se cerró la app) continúa desde donde quedó
     * la próxima vez, en vez de empezar de cero.
     */
    suspend fun download() =
        withContext(Dispatchers.IO) {
            val m = model
            if (isDownloaded(m) || _state.value is LocalModelState.Downloading) return@withContext
            val part = File(dir, m.fileName + ".part")
            _state.value = LocalModelState.Downloading(0f, part.length() / MB, 0)
            try {
                var attempts = 0
                while (true) {
                    try {
                        fetch(m, part)
                        break
                    } catch (e: java.io.IOException) {
                        // Un corte de red a mitad: se reintenta desde lo ya bajado.
                        if (++attempts >= 5) throw e
                        kotlinx.coroutines.delay(3_000L * attempts)
                    }
                }
                if (!part.renameTo(fileOf(m))) error("No se pudo guardar el modelo")
                marker(m).writeText(m.url)
                if (model == m) _state.value = LocalModelState.Ready
                // El modelo de 4 bits que se bajó antes y no sirve en este procesador: se borra solo.
                if (m == recommended && m != LocalModel.LIGERO && prefs.getString("elegido", null) == null) {
                    fileOf(LocalModel.LIGERO).delete()
                    marker(LocalModel.LIGERO).delete()
                }
            } catch (e: Exception) {
                _state.value = LocalModelState.Failed(downloadError(e))
            }
        }

    private fun fetch(
        m: LocalModel,
        part: File,
    ) {
        val have = part.length()
        val c = URL(m.url).openConnection() as HttpURLConnection
        c.connectTimeout = 20_000
        c.readTimeout = 60_000
        c.instanceFollowRedirects = true
        if (have > 0) c.setRequestProperty("Range", "bytes=$have-")
        val code = c.responseCode
        val append = code == HttpURLConnection.HTTP_PARTIAL
        if (code == 416) return // ya estaba completo
        if (code != HttpURLConnection.HTTP_OK && !append) error("El servidor respondió $code")
        val start = if (append) have else 0L
        val total = start + c.contentLengthLong.coerceAtLeast(0)
        val free = dir.usableSpace
        if (total - start > free) error("No hay espacio: faltan ${(total - start - free) / MB + 1} MB libres en el teléfono")
        c.inputStream.use { input ->
            FileOutputStream(part, append).use { out ->
                val buf = ByteArray(256 * 1024)
                var done = start
                var last = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    done += n
                    if (done - last > 2 * MB) {
                        last = done
                        _state.value = LocalModelState.Downloading(if (total > 0) done.toFloat() / total else 0f, done / MB, total / MB)
                    }
                }
            }
        }
        if (total > 0 && part.length() < total) throw java.io.IOException("Descarga incompleta")
    }

    private fun downloadError(e: Exception): String =
        when (e) {
            is java.net.UnknownHostException -> "Sin internet. Conéctate a una red y vuelve a intentar."
            is java.net.SocketTimeoutException -> "La conexión está muy lenta. Vuelve a intentar con wifi."
            else -> e.message ?: e.javaClass.simpleName
        }

    /**
     * Le pide un texto a la IA y lo va entregando mientras se escribe.
     *
     * Cada pedido es una conversación nueva: el modelo no recuerda pedidos anteriores (así cabe
     * más texto de la clase en su memoria corta).
     */
    suspend fun generate(
        system: String,
        prompt: String,
        maxOutput: Int = 1024,
        temperature: Double = 0.3,
        onText: (String) -> Unit = {},
    ): String =
        withContext(dispatcher) {
            lock.withLock {
                val e = engineFor(model)
                val config =
                    ConversationConfig(
                        systemInstruction = Contents.of(system),
                        samplerConfig = SamplerConfig(topK = 20, topP = 0.9, temperature = temperature, seed = 1),
                        maxOutputToken = maxOutput,
                        thinkingConfig = ThinkingConfig(enableThinking = false),
                    )
                e.createConversation(config).use { conversation ->
                    val sb = StringBuilder()
                    conversation.sendMessageAsync(prompt).collect { piece ->
                        sb.append(piece.toString())
                        onText(clean(sb.toString()))
                    }
                    clean(sb.toString())
                }
            }
        }

    private fun engineFor(m: LocalModel): Engine {
        engine?.let { if (engineModel == m) return it }
        closeEngine()
        if (!isDownloaded(m)) throw AiException("Primero hay que bajar la IA (Ajustes → Inteligencia artificial).")
        val e =
            Engine(
                EngineConfig(
                    modelPath = fileOf(m).absolutePath,
                    // Sin decirle cuántos núcleos usar, el motor usa pocos: 4 es lo que más rinde en
                    // celulares (los núcleos grandes) sin trabar el resto del teléfono.
                    backend = Backend.CPU(threadCount = Runtime.getRuntime().availableProcessors().coerceIn(2, 4).let { minOf(it, maxOf(1, Runtime.getRuntime().availableProcessors() - 2)) }),
                    maxNumTokens = m.contextTokens,
                    cacheDir = context.cacheDir.path,
                    // El motor calcula en fp16 por defecto; los procesadores sin fp16 nativo (casi toda
                    // la gama media: Snapdragon 680/685, Helio G…) lo simulan y van ~10 veces más lento.
                    activationDataType = if (cpuHasFp16) ActivationDataType.FLOAT16 else ActivationDataType.FLOAT32,
                ),
            )
        try {
            e.initialize()
        } catch (t: Throwable) {
            throw AiException("No se pudo abrir la IA en este teléfono: ${t.message ?: t.javaClass.simpleName}")
        }
        engine = e
        engineModel = m
        return e
    }

    private fun closeEngine() {
        runCatching { engine?.close() }
        engine = null
        engineModel = null
    }

    /** Suelta la RAM del modelo (cuando la app pasa a segundo plano mucho rato). */
    suspend fun release() = lock.withLock { closeEngine() }

    companion object {
        private const val MB = 1024L * 1024L

        /** Qwen3 a veces deja la etiqueta de "pensar" vacía al inicio aunque no piense. */
        fun clean(s: String): String = s.replace(Regex("(?s)<think>.*?</think>"), "").replace("<think>", "").trimStart()

        /** Unos 4 caracteres por token en español: cuánto texto cabe en un pedido. */
        fun charsFor(tokens: Int): Int = tokens * 3
    }
}
