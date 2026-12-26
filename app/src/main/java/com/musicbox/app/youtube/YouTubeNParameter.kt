package com.musicbox.app.youtube

import android.net.Uri
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import meow.nyx.quackjs.PlayerProgram

/** Applies YouTube's current player-script transform to a googlevideo URL's throttling parameter. */
internal object YouTubeNParameter {
    private const val TAG = "YouTubeNParameter"
    private val mutex = Mutex()
    private var compiledScriptHash: Int? = null
    private var program: PlayerProgram? = null

    /** Compiles the script ahead of the first song, which otherwise waits for it. */
    suspend fun prepare() {
        try {
            mutex.withLock { currentProgram() }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w(TAG, "Could not prepare the YouTube player script: ${error.message}")
        }
    }

    /** Must be called with [mutex]. Null if the script cannot be loaded. */
    private suspend fun currentProgram(): PlayerProgram? {
        val script = withContext(Dispatchers.IO) { YouTubeSignatureTimestamp.playerScript() } ?: return null
        val hash = script.hashCode()
        return (if (compiledScriptHash == hash) program else null)
            ?: withContext(Dispatchers.Default) { PlayerProgram.compile(script) }
                .also {
                    program = it
                    compiledScriptHash = hash
                }
    }

    suspend fun transformUrl(rawUrl: String): String {
        val rawN = runCatching { Uri.parse(rawUrl).getQueryParameter("n") }.getOrNull() ?: return rawUrl
        return try {
            mutex.withLock {
                val player = currentProgram() ?: return@withLock rawUrl
                val transformed = withContext(Dispatchers.Default) { player.transformN(rawN) }
                if (transformed.isBlank() || transformed == rawN) {
                    Log.w(TAG, "YouTube player did not transform the SABR n parameter")
                    rawUrl
                } else {
                    rawUrl.replaceFirst(Regex("([?&])n=[^&]+"), "\$1n=${Uri.encode(transformed)}")
                        .also { Log.d(TAG, "Applied YouTube player n transform to SABR URL") }
                }
            }
        } catch (error: Exception) {
            Log.w(TAG, "SABR n transform unavailable; retaining original URL: ${error.message}")
            rawUrl
        }
    }
}
