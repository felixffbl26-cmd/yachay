package com.yachay.app.ui.lecture

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.yachay.app.LectureJob
import com.yachay.app.ai.Claude
import com.yachay.app.container
import com.yachay.app.data.Lecture
import com.yachay.app.data.Marker
import com.yachay.app.data.NotesStatus
import com.yachay.app.data.Photo
import com.yachay.app.data.StudyTask
import com.yachay.app.data.TranscriptStatus
import com.yachay.app.speech.SpeechModelState
import com.yachay.app.speech.formatClock
import com.yachay.app.speech.parseTranscript
import com.yachay.app.text.Exporter
import com.yachay.app.ui.components.AudioPlayerBar
import com.yachay.app.ui.components.AudioPlayerState
import com.yachay.app.ui.components.ConfirmDeleteDialog
import com.yachay.app.ui.components.GlassSheet
import com.yachay.app.ui.components.Hint
import com.yachay.app.ui.components.IosActionRow
import com.yachay.app.ui.components.IosButton
import com.yachay.app.ui.components.IosButtonStyle
import com.yachay.app.ui.components.IosChevron
import com.yachay.app.ui.components.IosGroup
import com.yachay.app.ui.components.IosIconBadge
import com.yachay.app.ui.components.IosRow
import com.yachay.app.ui.components.IosScreen
import com.yachay.app.ui.components.IosSectionHeader
import com.yachay.app.ui.components.IosSegmented
import com.yachay.app.ui.components.MarkdownText
import com.yachay.app.ui.components.NameDialog
import com.yachay.app.ui.components.PanelBack
import com.yachay.app.ui.components.SoftCard
import com.yachay.app.ui.components.TileRow
import com.yachay.app.ui.components.ToolTile
import com.yachay.app.ui.components.formatDate
import com.yachay.app.ui.components.formatDuration
import com.yachay.app.ui.components.iosPalette
import com.yachay.app.ui.components.rememberAudioPlayer
import com.yachay.app.ui.study.TaskRow
import com.yachay.app.ui.subjects.ROW_TEXT_INSET
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** A dónde puede ir la pantalla de una clase. */
class LectureNav(
    val back: () -> Unit,
    val settings: () -> Unit,
    val quiz: (Long) -> Unit,
    val map: (Long) -> Unit,
    val review: (Long) -> Unit,
)

