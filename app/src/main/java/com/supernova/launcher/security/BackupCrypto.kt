package com.supernova.launcher.security

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class BackupDecryptionException(message: String, cause: Throwable? = null) : Exception(message, cause)

// Password-based AES-256-GCM encryption for optional encrypted backup exports
// and imports. Uses only platform JCA primitives (PBKDF2WithHmacSHA256 +
// AES/GCM/NoPadding) with authenticated envelope metadata and zero external
// dependencies.
object BackupCrypto {

    const val FORMAT_VERSION = 1
    const val MIN_PASSWORD_LENGTH = 6
    const val DEFAULT_ITERATIONS = 310_000
    const val MIN_ITERATIONS = 100_000
    const val MAX_ITERATIONS = 1_000_000

    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val CIPHER_ALGORITHM = "AES/GCM/NoPadding"
    private const val KEY_ALGORITHM = "AES"
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val MARKER_FIELD = "supernovaEncrypted"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val secureRandom = SecureRandom()

    @Serializable
    internal data class Envelope(
        val supernovaEncrypted: Int,
        val kdf: String,
        val iterations: Int,
        val salt: String,
        val iv: String,
        val ciphertext: String
    )

    fun isEncryptedPayload(raw: String): Boolean {
        val trimmed = raw.trimStart()
        val version = if (trimmed.startsWith('{') && trimmed.contains("\"$MARKER_FIELD\"")) {
            runCatching {
                (json.parseToJsonElement(trimmed) as? JsonObject)
                    ?.get(MARKER_FIELD)?.jsonPrimitive?.intOrNull
            }.getOrNull()
        } else {
            null
        }
        return (version ?: 0) > 0
    }

    fun encrypt(
        plaintext: String,
        password: CharArray,
        iterations: Int = DEFAULT_ITERATIONS
    ): String = try {
        require(password.isNotEmpty()) { "password must not be empty" }
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) { "iterations out of safe bounds" }
        val salt = ByteArray(SALT_BYTES).also(secureRandom::nextBytes)
        val iv = ByteArray(IV_BYTES).also(secureRandom::nextBytes)
        val keyBytes = deriveKey(password, salt, iterations)
        try {
            val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, KEY_ALGORITHM), GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(aadBytes(FORMAT_VERSION, KDF_ALGORITHM, iterations))
            val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            val encoder = Base64.getEncoder()
            val envelope = Envelope(
                supernovaEncrypted = FORMAT_VERSION,
                kdf = KDF_ALGORITHM,
                iterations = iterations,
                salt = encoder.encodeToString(salt),
                iv = encoder.encodeToString(iv),
                ciphertext = encoder.encodeToString(encrypted)
            )
            json.encodeToString(Envelope.serializer(), envelope)
        } finally {
            keyBytes.fill(0)
        }
    } finally {
        password.fill('\u0000')
    }

    fun decrypt(envelopeJson: String, password: CharArray): String = try {
        val envelope = parseAndValidateEnvelope(envelopeJson)
        val decoder = Base64.getDecoder()
        val salt = decodeField(decoder, envelope.salt, SALT_BYTES, "salt")
        val iv = decodeField(decoder, envelope.iv, IV_BYTES, "iv")
        val ciphertext = runCatching { decoder.decode(envelope.ciphertext) }
            .getOrElse { throw BackupDecryptionException("malformed ciphertext", it) }
        if (ciphertext.size <= TAG_BITS / Byte.SIZE_BITS) {
            throw BackupDecryptionException("truncated ciphertext")
        }
        val keyBytes = deriveKey(password, salt, envelope.iterations)
        try {
            val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, KEY_ALGORITHM), GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(aadBytes(envelope.supernovaEncrypted, envelope.kdf, envelope.iterations))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (e: GeneralSecurityException) {
            throw BackupDecryptionException("wrong password or tampered backup", e)
        } finally {
            keyBytes.fill(0)
        }
    } finally {
        password.fill('\u0000')
    }

    private fun parseAndValidateEnvelope(raw: String): Envelope {
        val envelope = runCatching { json.decodeFromString(Envelope.serializer(), raw) }
            .getOrElse { throw BackupDecryptionException("invalid encrypted backup envelope", it) }
        val error = when {
            envelope.supernovaEncrypted != FORMAT_VERSION -> "unsupported encrypted backup version"
            envelope.kdf != KDF_ALGORITHM -> "unsupported key derivation algorithm"
            envelope.iterations !in MIN_ITERATIONS..MAX_ITERATIONS -> "unsupported KDF iteration count"
            else -> null
        }
        if (error != null) throw BackupDecryptionException(error)
        return envelope
    }

    private fun decodeField(
        decoder: Base64.Decoder,
        encoded: String,
        expectedBytes: Int,
        label: String
    ): ByteArray {
        val decoded = runCatching { decoder.decode(encoded) }
            .getOrElse { throw BackupDecryptionException("malformed $label", it) }
        if (decoded.size != expectedBytes) throw BackupDecryptionException("invalid $label length")
        return decoded
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance(KDF_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            password.fill('\u0000')
        }
    }

    private fun aadBytes(version: Int, kdf: String, iterations: Int): ByteArray =
        "supernova:v$version:$kdf:$iterations".toByteArray(Charsets.UTF_8)
}
