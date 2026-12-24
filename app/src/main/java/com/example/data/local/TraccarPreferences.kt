package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "viewtrack_prefs")

enum class TraccarAuthMode {
    EMAIL_PASSWORD,
    API_TOKEN
}

enum class TraccarMapType(val label: String, val subtitle: String) {
    GOOGLE_HYBRID("Google Hybrid", "Google satellite imagery with roads & labels"),
    GOOGLE_STREETS("Google Streets", "Google street map & places"),
    GOOGLE_SATELLITE("Google Satellite", "Google aerial satellite imagery"),
    OSM("OpenStreetMap", "Traccar default street map"),
    HYBRID("Satellite Hybrid", "Aerial imagery with roads & place labels")
}

data class TraccarConnectionConfig(
    val serverUrl: String = "https://demo.traccar.org",
    val email: String = "",
    val password: String = "",
    val apiToken: String = "",
    val authMode: TraccarAuthMode = TraccarAuthMode.EMAIL_PASSWORD,
    val autoConnect: Boolean = false,
    val useMetricUnits: Boolean = true,
    val pollIntervalSeconds: Int = 5,
    val mapType: TraccarMapType = TraccarMapType.GOOGLE_HYBRID,
    val darkMode: Boolean = true,
    val engineLockEnabled: Boolean = false,
    val enginePinHash: String = ""
) {
    val hasCredentials: Boolean
        get() = when (authMode) {
            TraccarAuthMode.EMAIL_PASSWORD -> email.isNotBlank() && password.isNotBlank()
            TraccarAuthMode.API_TOKEN -> apiToken.isNotBlank()
        }
}

data class AppUpdateState(
    val driveFolderInput: String = TraccarPreferences.DEFAULT_DRIVE_UPDATE_FOLDER,
    val driveApiKey: String = "",
    val autoUpdateCheckEnabled: Boolean = true,
    val lastUpdateCheckMs: Long? = null,
    val availableVersionNumber: Int? = null,
    val availableVersionName: String? = null,
    val availableFileName: String? = null,
    val availableDownloadUrl: String? = null,
    val lastCheckMessage: String? = null
)

class TraccarPreferences(private val context: Context) {
    private object Keys {
        val SERVER_URL = stringPreferencesKey("server_url")
        val EMAIL = stringPreferencesKey("email")
        val PASSWORD = stringPreferencesKey("password")
        val API_TOKEN = stringPreferencesKey("api_token")
        val AUTH_MODE = stringPreferencesKey("auth_mode")
        val AUTO_CONNECT = booleanPreferencesKey("auto_connect")
        val USE_METRIC_UNITS = booleanPreferencesKey("use_metric_units")
        val POLL_INTERVAL_SECONDS = intPreferencesKey("poll_interval_seconds")
        val MAP_TYPE = stringPreferencesKey("map_type")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val ENGINE_LOCK_ENABLED = booleanPreferencesKey("engine_lock_enabled")
        val ENGINE_PIN_HASH = stringPreferencesKey("engine_pin_hash")
        val DRIVE_FOLDER_INPUT = stringPreferencesKey("drive_folder_input")
        val DRIVE_API_KEY = stringPreferencesKey("drive_api_key")
        val AUTO_UPDATE_CHECK_ENABLED = booleanPreferencesKey("auto_update_check_enabled")
        val LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")
        val AVAILABLE_VERSION_NUMBER = intPreferencesKey("available_version_number")
        val AVAILABLE_VERSION_NAME = stringPreferencesKey("available_version_name")
        val AVAILABLE_FILE_NAME = stringPreferencesKey("available_file_name")
        val AVAILABLE_DOWNLOAD_URL = stringPreferencesKey("available_download_url")
        val LAST_UPDATE_CHECK_MESSAGE = stringPreferencesKey("last_update_check_message")
    }

    val configFlow: Flow<TraccarConnectionConfig> = context.dataStore.data.map { prefs ->
        val selectedMapType = when (prefs[Keys.MAP_TYPE]) {
            TraccarMapType.GOOGLE_STREETS.name -> TraccarMapType.GOOGLE_STREETS
            TraccarMapType.GOOGLE_SATELLITE.name -> TraccarMapType.GOOGLE_SATELLITE
            TraccarMapType.GOOGLE_HYBRID.name -> TraccarMapType.GOOGLE_HYBRID
            TraccarMapType.OSM.name -> TraccarMapType.OSM
            TraccarMapType.HYBRID.name -> TraccarMapType.HYBRID
            else -> TraccarMapType.GOOGLE_HYBRID
        }

        TraccarConnectionConfig(
            serverUrl = DEFAULT_TRACCAR_URL,
            email = prefs[Keys.EMAIL] ?: "",
            password = prefs[Keys.PASSWORD] ?: "",
            apiToken = "",
            authMode = TraccarAuthMode.EMAIL_PASSWORD,
            autoConnect = prefs[Keys.AUTO_CONNECT] ?: false,
            useMetricUnits = prefs[Keys.USE_METRIC_UNITS] ?: true,
            pollIntervalSeconds = prefs[Keys.POLL_INTERVAL_SECONDS] ?: 5,
            mapType = selectedMapType,
            darkMode = prefs[Keys.DARK_MODE] ?: true,
            engineLockEnabled = prefs[Keys.ENGINE_LOCK_ENABLED] ?: false,
            enginePinHash = prefs[Keys.ENGINE_PIN_HASH] ?: ""
        )
    }

