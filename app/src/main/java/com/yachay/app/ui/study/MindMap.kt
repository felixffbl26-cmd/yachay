package com.yachay.app.ui.study

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yachay.app.ai.ConceptNode

private val BRANCH_COLORS = listOf(Color(0xFF2340B8), Color(0xFFB92B35), Color(0xFF1F7A45), Color(0xFF8A4FBF), Color(0xFFB36200), Color(0xFF0F7C8C), Color(0xFF5B6475))

/** Un nodo ya medido y ubicado. [level] 0 = tema central, 1 = rama, 2 = hoja. */
private class Placed(val node: ConceptNode, val level: Int, val color: Color, val text: TextLayoutResult, var rect: Rect = Rect.Zero)

/**
 * El mapa dibujado: el tema a la izquierda, sus ramas en el medio y los conceptos a la derecha,
 * unidos por curvas. Se arrastra, se acerca con dos dedos y al tocar un concepto se lee completo.
 */
@Composable
fun MindMap(
    map: ConceptNode,
    onOpen: (ConceptNode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val ink = MaterialTheme.colorScheme.onSurface
    val surface = MaterialTheme.colorScheme.surface
    val inverse = MaterialTheme.colorScheme.background

    val layout =
        remember(map, density, ink, surface) {
            with(density) {
                val widths = listOf(140.dp.toPx(), 150.dp.toPx(), 200.dp.toPx())
                val pad = 10.dp.toPx()
                val gapX = 34.dp.toPx()
                val gapY = 8.dp.toPx()
                val groupGap = 20.dp.toPx()
                val x = listOf(0f, widths[0] + gapX, widths[0] + widths[1] + gapX * 2)

                fun place(node: ConceptNode, level: Int, color: Color): Placed {
                    val style =
                        when (level) {
                            0 -> TextStyle(fontSize = 17.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, color = inverse)
                            1 -> TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = color)
                            else -> TextStyle(fontSize = 13.sp, color = ink)
                        }
                    return Placed(node, level, color, measurer.measure(node.title, style, constraints = Constraints(maxWidth = (widths[level] - pad * 2).toInt())))
                }

                fun Placed.put(centerY: Float) {
                    val h = text.size.height + pad * 2
                    rect = Rect(Offset(x[level], centerY - h / 2), Size(widths[level], h))
                }

                val nodes = ArrayList<Placed>()
                val links = ArrayList<Pair<Placed, Placed>>()
                val root = place(map, 0, ink)
                var y = 0f
                val branches = ArrayList<Placed>()
                map.children.forEachIndexed { i, b ->
                    val tone = BRANCH_COLORS[i % BRANCH_COLORS.size]
                    // Las tintas son para papel claro: sobre fondo oscuro se aclaran para leerse.
                    val color = if (surface.luminance() < 0.5f) lerp(tone, Color.White, 0.55f) else tone
                    val branch = place(b, 1, color)
                    val leaves = b.children.map { place(it, 2, color) }
                    val branchH = branch.text.size.height + pad * 2
                    val leavesH = leaves.sumOf { (it.text.size.height + pad * 2 + gapY).toDouble() }.toFloat() - if (leaves.isEmpty()) 0f else gapY
                    val block = maxOf(branchH, leavesH)
                    var ly = y + (block - leavesH) / 2
                    leaves.forEach { leaf ->
                        val h = leaf.text.size.height + pad * 2
                        leaf.put(ly + h / 2)
                        ly += h + gapY
                        nodes += leaf
                        links += branch to leaf
                    }
                    branch.put(y + block / 2)
                    branches += branch
                    nodes += branch
                    y += block + groupGap
                }
                root.put(if (branches.isEmpty()) 0f else (branches.first().rect.center.y + branches.last().rect.center.y) / 2)
                nodes += root
                branches.forEach { links += root to it }
                Triple(nodes, links, Size(nodes.maxOf { it.rect.right }, nodes.maxOf { it.rect.bottom }))
            }
        }

    val (nodes, links, content) = layout
    var view by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember(map) { mutableFloatStateOf(0f) }
    var pan by remember(map) { mutableStateOf(Offset.Zero) }

    Canvas(
        modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged {
                view = it
                if (scale == 0f && content.width > 0f) {
                    // Entra a lo ancho, pero nunca tan chico que no se lea.
                    scale = (it.width / (content.width + 40f)).coerceIn(0.65f, 1.2f)
                    // Si el mapa es más alto que la pantalla, abre con el tema central a la vista.
                    val spare = it.height - content.height * scale
                    val y =
                        if (spare >= 40f) {
                            spare / 2
                        } else {
                            (it.height / 2f - nodes.last().rect.center.y * scale).coerceIn(spare - 20f, 20f)
                        }
                    pan = Offset(20f, y)
                }
            }
            .pointerInput(map) {
                detectTransformGestures { centroid, move, zoom, _ ->
                    val next = (scale * zoom).coerceIn(0.35f, 2.5f)
                    var p = centroid - (centroid - pan) * (next / scale) + move
                    // El mapa no se puede perder fuera de la pantalla.
                    p = Offset(
                        p.x.coerceIn(minOf(0f, view.width - content.width * next) - 80f, maxOf(0f, view.width - content.width * next) + 80f),
                        p.y.coerceIn(minOf(0f, view.height - content.height * next) - 80f, maxOf(0f, view.height - content.height * next) + 80f),
                    )
                    scale = next
                    pan = p
                }
            }
            .pointerInput(map) {
                detectTapGestures { at ->
                    val point = (at - pan) / scale
                    nodes.firstOrNull { it.rect.contains(point) }?.let { onOpen(it.node) }
                }
            },
    ) {
        if (scale == 0f) return@Canvas
        val radius = CornerRadius(8.dp.toPx())
        val pad = 10.dp.toPx()
        withTransform({
            translate(pan.x, pan.y)
            scale(scale, scale, Offset.Zero)
        }) {
            links.forEach { (from, to) ->
                val a = Offset(from.rect.right, from.rect.center.y)
                val b = Offset(to.rect.left, to.rect.center.y)
                val mid = (a.x + b.x) / 2
                val path = Path().apply {
                    moveTo(a.x, a.y)
                    cubicTo(mid, a.y, mid, b.y, b.x, b.y)
                }
                drawPath(path, to.color.copy(alpha = 0.55f), style = Stroke(2.dp.toPx()))
            }
            nodes.forEach { n ->
                val fill = if (n.level == 0) ink else surface
                drawRoundRect(fill, n.rect.topLeft, n.rect.size, radius)
                if (n.level == 1) drawRoundRect(n.color, n.rect.topLeft, n.rect.size, radius, style = Stroke(2.dp.toPx()))
                if (n.level == 2) drawRoundRect(n.color.copy(alpha = 0.35f), n.rect.topLeft, n.rect.size, radius, style = Stroke(1.dp.toPx()))
                drawText(n.text, topLeft = n.rect.topLeft + Offset(pad, pad))
            }
        }
    }
}
