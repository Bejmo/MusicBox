package com.musicbox.app.data

/** The artists of a song, which are stored as one text. */
object ArtistNames {
    // Not "&" nor "x", which are also part of the names of many groups.
    private val separator = Regex("""\s*[,;]\s*|\s+(?:feat|ft)\.?\s+""", RegexOption.IGNORE_CASE)

    fun split(artist: String): List<String> =
        artist.split(separator).map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
}
