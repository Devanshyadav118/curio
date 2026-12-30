package com.example.data.remote

import com.example.model.ExtractedChapter
import com.example.model.ExtractedStream
import com.example.model.ExtractedSubtitle
import com.example.model.ExtractedVideoMetadata
import com.example.model.ResolvedStreamBundle
import com.example.model.StreamBundle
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
 * - Preserves DASH MPD, HLS, separate adaptive video-only/audio-only pairs, muxed MP4 fallback,
 *   subtitle tracks, and chapter segments for NewPlayer's MediaRepository.
 * - Maps private, deleted, geo-restricted, age-restricted, and paid videos honestly without
 *   attempting any circumvention.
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

    override suspend fun extractStreamBundle(canonicalUrl: String): ResolvedStreamBundle =
        withContext(Dispatchers.IO) {
            if (!supports(canonicalUrl)) {
                return@withContext ResolvedStreamBundle.ExternalOnly(
                    canonicalUrl = canonicalUrl,
                    reason = "This URL is not supported by the built-in stream extractor.",
                )
            }
            try {
                ensureInitialized()
                val info = StreamInfo.getInfo(ServiceList.YouTube, canonicalUrl)

                val durationMs = info.duration.takeIf { it > 0L }?.times(1000L)
                val viewCount = info.viewCount.takeIf { it >= 0L }
                val thumbUrl = info.thumbnails.maxByOrNull { it.height }?.url
                val desc = info.description?.content?.takeIf { it.isNotBlank() }
                val uploader = info.uploaderName?.takeIf { it.isNotBlank() }
                val title = info.name?.takeIf { it.isNotBlank() }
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

                val dashUrl = info.dashMpdUrl?.takeIf { it.isNotBlank() }
                val hlsUrl = info.hlsUrl?.takeIf { it.isNotBlank() }

                val bestMuxed = info.videoStreams
                    .filter { !it.isVideoOnly() && it.content.isNotBlank() }
                    .sortedWith(
                        compareByDescending<org.schabi.newpipe.extractor.stream.VideoStream> {
                            it.height <= 1080
                        }.thenByDescending { it.height }
                            .thenByDescending { it.format?.mimeType?.contains("mp4") == true },
                    )
                    .firstOrNull()
                    ?.let {
                        ExtractedStream(
                            url = it.content,
                            mimeType = it.format?.mimeType ?: "video/mp4",
                            height = it.height.takeIf { h -> h > 0 },
                            bitrate = it.bitrate.takeIf { b -> b > 0 },
                            isVideoOnly = false,
                        )
                    }

                val bestVideoOnly = info.videoOnlyStreams
                    .filter { it.content.isNotBlank() }
                    .sortedWith(
                        compareByDescending<org.schabi.newpipe.extractor.stream.VideoStream> {
                            it.height <= 1080
                        }.thenByDescending { it.height }
                            .thenByDescending { it.format?.mimeType?.contains("mp4") == true }
                            .thenByDescending { it.bitrate },
                    )
                    .firstOrNull()
                    ?.let {
                        ExtractedStream(
                            url = it.content,
                            mimeType = it.format?.mimeType ?: "video/mp4",
                            height = it.height.takeIf { h -> h > 0 },
                            bitrate = it.bitrate.takeIf { b -> b > 0 },
                            isVideoOnly = true,
                        )
                    }

                val bestAudioOnly = info.audioStreams
                    .filter { it.content.isNotBlank() }
                    .sortedWith(
                        compareByDescending<org.schabi.newpipe.extractor.stream.AudioStream> {
                            it.format?.mimeType?.contains("mp4") == true ||
                                it.format?.mimeType?.contains("m4a") == true
                        }.thenByDescending { it.averageBitrate.takeIf { b -> b > 0 } ?: it.bitrate },
                    )
                    .firstOrNull()
                    ?.let {
                        ExtractedStream(
                            url = it.content,
                            mimeType = it.format?.mimeType ?: "audio/mp4",
                            bitrate = (it.averageBitrate.takeIf { b -> b > 0 } ?: it.bitrate).takeIf { b -> b > 0 },
                            isVideoOnly = false,
                        )
                    }

                val subtitles = info.subtitles
                    .filter { it.content.isNotBlank() }
                    .map { sub ->
                        val mime = mapSubtitleMimeType(sub.extension, sub.format?.mimeType)
                        val label = buildString {
                            append(sub.displayLanguageName ?: sub.name ?: sub.languageTag ?: "Subtitles")
                            if (sub.isAutoGenerated) append(" (auto)")
                        }
                        ExtractedSubtitle(
                            url = sub.content,
                            mimeType = mime,
                            language = sub.languageTag?.takeIf { it.isNotBlank() },
                            label = label,
                        )
                    }

                val chapters = info.streamSegments
                    .sortedBy { it.startTimeSeconds }
                    .map { seg ->
                        ExtractedChapter(
                            startMs = seg.startTimeSeconds.toLong().coerceAtLeast(0L) * 1000L,
                            title = seg.title?.takeIf { it.isNotBlank() },
                            thumbnailUrl = seg.previewUrl?.takeIf { it.isNotBlank() },
                        )
                    }

                val earliestExpiry = listOfNotNull(
                    dashUrl?.let(::extractExpiryEpochMs),
                    hlsUrl?.let(::extractExpiryEpochMs),
                    bestMuxed?.url?.let(::extractExpiryEpochMs),
                    bestVideoOnly?.url?.let(::extractExpiryEpochMs),
                    bestAudioOnly?.url?.let(::extractExpiryEpochMs),
                ).minOrNull()

                val bundle = StreamBundle(
                    canonicalUrl = canonicalUrl,
                    title = title,
                    creator = uploader,
                    thumbnailUrl = thumbUrl,
                    durationMs = durationMs,
                    dashMpdUrl = dashUrl,
                    hlsUrl = hlsUrl,
                    videoOnlyStream = bestVideoOnly,
                    audioOnlyStream = bestAudioOnly,
                    muxedStream = bestMuxed,
                    subtitles = subtitles,
                    chapters = chapters,
                    expiresAtEpochMs = earliestExpiry,
                )

                if (!bundle.hasAnyPlayableSource) {
                    return@withContext ResolvedStreamBundle.Unavailable(
                        "No playable video stream was returned for this item.",
                    )
                }

                ResolvedStreamBundle.Success(bundle)
            } catch (_: AgeRestrictedContentException) {
                ResolvedStreamBundle.Restricted(canonicalUrl, "This video is age-restricted on YouTube.")
            } catch (_: GeographicRestrictionException) {
                ResolvedStreamBundle.Restricted(canonicalUrl, "This video is geographically restricted.")
            } catch (_: PrivateContentException) {
                ResolvedStreamBundle.Restricted(canonicalUrl, "This video is private or requires sign-in.")
            } catch (_: PaidContentException) {
                ResolvedStreamBundle.Restricted(canonicalUrl, "This video requires paid access on YouTube.")
            } catch (e: ContentNotAvailableException) {
                ResolvedStreamBundle.Restricted(
                    canonicalUrl,
                    e.message?.takeIf { it.isNotBlank() } ?: "This video is unavailable or deleted.",
                )
            } catch (_: ReCaptchaException) {
                ResolvedStreamBundle.Unavailable("YouTube temporarily requested verification. Try again later or open externally.")
            } catch (e: IOException) {
                ResolvedStreamBundle.Unavailable(e.localizedMessage ?: "Network error while resolving video stream.")
            } catch (e: Exception) {
                ResolvedStreamBundle.Unavailable(e.localizedMessage ?: "Could not extract a playable stream.")
            }
        }

    override suspend fun extractStream(canonicalUrl: String): StreamResolution {
        return when (val result = extractStreamBundle(canonicalUrl)) {
            is ResolvedStreamBundle.Success -> {
                val b = result.bundle
                // Keep progressive muxed preference for legacy single-URL callers (e.g. progressive downloads)
                val chosenUrl = b.muxedStream?.url
                    ?: b.hlsUrl
                    ?: b.dashMpdUrl
                    ?: b.videoOnlyStream?.url
                    ?: return StreamResolution.Unavailable("No playable video stream was returned for this item.")
                val chosenMime = when {
                    b.muxedStream != null -> b.muxedStream.mimeType
                    b.hlsUrl != null -> "application/x-mpegURL"
                    b.dashMpdUrl != null -> "application/dash+xml"
                    else -> b.videoOnlyStream?.mimeType
                }
                StreamResolution.Playable(
                    streamUrl = chosenUrl,
                    mimeType = chosenMime,
                    expiresAtEpochMs = extractExpiryEpochMs(chosenUrl) ?: b.expiresAtEpochMs,
                )
            }
            is ResolvedStreamBundle.ExternalOnly -> StreamResolution.ExternalOnly(result.canonicalUrl, result.reason)
            is ResolvedStreamBundle.Restricted -> StreamResolution.Restricted(result.canonicalUrl, result.reason)
            is ResolvedStreamBundle.Unavailable -> StreamResolution.Unavailable(result.reason)
        }
    }

    companion object {
        internal fun extractExpiryEpochMs(url: String): Long? {
            val expireParam = url.toHttpUrlOrNull()?.queryParameter("expire") ?: return null
            val seconds = expireParam.toLongOrNull() ?: return null
            return if (seconds > 0L) seconds * 1000L else null
        }

        internal fun mapSubtitleMimeType(extension: String?, rawMime: String?): String {
            val ext = extension?.lowercase().orEmpty()
            val mime = rawMime?.lowercase().orEmpty()
            return when {
                mime.contains("ttml") || ext == "ttml" -> "application/ttml+xml"
                mime.contains("vtt") || ext == "vtt" -> "text/vtt"
                mime.contains("subrip") || ext == "srt" -> "application/x-subrip"
                !rawMime.isNullOrBlank() -> rawMime
                else -> "application/ttml+xml"
            }
        }
    }
}
