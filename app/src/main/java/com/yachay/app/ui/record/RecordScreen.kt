package com.yachay.app.ui.record

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.yachay.app.ui.components.IosSegmented
import com.yachay.app.ui.components.liquidGlass
import com.yachay.app.container
import com.yachay.app.data.MarkerKind
import com.yachay.app.recording.RecordingController
import com.yachay.app.recording.RecordingState
import com.yachay.app.speech.formatClock
import com.yachay.app.ui.components.DOCK_CLEARANCE_PORTRAIT
import com.yachay.app.ui.components.IosCheckmark
import com.yachay.app.ui.components.IosGroup
import com.yachay.app.ui.components.IosLargeTopBar
import com.yachay.app.ui.components.IosRow
import com.yachay.app.ui.components.IosTextFieldShape
import com.yachay.app.ui.components.SoftCard
import com.yachay.app.ui.components.iosPalette
import com.yachay.app.ui.components.iosTextFieldColors
import kotlinx.coroutines.launch

@Composable
fun RecordScreen(
    preselectedSubject: Long?,
    onOpenSettings: () -> Unit,
    /** Viene del aviso del horario: empezar a grabar apenas se pueda. */
    autoStart: Boolean = false,
) {
    val state by RecordingController.state.collectAsState()
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        IosLargeTopBar(title = if (state.lectureId != null) "Grabando" else "Grabar clase")
        if (state.lectureId != null) {
            Recording(state)
        } else {
            Setup(preselectedSubject, onOpenSettings, autoStart)
        }
    }
}

