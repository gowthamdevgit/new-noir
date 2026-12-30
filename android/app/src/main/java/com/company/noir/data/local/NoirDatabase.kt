package com.company.noir.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        LibraryItemEntity::class,
        WatchProgressEntity::class,
        SearchHistoryEntity::class,
        ExtensionEntity::class,
        LiveChannelEntity::class,
        LivePlaylistEntity::class,
        AudioSyncConfigEntity::class,
        SavedExternalAudioEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class NoirDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
    abstract fun watchProgressDao(): WatchProgressDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun extensionDao(): ExtensionDao
    abstract fun liveTvDao(): LiveTvDao
    abstract fun audioSyncDao(): AudioSyncDao
    abstract fun savedExternalAudioDao(): SavedExternalAudioDao

    companion object {
        @Volatile
        private var INSTANCE: NoirDatabase? = null

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saved_external_audio` (
                        `id` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `contentId` TEXT NOT NULL,
                        `tmdbId` INTEGER,
                        `imdbId` TEXT,
                        `movieTitle` TEXT NOT NULL,
                        `posterUrl` TEXT,
                        `seasonNumber` INTEGER,
                        `episodeNumber` INTEGER,
                        `sourceIdentifier` TEXT NOT NULL,
                        `audioTrackId` TEXT NOT NULL,
                        `language` TEXT NOT NULL,
                        `codec` TEXT,
                        `channels` TEXT,
                        `bitrate` INTEGER,
                        `durationMs` INTEGER NOT NULL,
                        `audioOffsetMs` INTEGER NOT NULL,
                        `relativeFilePath` TEXT NOT NULL,
                        `fileSize` INTEGER NOT NULL,
                        `downloadStatus` TEXT NOT NULL,
                        `downloadedBytes` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `lastPlayedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_saved_external_audio_user_content` ON `saved_external_audio` (`userId`, `contentId`)"
                )
            }
        }

        fun getInstance(context: Context): NoirDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NoirDatabase::class.java,
                    "noir_database.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
