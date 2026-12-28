package com.bipsave.app.domain.model

/**
 * Runtime state model for a single browser tab.
 * Normal tabs are persisted in Room; Incognito tabs exist strictly in memory.
 */
data class BrowserTab(
  val id: String,
  val url: String = "",
  val title: String = "",
  val faviconKey: String? = null,
  val isIncognito: Boolean = false,
  val position: Int = 0,
  val isLoading: Boolean = false,
  val progress: Int = 0,
  val canGoBack: Boolean = false,
  val canGoForward: Boolean = false,
  val errorMessage: String? = null,
  val isSslError: Boolean = false,
  val isRendererCrashed: Boolean = false,
  val lastRecordedUrl: String? = null,
)

/**
 * Domain representation of a Speed Dial shortcut.
 */
data class SpeedDialSite(
  val id: Long = 0L,
  val title: String,
  val url: String,
  val canonicalUrl: String,
  val sortOrder: Int,
  val isDefault: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
)

/**
 * Domain representation of a saved Bookmark.
 */
data class BookmarkItem(
  val id: Long = 0L,
  val title: String,
  val url: String,
  val canonicalUrl: String,
  val faviconKey: String? = null,
  val createdAt: Long = System.currentTimeMillis(),
)

/**
 * Domain representation of a single normal-tab browsing history visit.
 * Incognito visits are strictly excluded.
 */
data class HistoryItem(
  val id: Long = 0L,
  val title: String,
  val url: String,
  val visitedAt: Long = System.currentTimeMillis(),
)

/**
 * Date-grouped section header used on the Web History screen (S-13).
 */
sealed interface HistoryDateBucket {
  data object Today : HistoryDateBucket

  data object Yesterday : HistoryDateBucket

  data class OlderDate(val formattedDate: String) : HistoryDateBucket
}

data class HistoryDateGroup(
  val bucket: HistoryDateBucket,
  val items: List<HistoryItem>,
)

/**
 * Result of classifying user input in the Browser address/search bar.
 */
sealed interface AddressInputResult {
  data object Empty : AddressInputResult

  data class LoadUrl(val url: String, val host: String) : AddressInputResult

  data class SearchQuery(val query: String, val searchUrl: String) : AddressInputResult

  data class ExternalSchemePrompt(val scheme: String, val uri: String) : AddressInputResult

  data class BlockedScheme(val scheme: String) : AddressInputResult

  data object InvalidAddress : AddressInputResult
}

/**
 * Result of classifying a navigation URL intercepted inside WebViewClient.
 */
sealed interface WebNavigationDecision {
  data object AllowInWebView : WebNavigationDecision

  data class PromptExternalApp(val scheme: String, val uri: String) : WebNavigationDecision

  data class BlockUnsupportedScheme(val scheme: String) : WebNavigationDecision
}

/**
 * Validation result returned when adding/editing a Speed Dial site or Bookmark.
 */
sealed interface SiteSaveResult {
  data object Success : SiteSaveResult

  data object EmptyTitle : SiteSaveResult

  data object InvalidUrl : SiteSaveResult

  data object DuplicateUrl : SiteSaveResult
}
