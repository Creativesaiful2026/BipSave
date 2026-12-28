package com.bipsave.app.data.repository

import com.bipsave.app.data.local.BipSavePreferencesDataSource
import com.bipsave.app.domain.model.AppLanguage
import com.bipsave.app.domain.model.AppPreferences
import com.bipsave.app.domain.model.ThemeMode
import com.bipsave.app.domain.repository.PreferencesRepository
import kotlinx.coroutines.flow.Flow

/**
 * Default DataStore-backed implementation of [PreferencesRepository].
 */
class PreferencesRepositoryImpl(
  private val dataSource: BipSavePreferencesDataSource,
) : PreferencesRepository {

  override val preferences: Flow<AppPreferences> = dataSource.preferencesFlow

  override suspend fun setThemeMode(mode: ThemeMode) {
    dataSource.setThemeMode(mode)
  }

  override suspend fun setLanguage(language: AppLanguage) {
    dataSource.setLanguage(language)
  }

  override suspend fun completeOnboarding(language: AppLanguage) {
    dataSource.completeOnboarding(language)
  }

  override suspend fun setLocalProfileSignedIn(signedIn: Boolean) {
    dataSource.setLocalProfileSignedIn(signedIn)
  }

  override suspend fun setMaxConcurrentDownloads(limit: Int) {
    dataSource.setMaxConcurrentDownloads(limit)
  }

  override suspend fun setAllowMobileDataDownloads(allowed: Boolean) {
    dataSource.setAllowMobileDataDownloads(allowed)
  }

  override suspend fun setDownloadProgressNotificationsEnabled(enabled: Boolean) {
    dataSource.setDownloadProgressNotificationsEnabled(enabled)
  }

  override suspend fun setDownloadCompletedNotificationsEnabled(enabled: Boolean) {
    dataSource.setDownloadCompletedNotificationsEnabled(enabled)
  }

  override suspend fun setLockScreenAudioEnabled(enabled: Boolean) {
    dataSource.setLockScreenAudioEnabled(enabled)
  }

  override suspend fun setPipEnabled(enabled: Boolean) {
    dataSource.setPipEnabled(enabled)
  }

  override suspend fun setCustomDownloadTree(uri: String?, label: String?) {
    dataSource.setCustomDownloadTree(uri, label)
  }

  override suspend fun recordCleanerRun(cleanedAtMillis: Long, freedBytes: Long) {
    dataSource.recordCleanerRun(cleanedAtMillis, freedBytes)
  }

  override suspend fun setStatusSafTree(uri: String?, label: String?) {
    dataSource.setStatusSafTree(uri, label)
  }
}
