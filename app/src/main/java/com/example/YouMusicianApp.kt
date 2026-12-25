package com.example

import android.app.Application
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

class YouMusicianApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
