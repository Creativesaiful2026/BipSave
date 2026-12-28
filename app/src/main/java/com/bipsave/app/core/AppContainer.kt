package com.bipsave.app.core

import android.content.Context
import com.bipsave.app.data.download.AppSpecificDestinationProvider
import com.bipsave.app.data.download.DownloadDestinationProvider
import com.bipsave.app.data.download.DownloadPathStatus
import com.bipsave.app.data.download.DownloadPreconditionsValidator
import com.bipsave.app.data.download.DownloadStorage
import com.bipsave.app.data.download.StorageOpResult
import com.bipsave.app.data.local.BipSaveDatabase
import com.bipsave.app.data.local.BipSavePreferencesDataSource
import com.bipsave.app.data.repository.AuthorisedSampleFormatResolver
import com.bipsave.app.data.repository.BookmarksRepositoryImpl
import com.bipsave.app.data.repository.BrowserTabsRepositoryImpl
import com.bipsave.app.data.repository.FakeHomeRepository
import com.bipsave.app.data.repository.FakeSearchRepository
import com.bipsave.app.data.repository.LocalSampleManifestRepository
import com.bipsave.app.data.repository.OwnMediaRepository
import com.bipsave.app.data.repository.PreferencesRepositoryImpl
import com.bipsave.app.data.repository.RoomDownloadTaskRepository
import com.bipsave.app.data.repository.SearchHistoryRepositoryImpl
import com.bipsave.app.data.repository.SpeedDialRepositoryImpl
import com.bipsave.app.data.repository.WebHistoryRepositoryImpl
import com.bipsave.app.domain.repository.BookmarksRepository
import com.bipsave.app.domain.repository.BrowserTabsRepository
import com.bipsave.app.domain.repository.DownloadTaskRepository
import com.bipsave.app.domain.repository.FormatResolver
import com.bipsave.app.domain.repository.HomeRepository
import com.bipsave.app.domain.repository.PreferencesRepository
import com.bipsave.app.domain.repository.SampleLinkManifestRepository
import com.bipsave.app.domain.repository.SearchHistoryRepository
import com.bipsave.app.domain.repository.SearchRepository
import com.bipsave.app.domain.repository.SpeedDialRepository
import com.bipsave.app.domain.model.AppPreferences
import com.bipsave.app.domain.repository.WebHistoryRepository
import com.bipsave.app.download.DownloadEngine
import com.bipsave.app.download.DownloadNotificationHelper
import com.bipsave.app.download.NetworkPolicyMonitor
import com.bipsave.app.player.PlayerSessionManager
import com.bipsave.app.cleaner.AppStorageInspector
import com.bipsave.app.cleaner.CleanerRepository
import com.bipsave.app.cleaner.PhotoCleanRepository
import com.bipsave.app.status.StatusSaverRepository
import com.bipsave.app.vault.AndroidKeystoreDeviceKeyWrapper
import com.bipsave.app.vault.VaultCryptoEngine
import com.bipsave.app.vault.VaultRepository
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Manual dependency container for BipSave (single-module Phase 2 architecture).
 */
class AppContainer(context: Context) {
  private val appContext = context.applicationContext

  private val preferencesDataSource: BipSavePreferencesDataSource by lazy {
    BipSavePreferencesDataSource(appContext)
  }

  private val database: BipSaveDatabase by lazy {
    BipSaveDatabase.getInstance(appContext)
  }

  val preferencesRepository: PreferencesRepository by lazy {
    PreferencesRepositoryImpl(preferencesDataSource)
  }

  val searchHistoryRepository: SearchHistoryRepository by lazy {
    SearchHistoryRepositoryImpl(preferencesDataSource)
  }

  val homeRepository: HomeRepository by lazy { FakeHomeRepository() }

  val searchRepository: SearchRepository by lazy { FakeSearchRepository() }

  val sampleLinkManifestRepository: SampleLinkManifestRepository by lazy {
    LocalSampleManifestRepository()
  }

  val browserTabsRepository: BrowserTabsRepository by lazy {
    BrowserTabsRepositoryImpl(database.browserTabDao())
  }

  val speedDialRepository: SpeedDialRepository by lazy {
    SpeedDialRepositoryImpl(database.speedDialDao(), preferencesDataSource)
  }

  val bookmarksRepository: BookmarksRepository by lazy {
    BookmarksRepositoryImpl(database.bookmarkDao())
  }

  val webHistoryRepository: WebHistoryRepository by lazy {
    WebHistoryRepositoryImpl(database.historyDao())
  }

  val ownMediaRepository: OwnMediaRepository by lazy {
    OwnMediaRepository()
  }

  val downloadStorage: DownloadStorage by lazy {
    DownloadStorage(appContext)
  }

  val vaultRepository: VaultRepository by lazy {
    VaultRepository(
      vaultDao = database.vaultDao(),
      cryptoEngine = VaultCryptoEngine(AndroidKeystoreDeviceKeyWrapper()),
      vaultDir = File(appContext.filesDir, "vault"),
    )
  }

  val cleanerRepository: CleanerRepository by lazy {
    CleanerRepository(
      context = appContext,
      internalCacheDir = appContext.cacheDir,
      externalCacheDir = appContext.externalCacheDir,
      downloadsDir = downloadStorage.defaultDirectory(),
    )
  }

