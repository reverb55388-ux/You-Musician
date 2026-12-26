package com.example.network.spotify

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
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class SpotifyUserDto(
    @Json(name = "id") val id: String = "",
    @Json(name = "display_name") val displayName: String? = null,
    @Json(name = "product") val product: String? = null,
    @Json(name = "country") val country: String? = null,
)

@JsonClass(generateAdapter = true)
data class SpotifyImageDto(
    @Json(name = "url") val url: String = "",
    @Json(name = "width") val width: Int? = null,
    @Json(name = "height") val height: Int? = null,
)

@JsonClass(generateAdapter = true)
data class SpotifyArtistDto(
    @Json(name = "id") val id: String = "",
    @Json(name = "name") val name: String = "",
)

@JsonClass(generateAdapter = true)
data class SpotifyAlbumDto(
    @Json(name = "id") val id: String = "",
    @Json(name = "name") val name: String = "",
    @Json(name = "images") val images: List<SpotifyImageDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class SpotifyExternalUrlsDto(
    @Json(name = "spotify") val spotify: String? = null,
)

@JsonClass(generateAdapter = true)
data class SpotifyTrackDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "name") val name: String = "",
    @Json(name = "duration_ms") val durationMs: Long = 0L,
    @Json(name = "is_playable") val isPlayable: Boolean? = null,
    @Json(name = "artists") val artists: List<SpotifyArtistDto> = emptyList(),
    @Json(name = "album") val album: SpotifyAlbumDto? = null,
    @Json(name = "external_urls") val externalUrls: SpotifyExternalUrlsDto? = null,
)

@JsonClass(generateAdapter = true)
data class SpotifySavedTrackItemDto(
    @Json(name = "added_at") val addedAt: String? = null,
    @Json(name = "track") val track: SpotifyTrackDto? = null,
)

