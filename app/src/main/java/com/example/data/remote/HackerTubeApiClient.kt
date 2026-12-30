package com.example.data.remote

import com.example.data.local.HackerTubeMentionEntity
import com.example.data.local.HackerTubeRelatedEntity
import com.example.data.local.HackerTubeTopicEntity
import com.example.model.ContentItem
import com.example.model.ContentSourceType
import com.example.model.ContentType
import com.example.model.CurioCategories
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.time.Instant
import java.util.concurrent.TimeUnit

data class HackerTubeFeedPage(
    val items: List<ContentItem>,
    val hasMore: Boolean = false,
    val nextCursor: String? = null,
)

data class HackerTubeVideoDetailPayload(
    val item: ContentItem?,
    val mentions: List<HackerTubeMentionEntity>,
    val related: List<HackerTubeRelatedEntity>,
)

data class HackerTubeRateLimitException(
    val retryAfterSeconds: Long?,
    override val message: String,
) : IOException(message)

/**
 * Client for HackerTube's live JSON endpoints (`/api/feed`, `/api/list`, `/api/browse`,
 * `/api/search`, `/api/video`, `/api/related`, `/api/playlists`, `/api/playlist`).
 *
 * Uses adaptive schema parsing so minor upstream payload differences never crash Curio,
 * and never fabricates missing durations, view counts, or scores.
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
        limit: Int = 50,
        offset: Int = 0,
        likedIds: List<String> = emptyList(),
        watchedIds: List<String> = emptyList(),
        dismissedIds: List<String> = emptyList(),
        topic: String? = null,
    ): Result<HackerTubeFeedPage> = withContext(Dispatchers.IO) {
        val base = config.normalizedApiBaseUrl.toHttpUrlOrNull()
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid HackerTube API base URL."))
        val url = base.newBuilder()
            .addPathSegments("api/feed")
            .addQueryParameter("limit", limit.toString())
            .addQueryParameter("offset", offset.toString())
            .apply {
                if (!topic.isNullOrBlank() && topic != CurioCategories.FOR_YOU) {
                    addQueryParameter("topic", topic)
                }
                if (likedIds.isNotEmpty()) {
                    addQueryParameter("liked", likedIds.take(40).joinToString(","))
                }
                if (watchedIds.isNotEmpty()) {
                    addQueryParameter("watched", watchedIds.take(40).joinToString(","))
                }
                if (dismissedIds.isNotEmpty()) {
                    addQueryParameter("dismissed", dismissedIds.take(40).joinToString(","))
                }
            }
            .build()

        executeJson(url.toString()).mapCatching { raw ->
            parseFeedPage(
                raw = raw,
                sourceId = BuiltInSources.HACKERTUBE_SOURCE_ID,
                defaultLongForm = false,
            )
        }
    }

    suspend fun fetchList(
        sort: String = "recent",
        topic: String? = null,
        limit: Int = 50,
        offset: Int = 0,
    ): Result<HackerTubeFeedPage> = withContext(Dispatchers.IO) {
        val base = config.normalizedApiBaseUrl.toHttpUrlOrNull()
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid HackerTube API base URL."))
        val url = base.newBuilder()
            .addPathSegments("api/list")
            .addQueryParameter("sort", sort)
            .addQueryParameter("limit", limit.toString())
            .addQueryParameter("offset", offset.toString())
            .apply {
                if (!topic.isNullOrBlank()) {
                    addQueryParameter("topic", topic)
                }
            }
            .build()

        executeJson(url.toString()).mapCatching { raw ->
            parseFeedPage(
                raw = raw,
                sourceId = BuiltInSources.HACKERTUBE_SOURCE_ID,
                defaultLongForm = sort.equals("longs", ignoreCase = true) ||
                    sort.equals("long", ignoreCase = true),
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

    suspend fun search(query: String, limit: Int = 50): Result<HackerTubeFeedPage> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext Result.success(HackerTubeFeedPage(emptyList()))
        val base = config.normalizedApiBaseUrl.toHttpUrlOrNull()
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid HackerTube API base URL."))
        val url = base.newBuilder()
            .addPathSegments("api/search")
            .addQueryParameter("q", trimmed)
            .addQueryParameter("limit", limit.toString())
            .build()
        executeJson(url.toString()).mapCatching { raw ->
            parseFeedPage(raw, BuiltInSources.HACKERTUBE_SOURCE_ID, defaultLongForm = false)
        }
    }

    suspend fun fetchVideoDetail(videoId: String): Result<HackerTubeVideoDetailPayload> = withContext(Dispatchers.IO) {
        val base = config.normalizedApiBaseUrl.toHttpUrlOrNull()
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid HackerTube API base URL."))
        val url = base.newBuilder()
            .addPathSegments("api/video")
            .addQueryParameter("id", videoId)
            .build()
        executeJson(url.toString()).mapCatching { raw ->
            val obj = JSONObject(raw)
            val videoObj = obj.optJSONObject("video") ?: obj
            val item = parseVideoObject(
                obj = videoObj,
                sourceId = BuiltInSources.HACKERTUBE_SOURCE_ID,
                nowEpochMs = System.currentTimeMillis(),
                defaultLongForm = false,
            )
            val mentionsArr = obj.optJSONArray("mentions") ?: videoObj.optJSONArray("mentions")
            val mentions = mutableListOf<HackerTubeMentionEntity>()
            if (mentionsArr != null) {
                for (i in 0 until mentionsArr.length()) {
                    val m = mentionsArr.optJSONObject(i) ?: continue
                    parseMentionObject(m, fallbackVideoId = videoId, index = i)?.let(mentions::add)
                }
            }
            val relatedArr = obj.optJSONArray("related") ?: videoObj.optJSONArray("related")
            val related = parseRelatedArray(videoId, relatedArr)
            HackerTubeVideoDetailPayload(item = item, mentions = mentions, related = related)
        }
    }

    suspend fun fetchRelated(videoId: String): Result<Pair<List<ContentItem>, List<HackerTubeRelatedEntity>>> =
        withContext(Dispatchers.IO) {
            val base = config.normalizedApiBaseUrl.toHttpUrlOrNull()
                ?: return@withContext Result.failure(IllegalArgumentException("Invalid HackerTube API base URL."))
            val url = base.newBuilder()
                .addPathSegments("api/related")
                .addQueryParameter("id", videoId)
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

    private fun executeJson(url: String): Result<String> {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "CurioAndroid/1.0 (+https://github.com/Devanshyadav118/curio)")
                .build()
            client.newCall(request).execute().use { response ->
                when (response.code) {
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
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        fun parseFeedPage(
            raw: String,
            sourceId: String,
            defaultLongForm: Boolean,
            nowEpochMs: Long = System.currentTimeMillis(),
        ): HackerTubeFeedPage {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return HackerTubeFeedPage(emptyList())

            var hasMore = false
            var nextCursor: String? = null
            val array = when {
                trimmed.startsWith("[") -> JSONArray(trimmed)
                trimmed.startsWith("{") -> {
                    val obj = JSONObject(trimmed)
                    hasMore = obj.optBoolean("has_more", obj.optBoolean("hasMore", false))
                    nextCursor = obj.optString("next_cursor")
                        .ifBlank { obj.optString("cursor") }
                        .takeIf { it.isNotBlank() && it != "null" }
                    extractVideoArray(obj) ?: JSONArray()
                }
                else -> JSONArray()
            }

            val items = ArrayList<ContentItem>(array.length())
            val seen = HashSet<String>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val item = parseVideoObject(obj, sourceId, nowEpochMs, defaultLongForm) ?: continue
                val key = item.resolverKey ?: item.id
                if (seen.add(key)) items.add(item)
            }
            return HackerTubeFeedPage(items = items, hasMore = hasMore, nextCursor = nextCursor)
        }

        private fun extractVideoArray(obj: JSONObject): JSONArray? {
            val candidateKeys = listOf("videos", "items", "results", "rows", "feed", "data")
            for (key in candidateKeys) {
                val arr = obj.optJSONArray(key)
                if (arr != null) return arr
            }
            // Some endpoints return { "sections": [ { "videos": [...] } ] }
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
        ): ContentItem? {
            val rawId = firstNonBlank(obj, "video_id", "videoId", "id", "yt_id")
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
            val whyLikes = firstNonBlank(obj, "why_hn_likes_it", "why_likes_it", "whyHnLikesIt", "reason")
            val area = firstNonBlank(obj, "area", "area_name", "areaName", "domain")

            val topics = extractStringList(obj, "topics", "tags", "categories")
            val singleCat = firstNonBlank(obj, "category", "topic")
            val allTopics = buildList {
                if (singleCat != null && !singleCat.equals(CurioCategories.FOR_YOU, true)) add(singleCat)
                addAll(topics)
            }.distinctBy { it.lowercase() }
            val primaryCategory = allTopics.firstOrNull() ?: area ?: CurioCategories.FOR_YOU

            val score = optDoubleNullable(obj, "score", "hn_score", "rank_score", "recommendation_score")
            val mentionCount = optIntNullable(obj, "mention_count", "mentions_count", "mentionsCount", "mentions")
            val durationMs = parseDurationMs(obj)
            val viewCount = optLongNullable(obj, "view_count", "views", "viewCount")
            val publishedAt = parseTimestampEpochMs(
                firstNonBlank(obj, "published_at", "publishedAt", "upload_date", "date"),
                obj,
                "published_at_ms",
            )
            val lastMentionedAt = parseTimestampEpochMs(
                firstNonBlank(obj, "last_mentioned_at", "lastMentionedAt", "last_seen", "recommended_at"),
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
            return ContentItem(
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
                whyHnLikesIt = whyLikes,
                topicsCsv = allTopics.takeIf { it.isNotEmpty() }?.joinToString("|"),
                areaName = area,
                isLongForm = isLongForm,
            )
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
                    ),
                )
            }

            if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val nestedTopics = obj.optJSONArray("topics")
                    if (nestedTopics != null) {
                        val areaName = firstNonBlank(obj, "name", "title", "area") ?: "General"
                        val areaId = firstNonBlank(obj, "id", "slug") ?: slugify(areaName)
                        for (j in 0 until nestedTopics.length()) {
                            parseTopicElement(nestedTopics.get(j), areaId, areaName)?.let {
                                out.putIfAbsent(it.id, it)
                            }
                        }
                    } else {
                        val areaName = firstNonBlank(obj, "area", "area_name", "category", "domain") ?: "General"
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
                val areas = root.optJSONArray("areas") ?: root.optJSONArray("categories")
                if (areas != null) {
                    for (i in 0 until areas.length()) {
                        val areaObj = areas.optJSONObject(i) ?: continue
                        val areaName = firstNonBlank(areaObj, "name", "title", "area") ?: "General"
                        val areaId = firstNonBlank(areaObj, "id", "slug") ?: slugify(areaName)
                        val topicsArr = areaObj.optJSONArray("topics") ?: areaObj.optJSONArray("items")
                        if (topicsArr != null) {
                            for (j in 0 until topicsArr.length()) {
                                parseTopicElement(topicsArr.get(j), areaId, areaName)?.let {
                                    out.putIfAbsent(it.id, it)
                                }
                            }
                        }
                    }
                }
                val flatTopics = root.optJSONArray("topics")
                if (flatTopics != null) {
                    for (i in 0 until flatTopics.length()) {
                        val item = flatTopics.get(i)
                        if (item is JSONObject) {
                            val areaName = firstNonBlank(item, "area", "area_name", "category", "domain") ?: "General"
                            val areaId = firstNonBlank(item, "area_id", "areaId") ?: slugify(areaName)
                            parseTopicElement(item, areaId, areaName)?.let { out.putIfAbsent(it.id, it) }
                        }
                    }
                } else {
                    // Handle dictionary shape { "Systems": ["Compilers", "OS"], ... }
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

        private fun parseTopicElement(
            elem: Any?,
            areaId: String,
            areaName: String,
        ): HackerTubeTopicEntity? {
            return when (elem) {
                is String -> elem.trim().takeIf { it.isNotEmpty() }?.let {
                    HackerTubeTopicEntity(id = slugify(it), name = it, areaId = areaId, areaName = areaName)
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
            val videoId = firstNonBlank(obj, "video_id", "videoId", "yt_id") ?: fallbackVideoId ?: return null
            val quote = firstNonBlank(obj, "quote", "excerpt")
            val text = firstNonBlank(obj, "text", "comment", "comment_text", "body")
            if (quote == null && text == null) return null
            val commentId = firstNonBlank(obj, "id", "comment_id", "hn_id")
                ?: RssFeedSource.stableId("$videoId:${quote ?: text}:$index")
            val rawUrl = firstNonBlank(obj, "hn_url", "url", "comment_url")
                ?: commentId.takeIf { it.all(Char::isDigit) }?.let { "https://news.ycombinator.com/item?id=$it" }
            val mentionedAt = parseTimestampEpochMs(
                firstNonBlank(obj, "created_at", "timestamp", "date", "time"),
                obj,
                "time_ms",
            )
            return HackerTubeMentionEntity(
                id = commentId,
                videoId = videoId,
                stance = firstNonBlank(obj, "stance", "label", "sentiment"),
                quote = quote,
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
                        val rel = firstNonBlank(el, "video_id", "related_id", "id", "target") ?: continue
                        if (rel == videoId) continue
                        val score = optDoubleNullable(el, "score", "weight", "similarity")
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
            optLongNullable(obj, "duration_seconds", "durationSeconds", "length_seconds")?.let {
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

        private fun parseTimestampEpochMs(raw: String?, obj: JSONObject, numericKey: String): Long? {
            if (obj.has(numericKey) && !obj.isNull(numericKey)) {
                val n = obj.optLong(numericKey, -1L)
                if (n > 0L) return if (n < 10_000_000_000L) n * 1000L else n
            }
            if (raw.isNullOrBlank()) return null
            raw.toLongOrNull()?.let { n ->
                if (n > 0L) return if (n < 10_000_000_000L) n * 1000L else n
            }
            return try {
                Instant.parse(raw).toEpochMilli()
            } catch (_: Exception) {
                null
            }
        }
    }
}
