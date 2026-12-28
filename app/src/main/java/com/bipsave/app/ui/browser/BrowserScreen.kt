package com.bipsave.app.ui.browser

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Web
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bipsave.app.R
import com.bipsave.app.browser.WebViewPool
import com.bipsave.app.domain.util.BrowserUrlPolicy
import kotlinx.coroutines.launch

/**
 * In-app hardened WebView browser screen (S-10) with per-tab reusable WebView instances,
 * Normal & Incognito groups, tab cap (20), SSL/scheme blocking, and renderer-crash recovery.
 */
@Composable
fun BrowserScreen(
  viewModel: BrowserViewModel,
  onNavigateBack: () -> Unit,
  onOpenSpeedDial: () -> Unit,
  onOpenBookmarks: () -> Unit,
  onOpenHistory: () -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  val webViewPool = remember { WebViewPool() }
  var overflowExpanded by remember { mutableStateOf(false) }

  DisposableEffect(Unit) {
    onDispose { webViewPool.destroyAll() }
  }

  LaunchedEffect(viewModel, context) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is BrowserEffect.LoadUrlInTab -> {
          val tab = uiState.tabs.firstOrNull { it.id == effect.tabId }
          val wv =
            webViewPool.getOrCreate(
              context = context,
              tabId = effect.tabId,
              isIncognito = tab?.isIncognito ?: false,
              callbacks = viewModel,
            )
          wv?.loadUrl(effect.url)
        }
        is BrowserEffect.DestroyTabWebView -> webViewPool.destroyTab(effect.tabId)
        BrowserEffect.DestroyAllIncognitoWebViews -> webViewPool.destroyAllIncognito()
        is BrowserEffect.DestroyAllNormalWebViews -> {
          effect.tabIds.forEach { webViewPool.destroyTab(it) }
        }
        is BrowserEffect.ShowTabLimitReached ->
          snackbarHostState.showSnackbar(
            context.getString(R.string.browser_tab_limit_reached, effect.maxTabs),
          )
        is BrowserEffect.ShowBlockedScheme ->
          snackbarHostState.showSnackbar(
            context.getString(R.string.browser_blocked_scheme, effect.scheme),
          )
        BrowserEffect.ShowInvalidAddress ->
          snackbarHostState.showSnackbar(context.getString(R.string.browser_invalid_address))
        BrowserEffect.ShowBookmarkSaved ->
          snackbarHostState.showSnackbar(context.getString(R.string.browser_bookmark_added))
        BrowserEffect.ShowBookmarkDuplicate ->
          snackbarHostState.showSnackbar(context.getString(R.string.bookmarks_already_exists))
        BrowserEffect.ShowSpeedDialSaved ->
          snackbarHostState.showSnackbar(context.getString(R.string.browser_speed_dial_added))
        BrowserEffect.ShowSpeedDialDuplicate ->
          snackbarHostState.showSnackbar(context.getString(R.string.browser_site_already_exists))
        BrowserEffect.ShowIncognitoClosed ->
          snackbarHostState.showSnackbar(context.getString(R.string.browser_incognito_closed))
        BrowserEffect.ShowIncognitoNoSave ->
          snackbarHostState.showSnackbar(context.getString(R.string.browser_incognito_no_autosave))
      }
    }
  }

  val activeTab = uiState.activeTab
  val isIncognito = activeTab?.isIncognito == true
  val colorScheme = MaterialTheme.colorScheme

  // System Back: close sheet/modal first (handled natively), then go back in WebView history,
  // then close incognito tab first if active, otherwise leave browser route.
  BackHandler {
    when {
      overflowExpanded -> overflowExpanded = false
      uiState.showTabsSheet -> viewModel.onToggleTabsSheet(false)
      activeTab != null && webViewPool.get(activeTab.id)?.canGoBack() == true -> {
        webViewPool.get(activeTab.id)?.goBack()
      }
      activeTab != null && activeTab.isIncognito -> viewModel.onCloseTab(activeTab.id)
      else -> onNavigateBack()
    }
  }

  Scaffold(
    containerColor = if (isIncognito) colorScheme.surfaceContainerHighest else colorScheme.background,
    snackbarHost = {
      SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.testTag("browser_snackbar_host"),
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier.fillMaxSize().padding(innerPadding).testTag("screen_browser"),
    ) {
      // Address bar + tabs + overflow row
      Surface(
        color = if (isIncognito) colorScheme.tertiaryContainer else colorScheme.surface,
        tonalElevation = 2.dp,
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(
              onClick = {
                if (activeTab != null && activeTab.isIncognito && webViewPool.get(activeTab.id)?.canGoBack() != true) {
                  viewModel.onCloseTab(activeTab.id)
                } else {
                  onNavigateBack()
                }
              },
              modifier = Modifier.testTag("browser_exit_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.browser_exit_description),
              )
            }

            OutlinedTextField(
              value = uiState.addressInput,
              onValueChange = viewModel::onAddressInputChanged,
              modifier = Modifier.weight(1f).testTag("browser_address_input"),
              singleLine = true,
              placeholder = {
                Text(
                  text = stringResource(R.string.browser_address_placeholder),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  style = MaterialTheme.typography.bodyMedium,
                )
              },
              leadingIcon = {
                Icon(
                  imageVector = if (isIncognito) Icons.Outlined.VisibilityOff else Icons.Outlined.Public,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                  tint = if (isIncognito) colorScheme.tertiary else colorScheme.primary,
                )
              },
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
              keyboardActions = KeyboardActions(
                onGo = {
                  keyboardController?.hide()
                  viewModel.onSubmitAddress()
                },
              ),
              shape = MaterialTheme.shapes.extraLarge,
              colors =
                OutlinedTextFieldDefaults.colors(
                  focusedContainerColor = colorScheme.surfaceContainerLowest,
                  unfocusedContainerColor = colorScheme.surfaceContainerLowest,
                  focusedBorderColor = if (isIncognito) colorScheme.tertiary else colorScheme.primary,
                  unfocusedBorderColor = colorScheme.outlineVariant,
                ),
            )

            // Tab count button
            val tabsDesc = stringResource(R.string.browser_tabs_description, uiState.tabs.size)
            IconButton(
              onClick = { viewModel.onToggleTabsSheet(true) },
              modifier =
                Modifier.testTag("browser_tabs_button").semantics {
                  contentDescription = tabsDesc
                },
            ) {
              Surface(
                shape = MaterialTheme.shapes.extraSmall,
                border = BorderStroke(1.5.dp, colorScheme.onSurface),
                color = colorScheme.surface,
                modifier = Modifier.size(24.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Text(
                    text = uiState.tabs.size.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurface,
                  )
                }
              }
            }

            // Overflow menu
            Box {
              IconButton(
                onClick = { overflowExpanded = true },
                modifier = Modifier.testTag("browser_overflow_button"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.MoreVert,
                  contentDescription = stringResource(R.string.browser_more_description),
                )
              }
              DropdownMenu(
                expanded = overflowExpanded,
                onDismissRequest = { overflowExpanded = false },
              ) {
                DropdownMenuItem(
                  text = { Text(stringResource(R.string.browser_menu_new_tab)) },
                  leadingIcon = { Icon(Icons.Outlined.Public, contentDescription = null) },
                  onClick = {
                    overflowExpanded = false
                    viewModel.onCreateTab(isIncognito = false)
                  },
                )
                DropdownMenuItem(
                  text = { Text(stringResource(R.string.browser_menu_new_incognito)) },
                  leadingIcon = { Icon(Icons.Outlined.VisibilityOff, contentDescription = null) },
                  onClick = {
                    overflowExpanded = false
                    viewModel.onCreateTab(isIncognito = true)
                  },
                )
                HorizontalDivider()
                val hasLoadedPage = activeTab != null && BrowserUrlPolicy.isHttpOrHttps(activeTab.url)
                DropdownMenuItem(
                  text = { Text(stringResource(R.string.browser_menu_add_bookmark)) },
                  leadingIcon = { Icon(Icons.Outlined.BookmarkAdd, contentDescription = null) },
                  enabled = hasLoadedPage && !isIncognito,
                  onClick = {
                    overflowExpanded = false
                    viewModel.onBookmarkActivePage()
                  },
                )
                DropdownMenuItem(
                  text = { Text(stringResource(R.string.browser_menu_add_speed_dial)) },
                  leadingIcon = { Icon(Icons.Outlined.Web, contentDescription = null) },
                  enabled = hasLoadedPage && !isIncognito,
                  onClick = {
                    overflowExpanded = false
                    viewModel.onAddActivePageToSpeedDial()
                  },
                )
                DropdownMenuItem(
                  text = { Text(stringResource(R.string.browser_menu_bookmarks)) },
                  leadingIcon = { Icon(Icons.Outlined.Bookmarks, contentDescription = null) },
                  onClick = {
                    overflowExpanded = false
                    onOpenBookmarks()
                  },
                )
                DropdownMenuItem(
                  text = { Text(stringResource(R.string.browser_menu_sites)) },
                  leadingIcon = { Icon(Icons.Outlined.Web, contentDescription = null) },
                  onClick = {
                    overflowExpanded = false
                    onOpenSpeedDial()
                  },
                )
                DropdownMenuItem(
                  text = { Text(stringResource(R.string.browser_menu_history)) },
                  leadingIcon = { Icon(Icons.Outlined.History, contentDescription = null) },
                  onClick = {
                    overflowExpanded = false
                    onOpenHistory()
                  },
                )
                HorizontalDivider()
                DropdownMenuItem(
                  text = { Text(stringResource(R.string.browser_menu_share)) },
                  leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                  enabled = hasLoadedPage,
                  onClick = {
                    overflowExpanded = false
                    activeTab?.url?.let { shareUrl(context, it) }
                  },
                )
                DropdownMenuItem(
                  text = { Text(stringResource(R.string.browser_menu_open_external)) },
                  leadingIcon = { Icon(Icons.Outlined.OpenInBrowser, contentDescription = null) },
                  enabled = hasLoadedPage,
                  onClick = {
                    overflowExpanded = false
                    val url = activeTab?.url ?: return@DropdownMenuItem
                    openInExternalBrowser(context, url) { message ->
                      scope.launch { snackbarHostState.showSnackbar(message) }
                    }
                  },
                )
                if (uiState.incognitoTabs.isNotEmpty()) {
                  DropdownMenuItem(
                    text = { Text(stringResource(R.string.browser_menu_close_incognito)) },
                    leadingIcon = { Icon(Icons.Outlined.Close, contentDescription = null) },
                    onClick = {
                      overflowExpanded = false
                      viewModel.onRequestCloseIncognitoTabs()
                    },
                  )
                }
              }
            }
          }

          // Navigation controls strip (Back, Forward, Reload/Stop, Home, Incognito pill)
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(
                onClick = { activeTab?.let { webViewPool.get(it.id)?.goBack() } },
                enabled = activeTab?.canGoBack == true,
                modifier = Modifier.testTag("browser_back_button"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                  contentDescription = stringResource(R.string.browser_back_description),
                )
              }
              IconButton(
                onClick = { activeTab?.let { webViewPool.get(it.id)?.goForward() } },
                enabled = activeTab?.canGoForward == true,
                modifier = Modifier.testTag("browser_forward_button"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                  contentDescription = stringResource(R.string.browser_forward_description),
                )
              }
              IconButton(
                onClick = {
                  val tab = activeTab ?: return@IconButton
                  val wv = webViewPool.get(tab.id)
                  if (tab.isLoading) {
                    wv?.stopLoading()
                  } else if (wv != null && BrowserUrlPolicy.isHttpOrHttps(tab.url)) {
                    wv.reload()
                  } else {
                    viewModel.onRetryActiveTab()
                  }
                },
                enabled = activeTab != null && activeTab.url.isNotBlank(),
                modifier = Modifier.testTag("browser_reload_stop_button"),
              ) {
                Icon(
                  imageVector = if (activeTab?.isLoading == true) Icons.Outlined.Close else Icons.Outlined.Refresh,
                  contentDescription =
                    stringResource(
                      if (activeTab?.isLoading == true) R.string.browser_stop_description
                      else R.string.browser_reload_description,
                    ),
                )
              }
              IconButton(
                onClick = viewModel::onGoHome,
                modifier = Modifier.testTag("browser_home_button"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Home,
                  contentDescription = stringResource(R.string.browser_home_description),
                )
              }
            }

            if (isIncognito) {
              Surface(
                shape = CircleShape,
                color = colorScheme.tertiary,
                modifier = Modifier.padding(end = 8.dp).testTag("browser_incognito_badge"),
              ) {
                Text(
                  text = stringResource(R.string.browser_incognito_badge),
                  style = MaterialTheme.typography.labelSmall,
                  color = colorScheme.onTertiary,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
              }
            }
          }

          if (activeTab?.isLoading == true && activeTab.progress in 1..99) {
            LinearProgressIndicator(
              progress = { activeTab.progress / 100f },
              modifier = Modifier.fillMaxWidth().testTag("browser_progress_bar"),
            )
          }
          HorizontalDivider(color = colorScheme.outlineVariant)
        }
      }

      // Active tab body
      Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        when {
          activeTab == null || activeTab.url.isBlank() -> {
            BrowserStartPane(
              isIncognito = isIncognito,
              onOpenSites = onOpenSpeedDial,
              onOpenBookmarks = onOpenBookmarks,
              onOpenHistory = onOpenHistory,
            )
          }
          !webViewPool.isWebViewAvailable -> {
            BrowserErrorCard(
              title = stringResource(R.string.browser_webview_unavailable_title),
              body = stringResource(R.string.browser_webview_unavailable_body),
              actionLabel = stringResource(R.string.browser_menu_open_external),
              onAction = {
                openInExternalBrowser(context, activeTab.url) { message ->
                  scope.launch { snackbarHostState.showSnackbar(message) }
                }
              },
              testTag = "browser_webview_unavailable",
            )
          }
          activeTab.isRendererCrashed -> {
            BrowserErrorCard(
              title = stringResource(R.string.browser_renderer_crashed_title),
              body = stringResource(R.string.browser_renderer_crashed_body),
              actionLabel = stringResource(R.string.action_retry),
              onAction = viewModel::onRetryActiveTab,
              testTag = "browser_renderer_crashed",
            )
          }
          activeTab.errorMessage != null -> {
            val message =
              when {
                activeTab.isSslError -> stringResource(R.string.browser_ssl_error_body)
                activeTab.errorMessage.startsWith("blocked:") ->
                  stringResource(
                    R.string.browser_blocked_scheme,
                    activeTab.errorMessage.removePrefix("blocked:"),
                  )
                else -> stringResource(R.string.browser_error_body, activeTab.errorMessage)
              }
            BrowserErrorCard(
              title = stringResource(R.string.browser_error_title),
              body = message,
              actionLabel = stringResource(R.string.action_retry),
              onAction = viewModel::onRetryActiveTab,
              testTag = "browser_error_card",
            )
          }
          else -> {
            key(activeTab.id) {
              AndroidView(
                modifier = Modifier.fillMaxSize().testTag("browser_webview"),
                factory = { viewContext ->
                  webViewPool.getOrCreate(
                    context = viewContext,
                    tabId = activeTab.id,
                    isIncognito = activeTab.isIncognito,
                    callbacks = viewModel,
                  )?.apply {
                    (parent as? ViewGroup)?.removeView(this)
                    layoutParams =
                      ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                      )
                    if (url.isNullOrBlank() && BrowserUrlPolicy.isHttpOrHttps(activeTab.url)) {
                      loadUrl(activeTab.url)
                    }
                  } ?: android.view.View(viewContext)
                },
                update = { view ->
                  val webView = view as? android.webkit.WebView ?: return@AndroidView
                  val desiredUrl = activeTab.url
                  if (
                    BrowserUrlPolicy.isHttpOrHttps(desiredUrl) &&
                    webView.url != desiredUrl &&
                    !activeTab.isLoading
                  ) {
                    webView.loadUrl(desiredUrl)
                  }
                },
              )
            }
          }
        }
      }
    }
  }

  if (uiState.showTabsSheet) {
    BrowserTabsSheet(
      uiState = uiState,
      onDismiss = { viewModel.onToggleTabsSheet(false) },
      onSelectTab = viewModel::onSelectTab,
      onCloseTab = viewModel::onCloseTab,
      onNewNormalTab = { viewModel.onCreateTab(isIncognito = false) },
      onNewIncognitoTab = { viewModel.onCreateTab(isIncognito = true) },
      onRequestCloseNormal = viewModel::onRequestCloseNormalTabs,
      onRequestCloseIncognito = viewModel::onRequestCloseIncognitoTabs,
    )
  }

  if (uiState.showCloseNormalDialog) {
    AlertDialog(
      onDismissRequest = viewModel::onDismissCloseNormalDialog,
      title = { Text(stringResource(R.string.browser_close_normal_title)) },
      text = { Text(stringResource(R.string.browser_close_normal_body)) },
      confirmButton = {
        TextButton(
          onClick = viewModel::onConfirmCloseNormalTabs,
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(stringResource(R.string.browser_close_all_confirm))
        }
      },
      dismissButton = {
        TextButton(
          onClick = viewModel::onDismissCloseNormalDialog,
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(stringResource(R.string.clear_history_cancel))
        }
      },
    )
  }

  if (uiState.showCloseIncognitoDialog) {
    AlertDialog(
      onDismissRequest = viewModel::onDismissCloseIncognitoDialog,
      title = { Text(stringResource(R.string.browser_close_incognito_title)) },
      text = { Text(stringResource(R.string.browser_close_incognito_body)) },
      confirmButton = {
        TextButton(
          onClick = viewModel::onConfirmCloseIncognitoTabs,
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(stringResource(R.string.browser_close_all_confirm))
        }
      },
      dismissButton = {
        TextButton(
          onClick = viewModel::onDismissCloseIncognitoDialog,
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(stringResource(R.string.clear_history_cancel))
        }
      },
    )
  }

  uiState.externalLinkPrompt?.let { prompt ->
    AlertDialog(
      onDismissRequest = viewModel::onDismissExternalPrompt,
      title = { Text(stringResource(R.string.browser_external_link_title)) },
      text = { Text(stringResource(R.string.browser_external_link_body, prompt.uri)) },
      confirmButton = {
        TextButton(
          onClick = {
            viewModel.onDismissExternalPrompt()
            launchExternalScheme(context, prompt.scheme, prompt.uri) { message ->
              scope.launch { snackbarHostState.showSnackbar(message) }
            }
          },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(stringResource(R.string.browser_external_link_open))
        }
      },
      dismissButton = {
        TextButton(
          onClick = viewModel::onDismissExternalPrompt,
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(stringResource(R.string.clear_history_cancel))
        }
      },
    )
  }
}

