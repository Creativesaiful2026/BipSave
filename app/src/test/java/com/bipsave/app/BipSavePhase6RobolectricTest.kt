package com.bipsave.app

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.bipsave.app.data.download.DownloadStorage
import com.bipsave.app.data.local.BipSaveDatabase
import com.bipsave.app.data.local.DownloadTaskEntity
import com.bipsave.app.domain.model.AppLanguage
import com.bipsave.app.domain.model.ThemeMode
import java.io.File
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
 * Robolectric tests for Phase 6:
 * - Bengali string resources for Files library, Mini player, Local preview, and Settings
 * - DataStore persistence for pipEnabled, lockScreenAudioEnabled, customDownloadTreeUri, theme, language
 * - Scoped FileProvider URI generation (permits downloads dir, rejects outside dir)
 * - Tools -> Settings navigation, ad-free privacy note, disabled debug future cards
 * - Files completed item row, search bar, rename dialog, and missing-file cleanup row
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BipSavePhase6RobolectricTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `phase 6 Bengali string resources resolve cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bnConfig = Configuration(context.resources.configuration)
    bnConfig.setLocale(Locale.forLanguageTag("bn"))
    val bn = context.createConfigurationContext(bnConfig)

    assertEquals("সেটিংস", bn.getString(R.string.settings_screen_title))
    assertEquals("ডাউনলোড পাথ ত্রুটি", bn.getString(R.string.settings_download_path_error_title))
    assertEquals("রিনেম", bn.getString(R.string.files_action_rename))
    assertEquals("স্টোরেজে ফাইল পাওয়া যায়নি। পুরোনো রেকর্ড সরাবেন?", bn.getString(R.string.files_missing_row_label))
    assertEquals("Picture-in-Picture (PiP)", bn.getString(R.string.settings_pip_title))
    assertEquals("লক-স্ক্রিনে অডিও চালান", bn.getString(R.string.settings_lockscreen_audio_title))
  }

  @Test
  fun `DataStore persists Phase 6 settings cleanly`() = runBlocking {
    val app = ApplicationProvider.getApplicationContext<BipSaveApplication>()
    val repo = app.container.preferencesRepository
    val original = repo.preferences.first()
    try {
      repo.setPipEnabled(true)
      repo.setLockScreenAudioEnabled(false)
      repo.setCustomDownloadTree("content://com.android.externalstorage.documents/tree/primary%3ADownload", "Download")
      repo.setThemeMode(ThemeMode.DARK)
      repo.setLanguage(AppLanguage.BENGALI)

      val saved = repo.preferences.first()
      assertTrue(saved.pipEnabled)
      assertFalse(saved.lockScreenAudioEnabled)
      assertEquals(
        "content://com.android.externalstorage.documents/tree/primary%3ADownload",
        saved.customDownloadTreeUri,
      )
      assertEquals("Download", saved.customDownloadTreeLabel)
      assertEquals(ThemeMode.DARK, saved.themeMode)
      assertEquals(AppLanguage.BENGALI, saved.language)
    } finally {
      repo.setPipEnabled(original.pipEnabled)
      repo.setLockScreenAudioEnabled(original.lockScreenAudioEnabled)
      repo.setCustomDownloadTree(original.customDownloadTreeUri, original.customDownloadTreeLabel)
      repo.setThemeMode(original.themeMode)
      repo.setLanguage(original.language)
    }
  }

  @Test
  fun `DownloadStorage FileProvider scopes URIs strictly to BipSave downloads directory`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val storage = DownloadStorage(context)
    val allowedFile = File(storage.defaultDirectory(), "scoped_sample.mp4")
    val outsideFile = File(context.cacheDir, "outside_secret.txt")
    try {
      allowedFile.writeBytes(byteArrayOf(1, 2, 3, 4))
      outsideFile.writeText("should-not-share")

      val allowedUri = storage.createShareableUri(allowedFile.absolutePath)
      assertNotNull("Expected content:// URI for file in downloads dir", allowedUri)
      assertEquals("content", allowedUri!!.scheme)
      assertEquals("${context.packageName}.fileprovider", allowedUri.authority)

      val blockedUri = storage.createShareableUri(outsideFile.absolutePath)
      assertNull("FileProvider must reject files outside downloads dir", blockedUri)
    } finally {
      allowedFile.delete()
      outsideFile.delete()
    }
  }

  @Test
  fun `tools navigates to settings showing sections, version, and ad-free privacy note`() {
    dismissOnboardingIfVisible()

    composeTestRule.waitUntil(timeoutMillis = 8_000L) {
      composeTestRule.onAllNodes(hasTestTag("nav_tab_tools")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("nav_tab_tools").performClick()

    composeTestRule.waitUntil(timeoutMillis = 6_000L) {
      composeTestRule.onAllNodes(hasTestTag("tools_list")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("tools_open_vault_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("tools_open_cleaner_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("tools_list")
      .performScrollToNode(hasTestTag("tools_open_settings_card"))
    composeTestRule.onNodeWithTag("tools_open_settings_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("tools_list")
      .performScrollToNode(hasTestTag("tools_open_status_saver_card"))
    composeTestRule.onNodeWithTag("tools_open_status_saver_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("tools_list")
      .performScrollToNode(hasTestTag("tools_open_settings_card"))
    composeTestRule.onNodeWithTag("tools_open_settings_card").performClick()

    composeTestRule.waitUntil(timeoutMillis = 6_000L) {
      composeTestRule.onAllNodes(hasTestTag("screen_settings")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("settings_section_download").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_pip_switch"))
    composeTestRule.onNodeWithTag("settings_pip_switch").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_lockscreen_audio_switch").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_ad_free_privacy_note"))
    composeTestRule.onNodeWithTag("settings_ad_free_privacy_note").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_version_text").assertIsDisplayed()

    composeTestRule.onNodeWithTag("settings_back_button").performClick()
    composeTestRule.waitUntil(timeoutMillis = 6_000L) {
      composeTestRule.onAllNodes(hasTestTag("screen_tools")).fetchSemanticsNodes().isNotEmpty()
    }
  }

  @Test
  fun `files screen shows completed item, missing cleanup row, search filter, and rename dialog`() {
    val app = ApplicationProvider.getApplicationContext<BipSaveApplication>()
    val storage = app.container.downloadStorage
    val realFile = File(storage.defaultDirectory(), "p6_sample_clip.mp4")
    val missingPath = File(storage.defaultDirectory(), "p6_deleted_clip.mp4").absolutePath

    realFile.writeBytes(ByteArray(2048) { 7 })
    runBlocking {
      val dao = BipSaveDatabase.getInstance(app).downloadTaskDao()
      dao.insert(
        DownloadTaskEntity(
          id = "p6-real-1",
          identityKey = "p6-key-real",
          title = "Phase Six Real Clip",
          sourceUrl = "https://example.org/p6_sample_clip.mp4",
          formatLabel = "MP4 (Source)",
          container = "MP4",
          mimeType = "video/mp4",
          filePath = realFile.absolutePath,
          status = "COMPLETED",
          bytesDownloaded = 2048L,
          totalBytes = 2048L,
          errorCode = null,
          retryCount = 0,
          createdAt = 5000L,
          updatedAt = 5000L,
          destinationPath = storage.defaultDirectory().absolutePath,
          targetFileName = realFile.name,
          etag = null,
          lastModified = null,
          errorMessage = null,
          speedBytesPerSec = 0L,
          isWaitingForNetwork = false,
          isUnread = true,
          finishedAt = 5000L,
        ),
      )
      dao.insert(
        DownloadTaskEntity(
          id = "p6-missing-1",
          identityKey = "p6-key-missing",
          title = "Phase Six Missing Clip",
          sourceUrl = "https://example.org/p6_deleted_clip.mp4",
          formatLabel = "MP4 (Source)",
          container = "MP4",
          mimeType = "video/mp4",
          filePath = missingPath,
          status = "COMPLETED",
          bytesDownloaded = 1024L,
          totalBytes = 1024L,
          errorCode = null,
          retryCount = 0,
          createdAt = 4000L,
          updatedAt = 4000L,
          destinationPath = storage.defaultDirectory().absolutePath,
          targetFileName = "p6_deleted_clip.mp4",
          etag = null,
          lastModified = null,
          errorMessage = null,
          speedBytesPerSec = 0L,
          isWaitingForNetwork = false,
          isUnread = false,
          finishedAt = 4000L,
        ),
      )
    }

    try {
      dismissOnboardingIfVisible()

      composeTestRule.waitUntil(timeoutMillis = 8_000L) {
        composeTestRule.onAllNodes(hasTestTag("nav_tab_files")).fetchSemanticsNodes().isNotEmpty()
      }
      composeTestRule.onNodeWithTag("nav_tab_files").performClick()

      composeTestRule.waitUntil(timeoutMillis = 8_000L) {
        app.container.downloadTaskRepository.tasks.value.any { it.id == "p6-real-1" } &&
          app.container.downloadTaskRepository.tasks.value.any { it.id == "p6-missing-1" }
      }
      composeTestRule.waitUntil(timeoutMillis = 8_000L) {
        composeTestRule.onAllNodes(hasTestTag("files_queue_list")).fetchSemanticsNodes().isNotEmpty()
      }
      composeTestRule.waitUntil(timeoutMillis = 8_000L) {
        runCatching {
          composeTestRule.onNodeWithTag("files_queue_list")
            .performScrollToNode(hasTestTag("files_completed_item_p6-real-1"))
          true
        }.getOrDefault(false)
      }
      composeTestRule.onNodeWithTag("files_queue_list")
        .performScrollToNode(hasTestTag("files_missing_item_p6-missing-1"))
      composeTestRule.onNodeWithTag("files_missing_item_p6-missing-1").assertIsDisplayed()

      composeTestRule.onNodeWithTag("files_queue_list")
        .performScrollToNode(hasTestTag("files_completed_item_p6-real-1"))
      composeTestRule.onNodeWithTag("files_completed_item_p6-real-1").assertIsDisplayed()

      // Search filters down cleanly.
      composeTestRule.onNodeWithTag("files_queue_list")
        .performScrollToNode(hasTestTag("files_search_input"))
      composeTestRule.onNodeWithTag("files_search_input").performTextInput("nomatchxyz")
      composeTestRule.waitUntil(timeoutMillis = 4_000L) {
        composeTestRule.onAllNodes(hasTestTag("files_no_results")).fetchSemanticsNodes().isNotEmpty()
      }
      composeTestRule.onNodeWithTag("files_clear_filters_button").performClick()

      // Open rename dialog from overflow menu.
      composeTestRule.waitUntil(timeoutMillis = 4_000L) {
        runCatching {
          composeTestRule.onNodeWithTag("files_queue_list")
            .performScrollToNode(hasTestTag("files_item_menu_p6-real-1"))
          true
        }.getOrDefault(false)
      }
      composeTestRule.onNodeWithTag("files_item_menu_p6-real-1").performClick()
      composeTestRule.onNodeWithTag("files_action_rename_p6-real-1").performClick()
      composeTestRule.onNodeWithTag("files_rename_dialog").assertIsDisplayed()
      composeTestRule.onNodeWithTag("files_rename_cancel").performClick()

      // Clean up missing file row via UI button.
      composeTestRule.onNodeWithTag("files_queue_list")
        .performScrollToNode(hasTestTag("files_missing_cleanup_p6-missing-1"))
      composeTestRule.onNodeWithTag("files_missing_cleanup_p6-missing-1").performClick()
      composeTestRule.waitUntil(timeoutMillis = 4_000L) {
        composeTestRule.onAllNodes(hasTestTag("files_missing_item_p6-missing-1")).fetchSemanticsNodes().isEmpty()
      }
    } finally {
      realFile.delete()
      runBlocking {
        val dao = BipSaveDatabase.getInstance(app).downloadTaskDao()
        dao.deleteById("p6-real-1")
        dao.deleteById("p6-missing-1")
      }
    }
  }

  private fun dismissOnboardingIfVisible() {
    composeTestRule.waitUntil(timeoutMillis = 8_000L) {
      composeTestRule.onAllNodes(hasTestTag("screen_onboarding")).fetchSemanticsNodes().isNotEmpty() ||
        composeTestRule.onAllNodes(hasTestTag("screen_download_home")).fetchSemanticsNodes().isNotEmpty()
    }
    if (composeTestRule.onAllNodes(hasTestTag("screen_onboarding")).fetchSemanticsNodes().isNotEmpty()) {
      composeTestRule.onNodeWithTag("onboarding_continue_button").performScrollTo().performClick()
    }
  }
}
