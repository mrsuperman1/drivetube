package com.mrphuc.drivetube.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.mrphuc.drivetube.data.Song

const val ART_AUTHORITY = "com.pdb.drivetube.art"
private const val EXTRA_THUMB = "thumb"

/** content:// wrapper around a YouTube thumbnail URL (see [ArtworkProvider]). */
fun artUri(thumbnail: String?): Uri? = thumbnail?.let {
    Uri.Builder().scheme("content").authority(ART_AUTHORITY)
        .appendPath("img").appendQueryParameter("u", it).build()
}

fun Song.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(url)
    .setUri(url)
    .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(Uri.parse(url)).build())
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(channel)
            .setArtworkUri(artUri(thumbnail))
            .apply { if (durationSec > 0) setDurationMs(durationSec * 1000) }
            .setIsPlayable(true)
            .setIsBrowsable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .setExtras(Bundle().apply { putString(EXTRA_THUMB, thumbnail) })
            .build()
    )
    .build()

fun MediaItem.toSong(): Song? {
    if (!mediaId.startsWith("http")) return null
    val m = mediaMetadata
    return Song(
        url = mediaId,
        title = m.title?.toString().orEmpty(),
        channel = m.artist?.toString().orEmpty(),
        durationSec = (m.durationMs ?: 0L) / 1000,
        views = -1,
        uploaded = null,
        thumbnail = m.extras?.getString(EXTRA_THUMB),
    )
}

fun folderItem(id: String, title: String, subtitle: String? = null): MediaItem =
    MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                .build()
        )
        .build()
