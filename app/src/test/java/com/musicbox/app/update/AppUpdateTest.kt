package com.musicbox.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateTest {
    private fun json(url: String) =
        """{"versionCode":10200,"versionName":"1.2.0","apkUrl":"$url","sha256":"ab","notes":"ignored"}"""

    @Test
    fun readsWhatTheWorkflowPublishes() {
        val update = AppUpdate.parse(json("https://example.com/MusicBox.apk"))
        assertEquals(AppUpdate(10200, "1.2.0", "https://example.com/MusicBox.apk", "ab"), update)
    }

    @Test
    fun onlyAHigherVersionIsNewer() {
        val update = AppUpdate.parse(json("https://example.com/MusicBox.apk"))
        assertTrue(update.isNewerThan(10199))
        assertFalse(update.isNewerThan(10200))
        assertFalse(update.isNewerThan(20000))
    }

    @Test
    fun refusesAnApkWithoutHttps() {
        assertThrows(IllegalArgumentException::class.java) { AppUpdate.parse(json("http://example.com/MusicBox.apk")) }
    }
}
