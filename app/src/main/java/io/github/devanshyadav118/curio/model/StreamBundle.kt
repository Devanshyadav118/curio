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
 * Single extracted media stream variant returned by [io.github.devanshyadav118.curio.data.remote.VideoStreamExtractor].
 */
data class ExtractedStream(
    val url: String,
    val mimeType: String,
    val height: Int? = null,
    val bitrate: Int? = null,
    val isVideoOnly: Boolean = false,
)

/**
 * Subtitle/caption track metadata returned alongside extracted streams.
 */
data class ExtractedSubtitle(
    val url: String,
    val mimeType: String,
    val language: String? = null,
    val label: String? = null,
)

/**
 * Chapter marker metadata extracted from a video's stream segments.
 */
data class ExtractedChapter(
    val startMs: Long,
    val title: String? = null,
    val thumbnailUrl: String? = null,
)

/**
 * Complete extracted stream bundle separating DASH, HLS, separate adaptive video/audio pairs,
 * muxed progressive fallback, subtitles, chapters, and metadata for NewPlayer's MediaRepository.
 */
data class StreamBundle(
    val canonicalUrl: String,
    val title: String? = null,
    val creator: String? = null,
    val thumbnailUrl: String? = null,
    val durationMs: Long? = null,
    val dashMpdUrl: String? = null,
    val hlsUrl: String? = null,
    val videoOnlyStream: ExtractedStream? = null,
    val audioOnlyStream: ExtractedStream? = null,
    val muxedStream: ExtractedStream? = null,
    val subtitles: List<ExtractedSubtitle> = emptyList(),
    val chapters: List<ExtractedChapter> = emptyList(),
    val expiresAtEpochMs: Long? = null,
    val resolvedAtEpochMs: Long = System.currentTimeMillis(),
) {
    fun isExpired(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        val expiresAt = expiresAtEpochMs ?: return false
        return nowEpochMs >= (expiresAt - ContentItem.STREAM_EXPIRY_SAFETY_BUFFER_MS)
    }

    val hasAnyPlayableSource: Boolean
        get() = !dashMpdUrl.isNullOrBlank() ||
            !hlsUrl.isNullOrBlank() ||
            (videoOnlyStream != null && audioOnlyStream != null) ||
            muxedStream != null
}

sealed interface ResolvedStreamBundle {
    data class Success(val bundle: StreamBundle) : ResolvedStreamBundle

    data class ExternalOnly(
        val canonicalUrl: String,
        val reason: String,
        val category: PlaybackErrorCategory = PlaybackErrorCategory.UNAVAILABLE_DELETED,
        val technicalDetails: String? = null,
    ) : ResolvedStreamBundle

    data class Restricted(
        val canonicalUrl: String,
        val reason: String,
        val category: PlaybackErrorCategory = PlaybackErrorClassifier.classifyText(reason),
        val technicalDetails: String? = null,
    ) : ResolvedStreamBundle

    data class Unavailable(
        val reason: String,
        val category: PlaybackErrorCategory = PlaybackErrorClassifier.classifyText(reason),
        val technicalDetails: String? = null,
    ) : ResolvedStreamBundle
}
