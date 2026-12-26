package com.musicbox.app.youtube

import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** Reads the signature timestamp from YouTube's current player script, as Flow does. */
internal object YouTubeSignatureTimestamp {
    private const val TAG = "YouTubeSignatureTimestamp"
    private val playerHashPattern = Regex("\\\\?/s\\\\?/player\\\\?/([a-zA-Z0-9_-]+)\\\\?/")
    private val timestampPatterns = listOf(
        Regex("""signatureTimestamp['":\s]+(\d+)"""),
        Regex("""sts['":\s]+(\d+)"""),
        Regex(""""signatureTimestamp"\s*:\s*(\d+)"""),
    )
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    @Volatile private var cached: Int? = null
    @Volatile private var cachedPlayerJs: String? = null

    fun get(): Int? {
        cached?.let { return it }
        return runCatching {
            val playerJs = playerScript() ?: error("Could not load YouTube player script")
            val stamp = timestampPatterns.firstNotNullOfOrNull { pattern ->
                pattern.find(playerJs)?.groupValues?.get(1)?.toIntOrNull()
            } ?: error("YouTube player script did not include signatureTimestamp")
            cached = stamp
            Log.i(TAG, "Read signature timestamp from YouTube player script")
            stamp
        }.onFailure { Log.w(TAG, "Could not read YouTube signature timestamp: ${it.message}") }
            .getOrNull()
    }

    /** One at a time, so that two songs do not download it twice. */
    @Synchronized
    fun playerScript(): String? {
        cachedPlayerJs?.let { return it }
        return runCatching {
            val iframeApi = fetch("https://www.youtube.com/iframe_api")
            val hash = playerHashPattern.find(iframeApi)?.groupValues?.get(1)
                ?: error("YouTube iframe API did not include a player hash")
            fetch("https://www.youtube.com/s/player/$hash/player_ias.vflset/en_GB/base.js")
                .also { cachedPlayerJs = it }
        }.onFailure { Log.w(TAG, "Could not load YouTube player script: ${it.message}") }
            .getOrNull()
    }

    private fun fetch(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", PLAYER_USER_AGENT)
            .build()
        return client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "YouTube returned HTTP ${response.code}" }
            response.body.string()
        }
    }

    private const val PLAYER_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"
}
