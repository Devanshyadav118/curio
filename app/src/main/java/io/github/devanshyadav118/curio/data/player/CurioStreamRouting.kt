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

package io.github.devanshyadav118.curio.data.player

import android.net.Uri
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import io.github.devanshyadav118.curio.model.ExtractedSubtitle
import io.github.devanshyadav118.curio.model.StreamBundle
import java.io.File

/**
 * Set on [MediaItem.LocalConfiguration.tag] when playback requires merging separate
 * video-only and audio-only streams via [MergingMediaSourceFactory].
 *
 * Matches TeamNewPipe NewPlayer's documented MediaRepository contract.
 */
data class MergedStreams(val streams: List<MediaItem>)

/**
 * Explicit routing result differentiating local files, adaptive DASH/HLS manifests,
 * separate merged video+audio pairs, and muxed progressive streams.
 */
sealed interface StreamRoute {
    data class LocalFile(
        val uriString: String,
        val mimeType: String?,
    ) : StreamRoute

    data class DashManifest(
        val url: String,
        val mimeType: String = MimeTypes.APPLICATION_MPD,
        val subtitles: List<ExtractedSubtitle> = emptyList(),
    ) : StreamRoute

    data class HlsManifest(
        val url: String,
        val mimeType: String = MimeTypes.APPLICATION_M3U8,
        val subtitles: List<ExtractedSubtitle> = emptyList(),
    ) : StreamRoute

    data class MergedAdaptivePair(
        val videoUrl: String,
        val videoMimeType: String,
        val audioUrl: String,
        val audioMimeType: String,
        val subtitles: List<ExtractedSubtitle> = emptyList(),
    ) : StreamRoute

    data class MuxedProgressive(
        val url: String,
        val mimeType: String,
        val subtitles: List<ExtractedSubtitle> = emptyList(),
    ) : StreamRoute
}

object CurioStreamRouting {

    /**
     * Resolves the playback route using strict stream-type priority:
     * 1. Completed local/offline file URI
     * 2. DASH MPD manifest (true adaptive bitrate & multi-resolution)
     * 3. HLS manifest (true adaptive bitrate & multi-resolution)
     * 4. Separate video-only + audio-only pair (merged via [MergingMediaSourceFactory])
     * 5. Muxed progressive MP4/WebM fallback
     *
     * When [preferMuxedFallback] is true (e.g., after an adaptive manifest fails in
     * rescueStreamFault), muxed progressive is selected first if available.
     */
    fun resolveRoute(
        localFilePath: String?,
        bundle: StreamBundle?,
        preferMuxedFallback: Boolean = false,
    ): StreamRoute? {
        if (!localFilePath.isNullOrBlank()) {
            val normalized = normalizeLocalUriString(localFilePath)
            val mime = guessMimeType(normalized)
            return StreamRoute.LocalFile(uriString = normalized, mimeType = mime)
        }
        if (bundle == null) return null

        val muxed = bundle.muxedStream?.takeIf { it.url.isNotBlank() }?.let {
            StreamRoute.MuxedProgressive(
                url = it.url,
                mimeType = it.mimeType.ifBlank { MimeTypes.VIDEO_MP4 },
                subtitles = bundle.subtitles,
            )
        }
        val dash = bundle.dashMpdUrl?.takeIf { it.isNotBlank() }?.let {
            StreamRoute.DashManifest(
                url = it,
                mimeType = MimeTypes.APPLICATION_MPD,
                subtitles = bundle.subtitles,
            )
        }
        val hls = bundle.hlsUrl?.takeIf { it.isNotBlank() }?.let {
            StreamRoute.HlsManifest(
                url = it,
                mimeType = MimeTypes.APPLICATION_M3U8,
                subtitles = bundle.subtitles,
            )
        }
        val videoOnly = bundle.videoOnlyStream?.takeIf { it.url.isNotBlank() }
        val audioOnly = bundle.audioOnlyStream?.takeIf { it.url.isNotBlank() }
        val merged = if (videoOnly != null && audioOnly != null) {
            StreamRoute.MergedAdaptivePair(
                videoUrl = videoOnly.url,
                videoMimeType = videoOnly.mimeType.ifBlank { MimeTypes.VIDEO_MP4 },
                audioUrl = audioOnly.url,
                audioMimeType = audioOnly.mimeType.ifBlank { MimeTypes.AUDIO_MP4 },
                subtitles = bundle.subtitles,
            )
        } else null

        return if (preferMuxedFallback) {
            muxed ?: dash ?: hls ?: merged
        } else {
            dash ?: hls ?: merged ?: muxed
        }
    }

