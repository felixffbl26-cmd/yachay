package com.yachay.app.data

import kotlin.math.max
import kotlin.math.roundToInt

/** Las cuatro respuestas de repaso, como en Anki. */
enum class Grade(val label: String, val quality: Int) {
    AGAIN("Otra vez", 1),
    HARD("Difícil", 3),
    GOOD("Bien", 4),
    EASY("Fácil", 5),
}

private const val DAY_MS = 24L * 60 * 60 * 1000

/**
 * Repaso espaciado SM-2 (el algoritmo de Anki): cada acierto aleja la próxima vez que la tarjeta
 * aparece; un fallo la trae de vuelta en 10 minutos.
 */
fun Flashcard.review(grade: Grade, now: Long = System.currentTimeMillis()): Flashcard {
    if (grade == Grade.AGAIN) {
        return copy(reps = 0, intervalDays = 0, ease = max(1.3, ease - 0.2), dueAt = now + 10 * 60 * 1000)
    }
    val q = grade.quality
    val newEase = max(1.3, ease + (0.1 - (5 - q) * (0.08 + (5 - q) * 0.02)))
    val interval =
        when (reps) {
            0 -> if (grade == Grade.EASY) 4 else 1
            1 -> if (grade == Grade.HARD) 3 else 6
            else -> max(intervalDays + 1, (intervalDays * newEase * if (grade == Grade.HARD) 0.8 else 1.0).roundToInt())
        }
    return copy(reps = reps + 1, intervalDays = interval, ease = newEase, dueAt = now + interval * DAY_MS)
}

/** "10 min", "1 día", "6 días": cuándo vuelve la tarjeta, para el botón de cada respuesta. */
fun Flashcard.nextLabel(grade: Grade): String {
    val next = review(grade, 0)
    return if (next.intervalDays == 0) "10 min" else if (next.intervalDays == 1) "1 día" else "${next.intervalDays} días"
}
