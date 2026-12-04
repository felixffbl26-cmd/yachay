package com.yachay.app.ui.components

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider

/**
 * Panel flotante de vidrio, al estilo de los paneles de Apple Maps: reemplaza a las hojas que
 * subían desde abajo.
 *
 * - **Flota sobre el dock** en vez de taparlo, así que se lee como algo que salió de él.
 * - **Se cierra como en iOS**: tocando afuera, con la ✕ o con atrás. Antes había que arrastrar la
 *   hoja hacia abajo, que es lo tedioso que reclamó Brandon.
 * - **Navega hacia adentro** con [back]: un nivel de detalle se abre en el mismo panel y "‹ Capas"
 *   vuelve, en vez de apilar una hoja sobre otra. Atrás del sistema también vuelve un nivel.
 *
 * Es un `Dialog` para quedar por encima de la escena de Filament y de todo el visor sin depender
 * de dónde se lo llame en el árbol.
 */
@Composable
fun GlassPanel(
    title: String,
    onDismissRequest: () -> Unit,
    back: PanelBack? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    // El panel se anima al salir antes de avisar que se cerró: sin esto desaparecería de golpe.
    val visibility = remember { MutableTransitionState(false).apply { targetState = true } }
    val close = { visibility.targetState = false }
    LaunchedEffect(visibility.currentState, visibility.targetState) {
        if (!visibility.targetState && !visibility.currentState) onDismissRequest()
    }

    Dialog(
        onDismissRequest = close,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        DimBehind(visibility.targetState)
        if (back != null) BackHandler(onBack = back.onBack)
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = close,
                    ).systemBarsPadding()
                    .imePadding(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            AnimatedVisibility(
                visibleState = visibility,
                enter =
                    fadeIn(tween(PANEL_ENTER_MS)) +
                        slideInVertically(tween(PANEL_ENTER_MS)) { it / PANEL_TRAVEL_DIVISOR } +
                        scaleIn(tween(PANEL_ENTER_MS), initialScale = 0.94f, transformOrigin = FROM_DOCK),
                exit =
                    fadeOut(tween(PANEL_EXIT_MS)) +
                        slideOutVertically(tween(PANEL_EXIT_MS)) { it / PANEL_TRAVEL_DIVISOR } +
                        scaleOut(tween(PANEL_EXIT_MS), targetScale = 0.94f, transformOrigin = FROM_DOCK),
            ) {
                PanelCard(title = title, back = back, onClose = close, actions = actions, content = content)
            }
        }
    }
}

@Composable
private fun PanelCard(
    title: String,
    back: PanelBack?,
    onClose: () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val glass = floatingGlass()
    val configuration = LocalConfiguration.current
    val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val maxHeight = (configuration.screenHeightDp * MAX_HEIGHT_FRACTION).dp
    Column(
        modifier =
            Modifier
                .padding(horizontal = 10.dp)
                .padding(bottom = if (landscape) 10.dp else DOCK_CLEARANCE_PORTRAIT + 16.dp)
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .heightIn(max = maxHeight)
                .clip(PANEL_SHAPE)
                .background(glass.fill, PANEL_SHAPE)
                .border(HudSurfaceDefaults.HAIRLINE, glass.hairline, PANEL_SHAPE)
                // Un toque dentro del panel no es un toque "afuera": no lo cierra.
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
    ) {
        PanelHeader(title = title, back = back, onClose = onClose, actions = actions)
        CompositionLocalProvider(LocalGlassPanelContent provides true) {
            Column(modifier = Modifier.weight(1f, fill = false), content = content)
        }
    }
}

@Composable
private fun PanelHeader(
    title: String,
    back: PanelBack?,
    onClose: () -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    Column(modifier = Modifier.padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 8.dp)) {
        if (back != null) BackLink(back)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = actions,
            )
            CloseButton(onClose)
        }
    }
}

@Composable
internal fun BackLink(back: PanelBack) {
    val palette = iosPalette()
    Row(
        modifier =
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = back.onBack)
                .padding(vertical = 4.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowBackIos,
            contentDescription = null,
            tint = palette.blue,
            modifier = Modifier.size(16.dp),
        )
        Text(back.label, color = palette.blue, fontSize = 17.sp)
    }
}

/** La ✕ en círculo gris de los paneles de iOS. */
@Composable
private fun CloseButton(onClick: () -> Unit) {
    val palette = iosPalette()
    Box(
        modifier =
            Modifier
                .padding(start = 8.dp)
                .size(30.dp)
                .clip(CircleShape)
                .background(palette.fill)
                .clickable(onClickLabel = "Cerrar", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.Close,
            contentDescription = "Cerrar",
            tint = palette.secondaryLabel,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** El oscurecido de detrás, mucho más leve que el de Material: el panel no esconde la escena. */
@Composable
private fun DimBehind(open: Boolean) {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window
    var entered by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val amount by animateFloatAsState(
        targetValue = if (entered && open) DIM_AMOUNT else 0f,
        animationSpec = tween(PANEL_ENTER_MS),
        label = "velo del panel",
    )
    val dimAmount = amount
    SideEffect { window?.setDimAmount(dimAmount) }
}

/**
 * El muelle con el que abre y cierra un panel de vidrio: firme, sin rebote.
 *
 * Público a propósito. Cualquier cosa que se despliegue sobre el visor tiene que abrirse con
 * **este** movimiento y no con uno parecido: dos muelles distintos en la misma pantalla se notan
 * aunque nadie sepa decir por qué, y es justo lo que rompe la sensación de que todo es una sola
 * pieza.
 */
fun <T> panelSpring() = spring<T>(dampingRatio = PANEL_DAMPING, stiffness = Spring.StiffnessMediumLow)

private const val PANEL_DAMPING = 0.85f

/** El panel crece desde el dock, que es de donde salió. */
private val FROM_DOCK = TransformOrigin(0.5f, 1f)

private val PANEL_SHAPE = RoundedCornerShape(28.dp)
private const val MAX_HEIGHT_FRACTION = 0.72f
private const val DIM_AMOUNT = 0.18f
private const val PANEL_ENTER_MS = 320
private const val PANEL_EXIT_MS = 240
private const val PANEL_TRAVEL_DIVISOR = 8

/** Las filas dentro de vidrio usan un velo tenue, sin convertir el panel en un bloque sólido. */
internal val LocalGlassPanelContent = staticCompositionLocalOf { false }
