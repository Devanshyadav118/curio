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

package io.github.devanshyadav118.curio

import io.github.devanshyadav118.curio.data.auth.CookieValidationResult
import io.github.devanshyadav118.curio.data.auth.SecretVault
import io.github.devanshyadav118.curio.data.auth.YouTubeAccountManager
import io.github.devanshyadav118.curio.data.auth.YouTubeCookieParser
import io.github.devanshyadav118.curio.data.auth.YouTubeLoginMethod
import io.github.devanshyadav118.curio.data.auth.YouTubeSessionStatus
import io.github.devanshyadav118.curio.data.remote.AuthenticatedYouTubePlayerPatch
import io.github.devanshyadav118.curio.data.remote.OkHttpNewPipeDownloader
import io.github.devanshyadav118.curio.model.PlaybackErrorCategory
import io.github.devanshyadav118.curio.model.PlaybackErrorClassifier
import io.github.devanshyadav118.curio.model.PlaybackErrorUiState
import io.github.devanshyadav118.curio.model.ResolvedStreamBundle
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.schabi.newpipe.extractor.downloader.Request as NpRequest
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class YouTubeAuthAndErrorTest {

    // --- YouTubeCookieParser ---

    @Test
    fun parseCookies_supportsHeaderNetscapeAndFiltersNonGoogleDomains() {
        val header = "Cookie: VISITOR_INFO1_LIVE=xyz; SAPISID=sapi_val_123456; __Secure-3PAPISID=3p_val_654321; PREF=tz=UTC"
        val parsed = YouTubeCookieParser.parseCookies(header)
        assertEquals("sapi_val_123456", parsed["SAPISID"])
        assertEquals("3p_val_654321", parsed["__Secure-3PAPISID"])
        assertEquals("tz=UTC", parsed["PREF"])

        val netscape = """
            # Netscape HTTP Cookie File
            .youtube.com	TRUE	/	TRUE	1893456000	SAPISID	netscape_sapi_999
            .google.com	TRUE	/	TRUE	1893456000	__Secure-1PAPISID	netscape_1p_888
            .evil.example	TRUE	/	TRUE	1893456000	SESSION	should_be_ignored
        """.trimIndent()
        val parsedNetscape = YouTubeCookieParser.parseCookies(netscape)
        assertEquals("netscape_sapi_999", parsedNetscape["SAPISID"])
        assertEquals("netscape_1p_888", parsedNetscape["__Secure-1PAPISID"])
        assertFalse(parsedNetscape.containsKey("SESSION"))
    }

    @Test
    fun validateCookies_requiresSapisidFamilyToken() {
        val missingSapisid = YouTubeCookieParser.validateCookies("PREF=f6=40000; YSC=abc123")
        assertTrue(missingSapisid is CookieValidationResult.Invalid)
        assertTrue((missingSapisid as CookieValidationResult.Invalid).reason.contains("SAPISID", ignoreCase = true))

        val valid = YouTubeCookieParser.validateCookies("SAPISID=secret_sapi_val; SID=sid_val; __Secure-3PAPISID=p3_val")
        assertTrue(valid is CookieValidationResult.Valid)
        val ok = valid as CookieValidationResult.Valid
        assertTrue(ok.metadata.hasSapisid)
        assertTrue(ok.metadata.has3pSapisid)
        assertTrue(ok.metadata.hasSidPair)
    }

    @Test
    fun buildAuthorizationHeader_producesExpectedSha1DigestTokens() {
        val cookies = mapOf(
            "SAPISID" to "test_sapisid",
            "__Secure-1PAPISID" to "test_1p",
            "__Secure-3PAPISID" to "test_3p",
        )
        val header = YouTubeCookieParser.buildAuthorizationHeader(
            cookies = cookies,
            origin = "https://www.youtube.com",
            timestampSec = 1_700_000_000L,
        )
        assertNotNull(header)
        assertTrue(header!!.contains("SAPISIDHASH 1700000000_"))
        assertTrue(header.contains("SAPISID1PHASH 1700000000_"))
        assertTrue(header.contains("SAPISID3PHASH 1700000000_"))

        // Recomputing directly produces the identical digest
        val expectedDigest = YouTubeCookieParser.computeSapisidDigest(
            sapisid = "test_sapisid",
            origin = "https://www.youtube.com",
            timestampSec = 1_700_000_000L,
        )
        assertTrue(header.contains("SAPISIDHASH $expectedDigest"))
    }

    @Test
    fun mergeCookieHeaders_prefersActiveSessionCookiesAndRedactsSensitiveLogs() {
        val merged = YouTubeCookieParser.mergeCookieHeaders(
            sessionCookies = mapOf("SAPISID" to "fresh_secret_123", "SID" to "fresh_sid_456"),
            existingHeader = "SOCS=CAESEwgDEgk; SAPISID=stale_value",
        )
        assertTrue(merged.contains("SOCS=CAESEwgDEgk"))
        assertTrue(merged.contains("SAPISID=fresh_secret_123"))
        assertFalse(merged.contains("stale_value"))

        val dirtyLog = "Failed HTTP 401 Authorization: SAPISIDHASH 1700_deadbeef Cookie: SAPISID=fresh_secret_123; SID=fresh_sid_456"
        val clean = YouTubeCookieParser.redactSensitiveText(dirtyLog, "SAPISID=fresh_secret_123; SID=fresh_sid_456")
        assertFalse(clean.contains("fresh_secret_123"))
        assertFalse(clean.contains("fresh_sid_456"))
        assertFalse(clean.contains("1700_deadbeef"))
    }

    @Test
    fun hostAllowlists_strictlyScopeCredentialsAndWebViewNavigation() {
        assertTrue(YouTubeCookieParser.isAuthorizedYouTubeHost("www.youtube.com"))
        assertTrue(YouTubeCookieParser.isAuthorizedYouTubeHost("youtubei.googleapis.com"))
        assertFalse(YouTubeCookieParser.isAuthorizedYouTubeHost("hackertube.org"))
        assertFalse(YouTubeCookieParser.isAuthorizedYouTubeHost("accounts.google.com"))
        assertFalse(YouTubeCookieParser.isAuthorizedYouTubeHost("youtube.com.evil.example"))

        assertTrue(YouTubeCookieParser.isAllowedLoginNavigationHost("accounts.google.com"))
        assertTrue(YouTubeCookieParser.isAllowedLoginNavigationHost("www.youtube.com"))
        assertFalse(YouTubeCookieParser.isAllowedLoginNavigationHost("evil-phish.example"))
    }

    // --- YouTubeAccountManager ---

    @Test
    fun accountManager_persistsRestoresMarksReauthAndWipesOnSignOut() {
        val vault = InMemorySecretVault()
        var wipedCount = 0
        var sessionChanges = 0

        val manager1 = YouTubeAccountManager(
            vault = vault,
            webCookieWiper = { wipedCount++ },
            nowProvider = { 5_000L },
        )
        manager1.setOnSessionChangedListener { sessionChanges++ }
        assertEquals(YouTubeSessionStatus.SIGNED_OUT, manager1.state.value.status)

        val saveRes = manager1.saveManualCookieOverride("SAPISID=abc123456; __Secure-3PAPISID=def987654")
        assertTrue(saveRes.isSuccess)
        assertEquals(YouTubeSessionStatus.SIGNED_IN, manager1.state.value.status)
        assertEquals(YouTubeLoginMethod.COOKIE_OVERRIDE, manager1.state.value.method)
        assertEquals(1, sessionChanges)
        assertNotNull(manager1.currentAuthContext())
        assertFalse(manager1.state.value.statusMessage.orEmpty().contains("abc123456"))

        // Recreate manager using same backing vault to confirm persistence across restart
        val manager2 = YouTubeAccountManager(
            vault = vault,
            webCookieWiper = { wipedCount++ },
            nowProvider = { 6_000L },
        )
        assertEquals(YouTubeSessionStatus.SIGNED_IN, manager2.state.value.status)
        assertEquals("abc123456", manager2.currentAuthContext()?.cookies?.get("SAPISID"))

        // Mark session as needing reauthentication and verify secret redaction
        manager2.markSessionNeedsReauth("Auth failed with SAPISID=abc123456")
        assertEquals(YouTubeSessionStatus.NEEDS_REAUTH, manager2.state.value.status)
        assertNull(manager2.currentAuthContext())
        assertFalse(manager2.state.value.statusMessage.orEmpty().contains("abc123456"))

        // Sign out wipes vault, calls WebView wiper, and notifies listeners
        var signOutNotified = 0
        manager2.setOnSessionChangedListener { signOutNotified++ }
        manager2.signOut(clearWebViewCookies = true)
        assertEquals(YouTubeSessionStatus.SIGNED_OUT, manager2.state.value.status)
        assertEquals(1, wipedCount)
        assertEquals(1, signOutNotified)
        assertTrue(vault.isEmpty())
    }

    // --- Scoped OkHttpNewPipeDownloader ---

    @Test
    fun downloader_attachesYouTubeCookiesAndSapisidHashOnlyToAuthorizedHosts() {
        val capturedRequests = mutableListOf<Request>()
        var rejectedMessage: String? = null
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                capturedRequests += req
                val code = if (req.url.host == "www.youtube.com" && req.url.encodedPath == "/unauthorized") 401 else 200
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message(if (code == 401) "Unauthorized" else "OK")
                    .body("{}".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val authContext = YouTubeCookieParser.validateCookies("SAPISID=my_secret_sapi; SID=my_sid")
            .let { it as CookieValidationResult.Valid }
            .let { io.github.devanshyadav118.curio.data.auth.YouTubeAuthRequestContext(it.normalizedHeader, it.cookies) }

        val downloader = OkHttpNewPipeDownloader(
            baseClient = client,
            authContextProvider = { authContext },
            onAuthRejected = { rejectedMessage = it },
        )

        // 1. Third-party host MUST NOT receive Cookie or Authorization
        downloader.execute(
            NpRequest.Builder()
                .get("https://hackertube.org/api/feed")
                .build(),
        )
        val thirdPartyReq = capturedRequests.last()
        assertNull(thirdPartyReq.header("Cookie"))
        assertNull(thirdPartyReq.header("Authorization"))

        // 2. YouTube InnerTube host MUST receive merged Cookie + SAPISIDHASH headers
        downloader.execute(
            NpRequest.Builder()
                .post("https://www.youtube.com/youtubei/v1/player", "{\"videoId\":\"dQw4w9WgXcQ\"}".toByteArray())
                .build(),
        )
        val ytReq = capturedRequests.last()
        assertTrue(ytReq.header("Cookie").orEmpty().contains("SAPISID=my_secret_sapi"))
        assertTrue(ytReq.header("Authorization").orEmpty().startsWith("SAPISIDHASH "))
        assertEquals("https://www.youtube.com", ytReq.header("Origin"))
        assertEquals("0", ytReq.header("X-Goog-AuthUser"))

        // 3. HTTP 401 from YouTube host triggers onAuthRejected
        downloader.execute(
            NpRequest.Builder()
                .get("https://www.youtube.com/unauthorized")
                .build(),
        )
        assertNotNull(rejectedMessage)
    }

    @Test(expected = ReCaptchaException::class)
    fun downloader_throwsReCaptchaExceptionOn429() {
        val client = OkHttpClient.Builder()
            .addInterceptor(staticJsonInterceptor(429, "{}"))
            .build()
        val downloader = OkHttpNewPipeDownloader(baseClient = client)
        downloader.execute(NpRequest.Builder().get("https://www.youtube.com/watch?v=abc").build())
    }

    // --- AuthenticatedYouTubePlayerPatch ---

    @Test
    fun authenticatedPatch_extractsFormatsOnOkAndMarksAuthRejectedOnLoginRequired() {
        var validatedCount = 0
        var rejectedCount = 0

        val successJson = """
            {
              "playabilityStatus": { "status": "OK" },
              "videoDetails": {
                "title": "Age Restricted Lecture",
                "author": "Security Lab",
                "lengthSeconds": "180"
              },
              "streamingData": {
                "expiresInSeconds": "3600",
                "formats": [
                  {
                    "itag": 18,
                    "url": "https://rr1.googlevideo.com/videoplayback?id=18&expire=1999999999",
                    "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"",
                    "height": 360,
                    "bitrate": 500000
                  }
                ]
              },
              "captions": {
                "playerCaptionsTracklistRenderer": {
                  "captionTracks": [
                    {
                      "baseUrl": "https://www.youtube.com/api/timedtext?v=abc",
                      "languageCode": "en",
                      "name": { "simpleText": "English" }
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val okClient = OkHttpClient.Builder()
            .addInterceptor(staticJsonInterceptor(200, successJson))
            .build()
        val auth = YouTubeCookieParser.validateCookies("SAPISID=sapi_ok; SID=sid_ok")
            .let { it as CookieValidationResult.Valid }
            .let { io.github.devanshyadav118.curio.data.auth.YouTubeAuthRequestContext(it.normalizedHeader, it.cookies) }

        val okPatch = AuthenticatedYouTubePlayerPatch(
            baseClient = okClient,
            onAuthValidated = { validatedCount++ },
            onAuthRejected = { rejectedCount++ },
        )
        val okRes = okPatch.fetchAuthenticatedBundle("abc", "https://www.youtube.com/watch?v=abc", auth)
        assertTrue(okRes is ResolvedStreamBundle.Success)
        val bundle = (okRes as ResolvedStreamBundle.Success).bundle
        assertEquals("Age Restricted Lecture", bundle.title)
        assertEquals(180_000L, bundle.durationMs)
        assertEquals("https://rr1.googlevideo.com/videoplayback?id=18&expire=1999999999", bundle.muxedStream?.url)
        assertEquals(1, bundle.subtitles.size)
        assertEquals(1, validatedCount)
        assertEquals(0, rejectedCount)

        val loginReqJson = """
            {
              "playabilityStatus": {
                "status": "LOGIN_REQUIRED",
                "reason": "Sign in to confirm your age"
              }
            }
        """.trimIndent()
        val failClient = OkHttpClient.Builder()
            .addInterceptor(staticJsonInterceptor(200, loginReqJson))
            .build()
        val failPatch = AuthenticatedYouTubePlayerPatch(
            baseClient = failClient,
            onAuthRejected = { rejectedCount++ },
        )
        val failRes = failPatch.fetchAuthenticatedBundle("abc", "https://www.youtube.com/watch?v=abc", auth)
        assertTrue(failRes is ResolvedStreamBundle.Restricted)
        assertEquals(PlaybackErrorCategory.AUTH_SESSION, (failRes as ResolvedStreamBundle.Restricted).category)
        assertTrue(rejectedCount >= 1)
    }

    // --- All 9 PlaybackErrorCategory Classifications ---

    @Test
    fun errorClassifier_coversAllNineCategoriesAndRedactsSecrets() {
        assertEquals(
            PlaybackErrorCategory.NETWORK,
            PlaybackErrorClassifier.classifyThrowable(UnknownHostException("Unable to resolve host")).first,
        )
        assertEquals(
            PlaybackErrorCategory.NETWORK,
            PlaybackErrorClassifier.classifyThrowable(SocketTimeoutException("Read timed out")).first,
        )
        assertEquals(
            PlaybackErrorCategory.TEMPORARY_SERVER,
            PlaybackErrorClassifier.classifyThrowable(IOException("Response code: 503 Service Unavailable")).first,
        )
        assertEquals(
            PlaybackErrorCategory.STREAM_EXTRACTION,
            PlaybackErrorClassifier.classifyThrowable(IOException("Could not parse player response cipher")).first,
        )
        assertEquals(
            PlaybackErrorCategory.UNAVAILABLE_DELETED,
            PlaybackErrorClassifier.classifyThrowable(IOException("This video is private or was removed by the uploader")).first,
        )
        assertEquals(
            PlaybackErrorCategory.REGION_RESTRICTED,
            PlaybackErrorClassifier.classifyThrowable(IOException("Video is not available in your country")).first,
        )
        assertEquals(
            PlaybackErrorCategory.BOT_VERIFICATION,
            PlaybackErrorClassifier.classifyThrowable(IOException("LOGIN_REQUIRED: Sign in to confirm that you're not a bot")).first,
        )
        assertEquals(
            PlaybackErrorCategory.AUTH_SESSION,
            PlaybackErrorClassifier.classifyThrowable(IOException("Confirm your age to watch this age-restricted video")).first,
        )
        assertEquals(
            PlaybackErrorCategory.UNSUPPORTED_MEDIA,
            PlaybackErrorClassifier.classifyThrowable(IOException("MediaCodec decoder initialization failed")).first,
        )
        assertEquals(
            PlaybackErrorCategory.UNKNOWN,
            PlaybackErrorClassifier.classifyThrowable(IllegalStateException("Unexpected player wedge")).first,
        )

        val (_, redactedMsg) = PlaybackErrorClassifier.classifyThrowable(
            throwable = RuntimeException("oops"),
            fallbackMessage = "Error with SAPISID=secret_token_999",
        )
        assertFalse(redactedMsg.contains("secret_token_999"))

        val authPromptState = PlaybackErrorUiState(
            itemId = "vid-1",
            category = PlaybackErrorCategory.REGION_RESTRICTED,
            message = "Geo blocked",
            isSignedInWhenFailed = false,
        )
        assertTrue(authPromptState.showSignInAction)
        val signedInRegionState = authPromptState.copy(isSignedInWhenFailed = true)
        assertFalse(signedInRegionState.showSignInAction)
    }

    private fun staticJsonInterceptor(code: Int, body: String): Interceptor = Interceptor { chain ->
        Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("Mock")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()
    }

    private class InMemorySecretVault : SecretVault {
        private val map = LinkedHashMap<String, String>()
        override fun putSecret(key: String, plaintext: String) {
            map[key] = plaintext
        }
        override fun getSecret(key: String): String? = map[key]
        override fun removeSecret(key: String) {
            map.remove(key)
        }
        override fun clearAll() {
            map.clear()
        }
        fun isEmpty(): Boolean = map.isEmpty()
    }
}
