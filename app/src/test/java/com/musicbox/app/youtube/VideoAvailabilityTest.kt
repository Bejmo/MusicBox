package com.musicbox.app.youtube

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoAvailabilityTest {
    @Test
    fun `removed, blocked and sign-in videos are unavailable`() {
        assertTrue(isVideoUnavailable("ERROR", "Video unavailable"))
        assertTrue(isVideoUnavailable("UNPLAYABLE", "The uploader has not made this video available in your country"))
        assertTrue(isVideoUnavailable("LOGIN_REQUIRED", "Please sign in"))
    }

    @Test
    fun `only the bot check stops every download`() {
        assertTrue(isBotCheck("LOGIN_REQUIRED", "Sign in to confirm you’re not a bot"))
        assertFalse(isBotCheck("LOGIN_REQUIRED", "Please sign in"))
        assertFalse(isBotCheck("UNPLAYABLE", "The page needs to be reloaded."))
    }

    @Test
    fun `a rejected attestation is told from other refusals`() {
        assertTrue(isAttestationRejected("UNPLAYABLE", "The page needs to be reloaded."))
        assertFalse(isAttestationRejected("UNPLAYABLE", "The uploader has not made this video available in your country"))
        assertFalse(isAttestationRejected("LOGIN_REQUIRED", "Sign in to confirm you’re not a bot"))
    }

    @Test
    fun `refusals of the session can be tried again`() {
        assertFalse(isVideoUnavailable("LOGIN_REQUIRED", "Sign in to confirm you’re not a bot"))
        assertFalse(isVideoUnavailable("UNPLAYABLE", "The page needs to be reloaded."))
    }
}
