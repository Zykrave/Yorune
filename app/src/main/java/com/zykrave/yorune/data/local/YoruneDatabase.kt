package com.zykrave.yorune.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AudioTrackEntity::class,
        VideoItemEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        PlaybackQueueItemEntity::class,
        LyricsEntity::class,
        VideoBookmarkEntity::class,
        PlaybackProfileEntity::class,
        PlaybackHistoryEntity::class,
        AchievementEntity::class,
        ScanFolderEntity::class,
        SearchHistoryEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class YoruneDatabase : RoomDatabase() {
    abstract fun audioTrackDao(): AudioTrackDao
    abstract fun videoItemDao(): VideoItemDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun queueDao(): QueueDao
    abstract fun lyricsDao(): LyricsDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun playbackProfileDao(): PlaybackProfileDao
    abstract fun statsAndHistoryDao(): StatsAndHistoryDao
    abstract fun scanFolderDao(): ScanFolderDao
    abstract fun searchHistoryDao(): SearchHistoryDao

    companion object {
        const val DB_NAME = "yorune_media.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE video_items ADD COLUMN dateModifiedSec INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_audio_tracks_lastPlayedAt ON audio_tracks(lastPlayedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_audio_tracks_isFavorite ON audio_tracks(isFavorite)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_audio_tracks_dateAddedSec ON audio_tracks(dateAddedSec)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_audio_tracks_album ON audio_tracks(album)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_audio_tracks_artist ON audio_tracks(artist)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_audio_tracks_folderPath ON audio_tracks(folderPath)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_video_items_lastWatchedAt ON video_items(lastWatchedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_video_items_folderPath ON video_items(folderPath)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_video_items_dateAddedSec ON video_items(dateAddedSec)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_video_items_isFavorite ON video_items(isFavorite)")
            }
        }

        /**
         * Explicit migration registry so future schema versions preserve user data
         * cleanly without destructive fallback wipes.
         */
        val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3)

        @Volatile
        private var instance: YoruneDatabase? = null

        fun getInstance(context: Context): YoruneDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    YoruneDatabase::class.java,
                    DB_NAME
                )
                    .addMigrations(*ALL_MIGRATIONS)
                    .build()
                    .also { instance = it }
            }
        }

        fun createInMemory(context: Context): YoruneDatabase {
            return Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                YoruneDatabase::class.java
            ).allowMainThreadQueries().build()
        }

        val DEFAULT_PROFILES = listOf(
            PlaybackProfileEntity(
                name = "Cream Ink Flat",
                eqEnabled = false,
                bandLevelsCsv = "0,0,0,0,0,0,0,0,0,0",
                bassBoost = 0,
                trebleBoost = 0,
                playbackSpeed = 1.0f,
                crossfadeSeconds = 3,
                normalizeVolume = false,
                isBuiltIn = true
            ),
            PlaybackProfileEntity(
                name = "Late Night Warmth",
                eqEnabled = true,
                bandLevelsCsv = "3,2,1,0,-1,-1,0,1,2,1",
                bassBoost = 350,
                trebleBoost = 100,
                playbackSpeed = 1.0f,
                crossfadeSeconds = 4,
                normalizeVolume = true,
                isBuiltIn = true
            ),
            PlaybackProfileEntity(
                name = "Vocal Clarity",
                eqEnabled = true,
                bandLevelsCsv = "-2,-1,0,2,4,4,2,1,0,-1",
                bassBoost = 0,
                trebleBoost = 250,
                playbackSpeed = 1.0f,
                crossfadeSeconds = 2,
                normalizeVolume = true,
                isBuiltIn = true
            ),
            PlaybackProfileEntity(
                name = "Deep Bass Studio",
                eqEnabled = true,
                bandLevelsCsv = "6,5,3,1,0,0,1,2,3,2",
                bassBoost = 650,
                trebleBoost = 150,
                playbackSpeed = 1.0f,
                crossfadeSeconds = 3,
                normalizeVolume = false,
                isBuiltIn = true
            ),
            PlaybackProfileEntity(
                name = "Acoustic Crisp",
                eqEnabled = true,
                bandLevelsCsv = "1,1,0,1,2,2,3,4,4,3",
                bassBoost = 150,
                trebleBoost = 350,
                playbackSpeed = 1.0f,
                crossfadeSeconds = 3,
                normalizeVolume = false,
                isBuiltIn = true
            )
        )
    }
}
