package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.YouMusicianDatabase
import com.example.data.model.MediaType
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
    fun `manual metadata update persists country language genre and mediaType`() = runTest {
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
            mediaType = "MUSIC_VIDEO",
            metadataFingerprint = "meta-updated",
        )
        val updated = dao.getTrackById(trackId)
        assertNotNull(updated)
        assertEquals("Evening Breeze", updated!!.title)
        assertEquals("Bangladesh", updated.country)
        assertEquals("Bangla", updated.language)
        assertEquals("Acoustic", updated.genre)
        assertEquals(MediaType.MUSIC_VIDEO, updated.resolvedMediaType)
    }

    @Test
    fun `video resume position and media type resolution work properly`() = runTest {
        val dao = db.youMusicianDao()
        val videoId = dao.insertTrack(
            TrackEntity(
                title = "Official Live Clip",
                artist = "You Musician",
                album = "Sessions",
                category = "Music Video",
                mediaType = "MUSIC_VIDEO",
                durationMs = 210_000L,
                uri = "https://backend.example.com/api/tracks/vid1/stream",
                sourceType = "TELEGRAM",
                width = 1920,
                height = 1080,
                contentHash = "hash-vid-1",
                metadataFingerprint = "meta-vid-1",
            ),
        )
        dao.updateLastPosition(videoId, 42_500L)
        val stored = dao.getTrackById(videoId)
        assertNotNull(stored)
        assertEquals(42_500L, stored!!.lastPositionMs)
        assertTrue(stored.resolvedMediaType.isVideoPlayable)
        assertEquals(MediaType.AUDIO, MediaType.fromRaw("UNKNOWN_TYPE"))
        assertEquals(MediaType.MUSIC_VIDEO, MediaType.fromRaw("music video"))
        assertEquals(MediaType.IMAGE, MediaType.fromRaw("image"))
        assertEquals(MediaType.OTHER, MediaType.fromRaw("OTHER"))
    }

    @Test
    fun `migration 1 to 2 preserves existing v1 track rows`() {
        val dbName = "migration_test_1_2_${System.currentTimeMillis()}.db"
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

    @Test
    fun `migration 2 to 3 preserves existing v2 track rows`() {
        val dbName = "migration_test_2_3_${System.currentTimeMillis()}.db"
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `tracks` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `title` TEXT NOT NULL,
                            `artist` TEXT NOT NULL,
                            `album` TEXT NOT NULL,
                            `country` TEXT NOT NULL DEFAULT 'Unknown',
                            `language` TEXT NOT NULL DEFAULT 'Unknown',
                            `genre` TEXT NOT NULL DEFAULT 'Unknown',
                            `category` TEXT NOT NULL,
                            `durationMs` INTEGER NOT NULL,
                            `uri` TEXT NOT NULL,
                            `sourceType` TEXT NOT NULL,
                            `songId` TEXT NOT NULL DEFAULT '',
                            `telegramFileId` TEXT,
                            `telegramFileUniqueId` TEXT,
                            `telegramMessageId` INTEGER,
                            `originalFilename` TEXT NOT NULL DEFAULT '',
                            `contentHash` TEXT NOT NULL,
                            `metadataFingerprint` TEXT NOT NULL,
                            `fileSizeBytes` INTEGER NOT NULL,
                            `mimeType` TEXT NOT NULL,
                            `artworkUri` TEXT,
                            `isFavorite` INTEGER NOT NULL,
                            `playCount` INTEGER NOT NULL,
                            `lastPlayedAt` INTEGER,
                            `uploadedAt` INTEGER NOT NULL DEFAULT 0,
                            `addedAt` INTEGER NOT NULL,
                            `bitrateKbps` INTEGER NOT NULL,
                            `sampleRateHz` INTEGER NOT NULL
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        """
                        INSERT INTO tracks (
                            title, artist, album, country, language, genre, category, durationMs, uri,
                            sourceType, songId, contentHash, metadataFingerprint, fileSizeBytes, mimeType,
                            isFavorite, playCount, uploadedAt, addedAt, bitrateKbps, sampleRateHz
                        ) VALUES (
                            'Existing Track', 'Existing Artist', 'Existing Album', 'Bangladesh', 'Bangla', 'Folk',
                            'Folk', 215000, 'content://audio/v2', 'LOCAL', 'ym_v2', 'hash-v2', 'meta-v2',
                            4096, 'audio/mpeg', 1, 9, 1710000000000, 1710000000000, 320, 44100
                        )
                        """.trimIndent(),
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val sqliteDb = helper.writableDatabase
        YouMusicianDatabase.MIGRATION_2_3.migrate(sqliteDb)

        sqliteDb.query("SELECT title, mediaType, caption, width, height, lastPositionMs, downloadable FROM tracks").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Existing Track", c.getString(0))
            assertEquals("AUDIO", c.getString(1))
            assertEquals("", c.getString(2))
            assertEquals(0, c.getInt(3))
            assertEquals(0, c.getInt(4))
            assertEquals(0L, c.getLong(5))
            assertEquals(1, c.getInt(6))
        }
        helper.close()
        context.deleteDatabase(dbName)
    }
}
