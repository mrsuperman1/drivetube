package com.mrphuc.drivetube.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

data class Song(
    val url: String,
    val title: String,
    val channel: String,
    val durationSec: Long,
    val views: Long,
    val uploaded: String?,
    val thumbnail: String?,
)

enum class SearchSource(val label: String, val filter: String) {
    YOUTUBE("YouTube", YoutubeSearchQueryHandlerFactory.VIDEOS),
    MUSIC("YouTube Music", YoutubeSearchQueryHandlerFactory.MUSIC_SONGS),
}

class SearchResult(
    val songs: List<Song>,
    val nextPage: Page?,
    val handler: SearchQueryHandler,
    /** "Did you mean" / "Showing results for" text, like YouTube. */
    val suggestion: String?,
    val corrected: Boolean,
)

object YouTubeRepository {
    private val yt = ServiceList.YouTube

    suspend fun suggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        yt.suggestionExtractor.suggestionList(query)
    }

    suspend fun search(query: String, source: SearchSource): SearchResult =
        withContext(Dispatchers.IO) {
            val handler = yt.searchQHFactory.fromQuery(query, listOf(source.filter), "")
            val info = SearchInfo.getInfo(yt, handler)
            SearchResult(
                songs = info.relatedItems.toSongs(),
                nextPage = info.nextPage.takeIf { Page.isValid(it) },
                handler = handler,
                suggestion = info.searchSuggestion?.takeIf { it.isNotBlank() },
                corrected = info.isCorrectedSearch,
            )
        }

    suspend fun more(handler: SearchQueryHandler, page: Page): Pair<List<Song>, Page?> =
        withContext(Dispatchers.IO) {
            val res = SearchInfo.getMoreItems(yt, handler, page)
            res.items.toSongs() to res.nextPage.takeIf { Page.isValid(it) }
        }

    /** All songs of a YouTube playlist (capped: mixes are endless). Returns name + songs. */
    suspend fun playlist(url: String, max: Int = 500): Pair<String, List<Song>> =
        withContext(Dispatchers.IO) {
            val info = PlaylistInfo.getInfo(yt, url)
            val songs = info.relatedItems.toSongs().toMutableList()
            var next = info.nextPage
            while (Page.isValid(next) && songs.size < max) {
                val page = PlaylistInfo.getMoreItems(yt, url, next)
                songs += page.items.toSongs()
                next = page.nextPage
            }
            info.name to songs.distinctBy { it.url }.take(max)
        }

    /** One video's details (for links shared from the YouTube app). */
    suspend fun video(url: String): Song = withContext(Dispatchers.IO) {
        val info = StreamInfo.getInfo(yt, url)
        val thumbs = info.thumbnails.sortedBy { it.height }
        Song(
            url = info.url,
            title = info.name,
            channel = info.uploaderName.orEmpty(),
            durationSec = info.duration,
            views = info.viewCount,
            uploaded = info.textualUploadDate,
            thumbnail = (thumbs.firstOrNull { it.height >= 320 } ?: thumbs.lastOrNull())?.url,
        )
    }

    /** Playable songs only: livestreams (24/7 radio etc.) have no audio file to play. */
    fun List<InfoItem>.toSongs(): List<Song> =
        filterIsInstance<StreamInfoItem>().filter {
            it.streamType != StreamType.LIVE_STREAM && it.streamType != StreamType.AUDIO_LIVE_STREAM
        }.map { item ->
            val thumbs = item.thumbnails.sortedBy { it.height }
            Song(
                url = item.url,
                title = item.name,
                channel = item.uploaderName.orEmpty(),
                durationSec = item.duration,
                views = item.viewCount,
                uploaded = item.textualUploadDate,
                // Smallest thumbnail that still looks sharp in a full-width card.
                thumbnail = (thumbs.firstOrNull { it.height >= 320 } ?: thumbs.lastOrNull())?.url,
            )
        }
}

/** True for links to a whole playlist (not a video that happens to be in one). */
fun isPlaylistLink(url: String): Boolean {
    val u = android.net.Uri.parse(url)
    return u.getQueryParameter("list") != null &&
        (u.path?.startsWith("/playlist") == true || u.getQueryParameter("v") == null)
}

fun findYouTubeLink(text: String): String? =
    Regex("""https?://(?:www\.|m\.|music\.)?(?:youtube\.com|youtu\.be)/\S+""").find(text)?.value
