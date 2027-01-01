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

package io.github.devanshyadav118.curio.model

import io.github.devanshyadav118.curio.data.auth.YouTubeCookieParser
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * Explicit error taxonomy surfaced to the player UI so playback failures never auto-skip silently.
 */
enum class PlaybackErrorCategory(
    val displayTitle: String,
    val supportsRetry: Boolean,
    val highlightsAuthAction: Boolean,
) {
    NETWORK(
        displayTitle = "Network Error",
        supportsRetry = true,
        highlightsAuthAction = false,
    ),
    TEMPORARY_SERVER(
        displayTitle = "Temporary Server Error",
        supportsRetry = true,
        highlightsAuthAction = false,
    ),
    STREAM_EXTRACTION(
        displayTitle = "Stream Extraction Failure",
        supportsRetry = true,
        highlightsAuthAction = false,
    ),
    UNAVAILABLE_DELETED(
        displayTitle = "Video Unavailable or Deleted",
        supportsRetry = false,
        highlightsAuthAction = false,
    ),
    REGION_RESTRICTED(
        displayTitle = "Region Restricted",
        supportsRetry = false,
        highlightsAuthAction = false,
    ),
    BOT_VERIFICATION(
        displayTitle = "YouTube Bot Verification",
        supportsRetry = true,
        highlightsAuthAction = true,
    ),
    AUTH_SESSION(
        displayTitle = "Sign-In or Session Issue",
        supportsRetry = true,
        highlightsAuthAction = true,
    ),
    UNSUPPORTED_MEDIA(
        displayTitle = "Unsupported Media Format",
        supportsRetry = true,
        highlightsAuthAction = false,
    ),
    UNKNOWN(
        displayTitle = "Playback Error",
        supportsRetry = true,
        highlightsAuthAction = false,
    ),
}

data class PlaybackErrorUiState(
    val itemId: String,
    val category: PlaybackErrorCategory,
    val title: String = category.displayTitle,
    val message: String,
    val technicalDetails: String? = null,
    val canonicalUrl: String? = null,
    val isSignedInWhenFailed: Boolean = false,
    val isDismissed: Boolean = false,
) {
    val showSignInAction: Boolean
        get() = category.highlightsAuthAction || !isSignedInWhenFailed
}

object PlaybackErrorClassifier {

    fun classifyThrowable(
        throwable: Throwable?,
        fallbackMessage: String? = null,
        isSignedIn: Boolean = false,
    ): Pair<PlaybackErrorCategory, String> {
        val raw = buildList {
            var cur: Throwable? = throwable
            var depth = 0
            while (cur != null && depth < 6) {
                cur.message?.takeIf { it.isNotBlank() }?.let(::add)
                cur = cur.cause
                depth++
            }
            fallbackMessage?.takeIf { it.isNotBlank() }?.let(::add)
        }.joinToString(" | ")

        val category = classifyTextAndException(throwable, raw, isSignedIn)
        val userMessage = fallbackMessage?.takeIf { it.isNotBlank() }
            ?: defaultMessageFor(category, raw, isSignedIn)
        return category to YouTubeCookieParser.redactSensitiveText(userMessage)
    }

    fun classifyText(
        message: String?,
        isSignedIn: Boolean = false,
    ): PlaybackErrorCategory = classifyTextAndException(null, message.orEmpty(), isSignedIn)

