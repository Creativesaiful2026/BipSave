package com.bipsave.app.download

import com.bipsave.app.BuildConfig
import com.bipsave.app.data.repository.AuthorisedSampleFormatResolver
import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * Configures OkHttp for Phase 5 direct HTTP(S) downloads:
 * - No URL/token logging interceptor in release or debug.
 * - Strict connect/read timeouts; no artificial total callTimeout so large files don't abort.
 * - Manual safe redirect handling (`http`/`https` only, max 5 hops, HTTPS-only in release).
 * - Own app `User-Agent`.
 */
object DownloadHttpClientFactory {
  const val MAX_REDIRECT_HOPS = 5
  const val CONNECT_TIMEOUT_SECONDS = 15L
  const val READ_TIMEOUT_SECONDS = 30L

  val userAgent: String
    get() = "BipSave/${BuildConfig.VERSION_NAME} (Android)"

  fun createClient(): OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
      .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
      .writeTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
      .followRedirects(false)
      .followSslRedirects(false)
      .retryOnConnectionFailure(false) // Engine manages bounded retry/backoff explicitly.
      .build()

  /**
   * Executes a GET request while safely resolving up to [MAX_REDIRECT_HOPS] redirects.
   * Rejects disallowed schemes and plain HTTP hosts (except loopback in debug builds).
   */
  fun executeWithSafeRedirects(
    client: OkHttpClient,
    initialUrl: String,
    rangeHeader: String?,
    isDebugBuild: Boolean,
    onCallCreated: (okhttp3.Call) -> Unit = {},
  ): RedirectResult {
    var currentUrl = initialUrl.trim()
    var hops = 0

    while (true) {
      if (!AuthorisedSampleFormatResolver.isAllowedDownloadUrl(currentUrl, isDebugBuild)) {
        return RedirectResult.InvalidUrl
      }

      val requestBuilder =
        Request.Builder()
          .url(currentUrl)
          .header("User-Agent", userAgent)
          .header("Accept-Encoding", "identity") // Preserve exact byte offsets for Range resume.
      if (!rangeHeader.isNullOrBlank()) {
        requestBuilder.header("Range", rangeHeader)
      }

      val call = client.newCall(requestBuilder.build())
      onCallCreated(call)
      val response = call.execute()
      if (isRedirectCode(response.code)) {
        val location = response.header("Location")
        val resolved =
          if (!location.isNullOrBlank()) {
            response.request.url.resolve(location)?.toString()
          } else {
            null
          }
        response.close()
        if (resolved.isNullOrBlank()) {
          return RedirectResult.InvalidUrl
        }
        hops++
        if (hops > MAX_REDIRECT_HOPS) {
          return RedirectResult.TooManyRedirects
        }
        currentUrl = resolved
        continue
      }
      return RedirectResult.Success(response)
    }
  }

  private fun isRedirectCode(code: Int): Boolean =
    code == 301 || code == 302 || code == 303 || code == 307 || code == 308

  sealed interface RedirectResult {
    data class Success(val response: Response) : RedirectResult

    data object InvalidUrl : RedirectResult

    data object TooManyRedirects : RedirectResult
  }

  /**
   * Throws [IOException] if an unexpected call failure occurs while building the request.
   */
  fun isCancellationException(error: Throwable): Boolean =
    error is kotlinx.coroutines.CancellationException ||
      (error is IOException && error.message.equals("Canceled", ignoreCase = true))
}
