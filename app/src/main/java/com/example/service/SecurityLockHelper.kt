package com.example.service

import android.util.Base64
import com.example.data.model.AppLockAuthType
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlin.math.ceil

object SecurityLockHelper {
    private val random = SecureRandom()

    const val MAX_ATTEMPTS_BEFORE_COOLDOWN = 5
    const val MIN_PASSWORD_LENGTH = 4

    fun generateSaltBase64(): String {
        val salt = ByteArray(16)
        random.nextBytes(salt)
        return Base64.encodeToString(salt, Base64.NO_WRAP)
    }

    fun isValidNumericPin(pin: String, requiredLength: Int): Boolean {
        if (requiredLength != 4 && requiredLength != 6) return false
        return pin.length == requiredLength && pin.all { it.isDigit() }
    }

    fun isValidCustomPassword(password: String): Boolean {
        return password.length >= MIN_PASSWORD_LENGTH && password.isNotBlank()
    }

    fun isValidCredential(secret: String, authType: AppLockAuthType): Boolean = when (authType) {
        AppLockAuthType.PIN_4 -> isValidNumericPin(secret, 4)
        AppLockAuthType.PIN_6 -> isValidNumericPin(secret, 6)
        AppLockAuthType.PASSWORD -> isValidCustomPassword(secret)
    }

    fun computeCooldownDurationMs(failedAttempts: Int): Long {
        if (failedAttempts < MAX_ATTEMPTS_BEFORE_COOLDOWN) return 0L
        return when (failedAttempts) {
            5 -> 30_000L
            6 -> 60_000L
            else -> 120_000L
        }
    }

    fun remainingCooldownSeconds(lockoutUntilMs: Long, nowMs: Long = System.currentTimeMillis()): Int {
        if (lockoutUntilMs <= nowMs) return 0
        return ceil((lockoutUntilMs - nowMs) / 1000.0).toInt().coerceAtLeast(1)
    }

    fun hashSecret(secret: String, saltBase64: String): String {
        val salt = runCatching { Base64.decode(saltBase64, Base64.NO_WRAP) }
            .getOrElse { saltBase64.toByteArray(Charsets.UTF_8) }
        return runCatching {
            val spec = PBEKeySpec(secret.toCharArray(), salt, 10_000, 256)
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val bytes = factory.generateSecret(spec).encoded
            Base64.encodeToString(bytes, Base64.NO_WRAP)
        }.getOrElse {
            val digest = MessageDigest.getInstance("SHA-256")
            digest.update(salt)
            val bytes = digest.digest(secret.toByteArray(Charsets.UTF_8))
            Base64.encodeToString(bytes, Base64.NO_WRAP)
        }
    }

    fun verifySecret(candidate: String, saltBase64: String?, expectedHashBase64: String?): Boolean {
        if (saltBase64.isNullOrBlank() || expectedHashBase64.isNullOrBlank()) return false
        val actual = hashSecret(candidate, saltBase64)
        return MessageDigest.isEqual(
            actual.toByteArray(Charsets.UTF_8),
            expectedHashBase64.toByteArray(Charsets.UTF_8)
        )
    }

    fun createCombinedPasswordHash(password: String): String {
        val salt = generateSaltBase64()
        val hash = hashSecret(password, salt)
        return "$salt:$hash"
    }

    fun verifyCombinedPasswordHash(candidate: String, combined: String?): Boolean {
        if (combined.isNullOrBlank() || !combined.contains(":")) return false
        val parts = combined.split(":", limit = 2)
        if (parts.size != 2) return false
        return verifySecret(candidate, parts[0], parts[1])
    }
}
