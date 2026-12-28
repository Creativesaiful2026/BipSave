package com.bipsave.app.domain.repository

import com.bipsave.app.domain.model.FeedCardItem
import com.bipsave.app.domain.model.SampleManifestEntry
import com.bipsave.app.domain.model.SearchPageResult
import kotlinx.coroutines.flow.Flow

/**
 * Discovery Home feed and hot-search source (local mock implementation in Phase 1).
 */
interface HomeRepository {
  suspend fun loadFeed(isRefresh: Boolean = false): Result<List<FeedCardItem>>

  suspend fun getHotSearches(): List<String>
}

/**
 * Paginated search source (local mock implementation in Phase 1).
 */
interface SearchRepository {
  suspend fun search(
    query: String,
    page: Int = 0,
    pageSize: Int = DEFAULT_PAGE_SIZE,
  ): Result<SearchPageResult>

  companion object {
    const val DEFAULT_PAGE_SIZE = 6
  }
}

/**
 * Local sample-link manifest used to classify pasted links honestly before Phase 4 extraction.
 */
interface SampleLinkManifestRepository {
  fun matchUrl(url: String): SampleManifestEntry?

  fun allSamples(): List<SampleManifestEntry>
}

/**
 * Persistent recent-search history (max 10, newest first).
 */
interface SearchHistoryRepository {
  val recentSearches: Flow<List<String>>

  suspend fun addSearch(query: String)

  suspend fun removeSearch(query: String)

  suspend fun clearAll()
}
