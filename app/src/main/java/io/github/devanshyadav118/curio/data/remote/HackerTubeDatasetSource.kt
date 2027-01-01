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
import io.github.devanshyadav118.curio.model.ContentSourceType
import io.github.devanshyadav118.curio.model.ContentType
import io.github.devanshyadav118.curio.model.CurioCategories
import io.github.devanshyadav118.curio.model.SourceCapabilities
import io.github.devanshyadav118.curio.model.StreamResolution
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Hacker's Tube public dataset adapter.
 *
 * Per Curio's upstream audit: hackertube.org does not publish a verified stable public REST API,
 * so this adapter never hardcodes undocumented internal web routes (/api/browse, /api/feed, etc.).
 * It parses explicit public JSON or JSONL recommendation datasets (configured via build property
 * `-Pcurio.hackertube.datasetUrl` or Discover source settings), with conditional HTTP caching
 * (ETag / Last-Modified / 304 Not Modified), deduplication, and resilient malformed-line handling.
 *
 * Discovery is strictly separated from playback: YouTube canonical links are stored with
 * `streamUrl = null` and `resolverKey = videoId` so on-demand extraction runs only when the user
 * selects a video.
 */
class HackerTubeDatasetSource(
    private val client: OkHttpClient,
) : ContentSource {

    override val sourceType: ContentSourceType = ContentSourceType.HACKERTUBE
    override val capabilities: SourceCapabilities = SourceCapabilities(
        supportsSearch = true,
        supportsFeed = true,
        supportsDirectPlayback = false,
        supportsExternalPlayback = true,
        supportsDownload = false,
    )

    override suspend fun fetchItems(
        input: String,
        sourceId: String,
        sourceLabel: String?,
        defaultCategory: String,
    ): Result<List<ContentItem>> =
        fetchDatasetConditional(
            input = input,
            sourceId = sourceId,
            sourceLabel = sourceLabel,
            defaultCategory = defaultCategory,
            etag = null,
            lastModified = null,
        ).map { result ->
            when (result) {
                is DatasetFetchResult.Updated -> result.items
                is DatasetFetchResult.NotModified -> emptyList()
            }
        }

    suspend fun fetchDatasetConditional(
        input: String,
        sourceId: String,
        sourceLabel: String?,
        defaultCategory: String,
        etag: String?,
        lastModified: String?,
    ): Result<DatasetFetchResult> = withContext(Dispatchers.IO) {
        val httpUrl = input.trim().toHttpUrlOrNull()
            ?: return@withContext Result.failure(
                IllegalArgumentException("Enter a valid http:// or https:// JSON or JSONL dataset URL."),
            )

        val requestBuilder = Request.Builder()
            .url(httpUrl)
            .get()
            .header("Accept", "application/json, application/x-ndjson, text/plain, */*")
        if (!etag.isNullOrBlank()) {
            requestBuilder.header("If-None-Match", etag)
        }
        if (!lastModified.isNullOrBlank()) {
            requestBuilder.header("If-Modified-Since", lastModified)
        }

        try {
            client.newCall(requestBuilder.build()).execute().use { response ->
                val respEtag = response.header("ETag") ?: etag
                val respLastModified = response.header("Last-Modified") ?: lastModified

                if (response.code == 304) {
                    return@withContext Result.success(
                        DatasetFetchResult.NotModified(
                            etag = respEtag,
                            lastModified = respLastModified,
                        ),
                    )
                }
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException("Dataset returned HTTP ${response.code}."),
                    )
                }
                val body = response.body?.string().orEmpty().trim()
                if (body.isEmpty()) {
                    return@withContext Result.success(
                        DatasetFetchResult.Updated(
                            items = emptyList(),
                            etag = respEtag,
                            lastModified = respLastModified,
                        ),
                    )
                }

                val label = sourceLabel?.takeIf { it.isNotBlank() } ?: BuiltInSources.HACKERTUBE_DISPLAY_NAME
                val parsed = parseJsonOrJsonl(body, sourceId, label, defaultCategory)
                Result.success(
                    DatasetFetchResult.Updated(
                        items = parsed,
                        etag = respEtag,
                        lastModified = respLastModified,
                    ),
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun resolvePlayableStream(
        item: ContentItem,
        sourceFeedUrl: String?,
        forceRefresh: Boolean,
    ): StreamResolution {
        val currentUrl = item.streamUrl
        if (!forceRefresh && !currentUrl.isNullOrBlank() && !item.isStreamExpired()) {
            return StreamResolution.Playable(
                streamUrl = currentUrl,
                mimeType = item.mimeType,
                expiresAtEpochMs = item.streamExpiresAtEpochMs,
                resolvedAtEpochMs = item.streamResolvedAtEpochMs ?: System.currentTimeMillis(),
            )
        }
        val datasetUrl = sourceFeedUrl?.takeIf { it.isNotBlank() }
        if (datasetUrl != null) {
            val refreshed = fetchItems(datasetUrl, item.sourceId, item.sourceName, item.category)
                .getOrNull()
                ?.firstOrNull { it.id == item.id || it.canonicalUrl == item.canonicalUrl }
            val freshUrl = refreshed?.streamUrl
            if (!freshUrl.isNullOrBlank()) {
                return StreamResolution.Playable(
                    streamUrl = freshUrl,
                    mimeType = refreshed.mimeType ?: item.mimeType,
                    expiresAtEpochMs = refreshed.streamExpiresAtEpochMs,
                    resolvedAtEpochMs = System.currentTimeMillis(),
                )
            }
        }
        return StreamResolution.ExternalOnly(
            canonicalUrl = item.canonicalUrl,
            reason = "This Hacker's Tube recommendation links to an external platform without a permitted direct stream.",
        )
    }

    companion object {
        const val MAX_ITEMS_PER_SYNC = 500

        /**
         * Pure parser exposed for unit testing. Supports JSON arrays, wrapper objects containing
         * `"videos"` or `"items"` arrays, and newline-delimited JSONL payloads.
         * Deduplicates by canonical item ID and skips individual malformed records gracefully.
         */
        fun parseJsonOrJsonl(
            body: String,
            sourceId: String,
            sourceLabel: String = BuiltInSources.HACKERTUBE_DISPLAY_NAME,
            defaultCategory: String = CurioCategories.FOR_YOU,
            nowEpochMs: Long = System.currentTimeMillis(),
            maxItems: Int = MAX_ITEMS_PER_SYNC,
        ): List<ContentItem> {
            val trimmedBody = body.trim()
            if (trimmedBody.isEmpty()) return emptyList()

            val objects = mutableListOf<JSONObject>()
            when {
                trimmedBody.startsWith("[") -> {
                    val array = JSONArray(trimmedBody)
                    for (i in 0 until minOf(array.length(), maxItems)) {
                        array.optJSONObject(i)?.let(objects::add)
                    }
                }
                trimmedBody.startsWith("{") && !trimmedBody.contains("\n{") -> {
                    val root = JSONObject(trimmedBody)
                    val array = root.optJSONArray("videos") ?: root.optJSONArray("items")
                        ?: throw JSONException("JSON object must contain a \"videos\" or \"items\" array.")
                    for (i in 0 until minOf(array.length(), maxItems)) {
                        array.optJSONObject(i)?.let(objects::add)
                    }
                }
                else -> {
                    for (line in trimmedBody.lineSequence()) {
                        if (objects.size >= maxItems) break
                        val trimmed = line.trim()
                        if (!trimmed.startsWith("{")) continue
                        try {
                            objects.add(JSONObject(trimmed))
                        } catch (_: JSONException) {
                            // Skip malformed individual JSONL lines while preserving valid entries
                        }
                    }
                }
            }

            val seenIds = HashSet<String>(objects.size)
            val result = ArrayList<ContentItem>(objects.size)
            for (obj in objects) {
                val mapped = mapObjectToContentItem(obj, sourceId, sourceLabel, defaultCategory, nowEpochMs)
                    ?: continue
                if (seenIds.add(mapped.id)) {
                    result.add(mapped)
                }
            }
            return result
        }

        private fun mapObjectToContentItem(
            obj: JSONObject,
            sourceId: String,
            sourceLabel: String,
            defaultCategory: String,
            now: Long,
        ): ContentItem? {
            val rawVideoId = obj.optString("video_id").ifBlank { obj.optString("videoId") }.trim()
            val rawUrl = obj.optString("canonicalUrl")
                .ifBlank { obj.optString("streamUrl") }
                .ifBlank { obj.optString("url") }
                .trim()
            val canonicalUrl = when {
                rawUrl.toHttpUrlOrNull() != null -> rawUrl
                rawVideoId.matches(YOUTUBE_ID_REGEX) -> "https://www.youtube.com/watch?v=$rawVideoId"
                else -> return null
            }

            val youtubeId = rawVideoId.takeIf { it.matches(YOUTUBE_ID_REGEX) }
                ?: RssFeedSource.extractYouTubeVideoId(canonicalUrl)

            val directStream = obj.optString("streamUrl").trim().takeIf {
                it.toHttpUrlOrNull() != null &&
                    !it.contains("youtube.com/") &&
                    !it.contains("youtu.be/")
            }

            val title = obj.optString("title").trim().ifBlank { return null }
            val creator = obj.optString("channel")
                .ifBlank { obj.optString("channel_name") }
                .ifBlank { obj.optString("channelName") }
                .ifBlank { obj.optString("creator") }
                .ifBlank { obj.optString("author") }
                .trim()
                .ifBlank { sourceLabel }
            val description = obj.optString("description")
                .ifBlank { obj.optString("summary") }
                .trim()
                .takeIf { it.isNotEmpty() }
                ?.take(360)
            val thumb = obj.optString("thumbnailUrl")
                .ifBlank { obj.optString("thumbnail_url") }
                .ifBlank { obj.optString("thumbnail") }
                .trim()
                .takeIf { it.toHttpUrlOrNull() != null }
                ?: RssFeedSource.extractYouTubeThumbnail(canonicalUrl)
            val durationMs = when {
                obj.has("durationMs") && !obj.isNull("durationMs") ->
                    obj.optLong("durationMs").takeIf { it > 0L }
                obj.has("duration_seconds") && !obj.isNull("duration_seconds") ->
                    (obj.optDouble("duration_seconds") * 1000.0).toLong().takeIf { it > 0L }
                obj.has("durationSeconds") && !obj.isNull("durationSeconds") ->
                    (obj.optDouble("durationSeconds") * 1000.0).toLong().takeIf { it > 0L }
                else -> null
            }

            // Preserve real category metadata from the dataset instead of discarding unknown topics
            val rawCategory = extractCategory(obj)
            val category = rawCategory
                ?.let { label ->
                    CurioCategories.ALL_TOPICS.firstOrNull { it.equals(label, ignoreCase = true) } ?: label
                }
                ?: defaultCategory

            val viewCount = when {
                obj.has("viewCount") && !obj.isNull("viewCount") -> obj.optLong("viewCount").takeIf { it >= 0L }
                obj.has("view_count") && !obj.isNull("view_count") -> obj.optLong("view_count").takeIf { it >= 0L }
                obj.has("views") && !obj.isNull("views") -> obj.optLong("views").takeIf { it >= 0L }
                else -> null
            }

            val publishedAtEpochMs = extractPublishedEpochMs(obj)

            val mimeType = obj.optString("mimeType")
                .ifBlank { obj.optString("mime_type") }
                .trim()
                .takeIf { it.isNotEmpty() }

            return ContentItem(
                id = RssFeedSource.stableId(canonicalUrl),
                title = title,
                description = description,
                thumbnailUrl = thumb,
                creator = creator,
                sourceId = sourceId,
                sourceName = sourceLabel,
                // Always preserve Hacker's Tube source identity even for external YouTube links
                sourceType = ContentSourceType.HACKERTUBE,
                contentType = ContentType.VIDEO,
                canonicalUrl = canonicalUrl,
                streamUrl = directStream,
                durationMs = durationMs,
                publishedAtEpochMs = publishedAtEpochMs,
                category = category,
                mimeType = mimeType,
                savedAtEpochMs = now,
                viewCount = viewCount,
                resolverKey = youtubeId,
            )
        }

        private fun extractCategory(obj: JSONObject): String? {
            val direct = obj.optString("category")
                .ifBlank { obj.optString("topic") }
                .trim()
            if (direct.isNotEmpty()) return direct
            val tags = obj.optJSONArray("categories") ?: obj.optJSONArray("tags") ?: return null
            for (i in 0 until tags.length()) {
                val first = tags.optString(i).trim()
                if (first.isNotEmpty()) return first
            }
            return null
        }

        private fun extractPublishedEpochMs(obj: JSONObject): Long? {
            val keys = listOf("publishedAtEpochMs", "published_at", "publishedAt", "date")
            for (key in keys) {
                if (!obj.has(key) || obj.isNull(key)) continue
                val numeric = obj.optLong(key, -1L)
                if (numeric > 1_000_000_000_000L) return numeric
                if (numeric in 1_000_000_000L..9_999_999_999L) return numeric * 1000L
                val raw = obj.optString(key).trim()
                parseIsoDate(raw)?.let { return it }
            }
            return null
        }

        private fun parseIsoDate(raw: String): Long? {
            if (raw.isEmpty()) return null
            val formats = listOf(
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd'T'HH:mm:ssXXX",
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd",
            )
            for (pattern in formats) {
                try {
                    val parsed = SimpleDateFormat(pattern, Locale.US).parse(raw)
                    if (parsed != null) return parsed.time
                } catch (_: Exception) {
                    // Try next format
                }
            }
            return null
        }

        private val YOUTUBE_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
    }
}
