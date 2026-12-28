package com.bipsave.app.data.repository

import com.bipsave.app.BuildConfig
import com.bipsave.app.domain.model.OwnMediaItem
import com.bipsave.app.domain.model.PlaceholderTone
import com.bipsave.app.domain.model.SampleMediaType
import com.bipsave.app.domain.util.BrowserUrlPolicy

/**
 * Provides strictly owned/authorised public sample HTTPS media URLs from non-secret BuildConfig.
 * Never scrapes or extracts URLs from any third-party platform.
 */
class OwnMediaRepository(
  private val sampleMp4Url: String = BuildConfig.SAMPLE_MP4_URL,
  private val sampleMp3Url: String = BuildConfig.SAMPLE_MP3_URL,
  private val sampleHlsUrl: String = BuildConfig.SAMPLE_HLS_URL,
) {
  private val catalog: List<OwnMediaItem> by lazy {
    listOf(
      OwnMediaItem(
        id = ID_SAMPLE_MP4,
        title = "Sample MP4 Demo",
        creator = "BipSave Sample Catalog",
        shortDescription =
          "Authorised HTTPS MP4 sample stream to verify 16:9 playback, double-tap seek, speed, fit mode, loop, and Picture-in-Picture.",
        url = sampleMp4Url,
        mimeType = "video/mp4",
        mediaType = SampleMediaType.VIDEO_MP4,
        durationHintMs = 15_000L,
        artworkTone = PlaceholderTone.TEAL,
      ),
      OwnMediaItem(
        id = ID_SAMPLE_AUDIO,
        title = "Sample Audio Track",
        creator = "BipSave Audio Lab",
        shortDescription =
          "Authorised HTTPS MP3 audio sample to verify background MediaSessionService, lock-screen controls, audio focus, and headphone unplug pause.",
        url = sampleMp3Url,
        mimeType = "audio/mpeg",
        mediaType = SampleMediaType.AUDIO,
        durationHintMs = 90_000L,
        artworkTone = PlaceholderTone.AMBER,
      ),
      OwnMediaItem(
        id = ID_SAMPLE_HLS,
        title = "Adaptive HLS Demo",
        creator = "BipSave Streaming Lab",
        shortDescription =
          "Authorised HTTPS adaptive HLS stream (multi-bitrate, captions, and audio tracks when exposed by the stream).",
        url = sampleHlsUrl,
        mimeType = "application/x-mpegURL",
        mediaType = SampleMediaType.VIDEO_HLS,
        durationHintMs = 1_800_000L,
        artworkTone = PlaceholderTone.TERRACOTTA,
      ),
    ).filter { BrowserUrlPolicy.isHttpOrHttps(it.url) && it.url.startsWith("https://") }
  }

  fun getAllSamples(): List<OwnMediaItem> = catalog

  fun findById(id: String?): OwnMediaItem? {
    if (id.isNullOrBlank()) return null
    return catalog.firstOrNull { it.id == id }
  }

  /**
   * Maps Phase 1 offline feed/search card IDs deterministically to an authorised Phase 3 sample.
   */
  fun resolveForPreviewCard(cardId: String?, isAudioHint: Boolean = false): OwnMediaItem {
    findById(cardId)?.let { return it }
    if (isAudioHint) return catalog.firstOrNull { it.id == ID_SAMPLE_AUDIO } ?: catalog.first()
    return when {
      cardId == null -> catalog.first()
      cardId.contains("audio", ignoreCase = true) ||
        cardId.contains("music", ignoreCase = true) ||
        cardId.contains("rain", ignoreCase = true) ||
        cardId.contains("acoustic", ignoreCase = true) ->
        catalog.firstOrNull { it.id == ID_SAMPLE_AUDIO } ?: catalog.first()
      cardId.hashCode().mod(3) == 1 ->
        catalog.firstOrNull { it.id == ID_SAMPLE_HLS } ?: catalog.first()
      else -> catalog.first()
    }
  }

  companion object {
    const val ID_SAMPLE_MP4 = "sample_mp4_demo"
    const val ID_SAMPLE_AUDIO = "sample_audio_mp3"
    const val ID_SAMPLE_HLS = "sample_hls_demo"
  }
}
