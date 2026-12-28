package com.bipsave.app.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.bipsave.app.R
import com.bipsave.app.domain.model.PlaybackFitMode
import com.bipsave.app.domain.model.PlaybackSnapshot
import com.bipsave.app.domain.model.SampleMediaType
import com.bipsave.app.domain.model.TrackOption
import com.bipsave.app.domain.util.PlaybackMath

/**
 * Overflow options bottom sheet for S-04 Player.
 * Shows quality, caption, and audio-track controls ONLY when the current stream exposes them.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlayerOptionsSheet(
  snapshot: PlaybackSnapshot,
  onDismiss: () -> Unit,
  onSelectSpeed: (Float) -> Unit,
  onSelectFitMode: (PlaybackFitMode) -> Unit,
  onToggleLoop: () -> Unit,
  onSelectQuality: (TrackOption?) -> Unit,
  onSelectCaption: (TrackOption?) -> Unit,
  onSelectAudioTrack: (TrackOption?) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colorScheme = MaterialTheme.colorScheme

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = colorScheme.surface,
    modifier = Modifier.testTag("player_options_sheet"),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text(
        text = stringResource(R.string.player_options_title),
        style = MaterialTheme.typography.titleLarge,
        color = colorScheme.onSurface,
        modifier = Modifier.semantics { heading() },
      )

      // Speed selector (0.5x – 2.0x)
      Text(
        text = stringResource(R.string.player_speed_label),
        style = MaterialTheme.typography.titleSmall,
        color = colorScheme.onSurface,
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        PlaybackMath.SUPPORTED_SPEEDS.forEach { speed ->
          val label =
            if (speed == 1.0f) stringResource(R.string.player_speed_normal)
            else PlaybackMath.formatSpeedLabel(speed)
          FilterChip(
            selected = snapshot.playbackSpeed == speed,
            onClick = { onSelectSpeed(speed) },
            label = { Text(text = label) },
            modifier = Modifier.heightIn(min = 48.dp).testTag("player_speed_${speed}"),
          )
        }
      }

      if (snapshot.currentMedia?.mediaType != SampleMediaType.AUDIO) {
        HorizontalDivider(color = colorScheme.outlineVariant)
        Text(
          text = stringResource(R.string.player_fit_label),
          style = MaterialTheme.typography.titleSmall,
          color = colorScheme.onSurface,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf(
            PlaybackFitMode.FIT to R.string.player_fit_fit,
            PlaybackFitMode.FILL to R.string.player_fit_fill,
            PlaybackFitMode.ZOOM to R.string.player_fit_zoom,
          ).forEach { (mode, labelRes) ->
            FilterChip(
              selected = snapshot.fitMode == mode,
              onClick = { onSelectFitMode(mode) },
              label = { Text(text = stringResource(labelRes)) },
              modifier = Modifier.heightIn(min = 48.dp).testTag("player_fit_${mode.name.lowercase()}"),
            )
          }
        }
      }

      HorizontalDivider(color = colorScheme.outlineVariant)

      // Loop toggle
      Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = stringResource(R.string.player_loop_label),
          style = MaterialTheme.typography.bodyLarge,
          color = colorScheme.onSurface,
        )
        Switch(
          checked = snapshot.isLooping,
          onCheckedChange = { onToggleLoop() },
          modifier = Modifier.testTag("player_loop_switch"),
        )
      }

      // Quality tracks — shown ONLY if actually exposed by the active stream.
      if (snapshot.trackAvailability.hasQualities) {
        HorizontalDivider(color = colorScheme.outlineVariant)
        Text(
          text = stringResource(R.string.player_quality_label),
          style = MaterialTheme.typography.titleSmall,
          color = colorScheme.onSurface,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          val anyQualitySelected = snapshot.trackAvailability.qualityOptions.any { it.isSelected }
          FilterChip(
            selected = !anyQualitySelected,
            onClick = { onSelectQuality(null) },
            label = { Text(text = stringResource(R.string.player_quality_auto)) },
            modifier = Modifier.heightIn(min = 48.dp).testTag("player_quality_auto"),
          )
          snapshot.trackAvailability.qualityOptions.forEach { option ->
            FilterChip(
              selected = option.isSelected,
              onClick = { onSelectQuality(option) },
              label = { Text(text = option.label) },
              modifier = Modifier.heightIn(min = 48.dp).testTag("player_quality_${option.id}"),
            )
          }
        }
      }

      // Captions — shown ONLY if actually exposed by the active stream.
      if (snapshot.trackAvailability.hasCaptions) {
        HorizontalDivider(color = colorScheme.outlineVariant)
        Text(
          text = stringResource(R.string.player_captions_label),
          style = MaterialTheme.typography.titleSmall,
          color = colorScheme.onSurface,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          val anyCaptionSelected = snapshot.trackAvailability.captionOptions.any { it.isSelected }
          FilterChip(
            selected = !anyCaptionSelected,
            onClick = { onSelectCaption(null) },
            label = { Text(text = stringResource(R.string.player_captions_off)) },
            modifier = Modifier.heightIn(min = 48.dp).testTag("player_caption_off"),
          )
          snapshot.trackAvailability.captionOptions.forEach { option ->
            FilterChip(
              selected = option.isSelected,
              onClick = { onSelectCaption(option) },
              label = { Text(text = option.label) },
              modifier = Modifier.heightIn(min = 48.dp).testTag("player_caption_${option.id}"),
            )
          }
        }
      }

      // Audio tracks — shown ONLY when multiple selectable audio tracks exist.
      if (snapshot.trackAvailability.audioTrackOptions.size > 1) {
        HorizontalDivider(color = colorScheme.outlineVariant)
        Text(
          text = stringResource(R.string.player_audio_track_label),
          style = MaterialTheme.typography.titleSmall,
          color = colorScheme.onSurface,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          snapshot.trackAvailability.audioTrackOptions.forEach { option ->
            FilterChip(
              selected = option.isSelected,
              onClick = { onSelectAudioTrack(option) },
              label = { Text(text = option.label) },
              modifier = Modifier.heightIn(min = 48.dp).testTag("player_audio_${option.id}"),
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}
