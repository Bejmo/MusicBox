package com.musicbox.app.player

import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.ExecutionException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Connecting a controller starts [MusicPlaybackService], which shows the media notification. */
internal class PlaybackServiceConnection(private val context: Context) {
    private var controller: MediaController? = null
    private var pending: ListenableFuture<MediaController>? = null

    @OptIn(UnstableApi::class)
    suspend fun ensureReady() {
        if (controller != null) return
        val future = pending ?: MediaController.Builder(
            context,
            SessionToken(context, ComponentName(context, MusicPlaybackService::class.java)),
        ).buildAsync().also { pending = it }
        try {
            controller = future.awaitController()
            Log.i(TAG, "Connected to playback media session")
        } catch (error: Exception) {
            pending = null
            Log.e(TAG, "Could not connect to playback media session", error)
        }
    }

    private suspend fun ListenableFuture<MediaController>.awaitController(): MediaController =
        suspendCancellableCoroutine { continuation ->
            addListener(
                {
                    try {
                        val controller = get()
                        if (continuation.isActive) continuation.resume(controller)
                    } catch (error: ExecutionException) {
                        if (continuation.isActive) continuation.resumeWithException(error.cause ?: error)
                    } catch (error: Exception) {
                        if (continuation.isActive) continuation.resumeWithException(error)
                    }
                },
                MoreExecutors.directExecutor(),
            )
        }

    private companion object {
        const val TAG = "PlaybackServiceConnection"
    }
}
