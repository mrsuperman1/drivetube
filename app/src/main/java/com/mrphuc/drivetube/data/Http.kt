package com.mrphuc.drivetube.data

import com.mrphuc.drivetube.playback.YouTubeStreamInterceptor
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

object Http {
    /** Same desktop UA as the NewPipe app: YouTube serves web clients with it. */
    const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:153.0) Gecko/20100101 Firefox/153.0"

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    /** Client used by the player for googlevideo.com audio streams. */
    val streamClient: OkHttpClient = client.newBuilder()
        .addInterceptor(YouTubeStreamInterceptor())
        .build()
}
