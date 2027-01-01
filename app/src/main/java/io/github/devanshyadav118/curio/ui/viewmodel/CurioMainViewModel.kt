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

package io.github.devanshyadav118.curio.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.devanshyadav118.curio.data.auth.YouTubeAccountManager
import io.github.devanshyadav118.curio.data.auth.YouTubeAccountState
import io.github.devanshyadav118.curio.data.download.MediaDownloadWorker
import io.github.devanshyadav118.curio.data.recommendation.HackerTubeRecommendationEngine
import io.github.devanshyadav118.curio.data.remote.BuiltInSources
import io.github.devanshyadav118.curio.data.remote.MediaProbeResult
import io.github.devanshyadav118.curio.data.repository.BuiltInSyncOutcome
import io.github.devanshyadav118.curio.data.repository.CurioRepository
import io.github.devanshyadav118.curio.model.ActiveSession
import io.github.devanshyadav118.curio.model.ContentItem
import io.github.devanshyadav118.curio.model.ContentSourceType
import io.github.devanshyadav118.curio.model.CurioCategories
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
import io.github.devanshyadav118.curio.model.RecommendationSignalsSummary
import io.github.devanshyadav118.curio.model.ResourceState
import io.github.devanshyadav118.curio.model.SessionGoal
import io.github.devanshyadav118.curio.model.SessionSummary
import io.github.devanshyadav118.curio.model.StreamResolution
import io.github.devanshyadav118.curio.model.ThemePreference
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.random.Random

sealed interface DiscoverRoute {
    data object Overview : DiscoverRoute
    data object Categories : DiscoverRoute
    data class AreaDetail(val areaId: String, val areaName: String) : DiscoverRoute
    data class CategoryDetail(val topic: HackerTubeTopic) : DiscoverRoute
    data object Playlists : DiscoverRoute
    data class PlaylistDetail(val slug: String) : DiscoverRoute
}

data class CurioMainUiState(
    val isLoading: Boolean = true,
    val allItems: List<ContentItem> = emptyList(),
    val homeRankedItems: List<ContentItem> = emptyList(),
    val homeHasMore: Boolean = false,
    val isLoadingHomeMore: Boolean = false,
    val homeFeedError: String? = null,
    val feedSources: List<FeedSource> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val playlistItemMap: Map<String, Set<String>> = emptyMap(),
    val downloads: List<DownloadTask> = emptyList(),
    val preferences: CurioPreferences = CurioPreferences(),
    val topics: List<HackerTubeTopic> = emptyList(),
    val importState: DatasetImportState? = null,
    val recommendationSignals: RecommendationSignalsSummary = RecommendationSignalsSummary(),
    val siteStats: HackerTubeStats? = null,
    val curatedPlaylists: List<HackerTubePlaylistSummary> = emptyList(),
    val selectedPlaylistDetail: HackerTubePlaylistDetail? = null,
    val isLoadingPlaylistDetail: Boolean = false,
    val playlistDetailError: String? = null,
    val availableStorageBytes: Long? = null,
    val selectedCategory: String = CurioCategories.FOR_YOU,
    val homeSearchQuery: String = "",
    val homeFilters: HackerTubeFilterState = HackerTubeFilterState(),
    val isLoadingHomeFilter: Boolean = false,
    val likedItems: List<ContentItem> = emptyList(),
    val watchLaterItems: List<ContentItem> = emptyList(),
    val historyItems: List<ContentItem> = emptyList(),
    val continueWatchingItems: List<ContentItem> = emptyList(),
    val inboxItems: List<ContentItem> = emptyList(),
    val discoverRoute: DiscoverRoute = DiscoverRoute.Overview,
    val discoverSourceFilter: ContentSourceType? = null,
    val discoverSearchQuery: String = "",
    val discoverFilters: HackerTubeFilterState = HackerTubeFilterState(),
    val discoverSearchResults: List<ContentItem> = emptyList(),
    val discoverSearchWeak: Boolean = false,
    val isSearchingCatalog: Boolean = false,
    val selectedDiscoverArea: String? = null,
    val selectedDiscoverTopic: HackerTubeTopic? = null,
    val selectedTopicItems: List<ContentItem> = emptyList(),
    val discoverHasMore: Boolean = false,
    val isLoadingTopicItems: Boolean = false,
    val isLoadingDiscoverMore: Boolean = false,
    val probeUrlInput: String = "",
    val probeState: ResourceState<MediaProbeResult> = ResourceState.Idle,
    val isSyncingFeedId: String? = null,
    val isSyncingBuiltIn: Boolean = false,
    val builtInSyncError: String? = null,
    val builtInNeedsConfig: Boolean = false,
    val builtInHasAttemptedSync: Boolean = false,
    val isAddingStream: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val activeSession: ActiveSession? = null,
    val lastSessionSummary: SessionSummary? = null,
    val youTubeAccount: YouTubeAccountState = YouTubeAccountState(),
) {
    val builtInHackerTubeSource: FeedSource?
        get() = feedSources.firstOrNull { it.id == BuiltInSources.HACKERTUBE_SOURCE_ID || it.isBuiltIn }
    val customFeedSources: List<FeedSource>
        get() = feedSources.filterNot { it.id == BuiltInSources.HACKERTUBE_SOURCE_ID || it.isBuiltIn }
    val availableAreas: List<String>
        get() = topics.map { it.areaName }.filter { it.isNotBlank() }.distinct().sorted()
    val availableCategories: List<String>
        get() {
            val fromTaxonomy = topics
                .sortedWith(compareByDescending<HackerTubeTopic> { it.videoCount }.thenBy { it.name })
                .take(18)
                .map { it.name }
            val dynamicTopics = fromTaxonomy.distinctBy { it.lowercase() }.take(18)
            return CurioCategories.COLLECTION_CHIPS + dynamicTopics
        }
    val completedDownloadsMap: Map<String, String>
        get() = downloads.filter { it.localFilePath != null && it.status.storageKey == "completed" }
            .associate { it.contentId to it.localFilePath!! }
}

private data class PagedListState(
    val items: List<ContentItem> = emptyList(),
    val offset: Int = 0,
    val hasMore: Boolean = false,
    val isLoadingInitial: Boolean = false,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null,
    val seed: Int = Random.nextInt(1, Int.MAX_VALUE),
    val likedSnapshot: List<String> = emptyList(),
    val watchedSnapshot: List<String> = emptyList(),
    val dismissedSnapshot: List<String> = emptyList(),
)

