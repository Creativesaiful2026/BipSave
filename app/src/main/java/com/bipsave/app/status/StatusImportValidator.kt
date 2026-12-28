package com.bipsave.app.status

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import com.bipsave.app.domain.status.StatusMediaType
import com.bipsave.app.domain.status.StatusPolicy

data class ValidatedSharedMedia(
  val uri: Uri,
  val mimeType: String,
  val mediaType: StatusMediaType,
)

/**
 * Strictly validates incoming ACTION_SEND intents routed through MainActivity.
 * - Accepts ONLY `content://` URIs via `Intent.EXTRA_STREAM` (rejects `file://`, `http://`, arbitrary paths).
 * - Rejects BipSave's own private storage / FileProvider authorities to avoid bypassing Vault or internal gates.
 * - Enforces strict image/video MIME allowlist (rejects SVG, HTML, text, and executables).
 * - Never logs URIs, filenames, or paths.
 */
object StatusImportValidator {
  fun extractValidatedSendMedia(
    context: Context,
    intent: Intent?,
  ): ValidatedSharedMedia? {
    if (intent == null || intent.action != Intent.ACTION_SEND) return null
    val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) ?: return null
    if (!"content".equals(uri.scheme, ignoreCase = true)) return null

    // Never re-import from BipSave's own private FileProvider authority.
    val ownAuthority = "${context.packageName}.fileprovider"
    if (ownAuthority.equals(uri.authority, ignoreCase = true)) return null

    val resolvedMime =
      runCatching { context.contentResolver.getType(uri) }.getOrNull()?.takeIf { it.isNotBlank() }
        ?: intent.type?.takeIf { it.isNotBlank() }
        ?: return null

    val mediaType = StatusPolicy.classifyMediaType(mimeType = resolvedMime) ?: return null
    val normalizedMime =
      StatusPolicy.normalizeConcreteMimeType(
        mimeType = resolvedMime,
        fileName = null,
        mediaType = mediaType,
      )
    if (!StatusPolicy.isAllowedMimeType(normalizedMime)) return null

    return ValidatedSharedMedia(
      uri = uri,
      mimeType = normalizedMime,
      mediaType = mediaType,
    )
  }
}
