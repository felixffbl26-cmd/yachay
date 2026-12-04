package com.yachay.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * La barra de pestañas de iOS 27: una cápsula de Liquid Glass que flota sobre el contenido (y lo
 * desenfoca), con la pestaña elegida dentro de una "lente" de vidrio más clara, y la búsqueda en
 * un círculo de vidrio aparte a la derecha.
 */
@Composable
fun FloatingNavigationDock(
    navigation: DockNavigationState,
    onNavigate: (String) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haze = LocalHazeState.current
    val vertical = if (navigation.isLandscape) 6.dp else 10.dp
    Row(
        modifier = modifier.padding(horizontal = 16.dp, vertical = vertical),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.liquidGlass(CircleShape, haze = haze).padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            navigation.destinations.forEach { destination ->
                DockItem(
                    icon = destination.icon,
                    label = destination.label,
                    selected = navigation.currentRoute == destination.id,
                    badge =
                        when {
                            destination == DockDestination.RECORD && navigation.recording -> 0
                            destination == DockDestination.STUDY && navigation.dueCards > 0 -> navigation.dueCards
                            else -> null
                        },
                    onClick = { onNavigate(destination.id) },
                )
            }
        }
        Box(
            modifier = Modifier.size(58.dp).liquidGlass(CircleShape, haze = haze).clickable(onClick = onSearch),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Search, contentDescription = "Buscar en todas las clases", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun DockItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    badge: Int?,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val dark = isDarkGlass()
    val tint by animateColorAsState(if (selected) colors.primary else colors.onSurface, label = "pestaña")
    val lens by animateColorAsState(
        if (selected) (if (dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.06f)) else Color.Transparent,
        label = "lente",
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
            Modifier
                .widthIn(min = 66.dp)
                .clip(CircleShape)
                .background(lens)
                .clickable(onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Box {
            Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(24.dp))
            if (badge != null) DockBadge(count = badge, modifier = Modifier.align(Alignment.TopEnd))
        }
        Text(text = label, color = tint, fontSize = 10.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun DockBadge(
    count: Int,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .offset(x = 8.dp, y = (-4).dp)
                .size(if (count == 0) 11.dp else 16.dp)
                .clip(CircleShape)
                .background(Color(0xFFFF453A))
                .border(1.dp, MaterialTheme.colorScheme.background, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (count > 0) {
            Text(if (count > MAX_BADGE_COUNT) "$MAX_BADGE_COUNT+" else count.toString(), color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private const val MAX_BADGE_COUNT = 9

/** Cuánto hay que subir el contenido para que el final de una lista no quede debajo del dock. */
val DOCK_CLEARANCE_PORTRAIT = 100.dp