private data class TransientControls(
    val selectedCategory: String = CurioCategories.FOR_YOU,
    val homeSearchQuery: String = "",
    val homeFilters: HackerTubeFilterState = HackerTubeFilterState(),
    val homeFeed: PagedListState = PagedListState(isLoadingInitial = true),
    val discoverBackStack: List<DiscoverRoute> = listOf(DiscoverRoute.Overview),
    val discoverSourceFilter: ContentSourceType? = null,
    val discoverSearchQuery: String = "",
    val discoverFilters: HackerTubeFilterState = HackerTubeFilterState(),
    val discoverSearchResults: List<ContentItem> = emptyList(),
    val discoverSearchWeak: Boolean = false,
    val isSearchingCatalog: Boolean = false,
    val selectedDiscoverArea: String? = null,
    val selectedDiscoverTopic: HackerTubeTopic? = null,
    val discoverList: PagedListState = PagedListState(),
    val siteStats: HackerTubeStats? = null,
    val selectedPlaylistDetail: HackerTubePlaylistDetail? = null,
    val isLoadingPlaylistDetail: Boolean = false,
    val playlistDetailError: String? = null,
    val probeUrlInput: String = "",
    val probeState: ResourceState<MediaProbeResult> = ResourceState.Idle,
    val isSyncingFeedId: String? = null,
    val isSyncingBuiltIn: Boolean = false,
    val builtInSyncError: String? = null,
    val builtInNeedsConfig: Boolean = false,
    val builtInHasAttemptedSync: Boolean = false,
    val isAddingStream: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val activeSession: ActiveSession? = null,
    val lastSessionSummary: SessionSummary? = null,
    val freeStorageBytes: Long? = null,
)

private data class LibraryBundle(
    val favorites: List<ContentItem>,
    val watchLater: List<ContentItem>,
    val history: List<ContentItem>,
    val continueWatching: List<ContentItem>,
    val inbox: List<ContentItem>,
    val signals: List<ContentItem>,
)

private data class FeedsAndPlaylistsBundle(
    val feeds: List<FeedSource>,
    val playlists: List<Playlist>,
    val playlistMap: Map<String, Set<String>>,
    val curatedPlaylists: List<HackerTubePlaylistSummary>,
    val downloads: List<DownloadTask>,
)

private data class CatalogBundle(
    val topics: List<HackerTubeTopic>,
    val importState: DatasetImportState?,
    val prefs: CurioPreferences,
)

