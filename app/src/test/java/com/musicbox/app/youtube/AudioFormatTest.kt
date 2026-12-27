package com.musicbox.app.youtube

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioFormatTest {
    private val m4a = "audio/mp4; codecs=\"mp4a.40.2\""
    private val opus = "audio/webm; codecs=\"opus\""
    private val vorbis = "audio/webm; codecs=\"vorbis\""
    private val video = "video/webm; codecs=\"vp9\""

    private fun candidates(preferred: AudioFormat, vararg offered: String) =
        audioCandidates(offered.toList(), preferred) { it }

    @Test
    fun `each preference takes its own format when offered`() {
        assertEquals(listOf(m4a), candidates(AudioFormat.M4A, video, opus, m4a))
        assertEquals(listOf(opus, opus), candidates(AudioFormat.OPUS, video, opus, m4a, opus))
    }

    @Test
    fun `without opus both preferences take m4a`() {
        assertEquals(listOf(m4a), candidates(AudioFormat.OPUS, video, vorbis, m4a))
        assertEquals(listOf(m4a), candidates(AudioFormat.M4A, video, m4a))
    }

    @Test
    fun `m4a preference never takes opus`() {
        assertEquals(emptyList<String>(), candidates(AudioFormat.M4A, video, opus))
    }

    @Test
    fun `saving takes the light opus and never a light m4a`() {
        fun choose(quality: AudioQuality, vararg offered: Pair<String, Int>) =
            chooseAudio(audioCandidates(offered.toList(), quality.format) { it.first }, quality, { it.first }, { it.second })?.second

        val offered = arrayOf(m4a to 49_000, m4a to 130_000, opus to 54_000, opus to 71_000, opus to 139_000)
        assertEquals(130_000, choose(AudioQuality.NORMAL, *offered))
        assertEquals(71_000, choose(AudioQuality.SAVER, *offered))
        assertEquals(120_000, choose(AudioQuality.SAVER, m4a to 130_000, opus to 120_000, opus to 139_000))
        assertEquals(130_000, choose(AudioQuality.SAVER, m4a to 49_000, m4a to 130_000))
    }

    @Test
    fun `saved mime types map back to their format`() {
        AudioFormat.entries.forEach { assertEquals(it, AudioFormat.fromMimeType(it.mimeType)) }
        assertEquals("webm", AudioFormat.fromMimeType("audio/webm").extension)
    }
}
