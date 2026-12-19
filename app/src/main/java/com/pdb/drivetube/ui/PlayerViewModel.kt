package com.pdb.drivetube.ui

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import android.view.TextureView
import androidx.compose.runtime.mutableFloatStateOf
import androidx.media3.common.C
import com.pdb.drivetube.data.Library
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.pdb.drivetube.data.Song
import com.pdb.drivetube.playback.PlaybackService
import com.pdb.drivetube.playback.toMediaItem
import com.pdb.drivetube.playback.toSong
import com.pdb.drivetube.data.YouTubeRepository
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** UI-side handle on the background player (through a MediaController). */
class PlayerViewModel(app: Application) : AndroidViewModel(app) {

    var nowPlaying by mutableStateOf<MediaMetadata?>(null)
        private set
    var currentId by mutableStateOf<String?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var isBuffering by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set

    /** Width / height of the playing video (0 when there is no video). */
    var videoAspect by mutableFloatStateOf(0f)
        private set
    /** A shared / opened link is being looked up (the player screen shows a spinner). */
    var loadingLink by mutableStateOf(false)
        private set

    val videoMode: StateFlow<Boolean> = Library.videoMode
    fun setVideoMode(on: Boolean) = Library.setVideoMode(on)

    /** One-off message shown as a toast. */
    var message by mutableStateOf<String?>(null)

    private var controller: MediaController? = null
    private val controllerFuture: ListenableFuture<MediaController>

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = sync(player)
    }

    init {
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(app, token).buildAsync()
        controllerFuture.addListener({
            val c = controllerFuture.get()
            controller = c
            c.addListener(listener)
            videoView?.let(c::setVideoTextureView)
            applyVideoTrack(c)
            sync(c)
        }, ContextCompat.getMainExecutor(app))
    }

    /** Called by the UI once a second, only while it's on screen and playing. */
    fun refreshPosition() {
        controller?.let {
            positionMs = it.currentPosition
            durationMs = it.duration.coerceAtLeast(0)
        }
    }

    private fun sync(p: Player) {
        nowPlaying = p.currentMediaItem?.mediaMetadata
        currentId = p.currentMediaItem?.mediaId
        isPlaying = p.isPlaying
        isBuffering = p.playbackState == Player.STATE_BUFFERING
        val size = p.videoSize
        videoAspect = if (size.width > 0 && size.height > 0)
            size.width * size.pixelWidthHeightRatio / size.height else 0f
        refreshPosition()
    }

    /** Plays [songs] starting at [index]; the rest of the list becomes the queue. */
    fun play(songs: List<Song>, index: Int) {
        val c = controller ?: return
        c.setMediaItems(songs.map { it.toMediaItem() }, index, 0L)
        c.prepare()
        c.play()
    }

    fun currentSong(): Song? = controller?.currentMediaItem?.toSong()

    /** Plays a video link shared from the YouTube app; related songs follow automatically. */
    fun playLink(url: String) {
        viewModelScope.launch {
            loadingLink = true
            try {
                play(listOf(YouTubeRepository.video(url)), 0)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Không mở được link: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                loadingLink = false
            }
        }
    }

    // ---- Video output (player screen) ----

    private var videoView: TextureView? = null
    private var videoWanted = false

    fun attachSurface(view: TextureView) {
        videoView = view
        controller?.setVideoTextureView(view)
    }

    fun detachSurface(view: TextureView) {
        if (videoView === view) videoView = null
        controller?.clearVideoTextureView(view)
    }

    /** Video is only downloaded and decoded while it is on screen. */
    fun setVideoTrackEnabled(on: Boolean) {
        videoWanted = on
        controller?.let(::applyVideoTrack)
    }

    private fun applyVideoTrack(c: MediaController) {
        c.trackSelectionParameters = c.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !videoWanted)
            .build()
    }

    fun togglePlay() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    fun next() = controller?.seekToNext()
    fun previous() = controller?.seekToPrevious()
    fun seekTo(ms: Long) {
        controller?.seekTo(ms)
        positionMs = ms
    }

    override fun onCleared() {
        controller?.removeListener(listener)
        setVideoTrackEnabled(false)
        MediaController.releaseFuture(controllerFuture)
    }
}
