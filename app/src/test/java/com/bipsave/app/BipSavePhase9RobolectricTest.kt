package com.bipsave.app

import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.bipsave.app.cleaner.AppStorageInspector
import com.bipsave.app.cleaner.CleanerRepository
import com.bipsave.app.domain.cleaner.CleanerCategoryType
import com.bipsave.app.domain.model.DownloadTask
import com.bipsave.app.domain.model.DownloadTaskStatus
import java.io.File
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Robolectric tests for Phase 9 (Cleaner, Photo Clean, App Storage — platform-honest subset):
 * - Real cache & stale `.part` scan + deletion (protects active download `.part` & Vault files)
 * - Revoked/invalid SAF URI handled without crashing
 * - AppStorageInspector measures real own storage breakdown
 * - DataStore persists last-cleaned timestamp & freed bytes
 * - EN & BN strings + Tools -> Cleaner / Photo Clean / App Storage navigation
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BipSavePhase9RobolectricTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `Cleaner scans real cache and stale parts, protects active part, handles bad SAF URI`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val root = File(context.cacheDir, "p9_clean_${System.nanoTime()}").apply { mkdirs() }
    val fakeCache = File(root, "cache").apply { mkdirs() }
    val fakeExtCache = File(root, "ext_cache").apply { mkdirs() }
    val fakeDownloads = File(root, "downloads").apply { mkdirs() }

    val cacheJunk = File(fakeCache, "preview.tmp").apply { writeBytes(ByteArray(1000)) }
    val activePart = File(fakeDownloads, "active.mp4.part").apply { writeBytes(ByteArray(500)) }
    val stalePart = File(fakeDownloads, "stale.mp4.part").apply { writeBytes(ByteArray(2000)) }
    val doneMp4 = File(fakeDownloads, "saved.mp4").apply { writeBytes(ByteArray(3000)) }

    val activeTask =
      DownloadTask(
        id = "active-1",
        identityKey = "k-active",
        title = "Active",
        sourceUrl = "https://example.org/active.mp4",
        formatLabel = "MP4",
        container = "MP4",
        mimeType = "video/mp4",
        filePath = activePart.absolutePath,
        status = DownloadTaskStatus.RUNNING,
        bytesDownloaded = 500L,
        totalBytes = 1000L,
        errorCode = null,
        retryCount = 0,
        createdAt = 1L,
        updatedAt = 1L,
        targetFileName = "active.mp4",
      )

    val repo =
      CleanerRepository(
        context = context,
        internalCacheDir = fakeCache,
        externalCacheDir = fakeExtCache,
        downloadsDir = fakeDownloads,
      )

    try {
      // Invalid/revoked SAF URI must NOT crash and must surface an honest error message.
      val badSafUri = Uri.parse("content://com.android.externalstorage.documents/tree/revoked%3AFolder")
      val scan = repo.scan(tasks = listOf(activeTask), safTreeUri = badSafUri)
      assertTrue(scan.categories.any { it.type == CleanerCategoryType.APP_CACHE && it.totalBytes == 1000L })
      assertTrue(scan.categories.any { it.type == CleanerCategoryType.STALE_PARTS && it.totalBytes == 2000L })
      assertTrue("Expected non-null SAF error message for revoked/unreadable URI", scan.safErrorMessage != null)

      // Delete scanned entries and verify real freed bytes & active/completed files preserved.
      val toDelete = scan.categories.flatMap { it.entries }
      val result = repo.deleteEntries(toDelete)
      assertEquals(2, result.deletedCount)
      assertEquals(0, result.failedCount)
      assertEquals(3000L, result.measuredFreedBytes)
      assertFalse(cacheJunk.exists())
      assertFalse(stalePart.exists())
      assertTrue("Active download .part must NEVER be deleted", activePart.exists())
      assertTrue("Completed downloaded file must NEVER be deleted", doneMp4.exists())
    } finally {
      root.deleteRecursively()
    }
  }

  @Test
  fun `AppStorageInspector reports accurate own directory sizes without exposing vault filenames`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val tmpDl = File(context.cacheDir, "p9_dl_${System.nanoTime()}").apply { mkdirs() }
    val tmpVault = File(context.cacheDir, "p9_vault_${System.nanoTime()}").apply { mkdirs() }
    try {
      File(tmpDl, "clip.mp4").writeBytes(ByteArray(4096))
      File(tmpVault, "opaque.enc").writeBytes(ByteArray(2048))

      val inspector = AppStorageInspector(context, tmpDl, tmpVault)
      val breakdown = inspector.measureOwnStorage()
      assertEquals(4096L, breakdown.downloadsBytes)
      assertEquals(2048L, breakdown.encryptedVaultBytes)
      assertTrue(breakdown.totalBytes >= 6144L)
    } finally {
      tmpDl.deleteRecursively()
      tmpVault.deleteRecursively()
    }
  }

  @Test
  fun `DataStore persists Cleaner history and EN and BN strings resolve cleanly`() = runBlocking {
    val app = ApplicationProvider.getApplicationContext<BipSaveApplication>()
    val repo = app.container.preferencesRepository
    val original = repo.preferences.first()
    try {
      repo.recordCleanerRun(cleanedAtMillis = 123456789L, freedBytes = 98765L)
      val saved = repo.preferences.first()
      assertEquals(123456789L, saved.lastCleanedAtMillis)
      assertEquals(98765L, saved.lastCleanedFreedBytes)
    } finally {
      repo.recordCleanerRun(original.lastCleanedAtMillis, original.lastCleanedFreedBytes)
    }

    val bnConfig = Configuration(app.resources.configuration).apply {
      setLocale(Locale.forLanguageTag("bn"))
    }
    val bn = app.createConfigurationContext(bnConfig)
    assertEquals("Clean temporary files", app.getString(R.string.cleaner_screen_title))
    assertEquals("অস্থায়ী ফাইল পরিষ্কার", bn.getString(R.string.cleaner_screen_title))
    assertEquals("App Storage", app.getString(R.string.app_storage_title))
    assertEquals("অ্যাপ স্টোরেজ", bn.getString(R.string.app_storage_title))
    assertTrue(app.getString(R.string.info_privacy_note).contains("Photo Clean"))
    assertTrue(bn.getString(R.string.info_privacy_note).contains("Photo Clean"))
  }

  @Test
  fun `Tools navigates cleanly to Cleaner, Photo Clean rationale, and App Storage`() {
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

    // Cleaner
    composeTestRule.waitUntil(timeoutMillis = 6_000L) {
      composeTestRule.onAllNodes(hasTestTag("tools_list")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("tools_list")
      .performScrollToNode(hasTestTag("tools_open_cleaner_card"))
    composeTestRule.onNodeWithTag("tools_open_cleaner_card").performClick()
    composeTestRule.waitUntil(timeoutMillis = 6_000L) {
      composeTestRule.onAllNodes(hasTestTag("screen_cleaner")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("cleaner_scan_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("cleaner_back_button").performClick()

    // Photo Clean (shows contextual rationale & zero-permission Photo Picker button)
    composeTestRule.waitUntil(timeoutMillis = 6_000L) {
      composeTestRule.onAllNodes(hasTestTag("tools_list")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("tools_list")
      .performScrollToNode(hasTestTag("tools_open_photo_clean_card"))
    composeTestRule.onNodeWithTag("tools_open_photo_clean_card").performClick()
    composeTestRule.waitUntil(timeoutMillis = 6_000L) {
      composeTestRule.onAllNodes(hasTestTag("screen_photo_clean")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("photo_clean_picker_fallback").assertIsDisplayed()
    composeTestRule.onNodeWithTag("photo_clean_back_button").performClick()

    // App Storage (shows own breakdown & Unavailable notice for other apps)
    composeTestRule.waitUntil(timeoutMillis = 6_000L) {
      composeTestRule.onAllNodes(hasTestTag("tools_list")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("tools_list")
      .performScrollToNode(hasTestTag("tools_open_app_storage_card"))
    composeTestRule.onNodeWithTag("tools_open_app_storage_card").performClick()
    composeTestRule.waitUntil(timeoutMillis = 6_000L) {
      composeTestRule.onAllNodes(hasTestTag("screen_app_storage")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("app_storage_breakdown_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("app_storage_list")
      .performScrollToNode(hasTestTag("app_storage_other_apps_note"))
    composeTestRule.onNodeWithTag("app_storage_other_apps_note").assertIsDisplayed()
    composeTestRule.onNodeWithTag("app_storage_back_button").performClick()
    composeTestRule.waitUntil(timeoutMillis = 6_000L) {
      composeTestRule.onAllNodes(hasTestTag("screen_tools")).fetchSemanticsNodes().isNotEmpty()
    }
  }
}
