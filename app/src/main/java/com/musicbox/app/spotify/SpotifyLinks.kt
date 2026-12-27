package com.musicbox.app.spotify

/** Parsing of Spotify links. Pure functions, no network. */
object SpotifyLinks {
    private const val SOURCE_PREFIX = "spotify:"
    private val playlistLink =
        Regex("""(?:\bopen\.spotify\.com/(?:intl-[\w-]+/)?(?:embed/)?|\bspotify:)playlist[/:]([A-Za-z0-9]{22})(?![A-Za-z0-9])""")
    private val anyLink = Regex("""\bspotify(?:\.com|\.link|:)""", RegexOption.IGNORE_CASE)

    fun extractPlaylistId(input: String): String? = playlistLink.find(input)?.groupValues?.get(1)

    /** Whether it comes from Spotify, even if it is not a playlist. */
    fun isSpotify(input: String): Boolean = anyLink.containsMatchIn(input)

    fun playlistUrl(playlistId: String): String = "https://open.spotify.com/playlist/$playlistId"

    /** What identifies the playlist in MusicBox, where the ones of YouTube have their bare ID. */
    fun sourceId(playlistId: String): String = SOURCE_PREFIX + playlistId

    fun isSourceId(sourcePlaylistId: String): Boolean = sourcePlaylistId.startsWith(SOURCE_PREFIX)
}
