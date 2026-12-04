package com.yachay.app.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.yachay.app.MainActivity
import com.yachay.app.R
import com.yachay.app.container
import com.yachay.app.data.ScheduleSlot
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * Avisos del horario: un minuto antes de cada clase llega una notificación "Empieza Cálculo II"
 * con un botón que abre la app y empieza a grabar con la materia correcta.
 *
 * No graba sola: desde Android 14 una app no puede prender el micrófono sin que el usuario la
 * abra. Por eso el aviso es un toque y no una grabación automática.
 */
object ClassReminders {
    const val EXTRA_RECORD_SUBJECT = "yachay.record_subject"
    private const val CHANNEL = "horario"
    private const val EXTRA_SLOT = "slot"

    /** Programa una sola alarma: la de la próxima clase del horario. */
    suspend fun scheduleNext(context: Context) {
        val slots = context.container.db.schedule().all()
        val alarms = context.getSystemService(AlarmManager::class.java)
        val pending = pendingAlarm(context, null)
        alarms.cancel(pending)
        val now = LocalDateTime.now()
        val next = slots.minByOrNull { nextTime(it, now) } ?: return
        val at = nextTime(next, now).minusMinutes(1).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        // Inexacta a propósito: no pide el permiso de alarmas exactas y llega con uno o dos minutos de margen.
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pendingAlarm(context, next.id))
    }

    fun nextTime(
        slot: ScheduleSlot,
        now: LocalDateTime,
    ): LocalDateTime {
        val day = DayOfWeek.of(slot.dayOfWeek)
        var t = now.with(TemporalAdjusters.nextOrSame(day)).withHour(slot.startMinute / 60).withMinute(slot.startMinute % 60).withSecond(0).withNano(0)
        if (!t.minusMinutes(1).isAfter(now)) t = t.plusWeeks(1)
        return t
    }

    private fun pendingAlarm(
        context: Context,
        slotId: Long?,
    ): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, AlarmReceiver::class.java).apply { if (slotId != null) putExtra(EXTRA_SLOT, slotId) },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    internal fun notify(
        context: Context,
        subjectId: Long,
        subjectName: String,
    ) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Horario de clases", NotificationManager.IMPORTANCE_HIGH))
        val open =
            PendingIntent.getActivity(
                context,
                subjectId.toInt(),
                Intent(context, MainActivity::class.java).putExtra(EXTRA_RECORD_SUBJECT, subjectId).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val notification =
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_mic)
                .setContentTitle("Empieza $subjectName")
                .setContentText("Toca para grabar la clase.")
                .setContentIntent(open)
                .addAction(R.drawable.ic_stat_mic, "Grabar ahora", open)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
        manager.notify(subjectId.toInt() + 1000, notification)
    }

    class AlarmReceiver : BroadcastReceiver() {
        override fun onReceive(
            context: Context,
            intent: Intent,
        ) {
            val slotId = intent.getLongExtra(EXTRA_SLOT, -1)
            val result = goAsync()
            val container = context.container
            container.scope.launch {
                try {
                    container.db.schedule().all().firstOrNull { it.id == slotId }?.let { slot ->
                        container.db.subjects().get(slot.subjectId)?.let { notify(context, it.id, it.name) }
                    }
                    scheduleNext(context)
                } finally {
                    result.finish()
                }
            }
        }
    }

    /** Al prender el teléfono las alarmas se borran: se vuelve a programar la próxima. */
    class BootReceiver : BroadcastReceiver() {
        override fun onReceive(
            context: Context,
            intent: Intent,
        ) {
            if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
            val result = goAsync()
            context.container.scope.launch {
                try {
                    scheduleNext(context)
                } finally {
                    result.finish()
                }
            }
        }
    }
}
