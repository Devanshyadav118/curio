package com.example.model

/**
 * Rich domain models backing the complete native HackerTube catalogue experience inside Curio.
 */
data class HackerTubeTopic(
    val id: String,
    val name: String,
    val areaId: String,
    val areaName: String,
    val description: String? = null,
    val videoCount: Int = 0,
)

data class HackerTubeMention(
    val id: String,
    val videoId: String,
    val stance: String? = null,
    val quote: String? = null,
    val commentText: String? = null,
    val author: String? = null,
    val hnUrl: String? = null,
    val mentionedAtEpochMs: Long? = null,
)

data class DatasetImportState(
    val sourceId: String,
    val status: String = STATUS_IDLE,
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
) {
    val isInProgress: Boolean
        get() = status == STATUS_DOWNLOADING || status == STATUS_IMPORTING

    companion object {
        const val STATUS_IDLE = "idle"
        const val STATUS_DOWNLOADING = "downloading"
        const val STATUS_IMPORTING = "importing"
        const val STATUS_COMPLETED = "completed"
        const val STATUS_FAILED = "failed"

        const val BACKEND_LIVE_API = "api"
        const val BACKEND_OFFICIAL_DATASET = "dataset"
        const val BACKEND_CACHE = "cache"
    }
}

/**
 * Transparent snapshot of local, account-free recommendation state signals.
 */
data class RecommendationSignalsSummary(
    val likedCount: Int = 0,
    val watchedCount: Int = 0,
    val dismissedCount: Int = 0,
    val topTopics: List<String> = emptyList(),
)

/**
 * Metadata discovered lazily when NewPipeExtractor inspects a YouTube video on demand.
 */
data class ExtractedVideoMetadata(
    val canonicalUrl: String,
    val durationMs: Long? = null,
    val viewCount: Long? = null,
    val thumbnailUrl: String? = null,
    val description: String? = null,
    val uploaderName: String? = null,
)
