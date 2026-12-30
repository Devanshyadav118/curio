package com.example.data.repository

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.data.download.AdaptiveDownloadScheduler
import com.example.data.download.DownloadRouting
import com.example.data.download.MediaDownloadWorker
import com.example.data.local.ContentDao
import com.example.data.local.DatasetImportStateEntity
import com.example.data.local.DownloadDao
import com.example.data.local.FeedSourceDao
import com.example.data.local.HackerTubeDao
import com.example.data.local.PlaylistDao
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistItemCrossRef
import com.example.data.local.PreferencesRepository
import com.example.data.local.VideoTopicCrossRef
import com.example.data.local.toDomain
import com.example.data.local.toEntity
import com.example.data.remote.BuiltInSources
import com.example.data.remote.ContentSource
import com.example.data.remote.DatasetFetchResult
import com.example.data.remote.HackerTubeApiClient
import com.example.data.remote.HackerTubeDatasetSource
import com.example.data.remote.HackerTubeEndpointConfig
import com.example.data.remote.HackerTubeZipImporter
import com.example.data.remote.MediaProbeResult
import com.example.data.remote.MediaProbeService
import com.example.data.remote.RssFeedSource
import com.example.data.remote.ShareLinkResolver
import com.example.data.remote.UnlinkedNewPipeExtractor
import com.example.data.remote.VideoStreamExtractor
import com.example.model.ContentItem
import com.example.model.ContentSourceType
import com.example.model.ContentType
import com.example.model.CurioPreferences
import com.example.model.DatasetImportState
import com.example.model.DownloadKind
import com.example.model.DownloadStatus
import com.example.model.DownloadTask
import com.example.model.FeedSource
import com.example.model.HackerTubeMention
import com.example.model.HackerTubeTopic
import com.example.model.Playlist
import com.example.model.StreamResolution
import com.example.model.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File
import java.util.UUID

