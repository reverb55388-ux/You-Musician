package com.example.plugins

import com.example.data.model.TrackSource
import com.example.network.drive.GoogleDriveClient

/**
 * First-party verified Remote Media Source plugins.
 *
 * Each source maintains completely independent authentication, status, settings,
 * and failure isolation. If one source disconnects or is disabled, the other source
 * and the main YOU MUSICIAN player continue running normally.
 */
object SourcePlugins {

    const val TELEGRAM_PLUGIN_ID = "source.telegram_library"
    const val GOOGLE_DRIVE_PLUGIN_ID = "source.google_drive"

    private fun sign(manifest: PluginManifest): PluginManifest =
        manifest.copy(signatureSha256 = PluginSecurityVerifier.computeManifestSha256(manifest))

    class TelegramLibrarySourcePlugin : MediaSourcePluginApi {
        override val sourceId: String = TrackSource.TELEGRAM.name
        override val displayName: String = "Telegram Music Library"
        override val supportsAudioStreaming: Boolean = true
        override val supportsVideoStreaming: Boolean = true
        override val supportsBackgroundPlayback: Boolean = true
        override val requiredScopesOrAuthLabel: String =
            "HTTPS backend proxy + @YouMusician_bot Admin role (zero Bot Token in APK)"

        override val manifest: PluginManifest = sign(
            PluginManifest(
                id = TELEGRAM_PLUGIN_ID,
                name = "Telegram Music Library",
                author = "You Musician Core",
                description = "Connects to @YouMusicianLibrary via your secure HTTPS backend proxy for audio, video, voice, and image streaming.",
                version = "1.0.0",
                capabilities = setOf(
                    PluginCapability.MEDIA_SOURCE,
                    PluginCapability.MUSIC_LIBRARY,
                    PluginCapability.AUDIO,
                    PluginCapability.VIDEO,
                ),
                permissions = setOf(
                    PluginPermission.REMOTE_CHANNEL_PROXY,
                    PluginPermission.READ_LIBRARY,
                ),
                changelog = "Initial verified dual-source release for @YouMusicianLibrary.",
            ),
        )

        override fun onHealthCheck(context: PluginExecutionContext): Result<String> {
            return if (context.hasPermission(PluginPermission.REMOTE_CHANNEL_PROXY)) {
                Result.success("Ready for live Bot API verification in Sources > Telegram.")
            } else {
                Result.failure(IllegalStateException("Missing Telegram Channel Proxy permission."))
            }
        }
    }

    class GoogleDriveLibrarySourcePlugin : MediaSourcePluginApi {
        override val sourceId: String = TrackSource.GOOGLE_DRIVE.name
        override val displayName: String = "Google Drive Music Library"
        override val supportsAudioStreaming: Boolean = true
        override val supportsVideoStreaming: Boolean = true
        override val supportsBackgroundPlayback: Boolean = true
        override val requiredScopesOrAuthLabel: String =
            "Official Google OAuth 2.0 (drive.readonly + userinfo.email)"

        override val manifest: PluginManifest = sign(
            PluginManifest(
                id = GOOGLE_DRIVE_PLUGIN_ID,
                name = "Google Drive Music Library",
                author = "You Musician Core",
                description = "Browse authorized folders and stream audio/video directly from Google Drive using read-only OAuth 2.0 without copying files.",
                version = "1.0.0",
                capabilities = setOf(
                    PluginCapability.MEDIA_SOURCE,
                    PluginCapability.MUSIC_LIBRARY,
                    PluginCapability.AUDIO,
                    PluginCapability.VIDEO,
                ),
                permissions = setOf(
                    PluginPermission.GOOGLE_DRIVE_READ,
                    PluginPermission.READ_LIBRARY,
                ),
                changelog = "Official Drive API v3 streaming with scope ${GoogleDriveClient.SCOPE_DRIVE_READONLY}.",
            ),
        )

        override fun onHealthCheck(context: PluginExecutionContext): Result<String> {
            return if (context.hasPermission(PluginPermission.GOOGLE_DRIVE_READ)) {
                Result.success("Ready for OAuth 2.0 verification in Sources > Google Drive.")
            } else {
                Result.failure(IllegalStateException("Missing Google Drive Read-Only permission."))
            }
        }
    }
}
