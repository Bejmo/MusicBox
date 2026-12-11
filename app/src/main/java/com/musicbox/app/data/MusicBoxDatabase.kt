package com.musicbox.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [MusicTrack::class, MusicPlaylist::class, PlaylistTrack::class],
    version = 1,
    exportSchema = false,
)
abstract class MusicBoxDatabase : RoomDatabase() {
    abstract fun musicBoxDao(): MusicBoxDao

    companion object {
        @Volatile
        private var instance: MusicBoxDatabase? = null

        fun getInstance(context: Context): MusicBoxDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    MusicBoxDatabase::class.java,
                    "musicbox.db",
                ).build().also { instance = it }
            }
    }
}
