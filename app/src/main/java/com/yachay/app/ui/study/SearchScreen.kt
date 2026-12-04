package com.yachay.app.ui.study

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yachay.app.container
import com.yachay.app.data.SearchHit
import com.yachay.app.speech.formatClock
import com.yachay.app.speech.parseTranscript
import com.yachay.app.ui.components.Hint
import com.yachay.app.ui.components.IosGroup
import com.yachay.app.ui.components.IosScreen
import com.yachay.app.ui.components.IosTextFieldShape
import com.yachay.app.ui.components.PanelBack
import com.yachay.app.ui.components.formatDate
import com.yachay.app.ui.components.iosPalette
import com.yachay.app.ui.components.iosTextFieldColors
import kotlinx.coroutines.delay

/** Dónde aparece la palabra en una clase: el primer minuto y un pedacito del texto alrededor. */
data class Snippet(val positionMs: Long?, val before: String, val match: String, val after: String)

fun snippetOf(
    hit: SearchHit,
    query: String,
): Snippet? {
    parseTranscript(hit.transcript).firstOrNull { it.text.contains(query, ignoreCase = true) }?.let { line ->
        return cut(line.text, query, line.positionMs)
    }
    val notesLine = hit.notes.lines().firstOrNull { it.contains(query, ignoreCase = true) } ?: return null
    return cut(notesLine.trim().trimStart('#', '-', '*', ' '), query, null)
}

private fun cut(
    text: String,
    query: String,
    position: Long?,
): Snippet {
    val at = text.indexOf(query, ignoreCase = true).coerceAtLeast(0)
    val start = (at - 50).coerceAtLeast(0)
    val end = (at + query.length + 70).coerceAtMost(text.length)
    return Snippet(
        position,
        (if (start > 0) "…" else "") + text.substring(start, at),
        text.substring(at, (at + query.length).coerceAtMost(text.length)),
        text.substring((at + query.length).coerceAtMost(text.length), end) + if (end < text.length) "…" else "",
    )
}

/** Buscar una palabra ("entropía") en todas las clases: título, transcripción y apuntes. */
@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpenLecture: (Long) -> Unit,
) {
    val container = LocalContext.current.container
    var query by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<SearchHit>>(emptyList()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(query) {
        if (query.trim().length < 2) {
            hits = emptyList()
            return@LaunchedEffect
        }
        delay(250)
        hits = container.db.lectures().search(query.trim())
    }
    IosScreen(title = "Buscar", back = PanelBack("Atrás", onBack)) {
        TextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Ej.: entropía, derivada, poligonal") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            shape = IosTextFieldShape,
            colors = iosTextFieldColors(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        val q = query.trim()
        when {
            q.length < 2 -> Hint("Busca en todo lo que se dijo en tus clases y en tus apuntes.")
            hits.isEmpty() -> Hint("No se habló de «$q» en ninguna clase.")
            else -> {
                Hint("${hits.size} ${if (hits.size == 1) "clase" else "clases"}")
                IosGroup {
                    hits.forEach { hit ->
                        val snip = remember(hit, q) { snippetOf(hit, q) }
                        androidx.compose.foundation.layout.Column(
                            Modifier.fillMaxWidth().clickable { onOpenLecture(hit.lectureId) }.padding(horizontal = 16.dp, vertical = 10.dp),
                        ) {
                            Text(hit.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                            Text("${hit.subjectName} · ${formatDate(hit.createdAt)}" + (snip?.positionMs?.let { " · min. ${formatClock(it)}" } ?: ""), fontSize = 13.sp, color = iosPalette().secondaryLabel)
                            if (snip != null) {
                                Text(
                                    buildAnnotatedString {
                                        append(snip.before)
                                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)) { append(snip.match) }
                                        append(snip.after)
                                    },
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

