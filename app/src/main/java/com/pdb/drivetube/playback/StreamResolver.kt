package com.pdb.drivetube.playback

import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.VideoStream
import com.pdb.drivetube.data.Library
import com.pdb.drivetube.data.Song
import com.pdb.drivetube.data.YouTubeRepository.toSongs
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Turns a YouTube watch URL into direct googlevideo stream URLs: audio only, and (for the
 * video mode) a video stream that the player merges with that audio.
 * Blocking: only call it off the main thread (the player's loader thread does).
 */
object StreamResolver {
    private const val TTL_MS = 4 * 60 * 60 * 1000L // googlevideo URLs expire after ~6h
    /** Highest video quality fetched: enough for a phone screen, light on mobile data. */
    private const val MAX_VIDEO_HEIGHT = 720

    /** Appended to a watch URL in the player's media source to ask for its video stream. */
    const val VIDEO_MARK = "#drivetube-video"

    private class Entry(val audio: String, val video: String?, val expiresAt: Long)

    private val cache = ConcurrentHashMap<String, Entry>()
    private val relatedCache = ConcurrentHashMap<String, List<Song>>()

    /** Songs YouTube suggests after [videoUrl] (cached from the stream request). Blocking. */
    fun related(videoUrl: String): List<Song> {
        relatedCache[videoUrl]?.let { return it }
        fetch(videoUrl)
        return relatedCache[videoUrl].orEmpty()
    }

    /** Stream URL for a watch URL, or for one ending in [VIDEO_MARK] its video stream. */
    fun resolve(uri: String): String {
        val video = uri.endsWith(VIDEO_MARK)
        val videoUrl = uri.removeSuffix(VIDEO_MARK)
        val entry = cache[videoUrl]?.takeIf { it.expiresAt > System.currentTimeMillis() }
            ?: fetch(videoUrl)
        // No usable video stream: a second copy of the audio keeps the song playing.
        return if (video) entry.video ?: entry.audio else entry.audio
    }

    private fun fetch(videoUrl: String): Entry {
        var audio: AudioStream? = null
        var video: String? = null
        var lastError: Exception? = null
        // YouTube sometimes answers with no direct audio streams (only HLS); asking again
        // right away usually gets a normal answer, which beats failing and skipping the song.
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
                audio = pickAudio(info.audioStreams)
                video = pickVideo(info.videoOnlyStreams) ?: pickVideo(info.videoStreams)
                if (audio != null) break
            } catch (e: Exception) {
                lastError = e
                if (e.message?.startsWith("Livestream") == true) break
            }
        }
        if (audio == null) {
            throw IOException("Không tìm thấy luồng audio cho $videoUrl", lastError)
        }
        val entry = Entry(audio.content, video, System.currentTimeMillis() + TTL_MS)
        cache[videoUrl] = entry
        return entry
    }

    /** Forget every resolved URL, e.g. after the quality setting changed. */
    fun clear() = cache.clear()

    fun invalidate(videoUrl: String) {
        cache.remove(videoUrl.removeSuffix(VIDEO_MARK))
    }

    /** Best MP4 (H.264, decodes in hardware everywhere) up to [MAX_VIDEO_HEIGHT], then WebM. */
    private fun pickVideo(streams: List<VideoStream>): String? = streams
        .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
        .filter { it.height in 1..MAX_VIDEO_HEIGHT }
        .sortedWith(
            compareBy<VideoStream> { if (it.format == MediaFormat.MPEG_4) 0 else 1 }
                .thenByDescending { it.height }
                .thenBy { it.fps }
        )
        .firstOrNull()?.content

    private fun pickAudio(streams: List<AudioStream>): AudioStream? {
        val progressive = streams.filter {
            it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP
        }
        // Skip dubbed / audio-description tracks when the original is there.
        val original = progressive.filter {
            it.audioTrackType == null || it.audioTrackType == AudioTrackType.ORIGINAL
        }.ifEmpty { progressive }

        // High quality: Opus (WebM, itag 251, ~130-160 kbps) sounds better than AAC at the
        // same bitrate, so take the best Opus stream unless it is a low-bitrate one.
        // Otherwise M4A/AAC first (128 kbps, the safest to seek), then bitrate.
        val order = if (Library.highQuality.value) {
            compareBy<AudioStream> {
                if (it.format == MediaFormat.WEBMA_OPUS && kbps(it.averageBitrate) >= 96) 0 else 1
            }.thenByDescending { it.averageBitrate }
        } else {
            compareBy<AudioStream> { if (it.format == MediaFormat.M4A) 0 else 1 }
                .thenByDescending { it.averageBitrate }
        }
        return original.sortedWith(order).firstOrNull()
    }

    /** NewPipe gives bitrates in kbit/s for some streams and bit/s for others. */
    private fun kbps(bitrate: Int) = if (bitrate > 10_000) bitrate / 1000 else bitrate
}
