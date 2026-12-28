package com.bipsave.app.data.repository

import com.bipsave.app.domain.model.PlaceholderTone
import com.bipsave.app.domain.model.SearchPageResult
import com.bipsave.app.domain.model.SearchResultItem
import com.bipsave.app.domain.repository.SearchRepository
import java.io.IOException
import kotlinx.coroutines.delay

/**
 * Local mock implementation of [SearchRepository] supporting deterministic pagination,
 * empty-result states, and retryable error simulation (query containing "error").
 * Zero real network calls.
 */
class FakeSearchRepository(
  private val loadDelayMillis: Long = 240L,
  private val failOnce: Boolean = false,
) : SearchRepository {

  private var errorConsumed = false

  override suspend fun search(
    query: String,
    page: Int,
    pageSize: Int,
  ): Result<SearchPageResult> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) {
      return Result.success(SearchPageResult(items = emptyList(), page = 0, hasMore = false))
    }

    if (loadDelayMillis > 0L) delay(loadDelayMillis)

    if ((failOnce && !errorConsumed) || trimmed.equals("error", ignoreCase = true)) {
      errorConsumed = true
      return Result.failure(IOException("Simulated search error"))
    }

    val safePage = page.coerceAtLeast(0)
    val safePageSize = pageSize.coerceAtLeast(1)

    val matched =
      catalog.filter { item ->
        item.title.contains(trimmed, ignoreCase = true) ||
          item.category.contains(trimmed, ignoreCase = true) ||
          item.creator.contains(trimmed, ignoreCase = true) ||
          item.summary.contains(trimmed, ignoreCase = true)
      }

    // If the user explicitly searches an unmatched keyword, honor empty state honestly.
    val startIndex = safePage * safePageSize
    if (startIndex >= matched.size) {
      return Result.success(SearchPageResult(items = emptyList(), page = safePage, hasMore = false))
    }

    val endIndex = (startIndex + safePageSize).coerceAtMost(matched.size)
    val slice = matched.subList(startIndex, endIndex)
    val hasMore = endIndex < matched.size
    return Result.success(SearchPageResult(items = slice, page = safePage, hasMore = hasMore))
  }

  companion object {
    val catalog: List<SearchResultItem> =
      listOf(
        SearchResultItem(
          id = "sr_01",
          title = "Nature Timelapse: Dawn Over Hills",
          creator = "Open Field Notes",
          durationLabel = "03:12",
          category = "Nature",
          sourceLabel = "Local Sample",
          summary = "Time-compressed sunrise sequence over quiet mist-covered hills.",
          placeholderTone = PlaceholderTone.TEAL,
        ),
        SearchResultItem(
          id = "sr_02",
          title = "Nature Timelapse: Tidal Pool",
          creator = "Coast Archive",
          durationLabel = "04:40",
          category = "Nature",
          sourceLabel = "Local Sample",
          summary = "Low-tide patterns and gentle water ripples captured in daylight.",
          placeholderTone = PlaceholderTone.TEAL,
        ),
        SearchResultItem(
          id = "sr_03",
          title = "Nature Timelapse: Cloud Drift",
          creator = "Skyline Log",
          durationLabel = "02:50",
          category = "Nature",
          sourceLabel = "Local Sample",
          summary = "Golden-hour clouds passing slowly across a wide horizon.",
          placeholderTone = PlaceholderTone.AMBER,
        ),
        SearchResultItem(
          id = "sr_04",
          title = "Acoustic Guitar Basics: Open Chords",
          creator = "Studio Porch",
          durationLabel = "08:05",
          category = "Music",
          sourceLabel = "Local Sample",
          summary = "Beginner-friendly open chord transitions with steady tempo cues.",
          placeholderTone = PlaceholderTone.AMBER,
        ),
        SearchResultItem(
          id = "sr_05",
          title = "Acoustic Guitar: Warm Evening Melody",
          creator = "Wood & Wire",
          durationLabel = "05:19",
          category = "Music",
          sourceLabel = "Local Sample",
          summary = "Soft fingerstyle instrumental piece from the local sample set.",
          placeholderTone = PlaceholderTone.SAND,
        ),
        SearchResultItem(
          id = "sr_06",
          title = "Cooking Basics: Lentil Soup",
          creator = "Warm Kitchen",
          durationLabel = "06:28",
          category = "Cooking",
          sourceLabel = "Local Sample",
          summary = "Step-by-step preparation notes using everyday pantry spices.",
          placeholderTone = PlaceholderTone.TERRACOTTA,
        ),
        SearchResultItem(
          id = "sr_07",
          title = "Cooking Basics: Roasted Flatbread",
          creator = "Warm Kitchen",
          durationLabel = "04:55",
          category = "Cooking",
          sourceLabel = "Local Sample",
          summary = "Simple stovetop technique focusing on dough rest and pan heat.",
          placeholderTone = PlaceholderTone.TERRACOTTA,
        ),
        SearchResultItem(
          id = "sr_08",
          title = "Calm Rain Audio: Rooftop Pattern",
          creator = "Quiet Room",
          durationLabel = "15:00",
          category = "Audio",
          sourceLabel = "Local Sample",
          summary = "Steady light rain sound sample designed for study or rest.",
          placeholderTone = PlaceholderTone.SAND,
        ),
        SearchResultItem(
          id = "sr_09",
          title = "Calm Rain Audio: Garden Leaves",
          creator = "Quiet Room",
          durationLabel = "10:30",
          category = "Audio",
          sourceLabel = "Local Sample",
          summary = "Soft rainfall against wide leaves with minimal background hum.",
          placeholderTone = PlaceholderTone.TEAL,
        ),
        SearchResultItem(
          id = "sr_10",
          title = "Photo Editing: Natural Color Balance",
          creator = "Frame Craft",
          durationLabel = "07:14",
          category = "Tutorial",
          sourceLabel = "Local Sample",
          summary = "Adjusting warm highlights and subtle shadows without oversaturation.",
          placeholderTone = PlaceholderTone.AMBER,
        ),
        SearchResultItem(
          id = "sr_11",
          title = "Photo Editing: Clean Cropping Rules",
          creator = "Frame Craft",
          durationLabel = "05:02",
          category = "Tutorial",
          sourceLabel = "Local Sample",
          summary = "Framing portraits and landscapes cleanly for mobile screens.",
          placeholderTone = PlaceholderTone.TERRACOTTA,
        ),
        SearchResultItem(
          id = "sr_12",
          title = "Bengali Stories: The Lantern Boat",
          creator = "Padma Audio",
          durationLabel = "09:45",
          category = "Stories",
          sourceLabel = "Local Sample",
          summary = "Short fictional reading set on a quiet river dusk.",
          placeholderTone = PlaceholderTone.AMBER,
        ),
        SearchResultItem(
          id = "sr_13",
          title = "Bengali Stories: Morning Tea Stall",
          creator = "Padma Audio",
          durationLabel = "07:36",
          category = "Stories",
          sourceLabel = "Local Sample",
          summary = "Everyday neighborhood sketch celebrating calm morning routines.",
          placeholderTone = PlaceholderTone.SAND,
        ),
        SearchResultItem(
          id = "sr_14",
          title = "Nature Walk: Forest Stream",
          creator = "Open Field Notes",
          durationLabel = "06:11",
          category = "Nature",
          sourceLabel = "Local Sample",
          summary = "Clear water flowing over smooth pebbles in shaded woods.",
          placeholderTone = PlaceholderTone.TEAL,
        ),
        SearchResultItem(
          id = "sr_15",
          title = "Nature Timelapse: Bamboo Grove",
          creator = "Skyline Log",
          durationLabel = "03:48",
          category = "Nature",
          sourceLabel = "Local Sample",
          summary = "Sunlight shifting gently through tall green stems.",
          placeholderTone = PlaceholderTone.TEAL,
        ),
        SearchResultItem(
          id = "sr_16",
          title = "Nature Timelapse: Harbour Dusk",
          creator = "Coast Archive",
          durationLabel = "04:22",
          category = "Nature",
          sourceLabel = "Local Sample",
          summary = "Boats settling quietly as warm harbour lanterns turn on.",
          placeholderTone = PlaceholderTone.AMBER,
        ),
        SearchResultItem(
          id = "sr_17",
          title = "Nature Timelapse: Mountain Ridge",
          creator = "Open Field Notes",
          durationLabel = "05:09",
          category = "Nature",
          sourceLabel = "Local Sample",
          summary = "Afternoon shadows gliding across sunlit terraced slopes.",
          placeholderTone = PlaceholderTone.SAND,
        ),
        SearchResultItem(
          id = "sr_18",
          title = "Nature Timelapse: Rain Clearing",
          creator = "Skyline Log",
          durationLabel = "03:35",
          category = "Nature",
          sourceLabel = "Local Sample",
          summary = "Dark clouds opening up to soft amber evening light.",
          placeholderTone = PlaceholderTone.TERRACOTTA,
        ),
      )
  }
}
