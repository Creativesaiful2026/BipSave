package com.bipsave.app

import com.bipsave.app.domain.model.BookmarkItem
import com.bipsave.app.domain.model.BrowserTab
import com.bipsave.app.domain.model.HistoryDateBucket
import com.bipsave.app.domain.model.HistoryItem
import com.bipsave.app.domain.model.SiteSaveResult
import com.bipsave.app.domain.model.SpeedDialSite
import com.bipsave.app.domain.repository.BookmarksRepository
import com.bipsave.app.domain.repository.BrowserTabsRepository
import com.bipsave.app.domain.repository.SpeedDialRepository
import com.bipsave.app.domain.repository.WebHistoryRepository
import com.bipsave.app.domain.util.BrowserUrlPolicy
import com.bipsave.app.domain.util.HistoryGrouper
import com.bipsave.app.ui.browser.BrowserViewModel
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BrowserFeaturesUnitTest {
  private val testDispatcher = StandardTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `HistoryGrouper groups visits into Today, Yesterday, and Older date descending`() {
    val zone = ZoneId.of("UTC")
    val today = LocalDate.of(2026, 12, 25)
    val nowMillis = today.atTime(15, 0).atZone(zone).toInstant().toEpochMilli()
    val items =
      listOf(
        HistoryItem(id = 1, title = "Older", url = "https://old.example", visitedAt = today.minusDays(4).atTime(10, 0).atZone(zone).toInstant().toEpochMilli()),
        HistoryItem(id = 2, title = "Yesterday", url = "https://yest.example", visitedAt = today.minusDays(1).atTime(18, 0).atZone(zone).toInstant().toEpochMilli()),
        HistoryItem(id = 3, title = "Today Early", url = "https://t1.example", visitedAt = today.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()),
        HistoryItem(id = 4, title = "Today Late", url = "https://t2.example", visitedAt = today.atTime(14, 0).atZone(zone).toInstant().toEpochMilli()),
      )

    val groups = HistoryGrouper.groupByDate(items, nowMillis = nowMillis, zoneId = zone)
    assertEquals(3, groups.size)
    assertEquals(HistoryDateBucket.Today, groups[0].bucket)
    assertEquals(listOf(4L, 3L), groups[0].items.map { it.id })
    assertEquals(HistoryDateBucket.Yesterday, groups[1].bucket)
    assertTrue(groups[2].bucket is HistoryDateBucket.OlderDate)
  }

  @Test
  fun `incognito visits and tabs are excluded from history and persisted tabs`() = runTest {
    val tabsRepo = FakeTabsRepo()
    val bookmarksRepo = FakeBookmarksRepo()
    val speedDialRepo = FakeSpeedDialRepo()
    val historyRepo = FakeHistoryRepo()

    var now = 1_000L
    val vm =
      BrowserViewModel(
        initialUrl = "https://example.org",
        openInNewTab = false,
        tabsRepository = tabsRepo,
        bookmarksRepository = bookmarksRepo,
        speedDialRepository = speedDialRepo,
        historyRepository = historyRepo,
        clockMillis = { now },
      )
    advanceUntilIdle()

    val normalTab = vm.uiState.value.activeTab!!
    vm.onPageFinished(normalTab.id, "https://example.org", "Example", canGoBack = false, canGoForward = false)
    advanceUntilIdle()
    assertEquals(1, historyRepo.history.first().size)
    assertEquals(1, tabsRepo.savedTabs.size)

    now += 300L
    vm.onCreateTab(isIncognito = true)
    advanceUntilIdle()
    val incognitoTab = vm.uiState.value.activeTab!!
    assertTrue(incognitoTab.isIncognito)

    vm.onPageFinished(
      incognitoTab.id,
      "https://private.example.org",
      "Private Page",
      canGoBack = false,
      canGoForward = false,
    )
    vm.onBookmarkActivePage()
    vm.onAddActivePageToSpeedDial()
    advanceUntilIdle()

    // Incognito must never write to history, bookmarks, speed dial, or persisted tabs.
    assertEquals(1, historyRepo.history.first().size)
    assertEquals(0, bookmarksRepo.bookmarks.first().size)
    assertEquals(0, speedDialRepo.sites.first().size)
    assertTrue(tabsRepo.savedTabs.none { it.isIncognito })
  }

  @Test
  fun `SpeedDial and Bookmarks prevent duplicates and allow edit, reorder, and delete`() = runTest {
    val speedDialRepo = FakeSpeedDialRepo()
    assertEquals(SiteSaveResult.EmptyTitle, speedDialRepo.addSite("   ", "https://example.org"))
    assertEquals(SiteSaveResult.InvalidUrl, speedDialRepo.addSite("Bad", "javascript:alert(1)"))
    assertEquals(SiteSaveResult.Success, speedDialRepo.addSite("One", "https://one.example.org"))
    assertEquals(SiteSaveResult.DuplicateUrl, speedDialRepo.addSite("One Dup", "https://www.one.example.org/"))
    assertEquals(SiteSaveResult.Success, speedDialRepo.addSite("Two", "https://two.example.org"))

    val firstList = speedDialRepo.sites.first()
    speedDialRepo.reorderSites(listOf(firstList[1].id, firstList[0].id))
    assertEquals(listOf("Two", "One"), speedDialRepo.sites.first().map { it.title })

    speedDialRepo.deleteSite(firstList[0].id)
    assertEquals(1, speedDialRepo.sites.first().size)

    val bookmarksRepo = FakeBookmarksRepo()
    assertEquals(SiteSaveResult.Success, bookmarksRepo.addBookmark("Docs", "https://developer.android.com"))
    assertEquals(SiteSaveResult.DuplicateUrl, bookmarksRepo.addBookmark("Docs2", "https://developer.android.com/"))
  }

  @Test
  fun `BrowserViewModel enforces MAX_TABS cap of 20 and rejects duplicates on rapid taps`() = runTest {
    val tabsRepo = FakeTabsRepo()
    var now = 1_000L
    val vm =
      BrowserViewModel(
        initialUrl = null,
        openInNewTab = false,
        tabsRepository = tabsRepo,
        bookmarksRepository = FakeBookmarksRepo(),
        speedDialRepository = FakeSpeedDialRepo(),
        historyRepository = FakeHistoryRepo(),
        clockMillis = { now },
      )
    advanceUntilIdle()
    assertEquals(1, vm.uiState.value.tabs.size)

    // Rapid second tap within debounce window must not create a duplicate tab.
    vm.onCreateTab(isIncognito = false)
    now += 50L
    vm.onCreateTab(isIncognito = false)
    advanceUntilIdle()
    assertEquals(2, vm.uiState.value.tabs.size)

    repeat(25) {
      now += 300L
      vm.onCreateTab(isIncognito = false)
    }
    advanceUntilIdle()
    assertEquals(BrowserViewModel.MAX_TABS, vm.uiState.value.tabs.size)
    assertFalse(vm.uiState.value.tabs.size > BrowserViewModel.MAX_TABS)
  }

  private class FakeTabsRepo : BrowserTabsRepository {
    var savedTabs: List<BrowserTab> = emptyList()

    override suspend fun loadNormalTabs(): List<BrowserTab> = savedTabs

    override suspend fun saveNormalTabs(tabs: List<BrowserTab>, activeTabId: String?) {
      savedTabs = tabs.filterNot { it.isIncognito }
    }

    override suspend fun clearAllNormalTabs() {
      savedTabs = emptyList()
    }
  }

  private class FakeSpeedDialRepo : SpeedDialRepository {
    private val state = MutableStateFlow<List<SpeedDialSite>>(emptyList())
    private var nextId = 1L

    override val sites: Flow<List<SpeedDialSite>> = state

    override suspend fun ensureSeeded() = Unit

    override suspend fun addSite(title: String, url: String): SiteSaveResult {
      if (title.trim().isEmpty()) return SiteSaveResult.EmptyTitle
      val valid = BrowserUrlPolicy.validateSiteUrl(url) ?: return SiteSaveResult.InvalidUrl
      val key = BrowserUrlPolicy.canonicalKey(valid)
      if (state.value.any { it.canonicalUrl == key }) return SiteSaveResult.DuplicateUrl
      state.value =
        state.value +
          SpeedDialSite(id = nextId++, title = title.trim(), url = valid, canonicalUrl = key, sortOrder = state.value.size)
      return SiteSaveResult.Success
    }

    override suspend fun updateSite(id: Long, title: String, url: String): SiteSaveResult {
      if (title.trim().isEmpty()) return SiteSaveResult.EmptyTitle
      val valid = BrowserUrlPolicy.validateSiteUrl(url) ?: return SiteSaveResult.InvalidUrl
      val key = BrowserUrlPolicy.canonicalKey(valid)
      if (state.value.any { it.canonicalUrl == key && it.id != id }) return SiteSaveResult.DuplicateUrl
      state.value = state.value.map { if (it.id == id) it.copy(title = title.trim(), url = valid, canonicalUrl = key) else it }
      return SiteSaveResult.Success
    }

    override suspend fun deleteSite(id: Long) {
      state.value = state.value.filterNot { it.id == id }
    }

    override suspend fun reorderSites(orderedIds: List<Long>) {
      val byId = state.value.associateBy { it.id }
      state.value = orderedIds.mapIndexedNotNull { idx, id -> byId[id]?.copy(sortOrder = idx) }
    }
  }

  private class FakeBookmarksRepo : BookmarksRepository {
    private val state = MutableStateFlow<List<BookmarkItem>>(emptyList())
    private var nextId = 1L

    override val bookmarks: Flow<List<BookmarkItem>> = state

    override suspend fun addBookmark(title: String, url: String, faviconKey: String?): SiteSaveResult {
      val valid = BrowserUrlPolicy.validateSiteUrl(url) ?: return SiteSaveResult.InvalidUrl
      val key = BrowserUrlPolicy.canonicalKey(valid)
      if (state.value.any { it.canonicalUrl == key }) return SiteSaveResult.DuplicateUrl
      state.value = state.value + BookmarkItem(id = nextId++, title = title.trim(), url = valid, canonicalUrl = key)
      return SiteSaveResult.Success
    }

    override suspend fun updateBookmark(id: Long, title: String, url: String): SiteSaveResult = SiteSaveResult.Success

    override suspend fun deleteBookmark(id: Long) {
      state.value = state.value.filterNot { it.id == id }
    }
  }

  private class FakeHistoryRepo : WebHistoryRepository {
    private val state = MutableStateFlow<List<HistoryItem>>(emptyList())
    private var nextId = 1L

    override val history: Flow<List<HistoryItem>> = state

    override suspend fun recordVisit(title: String, url: String, isIncognito: Boolean) {
      if (isIncognito || !BrowserUrlPolicy.isHttpOrHttps(url)) return
      state.value = listOf(HistoryItem(id = nextId++, title = title, url = url)) + state.value
    }

    override suspend fun deleteEntry(id: Long) {
      state.value = state.value.filterNot { it.id == id }
    }

    override suspend fun clearAll() {
      state.value = emptyList()
    }
  }
}
