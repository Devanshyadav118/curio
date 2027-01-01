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
 * Rich domain models backing the complete native HackerTube catalogue experience inside Curio.
 */
data class HackerTubeTopic(
    val id: String,
    val name: String,
    val areaId: String,
    val areaName: String,
    val description: String? = null,
    val videoCount: Int = 0,
    val areaCount: Int = 0,
)

data class HackerTubeMention(
    val id: String,
    val videoId: String,
    val stance: String? = null,
    val quote: String? = null,
    val commentText: String? = null,
    val author: String? = null,
    val hnUrl: String? = null,
    val mentionedAtEpochMs: Long? = null,
)

data class HackerTubePlaylistSummary(
    val slug: String,
    val title: String,
    val pitch: String,
    val tier: String = "deep",
    val kind: String? = null,
    val minutes: Int = 0,
    val count: Int = 0,
    val coverVideoIds: List<String> = emptyList(),
)

data class HackerTubePlaylistItem(
    val item: ContentItem,
    val note: String? = null,
)

data class HackerTubePlaylistDetail(
    val slug: String,
    val title: String,
    val tier: String = "deep",
    val pitch: String = "",
    val intro: String = "",
    val minutes: Int = 0,
    val videos: List<HackerTubePlaylistItem> = emptyList(),
)

data class HackerTubeStats(
    val videos: Int,
    val comments: Int,
    val recommenders: Int,
    val firstYear: String? = null,
    val lastYear: String? = null,
    val areas: Int = 0,
    val categories: Int = 0,
)

data class HackerTubeExportManifest(
    val name: String,
    val generated: String,
    val videos: Int,
    val mentions: Int,
    val zipBytes: Long?,
)

/**
 * Filter and sort options matching `https://hackertube.org` query parameters.
 * Empty values mean unfiltered / default ordering.
 */
data class HackerTubeFilterState(
    val date: String = "",
    val type: String = "",
    val duration: String = "",
    val gemsOnly: Boolean = false,
    val evergreenOnly: Boolean = false,
    val sort: String = "",
) {
    val hasActiveFilters: Boolean
        get() = date.isNotBlank() ||
            type.isNotBlank() ||
            duration.isNotBlank() ||
            gemsOnly ||
            evergreenOnly ||
            sort.isNotBlank()

    val activeCount: Int
        get() = listOf(
            date.isNotBlank(),
            type.isNotBlank(),
            duration.isNotBlank(),
            gemsOnly,
            evergreenOnly,
            sort.isNotBlank(),
        ).count { it }

    companion object {
        val DATE_OPTIONS = listOf(
            "year" to "Past year",
            "2020s" to "2020s",
            "2010s" to "2010s",
            "2000s" to "2000s",
        )
        val TYPE_OPTIONS = listOf(
            "talk" to "Talk",
            "lecture" to "Lecture",
            "explainer" to "Explainer",
            "tutorial" to "Tutorial",
            "documentary" to "Documentary",
            "interview" to "Interview",
            "demo" to "Demo",
            "commentary" to "Commentary",
            "comedy" to "Comedy",
            "music" to "Music",
        )
        val DURATION_OPTIONS = listOf(
            "short" to "Under 4 min",
            "medium" to "4–20 min",
            "long" to "20–60 min",
            "xlong" to "Over 1 hour",
        )
        val SORT_OPTIONS = listOf(
            "" to "Best first",
            "recent" to "Recently recommended",
            "date" to "Upload date",
            "old" to "Oldest first",
            "views" to "View count",
            "liked" to "Like ratio",
            "hn" to "Most recommended",
        )
        val SEARCH_SORT_OPTIONS = listOf(
            "" to "Relevance",
            "hn" to "Most recommended",
        )
    }
}

object HackerTubeStances {
    fun displayLabel(raw: String?): String? = when (raw?.trim()?.lowercase()) {
        "strong_rec", "strong" -> "Strongly recommends"
        "rec", "endorsement" -> "Recommends"
        "reference", "cite" -> "Cites"
        "joke" -> "Joke"
        "critical" -> "Critical"
        null, "" -> null
        else -> raw.replace('_', ' ').replaceFirstChar(Char::uppercase)
    }

    /** Formats HackerTube's `[VIDEO]` and `[LINK]` comment markers for readable display. */
    fun formatCommentText(raw: String): String =
        raw.replace("[VIDEO]", "▶ this video")
            .replace("[LINK]", "link")
}

data class DatasetImportState(
    val sourceId: String,
    val status: String = STATUS_IDLE,
    val phase: String? = null,
    val progressPercent: Int = 0,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long? = null,
    val videosImported: Int = 0,
    val mentionsImported: Int = 0,
    val topicsImported: Int = 0,
    val relatedImported: Int = 0,
    val lastEtag: String? = null,
    val lastModified: String? = null,
    val lastCompletedAtEpochMs: Long? = null,
    val lastError: String? = null,
    val activeBackend: String? = null,
    val manifestGenerated: String? = null,
    val manifestVideos: Int? = null,
    val manifestMentions: Int? = null,
    val manifestZipBytes: Long? = null,
    val newlyAddedVideos: Int = 0,
) {
    val isInProgress: Boolean
        get() = status == STATUS_DOWNLOADING || status == STATUS_IMPORTING

    companion object {
        const val STATUS_IDLE = "idle"
        const val STATUS_DOWNLOADING = "downloading"
        const val STATUS_IMPORTING = "importing"
        const val STATUS_COMPLETED = "completed"
        const val STATUS_FAILED = "failed"

        const val BACKEND_LIVE_API = "api"
        const val BACKEND_OFFICIAL_DATASET = "dataset"
        const val BACKEND_CACHE = "cache"
    }
}

/**
 * Transparent snapshot of local, account-free recommendation state signals.
 */
data class RecommendationSignalsSummary(
    val likedCount: Int = 0,
    val watchedCount: Int = 0,
    val dismissedCount: Int = 0,
    val topTopics: List<String> = emptyList(),
)

/**
 * Metadata discovered lazily when NewPipeExtractor inspects a YouTube video on demand.
 */
data class ExtractedVideoMetadata(
    val canonicalUrl: String,
    val durationMs: Long? = null,
    val viewCount: Long? = null,
    val thumbnailUrl: String? = null,
    val description: String? = null,
    val uploaderName: String? = null,
)
