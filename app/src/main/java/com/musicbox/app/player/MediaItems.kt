package com.musicbox.app.player

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.musicbox.app.data.MusicTrack
import java.io.File

/** A playable item. [artworkData] wins over [artworkUri] when already loaded. */
internal fun mediaItemFor(track: MusicTrack, artworkData: ByteArray?, artworkUri: Uri?): MediaItem =
    MediaItem.Builder()
        .setMediaId(track.id)
        .setUri(if (track.playsFromYouTube) streamUri(track.id) else Uri.fromFile(File(track.filePath)))
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album)
                // The two lines that Android Auto shows. The subtitle only counts next to a display title.
                .setDisplayTitle(track.title)
                .setSubtitle(subtitleFor(track))
                .setArtworkUri(if (artworkData == null) artworkUri else null)
                .apply {
                    artworkData?.let { setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER) }
                }
                .build(),
        )
        .build()

/** Artist, album and year in one line, without those that are unknown. */
internal fun subtitleFor(track: MusicTrack): String =
    listOfNotNull(track.artist.ifBlank { null }, track.album.ifBlank { null }, track.year?.toString()).joinToString(" · ")

internal fun MediaItem.withArtwork(artworkData: ByteArray): MediaItem =
    buildUpon()
        .setMediaMetadata(
            mediaMetadata.buildUpon()
                .setArtworkUri(null)
                .setArtworkData(artworkData, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                .build(),
        )
        .build()
