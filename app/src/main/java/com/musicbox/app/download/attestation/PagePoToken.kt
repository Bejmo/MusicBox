package com.musicbox.app.download.attestation

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Mints a content-bound WEB PO token from YouTube's own homepage challenge, following Flow. */
class PagePoToken(context: Context) {
    private val appContext = context.applicationContext
    private val mutex = Mutex()
    private var webView: PoTokenWebView? = null
    private var bootstrap: PageBootstrap? = null

    data class Result(val token: String, val visitorData: String, val clientVersion: String)

    suspend fun mint(videoId: String): Result = mutex.withLock {
        var boot = bootstrap
        var minter = webView
        if (boot == null || minter == null || minter.isDestroyed || minter.isExpired) {
            minter?.let { withContext(Dispatchers.Main) { it.close() } }
            val userAgent = withContext(Dispatchers.Main) { PoTokenWebView.webViewUserAgent(appContext) }
            boot = withContext(Dispatchers.IO) { fetchBootstrap(userAgent) }
            Log.i(TAG, "YouTube WEB page challenge binding=${boot.binding} clientVersion=${boot.clientVersion}")
            minter = PoTokenWebView.create(appContext, boot)
            bootstrap = boot
            webView = minter
        }
        try {
            val identifier = when (boot.binding) {
                PageBootstrap.Binding.CONTENT -> videoId
                PageBootstrap.Binding.SESSION -> boot.visitorData
                PageBootstrap.Binding.NONE -> error("YouTube WEB page does not permit PO token generation")
            }
            Result(minter.generatePoToken(identifier), boot.visitorData, boot.clientVersion)
        } catch (error: Exception) {
            Log.w(TAG, "Could not mint YouTube page token", error)
            withContext(Dispatchers.Main) { minter.close() }
            webView = null
            bootstrap = null
            throw error
        }
    }

    private fun fetchBootstrap(userAgent: String): PageBootstrap {
        val request = Request.Builder()
            .url("https://www.youtube.com/?app=desktop&persist_app=1")
            .header("User-Agent", userAgent)
            .header("Accept-Language", "es-ES,es;q=0.9,en-US;q=0.8")
            .header("Cookie", "PREF=hl=es&gl=ES&app=desktop")
            .build()
        return http.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "YouTube homepage replied HTTP ${response.code}" }
            PageBootstrap.parse(response.body.string(), "WEB", "WEB_PLAYER_CONTEXT_CONFIG_ID_KEVLAR_WATCH")
        }
    }

    companion object {
        private const val TAG = "PagePoToken"
        private val http = OkHttpClient()
    }
}
