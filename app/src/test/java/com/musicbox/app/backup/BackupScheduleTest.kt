package com.musicbox.app.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupScheduleTest {
    private val day = 24 * 60 * 60 * 1_000L
    private val now = 100 * day

    @Test
    fun `a backup is due once its time has passed`() {
        assertFalse(BackupFrequency.WEEKLY.isDue(now - 7 * day + 1, now))
        assertTrue(BackupFrequency.WEEKLY.isDue(now - 7 * day, now))
        assertTrue(BackupFrequency.DAILY.isDue(0L, now))
        assertFalse(BackupFrequency.NEVER.isDue(0L, now))
    }

    @Test
    fun `setting the clock back does not stop the backups`() {
        assertTrue(BackupFrequency.MONTHLY.isDue(now + day, now))
    }

    @Test
    fun `only the latest backups are kept`() {
        assertEquals(emptyList<Int>(), outdatedBackups((1..5).toList()))
        assertEquals(listOf(1, 2), outdatedBackups((1..7).toList()))
    }
}
