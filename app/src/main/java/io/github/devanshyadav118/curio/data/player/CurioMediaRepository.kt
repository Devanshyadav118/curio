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

import android.graphics.Bitmap
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import io.github.devanshyadav118.curio.data.auth.YouTubeCookieParser
import io.github.devanshyadav118.curio.data.remote.RssFeedSource
import io.github.devanshyadav118.curio.data.remote.VideoStreamExtractor
import io.github.devanshyadav118.curio.data.repository.CurioRepository
import io.github.devanshyadav118.curio.model.ContentItem
import io.github.devanshyadav118.curio.model.DownloadStatus
import io.github.devanshyadav118.curio.model.PlaybackErrorCategory
import io.github.devanshyadav118.curio.model.ResolvedStreamBundle
import io.github.devanshyadav118.curio.model.StreamBundle
import kotlinx.coroutines.flow.first
import net.newpipe.newplayer.data.Chapter
import net.newpipe.newplayer.repository.MediaRepository
import java.io.IOException
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

data class PlaybackErrorDetail(
    val category: PlaybackErrorCategory,
    val message: String,
    val technicalDetails: String? = null,
    val canonicalUrl: String? = null,
)

/**
 * Curio's implementation of TeamNewPipe NewPlayer's [MediaRepository] contract.
 *
 * - Maps stable `ContentItem.id` keys uniformly across Room, queues, downloads, and NewPlayer.
 * - Routes local/offline files, DASH MPD, HLS, separate merged video+audio pairs, and muxed MP4
 *   fallback explicitly through [CurioStreamRouting].
 * - Manages its own expiry-aware [StreamBundle] cache and rich [PlaybackErrorDetail] diagnostics.
 */