@HiltViewModel
class CurioMainViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val repository: CurioRepository,
    private val youTubeAccountManager: YouTubeAccountManager,
) : ViewModel() {

    private val controls = MutableStateFlow(
        TransientControls(freeStorageBytes = MediaDownloadWorker.availableStorageBytes(appContext)),
    )
    private var sessionTickerJob: Job? = null
    private var searchJob: Job? = null
    private var homeSearchJob: Job? = null
    private var homeLoadJob: Job? = null
    private var discoverListJob: Job? = null

    init {
        viewModelScope.launch {
            repository.ensureBundledAssetsSeeded()
            repository.ensureBuiltInSourcesInitialized()
            loadInitialHomeFeed(generateNewSeed = false)
            refreshMetadataLight()
        }
    }

    private val libraryFlow: Flow<LibraryBundle> = combine(
        repository.favoriteItems,
        repository.watchLaterItems,
        repository.historyItems,
        repository.continueWatchingItems,
        repository.inboxItems,
        repository.signalItems,
    ) { arr: Array<List<ContentItem>> ->
        LibraryBundle(
            favorites = arr[0],
            watchLater = arr[1],
            history = arr[2],
            continueWatching = arr[3],
            inbox = arr[4],
            signals = arr[5],
        )
    }

    private val feedsFlow: Flow<FeedsAndPlaylistsBundle> = combine(
        repository.feedSources,
        repository.playlists,
        repository.playlistItemMap,
        repository.curatedPlaylists,
        repository.downloads,
    ) { feeds, playlists, playlistMap, curated, downloads ->
        FeedsAndPlaylistsBundle(feeds, playlists, playlistMap, curated, downloads)
    }

    private val catalogFlow: Flow<CatalogBundle> = combine(
        repository.topics,
        repository.hackerTubeImportState,
        repository.preferences,
    ) { topics, importState, prefs ->
        CatalogBundle(topics, importState, prefs)
    }

    val uiState: StateFlow<CurioMainUiState> = combine(
        libraryFlow,
        feedsFlow,
        catalogFlow,
        controls,
        youTubeAccountManager.state,
    ) { lib, feeds, catalog, ctrl, ytAccount ->
        val overlayById = HashMap<String, ContentItem>(lib.signals.size + lib.watchLater.size + lib.inbox.size)
        lib.inbox.forEach { overlayById[it.id] = it }
        lib.watchLater.forEach { overlayById[it.id] = it }
        lib.favorites.forEach { overlayById[it.id] = it }
        lib.signals.forEach { overlayById[it.id] = it }

        fun overlayUserFlags(items: List<ContentItem>): List<ContentItem> {
            val hideShort = catalog.prefs.hideShortForm
            return items.mapNotNull { item ->
                val saved = overlayById[item.id]
                val merged = if (saved != null) {
                    item.copy(
                        isFavorite = saved.isFavorite,
                        inWatchLater = saved.inWatchLater,
                        isCompleted = saved.isCompleted,
                        isDismissed = saved.isDismissed,
                        isInboxItem = saved.isInboxItem,
                        lastPositionMs = maxOf(item.lastPositionMs, saved.lastPositionMs),
                        lastPlayedAtEpochMs = saved.lastPlayedAtEpochMs ?: item.lastPlayedAtEpochMs,
                        playCount = maxOf(item.playCount, saved.playCount),
                        userNote = saved.userNote ?: item.userNote,
                    )
                } else {
                    item
                }
                if (merged.isDismissed) return@mapNotNull null
                if (hideShort && merged.durationMs != null && merged.durationMs < 60_000L) return@mapNotNull null
                merged
            }
        }

        val homeItems = overlayUserFlags(ctrl.homeFeed.items)
        val discoverListItems = overlayUserFlags(ctrl.discoverList.items)
        val discoverSearchItems = overlayUserFlags(ctrl.discoverSearchResults)
        val playlistDetail = ctrl.selectedPlaylistDetail?.let { detail ->
            detail.copy(
                videos = detail.videos.map { entry ->
                    val saved = overlayById[entry.item.id]
                    if (saved != null) {
                        entry.copy(
                            item = entry.item.copy(
                                isFavorite = saved.isFavorite,
                                inWatchLater = saved.inWatchLater,
                                isCompleted = saved.isCompleted,
                                isDismissed = saved.isDismissed,
                                lastPositionMs = maxOf(entry.item.lastPositionMs, saved.lastPositionMs),
                                lastPlayedAtEpochMs = saved.lastPlayedAtEpochMs ?: entry.item.lastPlayedAtEpochMs,
                                playCount = maxOf(entry.item.playCount, saved.playCount),
                            ),
                        )
                    } else {
                        entry
                    }
                },
            )
        }

        // Compact in-memory working set for playback lookup & Library Saved tab (never loads 6,454 items upfront)
        val workingMap = LinkedHashMap<String, ContentItem>()
        listOf(
            homeItems,
            discoverListItems,
            discoverSearchItems,
            playlistDetail?.videos?.map { it.item }.orEmpty(),
            lib.favorites.filter { !it.isDismissed },
            lib.watchLater,
            lib.history,
            lib.inbox,
        ).forEach { list ->
            list.forEach { item -> workingMap[item.id] = item }
        }

        CurioMainUiState(
            isLoading = ctrl.homeFeed.isLoadingInitial && homeItems.isEmpty(),
            allItems = workingMap.values.toList(),
            homeRankedItems = homeItems,
            homeHasMore = ctrl.homeFeed.hasMore && ctrl.homeSearchQuery.trim().length < 2,
            isLoadingHomeMore = ctrl.homeFeed.isLoadingMore,
            homeFeedError = ctrl.homeFeed.errorMessage,
            feedSources = feeds.feeds,
            playlists = feeds.playlists,
            playlistItemMap = feeds.playlistMap,
            downloads = feeds.downloads,
            preferences = catalog.prefs,
            topics = catalog.topics,
            importState = catalog.importState,
            recommendationSignals = HackerTubeRecommendationEngine.summarizeSignals(lib.signals),
            siteStats = ctrl.siteStats,
            curatedPlaylists = feeds.curatedPlaylists,
            selectedPlaylistDetail = playlistDetail,
            isLoadingPlaylistDetail = ctrl.isLoadingPlaylistDetail,
            playlistDetailError = ctrl.playlistDetailError,
            availableStorageBytes = ctrl.freeStorageBytes,
            selectedCategory = ctrl.selectedCategory,
            homeSearchQuery = ctrl.homeSearchQuery,
            homeFilters = ctrl.homeFilters,
            isLoadingHomeFilter = ctrl.homeFeed.isLoadingInitial,
            likedItems = lib.favorites.filter { !it.isDismissed },
            watchLaterItems = lib.watchLater,
            historyItems = lib.history,
            continueWatchingItems = lib.continueWatching,
            inboxItems = lib.inbox,
            discoverRoute = ctrl.discoverBackStack.lastOrNull() ?: DiscoverRoute.Overview,
            discoverSourceFilter = ctrl.discoverSourceFilter,
            discoverSearchQuery = ctrl.discoverSearchQuery,
            discoverFilters = ctrl.discoverFilters,
            discoverSearchResults = discoverSearchItems,
            discoverSearchWeak = ctrl.discoverSearchWeak,
            isSearchingCatalog = ctrl.isSearchingCatalog,
            selectedDiscoverArea = ctrl.selectedDiscoverArea,
            selectedDiscoverTopic = ctrl.selectedDiscoverTopic,
            selectedTopicItems = discoverListItems,
            discoverHasMore = ctrl.discoverList.hasMore,
            isLoadingTopicItems = ctrl.discoverList.isLoadingInitial,
            isLoadingDiscoverMore = ctrl.discoverList.isLoadingMore,
            probeUrlInput = ctrl.probeUrlInput,
            probeState = ctrl.probeState,
            isSyncingFeedId = ctrl.isSyncingFeedId,
            isSyncingBuiltIn = ctrl.isSyncingBuiltIn,
            builtInSyncError = ctrl.builtInSyncError,
            builtInNeedsConfig = ctrl.builtInNeedsConfig,
            builtInHasAttemptedSync = ctrl.builtInHasAttemptedSync,
            isAddingStream = ctrl.isAddingStream,
            statusMessage = ctrl.statusMessage,
            errorMessage = ctrl.errorMessage,
            activeSession = ctrl.activeSession,
            lastSessionSummary = ctrl.lastSessionSummary,
            youTubeAccount = ytAccount,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CurioMainUiState(isLoading = true),
    )

    private fun refreshMetadataLight() {
        viewModelScope.launch {
            repository.fetchSiteStats().onSuccess { stats ->
                controls.update { it.copy(siteStats = stats) }
            }
        }
        viewModelScope.launch {
            repository.fetchCuratedPlaylists()
        }
    }

    private suspend fun captureSignalSnapshots(): Triple<List<String>, List<String>, List<String>> {
        val signals = repository.signalItems.first()
        val liked = signals.filter { it.isFavorite && !it.isDismissed }.mapNotNull { it.resolverKey ?: it.id }
        val watched = signals.filter { it.playCount > 0 || it.isCompleted || it.lastPlayedAtEpochMs != null }
            .mapNotNull { it.resolverKey ?: it.id }
        val dismissed = signals.filter { it.isDismissed }.mapNotNull { it.resolverKey ?: it.id }
        return Triple(liked, watched, dismissed)
    }

    private fun loadInitialHomeFeed(generateNewSeed: Boolean) {
        homeLoadJob?.cancel()
        homeLoadJob = viewModelScope.launch {
            val seed = if (generateNewSeed) Random.nextInt(1, Int.MAX_VALUE) else controls.value.homeFeed.seed
            val (liked, watched, dismissed) = captureSignalSnapshots()
            val category = controls.value.selectedCategory
            val filters = controls.value.homeFilters

            controls.update {
                it.copy(
                    homeFeed = it.homeFeed.copy(
                        items = emptyList(),
                        offset = 0,
                        hasMore = false,
                        isLoadingInitial = true,
                        isLoadingMore = false,
                        errorMessage = null,
                        seed = seed,
                        likedSnapshot = liked,
                        watchedSnapshot = watched,
                        dismissedSnapshot = dismissed,
                    ),
                )
            }

            fetchHomePage(
                category = category,
                filters = filters,
                offset = 0,
                seed = seed,
                liked = liked,
                watched = watched,
                dismissed = dismissed,
                append = false,
            )
        }
    }

    /**
     * Triggered automatically as the user approaches the bottom of Home feed, loading batches of 36
     * until the API returns fewer than 36 items or an empty page.
     */
    fun loadMoreHomeItems() {
        val ctrl = controls.value
        if (ctrl.homeSearchQuery.trim().length >= 2) return
        val current = ctrl.homeFeed
        if (current.isLoadingInitial || current.isLoadingMore || !current.hasMore) return

        homeLoadJob?.cancel()
        homeLoadJob = viewModelScope.launch {
            controls.update {
                it.copy(homeFeed = it.homeFeed.copy(isLoadingMore = true, errorMessage = null))
            }
            fetchHomePage(
                category = ctrl.selectedCategory,
                filters = ctrl.homeFilters,
                offset = current.offset,
                seed = current.seed,
                liked = current.likedSnapshot,
                watched = current.watchedSnapshot,
                dismissed = current.dismissedSnapshot,
                append = true,
            )
        }
    }

    private suspend fun fetchHomePage(
        category: String,
        filters: HackerTubeFilterState,
        offset: Int,
        seed: Int,
        liked: List<String>,
        watched: List<String>,
        dismissed: List<String>,
        append: Boolean,
    ) {
        val topics = uiState.value.topics
        val matchedTopic = topics.firstOrNull {
            it.name.equals(category, ignoreCase = true) || it.id.equals(category, ignoreCase = true)
        }
        val matchedArea = topics.firstOrNull {
            it.areaName.equals(category, ignoreCase = true) || it.areaId.equals(category, ignoreCase = true)
        }

        val isDefaultForYou = category == CurioCategories.FOR_YOU && !filters.hasActiveFilters
        val result = if (isDefaultForYou) {
            repository.fetchFeedPage(
                limit = PAGE_SIZE,
                offset = offset,
                seed = seed,
                likedIds = liked,
                watchedIds = watched,
                dismissedIds = dismissed,
            )
        } else {
            val effectiveFilters = when (category) {
                CurioCategories.RECENT -> if (filters.sort.isBlank()) filters.copy(sort = "recent") else filters
                CurioCategories.LONGS -> if (filters.duration.isBlank()) filters.copy(duration = "xlong") else filters
                CurioCategories.HIDDEN_GEMS -> filters.copy(gemsOnly = true)
                else -> filters
            }
            repository.fetchLiveList(
                catId = matchedTopic?.id,
                areaId = if (matchedTopic == null) matchedArea?.areaId else null,
                filters = effectiveFilters,
                limit = PAGE_SIZE,
                offset = offset,
            )
        }

        result.fold(
            onSuccess = { page ->
                val rawItems = page.items
                val hasMore = page.hasMore && rawItems.size >= PAGE_SIZE
                controls.update { ctrl ->
                    val combined = if (append) {
                        (ctrl.homeFeed.items + rawItems).distinctBy { it.id }
                    } else {
                        rawItems
                    }
                    ctrl.copy(
                        builtInHasAttemptedSync = true,
                        builtInSyncError = null,
                        homeFeed = ctrl.homeFeed.copy(
                            items = combined,
                            offset = offset + rawItems.size,
                            hasMore = hasMore,
                            isLoadingInitial = false,
                            isLoadingMore = false,
                            errorMessage = null,
                        ),
                    )
                }
            },
            onFailure = { err ->
                // Graceful offline fallback from already-cached Room videos
                val fallback = if (!append) {
                    val localPool = when {
                        matchedTopic != null -> repository.getVideosForTopicPaged(matchedTopic.id, limit = PAGE_SIZE, offset = 0)
                        matchedArea != null -> repository.getVideosForAreaPaged(matchedArea.areaName, limit = PAGE_SIZE, offset = 0)
                        else -> repository.allItems.first().take(PAGE_SIZE)
                    }
                    val rankedFallback = when (category) {
                        CurioCategories.RECENT -> HackerTubeRecommendationEngine.rankRecentlyRecommended(localPool)
                        CurioCategories.LONGS -> HackerTubeRecommendationEngine.filterLongs(localPool)
                        CurioCategories.HIDDEN_GEMS -> HackerTubeRecommendationEngine.filterHiddenGems(localPool)
                        else -> localPool
                    }
                    HackerTubeRecommendationEngine.applyFiltersAndSort(rankedFallback, filters)
                } else {
                    emptyList()
                }
                controls.update { ctrl ->
                    ctrl.copy(
                        builtInHasAttemptedSync = true,
                        builtInSyncError = if (fallback.isEmpty() && !append) err.localizedMessage else null,
                        homeFeed = ctrl.homeFeed.copy(
                            items = if (append) ctrl.homeFeed.items else fallback,
                            hasMore = false,
                            isLoadingInitial = false,
                            isLoadingMore = false,
                            errorMessage = err.localizedMessage ?: "Failed to load videos.",
                        ),
                    )
                }
            },
        )
    }

    /**
     * Generates a fresh For You recommendation seed without stopping or altering active playback.
     */
    fun refreshHomeRecommendations() {
        loadInitialHomeFeed(generateNewSeed = true)
        refreshMetadataLight()
    }

    fun selectCategory(category: String) {
        controls.update {
            it.copy(
                selectedCategory = category,
                homeSearchQuery = "",
            )
        }
        homeSearchJob?.cancel()
        loadInitialHomeFeed(generateNewSeed = false)
    }

    fun updateHomeFilters(filters: HackerTubeFilterState) {
        controls.update { it.copy(homeFilters = filters) }
        val query = controls.value.homeSearchQuery.trim()
        if (query.length >= 2) {
            runHomeLiveSearch(query, filters)
        } else {
            loadInitialHomeFeed(generateNewSeed = false)
        }
    }

    fun onHomeSearchChange(query: String) {
        controls.update { it.copy(homeSearchQuery = query) }
        homeSearchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            if (trimmed.isEmpty()) {
                loadInitialHomeFeed(generateNewSeed = false)
            }
            return
        }
        homeSearchJob = viewModelScope.launch {
            delay(250L)
            runHomeLiveSearch(trimmed, controls.value.homeFilters)
        }
    }

    private fun runHomeLiveSearch(query: String, filters: HackerTubeFilterState) {
        homeLoadJob?.cancel()
        homeLoadJob = viewModelScope.launch {
            controls.update {
                it.copy(
                    homeFeed = it.homeFeed.copy(
                        isLoadingInitial = true,
                        isLoadingMore = false,
                        hasMore = false,
                    ),
                )
            }
            val (results, _) = repository.searchCatalog(query, filters)
            if (controls.value.homeSearchQuery.trim().equals(query, ignoreCase = true)) {
                controls.update {
                    it.copy(
                        homeFeed = it.homeFeed.copy(
                            items = results,
                            offset = results.size,
                            hasMore = false,
                            isLoadingInitial = false,
                            isLoadingMore = false,
                        ),
                    )
                }
            }
        }
    }

    // --- Discover Multi-Level Navigation ---

    fun openDiscoverCategories() {
        controls.update { ctrl ->
            ctrl.copy(discoverBackStack = pushRoute(ctrl.discoverBackStack, DiscoverRoute.Categories))
        }
    }

    fun openDiscoverPlaylists() {
        controls.update { ctrl ->
            ctrl.copy(discoverBackStack = pushRoute(ctrl.discoverBackStack, DiscoverRoute.Playlists))
        }
        viewModelScope.launch { repository.fetchCuratedPlaylists() }
    }

    fun selectDiscoverArea(area: String?) {
        if (area == null) {
            controls.update {
                it.copy(
                    selectedDiscoverArea = null,
                    selectedDiscoverTopic = null,
                    discoverList = PagedListState(),
                )
            }
            return
        }
        val areaId = uiState.value.topics.firstOrNull { it.areaName.equals(area, ignoreCase = true) }?.areaId
            ?: area.lowercase().replace(Regex("[^a-z0-9]+"), "-")
        openDiscoverArea(areaId = areaId, areaName = area)
    }

    fun openDiscoverArea(areaId: String, areaName: String) {
        val route = DiscoverRoute.AreaDetail(areaId = areaId, areaName = areaName)
        controls.update { ctrl ->
            ctrl.copy(
                discoverBackStack = pushRoute(ctrl.discoverBackStack, route),
                selectedDiscoverArea = areaName,
                selectedDiscoverTopic = null,
                discoverList = PagedListState(isLoadingInitial = true),
            )
        }
        loadDiscoverListPage(areaId = areaId, areaName = areaName, topic = null, offset = 0, append = false)
    }

    fun selectDiscoverTopic(topic: HackerTubeTopic?) {
        if (topic == null) {
            controls.update {
                it.copy(selectedDiscoverTopic = null, discoverList = PagedListState())
            }
            return
        }
        openDiscoverCategory(topic)
    }

    fun openDiscoverCategory(topic: HackerTubeTopic) {
        val route = DiscoverRoute.CategoryDetail(topic = topic)
        controls.update { ctrl ->
            ctrl.copy(
                discoverBackStack = pushRoute(ctrl.discoverBackStack, route),
                selectedDiscoverArea = topic.areaName,
                selectedDiscoverTopic = topic,
                discoverList = PagedListState(isLoadingInitial = true),
            )
        }
        loadDiscoverListPage(areaId = null, areaName = topic.areaName, topic = topic, offset = 0, append = false)
    }

    fun loadMoreDiscoverList() {
        val ctrl = controls.value
        val curList = ctrl.discoverList
        if (curList.isLoadingInitial || curList.isLoadingMore || !curList.hasMore) return
        val route = ctrl.discoverBackStack.lastOrNull() ?: return
        when (route) {
            is DiscoverRoute.CategoryDetail -> {
                controls.update { it.copy(discoverList = it.discoverList.copy(isLoadingMore = true)) }
                loadDiscoverListPage(null, route.topic.areaName, route.topic, curList.offset, append = true)
            }
            is DiscoverRoute.AreaDetail -> {
                controls.update { it.copy(discoverList = it.discoverList.copy(isLoadingMore = true)) }
                loadDiscoverListPage(route.areaId, route.areaName, null, curList.offset, append = true)
            }
            else -> Unit
        }
    }

    private fun loadDiscoverListPage(
        areaId: String?,
        areaName: String?,
        topic: HackerTubeTopic?,
        offset: Int,
        append: Boolean,
    ) {
        discoverListJob?.cancel()
        discoverListJob = viewModelScope.launch {
            val filters = controls.value.discoverFilters
            val result = repository.fetchLiveList(
                catId = topic?.id,
                areaId = if (topic == null) areaId else null,
                filters = filters,
                limit = PAGE_SIZE,
                offset = offset,
            )
            result.fold(
                onSuccess = { page ->
                    val raw = page.items
                    val hasMore = page.hasMore && raw.size >= PAGE_SIZE
                    controls.update { ctrl ->
                        val merged = if (append) (ctrl.discoverList.items + raw).distinctBy { it.id } else raw
                        ctrl.copy(
                            discoverList = ctrl.discoverList.copy(
                                items = merged,
                                offset = offset + raw.size,
                                hasMore = hasMore,
                                isLoadingInitial = false,
                                isLoadingMore = false,
                                errorMessage = null,
                            ),
                        )
                    }
                },
                onFailure = { err ->
                    val fallback = if (!append) {
                        val local = when {
                            topic != null -> repository.getVideosForTopicPaged(topic.id, PAGE_SIZE, 0)
                            areaName != null -> repository.getVideosForAreaPaged(areaName, PAGE_SIZE, 0)
                            else -> emptyList()
                        }
                        HackerTubeRecommendationEngine.applyFiltersAndSort(local, filters)
                    } else {
                        emptyList()
                    }
                    controls.update { ctrl ->
                        ctrl.copy(
                            discoverList = ctrl.discoverList.copy(
                                items = if (append) ctrl.discoverList.items else fallback,
                                hasMore = false,
                                isLoadingInitial = false,
                                isLoadingMore = false,
                                errorMessage = err.localizedMessage,
                            ),
                        )
                    }
                },
            )
        }
    }

    fun openCuratedPlaylist(slug: String) {
        val route = DiscoverRoute.PlaylistDetail(slug = slug)
        controls.update {
            it.copy(
                discoverBackStack = pushRoute(it.discoverBackStack, route),
                selectedPlaylistDetail = null,
                isLoadingPlaylistDetail = true,
                playlistDetailError = null,
            )
        }
        viewModelScope.launch {
            repository.getCuratedPlaylistDetail(slug, refreshFromApi = false).fold(
                onSuccess = { detail ->
                    controls.update {
                        it.copy(selectedPlaylistDetail = detail, isLoadingPlaylistDetail = false)
                    }
                },
                onFailure = { err ->
                    controls.update {
                        it.copy(
                            isLoadingPlaylistDetail = false,
                            playlistDetailError = err.localizedMessage ?: "Failed to load playlist.",
                        )
                    }
                },
            )
        }
    }

    fun closeCuratedPlaylist() {
        popDiscoverRoute()
    }

    fun popDiscoverRoute(): Boolean {
        val currentStack = controls.value.discoverBackStack
        if (currentStack.size <= 1) return false
        val trimmed = currentStack.dropLast(1)
        val top = trimmed.last()
        controls.update { ctrl ->
            ctrl.copy(
                discoverBackStack = trimmed,
                selectedPlaylistDetail = if (top is DiscoverRoute.PlaylistDetail) ctrl.selectedPlaylistDetail else null,
                isLoadingPlaylistDetail = false,
                playlistDetailError = null,
            )
        }
        when (top) {
            is DiscoverRoute.AreaDetail -> {
                controls.update {
                    it.copy(
                        selectedDiscoverArea = top.areaName,
                        selectedDiscoverTopic = null,
                        discoverList = PagedListState(isLoadingInitial = true),
                    )
                }
                loadDiscoverListPage(top.areaId, top.areaName, null, offset = 0, append = false)
            }
            is DiscoverRoute.CategoryDetail -> {
                controls.update {
                    it.copy(
                        selectedDiscoverArea = top.topic.areaName,
                        selectedDiscoverTopic = top.topic,
                        discoverList = PagedListState(isLoadingInitial = true),
                    )
                }
                loadDiscoverListPage(null, top.topic.areaName, top.topic, offset = 0, append = false)
            }
            else -> {
                controls.update {
                    it.copy(selectedDiscoverArea = null, selectedDiscoverTopic = null, discoverList = PagedListState())
                }
            }
        }
        return true
    }

    fun resetDiscoverToOverview() {
        controls.update {
            it.copy(
                discoverBackStack = listOf(DiscoverRoute.Overview),
                selectedDiscoverArea = null,
                selectedDiscoverTopic = null,
                discoverList = PagedListState(),
                selectedPlaylistDetail = null,
            )
        }
    }

    private fun pushRoute(stack: List<DiscoverRoute>, route: DiscoverRoute): List<DiscoverRoute> {
        if (stack.lastOrNull() == route) return stack
        // Keep clean hierarchy: Overview -> [Categories ->] AreaDetail -> CategoryDetail
        return stack + route
    }

    /**
     * Handles taps on topic/category/area/tag chips inside video details (`NewPlayerHostScreen`),
     * routing categories/areas into native Discover detail or running search for tags.
     */
    fun filterByChipLabel(label: String) {
        val trimmed = label.trim()
        if (trimmed.isEmpty()) return
        val topics = uiState.value.topics
        val matchedTopic = topics.firstOrNull {
            it.name.equals(trimmed, ignoreCase = true) || it.id.equals(trimmed, ignoreCase = true)
        }
        val matchedArea = topics.firstOrNull {
            it.areaName.equals(trimmed, ignoreCase = true) || it.areaId.equals(trimmed, ignoreCase = true)
        }
        when {
            matchedTopic != null -> openDiscoverCategory(matchedTopic)
            matchedArea != null -> openDiscoverArea(matchedArea.areaId, matchedArea.areaName)
            else -> {
                controls.update {
                    it.copy(
                        discoverBackStack = listOf(DiscoverRoute.Overview),
                        discoverSearchQuery = trimmed,
                    )
                }
                onDiscoverSearchChange(trimmed)
            }
        }
    }

    fun selectDiscoverSource(sourceType: ContentSourceType?) {
        controls.update { it.copy(discoverSourceFilter = sourceType) }
    }

    fun updateDiscoverFilters(filters: HackerTubeFilterState) {
        controls.update { it.copy(discoverFilters = filters) }
        val query = controls.value.discoverSearchQuery.trim()
        val route = controls.value.discoverBackStack.lastOrNull()
        when {
            query.length >= 2 -> {
                searchJob?.cancel()
                searchJob = viewModelScope.launch { runDiscoverSearch(query, filters) }
            }
            route is DiscoverRoute.CategoryDetail -> {
                controls.update { it.copy(discoverList = PagedListState(isLoadingInitial = true)) }
                loadDiscoverListPage(null, route.topic.areaName, route.topic, offset = 0, append = false)
            }
            route is DiscoverRoute.AreaDetail -> {
                controls.update { it.copy(discoverList = PagedListState(isLoadingInitial = true)) }
                loadDiscoverListPage(route.areaId, route.areaName, null, offset = 0, append = false)
            }
        }
    }

    fun onDiscoverSearchChange(query: String) {
        controls.update { it.copy(discoverSearchQuery = query) }
        searchJob?.cancel()
        if (query.trim().length < 2) {
            controls.update {
                it.copy(discoverSearchResults = emptyList(), discoverSearchWeak = false, isSearchingCatalog = false)
            }
            return
        }
        searchJob = viewModelScope.launch {
            delay(220L)
            runDiscoverSearch(query, controls.value.discoverFilters)
        }
    }

    private suspend fun runDiscoverSearch(query: String, filters: HackerTubeFilterState) {
        controls.update { it.copy(isSearchingCatalog = true) }
        val (results, weak) = repository.searchCatalog(query, filters)
        controls.update {
            it.copy(discoverSearchResults = results, discoverSearchWeak = weak, isSearchingCatalog = false)
        }
    }

    fun observeMentionsForVideo(videoId: String): Flow<List<HackerTubeMention>> =
        repository.observeMentionsForVideo(videoId)

    fun observeRelatedForVideo(contentId: String, videoKey: String): Flow<List<ContentItem>> =
        repository.observeRelatedForVideo(contentId, videoKey)

    fun refreshVideoDetail(item: ContentItem) {
        viewModelScope.launch { repository.refreshVideoDetail(item) }
    }

    fun refreshStorage() {
        controls.update { it.copy(freeStorageBytes = MediaDownloadWorker.availableStorageBytes(appContext)) }
    }

    fun onProbeUrlChange(url: String) {
        controls.update { it.copy(probeUrlInput = url) }
    }

    fun inspectUrl() {
        val url = controls.value.probeUrlInput.trim()
        if (url.isEmpty()) {
            controls.update { it.copy(probeState = ResourceState.Error("Enter a valid HTTP/HTTPS stream URL.")) }
            return
        }
        viewModelScope.launch {
            controls.update { it.copy(probeState = ResourceState.Loading) }
            repository.probeStreamUrl(url).fold(
                onSuccess = { probe -> controls.update { it.copy(probeState = ResourceState.Success(probe)) } },
                onFailure = { err ->
                    controls.update {
                        it.copy(probeState = ResourceState.Error(err.localizedMessage ?: "Inspection failed."))
                    }
                },
            )
        }
    }

    fun addDirectStream(url: String, title: String?, creator: String?, category: String, onDone: () -> Unit = {}) {
        if (url.isBlank()) {
            controls.update { it.copy(errorMessage = "Enter a valid HTTP or HTTPS URL.") }
            return
        }
        viewModelScope.launch {
            controls.update { it.copy(isAddingStream = true, errorMessage = null) }
            repository.addDirectStream(url, title, creator, category).fold(
                onSuccess = { item ->
                    controls.update {
                        it.copy(isAddingStream = false, statusMessage = "Saved \"${item.title}\"")
                    }
                    onDone()
                },
                onFailure = { err ->
                    controls.update {
                        it.copy(isAddingStream = false, errorMessage = err.localizedMessage ?: "Failed to add stream.")
                    }
                },
            )
        }
    }

    fun addLocalVideo(uriString: String, displayName: String, mimeType: String?, sizeBytes: Long?) {
        viewModelScope.launch {
            val saved = repository.addLocalVideo(uriString, displayName, mimeType, sizeBytes)
            controls.update { it.copy(statusMessage = "Added \"${saved.title}\"") }
        }
    }

    fun captureSharedText(text: String) {
        viewModelScope.launch {
            repository.captureSharedText(text).fold(
                onSuccess = { saved ->
                    controls.update {
                        it.copy(
                            statusMessage = "Saved shared link \"${saved.title}\" to Library Inbox.",
                            activeSession = it.activeSession?.copy(savedIds = it.activeSession.savedIds + saved.id),
                        )
                    }
                },
                onFailure = { err ->
                    controls.update { it.copy(errorMessage = err.localizedMessage ?: "Could not save shared link.") }
                },
            )
        }
    }

    fun retryBuiltInSync() {
        syncBuiltInHackerTube(forceRefresh = true)
        loadInitialHomeFeed(generateNewSeed = false)
        refreshMetadataLight()
    }

    fun checkCatalogUpdates(forceDownload: Boolean = false) {
        viewModelScope.launch {
            controls.update { it.copy(isSyncingBuiltIn = true, builtInSyncError = null) }
            handleSyncOutcome(repository.checkCatalogUpdatesAndSync(forceDownload = forceDownload), forceRefresh = true)
            refreshMetadataLight()
        }
    }

    fun importFullDataset() {
        checkCatalogUpdates(forceDownload = true)
    }

    fun syncBuiltInHackerTube(forceRefresh: Boolean) {
        viewModelScope.launch {
            controls.update { it.copy(isSyncingBuiltIn = true, builtInSyncError = null) }
            val outcome = repository.syncBuiltInHackerTube(forceRefresh = forceRefresh)
            handleSyncOutcome(outcome, forceRefresh)
        }
    }

    private fun handleSyncOutcome(outcome: BuiltInSyncOutcome, forceRefresh: Boolean) {
        when (outcome) {
            BuiltInSyncOutcome.UpToDate -> {
                controls.update {
                    it.copy(isSyncingBuiltIn = false, builtInNeedsConfig = false, builtInHasAttemptedSync = true)
                }
            }
            BuiltInSyncOutcome.NotModified -> {
                controls.update {
                    it.copy(
                        isSyncingBuiltIn = false,
                        builtInNeedsConfig = false,
                        builtInHasAttemptedSync = true,
                        statusMessage = if (forceRefresh) "Catalogue is already up to date" else it.statusMessage,
                    )
                }
            }
            is BuiltInSyncOutcome.Synced -> {
                val msg = when {
                    outcome.newlyAddedVideos > 0 -> "Added ${outcome.newlyAddedVideos} new videos (${outcome.itemCount} total)"
                    forceRefresh -> "Synced ${outcome.itemCount} videos from HackerTube"
                    else -> null
                }
                controls.update {
                    it.copy(
                        isSyncingBuiltIn = false,
                        builtInNeedsConfig = false,
                        builtInHasAttemptedSync = true,
                        builtInSyncError = null,
                        statusMessage = msg ?: it.statusMessage,
                    )
                }
            }
            is BuiltInSyncOutcome.NoEndpointConfigured -> {
                controls.update {
                    it.copy(
                        isSyncingBuiltIn = false,
                        builtInNeedsConfig = true,
                        builtInSyncError = outcome.source.lastSyncError,
                        builtInHasAttemptedSync = true,
                    )
                }
            }
            is BuiltInSyncOutcome.Failed -> {
                controls.update {
                    it.copy(
                        isSyncingBuiltIn = false,
                        builtInNeedsConfig = false,
                        builtInSyncError = outcome.message,
                        builtInHasAttemptedSync = true,
                    )
                }
            }
        }
    }

    fun configureBuiltInHackerTubeUrl(url: String) {
        viewModelScope.launch {
            repository.updateBuiltInHackerTubeUrl(url).fold(
                onSuccess = {
                    controls.update { it.copy(builtInNeedsConfig = false, builtInSyncError = null) }
                    checkCatalogUpdates(forceDownload = true)
                },
                onFailure = { err ->
                    controls.update {
                        it.copy(errorMessage = err.localizedMessage ?: "Invalid dataset URL.")
                    }
                },
            )
        }
    }

    fun toggleFeedEnabled(feedId: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.setFeedEnabled(feedId, enabled)
            if (enabled && feedId == BuiltInSources.HACKERTUBE_SOURCE_ID) {
                syncBuiltInHackerTube(forceRefresh = false)
            }
        }
    }

    fun addFeedSource(name: String, feedUrl: String, sourceType: ContentSourceType, category: String) {
        viewModelScope.launch {
            controls.update { it.copy(errorMessage = null) }
            repository.addFeedSource(name, feedUrl, sourceType, category).fold(
                onSuccess = { feed -> syncFeed(feed) },
                onFailure = { err ->
                    controls.update { it.copy(errorMessage = err.localizedMessage ?: "Invalid feed URL.") }
                },
            )
        }
    }

    fun removeFeedSource(feedId: String) {
        viewModelScope.launch {
            repository.removeFeedSource(feedId)
            controls.update { it.copy(statusMessage = "Removed feed source") }
        }
    }

    fun syncFeed(feed: FeedSource) {
        if (feed.id == BuiltInSources.HACKERTUBE_SOURCE_ID) {
            syncBuiltInHackerTube(forceRefresh = true)
            return
        }
        viewModelScope.launch {
            controls.update { it.copy(isSyncingFeedId = feed.id, errorMessage = null) }
            repository.syncFeed(feed).fold(
                onSuccess = { items ->
                    controls.update {
                        it.copy(
                            isSyncingFeedId = null,
                            statusMessage = "Synced ${items.size} items from ${feed.name}",
                        )
                    }
                },
                onFailure = { err ->
                    controls.update {
                        it.copy(
                            isSyncingFeedId = null,
                            errorMessage = "${feed.name}: ${err.localizedMessage ?: "Sync failed."}",
                        )
                    }
                },
            )
        }
    }

    fun toggleFavorite(item: ContentItem) {
        viewModelScope.launch {
            val next = !item.isFavorite
            repository.saveItem(item)
            repository.setFavorite(item.id, next)
            controls.update {
                it.copy(
                    statusMessage = if (next) "Liked — For You will surface similar videos" else "Removed from Liked",
                )
            }
        }
    }

    fun dismissRecommendation(item: ContentItem) {
        viewModelScope.launch {
            repository.saveItem(item)
            repository.setDismissed(item.id, true)
            controls.update { it.copy(statusMessage = "Hidden from recommendations") }
        }
    }

    fun resetPersonalization() {
        viewModelScope.launch {
            repository.resetPersonalization()
            controls.update { it.copy(statusMessage = "Recommendation preferences reset") }
        }
    }

    fun toggleWatchLater(item: ContentItem) {
        viewModelScope.launch {
            repository.saveItem(item)
            repository.setWatchLater(item.id, !item.inWatchLater)
            if (!item.inWatchLater) {
                controls.update {
                    it.copy(
                        statusMessage = "Added to Watch Later",
                        activeSession = it.activeSession?.copy(savedIds = it.activeSession.savedIds + item.id),
                    )
                }
            }
        }
    }

    fun toggleCompleted(item: ContentItem) {
        viewModelScope.launch {
            val next = !item.isCompleted
            repository.saveItem(item)
            repository.setCompleted(item.id, next)
            if (next) {
                controls.update {
                    it.copy(
                        activeSession = it.activeSession?.copy(
                            completedIds = it.activeSession.completedIds + item.id,
                        ),
                    )
                }
            }
        }
    }

    fun dismissInbox(item: ContentItem) {
        viewModelScope.launch { repository.dismissFromInbox(item.id) }
    }

    fun updateNote(item: ContentItem, note: String) {
        viewModelScope.launch {
            repository.saveItem(item)
            repository.updateNote(item.id, note)
            controls.update { it.copy(statusMessage = "Note updated") }
        }
    }

    fun recordExternalOpen(item: ContentItem) {
        viewModelScope.launch {
            repository.saveItem(item)
            repository.recordPlayStart(item.id)
        }
    }

    fun deleteItem(item: ContentItem) {
        viewModelScope.launch { repository.deleteItem(item.id) }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            controls.update { it.copy(statusMessage = "Playback history cleared") }
        }
    }

    fun createPlaylist(name: String) {
        viewModelScope.launch {
            repository.createPlaylist(name)
            controls.update { it.copy(statusMessage = "Playlist created") }
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch { repository.deletePlaylist(playlistId) }
    }

    fun addItemToPlaylist(playlistId: String, item: ContentItem) {
        viewModelScope.launch {
            repository.saveItem(item)
            repository.addItemToPlaylist(playlistId, item.id)
            controls.update { it.copy(statusMessage = "Added to playlist") }
        }
    }

    fun removeItemFromPlaylist(playlistId: String, contentId: String) {
        viewModelScope.launch { repository.removeItemFromPlaylist(playlistId, contentId) }
    }

    fun enqueueDownload(item: ContentItem) {
        viewModelScope.launch {
            repository.saveItem(item)
            repository.enqueueDownload(item).fold(
                onSuccess = { controls.update { it.copy(statusMessage = "Queued download: ${item.title}") } },
                onFailure = { err ->
                    controls.update { it.copy(errorMessage = err.localizedMessage ?: "Download unsupported.") }
                },
            )
            refreshStorage()
        }
    }

    fun pauseDownload(contentId: String) {
        viewModelScope.launch { repository.pauseDownload(contentId) }
    }

    fun resumeDownload(task: DownloadTask) {
        viewModelScope.launch {
            val item = repository.getItemById(task.contentId)
            if (item != null) repository.enqueueDownload(item)
        }
    }

    fun deleteDownload(contentId: String) {
        viewModelScope.launch {
            repository.deleteDownload(contentId)
            refreshStorage()
        }
    }

    fun startSession(goal: SessionGoal, topic: String, durationMinutes: Int) {
        val candidates = uiState.value.allItems.filter { item ->
            val matchesGoal = when (goal) {
                SessionGoal.WATCH_SAVED -> item.inWatchLater || item.isFavorite
                SessionGoal.READ_SAVED -> item.isInboxItem
                else -> true
            }
            val matchesTopic = topic == CurioCategories.FOR_YOU ||
                HackerTubeRecommendationEngine.matchesTopic(item, topic)
            matchesGoal && matchesTopic && !item.isCompleted
        }.take(10)

        if (candidates.isEmpty()) {
            controls.update {
                it.copy(errorMessage = "No matching items available for this session yet.")
            }
            return
        }

        val session = ActiveSession(
            goal = goal,
            topic = topic,
            targetDurationMinutes = durationMinutes,
            queueIds = candidates.map { it.id },
            startedAtEpochMs = System.currentTimeMillis(),
        )
        controls.update { it.copy(activeSession = session, lastSessionSummary = null) }
        startSessionTicker()
    }

    fun togglePauseSession() {
        controls.update {
            val session = it.activeSession ?: return@update it
            it.copy(activeSession = session.copy(isPaused = !session.isPaused))
        }
    }

    fun endSession() {
        sessionTickerJob?.cancel()
        controls.update {
            val s = it.activeSession ?: return@update it
            val remaining = (s.queueIds.size - s.completedIds.size).coerceAtLeast(0)
            it.copy(
                activeSession = null,
                lastSessionSummary = SessionSummary(
                    goal = s.goal,
                    topic = s.topic,
                    elapsedSeconds = s.elapsedSeconds,
                    completedCount = s.completedIds.size,
                    savedCount = s.savedIds.size,
                    remainingCount = remaining,
                ),
            )
        }
    }

    fun dismissSessionSummary() {
        controls.update { it.copy(lastSessionSummary = null) }
    }

    private fun startSessionTicker() {
        sessionTickerJob?.cancel()
        sessionTickerJob = viewModelScope.launch {
            while (isActive) {
                delay(1_000L)
                val current = controls.value.activeSession ?: break
                if (!current.isPaused) {
                    val nextElapsed = current.elapsedSeconds + 1
                    if (nextElapsed >= current.targetDurationMinutes * 60) {
                        endSession()
                        break
                    } else {
                        controls.update { it.copy(activeSession = current.copy(elapsedSeconds = nextElapsed)) }
                    }
                }
            }
        }
    }

    fun setThemePreference(pref: ThemePreference) { viewModelScope.launch { repository.setThemePreference(pref) } }
    fun setDefaultSpeed(speed: Float) { viewModelScope.launch { repository.setDefaultSpeed(speed) } }
    fun setAutoplayNext(enabled: Boolean) { viewModelScope.launch { repository.setAutoplayNext(enabled) } }
    fun setHideShortForm(enabled: Boolean) { viewModelScope.launch { repository.setHideShortForm(enabled) } }
    fun setGesturesEnabled(enabled: Boolean) { viewModelScope.launch { repository.setGesturesEnabled(enabled) } }
    fun setDefaultSessionMinutes(minutes: Int) { viewModelScope.launch { repository.setDefaultSessionMinutes(minutes) } }
    fun setPreferVideoFrames(enabled: Boolean) { viewModelScope.launch { repository.setPreferVideoFrames(enabled) } }

    suspend fun resolveStreamForItem(item: ContentItem, forceRefresh: Boolean = false): StreamResolution =
        repository.resolvePlayableStream(item, forceRefresh = forceRefresh)

    fun completeYouTubeWebViewLogin(cookieHeader: String): Result<Unit> {
        return youTubeAccountManager.completeWebViewSignIn(cookieHeader).map {
            controls.update { ctrl -> ctrl.copy(statusMessage = "Signed in to YouTube") }
        }
    }

    fun saveYouTubeCookieOverride(rawCookies: String): Result<Unit> {
        return youTubeAccountManager.saveManualCookieOverride(rawCookies).map {
            controls.update { ctrl -> ctrl.copy(statusMessage = "Saved YouTube session cookies") }
        }
    }

    fun signOutYouTubeAccount() {
        youTubeAccountManager.signOut(clearWebViewCookies = true)
        controls.update { it.copy(statusMessage = "Signed out and cleared YouTube cookies") }
    }

    fun clearStatusMessage() = controls.update { it.copy(statusMessage = null) }
    fun clearErrorMessage() = controls.update { it.copy(errorMessage = null) }

    companion object {
        const val PAGE_SIZE = 36
    }
}
