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
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NpRequest
import org.schabi.newpipe.extractor.downloader.Response as NpResponse
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * OkHttp-backed implementation of TeamNewPipe NewPipeExtractor's [Downloader] contract,
 * enhanced with PipePipe-style scoped YouTube `Cookie` + `SAPISIDHASH` header injection.
 *
 * Security invariants:
 * - Credentials are NEVER sent to hosts outside [YouTubeCookieParser.isAuthorizedYouTubeHost].
 * - Credentials and tokens are NEVER logged.
 */
class OkHttpNewPipeDownloader(
    baseClient: OkHttpClient,
    private val authContextProvider: () -> YouTubeAuthRequestContext? = { null },
    private val onAuthRejected: (String) -> Unit = {},
) : Downloader() {

    private val client: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: NpRequest): NpResponse {
        val bodyBytes = request.dataToSend()
        val reqBody = if (bodyBytes != null && request.httpMethod() !in setOf("GET", "HEAD")) {
            bodyBytes.toRequestBody(null)
        } else {
            null
        }

        val httpUrl = request.url().toHttpUrlOrNull()
        val isAuthorizedYouTube = YouTubeCookieParser.isAuthorizedYouTubeHost(httpUrl?.host)
        val authContext = if (isAuthorizedYouTube) authContextProvider() else null

        val builder = Request.Builder()
            .url(request.url())
            .method(request.httpMethod(), reqBody)
            .header("User-Agent", USER_AGENT)

        var existingCookieHeader: String? = null
        var hasCustomAuthorization = false
        request.headers().forEach { (key, values) ->
            if (key.equals("Cookie", ignoreCase = true)) {
                existingCookieHeader = values.joinToString("; ")
            } else if (key.equals("Authorization", ignoreCase = true)) {
                hasCustomAuthorization = true
            }
            builder.removeHeader(key)
            values.forEach { value -> builder.addHeader(key, value) }
        }

        if (isAuthorizedYouTube && authContext != null) {
            val mergedCookie = YouTubeCookieParser.mergeCookieHeaders(
                sessionCookies = authContext.cookies,
                existingHeader = existingCookieHeader,
            )
            if (mergedCookie.isNotBlank()) {
                builder.header("Cookie", mergedCookie)
            }

            val isInnerTubeRequest = httpUrl?.host.equals("youtubei.googleapis.com", ignoreCase = true) ||
                httpUrl?.encodedPath?.startsWith("/youtubei/") == true
            if (isInnerTubeRequest && !hasCustomAuthorization) {
                val authHeader = YouTubeCookieParser.buildAuthorizationHeader(
                    cookies = authContext.cookies,
                    origin = YouTubeCookieParser.YOUTUBE_ORIGIN,
                )
                if (!authHeader.isNullOrBlank()) {
                    builder.header("Authorization", authHeader)
                    builder.header("Origin", YouTubeCookieParser.YOUTUBE_ORIGIN)
                    builder.header("X-Origin", YouTubeCookieParser.YOUTUBE_ORIGIN)
                    builder.header("X-Goog-AuthUser", "0")
                }
            }
        }

        client.newCall(builder.build()).execute().use { response ->
            if (response.code == 429) {
                throw ReCaptchaException("reCaptcha Challenge requested (HTTP 429)", request.url())
            }
            if (response.code == 401 && isAuthorizedYouTube && authContext != null) {
                onAuthRejected("YouTube rejected the signed-in session (HTTP 401). Please sign in again.")
            }
            val bodyStr = response.body?.string()
            val latestUrl = response.request.url.toString()
            return NpResponse(
                response.code,
                response.message,
                response.headers.toMultimap(),
                bodyStr,
                latestUrl,
            )
        }
    }

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0"
    }
}
