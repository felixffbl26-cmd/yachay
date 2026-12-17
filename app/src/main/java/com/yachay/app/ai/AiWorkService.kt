package com.yachay.app.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.yachay.app.MainActivity
import com.yachay.app.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Mantiene viva la app mientras la IA escribe (apuntes de una clase larga pueden tardar varios
 * minutos). Sin esto, al apagar la pantalla Android congela el trabajo a la mitad.
 *
 * Se prende sola con el primer trabajo de IA y se apaga cuando no queda ninguno.
 */
class AiWorkService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null
    private var listening = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(status.value), type)
        if (wakeLock == null) {
            wakeLock =
                (getSystemService(Context.POWER_SERVICE) as PowerManager)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "yachay:ia")
                    .apply { acquire(2 * 60 * 60 * 1000L) }
        }
        if (!listening) {
            listening = true
            updater = { text ->
                if (text == null) {
                    stopSelf()
                } else {
                    getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(text))
                }
            }
        }
        // El trabajo pudo terminar antes de que el servicio llegara a prenderse.
        if (status.value == null) stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        updater = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        super.onDestroy()
    }

    private fun notification(text: String?): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "IA trabajando", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Yachay está escribiendo")
            .setContentText(text ?: "La IA está trabajando…")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .build()
    }

    companion object {
        private const val CHANNEL = "ia"
        private const val NOTIFICATION_ID = 42

        private val status = MutableStateFlow<String?>(null)
        val current: StateFlow<String?> = status.asStateFlow()

        @Volatile private var updater: ((String?) -> Unit)? = null
        private var active = 0

        /** Avisa que empezó un trabajo de IA: prende el servicio si estaba apagado. */
        @Synchronized
        fun begin(
            context: Context,
            text: String,
        ) {
            active++
            status.value = text
            if (active == 1) {
                runCatching { context.startForegroundService(Intent(context, AiWorkService::class.java)) }
            } else {
                updater?.invoke(text)
            }
        }

        /** Cambia el texto de la notificación ("Parte 2 de 6"). */
        fun progress(text: String) {
            status.value = text
            updater?.invoke(text)
        }

        @Synchronized
        fun end() {
            active = (active - 1).coerceAtLeast(0)
            if (active == 0) {
                status.value = null
                updater?.invoke(null)
            }
        }
    }
}
