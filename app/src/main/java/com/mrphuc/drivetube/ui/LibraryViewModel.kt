package com.mrphuc.drivetube.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mrphuc.drivetube.data.Library
import com.mrphuc.drivetube.data.Playlist
import com.mrphuc.drivetube.data.Song
import com.mrphuc.drivetube.data.YouTubeRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class LibraryViewModel : ViewModel() {
    val playlists = Library.playlists
    val autoplayRelated = Library.autoplayRelated

    var openPlaylistId by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
        private set
    /** One-off message shown as a toast. */
    var message by mutableStateOf<String?>(null)

    fun create(name: String, firstSong: Song? = null): Playlist =
        Library.createPlaylist(name, listOfNotNull(firstSong))

    fun add(playlist: Playlist, song: Song) {
        Library.addToPlaylist(playlist.id, song)
        message = "Đã thêm vào \"${playlist.name}\""
    }

    fun remove(playlist: Playlist, song: Song) = Library.removeFromPlaylist(playlist.id, song.url)
    fun rename(playlist: Playlist, name: String) = Library.renamePlaylist(playlist.id, name)

    fun delete(playlist: Playlist) {
        Library.deletePlaylist(playlist.id)
        if (openPlaylistId == playlist.id) openPlaylistId = null
    }

    fun setAutoplay(on: Boolean) = Library.setAutoplayRelated(on)

    fun import(url: String) = runBusy {
        val (name, songs) = YouTubeRepository.playlist(url)
        if (songs.isEmpty()) {
            message = "Playlist trống hoặc không xem được"
        } else {
            Library.createPlaylist(name, songs, url)
            message = "Đã nhập \"$name\" (${songs.size} bài)"
        }
    }

    fun refresh(playlist: Playlist) {
        val url = playlist.sourceUrl ?: return
        runBusy {
            val (_, songs) = YouTubeRepository.playlist(url)
            if (songs.isNotEmpty()) Library.replaceSongs(playlist.id, songs)
            message = "Đã cập nhật: ${songs.size} bài"
        }
    }

    private fun runBusy(block: suspend () -> Unit) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Lỗi: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                busy = false
            }
        }
    }
}
