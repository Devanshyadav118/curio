package com.example.data.local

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
)
