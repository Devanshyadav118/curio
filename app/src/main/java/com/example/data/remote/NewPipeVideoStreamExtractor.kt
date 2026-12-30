package com.example.data.remote

import com.example.model.ExtractedVideoMetadata
import com.example.model.StreamResolution
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException
import org.schabi.newpipe.extractor.exceptions.PaidContentException
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.io.IOException

/**
 * On-demand YouTube stream resolver backed by TeamNewPipe NewPipeExtractor (GPL-3.0-or-later).
 *
 * - Resolves streams ONLY when a user selects a video (never during catalogue import/sync).
 * - Prefers progressive muxed MP4 streams for direct playback & permitted progressive download,
 *   then falls back to HLS/DASH manifests when muxed streams are unavailable.
 * - Maps private, deleted, geo-restricted, age-restricted, and paid videos honestly to
 *   [StreamResolution.Restricted] without attempting any circumvention.
 */
class NewPipeVideoStreamExtractor(
    private val okHttpClient: OkHttpClient,
    private val onMetadataExtracted: (suspend (ExtractedVideoMetadata) -> Unit)? = null,
) : VideoStreamExtractor {

    @Volatile
    private var initialized = false

    private fun ensureInitialized() {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    NewPipe.init(OkHttpNewPipeDownloader(okHttpClient))
                    initialized = true
                }
            }
        }
    }

    override fun supports(canonicalUrl: String): Boolean =
        RssFeedSource.extractYouTubeVideoId(canonicalUrl) != null

    override suspend fun extractStream(canonicalUrl: String): StreamResolution =
        withContext(Dispatchers.IO) {
            if (!supports(canonicalUrl)) {
                return@withContext StreamResolution.ExternalOnly(
                    canonicalUrl = canonicalUrl,
                    reason = "This URL is not supported by the built-in stream extractor.",
                )
            }
            try {
                ensureInitialized()
                val info = StreamInfo.getInfo(ServiceList.YouTube, canonicalUrl)

                // Enrich Room lazily with real metadata omitted from hackertube-data.zip
                val durationMs = info.duration.takeIf { it > 0L }?.times(1000L)
                val viewCount = info.viewCount.takeIf { it >= 0L }
                val thumbUrl = info.thumbnails.maxByOrNull { it.height }?.url
                val desc = info.description?.content?.takeIf { it.isNotBlank() }
                val uploader = info.uploaderName?.takeIf { it.isNotBlank() }
                if (onMetadataExtracted != null && (durationMs != null || viewCount != null || thumbUrl != null)) {
                    try {
                        onMetadataExtracted.invoke(
                            ExtractedVideoMetadata(
                                canonicalUrl = canonicalUrl,
                                durationMs = durationMs,
                                viewCount = viewCount,
                                thumbnailUrl = thumbUrl,
                                description = desc,
                                uploaderName = uploader,
                            ),
                        )
                    } catch (_: Exception) {
                        // Best-effort metadata cache enrichment
                    }
                }

                // 1. Prefer best muxed progressive video+audio stream (<= 1080p for mobile reliability)
                val bestMuxed = info.videoStreams
                    .filter { !it.isVideoOnly && it.content.isNotBlank() }
                    .sortedWith(
                        compareByDescending<org.schabi.newpipe.extractor.stream.VideoStream> {
                            it.height <= 1080
                        }.thenByDescending { it.height }
                            .thenByDescending { it.format?.mimeType?.contains("mp4") == true },
                    )
                    .firstOrNull()

                if (bestMuxed != null) {
                    val url = bestMuxed.content
                    return@withContext StreamResolution.Playable(
                        streamUrl = url,
                        mimeType = bestMuxed.format?.mimeType ?: "video/mp4",
                        expiresAtEpochMs = extractExpiryEpochMs(url),
                    )
                }

                // 2. Fallback to HLS manifest
                val hls = info.hlsUrl?.takeIf { it.isNotBlank() }
                if (hls != null) {
                    return@withContext StreamResolution.Playable(
                        streamUrl = hls,
                        mimeType = "application/x-mpegURL",
                        expiresAtEpochMs = extractExpiryEpochMs(hls),
                    )
                }

                // 3. Fallback to DASH manifest
                val dash = info.dashMpdUrl?.takeIf { it.isNotBlank() }
                if (dash != null) {
                    return@withContext StreamResolution.Playable(
                        streamUrl = dash,
                        mimeType = "application/dash+xml",
                        expiresAtEpochMs = extractExpiryEpochMs(dash),
                    )
                }

                StreamResolution.Unavailable("No playable video stream was returned for this item.")
            } catch (e: AgeRestrictedContentException) {
                StreamResolution.Restricted(canonicalUrl, "This video is age-restricted on YouTube.")
            } catch (e: GeographicRestrictionException) {
                StreamResolution.Restricted(canonicalUrl, "This video is geographically restricted.")
            } catch (e: PrivateContentException) {
                StreamResolution.Restricted(canonicalUrl, "This video is private or requires sign-in.")
            } catch (e: PaidContentException) {
                StreamResolution.Restricted(canonicalUrl, "This video requires paid access on YouTube.")
            } catch (e: ContentNotAvailableException) {
                StreamResolution.Restricted(
                    canonicalUrl,
                    e.message?.takeIf { it.isNotBlank() } ?: "This video is unavailable or deleted.",
                )
            } catch (_: ReCaptchaException) {
                StreamResolution.Unavailable("YouTube temporarily requested verification. Try again later or open externally.")
            } catch (e: IOException) {
                StreamResolution.Unavailable(e.localizedMessage ?: "Network error while resolving video stream.")
            } catch (e: Exception) {
                StreamResolution.Unavailable(e.localizedMessage ?: "Could not extract a playable stream.")
            }
        }

    companion object {
        internal fun extractExpiryEpochMs(url: String): Long? {
            val expireParam = url.toHttpUrlOrNull()?.queryParameter("expire") ?: return null
            val seconds = expireParam.toLongOrNull() ?: return null
            return if (seconds > 0L) seconds * 1000L else null
        }
    }
}
