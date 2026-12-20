package com.pdb.drivetube.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Surface
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.pdb.drivetube.R
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.pdb.drivetube.data.Http
import com.pdb.drivetube.data.Library
import com.pdb.drivetube.data.SearchSource
import com.pdb.drivetube.data.Song
import com.pdb.drivetube.data.YouTubeRepository
import com.pdb.drivetube.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

/**
 * Foreground media service: playback survives screen-off, and the media session gives
 * lock-screen / notification controls, Bluetooth & steering-wheel buttons, and the
 * Android Auto UI (browse tree, search, "Ok Google, play … on DriveTube").
 *
 * Queue items carry the YouTube watch URL; the real audio URL is resolved lazily when the
 * player starts loading that item, so a long queue costs nothing up front.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: MediaLibrarySession? = null
    private var retriedMediaId: String? = null
    private var retryCount = 0
    private var audioFx: AudioFx? = null

    /** Recent search results, so browse taps and paging don't hit YouTube again. */
    private val searchCache = object : LinkedHashMap<String, List<Song>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Song>>) =
            size > 10
    }
    /** The song list Android Auto showed last: tapping one queues the whole list. */
    private var lastShownList: List<Song> = emptyList()

    override fun onCreate() {
        super.onCreate()

        val http = ChunkedDataSource.Factory(OkHttpDataSource.Factory(Http.streamClient))
        val resolving = ResolvingDataSource.Factory(http) { spec ->
            if (isYouTubePage(spec.uri)) {
                spec.withUri(Uri.parse(StreamResolver.resolve(spec.uri.toString())))
            } else {
                spec
            }
        }

        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(VideoModeSourceFactory(DefaultMediaSourceFactory(resolving)))
            // Buffer up to 10 min ahead (a whole song, ~5-10 MB of audio) in one burst, then
            // let the radio idle until less than 5 min is left: far fewer modem wake-ups.
            // The byte cap only bites in video mode (10 min of 720p would be ~150 MB of RAM).
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(5 * 60_000, 10 * 60_000, 2_500, 5_000)
                    .setTargetBufferBytes(32 * 1024 * 1024)
                    .setPrioritizeTimeOverSizeThresholds(false)
                    .build()
            )
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true, // ducks for navigation prompts / calls
            )
            .setHandleAudioBecomingNoisy(true) // pause when Bluetooth/headphones disconnect
            .setWakeMode(C.WAKE_MODE_NETWORK)  // keep CPU + Wi-Fi awake with screen off
            .build()

        // Video frames are only decoded while a screen shows them (the phone's player screen
        // or the Android Auto video screen): otherwise the video track is off, audio only.
        VideoOutputs.sink = { surface ->
            if (surface != null) player.setVideoSurface(surface) else player.clearVideoSurface()
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, surface == null)
                .build()
        }

        // Video / audio switch: rebuild the queue's sources and carry on from the same spot.
        scope.launch {
            Library.videoMode.drop(1).collect { reloadQueue(player) }
        }
        // Audio quality: forget the resolved URLs so the next song (or a re-resolve) uses it.
        scope.launch {
            Library.highQuality.drop(1).collect { StreamResolver.clear() }
        }
        scope.launch {
            Library.skipSilence.collect { player.skipSilenceEnabled = it }
        }
        audioFx = AudioFx(this, scope).also { it.attach(player.audioSessionId) }

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                audioFx?.attach(audioSessionId)
            }

            override fun onPlayerError(error: PlaybackException) {
                val id = player.currentMediaItem?.mediaId ?: return
                StreamResolver.invalidate(id)
                if (retriedMediaId != id) retryCount = 0
                if (retryCount < 2) {
                    // Most often an expired/refused (403) stream URL: resolve again and resume.
                    retriedMediaId = id
                    retryCount++
                    player.prepare()
                    player.play()
                } else if (player.hasNextMediaItem()) {
                    // Still failing (blocked/region-locked video): skip it, keep driving.
                    player.seekToNextMediaItem()
                    player.prepare()
                    player.play()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (mediaItem?.mediaId != retriedMediaId) retriedMediaId = null
                mediaItem?.toSong()?.let(Library::addHistory)
                extendWithRelated(player)
            }

            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                extendWithRelated(player)
            }
        })

        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        session = MediaLibrarySession.Builder(this, player, LibraryCallback())
            .setSessionActivity(openApp)
            .build()

        // Audio / video switch button on the Android Auto player (and the notification);
        // the mode also goes out in the session extras, for the DriveTube Video car app.
        scope.launch {
            Library.videoMode.collect { session?.setMediaButtonPreferences(listOf(videoModeButton(it))) }
        }
        scope.launch {
            combine(Library.videoMode, Library.carVideoUnlocked, ::Pair).collect { (video, unlocked) ->
                if (!unlocked) setCarSurface(Bundle.EMPTY) // locked again: off the car screen
                session?.setSessionExtras(Bundle().apply {
                    putBoolean(EXTRA_VIDEO_MODE, video)
                    putBoolean(EXTRA_CAR_VIDEO, unlocked)
                })
            }
        }
    }

    private fun videoModeButton(videoOn: Boolean): CommandButton =
        CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setSessionCommand(TOGGLE_VIDEO)
            .setCustomIconResId(if (videoOn) R.drawable.ic_mode_video else R.drawable.ic_mode_audio)
            .setDisplayName(if (videoOn) "Video (chạm để chỉ nghe)" else "Chỉ nghe (chạm để xem video)")
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build()

    private fun reloadQueue(player: Player) {
        val count = player.mediaItemCount
        if (count == 0) return
        val items = List(count) { player.getMediaItemAt(it) }
        val index = player.currentMediaItemIndex
        val position = player.currentPosition
        val playWhenReady = player.playWhenReady
        player.setMediaItems(items, index, position)
        player.prepare()
        player.playWhenReady = playWhenReady
    }

    /**
     * In video mode a YouTube item plays from two streams, merged: the audio stream (same
     * as audio mode) and the video stream (its URI ends in [StreamResolver.VIDEO_MARK]).
     * Both URLs are resolved lazily on the loader thread, like in audio mode.
     */
    private inner class VideoModeSourceFactory(
        private val base: MediaSource.Factory,
    ) : MediaSource.Factory by base {
        override fun createMediaSource(mediaItem: MediaItem): MediaSource {
            val uri = mediaItem.localConfiguration?.uri
            if (!Library.videoMode.value || uri == null || !isYouTubePage(uri)) {
                return base.createMediaSource(mediaItem)
            }
            val video = mediaItem.buildUpon()
                .setUri(uri.toString() + StreamResolver.VIDEO_MARK)
                .build()
            return MergingMediaSource(base.createMediaSource(mediaItem), base.createMediaSource(video))
        }
    }

    // ---- Autoplay related songs ---------------------------------------------------------

    private var autoplayJob: Job? = null
    private var autoplaySeed: String? = null

    /**
     * When the queue is about to run out, append songs YouTube suggests after the last one,
     * so music never stops mid-drive. Skips duplicates, recently played songs, and anything
     * shorter than 1 min or longer than 15 min (shorts, 2-hour compilations).
     */
    private fun extendWithRelated(player: Player) {
        if (!Library.autoplayRelated.value) return
        val count = player.mediaItemCount
        if (count == 0 || player.currentMediaItemIndex < count - 2) return
        val seed = player.getMediaItemAt(count - 1).mediaId
        if (!seed.startsWith("http") || seed == autoplaySeed || autoplayJob?.isActive == true) return
        autoplaySeed = seed

        autoplayJob = scope.launch {
            val related = withContext(Dispatchers.IO) {
                runCatching { StreamResolver.related(seed) }.getOrDefault(emptyList())
            }
            val inQueue = (0 until player.mediaItemCount).mapTo(HashSet()) { player.getMediaItemAt(it).mediaId }
            val recent = Library.history().take(30).mapTo(HashSet()) { it.url }
            val candidates = related.filter { it.url !in inQueue && it.durationSec in 60..900 }
            val picks = candidates.filter { it.url !in recent }.ifEmpty { candidates }.take(10)
            if (picks.isNotEmpty()) player.addMediaItems(picks.map { it.toMediaItem() })
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Swiping the app away keeps music going if it's playing; otherwise shut down.
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        VideoOutputs.sink = null
        carSurface?.release()
        carSurface = null
        scope.cancel()
        audioFx?.release()
        audioFx = null
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    // ---- Browse tree for Android Auto -------------------------------------------------

    private inner class LibraryCallback : MediaLibrarySession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult =
            MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(
                    MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                        .buildUpon()
                        .add(TOGGLE_VIDEO)
                        .apply { if (controller.packageName == CAR_VIDEO_APP) add(CAR_SURFACE) }
                        .build()
                )
                .build()

        override fun onDisconnected(session: MediaSession, controller: MediaSession.ControllerInfo) {
            // The car app went away without saying so: its surface is gone with it.
            if (controller.packageName == CAR_VIDEO_APP) setCarSurface(Bundle.EMPTY)
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                TOGGLE_VIDEO.customAction -> Library.setVideoMode(!Library.videoMode.value)
                CAR_SURFACE.customAction ->
                    // Hidden feature: only once unlocked in Settings (see Library.carVideoUnlocked).
                    if (Library.carVideoUnlocked.value || args.isEmpty) setCarSurface(args)
                    else return Futures.immediateFuture(SessionResult(SessionError.ERROR_PERMISSION_DENIED))
                else -> return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val extras = Bundle().apply {
                putBoolean("android.media.browse.SEARCH_SUPPORTED", true)
                putInt("android.media.browse.CONTENT_STYLE_BROWSABLE_HINT", 1) // list
                putInt("android.media.browse.CONTENT_STYLE_PLAYABLE_HINT", 1)  // list
            }
            return Futures.immediateFuture(
                LibraryResult.ofItem(
                    folderItem(ROOT, "DriveTube"),
                    LibraryParams.Builder().setExtras(extras).build(),
                )
            )
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = future {
            val items: List<MediaItem> = when {
                parentId == ROOT -> listOf(
                    folderItem(PLAYLISTS, "Playlist"),
                    folderItem(HISTORY, "Nghe gần đây"),
                    folderItem(RECENT, "Tìm gần đây"),
                )
                parentId == PLAYLISTS -> Library.playlists.value
                    .map { folderItem(PLAYLIST_PREFIX + it.id, it.name, "${it.songs.size} bài") }
                parentId.startsWith(PLAYLIST_PREFIX) ->
                    Library.playlist(parentId.removePrefix(PLAYLIST_PREFIX))?.songs.orEmpty()
                        .also { lastShownList = it }
                        .map { it.toMediaItem() }
                parentId == HISTORY -> Library.history().also { lastShownList = it }
                    .map { it.toMediaItem() }
                parentId == RECENT -> Library.recentQueries()
                    .map { folderItem(QUERY_PREFIX + it, it) }
                parentId.startsWith(QUERY_PREFIX) ->
                    searchSongs(parentId.removePrefix(QUERY_PREFIX))
                        .also { lastShownList = it }
                        .map { it.toMediaItem() }
                else -> emptyList()
            }
            LibraryResult.ofItemList(items.page(page, pageSize), params)
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val item = when (mediaId) {
                ROOT -> folderItem(ROOT, "DriveTube")
                HISTORY -> folderItem(HISTORY, "Nghe gần đây")
                PLAYLISTS -> folderItem(PLAYLISTS, "Playlist")
                RECENT -> folderItem(RECENT, "Tìm gần đây")
                else -> findSong(mediaId)?.toMediaItem()
            }
            return Futures.immediateFuture(
                item?.let { LibraryResult.ofItem(it, null) }
                    ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            )
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> = future {
            val songs = searchSongs(query)
            Library.addQuery(query)
            session.notifySearchResultChanged(browser, query, songs.size, params)
            LibraryResult.ofVoid()
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = future {
            val songs = searchSongs(query).also { lastShownList = it }
            LibraryResult.ofItemList(songs.map { it.toMediaItem() }.page(page, pageSize), params)
        }

        // ---- Playback requests (phone UI, Android Auto taps, voice) ---------------------

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = future {
            val single = mediaItems.singleOrNull()
            val voiceQuery = single?.requestMetadata?.searchQuery

            when {
                // "Ok Google, play <query> on DriveTube" / search-and-play.
                voiceQuery != null -> {
                    val songs = if (voiceQuery.isBlank()) {
                        Library.history().ifEmpty { searchSongs(DEFAULT_QUERY) }
                    } else {
                        Library.addQuery(voiceQuery)
                        searchSongs(voiceQuery)
                    }
                    MediaSession.MediaItemsWithStartPosition(
                        songs.map { it.toMediaItem() }, 0, C.TIME_UNSET,
                    )
                }
                // Tap on one song in an Android Auto list: queue the whole list from there.
                single != null && lastShownList.any { it.url == single.mediaId } -> {
                    val list = lastShownList
                    MediaSession.MediaItemsWithStartPosition(
                        list.map { it.toMediaItem() },
                        list.indexOfFirst { it.url == single.mediaId },
                        startPositionMs,
                    )
                }
                else -> MediaSession.MediaItemsWithStartPosition(
                    resolveItems(mediaItems), startIndex, startPositionMs,
                )
            }
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> =
            Futures.immediateFuture(resolveItems(mediaItems).toMutableList())
    }

    /** The car's video surface, sent over from the DriveTube Video app. */
    private var carSurface: Surface? = null

    /**
     * Shows the video on the car screen ([args] holds its surface) or stops (no surface).
     * The result goes back only once the player has let go of the old surface, so the car
     * app may release it then.
     */
    private fun setCarSurface(args: Bundle) {
        @Suppress("DEPRECATION")
        val surface = args.getParcelable<Surface>(EXTRA_SURFACE)
        val old = carSurface
        carSurface = surface
        if (surface != null) VideoOutputs.show(CAR_VIDEO_APP, surface) else VideoOutputs.hide(CAR_VIDEO_APP)
        if (old != null && old !== surface) old.release()
    }

    /** Items from controllers lose their URI (and from Auto, their metadata): restore them. */
    private fun resolveItems(items: List<MediaItem>): List<MediaItem> = items.map { item ->
        findSong(item.mediaId)?.takeIf { item.mediaMetadata.title == null }?.toMediaItem()
            ?: item.buildUpon()
                .setUri(item.requestMetadata.mediaUri ?: Uri.parse(item.mediaId))
                .build()
    }

    private fun findSong(url: String): Song? =
        lastShownList.firstOrNull { it.url == url }
            ?: searchCache.values.firstNotNullOfOrNull { list -> list.firstOrNull { it.url == url } }
            ?: Library.history().firstOrNull { it.url == url }
            ?: Library.playlists.value.firstNotNullOfOrNull { p -> p.songs.firstOrNull { it.url == url } }

    private suspend fun searchSongs(query: String): List<Song> {
        val key = query.trim().lowercase()
        searchCache[key]?.let { return it }
        // Music search first: cleaner song results for voice requests in the car.
        val songs = YouTubeRepository.search(query, SearchSource.MUSIC).songs
            .ifEmpty { YouTubeRepository.search(query, SearchSource.YOUTUBE).songs }
        searchCache[key] = songs
        return songs
    }

    private fun <T> future(block: suspend () -> T): ListenableFuture<T> {
        val f = SettableFuture.create<T>()
        scope.launch {
            try {
                f.set(block())
            } catch (e: Throwable) {
                f.setException(e)
            }
        }
        return f
    }

    private fun <T> List<T>.page(page: Int, pageSize: Int): ImmutableList<T> =
        if (pageSize <= 0 || pageSize == Int.MAX_VALUE) ImmutableList.copyOf(this)
        else ImmutableList.copyOf(drop(page * pageSize).take(pageSize))

    private fun isYouTubePage(uri: Uri): Boolean {
        val host = uri.host ?: return false
        return host.endsWith("youtube.com") || host == "youtu.be"
    }

    private companion object {
        val TOGGLE_VIDEO = SessionCommand("com.pdb.drivetube.TOGGLE_VIDEO", Bundle.EMPTY)
        /** From the DriveTube Video car app: args hold its surface, or nothing to stop. */
        val CAR_SURFACE = SessionCommand("com.pdb.drivetube.CAR_SURFACE", Bundle.EMPTY)
        const val EXTRA_SURFACE = "surface"
        const val EXTRA_VIDEO_MODE = "video_mode"
        /** Session extra: video on the car screen is unlocked. */
        const val EXTRA_CAR_VIDEO = "car_video"
        const val CAR_VIDEO_APP = "com.pdb.drivetube.video"
        const val ROOT = "root"
        const val HISTORY = "history"
        const val RECENT = "recent"
        const val PLAYLISTS = "playlists"
        const val PLAYLIST_PREFIX = "pl:"
        const val QUERY_PREFIX = "q:"
        const val DEFAULT_QUERY = "nhạc Việt hay nhất"
    }
}
