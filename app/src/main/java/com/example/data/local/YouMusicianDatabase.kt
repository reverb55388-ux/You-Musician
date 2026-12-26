package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.InstalledPluginEntity
import com.example.data.model.PlaylistEntity
import com.example.data.model.PlaylistTrackCrossRef
import com.example.data.model.PluginErrorLogEntity
import com.example.data.model.SyncLogEntity
import com.example.data.model.TelegramChannelEntity
import com.example.data.model.TrackEntity

/**
 * Local persistent database for You Musician.
 *
 * SAFETY GUARANTEE: Never call fallbackToDestructiveMigration().
 * Every schema change MUST provide an explicit Migration(oldVersion, newVersion)
 * so existing music, videos, images, playlists, favorites, and sync logs are never deleted.
 */
@Database(
    entities = [
        TrackEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        SyncLogEntity::class,
        InstalledPluginEntity::class,
        PluginErrorLogEntity::class,
        TelegramChannelEntity::class,
    ],
    version = 6,
    exportSchema = false,
)
abstract class YouMusicianDatabase : RoomDatabase() {
    abstract fun youMusicianDao(): YouMusicianDao

    companion object {
        const val DB_NAME = "you_musician.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN songId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tracks ADD COLUMN country TEXT NOT NULL DEFAULT 'Unknown'")
                db.execSQL("ALTER TABLE tracks ADD COLUMN language TEXT NOT NULL DEFAULT 'Unknown'")
                db.execSQL("ALTER TABLE tracks ADD COLUMN genre TEXT NOT NULL DEFAULT 'Unknown'")
                db.execSQL("ALTER TABLE tracks ADD COLUMN originalFilename TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tracks ADD COLUMN telegramFileUniqueId TEXT")
                db.execSQL("ALTER TABLE tracks ADD COLUMN uploadedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_tracks_telegramFileUniqueId ON tracks(telegramFileUniqueId)",
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN mediaType TEXT NOT NULL DEFAULT 'AUDIO'")
                db.execSQL("ALTER TABLE tracks ADD COLUMN caption TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tracks ADD COLUMN width INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tracks ADD COLUMN height INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tracks ADD COLUMN lastPositionMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tracks ADD COLUMN telegramPostUrl TEXT")
                db.execSQL("ALTER TABLE tracks ADD COLUMN downloadable INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE tracks ADD COLUMN streamWarning TEXT")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_tracks_mediaType ON tracks(mediaType)",
                )
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `installed_plugins` (
                        `pluginId` TEXT NOT NULL,
                        `installedVersion` TEXT NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `grantedPermissionsCsv` TEXT NOT NULL,
                        `isDeclarative` INTEGER NOT NULL,
                        `declarativeManifestJson` TEXT NOT NULL,
                        `signatureSha256` TEXT NOT NULL,
                        `installedAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `failureCount` INTEGER NOT NULL,
                        `lastError` TEXT,
                        PRIMARY KEY(`pluginId`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `plugin_error_logs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `pluginId` TEXT NOT NULL,
                        `level` TEXT NOT NULL,
                        `operation` TEXT NOT NULL,
                        `message` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN driveFileId TEXT")
                db.execSQL("ALTER TABLE tracks ADD COLUMN driveFolderId TEXT")
                db.execSQL("ALTER TABLE tracks ADD COLUMN driveFolderName TEXT")
                db.execSQL("ALTER TABLE tracks ADD COLUMN driveWebViewUrl TEXT")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_tracks_driveFileId ON tracks(driveFileId)",
                )
            }
        }

        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN externalTrackId TEXT")
                db.execSQL("ALTER TABLE tracks ADD COLUMN externalPlaybackUrl TEXT")
                db.execSQL("ALTER TABLE tracks ADD COLUMN availabilityStatus TEXT NOT NULL DEFAULT 'AVAILABLE'")
                db.execSQL("ALTER TABLE tracks ADD COLUMN sourceChannelId TEXT")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_tracks_externalTrackId ON tracks(externalTrackId)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_tracks_sourceType ON tracks(sourceType)",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `telegram_channels` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `channelUrl` TEXT NOT NULL,
                        `handle` TEXT NOT NULL,
                        `isPrivate` INTEGER NOT NULL,
                        `isVerified` INTEGER NOT NULL,
                        `botIsAdmin` INTEGER NOT NULL,
                        `trackCount` INTEGER NOT NULL,
                        `lastSyncedAt` TEXT NOT NULL,
                        `lastError` TEXT,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }

        @Volatile
        private var instance: YouMusicianDatabase? = null

        fun getInstance(context: Context): YouMusicianDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    YouMusicianDatabase::class.java,
                    DB_NAME,
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                    )
                    .build()
                    .also { instance = it }
            }
        }
    }
}
