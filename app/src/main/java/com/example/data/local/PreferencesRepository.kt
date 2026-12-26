package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AudioQuality
import com.example.data.model.EqualizerPreset
import com.example.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.youMusicianDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "you_musician_prefs",
)

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val backendBaseUrl: String = "",
    val backendClientKey: String = "",
    val telegramChannelInviteUrl: String = DEFAULT_CHANNEL_INVITE,
    val audioQuality: AudioQuality = AudioQuality.AUTO,
    val equalizerPreset: EqualizerPreset = EqualizerPreset.FLAT,
    val skipDuplicatesOnImport: Boolean = true,
    val lastTrackId: Long = -1L,
    val lastPositionMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    // Non-sensitive Google Drive metadata only. Access tokens live strictly in memory.
    val driveAccountEmail: String = "",
    val driveAccountName: String = "",
    val driveSelectedFolderId: String = DEFAULT_DRIVE_FOLDER_ID,
    val driveSelectedFolderName: String = DEFAULT_DRIVE_FOLDER_NAME,
    val driveLastSyncedAt: String = "",
    // Non-sensitive service configuration & display metadata only (OAuth tokens stay strictly in memory)
    val youtubeApiKey: String = "",
    val youtubeChannelOrQueryHint: String = "",
    val youtubeLastSyncedAt: String = "",
    val appleMusicStorefront: String = DEFAULT_APPLE_STOREFRONT,
    val appleMusicLastSyncedAt: String = "",
    val spotifyClientId: String = "",
    val spotifyAccountDisplayName: String = "",
    val spotifyAccountProduct: String = "",
    val spotifyLastSyncedAt: String = "",
) {
    companion object {
        const val DEFAULT_CHANNEL_INVITE = "https://t.me/YouMusicianLibrary"
        const val DEFAULT_DRIVE_FOLDER_ID = "root"
        const val DEFAULT_DRIVE_FOLDER_NAME = "My Drive"
        const val DEFAULT_APPLE_STOREFRONT = "us"
    }
}

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val BACKEND_BASE_URL = stringPreferencesKey("backend_base_url")
        val BACKEND_CLIENT_KEY = stringPreferencesKey("backend_client_key")
        val TELEGRAM_INVITE_URL = stringPreferencesKey("telegram_invite_url")
        val AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val SKIP_DUPLICATES = booleanPreferencesKey("skip_duplicates_on_import")
        val LAST_TRACK_ID = longPreferencesKey("last_track_id")
        val LAST_POSITION_MS = longPreferencesKey("last_position_ms")
        val SHUFFLE_ENABLED = booleanPreferencesKey("shuffle_enabled")
        val DRIVE_ACCOUNT_EMAIL = stringPreferencesKey("drive_account_email")
        val DRIVE_ACCOUNT_NAME = stringPreferencesKey("drive_account_name")
        val DRIVE_FOLDER_ID = stringPreferencesKey("drive_selected_folder_id")
        val DRIVE_FOLDER_NAME = stringPreferencesKey("drive_selected_folder_name")
        val DRIVE_LAST_SYNCED_AT = stringPreferencesKey("drive_last_synced_at")
        val YOUTUBE_API_KEY = stringPreferencesKey("youtube_api_key")
        val YOUTUBE_HINT = stringPreferencesKey("youtube_query_hint")
        val YOUTUBE_LAST_SYNCED_AT = stringPreferencesKey("youtube_last_synced_at")
        val APPLE_STOREFRONT = stringPreferencesKey("apple_music_storefront")
        val APPLE_LAST_SYNCED_AT = stringPreferencesKey("apple_music_last_synced_at")
        val SPOTIFY_CLIENT_ID = stringPreferencesKey("spotify_client_id")
        val SPOTIFY_DISPLAY_NAME = stringPreferencesKey("spotify_display_name")
        val SPOTIFY_PRODUCT = stringPreferencesKey("spotify_account_product")
        val SPOTIFY_LAST_SYNCED_AT = stringPreferencesKey("spotify_last_synced_at")
    }

    val preferencesFlow: Flow<AppPreferences> = context.youMusicianDataStore.data.map { prefs ->
        AppPreferences(
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name)
            }.getOrDefault(ThemeMode.DARK),
            backendBaseUrl = prefs[Keys.BACKEND_BASE_URL].orEmpty(),
            backendClientKey = prefs[Keys.BACKEND_CLIENT_KEY].orEmpty(),
            telegramChannelInviteUrl = prefs[Keys.TELEGRAM_INVITE_URL]
                ?.takeIf { it.isNotBlank() }
                ?: AppPreferences.DEFAULT_CHANNEL_INVITE,
            audioQuality = runCatching {
                AudioQuality.valueOf(prefs[Keys.AUDIO_QUALITY] ?: AudioQuality.AUTO.name)
            }.getOrDefault(AudioQuality.AUTO),
            equalizerPreset = runCatching {
                EqualizerPreset.valueOf(prefs[Keys.EQ_PRESET] ?: EqualizerPreset.FLAT.name)
            }.getOrDefault(EqualizerPreset.FLAT),
            skipDuplicatesOnImport = prefs[Keys.SKIP_DUPLICATES] ?: true,
            lastTrackId = prefs[Keys.LAST_TRACK_ID] ?: -1L,
            lastPositionMs = prefs[Keys.LAST_POSITION_MS] ?: 0L,
            shuffleEnabled = prefs[Keys.SHUFFLE_ENABLED] ?: false,
            driveAccountEmail = prefs[Keys.DRIVE_ACCOUNT_EMAIL].orEmpty(),
            driveAccountName = prefs[Keys.DRIVE_ACCOUNT_NAME].orEmpty(),
            driveSelectedFolderId = prefs[Keys.DRIVE_FOLDER_ID]
                ?.takeIf { it.isNotBlank() }
                ?: AppPreferences.DEFAULT_DRIVE_FOLDER_ID,
            driveSelectedFolderName = prefs[Keys.DRIVE_FOLDER_NAME]
                ?.takeIf { it.isNotBlank() }
                ?: AppPreferences.DEFAULT_DRIVE_FOLDER_NAME,
            driveLastSyncedAt = prefs[Keys.DRIVE_LAST_SYNCED_AT].orEmpty(),
            youtubeApiKey = prefs[Keys.YOUTUBE_API_KEY].orEmpty(),
            youtubeChannelOrQueryHint = prefs[Keys.YOUTUBE_HINT].orEmpty(),
            youtubeLastSyncedAt = prefs[Keys.YOUTUBE_LAST_SYNCED_AT].orEmpty(),
            appleMusicStorefront = prefs[Keys.APPLE_STOREFRONT]
                ?.takeIf { it.isNotBlank() }
                ?: AppPreferences.DEFAULT_APPLE_STOREFRONT,
            appleMusicLastSyncedAt = prefs[Keys.APPLE_LAST_SYNCED_AT].orEmpty(),
            spotifyClientId = prefs[Keys.SPOTIFY_CLIENT_ID].orEmpty(),
            spotifyAccountDisplayName = prefs[Keys.SPOTIFY_DISPLAY_NAME].orEmpty(),
            spotifyAccountProduct = prefs[Keys.SPOTIFY_PRODUCT].orEmpty(),
            spotifyLastSyncedAt = prefs[Keys.SPOTIFY_LAST_SYNCED_AT].orEmpty(),
        )
    }

    suspend fun getSnapshot(): AppPreferences = preferencesFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.youMusicianDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setBackendConfig(baseUrl: String, clientKey: String) {
        context.youMusicianDataStore.edit {
            it[Keys.BACKEND_BASE_URL] = baseUrl.trim().trimEnd('/')
            it[Keys.BACKEND_CLIENT_KEY] = clientKey.trim()
        }
    }

    suspend fun setTelegramInviteUrl(url: String) {
        context.youMusicianDataStore.edit {
            it[Keys.TELEGRAM_INVITE_URL] = url.trim().ifBlank { AppPreferences.DEFAULT_CHANNEL_INVITE }
        }
    }

    suspend fun setAudioQuality(quality: AudioQuality) {
        context.youMusicianDataStore.edit { it[Keys.AUDIO_QUALITY] = quality.name }
    }

    suspend fun setEqualizerPreset(preset: EqualizerPreset) {
        context.youMusicianDataStore.edit { it[Keys.EQ_PRESET] = preset.name }
    }

    suspend fun setSkipDuplicatesOnImport(skip: Boolean) {
        context.youMusicianDataStore.edit { it[Keys.SKIP_DUPLICATES] = skip }
    }

    suspend fun setShuffleEnabled(enabled: Boolean) {
        context.youMusicianDataStore.edit { it[Keys.SHUFFLE_ENABLED] = enabled }
    }

    suspend fun saveLastPlayback(trackId: Long, positionMs: Long) {
        context.youMusicianDataStore.edit {
            it[Keys.LAST_TRACK_ID] = trackId
            it[Keys.LAST_POSITION_MS] = positionMs.coerceAtLeast(0L)
        }
    }

    suspend fun setDriveAccount(email: String, displayName: String) {
        context.youMusicianDataStore.edit {
            it[Keys.DRIVE_ACCOUNT_EMAIL] = email.trim()
            it[Keys.DRIVE_ACCOUNT_NAME] = displayName.trim()
        }
    }

    suspend fun setDriveFolder(folderId: String, folderName: String) {
        context.youMusicianDataStore.edit {
            it[Keys.DRIVE_FOLDER_ID] = folderId.trim().ifBlank { AppPreferences.DEFAULT_DRIVE_FOLDER_ID }
            it[Keys.DRIVE_FOLDER_NAME] = folderName.trim().ifBlank { AppPreferences.DEFAULT_DRIVE_FOLDER_NAME }
        }
    }

    suspend fun setDriveLastSyncedAt(isoTimestamp: String) {
        context.youMusicianDataStore.edit {
            it[Keys.DRIVE_LAST_SYNCED_AT] = isoTimestamp.trim()
        }
    }

    suspend fun clearDriveAccount() {
        context.youMusicianDataStore.edit {
            it[Keys.DRIVE_ACCOUNT_EMAIL] = ""
            it[Keys.DRIVE_ACCOUNT_NAME] = ""
            it[Keys.DRIVE_FOLDER_ID] = AppPreferences.DEFAULT_DRIVE_FOLDER_ID
            it[Keys.DRIVE_FOLDER_NAME] = AppPreferences.DEFAULT_DRIVE_FOLDER_NAME
            it[Keys.DRIVE_LAST_SYNCED_AT] = ""
        }
    }

    suspend fun setYouTubeConfig(apiKey: String, hint: String) {
        context.youMusicianDataStore.edit {
            it[Keys.YOUTUBE_API_KEY] = apiKey.trim()
            it[Keys.YOUTUBE_HINT] = hint.trim()
        }
    }

    suspend fun setYouTubeLastSyncedAt(isoTimestamp: String) {
        context.youMusicianDataStore.edit { it[Keys.YOUTUBE_LAST_SYNCED_AT] = isoTimestamp.trim() }
    }

    suspend fun clearYouTubeConfig() {
        context.youMusicianDataStore.edit {
            it[Keys.YOUTUBE_API_KEY] = ""
            it[Keys.YOUTUBE_LAST_SYNCED_AT] = ""
        }
    }

    suspend fun setAppleMusicStorefront(storefront: String) {
        context.youMusicianDataStore.edit {
            it[Keys.APPLE_STOREFRONT] = storefront.trim().lowercase().ifBlank { AppPreferences.DEFAULT_APPLE_STOREFRONT }
        }
    }

    suspend fun setAppleMusicLastSyncedAt(isoTimestamp: String) {
        context.youMusicianDataStore.edit { it[Keys.APPLE_LAST_SYNCED_AT] = isoTimestamp.trim() }
    }

    suspend fun clearAppleMusic() {
        context.youMusicianDataStore.edit {
            it[Keys.APPLE_LAST_SYNCED_AT] = ""
        }
    }

    suspend fun setSpotifyClientId(clientId: String) {
        context.youMusicianDataStore.edit { it[Keys.SPOTIFY_CLIENT_ID] = clientId.trim() }
    }

    suspend fun setSpotifyAccount(displayName: String, product: String) {
        context.youMusicianDataStore.edit {
            it[Keys.SPOTIFY_DISPLAY_NAME] = displayName.trim()
            it[Keys.SPOTIFY_PRODUCT] = product.trim()
        }
    }

    suspend fun setSpotifyLastSyncedAt(isoTimestamp: String) {
        context.youMusicianDataStore.edit { it[Keys.SPOTIFY_LAST_SYNCED_AT] = isoTimestamp.trim() }
    }

    suspend fun clearSpotifyAccount() {
        context.youMusicianDataStore.edit {
            it[Keys.SPOTIFY_DISPLAY_NAME] = ""
            it[Keys.SPOTIFY_PRODUCT] = ""
            it[Keys.SPOTIFY_LAST_SYNCED_AT] = ""
        }
    }
}