    fun normalizeLocalUriString(pathOrUri: String): String {
        val trimmed = pathOrUri.trim()
        return when {
            trimmed.startsWith("content://") || trimmed.startsWith("file://") -> trimmed
            trimmed.startsWith("/") -> Uri.fromFile(File(trimmed)).toString()
            else -> trimmed
        }
    }

    fun isLocalUri(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return url.startsWith("content://") || url.startsWith("file://") || url.startsWith("/")
    }

    fun buildMediaItem(
        mediaId: String,
        metadata: MediaMetadata,
        route: StreamRoute,
    ): MediaItem {
        return when (route) {
            is StreamRoute.LocalFile -> MediaItem.Builder()
                .setMediaId(mediaId)
                .setMediaMetadata(metadata)
                .setUri(route.uriString.toUri())
                .apply {
                    if (!route.mimeType.isNullOrBlank()) setMimeType(route.mimeType)
                }
                .build()

            is StreamRoute.DashManifest -> MediaItem.Builder()
                .setMediaId(mediaId)
                .setMediaMetadata(metadata)
                .setUri(route.url.toUri())
                .setMimeType(route.mimeType)
                .setSubtitleConfigurations(route.subtitles.toSubtitleConfigs())
                .build()

            is StreamRoute.HlsManifest -> MediaItem.Builder()
                .setMediaId(mediaId)
                .setMediaMetadata(metadata)
                .setUri(route.url.toUri())
                .setMimeType(route.mimeType)
                .setSubtitleConfigurations(route.subtitles.toSubtitleConfigs())
                .build()

            is StreamRoute.MuxedProgressive -> MediaItem.Builder()
                .setMediaId(mediaId)
                .setMediaMetadata(metadata)
                .setUri(route.url.toUri())
                .setMimeType(route.mimeType)
                .setSubtitleConfigurations(route.subtitles.toSubtitleConfigs())
                .build()

            is StreamRoute.MergedAdaptivePair -> {
                val videoItem = MediaItem.Builder()
                    .setUri(route.videoUrl.toUri())
                    .setMimeType(route.videoMimeType)
                    .build()
                val audioItem = MediaItem.Builder()
                    .setUri(route.audioUrl.toUri())
                    .setMimeType(route.audioMimeType)
                    .build()
                MediaItem.Builder()
                    .setMediaId(mediaId)
                    .setMediaMetadata(metadata)
                    .setUri(route.videoUrl.toUri())
                    .setMimeType(route.videoMimeType)
                    .setSubtitleConfigurations(route.subtitles.toSubtitleConfigs())
                    .setTag(MergedStreams(listOf(videoItem, audioItem)))
                    .build()
            }
        }
    }

    private fun List<ExtractedSubtitle>.toSubtitleConfigs(): List<MediaItem.SubtitleConfiguration> =
        map { sub ->
            MediaItem.SubtitleConfiguration.Builder(sub.url.toUri())
                .setMimeType(sub.mimeType)
                .setLanguage(sub.language)
                .setLabel(sub.label ?: sub.language)
                .setSelectionFlags(0)
                .build()
        }

    private fun guessMimeType(uriString: String): String? {
        val clean = uriString.substringBefore('?').substringBefore('#').lowercase()
        return when {
            clean.endsWith(".mp4") || clean.endsWith(".m4v") -> MimeTypes.VIDEO_MP4
            clean.endsWith(".webm") -> MimeTypes.VIDEO_WEBM
            clean.endsWith(".mkv") -> MimeTypes.VIDEO_MATROSKA
            clean.endsWith(".m3u8") -> MimeTypes.APPLICATION_M3U8
            clean.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
            else -> null
        }
    }
}
