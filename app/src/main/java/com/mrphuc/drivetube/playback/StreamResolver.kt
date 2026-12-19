package com.mrphuc.drivetube.playback

import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamType
import com.mrphuc.drivetube.data.Song
import com.mrphuc.drivetube.data.YouTubeRepository.toSongs
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Turns a YouTube watch URL into a direct audio-only stream URL.
 * Blocking: only call it off the main thread (the player's loader thread does).
 */
object StreamResolver {
    private const val TTL_MS = 4 * 60 * 60 * 1000L // googlevideo URLs expire after ~6h

    private class Entry(val url: String, val expiresAt: Long)

    private val cache = ConcurrentHashMap<String, Entry>()
    private val relatedCache = ConcurrentHashMap<String, List<Song>>()

    /** Songs YouTube suggests after [videoUrl] (cached from the stream request). Blocking. */
    fun related(videoUrl: String): List<Song> {
        relatedCache[videoUrl]?.let { return it }
        fetch(videoUrl)
        return relatedCache[videoUrl].orEmpty()
    }

    fun resolve(videoUrl: String): String {
        cache[videoUrl]?.takeIf { it.expiresAt > System.currentTimeMillis() }?.let { return it.url }

        // YouTube sometimes answers with no direct audio streams (only HLS); asking again
        // right away usually gets a normal answer, which beats failing and skipping the song.
        return fetch(videoUrl)
    }

    private fun fetch(videoUrl: String): String {
        var stream: AudioStream? = null
        var lastError: Exception? = null
        for (attempt in 1..3) {
            try {
                val info = StreamInfo.getInfo(ServiceList.YouTube, videoUrl)
                if (info.relatedItems.isNotEmpty()) {
                    relatedCache[videoUrl] = info.relatedItems.toSongs()
                }
                if (info.streamType == StreamType.LIVE_STREAM ||
                    info.streamType == StreamType.AUDIO_LIVE_STREAM
                ) {
                    throw IOException("Livestream không phát được trong DriveTube")
                }
                stream = pickAudio(info.audioStreams)
                if (stream != null) break
            } catch (e: Exception) {
                lastError = e
                if (e.message?.startsWith("Livestream") == true) break
            }
        }
        if (stream == null) {
            throw IOException("Không tìm thấy luồng audio cho $videoUrl", lastError)
        }
        cache[videoUrl] = Entry(stream.content, System.currentTimeMillis() + TTL_MS)
        return stream.content
    }

    fun invalidate(videoUrl: String) {
        cache.remove(videoUrl)
    }

    private fun pickAudio(streams: List<AudioStream>): AudioStream? {
        val progressive = streams.filter {
            it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP
        }
        // Skip dubbed / audio-description tracks when the original is there.
        val original = progressive.filter {
            it.audioTrackType == null || it.audioTrackType == AudioTrackType.ORIGINAL
        }.ifEmpty { progressive }

        // Prefer M4A/AAC (seeks reliably everywhere), then best bitrate.
        return original.sortedWith(
            compareBy<AudioStream> { if (it.format == MediaFormat.M4A) 0 else 1 }
                .thenByDescending { it.averageBitrate }
        ).firstOrNull()
    }
}
