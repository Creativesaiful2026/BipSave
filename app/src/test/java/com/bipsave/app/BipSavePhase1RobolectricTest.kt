package com.bipsave.app

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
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
 * Robolectric smoke checks for Phase 1 onboarding language selection, immediate Bengali switch,
 * bottom navigation shell, search navigation, and Tools build info.
 * Manual physical-device/emulator verification is still required for T-01xx / T-02xx / T-03xx.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BipSavePhase1RobolectricTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `app identity and Bengali resources resolve correctly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("BipSave", context.getString(R.string.app_name))
    assertEquals("com.bipsave.app", context.packageName)

    val bnConfig = Configuration(context.resources.configuration)
    bnConfig.setLocale(Locale.forLanguageTag("bn"))
    val bnContext = context.createConfigurationContext(bnConfig)
    assertEquals("ডাউনলোড", bnContext.getString(R.string.tab_download_label))
    assertEquals("ফাইল", bnContext.getString(R.string.tab_files_label))
    assertEquals("টুলস", bnContext.getString(R.string.tab_tools_label))
    assertEquals("আপনার ভাষা বেছে নিন", bnContext.getString(R.string.onboarding_title))
  }

  @Test
  fun `onboarding selects Bengali immediately, enters shell, searches, and switches tabs`() {
    composeTestRule.waitUntil(timeoutMillis = 8_000L) {
      val hasOnboarding =
        composeTestRule.onAllNodes(
          androidx.compose.ui.test.hasTestTag("screen_onboarding")
        ).fetchSemanticsNodes().isNotEmpty()
      val hasHome =
        composeTestRule.onAllNodes(
          androidx.compose.ui.test.hasTestTag("screen_download_home")
        ).fetchSemanticsNodes().isNotEmpty()
      hasOnboarding || hasHome
    }

    if (
      composeTestRule.onAllNodes(
        androidx.compose.ui.test.hasTestTag("screen_onboarding")
      ).fetchSemanticsNodes().isNotEmpty()
    ) {
      composeTestRule.onNodeWithTag("onboarding_lang_bn").performScrollTo().performClick()
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithText("আপনার ভাষা বেছে নিন").assertIsDisplayed()

      composeTestRule.onNodeWithTag("onboarding_continue_button").performScrollTo().performClick()
      composeTestRule.waitUntil(timeoutMillis = 8_000L) {
        composeTestRule.onAllNodes(
          androidx.compose.ui.test.hasTestTag("screen_download_home")
        ).fetchSemanticsNodes().isNotEmpty()
      }
    }

    composeTestRule.onNodeWithTag("nav_tab_download").assertIsSelected()
    composeTestRule.onNodeWithTag("home_search_input").performTextInput("   ")
    composeTestRule.onNodeWithTag("home_search_submit").performClick()
    composeTestRule.waitForIdle()
    // Blank/whitespace search must stay on Home.
    composeTestRule.onNodeWithTag("screen_download_home").assertIsDisplayed()

    composeTestRule.onNodeWithTag("home_search_input").performTextInput("nature")
    composeTestRule.onNodeWithTag("home_search_submit").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodes(
        androidx.compose.ui.test.hasTestTag("screen_search")
      ).fetchSemanticsNodes().isNotEmpty()
    }

    // Reselecting active Download tab pops back to Download Home root.
    composeTestRule.onNodeWithTag("nav_tab_download").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodes(
        androidx.compose.ui.test.hasTestTag("screen_download_home")
      ).fetchSemanticsNodes().isNotEmpty()
    }

    // Switch to Files and Tools placeholders.
    composeTestRule.onNodeWithTag("nav_tab_files").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("nav_tab_files").assertIsSelected()
    composeTestRule.onNodeWithTag("screen_files").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_tab_tools").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("nav_tab_tools").assertIsSelected()
    composeTestRule.onNodeWithTag("screen_tools").assertIsDisplayed()
    composeTestRule.onNodeWithTag("tools_list")
      .performScrollToNode(hasTestTag("tools_build_info_card"))
    composeTestRule.onNodeWithTag("tools_build_info_card").assertIsDisplayed()
  }
}
