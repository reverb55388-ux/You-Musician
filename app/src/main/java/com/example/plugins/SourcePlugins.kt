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
    const val YOUTUBE_MUSIC_PLUGIN_ID = "source.youtube_music"
    const val APPLE_MUSIC_PLUGIN_ID = "source.apple_music"
    const val SPOTIFY_PLUGIN_ID = "source.spotify"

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
                description = "Connects one or more authorized Telegram channels via your secure HTTPS backend proxy for audio, video, voice, and image streaming.",
                version = "1.1.0",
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
                changelog = "v1.1.0: Added multi-channel configuration and guided private channel setup.",
            ),
        )

        override fun onHealthCheck(context: PluginExecutionContext): Result<String> {
            return if (context.hasPermission(PluginPermission.REMOTE_CHANNEL_PROXY)) {
                Result.success("Ready for live Bot API verification in Connections > Telegram.")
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
                description = "Browse authorized folders (including YOU MUSICIAN folder finder) and stream audio/video directly via read-only OAuth 2.0.",
                version = "1.1.0",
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
                changelog = "v1.1.0: Added one-tap YOU MUSICIAN folder finder and scope ${GoogleDriveClient.SCOPE_DRIVE_READONLY}.",
            ),
        )

        override fun onHealthCheck(context: PluginExecutionContext): Result<String> {
            return if (context.hasPermission(PluginPermission.GOOGLE_DRIVE_READ)) {
                Result.success("Ready for OAuth 2.0 verification in Connections > Google Drive.")
            } else {
                Result.failure(IllegalStateException("Missing Google Drive Read-Only permission."))
            }
        }
    }

    class YouTubeMusicSourcePlugin : MediaSourcePluginApi {
        override val sourceId: String = TrackSource.YOUTUBE_MUSIC.name
        override val displayName: String = "YouTube Music (Data API v3)"
        override val supportsAudioStreaming: Boolean = false
        override val supportsVideoStreaming: Boolean = false
        override val supportsBackgroundPlayback: Boolean = false
        override val requiredScopesOrAuthLabel: String =
            "YouTube Data API v3 key (metadata only; official app playback handoff)"

        override val manifest: PluginManifest = sign(
            PluginManifest(
                id = YOUTUBE_MUSIC_PLUGIN_ID,
                name = "YouTube Music Discovery",
                author = "You Musician Core",
                description = "Uses official YouTube Data API v3 for music discovery/metadata and hands off playback to the official YouTube Music app (zero audio extraction).",
                version = "1.0.0",
                capabilities = setOf(
                    PluginCapability.MEDIA_SOURCE,
                    PluginCapability.MUSIC_LIBRARY,
                    PluginCapability.METADATA,
                ),
                permissions = setOf(
                    PluginPermission.YOUTUBE_DATA_READ,
                    PluginPermission.READ_LIBRARY,
                ),
                changelog = "Policy-compliant release using official YouTube Data API v3 and official app handoff.",
            ),
        )

        override fun onHealthCheck(context: PluginExecutionContext): Result<String> {
            return if (context.hasPermission(PluginPermission.YOUTUBE_DATA_READ)) {
                Result.success("Policy mode active: metadata discovery + official YouTube Music handoff.")
            } else {
                Result.failure(IllegalStateException("Missing YouTube Data API permission."))
            }
        }
    }

    class AppleMusicSourcePlugin : MediaSourcePluginApi {
        override val sourceId: String = TrackSource.APPLE_MUSIC.name
        override val displayName: String = "Apple Music (MusicKit REST)"
        override val supportsAudioStreaming: Boolean = false
        override val supportsVideoStreaming: Boolean = false
        override val supportsBackgroundPlayback: Boolean = false
        override val requiredScopesOrAuthLabel: String =
            "MusicKit Developer Token JWT (in-memory; official Apple Music handoff)"

        override val manifest: PluginManifest = sign(
            PluginManifest(
                id = APPLE_MUSIC_PLUGIN_ID,
                name = "Apple Music Catalog",
                author = "You Musician Core",
                description = "Browses official Apple Music API v1 catalog metadata via Developer Token and opens Apple Music for DRM-protected playback.",
                version = "1.0.0",
                capabilities = setOf(
                    PluginCapability.MEDIA_SOURCE,
                    PluginCapability.MUSIC_LIBRARY,
                    PluginCapability.METADATA,
                ),
                permissions = setOf(
                    PluginPermission.APPLE_MUSIC_CATALOG,
                    PluginPermission.READ_LIBRARY,
                ),
                changelog = "Official REST catalog release with honest Android SDK limitation notice.",
            ),
        )

        override fun onHealthCheck(context: PluginExecutionContext): Result<String> {
            return if (context.hasPermission(PluginPermission.APPLE_MUSIC_CATALOG)) {
                Result.success("Ready for MusicKit Developer Token check (official app handoff for playback).")
            } else {
                Result.failure(IllegalStateException("Missing Apple Music Catalog permission."))
            }
        }
    }

    class SpotifySourcePlugin : MediaSourcePluginApi {
        override val sourceId: String = TrackSource.SPOTIFY.name
        override val displayName: String = "Spotify (Web API + PKCE)"
        override val supportsAudioStreaming: Boolean = false
        override val supportsVideoStreaming: Boolean = false
        override val supportsBackgroundPlayback: Boolean = false
        override val requiredScopesOrAuthLabel: String =
            "Official Spotify OAuth 2.0 PKCE (Client ID only; zero Client Secret in APK)"

        override val manifest: PluginManifest = sign(
            PluginManifest(
                id = SPOTIFY_PLUGIN_ID,
                name = "Spotify Library & Discovery",
                author = "You Musician Core",
                description = "Connects via OAuth 2.0 PKCE to sync saved tracks and search metadata, then opens the official Spotify app for playback.",
                version = "1.0.0",
                capabilities = setOf(
                    PluginCapability.MEDIA_SOURCE,
                    PluginCapability.MUSIC_LIBRARY,
                    PluginCapability.METADATA,
                ),
                permissions = setOf(
                    PluginPermission.SPOTIFY_API_PKCE,
                    PluginPermission.READ_LIBRARY,
                ),
                changelog = "Official PKCE authorization flow with Premium/availability detection and app handoff.",
            ),
        )

        override fun onHealthCheck(context: PluginExecutionContext): Result<String> {
            return if (context.hasPermission(PluginPermission.SPOTIFY_API_PKCE)) {
                Result.success("Ready for Spotify PKCE authorization (official app handoff for playback).")
            } else {
                Result.failure(IllegalStateException("Missing Spotify Web API (PKCE) permission."))
            }
        }
    }
}
