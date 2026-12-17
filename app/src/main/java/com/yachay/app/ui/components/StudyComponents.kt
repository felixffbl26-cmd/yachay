package com.yachay.app.ui.components

import android.media.MediaPlayer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withLink
import com.yachay.app.speech.parseClock
import com.yachay.app.text.Latex
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yachay.app.speech.formatClock
import kotlinx.coroutines.delay
import java.io.File

/**
 * El control segmentado de iOS 27: una cápsula con la opción elegida dentro de una pastilla de
 * vidrio que se desliza.
 */
@Composable
fun IosSegmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = iosPalette()
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(palette.fill)
                .padding(3.dp),
    ) {
        options.forEachIndexed { index, label ->
            val isSelected = index == selected
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .then(if (isSelected) Modifier.panel(CircleShape) else Modifier.clip(CircleShape))
                        .clickable { onSelect(index) }
                        .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Muestra el Markdown de los apuntes: títulos, viñetas con sangría, negritas, cursivas, fórmulas
 * (LaTeX pasado a símbolos) y minutos [12:34] que se tocan para escuchar ese momento.
 *
 * [onSeek] hace tocables los minutos. [onExplain] agrega "Explícamelo fácil" debajo de cada
 * subtítulo ###, con el texto de esa parte.
 */
@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    onSeek: ((Long) -> Unit)? = null,
    onExplain: ((String) -> Unit)? = null,
) {
    val lines = remember(markdown) { markdownLines(markdown) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        lines.indices.forEach { MarkdownLine(lines, it, onSeek, onExplain) }
    }
}

// Los modelos chicos a veces usan #### o más: se muestran como un subtítulo normal.
fun markdownLines(markdown: String): List<String> =
    markdown.lines().map { if (it.trimStart().startsWith("####")) "### " + it.trimStart().trimStart('#').trim() else it }

/** Una sola línea de los apuntes, para poder ponerlas en una lista que sólo dibuja lo visible. */
@Composable
fun MarkdownLine(
    lines: List<String>,
    index: Int,
    onSeek: ((Long) -> Unit)? = null,
    onExplain: ((String) -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val link = SpanStyle(color = colors.primary, fontWeight = FontWeight.SemiBold)
    val mark = com.yachay.app.ui.theme.highlighter()
    val raw = lines[index]
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val line = raw.trimEnd()
            val indent = (raw.length - raw.trimStart().length) / 2
            val trimmed = line.trimStart()
            when {
                trimmed.isEmpty() -> Box(Modifier.height(4.dp))
                trimmed.startsWith("### ") -> {
                    Text(inline(trimmed.removePrefix("### "), link, onSeek, mark), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface, modifier = Modifier.padding(top = 8.dp))
                    if (onExplain != null) {
                        Text(
                            "Explicar más fácil",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.tertiary,
                            modifier =
                                Modifier
                                    .clip(CircleShape)
                                    .background(colors.tertiary.copy(alpha = 0.12f))
                                    .clickable { onExplain(sectionAt(lines, index)) }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                trimmed.startsWith("## ") ->
                    Text(inline(trimmed.removePrefix("## "), link, onSeek, mark), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.secondary, modifier = Modifier.padding(top = 14.dp))
                trimmed.startsWith("# ") ->
                    Text(inline(trimmed.removePrefix("# "), link, onSeek, mark), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
                trimmed.startsWith("$$") && trimmed.endsWith("$$") && trimmed.length > 4 -> FormulaBlock(trimmed.removeSurrounding("$$"))
                trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ") ->
                    Bullet("•", inline(trimmed.drop(2), link, onSeek, mark), indent)
                Regex("""^\d+[.)] """).containsMatchIn(trimmed) -> {
                    val number = trimmed.substringBefore(' ')
                    Bullet(number, inline(trimmed.substringAfter(' '), link, onSeek, mark), indent)
                }
                trimmed == "---" -> Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(1.dp).background(iosPalette().separator))
                else -> Text(inline(trimmed, link, onSeek, mark), fontSize = 16.sp, lineHeight = 23.sp, color = colors.onSurface)
            }
    }
}

/** Una fórmula importante, sola en su línea: centrada, más grande, en una cápsula de color. */
@Composable
private fun FormulaBlock(latex: String) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(colors.primary.copy(alpha = 0.08f))
                .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            Latex.toUnicode(latex),
            fontSize = 19.sp,
            fontFamily = FontFamily.Serif,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

/** El texto de una sección ###: desde su título hasta el próximo título. */
private fun sectionAt(
    lines: List<String>,
    start: Int,
): String =
    buildString {
        append(lines[start].trim()).append('\n')
        for (i in start + 1 until lines.size) {
            val t = lines[i].trimStart()
            if (t.startsWith("#")) break
            append(lines[i]).append('\n')
        }
    }

@Composable
private fun Bullet(
    mark: String,
    text: AnnotatedString,
    indent: Int,
) {
    Row(modifier = Modifier.padding(start = (indent * 16).dp)) {
        Text(mark, fontSize = 16.sp, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.width(if (mark.length > 1) 26.dp else 16.dp))
        Text(text, fontSize = 16.sp, lineHeight = 23.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}

private val CLOCK_LINK = Regex("""\[((?:\d+:)?\d{1,2}:\d{2})]""")

/** **negrita**, *cursiva*, `código`, $fórmula$ y [12:34] tocable. */
private fun inline(
    text: String,
    link: SpanStyle,
    onSeek: ((Long) -> Unit)?,
    mark: androidx.compose.ui.graphics.Color,
): AnnotatedString =
    buildAnnotatedString {
        var i = 0
        while (i < text.length) {
            val clock = if (text[i] == '[') CLOCK_LINK.matchAt(text, i) else null
            val formula = if (text[i] == '$') Latex.DOLLARS.matchAt(text, i) else null
            when {
                clock != null -> {
                    val ms = parseClock(clock.groupValues[1])
                    if (onSeek != null && ms != null) {
                        withLink(LinkAnnotation.Clickable("t$ms", TextLinkStyles(link)) { onSeek(ms) }) { append("▶ " + clock.groupValues[1]) }
                    } else {
                        withStyle(link) { append(clock.groupValues[1]) }
                    }
                    i = clock.range.last + 1
                }
                formula != null -> {
                    val body = Latex.body(formula) ?: ""
                    withStyle(SpanStyle(fontFamily = FontFamily.Serif)) { append(Latex.toUnicode(body)) }
                    i = formula.range.last + 1
                }
                text.startsWith("**", i) && text.indexOf("**", i + 2) > 0 -> {
                    val end = text.indexOf("**", i + 2)
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, background = mark)) { append(Latex.replaceInText(text.substring(i + 2, end))) }
                    i = end + 2
                }
                text[i] == '*' && text.indexOf('*', i + 1) > i + 1 -> {
                    val end = text.indexOf('*', i + 1)
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(text.substring(i + 1, end)) }
                    i = end + 1
                }
                text[i] == '`' && text.indexOf('`', i + 1) > 0 -> {
                    val end = text.indexOf('`', i + 1)
                    withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) { append(text.substring(i + 1, end)) }
                    i = end + 1
                }
                else -> {
                    append(text[i])
                    i++
                }
            }
        }
    }

/** Un reproductor del audio de una clase que se puede mandar a un minuto desde afuera. */
@Stable
class AudioPlayerState {
    internal var player: MediaPlayer? = null
    var playing by mutableStateOf(false)
        internal set
    var positionMs by mutableLongStateOf(0L)
        internal set
    var durationMs by mutableLongStateOf(0L)
        internal set

    fun seekTo(ms: Long, play: Boolean = true) {
        val p = player ?: return
        p.seekTo(ms.toInt())
        positionMs = ms
        if (play && !p.isPlaying) {
            p.start()
            playing = true
        }
    }

    fun toggle() {
        val p = player ?: return
        if (p.isPlaying) p.pause() else p.start()
        playing = p.isPlaying
    }
}

@Composable
fun rememberAudioPlayer(path: String, enabled: Boolean): AudioPlayerState {
    val state = remember(path) { AudioPlayerState() }
    DisposableEffect(path, enabled) {
        var pending: MediaPlayer? = null
        if (enabled && File(path).length() > 44) {
            try {
                val p = MediaPlayer()
                p.setDataSource(path)
                p.setOnCompletionListener { state.playing = false }
                p.setOnPreparedListener {
                    state.player = it
                    state.durationMs = it.duration.toLong()
                }
                pending = p
                p.prepareAsync()
            } catch (_: Exception) {
                state.player = null
            }
        }
        onDispose {
            pending?.release()
            state.player = null
            state.playing = false
        }
    }
    LaunchedEffect(state.playing) {
        while (state.playing) {
            state.player?.let { state.positionMs = it.currentPosition.toLong() }
            delay(250)
        }
    }
    return state
}

/** La barra del reproductor: atrás 10 s, reproducir, adelante 10 s y la línea de tiempo. */
@Composable
fun AudioPlayerBar(state: AudioPlayerState) {
    val palette = iosPalette()
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val duration = state.durationMs.coerceAtLeast(1)
    SoftCard(contentPadding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RoundIcon(Icons.Default.Replay10, "Atrás 10 segundos") { state.seekTo((state.positionMs - 10_000).coerceAtLeast(0), play = false) }
            Box(
                modifier = Modifier.size(46.dp).clip(CircleShape).background(palette.blue).clickable { state.toggle() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (state.playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (state.playing) "Pausar" else "Reproducir",
                    tint = androidx.compose.ui.graphics.Color.White,
                )
            }
            RoundIcon(Icons.Default.Forward10, "Adelante 10 segundos") { state.seekTo((state.positionMs + 10_000).coerceAtMost(duration), play = false) }
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Slider(
                    value = if (dragging) dragValue else state.positionMs.toFloat() / duration,
                    onValueChange = {
                        dragging = true
                        dragValue = it
                    },
                    onValueChangeFinished = {
                        state.seekTo((dragValue * duration).toLong(), play = state.playing)
                        dragging = false
                    },
                    colors = SliderDefaults.colors(thumbColor = palette.blue, activeTrackColor = palette.blue),
                    modifier = Modifier.height(28.dp),
                )
                Row {
                    Text(formatClock(state.positionMs), fontSize = 12.sp, color = palette.secondaryLabel)
                    Box(Modifier.weight(1f))
                    Text(formatClock(state.durationMs), fontSize = 12.sp, color = palette.secondaryLabel)
                }
            }
        }
    }
}

@Composable
private fun RoundIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier.size(38.dp).clip(CircleShape).background(iosPalette().fill).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
    }
}

/** "1 h 05 min", "12 min", "45 s". */
fun formatDuration(ms: Long): String {
    val minutes = ms / 60_000
    return when {
        minutes >= 60 -> "%d h %02d min".format(minutes / 60, minutes % 60)
        minutes > 0 -> "$minutes min"
        else -> "${ms / 1000} s"
    }
}

fun lectureCountLabel(count: Int): String =
    when (count) {
        0 -> "Sin clases"
        1 -> "1 clase"
        else -> "$count clases"
    }
