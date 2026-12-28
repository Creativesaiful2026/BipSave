package com.bipsave.app.cleaner

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.bipsave.app.domain.cleaner.CleanerCategorySummary
import com.bipsave.app.domain.cleaner.CleanerCategoryType
import com.bipsave.app.domain.cleaner.CleanerDeletionResult
import com.bipsave.app.domain.cleaner.CleanerFileEntry
import com.bipsave.app.domain.cleaner.CleanerPolicy
import com.bipsave.app.domain.model.DownloadTask
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Platform-honest Cleaner scanning and deleting strictly:
 * 1. BipSave's own internal cache (`cacheDir`).
 * 2. BipSave's own external cache (`externalCacheDir`).
 * 3. Stale `.part` files inside BipSave's downloads folder NOT referenced by any active,
 *    queued, or paused [DownloadTask].
 * 4. Files inside a user-selected SAF document tree (`ACTION_OPEN_DOCUMENT_TREE`).
 *
 * NEVER accesses other apps' cache/data, Vault encrypted files (`files/vault/`), or RAM/processes.
 */
class CleanerRepository(
  private val context: Context,
  private val internalCacheDir: File = context.cacheDir,
  private val externalCacheDir: File? = context.externalCacheDir,
  private val downloadsDir: File,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

  data class ScanOutput(
    val categories: List<CleanerCategorySummary>,
    val safErrorMessage: String? = null,
  )

  suspend fun scan(
    tasks: List<DownloadTask>,
    safTreeUri: Uri? = null,
  ): ScanOutput =
    withContext(ioDispatcher) {
      val internalCacheEntries =
        collectDirectoryFiles(
          root = internalCacheDir,
          category = CleanerCategoryType.APP_CACHE,
        )
      val externalCacheEntries =
        if (externalCacheDir != null && externalCacheDir.absolutePath != internalCacheDir.absolutePath) {
          collectDirectoryFiles(
            root = externalCacheDir,
            category = CleanerCategoryType.EXTERNAL_CACHE,
          )
        } else {
          emptyList()
        }

      val protectedIds = CleanerPolicy.protectedPartIdentifiers(tasks)
      val stalePartEntries =
        collectStalePartFiles(
          root = downloadsDir,
          protectedIds = protectedIds,
        )

      var safError: String? = null
      val safEntries =
        if (safTreeUri != null) {
          val (entries, error) = scanSafTree(safTreeUri)
          safError = error
          entries
        } else {
          emptyList()
        }

      val categories =
        buildList {
          if (internalCacheEntries.isNotEmpty()) {
            add(CleanerCategorySummary(CleanerCategoryType.APP_CACHE, internalCacheEntries, isSelected = true))
          }
          if (externalCacheEntries.isNotEmpty()) {
            add(CleanerCategorySummary(CleanerCategoryType.EXTERNAL_CACHE, externalCacheEntries, isSelected = true))
          }
          if (stalePartEntries.isNotEmpty()) {
            add(CleanerCategorySummary(CleanerCategoryType.STALE_PARTS, stalePartEntries, isSelected = true))
          }
          if (safEntries.isNotEmpty()) {
            // User-selected SAF folder starts unselected until the user explicitly opts in.
            add(CleanerCategorySummary(CleanerCategoryType.SAF_TREE, safEntries, isSelected = false))
          }
        }
      ScanOutput(categories = categories, safErrorMessage = safError)
    }

  suspend fun deleteEntries(entries: List<CleanerFileEntry>): CleanerDeletionResult =
    withContext(ioDispatcher) {
      var deletedCount = 0
      var failedCount = 0
      var freedBytes = 0L
      val removedIds = mutableSetOf<String>()
      val failedNames = mutableListOf<String>()

      entries.forEach { entry ->
        if (entry.isSafDocument) {
          val ok =
            runCatching {
              DocumentsContract.deleteDocument(context.contentResolver, Uri.parse(entry.pathOrUri))
            }.getOrDefault(false)
          if (ok) {
            deletedCount++
            freedBytes += entry.sizeBytes.coerceAtLeast(0L)
            removedIds.add(entry.id)
          } else {
            failedCount++
            failedNames.add(entry.displayName)
          }
        } else {
          val file = File(entry.pathOrUri)
          if (!isConfinedToAllowedRoot(file)) {
            failedCount++
            failedNames.add(entry.displayName)
            return@forEach
          }
          val beforeSize = if (file.exists()) file.length().coerceAtLeast(0L) else 0L
          val existed = file.exists()
          val deleted = !existed || runCatching { file.delete() }.getOrDefault(false)
          if (deleted && !file.exists()) {
            deletedCount++
            if (existed) freedBytes += beforeSize
            removedIds.add(entry.id)
          } else {
            failedCount++
            failedNames.add(entry.displayName)
          }
        }
      }

      // Clean up empty subdirectories inside our cache dirs (never removing root dirs themselves).
      removeEmptyChildDirs(internalCacheDir)
      externalCacheDir?.let { removeEmptyChildDirs(it) }

      CleanerDeletionResult(
        deletedCount = deletedCount,
        failedCount = failedCount,
        measuredFreedBytes = freedBytes,
        removedIds = removedIds,
        failedItemNames = failedNames,
      )
    }

  fun takePersistableReadWriteIfPossible(treeUri: Uri) {
    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    runCatching {
      context.contentResolver.takePersistableUriPermission(treeUri, flags)
    }
  }

  private fun scanSafTree(treeUri: Uri): Pair<List<CleanerFileEntry>, String?> {
    return try {
      val docId = DocumentsContract.getTreeDocumentId(treeUri)
      val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
      val projection =
        arrayOf(
          DocumentsContract.Document.COLUMN_DOCUMENT_ID,
          DocumentsContract.Document.COLUMN_DISPLAY_NAME,
          DocumentsContract.Document.COLUMN_SIZE,
          DocumentsContract.Document.COLUMN_MIME_TYPE,
          DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
      val results = mutableListOf<CleanerFileEntry>()
      val cursor = context.contentResolver.query(childrenUri, projection, null, null, null)
        ?: return emptyList<CleanerFileEntry>() to "Folder access is unavailable or revoked."

      cursor.use { c ->
        val idIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val nameIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val sizeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
        val mimeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
        val modIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
        while (c.moveToNext()) {
          val mime = if (mimeIdx >= 0) c.getString(mimeIdx).orEmpty() else ""
          if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
          val childDocId = if (idIdx >= 0) c.getString(idIdx) else continue
          val displayName =
            if (nameIdx >= 0) c.getString(nameIdx)?.takeIf { it.isNotBlank() } ?: childDocId else childDocId
          val size = if (sizeIdx >= 0 && !c.isNull(sizeIdx)) c.getLong(sizeIdx).coerceAtLeast(0L) else 0L
          val mod = if (modIdx >= 0 && !c.isNull(modIdx)) c.getLong(modIdx) else 0L
          val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childDocId)
          results.add(
            CleanerFileEntry(
              id = "saf:$docUri",
              displayName = displayName,
              sizeBytes = size,
              lastModifiedMillis = mod,
              category = CleanerCategoryType.SAF_TREE,
              pathOrUri = docUri.toString(),
              isSafDocument = true,
            ),
          )
        }
      }
      results.sortedByDescending { it.sizeBytes } to null
    } catch (e: SecurityException) {
      emptyList<CleanerFileEntry>() to "Folder permission was revoked. Please select the folder again."
    } catch (e: Throwable) {
      emptyList<CleanerFileEntry>() to "Could not read the selected folder."
    }
  }

  private fun collectDirectoryFiles(
    root: File,
    category: CleanerCategoryType,
  ): List<CleanerFileEntry> {
    if (!root.exists() || !root.isDirectory) return emptyList()
    val entries = mutableListOf<CleanerFileEntry>()
    root.walkTopDown().forEach { file ->
      if (file.isFile) {
        val canonical = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
        entries.add(
          CleanerFileEntry(
            id = "${category.name}:$canonical",
            displayName = file.name,
            sizeBytes = file.length().coerceAtLeast(0L),
            lastModifiedMillis = file.lastModified(),
            category = category,
            pathOrUri = file.absolutePath,
            isSafDocument = false,
          ),
        )
      }
    }
    return entries.sortedByDescending { it.sizeBytes }
  }

  private fun collectStalePartFiles(
    root: File,
    protectedIds: Set<String>,
  ): List<CleanerFileEntry> {
    if (!root.exists() || !root.isDirectory) return emptyList()
    val entries = mutableListOf<CleanerFileEntry>()
    root.walkTopDown().forEach { file ->
      if (CleanerPolicy.isStalePartFile(file, protectedIds)) {
        val canonical = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
        entries.add(
          CleanerFileEntry(
            id = "${CleanerCategoryType.STALE_PARTS.name}:$canonical",
            displayName = file.name,
            sizeBytes = file.length().coerceAtLeast(0L),
            lastModifiedMillis = file.lastModified(),
            category = CleanerCategoryType.STALE_PARTS,
            pathOrUri = file.absolutePath,
            isSafDocument = false,
          ),
        )
      }
    }
    return entries.sortedByDescending { it.sizeBytes }
  }

  private fun isConfinedToAllowedRoot(candidate: File): Boolean {
    val targetCanonical = runCatching { candidate.canonicalPath }.getOrNull() ?: return false
    val allowedRoots =
      listOfNotNull(internalCacheDir, externalCacheDir, downloadsDir)
        .mapNotNull { root -> runCatching { root.canonicalPath }.getOrNull() }
    return allowedRoots.any { rootPath -> targetCanonical.startsWith(rootPath + File.separator) }
  }

  private fun removeEmptyChildDirs(root: File) {
    if (!root.exists() || !root.isDirectory) return
    val rootCanonical = runCatching { root.canonicalPath }.getOrDefault(root.absolutePath)
    root.walkBottomUp().forEach { dir ->
      if (dir.isDirectory) {
        val c = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
        if (c != rootCanonical && dir.listFiles().isNullOrEmpty()) {
          runCatching { dir.delete() }
        }
      }
    }
  }
}
