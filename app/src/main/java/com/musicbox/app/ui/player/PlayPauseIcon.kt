package com.musicbox.app.ui.player

import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.musicbox.app.player.PlaybackState
import com.musicbox.app.ui.components.MusicBoxIcon

/** What tapping the main button does. */
internal val PlaybackState.toggleLabel: String
    get() = when {
        isLoading -> "Cargando; pausar"
        isPlaying -> "Pausar"
        else -> "Reproducir"
    }

/** Inside of the main button. It turns while a song of YouTube is on its way. */
@Composable
internal fun PlayPauseIcon(playback: PlaybackState, tint: Color, size: Dp) {
    if (playback.isLoading) {
        CircularProgressIndicator(Modifier.size(size), color = tint, strokeWidth = size / 10)
    } else {
        MusicBoxIcon(if (playback.isPlaying) MusicBoxIcon.Pause else MusicBoxIcon.Play, tint = tint, size = size)
    }
}
