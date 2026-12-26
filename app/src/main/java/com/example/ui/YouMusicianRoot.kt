package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.TrackEntity
import com.example.player.PlaybackDispatchResult
import com.example.player.PlaybackRouter
import kotlinx.coroutines.launch
import com.example.ui.components.AddToPlaylistDialog
import com.example.ui.components.CategoryPickerDialog
import com.example.ui.components.DuplicateReviewDialog
import com.example.ui.components.EditMetadataDialog
import com.example.ui.components.ImportReportDialog
import com.example.ui.components.MiniPlayerBar
import com.example.ui.components.TrackDetailsDialog
import com.example.ui.screens.ChannelScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImageViewerDialog
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.LibrarySubTab
import com.example.ui.screens.NowPlayingScreen
import com.example.ui.screens.PlaylistsScreen
import com.example.ui.screens.PluginCenterScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SourceTab
import com.example.ui.screens.VideoPlayerScreen

enum class AppTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    HOME(R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    LIBRARY(R.string.nav_library, Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic, "nav_library"),
    PLAYLISTS(R.string.nav_playlists, Icons.AutoMirrored.Filled.QueueMusic, Icons.AutoMirrored.Outlined.QueueMusic, "nav_playlists"),
    CHANNEL(R.string.nav_channel, Icons.Filled.CloudSync, Icons.Outlined.CloudSync, "nav_channel"),
    PLUGINS(R.string.nav_plugins, Icons.Filled.Extension, Icons.Outlined.Extension, "nav_plugins"),
}

