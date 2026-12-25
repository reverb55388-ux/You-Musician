package com.example.data.import

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.TrackEntity
import com.example.data.model.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class ExtractedAudioMetadata(
    val track: TrackEntity,
    val displayFileName: String,
)

/**
 * Extracts real metadata, artwork thumbnails, and SHA-256 duplicate hashes from SAF audio URIs.
 */
class AudioMetadataExtractor(private val context: Context) {

    suspend fun extractFromUri(uri: Uri): ExtractedAudioMetadata = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var displayName = "Untitled Track"
        var fileSizeBytes = 0L

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                    displayName = cursor.getString(nameIdx).orEmpty().ifBlank { displayName }
                }
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                    fileSizeBytes = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                }
            }
        }

        val mimeType = resolver.getType(uri) ?: "audio/mpeg"
        var rawTitle: String? = null
        var rawArtist: String? = null
        var rawAlbum: String? = null
        var rawGenre: String? = null
        var durationMs = 0L
        var bitrateKbps = 0
        var sampleRateHz = 0
        var embeddedArtBytes: ByteArray? = null

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            rawTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            rawArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
            rawAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            rawGenre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val rawBitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 0
            bitrateKbps = if (rawBitrate > 0) rawBitrate / 1000 else 0
            sampleRateHz = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull() ?: 0
            embeddedArtBytes = retriever.embeddedPicture
        } catch (_: Exception) {
            // Fall back cleanly to filename metadata if container metadata is incomplete.
        } finally {
            runCatching { retriever.release() }
        }

        val parsed = FilenameMetadataParser.parse(displayName, rawGenre)
        val title = rawTitle?.trim()?.takeIf { it.isNotBlank() } ?: parsed.title
        val artist = rawArtist?.trim()?.takeIf { it.isNotBlank() } ?: parsed.artist
        val album = rawAlbum?.trim()?.takeIf { it.isNotBlank() } ?: "Unknown"
        val genre = rawGenre?.trim()?.takeIf { it.isNotBlank() } ?: "Unknown"
        val category = if (genre != "Unknown") genre else FilenameMetadataParser.inferCategory(rawGenre, "$title $artist")

        val contentHash = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                DuplicateDetector.computeStreamFingerprint(stream, fileSizeBytes)
            }
        }.getOrNull() ?: DuplicateDetector.sha256Hex("uri:$uri|size:$fileSizeBytes")

        val metadataFingerprint = DuplicateDetector.computeMetadataFingerprint(title, artist, durationMs)

        val artworkUri = embeddedArtBytes?.let { bytes ->
            saveArtworkCache(contentHash, bytes)
        }

        val track = TrackEntity(
            title = title,
            artist = artist,
            album = album,
            category = category,
            country = "Unknown",
            language = "Unknown",
            genre = genre,
            originalFilename = displayName,
            durationMs = durationMs.coerceAtLeast(0L),
            uri = uri.toString(),
            sourceType = TrackSource.LOCAL.name,
            contentHash = contentHash,
            metadataFingerprint = metadataFingerprint,
            fileSizeBytes = fileSizeBytes,
            mimeType = mimeType,
            artworkUri = artworkUri,
            uploadedAt = System.currentTimeMillis(),
            bitrateKbps = bitrateKbps,
            sampleRateHz = sampleRateHz,
        )
        ExtractedAudioMetadata(track = track, displayFileName = displayName)
    }

    private fun saveArtworkCache(hash: String, bytes: ByteArray): String? {
        return runCatching {
            val artDir = File(context.filesDir, "artwork").apply { mkdirs() }
            val safeName = hash.take(16).replace(Regex("[^a-zA-Z0-9]"), "")
            val outFile = File(artDir, "art_$safeName.jpg")
            if (!outFile.exists()) {
                FileOutputStream(outFile).use { it.write(bytes) }
            }
            Uri.fromFile(outFile).toString()
        }.getOrNull()
    }
}
