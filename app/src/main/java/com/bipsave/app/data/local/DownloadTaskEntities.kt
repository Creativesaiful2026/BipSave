package com.bipsave.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room table backing the Phase 4 download queue skeleton (`download_tasks`).
 * Columns intentionally align with MASTER_SPEC.md §11 and the Phase 4 contract.
 */
@Entity(
  tableName = "download_tasks",
  indices = [
    Index(value = ["identityKey"]),
    Index(value = ["createdAt"]),
  ],
)
data class DownloadTaskEntity(
  @PrimaryKey val id: String,
  val identityKey: String,
  val title: String,
  val sourceUrl: String,
  val formatLabel: String,
  val container: String,
  val mimeType: String,
  val filePath: String?,
  val status: String,
  val bytesDownloaded: Long,
  val totalBytes: Long?,
  val errorCode: String?,
  val retryCount: Int,
  val createdAt: Long,
  val updatedAt: Long,
  val destinationPath: String? = null,
  val targetFileName: String? = null,
  val etag: String? = null,
  val lastModified: String? = null,
  val errorMessage: String? = null,
  val speedBytesPerSec: Long = 0L,
  val isWaitingForNetwork: Boolean = false,
  val isUnread: Boolean = false,
  val finishedAt: Long? = null,
)
