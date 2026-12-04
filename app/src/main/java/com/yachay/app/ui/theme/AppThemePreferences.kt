package com.yachay.app.ui.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Claro, oscuro o lo que diga el teléfono, como en iOS. */
enum class AppThemeMode(
    val displayName: String,
    val description: String,
) {
    AUTOMATICO(
        displayName = "Automático",
        description = "Claro de día y oscuro de noche, como tu teléfono",
    ),
    CLARO(
        displayName = "Claro",
        description = "Fondo claro, como papel",
    ),
    OSCURO(
        displayName = "Oscuro",
        description = "Negro puro: descansa la vista y ahorra batería",
    ),
}

/**
 * Escalas de tipografia para lectura con casco o guantes en interior mina.
 */
enum class AppFontScale(
    val displayName: String,
    val scaleMultiplier: Float,
) {
    NORMAL("Normal", 1.0f),
    GRANDE("Grande", 1.15f),
    EXTRA_GRANDE("Extra grande", 1.30f),
}

/**
 * Gestor de preferencias de tema con estado observable en Compose y persistencia local.
 */
object AppThemePreferences {
    private const val PREFS_NAME = "yachay_theme_prefs"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_FONT_SCALE = "font_scale"

    var currentTheme by mutableStateOf(AppThemeMode.AUTOMATICO)
        private set

    var currentFontScale by mutableStateOf(AppFontScale.NORMAL)
        private set

    fun initialize(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedTheme = prefs.getString(KEY_THEME_MODE, AppThemeMode.AUTOMATICO.name)
        val savedScale = prefs.getString(KEY_FONT_SCALE, AppFontScale.NORMAL.name)

        currentTheme =
            try {
                AppThemeMode.valueOf(savedTheme ?: AppThemeMode.AUTOMATICO.name)
            } catch (_: IllegalArgumentException) {
                AppThemeMode.AUTOMATICO
            }

        currentFontScale =
            try {
                AppFontScale.valueOf(savedScale ?: AppFontScale.NORMAL.name)
            } catch (_: IllegalArgumentException) {
                AppFontScale.NORMAL
            }
    }

    fun setTheme(
        context: Context,
        mode: AppThemeMode,
    ) {
        currentTheme = mode
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    fun setFontScale(
        context: Context,
        scale: AppFontScale,
    ) {
        currentFontScale = scale
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_FONT_SCALE, scale.name).apply()
    }
}
