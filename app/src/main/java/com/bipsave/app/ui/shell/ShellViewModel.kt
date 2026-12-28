package com.bipsave.app.ui.shell

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.bipsave.app.domain.model.AppLanguage
import com.bipsave.app.domain.model.AppPreferences
import com.bipsave.app.domain.repository.PreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * UI wrapper indicating whether DataStore preferences have finished initial load so returning
 * users never see an onboarding flash on cold start.
 */
data class ShellPreferencesState(
  val isLoaded: Boolean = false,
  val preferences: AppPreferences = AppPreferences(),
)

/**
 * Holds app-shell state across configuration changes and exposes persisted local preferences.
 */
class ShellViewModel(
  private val savedStateHandle: SavedStateHandle,
  private val preferencesRepository: PreferencesRepository,
) : ViewModel() {

  private val _previewLanguage = MutableStateFlow<AppLanguage?>(null)
  val previewLanguage: StateFlow<AppLanguage?> = _previewLanguage.asStateFlow()

  val preferencesState: StateFlow<ShellPreferencesState> =
    preferencesRepository.preferences
      .map { prefs -> ShellPreferencesState(isLoaded = true, preferences = prefs) }
      .onEach { state ->
        if (state.preferences.hasCompletedOnboarding) {
          _previewLanguage.value = null
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ShellPreferencesState(isLoaded = false),
      )

  val selectedGraphRoute: StateFlow<String> =
    savedStateHandle.getStateFlow(
      key = KEY_SELECTED_GRAPH_ROUTE,
      initialValue = BipSaveDestination.DOWNLOAD.graphRoute,
    )

  fun onTabSelected(destination: BipSaveDestination) {
    savedStateHandle[KEY_SELECTED_GRAPH_ROUTE] = destination.graphRoute
  }

  fun onPreviewOnboardingLanguage(language: AppLanguage) {
    _previewLanguage.value = language
  }

  fun onCompleteOnboarding(language: AppLanguage) {
    _previewLanguage.value = null
    viewModelScope.launch { preferencesRepository.completeOnboarding(language) }
  }

  fun onDismissOnboardingWithDefault() {
    val fallback = preferencesState.value.preferences.language
    _previewLanguage.value = null
    viewModelScope.launch { preferencesRepository.completeOnboarding(fallback) }
  }

  companion object {
    private const val KEY_SELECTED_GRAPH_ROUTE = "selected_graph_route"

    fun factory(preferencesRepository: PreferencesRepository): ViewModelProvider.Factory =
      viewModelFactory {
        initializer {
          ShellViewModel(
            savedStateHandle = createSavedStateHandle(),
            preferencesRepository = preferencesRepository,
          )
        }
      }
  }
}
