package com.bipsave.app.data.repository

import com.bipsave.app.data.download.DownloadPreconditionsValidator
import com.bipsave.app.data.local.DownloadTaskDao
import com.bipsave.app.data.local.DownloadTaskEntity
import com.bipsave.app.domain.model.DownloadTask
import com.bipsave.app.domain.model.DownloadTaskStatus
import com.bipsave.app.domain.model.EnqueueRequest
import com.bipsave.app.domain.model.EnqueueResult
import com.bipsave.app.domain.repository.DownloadTaskRepository
import com.bipsave.app.domain.util.UrlValidator
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Room-backed [DownloadTaskRepository] implementing idempotent PENDING task creation,
 * Mutex-guarded double-tap protection, duplicate identity checks, and precondition validation.
 * Performs NO network transfers in Phase 4.
 */
class RoomDownloadTaskRepository(
  private val dao: DownloadTaskDao,
  private val preconditionsValidator: DownloadPreconditionsValidator,
  private val clockMillis: () -> Long = { System.currentTimeMillis() },
  private val idGenerator: () -> String = { UUID.randomUUID().toString() },
  scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : DownloadTaskRepository {

  private val enqueueMutex = Mutex()

  override val tasks: StateFlow<List<DownloadTask>> =
    dao.observeAllTasks()
      .map { rows -> rows.map { it.toDomain() } }
      .stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList(),
      )

  override suspend fun findExistingByIdentity(identityKey: String): DownloadTask? =
    dao.findLatestByIdentity(identityKey)?.toDomain()

  override suspend fun getById(id: String): DownloadTask? = dao.findById(id)?.toDomain()

  override suspend fun findByStatus(status: DownloadTaskStatus): List<DownloadTask> =
    dao.findByStatus(status.name).map { it.toDomain() }

  override suspend fun findActiveOrPending(): List<DownloadTask> =
    dao.findActiveOrPending().map { it.toDomain() }

  override suspend fun enqueueTask(request: EnqueueRequest): EnqueueResult =
    enqueueMutex.withLock {
      val check =
        preconditionsValidator.validate(
          format = request.format,
          overrideDestinationPath = request.destinationPath.takeIf { it.isNotBlank() },
        )
      if (check is DownloadPreconditionsValidator.PreconditionCheckResult.Failed) {
        return@withLock EnqueueResult.Rejected(check.error)
      }

      val existing = dao.findLatestByIdentity(request.identityKey)
      if (existing != null && !request.allowDuplicate) {
        return@withLock EnqueueResult.DuplicateFound(existing.toDomain())
      }

      val passed = check as DownloadPreconditionsValidator.PreconditionCheckResult.Passed
      val now = clockMillis()
      val entity =
        DownloadTaskEntity(
          id = idGenerator(),
          identityKey = request.identityKey,
          title = request.title.trim().ifBlank { "Untitled sample" },
          sourceUrl = request.sourceUrl.trim(),
          formatLabel = request.format.label,
          container = request.format.container,
          mimeType = request.format.mimeType,
          filePath = null, // Populated atomically on completion.
          status = DownloadTaskStatus.PENDING.name,
          bytesDownloaded = 0L,
          totalBytes = request.format.estimatedBytes,
          errorCode = null,
          retryCount = 0,
          createdAt = now,
          updatedAt = now,
          destinationPath = passed.destinationPath,
          targetFileName = null,
          etag = null,
          lastModified = null,
          errorMessage = null,
          speedBytesPerSec = 0L,
          isWaitingForNetwork = false,
          isUnread = false,
          finishedAt = null,
        )
      dao.insert(entity)
      EnqueueResult.Enqueued(entity.toDomain())
    }

  override suspend fun updateState(
    id: String,
    status: DownloadTaskStatus,
    errorCode: String?,
    errorMessage: String?,
    isWaitingForNetwork: Boolean,
    speedBytesPerSec: Long,
  ) {
    dao.updateState(
      id = id,
      status = status.name,
      errorCode = errorCode,
      errorMessage = errorMessage,
      isWaitingForNetwork = isWaitingForNetwork,
      speedBytesPerSec = speedBytesPerSec,
      updatedAt = clockMillis(),
    )
  }

  override suspend fun updateProgress(
    id: String,
    bytesDownloaded: Long,
    totalBytes: Long?,
    speedBytesPerSec: Long,
    etag: String?,
    lastModified: String?,
    targetFileName: String?,
    destinationPath: String?,
  ) {
    dao.updateProgress(
      id = id,
      bytesDownloaded = bytesDownloaded,
      totalBytes = totalBytes,
      speedBytesPerSec = speedBytesPerSec,
      etag = etag,
      lastModified = lastModified,
      targetFileName = targetFileName,
      destinationPath = destinationPath,
      updatedAt = clockMillis(),
    )
  }

  override suspend fun resetForRestart(
    id: String,
    etag: String?,
    lastModified: String?,
    totalBytes: Long?,
  ) {
    dao.resetForRestart(
      id = id,
      etag = etag,
      lastModified = lastModified,
      totalBytes = totalBytes,
      updatedAt = clockMillis(),
    )
  }

  override suspend fun updateRetryState(
    id: String,
    retryCount: Int,
    status: DownloadTaskStatus,
    errorCode: String?,
    errorMessage: String?,
    isWaitingForNetwork: Boolean,
  ) {
    dao.updateRetryState(
      id = id,
      retryCount = retryCount,
      status = status.name,
      errorCode = errorCode,
      errorMessage = errorMessage,
      isWaitingForNetwork = isWaitingForNetwork,
      updatedAt = clockMillis(),
    )
  }

  override suspend fun markCompleted(
    id: String,
    filePath: String,
    targetFileName: String,
    bytesDownloaded: Long,
    totalBytes: Long?,
  ) {
    dao.markCompleted(
      id = id,
      filePath = filePath,
      targetFileName = targetFileName,
      bytesDownloaded = bytesDownloaded,
      totalBytes = totalBytes,
      finishedAt = clockMillis(),
    )
  }

  override suspend fun markRead(id: String) {
    dao.markRead(id = id, updatedAt = clockMillis())
  }

  override suspend fun markAllCompletedRead() {
    dao.markAllCompletedRead(updatedAt = clockMillis())
  }

  override suspend fun recoverStaleRunningTasks(interruptedMessage: String): Int =
    dao.convertStaleRunningToPaused(
      errorMessage = interruptedMessage,
      updatedAt = clockMillis(),
    )

  override suspend fun updateRenamedFile(
    id: String,
    title: String,
    targetFileName: String,
    filePath: String,
  ) {
    enqueueMutex.withLock {
      dao.updateRenamedFile(
        id = id,
        title = title,
        targetFileName = targetFileName,
        filePath = filePath,
        updatedAt = clockMillis(),
      )
    }
  }

  override suspend fun removeTask(id: String) {
    enqueueMutex.withLock {
      dao.deleteById(id)
    }
  }

  override fun makeIdentityKey(sourceUrl: String, formatId: String): String {
    val canonical = UrlValidator.canonicalKey(sourceUrl)
    return "$canonical::${formatId.trim().lowercase()}"
  }

  private fun DownloadTaskEntity.toDomain(): DownloadTask =
    DownloadTask(
      id = id,
      identityKey = identityKey,
      title = title,
      sourceUrl = sourceUrl,
      formatLabel = formatLabel,
      container = container,
      mimeType = mimeType,
      filePath = filePath,
      status =
        runCatching { DownloadTaskStatus.valueOf(status) }
          .getOrDefault(DownloadTaskStatus.PENDING),
      bytesDownloaded = bytesDownloaded,
      totalBytes = totalBytes,
      errorCode = errorCode,
      retryCount = retryCount,
      createdAt = createdAt,
      updatedAt = updatedAt,
      destinationPath = destinationPath,
      targetFileName = targetFileName,
      etag = etag,
      lastModified = lastModified,
      errorMessage = errorMessage,
      speedBytesPerSec = speedBytesPerSec,
      isWaitingForNetwork = isWaitingForNetwork,
      isUnread = isUnread,
      finishedAt = finishedAt,
    )
}
