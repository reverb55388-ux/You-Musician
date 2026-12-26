package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "tracks",
    indices = [
        Index(value = ["contentHash"]),
        Index(value = ["telegramFileId"]),
        Index(value = ["telegramFileUniqueId"]),
        Index(value = ["driveFileId"]),
        Index(value = ["externalTrackId"]),
        Index(value = ["sourceType"]),
        Index(value = ["category"]),
        Index(value = ["isFavorite"]),
        Index(value = ["mediaType"]),
    ],
)
data class TrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val songId: String = "",
    val title: String,
    val artist: String,
    val album: String,
    val category: String,
    val country: String = "Unknown",
    val language: String = "Unknown",
    val genre: String = "Unknown",
    val mediaType: String = MediaType.AUDIO.name,
    val caption: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val lastPositionMs: Long = 0L,
    val telegramPostUrl: String? = null,
    val downloadable: Boolean = true,
    val streamWarning: String? = null,
    val originalFilename: String = "",
    val durationMs: Long,
    val uri: String,
    val sourceType: String, // TrackSource.name
    val telegramFileId: String? = null,
    val telegramFileUniqueId: String? = null,
    val telegramMessageId: Long? = null,
    val driveFileId: String? = null,
    val driveFolderId: String? = null,
    val driveFolderName: String? = null,
    val driveWebViewUrl: String? = null,
    val externalTrackId: String? = null,
    val externalPlaybackUrl: String? = null,
    val availabilityStatus: String = TrackAvailability.AVAILABLE.name,
    val sourceChannelId: String? = null,
    val contentHash: String,
    val metadataFingerprint: String,
    val fileSizeBytes: Long = 0L,
    val mimeType: String = "audio/mpeg",
    val artworkUri: String? = null,
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val lastPlayedAt: Long? = null,
    val uploadedAt: Long = 0L,
    val addedAt: Long = System.currentTimeMillis(),
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
) {
    val resolvedMediaType: MediaType
        get() = MediaType.fromRaw(mediaType)

    val resolvedSource: TrackSource
        get() = TrackSource.fromRaw(sourceType)

    val resolvedAvailability: TrackAvailability
        get() = runCatching { TrackAvailability.valueOf(availabilityStatus) }
            .getOrDefault(if (downloadable) TrackAvailability.AVAILABLE else TrackAvailability.EXCEEDS_LIMIT)
}
