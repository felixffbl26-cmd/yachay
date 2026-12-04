package com.yachay.app

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Base64
import com.yachay.app.ai.ApiKeyStore
import com.yachay.app.ai.ChatSource
import com.yachay.app.ai.Claude
import com.yachay.app.ai.NotesGenerator
import com.yachay.app.ai.NotesResult
import com.yachay.app.ai.StudyAi
import com.yachay.app.ai.toJson
import com.yachay.app.data.Flashcard
import com.yachay.app.data.Photo
import com.yachay.app.data.StudyGuide
import com.yachay.app.data.StudyTask
import com.yachay.app.reminders.ClassReminders
import com.yachay.app.ui.components.formatDate
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import com.yachay.app.audio.AudioImporter
import com.yachay.app.audio.repairWav
import com.yachay.app.data.Lecture
import com.yachay.app.data.NotesStatus
import com.yachay.app.data.Subject
import com.yachay.app.data.TranscriptStatus
import com.yachay.app.data.YachayDatabase
import com.yachay.app.speech.SpeechModelManager
import com.yachay.app.speech.Transcriber
import com.yachay.app.ui.theme.AppThemePreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class YachayApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        AppThemePreferences.initialize(this)
        container = AppContainer(this)
        container.recoverInterrupted()
        container.scope.launch { ClassReminders.scheduleNext(this@YachayApplication) }
    }
}

val Context.container: AppContainer get() = (applicationContext as YachayApplication).container

/** Un trabajo largo en curso sobre una clase, para mostrar su avance en pantalla. */
sealed interface LectureJob {
    data class Transcribing(val progress: Float) : LectureJob

    data class Importing(val progress: Float) : LectureJob

    /** [text] son los apuntes escritos hasta ahora. */
    data class WritingNotes(val text: String) : LectureJob
}

/**
 * Todo lo que la app comparte: la base de datos, el modelo de voz, la IA y los trabajos largos.
 *
 * Los trabajos corren en [scope], que vive lo que vive la app: salir de la pantalla de una clase no
 * corta su transcripción ni sus apuntes.
 */
class AppContainer(private val app: Application) {
    val db = YachayDatabase.create(app)
    /** Voz en español (la de siempre) y en inglés (para clases en inglés). */
    val speech = SpeechModelManager(app, "es")
    val speechEn = SpeechModelManager(app, "en")
    val apiKeys = ApiKeyStore(app)
    val notes = NotesGenerator { apiKeys.get() }
    val study = StudyAi { apiKeys.get() }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _jobs = MutableStateFlow<Map<Long, LectureJob>>(emptyMap())
    val jobs: StateFlow<Map<Long, LectureJob>> = _jobs.asStateFlow()

    /** Trabajos cortos de estudio en curso ("cards-12", "quiz-12"...), para mostrar "Creando…". */
    private val _busy = MutableStateFlow<Set<String>>(emptySet())
    val busy: StateFlow<Set<String>> = _busy.asStateFlow()

    /** Avisos para mostrar como toast (errores de la IA, "Listo"). */
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    fun notify(message: String) {
        _messages.tryEmit(message)
    }

    fun speechFor(language: String): SpeechModelManager = if (language == "en") speechEn else speech

    val audioDir: File get() = File(app.filesDir, "clases").apply { mkdirs() }

    val photoDir: File get() = File(app.filesDir, "fotos").apply { mkdirs() }

    val slidesDir: File get() = File(app.filesDir, "diapositivas").apply { mkdirs() }

    fun newPhotoFile(): File = File(photoDir, "foto_${System.currentTimeMillis()}.jpg")

    fun newAudioFile(): File = File(audioDir, "clase_${System.currentTimeMillis()}.wav")

    fun defaultTitle(): String =
        "Clase del " + SimpleDateFormat("d 'de' MMMM, HH:mm", Locale.forLanguageTag("es-PE")).format(Date())

    suspend fun ensureSubject(name: String): Long =
        db.subjects().insert(Subject(name = name.trim()))

    suspend fun deleteSubject(id: Long) {
        db.lectures().listBySubject(id).forEach { File(it.audioPath).delete() }
        db.subjects().delete(id)
    }

