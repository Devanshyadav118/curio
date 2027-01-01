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
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.devanshyadav118.curio.data.download.AdaptiveDownloadScheduler
import io.github.devanshyadav118.curio.data.local.AppDatabase
import io.github.devanshyadav118.curio.data.local.BundledHackerTubeAssets
import io.github.devanshyadav118.curio.data.local.PreferencesRepository
import io.github.devanshyadav118.curio.data.local.toEntity
import io.github.devanshyadav118.curio.data.remote.BuiltInSources
import io.github.devanshyadav118.curio.data.remote.HackerTubeApiClient
import io.github.devanshyadav118.curio.data.remote.HackerTubeDatasetSource
import io.github.devanshyadav118.curio.data.remote.HackerTubeEndpointConfig
import io.github.devanshyadav118.curio.data.remote.HackerTubeZipImporter
import io.github.devanshyadav118.curio.data.remote.OkHttpMediaProbeService
import io.github.devanshyadav118.curio.data.remote.RssFeedSource
import io.github.devanshyadav118.curio.data.remote.ShareLinkResolver
import io.github.devanshyadav118.curio.data.remote.UnlinkedNewPipeExtractor
import io.github.devanshyadav118.curio.data.remote.VideoStreamExtractor
import io.github.devanshyadav118.curio.data.repository.BuiltInSyncOutcome
import io.github.devanshyadav118.curio.data.repository.DefaultCurioRepository
import io.github.devanshyadav118.curio.model.ContentItem
import io.github.devanshyadav118.curio.model.ContentSourceType
import io.github.devanshyadav118.curio.model.StreamResolution
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HackerTubeIntegrationTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun fakeOkHttp(handler: (okhttp3.Request) -> Response): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain -> handler(chain.request()) })
            .build()

    private fun noopScheduler() = object : AdaptiveDownloadScheduler {
        override fun enqueue(contentId: String, streamUrl: String, mimeType: String?) = Unit
        override fun pause(contentId: String) = Unit
        override fun remove(contentId: String) = Unit
    }

    private fun createRepo(
        client: OkHttpClient,
        datasetUrl: String? = null,
        extractor: VideoStreamExtractor = UnlinkedNewPipeExtractor(),
        apiBaseUrl: String = "https://hackertube.org",
    ) = DefaultCurioRepository(
        context = context,
        contentDao = db.contentDao(),
        feedSourceDao = db.feedSourceDao(),
        playlistDao = db.playlistDao(),
        downloadDao = db.downloadDao(),
        preferencesRepository = PreferencesRepository(context),
        probeService = OkHttpMediaProbeService(client),
        rssFeedSource = RssFeedSource(client),
        hackerTubeSource = HackerTubeDatasetSource(client),
        shareLinkResolver = ShareLinkResolver(client),
        adaptiveDownloadScheduler = noopScheduler(),
        hackerTubeEndpointConfig = HackerTubeEndpointConfig(apiBaseUrl = apiBaseUrl, datasetUrl = datasetUrl),
        videoStreamExtractor = extractor,
        hackerTubeDao = db.hackerTubeDao(),
        hackerTubeApiClient = HackerTubeApiClient(client, HackerTubeEndpointConfig(apiBaseUrl = apiBaseUrl, datasetUrl = datasetUrl)),
        hackerTubeZipImporter = HackerTubeZipImporter(context, client, db.contentDao(), db.hackerTubeDao()),
    )

    private fun createLegacyRepo(
        client: OkHttpClient,
        datasetUrl: String? = null,
        extractor: VideoStreamExtractor = UnlinkedNewPipeExtractor(),
    ) = DefaultCurioRepository(
        context = context,
        contentDao = db.contentDao(),
        feedSourceDao = db.feedSourceDao(),
        playlistDao = db.playlistDao(),
        downloadDao = db.downloadDao(),
        preferencesRepository = PreferencesRepository(context),
        probeService = OkHttpMediaProbeService(client),
        rssFeedSource = RssFeedSource(client),
        hackerTubeSource = HackerTubeDatasetSource(client),
        shareLinkResolver = ShareLinkResolver(client),
        adaptiveDownloadScheduler = noopScheduler(),
        hackerTubeEndpointConfig = HackerTubeEndpointConfig(datasetUrl = datasetUrl),
        videoStreamExtractor = extractor,
    )

    @Test
    fun parseJsonl_handlesMalformedLinesDuplicatesAndPreservesMetadata() {
        val jsonl = """
            {"video_id":"dQw4w9WgXcQ","title":"Systems Engineering Talk","channel_name":"SystemsLab","description":"Real talk summary","duration_seconds":1234,"tags":["Systems"],"view_count":4200,"published_at":"2025-02-01T10:00:00Z"}
            {not valid json at all
            {"video_id":"invalid","title":"Missing URL and invalid id"}
            {"video_id":"dQw4w9WgXcQ","title":"Duplicate Entry"}
            {"url":"https://www.youtube.com/watch?v=9bZkp7q19f0","title":"","creator":"NoTitle"}
            {"url":"https://www.youtube.com/watch?v=9bZkp7q19f0","title":"Compilers Deep Dive","creator":"CS Club","category":"Compilers"}
        """.trimIndent()

        val items = HackerTubeDatasetSource.parseJsonOrJsonl(
            body = jsonl,
            sourceId = BuiltInSources.HACKERTUBE_SOURCE_ID,
            nowEpochMs = 10_000L,
        )

        assertEquals(2, items.size)
        val first = items[0]
        assertEquals("Systems Engineering Talk", first.title)
        assertEquals("SystemsLab", first.creator)
        assertEquals("Systems", first.category)
        assertEquals(1_234_000L, first.durationMs)
        assertEquals(4200L, first.viewCount)
        assertEquals(ContentSourceType.HACKERTUBE, first.sourceType)
        assertNull(first.streamUrl)
        assertEquals("dQw4w9WgXcQ", first.resolverKey)
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", first.canonicalUrl)
        assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", first.thumbnailUrl)
        assertEquals("Compilers", items[1].category)
    }

    @Test
    fun parseWrapperJson_parsesVideosArray() {
        val json = """
            {"videos":[{"video_id":"abcDEF12345","title":"Distributed Consensus","author":"MIT Open","topic":"Distributed Systems"}]}
        """.trimIndent()
        val items = HackerTubeDatasetSource.parseJsonOrJsonl(json, BuiltInSources.HACKERTUBE_SOURCE_ID)
        assertEquals(1, items.size)
        assertEquals("Distributed Consensus", items.first().title)
        assertEquals("Distributed Systems", items.first().category)
    }

    @Test
    fun isSyncStale_respectsInterval() {
        val now = 100_000_000L
        assertTrue(BuiltInSources.isSyncStale(null, now))
        assertTrue(BuiltInSources.isSyncStale(now - BuiltInSources.DEFAULT_REFRESH_INTERVAL_MS - 1L, now))
        assertEquals(false, BuiltInSources.isSyncStale(now - 60_000L, now))
    }

    @Test
    fun firstLaunch_withoutConfiguredUrl_initializesBuiltInSourceWithoutFabricatingItems() = runTest {
        val repo = createLegacyRepo(fakeOkHttp { error("Network must not be called without configured URL") })
        val outcome = repo.syncBuiltInHackerTube(forceRefresh = false)
        assertTrue(outcome is BuiltInSyncOutcome.NoEndpointConfigured)

        val builtIn = db.feedSourceDao().getById(BuiltInSources.HACKERTUBE_SOURCE_ID)
        assertTrue(builtIn != null && builtIn.isBuiltIn && builtIn.isEnabled)
        assertEquals(0, repo.allItems.first().size)
    }

    @Test
    fun syncBuiltIn_supportsInitialSyncDeduplication304AndOfflineErrorFallback() = runTest {
        var callCount = 0
        var mode = "ok"
        var lastIfNoneMatch: String? = null
        val payload = """
            [
              {"video_id":"dQw4w9WgXcQ","title":"Video One","channel":"Chan A","category":"Systems"},
              {"video_id":"9bZkp7q19f0","title":"Video Two","channel":"Chan B","category":"AI"}
            ]
        """.trimIndent()

        val client = fakeOkHttp { req ->
            callCount++
            lastIfNoneMatch = req.header("If-None-Match")
            when (mode) {
                "ok" -> Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .header("ETag", "\"v1\"")
                    .body(payload.toResponseBody("application/json".toMediaType()))
                    .build()
                "304" -> Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(304)
                    .message("Not Modified")
                    .header("ETag", "\"v1\"")
                    .body("".toResponseBody(null))
                    .build()
                else -> Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(500)
                    .message("Server Error")
                    .body("".toResponseBody(null))
                    .build()
            }
        }

        val repo = createLegacyRepo(client, datasetUrl = "https://example.org/videos.json")

        // 1. First launch sync populates Room
        val first = repo.syncBuiltInHackerTube(forceRefresh = false)
        assertEquals(BuiltInSyncOutcome.Synced(2), first)
        assertEquals(2, repo.allItems.first().size)
        assertEquals(1, callCount)

        // 2. Subsequent non-forced call respects freshness interval and skips HTTP
        val fresh = repo.syncBuiltInHackerTube(forceRefresh = false)
        assertEquals(BuiltInSyncOutcome.UpToDate, fresh)
        assertEquals(1, callCount)

        // 3. Forced refresh sends If-None-Match and honors 304 without duplicating items
        mode = "304"
        val notMod = repo.syncBuiltInHackerTube(forceRefresh = true)
        assertEquals(BuiltInSyncOutcome.NotModified, notMod)
        assertEquals("\"v1\"", lastIfNoneMatch)
        assertEquals(2, repo.allItems.first().size)

        // 4. Server failure preserves cached Room items and reports hasCachedItems = true
        mode = "err"
        val failed = repo.syncBuiltInHackerTube(forceRefresh = true)
        assertTrue(failed is BuiltInSyncOutcome.Failed && failed.hasCachedItems)
        assertEquals(2, repo.allItems.first().size)
    }

    @Test
    fun streamResolution_routesHackerTubeYouTubeLinksThroughExtractorAndHandlesRestricted() = runTest {
        val client = fakeOkHttp { error("No direct HTTP expected") }
        val unlinkedRepo = createRepo(client)
        val item = HackerTubeDatasetSource.parseJsonOrJsonl(
            """[{"video_id":"dQw4w9WgXcQ","title":"Talk"}]""",
            BuiltInSources.HACKERTUBE_SOURCE_ID,
        ).first()

        val extOnly = unlinkedRepo.resolvePlayableStream(item, forceRefresh = false)
        assertTrue(extOnly is StreamResolution.ExternalOnly)

        val restrictedExtractor = object : VideoStreamExtractor {
            override fun supports(canonicalUrl: String) = true
            override suspend fun extractStream(canonicalUrl: String) =
                StreamResolution.Restricted(canonicalUrl, "Private video.")
        }
        val restrictedRepo = createRepo(client, extractor = restrictedExtractor)
        val restricted = restrictedRepo.resolvePlayableStream(item, forceRefresh = false)
        assertTrue(restricted is StreamResolution.Restricted)
    }

    @Test
    fun bundledAssets_seed16Areas150CategoriesAnd27Playlists() = runTest {
        BundledHackerTubeAssets.seedIfNeeded(context, db.contentDao(), db.hackerTubeDao())

        val topics = db.hackerTubeDao().observeAllTopics().first()
        assertEquals(150, topics.size)
        assertEquals(16, topics.map { it.areaId }.distinct().size)
        assertTrue(topics.all { it.videoCount > 0 && it.areaCount > 0 })

        val playlists = db.hackerTubeDao().observeCuratedPlaylists().first()
        assertEquals(27, playlists.size)

        val repo = createRepo(fakeOkHttp { error("Bundled playlist detail should not need network") })
        val detail = repo.getCuratedPlaylistDetail(playlists.first().slug, refreshFromApi = false).getOrThrow()
        assertTrue(detail.videos.isNotEmpty())
        assertTrue(detail.videos.any { !it.note.isNullOrBlank() })
    }

    @Test
    fun checkCatalogUpdatesAndSync_skipsDownloadWhenExportManifestMatches() = runTest {
        var zipCalls = 0
        val client = fakeOkHttp { req ->
            when {
                req.url.encodedPath.endsWith("/api/export") -> Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .header("Content-Type", "application/json")
                    .body(
                        """{"name":"hackertube-data.zip","generated":"2026-08-01T00:00:00Z","videos":2,"mentions":3,"zip_bytes":1024}"""
                            .toResponseBody("application/json".toMediaType()),
                    )
                    .build()
                req.url.encodedPath.endsWith("/api/browse") -> Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("[]".toResponseBody("application/json".toMediaType()))
                    .build()
                req.url.encodedPath.endsWith("/api/playlists") -> Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("[]".toResponseBody("application/json".toMediaType()))
                    .build()
                else -> {
                    zipCalls++
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(304)
                        .message("Not Modified")
                        .body("".toResponseBody(null))
                        .build()
                }
            }
        }
        val seedItems = listOf("dQw4w9WgXcQ", "9bZkp7q19f0").map { vid ->
            ContentItem(
                id = vid,
                title = "Talk $vid",
                creator = "Chan",
                sourceId = BuiltInSources.HACKERTUBE_SOURCE_ID,
                sourceName = "HackerTube",
                sourceType = ContentSourceType.HACKERTUBE,
                canonicalUrl = "https://www.youtube.com/watch?v=$vid",
                resolverKey = vid,
                savedAtEpochMs = 1_000L,
            )
        }
        db.contentDao().insertAllIgnore(seedItems.map { it.toEntity() })
        db.hackerTubeDao().upsertImportState(
            io.github.devanshyadav118.curio.data.local.DatasetImportStateEntity(
                sourceId = BuiltInSources.HACKERTUBE_SOURCE_ID,
                status = "completed",
                videosImported = 2,
                manifestGenerated = "2026-08-01T00:00:00Z",
                manifestVideos = 2,
                manifestMentions = 3,
                manifestZipBytes = 1024L,
                lastCompletedAtEpochMs = System.currentTimeMillis(),
            ),
        )

        val repo = createRepo(client)
        val outcome = repo.checkCatalogUpdatesAndSync(forceDownload = false)
        assertEquals(BuiltInSyncOutcome.NotModified, outcome)
        assertEquals(0, zipCalls)
    }

    @Test
    fun effectiveThumbnailUrl_respectsPreferVideoFramesToggle() {
        val item = ContentItem(
            id = "VMj-3S1tku0",
            title = "micrograd",
            creator = "Andrej Karpathy",
            sourceId = BuiltInSources.HACKERTUBE_SOURCE_ID,
            sourceName = "HackerTube",
            sourceType = ContentSourceType.HACKERTUBE,
            canonicalUrl = "https://www.youtube.com/watch?v=VMj-3S1tku0",
            thumbnailUrl = "https://i.ytimg.com/vi/VMj-3S1tku0/hqdefault.jpg",
            resolverKey = "VMj-3S1tku0",
            savedAtEpochMs = 1_000L,
        )
        assertEquals("https://i.ytimg.com/vi/VMj-3S1tku0/hqdefault.jpg", item.effectiveThumbnailUrl(false))
        assertEquals("https://i.ytimg.com/vi/VMj-3S1tku0/hq2.jpg", item.effectiveThumbnailUrl(true))
    }
}
