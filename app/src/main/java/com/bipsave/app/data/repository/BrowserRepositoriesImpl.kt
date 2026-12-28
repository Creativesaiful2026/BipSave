package com.bipsave.app.data.repository

import com.bipsave.app.data.local.BipSavePreferencesDataSource
import com.bipsave.app.data.local.BookmarkDao
import com.bipsave.app.data.local.BookmarkEntity
import com.bipsave.app.data.local.BrowserTabDao
import com.bipsave.app.data.local.BrowserTabEntity
import com.bipsave.app.data.local.HistoryDao
import com.bipsave.app.data.local.HistoryEntity
import com.bipsave.app.data.local.SpeedDialDao
import com.bipsave.app.data.local.SpeedDialEntity
import com.bipsave.app.domain.model.BookmarkItem
import com.bipsave.app.domain.model.BrowserTab
import com.bipsave.app.domain.model.HistoryItem
import com.bipsave.app.domain.model.SiteSaveResult
import com.bipsave.app.domain.model.SpeedDialSite
import com.bipsave.app.domain.repository.BookmarksRepository
import com.bipsave.app.domain.repository.BrowserTabsRepository
import com.bipsave.app.domain.repository.SpeedDialRepository
import com.bipsave.app.domain.repository.WebHistoryRepository
import com.bipsave.app.domain.util.BrowserUrlPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class BrowserTabsRepositoryImpl(
  private val tabDao: BrowserTabDao,
) : BrowserTabsRepository {

  override suspend fun loadNormalTabs(): List<BrowserTab> =
    tabDao.getAll().map { entity ->
      BrowserTab(
        id = entity.id,
        url = entity.url,
        title = entity.title,
        faviconKey = entity.faviconKey,
        isIncognito = false,
        position = entity.position,
      )
    }

  override suspend fun saveNormalTabs(tabs: List<BrowserTab>, activeTabId: String?) {
    // Strictly refuse to persist any incognito tab.
    val now = System.currentTimeMillis()
    val entities =
      tabs
        .filterNot { it.isIncognito }
        .mapIndexed { index, tab ->
          BrowserTabEntity(
            id = tab.id,
            url = tab.url,
            title = tab.title,
            faviconKey = tab.faviconKey,
            position = index,
            isActive = tab.id == activeTabId,
            updatedAt = now,
          )
        }
    tabDao.replaceAll(entities)
  }

  override suspend fun clearAllNormalTabs() {
    tabDao.clearAll()
  }
}

class SpeedDialRepositoryImpl(
  private val speedDialDao: SpeedDialDao,
  private val preferencesDataSource: BipSavePreferencesDataSource,
) : SpeedDialRepository {

  override val sites: Flow<List<SpeedDialSite>> =
    speedDialDao.observeAll().map { entities ->
      entities.map { entity ->
        SpeedDialSite(
          id = entity.id,
          title = entity.title,
          url = entity.url,
          canonicalUrl = entity.canonicalUrl,
          sortOrder = entity.sortOrder,
          isDefault = entity.isDefault,
          createdAt = entity.createdAt,
        )
      }
    }

  override suspend fun ensureSeeded() {
    if (preferencesDataSource.isSpeedDialSeeded()) return
    if (speedDialDao.count() == 0) {
      val now = System.currentTimeMillis()
      val defaults =
        defaultSites.mapIndexed { index, pair ->
          val (title, url) = pair
          SpeedDialEntity(
            title = title,
            url = url,
            canonicalUrl = BrowserUrlPolicy.canonicalKey(url),
            sortOrder = index,
            isDefault = true,
            createdAt = now + index,
          )
        }
      speedDialDao.insertAll(defaults)
    }
    preferencesDataSource.markSpeedDialSeeded()
  }

  override suspend fun addSite(title: String, url: String): SiteSaveResult {
    val cleanTitle = title.trim()
    if (cleanTitle.isEmpty()) return SiteSaveResult.EmptyTitle
    val validatedUrl = BrowserUrlPolicy.validateSiteUrl(url) ?: return SiteSaveResult.InvalidUrl
    val canonical = BrowserUrlPolicy.canonicalKey(validatedUrl)
    if (speedDialDao.findByCanonicalUrl(canonical) != null) return SiteSaveResult.DuplicateUrl

    val nextOrder = (speedDialDao.maxSortOrder() ?: -1) + 1
    val insertedId =
      speedDialDao.insert(
        SpeedDialEntity(
          title = cleanTitle.take(60),
          url = validatedUrl,
          canonicalUrl = canonical,
          sortOrder = nextOrder,
          isDefault = false,
          createdAt = System.currentTimeMillis(),
        ),
      )
    return if (insertedId == -1L) SiteSaveResult.DuplicateUrl else SiteSaveResult.Success
  }

  override suspend fun updateSite(id: Long, title: String, url: String): SiteSaveResult {
    val cleanTitle = title.trim()
    if (cleanTitle.isEmpty()) return SiteSaveResult.EmptyTitle
    val validatedUrl = BrowserUrlPolicy.validateSiteUrl(url) ?: return SiteSaveResult.InvalidUrl
    val canonical = BrowserUrlPolicy.canonicalKey(validatedUrl)
    val existing = speedDialDao.findByCanonicalUrl(canonical)
    if (existing != null && existing.id != id) return SiteSaveResult.DuplicateUrl

    speedDialDao.updateSite(
      id = id,
      title = cleanTitle.take(60),
      url = validatedUrl,
      canonicalUrl = canonical,
    )
    return SiteSaveResult.Success
  }

  override suspend fun deleteSite(id: Long) {
    speedDialDao.deleteById(id)
  }

  override suspend fun reorderSites(orderedIds: List<Long>) {
    speedDialDao.applyOrder(orderedIds)
  }

  companion object {
    // Authorised/standard HTTPS documentation & reference sites (no copied third-party icons/data).
    val defaultSites: List<Pair<String, String>> =
      listOf(
        "Example Page" to "https://example.org",
        "Android Docs" to "https://developer.android.com",
        "Wikipedia" to "https://www.wikipedia.org",
        "MDN Web Docs" to "https://developer.mozilla.org",
        "W3C Standards" to "https://www.w3.org",
      )
  }
}

