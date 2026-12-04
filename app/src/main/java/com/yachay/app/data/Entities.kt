package com.yachay.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Una materia o curso: Cálculo II, Topografía, Costos... */
@Entity(tableName = "subjects")
data class Subject(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
)

/** En qué va la transcripción de una clase. */
enum class TranscriptStatus {
    /** Todavía no hay texto (se grabó sin modelo de voz, o se importó un audio). */
    PENDING,

    /** Se está grabando y transcribiendo en vivo. */
    LIVE,

    /** Se está transcribiendo desde el archivo de audio. */
    RUNNING,
    DONE,
    ERROR,
}

/** En qué van los apuntes con IA de una clase. */
enum class NotesStatus { NONE, RUNNING, DONE, INCOMPLETE, ERROR }

/**
 * Una clase grabada.
 *
 * [transcript] guarda una línea por frase con su minuto al inicio (`[12:34] texto`): así se lee
 * igual de bien en la pantalla que dentro del pedido a la IA, y tocar una línea salta al audio.
 */
@Entity(
    tableName = "lectures",
    foreignKeys = [
        ForeignKey(
            entity = Subject::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("subjectId")],
)
data class Lecture(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subjectId: Long,
    val title: String,
    val createdAt: Long = System.currentTimeMillis(),
    val durationMs: Long = 0,
    val audioPath: String,
    /** true mientras el servicio de grabación sigue escribiendo el archivo. */
    val recording: Boolean = false,
    val transcript: String = "",
    val transcriptStatus: TranscriptStatus = TranscriptStatus.PENDING,
    val notes: String = "",
    val notesStatus: NotesStatus = NotesStatus.NONE,
    val notesError: String? = null,
    /** Idioma en que se dicta la clase: "es" o "en". Los apuntes salen siempre en español. */
    @ColumnInfo(defaultValue = "es") val language: String = "es",
    /** Copia local del PDF o diapositivas del profe, si se adjuntó. */
    val slidesPath: String? = null,
    /** Mapa conceptual en JSON ({"t": "...", "c": [...]}), vacío si no se generó. */
    @ColumnInfo(defaultValue = "") val conceptMap: String = "",
)

/** Los tipos de marca que se ponen con un toque durante la clase. */
enum class MarkerKind(val emoji: String, val label: String) {
    IMPORTANT("⭐", "Importante"),
    DOUBT("❓", "No entendí"),
    EXAM("📝", "Entra en examen"),
    TASK("📌", "Tarea / fecha"),
}

@Entity(
    tableName = "markers",
    foreignKeys = [
        ForeignKey(
            entity = Lecture::class,
            parentColumns = ["id"],
            childColumns = ["lectureId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("lectureId")],
)
data class Marker(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val lectureId: Long,
    val positionMs: Long,
    val kind: MarkerKind,
)

/** Una materia con cuántas clases tiene, para la lista principal. */
data class SubjectSummary(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val lectureCount: Int,
)

/** Una foto de la pizarra o de una diapositiva, tomada en un minuto de la clase. */
@Entity(
    tableName = "photos",
    foreignKeys = [ForeignKey(entity = Lecture::class, parentColumns = ["id"], childColumns = ["lectureId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("lectureId")],
)
data class Photo(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val lectureId: Long,
    val positionMs: Long,
    val path: String,
    /** Lo que la IA leyó en la foto (texto y fórmulas). Vacío mientras no se lea. */
    val text: String = "",
)

/** Qué tipo de pendiente dejó el profe. */
enum class TaskKind(val emoji: String, val label: String) {
    EXAM("📝", "Examen"),
    TASK("📌", "Tarea"),
    NOTICE("📣", "Aviso"),
}

/** Algo que hay que hacer o estudiar: lo detecta la IA en la clase ("para el lunes traigan…"). */
@Entity(
    tableName = "tasks",
    foreignKeys = [ForeignKey(entity = Lecture::class, parentColumns = ["id"], childColumns = ["lectureId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("lectureId"), Index("subjectId")],
)
data class StudyTask(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val lectureId: Long,
    val subjectId: Long,
    val text: String,
    val kind: TaskKind,
    /** La fecha tal como la dijo el profe ("el viernes", "15 de diciembre"); vacía si no dijo. */
    val due: String = "",
    val positionMs: Long = 0,
    val done: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Una tarjeta de estudio con su estado de repaso espaciado (SM-2, como Anki). */
@Entity(
    tableName = "flashcards",
    foreignKeys = [ForeignKey(entity = Lecture::class, parentColumns = ["id"], childColumns = ["lectureId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("lectureId"), Index("subjectId"), Index("dueAt")],
)
data class Flashcard(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val lectureId: Long,
    val subjectId: Long,
    val front: String,
    val back: String,
    val dueAt: Long = System.currentTimeMillis(),
    val intervalDays: Int = 0,
    val ease: Double = 2.5,
    val reps: Int = 0,
)

/** Una respuesta de cuestionario: de qué tema era y si se acertó. Con esto se mide el progreso. */
@Entity(
    tableName = "quiz_answers",
    foreignKeys = [ForeignKey(entity = Lecture::class, parentColumns = ["id"], childColumns = ["lectureId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("lectureId"), Index("subjectId")],
)
data class QuizAnswer(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val lectureId: Long,
    val subjectId: Long,
    val topic: String,
    val correct: Boolean,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Una guía de estudio que junta varias clases de una materia. */
@Entity(
    tableName = "guides",
    foreignKeys = [ForeignKey(entity = Subject::class, parentColumns = ["id"], childColumns = ["subjectId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("subjectId")],
)
data class StudyGuide(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subjectId: Long,
    val title: String,
    val markdown: String = "",
    val status: NotesStatus = NotesStatus.RUNNING,
    val error: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Un bloque del horario: la materia se dicta tal día de la semana a tal hora. */
@Entity(
    tableName = "schedule",
    foreignKeys = [ForeignKey(entity = Subject::class, parentColumns = ["id"], childColumns = ["subjectId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("subjectId")],
)
data class ScheduleSlot(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subjectId: Long,
    /** 1 = lunes … 7 = domingo (como java.time.DayOfWeek). */
    val dayOfWeek: Int,
    /** Minutos desde la medianoche: 8:30 = 510. */
    val startMinute: Int,
)

/** Una coincidencia de la búsqueda en todas las clases. */
data class SearchHit(
    val lectureId: Long,
    val title: String,
    val subjectName: String,
    val createdAt: Long,
    val transcript: String,
    val notes: String,
)

/** Cuánto acierta el estudiante en un tema. */
data class TopicScore(
    val subjectId: Long,
    val topic: String,
    val correct: Int,
    val total: Int,
)
