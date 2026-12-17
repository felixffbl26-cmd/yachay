package com.yachay.app

import com.yachay.app.ai.NotesPrompt
import com.yachay.app.audio.WavWriter
import com.yachay.app.audio.repairWav
import com.yachay.app.data.Marker
import com.yachay.app.data.MarkerKind
import com.yachay.app.speech.formatClock
import com.yachay.app.speech.parseTranscript
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

class YachayTest {
    @Test
    fun clockFormats() {
        assertEquals("00:00", formatClock(0))
        assertEquals("12:34", formatClock(754_000))
        assertEquals("1:02:03", formatClock(3_723_000))
    }

    @Test
    fun transcriptRoundTrip() {
        val lines = parseTranscript("[00:05] Hola a todos\n[12:34] La derivada mide el cambio\n\n[1:02:03] Fin de la clase\nbasura")
        assertEquals(3, lines.size)
        assertEquals(5_000L, lines[0].positionMs)
        assertEquals("La derivada mide el cambio", lines[1].text)
        assertEquals(3_723_000L, lines[2].positionMs)
    }

    @Test
    fun wavSurvivesACrash() {
        val f = File.createTempFile("clase", ".wav")
        val w = WavWriter(f)
        w.write(ByteArray(32_000 * 3), 32_000 * 3) // 3 s
        // Simula un corte: no se llama close(), la cabecera puede estar desactualizada.
        assertEquals(3_000L, repairWav(f))
        RandomAccessFile(f, "r").use { raf ->
            raf.seek(40)
            val size = Integer.reverseBytes(raf.readInt())
            assertEquals(96_000, size)
        }
        f.delete()
    }

    @Test
    fun notesAreAssembledWithoutAi() {
        val transcript =
            """
            [00:05] hoy vemos la poligonal cerrada
            [01:01] el error de cierre angular sale de la suma de ángulos
            [02:10] ojo esto entra en el examen del viernes
            [03:00] para la próxima clase traigan su wincha
            """.trimIndent()
        val body = "### Poligonal cerrada\n- La **poligonal cerrada** empieza y termina en el mismo punto [00:05]\n- Suma: \$180(n-2)\$"
        val md =
            NotesPrompt.assemble(
                "Clase de poligonales.",
                body,
                transcript,
                listOf(Marker(id = 7, lectureId = 1, positionMs = 61_000, kind = MarkerKind.DOUBT)),
                mapOf(7L to "Es la diferencia entre lo medido y lo teórico."),
                "1. ¿Qué es?\n   - Una figura.",
                null,
            )
        println(md)
        assertTrue(md.startsWith("## Resumen\nClase de poligonales."))
        assertTrue(md.contains("## Conceptos clave\n- **poligonal cerrada**"))
        assertTrue(md.contains("## Fórmulas\n- \$180(n-2)\$"))
        assertTrue(md.contains("Examen: Ojo esto entra en el examen del viernes — **el viernes** [02:10]"))
        assertTrue(md.contains("traigan su wincha"))
        assertTrue(md.contains("**[01:01] No entendí**"))
        assertTrue(md.contains("  - Es la diferencia"))
        assertTrue(md.contains("## Preguntas de repaso"))
    }
}
