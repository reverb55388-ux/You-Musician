package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.YouMusicianApp
import com.example.data.import.DuplicateDetector
import com.example.data.local.AppPreferences
import com.example.data.model.AudioQuality
import com.example.data.model.CategorySummary
import com.example.data.model.DuplicateGroup
import com.example.data.model.EqualizerPreset
import com.example.data.model.ImportReport
import com.example.data.model.MediaType
import com.example.data.model.MusicCategories
import com.example.data.model.PlaylistWithTracks
import com.example.data.model.PluginErrorLogEntity
import com.example.data.model.SortOption
import com.example.data.model.SyncLogEntity
import com.example.data.model.TelegramChannelEntity
import com.example.data.model.ThemeMode
import com.example.data.model.TrackEntity
import com.example.data.model.TrackSource
import com.example.network.ChannelConnectionEvaluator
import com.example.network.ChannelStatusDto
import com.example.network.SecurityValidator
import com.example.network.UrlValidationResult
import com.example.network.apple.AppleMusicApiException
import com.example.network.drive.DriveApiException
import com.example.network.drive.DriveAuthOutcome
import com.example.network.drive.DriveFolderItem
import com.example.network.drive.DriveVerificationInfo
import com.example.network.spotify.SpotifyApiException
import com.example.network.spotify.SpotifyTokenOutcome
import com.example.network.youtube.YouTubeApiException
import com.example.player.PlaybackController
import com.example.player.PlaybackUiState
import com.example.plugins.DeviceProfile
import com.example.plugins.PluginPermission
import com.example.plugins.PluginRecord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed class ConnectionStatus {
    data object NotConfigured : ConnectionStatus()
    data object Checking : ConnectionStatus()
    data class Connected(val info: ChannelStatusDto) : ConnectionStatus()
    data class NotVerified(val info: ChannelStatusDto, val reason: String) : ConnectionStatus()
    data class Error(val message: String) : ConnectionStatus()
}

sealed class GoogleDriveConnectionStatus {
    data object NotConnected : GoogleDriveConnectionStatus()
    data object Checking : GoogleDriveConnectionStatus()
    data class Connected(val info: DriveVerificationInfo) : GoogleDriveConnectionStatus()
    data class TokenExpired(val reason: String) : GoogleDriveConnectionStatus()
    data class Error(val message: String, val isConfigError: Boolean = false) : GoogleDriveConnectionStatus()
}

data class DriveBreadcrumb(
    val id: String,
    val name: String,
)

data class GoogleDriveUiState(
    val connectionStatus: GoogleDriveConnectionStatus = GoogleDriveConnectionStatus.NotConnected,
    val isSyncing: Boolean = false,
    val isLoadingFolders: Boolean = false,
    val folders: List<DriveFolderItem> = emptyList(),
    val breadcrumbs: List<DriveBreadcrumb> = listOf(DriveBreadcrumb("root", "My Drive")),
    val lastError: String? = null,
) {
    val currentFolder: DriveBreadcrumb
        get() = breadcrumbs.lastOrNull() ?: DriveBreadcrumb("root", "My Drive")
}

sealed class ExternalServiceStatus {
    data object NotConfigured : ExternalServiceStatus()
    data object Checking : ExternalServiceStatus()
    data class Connected(val label: String, val detail: String = "") : ExternalServiceStatus()
    data class SessionExpired(val reason: String) : ExternalServiceStatus()
    data class Error(val message: String) : ExternalServiceStatus()
}

data class ExternalServiceUiState(
    val status: ExternalServiceStatus = ExternalServiceStatus.NotConfigured,
    val isBusy: Boolean = false,
    val lastError: String? = null,
)

data class LibraryFilterState(
    val query: String = "",
    val selectedCategory: String = MusicCategories.ALL,
    val sortOption: SortOption = SortOption.RECENT_UPLOADED,
)

