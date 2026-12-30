package net.newpipe.newplayer.repository;

import io.mockk.clearMocks
import io.mockk.coVerify
import io.mockk.spyk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PrefetchingRepositoryTest {
    // Prefetches run in the background. Running them on the test scheduler lets the tests wait
    // for them with advanceUntilIdle() instead of racing against Dispatchers.IO.
    val testScope = TestScope()
    val requestScope = CoroutineScope(StandardTestDispatcher(testScope.testScheduler))
    val mockMediaRepository = spyk(MockMediaRepository())
    val cachingRepository = spyk(CachingRepository(mockMediaRepository, requestScope))
    val repository = PrefetchingRepository(cachingRepository, requestScope = requestScope)

    @Before
    fun clean() {
        clearMocks(mockMediaRepository)
        clearMocks(cachingRepository)
        repository.reset()
    }

    @Test
    fun getMetaInfo() = testScope.runTest {
        val metaInfo = repository.getMetaInfo("item")
        assertEquals("Test title", metaInfo.title)
    }

    @Test
    fun getMetaInfo_prefetchAllItemData() = testScope.runTest {
        repository.getMetaInfo("item")

        advanceUntilIdle()

        // The direct request and the prefetch request for the same item are coalesced by the
        // CachingRepository's request de-duplication, so the underlying repository is only hit once.
        coVerify (exactly = 1) { mockMediaRepository.getMetaInfo("item") }
        coVerify (exactly = 1) { mockMediaRepository.getMediaItem("item") }
        coVerify (exactly = 1) { mockMediaRepository.getPreviewThumbnailsInfo("item") }
        coVerify (exactly = 1) { mockMediaRepository.getChapters("item") }
    }

    @Test
    fun getMediaItem_returnsCorrectItem() = testScope.runTest {
        val mediaItem = repository.getMediaItem("item")
        assertEquals("item1", mediaItem.mediaId)
    }

    @Test
    fun getMediaItem_prefetchAllItemData() = testScope.runTest {
        repository.getMediaItem("item")

        advanceUntilIdle()
        coVerify (exactly = 1) { mockMediaRepository.getMetaInfo("item") }
        // Direct + prefetch request for the same item are coalesced -> underlying repo hit once.
        coVerify (exactly = 1) { mockMediaRepository.getMediaItem("item") }
        coVerify (exactly = 1) { mockMediaRepository.getPreviewThumbnailsInfo("item") }
        coVerify (exactly = 1) { mockMediaRepository.getChapters("item") }
    }

    @Test
    fun getPreviewThumbnail() = testScope.runTest {
        val previewThumbnail = repository.getPreviewThumbnail("item", 1000)
        assertNull(previewThumbnail)
    }

    @Test
    fun getPreviewThumbnail_prefetchAllItemData() = testScope.runTest {
        repository.getPreviewThumbnail("item", 1000)

        advanceUntilIdle()
        coVerify (exactly = 1) { mockMediaRepository.getMetaInfo("item") }
        coVerify (exactly = 1) { mockMediaRepository.getMediaItem("item") }
        // getPreviewThumbnailsInfo is requested both by the prefetch and internally while resolving
        // the thumbnail; request de-duplication coalesces these into a single underlying call.
        coVerify (exactly = 1) { mockMediaRepository.getPreviewThumbnailsInfo("item") }
        coVerify (exactly = 1) { mockMediaRepository.getChapters("item") }
        coVerify (exactly = 1) { mockMediaRepository.getPreviewThumbnail("item",1000) }
    }

    @Test
    fun getPreviewThumbnailsInfo() = testScope.runTest {
        val previewThumbnailsInfo = repository.getPreviewThumbnailsInfo("item")
        assertEquals(10, previewThumbnailsInfo.count)
        assertEquals(500, previewThumbnailsInfo.distanceInMS)
    }

    @Test
    fun getPreviewThumbnailsInfo_prefetchAllItemData() = testScope.runTest {
        repository.getPreviewThumbnailsInfo("item")

        advanceUntilIdle()
        coVerify (exactly = 1) { mockMediaRepository.getMetaInfo("item") }
        coVerify (exactly = 1) { mockMediaRepository.getMediaItem("item") }
        // Direct + prefetch request for the same item are coalesced -> underlying repo hit once.
        coVerify (exactly = 1) { mockMediaRepository.getPreviewThumbnailsInfo("item") }
        coVerify (exactly = 1) { mockMediaRepository.getChapters("item") }
    }

    @Test
    fun getChapters_returnsCorrectList() = testScope.runTest {
        val chapters = repository.getChapters("item")
        assertEquals(3, chapters.size)
        assertEquals("chapter1", chapters.get(0).chapterTitle)
        assertEquals("chapter2", chapters.get(1).chapterTitle)
        assertEquals("chapter3", chapters.get(2).chapterTitle)
    }

    @Test
    fun getChapters_prefetchAllItemData() = testScope.runTest {
        repository.getChapters("item")

        advanceUntilIdle()
        coVerify (exactly = 1) { mockMediaRepository.getMetaInfo("item") }
        coVerify (exactly = 1) { mockMediaRepository.getMediaItem("item") }
        coVerify (exactly = 1) { mockMediaRepository.getPreviewThumbnailsInfo("item") }
        // Direct + prefetch request for the same item are coalesced -> underlying repo hit once.
        coVerify (exactly = 1) { mockMediaRepository.getChapters("item") }
    }

    @Test
    fun prefetch_prefetchInformationOfNewItem() = testScope.runTest {
        repository.prefetch("item")
        advanceUntilIdle()

        coVerify (exactly = 1) { mockMediaRepository.getMetaInfo("item") }
        coVerify (exactly = 1) { mockMediaRepository.getMediaItem("item") }
        coVerify (exactly = 1) { mockMediaRepository.getPreviewThumbnailsInfo("item") }
        coVerify (exactly = 1) { mockMediaRepository.getChapters("item") }
    }

    @Test
    fun prefetch_notPrefetchInformationOfAlreadySeenItem() = testScope.runTest {
        repository.getMetaInfo("item")
        advanceUntilIdle()
        clearMocks(cachingRepository)
        repository.prefetch("item")

        advanceUntilIdle()
        coVerify (exactly = 0) { cachingRepository.getMetaInfo("item") }
        coVerify (exactly = 0) { cachingRepository.getMediaItem("item") }
        coVerify (exactly = 0) { cachingRepository.getPreviewThumbnailsInfo("item") }
        coVerify (exactly = 0) { cachingRepository.getChapters("item") }
    }

    @Test
    fun reset_resetAlreadySeenItemsInfo() = testScope.runTest {
        repository.getMetaInfo("item")
        repository.reset()
        repository.getMetaInfo("item")
        repository.reset()
        repository.getMetaInfo("item")
        repository.reset()
        advanceUntilIdle()

        coVerify (exactly = 6) { cachingRepository.getMetaInfo("item") }
        coVerify (exactly = 3) { cachingRepository.getMediaItem("item") }
        coVerify (exactly = 3) { cachingRepository.getPreviewThumbnailsInfo("item") }
        coVerify (exactly = 3) { cachingRepository.getChapters("item") }
    }

}
