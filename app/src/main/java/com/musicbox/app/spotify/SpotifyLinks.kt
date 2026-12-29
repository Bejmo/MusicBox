package com.musicbox.app.spotify

/** A playlist or an album of Spotify. Both are lists of songs that are synchronized in the same way. */
data class SpotifyList(val id: String, val isAlbum: Boolean) {
    /** Its part of an address. */
    val path: String get() = (if (isAlbum) "album/" else "playlist/") + id
    val url: String get() = "https://open.spotify.com/$path"

    /** What identifies it in MusicBox, where the playlists of YouTube have their bare ID. */
    val sourceId: String get() = SpotifyLinks.SOURCE_PREFIX + (if (isAlbum) SpotifyLinks.ALBUM_PREFIX else "") + id
}

/** Parsing of Spotify links. Pure functions, no network. */
object SpotifyLinks {
    internal const val SOURCE_PREFIX = "spotify:"
    internal const val ALBUM_PREFIX = "album:"
    private val listLink =
        Regex("""(?:\bopen\.spotify\.com/(?:intl-[\w-]+/)?(?:embed/)?|\bspotify:)(playlist|album)[/:]([A-Za-z0-9]{22})(?![A-Za-z0-9])""")
    private val anyLink = Regex("""\bspotify(?:\.com|\.link|:)""", RegexOption.IGNORE_CASE)

    fun findList(input: String): SpotifyList? =
        listLink.find(input)?.destructured?.let { (kind, id) -> SpotifyList(id, isAlbum = kind == "album") }

    /** Whether it comes from Spotify, even if it is not a list. */
    fun isSpotify(input: String): Boolean = anyLink.containsMatchIn(input)

    fun isSourceId(sourcePlaylistId: String): Boolean = sourcePlaylistId.startsWith(SOURCE_PREFIX)

    fun isAlbumSourceId(sourcePlaylistId: String): Boolean = sourcePlaylistId.startsWith(SOURCE_PREFIX + ALBUM_PREFIX)
}
