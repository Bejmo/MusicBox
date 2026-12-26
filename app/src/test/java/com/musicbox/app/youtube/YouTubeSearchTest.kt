package com.musicbox.app.youtube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YouTubeSearchTest {
    private fun run(text: String, page: String? = null) =
        if (page == null) """{"text":"$text"}""" else """{"text":"$text","navigationEndpoint":{"browseEndpoint":{
            "browseEndpointContextSupportedConfigs":{"browseEndpointContextMusicConfig":{"pageType":"MUSIC_PAGE_TYPE_$page"}}}}}"""

    private fun columns(title: String, details: List<String>) = """"flexColumns":[
        {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"$title"}]}}},
        {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[${details.joinToString(",")}]}}}]"""

    private fun song(id: String, title: String, vararg details: String) =
        """{"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"$id"},${columns(title, details.toList())}}}"""

    private fun list(id: String, title: String, vararg details: String) = """{"musicResponsiveListItemRenderer":{
        "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
          {"url":"https://yt3/60","width":60},{"url":"https://yt3/226","width":226},{"url":"https://yt3/544","width":544}]}}},
        "overlay":{"playNavigationEndpoint":{"watchPlaylistEndpoint":{"playlistId":"$id"}}},${columns(title, details.toList())}}}"""

    private fun page(vararg items: String, next: String? = null) = """{"contents":{"sectionListRenderer":{"contents":[
        {"musicShelfRenderer":{"contents":[${items.joinToString(",")}]
        ${if (next == null) "" else ""","continuations":[{"nextContinuationData":{"continuation":"$next"}}]"""}}}]}}}"""

    @Test
    fun `reads songs with each artist, the album and the duration`() {
        val results = YouTubeSearch.parse(
            page(
                song("gg_STM48Ytk", "LA GRACIOSA", run("Quevedo", "ARTIST"), run(" y "), run("Elvis Crespo", "ARTIST"), run(" • "), run("EL BAIFO", "ALBUM"), run(" • "), run("4:18")),
                next = "next-page",
            ),
            YouTubeKind.SONGS,
        )

        assertEquals(
            listOf(YouTubeResult("gg_STM48Ytk", "LA GRACIOSA", "Quevedo, Elvis Crespo", detail = "4:18", album = "EL BAIFO")),
            results.items,
        )
        assertEquals("next-page", results.continuation)
    }

    @Test
    fun `reads videos, whose author may not be an artist`() {
        val results = YouTubeSearch.parse(
            page(song("Mw2cy_7rWF0", "Copenhague", run("flanagann", "USER_CHANNEL"), run(" • "), run("24 M de visualizaciones"), run(" • "), run("5:04"))),
            YouTubeKind.VIDEOS,
        )

        assertEquals(listOf(YouTubeResult("Mw2cy_7rWF0", "Copenhague", "flanagann", detail = "5:04")), results.items)
        assertNull(results.continuation)
    }

    @Test
    fun `reads albums and playlists, without mixes nor views`() {
        val albums = YouTubeSearch.parse(
            page(list("OLAK5uy_kGBb-yw7let", "Un Día en el Mundo", run("Álbum"), run(" • "), run("Vetusta Morla", "ARTIST"), run(" • "), run("2008"))),
            YouTubeKind.ALBUMS,
        )
        val playlists = YouTubeSearch.parse(
            page(
                list("PL8e7hpneVMuIzQRQBg13", "Lo mejor de Vetusta Morla", run("Sergi"), run(" • "), run("17 K visualizaciones")),
                list("RDCLAK5uy_kGBb-yw7let", "Mix", run("YouTube Music")),
            ),
            YouTubeKind.PLAYLISTS,
        )

        assertEquals(
            listOf(YouTubeResult("OLAK5uy_kGBb-yw7let", "Un Día en el Mundo", "Vetusta Morla", "Álbum", "2008", coverUrl = "https://yt3/226")),
            albums.items,
        )
        assertEquals(
            listOf(YouTubeResult("PL8e7hpneVMuIzQRQBg13", "Lo mejor de Vetusta Morla", "Sergi", "Playlist", coverUrl = "https://yt3/226")),
            playlists.items,
        )
    }

    @Test
    fun `reads the following pages, without repeated songs`() {
        val item = song("F0X5IOQDni4", "Copenhague", run("Vetusta Morla", "ARTIST"), run(" • "), run("5:35"))
        val results = YouTubeSearch.parse(
            """{"contents":{},"continuationContents":{"musicShelfContinuation":{"contents":[$item,$item]}}}""",
            YouTubeKind.SONGS,
        )

        assertEquals(listOf("F0X5IOQDni4"), results.items.map { it.id })
        assertNull(results.continuation)
    }

    @Test
    fun `the links are the ones the downloads understand`() {
        val song = YouTubeResult("Mw2cy_7rWF0", "", "")
        val album = YouTubeResult("OLAK5uy_kGBb-yw7let", "", "", "Álbum")

        assertEquals("Mw2cy_7rWF0", YouTubeIds.extractVideoId(song.url))
        assertNull(YouTubeIds.extractPlaylistId(song.url))
        assertEquals("OLAK5uy_kGBb-yw7let", YouTubeIds.extractPlaylistId(album.url))
    }
}
