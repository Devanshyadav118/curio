package com.example.data.recommendation

import com.example.model.ContentItem
import com.example.model.CurioCategories
import com.example.model.RecommendationSignalsSummary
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

    private fun matchesTopic(item: ContentItem, topicFilter: String?): Boolean {
        if (topicFilter.isNullOrBlank() ||
            topicFilter.equals(CurioCategories.FOR_YOU, true) ||
            topicFilter.equals(CurioCategories.RECENT, true) ||
            topicFilter.equals(CurioCategories.LONGS, true)
        ) {
            return true
        }
        val normalized = topicFilter.trim().lowercase()
        return item.category.equals(topicFilter, ignoreCase = true) ||
            item.areaName?.equals(topicFilter, ignoreCase = true) == true ||
            item.topicList.any { it.lowercase() == normalized }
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
