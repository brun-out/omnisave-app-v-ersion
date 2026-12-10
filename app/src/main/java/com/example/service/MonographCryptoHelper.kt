package com.example.service

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class EncryptedMonographPayload(
    val ciphertextBase64: String,
    val saltBase64: String,
    val ivBase64: String
)

data class DecryptedMonographContent(
    val content: String,
    val tags: List<String>,
    val externalUrl: String?
)

/**
 * PBKDF2-HMAC-SHA256 (100,000 iterations) + AES-256-GCM encryption compatible with
 * browser Web Crypto API so password-protected Monographs are decrypted strictly on the client.
 */
object MonographCryptoHelper {
    private const val PBKDF2_ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12

    private val secureRandom = SecureRandom()

    fun encrypt(
        password: String,
        content: String,
        tags: List<String>,
        externalUrl: String?
    ): EncryptedMonographPayload {
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val keyBytes = deriveAesKey(password, salt)
        val secretKey = SecretKeySpec(keyBytes, "AES")

        val payloadJson = JSONObject().apply {
            put("content", content)
            put("tags", JSONArray(tags))
            if (!externalUrl.isNullOrBlank()) {
                put("externalUrl", externalUrl)
            }
        }.toString()

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(payloadJson.toByteArray(Charsets.UTF_8))

        return EncryptedMonographPayload(
            ciphertextBase64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP),
            saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP),
            ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        )
    }

    fun decrypt(
        password: String,
        ciphertextBase64: String,
        saltBase64: String,
        ivBase64: String
    ): DecryptedMonographContent {
        val salt = Base64.decode(saltBase64, Base64.NO_WRAP)
        val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
        val ciphertext = Base64.decode(ciphertextBase64, Base64.NO_WRAP)

        val keyBytes = deriveAesKey(password, salt)
        val secretKey = SecretKeySpec(keyBytes, "AES")

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plaintextBytes = cipher.doFinal(ciphertext)
        val json = JSONObject(String(plaintextBytes, Charsets.UTF_8))

        val tagsArray = json.optJSONArray("tags")
        val parsedTags = buildList {
            if (tagsArray != null) {
                for (i in 0 until tagsArray.length()) {
                    val value = tagsArray.optString(i).trim()
                    if (value.isNotEmpty()) add(value)
                }
            }
        }
        val parsedExternalUrl = json.optString("externalUrl").takeIf { it.isNotBlank() }

        return DecryptedMonographContent(
            content = json.optString("content"),
            tags = parsedTags,
            externalUrl = parsedExternalUrl
        )
    }

    private fun deriveAesKey(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
