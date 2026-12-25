package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.QueueMusic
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.model.TrackEntity
import com.example.ui.components.AddToPlaylistDialog
import com.example.ui.components.CategoryPickerDialog
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.components.DuplicateReviewDialog
import com.example.ui.components.EditMetadataDialog
import com.example.ui.components.ImportReportDialog
import com.example.ui.components.MiniPlayerBar
import com.example.ui.components.TrackDetailsDialog
import com.example.ui.screens.ChannelScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.NowPlayingScreen
import com.example.ui.screens.PlaylistsScreen
import com.example.ui.screens.SettingsScreen

enum class AppTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    HOME(R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    LIBRARY(R.string.nav_library, Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic, "nav_library"),
    PLAYLISTS(R.string.nav_playlists, Icons.Filled.QueueMusic, Icons.Outlined.QueueMusic, "nav_playlists"),
    CHANNEL(R.string.nav_channel, Icons.Filled.CloudSync, Icons.Outlined.CloudSync, "nav_channel"),
}

@Composable
fun YouMusicianRoot(
    uiState: MainUiState,
    viewModel: YouMusicianViewModel,
) {
    val context = LocalContext.current
    var currentTab by remember { mutableStateOf(AppTab.HOME) }
    var showSettings by remember { mutableStateOf(false) }
    var showDuplicateDialog by remember { mutableStateOf(false) }
    var trackForPlaylist by remember { mutableStateOf<TrackEntity?>(null) }
    var trackForCategory by remember { mutableStateOf<TrackEntity?>(null) }
    var trackForEdit by remember { mutableStateOf<TrackEntity?>(null) }
    var trackForDetails by remember { mutableStateOf<TrackEntity?>(null) }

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

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importAudioFiles(uris)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ -> /* Background playback remains functional even if declined. */ }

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

    val launchAudioImport = {
        audioPickerLauncher.launch(arrayOf("audio/*"))
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                if (!showSettings && currentTab == AppTab.LIBRARY && !uiState.isNowPlayingOpen) {
                    FloatingActionButton(
                        onClick = launchAudioImport,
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
                if (!useRail && !uiState.isNowPlayingOpen) {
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
                if (useRail && !showSettings && !uiState.isNowPlayingOpen) {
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
                                    onImportClick = launchAudioImport,
                                    onSyncChannelClick = viewModel::syncTelegramChannel,
                                    onOpenChannelTab = { currentTab = AppTab.CHANNEL },
                                    onOpenLibraryCategory = { cat ->
                                        viewModel.selectCategory(cat)
                                        currentTab = AppTab.LIBRARY
                                    },
                                    onOpenSettings = { showSettings = true },
                                    onOpenSearch = { currentTab = AppTab.LIBRARY },
                                    onPlayTrack = viewModel::playTrack,
                                    onPlayAllShuffle = { viewModel.playAll(uiState.tracks, shuffle = true) },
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
                                    bottomContentPadding = contentPadding,
                                    onQueryChange = viewModel::updateSearchQuery,
                                    onSelectCategory = viewModel::selectCategory,
                                    onSelectSort = viewModel::updateSortOption,
                                    onImportClick = launchAudioImport,
                                    onOpenChannelTab = { currentTab = AppTab.CHANNEL },
                                    onOpenPlaylistsTab = { currentTab = AppTab.PLAYLISTS },
                                    onOpenDuplicates = { showDuplicateDialog = true },
                                    onPlayTrack = viewModel::playTrack,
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
                                    onPlayTrack = viewModel::playTrack,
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
                                    bottomContentPadding = contentPadding,
                                    onSaveBackendConfig = viewModel::saveBackendConfig,
                                    onCheckStatus = viewModel::checkBackendConnection,
                                    onSyncNow = viewModel::syncTelegramChannel,
                                    onRetrySync = viewModel::retryTelegramSync,
                                )
                            }
                        }

                        if (useRail && !uiState.isNowPlayingOpen) {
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
            visible = uiState.isNowPlayingOpen && uiState.currentTrack != null,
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
            onSave = { title, artist, album, country, language, genre ->
                viewModel.editTrackMetadata(
                    track = track,
                    title = title,
                    artist = artist,
                    album = album,
                    country = country,
                    language = language,
                    genre = genre,
                )
            },
            onDismiss = { trackForEdit = null },
        )
    }

    trackForDetails?.let { track ->
        TrackDetailsDialog(track = track, onDismiss = { trackForDetails = null })
    }
}
