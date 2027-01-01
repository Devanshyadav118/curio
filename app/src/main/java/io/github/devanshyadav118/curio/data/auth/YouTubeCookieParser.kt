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

import java.security.MessageDigest
import java.util.Locale

sealed interface CookieValidationResult {
    data class Valid(
        val normalizedHeader: String,
        val cookies: Map<String, String>,
        val metadata: YouTubeCookieMetadata,
    ) : CookieValidationResult

    data class Invalid(
        val reason: String,
        val metadata: YouTubeCookieMetadata? = null,
    ) : CookieValidationResult
}

/**
 * Pure Kotlin parser, validator, host allowlist, log redactor, and `SAPISIDHASH` signer
 * modeled directly on PipePipe / PipePipeExtractor's YouTube authentication mechanism.
 */
object YouTubeCookieParser {

    const val YOUTUBE_ORIGIN = "https://www.youtube.com"

    private val AUTHORIZED_YOUTUBE_HOSTS = setOf(
        "youtube.com",
        "www.youtube.com",
        "m.youtube.com",
        "music.youtube.com",
        "youtubei.googleapis.com",
    )

    private val ALLOWED_WEBVIEW_LOGIN_HOSTS = setOf(
        "accounts.google.com",
        "accounts.youtube.com",
        "myaccount.google.com",
        "www.youtube.com",
        "m.youtube.com",
        "youtube.com",
        "music.youtube.com",
        "consent.youtube.com",
        "consent.google.com",
        "gds.google.com",
        "ogs.google.com",
        "ssl.gstatic.com",
        "accounts.googleusercontent.com",
    )

    private val SENSITIVE_COOKIE_NAMES = listOf(
        "SAPISID",
        "__Secure-3PAPISID",
        "__Secure-1PAPISID",
        "APISID",
        "HSID",
        "SSID",
        "SID",
        "__Secure-1PSID",
        "__Secure-3PSID",
        "__Secure-1PSIDTS",
        "__Secure-3PSIDTS",
        "__Secure-1PSIDCC",
        "__Secure-3PSIDCC",
        "LOGIN_INFO",
    )

    fun isAuthorizedYouTubeHost(host: String?): Boolean {
        val normalized = host?.trim()?.lowercase(Locale.US).orEmpty()
        return normalized in AUTHORIZED_YOUTUBE_HOSTS
    }

    fun isAllowedLoginNavigationHost(host: String?): Boolean {
        val normalized = host?.trim()?.lowercase(Locale.US).orEmpty()
        return normalized in ALLOWED_WEBVIEW_LOGIN_HOSTS ||
            normalized.endsWith(".accounts.google.com") ||
            normalized.endsWith(".youtube.com")
    }

    /**
     * Parses either a standard HTTP `Cookie` header (with or without leading `Cookie:`),
     * semicolon/newline-separated pairs, or Netscape `cookies.txt` rows into an ordered map.
     */
    fun parseCookies(rawInput: String): Map<String, String> {
        val trimmed = rawInput
            .replace("\r", "\n")
            .trim()
        if (trimmed.isEmpty()) return emptyMap()

        val cleaned = if (trimmed.startsWith("cookie:", ignoreCase = true)) {
            trimmed.substringAfter(':').trim()
        } else {
            trimmed
        }

        val parsed = LinkedHashMap<String, String>()
        val lines = cleaned.lines()
        val looksLikeNetscape = lines.any { line ->
            val t = line.trim()
            t.isNotEmpty() && !t.startsWith("#") && t.split('\t').size >= 7
        }

        if (looksLikeNetscape) {
            for (line in lines) {
                val t = line.trim()
                if (t.isEmpty() || t.startsWith("#")) continue
                val cols = t.split('\t')
                if (cols.size >= 7) {
                    val domain = cols[0].lowercase(Locale.US)
                    if (domain.contains("youtube.com") || domain.contains("google.com")) {
                        val name = cols[5].trim()
                        val value = cols[6].trim()
                        if (isValidCookieToken(name) && value.isNotEmpty()) {
                            parsed[name] = value
                        }
                    }
                }
            }
            return parsed
        }

        val entries = cleaned.split(';', '\n')
        for (entry in entries) {
            val part = entry.trim()
            if (part.isEmpty()) continue
            val eqIdx = part.indexOf('=')
            if (eqIdx <= 0) continue
            val name = part.substring(0, eqIdx).trim()
            var value = part.substring(eqIdx + 1).trim()
            if (value.length >= 2 && value.startsWith('"') && value.endsWith('"')) {
                value = value.substring(1, value.length - 1)
            }
            if (isValidCookieToken(name) && value.isNotEmpty() && !value.contains('\n')) {
                parsed[name] = value
            }
        }
        return parsed
    }

    private fun isValidCookieToken(name: String): Boolean {
        if (name.isEmpty()) return false
        return name.none { it.isISOControl() || it == ';' || it == '=' || it.isWhitespace() }
    }

    fun formatCookieHeader(cookies: Map<String, String>): String =
        cookies.entries.joinToString("; ") { (k, v) -> "$k=$v" }

    fun inspectMetadata(cookies: Map<String, String>): YouTubeCookieMetadata {
        val hasSapisid = !cookies["SAPISID"].isNullOrBlank()
        val has3p = !cookies["__Secure-3PAPISID"].isNullOrBlank()
        val has1p = !cookies["__Secure-1PAPISID"].isNullOrBlank()
        val hasSidPair = !cookies["SID"].isNullOrBlank() ||
            !cookies["__Secure-3PSID"].isNullOrBlank() ||
            !cookies["__Secure-1PSID"].isNullOrBlank()
        return YouTubeCookieMetadata(
            hasSapisid = hasSapisid,
            has3pSapisid = has3p,
            has1pSapisid = has1p,
            hasSidPair = hasSidPair,
            cookieCount = cookies.size,
            cookieNames = cookies.keys.toList(),
        )
    }

