package com.example

import com.example.data.model.MediaType
import com.example.data.model.MusicCategories
import com.example.data.model.TrackSource
import com.example.network.DualSourceAuthInterceptor
import com.example.network.drive.DriveAboutDto
import com.example.network.drive.DriveApiException
import com.example.network.drive.DriveFileDto
import com.example.network.drive.DriveImageMetadataDto
import com.example.network.drive.DriveStorageQuotaDto
import com.example.network.drive.DriveUserDto
import com.example.network.drive.DriveVideoMetadataDto
import com.example.network.drive.GoogleDriveConnectionEvaluator
import com.example.network.drive.GoogleDriveMediaClassifier
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response as RetrofitResponse

class GoogleDriveClassifierAndEvaluatorTest {

    @Test
    fun `classifier accurately identifies audio, music video, video, image, and ignores folders or docs`() {
        assertEquals(
            MediaType.AUDIO,
            GoogleDriveMediaClassifier.classifyMediaType(
                DriveFileDto(id = "12345678abcd", name = "Song_Title.mp3", mimeType = "audio/mpeg"),
            ),
        )
        assertEquals(
            MediaType.AUDIO,
            GoogleDriveMediaClassifier.classifyMediaType(
                DriveFileDto(id = "12345678abce", name = "Lossless.flac", mimeType = "application/octet-stream"),
            ),
        )
        assertEquals(
            MediaType.MUSIC_VIDEO,
            GoogleDriveMediaClassifier.classifyMediaType(
                DriveFileDto(id = "12345678abcf", name = "Artist - Official MV.mp4", mimeType = "video/mp4"),
            ),
        )
        assertEquals(
            MediaType.VIDEO,
            GoogleDriveMediaClassifier.classifyMediaType(
                DriveFileDto(id = "12345678abcg", name = "Concert_Clip.mkv", mimeType = "video/x-matroska"),
            ),
        )
        assertEquals(
            MediaType.IMAGE,
            GoogleDriveMediaClassifier.classifyMediaType(
                DriveFileDto(id = "12345678abch", name = "Album_Cover.webp", mimeType = "image/webp"),
            ),
        )
        assertNull(
            GoogleDriveMediaClassifier.classifyMediaType(
                DriveFileDto(
                    id = "12345678abci",
                    name = "Rock Folder",
                    mimeType = GoogleDriveMediaClassifier.FOLDER_MIME_TYPE,
                ),
            ),
        )
        assertNull(
            GoogleDriveMediaClassifier.classifyMediaType(
                DriveFileDto(
                    id = "12345678abcj",
                    name = "Notes",
                    mimeType = "application/vnd.google-apps.document",
                ),
            ),
        )
    }

    @Test
    fun `toTrackEntity preserves Google Drive as sole remote source and never invents metadata`() {
        val file = DriveFileDto(
            id = "driveFile_987654321",
            name = "Evening_Acoustic_Session.mp4",
            mimeType = "video/mp4",
            size = "15400000",
            md5Checksum = "abc123md5",
            thumbnailLink = "https://lh3.googleusercontent.com/thumb123",
            webViewLink = "https://drive.google.com/file/d/driveFile_987654321/view",
            modifiedTime = "2026-12-20T12:00:00Z",
            description = "Live studio take",
            videoMediaMetadata = DriveVideoMetadataDto(width = 1920, height = 1080, durationMillis = "245000"),
        )
        val entity = GoogleDriveMediaClassifier.toTrackEntity(file, "folder_001", "Studio Mixes")
        assertNotNull(entity)
        entity!!
        assertEquals("Evening Acoustic Session", entity.title)
        assertEquals(MusicCategories.UNKNOWN, entity.artist)
        assertEquals(MusicCategories.UNKNOWN, entity.country)
        assertEquals(MusicCategories.UNKNOWN, entity.language)
        assertEquals(TrackSource.GOOGLE_DRIVE.name, entity.sourceType)
        assertEquals(
            "https://www.googleapis.com/drive/v3/files/driveFile_987654321?alt=media",
            entity.uri,
        )
        assertEquals("driveFile_987654321", entity.driveFileId)
        assertEquals("folder_001", entity.driveFolderId)
        assertEquals("Studio Mixes", entity.driveFolderName)
        assertEquals(245_000L, entity.durationMs)
        assertEquals(1920, entity.width)
        assertEquals(1080, entity.height)
        assertEquals("https://lh3.googleusercontent.com/thumb123", entity.artworkUri)
        assertEquals("https://drive.google.com/file/d/driveFile_987654321/view", entity.driveWebViewUrl)
    }

    @Test
    fun `image file falls back to stream url and rejects insecure http links`() {
        val file = DriveFileDto(
            id = "imgFile_1122334455",
            name = "Cover.png",
            mimeType = "image/png",
            thumbnailLink = "http://insecure.example.com/thumb.png",
            webViewLink = "http://insecure.example.com/view",
            imageMediaMetadata = DriveImageMetadataDto(width = 1024, height = 1024),
        )
        val entity = GoogleDriveMediaClassifier.toTrackEntity(file, "root", "My Drive")
        assertNotNull(entity)
        entity!!
        assertEquals(entity.uri, entity.artworkUri)
        assertNull(entity.driveWebViewUrl)
    }

