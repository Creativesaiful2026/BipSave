package com.bipsave.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Parameterized Room DAO for `download_tasks`.
 */
@Dao
interface DownloadTaskDao {
  @Query("SELECT * FROM download_tasks ORDER BY createdAt DESC")
  fun observeAllTasks(): Flow<List<DownloadTaskEntity>>

  @Query("SELECT * FROM download_tasks WHERE identityKey = :identityKey ORDER BY createdAt DESC LIMIT 1")
  suspend fun findLatestByIdentity(identityKey: String): DownloadTaskEntity?

  @Query("SELECT * FROM download_tasks WHERE id = :id LIMIT 1")
  suspend fun findById(id: String): DownloadTaskEntity?

  @Query("SELECT * FROM download_tasks WHERE status = :status ORDER BY createdAt ASC")
  suspend fun findByStatus(status: String): List<DownloadTaskEntity>

  @Query("SELECT * FROM download_tasks WHERE status IN ('PENDING', 'RUNNING') ORDER BY createdAt ASC")
  suspend fun findActiveOrPending(): List<DownloadTaskEntity>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(entity: DownloadTaskEntity)

  @Query(
    """
    UPDATE download_tasks
    SET status = :status,
        errorCode = :errorCode,
        errorMessage = :errorMessage,
        isWaitingForNetwork = :isWaitingForNetwork,
        speedBytesPerSec = :speedBytesPerSec,
        updatedAt = :updatedAt
    WHERE id = :id
    """,
  )
  suspend fun updateState(
    id: String,
    status: String,
    errorCode: String?,
    errorMessage: String?,
    isWaitingForNetwork: Boolean,
    speedBytesPerSec: Long,
    updatedAt: Long,
  )

  @Query(
    """
    UPDATE download_tasks
    SET bytesDownloaded = :bytesDownloaded,
        totalBytes = :totalBytes,
        speedBytesPerSec = :speedBytesPerSec,
        etag = COALESCE(:etag, etag),
        lastModified = COALESCE(:lastModified, lastModified),
        targetFileName = COALESCE(:targetFileName, targetFileName),
        destinationPath = COALESCE(:destinationPath, destinationPath),
        updatedAt = :updatedAt
    WHERE id = :id
    """,
  )
  suspend fun updateProgress(
    id: String,
    bytesDownloaded: Long,
    totalBytes: Long?,
    speedBytesPerSec: Long,
    etag: String?,
    lastModified: String?,
    targetFileName: String?,
    destinationPath: String?,
    updatedAt: Long,
  )

  @Query(
    """
    UPDATE download_tasks
    SET bytesDownloaded = 0,
        etag = :etag,
        lastModified = :lastModified,
        totalBytes = :totalBytes,
        updatedAt = :updatedAt
    WHERE id = :id
    """,
  )
  suspend fun resetForRestart(
    id: String,
    etag: String?,
    lastModified: String?,
    totalBytes: Long?,
    updatedAt: Long,
  )

  @Query(
    """
    UPDATE download_tasks
    SET retryCount = :retryCount,
        status = :status,
        errorCode = :errorCode,
        errorMessage = :errorMessage,
        speedBytesPerSec = 0,
        isWaitingForNetwork = :isWaitingForNetwork,
        updatedAt = :updatedAt
    WHERE id = :id
    """,
  )
  suspend fun updateRetryState(
    id: String,
    retryCount: Int,
    status: String,
    errorCode: String?,
    errorMessage: String?,
    isWaitingForNetwork: Boolean,
    updatedAt: Long,
  )

  @Query(
    """
    UPDATE download_tasks
    SET status = 'COMPLETED',
        filePath = :filePath,
        targetFileName = :targetFileName,
        bytesDownloaded = :bytesDownloaded,
        totalBytes = :totalBytes,
        speedBytesPerSec = 0,
        isWaitingForNetwork = 0,
        errorCode = NULL,
        errorMessage = NULL,
        isUnread = 1,
        finishedAt = :finishedAt,
        updatedAt = :finishedAt
    WHERE id = :id
    """,
  )
  suspend fun markCompleted(
    id: String,
    filePath: String,
    targetFileName: String,
    bytesDownloaded: Long,
    totalBytes: Long?,
    finishedAt: Long,
  )

  @Query("UPDATE download_tasks SET isUnread = 0, updatedAt = :updatedAt WHERE id = :id")
  suspend fun markRead(id: String, updatedAt: Long)

  @Query("UPDATE download_tasks SET isUnread = 0, updatedAt = :updatedAt WHERE status = 'COMPLETED' AND isUnread = 1")
  suspend fun markAllCompletedRead(updatedAt: Long)

  @Query(
    """
    UPDATE download_tasks
    SET status = 'PAUSED',
        errorCode = 'INTERRUPTED',
        errorMessage = :errorMessage,
        speedBytesPerSec = 0,
        isWaitingForNetwork = 0,
        updatedAt = :updatedAt
    WHERE status = 'RUNNING'
    """,
  )
  suspend fun convertStaleRunningToPaused(errorMessage: String, updatedAt: Long): Int

  @Query(
    """
    UPDATE download_tasks
    SET title = :title,
        targetFileName = :targetFileName,
        filePath = :filePath,
        updatedAt = :updatedAt
    WHERE id = :id
    """,
  )
  suspend fun updateRenamedFile(
    id: String,
    title: String,
    targetFileName: String,
    filePath: String,
    updatedAt: Long,
  )

  @Query("DELETE FROM download_tasks WHERE id = :id")
  suspend fun deleteById(id: String)
}
