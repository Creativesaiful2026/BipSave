package com.bipsave.app.data.repository

import com.bipsave.app.domain.model.SampleManifestEntry
import com.bipsave.app.domain.repository.SampleLinkManifestRepository
import com.bipsave.app.domain.util.UrlValidator

/**
 * Local sample-link manifest for Phase 1 paste-link testing.
 * Performs no network requests, no format extraction, and no downloads.
 */
class LocalSampleManifestRepository(
  private val entries: List<SampleManifestEntry> = defaultSamples,
) : SampleLinkManifestRepository {

  private val indexedByKey: Map<String, SampleManifestEntry> =
    entries.associateBy { UrlValidator.canonicalKey(it.url) }

  override fun matchUrl(url: String): SampleManifestEntry? {
    val key = UrlValidator.canonicalKey(url)
    return indexedByKey[key]
  }

  override fun allSamples(): List<SampleManifestEntry> = entries

  companion object {
    val defaultSamples: List<SampleManifestEntry> =
      listOf(
        SampleManifestEntry(
          url = "https://sample.bipsave.local/media/coastal-walk",
          title = "Morning Coastal Walk (Sample)",
          sourceLabel = "Local Sample Manifest",
          durationLabel = "04:18",
          formatSummary = "Sample entry — format selection starts in Phase 4",
        ),
        SampleManifestEntry(
          url = "https://example.org/videos/calm-rain.mp4",
          title = "Steady Monsoon Rain (Sample)",
          sourceLabel = "Local Sample Manifest",
          durationLabel = "12:00",
          formatSummary = "Sample entry — format selection starts in Phase 4",
        ),
        SampleManifestEntry(
          url = "https://example.com/demo/acoustic-session",
          title = "Acoustic Guitar Warmup (Sample)",
          sourceLabel = "Local Sample Manifest",
          durationLabel = "06:42",
          formatSummary = "Sample entry — format selection starts in Phase 4",
        ),
      )
  }
}
