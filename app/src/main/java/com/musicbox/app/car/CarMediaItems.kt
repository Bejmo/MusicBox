package com.musicbox.app.car

import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.musicbox.app.BuildConfig
import com.musicbox.app.R

internal fun CarEntry.toMediaItem(): MediaItem {
    val playable = node is CarNode.Song
    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(subtitle.ifEmpty { null })
        .setSubtitle(subtitle.ifEmpty { null })
        .setAlbumTitle(album.ifEmpty { null })
        .setIsPlayable(playable)
        .setIsBrowsable(!playable)
        .setMediaType(mediaType())
        .setArtworkUri(songCover?.let(CarArtworkProvider::uriFor) ?: icon()?.let(::resourceUri))
        .build()
    return MediaItem.Builder().setMediaId(node.id).setMediaMetadata(metadata).build()
}

private fun CarEntry.mediaType(): Int = when (node) {
    CarNode.Root -> MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
    CarNode.Playlists -> MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS
    is CarNode.Songs -> MediaMetadata.MEDIA_TYPE_PLAYLIST
    is CarNode.Song -> MediaMetadata.MEDIA_TYPE_MUSIC
}

@DrawableRes
private fun CarEntry.icon(): Int? = when (node) {
    CarNode.LIBRARY -> R.drawable.ic_music_notification
    CarNode.FAVORITES -> R.drawable.ic_widget_heart
    CarNode.Playlists -> R.drawable.ic_car_playlists
    else -> null
}

private fun resourceUri(@DrawableRes id: Int): Uri =
    Uri.Builder().scheme("android.resource").authority(BuildConfig.APPLICATION_ID).appendPath(id.toString()).build()
