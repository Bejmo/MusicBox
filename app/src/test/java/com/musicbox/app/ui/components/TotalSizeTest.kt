package com.musicbox.app.ui.components

import com.musicbox.app.data.MusicTrack
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TotalSizeTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun track(id: String, path: String) = MusicTrack(id, id, "", "", 0L, path, null, addedAt = 0L)

    @Test
    fun `repeated songs count once and the ones without audio nothing`() {
        val one = folder.newFile("one").apply { writeBytes(ByteArray(100)) }.path
        val two = folder.newFile("two").apply { writeBytes(ByteArray(50)) }.path
        val missing = File(folder.root, "missing").path
        assertEquals(150L, totalSizeBytes(listOf(track("1", one), track("1", one), track("2", two), track("3", missing), track("4", ""))))
    }
}
