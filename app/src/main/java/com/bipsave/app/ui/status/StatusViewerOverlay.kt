package com.bipsave.app.ui.status

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.bipsave.app.R
import com.bipsave.app.domain.status.StatusMediaItem
import com.bipsave.app.domain.status.StatusMediaType
import com.bipsave.app.status.StatusSaverRepository
import kotlinx.coroutines.delay

/**
 * Full-screen swipeable status viewer (S-16).
 * - Image mode: bounded-memory bitmap with pinch-to-zoom (1x..4x).
 * - Video mode: local ExoPlayer active strictly for the visible page; pauses main app player first,
 *   stops on background (ON_STOP), and releases completely on page swipe or exit.
 * - Handles missing/revoked/corrupt media without crashing.
 */
@Composable
fun StatusViewerOverlay(
  items: List<StatusMediaItem>,
  initialIndex: Int,
  savedKeys: Set<String>,
  savingItemIds: Set<String>,
  repository: StatusSaverRepository,
  onPauseMainPlayer: () -> Unit,
  onSaveItem: (StatusMediaItem) -> Unit,
  onClose: () -> Unit,
) {
  BackHandler { onClose() }
  val safeInitial = initialIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
  val pagerState = rememberPagerState(initialPage = safeInitial, pageCount = { items.size })
  val currentItem = items.getOrNull(pagerState.currentPage)

  Surface(
    modifier = Modifier.fillMaxSize().testTag("status_viewer_overlay"),
    color = Color.Black,
    contentColor = Color.White,
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
      ) { page ->
        val item = items[page]
        val isActivePage = page == pagerState.currentPage
        if (item.mediaType == StatusMediaType.IMAGE) {
          StatusImagePage(item = item, repository = repository)
        } else {
          StatusVideoPage(
            item = item,
            isActivePage = isActivePage,
            onPauseMainPlayer = onPauseMainPlayer,
          )
        }
      }

      // Top overlay bar
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.55f))
            .padding(horizontal = 4.dp, vertical = 8.dp)
            .align(Alignment.TopCenter),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onClose,
          modifier = Modifier.testTag("status_viewer_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
            contentDescription = stringResource(R.string.vault_cd_back),
            tint = Color.White,
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = currentItem?.displayName.orEmpty(),
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${pagerState.currentPage + 1} / ${items.size}",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.78f),
          )
        }
        if (currentItem != null) {
          val isSaved = currentItem.uriString in savedKeys
          val isSaving = currentItem.id in savingItemIds
          IconButton(
            onClick = { onSaveItem(currentItem) },
            enabled = !isSaving,
            modifier = Modifier.testTag("status_viewer_save_button"),
          ) {
            when {
              isSaving -> CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
              isSaved -> Icon(Icons.Outlined.CheckCircle, contentDescription = stringResource(R.string.status_saved_badge), tint = Color(0xFF4ADE80))
              else -> Icon(Icons.Outlined.Download, contentDescription = stringResource(R.string.status_action_save), tint = Color.White)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StatusImagePage(
  item: StatusMediaItem,
  repository: StatusSaverRepository,
) {
  var bitmap by remember(item.uriString) { mutableStateOf<Bitmap?>(null) }
  var loadFinished by remember(item.uriString) { mutableStateOf(false) }
  var scale by remember(item.uriString) { mutableFloatStateOf(1f) }
  var offset by remember(item.uriString) { mutableStateOf(Offset.Zero) }

  LaunchedEffect(item.uriString) {
    loadFinished = false
    bitmap = repository.loadFullImage(item.uriString, maxSizePx = 1600)
    loadFinished = true
  }

  DisposableEffect(item.uriString) {
    onDispose {
      bitmap?.let { if (!it.isRecycled) it.recycle() }
      bitmap = null
    }
  }

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .pointerInput(item.uriString) {
          detectTransformGestures { _, pan, zoom, _ ->
            val newScale = (scale * zoom).coerceIn(1f, 4f)
            scale = newScale
            offset = if (newScale > 1f) offset + pan else Offset.Zero
          }
        },
    contentAlignment = Alignment.Center,
  ) {
    val bmp = bitmap
    when {
      !loadFinished -> CircularProgressIndicator(color = Color.White)
      bmp == null || bmp.isRecycled -> StatusUnavailablePlaceholder()
      else -> {
        Image(
          bitmap = bmp.asImageBitmap(),
          contentDescription = item.displayName,
          contentScale = ContentScale.Fit,
          modifier =
            Modifier
              .fillMaxSize()
              .graphicsLayer(
                scaleX = scale,
                scaleY = scale,
                translationX = offset.x,
                translationY = offset.y,
              ),
        )
      }
    }
  }
}

@Composable
private fun StatusVideoPage(
  item: StatusMediaItem,
  isActivePage: Boolean,
  onPauseMainPlayer: () -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  var isPlaying by remember(item.uriString) { mutableStateOf(false) }
  var positionMs by remember(item.uriString) { mutableLongStateOf(0L) }
  var durationMs by remember(item.uriString) { mutableLongStateOf(0L) }
  var hasError by remember(item.uriString) { mutableStateOf(false) }

  val exoPlayer =
    remember(item.uriString, isActivePage) {
      if (!isActivePage) {
        null
      } else {
        onPauseMainPlayer()
        runCatching {
          ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.parse(item.uriString)))
            prepare()
            playWhenReady = true
          }
        }.getOrNull()
      }
    }

  DisposableEffect(exoPlayer, lifecycleOwner) {
    if (exoPlayer == null) {
      onDispose {}
    } else {
      val listener =
        object : Player.Listener {
          override fun onIsPlayingChanged(playing: Boolean) {
            isPlaying = playing
          }

          override fun onPlaybackStateChanged(playbackState: Int) {
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
          }

          override fun onPlayerError(error: PlaybackException) {
            hasError = true
          }
        }
      exoPlayer.addListener(listener)

      val lifecycleObserver =
        LifecycleEventObserver { _, event ->
          if (event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_PAUSE) {
            exoPlayer.pause()
          }
        }
      lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

      onDispose {
        lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
        exoPlayer.removeListener(listener)
        exoPlayer.stop()
        exoPlayer.release()
      }
    }
  }

  LaunchedEffect(exoPlayer, isPlaying) {
    while (exoPlayer != null) {
      positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
      durationMs = exoPlayer.duration.coerceAtLeast(0L)
      delay(300L)
    }
  }

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    when {
      !isActivePage -> Spacer(modifier = Modifier.fillMaxSize())
      hasError || exoPlayer == null -> StatusUnavailablePlaceholder()
      else -> {
        AndroidView(
          factory = { ctx ->
            PlayerView(ctx).apply {
              useController = false
              player = exoPlayer
            }
          },
          update = { it.player = exoPlayer },
          modifier = Modifier.fillMaxSize(),
        )

        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .align(Alignment.BottomCenter)
              .background(Color.Black.copy(alpha = 0.6f))
              .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
          val maxDur = durationMs.coerceAtLeast(1L).toFloat()
          Slider(
            value = positionMs.coerceIn(0L, maxDur.toLong()).toFloat(),
            onValueChange = { value ->
              exoPlayer.seekTo(value.toLong())
              positionMs = value.toLong()
            },
            valueRange = 0f..maxDur,
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            IconButton(
              onClick = {
                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
              },
              modifier = Modifier.testTag("status_viewer_play_pause"),
            ) {
              Icon(
                imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                contentDescription = stringResource(if (isPlaying) R.string.player_pause_description else R.string.player_play_description),
                tint = Color.White,
              )
            }
            Text(
              text = "${formatDuration(positionMs)} / ${formatDuration(durationMs)}",
              style = MaterialTheme.typography.labelMedium,
              color = Color.White,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun StatusUnavailablePlaceholder() {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = Modifier.padding(24.dp),
  ) {
    Icon(
      imageVector = Icons.Outlined.BrokenImage,
      contentDescription = null,
      tint = Color.White.copy(alpha = 0.7f),
      modifier = Modifier.size(48.dp),
    )
    Text(
      text = stringResource(R.string.status_file_unavailable),
      style = MaterialTheme.typography.bodyMedium,
      color = Color.White.copy(alpha = 0.85f),
    )
  }
}

private fun formatDuration(ms: Long): String {
  val totalSec = (ms / 1000L).coerceAtLeast(0L)
  val mins = totalSec / 60L
  val secs = totalSec % 60L
  return "%d:%02d".format(mins, secs)
}
