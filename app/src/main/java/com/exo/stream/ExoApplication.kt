package com.exo.stream

import android.app.Application
import com.exo.stream.auth.GoogleAuthManager
import com.exo.stream.data.AppPreferences
import com.exo.stream.data.ExoDatabase
import com.exo.stream.download.MediaDownloadManager
import com.exo.stream.playback.AudioVisualizerEngine
import com.exo.stream.playback.PlaybackController
import com.exo.stream.update.AppUpdateManager

/**
 * Application-scoped dependency container so playback state, history database,
 * downloads, and settings survive configuration changes and PiP transitions cleanly.
 */
class ExoApplication : Application() {

    lateinit var preferences: AppPreferences
        private set
    lateinit var database: ExoDatabase
        private set
    lateinit var playbackController: PlaybackController
        private set
    lateinit var downloadManager: MediaDownloadManager
        private set
    lateinit var updateManager: AppUpdateManager
        private set
    lateinit var googleAuthManager: GoogleAuthManager
        private set
    lateinit var visualizerEngine: AudioVisualizerEngine
        private set

    override fun onCreate() {
        super.onCreate()
        preferences = AppPreferences(this)
        database = ExoDatabase(this)
        playbackController = PlaybackController(this, database, preferences)
        downloadManager = MediaDownloadManager(this, database)
        updateManager = AppUpdateManager(this)
        googleAuthManager = GoogleAuthManager(this, preferences)
        visualizerEngine = AudioVisualizerEngine(this)
    }
}
