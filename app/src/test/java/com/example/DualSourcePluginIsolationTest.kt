package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.import.AudioMetadataExtractor
import com.example.data.import.DuplicateCheckResult
import com.example.data.import.DuplicateDetector
import com.example.data.local.PreferencesRepository
import com.example.data.local.YouMusicianDatabase
import com.example.data.model.TrackEntity
import com.example.data.model.TrackSource
import com.example.data.repository.MusicRepository
import com.example.network.drive.DriveAboutDto
import com.example.network.drive.DriveApiException
import com.example.network.drive.DriveFileDto
import com.example.network.drive.DriveFilesListResponseDto
import com.example.network.drive.DriveUserDto
import com.example.network.drive.GoogleDriveApi
import com.example.network.drive.GoogleDriveAuthManager
import com.example.plugins.BuiltInPlugins
import com.example.plugins.DeviceProfile
import com.example.plugins.PluginManager
import com.example.plugins.PluginPermission
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class DualSourcePluginIsolationTest {

    private lateinit var context: Context
    private lateinit var db: YouMusicianDatabase
    private lateinit var prefsRepo: PreferencesRepository
    private lateinit var authManager: GoogleDriveAuthManager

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

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, YouMusicianDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefsRepo = PreferencesRepository(context)
        authManager = GoogleDriveAuthManager(context)
    }

    @After
    fun tearDown() {
        authManager.clearMemorySession()
        db.close()
    }

    @Test
    fun `migration 4 to 5 preserves existing Telegram tracks and adds Google Drive columns`() {
        val dbName = "migration_test_4_5_${System.currentTimeMillis()}.db"
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(4) {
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
                    db.execSQL("INSERT INTO tracks (title, sourceType) VALUES ('Telegram Song', 'TELEGRAM')")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val sqliteDb = helper.writableDatabase
        YouMusicianDatabase.MIGRATION_4_5.migrate(sqliteDb)

        sqliteDb.query("SELECT title, sourceType, driveFileId FROM tracks").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Telegram Song", c.getString(0))
            assertEquals("TELEGRAM", c.getString(1))
            assertTrue(c.isNull(2))
        }
        sqliteDb.query(
            "SELECT name FROM sqlite_master WHERE type='index' AND name='index_tracks_driveFileId'",
        ).use { c ->
            assertTrue(c.moveToFirst())
        }
        helper.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `duplicate detector catches repeated driveFileId before hash or metadata checks`() {
        val existing = TrackEntity(
            id = 7L,
            songId = "gdrive_file_abc12345",
            title = "Road Trip",
            artist = "Unknown",
            album = "My Drive",
            category = "Unknown",
            durationMs = 180_000L,
            uri = "https://www.googleapis.com/drive/v3/files/file_abc12345?alt=media",
            sourceType = TrackSource.GOOGLE_DRIVE.name,
            driveFileId = "file_abc12345",
            contentHash = "hash_old",
            metadataFingerprint = "fp_old",
        )
        val result = DuplicateDetector.evaluate(
            contentHash = "hash_new",
            metadataFingerprint = "fp_new",
            telegramFileId = null,
            existingByHash = null,
            existingByTelegramId = null,
            existingByMetadata = null,
            driveFileId = "file_abc12345",
            existingByDriveFileId = existing,
        )
        assertTrue(result is DuplicateCheckResult.DriveFileDuplicate)
        assertEquals(7L, (result as DuplicateCheckResult.DriveFileDuplicate).existingTrack.id)
    }

    @Test
    fun `Google Drive and Telegram source plugins install and disable independently`() = runTest {
        val manager = PluginManager(db.youMusicianDao(), phoneProfile, BuiltInPlugins.all())
        val tgId = "source.telegram_library"
        val driveId = "source.google_drive"

        assertTrue(
            manager.installPlugin(
                tgId,
                setOf(PluginPermission.READ_LIBRARY, PluginPermission.REMOTE_CHANNEL_PROXY),
            ).ok,
        )
        assertTrue(
            manager.installPlugin(
                driveId,
                setOf(PluginPermission.READ_LIBRARY, PluginPermission.GOOGLE_DRIVE_READ),
            ).ok,
        )
        assertTrue(manager.isPluginEnabled(tgId))
        assertTrue(manager.isPluginEnabled(driveId))

        // Disabling Google Drive does NOT affect Telegram or core app plugins
        assertTrue(manager.setPluginEnabled(driveId, false).ok)
        assertFalse(manager.isPluginEnabled(driveId))
        assertTrue(manager.isPluginEnabled(tgId))

        // Uninstalling Telegram does NOT affect Google Drive
        assertTrue(manager.uninstallPlugin(tgId).ok)
        val driveRecord = manager.pluginRecords.first().first { it.manifest.id == driveId }
        assertTrue(driveRecord.isInstalled)
    }

    @Test
    fun `repository verifies Drive, syncs paginated files, skips duplicates, and isolates Telegram rows`() = runTest {
        val dao = db.youMusicianDao()
        // Pre-insert a Telegram song so we verify it stays untouched
        dao.insertTrack(
            TrackEntity(
                songId = "tg_1",
                title = "Channel Track",
                artist = "Unknown",
                album = "Channel",
                category = "Unknown",
                durationMs = 120_000L,
                uri = "https://tg.example.com/stream/1",
                sourceType = TrackSource.TELEGRAM.name,
                telegramFileId = "tg_file_1",
                contentHash = "tg_hash_1",
                metadataFingerprint = "tg_fp_1",
            ),
        )

        authManager.setSessionTokenForTesting("fake-in-memory-token")
        var pageCalls = 0
        val fakeApi = object : GoogleDriveApi {
            override suspend fun getAbout(fields: String): DriveAboutDto = DriveAboutDto(
                user = DriveUserDto(displayName = "Musician", emailAddress = "musician@example.com"),
            )

            override suspend fun listFiles(
                query: String,
                fields: String,
                pageSize: Int,
                pageToken: String?,
                orderBy: String,
                supportsAllDrives: Boolean,
                includeItemsFromAllDrives: Boolean,
            ): DriveFilesListResponseDto {
                pageCalls++
                return if (pageToken == null) {
                    DriveFilesListResponseDto(
                        nextPageToken = "page_2",
                        files = listOf(
                            DriveFileDto(
                                id = "driveAudio_111111",
                                name = "Morning_Raga.mp3",
                                mimeType = "audio/mpeg",
                                md5Checksum = "md5_1",
                            ),
                        ),
                    )
                } else {
                    DriveFilesListResponseDto(
                        nextPageToken = null,
                        files = listOf(
                            DriveFileDto(
                                id = "driveVideo_222222",
                                name = "Live_Session.mp4",
                                mimeType = "video/mp4",
                                md5Checksum = "md5_2",
                            ),
                            // Duplicate of page 1 item
                            DriveFileDto(
                                id = "driveAudio_111111",
                                name = "Morning_Raga.mp3",
                                mimeType = "audio/mpeg",
                                md5Checksum = "md5_1",
                            ),
                        ),
                    )
                }
            }

            override suspend fun getFileMetadata(
                fileId: String,
                fields: String,
                supportsAllDrives: Boolean,
            ): DriveFileDto = DriveFileDto(id = fileId)
        }

        val repo = MusicRepository(
            dao = dao,
            metadataExtractor = AudioMetadataExtractor(context),
            preferencesRepository = prefsRepo,
            driveAuthManager = authManager,
            driveApiFactory = { fakeApi },
        )

        val verify = repo.verifyGoogleDriveConnection()
        assertTrue(verify.isSuccess)
        assertEquals("musician@example.com", verify.getOrThrow().email)
        assertEquals("musician@example.com", prefsRepo.getSnapshot().driveAccountEmail)

        val syncReport = repo.syncGoogleDriveFolder("root", "My Drive")
        assertTrue(syncReport.isSuccess)
        val report = syncReport.getOrThrow()
        assertEquals(2, pageCalls)
        assertEquals(2, report.importedCount)
        assertEquals(1, report.exactDuplicatesSkipped)

        val all = dao.observeAllTracks().first()
        assertEquals(3, all.size) // 1 Telegram + 2 Drive
        assertEquals(1, all.count { it.sourceType == TrackSource.TELEGRAM.name })
        assertEquals(2, all.count { it.sourceType == TrackSource.GOOGLE_DRIVE.name })
    }

    @Test
    fun `Drive 401 response clears in-memory token without breaking Telegram rows`() = runTest {
        val dao = db.youMusicianDao()
        dao.insertTrack(
            TrackEntity(
                songId = "tg_keep",
                title = "Keep Me",
                artist = "Unknown",
                album = "Channel",
                category = "Unknown",
                durationMs = 150_000L,
                uri = "https://tg.example.com/stream/keep",
                sourceType = TrackSource.TELEGRAM.name,
                telegramFileId = "tg_keep_id",
                contentHash = "tg_keep_hash",
                metadataFingerprint = "tg_keep_fp",
            ),
        )
        authManager.setSessionTokenForTesting("expired-token")

        val expiredApi = object : GoogleDriveApi {
            override suspend fun getAbout(fields: String): DriveAboutDto {
                throw HttpException(
                    Response.error<DriveAboutDto>(
                        401,
                        """{"error":{"message":"Invalid Credentials"}}""".toResponseBody("application/json".toMediaType()),
                    ),
                )
            }

            override suspend fun listFiles(
                query: String,
                fields: String,
                pageSize: Int,
                pageToken: String?,
                orderBy: String,
                supportsAllDrives: Boolean,
                includeItemsFromAllDrives: Boolean,
            ): DriveFilesListResponseDto = DriveFilesListResponseDto()

            override suspend fun getFileMetadata(
                fileId: String,
                fields: String,
                supportsAllDrives: Boolean,
            ): DriveFileDto = DriveFileDto()
        }

        val repo = MusicRepository(
            dao = dao,
            metadataExtractor = AudioMetadataExtractor(context),
            preferencesRepository = prefsRepo,
            driveAuthManager = authManager,
            driveApiFactory = { expiredApi },
        )

        val result = repo.verifyGoogleDriveConnection()
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is DriveApiException.TokenExpired)
        assertFalse(authManager.hasActiveSession())
        assertEquals(1, dao.observeAllTracks().first().size)
    }
}
