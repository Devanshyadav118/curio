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
import io.github.devanshyadav118.curio.data.local.AppDatabase
import io.github.devanshyadav118.curio.data.remote.BuiltInSources
import io.github.devanshyadav118.curio.data.remote.HackerTubeZipImporter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
class HackerTubeZipImporterTest {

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

    private fun buildSampleZip(file: File, extraVideoTitle: String = "Kernel Internals") {
        ZipOutputStream(FileOutputStream(file)).use { zos ->
            zos.putNextEntry(ZipEntry("taxonomy.json"))
            zos.write(
                """
                {"areas":[{"id":"systems","name":"Systems","topics":[{"id":"os","name":"Operating Systems"}]}]}
                """.trimIndent().toByteArray(Charsets.UTF_8),
            )
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("videos.jsonl"))
            zos.write(
                """
                {"video_id":"dQw4w9WgXcQ","title":"$extraVideoTitle","channel":"SysLab","why_hn_likes_it":"Concise scheduler deep dive","topics":["Operating Systems"],"area":"Systems"}
                {broken json line should be skipped
                {"video_id":"9bZkp7q19f0","title":"Database Storage Engines","channel":"DBConf","topics":["Operating Systems"]}
                """.trimIndent().toByteArray(Charsets.UTF_8),
            )
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("mentions.jsonl"))
            zos.write(
                """
                {"id":"123456","video_id":"dQw4w9WgXcQ","stance":"endorsement","quote":"Best scheduler lecture","author":"hn_user","created_at":"2025-05-01T12:00:00Z"}
                """.trimIndent().toByteArray(Charsets.UTF_8),
            )
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("related.jsonl"))
            zos.write(
                """
                {"video_id":"dQw4w9WgXcQ","related":["9bZkp7q19f0"]}
                """.trimIndent().toByteArray(Charsets.UTF_8),
            )
            zos.closeEntry()
        }
    }

    @Test
    fun importZipFile_importsCatalogueSkipsMalformedAndPreservesUserStateOnReimport() = runTest {
        val zipFile = File.createTempFile("hackertube_test", ".zip", context.cacheDir)
        try {
            buildSampleZip(zipFile, extraVideoTitle = "Kernel Internals v1")
            val importer = HackerTubeZipImporter(
                context = context,
                baseClient = OkHttpClient(),
                contentDao = db.contentDao(),
                hackerTubeDao = db.hackerTubeDao(),
            )

            val first = importer.importZipFile(zipFile, BuiltInSources.HACKERTUBE_SOURCE_ID)
            assertEquals(2, first.videosImported)
            assertEquals(2, first.newlyAddedVideos)
            assertEquals(1, first.topicsImported)
            assertEquals(1, first.mentionsImported)
            assertEquals(1, first.relatedImported)

            val mentions = db.hackerTubeDao().observeMentionsForVideo("dQw4w9WgXcQ").first()
            assertEquals(1, mentions.size)
            assertEquals("Best scheduler lecture", mentions.first().quote)
            assertEquals("https://news.ycombinator.com/item?id=123456", mentions.first().hnUrl)

            // Mark user state before re-importing an updated zip
            db.contentDao().updateFavorite("dQw4w9WgXcQ", true)
            db.contentDao().updateWatchLater("dQw4w9WgXcQ", true)
            db.contentDao().updateDismissed("9bZkp7q19f0", true)

            buildSampleZip(zipFile, extraVideoTitle = "Kernel Internals v2")
            val second = importer.importZipFile(zipFile, BuiltInSources.HACKERTUBE_SOURCE_ID)
            assertEquals(2, second.videosImported)
            assertEquals(0, second.newlyAddedVideos)

            val updated = db.contentDao().getById("dQw4w9WgXcQ")
            assertEquals("Kernel Internals v2", updated?.title)
            assertTrue(updated?.isFavorite == true)
            assertTrue(updated?.inWatchLater == true)

            val dismissed = db.contentDao().getById("9bZkp7q19f0")
            assertTrue(dismissed?.isDismissed == true)

            val state = db.hackerTubeDao().getImportState(BuiltInSources.HACKERTUBE_SOURCE_ID)
            assertEquals("completed", state?.status)
            assertEquals(100, state?.progressPercent)
        } finally {
            zipFile.delete()
        }
    }

    @Test
    fun importZipFile_parsesOfficialHackerTubeDataZipSchema() = runTest {
        val zipFile = File.createTempFile("hackertube_official", ".zip", context.cacheDir)
        try {
            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                zos.putNextEntry(ZipEntry("hackertube-data/taxonomy.json"))
                zos.write(
                    """
                    {"version":"405edcef","areas":[{"id":"ai-data","name":"AI, Machine Learning & Data","categories":[{"id":"machine-learning","name":"Machine learning & deep learning","description":"Neural nets"}]}]}
                    """.trimIndent().toByteArray(Charsets.UTF_8),
                )
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("hackertube-data/videos.jsonl"))
                zos.write(
                    """
                    {"vid":"VMj-3S1tku0","url":"https://www.youtube.com/watch?v=VMj-3S1tku0","title":"Building micrograd","channel":"Andrej Karpathy","why_hn":"Best backprop intro","tags":["micrograd","python"],"categories":[{"id":"machine-learning","name":"Machine learning & deep learning","area":"ai-data","area_name":"AI, Machine Learning & Data"}],"hn":{"mentions":18,"recommenders":15,"last_year":2026},"score":19.0}
                    {"vid":"fNk_zzaMoSs","url":"https://www.youtube.com/watch?v=fNk_zzaMoSs","title":"Vectors","channel":"3Blue1Brown","categories":[{"id":"machine-learning","name":"Machine learning & deep learning","area":"ai-data","area_name":"AI, Machine Learning & Data"}],"score":25.0}
                    """.trimIndent().toByteArray(Charsets.UTF_8),
                )
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("hackertube-data/mentions.jsonl"))
                zos.write(
                    """
                    {"hn_comment_id":18314069,"hn_url":"https://news.ycombinator.com/item?id=18314069","vid":"VMj-3S1tku0","author":"Pyxl101","month":"2023-05","stance":"strong_rec","quote":"Made backprop click","text":"Watch [VIDEO]"}
                    """.trimIndent().toByteArray(Charsets.UTF_8),
                )
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("hackertube-data/related.jsonl"))
                zos.write(
                    """
                    {"vid":"VMj-3S1tku0","related":[{"vid":"fNk_zzaMoSs","shared_recommenders":3}]}
                    """.trimIndent().toByteArray(Charsets.UTF_8),
                )
                zos.closeEntry()
            }

            val importer = HackerTubeZipImporter(
                context = context,
                baseClient = OkHttpClient(),
                contentDao = db.contentDao(),
                hackerTubeDao = db.hackerTubeDao(),
            )
            val result = importer.importZipFile(zipFile, BuiltInSources.HACKERTUBE_SOURCE_ID)
            assertEquals(2, result.videosImported)
            assertEquals(1, result.topicsImported)
            assertEquals(1, result.mentionsImported)
            assertEquals(1, result.relatedImported)

            val topicVideos = db.hackerTubeDao().getVideosForTopic("machine-learning")
            assertEquals(2, topicVideos.size)
            val areaVideos = db.hackerTubeDao().getVideosForArea("AI, Machine Learning & Data")
            assertEquals(2, areaVideos.size)
            val related = db.hackerTubeDao().getRelatedItems("VMj-3S1tku0", "VMj-3S1tku0")
            assertEquals(1, related.size)
            assertEquals("fNk_zzaMoSs", related.first().id)
            val mentions = db.hackerTubeDao().getMentionsForVideo("VMj-3S1tku0")
            assertEquals(1, mentions.size)
            assertEquals("18314069", mentions.first().id)
            assertEquals("strong_rec", mentions.first().stance)
        } finally {
            zipFile.delete()
        }
    }
}
