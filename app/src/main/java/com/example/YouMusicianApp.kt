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

class AppContainer(application: Application) {
    val database: YouMusicianDatabase = YouMusicianDatabase.getInstance(application)
    val preferencesRepository: PreferencesRepository = PreferencesRepository(application)
    val metadataExtractor: AudioMetadataExtractor = AudioMetadataExtractor(application)
    val musicRepository: MusicRepository = MusicRepository(
        dao = database.youMusicianDao(),
        metadataExtractor = metadataExtractor,
        preferencesRepository = preferencesRepository,
    )
}

class YouMusicianApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    /**
     * Memory- and battery-aware Coil ImageLoader tuned for low, medium, and high RAM devices.
     */
    override fun newImageLoader(): ImageLoader {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isLowRam = am?.isLowRamDevice ?: false
        val memCacheFraction = if (isLowRam) 0.12 else 0.22
        val diskCacheMaxBytes = if (isLowRam) 48L * 1024 * 1024 else 128L * 1024 * 1024

        return ImageLoader.Builder(this)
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
