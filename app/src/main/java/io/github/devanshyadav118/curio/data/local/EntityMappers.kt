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

import io.github.devanshyadav118.curio.model.ContentItem
import io.github.devanshyadav118.curio.model.ContentSourceType
import io.github.devanshyadav118.curio.model.ContentType
import io.github.devanshyadav118.curio.model.DownloadStatus
import io.github.devanshyadav118.curio.model.DownloadTask
import io.github.devanshyadav118.curio.model.FeedSource
import io.github.devanshyadav118.curio.model.Playlist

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
    isDismissed = isDismissed,
    recommendationScore = recommendationScore,
    mentionCount = mentionCount,
    lastMentionedAtEpochMs = lastMentionedAtEpochMs,
    whyHnLikesIt = whyHnLikesIt,
    topicsCsv = topicsCsv,
    areaName = areaName,
    isLongForm = isLongForm,
    reason = reason,
    contentTypeLabel = contentTypeLabel,
    level = level,
    shelfLife = shelfLife,
    likesCount = likesCount,
    recommendersCount = recommendersCount,
    recMonths = recMonths,
    firstRecYear = firstRecYear,
    lastRecYear = lastRecYear,
    quoteText = quoteText,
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
    isDismissed = isDismissed,
    recommendationScore = recommendationScore,
    mentionCount = mentionCount,
    lastMentionedAtEpochMs = lastMentionedAtEpochMs,
    whyHnLikesIt = whyHnLikesIt,
    topicsCsv = topicsCsv,
    areaName = areaName,
    isLongForm = isLongForm,
    reason = reason,
    contentTypeLabel = contentTypeLabel,
    level = level,
    shelfLife = shelfLife,
    likesCount = likesCount,
    recommendersCount = recommendersCount,
    recMonths = recMonths,
    firstRecYear = firstRecYear,
    lastRecYear = lastRecYear,
    quoteText = quoteText,
)

fun HackerTubeTopicEntity.toDomain() = io.github.devanshyadav118.curio.model.HackerTubeTopic(
    id = id,
    name = name,
    areaId = areaId,
    areaName = areaName,
    description = description,
    videoCount = videoCount,
    areaCount = areaCount,
)

fun HackerTubePlaylistEntity.toSummary() = io.github.devanshyadav118.curio.model.HackerTubePlaylistSummary(
    slug = slug,
    title = title,
    pitch = pitch,
    tier = tier,
    kind = kind,
    minutes = minutes,
    count = videoCount,
    coverVideoIds = coverVideoIdsCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() },
)

fun HackerTubeMentionEntity.toDomain() = io.github.devanshyadav118.curio.model.HackerTubeMention(
    id = id,
    videoId = videoId,
    stance = stance,
    quote = quote,
    commentText = commentText,
    author = author,
    hnUrl = hnUrl,
    mentionedAtEpochMs = mentionedAtEpochMs,
)

fun DatasetImportStateEntity.toDomain() = io.github.devanshyadav118.curio.model.DatasetImportState(
    sourceId = sourceId,
    status = status,
    phase = phase,
    progressPercent = progressPercent,
    bytesDownloaded = bytesDownloaded,
    totalBytes = totalBytes,
    videosImported = videosImported,
    mentionsImported = mentionsImported,
    topicsImported = topicsImported,
    relatedImported = relatedImported,
    lastEtag = lastEtag,
    lastModified = lastModified,
    lastCompletedAtEpochMs = lastCompletedAtEpochMs,
    lastError = lastError,
    activeBackend = activeBackend,
    manifestGenerated = manifestGenerated,
    manifestVideos = manifestVideos,
    manifestMentions = manifestMentions,
    manifestZipBytes = manifestZipBytes,
    newlyAddedVideos = newlyAddedVideos,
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
    isBuiltIn = isBuiltIn,
    isEnabled = isEnabled,
    etag = etag,
    lastModified = lastModified,
    lastSyncError = lastSyncError,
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
    isBuiltIn = isBuiltIn,
    isEnabled = isEnabled,
    etag = etag,
    lastModified = lastModified,
    lastSyncError = lastSyncError,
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
    downloadKind = io.github.devanshyadav118.curio.model.DownloadKind.fromStorageKey(downloadKind),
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
