package com.example.ui.screens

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddToDrive
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.PluginErrorLogEntity
import com.example.plugins.DeviceProfile
import com.example.plugins.PluginCapability
import com.example.plugins.PluginPermission
import com.example.plugins.PluginRecord
import com.example.plugins.PluginStatus
import com.example.ui.components.FormatUtils

private enum class PluginFilter(val label: String) {
    ALL("All"),
    INSTALLED("Installed"),
    ENABLED("Enabled"),
    UPDATES("Updates"),
    INCOMPATIBLE("Incompatible"),
}

@Composable
fun PluginCenterScreen(
    plugins: List<PluginRecord>,
    errorLogs: List<PluginErrorLogEntity>,
    deviceProfile: DeviceProfile?,
    telegramStatusLabel: String,
    telegramConnected: Boolean,
    driveStatusLabel: String,
    driveConnected: Boolean,
    sourceStatuses: Map<String, Pair<String, Boolean>> = emptyMap(),
    bottomContentPadding: PaddingValues,
    onInstallPlugin: (String, Set<PluginPermission>) -> Unit,
    onToggleEnabled: (String, Boolean) -> Unit,
    onUpdatePlugin: (String) -> Unit,
    onUninstallPlugin: (String) -> Unit,
    onHealthCheck: (String) -> Unit,
    onConfigurePlugin: (String) -> Unit,
    onInstallDeclarativeJson: (String, (Boolean, String) -> Unit) -> Unit,
    onClearLogs: () -> Unit,
) {
    var selectedFilter by remember { mutableStateOf(PluginFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var pluginForApproval by remember { mutableStateOf<PluginRecord?>(null) }
    var pluginForDetails by remember { mutableStateOf<PluginRecord?>(null) }
    var showAddDeclarative by remember { mutableStateOf(false) }

    val filtered = remember(plugins, selectedFilter, searchQuery) {
        val q = searchQuery.trim()
        plugins.filter { rec ->
            val matchesFilter = when (selectedFilter) {
                PluginFilter.ALL -> true
                PluginFilter.INSTALLED -> rec.isInstalled
                PluginFilter.ENABLED -> rec.isEnabled
                PluginFilter.UPDATES -> rec.updateAvailable
                PluginFilter.INCOMPATIBLE -> !rec.compatibility.compatible
            }
            val matchesQuery = q.isBlank() ||
                rec.manifest.name.contains(q, ignoreCase = true) ||
                rec.manifest.description.contains(q, ignoreCase = true) ||
                rec.manifest.capabilities.any { it.label.contains(q, ignoreCase = true) }
            matchesFilter && matchesQuery
        }
    }

    val installedCount = plugins.count { it.isInstalled }
    val enabledCount = plugins.count { it.isEnabled }
    val updateCount = plugins.count { it.updateAvailable }
    val isolatedCount = plugins.count { it.status == PluginStatus.ERROR_ISOLATED }

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Plugin Center", style = MaterialTheme.typography.headlineLarge)
                    Text(
                        "Verified modular extensions • Zero untrusted code",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(
                    onClick = { showAddDeclarative = true },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("add_declarative_plugin_btn"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("JSON")
                }
            }
        }

        // Device compatibility banner
        deviceProfile?.let { profile ->
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                        ) {
                            Icon(
                                Icons.Filled.Smartphone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${profile.formFactorLabel} • Android API ${profile.apiLevel} • v${profile.appVersion}",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                "ABIs: ${profile.abis.joinToString("/").ifBlank { "Universal" }} • ${if (profile.hasBluetooth) "Bluetooth Ready" else "No BT"} • ${if (profile.isLowRamDevice) "Low-RAM Safe" else "Standard RAM"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // Status summary tiles
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                PluginMetricTile("Installed", installedCount, modifier = Modifier.weight(1f))
                PluginMetricTile("Enabled", enabledCount, modifier = Modifier.weight(1f))
                PluginMetricTile("Updates", updateCount, modifier = Modifier.weight(1f))
                PluginMetricTile("Isolated", isolatedCount, isAlert = isolatedCount > 0, modifier = Modifier.weight(1f))
            }
        }

        // Search & filter chips
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search Audio, Video, Lyrics, Bluetooth…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Clear, contentDescription = "Clear plugin search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("plugin_search_input"),
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PluginFilter.entries) { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.label) },
                        modifier = Modifier.testTag("plugin_filter_${filter.name.lowercase()}"),
                    )
                }
            }
        }

        // Plugin store items (Media Source plugins pinned first)
        if (filtered.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No plugins match the current filter.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
        } else {
            val sourcePlugins = filtered.filter { PluginCapability.MEDIA_SOURCE in it.manifest.capabilities }
            val otherPlugins = filtered.filter { PluginCapability.MEDIA_SOURCE !in it.manifest.capabilities }

            if (sourcePlugins.isNotEmpty()) {
                item {
                    Text(
                        text = "Media Source Plugins",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                items(sourcePlugins, key = { it.manifest.id }) { record ->
                    val (liveLabel, liveOk) = when (record.manifest.id) {
                        "source.telegram_library" -> telegramStatusLabel to telegramConnected
                        "source.google_drive" -> driveStatusLabel to driveConnected
                        else -> sourceStatuses[record.manifest.id] ?: (null to false)
                    }
                    PluginStoreCard(
                        record = record,
                        liveStatusLabel = liveLabel,
                        liveStatusConnected = liveOk,
                        onClickDetails = { pluginForDetails = record },
                        onInstallClick = { pluginForApproval = record },
                        onToggleEnabled = { enabled -> onToggleEnabled(record.manifest.id, enabled) },
                        onUpdateClick = { onUpdatePlugin(record.manifest.id) },
                        onConfigureClick = { onConfigurePlugin(record.manifest.id) },
                    )
                }
            }

            if (otherPlugins.isNotEmpty()) {
                if (sourcePlugins.isNotEmpty()) {
                    item {
                        Text(
                            text = "App Feature Plugins",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
                items(otherPlugins, key = { it.manifest.id }) { record ->
                    PluginStoreCard(
                        record = record,
                        onClickDetails = { pluginForDetails = record },
                        onInstallClick = { pluginForApproval = record },
                        onToggleEnabled = { enabled -> onToggleEnabled(record.manifest.id, enabled) },
                        onUpdateClick = { onUpdatePlugin(record.manifest.id) },
                    )
                }
            }
        }

        // Logs section
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            ) {
                Text("Plugin Status & Error Logs", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (errorLogs.isNotEmpty()) {
                    TextButton(onClick = onClearLogs, modifier = Modifier.testTag("plugin_clear_logs_btn")) {
                        Icon(Icons.Filled.DeleteSweep, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear")
                    }
                }
            }
        }

        if (errorLogs.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No plugin events recorded yet. Crashes or rejected untrusted manifests will be logged here safely.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            items(errorLogs.take(15), key = { it.id }) { log ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${log.pluginId} • ${log.operation}",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = log.level,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = when (log.level) {
                                    "ERROR", "ISOLATED" -> MaterialTheme.colorScheme.error
                                    "WARN" -> Color(0xFFD97706)
                                    else -> MaterialTheme.colorScheme.secondary
                                },
                            )
                        }
                        Text(log.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            FormatUtils.formatTimestamp(log.timestamp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    pluginForApproval?.let { rec ->
        PluginPermissionApprovalDialog(
            record = rec,
            onConfirm = { granted ->
                onInstallPlugin(rec.manifest.id, granted)
                pluginForApproval = null
            },
            onDismiss = { pluginForApproval = null },
        )
    }

    pluginForDetails?.let { rec ->
        val live = plugins.firstOrNull { it.manifest.id == rec.manifest.id } ?: rec
        PluginDetailsDialog(
            record = live,
            onRunHealthCheck = { onHealthCheck(live.manifest.id) },
            onUpdate = { onUpdatePlugin(live.manifest.id) },
            onToggleEnabled = { enabled -> onToggleEnabled(live.manifest.id, enabled) },
            onUninstall = { onUninstallPlugin(live.manifest.id) },
            onDismiss = { pluginForDetails = null },
        )
    }

    if (showAddDeclarative) {
        AddDeclarativePluginDialog(
            onSubmit = onInstallDeclarativeJson,
            onDismiss = { showAddDeclarative = false },
        )
    }
}

@Composable
private fun PluginStoreCard(
    record: PluginRecord,
    liveStatusLabel: String? = null,
    liveStatusConnected: Boolean = false,
    onClickDetails: () -> Unit,
    onInstallClick: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onUpdateClick: () -> Unit,
    onConfigureClick: (() -> Unit)? = null,
) {
    val m = record.manifest
    val primaryCap = m.capabilities.firstOrNull() ?: PluginCapability.METADATA
    val cardIcon = when (m.id) {
        "source.google_drive" -> Icons.Filled.AddToDrive
        "source.telegram_library" -> Icons.Filled.CloudSync
        "source.youtube_music" -> Icons.Filled.PlayCircle
        "source.apple_music" -> Icons.Filled.Album
        "source.spotify" -> Icons.Filled.GraphicEq
        else -> capabilityIcon(primaryCap)
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClickDetails)
            .testTag("plugin_card_${m.id}"),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Icon(
                        imageVector = cardIcon,
                        contentDescription = primaryCap.label,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = m.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = "Verified plugin",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Text(
                        text = "${primaryCap.label} • v${record.installedVersion ?: m.version} • ${record.status.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor(record.status),
                    )
                }
                if (record.isInstalled && record.compatibility.compatible) {
                    Switch(
                        checked = record.isEnabled,
                        onCheckedChange = onToggleEnabled,
                        modifier = Modifier.testTag("plugin_switch_${m.id}"),
                    )
                }
            }

            Text(
                text = m.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            liveStatusLabel?.let { label ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (liveStatusConnected) {
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (liveStatusConnected) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            if (!record.compatibility.compatible) {
                Text(
                    text = record.compatibility.reasons.firstOrNull().orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!record.isInstalled) {
                    Button(
                        enabled = record.compatibility.compatible,
                        onClick = onInstallClick,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("plugin_install_${m.id}"),
                    ) {
                        Text(if (record.compatibility.compatible) "Install" else "Incompatible")
                    }
                } else if (record.updateAvailable) {
                    Button(
                        onClick = onUpdateClick,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("plugin_update_${m.id}"),
                    ) {
                        Text("Update v${m.latestVersion}")
                    }
                }
                if (onConfigureClick != null) {
                    OutlinedButton(
                        onClick = onConfigureClick,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("plugin_configure_${m.id}"),
                    ) {
                        Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Configure")
                    }
                }
                OutlinedButton(
                    onClick = onClickDetails,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("plugin_details_${m.id}"),
                ) {
                    Text("Details")
                }
            }
        }
    }
}

@Composable
private fun PluginMetricTile(
    label: String,
    count: Int,
    isAlert: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isAlert) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = modifier,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = if (isAlert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun statusColor(status: PluginStatus): Color = when (status) {
    PluginStatus.ENABLED -> MaterialTheme.colorScheme.secondary
    PluginStatus.UPDATE_AVAILABLE -> MaterialTheme.colorScheme.primary
    PluginStatus.INCOMPATIBLE, PluginStatus.ERROR_ISOLATED -> MaterialTheme.colorScheme.error
    PluginStatus.AVAILABLE, PluginStatus.INSTALLED_DISABLED -> MaterialTheme.colorScheme.onSurfaceVariant
}

private fun capabilityIcon(cap: PluginCapability): ImageVector = when (cap) {
    PluginCapability.AUDIO -> Icons.Filled.GraphicEq
    PluginCapability.VIDEO -> Icons.Filled.VideoLibrary
    PluginCapability.MUSIC_LIBRARY -> Icons.Filled.LibraryMusic
    PluginCapability.MEDIA_SOURCE -> Icons.Filled.CloudSync
    PluginCapability.METADATA -> Icons.Filled.Tune
    PluginCapability.LYRICS -> Icons.Filled.Lyrics
    PluginCapability.PLAYLISTS -> Icons.Filled.PlaylistPlay
    PluginCapability.NOTIFICATIONS -> Icons.Filled.Notifications
    PluginCapability.BLUETOOTH -> Icons.Filled.Bluetooth
    PluginCapability.MEDIA_CONTROLS -> Icons.Filled.Extension
}