@Composable
fun LectureScreen(
    lectureId: Long,
    nav: LectureNav,
) {
    val context = LocalContext.current
    val container = context.container
    val scope = rememberCoroutineScope()
    val lecture by container.db.lectures().observe(lectureId).collectAsState(initial = null)
    val markers by container.db.markers().observe(lectureId).collectAsState(initial = emptyList())
    val photos by container.db.photos().observe(lectureId).collectAsState(initial = emptyList())
    val jobs by container.jobs.collectAsState()
    var tab by remember { mutableIntStateOf(0) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    val current = lecture ?: return
    val job = jobs[lectureId]
    val player = rememberAudioPlayer(current.audioPath, enabled = !current.recording && job !is LectureJob.Importing)

    IosScreen(
        title = current.title,
        back = PanelBack("Atrás", nav.back),
        spacing = 12.dp,
        actions = {
            IconButton(onClick = { exporting = true }, enabled = current.notes.isNotBlank() || current.transcript.isNotBlank()) {
                Icon(Icons.Filled.IosShare, contentDescription = "Exportar o compartir")
            }
            IconButton(onClick = { renaming = true }) { Icon(Icons.Filled.Edit, contentDescription = "Renombrar") }
            IconButton(onClick = { deleting = true }) { Icon(Icons.Filled.Delete, contentDescription = "Eliminar clase", tint = iosPalette().red) }
        },
    ) {
        Hint(listOfNotNull(formatDate(current.createdAt), formatDuration(current.durationMs), if (current.language == "en") "Clase en inglés" else null).joinToString(" · "))
        if (job is LectureJob.Importing) Progress("Importando audio…", job.progress) else AudioPlayerBar(player)
        IosSegmented(listOf("Apuntes", "Texto", "Marcas ${markers.size}", "Fotos ${photos.size}"), tab, { tab = it })
        when (tab) {
            0 -> NotesTab(current, job, player, nav)
            1 -> TranscriptTab(current, job, player)
            2 -> MarkersTab(markers, player) { id -> scope.launch { container.db.markers().delete(id) } }
            else -> PhotosTab(current, photos, player)
        }
    }

    if (exporting) {
        val body = current.notes.ifBlank { current.transcript }
        val subtitle = listOf(formatDate(current.createdAt), formatDuration(current.durationMs)).joinToString(" · ")
        GlassSheet(title = "Exportar apuntes", onDismiss = { exporting = false }) {
            IosGroup(dividerInset = ROW_TEXT_INSET) {
                IosRow("PDF", "Para imprimir o mandar", leading = { IosIconBadge(Icons.Filled.PictureAsPdf, Color(0xFFFF3B30)) }, trailing = { IosChevron() }, onClick = {
                    Exporter.share(context, current.title, subtitle, body, "pdf")
                    exporting = false
                })
                IosRow("Word (.docx)", "Se abre en Word, Google Docs o Notion", leading = { IosIconBadge(Icons.AutoMirrored.Filled.Assignment, Color(0xFF007AFF)) }, trailing = { IosChevron() }, onClick = {
                    Exporter.share(context, current.title, subtitle, body, "docx")
                    exporting = false
                })
                IosRow("Texto", "WhatsApp, correo o una nota", leading = { IosIconBadge(Icons.Filled.IosShare, Color(0xFF34C759)) }, trailing = { IosChevron() }, onClick = {
                    Exporter.shareText(context, current.title, body)
                    exporting = false
                })
            }
            Hint("Para Notion o Google Docs: exporta en Word y ábrelo allí; o comparte el texto con su app.")
        }
    }
    if (renaming) {
        NameDialog(title = "Renombrar clase", confirmLabel = "Guardar", initialName = current.title, onConfirm = { name ->
            scope.launch { container.db.lectures().rename(lectureId, name) }
            renaming = false
        }, onDismiss = { renaming = false })
    }
    if (deleting) {
        ConfirmDeleteDialog(what = "esta clase", consequence = "Se borran el audio, la transcripción, los apuntes, las fotos y sus tarjetas. Esto no se puede deshacer.", onConfirm = {
            deleting = false
            nav.back()
            container.scope.launch { container.deleteLecture(current) }
        }, onDismiss = { deleting = false })
    }
}

@Composable
private fun ColumnScope.NotesTab(
    lecture: Lecture,
    job: LectureJob?,
    player: AudioPlayerState,
    nav: LectureNav,
) {
    val container = LocalContext.current.container
    val hasTranscript = lecture.transcript.isNotBlank()
    var explaining by remember { mutableStateOf<String?>(null) }
    when {
        job is LectureJob.WritingNotes -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Hint("Escribiendo tus apuntes…")
            }
            if (job.text.isNotBlank()) SoftCard { MarkdownText(job.text) }
        }
        lecture.notes.isNotBlank() -> {
            if (lecture.notesStatus == NotesStatus.INCOMPLETE) Hint("Los apuntes quedaron cortados porque la clase es muy larga. Puedes regenerarlos.")
            if (lecture.notesStatus == NotesStatus.ERROR && lecture.notesError != null) Hint(lecture.notesError, iosPalette().red)
            SoftCard { MarkdownText(lecture.notes, onSeek = { player.seekTo(it) }, onExplain = { explaining = it }) }
            StudyTools(lecture, nav)
            IosButton(onClick = { container.generateNotes(lecture.id) }, style = IosButtonStyle.GLASS, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("  Volver a generar")
            }
        }
        else -> {
            SoftCard {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(32.dp))
                Spacer(Modifier.height(8.dp))
                Text("Apuntes automáticos", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Resumen, esquema, fórmulas, conceptos clave, lo que entra en el examen, tus marcas explicadas y preguntas de repaso. Usa también tus fotos de la pizarra y el PDF del profe.",
                    fontSize = 15.sp,
                    color = iosPalette().secondaryLabel,
                )
            }
            if (lecture.notesStatus == NotesStatus.ERROR && lecture.notesError != null) Hint(lecture.notesError, iosPalette().red)
            when {
                !hasTranscript -> Hint("Primero hace falta la transcripción (pestaña Texto).")
                !container.apiKeys.hasKey() ->
                    IosButton(onClick = nav.settings, modifier = Modifier.fillMaxWidth()) { Text("Agregar mi clave de Claude") }
                else ->
                    IosButton(onClick = { container.generateNotes(lecture.id) }, style = IosButtonStyle.FILLED, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("  Generar apuntes")
                    }
            }
        }
    }
    SlidesRow(lecture)
    explaining?.let { section -> ExplainSheet(lecture, section) { explaining = null } }
}