  val photoCleanRepository: PhotoCleanRepository by lazy {
    PhotoCleanRepository(context = appContext)
  }

  val appStorageInspector: AppStorageInspector by lazy {
    AppStorageInspector(
      context = appContext,
      downloadsDir = downloadStorage.defaultDirectory(),
      vaultDir = File(appContext.filesDir, "vault"),
    )
  }

  val statusSaverRepository: StatusSaverRepository by lazy {
    StatusSaverRepository(context = appContext)
  }

  val playerSessionManager: PlayerSessionManager by lazy {
    PlayerSessionManager(
      context = appContext,
      pipEnabledProvider = { latestPreferences.pipEnabled },
      lockScreenAudioProvider = { latestPreferences.lockScreenAudioEnabled },
    )
  }

  val downloadDestinationProvider: DownloadDestinationProvider by lazy {
    AppSpecificDestinationProvider(appContext)
  }

  val downloadPreconditionsValidator: DownloadPreconditionsValidator by lazy {
    DownloadPreconditionsValidator(downloadDestinationProvider)
  }

  val formatResolver: FormatResolver by lazy {
    AuthorisedSampleFormatResolver(
      ownMediaRepository = ownMediaRepository,
      manifestRepository = sampleLinkManifestRepository,
    )
  }

  val downloadTaskRepository: DownloadTaskRepository by lazy {
    RoomDownloadTaskRepository(
      dao = database.downloadTaskDao(),
      preconditionsValidator = downloadPreconditionsValidator,
    )
  }

  private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  @Volatile private var latestPreferences: AppPreferences = AppPreferences()

  val networkPolicyMonitor: NetworkPolicyMonitor by lazy {
    NetworkPolicyMonitor(appContext)
  }

  val downloadNotificationHelper: DownloadNotificationHelper by lazy {
    DownloadNotificationHelper(appContext)
  }

  val downloadEngine: DownloadEngine by lazy {
    DownloadEngine(
      repository = downloadTaskRepository,
      destinationProvider = downloadDestinationProvider,
      maxConcurrentProvider = { latestPreferences.maxConcurrentDownloads },
      allowMobileDataProvider = { latestPreferences.allowMobileDataDownloads },
      networkStatusProvider = { networkPolicyMonitor.status.value },
      errorMessageResolver = { code -> appContext.getString(code.userMessageRes()) },
      onTaskCompleted = { task, sessionCount ->
        val enabled = latestPreferences.downloadCompletedNotificationsEnabled
        downloadNotificationHelper.postCompletedNotification(task, enabled)
        if (sessionCount >= 2) {
          downloadNotificationHelper.postCompletedSummaryNotification(sessionCount, enabled)
        }
      },
      safPathValidator = {
        val status =
          downloadStorage.inspectDownloadPath(
            customTreeUriString = latestPreferences.customDownloadTreeUri,
            cachedLabel = latestPreferences.customDownloadTreeLabel,
          )
        status !is DownloadPathStatus.CustomSafError
      },
      safExportHandler = { localFile, task ->
        val status =
          downloadStorage.inspectDownloadPath(
            customTreeUriString = latestPreferences.customDownloadTreeUri,
            cachedLabel = latestPreferences.customDownloadTreeLabel,
          )
        if (status is DownloadPathStatus.CustomSafReady) {
          val result =
            downloadStorage.exportFileToSafTree(
              sourceFile = localFile,
              treeUri = status.treeUri,
              desiredDisplayName = localFile.name,
              mimeType = task.mimeType,
            )
          (result as? StorageOpResult.Ok)?.value
        } else {
          null
        }
      },
      deleteFileHandler = { location ->
        downloadStorage.deleteFile(location)
      },
      scope = appScope,
    ).also { engine ->
      appScope.launch {
        preferencesRepository.preferences.collect { prefs ->
          val prev = latestPreferences
          latestPreferences = prefs
          if (
            prev.allowMobileDataDownloads != prefs.allowMobileDataDownloads ||
              prev.maxConcurrentDownloads != prefs.maxConcurrentDownloads
          ) {
            engine.onPolicyOrNetworkChanged()
          }
        }
      }
      appScope.launch {
        networkPolicyMonitor.status
          .map { it.isConnected to it.isMetered }
          .distinctUntilChanged()
          .collect {
            engine.onPolicyOrNetworkChanged()
          }
      }
    }
  }

  /**
   * Called on app start: converts stale RUNNING rows to PAUSED (INTERRUPTED)
   * without auto-starting a foreground service.
   */
  fun initializeDownloadRecovery() {
    appScope.launch {
      networkPolicyMonitor.startObserving()
      downloadNotificationHelper.ensureChannels()
      downloadEngine.recoverStaleRunningTasks()
    }
    appScope.launch {
      while (true) {
        runCatching { vaultRepository.purgeExpiredTrash() }
        delay(6L * 60L * 60L * 1_000L)
      }
    }
  }

  val databaseName: String = BipSaveDatabase.DATABASE_NAME
  val databaseVersion: Int = BipSaveDatabase.DATABASE_VERSION
}