@JsonClass(generateAdapter = true)
data class SpotifySavedTracksResponseDto(
    @Json(name = "next") val next: String? = null,
    @Json(name = "items") val items: List<SpotifySavedTrackItemDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class SpotifyTracksContainerDto(
    @Json(name = "items") val items: List<SpotifyTrackDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class SpotifySearchResponseDto(
    @Json(name = "tracks") val tracks: SpotifyTracksContainerDto? = null,
)

sealed class SpotifyApiException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class TokenExpired(message: String) : SpotifyApiException(message)
    class Forbidden(message: String) : SpotifyApiException(message)
    class RateLimited(message: String) : SpotifyApiException(message)
    class Network(message: String, cause: Throwable? = null) : SpotifyApiException(message, cause)
}

/**
 * Official Spotify Web API v1 client.
 *
 * Policy note: Never extracts, records, or redistributes Spotify audio streams.
 * Playback always routes through the official Spotify Android app / web player
 * while respecting Spotify Premium and Developer Policy rules.
 */
interface SpotifyApi {
    @GET("v1/me")
    suspend fun getMe(): SpotifyUserDto

    @GET("v1/me/tracks")
    suspend fun getSavedTracks(
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int = 0,
    ): SpotifySavedTracksResponseDto

    @GET("v1/search")
    suspend fun searchTracks(
        @Query("q") query: String,
        @Query("type") type: String = "track",
        @Query("limit") limit: Int = 25,
    ): SpotifySearchResponseDto
}

object SpotifyClient {
    const val API_HOST = "api.spotify.com"
    const val BASE_URL = "https://$API_HOST/"
    const val POLICY_NOTICE =
        "Uses official Spotify OAuth 2.0 PKCE + Web API v1 for metadata and saved tracks. " +
            "Audio is never extracted or routed through ExoPlayer — tracks open in the official Spotify app " +
            "and respect Spotify Premium, ads, and availability policies."

    private val moshi: Moshi = Moshi.Builder().build()

    fun create(accessTokenProvider: () -> String?): SpotifyApi {
        val authInterceptor = Interceptor { chain ->
            val req = chain.request()
            val builder = req.newBuilder()
            if (req.url.isHttps && req.url.host.equals(API_HOST, ignoreCase = true)) {
                val token = accessTokenProvider()?.trim()
                if (!token.isNullOrBlank()) {
                    builder.header("Authorization", "Bearer $token")
                }
            }
            chain.proceed(builder.build())
        }
        val okHttp = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor(authInterceptor)
            .build()
        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(SpotifyApi::class.java)
    }

    fun toTrackEntity(track: SpotifyTrackDto, isPremiumUser: Boolean = true): TrackEntity? {
        val id = track.id?.trim().orEmpty()
        if (id.isBlank()) return null
        val title = track.name.trim().ifBlank { MusicCategories.UNKNOWN }
        val artist = track.artists.joinToString(", ") { it.name.trim() }.ifBlank { MusicCategories.UNKNOWN }
        val album = track.album?.name?.trim().takeUnless { it.isNullOrBlank() } ?: MusicCategories.UNKNOWN
        val artwork = track.album?.images?.firstOrNull()?.url
            ?.takeIf { SecurityValidator.isSafeExternalHttpsUrl(it) }
        val officialUrl = track.externalUrls?.spotify
            ?.takeIf { SecurityValidator.isSafeExternalHttpsUrl(it) }
            ?: "https://open.spotify.com/track/$id"
        val playable = track.isPlayable != false
        val availability = when {
            !playable -> TrackAvailability.UNAVAILABLE
            !isPremiumUser -> TrackAvailability.PREMIUM_REQUIRED
            else -> TrackAvailability.EXTERNAL_APP_REQUIRED
        }
        val warning = when (availability) {
            TrackAvailability.UNAVAILABLE -> "Unavailable in your region or removed from Spotify."
            TrackAvailability.PREMIUM_REQUIRED -> "Spotify Free account — opens official Spotify app with standard ads/limits."
            else -> "Opens official Spotify app for authorized playback (no audio extraction)."
        }
        val contentHash = DuplicateDetector.sha256Hex("spotify:$id")
        val fp = DuplicateDetector.computeMetadataFingerprint(title, artist, track.durationMs)

        return TrackEntity(
            songId = "spotify_$id",
            title = title,
            artist = artist,
            album = album,
            category = "Spotify",
            country = MusicCategories.UNKNOWN,
            language = MusicCategories.UNKNOWN,
            genre = MusicCategories.UNKNOWN,
            mediaType = MediaType.AUDIO.name,
            downloadable = false,
            streamWarning = warning,
            originalFilename = "$title.spotify",
            durationMs = track.durationMs.coerceAtLeast(0L),
            uri = officialUrl,
            sourceType = TrackSource.SPOTIFY.name,
            externalTrackId = id,
            externalPlaybackUrl = officialUrl,
            availabilityStatus = availability.name,
            contentHash = contentHash,
            metadataFingerprint = fp,
            mimeType = "audio/spotify-handoff",
            artworkUri = artwork,
        )
    }

    fun mapError(err: Throwable): SpotifyApiException {
        if (err is SpotifyApiException) return err
        if (err is HttpException) {
            return when (err.code()) {
                401 -> SpotifyApiException.TokenExpired(
                    "Spotify session expired (HTTP 401). Please reconnect your Spotify account.",
                )
                403 -> SpotifyApiException.Forbidden(
                    "Spotify rejected this request (HTTP 403). Check app mode, Premium status, or user allowlist in Developer Dashboard.",
                )
                429 -> SpotifyApiException.RateLimited(
                    "Spotify API rate limit reached (HTTP 429). Wait a moment and retry.",
                )
                else -> SpotifyApiException.Network("Spotify API request failed (HTTP ${err.code()}).", err)
            }
        }
        return SpotifyApiException.Network(err.message ?: "Unable to reach Spotify API.", err)
    }
}
