package com.mrphuc.drivetube.playback

import com.mrphuc.drivetube.data.Http
import okhttp3.Interceptor
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import java.util.concurrent.atomic.AtomicLong

/**
 * Makes googlevideo.com /videoplayback requests look like the YouTube clients that
 * the URLs were issued for, the same way the NewPipe app does (YoutubeHttpDataSource):
 * POST with body "x\0", a request number "rn", and the client's headers.
 */
class YouTubeStreamInterceptor : Interceptor {
    private val requestNumber = AtomicLong(0)

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!request.url.encodedPath.startsWith("/videoplayback")) {
            return chain.proceed(request)
        }

        val url = if (request.url.queryParameter("rn") == null) {
            request.url.newBuilder()
                .addQueryParameter("rn", requestNumber.getAndIncrement().toString())
                .build()
        } else {
            request.url
        }
        val urlString = url.toString()

        val builder = request.newBuilder()
            .url(url)
            .header("TE", "trailers")
            .post(POST_BODY.toRequestBody())

        if (YoutubeParsingHelper.isWebStreamingUrl(urlString)) {
            builder.header("Origin", YOUTUBE_BASE_URL)
                .header("Referer", YOUTUBE_BASE_URL)
                .header("Sec-Fetch-Dest", "empty")
                .header("Sec-Fetch-Mode", "cors")
                .header("Sec-Fetch-Site", "cross-site")
        }

        val userAgent = if (YoutubeParsingHelper.isVisionOsStreamingUrl(urlString)) {
            YoutubeParsingHelper.getVisionOsUserAgent(null)
        } else {
            Http.USER_AGENT
        }
        builder.header("User-Agent", userAgent)

        return chain.proceed(builder.build())
    }

    private companion object {
        const val YOUTUBE_BASE_URL = "https://www.youtube.com"
        val POST_BODY = byteArrayOf(0x78, 0)
    }
}
