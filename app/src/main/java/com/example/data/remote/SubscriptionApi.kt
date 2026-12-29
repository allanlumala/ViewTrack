package com.example.data.remote

import com.example.model.SubscriptionApiResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

sealed interface SubscriptionCheckResult {
    data class Ok(val data: SubscriptionApiResponse) : SubscriptionCheckResult
    data object Unauthorized : SubscriptionCheckResult
    data object RateLimited : SubscriptionCheckResult
    data class Unreachable(val message: String) : SubscriptionCheckResult
}

object SubscriptionApi {
    private const val VIEWTRACK_API = "https://go.viewtrack.workers.dev"

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun checkSubscriptionStatus(basicAuth: String?): SubscriptionCheckResult =
        withContext(Dispatchers.IO) {
            if (basicAuth.isNullOrBlank()) {
                return@withContext SubscriptionCheckResult.Unauthorized
            }
            try {
                val request = Request.Builder()
                    .url("$VIEWTRACK_API/vt/check")
                    .get()
                    .header("Accept", "application/json")
                    .header("Authorization", basicAuth)
                    .build()

                client.newCall(request).execute().use { res ->
                    when {
                        res.code == 401 -> return@withContext SubscriptionCheckResult.Unauthorized
                        res.code == 429 -> return@withContext SubscriptionCheckResult.RateLimited
                        res.code >= 500 || !res.isSuccessful -> {
                            return@withContext SubscriptionCheckResult.Unreachable("Server returned HTTP ${res.code}")
                        }
                    }

                    val body = res.body?.string().orEmpty()
                    val parsed = runCatching { json.decodeFromString<SubscriptionApiResponse>(body) }.getOrNull()
                        ?: return@withContext SubscriptionCheckResult.Unreachable("Invalid subscription response")

                    SubscriptionCheckResult.Ok(parsed)
                }
            } catch (e: Exception) {
                SubscriptionCheckResult.Unreachable(e.message ?: "Network error")
            }
        }
}
