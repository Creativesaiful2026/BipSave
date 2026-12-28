package com.bipsave.app.ui.vault

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.PlayerView
import com.bipsave.app.R
import com.bipsave.app.domain.vault.VaultItem
import com.bipsave.app.domain.vault.VaultMediaCategory
import com.bipsave.app.vault.VaultDekSession
import com.bipsave.app.vault.VaultOperationResult
import com.bipsave.app.vault.VaultRepository
import com.bipsave.app.vault.VaultStreamingDataSource
import com.bipsave.app.vault.zeroize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Private in-Vault preview overlay.
 *
 * Security guarantees:
 * - Inherits `FLAG_SECURE` from `VaultScreen`.
 * - Images are decrypted strictly in memory, downsampled to <=2048px, raw bytes zeroized, and bitmap
 *   recycled immediately on dispose.
 * - Video/Audio uses an isolated local `ExoPlayer` with `VaultStreamingDataSource` (chunked
 *   in-memory decryption). NEVER touches `BipSaveMediaService` so zero titles or thumbnails leak
 *   into Android media notifications or lockscreen controls.
 */
@Composable
fun VaultPreviewScreen(
  item: VaultItem,
  repository: VaultRepository,
  onClose: () -> Unit,
  onLockNow: () -> Unit,
  onRestoreToDevice: (VaultItem) -> Unit,
  onMoveToTrash: (VaultItem) -> Unit,
  onInteraction: () -> Unit,
) {
  BackHandler { onClose() }
  val colorScheme = MaterialTheme.colorScheme
  val session = repository.currentSession()

  Surface(
    modifier = Modifier.fillMaxSize().testTag("vault_preview_screen"),
    color = if (item.category == VaultMediaCategory.VIDEO || item.category == VaultMediaCategory.IMAGE) {
      Color.Black
    } else {
      colorScheme.background
    },
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      // Top bar with Back, Title, Restore, Trash, Lock
      val onTopBar =
        if (item.category == VaultMediaCategory.VIDEO || item.category == VaultMediaCategory.IMAGE) {
          Color.White
        } else {
          colorScheme.onBackground
        }
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .background(
              if (item.category == VaultMediaCategory.VIDEO || item.category == VaultMediaCategory.IMAGE) {
                Color.Black.copy(alpha = 0.65f)
              } else {
                colorScheme.surface
              },
            )
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = {
            onInteraction()
            onClose()
          },
          modifier = Modifier.testTag("vault_preview_back"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
            contentDescription = stringResource(R.string.vault_cd_back),
            tint = onTopBar,
          )
        }
        Text(
          text = item.title,
          style = MaterialTheme.typography.titleMedium,
          color = onTopBar,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
        )
        IconButton(
          onClick = {
            onInteraction()
            onRestoreToDevice(item)
          },
          modifier = Modifier.testTag("vault_preview_restore"),
        ) {
          Icon(
            imageVector = Icons.Outlined.SaveAlt,
            contentDescription = stringResource(R.string.vault_action_restore_device),
            tint = onTopBar,
          )
        }
        IconButton(
          onClick = {
            onInteraction()
            onMoveToTrash(item)
          },
          modifier = Modifier.testTag("vault_preview_trash"),
        ) {
          Icon(
            imageVector = if (item.deletedAt != null) Icons.Outlined.RestoreFromTrash else Icons.Outlined.DeleteOutline,
            contentDescription = stringResource(R.string.vault_action_move_trash),
            tint = onTopBar,
          )
        }
        IconButton(
          onClick = onLockNow,
          modifier = Modifier.testTag("vault_preview_lock"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Lock,
            contentDescription = stringResource(R.string.vault_action_lock),
            tint = onTopBar,
          )
        }
      }

      Box(
        modifier = Modifier.fillMaxWidth().weight(1f),
        contentAlignment = Alignment.Center,
      ) {
        if (session == null) {
          Text(
            text = stringResource(R.string.vault_locked_title),
            color = onTopBar,
            style = MaterialTheme.typography.bodyLarge,
          )
        } else {
          when (item.category) {
            VaultMediaCategory.IMAGE ->
              VaultImagePreview(item = item, repository = repository, onRestoreToDevice = onRestoreToDevice)
            VaultMediaCategory.VIDEO,
            VaultMediaCategory.AUDIO,
            ->
              VaultIsolatedMediaPreview(
                item = item,
                repository = repository,
                session = session,
                isAudioOnly = item.category == VaultMediaCategory.AUDIO,
                onRestoreToDevice = onRestoreToDevice,
              )
            VaultMediaCategory.FILE ->
              VaultUnsupportedFilePreview(item = item, onRestoreToDevice = onRestoreToDevice)
          }
        }
      }
    }
  }
}

