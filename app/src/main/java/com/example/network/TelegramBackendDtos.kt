package com.example.network

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class HealthResponseDto(
    @Json(name = "ok") val ok: Boolean = false,
    @Json(name = "service") val service: String = "",
    @Json(name = "channelConfigured") val channelConfigured: Boolean = false,
    @Json(name = "version") val version: String = "",
)

@JsonClass(generateAdapter = true)
data class ChannelStatusDto(
    @Json(name = "connected") val connected: Boolean = false,
    @Json(name = "channelTitle") val channelTitle: String = "",
    @Json(name = "channelInviteUrl") val channelInviteUrl: String = "",
    @Json(name = "trackCount") val trackCount: Int = 0,
    @Json(name = "lastSyncedAt") val lastSyncedAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class RemoteTrackDto(
    @Json(name = "fileId") val fileId: String,
    @Json(name = "messageId") val messageId: Long? = null,
    @Json(name = "title") val title: String,
    @Json(name = "artist") val artist: String = "Unknown Artist",
    @Json(name = "album") val album: String = "You Musician Channel",
    @Json(name = "category") val category: String = "",
    @Json(name = "durationSec") val durationSec: Long = 0L,
    @Json(name = "fileSizeBytes") val fileSizeBytes: Long = 0L,
    @Json(name = "mimeType") val mimeType: String = "audio/mpeg",
    @Json(name = "streamUrl") val streamUrl: String,
    @Json(name = "contentHash") val contentHash: String? = null,
    @Json(name = "artworkUrl") val artworkUrl: String? = null,
)

@JsonClass(generateAdapter = true)
data class TracksResponseDto(
    @Json(name = "tracks") val tracks: List<RemoteTrackDto> = emptyList(),
    @Json(name = "total") val total: Int = 0,
)

@JsonClass(generateAdapter = true)
data class SyncResponseDto(
    @Json(name = "ok") val ok: Boolean = false,
    @Json(name = "indexedCount") val indexedCount: Int = 0,
    @Json(name = "message") val message: String = "",
)
