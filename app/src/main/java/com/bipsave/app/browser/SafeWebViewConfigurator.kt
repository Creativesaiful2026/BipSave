package com.bipsave.app.browser

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import com.bipsave.app.BuildConfig

/**
 * Applies Phase 2 security hardening to every WebView instance.
 * - No @JavascriptInterface bridge is registered anywhere in Phase 2.
 * - No file:// or content:// access, no universal access from file URLs, no mixed content.
 * - Safe Browsing enabled; remote WebView debugging disabled in release builds.
 */
object SafeWebViewConfigurator {

  @SuppressLint("SetJavaScriptEnabled")
  fun apply(webView: WebView, isIncognito: Boolean) {
    WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)

    webView.settings.apply {
      // JavaScript allowed for authorised HTTPS pages; zero arbitrary JS bridge exposed.
      javaScriptEnabled = true
      javaScriptCanOpenWindowsAutomatically = false
      setSupportMultipleWindows(false)

      // Strict file/content isolation.
      allowFileAccess = false
      allowContentAccess = false
      @Suppress("DEPRECATION")
      allowFileAccessFromFileURLs = false
      @Suppress("DEPRECATION")
      allowUniversalAccessFromFileURLs = false

      // Security & privacy hardening.
      mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
      safeBrowsingEnabled = true
      databaseEnabled = false
      domStorageEnabled = !isIncognito
      cacheMode = if (isIncognito) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
      @Suppress("DEPRECATION")
      saveFormData = false
      setGeolocationEnabled(false)

      // Standard mobile rendering & zoom.
      loadWithOverviewMode = true
      useWideViewPort = true
      builtInZoomControls = true
      displayZoomControls = false
    }
  }

  /**
   * Clears transient state on an incognito WebView instance before destroying it.
   * When the last incognito tab closes, [clearIncognitoSessionCookies] also drops session cookies.
   */
  fun wipeIncognitoWebView(webView: WebView) {
    runCatching {
      webView.stopLoading()
      webView.clearHistory()
      webView.clearFormData()
      webView.clearCache(true)
    }
  }

  fun clearIncognitoSessionCookies() {
    runCatching {
      val manager = CookieManager.getInstance()
      manager.removeSessionCookies(null)
      manager.flush()
    }
  }
}
