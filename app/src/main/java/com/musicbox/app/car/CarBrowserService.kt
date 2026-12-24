package com.musicbox.app.car

import android.net.Uri
import android.os.Bundle
import android.support.v4.media.MediaBrowserCompat.MediaItem
import android.support.v4.media.MediaDescriptionCompat
import android.support.v4.media.session.MediaSessionCompat
import android.util.Log
import androidx.annotation.DrawableRes
import androidx.media.MediaBrowserServiceCompat
import androidx.media.utils.MediaConstants
import com.musicbox.app.BuildConfig
import com.musicbox.app.MusicBoxApplication
import com.musicbox.app.R
import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.data.PlaybackSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The library as Android Auto browses and searches it. Playback goes through the media session of
 * MusicPlaybackService. It is not a Media3 library service because those cut each list at 256 KB,
 * about 450 songs, while here Android sends lists of any length in pieces.
 */
class CarBrowserService : MediaBrowserServiceCompat() {
    private val container get() = (application as MusicBoxApplication).container
    private val catalog by lazy {
        val repository = container.repository
        CarCatalog({ repository.playlists.first() }, repository::sourceTracks)
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            // Android keeps the car waiting until the token is set.
            container.player.connectSession()
            sessionToken = MediaSessionCompat.Token.fromToken(container.sessionToken.filterNotNull().first())
        }
        scope.launch { announceLibraryChanges(container.repository) }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onGetRoot(clientPackageName: String, clientUid: Int, rootHints: Bundle?): BrowserRoot =
        BrowserRoot(
            CarNode.Root.id,
            Bundle().apply { putBoolean(MediaConstants.BROWSER_SERVICE_EXTRAS_KEY_SEARCH_SUPPORTED, true) },
        )

    override fun onLoadChildren(parentId: String, result: Result<MutableList<MediaItem>>) =
        answer(result) { CarNode.parse(parentId)?.let { catalog.children(it) } }

    override fun onSearch(query: String, extras: Bundle?, result: Result<MutableList<MediaItem>>) =
        answer(result) { container.playRequests.search(query) }

    private fun answer(result: Result<MutableList<MediaItem>>, entries: suspend () -> List<CarEntry>?) {
        result.detach()
        scope.launch {
            val items = try {
                entries()?.mapTo(mutableListOf()) { it.toMediaItem() }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.e(TAG, "Could not read the library for the car", error)
                null
            }
            result.sendResult(items)
        }
    }

    /** Lists open on the car screen are read again, at most every [ANNOUNCE_INTERVAL_MS]. */
    private suspend fun announceLibraryChanges(repository: MusicLibraryRepository) {
        combine(repository.tracks, repository.playlists, repository.allPlaylistLinks, ::Triple)
            .distinctUntilChanged()
            .drop(1)
            .conflate()
            .collect { (_, playlists, _) ->
                val lists = playlists.map { CarNode.Songs(PlaybackSource.PLAYLIST, it.id) }
                (listOf(CarNode.LIBRARY, CarNode.FAVORITES, CarNode.Playlists) + lists).forEach { notifyChildrenChanged(it.id) }
                delay(ANNOUNCE_INTERVAL_MS)
            }
    }

    private fun CarEntry.toMediaItem(): MediaItem {
        val description = MediaDescriptionCompat.Builder()
            .setMediaId(node.id)
            .setTitle(title)
            .setSubtitle(subtitle.ifEmpty { null })
            .setIconUri(songCover?.let(CarArtworkProvider::uriFor) ?: node.icon()?.let(::resourceUri))
            .build()
        return MediaItem(description, if (node is CarNode.Song) MediaItem.FLAG_PLAYABLE else MediaItem.FLAG_BROWSABLE)
    }

    @DrawableRes
    private fun CarNode.icon(): Int? = when (this) {
        CarNode.LIBRARY -> R.drawable.ic_music_notification
        CarNode.FAVORITES -> R.drawable.ic_widget_heart
        CarNode.Playlists -> R.drawable.ic_car_playlists
        else -> null
    }

    private fun resourceUri(@DrawableRes id: Int): Uri =
        Uri.Builder().scheme("android.resource").authority(BuildConfig.APPLICATION_ID).appendPath(id.toString()).build()

    private companion object {
        const val TAG = "CarBrowserService"
        const val ANNOUNCE_INTERVAL_MS = 2_000L
    }
}