/** Las herramientas para estudiar esta clase, debajo de los apuntes. */
@Composable
private fun StudyTools(
    lecture: Lecture,
    nav: LectureNav,
) {
    val container = LocalContext.current.container
    val busy by container.busy.collectAsState()
    val cards by container.db.flashcards().observeCount(lecture.id).collectAsState(initial = 0)
    val tasks by container.db.tasks().observeByLecture(lecture.id).collectAsState(initial = emptyList<StudyTask>())
    val scope = rememberCoroutineScope()
    IosSectionHeader("Estudiar esta clase")
    TileRow {
        ToolTile(
            Icons.Filled.Style,
            Color(0xFFFF9500),
            "Tarjetas",
            if (cards > 0) "$cards tarjetas · repasar" else "Crear flashcards",
            Modifier.weight(1f),
            busy = "cards-${lecture.id}" in busy,
        ) { if (cards > 0) nav.review(lecture.id) else container.makeFlashcards(lecture.id) }
        ToolTile(Icons.Filled.Quiz, Color(0xFF34C759), "Cuestionario", "8 preguntas de práctica", Modifier.weight(1f)) { nav.quiz(lecture.id) }
    }
    TileRow {
        ToolTile(Icons.Filled.AccountTree, Color(0xFF5856D6), "Mapa conceptual", "Los temas y cómo se conectan", Modifier.weight(1f)) { nav.map(lecture.id) }
        ToolTile(
            Icons.AutoMirrored.Filled.Assignment,
            Color(0xFFFF3B30),
            "Pendientes",
            if (tasks.isEmpty()) "Buscar avisos del profe" else "${tasks.count { !it.done }} por hacer",
            Modifier.weight(1f),
            busy = "tasks-${lecture.id}" in busy,
        ) { container.refreshTasks(lecture.id) }
    }
    if (cards > 0) {
        IosActionRow("Crear más tarjetas", onClick = { container.makeFlashcards(lecture.id) }, enabled = "cards-${lecture.id}" !in busy)
    }
    if (tasks.isNotEmpty()) {
        IosGroup(header = "Avisos del profe") {
            tasks.forEach { t -> TaskRow(t, subjectName = null, onToggle = { scope.launch { container.db.tasks().setDone(t.id, !t.done) } }) }
        }
    }
}

/** El PDF o las diapositivas del profe: los apuntes se ordenan siguiéndolas. */
@Composable
private fun SlidesRow(lecture: Lecture) {
    val container = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? -> if (uri != null) container.attachSlides(lecture.id, uri) }
    IosGroup(header = "Diapositivas del profe", footer = "Con el PDF, los apuntes siguen sus diapositivas y cada explicación queda junto a la suya.", dividerInset = ROW_TEXT_INSET) {
        if (lecture.slidesPath != null) {
            IosRow("PDF adjuntado", "Vuelve a generar los apuntes para usarlo", leading = { IosIconBadge(Icons.Filled.PictureAsPdf, Color(0xFFFF3B30)) })
            IosActionRow("Quitar PDF", destructive = true, onClick = { scope.launch { container.detachSlides(lecture) } })
        } else {
            IosRow("Adjuntar PDF del profe", "Hasta 20 MB", leading = { IosIconBadge(Icons.Filled.PictureAsPdf, Color(0xFFFF3B30)) }, trailing = { IosChevron() }, onClick = { picker.launch(arrayOf("application/pdf")) })
        }
    }
}

