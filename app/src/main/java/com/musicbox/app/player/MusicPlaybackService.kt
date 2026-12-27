package com.musicbox.app.player

import android.app.PendingIntent
import android.content.Intent
import android.util.Log
import androidx.car.app.connection.CarConnection
import androidx.lifecycle.Observer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.musicbox.app.MainActivity
import com.musicbox.app.MusicBoxApplication
import com.musicbox.app.R
import com.musicbox.app.car.CarButtons
import com.musicbox.app.car.CarSessionCallback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** Media session of the app, for the notification, headsets and Android Auto. */
@UnstableApi
class MusicPlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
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
        val session = MediaSession.Builder(this, SessionPlayer(playback))
            .setSessionActivity(openApp)
            .setCallback(
                CarSessionCallback(
                    playback,
                    container.repository,
                    container.playRequests,
                    scope,
                    close = { closeNotification(playback) },
                ),
            )
            .build()
        session.player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                // Playing again after closing it: from now on it stays if a song fails, as by default.
                if (playbackState != Player.STATE_IDLE) {
                    setShowNotificationForIdlePlayer(SHOW_NOTIFICATION_FOR_IDLE_PLAYER_AFTER_STOP_OR_ERROR)
                }
            }
        })
        mediaSession = session
        carConnection.observeForever(carObserver)
        scope.launch { showButtons(session, playback) }
        Log.i(TAG, "Media session ready")
    }

    /** The notification comes back when something plays again. */
    private fun closeNotification(playback: LocalAudioPlayer) {
        playback.stop()
        setShowNotificationForIdlePlayer(SHOW_NOTIFICATION_FOR_IDLE_PLAYER_NEVER)
    }

    /** The phone notification shares the session with the car: it only adds the button that closes it. */
    private suspend fun showButtons(session: MediaSession, playback: LocalAudioPlayer) {
        combine(inCar, playback.state) { inCar, state -> if (inCar) CarButtons.forState(state) else listOf(CarButtons.close()) }
            .distinctUntilChanged()
            .collect { session.setMediaButtonPreferences(it) }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        carConnection.removeObserver(carObserver)
        scope.cancel()
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    private companion object {
        const val TAG = "MusicPlaybackService"
    }
}
