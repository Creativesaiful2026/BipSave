package com.bipsave.app

import com.bipsave.app.domain.util.RecentSearchPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Unit tests for recent-search trimming, blank rejection, case-insensitive dedupe,
 * newest-first ordering, deletion, and max-10 cap.
 */
class RecentSearchPolicyTest {

  @Test
  fun `blank and whitespace queries are ignored`() {
    assertNull(RecentSearchPolicy.normalizeQuery(""))
    assertNull(RecentSearchPolicy.normalizeQuery("   \t\n "))
    assertEquals(listOf("nature"), RecentSearchPolicy.addQuery(listOf("nature"), "   "))
  }

  @Test
  fun `adds trimmed query at index zero and deduplicates case insensitively`() {
    val initial = listOf("Cooking", "Nature", "Rain")
    val updated = RecentSearchPolicy.addQuery(initial, "  nature  ")
    assertEquals(listOf("nature", "Cooking", "Rain"), updated)
  }

  @Test
  fun `caps history strictly at ten newest items`() {
    var list = emptyList<String>()
    for (i in 1..14) {
      list = RecentSearchPolicy.addQuery(list, "query $i")
    }
    assertEquals(10, list.size)
    assertEquals("query 14", list.first())
    assertEquals("query 5", list.last())
  }

  @Test
  fun `removeQuery removes matching entry case insensitively`() {
    val list = listOf("Nature", "Acoustic", "Rain")
    assertEquals(listOf("Nature", "Rain"), RecentSearchPolicy.removeQuery(list, "acoustic"))
  }
}
