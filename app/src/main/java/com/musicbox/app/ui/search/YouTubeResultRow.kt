package com.musicbox.app.ui.search

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.musicbox.app.download.DownloadRequest
import com.musicbox.app.download.RequestStatus
import com.musicbox.app.ui.components.Artwork
import com.musicbox.app.ui.components.BarButton
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.downloads.coverTrack
import com.musicbox.app.ui.library.CoverRow
import com.musicbox.app.ui.library.IconCover
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.youtube.YouTubeResult
import kotlin.math.roundToInt

/** What the second line says of a result: how its download goes, or else what it is. */
internal fun resultSubtitle(result: YouTubeResult, saved: Boolean, request: DownloadRequest?): String {
    val progress = request?.takeIf { !it.isPlaylist }?.tracks?.firstOrNull()?.progress
    return when (request?.status) {
        RequestStatus.RUNNING -> listOfNotNull("Descargando", progress?.let { "${(it * 100).roundToInt()} %" }).joinToString(" · ")
        RequestStatus.WAITING -> "En la cola de descargas"
        RequestStatus.POSTPONED -> "Descarga pospuesta"
        RequestStatus.FAILED -> if (result.isPlaylist) "Hay canciones sin descargar" else "No se ha podido descargar"
        null -> listOf(
            if (saved) "En tu biblioteca" else if (result.isPlaylist) "Playlist" else result.author,
            result.length,
        ).filter { it.isNotBlank() }.joinToString(" · ")
    }
}

/**
 * A video or playlist of YouTube, with the button that downloads it or cancels its download.
 *
 * @param onOpen plays or opens what is already in the library; null when it is not there.
 */
@Composable
internal fun YouTubeResultRow(
    result: YouTubeResult,
    request: DownloadRequest?,
    onOpen: (() -> Unit)?,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stoppable = request != null && request.status != RequestStatus.FAILED
    CoverRow(
        title = result.title,
        subtitle = resultSubtitle(result, saved = onOpen != null, request),
        onClick = { if (onOpen != null) onOpen() else if (!stoppable) onDownload() },
        modifier = modifier,
        subtitleIcon = MusicBoxIcon.YouTubePlaylist.takeIf { result.isPlaylist },
        cover = { if (result.coverId == null) IconCover(MusicBoxIcon.YouTubePlaylist) else Artwork(coverTrack(result.coverId, result.title), 60) },
    ) {
        when {
            stoppable -> BarButton(MusicBoxIcon.Close, "Cancelar la descarga de ${result.title}", onCancel, tint = Color.LightGray, size = 20.dp)
            request != null -> BarButton(MusicBoxIcon.Refresh, "Volver a descargar ${result.title}", onDownload, tint = AppAccent)
            onOpen == null -> BarButton(MusicBoxIcon.Downloads, "Descargar ${result.title}", onDownload, tint = AppAccent)
        }
    }
}
