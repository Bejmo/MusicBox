package com.musicbox.app.backup

private const val DAY_MS = 24 * 60 * 60 * 1_000L

/** How often a backup is made by itself. */
enum class BackupFrequency(val label: String, internal val everyMs: Long?) {
    NEVER("Desactivada", null),
    DAILY("Cada día", DAY_MS),
    WEEKLY("Cada semana", 7 * DAY_MS),
    MONTHLY("Cada mes", 30 * DAY_MS),
    ;

    /** @param checkedAt when it was last seen that everything was saved. After [now] if the clock was changed. */
    fun isDue(checkedAt: Long, now: Long): Boolean = everyMs != null && now - checkedAt !in 0 until everyMs
}

/** The ones to delete of the automatic backups, which come from the oldest to the latest. */
internal fun <T> outdatedBackups(backups: List<T>): List<T> = backups.dropLast(KEPT_BACKUPS)

const val KEPT_BACKUPS = 5
