package com.yachay.app.ui.study

import androidx.compose.foundation.background
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yachay.app.ai.Claude
import com.yachay.app.ai.QuizQuestion
import com.yachay.app.container
import com.yachay.app.data.Lecture
import com.yachay.app.data.QuizAnswer
import com.yachay.app.text.Latex
import com.yachay.app.ui.components.Hint
import com.yachay.app.ui.components.IosButton
import com.yachay.app.ui.components.IosButtonStyle
import com.yachay.app.ui.components.IosScreen
import com.yachay.app.ui.components.MarkdownText
import com.yachay.app.ui.components.PanelBack
import com.yachay.app.ui.components.SoftCard
import com.yachay.app.ui.components.StateView
import com.yachay.app.ui.components.iosPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Cuestionario de práctica de una clase: 6 de opción múltiple y 2 abiertas. Cada respuesta queda
 * guardada con su tema, y de ahí sale el progreso de la pestaña Estudiar.
 */
@Composable
fun QuizScreen(
    lectureId: Long,
    onBack: () -> Unit,
) {
    val container = LocalContext.current.container
    val scope = rememberCoroutineScope()
    var lecture by remember { mutableStateOf<Lecture?>(null) }
    var questions by remember { mutableStateOf<List<QuizQuestion>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var index by remember { mutableIntStateOf(0) }
    var chosen by remember { mutableStateOf<Int?>(null) }
    var revealed by remember { mutableStateOf(false) }
    var right by remember { mutableIntStateOf(0) }

    LaunchedEffect(lectureId, attempt) {
        questions = null
        error = null
        index = 0
        right = 0
        chosen = null
        revealed = false
        withContext(Dispatchers.IO) {
            try {
                val l = container.db.lectures().get(lectureId) ?: return@withContext
                lecture = l
                val subject = container.db.subjects().get(l.subjectId)?.name ?: ""
                val text = l.notes.ifBlank { l.transcript }
                if (text.isBlank()) {
                    error = "Esta clase todavía no tiene apuntes ni transcripción."
                } else {
                    questions = container.study.quiz(subject, text).ifEmpty { throw IllegalStateException("La IA no armó preguntas. Vuelve a intentar.") }
                }
            } catch (e: Exception) {
                error = Claude.describe(e)
            }
        }
    }

    fun record(correct: Boolean) {
        val l = lecture ?: return
        val q = questions?.getOrNull(index) ?: return
        if (correct) right++
        scope.launch { container.db.quiz().insert(QuizAnswer(lectureId = l.id, subjectId = l.subjectId, topic = q.topic, correct = correct)) }
    }

    IosScreen(title = "Cuestionario", back = PanelBack("Atrás", onBack), spacing = 12.dp) {
        val qs = questions
        when {
            error != null -> {
                Hint(error!!, iosPalette().red)
                IosButton(onClick = { attempt++ }, style = IosButtonStyle.GLASS) { Text("Volver a intentar") }
            }
            qs == null ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 24.dp)) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Hint("Armando preguntas sobre la clase…")
                }
            index >= qs.size -> {
                StateView(
                    title = "$right de ${qs.size}",
                    message =
                        when {
                            right == qs.size -> "¡Perfecto! Dominas esta clase."
                            right >= qs.size * 0.7 -> "Muy bien. Revisa en Estudiar → Progreso los temas que fallaste."
                            else -> "Repasa los apuntes y vuelve a intentarlo: en Estudiar → Progreso ves qué temas reforzar."
                        },
                    modifier = Modifier.padding(top = 24.dp),
                )
                IosButton(onClick = { attempt++ }, style = IosButtonStyle.FILLED, modifier = Modifier.fillMaxWidth()) { Text("Otro cuestionario") }
            }
            else -> {
                val q = qs[index]
                Hint("Pregunta ${index + 1} de ${qs.size} · ${q.topic}")
                SoftCard { Text(Latex.replaceInText(q.question), fontSize = 20.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface) }
                if (q.open) {
                    if (!revealed) {
                        Hint("Responde en voz alta o en tu cuaderno, y luego mira la respuesta.")
                        IosButton(onClick = { revealed = true }, style = IosButtonStyle.FILLED, modifier = Modifier.fillMaxWidth()) { Text("Ver respuesta") }
                    } else {
                        SoftCard { MarkdownText(q.explanation) }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            IosButton(onClick = {
                                record(false)
                                revealed = false
                                index++
                            }, style = IosButtonStyle.DESTRUCTIVE, modifier = Modifier.weight(1f)) { Text("No la sabía") }
                            IosButton(onClick = {
                                record(true)
                                revealed = false
                                index++
                            }, style = IosButtonStyle.FILLED, modifier = Modifier.weight(1f)) { Text("La sabía") }
                        }
                    }
                } else {
                    q.options.forEachIndexed { i, option ->
                        val answered = chosen != null
                        val color =
                            when {
                                answered && i == q.correct -> Color(0xFF34C759)
                                answered && i == chosen -> Color(0xFFFF3B30)
                                else -> null
                            }
                        val fill by animateColorAsState(color?.copy(alpha = 0.18f) ?: iosPalette().groupFill, label = "opcion")
                        val haptic = LocalHapticFeedback.current
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(fill)
                                    .clickable(enabled = !answered, role = Role.Button) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        chosen = i
                                        record(i == q.correct)
                                    }.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("${'A' + i}", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = color ?: MaterialTheme.colorScheme.primary, modifier = Modifier.width(28.dp))
                            Text(Latex.replaceInText(option), fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    if (chosen != null) {
                        if (q.explanation.isNotBlank()) Hint((if (chosen == q.correct) "✅ " else "❌ ") + Latex.replaceInText(q.explanation))
                        IosButton(onClick = {
                            chosen = null
                            index++
                        }, style = IosButtonStyle.FILLED, modifier = Modifier.fillMaxWidth()) { Text(if (index + 1 < qs.size) "Siguiente" else "Ver resultado") }
                    }
                }
            }
        }
    }
}
