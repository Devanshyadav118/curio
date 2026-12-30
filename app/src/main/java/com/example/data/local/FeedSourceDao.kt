package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FeedSourceDao {
    @Query("SELECT * FROM feed_sources ORDER BY addedAtEpochMs DESC")
    fun observeAllFeeds(): Flow<List<FeedSourceEntity>>

    @Query("SELECT * FROM feed_sources WHERE id = :feedId LIMIT 1")
    suspend fun getById(feedId: String): FeedSourceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFeed(feed: FeedSourceEntity)

    @Query(
        """
        UPDATE feed_sources
        SET lastSyncedAtEpochMs = :syncedAtEpochMs,
            lastItemCount = :itemCount
        WHERE id = :feedId
        """,
    )
    suspend fun updateSyncMetadata(feedId: String, syncedAtEpochMs: Long, itemCount: Int)

    @Query("DELETE FROM feed_sources WHERE id = :feedId")
    suspend fun deleteFeedById(feedId: String)
}
