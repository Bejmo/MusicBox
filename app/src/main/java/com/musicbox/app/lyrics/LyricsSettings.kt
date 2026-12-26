package com.musicbox.app.lyrics

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Whether the current verse shows under the cover, and the lyrics in the car, and their offset. Kept with the player preferences. */
class LyricsSettings(context: Context) {
    private val preferences = context.getSharedPreferences("musicbox_player", Context.MODE_PRIVATE)
    private val mutableVerseVisible = MutableStateFlow(preferences.getBoolean(VERSE_KEY, false))
    val verseVisible = mutableVerseVisible.asStateFlow()

    private val mutableCarLyricsVisible = MutableStateFlow(preferences.getBoolean(CAR_KEY, false))
    val carLyricsVisible = mutableCarLyricsVisible.asStateFlow()

    private val mutableOffsetMs = MutableStateFlow(preferences.getLong(OFFSET_KEY, 0L))

    /** For the lyrics without an offset of their own. Positive shows them earlier. */
    val offsetMs = mutableOffsetMs.asStateFlow()

    fun setOffset(offsetMs: Long) {
        val allowed = offsetMs.coerceIn(-MAX_OFFSET_MS, MAX_OFFSET_MS)
        preferences.edit { putLong(OFFSET_KEY, allowed) }
        mutableOffsetMs.value = allowed
    }

    fun setVerseVisible(visible: Boolean) {
        preferences.edit { putBoolean(VERSE_KEY, visible) }
        mutableVerseVisible.value = visible
    }

    fun setCarLyricsVisible(visible: Boolean) {
        preferences.edit { putBoolean(CAR_KEY, visible) }
        mutableCarLyricsVisible.value = visible
    }

    companion object {
        const val MAX_OFFSET_MS = 60_000L
        private const val VERSE_KEY = "lyrics_verse_visible"
        private const val CAR_KEY = "car_lyrics_visible"
        private const val OFFSET_KEY = "lyrics_offset_ms"
    }
}
