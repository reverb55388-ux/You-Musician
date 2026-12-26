package com.example.network.apple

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
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@JsonClass(generateAdapter = true)
data class AppleArtworkDto(
    @Json(name = "width") val width: Int = 0,
    @Json(name = "height") val height: Int = 0,
    @Json(name = "url") val url: String = "",
)

@JsonClass(generateAdapter = true)
data class AppleSongAttributesDto(
    @Json(name = "name") val name: String = "",
    @Json(name = "artistName") val artistName: String = "",
    @Json(name = "albumName") val albumName: String = "",
    @Json(name = "durationInMillis") val durationInMillis: Long = 0L,
    @Json(name = "genreNames") val genreNames: List<String> = emptyList(),
    @Json(name = "url") val url: String = "",
    @Json(name = "artwork") val artwork: AppleArtworkDto? = null,
    @Json(name = "playParams") val playParams: ApplePlayParamsDto? = null,
)

@JsonClass(generateAdapter = true)
data class ApplePlayParamsDto(
    @Json(name = "id") val id: String = "",
    @Json(name = "kind") val kind: String = "",
)

@JsonClass(generateAdapter = true)
data class AppleSongResourceDto(
    @Json(name = "id") val id: String = "",
    @Json(name = "type") val type: String = "",
    @Json(name = "attributes") val attributes: AppleSongAttributesDto = AppleSongAttributesDto(),
)

@JsonClass(generateAdapter = true)
data class AppleSongsListDto(
    @Json(name = "data") val data: List<AppleSongResourceDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class AppleSearchResultsDto(
    @Json(name = "songs") val songs: AppleSongsListDto? = null,
)

@JsonClass(generateAdapter = true)
data class AppleSearchResponseDto(
    @Json(name = "results") val results: AppleSearchResultsDto? = null,
)

@JsonClass(generateAdapter = true)
data class AppleStorefrontDto(
    @Json(name = "id") val id: String = "",
    @Json(name = "attributes") val attributes: AppleStorefrontAttributesDto? = null,
)

@JsonClass(generateAdapter = true)
data class AppleStorefrontAttributesDto(
    @Json(name = "name") val name: String = "",
    @Json(name = "defaultLanguageTag") val defaultLanguageTag: String = "",
)

@JsonClass(generateAdapter = true)
data class AppleStorefrontResponseDto(
    @Json(name = "data") val data: List<AppleStorefrontDto> = emptyList(),
)

sealed class AppleMusicApiException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class TokenInvalid(message: String) : AppleMusicApiException(message)
    class RegionRestricted(message: String) : AppleMusicApiException(message)
    class Network(message: String, cause: Throwable? = null) : AppleMusicApiException(message, cause)
}

/**
 * Official Apple Music API v1 REST client (https://api.music.apple.com/v1/).
 *
 * Security & policy constraints:
 * - Developer Token JWT is held strictly in memory (never hardcoded, never logged, never saved in plain text).
 * - Apple does NOT publish the MusicKit Android SDK (.aar) on Maven Central / Google Maven, so
 *   full DRM playback inside ExoPlayer is unavailable and prohibited. Track playback hands off
 *   cleanly to the official Apple Music app / web link.
 */
interface AppleMusicApi {
    @GET("v1/storefronts/{storefront}")
    suspend fun getStorefront(
        @Path("storefront") storefront: String,
    ): AppleStorefrontResponseDto

    @GET("v1/catalog/{storefront}/search")
    suspend fun searchCatalog(
        @Path("storefront") storefront: String,
        @Query("term") term: String,
        @Query("types") types: String = "songs",
        @Query("limit") limit: Int = 20,
    ): AppleSearchResponseDto
}

class AppleMusicTokenHolder {
    private val devTokenRef = AtomicReference<String?>(null)

    fun setDeveloperToken(token: String?) {
        devTokenRef.set(token?.trim()?.takeIf { it.isNotEmpty() })
    }

    fun currentDeveloperToken(): String? = devTokenRef.get()?.takeIf { it.isNotBlank() }

    fun hasToken(): Boolean = currentDeveloperToken() != null

    fun clear() {
        devTokenRef.set(null)
    }
}

