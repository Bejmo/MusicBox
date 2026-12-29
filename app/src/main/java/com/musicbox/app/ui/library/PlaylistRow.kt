package com.musicbox.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicbox.app.data.MusicPlaylist
import com.musicbox.app.data.PlaylistSummary
import com.musicbox.app.ui.components.Artwork
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.components.songCount
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.theme.AppOnAccent

/** A row with a cover and two lines, for playlists, artists and albums. */
@Composable
internal fun CoverRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitleIcon: MusicBoxIcon? = null,
    onLongClick: (() -> Unit)? = null,
    highlighted: Boolean = false,
    cover: @Composable () -> Unit,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).combinedClickable(onLongClick = onLongClick, onClick = onClick).heightIn(min = 72.dp)
            .padding(start = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        cover()
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp), color = if (highlighted) AppAccent else Color.Unspecified, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    subtitleIcon?.let { MusicBoxIcon(it, tint = Color.Gray, size = 15.dp) }
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        trailing()
    }
}

/** Stands for a cover where there is none. */
@Composable
internal fun IconCover(icon: MusicBoxIcon, sizeDp: Int = 60, highlighted: Boolean = false) {
    Box(
        Modifier.size(sizeDp.dp).clip(RoundedCornerShape(12.dp)).background(if (highlighted) AppAccent else Color.White.copy(alpha = 0.09f)),
        contentAlignment = Alignment.Center,
    ) {
        MusicBoxIcon(icon, tint = if (highlighted) AppOnAccent else AppAccent, size = (sizeDp * 0.45f).dp, active = highlighted)
    }
}

@Composable
internal fun PlaylistCover(playlist: MusicPlaylist, summary: PlaylistSummary?, sizeDp: Int = 60) {
    val cover = playlist.customCover ?: summary?.cover
    if (cover != null) Artwork(cover, sizeDp, corner = 12.dp) else IconCover(playlistIcon(playlist), sizeDp)
}

internal fun playlistIcon(playlist: MusicPlaylist): MusicBoxIcon =
    if (playlist.sourcePlaylistId != null) MusicBoxIcon.YouTubePlaylist else MusicBoxIcon.Playlist

internal fun playlistSubtitle(playlist: MusicPlaylist, summary: PlaylistSummary?): String {
    val count = songCount(summary?.count ?: 0)
    return listOfNotNull(playlist.sourceName, count).joinToString(" · ")
}
