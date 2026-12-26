package com.example.data.import

import com.example.data.model.DuplicateGroup
import com.example.data.model.TrackEntity
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale

sealed class DuplicateCheckResult {
    data object Unique : DuplicateCheckResult()
    data class ExactHashDuplicate(val existingTrack: TrackEntity) : DuplicateCheckResult()
    data class TelegramFileDuplicate(val existingTrack: TrackEntity) : DuplicateCheckResult()
    data class DriveFileDuplicate(val existingTrack: TrackEntity) : DuplicateCheckResult()
    data class ExternalTrackDuplicate(val existingTrack: TrackEntity) : DuplicateCheckResult()
    data class MetadataDuplicate(val existingTrack: TrackEntity) : DuplicateCheckResult()
}

/**
 * Pure, deterministic duplicate detection helper for local imports and Telegram syncs.
 */
object DuplicateDetector {

    private const val SAMPLE_BYTES = 256 * 1024 // 256 KB head sample for fast hashing on mobile

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return buildString(digest.size * 2) {
            for (b in digest) {
                append("%02x".format(b))
            }
        }
    }

    fun sha256Hex(text: String): String = sha256Hex(text.toByteArray(Charsets.UTF_8))

    /**
     * Computes a fast, stable SHA-256 fingerprint from the first 256 KB plus the declared file size.
     * Prevents OOM on large lossless FLAC/WAV files while accurately spotting identical copies.
     */
    fun computeStreamFingerprint(inputStream: InputStream, fileSizeBytes: Long): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update("size:$fileSizeBytes|".toByteArray(Charsets.UTF_8))
        val buffer = ByteArray(16 * 1024)
        var remaining = SAMPLE_BYTES
        while (remaining > 0) {
            val read = inputStream.read(buffer, 0, minOf(buffer.size, remaining))
            if (read <= 0) break
            md.update(buffer, 0, read)
            remaining -= read
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun normalizeToken(input: String): String {
        return input
            .lowercase(Locale.ROOT)
            .replace(Regex("""\s*[\(\[]?(feat\.?|ft\.?|official|audio|hq|hd|remastered)[\)\]]?\s*"""), " ")
            .replace(Regex("""[^a-z0-9\s]"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    fun computeMetadataFingerprint(title: String, artist: String, durationMs: Long): String {
        val normTitle = normalizeToken(title)
        val normArtist = normalizeToken(artist)
        // Bucket duration to nearest 3 seconds to catch minor encoder padding differences.
        val durationBucket = if (durationMs > 0L) (durationMs / 3000L) else 0L
        return sha256Hex("$normTitle|$normArtist|$durationBucket")
    }

    fun evaluate(
        contentHash: String,
        metadataFingerprint: String,
        telegramFileId: String?,
        existingByHash: TrackEntity?,
        existingByTelegramId: TrackEntity?,
        existingByMetadata: TrackEntity?,
        telegramFileUniqueId: String? = null,
        existingByTelegramUniqueId: TrackEntity? = null,
        driveFileId: String? = null,
        existingByDriveFileId: TrackEntity? = null,
        externalTrackId: String? = null,
        existingByExternalTrackId: TrackEntity? = null,
    ): DuplicateCheckResult {
        if (!telegramFileUniqueId.isNullOrBlank() && existingByTelegramUniqueId != null) {
            return DuplicateCheckResult.TelegramFileDuplicate(existingByTelegramUniqueId)
        }
        if (!telegramFileId.isNullOrBlank() && existingByTelegramId != null) {
            return DuplicateCheckResult.TelegramFileDuplicate(existingByTelegramId)
        }
        if (!driveFileId.isNullOrBlank() && existingByDriveFileId != null) {
            return DuplicateCheckResult.DriveFileDuplicate(existingByDriveFileId)
        }
        if (!externalTrackId.isNullOrBlank() && existingByExternalTrackId != null) {
            return DuplicateCheckResult.ExternalTrackDuplicate(existingByExternalTrackId)
        }
        if (contentHash.isNotBlank() && existingByHash != null) {
            return DuplicateCheckResult.ExactHashDuplicate(existingByHash)
        }
        if (metadataFingerprint.isNotBlank() && existingByMetadata != null) {
            return DuplicateCheckResult.MetadataDuplicate(existingByMetadata)
        }
        return DuplicateCheckResult.Unique
    }

    fun findDuplicateGroups(tracks: List<TrackEntity>): List<DuplicateGroup> {
        val groups = mutableListOf<DuplicateGroup>()
        tracks.groupBy { it.contentHash }
            .filter { (hash, list) -> hash.isNotBlank() && list.size > 1 }
            .forEach { (_, list) ->
                groups.add(DuplicateGroup(reason = "Identical file hash", tracks = list))
            }

        val alreadyGroupedIds = groups.flatMap { g -> g.tracks.map { it.id } }.toSet()
        tracks.filterNot { it.id in alreadyGroupedIds }
            .groupBy { it.metadataFingerprint }
            .filter { (fp, list) -> fp.isNotBlank() && list.size > 1 }
            .forEach { (_, list) ->
                groups.add(DuplicateGroup(reason = "Matching title, artist & duration", tracks = list))
            }

        return groups
    }
}
