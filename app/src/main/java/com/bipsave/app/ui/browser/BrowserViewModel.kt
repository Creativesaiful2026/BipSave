package com.bipsave.app.ui.browser

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.bipsave.app.browser.BrowserWebCallbacks
import com.bipsave.app.domain.model.AddressInputResult
import com.bipsave.app.domain.model.BrowserTab
import com.bipsave.app.domain.model.SiteSaveResult
import com.bipsave.app.domain.repository.BookmarksRepository
import com.bipsave.app.domain.repository.BrowserTabsRepository
import com.bipsave.app.domain.repository.SpeedDialRepository
import com.bipsave.app.domain.repository.WebHistoryRepository
import com.bipsave.app.domain.util.BrowserUrlPolicy
import java.util.UUID
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface BrowserEffect {
  data class LoadUrlInTab(val tabId: String, val url: String) : BrowserEffect

  data class DestroyTabWebView(val tabId: String) : BrowserEffect

  data object DestroyAllIncognitoWebViews : BrowserEffect

  data class DestroyAllNormalWebViews(val tabIds: List<String>) : BrowserEffect

  data class ShowTabLimitReached(val maxTabs: Int) : BrowserEffect

  data class ShowBlockedScheme(val scheme: String) : BrowserEffect

  data object ShowInvalidAddress : BrowserEffect

  data object ShowBookmarkSaved : BrowserEffect

  data object ShowBookmarkDuplicate : BrowserEffect

  data object ShowSpeedDialSaved : BrowserEffect

  data object ShowSpeedDialDuplicate : BrowserEffect

  data object ShowIncognitoClosed : BrowserEffect

  data object ShowIncognitoNoSave : BrowserEffect
}

data class ExternalLinkPrompt(
  val scheme: String,
  val uri: String,
)

data class BrowserUiState(
  val tabs: List<BrowserTab> = emptyList(),
  val activeTabId: String? = null,
  val addressInput: String = "",
  val showTabsSheet: Boolean = false,
  val showCloseNormalDialog: Boolean = false,
  val showCloseIncognitoDialog: Boolean = false,
  val externalLinkPrompt: ExternalLinkPrompt? = null,
  val isInitialized: Boolean = false,
) {
  val activeTab: BrowserTab?
    get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()

  val normalTabs: List<BrowserTab>
    get() = tabs.filterNot { it.isIncognito }

  val incognitoTabs: List<BrowserTab>
    get() = tabs.filter { it.isIncognito }
}

/**
 * ViewModel coordinating Browser tabs (max 20), Incognito isolation, URL validation,
 * normal-tab persistence, and normal-only history/bookmark/speed-dial saving.
 */
