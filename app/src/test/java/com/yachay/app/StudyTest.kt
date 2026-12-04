package com.yachay.app

import com.yachay.app.ai.NotesPrompt
import com.yachay.app.ai.parseCards
import com.yachay.app.ai.parseConceptMap
import com.yachay.app.ai.parseQuiz
import com.yachay.app.ai.parseTasks
import com.yachay.app.ai.toJson
import com.yachay.app.data.Flashcard
import com.yachay.app.data.Grade
import com.yachay.app.data.Photo
import com.yachay.app.data.ScheduleSlot
import com.yachay.app.data.SearchHit
import com.yachay.app.data.TaskKind
import com.yachay.app.data.review
import com.yachay.app.reminders.ClassReminders
import com.yachay.app.text.Block
import com.yachay.app.text.Exporter
import com.yachay.app.text.Latex
import com.yachay.app.ui.study.snippetOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.LocalDateTime
import java.util.zip.ZipInputStream

class StudyTest {
    @Test
    fun latexBecomesReadable() {
        assertEquals("x² + 2x", Latex.toUnicode("x^2 + 2x"))
        assertEquals("v = d/t", Latex.toUnicode("""v = \frac{d}{t}"""))
        assertEquals("A = πr²", Latex.toUnicode("""A = \pi r^2"""))
        assertEquals("(a+b)/(2c)", Latex.toUnicode("""\frac{a+b}{2c}"""))
        assertEquals("√(b² - 4ac)", Latex.toUnicode("""\sqrt{b^2 - 4ac}"""))
        assertEquals("∫₀¹ f(x) dx", Latex.toUnicode("""\int_0^1 f(x)\, dx"""))
        assertEquals("ΔH ≤ 0", Latex.toUnicode("""\Delta H \leq 0"""))
        assertEquals("e^(-kt)", Latex.toUnicode("e^{-kt}"))
    }

    @Test
    fun dollarsForMoneyAreLeftAlone() {
        assertEquals("La fórmula x² cuesta $20 y $30", Latex.replaceInText("La fórmula \$x^2\$ cuesta \$20 y \$30"))
        assertEquals("E = mc²", Latex.replaceInText("\$\$E = mc^2\$\$"))
    }

    @Test
    fun spacedRepetitionGrowsAndResets() {
        val now = 1_000_000L
        val c0 = Flashcard(lectureId = 1, subjectId = 1, front = "f", back = "b", dueAt = now)
        val c1 = c0.review(Grade.GOOD, now)
        assertEquals(1, c1.intervalDays)
        val c2 = c1.review(Grade.GOOD, now)
        assertEquals(6, c2.intervalDays)
        val c3 = c2.review(Grade.GOOD, now)
        assertTrue(c3.intervalDays >= 14)
        val again = c3.review(Grade.AGAIN, now)
        assertEquals(0, again.reps)
        assertEquals(now + 10 * 60 * 1000, again.dueAt)
        assertTrue(again.ease < c3.ease)
    }

    @Test
    fun parsesAiJsonEvenWithFences() {
        val cards = parseCards("Aquí tienes:\n```json\n[{\"frente\":\"¿Qué es?\",\"reverso\":\"Esto\"},{\"frente\":\"\",\"reverso\":\"x\"}]\n```")
        assertEquals(1, cards.size)
        val quiz =
            parseQuiz(
                """[{"tipo":"opcion","pregunta":"P1","opciones":["a","b","c","d"],"correcta":2,"explicacion":"e","tema":"Ángulos"},
                   {"tipo":"abierta","pregunta":"P2","respuesta":"R","tema":"Ángulos"},
                   {"tipo":"opcion","pregunta":"mala","opciones":["a","b"],"correcta":7,"tema":"x"}]""",
            )
        assertEquals(2, quiz.size)
        assertEquals(2, quiz[0].correct)
        assertTrue(quiz[1].open)
        val tasks = parseTasks("""[{"tipo":"examen","texto":"Poligonal","fecha":"el viernes","minuto":"12:34"},{"tipo":"otro","texto":"Traer wincha","fecha":"","minuto":""}]""")
        assertEquals(TaskKind.EXAM, tasks[0].kind)
        assertEquals(754_000L, tasks[0].positionMs)
        assertEquals(TaskKind.NOTICE, tasks[1].kind)
        val map = parseConceptMap("""{"t":"Topografía","c":[{"t":"Poligonal","c":[{"t":"Cerrada","c":[]}]}]}""")
        assertEquals("Cerrada", parseConceptMap(map.toJson()).children[0].children[0].title)
    }

