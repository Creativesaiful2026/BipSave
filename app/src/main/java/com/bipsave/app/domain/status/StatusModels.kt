package com.bipsave.app.domain.status

import java.util.Locale

enum class StatusMediaType {
  IMAGE,
  VIDEO,
}

enum class StatusAccessSource {
  MEDIA_STORE_IMAGES,
  MEDIA_STORE_ALL,
  SAF_TREE,
  SHARED_IMPORT,
}

enum class StatusDuplicatePolicy {
  SKIP_DUPLICATE,
  UNIQUE_SUFFIX,
}

enum class StatusSaveFailureReason {
  INVALID_SOURCE,
  ZERO_BYTE_OR_CORRUPT,
  UNSUPPORTED_MIME,
  PERMISSION_REVOKED,
  LOW_STORAGE,
  READ_ONLY_OR_IO,
  ALREADY_IN_PROGRESS,
}

data class StatusMediaItem(
  val id: String,
  val uriString: String,
  val displayName: String,
  val mimeType: String,
  val sizeBytes: Long,
  val dateModifiedSec: Long,
  val mediaType: StatusMediaType,
  val source: StatusAccessSource,
)

sealed class StatusSaveOutcome {
  data class Saved(
    val destinationLabel: String,
    val savedFileName: String,
    val bytesWritten: Long,
    val savedUriString: String? = null,
  ) : StatusSaveOutcome()

  data class SkippedDuplicate(
    val displayName: String,
  ) : StatusSaveOutcome()

  data class Failed(
    val reason: StatusSaveFailureReason,
  ) : StatusSaveOutcome()
}

data class StatusSaveBatchSummary(
  val savedCount: Int,
  val skippedCount: Int,
  val failedCount: Int,
  val cancelled: Boolean,
  val firstFailure: StatusSaveFailureReason? = null,
)

enum class StatusDuplicateDecision {
  PROCEED,
  SKIP,
}

/**
 * Pure Kotlin policy rules for Status Saver:
 * - Strict MIME & extension allowlists (rejects SVG/HTML/executables/unknown types).
 * - Path-traversal-safe filename sanitization (Unicode/emoji/spaces handled safely).
 * - Deterministic unique suffix generation against existing destination names.
 * - Explicit duplicate handling & zero-byte write validation.
 */
object StatusPolicy {
  const val MAX_BASE_NAME_LENGTH = 64
  const val LOW_STORAGE_SAFETY_MARGIN_BYTES = 1L * 1024L * 1024L // 1 MiB safety buffer
  const val MEDIASTORE_IMAGES_RELATIVE_PATH = "Pictures/BipSave/"
  const val MEDIASTORE_VIDEOS_RELATIVE_PATH = "Movies/BipSave/"

  private val ALLOWED_IMAGE_MIMES =
    setOf(
      "image/jpeg",
      "image/jpg",
      "image/png",
      "image/webp",
      "image/gif",
      "image/heic",
      "image/heif",
    )

  private val ALLOWED_VIDEO_MIMES =
    setOf(
      "video/mp4",
      "video/3gpp",
      "video/webm",
      "video/x-matroska",
      "video/quicktime",
    )

  private val MIME_TO_EXT =
    mapOf(
      "image/jpeg" to "jpg",
      "image/jpg" to "jpg",
      "image/png" to "png",
      "image/webp" to "webp",
      "image/gif" to "gif",
      "image/heic" to "heic",
      "image/heif" to "heif",
      "video/mp4" to "mp4",
      "video/3gpp" to "3gp",
      "video/webm" to "webm",
      "video/x-matroska" to "mkv",
      "video/quicktime" to "mov",
    )

  private val ALLOWED_IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif")
  private val ALLOWED_VIDEO_EXTENSIONS = setOf("mp4", "3gp", "webm", "mkv", "mov")

  fun classifyMediaType(mimeType: String?, fileName: String? = null): StatusMediaType? {
    val normMime = mimeType?.trim()?.lowercase(Locale.US)?.substringBefore(';').orEmpty()
    if (normMime == "image/svg+xml" || normMime.startsWith("text/")) return null
    if (normMime in ALLOWED_IMAGE_MIMES) return StatusMediaType.IMAGE
    if (normMime in ALLOWED_VIDEO_MIMES) return StatusMediaType.VIDEO
    if (normMime == "image/*") return StatusMediaType.IMAGE
    if (normMime == "video/*") return StatusMediaType.VIDEO

    val ext = extractExtension(fileName)
    if (ext in ALLOWED_IMAGE_EXTENSIONS) return StatusMediaType.IMAGE
    if (ext in ALLOWED_VIDEO_EXTENSIONS) return StatusMediaType.VIDEO
    return null
  }

  fun isAllowedMimeType(mimeType: String?): Boolean {
    val normMime = mimeType?.trim()?.lowercase(Locale.US)?.substringBefore(';').orEmpty()
    if (normMime.isEmpty() || normMime == "image/svg+xml") return false
    return normMime in ALLOWED_IMAGE_MIMES || normMime in ALLOWED_VIDEO_MIMES
  }

  fun normalizeConcreteMimeType(
    mimeType: String?,
    fileName: String?,
    mediaType: StatusMediaType,
  ): String {
    val norm = mimeType?.trim()?.lowercase(Locale.US)?.substringBefore(';').orEmpty()
    if (norm in ALLOWED_IMAGE_MIMES || norm in ALLOWED_VIDEO_MIMES) {
      return if (norm == "image/jpg") "image/jpeg" else norm
    }
    return when (extractExtension(fileName)) {
      "png" -> "image/png"
      "webp" -> "image/webp"
      "gif" -> "image/gif"
      "heic" -> "image/heic"
      "heif" -> "image/heif"
      "jpg", "jpeg" -> "image/jpeg"
      "3gp" -> "video/3gpp"
      "webm" -> "video/webm"
      "mkv" -> "video/x-matroska"
      "mov" -> "video/quicktime"
      "mp4" -> "video/mp4"
      else -> if (mediaType == StatusMediaType.IMAGE) "image/jpeg" else "video/mp4"
    }
  }

