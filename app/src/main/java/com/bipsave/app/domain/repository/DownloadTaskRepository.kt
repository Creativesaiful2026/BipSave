package com.bipsave.app.domain.repository

import com.bipsave.app.domain.model.DownloadTask
import com.bipsave.app.domain.model.DownloadTaskStatus
import com.bipsave.app.domain.model.EnqueueRequest
import com.bipsave.app.domain.model.EnqueueResult
import kotlinx.coroutines.flow.StateFlow

/**
 * Repository contract managing the Room-backed `download_tasks` queue and state transitions.
 */
interface DownloadTaskRepository {
  val tasks: StateFlow<List<DownloadTask>>

  suspend fun findExistingByIdentity(identityKey: String): DownloadTask?

  suspend fun getById(id: String): DownloadTask?

  suspend fun findByStatus(status: DownloadTaskStatus): List<DownloadTask>

  suspend fun findActiveOrPending(): List<DownloadTask>

  suspend fun enqueueTask(request: EnqueueRequest): EnqueueResult

  suspend fun updateState(
    id: String,
    status: DownloadTaskStatus,
    errorCode: String? = null,
    errorMessage: String? = null,
    isWaitingForNetwork: Boolean = false,
    speedBytesPerSec: Long = 0L,
  )

  suspend fun updateProgress(
    id: String,
    bytesDownloaded: Long,
    totalBytes: Long?,
    speedBytesPerSec: Long,
    etag: String? = null,
    lastModified: String? = null,
    targetFileName: String? = null,
    destinationPath: String? = null,
  )

  suspend fun resetForRestart(
    id: String,
    etag: String?,
    lastModified: String?,
    totalBytes: Long?,
  )

  suspend fun updateRetryState(
    id: String,
    retryCount: Int,
    status: DownloadTaskStatus,
    errorCode: String? = null,
    errorMessage: String? = null,
    isWaitingForNetwork: Boolean = false,
  )

  suspend fun markCompleted(
    id: String,
    filePath: String,
    targetFileName: String,
    bytesDownloaded: Long,
    totalBytes: Long?,
  )

  suspend fun markRead(id: String)

  suspend fun markAllCompletedRead()

  suspend fun recoverStaleRunningTasks(interruptedMessage: String): Int

  suspend fun updateRenamedFile(
    id: String,
    title: String,
    targetFileName: String,
    filePath: String,
  )

  suspend fun removeTask(id: String)

  fun makeIdentityKey(sourceUrl: String, formatId: String): String
}
