package com.example.network

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Communicates exclusively with the You Musician secure backend proxy.
 * No Telegram Bot Tokens or direct api.telegram.org calls exist in the Android app.
 */
interface TelegramBackendApi {

    @GET("api/health")
    suspend fun getHealth(): HealthResponseDto

    @GET("api/channel/status")
    suspend fun getChannelStatus(@Query("verify") verify: Boolean? = null): ChannelStatusDto

    @POST("api/channel/verify")
    suspend fun verifyChannel(): ChannelStatusDto

    @GET("api/tracks")
    suspend fun getTracks(
        @Query("mediaType") mediaType: String? = null,
        @Query("category") category: String? = null,
        @Query("country") country: String? = null,
        @Query("language") language: String? = null,
        @Query("genre") genre: String? = null,
        @Query("search") search: String? = null,
        @Query("limit") limit: Int = 200,
        @Query("offset") offset: Int = 0,
    ): TracksResponseDto

    @POST("api/tracks/batch-import")
    suspend fun batchImportRaw(@Body body: okhttp3.RequestBody): BatchImportResponseDto

    @GET("api/tracks/{fileId}/check")
    suspend fun checkTrackStream(@Path("fileId") fileId: String): StreamCheckDto

    @POST("api/sync")
    suspend fun triggerSync(): SyncResponseDto

    @POST("api/sync/retry")
    suspend fun retrySync(): SyncResponseDto

    @PATCH("api/tracks/{songId}")
    suspend fun updateTrackMetadata(
        @Path("songId") songId: String,
        @Body body: UpdateTrackMetadataRequestDto,
    ): UpdateTrackResponseDto
}
