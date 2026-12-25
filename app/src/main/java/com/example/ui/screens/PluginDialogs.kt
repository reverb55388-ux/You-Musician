package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.plugins.PluginPermission
import com.example.plugins.PluginPermissionRisk
import com.example.plugins.PluginRecord

@Composable
fun PluginPermissionApprovalDialog(
    record: PluginRecord,
    onConfirm: (Set<PluginPermission>) -> Unit,
    onDismiss: () -> Unit,
) {
    val checked = remember(record.manifest.id) {
        mutableStateMapOf<PluginPermission, Boolean>().apply {
            record.manifest.permissions.forEach { put(it, true) }
        }
    }
    val allGranted = record.manifest.permissions.all { checked[it] == true }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Install ${record.manifest.name}") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = "Review the permissions requested by this verified plugin (${record.manifest.version}). You can disable or uninstall it anytime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                record.manifest.permissions.forEach { perm ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            Checkbox(
                                checked = checked[perm] == true,
                                onCheckedChange = { checked[perm] = it },
                                modifier = Modifier.testTag("perm_check_${perm.name.lowercase()}"),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(perm.label, style = MaterialTheme.typography.labelLarge)
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = perm.risk.label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (perm.risk == PluginPermissionRisk.SENSITIVE) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.secondary
                                        },
                                    )
                                }
                                Text(
                                    text = perm.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = allGranted,
                onClick = {
                    val granted = checked.filterValues { it }.keys.toSet()
                    onConfirm(granted)
                },
                modifier = Modifier.testTag("plugin_perm_confirm_btn"),
            ) {
                Text("Approve & Install")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun PluginDetailsDialog(
    record: PluginRecord,
    onRunHealthCheck: () -> Unit,
    onUpdate: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onUninstall: () -> Unit,
    onDismiss: () -> Unit,
) {
    val m = record.manifest
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (record.compatibility.compatible) Icons.Filled.VerifiedUser else Icons.Filled.Warning,
                contentDescription = null,
                tint = if (record.compatibility.compatible) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
            )
        },
        title = { Text(m.name) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Text(m.description, style = MaterialTheme.typography.bodySmall)
                DetailRow("Plugin ID", m.id)
                DetailRow("Author", m.author)
                DetailRow("Trust Level", m.trustLevel.label)
                DetailRow("Status", record.status.label)
                DetailRow("Version", record.installedVersion ?: m.version)
                if (record.updateAvailable) {
                    DetailRow("Latest Update", "v${m.latestVersion} (${m.changelog})")
                }
                DetailRow("Capabilities", m.capabilities.joinToString(", ") { it.label })
                DetailRow(
                    "Permissions",
                    if (m.permissions.isEmpty()) "None" else m.permissions.joinToString(", ") { it.label },
                )
                DetailRow("Compatibility", "API ${m.minApiLevel}+ • ${if (m.supportsTablet) "Phone & Tablet" else "Phone only"}")
                DetailRow("Low-RAM Safe", if (m.supportsLowRam) "Yes" else "No")
                if (m.requiresBluetooth) {
                    DetailRow("Hardware", "Requires Bluetooth")
                }
                if (m.signatureSha256.isNotBlank()) {
                    Text(
                        text = "SHA-256: ${m.signatureSha256.take(24)}…",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!record.compatibility.compatible) {
                    Text(
                        text = record.compatibility.reasons.joinToString("\n• ", prefix = "• "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (!record.lastError.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Last error (${record.failureCount}x): ${record.lastError}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
                if (record.isInstalled) {
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = onRunHealthCheck,
                        modifier = Modifier.fillMaxWidth().testTag("plugin_health_check_btn"),
                    ) {
                        Icon(Icons.Filled.HealthAndSafety, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Run Safe Health Check")
                    }
                    if (record.updateAvailable) {
                        Button(
                            onClick = onUpdate,
                            modifier = Modifier.fillMaxWidth().testTag("plugin_detail_update_btn"),
                        ) {
                            Text("Update to v${m.latestVersion}")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { onToggleEnabled(!record.isEnabled) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(if (record.isEnabled) "Disable" else "Enable")
                        }
                        TextButton(
                            onClick = {
                                onUninstall()
                                onDismiss()
                            },
                            modifier = Modifier.weight(1f).testTag("plugin_detail_uninstall_btn"),
                        ) {
                            Text("Uninstall", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
fun AddDeclarativePluginDialog(
    onSubmit: (String, (Boolean, String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    var jsonText by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Declarative Extension") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Paste a pure JSON plugin manifest. Executable files (.apk, .dex, .jar, .so) and insecure links are strictly blocked.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = jsonText,
                    onValueChange = {
                        jsonText = it
                        feedback = null
                        isError = false
                    },
                    label = { Text("Declarative Manifest JSON") },
                    placeholder = { Text("{\"id\":\"library.custom_shelf\",\"name\":\"Custom Shelf\",\"description\":\"...\",\"version\":\"1.0.0\",\"capabilities\":[\"MUSIC_LIBRARY\"]}") },
                    minLines = 5,
                    maxLines = 9,
                    modifier = Modifier.fillMaxWidth().testTag("declarative_plugin_json_input"),
                )
                feedback?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = jsonText.isNotBlank(),
                onClick = {
                    onSubmit(jsonText) { ok, msg ->
                        isError = !ok
                        feedback = msg
                        if (ok) onDismiss()
                    }
                },
                modifier = Modifier.testTag("declarative_plugin_submit_btn"),
            ) {
                Text("Verify & Install")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(104.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}