class DefaultCurioRepository(
    private val context: Context,
    private val contentDao: ContentDao,
    private val feedSourceDao: FeedSourceDao,
    private val playlistDao: PlaylistDao,
    private val downloadDao: DownloadDao,
    private val preferencesRepository: PreferencesRepository,
    private val probeService: MediaProbeService,
    private val rssFeedSource: ContentSource,
    private val hackerTubeSource: ContentSource,
    private val shareLinkResolver: ShareLinkResolver,
    private val adaptiveDownloadScheduler: AdaptiveDownloadScheduler,
    private val hackerTubeEndpointConfig: HackerTubeEndpointConfig = HackerTubeEndpointConfig(),
    private val videoStreamExtractor: VideoStreamExtractor = UnlinkedNewPipeExtractor(),
    private val hackerTubeDao: HackerTubeDao? = null,
    private val hackerTubeApiClient: HackerTubeApiClient? = null,
    private val hackerTubeZipImporter: HackerTubeZipImporter? = null,
) : CurioRepository {

    private val workManager: WorkManager by lazy { WorkManager.getInstance(context) }

    override val allItems: Flow<List<ContentItem>> =
        contentDao.observeAll().map { list -> list.map { it.toDomain() } }

    override val feedSources: Flow<List<FeedSource>> =
        feedSourceDao.observeAllFeeds().map { list -> list.map { it.toDomain() } }

    override val playlists: Flow<List<Playlist>> =
        combine(
            playlistDao.observePlaylists(),
            playlistDao.observeAllCrossRefs(),
        ) { playlistEntities, refs ->
            val counts = refs.groupingBy { it.playlistId }.eachCount()
            playlistEntities.map { it.toDomain(counts[it.id] ?: 0) }
        }

    override val playlistItemMap: Flow<Map<String, Set<String>>> =
        playlistDao.observeAllCrossRefs().map { refs ->
            refs.groupBy({ it.playlistId }, { it.contentId }).mapValues { it.value.toSet() }
        }

    override val downloads: Flow<List<DownloadTask>> =
        downloadDao.observeAll().map { list -> list.map { it.toDomain() } }

    override val preferences: Flow<CurioPreferences> = preferencesRepository.preferences

    override val topics: Flow<List<HackerTubeTopic>> =
        hackerTubeDao?.observeAllTopics()?.map { list -> list.map { it.toDomain() } }
            ?: flowOf(emptyList())

    override val hackerTubeImportState: Flow<DatasetImportState?> =
        hackerTubeDao?.observeImportState(BuiltInSources.HACKERTUBE_SOURCE_ID)?.map { it?.toDomain() }
            ?: flowOf(null)

    override val relatedAdjacency: Flow<Map<String, Set<String>>> =
        allItems.map { _ ->
            val dao = hackerTubeDao ?: return@map emptyMap()
            dao.getAllRelatedEdges()
                .groupBy({ it.videoId }, { it.relatedVideoId })
                .mapValues { it.value.toSet() }
        }

    override fun observeMentionsForVideo(videoId: String): Flow<List<HackerTubeMention>> =
        hackerTubeDao?.observeMentionsForVideo(videoId)?.map { list -> list.map { it.toDomain() } }
            ?: emptyFlow()

    override fun observeRelatedForVideo(contentId: String, videoKey: String): Flow<List<ContentItem>> =
        hackerTubeDao?.observeRelatedItems(contentId, videoKey)?.map { list -> list.map { it.toDomain() } }
            ?: flowOf(emptyList())

    override suspend fun searchCatalog(
        query: String,
        filters: com.example.model.HackerTubeFilterState,
    ): Pair<List<ContentItem>, Boolean> {
        val clean = query.trim().lowercase()
        if (clean.isEmpty()) return emptyList<ContentItem>() to false

        // When filters are active or live API is available with sparse local results, prefer live /api/search
        val api = hackerTubeApiClient
        if (filters.hasActiveFilters && api != null) {
            val apiRes = api.search(query, filters).getOrNull()
            if (apiRes != null) {
                if (apiRes.items.isNotEmpty()) persistApiItemsSafely(apiRes.items, apiRes.categoryIdsByItemId)
                return apiRes.items to apiRes.weak
            }
        }

        val localMatches = hackerTubeDao?.searchCatalog(clean, limit = 150)?.map { it.toDomain() }
            ?: emptyList()
        if (localMatches.isNotEmpty() && !filters.hasActiveFilters) {
            return localMatches to false
        }

        val apiPage = api?.search(query, filters)?.getOrNull()
        val apiMatches = apiPage?.items.orEmpty()
        if (apiMatches.isNotEmpty()) {
            persistApiItemsSafely(apiMatches, apiPage?.categoryIdsByItemId.orEmpty())
            return apiMatches to (apiPage?.weak ?: false)
        }
        return com.example.data.recommendation.HackerTubeRecommendationEngine.applyFiltersAndSort(
            localMatches,
            filters,
        ) to false
    }

    override suspend fun getVideosForTopic(topicId: String): List<ContentItem> =
        hackerTubeDao?.getVideosForTopic(topicId, limit = 250)?.map { it.toDomain() } ?: emptyList()

    override suspend fun getVideosForArea(areaName: String): List<ContentItem> =
        hackerTubeDao?.getVideosForArea(areaName, limit = 300)?.map { it.toDomain() } ?: emptyList()

    override suspend fun fetchLiveList(
        catId: String?,
        areaId: String?,
        filters: com.example.model.HackerTubeFilterState,
        limit: Int,
        offset: Int,
    ): Result<List<ContentItem>> {
        val api = hackerTubeApiClient ?: return Result.failure(IllegalStateException("HackerTube API unavailable."))
        return api.fetchList(
            catId = catId,
            areaId = areaId,
            filters = filters,
            limit = limit,
            offset = offset,
        ).map { page ->
            if (page.items.isNotEmpty()) {
                persistApiItemsSafely(page.items, page.categoryIdsByItemId)
            }
            page.items
        }
    }

    override suspend fun fetchCuratedPlaylists(): Result<List<com.example.model.HackerTubePlaylistSummary>> {
        val api = hackerTubeApiClient ?: return Result.failure(IllegalStateException("HackerTube API unavailable."))
        return api.fetchPlaylists()
    }

    override suspend fun fetchPlaylistDetail(slug: String): Result<com.example.model.HackerTubePlaylistDetail> {
        val api = hackerTubeApiClient ?: return Result.failure(IllegalStateException("HackerTube API unavailable."))
        return api.fetchPlaylistDetail(slug).onSuccess { detail ->
            if (detail.videos.isNotEmpty()) {
                persistApiItemsSafely(detail.videos.map { it.item })
            }
        }
    }

    override suspend fun fetchSiteStats(): Result<com.example.model.HackerTubeStats> {
        val api = hackerTubeApiClient ?: return Result.failure(IllegalStateException("HackerTube API unavailable."))
        return api.fetchStats()
    }

    override suspend fun refreshVideoDetail(item: ContentItem) {
        val videoKey = item.resolverKey ?: item.id
        val api = hackerTubeApiClient ?: return
        val dao = hackerTubeDao ?: return
        api.fetchVideoDetail(videoKey).onSuccess { detail ->
            detail.item?.let {
                val catMap = if (detail.categoryIds.isNotEmpty()) mapOf(it.id to detail.categoryIds) else emptyMap()
                persistApiItemsSafely(listOf(it), catMap)
            }
            if (detail.mentions.isNotEmpty()) {
                dao.upsertMentions(detail.mentions)
            }
            if (detail.related.isNotEmpty()) {
                dao.upsertRelated(detail.related)
            }
        }
        api.fetchRelated(videoKey, limit = 20).onSuccess { (items, edges) ->
            if (items.isNotEmpty()) persistApiItemsSafely(items)
            if (edges.isNotEmpty()) dao.upsertRelated(edges)
        }
    }

    override suspend fun getItemById(id: String): ContentItem? = contentDao.getById(id)?.toDomain()

    override suspend fun saveItem(item: ContentItem) {
        val existing = contentDao.getById(item.id)?.toDomain()
        val merged = if (existing != null) {
            item.copy(
                lastPositionMs = maxOf(item.lastPositionMs, existing.lastPositionMs),
                lastPlayedAtEpochMs = existing.lastPlayedAtEpochMs ?: item.lastPlayedAtEpochMs,
                playCount = maxOf(existing.playCount, item.playCount),
                isFavorite = existing.isFavorite || item.isFavorite,
                inWatchLater = existing.inWatchLater || item.inWatchLater,
                isCompleted = existing.isCompleted || item.isCompleted,
                isDismissed = existing.isDismissed || item.isDismissed,
                isInboxItem = existing.isInboxItem || item.isInboxItem,
                userNote = item.userNote ?: existing.userNote,
                recommendationScore = item.recommendationScore ?: existing.recommendationScore,
                mentionCount = item.mentionCount ?: existing.mentionCount,
                lastMentionedAtEpochMs = item.lastMentionedAtEpochMs ?: existing.lastMentionedAtEpochMs,
                whyHnLikesIt = item.whyHnLikesIt ?: existing.whyHnLikesIt,
                topicsCsv = item.topicsCsv ?: existing.topicsCsv,
                areaName = item.areaName ?: existing.areaName,
                isLongForm = existing.isLongForm || item.isLongForm,
            )
        } else {
            item
        }
        contentDao.upsert(merged.toEntity())
    }

    override suspend fun setFavorite(id: String, favorite: Boolean) =
        contentDao.updateFavorite(id, favorite)

    override suspend fun setWatchLater(id: String, watchLater: Boolean) =
        contentDao.updateWatchLater(id, watchLater)

    override suspend fun setCompleted(id: String, completed: Boolean) =
        contentDao.updateCompleted(id, completed)

    override suspend fun setDismissed(id: String, dismissed: Boolean) =
        contentDao.updateDismissed(id, dismissed)

    override suspend fun dismissFromInbox(id: String) =
        contentDao.updateInbox(id, false)

    override suspend fun updateNote(id: String, note: String?) =
        contentDao.updateNote(id, note?.trim()?.takeIf { it.isNotEmpty() })

    override suspend fun deleteItem(id: String) = contentDao.deleteById(id)

    override suspend fun recordPlayStart(id: String) =
        contentDao.recordPlay(id, System.currentTimeMillis())

    override suspend fun savePlaybackProgress(id: String, positionMs: Long, durationMs: Long?) {
        contentDao.updateProgress(
            id = id,
            positionMs = positionMs.coerceAtLeast(0L),
            durationMs = durationMs?.takeIf { it > 0L },
            playedAtEpochMs = System.currentTimeMillis(),
        )
    }

    override suspend fun clearHistory() = contentDao.clearHistory()

    override suspend fun resetPersonalization() = contentDao.resetPersonalization()

    override suspend fun probeStreamUrl(url: String): Result<MediaProbeResult> =
        probeService.probe(url)

    override suspend fun resolvePlayableStream(
        item: ContentItem,
        forceRefresh: Boolean,
    ): StreamResolution {
        if (item.sourceType == ContentSourceType.LOCAL && !item.streamUrl.isNullOrBlank()) {
            return StreamResolution.Playable(
                streamUrl = item.streamUrl,
                mimeType = item.mimeType,
                isOffline = true,
            )
        }
        val completedDownload = downloadDao.getByContentId(item.id)
            ?.takeIf { it.status == DownloadStatus.COMPLETED.storageKey }
        if (completedDownload != null) {
            if (DownloadKind.fromStorageKey(completedDownload.downloadKind) == DownloadKind.ADAPTIVE_MEDIA3) {
                return StreamResolution.Playable(
                    streamUrl = completedDownload.streamUrl,
                    mimeType = completedDownload.mimeType ?: item.mimeType,
                    isOffline = true,
                )
            }
            val offlineFile = completedDownload.localFilePath
                ?.takeIf { it.isNotBlank() && File(it).exists() }
            if (offlineFile != null) {
                return StreamResolution.Playable(
                    streamUrl = offlineFile,
                    mimeType = completedDownload.mimeType ?: item.mimeType,
                    isOffline = true,
                )
            }
        }

        val feedUrl = feedSourceDao.getById(item.sourceId)?.feedUrl
        val resolution = when {
            item.sourceType == ContentSourceType.LOCAL -> StreamResolution.Unavailable("Local video URI is missing.")
            item.sourceType == ContentSourceType.YOUTUBE_LINK ||
                (item.sourceType == ContentSourceType.HACKERTUBE &&
                    item.streamUrl.isNullOrBlank() &&
                    videoStreamExtractor.supports(item.canonicalUrl)) -> {
                if (!forceRefresh && !item.streamUrl.isNullOrBlank() && !item.isStreamExpired()) {
                    StreamResolution.Playable(
                        streamUrl = item.streamUrl,
                        mimeType = item.mimeType,
                        expiresAtEpochMs = item.streamExpiresAtEpochMs,
                        resolvedAtEpochMs = item.streamResolvedAtEpochMs ?: System.currentTimeMillis(),
                    )
                } else {
                    videoStreamExtractor.extractStream(item.canonicalUrl)
                }
            }
            item.sourceType == ContentSourceType.RSS ->
                rssFeedSource.resolvePlayableStream(item, feedUrl, forceRefresh)
            item.sourceType == ContentSourceType.HACKERTUBE ->
                hackerTubeSource.resolvePlayableStream(item, feedUrl, forceRefresh)
            item.sourceType == ContentSourceType.DIRECT_URL -> {
                val url = item.streamUrl
                if (!url.isNullOrBlank() && (!forceRefresh || probeService.probe(url).getOrNull()?.isSuccessful == true)) {
                    StreamResolution.Playable(
                        streamUrl = url,
                        mimeType = item.mimeType,
                        resolvedAtEpochMs = System.currentTimeMillis(),
                    )
                } else {
                    StreamResolution.Unavailable("Direct stream URL could not be reached or refreshed.")
                }
            }
            item.sourceType == ContentSourceType.SHARED_LINK -> {
                val url = item.streamUrl
                if (!url.isNullOrBlank()) {
                    StreamResolution.Playable(
                        streamUrl = url,
                        mimeType = item.mimeType,
                        resolvedAtEpochMs = System.currentTimeMillis(),
                    )
                } else {
                    StreamResolution.ExternalOnly(
                        canonicalUrl = item.canonicalUrl,
                        reason = "Shared link does not expose a direct playable media stream.",
                    )
                }
            }
            else -> StreamResolution.ExternalOnly(
                canonicalUrl = item.canonicalUrl,
                reason = "This source opens externally in its official app or browser.",
            )
        }

        if (resolution is StreamResolution.Playable && !resolution.isOffline) {
            contentDao.updateResolvedStream(
                id = item.id,
                streamUrl = resolution.streamUrl,
                mimeType = resolution.mimeType,
                resolvedAtEpochMs = resolution.resolvedAtEpochMs,
                expiresAtEpochMs = resolution.expiresAtEpochMs,
            )
        }
        return resolution
    }

    override suspend fun addDirectStream(
        url: String,
        customTitle: String?,
        customCreator: String?,
        category: String,
    ): Result<ContentItem> {
        val probe = probeService.probe(url).getOrElse { return Result.failure(it) }
        if (!probe.isSuccessful) {
            return Result.failure(IllegalStateException("Server responded with HTTP ${probe.httpStatusCode}."))
        }
        val httpUrl = probe.resolvedUrl.toHttpUrlOrNull()
        val inferredTitle = httpUrl?.pathSegments
            ?.lastOrNull()
            ?.takeIf { it.isNotBlank() }
            ?.substringBeforeLast('.')
            ?.replace('_', ' ')
            ?.replace('-', ' ')
            ?.replaceFirstChar { it.uppercase() }
            ?: "Stream Video"
        val isAudio = probe.mimeType?.startsWith("audio/") == true
        val item = ContentItem(
            id = RssFeedSource.stableId(probe.resolvedUrl),
            title = customTitle?.trim()?.takeIf { it.isNotEmpty() } ?: inferredTitle,
            creator = customCreator?.trim()?.takeIf { it.isNotEmpty() } ?: (httpUrl?.host ?: "Direct Stream"),
            sourceId = "direct_url",
            sourceName = httpUrl?.host ?: "Direct",
            sourceType = ContentSourceType.DIRECT_URL,
            contentType = if (isAudio) ContentType.AUDIO else ContentType.VIDEO,
            canonicalUrl = probe.resolvedUrl,
            streamUrl = probe.resolvedUrl,
            category = category,
            mimeType = probe.mimeType,
            contentLengthBytes = probe.contentLengthBytes,
            savedAtEpochMs = System.currentTimeMillis(),
        )
        saveItem(item)
        return Result.success(item)
    }

    override suspend fun addLocalVideo(
        uriString: String,
        displayName: String,
        mimeType: String?,
        sizeBytes: Long?,
    ): ContentItem {
        val cleanTitle = displayName.substringBeforeLast('.').ifBlank { "Device Video" }
        val item = ContentItem(
            id = RssFeedSource.stableId(uriString),
            title = cleanTitle,
            creator = "Device",
            sourceId = "local",
            sourceName = "Local",
            sourceType = ContentSourceType.LOCAL,
            contentType = ContentType.VIDEO,
            canonicalUrl = uriString,
            streamUrl = uriString,
            mimeType = mimeType,
            contentLengthBytes = sizeBytes?.takeIf { it > 0L },
            savedAtEpochMs = System.currentTimeMillis(),
        )
        saveItem(item)
        return item
    }

    override suspend fun captureSharedText(sharedText: String): Result<ContentItem> {
        val resolved = shareLinkResolver.resolveSharedText(sharedText)
            .getOrElse { return Result.failure(it) }
        saveItem(resolved)
        return Result.success(resolved)
    }

    override suspend fun ensureBuiltInSourcesInitialized(): FeedSource {
        val existing = feedSourceDao.getById(BuiltInSources.HACKERTUBE_SOURCE_ID)
        val configuredUrl = hackerTubeEndpointConfig.normalizedUrl.orEmpty()
        if (existing == null) {
            val builtIn = FeedSource(
                id = BuiltInSources.HACKERTUBE_SOURCE_ID,
                name = BuiltInSources.HACKERTUBE_DISPLAY_NAME,
                feedUrl = configuredUrl,
                sourceType = ContentSourceType.HACKERTUBE,
                defaultCategory = "For You",
                addedAtEpochMs = System.currentTimeMillis(),
                isBuiltIn = true,
                isEnabled = true,
            )
            feedSourceDao.insertIgnore(builtIn.toEntity())
            return feedSourceDao.getById(BuiltInSources.HACKERTUBE_SOURCE_ID)?.toDomain() ?: builtIn
        }
        if (existing.feedUrl.isBlank() && configuredUrl.isNotBlank()) {
            feedSourceDao.updateFeedUrl(existing.id, configuredUrl)
            return feedSourceDao.getById(existing.id)?.toDomain() ?: existing.toDomain()
        }
        return existing.toDomain()
    }

    /**
     * Live API first (`hackertube.org/api/` endpoints) with automatic fallback to the official
     * ODC-By 1.0 dataset archive (`https://hackertube.org/download/hackertube-data.zip`).
     */
    override suspend fun syncBuiltInHackerTube(forceRefresh: Boolean): BuiltInSyncOutcome {
        val source = ensureBuiltInSourcesInitialized()
        if (!source.isEnabled && !forceRefresh) {
            return BuiltInSyncOutcome.UpToDate
        }
        val cachedCount = contentDao.countBySource(source.id)
        if (!forceRefresh && cachedCount > 0 && !BuiltInSources.isSyncStale(source.lastSyncedAtEpochMs)) {
            return BuiltInSyncOutcome.UpToDate
        }

        // Fast legacy JSON/JSONL override path for unit tests / custom endpoints that don't point at .zip
        val datasetUrl = source.feedUrl
        val isZipArchive = datasetUrl.substringBefore('?').endsWith(".zip", ignoreCase = true)

        if (!isZipArchive && datasetUrl.isNotBlank() && hackerTubeApiClient == null) {
            return syncLegacyDatasetUrl(source, datasetUrl, cachedCount > 0)
        }

        // 1. Live API First (when API client is attached)
        var apiError: String? = null
        val api = hackerTubeApiClient
        if (api != null) {
            val currentItems = contentDao.observeAll().first()
            val likedIds = currentItems.filter { it.isFavorite }.mapNotNull { it.resolverKey ?: it.id }
            val watchedIds = currentItems.filter { it.playCount > 0 || it.isCompleted }.mapNotNull { it.resolverKey ?: it.id }
            val dismissedIds = currentItems.filter { it.isDismissed }.mapNotNull { it.resolverKey ?: it.id }

            val feedResult = api.fetchFeed(
                limit = 60,
                offset = 0,
                likedIds = likedIds,
                watchedIds = watchedIds,
                dismissedIds = dismissedIds,
            )
            if (feedResult.isSuccess) {
                val collected = ArrayList<ContentItem>()
                val categoryIdsMap = HashMap<String, List<String>>()
                feedResult.getOrNull()?.let { page ->
                    collected.addAll(page.items)
                    categoryIdsMap.putAll(page.categoryIdsByItemId)
                }

                // Pull Recently Recommended and Longs (dur=xlong) collections using real hackertube.org params
                api.fetchList(
                    filters = com.example.model.HackerTubeFilterState(sort = "recent"),
                    limit = 40,
                ).onSuccess { page ->
                    collected.addAll(page.items)
                    categoryIdsMap.putAll(page.categoryIdsByItemId)
                }
                api.fetchList(
                    filters = com.example.model.HackerTubeFilterState(duration = "xlong"),
                    limit = 40,
                ).onSuccess { page ->
                    collected.addAll(page.items)
                    categoryIdsMap.putAll(page.categoryIdsByItemId)
                }
                api.fetchBrowseTopics().onSuccess { topics ->
                    if (topics.isNotEmpty()) {
                        hackerTubeDao?.upsertTopics(topics)
                    }
                }

                if (collected.isNotEmpty()) {
                    persistApiItemsSafely(collected, categoryIdsMap)
                    val totalLocal = contentDao.countBySource(source.id)
                    val now = System.currentTimeMillis()
                    feedSourceDao.updateSyncSuccess(
                        feedId = source.id,
                        syncedAtEpochMs = now,
                        itemCount = totalLocal,
                        etag = source.etag,
                        lastModified = source.lastModified,
                    )
                    val existingImport = hackerTubeDao?.getImportState(source.id)
                    hackerTubeDao?.upsertImportState(
                        DatasetImportStateEntity(
                            sourceId = source.id,
                            status = DatasetImportState.STATUS_COMPLETED,
                            phase = "api_synced",
                            progressPercent = 100,
                            bytesDownloaded = existingImport?.bytesDownloaded ?: 0L,
                            totalBytes = existingImport?.totalBytes,
                            videosImported = totalLocal,
                            mentionsImported = hackerTubeDao.countMentions(),
                            topicsImported = hackerTubeDao.countTopics(),
                            relatedImported = hackerTubeDao.countRelated(),
                            lastEtag = existingImport?.lastEtag ?: source.etag,
                            lastModified = existingImport?.lastModified ?: source.lastModified,
                            lastCompletedAtEpochMs = now,
                            lastError = null,
                            activeBackend = if (totalLocal >= 1000) {
                                DatasetImportState.BACKEND_OFFICIAL_DATASET
                            } else {
                                DatasetImportState.BACKEND_LIVE_API
                            },
                        ),
                    )
                    return BuiltInSyncOutcome.Synced(
                        itemCount = totalLocal,
                        backend = if (totalLocal >= 1000) {
                            DatasetImportState.BACKEND_OFFICIAL_DATASET
                        } else {
                            DatasetImportState.BACKEND_LIVE_API
                        },
                    )
                }
            } else {
                apiError = feedResult.exceptionOrNull()?.localizedMessage
            }
        }

        // 2. Fallback to the official ODC-By 1.0 dataset zip (or configured custom dataset URL)
        if (datasetUrl.isBlank()) {
            val message = apiError ?: "No verified HackerTube dataset URL is configured in this build."
            feedSourceDao.updateSyncError(source.id, message)
            return BuiltInSyncOutcome.NoEndpointConfigured(source.copy(lastSyncError = message))
        }

        return if (isZipArchive && hackerTubeZipImporter != null) {
            importOfficialDataset(forceRefresh = forceRefresh)
        } else {
            syncLegacyDatasetUrl(source, datasetUrl, cachedCount > 0)
        }
    }

    override suspend fun importOfficialDataset(forceRefresh: Boolean): BuiltInSyncOutcome {
        val source = ensureBuiltInSourcesInitialized()
        val zipUrl = source.feedUrl.takeIf { it.isNotBlank() }
            ?: BuiltInSources.DEFAULT_DATASET_ZIP_URL
        val importer = hackerTubeZipImporter
            ?: return BuiltInSyncOutcome.Failed(
                message = "Official dataset importer is unavailable in this configuration.",
                hasCachedItems = contentDao.countBySource(source.id) > 0,
            )
        val hasCached = contentDao.countBySource(source.id) > 0
        return importer.downloadAndImport(
            zipUrl = zipUrl,
            sourceId = source.id,
            forceRefresh = forceRefresh,
        ).fold(
            onSuccess = { res ->
                val now = System.currentTimeMillis()
                val totalVideos = contentDao.countBySource(source.id)
                feedSourceDao.updateSyncSuccess(
                    feedId = source.id,
                    syncedAtEpochMs = now,
                    itemCount = totalVideos,
                    etag = res.etag,
                    lastModified = res.lastModified,
                )
                if (res.notModified) {
                    BuiltInSyncOutcome.NotModified
                } else {
                    BuiltInSyncOutcome.Synced(
                        itemCount = res.videosImported,
                        backend = DatasetImportState.BACKEND_OFFICIAL_DATASET,
                    )
                }
            },
            onFailure = { err ->
                val msg = err.localizedMessage ?: "Failed to download HackerTube official dataset."
                feedSourceDao.updateSyncError(source.id, msg)
                BuiltInSyncOutcome.Failed(msg, hasCachedItems = hasCached)
            },
        )
    }

    private suspend fun syncLegacyDatasetUrl(
        source: FeedSource,
        datasetUrl: String,
        hasCached: Boolean,
    ): BuiltInSyncOutcome {
        val adapter = hackerTubeSource
        return if (adapter is HackerTubeDatasetSource) {
            adapter.fetchDatasetConditional(
                input = datasetUrl,
                sourceId = source.id,
                sourceLabel = source.name,
                defaultCategory = source.defaultCategory,
                etag = source.etag,
                lastModified = source.lastModified,
            ).fold(
                onSuccess = { fetch ->
                    val now = System.currentTimeMillis()
                    when (fetch) {
                        is DatasetFetchResult.NotModified -> {
                            feedSourceDao.updateSyncSuccess(
                                feedId = source.id,
                                syncedAtEpochMs = now,
                                itemCount = source.lastItemCount ?: 0,
                                etag = fetch.etag,
                                lastModified = fetch.lastModified,
                            )
                            BuiltInSyncOutcome.NotModified
                        }
                        is DatasetFetchResult.Updated -> {
                            contentDao.insertAllIgnore(fetch.items.map { it.toEntity() })
                            feedSourceDao.updateSyncSuccess(
                                feedId = source.id,
                                syncedAtEpochMs = now,
                                itemCount = fetch.items.size,
                                etag = fetch.etag,
                                lastModified = fetch.lastModified,
                            )
                            BuiltInSyncOutcome.Synced(
                                itemCount = fetch.items.size,
                                backend = DatasetImportState.BACKEND_OFFICIAL_DATASET,
                            )
                        }
                    }
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "Failed to sync HackerTube dataset."
                    feedSourceDao.updateSyncError(source.id, msg)
                    BuiltInSyncOutcome.Failed(msg, hasCachedItems = hasCached)
                },
            )
        } else {
            syncFeed(source).fold(
                onSuccess = { items ->
                    BuiltInSyncOutcome.Synced(items.size, DatasetImportState.BACKEND_OFFICIAL_DATASET)
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "Failed to sync HackerTube dataset."
                    feedSourceDao.updateSyncError(source.id, msg)
                    BuiltInSyncOutcome.Failed(msg, hasCachedItems = hasCached)
                },
            )
        }
    }

    private suspend fun persistApiItemsSafely(
        items: List<ContentItem>,
        categoryIdsByItemId: Map<String, List<String>> = emptyMap(),
    ) {
        val unique = items.distinctBy { it.id }
        val newEntities = ArrayList<com.example.data.local.ContentItemEntity>()
        val topicRefs = ArrayList<VideoTopicCrossRef>()
        unique.forEach { item ->
            val existing = contentDao.getById(item.id)
            if (existing == null) {
                newEntities.add(item.toEntity())
            } else {
                contentDao.updateCatalogMetadata(
                    id = item.id,
                    title = item.title,
                    description = item.description,
                    thumbnailUrl = item.thumbnailUrl,
                    creator = item.creator,
                    durationMs = item.durationMs,
                    publishedAtEpochMs = item.publishedAtEpochMs,
                    category = item.category,
                    viewCount = item.viewCount,
                    resolverKey = item.resolverKey,
                    recommendationScore = item.recommendationScore,
                    mentionCount = item.mentionCount,
                    lastMentionedAtEpochMs = item.lastMentionedAtEpochMs,
                    whyHnLikesIt = item.whyHnLikesIt,
                    topicsCsv = item.topicsCsv,
                    areaName = item.areaName,
                    isLongForm = item.isLongForm,
                )
            }
            val ids = categoryIdsByItemId[item.id]
                ?.takeIf { it.isNotEmpty() }
                ?: item.topicList.map { HackerTubeApiClient.slugify(it) }
            ids.distinct().forEach { tId ->
                topicRefs.add(VideoTopicCrossRef(item.id, tId))
            }
        }
        if (newEntities.isNotEmpty()) contentDao.insertAllIgnore(newEntities)
        if (topicRefs.isNotEmpty()) {
            hackerTubeDao?.insertVideoTopics(topicRefs)
            hackerTubeDao?.recalculateTopicVideoCounts()
        }
    }

    override suspend fun updateBuiltInHackerTubeUrl(url: String): Result<FeedSource> {
        val parsed = url.trim().toHttpUrlOrNull()
            ?: return Result.failure(IllegalArgumentException("Enter a valid http:// or https:// JSON, JSONL, or ZIP dataset URL."))
        ensureBuiltInSourcesInitialized()
        feedSourceDao.updateFeedUrl(BuiltInSources.HACKERTUBE_SOURCE_ID, parsed.toString())
        feedSourceDao.updateEnabled(BuiltInSources.HACKERTUBE_SOURCE_ID, true)
        val updated = feedSourceDao.getById(BuiltInSources.HACKERTUBE_SOURCE_ID)?.toDomain()
            ?: return Result.failure(IllegalStateException("Could not load built-in HackerTube source."))
        return Result.success(updated)
    }

    override suspend fun setFeedEnabled(feedId: String, enabled: Boolean) {
        feedSourceDao.updateEnabled(feedId, enabled)
    }

    override suspend fun addFeedSource(
        name: String,
        feedUrl: String,
        sourceType: ContentSourceType,
        category: String,
    ): Result<FeedSource> {
        val parsed = feedUrl.trim().toHttpUrlOrNull()
            ?: return Result.failure(IllegalArgumentException("Enter a valid http:// or https:// URL."))
        val feed = FeedSource(
            id = RssFeedSource.stableId(parsed.toString()),
            name = name.trim().ifBlank { parsed.host },
            feedUrl = parsed.toString(),
            sourceType = sourceType,
            defaultCategory = category,
            addedAtEpochMs = System.currentTimeMillis(),
            isBuiltIn = false,
            isEnabled = true,
        )
        feedSourceDao.upsertFeed(feed.toEntity())
        return Result.success(feed)
    }

    override suspend fun removeFeedSource(feedId: String) {
        val existing = feedSourceDao.getById(feedId) ?: return
        if (existing.isBuiltIn) {
            feedSourceDao.updateEnabled(feedId, false)
        } else {
            feedSourceDao.deleteFeedById(feedId)
        }
    }

    override suspend fun syncFeed(feed: FeedSource): Result<List<ContentItem>> {
        if (feed.feedUrl.isBlank()) {
            val msg = "No dataset URL configured for ${feed.name}."
            feedSourceDao.updateSyncError(feed.id, msg)
            return Result.failure(IllegalArgumentException(msg))
        }
        val adapter = when (feed.sourceType) {
            ContentSourceType.HACKERTUBE -> hackerTubeSource
            else -> rssFeedSource
        }
        if (feed.sourceType == ContentSourceType.HACKERTUBE && adapter is HackerTubeDatasetSource) {
            val conditional = adapter.fetchDatasetConditional(
                input = feed.feedUrl,
                sourceId = feed.id,
                sourceLabel = feed.name,
                defaultCategory = feed.defaultCategory,
                etag = feed.etag,
                lastModified = feed.lastModified,
            )
            return conditional.fold(
                onSuccess = { result ->
                    val now = System.currentTimeMillis()
                    when (result) {
                        is DatasetFetchResult.NotModified -> {
                            feedSourceDao.updateSyncSuccess(
                                feedId = feed.id,
                                syncedAtEpochMs = now,
                                itemCount = feed.lastItemCount ?: 0,
                                etag = result.etag,
                                lastModified = result.lastModified,
                            )
                            Result.success(emptyList())
                        }
                        is DatasetFetchResult.Updated -> {
                            contentDao.insertAllIgnore(result.items.map { it.toEntity() })
                            feedSourceDao.updateSyncSuccess(
                                feedId = feed.id,
                                syncedAtEpochMs = now,
                                itemCount = result.items.size,
                                etag = result.etag,
                                lastModified = result.lastModified,
                            )
                            Result.success(result.items)
                        }
                    }
                },
                onFailure = { err ->
                    feedSourceDao.updateSyncError(feed.id, err.localizedMessage ?: "Sync failed.")
                    Result.failure(err)
                },
            )
        }

        val result = adapter.fetchItems(
            input = feed.feedUrl,
            sourceId = feed.id,
            sourceLabel = feed.name,
            defaultCategory = feed.defaultCategory,
        )
        result.fold(
            onSuccess = { items ->
                contentDao.insertAllIgnore(items.map { it.toEntity() })
                feedSourceDao.updateSyncMetadata(
                    feedId = feed.id,
                    syncedAtEpochMs = System.currentTimeMillis(),
                    itemCount = items.size,
                )
            },
            onFailure = { err ->
                feedSourceDao.updateSyncError(feed.id, err.localizedMessage ?: "Sync failed.")
            },
        )
        return result
    }

    override suspend fun createPlaylist(name: String, description: String?) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        playlistDao.upsertPlaylist(
            PlaylistEntity(
                id = UUID.randomUUID().toString(),
                name = trimmed,
                description = description?.trim()?.takeIf { it.isNotEmpty() },
                createdAtEpochMs = System.currentTimeMillis(),
            ),
        )
    }

    override suspend fun deletePlaylist(playlistId: String) {
        playlistDao.clearPlaylistItems(playlistId)
        playlistDao.deletePlaylist(playlistId)
    }

    override suspend fun addItemToPlaylist(playlistId: String, contentId: String) {
        playlistDao.addItemToPlaylist(
            PlaylistItemCrossRef(
                playlistId = playlistId,
                contentId = contentId,
                addedAtEpochMs = System.currentTimeMillis(),
            ),
        )
    }

    override suspend fun removeItemFromPlaylist(playlistId: String, contentId: String) =
        playlistDao.removeItemFromPlaylist(playlistId, contentId)

    override suspend fun enqueueDownload(item: ContentItem): Result<Unit> {
        val resolution = resolvePlayableStream(item, forceRefresh = item.isStreamExpired())
        val streamUrl = when (resolution) {
            is StreamResolution.Playable -> resolution.streamUrl
            is StreamResolution.ExternalOnly -> return Result.failure(
                IllegalStateException("This source does not permit direct offline downloads."),
            )
            is StreamResolution.Restricted -> return Result.failure(
                IllegalStateException(resolution.reason),
            )
            is StreamResolution.Unavailable -> return Result.failure(
                IllegalStateException(resolution.reason),
            )
        }
        val resolvedMime = (resolution as? StreamResolution.Playable)?.mimeType ?: item.mimeType
        if (streamUrl.isBlank()) {
            return Result.failure(
                IllegalStateException("This source does not permit direct offline downloads."),
            )
        }
        val kind = DownloadRouting.chooseDownloadKind(streamUrl, resolvedMime)
        val now = System.currentTimeMillis()
        val existing = downloadDao.getByContentId(item.id)
        val task = DownloadTask(
            contentId = item.id,
            title = item.title,
            sourceName = item.sourceName,
            streamUrl = streamUrl,
            mimeType = resolvedMime,
            localFilePath = if (kind == DownloadKind.PROGRESSIVE_HTTP) existing?.localFilePath else null,
            bytesDownloaded = existing?.bytesDownloaded ?: 0L,
            totalBytes = item.contentLengthBytes ?: existing?.totalBytes,
            status = DownloadStatus.QUEUED,
            errorMessage = null,
            createdAtEpochMs = existing?.createdAtEpochMs ?: now,
            updatedAtEpochMs = now,
            downloadKind = kind,
            progressPercent = existing?.progressPercent,
        )
        downloadDao.upsert(task.toEntity())
        if (kind == DownloadKind.ADAPTIVE_MEDIA3) {
            adaptiveDownloadScheduler.enqueue(item.id, streamUrl, resolvedMime)
        } else {
            val request = OneTimeWorkRequestBuilder<MediaDownloadWorker>()
                .setInputData(workDataOf(MediaDownloadWorker.KEY_CONTENT_ID to item.id))
                .build()
            workManager.enqueueUniqueWork(
                MediaDownloadWorker.workNameFor(item.id),
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
        return Result.success(Unit)
    }

    override suspend fun pauseDownload(contentId: String) {
        val existing = downloadDao.getByContentId(contentId) ?: return
        if (DownloadKind.fromStorageKey(existing.downloadKind) == DownloadKind.ADAPTIVE_MEDIA3) {
            adaptiveDownloadScheduler.pause(contentId)
        } else {
            workManager.cancelUniqueWork(MediaDownloadWorker.workNameFor(contentId))
        }
        downloadDao.updateStatus(
            contentId = contentId,
            status = DownloadStatus.PAUSED.storageKey,
            bytesDownloaded = existing.bytesDownloaded,
            totalBytes = existing.totalBytes,
            localFilePath = existing.localFilePath,
            errorMessage = null,
            updatedAt = System.currentTimeMillis(),
            progressPercent = existing.progressPercent,
        )
    }

    override suspend fun deleteDownload(contentId: String) {
        val existing = downloadDao.getByContentId(contentId)
        if (existing != null && DownloadKind.fromStorageKey(existing.downloadKind) == DownloadKind.ADAPTIVE_MEDIA3) {
            adaptiveDownloadScheduler.remove(contentId)
        } else {
            workManager.cancelUniqueWork(MediaDownloadWorker.workNameFor(contentId))
            if (!existing?.localFilePath.isNullOrBlank()) {
                try {
                    File(existing!!.localFilePath!!).delete()
                } catch (_: Exception) {
                    // Ignore if already removed
                }
            }
        }
        downloadDao.deleteByContentId(contentId)
    }

    override suspend fun setThemePreference(pref: ThemePreference) = preferencesRepository.setTheme(pref)
    override suspend fun setDefaultSpeed(speed: Float) = preferencesRepository.setDefaultSpeed(speed)
    override suspend fun setAutoplayNext(enabled: Boolean) = preferencesRepository.setAutoplayNext(enabled)
    override suspend fun setHideShortForm(enabled: Boolean) = preferencesRepository.setHideShortForm(enabled)
    override suspend fun setGesturesEnabled(enabled: Boolean) = preferencesRepository.setGesturesEnabled(enabled)
    override suspend fun setDefaultSessionMinutes(minutes: Int) = preferencesRepository.setDefaultSessionMinutes(minutes)
}