    private fun classifyTextAndException(
        throwable: Throwable?,
        raw: String,
        isSignedIn: Boolean,
    ): PlaybackErrorCategory {
        val lower = raw.lowercase()

        if (lower.contains("not a bot") ||
            lower.contains("confirm that you're not a bot") ||
            lower.contains("confirm you’re not a bot") ||
            lower.contains("recaptcha") ||
            lower.contains("http 429") ||
            lower.contains("response code: 429")
        ) {
            return PlaybackErrorCategory.BOT_VERIFICATION
        }

        if (lower.contains("country") ||
            lower.contains("geographic") ||
            lower.contains("geo-restricted") ||
            lower.contains("region")
        ) {
            return PlaybackErrorCategory.REGION_RESTRICTED
        }

        if (lower.contains("sapisid") ||
            lower.contains("login_required") ||
            lower.contains("age-restricted") ||
            lower.contains("age restricted") ||
            lower.contains("confirm your age") ||
            lower.contains("members-only") ||
            lower.contains("members only") ||
            lower.contains("join this channel") ||
            lower.contains("sign in") ||
            lower.contains("session expired") ||
            lower.contains("reauthenticate") ||
            lower.contains("http 401") ||
            lower.contains("response code: 401") ||
            lower.contains("paid access") ||
            lower.contains("requires sign-in")
        ) {
            return PlaybackErrorCategory.AUTH_SESSION
        }

        if (lower.contains("deleted") ||
            lower.contains("removed by the uploader") ||
            lower.contains("video unavailable") ||
            lower.contains("no longer available") ||
            lower.contains("this video is private") ||
            lower.contains("private video") ||
            lower.contains("is private") ||
            lower.contains("does not exist") ||
            lower.contains("terminated") ||
            lower.contains("not supported by the built-in stream extractor")
        ) {
            return PlaybackErrorCategory.UNAVAILABLE_DELETED
        }

        if (lower.contains("decoder") ||
            lower.contains("codec") ||
            lower.contains("unsupported media") ||
            lower.contains("unrecognizedinputformatexception") ||
            lower.contains("mime type") ||
            lower.contains("drm") ||
            lower.contains("no playable stream") ||
            lower.contains("no playable video stream")
        ) {
            return PlaybackErrorCategory.UNSUPPORTED_MEDIA
        }

        if (lower.contains("http 500") ||
            lower.contains("http 502") ||
            lower.contains("http 503") ||
            lower.contains("http 504") ||
            lower.contains("response code: 50") ||
            lower.contains("response code: 403") ||
            lower.contains("http 403") ||
            lower.contains("temporarily")
        ) {
            return PlaybackErrorCategory.TEMPORARY_SERVER
        }

        var cur: Throwable? = throwable
        var depth = 0
        while (cur != null && depth < 6) {
            when (cur) {
                is UnknownHostException,
                is SocketTimeoutException,
                is ConnectException,
                is SSLException,
                -> return PlaybackErrorCategory.NETWORK
            }
            val className = cur::class.java.name.lowercase()
            if (className.contains("decoder") || className.contains("format")) {
                return PlaybackErrorCategory.UNSUPPORTED_MEDIA
            }
            if (className.contains("parsingexception") || className.contains("extractionexception")) {
                return PlaybackErrorCategory.STREAM_EXTRACTION
            }
            cur = cur.cause
            depth++
        }

        if (lower.contains("unable to resolve host") ||
            lower.contains("timed out") ||
            lower.contains("timeout") ||
            lower.contains("network error") ||
            lower.contains("network is unreachable") ||
            lower.contains("connection reset") ||
            lower.contains("connection aborted") ||
            lower.contains("failed to connect") ||
            lower.contains("broken pipe") ||
            lower.contains("socket closed") ||
            lower.contains("offline")
        ) {
            return PlaybackErrorCategory.NETWORK
        }

        if (lower.contains("extract") ||
            lower.contains("parsing") ||
            lower.contains("cipher") ||
            lower.contains("player response") ||
            lower.contains("signature")
        ) {
            return PlaybackErrorCategory.STREAM_EXTRACTION
        }

        if (isSignedIn && lower.contains("403")) {
            return PlaybackErrorCategory.AUTH_SESSION
        }

        return PlaybackErrorCategory.UNKNOWN
    }

    fun defaultMessageFor(
        category: PlaybackErrorCategory,
        rawDetail: String = "",
        isSignedIn: Boolean = false,
    ): String = when (category) {
        PlaybackErrorCategory.NETWORK ->
            "Could not reach the media server. Check your internet connection and retry."
        PlaybackErrorCategory.TEMPORARY_SERVER ->
            "The server returned a temporary error. Retry in a moment."
        PlaybackErrorCategory.STREAM_EXTRACTION ->
            "Could not extract playable video streams for this item."
        PlaybackErrorCategory.UNAVAILABLE_DELETED ->
            "This video is unavailable, private, or has been removed."
        PlaybackErrorCategory.REGION_RESTRICTED ->
            "This video is restricted in your geographic region."
        PlaybackErrorCategory.BOT_VERIFICATION ->
            if (isSignedIn) {
                "YouTube requested bot verification or CAPTCHA for your current session. Reauthenticate or try again shortly."
            } else {
                "YouTube requested bot verification (Sign in to confirm you're not a bot). Signing in or trying again later may help."
            }
        PlaybackErrorCategory.AUTH_SESSION ->
            if (isSignedIn) {
                "YouTube requires an updated or entitled account session for this video. Sign out, clear cookies, and sign in again."
            } else {
                "This video requires signing in to a YouTube account (for example, age-restricted or members-only access)."
            }
        PlaybackErrorCategory.UNSUPPORTED_MEDIA ->
            "This video's stream or codec format is not supported on this device."
        PlaybackErrorCategory.UNKNOWN ->
            rawDetail.takeIf { it.isNotBlank() } ?: "Playback failed with an unexpected error."
    }
}
