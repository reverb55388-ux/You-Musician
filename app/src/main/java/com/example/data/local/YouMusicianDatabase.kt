package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.PlaylistEntity
import com.example.data.model.PlaylistTrackCrossRef
import com.example.data.model.SyncLogEntity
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
    ],
    version = 3,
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

        @Volatile
        private var instance: YouMusicianDatabase? = null

        fun getInstance(context: Context): YouMusicianDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    YouMusicianDatabase::class.java,
                    DB_NAME,
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
