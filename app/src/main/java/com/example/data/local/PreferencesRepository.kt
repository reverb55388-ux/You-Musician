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
) {
    companion object {
        const val DEFAULT_CHANNEL_INVITE = "https://t.me/YouMusicianLibrary"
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
}
