package com.yachay.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.filled.SystemUpdate
import com.yachay.app.ai.LocalModel
import com.yachay.app.ai.LocalModelState
import com.yachay.app.update.UpdateState
import com.yachay.app.ui.components.IosChevron
import com.yachay.app.ui.components.IosSwitch
import com.yachay.app.ui.components.MarkdownText
import com.yachay.app.ui.profile.ProfileAvatar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yachay.app.container
import com.yachay.app.speech.SpeechModelState
import com.yachay.app.ui.components.DOCK_CLEARANCE_PORTRAIT
import com.yachay.app.ui.components.IosActionRow
import com.yachay.app.ui.components.IosButton
import com.yachay.app.ui.components.IosButtonStyle
import com.yachay.app.ui.components.IosCheckmark
import com.yachay.app.ui.components.IosGroup
import com.yachay.app.ui.components.IosIconBadge
import com.yachay.app.ui.components.IosLargeTopBar
import com.yachay.app.ui.components.IosRow
import com.yachay.app.ui.components.IosTextFieldShape
import com.yachay.app.ui.components.IosValue
import com.yachay.app.ui.components.iosPalette
import com.yachay.app.ui.components.iosTextFieldColors
import com.yachay.app.ui.subjects.ROW_TEXT_INSET
import com.yachay.app.ui.theme.AppFontScale
import com.yachay.app.ui.theme.AppThemeMode
import com.yachay.app.ui.theme.AppThemePreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(onOpenProfile: () -> Unit) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        IosLargeTopBar(title = "Ajustes")
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = DOCK_CLEARANCE_PORTRAIT + 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ProfileCard(onOpenProfile)
            AiSection()
            SpeechSection()
            AppearanceSection()
            UpdatesSection()
            AboutSection()
        }
    }
}

private const val SAMPLE =
    "[00:10] Bueno chicos hoy vamos a ver la ley de Ohm. La ley de Ohm dice que el voltaje es igual a la corriente por la resistencia, V igual I por R.\n" +
        "[01:05] Por ejemplo si tengo una resistencia de 10 ohmios y pasa una corriente de 2 amperios, el voltaje es 20 voltios.\n" +
        "[02:30] Ojo que esto entra en el examen del viernes. También la potencia, P igual V por I.\n" +
        "[03:40] Para la próxima clase traigan su multímetro."

@Composable
private fun ProfileCard(onOpenProfile: () -> Unit) {
    val container = LocalContext.current.container
    val profile by container.profiles.profile.collectAsState()
    IosGroup {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onOpenProfile).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProfileAvatar(profile, 60.dp)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(profile.name.ifBlank { "Tu nombre" }, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    listOf(profile.career, profile.university, profile.cycle).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Toca para completar tu perfil" },
                    fontSize = 14.sp,
                    color = iosPalette().secondaryLabel,
                )
            }
            IosChevron()
        }
    }
}