    suspend fun deleteLecture(lecture: Lecture) {
        File(lecture.audioPath).delete()
        lecture.slidesPath?.let { File(it).delete() }
        db.photos().list(lecture.id).forEach { File(it.path).delete() }
        db.lectures().delete(lecture)
    }

    /**
     * Al abrir la app: una clase que figura "grabando" sin servicio vivo se cortó (batería, cierre
     * forzado). Se arregla su archivo y queda lista para transcribir; no se pierde lo grabado.
     */
    fun recoverInterrupted() {
        scope.launch {
            if (com.yachay.app.recording.RecordingController.state.value.lectureId == null) {
                db.lectures().listRecording().forEach { lecture ->
                    val duration = repairWav(File(lecture.audioPath))
                    db.lectures().finishRecording(lecture.id, duration, lecture.transcript, TranscriptStatus.PENDING)
                }
            }
            db.guides().failInterrupted()
            db.lectures().listInterruptedWork().forEach { lecture ->
                if (lecture.transcriptStatus == TranscriptStatus.RUNNING) {
                    db.lectures().setTranscriptStatus(lecture.id, TranscriptStatus.PENDING)
                }
                if (lecture.notesStatus == NotesStatus.RUNNING) {
                    db.lectures().setNotes(lecture.id, lecture.notes, NotesStatus.ERROR, "Se interrumpió. Vuelve a intentar.")
                }
            }
        }
    }

    private fun setJob(id: Long, job: LectureJob?) =
        _jobs.update { if (job == null) it - id else it + (id to job) }

    /** Transcribe (o re-transcribe) una clase desde su archivo de audio. */
    fun transcribe(lectureId: Long) {
        if (_jobs.value.containsKey(lectureId)) return
        setJob(lectureId, LectureJob.Transcribing(0f))
        scope.launch {
            val lecture = db.lectures().get(lectureId) ?: return@launch setJob(lectureId, null)
            db.lectures().setTranscriptStatus(lectureId, TranscriptStatus.RUNNING)
            try {
                val text = Transcriber.transcribeFile(speechFor(lecture.language).load(), File(lecture.audioPath)) { p -> setJob(lectureId, LectureJob.Transcribing(p)) }
                db.lectures().setTranscript(lectureId, text, TranscriptStatus.DONE)
            } catch (e: Exception) {
                db.lectures().setTranscriptStatus(lectureId, TranscriptStatus.ERROR)
            } finally {
                setJob(lectureId, null)
            }
        }
    }

    /** Trae un audio de otra app como una clase nueva y, si hay modelo de voz, lo transcribe. */
    fun importAudio(subjectId: Long, uri: Uri, title: String, onCreated: (Long) -> Unit) {
        scope.launch {
            val file = newAudioFile()
            val id = db.lectures().insert(Lecture(subjectId = subjectId, title = title, audioPath = file.absolutePath))
            launch(Dispatchers.Main) { onCreated(id) }
            setJob(id, LectureJob.Importing(0f))
            try {
                val duration = AudioImporter.import(app, uri, file) { p -> setJob(id, LectureJob.Importing(p)) }
                db.lectures().setDuration(id, duration)
                setJob(id, null)
                if (speech.isReady) transcribe(id)
            } catch (e: Exception) {
                setJob(id, null)
                db.lectures().setTranscriptStatus(id, TranscriptStatus.ERROR)
            }
        }
    }

