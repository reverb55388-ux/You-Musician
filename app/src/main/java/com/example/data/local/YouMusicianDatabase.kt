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
 * so existing music, playlists, favorites, and sync logs are never deleted during updates.
 */
@Database(
    entities = [
        TrackEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        SyncLogEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class YouMusicianDatabase : RoomDatabase() {
    abstract fun youMusicianDao(): YouMusicianDao

    companion object {
        const val DB_NAME = "you_musician.db"

        /**
         * Non-destructive migration from v1 to v2 adding Telegram catalog & organization fields.
         * Preserves all existing tracks, playlists, favorites, play counts, and sync history.
         */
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

        @Volatile
        private var instance: YouMusicianDatabase? = null

        fun getInstance(context: Context): YouMusicianDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    YouMusicianDatabase::class.java,
                    DB_NAME,
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
