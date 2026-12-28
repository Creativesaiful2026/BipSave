package com.bipsave.app.cleaner

import android.content.Context
import com.bipsave.app.data.local.BipSaveDatabase
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class BipSaveStorageBreakdown(
  val internalCacheBytes: Long,
  val externalCacheBytes: Long,
  val downloadsBytes: Long,
  val encryptedVaultBytes: Long,
  val databaseBytes: Long,
) {
  val totalBytes: Long
    get() =
      internalCacheBytes +
        externalCacheBytes +
        downloadsBytes +
        encryptedVaultBytes +
        databaseBytes
}

/**
 * Platform-honest inspector reporting ONLY BipSave's own real storage usage.
 * Omits any all-apps list so `QUERY_ALL_PACKAGES` and `PACKAGE_USAGE_STATS` are never requested.
 * Never exposes Vault filenames or titles — reports aggregate encrypted byte count only.
 */
class AppStorageInspector(
  private val context: Context,
  private val downloadsDir: File,
  private val vaultDir: File,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

  suspend fun measureOwnStorage(): BipSaveStorageBreakdown =
    withContext(ioDispatcher) {
      val internalCache = dirSizeBytes(context.cacheDir)
      val extDir = context.externalCacheDir
      val externalCache =
        if (extDir != null && extDir.absolutePath != context.cacheDir.absolutePath) {
          dirSizeBytes(extDir)
        } else {
          0L
        }
      val downloads = dirSizeBytes(downloadsDir)
      val vault = dirSizeBytes(vaultDir)
      val dbFile = context.getDatabasePath(BipSaveDatabase.DATABASE_NAME)
      val dbBytes =
        listOf(
          dbFile,
          File("${dbFile.absolutePath}-wal"),
          File("${dbFile.absolutePath}-shm"),
        ).sumOf { if (it.exists()) it.length().coerceAtLeast(0L) else 0L }

      BipSaveStorageBreakdown(
        internalCacheBytes = internalCache,
        externalCacheBytes = externalCache,
        downloadsBytes = downloads,
        encryptedVaultBytes = vault,
        databaseBytes = dbBytes,
      )
    }

  private fun dirSizeBytes(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    var total = 0L
    dir.walkTopDown().forEach { f ->
      if (f.isFile) {
        total += f.length().coerceAtLeast(0L)
      }
    }
    return total
  }
}
