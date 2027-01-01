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

import io.github.devanshyadav118.curio.model.ContentItem

/**
 * Configuration and refresh policy for Curio's built-in HackerTube source.
 *
 * Strategy: Live API (`https://hackertube.org/api/` endpoints) first with automatic fallback to the
 * official ODC-By 1.0 dataset archive (`https://hackertube.org/download/hackertube-data.zip`).
 */
object BuiltInSources {
    const val HACKERTUBE_SOURCE_ID = "builtin_hackertube"
    const val HACKERTUBE_DISPLAY_NAME = "HackerTube"
    const val HACKERTUBE_WEBSITE_URL = "https://hackertube.org"
    const val DEFAULT_API_BASE_URL = "https://hackertube.org"
    const val DEFAULT_DATASET_ZIP_URL = "https://hackertube.org/download/hackertube-data.zip"
    const val DEFAULT_REFRESH_INTERVAL_MS = 6L * 60L * 60L * 1000L // 6 hours
    const val DATASET_REFRESH_INTERVAL_MS = 24L * 60L * 60L * 1000L // 24 hours

    fun isSyncStale(
        lastSyncedAtEpochMs: Long?,
        nowEpochMs: Long = System.currentTimeMillis(),
        maxAgeMs: Long = DEFAULT_REFRESH_INTERVAL_MS,
    ): Boolean {
        if (lastSyncedAtEpochMs == null || lastSyncedAtEpochMs <= 0L) return true
        return (nowEpochMs - lastSyncedAtEpochMs) >= maxAgeMs
    }
}

/**
 * Result of a conditional HTTP dataset fetch honoring ETag / Last-Modified headers.
 */
sealed interface DatasetFetchResult {
    data class Updated(
        val items: List<ContentItem>,
        val etag: String?,
        val lastModified: String?,
    ) : DatasetFetchResult

    data class NotModified(
        val etag: String?,
        val lastModified: String?,
    ) : DatasetFetchResult
}
