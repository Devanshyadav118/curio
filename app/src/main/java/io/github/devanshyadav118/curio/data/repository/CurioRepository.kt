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

package io.github.devanshyadav118.curio.data.repository

import io.github.devanshyadav118.curio.data.remote.HackerTubeFeedPage
import io.github.devanshyadav118.curio.data.remote.MediaProbeResult
import io.github.devanshyadav118.curio.model.ContentItem
import io.github.devanshyadav118.curio.model.ContentSourceType
import io.github.devanshyadav118.curio.model.CurioPreferences
import io.github.devanshyadav118.curio.model.DatasetImportState
import io.github.devanshyadav118.curio.model.DownloadTask
import io.github.devanshyadav118.curio.model.FeedSource
import io.github.devanshyadav118.curio.model.HackerTubeFilterState
import io.github.devanshyadav118.curio.model.HackerTubeMention
import io.github.devanshyadav118.curio.model.HackerTubePlaylistDetail
import io.github.devanshyadav118.curio.model.HackerTubePlaylistSummary
import io.github.devanshyadav118.curio.model.HackerTubeStats
import io.github.devanshyadav118.curio.model.HackerTubeTopic
import io.github.devanshyadav118.curio.model.Playlist
import io.github.devanshyadav118.curio.model.StreamResolution
import io.github.devanshyadav118.curio.model.ThemePreference
import kotlinx.coroutines.flow.Flow

sealed interface BuiltInSyncOutcome {
    data object UpToDate : BuiltInSyncOutcome
    data object NotModified : BuiltInSyncOutcome
    data class Synced(
        val itemCount: Int,
        val backend: String = DatasetImportState.BACKEND_OFFICIAL_DATASET,
        val newlyAddedVideos: Int = 0,
    ) : BuiltInSyncOutcome
    data class NoEndpointConfigured(val source: FeedSource) : BuiltInSyncOutcome
    data class Failed(val message: String, val hasCachedItems: Boolean) : BuiltInSyncOutcome
}

interface CurioRepository {
    val allItems: Flow<List<ContentItem>>
    val feedSources: Flow<List<FeedSource>>
    val playlists: Flow<List<Playlist>>
    val playlistItemMap: Flow<Map<String, Set<String>>>
    val curatedPlaylists: Flow<List<HackerTubePlaylistSummary>>
    val downloads: Flow<List<DownloadTask>>
    val preferences: Flow<CurioPreferences>
    val topics: Flow<List<HackerTubeTopic>>
    val hackerTubeImportState: Flow<DatasetImportState?>
    val relatedAdjacency: Flow<Map<String, Set<String>>>

    val favoriteItems: Flow<List<ContentItem>>
    val watchLaterItems: Flow<List<ContentItem>>
    val historyItems: Flow<List<ContentItem>>
    val continueWatchingItems: Flow<List<ContentItem>>
    val inboxItems: Flow<List<ContentItem>>
    val signalItems: Flow<List<ContentItem>>

    fun observeMentionsForVideo(videoId: String): Flow<List<HackerTubeMention>>
    fun observeRelatedForVideo(contentId: String, videoKey: String): Flow<List<ContentItem>>
    suspend fun searchCatalog(query: String, filters: HackerTubeFilterState = HackerTubeFilterState()): Pair<List<ContentItem>, Boolean>
    suspend fun getVideosForTopic(topicId: String): List<ContentItem>
    suspend fun getVideosForArea(areaName: String): List<ContentItem>
    suspend fun getVideosForTopicPaged(topicId: String, limit: Int = 36, offset: Int = 0): List<ContentItem>
    suspend fun getVideosForAreaPaged(areaName: String, limit: Int = 36, offset: Int = 0): List<ContentItem>
    suspend fun fetchFeedPage(
        limit: Int = 36,
        offset: Int = 0,
        seed: Int? = null,
        likedIds: List<String> = emptyList(),
        watchedIds: List<String> = emptyList(),
        dismissedIds: List<String> = emptyList(),
    ): Result<HackerTubeFeedPage>
    suspend fun fetchLiveList(
        catId: String? = null,
        areaId: String? = null,
        filters: HackerTubeFilterState = HackerTubeFilterState(),
        limit: Int = 36,
        offset: Int = 0,
    ): Result<HackerTubeFeedPage>
    suspend fun fetchCuratedPlaylists(): Result<List<HackerTubePlaylistSummary>>
    suspend fun fetchPlaylistDetail(slug: String): Result<HackerTubePlaylistDetail>
    suspend fun getCuratedPlaylistDetail(slug: String, refreshFromApi: Boolean = false): Result<HackerTubePlaylistDetail>
    suspend fun fetchSiteStats(): Result<HackerTubeStats>
    suspend fun refreshVideoDetail(item: ContentItem)

    suspend fun getItemById(id: String): ContentItem?
    suspend fun saveItem(item: ContentItem)
    suspend fun setFavorite(id: String, favorite: Boolean)
    suspend fun setWatchLater(id: String, watchLater: Boolean)
    suspend fun setCompleted(id: String, completed: Boolean)
    suspend fun setDismissed(id: String, dismissed: Boolean)
    suspend fun dismissFromInbox(id: String)
    suspend fun updateNote(id: String, note: String?)
    suspend fun deleteItem(id: String)

    suspend fun recordPlayStart(id: String)
    suspend fun savePlaybackProgress(id: String, positionMs: Long, durationMs: Long?)
    suspend fun clearHistory()
    suspend fun resetPersonalization()

    suspend fun probeStreamUrl(url: String): Result<MediaProbeResult>
    suspend fun resolvePlayableStream(item: ContentItem, forceRefresh: Boolean = false): StreamResolution
    suspend fun addDirectStream(url: String, customTitle: String?, customCreator: String?, category: String): Result<ContentItem>
    suspend fun addLocalVideo(uriString: String, displayName: String, mimeType: String?, sizeBytes: Long?): ContentItem
    suspend fun captureSharedText(sharedText: String): Result<ContentItem>

    suspend fun ensureBundledAssetsSeeded()
    suspend fun ensureBuiltInSourcesInitialized(): FeedSource
    suspend fun syncBuiltInHackerTube(forceRefresh: Boolean = false): BuiltInSyncOutcome
    suspend fun importOfficialDataset(forceRefresh: Boolean = false): BuiltInSyncOutcome
    suspend fun checkCatalogUpdatesAndSync(forceDownload: Boolean = false): BuiltInSyncOutcome
    suspend fun updateBuiltInHackerTubeUrl(url: String): Result<FeedSource>
    suspend fun setFeedEnabled(feedId: String, enabled: Boolean)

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
    suspend fun setPreferVideoFrames(enabled: Boolean)
}