    @Test
    fun exportBlocksAndDocx() {
        val md = "## Resumen\nTexto con **negrita** y \$x^2\$\n- uno\n  - dos\n1. paso"
        val blocks = Exporter.blocks(md)
        assertEquals(Block.Heading(2, "Resumen"), blocks[0])
        assertEquals(Block.Paragraph("Texto con **negrita** y x²"), blocks[1])
        assertEquals(Block.Bullet("•", "dos", 1), blocks[3])
        assertEquals(Block.Bullet("1.", "paso", 0), blocks[4])
        val out = ByteArrayOutputStream()
        Exporter.writeDocx("Clase <1>", "hoy", md, out)
        val names = ArrayList<String>()
        var document = ""
        ZipInputStream(out.toByteArray().inputStream()).use { zip ->
            var e = zip.nextEntry
            while (e != null) {
                names += e.name
                if (e.name == "word/document.xml") document = zip.readBytes().toString(Charsets.UTF_8)
                e = zip.nextEntry
            }
        }
        assertEquals(listOf("[Content_Types].xml", "_rels/.rels", "word/document.xml"), names)
        assertTrue(document.contains("Clase &lt;1&gt;"))
        assertTrue(document.contains("<w:b/>"))
        assertTrue(Exporter.plainText("T", md).contains("RESUMEN"))
    }

    @Test
    fun reminderPicksNextOccurrence() {
        // Miércoles 2 de diciembre de 2026, 10:00.
        val now = LocalDateTime.of(2026, 12, 2, 10, 0)
        val wedLater = ScheduleSlot(subjectId = 1, dayOfWeek = 3, startMinute = 14 * 60)
        assertEquals(LocalDateTime.of(2026, 12, 2, 14, 0), ClassReminders.nextTime(wedLater, now))
        val wedEarlier = ScheduleSlot(subjectId = 1, dayOfWeek = 3, startMinute = 8 * 60)
        assertEquals(LocalDateTime.of(2026, 12, 9, 8, 0), ClassReminders.nextTime(wedEarlier, now))
        val monday = ScheduleSlot(subjectId = 1, dayOfWeek = 1, startMinute = 7 * 60 + 30)
        assertEquals(LocalDateTime.of(2026, 12, 7, 7, 30), ClassReminders.nextTime(monday, now))
    }

    @Test
    fun searchSnippetFindsMinute() {
        val hit = SearchHit(1, "Clase", "Física", 0, "[00:05] hola\n[12:34] hoy vemos la Entropía de un sistema", "")
        val s = snippetOf(hit, "entropía")!!
        assertEquals(754_000L, s.positionMs)
        assertEquals("Entropía", s.match)
    }

    @Test
    fun notesPromptCarriesPhotosLanguageAndSlides() {
        val user =
            NotesPrompt.user("Física", "Clase 3", "[00:01] hello", emptyList(), listOf(Photo(lectureId = 1, positionMs = 125_000, path = "x", text = "F = ma")), "en", hasSlides = true)
        assertTrue(user.contains("<fotos_de_la_pizarra>\n[02:05]\nF = ma"))
        assertTrue(user.contains("inglés"))
        assertTrue(user.contains("diapositivas"))
        assertTrue(NotesPrompt.SYSTEM.contains("\$x^2 + 2x\$"))
    }
}