@Composable
private fun BrowserStartPane(
  isIncognito: Boolean,
  onOpenSites: () -> Unit,
  onOpenBookmarks: () -> Unit,
  onOpenHistory: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  Box(
    modifier = Modifier.fillMaxSize().padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = MaterialTheme.shapes.extraLarge,
      color = colorScheme.surface,
      border = BorderStroke(1.dp, colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Icon(
          imageVector = if (isIncognito) Icons.Outlined.VisibilityOff else Icons.Outlined.Public,
          contentDescription = null,
          tint = if (isIncognito) colorScheme.tertiary else colorScheme.primary,
          modifier = Modifier.size(36.dp),
        )
        Text(
          text =
            stringResource(
              if (isIncognito) R.string.browser_incognito_badge else R.string.browser_home_heading,
            ),
          style = MaterialTheme.typography.headlineSmall,
          color = colorScheme.onSurface,
        )
        Text(
          text =
            stringResource(
              if (isIncognito) R.string.browser_incognito_notice else R.string.browser_home_subtitle,
            ),
          style = MaterialTheme.typography.bodyMedium,
          color = colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = onOpenSites,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          ) {
            Text(stringResource(R.string.quick_access_sites), maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          OutlinedButton(
            onClick = onOpenBookmarks,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          ) {
            Text(stringResource(R.string.quick_access_bookmarks), maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
        OutlinedButton(
          onClick = onOpenHistory,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
          Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(stringResource(R.string.quick_access_history))
        }
      }
    }
  }
}

@Composable
private fun BrowserErrorCard(
  title: String,
  body: String,
  actionLabel: String,
  onAction: () -> Unit,
  testTag: String,
) {
  val colorScheme = MaterialTheme.colorScheme
  Box(
    modifier = Modifier.fillMaxSize().padding(24.dp).testTag(testTag),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = MaterialTheme.shapes.extraLarge,
      color = colorScheme.surface,
      border = BorderStroke(1.dp, colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = colorScheme.error, modifier = Modifier.size(36.dp))
        Text(text = title, style = MaterialTheme.typography.titleLarge, color = colorScheme.onSurface)
        Text(text = body, style = MaterialTheme.typography.bodyMedium, color = colorScheme.onSurfaceVariant)
        Button(onClick = onAction, modifier = Modifier.heightIn(min = 48.dp)) {
          Text(text = actionLabel)
        }
      }
    }
  }
}

private fun shareUrl(context: Context, url: String) {
  if (!BrowserUrlPolicy.isHttpOrHttps(url)) return
  runCatching {
    val intent =
      Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, url)
      }
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.browser_menu_share)))
  }
}

private fun openInExternalBrowser(
  context: Context,
  url: String,
  onError: (String) -> Unit,
) {
  if (!BrowserUrlPolicy.isHttpOrHttps(url)) return
  val launched =
    runCatching {
      val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
      context.startActivity(intent)
      true
    }.getOrDefault(false)
  if (!launched) {
    onError(context.getString(R.string.browser_no_external_browser))
  }
}

private fun launchExternalScheme(
  context: Context,
  scheme: String,
  uriString: String,
  onError: (String) -> Unit,
) {
  runCatching {
    val action = if (scheme == "tel") Intent.ACTION_DIAL else Intent.ACTION_SENDTO
    val intent = Intent(action, Uri.parse(uriString))
    context.startActivity(intent)
  }.onFailure {
    onError(context.getString(R.string.browser_no_external_app))
  }
}
