package com.yachay.app.ui.subjects

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.yachay.app.container
import com.yachay.app.data.ScheduleSlot
import com.yachay.app.reminders.ClassReminders
import com.yachay.app.ui.components.IosActionRow
import com.yachay.app.ui.components.IosAlert
import com.yachay.app.ui.components.IosAlertButton
import com.yachay.app.ui.components.IosGroup
import com.yachay.app.ui.components.IosIconBadge
import com.yachay.app.ui.components.IosRow
import com.yachay.app.ui.components.IosSegmented
import com.yachay.app.ui.components.iosPalette
import kotlinx.coroutines.launch

private val DAYS = listOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom")
private val DAY_NAMES = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")

fun slotLabel(slot: ScheduleSlot): String = "%s %d:%02d".format(DAY_NAMES[slot.dayOfWeek - 1], slot.startMinute / 60, slot.startMinute % 60)

/**
 * El horario de la materia. Un minuto antes de cada clase llega un aviso con el botón "Grabar
 * ahora", que abre la app ya grabando esta materia.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleSection(subjectId: Long) {
    val context = LocalContext.current
    val container = context.container
    val slots by container.db.schedule().observeBySubject(subjectId).collectAsState(initial = emptyList())
    var adding by remember { mutableStateOf(false) }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    fun reschedule() = container.scope.launch { ClassReminders.scheduleNext(context) }

    IosGroup(
        header = "Horario",
        footer = "Te avisamos un minuto antes de cada clase con un botón para grabar. Android no deja prender el micrófono sin que toques el aviso.",
        dividerInset = ROW_TEXT_INSET,
    ) {
        slots.forEach { slot ->
            IosRow(
                slotLabel(slot),
                leading = { IosIconBadge(Icons.Filled.Alarm, Color(0xFFFF9500)) },
                trailing = {
                    IconButton(onClick = {
                        container.scope.launch {
                            container.db.schedule().delete(slot.id)
                            ClassReminders.scheduleNext(context)
                        }
                    }) { Icon(Icons.Filled.Delete, contentDescription = "Quitar del horario", tint = iosPalette().secondaryLabel) }
                },
            )
        }
        IosActionRow("Agregar día y hora", onClick = { adding = true })
    }
    if (adding) {
        var day by remember { mutableIntStateOf(0) }
        val time = rememberTimePickerState(initialHour = 8, initialMinute = 0, is24Hour = true)
        IosAlert(
            title = "Agregar al horario",
            message = null,
            confirm =
                IosAlertButton("Agregar", onClick = {
                    adding = false
                    container.scope.launch {
                        container.db.schedule().insert(ScheduleSlot(subjectId = subjectId, dayOfWeek = day + 1, startMinute = time.hour * 60 + time.minute))
                        ClassReminders.scheduleNext(context)
                    }
                    if (Build.VERSION.SDK_INT >= 33) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                }),
            onDismiss = { adding = false },
        ) {
            Column {
                IosSegmented(DAYS, day, { day = it })
                TimeInput(state = time, modifier = Modifier.padding(top = 12.dp))
            }
        }
    }
}
