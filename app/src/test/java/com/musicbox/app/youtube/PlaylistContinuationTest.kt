package com.musicbox.app.youtube

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaylistContinuationTest {
    private fun token(json: String) = findPlaylistContinuation(JSONObject(json))

    @Test
    fun `token nested in an innertube command is found`() {
        val page = """{"contents":[{"lockupViewModel":{}},{"continuationItemViewModel":{"continuationCommand":
            {"innertubeCommand":{"continuationCommand":{"token":"next"}}}}}]}"""

        assertEquals("next", token(page))
    }

    @Test
    fun `token of the older renderer is found`() {
        val page = """{"contents":[{"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"next"}}}}]}"""

        assertEquals("next", token(page))
    }

    @Test
    fun `token of the recommended playlists is ignored`() {
        val more = """{"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"%s"}}}}"""
        fun page(songs: String) =
            """{"sectionListRenderer":{"contents":[{"itemSectionRenderer":{"contents":[$songs]}},${more.format("recommended")}]}}"""

        assertNull(token(page("""{"lockupViewModel":{}}""")))
        assertEquals("next", token(page("""{"lockupViewModel":{}},${more.format("next")}""")))
    }

    @Test
    fun `last page has no token`() {
        assertNull(token("""{"contents":[{"lockupViewModel":{}}]}"""))
    }
}
