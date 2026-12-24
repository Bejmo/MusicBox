package com.musicbox.app.player

import android.app.PendingIntent
import android.content.Intent
import android.util.Log
import androidx.car.app.connection.CarConnection
import androidx.lifecycle.Observer
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.musicbox.app.MainActivity
import com.musicbox.app.MusicBoxApplication
import com.musicbox.app.R
import com.musicbox.app.car.CarButtons
import com.musicbox.app.car.CarNode
import com.musicbox.app.car.CarSessionCallback
import com.musicbox.app.data.MusicLibraryRepository
import com.musicbox.app.data.PlaybackSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** Media session of the app, for the notification, headsets and Android Auto, which also browses the library. */
@UnstableApi
class MusicPlaybackService : MediaLibraryService() {
    private var mediaSession: MediaLibrarySession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val inCar = MutableStateFlow(false)
    private val carConnection by lazy { CarConnection(this).type }
    private val carObserver = Observer<Int> { inCar.value = it != CarConnection.CONNECTION_TYPE_NOT_CONNECTED }

    override fun onCreate() {
        super.onCreate()
        val container = (application as MusicBoxApplication).container
        val playback = container.player
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply {
                setSmallIcon(R.drawable.ic_music_notification)
            },
        )
        val session = MediaLibrarySession.Builder(
            this,
            SessionPlayer(playback),
            CarSessionCallback(playback, container.repository, container.playRequests, scope),
        )
            .setSessionActivity(openApp)
            .build()
        mediaSession = session
        carConnection.observeForever(carObserver)
        scope.launch { showCarButtons(session, playback) }
        scope.launch { announceLibraryChanges(session, container.repository) }
        Log.i(TAG, "Media session ready")
    }

    /** Only in the car: the phone notification shares the session and keeps just its three buttons. */
    private suspend fun showCarButtons(session: MediaLibrarySession, playback: LocalAudioPlayer) {
        combine(inCar, playback.state) { inCar, state -> if (inCar) CarButtons.forState(state) else emptyList() }
            .distinctUntilChanged()
            .collect { session.setMediaButtonPreferences(it) }
    }

    /** Lists open on the car screen are read again, at most every [ANNOUNCE_INTERVAL_MS]. */
    private suspend fun announceLibraryChanges(session: MediaLibrarySession, repository: MusicLibraryRepository) {
        combine(repository.tracks, repository.playlists, repository.allPlaylistLinks, ::Triple)
            .distinctUntilChanged()
            .drop(1)
            .conflate()
            .collect { (_, playlists, _) ->
                val lists = playlists.map { CarNode.Songs(PlaybackSource.PLAYLIST, it.id) }
                (listOf(CarNode.LIBRARY, CarNode.FAVORITES, CarNode.Playlists) + lists).forEach {
                    session.notifyChildrenChanged(it.id, Int.MAX_VALUE, null)
                }
                delay(ANNOUNCE_INTERVAL_MS)
            }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = mediaSession

    override fun onDestroy() {
        carConnection.removeObserver(carObserver)
        scope.cancel()
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    private companion object {
        const val TAG = "MusicPlaybackService"
        const val ANNOUNCE_INTERVAL_MS = 2_000L
    }
}