    /**
     * Validates parsed YouTube cookies.
     * Matches PipePipe v4.9.0's requirement: `SAPISID` (or `__Secure-3PAPISID` / `__Secure-1PAPISID`)
     * must be present to construct InnerTube `SAPISIDHASH` authorization headers.
     */
    fun validateCookies(rawInput: String): CookieValidationResult {
        val cookies = parseCookies(rawInput)
        if (cookies.isEmpty()) {
            return CookieValidationResult.Invalid(
                reason = "No valid cookies were found. Sign in again or paste full cookies from youtube.com.",
            )
        }
        val meta = inspectMetadata(cookies)
        if (!meta.hasPrimaryAuthToken) {
            return CookieValidationResult.Invalid(
                reason = "SAPISID cookie not found. Please log out, clear cookies, and sign in cleanly on YouTube.",
                metadata = meta,
            )
        }
        val normalized = formatCookieHeader(cookies)
        return CookieValidationResult.Valid(
            normalizedHeader = normalized,
            cookies = cookies,
            metadata = meta,
        )
    }

    /**
     * Generates a standard Google/YouTube InnerTube SAPISIDHASH token:
     * `SAPISIDHASH <timestampSec>_<sha1(timestampSec + " " + sapisid + " " + origin)>`.
     */
    fun computeSapisidDigest(
        sapisid: String,
        origin: String = YOUTUBE_ORIGIN,
        timestampSec: Long = System.currentTimeMillis() / 1000L,
    ): String {
        val input = "$timestampSec $sapisid $origin"
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(Locale.US, it) }
        return "${timestampSec}_$hex"
    }

    /**
     * Builds the composite `Authorization` header carrying `SAPISIDHASH`, `SAPISID1PHASH`, and
     * `SAPISID3PHASH` tokens for authenticated InnerTube `youtubei/v1` requests.
     */
    fun buildAuthorizationHeader(
        cookies: Map<String, String>,
        origin: String = YOUTUBE_ORIGIN,
        timestampSec: Long = System.currentTimeMillis() / 1000L,
    ): String? {
        val tokens = mutableListOf<String>()
        val sapisid = cookies["SAPISID"]?.takeIf { it.isNotBlank() }
            ?: cookies["__Secure-3PAPISID"]?.takeIf { it.isNotBlank() }
        val p1 = cookies["__Secure-1PAPISID"]?.takeIf { it.isNotBlank() }
        val p3 = cookies["__Secure-3PAPISID"]?.takeIf { it.isNotBlank() }

        if (sapisid != null) {
            tokens += "SAPISIDHASH ${computeSapisidDigest(sapisid, origin, timestampSec)}"
        }
        if (p1 != null) {
            tokens += "SAPISID1PHASH ${computeSapisidDigest(p1, origin, timestampSec)}"
        }
        if (p3 != null) {
            tokens += "SAPISID3PHASH ${computeSapisidDigest(p3, origin, timestampSec)}"
        }
        return tokens.takeIf { it.isNotEmpty() }?.joinToString(" ")
    }

    /**
     * Merges a base YouTube session cookie header with any request-specific cookies (e.g. `SOCS`/`CONSENT`),
     * preferring the active authenticated session values on key collisions.
     */
    fun mergeCookieHeaders(
        sessionCookies: Map<String, String>,
        existingHeader: String?,
    ): String {
        val merged = LinkedHashMap<String, String>()
        if (!existingHeader.isNullOrBlank()) {
            merged.putAll(parseCookies(existingHeader))
        }
        merged.putAll(sessionCookies)
        return formatCookieHeader(merged)
    }

    /**
     * Redacts cookies, SAPISIDHASH tokens, and sensitive header values before showing diagnostics or logs.
     */
    fun redactSensitiveText(text: String, rawSessionCookie: String? = null): String {
        var sanitized = text
        if (!rawSessionCookie.isNullOrBlank()) {
            sanitized = sanitized.replace(rawSessionCookie, "[REDACTED_COOKIES]")
            parseCookies(rawSessionCookie).values
                .filter { it.length >= 6 }
                .forEach { value ->
                    sanitized = sanitized.replace(value, "[REDACTED]")
                }
        }
        sanitized = sanitized.replace(
            Regex("""(?i)(Authorization\s*[:=]\s*)(?:SAPISIDHASH|SAPISID1PHASH|SAPISID3PHASH|Bearer)\s+[^\r\n,;]+"""),
            "$1[REDACTED_AUTH]",
        )
        sanitized = sanitized.replace(
            Regex("""(?i)(SAPISIDHASH|SAPISID1PHASH|SAPISID3PHASH)\s+[0-9]+_[0-9a-fA-F]{16,64}"""),
            "$1 [REDACTED]",
        )
        sanitized = sanitized.replace(
            Regex("""(?i)(Cookie\s*[:=]\s*)[^\r\n]+"""),
            "$1[REDACTED_COOKIES]",
        )
        for (name in SENSITIVE_COOKIE_NAMES) {
            val escaped = Regex.escape(name)
            sanitized = sanitized.replace(
                Regex("""(?i)($escaped\s*=\s*)[^;\s\r\n]+"""),
                "$1[REDACTED]",
            )
        }
        return sanitized
    }
}
