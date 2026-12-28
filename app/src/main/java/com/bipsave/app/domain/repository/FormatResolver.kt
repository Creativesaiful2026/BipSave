package com.bipsave.app.domain.repository

import com.bipsave.app.domain.model.FormatResolveResult
import com.bipsave.app.domain.model.MediaRef

/**
 * Resolves available downloadable formats for a given [MediaRef].
 * In Phase 4 only owned/authorised sample entries are supported (no third-party extraction).
 */
interface FormatResolver {
  suspend fun resolve(mediaRef: MediaRef): FormatResolveResult
}
