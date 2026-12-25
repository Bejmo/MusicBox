package com.musicbox.app.lyrics

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Whether the current verse shows under the cover, and the lyrics in the car, kept with the player preferences. */
class LyricsSettings(context: Context) {
    private val preferences = context.getSharedPreferences("musicbox_player", Context.MODE_PRIVATE)
    private val mutableVerseVisible = MutableStateFlow(preferences.getBoolean(VERSE_KEY, false))
    val verseVisible = mutableVerseVisible.asStateFlow()

    private val mutableCarLyricsVisible = MutableStateFlow(preferences.getBoolean(CAR_KEY, false))
    val carLyricsVisible = mutableCarLyricsVisible.asStateFlow()

    fun setVerseVisible(visible: Boolean) {
        preferences.edit { putBoolean(VERSE_KEY, visible) }
        mutableVerseVisible.value = visible
    }

    fun setCarLyricsVisible(visible: Boolean) {
        preferences.edit { putBoolean(CAR_KEY, visible) }
        mutableCarLyricsVisible.value = visible
    }

    private companion object {
        const val VERSE_KEY = "lyrics_verse_visible"
        const val CAR_KEY = "car_lyrics_visible"
    }
}
