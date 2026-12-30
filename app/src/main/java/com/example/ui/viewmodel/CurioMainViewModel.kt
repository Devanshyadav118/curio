package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import com.example.data.download.MediaDownloadWorker
import com.example.data.remote.MediaProbeResult
import com.example.data.repository.CurioRepository
import com.example.model.ActiveSession
import com.example.model.ContentItem
import com.example.model.ContentSourceType
import com.example.model.CurioCategories
import com.example.model.CurioPreferences
import com.example.model.DownloadTask
import com.example.model.FeedSource
import com.example.model.Playlist
import com.example.model.ResourceState
import com.example.model.SessionGoal
import com.example.model.SessionSummary
import com.example.model.StreamResolution
import com.example.model.ThemePreference
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class CurioMainUiState(
    val isLoading: Boolean = true,
    val allItems: List<ContentItem> = emptyList(),
    val feedSources: List<FeedSource> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val playlistItemMap: Map<String, Set<String>> = emptyMap(),
    val downloads: List<DownloadTask> = emptyList(),
    val preferences: CurioPreferences = CurioPreferences(),
    val availableStorageBytes: Long? = null,
    val selectedCategory: String = CurioCategories.FOR_YOU,
    val homeSearchQuery: String = "",
    val homePageLimit: Int = 12,
    val discoverSourceFilter: ContentSourceType? = null,
    val discoverSearchQuery: String = "",
    val probeUrlInput: String = "",
    val probeState: ResourceState<MediaProbeResult> = ResourceState.Idle,
    val isSyncingFeedId: String? = null,
    val isAddingStream: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val activeSession: ActiveSession? = null,
    val lastSessionSummary: SessionSummary? = null,
) {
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
    val homePageLimit: Int = 12,
    val discoverSourceFilter: ContentSourceType? = null,
    val discoverSearchQuery: String = "",
    val probeUrlInput: String = "",
    val probeState: ResourceState<MediaProbeResult> = ResourceState.Idle,
    val isSyncingFeedId: String? = null,
    val isAddingStream: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val activeSession: ActiveSession? = null,
    val lastSessionSummary: SessionSummary? = null,
    val freeStorageBytes: Long? = null,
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

    private val coreDataFlow = combine(
        repository.allItems,
        repository.feedSources,
        repository.playlists,
        repository.playlistItemMap,
        repository.downloads,
    ) { items, feeds, playlists, playlistMap, downloads ->
        CoreBundle(items, feeds, playlists, playlistMap, downloads)
    }

    val uiState: StateFlow<CurioMainUiState> = combine(
        coreDataFlow,
        repository.preferences,
        controls,
    ) { bundle, prefs, ctrl ->
        val filteredShortForm = if (prefs.hideShortForm) {
            bundle.items.filter { it.durationMs == null || it.durationMs >= 60_000L }
        } else {
            bundle.items
        }
        CurioMainUiState(
            isLoading = false,
            allItems = filteredShortForm,
            feedSources = bundle.feeds,
            playlists = bundle.playlists,
            playlistItemMap = bundle.playlistMap,
            downloads = bundle.downloads,
            preferences = prefs,
            availableStorageBytes = ctrl.freeStorageBytes,
            selectedCategory = ctrl.selectedCategory,
            homeSearchQuery = ctrl.homeSearchQuery,
            homePageLimit = ctrl.homePageLimit,
            discoverSourceFilter = ctrl.discoverSourceFilter,
            discoverSearchQuery = ctrl.discoverSearchQuery,
            probeUrlInput = ctrl.probeUrlInput,
            probeState = ctrl.probeState,
            isSyncingFeedId = ctrl.isSyncingFeedId,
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

    private data class CoreBundle(
        val items: List<ContentItem>,
        val feeds: List<FeedSource>,
        val playlists: List<Playlist>,
        val playlistMap: Map<String, Set<String>>,
        val downloads: List<DownloadTask>,
    )

    fun refreshStorage() {
        controls.update { it.copy(freeStorageBytes = MediaDownloadWorker.availableStorageBytes(appContext)) }
    }

    fun selectCategory(category: String) {
        controls.update { it.copy(selectedCategory = category, homePageLimit = 12) }
    }

    fun onHomeSearchChange(query: String) {
        controls.update { it.copy(homeSearchQuery = query, homePageLimit = 12) }
    }

    fun loadMoreHomeItems() {
        controls.update { it.copy(homePageLimit = it.homePageLimit + 12) }
    }

    fun selectDiscoverSource(sourceType: ContentSourceType?) {
        controls.update { it.copy(discoverSourceFilter = sourceType) }
    }

    fun onDiscoverSearchChange(query: String) {
        controls.update { it.copy(discoverSearchQuery = query) }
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

    // Intentional Session System
    fun startSession(goal: SessionGoal, topic: String, durationMinutes: Int) {
        val candidates = uiState.value.allItems.filter { item ->
            val matchesGoal = when (goal) {
                SessionGoal.WATCH_SAVED -> item.inWatchLater || item.isFavorite
                SessionGoal.READ_SAVED -> item.isInboxItem
                else -> true
            }
            val matchesTopic = topic == CurioCategories.FOR_YOU || item.category.equals(topic, ignoreCase = true)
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

    // Settings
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
