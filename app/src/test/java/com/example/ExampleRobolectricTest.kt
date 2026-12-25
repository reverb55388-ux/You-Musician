package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.YouMusicianDatabase
import com.example.data.model.PlaylistEntity
import com.example.data.model.PlaylistTrackCrossRef
import com.example.data.model.TrackEntity
import com.example.player.MediaItemMapper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: YouMusicianDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, YouMusicianDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `app name matches You Musician`() {
        assertEquals("You Musician", context.getString(R.string.app_name))
    }

    @Test
    fun `playlist deletion preserves underlying audio tracks`() = runTest {
        val dao = db.youMusicianDao()
        val trackId = dao.insertTrack(
            TrackEntity(
                title = "Midnight Strings",
                artist = "You Musician Ensemble",
                album = "Studio Vol 1",
                category = "Instrumental",
                durationMs = 195_000L,
                uri = "content://audio/1",
                sourceType = "LOCAL",
                contentHash = "hash-1",
                metadataFingerprint = "meta-1",
            ),
        )
        val playlistId = dao.insertPlaylist(PlaylistEntity(name = "Practice Set"))
        dao.insertPlaylistTrackCrossRef(PlaylistTrackCrossRef(playlistId = playlistId, trackId = trackId, position = 0))

        dao.deletePlaylistById(playlistId)

        val remainingTracks = dao.observeAllTracks().first()
        val remainingPlaylists = dao.observePlaylistsWithTracks().first()
        assertEquals(1, remainingTracks.size)
        assertTrue(remainingPlaylists.isEmpty())
    }

    @Test
    fun `favorite toggle and media item mapping work properly`() = runTest {
        val dao = db.youMusicianDao()
        val trackId = dao.insertTrack(
            TrackEntity(
                title = "Morning Praise",
                artist = "Acoustic Trio",
                album = "Live Room",
                category = "Worship",
                durationMs = 240_000L,
                uri = "https://backend.example.com/api/tracks/file1/stream",
                sourceType = "TELEGRAM",
                telegramFileId = "file1",
                telegramFileUniqueId = "AgAD_unique_1",
                contentHash = "hash-tg-1",
                metadataFingerprint = "meta-tg-1",
            ),
        )
        dao.setFavorite(trackId, true)
        val stored = dao.getTrackById(trackId)
        assertNotNull(stored)
        assertTrue(stored!!.isFavorite)

        val foundByUnique = dao.findByTelegramFileUniqueId("AgAD_unique_1")
        assertNotNull(foundByUnique)
        assertEquals(trackId, foundByUnique!!.id)

        val mediaItem = MediaItemMapper.toMediaItem(stored)
        assertEquals(trackId.toString(), mediaItem.mediaId)
        assertEquals("Morning Praise", mediaItem.mediaMetadata.title.toString())
        assertEquals("Acoustic Trio", mediaItem.mediaMetadata.artist.toString())
    }

    @Test
    fun `manual metadata update persists country language and genre`() = runTest {
        val dao = db.youMusicianDao()
        val trackId = dao.insertTrack(
            TrackEntity(
                title = "Unknown Demo",
                artist = "Unknown",
                album = "Unknown",
                category = "Unknown",
                durationMs = 180_000L,
                uri = "https://backend.example.com/api/tracks/file2/stream",
                sourceType = "TELEGRAM",
                songId = "ym_test123",
                telegramFileId = "file2",
                contentHash = "hash-tg-2",
                metadataFingerprint = "meta-tg-2",
            ),
        )
        dao.updateTrackMetadata(
            trackId = trackId,
            title = "Evening Breeze",
            artist = "Studio Collective",
            album = "Live Archive",
            country = "Bangladesh",
            language = "Bangla",
            genre = "Acoustic",
            category = "Acoustic",
            metadataFingerprint = "meta-updated",
        )
        val updated = dao.getTrackById(trackId)
        assertNotNull(updated)
        assertEquals("Evening Breeze", updated!!.title)
        assertEquals("Bangladesh", updated.country)
        assertEquals("Bangla", updated.language)
        assertEquals("Acoustic", updated.genre)
    }

    @Test
    fun `migration 1 to 2 preserves existing v1 track rows`() {
        val dbName = "migration_test_${System.currentTimeMillis()}.db"
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `tracks` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `title` TEXT NOT NULL,
                            `artist` TEXT NOT NULL,
                            `album` TEXT NOT NULL,
                            `category` TEXT NOT NULL,
                            `durationMs` INTEGER NOT NULL,
                            `uri` TEXT NOT NULL,
                            `sourceType` TEXT NOT NULL,
                            `telegramFileId` TEXT,
                            `telegramMessageId` INTEGER,
                            `contentHash` TEXT NOT NULL,
                            `metadataFingerprint` TEXT NOT NULL,
                            `fileSizeBytes` INTEGER NOT NULL,
                            `mimeType` TEXT NOT NULL,
                            `artworkUri` TEXT,
                            `isFavorite` INTEGER NOT NULL,
                            `playCount` INTEGER NOT NULL,
                            `lastPlayedAt` INTEGER,
                            `addedAt` INTEGER NOT NULL,
                            `bitrateKbps` INTEGER NOT NULL,
                            `sampleRateHz` INTEGER NOT NULL
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        """
                        INSERT INTO tracks (
                            title, artist, album, category, durationMs, uri, sourceType,
                            contentHash, metadataFingerprint, fileSizeBytes, mimeType,
                            isFavorite, playCount, addedAt, bitrateKbps, sampleRateHz
                        ) VALUES (
                            'Legacy Song', 'Legacy Artist', 'Legacy Album', 'Bangla', 200000,
                            'content://audio/legacy', 'LOCAL', 'legacy-hash', 'legacy-meta',
                            1024, 'audio/mpeg', 1, 5, 1700000000000, 320, 44100
                        )
                        """.trimIndent(),
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val sqliteDb = helper.writableDatabase
        YouMusicianDatabase.MIGRATION_1_2.migrate(sqliteDb)

        sqliteDb.query("SELECT title, country, language, genre, songId, uploadedAt FROM tracks").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Legacy Song", c.getString(0))
            assertEquals("Unknown", c.getString(1))
            assertEquals("Unknown", c.getString(2))
            assertEquals("Unknown", c.getString(3))
            assertEquals("", c.getString(4))
            assertEquals(0L, c.getLong(5))
        }
        helper.close()
        context.deleteDatabase(dbName)
    }
}
