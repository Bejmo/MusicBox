package com.musicbox.app.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.musicbox.app.player.TransitionMode
import com.musicbox.app.player.TransitionSettings
import kotlin.math.roundToInt

private val TransitionMode.label: String
    get() = when (this) {
        TransitionMode.NONE -> "Sin transición"
        TransitionMode.CROSSFADE -> "Fundido cruzado"
        TransitionMode.MIX -> "Mezcla suave"
    }

private val TransitionMode.description: String
    get() = when (this) {
        TransitionMode.NONE -> "Cada canción empieza justo al acabar la anterior."
        TransitionMode.CROSSFADE -> "El final de una canción suena a la vez que el principio de la siguiente."
        TransitionMode.MIX -> "Como el fundido cruzado, pero salta los silencios y cambia los graves de una canción a otra para que no se pisen."
    }

internal fun transitionLabel(mode: TransitionMode, seconds: Int): String =
    if (mode == TransitionMode.NONE) mode.label else "${mode.label} · $seconds s"

/** How the songs follow each other and, if they overlap, for how long. */
@Composable
internal fun TransitionSection(mode: TransitionMode, onMode: (TransitionMode) -> Unit, seconds: Int, onSeconds: (Int) -> Unit) {
    SettingsOptions(
        title = "Transición entre canciones",
        description = "Las canciones seguidas de un mismo álbum se reproducen sin transición, salvo en modo aleatorio.",
        options = TransitionMode.entries,
        current = mode,
        label = TransitionMode::label,
        onSelect = onMode,
    )
    Text(
        mode.description,
        style = MaterialTheme.typography.bodyMedium,
        color = Color.LightGray,
        modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
    )
    if (mode == TransitionMode.NONE) return
    val range = TransitionSettings.SECONDS
    Text("Duración: $seconds s", style = MaterialTheme.typography.bodyLarge)
    Slider(
        value = seconds.toFloat(),
        onValueChange = { onSeconds(it.roundToInt()) },
        valueRange = range.first.toFloat()..range.last.toFloat(),
        steps = range.last - range.first - 1,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Segundos de transición" },
    )
}
