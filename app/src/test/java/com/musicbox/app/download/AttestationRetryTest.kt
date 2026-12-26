package com.musicbox.app.download

import com.musicbox.app.youtube.AttestationRejectedException
import com.musicbox.app.youtube.DownloadsRefusedException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AttestationRetryTest {
    private val retry = AttestationRetry()
    private val attempts = mutableListOf<Boolean>()

    /** A song that YouTube rejects the first [rejections] times. */
    private fun download(rejections: Int): String = runBlocking {
        var left = rejections
        retry.run { fresh ->
            attempts += fresh
            if (left-- > 0) throw AttestationRejectedException()
            "ok"
        }
    }

    @Test
    fun `a rejected song is tried once more with a fresh attestation`() {
        assertEquals("ok", download(rejections = 1))
        assertEquals(listOf(false, true), attempts)
    }

    @Test
    fun `an accepted song is asked for once`() {
        assertEquals("ok", download(rejections = 0))
        assertEquals(listOf(false), attempts)
    }

    @Test
    fun `the second song in a row that stays rejected stops the downloads`() {
        assertThrows(AttestationRejectedException::class.java) { download(rejections = 2) }
        assertThrows(DownloadsRefusedException::class.java) { download(rejections = 2) }
        assertEquals(4, attempts.size)
    }

    @Test
    fun `one bad song among good ones never stops the downloads`() {
        repeat(3) {
            assertThrows(AttestationRejectedException::class.java) { download(rejections = 2) }
            assertEquals("ok", download(rejections = 0))
        }
    }

    @Test
    fun `after stopping, one song alone does not stop them again`() {
        assertThrows(AttestationRejectedException::class.java) { download(rejections = 2) }
        assertThrows(DownloadsRefusedException::class.java) { download(rejections = 2) }
        assertThrows(AttestationRejectedException::class.java) { download(rejections = 2) }
    }

    @Test
    fun `other failures are not tried again`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { retry.run<Unit> { attempts += it; throw IllegalArgumentException() } }
        }
        assertEquals(listOf(false), attempts)
    }
}
