package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddToDrive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.network.drive.GoogleDriveAuthManager
import com.example.network.drive.GoogleDriveClient
import com.example.ui.GoogleDriveConnectionStatus
import com.example.ui.GoogleDriveUiState
import com.example.ui.MainUiState
import com.example.ui.components.FormatUtils

/**
 * LazyListScope builder for the Google Drive Music Library source configuration,
 * OAuth 2.0 connection verification, folder browser, search, and sync panel.
 */
fun LazyListScope.googleDriveSourceItems(
    uiState: MainUiState,
    driveState: GoogleDriveUiState,
    driveSearchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onConnectClick: () -> Unit,
    onVerifyClick: () -> Unit,
    onBrowseFolder: (folderId: String, folderName: String) -> Unit,
    onFindYouMusicianFolder: () -> Unit,
    onSyncCurrentFolder: () -> Unit,
    onSearchDrive: () -> Unit,
    onDisconnectClick: () -> Unit,
) {
    val isConnected = driveState.connectionStatus is GoogleDriveConnectionStatus.Connected
    val driveAudioCount = uiState.googleDriveMusicItems.size
    val driveVideoCount = uiState.googleDriveItems.count { it.resolvedMediaType.isVideoPlayable }
    val driveImageCount = uiState.googleDriveItems.count { it.resolvedMediaType == com.example.data.model.MediaType.IMAGE }

    item {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                    ) {
                        Icon(
                            Icons.Filled.AddToDrive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Google Drive Music Library",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = uiState.preferences.driveAccountEmail.ifBlank { "Read-only OAuth 2.0 • drive.readonly" },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                DriveStatusBanner(status = driveState.connectionStatus)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    DriveMetricTile("Audio", driveAudioCount.toString(), Modifier.weight(1f))
                    DriveMetricTile("Video", driveVideoCount.toString(), Modifier.weight(1f))
                    DriveMetricTile("Images", driveImageCount.toString(), Modifier.weight(1f))
                }

                if (driveState.connectionStatus is GoogleDriveConnectionStatus.Connected) {
                    val info = driveState.connectionStatus.info
                    if (info.limitBytes > 0L) {
                        Text(
                            text = "Drive usage: ${FormatUtils.formatFileSize(info.usageBytes)} / ${FormatUtils.formatFileSize(info.limitBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (uiState.preferences.driveLastSyncedAt.isNotBlank()) {
                    Text(
                        text = "Last Drive sync: ${uiState.preferences.driveLastSyncedAt}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    if (!isConnected) {
                        Button(
                            onClick = onConnectClick,
                            enabled = driveState.connectionStatus !is GoogleDriveConnectionStatus.Checking,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("drive_connect_btn"),
                        ) {
                            Icon(Icons.Filled.AddToDrive, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (driveState.connectionStatus is GoogleDriveConnectionStatus.TokenExpired) "Reconnect Drive"
                                else "Connect Google Drive",
                                maxLines = 1,
                            )
                        }
                    } else {
                        Button(
                            onClick = onSyncCurrentFolder,
                            enabled = !driveState.isSyncing,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("drive_sync_btn"),
                        ) {
                            if (driveState.isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Icon(Icons.Filled.Sync, null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Sync Folder", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onVerifyClick,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("drive_verify_btn"),
                        ) {
                            Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(18.dp))
                        }
                        OutlinedButton(
                            onClick = onDisconnectClick,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("drive_disconnect_btn"),
                        ) {
                            Icon(Icons.Filled.Logout, contentDescription = "Disconnect Drive", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    if (isConnected) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            "Browse Authorized Folders",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = onFindYouMusicianFolder,
                            enabled = !driveState.isLoadingFolders,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("drive_find_ym_folder_btn"),
                        ) {
                            Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("YOU MUSICIAN", maxLines = 1)
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(driveState.breadcrumbs, key = { it.id }) { crumb ->
                            FilterChip(
                                selected = crumb.id == driveState.currentFolder.id,
                                onClick = { onBrowseFolder(crumb.id, crumb.name) },
                                label = { Text(crumb.name, maxLines = 1) },
                            )
                        }
                    }

                    if (driveState.isLoadingFolders) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    } else if (driveState.folders.isEmpty()) {
                        Text(
                            text = "No subfolders here. Tap Sync Folder above to index supported audio, video, and image files inside \"${driveState.currentFolder.name}\".",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        driveState.folders.forEach { folder ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onBrowseFolder(folder.id, folder.name) }
                                    .testTag("drive_folder_${folder.id}"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                ) {
                                    Icon(Icons.Filled.Folder, null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = folder.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = driveSearchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("Search songs or videos across Drive…") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("drive_search_input"),
                    )
                    OutlinedButton(
                        onClick = onSearchDrive,
                        enabled = driveSearchQuery.isNotBlank() && !driveState.isSyncing,
                        modifier = Modifier.fillMaxWidth().testTag("drive_search_sync_btn"),
                    ) {
                        Text("Search & Import Matching Media")
                    }
                }
            }
        }
    }

    item {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(16.dp)) {
                Icon(Icons.Filled.VerifiedUser, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Least-Privilege Google OAuth 2.0", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "• Scope: ${GoogleDriveClient.SCOPE_DRIVE_READONLY} (read-only; cannot edit or delete your files).\n" +
                            "• Tokens remain strictly in memory — never logged, stored in plain text, or sent to non-Google hosts.\n" +
                            "• Zero cloud duplication: streams directly from Google Drive without Firebase or Supabase Storage.\n" +
                            "• Cloud project: ${GoogleDriveAuthManager.CLOUD_PROJECT_ID} • Package: com.aistudio.youmusician.kvrtxm",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun DriveStatusBanner(status: GoogleDriveConnectionStatus) {
    val (icon, title, detail, color) = when (status) {
        GoogleDriveConnectionStatus.NotConnected -> DriveBannerData(
            Icons.Filled.CloudOff,
            "Not Connected",
            "Connect your Google account to browse folders and stream your audio & videos directly.",
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
        GoogleDriveConnectionStatus.Checking -> DriveBannerData(
            Icons.Filled.Refresh,
            "Verifying Google Drive…",
            "Checking official Drive API v3 /about endpoint with your OAuth session.",
            MaterialTheme.colorScheme.primary,
        )
        is GoogleDriveConnectionStatus.Connected -> DriveBannerData(
            Icons.Filled.CheckCircle,
            "Connected & Verified • ${status.info.displayName}",
            "Authorized as ${status.info.email} (read-only access).",
            MaterialTheme.colorScheme.secondary,
        )
        is GoogleDriveConnectionStatus.TokenExpired -> DriveBannerData(
            Icons.Filled.ErrorOutline,
            "Session Expired — Reconnect",
            status.reason,
            Color(0xFFD97706),
        )
        is GoogleDriveConnectionStatus.Error -> DriveBannerData(
            Icons.Filled.ErrorOutline,
            if (status.isConfigError) "OAuth Setup Needed" else "Connection Issue",
            status.message,
            MaterialTheme.colorScheme.error,
        )
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = color.copy(alpha = 0.12f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, color = color)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DriveMetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = modifier,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private data class DriveBannerData(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val title: String,
    val detail: String,
    val color: Color,
)
