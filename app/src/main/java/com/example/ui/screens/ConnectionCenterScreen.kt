package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddToDrive
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.ConnectionStatus
import com.example.ui.ExternalServiceStatus
import com.example.ui.ExternalServiceUiState
import com.example.ui.GoogleDriveConnectionStatus
import com.example.ui.GoogleDriveUiState
import com.example.ui.MainUiState

private enum class SourceBadgeState(val label: String) {
    CONNECTED("Connected"),
    CHECKING("Checking"),
    NEEDS_SETUP("Needs Setup"),
    SESSION_EXPIRED("Session Expired"),
    ERROR("Error"),
    DISCONNECTED("Disconnected"),
}

/**
 * LazyListScope builder rendering the Connection Center 5-card overview
 * for Telegram, Google Drive, YouTube Music, Apple Music, and Spotify.
 */
fun LazyListScope.connectionCenterOverviewItems(
    uiState: MainUiState,
    driveState: GoogleDriveUiState,
    youtubeState: ExternalServiceUiState,
    appleMusicState: ExternalServiceUiState,
    spotifyState: ExternalServiceUiState,
    telegramChannelCount: Int,
    onOpenTab: (SourceTab) -> Unit,
    onSyncTelegram: () -> Unit,
    onConnectDrive: () -> Unit,
    onDisconnectDrive: () -> Unit,
    onDisconnectYouTube: () -> Unit,
    onDisconnectAppleMusic: () -> Unit,
    onSyncSpotify: () -> Unit,
    onDisconnectSpotify: () -> Unit,
) {
    item {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier.padding(14.dp),
            ) {
                Icon(
                    Icons.Filled.VerifiedUser,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Independent Source Architecture", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Each plugin manages its own authentication, sync status, and errors. A failure in one service never affects your other music libraries or local playback.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    // 1. Telegram Music Plugin
    item {
        val (tgState, tgAccount, tgError) = when (val cs = uiState.connectionStatus) {
            is ConnectionStatus.Connected -> Triple(
                SourceBadgeState.CONNECTED,
                "${cs.info.channelTitle.ifBlank { "YOU MUSICIAN LIBRARY" }} • ${cs.info.trackCount} items",
                null,
            )
            ConnectionStatus.Checking -> Triple(
                SourceBadgeState.CHECKING,
                uiState.preferences.telegramChannelInviteUrl,
                null,
            )
            is ConnectionStatus.NotVerified -> Triple(
                SourceBadgeState.NEEDS_SETUP,
                "${cs.info.botUsername.ifBlank { "@YouMusician_bot" }} • Admin verification pending",
                cs.reason,
            )
            is ConnectionStatus.Error -> Triple(
                SourceBadgeState.ERROR,
                uiState.preferences.telegramChannelInviteUrl,
                cs.message,
            )
            ConnectionStatus.NotConfigured -> Triple(
                SourceBadgeState.NEEDS_SETUP,
                uiState.preferences.telegramChannelInviteUrl,
                null,
            )
        }
        val extraCh = if (telegramChannelCount > 0) " • +$telegramChannelCount saved" else ""
        ConnectionSourceCard(
            icon = Icons.Filled.CloudSync,
            accentColor = Color(0xFF0284C7),
            title = "Telegram — Connect Channel",
            subtitle = "Primary library via secure HTTPS backend proxy$extraCh",
            status = tgState,
            accountInfo = tgAccount,
            itemCount = uiState.telegramItems.size,
            lastSyncedAt = (uiState.connectionStatus as? ConnectionStatus.Connected)?.info?.lastSyncedAt.orEmpty(),
            errorDetail = tgError,
            primaryLabel = if (tgState == SourceBadgeState.CONNECTED) "Sync Now" else "Setup Channel",
            onPrimaryClick = {
                if (tgState == SourceBadgeState.CONNECTED) onSyncTelegram() else onOpenTab(SourceTab.TELEGRAM)
            },
            onSettingsClick = { onOpenTab(SourceTab.TELEGRAM) },
            testTagPrefix = "conn_telegram",
        )
    }

    // 2. Google Drive Music Plugin
    item {
        val (drvState, drvAccount, drvError) = when (val ds = driveState.connectionStatus) {
            is GoogleDriveConnectionStatus.Connected -> Triple(
                SourceBadgeState.CONNECTED,
                "${ds.info.email} (read-only)",
                null,
            )
            GoogleDriveConnectionStatus.Checking -> Triple(
                SourceBadgeState.CHECKING,
                uiState.preferences.driveAccountEmail.ifBlank { "Verifying OAuth 2.0 session…" },
                null,
            )
            is GoogleDriveConnectionStatus.TokenExpired -> Triple(
                SourceBadgeState.SESSION_EXPIRED,
                uiState.preferences.driveAccountEmail,
                ds.reason,
            )
            is GoogleDriveConnectionStatus.Error -> Triple(
                if (ds.isConfigError) SourceBadgeState.NEEDS_SETUP else SourceBadgeState.ERROR,
                uiState.preferences.driveAccountEmail.ifBlank { "OAuth 2.0 read-only" },
                ds.message,
            )
            GoogleDriveConnectionStatus.NotConnected -> Triple(
                SourceBadgeState.DISCONNECTED,
                "Read-only access • drive.readonly",
                null,
            )
        }
        ConnectionSourceCard(
            icon = Icons.Filled.AddToDrive,
            accentColor = Color(0xFF16A34A),
            title = "Google Drive — Connect Account",
            subtitle = "Browse folders & stream audio/video directly via Drive API v3",
            status = drvState,
            accountInfo = drvAccount,
            itemCount = uiState.googleDriveItems.size,
            lastSyncedAt = uiState.preferences.driveLastSyncedAt,
            errorDetail = drvError,
            primaryLabel = when (drvState) {
                SourceBadgeState.CONNECTED -> "Disconnect"
                SourceBadgeState.SESSION_EXPIRED -> "Reconnect"
                else -> "Connect"
            },
            onPrimaryClick = {
                if (drvState == SourceBadgeState.CONNECTED) onDisconnectDrive() else onConnectDrive()
            },
            onSettingsClick = { onOpenTab(SourceTab.GOOGLE_DRIVE) },
            testTagPrefix = "conn_drive",
        )
    }

    // 3. YouTube Music Plugin
    item {
        val (ytState, ytAccount, ytError) = mapExternalServiceUiState(
            state = youtubeState,
            configuredHint = if (uiState.preferences.youtubeApiKey.isNotBlank()) "API key saved • Tap Settings to search" else "YouTube Data API v3 • Official app playback",
        )
        ConnectionSourceCard(
            icon = Icons.Filled.PlayCircle,
            accentColor = Color(0xFFDC2626),
            title = "YouTube Music — Connect Service",
            subtitle = "Official metadata discovery • Opens YouTube Music app",
            status = ytState,
            accountInfo = ytAccount,
            itemCount = uiState.youtubeMusicItems.size,
            lastSyncedAt = uiState.preferences.youtubeLastSyncedAt,
            errorDetail = ytError,
            primaryLabel = if (ytState == SourceBadgeState.CONNECTED) "Disconnect" else "Configure",
            onPrimaryClick = {
                if (ytState == SourceBadgeState.CONNECTED) onDisconnectYouTube() else onOpenTab(SourceTab.YOUTUBE_MUSIC)
            },
            onSettingsClick = { onOpenTab(SourceTab.YOUTUBE_MUSIC) },
            testTagPrefix = "conn_youtube",
        )
    }

    // 4. Apple Music Plugin
    item {
        val (amState, amAccount, amError) = mapExternalServiceUiState(
            state = appleMusicState,
            configuredHint = "Storefront: ${uiState.preferences.appleMusicStorefront.uppercase()} • REST API v1 (no Android .aar)",
        )
        ConnectionSourceCard(
            icon = Icons.Filled.Album,
            accentColor = Color(0xFFEC4899),
            title = "Apple Music — Connect Service",
            subtitle = "Official REST catalog discovery • Opens Apple Music app",
            status = amState,
            accountInfo = amAccount,
            itemCount = uiState.appleMusicItems.size,
            lastSyncedAt = uiState.preferences.appleMusicLastSyncedAt,
            errorDetail = amError,
            primaryLabel = if (amState == SourceBadgeState.CONNECTED) "Disconnect" else "Configure",
            onPrimaryClick = {
                if (amState == SourceBadgeState.CONNECTED) onDisconnectAppleMusic() else onOpenTab(SourceTab.APPLE_MUSIC)
            },
            onSettingsClick = { onOpenTab(SourceTab.APPLE_MUSIC) },
            testTagPrefix = "conn_apple",
        )
    }

    // 5. Spotify Music Plugin
    item {
        val savedName = uiState.preferences.spotifyAccountDisplayName
        val savedTier = uiState.preferences.spotifyAccountProduct
        val hint = if (savedName.isNotBlank()) {
            "$savedName (${savedTier.ifBlank { "standard" }})"
        } else {
            "OAuth 2.0 PKCE • Official Spotify app playback"
        }
        val (spState, spAccount, spError) = mapExternalServiceUiState(
            state = spotifyState,
            configuredHint = hint,
        )
        ConnectionSourceCard(
            icon = Icons.Filled.GraphicEq,
            accentColor = Color(0xFF1DB954),
            title = "Spotify — Connect Account",
            subtitle = "OAuth 2.0 PKCE library sync • Opens Spotify app",
            status = spState,
            accountInfo = spAccount,
            itemCount = uiState.spotifyItems.size,
            lastSyncedAt = uiState.preferences.spotifyLastSyncedAt,
            errorDetail = spError,
            primaryLabel = when (spState) {
                SourceBadgeState.CONNECTED -> "Sync Library"
                SourceBadgeState.SESSION_EXPIRED -> "Reconnect"
                else -> "Connect"
            },
            secondaryDisconnectLabel = if (spState == SourceBadgeState.CONNECTED) "Disconnect" else null,
            onPrimaryClick = {
                if (spState == SourceBadgeState.CONNECTED) onSyncSpotify() else onOpenTab(SourceTab.SPOTIFY)
            },
            onSecondaryDisconnect = if (spState == SourceBadgeState.CONNECTED) onDisconnectSpotify else null,
            onSettingsClick = { onOpenTab(SourceTab.SPOTIFY) },
            testTagPrefix = "conn_spotify",
        )
    }
}

private fun mapExternalServiceUiState(
    state: ExternalServiceUiState,
    configuredHint: String,
): Triple<SourceBadgeState, String, String?> = when (val s = state.status) {
    ExternalServiceStatus.NotConfigured -> Triple(SourceBadgeState.DISCONNECTED, configuredHint, state.lastError)
    ExternalServiceStatus.Checking -> Triple(SourceBadgeState.CHECKING, "Verifying connection…", null)
    is ExternalServiceStatus.Connected -> Triple(SourceBadgeState.CONNECTED, s.label, null)
    is ExternalServiceStatus.SessionExpired -> Triple(SourceBadgeState.SESSION_EXPIRED, configuredHint, s.reason)
    is ExternalServiceStatus.Error -> Triple(SourceBadgeState.ERROR, configuredHint, s.message)
}

@Composable
private fun ConnectionSourceCard(
    icon: ImageVector,
    accentColor: Color,
    title: String,
    subtitle: String,
    status: SourceBadgeState,
    accountInfo: String,
    itemCount: Int,
    lastSyncedAt: String,
    errorDetail: String?,
    primaryLabel: String,
    secondaryDisconnectLabel: String? = null,
    onPrimaryClick: () -> Unit,
    onSecondaryDisconnect: (() -> Unit)? = null,
    onSettingsClick: () -> Unit,
    testTagPrefix: String,
) {
    val (statusIcon, statusColor) = when (status) {
        SourceBadgeState.CONNECTED -> Icons.Filled.CheckCircle to Color(0xFF16A34A)
        SourceBadgeState.CHECKING -> Icons.Filled.Refresh to MaterialTheme.colorScheme.primary
        SourceBadgeState.NEEDS_SETUP, SourceBadgeState.SESSION_EXPIRED -> Icons.Filled.ErrorOutline to Color(0xFFD97706)
        SourceBadgeState.ERROR -> Icons.Filled.ErrorOutline to MaterialTheme.colorScheme.error
        SourceBadgeState.DISCONNECTED -> Icons.Filled.CloudOff to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.16f)),
                ) {
                    Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusColor.copy(alpha = 0.14f),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Icon(statusIcon, contentDescription = null, tint = statusColor, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            status.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = statusColor,
                            maxLines = 1,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = accountInfo,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        append("$itemCount synced item(s)")
                        if (lastSyncedAt.isNotBlank()) {
                            append(" • Last sync: $lastSyncedAt")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (!errorDetail.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = errorDetail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Button(
                    onClick = onPrimaryClick,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("${testTagPrefix}_primary_btn"),
                ) {
                    Text(primaryLabel, maxLines = 1)
                }
                if (secondaryDisconnectLabel != null && onSecondaryDisconnect != null) {
                    OutlinedButton(
                        onClick = onSecondaryDisconnect,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("${testTagPrefix}_disconnect_btn"),
                    ) {
                        Text(secondaryDisconnectLabel, maxLines = 1)
                    }
                }
                OutlinedButton(
                    onClick = onSettingsClick,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("${testTagPrefix}_settings_btn"),
                ) {
                    Icon(Icons.Filled.Settings, contentDescription = "Settings for $title", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
