package com.yachay.app.ui.study

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yachay.app.ai.ConceptNode
import com.yachay.app.ai.parseConceptMap
import com.yachay.app.container
import com.yachay.app.data.NotesStatus
import com.yachay.app.text.Exporter
import com.yachay.app.ui.components.ConfirmDeleteDialog
import com.yachay.app.ui.components.GlassSheet
import com.yachay.app.ui.components.Hint
import com.yachay.app.ui.components.IosButton
import com.yachay.app.ui.components.IosButtonStyle
import com.yachay.app.ui.components.IosCheckmark
import com.yachay.app.ui.components.IosGroup
import com.yachay.app.ui.components.IosRow
import com.yachay.app.ui.components.IosScreen
import com.yachay.app.ui.components.MarkdownText
import com.yachay.app.ui.components.PanelBack
import com.yachay.app.ui.components.SoftCard
import com.yachay.app.ui.components.StateView
import com.yachay.app.ui.components.formatDate
import com.yachay.app.ui.components.iosPalette
import com.yachay.app.ui.components.liquidGlass
import kotlinx.coroutines.launch

/** Elegir qué clases entran en la guía de examen. */
@Composable
fun NewGuideScreen(
    subjectId: Long,
    onBack: () -> Unit,
    onCreated: (Long) -> Unit,
) {
    val container = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val subject by container.db.subjects().observe(subjectId).collectAsState(initial = null)
    val lectures by container.db.lectures().observeBySubject(subjectId).collectAsState(initial = emptyList())
    val usable = lectures.filter { it.notes.isNotBlank() || it.transcript.isNotBlank() }
    var chosen by remember { mutableStateOf<Set<Long>?>(null) }
    val selected = chosen ?: usable.map { it.id }.toSet()
    IosScreen(title = "Guía de examen", back = PanelBack("Atrás", onBack)) {
        Hint("Elige las clases que entran en el examen de ${subject?.name ?: ""}. Se juntan los temas, las fórmulas y lo que el profe dijo que entra, y la IA escribe un panorama y un simulacro.")
        if (usable.isEmpty()) {
            StateView(message = "Esta materia todavía no tiene clases con apuntes o transcripción.", modifier = Modifier.padding(top = 24.dp))
            return@IosScreen
        }
        IosGroup(header = "Clases") {
            usable.forEach { l ->
                IosRow(
                    l.title,
                    formatDate(l.createdAt) + if (l.notes.isBlank()) " · sin apuntes (usa la transcripción)" else "",
                    trailing = { IosCheckmark(l.id in selected) },
                    onClick = { chosen = if (l.id in selected) selected - l.id else selected + l.id },
                )
            }
        }
        IosButton(onClick = {
            scope.launch { onCreated(container.createGuide(subjectId, usable.filter { it.id in selected }.map { it.id })) }
        }, style = IosButtonStyle.FILLED, enabled = selected.isNotEmpty() && container.llm.isReady, modifier = Modifier.fillMaxWidth()) {
            Text("Armar guía con ${selected.size} ${if (selected.size == 1) "clase" else "clases"}")
        }
        if (!container.llm.isReady) Hint("Primero baja la IA en Ajustes → Inteligencia artificial.", iosPalette().red)
    }
}

