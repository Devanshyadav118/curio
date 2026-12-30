package com.example.data.remote

import com.example.model.ContentItem
import com.example.model.ContentSourceType
import com.example.model.SourceCapabilities
import com.example.model.StreamResolution

/**
 * Replaceable content source contract separating discovery sources from UI and playback.
 * Supports on-demand stream resolution so expiring stream URLs can be refreshed via the owning adapter.
 */
interface ContentSource {
    val sourceType: ContentSourceType
    val capabilities: SourceCapabilities

    suspend fun fetchItems(
        input: String,
        sourceId: String,
        sourceLabel: String?,
        defaultCategory: String,
    ): Result<List<ContentItem>>

    suspend fun resolvePlayableStream(
        item: ContentItem,
        sourceFeedUrl: String?,
        forceRefresh: Boolean,
    ): StreamResolution {
        val url = item.streamUrl
        return if (!url.isNullOrBlank() && item.capabilities.supportsDirectPlayback) {
            StreamResolution.Playable(
                streamUrl = url,
                mimeType = item.mimeType,
                expiresAtEpochMs = item.streamExpiresAtEpochMs,
                resolvedAtEpochMs = item.streamResolvedAtEpochMs ?: System.currentTimeMillis(),
            )
        } else {
            StreamResolution.ExternalOnly(
                canonicalUrl = item.canonicalUrl,
                reason = "This source does not expose a direct playable stream.",
            )
        }
    }
}

