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

package io.github.devanshyadav118.curio.data.recommendation

import io.github.devanshyadav118.curio.data.remote.HackerTubeApiClient
import io.github.devanshyadav118.curio.model.ContentItem
import io.github.devanshyadav118.curio.model.CurioCategories
import io.github.devanshyadav118.curio.model.HackerTubeFilterState
import io.github.devanshyadav118.curio.model.RecommendationSignalsSummary
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlin.math.ln

/**
 * Transparent, account-free local recommendation ranker inspired by HackerTube's
 * local-state personalization philosophy:
 *
 * - **Dismissed videos** are excluded from For You and Recent feeds.
 * - **Liked videos** boost matching topics, creators, and direct `related.jsonl` neighbors.
 * - **Watch history** mildly boosts preferred topics while demoting already-completed videos
 *   so fresh discoveries appear first.
 * - **Recently Recommended** sorts strictly by real HN mention timestamps when available.
 * - **Longs** includes only videos confirmed long-form (>= 60 min or explicit API/dataset flag).
 */
object HackerTubeRecommendationEngine {

    fun rankForYou(
        items: List<ContentItem>,
        relatedAdjacency: Map<String, Set<String>> = emptyMap(),
        topicFilter: String? = null,
    ): List<ContentItem> {
        val visible = items.filter { item ->
            !item.isDismissed && matchesTopic(item, topicFilter)
        }
        if (visible.isEmpty()) return emptyList()

        val likedItems = items.filter { it.isFavorite && !it.isDismissed }
        val watchedItems = items.filter { it.playCount > 0 || it.lastPlayedAtEpochMs != null }

        val topicWeights = HashMap<String, Double>()
        val creatorWeights = HashMap<String, Double>()
        val relatedBoostIds = HashSet<String>()

        likedItems.forEach { liked ->
            val key = liked.resolverKey ?: liked.id
            relatedAdjacency[key]?.let(relatedBoostIds::addAll)
            relatedAdjacency[liked.id]?.let(relatedBoostIds::addAll)
            liked.topicList.forEach { t ->
                val norm = t.lowercase()
                topicWeights[norm] = (topicWeights[norm] ?: 0.0) + 3.0
            }
            if (liked.category.isNotBlank() && !liked.category.equals(CurioCategories.FOR_YOU, true)) {
                val norm = liked.category.lowercase()
                topicWeights[norm] = (topicWeights[norm] ?: 0.0) + 1.5
            }
            val creator = liked.creator.lowercase()
            if (creator.isNotBlank()) creatorWeights[creator] = (creatorWeights[creator] ?: 0.0) + 2.5
        }

        watchedItems.forEach { watched ->
            watched.topicList.forEach { t ->
                val norm = t.lowercase()
                topicWeights[norm] = (topicWeights[norm] ?: 0.0) + 0.75
            }
            val creator = watched.creator.lowercase()
            if (creator.isNotBlank()) creatorWeights[creator] = (creatorWeights[creator] ?: 0.0) + 0.5
        }

        val scored = visible.map { item ->
            val baseScore = (item.recommendationScore ?: 0.0)
            val mentionBonus = item.mentionCount?.takeIf { it > 0 }?.let { ln(it.toDouble() + 1.0) * 1.2 } ?: 0.0

            val topicAffinity = item.topicList.sumOf { topicWeights[it.lowercase()] ?: 0.0 } +
                (topicWeights[item.category.lowercase()] ?: 0.0) * 0.5
            val creatorAffinity = creatorWeights[item.creator.lowercase()] ?: 0.0
            val key = item.resolverKey ?: item.id
            val relatedBonus = if (key in relatedBoostIds || item.id in relatedBoostIds) 4.0 else 0.0

            val watchedPenalty = when {
                item.isCompleted -> -12.0
                item.lastPlayedAtEpochMs != null -> -2.0
                else -> 0.0
            }

            item to (baseScore + mentionBonus + topicAffinity + creatorAffinity + relatedBonus + watchedPenalty)
        }.sortedWith(
            compareByDescending<Pair<ContentItem, Double>> { it.second }
                .thenByDescending { it.first.lastMentionedAtEpochMs ?: it.first.publishedAtEpochMs ?: 0L },
        )

        return applyLightCreatorDiversity(scored.map { it.first })
    }

