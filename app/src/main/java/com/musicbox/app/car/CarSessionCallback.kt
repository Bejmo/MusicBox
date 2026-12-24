package com.musicbox.app.car

import android.os.Bundle
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.player.LocalAudioPlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Answers the media session: what can be browsed, searched and played from outside the app. */
@UnstableApi
internal class CarSessionCallback(
    private val playback: LocalAudioPlayer,
    private val repository: MusicLibraryRepository,
    private val requests: PlayRequests,
    private val scope: CoroutineScope,
) : MediaLibrarySession.Callback {
    private val catalog = CarCatalog({ repository.playlists.first() }, repository::sourceTracks)

    override fun onConnectAsync(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
    ): ListenableFuture<MediaSession.ConnectionResult> {
        val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
            .apply { CarButtons.COMMANDS.forEach(::add) }
            .build()
        // The player's second item is only a preload: no controller may see it, skip to it or change
        // the items, the repeat mode or the shuffle mode past the app's own rules.
        val playerCommands = MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
            .removeAll(
                Player.COMMAND_GET_TIMELINE,
                Player.COMMAND_CHANGE_MEDIA_ITEMS,
                Player.COMMAND_SEEK_TO_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                Player.COMMAND_SET_REPEAT_MODE,
                Player.COMMAND_SET_SHUFFLE_MODE,
            )
            .build()
        return Futures.immediateFuture(
            MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
                .setAvailableSessionCommands(commands)
                .setAvailablePlayerCommands(playerCommands)
                .build(),
        )
    }

    // --- Browsing ---

    /** Answered at once: Media3 blocks the main thread until the car has it. */
    override fun onGetLibraryRoot(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<MediaItem>> =
        Futures.immediateFuture(LibraryResult.ofItem(CarCatalog.ROOT.toMediaItem(), null))

    override fun onGetItem(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        mediaId: String,
    ): ListenableFuture<LibraryResult<MediaItem>> = item(mediaId)

    private fun item(mediaId: String): ListenableFuture<LibraryResult<MediaItem>> = answer {
        CarNode.parse(mediaId)?.let { catalog.entry(it) }
            ?.let { LibraryResult.ofItem(it.toMediaItem(), null) }
            ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
    }

    override fun onGetChildren(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        parentId: String,
        page: Int,
        pageSize: Int,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = answer {
        val node = CarNode.parse(parentId) ?: return@answer LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        pageOf(catalog.children(node), page, pageSize, params)
    }

    // --- Search ---

    override fun onSearch(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<Void>> {
        scope.launch { session.notifySearchResultChanged(browser, query, requests.search(query).size, params) }
        return Futures.immediateFuture(LibraryResult.ofVoid())
    }

    override fun onGetSearchResult(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        page: Int,
        pageSize: Int,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = answer { pageOf(requests.search(query), page, pageSize, params) }

    private fun pageOf(entries: List<CarEntry>, page: Int, pageSize: Int, params: LibraryParams?) =
        LibraryResult.ofItemList(
            entries.asSequence()
                .drop((page.toLong() * pageSize).coerceAtMost(entries.size.toLong()).toInt())
                .take(pageSize)
                .map { it.toMediaItem() }
                .toList(),
            params,
        )

    // --- Playback ---

    /**
     * The app's player starts the song by itself, with its own queue rules. The answer is a failure
     * because Media3 would otherwise replace the items of ExoPlayer.
     */
    override fun onSetMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: List<MediaItem>,
        startIndex: Int,
        startPositionMs: Long,
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
        mediaItems.getOrNull(startIndex.coerceAtLeast(0))?.let { item ->
            scope.launch {
                val query = item.requestMetadata.searchQuery
                if (query != null) requests.playSearch(query) else requests.play(CarNode.parse(item.mediaId))
            }
        }
        return Futures.immediateFailedFuture(UnsupportedOperationException("Played by the app"))
    }

    /** Play was pressed before the saved session was loaded. Media3 presses play again after the failure. */
    override fun onPlaybackResumption(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        isForPlayback: Boolean,
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = answer {
        playback.awaitRestored()
        if (isForPlayback && playback.state.value.track == null) requests.play(CarNode.LIBRARY)
        throw UnsupportedOperationException("Resumed by the app")
    }

    override fun onCustomCommand(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        customCommand: SessionCommand,
        args: Bundle,
    ): ListenableFuture<SessionResult> = answer {
        when (customCommand.customAction) {
            CarButtons.SHUFFLE -> playback.toggleShuffle()
            CarButtons.REPEAT -> playback.cycleRepeatMode()
            CarButtons.FAVORITE -> playback.state.value.track?.let { repository.setFavorite(it.id, !it.isFavorite) }
            else -> return@answer SessionResult(SessionError.ERROR_NOT_SUPPORTED)
        }
        SessionResult(SessionResult.RESULT_SUCCESS)
    }

    private fun <T : Any> answer(block: suspend () -> T): ListenableFuture<T> {
        val future = SettableFuture.create<T>()
        scope.launch {
            try {
                future.set(block())
            } catch (error: CancellationException) {
                future.cancel(false)
                throw error
            } catch (error: Exception) {
                if (error !is UnsupportedOperationException) Log.e(TAG, "Media session request failed", error)
                future.setException(error)
            }
        }
        return future
    }

    private companion object {
        const val TAG = "CarSessionCallback"
    }
}
