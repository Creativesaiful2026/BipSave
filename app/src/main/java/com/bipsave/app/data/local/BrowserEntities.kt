package com.bipsave.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Persisted NORMAL browser tab only. Incognito tabs are never stored in this table.
 */
@Entity(tableName = "browser_tabs")
data class BrowserTabEntity(
  @PrimaryKey val id: String,
  val url: String,
  val title: String,
  val faviconKey: String?,
  val position: Int,
  val isActive: Boolean,
  val updatedAt: Long,
)

/**
 * Speed Dial shortcut entry with a unique canonical URL index to prevent duplicates.
 */
@Entity(
  tableName = "speed_dial",
  indices = [Index(value = ["canonicalUrl"], unique = true)],
)
data class SpeedDialEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val title: String,
  val url: String,
  val canonicalUrl: String,
  val sortOrder: Int,
  val isDefault: Boolean,
  val createdAt: Long,
)

/**
 * Saved web bookmark with a unique canonical URL index.
 */
@Entity(
  tableName = "bookmarks",
  indices = [Index(value = ["canonicalUrl"], unique = true)],
)
data class BookmarkEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val title: String,
  val url: String,
  val canonicalUrl: String,
  val faviconKey: String?,
  val createdAt: Long,
)

/**
 * Normal-tab browsing history entry. Incognito visits are never written here.
 */
@Entity(
  tableName = "web_history",
  indices = [Index(value = ["visitedAt"])],
)
data class HistoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val title: String,
  val url: String,
  val visitedAt: Long,
)
