package com.bipsave.app.domain.vault

import java.util.Locale

enum class VaultMediaCategory(val storageKey: String) {
  IMAGE("IMAGE"),
  VIDEO("VIDEO"),
  AUDIO("AUDIO"),
  FILE("FILE");

  companion object {
    fun fromMimeType(mimeType: String?, fileName: String? = null): VaultMediaCategory {
      val mime = mimeType?.lowercase(Locale.US).orEmpty()
      val ext = fileName?.substringAfterLast('.', "")?.lowercase(Locale.US).orEmpty()
      return when {
        mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic") -> IMAGE
        mime.startsWith("video/") || ext in setOf("mp4", "mkv", "webm", "mov", "avi", "3gp") -> VIDEO
        mime.startsWith("audio/") || ext in setOf("mp3", "m4a", "aac", "ogg", "wav", "flac", "opus") -> AUDIO
        else -> FILE
      }
    }

    fun fromStorageKey(key: String): VaultMediaCategory =
      entries.firstOrNull { it.storageKey == key } ?: FILE
  }
}

/**
 * Decrypted in-memory representation of a Vault item.
 * Exists strictly while the Vault is unlocked; cleared immediately on lock/background.
 */
data class VaultItem(
  val id: String,
  val category: VaultMediaCategory,
  val encryptedFileName: String,
  val title: String,
  val originalFileName: String,
  val mimeType: String,
  val sizeBytes: Long,
  val createdAt: Long,
  val deletedAt: Long?,
)

enum class VaultPasswordStrength {
  TOO_SHORT,
  WEAK,
  FAIR,
  STRONG,
}

object VaultPasswordPolicy {
  const val MIN_LENGTH = 8

  fun evaluate(password: String): VaultPasswordStrength {
    if (password.length < MIN_LENGTH) return VaultPasswordStrength.TOO_SHORT
    var classes = 0
    if (password.any { it.isLowerCase() }) classes++
    if (password.any { it.isUpperCase() }) classes++
    if (password.any { it.isDigit() }) classes++
    if (password.any { !it.isLetterOrDigit() }) classes++

    return when {
      password.length >= 12 && classes >= 3 -> VaultPasswordStrength.STRONG
      password.length >= 10 && classes >= 2 -> VaultPasswordStrength.FAIR
      classes >= 2 -> VaultPasswordStrength.FAIR
      else -> VaultPasswordStrength.WEAK
    }
  }

  fun isAcceptableForSetup(password: String, confirmation: String): Boolean =
    password.length >= MIN_LENGTH && password == confirmation
}

/**
 * Persistent rate-limiting policy for failed Vault unlock attempts.
 */
object VaultRateLimiter {
  const val FREE_ATTEMPTS = 3

  fun lockoutDurationMillisForAttempts(failedAttempts: Int): Long =
    when {
      failedAttempts <= FREE_ATTEMPTS -> 0L
      failedAttempts == 4 -> 5_000L
      failedAttempts == 5 -> 15_000L
      failedAttempts == 6 -> 30_000L
      failedAttempts == 7 -> 60_000L
      else -> 300_000L
    }

  fun remainingLockoutMillis(lockoutUntilMillis: Long, nowMillis: Long): Long =
    (lockoutUntilMillis - nowMillis).coerceAtLeast(0L)
}

/**
 * 30-day Vault Trash retention policy (no WorkManager/boot permission required).
 */
object VaultTrashPolicy {
  const val RETENTION_MILLIS: Long = 30L * 24L * 60L * 60L * 1_000L

  fun cutoffMillis(nowMillis: Long): Long = nowMillis - RETENTION_MILLIS

  fun isExpired(deletedAtMillis: Long?, nowMillis: Long): Boolean =
    deletedAtMillis != null && deletedAtMillis <= cutoffMillis(nowMillis)
}

object VaultAutoLockOptions {
  val supportedSeconds: List<Int> = listOf(30, 60, 180, 300)
  const val DEFAULT_SECONDS: Int = 60
}
