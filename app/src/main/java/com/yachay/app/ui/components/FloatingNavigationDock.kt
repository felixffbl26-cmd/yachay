package com.yachay.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.HorizontalDivider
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

/** La barra de abajo: cinco destinos, plana, con una línea que la separa del contenido. */
@Composable
fun FloatingNavigationDock(
    navigation: DockNavigationState,
    onNavigate: (String) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).navigationBarsPadding()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth().height(if (navigation.isLandscape) 52.dp else 62.dp), verticalAlignment = Alignment.CenterVertically) {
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
                    modifier = Modifier.weight(1f),
                )
            }
            DockItem(Icons.Filled.Search, "Buscar", selected = false, badge = null, onClick = onSearch, modifier = Modifier.weight(1f))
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
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val tint = if (selected) colors.primary else colors.onSurfaceVariant
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.clickable(onClick = onClick).padding(vertical = 6.dp),
    ) {
        Box {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
            if (badge != null) DockBadge(count = badge, modifier = Modifier.align(Alignment.TopEnd))
        }
        Text(text = label, color = tint, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, maxLines = 1, softWrap = false)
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
                .background(MaterialTheme.colorScheme.error)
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
val DOCK_CLEARANCE_PORTRAIT = 72.dp
