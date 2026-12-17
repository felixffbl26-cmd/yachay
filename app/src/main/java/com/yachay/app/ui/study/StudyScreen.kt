package com.yachay.app.ui.study

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yachay.app.container
import com.yachay.app.data.NotesStatus
import com.yachay.app.data.StudyTask
import com.yachay.app.data.TopicScore
import com.yachay.app.speech.formatClock
import com.yachay.app.ui.components.BigStat
import com.yachay.app.ui.components.Hint
import com.yachay.app.ui.components.IosButton
import com.yachay.app.ui.components.IosButtonStyle
import com.yachay.app.ui.components.IosChevron
import com.yachay.app.ui.components.IosGroup
import com.yachay.app.ui.components.IosIconBadge
import com.yachay.app.ui.components.IosRow
import com.yachay.app.ui.components.IosScreen
import com.yachay.app.ui.components.formatDate
import com.yachay.app.ui.components.iosPalette
import com.yachay.app.ui.subjects.ROW_TEXT_INSET
import kotlinx.coroutines.launch

/** A dónde va la pestaña Estudiar. */
class StudyNav(
    val review: () -> Unit,
    val lecture: (Long) -> Unit,
    val guide: (Long) -> Unit,
    val chat: (Long) -> Unit,
    val newGuide: (Long) -> Unit,
)

/**
 * La pestaña Estudiar: lo que hay que repasar hoy, los pendientes que dejó el profe, el progreso por
 * tema según los cuestionarios, y las guías de examen.
 */
@Composable
fun StudyScreen(nav: StudyNav) {
    val container = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val now = remember { System.currentTimeMillis() }
    val due by container.db.flashcards().observeDueCount(now).collectAsState(initial = 0)
    val tasks by container.db.tasks().observeAll().collectAsState(initial = emptyList())
    val scores by container.db.quiz().observeScores().collectAsState(initial = emptyList())
    val guides by container.db.guides().observeAll().collectAsState(initial = emptyList())
    val subjects by container.db.subjects().observeAll().collectAsState(initial = emptyList())
    val names = subjects.associate { it.id to it.name }
    val open = tasks.filter { !it.done }

    IosScreen(title = "Estudiar", withDock = true) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigStat("$due", if (due == 1) "tarjeta para hoy" else "tarjetas para hoy", MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
            BigStat("${open.size}", if (open.size == 1) "pendiente" else "pendientes", iosPalette().red, Modifier.weight(1f))
        }
        IosButton(onClick = nav.review, style = IosButtonStyle.FILLED, enabled = due > 0, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Style, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(if (due > 0) "  Repasar ahora" else "  Nada que repasar hoy")
        }
        if (due == 0) Hint("Crea tarjetas desde los apuntes de una clase (Estudiar esta clase → Tarjetas). Se repasan con el método de Anki: cada una vuelve justo antes de que la olvides.")

        if (tasks.isNotEmpty()) {
            IosGroup(header = "Pendientes del profe") {
                tasks.take(30).forEach { t ->
                    TaskRow(t, names[t.subjectId], onToggle = { scope.launch { container.db.tasks().setDone(t.id, !t.done) } }, onOpen = { nav.lecture(t.lectureId) })
                }
            }
        }

        if (subjects.isNotEmpty()) {
            IosGroup(header = "Pregúntale a tus clases", footer = "Responde con lo que se dijo en clase y te dice en qué clase y minuto.", dividerInset = ROW_TEXT_INSET) {
                subjects.forEach { s ->
                    IosRow(s.name, "Chat con las clases de esta materia", leading = { IosIconBadge(Icons.Filled.Forum, Color(0xFF30B0C7)) }, trailing = { IosChevron() }, onClick = { nav.chat(s.id) })
                }
            }
        }

        Progress(scores, names)

        IosGroup(header = "Guías de examen", dividerInset = ROW_TEXT_INSET) {
            guides.forEach { g ->
                IosRow(
                    g.title,
                    formatDate(g.createdAt) + when (g.status) {
                        NotesStatus.RUNNING -> " · escribiéndose…"
                        NotesStatus.ERROR -> " · falló"
                        else -> ""
                    },
                    leading = { IosIconBadge(Icons.AutoMirrored.Filled.MenuBook, Color(0xFFAF52DE)) },
                    trailing = { IosChevron() },
                    onClick = { nav.guide(g.id) },
                )
            }
            subjects.forEach { s ->
                IosRow("Nueva guía de ${s.name}", "Elige las clases que entran", trailing = { IosChevron() }, onClick = { nav.newGuide(s.id) })
            }
            if (subjects.isEmpty()) IosRow("Todavía no hay materias", "Graba una clase primero")
        }
    }
}

/** Qué tan bien va cada tema, según los cuestionarios. */
@Composable
private fun Progress(
    scores: List<TopicScore>,
    names: Map<Long, String>,
) {
    if (scores.isEmpty()) return
    scores.groupBy { it.subjectId }.forEach { (subjectId, topics) ->
        IosGroup(header = "Progreso · ${names[subjectId] ?: ""}", footer = "Según tus respuestas en los cuestionarios. Lo que está en rojo, repásalo primero.") {
            topics.forEach { t -> TopicBar(t) }
        }
    }
}

@Composable
private fun TopicBar(score: TopicScore) {
    val ratio = score.correct.toFloat() / score.total.coerceAtLeast(1)
    val color =
        when {
            ratio >= 0.8f -> Color(0xFF34C759)
            ratio >= 0.5f -> Color(0xFFFF9500)
            else -> Color(0xFFFF3B30)
        }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row {
            Text(score.topic, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            Text("${score.correct}/${score.total}", fontSize = 15.sp, color = iosPalette().secondaryLabel)
        }
        Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(8.dp).clip(CircleShape).background(iosPalette().fill)) {
            Box(Modifier.fillMaxWidth(ratio.coerceIn(0.03f, 1f)).height(8.dp).clip(CircleShape).background(color))
        }
    }
}

/** Un pendiente con su círculo para marcarlo hecho, como en Recordatorios de iOS. */
@Composable
fun TaskRow(
    task: StudyTask,
    subjectName: String?,
    onToggle: () -> Unit,
    onOpen: (() -> Unit)? = null,
) {
    val accent = iosPalette().blue
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (task.done) accent else Color.Transparent)
                .then(if (task.done) Modifier else Modifier.background(iosPalette().fill))
                .clickable(onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            if (task.done) Icon(Icons.Filled.Check, contentDescription = "Hecho", tint = Color.White, modifier = Modifier.size(16.dp))
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                task.text,
                fontSize = 16.sp,
                color = if (task.done) iosPalette().secondaryLabel else MaterialTheme.colorScheme.onSurface,
                textDecoration = if (task.done) TextDecoration.LineThrough else null,
            )
            val detail =
                listOfNotNull(
                    task.kind.label,
                    subjectName,
                    task.due.takeIf { it.isNotBlank() }?.let { "para $it" },
                    task.positionMs.takeIf { it > 0 }?.let { "min. ${formatClock(it)}" },
                ).joinToString(" · ")
            if (detail.isNotEmpty()) Text(detail, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = if (task.due.isNotBlank() && !task.done) iosPalette().red else iosPalette().secondaryLabel)
        }
    }
}
