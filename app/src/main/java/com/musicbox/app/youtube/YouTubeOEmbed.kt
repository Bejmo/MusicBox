package com.musicbox.app.youtube

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Name, channel and cover of a video or playlist. */
data class YouTubePreview(val title: String, val author: String, val coverId: String?)

/** YouTube's public description of a link: much faster than reading the video, but without its duration. */
class YouTubeOEmbed {
    private val client = OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build()

    /** Throws when it cannot be read, also for private or deleted videos. */
    suspend fun preview(url: String): YouTubePreview = runInterruptible(Dispatchers.IO) {
        val address = "https://www.youtube.com/oembed".toHttpUrl().newBuilder()
            .addQueryParameter("format", "json").addQueryParameter("url", url).build()
        client.newCall(Request.Builder().url(address).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("YouTube respondió HTTP ${response.code}")
            parse(response.body.string())
        }
    }

    internal companion object {
        private val json = Json { ignoreUnknownKeys = true }
        private val thumbnailId = Regex("/vi(?:_webp)?/([A-Za-z0-9_-]{11})/")

        /** The channels YouTube makes for the artists are called "Artist - Topic". */
        fun parse(body: String): YouTubePreview = json.decodeFromString<Answer>(body).let {
            YouTubePreview(it.title, it.author.removeSuffix(" - Topic"), thumbnailId.find(it.thumbnail)?.groupValues?.get(1))
        }
    }

    @Serializable
    private data class Answer(
        val title: String = "",
        @SerialName("author_name") val author: String = "",
        @SerialName("thumbnail_url") val thumbnail: String = "",
    )
}
