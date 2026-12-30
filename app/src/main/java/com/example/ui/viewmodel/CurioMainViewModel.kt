package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.download.MediaDownloadWorker
import com.example.data.recommendation.HackerTubeRecommendationEngine
import com.example.data.remote.BuiltInSources
import com.example.data.remote.MediaProbeResult
import com.example.data.repository.BuiltInSyncOutcome
import com.example.data.repository.CurioRepository
import com.example.model.ActiveSession
import com.example.model.ContentItem
import com.example.model.ContentSourceType
import com.example.model.CurioCategories
import com.example.model.CurioPreferences
import com.example.model.DatasetImportState
import com.example.model.DownloadTask
import com.example.model.FeedSource
import com.example.model.HackerTubeFilterState
import com.example.model.HackerTubeMention
import com.example.model.HackerTubePlaylistDetail
import com.example.model.HackerTubePlaylistSummary
import com.example.model.HackerTubeStats
import com.example.model.HackerTubeTopic
import com.example.model.Playlist
import com.example.model.RecommendationSignalsSummary
import com.example.model.ResourceState
import com.example.model.SessionGoal
import com.example.model.SessionSummary
import com.example.model.StreamResolution
import com.example.model.ThemePreference
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CurioMainUiState(
    val isLoading: Boolean = true,
    val allItems: List<ContentItem> = emptyList(),
    val homeRankedItems: List<ContentItem> = emptyList(),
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
    val homeLiveFilteredItems: List<ContentItem>? = null,
    val isLoadingHomeFilter: Boolean = false,
    val homePageLimit: Int = 24,
    val discoverSourceFilter: ContentSourceType? = null,
    val discoverSearchQuery: String = "",
    val discoverFilters: HackerTubeFilterState = HackerTubeFilterState(),
    val discoverSearchResults: List<ContentItem> = emptyList(),
    val discoverSearchWeak: Boolean = false,
    val isSearchingCatalog: Boolean = false,
    val selectedDiscoverArea: String? = null,
    val selectedDiscoverTopic: HackerTubeTopic? = null,
    val selectedTopicItems: List<ContentItem> = emptyList(),
    val isLoadingTopicItems: Boolean = false,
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
) {
    val builtInHackerTubeSource: FeedSource?
        get() = feedSources.firstOrNull { it.id == BuiltInSources.HACKERTUBE_SOURCE_ID || it.isBuiltIn }
    val customFeedSources: List<FeedSource>
        get() = feedSources.filterNot { it.id == BuiltInSources.HACKERTUBE_SOURCE_ID || it.isBuiltIn }
    val availableAreas: List<String>
        get() = topics.map { it.areaName }.filter { it.isNotBlank() }.distinct().sorted()
    val availableCategories: List<String>
        get() {
            // Surface real high-count HackerTube categories first (not area names mixed in silently)
            val fromTaxonomy = topics
                .sortedWith(compareByDescending<HackerTubeTopic> { it.videoCount }.thenBy { it.name })
                .take(18)
                .map { it.name }
            val fromItems = allItems
                .asSequence()
                .flatMap { it.topicList.ifEmpty { listOf(it.category) }.asSequence() }
                .map { it.trim() }
                .filter {
                    it.isNotEmpty() &&
                        !it.equals(CurioCategories.FOR_YOU, true) &&
                        !it.equals(CurioCategories.RECENT, true) &&
                        !it.equals(CurioCategories.LONGS, true)
                }
                .distinctBy { it.lowercase() }
                .take(18)
                .toList()
            val dynamicTopics = (fromTaxonomy + fromItems).distinctBy { it.lowercase() }.take(20)
            return CurioCategories.COLLECTION_CHIPS + dynamicTopics
        }
    val likedItems: List<ContentItem>
        get() = allItems.filter { it.isFavorite && !it.isDismissed }
    val inboxItems: List<ContentItem> get() = allItems.filter { it.isInboxItem }
    val watchLaterItems: List<ContentItem> get() = allItems.filter { it.inWatchLater }
    val continueWatchingItems: List<ContentItem>
        get() = allItems.filter { it.lastPositionMs > 0L && !it.isCompleted }
            .sortedByDescending { it.lastPlayedAtEpochMs ?: 0L }
    val historyItems: List<ContentItem>
        get() = allItems.filter { it.lastPlayedAtEpochMs != null }
            .sortedByDescending { it.lastPlayedAtEpochMs }
    val completedDownloadsMap: Map<String, String>
        get() = downloads.filter { it.localFilePath != null && it.status.storageKey == "completed" }
            .associate { it.contentId to it.localFilePath!! }
}

