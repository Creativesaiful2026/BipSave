package com.bipsave.app.domain.model

import java.util.Locale

/**
 * Supported app appearance modes. Persisted via DataStore.
 */
enum class ThemeMode(val storageKey: String) {
  SYSTEM("system"),
  LIGHT("light"),
  DARK("dark");

  companion object {
    fun fromStorageKey(value: String?): ThemeMode =
      entries.firstOrNull { it.storageKey == value } ?: SYSTEM
  }
}

/**
 * Supported UI locales in BipSave. English is default; Bengali (bn) is bundled.
 */
enum class AppLanguage(val tag: String) {
  ENGLISH("en"),
  BENGALI("bn");

  companion object {
    fun fromTag(value: String?): AppLanguage =
      entries.firstOrNull { it.tag.equals(value, ignoreCase = true) } ?: ENGLISH

    fun fromSystemLocale(locale: Locale = Locale.getDefault()): AppLanguage =
      if (locale.language.equals("bn", ignoreCase = true)) BENGALI else ENGLISH
  }
}

/**
 * Core user preferences stored locally in DataStore.
 * Local profile defaults to signed-in so the app opens directly without a login wall.
 */
data class AppPreferences(
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val language: AppLanguage = AppLanguage.ENGLISH,
  val hasCompletedOnboarding: Boolean = false,
  val isLocalProfileSignedIn: Boolean = true,
  /** Simultaneous active download cap (default 2, valid range 1..3 per Phase 5 spec). */
  val maxConcurrentDownloads: Int = DEFAULT_MAX_CONCURRENT_DOWNLOADS,
  /** Matches FUNCTIONAL_SPEC.md F16.3 `setting_enable_download_via_mobile_data` default true. */
  val allowMobileDataDownloads: Boolean = true,
  /** Controls `bipsave_download_progress` channel posts (F16.4). */
  val downloadProgressNotificationsEnabled: Boolean = true,
  /** Controls `bipsave_download_completed` channel posts (F16.4). */
  val downloadCompletedNotificationsEnabled: Boolean = true,
  /** Controls background playback & lock-screen audio continuation (F16.4). Default true. */
  val lockScreenAudioEnabled: Boolean = true,
  /** Controls auto-entering Picture-in-Picture when leaving video player. Default false per F16.4. */
  val pipEnabled: Boolean = false,
  /** Persisted SAF ACTION_OPEN_DOCUMENT_TREE URI string; null uses app-specific downloads dir. */
  val customDownloadTreeUri: String? = null,
  /** Human-readable display label cached for the persisted SAF folder URI. */
  val customDownloadTreeLabel: String? = null,
  /** Timestamp (epoch ms) of the last completed Cleaner deletion; 0 when never cleaned. */
  val lastCleanedAtMillis: Long = 0L,
  /** Measured bytes freed during the last Cleaner deletion. */
  val lastCleanedFreedBytes: Long = 0L,
  /** Persisted SAF ACTION_OPEN_DOCUMENT_TREE URI selected for Status Saver; null if unset. */
  val statusSafTreeUri: String? = null,
  /** Human-readable display label cached for the Status Saver SAF folder URI. */
  val statusSafTreeLabel: String? = null,
) {
  companion object {
    const val MIN_CONCURRENT_DOWNLOADS = 1
    const val DEFAULT_MAX_CONCURRENT_DOWNLOADS = 2
    const val MAX_CONCURRENT_DOWNLOADS = 3
  }
}