  fun resolveSafeExtension(
    rawName: String?,
    mimeType: String?,
    mediaType: StatusMediaType,
  ): String {
    val normMime = mimeType?.trim()?.lowercase(Locale.US)?.substringBefore(';').orEmpty()
    MIME_TO_EXT[normMime]?.let { return it }

    val rawExt = extractExtension(rawName)
    val allowed =
      if (mediaType == StatusMediaType.IMAGE) ALLOWED_IMAGE_EXTENSIONS else ALLOWED_VIDEO_EXTENSIONS
    if (rawExt in allowed) {
      return if (rawExt == "jpeg") "jpg" else rawExt
    }
    return if (mediaType == StatusMediaType.IMAGE) "jpg" else "mp4"
  }

  /**
   * Strips directory separators, traversal tokens (`..`), control chars, emojis, and unsafe
   * filesystem characters so saved filenames are always portable and path-traversal-proof.
   */
  fun sanitizeBaseName(rawName: String?, mediaType: StatusMediaType): String {
    val fallback = if (mediaType == StatusMediaType.IMAGE) "status_image" else "status_video"
    if (rawName.isNullOrBlank()) return fallback

    // Take only the leaf segment after any forward or backslash separator.
    val leaf = rawName.substringAfterLast('/').substringAfterLast('\\').trim()
    val withoutExt = leaf.substringBeforeLast('.', missingDelimiterValue = leaf)

    val cleaned = buildString {
      var lastWasUnderscore = false
      for (ch in withoutExt) {
        val isAsciiSafe = ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' || ch == '-'
        val isSeparator = ch == ' ' || ch == '_' || ch == '.'
        when {
          isAsciiSafe -> {
            append(ch)
            lastWasUnderscore = false
          }
          isSeparator -> {
            if (isNotEmpty() && !lastWasUnderscore) {
              append('_')
              lastWasUnderscore = true
            }
          }
          else -> {
            // Replace non-ASCII / Unicode / emoji / special chars with single underscore separator.
            if (isNotEmpty() && !lastWasUnderscore) {
              append('_')
              lastWasUnderscore = true
            }
          }
        }
      }
    }.trim('_', '.', '-')

    val bounded = cleaned.take(MAX_BASE_NAME_LENGTH).trim('_', '.', '-')
    return if (bounded.isBlank() || bounded.contains("..")) fallback else bounded
  }

  fun buildUniqueFileName(
    rawName: String?,
    mimeType: String?,
    mediaType: StatusMediaType,
    existingNamesLower: Set<String>,
    timestampSec: Long,
  ): String {
    val base = sanitizeBaseName(rawName, mediaType)
    val ext = resolveSafeExtension(rawName, mimeType, mediaType)
    val prefix = if (base.startsWith("BipSave_", ignoreCase = true)) base else "BipSave_$base"
    val candidate0 = "${prefix}_${timestampSec}.$ext"
    if (candidate0.lowercase(Locale.US) !in existingNamesLower) {
      return candidate0
    }
    var index = 1
    while (index <= 9999) {
      val candidate = "${prefix}_${timestampSec}_$index.$ext"
      if (candidate.lowercase(Locale.US) !in existingNamesLower) {
        return candidate
      }
      index++
    }
    return "${prefix}_${timestampSec}_${System.nanoTime()}.$ext"
  }

  fun decideDuplicateAction(
    itemKey: String,
    alreadySavedKeys: Set<String>,
    policy: StatusDuplicatePolicy,
  ): StatusDuplicateDecision =
    if (policy == StatusDuplicatePolicy.SKIP_DUPLICATE && itemKey in alreadySavedKeys) {
      StatusDuplicateDecision.SKIP
    } else {
      StatusDuplicateDecision.PROCEED
    }

  fun isValidSourceSize(sizeBytes: Long): Boolean = sizeBytes > 0L

  fun hasEnoughSpace(availableBytes: Long, requiredBytes: Long): Boolean =
    availableBytes >= (requiredBytes.coerceAtLeast(0L) + LOW_STORAGE_SAFETY_MARGIN_BYTES)

  fun validateDestinationWrite(bytesWritten: Long, expectedSizeBytes: Long): Boolean {
    if (bytesWritten <= 0L) return false
    return if (expectedSizeBytes > 0L) bytesWritten == expectedSizeBytes else true
  }

  fun deduplicateItems(items: List<StatusMediaItem>): List<StatusMediaItem> {
    val seenUris = HashSet<String>(items.size)
    return items.filter { seenUris.add(it.uriString) }
      .sortedByDescending { it.dateModifiedSec }
  }

  fun isStatusLikeRelativePath(path: String?): Boolean {
    if (path.isNullOrBlank()) return false
    val lower = path.lowercase(Locale.US)
    return lower.contains(".statuses") ||
      lower.contains("/statuses") ||
      lower.contains("statuses/") ||
      lower.contains("whatsapp")
  }

  private fun extractExtension(rawName: String?): String {
    if (rawName.isNullOrBlank()) return ""
    val leaf = rawName.substringAfterLast('/').substringAfterLast('\\')
    val dot = leaf.lastIndexOf('.')
    if (dot < 0 || dot == leaf.lastIndex) return ""
    return leaf.substring(dot + 1).lowercase(Locale.US).trim()
  }
}