@Composable
fun YouMusicianRoot(
    uiState: MainUiState,
    viewModel: YouMusicianViewModel,
) {
    val context = LocalContext.current
    val pluginRecords by viewModel.pluginRecords.collectAsStateWithLifecycle()
    val pluginErrorLogs by viewModel.pluginErrorLogs.collectAsStateWithLifecycle()
    val driveUiState by viewModel.driveUiState.collectAsStateWithLifecycle()
    val youtubeUiState by viewModel.youtubeUiState.collectAsStateWithLifecycle()
    val appleMusicUiState by viewModel.appleMusicUiState.collectAsStateWithLifecycle()
    val spotifyUiState by viewModel.spotifyUiState.collectAsStateWithLifecycle()
    val telegramChannels by viewModel.telegramChannels.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()
    var currentTab by remember { mutableStateOf(AppTab.HOME) }
    var selectedSourceTab by remember { mutableStateOf(SourceTab.OVERVIEW) }
    var selectedLibrarySection by remember { mutableStateOf(LibrarySubTab.ALL_MEDIA) }
    var showSettings by remember { mutableStateOf(false) }
    var showDuplicateDialog by remember { mutableStateOf(false) }
    var trackForPlaylist by remember { mutableStateOf<TrackEntity?>(null) }
    var trackForCategory by remember { mutableStateOf<TrackEntity?>(null) }
    var trackForEdit by remember { mutableStateOf<TrackEntity?>(null) }
    var trackForDetails by remember { mutableStateOf<TrackEntity?>(null) }
    var activeVideoTrack by remember { mutableStateOf<TrackEntity?>(null) }
    var activeImageTrack by remember { mutableStateOf<TrackEntity?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.autoRefreshOnResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val snackbarHostState = remember { SnackbarHostState() }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importAudioFiles(uris)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ -> /* Background playback remains functional even if declined. */ }

    val driveAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        viewModel.handleDriveAuthIntentResult(result.data)
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    val launchMediaImport = {
        mediaPickerLauncher.launch(arrayOf("audio/*", "video/*", "image/*"))
    }

    val openMediaItem: (TrackEntity, List<TrackEntity>) -> Unit = { track, contextList ->
        when (val dispatch = PlaybackRouter.route(track, contextList)) {
            is PlaybackDispatchResult.PlayAudioInExoPlayer -> viewModel.playTrack(dispatch.track, dispatch.queue)
            is PlaybackDispatchResult.PlayVideoInExoPlayer -> {
                viewModel.pauseAudioIfPlaying()
                activeVideoTrack = dispatch.track
            }
            is PlaybackDispatchResult.OpenImageViewer -> activeImageTrack = dispatch.track
            is PlaybackDispatchResult.ShowDetails -> trackForDetails = dispatch.track
            is PlaybackDispatchResult.OpenedOfficialApp -> {
                val opened = PlaybackRouter.launchOfficialUrl(context, dispatch.url)
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(
                        if (opened) "Opening in official ${dispatch.sourceLabel} app…"
                        else "Unable to launch official ${dispatch.sourceLabel} link.",
                    )
                }
            }
            is PlaybackDispatchResult.Error -> {
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(dispatch.message)
                }
            }
        }
    }

    val isFullScreenOverlayOpen = uiState.isNowPlayingOpen || activeVideoTrack != null || activeImageTrack != null

    // Keep favorite state inside active image/video overlays synced with Room updates
    val liveVideoTrack = activeVideoTrack?.let { selected ->
        uiState.tracks.firstOrNull { it.id == selected.id } ?: selected
    }
    val liveImageTrack = activeImageTrack?.let { selected ->
        uiState.tracks.firstOrNull { it.id == selected.id } ?: selected
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                if (!showSettings && currentTab == AppTab.LIBRARY && !isFullScreenOverlayOpen) {
                    FloatingActionButton(
                        onClick = launchMediaImport,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .padding(bottom = if (uiState.currentTrack != null) 72.dp else 0.dp)
                            .testTag("fab_import_music"),
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = stringResource(R.string.action_import_music))
                    }
                }
            },
            bottomBar = {
                if (!useRail && !isFullScreenOverlayOpen) {
                    Column {
                        uiState.currentTrack?.let { current ->
                            Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                                MiniPlayerBar(
                                    track = current,
                                    isPlaying = uiState.playback.isPlaying,
                                    isBuffering = uiState.playback.isBuffering,
                                    positionMs = uiState.playback.positionMs,
                                    durationMs = if (uiState.playback.durationMs > 0L) uiState.playback.durationMs else current.durationMs,
                                    onExpand = { viewModel.setNowPlayingOpen(true) },
                                    onTogglePlayPause = { viewModel.togglePlayPause() },
                                    onSkipNext = { viewModel.skipNext() },
                                    onToggleFavorite = { viewModel.toggleFavorite(current) },
                                )
                            }
                        }
                        if (!showSettings) {
                            NavigationBar(
                                windowInsets = WindowInsets.navigationBars,
                                containerColor = MaterialTheme.colorScheme.surface,
                            ) {
                                AppTab.entries.forEach { tab ->
                                    val selected = currentTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentTab = tab },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes),
                                            )
                                        },
                                        label = { Text(stringResource(tab.labelRes)) },
                                        modifier = Modifier.testTag(tab.testTag),
                                    )
                                }
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding())) {
                if (useRail && !showSettings && !isFullScreenOverlayOpen) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }

                Box(
                    contentAlignment = Alignment.TopCenter,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    val contentPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding())
                    Box(modifier = Modifier.widthIn(max = 860.dp).fillMaxSize()) {
                        if (showSettings) {
                            SettingsScreen(
                                uiState = uiState,
                                bottomContentPadding = contentPadding,
                                onBack = { showSettings = false },
                                onSelectTheme = viewModel::setThemeMode,
                                onSelectEqPreset = viewModel::setEqualizerPreset,
                                onToggleSkipDuplicates = viewModel::setSkipDuplicates,
                                onOpenChannelTab = {
                                    showSettings = false
                                    currentTab = AppTab.CHANNEL
                                },
                            )
                        } else {
                            when (currentTab) {
                                AppTab.HOME -> HomeScreen(
                                    uiState = uiState,
                                    bottomContentPadding = contentPadding,
                                    onImportClick = launchMediaImport,
                                    onSyncChannelClick = viewModel::syncTelegramChannel,
                                    onOpenChannelTab = {
                                        selectedSourceTab = SourceTab.TELEGRAM
                                        currentTab = AppTab.CHANNEL
                                    },
                                    onOpenDriveTab = {
                                        selectedSourceTab = SourceTab.GOOGLE_DRIVE
                                        currentTab = AppTab.CHANNEL
                                    },
                                    onOpenLibrarySection = { section ->
                                        selectedLibrarySection = section
                                        currentTab = AppTab.LIBRARY
                                    },
                                    onOpenSettings = { showSettings = true },
                                    onOpenSearch = {
                                        selectedLibrarySection = LibrarySubTab.ALL_MEDIA
                                        currentTab = AppTab.LIBRARY
                                    },
                                    onOpenMedia = openMediaItem,
                                    onPlayAllShuffle = { viewModel.playAll(uiState.allMusicItems, shuffle = true) },
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onEnqueueNext = viewModel::enqueueNext,
                                    onAddToPlaylist = { trackForPlaylist = it },
                                    onChangeCategory = { trackForCategory = it },
                                    onEditMetadata = { trackForEdit = it },
                                    onShowDetails = { trackForDetails = it },
                                    onDeleteTrack = viewModel::removeTrack,
                                )

                                AppTab.LIBRARY -> LibraryScreen(
                                    uiState = uiState,
                                    selectedSection = selectedLibrarySection,
                                    onSelectSection = { selectedLibrarySection = it },
                                    bottomContentPadding = contentPadding,
                                    onQueryChange = viewModel::updateSearchQuery,
                                    onSelectCategory = viewModel::selectCategory,
                                    onSelectSort = viewModel::updateSortOption,
                                    onImportClick = launchMediaImport,
                                    onOpenChannelTab = { currentTab = AppTab.CHANNEL },
                                    onOpenPlaylistsTab = { currentTab = AppTab.PLAYLISTS },
                                    onOpenDuplicates = { showDuplicateDialog = true },
                                    onOpenMedia = openMediaItem,
                                    onPlayAll = viewModel::playAll,
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onEnqueueNext = viewModel::enqueueNext,
                                    onAddToPlaylist = { trackForPlaylist = it },
                                    onChangeCategory = { trackForCategory = it },
                                    onEditMetadata = { trackForEdit = it },
                                    onShowDetails = { trackForDetails = it },
                                    onDeleteTrack = viewModel::removeTrack,
                                )

                                AppTab.PLAYLISTS -> PlaylistsScreen(
                                    uiState = uiState,
                                    bottomContentPadding = contentPadding,
                                    onCreatePlaylist = viewModel::createPlaylist,
                                    onRenamePlaylist = viewModel::renamePlaylist,
                                    onDeletePlaylist = viewModel::deletePlaylist,
                                    onAddTrackToPlaylist = viewModel::addTrackToPlaylist,
                                    onRemoveTrackFromPlaylist = viewModel::removeTrackFromPlaylist,
                                    onPlayTrack = openMediaItem,
                                    onPlayAll = viewModel::playAll,
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onEnqueueNext = viewModel::enqueueNext,
                                    onAddToPlaylistDialog = { trackForPlaylist = it },
                                    onChangeCategory = { trackForCategory = it },
                                    onEditMetadata = { trackForEdit = it },
                                    onShowDetails = { trackForDetails = it },
                                    onDeleteTrackFromLibrary = viewModel::removeTrack,
                                )

                                AppTab.CHANNEL -> ChannelScreen(
                                    uiState = uiState,
                                    driveState = driveUiState,
                                    youtubeState = youtubeUiState,
                                    appleMusicState = appleMusicUiState,
                                    spotifyState = spotifyUiState,
                                    telegramChannels = telegramChannels,
                                    selectedSourceTab = selectedSourceTab,
                                    onSelectSourceTab = { selectedSourceTab = it },
                                    bottomContentPadding = contentPadding,
                                    onSaveBackendConfig = viewModel::saveBackendConfig,
                                    onCheckStatus = { viewModel.checkBackendConnection(forceVerify = false) },
                                    onVerifyConnection = viewModel::verifyChannelConnection,
                                    onBatchImportJson = viewModel::importExistingChannelJson,
                                    onSyncNow = viewModel::syncTelegramChannel,
                                    onRetrySync = viewModel::retryTelegramSync,
                                    onAddTelegramChannel = viewModel::addTelegramChannel,
                                    onRemoveTelegramChannel = viewModel::removeTelegramChannel,
                                    onDriveConnect = {
                                        viewModel.startDriveConnect { intentSender ->
                                            driveAuthLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                                        }
                                    },
                                    onDriveVerify = viewModel::verifyDriveAndLoadRoot,
                                    onDriveBrowseFolder = { folderId, folderName ->
                                        viewModel.browseDriveFolder(folderId, folderName)
                                    },
                                    onDriveFindYouMusicianFolder = viewModel::findYouMusicianDriveFolder,
                                    onDriveSyncCurrentFolder = { viewModel.syncCurrentDriveFolder() },
                                    onDriveSearchImport = { query -> viewModel.syncCurrentDriveFolder(query) },
                                    onDriveDisconnect = viewModel::disconnectGoogleDrive,
                                    onYouTubeVerify = viewModel::verifyYouTubeKey,
                                    onYouTubeSearchImport = viewModel::searchYouTubeMusic,
                                    onYouTubeDisconnect = viewModel::disconnectYouTube,
                                    onAppleMusicVerify = viewModel::verifyAppleMusic,
                                    onAppleMusicSearchImport = viewModel::searchAppleMusic,
                                    onAppleMusicDisconnect = viewModel::disconnectAppleMusic,
                                    onSpotifyConnect = { clientId ->
                                        viewModel.startSpotifyConnect(clientId) { authUrl ->
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(authUrl)))
                                            }
                                        }
                                    },
                                    onSpotifySyncSaved = viewModel::syncSpotifySavedTracks,
                                    onSpotifySearchImport = viewModel::searchSpotify,
                                    onSpotifyDisconnect = viewModel::disconnectSpotify,
                                )

                                AppTab.PLUGINS -> PluginCenterScreen(
                                    plugins = pluginRecords,
                                    errorLogs = pluginErrorLogs,
                                    deviceProfile = viewModel.deviceProfile,
                                    telegramStatusLabel = when (val cs = uiState.connectionStatus) {
                                        is ConnectionStatus.Connected -> "Live: Connected (${cs.info.trackCount} items)"
                                        is ConnectionStatus.NotVerified -> "Live: Not Verified"
                                        is ConnectionStatus.Error -> "Live: Connection Issue"
                                        ConnectionStatus.Checking -> "Live: Verifying…"
                                        ConnectionStatus.NotConfigured -> "Live: Not Configured"
                                    },
                                    telegramConnected = uiState.connectionStatus is ConnectionStatus.Connected,
                                    driveStatusLabel = when (val ds = driveUiState.connectionStatus) {
                                        is GoogleDriveConnectionStatus.Connected -> "Live: Connected (${ds.info.email})"
                                        is GoogleDriveConnectionStatus.TokenExpired -> "Live: Session Expired"
                                        is GoogleDriveConnectionStatus.Error -> if (ds.isConfigError) "Live: OAuth Setup Needed" else "Live: Error"
                                        GoogleDriveConnectionStatus.Checking -> "Live: Verifying…"
                                        GoogleDriveConnectionStatus.NotConnected -> "Live: Not Connected"
                                    },
                                    driveConnected = driveUiState.connectionStatus is GoogleDriveConnectionStatus.Connected,
                                    sourceStatuses = mapOf(
                                        "source.youtube_music" to formatExternalPluginStatus(youtubeUiState),
                                        "source.apple_music" to formatExternalPluginStatus(appleMusicUiState),
                                        "source.spotify" to formatExternalPluginStatus(spotifyUiState),
                                    ),
                                    bottomContentPadding = contentPadding,
                                    onInstallPlugin = viewModel::installPlugin,
                                    onToggleEnabled = viewModel::setPluginEnabled,
                                    onUpdatePlugin = viewModel::updatePlugin,
                                    onUninstallPlugin = viewModel::uninstallPlugin,
                                    onHealthCheck = viewModel::runPluginHealthCheck,
                                    onConfigurePlugin = { pluginId ->
                                        when (pluginId) {
                                            "source.telegram_library" -> {
                                                selectedSourceTab = SourceTab.TELEGRAM
                                                currentTab = AppTab.CHANNEL
                                            }
                                            "source.google_drive" -> {
                                                selectedSourceTab = SourceTab.GOOGLE_DRIVE
                                                currentTab = AppTab.CHANNEL
                                            }
                                            "source.youtube_music" -> {
                                                selectedSourceTab = SourceTab.YOUTUBE_MUSIC
                                                currentTab = AppTab.CHANNEL
                                            }
                                            "source.apple_music" -> {
                                                selectedSourceTab = SourceTab.APPLE_MUSIC
                                                currentTab = AppTab.CHANNEL
                                            }
                                            "source.spotify" -> {
                                                selectedSourceTab = SourceTab.SPOTIFY
                                                currentTab = AppTab.CHANNEL
                                            }
                                        }
                                    },
                                    onInstallDeclarativeJson = viewModel::installDeclarativePlugin,
                                    onClearLogs = viewModel::clearPluginLogs,
                                )
                            }
                        }

                        if (useRail && !isFullScreenOverlayOpen) {
                            uiState.currentTrack?.let { current ->
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(16.dp),
                                ) {
                                    MiniPlayerBar(
                                        track = current,
                                        isPlaying = uiState.playback.isPlaying,
                                        isBuffering = uiState.playback.isBuffering,
                                        positionMs = uiState.playback.positionMs,
                                        durationMs = if (uiState.playback.durationMs > 0L) uiState.playback.durationMs else current.durationMs,
                                        onExpand = { viewModel.setNowPlayingOpen(true) },
                                        onTogglePlayPause = { viewModel.togglePlayPause() },
                                        onSkipNext = { viewModel.skipNext() },
                                        onToggleFavorite = { viewModel.toggleFavorite(current) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = uiState.isNowPlayingOpen && uiState.currentTrack != null && activeVideoTrack == null && activeImageTrack == null,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
        ) {
            NowPlayingScreen(
                uiState = uiState,
                onDismiss = { viewModel.setNowPlayingOpen(false) },
                onTogglePlayPause = { viewModel.togglePlayPause() },
                onSkipNext = { viewModel.skipNext() },
                onSkipPrevious = { viewModel.skipPrevious() },
                onSeekTo = { viewModel.seekTo(it) },
                onToggleShuffle = { viewModel.toggleShuffle() },
                onCycleRepeat = { viewModel.cycleRepeatMode() },
                onToggleFavorite = viewModel::toggleFavorite,
                onAddToPlaylist = { trackForPlaylist = it },
                onJumpToQueueTrack = viewModel::jumpToQueueTrack,
                onSelectEqPreset = viewModel::setEqualizerPreset,
            )
        }

        AnimatedVisibility(
            visible = liveVideoTrack != null,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
        ) {
            liveVideoTrack?.let { video ->
                VideoPlayerScreen(
                    track = video,
                    fallbackTelegramUrl = uiState.preferences.telegramChannelInviteUrl,
                    onSavePosition = viewModel::saveVideoPosition,
                    onToggleFavorite = { viewModel.toggleFavorite(video) },
                    onDismiss = { activeVideoTrack = null },
                )
            }
        }

        AnimatedVisibility(
            visible = liveImageTrack != null,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
        ) {
            liveImageTrack?.let { image ->
                ImageViewerDialog(
                    track = image,
                    fallbackTelegramUrl = uiState.preferences.telegramChannelInviteUrl,
                    onToggleFavorite = { viewModel.toggleFavorite(image) },
                    onDismiss = { activeImageTrack = null },
                )
            }
        }
    }

    uiState.lastImportReport?.let { report ->
        ImportReportDialog(report = report, onDismiss = viewModel::dismissImportReport)
    }

    if (showDuplicateDialog) {
        DuplicateReviewDialog(
            groups = uiState.duplicateGroups,
            onDeleteTrack = viewModel::removeTrack,
            onDismiss = { showDuplicateDialog = false },
        )
    }

    trackForPlaylist?.let { track ->
        AddToPlaylistDialog(
            track = track,
            playlists = uiState.playlists,
            onAddToPlaylist = { playlistId -> viewModel.addTrackToPlaylist(playlistId, track.id) },
            onCreateNewPlaylist = { name -> viewModel.createPlaylist(name, "Created from track") },
            onDismiss = { trackForPlaylist = null },
        )
    }

    trackForCategory?.let { track ->
        CategoryPickerDialog(
            currentCategory = track.category,
            onSelect = { cat -> viewModel.updateTrackCategory(track.id, cat) },
            onDismiss = { trackForCategory = null },
        )
    }

    trackForEdit?.let { track ->
        EditMetadataDialog(
            track = track,
            onSave = { title, artist, album, country, language, genre, mediaType ->
                viewModel.editTrackMetadata(
                    track = track,
                    title = title,
                    artist = artist,
                    album = album,
                    country = country,
                    language = language,
                    genre = genre,
                    mediaType = mediaType,
                )
            },
            onDismiss = { trackForEdit = null },
        )
    }

    trackForDetails?.let { track ->
        TrackDetailsDialog(track = track, onDismiss = { trackForDetails = null })
    }
}

private fun formatExternalPluginStatus(state: ExternalServiceUiState): Pair<String, Boolean> = when (val s = state.status) {
    is ExternalServiceStatus.Connected -> "Live: Connected (${s.label})" to true
    ExternalServiceStatus.Checking -> "Live: Verifying…" to false
    is ExternalServiceStatus.SessionExpired -> "Live: Session Expired" to false
    is ExternalServiceStatus.Error -> "Live: Error" to false
    ExternalServiceStatus.NotConfigured -> "Live: Not Configured" to false
}
