package net.newpipe.newplayer.repository

import io.mockk.clearMocks
import io.mockk.coVerify
import io.mockk.spyk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Test
import org.junit.Assert.*
import org.junit.Before
import org.junit.AfterClass
import org.junit.BeforeClass
import org.junit.Ignore
import java.net.URL

@OptIn(ExperimentalCoroutinesApi::class)
class CachingRepositoryTest {
    val mockMediaRepository = spyk(MockMediaRepository())
    val repository = CachingRepository(mockMediaRepository)

    companion object {
        @JvmStatic
        @BeforeClass
        fun init() {
            Dispatchers.setMain(StandardTestDispatcher())
        }

        @JvmStatic
        @AfterClass
        fun reset() {
            Dispatchers.resetMain()
        }
    }

    @Before
    fun resetSpy() {
        clearMocks(mockMediaRepository)
    }

    @Test
    fun getMetaInfo() = runTest {
        val metaInfo = repository.getMetaInfo("item")
        assertEquals("Test title", metaInfo.title)
    }

    @Test
    fun getMetaInfo_callActualRepositoryOnceForSameItem() = runTest {
        repository.getMetaInfo("item")
        repository.getMetaInfo("item")
        repository.getMetaInfo("item")
        coVerify (exactly = 1) { mockMediaRepository.getMetaInfo("item") }
    }

    @Test
    fun getMediaItem_returnsCorrectItem() = runTest {
        val mediaItem = repository.getMediaItem("item")
        assertEquals("item1", mediaItem.mediaId)
    }

    @Test
    fun getMediaItem_callActualRepositoryOnceForSameItem() = runTest {
        repository.getMediaItem("item")
        repository.getMediaItem("item")
        repository.getMediaItem("item")
        coVerify (exactly = 1) { mockMediaRepository.getMediaItem("item") }
    }

    @Test
    fun getPreviewThumbnail() = runTest {
        val previewThumbnail = repository.getPreviewThumbnail("item", 1000)
        assertNull(previewThumbnail)
    }

    @Test
    fun getPreviewThumbnail_callActualRepositoryOnceForSameItem() = runTest {
        repository.getPreviewThumbnail("item", 1000)
        repository.getPreviewThumbnail("item", 1000)
        repository.getPreviewThumbnail("item", 1000)
        coVerify (exactly = 1) { mockMediaRepository.getPreviewThumbnail("item", 1000) }
    }

    @Test
    fun getPreviewThumbnailsInfo() = runTest {
        val previewThumbnailsInfo = repository.getPreviewThumbnailsInfo("item")
        assertEquals(10, previewThumbnailsInfo.count)
        assertEquals(500, previewThumbnailsInfo.distanceInMS)
    }

    @Test
    fun getPreviewThumbnailsInfo_callActualRepositoryOnceForSameItem() = runTest {
        repository.getPreviewThumbnailsInfo("item")
        repository.getPreviewThumbnailsInfo("item")
        repository.getPreviewThumbnailsInfo("item")
        coVerify (exactly = 1) { mockMediaRepository.getPreviewThumbnailsInfo("item") }
    }

    @Test
    fun getChapters_returnsCorrectList() = runTest {
        val chapters = repository.getChapters("item")
        assertEquals(3, chapters.size)
        assertEquals("chapter1", chapters.get(0).chapterTitle)
        assertEquals("chapter2", chapters.get(1).chapterTitle)
        assertEquals("chapter3", chapters.get(2).chapterTitle)
    }

    @Test
    fun getChapters_callActualRepositoryOnceForSameItem() = runTest {
        repository.getChapters("item")
        repository.getChapters("item")
        repository.getChapters("item")
        coVerify (exactly = 1) { mockMediaRepository.getChapters("item") }
    }

    @Test
    fun getTimestampLink() = runTest {
        assertEquals(URL("https://example.com/link?t=0"), repository.getTimestampLink("item", 0))
    }

    @Test
    fun getTimestampLink_callActualRepositoryOnceForSameItem() = runTest {
        repository.getTimestampLink("item", 0)
        repository.getTimestampLink("item", 0)
        repository.getTimestampLink("item", 0)
        coVerify (exactly = 1) { mockMediaRepository.getTimestampLink("item", 0) }
    }

    @Test
    fun getLink() = runTest {
        assertEquals(URL("https://example.com/link"), repository.getLink("item"))
    }

    @Test
    fun getLink_callActualRepositoryOnceForSameItem() = runTest {
        repository.getLink("item")
        repository.getLink("item")
        repository.getLink("item")
        coVerify (exactly = 1) { mockMediaRepository.getLink("item") }
    }

    @Ignore("Test flush function if the job is cancelled using cacheRepoScope and the test is interrupted")
    @Test
    fun flush_flushTheCaches() = runTest {
        repository.getMetaInfo("item")
        repository.getMediaItem("item")
        repository.getPreviewThumbnail("item", 1000)
        repository.getPreviewThumbnailsInfo("item")
        repository.getChapters("item")
        repository.getTimestampLink("item", 0)

        repository.flush()

        repository.getMetaInfo("item")
        repository.getMediaItem("item")
        repository.getPreviewThumbnail("item", 1000)
        repository.getPreviewThumbnailsInfo("item")
        repository.getChapters("item")
        repository.getTimestampLink("item", 0)

        coVerify (exactly = 2) { mockMediaRepository.getMetaInfo("item") }
        coVerify (exactly = 2) { mockMediaRepository.getMediaItem("item") }
        coVerify (exactly = 2) { mockMediaRepository.getPreviewThumbnail("item", 1000) }
        coVerify (exactly = 2) { mockMediaRepository.getPreviewThumbnailsInfo("item") }
        coVerify (exactly = 2) { mockMediaRepository.getChapters("item") }
        coVerify (exactly = 2) { mockMediaRepository.getTimestampLink("item", 0) }
    }
}