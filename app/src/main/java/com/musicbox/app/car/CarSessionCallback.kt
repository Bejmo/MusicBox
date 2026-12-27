package com.musicbox.app.car

import android.os.Bundle
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.player.LocalAudioPlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Answers the media session: what the notification, headsets and the car can control and play. */
@UnstableApi
internal class CarSessionCallback(
    private val playback: LocalAudioPlayer,
    private val repository: MusicLibraryRepository,
    private val requests: PlayRequests,
    private val scope: CoroutineScope,
    private val toggleLyrics: () -> Unit = {},
    private val close: () -> Unit = {},
) : MediaSession.Callback {
    override fun onConnectAsync(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
    ): ListenableFuture<MediaSession.ConnectionResult> {
        val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
            .apply { CarButtons.COMMANDS.forEach(::add) }
            .build()
        return Futures.immediateFuture(
            MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
                .setAvailableSessionCommands(commands)
                // By default, controllers that Android does not trust could not even play. SessionPlayer sets the limits.
                .setAvailablePlayerCommands(MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS)
                .build(),
        )
    }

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
            CarButtons.LYRICS -> toggleLyrics()
            CarButtons.CLOSE -> close()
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
