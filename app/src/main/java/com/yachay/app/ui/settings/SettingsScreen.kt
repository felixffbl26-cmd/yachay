package com.yachay.app.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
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
fun SettingsScreen() {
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
            ApiKeySection()
            SpeechSection()
            AppearanceSection()
            AboutSection()
        }
    }
}

@Composable
private fun ApiKeySection() {
    val context = LocalContext.current
    val container = context.container
    val scope = rememberCoroutineScope()
    var hint by remember { mutableStateOf(container.apiKeys.hint()) }
    var input by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var busy by remember { mutableStateOf(false) }

    IosGroup(
        header = "Apuntes con IA",
        footer =
            "Apuntes y guías: Claude Opus 5.5 (el más capaz). Tarjetas, cuestionarios, fotos, chat y " +
                "pendientes: Claude Haiku 5.5 (unas 40 veces más barato y rápido). La clave se guarda " +
                "cifrada en este teléfono. Se paga por uso en tu cuenta de Anthropic: una clase de una " +
                "hora cuesta centavos.",
        dividerInset = ROW_TEXT_INSET,
    ) {
        IosRow(
            title = "Clave de Claude",
            subtitle = hint?.let { "Guardada · termina en …$it" } ?: "Sin clave",
            leading = { IosIconBadge(Icons.Filled.AutoAwesome, Color(0xFFAF52DE)) },
        )
        Column(Modifier.padding(16.dp)) {
            TextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("sk-ant-…") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = IosTextFieldShape,
                colors = iosTextFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
            message?.let { (text, ok) ->
                Text(text, fontSize = 13.sp, color = if (ok) iosPalette().green else iosPalette().red, modifier = Modifier.padding(top = 6.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                IosButton(
                    onClick = {
                        busy = true
                        message = null
                        scope.launch {
                            val error = withContext(Dispatchers.IO) { container.notes.testKey(input.trim()) }
                            busy = false
                            if (error == null) {
                                container.apiKeys.set(input.trim())
                                hint = container.apiKeys.hint()
                                input = ""
                                message = "Clave verificada y guardada." to true
                            } else {
                                message = error to false
                            }
                        }
                    },
                    style = IosButtonStyle.FILLED,
                    enabled = input.isNotBlank() && !busy,
                ) { Text(if (busy) "Verificando…" else "Verificar y guardar") }
                if (hint != null) {
                    IosButton(onClick = {
                        container.apiKeys.clear()
                        hint = null
                        message = null
                    }, style = IosButtonStyle.DESTRUCTIVE) { Text("Quitar") }
                }
            }
        }
        IosActionRow(title = "Conseguir una clave (console.anthropic.com)", onClick = {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://console.anthropic.com/settings/keys")))
        })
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
            trailing = { IosValue("2.0.0") },
        )
    }
}
