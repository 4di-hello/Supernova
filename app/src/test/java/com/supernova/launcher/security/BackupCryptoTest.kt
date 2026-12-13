package com.supernova.launcher.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class BackupCryptoTest {

    // Faster iteration count within the enforced minimum bound so unit tests
    // stay snappy while still exercising the exact PBKDF2 + AES-GCM path.
    private val testIterations = BackupCrypto.MIN_ITERATIONS

    @Test
    fun `encrypt and decrypt round trips unicode JSON and zeroes password arrays`() {
        val plaintext = """{"version":1,"model":{"items":[{"label":"Büro 🚀"}]}}"""
        val encryptPass = "s3cur3-p@ssphrase!".toCharArray()
        val encrypted = BackupCrypto.encrypt(plaintext, encryptPass, iterations = testIterations)

        assertTrue(encryptPass.all { it == '\u0000' })
        assertTrue(BackupCrypto.isEncryptedPayload(encrypted))
        assertFalse(encrypted.contains("Büro"))

        val decryptPass = "s3cur3-p@ssphrase!".toCharArray()
        val decrypted = BackupCrypto.decrypt(encrypted, decryptPass)
        assertTrue(decryptPass.all { it == '\u0000' })
        assertEquals(plaintext, decrypted)
    }

    @Test
    fun `encrypt uses fresh random salt and IV on every call`() {
        val plaintext = """{"same":true}"""
        val first = BackupCrypto.encrypt(plaintext, "password123".toCharArray(), iterations = testIterations)
        val second = BackupCrypto.encrypt(plaintext, "password123".toCharArray(), iterations = testIterations)
        assertNotEquals(first, second)
    }

    @Test
    fun `wrong password throws BackupDecryptionException and still zeroes password`() {
        val encrypted = BackupCrypto.encrypt("""{"ok":1}""", "correct-horse".toCharArray(), iterations = testIterations)
        val wrong = "wrong-horse".toCharArray()
        val thrown = runCatching { BackupCrypto.decrypt(encrypted, wrong) }.exceptionOrNull()
        assertTrue(thrown is BackupDecryptionException)
        assertTrue(wrong.all { it == '\u0000' })
    }

    @Test
    fun `tampered ciphertext fails GCM authentication`() {
        val encrypted = BackupCrypto.encrypt(
            """{"secret":"layout"}""", "pass1234".toCharArray(), iterations = testIterations
        )
        val regex = Regex(""""ciphertext":"([^"]+)"""")
        val match = checkNotNull(regex.find(encrypted))
        val bytes = Base64.getDecoder().decode(match.groupValues[1])
        bytes[0] = (bytes[0].toInt() xor FLIP_MASK).toByte()
        val tampered = encrypted.replace(match.groupValues[1], Base64.getEncoder().encodeToString(bytes))

        val thrown = runCatching { BackupCrypto.decrypt(tampered, "pass1234".toCharArray()) }.exceptionOrNull()
        assertTrue(thrown is BackupDecryptionException)
    }

    private companion object {
        const val FLIP_MASK = 0xFF
    }

    @Test
    fun `tampered envelope metadata fails AAD or validation checks`() {
        val encrypted = BackupCrypto.encrypt("""{"ok":true}""", "pass1234".toCharArray(), iterations = testIterations)
        val tamperedIter = encrypted.replace("$testIterations", "${testIterations + 1}")
        assertTrue(
            runCatching { BackupCrypto.decrypt(tamperedIter, "pass1234".toCharArray()) }.exceptionOrNull()
                is BackupDecryptionException
        )

        val lowIter = encrypted.replace("$testIterations", "1000")
        assertTrue(
            runCatching { BackupCrypto.decrypt(lowIter, "pass1234".toCharArray()) }.exceptionOrNull()
                is BackupDecryptionException
        )

        val badVersion = encrypted.replace("\"supernovaEncrypted\":1", "\"supernovaEncrypted\":99")
        assertTrue(
            runCatching { BackupCrypto.decrypt(badVersion, "pass1234".toCharArray()) }.exceptionOrNull()
                is BackupDecryptionException
        )
    }

    @Test
    fun `isEncryptedPayload distinguishes encrypted envelopes from plain backups and garbage`() {
        val encrypted = BackupCrypto.encrypt("""{"v":1}""", "pass1234".toCharArray(), iterations = testIterations)
        assertTrue(BackupCrypto.isEncryptedPayload(encrypted))
        assertFalse(BackupCrypto.isEncryptedPayload("""{"version":1,"model":{},"prefs":{}}"""))
        assertFalse(BackupCrypto.isEncryptedPayload(""))
        assertFalse(BackupCrypto.isEncryptedPayload("not json at all"))
        assertFalse(BackupCrypto.isEncryptedPayload("""{"supernovaEncrypted":0}"""))
    }
}
