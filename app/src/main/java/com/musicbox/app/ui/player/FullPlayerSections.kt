package com.musicbox.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.player.PlaybackState
import com.musicbox.app.player.RepeatMode
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.components.TransportButton
import com.musicbox.app.ui.components.formatDuration
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.theme.AppSurface

@Composable
internal fun TrackDetails(track: MusicTrack, isFavorite: Boolean, onFavorite: (MusicTrack) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(track.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(track.artist, style = MaterialTheme.typography.titleMedium, color = Color.LightGray, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), textAlign = TextAlign.Center)
        Text(track.album, style = MaterialTheme.typography.bodyLarge, color = Color.LightGray, modifier = Modifier.fillMaxWidth().padding(top = 18.dp), textAlign = TextAlign.Center)
        track.year?.let { Text(it.toString(), style = MaterialTheme.typography.bodyMedium, color = Color.Gray, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }
        val tint = if (isFavorite) AppAccent else Color.LightGray
        Row(
            Modifier.padding(top = 12.dp).clip(CircleShape)
                .background(if (isFavorite) AppAccent.copy(alpha = 0.22f) else AppSurface)
                .clickable { onFavorite(track) }
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MusicBoxIcon(MusicBoxIcon.Bookmark, tint = tint, active = isFavorite, size = 22.dp)
            Text(if (isFavorite) "En favoritos" else "Añadir a favoritos", color = tint)
        }
    }
}

/** Seeks only when the thumb is released. */
@Composable
internal fun SeekBar(track: MusicTrack, positionMs: Long, onSeek: (Long) -> Unit) {
    val duration = track.durationMs.coerceAtLeast(0L)
    var seeking by remember(track.id) { mutableStateOf(false) }
    var previewPosition by remember(track.id) { mutableStateOf(positionMs.toFloat()) }
    val sliderPosition = if (seeking) previewPosition else positionMs.toFloat().coerceIn(0f, duration.toFloat())
    Column(Modifier.fillMaxWidth()) {
        Slider(
            value = sliderPosition,
            onValueChange = {
                seeking = true
                previewPosition = it
            },
            onValueChangeFinished = {
                if (seeking) onSeek(previewPosition.toLong())
                seeking = false
            },
            valueRange = 0f..duration.coerceAtLeast(1L).toFloat(),
            enabled = duration > 0L,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatDuration(sliderPosition.toLong()), style = MaterialTheme.typography.bodySmall, color = Color.LightGray)
            Text(formatDuration(duration), style = MaterialTheme.typography.bodySmall, color = Color.LightGray)
        }
    }
}

@Composable
internal fun PlaybackControls(playback: PlaybackState, compact: Boolean, actions: PlayerActions) {
    val shuffle = playback.shuffleEnabled
    val repeatMode = playback.repeatMode
    // The bottom margin raises the controls so the thumb reaches them.
    Row(
        modifier = Modifier.padding(bottom = if (compact) 0.dp else 40.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PlaybackModeButton(
            icon = MusicBoxIcon.Shuffle,
            label = if (shuffle) "Desactivar reproducción aleatoria" else "Activar reproducción aleatoria",
            active = shuffle,
            onClick = actions.toggleShuffle,
        )
        TransportButton(MusicBoxIcon.Previous, "Canción anterior", actions.previous)
        Box(
            Modifier.size(84.dp).clip(CircleShape).background(AppAccent).clickable(onClick = actions.toggle)
                .semantics { contentDescription = if (playback.isPlaying) "Pausar" else "Reproducir"; role = Role.Button },
            contentAlignment = Alignment.Center,
        ) {
            MusicBoxIcon(if (playback.isPlaying) MusicBoxIcon.Pause else MusicBoxIcon.Play, tint = Color.White, size = 38.dp)
        }
        TransportButton(MusicBoxIcon.Next, "Siguiente canción", actions.next)
        PlaybackModeButton(
            icon = if (repeatMode == RepeatMode.ONE) MusicBoxIcon.RepeatOne else MusicBoxIcon.Repeat,
            label = when (repeatMode) {
                RepeatMode.OFF -> "Repetición desactivada; cambiar a repetir playlist"
                RepeatMode.ALL -> "Repetir playlist; cambiar a repetir canción"
                RepeatMode.ONE -> "Repetir canción; desactivar repetición"
            },
            active = repeatMode != RepeatMode.OFF,
            onClick = actions.cycleRepeat,
        )
    }
}

@Composable
private fun PlaybackModeButton(icon: MusicBoxIcon, label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(if (active) AppAccent.copy(alpha = 0.24f) else Color.Transparent)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        MusicBoxIcon(icon, tint = if (active) AppAccent else Color.LightGray, size = 26.dp, active = active)
    }
}
