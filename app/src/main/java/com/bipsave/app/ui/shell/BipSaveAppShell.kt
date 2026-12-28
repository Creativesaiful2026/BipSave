package com.bipsave.app.ui.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.bipsave.app.BuildConfig
import com.bipsave.app.R
import com.bipsave.app.core.AppContainer
import com.bipsave.app.domain.model.AppLanguage
import com.bipsave.app.domain.model.MediaRef
import com.bipsave.app.domain.model.PlaceholderTone
import com.bipsave.app.ui.bookmarks.BookmarksScreen
import com.bipsave.app.ui.bookmarks.BookmarksViewModel
import com.bipsave.app.ui.browser.BrowserScreen
import com.bipsave.app.ui.browser.BrowserViewModel
import com.bipsave.app.ui.download.FormatSelectionScreen
import com.bipsave.app.ui.download.FormatSelectionViewModel
import com.bipsave.app.ui.files.FilesScreen
import com.bipsave.app.ui.files.FilesViewModel
import com.bipsave.app.ui.history.WebHistoryScreen
import com.bipsave.app.ui.history.WebHistoryViewModel
import com.bipsave.app.ui.home.DownloadHomeScreen
import com.bipsave.app.ui.home.DownloadHomeViewModel
import com.bipsave.app.ui.player.PlayerScreen
import com.bipsave.app.ui.player.PlayerViewModel
import com.bipsave.app.ui.search.SearchScreen
import com.bipsave.app.ui.search.SearchViewModel
import com.bipsave.app.ui.sites.SpeedDialScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bipsave.app.domain.model.OwnMediaItem
import com.bipsave.app.domain.model.SampleMediaType
import com.bipsave.app.domain.util.LocalLibraryHelper
import com.bipsave.app.domain.util.MediaFileType
import com.bipsave.app.download.DownloadEngine
import com.bipsave.app.download.DownloadForegroundService
import com.bipsave.app.ui.files.LocalPreviewScreen
import com.bipsave.app.ui.player.MiniPlayerBar
import com.bipsave.app.ui.settings.SettingsScreen
import com.bipsave.app.ui.settings.SettingsViewModel
import com.bipsave.app.ui.sites.SpeedDialViewModel
import com.bipsave.app.ui.tools.ToolsScreen
import com.bipsave.app.ui.cleaner.AppStorageScreen
import com.bipsave.app.ui.cleaner.CleanerScreen
import com.bipsave.app.ui.cleaner.CleanerViewModel
import com.bipsave.app.ui.cleaner.PhotoCleanScreen
import com.bipsave.app.ui.cleaner.PhotoCleanViewModel
import com.bipsave.app.status.ValidatedSharedMedia
import com.bipsave.app.ui.status.StatusHelpScreen
import com.bipsave.app.ui.status.StatusSaverScreen
import com.bipsave.app.ui.status.StatusSaverViewModel
import com.bipsave.app.ui.vault.VaultScreen
import com.bipsave.app.ui.vault.VaultViewModel
import kotlinx.coroutines.launch

/**
 * Top-level BipSave shell hosting the bottom NavigationBar (Download, Files, Tools) and
 * nested per-tab navigation graphs whose back stacks survive tab switching and rotation.
 */
