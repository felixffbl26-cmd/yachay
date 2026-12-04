package com.yachay.app

import com.yachay.app.ai.NotesGenerator
import com.yachay.app.ai.NotesPrompt
import com.yachay.app.ai.NotesResult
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
    fun promptIncludesMarkersAndTranscript() {
        val user = NotesPrompt.user("Topografía", "Clase 1", "[00:01] hola", listOf(Marker(lectureId = 1, positionMs = 61_000, kind = MarkerKind.DOUBT)))
        assertTrue(user.contains("[01:01] No entendí"))
        assertTrue(user.contains("<transcripcion>\n[00:01] hola\n</transcripcion>"))
    }

    @Test
    fun missingKeyIsReportedWithoutNetwork() {
        val r = NotesGenerator { null }.generate("M", "C", "[00:00] x", emptyList()) {}
        assertTrue(r is NotesResult.Failed && r.message.contains("Ajustes"))
    }

    /** Recorre el SDK de verdad: arma el pedido con streaming y fallbacks y lo manda a la API. */
    @Test
    fun invalidKeyGoesThroughTheRealApi() {
        val r = NotesGenerator { "sk-ant-invalida" }.generate("Topografía", "Clase 1", "[00:00] La poligonal cerrada", emptyList()) {}
        println("generate -> $r")
        assertTrue(r is NotesResult.Failed && r.message.contains("no es válida"))
        val test = NotesGenerator { null }.testKey("sk-ant-invalida")
        println("testKey -> $test")
        assertTrue(test!!.contains("no es válida"))
    }
}

/**
 * Prueba real de apuntes (cuesta unos centavos). Sólo corre si hay una clave en la variable de
 * entorno ANTHROPIC_API_KEY; si no, se salta. Para correrla:
 *   set ANTHROPIC_API_KEY=sk-ant-...   y luego   gradlew testDebugUnitTest
 */
class RealNotesTest {
    @Test
    fun generatesRealNotes() {
        val key = System.getenv("ANTHROPIC_API_KEY")
        org.junit.Assume.assumeTrue("Sin ANTHROPIC_API_KEY: se salta", !key.isNullOrBlank())
        var streamed = 0
        val transcript =
            """
            [00:00] buenos días hoy vamos a ver la poligonal cerrada en topografía
            [00:20] una poligonal cerrada empieza y termina en el mismo punto
            [00:41] el error de cierre angular se calcula comparando la suma de ángulos internos con ciento ochenta por n menos dos
            [01:10] esto entra en el examen del viernes así que estúdienlo
            """.trimIndent()
        val r = NotesGenerator { key }.generate("Topografía", "Poligonales", transcript, emptyList()) { streamed++ }
        println(r)
        assertTrue("Resultado: $r", r is NotesResult.Done || r is NotesResult.Incomplete)
        val md = (r as? NotesResult.Done)?.markdown ?: (r as NotesResult.Incomplete).markdown
        assertTrue(md.contains("## Resumen"))
        assertTrue(streamed > 1)
    }
}
