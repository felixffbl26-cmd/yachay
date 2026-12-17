package com.yachay.app.recording

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.IBinder
import android.os.PowerManager
import androidx.annotation.RequiresPermission
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.yachay.app.MainActivity
import com.yachay.app.R
import com.yachay.app.audio.BYTES_PER_SECOND
import com.yachay.app.audio.SAMPLE_RATE
import com.yachay.app.audio.WavWriter
import com.yachay.app.audio.bytesToMs
import com.yachay.app.container
import com.yachay.app.data.TranscriptStatus
import com.yachay.app.speech.Transcriber
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.concurrent.LinkedBlockingQueue
import kotlin.math.sqrt

/**
 * Graba la clase en primer plano: sigue con la pantalla apagada y con la app en segundo plano.
 *
 * Dos hilos: uno sólo lee el micrófono y escribe el WAV (no puede atrasarse nunca), y otro pasa ese
 * audio por el reconocedor de voz. Si el reconocedor se queda atrás demasiado, se apaga la
 * transcripción en vivo y la clase queda para transcribir desde el archivo: el audio no se pierde.
 */
class RecordingService : Service() {
    private var worker: Thread? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("MissingPermission")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            RecordingController.stop()
            return START_NOT_STICKY
        }
        val lectureId = intent?.getLongExtra(EXTRA_LECTURE, -1L) ?: -1L
        if (lectureId < 0 || worker?.isAlive == true) return START_NOT_STICKY
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        wakeLock =
            (getSystemService(POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "yachay:grabacion")
                .apply { acquire(MAX_RECORDING_MS) }
        worker = Thread({ record(lectureId) }, "yachay-grabacion").apply { start() }
        return START_NOT_STICKY
    }

    /**
     * Pase lo que pase (micrófono ocupado, memoria llena, error de la base), la clase se cierra con
     * lo que se alcanzó a grabar, la pantalla deja de decir "Grabando" y el servicio se detiene.
     */
    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    private fun record(lectureId: Long) {
        val container = applicationContext.container
        var recorder: AudioRecord? = null
        var wav: WavWriter? = null
        var live: LiveTranscription? = null
        var audioFile: File? = null
        var language = "es"
        try {
            val lecture = runBlocking { container.db.lectures().get(lectureId) } ?: return
            audioFile = File(lecture.audioPath)
            language = lecture.language
            live = LiveTranscription(if (lecture.transcriptStatus == TranscriptStatus.LIVE) container.speechFor(lecture.language) else null)
            val minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            recorder =
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(minBuffer, BYTES_PER_SECOND) * 2,
                )
            check(recorder.state == AudioRecord.STATE_INITIALIZED) { "No se pudo abrir el micrófono" }
            wav = WavWriter(audioFile)
            recorder.startRecording()
            loop(recorder, wav, live, lectureId)
        } catch (_: Exception) {
            // Lo grabado hasta aquí queda en el archivo; se cierra abajo.
        } finally {
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
            runCatching { wav?.close() }
            val (text, complete) = runCatching { live?.finish() }.getOrNull() ?: ("" to false)
            val duration = wav?.dataBytes?.let(::bytesToMs) ?: audioFile?.let { runCatching { com.yachay.app.audio.repairWav(it) }.getOrDefault(0L) } ?: 0L
            runCatching {
                runBlocking {
                    container.db.lectures().finishRecording(
                        lectureId,
                        duration,
                        text,
                        if (complete) TranscriptStatus.DONE else TranscriptStatus.PENDING,
                    )
                }
                // Se quedó sin transcripción en vivo pero hay modelo: se transcribe desde el archivo.
                if (!complete && duration > 0 && container.speechFor(language).isReady) container.transcribe(lectureId)
                // Con la transcripción en vivo completa, los apuntes empiezan solos.
                if (complete) container.afterTranscript(lectureId)
            }
            RecordingController.finish(lectureId)
            stopSelf()
        }
    }

    private fun loop(
        recorder: AudioRecord,
        wav: WavWriter,
        live: LiveTranscription,
        lectureId: Long,
    ) {
        val container = applicationContext.container
        val buffer = ByteArray(CHUNK_BYTES)
        var lastSave = 0L
        while (!RecordingController.stopRequested) {
            // Sin bloquear: si el micrófono no entrega audio (emuladores, otra app usándolo),
            // una lectura bloqueante no volvería nunca y "Terminar" no haría nada.
            val n = recorder.read(buffer, 0, buffer.size, AudioRecord.READ_NON_BLOCKING)
            // Un número negativo es un error del micrófono (otra app lo tomó, se desconectó...).
            if (n < 0) error("Error del micrófono: $n")
            if (n == 0 || RecordingController.pauseRequested) {
                if (RecordingController.pauseRequested) RecordingController.update { it.copy(level = 0f) }
                Thread.sleep(IDLE_MS)
                continue
            }
            wav.write(buffer, n)
            live.offer(buffer.copyOf(n))
            val elapsed = bytesToMs(wav.dataBytes)
            RecordingController.update {
                it.copy(
                    elapsedMs = elapsed,
                    level = level(buffer, n),
                    liveTranscription = live.active,
                    recentText = live.recentText,
                    partial = live.partial,
                )
            }
            // Cada medio minuto se guarda lo transcrito, por si el teléfono se apaga.
            if (live.active && elapsed - lastSave > SAVE_EVERY_MS) {
                lastSave = elapsed
                runBlocking { container.db.lectures().setTranscript(lectureId, live.textSoFar, TranscriptStatus.LIVE) }
            }
        }
    }

    override fun onDestroy() {
        wakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    private fun level(buffer: ByteArray, length: Int): Float {
        var sum = 0.0
        var i = 0
        while (i + 1 < length) {
            val s = (buffer[i].toInt() and 0xFF) or (buffer[i + 1].toInt() shl 8)
            sum += s.toDouble() * s
            i += 2
        }
        val rms = sqrt(sum / (length / 2).coerceAtLeast(1))
        return (rms / 6000.0).toFloat().coerceIn(0f, 1f)
    }

    private fun notification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Grabación de clases", NotificationManager.IMPORTANCE_LOW),
        )
        val open =
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE,
            )
        val stop =
            PendingIntent.getService(
                this,
                1,
                Intent(this, RecordingService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE,
            )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_mic)
            .setContentTitle("Grabando clase")
            .setContentText("Toca para ver la transcripción y marcar momentos")
            .setContentIntent(open)
            .addAction(0, "Detener", stop)
            .setOngoing(true)
            .setUsesChronometer(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        const val EXTRA_LECTURE = "lecture"
        private const val ACTION_STOP = "com.yachay.app.STOP"
        private const val CHANNEL = "grabacion"
        private const val NOTIFICATION_ID = 7
        private const val CHUNK_BYTES = BYTES_PER_SECOND / 10
        private const val SAVE_EVERY_MS = 30_000L
        private const val IDLE_MS = 20L
        private const val MAX_RECORDING_MS = 6 * 60 * 60 * 1000L
    }
}