private data class TransientControls(
    val selectedCategory: String = CurioCategories.FOR_YOU,
    val homeSearchQuery: String = "",
    val homeFilters: HackerTubeFilterState = HackerTubeFilterState(),
    val homeLiveFilteredItems: List<ContentItem>? = null,
    val isLoadingHomeFilter: Boolean = false,
    val homePageLimit: Int = 24,
    val discoverSourceFilter: ContentSourceType? = null,
    val discoverSearchQuery: String = "",
    val discoverFilters: HackerTubeFilterState = HackerTubeFilterState(),
    val discoverSearchResults: List<ContentItem> = emptyList(),
    val discoverSearchWeak: Boolean = false,
    val isSearchingCatalog: Boolean = false,
    val selectedDiscoverArea: String? = null,
    val selectedDiscoverTopic: HackerTubeTopic? = null,
    val selectedTopicItems: List<ContentItem> = emptyList(),
    val isLoadingTopicItems: Boolean = false,
    val siteStats: HackerTubeStats? = null,
    val curatedPlaylists: List<HackerTubePlaylistSummary> = emptyList(),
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

private data class CoreBundle(
    val items: List<ContentItem>,
    val feeds: List<FeedSource>,
    val playlists: List<Playlist>,
    val playlistMap: Map<String, Set<String>>,
    val downloads: List<DownloadTask>,
)

private data class CatalogBundle(
    val topics: List<HackerTubeTopic>,
    val importState: DatasetImportState?,
    val relatedAdj: Map<String, Set<String>>,
    val prefs: CurioPreferences,
)

@HiltViewModel
class CurioMainViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val repository: CurioRepository,
) : ViewModel() {

    private val controls = MutableStateFlow(
        TransientControls(freeStorageBytes = MediaDownloadWorker.availableStorageBytes(appContext)),
    )
    private var sessionTickerJob: Job? = null
    private var searchJob: Job? = null
    private var homeSearchJob: Job? = null
    private var homeFilterJob: Job? = null
    private var autoImportAttempted = false

    init {
        syncBuiltInHackerTube(forceRefresh = false)
        loadHackerTubeExtras()
    }

    private val coreDataFlow = combine(
        repository.allItems,
        repository.feedSources,
        repository.playlists,
        repository.playlistItemMap,
        repository.downloads,
    ) { items, feeds, playlists, playlistMap, downloads ->
        CoreBundle(items, feeds, playlists, playlistMap, downloads)
    }

    private val catalogFlow = combine(
        repository.topics,
        repository.hackerTubeImportState,
        repository.relatedAdjacency,
        repository.preferences,
    ) { topics, importState, relatedAdj, prefs ->
        CatalogBundle(topics, importState, relatedAdj, prefs)
    }

    val uiState: StateFlow<CurioMainUiState> = combine(
        coreDataFlow,
        catalogFlow,
        controls,
    ) { bundle, catalog, ctrl ->
        val filteredShortForm = if (catalog.prefs.hideShortForm) {
            bundle.items.filter { it.durationMs == null || it.durationMs >= 60_000L }
        } else {
            bundle.items
        }
        val query = ctrl.homeSearchQuery.trim().lowercase()
        val liveOverride = ctrl.homeLiveFilteredItems
        val baseRanked = if (liveOverride != null && (ctrl.homeFilters.hasActiveFilters || query.isNotEmpty())) {
            liveOverride.filter { !it.isDismissed }
        } else {
            val ranked = when (ctrl.selectedCategory) {
                CurioCategories.RECENT -> HackerTubeRecommendationEngine.rankRecentlyRecommended(filteredShortForm)
                CurioCategories.LONGS -> HackerTubeRecommendationEngine.filterLongs(filteredShortForm)
                CurioCategories.FOR_YOU -> HackerTubeRecommendationEngine.rankForYou(
                    items = filteredShortForm,
                    relatedAdjacency = catalog.relatedAdj,
                )
                else -> HackerTubeRecommendationEngine.rankForYou(
                    items = filteredShortForm,
                    relatedAdjacency = catalog.relatedAdj,
                    topicFilter = ctrl.selectedCategory,
                )
            }
            HackerTubeRecommendationEngine.applyFiltersAndSort(ranked, ctrl.homeFilters)
        }
        val homeRanked = if (query.isEmpty() || liveOverride != null) {
            baseRanked
        } else {
            baseRanked.filter { item ->
                item.title.lowercase().contains(query) ||
                    item.creator.lowercase().contains(query) ||
                    item.sourceName.lowercase().contains(query) ||
                    item.category.lowercase().contains(query) ||
                    item.areaName?.lowercase()?.contains(query) == true ||
                    item.topicsCsv?.lowercase()?.contains(query) == true ||
                    item.description?.lowercase()?.contains(query) == true ||
                    item.whyHnLikesIt?.lowercase()?.contains(query) == true
            }
        }
        CurioMainUiState(
            isLoading = false,
            allItems = filteredShortForm,
            homeRankedItems = homeRanked,
            feedSources = bundle.feeds,
            playlists = bundle.playlists,
            playlistItemMap = bundle.playlistMap,
            downloads = bundle.downloads,
            preferences = catalog.prefs,
            topics = catalog.topics,
            importState = catalog.importState,
            recommendationSignals = HackerTubeRecommendationEngine.summarizeSignals(bundle.items),
            siteStats = ctrl.siteStats,
            curatedPlaylists = ctrl.curatedPlaylists,
            selectedPlaylistDetail = ctrl.selectedPlaylistDetail,
            isLoadingPlaylistDetail = ctrl.isLoadingPlaylistDetail,
            playlistDetailError = ctrl.playlistDetailError,
            availableStorageBytes = ctrl.freeStorageBytes,
            selectedCategory = ctrl.selectedCategory,
            homeSearchQuery = ctrl.homeSearchQuery,
            homeFilters = ctrl.homeFilters,
            homeLiveFilteredItems = ctrl.homeLiveFilteredItems,
            isLoadingHomeFilter = ctrl.isLoadingHomeFilter,
            homePageLimit = ctrl.homePageLimit,
            discoverSourceFilter = ctrl.discoverSourceFilter,
            discoverSearchQuery = ctrl.discoverSearchQuery,
            discoverFilters = ctrl.discoverFilters,
            discoverSearchResults = ctrl.discoverSearchResults,
            discoverSearchWeak = ctrl.discoverSearchWeak,
            isSearchingCatalog = ctrl.isSearchingCatalog,
            selectedDiscoverArea = ctrl.selectedDiscoverArea,
            selectedDiscoverTopic = ctrl.selectedDiscoverTopic,
            selectedTopicItems = ctrl.selectedTopicItems,
            isLoadingTopicItems = ctrl.isLoadingTopicItems,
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
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CurioMainUiState(isLoading = true),
    )

    private fun loadHackerTubeExtras() {
        viewModelScope.launch {
            repository.fetchSiteStats().onSuccess { stats ->
                controls.update { it.copy(siteStats = stats) }
            }
        }
        viewModelScope.launch {
            repository.fetchCuratedPlaylists().onSuccess { list ->
                controls.update { it.copy(curatedPlaylists = list) }
            }
        }
    }

    fun openCuratedPlaylist(slug: String) {
        viewModelScope.launch {
            controls.update {
                it.copy(
                    selectedPlaylistDetail = null,
                    isLoadingPlaylistDetail = true,
                    playlistDetailError = null,
                )
            }
            repository.fetchPlaylistDetail(slug).fold(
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
        controls.update {
            it.copy(selectedPlaylistDetail = null, isLoadingPlaylistDetail = false, playlistDetailError = null)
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

    fun selectCategory(category: String) {
        controls.update {
            it.copy(
                selectedCategory = category,
                homePageLimit = 24,
                homeLiveFilteredItems = null,
            )
        }
        if (category != CurioCategories.FOR_YOU &&
            category != CurioCategories.RECENT &&
            category != CurioCategories.LONGS
        ) {
            fetchLiveForHomeCategory(category, controls.value.homeFilters)
        } else if (controls.value.homeFilters.hasActiveFilters) {
            fetchLiveForHomeCategory(category, controls.value.homeFilters)
        }
    }

    /**
     * Handles taps on topic/category/area/tag chips inside video details, matching `hackertube.org`:
     * known categories/areas filter directly; freeform tags run search (local + live `/api/search`).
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
            matchedTopic != null -> {
                controls.update {
                    it.copy(
                        homeSearchQuery = "",
                        selectedCategory = matchedTopic.name,
                        homeLiveFilteredItems = null,
                        homePageLimit = 24,
                    )
                }
                fetchLiveForHomeCategory(matchedTopic.name, controls.value.homeFilters)
            }
            matchedArea != null -> {
                controls.update {
                    it.copy(
                        homeSearchQuery = "",
                        selectedCategory = matchedArea.areaName,
                        homeLiveFilteredItems = null,
                        homePageLimit = 24,
                    )
                }
                fetchLiveForHomeCategory(matchedArea.areaName, controls.value.homeFilters)
            }
            else -> {
                controls.update {
                    it.copy(
                        selectedCategory = CurioCategories.FOR_YOU,
                        homeSearchQuery = trimmed,
                        homeLiveFilteredItems = null,
                        homePageLimit = 24,
                    )
                }
                onHomeSearchChange(trimmed)
            }
        }
    }

    fun updateHomeFilters(filters: HackerTubeFilterState) {
        controls.update { it.copy(homeFilters = filters, homePageLimit = 24, homeLiveFilteredItems = null) }
        val query = controls.value.homeSearchQuery.trim()
        when {
            query.length >= 2 -> runHomeLiveSearch(query, filters)
            filters.hasActiveFilters -> fetchLiveForHomeCategory(controls.value.selectedCategory, filters)
            else -> homeFilterJob?.cancel()
        }
    }

    private fun fetchLiveForHomeCategory(category: String, filters: HackerTubeFilterState) {
        homeFilterJob?.cancel()
        homeFilterJob = viewModelScope.launch {
            val topics = uiState.value.topics
            val matchedTopic = topics.firstOrNull {
                it.name.equals(category, ignoreCase = true) || it.id.equals(category, ignoreCase = true)
            }
            val matchedArea = topics.firstOrNull {
                it.areaName.equals(category, ignoreCase = true) || it.areaId.equals(category, ignoreCase = true)
            }
            val effectiveFilters = when (category) {
                CurioCategories.RECENT -> if (filters.sort.isBlank()) filters.copy(sort = "recent") else filters
                CurioCategories.LONGS -> if (filters.duration.isBlank()) filters.copy(duration = "xlong") else filters
                else -> filters
            }
            val needsLiveFetch = filters.hasActiveFilters ||
                (matchedTopic != null || matchedArea != null) && uiState.value.allItems.size < 1000
            if (!needsLiveFetch) return@launch

            controls.update { it.copy(isLoadingHomeFilter = true) }
            repository.fetchLiveList(
                catId = matchedTopic?.id,
                areaId = if (matchedTopic == null) matchedArea?.areaId else null,
                filters = effectiveFilters,
                limit = 48,
                offset = 0,
            ).onSuccess { items ->
                if (filters.hasActiveFilters) {
                    controls.update { it.copy(homeLiveFilteredItems = items, isLoadingHomeFilter = false) }
                } else {
                    controls.update { it.copy(isLoadingHomeFilter = false) }
                }
            }.onFailure {
                controls.update { it.copy(isLoadingHomeFilter = false) }
            }
        }
    }

    fun onHomeSearchChange(query: String) {
        controls.update {
            it.copy(
                homeSearchQuery = query,
                homePageLimit = 24,
                homeLiveFilteredItems = null,
            )
        }
        homeSearchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            controls.update { it.copy(isLoadingHomeFilter = false) }
            return
        }
        homeSearchJob = viewModelScope.launch {
            delay(250L)
            runHomeLiveSearch(trimmed, controls.value.homeFilters)
        }
    }

    private fun runHomeLiveSearch(query: String, filters: HackerTubeFilterState) {
        viewModelScope.launch {
            controls.update { it.copy(isLoadingHomeFilter = true) }
            val (results, _) = repository.searchCatalog(query, filters)
            if (controls.value.homeSearchQuery.trim().equals(query, ignoreCase = true)) {
                controls.update {
                    it.copy(
                        homeLiveFilteredItems = if (results.isNotEmpty() || filters.hasActiveFilters) results else null,
                        isLoadingHomeFilter = false,
                    )
                }
            }
        }
    }

    fun loadMoreHomeItems() {
        controls.update { it.copy(homePageLimit = it.homePageLimit + 24) }
    }

    fun selectDiscoverSource(sourceType: ContentSourceType?) {
        controls.update { it.copy(discoverSourceFilter = sourceType) }
    }

    fun selectDiscoverArea(area: String?) {
        controls.update {
            it.copy(
                selectedDiscoverArea = area,
                selectedDiscoverTopic = null,
                selectedTopicItems = emptyList(),
                isLoadingTopicItems = area != null,
            )
        }
        if (area != null) {
            viewModelScope.launch {
                val local = repository.getVideosForArea(area)
                val areaId = uiState.value.topics.firstOrNull { it.areaName == area }?.areaId
                val resolved = if (local.size >= 15 || areaId == null) {
                    local
                } else {
                    repository.fetchLiveList(
                        areaId = areaId,
                        filters = controls.value.discoverFilters,
                        limit = 40,
                    ).getOrNull().orEmpty().ifEmpty { local }
                }
                if (controls.value.selectedDiscoverArea == area && controls.value.selectedDiscoverTopic == null) {
                    controls.update {
                        it.copy(selectedTopicItems = resolved, isLoadingTopicItems = false)
                    }
                }
            }
        }
    }

    fun selectDiscoverTopic(topic: HackerTubeTopic?) {
        if (topic == null) {
            controls.update {
                it.copy(selectedDiscoverTopic = null, selectedTopicItems = emptyList(), isLoadingTopicItems = false)
            }
            return
        }
        controls.update { it.copy(selectedDiscoverTopic = topic, isLoadingTopicItems = true) }
        viewModelScope.launch {
            val local = repository.getVideosForTopic(topic.id).ifEmpty {
                uiState.value.allItems.filter { item ->
                    HackerTubeRecommendationEngine.matchesTopic(item, topic.name)
                }
            }
            val resolved = if (local.size >= 12) {
                HackerTubeRecommendationEngine.applyFiltersAndSort(local, controls.value.discoverFilters)
            } else {
                repository.fetchLiveList(
                    catId = topic.id,
                    filters = controls.value.discoverFilters,
                    limit = 40,
                ).getOrNull().orEmpty().ifEmpty { local }
            }
            controls.update {
                it.copy(
                    selectedDiscoverTopic = topic,
                    selectedTopicItems = resolved,
                    isLoadingTopicItems = false,
                )
            }
        }
    }

    fun updateDiscoverFilters(filters: HackerTubeFilterState) {
        controls.update { it.copy(discoverFilters = filters) }
        val query = controls.value.discoverSearchQuery.trim()
        val topic = controls.value.selectedDiscoverTopic
        val area = controls.value.selectedDiscoverArea
        when {
            query.length >= 2 -> {
                searchJob?.cancel()
                searchJob = viewModelScope.launch { runDiscoverSearch(query, filters) }
            }
            topic != null -> selectDiscoverTopic(topic)
            area != null -> selectDiscoverArea(area)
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
        loadHackerTubeExtras()
    }

    fun importFullDataset() {
        viewModelScope.launch {
            controls.update { it.copy(isSyncingBuiltIn = true, builtInSyncError = null) }
            handleSyncOutcome(repository.importOfficialDataset(forceRefresh = true), forceRefresh = true)
        }
    }

    fun syncBuiltInHackerTube(forceRefresh: Boolean) {
        viewModelScope.launch {
            controls.update {
                it.copy(isSyncingBuiltIn = true, builtInSyncError = null)
            }
            val outcome = repository.syncBuiltInHackerTube(forceRefresh = forceRefresh)
            handleSyncOutcome(outcome, forceRefresh)
            // Automatically upgrade a partial live-API sample (~100 videos) to the complete 6,454-video dataset once
            if (!autoImportAttempted &&
                outcome is BuiltInSyncOutcome.Synced &&
                outcome.backend == DatasetImportState.BACKEND_LIVE_API &&
                outcome.itemCount < 1000
            ) {
                autoImportAttempted = true
                handleSyncOutcome(repository.importOfficialDataset(forceRefresh = false), forceRefresh = false)
            }
        }
    }

    private fun handleSyncOutcome(outcome: BuiltInSyncOutcome, forceRefresh: Boolean) {
        when (outcome) {
            BuiltInSyncOutcome.UpToDate -> {
                controls.update {
                    it.copy(
                        isSyncingBuiltIn = false,
                        builtInNeedsConfig = false,
                        builtInHasAttemptedSync = true,
                    )
                }
            }
            BuiltInSyncOutcome.NotModified -> {
                controls.update {
                    it.copy(
                        isSyncingBuiltIn = false,
                        builtInNeedsConfig = false,
                        builtInHasAttemptedSync = true,
                        statusMessage = if (forceRefresh) "HackerTube is already up to date" else it.statusMessage,
                    )
                }
            }
            is BuiltInSyncOutcome.Synced -> {
                val sourceLabel = if (outcome.backend == DatasetImportState.BACKEND_LIVE_API) {
                    "HackerTube live API"
                } else {
                    "official HackerTube dataset"
                }
                controls.update {
                    it.copy(
                        isSyncingBuiltIn = false,
                        builtInNeedsConfig = false,
                        builtInHasAttemptedSync = true,
                        builtInSyncError = null,
                        statusMessage = if (forceRefresh) {
                            "Synced ${outcome.itemCount} items from $sourceLabel"
                        } else {
                            it.statusMessage
                        },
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
                    importFullDataset()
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

    suspend fun resolveStreamForItem(item: ContentItem, forceRefresh: Boolean = false): StreamResolution =
        repository.resolvePlayableStream(item, forceRefresh = forceRefresh)

    fun clearStatusMessage() = controls.update { it.copy(statusMessage = null) }
    fun clearErrorMessage() = controls.update { it.copy(errorMessage = null) }
}
