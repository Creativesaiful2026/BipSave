package com.bipsave.app.domain.model

import java.util.Locale

/**
 * High-level format bucket displayed in S-05 Format Selection.
 */
enum class FormatCategory {
  VIDEO,
  AUDIO,
}

/**
 * Immutable specification for one physically available format returned by [com.bipsave.app.domain.repository.FormatResolver].
 */
data class FormatOption(
  val id: String,
  val label: String,
  val container: String,
  val mimeType: String,
  val qualityLabel: String,
  val bitrateKbps: Int? = null,
  val audioTrack: String? = null,
  val subtitleTracks: List<String> = emptyList(),
  val estimatedBytes: Long? = null,
  val requiresConversion: Boolean = false,
  val sourceUrlRef: String,
  val isPrimary: Boolean = true,
)

/**
 * Formats grouped by [FormatCategory] (Video / Audio). Empty groups are omitted from UI.
 */
data class FormatGroup(
  val category: FormatCategory,
  val options: List<FormatOption>,
)

/**
 * Metadata reference passed into [com.bipsave.app.domain.repository.FormatResolver].
 */
data class MediaRef(
  val id: String,
  val title: String,
  val durationLabel: String,
  val durationMs: Long,
  val sourceLabel: String,
  val sourceUrl: String,
  val artworkTone: PlaceholderTone = PlaceholderTone.TEAL,
  val isLive: Boolean = false,
  val isTorrent: Boolean = false,
)

/**
 * Typed resolution failures for F9.1 / T-0901 / T-0907 / T-0908.
 */
sealed interface ResolveError {
  data class UnsupportedLink(val reason: String) : ResolveError

  data object NetworkUnavailable : ResolveError

  data object LiveNotSupported : ResolveError

  data object TorrentNotSupported : ResolveError

  data class MediaUnavailable(val message: String) : ResolveError
}

/**
 * Typed outcome equivalent to Result<List<FormatGroup>, ResolveError> without shadowing kotlin.Result.
 */
sealed interface FormatResolveResult {
  data class Success(val groups: List<FormatGroup>) : FormatResolveResult

  data class Failure(val error: ResolveError) : FormatResolveResult
}

/**
 * Download queue lifecycle states persisted in Room `download_tasks`.
 * Phase 4 creates only `PENDING` tasks; Phase 5 engine will transition to active/terminal states.
 */
enum class DownloadTaskStatus {
  PENDING,
  PAUSED,
  RUNNING,
  COMPLETED,
  FAILED,
  CANCELLED,
}

/**
 * Domain model mirroring a single row in `download_tasks`.
 */
data class DownloadTask(
  val id: String,
  val identityKey: String,
  val title: String,
  val sourceUrl: String,
  val formatLabel: String,
  val container: String,
  val mimeType: String,
  val filePath: String?,
  val status: DownloadTaskStatus,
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
) {
  val isActive: Boolean
    get() = status == DownloadTaskStatus.PENDING || status == DownloadTaskStatus.RUNNING

  val progressFraction: Float?
    get() {
      val total = totalBytes ?: return null
      if (total <= 0L) return null
      return (bytesDownloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    }
}

/**
 * Precondition failures checked before inserting a task into `download_tasks` (F9.4 / T-0910 / T-0911).
 */
sealed interface DownloadPreconditionError {
  data object ResolutionFailed : DownloadPreconditionError

  data class InsecureOrUnsupportedUrl(val url: String) : DownloadPreconditionError

  data class DestinationUnavailable(val path: String) : DownloadPreconditionError

  data class InsufficientSpace(val requiredBytes: Long, val availableBytes: Long) :
    DownloadPreconditionError
}

/**
 * Validated request submitted from S-19 Download Confirmation to [com.bipsave.app.domain.repository.DownloadTaskRepository].
 */
data class EnqueueRequest(
  val identityKey: String,
  val title: String,
  val sourceUrl: String,
  val format: FormatOption,
  val destinationPath: String,
  val allowDuplicate: Boolean = false,
)

/**
 * Outcome returned by enqueueTask guaranteeing idempotency and explicit duplicate prompting.
 */
sealed interface EnqueueResult {
  data class Enqueued(val task: DownloadTask) : EnqueueResult

  data class DuplicateFound(val existingTask: DownloadTask) : EnqueueResult

  data class Rejected(val error: DownloadPreconditionError) : EnqueueResult
}

/**
 * Formats byte counts cleanly for format selection, confirmation sheets, and error messages.
 */
fun formatBytesHuman(bytes: Long): String {
  if (bytes <= 0L) return "0 B"
  val kb = 1024.0
  val mb = kb * 1024.0
  val gb = mb * 1024.0
  return when {
    bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
    bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
    bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
    else -> "$bytes B"
  }
}

/**
 * Formats instantaneous download speed cleanly (e.g. `1.2 MB/s`, `340 KB/s`).
 */
fun formatSpeedHuman(bytesPerSecond: Long): String {
  if (bytesPerSecond <= 0L) return ""
  return "${formatBytesHuman(bytesPerSecond)}/s"
}
