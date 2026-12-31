package io.github.devanshyadav118.curio.data.remote

data class MediaProbeResult(
    val resolvedUrl: String,
    val httpStatusCode: Int,
    val mimeType: String?,
    val contentLengthBytes: Long?,
    val isSuccessful: Boolean,
)

/**
 * Replaceable service interface for inspecting a remote stream URL off the main thread.
 */
interface MediaProbeService {
    suspend fun probe(url: String): Result<MediaProbeResult>
}
