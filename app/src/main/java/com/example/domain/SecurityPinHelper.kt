package com.example.domain

import java.security.MessageDigest
import java.security.SecureRandom

object SecurityPinHelper {
    private const val SALT_BYTES = 16
    private const val HASH_ITERATIONS = 1000
    private val secureRandom = SecureRandom()

    fun isValidPinFormat(pin: String): Boolean {
        return pin.length in 4..6 && pin.all { it.isDigit() }
    }

    fun hashPin(pin: String): String {
        val salt = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(salt)
        val digest = computeDigest(pin, salt)
        return "${salt.toHex()}:${digest.toHex()}"
    }

    fun verifyPin(pin: String, storedHash: String): Boolean {
        val parts = storedHash.split(':')
        if (parts.size != 2) return false
        val salt = parts[0].hexToBytesOrNull() ?: return false
        val expected = parts[1].hexToBytesOrNull() ?: return false
        val actual = computeDigest(pin, salt)
        return MessageDigest.isEqual(expected, actual)
    }

    private fun computeDigest(pin: String, salt: ByteArray): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(salt)
        var result = md.digest(pin.toByteArray(Charsets.UTF_8))
        repeat(HASH_ITERATIONS - 1) {
            md.reset()
            md.update(salt)
            result = md.digest(result)
        }
        return result
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.hexToBytesOrNull(): ByteArray? {
        if (length % 2 != 0 || isEmpty()) return null
        return try {
            ByteArray(length / 2) { idx ->
                substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
            }
        } catch (_: NumberFormatException) {
            null
        }
    }
}
