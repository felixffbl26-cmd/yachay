package com.yachay.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.yachay.app.reminders.ClassReminders
import com.yachay.app.ui.YachayNavHost
import com.yachay.app.ui.theme.AppThemePreferences
import com.yachay.app.ui.theme.YachayTheme
import kotlinx.coroutines.flow.MutableStateFlow

/** Pedidos que llegan de afuera (el aviso del horario): "grabar esta materia". */
object LaunchRequests {
    val recordSubject = MutableStateFlow<Long?>(null)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handle(intent)
        setContent {
            YachayTheme(themeMode = AppThemePreferences.currentTheme) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    YachayNavHost()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        val subject = intent?.getLongExtra(ClassReminders.EXTRA_RECORD_SUBJECT, -1L) ?: -1L
        if (subject >= 0) {
            LaunchRequests.recordSubject.value = subject
            intent?.removeExtra(ClassReminders.EXTRA_RECORD_SUBJECT)
        }
    }
}
