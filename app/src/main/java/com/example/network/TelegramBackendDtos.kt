package com.example.network

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class HealthResponseDto(
    @Json(name = "ok") val ok: Boolean = false,
    @Json(name = "service") val service: String = "",
    @Json(name = "channelUrl") val channelUrl: String = "",
    @Json(name = "channelConfigured") val channelConfigured: Boolean = false,
    @Json(name = "webhookConfigured") val webhookConfigured: Boolean = false,
    @Json(name = "authEnforced") val authEnforced: Boolean = false,
    @Json(name = "version") val version: String = "",
)

@JsonClass(generateAdapter = true)
data class FailedUploadDto(
    @Json(name = "id") val id: String = "",
    @Json(name = "messageId") val messageId: Long = 0L,
    @Json(name = "fileName") val fileName: String = "Unknown",
    @Json(name = "reason") val reason: String = "",
    @Json(name = "timestamp") val timestamp: String = "",
)

@JsonClass(generateAdapter = true)
data class VerificationCheckDto(
    @Json(name = "verified") val verified: Boolean = false,
    @Json(name = "botOk") val botOk: Boolean = false,
    @Json(name = "botUsername") val botUsername: String = "",
    @Json(name = "channelOk") val channelOk: Boolean = false,
    @Json(name = "channelTitle") val channelTitle: String = "",
    @Json(name = "botIsAdmin") val botIsAdmin: Boolean = false,
    @Json(name = "botMemberStatus") val botMemberStatus: String = "unknown",
    @Json(name = "webhookOk") val webhookOk: Boolean = false,
    @Json(name = "webhookUrl") val webhookUrl: String = "",
    @Json(name = "webhookPendingUpdates") val webhookPendingUpdates: Int = 0,
    @Json(name = "webhookLastError") val webhookLastError: String = "",
    @Json(name = "sampleStreamOk") val sampleStreamOk: Boolean? = null,
    @Json(name = "sampleStreamMessage") val sampleStreamMessage: String = "",
    @Json(name = "checkedAt") val checkedAt: String = "",
    @Json(name = "errors") val errors: List<String> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class ChannelStatusDto(
    @Json(name = "connected") val connected: Boolean = false,
    @Json(name = "botUsername") val botUsername: String = "@YouMusician_bot",
    @Json(name = "channelTitle") val channelTitle: String = "YOU MUSICIAN LIBRARY",
    @Json(name = "channelInviteUrl") val channelInviteUrl: String = "https://t.me/YouMusicianLibrary",
    @Json(name = "syncMode") val syncMode: String = "polling",
    @Json(name = "syncStatus") val syncStatus: String = "idle",
    @Json(name = "trackCount") val trackCount: Int = 0,
    @Json(name = "countsByType") val countsByType: Map<String, Int> = emptyMap(),
    @Json(name = "duplicateCount") val duplicateCount: Int = 0,
    @Json(name = "failedCount") val failedCount: Int = 0,
    @Json(name = "failedUploads") val failedUploads: List<FailedUploadDto> = emptyList(),
    @Json(name = "lastSyncedAt") val lastSyncedAt: String? = null,
    @Json(name = "fileSizeLimitMb") val fileSizeLimitMb: Int = 20,
    @Json(name = "warnings") val warnings: List<String> = emptyList(),
    @Json(name = "verification") val verification: VerificationCheckDto? = null,
)

@JsonClass(generateAdapter = true)
data class StreamCheckDto(
    @Json(name = "ok") val ok: Boolean = false,
    @Json(name = "playable") val playable: Boolean = false,
    @Json(name = "fileSizeBytes") val fileSizeBytes: Long = 0L,
    @Json(name = "error") val error: String? = null,
)

@JsonClass(generateAdapter = true)
data class BatchImportResponseDto(
    @Json(name = "ok") val ok: Boolean = false,
    @Json(name = "indexedCount") val indexedCount: Int = 0,
    @Json(name = "duplicateCount") val duplicateCount: Int = 0,
    @Json(name = "failedCount") val failedCount: Int = 0,
    @Json(name = "total") val total: Int = 0,
    @Json(name = "errors") val errors: List<String> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class RemoteTrackDto(
    @Json(name = "songId") val songId: String = "",
    @Json(name = "fileId") val fileId: String,
    @Json(name = "fileUniqueId") val fileUniqueId: String? = null,
    @Json(name = "messageId") val messageId: Long? = null,
    @Json(name = "mediaType") val mediaType: String = "AUDIO",
    @Json(name = "originalFilename") val originalFilename: String = "Unknown",
    @Json(name = "title") val title: String = "Unknown",
    @Json(name = "artist") val artist: String = "Unknown",
    @Json(name = "album") val album: String = "Unknown",
    @Json(name = "country") val country: String = "Unknown",
    @Json(name = "language") val language: String = "Unknown",
    @Json(name = "genre") val genre: String = "Unknown",
    @Json(name = "category") val category: String = "Unknown",
    @Json(name = "caption") val caption: String = "",
    @Json(name = "durationSec") val durationSec: Long = 0L,
    @Json(name = "fileSizeBytes") val fileSizeBytes: Long = 0L,
    @Json(name = "width") val width: Int = 0,
    @Json(name = "height") val height: Int = 0,
    @Json(name = "mimeType") val mimeType: String = "Unknown",
    @Json(name = "streamUrl") val streamUrl: String,
    @Json(name = "coverUrl") val coverUrl: String? = null,
    @Json(name = "contentHash") val contentHash: String? = null,
    @Json(name = "artworkUrl") val artworkUrl: String? = null,
    @Json(name = "telegramPostUrl") val telegramPostUrl: String? = null,
    @Json(name = "uploadedAt") val uploadedAt: Long = 0L,
    @Json(name = "postedAt") val postedAt: Long = 0L,
    @Json(name = "downloadable") val downloadable: Boolean = true,
    @Json(name = "warning") val warning: String? = null,
)

@JsonClass(generateAdapter = true)
data class TracksResponseDto(
    @Json(name = "tracks") val tracks: List<RemoteTrackDto> = emptyList(),
    @Json(name = "total") val total: Int = 0,
    @Json(name = "countsByType") val countsByType: Map<String, Int> = emptyMap(),
    @Json(name = "lastSyncedAt") val lastSyncedAt: String? = null,
    @Json(name = "duplicateCount") val duplicateCount: Int = 0,
    @Json(name = "failedCount") val failedCount: Int = 0,
)

@JsonClass(generateAdapter = true)
data class SyncResponseDto(
    @Json(name = "ok") val ok: Boolean = false,
    @Json(name = "indexedCount") val indexedCount: Int = 0,
    @Json(name = "duplicateCount") val duplicateCount: Int = 0,
    @Json(name = "failedCount") val failedCount: Int = 0,
    @Json(name = "syncMode") val syncMode: String = "polling",
    @Json(name = "message") val message: String = "",
)

@JsonClass(generateAdapter = true)
data class UpdateTrackMetadataRequestDto(
    @Json(name = "title") val title: String,
    @Json(name = "artist") val artist: String,
    @Json(name = "album") val album: String,
    @Json(name = "country") val country: String,
    @Json(name = "language") val language: String,
    @Json(name = "genre") val genre: String,
    @Json(name = "category") val category: String,
    @Json(name = "mediaType") val mediaType: String,
)

@JsonClass(generateAdapter = true)
data class UpdateTrackResponseDto(
    @Json(name = "ok") val ok: Boolean = false,
    @Json(name = "track") val track: RemoteTrackDto? = null,
)
