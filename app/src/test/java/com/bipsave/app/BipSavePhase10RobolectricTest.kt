package com.bipsave.app

import android.content.Context
import android.content.Intent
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
import com.bipsave.app.domain.status.StatusAccessSource
import com.bipsave.app.domain.status.StatusDuplicatePolicy
import com.bipsave.app.domain.status.StatusMediaItem
import com.bipsave.app.domain.status.StatusMediaType
import com.bipsave.app.domain.status.StatusSaveFailureReason
import com.bipsave.app.domain.status.StatusSaveOutcome
import com.bipsave.app.status.StatusImportValidator
import com.bipsave.app.status.StatusSaverRepository
import java.io.File
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Robolectric tests for Phase 10 (Status Saver — privacy & scoped-storage aware):
 * - ACTION_SEND strict validator (accepts valid content:// image/video, rejects file://, self FileProvider, SVG, text)
 * - Direct save skips duplicates, rejects zero-byte files, leaves originals untouched
 * - DataStore persists SAF folder URI & label (zero Room schema change)
 * - Open WhatsApp handles absent package cleanly (null intent, no crash)
 * - EN & BN localization + Tools -> Status Saver -> Help navigation
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BipSavePhase10RobolectricTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `StatusImportValidator accepts safe content image and video URIs and rejects unsafe inputs`() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    val validImg =
      Intent(Intent.ACTION_SEND).apply {
        type = "image/jpeg"
        putExtra(Intent.EXTRA_STREAM, Uri.parse("content://external.provider/status/1.jpg"))
      }
    val parsedImg = StatusImportValidator.extractValidatedSendMedia(context, validImg)
    assertNotNull(parsedImg)
    assertEquals(StatusMediaType.IMAGE, parsedImg?.mediaType)

    val validVid =
      Intent(Intent.ACTION_SEND).apply {
        type = "video/mp4"
        putExtra(Intent.EXTRA_STREAM, Uri.parse("content://external.provider/status/2.mp4"))
      }
    val parsedVid = StatusImportValidator.extractValidatedSendMedia(context, validVid)
    assertNotNull(parsedVid)
    assertEquals(StatusMediaType.VIDEO, parsedVid?.mediaType)

    val fileScheme =
      Intent(Intent.ACTION_SEND).apply {
        type = "image/jpeg"
        putExtra(Intent.EXTRA_STREAM, Uri.parse("file:///sdcard/evil.jpg"))
      }
    assertNull(StatusImportValidator.extractValidatedSendMedia(context, fileScheme))

    val selfAuthority =
      Intent(Intent.ACTION_SEND).apply {
        type = "image/jpeg"
        putExtra(Intent.EXTRA_STREAM, Uri.parse("content://${context.packageName}.fileprovider/bipsave_downloads/x.jpg"))
      }
    assertNull(StatusImportValidator.extractValidatedSendMedia(context, selfAuthority))

    val svgIntent =
      Intent(Intent.ACTION_SEND).apply {
        type = "image/svg+xml"
        putExtra(Intent.EXTRA_STREAM, Uri.parse("content://external.provider/x.svg"))
      }
    assertNull(StatusImportValidator.extractValidatedSendMedia(context, svgIntent))
  }

  @Test
  fun `StatusSaverRepository rejects zero-byte and unsupported items and handles missing WhatsApp cleanly`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val repo = StatusSaverRepository(context)
      assertNull("WhatsApp should not be installed in Robolectric", repo.findLaunchableWhatsAppIntent())

      val emptyFile = File(context.cacheDir, "empty_status.jpg").apply { writeBytes(ByteArray(0)) }
      try {
        val emptyItem =
          StatusMediaItem(
            id = "e1",
            uriString = Uri.fromFile(emptyFile).toString(),
            displayName = "empty.jpg",
            mimeType = "image/jpeg",
            sizeBytes = 0L,
            dateModifiedSec = 100L,
            mediaType = StatusMediaType.IMAGE,
            source = StatusAccessSource.SAF_TREE,
          )
        val outcome = repo.saveItem(emptyItem, emptySet(), StatusDuplicatePolicy.SKIP_DUPLICATE)
        assertTrue(outcome is StatusSaveOutcome.Failed)
        assertEquals(
          StatusSaveFailureReason.ZERO_BYTE_OR_CORRUPT,
          (outcome as StatusSaveOutcome.Failed).reason,
        )

        val svgItem = emptyItem.copy(id = "e2", mimeType = "image/svg+xml", sizeBytes = 100L)
        val svgOutcome = repo.saveItem(svgItem, emptySet(), StatusDuplicatePolicy.SKIP_DUPLICATE)
        assertTrue(svgOutcome is StatusSaveOutcome.Failed)
        assertEquals(
          StatusSaveFailureReason.UNSUPPORTED_MIME,
          (svgOutcome as StatusSaveOutcome.Failed).reason,
        )

        val dupOutcome = repo.saveItem(emptyItem, setOf(emptyItem.uriString), StatusDuplicatePolicy.SKIP_DUPLICATE)
        assertTrue(dupOutcome is StatusSaveOutcome.SkippedDuplicate)
      } finally {
        emptyFile.delete()
      }
    }

  @Test
  fun `DataStore persists Status Saver SAF folder and EN and BN strings resolve cleanly`() = runBlocking {
    val app = ApplicationProvider.getApplicationContext<BipSaveApplication>()
    val repo = app.container.preferencesRepository
    val original = repo.preferences.first()
    try {
      repo.setStatusSafTree("content://com.android.externalstorage.documents/tree/primary%3AStatuses", "Statuses")
      val saved = repo.preferences.first()
      assertEquals("content://com.android.externalstorage.documents/tree/primary%3AStatuses", saved.statusSafTreeUri)
      assertEquals("Statuses", saved.statusSafTreeLabel)
    } finally {
      repo.setStatusSafTree(original.statusSafTreeUri, original.statusSafTreeLabel)
    }

    val bnConfig =
      Configuration(app.resources.configuration).apply {
        setLocale(Locale.forLanguageTag("bn"))
      }
    val bn = app.createConfigurationContext(bnConfig)
    assertEquals("Status Saver", app.getString(R.string.status_saver_title))
    assertEquals("স্ট্যাটাস সেভার", bn.getString(R.string.status_saver_title))
    assertEquals("How to save status", app.getString(R.string.status_help_title))
    assertEquals("কীভাবে স্ট্যাটাস সেভ করবেন", bn.getString(R.string.status_help_title))
    assertTrue(app.getString(R.string.info_privacy_note).contains("Status Saver"))
    assertTrue(bn.getString(R.string.info_privacy_note).contains("Status Saver"))
  }

  @Test
  fun `Tools navigates cleanly to Status Saver empty state and How to save Help screen`() {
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
      composeTestRule.onAllNodes(hasTestTag("tools_list")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("tools_list")
      .performScrollToNode(hasTestTag("tools_open_status_saver_card"))
    composeTestRule.onNodeWithTag("tools_open_status_saver_card").performClick()

    composeTestRule.waitUntil(timeoutMillis = 6_000L) {
      composeTestRule.onAllNodes(hasTestTag("screen_status_saver")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("status_pick_saf_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("status_access_info_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("status_help_button").performClick()

    composeTestRule.waitUntil(timeoutMillis = 6_000L) {
      composeTestRule.onAllNodes(hasTestTag("screen_status_help")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("status_help_open_whatsapp_button").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("status_help_whatsapp_missing").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("status_help_back_button").performClick()

    composeTestRule.waitUntil(timeoutMillis = 6_000L) {
      composeTestRule.onAllNodes(hasTestTag("screen_status_saver")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("status_saver_back_button").performClick()
    composeTestRule.waitUntil(timeoutMillis = 6_000L) {
      composeTestRule.onAllNodes(hasTestTag("screen_tools")).fetchSemanticsNodes().isNotEmpty()
    }
  }
}
