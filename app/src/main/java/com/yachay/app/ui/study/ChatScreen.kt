package com.yachay.app.ui.study

import androidx.compose.foundation.background
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import com.yachay.app.ai.ChatSource
import com.yachay.app.ai.Claude
import com.yachay.app.container
import com.yachay.app.ui.components.Hint
import com.yachay.app.ui.components.IosLargeTopBar
import com.yachay.app.ui.components.IosTextFieldShape
import com.yachay.app.ui.components.MarkdownText
import com.yachay.app.ui.components.PanelBack
import com.yachay.app.ui.components.iosPalette
import com.yachay.app.ui.components.iosTextFieldColors
import com.yachay.app.ui.components.liquidGlass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private class ChatTurn(val question: String) {
    var answer by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
    var cited by mutableStateOf<List<ChatSource>>(emptyList())
}

/**
 * Chat con las clases de una materia: "¿qué dijo el profe de derivadas parciales?" y responde con
 * lo que se dijo, citando la clase y el minuto.
 */
@Composable
fun ChatScreen(
    subjectId: Long,
    onBack: () -> Unit,
    onOpenLecture: (Long) -> Unit,
) {
    val container = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val subject by container.db.subjects().observe(subjectId).collectAsState(initial = null)
    val turns = remember { mutableStateListOf<ChatTurn>() }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    // Las clases de contexto se eligen con la primera pregunta y no cambian en la conversación:
    // así el contexto queda en caché y cada pregunta siguiente cuesta una fracción.
    var sources by remember { mutableStateOf<List<ChatSource>?>(null) }
    val list = rememberLazyListState()
    LaunchedEffect(turns.size) { if (turns.isNotEmpty()) list.animateScrollToItem(turns.size) }

    fun send() {
        val q = input.trim()
        if (q.isEmpty() || busy) return
        input = ""
        busy = true
        val turn = ChatTurn(q)
        val history = turns.filter { it.error == null && it.answer.isNotBlank() }.map { it.question to it.answer }
        turns += turn
        scope.launch(Dispatchers.IO) {
            try {
                val ctx = sources ?: container.chatSources(subjectId, q).also { sources = it }
                if (ctx.isEmpty()) {
                    turn.error = "Esta materia todavía no tiene clases transcritas."
                } else {
                    container.study.chat(subject?.name ?: "", ctx, history, q) { turn.answer = it }
                    turn.cited = ctx.filter { s -> turn.answer.contains(s.title) }
                }
            } catch (e: Exception) {
                turn.error = Claude.describe(e)
            } finally {
                busy = false
            }
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        IosLargeTopBar(title = "Chat", back = PanelBack("Atrás", onBack))
        LazyColumn(
            state = list,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Hint("Pregunta sobre las clases de ${subject?.name ?: "esta materia"}. Responde con lo que se dijo en clase y te dice en qué clase y minuto. Ej.: «¿Qué dijo el profe sobre el error de cierre?»")
            }
            items(turns) { t ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        Text(
                            t.question,
                            fontSize = 16.sp,
                            color = Color.White,
                            modifier = Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(22.dp)).background(iosPalette().blue).padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                    Column(Modifier.widthIn(max = 340.dp).clip(RoundedCornerShape(22.dp)).background(iosPalette().groupFill).padding(14.dp)) {
                        when {
                            t.error != null -> Text(t.error!!, color = iosPalette().red, fontSize = 15.sp)
                            t.answer.isBlank() -> Text("Buscando en tus clases…", color = iosPalette().secondaryLabel, fontSize = 15.sp)
                            else -> MarkdownText(t.answer)
                        }
                    }
                    if (t.cited.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            t.cited.take(3).forEach { s ->
                                Text(
                                    "📖 ${s.title}",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    modifier = Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)).clickable { onOpenLecture(s.lectureId) }.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp).liquidGlass(RoundedCornerShape(30.dp)).padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Pregunta sobre tus clases…") },
                shape = IosTextFieldShape,
                colors = iosTextFieldColors(),
                maxLines = 4,
                modifier = Modifier.weight(1f),
            )
            val sendColor by animateColorAsState(if (input.isBlank() || busy) iosPalette().fill else iosPalette().blue, label = "enviar")
            Box(
                Modifier.padding(start = 6.dp).size(44.dp).clip(CircleShape).background(sendColor).clickable(enabled = input.isNotBlank() && !busy, role = Role.Button) { send() },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Enviar", tint = Color.White, modifier = Modifier.size(20.dp)) }
        }
    }
}