class CurioMediaRepository(
    private val curioRepository: CurioRepository,
    private val videoStreamExtractor: VideoStreamExtractor,
) : MediaRepository {

    private val bundleCache = ConcurrentHashMap<String, StreamBundle>()
    private val muxedFallbackFlags = ConcurrentHashMap<String, Boolean>()
    private val lastErrors = ConcurrentHashMap<String, String>()
    private val lastErrorDetails = ConcurrentHashMap<String, PlaybackErrorDetail>()

    fun lastErrorFor(item: String): String? = lastErrors[item]

    fun lastErrorDetailFor(item: String): PlaybackErrorDetail? = lastErrorDetails[item]

    fun clearError(item: String) {
        lastErrors.remove(item)
        lastErrorDetails.remove(item)
    }

    fun invalidate(item: String, forceMuxedFallback: Boolean = false) {
        bundleCache.remove(item)
        if (forceMuxedFallback) {
            muxedFallbackFlags[item] = true
        } else {
            muxedFallbackFlags.remove(item)
        }
    }

    /**
     * Clears cached extracted stream bundles and errors across all items (e.g. when the YouTube
     * account session changes on sign-in, cookie override, or sign-out).
     */
    fun invalidateAll() {
        bundleCache.clear()
        muxedFallbackFlags.clear()
        lastErrors.clear()
        lastErrorDetails.clear()
    }

    fun isUsingMuxedFallback(item: String): Boolean = muxedFallbackFlags[item] == true

    private fun recordError(
        item: String,
        category: PlaybackErrorCategory,
        reason: String,
        technicalDetails: String? = null,
        canonicalUrl: String? = null,
    ) {
        val safeReason = YouTubeCookieParser.redactSensitiveText(reason)
        val safeDetails = technicalDetails?.let { YouTubeCookieParser.redactSensitiveText(it) }
        lastErrors[item] = safeReason
        lastErrorDetails[item] = PlaybackErrorDetail(
            category = category,
            message = safeReason,
            technicalDetails = safeDetails,
            canonicalUrl = canonicalUrl,
        )
    }

    @OptIn(UnstableApi::class)
    override suspend fun getMetaInfo(item: String): MediaMetadata {
        val contentItem = curioRepository.getItemById(item)
        val cachedBundle = bundleCache[item]
        val title = contentItem?.title ?: cachedBundle?.title ?: "Video"
        val creator = contentItem?.creator ?: cachedBundle?.creator ?: "Curio"
        val thumb = (contentItem?.thumbnailUrl ?: cachedBundle?.thumbnailUrl)?.takeIf { it.isNotBlank() }
        val durationMs = contentItem?.durationMs ?: cachedBundle?.durationMs

        return MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(creator)
            .setDisplayTitle(title)
            .setSubtitle(creator)
            .apply {
                if (thumb != null) setArtworkUri(thumb.toUri())
                if (durationMs != null && durationMs > 0L) setDurationMs(durationMs)
                val desc = contentItem?.description?.takeIf { it.isNotBlank() }
                if (desc != null) setDescription(desc)
            }
            .build()
    }

    override suspend fun getMediaItem(item: String): MediaItem {
        clearError(item)
        val contentItem = curioRepository.getItemById(item)
            ?: throw IOException("Content item not found: $item")

        val metadata = getMetaInfo(item)

        // 1. Completed offline local download (progressive local file) or direct local URI
        val localPath = findLocalFilePath(contentItem)
        if (!localPath.isNullOrBlank()) {
            val localRoute = CurioStreamRouting.resolveRoute(localFilePath = localPath, bundle = null)
                ?: throw IOException("Offline file path could not be resolved.")
            return CurioStreamRouting.buildMediaItem(item, metadata, localRoute)
        }

        // 2. Direct non-YouTube HTTP(S) stream URL already supplied by RSS/direct entry
        if (!videoStreamExtractor.supports(contentItem.canonicalUrl) &&
            !contentItem.streamUrl.isNullOrBlank() &&
            !contentItem.isStreamExpired()
        ) {
            val directBundle = StreamBundle(
                canonicalUrl = contentItem.canonicalUrl,
                title = contentItem.title,
                creator = contentItem.creator,
                thumbnailUrl = contentItem.thumbnailUrl,
                durationMs = contentItem.durationMs,
                dashMpdUrl = contentItem.streamUrl.takeIf { isDashUrl(it, contentItem.mimeType) },
                hlsUrl = contentItem.streamUrl.takeIf { isHlsUrl(it, contentItem.mimeType) },
                muxedStream = contentItem.streamUrl
                    .takeIf { !isDashUrl(it, contentItem.mimeType) && !isHlsUrl(it, contentItem.mimeType) }
                    ?.let {
                        io.github.devanshyadav118.curio.model.ExtractedStream(
                            url = it,
                            mimeType = contentItem.mimeType ?: "video/mp4",
                        )
                    },
                expiresAtEpochMs = contentItem.streamExpiresAtEpochMs,
            )
            val route = CurioStreamRouting.resolveRoute(
                localFilePath = null,
                bundle = directBundle,
                preferMuxedFallback = isUsingMuxedFallback(item),
            ) ?: throw IOException("No playable stream found for this item.")
            return CurioStreamRouting.buildMediaItem(item, metadata, route)
        }

        // 3. Cached valid StreamBundle or on-demand extraction via NewPipeExtractor
        val existing = bundleCache[item]
        val bundle = if (existing != null && !existing.isExpired()) {
            existing
        } else {
            when (val resolved = videoStreamExtractor.extractStreamBundle(contentItem.canonicalUrl)) {
                is ResolvedStreamBundle.Success -> {
                    bundleCache[item] = resolved.bundle
                    resolved.bundle
                }
                is ResolvedStreamBundle.Restricted -> {
                    recordError(
                        item = item,
                        category = resolved.category,
                        reason = resolved.reason,
                        technicalDetails = resolved.technicalDetails,
                        canonicalUrl = resolved.canonicalUrl,
                    )
                    throw IOException(resolved.reason)
                }
                is ResolvedStreamBundle.ExternalOnly -> {
                    recordError(
                        item = item,
                        category = resolved.category,
                        reason = resolved.reason,
                        technicalDetails = resolved.technicalDetails,
                        canonicalUrl = resolved.canonicalUrl,
                    )
                    throw IOException(resolved.reason)
                }
                is ResolvedStreamBundle.Unavailable -> {
                    recordError(
                        item = item,
                        category = resolved.category,
                        reason = resolved.reason,
                        technicalDetails = resolved.technicalDetails,
                        canonicalUrl = contentItem.canonicalUrl,
                    )
                    throw IOException(resolved.reason)
                }
            }
        }

        val route = CurioStreamRouting.resolveRoute(
            localFilePath = null,
            bundle = bundle,
            preferMuxedFallback = isUsingMuxedFallback(item),
        ) ?: run {
            val msg = "No playable video stream was returned for this item."
            recordError(
                item = item,
                category = PlaybackErrorCategory.UNSUPPORTED_MEDIA,
                reason = msg,
                canonicalUrl = contentItem.canonicalUrl,
            )
            throw IOException(msg)
        }

        return CurioStreamRouting.buildMediaItem(item, metadata, route)
    }

    override suspend fun getPreviewThumbnail(item: String, timestampInMs: Long): Bitmap? = null

    override suspend fun getPreviewThumbnailsInfo(item: String): MediaRepository.PreviewThumbnailsInfo =
        MediaRepository.PreviewThumbnailsInfo(count = 0L, distanceInMS = 0L)

    override suspend fun getChapters(item: String): List<Chapter> {
        val bundle = bundleCache[item] ?: return emptyList()
        return bundle.chapters.map { ch ->
            Chapter(
                chapterStartInMs = ch.startMs,
                chapterTitle = ch.title,
                thumbnail = ch.thumbnailUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse),
            )
        }
    }

    override suspend fun getTimestampLink(item: String, timestampInSeconds: Long): URL? {
        val contentItem = curioRepository.getItemById(item) ?: return null
        val ytId = RssFeedSource.extractYouTubeVideoId(contentItem.canonicalUrl) ?: return null
        val safeSeconds = timestampInSeconds.coerceAtLeast(0L)
        return try {
            URL("https://www.youtube.com/watch?v=$ytId&t=${safeSeconds}s")
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun getLink(item: String): URL? {
        val contentItem = curioRepository.getItemById(item) ?: return null
        val url = contentItem.canonicalUrl
        if (!url.startsWith("https://") && !url.startsWith("http://")) return null
        return try {
            URL(url)
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun findLocalFilePath(item: ContentItem): String? {
        if (CurioStreamRouting.isLocalUri(item.canonicalUrl)) return item.canonicalUrl
        if (CurioStreamRouting.isLocalUri(item.streamUrl)) return item.streamUrl
        return try {
            val downloads = curioRepository.downloads.first()
            downloads.firstOrNull {
                it.contentId == item.id &&
                    it.status == DownloadStatus.COMPLETED &&
                    !it.localFilePath.isNullOrBlank()
            }?.localFilePath
        } catch (_: Exception) {
            null
        }
    }

    private fun isDashUrl(url: String, mimeType: String?): Boolean =
        url.substringBefore('?').lowercase().endsWith(".mpd") ||
            mimeType?.contains("dash+xml", ignoreCase = true) == true

    private fun isHlsUrl(url: String, mimeType: String?): Boolean =
        url.substringBefore('?').lowercase().endsWith(".m3u8") ||
            mimeType?.contains("mpegurl", ignoreCase = true) == true
}
