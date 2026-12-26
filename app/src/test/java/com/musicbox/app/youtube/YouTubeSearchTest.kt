package com.musicbox.app.youtube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YouTubeSearchTest {
    private fun video(id: String, length: String? = "5:04") = """{"videoRenderer":{"videoId":"$id",
        "title":{"runs":[{"text":"Copen"},{"text":"hague"}]},"ownerText":{"runs":[{"text":"Vetusta Morla - Topic"}]}
        ${if (length == null) "" else ""","lengthText":{"simpleText":"$length"}"""}}}"""

    private fun lockup(id: String, type: String = "PLAYLIST") = """{"lockupViewModel":{"contentId":"$id",
        "contentType":"LOCKUP_CONTENT_TYPE_$type",
        "contentImage":{"collectionThumbnailViewModel":{"primaryThumbnail":{"thumbnailViewModel":{
          "image":{"sources":[{"url":"https:\/\/i.ytimg.com\/vi\/EY3up4unFDA\/hq720.jpg"}]},
          "overlays":[{"thumbnailOverlayBadgeViewModel":{"thumbnailBadges":[{"thumbnailBadgeViewModel":{"text":"12 vídeos"}}]}}]}}}},
        "metadata":{"lockupMetadataViewModel":{"title":{"content":"Un día en el mundo"},"metadata":{"contentMetadataViewModel":{
          "metadataRows":[{"metadataParts":[{"text":{"content":"Flomar "}},{"text":{"content":"Lista de reproducción"}}]}]}}}}}}"""

    private val more = """{"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"next-page"}}}}"""

    private fun firstPage(vararg items: String) =
        """{"contents":{"sectionListRenderer":{"contents":[{"itemSectionRenderer":{"contents":[${items.joinToString(",")}]}},$more]}}}"""

    @Test
    fun `reads videos and playlists in order`() {
        val results = YouTubeSearch.parse(firstPage(video("Mw2cy_7rWF0"), lockup("PLP2nKchGNoj_Y4")))

        assertEquals(
            listOf(
                YouTubeResult("Mw2cy_7rWF0", "Copenhague", "Vetusta Morla", false, "5:04", "Mw2cy_7rWF0"),
                YouTubeResult("PLP2nKchGNoj_Y4", "Un día en el mundo", "Flomar", true, "12 vídeos", "EY3up4unFDA"),
            ),
            results.items,
        )
        assertEquals("next-page", results.continuation)
    }

    @Test
    fun `leaves out live streams, mixes, courses and repeated videos`() {
        val results = YouTubeSearch.parse(
            firstPage(video("Mw2cy_7rWF0"), video("AAAAAAAAAAA", length = null), lockup("RDMw2cy_7rWF0"), lockup("PLWoHQiLtE7dI", "COURSE"), video("Mw2cy_7rWF0")),
        )

        assertEquals(listOf("Mw2cy_7rWF0"), results.items.map { it.id })
    }

    @Test
    fun `reads the following pages, and the last one has no more`() {
        val results = YouTubeSearch.parse(
            """{"onResponseReceivedCommands":[{"appendContinuationItemsAction":{"continuationItems":[
                {"itemSectionRenderer":{"contents":[${video("F0X5IOQDni4")}]}}]}}]}""",
        )

        assertEquals(listOf("F0X5IOQDni4"), results.items.map { it.id })
        assertNull(results.continuation)
    }

    @Test
    fun `the links are the ones the downloads understand`() {
        val (video, playlist) = YouTubeSearch.parse(firstPage(video("Mw2cy_7rWF0"), lockup("PLP2nKchGNoj_Y4"))).items

        assertEquals("Mw2cy_7rWF0", YouTubeIds.extractVideoId(video.url))
        assertNull(YouTubeIds.extractPlaylistId(video.url))
        assertEquals("PLP2nKchGNoj_Y4", YouTubeIds.extractPlaylistId(playlist.url))
    }
}
