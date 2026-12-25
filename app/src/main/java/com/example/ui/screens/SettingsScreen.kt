package com.example.ui.screens

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.model.AudioQuality
import com.example.data.model.EqualizerPreset
import com.example.data.model.ThemeMode
import com.example.ui.MainUiState

@Composable
fun SettingsScreen(
    uiState: MainUiState,
    bottomContentPadding: PaddingValues,
    onBack: () -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectQuality: (AudioQuality) -> Unit,
    onSelectEqPreset: (EqualizerPreset) -> Unit,
    onToggleSkipDuplicates: (Boolean) -> Unit,
) {
    BackHandler(onBack = onBack)

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_btn")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                }
                Text("Settings", style = MaterialTheme.typography.headlineLarge)
            }
        }

        // Theme Mode
        item {
            SettingsCard(icon = Icons.Filled.Palette, title = "Appearance") {
                Text(
                    "Choose Dark Mode, Light Mode, or follow your Samsung / Android system setting.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = uiState.preferences.themeMode == mode,
                            onClick = { onSelectTheme(mode) },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}"),
                        )
                    }
                }
            }
        }

        // Audio & Playback
        item {
            SettingsCard(icon = Icons.Filled.Tune, title = "Audio & Equalizer") {
                Text("Streaming Quality Preference", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AudioQuality.entries.forEach { quality ->
                            FilterChip(
                                selected = uiState.preferences.audioQuality == quality,
                                onClick = { onSelectQuality(quality) },
                                label = { Text(quality.label.substringBefore(" ")) },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Sound Preset", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                EqualizerPreset.entries.chunked(3).forEach { rowItems ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 4.dp)) {
                        rowItems.forEach { preset ->
                            FilterChip(
                                selected = uiState.preferences.equalizerPreset == preset,
                                onClick = { onSelectEqPreset(preset) },
                                label = { Text(preset.label) },
                            )
                        }
                    }
                }
            }
        }

        // Duplicate Protection & Data Safety
        item {
            SettingsCard(icon = Icons.Filled.Storage, title = "Library & Data Safety") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Skip duplicates automatically", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Checks SHA-256 file hash, Telegram file ID, and title/artist/duration.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = uiState.preferences.skipDuplicatesOnImport,
                        onCheckedChange = onToggleSkipDuplicates,
                        modifier = Modifier.testTag("skip_duplicates_switch"),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Database preserves all imported music, playlists, and favorites across app updates (non-destructive Room schema migrations). Current tracks: ${uiState.tracks.size}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Samsung Galaxy A54 Compatibility
        item {
            SettingsCard(icon = Icons.Filled.BatteryChargingFull, title = "Samsung Galaxy A54 Tips") {
                Text(
                    "For uninterrupted screen-off playback on One UI:\n" +
                        "1. Allow Notifications when prompted for lock-screen media controls.\n" +
                        "2. Open Settings → Apps → You Musician → Battery and select Unrestricted.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // App & Security Metadata
        item {
            SettingsCard(icon = Icons.Filled.Shield, title = "About & Security") {
                Text(
                    "You Musician v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n" +
                        "Package: ${BuildConfig.APPLICATION_ID}\n" +
                        "Engine: AndroidX Media3 ExoPlayer 1.5.1\n" +
                        "Device API: Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n" +
                        "Security: HTTPS-only proxy • Zero bot tokens in APK",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}
