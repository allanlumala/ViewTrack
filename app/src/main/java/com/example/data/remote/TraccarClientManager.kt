package com.example.data.remote

import com.example.data.local.TraccarAuthMode
import com.example.data.local.TraccarConnectionConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class TraccarClientManager {
    private val cookieStore = ConcurrentHashMap<String, List<Cookie>>()

    val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val socketAdapter = moshi.adapter(TraccarSocketPayload::class.java)

    private val cookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val existing = cookieStore[url.host].orEmpty().toMutableList()
            for (cookie in cookies) {
                existing.removeAll { it.name == cookie.name }
                existing.add(cookie)
            }
            cookieStore[url.host] = existing
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val now = System.currentTimeMillis()
            return cookieStore[url.host].orEmpty().filter { it.expiresAt >= now }
        }
    }

    fun clearCookies() {
        cookieStore.clear()
    }

    fun normalizeBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().ifBlank { "https://demo.traccar.org" }
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        val withoutTrailingSlash = withScheme.trimEnd('/')
        val withoutApiSuffix = if (withoutTrailingSlash.endsWith("/api", ignoreCase = true)) {
            withoutTrailingSlash.dropLast(4)
        } else {
            withoutTrailingSlash
        }
        return "$withoutApiSuffix/"
    }

    fun buildOkHttpClient(config: TraccarConnectionConfig, forceBasicAuth: Boolean = false): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        return OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val original = chain.request()
                val builder = original.newBuilder()
                    .header("Accept", "application/json")
                if (config.authMode == TraccarAuthMode.API_TOKEN && config.apiToken.isNotBlank()) {
                    builder.header("Authorization", "Bearer ${config.apiToken.trim()}")
                } else if (
                    config.authMode == TraccarAuthMode.EMAIL_PASSWORD &&
                    config.email.isNotBlank() &&
                    config.password.isNotBlank() &&
                    !original.url.encodedPath.endsWith("/api/users") &&
                    !original.url.encodedPath.endsWith("/api/server")
                ) {
                    val cookies = cookieStore[original.url.host].orEmpty()
                    if (forceBasicAuth || (cookies.isEmpty() && !original.url.encodedPath.endsWith("/api/session"))) {
                        builder.header(
                            "Authorization",
                            Credentials.basic(config.email.trim(), config.password)
                        )
                    }
                }
                chain.proceed(builder.build())
            }
            .addInterceptor(logging)
            .build()
    }

    fun createApiService(config: TraccarConnectionConfig, forceBasicAuth: Boolean = false): TraccarApiService {
        val baseUrl = normalizeBaseUrl(config.serverUrl)
        val client = buildOkHttpClient(config, forceBasicAuth = forceBasicAuth)
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(TraccarApiService::class.java)
    }

    fun openSocketFlow(config: TraccarConnectionConfig): Flow<TraccarSocketEvent> = callbackFlow {
        val baseUrl = normalizeBaseUrl(config.serverUrl)
        val wsBase = when {
            baseUrl.startsWith("https://") -> "wss://" + baseUrl.removePrefix("https://")
            baseUrl.startsWith("http://") -> "ws://" + baseUrl.removePrefix("http://")
            else -> "wss://$baseUrl"
        }
        val wsUrl = if (config.authMode == TraccarAuthMode.API_TOKEN && config.apiToken.isNotBlank()) {
            "${wsBase}api/socket?token=${config.apiToken.trim()}"
        } else {
            "${wsBase}api/socket"
        }

        val client = buildOkHttpClient(config)
        val request = Request.Builder().url(wsUrl).build()

        val ws = client.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    trySend(TraccarSocketEvent.Connected)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    try {
                        val payload = socketAdapter.fromJson(text)
                        if (payload != null) {
                            trySend(TraccarSocketEvent.Message(payload))
                        }
                    } catch (_: Exception) {
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    trySend(TraccarSocketEvent.Disconnected(t.localizedMessage ?: "Socket error"))
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    trySend(TraccarSocketEvent.Disconnected(reason.ifBlank { "Closed" }))
                }
            }
        )

        awaitClose {
            ws.close(1000, "Client closed")
        }
    }
}

sealed interface TraccarSocketEvent {
    data object Connected : TraccarSocketEvent
    data class Message(val payload: TraccarSocketPayload) : TraccarSocketEvent
    data class Disconnected(val reason: String) : TraccarSocketEvent
}