class BookmarksRepositoryImpl(
  private val bookmarkDao: BookmarkDao,
) : BookmarksRepository {

  override val bookmarks: Flow<List<BookmarkItem>> =
    bookmarkDao.observeAll().map { entities ->
      entities.map { entity ->
        BookmarkItem(
          id = entity.id,
          title = entity.title,
          url = entity.url,
          canonicalUrl = entity.canonicalUrl,
          faviconKey = entity.faviconKey,
          createdAt = entity.createdAt,
        )
      }
    }

  override suspend fun addBookmark(
    title: String,
    url: String,
    faviconKey: String?,
  ): SiteSaveResult {
    val validatedUrl = BrowserUrlPolicy.validateSiteUrl(url) ?: return SiteSaveResult.InvalidUrl
    val cleanTitle = BrowserUrlPolicy.displayHostOrTitle(title, validatedUrl)
    val canonical = BrowserUrlPolicy.canonicalKey(validatedUrl)
    if (bookmarkDao.findByCanonicalUrl(canonical) != null) return SiteSaveResult.DuplicateUrl

    val inserted =
      bookmarkDao.insert(
        BookmarkEntity(
          title = cleanTitle.take(100),
          url = validatedUrl,
          canonicalUrl = canonical,
          faviconKey = faviconKey,
          createdAt = System.currentTimeMillis(),
        ),
      )
    return if (inserted == -1L) SiteSaveResult.DuplicateUrl else SiteSaveResult.Success
  }

  override suspend fun updateBookmark(id: Long, title: String, url: String): SiteSaveResult {
    val cleanTitle = title.trim()
    if (cleanTitle.isEmpty()) return SiteSaveResult.EmptyTitle
    val validatedUrl = BrowserUrlPolicy.validateSiteUrl(url) ?: return SiteSaveResult.InvalidUrl
    val canonical = BrowserUrlPolicy.canonicalKey(validatedUrl)
    val existing = bookmarkDao.findByCanonicalUrl(canonical)
    if (existing != null && existing.id != id) return SiteSaveResult.DuplicateUrl

    bookmarkDao.updateBookmark(
      id = id,
      title = cleanTitle.take(100),
      url = validatedUrl,
      canonicalUrl = canonical,
    )
    return SiteSaveResult.Success
  }

  override suspend fun deleteBookmark(id: Long) {
    bookmarkDao.deleteById(id)
  }
}

class WebHistoryRepositoryImpl(
  private val historyDao: HistoryDao,
) : WebHistoryRepository {

  override val history: Flow<List<HistoryItem>> =
    historyDao.observeAll().map { entities ->
      entities.map { entity ->
        HistoryItem(
          id = entity.id,
          title = entity.title,
          url = entity.url,
          visitedAt = entity.visitedAt,
        )
      }
    }

  override suspend fun recordVisit(title: String, url: String, isIncognito: Boolean) {
    // Strictly never record incognito visits or non-http(s) URLs.
    if (isIncognito) return
    if (!BrowserUrlPolicy.isHttpOrHttps(url)) return

    val cleanUrl = url.trim()
    val cleanTitle = BrowserUrlPolicy.displayHostOrTitle(title, cleanUrl)
    val latest = historyDao.getLatest()
    if (latest != null && latest.url == cleanUrl) {
      // Skip consecutive duplicate reload/back-forward spam.
      return
    }
    historyDao.insert(
      HistoryEntity(
        title = cleanTitle.take(120),
        url = cleanUrl,
        visitedAt = System.currentTimeMillis(),
      ),
    )
  }

  override suspend fun deleteEntry(id: Long) {
    historyDao.deleteById(id)
  }

  override suspend fun clearAll() {
    historyDao.clearAll()
  }
}
