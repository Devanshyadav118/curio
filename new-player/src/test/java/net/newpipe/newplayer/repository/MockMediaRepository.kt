package net.newpipe.newplayer.repository

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import net.newpipe.newplayer.data.Chapter
import java.net.URL

/**
 * Simple MediaRepository with mock values
 */
class MockMediaRepository : MediaRepository {
    val uriMock: Uri

    init {
        mockkStatic(Uri::class)
        every { Uri.parse(any()) } returns mockk("Uri")
        uriMock = Uri.parse("test/uri")
    }

    override suspend fun getMetaInfo(item: String) = MediaMetadata.Builder().setTitle("Test title").build()

    override suspend fun getMediaItem(item: String) = MediaItem.Builder().setMediaId("item1").build()

    override suspend fun getPreviewThumbnail(item: String, timestampInMs: Long) = null

    override suspend fun getPreviewThumbnailsInfo(item: String) = MediaRepository.PreviewThumbnailsInfo(10, 500)

    override suspend fun getChapters(item: String) = listOf(
        Chapter(0, "chapter1", null),
        Chapter(5000, "chapter2", null),
        Chapter(1000, "chapter3", null),
    )

    override suspend fun getTimestampLink(item: String, timestampInSeconds: Long) =
        URL("https://example.com/link?t=$timestampInSeconds")

    override suspend fun getLink(item: String) = URL("https://example.com/link")
}