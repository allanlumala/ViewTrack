package com.example.data.remote

import com.example.domain.DriveReleaseCandidate
import com.example.domain.DriveReleaseFile
import com.example.domain.DriveUpdateParser
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class DriveApiFilesResponse(
    val files: List<DriveApiFile>? = emptyList()
)

@JsonClass(generateAdapter = true)
data class DriveApiFile(
    val id: String,
    val name: String,
    val mimeType: String? = null,
    val webContentLink: String? = null,
    val webViewLink: String? = null
)

data class DriveUpdateCheckResult(
    val currentVersionName: String,
    val currentVersionNumber: Int,
    val checkedAtMs: Long,
    val totalFilesFound: Int,
    val versionedReleasesCount: Int,
    val highestRelease: DriveReleaseCandidate?,
    val isUpdateAvailable: Boolean
)

class DriveUpdateService {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()
    private val filesAdapter = moshi.adapter(DriveApiFilesResponse::class.java)

    private val client: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    suspend fun checkForUpdate(
        folderInput: String,
        apiKey: String,
        currentVersionName: String,
        currentVersionCode: Int
    ): Result<DriveUpdateCheckResult> = withContext(Dispatchers.IO) {
        val folderId = DriveUpdateParser.extractDriveFolderId(folderInput)
            ?: return@withContext Result.failure(
                IllegalArgumentException("Enter a valid Google Drive folder link or folder ID first.")
            )

        val currentReleaseNumber = DriveUpdateParser.parseReleaseNumber(currentVersionName)
            ?: currentVersionCode.coerceAtLeast(1)
        val normalizedCurrentName = DriveUpdateParser.formatVersionName(currentReleaseNumber)

        try {
            val files = if (apiKey.isNotBlank()) {
                fetchViaDriveApi(folderId, apiKey.trim())
            } else {
                fetchViaPublicFolderHtml(folderId)
            }

            val versionedCount = files.count { DriveUpdateParser.parseReleaseNumber(it.name) != null }
            val highest = DriveUpdateParser.pickHighestRelease(files)
            val isUpdateAvailable = highest != null && highest.versionNumber > currentReleaseNumber

            Result.success(
                DriveUpdateCheckResult(
                    currentVersionName = normalizedCurrentName,
                    currentVersionNumber = currentReleaseNumber,
                    checkedAtMs = System.currentTimeMillis(),
                    totalFilesFound = files.size,
                    versionedReleasesCount = versionedCount,
                    highestRelease = highest,
                    isUpdateAvailable = isUpdateAvailable
                )
            )
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    e.message ?: "Unable to search Google Drive for updates.",
                    e
                )
            )
        }
    }

    private fun fetchViaDriveApi(folderId: String, apiKey: String): List<DriveReleaseFile> {
        val url = "https://www.googleapis.com/drive/v3/files".toHttpUrl().newBuilder()
            .addQueryParameter("q", "'$folderId' in parents and trashed = false")
            .addQueryParameter("fields", "files(id,name,mimeType,webContentLink,webViewLink)")
            .addQueryParameter("pageSize", "100")
            .addQueryParameter("supportsAllDrives", "true")
            .addQueryParameter("includeItemsFromAllDrives", "true")
            .addQueryParameter("key", apiKey)
            .build()

        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("Google Drive API error (${response.code}). Verify the folder ID and API key.")
            }
            val parsed = filesAdapter.fromJson(body)
            return parsed?.files.orEmpty()
                .filter { it.mimeType != "application/vnd.google-apps.folder" }
                .map { item ->
                    DriveReleaseFile(
                        id = item.id,
                        name = item.name,
                        downloadUrl = item.webContentLink?.takeIf { it.isNotBlank() }
                            ?: DriveUpdateParser.buildDirectDownloadUrl(item.id),
                        viewUrl = item.webViewLink?.takeIf { it.isNotBlank() }
                            ?: DriveUpdateParser.buildViewUrl(item.id)
                    )
                }
        }
    }

    private fun fetchViaPublicFolderHtml(folderId: String): List<DriveReleaseFile> {
        val url = "https://drive.google.com/embeddedfolderview?id=$folderId#list"
        val request = Request.Builder()
            .url(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Mobile Safari/537.36"
            )
            .build()

        client.newCall(request).execute().use { response ->
            val finalHost = response.request.url.host
            val body = response.body?.string().orEmpty()
            if (finalHost.contains("accounts.google.com", ignoreCase = true) ||
                body.contains("ServiceLogin", ignoreCase = true)
            ) {
                throw IOException(
                    "Google Drive folder is private. Share it as 'Anyone with the link' or add a Drive API key."
                )
            }
            if (!response.isSuccessful) {
                throw IOException("Could not access Google Drive folder (HTTP ${response.code}).")
            }
            return DriveUpdateParser.parseEmbeddedFolderHtml(body)
        }
    }
}
