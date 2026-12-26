package com.example

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.import.AudioMetadataExtractor
import com.example.data.local.PreferencesRepository
import com.example.data.local.YouMusicianDatabase
import com.example.data.repository.MusicRepository
import com.example.network.DualSourceAuthInterceptor
import com.example.network.apple.AppleMusicTokenHolder
import com.example.network.drive.GoogleDriveAuthManager
import com.example.network.spotify.SpotifyAuthManager
import com.example.plugins.DeviceProfile
import com.example.plugins.DeviceProfileProvider
import com.example.plugins.PluginManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.net.URI
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class AppContainer(application: Application) {
    val database: YouMusicianDatabase = YouMusicianDatabase.getInstance(application)
    val preferencesRepository: PreferencesRepository = PreferencesRepository(application)
    val metadataExtractor: AudioMetadataExtractor = AudioMetadataExtractor(application)
    val deviceProfile: DeviceProfile = DeviceProfileProvider.inspect(application)
    val driveAuthManager: GoogleDriveAuthManager = GoogleDriveAuthManager(application)
    val appleMusicTokenHolder: AppleMusicTokenHolder = AppleMusicTokenHolder()
    val spotifyAuthManager: SpotifyAuthManager = SpotifyAuthManager()
    val pluginManager: PluginManager = PluginManager(
        dao = database.youMusicianDao(),
        deviceProfile = deviceProfile,
    )
    val musicRepository: MusicRepository = MusicRepository(
        dao = database.youMusicianDao(),
        metadataExtractor = metadataExtractor,
        preferencesRepository = preferencesRepository,
        driveAuthManager = driveAuthManager,
        appleMusicTokenHolder = appleMusicTokenHolder,
        spotifyAuthManager = spotifyAuthManager,
    )
    val backendHostRef = AtomicReference("")
    val clientKeyRef = AtomicReference("")

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        scope.launch {
            preferencesRepository.preferencesFlow.collectLatest { prefs ->
                val host = runCatching { URI(prefs.backendBaseUrl).host.orEmpty() }.getOrDefault("")
                backendHostRef.set(host.lowercase())
                clientKeyRef.set(prefs.backendClientKey)
            }
        }
    }
}

class YouMusicianApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    /**
     * Memory- and battery-aware Coil ImageLoader with host-scoped auth
     * for Telegram backend covers and Google Drive media thumbnails.
     */
    override fun newImageLoader(): ImageLoader {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isLowRam = am?.isLowRamDevice ?: false
        val memCacheFraction = if (isLowRam) 0.12 else 0.22
        val diskCacheMaxBytes = if (isLowRam) 48L * 1024 * 1024 else 128L * 1024 * 1024

        val okHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .addInterceptor(
                DualSourceAuthInterceptor(
                    backendHostProvider = { container.backendHostRef.get() },
                    backendClientKeyProvider = { container.clientKeyRef.get() },
                    driveAccessTokenProvider = { container.driveAuthManager.currentAccessToken() },
                ),
            )
            .build()

        return ImageLoader.Builder(this)
            .okHttpClient(okHttpClient)
            .allowRgb565(isLowRam)
            .crossfade(true)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(memCacheFraction)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(diskCacheMaxBytes)
                    .build()
            }
            .build()
    }
}