    fun rankRecentlyRecommended(
        items: List<ContentItem>,
        topicFilter: String? = null,
    ): List<ContentItem> =
        items
            .filter { !it.isDismissed && matchesTopic(it, topicFilter) }
            .sortedWith(
                compareByDescending<ContentItem> { it.lastMentionedAtEpochMs ?: 0L }
                    .thenByDescending { it.publishedAtEpochMs ?: 0L }
                    .thenByDescending { it.recommendationScore ?: 0.0 }
                    .thenByDescending { it.savedAtEpochMs },
            )

    fun filterLongs(
        items: List<ContentItem>,
        topicFilter: String? = null,
    ): List<ContentItem> =
        items
            .filter { !it.isDismissed && it.isConfirmedLongForm && matchesTopic(it, topicFilter) }
            .sortedWith(
                compareByDescending<ContentItem> { it.durationMs ?: 0L }
                    .thenByDescending { it.recommendationScore ?: 0.0 },
            )

    fun filterHiddenGems(
        items: List<ContentItem>,
        topicFilter: String? = null,
    ): List<ContentItem> =
        items
            .filter { !it.isDismissed && (it.viewCount != null && it.viewCount < 100_000L) && matchesTopic(it, topicFilter) }
            .sortedWith(
                compareByDescending<ContentItem> { it.recommendationScore ?: 0.0 }
                    .thenByDescending { it.mentionCount ?: 0 },
            )

    /**
     * Applies HackerTube-compatible filter & sort criteria strictly against real known fields.
     * Items missing a required timestamp/duration/viewCount are excluded only when that filter is active.
     */
    fun applyFiltersAndSort(
        items: List<ContentItem>,
        filters: HackerTubeFilterState,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): List<ContentItem> {
        if (!filters.hasActiveFilters) return items
        val oneYearAgoMs = Instant.ofEpochMilli(nowEpochMs).minus(365, ChronoUnit.DAYS).toEpochMilli()

        val filtered = items.filter { item ->
            val matchesDate = when (filters.date) {
                "" -> true
                "year" -> (item.publishedAtEpochMs ?: 0L) >= oneYearAgoMs
                "2020s" -> publishYear(item) in 2020..2029
                "2010s" -> publishYear(item) in 2010..2019
                "2000s" -> publishYear(item) in 2000..2009
                else -> true
            }
            val matchesType = filters.type.isBlank() ||
                item.contentTypeLabel.equals(filters.type, ignoreCase = true) ||
                item.contentType.storageKey.equals(filters.type, ignoreCase = true)
            val matchesDuration = when (filters.duration) {
                "" -> true
                "short" -> item.durationMs != null && item.durationMs < 4 * 60_000L
                "medium" -> item.durationMs != null && item.durationMs in (4 * 60_000L)..(20 * 60_000L)
                "long" -> item.durationMs != null && item.durationMs in (20 * 60_000L + 1L)..(60 * 60_000L)
                "xlong" -> item.isConfirmedLongForm
                else -> true
            }
            val matchesGems = !filters.gemsOnly || (item.viewCount != null && item.viewCount < 100_000L)
            val matchesEvergreen = !filters.evergreenOnly || item.shelfLife.equals("evergreen", ignoreCase = true)
            matchesDate && matchesType && matchesDuration && matchesGems && matchesEvergreen
        }

        return when (filters.sort) {
            "recent" -> filtered.sortedWith(
                compareByDescending<ContentItem> { it.lastMentionedAtEpochMs ?: 0L }
                    .thenByDescending { it.publishedAtEpochMs ?: 0L }
                    .thenByDescending { it.recommendationScore ?: 0.0 },
            )
            "date" -> filtered.sortedByDescending { it.publishedAtEpochMs ?: 0L }
            "old" -> filtered.sortedWith(
                compareBy<ContentItem> { it.publishedAtEpochMs == null }
                    .thenBy { it.publishedAtEpochMs ?: Long.MAX_VALUE },
            )
            "views" -> filtered.sortedByDescending { it.viewCount ?: -1L }
            "liked" -> filtered.sortedWith(
                compareByDescending<ContentItem> { item ->
                    val views = item.viewCount?.takeIf { it > 0L } ?: return@compareByDescending -1.0
                    val likes = item.likesCount?.toDouble() ?: return@compareByDescending -1.0
                    likes / views.toDouble()
                }.thenByDescending { it.likesCount ?: -1L },
            )
            "hn" -> filtered.sortedWith(
                compareByDescending<ContentItem> { it.mentionCount ?: 0 }
                    .thenByDescending { it.recommendationScore ?: 0.0 },
            )
            else -> filtered
        }
    }

