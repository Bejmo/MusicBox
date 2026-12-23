package com.musicbox.app.download

import android.content.Context
import androidx.core.content.edit
import com.musicbox.app.youtube.AudioFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** User choices about downloads, kept with the player preferences. */
class DownloadSettings(context: Context) {
    private val preferences = context.getSharedPreferences("musicbox_player", Context.MODE_PRIVATE)
    private val mutableFormat = MutableStateFlow(
        AudioFormat.entries.firstOrNull { it.name == preferences.getString(FORMAT_KEY, null) } ?: AudioFormat.M4A,
    )
    val format = mutableFormat.asStateFlow()

    fun setFormat(format: AudioFormat) {
        preferences.edit { putString(FORMAT_KEY, format.name) }
        mutableFormat.value = format
    }

    private companion object {
        const val FORMAT_KEY = "download_format"
    }
}
