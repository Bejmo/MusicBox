package com.musicbox.app.ui.search

import com.musicbox.app.download.DownloadQueueItem
import com.musicbox.app.download.DownloadRequest
import com.musicbox.app.download.RequestStatus
import com.musicbox.app.youtube.YouTubeResult
import org.junit.Assert.assertEquals
import org.junit.Test

class ResultSubtitleTest {
    private val song = YouTubeResult("Mw2cy_7rWF0", "Copenhague", "Vetusta Morla", detail = "5:04")
    private val playlist = YouTubeResult("PLP2nKchGNoj_Y4", "Un día en el mundo", "Flomar", "Playlist")
    private val album = YouTubeResult("OLAK5uy_kGBb-yw7let", "Un día en el mundo", "Vetusta Morla", "Álbum", "2008")

    private fun request(status: RequestStatus, progress: Float? = null) = DownloadRequest(
        song.id, song.url, isPlaylist = false, status = status, tracks = listOf(DownloadQueueItem(song.id, "", "", progress = progress)),
    )

    @Test
    fun `tells what a result is`() {
        assertEquals("Vetusta Morla · 5:04", resultSubtitle(song, saved = false, request = null))
        assertEquals("Playlist · Flomar", resultSubtitle(playlist, saved = false, request = null))
        assertEquals("Álbum · Vetusta Morla · 2008", resultSubtitle(album, saved = false, request = null))
        assertEquals("En tu biblioteca · 5:04", resultSubtitle(song, saved = true, request = null))
    }

    @Test
    fun `tells how its download goes`() {
        assertEquals("En la cola de descargas", resultSubtitle(song, false, request(RequestStatus.WAITING)))
        assertEquals("Descargando", resultSubtitle(song, false, request(RequestStatus.RUNNING)))
        assertEquals("Descargando · 62 %", resultSubtitle(song, false, request(RequestStatus.RUNNING, 0.62f)))
        assertEquals("No se ha podido descargar", resultSubtitle(song, false, request(RequestStatus.FAILED)))
    }
}