@Composable
private fun VaultImagePreview(
  item: VaultItem,
  repository: VaultRepository,
  onRestoreToDevice: (VaultItem) -> Unit,
) {
  var bitmap by remember(item.id) { mutableStateOf<Bitmap?>(null) }
  var errorText by remember(item.id) { mutableStateOf<String?>(null) }
  var loading by remember(item.id) { mutableStateOf(true) }

  DisposableEffect(item.id) {
    onDispose {
      bitmap?.recycle()
      bitmap = null
    }
  }

  LaunchedEffect(item.id) {
    loading = true
    errorText = null
    val result = repository.readDecryptedBytesInMemory(item)
    when (result) {
      is VaultOperationResult.Success -> {
        val raw = result.value
        val decoded =
          withContext(Dispatchers.Default) {
            try {
              decodeDownsampledBitmap(raw, maxEdgePx = 2048)
            } finally {
              raw.zeroize()
            }
          }
        if (decoded != null) {
          bitmap = decoded
        } else {
          errorText = "Unable to decode this image inside the Vault."
        }
      }
      is VaultOperationResult.Failure -> {
        errorText = result.reason
      }
    }
    loading = false
  }

  when {
    loading -> CircularProgressIndicator(color = Color.White)
    bitmap != null ->
      Image(
        bitmap = bitmap!!.asImageBitmap(),
        contentDescription = item.title,
        contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize().padding(8.dp).testTag("vault_preview_image"),
      )
    else ->
      Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = errorText ?: stringResource(R.string.vault_preview_unsupported),
          color = Color.White,
          textAlign = TextAlign.Center,
        )
        Button(
          onClick = { onRestoreToDevice(item) },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text(stringResource(R.string.vault_action_restore_device))
        }
      }
  }
}

@OptIn(UnstableApi::class)
@Composable
private fun VaultIsolatedMediaPreview(
  item: VaultItem,
  repository: VaultRepository,
  session: VaultDekSession,
  isAudioOnly: Boolean,
  onRestoreToDevice: (VaultItem) -> Unit,
) {
  val context = LocalContext.current
  var playbackError by remember(item.id) { mutableStateOf<String?>(null) }
  val encryptedFile = remember(item.id) { runCatching { repository.encryptedFileFor(item) }.getOrNull() }

  if (encryptedFile == null || !encryptedFile.exists()) {
    VaultUnsupportedFilePreview(item = item, onRestoreToDevice = onRestoreToDevice)
    return
  }

  val player =
    remember(item.id) {
      val audioAttributes =
        AudioAttributes.Builder()
          .setUsage(C.USAGE_MEDIA)
          .setContentType(if (isAudioOnly) C.AUDIO_CONTENT_TYPE_MUSIC else C.AUDIO_CONTENT_TYPE_MOVIE)
          .build()
      val dsFactory =
        VaultStreamingDataSource.Factory(
          encryptedFile = encryptedFile,
          itemId = item.id,
          session = session,
        )
      val mediaSource =
        ProgressiveMediaSource.Factory(dsFactory)
          .createMediaSource(MediaItem.fromUri(Uri.parse("vault://bipsave/${item.id}")))

      ExoPlayer.Builder(context)
        .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
        .setHandleAudioBecomingNoisy(true)
        .build()
        .apply {
          setMediaSource(mediaSource)
          prepare()
          playWhenReady = true
        }
    }

  DisposableEffect(player) {
    val listener =
      object : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
          playbackError = "Cannot stream this format inside the Vault."
        }
      }
    player.addListener(listener)
    onDispose {
      player.removeListener(listener)
      player.stop()
      player.clearMediaItems()
      player.release()
    }
  }

  if (playbackError != null) {
    Column(
      modifier = Modifier.padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = playbackError!!,
        color = if (isAudioOnly) MaterialTheme.colorScheme.onBackground else Color.White,
        textAlign = TextAlign.Center,
      )
      Button(
        onClick = { onRestoreToDevice(item) },
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text(stringResource(R.string.vault_action_restore_device))
      }
    }
  } else {
    Column(
      modifier = Modifier.fillMaxSize(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      if (isAudioOnly) {
        Icon(
          imageVector = Icons.Outlined.AudioFile,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(96.dp),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
          text = item.title,
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onBackground,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(horizontal = 24.dp),
        )
        Spacer(modifier = Modifier.height(24.dp))
      }
      AndroidView(
        factory = { ctx ->
          PlayerView(ctx).apply {
            this.player = player
            useController = true
            layoutParams =
              FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                if (isAudioOnly) ViewGroup.LayoutParams.WRAP_CONTENT else ViewGroup.LayoutParams.MATCH_PARENT,
              )
          }
        },
        update = { view ->
          if (view.player !== player) {
            view.player = player
          }
        },
        modifier =
          if (isAudioOnly) {
            Modifier.fillMaxWidth().height(120.dp).padding(horizontal = 16.dp).testTag("vault_preview_audio_player")
          } else {
            Modifier.fillMaxSize().testTag("vault_preview_video_player")
          },
      )
    }
  }
}

@Composable
private fun VaultUnsupportedFilePreview(
  item: VaultItem,
  onRestoreToDevice: (VaultItem) -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth().padding(28.dp).testTag("vault_preview_unsupported"),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Icon(
      imageVector = Icons.AutoMirrored.Outlined.InsertDriveFile,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(64.dp),
    )
    Text(
      text = item.originalFileName,
      style = MaterialTheme.typography.titleMedium,
      textAlign = TextAlign.Center,
    )
    Text(
      text = stringResource(R.string.vault_preview_unsupported),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
    Button(
      onClick = { onRestoreToDevice(item) },
      modifier = Modifier.heightIn(min = 48.dp).testTag("vault_preview_restore_button"),
    ) {
      Icon(Icons.Outlined.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.size(8.dp))
      Text(stringResource(R.string.vault_action_restore_device))
    }
  }
}

private fun decodeDownsampledBitmap(bytes: ByteArray, maxEdgePx: Int): Bitmap? {
  val bounds =
    BitmapFactory.Options().apply {
      inJustDecodeBounds = true
    }
  BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
  if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

  var inSampleSize = 1
  val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
  while (maxDim / inSampleSize > maxEdgePx) {
    inSampleSize *= 2
  }
  val decodeOptions =
    BitmapFactory.Options().apply {
      this.inSampleSize = inSampleSize
    }
  return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
}
