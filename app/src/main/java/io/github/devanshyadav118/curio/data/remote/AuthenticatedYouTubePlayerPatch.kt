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
import io.github.devanshyadav118.curio.model.ExtractedStream
import io.github.devanshyadav118.curio.model.ExtractedSubtitle
import io.github.devanshyadav118.curio.model.PlaybackErrorCategory
import io.github.devanshyadav118.curio.model.PlaybackErrorClassifier
import io.github.devanshyadav118.curio.model.ResolvedStreamBundle
import io.github.devanshyadav118.curio.model.StreamBundle
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.services.youtube.YoutubeJavaScriptPlayerManager
import java.io.IOException
import java.net.URLDecoder
import java.util.concurrent.TimeUnit

/**
 * Minimal authenticated compatibility patch layered onto NewPipeExtractor v0.27.2.
 *
 * When a user is signed in with YouTube cookies (`SAPISID` / `__Secure-3PAPISID`),
 * NewPipeExtractor v0.27.2's unauthenticated embed fallbacks can still hit `LOGIN_REQUIRED` or
 * `AgeRestrictedContentException` on age-restricted, members-only, or account-gated streams.
 * This patch invokes YouTube's InnerTube `youtubei/v1/player` endpoint directly using the user's
 * scoped `Cookie` + `SAPISIDHASH` headers and `YoutubeJavaScriptPlayerManager` signature helpers.
 */
