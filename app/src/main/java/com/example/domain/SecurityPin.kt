package com.example.domain

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom

object SecurityPin {
    private const val SALT_BYTES = 16
    private const val HASH_ITERATIONS = 1000
    private val PIN_REGEX = Regex("^\\d+$")

    fun isValidPinFormat(pin: String): Boolean {
        return pin.length in 4..6 && PIN_REGEX.matches(pin)
    }

    private fun bytesToHex(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            sb.append(((b.toInt() ushr 4) and 0xF).toString(16))
            sb.append((b.toInt() and 0xF).toString(16))
        }
        return sb.toString()
    }

    private fun hexToBytes(hex: String): ByteArray? {
        if (hex.isEmpty() || hex.length % 2 != 0) return null
        val out = ByteArray(hex.length / 2)
        for (i in out.indices) {
            val valInt = hex.substring(i * 2, i * 2 + 2).toIntOrNull(16) ?: return null
            out[i] = valInt.toByte()
        }
        return out
    }

    private fun computeDigest(pin: String, salt: ByteArray): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        val pinBytes = pin.toByteArray(StandardCharsets.UTF_8)

        digest.reset()
        digest.update(salt)
        digest.update(pinBytes)
        var current = digest.digest()

        for (i in 1 until HASH_ITERATIONS) {
            digest.reset()
            digest.update(salt)
            digest.update(current)
            current = digest.digest()
        }
        return current
    }

    fun hashPin(pin: String): String {
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)
        val digest = computeDigest(pin, salt)
        return "${bytesToHex(salt)}:${bytesToHex(digest)}"
    }

    fun verifyPin(pin: String, storedHash: String): Boolean {
        val parts = storedHash.split(':')
        if (parts.size != 2) return false
        val salt = hexToBytes(parts[0]) ?: return false
        val expected = hexToBytes(parts[1]) ?: return false
        val actual = computeDigest(pin, salt)
        return MessageDigest.isEqual(expected, actual)
    }
}
