package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Persisted installation, permission, version, and crash-isolation state for plugins.
 * Added non-destructively in Room migration v3 -> v4.
 */
@Entity(tableName = "installed_plugins")
data class InstalledPluginEntity(
    @PrimaryKey val pluginId: String,
    val installedVersion: String,
    val isEnabled: Boolean = true,
    val grantedPermissionsCsv: String = "",
    val isDeclarative: Boolean = false,
    val declarativeManifestJson: String = "",
    val signatureSha256: String = "",
    val installedAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val failureCount: Int = 0,
    val lastError: String? = null,
)

@Entity(tableName = "plugin_error_logs")
data class PluginErrorLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pluginId: String,
    val level: String, // INFO, WARN, ERROR, ISOLATED
    val operation: String,
    val message: String,
    val timestamp: Long = System.currentTimeMillis(),
)
