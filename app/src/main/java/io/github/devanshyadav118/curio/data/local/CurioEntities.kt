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

import androidx.room.Entity
import androidx.room.PrimaryKey

import androidx.room.Index

@Entity(
    tableName = "content_items",
    indices = [
        Index("sourceId"),
        Index("isDismissed"),
        Index("isFavorite"),
        Index("recommendationScore"),
        Index("lastMentionedAtEpochMs"),
        Index("isLongForm"),
        Index("resolverKey"),
    ],
)
data class ContentItemEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String?,
    val thumbnailUrl: String?,
    val creator: String,
    val sourceId: String,
    val sourceName: String,
    val sourceType: String,
    val contentType: String,
    val canonicalUrl: String,
    val streamUrl: String?,
    val durationMs: Long?,
    val publishedAtEpochMs: Long?,
    val category: String,
    val mimeType: String?,
    val contentLengthBytes: Long?,
    val savedAtEpochMs: Long,
    val lastPositionMs: Long,
    val lastPlayedAtEpochMs: Long?,
    val playCount: Int,
    val isCompleted: Boolean,
    val isFavorite: Boolean,
    val inWatchLater: Boolean,
    val isInboxItem: Boolean,
    val userNote: String?,
    val viewCount: Long?,
    val resolverKey: String? = null,
    val streamResolvedAtEpochMs: Long? = null,
    val streamExpiresAtEpochMs: Long? = null,
    val isDismissed: Boolean = false,
    val recommendationScore: Double? = null,
    val mentionCount: Int? = null,
    val lastMentionedAtEpochMs: Long? = null,
    val whyHnLikesIt: String? = null,
    val topicsCsv: String? = null,
    val areaName: String? = null,
    val isLongForm: Boolean = false,
    val reason: String? = null,
    val contentTypeLabel: String? = null,
    val level: String? = null,
    val shelfLife: String? = null,
    val likesCount: Long? = null,
    val recommendersCount: Int? = null,
    val recMonths: Int? = null,
    val firstRecYear: String? = null,
    val lastRecYear: String? = null,
    val quoteText: String? = null,
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String?,
    val createdAtEpochMs: Long,
)

@Entity(
    tableName = "playlist_items",
    primaryKeys = ["playlistId", "contentId"],
)
data class PlaylistItemCrossRef(
    val playlistId: String,
    val contentId: String,
    val addedAtEpochMs: Long,
)

@Entity(tableName = "download_tasks")
data class DownloadTaskEntity(
    @PrimaryKey val contentId: String,
    val title: String,
    val sourceName: String,
    val streamUrl: String,
    val mimeType: String?,
    val localFilePath: String?,
    val bytesDownloaded: Long,
    val totalBytes: Long?,
    val status: String,
    val errorMessage: String?,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val downloadKind: String = "progressive_http",
    val progressPercent: Float? = null,
)
