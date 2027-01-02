package com.example

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.example.audio.AudioOutputDetector
import com.example.audio.DeviceVolumeController
import com.example.audio.NativeDspBridge
import com.example.audio.PlaybackController
import com.example.data.GaanaService
import com.example.data.JioSaavnService
import com.example.data.MusicRepository
import com.example.data.OfflineDownloadManager
import com.example.data.SpotifyPlaylistService
import com.example.data.YouTubeMusicService
import com.example.data.local.DspPreferencesStore
import com.example.data.local.IsaiDatabase
import com.soundengine.player.SamsungStyleSoundEngine

class AppContainer(context: Context) {
    val database: IsaiDatabase by lazy {
        Room.databaseBuilder(context, IsaiDatabase::class.java, "isai_db")
            .fallbackToDestructiveMigration(true)
            .build()
    }

    val dao by lazy { database.isaiDao() }

    val dspPreferencesStore by lazy { DspPreferencesStore(context) }

    val audioOutputDetector by lazy { AudioOutputDetector(context) }

    val deviceVolumeController by lazy { DeviceVolumeController(context) }

    val soundEngine by lazy { SamsungStyleSoundEngine(context) }

    val jioSaavnService by lazy { JioSaavnService() }

    val gaanaService by lazy { GaanaService() }

    val spotifyPlaylistService by lazy { SpotifyPlaylistService() }

    val youTubeMusicService by lazy { YouTubeMusicService() }

    val offlineDownloadManager by lazy {
        OfflineDownloadManager(context, dao, jioSaavnService, gaanaService)
    }

    val musicRepository by lazy {
        MusicRepository(
            context = context,
            dao = dao,
            jioSaavnService = jioSaavnService,
            gaanaService = gaanaService,
            spotifyService = spotifyPlaylistService,
            youTubeMusicService = youTubeMusicService,
            offlineManager = offlineDownloadManager
        )
    }

    val playbackController by lazy {
        PlaybackController(
            context = context,
            repository = musicRepository,
            prefsStore = dspPreferencesStore,
            soundEngine = soundEngine
        )
    }
}

class IsaiStreamApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Ensure native C++ DSP engine handle is initialized early
        NativeDspBridge.isAvailable()
    }
}
