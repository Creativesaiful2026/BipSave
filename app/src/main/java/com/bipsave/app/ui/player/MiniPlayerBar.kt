package com.bipsave.app.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bipsave.app.R
import com.bipsave.app.domain.model.PlaybackSnapshot
import com.bipsave.app.domain.model.SampleMediaType

/**
 * Compact mini player bar (F8.4) displayed directly above bottom navigation while a single
 * [com.bipsave.app.player.PlayerSessionManager] session is active.
 * Omits next/previous buttons honestly because no multi-item playback queue exists.
 */
@Composable
fun MiniPlayerBar(
  snapshot: PlaybackSnapshot,
  onExpandPlayer: () -> Unit,
  onTogglePlayPause: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val media = snapshot.currentMedia ?: return
  val colorScheme = MaterialTheme.colorScheme
  val isAudio = media.mediaType == SampleMediaType.AUDIO

  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp, vertical = 4.dp)
        .testTag("mini_player_bar")
        .clickable(onClick = onExpandPlayer),
    shape = RoundedCornerShape(16.dp),
    color = colorScheme.surfaceVariant,
    border = BorderStroke(1.dp, colorScheme.outlineVariant),
    tonalElevation = 2.dp,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier =
          Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = if (isAudio) Icons.Outlined.AudioFile else Icons.Outlined.VideoFile,
          contentDescription = null,
          tint = colorScheme.onPrimaryContainer,
          modifier = Modifier.size(22.dp),
        )
      }

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = media.title,
          style = MaterialTheme.typography.labelLarge,
          color = colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.testTag("mini_player_title"),
        )
        Text(
          text =
            when {
              snapshot.errorMessage != null -> stringResource(R.string.mini_player_error_status)
              snapshot.isBuffering -> stringResource(R.string.player_buffering)
              snapshot.isPlaying -> stringResource(R.string.mini_player_playing_status)
              else -> stringResource(R.string.mini_player_paused_status)
            },
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      IconButton(
        onClick = onTogglePlayPause,
        modifier = Modifier.testTag("mini_player_toggle_play"),
      ) {
        Icon(
          imageVector = if (snapshot.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
          contentDescription =
            stringResource(
              if (snapshot.isPlaying) R.string.player_pause_description else R.string.player_play_description,
            ),
          tint = colorScheme.onSurface,
        )
      }

      IconButton(
        onClick = onClose,
        modifier = Modifier.testTag("mini_player_close"),
      ) {
        Icon(
          imageVector = Icons.Outlined.Close,
          contentDescription = stringResource(R.string.player_close_description),
          tint = colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}
