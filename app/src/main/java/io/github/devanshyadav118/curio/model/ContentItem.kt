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

package io.github.devanshyadav118.curio.model

/**
 * Universal content model shared across all Curio discovery adapters, Room persistence,
 * Library collections, Intentional Sessions, Downloads, and the playback layer.
 *
 * Nullable/zero fields represent genuinely unknown or unrecorded data — never fabricated values.
 */
data class ContentItem(
    val id: String,
    val title: String,
    val description: String? = null,
    val thumbnailUrl: String? = null,
    val creator: String,
    val sourceId: String,
    val sourceName: String,
    val sourceType: ContentSourceType,
    val contentType: ContentType = ContentType.VIDEO,
    val canonicalUrl: String,
    val streamUrl: String? = null,
    val durationMs: Long? = null,
    val publishedAtEpochMs: Long? = null,
    val category: String = CurioCategories.FOR_YOU,
    val mimeType: String? = null,
    val contentLengthBytes: Long? = null,
    val savedAtEpochMs: Long,
    val lastPositionMs: Long = 0L,
    val lastPlayedAtEpochMs: Long? = null,
    val playCount: Int = 0,
    val isCompleted: Boolean = false,
    val isFavorite: Boolean = false,
    val inWatchLater: Boolean = false,
    val isInboxItem: Boolean = false,
    val userNote: String? = null,
    val viewCount: Long? = null,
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
    val viaTopic: String? = null,
) {
    val topicList: List<String>
        get() = topicsCsv
            ?.split('|')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?: emptyList()

    val isConfirmedLongForm: Boolean
        get() = isLongForm || (durationMs != null && durationMs >= LONG_FORM_DURATION_MS)
    val capabilities: SourceCapabilities
        get() = SourceCapabilities.forSourceType(
            type = sourceType,
            hasDirectStream = !streamUrl.isNullOrBlank(),
        )

    val isAdaptiveStream: Boolean
        get() = isAdaptiveStreamMedia(streamUrl, mimeType)

    val canPlayDirectly: Boolean
        get() = capabilities.supportsDirectPlayback && !streamUrl.isNullOrBlank()

    /**
     * Resolves display thumbnail URL honoring the "Show video frames instead of thumbnails" setting.
     */
    fun effectiveThumbnailUrl(preferVideoFrames: Boolean): String? {
        if (!preferVideoFrames) return thumbnailUrl
        val ytId = resolverKey
            ?.takeIf { it.length == 11 }
            ?: id.takeIf { sourceType == ContentSourceType.HACKERTUBE && it.length == 11 }
        return if (ytId != null) {
            "https://i.ytimg.com/vi/$ytId/hq2.jpg"
        } else {
            thumbnailUrl
        }
    }

    /**
     * Returns true when a cached stream URL has an explicit expiration timestamp that has passed
     * (with a small safety window so playback does not start with an immediately expiring URL).
     */
    fun isStreamExpired(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        val expiresAt = streamExpiresAtEpochMs ?: return false
        return nowEpochMs >= (expiresAt - STREAM_EXPIRY_SAFETY_BUFFER_MS)
    }

    /**
     * Real completion fraction derived solely from recorded playback position and known duration.
     */
    val progressFraction: Float?
        get() {
            val total = durationMs ?: return null
            if (total <= 0L || lastPositionMs <= 0L) return null
            return (lastPositionMs.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        }

    companion object {
        const val STREAM_EXPIRY_SAFETY_BUFFER_MS = 30_000L
        const val LONG_FORM_DURATION_MS = 60L * 60L * 1000L
    }
}

