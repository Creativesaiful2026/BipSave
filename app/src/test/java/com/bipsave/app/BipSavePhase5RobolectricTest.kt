package com.bipsave.app

import android.app.NotificationManager
import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.bipsave.app.data.local.BipSaveDatabase
import com.bipsave.app.data.local.DownloadTaskEntity
import com.bipsave.app.download.DownloadNotificationHelper
import java.io.File
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Robolectric tests for Phase 5 Bengali strings, Room v2→v3 MIGRATION_2_3, notification channels,
 * stale RUNNING recovery, and Files screen queue/policy controls.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BipSavePhase5RobolectricTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `phase 5 Bengali string resources resolve properly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bnConfig = Configuration(context.resources.configuration)
    bnConfig.setLocale(Locale.forLanguageTag("bn"))
    val bn = context.createConfigurationContext(bnConfig)

    assertEquals("কিউ পলিসি", bn.getString(R.string.files_policy_heading))
    assertEquals("সব বিরতি", bn.getString(R.string.files_action_pause_all))
    assertEquals("সব চালু", bn.getString(R.string.files_action_continue_all))
    assertEquals("নেটওয়ার্কের অপেক্ষায়", bn.getString(R.string.files_queue_status_waiting))
    assertEquals("ডাউনলোড অগ্রগতি", bn.getString(R.string.notification_channel_download_progress_name))
    assertEquals("ডাউনলোড সম্পন্ন", bn.getString(R.string.notification_channel_download_completed_name))
  }

  @Test
  fun `Room MIGRATION_2_3 preserves existing v2 download_tasks rows and initializes new columns`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val dbName = "migration_v2_v3_${System.nanoTime()}.db"
      val dbFile = context.getDatabasePath(dbName)
      dbFile.parentFile?.mkdirs()

      val v2Callback =
        object : SupportSQLiteOpenHelper.Callback(2) {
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
              "CREATE TABLE IF NOT EXISTS `download_tasks` (" +
                "`id` TEXT NOT NULL, " +
                "`identityKey` TEXT NOT NULL, " +
                "`title` TEXT NOT NULL, " +
                "`sourceUrl` TEXT NOT NULL, " +
                "`formatLabel` TEXT NOT NULL, " +
                "`container` TEXT NOT NULL, " +
                "`mimeType` TEXT NOT NULL, " +
                "`filePath` TEXT, " +
                "`status` TEXT NOT NULL, " +
                "`bytesDownloaded` INTEGER NOT NULL, " +
                "`totalBytes` INTEGER, " +
                "`errorCode` TEXT, " +
                "`retryCount` INTEGER NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))",
            )
            db.execSQL(
              "CREATE INDEX IF NOT EXISTS `index_download_tasks_identityKey` ON `download_tasks` (`identityKey`)",
            )
            db.execSQL(
              "CREATE INDEX IF NOT EXISTS `index_download_tasks_createdAt` ON `download_tasks` (`createdAt`)",
            )
            db.execSQL(
              "INSERT INTO `download_tasks` VALUES (" +
                "'legacy-1','key-1','Legacy Video','https://example.org/legacy.mp4'," +
                "'MP4 (Source)','MP4','video/mp4',NULL,'RUNNING',512,2048,NULL,1,1000,1500)",
            )
          }

          override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
      FrameworkSQLiteOpenHelperFactory()
        .create(
          SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(v2Callback)
            .build(),
        )
        .writableDatabase
        .close()

      val roomDb =
        Room.databaseBuilder(context, BipSaveDatabase::class.java, dbName)
          .addMigrations(BipSaveDatabase.MIGRATION_2_3, BipSaveDatabase.MIGRATION_3_4)
          .allowMainThreadQueries()
          .build()

      try {
        val tasks = roomDb.downloadTaskDao().observeAllTasks().first()
        assertEquals(1, tasks.size)
        val row = tasks.first()
        assertEquals("legacy-1", row.id)
        assertEquals("Legacy Video", row.title)
        assertEquals(512L, row.bytesDownloaded)
        assertEquals(2048L, row.totalBytes)
        assertEquals(0L, row.speedBytesPerSec)
        assertFalse(row.isWaitingForNetwork)
        assertFalse(row.isUnread)

        // Verify stale RUNNING -> PAUSED (INTERRUPTED) recovery.
        val recovered =
          roomDb.downloadTaskDao().convertStaleRunningToPaused("Interrupted by restart", 2000L)
        assertEquals(1, recovered)
        val updated = roomDb.downloadTaskDao().findById("legacy-1")!!
        assertEquals("PAUSED", updated.status)
        assertEquals("INTERRUPTED", updated.errorCode)
        assertEquals(512L, updated.bytesDownloaded)
      } finally {
        roomDb.close()
        File(dbFile.absolutePath).delete()
      }
    }

  @Test
  fun `notification helper creates BipSave download channels with expected importance`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val helper = DownloadNotificationHelper(context)
    helper.ensureChannels()

    val manager = context.getSystemService(NotificationManager::class.java)
    val progressChannel = manager.getNotificationChannel(DownloadNotificationHelper.CHANNEL_PROGRESS_ID)
    val completedChannel = manager.getNotificationChannel(DownloadNotificationHelper.CHANNEL_COMPLETED_ID)

    assertNotNull(progressChannel)
    assertEquals(NotificationManager.IMPORTANCE_LOW, progressChannel.importance)

    assertNotNull(completedChannel)
    assertEquals(NotificationManager.IMPORTANCE_DEFAULT, completedChannel.importance)
  }

  @Test
  fun `files screen renders policy card, bulk queue buttons, and task action controls`() {
    val app = ApplicationProvider.getApplicationContext<BipSaveApplication>()
    runBlocking {
      BipSaveDatabase.getInstance(app).downloadTaskDao().insert(
        DownloadTaskEntity(
          id = "ui-task-paused",
          identityKey = "id-paused",
          title = "Paused Test Clip",
          sourceUrl = "https://example.org/paused.mp4",
          formatLabel = "MP4 (Source)",
          container = "MP4",
          mimeType = "video/mp4",
          filePath = null,
          status = "PAUSED",
          bytesDownloaded = 256L,
          totalBytes = 1024L,
          errorCode = "INTERRUPTED",
          retryCount = 0,
          createdAt = 1000L,
          updatedAt = 1000L,
          destinationPath = null,
          targetFileName = "Paused Test Clip.mp4",
          etag = null,
          lastModified = null,
          errorMessage = "Interrupted. Tap Resume.",
          speedBytesPerSec = 0L,
          isWaitingForNetwork = false,
          isUnread = false,
          finishedAt = null,
        ),
      )
    }

    try {
      composeTestRule.waitUntil(timeoutMillis = 8_000L) {
        composeTestRule.onAllNodes(hasTestTag("screen_onboarding")).fetchSemanticsNodes().isNotEmpty() ||
          composeTestRule.onAllNodes(hasTestTag("screen_download_home")).fetchSemanticsNodes().isNotEmpty()
      }
      if (composeTestRule.onAllNodes(hasTestTag("screen_onboarding")).fetchSemanticsNodes().isNotEmpty()) {
        composeTestRule.onNodeWithTag("onboarding_continue_button").performScrollTo().performClick()
      }

      composeTestRule.waitUntil(timeoutMillis = 8_000L) {
        composeTestRule.onAllNodes(hasTestTag("nav_tab_files")).fetchSemanticsNodes().isNotEmpty()
      }
      composeTestRule.onNodeWithTag("nav_tab_files").performClick()

      composeTestRule.waitUntil(timeoutMillis = 6_000L) {
        composeTestRule.onAllNodes(hasTestTag("files_policy_card")).fetchSemanticsNodes().isNotEmpty()
      }
      composeTestRule.onNodeWithTag("files_policy_card").assertIsDisplayed()
      composeTestRule.onNodeWithTag("files_max_concurrent_2").assertIsDisplayed()
      composeTestRule.onNodeWithTag("files_mobile_data_switch").assertIsDisplayed()
      composeTestRule.onNodeWithTag("files_pause_all_button").assertIsDisplayed()
      composeTestRule.onNodeWithTag("files_continue_all_button").assertIsDisplayed()
      composeTestRule.waitUntil(timeoutMillis = 6_000L) {
        app.container.downloadTaskRepository.tasks.value.any { it.id == "ui-task-paused" }
      }
      composeTestRule.onNodeWithTag("files_queue_list")
        .performScrollToNode(hasTestTag("files_queue_task_ui-task-paused"))
      composeTestRule.onNodeWithTag("files_queue_task_ui-task-paused").assertIsDisplayed()
      composeTestRule.onNodeWithTag("files_resume_ui-task-paused").performScrollTo().assertIsDisplayed()
      composeTestRule.onNodeWithTag("files_cancel_ui-task-paused").performScrollTo().assertIsDisplayed()
    } finally {
      runBlocking {
        BipSaveDatabase.getInstance(app).downloadTaskDao().deleteById("ui-task-paused")
      }
    }
  }
}
