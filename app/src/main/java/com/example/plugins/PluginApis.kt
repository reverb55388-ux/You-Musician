package com.example.plugins

import com.example.data.model.EqualizerPreset
import com.example.data.model.TrackEntity

/**
 * Execution context passed to plugins with explicit permission inspection.
 * Plugins never receive raw Telegram bot tokens, database handles, or class loaders.
 */
data class PluginExecutionContext(
    val deviceProfile: DeviceProfile,
    val grantedPermissions: Set<PluginPermission>,
) {
    fun hasPermission(permission: PluginPermission): Boolean = permission in grantedPermissions
}

/**
 * Base contract for all YOU MUSICIAN plugins.
 * Future developers implement YouMusicianPlugin plus one or more capability APIs below.
 */
interface YouMusicianPlugin {
    val manifest: PluginManifest

    fun onInitialize(context: PluginExecutionContext): Result<Unit> = Result.success(Unit)
    fun onHealthCheck(context: PluginExecutionContext): Result<String> = Result.success("Healthy")
    fun onShutdown() = Unit
}

interface AudioPluginApi : YouMusicianPlugin {
    fun recommendedEqualizerPreset(track: TrackEntity, context: PluginExecutionContext): EqualizerPreset
    fun supportedEnhancements(): List<String>
}

interface VideoPluginApi : YouMusicianPlugin {
    fun supportedSpeedPresets(): List<Float>
    fun shouldAutoResume(track: TrackEntity): Boolean
}

interface MusicLibraryPluginApi : YouMusicianPlugin {
    fun filterShelf(shelfName: String, items: List<TrackEntity>): List<TrackEntity>
    fun availableShelves(): List<String>
}

interface MetadataPluginApi : YouMusicianPlugin {
    /**
     * Normalizes existing metadata strings without inventing artist/album/country facts.
     */
    fun normalizeTitle(rawTitle: String, originalFilename: String): String
    fun normalizeTag(rawValue: String): String
}

data class LyricsLine(val timestampMs: Long?, val text: String)

interface LyricsPluginApi : YouMusicianPlugin {
    /**
     * Parses LRC timestamps or plain text captions honestly. Returns empty list when unavailable.
     */
    fun parseLyrics(rawText: String): List<LyricsLine>
}

data class SmartPlaylistDraft(val name: String, val description: String, val trackIds: List<Long>)

interface PlaylistPluginApi : YouMusicianPlugin {
    fun buildSmartPlaylists(items: List<TrackEntity>): List<SmartPlaylistDraft>
}

interface NotificationPluginApi : YouMusicianPlugin {
    fun formatSubtitle(track: TrackEntity): String
    fun showMediaTypeBadge(): Boolean
}

interface BluetoothPluginApi : YouMusicianPlugin {
    fun pauseOnDisconnectDefault(): Boolean
    fun deviceGuidance(manufacturer: String): String
}

interface MediaControlsPluginApi : YouMusicianPlugin {
    fun skipIntervalSeconds(): Int
    fun lockScreenActions(): List<String>
}

interface MediaSourcePluginApi : YouMusicianPlugin {
    val sourceId: String
    val displayName: String
    val supportsAudioStreaming: Boolean
    val supportsVideoStreaming: Boolean
    val supportsBackgroundPlayback: Boolean
    val requiredScopesOrAuthLabel: String
}

