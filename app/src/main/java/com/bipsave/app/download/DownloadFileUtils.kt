package com.bipsave.app.download

import java.io.File
import java.io.IOException
import java.util.Locale

/**
 * Filesystem helpers for safe filename sanitization, collision avoidance (` (1)` suffix),
 * `.part` staging, atomic finalization, and cleanup.
 */
object DownloadFileUtils {
  const val PART_EXTENSION = ".part"
  private const val MAX_BASE_NAME_LENGTH = 80
  private const val MAX_COLLISION_ATTEMPTS = 999
  private val ILLEGAL_CHARS = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]+")
  private val COLLAPSE_SPACES = Regex("\\s+")

  /**
   * Produces a clean, filesystem-safe filename with the expected container extension.
   */
  fun sanitizeFileName(rawTitle: String, container: String): String {
    val cleanExt =
      container
        .trim()
        .lowercase(Locale.US)
        .replace(Regex("[^a-z0-9]"), "")
        .ifBlank { "bin" }
    val stripped =
      rawTitle
        .replace(ILLEGAL_CHARS, " ")
        .replace(COLLAPSE_SPACES, " ")
        .trim()
        .trim('.')
        .take(MAX_BASE_NAME_LENGTH)
        .trim()
        .ifBlank { "bipsave_download" }
    val lower = stripped.lowercase(Locale.US)
    val base =
      if (lower.endsWith(".$cleanExt")) {
        stripped.dropLast(cleanExt.length + 1).trim().ifBlank { "bipsave_download" }
      } else {
        stripped
      }
    return "$base.$cleanExt"
  }

  /**
   * Returns a unique filename inside [directory] that does not collide with an existing final file
   * (or an existing `.part` file unless [reservedName] matches it).
   */
  fun allocateUniqueFileName(
    directory: File,
    desiredFileName: String,
    reservedName: String? = null,
    isNameInUse: (String) -> Boolean = { false },
  ): String {
    val (base, ext) = splitNameAndExtension(desiredFileName)
    if (reservedName != null && !reservedName.equals(PART_EXTENSION, ignoreCase = true)) {
      val existingFinal = File(directory, reservedName)
      if (!existingFinal.exists() && !isNameInUse(reservedName)) {
        return reservedName
      }
    }

    var attempt = 0
    while (attempt <= MAX_COLLISION_ATTEMPTS) {
      val candidate =
        if (attempt == 0) {
          desiredFileName
        } else {
          if (ext.isNotEmpty()) "$base ($attempt).$ext" else "$base ($attempt)"
        }
      val finalFile = File(directory, candidate)
      val partFile = File(directory, "$candidate$PART_EXTENSION")
      val taken =
        (candidate != reservedName) &&
          (finalFile.exists() || partFile.exists() || isNameInUse(candidate))
      if (!taken) return candidate
      attempt++
    }
    val fallback = if (ext.isNotEmpty()) "${base}_${System.currentTimeMillis()}.$ext" else "${base}_${System.currentTimeMillis()}"
    return fallback
  }

  fun partFileFor(directory: File, targetFileName: String): File =
    File(directory, "$targetFileName$PART_EXTENSION")

  fun finalFileFor(directory: File, targetFileName: String): File =
    File(directory, targetFileName)

  /**
   * Moves [partFile] atomically to a non-existing unique final file inside [directory].
   * Never overwrites an existing completed file.
   */
  fun finalizePartFile(
    directory: File,
    targetFileName: String,
    partFile: File,
  ): File {
    if (!partFile.exists()) {
      throw IOException("Partial download file is missing")
    }
    val uniqueName =
      allocateUniqueFileName(
        directory = directory,
        desiredFileName = targetFileName,
        reservedName = null,
      )
    val destination = finalFileFor(directory, uniqueName)
    val confined =
      runCatching {
        destination.canonicalPath.startsWith(directory.canonicalPath + File.separator)
      }.getOrDefault(false)
    if (!confined) {
      throw IOException("Destination escapes download directory")
    }
    if (partFile.renameTo(destination)) {
      return destination
    }
    // Fallback copy+delete only if filesystem rename fails (never overwrite existing destination).
    if (destination.exists()) {
      throw IOException("Target file already exists")
    }
    partFile.inputStream().use { input ->
      destination.outputStream().use { output ->
        input.copyTo(output)
        output.fd.sync()
      }
    }
    if (!partFile.delete()) {
      // Best-effort cleanup; final file is already safely written.
    }
    return destination
  }

  fun deleteQuietly(file: File?): Boolean {
    if (file == null || !file.exists()) return true
    return runCatching { file.delete() }.getOrDefault(false)
  }

  fun isHlsOrUnsupportedDirectFormat(url: String, container: String, mimeType: String): Boolean {
    val cleanUrl = url.lowercase(Locale.US)
    val cleanContainer = container.lowercase(Locale.US)
    val cleanMime = mimeType.lowercase(Locale.US)
    return cleanContainer == "m3u8" ||
      cleanContainer == "hls" ||
      cleanMime.contains("mpegurl") ||
      cleanUrl.substringBefore('?').endsWith(".m3u8")
  }

  private fun splitNameAndExtension(fileName: String): Pair<String, String> {
    val dotIdx = fileName.lastIndexOf('.')
    return if (dotIdx > 0 && dotIdx < fileName.length - 1) {
      fileName.substring(0, dotIdx) to fileName.substring(dotIdx + 1)
    } else {
      fileName to ""
    }
  }
}
