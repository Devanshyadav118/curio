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

package io.github.devanshyadav118.curio.data.remote

import io.github.devanshyadav118.curio.model.ExtractedStream
import io.github.devanshyadav118.curio.model.ResolvedStreamBundle
import io.github.devanshyadav118.curio.model.StreamBundle
import io.github.devanshyadav118.curio.model.StreamResolution
import io.github.devanshyadav118.curio.model.isAdaptiveStreamMedia

/**
 * Replaceable extraction seam separating feed discovery from on-demand playback stream resolution.
 */
interface VideoStreamExtractor {
    fun supports(canonicalUrl: String): Boolean
    suspend fun extractStream(canonicalUrl: String): StreamResolution

    suspend fun extractStreamBundle(canonicalUrl: String): ResolvedStreamBundle {
        return when (val legacy = extractStream(canonicalUrl)) {
            is StreamResolution.Playable -> {
                val url = legacy.streamUrl
                val mime = legacy.mimeType ?: "video/mp4"
                val isDash = url.substringBefore('?').lowercase().endsWith(".mpd") || mime.contains("dash+xml", ignoreCase = true)
                val isHls = url.substringBefore('?').lowercase().endsWith(".m3u8") || mime.contains("mpegurl", ignoreCase = true)
                ResolvedStreamBundle.Success(
                    StreamBundle(
                        canonicalUrl = canonicalUrl,
                        dashMpdUrl = if (isDash) url else null,
                        hlsUrl = if (isHls) url else null,
                        muxedStream = if (!isDash && !isHls && !isAdaptiveStreamMedia(url, mime)) {
                            ExtractedStream(url = url, mimeType = mime)
                        } else null,
                        expiresAtEpochMs = legacy.expiresAtEpochMs,
                        resolvedAtEpochMs = legacy.resolvedAtEpochMs,
                    ),
                )
            }
            is StreamResolution.ExternalOnly -> ResolvedStreamBundle.ExternalOnly(legacy.canonicalUrl, legacy.reason)
            is StreamResolution.Restricted -> ResolvedStreamBundle.Restricted(legacy.canonicalUrl, legacy.reason)
            is StreamResolution.Unavailable -> ResolvedStreamBundle.Unavailable(legacy.reason)
        }
    }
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
