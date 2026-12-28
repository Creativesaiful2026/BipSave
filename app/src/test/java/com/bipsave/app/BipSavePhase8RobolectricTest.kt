package com.bipsave.app

import android.content.Context
import android.content.res.Configuration
import android.view.WindowManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.bipsave.app.data.local.BipSaveDatabase
import com.bipsave.app.data.local.VaultItemEntity
import com.bipsave.app.domain.vault.VaultTrashPolicy
import com.bipsave.app.vault.DeviceKeyWrapper
import com.bipsave.app.vault.VaultAuthState
import com.bipsave.app.vault.VaultCryptoEngine
import com.bipsave.app.vault.VaultOperationResult
import com.bipsave.app.vault.VaultRepository
import com.bipsave.app.vault.VaultUnlockResult
import com.bipsave.app.vault.WrappedBlob
import com.google.crypto.tink.subtle.AesGcmJce
import java.io.File
import java.security.SecureRandom
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Robolectric tests for Phase 8 (Encrypted Private Vault):
 * - Room v3 -> v4 migration preserves existing downloads with zero loss
 * - 30-day Trash purge deletes expired DB row and `.enc` file while retaining newer items
 * - Persistent rate-limit lockout after wrong attempts & auto-lock zeroization
 * - EN & BN Vault strings + Google Tink license entry
 * - Tools -> Private Vault setup UI enforces FLAG_SECURE and clears on Exit anyway
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BipSavePhase8RobolectricTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

  private class FakeDeviceKeyWrapper : DeviceKeyWrapper {
    private val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
    private val aead = AesGcmJce(key)
    private val random = SecureRandom()

    override fun wrap(plaintext: ByteArray): WrappedBlob {
      val iv = ByteArray(12).also { random.nextBytes(it) }
      return WrappedBlob(aead.encrypt(plaintext, iv), iv)
    }

    override fun unwrap(ciphertext: ByteArray, iv: ByteArray): ByteArray =
      aead.decrypt(ciphertext, iv)
  }

  @Test
  fun `Room MIGRATION_3_4 preserves existing download_tasks and creates vault tables`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbName = "migration_3_4_test.db"
    context.deleteDatabase(dbName)

    val callback =
      object : SupportSQLiteOpenHelper.Callback(3) {
        override fun onCreate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "CREATE TABLE IF NOT EXISTS `browser_tabs` (`id` TEXT NOT NULL, `url` TEXT NOT NULL, `title` TEXT NOT NULL, `faviconKey` TEXT, `position` INTEGER NOT NULL, `isActive` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
          )
          db.execSQL(
            "CREATE TABLE IF NOT EXISTS `speed_dial` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `url` TEXT NOT NULL, `canonicalUrl` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, `isDefault` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_speed_dial_canonicalUrl` ON `speed_dial` (`canonicalUrl`)",
          )
          db.execSQL(
            "CREATE TABLE IF NOT EXISTS `bookmarks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `url` TEXT NOT NULL, `canonicalUrl` TEXT NOT NULL, `faviconKey` TEXT, `createdAt` INTEGER NOT NULL)",
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_bookmarks_canonicalUrl` ON `bookmarks` (`canonicalUrl`)",
          )
          db.execSQL(
            "CREATE TABLE IF NOT EXISTS `web_history` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `url` TEXT NOT NULL, `visitedAt` INTEGER NOT NULL)",
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_web_history_visitedAt` ON `web_history` (`visitedAt`)",
          )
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
              `destinationPath` TEXT,
              `targetFileName` TEXT,
              `etag` TEXT,
              `lastModified` TEXT,
              `errorMessage` TEXT,
              `speedBytesPerSec` INTEGER NOT NULL DEFAULT 0,
              `isWaitingForNetwork` INTEGER NOT NULL DEFAULT 0,
              `isUnread` INTEGER NOT NULL DEFAULT 0,
              `finishedAt` INTEGER,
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
          db.execSQL(
            """
            INSERT INTO `download_tasks` (
              id, identityKey, title, sourceUrl, formatLabel, container, mimeType,
              status, bytesDownloaded, retryCount, createdAt, updatedAt
            ) VALUES (
              'legacy-1', 'key-1', 'Saved Clip', 'https://example.org/a.mp4',
              'MP4', 'MP4', 'video/mp4', 'COMPLETED', 4096, 0, 1000, 1000
            )
            """.trimIndent(),
          )
        }

        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
      }

    val helper =
      FrameworkSQLiteOpenHelperFactory().create(
        SupportSQLiteOpenHelper.Configuration.builder(context)
          .name(dbName)
          .callback(callback)
          .build(),
      )
    helper.writableDatabase.close()

    val migratedDb =
      Room.databaseBuilder(context, BipSaveDatabase::class.java, dbName)
        .addMigrations(BipSaveDatabase.MIGRATION_3_4)
        .allowMainThreadQueries()
        .build()

    try {
      runBlocking {
        val tasks = migratedDb.downloadTaskDao().observeAllTasks().first()
        assertEquals(1, tasks.size)
        assertEquals("Saved Clip", tasks.first().title)
        assertNull(migratedDb.vaultDao().getConfig())
        assertTrue(migratedDb.vaultDao().getActiveItemsSnapshot().isEmpty())
      }
    } finally {
      migratedDb.close()
      context.deleteDatabase(dbName)
    }
  }

  @Test
  fun `VaultRepository enforces persistent rate limit, lock zeroization, and 30-day trash purge`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db =
      Room.inMemoryDatabaseBuilder(context, BipSaveDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    val vaultDir = File(context.cacheDir, "vault_test_${System.nanoTime()}").apply { mkdirs() }
    var fakeClock = 1_800_000_000_000L

    val repo =
      VaultRepository(
        vaultDao = db.vaultDao(),
        cryptoEngine = VaultCryptoEngine(FakeDeviceKeyWrapper(), kdfIterations = 1_000),
        vaultDir = vaultDir,
        clockMillis = { fakeClock },
      )

    try {
      val setupResult = repo.setupVault("MyVault!123".toCharArray(), "MyVault!123".toCharArray())
      assertTrue(setupResult is VaultOperationResult.Success)
      assertTrue(repo.authState.value is VaultAuthState.Unlocked)
      assertNotNull(repo.currentSession())

      // Manual lock immediately zeroizes DEK session.
      repo.lockNow()
      assertNull(repo.currentSession())
      assertTrue(repo.authState.value is VaultAuthState.Locked)

      // 3 wrong attempts allowed with 0ms lockout, 4th triggers 5s lockout.
      repeat(3) {
        val r = repo.unlockVault("WrongPwd!".toCharArray())
        assertTrue(r is VaultUnlockResult.WrongPassword)
        assertEquals(0L, (r as VaultUnlockResult.WrongPassword).lockoutUntilMillis)
      }
      val r4 = repo.unlockVault("WrongPwd!".toCharArray())
      assertTrue(r4 is VaultUnlockResult.WrongPassword)
      assertEquals(fakeClock + 5_000L, (r4 as VaultUnlockResult.WrongPassword).lockoutUntilMillis)

      // Right password is still blocked while locked out.
      val blocked = repo.unlockVault("MyVault!123".toCharArray())
      assertTrue(blocked is VaultUnlockResult.LockedOut)

      // Advance clock past lockout -> unlocks cleanly.
      fakeClock += 5_500L
      val ok = repo.unlockVault("MyVault!123".toCharArray())
      assertEquals(VaultUnlockResult.Success, ok)

      // Seed one expired trash item (31 days old) and one recent trash item (5 days old).
      val oldEncFile = File(vaultDir, "old.enc").apply { writeBytes(byteArrayOf(1, 2, 3)) }
      val newEncFile = File(vaultDir, "new.enc").apply { writeBytes(byteArrayOf(4, 5, 6)) }
      val session = repo.currentSession()!!
      db.vaultDao().insertItem(
        VaultItemEntity(
          id = "old-1",
          mediaCategory = "IMAGE",
          encryptedFileName = "old.enc",
          encryptedMetaBlob = session.encryptMetadata("old-1", "Old", "old.jpg", "image/jpeg"),
          sizeBytes = 3L,
          createdAt = fakeClock - 40L * 86_400_000L,
          deletedAt = fakeClock - VaultTrashPolicy.RETENTION_MILLIS - 86_400_000L,
        ),
      )
      db.vaultDao().insertItem(
        VaultItemEntity(
          id = "new-1",
          mediaCategory = "IMAGE",
          encryptedFileName = "new.enc",
          encryptedMetaBlob = session.encryptMetadata("new-1", "New", "new.jpg", "image/jpeg"),
          sizeBytes = 3L,
          createdAt = fakeClock - 10L * 86_400_000L,
          deletedAt = fakeClock - 5L * 86_400_000L,
        ),
      )

      val purged = repo.purgeExpiredTrash(fakeClock)
      assertEquals(1, purged)
      assertFalse(oldEncFile.exists())
      assertTrue(newEncFile.exists())
      assertNull(db.vaultDao().findItemById("old-1"))
      assertNotNull(db.vaultDao().findItemById("new-1"))
    } finally {
      db.close()
      vaultDir.deleteRecursively()
    }
  }

  @Test
  fun `EN and BN Vault strings and Tink OSS license resolve cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bnConfig = Configuration(context.resources.configuration).apply {
      setLocale(Locale.forLanguageTag("bn"))
    }
    val bn = context.createConfigurationContext(bnConfig)

    assertEquals("Private Vault", context.getString(R.string.vault_title))
    assertEquals("প্রাইভেট ভল্ট", bn.getString(R.string.vault_title))
    assertEquals("Exit anyway", context.getString(R.string.vault_exit_anyway))
    assertEquals("তবুও বেরিয়ে যান", bn.getString(R.string.vault_exit_anyway))
    assertTrue(context.getString(R.string.vault_no_recovery_warning).contains("cannot be recovered"))
    assertTrue(bn.getString(R.string.vault_no_recovery_warning).contains("উদ্ধার করা যাবে না"))
    assertTrue(context.getString(R.string.settings_oss_licenses_body).contains("Google Tink"))
    assertTrue(bn.getString(R.string.settings_oss_licenses_body).contains("Google Tink"))
  }

  @Test
  fun `Tools navigates to Vault setup with FLAG_SECURE set and clears on Exit anyway`() {
    composeTestRule.waitUntil(timeoutMillis = 8_000L) {
      composeTestRule.onAllNodes(hasTestTag("screen_onboarding")).fetchSemanticsNodes().isNotEmpty() ||
        composeTestRule.onAllNodes(hasTestTag("screen_download_home")).fetchSemanticsNodes().isNotEmpty()
    }
    if (composeTestRule.onAllNodes(hasTestTag("screen_onboarding")).fetchSemanticsNodes().isNotEmpty()) {
      composeTestRule.onNodeWithTag("onboarding_continue_button").performScrollTo().performClick()
    }

    composeTestRule.waitUntil(timeoutMillis = 8_000L) {
      composeTestRule.onAllNodes(hasTestTag("nav_tab_tools")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("nav_tab_tools").performClick()

    composeTestRule.waitUntil(timeoutMillis = 6_000L) {
      composeTestRule.onAllNodes(hasTestTag("tools_open_vault_card")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("tools_open_vault_card").performClick()

    composeTestRule.waitUntil(timeoutMillis = 6_000L) {
      composeTestRule.onAllNodes(hasTestTag("screen_vault_setup")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("vault_setup_exit_anyway").performScrollTo().assertIsDisplayed()

    var hasFlagSecure = false
    composeTestRule.activityRule.scenario.onActivity { activity ->
      hasFlagSecure = (activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
    }
    assertTrue("FLAG_SECURE must be active on Vault screen", hasFlagSecure)

    composeTestRule.onNodeWithTag("vault_setup_exit_anyway").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 6_000L) {
      composeTestRule.onAllNodes(hasTestTag("screen_tools")).fetchSemanticsNodes().isNotEmpty()
    }

    var stillSecureAfterExit = true
    composeTestRule.activityRule.scenario.onActivity { activity ->
      stillSecureAfterExit = (activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
    }
    assertFalse("FLAG_SECURE should be cleared after leaving Vault screen", stillSecureAfterExit)
  }
}
