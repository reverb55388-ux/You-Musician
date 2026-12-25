package com.example.network

import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

/**
 * Communicates exclusively with the You Musician secure backend proxy.
 * No Telegram Bot Tokens or direct api.telegram.org calls exist in the Android app.
 */
interface TelegramBackendApi {

    @GET("api/health")
    suspend fun getHealth(): HealthResponseDto

    @GET("api/channel/status")
    suspend fun getChannelStatus(): ChannelStatusDto

    @GET("api/tracks")
    suspend fun getTracks(
        @Query("category") category: String? = null,
        @Query("search") search: String? = null,
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0,
    ): TracksResponseDto

    @POST("api/sync")
    suspend fun triggerSync(): SyncResponseDto
}
