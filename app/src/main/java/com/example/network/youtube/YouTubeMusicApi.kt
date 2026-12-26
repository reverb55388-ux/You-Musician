package com.example.network.youtube

import com.example.data.import.DuplicateDetector
import com.example.data.model.MediaType
import com.example.data.model.MusicCategories
import com.example.data.model.TrackAvailability
import com.example.data.model.TrackEntity
import com.example.data.model.TrackSource
import com.example.network.SecurityValidator
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class YouTubeThumbnailDto(
    @Json(name = "url") val url: String = "",
    @Json(name = "width") val width: Int = 0,
    @Json(name = "height") val height: Int = 0,
)

@JsonClass(generateAdapter = true)
data class YouTubeThumbnailsDto(
    @Json(name = "high") val high: YouTubeThumbnailDto? = null,
    @Json(name = "medium") val medium: YouTubeThumbnailDto? = null,
    @Json(name = "default") val default: YouTubeThumbnailDto? = null,
)

@JsonClass(generateAdapter = true)
data class YouTubeVideoIdDto(
    @Json(name = "kind") val kind: String = "",
    @Json(name = "videoId") val videoId: String = "",
)

@JsonClass(generateAdapter = true)
data class YouTubeSnippetDto(
    @Json(name = "title") val title: String = "",
    @Json(name = "description") val description: String = "",
    @Json(name = "channelTitle") val channelTitle: String = "",
    @Json(name = "publishedAt") val publishedAt: String = "",
    @Json(name = "thumbnails") val thumbnails: YouTubeThumbnailsDto? = null,
)

@JsonClass(generateAdapter = true)
data class YouTubeSearchItemDto(
    @Json(name = "id") val id: YouTubeVideoIdDto = YouTubeVideoIdDto(),
    @Json(name = "snippet") val snippet: YouTubeSnippetDto = YouTubeSnippetDto(),
)

@JsonClass(generateAdapter = true)
data class YouTubeSearchResponseDto(
    @Json(name = "nextPageToken") val nextPageToken: String? = null,
    @Json(name = "items") val items: List<YouTubeSearchItemDto> = emptyList(),
)

sealed class YouTubeApiException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class InvalidKey(message: String) : YouTubeApiException(message)
    class QuotaExceeded(message: String) : YouTubeApiException(message)
    class Network(message: String, cause: Throwable? = null) : YouTubeApiException(message, cause)
}

/**
 * Official YouTube Data API v3 interface.
 *
 * Policy note: Google does NOT provide a public standalone "YouTube Music API" for third-party
 * audio extraction or background playback. This client performs permitted metadata discovery
 * only and hands playback off to the official YouTube Music / YouTube app or HTTPS website.
 */
interface YouTubeDataApi {
    @GET("youtube/v3/search")
    suspend fun searchMusicVideos(
        @Query("part") part: String = "snippet",
        @Query("type") type: String = "video",
        @Query("videoCategoryId") videoCategoryId: String = "10", // Music category
        @Query("maxResults") maxResults: Int = 25,
        @Query("q") query: String,
        @Query("key") apiKey: String,
    ): YouTubeSearchResponseDto
}

object YouTubeMusicClient {
    const val BASE_URL = "https://www.googleapis.com/"
    const val POLICY_NOTICE =
        "Google does not offer a public standalone YouTube Music audio-streaming API. " +
            "You Musician uses the official YouTube Data API v3 for metadata discovery and opens " +
            "the official YouTube Music / YouTube app for playback without extracting audio or bypassing ads/Premium."

    private val moshi: Moshi = Moshi.Builder().build()

    fun create(): YouTubeDataApi {
        val okHttp = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(YouTubeDataApi::class.java)
    }

    fun isValidVideoId(videoId: String): Boolean =
        Regex("^[A-Za-z0-9_-]{6,32}$").matches(videoId.trim())

    fun buildOfficialWatchUrl(videoId: String): String? {
        val clean = videoId.trim()
        if (!isValidVideoId(clean)) return null
        return "https://music.youtube.com/watch?v=$clean"
    }

    fun toTrackEntity(item: YouTubeSearchItemDto): TrackEntity? {
        val videoId = item.id.videoId.trim()
        val officialUrl = buildOfficialWatchUrl(videoId) ?: return null
        val snippet = item.snippet
        val title = decodeHtmlEntities(snippet.title).ifBlank { MusicCategories.UNKNOWN }
        val channel = decodeHtmlEntities(snippet.channelTitle).ifBlank { MusicCategories.UNKNOWN }
        val bestThumb = (snippet.thumbnails?.high?.url
            ?: snippet.thumbnails?.medium?.url
            ?: snippet.thumbnails?.default?.url)
            ?.takeIf { SecurityValidator.isSafeExternalHttpsUrl(it) }
        val contentHash = DuplicateDetector.sha256Hex("ytmusic:$videoId")
        val fp = DuplicateDetector.computeMetadataFingerprint(title, channel, 0L)

        return TrackEntity(
            songId = "yt_$videoId",
            title = title,
            artist = channel,
            album = "YouTube Music",
            category = "Music Video",
            country = MusicCategories.UNKNOWN,
            language = MusicCategories.UNKNOWN,
            genre = "Music",
            mediaType = MediaType.MUSIC_VIDEO.name,
            caption = decodeHtmlEntities(snippet.description).take(300),
            downloadable = false,
            streamWarning = "Opens official YouTube Music app (policy-compliant playback; no audio extraction).",
            originalFilename = "$title.yt",
            durationMs = 0L,
            uri = officialUrl,
            sourceType = TrackSource.YOUTUBE_MUSIC.name,
            externalTrackId = videoId,
            externalPlaybackUrl = officialUrl,
            availabilityStatus = TrackAvailability.EXTERNAL_APP_REQUIRED.name,
            contentHash = contentHash,
            metadataFingerprint = fp,
            mimeType = "video/youtube-handoff",
            artworkUri = bestThumb,
        )
    }

    fun decodeHtmlEntities(input: String): String = input
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .trim()

    fun mapError(err: Throwable): YouTubeApiException {
        if (err is YouTubeApiException) return err
        if (err is HttpException) {
            val code = err.code()
            val body = runCatching { err.response()?.errorBody()?.string().orEmpty() }.getOrDefault("")
            return when {
                code == 400 || code == 401 -> YouTubeApiException.InvalidKey(
                    "YouTube Data API key was rejected (HTTP $code). Verify the key and that YouTube Data API v3 is enabled.",
                )
                code == 403 && (body.contains("quota", ignoreCase = true) || body.contains("rateLimit", ignoreCase = true)) ->
                    YouTubeApiException.QuotaExceeded("YouTube Data API daily quota exceeded. Try again after quota resets.")
                code == 403 -> YouTubeApiException.InvalidKey(
                    "YouTube Data API access denied (HTTP 403). Check API key restrictions and enabled APIs.",
                )
                else -> YouTubeApiException.Network("YouTube Data API request failed (HTTP $code).", err)
            }
        }
        return YouTubeApiException.Network(err.message ?: "Unable to reach YouTube Data API.", err)
    }
}
