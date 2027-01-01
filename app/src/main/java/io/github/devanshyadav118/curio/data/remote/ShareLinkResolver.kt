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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Safely captures shared URLs from Android ACTION_SEND intents (YouTube, Instagram, Reddit, web).
 * Performs only a lightweight public OpenGraph meta tag check when reachable — never scrapes
 * private accounts, bypasses logins, or extracts protected media streams.
 */
class ShareLinkResolver(
    private val client: OkHttpClient,
) {
    suspend fun resolveSharedText(sharedText: String): Result<ContentItem> = withContext(Dispatchers.IO) {
        val url = extractFirstUrl(sharedText)
            ?: return@withContext Result.failure(IllegalArgumentException("No valid HTTP/HTTPS link found in shared text."))

        val httpUrl = url.toHttpUrlOrNull()
            ?: return@withContext Result.failure(IllegalArgumentException("Shared URL is invalid."))

        val host = httpUrl.host.lowercase()
        val sourceType = when {
            host.contains("youtube.com") || host.contains("youtu.be") -> ContentSourceType.YOUTUBE_LINK
            else -> ContentSourceType.SHARED_LINK
        }
        val sourceName = when {
            host.contains("youtube.com") || host.contains("youtu.be") -> "YouTube"
            host.contains("instagram.com") -> "Instagram"
            host.contains("reddit.com") || host.contains("redd.it") -> "Reddit"
            else -> httpUrl.host.removePrefix("www.")
        }

        // Only inspect public metadata safely; fall back cleanly to the raw URL if blocked.
        var fetchedTitle: String? = null
        var fetchedThumb: String? = RssFeedSource.extractYouTubeThumbnail(url)
        var fetchedDescription: String? = null

        try {
            val request = Request.Builder()
                .url(httpUrl)
                .get()
                .header("Accept", "text/html")
                .build()
            client.newCall(request).execute().use { response ->
                val contentType = response.header("Content-Type").orEmpty()
                if (response.isSuccessful && contentType.contains("text/html", ignoreCase = true)) {
                    val snippet = response.body?.string()?.take(24_000).orEmpty()
                    fetchedTitle = extractMetaContent(snippet, "og:title")
                        ?: Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                            .find(snippet)?.groupValues?.getOrNull(1)?.let(RssFeedSource::stripHtml)
                    fetchedDescription = extractMetaContent(snippet, "og:description")?.take(280)
                    if (fetchedThumb == null) {
                        fetchedThumb = extractMetaContent(snippet, "og:image")
                            ?.takeIf { it.toHttpUrlOrNull() != null }
                    }
                }
            }
        } catch (_: Exception) {
            // Retain the URL cleanly when metadata cannot be fetched via permitted public methods.
        }

        val fallbackTitle = httpUrl.pathSegments.lastOrNull()?.takeIf { it.isNotBlank() } ?: sourceName
        val cleanNote = sharedText.replace(url, "").trim().takeIf { it.isNotEmpty() }

        Result.success(
            ContentItem(
                id = RssFeedSource.stableId(httpUrl.toString()),
                title = fetchedTitle?.takeIf { it.isNotBlank() } ?: fallbackTitle,
                description = fetchedDescription,
                thumbnailUrl = fetchedThumb,
                creator = sourceName,
                sourceId = "share_intent",
                sourceName = sourceName,
                sourceType = sourceType,
                contentType = if (sourceType == ContentSourceType.YOUTUBE_LINK) ContentType.VIDEO else ContentType.LINK,
                canonicalUrl = httpUrl.toString(),
                streamUrl = null,
                category = CurioCategories.FOR_YOU,
                savedAtEpochMs = System.currentTimeMillis(),
                isInboxItem = true,
                userNote = cleanNote,
            ),
        )
    }

    private fun extractFirstUrl(text: String): String? =
        Regex("https?://\\S+").find(text)?.value?.trimEnd('.', ',', ';', ')', ']')

    private fun extractMetaContent(html: String, property: String): String? {
        val pattern = Regex(
            "<meta[^>]+(?:property|name)=[\"']$property[\"'][^>]+content=[\"']([^\"']+)[\"']",
            RegexOption.IGNORE_CASE,
        )
        return pattern.find(html)?.groupValues?.getOrNull(1)?.let(RssFeedSource::stripHtml)
            ?.takeIf { it.isNotBlank() }
    }
}
