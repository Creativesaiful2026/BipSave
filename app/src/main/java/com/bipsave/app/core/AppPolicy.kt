package com.bipsave.app.core

import com.bipsave.app.BuildConfig

/**
 * Locked product identity and policy constants for BipSave.
 * Values mirror AI_STUDIO_BUILD_GUIDE.md §0.4, §0.5, and Appendix P §P.2.
 */
object AppPolicy {
  const val APP_NAME: String = "BipSave"
  const val PACKAGE_ID: String = "com.bipsave.app"
  const val IS_AD_FREE: Boolean = true
  const val DEFAULT_LOCAL_PROFILE_SIGNED_IN: Boolean = true
  const val BUILD_TRACK: String = BuildConfig.BUILD_TRACK
  const val VERSION_NAME: String = BuildConfig.VERSION_NAME
  const val VERSION_CODE: Int = BuildConfig.VERSION_CODE
}
