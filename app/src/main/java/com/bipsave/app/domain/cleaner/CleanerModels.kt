package com.bipsave.app.domain.cleaner

import com.bipsave.app.domain.model.DownloadTask
import com.bipsave.app.domain.model.DownloadTaskStatus
import java.io.File
import java.util.Locale

enum class CleanerCategoryType {
  APP_CACHE,
  EXTERNAL_CACHE,
  STALE_PARTS,
  SAF_TREE,
}

data class CleanerFileEntry(
  val id: String,
  val displayName: String,
  val sizeBytes: Long,
  val lastModifiedMillis: Long,
  val category: CleanerCategoryType,
  val pathOrUri: String,
  val isSafDocument: Boolean = false,
)

data class CleanerCategorySummary(
  val type: CleanerCategoryType,
  val entries: List<CleanerFileEntry>,
  val isSelected: Boolean = true,
) {
  val totalBytes: Long get() = entries.sumOf { it.sizeBytes.coerceAtLeast(0L) }
  val itemCount: Int get() = entries.size
}

data class CleanerDeletionResult(
  val deletedCount: Int,
  val failedCount: Int,
  val measuredFreedBytes: Long,
  val removedIds: Set<String>,
  val failedItemNames: List<String>,
)

/**
 * Pure policy helpers for platform-honest Cleaner calculations and stale `.part` protection.
 * Zero fake junk sizes — every byte comes strictly from real filesystem/SAF metadata.
 */
object CleanerPolicy {
  private val ACTIVE_STATUSES =
    setOf(
      DownloadTaskStatus.PENDING,
      DownloadTaskStatus.PAUSED,
      DownloadTaskStatus.RUNNING,
    )

  /**
   * Returns the set of canonical paths and base filenames that belong to active, queued, or
   * paused download tasks so Cleaner never touches an in-progress or resumable `.part` file.
   */
  fun protectedPartIdentifiers(tasks: List<DownloadTask>): Set<String> {
    val protected = mutableSetOf<String>()
    tasks.forEach { task ->
      if (task.status in ACTIVE_STATUSES) {
        task.filePath?.takeIf { it.isNotBlank() }?.let { raw ->
          protected.add(raw)
          val f = File(raw)
          runCatching { protected.add(f.canonicalPath) }
          runCatching { protected.add(File("${f.canonicalPath}.part").canonicalPath) }
          protected.add(f.name.lowercase(Locale.US))
          protected.add("${f.name}.part".lowercase(Locale.US))
        }
        task.targetFileName?.takeIf { it.isNotBlank() }?.let { target ->
          val base = target.removeSuffix(".part").lowercase(Locale.US)
          protected.add(base)
          protected.add("$base.part")
        }
        // Protect task-ID-based `.part` naming convention as well.
        protected.add("${task.id}.part".lowercase(Locale.US))
      }
    }
    return protected
  }

  fun isStalePartFile(file: File, protectedIdentifiers: Set<String>): Boolean {
    if (!file.isFile) return false
    val lowerName = file.name.lowercase(Locale.US)
    if (!lowerName.endsWith(".part")) return false
    val canonical = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
    if (canonical in protectedIdentifiers || file.absolutePath in protectedIdentifiers) {
      return false
    }
    if (lowerName in protectedIdentifiers || lowerName.removeSuffix(".part") in protectedIdentifiers) {
      return false
    }
    return true
  }

  fun totalSelectedBytes(categories: List<CleanerCategorySummary>): Long =
    categories.filter { it.isSelected }.sumOf { it.totalBytes }

  fun formatBytes(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    return when {
      safe >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
      safe >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
      safe >= 1024L -> String.format(Locale.US, "%.1f KB", safe / 1024.0)
      else -> "$safe B"
    }
  }
}
