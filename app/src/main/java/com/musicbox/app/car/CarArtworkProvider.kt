package com.musicbox.app.car

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.musicbox.app.BuildConfig
import com.musicbox.app.MusicBoxApplication
import com.musicbox.app.artwork.ArtworkLoader
import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.data.MusicTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException

/** Read-only covers for the lists in the car: Android Auto only opens images from a content provider. */
class CarArtworkProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw FileNotFoundException("Read only")
        val context = context?.applicationContext ?: throw FileNotFoundException()
        val trackId = uri.lastPathSegment ?: throw FileNotFoundException()
        val repository = (context as MusicBoxApplication).container.repository
        val cover = runBlocking { findTrack(repository, trackId)?.let { ArtworkLoader.load(context, it, SIZE_DP) } }
            ?: throw FileNotFoundException("No cover for $trackId")
        return openPipeHelper(uri, MIME_TYPE, null, cover) { output, _, _, _, bitmap ->
            // The car may close its end before reading it all.
            runCatching {
                ParcelFileDescriptor.AutoCloseOutputStream(output).use { bitmap?.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            }
        }
    }

    /** The songs that are not in the library belong to the main thread. */
    private suspend fun findTrack(repository: MusicLibraryRepository, trackId: String): MusicTrack? =
        repository.getTrack(trackId) ?: withContext(Dispatchers.Main) { repository.streamed[trackId] }

    override fun getType(uri: Uri): String = MIME_TYPE

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?): Int = 0

    override fun delete(uri: Uri, selection: String?, args: Array<String>?): Int = 0

    companion object {
        private const val AUTHORITY = "${BuildConfig.APPLICATION_ID}.artwork"
        private const val MIME_TYPE = "image/jpeg"
        private const val SIZE_DP = 128

        /** Changes with the cover, so that the car does not keep showing the old one. */
        internal fun uriFor(track: MusicTrack): Uri = Uri.Builder()
            .scheme("content")
            .authority(AUTHORITY)
            .appendPath(track.id)
            .appendQueryParameter("v", track.artworkUri.hashCode().toUInt().toString(36))
            .build()
    }
}
