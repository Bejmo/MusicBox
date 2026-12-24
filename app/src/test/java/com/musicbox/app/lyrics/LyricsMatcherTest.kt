package com.musicbox.app.lyrics

import com.musicbox.app.track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsMatcherTest {
    private val query = LyricsQuery("Cielo", "Ana Pérez", "", 200)

    private fun record(title: String = "Cielo", artist: String = "Ana Perez", seconds: Double = 200.0, synced: String? = "[00:01.00]a") =
        LrcLibRecord(title, artist, seconds, syncedLyrics = synced)

    @Test
    fun cleansYouTubeTitles() {
        mapOf(
            "Cielo (Official Video)" to "Cielo",
            "Cielo [Letra]" to "Cielo",
            "Cielo (Vídeo Oficial) [4K]" to "Cielo",
            "Cielo (feat. Otro)" to "Cielo",
            "Cielo ft. Otro" to "Cielo",
            "Cielo | Disco Nuevo" to "Cielo",
            "Cielo (Remix)" to "Cielo (Remix)",
            "Cielo (Parte 2)" to "Cielo (Parte 2)",
            "(Official Video)" to "(Official Video)",
        ).forEach { (raw, clean) -> assertEquals(clean, LyricsMatcher.cleanTitle(raw)) }
    }

    @Test
    fun removesTheArtistFromTheTitle() {
        val queries = LyricsMatcher.queries(track("1", "Ana Pérez - Cielo (Audio)", "Ana Perez - Topic", durationMs = 199_600))
        assertEquals(listOf(LyricsQuery("Cielo", "Ana Perez", "", 200)), queries)
    }

    @Test
    fun alsoTriesTheArtistOfTheTitleWhenTheChannelIsAnother() {
        val queries = LyricsMatcher.queries(track("1", "Ana Pérez - Cielo", "Canal de Música"))
        assertEquals(listOf("Canal de Música", "Ana Pérez"), queries.map { it.artist })
        assertEquals(listOf("Ana Pérez - Cielo", "Cielo"), queries.map { it.title })
    }

    @Test
    fun doesNotSearchWithoutArtist() {
        assertEquals(emptyList<LyricsQuery>(), LyricsMatcher.queries(track("1", "Cielo", "Unknown artist")))
    }

    @Test
    fun rejectsAnotherArtistTitleVersionOrLength() {
        val wrong = listOf(
            record(artist = "Luis"),
            record(title = "Tierra"),
            record(title = "Cielo (Live)"),
            record(seconds = 216.0),
        )
        assertNull(LyricsMatcher.choose(query, wrong))
    }

    @Test
    fun prefersSyncedThenCloserLength() {
        val plain = record(synced = null)
        val far = record(seconds = 210.0)
        val near = record(seconds = 202.0)
        assertEquals(near, LyricsMatcher.choose(query, listOf(plain, far, near)))
        assertEquals(far, LyricsMatcher.choose(query, listOf(plain, far)))
        assertNull(LyricsMatcher.choose(query, listOf(plain, record(synced = "sin tiempos"))))
    }

    @Test
    fun matchesTheFirstOfSeveralArtists() {
        val several = query.copy(artist = "Ana Pérez, Luis & Eva")
        assertEquals("Ana Pérez", several.mainArtist)
        assertEquals(record(), LyricsMatcher.choose(several, listOf(record())))
    }

    @Test
    fun readsTheServiceResponse() {
        val body = """[{"id":1,"trackName":"Cielo","artistName":"Ana","albumName":null,"duration":200.5,"instrumental":false,""" +
            """"plainLyrics":"a","syncedLyrics":null},{"id":2,"trackName":"Mar","artistName":"Ana","duration":90,"instrumental":true}]"""
        val (first, second) = LrcLibClient.parseResults(body)
        assertNull(first.synced)
        assertEquals(false, first.hasContent)
        assertEquals(true, second.hasContent)
    }
}
