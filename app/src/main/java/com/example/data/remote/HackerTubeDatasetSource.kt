package com.example.data.remote

import com.example.model.ContentItem
import com.example.model.ContentSourceType
import com.example.model.ContentType
import com.example.model.CurioCategories
import com.example.model.SourceCapabilities
import com.example.model.StreamResolution
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

/**
 * HackerTube public dataset / JSON feed adapter.
 *
 * Per Phase 0 API audit: hackertube.org's internal web routes (/api/browse, /api/feed, etc.)
 * are undocumented and subject to change. This adapter intentionally parses only explicit,
 * user-supplied public JSON or JSONL dataset URLs (such as videos.jsonl exports or compatible
 * community mirrors) and never hardcodes undocumented internal endpoints.
 */
class HackerTubeDatasetSource(
    private val client: OkHttpClient,
) : ContentSource {

    override val sourceType: ContentSourceType = ContentSourceType.HACKERTUBE
    override val capabilities: SourceCapabilities = SourceCapabilities(
        supportsSearch = true,
        supportsFeed = true,
        supportsDirectPlayback = false, // YouTube canonical links open via external fallback
        supportsExternalPlayback = true,
        supportsDownload = false,
    )

    override suspend fun fetchItems(
        input: String,
        sourceId: String,
        sourceLabel: String?,
        defaultCategory: String,
    ): Result<List<ContentItem>> = withContext(Dispatchers.IO) {
        val httpUrl = input.trim().toHttpUrlOrNull()
            ?: return@withContext Result.failure(
                IllegalArgumentException("Enter a valid http:// or https:// JSON or JSONL dataset URL."),
            )

        val request = Request.Builder()
            .url(httpUrl)
            .get()
            .header("Accept", "application/json, text/plain, */*")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException("Dataset returned HTTP ${response.code}."))
                }
                val body = response.body?.string().orEmpty().trim()
                if (body.isEmpty()) return@withContext Result.success(emptyList())

                val label = sourceLabel?.takeIf { it.isNotBlank() } ?: "HackerTube"
                Result.success(parseJsonOrJsonl(body, sourceId, label, defaultCategory))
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
            reason = "This HackerTube entry links to an external platform without a permitted direct stream.",
        )
    }

    private fun parseJsonOrJsonl(
        body: String,
        sourceId: String,
        sourceLabel: String,
        defaultCategory: String,
    ): List<ContentItem> {
        val objects = mutableListOf<JSONObject>()
        when {
            body.startsWith("[") -> {
                val array = JSONArray(body)
                for (i in 0 until minOf(array.length(), 100)) {
                    array.optJSONObject(i)?.let(objects::add)
                }
            }
            body.startsWith("{") && !body.contains("\n{") -> {
                val root = JSONObject(body)
                val array = root.optJSONArray("videos") ?: root.optJSONArray("items")
                    ?: throw JSONException("JSON object must contain a \"videos\" or \"items\" array.")
                for (i in 0 until minOf(array.length(), 100)) {
                    array.optJSONObject(i)?.let(objects::add)
                }
            }
            else -> {
                // JSONL format (e.g., HackerTube videos.jsonl)
                for (line in body.lineSequence().take(100)) {
                    val trimmed = line.trim()
                    if (!trimmed.startsWith("{")) continue
                    try {
                        objects.add(JSONObject(trimmed))
                    } catch (_: JSONException) {
                        // Skip malformed individual lines while retaining valid entries
                    }
                }
            }
        }

        val now = System.currentTimeMillis()
        return objects.mapNotNull { obj -> mapObjectToContentItem(obj, sourceId, sourceLabel, defaultCategory, now) }
    }

    private fun mapObjectToContentItem(
        obj: JSONObject,
        sourceId: String,
        sourceLabel: String,
        defaultCategory: String,
        now: Long,
    ): ContentItem? {
        val videoId = obj.optString("video_id").ifBlank { obj.optString("videoId") }.trim()
        val rawUrl = obj.optString("canonicalUrl")
            .ifBlank { obj.optString("streamUrl") }
            .ifBlank { obj.optString("url") }
            .trim()
        val canonicalUrl = when {
            rawUrl.toHttpUrlOrNull() != null -> rawUrl
            videoId.length == 11 -> "https://www.youtube.com/watch?v=$videoId"
            else -> return null
        }

        val directStream = obj.optString("streamUrl").trim().takeIf {
            it.toHttpUrlOrNull() != null &&
                !it.contains("youtube.com/") &&
                !it.contains("youtu.be/")
        }

        val title = obj.optString("title").trim().ifBlank { return null }
        val creator = obj.optString("channel")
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
            .ifBlank { obj.optString("thumbnail") }
            .trim()
            .takeIf { it.toHttpUrlOrNull() != null }
            ?: RssFeedSource.extractYouTubeThumbnail(canonicalUrl)
        val durationMs = when {
            obj.has("durationMs") && !obj.isNull("durationMs") -> obj.optLong("durationMs").takeIf { it > 0L }
            obj.has("duration_seconds") && !obj.isNull("duration_seconds") ->
                (obj.optDouble("duration_seconds") * 1000.0).toLong().takeIf { it > 0L }
            obj.has("durationSeconds") && !obj.isNull("durationSeconds") ->
                (obj.optDouble("durationSeconds") * 1000.0).toLong().takeIf { it > 0L }
            else -> null
        }
        val categoryRaw = obj.optString("category")
            .ifBlank { obj.optString("topic") }
            .trim()
        val category = CurioCategories.ALL_TOPICS.firstOrNull {
            it.equals(categoryRaw, ignoreCase = true)
        } ?: defaultCategory

        val viewCount = when {
            obj.has("viewCount") && !obj.isNull("viewCount") -> obj.optLong("viewCount").takeIf { it >= 0L }
            obj.has("views") && !obj.isNull("views") -> obj.optLong("views").takeIf { it >= 0L }
            else -> null
        }

        return ContentItem(
            id = RssFeedSource.stableId(canonicalUrl),
            title = title,
            description = description,
            thumbnailUrl = thumb,
            creator = creator,
            sourceId = sourceId,
            sourceName = sourceLabel,
            sourceType = if (directStream != null) ContentSourceType.HACKERTUBE else ContentSourceType.YOUTUBE_LINK,
            contentType = ContentType.VIDEO,
            canonicalUrl = canonicalUrl,
            streamUrl = directStream,
            durationMs = durationMs,
            category = category,
            savedAtEpochMs = now,
            viewCount = viewCount,
        )
    }
}
