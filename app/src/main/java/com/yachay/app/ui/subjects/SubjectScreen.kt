package com.yachay.app.ui.subjects

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicNone
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.yachay.app.container
import com.yachay.app.ui.components.IosButton
import com.yachay.app.ui.components.IosButtonStyle
import com.yachay.app.ui.components.IosGroup
import com.yachay.app.ui.components.IosLargeTopBar
import com.yachay.app.ui.components.PanelBack
import com.yachay.app.ui.components.StateView
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Forum
import androidx.compose.ui.graphics.Color
import com.yachay.app.ui.components.TileRow
import com.yachay.app.ui.components.ToolTile

@Composable
fun SubjectScreen(
    subjectId: Long,
    onBack: () -> Unit,
    onRecord: (Long) -> Unit,
    onOpenLecture: (Long) -> Unit,
    onChat: (Long) -> Unit,
    onNewGuide: (Long) -> Unit,
) {
    val context = LocalContext.current
    val container = context.container
    val subject by container.db.subjects().observe(subjectId).collectAsState(initial = null)
    val lectures by container.db.lectures().observeBySubject(subjectId).collectAsState(initial = null)
    val importer =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                val title = displayName(context, uri) ?: container.defaultTitle()
                container.importAudio(subjectId, uri, title, onOpenLecture)
            }
        }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        IosLargeTopBar(title = subject?.name ?: "", back = PanelBack("Materias", onBack)) {
            IconButton(onClick = { importer.launch(arrayOf("audio/*")) }) {
                Icon(Icons.Filled.FileUpload, contentDescription = "Importar un audio")
            }
            IconButton(onClick = { onRecord(subjectId) }) {
                Icon(Icons.Filled.Mic, contentDescription = "Grabar clase")
            }
        }
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IosButton(onClick = { onRecord(subjectId) }, style = IosButtonStyle.FILLED, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(20.dp))
                Text("  Grabar una clase")
            }
            val list = lectures ?: return@Column
            if (list.any { it.notes.isNotBlank() || it.transcript.isNotBlank() }) {
                TileRow {
                    ToolTile(Icons.Filled.Forum, Color(0xFF30B0C7), "Chat", "Pregúntale a tus clases", Modifier.weight(1f)) { onChat(subjectId) }
                    ToolTile(Icons.AutoMirrored.Filled.MenuBook, Color(0xFFAF52DE), "Guía de examen", "Junta varias clases", Modifier.weight(1f)) { onNewGuide(subjectId) }
                }
            }
            ScheduleSection(subjectId)
            if (list.isEmpty()) {
                StateView(
                    title = "Sin clases todavía",
                    icon = Icons.Filled.MicNone,
                    message = "Graba la próxima clase o importa un audio que ya tengas (de WhatsApp, de la grabadora…).",
                )
                return@Column
            }
            IosGroup(header = "Clases", dividerInset = ROW_TEXT_INSET) {
                list.forEach { lecture -> LectureRow(lecture, null) { onOpenLecture(lecture.id) } }
            }
        }
    }
}

private fun displayName(
    context: android.content.Context,
    uri: Uri,
): String? =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0)?.substringBeforeLast('.') else null
    }
