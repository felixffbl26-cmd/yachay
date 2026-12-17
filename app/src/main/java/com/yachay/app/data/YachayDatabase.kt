package com.yachay.app.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import kotlinx.coroutines.flow.Flow

@Dao
interface SubjectDao {
    @Query(
        "SELECT s.id, s.name, s.createdAt, COUNT(l.id) AS lectureCount FROM subjects s " +
            "LEFT JOIN lectures l ON l.subjectId = s.id GROUP BY s.id ORDER BY s.name COLLATE NOCASE",
    )
    fun observeSummaries(): Flow<List<SubjectSummary>>

    @Query("SELECT * FROM subjects ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<Subject>>

    @Query("SELECT * FROM subjects WHERE id = :id")
    fun observe(id: Long): Flow<Subject?>

    @Query("SELECT * FROM subjects WHERE id = :id")
    suspend fun get(id: Long): Subject?

    @Insert
    suspend fun insert(subject: Subject): Long

    @Query("UPDATE subjects SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM subjects WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface LectureDao {
    @Query("SELECT * FROM lectures WHERE subjectId = :subjectId ORDER BY createdAt DESC")
    fun observeBySubject(subjectId: Long): Flow<List<Lecture>>

    @Query("SELECT * FROM lectures ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<Lecture>>

    @Query("SELECT * FROM lectures WHERE id = :id")
    fun observe(id: Long): Flow<Lecture?>

    @Query("SELECT * FROM lectures WHERE id = :id")
    suspend fun get(id: Long): Lecture?

    @Query("SELECT * FROM lectures WHERE subjectId = :subjectId")
    suspend fun listBySubject(subjectId: Long): List<Lecture>

    @Query("SELECT * FROM lectures WHERE recording = 1")
    suspend fun listRecording(): List<Lecture>

    @Query("SELECT * FROM lectures WHERE transcriptStatus = 'RUNNING' OR notesStatus = 'RUNNING'")
    suspend fun listInterruptedWork(): List<Lecture>

    /** Clases ya grabadas a las que todavía les falta la transcripción o los apuntes. */
    @Query("SELECT * FROM lectures WHERE recording = 0 AND notesStatus IN ('NONE', 'ERROR') AND transcriptStatus IN ('DONE', 'PENDING') ORDER BY createdAt")
    suspend fun listWaitingForAi(): List<Lecture>

    @Insert
    suspend fun insert(lecture: Lecture): Long

    @Query("UPDATE lectures SET title = :title WHERE id = :id")
    suspend fun rename(id: Long, title: String)

    @Query(
        "UPDATE lectures SET recording = 0, durationMs = :durationMs, transcript = :transcript, " +
            "transcriptStatus = :status WHERE id = :id",
    )
    suspend fun finishRecording(id: Long, durationMs: Long, transcript: String, status: TranscriptStatus)

    @Query("UPDATE lectures SET transcript = :transcript, transcriptStatus = :status WHERE id = :id")
    suspend fun setTranscript(id: Long, transcript: String, status: TranscriptStatus)

    @Query("UPDATE lectures SET transcriptStatus = :status WHERE id = :id")
    suspend fun setTranscriptStatus(id: Long, status: TranscriptStatus)

    @Query("UPDATE lectures SET durationMs = :durationMs WHERE id = :id")
    suspend fun setDuration(id: Long, durationMs: Long)

    @Query("UPDATE lectures SET language = :language WHERE id = :id")
    suspend fun setLanguage(id: Long, language: String)

    @Query("UPDATE lectures SET slidesPath = :path WHERE id = :id")
    suspend fun setSlides(id: Long, path: String?)

    @Query("UPDATE lectures SET conceptMap = :json WHERE id = :id")
    suspend fun setConceptMap(id: Long, json: String)

    @Query("SELECT * FROM lectures WHERE id IN (:ids) ORDER BY createdAt")
    suspend fun listByIds(ids: List<Long>): List<Lecture>

    /** Busca una palabra en títulos, transcripciones y apuntes de todas las clases. */
    @Query(
        "SELECT l.id AS lectureId, l.title, s.name AS subjectName, l.createdAt, l.transcript, l.notes FROM lectures l " +
            "JOIN subjects s ON s.id = l.subjectId WHERE l.title LIKE '%' || :q || '%' OR l.transcript LIKE '%' || :q || '%' " +
            "OR l.notes LIKE '%' || :q || '%' ORDER BY l.createdAt DESC LIMIT 50",
    )
    suspend fun search(q: String): List<SearchHit>

    @Query("UPDATE lectures SET notes = :notes, notesStatus = :status, notesError = :error WHERE id = :id")
    suspend fun setNotes(id: Long, notes: String, status: NotesStatus, error: String?)

    @Delete
    suspend fun delete(lecture: Lecture)
}

@Dao
interface MarkerDao {
    @Query("SELECT * FROM markers WHERE lectureId = :lectureId ORDER BY positionMs")
    fun observe(lectureId: Long): Flow<List<Marker>>

    @Query("SELECT * FROM markers WHERE lectureId = :lectureId ORDER BY positionMs")
    suspend fun list(lectureId: Long): List<Marker>

    @Insert
    suspend fun insert(marker: Marker): Long

    @Query("DELETE FROM markers WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface PhotoDao {
    @Query("SELECT * FROM photos WHERE lectureId = :lectureId ORDER BY positionMs")
    fun observe(lectureId: Long): Flow<List<Photo>>

    @Query("SELECT * FROM photos WHERE lectureId = :lectureId ORDER BY positionMs")
    suspend fun list(lectureId: Long): List<Photo>

    @Insert
    suspend fun insert(photo: Photo): Long

    @Query("UPDATE photos SET text = :text WHERE id = :id")
    suspend fun setText(id: Long, text: String)

    @Query("DELETE FROM photos WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY done, createdAt DESC")
    fun observeAll(): Flow<List<StudyTask>>

    @Query("SELECT * FROM tasks WHERE lectureId = :lectureId ORDER BY positionMs")
    fun observeByLecture(lectureId: Long): Flow<List<StudyTask>>

    @Insert
    suspend fun insertAll(tasks: List<StudyTask>)

    @Query("DELETE FROM tasks WHERE lectureId = :lectureId AND done = 0")
    suspend fun clearOpen(lectureId: Long)

    @Query("UPDATE tasks SET done = :done WHERE id = :id")
    suspend fun setDone(id: Long, done: Boolean)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface FlashcardDao {
    @Query("SELECT * FROM flashcards WHERE dueAt <= :now ORDER BY dueAt LIMIT 200")
    suspend fun due(now: Long): List<Flashcard>

    @Query("SELECT * FROM flashcards WHERE lectureId = :lectureId ORDER BY id")
    suspend fun byLecture(lectureId: Long): List<Flashcard>

    @Query("SELECT * FROM flashcards WHERE subjectId = :subjectId AND dueAt <= :now ORDER BY dueAt")
    suspend fun dueBySubject(subjectId: Long, now: Long): List<Flashcard>

    @Query("SELECT COUNT(*) FROM flashcards WHERE dueAt <= :now")
    fun observeDueCount(now: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM flashcards WHERE lectureId = :lectureId")
    fun observeCount(lectureId: Long): Flow<Int>

    @Insert
    suspend fun insertAll(cards: List<Flashcard>)

    @androidx.room.Update
    suspend fun update(card: Flashcard)
}

@Dao
interface QuizDao {
    @Insert
    suspend fun insert(answer: QuizAnswer)

    @Query(
        "SELECT subjectId, topic, SUM(correct) AS correct, COUNT(*) AS total FROM quiz_answers " +
            "GROUP BY subjectId, topic ORDER BY subjectId, (SUM(correct) * 1.0 / COUNT(*))",
    )
    fun observeScores(): Flow<List<TopicScore>>
}

@Dao
interface GuideDao {
    @Query("SELECT * FROM guides ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<StudyGuide>>

    @Query("SELECT * FROM guides WHERE id = :id")
    fun observe(id: Long): Flow<StudyGuide?>

    @Insert
    suspend fun insert(guide: StudyGuide): Long

    @Query("UPDATE guides SET markdown = :markdown, status = :status, error = :error WHERE id = :id")
    suspend fun set(id: Long, markdown: String, status: NotesStatus, error: String?)

    @Query("UPDATE guides SET status = 'ERROR', error = 'Se interrumpió. Vuelve a intentar.' WHERE status = 'RUNNING'")
    suspend fun failInterrupted()

    @Query("DELETE FROM guides WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM schedule ORDER BY dayOfWeek, startMinute")
    suspend fun all(): List<ScheduleSlot>

    @Query("SELECT * FROM schedule WHERE subjectId = :subjectId ORDER BY dayOfWeek, startMinute")
    fun observeBySubject(subjectId: Long): Flow<List<ScheduleSlot>>

    @Insert
    suspend fun insert(slot: ScheduleSlot): Long

    @Query("DELETE FROM schedule WHERE id = :id")
    suspend fun delete(id: Long)
}

class Converters {
    @TypeConverter fun fromTranscript(value: TranscriptStatus): String = value.name

    @TypeConverter fun toTranscript(value: String): TranscriptStatus = TranscriptStatus.valueOf(value)

    @TypeConverter fun fromNotes(value: NotesStatus): String = value.name

    @TypeConverter fun toNotes(value: String): NotesStatus = NotesStatus.valueOf(value)

    @TypeConverter fun fromKind(value: MarkerKind): String = value.name

    @TypeConverter fun toKind(value: String): MarkerKind = MarkerKind.valueOf(value)

    @TypeConverter fun fromTaskKind(value: TaskKind): String = value.name

    @TypeConverter fun toTaskKind(value: String): TaskKind = runCatching { TaskKind.valueOf(value) }.getOrDefault(TaskKind.NOTICE)
}

@Database(
    entities = [
        Subject::class, Lecture::class, Marker::class, Photo::class, StudyTask::class, Flashcard::class,
        QuizAnswer::class, StudyGuide::class, ScheduleSlot::class,
    ],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
@TypeConverters(Converters::class)
abstract class YachayDatabase : RoomDatabase() {
    abstract fun subjects(): SubjectDao

    abstract fun lectures(): LectureDao

    abstract fun markers(): MarkerDao

    abstract fun photos(): PhotoDao

    abstract fun tasks(): TaskDao

    abstract fun flashcards(): FlashcardDao

    abstract fun quiz(): QuizDao

    abstract fun guides(): GuideDao

    abstract fun schedule(): ScheduleDao

    companion object {
        fun create(context: Context): YachayDatabase =
            Room.databaseBuilder(context, YachayDatabase::class.java, "yachay.db").build()
    }
}
