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
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.network.apple.AppleMusicClient
import com.example.network.spotify.SpotifyAuthManager
import com.example.network.spotify.SpotifyClient
import com.example.network.youtube.YouTubeMusicClient
import com.example.ui.ExternalServiceStatus
import com.example.ui.ExternalServiceUiState
import com.example.ui.MainUiState

fun LazyListScope.youtubeMusicSourceItems(
    uiState: MainUiState,
    ytState: ExternalServiceUiState,
    apiKeyInput: String,
    searchQuery: String,
    onApiKeyChange: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onVerifyKey: () -> Unit,
    onSearchAndImport: () -> Unit,
    onDisconnect: () -> Unit,
) {
    item {
        ServiceHeaderCard(
            icon = Icons.Filled.PlayCircle,
            accent = Color(0xFFDC2626),
            title = "YouTube Music Plugin",
            subtitle = "Official YouTube Data API v3 • ${uiState.youtubeMusicItems.size} item(s) saved",
            status = ytState.status,
            lastSyncedAt = uiState.preferences.youtubeLastSyncedAt,
        )
    }

    item {
        PolicyNoticeBanner(
            title = "Official API Policy & Playback Behavior",
            body = YouTubeMusicClient.POLICY_NOTICE,
        )
    }

    item {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("API Key Configuration", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = onApiKeyChange,
                    label = { Text("YouTube Data API v3 Key") },
                    placeholder = { Text("Enable YouTube Data API v3 in Google Cloud") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("yt_api_key_input"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onVerifyKey,
                        enabled = !ytState.isBusy && apiKeyInput.isNotBlank(),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("yt_verify_btn"),
                    ) {
                        if (ytState.isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("Verify Key", maxLines = 1)
                    }
                    if (uiState.preferences.youtubeApiKey.isNotBlank() || ytState.status is ExternalServiceStatus.Connected) {
                        OutlinedButton(
                            onClick = onDisconnect,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("yt_disconnect_btn"),
                        ) {
                            Icon(Icons.Filled.Logout, contentDescription = "Disconnect YouTube Music", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    item {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Search & Add Music Metadata", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Search artist, song, or music video…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("yt_search_input"),
                )
                OutlinedButton(
                    onClick = onSearchAndImport,
                    enabled = !ytState.isBusy && searchQuery.isNotBlank() && (apiKeyInput.isNotBlank() || uiState.preferences.youtubeApiKey.isNotBlank()),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("yt_search_btn"),
                ) {
                    Text("Search & Import to Library")
                }
            }
        }
    }
}

fun LazyListScope.appleMusicSourceItems(
    uiState: MainUiState,
    amState: ExternalServiceUiState,
    devTokenInput: String,
    storefrontInput: String,
    searchQuery: String,
    onDevTokenChange: (String) -> Unit,
    onStorefrontChange: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onVerify: () -> Unit,
    onSearchAndImport: () -> Unit,
    onDisconnect: () -> Unit,
) {
    item {
        ServiceHeaderCard(
            icon = Icons.Filled.Album,
            accent = Color(0xFFEC4899),
            title = "Apple Music Plugin",
            subtitle = "Official REST API v1 • ${uiState.appleMusicItems.size} item(s) saved",
            status = amState.status,
            lastSyncedAt = uiState.preferences.appleMusicLastSyncedAt,
        )
    }

    item {
        PolicyNoticeBanner(
            title = "Android MusicKit Availability & DRM Notice",
            body = AppleMusicClient.LIMITATION_NOTICE,
        )
    }

    item {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Developer Token (In-Memory Only)", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Generate a short-lived ES256 Developer Token JWT on your Apple Developer backend. It is kept strictly in memory and never saved to disk.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = devTokenInput,
                    onValueChange = onDevTokenChange,
                    label = { Text("MusicKit Developer Token JWT") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("am_token_input"),
                )
                OutlinedTextField(
                    value = storefrontInput,
                    onValueChange = { if (it.length <= 2) onStorefrontChange(it.lowercase()) },
                    label = { Text("Storefront (2-letter ISO code, e.g. us, gb, in, bd)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("am_storefront_input"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onVerify,
                        enabled = !amState.isBusy && devTokenInput.isNotBlank(),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("am_verify_btn"),
                    ) {
                        if (amState.isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("Verify Token", maxLines = 1)
                    }
                    if (amState.status is ExternalServiceStatus.Connected) {
                        OutlinedButton(
                            onClick = onDisconnect,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("am_disconnect_btn"),
                        ) {
                            Icon(Icons.Filled.Logout, contentDescription = "Clear Apple Music token", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    item {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Search Apple Music Catalog", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Search songs, artists, albums…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("am_search_input"),
                )
                OutlinedButton(
                    onClick = onSearchAndImport,
                    enabled = !amState.isBusy && searchQuery.isNotBlank() && amState.status is ExternalServiceStatus.Connected,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("am_search_btn"),
                ) {
                    Text("Search & Import Catalog Metadata")
                }
            }
        }
    }
}

fun LazyListScope.spotifySourceItems(
    uiState: MainUiState,
    spState: ExternalServiceUiState,
    clientIdInput: String,
    searchQuery: String,
    onClientIdChange: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onConnectPkce: () -> Unit,
    onSyncSavedTracks: () -> Unit,
    onSearchAndImport: () -> Unit,
    onDisconnect: () -> Unit,
) {
    val isConnected = spState.status is ExternalServiceStatus.Connected

    item {
        ServiceHeaderCard(
            icon = Icons.Filled.GraphicEq,
            accent = Color(0xFF1DB954),
            title = "Spotify Music Plugin",
            subtitle = "Official OAuth 2.0 PKCE • ${uiState.spotifyItems.size} item(s) saved",
            status = spState.status,
            lastSyncedAt = uiState.preferences.spotifyLastSyncedAt,
        )
    }

    item {
        PolicyNoticeBanner(
            title = "Official OAuth 2.0 PKCE & Playback Policy",
            body = "${SpotifyClient.POLICY_NOTICE}\nRedirect URI to register in Spotify Developer Dashboard: ${SpotifyAuthManager.REDIRECT_URI}",
        )
    }

    item {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Spotify Authorization (No Client Secret)", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = clientIdInput,
                    onValueChange = onClientIdChange,
                    label = { Text("Spotify Client ID") },
                    placeholder = { Text("From Spotify Developer Dashboard") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("sp_client_id_input"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (!isConnected) {
                        Button(
                            onClick = onConnectPkce,
                            enabled = !spState.isBusy && clientIdInput.isNotBlank(),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("sp_connect_btn"),
                        ) {
                            Icon(Icons.Filled.GraphicEq, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (spState.status is ExternalServiceStatus.SessionExpired) "Reconnect Spotify" else "Connect via PKCE",
                                maxLines = 1,
                            )
                        }
                    } else {
                        Button(
                            onClick = onSyncSavedTracks,
                            enabled = !spState.isBusy,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("sp_sync_btn"),
                        ) {
                            if (spState.isBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            } else {
                                Icon(Icons.Filled.Sync, null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Sync Liked Songs", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onDisconnect,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("sp_disconnect_btn"),
                        ) {
                            Icon(Icons.Filled.Logout, contentDescription = "Disconnect Spotify", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    if (isConnected) {
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Search Spotify Catalog", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("Search tracks, artists, albums…") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("sp_search_input"),
                    )
                    OutlinedButton(
                        onClick = onSearchAndImport,
                        enabled = !spState.isBusy && searchQuery.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("sp_search_btn"),
                    ) {
                        Text("Search & Import Spotify Metadata")
                    }
                }
            }
        }
    }
}

@Composable
private fun ServiceHeaderCard(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    status: ExternalServiceStatus,
    lastSyncedAt: String,
) {
    val (statusIcon, statusTitle, statusDetail, statusColor) = when (status) {
        ExternalServiceStatus.NotConfigured -> ServiceBannerTuple(
            Icons.Filled.CloudOff,
            "Not Connected",
            "Enter credentials below and verify to enable this source plugin.",
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ExternalServiceStatus.Checking -> ServiceBannerTuple(
            Icons.Filled.Refresh,
            "Verifying…",
            "Contacting official service endpoint securely over HTTPS.",
            MaterialTheme.colorScheme.primary,
        )
        is ExternalServiceStatus.Connected -> ServiceBannerTuple(
            Icons.Filled.CheckCircle,
            "Connected • ${status.label}",
            status.detail,
            Color(0xFF16A34A),
        )
        is ExternalServiceStatus.SessionExpired -> ServiceBannerTuple(
            Icons.Filled.ErrorOutline,
            "Session Expired",
            status.reason,
            Color(0xFFD97706),
        )
        is ExternalServiceStatus.Error -> ServiceBannerTuple(
            Icons.Filled.ErrorOutline,
            "Connection Error",
            status.message,
            MaterialTheme.colorScheme.error,
        )
    }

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
                        .background(accent.copy(alpha = 0.16f)),
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = statusColor.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                    Icon(statusIcon, contentDescription = null, tint = statusColor, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(statusTitle, style = MaterialTheme.typography.titleSmall, color = statusColor)
                        Text(statusDetail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (lastSyncedAt.isNotBlank()) {
                Text(
                    text = "Last sync: $lastSyncedAt",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PolicyNoticeBanner(title: String, body: String) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(14.dp)) {
            Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private data class ServiceBannerTuple(
    val icon: ImageVector,
    val title: String,
    val detail: String,
    val color: Color,
)
