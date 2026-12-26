package com.example.data.repository

import android.net.Uri
import com.example.data.import.AudioMetadataExtractor
import com.example.data.import.DuplicateCheckResult
import com.example.data.import.DuplicateDetector
import com.example.data.local.PreferencesRepository
import com.example.data.local.YouMusicianDao
import com.example.data.model.ImportReport
import com.example.data.model.MediaType
import com.example.data.model.MusicCategories
import com.example.data.model.PlaylistEntity
import com.example.data.model.PlaylistTrackCrossRef
import com.example.data.model.PlaylistWithTracks
import com.example.data.model.SyncLogEntity
import com.example.data.model.TelegramChannelEntity
import com.example.data.model.TrackEntity
import com.example.data.model.TrackSource
import com.example.network.BatchImportResponseDto
import com.example.network.ChannelConnectionEvaluator
import com.example.network.ChannelStatusDto
import com.example.network.SecurityValidator
import com.example.network.TelegramBackendClient
import com.example.network.TelegramChannelParser
import com.example.network.UpdateTrackMetadataRequestDto
import com.example.network.apple.AppleMusicApi
import com.example.network.apple.AppleMusicApiException
import com.example.network.apple.AppleMusicClient
import com.example.network.apple.AppleMusicTokenHolder
import com.example.network.drive.DriveAboutDto
import com.example.network.drive.DriveApiException
import com.example.network.drive.DriveFolderItem
import com.example.network.drive.DriveVerificationInfo
import com.example.network.drive.GoogleDriveApi
import com.example.network.drive.GoogleDriveAuthManager
import com.example.network.drive.GoogleDriveClient
import com.example.network.drive.GoogleDriveConnectionEvaluator
import com.example.network.drive.GoogleDriveMediaClassifier
import com.example.network.spotify.SpotifyApi
import com.example.network.spotify.SpotifyApiException
import com.example.network.spotify.SpotifyAuthManager
import com.example.network.spotify.SpotifyClient
import com.example.network.spotify.SpotifyUserDto
import com.example.network.youtube.YouTubeApiException
import com.example.network.youtube.YouTubeDataApi
import com.example.network.youtube.YouTubeMusicClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.Instant

