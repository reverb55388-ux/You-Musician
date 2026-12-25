package com.example.plugins

import com.example.data.local.YouMusicianDao
import com.example.data.model.InstalledPluginEntity
import com.example.data.model.PluginErrorLogEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Central Plugin Manager for YOU MUSICIAN.
 *
 * Guarantees:
 * - Zero dynamic code loading (no APK/DEX/JAR/SO execution).
 * - Manifest SHA-256 signature, semver, permission, and device compatibility checks.
 * - Full lifecycle: Install, Enable, Disable, Update, Uninstall.
 * - Failure isolation: a crashing plugin is caught, logged, and auto-isolated after
 *   MAX_CONSECUTIVE_FAILURES so the main app never breaks.
 */
class PluginManager(
    private val dao: YouMusicianDao,
    private val deviceProfile: DeviceProfile,
    builtInPlugins: List<YouMusicianPlugin> = BuiltInPlugins.all(),
) {
    private val pluginRegistry: MutableMap<String, YouMusicianPlugin> =
        builtInPlugins.associateBy { it.manifest.id }.toMutableMap()

    val errorLogs: Flow<List<PluginErrorLogEntity>> = dao.observePluginErrorLogs()

    val pluginRecords: Flow<List<PluginRecord>> = dao.observeInstalledPlugins().map { installedRows ->
        buildRecords(installedRows)
    }

    /**
     * Allows future developers (or unit tests) to register additional compiled plugin modules
     * without modifying PluginManager or rebuilding core playback/library screens.
     */
    fun registerModule(plugin: YouMusicianPlugin): Result<Unit> = runCatching {
        require(PluginSecurityVerifier.verifySignature(plugin.manifest)) {
            "Plugin '${plugin.manifest.id}' failed SHA-256 manifest verification."
        }
        pluginRegistry[plugin.manifest.id] = plugin
    }

    suspend fun getPluginRecordsSnapshot(): List<PluginRecord> {
        val installed = mutableListOf<InstalledPluginEntity>()
        pluginRegistry.keys.forEach { id ->
            dao.getInstalledPlugin(id)?.let(installed::add)
        }
        return buildRecords(installed)
    }

    suspend fun isPluginEnabled(pluginId: String): Boolean {
        val row = dao.getInstalledPlugin(pluginId) ?: return false
        return row.isEnabled && row.failureCount < MAX_CONSECUTIVE_FAILURES
    }

    private fun buildRecords(installedRows: List<InstalledPluginEntity>): List<PluginRecord> {
        val installedMap = installedRows.associateBy { it.pluginId }
        val records = mutableListOf<PluginRecord>()

        // Built-in & registered modules
        pluginRegistry.values.forEach { plugin ->
            val manifest = plugin.manifest
            val row = installedMap[manifest.id]
            val compat = PluginSecurityVerifier.checkCompatibility(manifest, deviceProfile)
            val granted = parsePermissionsCsv(row?.grantedPermissionsCsv)
            val updateAvailable = row != null &&
                PluginSecurityVerifier.isUpdateAvailable(row.installedVersion, manifest.latestVersion)
            val status = computeStatus(row, compat, updateAvailable)

            records.add(
                PluginRecord(
                    manifest = manifest,
                    isInstalled = row != null,
                    isEnabled = row?.isEnabled == true && row.failureCount < MAX_CONSECUTIVE_FAILURES,
                    installedVersion = row?.installedVersion,
                    grantedPermissions = granted,
                    status = status,
                    compatibility = compat,
                    failureCount = row?.failureCount ?: 0,
                    lastError = row?.lastError,
                    isDeclarativeExtension = false,
                    updateAvailable = updateAvailable,
                ),
            )
        }

        // Verified declarative JSON extensions stored in Room
        installedRows.filter { it.isDeclarative && it.pluginId !in pluginRegistry }.forEach { row ->
            val parsed = PluginSecurityVerifier.parseAndVerifyDeclarativeJson(row.declarativeManifestJson)
            val manifest = parsed.getOrElse { err ->
                records.add(
                    PluginRecord(
                        manifest = PluginManifest(
                            id = row.pluginId,
                            name = row.pluginId,
                            author = "Unknown",
                            description = "Corrupted declarative manifest isolated for safety.",
                            version = row.installedVersion,
                            capabilities = setOf(PluginCapability.METADATA),
                            permissions = emptySet(),
                            trustLevel = PluginTrustLevel.UNVERIFIED_BLOCKED,
                            signatureSha256 = row.signatureSha256,
                            isBuiltInModule = false,
                        ),
                        isInstalled = true,
                        isEnabled = false,
                        installedVersion = row.installedVersion,
                        grantedPermissions = emptySet(),
                        status = PluginStatus.ERROR_ISOLATED,
                        compatibility = PluginCompatibilityResult(false, listOf(err.message ?: "Invalid manifest")),
                        failureCount = row.failureCount.coerceAtLeast(MAX_CONSECUTIVE_FAILURES),
                        lastError = err.message ?: "Manifest verification failed.",
                        isDeclarativeExtension = true,
                        updateAvailable = false,
                    ),
                )
                return@forEach
            }
            val compat = PluginSecurityVerifier.checkCompatibility(manifest, deviceProfile)
            val granted = parsePermissionsCsv(row.grantedPermissionsCsv)
            val updateAvailable = PluginSecurityVerifier.isUpdateAvailable(row.installedVersion, manifest.latestVersion)
            records.add(
                PluginRecord(
                    manifest = manifest,
                    isInstalled = true,
                    isEnabled = row.isEnabled && row.failureCount < MAX_CONSECUTIVE_FAILURES,
                    installedVersion = row.installedVersion,
                    grantedPermissions = granted,
                    status = computeStatus(row, compat, updateAvailable),
                    compatibility = compat,
                    failureCount = row.failureCount,
                    lastError = row.lastError,
                    isDeclarativeExtension = true,
                    updateAvailable = updateAvailable,
                ),
            )
        }

        return records.sortedWith(
            compareByDescending<PluginRecord> { it.isEnabled }
                .thenByDescending { it.isInstalled }
                .thenBy { it.manifest.name },
        )
    }

    private fun computeStatus(
        row: InstalledPluginEntity?,
        compat: PluginCompatibilityResult,
        updateAvailable: Boolean,
    ): PluginStatus = when {
        !compat.compatible -> PluginStatus.INCOMPATIBLE
        row == null -> PluginStatus.AVAILABLE
        row.failureCount >= MAX_CONSECUTIVE_FAILURES -> PluginStatus.ERROR_ISOLATED
        updateAvailable -> PluginStatus.UPDATE_AVAILABLE
        row.isEnabled -> PluginStatus.ENABLED
        else -> PluginStatus.INSTALLED_DISABLED
    }

    suspend fun installPlugin(
        pluginId: String,
        grantedPermissions: Set<PluginPermission>,
    ): PluginOperationResult {
        val plugin = pluginRegistry[pluginId]
            ?: return failAndLog(pluginId, "INSTALL", "Plugin '$pluginId' not found in verified registry.")
        val manifest = plugin.manifest

        if (!PluginSecurityVerifier.verifySignature(manifest)) {
            return failAndLog(pluginId, "INSTALL", "Signature verification failed for '${manifest.name}'.")
        }
        val compat = PluginSecurityVerifier.checkCompatibility(manifest, deviceProfile)
        if (!compat.compatible) {
            return failAndLog(pluginId, "INSTALL", compat.reasons.joinToString(" "))
        }
        if (!PluginSecurityVerifier.hasAllPermissions(manifest, grantedPermissions)) {
            return failAndLog(pluginId, "INSTALL", "Required plugin permissions were not granted.")
        }

        val now = System.currentTimeMillis()
        val ctx = PluginExecutionContext(deviceProfile, grantedPermissions)
        val initError = runCatching { plugin.onInitialize(ctx) }.fold(
            onSuccess = { inner -> inner.exceptionOrNull() },
            onFailure = { it },
        )
        if (initError != null) {
            return failAndLog(pluginId, "INSTALL", "Initialization failed safely: ${initError.message}")
        }

        dao.upsertInstalledPlugin(
            InstalledPluginEntity(
                pluginId = manifest.id,
                installedVersion = manifest.version,
                isEnabled = true,
                grantedPermissionsCsv = grantedPermissions.joinToString(",") { it.name },
                isDeclarative = false,
                signatureSha256 = manifest.signatureSha256,
                installedAt = now,
                updatedAt = now,
                failureCount = 0,
                lastError = null,
            ),
        )
        log(pluginId, "INFO", "INSTALL", "Installed & enabled ${manifest.name} v${manifest.version}.")
        return PluginOperationResult(true, "${manifest.name} installed and enabled.", pluginId)
    }

    suspend fun installDeclarativeExtension(
        rawJson: String,
        grantedPermissions: Set<PluginPermission>,
    ): PluginOperationResult {
        val manifest = PluginSecurityVerifier.parseAndVerifyDeclarativeJson(rawJson).getOrElse { err ->
            val msg = err.message ?: "Rejected invalid declarative plugin JSON."
            log("declarative.rejected", "WARN", "VERIFY", msg)
            return PluginOperationResult(false, msg)
        }
        val compat = PluginSecurityVerifier.checkCompatibility(manifest, deviceProfile)
        if (!compat.compatible) {
            return failAndLog(manifest.id, "INSTALL", compat.reasons.joinToString(" "))
        }
        val effectivePermissions = if (grantedPermissions.isEmpty()) manifest.permissions else grantedPermissions
        if (!PluginSecurityVerifier.hasAllPermissions(manifest, effectivePermissions)) {
            return failAndLog(manifest.id, "INSTALL", "Required permissions were not granted.")
        }
        val now = System.currentTimeMillis()
        dao.upsertInstalledPlugin(
            InstalledPluginEntity(
                pluginId = manifest.id,
                installedVersion = manifest.version,
                isEnabled = true,
                grantedPermissionsCsv = effectivePermissions.joinToString(",") { it.name },
                isDeclarative = true,
                declarativeManifestJson = rawJson.trim(),
                signatureSha256 = manifest.signatureSha256,
                installedAt = now,
                updatedAt = now,
                failureCount = 0,
                lastError = null,
            ),
        )
        log(manifest.id, "INFO", "INSTALL", "Verified declarative extension '${manifest.name}' v${manifest.version} installed.")
        return PluginOperationResult(true, "Verified extension '${manifest.name}' installed.", manifest.id)
    }

    suspend fun setPluginEnabled(pluginId: String, enabled: Boolean): PluginOperationResult {
        val row = dao.getInstalledPlugin(pluginId)
            ?: return failAndLog(pluginId, if (enabled) "ENABLE" else "DISABLE", "Plugin is not installed.")
        val plugin = pluginRegistry[pluginId]

        if (enabled && plugin != null) {
            if (!PluginSecurityVerifier.verifySignature(plugin.manifest)) {
                return failAndLog(pluginId, "ENABLE", "Security check failed: signature mismatch.")
            }
            val compat = PluginSecurityVerifier.checkCompatibility(plugin.manifest, deviceProfile)
            if (!compat.compatible) {
                return failAndLog(pluginId, "ENABLE", compat.reasons.joinToString(" "))
            }
            val granted = parsePermissionsCsv(row.grantedPermissionsCsv)
            if (!PluginSecurityVerifier.hasAllPermissions(plugin.manifest, granted)) {
                return failAndLog(pluginId, "ENABLE", "Missing required permissions.")
            }
            val initResult = runCatching {
                plugin.onInitialize(PluginExecutionContext(deviceProfile, granted))
            }.fold(onSuccess = { it }, onFailure = { Result.failure(it) })
            if (initResult.isFailure) {
                return recordPluginFailure(pluginId, "ENABLE", initResult.exceptionOrNull()?.message ?: "Init failed")
            }
        } else if (!enabled && plugin != null) {
            runCatching { plugin.onShutdown() }
        }

        dao.upsertInstalledPlugin(
            row.copy(
                isEnabled = enabled,
                failureCount = if (enabled) 0 else row.failureCount,
                lastError = if (enabled) null else row.lastError,
                updatedAt = System.currentTimeMillis(),
            ),
        )
        log(pluginId, "INFO", if (enabled) "ENABLE" else "DISABLE", if (enabled) "Plugin enabled." else "Plugin disabled.")
        return PluginOperationResult(true, if (enabled) "Plugin enabled." else "Plugin disabled.", pluginId)
    }

    suspend fun updatePlugin(pluginId: String): PluginOperationResult {
        val row = dao.getInstalledPlugin(pluginId)
            ?: return failAndLog(pluginId, "UPDATE", "Plugin is not installed.")
        val plugin = pluginRegistry[pluginId]
            ?: return failAndLog(pluginId, "UPDATE", "No update package available for declarative extension.")
        val manifest = plugin.manifest
        if (!PluginSecurityVerifier.verifySignature(manifest)) {
            return failAndLog(pluginId, "UPDATE", "Update rejected: invalid manifest signature.")
        }
        if (!PluginSecurityVerifier.isUpdateAvailable(row.installedVersion, manifest.latestVersion)) {
            return PluginOperationResult(true, "${manifest.name} is already up to date.", pluginId)
        }
        val compat = PluginSecurityVerifier.checkCompatibility(manifest, deviceProfile)
        if (!compat.compatible) {
            return failAndLog(pluginId, "UPDATE", compat.reasons.joinToString(" "))
        }
        dao.upsertInstalledPlugin(
            row.copy(
                installedVersion = manifest.latestVersion,
                signatureSha256 = manifest.signatureSha256,
                failureCount = 0,
                lastError = null,
                updatedAt = System.currentTimeMillis(),
            ),
        )
        log(pluginId, "INFO", "UPDATE", "Updated ${manifest.name} from v${row.installedVersion} to v${manifest.latestVersion}.")
        return PluginOperationResult(true, "Updated ${manifest.name} to v${manifest.latestVersion}.", pluginId)
    }

    suspend fun uninstallPlugin(pluginId: String): PluginOperationResult {
        val row = dao.getInstalledPlugin(pluginId)
            ?: return PluginOperationResult(true, "Plugin was already uninstalled.", pluginId)
        pluginRegistry[pluginId]?.let { plugin -> runCatching { plugin.onShutdown() } }
        dao.deleteInstalledPlugin(pluginId)
        log(pluginId, "INFO", "UNINSTALL", "Uninstalled plugin v${row.installedVersion}.")
        return PluginOperationResult(true, "Plugin uninstalled safely.", pluginId)
    }

    suspend fun runHealthCheck(pluginId: String): PluginOperationResult {
        val plugin = pluginRegistry[pluginId]
            ?: return failAndLog(pluginId, "HEALTH", "Declarative manifest validated locally.")
        val row = dao.getInstalledPlugin(pluginId)
            ?: return failAndLog(pluginId, "HEALTH", "Install the plugin before running a health check.")
        val granted = parsePermissionsCsv(row.grantedPermissionsCsv)
        val outcome = runPluginSafely(pluginId, "HEALTH") {
            plugin.onHealthCheck(PluginExecutionContext(deviceProfile, granted)).getOrThrow()
        }
        return outcome.fold(
            onSuccess = { msg -> PluginOperationResult(true, "Check passed: $msg", pluginId) },
            onFailure = { err -> PluginOperationResult(false, "Isolated failure: ${err.message}", pluginId) },
        )
    }

    /**
     * Sandboxed execution wrapper: catches any Throwable thrown by a plugin, logs it,
     * increments failureCount, and auto-isolates the plugin after MAX_CONSECUTIVE_FAILURES.
     * Ensures a faulty plugin can NEVER crash YOU MUSICIAN.
     */
    suspend fun <T> runPluginSafely(
        pluginId: String,
        operation: String,
        block: () -> T,
    ): Result<T> {
        return try {
            Result.success(block())
        } catch (t: Throwable) {
            recordPluginFailure(pluginId, operation, t.message ?: t::class.simpleName.orEmpty())
            Result.failure(t)
        }
    }

    suspend fun recordPluginFailure(pluginId: String, operation: String, errorMessage: String): PluginOperationResult {
        val safeMsg = errorMessage.ifBlank { "Unexpected plugin error" }.take(240)
        val row = dao.getInstalledPlugin(pluginId)
        val nextCount = (row?.failureCount ?: 0) + 1
        val shouldIsolate = nextCount >= MAX_CONSECUTIVE_FAILURES
        if (row != null) {
            dao.upsertInstalledPlugin(
                row.copy(
                    isEnabled = if (shouldIsolate) false else row.isEnabled,
                    failureCount = nextCount,
                    lastError = safeMsg,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
        if (shouldIsolate) {
            pluginRegistry[pluginId]?.let { runCatching { it.onShutdown() } }
            log(pluginId, "ISOLATED", operation, "Auto-isolated after $nextCount failure(s): $safeMsg")
            return PluginOperationResult(false, "Plugin auto-isolated to protect app stability: $safeMsg", pluginId)
        }
        log(pluginId, "ERROR", operation, safeMsg)
        return PluginOperationResult(false, "Plugin error captured safely: $safeMsg", pluginId)
    }

    suspend fun clearLogs() {
        dao.clearPluginErrorLogs()
    }

    private suspend fun failAndLog(pluginId: String, operation: String, message: String): PluginOperationResult {
        log(pluginId, "WARN", operation, message)
        return PluginOperationResult(false, message, pluginId)
    }

    private suspend fun log(pluginId: String, level: String, operation: String, message: String) {
        dao.insertPluginErrorLog(
            PluginErrorLogEntity(
                pluginId = pluginId,
                level = level,
                operation = operation,
                message = message.take(280),
            ),
        )
    }

    private fun parsePermissionsCsv(csv: String?): Set<PluginPermission> {
        if (csv.isNullOrBlank()) return emptySet()
        return csv.split(",")
            .mapNotNull { token -> PluginPermission.entries.firstOrNull { it.name == token.trim() } }
            .toSet()
    }

    companion object {
        const val MAX_CONSECUTIVE_FAILURES = 2
    }
}
