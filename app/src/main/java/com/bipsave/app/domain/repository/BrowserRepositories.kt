package com.bipsave.app.domain.repository

import com.bipsave.app.domain.model.BookmarkItem
import com.bipsave.app.domain.model.BrowserTab
import com.bipsave.app.domain.model.HistoryItem
import com.bipsave.app.domain.model.SiteSaveResult
import com.bipsave.app.domain.model.SpeedDialSite
import kotlinx.coroutines.flow.Flow

/**
 * Persistence for normal browser tabs ONLY (incognito tabs are strictly forbidden here).
 */
interface BrowserTabsRepository {
  suspend fun loadNormalTabs(): List<BrowserTab>

  suspend fun saveNormalTabs(tabs: List<BrowserTab>, activeTabId: String?)

  suspend fun clearAllNormalTabs()
}

/**
 * Speed Dial repository with one-time seeding, validation, duplicate protection, and order persistence.
 */
interface SpeedDialRepository {
  val sites: Flow<List<SpeedDialSite>>

  suspend fun ensureSeeded()

  suspend fun addSite(title: String, url: String): SiteSaveResult

  suspend fun updateSite(id: Long, title: String, url: String): SiteSaveResult

  suspend fun deleteSite(id: Long)

  suspend fun reorderSites(orderedIds: List<Long>)
}

/**
 * Bookmarks repository with duplicate check and reactive updates.
 */
interface BookmarksRepository {
  val bookmarks: Flow<List<BookmarkItem>>

  suspend fun addBookmark(title: String, url: String, faviconKey: String? = null): SiteSaveResult

  suspend fun updateBookmark(id: Long, title: String, url: String): SiteSaveResult

  suspend fun deleteBookmark(id: Long)
}

/**
 * Normal-tab Web History repository. Incognito visits must never be passed to [recordVisit].
 */
interface WebHistoryRepository {
  val history: Flow<List<HistoryItem>>

  suspend fun recordVisit(title: String, url: String, isIncognito: Boolean)

  suspend fun deleteEntry(id: Long)

  suspend fun clearAll()
}
