package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ContentDao {
    @Query("SELECT * FROM content_items ORDER BY COALESCE(publishedAtEpochMs, savedAtEpochMs) DESC")
    fun observeAll(): Flow<List<ContentItemEntity>>

    @Query("SELECT * FROM content_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ContentItemEntity?

    @Query("SELECT * FROM content_items WHERE canonicalUrl = :url LIMIT 1")
    suspend fun getByCanonicalUrl(url: String): ContentItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ContentItemEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(items: List<ContentItemEntity>)

    @Query("UPDATE content_items SET isFavorite = :favorite WHERE id = :id")
    suspend fun updateFavorite(id: String, favorite: Boolean)

    @Query("UPDATE content_items SET inWatchLater = :watchLater WHERE id = :id")
    suspend fun updateWatchLater(id: String, watchLater: Boolean)

    @Query("UPDATE content_items SET isCompleted = :completed WHERE id = :id")
    suspend fun updateCompleted(id: String, completed: Boolean)

    @Query("UPDATE content_items SET isInboxItem = :inInbox WHERE id = :id")
    suspend fun updateInbox(id: String, inInbox: Boolean)

    @Query("UPDATE content_items SET userNote = :note WHERE id = :id")
    suspend fun updateNote(id: String, note: String?)

    @Query(
        """
        UPDATE content_items
        SET lastPositionMs = :positionMs,
            durationMs = COALESCE(:durationMs, durationMs),
            lastPlayedAtEpochMs = :playedAtEpochMs
        WHERE id = :id
        """,
    )
    suspend fun updateProgress(id: String, positionMs: Long, durationMs: Long?, playedAtEpochMs: Long)

    @Query(
        """
        UPDATE content_items
        SET playCount = playCount + 1,
            lastPlayedAtEpochMs = :playedAtEpochMs
        WHERE id = :id
        """,
    )
    suspend fun recordPlay(id: String, playedAtEpochMs: Long)

    @Query("UPDATE content_items SET lastPositionMs = 0, lastPlayedAtEpochMs = NULL, playCount = 0")
    suspend fun clearHistory()

    @Query(
        """
        UPDATE content_items
        SET streamUrl = :streamUrl,
            mimeType = COALESCE(:mimeType, mimeType),
            streamResolvedAtEpochMs = :resolvedAtEpochMs,
            streamExpiresAtEpochMs = :expiresAtEpochMs
        WHERE id = :id
        """,
    )
    suspend fun updateResolvedStream(
        id: String,
        streamUrl: String,
        mimeType: String?,
        resolvedAtEpochMs: Long,
        expiresAtEpochMs: Long?,
    )

    @Query("UPDATE content_items SET isDismissed = :dismissed WHERE id = :id")
    suspend fun updateDismissed(id: String, dismissed: Boolean)

    @Query(
        """
        UPDATE content_items
        SET isFavorite = 0,
            isDismissed = 0,
            lastPositionMs = 0,
            lastPlayedAtEpochMs = NULL,
            playCount = 0
        """,
    )
    suspend fun resetPersonalization()

    @Query(
        """
        UPDATE content_items
        SET title = :title,
            description = COALESCE(:description, description),
            thumbnailUrl = COALESCE(:thumbnailUrl, thumbnailUrl),
            creator = :creator,
            durationMs = COALESCE(:durationMs, durationMs),
            publishedAtEpochMs = COALESCE(:publishedAtEpochMs, publishedAtEpochMs),
            category = :category,
            viewCount = COALESCE(:viewCount, viewCount),
            resolverKey = COALESCE(:resolverKey, resolverKey),
            recommendationScore = COALESCE(:recommendationScore, recommendationScore),
            mentionCount = COALESCE(:mentionCount, mentionCount),
            lastMentionedAtEpochMs = COALESCE(:lastMentionedAtEpochMs, lastMentionedAtEpochMs),
            whyHnLikesIt = COALESCE(:whyHnLikesIt, whyHnLikesIt),
            topicsCsv = COALESCE(:topicsCsv, topicsCsv),
            areaName = COALESCE(:areaName, areaName),
            isLongForm = CASE WHEN :isLongForm = 1 THEN 1 ELSE isLongForm END
        WHERE id = :id
        """,
    )
    suspend fun updateCatalogMetadata(
        id: String,
        title: String,
        description: String?,
        thumbnailUrl: String?,
        creator: String,
        durationMs: Long?,
        publishedAtEpochMs: Long?,
        category: String,
        viewCount: Long?,
        resolverKey: String?,
        recommendationScore: Double?,
        mentionCount: Int?,
        lastMentionedAtEpochMs: Long?,
        whyHnLikesIt: String?,
        topicsCsv: String?,
        areaName: String?,
        isLongForm: Boolean,
    )

    @Query(
        """
        UPDATE content_items
        SET durationMs = COALESCE(:durationMs, durationMs),
            viewCount = COALESCE(:viewCount, viewCount),
            thumbnailUrl = COALESCE(:thumbnailUrl, thumbnailUrl),
            description = CASE WHEN description IS NULL OR description = '' THEN COALESCE(:description, description) ELSE description END,
            isLongForm = CASE WHEN :isLongForm = 1 THEN 1 ELSE isLongForm END
        WHERE id = :id
        """,
    )
    suspend fun updateExtractedMetadata(
        id: String,
        durationMs: Long?,
        viewCount: Long?,
        thumbnailUrl: String?,
        description: String?,
        isLongForm: Boolean,
    )

    @Query("SELECT COUNT(*) FROM content_items WHERE sourceId = :sourceId")
    suspend fun countBySource(sourceId: String): Int

    @Query("DELETE FROM content_items WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY createdAtEpochMs DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlist_items")
    fun observeAllCrossRefs(): Flow<List<PlaylistItemCrossRef>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addItemToPlaylist(ref: PlaylistItemCrossRef)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId AND contentId = :contentId")
    suspend fun removeItemFromPlaylist(playlistId: String, contentId: String)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId")
    suspend fun clearPlaylistItems(playlistId: String)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: String)
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM download_tasks ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<DownloadTaskEntity>>

    @Query("SELECT * FROM download_tasks WHERE contentId = :contentId LIMIT 1")
    suspend fun getByContentId(contentId: String): DownloadTaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: DownloadTaskEntity)

    @Query(
        """
        UPDATE download_tasks
        SET status = :status,
            bytesDownloaded = :bytesDownloaded,
            totalBytes = COALESCE(:totalBytes, totalBytes),
            localFilePath = COALESCE(:localFilePath, localFilePath),
            errorMessage = :errorMessage,
            updatedAtEpochMs = :updatedAt,
            progressPercent = COALESCE(:progressPercent, progressPercent)
        WHERE contentId = :contentId
        """,
    )
    suspend fun updateStatus(
        contentId: String,
        status: String,
        bytesDownloaded: Long,
        totalBytes: Long?,
        localFilePath: String?,
        errorMessage: String?,
        updatedAt: Long,
        progressPercent: Float? = null,
    )

    @Query("DELETE FROM download_tasks WHERE contentId = :contentId")
    suspend fun deleteByContentId(contentId: String)
}
