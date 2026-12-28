package com.bipsave.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * BipSave local Room database (`bipsave.db`).
 * - v1 (Phase 2): normal browser tabs, Speed Dial shortcuts, Bookmarks, and Web History.
 * - v2 (Phase 4): adds `download_tasks` queue skeleton via explicit non-destructive migration.
 * - v3 (Phase 5): extends `download_tasks` with resume validators, error metadata, speed,
 *   network-waiting flag, unread marker, and completion timestamp via `MIGRATION_2_3`.
 * - v4 (Phase 8): adds `vault_config` and opaque `vault_items` via `MIGRATION_3_4`.
 *
 * Pre-release migration policy: explicit non-destructive migrations (`MIGRATION_1_2`,
 * `MIGRATION_2_3`, `MIGRATION_3_4`) are registered with NO destructive fallback so existing local
 * data is preserved across updates.
 */
@Database(
  entities = [
    BrowserTabEntity::class,
    SpeedDialEntity::class,
    BookmarkEntity::class,
    HistoryEntity::class,
    DownloadTaskEntity::class,
    VaultConfigEntity::class,
    VaultItemEntity::class,
  ],
  version = BipSaveDatabase.DATABASE_VERSION,
  exportSchema = BipSaveDatabase.EXPORT_SCHEMA,
)
abstract class BipSaveDatabase : RoomDatabase() {
  abstract fun browserTabDao(): BrowserTabDao

  abstract fun speedDialDao(): SpeedDialDao

  abstract fun bookmarkDao(): BookmarkDao

  abstract fun historyDao(): HistoryDao

  abstract fun downloadTaskDao(): DownloadTaskDao

  abstract fun vaultDao(): VaultDao

  companion object {
    const val DATABASE_NAME: String = "bipsave.db"
    const val DATABASE_VERSION: Int = 4
    const val EXPORT_SCHEMA: Boolean = false

    val MIGRATION_1_2: Migration =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `download_tasks` (
              `id` TEXT NOT NULL,
              `identityKey` TEXT NOT NULL,
              `title` TEXT NOT NULL,
              `sourceUrl` TEXT NOT NULL,
              `formatLabel` TEXT NOT NULL,
              `container` TEXT NOT NULL,
              `mimeType` TEXT NOT NULL,
              `filePath` TEXT,
              `status` TEXT NOT NULL,
              `bytesDownloaded` INTEGER NOT NULL,
              `totalBytes` INTEGER,
              `errorCode` TEXT,
              `retryCount` INTEGER NOT NULL,
              `createdAt` INTEGER NOT NULL,
              `updatedAt` INTEGER NOT NULL,
              PRIMARY KEY(`id`)
            )
            """.trimIndent(),
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_download_tasks_identityKey` ON `download_tasks` (`identityKey`)",
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_download_tasks_createdAt` ON `download_tasks` (`createdAt`)",
          )
        }
      }

    val MIGRATION_2_3: Migration =
      object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE `download_tasks` ADD COLUMN `destinationPath` TEXT")
          db.execSQL("ALTER TABLE `download_tasks` ADD COLUMN `targetFileName` TEXT")
          db.execSQL("ALTER TABLE `download_tasks` ADD COLUMN `etag` TEXT")
          db.execSQL("ALTER TABLE `download_tasks` ADD COLUMN `lastModified` TEXT")
          db.execSQL("ALTER TABLE `download_tasks` ADD COLUMN `errorMessage` TEXT")
          db.execSQL(
            "ALTER TABLE `download_tasks` ADD COLUMN `speedBytesPerSec` INTEGER NOT NULL DEFAULT 0",
          )
          db.execSQL(
            "ALTER TABLE `download_tasks` ADD COLUMN `isWaitingForNetwork` INTEGER NOT NULL DEFAULT 0",
          )
          db.execSQL(
            "ALTER TABLE `download_tasks` ADD COLUMN `isUnread` INTEGER NOT NULL DEFAULT 0",
          )
          db.execSQL("ALTER TABLE `download_tasks` ADD COLUMN `finishedAt` INTEGER")
        }
      }

    val MIGRATION_3_4: Migration =
      object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `vault_config` (
              `id` INTEGER NOT NULL,
              `kdfSaltBase64` TEXT NOT NULL,
              `kdfIterations` INTEGER NOT NULL,
              `deviceWrappedDekBase64` TEXT NOT NULL,
              `deviceWrapIvBase64` TEXT NOT NULL,
              `failedAttempts` INTEGER NOT NULL,
              `lockoutUntilMillis` INTEGER NOT NULL,
              `autoLockTimeoutSeconds` INTEGER NOT NULL,
              `createdAt` INTEGER NOT NULL,
              `updatedAt` INTEGER NOT NULL,
              PRIMARY KEY(`id`)
            )
            """.trimIndent(),
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `vault_items` (
              `id` TEXT NOT NULL,
              `mediaCategory` TEXT NOT NULL,
              `encryptedFileName` TEXT NOT NULL,
              `encryptedMetaBlob` TEXT NOT NULL,
              `sizeBytes` INTEGER NOT NULL,
              `createdAt` INTEGER NOT NULL,
              `deletedAt` INTEGER,
              PRIMARY KEY(`id`)
            )
            """.trimIndent(),
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_vault_items_deletedAt` ON `vault_items` (`deletedAt`)",
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_vault_items_createdAt` ON `vault_items` (`createdAt`)",
          )
        }
      }

    @Volatile private var instance: BipSaveDatabase? = null

    fun getInstance(context: Context): BipSaveDatabase =
      instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
                context.applicationContext,
                BipSaveDatabase::class.java,
                DATABASE_NAME,
              )
              .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
              .build()
              .also { instance = it }
        }
  }
}
