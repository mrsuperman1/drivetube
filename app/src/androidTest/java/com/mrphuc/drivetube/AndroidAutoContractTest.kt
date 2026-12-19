package com.mrphuc.drivetube

import android.content.ComponentName
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.Bundle
import android.support.v4.media.MediaBrowserCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mrphuc.drivetube.data.Library
import com.mrphuc.drivetube.data.SearchSource
import com.mrphuc.drivetube.data.YouTubeRepository
import com.mrphuc.drivetube.data.isPlaylistLink
import com.mrphuc.drivetube.playback.PlaybackService
import kotlinx.coroutines.runBlocking
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/**
 * Talks to PlaybackService the way Android Auto / Google Assistant do: through the legacy
 * android.media.browse.MediaBrowserService API and MediaController transport controls.
 */
@RunWith(AndroidJUnit4::class)
class AndroidAutoContractTest {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val ctx = instr.targetContext
    private lateinit var browser: MediaBrowser
    private lateinit var controller: MediaController

    @Before
    fun connect() {
        val connected = CompletableFuture<Unit>()
        instr.runOnMainSync {
            browser = MediaBrowser(
                ctx, ComponentName(ctx, PlaybackService::class.java),
                object : MediaBrowser.ConnectionCallback() {
                    override fun onConnected() { connected.complete(Unit) }
                    override fun onConnectionFailed() {
                        connected.completeExceptionally(AssertionError("connection failed"))
                    }
                }, null,
            )
            browser.connect()
        }
        connected.get(20, TimeUnit.SECONDS)
        instr.runOnMainSync { controller = MediaController(ctx, browser.sessionToken) }
    }

    @After
    fun disconnect() {
        instr.runOnMainSync {
            controller.transportControls.stop()
            browser.disconnect()
        }
    }

    private fun children(parentId: String): List<MediaBrowser.MediaItem> {
        val f = CompletableFuture<List<MediaBrowser.MediaItem>>()
        instr.runOnMainSync {
            browser.subscribe(parentId, object : MediaBrowser.SubscriptionCallback() {
                override fun onChildrenLoaded(id: String, items: List<MediaBrowser.MediaItem>) {
                    f.complete(items)
                }
                override fun onError(id: String) { f.completeExceptionally(AssertionError("error $id")) }
            })
        }
        return f.get(30, TimeUnit.SECONDS)
    }

    private fun awaitPlaying(timeoutSec: Int = 40) {
        repeat(timeoutSec * 2) {
            if (controller.playbackState?.state == PlaybackState.STATE_PLAYING) return
            Thread.sleep(500)
        }
        throw AssertionError("not playing, state=${controller.playbackState}")
    }

    @Test
    fun rootAdvertisesSearchAndHasFolders() {
        assertTrue(browser.extras?.getBoolean("android.media.browse.SEARCH_SUPPORTED") == true)
        val root = children(browser.root)
        assertEquals(listOf("Playlist", "Nghe gần đây", "Tìm gần đây"), root.map { it.description.title.toString() })
        assertTrue(root.all { it.isBrowsable })
    }

    @Test
    fun searchFromCarScreenReturnsPlayableSongs() {
        // Android Auto's search box uses the compat browser's search().
        val f = CompletableFuture<List<MediaBrowserCompat.MediaItem>>()
        lateinit var compat: MediaBrowserCompat
        instr.runOnMainSync {
            compat = MediaBrowserCompat(ctx, ComponentName(ctx, PlaybackService::class.java),
                object : MediaBrowserCompat.ConnectionCallback() {
                    override fun onConnected() {
                        compat.search("đen vâu", Bundle(), object : MediaBrowserCompat.SearchCallback() {
                            override fun onSearchResult(q: String, e: Bundle?, items: List<MediaBrowserCompat.MediaItem>) {
                                f.complete(items)
                            }
                            override fun onError(q: String, e: Bundle?) {
                                f.completeExceptionally(AssertionError("search error"))
                            }
                        })
                    }
                }, null)
            compat.connect()
        }
        val items = f.get(40, TimeUnit.SECONDS)
        instr.runOnMainSync { compat.disconnect() }
        println("search results: ${items.take(5).map { it.description.title }}")
        assertTrue(items.size >= 5)
        assertTrue(items.all { it.isPlayable })
        assertTrue(items.first().description.iconUri?.scheme == "content")

        // Tap a result like on the car screen: the whole list should become the queue.
        instr.runOnMainSync { controller.transportControls.playFromMediaId(items[2].mediaId, null) }
        awaitPlaying()
        assertEquals(items[2].description.title, controller.metadata?.description?.title)
        assertTrue((controller.queue?.size ?: 0) >= items.size)

        // Recent searches folder now lists the query.
        val recent = children("recent")
        assertTrue(recent.any { it.description.title.toString() == "đen vâu" })
    }

    @Test
    fun voicePlayFromSearchVietnamese() {
        // What "Ok Google, phát Sơn Tùng trên DriveTube" sends.
        instr.runOnMainSync { controller.transportControls.playFromSearch("sơn tùng m-tp", Bundle()) }
        awaitPlaying()
        println("voice now playing: ${controller.metadata?.description?.title} queue=${controller.queue?.size}")
        assertTrue((controller.queue?.size ?: 0) > 1)
    }

    @Test
    fun singleSongGetsRelatedSongsAppended() {
        Library.setAutoplayRelated(true)
        // A lone video (like one shared from the YouTube app).
        val url = runBlocking { YouTubeRepository.search("hà anh tuấn", SearchSource.MUSIC).songs.first().url }
        instr.runOnMainSync { controller.transportControls.playFromMediaId(url, null) }
        awaitPlaying()
        for (i in 1..60) {
            if ((controller.queue?.size ?: 0) > 1) break
            Thread.sleep(500)
        }
        val queue = controller.queue.orEmpty()
        println("autoplay queue: ${queue.map { it.description.title }}")
        assertTrue("related songs should be appended", queue.size > 1)
        assertEquals(queue.size, queue.map { it.description.mediaId }.toSet().size) // no duplicates
    }

    @Test
    fun importYouTubePlaylistAndBrowseItInAuto() {
        val songs = runBlocking {
            val search = ServiceList.YouTube.searchQHFactory.fromQuery(
                "nhạc trẻ hay nhất playlist", listOf(YoutubeSearchQueryHandlerFactory.PLAYLISTS), "")
            val url = SearchInfo.getInfo(ServiceList.YouTube, search).relatedItems.first().url
            println("importing $url")
            val (name, songs) = YouTubeRepository.playlist(url)
            println("imported \"$name\": ${songs.size} songs")
            assertTrue(isPlaylistLink(url))
            songs
        }
        assertTrue(songs.size >= 5)
        val p = Library.createPlaylist("Test import", songs)
        try {
            val folders = children("playlists")
            assertTrue(folders.any { it.mediaId == "pl:${p.id}" && it.isBrowsable })
            val items = children("pl:${p.id}")
            assertEquals(songs.size, items.size)
            assertTrue(items.all { it.isPlayable })
        } finally {
            Library.deletePlaylist(p.id)
        }
    }
}
