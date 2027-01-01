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

package io.github.devanshyadav118.curio.data.remote

import io.github.devanshyadav118.curio.data.auth.YouTubeAuthRequestContext
import io.github.devanshyadav118.curio.data.auth.YouTubeCookieParser
import io.github.devanshyadav118.curio.model.ExtractedChapter
import io.github.devanshyadav118.curio.model.ExtractedStream
import io.github.devanshyadav118.curio.model.ExtractedSubtitle
import io.github.devanshyadav118.curio.model.ExtractedVideoMetadata
import io.github.devanshyadav118.curio.model.PlaybackErrorCategory
import io.github.devanshyadav118.curio.model.PlaybackErrorClassifier
import io.github.devanshyadav118.curio.model.ResolvedStreamBundle
import io.github.devanshyadav118.curio.model.StreamBundle
import io.github.devanshyadav118.curio.model.StreamResolution
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.ExtractionException
import org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException
import org.schabi.newpipe.extractor.exceptions.PaidContentException
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.io.IOException

/**
 * On-demand YouTube stream resolver backed by TeamNewPipe NewPipeExtractor v0.27.2 (GPL-3.0-or-later),
 * wired with PipePipe-style scoped cookie / `SAPISIDHASH` header injection and an authenticated
 * InnerTube player fallback for restricted / login-gated streams.
 */
