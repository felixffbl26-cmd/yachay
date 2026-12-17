package com.yachay.app.ui.subjects

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yachay.app.container
import com.yachay.app.data.Lecture
import com.yachay.app.data.NotesStatus
import com.yachay.app.data.SubjectSummary
import com.yachay.app.data.TranscriptStatus
import com.yachay.app.recording.RecordingController
import com.yachay.app.speech.SpeechModelState
import com.yachay.app.speech.formatClock
import com.yachay.app.ui.components.ConfirmDeleteDialog
import com.yachay.app.ui.components.DOCK_CLEARANCE_PORTRAIT
import com.yachay.app.ui.components.InitialBadge
import com.yachay.app.ui.components.IosChevron
import com.yachay.app.ui.components.IosGroup
import com.yachay.app.ui.components.IosIconBadge
import com.yachay.app.ui.components.IosLargeTopBar
import com.yachay.app.ui.components.IosRow
import com.yachay.app.ui.components.IosRowMenu
import com.yachay.app.ui.components.NameDialog
import com.yachay.app.ui.components.SoftCard
import com.yachay.app.ui.components.StateAction
import com.yachay.app.ui.components.StateView
import com.yachay.app.ui.components.deleteConsequence
import com.yachay.app.ui.components.formatDate
import com.yachay.app.ui.components.formatDuration
import com.yachay.app.ui.components.iosPalette
import com.yachay.app.ui.components.lectureCountLabel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.yachay.app.ai.LocalModelState
import com.yachay.app.update.UpdateState
import com.yachay.app.ui.profile.ProfileAvatar
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.filled.SystemUpdate

/** Donde empieza el texto de una fila con ícono: ahí arranca su separador, como en iOS. */
val ROW_TEXT_INSET = 62.dp

@Composable
fun HomeScreen(
    onOpenSubject: (Long) -> Unit,
    onOpenLecture: (Long) -> Unit,
    onOpenRecord: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStudy: () -> Unit,
) {
    val container = LocalContext.current.container
    val now = remember { System.currentTimeMillis() }
    val due by container.db.flashcards().observeDueCount(now).collectAsState(initial = 0)
    val tasks by container.db.tasks().observeAll().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val subjects by container.db.subjects().observeSummaries().collectAsState(initial = null)
    val recent by container.db.lectures().observeRecent(5).collectAsState(initial = emptyList())
    val recording by remember { RecordingController.state.map { it.lectureId != null }.distinctUntilChanged() }.collectAsState(initial = false)
    val speech by container.speech.state.collectAsState()
    val ai by container.llm.state.collectAsState()
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<SubjectSummary?>(null) }
    var deleting by remember { mutableStateOf<SubjectSummary?>(null) }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        IosLargeTopBar(title = "Materias") {
            IconButton(onClick = { creating = true }) {
                Icon(Icons.Filled.Add, contentDescription = "Nueva materia")
            }
        }
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = DOCK_CLEARANCE_PORTRAIT + 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (recording) RecordingBanner(onOpenRecord)
            Greeting()
            UpdateBanner()
            SetupHints(speech, ai, onOpenSettings)
            val open = tasks.count { !it.done }
            if (due > 0 || open > 0) {
                IosGroup(header = "Hoy", dividerInset = ROW_TEXT_INSET) {
                    if (due > 0) {
                        IosRow("Repasar $due ${if (due == 1) "tarjeta" else "tarjetas"}", "Unos minutos, antes de que se te olviden", leading = { IosIconBadge(Icons.Filled.Style, Color(0xFFFF9500)) }, trailing = { IosChevron() }, onClick = onOpenStudy)
                    }
                    if (open > 0) {
                        IosRow("$open ${if (open == 1) "pendiente" else "pendientes"} del profe", tasks.first { !it.done }.text, leading = { IosIconBadge(Icons.Filled.Checklist, Color(0xFFFF3B30)) }, trailing = { IosChevron() }, onClick = onOpenStudy)
                    }
                }
            }
            val list = subjects ?: return@Column
            if (list.isEmpty()) {
                StateView(
                    title = "Todavía no tienes materias",
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                    message = "Crea una materia por curso (Cálculo, Topografía...) y graba sus clases. La app las transcribe y te arma los apuntes.",
                    action = StateAction("Crear mi primera materia") { creating = true },
                    modifier = Modifier.padding(top = 24.dp),
                )
                return@Column
            }
            IosGroup(header = "Mis materias", dividerInset = ROW_TEXT_INSET) {
                list.forEach { s ->
                    IosRow(
                        title = s.name,
                        subtitle = lectureCountLabel(s.lectureCount),
                        leading = { InitialBadge(s.name, size = 34.dp) },
                        trailing = { IosRowMenu(name = s.name, onRename = { renaming = s }, onDelete = { deleting = s }) },
                        onClick = { onOpenSubject(s.id) },
                    )
                }
            }
            if (recent.isNotEmpty()) {
                val names = list.associate { it.id to it.name }
                IosGroup(header = "Últimas clases", dividerInset = ROW_TEXT_INSET) {
                    recent.forEach { lecture -> LectureRow(lecture, names[lecture.subjectId]) { onOpenLecture(lecture.id) } }
                }
            }
        }
    }

    if (creating) {
        NameDialog(title = "Nueva materia", confirmLabel = "Crear", onConfirm = { name ->
            scope.launch { container.ensureSubject(name) }
            creating = false
        }, onDismiss = { creating = false })
    }
    renaming?.let { s ->
        NameDialog(title = "Renombrar materia", confirmLabel = "Guardar", initialName = s.name, onConfirm = { name ->
            scope.launch { container.db.subjects().rename(s.id, name) }
            renaming = null
        }, onDismiss = { renaming = null })
    }
    deleting?.let { s ->
        ConfirmDeleteDialog(what = "la materia “${s.name}”", consequence = deleteConsequence(s.lectureCount), onConfirm = {
            scope.launch { container.deleteSubject(s.id) }
            deleting = null
        }, onDismiss = { deleting = null })
    }
}

