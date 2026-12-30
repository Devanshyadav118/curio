package com.example.data.repository

import com.example.data.remote.MediaProbeResult
import com.example.model.ContentItem
import com.example.model.ContentSourceType
import com.example.model.CurioPreferences
import com.example.model.DownloadTask
import com.example.model.FeedSource
import com.example.model.Playlist
import com.example.model.StreamResolution
import com.example.model.ThemePreference
import kotlinx.coroutines.flow.Flow

interface CurioRepository {
    val allItems: Flow<List<ContentItem>>
    val feedSources: Flow<List<FeedSource>>
    val playlists: Flow<List<Playlist>>
    val playlistItemMap: Flow<Map<String, Set<String>>>
    val downloads: Flow<List<DownloadTask>>
    val preferences: Flow<CurioPreferences>

    suspend fun getItemById(id: String): ContentItem?
    suspend fun saveItem(item: ContentItem)
    suspend fun setFavorite(id: String, favorite: Boolean)
    suspend fun setWatchLater(id: String, watchLater: Boolean)
    suspend fun setCompleted(id: String, completed: Boolean)
    suspend fun dismissFromInbox(id: String)
    suspend fun updateNote(id: String, note: String?)
    suspend fun deleteItem(id: String)

    suspend fun recordPlayStart(id: String)
    suspend fun savePlaybackProgress(id: String, positionMs: Long, durationMs: Long?)
    suspend fun clearHistory()

    suspend fun probeStreamUrl(url: String): Result<MediaProbeResult>
    suspend fun resolvePlayableStream(item: ContentItem, forceRefresh: Boolean = false): StreamResolution
    suspend fun addDirectStream(url: String, customTitle: String?, customCreator: String?, category: String): Result<ContentItem>
    suspend fun addLocalVideo(uriString: String, displayName: String, mimeType: String?, sizeBytes: Long?): ContentItem
    suspend fun captureSharedText(sharedText: String): Result<ContentItem>

    suspend fun addFeedSource(name: String, feedUrl: String, sourceType: ContentSourceType, category: String): Result<FeedSource>
    suspend fun removeFeedSource(feedId: String)
    suspend fun syncFeed(feed: FeedSource): Result<List<ContentItem>>

    suspend fun createPlaylist(name: String, description: String? = null)
    suspend fun deletePlaylist(playlistId: String)
    suspend fun addItemToPlaylist(playlistId: String, contentId: String)
    suspend fun removeItemFromPlaylist(playlistId: String, contentId: String)

    suspend fun enqueueDownload(item: ContentItem): Result<Unit>
    suspend fun pauseDownload(contentId: String)
    suspend fun deleteDownload(contentId: String)

    suspend fun setThemePreference(pref: ThemePreference)
    suspend fun setDefaultSpeed(speed: Float)
    suspend fun setAutoplayNext(enabled: Boolean)
    suspend fun setHideShortForm(enabled: Boolean)
    suspend fun setGesturesEnabled(enabled: Boolean)
    suspend fun setDefaultSessionMinutes(minutes: Int)
}
