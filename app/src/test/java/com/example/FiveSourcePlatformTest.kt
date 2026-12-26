package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.import.AudioMetadataExtractor
import com.example.data.local.PreferencesRepository
import com.example.data.local.YouMusicianDatabase
import com.example.data.model.MediaType
import com.example.data.model.TrackAvailability
import com.example.data.model.TrackEntity
import com.example.data.model.TrackSource
import com.example.data.repository.MusicRepository
import com.example.network.TelegramChannelParser
import com.example.network.apple.AppleArtworkDto
import com.example.network.apple.AppleMusicApi
import com.example.network.apple.AppleMusicApiException
import com.example.network.apple.AppleMusicClient
import com.example.network.apple.AppleMusicTokenHolder
import com.example.network.apple.AppleSearchResponseDto
import com.example.network.apple.AppleSearchResultsDto
import com.example.network.apple.AppleSongAttributesDto
import com.example.network.apple.AppleSongResourceDto
import com.example.network.apple.AppleSongsListDto
import com.example.network.apple.AppleStorefrontAttributesDto
import com.example.network.apple.AppleStorefrontDto
import com.example.network.apple.AppleStorefrontResponseDto
import com.example.network.spotify.SpotifyApi
import com.example.network.spotify.SpotifyApiException
import com.example.network.spotify.SpotifyArtistDto
import com.example.network.spotify.SpotifyAuthManager
import com.example.network.spotify.SpotifyClient
import com.example.network.spotify.SpotifySavedTrackItemDto
import com.example.network.spotify.SpotifySavedTracksResponseDto
import com.example.network.spotify.SpotifySearchResponseDto
import com.example.network.spotify.SpotifyTrackDto
import com.example.network.spotify.SpotifyTracksContainerDto
import com.example.network.spotify.SpotifyUserDto
import com.example.network.youtube.YouTubeApiException
import com.example.network.youtube.YouTubeDataApi
import com.example.network.youtube.YouTubeMusicClient
import com.example.network.youtube.YouTubeSearchItemDto
import com.example.network.youtube.YouTubeSearchResponseDto
import com.example.network.youtube.YouTubeSnippetDto
import com.example.network.youtube.YouTubeThumbnailDto
import com.example.network.youtube.YouTubeThumbnailsDto
import com.example.network.youtube.YouTubeVideoIdDto
import com.example.player.PlaybackDispatchResult
import com.example.player.PlaybackRouter
import com.example.plugins.BuiltInPlugins
import com.example.plugins.DeviceProfile
import com.example.plugins.PluginCapability
import com.example.plugins.PluginManager
import com.example.plugins.PluginPermission
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.HttpException
import retrofit2.Response

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FiveSourcePlatformTest {

    private lateinit var context: Context
    private lateinit var db: YouMusicianDatabase
    private lateinit var prefsRepo: PreferencesRepository
    private lateinit var appleTokenHolder: AppleMusicTokenHolder
    private lateinit var spotifyAuthManager: SpotifyAuthManager

    private val phoneProfile = DeviceProfile(
        apiLevel = 34,
        abis = listOf("arm64-v8a", "armeabi-v7a"),
        isTablet = false,
        isLowRamDevice = false,
        hasBluetooth = true,
        manufacturer = "Samsung",
        model = "SM-A546B",
        appVersion = "1.1.0",
    )

    private val tabletProfile = DeviceProfile(
        apiLevel = 35,
        abis = listOf("arm64-v8a"),
        isTablet = true,
        isLowRamDevice = false,
        hasBluetooth = true,
        manufacturer = "Google",
        model = "Pixel Tablet",
        appVersion = "1.1.0",
    )

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, YouMusicianDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefsRepo = PreferencesRepository(context)
        appleTokenHolder = AppleMusicTokenHolder()
        spotifyAuthManager = SpotifyAuthManager()
    }

    @After
    fun tearDown() {
        appleTokenHolder.clear()
        spotifyAuthManager.clearSession()
        db.close()
    }

    @Test
    fun `migration 5 to 6 preserves existing tracks and creates telegram_channels`() {
        val dbName = "migration_test_5_6_${System.currentTimeMillis()}.db"
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(5) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `tracks` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `title` TEXT NOT NULL,
                            `sourceType` TEXT NOT NULL
                        )
                        """.trimIndent(),
                    )
                    db.execSQL("INSERT INTO tracks (title, sourceType) VALUES ('Existing Track', 'GOOGLE_DRIVE')")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val sqliteDb = helper.writableDatabase
        YouMusicianDatabase.MIGRATION_5_6.migrate(sqliteDb)

        sqliteDb.query("SELECT title, sourceType, externalTrackId, availabilityStatus FROM tracks").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Existing Track", c.getString(0))
            assertEquals("GOOGLE_DRIVE", c.getString(1))
            assertTrue(c.isNull(2))
            assertEquals("AVAILABLE", c.getString(3))
        }
        sqliteDb.query("SELECT name FROM sqlite_master WHERE type='table' AND name='telegram_channels'").use { c ->
            assertTrue(c.moveToFirst())
        }
        helper.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `TelegramChannelParser handles public, handle, private invite warning, and invalid links`() {
        val pub = TelegramChannelParser.parse("https://t.me/YouMusicianLibrary").getOrThrow()
        assertEquals("https://t.me/YouMusicianLibrary", pub.canonicalUrl)
        assertEquals("@YouMusicianLibrary", pub.handle)
        assertFalse(pub.isPrivate)

        val handle = TelegramChannelParser.parse("@MyMusicClub").getOrThrow()
        assertEquals("https://t.me/MyMusicClub", handle.canonicalUrl)
        assertFalse(handle.isPrivate)

        val priv = TelegramChannelParser.parse("https://t.me/+Y_GvDWD52Fg1MDk1").getOrThrow()
        assertTrue(priv.isPrivate)
        assertTrue(priv.setupGuidance.contains("does NOT grant Bot API access"))

        assertTrue(TelegramChannelParser.parse("not-a-url").isFailure)
        assertTrue(TelegramChannelParser.parse("   ").isFailure)
    }

    @Test
    fun `YouTubeMusicClient maps metadata, decodes HTML, enforces handoff, and maps errors`() {
        val item = YouTubeSearchItemDto(
            id = YouTubeVideoIdDto(videoId = "dQw4w9WgXcQ"),
            snippet = YouTubeSnippetDto(
                title = "Rock &amp; Roll &#39;Live&#39;",
                channelTitle = "Studio &quot;One&quot;",
                thumbnails = YouTubeThumbnailsDto(high = YouTubeThumbnailDto("https://i.ytimg.com/vi/abc/hqdefault.jpg")),
            ),
        )
        val entity = YouTubeMusicClient.toTrackEntity(item)
        assertNotNull(entity)
        assertEquals("Rock & Roll 'Live'", entity!!.title)
        assertEquals("Studio \"One\"", entity.artist)
        assertEquals(TrackSource.YOUTUBE_MUSIC.name, entity.sourceType)
        assertEquals(TrackAvailability.EXTERNAL_APP_REQUIRED.name, entity.availabilityStatus)
        assertFalse(entity.downloadable)
        assertEquals("https://music.youtube.com/watch?v=dQw4w9WgXcQ", entity.externalPlaybackUrl)

        assertNull(YouTubeMusicClient.buildOfficialWatchUrl("bad!"))

        val err401 = HttpException(Response.error<String>(401, "{}".toResponseBody("application/json".toMediaType())))
        assertTrue(YouTubeMusicClient.mapError(err401) is YouTubeApiException.InvalidKey)

        val errQuota = HttpException(
            Response.error<String>(403, """{"error":"quotaExceeded"}""".toResponseBody("application/json".toMediaType())),
        )
        assertTrue(YouTubeMusicClient.mapError(errQuota) is YouTubeApiException.QuotaExceeded)
    }

    @Test
    fun `AppleMusicClient resolves artwork, validates storefront, enforces handoff, and maps errors`() {
        assertTrue(AppleMusicClient.isValidStorefront("us"))
        assertTrue(AppleMusicClient.isValidStorefront("BD"))
        assertFalse(AppleMusicClient.isValidStorefront("usa"))

        val song = AppleSongResourceDto(
            id = "1440857781",
            type = "songs",
            attributes = AppleSongAttributesDto(
                name = "Acoustic Morning",
                artistName = "Studio Trio",
                albumName = "Sessions",
                durationInMillis = 215000L,
                genreNames = listOf("Acoustic"),
                url = "https://music.apple.com/us/song/1440857781",
                artwork = AppleArtworkDto(3000, 3000, "https://is1-ssl.mzstatic.com/image/thumb/{w}x{h}bb.jpg"),
            ),
        )
        val entity = AppleMusicClient.toTrackEntity(song, "us")
        assertNotNull(entity)
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/600x600bb.jpg", entity!!.artworkUri)
        assertEquals(TrackSource.APPLE_MUSIC.name, entity.sourceType)
        assertEquals(TrackAvailability.EXTERNAL_APP_REQUIRED.name, entity.availabilityStatus)
        assertFalse(entity.downloadable)

        val err401 = HttpException(Response.error<String>(401, "{}".toResponseBody("application/json".toMediaType())))
        assertTrue(AppleMusicClient.mapError(err401) is AppleMusicApiException.TokenInvalid)
        val err403 = HttpException(Response.error<String>(403, "{}".toResponseBody("application/json".toMediaType())))
        assertTrue(AppleMusicClient.mapError(err403) is AppleMusicApiException.RegionRestricted)
    }

    @Test
    fun `SpotifyAuthManager builds valid PKCE S256 challenge and rejects invalid Client ID`() {
        assertTrue(spotifyAuthManager.startPkceFlow("short").isFailure)
        val challenge = spotifyAuthManager.startPkceFlow("0123456789abcdef0123456789abcdef").getOrThrow()
        assertEquals(SpotifyAuthManager.sha256Base64Url(challenge.codeVerifier), challenge.codeChallenge)
        assertTrue(challenge.authorizationUrl.contains("code_challenge_method=S256"))
        assertTrue(challenge.authorizationUrl.contains("youmusician%3A%2F%2Fspotify-callback"))
        assertTrue(challenge.authorizationUrl.contains("state=${challenge.state}"))
        assertFalse(challenge.authorizationUrl.contains("client_secret"))
    }

    @Test
    fun `SpotifyClient enforces availability, Free tier warning, and HTTP error mapping`() {
        val unavailableDto = SpotifyTrackDto(id = "trk1", name = "Geo Locked", isPlayable = false)
        val unavail = SpotifyClient.toTrackEntity(unavailableDto, isPremiumUser = true)!!
        assertEquals(TrackAvailability.UNAVAILABLE.name, unavail.availabilityStatus)

        val freeDto = SpotifyTrackDto(
            id = "trk2",
            name = "Open Road",
            isPlayable = true,
            artists = listOf(SpotifyArtistDto(id = "a1", name = "Band")),
        )
        val freeTrack = SpotifyClient.toTrackEntity(freeDto, isPremiumUser = false)!!
        assertEquals(TrackAvailability.PREMIUM_REQUIRED.name, freeTrack.availabilityStatus)
        assertEquals("https://open.spotify.com/track/trk2", freeTrack.externalPlaybackUrl)

        assertTrue(
            SpotifyClient.mapError(
                HttpException(Response.error<String>(401, "{}".toResponseBody("application/json".toMediaType()))),
            ) is SpotifyApiException.TokenExpired,
        )
        assertTrue(
            SpotifyClient.mapError(
                HttpException(Response.error<String>(403, "{}".toResponseBody("application/json".toMediaType()))),
            ) is SpotifyApiException.Forbidden,
        )
        assertTrue(
            SpotifyClient.mapError(
                HttpException(Response.error<String>(429, "{}".toResponseBody("application/json".toMediaType()))),
            ) is SpotifyApiException.RateLimited,
        )
    }

    @Test
    fun `PlaybackRouter routes local, Telegram, Drive to ExoPlayer and licensed services to official apps`() {
        fun sample(
            title: String,
            uri: String,
            source: TrackSource,
            mediaType: MediaType = MediaType.AUDIO,
            downloadable: Boolean = true,
            extUrl: String? = null,
            avail: TrackAvailability = TrackAvailability.AVAILABLE,
        ) = TrackEntity(
            title = title,
            artist = "Unknown",
            album = "Unknown",
            category = "Music",
            durationMs = 120_000L,
            uri = uri,
            sourceType = source.name,
            mediaType = mediaType.name,
            downloadable = downloadable,
            externalPlaybackUrl = extUrl,
            availabilityStatus = avail.name,
            contentHash = "hash_$title",
            metadataFingerprint = "fp_$title",
        )

        val localTrack = sample("Local", "content://audio/1", TrackSource.LOCAL)
        val tgTrack = sample("TG", "https://backend.example.com/s/1", TrackSource.TELEGRAM)
        val driveTrack = sample("Drive", "https://www.googleapis.com/drive/v3/files/f1?alt=media", TrackSource.GOOGLE_DRIVE, MediaType.VIDEO)
        val ytTrack = sample("YT", "https://music.youtube.com/watch?v=dQw4w9WgXcQ", TrackSource.YOUTUBE_MUSIC, downloadable = false, extUrl = "https://music.youtube.com/watch?v=dQw4w9WgXcQ", avail = TrackAvailability.EXTERNAL_APP_REQUIRED)
        val amTrack = sample("AM", "https://music.apple.com/us/song/123", TrackSource.APPLE_MUSIC, downloadable = false, extUrl = "https://music.apple.com/us/song/123", avail = TrackAvailability.EXTERNAL_APP_REQUIRED)
        val spTrack = sample("SP", "https://open.spotify.com/track/abc", TrackSource.SPOTIFY, downloadable = false, extUrl = "https://open.spotify.com/track/abc", avail = TrackAvailability.EXTERNAL_APP_REQUIRED)

        assertTrue(PlaybackRouter.route(localTrack, listOf(localTrack)) is PlaybackDispatchResult.PlayAudioInExoPlayer)
        assertTrue(PlaybackRouter.route(tgTrack, listOf(tgTrack)) is PlaybackDispatchResult.PlayAudioInExoPlayer)
        assertTrue(PlaybackRouter.route(driveTrack, listOf(driveTrack)) is PlaybackDispatchResult.PlayVideoInExoPlayer)
        assertTrue(PlaybackRouter.route(ytTrack, listOf(ytTrack)) is PlaybackDispatchResult.OpenedOfficialApp)
        assertTrue(PlaybackRouter.route(amTrack, listOf(amTrack)) is PlaybackDispatchResult.OpenedOfficialApp)
        assertTrue(PlaybackRouter.route(spTrack, listOf(spTrack)) is PlaybackDispatchResult.OpenedOfficialApp)
    }

    @Test
    fun `all 5 source plugins verify cleanly on phone and tablet with independent isolation`() = runTest {
        val phoneMgr = PluginManager(db.youMusicianDao(), phoneProfile, BuiltInPlugins.all())
        val tabletMgr = PluginManager(db.youMusicianDao(), tabletProfile, BuiltInPlugins.all())

        val expectedIds = listOf(
            "source.telegram_library",
            "source.google_drive",
            "source.youtube_music",
            "source.apple_music",
            "source.spotify",
        )
        phoneMgr.pluginRecords.first().let { records ->
            val sourceRecords = records.filter { PluginCapability.MEDIA_SOURCE in it.manifest.capabilities }
            assertEquals(5, sourceRecords.size)
            expectedIds.forEach { id ->
                val rec = sourceRecords.first { it.manifest.id == id }
                assertTrue("$id must be compatible with phone", rec.compatibility.compatible)
            }
        }
        tabletMgr.pluginRecords.first().let { records ->
            expectedIds.forEach { id ->
                val rec = records.first { it.manifest.id == id }
                assertTrue("$id must be compatible with tablet", rec.compatibility.compatible)
            }
        }

        // Disabling Spotify leaves the other installed source plugins unaffected
        assertTrue(
            phoneMgr.installPlugin(
                "source.telegram_library",
                setOf(PluginPermission.REMOTE_CHANNEL_PROXY, PluginPermission.READ_LIBRARY),
            ).ok,
        )
        assertTrue(
            phoneMgr.installPlugin(
                "source.spotify",
                setOf(PluginPermission.SPOTIFY_API_PKCE, PluginPermission.READ_LIBRARY),
            ).ok,
        )
        assertTrue(phoneMgr.setPluginEnabled("source.spotify", false).ok)
        assertFalse(phoneMgr.pluginRecords.first().first { it.manifest.id == "source.spotify" }.isEnabled)
        assertTrue(phoneMgr.pluginRecords.first().first { it.manifest.id == "source.telegram_library" }.isEnabled)
    }

    @Test
    fun `repository imports YouTube, Apple Music, Spotify, and deduplicates cleanly`() = runTest {
        val fakeYt = object : YouTubeDataApi {
            override suspend fun searchMusicVideos(part: String, type: String, videoCategoryId: String, maxResults: Int, query: String, apiKey: String) =
                YouTubeSearchResponseDto(
                    items = listOf(
                        YouTubeSearchItemDto(
                            id = YouTubeVideoIdDto(videoId = "ytVid12345"),
                            snippet = YouTubeSnippetDto(title = "YT Acoustic", channelTitle = "Artist A"),
                        ),
                    ),
                )
        }
        val fakeApple = object : AppleMusicApi {
            override suspend fun getStorefront(storefront: String) =
                AppleStorefrontResponseDto(listOf(AppleStorefrontDto(storefront, AppleStorefrontAttributesDto("United States"))))
            override suspend fun searchCatalog(storefront: String, term: String, types: String, limit: Int) =
                AppleSearchResponseDto(
                    results = AppleSearchResultsDto(
                        songs = AppleSongsListDto(
                            listOf(
                                AppleSongResourceDto(
                                    id = "amSong99",
                                    type = "songs",
                                    attributes = AppleSongAttributesDto(name = "AM Melody", artistName = "Artist B", durationInMillis = 180000L),
                                ),
                            ),
                        ),
                    ),
                )
        }
        val fakeSpotify = object : SpotifyApi {
            override suspend fun getMe() = SpotifyUserDto(id = "u1", displayName = "Alex", product = "premium")
            override suspend fun getSavedTracks(limit: Int, offset: Int) =
                SpotifySavedTracksResponseDto(
                    items = listOf(
                        SpotifySavedTrackItemDto(
                            track = SpotifyTrackDto(id = "spTrack77", name = "SP Groove", isPlayable = true, artists = listOf(SpotifyArtistDto("a", "Artist C"))),
                        ),
                    ),
                )
            override suspend fun searchTracks(query: String, type: String, limit: Int) =
                SpotifySearchResponseDto(tracks = SpotifyTracksContainerDto(emptyList()))
        }

        spotifyAuthManager.setSessionTokenForTesting("fake_in_memory_token_12345")

        val repo = MusicRepository(
            dao = db.youMusicianDao(),
            metadataExtractor = AudioMetadataExtractor(context),
            preferencesRepository = prefsRepo,
            youtubeApiFactory = { fakeYt },
            appleMusicTokenHolder = appleTokenHolder,
            appleMusicApiFactory = { fakeApple },
            spotifyAuthManager = spotifyAuthManager,
            spotifyApiFactory = { fakeSpotify },
        )

        val yt1 = repo.searchAndImportYouTubeMusic("acoustic", "AIzaFakeKey1234567890").getOrThrow()
        assertEquals(1, yt1.importedCount)
        val yt2 = repo.searchAndImportYouTubeMusic("acoustic", "AIzaFakeKey1234567890").getOrThrow()
        assertEquals(0, yt2.importedCount)

        val sfName = repo.verifyAppleMusicToken("eyJhbGciOiJFUzI1NiJ9.fake.token", "us").getOrThrow()
        assertEquals("United States", sfName)
        assertEquals(1, repo.searchAndImportAppleMusic("melody", "us").getOrThrow().importedCount)

        val me = repo.verifySpotifyConnection().getOrThrow()
        assertEquals("Alex", me.displayName)
        assertEquals(1, repo.syncSpotifySavedTracks().getOrThrow().importedCount)
        assertEquals(0, repo.syncSpotifySavedTracks().getOrThrow().importedCount)

        val all = db.youMusicianDao().observeAllTracks().first()
        assertEquals(3, all.size)
        assertEquals(1, all.count { it.sourceType == TrackSource.YOUTUBE_MUSIC.name })
        assertEquals(1, all.count { it.sourceType == TrackSource.APPLE_MUSIC.name })
        assertEquals(1, all.count { it.sourceType == TrackSource.SPOTIFY.name })
    }
}