    /** Escribe los apuntes de una clase con Claude. */
    fun generateNotes(lectureId: Long) {
        if (_jobs.value.containsKey(lectureId)) return
        setJob(lectureId, LectureJob.WritingNotes(""))
        scope.launch {
            try {
                val lecture = db.lectures().get(lectureId) ?: return@launch
                val subject = db.subjects().get(lecture.subjectId)?.name ?: ""
                val markers = db.markers().list(lectureId)
                val photos = readPendingPhotos(lectureId)
                val slides = lecture.slidesPath?.let { File(it) }?.takeIf { it.exists() }?.let { Base64.encodeToString(it.readBytes(), Base64.NO_WRAP) }
                db.lectures().setNotes(lectureId, lecture.notes, NotesStatus.RUNNING, null)
                val result =
                    notes.generate(subject, lecture.title, lecture.transcript, markers, photos, lecture.language, slides) { text ->
                        setJob(lectureId, LectureJob.WritingNotes(text))
                    }
                when (result) {
                    is NotesResult.Done -> db.lectures().setNotes(lectureId, result.markdown, NotesStatus.DONE, null)
                    is NotesResult.Incomplete -> db.lectures().setNotes(lectureId, result.markdown, NotesStatus.INCOMPLETE, null)
                    is NotesResult.Failed -> db.lectures().setNotes(lectureId, lecture.notes, NotesStatus.ERROR, result.message)
                }
                // Los avisos del profe pasan solos a la lista de pendientes.
                if (result !is NotesResult.Failed) extractTasks(lectureId)
            } finally {
                setJob(lectureId, null)
            }
        }
    }

    /** Lee con IA las fotos de la clase que todavía no se leyeron (antes de escribir los apuntes). */
    private suspend fun readPendingPhotos(lectureId: Long): List<Photo> {
        val photos = db.photos().list(lectureId)
        if (!apiKeys.hasKey()) return photos
        return photos.map { p ->
            if (p.text.isNotBlank()) return@map p
            val text = runCatching { study.readPhoto(File(p.path)) }.getOrDefault("")
            if (text.isNotBlank()) db.photos().setText(p.id, text)
            p.copy(text = text)
        }
    }

    fun addPhoto(
        lectureId: Long,
        positionMs: Long,
        path: String,
    ) {
        scope.launch {
            val id = db.photos().insert(Photo(lectureId = lectureId, positionMs = positionMs, path = path))
            if (apiKeys.hasKey()) {
                runCatching { study.readPhoto(File(path)) }.onSuccess { db.photos().setText(id, it) }
            }
        }
    }

    fun readPhoto(photo: Photo) =
        runTask("photo-${photo.id}") {
            db.photos().setText(photo.id, study.readPhoto(File(photo.path)))
        }

    suspend fun deletePhoto(photo: Photo) {
        File(photo.path).delete()
        db.photos().delete(photo.id)
    }

    /** Copia el PDF del profe dentro de la app y lo engancha a la clase. */
    fun attachSlides(
        lectureId: Long,
        uri: Uri,
    ) {
        scope.launch {
            try {
                val file = File(slidesDir, "clase_$lectureId.pdf")
                app.contentResolver.openInputStream(uri)!!.use { input -> file.outputStream().use { input.copyTo(it) } }
                if (file.length() > MAX_PDF_BYTES) {
                    file.delete()
                    notify("El PDF pesa más de 20 MB. Exporta solo las diapositivas de esta clase.")
                    return@launch
                }
                db.lectures().setSlides(lectureId, file.absolutePath)
                notify("PDF adjuntado. Vuelve a generar los apuntes para ordenarlos por diapositiva.")
            } catch (e: Exception) {
                notify("No se pudo abrir el PDF.")
            }
        }
    }

    suspend fun detachSlides(lecture: Lecture) {
        lecture.slidesPath?.let { File(it).delete() }
        db.lectures().setSlides(lecture.id, null)
    }

    /** Corre un trabajo corto de estudio, marcándolo como ocupado y avisando si falla. */
    private fun runTask(
        key: String,
        block: suspend () -> Unit,
    ) {
        if (key in _busy.value) return
        _busy.update { it + key }
        scope.launch {
            try {
                block()
            } catch (e: Exception) {
                notify(Claude.describe(e))
            } finally {
                _busy.update { it - key }
            }
        }
    }

    private suspend fun subjectName(lecture: Lecture) = db.subjects().get(lecture.subjectId)?.name ?: ""

    /** El texto del que salen tarjetas, cuestionarios y mapas: los apuntes, o la transcripción si aún no hay. */
    private fun studyText(lecture: Lecture): String = lecture.notes.ifBlank { lecture.transcript }

