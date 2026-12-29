package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.model.StoredSubscriptionData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SubscriptionStorage(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("viewtrack_sub_store", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    suspend fun save(data: StoredSubscriptionData) = withContext(Dispatchers.IO) {
        val payload = json.encodeToString(data)
        runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val ct = cipher.doFinal(payload.toByteArray(StandardCharsets.UTF_8))
            val encodedIv = Base64.encodeToString(iv, Base64.NO_WRAP)
            val encodedCt = Base64.encodeToString(ct, Base64.NO_WRAP)
            prefs.edit()
                .putString(KEY_PAYLOAD, "GCM:$encodedIv:$encodedCt")
                .apply()
        }.onFailure {
            val encoded = Base64.encodeToString(payload.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
            prefs.edit()
                .putString(KEY_PAYLOAD, "B64:$encoded")
                .apply()
        }
    }

    suspend fun load(): StoredSubscriptionData? = withContext(Dispatchers.IO) {
        val raw = prefs.getString(KEY_PAYLOAD, null) ?: return@withContext null
        runCatching {
            when {
                raw.startsWith("GCM:") -> {
                    val parts = raw.split(':', limit = 3)
                    if (parts.size != 3) return@runCatching null
                    val iv = Base64.decode(parts[1], Base64.NO_WRAP)
                    val ct = Base64.decode(parts[2], Base64.NO_WRAP)
                    val cipher = Cipher.getInstance(TRANSFORMATION)
                    cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
                    val plain = String(cipher.doFinal(ct), StandardCharsets.UTF_8)
                    json.decodeFromString<StoredSubscriptionData>(plain)
                }
                raw.startsWith("B64:") -> {
                    val bytes = Base64.decode(raw.removePrefix("B64:"), Base64.NO_WRAP)
                    json.decodeFromString<StoredSubscriptionData>(String(bytes, StandardCharsets.UTF_8))
                }
                else -> null
            }
        }.getOrNull()
    }

    fun clear() {
        prefs.edit().remove(KEY_PAYLOAD).apply()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "viewtrack_subscription_aes_gcm"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KEY_PAYLOAD = "viewtrack.subscription.enc.v1"
    }
}
