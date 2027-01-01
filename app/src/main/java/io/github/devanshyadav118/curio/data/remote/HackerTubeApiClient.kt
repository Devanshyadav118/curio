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

import io.github.devanshyadav118.curio.data.local.HackerTubeMentionEntity
import io.github.devanshyadav118.curio.data.local.HackerTubeRelatedEntity
import io.github.devanshyadav118.curio.data.local.HackerTubeTopicEntity
import io.github.devanshyadav118.curio.model.ContentItem
import io.github.devanshyadav118.curio.model.ContentSourceType
import io.github.devanshyadav118.curio.model.ContentType
import io.github.devanshyadav118.curio.model.CurioCategories
import io.github.devanshyadav118.curio.model.HackerTubeExportManifest
import io.github.devanshyadav118.curio.model.HackerTubeFilterState
import io.github.devanshyadav118.curio.model.HackerTubePlaylistDetail
import io.github.devanshyadav118.curio.model.HackerTubePlaylistItem
import io.github.devanshyadav118.curio.model.HackerTubePlaylistSummary
import io.github.devanshyadav118.curio.model.HackerTubeStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketException
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit

data class HackerTubeFeedPage(
    val items: List<ContentItem>,
    val hasMore: Boolean = false,
    val nextCursor: String? = null,
    val weak: Boolean = false,
    val categoryIdsByItemId: Map<String, List<String>> = emptyMap(),
)

data class ParsedHackerTubeVideo(
    val item: ContentItem,
    val categoryIds: List<String> = emptyList(),
    val relatedEdges: List<HackerTubeRelatedEntity> = emptyList(),
)

data class HackerTubeVideoDetailPayload(
    val item: ContentItem?,
    val categoryIds: List<String> = emptyList(),
    val mentions: List<HackerTubeMentionEntity>,
    val related: List<HackerTubeRelatedEntity>,
)

data class HackerTubeRateLimitException(
    val retryAfterSeconds: Long?,
    override val message: String,
) : IOException(message)

/**
 * Client for HackerTube's live JSON endpoints matching `https://hackertube.org`:
 * - `/api/feed?like=&dislike=&seen=&seed=&offset=&n=`
 * - `/api/list?cat=&area=&date=&type=&dur=&gems=&evergreen=&sort=&offset=&n=`
 * - `/api/browse` (16 areas, 150 categories with counts)
 * - `/api/search?q=&date=&type=&dur=&gems=&evergreen=&sort=`
 * - `/api/video?vid=` (video + `comments[]`)
 * - `/api/related?vid=&n=20`
 * - `/api/playlists` & `/api/playlist?slug=`
 * - `/api/stats`
 *
 * Also parses the official `hackertube-data.zip` JSON/JSONL schema cleanly without fabricating
 * missing durations, view counts, or scores.
 */
