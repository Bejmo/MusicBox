package com.musicbox.app.player

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.musicbox.app.MainActivity
import com.musicbox.app.R
import com.musicbox.app.data.MusicBoxDatabase
import com.musicbox.app.data.MusicLibraryRepository
import kotlinx.coroutines.CompletableDeferred

@UnstableApi
class MusicPlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val repository = MusicLibraryRepository(MusicBoxDatabase.getInstance(this).musicBoxDao())
        val playback = LocalAudioPlayer.getInstance(this, repository)
        val previousCommand = SessionCommand(ACTION_PREVIOUS, Bundle.EMPTY)
        val nextCommand = SessionCommand(ACTION_NEXT, Bundle.EMPTY)
        val previousButton = CommandButton.Builder(CommandButton.ICON_PREVIOUS)
            .setDisplayName("Anterior")
            .setSessionCommand(previousCommand)
            .setSlots(CommandButton.SLOT_BACK)
            .build()
        val nextButton = CommandButton.Builder(CommandButton.ICON_NEXT)
            .setDisplayName("Siguiente")
            .setSessionCommand(nextCommand)
            .setSlots(CommandButton.SLOT_FORWARD)
            .build()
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
        mediaSession = MediaSession.Builder(this, playback.mediaSessionPlayer())
            .setSessionActivity(openApp)
            .setMediaButtonPreferences(listOf(previousButton, nextButton))
            .setCallback(PlaybackSessionCallback(previousCommand, nextCommand))
            .build()
        markSessionReady()
        Log.i(TAG, "Media session ready")
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        markSessionStopped()
        super.onDestroy()
    }

    private class PlaybackSessionCallback(
        private val previousCommand: SessionCommand,
        private val nextCommand: SessionCommand,
    ) : MediaSession.Callback {
        override fun onConnectAsync(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.ConnectionResult> {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(previousCommand)
                .add(nextCommand)
                .build()
            return Futures.immediateFuture(
                MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
                    .setAvailableSessionCommands(commands)
                    .build(),
            )
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                ACTION_PREVIOUS -> LocalAudioPlayer.dispatchPrevious()
                ACTION_NEXT -> LocalAudioPlayer.dispatchNext()
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    companion object {
        private const val TAG = "MusicPlaybackService"
        const val ACTION_PREVIOUS = "com.musicbox.app.action.PREVIOUS"
        const val ACTION_NEXT = "com.musicbox.app.action.NEXT"

        @Volatile
        private var sessionReady = false
        private var sessionReadySignal = CompletableDeferred<Unit>()

        @Synchronized
        internal fun sessionReadiness(): CompletableDeferred<Unit> {
            if (sessionReady) return CompletableDeferred<Unit>().also { it.complete(Unit) }
            return sessionReadySignal
        }

        @Synchronized
        private fun markSessionReady() {
            sessionReady = true
            sessionReadySignal.complete(Unit)
        }

        @Synchronized
        private fun markSessionStopped() {
            sessionReady = false
            sessionReadySignal = CompletableDeferred()
        }
    }
}
