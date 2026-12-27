package com.musicbox.app.spotify

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** @param uri identifies the song in Spotify. */
data class SpotifySong(val uri: String, val title: String, val artist: String, val durationMs: Long)

/**
 * @param songs the first ones: Spotify does not show the whole of a long playlist.
 * @param listedCount how many entries Spotify shows, with those that are not songs.
 * @param totalCount how many it has; null if it is not known.
 */
data class SpotifyPlaylist(val title: String, val songs: List<SpotifySong>, val listedCount: Int, val totalCount: Int? = null) {
    /** Whether there may be songs that are not in [songs]. */
    val isCut: Boolean get() = totalCount == null || totalCount > listedCount
}

/** Reads public playlists from the pages that Spotify makes to show them in other websites, without signing in. */
class SpotifyPlaylistReader {
    private val client = OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS).build()

    suspend fun read(playlistId: String): SpotifyPlaylist = runInterruptible(Dispatchers.IO) {
        val playlist = parse(get("https://open.spotify.com/embed/playlist/$playlistId"))
        val total = try {
            parseTotal(get(SpotifyLinks.playlistUrl(playlistId)))
        } catch (_: IOException) {
            null
        }
        playlist.copy(totalCount = total)
    }

    /** Only the name, which is quicker. */
    suspend fun title(playlistId: String): String = runInterruptible(Dispatchers.IO) {
        val address = "https://open.spotify.com/oembed".toHttpUrl().newBuilder()
            .addQueryParameter("url", SpotifyLinks.playlistUrl(playlistId)).build()
        JSONObject(get(address.toString())).optString("title")
    }

    private fun get(url: String): String {
        val request = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Spotify respondió HTTP ${response.code}")
            response.body.string()
        }
    }

    internal companion object {
        private val songCount = Regex("""<meta name="music:song_count" content="(\d+)"""")

        /** Never gives an empty playlist: synchronizing it would delete the songs of the stored one. */
        fun parse(html: String): SpotifyPlaylist {
            val data = html.substringAfter("id=\"__NEXT_DATA__\"", "").substringAfter('>', "").substringBefore("</script>")
            val page = try {
                JSONObject(data).getJSONObject("props").getJSONObject("pageProps")
            } catch (error: JSONException) {
                throw IOException("No se ha podido leer la página de Spotify", error)
            }
            val entity = page.optJSONObject("state")?.optJSONObject("data")?.optJSONObject("entity")
                ?: throw IOException("Spotify no enseña esta playlist. Comprueba que sea pública")
            val list = entity.optJSONArray("trackList")
            val entries = (0 until (list?.length() ?: 0)).mapNotNull { list?.optJSONObject(it) }
            val songs = entries.filter { it.optString("entityType") == "track" }.mapNotNull(::song).distinctBy { it.uri }
            if (songs.isEmpty()) throw IOException("La playlist de Spotify no tiene canciones")
            return SpotifyPlaylist(text(entity, "name").ifEmpty { "Playlist de Spotify" }, songs, entries.size)
        }

        fun parseTotal(html: String): Int? = songCount.find(html)?.groupValues?.get(1)?.toIntOrNull()

        private fun song(entry: JSONObject): SpotifySong? {
            val uri = entry.optString("uri").ifEmpty { return null }
            val title = text(entry, "title").ifEmpty { return null }
            return SpotifySong(uri, title, text(entry, "subtitle"), entry.optLong("duration"))
        }

        /** Spotify separates the artists with spaces that do not break the line. */
        private fun text(json: JSONObject, key: String) = json.optString(key).replace('\u00A0', ' ').trim()
    }
}
