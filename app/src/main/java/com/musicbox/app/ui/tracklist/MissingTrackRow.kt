package com.musicbox.app.ui.tracklist

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import com.musicbox.app.data.MissingTrack
import com.musicbox.app.download.DownloadRequest
import com.musicbox.app.download.RequestStatus
import com.musicbox.app.ui.components.BarButton
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.library.IconCover
import com.musicbox.app.ui.search.downloadStatus
import com.musicbox.app.ui.theme.AppAccent

/**
 * The place of a song that is not in the library. Tapping it looks for the song.
 *
 * @param request the download of the song chosen for this place.
 * @param onRemove null if it cannot be taken out of the playlist.
 * @param enabled false while the list is used for something else, like selecting songs.
 */
@Composable
internal fun MissingTrackRow(
    missing: MissingTrack,
    request: DownloadRequest?,
    enabled: Boolean,
    dragging: Boolean,
    onFind: () -> Unit,
    onCancelDownload: (DownloadRequest) -> Unit,
    onRemove: (() -> Unit)?,
    modifier: Modifier = Modifier,
    reorderHandle: (@Composable () -> Unit)? = null,
) {
    val downloading = request?.takeIf { it.status != RequestStatus.FAILED }
    Row(
        modifier.fillMaxWidth().clip(ROW_SHAPE).background(if (dragging) AppAccent.copy(alpha = 0.4f) else Color.Transparent)
            .clickable(enabled = enabled && downloading == null, onClickLabel = "Buscar la canción", onClick = onFind)
            .heightIn(min = TRACK_ROW_HEIGHT)
            .padding(start = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        reorderHandle?.invoke()
        IconCover(if (downloading == null) MusicBoxIcon.Search else MusicBoxIcon.Downloads)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                missing.title,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp),
                color = Color.Gray,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOf(request?.let(::downloadStatus) ?: "No la tienes", missing.artist).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.Gray,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (enabled && (downloading != null || onRemove != null)) {
            BarButton(
                MusicBoxIcon.Close,
                if (downloading != null) "Cancelar la descarga de ${missing.title}" else "Quitar ${missing.title} de la playlist",
                onClick = { if (downloading != null) onCancelDownload(downloading) else onRemove?.invoke() },
                modifier = Modifier.width(40.dp),
                tint = Color.Gray,
                size = 20.dp,
            )
        }
    }
}
