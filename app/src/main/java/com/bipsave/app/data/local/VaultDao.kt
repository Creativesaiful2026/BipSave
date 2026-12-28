package com.bipsave.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Parameterized Room DAO for `vault_config` and opaque `vault_items`.
 */
@Dao
interface VaultDao {
  @Query("SELECT * FROM vault_config WHERE id = 1 LIMIT 1")
  fun observeConfig(): Flow<VaultConfigEntity?>

  @Query("SELECT * FROM vault_config WHERE id = 1 LIMIT 1")
  suspend fun getConfig(): VaultConfigEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertConfig(config: VaultConfigEntity)

  @Query("UPDATE vault_config SET failedAttempts = :attempts, lockoutUntilMillis = :lockoutUntil, updatedAt = :updatedAt WHERE id = 1")
  suspend fun updateFailedAttempts(attempts: Int, lockoutUntil: Long, updatedAt: Long)

  @Query("UPDATE vault_config SET autoLockTimeoutSeconds = :timeoutSeconds, updatedAt = :updatedAt WHERE id = 1")
  suspend fun updateAutoLockTimeout(timeoutSeconds: Int, updatedAt: Long)

  @Query("SELECT * FROM vault_items WHERE deletedAt IS NULL ORDER BY createdAt DESC")
  fun observeActiveItems(): Flow<List<VaultItemEntity>>

  @Query("SELECT * FROM vault_items WHERE deletedAt IS NULL ORDER BY createdAt DESC")
  suspend fun getActiveItemsSnapshot(): List<VaultItemEntity>

  @Query("SELECT * FROM vault_items WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
  fun observeTrashedItems(): Flow<List<VaultItemEntity>>

  @Query("SELECT * FROM vault_items WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
  suspend fun getTrashedItemsSnapshot(): List<VaultItemEntity>

  @Query("SELECT * FROM vault_items WHERE id = :id LIMIT 1")
  suspend fun findItemById(id: String): VaultItemEntity?

  @Query("SELECT * FROM vault_items WHERE deletedAt IS NOT NULL AND deletedAt <= :cutoffMillis")
  suspend fun findExpiredTrash(cutoffMillis: Long): List<VaultItemEntity>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertItem(item: VaultItemEntity)

  @Query("UPDATE vault_items SET deletedAt = :deletedAt WHERE id = :id")
  suspend fun markDeleted(id: String, deletedAt: Long?)

  @Query("DELETE FROM vault_items WHERE id = :id")
  suspend fun deleteItemById(id: String)
}