    private suspend fun extractTasks(lectureId: Long) {
        val lecture = db.lectures().get(lectureId) ?: return
        val drafts = runCatching { study.tasks(subjectName(lecture), lecture.notes) }.getOrNull() ?: return
        db.tasks().clearOpen(lectureId)
        db.tasks().insertAll(
            drafts.map { StudyTask(lectureId = lectureId, subjectId = lecture.subjectId, text = it.text, kind = it.kind, due = it.due, positionMs = it.positionMs) },
        )
    }

    fun refreshTasks(lectureId: Long) = runTask("tasks-$lectureId") { extractTasks(lectureId) }

    fun makeFlashcards(lectureId: Long) =
        runTask("cards-$lectureId") {
            val lecture = db.lectures().get(lectureId) ?: return@runTask
            val cards = study.flashcards(subjectName(lecture), studyText(lecture))
            db.flashcards().insertAll(cards.map { Flashcard(lectureId = lectureId, subjectId = lecture.subjectId, front = it.front, back = it.back) })
            notify("${cards.size} tarjetas nuevas para repasar.")
        }

    fun makeConceptMap(lectureId: Long) =
        runTask("map-$lectureId") {
            val lecture = db.lectures().get(lectureId) ?: return@runTask
            db.lectures().setConceptMap(lectureId, study.conceptMap(subjectName(lecture), studyText(lecture)).toJson())
        }

    /** Arma una guía de examen con las clases elegidas. Devuelve el id de la guía para abrirla. */
    suspend fun createGuide(
        subjectId: Long,
        lectureIds: List<Long>,
    ): Long {
        val subject = db.subjects().get(subjectId)?.name ?: ""
        val id = db.guides().insert(StudyGuide(subjectId = subjectId, title = "Guía de examen · $subject"))
        scope.launch {
            val lectures = db.lectures().listByIds(lectureIds)
            val sources = lectures.map { ChatSource(it.title, formatDate(it.createdAt), studyText(it)) }
            try {
                var last = 0L
                val r =
                    study.examGuide(subject, sources) { text ->
                        val now = System.currentTimeMillis()
                        if (now - last > 700) {
                            last = now
                            scope.launch { db.guides().set(id, text, NotesStatus.RUNNING, null) }
                        }
                    }
                db.guides().set(id, r.text, if (r.truncated) NotesStatus.INCOMPLETE else NotesStatus.DONE, null)
            } catch (e: Exception) {
                db.guides().set(id, "", NotesStatus.ERROR, Claude.describe(e))
            }
        }
        return id
    }

    /**
     * Las clases que van de contexto al chat. Para no pasar de ~100 mil tokens (donde el modelo
     * rápido sube de precio) se mandan los apuntes, y si son muchas clases, las que más hablan de
     * lo que se pregunta.
     */
    suspend fun chatSources(
        subjectId: Long,
        question: String,
    ): List<ChatSource> {
        val lectures = db.lectures().listBySubject(subjectId).filter { it.notes.isNotBlank() || it.transcript.isNotBlank() }
        val words = question.lowercase().split(Regex("""\W+""")).filter { it.length > 3 }.toSet()
        val ranked =
            lectures.sortedByDescending { l ->
                val text = (l.notes + " " + l.transcript).lowercase()
                words.sumOf { w -> Regex(Regex.escape(w)).findAll(text).count() }
            }
        val out = ArrayList<ChatSource>()
        var chars = 0
        for (l in ranked) {
            // Apuntes primero (cortos y limpios); la transcripción sólo si la clase no tiene apuntes.
            val body = if (l.notes.isNotBlank()) l.notes else l.transcript
            if (chars + body.length > CHAT_BUDGET_CHARS) continue
            chars += body.length
            out += ChatSource(l.title, formatDate(l.createdAt), body, l.id)
        }
        return out.sortedBy { s -> lectures.indexOfFirst { it.title == s.title } }
    }

    companion object {
        private const val MAX_PDF_BYTES = 20L * 1024 * 1024

        /** ~300 mil caracteres ≈ 90 mil tokens: por debajo del umbral de precio del modelo rápido. */
        private const val CHAT_BUDGET_CHARS = 300_000
    }
}
