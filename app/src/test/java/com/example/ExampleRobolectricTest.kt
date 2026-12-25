package com.example

import android.content.Context
import androidx.room.Room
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
                contentHash = "hash-tg-1",
                metadataFingerprint = "meta-tg-1",
            ),
        )
        dao.setFavorite(trackId, true)
        val stored = dao.getTrackById(trackId)
        assertNotNull(stored)
        assertTrue(stored!!.isFavorite)

        val mediaItem = MediaItemMapper.toMediaItem(stored)
        assertEquals(trackId.toString(), mediaItem.mediaId)
        assertEquals("Morning Praise", mediaItem.mediaMetadata.title.toString())
        assertEquals("Acoustic Trio", mediaItem.mediaMetadata.artist.toString())
    }
}
