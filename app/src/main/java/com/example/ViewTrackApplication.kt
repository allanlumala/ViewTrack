package com.example

import android.app.Application
import com.example.data.local.TraccarPreferences
import com.example.data.local.ViewTrackDatabase
import com.example.data.remote.DriveUpdateService
import com.example.data.remote.TraccarClientManager
import com.example.data.repository.ViewTrackRepository
import com.example.domain.GeofenceNotificationHelper
import org.osmdroid.config.Configuration
import java.io.File

class ViewTrackApplication : Application() {
    val database: ViewTrackDatabase by lazy { ViewTrackDatabase.getInstance(this) }
    val preferences: TraccarPreferences by lazy { TraccarPreferences(this) }
    val clientManager: TraccarClientManager by lazy { TraccarClientManager() }
    val driveUpdateService: DriveUpdateService by lazy { DriveUpdateService() }
    val notificationHelper: GeofenceNotificationHelper by lazy { GeofenceNotificationHelper(this) }

    val repository: ViewTrackRepository by lazy {
        ViewTrackRepository(
            appContext = applicationContext,
            dao = database.viewTrackDao(),
            prefs = preferences,
            clientManager = clientManager,
            driveUpdateService = driveUpdateService,
            notificationHelper = notificationHelper
        )
    }

    override fun onCreate() {
        super.onCreate()
        notificationHelper.ensureChannel()

        // Configure OSMDroid tile cache inside app cacheDir (zero storage permissions needed)
        val osmConfig = Configuration.getInstance()
        osmConfig.userAgentValue = "ViewTrack/${BuildConfig.VERSION_NAME} (${packageName})"
        val osmBase = File(cacheDir, "osmdroid").apply { mkdirs() }
        osmConfig.osmdroidBasePath = osmBase
        val tileCache = File(osmBase, "tiles").apply { mkdirs() }
        osmConfig.osmdroidTileCache = tileCache
        listOf("CartoPositron", "CartoDarkMatter", "CartoLightLabels").forEach { staleDir ->
            File(tileCache, staleDir).deleteRecursively()
        }
    }
}