/** "Explícamelo fácil": la IA reescribe una parte de los apuntes, en vivo. */
@Composable
private fun ExplainSheet(
    lecture: Lecture,
    section: String,
    onDismiss: () -> Unit,
) {
    val container = LocalContext.current.container
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(section) {
        withContext(Dispatchers.IO) {
            try {
                val subject = container.db.subjects().get(lecture.subjectId)?.name ?: ""
                container.study.explainSimple(subject, section) { text = it }
            } catch (e: Exception) {
                error = Claude.describe(e)
            }
        }
    }
    GlassSheet(title = "Explicado fácil", onDismiss = onDismiss) {
        when {
            error != null -> Hint(error!!, iosPalette().red)
            text.isBlank() ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Hint("Pensando cómo explicarlo…")
                }
            else -> MarkdownText(text)
        }
    }
}

@Composable
private fun ColumnScope.TranscriptTab(
    lecture: Lecture,
    job: LectureJob?,
    player: AudioPlayerState,
) {
    val container = LocalContext.current.container
    val voice = container.speechFor(lecture.language)
    val voiceState by voice.state.collectAsState()
    if (job is LectureJob.Transcribing) {
        Progress("Transcribiendo sin internet…", job.progress)
        return
    }
    val lines = remember(lecture.transcript) { parseTranscript(lecture.transcript) }
    if (lines.isEmpty()) {
        Hint(
            when (lecture.transcriptStatus) {
                TranscriptStatus.ERROR -> "No se pudo transcribir este audio."
                TranscriptStatus.LIVE -> "Se está transcribiendo mientras grabas."
                else -> if (lecture.transcript.isBlank() && lecture.transcriptStatus == TranscriptStatus.DONE) "No se reconoció voz en el audio." else "Esta clase todavía no tiene transcripción."
            },
        )
    } else {
        Hint("Toca una frase para escucharla.")
        SoftCard(contentPadding = 0.dp) {
            // La frase que suena ahora se resalta, para seguir el audio con la vista.
            val activeIndex = if (player.playing) lines.indexOfLast { it.positionMs <= player.positionMs } else -1
            lines.forEachIndexed { index, line ->
                val active = index == activeIndex
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .background(if (active) MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f) else Color.Transparent)
                            .clickable(onClickLabel = "Escuchar desde ${formatClock(line.positionMs)}") { player.seekTo(line.positionMs) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(formatClock(line.positionMs), fontSize = 13.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.width(54.dp))
                    Text(
                        line.text,
                        fontSize = 16.sp,
                        lineHeight = 22.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
    if (!lecture.recording) {
        if (voiceState is SpeechModelState.Ready) {
            IosButton(onClick = { container.transcribe(lecture.id) }, style = IosButtonStyle.GLASS, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(if (lines.isEmpty()) "  Transcribir el audio" else "  Transcribir de nuevo")
            }
        } else {
            Hint(if (lecture.language == "en") "Descarga la voz en inglés en Ajustes para transcribir." else "Descarga la voz en español en Ajustes para transcribir.")
        }
    }
}

@Composable
private fun MarkersTab(
    markers: List<Marker>,
    player: AudioPlayerState,
    onDelete: (Long) -> Unit,
) {
    if (markers.isEmpty()) {
        Hint("Durante la grabación puedes marcar momentos: ⭐ importante, ❓ no entendí, 📝 entra en examen, 📌 tarea. La IA los explica en tus apuntes.")
        return
    }
    IosGroup {
        markers.forEach { m ->
            IosRow(
                title = "${m.kind.emoji}  ${m.kind.label}",
                subtitle = "Minuto ${formatClock(m.positionMs)} · toca para escuchar",
                trailing = {
                    IconButton(onClick = { onDelete(m.id) }) { Icon(Icons.Filled.Delete, contentDescription = "Quitar marca", tint = iosPalette().secondaryLabel) }
                },
                onClick = { player.seekTo((m.positionMs - 15_000).coerceAtLeast(0)) },
            )
        }
    }
}

/** Las fotos de la pizarra de la clase: se toman al grabar o después, y la IA las lee. */
@Composable
private fun PhotosTab(
    lecture: Lecture,
    photos: List<Photo>,
    player: AudioPlayerState,
) {
    val context = LocalContext.current
    val container = context.container
    val scope = rememberCoroutineScope()
    val busy by container.busy.collectAsState()
    var pending by remember { mutableStateOf<File?>(null) }
    var open by remember { mutableStateOf<Photo?>(null) }
    val camera =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
            val file = pending
            if (ok && file != null) container.addPhoto(lecture.id, player.positionMs, file.absolutePath) else file?.delete()
            pending = null
        }
    val gallery =
        rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri != null) {
                scope.launch(Dispatchers.IO) {
                    val file = container.newPhotoFile()
                    context.contentResolver.openInputStream(uri)?.use { input -> file.outputStream().use { input.copyTo(it) } }
                    container.addPhoto(lecture.id, player.positionMs, file.absolutePath)
                }
            }
        }
    Hint("Las fotos se guardan en el minuto que suena en el reproductor. La IA lee el texto y las fórmulas y las pone en el lugar correcto de los apuntes.")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        IosButton(onClick = {
            val file = container.newPhotoFile()
            pending = file
            camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.files", file))
        }, style = IosButtonStyle.FILLED, modifier = Modifier.weight(1f)) {
            Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("  Tomar foto")
        }
        IosButton(onClick = { gallery.launch("image/*") }, style = IosButtonStyle.GLASS, modifier = Modifier.weight(1f)) {
            Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("  Galería")
        }
    }
    photos.forEach { p ->
        SoftCard(contentPadding = 10.dp, onClick = { open = p }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val thumb = rememberThumbnail(p.path)
                if (thumb != null) {
                    Image(thumb, contentDescription = "Foto del minuto ${formatClock(p.positionMs)}", contentScale = ContentScale.Crop, modifier = Modifier.size(72.dp).clip(RoundedCornerShape(14.dp)))
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text("Minuto ${formatClock(p.positionMs)}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        when {
                            "photo-${p.id}" in busy -> "Leyendo…"
                            p.text.isBlank() -> if (container.apiKeys.hasKey()) "Toca para leerla con IA" else "Se lee con IA cuando agregues tu clave"
                            else -> p.text
                        },
                        fontSize = 13.sp,
                        maxLines = 3,
                        color = iosPalette().secondaryLabel,
                    )
                }
            }
        }
    }
    open?.let { p ->
        GlassSheet(title = "Pizarra · ${formatClock(p.positionMs)}", onDismiss = { open = null }) {
            rememberThumbnail(p.path, 1200)?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))) }
            if (p.text.isNotBlank()) MarkdownText(p.text)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IosButton(onClick = {
                    player.seekTo(p.positionMs)
                    open = null
                }, style = IosButtonStyle.GLASS) { Text("Escuchar ese minuto") }
                IosButton(onClick = { container.readPhoto(p) }, style = IosButtonStyle.TINTED, enabled = "photo-${p.id}" !in busy) { Text(if (p.text.isBlank()) "Leer" else "Releer") }
                IosButton(onClick = {
                    scope.launch { container.deletePhoto(p) }
                    open = null
                }, style = IosButtonStyle.DESTRUCTIVE) { Text("Borrar") }
            }
        }
    }
}

@Composable
fun rememberThumbnail(
    path: String,
    maxSide: Int = 240,
): ImageBitmap? =
    produceState<ImageBitmap?>(null, path, maxSide) {
        value =
            withContext(Dispatchers.IO) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
                BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
            }
    }.value

@Composable
private fun Progress(
    label: String,
    progress: Float,
) {
    SoftCard {
        Text("$label ${(progress * 100).toInt()} %", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = iosPalette().blue)
    }
}
