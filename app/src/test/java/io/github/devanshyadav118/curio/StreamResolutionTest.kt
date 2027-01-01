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

import io.github.devanshyadav118.curio.data.remote.ContentSource
import io.github.devanshyadav118.curio.model.ContentItem
import io.github.devanshyadav118.curio.model.ContentSourceType
import io.github.devanshyadav118.curio.model.SourceCapabilities
import io.github.devanshyadav118.curio.model.StreamResolution
import io.github.devanshyadav118.curio.model.isAdaptiveStreamMedia
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamResolutionTest {

    private fun sampleItem(
        sourceType: ContentSourceType = ContentSourceType.DIRECT_URL,
        streamUrl: String? = "https://example.com/talk.mp4",
        mimeType: String? = "video/mp4",
        expiresAtEpochMs: Long? = null,
    ): ContentItem = ContentItem(
        id = "item-1",
        title = "Talk",
        creator = "Speaker",
        sourceId = "src-1",
        sourceName = "Example",
        sourceType = sourceType,
        canonicalUrl = "https://example.com/talk",
        streamUrl = streamUrl,
        mimeType = mimeType,
        savedAtEpochMs = 1_000L,
        streamExpiresAtEpochMs = expiresAtEpochMs,
    )

    @Test
    fun streamExpiry_respectsNullAndSafetyBuffer() {
        val now = 1_000_000L
        assertFalse(sampleItem(expiresAtEpochMs = null).isStreamExpired(now))
        assertFalse(sampleItem(expiresAtEpochMs = now + 60_000L).isStreamExpired(now))
        assertTrue(sampleItem(expiresAtEpochMs = now + 20_000L).isStreamExpired(now))
        assertTrue(sampleItem(expiresAtEpochMs = now - 1_000L).isStreamExpired(now))
    }

    @Test
    fun adaptiveDetection_distinguishesHlsDashFromProgressive() {
        assertTrue(isAdaptiveStreamMedia("https://cdn.example.com/master.m3u8?token=abc", null))
        assertTrue(isAdaptiveStreamMedia("https://cdn.example.com/manifest.mpd", null))
        assertTrue(isAdaptiveStreamMedia("https://cdn.example.com/stream", "application/x-mpegURL"))
        assertTrue(isAdaptiveStreamMedia("https://cdn.example.com/stream", "application/dash+xml"))
        assertTrue(sampleItem(streamUrl = "https://cdn.example.com/live.m3u8", mimeType = null).isAdaptiveStream)

        assertFalse(isAdaptiveStreamMedia("https://cdn.example.com/lecture.mp4", "video/mp4"))
        assertFalse(isAdaptiveStreamMedia("https://cdn.example.com/podcast.mp3", "audio/mpeg"))
        assertFalse(sampleItem(streamUrl = "https://cdn.example.com/lecture.mp4").isAdaptiveStream)
    }

    @Test
    fun contentSourceDefaultResolver_returnsExternalOnlyForYoutubeLinks() = runTest {
        val source = object : ContentSource {
            override val sourceType = ContentSourceType.YOUTUBE_LINK
            override val capabilities = SourceCapabilities(supportsExternalPlayback = true)
            override suspend fun fetchItems(
                input: String,
                sourceId: String,
                sourceLabel: String?,
                defaultCategory: String,
            ) = Result.success(emptyList<ContentItem>())
        }

        val ytItem = sampleItem(
            sourceType = ContentSourceType.YOUTUBE_LINK,
            streamUrl = null,
            mimeType = null,
        )
        val result = source.resolvePlayableStream(ytItem, sourceFeedUrl = null, forceRefresh = false)
        assertTrue(result is StreamResolution.ExternalOnly)
    }
}
