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

import android.content.Context
import io.github.devanshyadav118.curio.data.local.ContentDao
import io.github.devanshyadav118.curio.data.local.DatasetImportStateEntity
import io.github.devanshyadav118.curio.data.local.HackerTubeDao
import io.github.devanshyadav118.curio.data.local.HackerTubeMentionEntity
import io.github.devanshyadav118.curio.data.local.HackerTubeRelatedEntity
import io.github.devanshyadav118.curio.data.local.VideoTopicCrossRef
import io.github.devanshyadav118.curio.data.local.toEntity
import io.github.devanshyadav118.curio.model.DatasetImportState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/**
 * Resumable streaming downloader & Room batch importer for the official HackerTube ODC-By 1.0
 * archive (`https://hackertube.org/download/hackertube-data.zip`).
 *
 * Key guarantees:
 * - Never fabricates records or loses user state (likes, watch later, dismissals, history) on update.
 * - Streams zip entries line by line without loading the archive or `embeddings.npy` into RAM.
 * - Skips malformed JSON/JSONL lines safely without aborting the entire catalogue import.
 * - Reports live byte/phase/count progress to Room so the UI stays reactive even across rotations.
 */
class HackerTubeZipImporter(
    private val context: Context,
    baseClient: OkHttpClient,
    private val contentDao: ContentDao,
    private val hackerTubeDao: HackerTubeDao,
) {
    private val client: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    data class ImportResult(
        val notModified: Boolean,
        val videosImported: Int,
        val newlyAddedVideos: Int = 0,
        val mentionsImported: Int,
        val topicsImported: Int,
        val relatedImported: Int,
        val etag: String?,
        val lastModified: String?,
    )

    suspend fun downloadAndImport(
        zipUrl: String,
        sourceId: String = BuiltInSources.HACKERTUBE_SOURCE_ID,
        forceRefresh: Boolean = false,
        manifest: io.github.devanshyadav118.curio.model.HackerTubeExportManifest? = null,
    ): Result<ImportResult> = withContext(Dispatchers.IO) {
        val existingState = hackerTubeDao.getImportState(sourceId)
        val cacheZip = File(context.cacheDir, "hackertube-data.zip")
        val partFile = File(context.cacheDir, "hackertube-data.zip.part")

        var newEtag = existingState?.lastEtag
        var newLastModified = existingState?.lastModified

        try {
            val existingPartBytes = if (!forceRefresh && partFile.exists()) partFile.length() else 0L
            val reqBuilder = Request.Builder()
                .url(zipUrl)
                .header("User-Agent", "CurioAndroid/1.0 (+https://github.com/Devanshyadav118/curio)")

            if (!forceRefresh) {
                existingState?.lastEtag?.takeIf { it.isNotBlank() }?.let {
                    reqBuilder.header("If-None-Match", it)
                }
                existingState?.lastModified?.takeIf { it.isNotBlank() }?.let {
                    reqBuilder.header("If-Modified-Since", it)
                }
                if (existingPartBytes > 0L) {
                    reqBuilder.header("Range", "bytes=$existingPartBytes-")
                }
            }

            updateState(
                sourceId = sourceId,
                status = DatasetImportState.STATUS_DOWNLOADING,
                phase = "downloading",
                progressPercent = 2,
                bytesDownloaded = existingPartBytes,
                totalBytes = existingState?.totalBytes,
                etag = newEtag,
                lastModified = newLastModified,
                error = null,
            )

            val response = client.newCall(reqBuilder.build()).execute()
            response.use { resp ->
                if (resp.code == 304) {
                    updateState(
                        sourceId = sourceId,
                        status = DatasetImportState.STATUS_COMPLETED,
                        phase = "up_to_date",
                        progressPercent = 100,
                        bytesDownloaded = existingState?.bytesDownloaded ?: 0L,
                        totalBytes = existingState?.totalBytes,
                        videos = existingState?.videosImported ?: 0,
                        mentions = existingState?.mentionsImported ?: 0,
                        topics = existingState?.topicsImported ?: 0,
                        related = existingState?.relatedImported ?: 0,
                        etag = resp.header("ETag") ?: newEtag,
                        lastModified = resp.header("Last-Modified") ?: newLastModified,
                        completedAt = System.currentTimeMillis(),
                        error = null,
                    )
                    return@withContext Result.success(
                        ImportResult(
                            notModified = true,
                            videosImported = existingState?.videosImported ?: 0,
                            mentionsImported = existingState?.mentionsImported ?: 0,
                            topicsImported = existingState?.topicsImported ?: 0,
                            relatedImported = existingState?.relatedImported ?: 0,
                            etag = resp.header("ETag") ?: newEtag,
                            lastModified = resp.header("Last-Modified") ?: newLastModified,
                        ),
                    )
                }

                if (resp.code !in 200..299 && resp.code != 206) {
                    throw IOException("Official dataset server returned HTTP ${resp.code}.")
                }

                newEtag = resp.header("ETag") ?: newEtag
                newLastModified = resp.header("Last-Modified") ?: newLastModified

                val append = resp.code == 206 && existingPartBytes > 0L
                val body = resp.body ?: throw IOException("Empty response body from dataset archive.")
                val contentLength = body.contentLength().takeIf { it > 0L }
                val totalExpected = contentLength?.let { if (append) existingPartBytes + it else it }

                FileOutputStream(partFile, append).use { out ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(16 * 1024)
                        var downloaded = if (append) existingPartBytes else 0L
                        var lastReported = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                            downloaded += read
                            if (downloaded - lastReported >= 256 * 1024) {
                                lastReported = downloaded
                                val pct = if (totalExpected != null && totalExpected > 0L) {
                                    ((downloaded * 45L) / totalExpected).toInt().coerceIn(2, 45)
                                } else {
                                    20
                                }
                                updateState(
                                    sourceId = sourceId,
                                    status = DatasetImportState.STATUS_DOWNLOADING,
                                    phase = "downloading",
                                    progressPercent = pct,
                                    bytesDownloaded = downloaded,
                                    totalBytes = totalExpected,
                                    etag = newEtag,
                                    lastModified = newLastModified,
                                    error = null,
                                )
                            }
                        }
                    }
                }
            }

            if (cacheZip.exists()) cacheZip.delete()
            if (!partFile.renameTo(cacheZip)) {
                partFile.copyTo(cacheZip, overwrite = true)
                partFile.delete()
            }

            val parsed = importZipFile(
                zipFile = cacheZip,
                sourceId = sourceId,
                etag = newEtag,
                lastModified = newLastModified,
                manifest = manifest,
            )
            Result.success(parsed)
        } catch (e: Exception) {
            val prev = hackerTubeDao.getImportState(sourceId)
            updateState(
                sourceId = sourceId,
                status = DatasetImportState.STATUS_FAILED,
                phase = prev?.phase,
                progressPercent = prev?.progressPercent ?: 0,
                bytesDownloaded = partFile.takeIf { it.exists() }?.length() ?: (prev?.bytesDownloaded ?: 0L),
                totalBytes = prev?.totalBytes,
                videos = prev?.videosImported ?: 0,
                mentions = prev?.mentionsImported ?: 0,
                topics = prev?.topicsImported ?: 0,
                related = prev?.relatedImported ?: 0,
                etag = prev?.lastEtag,
                lastModified = prev?.lastModified,
                error = e.localizedMessage ?: "Dataset download or import failed.",
            )
            Result.failure(e)
        }
    }

    /**
     * Imports a local `.zip` archive directly (used both after HTTP download and by Robolectric tests).
     */
    suspend fun importZipFile(
        zipFile: File,
        sourceId: String = BuiltInSources.HACKERTUBE_SOURCE_ID,
        etag: String? = null,
        lastModified: String? = null,
        manifest: io.github.devanshyadav118.curio.model.HackerTubeExportManifest? = null,
    ): ImportResult = withContext(Dispatchers.IO) {
        var topicsCount = 0
        var videosCount = 0
        var newlyAddedCount = 0
        var mentionsCount = 0
        var relatedCount = 0

        val existingIds = contentDao.getAllIds().toHashSet()
        val mentionCounts = HashMap<String, Int>()
        val latestMentionTs = HashMap<String, Long>()
        val now = System.currentTimeMillis()
        val fileBytes = zipFile.length()

        ZipInputStream(FileInputStream(zipFile)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.isDirectory) continue
                val fileName = entry.name.substringAfterLast('/').lowercase()

                when (fileName) {
                    "taxonomy.json" -> {
                        updateState(
                            sourceId = sourceId,
                            status = DatasetImportState.STATUS_IMPORTING,
                            phase = "taxonomy",
                            progressPercent = 48,
                            bytesDownloaded = fileBytes,
                            totalBytes = fileBytes,
                            videos = videosCount,
                            mentions = mentionsCount,
                            topics = topicsCount,
                            related = relatedCount,
                            etag = etag,
                            lastModified = lastModified,
                        )
                        val raw = zis.bufferedReader(Charsets.UTF_8).readText()
                        val topics = HackerTubeApiClient.parseTaxonomyJson(raw)
                        if (topics.isNotEmpty()) {
                            topics.chunked(200).forEach { hackerTubeDao.upsertTopics(it) }
                            topicsCount = topics.size
                        }
                    }

                    "videos.jsonl" -> {
                        updateState(
                            sourceId = sourceId,
                            status = DatasetImportState.STATUS_IMPORTING,
                            phase = "videos",
                            progressPercent = 55,
                            bytesDownloaded = fileBytes,
                            totalBytes = fileBytes,
                            videos = videosCount,
                            mentions = mentionsCount,
                            topics = topicsCount,
                            related = relatedCount,
                            etag = etag,
                            lastModified = lastModified,
                        )
                        val reader = BufferedReader(InputStreamReader(zis, Charsets.UTF_8))
                        val newEntities = ArrayList<io.github.devanshyadav118.curio.data.local.ContentItemEntity>(BATCH_SIZE)
                        val topicRefs = ArrayList<VideoTopicCrossRef>(BATCH_SIZE * 2)

                        while (true) {
                            val line = reader.readLine() ?: break
                            val trimmed = line.trim()
                            if (trimmed.isEmpty()) continue
                            val parsed = try {
                                HackerTubeApiClient.parseVideoWithMetadata(
                                    obj = JSONObject(trimmed),
                                    sourceId = sourceId,
                                    nowEpochMs = now,
                                )
                            } catch (_: Exception) {
                                null
                            } ?: continue
                            val item = parsed.item

                            // Merge safely so user likes, watch later, dismissals, notes & progress survive updates
                            if (existingIds.add(item.id)) {
                                newlyAddedCount++
                                newEntities.add(item.toEntity())
                            } else {
                                contentDao.updateCatalogMetadata(
                                    id = item.id,
                                    title = item.title,
                                    description = item.description,
                                    thumbnailUrl = item.thumbnailUrl,
                                    creator = item.creator,
                                    durationMs = item.durationMs,
                                    publishedAtEpochMs = item.publishedAtEpochMs,
                                    category = item.category,
                                    viewCount = item.viewCount,
                                    resolverKey = item.resolverKey,
                                    recommendationScore = item.recommendationScore,
                                    mentionCount = item.mentionCount,
                                    lastMentionedAtEpochMs = item.lastMentionedAtEpochMs,
                                    whyHnLikesIt = item.whyHnLikesIt,
                                    topicsCsv = item.topicsCsv,
                                    areaName = item.areaName,
                                    isLongForm = item.isLongForm,
                                    reason = item.reason,
                                    contentTypeLabel = item.contentTypeLabel,
                                    level = item.level,
                                    shelfLife = item.shelfLife,
                                    likesCount = item.likesCount,
                                    recommendersCount = item.recommendersCount,
                                    recMonths = item.recMonths,
                                    firstRecYear = item.firstRecYear,
                                    lastRecYear = item.lastRecYear,
                                    quoteText = item.quoteText,
                                )
                            }

                            val topicIds = if (parsed.categoryIds.isNotEmpty()) {
                                parsed.categoryIds
                            } else {
                                item.topicList.map { HackerTubeApiClient.slugify(it) }
                            }
                            topicIds.distinct().forEach { tId ->
                                topicRefs.add(VideoTopicCrossRef(videoId = item.id, topicId = tId))
                            }
                            videosCount++

                            if (newEntities.size >= BATCH_SIZE) {
                                contentDao.insertAllIgnore(newEntities)
                                newEntities.clear()
                            }
                            if (topicRefs.size >= BATCH_SIZE * 2) {
                                hackerTubeDao.insertVideoTopics(topicRefs)
                                topicRefs.clear()
                            }
                            if (videosCount % 500 == 0) {
                                updateState(
                                    sourceId = sourceId,
                                    status = DatasetImportState.STATUS_IMPORTING,
                                    phase = "videos",
                                    progressPercent = (55 + (videosCount / 400)).coerceIn(55, 72),
                                    bytesDownloaded = fileBytes,
                                    totalBytes = fileBytes,
                                    videos = videosCount,
                                    mentions = mentionsCount,
                                    topics = topicsCount,
                                    related = relatedCount,
                                    etag = etag,
                                    lastModified = lastModified,
                                )
                            }
                        }
                        if (newEntities.isNotEmpty()) contentDao.insertAllIgnore(newEntities)
                        if (topicRefs.isNotEmpty()) hackerTubeDao.insertVideoTopics(topicRefs)
                    }

                    "mentions.jsonl" -> {
                        val reader = BufferedReader(InputStreamReader(zis, Charsets.UTF_8))
                        val batch = ArrayList<HackerTubeMentionEntity>(MENTION_BATCH_SIZE)
                        var idx = 0
                        while (true) {
                            val line = reader.readLine() ?: break
                            val trimmed = line.trim()
                            if (trimmed.isEmpty()) continue
                            val mention = try {
                                HackerTubeApiClient.parseMentionObject(JSONObject(trimmed), index = idx++)
                            } catch (_: Exception) {
                                null
                            } ?: continue
                            batch.add(mention)
                            mentionCounts[mention.videoId] = (mentionCounts[mention.videoId] ?: 0) + 1
                            mention.mentionedAtEpochMs?.let { ts ->
                                val cur = latestMentionTs[mention.videoId]
                                if (cur == null || ts > cur) latestMentionTs[mention.videoId] = ts
                            }
                            mentionsCount++
                            if (batch.size >= MENTION_BATCH_SIZE) {
                                hackerTubeDao.upsertMentions(batch)
                                batch.clear()
                                if (mentionsCount % 2500 == 0) {
                                    updateState(
                                        sourceId = sourceId,
                                        status = DatasetImportState.STATUS_IMPORTING,
                                        phase = "mentions",
                                        progressPercent = (72 + (mentionsCount / 3000)).coerceIn(72, 88),
                                        bytesDownloaded = fileBytes,
                                        totalBytes = fileBytes,
                                        videos = videosCount,
                                        mentions = mentionsCount,
                                        topics = topicsCount,
                                        related = relatedCount,
                                        etag = etag,
                                        lastModified = lastModified,
                                    )
                                }
                            }
                        }
                        if (batch.isNotEmpty()) hackerTubeDao.upsertMentions(batch)
                    }

                    "related.jsonl" -> {
                        val reader = BufferedReader(InputStreamReader(zis, Charsets.UTF_8))
                        val batch = ArrayList<HackerTubeRelatedEntity>(MENTION_BATCH_SIZE)
                        while (true) {
                            val line = reader.readLine() ?: break
                            val trimmed = line.trim()
                            if (trimmed.isEmpty()) continue
                            val edges = try {
                                val obj = JSONObject(trimmed)
                                val srcId = HackerTubeApiClient.firstNonBlank(obj, "vid", "video_id", "videoId", "id", "source")
                                val nested = obj.optJSONArray("related") ?: obj.optJSONArray("neighbors")
                                when {
                                    srcId != null && nested != null -> HackerTubeApiClient.parseRelatedArray(srcId, nested)
                                    srcId != null -> {
                                        val dst = HackerTubeApiClient.firstNonBlank(obj, "related_id", "relatedVideoId", "target")
                                        if (dst != null && dst != srcId) {
                                            listOf(
                                                HackerTubeRelatedEntity(
                                                    videoId = srcId,
                                                    relatedVideoId = dst,
                                                    score = HackerTubeApiClient.optDoubleNullable(obj, "shared_recommenders", "score", "weight", "similarity"),
                                                    rankOrder = obj.optInt("rank", 0),
                                                ),
                                            )
                                        } else {
                                            emptyList()
                                        }
                                    }
                                    else -> emptyList()
                                }
                            } catch (_: Exception) {
                                emptyList()
                            }
                            if (edges.isNotEmpty()) {
                                batch.addAll(edges)
                                relatedCount += edges.size
                            }
                            if (batch.size >= MENTION_BATCH_SIZE) {
                                hackerTubeDao.upsertRelated(batch)
                                batch.clear()
                            }
                        }
                        if (batch.isNotEmpty()) hackerTubeDao.upsertRelated(batch)
                    }
                    // Intentionally skip embeddings.npy & embedding_ids.json on mobile to avoid high RAM/storage overhead.
                    else -> Unit
                }
                zis.closeEntry()
            }
        }

        // Apply mention aggregates & topic counts cleanly
        updateState(
            sourceId = sourceId,
            status = DatasetImportState.STATUS_IMPORTING,
            phase = "indexing",
            progressPercent = 94,
            bytesDownloaded = fileBytes,
            totalBytes = fileBytes,
            videos = videosCount,
            mentions = mentionsCount,
            topics = topicsCount,
            related = relatedCount,
            etag = etag,
            lastModified = lastModified,
        )
        mentionCounts.forEach { (videoId, count) ->
            hackerTubeDao.updateMentionAggregates(
                videoId = videoId,
                mentionCount = count,
                lastMentionedAtEpochMs = latestMentionTs[videoId],
            )
        }
        hackerTubeDao.recalculateTopicVideoCounts()

        updateState(
            sourceId = sourceId,
            status = DatasetImportState.STATUS_COMPLETED,
            phase = "completed",
            progressPercent = 100,
            bytesDownloaded = fileBytes,
            totalBytes = fileBytes,
            videos = videosCount,
            mentions = mentionsCount,
            topics = topicsCount,
            related = relatedCount,
            etag = etag,
            lastModified = lastModified,
            completedAt = System.currentTimeMillis(),
            error = null,
            manifest = manifest,
            newlyAddedVideos = newlyAddedCount,
        )

        ImportResult(
            notModified = false,
            videosImported = videosCount,
            newlyAddedVideos = newlyAddedCount,
            mentionsImported = mentionsCount,
            topicsImported = topicsCount,
            relatedImported = relatedCount,
            etag = etag,
            lastModified = lastModified,
        )
    }

    private suspend fun updateState(
        sourceId: String,
        status: String,
        phase: String?,
        progressPercent: Int,
        bytesDownloaded: Long,
        totalBytes: Long?,
        videos: Int = 0,
        mentions: Int = 0,
        topics: Int = 0,
        related: Int = 0,
        etag: String? = null,
        lastModified: String? = null,
        completedAt: Long? = null,
        error: String? = null,
        manifest: io.github.devanshyadav118.curio.model.HackerTubeExportManifest? = null,
        newlyAddedVideos: Int? = null,
    ) {
        val prev = hackerTubeDao.getImportState(sourceId)
        hackerTubeDao.upsertImportState(
            DatasetImportStateEntity(
                sourceId = sourceId,
                status = status,
                phase = phase,
                progressPercent = progressPercent.coerceIn(0, 100),
                bytesDownloaded = bytesDownloaded,
                totalBytes = totalBytes,
                videosImported = videos,
                mentionsImported = mentions,
                topicsImported = topics,
                relatedImported = related,
                lastEtag = etag,
                lastModified = lastModified,
                lastCompletedAtEpochMs = completedAt,
                lastError = error,
                activeBackend = DatasetImportState.BACKEND_OFFICIAL_DATASET,
                manifestGenerated = manifest?.generated ?: prev?.manifestGenerated,
                manifestVideos = manifest?.videos ?: prev?.manifestVideos,
                manifestMentions = manifest?.mentions ?: prev?.manifestMentions,
                manifestZipBytes = manifest?.zipBytes ?: prev?.manifestZipBytes,
                newlyAddedVideos = newlyAddedVideos ?: prev?.newlyAddedVideos ?: 0,
            ),
        )
    }

    companion object {
        private const val BATCH_SIZE = 250
        private const val MENTION_BATCH_SIZE = 500
    }
}
