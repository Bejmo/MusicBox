package com.musicbox.app.ui.tracklist

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.musicbox.app.data.MusicTrack
import com.musicbox.app.ui.components.Artwork
import com.musicbox.app.ui.components.BarButton
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.components.formatTotalDuration
import com.musicbox.app.ui.components.isLowAndWide
import com.musicbox.app.ui.components.songCount
import com.musicbox.app.ui.components.totalDurationMs
import com.musicbox.app.ui.library.IconCover
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.ui.theme.AppBackground
import com.musicbox.app.ui.theme.AppOnAccent

private const val HEADER_COVER_DP = 172
private const val LOW_HEADER_COVER_DP = 124

/**
 * Cover, name, totals and buttons of a playlist, the favorites, an artist or an album, over the color of the
 * cover. [buttons] go at the start of their row.
 */
@Composable
internal fun TrackListHeader(
    title: String,
    mode: TrackListMode,
    tracks: List<MusicTrack>,
    cover: MusicTrack?,
    color: State<Color>,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    canPlay: Boolean,
    sourceName: String? = null,
    missingCount: Int = 0,
    sizeBytes: Long = 0L,
    buttons: @Composable RowScope.() -> Unit,
) {
    val duration = remember(tracks) { totalDurationMs(tracks) }
    val synced = mode == TrackListMode.SYNCED_PLAYLIST
    val low = isLowAndWide()
    val coverSize = if (low) LOW_HEADER_COVER_DP else HEADER_COVER_DP
    val coverContent: @Composable () -> Unit = {
        when {
            cover != null -> Artwork(cover, coverSize, corner = 16.dp)
            mode == TrackListMode.FAVORITES -> IconCover(MusicBoxIcon.Heart, coverSize, highlighted = true)
            else -> IconCover(if (synced) MusicBoxIcon.YouTubePlaylist else MusicBoxIcon.Playlist, coverSize)
        }
    }
    val details: @Composable () -> Unit = {
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Row(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (synced) MusicBoxIcon(MusicBoxIcon.YouTubePlaylist, tint = Color.LightGray, size = 16.dp)
            Text(
                listOfNotNull(
                    sourceName,
                    songCount(tracks.size),
                    formatTotalDuration(duration).takeIf { duration > 0L },
                    Formatter.formatShortFileSize(LocalContext.current, sizeBytes).takeIf { sizeBytes > 0L },
                    (if (missingCount == 1) "falta 1" else "faltan $missingCount").takeIf { missingCount > 0 },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.LightGray,
            )
        }
        Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            buttons()
            Spacer(Modifier.weight(1f))
            ListPlayButtons(canPlay, onPlay, onShuffle, playSize = 56.dp)
        }
    }
    val background = Modifier.fillMaxWidth().drawBehind { drawRect(Brush.verticalGradient(listOf(color.value, AppBackground))) }
    if (low) {
        Row(background.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            coverContent()
            Column(Modifier.weight(1f)) { details() }
        }
    } else {
        Column(background) {
            Box(Modifier.fillMaxWidth().padding(bottom = 14.dp), contentAlignment = Alignment.Center) { coverContent() }
            details()
        }
    }
}

/** How the library is sorted, and its play buttons. */
@Composable
internal fun LibraryControls(label: String, canPlay: Boolean, onSort: () -> Unit, onPlay: () -> Unit, onShuffle: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            Row(
                Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Ordenar o agrupar", role = Role.Button, onClick = onSort)
                    .heightIn(min = 48.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MusicBoxIcon(MusicBoxIcon.Sort, tint = Color.LightGray, size = 20.dp)
                Text(label, style = MaterialTheme.typography.labelLarge, color = Color.LightGray, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        ListPlayButtons(canPlay, onPlay, onShuffle, playSize = 48.dp)
    }
}

@Composable
private fun ListPlayButtons(canPlay: Boolean, onPlay: () -> Unit, onShuffle: () -> Unit, playSize: Dp) {
    BarButton(MusicBoxIcon.Shuffle, "Reproducir en orden aleatorio", onShuffle, tint = AppAccent, enabled = canPlay)
    Box(
        Modifier.padding(start = 4.dp).size(playSize).clip(CircleShape).background(if (canPlay) AppAccent else AppAccent.copy(alpha = 0.3f))
            .clickable(enabled = canPlay, onClick = onPlay)
            .semantics { contentDescription = "Reproducir todo"; role = Role.Button },
        contentAlignment = Alignment.Center,
    ) {
        MusicBoxIcon(MusicBoxIcon.Play, tint = AppOnAccent, size = playSize * 0.5f)
    }
}
