package com.musicbox.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [MusicTrack::class, MusicPlaylist::class, PlaylistTrack::class],
    version = 2,
    exportSchema = false,
)
abstract class MusicBoxDatabase : RoomDatabase() {
    abstract fun musicBoxDao(): MusicBoxDao

    companion object {
        private val MIGRATION_1_2 =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE tracks ADD COLUMN year INTEGER")
                    db.execSQL("ALTER TABLE tracks ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE playlists ADD COLUMN sourcePlaylistId TEXT")
                    db.execSQL("ALTER TABLE playlists ADD COLUMN sourceUrl TEXT")
                    db.execSQL("ALTER TABLE playlists ADD COLUMN lastSyncedAt INTEGER")
                }
            }

        @Volatile
        private var instance: MusicBoxDatabase? = null

        fun getInstance(context: Context): MusicBoxDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    MusicBoxDatabase::class.java,
                    "musicbox.db",
                ).addMigrations(MIGRATION_1_2).build().also { instance = it }
            }
    }
}
