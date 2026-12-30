package com.turbobrowser.downloader

import android.app.Application
import com.turbobrowser.downloader.ads.AdMobManager
import com.turbobrowser.downloader.data.db.AppDatabase
import com.turbobrowser.downloader.data.preferences.SettingsRepository
import com.turbobrowser.downloader.engine.DownloadCoordinator
import com.turbobrowser.downloader.engine.HttpClientProvider
import com.turbobrowser.downloader.service.DownloadService

class TurboBrowserApp : Application() {

    lateinit var database: AppDatabase
        private set

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var coordinator: DownloadCoordinator
        private set

    override fun onCreate() {
        super.onCreate()
        DownloadService.createNotificationChannels(this)
        AdMobManager.initialize(this)
        database = AppDatabase.getInstance(this)
        settingsRepository = SettingsRepository(this)
        coordinator = DownloadCoordinator(
            context = this,
            dao = database.downloadDao(),
            settingsRepository = settingsRepository,
            okHttpClient = HttpClientProvider.createClient()
        )
    }
}
