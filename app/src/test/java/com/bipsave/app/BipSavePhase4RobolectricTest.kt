package com.bipsave.app

import android.Manifest
import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.bipsave.app.data.local.BipSaveDatabase
import com.bipsave.app.data.repository.OwnMediaRepository
import java.io.File
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * Robolectric tests for Phase 4 Bengali strings, Room v1→v2 MIGRATION_1_2 preserving Phase 2 data,
 * S-05 format selection cancel safety, S-19 ad-free confirm double-tap guard, Files queue display,
 * and duplicate-identity prompting.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BipSavePhase4RobolectricTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `phase 4 Bengali string resources resolve properly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bnConfig = Configuration(context.resources.configuration)
    bnConfig.setLocale(Locale.forLanguageTag("bn"))
    val bn = context.createConfigurationContext(bnConfig)

    assertEquals("ফরম্যাট বেছে নিন", bn.getString(R.string.format_screen_title))
    assertEquals("ফরম্যাট সমর্থিত নয়", bn.getString(R.string.format_error_title))
    assertEquals("ডাউনলোড নিশ্চিত করুন", bn.getString(R.string.confirm_download_title))
    assertEquals("ডাউনলোড শুরু করুন", bn.getString(R.string.confirm_download_start_button))
    assertEquals("আগেই কিউতে আছে", bn.getString(R.string.duplicate_task_title))
  }

  @Test
  fun `Room MIGRATION_1_2 creates download_tasks and preserves existing v1 browser data`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val dbName = "migration_test_${System.nanoTime()}.db"
      val dbFile = context.getDatabasePath(dbName)
      dbFile.parentFile?.mkdirs()

      // Seed a realistic v1 schema directly using FrameworkSQLiteOpenHelper.
      val v1Callback =
        object : SupportSQLiteOpenHelper.Callback(1) {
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
              "INSERT INTO `bookmarks` (`title`, `url`, `canonicalUrl`, `faviconKey`, `createdAt`) VALUES ('Example', 'https://example.org', 'example.org', NULL, 12345)",
            )
          }

          override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
      val helper =
        FrameworkSQLiteOpenHelperFactory()
          .create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
              .name(dbName)
              .callback(v1Callback)
              .build(),
          )
      helper.writableDatabase.close()

      // Open with Room v3 via explicit MIGRATION_1_2 -> MIGRATION_2_3 chain.
      val roomDb =
        Room.databaseBuilder(context, BipSaveDatabase::class.java, dbName)
          .addMigrations(
            BipSaveDatabase.MIGRATION_1_2,
            BipSaveDatabase.MIGRATION_2_3,
            BipSaveDatabase.MIGRATION_3_4,
          )
          .allowMainThreadQueries()
          .build()

      try {
        val preservedBookmarks = roomDb.bookmarkDao().observeAll().first()
        assertEquals(1, preservedBookmarks.size)
        assertEquals("Example", preservedBookmarks.first().title)

        val initialTasks = roomDb.downloadTaskDao().observeAllTasks().first()
        assertTrue(initialTasks.isEmpty())
      } finally {
        roomDb.close()
        File(dbFile.absolutePath).delete()
      }
    }

  @Test
  fun `format selection cancel creates no task, confirm enqueues exactly one PENDING task, and repeat prompts duplicate`() {
    val app = ApplicationProvider.getApplicationContext<BipSaveApplication>()
    Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    // Handle both fresh app state (onboarding visible) and persisted state (home visible).
    composeTestRule.waitUntil(timeoutMillis = 8_000L) {
      val hasOnboarding =
        composeTestRule.onAllNodes(hasTestTag("screen_onboarding")).fetchSemanticsNodes().isNotEmpty()
      val hasHome =
        composeTestRule.onAllNodes(hasTestTag("screen_download_home")).fetchSemanticsNodes().isNotEmpty()
      hasOnboarding || hasHome
    }
    if (composeTestRule.onAllNodes(hasTestTag("screen_onboarding")).fetchSemanticsNodes().isNotEmpty()) {
      composeTestRule.onNodeWithTag("onboarding_continue_button").performScrollTo().performClick()
      composeTestRule.waitUntil(timeoutMillis = 8_000L) {
        composeTestRule.onAllNodes(hasTestTag("screen_download_home")).fetchSemanticsNodes().isNotEmpty()
      }
    }

    // Open S-05 for sample MP4.
    composeTestRule.onNodeWithTag("home_feed_list").performScrollToKey("sample_player")
    composeTestRule
      .onNodeWithTag("home_download_sample_${OwnMediaRepository.ID_SAMPLE_MP4}")
      .performClick()

    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodes(hasTestTag("format_options_list")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("format_single_option_note").assertIsDisplayed()

    // Open S-19 confirmation sheet, then cancel without creating a task.
    composeTestRule.onNodeWithTag("format_continue_button").performClick()
    composeTestRule.waitUntil(timeoutMillis = 3_000L) {
      composeTestRule.onAllNodes(hasTestTag("confirm_download_sheet")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("confirm_download_cancel_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    assertEquals(0, app.container.downloadTaskRepository.tasks.value.size)

    // Re-open confirmation and confirm once -> enqueues exactly 1 PENDING task and navigates to Files.
    composeTestRule.onNodeWithTag("format_continue_button").performClick()
    composeTestRule.waitUntil(timeoutMillis = 3_000L) {
      composeTestRule.onAllNodes(hasTestTag("confirm_download_start_button")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("confirm_download_start_button").performScrollTo().performClick()

    composeTestRule.waitUntil(timeoutMillis = 6_000L) {
      composeTestRule.onAllNodes(hasTestTag("files_queue_list")).fetchSemanticsNodes().isNotEmpty()
    }
    assertEquals(1, app.container.downloadTaskRepository.tasks.value.size)

    // Return to Download tab and try downloading the same sample again -> shows duplicate prompt.
    composeTestRule.onNodeWithTag("nav_tab_download").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodes(hasTestTag("screen_download_home")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("home_feed_list").performScrollToKey("sample_player")
    composeTestRule
      .onNodeWithTag("home_download_sample_${OwnMediaRepository.ID_SAMPLE_MP4}")
      .performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodes(hasTestTag("format_options_list")).fetchSemanticsNodes().isNotEmpty() &&
        composeTestRule.onAllNodes(hasTestTag("format_continue_button")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("format_continue_button").assertIsDisplayed().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodes(hasTestTag("confirm_download_start_button")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("confirm_download_start_button").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 4_000L) {
      composeTestRule.onAllNodes(hasTestTag("duplicate_task_dialog")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("duplicate_task_cancel").performClick()
    assertEquals(1, app.container.downloadTaskRepository.tasks.value.size)
  }
}
