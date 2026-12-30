package com.example

import com.example.data.remote.HackerTubeApiClient
import com.example.data.remote.HackerTubeEndpointConfig
import com.example.data.remote.HackerTubeRateLimitException
import com.example.model.ContentSourceType
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HackerTubeApiClientTest {

    private fun fakeClient(handler: (okhttp3.Request) -> Response): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain -> handler(chain.request()) })
            .build()

    private fun jsonResponse(req: okhttp3.Request, body: String, code: Int = 200): Response =
        Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 200) "OK" else "Error")
            .header("Content-Type", "application/json")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()

    @Test
    fun fetchFeed_passesSignalsAndParsesMetadata() = runTest {
        var capturedUrl = ""
        val payload = """
            {
              "has_more": true,
              "next_cursor": "p2",
              "videos": [
                {
                  "video_id": "dQw4w9WgXcQ",
                  "title": "Modern Compilers",
                  "channel": "CS Talks",
                  "why_hn_likes_it": "Clear walkthrough of SSA form.",
                  "mention_count": 14,
                  "score": 8.5,
                  "area": "Systems",
                  "topics": ["Compilers", "LLVM"],
                  "duration_seconds": 3700
                }
              ]
            }
        """.trimIndent()

        val api = HackerTubeApiClient(
            baseClient = fakeClient { req ->
                capturedUrl = req.url.toString()
                jsonResponse(req, payload)
            },
            config = HackerTubeEndpointConfig(apiBaseUrl = "https://hackertube.org"),
        )

        val result = api.fetchFeed(
            limit = 25,
            offset = 0,
            likedIds = listOf("abc12345678"),
            watchedIds = listOf("xyz98765432"),
            dismissedIds = listOf("bad11112222"),
            topic = "Compilers",
        )
        assertTrue(result.isSuccess)
        assertTrue(capturedUrl.contains("/api/feed"))
        assertTrue(capturedUrl.contains("topic=Compilers"))
        assertTrue(capturedUrl.contains("liked=abc12345678"))
        assertTrue(capturedUrl.contains("watched=xyz98765432"))
        assertTrue(capturedUrl.contains("dismissed=bad11112222"))

        val page = result.getOrThrow()
        assertTrue(page.hasMore)
        assertEquals("p2", page.nextCursor)
        assertEquals(1, page.items.size)
        val item = page.items.first()
        assertEquals(ContentSourceType.HACKERTUBE, item.sourceType)
        assertEquals("Clear walkthrough of SSA form.", item.whyHnLikesIt)
        assertEquals(14, item.mentionCount)
        assertEquals("Systems", item.areaName)
        assertEquals(listOf("Compilers", "LLVM"), item.topicList)
        assertTrue(item.isConfirmedLongForm)
    }

    @Test
    fun fetchBrowseTopics_parsesAreasAndTopicsHierarchy() = runTest {
        val payload = """
            {
              "areas": [
                {
                  "id": "ai",
                  "name": "AI & ML",
                  "topics": [
                    {"id": "transformers", "name": "Transformers", "video_count": 42},
                    "Reinforcement Learning"
                  ]
                }
              ]
            }
        """.trimIndent()

        val api = HackerTubeApiClient(
            baseClient = fakeClient { req -> jsonResponse(req, payload) },
            config = HackerTubeEndpointConfig(apiBaseUrl = "https://hackertube.org"),
        )

        val topics = api.fetchBrowseTopics().getOrThrow()
        assertEquals(2, topics.size)
        assertEquals("AI & ML", topics[0].areaName)
        assertEquals(42, topics[0].videoCount)
        assertEquals("Reinforcement Learning", topics[1].name)
    }

    @Test
    fun fetchFeed_handlesRateLimit429AndHtmlGuard() = runTest {
        var mode = 429
        val api = HackerTubeApiClient(
            baseClient = fakeClient { req ->
                if (mode == 429) {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(429)
                        .message("Too Many Requests")
                        .header("Retry-After", "60")
                        .body("".toResponseBody(null))
                        .build()
                } else {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .header("Content-Type", "text/html")
                        .body("<!DOCTYPE html><html></html>".toResponseBody("text/html".toMediaType()))
                        .build()
                }
            },
            config = HackerTubeEndpointConfig(apiBaseUrl = "https://hackertube.org"),
        )

        val rateLimited = api.fetchList(sort = "recent")
        assertTrue(rateLimited.isFailure)
        val ex = rateLimited.exceptionOrNull() as? HackerTubeRateLimitException
        assertNotNull(ex)
        assertEquals(60L, ex?.retryAfterSeconds)

        mode = 200
        val htmlErr = api.search("kernels")
        assertTrue(htmlErr.isFailure)
    }

    @Test
    fun fetchRelated_returnsEdgesExcludingSelf() = runTest {
        val payload = """
            {"videos":[{"video_id":"abcDEF12345","title":"Self"},{"video_id":"xyzUVW98765","title":"Neighbor","score":0.91}]}
        """.trimIndent()
        val api = HackerTubeApiClient(
            baseClient = fakeClient { req -> jsonResponse(req, payload) },
            config = HackerTubeEndpointConfig(apiBaseUrl = "https://hackertube.org"),
        )
        val (items, edges) = api.fetchRelated("abcDEF12345").getOrThrow()
        assertEquals(2, items.size)
        assertEquals(1, edges.size)
        assertEquals("xyzUVW98765", edges.first().relatedVideoId)
    }
}
