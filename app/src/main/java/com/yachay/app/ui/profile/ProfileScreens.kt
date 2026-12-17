package com.yachay.app.ui.profile

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yachay.app.container
import com.yachay.app.profile.AVATAR_COLORS
import com.yachay.app.profile.NotesDetail
import com.yachay.app.profile.UserProfile
import com.yachay.app.ui.components.Hint
import com.yachay.app.ui.components.IosButton
import com.yachay.app.ui.components.IosButtonStyle
import com.yachay.app.ui.components.IosCheckmark
import com.yachay.app.ui.components.IosGroup
import com.yachay.app.ui.components.IosRow
import com.yachay.app.ui.components.IosScreen
import com.yachay.app.ui.components.IosTextFieldShape
import com.yachay.app.ui.components.PanelBack
import com.yachay.app.ui.components.iosPalette
import com.yachay.app.ui.components.iosTextFieldColors
import com.yachay.app.ui.components.liquidGlass

/** La foto del perfil, o sus iniciales sobre su color. */
@Composable
fun ProfileAvatar(
    profile: UserProfile,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val bitmap =
        remember(profile.photoPath) {
            profile.photoPath?.let { path ->
                runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
            }
        }
    Box(
        modifier.size(size).clip(CircleShape).background(Color(profile.avatarColor)).border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(bitmap, contentDescription = "Foto de perfil", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(profile.initials, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.38f).sp)
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    placeholder: String,
    onChange: (String) -> Unit,
    singleLine: Boolean = true,
) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text(label, fontSize = 13.sp, color = iosPalette().secondaryLabel, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
        TextField(
            value = value,
            onValueChange = onChange,
            placeholder = { Text(placeholder) },
            singleLine = singleLine,
            maxLines = if (singleLine) 1 else 3,
            shape = IosTextFieldShape,
            colors = iosTextFieldColors(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Lo que se puede cambiar del perfil: foto, color, datos y cómo quiere sus apuntes. */
@Composable
private fun ProfileForm(
    draft: UserProfile,
    onChange: (UserProfile) -> Unit,
    showAiPrefs: Boolean = true,
) {
    val container = LocalContext.current.container
    val pickPhoto =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null && container.profiles.setPhoto(uri)) onChange(draft.copy(photoPath = container.profiles.current.photoPath))
        }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.BottomEnd) {
            ProfileAvatar(draft, 104.dp, Modifier.clickable { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
            Box(Modifier.size(34.dp).clip(CircleShape).background(iosPalette().blue).border(2.dp, MaterialTheme.colorScheme.background, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.PhotoCamera, contentDescription = "Cambiar foto", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        // Colores del avatar (se ven cuando no hay foto).
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AVATAR_COLORS.forEach { c ->
                Box(
                    Modifier.size(28.dp).clip(CircleShape).background(Color(c))
                        .then(if (draft.avatarColor == c) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), CircleShape) else Modifier)
                        .clickable { onChange(draft.copy(avatarColor = c)) },
                )
            }
        }
        if (draft.photoPath != null) {
            Text("Quitar foto", color = iosPalette().red, fontSize = 15.sp, modifier = Modifier.padding(top = 10.dp).clickable {
                container.profiles.removePhoto()
                onChange(draft.copy(photoPath = null))
            })
        }
    }
    IosGroup(header = "Tus datos") {
        Field("Nombre", draft.name, "Ej.: María", { onChange(draft.copy(name = it)) })
        Field("Carrera", draft.career, "Ej.: Ingeniería de Minas", { onChange(draft.copy(career = it)) })
        Field("Universidad", draft.university, "Ej.: UNSAAC", { onChange(draft.copy(university = it)) })
        Field("Ciclo", draft.cycle, "Ej.: 7.º ciclo", { onChange(draft.copy(cycle = it)) })
        Spacer(Modifier.height(8.dp))
    }
    if (showAiPrefs) {
        IosGroup(header = "Cómo quieres tus apuntes", footer = "La IA usa tu carrera para poner ejemplos que te sirvan.") {
            NotesDetail.entries.forEach { d ->
                IosRow(d.label, d.description, trailing = { IosCheckmark(draft.detail == d) }, onClick = { onChange(draft.copy(detail = d)) })
            }
            Field("Pídele algo a la IA (opcional)", draft.aiNote, "Ej.: explícame con ejemplos de minería", { onChange(draft.copy(aiNote = it)) }, singleLine = false)
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun ProfileScreen(onBack: () -> Unit) {
    val container = LocalContext.current.container
    val saved by container.profiles.profile.collectAsState()
    var draft by remember { mutableStateOf(saved) }
    IosScreen(title = "Mi perfil", back = PanelBack("Ajustes", onBack)) {
        ProfileForm(draft, onChange = { draft = it })
        IosButton(
            onClick = {
                container.profiles.save(draft.copy(onboarded = true))
                container.notify("Perfil guardado")
                onBack()
            },
            style = IosButtonStyle.FILLED,
            enabled = draft.name.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Guardar") }
        Hint("Tu perfil se guarda sólo en este teléfono.")
    }
}

/**
 * La primera vez que se abre Yachay: el nombre y la carrera, y empieza a bajar solo lo que la app
 * necesita (la voz y la IA). Después de esto la app queda lista para usar.
 */
@Composable
fun WelcomeScreen() {
    val container = LocalContext.current.container
    var draft by remember { mutableStateOf(container.profiles.current) }
    var step by rememberSaveable { mutableStateOf(0) }
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        if (step == 0) {
            Text("👋", fontSize = 56.sp)
            Text("Bienvenido a Yachay", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
            Text(
                "Graba tus clases y Yachay te arma los apuntes, tarjetas de repaso, cuestionarios y mapas. Todo funciona dentro de tu teléfono: sin cuentas, sin claves y gratis.",
                fontSize = 17.sp,
                color = iosPalette().secondaryLabel,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 520.dp),
            )
            Column(
                Modifier.widthIn(max = 520.dp).fillMaxWidth().liquidGlass(androidx.compose.foundation.shape.RoundedCornerShape(26.dp)).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Benefit("🎙️", "Transcribe sin internet", "El audio de tus clases nunca sale del teléfono.")
                Benefit("✨", "IA en tu teléfono", "Apuntes, resúmenes y preguntas sin pagar nada.")
                Benefit("🔄", "Se actualiza sola", "Cuando haya una versión nueva, te avisa.")
            }
            IosButton(onClick = { step = 1 }, style = IosButtonStyle.FILLED, modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()) { Text("Empezar") }
        } else {
            Text("Tu perfil", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Column(Modifier.widthIn(max = 620.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ProfileForm(draft, onChange = { draft = it }, showAiPrefs = false)
                Hint(
                    "Al continuar se bajan, una sola vez, la voz en español (40 MB) y la IA (unos 340 MB). Mejor con wifi. " +
                        "Puedes usar la app mientras se bajan.",
                )
                IosButton(
                    onClick = {
                        container.profiles.save(draft.copy(onboarded = true))
                        container.setupDownloads()
                    },
                    style = IosButtonStyle.FILLED,
                    enabled = draft.name.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Listo, empezar a usar Yachay") }
            }
        }
    }
}

@Composable
private fun Benefit(
    emoji: String,
    title: String,
    detail: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(emoji, fontSize = 26.sp, modifier = Modifier.padding(end = 12.dp))
        Column {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text(detail, fontSize = 14.sp, color = iosPalette().secondaryLabel)
        }
    }
}
