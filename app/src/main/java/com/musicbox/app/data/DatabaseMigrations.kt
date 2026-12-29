package com.musicbox.app.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Schema history of [MusicBoxDatabase]. Append new migrations; never edit a released one. */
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

private val MIGRATION_10_11 =
    object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE playlist_tracks ADD COLUMN listingTitle TEXT")
            db.execSQL("ALTER TABLE playlist_tracks ADD COLUMN listingArtist TEXT")
            db.execSQL("ALTER TABLE playlist_tracks ADD COLUMN listingDurationMs INTEGER")
        }
    }

private val MIGRATION_11_12 =
    object : Migration(11, 12) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS track_lyrics (trackId TEXT NOT NULL, synced TEXT, plain TEXT, instrumental INTEGER NOT NULL, offsetMs INTEGER NOT NULL, checkedAt INTEGER NOT NULL, PRIMARY KEY(trackId), FOREIGN KEY(trackId) REFERENCES tracks(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
            )
        }
    }

/** Lyrics show half a second earlier by default. Those that the user had adjusted stay as they are. */
private val MIGRATION_12_13 =
    object : Migration(12, 13) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("UPDATE track_lyrics SET offsetMs = 500 WHERE offsetMs = 0")
        }
    }

private val MIGRATION_13_14 =
    object : Migration(13, 14) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS track_plays (trackId TEXT NOT NULL, playedAt INTEGER NOT NULL, PRIMARY KEY(trackId), FOREIGN KEY(trackId) REFERENCES tracks(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
            )
        }
    }

/** Lyrics without an offset of their own follow the one in the settings. Half a second was the default until now. */
private val MIGRATION_14_15 =
    object : Migration(14, 15) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE track_lyrics_new (trackId TEXT NOT NULL, synced TEXT, plain TEXT, instrumental INTEGER NOT NULL, offsetMs INTEGER, checkedAt INTEGER NOT NULL, PRIMARY KEY(trackId), FOREIGN KEY(trackId) REFERENCES tracks(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
            )
            db.execSQL(
                "INSERT INTO track_lyrics_new (trackId, synced, plain, instrumental, offsetMs, checkedAt) SELECT trackId, synced, plain, instrumental, NULLIF(offsetMs, 500), checkedAt FROM track_lyrics",
            )
            db.execSQL("DROP TABLE track_lyrics")
            db.execSQL("ALTER TABLE track_lyrics_new RENAME TO track_lyrics")
        }
    }

private val MIGRATION_15_16 =
    object : Migration(15, 16) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS missing_tracks (id TEXT NOT NULL, playlistId TEXT NOT NULL, title TEXT NOT NULL, artist TEXT NOT NULL, durationMs INTEGER NOT NULL, position INTEGER NOT NULL, chosenId TEXT, PRIMARY KEY(id), FOREIGN KEY(playlistId) REFERENCES playlists(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS index_missing_tracks_playlistId ON missing_tracks (playlistId)")
        }
    }

private val MIGRATION_16_17 =
    object : Migration(16, 17) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE missing_tracks ADD COLUMN sourceId TEXT")
            db.execSQL("CREATE TABLE IF NOT EXISTS song_matches (sourceId TEXT NOT NULL, trackId TEXT NOT NULL, PRIMARY KEY(sourceId))")
        }
    }

private val MIGRATION_17_18 =
    object : Migration(17, 18) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE playlists ADD COLUMN artworkUri TEXT")
        }
    }

internal val DatabaseMigrations: Array<Migration> = arrayOf(
    MIGRATION_1_2,
    MIGRATION_2_3,
    MIGRATION_3_4,
    MIGRATION_4_5,
    MIGRATION_5_6,
    MIGRATION_6_7,
    MIGRATION_7_8,
    MIGRATION_8_9,
    MIGRATION_9_10,
    MIGRATION_10_11,
    MIGRATION_11_12,
    MIGRATION_12_13,
    MIGRATION_13_14,
    MIGRATION_14_15,
    MIGRATION_15_16,
    MIGRATION_16_17,
    MIGRATION_17_18,
)
