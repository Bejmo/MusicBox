package com.musicbox.app.ui.tracklist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.ui.components.Artwork
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.components.formatTotalDuration
import com.musicbox.app.ui.components.songCount
import com.musicbox.app.ui.components.totalDurationMs

/** Cover, totals and play buttons of a playlist or the favorites. [tracks] must not be empty. */
@Composable
internal fun TrackListHeader(tracks: List<MusicTrack>, canPlay: Boolean, onPlay: () -> Unit, onShuffle: () -> Unit) {
    val cover = remember(tracks) { tracks.firstOrNull { it.artworkUri != null } ?: tracks.first() }
    val duration = remember(tracks) { totalDurationMs(tracks) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Artwork(cover, 112)
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text(songCount(tracks.size), style = MaterialTheme.typography.titleLarge)
                if (duration > 0L) Text(formatTotalDuration(duration), style = MaterialTheme.typography.bodyLarge, color = Color.LightGray)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onPlay, enabled = canPlay, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                MusicBoxIcon(MusicBoxIcon.Play, tint = if (canPlay) Color.White else Color.Gray, size = 20.dp)
                Text("Reproducir", modifier = Modifier.padding(start = 8.dp), maxLines = 1)
            }
            FilledTonalButton(onClick = onShuffle, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                MusicBoxIcon(MusicBoxIcon.Shuffle, size = 20.dp)
                Text("Aleatorio", modifier = Modifier.padding(start = 8.dp), maxLines = 1)
            }
        }
    }
}
