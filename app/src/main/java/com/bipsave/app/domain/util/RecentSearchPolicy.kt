package com.bipsave.app.domain.util

/**
 * Pure helper enforcing Phase 1 recent-search rules:
 * trim whitespace, ignore blanks, deduplicate case-insensitively (newest first), cap at 10.
 */
object RecentSearchPolicy {
  const val MAX_RECENT_SEARCHES: Int = 10

  fun normalizeQuery(raw: String): String? = raw.trim().takeIf { it.isNotEmpty() }

  fun addQuery(existing: List<String>, rawQuery: String): List<String> {
    val normalized = normalizeQuery(rawQuery) ?: return existing
    val filtered =
      existing.filterNot { it.equals(normalized, ignoreCase = true) }
    return (listOf(normalized) + filtered).take(MAX_RECENT_SEARCHES)
  }

  fun removeQuery(existing: List<String>, queryToRemove: String): List<String> {
    val normalized = normalizeQuery(queryToRemove) ?: return existing
    return existing.filterNot { it.equals(normalized, ignoreCase = true) }
  }
}
