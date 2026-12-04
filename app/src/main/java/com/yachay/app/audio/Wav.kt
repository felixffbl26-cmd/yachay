package com.yachay.app.audio

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Formato único de la app: 16 kHz, mono, 16 bits. Es lo que pide el reconocedor de voz. */
const val SAMPLE_RATE = 16_000
const val BYTES_PER_SECOND = SAMPLE_RATE * 2
const val WAV_HEADER_SIZE = 44

fun bytesToMs(bytes: Long): Long = bytes * 1000 / BYTES_PER_SECOND

/**
 * Escribe un WAV mientras se graba.
 *
 * La cabecera se reescribe cada pocos segundos con el tamaño real: si el teléfono se apaga o la app
 * se cierra a la mitad de la clase, el archivo queda reproducible hasta ese punto y no se pierde
 * nada de lo grabado.
 */
class WavWriter(file: File) : AutoCloseable {
    private val raf = RandomAccessFile(file, "rw")
    var dataBytes: Long = 0
        private set
    private var sinceHeader = 0L

    init {
        raf.setLength(0)
        raf.write(header(0))
    }

    fun write(buffer: ByteArray, length: Int) {
        raf.write(buffer, 0, length)
        dataBytes += length
        sinceHeader += length
        if (sinceHeader >= HEADER_REFRESH_BYTES) {
            refreshHeader()
            sinceHeader = 0
        }
    }

    private fun refreshHeader() {
        val end = raf.filePointer
        raf.seek(0)
        raf.write(header(dataBytes))
        raf.seek(end)
        raf.fd.sync()
    }

    override fun close() {
        refreshHeader()
        raf.close()
    }

    companion object {
        /** Cada 5 segundos de audio. */
        private const val HEADER_REFRESH_BYTES = BYTES_PER_SECOND * 5L
    }
}

fun header(dataBytes: Long): ByteArray {
    val b = ByteBuffer.allocate(WAV_HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
    b.put("RIFF".toByteArray())
    b.putInt((36 + dataBytes).toInt())
    b.put("WAVE".toByteArray())
    b.put("fmt ".toByteArray())
    b.putInt(16)
    b.putShort(1) // PCM
    b.putShort(1) // mono
    b.putInt(SAMPLE_RATE)
    b.putInt(BYTES_PER_SECOND)
    b.putShort(2) // block align
    b.putShort(16) // bits
    b.put("data".toByteArray())
    b.putInt(dataBytes.toInt())
    return b.array()
}

/**
 * Corrige la cabecera de un WAV que quedó a medias (la app se cerró grabando) y devuelve su
 * duración. Sin esto el reproductor lo cortaría en el último refresco de cabecera.
 */
fun repairWav(file: File): Long {
    if (!file.exists() || file.length() < WAV_HEADER_SIZE) return 0
    val dataBytes = file.length() - WAV_HEADER_SIZE
    RandomAccessFile(file, "rw").use { raf ->
        raf.seek(0)
        raf.write(header(dataBytes))
    }
    return bytesToMs(dataBytes)
}
