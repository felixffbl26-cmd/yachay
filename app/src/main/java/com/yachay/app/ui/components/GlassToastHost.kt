package com.yachay.app.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Los avisos de la app ("Restauradas 3 capas.") como una cápsula de vidrio centrada, al estilo de
 * los avisos de iOS, en vez de la barra negra de Material pegada abajo.
 *
 * Con [aboveDock] sube por encima del dock del visor: antes el aviso lo tapaba justo al abrir una
 * labor, que es cuando más se lo iba a usar.
 */
@Composable
fun GlassToastHost(
    hostState: SnackbarHostState,
    aboveDock: Boolean = false,
) {
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val bottom = if (aboveDock && !landscape) DOCK_CLEARANCE_PORTRAIT + 8.dp else 16.dp
    SnackbarHost(hostState = hostState, modifier = Modifier.padding(bottom = bottom)) { data ->
        HudSurface(
            shape = RoundedCornerShape(22.dp),
            alpha = TOAST_ALPHA,
            modifier = Modifier.padding(horizontal = 24.dp).widthIn(max = 440.dp),
        ) {
            Text(
                data.visuals.message,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            )
        }
    }
}

private const val TOAST_ALPHA = 0.94f
