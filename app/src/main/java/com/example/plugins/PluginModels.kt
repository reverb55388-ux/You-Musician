package com.example.plugins

enum class PluginCapability(val label: String) {
    AUDIO("Audio"),
    VIDEO("Video"),
    MUSIC_LIBRARY("Music Library"),
    METADATA("Metadata"),
    LYRICS("Lyrics"),
    PLAYLISTS("Playlists"),
    NOTIFICATIONS("Notifications"),
    BLUETOOTH("Bluetooth"),
    MEDIA_CONTROLS("Media Controls"),
    MEDIA_SOURCE("Media Source"),
}

enum class PluginPermissionRisk(val label: String) {
    LOW("Low"),
    MEDIUM("Standard"),
    SENSITIVE("Sensitive"),
}

enum class PluginPermission(val label: String, val description: String, val risk: PluginPermissionRisk) {
    AUDIO_EFFECTS("Audio Effects", "Apply EQ presets and gain hints to playback.", PluginPermissionRisk.LOW),
    VIDEO_ENHANCE("Video Preferences", "Adjust aspect ratio and playback speed presets.", PluginPermissionRisk.LOW),
    READ_LIBRARY("Read Library", "Read track, video, and image metadata from local library.", PluginPermissionRisk.MEDIUM),
    WRITE_METADATA("Edit Metadata", "Normalize tags (keeps unknown fields as Unknown).", PluginPermissionRisk.SENSITIVE),
    SHOW_LYRICS("Display Lyrics", "Format local/caption lyrics without external scraping.", PluginPermissionRisk.LOW),
    MANAGE_PLAYLISTS("Manage Playlists", "Create smart playlists from your existing media.", PluginPermissionRisk.SENSITIVE),
    POST_NOTIFICATIONS("Notifications", "Customize playback notification layout metadata.", PluginPermissionRisk.MEDIUM),
    BLUETOOTH_AUDIO("Bluetooth Audio", "Read Bluetooth headset connection preferences.", PluginPermissionRisk.MEDIUM),
    MEDIA_SESSION_CONTROLS("Media Controls", "Customize lock-screen and headset skip actions.", PluginPermissionRisk.MEDIUM),
    REMOTE_CHANNEL_PROXY("Telegram Channel Proxy", "Connect via your HTTPS backend proxy (no Bot Token in APK).", PluginPermissionRisk.SENSITIVE),
    GOOGLE_DRIVE_READ("Google Drive Read-Only", "Browse folders and stream audio/video via OAuth 2.0 (drive.readonly).", PluginPermissionRisk.SENSITIVE),
    YOUTUBE_DATA_READ("YouTube Data API v3", "Search public YouTube music metadata and open official YouTube/YouTube Music playback.", PluginPermissionRisk.MEDIUM),
    APPLE_MUSIC_CATALOG("Apple Music Catalog", "Browse MusicKit catalog metadata via Developer Token and open official Apple Music playback.", PluginPermissionRisk.SENSITIVE),
    SPOTIFY_API_PKCE("Spotify Web API (PKCE)", "Authorize via OAuth 2.0 PKCE for metadata/playlists and open official Spotify playback.", PluginPermissionRisk.SENSITIVE),
}

enum class PluginTrustLevel(val label: String) {
    FIRST_PARTY_VERIFIED("Verified Built-In"),
    DECLARATIVE_MANIFEST("Verified Declarative"),
    UNVERIFIED_BLOCKED("Blocked (Untrusted)"),
}

enum class PluginStatus(val label: String) {
    AVAILABLE("Available"),
    INSTALLED_DISABLED("Disabled"),
    ENABLED("Enabled"),
    UPDATE_AVAILABLE("Update Ready"),
    INCOMPATIBLE("Incompatible"),
    ERROR_ISOLATED("Isolated"),
}

data class DeviceProfile(
    val apiLevel: Int,
    val abis: List<String>,
    val isTablet: Boolean,
    val isLowRamDevice: Boolean,
    val hasBluetooth: Boolean,
    val manufacturer: String,
    val model: String,
    val appVersion: String,
) {
    val formFactorLabel: String
        get() = if (isTablet) "Tablet / Wide" else "Phone"
}

data class PluginCompatibilityResult(
    val compatible: Boolean,
    val reasons: List<String> = emptyList(),
)

data class PluginManifest(
    val id: String,
    val name: String,
    val author: String,
    val description: String,
    val version: String,
    val latestVersion: String = version,
    val minAppVersion: String = "1.0.0",
    val minApiLevel: Int = 26,
    val maxApiLevel: Int = 40,
    val supportedAbis: List<String> = emptyList(), // empty = universal
    val supportsPhone: Boolean = true,
    val supportsTablet: Boolean = true,
    val supportsLowRam: Boolean = true,
    val requiresBluetooth: Boolean = false,
    val capabilities: Set<PluginCapability>,
    val permissions: Set<PluginPermission>,
    val trustLevel: PluginTrustLevel = PluginTrustLevel.FIRST_PARTY_VERIFIED,
    val signatureSha256: String = "",
    val changelog: String = "Initial verified release.",
    val isBuiltInModule: Boolean = true,
)

data class PluginRecord(
    val manifest: PluginManifest,
    val isInstalled: Boolean,
    val isEnabled: Boolean,
    val installedVersion: String?,
    val grantedPermissions: Set<PluginPermission>,
    val status: PluginStatus,
    val compatibility: PluginCompatibilityResult,
    val failureCount: Int,
    val lastError: String?,
    val isDeclarativeExtension: Boolean,
    val updateAvailable: Boolean,
)

data class PluginOperationResult(
    val ok: Boolean,
    val message: String,
    val pluginId: String = "",
)
