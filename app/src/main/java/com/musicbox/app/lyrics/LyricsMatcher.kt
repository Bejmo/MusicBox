package com.musicbox.app.lyrics

import com.musicbox.app.data.MusicTrack
import java.text.Normalizer
import kotlin.math.abs

data class LyricsQuery(val title: String, val artist: String, val album: String, val durationSeconds: Int) {
    /** First of several artists, which is how lyrics are usually filed. */
    val mainArtist: String get() = artist.split(ARTIST_SEPARATOR).first().trim().ifBlank { artist }

    private companion object {
        val ARTIST_SEPARATOR = Regex("""\s*[,;&]\s*|\s+(?:x|feat\.?|ft\.?)\s+""", RegexOption.IGNORE_CASE)
    }
}

/** Turns track metadata, often a raw YouTube title, into searches, and picks among their results. */
object LyricsMatcher {
    private const val EXACT_SECONDS = 3.0

    /** Beyond this it is another recording. Below, the user can correct the offset. */
    private const val MAX_SECONDS = 15.0

    private val BRACKETS = Regex("""\s*[(\[]([^()\[\]]*)[)\]]""")
    private val NOISE = Regex(
        """\b(official|oficial|video|audio|lyrics?|letra|visuali[sz]er|videoclip|hd|hq|4k|mv|remaster(ed)?|remasterizado|feat|ft|prod)\b""",
    )
    private val TRAILING_FEATURING = Regex("""\s+(?:feat\.?|ft\.)\s.*$""", RegexOption.IGNORE_CASE)
    private val CHANNEL_SUFFIX = Regex("""\s*-\s*topic$|vevo$""", RegexOption.IGNORE_CASE)
    private val ARTIST_DASH = Regex("""\s+[-–—]\s+""")

    /** Words that tell a recording from the original one. */
    private val VERSION_WORDS = setOf(
        "remix", "live", "directo", "vivo", "acoustic", "acustico", "acustica", "instrumental", "karaoke",
        "sped", "slowed", "nightcore", "cover",
    )

    /** Searches to try in order; empty when the artist is unknown. */
    fun queries(track: MusicTrack): List<LyricsQuery> {
        val artist = track.artist.replace(CHANNEL_SUFFIX, "").trim().takeUnless { it == "Unknown artist" }.orEmpty()
        val album = track.album.takeUnless { it == "Local audio" }.orEmpty()
        val seconds = ((track.durationMs + 500L) / 1_000L).toInt()
        val title = cleanTitle(track.title)
        val parts = title.split(ARTIST_DASH, limit = 2)
        val split = parts.takeIf { it.size == 2 && it.all(String::isNotBlank) }
            ?.let { LyricsQuery(it[1].trim(), it[0].trim(), album, seconds) }
        return when {
            split != null && (artist.isEmpty() || sameArtist(split, artist)) ->
                listOf(split.copy(artist = artist.ifEmpty { split.artist }))
            artist.isEmpty() -> emptyList()
            // The channel may not be the artist, but the dash may also belong to the title.
            else -> listOfNotNull(LyricsQuery(title, artist, album, seconds), split)
        }
    }

    /** Best result for [query], or null if none is the same recording. */
    fun choose(query: LyricsQuery, results: List<LrcLibRecord>): LrcLibRecord? = results
        .filter { it.hasContent && sameArtist(query, it.artistName) && sameTitle(query.title, it.trackName) }
        .filter { secondsApart(query, it) <= MAX_SECONDS }
        .minWithOrNull(
            compareBy<LrcLibRecord> {
                when {
                    it.synced == null -> 2
                    secondsApart(query, it) <= EXACT_SECONDS -> 0
                    else -> 1
                }
            }.thenBy { normalize(cleanTitle(it.trackName)) != normalize(query.title) }
                .thenBy { secondsApart(query, it) },
        )

    fun cleanTitle(title: String): String = title.substringBefore(" | ")
        .replace(BRACKETS) { if (NOISE.containsMatchIn(normalize(it.groupValues[1]))) "" else it.value }
        .replace(TRAILING_FEATURING, "")
        .trim()
        .ifBlank { title.trim() }

    private fun secondsApart(query: LyricsQuery, record: LrcLibRecord): Double =
        if (query.durationSeconds <= 0) 0.0 else abs((record.duration ?: 0.0) - query.durationSeconds)

    internal fun sameArtist(query: LyricsQuery, other: String): Boolean =
        containsWords(other, query.mainArtist) || containsWords(query.artist, other)

    internal fun sameTitle(wanted: String, other: String): Boolean {
        val candidate = cleanTitle(other)
        return versionWords(wanted) == versionWords(candidate) &&
            (containsWords(candidate, wanted) || containsWords(wanted, candidate))
    }

    private fun versionWords(title: String): Set<String> = normalize(title).split(' ').filterTo(HashSet()) { it in VERSION_WORDS }

    private fun containsWords(text: String, words: String): Boolean {
        val wanted = normalize(words)
        return wanted.isNotEmpty() && " $wanted " in " ${normalize(text)} "
    }

    /** Lower case without accents or punctuation. */
    internal fun normalize(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase()
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()
}
