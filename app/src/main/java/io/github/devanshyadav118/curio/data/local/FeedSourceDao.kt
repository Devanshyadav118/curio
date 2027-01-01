/*
 * Copyright (C) 2026 Devansh Yadav
 *
 * This file is part of Curio.
 *
 * Curio is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.devanshyadav118.curio.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FeedSourceDao {
    @Query("SELECT * FROM feed_sources ORDER BY isBuiltIn DESC, addedAtEpochMs DESC")
    fun observeAllFeeds(): Flow<List<FeedSourceEntity>>

    @Query("SELECT * FROM feed_sources WHERE id = :feedId LIMIT 1")
    suspend fun getById(feedId: String): FeedSourceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFeed(feed: FeedSourceEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(feed: FeedSourceEntity)

    @Query("UPDATE feed_sources SET isEnabled = :enabled WHERE id = :feedId")
    suspend fun updateEnabled(feedId: String, enabled: Boolean)

    @Query("UPDATE feed_sources SET feedUrl = :feedUrl, etag = NULL, lastModified = NULL, lastSyncError = NULL WHERE id = :feedId")
    suspend fun updateFeedUrl(feedId: String, feedUrl: String)

    @Query(
        """
        UPDATE feed_sources
        SET lastSyncedAtEpochMs = :syncedAtEpochMs,
            lastItemCount = :itemCount,
            etag = :etag,
            lastModified = :lastModified,
            lastSyncError = NULL
        WHERE id = :feedId
        """,
    )
    suspend fun updateSyncSuccess(
        feedId: String,
        syncedAtEpochMs: Long,
        itemCount: Int,
        etag: String?,
        lastModified: String?,
    )

    @Query(
        """
        UPDATE feed_sources
        SET lastSyncedAtEpochMs = :syncedAtEpochMs,
            lastItemCount = :itemCount,
            lastSyncError = NULL
        WHERE id = :feedId
        """,
    )
    suspend fun updateSyncMetadata(feedId: String, syncedAtEpochMs: Long, itemCount: Int)

    @Query("UPDATE feed_sources SET lastSyncError = :errorMessage WHERE id = :feedId")
    suspend fun updateSyncError(feedId: String, errorMessage: String?)

    @Query("DELETE FROM feed_sources WHERE id = :feedId")
    suspend fun deleteFeedById(feedId: String)
}
