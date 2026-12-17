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
 * Los colores de un cuaderno: papel, tinta de lapicero azul, el margen rojo y el resaltador
 * amarillo de los términos clave. Planos, sin vidrio ni degradados.
 */
private val DarkScheme =
    darkColorScheme(
        primary = Color(0xFF9DB0FF),
        onPrimary = Color(0xFF0D1330),
        primaryContainer = Color(0xFF25306B),
        onPrimaryContainer = Color(0xFFDDE3FF),
        secondary = Color(0xFFFF7A7F),
        onSecondary = Color(0xFF2A0608),
        secondaryContainer = Color(0xFF4A1C1F),
        onSecondaryContainer = Color(0xFFFFDADB),
        tertiary = Color(0xFF9DB0FF),
        onTertiary = Color(0xFF0D1330),
        background = Color(0xFF10131A),
        onBackground = Color(0xFFE8ECF4),
        surface = Color(0xFF181C25),
        onSurface = Color(0xFFE8ECF4),
        surfaceVariant = Color(0xFF232937),
        onSurfaceVariant = Color(0xFFA4ADBF),
        inverseSurface = Color(0xFFE8ECF4),
        inverseOnSurface = Color(0xFF10131A),
        error = Color(0xFFFF7A7F),
        onError = Color(0xFF2A0608),
        outline = Color(0xFF3A4254),
        outlineVariant = Color(0xFF2A3040),
        scrim = Color(0x99000000),
    )

private val LightScheme =
    lightColorScheme(
        primary = Color(0xFF2340B8),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFE3E8FB),
        onPrimaryContainer = Color(0xFF0F1F66),
        secondary = Color(0xFFB92B35),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFFBE4E5),
        onSecondaryContainer = Color(0xFF5E0F15),
        tertiary = Color(0xFF2340B8),
        onTertiary = Color.White,
        background = Color(0xFFF7F9FC),
        onBackground = Color(0xFF17213A),
        surface = Color.White,
        onSurface = Color(0xFF17213A),
        surfaceVariant = Color(0xFFEBEEF5),
        onSurfaceVariant = Color(0xFF5A6478),
        inverseSurface = Color(0xFF17213A),
        inverseOnSurface = Color.White,
        error = Color(0xFFB92B35),
        onError = Color.White,
        outline = Color(0xFFC3CAD9),
        outlineVariant = Color(0xFFDFE4EE),
        scrim = Color(0x66000000),
    )

/** El color del resaltador sobre los términos clave de los apuntes. */
@Composable
fun highlighter(): Color = if (isAppDark()) Color(0xFF5B4D0C) else Color(0xFFFFEB80)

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
