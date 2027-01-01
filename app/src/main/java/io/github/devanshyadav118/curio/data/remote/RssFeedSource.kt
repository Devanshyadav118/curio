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

import android.util.Xml
import io.github.devanshyadav118.curio.model.ContentItem
import io.github.devanshyadav118.curio.model.ContentSourceType
import io.github.devanshyadav118.curio.model.ContentType
import io.github.devanshyadav118.curio.model.SourceCapabilities
import io.github.devanshyadav118.curio.model.StreamResolution
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.IOException
import java.io.StringReader
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Independent RSS 2.0 and Atom feed adapter using OkHttp + Android XmlPullParser.
 * Supports media enclosures (video/audio), media:thumbnail, and canonical article links.
 */
class RssFeedSource(
    private val client: OkHttpClient,
) : ContentSource {

    override val sourceType: ContentSourceType = ContentSourceType.RSS
    override val capabilities: SourceCapabilities = SourceCapabilities(
        supportsFeed = true,
        supportsDirectPlayback = true,
        supportsExternalPlayback = true,
        supportsDownload = true,
    )

    override suspend fun fetchItems(
        input: String,
        sourceId: String,
        sourceLabel: String?,
        defaultCategory: String,
    ): Result<List<ContentItem>> = withContext(Dispatchers.IO) {
        val httpUrl = input.trim().toHttpUrlOrNull()
            ?: return@withContext Result.failure(IllegalArgumentException("Enter a valid http:// or https:// RSS/Atom URL."))

        val request = Request.Builder()
            .url(httpUrl)
            .get()
            .header("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml, */*")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException("Feed returned HTTP ${response.code}."))
                }
                val xml = response.body?.string().orEmpty()
                if (xml.isBlank()) {
                    return@withContext Result.success(emptyList())
                }
                val label = sourceLabel?.takeIf { it.isNotBlank() } ?: httpUrl.host
                Result.success(parseFeedXml(xml, sourceId, label, defaultCategory))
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
        val feedUrl = sourceFeedUrl?.takeIf { it.isNotBlank() }
        if (feedUrl != null) {
            val refreshed = fetchItems(feedUrl, item.sourceId, item.sourceName, item.category)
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
        return if (!currentUrl.isNullOrBlank() && !forceRefresh) {
            StreamResolution.Playable(
                streamUrl = currentUrl,
                mimeType = item.mimeType,
                expiresAtEpochMs = item.streamExpiresAtEpochMs,
                resolvedAtEpochMs = item.streamResolvedAtEpochMs ?: System.currentTimeMillis(),
            )
        } else {
            StreamResolution.ExternalOnly(
                canonicalUrl = item.canonicalUrl,
                reason = "No fresh direct media enclosure is available for this RSS item.",
            )
        }
    }

    private fun parseFeedXml(
        xml: String,
        sourceId: String,
        sourceLabel: String,
        defaultCategory: String,
    ): List<ContentItem> {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(xml))

        val items = mutableListOf<ContentItem>()
        var feedTitle: String? = null
        var insideItem = false
        var currentTag = ""

        var title = ""
        var link = ""
        var description = ""
        var author = ""
        var pubDate = ""
        var thumbUrl: String? = null
        var enclosureUrl: String? = null
        var enclosureMime: String? = null
        var enclosureLength: Long? = null

        var eventType = parser.eventType
        val now = System.currentTimeMillis()
        while (eventType != XmlPullParser.END_DOCUMENT && items.size < 40) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name.lowercase(Locale.US)
                    currentTag = name
                    if (name == "item" || name == "entry") {
                        insideItem = true
                        title = ""
                        link = ""
                        description = ""
                        author = ""
                        pubDate = ""
                        thumbUrl = null
                        enclosureUrl = null
                        enclosureMime = null
                        enclosureLength = null
                    } else if (insideItem) {
                        when (name) {
                            "enclosure" -> {
                                val url = parser.getAttributeValue(null, "url")?.trim()
                                val type = parser.getAttributeValue(null, "type")?.trim()
                                val len = parser.getAttributeValue(null, "length")?.toLongOrNull()
                                if (!url.isNullOrBlank() && url.toHttpUrlOrNull() != null) {
                                    enclosureUrl = url
                                    enclosureMime = type
                                    enclosureLength = len?.takeIf { it > 0L }
                                }
                            }
                            "media:content" -> {
                                val url = parser.getAttributeValue(null, "url")?.trim()
                                val type = parser.getAttributeValue(null, "type")?.trim()
                                if (enclosureUrl == null && !url.isNullOrBlank() && (type?.startsWith("video/") == true || type?.startsWith("audio/") == true)) {
                                    enclosureUrl = url
                                    enclosureMime = type
                                }
                            }
                            "media:thumbnail", "itunes:image" -> {
                                val url = parser.getAttributeValue(null, "url")
                                    ?: parser.getAttributeValue(null, "href")
                                if (thumbUrl == null && !url.isNullOrBlank() && url.toHttpUrlOrNull() != null) {
                                    thumbUrl = url.trim()
                                }
                            }
                            "link" -> {
                                val href = parser.getAttributeValue(null, "href")?.trim()
                                val rel = parser.getAttributeValue(null, "rel")?.trim()
                                if (!href.isNullOrBlank() && (rel.isNullOrBlank() || rel == "alternate")) {
                                    link = href
                                }
                            }
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    val text = parser.text.orEmpty().trim()
                    if (text.isNotEmpty()) {
                        if (!insideItem && currentTag == "title" && feedTitle == null) {
                            feedTitle = text
                        } else if (insideItem) {
                            when (currentTag) {
                                "title" -> if (title.isEmpty()) title = text
                                "link" -> if (link.isEmpty()) link = text
                                "description", "summary", "content:encoded", "content" ->
                                    if (description.isEmpty()) description = stripHtml(text)
                                "author", "dc:creator", "name" -> if (author.isEmpty()) author = text
                                "pubdate", "published", "updated" -> if (pubDate.isEmpty()) pubDate = text
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val name = parser.name.lowercase(Locale.US)
                    if (name == "item" || name == "entry") {
                        insideItem = false
                        val canonical = link.ifBlank { enclosureUrl.orEmpty() }.trim()
                        if (canonical.toHttpUrlOrNull() != null && title.isNotBlank()) {
                            val isYouTube = canonical.contains("youtube.com/") || canonical.contains("youtu.be/")
                            val inferredType = when {
                                isYouTube -> ContentSourceType.YOUTUBE_LINK
                                else -> ContentSourceType.RSS
                            }
                            val mediaType = when {
                                enclosureMime?.startsWith("audio/") == true -> ContentType.AUDIO
                                enclosureMime?.startsWith("video/") == true || isYouTube -> ContentType.VIDEO
                                else -> ContentType.ARTICLE
                            }
                            val effectiveThumb = thumbUrl ?: extractYouTubeThumbnail(canonical)
                            items.add(
                                ContentItem(
                                    id = stableId(canonical),
                                    title = title,
                                    description = description.takeIf { it.isNotBlank() }?.take(360),
                                    thumbnailUrl = effectiveThumb,
                                    creator = author.ifBlank { feedTitle ?: sourceLabel },
                                    sourceId = sourceId,
                                    sourceName = feedTitle ?: sourceLabel,
                                    sourceType = inferredType,
                                    contentType = mediaType,
                                    canonicalUrl = canonical,
                                    streamUrl = if (!isYouTube) enclosureUrl else null,
                                    publishedAtEpochMs = parseDateEpoch(pubDate),
                                    category = defaultCategory,
                                    mimeType = enclosureMime,
                                    contentLengthBytes = enclosureLength,
                                    savedAtEpochMs = now,
                                ),
                            )
                        }
                    }
                    currentTag = ""
                }
            }
            eventType = parser.next()
        }
        return items
    }

    companion object {
        fun stableId(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
            return digest.take(12).joinToString("") { "%02x".format(it) }
        }

        fun stripHtml(raw: String): String =
            raw.replace(Regex("<[^>]*>"), " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace(Regex("\\s+"), " ")
                .trim()

        fun extractYouTubeVideoId(url: String): String? {
            val patterns = listOf(
                Regex("(?:youtube\\.com/watch\\?.*v=|youtu\\.be/|youtube\\.com/embed/|youtube\\.com/shorts/)([A-Za-z0-9_-]{11})"),
            )
            return patterns.firstNotNullOfOrNull { it.find(url)?.groupValues?.getOrNull(1) }
        }

        fun extractYouTubeThumbnail(url: String): String? =
            extractYouTubeVideoId(url)?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }

        private fun parseDateEpoch(raw: String): Long? {
            if (raw.isBlank()) return null
            val formats = listOf(
                "EEE, dd MMM yyyy HH:mm:ss Z",
                "EEE, dd MMM yyyy HH:mm:ss zzz",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd'T'HH:mm:ssXXX",
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd",
            )
            for (pattern in formats) {
                try {
                    val parsed = SimpleDateFormat(pattern, Locale.US).parse(raw.trim())
                    if (parsed != null) return parsed.time
                } catch (_: Exception) {
                    // Try next format
                }
            }
            return null
        }
    }
}
