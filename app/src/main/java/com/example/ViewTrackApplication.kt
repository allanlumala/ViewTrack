package com.example

import android.app.Application
import com.example.data.local.PreferencesStore
import com.example.data.local.SubscriptionStorage
import com.example.data.local.ViewTrackDatabase
import com.example.data.local.ViewTrackRepository
import com.example.data.remote.TraccarApi
import com.example.util.NotificationHelper
import org.osmdroid.config.Configuration
import java.io.File

class AppContainer(application: Application) {
    val database: ViewTrackDatabase = ViewTrackDatabase.getInstance(application)
    val repository: ViewTrackRepository = ViewTrackRepository(database)
    val preferencesStore: PreferencesStore = PreferencesStore(application)
    val subscriptionStorage: SubscriptionStorage = SubscriptionStorage(application)
    val traccarApi: TraccarApi = TraccarApi()
}

class ViewTrackApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationHelper.ensureChannel(this)

        val osmConfig = Configuration.getInstance()
        osmConfig.userAgentValue = packageName
        val basePath = File(cacheDir, "osmdroid").apply { mkdirs() }
        val tileCache = File(basePath, "tiles").apply { mkdirs() }
        osmConfig.osmdroidBasePath = basePath
        osmConfig.osmdroidTileCache = tileCache
    }
}
