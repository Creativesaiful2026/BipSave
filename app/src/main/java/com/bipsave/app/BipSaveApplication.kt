package com.bipsave.app

import android.app.Application
import android.os.StrictMode
import com.bipsave.app.core.AppContainer

/**
 * Minimal Application entry point holding the lazy [AppContainer].
 * No blocking I/O or third-party SDK initialization occurs here.
 */
class BipSaveApplication : Application() {
  val container: AppContainer by lazy { AppContainer(this) }

  override fun onCreate() {
    super.onCreate()
    if (BuildConfig.DEBUG) {
      StrictMode.setThreadPolicy(
        StrictMode.ThreadPolicy.Builder()
          .detectNetwork()
          .penaltyLog()
          .build(),
      )
      StrictMode.setVmPolicy(
        StrictMode.VmPolicy.Builder()
          .detectLeakedClosableObjects()
          .detectLeakedSqlLiteObjects()
          .penaltyLog()
          .build(),
      )
    }
    container.initializeDownloadRecovery()
  }
}