    val updateStateFlow: Flow<AppUpdateState> = context.dataStore.data.map { prefs ->
        AppUpdateState(
            driveFolderInput = prefs[Keys.DRIVE_FOLDER_INPUT]?.takeIf { it.isNotBlank() }
                ?: DEFAULT_DRIVE_UPDATE_FOLDER,
            driveApiKey = prefs[Keys.DRIVE_API_KEY] ?: "",
            autoUpdateCheckEnabled = prefs[Keys.AUTO_UPDATE_CHECK_ENABLED] ?: true,
            lastUpdateCheckMs = prefs[Keys.LAST_UPDATE_CHECK_MS],
            availableVersionNumber = prefs[Keys.AVAILABLE_VERSION_NUMBER],
            availableVersionName = prefs[Keys.AVAILABLE_VERSION_NAME],
            availableFileName = prefs[Keys.AVAILABLE_FILE_NAME],
            availableDownloadUrl = prefs[Keys.AVAILABLE_DOWNLOAD_URL],
            lastCheckMessage = prefs[Keys.LAST_UPDATE_CHECK_MESSAGE]
        )
    }

    companion object {
        const val DEFAULT_TRACCAR_URL = "https://demo.traccar.org"
        const val DEFAULT_DRIVE_UPDATE_FOLDER =
            "https://drive.google.com/drive/folders/1OeNWBQzwjBRKCNspqxiIKelrfW0-z7JT?usp=sharing"
        const val UPDATE_CHECK_INTERVAL_DAYS = 30L
        const val UPDATE_CHECK_INTERVAL_MS = 30L * 24L * 3600_000L
    }

    suspend fun saveConnectionConfig(config: TraccarConnectionConfig) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SERVER_URL] = config.serverUrl.trim().trimEnd('/')
            prefs[Keys.EMAIL] = config.email.trim()
            prefs[Keys.PASSWORD] = config.password
            prefs[Keys.API_TOKEN] = config.apiToken.trim()
            prefs[Keys.AUTH_MODE] = config.authMode.name
            prefs[Keys.AUTO_CONNECT] = config.autoConnect
        }
    }

    suspend fun setUseMetricUnits(metric: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.USE_METRIC_UNITS] = metric
        }
    }

    suspend fun setPollIntervalSeconds(seconds: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.POLL_INTERVAL_SECONDS] = seconds.coerceIn(3, 60)
        }
    }

    suspend fun setMapType(mapType: TraccarMapType) {
        context.dataStore.edit { prefs ->
            prefs[Keys.MAP_TYPE] = mapType.name
        }
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DARK_MODE] = enabled
        }
    }

    suspend fun setEngineLockEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ENGINE_LOCK_ENABLED] = enabled
        }
    }

    suspend fun setEnginePinHash(pinHash: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ENGINE_PIN_HASH] = pinHash
        }
    }

    suspend fun clearSessionCredentials() {
        context.dataStore.edit { prefs ->
            prefs[Keys.PASSWORD] = ""
            prefs[Keys.API_TOKEN] = ""
            prefs[Keys.AUTO_CONNECT] = false
        }
    }

    suspend fun saveDriveUpdateSettings(folderInput: String, apiKey: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DRIVE_FOLDER_INPUT] = folderInput.trim()
            prefs[Keys.DRIVE_API_KEY] = apiKey.trim()
        }
    }

    suspend fun setAutoUpdateCheckEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AUTO_UPDATE_CHECK_ENABLED] = enabled
        }
    }

    suspend fun saveUpdateCheckResult(
        checkedAtMs: Long,
        statusMessage: String,
        availableVersionNumber: Int?,
        availableVersionName: String?,
        availableFileName: String?,
        availableDownloadUrl: String?
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_UPDATE_CHECK_MS] = checkedAtMs
            prefs[Keys.LAST_UPDATE_CHECK_MESSAGE] = statusMessage
            if (availableVersionNumber != null && availableVersionName != null && availableDownloadUrl != null) {
                prefs[Keys.AVAILABLE_VERSION_NUMBER] = availableVersionNumber
                prefs[Keys.AVAILABLE_VERSION_NAME] = availableVersionName
                prefs[Keys.AVAILABLE_FILE_NAME] = availableFileName ?: "$availableVersionName.apk"
                prefs[Keys.AVAILABLE_DOWNLOAD_URL] = availableDownloadUrl
            } else {
                prefs.remove(Keys.AVAILABLE_VERSION_NUMBER)
                prefs.remove(Keys.AVAILABLE_VERSION_NAME)
                prefs.remove(Keys.AVAILABLE_FILE_NAME)
                prefs.remove(Keys.AVAILABLE_DOWNLOAD_URL)
            }
        }
    }
}
