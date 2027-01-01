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

import io.github.devanshyadav118.curio.data.remote.HackerTubeApiClient
import io.github.devanshyadav118.curio.data.remote.HackerTubeEndpointConfig
import io.github.devanshyadav118.curio.data.remote.HackerTubeRateLimitException
import io.github.devanshyadav118.curio.model.ContentSourceType
import io.github.devanshyadav118.curio.model.HackerTubeFilterState
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun fetchFeed_passesLiveSignalsAndParsesRealSchema() = runTest {
        var capturedUrl = ""
        val payload = """
            [
              {
                "vid": "VMj-3S1tku0",
                "title": "The spelled-out intro to neural networks and backpropagation: building micrograd",
                "channel": "Andrej Karpathy",
                "published": "2022-08-16T22:44:26Z",
                "duration_s": 8752,
                "views": 4375627,
                "why_hn": "HN treats it as the best starting point for understanding backprop.",
                "tags": ["micrograd", "autograd", "neural networks"],
                "categories": [
                  {
                    "id": "machine-learning",
                    "name": "Machine learning & deep learning",
                    "area": "ai-data",
                    "area_name": "AI, Machine Learning & Data"
                  }
                ],
                "hn": {
                  "mentions": 18,
                  "recommenders": 15,
                  "last_rec": "2026-07"
                },
                "score": 19.5
              }
            ]
        """.trimIndent()

        val api = HackerTubeApiClient(
            baseClient = fakeClient { req ->
                capturedUrl = req.url.toString()
                jsonResponse(req, payload)
            },
            config = HackerTubeEndpointConfig(apiBaseUrl = "https://hackertube.org"),
        )

        val result = api.fetchFeed(
            limit = 36,
            offset = 0,
            likedIds = listOf("abc12345678"),
            watchedIds = listOf("xyz98765432"),
            dismissedIds = listOf("bad11112222"),
        )
        assertTrue(result.isSuccess)
        assertTrue(capturedUrl.contains("/api/feed"))
        assertTrue(capturedUrl.contains("n=36"))
        assertTrue(capturedUrl.contains("like=abc12345678"))
        assertTrue(capturedUrl.contains("seen=xyz98765432"))
        assertTrue(capturedUrl.contains("dislike=bad11112222"))

        val page = result.getOrThrow()
        assertEquals(1, page.items.size)
        val item = page.items.first()
        assertEquals("VMj-3S1tku0", item.id)
        assertEquals(ContentSourceType.HACKERTUBE, item.sourceType)
        assertEquals("HN treats it as the best starting point for understanding backprop.", item.whyHnLikesIt)
        assertEquals(18, item.mentionCount)
        assertEquals("AI, Machine Learning & Data", item.areaName)
        assertEquals("Machine learning & deep learning", item.category)
        assertTrue(item.topicList.contains("micrograd"))
        assertTrue(item.topicList.contains("Machine learning & deep learning"))
        assertEquals(listOf("machine-learning"), page.categoryIdsByItemId["VMj-3S1tku0"])
        assertEquals(8_752_000L, item.durationMs)
        assertTrue(item.isConfirmedLongForm)
        assertNotNull(item.publishedAtEpochMs)
        assertNotNull(item.lastMentionedAtEpochMs)
    }

    @Test
    fun fetchBrowseTopics_parsesLiveAreasWithCategoriesArray() = runTest {
        val payload = """
            [
              {
                "id": "ai-data",
                "name": "AI, Machine Learning & Data",
                "count": 718,
                "categories": [
                  {"id": "machine-learning", "name": "Machine learning & deep learning", "count": 210},
                  {"id": "llms", "name": "LLMs & transformers", "count": 180}
                ]
              }
            ]
        """.trimIndent()

        val api = HackerTubeApiClient(
            baseClient = fakeClient { req -> jsonResponse(req, payload) },
            config = HackerTubeEndpointConfig(apiBaseUrl = "https://hackertube.org"),
        )

        val topics = api.fetchBrowseTopics().getOrThrow()
        assertEquals(2, topics.size)
        assertEquals("machine-learning", topics[0].id)
        assertEquals("ai-data", topics[0].areaId)
        assertEquals("AI, Machine Learning & Data", topics[0].areaName)
        assertEquals(210, topics[0].videoCount)
        assertEquals("LLMs & transformers", topics[1].name)
    }

    @Test
    fun fetchList_sendsExactHackerTubeQueryParams() = runTest {
        var capturedUrl = ""
        val api = HackerTubeApiClient(
            baseClient = fakeClient { req ->
                capturedUrl = req.url.toString()
                jsonResponse(req, "[]")
            },
            config = HackerTubeEndpointConfig(apiBaseUrl = "https://hackertube.org"),
        )
        api.fetchList(
            catId = "machine-learning",
            filters = HackerTubeFilterState(
                date = "2020s",
                type = "lecture",
                duration = "xlong",
                gemsOnly = true,
                evergreenOnly = true,
                sort = "recent",
            ),
            limit = 40,
            offset = 0,
        ).getOrThrow()

        assertTrue(capturedUrl.contains("cat=machine-learning"))
        assertTrue(capturedUrl.contains("date=2020s"))
        assertTrue(capturedUrl.contains("type=lecture"))
        assertTrue(capturedUrl.contains("dur=xlong"))
        assertTrue(capturedUrl.contains("gems=1"))
        assertTrue(capturedUrl.contains("evergreen=1"))
        assertTrue(capturedUrl.contains("sort=recent"))
        assertTrue(capturedUrl.contains("n=40"))
    }

    @Test
    fun fetchVideoDetail_usesVidParamAndParsesComments() = runTest {
        var capturedUrl = ""
        val payload = """
            {
              "video": {"vid": "fNk_zzaMoSs", "title": "Vectors", "channel": "3Blue1Brown", "duration_s": 592},
              "comments": [
                {"id": 18679785, "author": "alice", "ym": "2018-12", "stance": "strong_rec", "text": "Watch [VIDEO] now."}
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

        val detail = api.fetchVideoDetail("fNk_zzaMoSs").getOrThrow()
        assertTrue(capturedUrl.contains("vid=fNk_zzaMoSs"))
        assertEquals("Vectors", detail.item?.title)
        assertEquals(1, detail.mentions.size)
        assertEquals("alice", detail.mentions.first().author)
        assertEquals("strong_rec", detail.mentions.first().stance)
        assertEquals("https://news.ycombinator.com/item?id=18679785", detail.mentions.first().hnUrl)
        assertNotNull(detail.mentions.first().mentionedAtEpochMs)
    }

    @Test
    fun fetchPlaylistsAndStats_parseLiveResponses() = runTest {
        val playlistsPayload = """
            [
              {
                "slug": "hn-canon",
                "title": "The HN canon",
                "pitch": "Ten essential talks.",
                "tier": "start",
                "minutes": 392,
                "count": 10,
                "cover": ["jbkSRLYSojo", "fNk_zzaMoSs"]
              }
            ]
        """.trimIndent()
        val statsPayload = """
            {"videos": 6454, "comments": 39834, "recommenders": 15041, "first_year": "2007", "last_year": "2026", "areas": 16, "categories": 150}
        """.trimIndent()

        val api = HackerTubeApiClient(
            baseClient = fakeClient { req ->
                if (req.url.encodedPath.endsWith("/playlists")) {
                    jsonResponse(req, playlistsPayload)
                } else {
                    jsonResponse(req, statsPayload)
                }
            },
            config = HackerTubeEndpointConfig(apiBaseUrl = "https://hackertube.org"),
        )

        val pls = api.fetchPlaylists().getOrThrow()
        assertEquals(1, pls.size)
        assertEquals("hn-canon", pls.first().slug)
        assertEquals("start", pls.first().tier)
        assertEquals(392, pls.first().minutes)

        val stats = api.fetchStats().getOrThrow()
        assertEquals(6454, stats.videos)
        assertEquals(39834, stats.comments)
        assertEquals(16, stats.areas)
        assertEquals(150, stats.categories)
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

        val rateLimited = api.fetchList(filters = HackerTubeFilterState(sort = "recent"))
        assertTrue(rateLimited.isFailure)
        val ex = rateLimited.exceptionOrNull() as? HackerTubeRateLimitException
        assertNotNull(ex)
        assertEquals(60L, ex?.retryAfterSeconds)

        mode = 200
        val htmlErr = api.search("kernels")
        assertTrue(htmlErr.isFailure)
    }

    @Test
    fun fetchRelated_usesVidParamAndReturnsEdgesExcludingSelf() = runTest {
        var capturedUrl = ""
        val payload = """
            [{"vid":"abcDEF12345","title":"Self"},{"vid":"xyzUVW98765","title":"Neighbor","score":0.91}]
        """.trimIndent()
        val api = HackerTubeApiClient(
            baseClient = fakeClient { req ->
                capturedUrl = req.url.toString()
                jsonResponse(req, payload)
            },
            config = HackerTubeEndpointConfig(apiBaseUrl = "https://hackertube.org"),
        )
        val (items, edges) = api.fetchRelated("abcDEF12345").getOrThrow()
        assertTrue(capturedUrl.contains("vid=abcDEF12345"))
        assertEquals(2, items.size)
        assertEquals(1, edges.size)
        assertEquals("xyzUVW98765", edges.first().relatedVideoId)
    }

    @Test
    fun fetchFeed_sendsSeedAndComputesHasMoreAndRichFields() = runTest {
        var capturedUrl = ""
        val twoItemsPayload = """
            [
              {
                "vid": "abcDEF12345",
                "title": "Talk One",
                "channel": "Chan",
                "reason": "Because you liked Systems",
                "content_type": "lecture",
                "level": "intermediate",
                "shelf_life": "evergreen",
                "quote": "A classic lecture.",
                "likes": 4200,
                "hn": {"mentions": 7, "recommenders": 6, "first": "2019", "last": "2026", "last_rec": "2026-04"}
              },
              {"vid": "xyzUVW98765", "title": "Talk Two", "channel": "Chan 2"}
            ]
        """.trimIndent()
        val api = HackerTubeApiClient(
            baseClient = fakeClient { req ->
                capturedUrl = req.url.toString()
                jsonResponse(req, twoItemsPayload)
            },
            config = HackerTubeEndpointConfig(apiBaseUrl = "https://hackertube.org"),
        )

        val fullBatch = api.fetchFeed(limit = 2, offset = 0, seed = 4242).getOrThrow()
        assertTrue(capturedUrl.contains("seed=4242"))
        assertTrue(capturedUrl.contains("offset=0"))
        assertTrue(fullBatch.hasMore)
        val rich = fullBatch.items.first()
        assertEquals("Because you liked Systems", rich.reason)
        assertEquals("lecture", rich.contentTypeLabel)
        assertEquals("intermediate", rich.level)
        assertEquals("evergreen", rich.shelfLife)
        assertEquals("A classic lecture.", rich.quoteText)
        assertEquals(4200L, rich.likesCount)
        assertEquals(6, rich.recommendersCount)
        assertEquals("2019", rich.firstRecYear)
        assertEquals("2026", rich.lastRecYear)

        val partialBatch = api.fetchFeed(limit = 3, offset = 2, seed = 4242).getOrThrow()
        assertFalse(partialBatch.hasMore)
    }

    @Test
    fun fetchExportManifest_parsesCountsAndZipBytes() = runTest {
        val manifestPayload = """
            {"name":"hackertube-data.zip","generated":"2026-08-01T12:00:00Z","videos":6454,"mentions":39834,"zip_bytes":18664652}
        """.trimIndent()
        val api = HackerTubeApiClient(
            baseClient = fakeClient { req -> jsonResponse(req, manifestPayload) },
            config = HackerTubeEndpointConfig(apiBaseUrl = "https://hackertube.org"),
        )
        val manifest = api.fetchExportManifest().getOrThrow()
        assertEquals("hackertube-data.zip", manifest.name)
        assertEquals("2026-08-01T12:00:00Z", manifest.generated)
        assertEquals(6454, manifest.videos)
        assertEquals(39834, manifest.mentions)
        assertEquals(18_664_652L, manifest.zipBytes)
    }

    @Test
    fun search_neverSetsHasMoreEvenWhenThirtyReturned() = runTest {
        val itemsJson = (1..30).joinToString(",") { i ->
            val vid = "id_${i.toString().padStart(8, '0')}"
            """{"vid":"$vid","title":"Search Hit $i","channel":"Ch","via_topic":"systems"}"""
        }
        val api = HackerTubeApiClient(
            baseClient = fakeClient { req -> jsonResponse(req, """{"results":[$itemsJson],"weak":true}""") },
            config = HackerTubeEndpointConfig(apiBaseUrl = "https://hackertube.org"),
        )
        val page = api.search("kernels").getOrThrow()
        assertEquals(30, page.items.size)
        assertTrue(page.weak)
        assertFalse(page.hasMore)
        assertEquals("systems", page.items.first().viaTopic)
    }
}