class BrowserViewModel(
  private val initialUrl: String?,
  private val openInNewTab: Boolean,
  private val tabsRepository: BrowserTabsRepository,
  private val bookmarksRepository: BookmarksRepository,
  private val speedDialRepository: SpeedDialRepository,
  private val historyRepository: WebHistoryRepository,
  private val clockMillis: () -> Long = { System.currentTimeMillis() },
) : ViewModel(), BrowserWebCallbacks {

  private val _uiState = MutableStateFlow(BrowserUiState())
  val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<BrowserEffect>(extraBufferCapacity = 16)
  val effects: SharedFlow<BrowserEffect> = _effects.asSharedFlow()

  private var initialRequestHandled = false
  private var lastNewTabTimestampMs = 0L

  init {
    initializeTabs()
  }

  private fun initializeTabs() {
    viewModelScope.launch {
      val savedNormalTabs = tabsRepository.loadNormalTabs()
      val initialList =
        if (savedNormalTabs.isNotEmpty()) {
          savedNormalTabs
        } else {
          listOf(newTab(isIncognito = false, position = 0))
        }

      var targetTabs = initialList
      var activeId = initialList.first().id

      val validInitialUrl = initialUrl?.takeIf { !initialRequestHandled }?.let {
        BrowserUrlPolicy.validateSiteUrl(it)
      }
      initialRequestHandled = true

      if (validInitialUrl != null) {
        if (openInNewTab && targetTabs.size < MAX_TABS) {
          val created = newTab(url = validInitialUrl, isIncognito = false, position = targetTabs.size)
          targetTabs = targetTabs + created
          activeId = created.id
        } else {
          val firstId = targetTabs.first().id
          targetTabs =
            targetTabs.map {
              if (it.id == firstId) it.copy(url = validInitialUrl, errorMessage = null, isSslError = false)
              else it
            }
          activeId = firstId
        }
      }

      _uiState.update {
        it.copy(
          tabs = targetTabs,
          activeTabId = activeId,
          addressInput = targetTabs.firstOrNull { tab -> tab.id == activeId }?.url.orEmpty(),
          isInitialized = true,
        )
      }
      persistNormalTabs()
      if (validInitialUrl != null) {
        _effects.emit(BrowserEffect.LoadUrlInTab(activeId, validInitialUrl))
      }
    }
  }

  fun onAddressInputChanged(value: String) {
    _uiState.update { it.copy(addressInput = value) }
  }

  fun onSubmitAddress() {
    val active = _uiState.value.activeTab ?: return
    val raw = _uiState.value.addressInput
    when (val resolved = BrowserUrlPolicy.resolveAddressInput(raw)) {
      AddressInputResult.Empty -> return
      AddressInputResult.InvalidAddress -> {
        emitEffect(BrowserEffect.ShowInvalidAddress)
      }
      is AddressInputResult.BlockedScheme -> {
        updateTab(active.id) {
          it.copy(
            isLoading = false,
            errorMessage = "blocked:${resolved.scheme}",
            isSslError = false,
          )
        }
        emitEffect(BrowserEffect.ShowBlockedScheme(resolved.scheme))
      }
      is AddressInputResult.ExternalSchemePrompt -> {
        _uiState.update {
          it.copy(externalLinkPrompt = ExternalLinkPrompt(resolved.scheme, resolved.uri))
        }
      }
      is AddressInputResult.LoadUrl -> loadUrlInTab(active.id, resolved.url)
      is AddressInputResult.SearchQuery -> loadUrlInTab(active.id, resolved.searchUrl)
    }
  }

  fun loadUrlInActiveTab(rawUrl: String) {
    val active = _uiState.value.activeTab ?: return
    val valid = BrowserUrlPolicy.validateSiteUrl(rawUrl)
    if (valid == null) {
      emitEffect(BrowserEffect.ShowInvalidAddress)
      return
    }
    loadUrlInTab(active.id, valid)
  }

  private fun loadUrlInTab(tabId: String, safeUrl: String) {
    updateTab(tabId) {
      it.copy(
        url = safeUrl,
        isLoading = true,
        progress = 10,
        errorMessage = null,
        isSslError = false,
        isRendererCrashed = false,
      )
    }
    _uiState.update { it.copy(addressInput = safeUrl) }
    persistNormalTabs()
    emitEffect(BrowserEffect.LoadUrlInTab(tabId, safeUrl))
  }

  fun onGoHome() {
    val active = _uiState.value.activeTab ?: return
    updateTab(active.id) {
      it.copy(
        url = "",
        title = "",
        isLoading = false,
        progress = 0,
        errorMessage = null,
        isSslError = false,
      )
    }
    _uiState.update { it.copy(addressInput = "") }
    persistNormalTabs()
  }

  fun onCreateTab(isIncognito: Boolean, initialUrl: String? = null) {
    val now = clockMillis()
    // Guard against duplicate tab creation from rapid double-taps.
    if (now - lastNewTabTimestampMs < 200L) return
    lastNewTabTimestampMs = now

    val current = _uiState.value.tabs
    if (current.size >= MAX_TABS) {
      emitEffect(BrowserEffect.ShowTabLimitReached(MAX_TABS))
      return
    }

    val safeUrl = initialUrl?.let { BrowserUrlPolicy.validateSiteUrl(it) }.orEmpty()
    val created = newTab(url = safeUrl, isIncognito = isIncognito, position = current.size)
    _uiState.update {
      it.copy(
        tabs = current + created,
        activeTabId = created.id,
        addressInput = safeUrl,
        showTabsSheet = false,
      )
    }
    if (!isIncognito) persistNormalTabs()
    if (safeUrl.isNotEmpty()) {
      emitEffect(BrowserEffect.LoadUrlInTab(created.id, safeUrl))
    }
  }

  fun onSelectTab(tabId: String) {
    val target = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
    _uiState.update {
      it.copy(
        activeTabId = target.id,
        addressInput = target.url,
        showTabsSheet = false,
      )
    }
    if (!target.isIncognito) persistNormalTabs()
  }

  fun onCloseTab(tabId: String) {
    val currentTabs = _uiState.value.tabs
    val target = currentTabs.firstOrNull { it.id == tabId } ?: return
    val remaining = currentTabs.filterNot { it.id == tabId }

    emitEffect(BrowserEffect.DestroyTabWebView(tabId))

    val hadIncognitoBefore = currentTabs.any { it.isIncognito }
    val hasIncognitoAfter = remaining.any { it.isIncognito }
    if (hadIncognitoBefore && !hasIncognitoAfter) {
      emitEffect(BrowserEffect.DestroyAllIncognitoWebViews)
      emitEffect(BrowserEffect.ShowIncognitoClosed)
    }

    if (remaining.isEmpty()) {
      val fallback = newTab(isIncognito = false, position = 0)
      _uiState.update {
        it.copy(
          tabs = listOf(fallback),
          activeTabId = fallback.id,
          addressInput = "",
        )
      }
    } else {
      val nextActive =
        if (_uiState.value.activeTabId == tabId) {
          remaining.last()
        } else {
          remaining.firstOrNull { it.id == _uiState.value.activeTabId } ?: remaining.last()
        }
      _uiState.update {
        it.copy(
          tabs = remaining,
          activeTabId = nextActive.id,
          addressInput = nextActive.url,
        )
      }
    }
    persistNormalTabs()
  }

  fun onRequestCloseNormalTabs() {
    _uiState.update { it.copy(showTabsSheet = false, showCloseNormalDialog = true) }
  }

  fun onDismissCloseNormalDialog() {
    _uiState.update { it.copy(showCloseNormalDialog = false) }
  }

  fun onConfirmCloseNormalTabs() {
    val normalIds = _uiState.value.normalTabs.map { it.id }
    val incognitoRemaining = _uiState.value.incognitoTabs
    emitEffect(BrowserEffect.DestroyAllNormalWebViews(normalIds))

    val nextTabs =
      if (incognitoRemaining.isNotEmpty()) incognitoRemaining
      else listOf(newTab(isIncognito = false, position = 0))
    val nextActive = nextTabs.first()
    _uiState.update {
      it.copy(
        tabs = nextTabs,
        activeTabId = nextActive.id,
        addressInput = nextActive.url,
        showCloseNormalDialog = false,
      )
    }
    viewModelScope.launch { tabsRepository.clearAllNormalTabs() }
  }

  fun onRequestCloseIncognitoTabs() {
    _uiState.update { it.copy(showTabsSheet = false, showCloseIncognitoDialog = true) }
  }

  fun onDismissCloseIncognitoDialog() {
    _uiState.update { it.copy(showCloseIncognitoDialog = false) }
  }

  fun onConfirmCloseIncognitoTabs() {
    val normalRemaining = _uiState.value.normalTabs
    emitEffect(BrowserEffect.DestroyAllIncognitoWebViews)

    val nextTabs =
      if (normalRemaining.isNotEmpty()) normalRemaining
      else listOf(newTab(isIncognito = false, position = 0))
    val nextActive = nextTabs.first()
    _uiState.update {
      it.copy(
        tabs = nextTabs,
        activeTabId = nextActive.id,
        addressInput = nextActive.url,
        showCloseIncognitoDialog = false,
      )
    }
    emitEffect(BrowserEffect.ShowIncognitoClosed)
    persistNormalTabs()
  }

  fun onToggleTabsSheet(show: Boolean) {
    _uiState.update { it.copy(showTabsSheet = show) }
  }

  fun onDismissExternalPrompt() {
    _uiState.update { it.copy(externalLinkPrompt = null) }
  }

  fun onBookmarkActivePage() {
    val active = _uiState.value.activeTab ?: return
    if (active.isIncognito) {
      emitEffect(BrowserEffect.ShowIncognitoNoSave)
      return
    }
    if (!BrowserUrlPolicy.isHttpOrHttps(active.url)) {
      emitEffect(BrowserEffect.ShowInvalidAddress)
      return
    }
    viewModelScope.launch {
      when (bookmarksRepository.addBookmark(active.title, active.url, active.faviconKey)) {
        SiteSaveResult.Success -> emitEffect(BrowserEffect.ShowBookmarkSaved)
        SiteSaveResult.DuplicateUrl -> emitEffect(BrowserEffect.ShowBookmarkDuplicate)
        else -> emitEffect(BrowserEffect.ShowInvalidAddress)
      }
    }
  }

  fun onAddActivePageToSpeedDial() {
    val active = _uiState.value.activeTab ?: return
    if (active.isIncognito) {
      emitEffect(BrowserEffect.ShowIncognitoNoSave)
      return
    }
    if (!BrowserUrlPolicy.isHttpOrHttps(active.url)) {
      emitEffect(BrowserEffect.ShowInvalidAddress)
      return
    }
    val title = BrowserUrlPolicy.displayHostOrTitle(active.title, active.url)
    viewModelScope.launch {
      when (speedDialRepository.addSite(title, active.url)) {
        SiteSaveResult.Success -> emitEffect(BrowserEffect.ShowSpeedDialSaved)
        SiteSaveResult.DuplicateUrl -> emitEffect(BrowserEffect.ShowSpeedDialDuplicate)
        else -> emitEffect(BrowserEffect.ShowInvalidAddress)
      }
    }
  }

  fun onRetryActiveTab() {
    val active = _uiState.value.activeTab ?: return
    if (BrowserUrlPolicy.isHttpOrHttps(active.url)) {
      loadUrlInTab(active.id, active.url)
    } else {
      onGoHome()
    }
  }

  // --- BrowserWebCallbacks ---

  override fun onPageStarted(tabId: String, url: String) {
    updateTab(tabId) {
      it.copy(
        url = url,
        isLoading = true,
        progress = 15,
        errorMessage = null,
        isSslError = false,
      )
    }
    if (_uiState.value.activeTabId == tabId) {
      _uiState.update { it.copy(addressInput = url) }
    }
  }

  override fun onPageFinished(
    tabId: String,
    url: String,
    title: String,
    canGoBack: Boolean,
    canGoForward: Boolean,
  ) {
    val targetBefore = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
    val hadError = targetBefore.errorMessage != null || targetBefore.isSslError
    val cleanTitle = title.ifBlank { BrowserUrlPolicy.displayHostOrTitle("", url) }

    updateTab(tabId) {
      it.copy(
        url = url,
        title = cleanTitle,
        isLoading = false,
        progress = 100,
        canGoBack = canGoBack,
        canGoForward = canGoForward,
        lastRecordedUrl = if (!hadError) url else it.lastRecordedUrl,
      )
    }
    if (_uiState.value.activeTabId == tabId) {
      _uiState.update { it.copy(addressInput = url) }
    }
    if (!targetBefore.isIncognito) {
      persistNormalTabs()
      if (!hadError && targetBefore.lastRecordedUrl != url) {
        viewModelScope.launch {
          historyRepository.recordVisit(title = cleanTitle, url = url, isIncognito = false)
        }
      }
    }
  }

  override fun onProgressChanged(
    tabId: String,
    progress: Int,
    canGoBack: Boolean,
    canGoForward: Boolean,
  ) {
    updateTab(tabId) {
      it.copy(
        progress = progress,
        isLoading = progress in 1..99,
        canGoBack = canGoBack,
        canGoForward = canGoForward,
      )
    }
  }

  override fun onTitleReceived(tabId: String, title: String) {
    updateTab(tabId) { it.copy(title = title) }
    val tab = _uiState.value.tabs.firstOrNull { it.id == tabId }
    if (tab != null && !tab.isIncognito) persistNormalTabs()
  }

  override fun onMainFrameError(tabId: String, description: String, isSslError: Boolean) {
    updateTab(tabId) {
      it.copy(
        isLoading = false,
        progress = 0,
        errorMessage = description,
        isSslError = isSslError,
      )
    }
  }

  override fun onBlockedScheme(tabId: String, scheme: String) {
    emitEffect(BrowserEffect.ShowBlockedScheme(scheme))
  }

  override fun onExternalSchemePrompt(tabId: String, scheme: String, uri: String) {
    _uiState.update { it.copy(externalLinkPrompt = ExternalLinkPrompt(scheme, uri)) }
  }

  override fun onRendererCrashed(tabId: String) {
    emitEffect(BrowserEffect.DestroyTabWebView(tabId))
    updateTab(tabId) {
      it.copy(
        isLoading = false,
        progress = 0,
        isRendererCrashed = true,
      )
    }
  }

  private fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
    _uiState.update { state ->
      state.copy(
        tabs = state.tabs.map { tab -> if (tab.id == tabId) transform(tab) else tab },
      )
    }
  }

  private fun persistNormalTabs() {
    val snapshot = _uiState.value
    val normalTabs = snapshot.normalTabs
    val activeId = snapshot.activeTabId
    viewModelScope.launch {
      tabsRepository.saveNormalTabs(normalTabs, activeId)
    }
  }

  private fun emitEffect(effect: BrowserEffect) {
    _effects.tryEmit(effect)
  }

  private fun newTab(
    url: String = "",
    isIncognito: Boolean,
    position: Int,
  ): BrowserTab =
    BrowserTab(
      id = UUID.randomUUID().toString(),
      url = url,
      title = "",
      isIncognito = isIncognito,
      position = position,
    )

  companion object {
    const val MAX_TABS: Int = 20

    fun factory(
      initialUrl: String?,
      openInNewTab: Boolean,
      tabsRepository: BrowserTabsRepository,
      bookmarksRepository: BookmarksRepository,
      speedDialRepository: SpeedDialRepository,
      historyRepository: WebHistoryRepository,
    ): ViewModelProvider.Factory = viewModelFactory {
      initializer {
        BrowserViewModel(
          initialUrl = initialUrl,
          openInNewTab = openInNewTab,
          tabsRepository = tabsRepository,
          bookmarksRepository = bookmarksRepository,
          speedDialRepository = speedDialRepository,
          historyRepository = historyRepository,
        )
      }
    }
  }
}
