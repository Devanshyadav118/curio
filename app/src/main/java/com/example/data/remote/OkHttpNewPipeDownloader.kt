package com.example.data.remote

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
 * OkHttp-backed implementation of TeamNewPipe NewPipeExtractor's [Downloader] contract.
 */
class OkHttpNewPipeDownloader(
    baseClient: OkHttpClient,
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

        val builder = Request.Builder()
            .url(request.url())
            .method(request.httpMethod(), reqBody)
            .header("User-Agent", USER_AGENT)

        request.headers().forEach { (key, values) ->
            builder.removeHeader(key)
            values.forEach { value -> builder.addHeader(key, value) }
        }

        client.newCall(builder.build()).execute().use { response ->
            if (response.code == 429) {
                throw ReCaptchaException("reCaptcha Challenge requested", request.url())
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
