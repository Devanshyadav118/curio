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

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Owns Curio's YouTube account lifecycle:
 * - Restores encrypted cookies across app restarts via [SecretVault].
 * - Validates `SAPISID`-family cookies for PipePipe-style `SAPISIDHASH` authentication.
 * - Flags `NEEDS_REAUTH` cleanly when an active session fails auth checks instead of dropping silently.
 * - Wipes encrypted storage, WebView cookies, and cached YouTube streams on logout.
 */
class YouTubeAccountManager(
    private val vault: SecretVault,
    private val webCookieWiper: () -> Unit = {},
    private val nowProvider: () -> Long = System::currentTimeMillis,
) {
    private val _state = MutableStateFlow(YouTubeAccountState())
    val state: StateFlow<YouTubeAccountState> = _state.asStateFlow()

    @Volatile
    private var cachedAuthContext: YouTubeAuthRequestContext? = null

    @Volatile
    private var onSessionChangedListener: (() -> Unit)? = null

    init {
        restoreFromVault()
    }

    fun setOnSessionChangedListener(listener: () -> Unit) {
        onSessionChangedListener = listener
    }

    @Synchronized
    fun currentAuthContext(): YouTubeAuthRequestContext? {
        if (_state.value.status != YouTubeSessionStatus.SIGNED_IN) return null
        return cachedAuthContext
    }

    @Synchronized
    fun completeWebViewSignIn(cookieHeader: String): Result<YouTubeAccountState> =
        saveCookiesInternal(cookieHeader, YouTubeLoginMethod.WEBVIEW)

    @Synchronized
    fun saveManualCookieOverride(rawInput: String): Result<YouTubeAccountState> =
        saveCookiesInternal(rawInput, YouTubeLoginMethod.COOKIE_OVERRIDE)

    @Synchronized
    private fun saveCookiesInternal(
        rawInput: String,
        method: YouTubeLoginMethod,
    ): Result<YouTubeAccountState> {
        return when (val validation = YouTubeCookieParser.validateCookies(rawInput)) {
            is CookieValidationResult.Invalid -> {
                _state.value = _state.value.copy(
                    status = if (_state.value.isSignedIn) {
                        YouTubeSessionStatus.INVALID_COOKIES
                    } else {
                        YouTubeSessionStatus.SIGNED_OUT
                    },
                    statusMessage = validation.reason,
                    metadata = validation.metadata ?: _state.value.metadata,
                )
                Result.failure(IllegalArgumentException(validation.reason))
            }
            is CookieValidationResult.Valid -> {
                val now = nowProvider()
                val json = JSONObject().apply {
                    put("cookieHeader", validation.normalizedHeader)
                    put("method", method.name)
                    put("signedInAt", now)
                    put("lastValidatedAt", now)
                    put("cookieNames", JSONArray(validation.metadata.cookieNames))
                }
                vault.putSecret(VAULT_SESSION_KEY, json.toString())
                cachedAuthContext = YouTubeAuthRequestContext(
                    cookieHeader = validation.normalizedHeader,
                    cookies = validation.cookies,
                )
                val nextState = YouTubeAccountState(
                    status = YouTubeSessionStatus.SIGNED_IN,
                    method = method,
                    signedInAtEpochMs = now,
                    lastValidatedAtEpochMs = now,
                    statusMessage = "Signed in to YouTube",
                    metadata = validation.metadata,
                )
                _state.value = nextState
                onSessionChangedListener?.invoke()
                Result.success(nextState)
            }
        }
    }

    @Synchronized
    fun markSessionValidated() {
        val current = _state.value
        if (current.status != YouTubeSessionStatus.SIGNED_IN) return
        val now = nowProvider()
        _state.value = current.copy(
            lastValidatedAtEpochMs = now,
            statusMessage = "YouTube session active",
        )
    }

    @Synchronized
    fun markSessionNeedsReauth(reason: String) {
        val current = _state.value
        if (current.status == YouTubeSessionStatus.SIGNED_OUT) return
        cachedAuthContext = null
        val safeMessage = YouTubeCookieParser.redactSensitiveText(reason)
        _state.value = current.copy(
            status = YouTubeSessionStatus.NEEDS_REAUTH,
            statusMessage = safeMessage.ifBlank {
                "Your YouTube session expired. Log out, clear cookies, and sign in again."
            },
        )
    }

    @Synchronized
    fun signOut(clearWebViewCookies: Boolean = true) {
        cachedAuthContext = null
        vault.clearAll()
        if (clearWebViewCookies) {
            try {
                webCookieWiper()
            } catch (_: Exception) {
                // Best-effort WebView cleanup on environments without WebView provider
            }
        }
        _state.value = YouTubeAccountState(
            status = YouTubeSessionStatus.SIGNED_OUT,
            statusMessage = if (clearWebViewCookies) {
                "Signed out and cleared YouTube cookies"
            } else {
                "Signed out of YouTube"
            },
        )
        onSessionChangedListener?.invoke()
    }

    @Synchronized
    private fun restoreFromVault() {
        val rawJson = vault.getSecret(VAULT_SESSION_KEY) ?: run {
            _state.value = YouTubeAccountState(status = YouTubeSessionStatus.SIGNED_OUT)
            cachedAuthContext = null
            return
        }
        try {
            val obj = JSONObject(rawJson)
            val cookieHeader = obj.optString("cookieHeader", "")
            val methodName = obj.optString("method", YouTubeLoginMethod.WEBVIEW.name)
            val method = runCatching { YouTubeLoginMethod.valueOf(methodName) }
                .getOrDefault(YouTubeLoginMethod.WEBVIEW)
            val signedInAt = obj.optLong("signedInAt").takeIf { it > 0L }
            val lastValidatedAt = obj.optLong("lastValidatedAt").takeIf { it > 0L }

            when (val validation = YouTubeCookieParser.validateCookies(cookieHeader)) {
                is CookieValidationResult.Valid -> {
                    cachedAuthContext = YouTubeAuthRequestContext(
                        cookieHeader = validation.normalizedHeader,
                        cookies = validation.cookies,
                    )
                    _state.value = YouTubeAccountState(
                        status = YouTubeSessionStatus.SIGNED_IN,
                        method = method,
                        signedInAtEpochMs = signedInAt,
                        lastValidatedAtEpochMs = lastValidatedAt,
                        statusMessage = "Restored signed-in YouTube session",
                        metadata = validation.metadata,
                    )
                }
                is CookieValidationResult.Invalid -> {
                    cachedAuthContext = null
                    _state.value = YouTubeAccountState(
                        status = YouTubeSessionStatus.INVALID_COOKIES,
                        method = method,
                        signedInAtEpochMs = signedInAt,
                        lastValidatedAtEpochMs = lastValidatedAt,
                        statusMessage = validation.reason,
                        metadata = validation.metadata,
                    )
                }
            }
        } catch (_: Exception) {
            cachedAuthContext = null
            vault.removeSecret(VAULT_SESSION_KEY)
            _state.value = YouTubeAccountState(
                status = YouTubeSessionStatus.INVALID_COOKIES,
                statusMessage = "Stored YouTube session could not be restored. Please sign in again.",
            )
        }
    }

    companion object {
        private const val VAULT_SESSION_KEY = "youtube_session_v1"

        fun clearWebViewYouTubeCookies() {
            val cm = CookieManager.getInstance()
            val domains = listOf(
                "https://www.youtube.com",
                "https://m.youtube.com",
                "https://music.youtube.com",
                "https://youtube.com",
                "https://accounts.google.com",
                "https://accounts.youtube.com",
                "https://google.com",
            )
            domains.forEach { domain ->
                val raw = cm.getCookie(domain).orEmpty()
                raw.split(';').forEach { cookie ->
                    val name = cookie.substringBefore('=').trim()
                    if (name.isNotEmpty()) {
                        cm.setCookie(domain, "$name=; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/")
                    }
                }
            }
            cm.removeAllCookies(null)
            cm.flush()
            WebStorage.getInstance().deleteAllData()
        }

        fun create(context: Context): YouTubeAccountManager =
            YouTubeAccountManager(
                vault = AndroidKeystoreVault(context),
                webCookieWiper = ::clearWebViewYouTubeCookies,
            )
    }
}
