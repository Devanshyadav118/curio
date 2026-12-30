package com.example.data.local

import com.example.model.ContentItem
import com.example.model.ContentSourceType
import com.example.model.ContentType
import com.example.model.DownloadStatus
import com.example.model.DownloadTask
import com.example.model.FeedSource
import com.example.model.Playlist

fun ContentItemEntity.toDomain(): ContentItem = ContentItem(
    id = id,
    title = title,
    description = description,
    thumbnailUrl = thumbnailUrl,
    creator = creator,
    sourceId = sourceId,
    sourceName = sourceName,
    sourceType = ContentSourceType.fromStorageKey(sourceType),
    contentType = ContentType.fromStorageKey(contentType),
    canonicalUrl = canonicalUrl,
    streamUrl = streamUrl,
    durationMs = durationMs,
    publishedAtEpochMs = publishedAtEpochMs,
    category = category,
    mimeType = mimeType,
    contentLengthBytes = contentLengthBytes,
    savedAtEpochMs = savedAtEpochMs,
    lastPositionMs = lastPositionMs,
    lastPlayedAtEpochMs = lastPlayedAtEpochMs,
    playCount = playCount,
    isCompleted = isCompleted,
    isFavorite = isFavorite,
    inWatchLater = inWatchLater,
    isInboxItem = isInboxItem,
    userNote = userNote,
    viewCount = viewCount,
    resolverKey = resolverKey,
    streamResolvedAtEpochMs = streamResolvedAtEpochMs,
    streamExpiresAtEpochMs = streamExpiresAtEpochMs,
)

fun ContentItem.toEntity(): ContentItemEntity = ContentItemEntity(
    id = id,
    title = title,
    description = description,
    thumbnailUrl = thumbnailUrl,
    creator = creator,
    sourceId = sourceId,
    sourceName = sourceName,
    sourceType = sourceType.storageKey,
    contentType = contentType.storageKey,
    canonicalUrl = canonicalUrl,
    streamUrl = streamUrl,
    durationMs = durationMs,
    publishedAtEpochMs = publishedAtEpochMs,
    category = category,
    mimeType = mimeType,
    contentLengthBytes = contentLengthBytes,
    savedAtEpochMs = savedAtEpochMs,
    lastPositionMs = lastPositionMs,
    lastPlayedAtEpochMs = lastPlayedAtEpochMs,
    playCount = playCount,
    isCompleted = isCompleted,
    isFavorite = isFavorite,
    inWatchLater = inWatchLater,
    isInboxItem = isInboxItem,
    userNote = userNote,
    viewCount = viewCount,
    resolverKey = resolverKey,
    streamResolvedAtEpochMs = streamResolvedAtEpochMs,
    streamExpiresAtEpochMs = streamExpiresAtEpochMs,
)

fun FeedSourceEntity.toDomain(): FeedSource = FeedSource(
    id = id,
    name = name,
    feedUrl = feedUrl,
    sourceType = ContentSourceType.fromStorageKey(sourceType),
    defaultCategory = defaultCategory,
    addedAtEpochMs = addedAtEpochMs,
    lastSyncedAtEpochMs = lastSyncedAtEpochMs,
    lastItemCount = lastItemCount,
)

fun FeedSource.toEntity(): FeedSourceEntity = FeedSourceEntity(
    id = id,
    name = name,
    feedUrl = feedUrl,
    sourceType = sourceType.storageKey,
    defaultCategory = defaultCategory,
    addedAtEpochMs = addedAtEpochMs,
    lastSyncedAtEpochMs = lastSyncedAtEpochMs,
    lastItemCount = lastItemCount,
)

fun DownloadTaskEntity.toDomain(): DownloadTask = DownloadTask(
    contentId = contentId,
    title = title,
    sourceName = sourceName,
    streamUrl = streamUrl,
    mimeType = mimeType,
    localFilePath = localFilePath,
    bytesDownloaded = bytesDownloaded,
    totalBytes = totalBytes,
    status = DownloadStatus.fromStorageKey(status),
    errorMessage = errorMessage,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
    downloadKind = com.example.model.DownloadKind.fromStorageKey(downloadKind),
    progressPercent = progressPercent,
)

fun DownloadTask.toEntity(): DownloadTaskEntity = DownloadTaskEntity(
    contentId = contentId,
    title = title,
    sourceName = sourceName,
    streamUrl = streamUrl,
    mimeType = mimeType,
    localFilePath = localFilePath,
    bytesDownloaded = bytesDownloaded,
    totalBytes = totalBytes,
    status = status.storageKey,
    errorMessage = errorMessage,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
    downloadKind = downloadKind.storageKey,
    progressPercent = progressPercent,
)

fun PlaylistEntity.toDomain(itemCount: Int = 0): Playlist = Playlist(
    id = id,
    name = name,
    description = description,
    createdAtEpochMs = createdAtEpochMs,
    itemCount = itemCount,
)