class NewPipeVideoStreamExtractor(
    private val okHttpClient: OkHttpClient,
    private val onMetadataExtracted: (suspend (ExtractedVideoMetadata) -> Unit)? = null,
    private val authContextProvider: () -> YouTubeAuthRequestContext? = { null },
    private val onAuthValidated: () -> Unit = {},
    private val onAuthRejected: (String) -> Unit = {},
) : VideoStreamExtractor {

    @Volatile
    private var initialized = false

    private val authPlayerPatch = AuthenticatedYouTubePlayerPatch(
        baseClient = okHttpClient,
        onAuthValidated = onAuthValidated,
        onAuthRejected = onAuthRejected,
    )

    private fun ensureInitialized() {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    NewPipe.init(
                        OkHttpNewPipeDownloader(
                            baseClient = okHttpClient,
                            authContextProvider = authContextProvider,
                            onAuthRejected = onAuthRejected,
                        ),
                    )
                    initialized = true
                }
            }
        }
    }

    override fun supports(canonicalUrl: String): Boolean =
        RssFeedSource.extractYouTubeVideoId(canonicalUrl) != null

    override suspend fun extractStreamBundle(canonicalUrl: String): ResolvedStreamBundle =
        withContext(Dispatchers.IO) {
            val videoId = RssFeedSource.extractYouTubeVideoId(canonicalUrl)
            if (videoId == null) {
                return@withContext ResolvedStreamBundle.ExternalOnly(
                    canonicalUrl = canonicalUrl,
                    reason = "This URL is not supported by the built-in stream extractor.",
                    category = PlaybackErrorCategory.UNAVAILABLE_DELETED,
                )
            }
            val authContext = authContextProvider()
            val isSignedIn = authContext != null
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
                    if (authContext != null) {
                        val patched = authPlayerPatch.fetchAuthenticatedBundle(videoId, canonicalUrl, authContext)
                        if (patched is ResolvedStreamBundle.Success) return@withContext patched
                    }
                    return@withContext ResolvedStreamBundle.Unavailable(
                        reason = "No playable video stream was returned for this item.",
                        category = PlaybackErrorCategory.STREAM_EXTRACTION,
                    )
                }

                if (authContext != null) onAuthValidated()
                ResolvedStreamBundle.Success(bundle)
            } catch (e: AgeRestrictedContentException) {
                tryAuthenticatedPatchOrFail(
                    videoId = videoId,
                    canonicalUrl = canonicalUrl,
                    authContext = authContext,
                    fallback = ResolvedStreamBundle.Restricted(
                        canonicalUrl = canonicalUrl,
                        reason = "This video is age-restricted on YouTube. Sign in to a verified YouTube account to watch.",
                        category = PlaybackErrorCategory.AUTH_SESSION,
                        technicalDetails = safeExceptionSummary(e),
                    ),
                )
            } catch (e: GeographicRestrictionException) {
                ResolvedStreamBundle.Restricted(
                    canonicalUrl = canonicalUrl,
                    reason = "This video is geographically restricted in your region.",
                    category = PlaybackErrorCategory.REGION_RESTRICTED,
                    technicalDetails = safeExceptionSummary(e),
                )
            } catch (e: PrivateContentException) {
                tryAuthenticatedPatchOrFail(
                    videoId = videoId,
                    canonicalUrl = canonicalUrl,
                    authContext = authContext,
                    fallback = ResolvedStreamBundle.Restricted(
                        canonicalUrl = canonicalUrl,
                        reason = e.message?.takeIf { it.isNotBlank() }?.let(YouTubeCookieParser::redactSensitiveText)
                            ?: "This video is private or requires YouTube sign-in.",
                        category = PlaybackErrorClassifier.classifyThrowable(e, isSignedIn = isSignedIn).first,
                        technicalDetails = safeExceptionSummary(e),
                    ),
                )
            } catch (e: PaidContentException) {
                tryAuthenticatedPatchOrFail(
                    videoId = videoId,
                    canonicalUrl = canonicalUrl,
                    authContext = authContext,
                    fallback = ResolvedStreamBundle.Restricted(
                        canonicalUrl = canonicalUrl,
                        reason = "This video requires channel membership or paid access on YouTube.",
                        category = PlaybackErrorCategory.AUTH_SESSION,
                        technicalDetails = safeExceptionSummary(e),
                    ),
                )
            } catch (e: ContentNotAvailableException) {
                val msg = e.message?.takeIf { it.isNotBlank() }
                val (cat, friendly) = PlaybackErrorClassifier.classifyThrowable(
                    throwable = e,
                    fallbackMessage = msg,
                    isSignedIn = isSignedIn,
                )
                if (authContext != null &&
                    (cat == PlaybackErrorCategory.AUTH_SESSION || cat == PlaybackErrorCategory.BOT_VERIFICATION)
                ) {
                    return@withContext authPlayerPatch.fetchAuthenticatedBundle(videoId, canonicalUrl, authContext)
                }
                ResolvedStreamBundle.Restricted(
                    canonicalUrl = canonicalUrl,
                    reason = friendly,
                    category = cat,
                    technicalDetails = safeExceptionSummary(e),
                )
            } catch (e: ReCaptchaException) {
                tryAuthenticatedPatchOrFail(
                    videoId = videoId,
                    canonicalUrl = canonicalUrl,
                    authContext = authContext,
                    fallback = ResolvedStreamBundle.Unavailable(
                        reason = "YouTube requested bot verification or CAPTCHA. Sign in, retry, or open externally.",
                        category = PlaybackErrorCategory.BOT_VERIFICATION,
                        technicalDetails = safeExceptionSummary(e),
                    ),
                )
            } catch (e: IOException) {
                val (cat, friendly) = PlaybackErrorClassifier.classifyThrowable(e, isSignedIn = isSignedIn)
                ResolvedStreamBundle.Unavailable(
                    reason = friendly,
                    category = cat,
                    technicalDetails = safeExceptionSummary(e),
                )
            } catch (e: ExtractionException) {
                val (cat, friendly) = PlaybackErrorClassifier.classifyThrowable(e, isSignedIn = isSignedIn)
                if (authContext != null && cat == PlaybackErrorCategory.AUTH_SESSION) {
                    return@withContext authPlayerPatch.fetchAuthenticatedBundle(videoId, canonicalUrl, authContext)
                }
                ResolvedStreamBundle.Unavailable(
                    reason = friendly,
                    category = if (cat == PlaybackErrorCategory.UNKNOWN) PlaybackErrorCategory.STREAM_EXTRACTION else cat,
                    technicalDetails = safeExceptionSummary(e),
                )
            } catch (e: Exception) {
                val (cat, friendly) = PlaybackErrorClassifier.classifyThrowable(e, isSignedIn = isSignedIn)
                ResolvedStreamBundle.Unavailable(
                    reason = friendly,
                    category = cat,
                    technicalDetails = safeExceptionSummary(e),
                )
            }
        }

    private fun tryAuthenticatedPatchOrFail(
        videoId: String,
        canonicalUrl: String,
        authContext: YouTubeAuthRequestContext?,
        fallback: ResolvedStreamBundle,
    ): ResolvedStreamBundle {
        if (authContext == null) return fallback
        val patched = authPlayerPatch.fetchAuthenticatedBundle(videoId, canonicalUrl, authContext)
        return if (patched is ResolvedStreamBundle.Success ||
            (patched as? ResolvedStreamBundle.Restricted)?.category == PlaybackErrorCategory.AUTH_SESSION
        ) {
            patched
        } else {
            fallback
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
        private fun safeExceptionSummary(e: Throwable): String =
            YouTubeCookieParser.redactSensitiveText(
                "${e::class.java.simpleName}: ${e.message?.take(220).orEmpty()}",
            )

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
