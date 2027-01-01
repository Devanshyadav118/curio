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

import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.offline.Download
import io.github.devanshyadav118.curio.data.download.AdaptiveDownloadBridge
import io.github.devanshyadav118.curio.data.download.DownloadRouting
import io.github.devanshyadav118.curio.model.DownloadKind
import io.github.devanshyadav118.curio.model.DownloadStatus
import io.github.devanshyadav118.curio.model.DownloadTask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AdaptiveDownloadRoutingTest {

    @Test
    fun chooseDownloadKind_routesHlsAndDashToMedia3_andMp4ToWorkManager() {
        assertEquals(
            DownloadKind.ADAPTIVE_MEDIA3,
            DownloadRouting.chooseDownloadKind("https://cdn.example.com/master.m3u8?token=1", null),
        )
        assertEquals(
            DownloadKind.ADAPTIVE_MEDIA3,
            DownloadRouting.chooseDownloadKind("https://cdn.example.com/stream.mpd", null),
        )
        assertEquals(
            DownloadKind.ADAPTIVE_MEDIA3,
            DownloadRouting.chooseDownloadKind("https://cdn.example.com/playlist", "application/x-mpegURL"),
        )
        assertEquals(
            DownloadKind.PROGRESSIVE_HTTP,
            DownloadRouting.chooseDownloadKind("https://cdn.example.com/talk.mp4", "video/mp4"),
        )
        assertEquals(
            DownloadKind.PROGRESSIVE_HTTP,
            DownloadRouting.chooseDownloadKind("https://cdn.example.com/episode.mp3", "audio/mpeg"),
        )
    }

    @Test
    fun resolveAdaptiveMimeType_infersM3u8AndMpdWhenMissing() {
        assertEquals(
            MimeTypes.APPLICATION_M3U8,
            DownloadRouting.resolveAdaptiveMimeType("https://cdn.example.com/video/master.m3u8?sig=abc", null),
        )
        assertEquals(
            MimeTypes.APPLICATION_MPD,
            DownloadRouting.resolveAdaptiveMimeType("https://cdn.example.com/video/manifest.mpd", "application/octet-stream"),
        )
        assertEquals(
            "application/dash+xml",
            DownloadRouting.resolveAdaptiveMimeType("https://cdn.example.com/stream", "application/dash+xml"),
        )
    }

    @Test
    fun mapMedia3State_mapsAllDownloadStatesToCurioStatus() {
        assertEquals(DownloadStatus.COMPLETED, AdaptiveDownloadBridge.mapMedia3State(Download.STATE_COMPLETED))
        assertEquals(DownloadStatus.RUNNING, AdaptiveDownloadBridge.mapMedia3State(Download.STATE_DOWNLOADING))
        assertEquals(DownloadStatus.PAUSED, AdaptiveDownloadBridge.mapMedia3State(Download.STATE_STOPPED))
        assertEquals(DownloadStatus.FAILED, AdaptiveDownloadBridge.mapMedia3State(Download.STATE_FAILED))
        assertEquals(DownloadStatus.QUEUED, AdaptiveDownloadBridge.mapMedia3State(Download.STATE_QUEUED))
        assertEquals(DownloadStatus.QUEUED, AdaptiveDownloadBridge.mapMedia3State(Download.STATE_RESTARTING))
    }

    @Test
    fun downloadTaskProgressFraction_prefersPercentWhenAvailable() {
        val adaptive = DownloadTask(
            contentId = "a1",
            title = "HLS Talk",
            sourceName = "Feed",
            streamUrl = "https://cdn.example.com/master.m3u8",
            bytesDownloaded = 0L,
            totalBytes = null,
            progressPercent = 42.5f,
            downloadKind = DownloadKind.ADAPTIVE_MEDIA3,
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
        )
        assertEquals(0.425f, adaptive.progressFraction!!, 0.001f)

        val progressive = DownloadTask(
            contentId = "p1",
            title = "MP4 Talk",
            sourceName = "Direct",
            streamUrl = "https://cdn.example.com/talk.mp4",
            bytesDownloaded = 250L,
            totalBytes = 1000L,
            downloadKind = DownloadKind.PROGRESSIVE_HTTP,
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
        )
        assertEquals(0.25f, progressive.progressFraction!!, 0.001f)

        val unknown = progressive.copy(totalBytes = null, progressPercent = null)
        assertNull(unknown.progressFraction)
    }
}
