package com.modemagent.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordAuthTest {
    @Test
    fun hashVerifiesCorrectPasswordAndRejectsWrong() {
        val encoded = PasswordAuth.createHash("secret123", iterations = 1_000)
        assertTrue(PasswordAuth.isValidHash(encoded))
        assertTrue(encoded.startsWith("pbkdf2-sha1\$1000\$"))
        assertFalse(encoded.contains("secret123"))
        assertTrue(PasswordAuth.verifyHash(encoded, "secret123"))
        assertFalse(PasswordAuth.verifyHash(encoded, "secret124"))
        assertFalse(PasswordAuth.verifyHash(encoded, ""))
    }

    @Test
    fun defaultPasswordHashVerifies() {
        val encoded = PasswordAuth.createHash(PasswordAuth.DEFAULT_PASSWORD, iterations = 1_000)
        assertTrue(PasswordAuth.verifyHash(encoded, "123456"))
        assertFalse(PasswordAuth.verifyHash(encoded, "12345"))
    }

    @Test
    fun randomSaltMakesSamePasswordHashesDifferent() {
        val a = PasswordAuth.createHash("same-password", iterations = 1_000)
        val b = PasswordAuth.createHash("same-password", iterations = 1_000)
        assertNotEquals(a, b)
        assertTrue(PasswordAuth.verifyHash(a, "same-password"))
        assertTrue(PasswordAuth.verifyHash(b, "same-password"))
    }

    @Test
    fun explicitSaltIsDeterministic() {
        val salt = ByteArray(16) { (it + 1).toByte() }
        assertEquals(
            PasswordAuth.createHash("abc123", iterations = 1_000, salt = salt),
            PasswordAuth.createHash("abc123", iterations = 1_000, salt = salt)
        )
    }

    @Test
    fun malformedHashesAreRejected() {
        assertFalse(PasswordAuth.isValidHash(""))
        assertFalse(PasswordAuth.isValidHash("plaintext"))
        assertFalse(PasswordAuth.isValidHash("pbkdf2-sha1\$999\$00\$00"))
        assertFalse(PasswordAuth.isValidHash("pbkdf2-sha1\$1000\$zzzz\$zzzz"))
        assertFalse(PasswordAuth.verifyHash("garbage", "123456"))
    }

    @Test
    fun newPasswordRules() {
        assertTrue(PasswordAuth.validateNewPassword("12345") != null)
        assertTrue(PasswordAuth.validateNewPassword("123456") == null)
        assertTrue(PasswordAuth.validateNewPassword("a".repeat(128)) == null)
        assertTrue(PasswordAuth.validateNewPassword("a".repeat(129)) != null)
        assertTrue(PasswordAuth.validateNewPassword("abc\u0001def") != null)
    }
}
