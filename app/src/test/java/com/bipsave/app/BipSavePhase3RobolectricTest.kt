package com.bipsave.app

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Binder
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.test.core.app.ApplicationProvider
import com.bipsave.app.data.repository.OwnMediaRepository
import com.bipsave.app.player.BipSaveMediaService
import com.bipsave.app.player.PipController
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * Robolectric smoke tests for Phase 3 Player resources, PiP param builder,
 * opening PlayerScreen from the Home sample media card, lock/unlock, and options sheet.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BipSavePhase3RobolectricTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `phase 3 Bengali string resources resolve properly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bnConfig = Configuration(context.resources.configuration)
    bnConfig.setLocale(Locale.forLanguageTag("bn"))
    val bn = context.createConfigurationContext(bnConfig)

    assertEquals("প্লেয়ার", bn.getString(R.string.player_title))
    assertEquals("স্যাম্পল MP4", bn.getString(R.string.player_type_mp4))
    assertEquals("স্যাম্পল অডিও", bn.getString(R.string.player_type_audio))
    assertEquals("স্যাম্পল HLS", bn.getString(R.string.player_type_hls))
    assertEquals("প্লেব্যাক অপশন", bn.getString(R.string.player_options_title))
    assertEquals("স্যাম্পল চালান", bn.getString(R.string.detail_play_sample_button))
  }

  @Test
  fun `PipController builds valid PictureInPictureParams with two remote actions`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val paramsPlaying = PipController.buildParams(context, aspectRatio = 16f / 9f, isPlaying = true)
    val paramsExtreme = PipController.buildParams(context, aspectRatio = 99f, isPlaying = false)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      assertEquals(2, paramsPlaying.actions.size)
      assertEquals(2, paramsExtreme.actions.size)
      val playingRatio = paramsPlaying.aspectRatio?.toFloat() ?: -1f
      val extremeRatio = paramsExtreme.aspectRatio?.toFloat() ?: -1f
      assertTrue(playingRatio in 0.42f..2.38f)
      assertTrue(extremeRatio in 0.42f..2.38f)
    }
  }

  @Test
  fun `home sample MP4 card opens PlayerScreen, toggles lock, and opens options sheet`() {
    // Robolectric's ShadowInstrumentation passes a null ComponentName on unbound services;
    // stub a non-null ComponentName so Media3 handles service binding safely in JVM tests.
    val app = ApplicationProvider.getApplicationContext<Application>()
    val serviceComponent = ComponentName(app, BipSaveMediaService::class.java)
    Shadows.shadowOf(app).setComponentNameAndServiceForBindServiceForIntent(
      Intent("androidx.media3.session.MediaSessionService").setComponent(serviceComponent),
      serviceComponent,
      Binder(),
    )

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

    composeTestRule.onNodeWithTag("home_feed_list").performScrollToKey("sample_player")
    composeTestRule
      .onNodeWithTag("home_sample_${OwnMediaRepository.ID_SAMPLE_MP4}")
      .performClick()

    composeTestRule.waitUntil(timeoutMillis = 6_000L) {
      composeTestRule.onAllNodes(hasTestTag("screen_player")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("player_media_title").assertIsDisplayed()

    // Verify lock toggle works cleanly.
    composeTestRule.onNodeWithTag("player_lock_button").performClick()
    composeTestRule.waitUntil(timeoutMillis = 3_000L) {
      composeTestRule.onAllNodes(hasTestTag("player_locked_badge")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("player_lock_button").performClick()
    composeTestRule.waitForIdle()

    // Verify options sheet opens from metadata action button (visible regardless of overlay auto-hide).
    composeTestRule.onNodeWithTag("player_metadata_options_button").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 4_000L) {
      composeTestRule.onAllNodes(hasTestTag("player_options_sheet")).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("player_loop_switch").assertIsDisplayed()
  }
}
