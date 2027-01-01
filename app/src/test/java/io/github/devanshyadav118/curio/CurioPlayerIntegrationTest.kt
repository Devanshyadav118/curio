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

package io.github.devanshyadav118.curio

import android.content.Context
import android.net.Uri
import androidx.core.graphics.drawable.IconCompat
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.BaseMediaSource
import androidx.media3.exoplayer.source.MediaPeriod
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.upstream.Allocator
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.test.core.app.ApplicationProvider
import io.github.devanshyadav118.curio.data.player.CurioMediaRepository
import io.github.devanshyadav118.curio.data.player.CurioPlayerCoordinator
import io.github.devanshyadav118.curio.data.player.CurioStreamRouting
import io.github.devanshyadav118.curio.data.player.MergedStreams
import io.github.devanshyadav118.curio.data.player.MergingMediaSourceFactory
import io.github.devanshyadav118.curio.data.player.PlayerOverlayMode
import io.github.devanshyadav118.curio.data.player.StreamRoute
import io.github.devanshyadav118.curio.data.remote.HackerTubeFeedPage
import io.github.devanshyadav118.curio.data.remote.MediaProbeResult
import io.github.devanshyadav118.curio.data.remote.VideoStreamExtractor
import io.github.devanshyadav118.curio.data.repository.BuiltInSyncOutcome
import io.github.devanshyadav118.curio.data.repository.CurioRepository
import io.github.devanshyadav118.curio.model.ContentItem
import io.github.devanshyadav118.curio.model.ContentSourceType
import io.github.devanshyadav118.curio.model.CurioPreferences
import io.github.devanshyadav118.curio.model.DatasetImportState
import io.github.devanshyadav118.curio.model.DownloadStatus
import io.github.devanshyadav118.curio.model.DownloadTask
import io.github.devanshyadav118.curio.model.ExtractedChapter
import io.github.devanshyadav118.curio.model.ExtractedStream
import io.github.devanshyadav118.curio.model.ExtractedSubtitle
import io.github.devanshyadav118.curio.model.FeedSource
import io.github.devanshyadav118.curio.model.HackerTubeFilterState
import io.github.devanshyadav118.curio.model.HackerTubeMention
import io.github.devanshyadav118.curio.model.HackerTubePlaylistDetail
import io.github.devanshyadav118.curio.model.HackerTubePlaylistSummary
import io.github.devanshyadav118.curio.model.HackerTubeStats
import io.github.devanshyadav118.curio.model.HackerTubeTopic
import io.github.devanshyadav118.curio.model.PlaybackErrorCategory
import io.github.devanshyadav118.curio.model.Playlist
import io.github.devanshyadav118.curio.model.ResolvedStreamBundle
import io.github.devanshyadav118.curio.model.StreamBundle
import io.github.devanshyadav118.curio.model.StreamResolution
import io.github.devanshyadav118.curio.model.ThemePreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import net.newpipe.newplayer.NewPlayer
import net.newpipe.newplayer.data.Chapter
import net.newpipe.newplayer.data.PlayMode
import net.newpipe.newplayer.data.RepeatMode
import net.newpipe.newplayer.logic.NoResponse
import net.newpipe.newplayer.logic.ReplaceItemResponse
import net.newpipe.newplayer.logic.StreamExceptionResponse
import net.newpipe.newplayer.repository.MediaRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CurioPlayerIntegrationTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var context: Context

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun sampleItem(
        id: String = "yt-abc",
        canonicalUrl: String = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
        streamUrl: String? = null,
        mimeType: String? = null,
    ): ContentItem = ContentItem(
        id = id,
        title = "Linear Algebra Essence",
        creator = "3Blue1Brown",
        sourceId = "hackertube",
        sourceName = "HackerTube",
        sourceType = ContentSourceType.YOUTUBE_LINK,
        canonicalUrl = canonicalUrl,
        streamUrl = streamUrl,
        mimeType = mimeType,
        thumbnailUrl = "https://img.youtube.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
        durationMs = 600_000L,
        description = "Visual introduction to vectors.",
        savedAtEpochMs = 1_000L,
    )

    private fun sampleBundle(
        dash: String? = "https://cdn.example.com/manifest.mpd",
        hls: String? = "https://cdn.example.com/master.m3u8",
        videoOnly: ExtractedStream? = ExtractedStream("https://cdn.example.com/v1080.mp4", MimeTypes.VIDEO_MP4, height = 1080),
        audioOnly: ExtractedStream? = ExtractedStream("https://cdn.example.com/a128.m4a", MimeTypes.AUDIO_MP4, bitrate = 128_000),
        muxed: ExtractedStream? = ExtractedStream("https://cdn.example.com/mux720.mp4", MimeTypes.VIDEO_MP4, height = 720),
        subtitles: List<ExtractedSubtitle> = listOf(
            ExtractedSubtitle("https://cdn.example.com/en.vtt", MimeTypes.TEXT_VTT, "en", "English"),
        ),
        chapters: List<ExtractedChapter> = listOf(
            ExtractedChapter(startMs = 0L, title = "Intro", thumbnailUrl = null),
            ExtractedChapter(startMs = 120_000L, title = "Vectors", thumbnailUrl = "https://cdn.example.com/ch1.jpg"),
        ),
        expiresAtEpochMs: Long? = System.currentTimeMillis() + 3_600_000L,
    ): StreamBundle = StreamBundle(
        canonicalUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
        title = "Linear Algebra Essence",
        creator = "3Blue1Brown",
        thumbnailUrl = "https://img.youtube.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
        durationMs = 600_000L,
        dashMpdUrl = dash,
        hlsUrl = hls,
        videoOnlyStream = videoOnly,
        audioOnlyStream = audioOnly,
        muxedStream = muxed,
        subtitles = subtitles,
        chapters = chapters,
        expiresAtEpochMs = expiresAtEpochMs,
    )

    // --- CurioStreamRouting ---

    @Test
    fun resolveRoute_followsFiveTierPriority() {
        val full = sampleBundle()

        val local = CurioStreamRouting.resolveRoute("/storage/emulated/0/talk.mp4", full)
        assertTrue(local is StreamRoute.LocalFile)
        assertEquals("file:///storage/emulated/0/talk.mp4", (local as StreamRoute.LocalFile).uriString)

        val dash = CurioStreamRouting.resolveRoute(null, full)
        assertTrue(dash is StreamRoute.DashManifest)

        val hls = CurioStreamRouting.resolveRoute(null, full.copy(dashMpdUrl = null))
        assertTrue(hls is StreamRoute.HlsManifest)

        val merged = CurioStreamRouting.resolveRoute(null, full.copy(dashMpdUrl = null, hlsUrl = null))
        assertTrue(merged is StreamRoute.MergedAdaptivePair)

        val muxed = CurioStreamRouting.resolveRoute(
            null,
            full.copy(dashMpdUrl = null, hlsUrl = null, videoOnlyStream = null, audioOnlyStream = null),
        )
        assertTrue(muxed is StreamRoute.MuxedProgressive)
    }

    @Test
    fun resolveRoute_preferMuxedFallback_selectsMuxedFirst() {
        val route = CurioStreamRouting.resolveRoute(
            localFilePath = null,
            bundle = sampleBundle(),
            preferMuxedFallback = true,
        )
        assertTrue(route is StreamRoute.MuxedProgressive)
        assertEquals("https://cdn.example.com/mux720.mp4", (route as StreamRoute.MuxedProgressive).url)
    }

    @Test
    fun buildMediaItem_mergedPair_setsMergedStreamsTagAndSubtitles() {
        val route = CurioStreamRouting.resolveRoute(
            localFilePath = null,
            bundle = sampleBundle(dash = null, hls = null),
        )!!
        val meta = MediaMetadata.Builder().setTitle("Vectors").build()
        val item = CurioStreamRouting.buildMediaItem("yt-1", meta, route)

        assertEquals("yt-1", item.mediaId)
        assertEquals("Vectors", item.mediaMetadata.title?.toString())
        assertEquals(1, item.localConfiguration?.subtitleConfigurations?.size)
        val merged = item.localConfiguration?.tag as? MergedStreams
        assertNotNull(merged)
        assertEquals(2, merged!!.streams.size)
        assertEquals("https://cdn.example.com/v1080.mp4", merged.streams[0].localConfiguration?.uri.toString())
        assertEquals("https://cdn.example.com/a128.m4a", merged.streams[1].localConfiguration?.uri.toString())
    }

    // --- MergingMediaSourceFactory ---

    @Test
    fun mergingFactory_delegatesNonTaggedItemUnchanged() {
        val delegate = RecordingMediaSourceFactory()
        val factory = MergingMediaSourceFactory(delegate)
        val dashItem = MediaItem.Builder()
            .setMediaId("dash-1")
            .setUri("https://cdn.example.com/manifest.mpd")
            .setMimeType(MimeTypes.APPLICATION_MPD)
            .build()

        val result = factory.createMediaSource(dashItem)
        assertEquals(1, delegate.requestedItems.size)
        assertSame(delegate.createdSources[0], result)
        assertEquals("dash-1", delegate.requestedItems[0].mediaId)
    }

    @Test
    fun mergingFactory_wrapsMergedStreamsWithOuterMetadataAndSubtitlesOnChildZeroOnly() {
        val delegate = RecordingMediaSourceFactory()
        val factory = MergingMediaSourceFactory(delegate)
        val route = CurioStreamRouting.resolveRoute(
            localFilePath = null,
            bundle = sampleBundle(dash = null, hls = null),
        )!!
        val meta = MediaMetadata.Builder().setTitle("Linear Algebra").setArtist("3Blue1Brown").build()
        val outerItem = CurioStreamRouting.buildMediaItem("yt-merge", meta, route)

        val result = factory.createMediaSource(outerItem)
        assertTrue(result is MergingMediaSource)
        assertEquals(2, delegate.requestedItems.size)

        val videoChild = delegate.requestedItems[0]
        val audioChild = delegate.requestedItems[1]

        assertEquals("yt-merge", videoChild.mediaId)
        assertEquals("yt-merge", audioChild.mediaId)
        assertEquals("Linear Algebra", videoChild.mediaMetadata.title?.toString())
        assertEquals("Linear Algebra", audioChild.mediaMetadata.title?.toString())
        assertNull(videoChild.localConfiguration?.tag)
        assertNull(audioChild.localConfiguration?.tag)
        assertEquals(1, videoChild.localConfiguration?.subtitleConfigurations?.size)
        assertEquals(0, audioChild.localConfiguration?.subtitleConfigurations?.size)
    }

    // --- CurioMediaRepository ---

    @Test
    fun mediaRepository_extractsDashChaptersLinksAndNoFabricatedPreviewThumbnails() = runTest {
        val item = sampleItem()
        val curioRepo = FakeCurioRepository(items = listOf(item))
        val extractor = FakeVideoStreamExtractor(
            result = ResolvedStreamBundle.Success(sampleBundle()),
        )
        val mediaRepo = CurioMediaRepository(curioRepo, extractor)

        val meta = mediaRepo.getMetaInfo(item.id)
        assertEquals(item.title, meta.title?.toString())
        assertEquals(item.creator, meta.artist?.toString())
        assertEquals(item.thumbnailUrl, meta.artworkUri?.toString())
        assertEquals(item.durationMs, meta.durationMs)

        val mediaItem = mediaRepo.getMediaItem(item.id)
        assertEquals("https://cdn.example.com/manifest.mpd", mediaItem.localConfiguration?.uri.toString())
        assertEquals(MimeTypes.APPLICATION_MPD, mediaItem.localConfiguration?.mimeType)
        assertEquals(1, extractor.extractCalls)

        val chapters = mediaRepo.getChapters(item.id)
        assertEquals(2, chapters.size)
        assertEquals("Intro", chapters[0].chapterTitle)
        assertEquals(0L, chapters[0].chapterStartInMs)
        assertEquals("Vectors", chapters[1].chapterTitle)
        assertEquals(120_000L, chapters[1].chapterStartInMs)

        assertNull(mediaRepo.getPreviewThumbnail(item.id, 5_000L))
        assertEquals(0L, mediaRepo.getPreviewThumbnailsInfo(item.id).count)
        assertEquals(item.canonicalUrl, mediaRepo.getLink(item.id)?.toString())
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=42s", mediaRepo.getTimestampLink(item.id, 42L)?.toString())

        // Invalidate with muxed fallback re-extracts and switches to muxed MP4
        mediaRepo.invalidate(item.id, forceMuxedFallback = true)
        val fallbackItem = mediaRepo.getMediaItem(item.id)
        assertEquals(2, extractor.extractCalls)
        assertEquals("https://cdn.example.com/mux720.mp4", fallbackItem.localConfiguration?.uri.toString())
    }

    @Test
    fun mediaRepository_completedLocalDownloadOverridesRemoteExtraction() = runTest {
        val item = sampleItem()
        val download = DownloadTask(
            contentId = item.id,
            title = item.title,
            sourceName = item.sourceName,
            streamUrl = "https://cdn.example.com/mux720.mp4",
            localFilePath = "/data/user/0/curio/files/offline.mp4",
            status = DownloadStatus.COMPLETED,
            bytesDownloaded = 1_000L,
            totalBytes = 1_000L,
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L,
        )
        val curioRepo = FakeCurioRepository(items = listOf(item), initialDownloads = listOf(download))
        val extractor = FakeVideoStreamExtractor(result = ResolvedStreamBundle.Unavailable("Offline"))
        val mediaRepo = CurioMediaRepository(curioRepo, extractor)

        val mediaItem = mediaRepo.getMediaItem(item.id)
        assertEquals("file:///data/user/0/curio/files/offline.mp4", mediaItem.localConfiguration?.uri.toString())
        assertEquals(0, extractor.extractCalls)
    }

    @Test
    fun mediaRepository_restrictedErrorThrowsAndRecordsReason() = runTest {
        val item = sampleItem()
        val curioRepo = FakeCurioRepository(items = listOf(item))
        val extractor = FakeVideoStreamExtractor(
            result = ResolvedStreamBundle.Restricted(item.canonicalUrl, "Age-restricted video"),
        )
        val mediaRepo = CurioMediaRepository(curioRepo, extractor)

        var thrown: IOException? = null
        try {
            mediaRepo.getMediaItem(item.id)
        } catch (e: IOException) {
            thrown = e
        }
        assertNotNull(thrown)
        assertEquals("Age-restricted video", mediaRepo.lastErrorFor(item.id))
    }

    // --- CurioPlayerCoordinator ---

    @Test
    fun coordinator_tapSameActiveItemExpandsWithoutRestartingPlayback() = runTest {
        val item = sampleItem()
        val curioRepo = FakeCurioRepository(items = listOf(item))
        val extractor = FakeVideoStreamExtractor(result = ResolvedStreamBundle.Success(sampleBundle()))
        val mediaRepo = CurioMediaRepository(curioRepo, extractor)
        val coordinator = CurioPlayerCoordinator(context, curioRepo, mediaRepo, scope = backgroundScope)
        val fakePlayer = FakeNewPlayer(mediaRepo)
        coordinator.attach(fakePlayer)

        coordinator.openOrExpand(item)
        assertEquals(1, fakePlayer.playStreamCalls.size)
        assertEquals(PlayerOverlayMode.EXPANDED, coordinator.state.value.overlayMode)

        coordinator.collapseToMini()
        assertEquals(PlayerOverlayMode.MINI, coordinator.state.value.overlayMode)

        // Tapping same active item must expand without calling playStream again
        coordinator.openOrExpand(item)
        assertEquals(1, fakePlayer.playStreamCalls.size)
        assertEquals(PlayerOverlayMode.EXPANDED, coordinator.state.value.overlayMode)
    }

    @Test
    fun coordinator_handleStreamFault_retriesThenFallsBackToMuxedThenStops() = runTest {
        val item = sampleItem()
        val curioRepo = FakeCurioRepository(items = listOf(item))
        val extractor = FakeVideoStreamExtractor(result = ResolvedStreamBundle.Success(sampleBundle()))
        val mediaRepo = CurioMediaRepository(curioRepo, extractor)
        val coordinator = CurioPlayerCoordinator(context, curioRepo, mediaRepo, scope = backgroundScope)
        val fakePlayer = FakeNewPlayer(mediaRepo)
        coordinator.attach(fakePlayer)
        coordinator.openOrExpand(item)

        val attempt1 = coordinator.handleStreamFault(item.id, null, IOException("HTTP 403"), mediaRepo)
        assertTrue(attempt1 is ReplaceItemResponse)
        assertFalse(mediaRepo.isUsingMuxedFallback(item.id))

        val attempt2 = coordinator.handleStreamFault(item.id, null, IOException("DASH parse error"), mediaRepo)
        assertTrue(attempt2 is ReplaceItemResponse)
        assertTrue(mediaRepo.isUsingMuxedFallback(item.id))

        val attempt3 = coordinator.handleStreamFault(item.id, null, IOException("Still failing"), mediaRepo)
        assertTrue(attempt3 is NoResponse)
        assertEquals("Still failing", coordinator.state.value.errorMessage)
        assertFalse(coordinator.state.value.isRecovering)
    }

    @Test
    fun coordinator_handleStreamFault_skipsRetryForRestrictedErrors() = runTest {
        val item = sampleItem()
        val curioRepo = FakeCurioRepository(items = listOf(item))
        val extractor = FakeVideoStreamExtractor(
            result = ResolvedStreamBundle.Restricted(item.canonicalUrl, "Video is private or restricted."),
        )
        val mediaRepo = CurioMediaRepository(curioRepo, extractor)
        try {
            mediaRepo.getMediaItem(item.id)
        } catch (_: IOException) {
            // Expected to populate lastErrorFor
        }

        val coordinator = CurioPlayerCoordinator(context, curioRepo, mediaRepo, scope = backgroundScope)
        val response = coordinator.handleStreamFault(item.id, null, IOException("restricted"), mediaRepo)
        assertTrue(response is NoResponse)
        assertEquals("Video is private or restricted.", coordinator.state.value.errorMessage)
    }

    @Test
    fun coordinator_openOrExpand_preservesUnrestrictedQueueFromTappedMiddleTrack() = runTest {
        val queue = (1..45).map { idx -> sampleItem(id = "vid-$idx") }
        val curioRepo = FakeCurioRepository(items = queue)
        val extractor = FakeVideoStreamExtractor(result = ResolvedStreamBundle.Success(sampleBundle()))
        val mediaRepo = CurioMediaRepository(curioRepo, extractor)
        val coordinator = CurioPlayerCoordinator(context, curioRepo, mediaRepo, scope = backgroundScope)
        val fakePlayer = FakeNewPlayer(mediaRepo)
        coordinator.attach(fakePlayer)

        coordinator.openOrExpand(queue[10], queue)
        assertEquals(35, coordinator.state.value.queueIds.size)
        assertEquals("vid-11", coordinator.state.value.queueIds.first())
        assertEquals("vid-45", coordinator.state.value.queueIds.last())
    }

    @Test
    fun coordinator_handleStreamFault_neverAutoSkipsQueuedTrackAndPreservesQueue() = runTest {
        val bad = sampleItem(id = "yt-bad")
        val good = sampleItem(id = "yt-good")
        val third = sampleItem(id = "yt-third")
        val curioRepo = FakeCurioRepository(items = listOf(bad, good, third))
        val extractor = FakeVideoStreamExtractor(
            result = ResolvedStreamBundle.Restricted(
                bad.canonicalUrl,
                "YouTube probably temporarily blocked anonymous watch access with this IP , got error LOGIN_REQUIRED: \"Sign in to confirm that you're not a bot\"",
            ),
        )
        val mediaRepo = CurioMediaRepository(curioRepo, extractor)
        val coordinator = CurioPlayerCoordinator(context, curioRepo, mediaRepo, scope = backgroundScope)
        val fakePlayer = FakeNewPlayer(mediaRepo)
        coordinator.attach(fakePlayer)
        coordinator.openOrExpand(bad, listOf(bad, good, third))
        try {
            mediaRepo.getMediaItem(bad.id)
        } catch (_: IOException) {
            // Expected to populate BOT_VERIFICATION error reason
        }

        val response = coordinator.handleStreamFault(bad.id, null, IOException("LOGIN_REQUIRED"), mediaRepo)
        assertTrue(response is NoResponse)
        assertEquals(bad.id, coordinator.state.value.activeItemId)
        assertEquals(listOf(bad.id, good.id, third.id), coordinator.state.value.queueIds)
        assertFalse(coordinator.state.value.isPlaying)
        assertFalse(fakePlayer.playWhenReady)
        assertEquals(PlaybackErrorCategory.BOT_VERIFICATION, coordinator.state.value.playbackError?.category)
        assertTrue(coordinator.state.value.playbackError?.showSignInAction == true)

        // Dismissing the error card must keep the failed track paused in its queue slot
        coordinator.dismissPlaybackError()
        assertTrue(coordinator.state.value.playbackError?.isDismissed == true)
        assertNull(coordinator.state.value.errorMessage)
        assertEquals(bad.id, coordinator.state.value.activeItemId)
        assertEquals(listOf(bad.id, good.id, third.id), coordinator.state.value.queueIds)

        // Only explicit user manual Next advances to the following queued track
        coordinator.skipToNext()
        assertEquals(good.id, coordinator.state.value.activeItemId)
        assertEquals(listOf(good.id, third.id), coordinator.state.value.queueIds)
    }

    @Test
    fun coordinator_handleStreamFault_networkTimeoutPausesWithoutSkippingAndRetryPreservesQueueTail() = runTest {
        val first = sampleItem(id = "yt-1")
        val second = sampleItem(id = "yt-2")
        val curioRepo = FakeCurioRepository(items = listOf(first, second))
        val extractor = FakeVideoStreamExtractor(result = ResolvedStreamBundle.Success(sampleBundle()))
        val mediaRepo = CurioMediaRepository(curioRepo, extractor)
        val coordinator = CurioPlayerCoordinator(context, curioRepo, mediaRepo, scope = backgroundScope)
        val fakePlayer = FakeNewPlayer(mediaRepo)
        coordinator.attach(fakePlayer)
        coordinator.openOrExpand(first, listOf(first, second))

        // Exhaust automatic recovery retries
        coordinator.handleStreamFault(first.id, null, IOException("HTTP 403"), mediaRepo)
        coordinator.handleStreamFault(first.id, null, IOException("DASH fail"), mediaRepo)
        val finalResp = coordinator.handleStreamFault(
            first.id,
            null,
            java.net.SocketTimeoutException("Timed out connecting"),
            mediaRepo,
        )
        assertTrue(finalResp is NoResponse)
        assertEquals(first.id, coordinator.state.value.activeItemId)
        assertEquals(listOf(first.id, second.id), coordinator.state.value.queueIds)
        assertEquals(PlaybackErrorCategory.NETWORK, coordinator.state.value.playbackError?.category)

        coordinator.retryCurrent()
        assertEquals(first.id, coordinator.state.value.activeItemId)
        assertEquals(listOf(first.id, second.id), coordinator.state.value.queueIds)
    }

    // --- Fakes ---

    private class RecordingMediaSourceFactory : MediaSource.Factory {
        val requestedItems = mutableListOf<MediaItem>()
        val createdSources = mutableListOf<MediaSource>()

        override fun createMediaSource(mediaItem: MediaItem): MediaSource {
            requestedItems += mediaItem
            val src = object : BaseMediaSource() {
                override fun getMediaItem(): MediaItem = mediaItem
                override fun maybeThrowSourceInfoRefreshError() {}
                override fun createPeriod(id: MediaSource.MediaPeriodId, allocator: Allocator, startPositionUs: Long): MediaPeriod =
                    throw UnsupportedOperationException()
                override fun releasePeriod(mediaPeriod: MediaPeriod) {}
                override fun prepareSourceInternal(mediaTransferListener: androidx.media3.datasource.TransferListener?) {
                    refreshSourceInfo(Timeline.EMPTY)
                }
                override fun releaseSourceInternal() {}
            }
            createdSources += src
            return src
        }

        override fun getSupportedTypes(): IntArray = intArrayOf()
        override fun setDrmSessionManagerProvider(drmSessionManagerProvider: DrmSessionManagerProvider) = this
        override fun setLoadErrorHandlingPolicy(loadErrorHandlingPolicy: LoadErrorHandlingPolicy) = this
    }

    private class FakeVideoStreamExtractor(
        private val result: ResolvedStreamBundle,
    ) : VideoStreamExtractor {
        var extractCalls = 0
        override fun supports(canonicalUrl: String): Boolean = canonicalUrl.contains("youtube.com")
        override suspend fun extractStream(canonicalUrl: String): StreamResolution =
            StreamResolution.Unavailable("unused")
        override suspend fun extractStreamBundle(canonicalUrl: String): ResolvedStreamBundle {
            extractCalls++
            return result
        }
    }

    private class FakeCurioRepository(
        items: List<ContentItem> = emptyList(),
        initialDownloads: List<DownloadTask> = emptyList(),
    ) : CurioRepository {
        private val itemsById = items.associateBy { it.id }.toMutableMap()
        override val allItems: Flow<List<ContentItem>> = MutableStateFlow(items)
        override val feedSources: Flow<List<FeedSource>> = MutableStateFlow(emptyList())
        override val playlists: Flow<List<Playlist>> = MutableStateFlow(emptyList())
        override val playlistItemMap: Flow<Map<String, Set<String>>> = MutableStateFlow(emptyMap())
        override val curatedPlaylists: Flow<List<HackerTubePlaylistSummary>> = MutableStateFlow(emptyList())
        override val downloads: Flow<List<DownloadTask>> = MutableStateFlow(initialDownloads)
        override val preferences: Flow<CurioPreferences> = MutableStateFlow(CurioPreferences())
        override val topics: Flow<List<HackerTubeTopic>> = MutableStateFlow(emptyList())
        override val hackerTubeImportState: Flow<DatasetImportState?> = MutableStateFlow(null)
        override val relatedAdjacency: Flow<Map<String, Set<String>>> = MutableStateFlow(emptyMap())
        override val favoriteItems: Flow<List<ContentItem>> = MutableStateFlow(emptyList())
        override val watchLaterItems: Flow<List<ContentItem>> = MutableStateFlow(emptyList())
        override val historyItems: Flow<List<ContentItem>> = MutableStateFlow(emptyList())
        override val continueWatchingItems: Flow<List<ContentItem>> = MutableStateFlow(emptyList())
        override val inboxItems: Flow<List<ContentItem>> = MutableStateFlow(emptyList())
        override val signalItems: Flow<List<ContentItem>> = MutableStateFlow(emptyList())
        override fun observeMentionsForVideo(videoId: String): Flow<List<HackerTubeMention>> = emptyFlow()
        override fun observeRelatedForVideo(contentId: String, videoKey: String): Flow<List<ContentItem>> = emptyFlow()
        override suspend fun searchCatalog(query: String, filters: HackerTubeFilterState): Pair<List<ContentItem>, Boolean> = emptyList<ContentItem>() to false
        override suspend fun getVideosForTopic(topicId: String): List<ContentItem> = emptyList()
        override suspend fun getVideosForArea(areaName: String): List<ContentItem> = emptyList()
        override suspend fun getVideosForTopicPaged(topicId: String, limit: Int, offset: Int): List<ContentItem> = emptyList()
        override suspend fun getVideosForAreaPaged(areaName: String, limit: Int, offset: Int): List<ContentItem> = emptyList()
        override suspend fun fetchFeedPage(
            limit: Int,
            offset: Int,
            seed: Int?,
            likedIds: List<String>,
            watchedIds: List<String>,
            dismissedIds: List<String>,
        ): Result<HackerTubeFeedPage> = Result.success(HackerTubeFeedPage(emptyList()))
        override suspend fun fetchLiveList(
            catId: String?,
            areaId: String?,
            filters: HackerTubeFilterState,
            limit: Int,
            offset: Int,
        ): Result<HackerTubeFeedPage> = Result.success(HackerTubeFeedPage(emptyList()))
        override suspend fun fetchCuratedPlaylists(): Result<List<HackerTubePlaylistSummary>> = Result.success(emptyList())
        override suspend fun fetchPlaylistDetail(slug: String): Result<HackerTubePlaylistDetail> = Result.failure(UnsupportedOperationException())
        override suspend fun getCuratedPlaylistDetail(slug: String, refreshFromApi: Boolean): Result<HackerTubePlaylistDetail> = Result.failure(UnsupportedOperationException())
        override suspend fun fetchSiteStats(): Result<HackerTubeStats> = Result.failure(UnsupportedOperationException())
        override suspend fun refreshVideoDetail(item: ContentItem) {}
        override suspend fun getItemById(id: String): ContentItem? = itemsById[id]
        override suspend fun saveItem(item: ContentItem) { itemsById[item.id] = item }
        override suspend fun setFavorite(id: String, favorite: Boolean) {}
        override suspend fun setWatchLater(id: String, watchLater: Boolean) {}
        override suspend fun setCompleted(id: String, completed: Boolean) {}
        override suspend fun setDismissed(id: String, dismissed: Boolean) {}
        override suspend fun dismissFromInbox(id: String) {}
        override suspend fun updateNote(id: String, note: String?) {}
        override suspend fun deleteItem(id: String) { itemsById.remove(id) }
        override suspend fun recordPlayStart(id: String) {}
        override suspend fun savePlaybackProgress(id: String, positionMs: Long, durationMs: Long?) {}
        override suspend fun clearHistory() {}
        override suspend fun resetPersonalization() {}
        override suspend fun probeStreamUrl(url: String): Result<MediaProbeResult> = Result.failure(UnsupportedOperationException())
        override suspend fun resolvePlayableStream(item: ContentItem, forceRefresh: Boolean): StreamResolution = StreamResolution.Unavailable("unused")
        override suspend fun addDirectStream(url: String, customTitle: String?, customCreator: String?, category: String): Result<ContentItem> = Result.failure(UnsupportedOperationException())
        override suspend fun addLocalVideo(uriString: String, displayName: String, mimeType: String?, sizeBytes: Long?): ContentItem = throw UnsupportedOperationException()
        override suspend fun captureSharedText(sharedText: String): Result<ContentItem> = Result.failure(UnsupportedOperationException())
        override suspend fun ensureBundledAssetsSeeded() {}
        override suspend fun ensureBuiltInSourcesInitialized(): FeedSource = throw UnsupportedOperationException()
        override suspend fun syncBuiltInHackerTube(forceRefresh: Boolean): BuiltInSyncOutcome = BuiltInSyncOutcome.UpToDate
        override suspend fun importOfficialDataset(forceRefresh: Boolean): BuiltInSyncOutcome = BuiltInSyncOutcome.UpToDate
        override suspend fun checkCatalogUpdatesAndSync(forceDownload: Boolean): BuiltInSyncOutcome = BuiltInSyncOutcome.UpToDate
        override suspend fun updateBuiltInHackerTubeUrl(url: String): Result<FeedSource> = Result.failure(UnsupportedOperationException())
        override suspend fun setFeedEnabled(feedId: String, enabled: Boolean) {}
        override suspend fun addFeedSource(name: String, feedUrl: String, sourceType: ContentSourceType, category: String): Result<FeedSource> = Result.failure(UnsupportedOperationException())
        override suspend fun removeFeedSource(feedId: String) {}
        override suspend fun syncFeed(feed: FeedSource): Result<List<ContentItem>> = Result.success(emptyList())
        override suspend fun createPlaylist(name: String, description: String?) {}
        override suspend fun deletePlaylist(playlistId: String) {}
        override suspend fun addItemToPlaylist(playlistId: String, contentId: String) {}
        override suspend fun removeItemFromPlaylist(playlistId: String, contentId: String) {}
        override suspend fun enqueueDownload(item: ContentItem): Result<Unit> = Result.success(Unit)
        override suspend fun pauseDownload(contentId: String) {}
        override suspend fun deleteDownload(contentId: String) {}
        override suspend fun setThemePreference(pref: ThemePreference) {}
        override suspend fun setDefaultSpeed(speed: Float) {}
        override suspend fun setAutoplayNext(enabled: Boolean) {}
        override suspend fun setHideShortForm(enabled: Boolean) {}
        override suspend fun setGesturesEnabled(enabled: Boolean) {}
        override suspend fun setDefaultSessionMinutes(minutes: Int) {}
        override suspend fun setPreferVideoFrames(enabled: Boolean) {}
    }

    private class FakeNewPlayer(override val repository: MediaRepository) : NewPlayer {
        val playStreamCalls = mutableListOf<Pair<String, PlayMode>>()
        override var preferredStreamLanguages: List<String> = emptyList()
        override val notificationIcon: IconCompat = IconCompat.createWithContentUri(Uri.EMPTY)
        override val playerActivityClass: Class<out android.app.Activity> = MainActivity::class.java
        override val exoPlayer = MutableStateFlow<Player?>(null)
        override var playWhenReady: Boolean = false
        override val duration: Long = 0L
        override val bufferedPercentage: Int = 0
        override var currentPosition: Long = 0L
        override var fastSeekAmountSec: Int = 10
        override val playBackMode = MutableStateFlow(PlayMode.IDLE)
        override var shuffle: Boolean = false
        override var skipSilence: Boolean = false
        override var repeatMode: RepeatMode = RepeatMode.DO_NOT_REPEAT
        override val playlist = MutableStateFlow<List<MediaItem>>(emptyList())
        override val currentlyPlaying = MutableStateFlow<MediaItem?>(null)
        override var currentlyPlayingPlaylistItem: Int = 0
        override val currentChapters = MutableStateFlow<List<Chapter>>(emptyList())
        override val currentlyPlayingTracks = MutableStateFlow<List<Format>>(emptyList())
        override val currentlyAvailableTracks = MutableStateFlow<List<Format>>(emptyList())
        override var currentStreamLanguageConstraint: String? = null
        override val pinnedVideoTrack = MutableStateFlow<Format?>(null)
        override val errorFlow = MutableSharedFlow<Exception>()
        override val rescueStreamFault: suspend (String?, MediaItem?, Exception, MediaRepository) -> StreamExceptionResponse =
            { _, _, _, _ -> NoResponse() }
        override val onPlayerEvent = MutableSharedFlow<Player.Events>()

        override fun play() { playWhenReady = true }
        override fun pause() { playWhenReady = false }
        override fun addToPlaylist(item: String) {}
        override fun movePlaylistItem(fromIndex: Int, toIndex: Int) {}
        override fun removePlaylistItem(uniqueId: Long) {}
        override fun playStream(item: String, playMode: PlayMode) {
            playStreamCalls += item to playMode
            playBackMode.value = playMode
        }
        override fun selectChapter(index: Int) {}
        override fun selectVideoTrack(format: Format?) {}
        override fun selectSubtitleLanguage(language: String?) {}
        override fun release() { playBackMode.value = PlayMode.IDLE }
        override fun getItemFromMediaItem(mediaItem: MediaItem): String = mediaItem.mediaId
    }
}