class HackerTubeApiClient(
    baseClient: OkHttpClient,
    private val config: HackerTubeEndpointConfig = HackerTubeEndpointConfig(),
) {
    private val client: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .build()

    suspend fun fetchFeed(
        limit: Int = 36,
        offset: Int = 0,
        likedIds: List<String> = emptyList(),
        watchedIds: List<String> = emptyList(),
        dismissedIds: List<String> = emptyList(),
        seed: Int? = null,
    ): Result<HackerTubeFeedPage> = withContext(Dispatchers.IO) {
        val base = config.normalizedApiBaseUrl.toHttpUrlOrNull()
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid HackerTube API base URL."))
        val url = base.newBuilder()
            .addPathSegments("api/feed")
            .addQueryParameter("n", limit.toString())
            .addQueryParameter("offset", offset.toString())
            .apply {
                if (likedIds.isNotEmpty()) {
                    addQueryParameter("like", likedIds.take(40).joinToString(","))
                }
                if (dismissedIds.isNotEmpty()) {
                    addQueryParameter("dislike", dismissedIds.take(40).joinToString(","))
                }
                if (watchedIds.isNotEmpty()) {
                    addQueryParameter("seen", watchedIds.take(40).joinToString(","))
                }
                if (seed != null) {
                    addQueryParameter("seed", seed.toString())
                }
            }
            .build()

        executeJson(url.toString()).mapCatching { raw ->
            parseFeedPage(
                raw = raw,
                sourceId = BuiltInSources.HACKERTUBE_SOURCE_ID,
                defaultLongForm = false,
                requestedLimit = limit,
            )
        }
    }

    suspend fun fetchList(
        catId: String? = null,
        areaId: String? = null,
        filters: HackerTubeFilterState = HackerTubeFilterState(),
        limit: Int = 36,
        offset: Int = 0,
    ): Result<HackerTubeFeedPage> = withContext(Dispatchers.IO) {
        val base = config.normalizedApiBaseUrl.toHttpUrlOrNull()
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid HackerTube API base URL."))
        val url = base.newBuilder()
            .addPathSegments("api/list")
            .addQueryParameter("n", limit.toString())
            .addQueryParameter("offset", offset.toString())
            .apply {
                if (!catId.isNullOrBlank()) addQueryParameter("cat", catId)
                if (!areaId.isNullOrBlank()) addQueryParameter("area", areaId)
                appendFilterParams(filters)
            }
            .build()

        executeJson(url.toString()).mapCatching { raw ->
            parseFeedPage(
                raw = raw,
                sourceId = BuiltInSources.HACKERTUBE_SOURCE_ID,
                defaultLongForm = filters.duration.equals("xlong", ignoreCase = true),
                requestedLimit = limit,
            )
        }
    }

    suspend fun fetchBrowseTopics(): Result<List<HackerTubeTopicEntity>> = withContext(Dispatchers.IO) {
        val base = config.normalizedApiBaseUrl.toHttpUrlOrNull()
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid HackerTube API base URL."))
        val url = base.newBuilder().addPathSegments("api/browse").build()
        executeJson(url.toString()).mapCatching { raw ->
            parseTaxonomyJson(raw)
        }
    }

    suspend fun search(
        query: String,
        filters: HackerTubeFilterState = HackerTubeFilterState(),
    ): Result<HackerTubeFeedPage> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext Result.success(HackerTubeFeedPage(emptyList()))
        val base = config.normalizedApiBaseUrl.toHttpUrlOrNull()
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid HackerTube API base URL."))
        val url = base.newBuilder()
            .addPathSegments("api/search")
            .addQueryParameter("q", trimmed)
            .apply { appendFilterParams(filters) }
            .build()
        executeJson(url.toString()).mapCatching { raw ->
            parseFeedPage(
                raw = raw,
                sourceId = BuiltInSources.HACKERTUBE_SOURCE_ID,
                defaultLongForm = filters.duration.equals("xlong", ignoreCase = true),
            )
        }
    }

    suspend fun fetchVideoDetail(videoId: String): Result<HackerTubeVideoDetailPayload> = withContext(Dispatchers.IO) {
        val base = config.normalizedApiBaseUrl.toHttpUrlOrNull()
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid HackerTube API base URL."))
        val url = base.newBuilder()
            .addPathSegments("api/video")
            .addQueryParameter("vid", videoId)
            .build()
        executeJson(url.toString()).mapCatching { raw ->
            val obj = JSONObject(raw)
            val videoObj = obj.optJSONObject("video") ?: obj
            val parsed = parseVideoWithMetadata(
                obj = videoObj,
                sourceId = BuiltInSources.HACKERTUBE_SOURCE_ID,
                nowEpochMs = System.currentTimeMillis(),
                defaultLongForm = false,
            )
            // Live API uses "comments"; dataset exports & legacy payloads may use "mentions"
            val mentionsArr = obj.optJSONArray("comments")
                ?: obj.optJSONArray("mentions")
                ?: videoObj.optJSONArray("comments")
                ?: videoObj.optJSONArray("mentions")
            val mentions = mutableListOf<HackerTubeMentionEntity>()
            if (mentionsArr != null) {
                for (i in 0 until mentionsArr.length()) {
                    val m = mentionsArr.optJSONObject(i) ?: continue
                    parseMentionObject(m, fallbackVideoId = videoId, index = i)?.let(mentions::add)
                }
            }
            val relatedArr = obj.optJSONArray("related") ?: videoObj.optJSONArray("related")
            val related = parseRelatedArray(videoId, relatedArr).ifEmpty { parsed?.relatedEdges.orEmpty() }
            HackerTubeVideoDetailPayload(
                item = parsed?.item,
                categoryIds = parsed?.categoryIds.orEmpty(),
                mentions = mentions,
                related = related,
            )
        }
    }

    suspend fun fetchRelated(
        videoId: String,
        limit: Int = 20,
    ): Result<Pair<List<ContentItem>, List<HackerTubeRelatedEntity>>> = withContext(Dispatchers.IO) {
        val base = config.normalizedApiBaseUrl.toHttpUrlOrNull()
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid HackerTube API base URL."))
        val url = base.newBuilder()
            .addPathSegments("api/related")
            .addQueryParameter("vid", videoId)
            .addQueryParameter("n", limit.toString())
            .build()
        executeJson(url.toString()).mapCatching { raw ->
            val page = parseFeedPage(raw, BuiltInSources.HACKERTUBE_SOURCE_ID, defaultLongForm = false)
            val edges = page.items.mapIndexedNotNull { idx, item ->
                val target = item.resolverKey ?: item.id
                if (target == videoId) null else HackerTubeRelatedEntity(
                    videoId = videoId,
                    relatedVideoId = target,
                    score = item.recommendationScore,
                    rankOrder = idx,
                )
            }
            page.items to edges
        }
    }

    suspend fun fetchPlaylists(): Result<List<HackerTubePlaylistSummary>> = withContext(Dispatchers.IO) {
        val base = config.normalizedApiBaseUrl.toHttpUrlOrNull()
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid HackerTube API base URL."))
        val url = base.newBuilder().addPathSegments("api/playlists").build()
        executeJson(url.toString()).mapCatching { raw ->
            parsePlaylistsJson(raw)
        }
    }

    suspend fun fetchPlaylistDetail(slug: String): Result<HackerTubePlaylistDetail> = withContext(Dispatchers.IO) {
        val base = config.normalizedApiBaseUrl.toHttpUrlOrNull()
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid HackerTube API base URL."))
        val url = base.newBuilder()
            .addPathSegments("api/playlist")
            .addQueryParameter("slug", slug)
            .build()
        executeJson(url.toString()).mapCatching { raw ->
            parsePlaylistDetailJson(raw, BuiltInSources.HACKERTUBE_SOURCE_ID)
        }
    }

    suspend fun fetchStats(): Result<HackerTubeStats> = withContext(Dispatchers.IO) {
        val base = config.normalizedApiBaseUrl.toHttpUrlOrNull()
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid HackerTube API base URL."))
        val url = base.newBuilder().addPathSegments("api/stats").build()
        executeJson(url.toString()).mapCatching { raw ->
            parseStatsJson(raw)
        }
    }

    suspend fun fetchExportManifest(): Result<HackerTubeExportManifest> = withContext(Dispatchers.IO) {
        val base = config.normalizedApiBaseUrl.toHttpUrlOrNull()
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid HackerTube API base URL."))
        val url = base.newBuilder().addPathSegments("api/export").build()
        executeJson(url.toString()).mapCatching { raw ->
            parseExportManifestJson(raw)
        }
    }

    private fun okhttp3.HttpUrl.Builder.appendFilterParams(filters: HackerTubeFilterState) {
        if (filters.date.isNotBlank()) addQueryParameter("date", filters.date)
        if (filters.type.isNotBlank()) addQueryParameter("type", filters.type)
        if (filters.duration.isNotBlank()) addQueryParameter("dur", filters.duration)
        if (filters.gemsOnly) addQueryParameter("gems", "1")
        if (filters.evergreenOnly) addQueryParameter("evergreen", "1")
        if (filters.sort.isNotBlank()) addQueryParameter("sort", filters.sort)
    }

    private suspend fun executeJson(url: String): Result<String> {
        var lastError: Exception? = null
        // One quick retry on transient socket abort/reset errors so flaky mobile links don't flash error banners.
        for (attempt in 0..1) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json")
                    .header("User-Agent", "CurioAndroid/1.0 (+https://github.com/Devanshyadav118/curio)")
                    .build()
                client.newCall(request).execute().use { response ->
                    return when (response.code) {
                        429 -> {
                            val retryAfter = response.header("Retry-After")?.toLongOrNull()
                            Result.failure(
                                HackerTubeRateLimitException(
                                    retryAfterSeconds = retryAfter,
                                    message = "HackerTube API rate-limited (HTTP 429). Retry shortly or use cached catalogue.",
                                ),
                            )
                        }
                        in 200..299 -> {
                            val contentType = response.header("Content-Type")?.lowercase().orEmpty()
                            val body = response.body?.string().orEmpty().trim()
                            if (body.isEmpty() || contentType.contains("text/html") || body.startsWith("<!DOCTYPE", true) || body.startsWith("<html", true)) {
                                Result.failure(IOException("HackerTube endpoint did not return JSON."))
                            } else {
                                Result.success(body)
                            }
                        }
                        else -> Result.failure(IOException("HackerTube API returned HTTP ${response.code}."))
                    }
                }
            } catch (e: SocketException) {
                lastError = e
                if (attempt == 0) delay(350L)
            } catch (e: InterruptedIOException) {
                lastError = e
                if (attempt == 0) delay(350L)
            } catch (e: Exception) {
                return Result.failure(e)
            }
        }
        return Result.failure(lastError ?: IOException("Connection to HackerTube failed."))
    }

    companion object {
        fun parseFeedPage(
            raw: String,
            sourceId: String,
            defaultLongForm: Boolean,
            nowEpochMs: Long = System.currentTimeMillis(),
            requestedLimit: Int? = null,
        ): HackerTubeFeedPage {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return HackerTubeFeedPage(emptyList())

            var explicitHasMore: Boolean? = null
            var nextCursor: String? = null
            var weak = false
            val array = when {
                trimmed.startsWith("[") -> JSONArray(trimmed)
                trimmed.startsWith("{") -> {
                    val obj = JSONObject(trimmed)
                    if (obj.has("has_more")) {
                        explicitHasMore = obj.optBoolean("has_more", false)
                    } else if (obj.has("hasMore")) {
                        explicitHasMore = obj.optBoolean("hasMore", false)
                    }
                    weak = obj.optBoolean("weak", false)
                    nextCursor = obj.optString("next_cursor")
                        .ifBlank { obj.optString("cursor") }
                        .takeIf { it.isNotBlank() && it != "null" }
                    extractVideoArray(obj) ?: JSONArray()
                }
                else -> JSONArray()
            }

            val items = ArrayList<ContentItem>(array.length())
            val categoryIdsByItem = HashMap<String, List<String>>(array.length())
            val seen = HashSet<String>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val parsed = parseVideoWithMetadata(obj, sourceId, nowEpochMs, defaultLongForm) ?: continue
                val item = parsed.item
                val key = item.resolverKey ?: item.id
                if (seen.add(key)) {
                    items.add(item)
                    if (parsed.categoryIds.isNotEmpty()) {
                        categoryIdsByItem[item.id] = parsed.categoryIds
                    }
                }
            }
            val resolvedHasMore = explicitHasMore
                ?: (requestedLimit != null && items.size >= requestedLimit)
            return HackerTubeFeedPage(
                items = items,
                hasMore = resolvedHasMore,
                nextCursor = nextCursor,
                weak = weak,
                categoryIdsByItemId = categoryIdsByItem,
            )
        }

        private fun extractVideoArray(obj: JSONObject): JSONArray? {
            val candidateKeys = listOf("videos", "items", "results", "rows", "feed", "data")
            for (key in candidateKeys) {
                val arr = obj.optJSONArray(key)
                if (arr != null) return arr
            }
            val sections = obj.optJSONArray("sections")
            if (sections != null) {
                val merged = JSONArray()
                for (i in 0 until sections.length()) {
                    val sec = sections.optJSONObject(i) ?: continue
                    val list = sec.optJSONArray("videos") ?: sec.optJSONArray("items") ?: continue
                    for (j in 0 until list.length()) {
                        merged.put(list.get(j))
                    }
                }
                return merged
            }
            return null
        }

        fun parseVideoObject(
            obj: JSONObject,
            sourceId: String,
            nowEpochMs: Long = System.currentTimeMillis(),
            defaultLongForm: Boolean = false,
        ): ContentItem? = parseVideoWithMetadata(obj, sourceId, nowEpochMs, defaultLongForm)?.item

        fun parseVideoWithMetadata(
            obj: JSONObject,
            sourceId: String,
            nowEpochMs: Long = System.currentTimeMillis(),
            defaultLongForm: Boolean = false,
        ): ParsedHackerTubeVideo? {
            val rawId = firstNonBlank(obj, "vid", "video_id", "videoId", "id", "yt_id")
            val rawUrl = firstNonBlank(obj, "url", "video_url", "canonical_url", "link")
            val ytId = rawId?.takeIf { isLikelyYouTubeId(it) }
                ?: rawUrl?.let { RssFeedSource.extractYouTubeVideoId(it) }
            val canonicalUrl = when {
                ytId != null -> "https://www.youtube.com/watch?v=$ytId"
                rawUrl != null && (rawUrl.startsWith("https://") || rawUrl.startsWith("http://")) -> rawUrl
                else -> return null
            }

            val title = firstNonBlank(obj, "title", "name") ?: return null
            val creator = firstNonBlank(obj, "channel", "channel_name", "channelName", "author", "creator") ?: "YouTube"
            val summary = firstNonBlank(obj, "summary", "description", "blurb")
            val whyLikes = firstNonBlank(obj, "why_hn", "why_hn_likes_it", "why_likes_it", "whyHnLikesIt")
            val reason = firstNonBlank(obj, "reason")
            val contentTypeLabel = firstNonBlank(obj, "content_type", "contentType")
            val level = firstNonBlank(obj, "level")
            val shelfLife = firstNonBlank(obj, "shelf_life", "shelfLife")
            val viaTopic = firstNonBlank(obj, "via", "via_topic", "viaTopic")

            // Extract real area_name, category IDs, and category names from nested `categories[]` objects
            var area = firstNonBlank(obj, "area_name", "areaName", "area", "domain")
            val categoryIds = ArrayList<String>()
            val categoryNames = ArrayList<String>()
            val catsArr = obj.optJSONArray("categories")
            if (catsArr != null) {
                for (i in 0 until catsArr.length()) {
                    when (val el = catsArr.opt(i)) {
                        is JSONObject -> {
                            val catId = firstNonBlank(el, "id", "slug")
                            val catName = firstNonBlank(el, "name", "title")
                            if (area == null) {
                                area = firstNonBlank(el, "area_name", "areaName", "area")
                            }
                            if (catId != null) categoryIds.add(catId)
                            if (catName != null) categoryNames.add(catName)
                            if (catId == null && catName != null) categoryIds.add(slugify(catName))
                        }
                        is String -> {
                            val name = el.trim()
                            if (name.isNotEmpty()) {
                                categoryNames.add(name)
                                categoryIds.add(slugify(name))
                            }
                        }
                    }
                }
            }

            val tagStrings = extractStringList(obj, "topics", "tags")
            val singleCat = firstNonBlank(obj, "category", "topic")
            val allTopics = buildList {
                if (singleCat != null && !singleCat.equals(CurioCategories.FOR_YOU, true)) add(singleCat)
                addAll(categoryNames)
                addAll(tagStrings)
            }.distinctBy { it.lowercase() }

            // Also ensure any topic strings added from non-taxonomy shapes get slugified IDs if no categoryIds exist
            val resolvedCatIds = buildList {
                addAll(categoryIds)
                if (categoryIds.isEmpty()) {
                    if (singleCat != null && !singleCat.equals(CurioCategories.FOR_YOU, true)) {
                        add(slugify(singleCat))
                    }
                    tagStrings.forEach { add(slugify(it)) }
                }
            }.distinct()

            val primaryCategory = categoryNames.firstOrNull()
                ?: singleCat?.takeIf { !it.equals(CurioCategories.FOR_YOU, true) }
                ?: tagStrings.firstOrNull()
                ?: area
                ?: CurioCategories.FOR_YOU

            val hnObj = obj.optJSONObject("hn")
            val score = optDoubleNullable(obj, "score", "hn_score", "rank_score", "recommendation_score")
            val mentionCount = optIntNullable(obj, "mention_count", "mentions_count", "mentionsCount", "mentions")
                ?: hnObj?.let { optIntNullable(it, "mentions", "recommenders", "count") }
            val recommendersCount = hnObj?.let { optIntNullable(it, "recommenders") }
                ?: optIntNullable(obj, "recommenders")
            val recMonths = hnObj?.let { optIntNullable(it, "rec_months") }
            val firstRecYear = hnObj?.let { firstNonBlank(it, "first", "first_year") }
            val lastRecYear = hnObj?.let { firstNonBlank(it, "last", "last_year") }
            val quoteText = parseQuoteText(obj)

            val durationMs = parseDurationMs(obj)
            val viewCount = optLongNullable(obj, "view_count", "views", "viewCount")
            val likesCount = optLongNullable(obj, "likes", "like_count", "likesCount")
            val publishedAt = parseTimestampEpochMs(
                firstNonBlank(obj, "published", "published_at", "publishedAt", "upload_date", "date"),
                obj,
                "published_at_ms",
            )
            val lastMentionedAt = parseTimestampEpochMs(
                firstNonBlank(obj, "last_mentioned_at", "lastMentionedAt", "last_seen", "recommended_at")
                    ?: hnObj?.let { firstNonBlank(it, "last_rec", "last_year", "last") },
                obj,
                "last_mentioned_epoch_ms",
            ) ?: publishedAt

            val explicitLong = obj.optBoolean("is_long", false) ||
                obj.optBoolean("isLong", false) ||
                obj.optString("length").equals("long", ignoreCase = true) ||
                obj.optString("format").equals("long", ignoreCase = true)
            val isLongForm = defaultLongForm || explicitLong ||
                (durationMs != null && durationMs >= ContentItem.LONG_FORM_DURATION_MS)

            val thumbnail = firstNonBlank(obj, "thumbnail", "thumbnail_url", "thumbnailUrl")
                ?: ytId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }

            val stableId = ytId ?: RssFeedSource.stableId(canonicalUrl)
            val hnRelatedEdges = parseHnRelatedTuples(stableId, obj.optJSONArray("hn_related"))

            val item = ContentItem(
                id = stableId,
                title = title,
                description = summary,
                thumbnailUrl = thumbnail,
                creator = creator,
                sourceId = sourceId,
                sourceName = BuiltInSources.HACKERTUBE_DISPLAY_NAME,
                sourceType = ContentSourceType.HACKERTUBE,
                contentType = ContentType.VIDEO,
                canonicalUrl = canonicalUrl,
                streamUrl = null, // Discovered separately; resolved on demand via NewPipeExtractor
                durationMs = durationMs,
                publishedAtEpochMs = publishedAt,
                category = primaryCategory,
                savedAtEpochMs = nowEpochMs,
                viewCount = viewCount,
                resolverKey = ytId,
                recommendationScore = score,
                mentionCount = mentionCount,
                lastMentionedAtEpochMs = lastMentionedAt,
                whyHnLikesIt = whyLikes ?: reason,
                topicsCsv = allTopics.takeIf { it.isNotEmpty() }?.joinToString("|"),
                areaName = area,
                isLongForm = isLongForm,
                reason = reason,
                contentTypeLabel = contentTypeLabel,
                level = level,
                shelfLife = shelfLife,
                likesCount = likesCount,
                recommendersCount = recommendersCount,
                recMonths = recMonths,
                firstRecYear = firstRecYear,
                lastRecYear = lastRecYear,
                quoteText = quoteText,
                viaTopic = viaTopic,
            )
            return ParsedHackerTubeVideo(
                item = item,
                categoryIds = resolvedCatIds,
                relatedEdges = hnRelatedEdges,
            )
        }

        private fun parseQuoteText(obj: JSONObject): String? {
            if (!obj.has("quote") || obj.isNull("quote")) return null
            return when (val q = obj.opt("quote")) {
                is JSONObject -> firstNonBlank(q, "text", "quote")
                is String -> q.trim().takeIf { it.isNotEmpty() && it != "null" }
                else -> null
            }
        }

        private fun parseHnRelatedTuples(videoId: String, arr: JSONArray?): List<HackerTubeRelatedEntity> {
            if (arr == null) return emptyList()
            val out = ArrayList<HackerTubeRelatedEntity>(arr.length())
            for (i in 0 until arr.length()) {
                val pair = arr.optJSONArray(i) ?: continue
                val target = pair.optString(0).trim()
                if (target.isEmpty() || target == videoId) continue
                val shared = pair.optDouble(1, Double.NaN).takeIf { !it.isNaN() }
                out.add(
                    HackerTubeRelatedEntity(
                        videoId = videoId,
                        relatedVideoId = target,
                        score = shared,
                        rankOrder = i,
                    ),
                )
            }
            return out
        }

        fun parseTaxonomyJson(raw: String): List<HackerTubeTopicEntity> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return emptyList()
            val out = LinkedHashMap<String, HackerTubeTopicEntity>()

            fun addTopic(
                id: String?,
                name: String?,
                areaId: String,
                areaName: String,
                desc: String?,
                count: Int,
                areaCount: Int = 0,
            ) {
                val cleanName = name?.trim()?.takeIf { it.isNotEmpty() } ?: return
                val cleanId = id?.trim()?.takeIf { it.isNotEmpty() } ?: slugify(cleanName)
                out.putIfAbsent(
                    cleanId,
                    HackerTubeTopicEntity(
                        id = cleanId,
                        name = cleanName,
                        areaId = areaId,
                        areaName = areaName,
                        description = desc?.trim()?.takeIf { it.isNotEmpty() },
                        videoCount = count.coerceAtLeast(0),
                        areaCount = areaCount.coerceAtLeast(0),
                    ),
                )
            }

            if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    // Live /api/browse returns areas containing `categories[]`; support `topics[]` too
                    val nested = obj.optJSONArray("categories") ?: obj.optJSONArray("topics")
                    if (nested != null) {
                        val areaName = firstNonBlank(obj, "name", "title", "area") ?: "General"
                        val areaId = firstNonBlank(obj, "id", "slug") ?: slugify(areaName)
                        val areaCount = optIntNullable(obj, "count", "video_count", "videoCount") ?: 0
                        for (j in 0 until nested.length()) {
                            parseTopicElement(nested.get(j), areaId, areaName, areaCount)?.let {
                                out.putIfAbsent(it.id, it)
                            }
                        }
                    } else {
                        val areaName = firstNonBlank(obj, "area_name", "area", "category", "domain") ?: "General"
                        val areaId = firstNonBlank(obj, "area_id", "areaId") ?: slugify(areaName)
                        addTopic(
                            id = firstNonBlank(obj, "id", "slug"),
                            name = firstNonBlank(obj, "name", "title", "topic"),
                            areaId = areaId,
                            areaName = areaName,
                            desc = firstNonBlank(obj, "description", "summary"),
                            count = optIntNullable(obj, "count", "video_count", "videoCount") ?: 0,
                        )
                    }
                }
            } else if (trimmed.startsWith("{")) {
                val root = JSONObject(trimmed)
                val areas = root.optJSONArray("areas")
                if (areas != null) {
                    for (i in 0 until areas.length()) {
                        val areaObj = areas.optJSONObject(i) ?: continue
                        val areaName = firstNonBlank(areaObj, "name", "title", "area") ?: "General"
                        val areaId = firstNonBlank(areaObj, "id", "slug") ?: slugify(areaName)
                        val areaCount = optIntNullable(areaObj, "count", "video_count", "videoCount") ?: 0
                        // Official taxonomy.json uses `categories[]`; legacy fixtures may use `topics[]`
                        val children = areaObj.optJSONArray("categories")
                            ?: areaObj.optJSONArray("topics")
                            ?: areaObj.optJSONArray("items")
                        if (children != null) {
                            for (j in 0 until children.length()) {
                                parseTopicElement(children.get(j), areaId, areaName, areaCount)?.let {
                                    out.putIfAbsent(it.id, it)
                                }
                            }
                        }
                    }
                }
                val flatTopics = root.optJSONArray("topics") ?: root.optJSONArray("categories")
                if (flatTopics != null) {
                    for (i in 0 until flatTopics.length()) {
                        val item = flatTopics.get(i)
                        if (item is JSONObject) {
                            val areaName = firstNonBlank(item, "area_name", "area", "category", "domain") ?: "General"
                            val areaId = firstNonBlank(item, "area_id", "areaId") ?: slugify(areaName)
                            val nested = item.optJSONArray("categories") ?: item.optJSONArray("topics")
                            if (nested != null) {
                                val containerName = firstNonBlank(item, "name", "title", "area") ?: areaName
                                val containerId = firstNonBlank(item, "id", "slug") ?: slugify(containerName)
                                for (j in 0 until nested.length()) {
                                    parseTopicElement(nested.get(j), containerId, containerName)?.let {
                                        out.putIfAbsent(it.id, it)
                                    }
                                }
                            } else {
                                parseTopicElement(item, areaId, areaName)?.let { out.putIfAbsent(it.id, it) }
                            }
                        }
                    }
                } else if (areas == null) {
                    val keys = root.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        if (k in setOf("areas", "categories", "topics", "version", "meta")) continue
                        val v = root.opt(k)
                        if (v is JSONArray) {
                            val areaId = slugify(k)
                            for (j in 0 until v.length()) {
                                parseTopicElement(v.get(j), areaId, k)?.let { out.putIfAbsent(it.id, it) }
                            }
                        }
                    }
                }
            }
            return out.values.toList()
        }

        fun parsePlaylistsJson(raw: String): List<HackerTubePlaylistSummary> {
            val trimmed = raw.trim()
            if (!trimmed.startsWith("[")) return emptyList()
            val arr = JSONArray(trimmed)
            val out = ArrayList<HackerTubePlaylistSummary>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val slug = firstNonBlank(obj, "slug", "id") ?: continue
                val title = firstNonBlank(obj, "title", "name") ?: continue
                val covers = ArrayList<String>()
                val coverArr = obj.optJSONArray("cover")
                if (coverArr != null) {
                    for (j in 0 until coverArr.length()) {
                        coverArr.optString(j).trim().takeIf { it.isNotEmpty() }?.let(covers::add)
                    }
                }
                out.add(
                    HackerTubePlaylistSummary(
                        slug = slug,
                        title = title,
                        pitch = firstNonBlank(obj, "pitch", "description").orEmpty(),
                        tier = firstNonBlank(obj, "tier") ?: "deep",
                        kind = firstNonBlank(obj, "kind"),
                        minutes = optIntNullable(obj, "minutes") ?: 0,
                        count = optIntNullable(obj, "count") ?: 0,
                        coverVideoIds = covers,
                    ),
                )
            }
            return out
        }

        fun parsePlaylistDetailJson(
            raw: String,
            sourceId: String,
            nowEpochMs: Long = System.currentTimeMillis(),
        ): HackerTubePlaylistDetail {
            val obj = JSONObject(raw)
            val videosArr = obj.optJSONArray("videos") ?: JSONArray()
            val items = ArrayList<HackerTubePlaylistItem>(videosArr.length())
            for (i in 0 until videosArr.length()) {
                val vObj = videosArr.optJSONObject(i) ?: continue
                val parsed = parseVideoObject(vObj, sourceId, nowEpochMs, defaultLongForm = false) ?: continue
                val note = firstNonBlank(vObj, "note")
                items.add(HackerTubePlaylistItem(item = parsed, note = note))
            }
            return HackerTubePlaylistDetail(
                slug = firstNonBlank(obj, "slug", "id").orEmpty(),
                title = firstNonBlank(obj, "title", "name").orEmpty(),
                tier = firstNonBlank(obj, "tier") ?: "deep",
                pitch = firstNonBlank(obj, "pitch").orEmpty(),
                intro = firstNonBlank(obj, "intro").orEmpty(),
                minutes = optIntNullable(obj, "minutes") ?: 0,
                videos = items,
            )
        }

        fun parseStatsJson(raw: String): HackerTubeStats {
            val obj = JSONObject(raw)
            return HackerTubeStats(
                videos = optIntNullable(obj, "videos") ?: 0,
                comments = optIntNullable(obj, "comments") ?: 0,
                recommenders = optIntNullable(obj, "recommenders") ?: 0,
                firstYear = firstNonBlank(obj, "first_year"),
                lastYear = firstNonBlank(obj, "last_year"),
                areas = optIntNullable(obj, "areas") ?: 0,
                categories = optIntNullable(obj, "categories") ?: 0,
            )
        }

        fun parseExportManifestJson(raw: String): HackerTubeExportManifest {
            val obj = JSONObject(raw)
            val zipObj = obj.optJSONObject("zip")
            return HackerTubeExportManifest(
                name = firstNonBlank(obj, "name") ?: "hackertube-data",
                generated = firstNonBlank(obj, "generated").orEmpty(),
                videos = optIntNullable(obj, "videos") ?: 0,
                mentions = optIntNullable(obj, "mentions") ?: 0,
                zipBytes = zipObj?.let { optLongNullable(it, "bytes") } ?: optLongNullable(obj, "zip_bytes"),
            )
        }

        private fun parseTopicElement(
            elem: Any?,
            areaId: String,
            areaName: String,
            areaCount: Int = 0,
        ): HackerTubeTopicEntity? {
            return when (elem) {
                is String -> elem.trim().takeIf { it.isNotEmpty() }?.let {
                    HackerTubeTopicEntity(
                        id = slugify(it),
                        name = it,
                        areaId = areaId,
                        areaName = areaName,
                        areaCount = areaCount.coerceAtLeast(0),
                    )
                }
                is JSONObject -> {
                    val name = firstNonBlank(elem, "name", "title", "topic", "label") ?: return null
                    val id = firstNonBlank(elem, "id", "slug") ?: slugify(name)
                    HackerTubeTopicEntity(
                        id = id,
                        name = name,
                        areaId = areaId,
                        areaName = areaName,
                        description = firstNonBlank(elem, "description", "summary"),
                        videoCount = optIntNullable(elem, "count", "video_count", "videoCount") ?: 0,
                        areaCount = areaCount.coerceAtLeast(0),
                    )
                }
                else -> null
            }
        }

        fun parseMentionObject(
            obj: JSONObject,
            fallbackVideoId: String? = null,
            index: Int = 0,
        ): HackerTubeMentionEntity? {
            val videoId = firstNonBlank(obj, "vid", "video_id", "videoId", "yt_id") ?: fallbackVideoId ?: return null
            val quote = firstNonBlank(obj, "quote", "excerpt")
            val text = firstNonBlank(obj, "text", "comment", "comment_text", "body")
            val why = firstNonBlank(obj, "why")
            if (quote == null && text == null && why == null) return null
            val commentId = firstNonBlank(obj, "hn_comment_id", "id", "comment_id", "hn_id")
                ?: RssFeedSource.stableId("$videoId:${quote ?: text ?: why}:$index")
            val rawUrl = firstNonBlank(obj, "hn_url", "url", "comment_url")
                ?: commentId.takeIf { it.all(Char::isDigit) }?.let { "https://news.ycombinator.com/item?id=$it" }
            val mentionedAt = parseTimestampEpochMs(
                firstNonBlank(obj, "month", "ym", "created_at", "timestamp", "date", "time"),
                obj,
                "time_ms",
            )
            return HackerTubeMentionEntity(
                id = commentId,
                videoId = videoId,
                stance = firstNonBlank(obj, "stance", "label", "sentiment"),
                quote = quote ?: why,
                commentText = text,
                author = firstNonBlank(obj, "author", "by", "user"),
                hnUrl = rawUrl,
                mentionedAtEpochMs = mentionedAt,
            )
        }

        fun parseRelatedArray(
            videoId: String,
            arr: JSONArray?,
        ): List<HackerTubeRelatedEntity> {
            if (arr == null) return emptyList()
            val edges = mutableListOf<HackerTubeRelatedEntity>()
            for (i in 0 until arr.length()) {
                when (val el = arr.opt(i)) {
                    is String -> {
                        val rel = el.trim()
                        if (rel.isNotEmpty() && rel != videoId) {
                            edges.add(HackerTubeRelatedEntity(videoId, rel, score = null, rankOrder = i))
                        }
                    }
                    is JSONObject -> {
                        val rel = firstNonBlank(el, "vid", "video_id", "related_id", "id", "target") ?: continue
                        if (rel == videoId) continue
                        val score = optDoubleNullable(el, "shared_recommenders", "score", "weight", "similarity")
                        edges.add(HackerTubeRelatedEntity(videoId, rel, score = score, rankOrder = i))
                    }
                }
            }
            return edges
        }

        fun slugify(input: String): String =
            input.lowercase()
                .replace(Regex("[^a-z0-9]+"), "-")
                .trim('-')
                .ifBlank { input.lowercase().trim() }

        private fun isLikelyYouTubeId(id: String): Boolean =
            id.length == 11 && id.all { it.isLetterOrDigit() || it == '_' || it == '-' }

        internal fun firstNonBlank(obj: JSONObject, vararg keys: String): String? {
            for (k in keys) {
                if (!obj.has(k) || obj.isNull(k)) continue
                val v = obj.optString(k).trim()
                if (v.isNotEmpty() && v != "null") return v
            }
            return null
        }

        private fun extractStringList(obj: JSONObject, vararg keys: String): List<String> {
            val out = mutableListOf<String>()
            for (k in keys) {
                val arr = obj.optJSONArray(k) ?: continue
                for (i in 0 until arr.length()) {
                    val v = arr.opt(i)
                    when (v) {
                        is String -> v.trim().takeIf { it.isNotEmpty() }?.let(out::add)
                        is JSONObject -> firstNonBlank(v, "name", "title", "id")?.let(out::add)
                    }
                }
            }
            return out
        }

        internal fun optDoubleNullable(obj: JSONObject, vararg keys: String): Double? {
            for (k in keys) {
                if (!obj.has(k) || obj.isNull(k)) continue
                val d = obj.optDouble(k, Double.NaN)
                if (!d.isNaN()) return d
            }
            return null
        }

        internal fun optIntNullable(obj: JSONObject, vararg keys: String): Int? {
            for (k in keys) {
                if (!obj.has(k) || obj.isNull(k)) continue
                val n = obj.optLong(k, Long.MIN_VALUE)
                if (n != Long.MIN_VALUE) return n.toInt()
            }
            return null
        }

        internal fun optLongNullable(obj: JSONObject, vararg keys: String): Long? {
            for (k in keys) {
                if (!obj.has(k) || obj.isNull(k)) continue
                val n = obj.optLong(k, Long.MIN_VALUE)
                if (n != Long.MIN_VALUE && n >= 0L) return n
            }
            return null
        }

        private fun parseDurationMs(obj: JSONObject): Long? {
            optLongNullable(obj, "duration_s", "duration_seconds", "durationSeconds", "length_seconds")?.let {
                if (it > 0L) return it * 1000L
            }
            optLongNullable(obj, "duration_ms", "durationMs")?.let {
                if (it > 0L) return it
            }
            val raw = firstNonBlank(obj, "duration") ?: return null
            raw.toLongOrNull()?.let { if (it > 0L) return it * 1000L }
            val parts = raw.split(':').mapNotNull { it.toLongOrNull() }
            return when (parts.size) {
                2 -> (parts[0] * 60 + parts[1]) * 1000L
                3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000L
                else -> null
            }
        }

        internal fun parseTimestampEpochMs(raw: String?, obj: JSONObject, numericKey: String): Long? {
            if (obj.has(numericKey) && !obj.isNull(numericKey)) {
                val n = obj.optLong(numericKey, -1L)
                if (n > 0L) return if (n < 10_000_000_000L) n * 1000L else n
            }
            if (raw.isNullOrBlank()) return null
            raw.toLongOrNull()?.let { n ->
                if (n > 0L) {
                    return if (n in 1990L..2100L) {
                        LocalDate.of(n.toInt(), 1, 1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                    } else if (n < 10_000_000_000L) {
                        n * 1000L
                    } else {
                        n
                    }
                }
            }
            return try {
                when {
                    raw.matches(Regex("\\d{4}-\\d{2}")) ->
                        YearMonth.parse(raw).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                    raw.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) ->
                        LocalDate.parse(raw).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                    else -> Instant.parse(raw).toEpochMilli()
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}
