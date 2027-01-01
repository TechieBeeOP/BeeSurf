package com.example.data.repository

import android.util.Base64
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encrypts and decrypts BeeSurf JSON backups that contain sensitive login cookies
 * using PBKDF2-HMAC-SHA256 key derivation and AES-256-GCM authenticated encryption.
 */
object BackupCrypto {
    private const val KDF_ALGO = "PBKDF2WithHmacSHA256"
    private const val CIPHER_ALGO = "AES/GCM/NoPadding"
    private const val DEFAULT_ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    private fun deriveKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance(KDF_ALGO)
        val keyBytes = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(keyBytes, "AES")
    }

    fun isEncryptedEnvelope(rawJson: String): Boolean {
        return try {
            val root = JSONObject(rawJson)
            root.optString("app") == "BeeSurf" && root.optBoolean("encrypted", false)
        } catch (_: Exception) {
            false
        }
    }

    fun encryptJson(plainJson: String, passphrase: String): String {
        val rng = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { rng.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { rng.nextBytes(it) }
        val key = deriveKey(passphrase, salt, DEFAULT_ITERATIONS)

        val cipher = Cipher.getInstance(CIPHER_ALGO)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))

        return JSONObject().apply {
            put("app", "BeeSurf")
            put("encrypted", true)
            put("schemaVersion", 2)
            put("kdf", KDF_ALGO)
            put("iterations", DEFAULT_ITERATIONS)
            put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("payload", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            put("exportedAt", System.currentTimeMillis())
        }.toString(2)
    }

    fun decryptEnvelope(rawJson: String, passphrase: String): String {
        val root = JSONObject(rawJson)
        if (root.optString("app") != "BeeSurf") {
            throw IllegalArgumentException("File is not a valid BeeSurf backup")
        }
        val iterations = root.optInt("iterations", DEFAULT_ITERATIONS)
        val salt = Base64.decode(root.getString("salt"), Base64.NO_WRAP)
        val iv = Base64.decode(root.getString("iv"), Base64.NO_WRAP)
        val ciphertext = Base64.decode(root.getString("payload"), Base64.NO_WRAP)

        val key = deriveKey(passphrase, salt, iterations)
        val cipher = Cipher.getInstance(CIPHER_ALGO)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plainBytes = cipher.doFinal(ciphertext)
        return String(plainBytes, Charsets.UTF_8)
    }
}
