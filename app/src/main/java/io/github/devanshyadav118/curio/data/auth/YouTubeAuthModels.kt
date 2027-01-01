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

package io.github.devanshyadav118.curio.data.auth

/**
 * Current status of Curio's optional YouTube account session.
 * All secrets/cookies live inside Android Keystore encrypted storage and are never placed in UI state.
 */
enum class YouTubeSessionStatus {
    SIGNED_OUT,
    SIGNED_IN,
    NEEDS_REAUTH,
    INVALID_COOKIES,
}

enum class YouTubeLoginMethod {
    WEBVIEW,
    COOKIE_OVERRIDE,
}

/**
 * Non-secret cookie health summary safe to render in Account & Settings UI.
 */
data class YouTubeCookieMetadata(
    val hasSapisid: Boolean = false,
    val has3pSapisid: Boolean = false,
    val has1pSapisid: Boolean = false,
    val hasSidPair: Boolean = false,
    val cookieCount: Int = 0,
    val cookieNames: List<String> = emptyList(),
) {
    val hasPrimaryAuthToken: Boolean
        get() = hasSapisid || has3pSapisid || has1pSapisid
}

data class YouTubeAccountState(
    val status: YouTubeSessionStatus = YouTubeSessionStatus.SIGNED_OUT,
    val method: YouTubeLoginMethod? = null,
    val signedInAtEpochMs: Long? = null,
    val lastValidatedAtEpochMs: Long? = null,
    val statusMessage: String? = null,
    val metadata: YouTubeCookieMetadata? = null,
) {
    val isSignedIn: Boolean
        get() = status == YouTubeSessionStatus.SIGNED_IN

    val needsAttention: Boolean
        get() = status == YouTubeSessionStatus.NEEDS_REAUTH || status == YouTubeSessionStatus.INVALID_COOKIES
}

/**
 * Short-lived request context passed strictly to scoped YouTube/InnerTube downloaders.
 */
data class YouTubeAuthRequestContext(
    val cookieHeader: String,
    val cookies: Map<String, String>,
)
