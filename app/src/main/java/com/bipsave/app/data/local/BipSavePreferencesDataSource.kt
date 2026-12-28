package com.bipsave.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.bipsave.app.core.AppPolicy
import com.bipsave.app.domain.model.AppLanguage
import com.bipsave.app.domain.model.AppPreferences
import com.bipsave.app.domain.model.ThemeMode
import com.bipsave.app.domain.util.RecentSearchPolicy
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray

private val Context.bipSaveDataStore: DataStore<Preferences> by
  preferencesDataStore(name = BipSavePreferencesDataSource.DATASTORE_NAME)

/**
 * Local DataStore wrapper storing theme, language, onboarding completion, persistent local-profile
 * state, and ordered recent searches (max 10, JSON array for exact order and special characters).
 */
class BipSavePreferencesDataSource(private val context: Context) {

  private object Keys {
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val LANGUAGE_TAG = stringPreferencesKey("language_tag")
    val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    val LOCAL_PROFILE_SIGNED_IN = booleanPreferencesKey("local_profile_signed_in")
    val RECENT_SEARCHES_JSON = stringPreferencesKey("recent_searches_json")
    val SPEED_DIAL_SEEDED = booleanPreferencesKey("speed_dial_seeded")
    val MAX_CONCURRENT_DOWNLOADS = intPreferencesKey("max_concurrent_downloads")
    val ALLOW_MOBILE_DATA_DOWNLOADS = booleanPreferencesKey("allow_mobile_data_downloads")
    val DOWNLOAD_PROGRESS_NOTIFICATIONS =
      booleanPreferencesKey("download_progress_notifications_enabled")
    val DOWNLOAD_COMPLETED_NOTIFICATIONS =
      booleanPreferencesKey("download_completed_notifications_enabled")
    val LOCK_SCREEN_AUDIO_ENABLED = booleanPreferencesKey("lock_screen_audio_enabled")
    val PIP_ENABLED = booleanPreferencesKey("pip_enabled")
    val CUSTOM_DOWNLOAD_TREE_URI = stringPreferencesKey("custom_download_tree_uri")
    val CUSTOM_DOWNLOAD_TREE_LABEL = stringPreferencesKey("custom_download_tree_label")
    val LAST_CLEANED_AT_MILLIS = longPreferencesKey("last_cleaned_at_millis")
    val LAST_CLEANED_FREED_BYTES = longPreferencesKey("last_cleaned_freed_bytes")
    val STATUS_SAF_TREE_URI = stringPreferencesKey("status_saf_tree_uri")
    val STATUS_SAF_TREE_LABEL = stringPreferencesKey("status_saf_tree_label")
  }

  val preferencesFlow: Flow<AppPreferences> =
    context.bipSaveDataStore.data
      .catch { error ->
        if (error is IOException) {
          emit(emptyPreferences())
        } else {
          throw error
        }
      }
      .map { prefs ->
        val savedLanguageTag = prefs[Keys.LANGUAGE_TAG]
        val resolvedLanguage =
          if (savedLanguageTag.isNullOrBlank()) {
            AppLanguage.fromSystemLocale()
          } else {
            AppLanguage.fromTag(savedLanguageTag)
          }

        val rawMaxConcurrent =
          prefs[Keys.MAX_CONCURRENT_DOWNLOADS] ?: AppPreferences.DEFAULT_MAX_CONCURRENT_DOWNLOADS
        AppPreferences(
          themeMode = ThemeMode.fromStorageKey(prefs[Keys.THEME_MODE]),
          language = resolvedLanguage,
          hasCompletedOnboarding = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
          isLocalProfileSignedIn =
            prefs[Keys.LOCAL_PROFILE_SIGNED_IN] ?: AppPolicy.DEFAULT_LOCAL_PROFILE_SIGNED_IN,
          maxConcurrentDownloads =
            rawMaxConcurrent.coerceIn(
              AppPreferences.MIN_CONCURRENT_DOWNLOADS,
              AppPreferences.MAX_CONCURRENT_DOWNLOADS,
            ),
          allowMobileDataDownloads = prefs[Keys.ALLOW_MOBILE_DATA_DOWNLOADS] ?: true,
          downloadProgressNotificationsEnabled =
            prefs[Keys.DOWNLOAD_PROGRESS_NOTIFICATIONS] ?: true,
          downloadCompletedNotificationsEnabled =
            prefs[Keys.DOWNLOAD_COMPLETED_NOTIFICATIONS] ?: true,
          lockScreenAudioEnabled = prefs[Keys.LOCK_SCREEN_AUDIO_ENABLED] ?: true,
          pipEnabled = prefs[Keys.PIP_ENABLED] ?: false,
          customDownloadTreeUri = prefs[Keys.CUSTOM_DOWNLOAD_TREE_URI]?.takeIf { it.isNotBlank() },
          customDownloadTreeLabel = prefs[Keys.CUSTOM_DOWNLOAD_TREE_LABEL]?.takeIf { it.isNotBlank() },
          lastCleanedAtMillis = (prefs[Keys.LAST_CLEANED_AT_MILLIS] ?: 0L).coerceAtLeast(0L),
          lastCleanedFreedBytes = (prefs[Keys.LAST_CLEANED_FREED_BYTES] ?: 0L).coerceAtLeast(0L),
          statusSafTreeUri = prefs[Keys.STATUS_SAF_TREE_URI]?.takeIf { it.isNotBlank() },
          statusSafTreeLabel = prefs[Keys.STATUS_SAF_TREE_LABEL]?.takeIf { it.isNotBlank() },
        )
      }