object AppleMusicClient {
    const val API_HOST = "api.music.apple.com"
    const val BASE_URL = "https://$API_HOST/"
    const val LIMITATION_NOTICE =
        "Apple does not publish the MusicKit Android SDK (.aar) on Maven Central or Google Maven, " +
            "and DRM-protected Apple Music streams cannot be played inside ExoPlayer. " +
            "You Musician supports official MusicKit REST catalog discovery with a Developer Token " +
            "and opens the official Apple Music app for authorized playback."

    private val moshi: Moshi = Moshi.Builder().build()

    fun isValidStorefront(storefront: String): Boolean =
        Regex("^[a-zA-Z]{2}$").matches(storefront.trim())

    fun create(tokenProvider: () -> String?): AppleMusicApi {
        val authInterceptor = Interceptor { chain ->
            val req = chain.request()
            val builder = req.newBuilder()
            if (req.url.isHttps && req.url.host.equals(API_HOST, ignoreCase = true)) {
                val token = tokenProvider()?.trim()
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
            .create(AppleMusicApi::class.java)
    }

    fun resolveArtworkUrl(artwork: AppleArtworkDto?): String? {
        val raw = artwork?.url?.trim().orEmpty()
        if (raw.isBlank()) return null
        val sized = raw.replace("{w}", "600").replace("{h}", "600")
        return sized.takeIf { SecurityValidator.isSafeExternalHttpsUrl(it) }
    }

    fun toTrackEntity(song: AppleSongResourceDto, storefront: String): TrackEntity? {
        val id = song.id.trim()
        if (id.isBlank()) return null
        val attr = song.attributes
        val title = attr.name.trim().ifBlank { MusicCategories.UNKNOWN }
        val artist = attr.artistName.trim().ifBlank { MusicCategories.UNKNOWN }
        val album = attr.albumName.trim().ifBlank { MusicCategories.UNKNOWN }
        val genre = attr.genreNames.firstOrNull()?.trim().takeUnless { it.isNullOrBlank() } ?: MusicCategories.UNKNOWN
        val officialUrl = attr.url.trim()
            .takeIf { SecurityValidator.isSafeExternalHttpsUrl(it) }
            ?: "https://music.apple.com/${storefront.lowercase()}/song/$id"
        val artwork = resolveArtworkUrl(attr.artwork)
        val contentHash = DuplicateDetector.sha256Hex("applemusic:$id")
        val fp = DuplicateDetector.computeMetadataFingerprint(title, artist, attr.durationInMillis)

        return TrackEntity(
            songId = "apple_$id",
            title = title,
            artist = artist,
            album = album,
            category = genre,
            country = storefront.uppercase(),
            language = MusicCategories.UNKNOWN,
            genre = genre,
            mediaType = MediaType.AUDIO.name,
            downloadable = false,
            streamWarning = "DRM-protected — opens official Apple Music app (requires Apple Music subscription for full track).",
            originalFilename = "$title.apple",
            durationMs = attr.durationInMillis.coerceAtLeast(0L),
            uri = officialUrl,
            sourceType = TrackSource.APPLE_MUSIC.name,
            externalTrackId = id,
            externalPlaybackUrl = officialUrl,
            availabilityStatus = TrackAvailability.EXTERNAL_APP_REQUIRED.name,
            contentHash = contentHash,
            metadataFingerprint = fp,
            mimeType = "audio/apple-music-handoff",
            artworkUri = artwork,
        )
    }

    fun mapError(err: Throwable): AppleMusicApiException {
        if (err is AppleMusicApiException) return err
        if (err is HttpException) {
            return when (err.code()) {
                401 -> AppleMusicApiException.TokenInvalid(
                    "Apple Music Developer Token is invalid or expired (HTTP 401). Paste a fresh JWT from your Apple Developer backend.",
                )
                403 -> AppleMusicApiException.RegionRestricted(
                    "Apple Music access denied or restricted in this storefront (HTTP 403).",
                )
                else -> AppleMusicApiException.Network("Apple Music API request failed (HTTP ${err.code()}).", err)
            }
        }
        return AppleMusicApiException.Network(err.message ?: "Unable to reach Apple Music API.", err)
    }
}
