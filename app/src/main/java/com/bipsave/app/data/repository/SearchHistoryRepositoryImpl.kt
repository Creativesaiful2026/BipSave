package com.bipsave.app.data.repository

import com.bipsave.app.data.local.BipSavePreferencesDataSource
import com.bipsave.app.domain.repository.SearchHistoryRepository
import kotlinx.coroutines.flow.Flow

/**
 * DataStore-backed implementation of [SearchHistoryRepository] (max 10, newest-first).
 */
class SearchHistoryRepositoryImpl(
  private val dataSource: BipSavePreferencesDataSource,
) : SearchHistoryRepository {

  override val recentSearches: Flow<List<String>> = dataSource.recentSearchesFlow

  override suspend fun addSearch(query: String) {
    dataSource.addRecentSearch(query)
  }

  override suspend fun removeSearch(query: String) {
    dataSource.removeRecentSearch(query)
  }

  override suspend fun clearAll() {
    dataSource.clearRecentSearches()
  }
}
