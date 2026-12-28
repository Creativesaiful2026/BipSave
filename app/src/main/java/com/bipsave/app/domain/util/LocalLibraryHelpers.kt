package com.bipsave.app.domain.util

import com.bipsave.app.domain.model.DownloadTask
import java.util.Locale

/**
 * High-level media categories shown as filter chips in S-06 Files library.
 */
enum class MediaFileType {
  VIDEO,
  AUDIO,
  IMAGE,
  OTHER,
}

enum class LibraryFilter {
  ALL,
  VIDEO,
  AUDIO,
  IMAGE,
  OTHER,
}

enum class LibrarySortOrder {
  DATE_NEWEST,
  DATE_OLDEST,
  SIZE_DESC,
  SIZE_ASC,
  NAME_ASC,
}

/**
 * Pure JVM model wrapping a completed [DownloadTask] with verified disk/SAF existence state.
 */
data class LibraryItem(
  val task: DownloadTask,
  val fileType: MediaFileType,
  val displayFileName: String,
  val sizeBytes: Long,
  val isFileMissing: Boolean,
  val completedAtMillis: Long,
)

/**
 * Validation outcome for user-initiated local file renaming.
 */
sealed interface RenameValidationResult {
  data class Valid(val sanitizedFileName: String, val displayTitle: String) : RenameValidationResult

  data object Empty : RenameValidationResult

  data object TooLong : RenameValidationResult

  data object Collision : RenameValidationResult
}

/**
 * Pure, testable validation helper for renaming local downloaded files cleanly.
 */
object FileRenameValidator {
  const val MAX_BASE_NAME_LENGTH = 80
  private val ILLEGAL_CHARS = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]+")
  private val COLLAPSE_SPACES = Regex("\\s+")

  fun validate(
    rawInput: String,
    extension: String,
    currentFileName: String,
    existingNamesLower: Set<String>,
  ): RenameValidationResult {
    val cleanExt =
      extension
        .trim()
        .removePrefix(".")
        .lowercase(Locale.US)
        .replace(Regex("[^a-z0-9]"), "")

    val stripped =
      rawInput
        .replace(ILLEGAL_CHARS, " ")
        .replace(COLLAPSE_SPACES, " ")
        .trim()
        .trim('.')

    if (stripped.isEmpty()) {
      return RenameValidationResult.Empty
    }

    val baseWithoutExt =
      if (cleanExt.isNotEmpty() && stripped.lowercase(Locale.US).endsWith(".$cleanExt")) {
        stripped.dropLast(cleanExt.length + 1).trim().trim('.')
      } else {
        stripped
      }

    if (baseWithoutExt.isEmpty() || baseWithoutExt == "." || baseWithoutExt == "..") {
      return RenameValidationResult.Empty
    }
    if (baseWithoutExt.length > MAX_BASE_NAME_LENGTH) {
      return RenameValidationResult.TooLong
    }

    val candidateFileName =
      if (cleanExt.isNotEmpty()) "$baseWithoutExt.$cleanExt" else baseWithoutExt
    val candidateLower = candidateFileName.lowercase(Locale.US)
    val currentLower = currentFileName.lowercase(Locale.US)
    if (candidateLower != currentLower && candidateLower in existingNamesLower) {
      return RenameValidationResult.Collision
    }

    return RenameValidationResult.Valid(
      sanitizedFileName = candidateFileName,
      displayTitle = baseWithoutExt,
    )
  }

  fun allocateUniqueName(
    desiredFileName: String,
    existingNamesLower: Set<String>,
  ): String {
    if (desiredFileName.lowercase(Locale.US) !in existingNamesLower) {
      return desiredFileName
    }
    val dotIdx = desiredFileName.lastIndexOf('.')
    val base = if (dotIdx > 0 && dotIdx < desiredFileName.length - 1) desiredFileName.substring(0, dotIdx) else desiredFileName
    val ext = if (dotIdx > 0 && dotIdx < desiredFileName.length - 1) desiredFileName.substring(dotIdx + 1) else ""
    var attempt = 1
    while (attempt <= 999) {
      val candidate = if (ext.isNotEmpty()) "$base ($attempt).$ext" else "$base ($attempt)"
      if (candidate.lowercase(Locale.US) !in existingNamesLower) {
        return candidate
      }
      attempt++
    }
    return if (ext.isNotEmpty()) "${base}_${System.currentTimeMillis()}.$ext" else "${base}_${System.currentTimeMillis()}"
  }
}