data class MainUiState(
    val tracks: List<TrackEntity> = emptyList(),
    val filteredTracks: List<TrackEntity> = emptyList(),
    val categories: List<CategorySummary> = emptyList(),
    val playlists: List<PlaylistWithTracks> = emptyList(),
    val syncLogs: List<SyncLogEntity> = emptyList(),
    val duplicateGroups: List<DuplicateGroup> = emptyList(),
    val preferences: AppPreferences = AppPreferences(),
    val playback: PlaybackUiState = PlaybackUiState(),
    val filter: LibraryFilterState = LibraryFilterState(),
    val isImporting: Boolean = false,
    val isSyncing: Boolean = false,
    val connectionStatus: ConnectionStatus = ConnectionStatus.NotConfigured,
    val lastImportReport: ImportReport? = null,
    val snackbarMessage: String? = null,
    val isNowPlayingOpen: Boolean = false,
) {
    val currentTrack: TrackEntity?
        get() = playback.currentTrackId?.let { id -> tracks.firstOrNull { it.id == id } }

    val favoriteTracks: List<TrackEntity>
        get() = tracks.filter { it.isFavorite }

    val audioItems: List<TrackEntity>
        get() = tracks.filter { it.resolvedMediaType == MediaType.AUDIO }

    val allMusicItems: List<TrackEntity>
        get() = tracks.filter { it.resolvedMediaType.isAudioPlayable }

    val telegramItems: List<TrackEntity>
        get() = tracks.filter { it.sourceType == TrackSource.TELEGRAM.name }

    val telegramMusicItems: List<TrackEntity>
        get() = tracks.filter { it.sourceType == TrackSource.TELEGRAM.name && it.resolvedMediaType.isAudioPlayable }

    val googleDriveItems: List<TrackEntity>
        get() = tracks.filter { it.sourceType == TrackSource.GOOGLE_DRIVE.name }

    val googleDriveMusicItems: List<TrackEntity>
        get() = tracks.filter { it.sourceType == TrackSource.GOOGLE_DRIVE.name && it.resolvedMediaType.isAudioPlayable }

    val youtubeMusicItems: List<TrackEntity>
        get() = tracks.filter { it.sourceType == TrackSource.YOUTUBE_MUSIC.name }

    val appleMusicItems: List<TrackEntity>
        get() = tracks.filter { it.sourceType == TrackSource.APPLE_MUSIC.name }

    val spotifyItems: List<TrackEntity>
        get() = tracks.filter { it.sourceType == TrackSource.SPOTIFY.name }

    val downloadsItems: List<TrackEntity>
        get() = tracks.filter { it.sourceType == TrackSource.LOCAL.name }

    val musicVideoItems: List<TrackEntity>
        get() = tracks.filter { it.resolvedMediaType == MediaType.MUSIC_VIDEO }

    val videoItems: List<TrackEntity>
        get() = tracks.filter { it.resolvedMediaType == MediaType.VIDEO }

    val allVideoItems: List<TrackEntity>
        get() = tracks.filter { it.resolvedMediaType.isVideoPlayable }

    val voiceItems: List<TrackEntity>
        get() = tracks.filter { it.resolvedMediaType == MediaType.VOICE }

    val imageItems: List<TrackEntity>
        get() = tracks.filter { it.resolvedMediaType == MediaType.IMAGE }

    val otherItems: List<TrackEntity>
        get() = tracks.filter { it.resolvedMediaType == MediaType.OTHER }

    val recentlyPlayedItems: List<TrackEntity>
        get() = tracks.filter { (it.lastPlayedAt ?: 0L) > 0L }.sortedByDescending { it.lastPlayedAt ?: 0L }

    val queueTracks: List<TrackEntity>
        get() = playback.queueTrackIds.mapNotNull { id -> tracks.firstOrNull { it.id == id } }
}

class YouMusicianViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as YouMusicianApp
    private val repository = app.container.musicRepository
    private val preferencesRepository = app.container.preferencesRepository
    private val pluginManager = app.container.pluginManager
    private val driveAuthManager = app.container.driveAuthManager
    private val appleMusicTokenHolder = app.container.appleMusicTokenHolder
    private val spotifyAuthManager = app.container.spotifyAuthManager

    val deviceProfile: DeviceProfile = app.container.deviceProfile

    private val _driveUiState = MutableStateFlow(GoogleDriveUiState())
    val driveUiState: StateFlow<GoogleDriveUiState> = _driveUiState.asStateFlow()

    private val _youtubeUiState = MutableStateFlow(ExternalServiceUiState())
    val youtubeUiState: StateFlow<ExternalServiceUiState> = _youtubeUiState.asStateFlow()

    private val _appleMusicUiState = MutableStateFlow(ExternalServiceUiState())
    val appleMusicUiState: StateFlow<ExternalServiceUiState> = _appleMusicUiState.asStateFlow()

    private val _spotifyUiState = MutableStateFlow(ExternalServiceUiState())
    val spotifyUiState: StateFlow<ExternalServiceUiState> = _spotifyUiState.asStateFlow()

    val telegramChannels: StateFlow<List<TelegramChannelEntity>> = repository.telegramChannels.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val pluginRecords: StateFlow<List<PluginRecord>> = pluginManager.pluginRecords.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val pluginErrorLogs: StateFlow<List<PluginErrorLogEntity>> = pluginManager.errorLogs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val playbackController = PlaybackController(
        context = application,
        onTrackStarted = { trackId ->
            viewModelScope.launch { repository.recordPlay(trackId) }
        },
        onPositionSnapshot = { trackId, posMs ->
            viewModelScope.launch { preferencesRepository.saveLastPlayback(trackId, posMs) }
        },
    )

    private val _filter = MutableStateFlow(LibraryFilterState())
    private val _isImporting = MutableStateFlow(false)
    private val _isSyncing = MutableStateFlow(false)
    private val _connectionStatus = MutableStateFlow<ConnectionStatus>(ConnectionStatus.NotConfigured)
    private val _lastImportReport = MutableStateFlow<ImportReport?>(null)
    private val _snackbarMessage = MutableStateFlow<String?>(null)
    private val _isNowPlayingOpen = MutableStateFlow(false)
    private var lastAutoSyncAtMs: Long = 0L

    private val baseDataFlow = combine(
        repository.allTracks,
        repository.playlistsWithTracks,
        repository.syncLogs,
        preferencesRepository.preferencesFlow,
        playbackController.state,
    ) { tracks, playlists, logs, prefs, playback ->
        BaseData(tracks, playlists, logs, prefs, playback)
    }

    private val transientFlow = combine(
        _filter,
        _isImporting,
        _isSyncing,
        _connectionStatus,
        combine(_lastImportReport, _snackbarMessage, _isNowPlayingOpen) { report, msg, open ->
            Triple(report, msg, open)
        },
    ) { filter, importing, syncing, conn, (report, msg, open) ->
        TransientState(filter, importing, syncing, conn, report, msg, open)
    }

    val uiState: StateFlow<MainUiState> = combine(baseDataFlow, transientFlow) { base, trans ->
        val filtered = applyFilterAndSort(base.tracks, trans.filter)
        val categories = computeCategorySummaries(base.tracks)
        val duplicates = DuplicateDetector.findDuplicateGroups(base.tracks)
        MainUiState(
            tracks = base.tracks,
            filteredTracks = filtered,
            categories = categories,
            playlists = base.playlists,
            syncLogs = base.logs,
            duplicateGroups = duplicates,
            preferences = base.prefs,
            playback = base.playback,
            filter = trans.filter,
            isImporting = trans.isImporting,
            isSyncing = trans.isSyncing,
            connectionStatus = if (base.prefs.backendBaseUrl.isBlank() && trans.conn !is ConnectionStatus.Checking) {
                ConnectionStatus.NotConfigured
            } else {
                trans.conn
            },
            lastImportReport = trans.report,
            snackbarMessage = trans.snackbarMessage,
            isNowPlayingOpen = trans.isNowPlayingOpen,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState(),
    )

    init {
        playbackController.connect()
        viewModelScope.launch {
            val prefs = preferencesRepository.getSnapshot()
            if (prefs.backendBaseUrl.isNotBlank()) {
                checkBackendConnection()
            }
        }
    }

    override fun onCleared() {
        playbackController.release()
        super.onCleared()
    }

    // Import & Telegram sync
    fun importAudioFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val resolver = app.contentResolver
        uris.forEach { uri ->
            runCatching {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        viewModelScope.launch {
            _isImporting.value = true
            val report = repository.importLocalAudioUris(uris)
            _isImporting.value = false
            _lastImportReport.value = report
        }
    }

    fun dismissImportReport() {
        _lastImportReport.value = null
    }

    fun saveBackendConfig(rawUrl: String, clientKey: String, onValidationError: (String) -> Unit) {
        if (rawUrl.isBlank()) {
            viewModelScope.launch {
                preferencesRepository.setBackendConfig("", "")
                _connectionStatus.value = ConnectionStatus.NotConfigured
                _snackbarMessage.value = "Backend disconnected."
            }
            return
        }
        when (val result = SecurityValidator.validateBackendBaseUrl(rawUrl)) {
            is UrlValidationResult.Invalid -> onValidationError(result.reason)
            is UrlValidationResult.Valid -> {
                viewModelScope.launch {
                    preferencesRepository.setBackendConfig(result.normalizedUrl, clientKey)
                    _snackbarMessage.value = "Secure backend URL saved."
                    checkBackendConnection()
                }
            }
        }
    }

    fun checkBackendConnection(forceVerify: Boolean = false) {
        viewModelScope.launch {
            _connectionStatus.value = ConnectionStatus.Checking
            repository.checkBackendStatus(forceVerify = forceVerify)
                .onSuccess { status ->
                    _connectionStatus.value = when (val eval = ChannelConnectionEvaluator.evaluate(status)) {
                        is ChannelConnectionEvaluator.Evaluation.Verified -> ConnectionStatus.Connected(eval.status)
                        is ChannelConnectionEvaluator.Evaluation.Unverified -> ConnectionStatus.NotVerified(eval.status, eval.reason)
                    }
                }
                .onFailure { err ->
                    _connectionStatus.value = ConnectionStatus.Error(
                        err.message ?: "Unable to connect to backend.",
                    )
                }
        }
    }

    fun verifyChannelConnection() = checkBackendConnection(forceVerify = true)

    fun importExistingChannelJson(rawJson: String, onDone: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            _isSyncing.value = true
            repository.submitBatchImport(rawJson)
                .onSuccess { res ->
                    val summary = "Imported ${res.indexedCount} item(s), skipped ${res.duplicateCount} duplicate(s), ${res.failedCount} failed."
                    _snackbarMessage.value = summary
                    onDone(true, summary)
                    // Pull imported catalog entries into Room immediately
                    repository.syncFromTelegramBackend(silent = true)
                    checkBackendConnection(forceVerify = true)
                }
                .onFailure { err ->
                    val msg = err.message ?: "Initial import failed."
                    _snackbarMessage.value = msg
                    onDone(false, msg)
                }
            _isSyncing.value = false
        }
    }

    fun autoRefreshOnResume() {
        val now = System.currentTimeMillis()
        if (now - lastAutoSyncAtMs < 60_000L || _isSyncing.value) return
        viewModelScope.launch {
            val prefs = preferencesRepository.getSnapshot()
            if (prefs.backendBaseUrl.isBlank()) return@launch
            lastAutoSyncAtMs = now
            _isSyncing.value = true
            repository.syncFromTelegramBackend(silent = true)
                .onSuccess { report ->
                    if (report.importedCount > 0) {
                        _snackbarMessage.value = "Auto-synced ${report.importedCount} new song(s) from Telegram."
                    }
                    checkBackendConnection()
                }
            _isSyncing.value = false
        }
    }

    fun syncTelegramChannel() {
        viewModelScope.launch {
            _isSyncing.value = true
            lastAutoSyncAtMs = System.currentTimeMillis()
            repository.syncFromTelegramBackend(retryFailed = false, silent = false)
                .onSuccess { report ->
                    _lastImportReport.value = report
                    checkBackendConnection()
                }
                .onFailure { err ->
                    _connectionStatus.value = ConnectionStatus.Error(
                        err.message ?: "Sync failed.",
                    )
                    _snackbarMessage.value = err.message ?: "Telegram sync failed."
                }
            _isSyncing.value = false
        }
    }

    fun retryTelegramSync() {
        viewModelScope.launch {
            _isSyncing.value = true
            lastAutoSyncAtMs = System.currentTimeMillis()
            repository.syncFromTelegramBackend(retryFailed = true, silent = false)
                .onSuccess { report ->
                    _lastImportReport.value = report
                    checkBackendConnection()
                }
                .onFailure { err ->
                    _connectionStatus.value = ConnectionStatus.Error(
                        err.message ?: "Retry failed.",
                    )
                    _snackbarMessage.value = err.message ?: "Retry failed."
                }
            _isSyncing.value = false
        }
    }

    // Playback actions
    fun playTrack(track: TrackEntity, queue: List<TrackEntity> = uiState.value.filteredTracks.ifEmpty { uiState.value.tracks }) {
        val audioQueue = queue.filter { it.resolvedMediaType.isAudioPlayable }
        val safeQueue = if (audioQueue.any { it.id == track.id }) audioQueue else listOf(track) + audioQueue
        if (!track.downloadable) {
            _snackbarMessage.value = track.streamWarning
                ?: "Exceeds Telegram's 20 MB limit. Open the post in Telegram to play or download."
            return
        }
        playbackController.playQueue(safeQueue, track.id)
    }

    fun playAll(tracks: List<TrackEntity>, shuffle: Boolean = false) {
        val playable = tracks.filter { it.resolvedMediaType.isAudioPlayable && it.downloadable }
        if (playable.isEmpty()) {
            _snackbarMessage.value = "No streamable audio tracks in this list."
            return
        }
        val ordered = if (shuffle) playable.shuffled() else playable
        playbackController.playQueue(ordered, ordered.first().id)
        if (shuffle && !uiState.value.playback.shuffleEnabled) {
            playbackController.toggleShuffle()
        }
    }

    fun pauseAudioIfPlaying() {
        if (uiState.value.playback.isPlaying) {
            playbackController.togglePlayPause()
        }
    }

    fun saveVideoPosition(trackId: Long, positionMs: Long) {
        viewModelScope.launch {
            repository.saveLastPosition(trackId, positionMs)
        }
    }

    fun enqueueNext(track: TrackEntity) {
        playbackController.enqueueNext(track)
        _snackbarMessage.value = "Added \"${track.title}\" to play next."
    }

    fun togglePlayPause() = playbackController.togglePlayPause()
    fun skipNext() = playbackController.skipToNext()
    fun skipPrevious() = playbackController.skipToPrevious()
    fun seekTo(ms: Long) = playbackController.seekTo(ms)
    fun jumpToQueueTrack(trackId: Long) = playbackController.jumpToQueueTrack(trackId)
    fun toggleShuffle() {
        playbackController.toggleShuffle()
        viewModelScope.launch {
            preferencesRepository.setShuffleEnabled(playbackController.state.value.shuffleEnabled)
        }
    }
    fun cycleRepeatMode() = playbackController.cycleRepeatMode()
    fun clearPlaybackError() = playbackController.clearError()

    fun setNowPlayingOpen(open: Boolean) {
        _isNowPlayingOpen.value = open
    }

    // Library mutations
    fun toggleFavorite(track: TrackEntity) {
        viewModelScope.launch {
            repository.toggleFavorite(track.id, track.isFavorite)
        }
    }

    fun updateTrackCategory(trackId: Long, category: String) {
        viewModelScope.launch {
            repository.updateCategory(trackId, category)
            _snackbarMessage.value = "Moved to $category."
        }
    }

    fun editTrackMetadata(
        track: TrackEntity,
        title: String,
        artist: String,
        album: String,
        country: String,
        language: String,
        genre: String,
        mediaType: MediaType = track.resolvedMediaType,
    ) {
        viewModelScope.launch {
            val synced = repository.editTrackMetadata(
                track = track,
                title = title,
                artist = artist,
                album = album,
                country = country,
                language = language,
                genre = genre,
                mediaType = mediaType,
            )
            _snackbarMessage.value = if (synced) {
                "Metadata updated."
            } else {
                "Saved locally. Backend sync pending."
            }
        }
    }

    fun removeTrack(track: TrackEntity) {
        viewModelScope.launch {
            repository.deleteTrack(track.id)
            _snackbarMessage.value = "Removed \"${track.title}\" from library."
        }
    }

    // Playlists
    fun createPlaylist(name: String, description: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.createPlaylist(name, description)
            _snackbarMessage.value = "Playlist \"$name\" created."
        }
    }

    fun renamePlaylist(playlistId: Long, newName: String, newDescription: String) {
        val current = uiState.value.playlists.firstOrNull { it.playlist.id == playlistId }?.playlist ?: return
        viewModelScope.launch {
            repository.renamePlaylist(current, newName, newDescription)
            _snackbarMessage.value = "Playlist updated."
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            _snackbarMessage.value = "Playlist deleted. Your songs remain in Library."
        }
    }

    fun addTrackToPlaylist(playlistId: Long, trackId: Long) {
        viewModelScope.launch {
            repository.addTrackToPlaylist(playlistId, trackId)
            _snackbarMessage.value = "Added track to playlist."
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        viewModelScope.launch {
            repository.removeTrackFromPlaylist(playlistId, trackId)
            _snackbarMessage.value = "Removed track from playlist."
        }
    }

    // Search & Filters
    fun updateSearchQuery(query: String) {
        _filter.update { it.copy(query = query) }
    }

    fun selectCategory(category: String) {
        _filter.update { it.copy(selectedCategory = category) }
    }

    fun updateSortOption(option: SortOption) {
        _filter.update { it.copy(sortOption = option) }
    }

    // Preferences
    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setAudioQuality(quality: AudioQuality) {
        viewModelScope.launch { preferencesRepository.setAudioQuality(quality) }
    }

    fun setEqualizerPreset(preset: EqualizerPreset) {
        playbackController.applyEqualizerPreset(preset)
        viewModelScope.launch { preferencesRepository.setEqualizerPreset(preset) }
    }

    fun setSkipDuplicates(skip: Boolean) {
        viewModelScope.launch { preferencesRepository.setSkipDuplicatesOnImport(skip) }
    }

    // Plugin Ecosystem actions
    fun installPlugin(pluginId: String, grantedPermissions: Set<PluginPermission>) {
        viewModelScope.launch {
            val res = pluginManager.installPlugin(pluginId, grantedPermissions)
            _snackbarMessage.value = res.message
        }
    }

    fun setPluginEnabled(pluginId: String, enabled: Boolean) {
        viewModelScope.launch {
            val res = pluginManager.setPluginEnabled(pluginId, enabled)
            _snackbarMessage.value = res.message
        }
    }

    fun updatePlugin(pluginId: String) {
        viewModelScope.launch {
            val res = pluginManager.updatePlugin(pluginId)
            _snackbarMessage.value = res.message
        }
    }

    fun uninstallPlugin(pluginId: String) {
        viewModelScope.launch {
            val res = pluginManager.uninstallPlugin(pluginId)
            _snackbarMessage.value = res.message
        }
    }

    fun runPluginHealthCheck(pluginId: String) {
        viewModelScope.launch {
            val res = pluginManager.runHealthCheck(pluginId)
            _snackbarMessage.value = res.message
        }
    }

    fun installDeclarativePlugin(rawJson: String, onDone: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            val res = pluginManager.installDeclarativeExtension(rawJson, emptySet())
            _snackbarMessage.value = res.message
            onDone(res.ok, res.message)
        }
    }

    fun clearPluginLogs() {
        viewModelScope.launch { pluginManager.clearLogs() }
    }

    // Google Drive OAuth 2.0 & API v3 actions (independent from Telegram)
    fun startDriveConnect(onResolutionRequired: (android.content.IntentSender) -> Unit) {
        viewModelScope.launch {
            _driveUiState.update { it.copy(connectionStatus = GoogleDriveConnectionStatus.Checking, lastError = null) }
            val existingEmail = preferencesRepository.getSnapshot().driveAccountEmail.takeIf { it.isNotBlank() }
            when (val outcome = driveAuthManager.authorize(existingEmail)) {
                is DriveAuthOutcome.Authorized -> verifyDriveAndLoadRoot()
                is DriveAuthOutcome.ResolutionRequired -> onResolutionRequired(outcome.intentSender)
                is DriveAuthOutcome.Failed -> {
                    _driveUiState.update {
                        it.copy(
                            connectionStatus = GoogleDriveConnectionStatus.Error(outcome.message, outcome.isConfigError),
                            lastError = outcome.message,
                        )
                    }
                    _snackbarMessage.value = outcome.message
                }
            }
        }
    }

    fun handleDriveAuthIntentResult(data: android.content.Intent?) {
        when (val outcome = driveAuthManager.handleAuthorizationIntentResult(data)) {
            is DriveAuthOutcome.Authorized -> verifyDriveAndLoadRoot()
            is DriveAuthOutcome.ResolutionRequired -> Unit
            is DriveAuthOutcome.Failed -> {
                _driveUiState.update {
                    it.copy(
                        connectionStatus = GoogleDriveConnectionStatus.Error(outcome.message, outcome.isConfigError),
                        lastError = outcome.message,
                    )
                }
                _snackbarMessage.value = outcome.message
            }
        }
    }

    fun verifyDriveAndLoadRoot() {
        viewModelScope.launch {
            _driveUiState.update { it.copy(connectionStatus = GoogleDriveConnectionStatus.Checking, lastError = null) }
            repository.verifyGoogleDriveConnection()
                .onSuccess { info ->
                    _driveUiState.update {
                        it.copy(
                            connectionStatus = GoogleDriveConnectionStatus.Connected(info),
                            lastError = null,
                        )
                    }
                    _snackbarMessage.value = "Google Drive verified: ${info.email}"
                    browseDriveFolder(_driveUiState.value.currentFolder.id, _driveUiState.value.currentFolder.name, pushBreadcrumb = false)
                }
                .onFailure { err ->
                    val status = if (err is DriveApiException.TokenExpired) {
                        GoogleDriveConnectionStatus.TokenExpired(err.message ?: "Session expired. Reconnect Google Drive.")
                    } else {
                        GoogleDriveConnectionStatus.Error(err.message ?: "Google Drive verification failed.")
                    }
                    _driveUiState.update { it.copy(connectionStatus = status, lastError = err.message) }
                    _snackbarMessage.value = err.message ?: "Google Drive verification failed."
                }
        }
    }

    fun browseDriveFolder(folderId: String, folderName: String, pushBreadcrumb: Boolean = true) {
        viewModelScope.launch {
            _driveUiState.update { state ->
                val nextCrumbs = if (pushBreadcrumb) {
                    val existingIdx = state.breadcrumbs.indexOfFirst { it.id == folderId }
                    if (existingIdx >= 0) state.breadcrumbs.take(existingIdx + 1)
                    else state.breadcrumbs + DriveBreadcrumb(folderId, folderName)
                } else {
                    state.breadcrumbs
                }
                state.copy(isLoadingFolders = true, breadcrumbs = nextCrumbs, lastError = null)
            }
            repository.browseDriveFolders(folderId)
                .onSuccess { folders ->
                    _driveUiState.update { it.copy(isLoadingFolders = false, folders = folders) }
                }
                .onFailure { err ->
                    val nextConn = if (err is DriveApiException.TokenExpired) {
                        GoogleDriveConnectionStatus.TokenExpired(err.message ?: "Session expired. Please reconnect.")
                    } else {
                        _driveUiState.value.connectionStatus
                    }
                    _driveUiState.update {
                        it.copy(
                            isLoadingFolders = false,
                            connectionStatus = nextConn,
                            lastError = err.message,
                        )
                    }
                }
        }
    }

    fun syncCurrentDriveFolder(searchQuery: String = "") {
        val target = if (searchQuery.isNotBlank()) {
            DriveBreadcrumb("all", "Search: $searchQuery")
        } else {
            _driveUiState.value.currentFolder
        }
        viewModelScope.launch {
            _driveUiState.update { it.copy(isSyncing = true, lastError = null) }
            repository.syncGoogleDriveFolder(
                folderId = target.id,
                folderName = target.name,
                searchQuery = searchQuery,
            ).onSuccess { report ->
                _lastImportReport.value = report
                _driveUiState.update { it.copy(isSyncing = false) }
            }.onFailure { err ->
                val nextConn = if (err is DriveApiException.TokenExpired) {
                    GoogleDriveConnectionStatus.TokenExpired(err.message ?: "Session expired. Reconnect Google Drive.")
                } else {
                    _driveUiState.value.connectionStatus
                }
                _driveUiState.update {
                    it.copy(
                        isSyncing = false,
                        connectionStatus = nextConn,
                        lastError = err.message,
                    )
                }
                _snackbarMessage.value = err.message ?: "Google Drive sync failed."
            }
        }
    }

    fun disconnectGoogleDrive() {
        viewModelScope.launch {
            val email = preferencesRepository.getSnapshot().driveAccountEmail.takeIf { it.isNotBlank() }
            driveAuthManager.revokeAndDisconnect(email)
            preferencesRepository.clearDriveAccount()
            _driveUiState.value = GoogleDriveUiState()
            _snackbarMessage.value = "Google Drive disconnected and access revoked."
        }
    }

    fun findYouMusicianDriveFolder() {
        viewModelScope.launch {
            _driveUiState.update { it.copy(isLoadingFolders = true, lastError = null) }
            repository.findYouMusicianDriveFolder()
                .onSuccess { folder ->
                    if (folder != null) {
                        _snackbarMessage.value = "Found folder \"${folder.name}\"."
                        browseDriveFolder(folder.id, folder.name, pushBreadcrumb = true)
                    } else {
                        _driveUiState.update { it.copy(isLoadingFolders = false) }
                        _snackbarMessage.value = "No \"YOU MUSICIAN\" folder found in your Drive. Create one or browse My Drive."
                    }
                }
                .onFailure { err ->
                    val nextConn = if (err is DriveApiException.TokenExpired) {
                        GoogleDriveConnectionStatus.TokenExpired(err.message ?: "Session expired. Reconnect Google Drive.")
                    } else {
                        _driveUiState.value.connectionStatus
                    }
                    _driveUiState.update {
                        it.copy(
                            isLoadingFolders = false,
                            connectionStatus = nextConn,
                            lastError = err.message,
                        )
                    }
                    _snackbarMessage.value = err.message ?: "Unable to search Drive folders."
                }
        }
    }

    // Multi-channel Telegram management
    fun addTelegramChannel(rawLink: String, labelOverride: String = "", onResult: (Boolean, String) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            repository.addTelegramChannel(rawLink, labelOverride)
                .onSuccess { ch ->
                    val msg = if (ch.isPrivate) {
                        "Added private channel entry. Add @YouMusician_bot as Admin & configure chat ID on backend before syncing."
                    } else {
                        "Added ${ch.handle}. Verify live via your HTTPS backend proxy once @YouMusician_bot is Admin."
                    }
                    _snackbarMessage.value = msg
                    onResult(true, msg)
                }
                .onFailure { err ->
                    val msg = err.message ?: "Invalid Telegram channel link."
                    _snackbarMessage.value = msg
                    onResult(false, msg)
                }
        }
    }

    fun removeTelegramChannel(channelId: Long) {
        viewModelScope.launch {
            repository.removeTelegramChannel(channelId)
            _snackbarMessage.value = "Removed channel entry."
        }
    }

    // YouTube Music (Official YouTube Data API v3 metadata + official app handoff)
    fun verifyYouTubeKey(apiKey: String) {
        viewModelScope.launch {
            _youtubeUiState.update { it.copy(status = ExternalServiceStatus.Checking, isBusy = true, lastError = null) }
            repository.verifyYouTubeApiKey(apiKey)
                .onSuccess { count ->
                    _youtubeUiState.value = ExternalServiceUiState(
                        status = ExternalServiceStatus.Connected(
                            label = "API Key Verified",
                            detail = "YouTube Data API v3 ready ($count sample results). Playback opens official YouTube Music app.",
                        ),
                    )
                    _snackbarMessage.value = "YouTube Data API v3 verified."
                }
                .onFailure { err ->
                    val msg = err.message ?: "YouTube API verification failed."
                    _youtubeUiState.value = ExternalServiceUiState(
                        status = ExternalServiceStatus.Error(msg),
                        lastError = msg,
                    )
                    _snackbarMessage.value = msg
                }
        }
    }

    fun searchYouTubeMusic(query: String, apiKeyOverride: String = "") {
        viewModelScope.launch {
            _youtubeUiState.update { it.copy(isBusy = true, lastError = null) }
            repository.searchAndImportYouTubeMusic(query, apiKeyOverride)
                .onSuccess { report ->
                    _lastImportReport.value = report
                    _youtubeUiState.update {
                        it.copy(
                            isBusy = false,
                            status = ExternalServiceStatus.Connected(
                                label = "API Key Verified",
                                detail = "Last search added ${report.importedCount} item(s). Tap any item to open in YouTube Music.",
                            ),
                        )
                    }
                }
                .onFailure { err ->
                    val msg = err.message ?: "YouTube Music search failed."
                    val nextStatus = if (err is YouTubeApiException.InvalidKey || err is YouTubeApiException.QuotaExceeded) {
                        ExternalServiceStatus.Error(msg)
                    } else {
                        _youtubeUiState.value.status
                    }
                    _youtubeUiState.value = ExternalServiceUiState(status = nextStatus, lastError = msg)
                    _snackbarMessage.value = msg
                }
        }
    }

    fun disconnectYouTube() {
        viewModelScope.launch {
            preferencesRepository.clearYouTubeConfig()
            _youtubeUiState.value = ExternalServiceUiState()
            _snackbarMessage.value = "YouTube Data API key cleared."
        }
    }

    // Apple Music (Official REST API v1 catalog + official app handoff)
    fun verifyAppleMusic(developerToken: String, storefront: String) {
        viewModelScope.launch {
            _appleMusicUiState.update { it.copy(status = ExternalServiceStatus.Checking, isBusy = true, lastError = null) }
            repository.verifyAppleMusicToken(developerToken, storefront)
                .onSuccess { sfName ->
                    _appleMusicUiState.value = ExternalServiceUiState(
                        status = ExternalServiceStatus.Connected(
                            label = "Storefront: $sfName",
                            detail = "Developer token held in memory only. Playback opens the official Apple Music app.",
                        ),
                    )
                    _snackbarMessage.value = "Apple Music verified ($sfName)."
                }
                .onFailure { err ->
                    val msg = err.message ?: "Apple Music verification failed."
                    val nextStatus = if (err is AppleMusicApiException.TokenInvalid) {
                        ExternalServiceStatus.SessionExpired(msg)
                    } else {
                        ExternalServiceStatus.Error(msg)
                    }
                    _appleMusicUiState.value = ExternalServiceUiState(status = nextStatus, lastError = msg)
                    _snackbarMessage.value = msg
                }
        }
    }

    fun searchAppleMusic(term: String, storefront: String) {
        viewModelScope.launch {
            _appleMusicUiState.update { it.copy(isBusy = true, lastError = null) }
            repository.searchAndImportAppleMusic(term, storefront)
                .onSuccess { report ->
                    _lastImportReport.value = report
                    _appleMusicUiState.update { it.copy(isBusy = false) }
                }
                .onFailure { err ->
                    val msg = err.message ?: "Apple Music catalog search failed."
                    val nextStatus = if (err is AppleMusicApiException.TokenInvalid) {
                        ExternalServiceStatus.SessionExpired(msg)
                    } else {
                        ExternalServiceStatus.Error(msg)
                    }
                    _appleMusicUiState.value = ExternalServiceUiState(status = nextStatus, lastError = msg)
                    _snackbarMessage.value = msg
                }
        }
    }

    fun disconnectAppleMusic() {
        viewModelScope.launch {
            appleMusicTokenHolder.clear()
            preferencesRepository.clearAppleMusic()
            _appleMusicUiState.value = ExternalServiceUiState()
            _snackbarMessage.value = "Apple Music token cleared from memory."
        }
    }

    // Spotify (Official OAuth 2.0 PKCE + Web API v1 + official app handoff)
    fun startSpotifyConnect(clientId: String, onLaunchUrl: (String) -> Unit) {
        viewModelScope.launch {
            _spotifyUiState.update { it.copy(status = ExternalServiceStatus.Checking, isBusy = true, lastError = null) }
            spotifyAuthManager.startPkceFlow(clientId)
                .onSuccess { challenge ->
                    preferencesRepository.setSpotifyClientId(clientId.trim())
                    _spotifyUiState.update {
                        it.copy(
                            isBusy = false,
                            status = ExternalServiceStatus.Checking,
                            lastError = null,
                        )
                    }
                    onLaunchUrl(challenge.authorizationUrl)
                }
                .onFailure { err ->
                    val msg = err.message ?: "Invalid Spotify Client ID."
                    _spotifyUiState.value = ExternalServiceUiState(
                        status = ExternalServiceStatus.Error(msg),
                        lastError = msg,
                    )
                    _snackbarMessage.value = msg
                }
        }
    }

    fun handleSpotifyRedirect(uri: Uri) {
        viewModelScope.launch {
            _spotifyUiState.update { it.copy(status = ExternalServiceStatus.Checking, isBusy = true, lastError = null) }
            when (val outcome = spotifyAuthManager.handleRedirectUri(uri)) {
                is SpotifyTokenOutcome.Success -> verifySpotify()
                is SpotifyTokenOutcome.Failed -> {
                    _spotifyUiState.value = ExternalServiceUiState(
                        status = ExternalServiceStatus.Error(outcome.message),
                        lastError = outcome.message,
                    )
                    _snackbarMessage.value = outcome.message
                }
            }
        }
    }

    fun verifySpotify() {
        viewModelScope.launch {
            _spotifyUiState.update { it.copy(status = ExternalServiceStatus.Checking, isBusy = true, lastError = null) }
            repository.verifySpotifyConnection()
                .onSuccess { me ->
                    val name = me.displayName?.ifBlank { me.id } ?: me.id
                    val tier = me.product.orEmpty().ifBlank { "standard" }.replaceFirstChar { it.uppercase() }
                    _spotifyUiState.value = ExternalServiceUiState(
                        status = ExternalServiceStatus.Connected(
                            label = "$name ($tier)",
                            detail = "OAuth 2.0 PKCE session active in memory. Playback opens official Spotify app.",
                        ),
                    )
                    _snackbarMessage.value = "Spotify connected: $name ($tier)."
                }
                .onFailure { err ->
                    val msg = err.message ?: "Spotify verification failed."
                    val nextStatus = if (err is SpotifyApiException.TokenExpired) {
                        ExternalServiceStatus.SessionExpired(msg)
                    } else {
                        ExternalServiceStatus.Error(msg)
                    }
                    _spotifyUiState.value = ExternalServiceUiState(status = nextStatus, lastError = msg)
                    _snackbarMessage.value = msg
                }
        }
    }

    fun syncSpotifySavedTracks() {
        viewModelScope.launch {
            _spotifyUiState.update { it.copy(isBusy = true, lastError = null) }
            repository.syncSpotifySavedTracks()
                .onSuccess { report ->
                    _lastImportReport.value = report
                    _spotifyUiState.update { it.copy(isBusy = false) }
                }
                .onFailure { err ->
                    val msg = err.message ?: "Spotify library sync failed."
                    val nextStatus = if (err is SpotifyApiException.TokenExpired) {
                        ExternalServiceStatus.SessionExpired(msg)
                    } else {
                        ExternalServiceStatus.Error(msg)
                    }
                    _spotifyUiState.value = ExternalServiceUiState(status = nextStatus, lastError = msg)
                    _snackbarMessage.value = msg
                }
        }
    }

    fun searchSpotify(query: String) {
        viewModelScope.launch {
            _spotifyUiState.update { it.copy(isBusy = true, lastError = null) }
            repository.searchAndImportSpotify(query)
                .onSuccess { report ->
                    _lastImportReport.value = report
                    _spotifyUiState.update { it.copy(isBusy = false) }
                }
                .onFailure { err ->
                    val msg = err.message ?: "Spotify search failed."
                    val nextStatus = if (err is SpotifyApiException.TokenExpired) {
                        ExternalServiceStatus.SessionExpired(msg)
                    } else {
                        ExternalServiceStatus.Error(msg)
                    }
                    _spotifyUiState.value = ExternalServiceUiState(status = nextStatus, lastError = msg)
                    _snackbarMessage.value = msg
                }
        }
    }

    fun disconnectSpotify() {
        viewModelScope.launch {
            spotifyAuthManager.clearSession()
            preferencesRepository.clearSpotifyAccount()
            _spotifyUiState.value = ExternalServiceUiState()
            _snackbarMessage.value = "Spotify disconnected and session tokens cleared."
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    private fun applyFilterAndSort(tracks: List<TrackEntity>, filter: LibraryFilterState): List<TrackEntity> {
        val byCategory = when (filter.selectedCategory) {
            MusicCategories.ALL -> tracks
            MusicCategories.FAVORITES -> tracks.filter { it.isFavorite }
            else -> tracks.filter {
                it.category.equals(filter.selectedCategory, ignoreCase = true) ||
                    it.language.equals(filter.selectedCategory, ignoreCase = true) ||
                    it.genre.equals(filter.selectedCategory, ignoreCase = true) ||
                    it.country.equals(filter.selectedCategory, ignoreCase = true)
            }
        }
        val q = filter.query.trim().lowercase()
        val byQuery = if (q.isEmpty()) {
            byCategory
        } else {
            byCategory.filter {
                it.title.lowercase().contains(q) ||
                    it.artist.lowercase().contains(q) ||
                    it.album.lowercase().contains(q) ||
                    it.caption.lowercase().contains(q) ||
                    it.category.lowercase().contains(q) ||
                    it.country.lowercase().contains(q) ||
                    it.language.lowercase().contains(q) ||
                    it.genre.lowercase().contains(q) ||
                    it.mediaType.lowercase().contains(q) ||
                    it.originalFilename.lowercase().contains(q)
            }
        }
        return when (filter.sortOption) {
            SortOption.RECENT_UPLOADED -> byQuery.sortedByDescending { if (it.uploadedAt > 0L) it.uploadedAt else it.addedAt }
            SortOption.RECENTLY_PLAYED -> byQuery.sortedByDescending { it.lastPlayedAt ?: 0L }
            SortOption.TITLE -> byQuery.sortedBy { it.title.lowercase() }
            SortOption.ARTIST -> byQuery.sortedBy { it.artist.lowercase() }
            SortOption.ALBUM -> byQuery.sortedBy { it.album.lowercase() }
            SortOption.COUNTRY -> byQuery.sortedBy { it.country.lowercase() }
            SortOption.LANGUAGE -> byQuery.sortedBy { it.language.lowercase() }
            SortOption.GENRE -> byQuery.sortedBy { it.genre.lowercase() }
            SortOption.MOST_PLAYED -> byQuery.sortedByDescending { it.playCount }
            SortOption.DURATION -> byQuery.sortedByDescending { it.durationMs }
        }
    }

    private fun computeCategorySummaries(tracks: List<TrackEntity>): List<CategorySummary> {
        return tracks.groupBy { it.category }
            .map { (cat, list) -> CategorySummary(cat, list.size) }
            .sortedByDescending { it.trackCount }
    }

    private data class BaseData(
        val tracks: List<TrackEntity>,
        val playlists: List<PlaylistWithTracks>,
        val logs: List<SyncLogEntity>,
        val prefs: AppPreferences,
        val playback: PlaybackUiState,
    )

    private data class TransientState(
        val filter: LibraryFilterState,
        val isImporting: Boolean,
        val isSyncing: Boolean,
        val conn: ConnectionStatus,
        val report: ImportReport?,
        val snackbarMessage: String?,
        val isNowPlayingOpen: Boolean,
    )
}
