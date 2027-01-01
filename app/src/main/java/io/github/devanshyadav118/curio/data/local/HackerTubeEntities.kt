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

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "hackertube_topics",
    indices = [Index("areaId"), Index("areaName")],
)
data class HackerTubeTopicEntity(
    @PrimaryKey val id: String,
    val name: String,
    val areaId: String,
    val areaName: String,
    val description: String? = null,
    val videoCount: Int = 0,
    val areaCount: Int = 0,
)

@Entity(
    tableName = "hackertube_playlists",
    indices = [Index("tier"), Index("sortOrder")],
)
data class HackerTubePlaylistEntity(
    @PrimaryKey val slug: String,
    val title: String,
    val pitch: String,
    val intro: String = "",
    val tier: String = "deep",
    val kind: String? = null,
    val minutes: Int = 0,
    val videoCount: Int = 0,
    val coverVideoIdsCsv: String = "",
    val sortOrder: Int = 0,
)

@Entity(
    tableName = "hackertube_playlist_videos",
    primaryKeys = ["playlistSlug", "videoId"],
    indices = [Index("playlistSlug"), Index("position")],
)
data class HackerTubePlaylistVideoEntity(
    val playlistSlug: String,
    val videoId: String,
    val position: Int,
    val note: String? = null,
)

@Entity(
    tableName = "hackertube_mentions",
    indices = [Index("videoId"), Index("mentionedAtEpochMs")],
)
data class HackerTubeMentionEntity(
    @PrimaryKey val id: String,
    val videoId: String,
    val stance: String? = null,
    val quote: String? = null,
    val commentText: String? = null,
    val author: String? = null,
    val hnUrl: String? = null,
    val mentionedAtEpochMs: Long? = null,
)

@Entity(
    tableName = "hackertube_related",
    primaryKeys = ["videoId", "relatedVideoId"],
    indices = [Index("videoId"), Index("relatedVideoId")],
)
data class HackerTubeRelatedEntity(
    val videoId: String,
    val relatedVideoId: String,
    val score: Double? = null,
    val rankOrder: Int = 0,
)

@Entity(
    tableName = "video_topics",
    primaryKeys = ["videoId", "topicId"],
    indices = [Index("topicId")],
)
data class VideoTopicCrossRef(
    val videoId: String,
    val topicId: String,
)

@Entity(tableName = "dataset_import_state")
data class DatasetImportStateEntity(
    @PrimaryKey val sourceId: String,
    val status: String = "idle",
    val phase: String? = null,
    val progressPercent: Int = 0,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long? = null,
    val videosImported: Int = 0,
    val mentionsImported: Int = 0,
    val topicsImported: Int = 0,
    val relatedImported: Int = 0,
    val lastEtag: String? = null,
    val lastModified: String? = null,
    val lastCompletedAtEpochMs: Long? = null,
    val lastError: String? = null,
    val activeBackend: String? = null,
    val manifestGenerated: String? = null,
    val manifestVideos: Int? = null,
    val manifestMentions: Int? = null,
    val manifestZipBytes: Long? = null,
    val newlyAddedVideos: Int = 0,
)