/**
 * Pure JVM helper for classifying, filtering, searching, and sorting completed library items.
 */
object LocalLibraryHelper {

  fun classifyType(mimeType: String, container: String): MediaFileType {
    val mime = mimeType.lowercase(Locale.US)
    val ext = container.lowercase(Locale.US)
    return when {
      mime.startsWith("video/") || ext in setOf("mp4", "mkv", "webm", "mov", "avi", "3gp") ->
        MediaFileType.VIDEO
      mime.startsWith("audio/") || ext in setOf("mp3", "m4a", "aac", "ogg", "wav", "flac", "opus") ->
        MediaFileType.AUDIO
      mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp") ->
        MediaFileType.IMAGE
      else -> MediaFileType.OTHER
    }
  }

  /**
   * Returns only filter chips relevant to the library: ALWAYS `ALL` plus types present in [items]
   * (or implemented VIDEO/AUDIO if library has items).
   */
  fun availableFilters(items: List<LibraryItem>): List<LibraryFilter> {
    if (items.isEmpty()) return listOf(LibraryFilter.ALL)
    val presentTypes = items.map { it.fileType }.toSet()
    return buildList {
      add(LibraryFilter.ALL)
      if (MediaFileType.VIDEO in presentTypes) add(LibraryFilter.VIDEO)
      if (MediaFileType.AUDIO in presentTypes) add(LibraryFilter.AUDIO)
      if (MediaFileType.IMAGE in presentTypes) add(LibraryFilter.IMAGE)
      if (MediaFileType.OTHER in presentTypes) add(LibraryFilter.OTHER)
    }
  }

  fun applyFilterSearchSort(
    items: List<LibraryItem>,
    filter: LibraryFilter,
    query: String,
    sortOrder: LibrarySortOrder,
  ): List<LibraryItem> {
    val normalizedQuery = query.trim().lowercase(Locale.US)
    val filtered =
      items.filter { item ->
        val matchesType =
          when (filter) {
            LibraryFilter.ALL -> true
            LibraryFilter.VIDEO -> item.fileType == MediaFileType.VIDEO
            LibraryFilter.AUDIO -> item.fileType == MediaFileType.AUDIO
            LibraryFilter.IMAGE -> item.fileType == MediaFileType.IMAGE
            LibraryFilter.OTHER -> item.fileType == MediaFileType.OTHER
          }
        val matchesQuery =
          normalizedQuery.isEmpty() ||
            item.task.title.lowercase(Locale.US).contains(normalizedQuery) ||
            item.displayFileName.lowercase(Locale.US).contains(normalizedQuery) ||
            item.task.container.lowercase(Locale.US).contains(normalizedQuery)
        matchesType && matchesQuery
      }

    return when (sortOrder) {
      LibrarySortOrder.DATE_NEWEST -> filtered.sortedByDescending { it.completedAtMillis }
      LibrarySortOrder.DATE_OLDEST -> filtered.sortedBy { it.completedAtMillis }
      LibrarySortOrder.SIZE_DESC -> filtered.sortedByDescending { it.sizeBytes }
      LibrarySortOrder.SIZE_ASC -> filtered.sortedBy { it.sizeBytes }
      LibrarySortOrder.NAME_ASC -> filtered.sortedBy { it.task.title.lowercase(Locale.US) }
    }
  }

  /**
   * Resolves the effective SAF vs app-private destination state cleanly for preconditions.
   */
  fun shouldBlockForRevokedSaf(
    customTreeUri: String?,
    isCustomTreeWritable: Boolean,
  ): Boolean = !customTreeUri.isNullOrBlank() && !isCustomTreeWritable
}