    @Test
    fun `query builders escape single quotes and reject malformed folder ids`() {
        val searchQuery = GoogleDriveMediaClassifier.buildMediaListQuery("root", "O'Brien's Mix")
        assertTrue(searchQuery.contains("'root' in parents"))
        assertTrue(searchQuery.contains("name contains 'O\\'Brien\\'s Mix'"))

        val unsafeFolder = GoogleDriveMediaClassifier.buildFolderBrowseQuery("invalid' or '1'='1")
        assertTrue(unsafeFolder.startsWith("'root' in parents"))
    }

    @Test
    fun `connection evaluator requires verified email and maps 401 and 403 errors honestly`() {
        val missingUser = GoogleDriveConnectionEvaluator.evaluateAbout(DriveAboutDto(), "2026-12-25T00:00:00Z")
        assertTrue(missingUser is GoogleDriveConnectionEvaluator.Evaluation.Unverified)

        val missingEmail = GoogleDriveConnectionEvaluator.evaluateAbout(
            DriveAboutDto(user = DriveUserDto(displayName = "Alex", emailAddress = " ")),
            "2026-12-25T00:00:00Z",
        )
        assertTrue(missingEmail is GoogleDriveConnectionEvaluator.Evaluation.Unverified)

        val verified = GoogleDriveConnectionEvaluator.evaluateAbout(
            DriveAboutDto(
                user = DriveUserDto(displayName = "Alex", emailAddress = "alex@example.com"),
                storageQuota = DriveStorageQuotaDto(usageInDrive = "1024", limit = "15000000000"),
            ),
            "2026-12-25T00:00:00Z",
        )
        assertTrue(verified is GoogleDriveConnectionEvaluator.Evaluation.Verified)
        val info = (verified as GoogleDriveConnectionEvaluator.Evaluation.Verified).info
        assertEquals("alex@example.com", info.email)
        assertEquals(1024L, info.usageBytes)
        assertEquals(15_000_000_000L, info.limitBytes)

        val unauthorized = HttpException(
            RetrofitResponse.error<String>(401, "{}".toResponseBody("application/json".toMediaType())),
        )
        val eval401 = GoogleDriveConnectionEvaluator.evaluateError(unauthorized)
        assertTrue(eval401 is GoogleDriveConnectionEvaluator.Evaluation.Unverified)
        assertTrue((eval401 as GoogleDriveConnectionEvaluator.Evaluation.Unverified).tokenExpired)

        val quota = HttpException(
            RetrofitResponse.error<String>(
                403,
                """{"error":{"message":"rateLimitExceeded"}}""".toResponseBody("application/json".toMediaType()),
            ),
        )
        val mappedQuota = com.example.network.drive.GoogleDriveClient.mapError(quota)
        assertTrue(mappedQuota is DriveApiException.QuotaExceeded)

        val denied = HttpException(
            RetrofitResponse.error<String>(
                403,
                """{"error":{"message":"insufficientPermissions"}}""".toResponseBody("application/json".toMediaType()),
            ),
        )
        val mappedDenied = com.example.network.drive.GoogleDriveClient.mapError(denied)
        assertTrue(mappedDenied is DriveApiException.AccessDenied)
    }

    @Test
    fun `dual source auth interceptor keeps credentials strictly host-scoped`() {
        val captured = mutableMapOf<String, Request>()
        val interceptor = DualSourceAuthInterceptor(
            backendHostProvider = { "tg-proxy.example.com" },
            backendClientKeyProvider = { "secret-client-key" },
            driveAccessTokenProvider = { "drive-oauth-token" },
        )

        val client = OkHttpClient.Builder()
            .addInterceptor(interceptor)
            .addInterceptor { chain ->
                val req = chain.request()
                captured[req.url.toString()] = req
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("ok".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
            .build()

        val urls = listOf(
            "https://tg-proxy.example.com/api/stream/1",
            "https://www.googleapis.com/drive/v3/files/abc123?alt=media",
            "https://cdn.other-site.com/image.png",
            "http://tg-proxy.example.com/api/insecure",
            "http://www.googleapis.com/drive/v3/insecure",
        )
        urls.forEach { url ->
            client.newCall(Request.Builder().url(url.toHttpUrl()).build()).execute().close()
        }

        val tgReq = captured["https://tg-proxy.example.com/api/stream/1"]!!
        assertEquals("secret-client-key", tgReq.header("X-Client-Key"))
        assertNull(tgReq.header("Authorization"))

        val driveReq = captured["https://www.googleapis.com/drive/v3/files/abc123?alt=media"]!!
        assertEquals("Bearer drive-oauth-token", driveReq.header("Authorization"))
        assertNull(driveReq.header("X-Client-Key"))

        val thirdPartyReq = captured["https://cdn.other-site.com/image.png"]!!
        assertNull(thirdPartyReq.header("Authorization"))
        assertNull(thirdPartyReq.header("X-Client-Key"))

        val insecureTg = captured["http://tg-proxy.example.com/api/insecure"]!!
        assertNull(insecureTg.header("X-Client-Key"))

        val insecureDrive = captured["http://www.googleapis.com/drive/v3/insecure"]!!
        assertNull(insecureDrive.header("Authorization"))
    }
}