@Composable
fun GuideScreen(
    guideId: Long,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val container = context.container
    val guide by container.db.guides().observe(guideId).collectAsState(initial = null)
    var deleting by remember { mutableStateOf(false) }
    val g = guide ?: return
    IosScreen(
        title = "Guía",
        back = PanelBack("Atrás", onBack),
        actions = {
            IconButton(onClick = { Exporter.share(context, g.title, formatDate(g.createdAt), g.markdown, "pdf") }, enabled = g.markdown.isNotBlank()) {
                Icon(Icons.Filled.IosShare, contentDescription = "Exportar en PDF")
            }
            IconButton(onClick = { deleting = true }) { Icon(Icons.Filled.Delete, contentDescription = "Borrar guía", tint = iosPalette().red) }
        },
    ) {
        Text(g.title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 4.dp))
        if (g.status == NotesStatus.RUNNING) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Hint("Escribiendo la guía… (puede tardar un par de minutos)")
            }
        }
        if (g.status == NotesStatus.ERROR) Hint(g.error ?: "Falló.", iosPalette().red)
        if (g.status == NotesStatus.INCOMPLETE) Hint("La guía quedó cortada: son muchas clases juntas. Prueba con menos.")
        if (g.markdown.isNotBlank()) SoftCard { MarkdownText(g.markdown) }
    }
    if (deleting) {
        ConfirmDeleteDialog(what = "esta guía", consequence = "Puedes volver a armarla cuando quieras.", onConfirm = {
            deleting = false
            onBack()
            container.scope.launch { container.db.guides().delete(g.id) }
        }, onDismiss = { deleting = false })
    }
}

private val BRANCH_COLORS = listOf(Color(0xFF007AFF), Color(0xFFFF9500), Color(0xFF34C759), Color(0xFFAF52DE), Color(0xFFFF2D55), Color(0xFF30B0C7))

/** El mapa conceptual de una clase: el tema al centro arriba y sus ramas, cada una de un color. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConceptMapScreen(
    lectureId: Long,
    onBack: () -> Unit,
) {
    val container = LocalContext.current.container
    val lecture by container.db.lectures().observe(lectureId).collectAsState(initial = null)
    val busy by container.busy.collectAsState()
    var detail by remember { mutableStateOf<ConceptNode?>(null) }
    val l = lecture ?: return
    val map = remember(l.conceptMap) { runCatching { parseConceptMap(l.conceptMap) }.getOrNull() }
    val working = "map-$lectureId" in busy
    IosScreen(
        title = "Mapa conceptual",
        back = PanelBack("Atrás", onBack),
        actions = if (map != null) {
            { IconButton(onClick = { container.makeConceptMap(lectureId) }, enabled = !working) { Icon(Icons.Filled.Refresh, contentDescription = "Rehacer el mapa") } }
        } else {
            null
        },
    ) {
        when {
            working ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 20.dp)) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Hint("Dibujando el mapa de la clase…")
                }
            map == null -> {
                StateView(
                    title = "Mapa conceptual",
                    icon = Icons.Filled.AccountTree,
                    message = "La IA ordena los temas de la clase en un mapa: el tema central, sus ramas y cómo se conectan.",
                    modifier = Modifier.padding(top = 16.dp),
                )
                IosButton(onClick = { container.makeConceptMap(lectureId) }, style = IosButtonStyle.FILLED, enabled = l.notes.isNotBlank() || l.transcript.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                    Text("Crear el mapa")
                }
            }
            else -> {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        map.title,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.liquidGlass(RoundedCornerShape(26.dp), tint = MaterialTheme.colorScheme.surface).padding(horizontal = 22.dp, vertical = 14.dp),
                    )
                }
                map.children.forEachIndexed { i, branch ->
                    val color = BRANCH_COLORS[i % BRANCH_COLORS.size]
                    Row {
                        // La línea que une la rama con el tema central.
                        Box(Modifier.padding(start = 14.dp, end = 10.dp).width(3.dp).height(20.dp).clip(CircleShape).background(color))
                    }
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(color.copy(alpha = 0.13f)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(branch.title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = color)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            branch.children.forEach { leaf ->
                                Column(
                                    Modifier.clip(RoundedCornerShape(16.dp)).background(iosPalette().groupFill).then(
                                        if (leaf.children.isNotEmpty()) Modifier.clickable { detail = leaf } else Modifier,
                                    ).padding(horizontal = 12.dp, vertical = 8.dp),
                                ) {
                                    Text(leaf.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                                    leaf.children.take(3).forEach { Text("· ${it.title}", fontSize = 12.sp, color = iosPalette().secondaryLabel) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    detail?.let { node ->
        GlassSheet(title = node.title, onDismiss = { detail = null }) {
            node.children.forEach { Text("• ${it.title}", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface) }
        }
    }
}