@Composable
private fun RecordingBanner(onClick: () -> Unit) {
    val state by RecordingController.state.collectAsState()
    SoftCard(tint = iosPalette().red, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(Color(0xFFFF453A), CircleShape))
            Spacer(Modifier.size(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Grabando · ${formatClock(state.elapsedMs)}", fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
                Text(state.subjectName, fontSize = 13.sp, color = iosPalette().secondaryLabel)
            }
            IosChevron()
        }
    }
}

/** "Hola, Felix" con su foto, como la cabecera de una app de iPhone. */
@Composable
private fun Greeting() {
    val profile by LocalContext.current.container.profiles.profile.collectAsState()
    if (profile.name.isBlank()) return
    val hour = java.time.LocalTime.now().hour
    val hello = when (hour) { in 5..11 -> "Buenos días"; in 12..18 -> "Buenas tardes"; else -> "Buenas noches" }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
        ProfileAvatar(profile, 40.dp)
        Column(Modifier.padding(start = 12.dp)) {
            Text("$hello, ${profile.firstName}", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            if (profile.career.isNotBlank()) Text(profile.career, fontSize = 14.sp, color = iosPalette().secondaryLabel)
        }
    }
}

/** Cuando hay una versión nueva bajada: un solo toque para instalarla. */
@Composable
private fun UpdateBanner() {
    val updater = LocalContext.current.container.updater
    val state by updater.state.collectAsState()
    val ready = state as? UpdateState.Ready ?: return
    IosGroup(dividerInset = ROW_TEXT_INSET) {
        IosRow(
            title = "Yachay ${ready.release.version} está lista",
            subtitle = ready.release.notes.lineSequence().firstOrNull { it.isNotBlank() } ?: "Toca para instalar la nueva versión.",
            leading = { IosIconBadge(Icons.Filled.SystemUpdate, Color(0xFF34C759)) },
            trailing = { IosChevron("Instalar") },
            onClick = { updater.install(ready.apk) },
        )
    }
}

/** Los dos pasos de una sola vez que la app necesita, mientras falten. */
@Composable
private fun SetupHints(
    speech: SpeechModelState,
    ai: LocalModelState,
    onOpenSettings: () -> Unit,
) {
    val needsVoice = speech !is SpeechModelState.Ready
    val needsAi = ai !is LocalModelState.Ready
    if (!needsVoice && !needsAi) return
    IosGroup(header = "Para empezar", dividerInset = ROW_TEXT_INSET) {
        if (needsVoice) {
            IosRow(
                title = if (speech is SpeechModelState.Downloading) "Descargando voz en español… ${(speech.progress * 100).toInt()} %" else "Descarga la voz en español",
                subtitle = "Una sola vez, 40 MB. Después transcribe sin internet.",
                leading = { IosIconBadge(Icons.Filled.RecordVoiceOver, Color(0xFF30B0C7)) },
                trailing = { IosChevron() },
                onClick = onOpenSettings,
            )
        }
        if (needsAi) {
            IosRow(
                title =
                    when (ai) {
                        is LocalModelState.Downloading -> "Descargando la IA… ${ai.mb} de ${ai.totalMb} MB"
                        is LocalModelState.Failed -> "No se pudo bajar la IA: toca para reintentar"
                        else -> "Baja la IA para los apuntes"
                    },
                subtitle = "Una sola vez. Funciona sin internet y gratis.",
                leading = { IosIconBadge(Icons.Filled.AutoAwesome, Color(0xFFAF52DE)) },
                trailing = { IosChevron() },
                onClick = onOpenSettings,
            )
        }
    }
}

/** Una clase en una lista: título, materia o fecha, duración y en qué va. */
@Composable
fun LectureRow(
    lecture: Lecture,
    subjectName: String?,
    onClick: () -> Unit,
) {
    val (icon, color) =
        when {
            lecture.recording -> Icons.Filled.GraphicEq to Color(0xFFFF453A)
            lecture.notesStatus == NotesStatus.DONE || lecture.notesStatus == NotesStatus.INCOMPLETE -> Icons.Filled.CheckCircle to Color(0xFF30D158)
            lecture.transcriptStatus == TranscriptStatus.DONE -> Icons.Filled.AutoAwesome to Color(0xFFAF52DE)
            else -> Icons.Filled.HourglassTop to Color(0xFF8E8E93)
        }
    val detail = listOfNotNull(subjectName, formatDate(lecture.createdAt), lecture.durationMs.takeIf { it > 0 }?.let(::formatDuration)).joinToString(" · ")
    IosRow(
        title = lecture.title,
        subtitle = detail + "\n" + statusLabel(lecture),
        leading = { IosIconBadge(icon, color) },
        trailing = { IosChevron() },
        onClick = onClick,
    )
}

fun statusLabel(lecture: Lecture): String =
    when {
        lecture.recording -> "Grabando…"
        lecture.notesStatus == NotesStatus.DONE -> "Apuntes listos"
        lecture.notesStatus == NotesStatus.INCOMPLETE -> "Apuntes listos (incompletos)"
        lecture.notesStatus == NotesStatus.RUNNING -> "Escribiendo apuntes…"
        lecture.transcriptStatus == TranscriptStatus.DONE -> "Transcrita · falta generar apuntes"
        lecture.transcriptStatus == TranscriptStatus.RUNNING -> "Transcribiendo…"
        lecture.transcriptStatus == TranscriptStatus.ERROR -> "No se pudo transcribir"
        else -> "Falta transcribir"
    }
