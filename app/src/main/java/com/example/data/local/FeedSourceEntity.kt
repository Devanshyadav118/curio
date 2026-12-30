package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "feed_sources")
data class FeedSourceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val feedUrl: String,
    val sourceType: String,
    val defaultCategory: String,
    val addedAtEpochMs: Long,
    val lastSyncedAtEpochMs: Long?,
    val lastItemCount: Int?,
)
