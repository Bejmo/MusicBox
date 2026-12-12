package com.musicbox.app.download

import android.net.Uri
import android.util.Log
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

    suspend fun transformUrl(rawUrl: String): String {
        val rawN = runCatching { Uri.parse(rawUrl).getQueryParameter("n") }.getOrNull() ?: return rawUrl
        return try {
            mutex.withLock {
                val script = YouTubeSignatureTimestamp.playerScript() ?: return@withLock rawUrl
                val hash = script.hashCode()
                val player =
                    (if (compiledScriptHash == hash) program else null)
                        ?: withContext(Dispatchers.Default) { PlayerProgram.compile(script) }
                            .also {
                                program = it
                                compiledScriptHash = hash
                            }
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
