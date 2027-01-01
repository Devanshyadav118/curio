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

package io.github.devanshyadav118.curio

import io.github.devanshyadav118.curio.data.recommendation.HackerTubeRecommendationEngine
import io.github.devanshyadav118.curio.model.ContentItem
import io.github.devanshyadav118.curio.model.ContentSourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HackerTubeRecommendationEngineTest {

    private fun sampleItem(
        id: String,
        creator: String = "Channel $id",
        category: String = "General",
        topicsCsv: String? = null,
        score: Double? = 1.0,
        mentionCount: Int? = 1,
        lastMentionedAt: Long? = 1_000L,
        durationMs: Long? = null,
        isLongForm: Boolean = false,
        isFavorite: Boolean = false,
        isDismissed: Boolean = false,
        isCompleted: Boolean = false,
        lastPlayedAt: Long? = null,
    ) = ContentItem(
        id = id,
        title = "Video $id",
        creator = creator,
        sourceId = "builtin_hackertube",
        sourceName = "HackerTube",
        sourceType = ContentSourceType.HACKERTUBE,
        canonicalUrl = "https://www.youtube.com/watch?v=$id",
        resolverKey = id,
        savedAtEpochMs = 1_000L,
        category = category,
        topicsCsv = topicsCsv,
        recommendationScore = score,
        mentionCount = mentionCount,
        lastMentionedAtEpochMs = lastMentionedAt,
        durationMs = durationMs,
        isLongForm = isLongForm,
        isFavorite = isFavorite,
        isDismissed = isDismissed,
        isCompleted = isCompleted,
        lastPlayedAtEpochMs = lastPlayedAt,
    )

    @Test
    fun rankForYou_boostsLikedTopicsAndRelatedGraph_excludesDismissed_demotesCompleted() {
        val liked = sampleItem("L1", category = "Compilers", topicsCsv = "Compilers|LLVM", isFavorite = true, isCompleted = true, lastPlayedAt = 500L)
        val related = sampleItem("R1", category = "Systems", topicsCsv = "Systems", score = 1.0)
        val matchingTopic = sampleItem("T1", category = "Compilers", topicsCsv = "Compilers", score = 1.0)
        val unrelated = sampleItem("U1", category = "Cooking", topicsCsv = "Cooking", score = 2.0)
        val dismissed = sampleItem("D1", category = "Compilers", topicsCsv = "Compilers", score = 100.0, isDismissed = true)

        val ranked = HackerTubeRecommendationEngine.rankForYou(
            items = listOf(unrelated, dismissed, liked, related, matchingTopic),
            relatedAdjacency = mapOf("L1" to setOf("R1")),
        )

        val ids = ranked.map { it.id }
        assertFalse(ids.contains("D1"))
        assertTrue(ids.indexOf("R1") < ids.indexOf("U1"))
        assertTrue(ids.indexOf("T1") < ids.indexOf("U1"))
        assertTrue(ids.indexOf("T1") < ids.indexOf("L1")) // completed liked item is demoted behind fresh match
    }

    @Test
    fun rankRecentlyRecommended_ordersByMentionTimestamp() {
        val old = sampleItem("old", lastMentionedAt = 100L)
        val newest = sampleItem("new", lastMentionedAt = 900L)
        val mid = sampleItem("mid", lastMentionedAt = 500L)
        val dismissed = sampleItem("bad", lastMentionedAt = 1_000L, isDismissed = true)

        val ranked = HackerTubeRecommendationEngine.rankRecentlyRecommended(listOf(old, dismissed, newest, mid))
        assertEquals(listOf("new", "mid", "old"), ranked.map { it.id })
    }

    @Test
    fun filterLongs_includesOnlyConfirmedLongFormVideos() {
        val unknownDuration = sampleItem("u", durationMs = null, isLongForm = false)
        val shortTalk = sampleItem("s", durationMs = 20 * 60_000L, isLongForm = false)
        val hourTalk = sampleItem("h", durationMs = 65 * 60_000L, isLongForm = false)
        val flaggedLong = sampleItem("f", durationMs = null, isLongForm = true)

        val longs = HackerTubeRecommendationEngine.filterLongs(
            listOf(unknownDuration, shortTalk, hourTalk, flaggedLong),
        )
        assertEquals(listOf("h", "f"), longs.map { it.id })
    }

    @Test
    fun summarizeSignals_countsRealUserState() {
        val items = listOf(
            sampleItem("1", topicsCsv = "Rust|Systems", isFavorite = true, lastPlayedAt = 10L),
            sampleItem("2", topicsCsv = "Systems", isFavorite = true),
            sampleItem("3", isDismissed = true),
            sampleItem("4", isCompleted = true),
        )
        val summary = HackerTubeRecommendationEngine.summarizeSignals(items)
        assertEquals(2, summary.likedCount)
        assertEquals(2, summary.watchedCount)
        assertEquals(1, summary.dismissedCount)
        assertEquals("Systems", summary.topTopics.first())
    }

    @Test
    fun matchesTopic_matchesAreaNameSlugCategoryAndTag() {
        val mlItem = sampleItem(
            id = "VMj-3S1tku0",
            category = "Machine learning & deep learning",
            topicsCsv = "Machine learning & deep learning|micrograd|autograd",
        ).copy(areaName = "AI, Machine Learning & Data")

        assertTrue(HackerTubeRecommendationEngine.matchesTopic(mlItem, "AI, Machine Learning & Data"))
        assertTrue(HackerTubeRecommendationEngine.matchesTopic(mlItem, "ai-machine-learning-data"))
        assertTrue(HackerTubeRecommendationEngine.matchesTopic(mlItem, "machine-learning-deep-learning"))
        assertTrue(HackerTubeRecommendationEngine.matchesTopic(mlItem, "micrograd"))
        assertFalse(HackerTubeRecommendationEngine.matchesTopic(mlItem, "Cooking"))
    }

    @Test
    fun applyFiltersAndSort_filtersDurationGemsAndSortsByViews() {
        val shortGem = sampleItem("s", durationMs = 2 * 60_000L).copy(viewCount = 12_000L)
        val mediumPopular = sampleItem("m", durationMs = 15 * 60_000L).copy(viewCount = 500_000L)
        val xlongGem = sampleItem("x", durationMs = 70 * 60_000L).copy(viewCount = 45_000L)

        val gems = HackerTubeRecommendationEngine.applyFiltersAndSort(
            listOf(shortGem, mediumPopular, xlongGem),
            io.github.devanshyadav118.curio.model.HackerTubeFilterState(gemsOnly = true, sort = "views"),
        )
        assertEquals(listOf("x", "s"), gems.map { it.id })

        val longs = HackerTubeRecommendationEngine.applyFiltersAndSort(
            listOf(shortGem, mediumPopular, xlongGem),
            io.github.devanshyadav118.curio.model.HackerTubeFilterState(duration = "xlong"),
        )
        assertEquals(listOf("x"), longs.map { it.id })
    }

    @Test
    fun applyFiltersAndSort_supportsTypeEvergreenLikeRatioAndHiddenGems() {
        val highRatioLecture = sampleItem("lec1").copy(
            contentTypeLabel = "lecture",
            shelfLife = "evergreen",
            viewCount = 10_000L,
            likesCount = 1_200L,
        )
        val lowRatioLecture = sampleItem("lec2").copy(
            contentTypeLabel = "lecture",
            shelfLife = "evergreen",
            viewCount = 50_000L,
            likesCount = 1_000L,
        )
        val newsDemo = sampleItem("demo").copy(
            contentTypeLabel = "demo",
            shelfLife = "timely",
            viewCount = 250_000L,
            likesCount = 15_000L,
        )

        val filtered = HackerTubeRecommendationEngine.applyFiltersAndSort(
            listOf(lowRatioLecture, newsDemo, highRatioLecture),
            io.github.devanshyadav118.curio.model.HackerTubeFilterState(
                type = "lecture",
                evergreenOnly = true,
                sort = "liked",
            ),
        )
        assertEquals(listOf("lec1", "lec2"), filtered.map { it.id })

        val hiddenGems = HackerTubeRecommendationEngine.filterHiddenGems(
            listOf(lowRatioLecture, newsDemo, highRatioLecture),
        )
        assertEquals(listOf("lec2", "lec1"), hiddenGems.map { it.id })
    }
}
