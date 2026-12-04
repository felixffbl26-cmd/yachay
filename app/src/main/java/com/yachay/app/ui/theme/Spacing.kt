package com.yachay.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Escala de espaciado estándar de UKHU.
 *
 * xs  =  4 dp  -- micro-espaciado entre ícono y texto o badges
 * sm  =  8 dp  -- espaciado compacto entre elementos relacionados
 * md  = 12 dp  -- espaciado medio entre campos y tarjetas
 * lg  = 16 dp  -- margen exterior de pantalla y padding de tarjetas
 * xl  = 24 dp  -- espaciado entre secciones de panel
 * xxl = 32 dp  -- márgenes amplios y separación de modales
 */
data class Spacing(
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
)

val LocalSpacing = staticCompositionLocalOf { Spacing() }

val YachaySpacing = Spacing()

/** Acceso idiomático: `MaterialTheme.spacing.lg`. */
val androidx.compose.material3.MaterialTheme.spacing: Spacing
    @Composable
    @ReadOnlyComposable
    get() = LocalSpacing.current