class AuthenticatedYouTubePlayerPatch(
    baseClient: OkHttpClient,
    private val onAuthValidated: () -> Unit = {},
    private val onAuthRejected: (String) -> Unit = {},
) {
    private val client: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun fetchAuthenticatedBundle(
        videoId: String,
        canonicalUrl: String,
        auth: YouTubeAuthRequestContext,
    ): ResolvedStreamBundle {
        val signatureTimestamp = runCatching {
            YoutubeJavaScriptPlayerManager.getSignatureTimestamp(videoId)
        }.getOrNull()

        val clientsToTry = listOf(
            InnerTubeClientSpec(
                name = "WEB",
                headerId = "1",
                version = "2.20250401.00.00",
                userAgent = "Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0",
            ),
            InnerTubeClientSpec(
                name = "TVHTML5",
                headerId = "7",
                version = "7.20250401.10.00",
                userAgent = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version",
            ),
        )

        var lastOutcome: ResolvedStreamBundle? = null
        for (spec in clientsToTry) {
            val outcome = executeInnerTubePlayer(
                videoId = videoId,
                canonicalUrl = canonicalUrl,
                auth = auth,
                clientSpec = spec,
                signatureTimestamp = signatureTimestamp,
            )
            if (outcome is ResolvedStreamBundle.Success) {
                onAuthValidated()
                return outcome
            }
            lastOutcome = outcome
            // Stop immediately on hard geographic/unavailable/bot outcomes instead of hammering endpoints
            if (outcome is ResolvedStreamBundle.Restricted &&
                outcome.category in setOf(
                    PlaybackErrorCategory.REGION_RESTRICTED,
                    PlaybackErrorCategory.UNAVAILABLE_DELETED,
                    PlaybackErrorCategory.BOT_VERIFICATION,
                )
            ) {
                return outcome
            }
        }

        return lastOutcome ?: ResolvedStreamBundle.Unavailable(
            reason = "Authenticated stream extraction failed for this video.",
            category = PlaybackErrorCategory.STREAM_EXTRACTION,
        )
    }

    private fun executeInnerTubePlayer(
        videoId: String,
        canonicalUrl: String,
        auth: YouTubeAuthRequestContext,
        clientSpec: InnerTubeClientSpec,
        signatureTimestamp: Int?,
    ): ResolvedStreamBundle {
        val authHeader = YouTubeCookieParser.buildAuthorizationHeader(
            cookies = auth.cookies,
            origin = YouTubeCookieParser.YOUTUBE_ORIGIN,
        ) ?: run {
            val msg = "SAPISID not found in cookies. Log out and sign in again to refresh YouTube auth."
            onAuthRejected(msg)
            return ResolvedStreamBundle.Restricted(
                canonicalUrl = canonicalUrl,
                reason = msg,
                category = PlaybackErrorCategory.AUTH_SESSION,
            )
        }

        val payload = JSONObject().apply {
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
            put(
                "context",
                JSONObject().apply {
                    put(
                        "client",
                        JSONObject().apply {
                            put("clientName", clientSpec.name)
                            put("clientVersion", clientSpec.version)
                            put("hl", "en")
                            put("gl", "US")
                        },
                    )
                },
            )
            if (signatureTimestamp != null) {
                put(
                    "playbackContext",
                    JSONObject().apply {
                        put(
                            "contentPlaybackContext",
                            JSONObject().apply {
                                put("signatureTimestamp", signatureTimestamp)
                                put("html5Preference", "HTML5_PREF_WANTS")
                            },
                        )
                    },
                )
            }
        }

        val request = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("User-Agent", clientSpec.userAgent)
            .header("Cookie", auth.cookieHeader)
            .header("Authorization", authHeader)
            .header("Origin", YouTubeCookieParser.YOUTUBE_ORIGIN)
            .header("X-Origin", YouTubeCookieParser.YOUTUBE_ORIGIN)
            .header("X-Goog-AuthUser", "0")
            .header("X-YouTube-Client-Name", clientSpec.headerId)
            .header("X-YouTube-Client-Version", clientSpec.version)
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                val code = response.code
                val body = response.body?.string().orEmpty()
                if (code == 429) {
                    return ResolvedStreamBundle.Unavailable(
                        reason = "YouTube requested bot verification (HTTP 429).",
                        category = PlaybackErrorCategory.BOT_VERIFICATION,
                        technicalDetails = "InnerTube ${clientSpec.name} HTTP 429",
                    )
                }
                if (code == 401) {
                    val msg = "YouTube rejected the signed-in session (HTTP 401). Log out, clear cookies, and sign in again."
                    onAuthRejected(msg)
                    return ResolvedStreamBundle.Restricted(
                        canonicalUrl = canonicalUrl,
                        reason = msg,
                        category = PlaybackErrorCategory.AUTH_SESSION,
                        technicalDetails = "InnerTube ${clientSpec.name} HTTP 401",
                    )
                }
                if (code >= 500) {
                    return ResolvedStreamBundle.Unavailable(
                        reason = "YouTube returned a temporary server error (HTTP $code).",
                        category = PlaybackErrorCategory.TEMPORARY_SERVER,
                        technicalDetails = "InnerTube ${clientSpec.name} HTTP $code",
                    )
                }
                if (!response.isSuccessful || body.isBlank()) {
                    return ResolvedStreamBundle.Unavailable(
                        reason = "YouTube returned HTTP $code during authenticated player extraction.",
                        category = PlaybackErrorCategory.STREAM_EXTRACTION,
                        technicalDetails = "InnerTube ${clientSpec.name} HTTP $code",
                    )
                }

                parseInnerTubeResponse(
                    videoId = videoId,
                    canonicalUrl = canonicalUrl,
                    clientName = clientSpec.name,
                    root = JSONObject(body),
                )
            }
        } catch (e: IOException) {
            ResolvedStreamBundle.Unavailable(
                reason = "Network error while requesting authenticated YouTube player.",
                category = PlaybackErrorCategory.NETWORK,
                technicalDetails = YouTubeCookieParser.redactSensitiveText(e.localizedMessage ?: e::class.java.simpleName),
            )
        } catch (e: Exception) {
            ResolvedStreamBundle.Unavailable(
                reason = "Failed to parse authenticated YouTube player response.",
                category = PlaybackErrorCategory.STREAM_EXTRACTION,
                technicalDetails = YouTubeCookieParser.redactSensitiveText(e.localizedMessage ?: e::class.java.simpleName),
            )
        }
    }

    private fun parseInnerTubeResponse(
        videoId: String,
        canonicalUrl: String,
        clientName: String,
        root: JSONObject,
    ): ResolvedStreamBundle {
        val playability = root.optJSONObject("playabilityStatus")
        val status = playability?.optString("status").orEmpty()
        val reason = playability?.optString("reason")
            ?.takeIf { it.isNotBlank() }
            ?: extractSubreason(playability)
            ?: ""

        if (status != "OK") {
            val combined = "$status $reason".trim()
            val cat = PlaybackErrorClassifier.classifyText(combined, isSignedIn = true)
            if (status == "LOGIN_REQUIRED" && cat != PlaybackErrorCategory.BOT_VERIFICATION) {
                onAuthRejected(
                    reason.ifBlank {
                        "YouTube reported LOGIN_REQUIRED for this signed-in session. Please reauthenticate."
                    },
                )
            }
            val friendly = reason.ifBlank {
                PlaybackErrorClassifier.defaultMessageFor(cat, combined, isSignedIn = true)
            }
            return if (cat == PlaybackErrorCategory.NETWORK ||
                cat == PlaybackErrorCategory.TEMPORARY_SERVER ||
                cat == PlaybackErrorCategory.BOT_VERIFICATION
            ) {
                ResolvedStreamBundle.Unavailable(
                    reason = friendly,
                    category = cat,
                    technicalDetails = "InnerTube $clientName status=$status",
                )
            } else {
                ResolvedStreamBundle.Restricted(
                    canonicalUrl = canonicalUrl,
                    reason = friendly,
                    category = cat,
                    technicalDetails = "InnerTube $clientName status=$status",
                )
            }
        }

        val streamingData = root.optJSONObject("streamingData") ?: return ResolvedStreamBundle.Unavailable(
            reason = "YouTube returned OK playability without streaming data.",
            category = PlaybackErrorCategory.STREAM_EXTRACTION,
            technicalDetails = "InnerTube $clientName missing streamingData",
        )

        val dashUrl = streamingData.optString("dashManifestUrl").takeIf { it.isNotBlank() }
        val hlsUrl = streamingData.optString("hlsManifestUrl").takeIf { it.isNotBlank() }

        val muxedCandidates = parseFormatArray(videoId, streamingData.optJSONArray("formats"), isAdaptive = false)
        val adaptiveCandidates = parseFormatArray(videoId, streamingData.optJSONArray("adaptiveFormats"), isAdaptive = true)

        val bestMuxed = muxedCandidates
            .sortedWith(compareByDescending<ExtractedStream> { (it.height ?: 0) <= 1080 }
                .thenByDescending { it.height ?: 0 }
                .thenByDescending { it.mimeType.contains("mp4", ignoreCase = true) })
            .firstOrNull()

        val bestVideoOnly = adaptiveCandidates
            .filter { it.isVideoOnly }
            .sortedWith(compareByDescending<ExtractedStream> { (it.height ?: 0) <= 1080 }
                .thenByDescending { it.height ?: 0 }
                .thenByDescending { it.mimeType.contains("mp4", ignoreCase = true) }
                .thenByDescending { it.bitrate ?: 0 })
            .firstOrNull()

        val bestAudioOnly = adaptiveCandidates
            .filter { !it.isVideoOnly && it.mimeType.startsWith("audio/", ignoreCase = true) }
            .sortedWith(compareByDescending<ExtractedStream> {
                it.mimeType.contains("mp4", ignoreCase = true) || it.mimeType.contains("m4a", ignoreCase = true)
            }.thenByDescending { it.bitrate ?: 0 })
            .firstOrNull()

        val details = root.optJSONObject("videoDetails")
        val durationMs = details?.optString("lengthSeconds")?.toLongOrNull()?.takeIf { it > 0L }?.times(1000L)
        val viewCount = details?.optString("viewCount")?.toLongOrNull()?.takeIf { it >= 0L }
        val title = details?.optString("title")?.takeIf { it.isNotBlank() }
        val creator = details?.optString("author")?.takeIf { it.isNotBlank() }
        val expiresInSec = streamingData.optString("expiresInSeconds").toLongOrNull()
        val expiresAt = expiresInSec?.takeIf { it > 0L }?.let { System.currentTimeMillis() + it * 1000L }
            ?: listOfNotNull(
                dashUrl?.let(NewPipeVideoStreamExtractor::extractExpiryEpochMs),
                hlsUrl?.let(NewPipeVideoStreamExtractor::extractExpiryEpochMs),
                bestMuxed?.url?.let(NewPipeVideoStreamExtractor::extractExpiryEpochMs),
            ).minOrNull()

        val subtitles = parseCaptions(root.optJSONObject("captions"))

        val bundle = StreamBundle(
            canonicalUrl = canonicalUrl,
            title = title,
            creator = creator,
            durationMs = durationMs,
            dashMpdUrl = dashUrl,
            hlsUrl = hlsUrl,
            videoOnlyStream = bestVideoOnly,
            audioOnlyStream = bestAudioOnly,
            muxedStream = bestMuxed,
            subtitles = subtitles,
            expiresAtEpochMs = expiresAt,
        )

        if (!bundle.hasAnyPlayableSource) {
            return ResolvedStreamBundle.Unavailable(
                reason = "Authenticated player response contained no playable video or manifest URLs.",
                category = PlaybackErrorCategory.STREAM_EXTRACTION,
                technicalDetails = "InnerTube $clientName empty playable formats",
            )
        }
        return ResolvedStreamBundle.Success(bundle)
    }

    private fun parseFormatArray(
        videoId: String,
        array: JSONArray?,
        isAdaptive: Boolean,
    ): List<ExtractedStream> {
        if (array == null) return emptyList()
        val results = mutableListOf<ExtractedStream>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val rawMime = obj.optString("mimeType").substringBefore(';').trim()
            if (rawMime.isBlank()) continue
            val resolvedUrl = resolveStreamUrl(videoId, obj) ?: continue
            val height = obj.optInt("height", 0).takeIf { it > 0 }
            val bitrate = obj.optInt("bitrate", 0).takeIf { it > 0 }
            val isVideoOnly = isAdaptive && rawMime.startsWith("video/", ignoreCase = true)
            results += ExtractedStream(
                url = resolvedUrl,
                mimeType = rawMime,
                height = height,
                bitrate = bitrate,
                isVideoOnly = isVideoOnly,
            )
        }
        return results
    }

    private fun resolveStreamUrl(videoId: String, obj: JSONObject): String? {
        val directUrl = obj.optString("url").takeIf { it.isNotBlank() }
        if (directUrl != null) {
            return runCatching {
                YoutubeJavaScriptPlayerManager.getUrlWithThrottlingParameterDeobfuscated(videoId, directUrl)
            }.getOrDefault(directUrl)
        }
        val cipher = obj.optString("signatureCipher")
            .takeIf { it.isNotBlank() }
            ?: obj.optString("cipher").takeIf { it.isNotBlank() }
            ?: return null
        val params = parseQueryParams(cipher)
        val baseUrl = params["url"] ?: return null
        val s = params["s"]
        val sp = params["sp"] ?: "signature"
        val signedUrl = if (!s.isNullOrBlank()) {
            val deobfuscated = runCatching {
                YoutubeJavaScriptPlayerManager.deobfuscateSignature(videoId, s)
            }.getOrNull() ?: return null
            val sep = if (baseUrl.contains('?')) '&' else '?'
            "$baseUrl$sep$sp=$deobfuscated"
        } else {
            baseUrl
        }
        return runCatching {
            YoutubeJavaScriptPlayerManager.getUrlWithThrottlingParameterDeobfuscated(videoId, signedUrl)
        }.getOrDefault(signedUrl)
    }

    private fun parseQueryParams(raw: String): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        raw.split('&').forEach { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val key = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                val value = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                map[key] = value
            }
        }
        return map
    }

    private fun parseCaptions(captionsRoot: JSONObject?): List<ExtractedSubtitle> {
        val tracks = captionsRoot
            ?.optJSONObject("playerCaptionsTracklistRenderer")
            ?.optJSONArray("captionTracks")
            ?: return emptyList()
        val list = mutableListOf<ExtractedSubtitle>()
        for (i in 0 until tracks.length()) {
            val obj = tracks.optJSONObject(i) ?: continue
            val baseUrl = obj.optString("baseUrl").takeIf { it.isNotBlank() } ?: continue
            val lang = obj.optString("languageCode").takeIf { it.isNotBlank() }
            val name = obj.optJSONObject("name")?.optString("simpleText")?.takeIf { it.isNotBlank() }
            val vttUrl = if (baseUrl.contains("fmt=")) baseUrl else "$baseUrl&fmt=vtt"
            list += ExtractedSubtitle(
                url = vttUrl,
                mimeType = "text/vtt",
                language = lang,
                label = name ?: lang ?: "Subtitles",
            )
        }
        return list
    }

    private fun extractSubreason(playability: JSONObject?): String? {
        if (playability == null) return null
        val subreasonRuns = playability
            .optJSONObject("errorScreen")
            ?.optJSONObject("playerErrorMessageRenderer")
            ?.optJSONObject("subreason")
        return subreasonRuns?.optString("simpleText")?.takeIf { it.isNotBlank() }
            ?: subreasonRuns?.optJSONArray("runs")?.let { runs ->
                (0 until runs.length())
                    .mapNotNull { runs.optJSONObject(it)?.optString("text") }
                    .joinToString("")
                    .takeIf { it.isNotBlank() }
            }
    }

    private data class InnerTubeClientSpec(
        val name: String,
        val headerId: String,
        val version: String,
        val userAgent: String,
    )
}