    private fun publishYear(item: ContentItem): Int? {
        val ms = item.publishedAtEpochMs ?: return null
        return Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).year
    }

    fun summarizeSignals(items: List<ContentItem>): RecommendationSignalsSummary {
        val liked = items.filter { it.isFavorite }
        val watched = items.filter { it.lastPlayedAtEpochMs != null || it.playCount > 0 || it.isCompleted }
        val dismissed = items.filter { it.isDismissed }

        val topicCounts = HashMap<String, Int>()
        liked.forEach { item ->
            val tags = item.topicList.ifEmpty {
                listOf(item.category).filter { it.isNotBlank() && !it.equals(CurioCategories.FOR_YOU, true) }
            }
            tags.forEach { tag -> topicCounts[tag] = (topicCounts[tag] ?: 0) + 1 }
        }
        val topTopics = topicCounts.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { it.key }

        return RecommendationSignalsSummary(
            likedCount = liked.size,
            watchedCount = watched.size,
            dismissedCount = dismissed.size,
            topTopics = topTopics,
        )
    }

    fun matchesTopic(item: ContentItem, topicFilter: String?): Boolean {
        if (topicFilter.isNullOrBlank() ||
            topicFilter.equals(CurioCategories.FOR_YOU, true) ||
            topicFilter.equals(CurioCategories.RECENT, true) ||
            topicFilter.equals(CurioCategories.LONGS, true) ||
            topicFilter.equals(CurioCategories.HIDDEN_GEMS, true) ||
            topicFilter.equals(CurioCategories.ALL_VIDEOS, true)
        ) {
            return true
        }
        val normalized = topicFilter.trim().lowercase()
        val slug = HackerTubeApiClient.slugify(normalized)
        return item.category.equals(topicFilter, ignoreCase = true) ||
            HackerTubeApiClient.slugify(item.category) == slug ||
            item.areaName?.equals(topicFilter, ignoreCase = true) == true ||
            item.areaName?.let { HackerTubeApiClient.slugify(it) == slug } == true ||
            item.topicList.any { it.equals(topicFilter, ignoreCase = true) || HackerTubeApiClient.slugify(it) == slug }
    }

    private fun applyLightCreatorDiversity(ordered: List<ContentItem>): List<ContentItem> {
        if (ordered.size <= 6) return ordered
        val result = ArrayList<ContentItem>(ordered.size)
        val deferred = ArrayList<ContentItem>()
        val creatorCounts = HashMap<String, Int>()

        ordered.forEachIndexed { idx, item ->
            val creator = item.creator.lowercase()
            val count = creatorCounts[creator] ?: 0
            if (idx < 24 && count >= 2) {
                deferred.add(item)
            } else {
                creatorCounts[creator] = count + 1
                result.add(item)
            }
        }
        result.addAll(deferred)
        return result
    }
}
