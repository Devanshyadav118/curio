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

package io.github.devanshyadav118.curio.data.download

import android.content.Context
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import io.github.devanshyadav118.curio.model.DownloadKind
import io.github.devanshyadav118.curio.model.isAdaptiveStreamMedia

/**
 * Abstraction for scheduling adaptive HLS/DASH offline downloads via Media3 DownloadService.
 * Keeps repository routing testable without invoking Android foreground services on the JVM.
 */
interface AdaptiveDownloadScheduler {
    fun enqueue(contentId: String, streamUrl: String, mimeType: String?)
    fun pause(contentId: String)
    fun remove(contentId: String)
}

object DownloadRouting {
    const val STOP_REASON_USER_PAUSED: Int = 1

    fun chooseDownloadKind(streamUrl: String, mimeType: String?): DownloadKind =
        if (isAdaptiveStreamMedia(streamUrl, mimeType)) {
            DownloadKind.ADAPTIVE_MEDIA3
        } else {
            DownloadKind.PROGRESSIVE_HTTP
        }

    fun resolveAdaptiveMimeType(streamUrl: String, mimeType: String?): String? {
        val normalizedMime = mimeType?.trim()?.takeIf { it.isNotEmpty() }
        if (normalizedMime != null && (
                normalizedMime.contains("mpegurl", ignoreCase = true) ||
                    normalizedMime.contains("dash+xml", ignoreCase = true)
                )
        ) {
            return normalizedMime
        }
        val cleanUrl = streamUrl.substringBefore('?').substringBefore('#').lowercase()
        return when {
            cleanUrl.endsWith(".m3u8") -> MimeTypes.APPLICATION_M3U8
            cleanUrl.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
            else -> normalizedMime
        }
    }
}

@OptIn(UnstableApi::class)
class Media3AdaptiveDownloadScheduler(
    private val context: Context,
) : AdaptiveDownloadScheduler {

    override fun enqueue(contentId: String, streamUrl: String, mimeType: String?) {
        val request = DownloadRequest.Builder(contentId, streamUrl.toUri())
            .setMimeType(DownloadRouting.resolveAdaptiveMimeType(streamUrl, mimeType))
            .build()
        // foreground = false lets DownloadService promote itself safely when invoked from UI.
        DownloadService.sendAddDownload(
            context,
            CurioMediaDownloadService::class.java,
            request,
            /* foreground = */ false,
        )
    }

    override fun pause(contentId: String) {
        DownloadService.sendSetStopReason(
            context,
            CurioMediaDownloadService::class.java,
            contentId,
            DownloadRouting.STOP_REASON_USER_PAUSED,
            /* foreground = */ false,
        )
    }

    override fun remove(contentId: String) {
        DownloadService.sendRemoveDownload(
            context,
            CurioMediaDownloadService::class.java,
            contentId,
            /* foreground = */ false,
        )
    }
}
