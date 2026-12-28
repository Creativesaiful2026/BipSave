package com.bipsave.app.ui.shell

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.ui.graphics.vector.ImageVector
import com.bipsave.app.R
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Exactly three top-level BipSave destinations in locked order: Download, Files, Tools.
 * Each tab owns its own nested navigation graph route so per-tab back stacks persist cleanly.
 */
enum class BipSaveDestination(
  val graphRoute: String,
  val startRoute: String,
  val testTag: String,
  @param:StringRes val labelRes: Int,
  @param:StringRes val contentDescriptionRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
) {
  DOWNLOAD(
    graphRoute = "download_graph",
    startRoute = ROUTE_DOWNLOAD_HOME,
    testTag = "nav_tab_download",
    labelRes = R.string.tab_download_label,
    contentDescriptionRes = R.string.tab_download_content_description,
    selectedIcon = Icons.Filled.Download,
    unselectedIcon = Icons.Outlined.Download,
  ),
  FILES(
    graphRoute = "files_graph",
    startRoute = ROUTE_FILES_HOME,
    testTag = "nav_tab_files",
    labelRes = R.string.tab_files_label,
    contentDescriptionRes = R.string.tab_files_content_description,
    selectedIcon = Icons.Filled.Folder,
    unselectedIcon = Icons.Outlined.Folder,
  ),
  TOOLS(
    graphRoute = "tools_graph",
    startRoute = ROUTE_TOOLS_HOME,
    testTag = "nav_tab_tools",
    labelRes = R.string.tab_tools_label,
    contentDescriptionRes = R.string.tab_tools_content_description,
    selectedIcon = Icons.Filled.Tune,
    unselectedIcon = Icons.Outlined.Tune,
  );

  companion object {
    val ordered: List<BipSaveDestination> = listOf(DOWNLOAD, FILES, TOOLS)

    fun fromGraphRoute(route: String?): BipSaveDestination =
      entries.firstOrNull { it.graphRoute == route } ?: DOWNLOAD
  }
}

const val ROUTE_DOWNLOAD_HOME = "download_home"
const val ARG_SEARCH_QUERY = "query"
const val ROUTE_SEARCH_PATTERN = "search/{$ARG_SEARCH_QUERY}"
const val ARG_BROWSER_URL = "url"
const val ARG_BROWSER_NEW_TAB = "newTab"
const val ROUTE_BROWSER_PATTERN = "browser?$ARG_BROWSER_URL={$ARG_BROWSER_URL}&$ARG_BROWSER_NEW_TAB={$ARG_BROWSER_NEW_TAB}"
const val ROUTE_SPEED_DIAL = "speed_dial"
const val ROUTE_BOOKMARKS = "bookmarks"
const val ROUTE_WEB_HISTORY = "web_history"
const val ARG_PLAYER_MEDIA_ID = "mediaId"
const val ARG_PLAYER_LOCAL_TASK_ID = "localTaskId"
const val ROUTE_PLAYER_PATTERN =
  "player?$ARG_PLAYER_MEDIA_ID={$ARG_PLAYER_MEDIA_ID}&$ARG_PLAYER_LOCAL_TASK_ID={$ARG_PLAYER_LOCAL_TASK_ID}"
const val ARG_FORMAT_MEDIA_ID = "mediaId"
const val ARG_FORMAT_URL = "sourceUrl"
const val ARG_FORMAT_TITLE = "title"
const val ROUTE_FORMAT_SELECT_PATTERN =
  "format_select?$ARG_FORMAT_MEDIA_ID={$ARG_FORMAT_MEDIA_ID}&$ARG_FORMAT_URL={$ARG_FORMAT_URL}&$ARG_FORMAT_TITLE={$ARG_FORMAT_TITLE}"
const val ROUTE_FILES_HOME = "files_home"
const val ARG_PREVIEW_TASK_ID = "taskId"
const val ROUTE_LOCAL_PREVIEW_PATTERN = "local_preview/{$ARG_PREVIEW_TASK_ID}"
const val ROUTE_TOOLS_HOME = "tools_home"
const val ROUTE_SETTINGS = "settings"
const val ROUTE_VAULT = "vault"
const val ROUTE_CLEANER = "cleaner"
const val ROUTE_PHOTO_CLEAN = "photo_clean"
const val ROUTE_APP_STORAGE = "app_storage"
const val ROUTE_STATUS_SAVER = "status_saver"
const val ROUTE_STATUS_HELP = "status_help"

fun buildSearchRoute(query: String): String {
  val encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name())
  return "search/$encoded"
}

fun decodeSearchQuery(encoded: String?): String {
  if (encoded.isNullOrBlank()) return ""
  return runCatching { URLDecoder.decode(encoded, StandardCharsets.UTF_8.name()) }.getOrDefault(encoded)
}

fun buildBrowserRoute(
  url: String? = null,
  openInNewTab: Boolean = false,
): String {
  val encodedUrl =
    if (url.isNullOrBlank()) "" else URLEncoder.encode(url.trim(), StandardCharsets.UTF_8.name())
  return "browser?$ARG_BROWSER_URL=$encodedUrl&$ARG_BROWSER_NEW_TAB=$openInNewTab"
}

fun decodeBrowserUrl(encoded: String?): String? {
  if (encoded.isNullOrBlank()) return null
  return runCatching { URLDecoder.decode(encoded, StandardCharsets.UTF_8.name()) }
    .getOrNull()
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
}

fun buildPlayerRoute(mediaId: String? = null, localTaskId: String? = null): String {
  val encodedId =
    if (mediaId.isNullOrBlank()) "" else URLEncoder.encode(mediaId.trim(), StandardCharsets.UTF_8.name())
  val encodedLocal =
    if (localTaskId.isNullOrBlank()) "" else URLEncoder.encode(localTaskId.trim(), StandardCharsets.UTF_8.name())
  return "player?$ARG_PLAYER_MEDIA_ID=$encodedId&$ARG_PLAYER_LOCAL_TASK_ID=$encodedLocal"
}

fun decodePlayerMediaId(encoded: String?): String? {
  if (encoded.isNullOrBlank()) return null
  return runCatching { URLDecoder.decode(encoded, StandardCharsets.UTF_8.name()) }
    .getOrNull()
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
}

fun buildLocalPreviewRoute(taskId: String): String {
  val encoded = URLEncoder.encode(taskId.trim(), StandardCharsets.UTF_8.name())
  return "local_preview/$encoded"
}

fun buildFormatSelectRoute(
  mediaId: String? = null,
  sourceUrl: String? = null,
  title: String? = null,
): String {
  val encId =
    if (mediaId.isNullOrBlank()) "" else URLEncoder.encode(mediaId.trim(), StandardCharsets.UTF_8.name())
  val encUrl =
    if (sourceUrl.isNullOrBlank()) "" else URLEncoder.encode(sourceUrl.trim(), StandardCharsets.UTF_8.name())
  val encTitle =
    if (title.isNullOrBlank()) "" else URLEncoder.encode(title.trim(), StandardCharsets.UTF_8.name())
  return "format_select?$ARG_FORMAT_MEDIA_ID=$encId&$ARG_FORMAT_URL=$encUrl&$ARG_FORMAT_TITLE=$encTitle"
}

fun decodeFormatParam(encoded: String?): String? {
  if (encoded.isNullOrBlank()) return null
  return runCatching { URLDecoder.decode(encoded, StandardCharsets.UTF_8.name()) }
    .getOrNull()
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
}
