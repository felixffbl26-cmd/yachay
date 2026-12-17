package com.yachay.app.ui.study

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yachay.app.container
import com.yachay.app.data.Flashcard
import com.yachay.app.data.Grade
import com.yachay.app.data.nextLabel
import com.yachay.app.data.review
import com.yachay.app.text.Latex
import com.yachay.app.ui.components.Hint
import com.yachay.app.ui.components.IosScreen
import com.yachay.app.ui.components.PanelBack
import com.yachay.app.ui.components.StateView
import com.yachay.app.ui.components.iosPalette
import com.yachay.app.ui.components.liquidGlass
import kotlinx.coroutines.launch

/**
 * Repaso de tarjetas al estilo Anki: se ve la pregunta, se toca para voltear, y según qué tan bien
 * se sabía, la tarjeta vuelve en 10 minutos o en días.
 *
 * [lectureId] = repasar todas las tarjetas de esa clase (aunque no toquen hoy); null = las de hoy.
 */
@Composable
fun ReviewScreen(
    lectureId: Long?,
    onBack: () -> Unit,
) {
    val container = LocalContext.current.container
    val scope = rememberCoroutineScope()
    var queue by remember { mutableStateOf<List<Flashcard>?>(null) }
    var index by remember { mutableIntStateOf(0) }
    var flipped by remember { mutableStateOf(false) }
    var done by remember { mutableIntStateOf(0) }
    LaunchedEffect(lectureId) {
        queue = if (lectureId != null) container.db.flashcards().byLecture(lectureId).shuffled() else container.db.flashcards().due(System.currentTimeMillis())
    }
    val cards = queue
    IosScreen(title = "Repaso", back = PanelBack("Atrás", onBack), spacing = 14.dp) {
        when {
            cards == null -> Unit
            cards.isEmpty() || index >= cards.size ->
                StateView(
                    title = if (done > 0) "¡Listo por hoy!" else "Nada que repasar",
                    message = if (done > 0) "Repasaste $done ${if (done == 1) "tarjeta" else "tarjetas"}. Las que fallaste vuelven en 10 minutos; las demás, en unos días." else "Crea tarjetas desde los apuntes de una clase.",
                    modifier = Modifier.padding(top = 40.dp),
                )
            else -> {
                val card = cards[index]
                Hint("${index + 1} de ${cards.size}")
                FlipCard(card, flipped) { flipped = !flipped }
                if (!flipped) {
                    Hint("Piensa la respuesta y toca la tarjeta para voltearla.")
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Grade.entries.forEach { g ->
                            GradeButton(g, card.nextLabel(g), Modifier.weight(1f)) {
                                scope.launch {
                                    container.db.flashcards().update(card.review(g))
                                    done++
                                    flipped = false
                                    // "Otra vez": vuelve al final de esta misma sesión.
                                    if (g == Grade.AGAIN) queue = cards + card.review(g)
                                    index++
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FlipCard(
    card: Flashcard,
    flipped: Boolean,
    onClick: () -> Unit,
) {
    val rotation by animateFloatAsState(if (flipped) 180f else 0f, animationSpec = tween(380), label = "voltear")
    val showBack = rotation > 90f
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 300.dp)
                .graphicsLayer {
                    rotationY = rotation
                    cameraDistance = 12 * density
                }.liquidGlass(RoundedCornerShape(32.dp), tint = MaterialTheme.colorScheme.surface)
                .clickable(onClick = onClick)
                .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.graphicsLayer { rotationY = if (showBack) 180f else 0f },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                if (showBack) "RESPUESTA" else "PREGUNTA",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (showBack) MaterialTheme.colorScheme.secondary else iosPalette().secondaryLabel,
            )
            Text(
                Latex.replaceInText(if (showBack) card.back else card.front),
                fontSize = if (showBack) 19.sp else 23.sp,
                lineHeight = if (showBack) 26.sp else 30.sp,
                fontWeight = if (showBack) FontWeight.Normal else FontWeight.SemiBold,
                fontFamily = if ('$' in (if (showBack) card.back else card.front)) FontFamily.Serif else FontFamily.Default,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

@Composable
private fun GradeButton(
    grade: Grade,
    next: String,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val color =
        when (grade) {
            Grade.AGAIN -> Color(0xFFFF3B30)
            Grade.HARD -> Color(0xFFFF9500)
            Grade.GOOD -> Color(0xFF34C759)
            Grade.EASY -> Color(0xFF007AFF)
        }
    Column(
        modifier = modifier.liquidGlass(RoundedCornerShape(22.dp), tint = color).clickable(onClick = onClick).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(grade.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        Text(next, fontSize = 11.sp, color = Color.White.copy(alpha = 0.85f))
    }
}
