package com.musicbox.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.data.PlaylistSummary
import com.musicbox.app.ui.components.Artwork
import com.musicbox.app.ui.components.BarButton
import com.musicbox.app.ui.components.EmptyState
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.components.isLowAndWide
import com.musicbox.app.ui.library.IconCover
import com.musicbox.app.ui.library.PlaylistCover
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.theme.AppSurface

private const val SHELF_COVER_DP = 132
private const val SHORTCUT_COVER_DP = 56

/** With favorites, enough to fill the rows. */
private const val SHORTCUT_PLAYLISTS = 5
private const val SHELF_TRACKS = 15

internal data class HomeActions(
    val openFavorites: () -> Unit,
    val openPlaylist: (MusicPlaylist) -> Unit,
    val play: (MusicTrack) -> Unit,
    val timer: () -> Unit,
    val settings: () -> Unit,
)

/** Shortcuts to the playlists, and the songs listened to and added lately. */
@Composable
internal fun HomeView(
    tracks: List<MusicTrack>,
    played: List<MusicTrack>,
    playlists: List<MusicPlaylist>,
    summaries: Map<String, PlaylistSummary>,
    timerActive: Boolean,
    actions: HomeActions,
) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Inicio", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            BarButton(MusicBoxIcon.Timer, if (timerActive) "Temporizador activado" else "Temporizador", actions.timer, tint = if (timerActive) AppAccent else Color.White)
            BarButton(MusicBoxIcon.Settings, "Ajustes", actions.settings)
        }
        if (tracks.isEmpty() && playlists.isEmpty()) {
            EmptyState("Añade tu primera canción desde Descargas")
            return@Column
        }
        val shown = playlists.take(SHORTCUT_PLAYLISTS)
        val shortcuts: List<@Composable (Modifier) -> Unit> = buildList {
            add { Shortcut("Favoritos", actions.openFavorites, it) { IconCover(MusicBoxIcon.Heart, SHORTCUT_COVER_DP, highlighted = true) } }
            shown.forEach { playlist ->
                add { Shortcut(playlist.name, { actions.openPlaylist(playlist) }, it) { PlaylistCover(playlist, summaries[playlist.id], SHORTCUT_COVER_DP) } }
            }
        }
        val columns = if (isLowAndWide()) 3 else 2
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 12.dp)) {
            items(shortcuts.chunked(columns)) { row ->
                Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { shortcut -> shortcut(Modifier.weight(1f)) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (played.isNotEmpty()) item(key = "played") { Shelf("Escuchado hace poco", played, actions.play) }
            if (tracks.isNotEmpty()) item(key = "added") { Shelf("Añadido hace poco", tracks.take(SHELF_TRACKS), actions.play) }
        }
    }
}

@Composable
private fun Shortcut(title: String, onClick: () -> Unit, modifier: Modifier, cover: @Composable () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(12.dp)).background(AppSurface).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        cover()
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
        )
    }
}

@Composable
private fun Shelf(title: String, tracks: List<MusicTrack>, onPlay: (MusicTrack) -> Unit) {
    Column(Modifier.padding(top = 20.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, bottom = 10.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(tracks, key = { it.id }) { track ->
                Column(Modifier.width(SHELF_COVER_DP.dp).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Reproducir") { onPlay(track) }) {
                    Artwork(track, SHELF_COVER_DP, corner = 12.dp)
                    Text(track.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                    Text(track.artist, style = MaterialTheme.typography.bodySmall, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
