package com.example.plugins

import com.example.data.model.EqualizerPreset
import com.example.data.model.MediaType
import com.example.data.model.MusicCategories
import com.example.data.model.TrackEntity

private fun signBuiltIn(manifest: PluginManifest): PluginManifest =
    manifest.copy(signatureSha256 = PluginSecurityVerifier.computeManifestSha256(manifest))

/**
 * First-party verified plugin modules spanning every core YOU MUSICIAN capability.
 * Zero dynamic code loading — compiled cleanly inside the app and isolated at runtime.
 */
object BuiltInPlugins {

    fun all(): List<YouMusicianPlugin> = listOf(
        SourcePlugins.TelegramLibrarySourcePlugin(),
        SourcePlugins.GoogleDriveLibrarySourcePlugin(),
        SourcePlugins.YouTubeMusicSourcePlugin(),
        SourcePlugins.AppleMusicSourcePlugin(),
        SourcePlugins.SpotifySourcePlugin(),
        StudioEqPlugin(),
        CinemaVideoPlugin(),
        SmartLibraryShelvesPlugin(),
        CleanMetadataTaggerPlugin(),
        SyncedLyricsCompanionPlugin(),
        SmartMixGeneratorPlugin(),
        RichMediaNotificationPlugin(),
        BluetoothHeadsetGuardPlugin(),
        QuickSeekControlsPlugin(),
    )

    class StudioEqPlugin : AudioPluginApi {
        override val manifest = signBuiltIn(
            PluginManifest(
                id = "audio.studio_eq",
                name = "Studio Acoustic EQ",
                author = "You Musician Core",
                description = "Recommends balanced EQ presets tailored to voice notes, acoustic, and vocal tracks.",
                version = "1.0.0",
                latestVersion = "1.1.0",
                capabilities = setOf(PluginCapability.AUDIO),
                permissions = setOf(PluginPermission.AUDIO_EFFECTS, PluginPermission.READ_LIBRARY),
                changelog = "v1.1.0: Improved voice note clarity preset mapping.",
            ),
        )

        override fun recommendedEqualizerPreset(track: TrackEntity, context: PluginExecutionContext): EqualizerPreset {
            if (!context.hasPermission(PluginPermission.AUDIO_EFFECTS)) return EqualizerPreset.FLAT
            return when {
                track.resolvedMediaType == MediaType.VOICE -> EqualizerPreset.VOCAL
                track.genre.contains("acoustic", ignoreCase = true) -> EqualizerPreset.ACOUSTIC
                track.genre.contains("bass", ignoreCase = true) || track.genre.contains("hip", ignoreCase = true) -> EqualizerPreset.BASS_BOOST
                else -> EqualizerPreset.STUDIO
            }
        }

        override fun supportedEnhancements(): List<String> =
            listOf("Vocal Clarity", "Acoustic Room", "Bass Punch", "Studio Warm")
    }

    class CinemaVideoPlugin : VideoPluginApi {
        override val manifest = signBuiltIn(
            PluginManifest(
                id = "video.cinema_player",
                name = "Cinema Video Companion",
                author = "You Musician Core",
                description = "Adds playback speed presets and smart resume behavior for music videos and clips.",
                version = "1.0.0",
                capabilities = setOf(PluginCapability.VIDEO),
                permissions = setOf(PluginPermission.VIDEO_ENHANCE, PluginPermission.READ_LIBRARY),
            ),
        )

        override fun supportedSpeedPresets(): List<Float> = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        override fun shouldAutoResume(track: TrackEntity): Boolean =
            track.resolvedMediaType.isVideoPlayable && track.lastPositionMs > 3_000L
    }

