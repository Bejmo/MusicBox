package com.musicbox.app.download

import android.content.Context
import androidx.core.content.edit
import com.musicbox.app.youtube.AudioQuality
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The quality of the next downloads, kept with the player preferences. */
class DownloadSettings(context: Context) {
    private val preferences = context.getSharedPreferences("musicbox_player", Context.MODE_PRIVATE)
    private val mutableQuality = MutableStateFlow(
        AudioQuality.entries.firstOrNull { it.name == preferences.getString(QUALITY_KEY, null) } ?: AudioQuality.NORMAL,
    )
    val quality = mutableQuality.asStateFlow()

    fun setQuality(quality: AudioQuality) {
        preferences.edit { putString(QUALITY_KEY, quality.name) }
        mutableQuality.value = quality
    }

    private companion object {
        const val QUALITY_KEY = "download_quality"
    }
}
