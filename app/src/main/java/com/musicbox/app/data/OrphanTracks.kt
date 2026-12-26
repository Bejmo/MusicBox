package com.musicbox.app.data

import android.content.Context
import androidx.core.content.edit

/** Tracks that lost their last playlist while they were playing or queued, to delete once the player lets them go. */
class OrphanTracks(stored: Set<String>, private val save: (Set<String>) -> Unit) {
    var ids: Set<String> = stored.toSet()
        private set

    fun add(trackId: String) = change(ids + trackId)

    fun remove(trackId: String) = change(ids - trackId)

    private fun change(changed: Set<String>) {
        if (changed == ids) return
        ids = changed
        save(changed)
    }

    companion object {
        private const val KEY = "orphan_tracks"

        /** Kept with the player preferences, so that closing the app does not forget them. */
        fun stored(context: Context): OrphanTracks {
            val preferences = context.getSharedPreferences("musicbox_player", Context.MODE_PRIVATE)
            return OrphanTracks(preferences.getStringSet(KEY, null).orEmpty()) { preferences.edit { putStringSet(KEY, it) } }
        }
    }
}
