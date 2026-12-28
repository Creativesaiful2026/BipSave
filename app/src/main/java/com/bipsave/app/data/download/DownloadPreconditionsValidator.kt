package com.bipsave.app.data.download

import android.content.Context
import android.os.Environment
import android.os.StatFs
import com.bipsave.app.BuildConfig
import com.bipsave.app.data.repository.AuthorisedSampleFormatResolver
import com.bipsave.app.domain.model.DownloadPreconditionError
import com.bipsave.app.domain.model.FormatOption
import java.io.File

/**
 * Abstraction for querying destination readiness and free disk bytes (uses StatFs on Android;
 * injectable in JVM unit tests without mocking framework classes).
 */
interface DownloadDestinationProvider {
  fun resolveDestinationDirectory(): File?

  fun isWritableDirectory(dir: File): Boolean

  fun availableBytes(dir: File): Long
}

/**
 * Default Phase 4 destination provider backed strictly by app-specific external files dir
 * (fallback to internal filesDir) — requires ZERO storage permissions.
 * Phase 6 will add SAF tree selection on top of this abstraction.
 */
class AppSpecificDestinationProvider(
  private val context: Context,
) : DownloadDestinationProvider {

  override fun resolveDestinationDirectory(): File? {
    val external = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
    val chosen = external ?: File(context.filesDir, "downloads")
    if (!chosen.exists()) {
      runCatching { chosen.mkdirs() }
    }
    return chosen.takeIf { it.exists() && it.isDirectory }
  }

  override fun isWritableDirectory(dir: File): Boolean =
    dir.exists() && dir.isDirectory && dir.canWrite()

  override fun availableBytes(dir: File): Long =
    runCatching {
      StatFs(dir.absolutePath).availableBytes
    }.getOrDefault(0L)
}

/**
 * Validates all F9.4 preconditions before a task is inserted into `download_tasks`.
 */
class DownloadPreconditionsValidator(
  private val destinationProvider: DownloadDestinationProvider,
  private val isDebugBuild: Boolean = BuildConfig.DEBUG,
  private val tempBufferBytes: Long = DEFAULT_TEMP_BUFFER_BYTES,
) {

  fun validate(
    format: FormatOption?,
    overrideDestinationPath: String? = null,
  ): PreconditionCheckResult {
    if (format == null || format.sourceUrlRef.isBlank()) {
      return PreconditionCheckResult.Failed(DownloadPreconditionError.ResolutionFailed)
    }

    if (!AuthorisedSampleFormatResolver.isAllowedDownloadUrl(format.sourceUrlRef, isDebugBuild)) {
      return PreconditionCheckResult.Failed(
        DownloadPreconditionError.InsecureOrUnsupportedUrl(format.sourceUrlRef),
      )
    }

    val destinationDir =
      if (!overrideDestinationPath.isNullOrBlank()) {
        File(overrideDestinationPath)
      } else {
        destinationProvider.resolveDestinationDirectory()
      }

    if (destinationDir == null || !destinationProvider.isWritableDirectory(destinationDir)) {
      return PreconditionCheckResult.Failed(
        DownloadPreconditionError.DestinationUnavailable(
          overrideDestinationPath ?: destinationDir?.absolutePath ?: "app-specific downloads",
        ),
      )
    }

    val estimatedBytes = format.estimatedBytes
    if (estimatedBytes != null && estimatedBytes > 0L) {
      val required = estimatedBytes + if (format.requiresConversion) estimatedBytes else tempBufferBytes
      val available = destinationProvider.availableBytes(destinationDir)
      if (available < required) {
        return PreconditionCheckResult.Failed(
          DownloadPreconditionError.InsufficientSpace(
            requiredBytes = required,
            availableBytes = available,
          ),
        )
      }
    }

    return PreconditionCheckResult.Passed(
      destinationPath = destinationDir.absolutePath,
      availableBytes = destinationProvider.availableBytes(destinationDir),
    )
  }

  sealed interface PreconditionCheckResult {
    data class Passed(val destinationPath: String, val availableBytes: Long) : PreconditionCheckResult

    data class Failed(val error: DownloadPreconditionError) : PreconditionCheckResult
  }

  companion object {
    const val DEFAULT_TEMP_BUFFER_BYTES: Long = 2L * 1024L * 1024L // 2 MB safety headroom
  }
}
