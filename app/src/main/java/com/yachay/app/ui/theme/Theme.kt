package com.yachay.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.core.view.WindowCompat

/**
 * Los colores de sistema de iOS 27 en modo oscuro: fondo negro, grupos en gris carbón, azul de
 * acción y el naranja de Yachay como acento.
 */
private val DarkScheme =
    darkColorScheme(
        primary = Color(0xFF0A84FF),
        onPrimary = Color.White,
        primaryContainer = Color(0xFF0A3A6B),
        onPrimaryContainer = Color(0xFFD6E8FF),
        secondary = Color(0xFFFF9F0A),
        onSecondary = Color.Black,
        secondaryContainer = Color(0xFF3D2800),
        onSecondaryContainer = Color(0xFFFFD9A0),
        tertiary = Color(0xFF5E5CE6),
        onTertiary = Color.White,
        background = Color(0xFF000000),
        onBackground = Color.White,
        surface = Color(0xFF1C1C1E),
        onSurface = Color.White,
        surfaceVariant = Color(0xFF2C2C2E),
        onSurfaceVariant = Color(0x99EBEBF5),
        inverseSurface = Color.White,
        inverseOnSurface = Color.Black,
        error = Color(0xFFFF453A),
        onError = Color.White,
        outline = Color(0xFF38383A),
        outlineVariant = Color(0xFF2C2C2E),
        scrim = Color(0x99000000),
    )

/** iOS 27 en modo claro: el gris de fondo agrupado y tarjetas blancas. */
private val LightScheme =
    lightColorScheme(
        primary = Color(0xFF007AFF),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFDCEBFF),
        onPrimaryContainer = Color(0xFF002E66),
        // El naranja de iOS es muy claro para títulos sobre blanco: éste es el mismo tono, más hondo.
        secondary = Color(0xFFD46B08),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFFFE8CC),
        onSecondaryContainer = Color(0xFF5A2D00),
        tertiary = Color(0xFF5856D6),
        onTertiary = Color.White,
        background = Color(0xFFF2F2F7),
        onBackground = Color.Black,
        surface = Color.White,
        onSurface = Color.Black,
        surfaceVariant = Color(0xFFE5E5EA),
        onSurfaceVariant = Color(0x993C3C43),
        inverseSurface = Color(0xFF1C1C1E),
        inverseOnSurface = Color.White,
        error = Color(0xFFFF3B30),
        onError = Color.White,
        outline = Color(0xFFC6C6C8),
        outlineVariant = Color(0xFFE5E5EA),
        scrim = Color(0x66000000),
    )

@Composable
fun isAppDark(themeMode: AppThemeMode = AppThemePreferences.currentTheme): Boolean =
    when (themeMode) {
        AppThemeMode.AUTOMATICO -> isSystemInDarkTheme()
        AppThemeMode.CLARO -> false
        AppThemeMode.OSCURO -> true
    }

@Composable
fun YachayTheme(
    themeMode: AppThemeMode = AppThemePreferences.currentTheme,
    content: @Composable () -> Unit,
) {
    val dark = isAppDark(themeMode)
    val scale = AppThemePreferences.currentFontScale.scaleMultiplier
    SystemBarsFollowTheme(light = !dark)
    // La escala de texto multiplica la del sistema en vez de reemplazarla.
    val density = LocalDensity.current
    val scaled =
        remember(density, scale) {
            Density(density = density.density, fontScale = density.fontScale * scale)
        }
    CompositionLocalProvider(LocalSpacing provides YachaySpacing, LocalDensity provides scaled) {
        MaterialTheme(
            colorScheme = if (dark) DarkScheme else LightScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}

/** La hora y los íconos de la barra de estado, oscuros sobre el tema claro y claros sobre el oscuro. */
@Composable
private fun SystemBarsFollowTheme(light: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }
}