    class SmartLibraryShelvesPlugin : MusicLibraryPluginApi {
        override val manifest = signBuiltIn(
            PluginManifest(
                id = "library.smart_shelves",
                name = "Smart Library Shelves",
                author = "You Musician Core",
                description = "Builds dynamic shelves for Telegram media, unplayed items, and >20 MB channel links.",
                version = "1.0.0",
                capabilities = setOf(PluginCapability.MUSIC_LIBRARY),
                permissions = setOf(PluginPermission.READ_LIBRARY),
            ),
        )

        override fun availableShelves(): List<String> =
            listOf("From Telegram", "Unplayed Gems", "Open in Telegram (20MB+)")

        override fun filterShelf(shelfName: String, items: List<TrackEntity>): List<TrackEntity> = when (shelfName) {
            "From Telegram" -> items.filter { it.sourceType == "TELEGRAM" }
            "Unplayed Gems" -> items.filter { it.playCount == 0 && it.resolvedMediaType.isAudioPlayable }
            "Open in Telegram (20MB+)" -> items.filter { !it.downloadable }
            else -> emptyList()
        }
    }

    class CleanMetadataTaggerPlugin : MetadataPluginApi {
        override val manifest = signBuiltIn(
            PluginManifest(
                id = "metadata.clean_tagger",
                name = "Clean Metadata Tagger",
                author = "You Musician Core",
                description = "Cleans underscores and file extensions from filenames while keeping missing info as Unknown.",
                version = "1.0.0",
                capabilities = setOf(PluginCapability.METADATA),
                permissions = setOf(PluginPermission.READ_LIBRARY, PluginPermission.WRITE_METADATA),
            ),
        )

        override fun normalizeTitle(rawTitle: String, originalFilename: String): String {
            val cleaned = rawTitle.trim().ifBlank { originalFilename }
                .replace(Regex("\\.(mp3|m4a|flac|wav|ogg|opus|mp4|mkv|webm)$", RegexOption.IGNORE_CASE), "")
                .replace('_', ' ')
                .replace(Regex("\\s+"), " ")
                .trim()
            return cleaned.ifBlank { MusicCategories.UNKNOWN }
        }

        override fun normalizeTag(rawValue: String): String =
            rawValue.trim().replace(Regex("\\s+"), " ").ifBlank { MusicCategories.UNKNOWN }
    }

    class SyncedLyricsCompanionPlugin : LyricsPluginApi {
        private val lrcLineRegex = Regex("^\\[(\\d{1,2}):(\\d{2})(?:\\.(\\d{1,3}))?](.*)$")

        override val manifest = signBuiltIn(
            PluginManifest(
                id = "lyrics.local_lrc",
                name = "Synced Lyrics Companion",
                author = "You Musician Core",
                description = "Parses [mm:ss] LRC timestamps and plain captions locally without scraping external sites.",
                version = "1.0.0",
                latestVersion = "1.2.0",
                capabilities = setOf(PluginCapability.LYRICS),
                permissions = setOf(PluginPermission.SHOW_LYRICS, PluginPermission.READ_LIBRARY),
                changelog = "v1.2.0: Supports millisecond LRC timestamps cleanly.",
            ),
        )

        override fun parseLyrics(rawText: String): List<LyricsLine> {
            if (rawText.isBlank()) return emptyList()
            return rawText.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { line ->
                    val match = lrcLineRegex.matchEntire(line)
                    if (match != null) {
                        val min = match.groupValues[1].toLong()
                        val sec = match.groupValues[2].toLong()
                        val frac = match.groupValues[3].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
                        LyricsLine(min * 60_000L + sec * 1_000L + frac, match.groupValues[4].trim())
                    } else {
                        LyricsLine(null, line)
                    }
                }
                .toList()
        }
    }

    class SmartMixGeneratorPlugin : PlaylistPluginApi {
        override val manifest = signBuiltIn(
            PluginManifest(
                id = "playlist.smart_mixes",
                name = "Smart Mix Generator",
                author = "You Musician Core",
                description = "Suggests auto-curated Favorites, Voice Notes, and Music Videos mixes from your library.",
                version = "1.0.0",
                capabilities = setOf(PluginCapability.PLAYLISTS),
                permissions = setOf(PluginPermission.READ_LIBRARY, PluginPermission.MANAGE_PLAYLISTS),
            ),
        )

