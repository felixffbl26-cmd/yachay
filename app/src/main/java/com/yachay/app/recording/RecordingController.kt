package com.yachay.app.recording

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.yachay.app.container
import com.yachay.app.data.Lecture
import com.yachay.app.data.Marker
import com.yachay.app.data.MarkerKind
import com.yachay.app.data.TranscriptStatus
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Lo que muestra la pantalla de grabación. [lectureId] null = no se está grabando. */
data class RecordingState(
    val lectureId: Long? = null,
    val subjectName: String = "",
    val title: String = "",
    val elapsedMs: Long = 0,
    val paused: Boolean = false,
    /** Volumen actual 0..1, para el medidor. */
    val level: Float = 0f,
    val liveTranscription: Boolean = false,
    /** Las últimas frases ya cerradas. */
    val recentText: String = "",
    /** Lo que se está diciendo ahora, sin cerrar. */
    val partial: String = "",
    val markerCount: Int = 0,
    val photoCount: Int = 0,
    val stopping: Boolean = false,
)

/**
 * El puente entre la pantalla y el [RecordingService]: arranca, pausa, marca y detiene.
 */
object RecordingController {
    private val _state = MutableStateFlow(RecordingState())
    val state: StateFlow<RecordingState> = _state.asStateFlow()

    /** Emite el id de la clase cuando termina de guardarse, para abrirla. */
    private val _finished = MutableSharedFlow<Long>(extraBufferCapacity = 1)
    val finished: SharedFlow<Long> = _finished.asSharedFlow()

    @Volatile var pauseRequested = false
        private set

    @Volatile var stopRequested = false
        private set

    suspend fun start(
        context: Context,
        subjectId: Long,
        title: String,
        language: String = "es",
    ) {
        if (_state.value.lectureId != null) return
        val container = context.container
        val subject = container.db.subjects().get(subjectId) ?: return
        val live = container.speechFor(language).isReady
        val lectureId =
            container.db.lectures().insert(
                Lecture(
                    subjectId = subjectId,
                    title = title,
                    audioPath = container.newAudioFile().absolutePath,
                    recording = true,
                    language = language,
                    transcriptStatus = if (live) TranscriptStatus.LIVE else TranscriptStatus.PENDING,
                ),
            )
        pauseRequested = false
        stopRequested = false
        _state.value = RecordingState(lectureId = lectureId, subjectName = subject.name, title = title, liveTranscription = live)
        ContextCompat.startForegroundService(
            context,
            Intent(context, RecordingService::class.java).putExtra(RecordingService.EXTRA_LECTURE, lectureId),
        )
    }

    fun togglePause() {
        pauseRequested = !pauseRequested
        _state.update { it.copy(paused = pauseRequested) }
    }

    fun stop() {
        val id = _state.value.lectureId ?: return
        stopRequested = true
        _state.update { it.copy(stopping = true) }
        // Red de seguridad: pase lo que pase con el servicio, la pantalla se libera. El audio ya
        // está en el archivo y [AppContainer.recoverInterrupted] cierra la clase.
        watchdog.postDelayed({
            if (_state.value.lectureId == id) {
                finish(id)
                onStuck?.invoke()
            }
        }, STOP_TIMEOUT_MS)
    }

    private val watchdog by lazy { Handler(Looper.getMainLooper()) }
    private const val STOP_TIMEOUT_MS = 10_000L

    @Volatile var onStuck: (() -> Unit)? = null

    /** Una foto de la pizarra tomada ahora: queda en este minuto de la clase y la IA la lee. */
    fun addPhoto(
        context: Context,
        path: String,
    ) {
        val current = _state.value
        val lectureId = current.lectureId ?: return
        context.container.addPhoto(lectureId, current.elapsedMs, path)
        _state.update { it.copy(photoCount = it.photoCount + 1) }
    }

    fun addMarker(
        context: Context,
        kind: MarkerKind,
    ) {
        val current = _state.value
        val lectureId = current.lectureId ?: return
        val container = context.container
        container.scope.launch {
            container.db.markers().insert(Marker(lectureId = lectureId, positionMs = current.elapsedMs, kind = kind))
        }
        _state.update { it.copy(markerCount = it.markerCount + 1) }
    }

    internal fun update(transform: (RecordingState) -> RecordingState) = _state.update(transform)

    internal fun finish(lectureId: Long) {
        if (_state.value.lectureId != lectureId) return
        _state.value = RecordingState()
        _finished.tryEmit(lectureId)
    }
}
