package com.bipsave.app

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Robolectric smoke checks for Phase 2 navigation to Sites, Bookmarks, History, and Browser,
 * empty/seeded state rendering, form validation error display, and Bengali string resources.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BipSavePhase2RobolectricTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `phase 2 Bengali string resources resolve properly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bnConfig = Configuration(context.resources.configuration)
    bnConfig.setLocale(Locale.forLanguageTag("bn"))
    val bn = context.createConfigurationContext(bnConfig)

    assertEquals("ব্রাউজার", bn.getString(R.string.quick_access_browser))
    assertEquals("সাইটসমূহ", bn.getString(R.string.sites_title))
    assertEquals("বুকমার্ক", bn.getString(R.string.bookmarks_title))
    assertEquals("ইতিহাস", bn.getString(R.string.history_title))
    assertEquals("ইনকগনিটো", bn.getString(R.string.browser_incognito_badge))
  }

  @Test
  fun `quick access opens Sites, Bookmarks, History, and Browser routes cleanly`() {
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

    // 1. Sites (Speed Dial) — verifies add dialog validation error on empty input.
    composeTestRule.onNodeWithTag("quick_access_sites").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodes(hasTestTag("screen_speed_dial")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("sites_add_fab").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("site_editor_save").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("site_editor_error").assertIsDisplayed()
    composeTestRule.onNodeWithTag("site_editor_cancel").performClick()
    composeTestRule.onNodeWithTag("sites_back_button").performClick()

    // 2. Bookmarks — empty state & add dialog.
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodes(hasTestTag("screen_download_home")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("quick_access_bookmarks").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodes(hasTestTag("screen_bookmarks")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("bookmarks_empty_state").assertIsDisplayed()
    composeTestRule.onNodeWithTag("bookmarks_back_button").performClick()

    // 3. History — empty state.
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodes(hasTestTag("screen_download_home")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("quick_access_history").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodes(hasTestTag("screen_web_history")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("history_empty_state").assertIsDisplayed()
    composeTestRule.onNodeWithTag("history_back_button").performClick()

    // 4. Browser — opens start pane and tabs sheet.
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodes(hasTestTag("screen_download_home")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("quick_access_browser").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodes(hasTestTag("screen_browser")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("browser_tabs_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("browser_tabs_sheet").assertIsDisplayed()
    composeTestRule.onNodeWithTag("tabs_new_incognito_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("browser_incognito_badge").assertIsDisplayed()

    // Close back out cleanly (address bar accepts input without crashing).
    composeTestRule.onNodeWithTag("browser_address_input").performTextInput("javascript:alert(1)")
    composeTestRule.onNodeWithTag("browser_exit_button").performClick()
  }
}
