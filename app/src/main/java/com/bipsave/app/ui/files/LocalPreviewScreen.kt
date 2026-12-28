package com.bipsave.app.ui.files

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bipsave.app.R
import com.bipsave.app.data.download.DownloadStorage
import com.bipsave.app.domain.model.DownloadTask
import com.bipsave.app.domain.util.LocalLibraryHelper
import com.bipsave.app.domain.util.MediaFileType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_PREVIEW_IMAGE_DIMENSION_PX = 2048

/**
 * Local file preview screen (S-07) for images (downsampled zoom/pan + scoped Share) and honest
 * fallback messages for missing or unsupported file formats. Video/audio opens the single player.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalPreviewScreen(
  task: DownloadTask?,
  downloadStorage: DownloadStorage,
  onNavigateBack: () -> Unit,
) {
  BackHandler(onBack = onNavigateBack)
  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme

  val fileType =
    task?.let { LocalLibraryHelper.classifyType(it.mimeType, it.container) } ?: MediaFileType.OTHER

  var fileExists by remember(task?.filePath) { mutableStateOf<Boolean?>(null) }
  var bitmap by remember(task?.filePath) { mutableStateOf<Bitmap?>(null) }
  var isLoadingImage by remember(task?.filePath) { mutableStateOf(fileType == MediaFileType.IMAGE) }
  var decodeFailed by remember(task?.filePath) { mutableStateOf(false) }

  var scale by remember { mutableFloatStateOf(1f) }
  var offset by remember { mutableStateOf(Offset.Zero) }

  LaunchedEffect(task?.filePath, fileType) {
    val path = task?.filePath
    val existsOnDisk =
      withContext(Dispatchers.IO) {
        downloadStorage.exists(path)
      }
    fileExists = existsOnDisk
    if (task != null && fileType == MediaFileType.IMAGE && existsOnDisk) {
      isLoadingImage = true
      decodeFailed = false
      val loaded =
        withContext(Dispatchers.IO) {
          val playableUri = downloadStorage.createPlayableUri(path) ?: return@withContext null
          decodeSampledBitmap(context, playableUri, MAX_PREVIEW_IMAGE_DIMENSION_PX)
        }
      bitmap = loaded
      decodeFailed = loaded == null
      isLoadingImage = false
    } else {
      isLoadingImage = false
    }
  }

  Scaffold(
    modifier = Modifier.fillMaxSize().testTag("screen_local_preview"),
    contentWindowInsets = WindowInsets.safeDrawing,
    containerColor = colorScheme.background,
    topBar = {
      TopAppBar(
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = colorScheme.surface,
            titleContentColor = colorScheme.onSurface,
          ),
        navigationIcon = {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.testTag("preview_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = stringResource(R.string.preview_back_description),
            )
          }
        },
        title = {
          Text(
            text = task?.title ?: stringResource(R.string.preview_screen_title),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        actions = {
          if (task != null && fileExists == true) {
            IconButton(
              onClick = {
                val shareUri: Uri = downloadStorage.createShareableUri(task.filePath) ?: return@IconButton
                val intent =
                  Intent(Intent.ACTION_SEND).apply {
                    type = task.mimeType.ifBlank { "*/*" }
                    putExtra(Intent.EXTRA_STREAM, shareUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                  }
                runCatching {
                  context.startActivity(
                    Intent.createChooser(intent, context.getString(R.string.files_action_share)),
                  )
                }
              },
              modifier = Modifier.testTag("preview_share_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Share,
                contentDescription = stringResource(R.string.files_action_share),
              )
            }
          }
        },
      )
    },
  ) { innerPadding ->
    Box(
      modifier =
        Modifier
          .fillMaxSize()
          .padding(innerPadding)
          .background(colorScheme.background),
      contentAlignment = Alignment.Center,
    ) {
      when {
        fileExists == null -> {
          CircularProgressIndicator(color = colorScheme.primary)
        }

        task == null || fileExists == false -> {
          PreviewMessageState(
            icon = Icons.Outlined.BrokenImage,
            title = stringResource(R.string.preview_file_missing_title),
            body = stringResource(R.string.preview_file_missing_body),
            tag = "preview_missing_state",
          )
        }

        fileType == MediaFileType.IMAGE && isLoadingImage -> {
          CircularProgressIndicator(color = colorScheme.primary)
        }

        fileType == MediaFileType.IMAGE && bitmap != null -> {
          Image(
            bitmap = bitmap!!.asImageBitmap(),
            contentDescription = task.title,
            contentScale = ContentScale.Fit,
            modifier =
              Modifier
                .fillMaxSize()
                .testTag("preview_image_view")
                .pointerInput(Unit) {
                  detectTransformGestures { _, pan, zoom, _ ->
                    val nextScale = (scale * zoom).coerceIn(1f, 4f)
                    scale = nextScale
                    offset =
                      if (nextScale > 1f) {
                        Offset(offset.x + pan.x, offset.y + pan.y)
                      } else {
                        Offset.Zero
                      }
                  }
                }
                .graphicsLayer(
                  scaleX = scale,
                  scaleY = scale,
                  translationX = offset.x,
                  translationY = offset.y,
                ),
          )
        }

        fileType == MediaFileType.IMAGE && decodeFailed -> {
          PreviewMessageState(
            icon = Icons.Outlined.BrokenImage,
            title = stringResource(R.string.preview_unsupported_title),
            body = stringResource(R.string.preview_unsupported_body),
            tag = "preview_unsupported_state",
          )
        }

        else -> {
          PreviewMessageState(
            icon = Icons.AutoMirrored.Outlined.InsertDriveFile,
            title = stringResource(R.string.preview_unsupported_title),
            body = stringResource(R.string.preview_unsupported_body),
            tag = "preview_unsupported_state",
          )
        }
      }
    }
  }
}

private fun decodeSampledBitmap(
  context: android.content.Context,
  uri: Uri,
  maxDimensionPx: Int,
): Bitmap? =
  runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { stream ->
      BitmapFactory.decodeStream(stream, null, bounds)
    } ?: return null

    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
      return null
    }

    var sampleSize = 1
    while (
      (bounds.outWidth / sampleSize) > maxDimensionPx ||
      (bounds.outHeight / sampleSize) > maxDimensionPx
    ) {
      sampleSize *= 2
    }

    val decodeOptions =
      BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }
    context.contentResolver.openInputStream(uri)?.use { stream ->
      BitmapFactory.decodeStream(stream, null, decodeOptions)
    }
  }.getOrNull()

@Composable
private fun PreviewMessageState(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  body: String,
  tag: String,
) {
  val colorScheme = MaterialTheme.colorScheme
  Column(
    modifier = Modifier.padding(24.dp).testTag(tag),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = colorScheme.onSurfaceVariant,
      modifier = Modifier.size(48.dp),
    )
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = colorScheme.onSurface,
      textAlign = TextAlign.Center,
    )
    Text(
      text = body,
      style = MaterialTheme.typography.bodyMedium,
      color = colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
  }
}
