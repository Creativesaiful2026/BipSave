package com.bipsave.app.browser

import android.content.Context
import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Build
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.bipsave.app.domain.model.WebNavigationDecision
import com.bipsave.app.domain.util.BrowserUrlPolicy

/**
 * Callbacks bridging hardened WebView events into BrowserViewModel without leaking Context.
 */
interface BrowserWebCallbacks {
  fun onPageStarted(tabId: String, url: String)

  fun onPageFinished(
    tabId: String,
    url: String,
    title: String,
    canGoBack: Boolean,
    canGoForward: Boolean,
  )

  fun onProgressChanged(tabId: String, progress: Int, canGoBack: Boolean, canGoForward: Boolean)

  fun onTitleReceived(tabId: String, title: String)

  fun onMainFrameError(tabId: String, description: String, isSslError: Boolean)

  fun onBlockedScheme(tabId: String, scheme: String)

  fun onExternalSchemePrompt(tabId: String, scheme: String, uri: String)

  fun onRendererCrashed(tabId: String)
}

class BipSaveWebViewClient(
  private val tabId: String,
  private val callbacks: BrowserWebCallbacks,
) : WebViewClient() {

  override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
    val rawUrl = request?.url?.toString() ?: return true
    return handleUrlDecision(rawUrl)
  }

  @Suppress("DEPRECATION")
  @Deprecated("Fallback for older WebView callbacks")
  override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
    return handleUrlDecision(url.orEmpty())
  }

  private fun handleUrlDecision(rawUrl: String): Boolean {
    return when (val decision = BrowserUrlPolicy.classifyNavigationUrl(rawUrl)) {
      WebNavigationDecision.AllowInWebView -> false
      is WebNavigationDecision.PromptExternalApp -> {
        callbacks.onExternalSchemePrompt(tabId, decision.scheme, decision.uri)
        true
      }
      is WebNavigationDecision.BlockUnsupportedScheme -> {
        callbacks.onBlockedScheme(tabId, decision.scheme)
        true
      }
    }
  }

  override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
    super.onPageStarted(view, url, favicon)
    val safeUrl = url.orEmpty()
    if (safeUrl.isNotBlank() && BrowserUrlPolicy.isHttpOrHttps(safeUrl)) {
      callbacks.onPageStarted(tabId, safeUrl)
    }
  }

  override fun onPageFinished(view: WebView?, url: String?) {
    super.onPageFinished(view, url)
    val safeUrl = url.orEmpty()
    if (safeUrl.isNotBlank() && BrowserUrlPolicy.isHttpOrHttps(safeUrl)) {
      callbacks.onPageFinished(
        tabId = tabId,
        url = safeUrl,
        title = view?.title.orEmpty(),
        canGoBack = view?.canGoBack() ?: false,
        canGoForward = view?.canGoForward() ?: false,
      )
    }
  }

  override fun onReceivedError(
    view: WebView?,
    request: WebResourceRequest?,
    error: WebResourceError?,
  ) {
    super.onReceivedError(view, request, error)
    if (request?.isForMainFrame == true) {
      val reason = error?.description?.toString()?.takeIf { it.isNotBlank() } ?: "ERR_LOAD_FAILED"
      callbacks.onMainFrameError(tabId = tabId, description = reason, isSslError = false)
    }
  }

  override fun onReceivedSslError(
    view: WebView?,
    handler: SslErrorHandler?,
    error: SslError?,
  ) {
    // NEVER bypass SSL errors silently.
    handler?.cancel()
    callbacks.onMainFrameError(
      tabId = tabId,
      description = "SSL_ERROR_${error?.primaryError ?: -1}",
      isSslError = true,
    )
  }

  override fun onRenderProcessGone(
    view: WebView?,
    detail: RenderProcessGoneDetail?,
  ): Boolean {
    // Handle renderer crash gracefully instead of crashing the app.
    callbacks.onRendererCrashed(tabId)
    return true
  }
}

class BipSaveWebChromeClient(
  private val tabId: String,
  private val callbacks: BrowserWebCallbacks,
) : WebChromeClient() {

  override fun onProgressChanged(view: WebView?, newProgress: Int) {
    super.onProgressChanged(view, newProgress)
    callbacks.onProgressChanged(
      tabId = tabId,
      progress = newProgress.coerceIn(0, 100),
      canGoBack = view?.canGoBack() ?: false,
      canGoForward = view?.canGoForward() ?: false,
    )
  }

  override fun onReceivedTitle(view: WebView?, title: String?) {
    super.onReceivedTitle(view, title)
    val cleanTitle = title?.trim().orEmpty()
    if (cleanTitle.isNotEmpty() && !cleanTitle.equals("about:blank", ignoreCase = true)) {
      callbacks.onTitleReceived(tabId, cleanTitle)
    }
  }
}

/**
 * Maintains exactly one reusable WebView instance per open tab and guarantees proper
 * stopLoading / detach / incognito wipe / destroy when tabs close or the host disposes.
 */
class WebViewPool {
  private val webViews = mutableMapOf<String, WebView>()
  private val incognitoFlags = mutableMapOf<String, Boolean>()

  var isWebViewAvailable: Boolean = true
    private set

  fun getOrCreate(
    context: Context,
    tabId: String,
    isIncognito: Boolean,
    callbacks: BrowserWebCallbacks,
  ): WebView? {
    if (!isWebViewAvailable) return null
    webViews[tabId]?.let { existing -> return existing }

    return runCatching {
      WebView(context).apply {
        SafeWebViewConfigurator.apply(this, isIncognito = isIncognito)
        webViewClient = BipSaveWebViewClient(tabId = tabId, callbacks = callbacks)
        webChromeClient = BipSaveWebChromeClient(tabId = tabId, callbacks = callbacks)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          importantForAutofill = if (isIncognito) {
            WebView.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
          } else {
            WebView.IMPORTANT_FOR_AUTOFILL_AUTO
          }
        }
      }
    }.onSuccess { created ->
      webViews[tabId] = created
      incognitoFlags[tabId] = isIncognito
    }.onFailure {
      isWebViewAvailable = false
    }.getOrNull()
  }

  fun get(tabId: String): WebView? = webViews[tabId]

  fun destroyTab(tabId: String) {
    val webView = webViews.remove(tabId) ?: return
    val wasIncognito = incognitoFlags.remove(tabId) ?: false
    runCatching {
      (webView.parent as? android.view.ViewGroup)?.removeView(webView)
      webView.stopLoading()
      webView.webChromeClient = null
      webView.webViewClient = WebViewClient()
      if (wasIncognito) {
        SafeWebViewConfigurator.wipeIncognitoWebView(webView)
      }
      webView.destroy()
    }
  }

  fun destroyAllIncognito() {
    val incognitoIds = incognitoFlags.filterValues { it }.keys.toList()
    incognitoIds.forEach { destroyTab(it) }
    SafeWebViewConfigurator.clearIncognitoSessionCookies()
  }

  fun destroyAll() {
    val allIds = webViews.keys.toList()
    val hadIncognito = incognitoFlags.values.any { it }
    allIds.forEach { destroyTab(it) }
    if (hadIncognito) {
      SafeWebViewConfigurator.clearIncognitoSessionCookies()
    }
  }
}
