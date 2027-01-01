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

enum class ContentSourceType(val storageKey: String, val displayLabel: String) {
    HACKERTUBE("hackertube", "HackerTube"),
    RSS("rss", "RSS"),
    DIRECT_URL("direct_url", "Direct"),
    LOCAL("local", "Local"),
    SHARED_LINK("shared_link", "Web"),
    YOUTUBE_LINK("youtube_link", "YouTube");

    companion object {
        fun fromStorageKey(key: String): ContentSourceType =
            entries.firstOrNull { it.storageKey == key } ?: DIRECT_URL
    }
}

enum class ContentType(val storageKey: String) {
    VIDEO("video"),
    AUDIO("audio"),
    ARTICLE("article"),
    LINK("link");

    companion object {
        fun fromStorageKey(key: String): ContentType =
            entries.firstOrNull { it.storageKey == key } ?: VIDEO
    }
}

data class SourceCapabilities(
    val supportsSearch: Boolean = false,
    val supportsFeed: Boolean = false,
    val supportsDirectPlayback: Boolean = false,
    val supportsExternalPlayback: Boolean = true,
    val supportsDownload: Boolean = false,
    val supportsSubtitles: Boolean = false,
    val supportsChapters: Boolean = false,
) {
    companion object {
        fun forSourceType(type: ContentSourceType, hasDirectStream: Boolean): SourceCapabilities =
            when (type) {
                ContentSourceType.LOCAL -> SourceCapabilities(
                    supportsDirectPlayback = true,
                    supportsExternalPlayback = true,
                    supportsDownload = false,
                )
                ContentSourceType.DIRECT_URL -> SourceCapabilities(
                    supportsDirectPlayback = hasDirectStream,
                    supportsExternalPlayback = true,
                    supportsDownload = hasDirectStream,
                )
                ContentSourceType.RSS -> SourceCapabilities(
                    supportsFeed = true,
                    supportsDirectPlayback = hasDirectStream,
                    supportsExternalPlayback = true,
                    supportsDownload = hasDirectStream,
                )
                ContentSourceType.HACKERTUBE -> SourceCapabilities(
                    supportsSearch = true,
                    supportsFeed = true,
                    supportsDirectPlayback = hasDirectStream,
                    supportsExternalPlayback = true,
                    supportsDownload = hasDirectStream,
                )
                ContentSourceType.YOUTUBE_LINK -> SourceCapabilities(
                    supportsDirectPlayback = false,
                    supportsExternalPlayback = true,
                    supportsDownload = false,
                )
                ContentSourceType.SHARED_LINK -> SourceCapabilities(
                    supportsDirectPlayback = hasDirectStream,
                    supportsExternalPlayback = true,
                    supportsDownload = false,
                )
            }
    }
}

object CurioCategories {
    const val FOR_YOU = "For You"
    const val RECENT = "Recent"
    const val LONGS = "Longs"
    const val HIDDEN_GEMS = "Hidden gems"
    const val ALL_VIDEOS = "All videos"
    val COLLECTION_CHIPS = listOf(FOR_YOU, RECENT, LONGS, HIDDEN_GEMS, ALL_VIDEOS)
    val ALL_TOPICS = listOf(
        FOR_YOU,
        "Technology",
        "Science",
        "AI",
        "History",
        "Design",
        "Music",
        "General Knowledge",
    )
}

/**
 * Result of resolving a playable stream on demand through its owning source adapter.
 * Ensures Curio never relies indefinitely on expiring stream URLs cached in Room.
 */
sealed interface StreamResolution {
    data class Playable(
        val streamUrl: String,
        val mimeType: String? = null,
        val expiresAtEpochMs: Long? = null,
        val resolvedAtEpochMs: Long = System.currentTimeMillis(),
        val isOffline: Boolean = false,
    ) : StreamResolution

    data class ExternalOnly(
        val canonicalUrl: String,
        val reason: String,
    ) : StreamResolution

    data class Unavailable(
        val reason: String,
    ) : StreamResolution

    data class Restricted(
        val canonicalUrl: String,
        val reason: String,
    ) : StreamResolution
}

fun isAdaptiveStreamMedia(url: String?, mimeType: String?): Boolean {
    val cleanUrl = url?.substringBefore('?')?.substringBefore('#')?.lowercase().orEmpty()
    val cleanMime = mimeType?.lowercase().orEmpty()
    return cleanUrl.endsWith(".m3u8") ||
        cleanUrl.endsWith(".mpd") ||
        cleanMime.contains("mpegurl") ||
        cleanMime.contains("dash+xml")
}