/** Antes de grabar: de qué materia es y cómo se llama. */
@Composable
private fun ColumnScope.Setup(
    preselectedSubject: Long?,
    onOpenSettings: () -> Unit,
    autoStart: Boolean,
) {
    val context = LocalContext.current
    val container = context.container
    val scope = rememberCoroutineScope()
    val subjects by container.db.subjects().observeAll().collectAsState(initial = emptyList())
    var selected by remember { mutableStateOf(preselectedSubject) }
    var title by remember { mutableStateOf(container.defaultTitle()) }
    var newSubject by remember { mutableStateOf("") }
    var denied by remember { mutableStateOf(false) }
    var language by remember { mutableStateOf("es") }
    LaunchedEffect(subjects) { if (selected == null) selected = subjects.firstOrNull()?.id }

    val start: () -> Unit = {
        scope.launch {
            val id = selected ?: container.ensureSubject(newSubject.ifBlank { "General" })
            RecordingController.start(context, id, title.ifBlank { container.defaultTitle() }, language)
        }
    }
    // Desde el aviso del horario: si ya hay permiso de micrófono, se graba sin otro toque.
    var autoDone by remember { mutableStateOf(false) }
    LaunchedEffect(autoStart, preselectedSubject) {
        if (autoStart && !autoDone && preselectedSubject != null &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        ) {
            autoDone = true
            selected = preselectedSubject
            start()
        }
    }
    val permissions =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            if (result[Manifest.permission.RECORD_AUDIO] == true) start() else denied = true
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
        if (subjects.isEmpty()) {
            IosGroup(header = "Materia", footer = "Se crea al empezar a grabar.") {
                TextField(
                    value = newSubject,
                    onValueChange = { newSubject = it },
                    placeholder = { Text("Ej.: Cálculo II") },
                    singleLine = true,
                    shape = IosTextFieldShape,
                    colors = iosTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            IosGroup(header = "Materia") {
                subjects.forEach { s ->
                    IosRow(title = s.name, trailing = { IosCheckmark(selected == s.id) }, onClick = { selected = s.id })
                }
            }
        }
        IosGroup(header = "Nombre de la clase") {
            TextField(
                value = title,
                onValueChange = { title = it },
                singleLine = true,
                shape = IosTextFieldShape,
                colors = iosTextFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        IosGroup(header = "Idioma de la clase") {
            Column(Modifier.padding(10.dp)) {
                IosSegmented(listOf("Español", "Inglés"), if (language == "en") 1 else 0, { language = if (it == 1) "en" else "es" })
            }
        }
        val voiceReady = container.speechFor(language).isReady
        Text(
            when {
                voiceReady && language == "en" -> "Se transcribe en inglés sin internet y los apuntes salen en español."
                voiceReady -> "Se transcribe en vivo, sin internet. Deja el celular cerca del profesor: puedes apagar la pantalla."
                language == "en" -> "Aún no descargaste la voz en inglés: se grabará el audio y lo transcribes después."
                else -> "Aún no descargaste la voz en español: se grabará el audio y lo transcribes después."
            },
            fontSize = 13.sp,
            color = iosPalette().secondaryLabel,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        if (!voiceReady) {
            Text(
                "Descargar ahora en Ajustes",
                fontSize = 15.sp,
                color = iosPalette().blue,
                modifier = Modifier.padding(horizontal = 16.dp).clickable(onClick = onOpenSettings),
            )
        }
        if (denied) {
            Text(
                "Sin permiso de micrófono no se puede grabar. Actívalo en los ajustes del teléfono.",
                fontSize = 13.sp,
                color = iosPalette().red,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        BigButton(text = "Empezar a grabar", icon = Icons.Filled.Mic, color = Color(0xFFFF453A)) {
            val needed =
                buildList {
                    add(Manifest.permission.RECORD_AUDIO)
                    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                }
            val missing = needed.filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
            if (missing.isEmpty()) start() else permissions.launch(missing.toTypedArray())
        }
    }
}

/** Durante la clase: el tiempo grande, lo que se escucha y las marcas a un toque. */
@Composable
private fun Recording(state: RecordingState) {
    val context = LocalContext.current
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .padding(bottom = DOCK_CLEARANCE_PORTRAIT + 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            RecIndicator(paused = state.paused)
            Spacer(Modifier.height(4.dp))
            Text(
                formatClock(state.elapsedMs),
                fontSize = 56.sp,
                fontWeight = FontWeight.Bold,
                // Cifras de ancho fijo: el reloj no "baila" al cambiar los dígitos.
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                color = if (state.paused) iosPalette().secondaryLabel else MaterialTheme.colorScheme.onBackground,
            )
            Text("${state.subjectName} · ${state.title}", fontSize = 14.sp, color = iosPalette().secondaryLabel, maxLines = 1)
            Spacer(Modifier.height(8.dp))
            LevelMeter(if (state.paused) 0f else state.level)
        }
        LiveText(state, Modifier.weight(1f))
        MarkerPad { kind -> RecordingController.addMarker(context, kind) }
        PhotoButton(state.photoCount)
        if (state.markerCount > 0) {
            Text(
                "${state.markerCount} ${if (state.markerCount == 1) "marca" else "marcas"} en esta clase",
                fontSize = 12.sp,
                color = iosPalette().secondaryLabel,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigButton(
                text = if (state.paused) "Seguir" else "Pausa",
                icon = if (state.paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                color = iosPalette().fill,
                textColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                onClick = { RecordingController.togglePause() },
            )
            BigButton(
                text = if (state.stopping) "Guardando…" else "Terminar",
                icon = Icons.Filled.Stop,
                color = Color(0xFFFF453A),
                modifier = Modifier.weight(1f),
                enabled = !state.stopping,
                onClick = { RecordingController.stop() },
            )
        }
    }
}

/** Punto rojo que late mientras se graba; fijo y gris en pausa. */
@Composable
private fun RecIndicator(paused: Boolean) {
    val pulse = rememberInfiniteTransition(label = "rec")
    val beat by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "latido",
    )
    val dot = if (paused) iosPalette().secondaryLabel else Color(0xFFFF453A)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(dot.copy(alpha = if (paused) 1f else beat), CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(
            if (paused) "EN PAUSA" else "GRABANDO",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp,
            color = iosPalette().secondaryLabel,
        )
    }
}

@Composable
private fun LevelMeter(level: Float) {
    val animated by animateFloatAsState(level, label = "nivel")
    val bars = 24
    Row(Modifier.height(28.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(bars) { i ->
            val center = 1f - kotlin.math.abs(i - bars / 2f) / (bars / 2f)
            val h = (0.15f + animated * (0.4f + 0.6f * center)).coerceAtMost(1f)
            Box(
                Modifier
                    .width(4.dp)
                    .fillMaxHeight(h)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f + 0.6f * animated)),
            )
        }
    }
}

@Composable
private fun LiveText(
    state: RecordingState,
    modifier: Modifier = Modifier,
) {
    SoftCard(modifier = modifier.fillMaxWidth()) {
        Text(
            if (state.liveTranscription) "TRANSCRIPCIÓN EN VIVO" else "SÓLO AUDIO",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = iosPalette().secondaryLabel,
        )
        Spacer(Modifier.height(6.dp))
        Column(Modifier.verticalScroll(rememberScrollState(), reverseScrolling = true)) {
            when {
                !state.liveTranscription ->
                    Text(
                        "Se está grabando el audio. La transcripción se hace al terminar.",
                        fontSize = 15.sp,
                        color = iosPalette().secondaryLabel,
                    )
                state.recentText.isBlank() && state.partial.isBlank() ->
                    Text("Escuchando…", fontSize = 15.sp, color = iosPalette().secondaryLabel)
                else -> {
                    Text(
                        state.recentText.lines().joinToString("\n") { it.substringAfter("] ") },
                        fontSize = 16.sp,
                        lineHeight = 22.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (state.partial.isNotBlank()) Text(state.partial, fontSize = 16.sp, lineHeight = 22.sp, color = iosPalette().secondaryLabel)
                }
            }
        }
    }
}

/** Foto de la pizarra o la diapositiva: queda en el minuto actual y la IA la lee. */
@Composable
private fun PhotoButton(count: Int) {
    val context = LocalContext.current
    val container = context.container
    var pending by remember { mutableStateOf<java.io.File?>(null) }
    val camera =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
            val file = pending
            if (ok && file != null) RecordingController.addPhoto(context, file.absolutePath) else file?.delete()
            pending = null
        }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .liquidGlass(RoundedCornerShape(50))
                .clickable {
                    val file = container.newPhotoFile()
                    pending = file
                    camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.files", file))
                },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            if (count == 0) "Foto de la pizarra" else "Foto de la pizarra · $count",
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** Las cuatro marcas, grandes para tocarlas sin mirar mucho. */
@Composable
private fun MarkerPad(onMark: (MarkerKind) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MarkerKind.entries.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { kind -> MarkerButton(kind, Modifier.weight(1f)) { onMark(kind) } }
            }
        }
    }
}

@Composable
private fun MarkerButton(
    kind: MarkerKind,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    var flash by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val alpha by animateFloatAsState(if (flash) 0.45f else 0.15f, label = "marca")
    LaunchedEffect(flash) {
        if (flash) {
            kotlinx.coroutines.delay(350)
            flash = false
        }
    }
    Row(
        modifier =
            modifier
                .heightIn(min = 52.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.secondary.copy(alpha = alpha))
                .clickable(role = Role.Button, onClickLabel = "Marcar: ${kind.label}") {
                    flash = true
                    // Se siente el toque sin mirar la pantalla.
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClick()
                }.padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(kind.emoji, fontSize = 20.sp)
        Spacer(Modifier.width(8.dp))
        Text(kind.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** El botón de pulgar de UKHU: 64 dp de alto, en cápsula. */
@Composable
fun BigButton(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    modifier: Modifier = Modifier.fillMaxWidth(),
    textColor: Color = Color.White,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            modifier
                .height(64.dp)
                .then(if (color.alpha < 1f) Modifier.liquidGlass(RoundedCornerShape(32.dp)) else Modifier.liquidGlass(RoundedCornerShape(32.dp), tint = color))
                .clickable(enabled = enabled, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!enabled) {
            CircularProgressIndicator(Modifier.size(20.dp), color = textColor, strokeWidth = 2.dp)
        } else {
            Box(Modifier.size(30.dp).background(textColor.copy(alpha = 0.2f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = textColor, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(text, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = textColor)
    }
}
