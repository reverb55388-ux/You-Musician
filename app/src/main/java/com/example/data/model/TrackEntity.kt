package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "tracks",
    indices = [
        Index(value = ["contentHash"]),
        Index(value = ["telegramFileId"]),
        Index(value = ["category"]),
        Index(value = ["isFavorite"]),
    ],
)
data class TrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val artist: String,
    val album: String,
    val category: String,
    val durationMs: Long,
    val uri: String,
    val sourceType: String, // TrackSource.name
    val telegramFileId: String? = null,
    val telegramMessageId: Long? = null,
    val contentHash: String,
    val metadataFingerprint: String,
    val fileSizeBytes: Long = 0L,
    val mimeType: String = "audio/mpeg",
    val artworkUri: String? = null,
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val lastPlayedAt: Long? = null,
    val addedAt: Long = System.currentTimeMillis(),
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
)
