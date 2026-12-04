package com.yachay.app.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.File
import java.nio.ByteOrder

/**
 * Convierte cualquier audio que Android sepa leer (m4a, mp3, ogg, opus de WhatsApp, wav...) al WAV
 * de 16 kHz mono de la app, para poder transcribir grabaciones hechas con otra aplicación.
 */
object AudioImporter {
    private const val TIMEOUT_US = 10_000L

    /** @param onProgress fracción 0..1 del archivo ya convertida. */
    fun import(
        context: Context,
        uri: Uri,
        target: File,
        onProgress: (Float) -> Unit,
    ): Long {
        val extractor = MediaExtractor()
        extractor.setDataSource(context, uri, null)
        val track = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: error("El archivo no tiene una pista de audio")
        extractor.selectTrack(track)
        val format = extractor.getTrackFormat(track)
        val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
        val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(format, null, null, 0)
        codec.start()

        var sourceRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val resampler = Resampler()
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        WavWriter(target).use { wav ->
            while (!outputDone) {
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inIndex >= 0) {
                        val buffer = codec.getInputBuffer(inIndex)!!
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                            if (durationUs > 0) onProgress((extractor.sampleTime.toFloat() / durationUs).coerceIn(0f, 1f))
                            extractor.advance()
                        }
                    }
                }
                val outIndex = codec.dequeueOutputBuffer(info, TIMEOUT_US)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        sourceRate = codec.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = codec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                    outIndex >= 0 -> {
                        val out = codec.getOutputBuffer(outIndex)!!.order(ByteOrder.LITTLE_ENDIAN)
                        out.position(info.offset)
                        out.limit(info.offset + info.size)
                        val shorts = out.asShortBuffer()
                        val frames = shorts.remaining() / channels
                        val mono = ShortArray(frames)
                        for (f in 0 until frames) {
                            var sum = 0
                            for (c in 0 until channels) sum += shorts.get(f * channels + c)
                            mono[f] = (sum / channels).toShort()
                        }
                        val pcm = resampler.process(mono, sourceRate)
                        wav.write(pcm, pcm.size)
                        codec.releaseOutputBuffer(outIndex, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
            }
            codec.stop()
            codec.release()
            extractor.release()
            onProgress(1f)
            return bytesToMs(wav.dataBytes)
        }
    }

    /** Remuestreo lineal a 16 kHz, continuo entre bloques. Sobra para voz. */
    private class Resampler {
        private var position = 0.0
        private var last: Short = 0

        fun process(input: ShortArray, sourceRate: Int): ByteArray {
            if (input.isEmpty()) return ByteArray(0)
            val step = sourceRate.toDouble() / SAMPLE_RATE
            val out = ArrayList<Short>(((input.size / step) + 2).toInt())
            while (position < input.size) {
                val i = position.toInt()
                val frac = position - i
                val a = if (i == 0) last.toInt() else input[i - 1].toInt()
                val b = input[i].toInt()
                out.add((a + (b - a) * frac).toInt().toShort())
                position += step
            }
            position -= input.size
            last = input.last()
            val bytes = ByteArray(out.size * 2)
            out.forEachIndexed { k, s ->
                bytes[2 * k] = (s.toInt() and 0xFF).toByte()
                bytes[2 * k + 1] = ((s.toInt() shr 8) and 0xFF).toByte()
            }
            return bytes
        }
    }
}
