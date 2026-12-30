package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.remote.BuiltInSources
import com.example.data.remote.HackerTubeZipImporter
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
}
