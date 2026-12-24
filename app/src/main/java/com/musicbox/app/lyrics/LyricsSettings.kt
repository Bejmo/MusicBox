package com.musicbox.app.lyrics

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Whether the current verse shows under the cover, kept with the player preferences. */
class LyricsSettings(context: Context) {
    private val preferences = context.getSharedPreferences("musicbox_player", Context.MODE_PRIVATE)
    private val mutableVerseVisible = MutableStateFlow(preferences.getBoolean(VERSE_KEY, false))
    val verseVisible = mutableVerseVisible.asStateFlow()

    fun setVerseVisible(visible: Boolean) {
        preferences.edit { putBoolean(VERSE_KEY, visible) }
        mutableVerseVisible.value = visible
    }

    private companion object {
        const val VERSE_KEY = "lyrics_verse_visible"
    }
}
