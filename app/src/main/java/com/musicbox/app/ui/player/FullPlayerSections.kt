package com.musicbox.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.player.PlaybackState
import com.musicbox.app.player.RepeatMode
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.components.TransportButton
import com.musicbox.app.ui.components.formatDuration
import com.musicbox.app.ui.lyrics.LyricsActions
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.theme.AppSurface
import kotlinx.coroutines.flow.StateFlow

/** Room for the verse. Scales with the text. */
private val VERSE_SLOT_HEIGHT = 56.sp

/** The texts of the player are larger than those of the lists, all in the same proportion. */
private const val TEXT_SCALE = 1.16f

private fun TextStyle.enlarged() = copy(fontSize = fontSize * TEXT_SCALE, lineHeight = lineHeight * TEXT_SCALE)

/**
 * Always as tall, whatever the title and with the verse or without it, so that neither the cover
 * nor the controls move. A title that does not fit in its line slides.
 */
@Composable
internal fun TrackDetails(
    track: MusicTrack,
    verse: @Composable (Modifier) -> Unit,
) {
    val verseSlotHeight = with(LocalDensity.current) { VERSE_SLOT_HEIGHT.toDp() }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(track.title, style = MaterialTheme.typography.headlineSmall.enlarged(), modifier = Modifier.fillMaxWidth().basicMarquee(), textAlign = TextAlign.Center, maxLines = 1)
        Text(track.artist, style = MaterialTheme.typography.titleMedium.enlarged(), color = Color.LightGray, modifier = Modifier.fillMaxWidth().padding(top = 6.dp), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
        // One line for album and year leaves the cover more height.
        val release = listOfNotNull(track.album.ifBlank { null }, track.year?.toString()).joinToString(" · ")
        Text(release, style = MaterialTheme.typography.bodyMedium.enlarged(), color = Color.LightGray, modifier = Modifier.fillMaxWidth().padding(top = 4.dp), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.fillMaxWidth().padding(top = 12.dp).height(verseSlotHeight)) { verse(Modifier.fillMaxSize()) }
    }
}

/** Favorite and the two ways of seeing the lyrics. */
@Composable
internal fun TrackButtons(
    track: MusicTrack,
    isFavorite: Boolean,
    onFavorite: (MusicTrack) -> Unit,
    verseAvailable: Boolean,
    verseVisible: Boolean,
    lyricsActions: LyricsActions,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        DetailButton(
            icon = MusicBoxIcon.Heart,
            label = if (isFavorite) "Quitar de favoritos" else "Añadir a favoritos",
            active = isFavorite,
            onClick = { onFavorite(track) },
        )
        DetailButton(
            icon = MusicBoxIcon.Verse,
            label = when {
                !verseAvailable -> "Esta canción no tiene letra sincronizada"
                verseVisible -> "Ocultar el verso actual"
                else -> "Mostrar el verso actual"
            },
            active = verseVisible && verseAvailable,
            enabled = verseAvailable,
            onClick = lyricsActions.toggleVerse,
        )
        DetailButton(MusicBoxIcon.Lyrics, "Ver la letra a pantalla completa", active = false, onClick = lyricsActions.open)
    }
}

@Composable
private fun DetailButton(icon: MusicBoxIcon, label: String, active: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val tint = if (active) AppAccent else Color.LightGray
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .background(if (active) AppAccent.copy(alpha = 0.22f) else AppSurface)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = label; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        MusicBoxIcon(icon, tint = if (enabled) tint else tint.copy(alpha = 0.3f), active = active, size = 28.dp)
    }
}

/** Seeks only when the thumb is released. */
@Composable
internal fun SeekBar(track: MusicTrack, position: StateFlow<Long>, onSeek: (Long) -> Unit) {
    // Collected here so that playback progress recomposes only the bar.
    val positionMs by position.collectAsState()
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
            Text(formatDuration(sliderPosition.toLong()), style = MaterialTheme.typography.bodySmall.enlarged(), color = Color.LightGray)
            Text(formatDuration(duration), style = MaterialTheme.typography.bodySmall.enlarged(), color = Color.LightGray)
        }
    }
}

/**
 * Transport buttons alone in their row. Shuffle and repeat sit below at opposite ends, away from
 * them, so they are not tapped by accident, with [trackButtons] in the middle.
 */
@Composable
internal fun PlaybackControls(playback: PlaybackState, actions: PlayerActions, trackButtons: @Composable () -> Unit) {
    val shuffle = playback.shuffleEnabled
    val repeatMode = playback.repeatMode
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        TransportButton(MusicBoxIcon.Previous, "Canción anterior", actions.previous, iconSize = 33.dp)
        Box(
            Modifier.size(90.dp).clip(CircleShape).background(AppAccent).clickable(onClick = actions.toggle)
                .semantics { contentDescription = if (playback.isPlaying) "Pausar" else "Reproducir"; role = Role.Button },
            contentAlignment = Alignment.Center,
        ) {
            MusicBoxIcon(if (playback.isPlaying) MusicBoxIcon.Pause else MusicBoxIcon.Play, tint = Color.White, size = 41.dp)
        }
        TransportButton(MusicBoxIcon.Next, "Siguiente canción", actions.next, iconSize = 33.dp)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        PlaybackModeButton(
            icon = MusicBoxIcon.Shuffle,
            label = if (shuffle) "Desactivar reproducción aleatoria" else "Activar reproducción aleatoria",
            active = shuffle,
            onClick = actions.toggleShuffle,
        )
        trackButtons()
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
