package com.musicbox.app.ui.search

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.musicbox.app.download.DownloadRequest
import com.musicbox.app.download.RequestStatus
import com.musicbox.app.ui.components.Artwork
import com.musicbox.app.ui.components.BarButton
import com.musicbox.app.ui.components.MusicBoxIcon
import com.musicbox.app.ui.library.CoverRow
import com.musicbox.app.ui.theme.AppAccent
import com.musicbox.app.youtube.YouTubeResult
import kotlin.math.roundToInt

/** How a download goes, in words. */
internal fun downloadStatus(request: DownloadRequest): String {
    val progress = request.takeIf { !it.isPlaylist }?.tracks?.firstOrNull()?.progress
    return when (request.status) {
        RequestStatus.RUNNING -> listOfNotNull("Descargando", progress?.let { "${(it * 100).roundToInt()} %" }).joinToString(" · ")
        RequestStatus.WAITING -> "En la cola de descargas"
        RequestStatus.POSTPONED -> "Descarga pospuesta"
        RequestStatus.FAILED -> if (request.isPlaylist) "Hay canciones sin descargar" else "No se ha podido descargar"
    }
}

/** What the second line says of a result: how its download goes, or else what it is. */
internal fun resultSubtitle(result: YouTubeResult, saved: Boolean, request: DownloadRequest?): String = request?.let(::downloadStatus)
    ?: (if (saved) listOf("En tu biblioteca", result.detail) else listOf(result.listType, result.author, result.detail))
        .filter { it.isNotBlank() }.joinToString(" · ")

/**
 * A song or list of YouTube, with the button that downloads it or cancels its download.
 *
 * @param saved it is in the library, so there is nothing to download.
 * @param opening its songs are being read, to play them.
 */
@Composable
internal fun YouTubeResultRow(
    result: YouTubeResult,
    request: DownloadRequest?,
    saved: Boolean,
    isCurrent: Boolean,
    opening: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CoverRow(
        title = result.title,
        subtitle = resultSubtitle(result, saved, request),
        onClick = onClick,
        onLongClick = onLongClick,
        highlighted = isCurrent,
        modifier = modifier,
        subtitleIcon = MusicBoxIcon.YouTubePlaylist.takeIf { result.isPlaylist },
        cover = { Artwork(result.toStreamedTrack(), 60) },
    ) {
        if (opening) {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(22.dp), color = AppAccent, strokeWidth = 2.dp) }
        }
        when {
            request != null && request.status != RequestStatus.FAILED ->
                BarButton(MusicBoxIcon.Close, "Cancelar la descarga de ${result.title}", onCancel, tint = Color.LightGray, size = 20.dp)
            request != null -> BarButton(MusicBoxIcon.Refresh, "Volver a descargar ${result.title}", onDownload, tint = AppAccent)
            !saved -> BarButton(MusicBoxIcon.Downloads, "Descargar ${result.title}", onDownload, tint = AppAccent)
        }
    }
}
