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

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HackerTubeDao {
    @Query("SELECT * FROM hackertube_topics ORDER BY areaName ASC, name ASC")
    fun observeAllTopics(): Flow<List<HackerTubeTopicEntity>>

    @Query("SELECT * FROM hackertube_topics ORDER BY areaName ASC, name ASC")
    suspend fun getAllTopics(): List<HackerTubeTopicEntity>

    @Query("SELECT COUNT(*) FROM hackertube_topics")
    suspend fun countTopics(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTopics(topics: List<HackerTubeTopicEntity>)

    @Query(
        """
        UPDATE hackertube_topics
        SET videoCount = (
            SELECT COUNT(*) FROM video_topics WHERE video_topics.topicId = hackertube_topics.id
        )
        """,
    )
    suspend fun recalculateTopicVideoCounts()

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertVideoTopics(refs: List<VideoTopicCrossRef>)

    @Query("SELECT * FROM hackertube_mentions WHERE videoId = :videoId ORDER BY mentionedAtEpochMs DESC")
    fun observeMentionsForVideo(videoId: String): Flow<List<HackerTubeMentionEntity>>

    @Query("SELECT * FROM hackertube_mentions WHERE videoId = :videoId ORDER BY mentionedAtEpochMs DESC LIMIT :limit")
    suspend fun getMentionsForVideo(videoId: String, limit: Int = 50): List<HackerTubeMentionEntity>

    @Query("SELECT COUNT(*) FROM hackertube_mentions")
    suspend fun countMentions(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMentions(mentions: List<HackerTubeMentionEntity>)

    @Query(
        """
        SELECT ci.* FROM content_items ci
        INNER JOIN hackertube_related rel
            ON (ci.id = rel.relatedVideoId OR ci.resolverKey = rel.relatedVideoId)
        WHERE rel.videoId = :videoKey OR rel.videoId = :contentId
        ORDER BY COALESCE(rel.score, 0.0) DESC, rel.rankOrder ASC
        LIMIT :limit
        """,
    )
    fun observeRelatedItems(contentId: String, videoKey: String, limit: Int = 20): Flow<List<ContentItemEntity>>

    @Query(
        """
        SELECT ci.* FROM content_items ci
        INNER JOIN hackertube_related rel
            ON (ci.id = rel.relatedVideoId OR ci.resolverKey = rel.relatedVideoId)
        WHERE rel.videoId = :videoKey OR rel.videoId = :contentId
        ORDER BY COALESCE(rel.score, 0.0) DESC, rel.rankOrder ASC
        LIMIT :limit
        """,
    )
    suspend fun getRelatedItems(contentId: String, videoKey: String, limit: Int = 20): List<ContentItemEntity>

    @Query("SELECT * FROM hackertube_related")
    suspend fun getAllRelatedEdges(): List<HackerTubeRelatedEntity>

    @Query("SELECT COUNT(*) FROM hackertube_related")
    suspend fun countRelated(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRelated(edges: List<HackerTubeRelatedEntity>)

    @Query("SELECT * FROM dataset_import_state WHERE sourceId = :sourceId LIMIT 1")
    fun observeImportState(sourceId: String): Flow<DatasetImportStateEntity?>

    @Query("SELECT * FROM dataset_import_state WHERE sourceId = :sourceId LIMIT 1")
    suspend fun getImportState(sourceId: String): DatasetImportStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertImportState(state: DatasetImportStateEntity)

    @Query(
        """
        UPDATE content_items
        SET mentionCount = COALESCE(:mentionCount, mentionCount),
            lastMentionedAtEpochMs = COALESCE(:lastMentionedAtEpochMs, lastMentionedAtEpochMs)
        WHERE resolverKey = :videoId OR id = :videoId
        """,
    )
    suspend fun updateMentionAggregates(videoId: String, mentionCount: Int?, lastMentionedAtEpochMs: Long?)

    @Query(
        """
        SELECT ci.* FROM content_items ci
        WHERE LOWER(ci.title) LIKE '%' || :q || '%'
           OR LOWER(ci.creator) LIKE '%' || :q || '%'
           OR LOWER(COALESCE(ci.description, '')) LIKE '%' || :q || '%'
           OR LOWER(COALESCE(ci.whyHnLikesIt, '')) LIKE '%' || :q || '%'
           OR LOWER(COALESCE(ci.topicsCsv, '')) LIKE '%' || :q || '%'
           OR LOWER(COALESCE(ci.areaName, '')) LIKE '%' || :q || '%'
           OR LOWER(ci.category) LIKE '%' || :q || '%'
           OR EXISTS (
                SELECT 1 FROM hackertube_mentions m
                WHERE (m.videoId = ci.resolverKey OR m.videoId = ci.id)
                  AND (LOWER(COALESCE(m.quote, '')) LIKE '%' || :q || '%'
                    OR LOWER(COALESCE(m.commentText, '')) LIKE '%' || :q || '%')
           )
        ORDER BY COALESCE(ci.recommendationScore, 0.0) DESC, COALESCE(ci.lastMentionedAtEpochMs, ci.savedAtEpochMs) DESC
        LIMIT :limit
        """,
    )
    suspend fun searchCatalog(q: String, limit: Int = 150): List<ContentItemEntity>

    @Query(
        """
        SELECT ci.* FROM content_items ci
        INNER JOIN video_topics vt ON vt.videoId = ci.id OR vt.videoId = ci.resolverKey
        WHERE vt.topicId = :topicId
        ORDER BY COALESCE(ci.recommendationScore, 0.0) DESC, COALESCE(ci.lastMentionedAtEpochMs, ci.savedAtEpochMs) DESC
        LIMIT :limit OFFSET :offset
        """,
    )
    suspend fun getVideosForTopic(topicId: String, limit: Int = 200, offset: Int = 0): List<ContentItemEntity>

    @Query(
        """
        SELECT ci.* FROM content_items ci
        WHERE LOWER(COALESCE(ci.areaName, '')) = LOWER(:areaName)
        ORDER BY COALESCE(ci.recommendationScore, 0.0) DESC, COALESCE(ci.lastMentionedAtEpochMs, ci.savedAtEpochMs) DESC
        LIMIT :limit OFFSET :offset
        """,
    )
    suspend fun getVideosForArea(areaName: String, limit: Int = 250, offset: Int = 0): List<ContentItemEntity>

    @Query("SELECT * FROM hackertube_playlists ORDER BY sortOrder ASC, title ASC")
    fun observeCuratedPlaylists(): Flow<List<HackerTubePlaylistEntity>>

    @Query("SELECT * FROM hackertube_playlists ORDER BY sortOrder ASC, title ASC")
    suspend fun getAllCuratedPlaylists(): List<HackerTubePlaylistEntity>

    @Query("SELECT * FROM hackertube_playlists WHERE slug = :slug LIMIT 1")
    suspend fun getCuratedPlaylist(slug: String): HackerTubePlaylistEntity?

    @Query("SELECT COUNT(*) FROM hackertube_playlists")
    suspend fun countCuratedPlaylists(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCuratedPlaylists(playlists: List<HackerTubePlaylistEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCuratedPlaylistVideos(rows: List<HackerTubePlaylistVideoEntity>)

    @Query("DELETE FROM hackertube_playlist_videos WHERE playlistSlug = :slug")
    suspend fun deleteCuratedPlaylistVideos(slug: String)

    @Query("SELECT * FROM hackertube_playlist_videos WHERE playlistSlug = :slug ORDER BY position ASC")
    suspend fun getCuratedPlaylistVideoRefs(slug: String): List<HackerTubePlaylistVideoEntity>

    @Query(
        """
        SELECT ci.* FROM content_items ci
        INNER JOIN hackertube_playlist_videos pv ON pv.videoId = ci.id OR pv.videoId = ci.resolverKey
        WHERE pv.playlistSlug = :slug
        ORDER BY pv.position ASC
        """,
    )
    suspend fun getCuratedPlaylistContentItems(slug: String): List<ContentItemEntity>
}
