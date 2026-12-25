package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.PlaylistWithTracks
import com.example.data.model.TrackEntity
import com.example.ui.MainUiState
import com.example.ui.components.TrackRow

private const val FAVORITES_PLAYLIST_ID = -999L

@Composable
fun PlaylistsScreen(
    uiState: MainUiState,
    bottomContentPadding: PaddingValues,
    onCreatePlaylist: (String, String) -> Unit,
    onRenamePlaylist: (Long, String, String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onAddTrackToPlaylist: (Long, Long) -> Unit,
    onRemoveTrackFromPlaylist: (Long, Long) -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onPlayAll: (List<TrackEntity>, Boolean) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onEnqueueNext: (TrackEntity) -> Unit,
    onAddToPlaylistDialog: (TrackEntity) -> Unit,
    onChangeCategory: (TrackEntity) -> Unit,
    onShowDetails: (TrackEntity) -> Unit,
    onDeleteTrackFromLibrary: (TrackEntity) -> Unit,
) {
    var selectedPlaylistId by remember { mutableStateOf<Long?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val selectedPlaylist: PlaylistWithTracks? = remember(selectedPlaylistId, uiState.playlists) {
        if (selectedPlaylistId == null || selectedPlaylistId == FAVORITES_PLAYLIST_ID) null
        else uiState.playlists.firstOrNull { it.playlist.id == selectedPlaylistId }
    }

    if (selectedPlaylistId == FAVORITES_PLAYLIST_ID) {
        BackHandler { selectedPlaylistId = null }
        PlaylistDetailView(
            title = "Favorites",
            subtitle = "All tracks marked with a heart",
            tracks = uiState.favoriteTracks,
            uiState = uiState,
            isSmartFavorites = true,
            bottomContentPadding = bottomContentPadding,
            onBack = { selectedPlaylistId = null },
            onPlayTrack = onPlayTrack,
            onPlayAll = onPlayAll,
            onToggleFavorite = onToggleFavorite,
            onEnqueueNext = onEnqueueNext,
            onAddToPlaylistDialog = onAddToPlaylistDialog,
            onChangeCategory = onChangeCategory,
            onShowDetails = onShowDetails,
            onRemoveAction = { track -> onToggleFavorite(track) },
            removeLabel = "Remove from Favorites",
            onRename = null,
            onDelete = null,
            onAddExistingTrack = null,
        )
        return
    }

    if (selectedPlaylist != null) {
        BackHandler { selectedPlaylistId = null }
        PlaylistDetailView(
            title = selectedPlaylist.playlist.name,
            subtitle = selectedPlaylist.playlist.description.ifBlank { "${selectedPlaylist.tracks.size} track(s)" },
            tracks = selectedPlaylist.tracks,
            uiState = uiState,
            isSmartFavorites = false,
            bottomContentPadding = bottomContentPadding,
            onBack = { selectedPlaylistId = null },
            onPlayTrack = onPlayTrack,
            onPlayAll = onPlayAll,
            onToggleFavorite = onToggleFavorite,
            onEnqueueNext = onEnqueueNext,
            onAddToPlaylistDialog = onAddToPlaylistDialog,
            onChangeCategory = onChangeCategory,
            onShowDetails = onShowDetails,
            onRemoveAction = { track -> onRemoveTrackFromPlaylist(selectedPlaylist.playlist.id, track.id) },
            removeLabel = "Remove from playlist",
            onRename = { name, desc -> onRenamePlaylist(selectedPlaylist.playlist.id, name, desc) },
            onDelete = {
                onDeletePlaylist(selectedPlaylist.playlist.id)
                selectedPlaylistId = null
            },
            onAddExistingTrack = { trackId -> onAddTrackToPlaylist(selectedPlaylist.playlist.id, trackId) },
        )
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 88.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Playlists",
                    style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.testTag("create_playlist_btn"),
                ) {
                    Icon(Icons.Filled.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New")
                }
            }
        }

        // Smart Favorites Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { selectedPlaylistId = FAVORITES_PLAYLIST_ID }
                    .testTag("favorites_playlist_card"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(18.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f)),
                    ) {
                        Icon(
                            Icons.Filled.Favorite,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Favorites", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${uiState.favoriteTracks.size} liked track${if (uiState.favoriteTracks.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = { onPlayAll(uiState.favoriteTracks, false) },
                        enabled = uiState.favoriteTracks.isNotEmpty(),
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Play favorites")
                    }
                }
            }
        }

        if (uiState.playlists.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(28.dp),
                    ) {
                        Icon(
                            Icons.Filled.QueueMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(38.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("Create Your First Playlist", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Organize practice sets, worship flows, live sessions, and daily mixes. Deleting a playlist never deletes your songs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(uiState.playlists, key = { it.playlist.id }) { pwt ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedPlaylistId = pwt.playlist.id }
                        .testTag("playlist_card_${pwt.playlist.id}"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(16.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                        ) {
                            Icon(
                                Icons.Filled.QueueMusic,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pwt.playlist.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${pwt.tracks.size} track${if (pwt.tracks.size == 1) "" else "s"}" +
                                    if (pwt.playlist.description.isNotBlank()) " • ${pwt.playlist.description}" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { onPlayAll(pwt.tracks, false) },
                            enabled = pwt.tracks.isNotEmpty(),
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "Play playlist")
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        PlaylistEditorDialog(
            dialogTitle = "New Playlist",
            initialName = "",
            initialDescription = "",
            confirmLabel = "Create",
            onConfirm = { name, desc ->
                onCreatePlaylist(name, desc)
                showCreateDialog = false
            },
            onDismiss = { showCreateDialog = false },
        )
    }
}

@Composable
private fun PlaylistDetailView(
    title: String,
    subtitle: String,
    tracks: List<TrackEntity>,
    uiState: MainUiState,
    isSmartFavorites: Boolean,
    bottomContentPadding: PaddingValues,
    onBack: () -> Unit,
    onPlayTrack: (TrackEntity, List<TrackEntity>) -> Unit,
    onPlayAll: (List<TrackEntity>, Boolean) -> Unit,
    onToggleFavorite: (TrackEntity) -> Unit,
    onEnqueueNext: (TrackEntity) -> Unit,
    onAddToPlaylistDialog: (TrackEntity) -> Unit,
    onChangeCategory: (TrackEntity) -> Unit,
    onShowDetails: (TrackEntity) -> Unit,
    onRemoveAction: (TrackEntity) -> Unit,
    removeLabel: String,
    onRename: ((String, String) -> Unit)?,
    onDelete: (() -> Unit)?,
    onAddExistingTrack: ((Long) -> Unit)?,
) {
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showAddTracksDialog by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 88.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("playlist_back_btn")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (onRename != null) {
                    IconButton(onClick = { showEditDialog = true }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Rename playlist")
                    }
                }
                if (onDelete != null) {
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete playlist", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { onPlayAll(tracks, false) },
                    enabled = tracks.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Play All")
                }
                OutlinedButton(
                    onClick = { onPlayAll(tracks, true) },
                    enabled = tracks.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.Shuffle, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Shuffle")
                }
                if (!isSmartFavorites && onAddExistingTrack != null) {
                    OutlinedButton(onClick = { showAddTracksDialog = true }) {
                        Icon(Icons.Filled.Add, contentDescription = "Add tracks")
                    }
                }
            }
        }

        if (tracks.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Text(
                            text = if (isSmartFavorites) "No favorite tracks yet." else "This playlist is empty.",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (isSmartFavorites) {
                                "Tap the heart icon on any song to save it here."
                            } else {
                                "Tap + to add songs from your library."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(tracks, key = { it.id }) { track ->
                TrackRow(
                    track = track,
                    isCurrentTrack = uiState.playback.currentTrackId == track.id,
                    isPlaying = uiState.playback.isPlaying,
                    onClick = { onPlayTrack(track, tracks) },
                    onToggleFavorite = { onToggleFavorite(track) },
                    onPlayNext = { onEnqueueNext(track) },
                    onAddToPlaylist = { onAddToPlaylistDialog(track) },
                    onChangeCategory = { onChangeCategory(track) },
                    onShowDetails = { onShowDetails(track) },
                    onDelete = { onRemoveAction(track) },
                    deleteLabel = removeLabel,
                )
            }
        }
    }

    if (showEditDialog && onRename != null) {
        PlaylistEditorDialog(
            dialogTitle = "Edit Playlist",
            initialName = title,
            initialDescription = if (subtitle.endsWith("track(s)")) "" else subtitle,
            confirmLabel = "Save",
            onConfirm = { newName, newDesc ->
                onRename(newName, newDesc)
                showEditDialog = false
            },
            onDismiss = { showEditDialog = false },
        )
    }

    if (showDeleteConfirm && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Playlist?") },
            text = { Text("Only \"$title\" will be removed. All audio tracks remain safely in your Library.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDelete()
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }

    if (showAddTracksDialog && onAddExistingTrack != null) {
        val currentIds = tracks.map { it.id }.toSet()
        val available = uiState.tracks.filterNot { it.id in currentIds }
        AlertDialog(
            onDismissRequest = { showAddTracksDialog = false },
            title = { Text("Add Tracks") },
            text = {
                if (available.isEmpty()) {
                    Text("All tracks from your library are already in this playlist.")
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.height(300.dp),
                    ) {
                        items(available, key = { it.id }) { track ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onAddExistingTrack(track.id)
                                    },
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(12.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(track.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(track.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Icon(Icons.Filled.Add, contentDescription = "Add")
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAddTracksDialog = false }) { Text("Done") } },
        )
    }
}

@Composable
private fun PlaylistEditorDialog(
    dialogTitle: String,
    initialName: String,
    initialDescription: String,
    confirmLabel: String,
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var description by remember { mutableStateOf(initialDescription) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Playlist name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("playlist_name_input"),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name.trim(), description.trim()) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("playlist_confirm_btn"),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
