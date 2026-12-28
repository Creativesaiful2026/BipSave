package com.bipsave.app.data.repository

import com.bipsave.app.BuildConfig
import com.bipsave.app.domain.model.FormatCategory
import com.bipsave.app.domain.model.FormatGroup
import com.bipsave.app.domain.model.FormatOption
import com.bipsave.app.domain.model.FormatResolveResult
import com.bipsave.app.domain.model.MediaRef
import com.bipsave.app.domain.model.ResolveError
import com.bipsave.app.domain.model.SampleMediaType
import com.bipsave.app.domain.repository.FormatResolver
import com.bipsave.app.domain.repository.SampleLinkManifestRepository
import com.bipsave.app.domain.util.UrlValidator
import java.net.URI

/**
 * Phase 4 [FormatResolver] strictly limited to owned/authorised items present in
 * [OwnMediaRepository] or [SampleLinkManifestRepository].
 *
 * Returns only formats physically backed by the owned test URLs — never scrapes or extracts
 * third-party sites and never fabricates unavailable quality tiers or conversions.
 */
class AuthorisedSampleFormatResolver(
  private val ownMediaRepository: OwnMediaRepository,
  private val manifestRepository: SampleLinkManifestRepository,
  private val isDebugBuild: Boolean = BuildConfig.DEBUG,
  private val isNetworkAvailable: () -> Boolean = { true },
  private val extraSampleFormats: Map<String, List<FormatGroup>> = emptyMap(),
) : FormatResolver {

  override suspend fun resolve(mediaRef: MediaRef): FormatResolveResult {
    if (mediaRef.isLive) {
      return FormatResolveResult.Failure(ResolveError.LiveNotSupported)
    }
    if (mediaRef.isTorrent || mediaRef.sourceUrl.startsWith("magnet:", ignoreCase = true)) {
      return FormatResolveResult.Failure(ResolveError.TorrentNotSupported)
    }
    if (!isNetworkAvailable()) {
      return FormatResolveResult.Failure(ResolveError.NetworkUnavailable)
    }

    // 1. Optional test/manifest override groups for verifying multi-format and "More formats" UX.
    extraSampleFormats[mediaRef.id]?.let { groups ->
      val validGroups = groups.filter { it.options.isNotEmpty() }
      if (validGroups.isNotEmpty()) {
        return FormatResolveResult.Success(validGroups)
      }
    }

    // 2. Match directly against owned BuildConfig sample catalog.
    val ownItem =
      ownMediaRepository.findById(mediaRef.id)
        ?: ownMediaRepository.getAllSamples().firstOrNull {
          mediaRef.sourceUrl.isNotBlank() &&
            UrlValidator.canonicalKey(it.url) == UrlValidator.canonicalKey(mediaRef.sourceUrl)
        }

    if (ownItem != null) {
      if (!isAllowedDownloadUrl(ownItem.url, isDebugBuild)) {
        return FormatResolveResult.Failure(
          ResolveError.UnsupportedLink("Only HTTPS sample URLs are allowed."),
        )
      }
      val group =
        when (ownItem.mediaType) {
          SampleMediaType.VIDEO_MP4 ->
            FormatGroup(
              category = FormatCategory.VIDEO,
              options =
                listOf(
                  FormatOption(
                    id = "${ownItem.id}_mp4_source",
                    label = "MP4 (Source)",
                    container = "MP4",
                    mimeType = ownItem.mimeType,
                    qualityLabel = "Source stream",
                    requiresConversion = false,
                    sourceUrlRef = ownItem.url,
                    isPrimary = true,
                  ),
                ),
            )
          SampleMediaType.AUDIO ->
            FormatGroup(
              category = FormatCategory.AUDIO,
              options =
                listOf(
                  FormatOption(
                    id = "${ownItem.id}_mp3_source",
                    label = "MP3 (Source)",
                    container = "MP3",
                    mimeType = ownItem.mimeType,
                    qualityLabel = "Source audio",
                    requiresConversion = false,
                    sourceUrlRef = ownItem.url,
                    isPrimary = true,
                  ),
                ),
            )
          SampleMediaType.VIDEO_HLS ->
            return FormatResolveResult.Failure(
              ResolveError.UnsupportedLink(
                "HLS streams play in-app only; direct file download is not supported in this phase.",
              ),
            )
        }
      return FormatResolveResult.Success(listOf(group))
    }

    // 3. Match against local sample-link manifest entries and bind honestly to owned demo URL.
    val manifestMatch =
      if (mediaRef.sourceUrl.isNotBlank()) manifestRepository.matchUrl(mediaRef.sourceUrl) else null
    if (manifestMatch != null) {
      val mapped =
        ownMediaRepository.resolveForPreviewCard(
          cardId = manifestMatch.title,
          isAudioHint =
            manifestMatch.title.contains("acoustic", ignoreCase = true) ||
              manifestMatch.title.contains("audio", ignoreCase = true),
        )
      return resolve(
        MediaRef(
          id = mapped.id,
          title = manifestMatch.title,
          durationLabel = manifestMatch.durationLabel,
          durationMs = mapped.durationHintMs,
          sourceLabel = manifestMatch.sourceLabel,
          sourceUrl = mapped.url,
          artworkTone = mediaRef.artworkTone,
        ),
      )
    }

    // 4. Reject all arbitrary third-party links honestly without scraping or crashing.
    return FormatResolveResult.Failure(
      ResolveError.UnsupportedLink(
        "Link is not in the authorised sample manifest.",
      ),
    )
  }

  companion object {
    private val DEBUG_LOCAL_HOSTS = setOf("localhost", "127.0.0.1", "10.0.2.2")

    /**
     * Permits HTTPS URLs strictly; allows plain HTTP only for loopback test hosts in debug builds.
     */
    fun isAllowedDownloadUrl(rawUrl: String, isDebugBuild: Boolean): Boolean {
      val trimmed = rawUrl.trim()
      if (trimmed.isEmpty()) return false
      return runCatching {
        val uri = URI(trimmed)
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host?.lowercase() ?: return false
        when (scheme) {
          "https" -> host.isNotBlank()
          "http" -> isDebugBuild && host in DEBUG_LOCAL_HOSTS
          else -> false
        }
      }.getOrDefault(false)
    }
  }
}
