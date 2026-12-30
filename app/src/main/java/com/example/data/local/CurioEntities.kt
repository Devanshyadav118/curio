package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "content_items")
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
