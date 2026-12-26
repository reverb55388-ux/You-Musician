package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddToDrive
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.TelegramChannelEntity
import com.example.network.VerificationCheckDto
import com.example.ui.ConnectionStatus
import com.example.ui.ExternalServiceUiState
import com.example.ui.GoogleDriveUiState
import com.example.ui.MainUiState
import com.example.ui.components.FormatUtils

enum class SourceTab(val label: String) {
    OVERVIEW("All Sources"),
    TELEGRAM("Telegram"),
    GOOGLE_DRIVE("Drive"),
    YOUTUBE_MUSIC("YouTube"),
    APPLE_MUSIC("Apple"),
    SPOTIFY("Spotify"),
}

@Composable
fun ChannelScreen(
    uiState: MainUiState,
    driveState: GoogleDriveUiState,
    youtubeState: ExternalServiceUiState,
    appleMusicState: ExternalServiceUiState,
    spotifyState: ExternalServiceUiState,
    telegramChannels: List<TelegramChannelEntity>,
    selectedSourceTab: SourceTab,
    onSelectSourceTab: (SourceTab) -> Unit,
    bottomContentPadding: PaddingValues,
    onSaveBackendConfig: (url: String, clientKey: String, onError: (String) -> Unit) -> Unit,
    onCheckStatus: () -> Unit,
    onVerifyConnection: () -> Unit,
    onBatchImportJson: (rawJson: String, onDone: (Boolean, String) -> Unit) -> Unit,
    onSyncNow: () -> Unit,
    onRetrySync: () -> Unit,
    onAddTelegramChannel: (rawLink: String, label: String, onDone: (Boolean, String) -> Unit) -> Unit,
    onRemoveTelegramChannel: (Long) -> Unit,
    onDriveConnect: () -> Unit,
    onDriveVerify: () -> Unit,
    onDriveBrowseFolder: (folderId: String, folderName: String) -> Unit,
    onDriveFindYouMusicianFolder: () -> Unit,
    onDriveSyncCurrentFolder: () -> Unit,
    onDriveSearchImport: (String) -> Unit,
    onDriveDisconnect: () -> Unit,
    onYouTubeVerify: (String) -> Unit,
    onYouTubeSearchImport: (query: String, apiKeyOverride: String) -> Unit,
    onYouTubeDisconnect: () -> Unit,
    onAppleMusicVerify: (devToken: String, storefront: String) -> Unit,
    onAppleMusicSearchImport: (term: String, storefront: String) -> Unit,
    onAppleMusicDisconnect: () -> Unit,
    onSpotifyConnect: (clientId: String) -> Unit,
    onSpotifySyncSaved: () -> Unit,
    onSpotifySearchImport: (String) -> Unit,
    onSpotifyDisconnect: () -> Unit,
) {
    val context = LocalContext.current
    var backendUrlInput by remember(uiState.preferences.backendBaseUrl) {
        mutableStateOf(uiState.preferences.backendBaseUrl)
    }
    var clientKeyInput by remember(uiState.preferences.backendClientKey) {
        mutableStateOf(uiState.preferences.backendClientKey)
    }
    var validationError by remember { mutableStateOf<String?>(null) }
    var showBatchImportDialog by remember { mutableStateOf(false) }
    var showAddChannelDialog by remember { mutableStateOf(false) }
    var driveSearchQuery by remember { mutableStateOf("") }
    var ytApiKeyInput by remember(uiState.preferences.youtubeApiKey) {
        mutableStateOf(uiState.preferences.youtubeApiKey)
    }
    var ytSearchQuery by remember { mutableStateOf("") }
    var amDevTokenInput by remember { mutableStateOf("") }
    var amStorefrontInput by remember(uiState.preferences.appleMusicStorefront) {
        mutableStateOf(uiState.preferences.appleMusicStorefront)
    }
    var amSearchQuery by remember { mutableStateOf("") }
    var spClientIdInput by remember(uiState.preferences.spotifyClientId) {
        mutableStateOf(uiState.preferences.spotifyClientId)
    }
    var spSearchQuery by remember { mutableStateOf("") }
    val statusInfo = when (val s = uiState.connectionStatus) {
        is ConnectionStatus.Connected -> s.info
        is ConnectionStatus.NotVerified -> s.info
        else -> null
    }
    val connectedInfo = (uiState.connectionStatus as? ConnectionStatus.Connected)?.info ?: statusInfo

    val audioCount = connectedInfo?.countsByType?.get("AUDIO") ?: uiState.audioItems.size
    val mvCount = connectedInfo?.countsByType?.get("MUSIC_VIDEO") ?: uiState.musicVideoItems.size
    val videoCount = connectedInfo?.countsByType?.get("VIDEO") ?: uiState.videoItems.size
    val voiceCount = connectedInfo?.countsByType?.get("VOICE") ?: uiState.voiceItems.size
    val imageCount = connectedInfo?.countsByType?.get("IMAGE") ?: uiState.imageItems.size
    val otherCount = connectedInfo?.countsByType?.get("OTHER") ?: uiState.otherItems.size

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            val (headerTitle, headerSub) = when (selectedSourceTab) {
                SourceTab.OVERVIEW -> "CONNECTION CENTER" to "Manage all 5 independent music source plugins"
                SourceTab.TELEGRAM -> "YOU MUSICIAN LIBRARY" to "Telegram source synced via @YouMusician_bot"
                SourceTab.GOOGLE_DRIVE -> "GOOGLE DRIVE LIBRARY" to "Official Google Drive API v3 read-only plugin"
                SourceTab.YOUTUBE_MUSIC -> "YOUTUBE MUSIC" to "Official YouTube Data API v3 • App handoff"
                SourceTab.APPLE_MUSIC -> "APPLE MUSIC" to "Official REST API v1 catalog • App handoff"
                SourceTab.SPOTIFY -> "SPOTIFY" to "OAuth 2.0 PKCE & Web API v1 • App handoff"
            }
            Text(text = headerTitle, style = MaterialTheme.typography.headlineLarge)
            Text(
                text = headerSub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().testTag("source_tab_switcher"),
            ) {
                items(SourceTab.entries) { tab ->
                    FilterChip(
                        selected = selectedSourceTab == tab,
                        onClick = { onSelectSourceTab(tab) },
                        label = { Text(tab.label, maxLines = 1) },
                        modifier = Modifier.testTag("source_tab_${tab.name.lowercase()}"),
                    )
                }
            }
        }

        when (selectedSourceTab) {
            SourceTab.OVERVIEW -> connectionCenterOverviewItems(
                uiState = uiState,
                driveState = driveState,
                youtubeState = youtubeState,
                appleMusicState = appleMusicState,
                spotifyState = spotifyState,
                telegramChannelCount = telegramChannels.size,
                onOpenTab = onSelectSourceTab,
                onSyncTelegram = onSyncNow,
                onConnectDrive = onDriveConnect,
                onDisconnectDrive = onDriveDisconnect,
                onDisconnectYouTube = onYouTubeDisconnect,
                onDisconnectAppleMusic = onAppleMusicDisconnect,
                onSyncSpotify = onSpotifySyncSaved,
                onDisconnectSpotify = onSpotifyDisconnect,
            )

            SourceTab.GOOGLE_DRIVE -> googleDriveSourceItems(
                uiState = uiState,
                driveState = driveState,
                driveSearchQuery = driveSearchQuery,
                onSearchQueryChange = { driveSearchQuery = it },
                onConnectClick = onDriveConnect,
                onVerifyClick = onDriveVerify,
                onBrowseFolder = onDriveBrowseFolder,
                onFindYouMusicianFolder = onDriveFindYouMusicianFolder,
                onSyncCurrentFolder = onDriveSyncCurrentFolder,
                onSearchDrive = { onDriveSearchImport(driveSearchQuery) },
                onDisconnectClick = onDriveDisconnect,
            )

            SourceTab.YOUTUBE_MUSIC -> youtubeMusicSourceItems(
                uiState = uiState,
                ytState = youtubeState,
                apiKeyInput = ytApiKeyInput,
                searchQuery = ytSearchQuery,
                onApiKeyChange = { ytApiKeyInput = it },
                onSearchQueryChange = { ytSearchQuery = it },
                onVerifyKey = { onYouTubeVerify(ytApiKeyInput) },
                onSearchAndImport = { onYouTubeSearchImport(ytSearchQuery, ytApiKeyInput) },
                onDisconnect = onYouTubeDisconnect,
            )

            SourceTab.APPLE_MUSIC -> appleMusicSourceItems(
                uiState = uiState,
                amState = appleMusicState,
                devTokenInput = amDevTokenInput,
                storefrontInput = amStorefrontInput,
                searchQuery = amSearchQuery,
                onDevTokenChange = { amDevTokenInput = it },
                onStorefrontChange = { amStorefrontInput = it },
                onSearchQueryChange = { amSearchQuery = it },
                onVerify = { onAppleMusicVerify(amDevTokenInput, amStorefrontInput) },
                onSearchAndImport = { onAppleMusicSearchImport(amSearchQuery, amStorefrontInput) },
                onDisconnect = onAppleMusicDisconnect,
            )

            SourceTab.SPOTIFY -> spotifySourceItems(
                uiState = uiState,
                spState = spotifyState,
                clientIdInput = spClientIdInput,
                searchQuery = spSearchQuery,
                onClientIdChange = { spClientIdInput = it },
                onSearchQueryChange = { spSearchQuery = it },
                onConnectPkce = { onSpotifyConnect(spClientIdInput) },
                onSyncSavedTracks = onSpotifySyncSaved,
                onSearchAndImport = { onSpotifySearchImport(spSearchQuery) },
                onDisconnect = onSpotifyDisconnect,
            )

            SourceTab.TELEGRAM -> {
        // Channel status & live metrics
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
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                        ) {
                            Icon(
                                Icons.Filled.Sync,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = connectedInfo?.botUsername?.ifBlank { "@YouMusician_bot" } ?: "@YouMusician_bot",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = uiState.preferences.telegramChannelInviteUrl,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }

                    ConnectionStatusBanner(status = uiState.connectionStatus)

                    // Overview metrics row
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        MetricTile(
                            label = "Total Media",
                            value = (connectedInfo?.trackCount ?: uiState.tracks.size).toString(),
                            modifier = Modifier.weight(1f),
                        )
                        MetricTile(
                            label = "Duplicates",
                            value = (connectedInfo?.duplicateCount ?: uiState.duplicateGroups.size).toString(),
                            modifier = Modifier.weight(1f),
                        )
                        MetricTile(
                            label = "Failed",
                            value = (connectedInfo?.failedCount ?: 0).toString(),
                            isAlert = (connectedInfo?.failedCount ?: 0) > 0,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // Media breakdown by type
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        MetricTile("Audio", audioCount.toString(), modifier = Modifier.weight(1f))
                        MetricTile("MV", mvCount.toString(), modifier = Modifier.weight(1f))
                        MetricTile("Video", videoCount.toString(), modifier = Modifier.weight(1f))
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        MetricTile("Voice", voiceCount.toString(), modifier = Modifier.weight(1f))
                        MetricTile("Images", imageCount.toString(), modifier = Modifier.weight(1f))
                        MetricTile("Other", otherCount.toString(), modifier = Modifier.weight(1f))
                    }

                    if (connectedInfo != null) {
                        Text(
                            text = buildString {
                                append("Mode: ${connectedInfo.syncMode.uppercase()} • Status: ${connectedInfo.syncStatus.uppercase()}")
                                connectedInfo.lastSyncedAt?.let { append(" • Last sync: $it") }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = onSyncNow,
                            enabled = !uiState.isSyncing && uiState.preferences.backendBaseUrl.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("channel_sync_btn"),
                        ) {
                            if (uiState.isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Icon(Icons.Filled.Sync, null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Sync Now", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse(uiState.preferences.telegramChannelInviteUrl),
                                )
                                runCatching { context.startActivity(intent) }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("open_telegram_btn"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Channel", maxLines = 1)
                        }
                    }

                    if ((connectedInfo?.failedCount ?: 0) > 0 || uiState.connectionStatus is ConnectionStatus.Error || uiState.connectionStatus is ConnectionStatus.NotVerified) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = onVerifyConnection,
                                enabled = !uiState.isSyncing && uiState.preferences.backendBaseUrl.isNotBlank(),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("channel_verify_btn"),
                            ) {
                                Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Verify Live", maxLines = 1)
                            }
                            if ((connectedInfo?.failedCount ?: 0) > 0 || uiState.connectionStatus is ConnectionStatus.Error) {
                                OutlinedButton(
                                    onClick = onRetrySync,
                                    enabled = !uiState.isSyncing && uiState.preferences.backendBaseUrl.isNotBlank(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("channel_retry_btn"),
                                ) {
                                    Icon(Icons.Filled.Replay, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Retry Sync", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Live Verification Checklist (never fakes Connected)
        statusInfo?.verification?.let { verification ->
            item {
                VerificationChecklistCard(verification = verification)
            }
        }

        // Failed uploads list (if reported by backend)
        if (connectedInfo != null && connectedInfo.failedUploads.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Recent Failed Uploads",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        connectedInfo.failedUploads.take(5).forEach { fail ->
                            Text(
                                text = "• ${fail.fileName}: ${fail.reason}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }
        }

        // Public URL vs. Bot API admin access requirement
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.padding(16.dp),
                ) {
                    Icon(
                        Icons.Filled.AdminPanelSettings,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Bot Administrator Required", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Even though https://t.me/YouMusicianLibrary is a public channel, Telegram's Bot API does not allow streaming or receiving channel posts from a URL alone. Add @YouMusician_bot as an Administrator inside YOU MUSICIAN LIBRARY so new audio, videos, voice notes, and images sync automatically without web scraping.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Two supported sync workflows
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.CloudUpload,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Two Supported Sync Workflows", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "Workflow A — Initial Import (Older Posts):\n" +
                            "Bots cannot read historical channel messages directly. Export authorized channel metadata as JSON and submit it to your backend's POST /api/tracks/batch-import endpoint.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Workflow B — Automatic New Upload Sync:\n" +
                            "Once @YouMusician_bot is an Admin and your HTTPS webhook is registered, every new post (audio, music video, video, voice note, image, or document) appears in this app automatically without rebuilding the APK.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = { showBatchImportDialog = true },
                        enabled = uiState.preferences.backendBaseUrl.isNotBlank() && !uiState.isSyncing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_batch_import_btn"),
                    ) {
                        Icon(Icons.Filled.CloudUpload, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import Existing Channel JSON")
                    }
                }
            }
        }

        // Secure backend configuration
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Secure Backend Proxy", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "Enter your deployed HTTPS backend URL (/backend v2.1). Never enter your Telegram Bot Token here — keep TELEGRAM_BOT_TOKEN and TELEGRAM_WEBHOOK_SECRET strictly in server environment variables.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    OutlinedTextField(
                        value = backendUrlInput,
                        onValueChange = {
                            backendUrlInput = it
                            validationError = null
                        },
                        label = { Text("Backend HTTPS URL") },
                        placeholder = { Text("https://your-you-musician-backend.example.com") },
                        singleLine = true,
                        isError = validationError != null,
                        supportingText = validationError?.let { msg -> { Text(msg) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backend_url_input"),
                    )

                    OutlinedTextField(
                        value = clientKeyInput,
                        onValueChange = { clientKeyInput = it },
                        label = { Text("Client API Key (CLIENT_API_KEY)") },
                        placeholder = { Text("Protects your channel catalog & media stream") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backend_key_input"),
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                onSaveBackendConfig(backendUrlInput, clientKeyInput) { err ->
                                    validationError = err
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("save_backend_btn"),
                        ) {
                            Text("Save & Connect")
                        }
                        OutlinedButton(
                            onClick = onCheckStatus,
                            enabled = uiState.preferences.backendBaseUrl.isNotBlank(),
                            modifier = Modifier.testTag("test_backend_btn"),
                        ) {
                            Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Test")
                        }
                    }
                }
            }
        }

        // Telegram & Free-Tier Hosting Limitations
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.padding(16.dp),
                ) {
                    Icon(
                        Icons.Filled.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Telegram & Hosting Limits", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "• Standard Bot API streaming limit: 20 MB per file. Larger videos remain listed with an Open in Telegram button.\n" +
                                "• Streaming requires a self-hosted HTTPS backend; free-tier hosts may sleep when idle, reset ephemeral storage, and enforce monthly bandwidth limits.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Security Guarantee Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.padding(16.dp),
                ) {
                    Icon(
                        Icons.Filled.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Zero-Token Security Architecture", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = stringResource(R.string.telegram_security_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Authorized Multi-Channel List
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Authorized Channels (${telegramChannels.size})",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = { showAddChannelDialog = true },
                            modifier = Modifier.testTag("tg_add_channel_btn"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Channel")
                        }
                    }
                    if (telegramChannels.isEmpty()) {
                        Text(
                            text = "Default channel: @YouMusicianLibrary. Add additional authorized public or private Telegram channels here (Bot admin access required).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        telegramChannels.forEach { ch ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${ch.title} ${if (ch.isPrivate) "(Private)" else "(Public)"}",
                                            style = MaterialTheme.typography.titleSmall,
                                        )
                                        Text(
                                            text = ch.channelUrl,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        ch.lastError?.takeIf { it.isNotBlank() }?.let { guide ->
                                            Text(
                                                text = guide,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color(0xFFD97706),
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { onRemoveTelegramChannel(ch.id) },
                                        modifier = Modifier.testTag("tg_remove_channel_${ch.id}"),
                                    ) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove ${ch.title}", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sync History
        item {
            Text(
                text = "Import & Sync History",
                style = MaterialTheme.typography.titleLarge,
            )
        }

        if (uiState.syncLogs.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No imports or channel syncs recorded yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp),
                    )
                }
            }
        } else {
            items(uiState.syncLogs.take(15), key = { it.id }) { log ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (log.source == "TELEGRAM_SYNC") "Telegram Sync" else "Local Import",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = log.status,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = when (log.status) {
                                    "SUCCESS" -> MaterialTheme.colorScheme.secondary
                                    "PARTIAL" -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.error
                                },
                            )
                        }
                        Text(
                            text = log.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = FormatUtils.formatTimestamp(log.syncedAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        }
        }
    }

    if (showBatchImportDialog) {
        BatchImportJsonDialog(
            isSubmitting = uiState.isSyncing,
            onSubmit = { json, onDone -> onBatchImportJson(json, onDone) },
            onDismiss = { showBatchImportDialog = false },
        )
    }

    if (showAddChannelDialog) {
        AddTelegramChannelDialog(
            onSubmit = { url, label, onDone -> onAddTelegramChannel(url, label, onDone) },
            onDismiss = { showAddChannelDialog = false },
        )
    }
}

@Composable
private fun AddTelegramChannelDialog(
    onSubmit: (String, String, (Boolean, String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    var link by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Telegram Channel") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Enter a public link (https://t.me/ChannelName or @username) or private invite link. Note: an invite link alone never grants Bot API access — add @YouMusician_bot as Admin first.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = link,
                    onValueChange = {
                        link = it
                        feedback = null
                    },
                    label = { Text("Channel URL or @username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("tg_channel_link_input"),
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Display Label (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("tg_channel_label_input"),
                )
                feedback?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = link.isNotBlank(),
                onClick = {
                    onSubmit(link, label) { ok, msg ->
                        if (ok) onDismiss() else feedback = msg
                    }
                },
                modifier = Modifier.testTag("tg_channel_submit_btn"),
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun VerificationChecklistCard(verification: VerificationCheckDto) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().testTag("verification_checklist_card"),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Live Telegram Verification", style = MaterialTheme.typography.titleMedium)
            CheckRow("Bot Token (getMe)", verification.botOk, verification.botUsername.ifBlank { "Not verified" })
            CheckRow("Channel Access (getChat)", verification.channelOk, verification.channelTitle.ifBlank { "@YouMusicianLibrary" })
            CheckRow("Bot Admin Role", verification.botIsAdmin, "Status: ${verification.botMemberStatus}")
            CheckRow(
                "Webhook Sync",
                verification.webhookOk,
                if (verification.webhookUrl.isNotBlank()) "Pending: ${verification.webhookPendingUpdates}" else "Polling fallback",
            )
            verification.sampleStreamOk?.let { ok ->
                CheckRow("Sample getFile Check", ok, verification.sampleStreamMessage.ifBlank { if (ok) "Streamable" else "Failed" })
            }
            if (verification.checkedAt.isNotBlank()) {
                Text(
                    text = "Last checked: ${verification.checkedAt}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CheckRow(label: String, passed: Boolean, detail: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Icon(
            imageVector = if (passed) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
            contentDescription = null,
            tint = if (passed) MaterialTheme.colorScheme.secondary else Color(0xFFD97706),
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium), modifier = Modifier.weight(1f))
        Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun BatchImportJsonDialog(
    isSubmitting: Boolean,
    onSubmit: (String, (Boolean, String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    var jsonText by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Initial Import (Existing Posts)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Paste authorized JSON export from @YouMusicianLibrary (array [...] or {\"items\":[...]}). Media stays on Telegram — nothing is uploaded to Firebase or Supabase.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = jsonText,
                    onValueChange = {
                        jsonText = it
                        feedback = null
                    },
                    label = { Text("Channel Export JSON") },
                    placeholder = { Text("[{\"fileId\":\"...\",\"mediaType\":\"AUDIO\",\"title\":\"...\"}]") },
                    minLines = 5,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth().testTag("batch_import_json_input"),
                )
                feedback?.let { msg ->
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isSubmitting && jsonText.isNotBlank(),
                onClick = {
                    onSubmit(jsonText) { ok, msg ->
                        feedback = msg
                        if (ok) onDismiss()
                    }
                },
                modifier = Modifier.testTag("batch_import_submit_btn"),
            ) {
                Text(if (isSubmitting) "Importing…" else "Import")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    isAlert: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isAlert) {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        },
        modifier = modifier,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = if (isAlert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ConnectionStatusBanner(status: ConnectionStatus) {
    val (icon, title, detail, color) = when (status) {
        ConnectionStatus.NotConfigured -> Quadruple(
            Icons.Filled.CloudOff,
            "Backend Not Configured",
            "Save your HTTPS backend URL and Client API Key below to verify @YouMusicianLibrary.",
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ConnectionStatus.Checking -> Quadruple(
            Icons.Filled.Refresh,
            "Verifying with Telegram…",
            "Running live Bot API checks (getMe, getChat, getChatMember).",
            MaterialTheme.colorScheme.primary,
        )
        is ConnectionStatus.Connected -> Quadruple(
            Icons.Filled.CheckCircle,
            "Connected & Verified • ${status.info.channelTitle.ifBlank { "YOU MUSICIAN LIBRARY" }}",
            "${status.info.trackCount} item(s) indexed • Bot is channel Admin • ${status.info.fileSizeLimitMb} MB limit.",
            MaterialTheme.colorScheme.secondary,
        )
        is ConnectionStatus.NotVerified -> Quadruple(
            Icons.Filled.ErrorOutline,
            "Not Verified — Action Required",
            status.reason,
            Color(0xFFD97706),
        )
        is ConnectionStatus.Error -> Quadruple(
            Icons.Filled.ErrorOutline,
            "Connection Issue",
            status.message,
            MaterialTheme.colorScheme.error,
        )
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = color.copy(alpha = 0.12f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp),
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, color = color)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
