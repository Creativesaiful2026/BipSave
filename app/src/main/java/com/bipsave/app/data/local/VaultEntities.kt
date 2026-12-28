package com.bipsave.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Single-row Vault key-wrap configuration (`id = 1`).
 * Never stores plaintext password, plaintext DEK, or plaintext file/title data.
 */
@Entity(tableName = "vault_config")
data class VaultConfigEntity(
  @PrimaryKey val id: Int = 1,
  val kdfSaltBase64: String,
  val kdfIterations: Int,
  val deviceWrappedDekBase64: String,
  val deviceWrapIvBase64: String,
  val failedAttempts: Int = 0,
  val lockoutUntilMillis: Long = 0L,
  val autoLockTimeoutSeconds: Int = 60,
  val createdAt: Long,
  val updatedAt: Long,
)

/**
 * Opaque Vault item record stored at rest.
 * Titles, original filenames, and MIME types live strictly inside [encryptedMetaBlob]
 * (AES-256-GCM authenticated with [id] as AAD).
 */
@Entity(
  tableName = "vault_items",
  indices = [
    Index(value = ["deletedAt"]),
    Index(value = ["createdAt"]),
  ],
)
data class VaultItemEntity(
  @PrimaryKey val id: String,
  val mediaCategory: String,
  val encryptedFileName: String,
  val encryptedMetaBlob: String,
  val sizeBytes: Long,
  val createdAt: Long,
  val deletedAt: Long? = null,
)