@Composable
private fun AiSection() {
    val container = LocalContext.current.container
    val llm = container.llm
    val state by llm.state.collectAsState()
    val scope = rememberCoroutineScope()
    var output by remember { mutableStateOf("") }
    var stats by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var model by remember { mutableStateOf(llm.model) }
    IosGroup(
        header = "Inteligencia artificial",
        footer =
            "La IA corre dentro de tu teléfono: no necesita clave, ni internet, ni pagar nada, y tus clases no salen del equipo. " +
                "Se baja una sola vez. «Mejor calidad» escribe apuntes bastante mejores pero pide un teléfono con 6 GB de RAM o más.",
        dividerInset = ROW_TEXT_INSET,
    ) {
        LocalModel.entries.forEach { m ->
            IosRow(
                title = m.label + (if (m == llm.recommended) " · recomendada" else "") + if (llm.isDownloaded(m)) " · descargado" else "",
                subtitle = m.detail,
                leading = { IosIconBadge(Icons.Filled.AutoAwesome, if (m == LocalModel.LIGERO) Color(0xFFAF52DE) else Color(0xFFFF9500)) },
                trailing = { IosCheckmark(model == m) },
                onClick = {
                    if (state is LocalModelState.Downloading) return@IosRow
                    model = m
                    scope.launch { llm.select(m) }
                },
            )
        }
        Text(
            when (val s = state) {
                LocalModelState.Ready -> "✓ Lista · funciona sin internet"
                LocalModelState.Missing -> "Falta descargar «${model.label}»"
                is LocalModelState.Downloading -> "Descargando… ${s.mb} de ${s.totalMb} MB"
                is LocalModelState.Failed -> "Falló la descarga: ${s.message}"
            },
            fontSize = 14.sp,
            color = if (state is LocalModelState.Failed) iosPalette().red else iosPalette().secondaryLabel,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        when (val s = state) {
            is LocalModelState.Downloading ->
                LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth().padding(16.dp), color = iosPalette().blue)
            LocalModelState.Ready -> {
                IosActionRow(title = if (testing) "Probando…" else "Probar la velocidad", enabled = !testing, onClick = {
                    testing = true
                    output = ""
                    stats = ""
                    scope.launch {
                        val t0 = System.currentTimeMillis()
                        var first = 0L
                        try {
                            val text =
                                llm.generate(
                                    "Eres un asistente que escribe apuntes de clase en español, en Markdown, breves y ordenados.",
                                    "Haz los apuntes de esta clase de Física con un ### por tema, las fórmulas y lo que entra en el examen.\n\n$SAMPLE",
                                    maxOutput = 90,
                                ) {
                                    val now = System.currentTimeMillis()
                                    if (first == 0L) first = now
                                    output = it
                                    // Velocidad en vivo, para ver si el teléfono anda bien sin esperar al final.
                                    val s = (now - first) / 1000.0
                                    if (s > 1) stats = "Escribiendo… ~${"%.1f".format(it.length / 3.5 / s)} palabras/s"
                                }
                            val t1 = System.currentTimeMillis()
                            val secs = (t1 - (if (first == 0L) t0 else first)) / 1000.0
                            stats = "Empezó en ${"%.1f".format((first - t0) / 1000.0)} s · terminó en ${"%.1f".format((t1 - t0) / 1000.0)} s · ~${"%.0f".format(text.length / 3.5 / secs.coerceAtLeast(0.1))} palabras/s"
                        } catch (e: Throwable) {
                            output = "Error: ${e.message ?: e.javaClass.simpleName}"
                        } finally {
                            testing = false
                        }
                    }
                })
                IosActionRow(title = "Crear una clase de ejemplo", onClick = { container.createSampleLecture() })
                IosActionRow(title = "Borrar «${model.label}» (libera espacio)", destructive = true, onClick = { scope.launch { llm.delete(model) } })
            }
            else -> IosActionRow(title = "Descargar «${model.label}»", onClick = { container.scope.launch { llm.download() } })
        }
        if (stats.isNotEmpty()) Text(stats, fontSize = 13.sp, color = iosPalette().secondaryLabel, modifier = Modifier.padding(horizontal = 16.dp))
        if (output.isNotEmpty()) Column(Modifier.padding(16.dp)) { MarkdownText(output) }
    }
}

