package com.bipsave.app.domain.repository

import com.bipsave.app.domain.model.AppLanguage
import com.bipsave.app.domain.model.AppPreferences
import com.bipsave.app.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow

/**
 * Abstraction for reading and persisting BipSave local preferences.
 */
interface PreferencesRepository {
  val preferences: Flow<AppPreferences>

  suspend fun setThemeMode(mode: ThemeMode)

  suspend fun setLanguage(language: AppLanguage)

  suspend fun completeOnboarding(language: AppLanguage)

  suspend fun setLocalProfileSignedIn(signedIn: Boolean)

  suspend fun setMaxConcurrentDownloads(limit: Int)

  suspend fun setAllowMobileDataDownloads(allowed: Boolean)

  suspend fun setDownloadProgressNotificationsEnabled(enabled: Boolean)

  suspend fun setDownloadCompletedNotificationsEnabled(enabled: Boolean)

  suspend fun setLockScreenAudioEnabled(enabled: Boolean)

  suspend fun setPipEnabled(enabled: Boolean)

  suspend fun setCustomDownloadTree(uri: String?, label: String?)

  suspend fun recordCleanerRun(cleanedAtMillis: Long, freedBytes: Long)

  suspend fun setStatusSafTree(uri: String?, label: String?)
}
