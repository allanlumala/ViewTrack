package com.example.data.remote

import android.util.Base64
import com.example.data.local.PreferencesStore
import com.example.domain.DriveUpdateParser
import com.example.model.DriveReleaseFile
import com.example.model.DriveUpdateCheckResult
import com.example.model.TraccarDevice
import com.example.model.TraccarGeofence
import com.example.model.TraccarPosition
import com.example.model.TraccarSocketPayload
import com.example.model.TraccarStopReport
import com.example.model.TraccarSummaryReport
import com.example.model.TraccarTripReport
import com.example.model.TraccarUser
import com.example.model.VehicleSymbol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class TraccarHttpError(
    val status: Int,
    val body: String,
    override val message: String
) : Exception(message)

private class InMemoryCookieJar : CookieJar {
    private val store = ConcurrentHashMap<String, MutableList<Cookie>>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val host = url.host
        val current = store.getOrPut(host) { mutableListOf() }
        synchronized(current) {
            val names = cookies.map { it.name }.toSet()
            current.removeAll { it.name in names || it.expiresAt < System.currentTimeMillis() }
            current.addAll(cookies)
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val current = store[url.host] ?: return emptyList()
        val now = System.currentTimeMillis()
        synchronized(current) {
            current.removeAll { it.expiresAt < now }
            return current.filter { it.matches(url) }
        }
    }

    fun clear() {
        store.clear()
    }
}

@Serializable
private data class DriveFilesApiResponse(
    val files: List<DriveApiFileItem> = emptyList()
)

@Serializable
private data class DriveApiFileItem(
    val id: String,
    val name: String,
    val mimeType: String? = null,
    val webContentLink: String? = null,
    val webViewLink: String? = null
)

class TraccarApi {
    private val cookieJar = InMemoryCookieJar()

    val client: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun buildBasicAuth(email: String, password: String): String {
        val raw = "${email.trim()}:$password".toByteArray(StandardCharsets.UTF_8)
        return "Basic ${Base64.encodeToString(raw, Base64.NO_WRAP)}"
    }

    fun clearCookies() {
        cookieJar.clear()
    }

