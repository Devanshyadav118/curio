package io.github.devanshyadav118.curio.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

class OkHttpMediaProbeService(
    private val client: OkHttpClient,
) : MediaProbeService {

    override suspend fun probe(url: String): Result<MediaProbeResult> = withContext(Dispatchers.IO) {
        val trimmed = url.trim()
        val parsed = trimmed.toHttpUrlOrNull()
            ?: return@withContext Result.failure(IllegalArgumentException("Enter a valid http:// or https:// URL."))

        try {
            val headRequest = Request.Builder()
                .url(parsed)
                .head()
                .header("Accept", "*/*")
                .build()

            client.newCall(headRequest).execute().use { response ->
                // Some CDNs reject HEAD (405/403); fall back to a 1-byte Range GET.
                if (response.code == 405 || response.code == 403 || response.code == 501) {
                    return@withContext probeWithRangeGet(parsed.toString())
                }
                val contentLength = response.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
                val contentType = response.header("Content-Type")?.substringBefore(';')?.trim()
                    ?: inferMimeType(response.request.url.toString())

                Result.success(
                    MediaProbeResult(
                        resolvedUrl = response.request.url.toString(),
                        httpStatusCode = response.code,
                        mimeType = contentType,
                        contentLengthBytes = contentLength,
                        isSuccessful = response.isSuccessful,
                    ),
                )
            }
        } catch (e: IOException) {
            Result.failure(e)
        }
    }

    private fun probeWithRangeGet(url: String): Result<MediaProbeResult> {
        val request = Request.Builder()
            .url(url)
            .get()
            .header("Range", "bytes=0-0")
            .header("Accept", "*/*")
            .build()

        return client.newCall(request).execute().use { response ->
            val contentRangeTotal = response.header("Content-Range")
                ?.substringAfter('/', "")
                ?.toLongOrNull()
                ?.takeIf { it > 0L }
            val contentLength = contentRangeTotal
                ?: response.header("Content-Length")?.toLongOrNull()?.takeIf { it > 1L }
            val contentType = response.header("Content-Type")?.substringBefore(';')?.trim()
                ?: inferMimeType(response.request.url.toString())

            Result.success(
                MediaProbeResult(
                    resolvedUrl = response.request.url.toString(),
                    httpStatusCode = response.code,
                    mimeType = contentType,
                    contentLengthBytes = contentLength,
                    isSuccessful = response.isSuccessful,
                ),
            )
        }
    }

    companion object {
        fun inferMimeType(url: String): String? {
            val clean = url.substringBefore('?').substringBefore('#').lowercase()
            return when {
                clean.endsWith(".m3u8") -> "application/x-mpegURL"
                clean.endsWith(".mpd") -> "application/dash+xml"
                clean.endsWith(".mp4") || clean.endsWith(".m4v") -> "video/mp4"
                clean.endsWith(".webm") -> "video/webm"
                clean.endsWith(".mkv") -> "video/x-matroska"
                else -> null
            }
        }
    }
}
