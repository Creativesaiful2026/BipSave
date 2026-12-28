package com.bipsave.app.domain.model

/**
 * Visual placeholder tone for local mock feed/search cards (no external image fetches in Phase 1).
 */
enum class PlaceholderTone {
  TEAL,
  AMBER,
  TERRACOTTA,
  SAND,
}

/**
 * Card item displayed in the Phase 1 local mock Home discovery feed.
 */
data class FeedCardItem(
  val id: String,
  val title: String,
  val subtitle: String,
  val category: String,
  val durationLabel: String,
  val sourceLabel: String,
  val placeholderTone: PlaceholderTone,
  val isSampleMedia: Boolean = true,
)

/**
 * Item displayed on the dedicated Phase 1 Search screen from FakeSearchRepository.
 */
data class SearchResultItem(
  val id: String,
  val title: String,
  val creator: String,
  val durationLabel: String,
  val category: String,
  val sourceLabel: String,
  val summary: String,
  val placeholderTone: PlaceholderTone,
)

/**
 * Paginated result returned by [com.bipsave.app.domain.repository.SearchRepository].
 */
data class SearchPageResult(
  val items: List<SearchResultItem>,
  val page: Int,
  val hasMore: Boolean,
)

/**
 * Entry in the local sample-link manifest used to demonstrate honest Phase 1 paste-link matching.
 */
data class SampleManifestEntry(
  val url: String,
  val title: String,
  val sourceLabel: String,
  val durationLabel: String,
  val formatSummary: String,
)

/**
 * Validation result produced when parsing user-pasted clipboard text.
 */
sealed interface UrlValidationResult {
  data class Valid(val normalizedUrl: String, val host: String) : UrlValidationResult

  data object Empty : UrlValidationResult

  data object InvalidSyntax : UrlValidationResult

  data class UnsupportedScheme(val scheme: String) : UrlValidationResult
}

/**
 * Outcome presented in the Paste-link bottom sheet or inline guidance message.
 */
sealed interface PasteLinkOutcome {
  data class MatchedSample(val entry: SampleManifestEntry) : PasteLinkOutcome

  data class UnsupportedLink(val url: String, val host: String) : PasteLinkOutcome
}

/**
 * Unified detail payload opened when tapping a mock feed card or search result.
 * Never fakes playback or download in Phase 1.
 */
data class MediaPlaceholderDetail(
  val title: String,
  val subtitle: String,
  val category: String,
  val durationLabel: String,
  val sourceLabel: String,
  val placeholderTone: PlaceholderTone,
)
