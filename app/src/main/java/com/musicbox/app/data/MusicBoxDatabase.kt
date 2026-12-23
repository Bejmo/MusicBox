package com.musicbox.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [MusicTrack::class, MusicPlaylist::class, PlaylistTrack::class, PlaybackQueueEntry::class, PlaybackSessionEntity::class],
    version = 10,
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

        private val MIGRATION_2_3 =
            object : Migration(2, 3) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS playback_queue (position INTEGER NOT NULL, trackId TEXT NOT NULL, sourcePlaylistId TEXT, sourceType TEXT NOT NULL DEFAULT 'LIBRARY', PRIMARY KEY(position), FOREIGN KEY(trackId) REFERENCES tracks(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
                    )
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_playback_queue_trackId ON playback_queue(trackId)")
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS playback_session (id INTEGER NOT NULL, currentTrackId TEXT, currentSourceType TEXT NOT NULL DEFAULT 'LIBRARY', currentSourcePlaylistId TEXT, autoSourceType TEXT NOT NULL DEFAULT 'LIBRARY', autoSourcePlaylistId TEXT, autoAnchorTrackId TEXT, manualQueueCursor INTEGER NOT NULL DEFAULT -1, positionMs INTEGER NOT NULL, PRIMARY KEY(id))",
                    )
                }
            }

        private val MIGRATION_3_4 =
            object : Migration(3, 4) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE playback_session ADD COLUMN repeatMode INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE playback_session ADD COLUMN shuffleEnabled INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE playback_session ADD COLUMN shuffleCycleSourceType TEXT")
                    db.execSQL("ALTER TABLE playback_session ADD COLUMN shuffleCyclePlaylistId TEXT")
                    db.execSQL("ALTER TABLE playback_session ADD COLUMN shufflePlayedTrackIds TEXT")
                }
            }

        private val MIGRATION_4_5 =
            object : Migration(4, 5) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE playback_session ADD COLUMN sleepTimerMode TEXT NOT NULL DEFAULT 'OFF'")
                    db.execSQL("ALTER TABLE playback_session ADD COLUMN sleepTimerDeadlineMs INTEGER")
                }
            }

        private val MIGRATION_5_6 =
            object : Migration(5, 6) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE playback_queue ADD COLUMN isCompleted INTEGER NOT NULL DEFAULT 0")
                    db.execSQL(
                        "UPDATE playback_queue SET isCompleted = 1 WHERE position < COALESCE(" +
                            "(SELECT position FROM playback_queue WHERE trackId = (SELECT currentTrackId FROM playback_session WHERE id = 1)), " +
                            "(SELECT manualQueueCursor + 1 FROM playback_session WHERE id = 1), 0)",
                    )
                }
            }

        private val MIGRATION_6_7 =
            object : Migration(6, 7) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE playlists ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0")
                    db.execSQL(
                        "UPDATE playlists SET sortOrder = (SELECT COUNT(*) - 1 FROM playlists AS earlier " +
                            "WHERE earlier.createdAt < playlists.createdAt OR " +
                            "(earlier.createdAt = playlists.createdAt AND earlier.id <= playlists.id))",
                    )
                }
            }

        private val MIGRATION_7_8 =
            object : Migration(7, 8) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("DROP INDEX IF EXISTS index_playback_queue_trackId")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_playback_queue_trackId ON playback_queue(trackId)")
                }
            }

        // "YouTube" era el valor de relleno cuando no se conocía el álbum.
        private val MIGRATION_8_9 =
            object : Migration(8, 9) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("UPDATE tracks SET album = '' WHERE album = 'YouTube'")
                }
            }

        private val MIGRATION_9_10 =
            object : Migration(9, 10) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE tracks ADD COLUMN albumChecked INTEGER NOT NULL DEFAULT 0")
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
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10).build().also { instance = it }
            }
    }
}