/**
 * La transcripción en vivo, en su propio hilo, alimentada por una cola.
 *
 * El modelo de voz se carga dentro de ese hilo: así el micrófono empieza a grabar al instante.
 * Al terminar **no se espera** a que se ponga al día: si va atrasada, se abandona y la clase se
 * transcribe después desde el archivo, mientras la pantalla ya quedó libre.
 */
private class LiveTranscription(speech: com.yachay.app.speech.SpeechModelManager?) {
    private val queue = LinkedBlockingQueue<ByteArray>()

    @Volatile var active = speech != null
        private set

    @Volatile var recentText = ""
        private set

    @Volatile var partial = ""
        private set

    @Volatile var textSoFar = ""
        private set

    @Volatile private var finalText: String? = null

    private val thread =
        speech?.let { manager ->
            Thread({
                var t: Transcriber? = null
                try {
                    t = Transcriber(manager.load())
                    while (true) {
                        val chunk = queue.take()
                        if (chunk.isEmpty()) break
                        if (!active) continue
                        if (t.accept(chunk, chunk.size)) {
                            textSoFar = t.text
                            recentText = textSoFar.lines().takeLast(RECENT_LINES).joinToString("\n")
                        }
                        partial = t.partial
                    }
                    if (active) finalText = t.finish()
                } catch (_: Exception) {
                    active = false
                } finally {
                    t?.close()
                }
            }, "yachay-transcripcion").apply { start() }
        }

    fun offer(chunk: ByteArray) {
        if (!active) return
        // Más de 3 minutos de atraso: se deja para después, desde el archivo.
        if (queue.size > MAX_BACKLOG_CHUNKS) {
            active = false
            queue.clear()
            return
        }
        queue.put(chunk)
    }

    /** @return el texto y si la transcripción quedó completa. Tarda como mucho [FINISH_WAIT_MS]. */
    fun finish(): Pair<String, Boolean> {
        val worker = thread ?: return "" to false
        if (queue.size > MAX_FINISH_CHUNKS) {
            active = false
            queue.clear()
        }
        queue.put(ByteArray(0))
        worker.join(FINISH_WAIT_MS)
        val done = finalText
        active = false
        return if (done != null) done to true else textSoFar to false
    }

    companion object {
        private const val RECENT_LINES = 6
        private const val MAX_BACKLOG_CHUNKS = 3 * 60 * 10
        private const val MAX_FINISH_CHUNKS = 50
        private const val FINISH_WAIT_MS = 4_000L
    }
}
