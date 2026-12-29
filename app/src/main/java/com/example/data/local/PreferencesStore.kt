package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.BuildConfig
import com.example.domain.DriveUpdateParser
import com.example.model.AppUpdateState
import com.example.model.TraccarAuthMode
import com.example.model.TraccarConnectionConfig
import com.example.model.TraccarMapType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json

class PreferencesStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("viewtrack_prefs", Context.MODE_PRIVATE)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _config = MutableStateFlow(readConfig())
    val config: StateFlow<TraccarConnectionConfig> = _config.asStateFlow()

    private val _updateState = MutableStateFlow(readUpdateState())
    val updateState: StateFlow<AppUpdateState> = _updateState.asStateFlow()

    val defaultTraccarUrl: String
        get() = BuildConfig.TRACCAR_DEFAULT_URL.trim().trimEnd('/').ifEmpty { "https://demo.traccar.org" }

    private fun readConfig(): TraccarConnectionConfig {
        val raw = prefs.getString(KEY_CONFIG, null)
        val parsed = if (raw != null) {
            runCatching { json.decodeFromString<TraccarConnectionConfig>(raw) }.getOrNull()
        } else {
            null
        } ?: TraccarConnectionConfig(serverUrl = defaultTraccarUrl)

        return parsed.copy(
            serverUrl = defaultTraccarUrl,
            authMode = TraccarAuthMode.EMAIL_PASSWORD,
            pollIntervalSeconds = parsed.pollIntervalSeconds.coerceIn(3, 60),
            mapType = if (TraccarMapType.entries.contains(parsed.mapType)) parsed.mapType else TraccarMapType.GOOGLE_HYBRID
        )
    }

    fun getConfig(): TraccarConnectionConfig = _config.value

    fun saveConfig(cfg: TraccarConnectionConfig): TraccarConnectionConfig {
        val normalized = cfg.copy(
            serverUrl = defaultTraccarUrl,
            email = cfg.email.trim(),
            authMode = TraccarAuthMode.EMAIL_PASSWORD,
            pollIntervalSeconds = cfg.pollIntervalSeconds.coerceIn(3, 60)
        )
        prefs.edit().putString(KEY_CONFIG, json.encodeToString(normalized)).apply()
        _config.value = normalized
        return normalized
    }

    fun clearSessionCredentials(): TraccarConnectionConfig {
        val curr = getConfig()
        return saveConfig(
            curr.copy(
                password = "",
                apiToken = "",
                autoConnect = false
            )
        )
    }

    private fun readUpdateState(): AppUpdateState {
        val raw = prefs.getString(KEY_UPDATE_STATE, null)
        val parsed = if (raw != null) {
            runCatching { json.decodeFromString<AppUpdateState>(raw) }.getOrNull()
        } else {
            null
        } ?: AppUpdateState()

        val currentReleaseNumber =
            DriveUpdateParser.parseReleaseNumber(CURRENT_VERSION_NAME) ?: CURRENT_VERSION_CODE
        val isStalePending = parsed.availableVersionNumber != null &&
            parsed.availableVersionNumber <= currentReleaseNumber

        return parsed.copy(
            driveFolderInput = parsed.driveFolderInput.trim()
                .ifEmpty { AppUpdateState.DEFAULT_DRIVE_UPDATE_FOLDER },
            availableVersionNumber = if (isStalePending) null else parsed.availableVersionNumber,
            availableVersionName = if (isStalePending) null else parsed.availableVersionName,
            availableFileName = if (isStalePending) null else parsed.availableFileName,
            availableDownloadUrl = if (isStalePending) null else parsed.availableDownloadUrl,
            lastCheckMessage = if (isStalePending) {
                "Up to date (${DriveUpdateParser.formatVersionName(currentReleaseNumber)})"
            } else {
                parsed.lastCheckMessage
            },
            lastNotifiedVersionNumber = parsed.lastNotifiedVersionNumber?.takeIf { it > currentReleaseNumber }
        )
    }

    fun getUpdateState(): AppUpdateState = _updateState.value

    fun saveUpdateState(state: AppUpdateState): AppUpdateState {
        prefs.edit().putString(KEY_UPDATE_STATE, json.encodeToString(state)).apply()
        _updateState.value = state
        return state
    }

    companion object {
        val CURRENT_VERSION_NAME: String = BuildConfig.VERSION_NAME
        const val CURRENT_VERSION_CODE: Int = BuildConfig.VERSION_CODE
        const val UPDATE_CHECK_INTERVAL_MS = 7L * 24L * 3_600_000L

        private const val KEY_CONFIG = "viewtrack.config.v1"
        private const val KEY_UPDATE_STATE = "viewtrack.update_state.v1"
    }
}
