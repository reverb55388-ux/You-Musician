package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.PlaylistEntity
import com.example.data.model.PlaylistTrackCrossRef
import com.example.data.model.SyncLogEntity
import com.example.data.model.TrackEntity

/**
 * Local persistent database for You Musician.
 *
 * SAFETY GUARANTEE: Never call fallbackToDestructiveMigration().
 * Future schema changes MUST provide an explicit Migration(oldVersion, newVersion)
 * so existing music, playlists, favorites, and sync logs are never deleted during updates.
 */
@Database(
    entities = [
        TrackEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        SyncLogEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class YouMusicianDatabase : RoomDatabase() {
    abstract fun youMusicianDao(): YouMusicianDao

    companion object {
        const val DB_NAME = "you_musician.db"

        @Volatile
        private var instance: YouMusicianDatabase? = null

        fun getInstance(context: Context): YouMusicianDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    YouMusicianDatabase::class.java,
                    DB_NAME,
                )
                    // Explicitly preserve all user data on schema updates.
                    .addMigrations(/* Add future Migration(1, 2) here */)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
