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

package io.github.devanshyadav118.curio.data.local

import android.content.Context
import io.github.devanshyadav118.curio.data.remote.BuiltInSources
import io.github.devanshyadav118.curio.data.remote.HackerTubeApiClient
import io.github.devanshyadav118.curio.model.HackerTubePlaylistDetail
import io.github.devanshyadav118.curio.model.HackerTubePlaylistItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Pre-seeds Curio's Room database on first launch from compact assets bundled directly inside
 * the APK (`hackertube-taxonomy.json` + `hackertube-playlists.json`) so Categories (16 areas /
 * 150 categories) and all 27 curated Playlists (315 ordered talks + editorial notes) open
 * instantaneously without hitting the network or downloading the 17.8 MB bulk dataset.
 */
object BundledHackerTubeAssets {
    private val seedMutex = Mutex()
    private const val ASSET_TAXONOMY = "hackertube-taxonomy.json"
    private const val ASSET_PLAYLISTS = "hackertube-playlists.json"

    suspend fun seedIfNeeded(
        context: Context,
        contentDao: ContentDao,
        hackerTubeDao: HackerTubeDao,
    ) = withContext(Dispatchers.IO) {
        seedMutex.withLock {
            runCatching {
                if (hackerTubeDao.countTopics() == 0) {
                    val taxonomyRaw = context.assets.open(ASSET_TAXONOMY)
                        .bufferedReader(Charsets.UTF_8)
                        .use { it.readText() }
                    val topics = HackerTubeApiClient.parseTaxonomyJson(taxonomyRaw)
                    if (topics.isNotEmpty()) {
                        topics.chunked(200).forEach { hackerTubeDao.upsertTopics(it) }
                    }
                }

                if (hackerTubeDao.countCuratedPlaylists() == 0) {
                    val playlistsRaw = context.assets.open(ASSET_PLAYLISTS)
                        .bufferedReader(Charsets.UTF_8)
                        .use { it.readText() }
                    val parsed = parseBundledPlaylistsJson(playlistsRaw)
                    if (parsed.playlists.isNotEmpty()) {
                        hackerTubeDao.upsertCuratedPlaylists(parsed.playlists)
                    }
                    if (parsed.items.isNotEmpty()) {
                        parsed.items.chunked(200).forEach { batch ->
                            contentDao.insertAllIgnore(batch)
                        }
                    }
                    if (parsed.playlistVideos.isNotEmpty()) {
                        parsed.playlistVideos.chunked(250).forEach { batch ->
                            hackerTubeDao.upsertCuratedPlaylistVideos(batch)
                        }
                    }
                    if (parsed.topicRefs.isNotEmpty()) {
                        parsed.topicRefs.chunked(300).forEach { batch ->
                            hackerTubeDao.insertVideoTopics(batch)
                        }
                    }
                    if (parsed.relatedEdges.isNotEmpty()) {
                        parsed.relatedEdges.chunked(300).forEach { batch ->
                            hackerTubeDao.upsertRelated(batch)
                        }
                    }
                }
            }
        }
    }

    internal data class ParsedBundledPlaylists(
        val playlists: List<HackerTubePlaylistEntity>,
        val playlistVideos: List<HackerTubePlaylistVideoEntity>,
        val items: List<ContentItemEntity>,
        val topicRefs: List<VideoTopicCrossRef>,
        val relatedEdges: List<HackerTubeRelatedEntity>,
        val detailsBySlug: Map<String, HackerTubePlaylistDetail> = emptyMap(),
    )

    internal fun parseBundledPlaylistsJson(
        raw: String,
        sourceId: String = BuiltInSources.HACKERTUBE_SOURCE_ID,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): ParsedBundledPlaylists {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return ParsedBundledPlaylists(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        }
        val root = JSONObject(trimmed)
        val arr = root.optJSONArray("playlists")
            ?: return ParsedBundledPlaylists(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())

        val playlistEntities = ArrayList<HackerTubePlaylistEntity>(arr.length())
        val playlistVideos = ArrayList<HackerTubePlaylistVideoEntity>()
        val itemsById = LinkedHashMap<String, ContentItemEntity>()
        val topicRefs = ArrayList<VideoTopicCrossRef>()
        val relatedEdges = ArrayList<HackerTubeRelatedEntity>()
        val detailsBySlug = LinkedHashMap<String, HackerTubePlaylistDetail>()

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val slug = HackerTubeApiClient.firstNonBlank(obj, "slug", "id") ?: continue
            val title = HackerTubeApiClient.firstNonBlank(obj, "title", "name") ?: continue
            val pitch = HackerTubeApiClient.firstNonBlank(obj, "pitch", "description").orEmpty()
            val intro = HackerTubeApiClient.firstNonBlank(obj, "intro").orEmpty()
            val tier = HackerTubeApiClient.firstNonBlank(obj, "tier") ?: "deep"
            val kind = HackerTubeApiClient.firstNonBlank(obj, "kind")
            val minutes = HackerTubeApiClient.optIntNullable(obj, "minutes") ?: 0

            val covers = ArrayList<String>()
            val coverArr = obj.optJSONArray("cover")
            if (coverArr != null) {
                for (c in 0 until coverArr.length()) {
                    coverArr.optString(c).trim().takeIf { it.isNotEmpty() }?.let(covers::add)
                }
            }

            val videosArr = obj.optJSONArray("videos")
            val detailItems = ArrayList<HackerTubePlaylistItem>()
            if (videosArr != null) {
                for (v in 0 until videosArr.length()) {
                    val vObj = videosArr.optJSONObject(v) ?: continue
                    val parsed = HackerTubeApiClient.parseVideoWithMetadata(
                        obj = vObj,
                        sourceId = sourceId,
                        nowEpochMs = nowEpochMs,
                        defaultLongForm = false,
                    ) ?: continue
                    val item = parsed.item
                    val note = HackerTubeApiClient.firstNonBlank(vObj, "note")
                    itemsById.putIfAbsent(item.id, item.toEntity())
                    playlistVideos.add(
                        HackerTubePlaylistVideoEntity(
                            playlistSlug = slug,
                            videoId = item.id,
                            position = v,
                            note = note,
                        ),
                    )
                    parsed.categoryIds.distinct().forEach { catId ->
                        topicRefs.add(VideoTopicCrossRef(videoId = item.id, topicId = catId))
                    }
                    if (parsed.relatedEdges.isNotEmpty()) {
                        relatedEdges.addAll(parsed.relatedEdges)
                    }
                    detailItems.add(HackerTubePlaylistItem(item = item, note = note))
                }
            }

            val resolvedCovers = if (covers.isNotEmpty()) {
                covers
            } else {
                detailItems.take(4).map { it.item.resolverKey ?: it.item.id }
            }

            playlistEntities.add(
                HackerTubePlaylistEntity(
                    slug = slug,
                    title = title,
                    pitch = pitch,
                    intro = intro,
                    tier = tier,
                    kind = kind,
                    minutes = minutes,
                    videoCount = detailItems.size,
                    coverVideoIdsCsv = resolvedCovers.joinToString(","),
                    sortOrder = i,
                ),
            )
            detailsBySlug[slug] = HackerTubePlaylistDetail(
                slug = slug,
                title = title,
                tier = tier,
                pitch = pitch,
                intro = intro,
                minutes = minutes,
                videos = detailItems,
            )
        }

        return ParsedBundledPlaylists(
            playlists = playlistEntities,
            playlistVideos = playlistVideos,
            items = itemsById.values.toList(),
            topicRefs = topicRefs.distinct(),
            relatedEdges = relatedEdges,
            detailsBySlug = detailsBySlug,
        )
    }
}
