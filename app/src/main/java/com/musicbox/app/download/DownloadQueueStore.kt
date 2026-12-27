package com.musicbox.app.download

import android.content.Context
import androidx.core.content.edit
import com.musicbox.app.spotify.SpotifyLinks
import com.musicbox.app.youtube.YouTubeIds
import org.json.JSONArray
import org.json.JSONObject

/** Keeps the download queue across app restarts, with the player preferences. */
class DownloadQueueStore(context: Context) {
    private val preferences = context.getSharedPreferences("musicbox_player", Context.MODE_PRIVATE)

    fun load(): DownloadQueue {
        val queue = preferences.getString(QUEUE_KEY, null)?.let(DownloadQueueJson::decode) ?: DownloadQueue()
        return queue.copy(pausedByUser = preferences.getBoolean(PAUSED_KEY, false))
    }

    fun save(queue: DownloadQueue) = preferences.edit {
        putString(QUEUE_KEY, DownloadQueueJson.encode(queue))
        putBoolean(PAUSED_KEY, queue.pausedByUser)
    }

    private companion object {
        const val QUEUE_KEY = "download_queue"
        const val PAUSED_KEY = "download_queue_paused"
    }
}

/** Pending tracks are not stored: the playlist is read again before downloading it. */
internal object DownloadQueueJson {
    fun encode(queue: DownloadQueue): String = JSONArray(
        queue.requests.map { request ->
            JSONObject()
                .put("url", request.sourceUrl)
                .put("title", request.title)
                .put("coverId", request.coverId)
                .put("allMetadata", request.allMetadata)
                .put("skippedIds", JSONArray(request.skippedIds))
                .put("targetPlaylistIds", JSONArray(request.targetPlaylistIds))
                .put("postponed", request.status == RequestStatus.POSTPONED)
                .put("failed", request.status == RequestStatus.FAILED)
                .put("totalCount", request.totalCount)
                .put("error", request.error)
                .put("failedTracks", JSONArray(request.failedTracks.map(::encodeTrack)))
        },
    ).toString()

    /** What was running when the app closed waits again. Unreadable content gives an empty queue. */
    fun decode(text: String): DownloadQueue = runCatching {
        DownloadQueue(JSONArray(text).objects().map(::decodeRequest))
    }.getOrDefault(DownloadQueue())

    private fun encodeTrack(track: DownloadQueueItem) = JSONObject()
        .put("id", track.id)
        .put("title", track.title)
        .put("artist", track.artist)
        .put("error", track.error)
        .put("unavailable", track.unavailable)

    private fun decodeRequest(json: JSONObject): DownloadRequest {
        val request = newDownloadRequest(json.getString("url")).copy(
            title = json.optString("title"),
            allMetadata = json.optBoolean("allMetadata"),
            skippedIds = json.getJSONArray("skippedIds").strings(),
            // Queues stored by older versions do not have it.
            targetPlaylistIds = json.optJSONArray("targetPlaylistIds")?.strings().orEmpty(),
        )
        val failedTracks = json.getJSONArray("failedTracks").objects().map {
            DownloadQueueItem(
                id = it.getString("id"),
                title = it.getString("title"),
                artist = it.getString("artist"),
                status = "Error",
                error = it.getString("error"),
                unavailable = it.getBoolean("unavailable"),
            )
        }
        val withCover = request.copy(coverId = json.optString("coverId").ifEmpty { request.coverId })
        return if (json.getBoolean("failed")) {
            withCover.copy(
                status = RequestStatus.FAILED,
                tracks = failedTracks,
                totalCount = json.getInt("totalCount"),
                error = json.optString("error").ifEmpty { null },
            )
        } else {
            withCover.copy(
                // Queues stored by older versions do not have it.
                status = if (json.optBoolean("postponed")) RequestStatus.POSTPONED else RequestStatus.WAITING,
                tracks = failedTracks + request.tracks,
                totalCount = failedTracks.size + request.tracks.size,
            )
        }
    }

    private fun JSONArray.strings(): Set<String> = List(length(), ::getString).toSet()

    private fun JSONArray.objects(): List<JSONObject> = List(length(), ::getJSONObject)
}

/** In place of a link, asks for the audio of the songs of the library that lack it, as if they were a playlist. */
internal const val PENDING_SONGS = "musicbox:pending-songs"

/** A request for a link. A link with a playlist asks for the playlist. */
internal fun newDownloadRequest(sourceUrl: String): DownloadRequest {
    val url = sourceUrl.trim()
    if (url == PENDING_SONGS) return DownloadRequest(id = url, sourceUrl = url, isPlaylist = true, title = "Canciones de la copia")
    SpotifyLinks.extractPlaylistId(url)?.let {
        return DownloadRequest(id = SpotifyLinks.sourceId(it), sourceUrl = SpotifyLinks.playlistUrl(it), isPlaylist = true)
    }
    YouTubeIds.extractPlaylistId(url)?.let { return DownloadRequest(id = it, sourceUrl = url, isPlaylist = true) }
    val videoId = YouTubeIds.extractVideoId(url)
    return DownloadRequest(
        id = videoId ?: url,
        sourceUrl = url,
        isPlaylist = false,
        coverId = videoId,
        tracks = listOf(DownloadQueueItem(videoId ?: url, "", "")),
    )
}
