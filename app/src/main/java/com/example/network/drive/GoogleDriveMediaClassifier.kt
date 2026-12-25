package com.example.network.drive

import com.example.data.import.DuplicateDetector
import com.example.data.model.MediaType
import com.example.data.model.MusicCategories
import com.example.data.model.TrackEntity
import com.example.data.model.TrackSource
import com.example.network.SecurityValidator
import java.time.Instant

/**
 * Pure classifier and metadata mapper for Google Drive API v3 files.
 *
 * Guarantees:
 * - Preserves Google Drive as the sole remote source (zero duplicate cloud uploads).
 * - Never fabricates artist/album/country/language fields — keeps unknown values as "Unknown".
 * - Sanitizes Drive file IDs and restricts external links strictly to HTTPS.
 */
object GoogleDriveMediaClassifier {

    const val FOLDER_MIME_TYPE = "application/vnd.google-apps.folder"
    private val DRIVE_FILE_ID_REGEX = Regex("^[A-Za-z0-9_-]{8,128}$")

    private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "flac", "wav", "ogg", "opus", "aac", "wma", "amr")
    private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm", "mov", "avi", "3gp", "m4v")
    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")

    private val MUSIC_VIDEO_HINTS = listOf(
        "music video",
        "official video",
        "official mv",
        "mv",
        "lyric video",
        "acoustic video",
        "live session",
    )

    fun isValidDriveFileId(fileId: String): Boolean =
        DRIVE_FILE_ID_REGEX.matches(fileId.trim())

    fun escapeQueryLiteral(value: String): String =
        value.replace("\\", "\\\\").replace("'", "\\'")

    fun buildMediaStreamUrl(fileId: String): String? {
        val clean = fileId.trim()
        if (!isValidDriveFileId(clean)) return null
        return "https://${GoogleDriveClient.DRIVE_API_HOST}/drive/v3/files/$clean?alt=media"
    }

    fun buildFolderBrowseQuery(parentFolderId: String): String {
        val safeParent = if (parentFolderId.equals("root", ignoreCase = true) || isValidDriveFileId(parentFolderId)) {
            parentFolderId
        } else {
            "root"
        }
        return "'$safeParent' in parents and mimeType = '$FOLDER_MIME_TYPE' and trashed = false"
    }

    fun buildMediaListQuery(folderId: String?, searchQuery: String = ""): String {
        val clauses = mutableListOf<String>("trashed = false")
        clauses.add("mimeType != '$FOLDER_MIME_TYPE'")
        clauses.add("(mimeType contains 'audio/' or mimeType contains 'video/' or mimeType contains 'image/')")
        val cleanFolder = folderId?.trim().orEmpty()
        if (cleanFolder.isNotEmpty() && !cleanFolder.equals("all", ignoreCase = true)) {
            if (cleanFolder.equals("root", ignoreCase = true) || isValidDriveFileId(cleanFolder)) {
                clauses.add("'$cleanFolder' in parents")
            }
        }
        val q = searchQuery.trim()
        if (q.isNotEmpty()) {
            clauses.add("name contains '${escapeQueryLiteral(q)}'")
        }
        return clauses.joinToString(" and ")
    }

    fun classifyMediaType(file: DriveFileDto): MediaType? {
        val mime = file.mimeType.trim().lowercase()
        if (mime == FOLDER_MIME_TYPE || mime.startsWith("application/vnd.google-apps.")) {
            return null
        }
        val ext = file.name.substringAfterLast('.', "").lowercase()
        val loweredName = file.name.lowercase()
        return when {
            mime.startsWith("audio/") || ext in AUDIO_EXTENSIONS -> MediaType.AUDIO
            mime.startsWith("video/") || ext in VIDEO_EXTENSIONS -> {
                if (MUSIC_VIDEO_HINTS.any { loweredName.contains(it) }) MediaType.MUSIC_VIDEO else MediaType.VIDEO
            }
            mime.startsWith("image/") || ext in IMAGE_EXTENSIONS -> MediaType.IMAGE
            else -> null
        }
    }

    fun cleanTitleFromFilename(name: String): String {
        val stripped = name.trim()
            .replace(Regex("\\.(mp3|m4a|flac|wav|ogg|opus|aac|wma|amr|mp4|mkv|webm|mov|avi|3gp|m4v|jpg|jpeg|png|webp|gif|bmp)$", RegexOption.IGNORE_CASE), "")
            .replace('_', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
        return stripped.ifBlank { MusicCategories.UNKNOWN }
    }

    fun toTrackEntity(
        file: DriveFileDto,
        folderId: String,
        folderName: String,
    ): TrackEntity? {
        val mediaType = classifyMediaType(file) ?: return null
        val streamUrl = buildMediaStreamUrl(file.id) ?: return null
        val title = cleanTitleFromFilename(file.name)
        val durationMs = file.videoMediaMetadata?.durationMillis?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        val width = file.videoMediaMetadata?.width ?: file.imageMediaMetadata?.width ?: 0
        val height = file.videoMediaMetadata?.height ?: file.imageMediaMetadata?.height ?: 0
        val sizeBytes = file.size?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        val safeThumb = file.thumbnailLink?.takeIf { SecurityValidator.isSafeExternalHttpsUrl(it) }
        val safeWebView = file.webViewLink?.takeIf { SecurityValidator.isSafeExternalHttpsUrl(it) }
        val modifiedMs = file.modifiedTime
            ?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
            ?: System.currentTimeMillis()
        val contentHash = file.md5Checksum?.trim()?.takeIf { it.isNotBlank() }
            ?.let { DuplicateDetector.sha256Hex("gdrive-md5:$it") }
            ?: DuplicateDetector.sha256Hex("gdrive:${file.id}")
        val fingerprint = DuplicateDetector.computeMetadataFingerprint(
            title = title,
            artist = MusicCategories.UNKNOWN,
            durationMs = durationMs,
        )

        return TrackEntity(
            songId = "gdrive_${file.id}",
            title = title,
            artist = MusicCategories.UNKNOWN,
            album = folderName.ifBlank { MusicCategories.UNKNOWN },
            category = when (mediaType) {
                MediaType.MUSIC_VIDEO -> "Music Video"
                MediaType.VIDEO -> "Video"
                MediaType.IMAGE -> "Image"
                else -> MusicCategories.UNKNOWN
            },
            country = MusicCategories.UNKNOWN,
            language = MusicCategories.UNKNOWN,
            genre = MusicCategories.UNKNOWN,
            mediaType = mediaType.name,
            caption = file.description?.trim().orEmpty(),
            width = width.coerceAtLeast(0),
            height = height.coerceAtLeast(0),
            downloadable = true,
            originalFilename = file.name.trim(),
            durationMs = durationMs,
            uri = streamUrl,
            sourceType = TrackSource.GOOGLE_DRIVE.name,
            driveFileId = file.id.trim(),
            driveFolderId = folderId.trim().ifBlank { "root" },
            driveFolderName = folderName.trim().ifBlank { "My Drive" },
            driveWebViewUrl = safeWebView,
            contentHash = contentHash,
            metadataFingerprint = fingerprint,
            fileSizeBytes = sizeBytes,
            mimeType = file.mimeType.trim().ifBlank { MusicCategories.UNKNOWN },
            artworkUri = safeThumb ?: if (mediaType == MediaType.IMAGE) streamUrl else null,
            uploadedAt = modifiedMs,
        )
    }
}
