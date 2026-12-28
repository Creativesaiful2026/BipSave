package com.bipsave.app.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bipsave.app.data.download.DownloadPathStatus
import com.bipsave.app.data.download.DownloadStorage
import com.bipsave.app.domain.model.AppLanguage
import com.bipsave.app.domain.model.AppPreferences
import com.bipsave.app.domain.model.ThemeMode
import com.bipsave.app.domain.repository.PreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel for S-09 / S-18 core Settings backed by DataStore + [DownloadStorage].
 */
class SettingsViewModel(
  private val preferencesRepository: PreferencesRepository,
  private val downloadStorage: DownloadStorage,
) : ViewModel() {

  val preferences: StateFlow<AppPreferences> =
    preferencesRepository.preferences.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000L),
      initialValue = AppPreferences(),
    )

  val pathStatus: StateFlow<DownloadPathStatus> =
    preferencesRepository.preferences
      .map { prefs ->
        downloadStorage.inspectDownloadPath(
          customTreeUriString = prefs.customDownloadTreeUri,
          cachedLabel = prefs.customDownloadTreeLabel,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DownloadPathStatus.AppDefault(downloadStorage.defaultDirectory()),
      )

  private val _showLicensesDialog = MutableStateFlow(false)
  val showLicensesDialog: StateFlow<Boolean> = _showLicensesDialog.asStateFlow()

  private val _showAboutDialog = MutableStateFlow(false)
  val showAboutDialog: StateFlow<Boolean> = _showAboutDialog.asStateFlow()

  private val _pathErrorFeedback = MutableStateFlow(false)
  val pathErrorFeedback: StateFlow<Boolean> = _pathErrorFeedback.asStateFlow()

  fun onCustomFolderPicked(treeUri: Uri?) {
    if (treeUri == null) return
    val persisted = downloadStorage.takePersistableTreePermission(treeUri)
    if (!persisted || !downloadStorage.isSafTreeWritable(treeUri)) {
      _pathErrorFeedback.value = true
      return
    }
    _pathErrorFeedback.value = false
    val previousUri = preferences.value.customDownloadTreeUri
    if (previousUri != null && previousUri != treeUri.toString()) {
      downloadStorage.releasePersistableTreePermission(previousUri)
    }
    val label = downloadStorage.resolveSafTreeLabel(treeUri) ?: treeUri.lastPathSegment ?: "Selected folder"
    viewModelScope.launch {
      preferencesRepository.setCustomDownloadTree(treeUri.toString(), label)
    }
  }

  fun onResetDownloadFolderToDefault() {
    val previousUri = preferences.value.customDownloadTreeUri
    downloadStorage.releasePersistableTreePermission(previousUri)
    _pathErrorFeedback.value = false
    viewModelScope.launch {
      preferencesRepository.setCustomDownloadTree(null, null)
    }
  }

  fun onDismissPathErrorFeedback() {
    _pathErrorFeedback.value = false
  }

  fun onSetMaxConcurrent(limit: Int) {
    viewModelScope.launch { preferencesRepository.setMaxConcurrentDownloads(limit) }
  }

  fun onSetAllowMobileData(allowed: Boolean) {
    viewModelScope.launch { preferencesRepository.setAllowMobileDataDownloads(allowed) }
  }

  fun onSetDownloadProgressNotifications(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setDownloadProgressNotificationsEnabled(enabled) }
  }

  fun onSetDownloadCompletedNotifications(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setDownloadCompletedNotificationsEnabled(enabled) }
  }

  fun onSetPipEnabled(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setPipEnabled(enabled) }
  }

  fun onSetLockScreenAudioEnabled(enabled: Boolean) {
    viewModelScope.launch { preferencesRepository.setLockScreenAudioEnabled(enabled) }
  }

  fun onSetThemeMode(mode: ThemeMode) {
    viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
  }

  fun onSetLanguage(language: AppLanguage) {
    viewModelScope.launch { preferencesRepository.setLanguage(language) }
  }

  fun onShowLicenses(show: Boolean) {
    _showLicensesDialog.value = show
  }

  fun onShowAbout(show: Boolean) {
    _showAboutDialog.value = show
  }

  companion object {
    fun factory(
      preferencesRepository: PreferencesRepository,
      downloadStorage: DownloadStorage,
    ): ViewModelProvider.Factory =
      object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
          SettingsViewModel(
            preferencesRepository = preferencesRepository,
            downloadStorage = downloadStorage,
          ) as T
      }
  }
}
