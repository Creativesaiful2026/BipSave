package com.bipsave.app

import com.bipsave.app.data.repository.OwnMediaRepository
import com.bipsave.app.domain.model.PlaybackFitMode
import com.bipsave.app.domain.model.TrackOption
import com.bipsave.app.domain.util.PlaybackMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests for Phase 3 playback helpers and HTTPS-only sample repository filtering.
 */
class PlaybackMathTest {

  @Test
  fun `formatTime formats zero, seconds, minutes, and hours cleanly`() {
    assertEquals("0:00", PlaybackMath.formatTime(-500L))
    assertEquals("0:00", PlaybackMath.formatTime(0L))
    assertEquals("0:09", PlaybackMath.formatTime(9_400L))
    assertEquals("1:05", PlaybackMath.formatTime(65_000L))
    assertEquals("1:02:03", PlaybackMath.formatTime(3_723_000L))
  }

  @Test
  fun `clampSeekPosition and seekByDelta enforce zero and duration bounds`() {
    assertEquals(0L, PlaybackMath.clampSeekPosition(-10_000L, 60_000L))
    assertEquals(60_000L, PlaybackMath.clampSeekPosition(90_000L, 60_000L))
    assertEquals(25_000L, PlaybackMath.clampSeekPosition(25_000L, 60_000L))

    assertEquals(0L, PlaybackMath.seekByDelta(4_000L, -10_000L, 60_000L))
    assertEquals(60_000L, PlaybackMath.seekByDelta(55_000L, 10_000L, 60_000L))
    assertEquals(22_000L, PlaybackMath.seekByDelta(12_000L, 10_000L, 60_000L))
    assertEquals(10_000L, PlaybackMath.seekByDelta(0L, 10_000L, 0L))
  }

  @Test
  fun `normalizeSpeed and formatSpeedLabel snap safely to supported speeds`() {
    assertEquals(0.5f, PlaybackMath.normalizeSpeed(0.1f))
    assertEquals(2.0f, PlaybackMath.normalizeSpeed(5.0f))
    assertEquals(1.25f, PlaybackMath.normalizeSpeed(1.2f))
    assertEquals("1.0x", PlaybackMath.formatSpeedLabel(1.0f))
    assertEquals("2.0x", PlaybackMath.formatSpeedLabel(2.0f))
    assertEquals("1.25x", PlaybackMath.formatSpeedLabel(1.25f))
  }

  @Test
  fun `nextFitMode cycles FIT, FILL, ZOOM, FIT`() {
    assertEquals(PlaybackFitMode.FILL, PlaybackMath.nextFitMode(PlaybackFitMode.FIT))
    assertEquals(PlaybackFitMode.ZOOM, PlaybackMath.nextFitMode(PlaybackFitMode.FILL))
    assertEquals(PlaybackFitMode.FIT, PlaybackMath.nextFitMode(PlaybackFitMode.ZOOM))
  }

  @Test
  fun `clampPipAspectRatio guards invalid and extreme ratios`() {
    val (fallbackNum, fallbackDen) = PlaybackMath.clampPipAspectRatio(Float.NaN)
    assertEquals(1000, fallbackDen)
    assertTrue(fallbackNum in 1770..1785)

    val (minNum, _) = PlaybackMath.clampPipAspectRatio(0.05f)
    assertEquals(420, minNum)

    val (maxNum, _) = PlaybackMath.clampPipAspectRatio(9.0f)
    assertEquals(2380, maxNum)
  }

  @Test
  fun `buildTrackAvailability deduplicates and sorts video qualities descending`() {
    val availability =
      PlaybackMath.buildTrackAvailability(
        qualities =
          listOf(
            TrackOption("q1", "360p", 0, 0, false),
            TrackOption("q2", "720p", 0, 1, true),
            TrackOption("q3", "720p", 0, 2, false),
            TrackOption("q4", "1080p", 0, 3, false),
          ),
        captions = emptyList(),
        audioTracks = listOf(TrackOption("a1", "English", 1, 0, true)),
      )

    assertEquals(listOf("1080p", "720p", "360p"), availability.qualityOptions.map { it.label })
    assertTrue(availability.hasQualities)
    assertFalse(availability.hasCaptions)
    assertTrue(availability.hasAudioTracks)
  }

  @Test
  fun `OwnMediaRepository admits only HTTPS sample URLs and rejects unsafe schemes`() {
    val validRepo =
      OwnMediaRepository(
        sampleMp4Url = "https://example.org/demo.mp4",
        sampleMp3Url = "https://example.org/demo.mp3",
        sampleHlsUrl = "https://example.org/master.m3u8",
      )
    assertEquals(3, validRepo.getAllSamples().size)
    assertEquals(OwnMediaRepository.ID_SAMPLE_MP4, validRepo.findById(OwnMediaRepository.ID_SAMPLE_MP4)?.id)
    assertNull(validRepo.findById("non_existent"))

    val filteredRepo =
      OwnMediaRepository(
        sampleMp4Url = "http://insecure.example.org/demo.mp4",
        sampleMp3Url = "javascript:alert(1)",
        sampleHlsUrl = "https://example.org/safe.m3u8",
      )
    assertEquals(1, filteredRepo.getAllSamples().size)
    assertEquals(OwnMediaRepository.ID_SAMPLE_HLS, filteredRepo.getAllSamples().first().id)

    val resolvedAudio = validRepo.resolveForPreviewCard(cardId = "rain_audio_01")
    assertEquals(OwnMediaRepository.ID_SAMPLE_AUDIO, resolvedAudio.id)
  }
}
