package com.example.data.remote

import com.example.model.StreamResolution

/**
 * Replaceable extraction seam separating feed discovery from on-demand playback stream resolution.
 *
 * Designed so TeamNewPipe NewPipeExtractor (GPL-3.0-or-later) can be wired here once the pinned
 * upstream commit/SPDX audit is complete, without extracting streams during feed synchronization.
 */
interface VideoStreamExtractor {
    fun supports(canonicalUrl: String): Boolean
    suspend fun extractStream(canonicalUrl: String): StreamResolution
}

/**
 * Default honest implementation used while NewPipeExtractor is not yet linked in the build.
 * Never fabricates playable URLs and never bypasses DRM, authentication, or access restrictions.
 */
class UnlinkedNewPipeExtractor : VideoStreamExtractor {

    override fun supports(canonicalUrl: String): Boolean =
        RssFeedSource.extractYouTubeVideoId(canonicalUrl) != null

    override suspend fun extractStream(canonicalUrl: String): StreamResolution =
        StreamResolution.ExternalOnly(
            canonicalUrl = canonicalUrl,
            reason = "Stream extraction via TeamNewPipe NewPipeExtractor is not linked in this build yet (pending SPDX licence audit & composite build). Open in the official app or browser instead.",
        )
}