  val recentSearchesFlow: Flow<List<String>> =
    context.bipSaveDataStore.data
      .catch { error ->
        if (error is IOException) {
          emit(emptyPreferences())
        } else {
          throw error
        }
      }
      .map { prefs -> decodeSearchList(prefs[Keys.RECENT_SEARCHES_JSON]) }

  suspend fun setThemeMode(mode: ThemeMode) {
    context.bipSaveDataStore.edit { prefs -> prefs[Keys.THEME_MODE] = mode.storageKey }
  }

  suspend fun setLanguage(language: AppLanguage) {
    context.bipSaveDataStore.edit { prefs -> prefs[Keys.LANGUAGE_TAG] = language.tag }
  }

  suspend fun completeOnboarding(language: AppLanguage) {
    context.bipSaveDataStore.edit { prefs ->
      prefs[Keys.LANGUAGE_TAG] = language.tag
      prefs[Keys.ONBOARDING_COMPLETED] = true
    }
  }

  suspend fun setLocalProfileSignedIn(signedIn: Boolean) {
    context.bipSaveDataStore.edit { prefs -> prefs[Keys.LOCAL_PROFILE_SIGNED_IN] = signedIn }
  }

  suspend fun setMaxConcurrentDownloads(limit: Int) {
    val clamped =
      limit.coerceIn(
        AppPreferences.MIN_CONCURRENT_DOWNLOADS,
        AppPreferences.MAX_CONCURRENT_DOWNLOADS,
      )
    context.bipSaveDataStore.edit { prefs -> prefs[Keys.MAX_CONCURRENT_DOWNLOADS] = clamped }
  }

  suspend fun setAllowMobileDataDownloads(allowed: Boolean) {
    context.bipSaveDataStore.edit { prefs -> prefs[Keys.ALLOW_MOBILE_DATA_DOWNLOADS] = allowed }
  }

  suspend fun setDownloadProgressNotificationsEnabled(enabled: Boolean) {
    context.bipSaveDataStore.edit { prefs -> prefs[Keys.DOWNLOAD_PROGRESS_NOTIFICATIONS] = enabled }
  }

  suspend fun setDownloadCompletedNotificationsEnabled(enabled: Boolean) {
    context.bipSaveDataStore.edit { prefs -> prefs[Keys.DOWNLOAD_COMPLETED_NOTIFICATIONS] = enabled }
  }

  suspend fun setLockScreenAudioEnabled(enabled: Boolean) {
    context.bipSaveDataStore.edit { prefs -> prefs[Keys.LOCK_SCREEN_AUDIO_ENABLED] = enabled }
  }

  suspend fun setPipEnabled(enabled: Boolean) {
    context.bipSaveDataStore.edit { prefs -> prefs[Keys.PIP_ENABLED] = enabled }
  }

