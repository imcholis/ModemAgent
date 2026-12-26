package com.modemagent.core

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Password hashing for HTTP API authentication.
 * Stores only a PBKDF2-HMAC-SHA1 hash with a random 16-byte salt:
 * `pbkdf2-sha1$<iterations>$<saltHex>$<hashHex>`.
 * Pure Kotlin (no Android APIs) so it is unit-testable on the JVM.
 */
object PasswordAuth {
    const val DEFAULT_PASSWORD = "123456"
    const val MIN_LENGTH = 6
    const val MAX_LENGTH = 128
    const val ITERATIONS = 10_000

    private const val PREFIX = "pbkdf2-sha1"
    private const val SALT_BYTES = 16
    private const val HASH_BITS = 256
    private const val HASH_BYTES = HASH_BITS / 8
    private const val HEX = "0123456789abcdef"

    private data class Parsed(val iterations: Int, val salt: ByteArray, val hash: ByteArray)

    fun createHash(
        password: String,
        iterations: Int = ITERATIONS,
        salt: ByteArray = newSalt()
    ): String {
        val hash = derive(password, salt, iterations)
        return "$PREFIX\$$iterations\$${hex(salt)}\$${hex(hash)}"
    }

    fun verifyHash(encoded: String, password: String): Boolean {
        if (encoded.isBlank() || password.isEmpty()) return false
        val parsed = parse(encoded) ?: return false
        return try {
            val got = derive(password, parsed.salt, parsed.iterations)
            MessageDigest.isEqual(parsed.hash, got)
        } catch (_: Throwable) {
            false
        }
    }

    fun isValidHash(encoded: String): Boolean = parse(encoded) != null

    /** Returns an error message for an invalid new password, or null when valid. */
    fun validateNewPassword(password: String): String? {
        if (password.length < MIN_LENGTH) return "Password minimal $MIN_LENGTH karakter"
        if (password.length > MAX_LENGTH) return "Password maksimal $MAX_LENGTH karakter"
        if (password.any { it.isISOControl() }) return "Password mengandung karakter tidak valid"
        return null
    }

    private fun parse(encoded: String): Parsed? {
        val parts = encoded.split('$')
        if (parts.size != 4 || parts[0] != PREFIX) return null
        val iterations = parts[1].toIntOrNull() ?: return null
        if (iterations !in 1_000..600_000) return null
        val salt = unhex(parts[2]) ?: return null
        val hash = unhex(parts[3]) ?: return null
        if (salt.size != SALT_BYTES || hash.size != HASH_BYTES) return null
        return Parsed(iterations, salt, hash)
    }

    private fun derive(password: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, HASH_BITS)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
                .generateSecret(spec)
                .encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun newSalt(): ByteArray {
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)
        return salt
    }

    private fun hex(bytes: ByteArray): String {
        val out = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            out.append(HEX[v ushr 4]).append(HEX[v and 0x0F])
        }
        return out.toString()
    }

    private fun unhex(s: String): ByteArray? {
        if (s.isEmpty() || s.length % 2 != 0) return null
        val out = ByteArray(s.length / 2)
        for (i in out.indices) {
            val hi = hexDigit(s[i * 2]) ?: return null
            val lo = hexDigit(s[i * 2 + 1]) ?: return null
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }

    private fun hexDigit(c: Char): Int? = when (c) {
        in '0'..'9' -> c - '0'
        in 'a'..'f' -> c - 'a' + 10
        in 'A'..'F' -> c - 'A' + 10
        else -> null
    }
}
