package com.bipsave.app.data.repository

import com.bipsave.app.domain.model.FeedCardItem
import com.bipsave.app.domain.model.PlaceholderTone
import com.bipsave.app.domain.repository.HomeRepository
import java.io.IOException
import kotlinx.coroutines.delay

/**
 * Local mock implementation of [HomeRepository] for Phase 1.
 * Contains strictly local sample metadata and performs zero network calls.
 */
class FakeHomeRepository(
  private val loadDelayMillis: Long = 220L,
  private val forceErrorOnce: Boolean = false,
  private val returnEmpty: Boolean = false,
) : HomeRepository {

  private var errorConsumed = false

  override suspend fun loadFeed(isRefresh: Boolean): Result<List<FeedCardItem>> {
    if (loadDelayMillis > 0L) delay(loadDelayMillis)
    if (forceErrorOnce && !errorConsumed) {
      errorConsumed = true
      return Result.failure(IOException("Simulated offline feed error"))
    }
    if (returnEmpty) {
      return Result.success(emptyList())
    }
    return Result.success(if (isRefresh) refreshedSampleFeed() else sampleFeed)
  }

  override suspend fun getHotSearches(): List<String> = sampleHotSearches

  private fun refreshedSampleFeed(): List<FeedCardItem> =
    listOf(sampleFeed.last()) + sampleFeed.dropLast(1)

  companion object {
    val sampleHotSearches: List<String> =
      listOf(
        "Nature timelapse",
        "Acoustic guitar",
        "Cooking basics",
        "Calm rain audio",
        "Photo editing",
        "Bengali stories",
      )

    val sampleFeed: List<FeedCardItem> =
      listOf(
        FeedCardItem(
          id = "feed_coastal_walk",
          title = "Morning Coastal Walk",
          subtitle = "Calm ocean horizon footage with ambient breeze — local sample card.",
          category = "Nature",
          durationLabel = "04:18",
          sourceLabel = "Sample Library",
          placeholderTone = PlaceholderTone.TEAL,
        ),
        FeedCardItem(
          id = "feed_acoustic_warmth",
          title = "Acoustic Guitar Warmup",
          subtitle = "Three simple fingerstyle patterns recorded for offline practice.",
          category = "Music",
          durationLabel = "06:42",
          sourceLabel = "Sample Library",
          placeholderTone = PlaceholderTone.AMBER,
        ),
        FeedCardItem(
          id = "feed_spice_notes",
          title = "Everyday Spice Roast",
          subtitle = "Short kitchen guide covering timing, heat, and aroma cues.",
          category = "Cooking",
          durationLabel = "03:55",
          sourceLabel = "Sample Library",
          placeholderTone = PlaceholderTone.TERRACOTTA,
        ),
        FeedCardItem(
          id = "feed_rain_notebook",
          title = "Steady Monsoon Rain",
          subtitle = "Soft ambient soundscape preview card for quiet focus sessions.",
          category = "Audio",
          durationLabel = "12:00",
          sourceLabel = "Sample Library",
          placeholderTone = PlaceholderTone.SAND,
        ),
        FeedCardItem(
          id = "feed_river_timelapse",
          title = "River Mist Timelapse",
          subtitle = "Early sunrise clouds drifting over a calm valley bend.",
          category = "Nature",
          durationLabel = "02:34",
          sourceLabel = "Sample Library",
          placeholderTone = PlaceholderTone.TEAL,
        ),
        FeedCardItem(
          id = "feed_story_session",
          title = "Short Evening Reading",
          subtitle = "Gentle narration sample highlighting Bengali and English storytelling.",
          category = "Stories",
          durationLabel = "08:15",
          sourceLabel = "Sample Library",
          placeholderTone = PlaceholderTone.AMBER,
        ),
      )
  }
}