    private suspend inline fun <reified T> executeRequest(
        baseUrl: String,
        path: String,
        method: String = "GET",
        bodyString: String? = null,
        formParams: Map<String, String>? = null,
        basicAuth: String? = null,
        queryParams: Map<String, String> = emptyMap()
    ): T = withContext(Dispatchers.IO) {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val parsedBase = "$cleanBase/api/$path".toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Invalid Traccar server URL: $cleanBase")

        val urlBuilder = parsedBase.newBuilder()
        for ((k, v) in queryParams) {
            urlBuilder.addQueryParameter(k, v)
        }
        val finalUrl = urlBuilder.build()

        val requestBody = when {
            formParams != null -> {
                FormBody.Builder().apply {
                    for ((k, v) in formParams) add(k, v)
                }.build()
            }
            bodyString != null -> bodyString.toRequestBody(jsonMediaType)
            method in listOf("POST", "PUT", "PATCH") -> "".toRequestBody(jsonMediaType)
            else -> null
        }

        val reqBuilder = Request.Builder()
            .url(finalUrl)
            .header("Accept", "application/json")
            .method(method, requestBody)

        if (!basicAuth.isNullOrBlank()) {
            reqBuilder.header("Authorization", basicAuth)
        }

        val response = try {
            client.newCall(reqBuilder.build()).execute()
        } catch (e: IOException) {
            throw IOException(e.message ?: "Unable to connect to Traccar server", e)
        }

        response.use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                val cleanBody = if (text.isNotEmpty() && !text.trimStart().startsWith("<")) {
                    text.trim().take(180)
                } else {
                    ""
                }
                val msg = when (res.code) {
                    401 -> "Invalid username or password (401). Please check your credentials and try again."
                    403 -> "Access denied (403)${if (cleanBody.isNotEmpty()) ": $cleanBody" else ""}"
                    404 -> "Traccar API not found at this URL (404). Check the server address."
                    else -> "Traccar server error (${res.code})${if (cleanBody.isNotEmpty()) ": $cleanBody" else ": ${res.message}"}"
                }
                throw TraccarHttpError(res.code, cleanBody, msg)
            }
            if (T::class == Unit::class) {
                @Suppress("UNCHECKED_CAST")
                return@withContext Unit as T
            }
            if (text.isBlank()) {
                throw IOException("Empty response from Traccar server")
            }
            json.decodeFromString<T>(text)
        }
    }

    suspend fun createSession(baseUrl: String, email: String, password: String): TraccarUser {
        return executeRequest(
            baseUrl = baseUrl,
            path = "session",
            method = "POST",
            formParams = mapOf("email" to email.trim(), "password" to password)
        )
    }

    suspend fun deleteSession(baseUrl: String) {
        runCatching {
            executeRequest<Unit>(baseUrl = baseUrl, path = "session", method = "DELETE")
        }
        clearCookies()
    }

    suspend fun getDevices(baseUrl: String, basicAuth: String? = null): List<TraccarDevice> {
        return executeRequest(baseUrl = baseUrl, path = "devices", basicAuth = basicAuth)
    }

    suspend fun createDevice(
        baseUrl: String,
        name: String,
        uniqueId: String,
        symbol: VehicleSymbol,
        basicAuth: String? = null
    ): TraccarDevice {
        @Serializable
        data class CreateDevicePayload(val name: String, val uniqueId: String, val category: String)
        val payload = json.encodeToString(
            CreateDevicePayload(name.trim(), uniqueId.trim(), symbol.traccarCategory)
        )
        return executeRequest(
            baseUrl = baseUrl,
            path = "devices",
            method = "POST",
            bodyString = payload,
            basicAuth = basicAuth
        )
    }

    suspend fun getLatestPositions(baseUrl: String, basicAuth: String? = null): List<TraccarPosition> {
        return executeRequest(baseUrl = baseUrl, path = "positions", basicAuth = basicAuth)
    }

    suspend fun getHistoricalPositions(
        baseUrl: String,
        deviceId: Int,
        fromIso: String,
        toIso: String,
        basicAuth: String? = null
    ): List<TraccarPosition> {
        return executeRequest(
            baseUrl = baseUrl,
            path = "positions",
            queryParams = mapOf("deviceId" to deviceId.toString(), "from" to fromIso, "to" to toIso),
            basicAuth = basicAuth
        )
    }

    suspend fun getRouteReport(
        baseUrl: String,
        deviceId: Int,
        fromIso: String,
        toIso: String,
        basicAuth: String? = null
    ): List<TraccarPosition> {
        return executeRequest(
            baseUrl = baseUrl,
            path = "reports/route",
            queryParams = mapOf("deviceId" to deviceId.toString(), "from" to fromIso, "to" to toIso),
            basicAuth = basicAuth
        )
    }

    suspend fun getSummaryReport(
        baseUrl: String,
        deviceId: Int,
        fromIso: String,
        toIso: String,
        basicAuth: String? = null
    ): List<TraccarSummaryReport> {
        return executeRequest(
            baseUrl = baseUrl,
            path = "reports/summary",
            queryParams = mapOf("deviceId" to deviceId.toString(), "from" to fromIso, "to" to toIso),
            basicAuth = basicAuth
        )
    }

    suspend fun getTripsReport(
        baseUrl: String,
        deviceId: Int,
        fromIso: String,
        toIso: String,
        basicAuth: String? = null
    ): List<TraccarTripReport> {
        return executeRequest(
            baseUrl = baseUrl,
            path = "reports/trips",
            queryParams = mapOf("deviceId" to deviceId.toString(), "from" to fromIso, "to" to toIso),
            basicAuth = basicAuth
        )
    }

    suspend fun getStopsReport(
        baseUrl: String,
        deviceId: Int,
        fromIso: String,
        toIso: String,
        basicAuth: String? = null
    ): List<TraccarStopReport> {
        return executeRequest(
            baseUrl = baseUrl,
            path = "reports/stops",
            queryParams = mapOf("deviceId" to deviceId.toString(), "from" to fromIso, "to" to toIso),
            basicAuth = basicAuth
        )
    }

    suspend fun getGeofences(baseUrl: String, basicAuth: String? = null): List<TraccarGeofence> {
        return executeRequest(baseUrl = baseUrl, path = "geofences", basicAuth = basicAuth)
    }

    suspend fun createGeofence(
        baseUrl: String,
        name: String,
        description: String,
        area: String,
        basicAuth: String? = null
    ): TraccarGeofence {
        @Serializable
        data class CreateGeofencePayload(val name: String, val description: String, val area: String)
        val payload = json.encodeToString(CreateGeofencePayload(name, description, area))
        return executeRequest(
            baseUrl = baseUrl,
            path = "geofences",
            method = "POST",
            bodyString = payload,
            basicAuth = basicAuth
        )
    }

    suspend fun deleteGeofence(baseUrl: String, id: Int, basicAuth: String? = null) {
        executeRequest<Unit>(
            baseUrl = baseUrl,
            path = "geofences/$id",
            method = "DELETE",
            basicAuth = basicAuth
        )
    }

    suspend fun linkPermission(
        baseUrl: String,
        deviceId: Int,
        geofenceId: Int,
        basicAuth: String? = null
    ) {
        @Serializable
        data class PermissionPayload(val deviceId: Int, val geofenceId: Int)
        val payload = json.encodeToString(PermissionPayload(deviceId, geofenceId))
        executeRequest<Unit>(
            baseUrl = baseUrl,
            path = "permissions",
            method = "POST",
            bodyString = payload,
            basicAuth = basicAuth
        )
    }

    suspend fun sendCommand(
        baseUrl: String,
        deviceId: Int,
        type: String,
        basicAuth: String? = null
    ) {
        @Serializable
        data class CommandPayload(
            val deviceId: Int,
            val type: String,
            val attributes: JsonObject = buildJsonObject {}
        )
        val payload = json.encodeToString(CommandPayload(deviceId, type))
        val cleanBase = baseUrl.trim().trimEnd('/')
        withContext(Dispatchers.IO) {
            val url = "$cleanBase/api/commands/send"
            val reqBuilder = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .post(payload.toRequestBody(jsonMediaType))
            if (!basicAuth.isNullOrBlank()) {
                reqBuilder.header("Authorization", basicAuth)
            }
            client.newCall(reqBuilder.build()).execute().use { res ->
                if (!res.isSuccessful) {
                    val body = res.body?.string().orEmpty().trim().take(180)
                    throw TraccarHttpError(
                        res.code,
                        body,
                        "Command failed (${res.code})${if (body.isNotEmpty()) ": $body" else ""}"
                    )
                }
            }
        }
    }

    fun openWebSocket(
        baseUrl: String,
        basicAuth: String? = null,
        onConnected: () -> Unit,
        onPayload: (TraccarSocketPayload) -> Unit,
        onClosed: () -> Unit
    ): WebSocket {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val wsUrl = when {
            cleanBase.startsWith("https://", ignoreCase = true) ->
                "wss://" + cleanBase.removePrefix("https://") + "/api/socket"
            cleanBase.startsWith("http://", ignoreCase = true) ->
                "ws://" + cleanBase.removePrefix("http://") + "/api/socket"
            else -> "wss://$cleanBase/api/socket"
        }
        val reqBuilder = Request.Builder().url(wsUrl)
        if (!basicAuth.isNullOrBlank()) {
            reqBuilder.header("Authorization", basicAuth)
        }
        return client.newWebSocket(
            reqBuilder.build(),
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    onConnected()
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    runCatching {
                        val payload = json.decodeFromString<TraccarSocketPayload>(text)
                        onPayload(payload)
                    }
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    onClosed()
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    onClosed()
                }
            }
        )
    }

    suspend fun checkDriveUpdates(
        folderInput: String,
        apiKey: String,
        currentVersionName: String = PreferencesStore.CURRENT_VERSION_NAME,
        currentVersionCode: Int = PreferencesStore.CURRENT_VERSION_CODE
    ): DriveUpdateCheckResult = withContext(Dispatchers.IO) {
        val folderId = DriveUpdateParser.extractDriveFolderId(folderInput)
            ?: throw IllegalArgumentException("Enter a valid Google Drive folder link or folder ID first.")

        val currentReleaseNumber =
            DriveUpdateParser.parseReleaseNumber(currentVersionName) ?: maxOf(1, currentVersionCode)
        val normalizedCurrentName = DriveUpdateParser.formatVersionName(currentReleaseNumber)

        val files: List<DriveReleaseFile> = if (apiKey.trim().isNotEmpty()) {
            val url = "https://www.googleapis.com/drive/v3/files".toHttpUrlOrNull()!!.newBuilder()
                .addQueryParameter("q", "'$folderId' in parents and trashed = false")
                .addQueryParameter("fields", "files(id,name,mimeType,webContentLink,webViewLink)")
                .addQueryParameter("pageSize", "100")
                .addQueryParameter("supportsAllDrives", "true")
                .addQueryParameter("includeItemsFromAllDrives", "true")
                .addQueryParameter("key", apiKey.trim())
                .build()

            val req = Request.Builder().url(url).header("Accept", "application/json").build()
            client.newCall(req).execute().use { res ->
                val text = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    throw IOException("Google Drive API error (${res.code}). Verify the folder ID and API key.")
                }
                val parsed = json.decodeFromString<DriveFilesApiResponse>(text)
                parsed.files
                    .filter { it.mimeType != "application/vnd.google-apps.folder" }
                    .map { item ->
                        DriveReleaseFile(
                            id = item.id,
                            name = item.name,
                            downloadUrl = item.webContentLink ?: DriveUpdateParser.buildDirectDownloadUrl(item.id),
                            viewUrl = item.webViewLink ?: DriveUpdateParser.buildViewUrl(item.id)
                        )
                    }
            }
        } else {
            val url = "https://drive.google.com/embeddedfolderview?id=$folderId#list"
            val req = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Mobile Safari/537.36"
                )
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                val finalUrl = res.request.url.toString()
                if (finalUrl.contains("accounts.google.com") || body.contains("ServiceLogin")) {
                    throw IOException("Google Drive folder is private. Share it as 'Anyone with the link' or add a Drive API key.")
                }
                if (!res.isSuccessful) {
                    throw IOException("Could not access Google Drive folder (HTTP ${res.code}).")
                }
                DriveUpdateParser.parseEmbeddedFolderHtml(body)
            }
        }

        val versionedReleasesCount = files.count { DriveUpdateParser.parseReleaseNumber(it.name) != null }
        val highestRelease = DriveUpdateParser.pickHighestRelease(files)
        val isUpdateAvailable =
            highestRelease != null && highestRelease.versionNumber > currentReleaseNumber

        DriveUpdateCheckResult(
            currentVersionName = normalizedCurrentName,
            currentVersionNumber = currentReleaseNumber,
            checkedAtMs = System.currentTimeMillis(),
            totalFilesFound = files.size,
            versionedReleasesCount = versionedReleasesCount,
            highestRelease = highestRelease,
            isUpdateAvailable = isUpdateAvailable
        )
    }
}
