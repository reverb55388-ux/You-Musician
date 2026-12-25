package com.example.plugins

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/**
 * Security, version, compatibility, and zero-DCL verifier for YOU MUSICIAN plugins.
 *
 * Strictly enforces Google Play policy:
 * - No APK, DEX, JAR, or native .so loading.
 * - Declarative extensions are validated as pure JSON data with SHA-256 checksums.
 */
object PluginSecurityVerifier {

    private val SEMVER_REGEX = Regex("^(\\d+)\\.(\\d+)\\.(\\d+)$")
    private val ID_REGEX = Regex("^[a-z0-9][a-z0-9._-]{2,63}$")
    private val FORBIDDEN_CODE_MARKERS = listOf(
        ".dex",
        ".apk",
        ".jar",
        ".so",
        "dexclassloader",
        "pathclassloader",
        "system.load",
        "runtime.exec",
        "processbuilder",
        "javascript:",
        "eval(",
    )

    fun canonicalPayload(manifest: PluginManifest): String {
        val caps = manifest.capabilities.map { it.name }.sorted().joinToString(",")
        val perms = manifest.permissions.map { it.name }.sorted().joinToString(",")
        return listOf(
            manifest.id,
            manifest.version,
            manifest.minAppVersion,
            manifest.minApiLevel.toString(),
            manifest.maxApiLevel.toString(),
            caps,
            perms,
            manifest.isBuiltInModule.toString(),
        ).joinToString("|")
    }

    fun computeManifestSha256(manifest: PluginManifest): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonicalPayload(manifest).toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun verifySignature(manifest: PluginManifest): Boolean {
        if (manifest.trustLevel == PluginTrustLevel.UNVERIFIED_BLOCKED) return false
        if (manifest.signatureSha256.isBlank()) return false
        val expected = computeManifestSha256(manifest)
        return constantTimeEquals(expected, manifest.signatureSha256.lowercase())
    }

    fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }

    fun isValidSemver(version: String): Boolean = SEMVER_REGEX.matches(version.trim())

    /**
     * Returns negative if a < b, 0 if equal, positive if a > b.
     */
    fun compareSemver(a: String, b: String): Int {
        val ma = SEMVER_REGEX.matchEntire(a.trim()) ?: return 0
        val mb = SEMVER_REGEX.matchEntire(b.trim()) ?: return 0
        for (idx in 1..3) {
            val va = ma.groupValues[idx].toInt()
            val vb = mb.groupValues[idx].toInt()
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }

    fun isUpdateAvailable(installedVersion: String?, latestVersion: String): Boolean {
        if (installedVersion.isNullOrBlank()) return false
        if (!isValidSemver(installedVersion) || !isValidSemver(latestVersion)) return false
        return compareSemver(latestVersion, installedVersion) > 0
    }

    fun checkCompatibility(manifest: PluginManifest, device: DeviceProfile): PluginCompatibilityResult {
        val reasons = mutableListOf<String>()
        if (!ID_REGEX.matches(manifest.id)) {
            reasons.add("Invalid plugin identifier.")
        }
        if (!isValidSemver(manifest.version)) {
            reasons.add("Invalid semantic version '${manifest.version}'.")
        }
        if (device.apiLevel < manifest.minApiLevel) {
            reasons.add("Requires Android API ${manifest.minApiLevel}+ (device is API ${device.apiLevel}).")
        }
        if (device.apiLevel > manifest.maxApiLevel) {
            reasons.add("Maximum supported API is ${manifest.maxApiLevel} (device is API ${device.apiLevel}).")
        }
        if (isValidSemver(device.appVersion) &&
            isValidSemver(manifest.minAppVersion) &&
            compareSemver(device.appVersion, manifest.minAppVersion) < 0
        ) {
            reasons.add("Requires You Musician v${manifest.minAppVersion}+ (current v${device.appVersion}).")
        }
        if (manifest.supportedAbis.isNotEmpty() &&
            device.abis.isNotEmpty() &&
            manifest.supportedAbis.none { req -> device.abis.any { it.equals(req, ignoreCase = true) } }
        ) {
            reasons.add("No matching CPU ABI (requires ${manifest.supportedAbis.joinToString("/")}).")
        }
        if (device.isTablet && !manifest.supportsTablet) {
            reasons.add("Not compatible with tablet/wide form factor.")
        }
        if (!device.isTablet && !manifest.supportsPhone) {
            reasons.add("Not compatible with handheld phone form factor.")
        }
        if (device.isLowRamDevice && !manifest.supportsLowRam) {
            reasons.add("Disabled on low-RAM devices for stability.")
        }
        if (manifest.requiresBluetooth && !device.hasBluetooth) {
            reasons.add("Requires Bluetooth hardware support.")
        }
        return PluginCompatibilityResult(compatible = reasons.isEmpty(), reasons = reasons)
    }

    fun hasAllPermissions(manifest: PluginManifest, granted: Set<PluginPermission>): Boolean =
        granted.containsAll(manifest.permissions)

    /**
     * Parses and strictly validates a declarative JSON plugin manifest.
     * Blocks any attempt to supply executable code, DEX/APK/JAR/SO references, or untrusted URLs.
     */
    fun parseAndVerifyDeclarativeJson(rawJson: String): Result<PluginManifest> = runCatching {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "Paste a declarative JSON plugin manifest." }
        require(trimmed.length <= 16_384) { "Plugin manifest exceeds 16 KB limit." }

        val lowered = trimmed.lowercase()
        val forbidden = FORBIDDEN_CODE_MARKERS.firstOrNull { lowered.contains(it) }
        require(forbidden == null) {
            "Rejected for security: executable code or untrusted binary reference ('$forbidden') is forbidden."
        }
        require(!lowered.contains("http://")) {
            "Rejected for security: insecure http:// references are not permitted."
        }

        val obj = JSONObject(trimmed)
        val id = obj.optString("id").trim()
        require(ID_REGEX.matches(id)) { "Invalid plugin id '$id' (use lowercase letters, digits, ., _, -)." }
        val name = obj.optString("name").trim()
        require(name.length in 3..64) { "Plugin name must be 3–64 characters." }
        val author = obj.optString("author", "Community Developer").trim().ifBlank { "Community Developer" }
        val description = obj.optString("description").trim()
        require(description.isNotBlank()) { "Plugin description is required." }
        val version = obj.optString("version").trim()
        require(isValidSemver(version)) { "Plugin version must follow semver (e.g. 1.0.0)." }
        val latestVersion = obj.optString("latestVersion", version).trim().ifBlank { version }
        val minAppVersion = obj.optString("minAppVersion", "1.0.0").trim().ifBlank { "1.0.0" }
        val minApi = obj.optInt("minApiLevel", 26).coerceAtLeast(26)
        val maxApi = obj.optInt("maxApiLevel", 40).coerceAtLeast(minApi)

        val caps = parseCapabilities(obj.optJSONArray("capabilities"))
        require(caps.isNotEmpty()) { "At least one valid capability is required." }
        val perms = parsePermissions(obj.optJSONArray("permissions"))
        val abis = parseStringList(obj.optJSONArray("supportedAbis"))

        val unsigned = PluginManifest(
            id = id,
            name = name,
            author = author,
            description = description,
            version = version,
            latestVersion = latestVersion,
            minAppVersion = minAppVersion,
            minApiLevel = minApi,
            maxApiLevel = maxApi,
            supportedAbis = abis,
            supportsPhone = obj.optBoolean("supportsPhone", true),
            supportsTablet = obj.optBoolean("supportsTablet", true),
            supportsLowRam = obj.optBoolean("supportsLowRam", true),
            requiresBluetooth = obj.optBoolean("requiresBluetooth", false),
            capabilities = caps,
            permissions = perms,
            trustLevel = PluginTrustLevel.DECLARATIVE_MANIFEST,
            changelog = obj.optString("changelog", "Declarative JSON extension."),
            isBuiltInModule = false,
        )
        val computedHash = computeManifestSha256(unsigned)
        val suppliedHash = obj.optString("signatureSha256").trim().lowercase()
        if (suppliedHash.isNotEmpty()) {
            require(constantTimeEquals(computedHash, suppliedHash)) {
                "Manifest SHA-256 verification failed: checksum mismatch."
            }
        }
        unsigned.copy(signatureSha256 = computedHash)
    }

    private fun parseCapabilities(arr: JSONArray?): Set<PluginCapability> {
        if (arr == null) return emptySet()
        val out = linkedSetOf<PluginCapability>()
        for (i in 0 until arr.length()) {
            val raw = arr.optString(i).trim().uppercase()
            PluginCapability.entries.firstOrNull { it.name == raw }?.let(out::add)
        }
        return out
    }

    private fun parsePermissions(arr: JSONArray?): Set<PluginPermission> {
        if (arr == null) return emptySet()
        val out = linkedSetOf<PluginPermission>()
        for (i in 0 until arr.length()) {
            val raw = arr.optString(i).trim().uppercase()
            PluginPermission.entries.firstOrNull { it.name == raw }?.let(out::add)
        }
        return out
    }

    private fun parseStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optString(it).trim().takeIf(String::isNotEmpty) }
    }
}
