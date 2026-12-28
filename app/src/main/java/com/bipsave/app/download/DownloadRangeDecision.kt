package com.bipsave.app.download

/**
 * Pure, framework-free HTTP response evaluation logic for resumable direct downloads.
 * Supports Range/Content-Range validation, ETag/Last-Modified drift checks, 200 fallback,
 * 416 completion check, and error classification.
 */
object DownloadRangeDecision {

  data class RequestContext(
    val existingBytes: Long,
    val expectedTotalBytes: Long?,
    val expectedEtag: String?,
    val expectedLastModified: String?,
  )

  data class ResponseMeta(
    val statusCode: Int,
    val contentLengthHeader: Long?,
    val contentRangeHeader: String?,
    val etagHeader: String?,
    val lastModifiedHeader: String?,
  )

  data class ParsedContentRange(
    val start: Long,
    val end: Long?,
    val total: Long?,
  )

  sealed interface Decision {
    data class Append(
      val startOffset: Long,
      val totalBytes: Long?,
      val etag: String?,
      val lastModified: String?,
    ) : Decision

    data class RestartFromZero(
      val totalBytes: Long?,
      val etag: String?,
      val lastModified: String?,
      val reason: RestartReason,
    ) : Decision

    data class FinalizeAlreadyComplete(
      val totalBytes: Long,
    ) : Decision

    data class Fail(
      val errorCode: DownloadErrorCode,
      val httpStatus: Int? = null,
    ) : Decision
  }

  enum class RestartReason {
    FRESH_START,
    SERVER_IGNORED_RANGE,
    VALIDATOR_CHANGED,
    CONTENT_RANGE_INVALID,
  }

  fun decide(request: RequestContext, response: ResponseMeta): Decision {
    val cleanEtag = response.etagHeader?.trim()?.takeIf { it.isNotEmpty() }
    val cleanLastMod = response.lastModifiedHeader?.trim()?.takeIf { it.isNotEmpty() }
    val hasResumeOffset = request.existingBytes > 0L

    return when (response.statusCode) {
      200 -> {
        val total = response.contentLengthHeader?.takeIf { it >= 0L }
        val validatorChanged =
          hasResumeOffset && hasRemoteFileChanged(request, cleanEtag, cleanLastMod, total)
        val reason =
          when {
            !hasResumeOffset -> RestartReason.FRESH_START
            validatorChanged -> RestartReason.VALIDATOR_CHANGED
            else -> RestartReason.SERVER_IGNORED_RANGE
          }
        Decision.RestartFromZero(
          totalBytes = total,
          etag = cleanEtag,
          lastModified = cleanLastMod,
          reason = reason,
        )
      }

      206 -> {
        if (!hasResumeOffset) {
          val total =
            parseContentRange(response.contentRangeHeader)?.total
              ?: response.contentLengthHeader?.takeIf { it >= 0L }
          return Decision.RestartFromZero(
            totalBytes = total,
            etag = cleanEtag,
            lastModified = cleanLastMod,
            reason = RestartReason.FRESH_START,
          )
        }
        val parsed = parseContentRange(response.contentRangeHeader)
        if (parsed == null || parsed.start != request.existingBytes) {
          return Decision.RestartFromZero(
            totalBytes = parsed?.total ?: response.contentLengthHeader?.takeIf { it >= 0L },
            etag = cleanEtag,
            lastModified = cleanLastMod,
            reason = RestartReason.CONTENT_RANGE_INVALID,
          )
        }
        val total =
          parsed.total
            ?: response.contentLengthHeader?.takeIf { it >= 0L }?.let { request.existingBytes + it }
            ?: request.expectedTotalBytes

        if (hasRemoteFileChanged(request, cleanEtag, cleanLastMod, total)) {
          return Decision.Fail(DownloadErrorCode.SERVER_CHANGED, httpStatus = 206)
        }

        Decision.Append(
          startOffset = request.existingBytes,
          totalBytes = total,
          etag = cleanEtag ?: request.expectedEtag,
          lastModified = cleanLastMod ?: request.expectedLastModified,
        )
      }

      416 -> {
        val parsedTotal = parseContentRange(response.contentRangeHeader)?.total
        val knownTotal = parsedTotal ?: request.expectedTotalBytes
        if (
          hasResumeOffset &&
            knownTotal != null &&
            knownTotal > 0L &&
            request.existingBytes == knownTotal
        ) {
          Decision.FinalizeAlreadyComplete(totalBytes = knownTotal)
        } else {
          Decision.Fail(DownloadErrorCode.RANGE_MISMATCH, httpStatus = 416)
        }
      }

      else -> Decision.Fail(
        errorCode = DownloadErrorCode.fromHttpCode(response.statusCode),
        httpStatus = response.statusCode,
      )
    }
  }

  /**
   * Returns true if strong validators (ETag / Last-Modified) or known total length drifted.
   */
  fun hasRemoteFileChanged(
    request: RequestContext,
    newEtag: String?,
    newLastModified: String?,
    newTotalBytes: Long?,
  ): Boolean {
    if (!request.expectedEtag.isNullOrBlank() && !newEtag.isNullOrBlank()) {
      if (request.expectedEtag != newEtag) return true
    } else if (!request.expectedLastModified.isNullOrBlank() && !newLastModified.isNullOrBlank()) {
      if (request.expectedLastModified != newLastModified) return true
    }
    if (
      request.expectedTotalBytes != null &&
        request.expectedTotalBytes > 0L &&
        newTotalBytes != null &&
        newTotalBytes > 0L &&
        request.expectedTotalBytes != newTotalBytes
    ) {
      return true
    }
    return false
  }

  /**
   * Parses HTTP `Content-Range` headers such as:
   * - `bytes 100-199/500`
   * - `bytes 100-199/*`
   * - `bytes */500`
   */
  fun parseContentRange(header: String?): ParsedContentRange? {
    val trimmed = header?.trim() ?: return null
    val bytesPrefix = "bytes "
    if (!trimmed.startsWith(bytesPrefix, ignoreCase = true)) return null
    val rest = trimmed.substring(bytesPrefix.length).trim()
    val slashIdx = rest.indexOf('/')
    if (slashIdx <= 0) return null

    val rangePart = rest.substring(0, slashIdx).trim()
    val totalPart = rest.substring(slashIdx + 1).trim()
    val total =
      if (totalPart == "*") null else totalPart.toLongOrNull()?.takeIf { it >= 0L } ?: return null

    if (rangePart == "*") {
      return ParsedContentRange(start = -1L, end = null, total = total)
    }

    val dashIdx = rangePart.indexOf('-')
    if (dashIdx <= 0) return null
    val start = rangePart.substring(0, dashIdx).trim().toLongOrNull()?.takeIf { it >= 0L } ?: return null
    val end = rangePart.substring(dashIdx + 1).trim().toLongOrNull()?.takeIf { it >= start } ?: return null
    return ParsedContentRange(start = start, end = end, total = total)
  }
}
