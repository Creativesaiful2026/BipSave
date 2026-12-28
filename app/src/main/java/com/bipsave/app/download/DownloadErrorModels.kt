package com.bipsave.app.download

import com.bipsave.app.R
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * Stable, non-sensitive error codes persisted in `download_tasks.errorCode`.
 * Never store raw stack traces, tokens, or full URLs inside errorCode or errorMessage.
 */
enum class DownloadErrorCode(val code: String) {
  OFFLINE("OFFLINE"),
  TIMEOUT("TIMEOUT"),
  HTTP_403("HTTP_403"),
  HTTP_404("HTTP_404"),
  HTTP_410("HTTP_410"),
  HTTP_429("HTTP_429"),
  HTTP_5XX("HTTP_5XX"),
  HTTP_ERROR("HTTP_ERROR"),
  TOO_MANY_REDIRECTS("TOO_MANY_REDIRECTS"),
  NO_SPACE("NO_SPACE"),
  STORAGE_UNAVAILABLE("STORAGE_UNAVAILABLE"),
  INVALID_URL("INVALID_URL"),
  RANGE_MISMATCH("RANGE_MISMATCH"),
  SERVER_CHANGED("SERVER_CHANGED"),
  UNSUPPORTED_FORMAT("UNSUPPORTED_FORMAT"),
  FGS_UNAVAILABLE("FGS_UNAVAILABLE"),
  INTERRUPTED("INTERRUPTED"),
  UNKNOWN("UNKNOWN");

  val isTransient: Boolean
    get() =
      this == OFFLINE ||
        this == TIMEOUT ||
        this == HTTP_429 ||
        this == HTTP_5XX

  fun userMessageRes(): Int =
    when (this) {
      OFFLINE -> R.string.download_err_offline
      TIMEOUT -> R.string.download_err_timeout
      HTTP_403 -> R.string.download_err_http_403
      HTTP_404 -> R.string.download_err_http_404
      HTTP_410 -> R.string.download_err_http_410
      HTTP_429 -> R.string.download_err_http_429
      HTTP_5XX -> R.string.download_err_http_5xx
      HTTP_ERROR -> R.string.download_err_http_generic
      TOO_MANY_REDIRECTS -> R.string.download_err_redirects
      NO_SPACE -> R.string.download_err_no_space
      STORAGE_UNAVAILABLE -> R.string.download_err_storage
      INVALID_URL -> R.string.download_err_invalid_url
      RANGE_MISMATCH -> R.string.download_err_range
      SERVER_CHANGED -> R.string.download_err_server_changed
      UNSUPPORTED_FORMAT -> R.string.download_err_unsupported_format
      FGS_UNAVAILABLE -> R.string.download_err_fgs
      INTERRUPTED -> R.string.download_err_interrupted
      UNKNOWN -> R.string.download_err_unknown
    }

  companion object {
    fun fromCode(raw: String?): DownloadErrorCode? =
      entries.firstOrNull { it.code == raw }

    fun fromHttpCode(statusCode: Int): DownloadErrorCode =
      when {
        statusCode == 403 -> HTTP_403
        statusCode == 404 -> HTTP_404
        statusCode == 410 -> HTTP_410
        statusCode == 429 -> HTTP_429
        statusCode in 500..599 -> HTTP_5XX
        else -> HTTP_ERROR
      }

    fun fromThrowable(error: Throwable): DownloadErrorCode =
      when {
        isOutOfSpaceError(error) -> NO_SPACE
        error is SocketTimeoutException -> TIMEOUT
        error is UnknownHostException -> OFFLINE
        error is SSLException -> HTTP_ERROR
        error is IOException -> OFFLINE
        else -> UNKNOWN
      }

    fun isOutOfSpaceError(error: Throwable): Boolean {
      var current: Throwable? = error
      while (current != null) {
        val msg = current.message.orEmpty()
        if (
          msg.contains("ENOSPC", ignoreCase = true) ||
            msg.contains("No space left", ignoreCase = true) ||
            msg.contains("not enough space", ignoreCase = true)
        ) {
          return true
        }
        current = current.cause
      }
      return false
    }
  }
}

/**
 * Throttled in-memory progress snapshot emitted at ~2 updates/sec per active task.
 */
data class DownloadProgressSnapshot(
  val taskId: String,
  val bytesDownloaded: Long,
  val totalBytes: Long?,
  val speedBytesPerSec: Long,
)

/**
 * Bounded exponential backoff policy for transient download failures (no infinite loops).
 */
data class DownloadRetryPolicy(
  val maxAutoRetries: Int = DEFAULT_MAX_AUTO_RETRIES,
  val baseDelayMillis: Long = DEFAULT_BASE_DELAY_MS,
  val maxDelayMillis: Long = DEFAULT_MAX_DELAY_MS,
) {
  /**
   * Returns backoff delay in ms for 1-based [attempt], strictly capped at [maxDelayMillis].
   */
  fun delayMillisForAttempt(attempt: Int): Long {
    if (attempt <= 1) return baseDelayMillis.coerceAtMost(maxDelayMillis)
    var delay = baseDelayMillis
    repeat((attempt - 1).coerceAtMost(10)) {
      if (delay >= maxDelayMillis / 2L) {
        return maxDelayMillis
      }
      delay *= 2L
    }
    return delay.coerceAtMost(maxDelayMillis)
  }

  fun canAutoRetry(currentRetryCount: Int, errorCode: DownloadErrorCode): Boolean =
    errorCode.isTransient && currentRetryCount < maxAutoRetries

  companion object {
    const val DEFAULT_MAX_AUTO_RETRIES = 3
    const val DEFAULT_BASE_DELAY_MS = 2_000L
    const val DEFAULT_MAX_DELAY_MS = 16_000L
  }
}
