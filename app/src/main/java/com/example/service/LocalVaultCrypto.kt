package com.example.service

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Local at-rest AES-256-GCM encryption for note text fields, revision snapshots,
 * and files stored in the private vault directory. Uses AndroidKeyStore when available,
 * with a non-backed-up app-private fallback key for test/headless environments.
 */
object LocalVaultCrypto {
    private const val TAG = "LocalVaultCrypto"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "omnisave_local_vault_aes_v1"
    private const val FALLBACK_KEY_FILE = ".omnisave_vault_k1"
    private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val GCM_IV_BYTES = 12

    const val STRING_PREFIX = "enc:v1:"
    val FILE_MAGIC: ByteArray = "OMNIENC1".toByteArray(Charsets.US_ASCII)

    private val secureRandom = SecureRandom()
    @Volatile
    private var cachedKey: SecretKey? = null
    private val keyLock = Any()

    fun isEncryptedString(value: String?): Boolean =
        value != null && value.startsWith(STRING_PREFIX)

    fun isEncryptedFileBytes(bytes: ByteArray): Boolean {
        if (bytes.size < FILE_MAGIC.size + GCM_IV_BYTES + 16) return false
        for (i in FILE_MAGIC.indices) {
            if (bytes[i] != FILE_MAGIC[i]) return false
        }
        return true
    }

    fun encryptString(context: Context, plaintext: String): String {
        if (plaintext.isEmpty()) return ""
        if (isEncryptedString(plaintext)) return plaintext
        return runCatching {
            val encrypted = encryptBytes(context, plaintext.toByteArray(Charsets.UTF_8))
            STRING_PREFIX + Base64.encodeToString(encrypted, Base64.NO_WRAP)
        }.getOrElse { err ->
            Log.e(TAG, "Failed to encrypt string payload", err)
            plaintext
        }
    }

    fun encryptNullableString(context: Context, plaintext: String?): String? {
        if (plaintext == null) return null
        if (plaintext.isEmpty()) return ""
        return encryptString(context, plaintext)
    }

    fun decryptString(context: Context, stored: String, fallback: String = ""): String {
        if (stored.isEmpty()) return ""
        if (!isEncryptedString(stored)) return stored
        return runCatching {
            val payload = Base64.decode(stored.removePrefix(STRING_PREFIX), Base64.NO_WRAP)
            val plainBytes = decryptBytes(context, payload)
            String(plainBytes, Charsets.UTF_8)
        }.getOrElse { err ->
            Log.e(TAG, "Failed to decrypt stored string", err)
            fallback
        }
    }

    fun decryptNullableString(context: Context, stored: String?): String? {
        if (stored == null) return null
        if (stored.isEmpty()) return ""
        if (!isEncryptedString(stored)) return stored
        return runCatching {
            val payload = Base64.decode(stored.removePrefix(STRING_PREFIX), Base64.NO_WRAP)
            val plainBytes = decryptBytes(context, payload)
            String(plainBytes, Charsets.UTF_8)
        }.getOrElse { err ->
            Log.e(TAG, "Failed to decrypt nullable stored string", err)
            null
        }
    }

    fun encryptBytes(context: Context, plainBytes: ByteArray): ByteArray {
        if (isEncryptedFileBytes(plainBytes)) return plainBytes
        val key = getOrCreateKey(context)
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        require(iv != null && iv.size == GCM_IV_BYTES) {
            "Unexpected GCM IV length: ${iv?.size ?: -1}"
        }
        val ciphertext = cipher.doFinal(plainBytes)
        return ByteArray(FILE_MAGIC.size + iv.size + ciphertext.size).apply {
            System.arraycopy(FILE_MAGIC, 0, this, 0, FILE_MAGIC.size)
            System.arraycopy(iv, 0, this, FILE_MAGIC.size, iv.size)
            System.arraycopy(ciphertext, 0, this, FILE_MAGIC.size + iv.size, ciphertext.size)
        }
    }

    fun decryptBytes(context: Context, storedBytes: ByteArray): ByteArray {
        if (!isEncryptedFileBytes(storedBytes)) return storedBytes
        val offsetIv = FILE_MAGIC.size
        val offsetCipher = offsetIv + GCM_IV_BYTES
        val iv = storedBytes.copyOfRange(offsetIv, offsetCipher)
        val ciphertext = storedBytes.copyOfRange(offsetCipher, storedBytes.size)
        val key = getOrCreateKey(context)
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(ciphertext)
    }

    private fun getOrCreateKey(context: Context): SecretKey {
        cachedKey?.let { return it }
        synchronized(keyLock) {
            cachedKey?.let { return it }
            val resolved = loadOrGenerateAndroidKeyStoreKey() ?: loadOrCreateFallbackKey(context)
            cachedKey = resolved
            return resolved
        }
    }

    private fun loadOrGenerateAndroidKeyStoreKey(): SecretKey? {
        return runCatching {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER)
            keyStore.load(null)
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) return existing

            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
            keyGen.init(spec)
            keyGen.generateKey()
        }.getOrNull()
    }

    private fun loadOrCreateFallbackKey(context: Context): SecretKey {
        val dir = runCatching { context.noBackupFilesDir }.getOrNull() ?: context.filesDir
        dir.mkdirs()
        val keyFile = File(dir, FALLBACK_KEY_FILE)
        val rawBytes = if (keyFile.exists() && keyFile.length() == 32L) {
            keyFile.readBytes()
        } else {
            ByteArray(32).also { generated ->
                secureRandom.nextBytes(generated)
                runCatching { keyFile.writeBytes(generated) }
            }
        }
        return SecretKeySpec(rawBytes, "AES")
    }
}