@Composable
private fun UpdatesSection() {
    val container = LocalContext.current.container
    val updater = container.updater
    val state by updater.state.collectAsState()
    var auto by remember { mutableStateOf(updater.autoUpdate) }
    IosGroup(
        header = "Actualizaciones",
        footer = "Yachay revisa al abrirse si hay una versión nueva y, con wifi, la baja sola. Sólo tienes que tocar «Instalar» (Android lo pide por seguridad). Tus clases y apuntes se conservan.",
        dividerInset = ROW_TEXT_INSET,
    ) {
        IosRow(
            title = "Actualizar automáticamente",
            leading = { IosIconBadge(Icons.Filled.SystemUpdate, Color(0xFF34C759)) },
            trailing = { IosSwitch(checked = auto, onCheckedChange = { auto = it; updater.autoUpdate = it }) },
        )
        IosRow(
            title = "Versión instalada",
            subtitle =
                when (val s = state) {
                    UpdateState.Checking -> "Buscando…"
                    UpdateState.UpToDate -> "Tienes la última versión"
                    is UpdateState.Available -> "Hay una versión nueva: ${s.release.version}"
                    is UpdateState.Downloading -> "Bajando la ${s.release.version}… ${(s.progress * 100).toInt()} %"
                    is UpdateState.Ready -> "La ${s.release.version} está lista para instalar"
                    is UpdateState.Failed -> s.message
                    UpdateState.Idle -> null
                },
            trailing = { IosValue(updater.currentVersion) },
        )
        when (val s = state) {
            is UpdateState.Available -> IosActionRow(title = "Bajar la versión ${s.release.version}", onClick = { container.scope.launch { updater.download(s.release) } })
            is UpdateState.Downloading -> LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth().padding(16.dp), color = iosPalette().blue)
            is UpdateState.Ready -> IosActionRow(title = "Instalar la versión ${s.release.version}", onClick = { updater.install(s.apk) })
            UpdateState.Checking -> {}
            else -> IosActionRow(title = "Buscar actualizaciones", onClick = { container.scope.launch { updater.check() } })
        }
        val notes = (state as? UpdateState.Available)?.release?.notes ?: (state as? UpdateState.Ready)?.release?.notes
        if (!notes.isNullOrBlank()) Text("Novedades: $notes", fontSize = 13.sp, color = iosPalette().secondaryLabel, modifier = Modifier.padding(16.dp))
    }
}

@Composable
private fun SpeechSection() {
    val container = LocalContext.current.container
    IosGroup(
        header = "Transcripción sin internet",
        footer = "El reconocimiento de voz corre en el teléfono: el audio de tus clases no sale del equipo. Las clases en inglés se transcriben en inglés y los apuntes salen en español.",
        dividerInset = ROW_TEXT_INSET,
    ) {
        VoiceRows(container.speech, "Voz en español", Color(0xFF30B0C7))
        VoiceRows(container.speechEn, "Voz en inglés", Color(0xFF5856D6))
    }
}

@Composable
private fun VoiceRows(
    manager: com.yachay.app.speech.SpeechModelManager,
    title: String,
    color: Color,
) {
    val container = LocalContext.current.container
    val state by manager.state.collectAsState()
    IosRow(
        title = title,
        subtitle =
            when (val s = state) {
                SpeechModelState.Ready -> "Descargada · lista sin internet"
                SpeechModelState.Missing -> "No descargada (40 MB)"
                is SpeechModelState.Downloading -> "Descargando… ${(s.progress * 100).toInt()} %"
                is SpeechModelState.Failed -> "Falló la descarga: ${s.message}"
            },
        leading = { IosIconBadge(Icons.Filled.RecordVoiceOver, color) },
    )
    when (val s = state) {
        is SpeechModelState.Downloading ->
            LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth().padding(16.dp), color = iosPalette().blue)
        SpeechModelState.Ready -> IosActionRow(title = "Borrar ${title.lowercase()}", destructive = true, onClick = { manager.delete() })
        else -> IosActionRow(title = "Descargar ${title.lowercase()} (40 MB)", onClick = { container.scope.launch { manager.download() } })
    }
}

@Composable
private fun AppearanceSection() {
    val context = LocalContext.current
    IosGroup(header = "Apariencia") {
        AppThemeMode.entries.forEach { mode ->
            IosRow(
                title = mode.displayName,
                subtitle = mode.description,
                trailing = { IosCheckmark(AppThemePreferences.currentTheme == mode) },
                onClick = { AppThemePreferences.setTheme(context, mode) },
            )
        }
    }
    IosGroup(header = "Tamaño de letra") {
        AppFontScale.entries.forEach { scale ->
            IosRow(
                title = scale.displayName,
                trailing = { IosCheckmark(AppThemePreferences.currentFontScale == scale) },
                onClick = { AppThemePreferences.setFontScale(context, scale) },
            )
        }
    }
}

@Composable
private fun AboutSection() {
    IosGroup(header = "Acerca de", dividerInset = ROW_TEXT_INSET) {
        IosRow(
            title = "Yachay",
            subtitle = "“Aprender” en quechua. Graba tus clases y te arma los apuntes.",
            leading = { IosIconBadge(Icons.Filled.Info, Color(0xFF8E8E93)) },
            trailing = { IosValue(LocalContext.current.container.updater.currentVersion) },
        )
    }
}
