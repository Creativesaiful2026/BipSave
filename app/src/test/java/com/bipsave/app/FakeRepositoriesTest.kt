package com.bipsave.app

import com.bipsave.app.data.repository.FakeHomeRepository
import com.bipsave.app.data.repository.FakeSearchRepository
import com.bipsave.app.data.repository.LocalSampleManifestRepository
import com.bipsave.app.domain.model.PasteLinkOutcome
import com.bipsave.app.domain.repository.SearchHistoryRepository
import com.bipsave.app.domain.util.RecentSearchPolicy
import com.bipsave.app.ui.home.DownloadHomeViewModel
import com.bipsave.app.ui.home.HomeFeedState
import com.bipsave.app.ui.search.SearchResultsState
import com.bipsave.app.ui.search.SearchViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Unit tests for FakeHomeRepository, FakeSearchRepository pagination, DownloadHomeViewModel,
 * and SearchViewModel error/empty/retry state machines.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FakeRepositoriesTest {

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
  fun `home repository supports content, empty, and error then retry`() = runTest {
    val homeVmError =
      DownloadHomeViewModel(
        homeRepository = FakeHomeRepository(loadDelayMillis = 0L, forceErrorOnce = true),
        searchHistoryRepository = InMemorySearchHistoryRepository(),
        sampleManifestRepository = LocalSampleManifestRepository(),
      )
    advanceUntilIdle()
    assertEquals(HomeFeedState.Error, homeVmError.uiState.value.feedState)

    homeVmError.onRetryFeed()
    advanceUntilIdle()
    assertTrue(homeVmError.uiState.value.feedState is HomeFeedState.Content)

    val homeVmEmpty =
      DownloadHomeViewModel(
        homeRepository = FakeHomeRepository(loadDelayMillis = 0L, returnEmpty = true),
        searchHistoryRepository = InMemorySearchHistoryRepository(),
        sampleManifestRepository = LocalSampleManifestRepository(),
      )
    advanceUntilIdle()
    assertEquals(HomeFeedState.Empty, homeVmEmpty.uiState.value.feedState)
  }

  @Test
  fun `search repository paginates, handles no results, and recovers after retry`() = runTest {
    val history = InMemorySearchHistoryRepository()
    val vm =
      SearchViewModel(
        initialQuery = "nature",
        searchRepository = FakeSearchRepository(loadDelayMillis = 0L),
        searchHistoryRepository = history,
      )
    advanceUntilIdle()

    val firstPage = vm.uiState.value.resultsState as SearchResultsState.Content
    assertEquals(6, firstPage.items.size)
    assertTrue(firstPage.hasMore)

    vm.onLoadMore()
    advanceUntilIdle()
    val secondPage = vm.uiState.value.resultsState as SearchResultsState.Content
    assertTrue(secondPage.items.size > firstPage.items.size)

    vm.onInputChanged("zzznomatch999")
    vm.onSubmitSearch()
    advanceUntilIdle()
    assertTrue(vm.uiState.value.resultsState is SearchResultsState.Empty)

    val failingVm =
      SearchViewModel(
        initialQuery = "nature",
        searchRepository = FakeSearchRepository(loadDelayMillis = 0L, failOnce = true),
        searchHistoryRepository = history,
      )
    advanceUntilIdle()
    assertTrue(failingVm.uiState.value.resultsState is SearchResultsState.Error)

    failingVm.onRetry()
    advanceUntilIdle()
    assertTrue(failingVm.uiState.value.resultsState is SearchResultsState.Content)
  }

  @Test
  fun `paste link distinguishes matched sample and unsupported link, and clear cancel keeps history`() =
    runTest {
      val history = InMemorySearchHistoryRepository()
      val vm =
        DownloadHomeViewModel(
          homeRepository = FakeHomeRepository(loadDelayMillis = 0L),
          searchHistoryRepository = history,
          sampleManifestRepository = LocalSampleManifestRepository(),
        )
      advanceUntilIdle()

      assertNull(vm.submitSearch("   "))
      assertEquals("acoustic", vm.submitSearch("  acoustic  "))
      advanceUntilIdle()
      assertEquals(listOf("acoustic"), history.snapshot())

      vm.onRequestClearAllHistory()
      assertTrue(vm.uiState.value.showClearHistoryDialog)
      vm.onDismissClearHistoryDialog()
      assertEquals(listOf("acoustic"), history.snapshot())

      vm.onConfirmClearAllHistory()
      advanceUntilIdle()
      assertEquals(emptyList<String>(), history.snapshot())

      vm.onClipboardTextPasted("https://sample.bipsave.local/media/coastal-walk")
      assertTrue(vm.uiState.value.pasteLinkOutcome is PasteLinkOutcome.MatchedSample)

      vm.onClipboardTextPasted("https://example.net/unsupported/video")
      assertTrue(vm.uiState.value.pasteLinkOutcome is PasteLinkOutcome.UnsupportedLink)
    }

  private class InMemorySearchHistoryRepository : SearchHistoryRepository {
    private val state = MutableStateFlow<List<String>>(emptyList())
    override val recentSearches: Flow<List<String>> = state.asStateFlow()

    override suspend fun addSearch(query: String) {
      state.value = RecentSearchPolicy.addQuery(state.value, query)
    }

    override suspend fun removeSearch(query: String) {
      state.value = RecentSearchPolicy.removeQuery(state.value, query)
    }

    override suspend fun clearAll() {
      state.value = emptyList()
    }

    fun snapshot(): List<String> = state.value
  }
}