        override fun buildSmartPlaylists(items: List<TrackEntity>): List<SmartPlaylistDraft> = buildList {
            val favs = items.filter { it.isFavorite && it.resolvedMediaType.isAudioPlayable }
            if (favs.isNotEmpty()) {
                add(SmartPlaylistDraft("Favorites Mix", "Auto-generated from liked audio.", favs.map { it.id }))
            }
            val recent = items
                .filter { it.resolvedMediaType.isAudioPlayable }
                .sortedByDescending { if (it.uploadedAt > 0L) it.uploadedAt else it.addedAt }
                .take(25)
            if (recent.isNotEmpty()) {
                add(SmartPlaylistDraft("Fresh Channel Picks", "Latest synced songs & voice notes.", recent.map { it.id }))
            }
        }
    }

    class RichMediaNotificationPlugin : NotificationPluginApi {
        override val manifest = signBuiltIn(
            PluginManifest(
                id = "notify.rich_media",
                name = "Enhanced Media Notifications",
                author = "You Musician Core",
                description = "Formats source badge, language, and media type in lock-screen playback notifications.",
                version = "1.0.0",
                capabilities = setOf(PluginCapability.NOTIFICATIONS),
                permissions = setOf(PluginPermission.POST_NOTIFICATIONS, PluginPermission.READ_LIBRARY),
            ),
        )

        override fun formatSubtitle(track: TrackEntity): String = buildString {
            append(track.artist)
            if (track.language.isNotBlank() && track.language != MusicCategories.UNKNOWN) {
                append(" • ").append(track.language)
            }
            if (track.sourceType == "TELEGRAM") {
                append(" • TG")
            }
        }

        override fun showMediaTypeBadge(): Boolean = true
    }

    class BluetoothHeadsetGuardPlugin : BluetoothPluginApi {
        override val manifest = signBuiltIn(
            PluginManifest(
                id = "bluetooth.headset_guard",
                name = "Bluetooth Headset Guard",
                author = "You Musician Core",
                description = "Enforces safe auto-pause policies and OEM Bluetooth guidance on phones and tablets.",
                version = "1.0.0",
                requiresBluetooth = true,
                capabilities = setOf(PluginCapability.BLUETOOTH),
                permissions = setOf(PluginPermission.BLUETOOTH_AUDIO),
            ),
        )

        override fun pauseOnDisconnectDefault(): Boolean = true
        override fun deviceGuidance(manufacturer: String): String = when {
            manufacturer.contains("samsung", ignoreCase = true) ->
                "Galaxy Bluetooth: Keep You Musician set to Unrestricted battery for steady AVRCP controls."
            manufacturer.contains("xiaomi", ignoreCase = true) || manufacturer.contains("redmi", ignoreCase = true) ->
                "MIUI/HyperOS: Enable Autostart to keep headset play/pause buttons responsive."
            else -> "Allow background playback for reliable Bluetooth headset controls."
        }
    }

    class QuickSeekControlsPlugin : MediaControlsPluginApi {
        override val manifest = signBuiltIn(
            PluginManifest(
                id = "controls.quick_seek",
                name = "Pro Media Controls",
                author = "You Musician Core",
                description = "Configures lock-screen skip intervals and headset button actions for audio and voice notes.",
                version = "1.0.0",
                capabilities = setOf(PluginCapability.MEDIA_CONTROLS),
                permissions = setOf(PluginPermission.MEDIA_SESSION_CONTROLS),
            ),
        )

        override fun skipIntervalSeconds(): Int = 15
        override fun lockScreenActions(): List<String> = listOf("Previous", "Rewind 15s", "Play/Pause", "Forward 15s", "Next")
    }
}
