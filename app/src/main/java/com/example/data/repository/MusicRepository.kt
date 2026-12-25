package com.example.data.repository

import android.net.Uri
import com.example.data.import.AudioMetadataExtractor
import com.example.data.import.DuplicateCheckResult
import com.example.data.import.DuplicateDetector
import com.example.data.import.FilenameMetadataParser
import com.example.data.local.PreferencesRepository
import com.example.data.local.YouMusicianDao
import com.example.data.model.ImportReport
import com.example.data.model.PlaylistEntity
import com.example.data.model.PlaylistTrackCrossRef
import com.example.data.model.PlaylistWithTracks
import com.example.data.model.SyncLogEntity
import com.example.data.model.TrackEntity
import com.example.data.model.TrackSource
import com.example.network.ChannelStatusDto
import com.example.network.SecurityValidator
import com.example.network.TelegramBackendClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class MusicRepository(
    private val dao: YouMusicianDao,
    private val metadataExtractor: AudioMetadataExtractor,
    private val preferencesRepository: PreferencesRepository,
) {
    val allTracks: Flow<List<TrackEntity>> = dao.observeAllTracks()
    val playlistsWithTracks: Flow<List<PlaylistWithTracks>> = dao.observePlaylistsWithTracks()
    val syncLogs: Flow<List<SyncLogEntity>> = dao.observeSyncLogs()

    fun observePlaylist(playlistId: Long): Flow<PlaylistWithTracks?> =
        dao.observePlaylistWithTracks(playlistId)

    suspend fun getTrackById(trackId: Long): TrackEntity? = dao.getTrackById(trackId)

    suspend fun toggleFavorite(trackId: Long, currentlyFavorite: Boolean) {
        dao.setFavorite(trackId, !currentlyFavorite)
    }

    suspend fun updateCategory(trackId: Long, category: String) {
        dao.updateCategory(trackId, category.trim().ifBlank { "Uncategorized" })
    }

    suspend fun recordPlay(trackId: Long) {
        dao.recordPlay(trackId, System.currentTimeMillis())
    }

    suspend fun deleteTrack(trackId: Long) {
        dao.deleteTrackById(trackId)
    }

    suspend fun createPlaylist(name: String, description: String): Long {
        val now = System.currentTimeMillis()
        return dao.insertPlaylist(
            PlaylistEntity(
                name = name.trim(),
                description = description.trim(),
                createdAt = now,
                updatedAt = now,
            ),
        )
    }

    suspend fun renamePlaylist(playlist: PlaylistEntity, newName: String, newDescription: String) {
        dao.updatePlaylist(
            playlist.copy(
                name = newName.trim().ifBlank { playlist.name },
                description = newDescription.trim(),
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deletePlaylist(playlistId: Long) {
        // Deletes only playlist and cross-refs; tracks remain safely intact in the library.
        dao.deletePlaylistById(playlistId)
    }

    suspend fun addTrackToPlaylist(playlistId: Long, trackId: Long) {
        val pos = dao.getNextPlaylistPosition(playlistId)
        dao.insertPlaylistTrackCrossRef(
            PlaylistTrackCrossRef(playlistId = playlistId, trackId = trackId, position = pos),
        )
        dao.touchPlaylist(playlistId, System.currentTimeMillis())
    }

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        dao.removeTrackFromPlaylist(playlistId, trackId)
        dao.touchPlaylist(playlistId, System.currentTimeMillis())
    }

    suspend fun insertTrackWithDuplicateCheck(
        candidate: TrackEntity,
        skipDuplicates: Boolean = true,
    ): DuplicateCheckResult {
        val existingHash = dao.findByContentHash(candidate.contentHash)
        val existingTg = candidate.telegramFileId?.let { dao.findByTelegramFileId(it) }
        val existingMeta = dao.findByMetadataFingerprint(candidate.metadataFingerprint)
        val result = DuplicateDetector.evaluate(
            contentHash = candidate.contentHash,
            metadataFingerprint = candidate.metadataFingerprint,
            telegramFileId = candidate.telegramFileId,
            existingByHash = existingHash,
            existingByTelegramId = existingTg,
            existingByMetadata = existingMeta,
        )
        if (result is DuplicateCheckResult.Unique || !skipDuplicates) {
            dao.insertTrack(candidate)
        }
        return result
    }

    suspend fun importLocalAudioUris(uris: List<Uri>): ImportReport = withContext(Dispatchers.IO) {
        val skipDuplicates = preferencesRepository.getSnapshot().skipDuplicatesOnImport
        var imported = 0
        var exactDupes = 0
        var metaDupes = 0
        var failed = 0
        val skippedNames = mutableListOf<String>()
        val failedNames = mutableListOf<String>()

        for (uri in uris) {
            try {
                val extracted = metadataExtractor.extractFromUri(uri)
                when (insertTrackWithDuplicateCheck(extracted.track, skipDuplicates)) {
                    is DuplicateCheckResult.Unique -> imported++
                    is DuplicateCheckResult.ExactHashDuplicate,
                    is DuplicateCheckResult.TelegramFileDuplicate -> {
                        if (skipDuplicates) {
                            exactDupes++
                            skippedNames.add("${extracted.track.title} (exact duplicate)")
                        } else {
                            imported++
                        }
                    }
                    is DuplicateCheckResult.MetadataDuplicate -> {
                        if (skipDuplicates) {
                            metaDupes++
                            skippedNames.add("${extracted.track.title} (matching metadata)")
                        } else {
                            imported++
                        }
                    }
                }
            } catch (e: Exception) {
                failed++
                failedNames.add(uri.lastPathSegment ?: "Unknown file")
            }
        }

        val status = when {
            failed == 0 -> "SUCCESS"
            imported > 0 -> "PARTIAL"
            else -> "ERROR"
        }
        dao.insertSyncLog(
            SyncLogEntity(
                source = "LOCAL_IMPORT",
                importedCount = imported,
                skippedDuplicates = exactDupes + metaDupes,
                failedCount = failed,
                status = status,
                message = "Imported $imported track(s), skipped ${exactDupes + metaDupes} duplicate(s).",
            ),
        )

        ImportReport(
            importedCount = imported,
            exactDuplicatesSkipped = exactDupes,
            metadataDuplicatesSkipped = metaDupes,
            failedCount = failed,
            skippedItems = skippedNames,
            failedItems = failedNames,
            sourceLabel = "Device Audio Import",
        )
    }

    suspend fun checkBackendStatus(): Result<ChannelStatusDto> = withContext(Dispatchers.IO) {
        val prefs = preferencesRepository.getSnapshot()
        if (prefs.backendBaseUrl.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Backend URL not configured yet."),
            )
        }
        runCatching {
            val api = TelegramBackendClient.create(prefs.backendBaseUrl, prefs.backendClientKey)
            api.getChannelStatus()
        }
    }

    suspend fun syncFromTelegramBackend(): Result<ImportReport> = withContext(Dispatchers.IO) {
        val prefs = preferencesRepository.getSnapshot()
        if (prefs.backendBaseUrl.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Configure your secure backend HTTPS URL before syncing."),
            )
        }
        runCatching {
            val api = TelegramBackendClient.create(prefs.backendBaseUrl, prefs.backendClientKey)
            runCatching { api.triggerSync() } // Best-effort trigger for polling backends
            val response = api.getTracks(limit = 200)

            var imported = 0
            var exactDupes = 0
            var metaDupes = 0
            var failed = 0
            val skippedNames = mutableListOf<String>()
            val failedNames = mutableListOf<String>()

            for (dto in response.tracks) {
                val safeStream = SecurityValidator.sanitizeStreamUrl(prefs.backendBaseUrl, dto.streamUrl)
                if (safeStream == null) {
                    failed++
                    failedNames.add("${dto.title} (rejected insecure stream URL)")
                    continue
                }
                val durationMs = dto.durationSec.coerceAtLeast(0L) * 1000L
                val category = FilenameMetadataParser.inferCategory(dto.category, "${dto.title} ${dto.artist}")
                val contentHash = dto.contentHash?.takeIf { it.isNotBlank() }
                    ?: DuplicateDetector.sha256Hex("tg:${dto.fileId}")
                val metadataFp = DuplicateDetector.computeMetadataFingerprint(
                    dto.title,
                    dto.artist,
                    durationMs,
                )
                val safeArt = dto.artworkUrl?.takeIf { SecurityValidator.isSafeExternalHttpsUrl(it) }

                val entity = TrackEntity(
                    title = dto.title.trim().ifBlank { "Untitled Track" },
                    artist = dto.artist.trim().ifBlank { "Unknown Artist" },
                    album = dto.album.trim().ifBlank { "You Musician Channel" },
                    category = category,
                    durationMs = durationMs,
                    uri = safeStream,
                    sourceType = TrackSource.TELEGRAM.name,
                    telegramFileId = dto.fileId,
                    telegramMessageId = dto.messageId,
                    contentHash = contentHash,
                    metadataFingerprint = metadataFp,
                    fileSizeBytes = dto.fileSizeBytes,
                    mimeType = dto.mimeType.ifBlank { "audio/mpeg" },
                    artworkUri = safeArt,
                )

                when (insertTrackWithDuplicateCheck(entity, skipDuplicates = prefs.skipDuplicatesOnImport)) {
                    is DuplicateCheckResult.Unique -> imported++
                    is DuplicateCheckResult.TelegramFileDuplicate,
                    is DuplicateCheckResult.ExactHashDuplicate -> {
                        exactDupes++
                        skippedNames.add("${entity.title} (already synced)")
                    }
                    is DuplicateCheckResult.MetadataDuplicate -> {
                        metaDupes++
                        skippedNames.add("${entity.title} (matching metadata)")
                    }
                }
            }

            dao.insertSyncLog(
                SyncLogEntity(
                    source = "TELEGRAM_SYNC",
                    importedCount = imported,
                    skippedDuplicates = exactDupes + metaDupes,
                    failedCount = failed,
                    status = if (failed == 0) "SUCCESS" else "PARTIAL",
                    message = "Synced $imported new track(s) from channel, skipped ${exactDupes + metaDupes} duplicate(s).",
                ),
            )

            ImportReport(
                importedCount = imported,
                exactDuplicatesSkipped = exactDupes,
                metadataDuplicatesSkipped = metaDupes,
                failedCount = failed,
                skippedItems = skippedNames,
                failedItems = failedNames,
                sourceLabel = "You Musician Telegram Channel",
            )
        }.onFailure { err ->
            dao.insertSyncLog(
                SyncLogEntity(
                    source = "TELEGRAM_SYNC",
                    importedCount = 0,
                    skippedDuplicates = 0,
                    failedCount = 0,
                    status = "ERROR",
                    message = err.message ?: "Unable to reach Telegram backend.",
                ),
            )
        }
    }
}
