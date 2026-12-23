package com.musicbox.app.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.musicbox.app.player.SleepTimerMode
import com.musicbox.app.ui.theme.AppAccent
import java.util.Calendar

@Composable
internal fun SleepTimerDialog(
    activeMode: SleepTimerMode,
    onDismiss: () -> Unit,
    onSetTimer: (SleepTimerMode, Long?) -> Unit,
    onCancelTimer: () -> Unit,
) {
    var durationMinutes by remember { mutableStateOf("30") }
    var hour by remember { mutableStateOf("23") }
    var minute by remember { mutableStateOf("00") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Temporizador") },
        text = {
            Column(
                Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (activeMode != SleepTimerMode.OFF) {
                    Text("Activo: ${activeTimerLabel(activeMode)}", color = AppAccent)
                }
                Text("Después de un tiempo", style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = durationMinutes,
                        onValueChange = { durationMinutes = it.filter(Char::isDigit).take(4) },
                        label = { Text("Minutos") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(onClick = {
                        val minutes = durationMinutes.toLongOrNull()?.coerceIn(1L, 1440L) ?: return@Button
                        onSetTimer(SleepTimerMode.AFTER_DURATION, System.currentTimeMillis() + minutes * 60_000L)
                    }) { Text("Iniciar") }
                }
                Text("A una hora concreta", style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = hour,
                        onValueChange = { hour = it.filter(Char::isDigit).take(2) },
                        label = { Text("Hora") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Text(":")
                    OutlinedTextField(
                        value = minute,
                        onValueChange = { minute = it.filter(Char::isDigit).take(2) },
                        label = { Text("Minuto") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(onClick = {
                        val targetHour = hour.toIntOrNull()?.takeIf { it in 0..23 } ?: return@Button
                        val targetMinute = minute.toIntOrNull()?.takeIf { it in 0..59 } ?: return@Button
                        onSetTimer(SleepTimerMode.AT_TIME, nextOccurrence(targetHour, targetMinute))
                    }) { Text("Fijar") }
                }
                Text("Al terminar", style = MaterialTheme.typography.titleSmall)
                Button(onClick = { onSetTimer(SleepTimerMode.END_OF_TRACK, null) }, modifier = Modifier.fillMaxWidth()) {
                    Text("La canción actual")
                }
                Button(onClick = { onSetTimer(SleepTimerMode.END_OF_SOURCE, null) }, modifier = Modifier.fillMaxWidth()) {
                    Text("La playlist actual")
                }
                Button(onClick = { onSetTimer(SleepTimerMode.END_OF_QUEUE, null) }, modifier = Modifier.fillMaxWidth()) {
                    Text("La cola manual")
                }
            }
        },
        confirmButton = {
            if (activeMode != SleepTimerMode.OFF) {
                TextButton(onClick = onCancelTimer) { Text("Cancelar temporizador") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } },
    )
}

/** The next time the clock shows that hour, today or tomorrow. */
private fun nextOccurrence(hour: Int, minute: Int): Long {
    val now = Calendar.getInstance()
    val target = now.clone() as Calendar
    target.set(Calendar.HOUR_OF_DAY, hour)
    target.set(Calendar.MINUTE, minute)
    target.set(Calendar.SECOND, 0)
    target.set(Calendar.MILLISECOND, 0)
    if (target.timeInMillis <= now.timeInMillis) target.add(Calendar.DAY_OF_YEAR, 1)
    return target.timeInMillis
}

private fun activeTimerLabel(mode: SleepTimerMode): String = when (mode) {
    SleepTimerMode.OFF -> "Temporizador"
    SleepTimerMode.AFTER_DURATION -> "Detención programada"
    SleepTimerMode.AT_TIME -> "Hora programada"
    SleepTimerMode.END_OF_TRACK -> "Al terminar la canción"
    SleepTimerMode.END_OF_SOURCE -> "Al terminar la playlist"
    SleepTimerMode.END_OF_QUEUE -> "Al terminar la cola"
}
