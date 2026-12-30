package com.example.model

data class FeedSource(
    val id: String,
    val name: String,
    val feedUrl: String,
    val sourceType: ContentSourceType = ContentSourceType.RSS,
    val defaultCategory: String = CurioCategories.FOR_YOU,
    val addedAtEpochMs: Long,
    val lastSyncedAtEpochMs: Long? = null,
    val lastItemCount: Int? = null,
)