@Composable
fun BipSaveAppShell(
  appContainer: AppContainer,
  selectedGraphRoute: String,
  activeLanguage: AppLanguage,
  isLocalProfileActive: Boolean,
  openPlayerSignal: Int = 0,
  openFilesSignal: Int = 0,
  openStatusImportSignal: Int = 0,
  pendingSharedStatusMedia: ValidatedSharedMedia? = null,
  onSharedStatusMediaConsumed: () -> Unit = {},
  onTabSelected: (BipSaveDestination) -> Unit,
  onRequestEnterPip: (aspectRatio: Float, isPlaying: Boolean) -> Boolean = { _, _ -> false },
) {
  val navController = rememberNavController()
  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = navBackStackEntry?.destination
  val colorScheme = MaterialTheme.colorScheme
  val shellSnackbarHostState = remember { SnackbarHostState() }
  val shellScope = rememberCoroutineScope()
  val context = LocalContext.current

  val playbackSnapshot by appContainer.playerSessionManager.snapshot.collectAsStateWithLifecycle()

  val isFullscreenRoute =
    currentDestination?.route == ROUTE_BROWSER_PATTERN ||
      currentDestination?.route == ROUTE_PLAYER_PATTERN ||
      currentDestination?.route == ROUTE_FORMAT_SELECT_PATTERN ||
      currentDestination?.route == ROUTE_LOCAL_PREVIEW_PATTERN ||
      currentDestination?.route == ROUTE_SETTINGS ||
      currentDestination?.route == ROUTE_VAULT ||
      currentDestination?.route == ROUTE_CLEANER ||
      currentDestination?.route == ROUTE_PHOTO_CLEAN ||
      currentDestination?.route == ROUTE_APP_STORAGE ||
      currentDestination?.route == ROUTE_STATUS_SAVER ||
      currentDestination?.route == ROUTE_STATUS_HELP

  // Dismiss transient shell snackbars when entering fullscreen routes so bottom CTAs remain unobstructed.
  LaunchedEffect(isFullscreenRoute) {
    if (isFullscreenRoute) {
      shellSnackbarHostState.currentSnackbarData?.dismiss()
    }
  }

  // Return directly to the active Player route when the user taps the media notification.
  LaunchedEffect(openPlayerSignal) {
    if (openPlayerSignal > 0 && currentDestination?.route != ROUTE_PLAYER_PATTERN) {
      val currentId = appContainer.playerSessionManager.snapshot.value.currentMedia?.id
      navController.navigate(buildPlayerRoute(currentId)) {
        launchSingleTop = true
      }
    }
  }

  // Open the Files tab when the user taps a download progress/completed notification.
  LaunchedEffect(openFilesSignal) {
    if (openFilesSignal > 0) {
      onTabSelected(BipSaveDestination.FILES)
      navController.navigate(BipSaveDestination.FILES.graphRoute) {
        popUpTo(navController.graph.findStartDestination().id) {
          saveState = true
        }
        launchSingleTop = true
        restoreState = true
      }
      shellScope.launch { appContainer.downloadEngine.markAllCompletedRead() }
    }
  }

  // Open Status Saver when the user shares an image/video into BipSave (ACTION_SEND).
  LaunchedEffect(openStatusImportSignal) {
    if (openStatusImportSignal > 0 && pendingSharedStatusMedia != null) {
      onTabSelected(BipSaveDestination.TOOLS)
      navController.navigate(ROUTE_STATUS_SAVER) {
        launchSingleTop = true
      }
    }
  }

  // Surface a clear in-app notice if Android blocks ForegroundService start.
  LaunchedEffect(appContainer.downloadEngine) {
    appContainer.downloadEngine.events.collect { event ->
      when (event) {
        DownloadEngine.EngineEvent.FgsUnavailable ->
          shellSnackbarHostState.showSnackbar(
            context.getString(R.string.files_fgs_unavailable_snackbar),
          )
      }
    }
  }

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    containerColor = colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = {
      SnackbarHost(
        hostState = shellSnackbarHostState,
        modifier = Modifier.testTag("shell_snackbar_host"),
      )
    },
    bottomBar = {
      if (!isFullscreenRoute) {
        Column {
          if (playbackSnapshot.currentMedia != null) {
            MiniPlayerBar(
              snapshot = playbackSnapshot,
              onExpandPlayer = {
                val activeMedia = playbackSnapshot.currentMedia
                val route =
                  if (activeMedia != null && activeMedia.id.startsWith("local_")) {
                    buildPlayerRoute(localTaskId = activeMedia.id.removePrefix("local_"))
                  } else {
                    buildPlayerRoute(mediaId = activeMedia?.id)
                  }
                navController.navigate(route) {
                  launchSingleTop = true
                }
              },
              onTogglePlayPause = appContainer.playerSessionManager::togglePlayPause,
              onClose = appContainer.playerSessionManager::stopAndClose,
            )
          }
          Box {
            HorizontalDivider(
              thickness = 1.dp,
              color = colorScheme.outlineVariant.copy(alpha = 0.7f),
            )
            NavigationBar(
          modifier = Modifier.testTag("bottom_navigation_bar"),
          containerColor = colorScheme.surface,
          tonalElevation = 0.dp,
          windowInsets = WindowInsets.navigationBars,
        ) {
          BipSaveDestination.ordered.forEach { destination ->
            val selected =
              if (currentDestination != null) {
                currentDestination.hierarchy.any { it.route == destination.graphRoute }
              } else {
                selectedGraphRoute == destination.graphRoute
              }
            val label = stringResource(destination.labelRes)
            val description = stringResource(destination.contentDescriptionRes)

            NavigationBarItem(
              modifier =
                Modifier.testTag(destination.testTag).semantics {
                  contentDescription = description
                },
              selected = selected,
              onClick = {
                onTabSelected(destination)
                if (selected) {
                  // Reselecting active tab pops back to that tab's root.
                  navController.popBackStack(
                    route = destination.startRoute,
                    inclusive = false,
                  )
                } else {
                  navController.navigate(destination.graphRoute) {
                    popUpTo(navController.graph.findStartDestination().id) {
                      saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                  }
                }
              },
              icon = {
                Icon(
                  imageVector =
                    if (selected) destination.selectedIcon else destination.unselectedIcon,
                  contentDescription = null,
                )
              },
              label = {
                Text(
                  text = label,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  style = MaterialTheme.typography.labelMedium,
                )
              },
              alwaysShowLabel = true,
              colors =
                NavigationBarItemDefaults.colors(
                  selectedIconColor = colorScheme.onPrimaryContainer,
                  selectedTextColor = colorScheme.primary,
                  indicatorColor = colorScheme.primaryContainer,
                  unselectedIconColor = colorScheme.onSurfaceVariant,
                  unselectedTextColor = colorScheme.onSurfaceVariant,
                ),
            )
          }
        }
      }
      }
      }
    },
  ) { innerPadding ->
    NavHost(
      navController = navController,
      startDestination = selectedGraphRoute,
      modifier = Modifier.fillMaxSize().padding(innerPadding),
    ) {
      navigation(
        startDestination = ROUTE_DOWNLOAD_HOME,
        route = BipSaveDestination.DOWNLOAD.graphRoute,
      ) {
        composable(ROUTE_DOWNLOAD_HOME) { backStackEntry ->
          val homeViewModel: DownloadHomeViewModel =
            viewModel(
              viewModelStoreOwner = backStackEntry,
              factory =
                DownloadHomeViewModel.factory(
                  homeRepository = appContainer.homeRepository,
                  searchHistoryRepository = appContainer.searchHistoryRepository,
                  sampleManifestRepository = appContainer.sampleLinkManifestRepository,
                ),
            )
          DownloadHomeScreen(
            viewModel = homeViewModel,
            isLocalProfileActive = isLocalProfileActive,
            sampleItems = appContainer.ownMediaRepository.getAllSamples(),
            onNavigateToSearch = { query ->
              navController.navigate(buildSearchRoute(query)) {
                launchSingleTop = true
              }
            },
            onOpenBrowser = {
              navController.navigate(buildBrowserRoute()) {
                launchSingleTop = true
              }
            },
            onOpenSites = {
              navController.navigate(ROUTE_SPEED_DIAL) {
                launchSingleTop = true
              }
            },
            onOpenBookmarks = {
              navController.navigate(ROUTE_BOOKMARKS) {
                launchSingleTop = true
              }
            },
            onOpenHistory = {
              navController.navigate(ROUTE_WEB_HISTORY) {
                launchSingleTop = true
              }
            },
            onOpenPlayer = { mediaId ->
              navController.navigate(buildPlayerRoute(mediaId)) {
                launchSingleTop = true
              }
            },
            onDownloadSample = { mediaId ->
              navController.navigate(buildFormatSelectRoute(mediaId = mediaId)) {
                launchSingleTop = true
              }
            },
            onPlaySampleForCard = { cardId, isAudioHint ->
              val resolved =
                appContainer.ownMediaRepository.resolveForPreviewCard(
                  cardId = cardId,
                  isAudioHint = isAudioHint,
                )
              navController.navigate(buildPlayerRoute(resolved.id)) {
                launchSingleTop = true
              }
            },
            onDownloadSampleForCard = { cardId, isAudioHint ->
              val resolved =
                appContainer.ownMediaRepository.resolveForPreviewCard(
                  cardId = cardId,
                  isAudioHint = isAudioHint,
                )
              navController.navigate(
                buildFormatSelectRoute(
                  mediaId = resolved.id,
                  sourceUrl = resolved.url,
                  title = cardId,
                ),
              ) {
                launchSingleTop = true
              }
            },
            onChooseFormatForManifest = { entry ->
              navController.navigate(
                buildFormatSelectRoute(
                  sourceUrl = entry.url,
                  title = entry.title,
                ),
              ) {
                launchSingleTop = true
              }
            },
          )
        }

        composable(
          route = ROUTE_SEARCH_PATTERN,
          arguments = listOf(navArgument(ARG_SEARCH_QUERY) { type = NavType.StringType }),
        ) { backStackEntry ->
          val initialQuery = decodeSearchQuery(backStackEntry.arguments?.getString(ARG_SEARCH_QUERY))
          val searchViewModel: SearchViewModel =
            viewModel(
              viewModelStoreOwner = backStackEntry,
              factory =
                SearchViewModel.factory(
                  initialQuery = initialQuery,
                  searchRepository = appContainer.searchRepository,
                  searchHistoryRepository = appContainer.searchHistoryRepository,
                ),
            )
          SearchScreen(
            viewModel = searchViewModel,
            onNavigateBack = { navController.popBackStack() },
            onPlaySampleForCard = { cardId, isAudioHint ->
              val resolved =
                appContainer.ownMediaRepository.resolveForPreviewCard(
                  cardId = cardId,
                  isAudioHint = isAudioHint,
                )
              navController.navigate(buildPlayerRoute(resolved.id)) {
                launchSingleTop = true
              }
            },
            onDownloadSampleForCard = { cardId, isAudioHint ->
              val resolved =
                appContainer.ownMediaRepository.resolveForPreviewCard(
                  cardId = cardId,
                  isAudioHint = isAudioHint,
                )
              navController.navigate(
                buildFormatSelectRoute(
                  mediaId = resolved.id,
                  sourceUrl = resolved.url,
                  title = cardId,
                ),
              ) {
                launchSingleTop = true
              }
            },
          )
        }

        composable(
          route = ROUTE_BROWSER_PATTERN,
          arguments =
            listOf(
              navArgument(ARG_BROWSER_URL) {
                type = NavType.StringType
                nullable = true
                defaultValue = ""
              },
              navArgument(ARG_BROWSER_NEW_TAB) {
                type = NavType.BoolType
                defaultValue = false
              },
            ),
        ) { backStackEntry ->
          val initialUrl = decodeBrowserUrl(backStackEntry.arguments?.getString(ARG_BROWSER_URL))
          val openInNewTab = backStackEntry.arguments?.getBoolean(ARG_BROWSER_NEW_TAB) ?: false
          val browserViewModel: BrowserViewModel =
            viewModel(
              viewModelStoreOwner = backStackEntry,
              factory =
                BrowserViewModel.factory(
                  initialUrl = initialUrl,
                  openInNewTab = openInNewTab,
                  tabsRepository = appContainer.browserTabsRepository,
                  bookmarksRepository = appContainer.bookmarksRepository,
                  speedDialRepository = appContainer.speedDialRepository,
                  historyRepository = appContainer.webHistoryRepository,
                ),
            )
          BrowserScreen(
            viewModel = browserViewModel,
            onNavigateBack = { navController.popBackStack() },
            onOpenSpeedDial = {
              navController.navigate(ROUTE_SPEED_DIAL) { launchSingleTop = true }
            },
            onOpenBookmarks = {
              navController.navigate(ROUTE_BOOKMARKS) { launchSingleTop = true }
            },
            onOpenHistory = {
              navController.navigate(ROUTE_WEB_HISTORY) { launchSingleTop = true }
            },
          )
        }

        composable(ROUTE_SPEED_DIAL) { backStackEntry ->
          val speedDialViewModel: SpeedDialViewModel =
            viewModel(
              viewModelStoreOwner = backStackEntry,
              factory = SpeedDialViewModel.factory(appContainer.speedDialRepository),
            )
          SpeedDialScreen(
            viewModel = speedDialViewModel,
            onNavigateBack = { navController.popBackStack() },
            onOpenUrl = { url ->
              navController.navigate(buildBrowserRoute(url = url, openInNewTab = false)) {
                launchSingleTop = true
              }
            },
          )
        }

        composable(ROUTE_BOOKMARKS) { backStackEntry ->
          val bookmarksViewModel: BookmarksViewModel =
            viewModel(
              viewModelStoreOwner = backStackEntry,
              factory =
                BookmarksViewModel.factory(
                  bookmarksRepository = appContainer.bookmarksRepository,
                  speedDialRepository = appContainer.speedDialRepository,
                ),
            )
          BookmarksScreen(
            viewModel = bookmarksViewModel,
            onNavigateBack = { navController.popBackStack() },
            onOpenUrl = { url ->
              navController.navigate(buildBrowserRoute(url = url, openInNewTab = false)) {
                launchSingleTop = true
              }
            },
          )
        }

        composable(ROUTE_WEB_HISTORY) { backStackEntry ->
          val historyViewModel: WebHistoryViewModel =
            viewModel(
              viewModelStoreOwner = backStackEntry,
              factory = WebHistoryViewModel.factory(appContainer.webHistoryRepository),
            )
          WebHistoryScreen(
            viewModel = historyViewModel,
            onNavigateBack = { navController.popBackStack() },
            onOpenUrl = { url, openInNewTab ->
              navController.navigate(buildBrowserRoute(url = url, openInNewTab = openInNewTab)) {
                launchSingleTop = true
              }
            },
          )
        }

        composable(
          route = ROUTE_PLAYER_PATTERN,
          arguments =
            listOf(
              navArgument(ARG_PLAYER_MEDIA_ID) {
                type = NavType.StringType
                nullable = true
                defaultValue = ""
              },
              navArgument(ARG_PLAYER_LOCAL_TASK_ID) {
                type = NavType.StringType
                nullable = true
                defaultValue = ""
              },
            ),
        ) { backStackEntry ->
          val mediaId = decodePlayerMediaId(backStackEntry.arguments?.getString(ARG_PLAYER_MEDIA_ID))
          val localTaskId = decodePlayerMediaId(backStackEntry.arguments?.getString(ARG_PLAYER_LOCAL_TASK_ID))
          val localItem =
            remember(localTaskId) {
              if (localTaskId == null) {
                null
              } else {
                val task = appContainer.downloadTaskRepository.tasks.value.firstOrNull { it.id == localTaskId }
                val playableUri = appContainer.downloadStorage.createPlayableUri(task?.filePath)
                if (task != null && playableUri != null) {
                  val type = LocalLibraryHelper.classifyType(task.mimeType, task.container)
                  OwnMediaItem(
                    id = "local_${task.id}",
                    title = task.title,
                    creator = task.targetFileName ?: task.container.uppercase(),
                    shortDescription = task.formatLabel,
                    url = playableUri.toString(),
                    mimeType = task.mimeType.ifBlank { if (type == MediaFileType.AUDIO) "audio/*" else "video/*" },
                    mediaType = if (type == MediaFileType.AUDIO) SampleMediaType.AUDIO else SampleMediaType.VIDEO_MP4,
                    durationHintMs = 0L,
                    artworkTone = PlaceholderTone.TEAL,
                  )
                } else {
                  null
                }
              }
            }
          val playerViewModel: PlayerViewModel =
            viewModel(
              viewModelStoreOwner = backStackEntry,
              factory =
                PlayerViewModel.factory(
                  mediaId = mediaId,
                  localMediaItem = localItem,
                  ownMediaRepository = appContainer.ownMediaRepository,
                  sessionManager = appContainer.playerSessionManager,
                ),
            )
          PlayerScreen(
            viewModel = playerViewModel,
            onNavigateBack = { navController.popBackStack() },
            onRequestEnterPip = onRequestEnterPip,
            onOpenDownload = { id ->
              if (!id.startsWith("local_")) {
                navController.navigate(buildFormatSelectRoute(mediaId = id)) {
                  launchSingleTop = true
                }
              }
            },
          )
        }

        composable(
          route = ROUTE_FORMAT_SELECT_PATTERN,
          arguments =
            listOf(
              navArgument(ARG_FORMAT_MEDIA_ID) {
                type = NavType.StringType
                nullable = true
                defaultValue = ""
              },
              navArgument(ARG_FORMAT_URL) {
                type = NavType.StringType
                nullable = true
                defaultValue = ""
              },
              navArgument(ARG_FORMAT_TITLE) {
                type = NavType.StringType
                nullable = true
                defaultValue = ""
              },
            ),
        ) { backStackEntry ->
          val argId = decodeFormatParam(backStackEntry.arguments?.getString(ARG_FORMAT_MEDIA_ID))
          val argUrl = decodeFormatParam(backStackEntry.arguments?.getString(ARG_FORMAT_URL))
          val argTitle = decodeFormatParam(backStackEntry.arguments?.getString(ARG_FORMAT_TITLE))
          val ownSample = appContainer.ownMediaRepository.findById(argId)
          val mediaRef =
            MediaRef(
              id = ownSample?.id ?: argId ?: (argUrl ?: "unknown"),
              title = argTitle ?: ownSample?.title ?: "Sample media",
              durationLabel =
                ownSample?.let {
                  val secs = (it.durationHintMs / 1_000L).coerceAtLeast(0L)
                  "%d:%02d".format(secs / 60L, secs % 60L)
                } ?: "--:--",
              durationMs = ownSample?.durationHintMs ?: 0L,
              sourceLabel = ownSample?.creator ?: "Local Sample Manifest",
              sourceUrl = argUrl ?: ownSample?.url.orEmpty(),
              artworkTone = ownSample?.artworkTone ?: PlaceholderTone.TEAL,
            )
          val formatViewModel: FormatSelectionViewModel =
            viewModel(
              viewModelStoreOwner = backStackEntry,
              factory =
                FormatSelectionViewModel.factory(
                  mediaRef = mediaRef,
                  formatResolver = appContainer.formatResolver,
                  preconditionsValidator = appContainer.downloadPreconditionsValidator,
                  downloadTaskRepository = appContainer.downloadTaskRepository,
                ),
            )
          FormatSelectionScreen(
            viewModel = formatViewModel,
            onNavigateBack = { navController.popBackStack() },
            onTaskEnqueued = {
              DownloadForegroundService.startFromUserAction(context.applicationContext)
              navController.popBackStack()
              onTabSelected(BipSaveDestination.FILES)
              navController.navigate(BipSaveDestination.FILES.graphRoute) {
                popUpTo(navController.graph.findStartDestination().id) {
                  saveState = true
                }
                launchSingleTop = true
                restoreState = true
              }
              shellScope.launch {
                shellSnackbarHostState.showSnackbar(context.getString(R.string.download_queued_snackbar))
              }
            },
          )
        }
      }

      navigation(
        startDestination = ROUTE_FILES_HOME,
        route = BipSaveDestination.FILES.graphRoute,
      ) {
        composable(ROUTE_FILES_HOME) { backStackEntry ->
          val filesViewModel: FilesViewModel =
            viewModel(
              viewModelStoreOwner = backStackEntry,
              factory =
                FilesViewModel.factory(
                  downloadTaskRepository = appContainer.downloadTaskRepository,
                  downloadEngine = appContainer.downloadEngine,
                  preferencesRepository = appContainer.preferencesRepository,
                  downloadStorage = appContainer.downloadStorage,
                  playerSessionManager = appContainer.playerSessionManager,
                  ownMediaRepository = appContainer.ownMediaRepository,
                ),
            )
          FilesScreen(
            viewModel = filesViewModel,
            onOpenMediaPlayer = { taskId ->
              navController.navigate(buildPlayerRoute(localTaskId = taskId)) {
                launchSingleTop = true
              }
            },
            onOpenLocalPreview = { taskId ->
              navController.navigate(buildLocalPreviewRoute(taskId)) {
                launchSingleTop = true
              }
            },
            onDownloadAgain = { sampleId ->
              navController.navigate(buildFormatSelectRoute(mediaId = sampleId)) {
                launchSingleTop = true
              }
            },
          )
        }

        composable(
          route = ROUTE_LOCAL_PREVIEW_PATTERN,
          arguments = listOf(navArgument(ARG_PREVIEW_TASK_ID) { type = NavType.StringType }),
        ) { backStackEntry ->
          val taskId = decodeFormatParam(backStackEntry.arguments?.getString(ARG_PREVIEW_TASK_ID))
          val allTasks by appContainer.downloadTaskRepository.tasks.collectAsStateWithLifecycle()
          val task = allTasks.firstOrNull { it.id == taskId }
          LocalPreviewScreen(
            task = task,
            downloadStorage = appContainer.downloadStorage,
            onNavigateBack = { navController.popBackStack() },
          )
        }
      }

      navigation(
        startDestination = ROUTE_TOOLS_HOME,
        route = BipSaveDestination.TOOLS.graphRoute,
      ) {
        composable(ROUTE_TOOLS_HOME) {
          ToolsScreen(
            activeLanguage = activeLanguage,
            onOpenVault = {
              navController.navigate(ROUTE_VAULT) {
                launchSingleTop = true
              }
            },
            onOpenCleaner = {
              navController.navigate(ROUTE_CLEANER) {
                launchSingleTop = true
              }
            },
            onOpenPhotoClean = {
              navController.navigate(ROUTE_PHOTO_CLEAN) {
                launchSingleTop = true
              }
            },
            onOpenAppStorage = {
              navController.navigate(ROUTE_APP_STORAGE) {
                launchSingleTop = true
              }
            },
            onOpenStatusSaver = {
              navController.navigate(ROUTE_STATUS_SAVER) {
                launchSingleTop = true
              }
            },
            onOpenSettings = {
              navController.navigate(ROUTE_SETTINGS) {
                launchSingleTop = true
              }
            },
          )
        }

        composable(ROUTE_CLEANER) { backStackEntry ->
          val cleanerViewModel: CleanerViewModel =
            viewModel(
              viewModelStoreOwner = backStackEntry,
              factory =
                CleanerViewModel.factory(
                  cleanerRepository = appContainer.cleanerRepository,
                  downloadTaskRepository = appContainer.downloadTaskRepository,
                  preferencesRepository = appContainer.preferencesRepository,
                ),
            )
          CleanerScreen(
            viewModel = cleanerViewModel,
            onNavigateBack = { navController.popBackStack() },
          )
        }

        composable(ROUTE_PHOTO_CLEAN) { backStackEntry ->
          val photoCleanViewModel: PhotoCleanViewModel =
            viewModel(
              viewModelStoreOwner = backStackEntry,
              factory = PhotoCleanViewModel.factory(appContainer.photoCleanRepository),
            )
          PhotoCleanScreen(
            viewModel = photoCleanViewModel,
            onNavigateBack = { navController.popBackStack() },
          )
        }

        composable(ROUTE_APP_STORAGE) {
          AppStorageScreen(
            inspector = appContainer.appStorageInspector,
            onNavigateBack = { navController.popBackStack() },
          )
        }

        composable(ROUTE_STATUS_SAVER) { backStackEntry ->
          val statusViewModel: StatusSaverViewModel =
            viewModel(
              viewModelStoreOwner = backStackEntry,
              factory =
                StatusSaverViewModel.factory(
                  context = context,
                  repository = appContainer.statusSaverRepository,
                  preferencesRepository = appContainer.preferencesRepository,
                ),
            )
          LaunchedEffect(pendingSharedStatusMedia) {
            val shared = pendingSharedStatusMedia
            if (shared != null) {
              statusViewModel.onSharedMediaReceived(shared)
              onSharedStatusMediaConsumed()
            }
          }
          StatusSaverScreen(
            viewModel = statusViewModel,
            onPauseMainPlayer = appContainer.playerSessionManager::pause,
            onOpenHelp = {
              navController.navigate(ROUTE_STATUS_HELP) {
                launchSingleTop = true
              }
            },
            onNavigateBack = { navController.popBackStack() },
          )
        }

        composable(ROUTE_STATUS_HELP) {
          StatusHelpScreen(
            repository = appContainer.statusSaverRepository,
            onNavigateBack = { navController.popBackStack() },
          )
        }

        composable(ROUTE_VAULT) { backStackEntry ->
          val vaultViewModel: VaultViewModel =
            viewModel(
              viewModelStoreOwner = backStackEntry,
              factory = VaultViewModel.factory(appContainer.vaultRepository),
            )
          VaultScreen(
            viewModel = vaultViewModel,
            onNavigateBack = { navController.popBackStack() },
          )
        }

        composable(ROUTE_SETTINGS) { backStackEntry ->
          val settingsViewModel: SettingsViewModel =
            viewModel(
              viewModelStoreOwner = backStackEntry,
              factory =
                SettingsViewModel.factory(
                  preferencesRepository = appContainer.preferencesRepository,
                  downloadStorage = appContainer.downloadStorage,
                ),
            )
          SettingsScreen(
            viewModel = settingsViewModel,
            onNavigateBack = { navController.popBackStack() },
          )
        }
      }
    }
  }
}