  suspend fun setCustomDownloadTree(uri: String?, label: String?) {
    context.bipSaveDataStore.edit { prefs ->
      if (uri.isNullOrBlank()) {
        prefs.remove(Keys.CUSTOM_DOWNLOAD_TREE_URI)
        prefs.remove(Keys.CUSTOM_DOWNLOAD_TREE_LABEL)
      } else {
        prefs[Keys.CUSTOM_DOWNLOAD_TREE_URI] = uri.trim()
        if (label.isNullOrBlank()) {
          prefs.remove(Keys.CUSTOM_DOWNLOAD_TREE_LABEL)
        } else {
          prefs[Keys.CUSTOM_DOWNLOAD_TREE_LABEL] = label.trim()
        }
      }
    }
  }

  suspend fun recordCleanerRun(cleanedAtMillis: Long, freedBytes: Long) {
    context.bipSaveDataStore.edit { prefs ->
      prefs[Keys.LAST_CLEANED_AT_MILLIS] = cleanedAtMillis.coerceAtLeast(0L)
      prefs[Keys.LAST_CLEANED_FREED_BYTES] = freedBytes.coerceAtLeast(0L)
    }
  }

  suspend fun setStatusSafTree(uri: String?, label: String?) {
    context.bipSaveDataStore.edit { prefs ->
      if (uri.isNullOrBlank()) {
        prefs.remove(Keys.STATUS_SAF_TREE_URI)
        prefs.remove(Keys.STATUS_SAF_TREE_LABEL)
      } else {
        prefs[Keys.STATUS_SAF_TREE_URI] = uri.trim()
        if (label.isNullOrBlank()) {
          prefs.remove(Keys.STATUS_SAF_TREE_LABEL)
        } else {
          prefs[Keys.STATUS_SAF_TREE_LABEL] = label.trim()
        }
      }
    }
  }

  suspend fun addRecentSearch(rawQuery: String) {
    if (RecentSearchPolicy.normalizeQuery(rawQuery) == null) return
    context.bipSaveDataStore.edit { prefs ->
      val current = decodeSearchList(prefs[Keys.RECENT_SEARCHES_JSON])
      val updated = RecentSearchPolicy.addQuery(current, rawQuery)
      prefs[Keys.RECENT_SEARCHES_JSON] = encodeSearchList(updated)
    }
  }

  suspend fun removeRecentSearch(query: String) {
    context.bipSaveDataStore.edit { prefs ->
      val current = decodeSearchList(prefs[Keys.RECENT_SEARCHES_JSON])
      val updated = RecentSearchPolicy.removeQuery(current, query)
      prefs[Keys.RECENT_SEARCHES_JSON] = encodeSearchList(updated)
    }
  }

  suspend fun clearRecentSearches() {
    context.bipSaveDataStore.edit { prefs -> prefs[Keys.RECENT_SEARCHES_JSON] = "[]" }
  }

  suspend fun isSpeedDialSeeded(): Boolean =
    context.bipSaveDataStore.data
      .catch { error ->
        if (error is IOException) {
          emit(emptyPreferences())
        } else {
          throw error
        }
      }
      .first()[Keys.SPEED_DIAL_SEEDED] ?: false

  suspend fun markSpeedDialSeeded() {
    context.bipSaveDataStore.edit { prefs -> prefs[Keys.SPEED_DIAL_SEEDED] = true }
  }

  private fun decodeSearchList(json: String?): List<String> {
    if (json.isNullOrBlank()) return emptyList()
    return runCatching {
      val array = JSONArray(json)
      buildList {
        for (i in 0 until array.length()) {
          val value = array.optString(i).trim()
          if (value.isNotEmpty()) add(value)
        }
      }.take(RecentSearchPolicy.MAX_RECENT_SEARCHES)
    }.getOrDefault(emptyList())
  }

  private fun encodeSearchList(items: List<String>): String {
    val array = JSONArray()
    items.take(RecentSearchPolicy.MAX_RECENT_SEARCHES).forEach { array.put(it) }
    return array.toString()
  }

  companion object {
    const val DATASTORE_NAME = "bipsave_preferences"
  }
}
