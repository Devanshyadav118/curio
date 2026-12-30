package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.download.AdaptiveDownloadScheduler
import com.example.data.local.AppDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.remote.BuiltInSources
import com.example.data.remote.HackerTubeDatasetSource
import com.example.data.remote.HackerTubeEndpointConfig
import com.example.data.remote.OkHttpMediaProbeService
import com.example.data.remote.RssFeedSource
import com.example.data.remote.ShareLinkResolver
import com.example.data.remote.UnlinkedNewPipeExtractor
import com.example.data.remote.VideoStreamExtractor
import com.example.data.repository.BuiltInSyncOutcome
import com.example.data.repository.DefaultCurioRepository
import com.example.model.ContentSourceType
import com.example.model.StreamResolution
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
        val repo = createRepo(fakeOkHttp { error("Network must not be called without configured URL") })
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

        val repo = createRepo(client, datasetUrl = "https://example.org/videos.json")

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
}
