package com.mrphuc.drivetube.ui

import android.app.Application
import android.content.ComponentName
import android.net.Uri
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
import com.mrphuc.drivetube.data.Song
import com.mrphuc.drivetube.playback.PlaybackService
import com.mrphuc.drivetube.playback.toMediaItem
import com.mrphuc.drivetube.playback.toSong
import com.mrphuc.drivetube.data.YouTubeRepository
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
            try {
                play(listOf(YouTubeRepository.video(url)), 0)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Không mở được link: ${e.message ?: e.javaClass.simpleName}"
            }
        }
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
    fun seekTo(ms: Long) = controller?.seekTo(ms)

    override fun onCleared() {
        controller?.removeListener(listener)
        MediaController.releaseFuture(controllerFuture)
    }
}
