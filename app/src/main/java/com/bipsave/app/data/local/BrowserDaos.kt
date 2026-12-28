package com.bipsave.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface BrowserTabDao {
  @Query("SELECT * FROM browser_tabs ORDER BY position ASC")
  suspend fun getAll(): List<BrowserTabEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(tabs: List<BrowserTabEntity>)

  @Query("DELETE FROM browser_tabs")
  suspend fun clearAll()

  @Transaction
  suspend fun replaceAll(tabs: List<BrowserTabEntity>) {
    clearAll()
    if (tabs.isNotEmpty()) {
      insertAll(tabs)
    }
  }
}

@Dao
interface SpeedDialDao {
  @Query("SELECT * FROM speed_dial ORDER BY sortOrder ASC, id ASC")
  fun observeAll(): Flow<List<SpeedDialEntity>>

  @Query("SELECT COUNT(*) FROM speed_dial")
  suspend fun count(): Int

  @Query("SELECT MAX(sortOrder) FROM speed_dial")
  suspend fun maxSortOrder(): Int?

  @Query("SELECT * FROM speed_dial WHERE canonicalUrl = :canonicalUrl LIMIT 1")
  suspend fun findByCanonicalUrl(canonicalUrl: String): SpeedDialEntity?

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insert(entity: SpeedDialEntity): Long

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertAll(entities: List<SpeedDialEntity>)

  @Query("UPDATE speed_dial SET title = :title, url = :url, canonicalUrl = :canonicalUrl WHERE id = :id")
  suspend fun updateSite(id: Long, title: String, url: String, canonicalUrl: String)

  @Query("UPDATE speed_dial SET sortOrder = :sortOrder WHERE id = :id")
  suspend fun updateOrder(id: Long, sortOrder: Int)

  @Query("DELETE FROM speed_dial WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Transaction
  suspend fun applyOrder(orderedIds: List<Long>) {
    orderedIds.forEachIndexed { index, id ->
      updateOrder(id = id, sortOrder = index)
    }
  }
}

@Dao
interface BookmarkDao {
  @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC, id DESC")
  fun observeAll(): Flow<List<BookmarkEntity>>

  @Query("SELECT * FROM bookmarks WHERE canonicalUrl = :canonicalUrl LIMIT 1")
  suspend fun findByCanonicalUrl(canonicalUrl: String): BookmarkEntity?

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insert(entity: BookmarkEntity): Long

  @Query("UPDATE bookmarks SET title = :title, url = :url, canonicalUrl = :canonicalUrl WHERE id = :id")
  suspend fun updateBookmark(id: Long, title: String, url: String, canonicalUrl: String)

  @Query("DELETE FROM bookmarks WHERE id = :id")
  suspend fun deleteById(id: Long)
}

@Dao
interface HistoryDao {
  @Query("SELECT * FROM web_history ORDER BY visitedAt DESC, id DESC")
  fun observeAll(): Flow<List<HistoryEntity>>

  @Query("SELECT * FROM web_history ORDER BY visitedAt DESC, id DESC LIMIT 1")
  suspend fun getLatest(): HistoryEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(entity: HistoryEntity): Long

  @Query("DELETE FROM web_history WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM web_history")
  suspend fun clearAll()
}
