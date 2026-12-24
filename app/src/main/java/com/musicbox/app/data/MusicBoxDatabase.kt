package com.musicbox.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        MusicTrack::class,
        MusicPlaylist::class,
        PlaylistTrack::class,
        PlaybackQueueEntry::class,
        PlaybackSessionEntity::class,
        TrackLyrics::class,
    ],
    version = 12,
    exportSchema = false,
)
abstract class MusicBoxDatabase : RoomDatabase() {
    abstract fun musicBoxDao(): MusicBoxDao

    companion object {
        /** Call once per process; [com.musicbox.app.AppContainer] owns the instance. */
        fun create(context: Context): MusicBoxDatabase =
            Room.databaseBuilder(context.applicationContext, MusicBoxDatabase::class.java, "musicbox.db")
                .addMigrations(*DatabaseMigrations)
                .build()
    }
}
