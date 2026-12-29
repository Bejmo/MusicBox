package com.musicbox.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicbox.app.data.ArtistNames
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.player.PlaybackState
import com.musicbox.app.player.RepeatMode
import com.musicbox.app.ui.components.BarButton
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.components.formatDuration
import com.musicbox.app.ui.lyrics.LyricsActions
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.theme.AppBackground
import kotlinx.coroutines.flow.StateFlow

private val VERSE_SLOT_HEIGHT = 56.sp
private val DETAIL_ROW_HEIGHT = 34.dp

/** The texts of the player are larger than those of the lists, all in the same proportion. */
private const val TEXT_SCALE = 1.16f

private fun TextStyle.enlarged() = copy(fontSize = fontSize * TEXT_SCALE, lineHeight = lineHeight * TEXT_SCALE)

/**
 * Closes the player, tells what list is playing and opens the options of the song.
 *
 * @param onSource opens that list; null when it has no screen.
 */
@Composable
internal fun PlayerTopBar(sourceName: String, onSource: (() -> Unit)?, onClose: () -> Unit, onMenu: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        BarButton(MusicBoxIcon.Expand, "Cerrar el reproductor", onClose)
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                .then(if (onSource == null) Modifier else Modifier.clickable(onClickLabel = "Abrir", role = Role.Button, onClick = onSource))
                .heightIn(min = 48.dp).semantics(mergeDescendants = true) {},
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("Reproduciendo desde", style = MaterialTheme.typography.bodySmall, color = Color.LightGray)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    sourceName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (onSource != null) MusicBoxIcon(MusicBoxIcon.Forward, tint = Color.LightGray, size = 14.dp)
            }
        }
        BarButton(MusicBoxIcon.More, "Opciones de la canción", onMenu)
    }
}

/** How to save the current song, when it is played from YouTube without being in the library. */
internal data class StreamDownload(val running: Boolean, val start: () -> Unit, val cancel: () -> Unit)

/**
 * Centered title, artists, and album with year. Always as tall, whatever the song has, so that neither the cover
 * nor the controls move. A title that does not fit in its line slides.
 */
@Composable
internal fun TrackDetails(
    track: MusicTrack,
    isFavorite: Boolean,
    onFavorite: (MusicTrack) -> Unit,
    download: StreamDownload,
    onArtist: (String) -> Unit,
    onAlbum: (String) -> Unit,
    onYear: (Int) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // As wide as the heart, to keep the title in the middle.
            Spacer(Modifier.size(48.dp))
            Box(Modifier.weight(1f).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                Text(track.title, style = MaterialTheme.typography.titleLarge.enlarged(), fontWeight = FontWeight.Bold, modifier = Modifier.basicMarquee(), maxLines = 1)
            }
            when {
                !track.isStreamed -> BarButton(
                    MusicBoxIcon.Heart,
                    if (isFavorite) "Quitar de favoritos" else "Añadir a favoritos",
                    onClick = { onFavorite(track) },
                    tint = if (isFavorite) AppAccent else Color.White,
                    size = 28.dp,
                    active = isFavorite,
                )
                download.running -> Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(38.dp), color = AppAccent, strokeWidth = 2.dp)
                    BarButton(MusicBoxIcon.Close, "Cancelar la descarga", download.cancel, size = 18.dp)
                }
                else -> BarButton(MusicBoxIcon.Downloads, "Descargar en la biblioteca", download.start, size = 28.dp)
            }
        }
        Box(Modifier.fillMaxWidth().height(DETAIL_ROW_HEIGHT), contentAlignment = Alignment.Center) {
            val style = MaterialTheme.typography.bodyLarge.enlarged()
            // Many artists scroll sideways instead of being cut, so that all can be tapped.
            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                val artists = ArtistNames.split(track.artist)
                artists.forEachIndexed { index, name ->
                    DetailLink(if (index < artists.lastIndex) "$name," else name, "Ir al artista", style, onClick = { onArtist(name) }.takeUnless { track.isStreamed })
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().height(DETAIL_ROW_HEIGHT),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val style = MaterialTheme.typography.bodyMedium.enlarged()
            val album = track.album.trim()
            if (album.isNotEmpty()) DetailLink(album, "Ir al álbum", style, Modifier.weight(1f, fill = false), { onAlbum(album) }.takeUnless { track.isStreamed })
            track.year?.let { year ->
                if (album.isNotEmpty()) Text("·", style = style, color = Color.LightGray)
                DetailLink("$year", "Ver las canciones de $year", style, onClick = { onYear(year) }.takeUnless { track.isStreamed })
            }
        }
    }
}

