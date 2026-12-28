package com.bipsave.app.domain.util

import com.bipsave.app.domain.model.HistoryDateBucket
import com.bipsave.app.domain.model.HistoryDateGroup
import com.bipsave.app.domain.model.HistoryItem
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pure helper grouping browsing history visits by calendar day (Today, Yesterday, Older date).
 */
object HistoryGrouper {
  fun groupByDate(
    items: List<HistoryItem>,
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault(),
    locale: Locale = Locale.getDefault(),
  ): List<HistoryDateGroup> {
    if (items.isEmpty()) return emptyList()

    val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
    val yesterday = today.minusDays(1)
    val formatter = DateTimeFormatter.ofPattern("MMM d, yyyy", locale)

    val sorted = items.sortedByDescending { it.visitedAt }
    val grouped = linkedMapOf<LocalDate, MutableList<HistoryItem>>()
    for (item in sorted) {
      val date = Instant.ofEpochMilli(item.visitedAt).atZone(zoneId).toLocalDate()
      grouped.getOrPut(date) { mutableListOf() }.add(item)
    }

    return grouped.entries.map { (date, dayItems) ->
      val bucket =
        when (date) {
          today -> HistoryDateBucket.Today
          yesterday -> HistoryDateBucket.Yesterday
          else -> HistoryDateBucket.OlderDate(date.format(formatter))
        }
      HistoryDateGroup(bucket = bucket, items = dayItems)
    }
  }
}
