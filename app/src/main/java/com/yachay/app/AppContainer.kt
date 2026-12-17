package com.yachay.app

import android.app.Application
import android.content.Context
import android.net.Uri
import com.yachay.app.ai.ChatSource
import com.yachay.app.ai.Ai
import com.yachay.app.ai.AiException
import com.yachay.app.ai.AiWorkService
import com.yachay.app.ai.LocalLlm
import com.yachay.app.profile.ProfileStore
import com.yachay.app.update.Updater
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import com.yachay.app.ai.LocalModelState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import com.yachay.app.audio.AudioImporter
import com.yachay.app.audio.repairWav
import com.yachay.app.data.Lecture
import com.yachay.app.data.SampleLecture
import com.yachay.app.data.NotesStatus
import com.yachay.app.data.Subject
import com.yachay.app.data.TranscriptStatus
import com.yachay.app.data.YachayDatabase
import com.yachay.app.speech.SpeechModelManager
import com.yachay.app.speech.Transcriber
import com.yachay.app.ui.theme.AppThemePreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.yachay.app.recording.RecordingController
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
        container.scope.launch { container.updater.onAppStart() }
        // Si a la IA le falta bajarse (o cambió la recomendada para este celular), se baja sola.
        // Sólo con wifi, para no gastar los datos del celular.
        val net = getSystemService(android.net.ConnectivityManager::class.java)
        if (container.profiles.current.onboarded && net?.activeNetwork != null && net.isActiveNetworkMetered == false) container.setupDownloads()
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
    /** La IA que corre en el teléfono (sin clave ni internet). */
    val llm = LocalLlm(app)
    val notes = NotesGenerator(llm)
    val study = StudyAi(llm)
    val profiles = ProfileStore(app)
    val updater = Updater(app)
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

    /** Crea una clase ya transcrita para probar la IA sin grabar nada, y escribe sus apuntes. */
    fun createSampleLecture() {
        scope.launch {
            val subjectId = db.subjects().observeAll().first().firstOrNull { it.name == SampleLecture.SUBJECT }?.id ?: ensureSubject(SampleLecture.SUBJECT)
            val id =
                db.lectures().insert(
                    Lecture(
                        subjectId = subjectId,
                        title = SampleLecture.TITLE,
                        audioPath = File(app.filesDir, "ejemplo-sin-audio.wav").absolutePath,
                        durationMs = SampleLecture.DURATION_MS,
                        transcript = SampleLecture.TRANSCRIPT,
                        transcriptStatus = TranscriptStatus.DONE,
                    ),
                )
            notify("Clase de ejemplo creada en «${SampleLecture.SUBJECT}». La IA ya está escribiendo sus apuntes.")
            if (llm.isReady) generateNotes(id)
        }
    }

    suspend fun deleteSubject(id: Long) {
        db.lectures().listBySubject(id).forEach { deleteFiles(it) }
        db.subjects().delete(id)
    }

    suspend fun deleteLecture(lecture: Lecture) {
        deleteFiles(lecture)
        db.lectures().delete(lecture)
    }

    private suspend fun deleteFiles(lecture: Lecture) {
        File(lecture.audioPath).delete()
        lecture.slidesPath?.let {
            File(it).delete()
            File(it.removeSuffix(".pdf") + ".txt").delete()
        }
        db.photos().list(lecture.id).forEach { File(it.path).delete() }
    }

    /**
     * Al abrir la app: una clase que figura "grabando" sin servicio vivo se cortó (batería, cierre
     * forzado). Se arregla su archivo y queda lista para transcribir; no se pierde lo grabado.
     */
    fun recoverInterrupted(watchAi: Boolean = true) {
        RecordingController.onStuck = { recoverInterrupted(watchAi = false) }
        scope.launch {
            if (RecordingController.state.value.lectureId == null) {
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
                    // Si alcanzó a escribir algunas partes, se quedan como apuntes incompletos.
                    val status = if (lecture.notes.isNotBlank()) NotesStatus.INCOMPLETE else NotesStatus.ERROR
                    db.lectures().setNotes(lecture.id, lecture.notes, status, "Se interrumpió. Vuelve a intentar.")
                }
            }
        }
        if (!watchAi) return
        // Cada vez que la IA queda lista (al abrir la app o al terminar de bajarse), las clases que
        // se quedaron sin apuntes se terminan solas.
        scope.launch {
            llm.state.map { it is LocalModelState.Ready }.distinctUntilChanged().collect { ready ->
                if (ready) {
                    // Primero que la app abra y responda; el trabajo pesado, después.
                    delay(CATCH_UP_DELAY_MS)
                    catchUp()
                }
            }
        }
    }

    private suspend fun catchUp() {
        for (lecture in db.lectures().listWaitingForAi()) {
            waitUntilNotRecording()
            when {
                lecture.transcriptStatus == TranscriptStatus.DONE -> afterTranscript(lecture.id)
                speechFor(lecture.language).isReady && File(lecture.audioPath).length() > 44 -> transcribe(lecture.id)
            }
        }
    }

    private val transcription = Mutex()

    private suspend fun waitUntilNotRecording() {
        RecordingController.state.first { it.lectureId == null }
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
            var ok = false
            try {
                // De a una: dos transcripciones a la vez dejan el teléfono sin procesador.
                val text = transcription.withLock { waitUntilNotRecording(); Transcriber.transcribeFile(speechFor(lecture.language).load(), File(lecture.audioPath)) { p -> setJob(lectureId, LectureJob.Transcribing(p)) } }
                db.lectures().setTranscript(lectureId, text, TranscriptStatus.DONE)
                ok = text.isNotBlank()
            } catch (e: Exception) {
                db.lectures().setTranscriptStatus(lectureId, TranscriptStatus.ERROR)
            } finally {
                setJob(lectureId, null)
            }
            if (ok) afterTranscript(lectureId)
        }
    }

    /**
     * Lo que pasa solo cuando una clase ya tiene su transcripción: apuntes, pendientes, mapa
     * conceptual y tarjetas, uno detrás de otro, sin tocar nada.
     */
    fun afterTranscript(lectureId: Long) {
        scope.launch {
            val lecture = db.lectures().get(lectureId) ?: return@launch
            if (lecture.transcript.isBlank()) return@launch
            extractTasks(lectureId)
            if (llm.isReady && lecture.notesStatus != NotesStatus.DONE && lecture.notesStatus != NotesStatus.INCOMPLETE) generateNotes(lectureId)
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

    /**
     * La primera vez: baja la voz en español y la IA, una después de la otra, para que la app
     * quede lista sin tener que entrar a Ajustes.
     */
    fun setupDownloads() {
        scope.launch {
            if (!speech.isReady) speech.download()
            if (!llm.isReady) llm.download()
        }
    }

    /** Escribe los apuntes de una clase con la IA del teléfono. */
    fun generateNotes(lectureId: Long) {
        if (_jobs.value.containsKey(lectureId)) return
        setJob(lectureId, LectureJob.WritingNotes(""))
        AiWorkService.begin(app, "Escribiendo apuntes…")
        scope.launch {
            try {
                // La IA ocupa el procesador: espera a que termine la grabación en curso.
                waitUntilNotRecording()
                val lecture = db.lectures().get(lectureId) ?: return@launch
                val subject = db.subjects().get(lecture.subjectId)?.name ?: ""
                val markers = db.markers().list(lectureId)
                val photos = readPendingPhotos(lectureId)
                val slides = lecture.slidesPath?.let { slidesText(File(it)) }
                db.lectures().setNotes(lectureId, lecture.notes, NotesStatus.RUNNING, null)
                // Si ya tenía apuntes completos, no se tocan hasta que los nuevos estén listos.
                val saveParts = !(lecture.notesStatus == NotesStatus.DONE && lecture.notes.isNotBlank())
                var partial: String? = null
                var last = 0L
                val result =
                    notes.generate(
                        subject, lecture.title, lecture.transcript, markers, photos, lecture.language, slides, profiles.current.promptHint(),
                        onPartDone = { done, total, md ->
                            AiWorkService.progress("${lecture.title}: parte $done de $total lista")
                            // Lo escrito se guarda parte por parte: si algo corta el trabajo, no se pierde.
                            if (saveParts) {
                                partial = md
                                db.lectures().setNotes(lectureId, md, NotesStatus.RUNNING, null)
                            }
                            waitUntilNotRecording()
                        },
                    ) { text ->
                        // La pantalla no necesita más de ~4 cuadros por segundo.
                        val now = System.currentTimeMillis()
                        if (now - last > 250) {
                            last = now
                            setJob(lectureId, LectureJob.WritingNotes(text))
                        }
                    }
                when (result) {
                    is NotesResult.Done -> db.lectures().setNotes(lectureId, result.markdown, NotesStatus.DONE, null)
                    is NotesResult.Incomplete -> db.lectures().setNotes(lectureId, result.markdown, NotesStatus.INCOMPLETE, null)
                    is NotesResult.Failed ->
                        partial?.let { db.lectures().setNotes(lectureId, it, NotesStatus.INCOMPLETE, result.message) }
                            ?: run {
                                // Si ya había apuntes, se quedan como estaban y sólo se avisa.
                                val keep = lecture.notes.isNotBlank()
                                db.lectures().setNotes(lectureId, lecture.notes, if (keep) lecture.notesStatus else NotesStatus.ERROR, if (keep) null else result.message)
                                if (keep) notify(result.message)
                            }
                }
                // Los avisos del profe pasan solos a la lista de pendientes; el mapa y las tarjetas
                // también se arman solos.
                if (result !is NotesResult.Failed) {
                    extractTasks(lectureId)
                    makeConceptMap(lectureId)
                    if (db.flashcards().observeCount(lectureId).first() == 0) makeFlashcards(lectureId)
                }
            } finally {
                setJob(lectureId, null)
                AiWorkService.end()
            }
        }
    }

    /** Lee las fotos de la clase que todavía no se leyeron (antes de escribir los apuntes). */
    private suspend fun readPendingPhotos(lectureId: Long): List<Photo> {
        val photos = db.photos().list(lectureId)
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
            runCatching { study.readPhoto(File(path)) }.onSuccess { db.photos().setText(id, it) }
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
                notify("Leyendo las diapositivas…")
                slidesText(file)
                notify("PDF adjuntado. Vuelve a generar los apuntes para incluir las diapositivas.")
            } catch (e: Exception) {
                notify("No se pudo abrir el PDF.")
            }
        }
    }

    /** El texto de un PDF de diapositivas, leído una sola vez y guardado al lado. */
    private suspend fun slidesText(pdf: File): String? {
        if (!pdf.exists()) return null
        val cache = File(pdf.path.removeSuffix(".pdf") + ".txt")
        if (cache.exists()) return cache.readText()
        return runCatching { study.readPdf(pdf) }.getOrNull()?.also { cache.writeText(it) }
    }

    suspend fun detachSlides(lecture: Lecture) {
        lecture.slidesPath?.let {
            File(it).delete()
            File(it.removeSuffix(".pdf") + ".txt").delete()
        }
        db.lectures().setSlides(lecture.id, null)
    }

    /** Corre un trabajo corto de estudio, marcándolo como ocupado y avisando si falla. */
    private fun runTask(
        key: String,
        block: suspend () -> Unit,
    ) {
        if (key in _busy.value) return
        _busy.update { it + key }
        AiWorkService.begin(app, "Preparando material de estudio…")
        scope.launch {
            try {
                block()
            } catch (e: Exception) {
                notify(Ai.describe(e))
            } finally {
                _busy.update { it - key }
                AiWorkService.end()
            }
        }
    }

    private suspend fun subjectName(lecture: Lecture) = db.subjects().get(lecture.subjectId)?.name ?: ""

    /** El texto del que salen tarjetas, cuestionarios y mapas: los apuntes, o la transcripción si aún no hay. */
    private fun studyText(lecture: Lecture): String = lecture.notes.ifBlank { lecture.transcript }

    private suspend fun extractTasks(lectureId: Long) {
        val lecture = db.lectures().get(lectureId) ?: return
        val drafts = study.tasks(lecture.transcript)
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
            if (cards.isEmpty()) throw AiException("La IA no armó tarjetas. Vuelve a intentar.")
            db.flashcards().insertAll(cards.map { Flashcard(lectureId = lectureId, subjectId = lecture.subjectId, front = it.front, back = it.back) })
            notify("${cards.size} tarjetas nuevas para repasar.")
        }

    fun makeConceptMap(lectureId: Long) =
        runTask("map-$lectureId") {
            val lecture = db.lectures().get(lectureId) ?: return@runTask
            db.lectures().setConceptMap(lectureId, study.conceptMap(lecture.title, studyText(lecture)).toJson())
        }

    /** Arma una guía de examen con las clases elegidas. Devuelve el id de la guía para abrirla. */
    suspend fun createGuide(
        subjectId: Long,
        lectureIds: List<Long>,
    ): Long {
        val subject = db.subjects().get(subjectId)?.name ?: ""
        val id = db.guides().insert(StudyGuide(subjectId = subjectId, title = "Guía de examen · $subject"))
        AiWorkService.begin(app, "Armando la guía de examen…")
        scope.launch {
            try {
                val lectures = db.lectures().listByIds(lectureIds)
                val sources = lectures.map { ChatSource(it.title, formatDate(it.createdAt), studyText(it), it.id, it.transcript) }
                var last = 0L
                var pending: Job? = null
                val r =
                    study.examGuide(subject, sources) { text ->
                        val now = System.currentTimeMillis()
                        if (now - last > 700) {
                            last = now
                            val previous = pending
                            pending = scope.launch {
                                previous?.join()
                                db.guides().set(id, text, NotesStatus.RUNNING, null)
                            }
                        }
                    }
                pending?.join()
                db.guides().set(id, r.text, if (r.truncated) NotesStatus.INCOMPLETE else NotesStatus.DONE, null)
            } catch (e: Exception) {
                db.guides().set(id, "", NotesStatus.ERROR, Ai.describe(e))
            } finally {
                AiWorkService.end()
            }
        }
        return id
    }

    /** Las clases de una materia para el chat: la IA sólo verá los pedazos que tienen que ver con la pregunta. */
    suspend fun chatSources(subjectId: Long): List<ChatSource> =
        db.lectures().listBySubject(subjectId)
            .filter { it.notes.isNotBlank() || it.transcript.isNotBlank() }
            .map { ChatSource(it.title, formatDate(it.createdAt), it.notes, it.id, it.transcript) }

    companion object {
        private const val CATCH_UP_DELAY_MS = 6_000L
        private const val MAX_PDF_BYTES = 20L * 1024 * 1024
    }
}