@Composable
private fun DetailLink(text: String, action: String, style: TextStyle, modifier: Modifier = Modifier, onClick: (() -> Unit)?) {
    Box(
        modifier.fillMaxHeight().clip(RoundedCornerShape(8.dp))
            .then(if (onClick == null) Modifier else Modifier.clickable(onClickLabel = action, role = Role.Button, onClick = onClick))
            .padding(horizontal = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = style, color = Color.LightGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Room for the verse, taken also when there is none. Scales with the text. */
@Composable
internal fun VerseSlot(modifier: Modifier = Modifier, verse: @Composable (Modifier) -> Unit) {
    val height = with(LocalDensity.current) { VERSE_SLOT_HEIGHT.toDp() }
    Box(modifier.fillMaxWidth().height(height)) { verse(Modifier.fillMaxSize()) }
}

/** Seeks only when the thumb is released. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SeekBar(track: MusicTrack, position: StateFlow<Long>, onSeek: (Long) -> Unit) {
    // Collected here so that playback progress recomposes only the bar.
    val positionMs by position.collectAsState()
    val duration = track.durationMs.coerceAtLeast(0L)
    var seeking by remember(track.id) { mutableStateOf(false) }
    var previewPosition by remember(track.id) { mutableStateOf(positionMs.toFloat()) }
    val sliderPosition = if (seeking) previewPosition else positionMs.toFloat().coerceIn(0f, duration.toFloat())
    val slider = remember(track.id, duration) { SliderState(trackRange = 0f..duration.coerceAtLeast(1L).toFloat()) }
    slider.value = sliderPosition
    Column(Modifier.fillMaxWidth()) {
        Slider(
            state = slider,
            onValueChange = {
                seeking = true
                previewPosition = it
            },
            onValueChangeFinished = {
                if (seeking) onSeek(previewPosition.toLong())
                seeking = false
            },
            enabled = duration > 0L,
            thumb = { Box(Modifier.size(14.dp).background(Color.White, CircleShape)) },
            track = { state ->
                Box(
                    Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).drawBehind {
                        drawRect(Color.White.copy(alpha = 0.25f))
                        drawRect(Color.White, size = Size(size.width * state.value / state.trackRange.endInclusive, size.height))
                    },
                )
            },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatDuration(sliderPosition.toLong()), style = MaterialTheme.typography.bodySmall.enlarged(), color = Color.LightGray)
            Text(formatDuration(duration), style = MaterialTheme.typography.bodySmall.enlarged(), color = Color.LightGray)
        }
    }
}

/** Transport buttons, alone in their row. */
@Composable
internal fun PlaybackControls(playback: PlaybackState, actions: PlayerActions, playSize: Dp = 80.dp) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        PreviousButton(actions, iconSize = 34.dp)
        Box(
            Modifier.size(playSize).clip(CircleShape).background(Color.White).clickable(onClick = actions.toggle)
                .semantics { contentDescription = playback.toggleLabel; role = Role.Button },
            contentAlignment = Alignment.Center,
        ) {
            PlayPauseIcon(playback, tint = AppBackground, size = playSize * 0.475f)
        }
        NextButton(actions, iconSize = 34.dp)
    }
}

/**
 * Shuffle and repeat sit at opposite ends of the row below the transport buttons, away from them, so they are not
 * tapped by accident. Between them, the two ways of seeing the lyrics.
 */
@Composable
internal fun SecondaryControls(
    playback: PlaybackState,
    actions: PlayerActions,
    verseAvailable: Boolean,
    verseVisible: Boolean,
    lyricsActions: LyricsActions,
) {
    val repeatMode = playback.repeatMode
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        ToggleButton(
            icon = MusicBoxIcon.Shuffle,
            label = if (playback.shuffleEnabled) "Desactivar reproducción aleatoria" else "Activar reproducción aleatoria",
            active = playback.shuffleEnabled,
            onClick = actions.toggleShuffle,
        )
        ToggleButton(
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
        ToggleButton(MusicBoxIcon.Lyrics, "Ver la letra a pantalla completa", active = false, onClick = lyricsActions.open)
        ToggleButton(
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
private fun ToggleButton(icon: MusicBoxIcon, label: String, active: Boolean, enabled: Boolean = true, onClick: () -> Unit) =
    BarButton(icon, label, onClick, tint = if (active) AppAccent else Color.LightGray, size = 25.dp, enabled = enabled)