class MusicRepository(
    private val dao: YouMusicianDao,
    private val metadataExtractor: AudioMetadataExtractor,
    private val preferencesRepository: PreferencesRepository,
    private val driveAuthManager: GoogleDriveAuthManager? = null,
    private val driveApiFactory: ((() -> String?) -> GoogleDriveApi) = { provider -> GoogleDriveClient.create(provider) },
    private val youtubeApiFactory: () -> YouTubeDataApi = { YouTubeMusicClient.create() },
    private val appleMusicTokenHolder: AppleMusicTokenHolder? = null,
    private val appleMusicApiFactory: ((() -> String?) -> AppleMusicApi) = { provider -> AppleMusicClient.create(provider) },
    private val spotifyAuthManager: SpotifyAuthManager? = null,
    private val spotifyApiFactory: ((() -> String?) -> SpotifyApi) = { provider -> SpotifyClient.create(provider) },
) {
    val allTracks: Flow<List<TrackEntity>> = dao.observeAllTracks()
    val playlistsWithTracks: Flow<List<PlaylistWithTracks>> = dao.observePlaylistsWithTracks()
    val syncLogs: Flow<List<SyncLogEntity>> = dao.observeSyncLogs()
    val telegramChannels: Flow<List<TelegramChannelEntity>> = dao.observeTelegramChannels()

    fun observePlaylist(playlistId: Long): Flow<PlaylistWithTracks?> =
        dao.observePlaylistWithTracks(playlistId)

    suspend fun getTrackById(trackId: Long): TrackEntity? = dao.getTrackById(trackId)

    suspend fun toggleFavorite(trackId: Long, currentlyFavorite: Boolean) {
        dao.setFavorite(trackId, !currentlyFavorite)
    }

    suspend fun updateCategory(trackId: Long, category: String) {
        dao.updateCategory(trackId, category.trim().ifBlank { MusicCategories.UNKNOWN })
    }

    suspend fun saveLastPosition(trackId: Long, positionMs: Long) {
        dao.updateLastPosition(trackId, positionMs.coerceAtLeast(0L))
    }

    /**
     * Updates item metadata and mediaType locally right away and performs a best-effort
     * PATCH to the backend catalog when connected.
     */
    suspend fun editTrackMetadata(
        track: TrackEntity,
        title: String,
        artist: String,
        album: String,
        country: String,
        language: String,
        genre: String,
        mediaType: MediaType = track.resolvedMediaType,
    ): Boolean = withContext(Dispatchers.IO) {
        val safeTitle = title.trim().ifBlank { MusicCategories.UNKNOWN }
        val safeArtist = artist.trim().ifBlank { MusicCategories.UNKNOWN }
        val safeAlbum = album.trim().ifBlank { MusicCategories.UNKNOWN }
        val safeCountry = country.trim().ifBlank { MusicCategories.UNKNOWN }
        val safeLanguage = language.trim().ifBlank { MusicCategories.UNKNOWN }
        val safeGenre = genre.trim().ifBlank { MusicCategories.UNKNOWN }
        val safeCategory = when {
            safeGenre != MusicCategories.UNKNOWN -> safeGenre
            safeLanguage != MusicCategories.UNKNOWN -> safeLanguage
            else -> MusicCategories.UNKNOWN
        }
        val fp = DuplicateDetector.computeMetadataFingerprint(safeTitle, safeArtist, track.durationMs)

        dao.updateTrackMetadata(
            trackId = track.id,
            title = safeTitle,
            artist = safeArtist,
            album = safeAlbum,
            country = safeCountry,
            language = safeLanguage,
            genre = safeGenre,
            category = safeCategory,
            mediaType = mediaType.name,
            metadataFingerprint = fp,
        )

        val prefs = preferencesRepository.getSnapshot()
        val remoteId = track.songId.ifBlank { track.telegramFileId.orEmpty() }
        if (prefs.backendBaseUrl.isBlank() || remoteId.isBlank() || track.sourceType != TrackSource.TELEGRAM.name) {
            return@withContext true
        }
        runCatching {
            val api = TelegramBackendClient.create(prefs.backendBaseUrl, prefs.backendClientKey)
            api.updateTrackMetadata(
                songId = remoteId,
                body = UpdateTrackMetadataRequestDto(
                    title = safeTitle,
                    artist = safeArtist,
                    album = safeAlbum,
                    country = safeCountry,
                    language = safeLanguage,
                    genre = safeGenre,
                    category = safeCategory,
                    mediaType = mediaType.name,
                ),
            ).ok
        }.getOrDefault(false)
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
        val existingUnique = candidate.telegramFileUniqueId?.let { dao.findByTelegramFileUniqueId(it) }
        val existingHash = dao.findByContentHash(candidate.contentHash)
        val existingTg = candidate.telegramFileId?.let { dao.findByTelegramFileId(it) }
        val existingDrive = candidate.driveFileId?.let { dao.findByDriveFileId(it) }
        val existingExternal = candidate.externalTrackId?.let {
            dao.findByExternalTrackId(candidate.sourceType, it)
        }
        // Don't collapse distinct images/attachments sharing generic captions
        val isGenericVisual = candidate.resolvedMediaType == MediaType.IMAGE || candidate.resolvedMediaType == MediaType.OTHER
        val existingMeta = if (isGenericVisual) null else dao.findByMetadataFingerprint(candidate.metadataFingerprint)
        val result = DuplicateDetector.evaluate(
            contentHash = candidate.contentHash,
            metadataFingerprint = if (isGenericVisual) "" else candidate.metadataFingerprint,
            telegramFileId = candidate.telegramFileId,
            existingByHash = existingHash,
            existingByTelegramId = existingTg,
            existingByMetadata = existingMeta,
            telegramFileUniqueId = candidate.telegramFileUniqueId,
            existingByTelegramUniqueId = existingUnique,
            driveFileId = candidate.driveFileId,
            existingByDriveFileId = existingDrive,
            externalTrackId = candidate.externalTrackId,
            existingByExternalTrackId = existingExternal,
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
                    is DuplicateCheckResult.TelegramFileDuplicate,
                    is DuplicateCheckResult.DriveFileDuplicate,
                    is DuplicateCheckResult.ExternalTrackDuplicate -> {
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
            } catch (_: Exception) {
                failed++
                failedNames.add(uri.lastPathSegment ?: MusicCategories.UNKNOWN)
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
                message = "Imported $imported media item(s), skipped ${exactDupes + metaDupes} duplicate(s).",
            ),
        )

        ImportReport(
            importedCount = imported,
            exactDuplicatesSkipped = exactDupes,
            metadataDuplicatesSkipped = metaDupes,
            failedCount = failed,
            skippedItems = skippedNames,
            failedItems = failedNames,
            sourceLabel = "Device Media Import",
        )
    }

    suspend fun checkBackendStatus(forceVerify: Boolean = false): Result<ChannelStatusDto> = withContext(Dispatchers.IO) {
        val prefs = preferencesRepository.getSnapshot()
        if (prefs.backendBaseUrl.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Backend URL not configured yet."),
            )
        }
        runCatching {
            val api = TelegramBackendClient.create(prefs.backendBaseUrl, prefs.backendClientKey)
            if (forceVerify) api.verifyChannel() else api.getChannelStatus()
        }
    }

    suspend fun submitBatchImport(rawJson: String): Result<BatchImportResponseDto> = withContext(Dispatchers.IO) {
        val prefs = preferencesRepository.getSnapshot()
        if (prefs.backendBaseUrl.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Configure your secure backend HTTPS URL before importing."),
            )
        }
        val normalized = ChannelConnectionEvaluator.normalizeBatchImportJson(rawJson)
            .getOrElse { return@withContext Result.failure(it) }
        runCatching {
            val api = TelegramBackendClient.create(prefs.backendBaseUrl, prefs.backendClientKey)
            val body = normalized.toRequestBody("application/json; charset=utf-8".toMediaType())
            val response = api.batchImportRaw(body)
            dao.insertSyncLog(
                SyncLogEntity(
                    source = "TELEGRAM_SYNC",
                    importedCount = response.indexedCount,
                    skippedDuplicates = response.duplicateCount,
                    failedCount = response.failedCount,
                    status = if (response.failedCount == 0) "SUCCESS" else "PARTIAL",
                    message = "Initial import: ${response.indexedCount} added, ${response.duplicateCount} duplicates, ${response.failedCount} failed.",
                ),
            )
            response
        }
    }

    suspend fun syncFromTelegramBackend(
        retryFailed: Boolean = false,
        silent: Boolean = false,
    ): Result<ImportReport> = withContext(Dispatchers.IO) {
        val prefs = preferencesRepository.getSnapshot()
        if (prefs.backendBaseUrl.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Configure your secure backend HTTPS URL before syncing."),
            )
        }
        runCatching {
            val api = TelegramBackendClient.create(prefs.backendBaseUrl, prefs.backendClientKey)
            val syncWarning = runCatching {
                val res = if (retryFailed) api.retrySync() else api.triggerSync()
                if (!res.ok && res.message.isNotBlank()) res.message else null
            }.getOrElse { it.message ?: "Live Telegram sync warning" }
            val response = api.getTracks(limit = 200)

            var imported = 0
            var exactDupes = 0
            var metaDupes = 0
            var failed = 0
            val skippedNames = mutableListOf<String>()
            val failedNames = mutableListOf<String>()
            if (!syncWarning.isNullOrBlank()) {
                failedNames.add(syncWarning)
            }

            for (dto in response.tracks) {
                val safeStream = SecurityValidator.sanitizeStreamUrl(prefs.backendBaseUrl, dto.streamUrl)
                if (safeStream == null) {
                    failed++
                    failedNames.add("${dto.title} (rejected insecure stream URL)")
                    continue
                }
                val durationMs = dto.durationSec.coerceAtLeast(0L) * 1000L
                val safeMediaType = MediaType.fromRaw(dto.mediaType)
                val safeTitle = dto.title.trim().ifBlank { MusicCategories.UNKNOWN }
                val safeArtist = dto.artist.trim().ifBlank { MusicCategories.UNKNOWN }
                val safeAlbum = dto.album.trim().ifBlank { MusicCategories.UNKNOWN }
                val safeCountry = dto.country.trim().ifBlank { MusicCategories.UNKNOWN }
                val safeLanguage = dto.language.trim().ifBlank { MusicCategories.UNKNOWN }
                val safeGenre = dto.genre.trim().ifBlank { MusicCategories.UNKNOWN }
                val safeCategory = dto.category.trim().takeIf { it.isNotBlank() && it != MusicCategories.UNKNOWN }
                    ?: safeGenre.takeIf { it != MusicCategories.UNKNOWN }
                    ?: safeLanguage.takeIf { it != MusicCategories.UNKNOWN }
                    ?: safeMediaType.label

                val fileUniqueId = dto.fileUniqueId?.trim()?.takeIf { it.isNotBlank() }
                val contentHash = dto.contentHash?.takeIf { it.isNotBlank() }
                    ?: DuplicateDetector.sha256Hex("tg:${fileUniqueId ?: dto.fileId}")
                val metadataFp = DuplicateDetector.computeMetadataFingerprint(
                    safeTitle,
                    safeArtist,
                    durationMs,
                )
                val rawArt = dto.coverUrl ?: dto.artworkUrl ?: if (safeMediaType == MediaType.IMAGE) dto.streamUrl else null
                val safeArt = rawArt?.let { art ->
                    SecurityValidator.sanitizeStreamUrl(prefs.backendBaseUrl, art)
                        ?: art.takeIf { SecurityValidator.isSafeExternalHttpsUrl(it) }
                }
                val safePostUrl = dto.telegramPostUrl?.takeIf { SecurityValidator.isSafeExternalHttpsUrl(it) }
                val uploadedAt = when {
                    dto.uploadedAt > 0L -> dto.uploadedAt
                    dto.postedAt > 0L -> dto.postedAt
                    else -> System.currentTimeMillis()
                }

                // Store even >20 MB items so they appear with a clear warning & Open in Telegram fallback.
                val entity = TrackEntity(
                    songId = dto.songId.trim(),
                    title = safeTitle,
                    artist = safeArtist,
                    album = safeAlbum,
                    category = safeCategory,
                    country = safeCountry,
                    language = safeLanguage,
                    genre = safeGenre,
                    mediaType = safeMediaType.name,
                    caption = dto.caption.trim(),
                    width = dto.width.coerceAtLeast(0),
                    height = dto.height.coerceAtLeast(0),
                    telegramPostUrl = safePostUrl,
                    downloadable = dto.downloadable,
                    streamWarning = dto.warning?.trim()?.takeIf { it.isNotBlank() },
                    originalFilename = dto.originalFilename.trim(),
                    durationMs = durationMs,
                    uri = safeStream,
                    sourceType = TrackSource.TELEGRAM.name,
                    telegramFileId = dto.fileId,
                    telegramFileUniqueId = fileUniqueId,
                    telegramMessageId = dto.messageId,
                    contentHash = contentHash,
                    metadataFingerprint = metadataFp,
                    fileSizeBytes = dto.fileSizeBytes,
                    mimeType = dto.mimeType.trim().ifBlank { MusicCategories.UNKNOWN },
                    artworkUri = safeArt,
                    uploadedAt = uploadedAt,
                )

                when (insertTrackWithDuplicateCheck(entity, skipDuplicates = prefs.skipDuplicatesOnImport)) {
                    is DuplicateCheckResult.Unique -> {
                        imported++
                        if (!dto.downloadable && !dto.warning.isNullOrBlank()) {
                            failedNames.add("${entity.title} (${dto.warning})")
                        }
                    }
                    is DuplicateCheckResult.TelegramFileDuplicate,
                    is DuplicateCheckResult.DriveFileDuplicate,
                    is DuplicateCheckResult.ExternalTrackDuplicate,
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

            if (!silent || imported > 0 || failed > 0) {
                dao.insertSyncLog(
                    SyncLogEntity(
                        source = "TELEGRAM_SYNC",
                        importedCount = imported,
                        skippedDuplicates = exactDupes + metaDupes,
                        failedCount = failed,
                        status = if (failed == 0) "SUCCESS" else "PARTIAL",
                        message = "Synced $imported new item(s) from YOU MUSICIAN LIBRARY, skipped ${exactDupes + metaDupes} duplicate(s).",
                    ),
                )
            }

            ImportReport(
                importedCount = imported,
                exactDuplicatesSkipped = exactDupes,
                metadataDuplicatesSkipped = metaDupes,
                failedCount = failed,
                skippedItems = skippedNames,
                failedItems = failedNames,
                sourceLabel = "YOU MUSICIAN LIBRARY",
            )
        }.onFailure { err ->
            if (!silent) {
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

    // ------------------------------------------------------------------
    // Google Drive official API v3 operations (independent from Telegram)
    // ------------------------------------------------------------------

    private fun requireDriveApi(): GoogleDriveApi {
        val auth = driveAuthManager
            ?: throw DriveApiException.TokenExpired("Google Drive authentication manager is unavailable.")
        if (!auth.hasActiveSession()) {
            throw DriveApiException.TokenExpired("Connect your Google account to verify Google Drive.")
        }
        return driveApiFactory { auth.currentAccessToken() }
    }

    suspend fun verifyGoogleDriveConnection(): Result<DriveVerificationInfo> = withContext(Dispatchers.IO) {
        try {
            val api = requireDriveApi()
            val about: DriveAboutDto = api.getAbout()
            val nowIso = Instant.now().toString()
            when (val eval = GoogleDriveConnectionEvaluator.evaluateAbout(about, nowIso)) {
                is GoogleDriveConnectionEvaluator.Evaluation.Verified -> {
                    preferencesRepository.setDriveAccount(eval.info.email, eval.info.displayName)
                    Result.success(eval.info)
                }
                is GoogleDriveConnectionEvaluator.Evaluation.Unverified -> {
                    Result.failure(DriveApiException.AccessDenied(eval.reason))
                }
            }
        } catch (err: Throwable) {
            val mapped = GoogleDriveClient.mapError(err)
            if (mapped is DriveApiException.TokenExpired) {
                driveAuthManager?.clearInvalidToken()
            }
            Result.failure(mapped)
        }
    }

    suspend fun browseDriveFolders(parentFolderId: String = "root"): Result<List<DriveFolderItem>> = withContext(Dispatchers.IO) {
        try {
            val api = requireDriveApi()
            val resp = api.listFiles(
                query = GoogleDriveMediaClassifier.buildFolderBrowseQuery(parentFolderId),
                pageSize = 100,
                orderBy = "name",
            )
            val folders = resp.files
                .filter { it.mimeType == GoogleDriveMediaClassifier.FOLDER_MIME_TYPE && it.id.isNotBlank() }
                .map { DriveFolderItem(id = it.id, name = it.name, modifiedTime = it.modifiedTime.orEmpty()) }
            Result.success(folders)
        } catch (err: Throwable) {
            val mapped = GoogleDriveClient.mapError(err)
            if (mapped is DriveApiException.TokenExpired) {
                driveAuthManager?.clearInvalidToken()
            }
            Result.failure(mapped)
        }
    }

    suspend fun syncGoogleDriveFolder(
        folderId: String,
        folderName: String,
        searchQuery: String = "",
        silent: Boolean = false,
    ): Result<ImportReport> = withContext(Dispatchers.IO) {
        try {
            val api = requireDriveApi()
            val prefs = preferencesRepository.getSnapshot()
            var pageToken: String? = null
            var pagesFetched = 0
            var imported = 0
            var exactDupes = 0
            var metaDupes = 0
            var failed = 0
            val skippedNames = mutableListOf<String>()
            val failedNames = mutableListOf<String>()

            do {
                val resp = api.listFiles(
                    query = GoogleDriveMediaClassifier.buildMediaListQuery(folderId, searchQuery),
                    pageSize = 100,
                    pageToken = pageToken,
                )
                for (file in resp.files) {
                    val entity = GoogleDriveMediaClassifier.toTrackEntity(file, folderId, folderName)
                        ?: continue
                    when (insertTrackWithDuplicateCheck(entity, skipDuplicates = prefs.skipDuplicatesOnImport)) {
                        is DuplicateCheckResult.Unique -> imported++
                        is DuplicateCheckResult.DriveFileDuplicate,
                        is DuplicateCheckResult.TelegramFileDuplicate,
                        is DuplicateCheckResult.ExternalTrackDuplicate,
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
                pageToken = resp.nextPageToken
                pagesFetched++
            } while (!pageToken.isNullOrBlank() && pagesFetched < 5)

            val nowIso = Instant.now().toString()
            preferencesRepository.setDriveLastSyncedAt(nowIso)
            if (searchQuery.isBlank() && !folderId.equals("all", ignoreCase = true)) {
                preferencesRepository.setDriveFolder(folderId, folderName)
            }

            if (!silent || imported > 0) {
                dao.insertSyncLog(
                    SyncLogEntity(
                        source = "GOOGLE_DRIVE_SYNC",
                        importedCount = imported,
                        skippedDuplicates = exactDupes + metaDupes,
                        failedCount = failed,
                        status = if (failed == 0) "SUCCESS" else "PARTIAL",
                        message = "Synced $imported new item(s) from Google Drive ($folderName), skipped ${exactDupes + metaDupes} duplicate(s).",
                    ),
                )
            }

            Result.success(
                ImportReport(
                    importedCount = imported,
                    exactDuplicatesSkipped = exactDupes,
                    metadataDuplicatesSkipped = metaDupes,
                    failedCount = failed,
                    skippedItems = skippedNames,
                    failedItems = failedNames,
                    sourceLabel = "Google Drive • $folderName",
                ),
            )
        } catch (err: Throwable) {
            val mapped = GoogleDriveClient.mapError(err)
            if (mapped is DriveApiException.TokenExpired) {
                driveAuthManager?.clearInvalidToken()
            }
            if (!silent) {
                dao.insertSyncLog(
                    SyncLogEntity(
                        source = "GOOGLE_DRIVE_SYNC",
                        importedCount = 0,
                        skippedDuplicates = 0,
                        failedCount = 0,
                        status = "ERROR",
                        message = mapped.message ?: "Unable to sync Google Drive.",
                    ),
                )
            }
            Result.failure(mapped)
        }
    }

    // ------------------------------------------------------------------
    // Multi-channel Telegram management
    // ------------------------------------------------------------------

    suspend fun addTelegramChannel(rawLink: String, labelOverride: String = ""): Result<TelegramChannelEntity> =
        withContext(Dispatchers.IO) {
            TelegramChannelParser.parse(rawLink).mapCatching { parsed ->
                val existing = dao.findTelegramChannelByUrl(parsed.canonicalUrl)
                val entity = TelegramChannelEntity(
                    id = existing?.id ?: 0L,
                    title = labelOverride.trim().ifBlank { parsed.handle },
                    channelUrl = parsed.canonicalUrl,
                    handle = parsed.handle,
                    isPrivate = parsed.isPrivate,
                    isVerified = false, // Never mark verified until live backend check passes
                    botIsAdmin = false,
                    lastError = if (parsed.isPrivate) parsed.setupGuidance else null,
                )
                val id = dao.upsertTelegramChannel(entity)
                entity.copy(id = if (id > 0L) id else entity.id)
            }
        }

    suspend fun removeTelegramChannel(channelId: Long) = withContext(Dispatchers.IO) {
        dao.deleteTelegramChannel(channelId)
    }

    // ------------------------------------------------------------------
    // Google Drive helper: find folder named "YOU MUSICIAN"
    // ------------------------------------------------------------------

    suspend fun findYouMusicianDriveFolder(): Result<DriveFolderItem?> = withContext(Dispatchers.IO) {
        try {
            val api = requireDriveApi()
            val resp = api.listFiles(
                query = "mimeType = '${GoogleDriveMediaClassifier.FOLDER_MIME_TYPE}' and name contains 'YOU MUSICIAN' and trashed = false",
                pageSize = 10,
                orderBy = "modifiedTime desc",
            )
            val match = resp.files.firstOrNull {
                it.mimeType == GoogleDriveMediaClassifier.FOLDER_MIME_TYPE && it.id.isNotBlank()
            }?.let { DriveFolderItem(id = it.id, name = it.name, modifiedTime = it.modifiedTime.orEmpty()) }
            Result.success(match)
        } catch (err: Throwable) {
            val mapped = GoogleDriveClient.mapError(err)
            if (mapped is DriveApiException.TokenExpired) {
                driveAuthManager?.clearInvalidToken()
            }
            Result.failure(mapped)
        }
    }

    // ------------------------------------------------------------------
    // YouTube Music (official YouTube Data API v3 metadata + app handoff)
    // ------------------------------------------------------------------

    suspend fun verifyYouTubeApiKey(apiKey: String): Result<Int> = withContext(Dispatchers.IO) {
        val clean = apiKey.trim()
        if (clean.length < 15) {
            return@withContext Result.failure(
                YouTubeApiException.InvalidKey("Enter a valid YouTube Data API v3 key from Google Cloud Console."),
            )
        }
        try {
            val resp = youtubeApiFactory().searchMusicVideos(
                query = "acoustic music",
                maxResults = 3,
                apiKey = clean,
            )
            preferencesRepository.setYouTubeConfig(clean, "acoustic music")
            Result.success(resp.items.size)
        } catch (err: Throwable) {
            Result.failure(YouTubeMusicClient.mapError(err))
        }
    }

    suspend fun searchAndImportYouTubeMusic(query: String, apiKeyOverride: String = ""): Result<ImportReport> =
        withContext(Dispatchers.IO) {
            val prefs = preferencesRepository.getSnapshot()
            val key = apiKeyOverride.trim().ifBlank { prefs.youtubeApiKey }
            if (key.isBlank()) {
                return@withContext Result.failure(
                    YouTubeApiException.InvalidKey("Configure your YouTube Data API v3 key in Connections > YouTube Music."),
                )
            }
            try {
                val resp = youtubeApiFactory().searchMusicVideos(query = query.trim().ifBlank { "music" }, apiKey = key)
                var imported = 0
                var skipped = 0
                val skippedItems = mutableListOf<String>()
                for (item in resp.items) {
                    val entity = YouTubeMusicClient.toTrackEntity(item) ?: continue
                    when (insertTrackWithDuplicateCheck(entity, skipDuplicates = true)) {
                        is DuplicateCheckResult.Unique -> imported++
                        else -> {
                            skipped++
                            skippedItems.add(entity.title)
                        }
                    }
                }
                preferencesRepository.setYouTubeLastSyncedAt(Instant.now().toString())
                dao.insertSyncLog(
                    SyncLogEntity(
                        source = "YOUTUBE_SYNC",
                        importedCount = imported,
                        skippedDuplicates = skipped,
                        failedCount = 0,
                        status = "SUCCESS",
                        message = "Added $imported YouTube Music metadata item(s), skipped $skipped duplicate(s).",
                    ),
                )
                Result.success(
                    ImportReport(
                        importedCount = imported,
                        exactDuplicatesSkipped = skipped,
                        skippedItems = skippedItems,
                        sourceLabel = "YouTube Music (Data API v3)",
                    ),
                )
            } catch (err: Throwable) {
                Result.failure(YouTubeMusicClient.mapError(err))
            }
        }

    // ------------------------------------------------------------------
    // Apple Music (official MusicKit REST v1 + app handoff)
    // ------------------------------------------------------------------

    suspend fun verifyAppleMusicToken(devToken: String, storefront: String): Result<String> =
        withContext(Dispatchers.IO) {
            val cleanToken = devToken.trim()
            val sf = storefront.trim().lowercase().ifBlank { "us" }
            if (cleanToken.length < 20) {
                return@withContext Result.failure(
                    AppleMusicApiException.TokenInvalid("Paste a valid MusicKit Developer Token JWT generated by your Apple Developer backend."),
                )
            }
            if (!AppleMusicClient.isValidStorefront(sf)) {
                return@withContext Result.failure(
                    AppleMusicApiException.RegionRestricted("Storefront must be a 2-letter ISO code (e.g. us, gb, bd, in)."),
                )
            }
            val holder = appleMusicTokenHolder
                ?: return@withContext Result.failure(AppleMusicApiException.TokenInvalid("Apple Music token holder unavailable."))
            holder.setDeveloperToken(cleanToken)
            try {
                val resp = appleMusicApiFactory { holder.currentDeveloperToken() }.getStorefront(sf)
                val name = resp.data.firstOrNull()?.attributes?.name?.ifBlank { sf.uppercase() } ?: sf.uppercase()
                preferencesRepository.setAppleMusicStorefront(sf)
                Result.success(name)
            } catch (err: Throwable) {
                val mapped = AppleMusicClient.mapError(err)
                if (mapped is AppleMusicApiException.TokenInvalid) holder.clear()
                Result.failure(mapped)
            }
        }

    suspend fun searchAndImportAppleMusic(term: String, storefront: String): Result<ImportReport> =
        withContext(Dispatchers.IO) {
            val holder = appleMusicTokenHolder
                ?: return@withContext Result.failure(AppleMusicApiException.TokenInvalid("Apple Music token holder unavailable."))
            if (!holder.hasToken()) {
                return@withContext Result.failure(
                    AppleMusicApiException.TokenInvalid("Connect Apple Music with a Developer Token first."),
                )
            }
            val sf = storefront.trim().lowercase().ifBlank { "us" }
            try {
                val resp = appleMusicApiFactory { holder.currentDeveloperToken() }
                    .searchCatalog(storefront = sf, term = term.trim().ifBlank { "acoustic" })
                val songs = resp.results?.songs?.data.orEmpty()
                var imported = 0
                var skipped = 0
                val skippedItems = mutableListOf<String>()
                for (song in songs) {
                    val entity = AppleMusicClient.toTrackEntity(song, sf) ?: continue
                    when (insertTrackWithDuplicateCheck(entity, skipDuplicates = true)) {
                        is DuplicateCheckResult.Unique -> imported++
                        else -> {
                            skipped++
                            skippedItems.add(entity.title)
                        }
                    }
                }
                preferencesRepository.setAppleMusicLastSyncedAt(Instant.now().toString())
                dao.insertSyncLog(
                    SyncLogEntity(
                        source = "APPLE_MUSIC_SYNC",
                        importedCount = imported,
                        skippedDuplicates = skipped,
                        failedCount = 0,
                        status = "SUCCESS",
                        message = "Added $imported Apple Music catalog item(s), skipped $skipped duplicate(s).",
                    ),
                )
                Result.success(
                    ImportReport(
                        importedCount = imported,
                        exactDuplicatesSkipped = skipped,
                        skippedItems = skippedItems,
                        sourceLabel = "Apple Music (${sf.uppercase()})",
                    ),
                )
            } catch (err: Throwable) {
                val mapped = AppleMusicClient.mapError(err)
                if (mapped is AppleMusicApiException.TokenInvalid) holder.clear()
                Result.failure(mapped)
            }
        }

    // ------------------------------------------------------------------
    // Spotify (official OAuth 2.0 PKCE + Web API v1 + app handoff)
    // ------------------------------------------------------------------

    suspend fun verifySpotifyConnection(): Result<SpotifyUserDto> = withContext(Dispatchers.IO) {
        val auth = spotifyAuthManager
            ?: return@withContext Result.failure(SpotifyApiException.TokenExpired("Spotify auth manager unavailable."))
        if (!auth.hasActiveSession()) {
            return@withContext Result.failure(SpotifyApiException.TokenExpired("Connect your Spotify account to verify."))
        }
        try {
            val me = spotifyApiFactory { auth.currentAccessToken() }.getMe()
            preferencesRepository.setSpotifyAccount(
                displayName = me.displayName?.ifBlank { me.id } ?: me.id,
                product = me.product.orEmpty().ifBlank { "unknown" },
            )
            Result.success(me)
        } catch (err: Throwable) {
            val mapped = SpotifyClient.mapError(err)
            if (mapped is SpotifyApiException.TokenExpired) auth.clearSession()
            Result.failure(mapped)
        }
    }

    suspend fun syncSpotifySavedTracks(): Result<ImportReport> = withContext(Dispatchers.IO) {
        val auth = spotifyAuthManager
            ?: return@withContext Result.failure(SpotifyApiException.TokenExpired("Spotify auth manager unavailable."))
        if (!auth.hasActiveSession()) {
            return@withContext Result.failure(SpotifyApiException.TokenExpired("Connect your Spotify account first."))
        }
        try {
            val prefs = preferencesRepository.getSnapshot()
            val isPremium = prefs.spotifyAccountProduct.equals("premium", ignoreCase = true) ||
                prefs.spotifyAccountProduct.isBlank()
            val resp = spotifyApiFactory { auth.currentAccessToken() }.getSavedTracks(limit = 50, offset = 0)
            var imported = 0
            var skipped = 0
            val skippedItems = mutableListOf<String>()
            for (item in resp.items) {
                val trackDto = item.track ?: continue
                val entity = SpotifyClient.toTrackEntity(trackDto, isPremiumUser = isPremium) ?: continue
                when (insertTrackWithDuplicateCheck(entity, skipDuplicates = true)) {
                    is DuplicateCheckResult.Unique -> imported++
                    else -> {
                        skipped++
                        skippedItems.add(entity.title)
                    }
                }
            }
            preferencesRepository.setSpotifyLastSyncedAt(Instant.now().toString())
            dao.insertSyncLog(
                SyncLogEntity(
                    source = "SPOTIFY_SYNC",
                    importedCount = imported,
                    skippedDuplicates = skipped,
                    failedCount = 0,
                    status = "SUCCESS",
                    message = "Synced $imported saved Spotify track(s), skipped $skipped duplicate(s).",
                ),
            )
            Result.success(
                ImportReport(
                    importedCount = imported,
                    exactDuplicatesSkipped = skipped,
                    skippedItems = skippedItems,
                    sourceLabel = "Spotify Library",
                ),
            )
        } catch (err: Throwable) {
            val mapped = SpotifyClient.mapError(err)
            if (mapped is SpotifyApiException.TokenExpired) auth.clearSession()
            Result.failure(mapped)
        }
    }

    suspend fun searchAndImportSpotify(query: String): Result<ImportReport> = withContext(Dispatchers.IO) {
        val auth = spotifyAuthManager
            ?: return@withContext Result.failure(SpotifyApiException.TokenExpired("Spotify auth manager unavailable."))
        if (!auth.hasActiveSession()) {
            return@withContext Result.failure(SpotifyApiException.TokenExpired("Connect your Spotify account first."))
        }
        try {
            val prefs = preferencesRepository.getSnapshot()
            val isPremium = prefs.spotifyAccountProduct.equals("premium", ignoreCase = true) ||
                prefs.spotifyAccountProduct.isBlank()
            val resp = spotifyApiFactory { auth.currentAccessToken() }
                .searchTracks(query = query.trim().ifBlank { "acoustic" })
            val items = resp.tracks?.items.orEmpty()
            var imported = 0
            var skipped = 0
            val skippedItems = mutableListOf<String>()
            for (dto in items) {
                val entity = SpotifyClient.toTrackEntity(dto, isPremiumUser = isPremium) ?: continue
                when (insertTrackWithDuplicateCheck(entity, skipDuplicates = true)) {
                    is DuplicateCheckResult.Unique -> imported++
                    else -> {
                        skipped++
                        skippedItems.add(entity.title)
                    }
                }
            }
            preferencesRepository.setSpotifyLastSyncedAt(Instant.now().toString())
            Result.success(
                ImportReport(
                    importedCount = imported,
                    exactDuplicatesSkipped = skipped,
                    skippedItems = skippedItems,
                    sourceLabel = "Spotify Search",
                ),
            )
        } catch (err: Throwable) {
            val mapped = SpotifyClient.mapError(err)
            if (mapped is SpotifyApiException.TokenExpired) auth.clearSession()
            Result.failure(mapped)
        }
    }
}
