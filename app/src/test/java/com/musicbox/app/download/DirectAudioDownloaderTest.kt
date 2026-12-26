package com.musicbox.app.download

import com.musicbox.app.youtube.ResolvedYouTubeAudio
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DirectAudioDownloaderTest {
    @get:Rule val folder = TemporaryFolder()

    private fun audio(mimeType: String) = ResolvedYouTubeAudio("song", "", "", 0L, audioUrl = null, mimeType = mimeType)

    @Test
    fun `takes a song from the cache only if it is whole and in the same format`() = runBlocking<Unit> {
        val cache = folder.newFolder("cache")
        val music = File(folder.root, "music")
        File(cache, "song.m4a.part").writeText("half")
        assertNull(DirectAudioDownloader().copyFrom(cache, audio("audio/mp4"), music))

        File(cache, "song.m4a").writeText("whole")
        assertNull(DirectAudioDownloader().copyFrom(cache, audio("audio/webm"), music))
        assertEquals("whole", DirectAudioDownloader().copyFrom(cache, audio("audio/mp4"), music)?.readText())
        assertEquals(listOf("song.m4a"), music.list()?.toList())
    }
}
